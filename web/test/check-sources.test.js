// scripts/check-sources.js against a local HTTP server: a 200 page, a redirect, a 404, a
// server that refuses HEAD, a 429 and a timeout, plus the files it writes.
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import { mkdtempSync, writeFileSync, readFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { checkUrl, checkSources, sourceUrls, pageTitle, mapLimit, movedAway, topicsAllOk, MOVED } from '../scripts/check-sources.js';

let server;
let base;
const seen = [];
before(async () => {
  server = http.createServer((req, res) => {
    seen.push(req.method + ' ' + req.url + ' ' + req.headers['user-agent']);
    const html = (status, title) => {
      res.writeHead(status, { 'content-type': 'text/html; charset=utf-8' });
      res.end(req.method === 'HEAD' ? undefined : `<!doctype html><html><head><title>\n ${title} &amp; more </title></head><body>x</body></html>`);
    };
    if (req.url === '/ok') return html(200, 'A good page');
    if (req.url === '/moved') {
      res.writeHead(301, { location: '/ok' });
      return res.end();
    }
    if (req.url === '/gone') return html(404, 'Not found');
    if (req.url === '/guarded') {
      res.writeHead(302, { location: '/apology_objects/abuse-detection-apology.html' });
      return res.end();
    }
    if (req.url === '/apology_objects/abuse-detection-apology.html') return html(404, 'Sorry');
    if (req.url === '/no-head') return req.method === 'HEAD' ? html(405, '') : html(200, 'Needs GET');
    if (req.url === '/forbidden-head') return req.method === 'HEAD' ? html(403, '') : html(200, 'Forbidden to HEAD');
    if (req.url === '/removed') {
      res.writeHead(301, { location: '/' });
      return res.end();
    }
    if (req.url === '/') return html(200, 'Home');
    if (req.url === '/busy') {
      res.writeHead(429);
      return res.end();
    }
    if (req.url === '/slow') return setTimeout(() => html(200, 'Too slow'), 1500);
    if (req.url === '/file.pdf') {
      res.writeHead(200, { 'content-type': 'application/pdf' });
      return res.end(req.method === 'HEAD' ? undefined : '%PDF-1.4');
    }
    return html(500, 'Oops');
  });
  await new Promise((r) => server.listen(0, '127.0.0.1', r));
  base = 'http://127.0.0.1:' + server.address().port;
});
after(() => server.close());

test('check-sources: 200 with the page title, a redirect followed to its final URL, and a 404 failed', async () => {
  const ok = await checkUrl(base + '/ok', { timeoutMs: 1000 });
  assert.equal(ok.status, 200);
  assert.equal(ok.outcome, 'ok');
  assert.equal(ok.title, 'A good page & more');
  assert.equal(ok.finalUrl, base + '/ok');
  const moved = await checkUrl(base + '/moved', { timeoutMs: 1000 });
  assert.equal(moved.status, 200);
  assert.equal(moved.outcome, 'ok');
  assert.equal(moved.finalUrl, base + '/ok');
  const gone = await checkUrl(base + '/gone', { timeoutMs: 1000 });
  assert.equal(gone.status, 404);
  assert.equal(gone.outcome, 'failed');
  assert.ok(seen.some((s) => /Mozilla\/5\.0/.test(s)), 'a browser-like User-Agent');
});

test('check-sources: GET after a 405 or 403 to HEAD; 429 and timeouts are blocked or flaky, not failures', async () => {
  const noHead = await checkUrl(base + '/no-head', { timeoutMs: 1000 });
  assert.deepEqual([noHead.status, noHead.outcome, noHead.method, noHead.title], [200, 'ok', 'GET', 'Needs GET & more']);
  const forbidden = await checkUrl(base + '/forbidden-head', { timeoutMs: 1000 });
  assert.deepEqual([forbidden.status, forbidden.outcome, forbidden.method], [200, 'ok', 'GET']);
  const busy = await checkUrl(base + '/busy', { timeoutMs: 1000 });
  assert.deepEqual([busy.status, busy.outcome], [429, 'blocked or flaky']);
  const slow = await checkUrl(base + '/slow', { timeoutMs: 300, tries: 1 });
  assert.deepEqual([slow.status, slow.outcome], ['timeout', 'blocked or flaky']);
  const guarded = await checkUrl(base + '/guarded', { timeoutMs: 1000 });
  assert.deepEqual([guarded.status, guarded.outcome], [404, 'blocked or flaky'], 'a 404 bot check page is not a missing source');
  const removed = await checkUrl(base + '/removed', { timeoutMs: 1000 });
  assert.deepEqual([removed.status, removed.outcome, removed.finalUrl], [200, MOVED, base + '/']);
  const pdf = await checkUrl(base + '/file.pdf', { timeoutMs: 1000 });
  assert.deepEqual([pdf.status, pdf.outcome, pdf.title], [200, 'ok', '']);
});

test('check-sources: two tries per method before giving up on a server error', async () => {
  seen.length = 0;
  const r = await checkUrl(base + '/broken', { timeoutMs: 1000 });
  assert.deepEqual([r.status, r.outcome], [500, 'blocked or flaky']);
  assert.deepEqual(seen.map((s) => s.split(' ')[0]), ['HEAD', 'HEAD', 'GET', 'GET']);
});

test('check-sources: a DNS failure is a failure', async () => {
  const r = await checkUrl('http://no-such-host.invalid/', { timeoutMs: 3000, tries: 1 });
  // In a sandbox without DNS this can be a connection error instead; then it is blocked or flaky.
  if (['ENOTFOUND', 'EAI_AGAIN', 'EAI_NONAME', 'EAI_NODATA'].includes(r.status)) assert.equal(r.outcome, 'failed');
  else assert.equal(r.outcome, 'blocked or flaky', JSON.stringify(r));
});

test('check-sources: reads distinct URLs from the catalogue, writes the JSON and the summary table, and flags only 404', async () => {
  const dir = mkdtempSync(path.join(tmpdir(), 'do-sources-'));
  try {
    const catalogueFile = path.join(dir, 'sysd.json');
    writeFileSync(catalogueFile, JSON.stringify({ catalogueVersion: 9, topics: [
      { id: 'a', sources: [{ label: 'Good', url: base + '/ok' }, { label: 'Moved', url: base + '/moved' }] },
      { id: 'b', sources: [{ label: 'Good again', url: base + '/ok' }, { label: 'Gone', url: base + '/gone' }, { label: 'Busy', url: base + '/busy' }] },
    ] }));
    assert.deepEqual(sourceUrls(JSON.parse(readFileSync(catalogueFile, 'utf8'))).map((u) => [u.url.replace(base, ''), u.topics]), [['/ok', ['a', 'b']], ['/moved', ['a']], ['/gone', ['b']], ['/busy', ['b']]]);
    const outFile = path.join(dir, 'source-check.json');
    const summaryFile = path.join(dir, 'summary.md');
    const { rows, failed } = await checkSources({ catalogueFile, outFile, summaryFile, timeoutMs: 1000 });
    assert.equal(rows.length, 4);
    assert.deepEqual(failed.map((r) => r.url), [base + '/gone']);
    const json = JSON.parse(readFileSync(outFile, 'utf8'));
    assert.equal(json.total, 4);
    assert.deepEqual(json.results.map((r) => r.outcome), ['ok', 'ok', 'failed', 'blocked or flaky']);
    const md = readFileSync(summaryFile, 'utf8');
    assert.match(md, /\| Result \| Status \| URL \| Final URL \| Page title \| Topics \|/);
    assert.match(md, /\| ok \| 200 \| http:\/\/127\.0\.0\.1:\d+\/moved \| http:\/\/127\.0\.0\.1:\d+\/ok \| A good page & more \| a \|/);
    assert.match(md, /4 URLs: 2 ok, 1 failed/);
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});

test('check-sources helpers: titles and the concurrency limit', async () => {
  assert.equal(pageTitle('<head><title data-x="1">Hi &nbsp;there</title>'), 'Hi there');
  assert.equal(pageTitle('<p>no title</p>'), '');
  let running = 0;
  let peak = 0;
  const out = await mapLimit([1, 2, 3, 4, 5, 6, 7, 8, 9], 4, async (n) => {
    running++;
    peak = Math.max(peak, running);
    await new Promise((r) => setTimeout(r, 10));
    running--;
    return n * 2;
  });
  assert.deepEqual(out, [2, 4, 6, 8, 10, 12, 14, 16, 18]);
  assert.equal(peak, 4);
});

test('check-sources: moved means another site or the home page; topics count as checked only when every source is ok', () => {
  const u = 'https://www.example.gov/a/page';
  assert.equal(movedAway(u, u), false);
  assert.equal(movedAway(u, 'https://www.example.gov/a/page/'), false, 'trailing slash');
  assert.equal(movedAway(u, 'https://example.gov/a/page'), false, 'www dropped');
  assert.equal(movedAway('http://example.gov/a', 'https://www.example.gov/a'), false, 'https and www');
  assert.equal(movedAway(u, 'https://www.example.gov/b/new-page'), false, 'a new path on the same site');
  assert.equal(movedAway(u, 'https://www.example.gov/'), true, 'home page');
  assert.equal(movedAway(u, 'https://parked.example.net/a/page'), true, 'another site');
  assert.equal(movedAway('https://www.example.gov/', 'https://www.example.gov/'), false, 'a home page source');
  const rows = [
    { outcome: 'ok', topics: ['a', 'b'] },
    { outcome: MOVED, topics: ['b'] },
    { outcome: 'ok', topics: ['c'] },
    { outcome: 'blocked or flaky', topics: ['d'] },
  ];
  assert.deepEqual(topicsAllOk(rows), ['a', 'c']);
});

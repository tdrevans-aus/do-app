// Store badges (3 Dec 2026): updated by the website build agent. The official store badges
// (PNG and SVG) are fingerprinted with the stylesheet and scripts, as the coordinator asked, so
// "never long-lived" for images now excepts the content-hashed folder only; everything else
// is unchanged.
// QA, launch prep (3 Dec 2026, against a151a5d). Independent checks of caching, fingerprinted
// assets, the suggest email, share tags, the Source links workflow and check-sources, and the
// "Last checked" dates. Tests marked "QA: fails until ..." expose real bugs and fail on purpose.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, readFileSync, mkdtempSync, rmSync, readdirSync, statSync, cpSync, writeFileSync, appendFileSync, symlinkSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { loadModel } from '../src/catalogue.js';
import { renderSite, build } from '../src/build.js';
import { notFoundPage } from '../src/pages.js';
import { SITE } from '../src/config.js';
import { ASSET_BASE, ASSET_VERSION, fingerprintedFiles } from '../src/assets.js';
import { suggestionText, suggestionMailto, SUGGEST_SUBJECT } from '../src/lib/suggest.js';
import { verdict } from '../scripts/check-sources.js';

const WEB = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const model = loadModel();
const pages = [...renderSite(model), { path: '/404', html: notFoundPage(model) }];
const vercel = JSON.parse(readFileSync(path.join(WEB, 'vercel.json'), 'utf8'));
const walk = (d) => readdirSync(d).flatMap((n) => (statSync(path.join(d, n)).isDirectory() ? walk(path.join(d, n)) : [path.join(d, n)]));

// The CSP as it was before launch prep (Spec 17, 2b20a44). It must not loosen.
// 4 Dec 2026 (landing redesign): frame-src allows YouTube's privacy-enhanced player and
// nothing else, for the home page video (loaded only when a visitor presses play).
const CSP_BEFORE = "default-src 'self'; script-src 'self'; style-src 'self'; font-src 'self'; img-src 'self' data:; connect-src 'self'; frame-src https://www.youtube-nocookie.com; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'";

// Vercel header sources are path-to-regexp patterns; the ones here are a path plus regex groups.
const rules = vercel.headers.map((h) => ({ re: new RegExp('^' + h.source + '$'), headers: h.headers }));
const headersFor = (p) => rules.filter((r) => r.re.test(p)).flatMap((r) => r.headers);
const values = (p, key) => headersFor(p).filter((x) => x.key.toLowerCase() === key.toLowerCase()).map((x) => x.value);
const YEAR = 'public, max-age=31536000, immutable';
const FRESH = 'public, max-age=0, must-revalidate';

test('QA launch: every built file gets exactly one Cache-Control; only fingerprinted assets and fonts are long-lived, never HTML', () => {
  const dir = mkdtempSync(path.join(tmpdir(), 'qa-launch-'));
  try {
    build(dir);
    const served = walk(dir).map((f) => '/' + path.relative(dir, f).split(path.sep).join('/'));
    assert.ok(served.length > 60, String(served.length));
    for (const p of served) {
      const cache = values(p, 'Cache-Control');
      assert.equal(cache.length, 1, p + ': ' + JSON.stringify(cache));
      const long = p.startsWith(ASSET_BASE + '/') || p.startsWith('/assets/fonts/');
      assert.equal(cache[0], long ? YEAR : FRESH, p);
      if (/\.(html|xml|txt|json|png|svg)$/.test(p) && !p.startsWith('/assets/fonts/') && !p.startsWith(ASSET_BASE + '/badges/')) assert.equal(cache[0], FRESH, p + ' must revalidate');
    }
    // Pretty URLs, /l/ links and the 404 are HTML too.
    for (const p of ['/', '/my-list/', '/stuff-you-should-do/', '/l/082G21BD', '/l/082G21BD/', '/nope/', '/privacy']) assert.deepEqual(values(p, 'Cache-Control'), [FRESH], p);
    // Nothing outside the fingerprinted folder holds CSS or JS (an unversioned copy would go stale).
    for (const p of served) if (/\.(css|js|mjs)$/.test(p)) assert.ok(p.startsWith(ASSET_BASE + '/'), p);
    // The fingerprinted folder holds exactly the source files, byte for byte.
    const expected = new Map(fingerprintedFiles().map(([s, f]) => [ASSET_BASE + '/' + s, f]));
    assert.deepEqual(served.filter((p) => p.startsWith('/assets/v/')).sort(), [...expected.keys()].sort());
    for (const [p, f] of expected) assert.ok(readFileSync(path.join(dir, p)).equals(readFileSync(f)), p);
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});

test('QA launch: the CSP and the other security headers apply to every path and are exactly as strict as before', () => {
  for (const p of ['/', '/assets/v/0123456789/js/site.js', ASSET_BASE + '/site.css', '/assets/fonts/x.woff2', '/og.png', '/l/082G21BD', '/assets/catalogue.json', '/404.html', '/sitemap.xml']) {
    assert.deepEqual(values(p, 'Content-Security-Policy'), [CSP_BEFORE], p);
    assert.deepEqual(values(p, 'X-Content-Type-Options'), ['nosniff'], p);
    assert.deepEqual(values(p, 'X-Frame-Options'), ['DENY'], p);
    assert.deepEqual(values(p, 'Referrer-Policy'), ['strict-origin-when-cross-origin'], p);
  }
  // No header rule anywhere sets a second, looser CSP.
  assert.equal(vercel.headers.flatMap((h) => h.headers).filter((x) => /content-security-policy/i.test(x.key)).length, 1);
  // scripts/serve.js (used by the browser tests) sends the same CSP.
  assert.match(readFileSync(path.join(WEB, 'scripts/serve.js'), 'utf8'), /vercel\.headers\[0\]\.headers/);
});

test('QA launch: the asset folder name changes when any stylesheet or script byte changes, and only then', () => {
  const root = mkdtempSync(path.join(tmpdir(), 'qa-fp-'));
  try {
    const web = path.join(root, 'web');
    for (const d of ['src', 'assets']) cpSync(path.join(WEB, d), path.join(web, d), { recursive: true });
    // The installed packages, as the real tree has them (the QR encoder is fingerprinted from there).
    symlinkSync(path.join(WEB, 'node_modules'), path.join(web, 'node_modules'), 'dir');
    const version = () => {
      const r = spawnSync(process.execPath, ['--input-type=module', '-e', `import(${JSON.stringify(path.join(web, 'src/assets.js'))}).then((m) => console.log(m.assetVersion()))`], { encoding: 'utf8' });
      assert.equal(r.status, 0, r.stderr);
      return r.stdout.trim();
    };
    assert.equal(version(), ASSET_VERSION, 'the copy hashes the same as the real tree');
    // Not covered on purpose: the catalogue and images are served unversioned and revalidated.
    writeFileSync(path.join(web, 'assets/og.png'), 'changed');
    assert.equal(version(), ASSET_VERSION);
    const seen = new Set([ASSET_VERSION]);
    for (const [file, change] of [
      ['assets/site.css', (f) => appendFileSync(f, ' ')],
      ['assets/js/share.js', (f) => appendFileSync(f, '\n')],
      ['src/lib/listcode.js', (f) => writeFileSync(f, readFileSync(f, 'utf8').replace('96', '97'))],
      ['src/lib/new-helper.js', (f) => writeFileSync(f, 'export {};\n')],
    ]) {
      change(path.join(web, file));
      const v = version();
      assert.match(v, /^[0-9a-f]{10}$/);
      assert.equal(seen.has(v), false, file + ' changed but the folder name did not');
      seen.add(v);
    }
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

test('QA launch: the suggestion mailto carries only the subject and body, however hostile the text', () => {
  const nasty = [
    'Flush & clean?cc=evil@example.com#frag',
    'x\r\nBcc: evil@example.com\r\nSubject: hi',
    'x&to=evil@example.com&bcc=evil@example.com&body=replaced',
    '100% sure %0D%0ABcc:evil@example.com',
    'Check the "smoke" <alarms> ’s café 🔥 ‮ reversed',
    'javascript:alert(1)',
  ];
  for (const what of nasty) {
    const text = suggestionText({ kind: 'fix', what, often: what, source: what, name: what, topic: 'smoke-alarms' });
    const href = suggestionMailto(SITE.contactEmail, text);
    assert.match(href, /^mailto:[^?]+\?subject=[^&]*&body=[^&#]*$/, href);
    const u = new URL(href);
    assert.equal(u.protocol, 'mailto:');
    assert.equal(u.pathname, SITE.contactEmail);
    assert.deepEqual([...u.searchParams.keys()], ['subject', 'body']);
    assert.equal(decodeURIComponent(href.match(/subject=([^&]*)/)[1]), SUGGEST_SUBJECT);
    assert.equal(decodeURIComponent(href.split('&body=')[1]), text.replace(/\r?\n/g, '\r\n'));
    // RFC 6068: no raw characters outside the safe set.
    assert.equal(/[^A-Za-z0-9\-_.!~*'()%:@?=&]/.test(href), false, href);
  }
});

test('QA launch: share tags are absolute, match the page, and point at a real 1200 by 630 image', () => {
  const dir = mkdtempSync(path.join(tmpdir(), 'qa-og-'));
  try {
    build(dir);
    for (const p of pages) {
      const meta = (attr, name) => [...p.html.matchAll(new RegExp(`<meta ${attr}="${name}" content="([^"]*)">`, 'g'))].map((m) => m[1]);
      const [img] = meta('property', 'og:image');
      assert.equal(meta('property', 'og:image').length, 1, p.path);
      assert.ok(img.startsWith(SITE.origin + '/') && SITE.origin.startsWith('https://'), p.path + ' ' + img);
      assert.deepEqual(meta('name', 'twitter:image'), [img], p.path);
      const file = path.join(dir, new URL(img).pathname);
      const png = readFileSync(file);
      assert.deepEqual([png.readUInt32BE(16), png.readUInt32BE(20)], [1200, 630]);
      const canonical = p.html.match(/<link rel="canonical" href="([^"]+)">/);
      const ogUrl = meta('property', 'og:url');
      if (canonical) assert.deepEqual(ogUrl, [canonical[1]], p.path);
      else assert.deepEqual(ogUrl, [], p.path + ': no og:url without a canonical');
      for (const u of [...ogUrl, ...meta('property', 'og:image')]) assert.ok(/^https:\/\/[^/]+\//.test(u), u);
      assert.deepEqual(meta('name', 'twitter:description'), meta('property', 'og:description'), p.path);
    }
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});

// The workflow lives outside web/ and is not on main yet (adding it is Tim's call), so this
// check runs only when the file is there.
const SOURCE_LINKS_YML = path.join(WEB, '../.github/workflows/source-links.yml');
test('QA launch: the Source links workflow has least permissions, no secrets, trusted actions and no fork-PR trigger', { skip: !existsSync(SOURCE_LINKS_YML) && 'workflow not in this branch' }, () => {
  const yml = readFileSync(SOURCE_LINKS_YML, 'utf8');
  const code = yml.replace(/^\s*#.*$/gm, '');
  assert.match(code, /^permissions:\s*\n\s+contents: read\s*\n(?!\s+\w)/m, 'top-level read-only token');
  assert.equal((code.match(/permissions:/g) || []).length, 1, 'no job widens the permissions');
  assert.equal(/pull_request_target|workflow_run|issue_comment|pull_request:/.test(code), false, 'no trigger a fork controls');
  assert.equal(/secrets\./.test(code), false);
  assert.equal(/\$\{\{\s*github\.event\./.test(code), false, 'no event text in run steps');
  for (const m of code.matchAll(/uses:\s*([^\s@]+)@(\S+)/g)) assert.match(m[1], /^actions\//, m[1] + ' is GitHub-owned');
  assert.match(code, /timeout-minutes:\s*\d+/);
});

test('QA launch: check-sources sorts statuses sensibly', () => {
  const u = 'https://www.example.gov/a/page';
  const row = (status, finalUrl = u) => verdict(u, { status, finalUrl, title: '', method: 'GET' }, null).outcome;
  assert.equal(row(200), 'ok');
  assert.equal(row(404), 'failed');
  assert.equal(row(410), 'failed');
  for (const s of [401, 403, 429, 500, 503]) assert.equal(row(s), 'blocked or flaky', String(s));
  assert.equal(row(404, 'https://www.example.gov/apology_objects/abuse-detection-apology.html'), 'blocked or flaky');
  const dns = Object.assign(new TypeError('fetch failed'), { cause: { code: 'ENOTFOUND' } });
  assert.equal(verdict(u, null, dns).outcome, 'failed');
  const timeout = Object.assign(new Error('t'), { name: 'TimeoutError' });
  assert.equal(verdict(u, null, timeout).outcome, 'blocked or flaky');
});

test('QA launch: check-sources does not pass a link that now lands somewhere else. QA: fails until check-sources flags a redirect to another site or to the home page (a moved or removed page)', () => {
  const u = 'https://www.example.gov/a/page';
  const row = (finalUrl) => verdict(u, { status: 200, finalUrl, title: '', method: 'GET' }, null).outcome;
  assert.equal(row('https://www.example.gov/a/page/'), 'ok', 'a trailing slash is the same page');
  assert.notEqual(row('https://parked-domains.example.net/'), 'ok', 'redirected to another site');
  assert.notEqual(row('https://www.example.gov/'), 'ok', 'redirected to the home page: the page was removed');
});

test('QA launch: "Last checked" appears on topics with a sourcesChecked date, and nowhere else', () => {
  // The original Source links run, plus the 41 topics Spec 22 checked on 16 Dec 2026.
  const dated = ['smoke-alarms', 'air-conditioning', 'water-leaks', 'water-heater', 'termites', 'clothes-dryer', 'rental-inspections',
    'rental-repairs', 'lease', 'car-registration', 'kids-teeth', 'school', 'growing-kids', 'pet-parasites', 'skin-checks', 'eye-tests',
    'check-ups', 'tax', 'bills', 'backups', 'accounts', 'updates',
    'garden-irrigation', 'outdoor-and-structure', 'garage-and-access', 'home-inventory', 'mold-damp', 'general-pest', 'pool-safety',
    'security', 'solar', 'evaporative-cooling', 'carpet-and-windows', 'house-cleaning', 'lawn-care', 'renter-sums-insured', 'rental-admin',
    'car-filters', 'car-other-service', 'car-battery-brakes', 'kids-online', 'kids-health-checks', 'kids-safety-gear', 'kids-care-admin',
    'kids-activities', 'child-restraints-expiry', 'kids-allergy-asthma', 'pet-dental', 'pet-heartworm', 'pet-care', 'pet-insurance',
    'hearing', 'heart-health', 'loans-savings', 'insurance-beneficiaries', 'insurance-cover', 'legal-documents', 'retirement-contributions',
    'retirement-beneficiaries', 'data-breaches', 'privacy-settings', 'account-renewals', 'device-lifecycle'];
  assert.equal(model.topics.length, 92);
  const shown = [];
  for (const t of model.topics) {
    const h = pages.find((p) => p.path === t.lead.path).html;
    const m = h.match(/<span data-sources-checked>Last checked <time datetime="(\d{4}-\d{2}-\d{2})">([A-Z][a-z]+ \d{1,2}, \d{4})<\/time>\.<\/span>/g) || [];
    assert.ok(m.length <= 1, t.id);
    if (m.length) shown.push(t.id);
    assert.equal((h.match(/Last checked/g) || []).length, m.length, t.id + ': no stray "Last checked"');
  }
  assert.deepEqual(shown.sort(), [...dated].sort());
  for (const p of pages) if (p.kind !== 'job') assert.equal(/Last checked|\[DATE\] ?\./.test(p.html.replace(/Last updated: \[DATE\]/g, '')), false, p.path);
});

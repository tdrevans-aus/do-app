// Checks every source link in the catalogue (topic sources[].url) from a machine that can
// reach them (GitHub Actions: .github/workflows/source-links.yml). For each distinct URL:
// HEAD first, then GET if HEAD fails or answers 403 or 405; redirects followed; a 20 second
// timeout; 2 tries; at most 4 requests at a time. Writes source-check.json and, when
// GITHUB_STEP_SUMMARY is set, a markdown table to the job summary.
// Exits 1 only for 404, 410 or a DNS failure. 403, 429, timeouts and redirects to a bot check
// page are "blocked or flaky". A page reached after a redirect to another site or to the home
// page is "moved, check by hand": it doesn't fail the run, but its topic isn't counted as checked.
// Usage: npm run check-sources [-- --catalogue <file>] [-- --out <file>]
import { readFileSync, writeFileSync, appendFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const WEB = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const DEFAULT_CATALOGUE = path.resolve(WEB, '../app/src/main/assets/catalogue/sysd.json');
const USER_AGENT = 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
const HEADERS = {
  'user-agent': USER_AGENT,
  accept: 'text/html,application/xhtml+xml,application/xml;q=0.9,application/pdf;q=0.8,*/*;q=0.7',
  'accept-language': 'en-US,en;q=0.9',
};

/** Every distinct source URL, with the topics that use it, in catalogue order. */
export function sourceUrls(catalogue) {
  const byUrl = new Map();
  for (const t of catalogue.topics || []) {
    for (const s of t.sources || []) {
      if (!byUrl.has(s.url)) byUrl.set(s.url, { url: s.url, labels: [], topics: [] });
      const e = byUrl.get(s.url);
      if (!e.topics.includes(t.id)) e.topics.push(t.id);
      if (!e.labels.includes(s.label)) e.labels.push(s.label);
    }
  }
  return [...byUrl.values()];
}

/** The text of the first <title> in an HTML page, tidied, or ''. */
export function pageTitle(html) {
  const m = String(html).match(/<title[^>]*>([\s\S]*?)<\/title>/i);
  if (!m) return '';
  return m[1].replace(/<[^>]+>/g, '').replace(/&amp;/g, '&').replace(/&#39;|&apos;/g, "'").replace(/&quot;/g, '"')
    .replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&nbsp;|&#160;/g, ' ').replace(/\s+/g, ' ').trim();
}

const DNS_CODES = new Set(['ENOTFOUND', 'EAI_AGAIN', 'EAI_NONAME', 'EAI_NODATA']);

/** The underlying error code from a fetch failure (undici puts it on cause). */
function errorCode(e) {
  if (e?.name === 'TimeoutError' || e?.name === 'AbortError' || e?.cause?.name === 'TimeoutError') return 'TIMEOUT';
  const code = e?.cause?.code || e?.code;
  if (typeof code === 'string') return code;
  // No code (for example too many redirects): keep the reason so the summary says something.
  const why = e?.cause?.message || e?.message;
  return why ? `${e?.name || 'Error'}: ${String(why).slice(0, 80)}` : e?.name || 'ERROR';
}

async function request(url, method, timeoutMs) {
  const res = await fetch(url, { method, headers: HEADERS, redirect: 'follow', signal: AbortSignal.timeout(timeoutMs) });
  let title = '';
  const type = res.headers.get('content-type') || '';
  if (method === 'GET' && /html/i.test(type)) {
    // Read at most about 256 KB, enough for the <head>.
    const reader = res.body.getReader();
    const chunks = [];
    let size = 0;
    while (size < 262144) {
      const { done, value } = await reader.read();
      if (done) break;
      chunks.push(value);
      size += value.length;
    }
    reader.cancel().catch(() => {});
    title = pageTitle(Buffer.concat(chunks.map((c) => Buffer.from(c))).toString('utf8'));
  } else if (res.body) {
    await res.body.cancel().catch(() => {});
  }
  return { status: res.status, finalUrl: res.url, contentType: type.split(';')[0].trim(), title, method };
}

/**
 * One URL: HEAD, then GET when HEAD fails or answers 403 or 405 (or any 4xx/5xx, as many
 * servers mishandle HEAD). Each step has `tries` tries. Returns the result row.
 */
export async function checkUrl(url, { timeoutMs = 20000, tries = 2 } = {}) {
  let last = null;
  let lastError = null;
  for (const method of ['HEAD', 'GET']) {
    for (let attempt = 1; attempt <= tries; attempt++) {
      try {
        last = await request(url, method, timeoutMs);
        lastError = null;
        // A HEAD that worked, and for GET a status worth keeping, ends the tries.
        if (last.status < 500 && last.status !== 429) break;
      } catch (e) {
        lastError = e;
        last = null;
        // A DNS failure won't change on a retry or with GET.
        if (DNS_CODES.has(errorCode(e))) return verdict(url, null, e);
      }
    }
    if (method === 'HEAD' && last && last.status < 400) {
      // Get the title with a GET when the page is HTML (HEAD has no body).
      if (/html/i.test(last.contentType)) {
        try {
          const page = await request(url, 'GET', timeoutMs);
          if (page.status < 400) return verdict(url, page, null);
        } catch {
          // Keep the HEAD result.
        }
      }
      return verdict(url, last, null);
    }
  }
  return verdict(url, last, lastError);
}

// Some sites answer a bot check with a redirect to an error page (FDA: a 404 at
// /apology_objects/abuse-detection-apology.html). That is a block, not a missing page.
const BOT_PAGE = /apology|abuse|captcha|challenge|bot-?detect|access-?denied/i;

export const MOVED = 'moved, check by hand';

const siteOf = (u) => u.hostname.replace(/^www\./, '');
const pathOf = (u) => u.pathname.replace(/\/+$/, '') || '/';

/**
 * A page that answered after a redirect to another site (a sold or parked domain) or to the
 * site's home page (how many sites "remove" a page) has moved: it may be gone. Other
 * redirects (http to https, www, a trailing slash, a new path on the same site) are fine.
 */
export function movedAway(url, finalUrl) {
  if (!finalUrl || finalUrl === url) return false;
  let from;
  let to;
  try {
    from = new URL(url);
    to = new URL(finalUrl);
  } catch {
    return false;
  }
  if (siteOf(from) !== siteOf(to)) return true;
  return pathOf(to) === '/' && pathOf(from) !== '/';
}

/**
 * Sorts a result into ok; failed (404, 410, DNS); moved, check by hand (an answer after a
 * redirect to another site or to the home page); or blocked or flaky (403, 429, timeouts,
 * 5xx, bot checks and the rest). Only failed fails the run.
 */
export function verdict(url, res, error) {
  if (!res) {
    const code = errorCode(error);
    const outcome = DNS_CODES.has(code) ? 'failed' : 'blocked or flaky';
    return { url, status: code === 'TIMEOUT' ? 'timeout' : code, outcome, finalUrl: '', title: '', method: '' };
  }
  let outcome = 'ok';
  const botPage = res.finalUrl && res.finalUrl !== url && BOT_PAGE.test(new URL(res.finalUrl).pathname);
  if ((res.status === 404 || res.status === 410) && !botPage) outcome = 'failed';
  else if (res.status >= 400) outcome = 'blocked or flaky';
  else if (movedAway(url, res.finalUrl)) outcome = MOVED;
  return { url, status: res.status, outcome, finalUrl: res.finalUrl, title: res.title, method: res.method };
}

/** Runs fn over items, at most `limit` at a time, keeping the order. */
export async function mapLimit(items, limit, fn) {
  const out = new Array(items.length);
  let next = 0;
  const workers = Array.from({ length: Math.min(limit, items.length) }, async () => {
    while (next < items.length) {
      const i = next++;
      out[i] = await fn(items[i], i);
    }
  });
  await Promise.all(workers);
  return out;
}

const cell = (s) => String(s ?? '').replace(/\|/g, '\\|').replace(/\n/g, ' ');

/** Topics whose every source came back ok (the ones that can carry a sourcesChecked date). */
export function topicsAllOk(rows) {
  const state = new Map();
  for (const r of rows) for (const t of r.topics || []) state.set(t, (state.get(t) ?? true) && r.outcome === 'ok');
  return [...state].filter(([, ok]) => ok).map(([t]) => t);
}

export function markdownTable(rows) {
  const counts = rows.reduce((acc, r) => ((acc[r.outcome] = (acc[r.outcome] || 0) + 1), acc), {});
  return [
    '## Source links',
    '',
    `${rows.length} URLs: ${counts.ok || 0} ok, ${counts.failed || 0} failed (404, 410 or DNS), ${counts[MOVED] || 0} moved (check by hand), ${counts['blocked or flaky'] || 0} blocked or flaky (403, 429, timeouts and server errors).`,
    '',
    `Topics with every source ok: ${topicsAllOk(rows).join(', ') || 'none'}.`,
    '',
    '| Result | Status | URL | Final URL | Page title | Topics |',
    '| --- | --- | --- | --- | --- | --- |',
    ...rows.map((r) => `| ${cell(r.outcome)} | ${cell(r.status)} | ${cell(r.url)} | ${cell(r.finalUrl && r.finalUrl !== r.url ? r.finalUrl : '')} | ${cell(r.title)} | ${cell(r.topics.join(', '))} |`),
    '',
  ].join('\n');
}

export async function checkSources({ catalogueFile = DEFAULT_CATALOGUE, outFile = path.join(WEB, 'source-check.json'), timeoutMs = 20000, tries = 2, concurrency = 4, summaryFile = process.env.GITHUB_STEP_SUMMARY } = {}) {
  const catalogue = JSON.parse(readFileSync(catalogueFile, 'utf8'));
  const urls = sourceUrls(catalogue);
  const rows = await mapLimit(urls, concurrency, async (u) => ({ ...(await checkUrl(u.url, { timeoutMs, tries })), labels: u.labels, topics: u.topics }));
  const report = { checkedAt: new Date().toISOString(), catalogueVersion: catalogue.catalogueVersion ?? null, total: rows.length, topicsAllOk: topicsAllOk(rows), results: rows };
  writeFileSync(outFile, JSON.stringify(report, null, 2) + '\n');
  const table = markdownTable(rows);
  if (summaryFile) appendFileSync(summaryFile, table + '\n');
  return { rows, table, failed: rows.filter((r) => r.outcome === 'failed') };
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const arg = (name) => {
    const i = process.argv.indexOf('--' + name);
    return i > 0 ? process.argv[i + 1] : undefined;
  };
  const { rows, table, failed } = await checkSources({
    catalogueFile: arg('catalogue') ? path.resolve(arg('catalogue')) : undefined,
    outFile: arg('out') ? path.resolve(arg('out')) : undefined,
    timeoutMs: arg('timeout') ? Number(arg('timeout')) : undefined,
  });
  console.log(table);
  console.log(`${rows.length} checked; ${failed.length} failed.`);
  if (failed.length) process.exitCode = 1;
}

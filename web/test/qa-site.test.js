// Pricing (3 Dec 2026): updated by the website build agent. Tim decided the website never
// mentions the free limit, the pricing line included, so "the free limit appears only in the
// home pricing line" now checks that it appears nowhere, with the new pricing line pinned.
// Store badges (3 Dec 2026): updated by the website build agent. The Play badge placeholder is
// replaced by Google's official badge (Tim's request), so "placeholders are visibly marked" now
// checks the real badge link instead of the dashed placeholder.
// Launch prep (3 Dec 2026): updated by the website build agent where the launch work changed
// what a check pinned. (1) "placeholders are visibly marked": privacy and terms are now
// drafts for Tim's review, marked by an HTML comment (as the coordinator asked) instead of a
// visible note; "Last checked" is rendered from the optional per-topic sourcesChecked date
// and hidden without it, instead of the "[DATE]" placeholder; the suggest page sends by email
// (a mailto: link with the address shown) instead of "doesn't send anything yet". (2) The CSP
// check accepts scripts from the fingerprinted folder /assets/v/<hash>/js/ (long caching).
// Spec 17 (2 Dec 2026): updated by the website build agent, only where Spec 17 changed what a
// check pinned. (1) Every topic now has a Sources section of example links (Spec 17 A.3 and
// D.2, health topics included), so the two outbound-link checks leave that section out and
// check it holds only plain <a> links. (2) src/lib/regions.js is removed (Spec 17 D.5), so
// the dash check reads the new assets/js/share.js in its place. The checks are otherwise
// unchanged.
// QA: independent checks of the generated pages, the CSP and the Vercel settings.
// Reads the catalogue directly and checks the HTML that renderSite() produces.
import { test } from 'node:test';
import { unbrandDo } from '../src/brand.js';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { loadModel, loadJson, CATALOGUE_PATH } from '../src/catalogue.js';
import { renderSite } from '../src/build.js';
import { notFoundPage } from '../src/pages.js';
import { howText } from '../src/lib/text.js';

const catalogue = loadJson(CATALOGUE_PATH);
const model = loadModel();
// Wording checks read "Do" as the plain word; test/brand.test.js checks the wordmark markup.
const pages = renderSite(model).map((p) => ({ ...p, html: unbrandDo(p.html) }));
const byPath = new Map(pages.map((p) => [p.path, p]));
const vercel = JSON.parse(readFileSync(new URL('../vercel.json', import.meta.url), 'utf8'));
const css = readFileSync(new URL('../assets/site.css', import.meta.url), 'utf8');
const ORIGIN = 'https://do.evansappstudio.co.uk';

const unescape = (s) => s.replace(/&#39;/g, "'").replace(/&quot;/g, '"').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&amp;/g, '&');
const mainOf = (h) => h.slice(h.indexOf('<main'), h.indexOf('</main>'));
const visible = (h) => unescape(h.replace(/<script[\s\S]*?<\/script>/g, ' ').replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' '));
const meta = (h, attr, name) => unescape((h.match(new RegExp('<meta ' + attr + '="' + name + '" content="([^"]*)"')) || [])[1] || '');
const ld = (h) => [...h.matchAll(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/g)].map((m) => JSON.parse(m[1]));
// Spec 17: the Sources section (example links, plain <a> navigation only) is checked on its own.
const SOURCES = /<section class="prose" aria-labelledby="sources-h" data-sources>[\s\S]*?<\/section>/;
const withoutSources = (h) => {
  const m = h.match(SOURCES);
  if (m) assert.equal(/\ssrc="/.test(m[0]), false, 'sources load nothing');
  return h.replace(SOURCES, ' ');
};
// Spec 11b: each job's own tickbox with a slider slot is on its topic page (in the aside or on its job card).
const addIds = (h) => [...mainOf(h).matchAll(/<li class="job-row" data-row><div class="job"><input type="checkbox" id="cb-(?:aside|card)-[^"]+" data-item="([^"]+)"/g)].map((m) => m[1]);

test('QA: every catalogue item has exactly one tickbox with a slider on its own page, and none on other job pages', () => {
  const seen = new Map();
  for (const p of pages) for (const id of addIds(p.html)) seen.set(id, [...(seen.get(id) || []), p.path]);
  for (const item of catalogue.items) {
    assert.deepEqual(seen.get(item.id), [model.byId.get(item.id).path], item.id);
  }
  assert.equal(seen.size, catalogue.items.length);
});

test('QA: each area page lists exactly the items whose areas include it, each once', () => {
  for (const area of model.areas) {
    const h = byPath.get(area.path).html;
    const ids = [...h.matchAll(new RegExp(`id="cb-${area.id}-[^"]+" data-item="([^"]+)"`, 'g'))].map((m) => m[1]);
    const want = catalogue.items.filter((i) => i.areas.includes(area.id)).map((i) => i.id).sort();
    assert.deepEqual([...ids].sort(), want, area.id);
    const topics = [...mainOf(h).matchAll(/<h2><a href="\/stuff-you-should-do\/([^/]+)\/">/g)].map((m) => m[1]);
    assert.equal(new Set(topics).size, topics.length, area.id + ' topic shown twice');
  }
});

test('QA: every sentence of every why is shown on its topic page (safety lines are not dropped)', () => {
  for (const item of catalogue.items) {
    const text = visible(mainOf(byPath.get(model.byId.get(item.id).path).html));
    for (const s of item.why.match(/[^.!?]+[.!?]+/g)) assert.ok(text.includes(s.trim()), item.id + ': ' + s.trim());
  }
});

test('QA: health pages have no outbound links and say to ask a health professional', () => {
  for (const t of model.topics.filter((x) => x.items.some((i) => i.health))) {
    const h = byPath.get(t.lead.path).html;
    const main = withoutSources(mainOf(h));
    assert.equal(/href="(https?:)?\/\//.test(main), false, t.id);
    assert.equal(/href="(do|mailto|tel):/.test(main), false, t.id);
    assert.match(visible(main), /ask your doctor or health professional/i, t.id);
    for (const i of t.items) assert.match(i.why, /doctor|dentist|optometrist|pharmac|nurse/i, i.id);
  }
});

test('QA: no em or en dashes anywhere in the built text, the client catalogue or the scripts', () => {
  const files = ['assets/js/site.js', 'assets/js/mylist.js', 'assets/js/landing.js', 'assets/js/store.js', 'src/lib/text.js', 'assets/js/share.js', 'src/lib/listcode.js', 'assets/site.css'];
  for (const p of [...pages, { path: '404', html: notFoundPage(model) }]) assert.equal(/[\u2013\u2014]|&mdash;|&ndash;/.test(p.html), false, p.path);
  for (const f of files) assert.equal(/[\u2013\u2014]/.test(readFileSync(new URL('../' + f, import.meta.url), 'utf8')), false, f);
  assert.equal(/[\u2013\u2014]/.test(JSON.stringify(catalogue)), false, 'catalogue');
});

test('QA: placeholders are visibly marked (privacy, terms, sources, Play badge)', () => {
  // Launch prep: privacy and terms are drafts marked by a comment; "Last checked" follows sourcesChecked.
  assert.equal(/<!-- DRAFT/.test(byPath.get('/privacy/').html), false, 'privacy approved 5 Dec 2026');
  assert.equal(/<!-- DRAFT/.test(byPath.get('/terms/').html), false, 'terms approved 5 Dec 2026');
  for (const t of model.topics) {
    const h = byPath.get(t.lead.path).html;
    if (t.sourcesChecked) assert.ok(h.includes('<time datetime="' + t.sourcesChecked + '">'), t.id);
    else assert.equal(/Last checked/.test(h), false, t.id);
  }
  const play = pages.flatMap((p) => [...p.html.matchAll(/<a class="play-badge"[^>]*>[\s\S]*?<\/a>/g)].map((m) => m[0]));
  assert.ok(play.length >= 2);
  for (const a of play) assert.match(a, /<img src="\/assets\/v\/[0-9a-f]{10}\/badges\/google-play-badge\.png" alt="Get it on Google Play"/);
  assert.equal(pages.some((p) => /data-placeholder="google-play-badge"/.test(p.html)), false);
  assert.match(byPath.get('/suggest/').html, /<a href="mailto:([^"?]+)\?subject=[^"]*" data-mailto>\1<\/a>/);
});

test('QA: titles and meta descriptions are present and unique; canonical and og:url match the page', () => {
  const titles = new Map();
  const descs = new Map();
  for (const p of pages) {
    const title = unescape(p.html.match(/<title>([^<]*)<\/title>/)[1]);
    const desc = meta(p.html, 'name', 'description');
    assert.ok(title.length > 5 && desc.length > 30, p.path);
    assert.ok(!titles.has(title), 'duplicate title ' + title + ' on ' + p.path + ' and ' + titles.get(title));
    assert.ok(!descs.has(desc), 'duplicate description on ' + p.path);
    titles.set(title, p.path);
    descs.set(desc, p.path);
    assert.equal(p.html.match(/<link rel="canonical" href="([^"]+)">/)[1], ORIGIN + p.path);
    assert.equal(meta(p.html, 'property', 'og:url'), ORIGIN + p.path);
    assert.equal(meta(p.html, 'property', 'og:title'), title);
  }
});

test('QA: JSON-LD parses, uses schema.org types, and breadcrumbs point at real pages. QA: fails until topic pages get their area path (topic.area has no path)', () => {
  for (const p of pages) {
    for (const d of ld(p.html)) {
      assert.equal(d['@context'], 'https://schema.org', p.path);
      if (d['@type'] === 'BreadcrumbList') {
        for (const e of d.itemListElement) assert.ok(byPath.has(e.item.replace(ORIGIN, '')), e.item);
      }
      assert.equal(d['@type'] === 'HowTo', false, 'HowTo is not used: no step content to back it');
    }
  }
});

test('QA: the visible breadcrumb on every topic page links to its area page. QA: fails until topic.area has a path (src/catalogue.js)', () => {
  const bad = [];
  for (const t of model.items) {
    const h = byPath.get(t.path).html;
    const crumbs = h.match(/<nav class="crumbs"[\s\S]*?<\/nav>/)[0];
    const hrefs = [...crumbs.matchAll(/href="([^"]*)"/g)].map((m) => m[1]);
    const want = ['/stuff-you-should-do/', model.areas.find((a) => a.id === t.category).path];
    if (JSON.stringify(hrefs) !== JSON.stringify(want)) bad.push(t.id + ': ' + JSON.stringify(hrefs));
  }
  assert.deepEqual(bad, []);
});

test('QA: no empty or "undefined" links anywhere (the link checker skips them). QA: fails until topic.area has a path', () => {
  const bad = [];
  for (const p of pages) for (const m of p.html.matchAll(/\s(href|src)="(|[^"]*undefined[^"]*)"/g)) bad.push(p.path + ' ' + m[0].trim());
  assert.deepEqual(bad.length, 0, bad.slice(0, 3).join('; ') + (bad.length ? ' ... (' + bad.length + ' in all). QA: fails until topic.area has a path' : ''));
});

test('QA: FAQPage questions are shown on the page (Google requires FAQ content to be visible). QA: fails until multi-job topic pages show each question, or drop FAQPage there', () => {
  const missing = [];
  for (const t of model.items) {
    const h = byPath.get(t.path).html;
    const faq = ld(h).find((d) => d['@type'] === 'FAQPage');
    assert.ok(faq, t.id);
    const text = visible(mainOf(h));
    for (const q of faq.mainEntity) if (!text.includes(q.name)) missing.push(t.id + ': ' + q.name);
  }
  assert.deepEqual(missing, []);
});

test('QA: sitemap lists every indexable page once, with its final (trailing slash) URL', () => {
  const sm = pages.filter((p) => p.sitemap).map((p) => p.path);
  const indexable = pages.filter((p) => !/name="robots" content="noindex"/.test(p.html)).map((p) => p.path);
  assert.deepEqual([...sm].sort(), [...indexable].sort());
  for (const p of sm) assert.match(p, /\/$/);
  assert.equal(sm.some((p) => p.startsWith('/l/')), false);
  assert.equal(model.items.length + model.areas.length + 6, sm.length);
});

test('QA: CSP allows the site itself only, and the pages need nothing it blocks', () => {
  const csp = vercel.headers.find((h) => h.source === '/(.*)').headers.find((x) => x.key === 'Content-Security-Policy').value;
  const dir = Object.fromEntries(csp.split(';').map((s) => s.trim().split(/\s+/)).map(([k, ...v]) => [k, v]));
  for (const k of ['default-src', 'script-src', 'style-src', 'font-src', 'connect-src']) assert.deepEqual(dir[k], ["'self'"], k);
  assert.deepEqual(dir['object-src'], ["'none'"]);
  assert.deepEqual(dir['frame-ancestors'], ["'none'"]);
  for (const p of [...pages, { path: '404', html: notFoundPage(model) }]) {
    const h = p.html;
    for (const m of h.matchAll(/<script([^>]*)>([\s\S]*?)<\/script>/g)) {
      const attrs = m[1];
      if (/src="/.test(attrs)) assert.match(attrs, /src="\/assets\/v\/[0-9a-f]{10}\/js\/[\w-]+\.js"/, p.path);
      else assert.match(attrs, /type="application\/(ld\+)?json"/, p.path + ': inline executable script');
    }
    assert.equal(/<style[\s>]/.test(h), false, p.path + ': <style> blocked by style-src');
    assert.equal(/\sstyle="/.test(h), false, p.path + ': style attribute blocked by style-src');
    assert.equal(/\son[a-z]+="/.test(h), false, p.path + ': inline event handler');
    for (const m of withoutSources(h).matchAll(/(?:href|src)="(https?:)?\/\/([^/"]+)/g)) {
      assert.ok(m[2] === 'do.evansappstudio.co.uk' || m[2] === 'play.google.com', p.path + ' links to ' + m[2]);
    }
    for (const m of h.matchAll(/<link [^>]*href="([^"]+)"/g)) assert.ok(m[1].startsWith('/') || m[1].startsWith(ORIGIN), m[1]);
  }
  for (const m of css.matchAll(/url\(([^)]+)\)/g)) assert.match(m[1], /^['"]?(\/|data:)/, 'CSS url ' + m[1]);
  assert.equal(/@import/.test(css), false);
});

test('QA: browser scripts write only to localStorage and fetch only the site', () => {
  const dir = new URL('../assets/js/', import.meta.url);
  for (const f of readdirSync(dir)) {
    const js = readFileSync(new URL(f, dir), 'utf8');
    assert.equal(/document\.cookie|sessionStorage|indexedDB|sendBeacon|XMLHttpRequest|WebSocket/.test(js), false, f);
    for (const m of js.matchAll(/fetch\(([^)]*)\)/g)) assert.match(m[1], /^'\//, f + ' fetches ' + m[1]);
    assert.equal(/\bgtag|google-analytics|plausible|umami|segment/i.test(js), false, f);
  }
});

test('QA: vercel.json serves /l/<code> with and without a trailing slash, and noindexes it', () => {
  assert.equal(vercel.trailingSlash, true);
  const dests = vercel.rewrites.filter((r) => r.source.startsWith('/l/')).map((r) => [r.source, r.destination]);
  assert.deepEqual(dests.sort(), [['/l/:code', '/l/index.html'], ['/l/:code/', '/l/index.html']]);
  assert.ok(vercel.headers.some((h) => h.source === '/l/(.*)' && h.headers.some((x) => x.key === 'X-Robots-Tag' && x.value === 'noindex')));
  assert.equal(vercel.outputDirectory, 'dist');
});

test('QA: the 404 page is not given a canonical URL of /404. QA: fails until notFoundPage drops its canonical', () => {
  assert.equal(/rel="canonical"/.test(notFoundPage(model)), false);
});

/* ---------- Spec 17 QA (2 Dec 2026, against 0b4658f) ---------- */

const TRACKING = /^(utm_|fbclid$|gclid$|mc_|_ga$|ref$|ref_src$|igshid$|si$|cmp$|cid$)/i;
const topicPage = (t) => byPath.get(model.topicMap.get(t.id).lead.path).html;

test('QA Spec 17: every topic shows its catalogue sources, in order, as safe https links with no tracking', () => {
  for (const t of catalogue.topics) {
    const h = topicPage(t);
    const section = h.match(SOURCES);
    assert.ok(section, t.id + ' has a Sources section');
    const links = [...section[0].matchAll(/<a ([^>]*)>([^<]*)<\/a>/g)].map((m) => ({ attrs: m[1], text: unescape(m[2]) }))
      .filter((l) => !/href="\/suggest\//.test(l.attrs));
    assert.deepEqual(links.map((l) => l.text), t.sources.map((s) => s.label), t.id + ' labels in order');
    t.sources.forEach((s, i) => {
      const href = unescape(links[i].attrs.match(/href="([^"]*)"/)[1]);
      assert.equal(href, s.url, t.id);
      const u = new URL(href);
      assert.equal(u.protocol, 'https:', href);
      assert.equal(u.username + u.password, '', href);
      assert.equal([...u.searchParams.keys()].filter((k) => TRACKING.test(k)).length, 0, href + ' tracking parameter');
      assert.match(links[i].attrs, /rel="[^"]*\bnoopener\b[^"]*\bnoreferrer\b|rel="[^"]*\bnoreferrer\b[^"]*\bnoopener\b/, href + ' rel');
      if (/target=/.test(links[i].attrs)) assert.match(links[i].attrs, /target="_blank"/, href);
      assert.equal(/\son[a-z]+=|javascript:/i.test(links[i].attrs), false, href);
    });
    if (/^Advice varies by place; check your local /.test(t.sourcesNote || '')) {
      assert.ok(t.sources.length >= 2 && t.sources.length <= 3, t.id + ' has 2 or 3 sources');
      assert.match(visible(section[0]), /Advice varies by place; check your local /, t.id);
    } else {
      assert.ok(t.sourcesNote || t.sources.length, t.id + ' has a note or sources');
    }
  }
});

test('QA Spec 17: health topics link only to public health, government or professional bodies (nothing that can sell)', () => {
  const ok = /(\.gov|\.gov\.uk|\.gov\.au|\.nhs\.uk|\.org)$/;
  for (const t of catalogue.topics) {
    const items = catalogue.items.filter((i) => i.topic.id === t.id);
    if (!items.some((i) => i.health)) continue;
    for (const s of t.sources) assert.match(new URL(s.url).hostname, ok, t.id + ' ' + s.url);
    for (const i of items) assert.equal(i.link, null, i.id + ' keeps no item link');
  }
});

test('QA Spec 17: each topic page shows each job\'s default, and the FAQ answer starts with what is shown', () => {
  for (const job of model.items) {
    const t = { id: job.id, items: [job] };
    const h = byPath.get(job.path).html;
    const text = visible(mainOf(h));
    const faq = ld(h).find((d) => d['@type'] === 'FAQPage');
    assert.equal(faq.mainEntity.length, t.items.length, t.id);
    t.items.forEach((item, i) => {
      if (item.oneOff) assert.ok(text.includes(howText(item)), t.id + ' shows ' + howText(item));
      else {
      const f = JSON.parse(readFileSync(new URL('../catalogue/frequencies.json', import.meta.url), 'utf8')).frequencies.find((x) => x.key === item.every);
      assert.match(text, new RegExp(f.label.replace(/ /g, '\\s'), 'i'), t.id + ' shows ' + f.label);
      }
      const q = faq.mainEntity[i];
      assert.ok(text.includes(q.name), t.id + ': FAQ question not visible: ' + q.name);
      const answerHead = q.acceptedAnswer.text.split('.')[0];
      assert.ok(text.includes(answerHead), t.id + ': FAQ answer "' + answerHead + '" not visible');
    });
  }
});

test('QA Spec 17: no region text, picker or data anywhere on the built site', () => {
  const words = /Where you live|Showing rules for|local rules for|Set up for|Somewhere else|Using [A-Z][a-z]+ rules|data-region|do\.region|timeZone|regions\.js/;
  for (const p of [...pages, { path: '404', html: notFoundPage(model) }]) assert.equal(words.test(p.html), false, p.path + ': ' + (p.html.match(words) || [])[0]);
  const dir = new URL('../assets/js/', import.meta.url);
  for (const f of readdirSync(dir)) assert.equal(/region|timeZone|resolvedOptions/i.test(readFileSync(new URL(f, dir), 'utf8').replace(/\/\/.*|\/\*[\s\S]*?\*\//g, '')), false, f);
  for (const item of catalogue.items) for (const k of ['localRules', 'rulesVary', 'regions', 'hiddenIn']) assert.equal(k in item, false, item.id + ' ' + k);
});

test('QA Spec 17 (as changed 3 Dec 2026): the free limit appears nowhere, the home pricing line included', () => {
  const limit = /\b(5|five)\b[^.]{0,40}\b(free|reminders?|active|pre-?tick|slots?)\b|\b(free|pre-?tick)[^.]{0,30}\b(5|five)\b|\bfree limit\b|\bA\$/i;
  const hits = [];
  for (const p of pages) {
    const text = visible(p.html);
    const m = text.match(limit);
    if (m) hits.push(p.path + ': ' + m[0]);
  }
  assert.deepEqual(hits, []);
  assert.match(byPath.get('/').html, /data-pricing-line>Free to download\. Stuff You Should Do is always free\.</);
});

test('QA Spec 17: customer-facing text is US English (no tyre, colour, rego, licence, organise, centre, favour, metre, cheque, kerb, aluminium)', () => {
  const au = /\b(tyres?|colou?rs?(?<!colors?)|rego|licences?|organis\w*|centres?|favou?rs?(?<!favors?)|metres?|cheques?|kerbs?|aluminium|mum|petrol|ute|bushfire|GP|Medicare|superannuation)\b/;
  const hits = [];
  for (const p of pages) {
    const text = visible(p.html.replace(/<script[\s\S]*?<\/script>/g, ' ')).replace(/Western Australia/, '');
    const m = text.match(au);
    if (m) hits.push(p.path + ': ' + m[0]);
  }
  for (const item of catalogue.items) for (const f of ['title', 'why', 'recommendNote']) {
    const m = String(item[f] || '').match(au);
    if (m) hits.push(item.id + '.' + f + ': ' + m[0]);
  }
  assert.deepEqual(hits, []);
});

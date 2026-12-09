// Spec 17 website checks (no location, frequency choices, sources, US English, the 5 only in
// the pricing line, and the section F fixes), on the pages renderSite() builds and the
// browser scripts. The browser behaviour is checked in scripts/e2e.js.
import { test } from 'node:test';
import { unbrandDo } from '../src/brand.js';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync, mkdtempSync, rmSync, existsSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { loadModel, loadJson, CATALOGUE_PATH, FREQUENCIES_PATH, GUIDE_PATH } from '../src/catalogue.js';
import { renderSite, clientCatalogue, build } from '../src/build.js';
import { notFoundPage } from '../src/pages.js';
import { howText, howTextFor, lessOften, choicesPhrase, intervalFor, frequencyIndex } from '../src/lib/text.js';
import { encodeList, decodeCode, choiceKey } from '../src/lib/listcode.js';

const catalogue = loadJson(CATALOGUE_PATH);
const frequencyFile = loadJson(FREQUENCIES_PATH);
const model = loadModel();
// Wording checks read "Do" as the plain word; test/brand.test.js checks the wordmark markup.
const pages = [...renderSite(model), { path: '/404', html: notFoundPage(model) }].map((p) => ({ ...p, html: unbrandDo(p.html) }));
const byPath = new Map(pages.map((p) => [p.path, p]));
// One page per job (Tim, 5 Dec 2026); each carries its job (p.item) and topic (p.topic).
const topicPages = pages.filter((p) => p.kind === 'job');
const JS_DIR = new URL('../assets/js/', import.meta.url);
const jsFiles = [
  ...readdirSync(JS_DIR).filter((f) => f.endsWith('.js')).map((f) => ['assets/js/' + f, readFileSync(new URL(f, JS_DIR), 'utf8')]),
  ...['text.js', 'listcode.js', 'suggest.js'].map((f) => ['src/lib/' + f, readFileSync(new URL('../src/lib/' + f, import.meta.url), 'utf8')]),
];

const unescape = (s) => s.replace(/&#39;/g, "'").replace(/&quot;/g, '"').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&amp;/g, '&');
const mainOf = (h) => h.slice(h.indexOf('<main'), h.indexOf('</main>'));
/** What a reader sees, plus the attributes and JSON-LD that search engines and screen readers read. */
function readerText(h) {
  const ld = [...h.matchAll(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/g)].map((m) => m[1]).join(' ');
  const attrs = [...h.matchAll(/\s(?:content|alt|aria-label|title|placeholder)="([^"]*)"/g)].map((m) => m[1]).join(' ');
  const text = h.replace(/<script[\s\S]*?<\/script>/g, ' ').replace(/<[^>]+>/g, ' ');
  return unescape(text + ' ' + attrs + ' ' + ld).replace(/https?:\/\/\S+/g, ' ').replace(/\s+/g, ' ');
}
/** The text inside quoted strings in a script (comments left out): what a script can show. */
function jsStrings(src) {
  const code = src.replace(/\/\*[\s\S]*?\*\//g, ' ').replace(/(^|[^:])\/\/.*$/gm, '$1');
  return [...code.matchAll(/'((?:[^'\\\n]|\\.)*)'|"((?:[^"\\\n]|\\.)*)"|`((?:[^`\\]|\\.)*)`/g)].map((m) => m[1] ?? m[2] ?? m[3]).join(' \n ');
}

/* ---------- 1. No location (Spec 17 D.1, D.5; AT 2 and 5) ---------- */

// Region picker, region panel and region data words. "where you live" alone is allowed (the
// catalogue says "if termites are a risk where you live", and privacy says we never ask it).
const REGION = /data-region|region-select|regionName|guessRegion|visibleIn|localise\(|do\.region|Where you live<|Where you live\b(?! is)|Showing rules for|Choose where you live|Set up for|Local rules vary|local rules we have|Local rules for|Using [A-Z]\w* rules|Western Australia:|New South Wales|regions\.js|topic-data|data-local|hiddenIn|localRules|rulesVary/;

test('Spec 17 AT 2: no region picker or region text in any built page', () => {
  for (const p of pages) {
    // The home footer names where the studio is; that is not about the visitor.
    const h = p.html.replace('Do is made by Evans App Studio, Perth, Western Australia.', '');
    const m = h.match(REGION);
    assert.equal(m, null, p.path + ': ' + (m && m[0]));
    assert.equal(/<select/.test(h), false, p.path + ' has a select in the page source (no region picker)');
  }
});

test('Spec 17 AT 2: no region code or text in the browser scripts, the shared lib or the browser catalogue', () => {
  assert.equal(existsSync(new URL('../src/lib/regions.js', import.meta.url)), false, 'regions.js is removed');
  for (const [f, src] of jsFiles) {
    const m = src.match(REGION) || src.match(/\bregion\b|\bREGION/i);
    assert.equal(m, null, f + ': ' + (m && m[0]));
  }
  const client = JSON.stringify(clientCatalogue(model));
  assert.equal(/region|localRules|hiddenIn|rulesVary/i.test(client), false);
  // And the built site: no regions.js copied, and no script mentions a region.
  const dir = mkdtempSync(path.join(tmpdir(), 'do-web-17-'));
  try {
    build(dir);
    const walk = (d) => readdirSync(d, { withFileTypes: true }).flatMap((e) => (e.isDirectory() ? walk(path.join(d, e.name)) : [path.join(d, e.name)]));
    const scripts = walk(path.join(dir, 'assets')).filter((f) => f.endsWith('.js'));
    assert.ok(scripts.some((f) => f.endsWith('/js/lib/listcode.js')), 'the scripts are in the build');
    assert.equal(scripts.some((f) => f.endsWith('regions.js')), false);
    for (const f of scripts) assert.equal(/\bregion/i.test(readFileSync(f, 'utf8')), false, f);
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});

test('Spec 17: the areas question stays on My list', () => {
  const h = byPath.get('/my-list/').html;
  assert.match(h, /What do you look after\?/);
  for (const a of model.areas) assert.ok(h.includes(`data-area="${a.id}"`), a.id);
});

/* ---------- 2 and 3. Frequency choices (Spec 17 D.3; AT 5) ---------- */

test('Spec 17: the browser catalogue carries the frequency table, each default and its choices', () => {
  const client = clientCatalogue(model);
  const keys = client.frequencies.map((f) => f.key);
  assert.deepEqual(keys, frequencyFile.frequencies.map((f) => f.key));
  client.frequencies.forEach((f, i) => assert.equal(f.index, i));
  for (const item of client.items) {
    const src = catalogue.items.find((i) => i.id === item.id);
    assert.equal(item.oneOff, !!src.oneOff, item.id);
    if (item.oneOff) {
      // Spec 11b: no frequency to carry, only how many days ahead the reminder is due.
      assert.equal(item.every, undefined, item.id);
      assert.equal(item.choices, undefined, item.id);
      assert.equal(item.remindDaysBefore, src.remindDaysBefore ?? 0, item.id);
      continue;
    }
    assert.equal(item.remindDaysBefore, null, item.id);
    assert.equal(item.every, src.every, item.id);
    assert.deepEqual(item.choices, src.choices, item.id);
    assert.equal(item.recommendNote, src.recommendNote || null, item.id);
    assert.ok(item.choices.includes(item.every), item.id);
    for (const c of item.choices) assert.ok(keys.includes(c), item.id + ' ' + c);
  }
});

test('Spec 17: wording for frequency choices', () => {
  const f = model.frequencies;
  const smoke = model.byId.get('home-smoke-alarm-test');
  assert.equal(howTextFor(smoke, '3months', f), 'Every 3 months');
  assert.equal(howTextFor(smoke, 'nonsense', f), 'Every month', 'unknown key falls back to the default');
  assert.equal(howTextFor(model.byId.get('health-dentist'), 'year', f), 'Every year, or as advised');
  assert.equal(howTextFor(model.byId.get('car-rego-renewal'), '2years', f), 'Every 2 years, on your due date');
  assert.deepEqual(intervalFor('2weeks', f), { every: 2, unit: 'WEEK' });
  assert.equal(frequencyIndex('3months', f), 4);
  assert.equal(frequencyIndex('fortnight', f), -1);
  // Less often: after the default in the item's choices (most to least often).
  assert.equal(lessOften(smoke, 'month'), false);
  assert.equal(lessOften(smoke, '3months'), true);
  const tires = model.byId.get('car-tyre-pressure');
  assert.equal(lessOften(tires, '2weeks'), false, 'more often is not less often');
  assert.equal(lessOften(tires, '2months'), true);
  assert.equal(lessOften(tires, 'week'), false, 'not one of its choices');
  assert.equal(choicesPhrase(smoke, f), 'every month, every 3 months, every 6 months or every year');
});

test('Spec 17: a non-default choice goes into the code and choiceKey reads it back; defaults stay out', () => {
  const f = model.frequencies;
  const keys = f.map((x) => x.key);
  const smoke = model.byId.get('home-smoke-alarm-test');
  const gfci = model.byId.get('home-safety-switch-test');
  const plain = encodeList({ ordinals: [smoke.ordinal, gfci.ordinal] });
  const chosen = encodeList({ ordinals: [smoke.ordinal, gfci.ordinal], choices: { [smoke.ordinal]: frequencyIndex('3months', f) } });
  assert.ok(chosen.length > plain.length);
  const r = decodeCode(chosen);
  assert.equal(r.ok, true);
  assert.equal(choiceKey(smoke, r.choices[smoke.ordinal], keys), '3months');
  assert.equal(choiceKey(gfci, r.choices[gfci.ordinal], keys), '3months', 'the default');
  // A choice that is not among the item's choices falls back to the default.
  assert.equal(choiceKey(smoke, frequencyIndex('week', f), keys), 'month');
});

test('Spec 17: My list has the "how often" pieces and handles a list too long for one code', () => {
  const h = byPath.get('/my-list/').html;
  assert.match(h, /data-chosen/);
  assert.match(h, /<p class="notice notice-error" data-too-long hidden role="alert"><\/p>/);
  const js = readFileSync(new URL('mylist.js', JS_DIR), 'utf8');
  // Spec 21: every [n] [unit] (assets/js/freq.js) replaced Spec 11b's slider; it saves the choice and shows the note.
  assert.match(js, /frequencyControl\(item, frequencies\)/);
  const freq = readFileSync(new URL('freq.js', JS_DIR), 'utf8');
  assert.match(freq, /item\.recommendNote/);
  assert.match(freq, /setChoice\(/);
  assert.match(freq, /type="number" class="freq-num"/);
  assert.equal(/type="range"/.test(freq), false, 'no slider');
  assert.match(js, /too long to fit in one code/);
  const store = readFileSync(new URL('store.js', JS_DIR), 'utf8');
  assert.match(store, /choices/);
  assert.match(store, /try \{[\s\S]*localStorage[\s\S]*\} catch/);
  // The encoder does refuse a list with every item and a choice for each (over 96 bytes).
  const all = {};
  for (const item of model.items) if (!item.oneOff) all[item.ordinal] = frequencyIndex(item.choices.find((c) => c !== item.every), model.frequencies);
  assert.throws(() => encodeList({ ordinals: model.items.map((i) => i.ordinal), choices: all }), /List too long/);
});

test('Spec 17: pre-ticks have no cap of 5 any more (Spec 17 E.4)', () => {
  const js = readFileSync(new URL('mylist.js', JS_DIR), 'utf8');
  assert.equal(/PRE_TICK_CAP|slice\(0, limit\)/.test(js), false);
});

test('the website pre-ticks nothing (Tim, 9 Dec 2026)', () => {
  const js = readFileSync(new URL('mylist.js', JS_DIR), 'utf8');
  assert.equal(/preTicked|pretick\(/.test(js), false);
});

/* ---------- 4. Topic pages (Spec 17 D.2) ---------- */

test('Spec 17: topic pages show each default frequency and the choices, matching the FAQ data', () => {
  for (const p of topicPages) {
    const main = mainOf(p.html);
    const faq = [...p.html.matchAll(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/g)].map((m) => JSON.parse(m[1])).find((d) => d['@type'] === 'FAQPage');
    for (const item of [p.item]) {
      if (item.oneOff) {
        const shown = unescape((main.match(new RegExp('data-how="' + item.id + '">([^<]+)<')) || [])[1] || '');
        assert.equal(shown, howText(item), item.id);
        assert.equal(main.includes('data-choices="' + item.id + '"'), false, item.id + ' has nothing to choose');
        const q = faq.mainEntity.find((e) => e.acceptedAnswer.text.endsWith(item.why));
        assert.equal(q.acceptedAnswer.text, howText(item) + '. ' + item.why, item.id + ' FAQ answer matches the page');
        continue;
      }
      const want = howText(item, intervalFor(item.every, model.frequencies));
      assert.equal(want, howText(item), item.id + ' interval matches its default');
      const shown = unescape((main.match(new RegExp('data-how="' + item.id + '">([^<]+)<')) || [])[1] || '');
      assert.equal(shown, want, item.id);
      // The slider shows the choices; the page no longer lists them (Tim, 5 Dec 2026).
      assert.equal(main.includes('data-choices="' + item.id + '"'), false, item.id + ' choices line');
      const q = faq.mainEntity.find((e) => e.acceptedAnswer.text.endsWith(item.why));
      assert.ok(q, item.id + ' in FAQ');
      assert.equal(q.acceptedAnswer.text, want + '. ' + item.why, item.id + ' FAQ answer matches the page');
      assert.ok(readerText(main).includes(item.why.split('. ')[0]), item.id + ' why shown');
    }
  }
});

test('Spec 17: every topic page has a Sources section from catalogue.topics, with its "check your local" line', () => {
  for (const t of catalogue.topics) {
    const lead = model.topicMap.get(t.id).lead;
    const p = byPath.get(lead.path);
    assert.ok(p, t.id);
    const section = p.html.match(/<section class="prose" aria-labelledby="sources-h" data-sources>[\s\S]*?<\/section>/)[0];
    const links = [...section.matchAll(/<a href="(https:[^"]+)" rel="noopener noreferrer">([^<]+)<\/a>/g)].map((m) => [unescape(m[1]), unescape(m[2])]);
    assert.deepEqual(links, t.sources.map((s) => [s.url, s.label]), t.id);
    if (/^Advice varies by place; check your local .+\.$/.test(t.sourcesNote)) {
      assert.ok(t.sources.length >= 2 && t.sources.length <= 3, t.id);
    } else {
      assert.ok(t.sourcesNote || t.sources.length, t.id + ' has a note or sources');
    }
    if (t.sourcesNote) assert.ok(unescape(section).includes(t.sourcesNote), t.id);
    assert.equal(/\[(Sources|Link|Source) to/.test(p.html), false, t.id + ' placeholder');
  }
});

test('Spec 17: renamed topics have pages under their new ids, the old ids are gone, and links follow', () => {
  const renamed = { tyres: 'tires', 'air-con': 'air-conditioning', 'hot-water': 'water-heater', 'contents-insurance': 'renters-insurance' };
  const hrefs = pages.flatMap((p) => [...p.html.matchAll(/href="([^"]+)"/g)].map((m) => m[1]));
  for (const [old, now] of Object.entries(renamed)) {
    assert.ok(byPath.has(model.topicMap.get(now).lead.path), now);
    assert.equal(byPath.has(GUIDE_PATH + old + '/'), false, old);
    assert.equal(hrefs.some((h) => h.includes(GUIDE_PATH + old + '/') || new RegExp('topic=' + old + '($|&)').test(h)), false, old + ' still linked');
  }
  assert.ok(hrefs.includes(model.topicMap.get('tires').lead.path), 'the car page links to tires');
});

/* ---------- 5. US English and pricing (Spec 17 D.4, E, F.4; AT 6 and 8) ---------- */

// Australian or British spellings and words that must not reach customers.
const NOT_US = /\b(tyres?|colours?|rego|licence|catalogue|organis\w*|favourit\w*|centre|metres?|behaviour|cheque|fortnight\w*|enrol(?!l)\w*|whilst|mum|programme|recognis\w*|realis\w*|personalis\w*|prioritis\w*|aluminium)\b/i;

test('Spec 17 AT 6: no "tyre", "colour", "rego" or other Australian spelling in customer-facing text', () => {
  for (const p of pages) {
    // Source link labels are other organisations' names.
    const m = readerText(p.html.replace(/<ul class="sources">[\s\S]*?<\/ul>/g, ' ')).match(NOT_US);
    assert.equal(m, null, p.path + ': ' + (m && m[0]));
  }
  for (const [f, src] of jsFiles) {
    const m = jsStrings(src).replace(/assets\/catalogue\.json/g, ' ').match(NOT_US);
    assert.equal(m, null, f + ': ' + (m && m[0]));
  }
  // And the check works.
  assert.match('Check the tyre pressures', NOT_US);
  assert.match('Pick a colour', NOT_US);
  assert.match('Renew the rego', NOT_US);
});

test('Spec 17: every page is US English: lang="en-US" and og:locale en_US', () => {
  for (const p of pages) {
    assert.match(p.html, /<html lang="en-US">/, p.path);
    assert.ok(p.html.includes('<meta property="og:locale" content="en_US">'), p.path);
  }
});

// Tim, 3 Dec 2026: the website never mentions the free limit, the pricing line included.
// Tim, 5 Dec 2026: the subscription is small print under the line, and the store shows the price.
const PRICING_LINE = 'Free to download. Stuff You Should Do is always free.';

test('Spec 17: the home page pricing line, no A$, and Google Play for the price', () => {
  const home = byPath.get('/').html;
  // Tim, 9 Dec 2026: no pricing section; the store shows the price.
  assert.equal(home.includes(PRICING_LINE) || /data-pricing-(line|note)/.test(home), false);
  for (const p of pages) assert.equal(/A\$|AUD|\$\s?\d/.test(readerText(p.html)), false, p.path + ' shows a price');
  for (const [f, src] of jsFiles) assert.equal(/A\$|\$\d/.test(jsStrings(src)), false, f);
});

test('Spec 17 AT 8 (as changed 3 Dec 2026): no page or script mentions a reminder limit, the pricing line included', () => {
  const LIMIT = /\b(5|five)\b[^.]{0,40}\b(free|active|reminders?|pre-?tick\w*|slots?)\b|\b(free|active|pre-?tick\w*|keep|up to|at most)\b[^.]{0,40}\b(5|five)\b|free limit|free tier|free for|active reminders|\blimit\w*\b[^.]{0,40}\breminders?\b|\breminders?\b[^.]{0,40}\blimit/i;
  let pricing = 0;
  for (const p of pages) {
    const text = readerText(p.html);
    pricing += text.split(PRICING_LINE).length - 1;
    const m = text.match(LIMIT);
    assert.equal(m, null, p.path + ': ' + (m && m[0]));
  }
  assert.equal(pricing, 0, 'the pricing line is gone (Tim, 9 Dec 2026)');
  for (const [f, src] of jsFiles) {
    const m = jsStrings(src).match(LIMIT);
    assert.equal(m, null, f + ': ' + (m && m[0]));
  }
  assert.match('so we pre-tick up to 5', LIMIT);
  assert.match('Free for 5 active reminders', LIMIT);
  assert.match('Keep 5 for free', LIMIT);
  assert.match('Your own reminders: 5 free, or go Unlimited.', LIMIT);
  assert.match('a limit on active reminders', LIMIT);
  assert.match('AI assistants are free for everyone', LIMIT);
  assert.equal(LIMIT.test(PRICING_LINE), false);
});

/* ---------- 6. Section F fixes ---------- */

test('Spec 17 F.1 and AT 8: "Build my list" stands apart from the search box, and comes first (Tim, 9 Dec 2026)', () => {
  const h = mainOf(byPath.get(GUIDE_PATH).html);
  const form = h.match(/<form class="search-row"[\s\S]*?<\/form>/)[0];
  assert.equal(form.includes('data-build-list'), false, 'not inside the search form');
  assert.match(form, /<button type="submit" class="btn btn-outline btn-lg" data-search-button>Search<\/button>/);
  const cta = h.match(/<section class="build-cta"[\s\S]*?<\/section>/)[0];
  assert.match(cta, /<h2 id="build-h" class="h-sub">Build your list in 30 seconds<\/h2>/);
  assert.match(cta, /<a class="btn btn-accent btn-lg" href="\/my-list\/" data-build-list>Start<\/a>/);
  assert.equal(/Not sure where to start/.test(h), false, 'the wizard is the place to start, not a fallback');
  assert.ok(h.indexOf(cta) + cta.length < h.indexOf(form), 'before the search form, in its own section');
  assert.ok(h.indexOf('Or find a job') > h.indexOf(cta) && h.indexOf('Or find a job') < h.indexOf(form));
  const css = readFileSync(new URL('../assets/site.css', import.meta.url), 'utf8');
  assert.match(css, /\.build-cta \{[^}]*padding: 24px;[^}]*background: var\(--amber-bg\)/);
});

test('Spec 17 F.2: the step pills are real buttons in a nav, not reached yet means disabled', () => {
  const h = byPath.get('/my-list/').html;
  const nav = h.match(/<nav aria-label="Steps">[\s\S]*?<\/nav>/)[0];
  const buttons = [...nav.matchAll(/<button type="button" class="step-pill" data-step-link="(\w+)" disabled>([^<]+)<\/button>/g)].map((m) => [m[1], m[2]]);
  assert.deepEqual(buttons, [['areas', '1. What you look after'], ['picks', '2. Your suggestions'], ['list', '3. Your list'], ['send', '4. Send to Do']]);
  const js = readFileSync(new URL('mylist.js', JS_DIR), 'utf8');
  assert.match(js, /setAttribute\('aria-current', 'step'\)/);
  assert.match(js, /b\.disabled = i > reached/);
});

test('Spec 17 F.3: a Share button with an inline share icon on My list and the list page, Copy code kept', () => {
  for (const path of ['/my-list/', '/l/']) {
    const h = byPath.get(path).html;
    const btn = h.match(/<button type="button" class="btn btn-on-dark" data-share>([\s\S]*?)<\/button>/);
    assert.ok(btn, path);
    assert.match(btn[1], /^<svg [^>]*aria-hidden="true" focusable="false">[\s\S]*<\/svg><span>Share<\/span>$/);
    assert.equal(/<img|<use|href=/.test(btn[1]), false, 'drawn inline, nothing loaded');
    assert.match(h, /data-copy="code">Copy code<\/button>/);
    assert.match(h, /data-copied role="status"/);
  }
  const share = readFileSync(new URL('share.js', JS_DIR), 'utf8');
  assert.match(share, /nav\.share\(data\)/);
  assert.match(share, /'Link copied'/);
  assert.match(share, /AbortError/);
});

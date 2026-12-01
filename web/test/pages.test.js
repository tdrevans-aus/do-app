import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, readFileSync, writeFileSync, rmSync, readdirSync, statSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { loadModel, buildModel, loadJson, CATALOGUE_PATH, ORDINALS_PATH, GUIDE_PATH } from '../src/catalogue.js';
import { renderSite, build, clientCatalogue } from '../src/build.js';
import { checkLinks } from '../scripts/check-links.js';
import { localise, visibleIn, guessRegion } from '../src/lib/regions.js';
import { howText, rangeText, questionFor, splitWhy, publicSource } from '../src/lib/text.js';

const model = loadModel();
const pages = renderSite(model);
const byPath = new Map(pages.map((p) => [p.path, p]));
const topicPages = pages.filter((p) => p.kind && p.kind.startsWith('topic'));

// The banned list from docs/catalogue/convert_sysd.py (Spec 15 AT-2 and its QA additions).
const BANNED_WORDS = ['rego', 'medicare', 'centrelink', 'super', 'superannuation', 'bushfire', 'bond', 'lodge',
  'council', 'logbook', 'australia', 'australian', 'your state', "state's", 'new south wales', 'victoria', 'victorian',
  'queensland', 'western australia', 'south australia', 'tasmania', 'tasmanian', 'northern territory',
  'australian capital territory', 'child health nurse', 'trustee service', 'tyre', 'tyres'];
const BANNED_EXACT = ['ATO', 'GP', 'CTP', 'NSW', 'VIC', 'Vic', 'QLD', 'Qld', 'WA', 'SA', 'TAS', 'Tas', 'ACT', 'NT'];
const esc = (w) => w.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
function bannedIn(text) {
  const lower = text.toLowerCase().replace(/[’]/g, "'");
  return [
    ...BANNED_WORDS.filter((w) => new RegExp('(?<![a-z])' + esc(w) + '(?![a-z])').test(lower)),
    ...BANNED_EXACT.filter((w) => new RegExp('(?<![A-Za-z])' + esc(w) + '(?![A-Za-z])').test(text)),
  ];
}

const decode = (s) => s.replace(/&#39;/g, "'").replace(/&quot;/g, '"').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&amp;/g, '&');

/** The shared (non-local) text a reader or search engine sees: local blocks and code removed. */
function sharedText(html) {
  const ld = [...html.matchAll(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/g)].map((m) => m[1]).join(' ').replace(/https:\/\/[^"]+/g, ' ');
  const visible = html
    .replace(/<!--local-->[\s\S]*?<!--\/local-->/g, ' ')
    .replace(/<script[\s\S]*?<\/script>/g, ' ')
    .replace(/<style[\s\S]*?<\/style>/g, ' ')
    .replace(/<[^>]+>/g, ' ');
  const attrs = [...html.replace(/<!--local-->[\s\S]*?<!--\/local-->/g, ' ').matchAll(/\s(?:content|alt|aria-label|title|placeholder)="([^"]*)"/g)].map((m) => m[1]).join(' ');
  // URLs (canonical, og:url) carry stable topic ids, not reading text.
  return decode(visible + ' ' + attrs + ' ' + ld).replace(/https?:\/\/\S+/g, ' ');
}

const mainOf = (html) => html.slice(html.indexOf('<main'), html.indexOf('</main>'));
const topicData = (html) => JSON.parse(html.match(/<script type="application\/json" id="topic-data">([\s\S]*?)<\/script>/)[1]);

test('the catalogue builds into the expected page set', () => {
  assert.equal(byPath.size, pages.length);
  assert.equal(topicPages.length, model.topics.length);
  assert.equal(pages.filter((p) => p.kind === 'area').length, 8);
  for (const p of ['/', GUIDE_PATH, '/my-list/', '/l/', '/suggest/', '/privacy/', '/terms/']) assert.ok(byPath.has(p), p);
});

test('every catalogue item appears on exactly one topic page', () => {
  for (const item of model.items) {
    const on = topicPages.filter((p) => topicData(p.html).items.some((i) => i.id === item.id));
    assert.equal(on.length, 1, item.id);
    const html = on[0].html;
    assert.ok(html.includes(`data-add="${item.id}"`), item.id + ' has its own add button');
    assert.ok(decode(html).includes(item.title), item.id + ' title shown');
    assert.ok(html.includes(`id="${item.id}"`), item.id + ' has an anchor');
  }
});

test('every topic is on its area page, and every area page lists only real topics', () => {
  for (const topic of model.topics) {
    const area = model.areas.find((a) => a.id === topic.category);
    const html = byPath.get(area.path).html;
    assert.ok(html.includes(`href="${topic.path}"`), topic.id + ' on ' + area.path);
  }
  for (const area of model.areas) {
    const html = byPath.get(area.path).html;
    for (const m of html.matchAll(/<h2><a href="([^"]+)">/g)) assert.ok(byPath.has(m[1]), m[1]);
    // Each line's add button covers exactly the jobs it lists for this area.
    for (const { topic, items } of area.topics) {
      assert.ok(html.includes(`data-add="${items.map((i) => i.id).join(' ')}"`), topic.id);
    }
  }
});

test('health items never show links (no outbound links, no "link to add" placeholders)', () => {
  const health = topicPages.filter((p) => p.topic.health);
  assert.ok(health.length > 0);
  for (const p of health) {
    const main = mainOf(p.html);
    assert.equal(/href="(https?:|\/\/)/.test(main), false, p.path + ' has an outbound link');
    assert.equal(/Link to add/.test(main), false, p.path);
  }
  for (const item of model.items.filter((i) => i.health)) {
    const page = topicPages.find((p) => topicData(p.html).items.some((i) => i.id === item.id));
    assert.equal(/href="https?:/.test(mainOf(page.html)), false);
  }
});

test('no Australian-only words in the shared text of guide, list and suggest pages', () => {
  const checked = pages.filter((p) => p.path.startsWith(GUIDE_PATH) || ['/my-list/', '/l/', '/suggest/', '/terms/'].includes(p.path));
  assert.ok(checked.length > 40);
  for (const p of checked) {
    const hits = bannedIn(sharedText(p.html));
    assert.deepEqual(hits, [], p.path + ': ' + hits.join(', '));
  }
});

test('local rules are on the page, but only inside the local markers', () => {
  const p = byPath.get(GUIDE_PATH + 'safety-switches/');
  const local = [...p.html.matchAll(/<!--local-->([\s\S]*?)<!--\/local-->/g)].map((m) => m[1]).join(' ');
  assert.ok(local.includes('New South Wales'));
  const data = topicData(p.html);
  assert.equal(data.items[0].localRules['AU-NSW'].interval.every, 6);
  assert.equal(JSON.stringify(data).includes('starter notes'), false, 'internal source notes stay out of the panel data');
  assert.equal(p.html.includes('starter notes'), false);
  assert.equal(data.items[0].localRules.AU.hasSource, true);
  assert.equal(data.items[0].localRules.AU.source, null);
  const roof = topicData(byPath.get(GUIDE_PATH + 'roof-gutters/').html).items.find((i) => i.id === 'home-roof-check');
  assert.match(roof.localRules.AU.source, /^WA Building and Energy/);
});

test('no em dashes in any page or script', () => {
  for (const p of pages) assert.equal(/\u2014|&mdash;/.test(p.html), false, p.path);
  const js = ['assets/js/site.js', 'assets/js/mylist.js', 'assets/js/landing.js', 'assets/js/store.js', 'src/lib/text.js', 'src/lib/regions.js'];
  for (const f of js) assert.equal(readFileSync(new URL('../' + f, import.meta.url), 'utf8').includes('\u2014'), false, f);
});

test('SEO: one h1, question titles, descriptions, canonical URLs, Open Graph, JSON-LD', () => {
  for (const p of pages) {
    assert.equal((p.html.match(/<h1[\s>]/g) || []).length, ({ '/my-list/': 3, '/l/': 2, '/suggest/': 2 })[p.path] || 1, p.path + ' h1 count (one per step or state; only one shows at a time)');
    assert.match(p.html, /<html lang="en-AU">/);
    const title = p.html.match(/<title>([^<]+)<\/title>/)[1];
    assert.ok(title.length > 5);
    const desc = decode(p.html.match(/<meta name="description" content="([^"]+)">/)[1]);
    assert.ok(desc.length > 30 && desc.length <= 160, p.path + ' description');
    assert.ok(p.html.includes(`<link rel="canonical" href="https://do.evansappstudio.co.uk${p.path}">`), p.path);
    for (const m of p.html.matchAll(/\s(?:href|src)="([^"]*)"/g)) assert.ok(m[1] && !m[1].includes('undefined'), p.path + ' bad link ' + m[1]);
    assert.ok(p.html.includes('<meta property="og:title"'), p.path);
    for (const m of p.html.matchAll(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/g)) JSON.parse(m[1]);
  }
  for (const p of topicPages) {
    const title = decode(p.html.match(/<title>([^<]+)<\/title>/)[1]);
    if (p.topic.items.length > 1) assert.equal(title, p.topic.name + ': what to do and how often', p.path);
    else assert.match(title, /^How often should you .+\?$/, p.path);
    const crumbs = p.html.match(/<nav class="crumbs"[\s\S]*?<\/nav>/)[0];
    assert.ok(crumbs.includes(`href="${p.topic.area.path}"`), p.path + ' breadcrumb');
    const faq = [...p.html.matchAll(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/g)].map((m) => JSON.parse(m[1])).find((d) => d['@type'] === 'FAQPage');
    assert.equal(faq.mainEntity.length, p.topic.items.length);
  }
  assert.ok(byPath.get('/l/').html.includes('<meta name="robots" content="noindex">'));
});

test('single-job and multi-job layouts', () => {
  const single = byPath.get(GUIDE_PATH + 'safety-switches/').html;
  assert.ok(single.includes('How often should you test your safety switches?</h1>'));
  assert.ok(single.includes('<p class="answer-big">Every 3 to 6 months</p>'));
  assert.ok(single.includes('Why it matters'));
  assert.ok(single.includes('Doing it safely'));
  assert.ok(single.includes('call a licensed electrician'));
  assert.ok(single.includes('data-style="single"'));
  const multi = byPath.get(GUIDE_PATH + 'smoke-alarms/').html;
  assert.ok(multi.includes('Smoke alarms: what to do and how often</h1>'));
  assert.ok(multi.includes('<li>Test the smoke alarms every month</li>'));
  assert.ok(multi.includes('data-add="home-smoke-alarm-test home-smoke-alarm-expiry" data-style="all"'));
  assert.ok(multi.includes('Add both to my list'));
});

test('sitemap and robots', () => {
  const dir = mkdtempSync(path.join(tmpdir(), 'do-web-'));
  try {
    build(dir);
    const sitemap = readFileSync(path.join(dir, 'sitemap.xml'), 'utf8');
    for (const t of model.topics) assert.ok(sitemap.includes(`<loc>https://do.evansappstudio.co.uk${t.path}</loc>`));
    assert.equal(sitemap.includes('/l/'), false);
    assert.equal(readFileSync(path.join(dir, 'robots.txt'), 'utf8').includes('Disallow: /l/'), false, '/l/ crawlable so its noindex is seen');
    assert.match(readFileSync(path.join(dir, 'robots.txt'), 'utf8'), /Sitemap: https:\/\/do\.evansappstudio\.co\.uk\/sitemap\.xml/);
    // The built site has no broken internal links.
    const result = checkLinks(dir);
    assert.deepEqual(result.broken, []);
    assert.ok(result.checked > 500);
    // And the checker does catch one.
    const guide = path.join(dir, 'stuff-you-should-do/index.html');
    writeFileSync(guide, readFileSync(guide, 'utf8').replace('</main>', '<a href="/stuff-you-should-do/nope/">x</a><a href="/stuff-you-should-do/smoke-alarms/#nope">y</a></main>'));
    assert.equal(checkLinks(dir).broken.length, 2);
    writeFileSync(guide, readFileSync(guide, 'utf8').replace('</main>', '<a href="">e</a><a href="/stuff-you-should-do/undefined/">u</a></main>'));
    assert.equal(checkLinks(dir).broken.length, 4, 'empty and undefined links are broken');
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});

test('adding an item needs no code change: new topic page, counts follow the data', () => {
  const catalogue = loadJson(CATALOGUE_PATH);
  const ordinals = loadJson(ORDINALS_PATH);
  const next = Math.max(...Object.values(ordinals.ordinals)) + 1;
  catalogue.items.push({
    ...catalogue.items.find((i) => i.id === 'car-service'),
    id: 'car-test-new-job', title: 'Check the spare wheel', topic: { id: 'spare-wheel', name: 'Spare wheel' },
    why: 'A flat spare is no help. Check it when you check the others.', priority: 99, localRules: {}, related: [],
  });
  ordinals.ordinals['car-test-new-job'] = next;
  const m2 = buildModel(catalogue, ordinals);
  const p2 = renderSite(m2);
  const page = p2.find((p) => p.path === GUIDE_PATH + 'spare-wheel/');
  assert.ok(page);
  assert.ok(page.html.includes('How often should you check your spare wheel?'));
  const carBefore = model.areas.find((a) => a.id === 'car').jobCount;
  const guide = p2.find((p) => p.path === GUIDE_PATH).html;
  assert.ok(guide.includes(`${carBefore + 1} jobs</span>`));
  assert.equal(clientCatalogue(m2).items.find((i) => i.id === 'car-test-new-job').ordinal, next);
  // A missing ordinal stops the build.
  delete ordinals.ordinals['car-test-new-job'];
  assert.throws(() => buildModel(catalogue, ordinals), /has no ordinal/);
});

test('no hard-coded counts in guide copy: every count shown matches the data', () => {
  const guide = byPath.get(GUIDE_PATH).html;
  for (const a of model.areas) {
    const n = new Set(a.topics.flatMap((x) => x.items.map((i) => i.id))).size;
    assert.ok(guide.includes(`href="${a.path}"`));
    assert.ok(guide.includes(`${n} ${n === 1 ? 'job' : 'jobs'}</span>`), a.id);
  }
  const src = readFileSync(new URL('../src/pages.js', import.meta.url), 'utf8');
  assert.equal(/\b(60|40|57)\b (items|jobs|topics)/.test(src), false);
});

test('region overlay matches the app: state, then country, then shared', () => {
  const sw = model.byId.get('home-safety-switch-test');
  assert.deepEqual(localise(sw, 'AU-NSW').interval, { every: 6, unit: 'MONTH' });
  assert.ok(localise(sw, 'AU-NSW').why.startsWith(sw.why + ' NSW guidance'));
  assert.deepEqual(localise(sw, 'AU').interval, { every: 3, unit: 'MONTH' });
  assert.ok(localise(sw, 'AU-WA').localWhy.includes('recommended interval'));
  assert.equal(localise(sw, 'GB').why, sw.why);
  assert.equal(localise(sw, 'none').hasRule, false);
  const energy = model.byId.get('money-energy-plan-compare');
  assert.equal(visibleIn(energy, 'AU-WA'), false);
  assert.equal(visibleIn(energy, 'AU-NSW'), true);
  assert.equal(visibleIn(model.byId.get('car-rego-renewal'), 'GB'), false);
  assert.equal(visibleIn(model.byId.get('car-rego-renewal'), 'AU-VIC'), true);
  assert.equal(guessRegion('Australia/Perth', ['en-AU']), 'AU-WA');
  assert.equal(guessRegion('Australia/Sydney', ['en-AU']), 'AU');
  assert.equal(guessRegion('Europe/London', ['en-GB']), 'GB');
  assert.equal(guessRegion('America/Toronto', ['en-CA']), 'CA');
  assert.equal(guessRegion('Asia/Tokyo', ['ja-JP']), 'none');
});

test('wording helpers', () => {
  assert.equal(questionFor('Test the smoke alarms'), 'How often should you test your smoke alarms?');
  assert.equal(questionFor('Do your tax return'), 'How often should you do your tax return?');
  assert.equal(questionFor('Check the air pressure in each wheel'), 'How often should you check the air pressure in each wheel?');
  assert.equal(publicSource('ATO, preparing your tax return (starter notes)'), null);
  assert.equal(publicSource('v1 why; needs a source check (Spec 15)'), null);
  assert.equal(publicSource('Tim, 28 Nov 2026'), null);
  assert.equal(publicSource('Electrical Safety Office Qld, roof spaces'), 'Electrical Safety Office Qld, roof spaces');
  assert.equal(howText(model.byId.get('car-rego-renewal')), 'Every year, on your due date');
  assert.equal(howText(model.byId.get('money-tax-return'), undefined, { withMonth: true }), 'Every year, in July');
  assert.equal(howText(model.byId.get('health-dentist')), 'Every 6 months, or as advised');
  assert.equal(rangeText(model.byId.get('home-safety-switch-test')), 'Every 3 to 6 months');
  const { reason, safety } = splitWhy(model.byId.get('home-smoke-alarm-test').why);
  assert.equal(reason, 'A working alarm gives you early warning of a fire.');
  assert.equal(safety.length, 1);
});

test('no trackers, ads or third-party requests in the built pages', () => {
  for (const p of pages) {
    assert.equal(/googletagmanager|google-analytics|gtag\(|fbq\(|plausible|doubleclick|adsbygoogle/.test(p.html), false, p.path);
    for (const m of p.html.matchAll(/<(?:script|link)[^>]+(?:src|href)="(https?:[^"]+)"/g)) if (!m[1].startsWith('https://do.evansappstudio.co.uk/')) assert.fail(p.path + ' loads ' + m[1]);
  }
});

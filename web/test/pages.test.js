import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, readFileSync, writeFileSync, rmSync, readdirSync, statSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { loadModel, buildModel, loadJson, CATALOGUE_PATH, ORDINALS_PATH, GUIDE_PATH } from '../src/catalogue.js';
import { renderSite, build, clientCatalogue } from '../src/build.js';
import { checkLinks } from '../scripts/check-links.js';
import { howText, questionFor, splitWhy } from '../src/lib/text.js';

const model = loadModel();
const pages = renderSite(model);
const byPath = new Map(pages.map((p) => [p.path, p]));
const topicPages = pages.filter((p) => p.kind && p.kind.startsWith('topic'));

// The banned list from docs/catalogue/convert_sysd.py (Spec 15 AT-2 and its QA additions).
// Spec 17: "super" is allowed in "(401(k), pension or super)", as in the converter.
const BANNED_WORDS = ['rego', 'medicare', 'centrelink', 'superannuation', 'bushfire', 'bond', 'lodge',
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

/** The text a reader or search engine sees: code and source names removed. */
function sharedText(html) {
  const ld = [...html.matchAll(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/g)].map((m) => m[1]).join(' ').replace(/https:\/\/[^"]+/g, ' ');
  // Source link labels are the names of the organisations (for example "Companion Animal
  // Parasite Council"), not our wording, so they are left out.
  const visible = html
    .replace(/<ul class="sources">[\s\S]*?<\/ul>/g, ' ')
    .replace(/<script[\s\S]*?<\/script>/g, ' ')
    .replace(/<style[\s\S]*?<\/style>/g, ' ')
    .replace(/<[^>]+>/g, ' ');
  const attrs = [...html.matchAll(/\s(?:content|alt|aria-label|title|placeholder)="([^"]*)"/g)].map((m) => m[1]).join(' ');
  // URLs (canonical, og:url) carry stable topic ids, not reading text.
  return decode(visible + ' ' + attrs + ' ' + ld).replace(/https?:\/\/\S+/g, ' ');
}

const mainOf = (html) => html.slice(html.indexOf('<main'), html.indexOf('</main>'));
/** The topic page whose own add buttons include the item. */
const pageOf = (id) => topicPages.filter((p) => new RegExp('data-add="' + id + '" data-style="(job|single)"').test(p.html));

test('the catalogue builds into the expected page set', () => {
  assert.equal(byPath.size, pages.length);
  assert.equal(topicPages.length, model.topics.length);
  assert.equal(pages.filter((p) => p.kind === 'area').length, 8);
  for (const p of ['/', GUIDE_PATH, '/my-list/', '/l/', '/suggest/', '/privacy/', '/terms/']) assert.ok(byPath.has(p), p);
});

test('every catalogue item appears on exactly one topic page', () => {
  for (const item of model.items) {
    const on = pageOf(item.id);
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

test('Spec 17: outbound links appear only in the Sources section, health pages included; no placeholders', () => {
  // Was "health items never show links". Spec 17 gives every topic 2 or 3 example sources.
  const health = topicPages.filter((p) => p.topic.health);
  assert.ok(health.length > 0);
  for (const p of topicPages) {
    const main = mainOf(p.html).replace(/<section class="prose" aria-labelledby="sources-h" data-sources>[\s\S]*?<\/section>/, ' ');
    assert.equal(/href="(https?:|\/\/)/.test(main), false, p.path + ' has an outbound link outside Sources');
    assert.equal(/Link to add|Source to add|Sources to be added/.test(p.html), false, p.path);
  }
});

test('no Australian-only words in the shared text of guide, list and suggest pages', () => {
  const checked = pages.filter((p) => p.path.startsWith(GUIDE_PATH) || ['/my-list/', '/l/', '/suggest/', '/terms/'].includes(p.path));
  assert.ok(checked.length > 40);
  for (const p of checked) {
    // The terms' governing law has to name Western Australia (Tim, 5 Dec 2026); only that section is exempt.
    const html = p.path === '/terms/' ? p.html.replace(/<h2 id="law">[\s\S]*?<\/p>/, '') : p.html;
    const hits = bannedIn(sharedText(html));
    assert.deepEqual(hits, [], p.path + ': ' + hits.join(', '));
  }
});

test('Spec 17: no local rules in the catalogue, the pages or the browser data', () => {
  const p = byPath.get(GUIDE_PATH + 'safety-switches/');
  assert.equal(p.html.includes('id="topic-data"'), false, 'no region panel data');
  assert.equal(p.html.includes('New South Wales guidance'), false);
  const client = JSON.stringify(clientCatalogue(model));
  for (const k of ['localRules', 'rulesVary', 'hiddenIn', '"regions"', 'starter notes']) assert.equal(client.includes(k), false, k);
  for (const item of model.items) {
    assert.equal(item.localRules, undefined, item.id);
    assert.equal(item.rulesVary, undefined, item.id);
    assert.equal(item.regions, undefined, item.id);
  }
});

test('no em dashes in any page or script', () => {
  for (const p of pages) assert.equal(/\u2014|&mdash;/.test(p.html), false, p.path);
  const js = ['assets/js/site.js', 'assets/js/mylist.js', 'assets/js/landing.js', 'assets/js/store.js', 'assets/js/share.js', 'src/lib/text.js'];
  for (const f of js) assert.equal(readFileSync(new URL('../' + f, import.meta.url), 'utf8').includes('\u2014'), false, f);
});

test('SEO: one h1, question titles, descriptions, canonical URLs, Open Graph, JSON-LD', () => {
  for (const p of pages) {
    assert.equal((p.html.match(/<h1[\s>]/g) || []).length, ({ '/my-list/': 3, '/l/': 2, '/suggest/': 2 })[p.path] || 1, p.path + ' h1 count (one per step or state; only one shows at a time)');
    assert.match(p.html, /<html lang="en-US">/);
    assert.ok(p.html.includes('<meta property="og:locale" content="en_US">'), p.path);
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
  // Spec 17: US English title, and one default (no local range).
  assert.ok(single.includes(questionFor(model.byId.get('home-safety-switch-test').title) + '</h1>'));
  assert.ok(single.includes('<p class="answer-big" data-how="home-safety-switch-test">Every 3 months</p>'));
  assert.ok(single.includes('Why it matters'));
  assert.ok(single.includes('Doing it safely'));
  assert.ok(single.includes('call a licensed electrician'));
  assert.ok(single.includes('data-style="single"'));
  const multi = byPath.get(GUIDE_PATH + 'smoke-alarms/').html;
  assert.ok(multi.includes('Smoke alarms: what to do and how often</h1>'));
  assert.ok(multi.includes('<li>Test the smoke alarms every month</li>'));
  assert.ok(multi.includes('data-add="home-smoke-alarm-test home-smoke-alarm-clean home-smoke-alarm-expiry" data-style="all"'));
  assert.ok(multi.includes('Add all 3 to my list'));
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
    why: 'A flat spare is no help. Check it when you check the others.', priority: 99, related: [],
  });
  catalogue.topics.push({ id: 'spare-wheel', name: 'Spare wheel', sources: [{ label: 'Example source', url: 'https://example.org/spare' }], sourcesNote: 'Advice varies by place; check your local road safety agency.' });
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
  assert.ok(page.html.includes('<a href="https://example.org/spare" rel="noopener noreferrer">Example source</a>'), 'sources come from the data');
  // A topic with no sources and no sourcesNote stops the build (Spec 17 A.3; v3 allows a note alone).
  catalogue.topics[catalogue.topics.length - 1].sources = [];
  catalogue.topics[catalogue.topics.length - 1].sourcesNote = '';
  assert.throws(() => buildModel(catalogue, ordinals), /spare-wheel has no sources or sourcesNote/);
  catalogue.topics[catalogue.topics.length - 1].sources = [{ label: 'Example source', url: 'https://example.org/spare' }];
  // A default frequency missing from the choices, or a key not in the table, stops it too.
  const job = catalogue.items[catalogue.items.length - 1];
  assert.throws(() => buildModel(catalogue, ordinals, { frequencies: [] }), /unknown default frequency/);
  const saved = job.choices;
  job.choices = ['month', 'fortnightly'];
  assert.throws(() => buildModel(catalogue, ordinals), /missing from its choices[\s\S]*unknown frequency choice fortnightly/);
  job.choices = saved;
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

test('wording helpers', () => {
  assert.equal(questionFor('Test the smoke alarms'), 'How often should you test your smoke alarms?');
  assert.equal(questionFor('Do your tax return'), 'How often should you do your tax return?');
  assert.equal(questionFor('Check the air pressure in each wheel'), 'How often should you check the air pressure in each wheel?');
  assert.equal(howText(model.byId.get('car-rego-renewal')), 'Every year, on your due date');
  assert.equal(howText(model.byId.get('health-dentist')), 'Every 6 months, or as advised');
  assert.equal(howText(model.byId.get('home-safety-switch-test')), 'Every 3 months');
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

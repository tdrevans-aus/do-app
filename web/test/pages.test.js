import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, readFileSync, writeFileSync, rmSync, readdirSync, statSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { loadModel, buildModel, loadJson, CATALOGUE_PATH, ORDINALS_PATH, GUIDE_PATH } from '../src/catalogue.js';
import { renderSite, build, clientCatalogue, topicRedirects } from '../src/build.js';
import { checkLinks } from '../scripts/check-links.js';
import { howText, questionFor, splitWhy } from '../src/lib/text.js';
import { unbrandDo } from '../src/brand.js';

const model = loadModel();
const pages = renderSite(model);
const byPath = new Map(pages.map((p) => [p.path, p]));
// One page per job (Tim, 5 Dec 2026); each carries its job (p.item) and topic (p.topic).
const topicPages = pages.filter((p) => p.kind === 'job');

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
// The topic page with the job's own tickbox and slider (Spec 11b), in its aside or on its job card.
const pageOf = (id) => topicPages.filter((p) => new RegExp('<li class="job-row" data-row><div class="job"><input type="checkbox" id="cb-(aside|card)-' + id + '" data-item="' + id + '"').test(p.html));

test('the catalogue builds into the expected page set', () => {
  assert.equal(byPath.size, pages.length);
  assert.equal(topicPages.length, model.items.length);
  assert.equal(pages.filter((p) => p.kind === 'area').length, 8);
  for (const p of ['/', GUIDE_PATH, '/my-list/', '/l/', '/suggest/', '/privacy/', '/terms/']) assert.ok(byPath.has(p), p);
});

test('every catalogue item has exactly one page of its own', () => {
  for (const item of model.items) {
    const on = pageOf(item.id);
    assert.equal(on.length, 1, item.id);
    assert.equal(on[0].path, item.path, item.id);
    const html = on[0].html;
    // Spec 11b: a tickbox (no Add button) with a slot for its slider.
    assert.ok(html.includes(`data-item="${item.id}"`), item.id + ' has its own tickbox');
    assert.ok(decode(html).includes(item.title), item.id + ' title shown');
    assert.ok(html.includes(`id="${item.id}"`), item.id + ' has an anchor');
  }
});

test('every topic is on its area page, and every area page lists only real topics', () => {
  for (const topic of model.topics) {
    const area = model.areas.find((a) => a.id === topic.category);
    const html = byPath.get(area.path).html;
    // Each job's i (about) link goes to its own page.
    for (const i of topic.items.filter((x) => x.areas.includes(area.id))) assert.ok(html.includes(`href="${i.path}"`), i.id + ' on ' + area.path);
  }
  for (const area of model.areas) {
    const html = byPath.get(area.path).html;
    for (const m of html.matchAll(/<a class="pick-why" href="([^"#]+)/g)) assert.ok(byPath.has(m[1]), m[1]);
    // Each topic has a tickbox for every job it lists for this area.
    for (const { topic, items } of area.topics) {
      for (const i of items) assert.ok(html.includes(`id="cb-${area.id}-${i.id}" data-item="${i.id}"`), topic.id + ' ' + i.id);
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
    assert.equal((p.html.match(/<h1[\s>]/g) || []).length, ({ '/my-list/': 4, '/l/': 2, '/suggest/': 2 })[p.path] || 1, p.path + ' h1 count (one per step or state; only one shows at a time)');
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
    // One page per job: its title is the job's question.
    assert.match(title, /^(How often|When) should you .+\?$/, p.path);
    const crumbs = p.html.match(/<nav class="crumbs"[\s\S]*?<\/nav>/)[0];
    assert.ok(crumbs.includes(`href="${p.topic.area.path}"`), p.path + ' breadcrumb');
    const faq = [...p.html.matchAll(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/g)].map((m) => JSON.parse(m[1])).find((d) => d['@type'] === 'FAQPage');
    assert.equal(faq.mainEntity.length, 1);
  }
  assert.ok(byPath.get('/l/').html.includes('<meta name="robots" content="noindex">'));
});

test('single-job and multi-job layouts', () => {
  const single = byPath.get(GUIDE_PATH + 'safety-switches/').html;
  // Spec 17: US English title, and one default (no local range).
  assert.ok(single.includes(questionFor(model.byId.get('home-safety-switch-test').title) + '</h1>'));
  assert.ok(single.includes('<p class="answer-big" data-how="home-safety-switch-test">Every 3 months</p>'));
  assert.ok(single.includes('Why it matters'));
  // Spec 20: the electrician line is in safety, which the page does not show yet.
  assert.ok(single.includes("won't cut the power"));
  assert.equal(single.includes('Doing it safely'), false);
  assert.ok(single.includes('<ul class="jobs jobs-aside"><li class="job-row" data-row><div class="job"><input type="checkbox" id="cb-aside-home-safety-switch-test" data-item="home-safety-switch-test"><label for="cb-aside-home-safety-switch-test"><span class="job-title">Add to my list</span><span class="sr-only">: Test GFCI and safety switches</span></label><div class="freq-slot" data-freq-slot></div></div></li></ul>'));
  // A job in a bigger topic has its own page too, with the same layout (Tim, 5 Dec 2026).
  assert.equal(byPath.has(GUIDE_PATH + 'smoke-alarms/'), false, 'no roll-up page');
  const job = byPath.get(GUIDE_PATH + 'test-the-smoke-alarms/').html;
  assert.ok(job.includes('<p class="answer-big" data-how="home-smoke-alarm-test">Every month</p>'));
  assert.ok(job.includes('id="cb-aside-home-smoke-alarm-test" data-item="home-smoke-alarm-test"'));
  assert.equal(/data-select-all|data-choices|In Do you can choose/.test(unbrandDo(job)), false);
  // Its related jobs start with the rest of its topic.
  assert.ok(job.indexOf('href="/stuff-you-should-do/clean-the-smoke-alarms/"') > 0);
  assert.equal(/Add all \d|Add the rest/.test(job), false);
});

test('sitemap and robots', () => {
  const dir = mkdtempSync(path.join(tmpdir(), 'do-web-'));
  try {
    build(dir);
    const sitemap = readFileSync(path.join(dir, 'sitemap.xml'), 'utf8');
    for (const i of model.items) assert.ok(sitemap.includes(`<loc>https://do.evansappstudio.co.uk${i.path}</loc>`), i.id);
    assert.equal(sitemap.includes('/l/'), false);
    assert.equal(readFileSync(path.join(dir, 'robots.txt'), 'utf8').includes('Disallow: /l/'), false, '/l/ crawlable so its noindex is seen');
    assert.match(readFileSync(path.join(dir, 'robots.txt'), 'utf8'), /Sitemap: https:\/\/do\.evansappstudio\.co\.uk\/sitemap\.xml/);
    // The built site has no broken internal links.
    const result = checkLinks(dir);
    assert.deepEqual(result.broken, []);
    assert.ok(result.checked > 500);
    // And the checker does catch one.
    const guide = path.join(dir, 'stuff-you-should-do/index.html');
    writeFileSync(guide, readFileSync(guide, 'utf8').replace('</main>', '<a href="/stuff-you-should-do/nope/">x</a><a href="/stuff-you-should-do/test-the-smoke-alarms/#nope">y</a></main>'));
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
  const { reason, safety } = splitWhy('A working alarm gives you early warning of a fire. Call a licensed electrician if it fails.');
  assert.equal(reason, 'A working alarm gives you early warning of a fire.');
  assert.equal(safety.length, 1);
  assert.equal(splitWhy(model.byId.get('home-smoke-alarm-test').why).safety.length, 0);
});

test('no trackers, ads or third-party requests in the built pages', () => {
  for (const p of pages) {
    assert.equal(/googletagmanager|google-analytics|gtag\(|fbq\(|plausible|doubleclick|adsbygoogle/.test(p.html), false, p.path);
    for (const m of p.html.matchAll(/<(?:script|link)[^>]+(?:src|href)="(https?:[^"]+)"/g)) if (!m[1].startsWith('https://do.evansappstudio.co.uk/')) assert.fail(p.path + ' loads ' + m[1]);
  }
});


test('Spec 11b AT-6: area and topic pages pick with tickboxes; no Add all, Add the rest or Add to my list buttons', () => {
  for (const p of pages.filter((x) => x.path.startsWith(GUIDE_PATH) && x.path !== GUIDE_PATH)) {
    const main = mainOf(p.html);
    assert.equal(/data-add=|class="add[ "]/.test(main), false, p.path + ' still has an add button');
    assert.equal(/<button[^>]*>(?:<[^>]+>)*(?:Add all|Add the rest|Add to my list)/.test(main), false, p.path);
  }
  // No Select all (Tim, 7 Dec 2026); a one-row topic header only on topics with more than one job.
  for (const area of model.areas) {
    const main = mainOf(byPath.get(area.path).html);
    const multi = area.topics.filter(({ items }) => items.length > 1).length;
    assert.equal((main.match(/data-select-all/g) || []).length, 0, area.id);
    assert.equal((main.match(/data-topic-toggle/g) || []).length, multi, area.id);
    assert.equal((main.match(/data-topic-count=/g) || []).length, multi, area.id);
  }
});

test('Spec 11b AT-7: no frequency in area page leads or picker row titles', () => {
  const freq = /\bevery (\d+ )?(day|week|month|year)s?\b/i;
  for (const area of model.areas) {
    const main = mainOf(byPath.get(area.path).html);
    for (const m of main.matchAll(/<p class="topic-lead">([^<]*)<\/p>/g)) assert.equal(freq.test(m[1]), false, area.id + ': ' + m[1]);
    for (const m of main.matchAll(/<span class="job-title">([^<]*)<\/span>/g)) assert.equal(freq.test(m[1]), false, area.id + ': ' + m[1]);
    assert.equal(/class="job-how"/.test(main), false, area.id);
  }
  for (const item of model.items) assert.equal(freq.test(item.title), false, item.id);
});


test('one page per job: each bigger topic\'s old address redirects (vercel.json) to its lead job', () => {
  const vercel = JSON.parse(readFileSync(new URL('../vercel.json', import.meta.url), 'utf8'));
  assert.deepEqual(vercel.redirects, topicRedirects(model), 'run the redirects sync in vercel.json');
  for (const r of vercel.redirects) {
    assert.equal(byPath.has(r.source), false, r.source + ' is not also a page');
    assert.ok(byPath.has(r.destination), r.destination);
  }
  const paths = model.items.map((i) => i.path);
  assert.equal(new Set(paths).size, paths.length, 'one address per job');
});

// Tim, 9 Dec 2026: the guide page says in plain words what Stuff You Should Do is.
test('guide page: says it is a list of jobs to add to Do, the reminder app', () => {
  const html = unbrandDo(pages.find((p) => p.path === GUIDE_PATH).html);
  assert.ok(html.includes('<h1 class="display h-guide">Jobs worth a reminder, ready to add to Do</h1>'));
  assert.ok(html.includes('Stuff You Should Do is a list of jobs people tend to forget'));
  assert.ok(html.includes('send them to Do, the reminder app.</p>'));
});

// Spec 17 (2 Dec 2026): updated by the foundation build agent. Only codes or framing changed
// (list code version 2: new section 7 codes, version 1 refused as bad, 154-character limit),
// plus the expectations that named local rules or region hiding, which Spec 17 removed from
// the catalogue (the region panel itself goes with the website's Spec 17 work).
// Revised 2 Dec 2026 by the website build agent for the LIST-FORMAT revision of that date
// (CRC over a length byte, recomputed section 7 codes); the checks themselves are unchanged.
// QA browser checks in Chromium against the local server (scripts/serve.js, which sends
// vercel.json's CSP). Not part of `npm test` (it needs a browser and a build).
// Usage: npm run build && node --test test/qa-browser.e2e.js
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { execSync } from 'node:child_process';
import { pathToFileURL } from 'node:url';
import { createRequire } from 'node:module';
import { createServer } from '../scripts/serve.js';
import { encodeList, listCrc, base32Encode } from '../src/lib/listcode.js';

const require = createRequire(import.meta.url);
const axeSource = readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8');
const catalogue = JSON.parse(readFileSync(new URL('../../app/src/main/assets/catalogue/sysd.json', import.meta.url), 'utf8'));
const byId = new Map(catalogue.items.map((i) => [i.id, i]));

async function loadPlaywright() {
  try {
    return await import('playwright');
  } catch {
    const root = execSync('npm root -g').toString().trim();
    return import(pathToFileURL(path.join(root, 'playwright', 'index.mjs')).href);
  }
}

let browser;
let server;
let base;
before(async () => {
  const { chromium } = await loadPlaywright();
  browser = await chromium.launch();
  server = createServer();
  await new Promise((r) => server.listen(0, r));
  base = 'http://localhost:' + server.address().port;
});
after(async () => {
  await browser.close();
  server.close();
});

/** A fresh context; collects page errors, CSP violations and every request URL. */
async function open(opts = {}) {
  const context = await browser.newContext({ timezoneId: 'Australia/Perth', locale: 'en-AU', ...opts });
  const page = await context.newPage();
  const log = { errors: [], csp: [], requests: [] };
  page.on('pageerror', (e) => log.errors.push(e.message));
  page.on('console', (m) => { if (/Content Security Policy|Refused to/.test(m.text())) log.csp.push(m.text()); });
  page.on('request', (r) => log.requests.push(r.url()));
  return { context, page, log };
}

const AREAS = ['home', 'renting', 'car', 'kids', 'pets', 'health', 'money', 'digital'].map((a) => '/stuff-you-should-do/' + a + '/');
const TOPICS = ['smoke-alarms', 'safety-switches', 'dentist', 'flu-vaccine', 'car-registration', 'medicines', 'bills', 'kids-check-ups', 'rental-repairs', 'tax']
  .map((t) => '/stuff-you-should-do/' + t + '/');
const OTHER = ['/', '/stuff-you-should-do/', '/stuff-you-should-do/?q=gutters', '/my-list/', '/l/082G21BD', '/l/', '/l/082G21BZ', '/suggest/', '/privacy/', '/terms/', '/no-such-page/'];

test('QA: Where you live picks the right rule from the time zone', async () => {
  const cases = [
    // Spec 17: no local rules, so every place gets the one default.
    { tz: 'Australia/Perth', locale: 'en-AU', region: 'AU-WA', note: /^Western Australia: every 3 months\. This one is the same wherever you live\./ },
    { tz: 'Australia/Sydney', locale: 'en-AU', region: 'AU', note: /^Australia: every 3 months\. This one is the same wherever you live\./ },
    { tz: 'Australia/Melbourne', locale: 'en-AU', region: 'AU-VIC', note: /^Victoria: every 3 months\. This one is the same wherever you live\./ },
    { tz: 'Europe/London', locale: 'en-GB', region: 'GB', note: /^United Kingdom: every 3 months\. This one is the same wherever you live\./ },
    { tz: 'America/New_York', locale: 'en-US', region: 'US', note: /^United States: every 3 months\. This one is the same wherever you live\./ },
    { tz: 'Pacific/Auckland', locale: 'en-NZ', region: 'NZ', note: /^New Zealand: every 3 months\. This one is the same wherever you live\./ },
    { tz: 'Asia/Tokyo', locale: 'ja-JP', region: 'none', note: /: every 3 months\. This one is the same wherever you live\./ },
  ];
  for (const c of cases) {
    const { context, page, log } = await open({ timezoneId: c.tz, locale: c.locale });
    await page.goto(base + '/stuff-you-should-do/safety-switches/');
    assert.equal(await page.locator('[data-region-select]').inputValue(), c.region, c.tz);
    const notes = await page.locator('[data-local-notes]').textContent();
    assert.match(notes, c.note, c.tz + ': ' + notes);
    if (!c.region.startsWith('AU')) assert.equal(/state|NSW|Australia/.test(notes), false, c.tz + ' got Australian wording: ' + notes);
    // Spec 17: no NSW rule any more; NSW gets the default too.
    await page.selectOption('[data-region-select]', 'AU-NSW');
    assert.match(await page.locator('[data-local-notes]').textContent(), /New South Wales: every 3 months\. This one is the same wherever you live\./);
    assert.deepEqual(log.errors, []);
    await context.close();
  }
});

test('QA: an Australia-only job and a hidden job read correctly by region', async () => {
  // Spec 17: nothing is Australia-only or hidden by place any more; every job shows everywhere.
  const { context, page } = await open({ timezoneId: 'Australia/Perth' });
  await page.goto(base + '/stuff-you-should-do/bills/');
  assert.match(await page.locator('[data-local-notes]').textContent(), /Compare your energy plan: every year\./);
  await page.selectOption('[data-region-select]', 'GB');
  assert.match(await page.locator('[data-local-notes]').textContent(), /Review your subscriptions: every 3 months\. This one is the same wherever you live\./);
  await page.goto(base + '/stuff-you-should-do/tax/');
  assert.doesNotMatch(await page.locator('[data-local-notes]').textContent(), /only for now|doesn't suggest/);
  await context.close();
});

test('QA: no third-party requests and no CSP violations on any page type', async () => {
  const { context, page, log } = await open();
  for (const p of [...OTHER, ...AREAS, ...TOPICS]) {
    await page.goto(base + p);
    await page.waitForLoadState('networkidle');
  }
  // Exercise the scripts that build content at run time.
  await page.goto(base + '/my-list/');
  await page.click('[data-area="home"]');
  await page.click('[data-go="picks"]');
  await page.click('[data-step="picks"] [data-go="send"]');
  await page.waitForLoadState('networkidle');
  const foreign = log.requests.filter((u) => !u.startsWith(base) && !u.startsWith('data:'));
  assert.deepEqual(foreign, []);
  assert.deepEqual(log.csp, []);
  assert.deepEqual(log.errors, []);
  const storage = await page.evaluate(() => ({ cookies: document.cookie, session: sessionStorage.length, local: Object.keys(localStorage) }));
  assert.deepEqual(storage.cookies, '');
  assert.equal(storage.session, 0);
  assert.deepEqual(storage.local.sort(), ['do.list.v1']);
  // Fonts are the site's own and load under the CSP.
  const fonts = log.requests.filter((u) => u.endsWith('.woff2'));
  assert.ok(fonts.length > 0 && fonts.every((u) => u.startsWith(base + '/assets/fonts/')));
  await context.close();
});

test('QA: /l/<code> handles good, trailing slash, typed, bad, retired and unknown codes', async () => {
  const { context, page, log } = await open();
  const items = () => page.locator('[data-landing-items] b').allTextContents();
  for (const p of ['/l/082G21BD', '/l/082G21BD/', '/l/DO-082G-21BD', '/l/do-o82g-2lbd', '/l/?c=082G21BD']) {
    await page.goto(base + p);
    assert.deepEqual(await items(), ['Test the smoke alarms', 'Test the GFCI outlets and safety switches'], p);
    assert.equal(await page.locator('[data-code]').textContent(), 'DO-082G-21BD', p);
    assert.equal(await page.locator('[data-play-link]').getAttribute('href'), 'https://play.google.com/store/apps/details?id=com.evansappstudio.doapp&referrer=sysd%3D082G21BD');
    assert.equal(await page.locator('[data-app-link]').getAttribute('href'), 'do://import?list=082G21BD');
  }
  // Spec 17: a version 1 code ('/l/0410A18N') is a bad code now.
  for (const p of ['/l/082G21BZ', '/l/HELLO', '/l/08', '/l/082G21BU', '/l/0410A18N']) {
    await page.goto(base + p);
    assert.equal(await page.locator('[data-bad-code]').textContent(), "That code didn't work; check it and try again.", p);
    assert.equal(await page.locator('[data-landing-list]').isVisible(), false, p);
  }
  // (e): only the retired ordinal (with a choice), so nothing to show and no "newer" note.
  await page.goto(base + '/l/0800G0000000000020F09B8');
  assert.equal(await page.locator('[data-newer]').isVisible(), false);
  assert.deepEqual(await items(), []);
  // An unknown ordinal from a newer site.
  await page.goto(base + '/l/' + encodeList({ ordinals: [2, 300] }));
  assert.equal(await page.locator('[data-newer]').isVisible(), true);
  assert.deepEqual(await items(), ['Test the GFCI outlets and safety switches']);
  // Spec 17 (was: an unknown region index reads as none): an unknown frequency index still reads.
  await page.goto(base + '/l/' + encodeList({ ordinals: [0], choices: { 0: 127 } }));
  assert.deepEqual(await items(), ['Test the smoke alarms']);
  assert.deepEqual(log.errors, []);
  await context.close();
});

test('QA: a future-version code (good CRC) says it needs a newer Do, as LIST-FORMAT section 7 requires. QA: fails until landing.js handles error "version"', async () => {
  const { context, page } = await open();
  // Spec 17: version 2 is current, so the future version is 3.
  const body = [3, 0, 0, 1];
  await page.goto(base + '/l/' + base32Encode([...body, listCrc(body)]));
  const text = await page.locator('main').innerText();
  assert.match(text, /newer version of Do/);
  assert.equal(/That code didn't work/.test(text), false);
  await context.close();
});

test('QA: pre-ticks follow Spec 15 (at most 5, leads only, never needsDate or preTick false). QA: fails until mylist.js pretick() honours preTick and the cap of 5', async () => {
  const { context, page } = await open();
  await page.goto(base + '/my-list/');
  for (const a of ['home', 'car', 'kids', 'health']) await page.click('[data-area="' + a + '"]');
  await page.click('[data-go="picks"]');
  const ticked = await page.locator('[data-picks] input:checked').evaluateAll((els) => els.map((e) => e.id.replace(/^pick-/, '')));
  const bad = ticked.filter((id) => byId.get(id).needsDate || !byId.get(id).preTick);
  assert.deepEqual(bad, [], 'pre-ticked although preTick is false or needsDate');
  assert.ok(ticked.length <= 5, ticked.length + ' pre-ticked: ' + ticked.join(', '));
  await context.close();
});

test('QA: axe (WCAG 2.1 A and AA) finds nothing at 375 and 1280 on every area page and a sample of topic pages', async () => {
  const { context, page } = await open({ bypassCSP: true }); // bypassCSP only so axe can be injected
  const problems = [];
  for (const width of [375, 1280]) {
    await page.setViewportSize({ width, height: 900 });
    for (const p of [...AREAS, ...TOPICS, ...OTHER]) {
      await page.goto(base + p);
      await page.waitForLoadState('networkidle');
      if (p.startsWith('/stuff-you-should-do/') && AREAS.includes(p)) {
        // Open every "+N more" so the hidden job lists are checked too.
        for (const b of await page.locator('button[data-more]').all()) await b.click();
      }
      await page.addScriptTag({ content: axeSource });
      const v = await page.evaluate(async () => (await window.axe.run(document, { runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'] } })).violations.map((x) => x.id + ' x' + x.nodes.length));
      if (v.length) problems.push(width + ' ' + p + ': ' + v.join(', '));
    }
  }
  assert.deepEqual(problems, []);
  await context.close();
});

test('QA: dark colour scheme and forced reduced motion keep the light, contrast-checked page', async () => {
  const { context, page } = await open({ colorScheme: 'dark', reducedMotion: 'reduce', bypassCSP: true });
  await page.goto(base + '/stuff-you-should-do/smoke-alarms/');
  const bg = await page.evaluate(() => getComputedStyle(document.body).backgroundColor);
  assert.equal(bg, 'rgb(247, 248, 250)');
  assert.equal(await page.evaluate(() => getComputedStyle(document.documentElement).scrollBehavior), 'auto');
  assert.equal(await page.evaluate(() => document.getAnimations().length), 0);
  await page.addScriptTag({ content: axeSource });
  const v = await page.evaluate(async () => (await window.axe.run(document, { runOnly: ['color-contrast'] })).violations.length);
  assert.equal(v, 0);
  await context.close();
});

test('QA: no horizontal scroll at 320 px on any page', async () => {
  const { context, page } = await open({ viewport: { width: 320, height: 700 } });
  const wide = [];
  for (const p of [...AREAS, ...TOPICS, ...OTHER]) {
    await page.goto(base + p);
    const over = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
    if (over > 0) wide.push(p + ' +' + over + 'px');
  }
  // The send step with a long code and link.
  await page.goto(base + '/my-list/');
  for (const a of ['home', 'car', 'money', 'digital']) await page.click('[data-area="' + a + '"]');
  await page.click('[data-go="picks"]');
  await page.click('[data-step="picks"] [data-go="send"]');
  const over = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
  if (over > 0) wide.push('/my-list/#send +' + over + 'px');
  assert.deepEqual(wide, []);
  await context.close();
});

test('QA: the list flow works from the keyboard alone, with a visible focus ring', async () => {
  const { context, page } = await open();
  await page.goto(base + '/my-list/');
  const focused = () => page.evaluate(() => {
    const e = document.activeElement;
    const s = getComputedStyle(e);
    return { tag: e.tagName, text: (e.textContent || '').trim(), area: e.dataset.area || '', id: e.id, outline: s.outlineStyle + ' ' + s.outlineWidth };
  });
  const tabTo = async (pred, max = 40) => {
    for (let i = 0; i < max; i++) {
      await page.keyboard.press('Tab');
      const f = await focused();
      if (pred(f)) return f;
    }
    throw new Error('never reached');
  };
  let f = await tabTo((x) => x.area === 'home');
  assert.notEqual(f.outline.split(' ')[0], 'none', 'focus ring on area button');
  await page.keyboard.press('Space');
  assert.equal(await page.locator('[data-area="home"]').getAttribute('aria-pressed'), 'true');
  await tabTo((x) => x.text === 'Show my suggestions');
  await page.keyboard.press('Enter');
  f = await focused();
  assert.equal(f.id, 'picks-h', 'focus moves to the step heading');
  f = await tabTo((x) => x.tag === 'INPUT');
  assert.notEqual(f.outline.split(' ')[0], 'none', 'focus ring on checkbox');
  const before = await page.locator('#' + f.id).isChecked();
  await page.keyboard.press('Space');
  assert.equal(await page.locator('#' + f.id).isChecked(), !before);
  await tabTo((x) => /^See my list/.test(x.text));
  await page.keyboard.press('Enter');
  assert.equal((await focused()).id, 'send-h');
  assert.match(await page.locator('[data-code]').textContent(), /^DO-/);
  await tabTo((x) => /Already have Do/.test(x.text));
  await context.close();
});

/* ---------- Re-test after 29d51ea: pre-ticks against a port of the app's Picks.preTicked ---------- */

const AREA_ORDER = ['home', 'renter', 'car', 'kids', 'pets', 'health', 'money', 'digital'];
const { visibleIn } = await import('../src/lib/regions.js');

/** A line-by-line port of Picks.preTicked (activeCount 0, free user, cap 5), from Picks.kt. */
function appPreTicked(areas, region) {
  const items = catalogue.items.filter((i) => visibleIn(i, region));
  const ordered = (xs) => xs.map((x, k) => [x, k]).sort((a, b) => b[0].priority - a[0].priority || a[1] - b[1]).map(([x]) => x);
  const displayOrder = (xs) => { const o = ordered(xs); return [...o.filter((x) => !x.needsDate), ...o.filter((x) => x.needsDate)]; };
  const displayArea = (i) => AREA_ORDER.find((a) => areas.includes(a) && i.areas.includes(a)) ?? null;
  const listed = items.filter((i) => displayArea(i) != null);
  const byTopic = new Map();
  for (const i of listed) byTopic.set(i.topic.id, [...(byTopic.get(i.topic.id) || []), i]);
  const leads = ordered([...byTopic.values()].map((m) => displayOrder(m)[0]));
  const visible = AREA_ORDER.filter((a) => areas.includes(a))
    .flatMap((a) => displayOrder(leads.filter((l) => displayArea(l) === a)).slice(0, 4))
    .filter((i) => !i.needsDate && i.preTick);
  return ordered(visible).slice(0, 5).map((i) => i.id);
}

test('QA re-test: website pre-ticks equal the app rule (port of Picks.preTicked) for many area sets and regions', async () => {
  const sets = [...AREA_ORDER.map((a) => [a]), ['home', 'renter'], ['home', 'car'], ['renter', 'pets'], ['kids', 'health'], ['money', 'digital'], ['home', 'car', 'kids', 'health'], AREA_ORDER];
  const diffs = [];
  for (const region of ['AU-WA', 'AU-NSW', 'AU', 'GB', 'none']) {
    const { context, page } = await open();
    for (const areas of sets) {
      await page.goto(base + '/my-list/');
      await page.evaluate(([areas, region]) => {
        localStorage.setItem('do.list.v1', JSON.stringify({ items: [], areas, seen: [] }));
        localStorage.setItem('do.region.v1', region);
      }, [areas, region]);
      await page.goto(base + '/my-list/?r=' + Math.random() + '#areas');
      await page.click('[data-step="areas"] [data-go="picks"]', { timeout: 5000 });
      const site = await page.locator('[data-picks] input:checked').evaluateAll((els) => els.map((e) => e.id.replace(/^pick-/, '')));
      const app = appPreTicked(areas, region === 'none' ? null : region);
      if (JSON.stringify([...site].sort()) !== JSON.stringify([...app].sort())) diffs.push(region + ' ' + areas.join('+') + ': site ' + site.join(',') + ' | app ' + app.join(','));
    }
    await context.close();
  }
  assert.deepEqual(diffs, []);
});

test('QA re-test: a job the visitor unticked is not ticked again when they add another area. QA: fails until pretick() only considers the fresh areas (or remembers unticks)', async () => {
  const { context, page } = await open();
  await page.goto(base + '/my-list/');
  await page.click('[data-area="home"]');
  await page.click('[data-go="picks"]');
  const first = await page.locator('[data-picks] input:checked').first();
  const id = (await first.getAttribute('id')).replace(/^pick-/, '');
  await first.uncheck();
  await page.click('[data-step="picks"] [data-go="areas"]');
  await page.click('[data-area="car"]');
  await page.click('[data-go="picks"]');
  assert.equal(await page.locator('#pick-' + id).isChecked(), false, id + ' was ticked again');
  await context.close();
});

/* ---------- Re-test 2 (03674ba): more untick sequences for bug 8 ---------- */

test('QA re-test 2: unticks survive removing and re-adding areas, a manual re-tick sticks, Clear starts afresh, and the cap holds', async () => {
  const { context, page, log } = await open();
  const ticked = () => page.locator('[data-picks] input:checked').evaluateAll((els) => els.map((e) => e.id.replace(/^pick-/, '')));
  const toPicks = () => page.click('[data-step="areas"] [data-go="picks"]');
  const back = () => page.click('[data-step="picks"] [data-go="areas"]');
  await page.goto(base + '/my-list/');
  await page.click('[data-area="home"]');
  await toPicks();
  const first = await ticked();
  assert.ok(first.length >= 2 && first.length <= 5, first.join(','));
  const [x, y] = first;
  await page.uncheck('#pick-' + x);
  await page.uncheck('#pick-' + y);
  // Remove home, add car, then re-add home.
  await back();
  await page.click('[data-area="home"]');
  await page.click('[data-area="car"]');
  await toPicks();
  await back();
  await page.click('[data-area="home"]');
  await toPicks();
  let now = await ticked();
  assert.equal(now.includes(x) || now.includes(y), false, 'unticked job came back: ' + now.join(','));
  assert.ok(now.length <= 5, 'cap: ' + now.length);
  // A manual re-tick sticks after another area is added.
  await page.check('#pick-' + x);
  await back();
  await page.click('[data-area="pets"]');
  await toPicks();
  now = await ticked();
  assert.ok(now.includes(x), 're-ticked job dropped');
  assert.equal(now.includes(y), false);
  // Clear my list: a fresh start pre-ticks again.
  await page.click('[data-step="picks"] [data-go="send"]');
  page.once('dialog', (d) => d.accept());
  await page.click('[data-clear]');
  await page.click('[data-area="home"]');
  await toPicks();
  assert.deepEqual(await ticked(), first, 'after Clear, the first pre-ticks again');
  assert.deepEqual(log.errors, []);
  await context.close();
});

test('QA re-test 2: removing a job on a topic page keeps it unticked later; adding it back clears that', async () => {
  const { context, page } = await open();
  await page.goto(base + '/stuff-you-should-do/smoke-alarms/');
  const btn = page.locator('[data-add="home-smoke-alarm-test"]');
  await btn.click();
  await btn.click();
  await page.goto(base + '/my-list/');
  await page.click('[data-area="home"]');
  await page.click('[data-step="areas"] [data-go="picks"]');
  assert.equal(await page.locator('#pick-home-smoke-alarm-test').isChecked(), false);
  const stored = await page.evaluate(() => JSON.parse(localStorage.getItem('do.list.v1')));
  assert.ok(stored.unticked.includes('home-smoke-alarm-test'));
  // Opening a shared list that has it puts it back and forgets the untick.
  await page.goto(base + '/l/082G21BD');
  await page.click('[data-edit-list]');
  await page.waitForURL(/\/my-list\//);
  const after = await page.evaluate(() => JSON.parse(localStorage.getItem('do.list.v1')));
  assert.ok(after.items.includes('home-smoke-alarm-test'));
  assert.equal(after.unticked.includes('home-smoke-alarm-test'), false);
  await context.close();
});

test('QA re-test 2: codes the site makes for big lists stay within 154 characters and read back', async () => {
  const { context, page } = await open();
  await page.goto(base + '/my-list/');
  await page.evaluate((ids) => localStorage.setItem('do.list.v1', JSON.stringify({ items: ids, areas: ['home', 'renter', 'car', 'kids', 'pets', 'health', 'money', 'digital'], seen: ['home', 'renter', 'car', 'kids', 'pets', 'health', 'money', 'digital'], unticked: [] })), catalogue.items.map((i) => i.id));
  await page.goto(base + '/my-list/#send');
  const code = await page.locator('[data-code]').textContent();
  const raw = code.replace(/^DO-/, '').replace(/-/g, '');
  assert.ok(raw.length <= 154);
  await page.goto(base + '/l/' + raw);
  assert.equal((await page.locator('[data-landing-items] b').allTextContents()).length, catalogue.items.length);
  // A link with an appended "0" is refused (the bug Spec 16 QA found).
  await page.goto(base + '/l/' + raw + '0');
  assert.equal(await page.locator('[data-bad-code]').isVisible(), true);
  await context.close();
});

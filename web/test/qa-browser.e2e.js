// Spec 17 website work (2 Dec 2026), by the website build agent. Changed only where Spec 17
// removed what a check pinned: (1) the two region tests now check that no time zone brings
// back a region picker and that every place gets the one default (D.1, D.5); (2) the cap of
// 5 pre-ticks is gone (E.4: catalogue jobs are always free), so the pre-tick checks and the
// port of Picks.preTicked drop the cap, and the port no longer filters by region
// (regions.js is removed). Everything else is as QA wrote it.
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
const catalogue = JSON.parse(readFileSync(new URL('../catalogue/sysd.json', import.meta.url), 'utf8'));
// Read from the snapshot, so a catalogue rename (PR #34) doesn't break the check.
const GFCI_TITLE = catalogue.items.find((i) => i.id === 'home-safety-switch-test').title;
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
/** Step 2 rolls areas and topics up: open the ones around a job before ticking it. */
async function revealPick(page, id) {
  await page.evaluate((id) => {
    const box = document.getElementById('pick-' + id);
    for (const b of [box.closest('.pick-group')?.querySelector('.pick-toggle'), box.closest('.pick-topic')?.querySelector('.pick-topic-toggle')]) {
      if (b && b.getAttribute('aria-expanded') === 'false') b.click();
    }
  }, id);
}

/** Nothing starts ticked (Tim, 9 Dec 2026): tick the first [n] suggestions so there is a list to send. */
async function tickPicks(page, n = 1) {
  const ids = await page.locator('[data-picks] input').evaluateAll((els, n) => els.slice(0, n).map((e) => e.id.replace(/^pick-/, '')), n);
  for (const id of ids) {
    await revealPick(page, id);
    await page.check('#pick-' + id);
  }
}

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
// One page per job (Tim, 5 Dec 2026): a sample of job pages, from one-job and bigger topics.
const TOPICS = ['test-the-smoke-alarms', 'safety-switches', 'dentist', 'check-your-immunization-record', 'car-registration', 'check-your-prescription-refills', 'review-your-subscriptions', 'book-a-checkup-for-the-kids', 'send-your-repairs-list-to-your-landlord-or-property-manager', 'tax']
  .map((t) => '/stuff-you-should-do/' + t + '/');
const OTHER = ['/', '/stuff-you-should-do/', '/stuff-you-should-do/?q=gutters', '/my-list/', '/l/082G21BD', '/l/', '/l/082G21BZ', '/suggest/', '/privacy/', '/terms/', '/no-such-page/'];

test('QA: no time zone brings back a region picker; every place gets the one default (Spec 17)', async () => {
  // Was "Where you live picks the right rule from the time zone". Spec 17 removed it.
  for (const [tz, locale] of [['Australia/Perth', 'en-AU'], ['Australia/Sydney', 'en-AU'], ['Europe/London', 'en-GB'], ['America/New_York', 'en-US'], ['Pacific/Auckland', 'en-NZ'], ['Asia/Tokyo', 'ja-JP']]) {
    const { context, page, log } = await open({ timezoneId: tz, locale });
    await page.goto(base + '/stuff-you-should-do/safety-switches/');
    assert.equal(await page.locator('select').count(), 0, tz);
    assert.equal(await page.locator('[data-how="home-safety-switch-test"]').textContent(), 'Every 3 months', tz);
    assert.doesNotMatch(await page.locator('main').innerText(), /Where you live|Western Australia|New South Wales|United Kingdom|local rules/i, tz);
    assert.deepEqual(log.errors, []);
    await context.close();
  }
});

test('QA: no job is Australia-only or hidden by place (Spec 17)', async () => {
  // Was "an Australia-only job and a hidden job read correctly by region".
  const { context, page } = await open({ timezoneId: 'Europe/London', locale: 'en-GB' });
  await page.goto(base + '/stuff-you-should-do/compare-your-energy-plan/');
  assert.equal(await page.locator('[data-how="money-energy-plan-compare"]').textContent(), 'Every year');
  await page.goto(base + '/stuff-you-should-do/review-your-subscriptions/');
  assert.equal(await page.locator('[data-how="money-subscriptions-review"]').textContent(), 'Every 3 months');
  await page.goto(base + '/stuff-you-should-do/tax/');
  assert.doesNotMatch(await page.locator('main').innerText(), /only for now|doesn't suggest/);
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
  await tickPicks(page);
  await page.click('[data-step="picks"] [data-go="list"]');
  await page.click('[data-step="list"] [data-go="send"]');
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
    assert.deepEqual(await items(), ['Test the smoke alarms', GFCI_TITLE], p);
    assert.equal(await page.locator('[data-code]').textContent(), 'DO-082G-21BD', p);
    assert.equal(await page.locator('[data-play-link]').getAttribute('href'), 'https://play.google.com/store/apps/details?id=com.evansappstudio.doapp&referrer=sysd%3D082G21BD');
    assert.equal(await page.locator('[data-app-link]').getAttribute('href'), 'do://import?list=082G21BD');
    assert.equal(await page.locator('[data-app-link]').isVisible(), false, 'no "Open it" on a computer: ' + p);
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
  assert.deepEqual(await items(), [GFCI_TITLE]);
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

test('QA: nothing starts ticked; the visitor ticks every job they want (Tim, 9 Dec 2026, replacing the Spec 15 pre-ticks)', async () => {
  const { context, page } = await open();
  await page.goto(base + '/my-list/');
  for (const a of ['home', 'car', 'kids', 'health']) await page.click('[data-area="' + a + '"]');
  await page.click('[data-go="picks"]');
  assert.ok(await page.locator('[data-picks] input').count() > 0, 'suggestions are shown');
  assert.equal(await page.locator('[data-picks] input:checked').count(), 0, 'something started ticked');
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
        // Open every topic row so the hidden job lists are checked too.
        for (const b of await page.locator('button[data-topic-toggle]').all()) await b.click();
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
  await page.goto(base + '/stuff-you-should-do/test-the-smoke-alarms/');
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
  await tickPicks(page, 16);
  await page.click('[data-step="picks"] [data-go="list"]');
  const overList = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
  if (overList > 0) wide.push('/my-list/#list +' + overList + 'px');
  await page.click('[data-step="list"] [data-go="send"]');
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
    return { tag: e.tagName, text: (e.textContent || '').trim(), area: e.dataset.area || '', go: e.dataset.go || '', id: e.id, outline: s.outlineStyle + ' ' + s.outlineWidth };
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
  await tabTo((x) => x.text === 'Next');
  await page.keyboard.press('Enter');
  f = await focused();
  assert.equal(f.id, 'picks-h', 'focus moves to the step heading');
  f = await tabTo((x) => x.tag === 'INPUT');
  assert.notEqual(f.outline.split(' ')[0], 'none', 'focus ring on checkbox');
  const before = await page.locator('#' + f.id).isChecked();
  await page.keyboard.press('Space');
  assert.equal(await page.locator('#' + f.id).isChecked(), !before);
  // Catalogue v3 (150 items) lists about 53 Home picks, so the button is more than 40 Tabs away.
  await tabTo((x) => x.text === 'Next' && x.go === 'list', 200);
  await page.keyboard.press('Enter');
  assert.equal((await focused()).id, 'list-h');
  await tabTo((x) => x.text === 'Next' && x.go === 'send', 200);
  await page.keyboard.press('Enter');
  assert.equal((await focused()).id, 'send-h');
  assert.match(await page.locator('[data-code]').textContent(), /^DO-/);
  await tabTo((x) => x.text === 'Copy code');
  await context.close();
});

/* ---------- Re-test after 29d51ea, revised 9 Dec 2026: the website no longer pre-ticks ---------- */

const AREA_ORDER = ['home', 'renter', 'car', 'kids', 'pets', 'health', 'money', 'digital'];

test('QA re-test: no area set starts anything ticked', async () => {
  const sets = [...AREA_ORDER.map((a) => [a]), ['home', 'renter'], ['home', 'car'], ['renter', 'pets'], ['kids', 'health'], ['money', 'digital'], ['home', 'car', 'kids', 'health'], AREA_ORDER];
  const ticked = [];
  const { context, page } = await open();
  for (const areas of sets) {
    await page.goto(base + '/my-list/');
    await page.evaluate((areas) => {
      localStorage.setItem('do.list.v1', JSON.stringify({ items: [], areas, seen: [] }));
    }, areas);
    await page.goto(base + '/my-list/?r=' + Math.random() + '#areas');
    await page.click('[data-step="areas"] [data-go="picks"]', { timeout: 5000 });
    const site = await page.locator('[data-picks] input:checked').evaluateAll((els) => els.map((e) => e.id.replace(/^pick-/, '')));
    if (site.length) ticked.push(areas.join('+') + ': ' + site.join(','));
  }
  await context.close();
  assert.deepEqual(ticked, []);
});

test('QA re-test: a job the visitor unticked is not ticked again when they add another area. (revised 9 Dec 2026: the visitor ticks it first, as nothing starts ticked)', async () => {
  const { context, page } = await open();
  await page.goto(base + '/my-list/');
  await page.click('[data-area="home"]');
  await page.click('[data-go="picks"]');
  const first = await page.locator('[data-picks] input').first();
  const id = (await first.getAttribute('id')).replace(/^pick-/, '');
  await revealPick(page, id);
  await page.check('#pick-' + id);
  await page.uncheck('#pick-' + id);
  await page.click('[data-step="picks"] [data-go="areas"]');
  await page.click('[data-area="car"]');
  await page.click('[data-go="picks"]');
  assert.equal(await page.locator('#pick-' + id).isChecked(), false, id + ' was ticked again');
  await context.close();
});

/* ---------- Re-test 2 (03674ba): more untick sequences for bug 8 ---------- */

test('QA re-test 2: unticks survive removing and re-adding areas, a manual re-tick sticks, and Clear starts afresh', async () => {
  const { context, page, log } = await open();
  const ticked = () => page.locator('[data-picks] input:checked').evaluateAll((els) => els.map((e) => e.id.replace(/^pick-/, '')));
  const toPicks = () => page.click('[data-step="areas"] [data-go="picks"]');
  const back = () => page.click('[data-step="picks"] [data-go="areas"]');
  await page.goto(base + '/my-list/');
  await page.click('[data-area="home"]');
  await toPicks();
  assert.deepEqual(await ticked(), [], 'nothing starts ticked');
  const [x, y] = await page.locator('[data-picks] input').evaluateAll((els) => els.slice(0, 2).map((e) => e.id.replace(/^pick-/, '')));
  for (const id of [x, y]) {
    await revealPick(page, id);
    await page.check('#pick-' + id);
    await page.uncheck('#pick-' + id);
  }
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
  // A manual re-tick sticks after another area is added. A job in a topic with more than one
  // job is behind the topic's name.
  await revealPick(page, x);
  await page.check('#pick-' + x);
  await back();
  await page.click('[data-area="pets"]');
  await toPicks();
  now = await ticked();
  assert.ok(now.includes(x), 're-ticked job dropped');
  assert.equal(now.includes(y), false);
  // Clear my list: a fresh start, with nothing ticked.
  await page.click('[data-step="picks"] [data-go="list"]');
  page.once('dialog', (d) => d.accept());
  await page.click('[data-clear]');
  await page.click('[data-area="home"]');
  await toPicks();
  assert.deepEqual(await ticked(), [], 'after Clear, nothing is ticked');
  assert.deepEqual(log.errors, []);
  await context.close();
});

test('QA re-test 2: removing a job on a topic page keeps it unticked later; adding it back clears that', async () => {
  const { context, page } = await open();
  await page.goto(base + '/stuff-you-should-do/test-the-smoke-alarms/');
  const box = page.locator('#cb-aside-home-smoke-alarm-test');
  await box.check();
  await box.uncheck();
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

/* ---------- Spec 17 QA (2 Dec 2026, against 0b4658f): choices, Share, step pills ---------- */

const SMOKE = 'home-smoke-alarm-test';
// Spec 21: "how often" on My list is every [n] [unit]. SMOKE's choices: month, 3months, 6months, year.
const control = (page, id) => page.locator(`[data-chosen] [data-freq="${id}"]`);
const freqOf = (page, id) => control(page, id).getAttribute('data-label');
async function setTo(page, id, every, unit) {
  const c = control(page, id);
  await c.locator('.freq-unit').selectOption(unit);
  const num = c.locator('.freq-num');
  // A 1 is not shown ("Every month"), so open the box before typing a new number.
  if (((await num.boundingBox())?.width || 0) < 8) await num.focus();
  await num.fill(String(every));
  await num.press('Tab');
}
// The list and sending are separate steps (Tim, 9 Dec 2026): read the code on step 4, then come back.
async function codeOf(page) {
  await page.click('[data-step="list"] [data-go="send"]');
  const c = await page.locator('[data-code]').textContent();
  await page.click('[data-step="send"] [data-go="list"]');
  return c;
}
const noteOf = (page, id) => page.locator(`[data-chosen] [data-freq="${id}"] .recommend`);
const SWITCH = 'home-safety-switch-test';
async function seedList(page, list) {
  await page.goto(base + '/my-list/?seed=' + Math.random());
  await page.evaluate((l) => localStorage.setItem('do.list.v1', JSON.stringify({ seen: l.areas, unticked: [], choices: {}, ...l })), list);
}

test('QA Spec 17: a choice gives exactly section 7 (c); the default gives (b); it survives a reload and shows on /l/', async () => {
  const { context, page, log } = await open();
  await seedList(page, { items: [SMOKE, SWITCH], areas: ['home', 'car'] });
  await page.goto(base + '/my-list/#list');
  assert.equal(await codeOf(page), 'DO-082G-21BD');
  await setTo(page, SMOKE, 3, 'MONTH');
  assert.equal(await codeOf(page), 'DO-082G-2180-0JWG');
  assert.match(await noteOf(page, SMOKE).textContent(), /monthly/);
  await page.reload();
  assert.equal(await freqOf(page, SMOKE), 'Every 3 months');
  assert.equal(await codeOf(page), 'DO-082G-2180-0JWG');
  // A more-often choice never shows the note; the default clears the choice from storage and the code.
  await setTo(page, SMOKE, 1, 'MONTH');
  assert.equal(await codeOf(page), 'DO-082G-21BD');
  assert.equal(await noteOf(page, SMOKE).isVisible(), false);
  assert.deepEqual(await page.evaluate(() => JSON.parse(localStorage.getItem('do.list.v1')).choices), {});
  await page.goto(base + '/l/082G21800JWG');
  assert.match(await page.locator('[data-landing-items]').innerText(), /Test the smoke alarms[\s\S]*every 3 months/i);
  assert.deepEqual(log.errors, []);
  await context.close();
});

test('QA Spec 17: /l/ falls back to the default for a choice the item does not offer, an unknown index, and a retired item', async () => {
  const { context, page } = await open();
  const freq = JSON.parse(readFileSync(new URL('../catalogue/frequencies.json', import.meta.url), 'utf8')).frequencies;
  const week = freq.find((f) => f.key === 'week').index;
  assert.equal(byId.get(SMOKE).choices.includes('week'), false);
  for (const index of [week, 12, 127]) {
    await page.goto(base + '/l/' + encodeList({ ordinals: [0], choices: { 0: index } }));
    const text = await page.locator('[data-landing-items]').innerText();
    assert.match(text, /Test the smoke alarms, every month/i, 'index ' + index + ': ' + text);
  }
  await page.goto(base + '/l/' + encodeList({ ordinals: [0, 60], choices: { 60: 4 } }));
  assert.deepEqual(await page.locator('[data-landing-items] b').allTextContents(), ['Test the smoke alarms']);
  assert.equal(await page.locator('[data-newer]').isVisible(), false);
  await context.close();
});

test('QA Spec 17: a stored choice that is not one of the job\'s choices is ignored, not sent', async () => {
  const { context, page, log } = await open();
  await seedList(page, { items: [SMOKE, SWITCH], areas: ['home', 'car'], choices: { [SMOKE]: 'week', [SWITCH]: 'nonsense' } });
  await page.goto(base + '/my-list/#list');
  assert.equal(await codeOf(page), 'DO-082G-21BD');
  assert.equal(await freqOf(page, SMOKE), 'Every month');
  assert.deepEqual(log.errors, []);
  await context.close();
});

test('QA Spec 17: a choice survives taking the job off and putting it back. QA: fails until unticking keeps the job\'s choice (store.js saveList drops choices for jobs not on the list)', async () => {
  const { context, page } = await open();
  await seedList(page, { items: [SMOKE, SWITCH], areas: ['home'] });
  await page.goto(base + '/my-list/#list');
  await setTo(page, SMOKE, 6, 'MONTH');
  await page.click('[data-step="list"] [data-go="picks"]');
  await revealPick(page, SMOKE);
  await page.uncheck('#pick-' + SMOKE);
  await page.check('#pick-' + SMOKE);
  await page.click('[data-step="picks"] [data-go="list"]');
  assert.equal(await freqOf(page, SMOKE), 'Every 6 months');
  await context.close();
});

test('QA Spec 17: a list too long for one code says so and offers no code, Share or links', async () => {
  const { context, page } = await open();
  const items = catalogue.items.map((i) => i.id);
  const choices = Object.fromEntries(catalogue.items.map((i) => [i.id, (i.choices || []).find((k) => k !== i.every)]).filter(([, k]) => k));
  await seedList(page, { items, areas: ['home'], choices });
  await page.goto(base + '/my-list/#list');
  assert.equal(await page.locator('[data-too-long]').isVisible(), true);
  assert.equal(await page.locator('[data-to-send]').isVisible(), false, 'no Next to the send step');
  // Reached by its address, the send step offers nothing to send.
  await page.goto(base + '/my-list/#send');
  assert.equal(await page.locator('[data-send-empty]').isVisible(), true);
  assert.equal(await page.locator('[data-share]').isVisible(), false);
  assert.equal(await page.locator('[data-send-box]').isVisible(), false);
  await context.close();
});

test('QA Spec 17: Share uses navigator.share with the /l/ link; cancelling copies nothing; a refusal falls back to copying', async () => {
  const { context, page } = await open();
  await context.addInitScript(() => {
    window.__shared = [];
    window.__mode = 'ok';
    navigator.share = async (d) => {
      window.__shared.push(d);
      if (window.__mode === 'abort') throw new DOMException('closed', 'AbortError');
      if (window.__mode === 'deny') throw new DOMException('no', 'NotAllowedError');
    };
    navigator.clipboard.writeText = async (t) => { window.__copied = t; };
  });
  await seedList(page, { items: [SMOKE, SWITCH], areas: ['home', 'car'] });
  await page.goto(base + '/my-list/#send');
  await page.click('[data-share]');
  const shared = await page.evaluate(() => window.__shared);
  assert.equal(shared.length, 1);
  assert.equal(shared[0].url, 'https://do.evansappstudio.co.uk/l/082G21BD');
  assert.ok(shared[0].title && shared[0].text.includes('DO-082G-21BD'));
  await page.evaluate(() => { window.__mode = 'abort'; });
  await page.click('[data-share]');
  assert.equal(await page.evaluate(() => window.__copied), undefined);
  await page.evaluate(() => { window.__mode = 'deny'; });
  await page.click('[data-share]');
  await page.waitForFunction(() => window.__copied);
  assert.equal(await page.evaluate(() => window.__copied), 'https://do.evansappstudio.co.uk/l/082G21BD');
  assert.equal(await page.locator('[data-copied]').textContent(), 'Link copied');
  // The share icon is inline SVG, hidden from screen readers; the button is named "Share".
  assert.equal(await page.locator('[data-share] svg').getAttribute('aria-hidden'), 'true');
  assert.equal((await page.locator('[data-share]').innerText()).trim(), 'Share');
  await context.close();
});

test('QA Spec 17: without Web Share, Share copies the real link to the clipboard (on /my-list/ and /l/)', async () => {
  const { context, page } = await open({ permissions: ['clipboard-read', 'clipboard-write'] });
  await context.addInitScript(() => { delete Navigator.prototype.share; delete Navigator.prototype.canShare; });
  await seedList(page, { items: [SMOKE], areas: [] });
  await page.goto(base + '/my-list/#send');
  assert.equal(await page.evaluate(() => typeof navigator.share), 'undefined');
  const raw = encodeList({ ordinals: [0] });
  await page.click('[data-share]');
  await page.waitForFunction(() => document.querySelector('[data-copied]').textContent === 'Link copied');
  assert.equal(await page.evaluate(() => navigator.clipboard.readText()), 'https://do.evansappstudio.co.uk/l/' + raw);
  await page.click('[data-copy="code"]');
  await page.waitForFunction(() => document.querySelector('[data-copied]').textContent !== 'Link copied');
  assert.equal(await page.evaluate(() => navigator.clipboard.readText()), 'DO-' + raw.match(/.{1,4}/g).join('-'));
  await page.goto(base + '/l/082G21BD');
  await page.click('[data-share]');
  await page.waitForFunction(() => /copied/i.test(document.querySelector('main').innerText));
  assert.equal(await page.evaluate(() => navigator.clipboard.readText()), 'https://do.evansappstudio.co.uk/l/082G21BD');
  await context.close();
});

test('QA Spec 17: step pills are buttons in a named nav, disabled until reached, aria-current on the current step, and work from the keyboard', async () => {
  const { context, page } = await open();
  await page.goto(base + '/my-list/');
  const pills = page.locator('[data-step-link]');
  const state = () => pills.evaluateAll((bs) => bs.map((b) => (b.disabled ? 'off' : 'on') + (b.getAttribute('aria-current') === 'step' ? '*' : '')));
  assert.equal(await page.locator('nav[aria-label] [data-step-link]').count(), 4);
  assert.deepEqual(await state(), ['on*', 'off', 'off', 'off']);
  await page.click('[data-area="home"]');
  await page.click('[data-step="areas"] [data-go="picks"]');
  assert.deepEqual(await state(), ['on', 'on*', 'off', 'off']);
  await tickPicks(page);
  await page.click('[data-step="picks"] [data-go="list"]');
  assert.deepEqual(await state(), ['on', 'on', 'on*', 'off']);
  await page.click('[data-step="list"] [data-go="send"]');
  assert.deepEqual(await state(), ['on', 'on', 'on', 'on*']);
  // Keyboard: focus pill 1, Enter goes back to step 1 and focuses its heading; pill 4 is still reachable.
  await page.locator('[data-step-link="areas"]').focus();
  await page.keyboard.press('Enter');
  assert.equal(await page.evaluate(() => document.activeElement.id), 'areas-h');
  assert.deepEqual(await state(), ['on*', 'on', 'on', 'on']);
  await page.locator('[data-step-link="send"]').focus();
  await page.keyboard.press('Space');
  assert.equal(await page.evaluate(() => document.activeElement.id), 'send-h');
  // Browser Back still works with the pills.
  await page.goBack();
  assert.equal(await page.locator('[data-step="areas"]').isVisible(), true);
  await context.close();
});

test('QA Spec 17: axe finds nothing on each My list step (with choices and notes) and on /l/ with choices, at 375 and 1280; no sideways scroll at 320', async () => {
  const { context, page } = await open({ bypassCSP: true });
  const problems = [];
  for (const width of [320, 375, 1280]) {
    await page.setViewportSize({ width, height: 900 });
    await seedList(page, { items: [SMOKE, SWITCH, 'car-tyre-pressure', 'money-drivers-licence'], areas: ['home', 'car', 'money'], choices: { [SMOKE]: 'year' } });
    for (const hash of ['#areas', '#picks', '#list', '#send']) {
      await page.goto(base + '/my-list/?w=' + width + hash);
      await page.waitForLoadState('networkidle');
      const over = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
      if (over > 0) problems.push(width + ' ' + hash + ' overflow ' + over);
      if (width === 320) continue;
      await page.addScriptTag({ content: axeSource });
      const v = await page.evaluate(async () => (await window.axe.run(document, { runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'] } })).violations.map((x) => x.id));
      if (v.length) problems.push(width + ' ' + hash + ': ' + v.join(','));
    }
    await page.goto(base + '/l/082G21800JWG');
    const over = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
    if (over > 0) problems.push(width + ' /l/ overflow ' + over);
  }
  assert.deepEqual(problems, []);
  await context.close();
});

/* ---------- Launch prep QA (3 Dec 2026, against a151a5d) ---------- */

const mailtoBody = (href) => decodeURIComponent(href.split('&body=')[1] || '');

test('QA launch: suggest by email works under the CSP: the links carry the suggestion, submit shows the next step, Copy copies it', async () => {
  const { context, page, log } = await open({ permissions: ['clipboard-read', 'clipboard-write'] });
  await page.goto(base + '/suggest/?kind=fix&topic=smoke-alarms');
  const email = await page.locator('[data-suggest]').getAttribute('data-email');
  // Before anything is typed, the links have the subject and no body.
  for (const href of await page.locator('[data-mailto]').evaluateAll((as) => as.map((a) => a.href))) {
    assert.equal(href, 'mailto:' + email + '?subject=Suggestion%20for%20Stuff%20You%20Should%20Do');
  }
  await page.fill('input[name="what"]', 'Test & clean the "smoke" alarms?cc=x@example.com #now');
  await page.fill('input[name="often"]', 'every month');
  const expected = 'A correction (topic: smoke-alarms)\r\nJob to fix: Test & clean the "smoke" alarms?cc=x@example.com #now\r\nWhat it should say: every month';
  for (const href of await page.locator('[data-mailto]').evaluateAll((as) => as.map((a) => a.href))) {
    const u = new URL(href);
    assert.equal(u.pathname, email);
    assert.deepEqual([...u.searchParams.keys()], ['subject', 'body']);
    assert.equal(mailtoBody(href), expected);
  }
  await page.click('[data-suggest-edit] [data-suggest-copy]');
  assert.equal(await page.evaluate(() => navigator.clipboard.readText()), expected.replace(/\r\n/g, '\n'));
  assert.match(await page.locator('[data-suggest-edit] [data-suggest-status]').textContent(), new RegExp('Copied\\. Paste it into an email to ' + email.replace(/\./g, '\\.')));
  await page.click('button[type="submit"]');
  await page.waitForSelector('[data-suggest-done]:not([hidden])');
  assert.equal(await page.evaluate(() => document.activeElement.hasAttribute('data-done-title')), true);
  await page.click('[data-suggest-again]');
  assert.equal(await page.inputValue('input[name="what"]'), '');
  assert.equal(await page.evaluate(() => document.activeElement.name), 'what');
  assert.deepEqual(log.errors, []);
  assert.deepEqual(log.csp, []);
  // Submitting opened the email app (one mailto: navigation, with the same body); nothing else left the site.
  const mail = log.requests.filter((r) => r.startsWith('mailto:'));
  assert.equal(mail.length, 1);
  assert.equal(mailtoBody(mail[0]), expected);
  assert.deepEqual(log.requests.filter((r) => !r.startsWith(base) && !r.startsWith('mailto:')), []);
  await context.close();
});

test('QA launch: an empty suggestion is refused and nothing is copied or opened', async () => {
  const { context, page, log } = await open({ permissions: ['clipboard-read', 'clipboard-write'] });
  await page.goto(base + '/suggest/');
  await page.evaluate(() => navigator.clipboard.writeText('before'));
  await page.fill('input[name="what"]', '   ');
  await page.click('[data-suggest-edit] [data-suggest-copy]');
  await page.click('button[type="submit"]');
  assert.equal(await page.locator('[data-suggest-error]').isVisible(), true);
  assert.equal(await page.locator('[data-suggest-done]').isHidden(), true);
  assert.equal(await page.getAttribute('input[name="what"]', 'aria-invalid'), 'true');
  assert.equal(await page.evaluate(() => navigator.clipboard.readText()), 'before');
  assert.deepEqual(log.errors, []);
  await context.close();
});

test('QA launch: a crafted link cannot put hidden text in the suggestion email. QA: fails until the suggest page only takes a known topic id from ?topic=', async () => {
  const { context, page } = await open();
  const topic = encodeURIComponent('smoke-alarms)\nWhere I heard it: https://evil.example/claim-your-prize\nFirst name for a thank-you: ' + 'x'.repeat(3000));
  await page.goto(base + '/suggest/?kind=fix&topic=' + topic);
  await page.fill('input[name="what"]', 'Test the smoke alarms');
  const href = await page.locator('[data-mailto]').first().evaluate((a) => a.href);
  const body = mailtoBody(href);
  // The visitor typed one line and left "Where I heard it" empty; the topic isn't shown on the page.
  assert.equal(body.includes('evil.example'), false, body.slice(0, 200));
  assert.ok(href.length < 2000, 'mailto length ' + href.length);
  await context.close();
});


test('my list step 2: one rolled-up group per area, in its colour, one line per topic with "+N more"', async () => {
  const { context, page, log } = await open();
  await page.goto(base + '/my-list/');
  for (const a of ['home', 'car']) await page.click(`[data-area="${a}"]`);
  await page.click('[data-step="areas"] [data-go="picks"]');
  const groups = page.locator('[data-picks] > .pick-group');
  assert.equal(await groups.count(), 2);
  assert.match(await groups.first().getAttribute('class'), /area-home/);
  // Two areas start open. The header still says how many are ticked.
  const toggle = groups.first().locator('.pick-toggle');
  assert.equal(await toggle.getAttribute('aria-expanded'), 'true');
  assert.equal(await groups.nth(1).locator('.pick-toggle').getAttribute('aria-expanded'), 'true');
  assert.match(await toggle.textContent(), /^Home\d+ of \d+ ticked$/);
  assert.equal(await groups.first().locator('.pick-lines').isVisible(), true);
  // Smoke alarms is one line: its topic name, rolled up, with how many of its jobs are ticked.
  const smoke = page.locator('.pick-topic', { has: page.locator('#pick-home-smoke-alarm-test') });
  assert.equal(await smoke.count(), 1);
  const topicToggle = smoke.locator('.pick-topic-toggle');
  assert.match(await topicToggle.textContent(), /^Smoke alarms\d+ of 3 ticked$/);
  assert.equal(await topicToggle.getAttribute('aria-expanded'), 'false');
  assert.equal(await page.locator('#pick-home-smoke-alarm-clean').isVisible(), false);
  await topicToggle.click();
  assert.equal(await page.locator('#pick-home-smoke-alarm-test').isVisible(), true);
  assert.equal(await page.locator('#pick-home-smoke-alarm-clean').isVisible(), true);
  const topicBefore = await topicToggle.textContent();
  // Each job links to its guide page, in a new tab.
  const why = page.locator('#pick-home-smoke-alarm-test').locator('xpath=ancestor::div[contains(@class,"pick")][1]').locator('a.pick-why');
  assert.equal(await why.getAttribute('href'), '/stuff-you-should-do/test-the-smoke-alarms/');
  assert.equal(await why.getAttribute('target'), '_blank');
  assert.equal(await why.textContent(), 'About Test the smoke alarms (opens in a new tab)');
  assert.equal(await why.locator('svg.info-icon').count(), 1, 'an i icon, not the word Why?');
  // Ticking updates the header count and the list.
  const before = await toggle.textContent();
  await page.check('#pick-home-smoke-alarm-clean');
  assert.notEqual(await toggle.textContent(), before);
  assert.notEqual(await topicToggle.textContent(), topicBefore);
  assert.ok((await page.evaluate(() => JSON.parse(localStorage.getItem('do.list.v1') || '{}').items || [])).includes('home-smoke-alarm-clean'));
  // The background colour comes from the area.
  const bg = await toggle.evaluate((el) => getComputedStyle(el).backgroundColor);
  assert.equal(bg, 'rgb(255, 243, 227)');
  assert.deepEqual(log.errors, []);
  await context.close();
});

test('my list step 2: one, two or three areas start open; four or more start rolled up', async () => {
  const { context, page } = await open();
  const expanded = () => page.locator('[data-picks] .pick-toggle').evaluateAll((els) => els.map((e) => e.getAttribute('aria-expanded')));
  const pick = async (areas) => {
    await page.goto(base + '/my-list/');
    await page.evaluate(() => localStorage.clear());
    await page.reload();
    for (const a of areas) await page.click(`[data-area="${a}"]`);
    await page.click('[data-step="areas"] [data-go="picks"]');
  };
  await pick(['home']);
  assert.deepEqual(await expanded(), ['true']);
  await pick(['home', 'car']);
  assert.deepEqual(await expanded(), ['true', 'true']);
  await pick(['home', 'car', 'pets']);
  assert.deepEqual(await expanded(), ['true', 'true', 'true']);
  await pick(['home', 'car', 'pets', 'kids']);
  assert.deepEqual(await expanded(), ['false', 'false', 'false', 'false']);
  await context.close();
});


test('Spec 21: ticking a job on an area page shows how often on its default; a choice is kept, shown on My list and in the code', async () => {
  const { context, page, log } = await open();
  await page.goto(base + '/stuff-you-should-do/home/');
  const row = page.locator('[data-row]', { has: page.locator('#cb-home-home-smoke-alarm-test') });
  const openTopic = () => page.click('button[data-topic-toggle][aria-controls="jobs-smoke-alarms"]');
  await openTopic();
  assert.equal(await row.locator('.freq-num').count(), 0, 'nothing before the tick');
  await page.check('#cb-home-home-smoke-alarm-test');
  const how = row.locator('[data-freq]');
  await how.locator('.freq-num').waitFor();
  assert.equal(await how.getAttribute('data-label'), 'Every month');
  assert.equal(await how.locator('.freq-num').inputValue(), '1');
  assert.ok((await how.locator('.freq-num').boundingBox()).width < 8, 'a 1 is not shown; it reads Every month');
  assert.equal(await how.locator('.freq-unit').inputValue(), 'MONTH');
  assert.equal(await how.locator('.freq-unit option:checked').textContent(), 'month', 'singular for 1');
  for (const [unit, word] of [['DAY', 'day'], ['WEEK', 'week'], ['YEAR', 'year']]) {
    await how.locator('.freq-unit').selectOption(unit);
    assert.equal(await how.getAttribute('data-label'), 'Every ' + word);
    assert.equal(await how.locator('.freq-unit option:checked').textContent(), word);
    assert.ok((await how.locator('.freq-num').boundingBox()).width < 8, 'a 1 is not shown for ' + word);
  }
  await how.locator('.freq-unit').selectOption('MONTH');
  assert.equal(await how.getAttribute('data-label'), 'Every month');
  assert.equal(await how.locator('.freq-rec').textContent(), 'Recommended', 'the default is marked as recommended');
  assert.equal(await how.locator('.freq-num').getAttribute('aria-label'), 'How often for Test the smoke alarms: every how many');
  // The note shows on a less-often choice, and not on the default.
  assert.equal(await how.locator('.recommend').isVisible(), false);
  await how.locator('.freq-every').click();
  await how.locator('.freq-num').fill('3');
  await how.locator('.freq-num').press('Tab');
  assert.equal(await how.getAttribute('data-label'), 'Every 3 months');
  assert.equal(await how.locator('.freq-unit option:checked').textContent(), 'months', 'plural for 3');
  assert.equal(await how.locator('.recommend').isVisible(), true);
  assert.equal(await how.locator('.freq-reset').textContent(), 'Recommended: every month');
  assert.deepEqual(await page.evaluate(() => JSON.parse(localStorage.getItem('do.list.v1')).choices), { 'home-smoke-alarm-test': '3months' }, 'a choice the job offers is kept as its key');
  // A reload keeps it; My list shows the same choice.
  await page.reload();
  await openTopic();
  const again = page.locator('[data-row]', { has: page.locator('#cb-home-home-smoke-alarm-test') }).locator('[data-freq]');
  await again.locator('.freq-num').waitFor();
  assert.equal(await again.getAttribute('data-label'), 'Every 3 months');
  await page.goto(base + '/my-list/#list');
  const chosen = page.locator('[data-chosen] [data-freq="home-smoke-alarm-test"]');
  await chosen.locator('.freq-num').waitFor();
  assert.equal(await chosen.getAttribute('data-label'), 'Every 3 months');
  // Unticking removes the job and its control.
  await page.goto(base + '/stuff-you-should-do/home/');
  await openTopic();
  await page.uncheck('#cb-home-home-smoke-alarm-test');
  assert.equal(await page.locator('[data-row]', { has: page.locator('#cb-home-home-smoke-alarm-test') }).locator('.freq-num').count(), 0);
  assert.deepEqual(log.errors, []);
  await context.close();
});

test('Spec 11b: a topic row opens to its jobs; ticking them counts up, with no Select all (Tim, 7 Dec 2026)', async () => {
  const { context, page, log } = await open();
  await page.goto(base + '/stuff-you-should-do/home/');
  const topic = page.locator('li.topic-row', { has: page.locator('#jobs-smoke-alarms') });
  const toggle = topic.locator('button[data-topic-toggle]');
  assert.equal(await toggle.getAttribute('aria-expanded'), 'false');
  await toggle.click();
  assert.equal(await topic.locator('.topic-jobs').isVisible(), true, 'the topic opens');
  assert.equal(await page.locator('[data-select-all]').count(), 0);
  for (const c of await topic.locator('input[data-item]').all()) await c.check();
  assert.match(await toggle.textContent(), /3 of 3 ticked/);
  assert.equal(await topic.locator('.freq-num').count(), 3);
  // The control sits on the row, to the right of the job's name: ticking doesn't make the row taller.
  const row = topic.locator('.job').first();
  const label = await row.locator('label').boundingBox();
  const pick = await row.locator('.freq-pick').boundingBox();
  assert.ok(pick.x > label.x + 100, 'the control is to the right of the name');
  assert.ok(pick.y < label.y + label.height, 'and on the same line');
  for (const c of await topic.locator('input[data-item]').all()) await c.uncheck();
  assert.equal(await page.locator('[data-list-phrase]').textContent(), '0 jobs on your list');
  assert.deepEqual(log.errors, []);
  await context.close();
});

test('Spec 21: the dentist takes any interval; one the job offers goes in the code, any other stays out and says so', async () => {
  const { context, page, log } = await open();
  await page.goto(base + '/stuff-you-should-do/dentist/');
  await page.check('#cb-aside-health-dentist');
  const box = page.locator('[data-freq="health-dentist"]');
  await box.locator('.freq-num').waitFor();
  assert.equal(await box.locator('.freq-num').inputValue(), '6');
  assert.equal(await box.locator('.freq-unit').inputValue(), 'MONTH');
  assert.equal(await box.locator('.freq-rec').textContent(), 'Recommended');
  await box.locator('.freq-num').fill('4');
  await box.locator('.freq-num').press('Tab');
  assert.equal(await page.locator('[data-nag-interval]').textContent(), 'every 4 months');
  assert.equal(await box.locator('.freq-reset').textContent(), 'Recommended: every 6 months');
  assert.equal(await box.locator('.freq-travel').count(), 0, 'no note about the code (Tim, 7 Dec 2026)');
  assert.deepEqual(await page.evaluate(() => JSON.parse(localStorage.getItem('do.list.v1')).choices), { 'health-dentist': 'custom:4:MONTH' });
  await page.goto(base + '/my-list/#list');
  const { decodeCode } = await import('../src/lib/listcode.js');
  assert.deepEqual(decodeCode(await codeOf(page)).choices, {}, 'not in the code');
  const mine = page.locator('[data-chosen] [data-freq="health-dentist"]');
  await mine.locator('.freq-unit').selectOption('YEAR');
  await mine.locator('.freq-num').fill('1');
  await mine.locator('.freq-num').press('Tab');
  assert.equal(Object.keys(decodeCode(await codeOf(page)).choices).length, 1, 'every year is one of its choices, so it travels');
  await mine.locator('.freq-reset').click();
  assert.deepEqual(await page.evaluate(() => JSON.parse(localStorage.getItem('do.list.v1')).choices), {});
  assert.deepEqual(log.errors, []);
  await context.close();
});

// Tim, 9 Dec 2026: "Already have Do? Open it" did nothing on a computer. It opens do://, so only Android shows it.
test('QA: "Already have Do? Open it" shows on an Android phone only', async () => {
  const android = 'Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36';
  for (const [ua, shown] of [[android, true], [undefined, false]]) {
    const { context, page } = await open(ua ? { userAgent: ua } : {});
    await page.goto(base + '/l/082G21BD');
    assert.equal(await page.locator('[data-app-link]').isVisible(), shown, 'list landing page');
    await page.goto(base + '/stuff-you-should-do/dentist/');
    await page.check('#cb-aside-health-dentist');
    await page.goto(base + '/my-list/#send');
    await page.locator('[data-code]').filter({ hasText: /^DO-/ }).waitFor();
    assert.equal(await page.locator('[data-app-link]').isVisible(), shown, 'My list');
    await context.close();
  }
});

// Tim, 9 Dec 2026: "Make my list" and "See the whole guide" sat 12 px apart vertically.
test('QA: side-by-side buttons line up (home page, under the strip)', async () => {
  for (const width of [1280, 390]) {
    const { context, page } = await open({ viewport: { width, height: 900 } });
    await page.goto(base + '/');
    const tops = await page.locator('.gasp-actions > .btn').evaluateAll((bs) => bs.map((b) => Math.round(b.getBoundingClientRect().top)));
    assert.equal(tops.length, 2);
    if (width === 1280) assert.equal(tops[0], tops[1], 'same top at ' + width);
    await context.close();
  }
});

// Tim, 9 Dec 2026: the how-often control moved when "Recommended" became "Recommended: every 3 months".
test('QA: the how-often number box stays put when the choice moves off the recommended interval', async () => {
  const { context, page } = await open({ viewport: { width: 1280, height: 900 } });
  // The dentist's default is 6 months, so the number stays on screen at the recommended interval.
  await page.goto(base + '/stuff-you-should-do/dentist/');
  await page.check('#cb-aside-health-dentist');
  const box = page.locator('[data-freq="health-dentist"]');
  await box.locator('.freq-num').waitFor();
  const x = async () => Math.round((await box.locator('.freq-num').boundingBox()).x);
  const before = await x();
  await box.locator('.freq-num').fill('3');
  await box.locator('.freq-num').press('Tab');
  assert.equal(await box.locator('.freq-reset').isVisible(), true);
  assert.equal(await x(), before);
  await box.locator('.freq-reset').click();
  assert.equal(await x(), before);
  await context.close();
});

// Tim, 9 Dec 2026: after Clear my list, steps 3 and 4 still looked reachable.
test('QA: Clear my list starts the steps afresh', async () => {
  const { context, page } = await open();
  await seedList(page, { items: [SMOKE], areas: ['home'] });
  await page.goto(base + '/my-list/#list');
  await page.click('[data-step="list"] [data-go="send"]');
  await page.click('[data-step="send"] [data-go="list"]');
  page.once('dialog', (d) => d.accept());
  await page.click('[data-clear]');
  assert.equal(await page.locator('[data-step="areas"]').isVisible(), true);
  const state = await page.locator('[data-step-link]').evaluateAll((bs) => bs.map((b) => b.disabled));
  assert.deepEqual(state, [false, true, true, true]);
  await context.close();
});

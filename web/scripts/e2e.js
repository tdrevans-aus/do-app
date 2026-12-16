// Browser checks of the list, search, list builder (with Spec 17's frequency choices, step
// pills and Share) and landing page, in Chromium against a local server.
// Usage: npm run build && node scripts/e2e.js
import assert from 'node:assert/strict';
import path from 'node:path';
import { execSync } from 'node:child_process';
import { pathToFileURL } from 'node:url';
import { createServer } from './serve.js';
import { readFileSync } from 'node:fs';
// Read from the snapshot, so a catalogue rename (PR #34) doesn't break the check.
const GFCI_TITLE = JSON.parse(readFileSync(new URL('../catalogue/sysd.json', import.meta.url), 'utf8')).items.find((i) => i.id === 'home-safety-switch-test').title;

async function loadPlaywright() {
  try {
    return await import('playwright');
  } catch {
    const root = execSync('npm root -g').toString().trim();
    return import(pathToFileURL(path.join(root, 'playwright', 'index.mjs')).href);
  }
}

const { chromium } = await loadPlaywright();
const server = createServer();
await new Promise((r) => server.listen(0, r));
const base = 'http://localhost:' + server.address().port;
const browser = await chromium.launch();
const results = [];
async function check(name, fn, opts = {}) {
  const context = await browser.newContext({ timezoneId: opts.tz || 'America/New_York', locale: 'en-US', permissions: opts.permissions || [] });
  if (opts.init) await context.addInitScript(opts.init);
  const page = await context.newPage();
  const errors = [];
  page.on('pageerror', (e) => errors.push(e.message));
  try {
    await fn(page);
    assert.deepEqual(errors, []);
    results.push(['pass', name]);
  } catch (e) {
    results.push(['FAIL', name + ': ' + e.message.split('\n').slice(0, 6).join(' ')]);
  }
  await context.close();
}
const count = (page) => page.locator('.site-header [data-list-count]').textContent();
// Spec 11b: a job's own tickbox on its topic page (in the aside, or on its job card).
const tick = (page, id) => page.locator(`#cb-aside-${id}[data-item], #cb-card-${id}[data-item]`).first().click();
// The "how often" control for a job on My list (Spec 21: every [n] [unit]), and what it says.
const control = (page, id) => page.locator(`[data-chosen] [data-freq="${id}"]`);
const freq = (page, id) => control(page, id).getAttribute('data-label');
// The list and sending are separate steps (Tim, 9 Dec 2026): read the code on step 4, then come back.
const codeOf = async (page) => {
  await page.click('[data-step="list"] [data-go="send"]');
  const c = await page.locator('[data-code]').textContent();
  await page.click('[data-step="send"] [data-go="list"]');
  return c;
};
const note = (page, id) => page.locator(`[data-chosen] [data-freq="${id}"] .recommend`);
// Type an interval, as a person would: the unit, then the number, then move on.
async function setTo(page, id, every, unit) {
  const c = control(page, id);
  await c.locator('.freq-unit').selectOption(unit);
  const num = c.locator('.freq-num');
  // A 1 is not shown ("Every month"), so open the box before typing a new number.
  if (((await num.boundingBox())?.width || 0) < 8) await num.focus();
  await num.fill(String(every));
  await num.press('Tab');
}

await check('topic page: the tickbox updates the header count, shows how often and survives a reload', async (page) => {
  await page.goto(base + '/stuff-you-should-do/safety-switches/');
  assert.equal(await count(page), '0');
  const box = page.locator('#cb-aside-home-safety-switch-test');
  await box.check();
  assert.equal(await count(page), '1');
  const how = page.locator('aside [data-freq="home-safety-switch-test"]');
  await how.locator('.freq-num').waitFor();
  assert.equal(await how.getAttribute('data-label'), 'Every 3 months');
  assert.equal(await how.locator('.freq-rec').textContent(), 'Recommended');
  await page.reload();
  assert.equal(await count(page), '1');
  assert.equal(await page.locator('#cb-aside-home-safety-switch-test').isChecked(), true);
  await page.locator('#cb-aside-home-safety-switch-test').uncheck();
  assert.equal(await count(page), '0');
});

await check('Spec 17: topic page shows the default, the choices and the sources; no region panel, whatever the time zone', async (page) => {
  await page.goto(base + '/stuff-you-should-do/safety-switches/');
  assert.equal(await page.locator('[data-how="home-safety-switch-test"]').textContent(), 'Every 3 months');
  // The slider shows the choices; the page does not list them (Tim, 5 Dec 2026).
  assert.equal(await page.locator('[data-choices]').count(), 0);
  assert.equal(await page.locator('select').count(), 0);
  const text = await page.locator('main').innerText();
  assert.doesNotMatch(text, /Where you live|Western Australia|Australia|local rules/i);
  assert.equal(await page.locator('[data-sources] ul.sources a').count(), 2);
  assert.match(await page.locator('[data-sources-note]').textContent(), /^Advice varies by place; check your local /);
  assert.equal(await page.locator('[data-nag-interval]').textContent(), 'every 3 months');
}, { tz: 'Australia/Perth' });
// Area pages are one row per topic (Tim, 5 Dec 2026): the Smoke alarms row opens to its three jobs.
await check('area page: a topic row opens, ticks share the list, and its count follows', async (page) => {
  await page.goto(base + '/stuff-you-should-do/home/');
  const more = page.locator('button[data-topic-toggle][aria-controls="jobs-smoke-alarms"]');
  assert.equal(await page.locator('#jobs-smoke-alarms').isVisible(), false);
  assert.match(await more.textContent(), /Smoke alarms\s*0 of 3 ticked/);
  await more.click();
  assert.equal(await more.getAttribute('aria-expanded'), 'true');
  assert.equal(await page.locator('#jobs-smoke-alarms').isVisible(), true);
  await page.check('#cb-home-home-smoke-alarm-test');
  assert.match(await more.textContent(), /1 of 3 ticked/);
  await page.check('#cb-home-home-smoke-alarm-clean');
  await page.check('#cb-home-home-smoke-alarm-expiry');
  assert.equal(await count(page), '3');
  assert.match(await page.locator('[data-list-phrase]').textContent(), /3 jobs on your list/);
  assert.equal(await page.locator('[data-select-all]').count(), 0);
  await page.uncheck('#cb-home-home-smoke-alarm-test');
  assert.equal(await count(page), '2');
});

await check('guide search: keywords match ("dmv"), nothing found offers a suggestion', async (page) => {
  await page.goto(base + '/stuff-you-should-do/');
  // Spec 17: "rego" is no longer a keyword; the US words are.
  await page.fill('[data-search]', 'dmv');
  assert.match(await page.locator('[data-result-list]').textContent(), /Renew the car registration/);
  await page.fill('[data-search]', 'zzzz');
  assert.match(await page.locator('[data-result-line]').textContent(), /Nothing found\. Suggest it\?/);
  await page.goto(base + '/stuff-you-should-do/?q=gutters');
  assert.match(await page.locator('[data-result-line]').textContent(), /2 found/);
});

/** Nothing starts ticked (Tim, 9 Dec 2026): open the job's group and topic if rolled up, then tick it. */
async function tickPick(page, id) {
  await page.evaluate((id) => {
    const box = document.getElementById('pick-' + id);
    for (const b of [box.closest('.pick-group')?.querySelector('.pick-toggle'), box.closest('.pick-topic')?.querySelector('.pick-topic-toggle')]) {
      if (b && b.getAttribute('aria-expanded') === 'false') b.click();
    }
  }, id);
  await page.check('#pick-' + id);
}

await check('build my list: areas, nothing pre-ticked, code and links that decode back', async (page) => {
  await page.goto(base + '/my-list/');
  await page.click('[data-go="picks"]');
  assert.equal(await page.locator('[data-areas-error]').isVisible(), true);
  await page.click('[data-area="home"]');
  await page.click('[data-area="car"]');
  await page.click('[data-go="picks"]');
  assert.equal(await page.locator('[data-picks] input:checked').count(), 0, 'nothing starts ticked');
  for (const id of ['home-smoke-alarm-test', 'car-service']) await tickPick(page, id);
  await page.click('[data-step="picks"] [data-go="list"]');
  const titles = await page.locator('[data-chosen] b').allTextContents();
  await page.click('[data-step="list"] [data-go="send"]');
  const code = await page.locator('[data-code]').textContent();
  assert.match(code, /^DO-[0-9A-Z]{4}(-[0-9A-Z]{1,4})+$/);
  const play = await page.locator('[data-play-link]').getAttribute('href');
  const raw = code.replace(/^DO-/, '').replace(/-/g, '');
  assert.equal(play, 'https://play.google.com/store/apps/details?id=com.evansappstudio.doapp&referrer=sysd%3D' + raw);
  assert.equal(await page.locator('[data-app-link]').getAttribute('href'), 'do://import?list=' + raw);
  await page.goto(base + '/l/' + raw);
  assert.deepEqual(await page.locator('[data-landing-items] b').allTextContents(), titles);
  // Spec 17: the code carries no region, so the landing page names none.
  const meta = await page.locator('[data-landing-meta]').textContent();
  assert.doesNotMatch(meta, /Set up for|Western Australia/);
  assert.doesNotMatch(await page.locator('main').innerText(), /Set up for/);
  assert.match(meta, /Looks after: a home I own and a car/);
});

await check('build my list: an unticked suggestion stays unticked after adding another area', async (page) => {
  await page.goto(base + '/my-list/');
  await page.click('[data-area="home"]');
  await page.click('[data-go="picks"]');
  const box = page.locator('#pick-home-smoke-alarm-test');
  assert.equal(await box.isChecked(), false, 'nothing starts ticked');
  // The smoke alarms topic is rolled up behind its name: open it first.
  await page.locator('.pick-topic', { has: box }).locator('.pick-topic-toggle').click();
  await box.check();
  await box.uncheck();
  await page.click('[data-step="picks"] [data-go="areas"]');
  await page.click('[data-area="car"]');
  await page.click('[data-go="picks"]');
  assert.equal(await page.locator('#pick-home-smoke-alarm-test').isChecked(), false);
});

await check('nothing starts ticked, however many areas (Tim, 9 Dec 2026, replacing the Spec 17 pre-tick check)', async (page) => {
  await page.goto(base + '/my-list/');
  for (const a of ['home', 'car', 'kids', 'digital']) await page.click('[data-area="' + a + '"]');
  await page.click('[data-go="picks"]');
  assert.ok(await page.locator('[data-picks] input').count() > 5);
  assert.equal(await page.locator('[data-picks] input:checked').count(), 0);
});

await check('Spec 17 AT 5: a "how often" choice persists across reloads, shows the note, goes in the code and shows on /l/', async (page) => {
  await page.goto(base + '/stuff-you-should-do/test-the-smoke-alarms/');
  await tick(page, 'home-smoke-alarm-test');
  await page.goto(base + '/stuff-you-should-do/check-smoke-alarm-expiration-dates/');
  await tick(page, 'home-smoke-alarm-expiry');
  await page.goto(base + '/my-list/#list');
  assert.equal(await freq(page, 'home-smoke-alarm-test'), 'Every month', 'defaults to every');
  assert.equal(await control(page, 'home-smoke-alarm-test').locator('.freq-unit option').count(), 4, 'days, weeks, months, years');
  assert.equal(await note(page, 'home-smoke-alarm-test').isVisible(), false);
  const before = await codeOf(page);
  await setTo(page, 'home-smoke-alarm-test', 3, 'MONTH');
  assert.equal(await freq(page, 'home-smoke-alarm-test'), 'Every 3 months');
  assert.equal(await note(page, 'home-smoke-alarm-test').textContent(), 'Most fire services say test smoke alarms monthly.');
  assert.equal(await control(page, 'home-smoke-alarm-test').locator('.freq-reset').textContent(), 'Recommended: every month');
  const code = await codeOf(page);
  assert.notEqual(code, before);
  const stored = await page.evaluate(() => JSON.parse(localStorage.getItem('do.list.v1')));
  assert.deepEqual(stored.choices, { 'home-smoke-alarm-test': '3months' }, 'only the non-default choice is kept');
  await page.reload();
  assert.equal(await freq(page, 'home-smoke-alarm-test'), 'Every 3 months');
  assert.equal(await codeOf(page), code);
  const { decodeCode } = await import('../src/lib/listcode.js');
  const r = decodeCode(code);
  assert.deepEqual(r.choices, { 0: 4 }, 'ordinal 0 carries index 4 (3months); the default is left out');
  // The /l/ page shows the chosen frequency (choiceKey) and the default for the other one.
  await page.goto(base + '/l/' + r.raw);
  assert.equal(await page.locator('[data-landing-items] [data-how="home-smoke-alarm-test"]').textContent(), 'every 3 months');
  assert.equal(await page.locator('[data-landing-items] [data-how="home-smoke-alarm-expiry"]').textContent(), 'every year');
  // Back to the default: the note goes and the code is the plain one again.
  await page.goto(base + '/my-list/#list');
  await control(page, 'home-smoke-alarm-test').locator('.freq-reset').click();
  assert.equal(await freq(page, 'home-smoke-alarm-test'), 'Every month');
  assert.equal(await note(page, 'home-smoke-alarm-test').isVisible(), false);
  assert.equal(await codeOf(page), before);
  // A more-often choice shows no note (tire pressures: every 2 weeks).
  await page.goto(base + '/stuff-you-should-do/check-the-tire-pressures/');
  await tick(page, 'car-tyre-pressure');
  await page.goto(base + '/my-list/#list');
  await setTo(page, 'car-tyre-pressure', 2, 'WEEK');
  assert.equal(await freq(page, 'car-tyre-pressure'), 'Every 2 weeks');
  assert.equal(await note(page, 'car-tyre-pressure').isVisible(), false);
  await setTo(page, 'car-tyre-pressure', 3, 'MONTH');
  assert.equal(await freq(page, 'car-tyre-pressure'), 'Every 3 months');
  assert.match(await note(page, 'car-tyre-pressure').textContent(), /monthly/);
});

// Spec 21: any interval. One the job offers goes in the (version 2) code; any other stays on
// this device until the app reads version 3, and the control says so.
await check('Spec 21: any interval is kept and shown; only one of the job\'s choices goes in the code', async (page) => {
  await page.goto(base + '/stuff-you-should-do/test-the-smoke-alarms/');
  await tick(page, 'home-smoke-alarm-test');
  await page.goto(base + '/my-list/#list');
  const plain = await codeOf(page);
  await setTo(page, 'home-smoke-alarm-test', 10, 'DAY');
  assert.equal(await freq(page, 'home-smoke-alarm-test'), 'Every 10 days');
  assert.deepEqual((await page.evaluate(() => JSON.parse(localStorage.getItem('do.list.v1')))).choices, { 'home-smoke-alarm-test': 'custom:10:DAY' });
  assert.equal(await control(page, 'home-smoke-alarm-test').locator('.freq-travel').count(), 0, 'no note about the code (Tim, 7 Dec 2026)');
  assert.equal(await codeOf(page), plain, 'not in the code yet');
  // The unit menu follows the number: "1 day" but "10 days".
  assert.equal(await control(page, 'home-smoke-alarm-test').locator('.freq-unit option:checked').textContent(), 'days');
  await page.reload();
  assert.equal(await freq(page, 'home-smoke-alarm-test'), 'Every 10 days');
  // Out-of-range numbers are brought back into 1 to 99.
  await setTo(page, 'home-smoke-alarm-test', 0, 'WEEK');
  assert.equal(await freq(page, 'home-smoke-alarm-test'), 'Every week');
  await setTo(page, 'home-smoke-alarm-test', 250, 'WEEK');
  assert.equal(await freq(page, 'home-smoke-alarm-test'), 'Every 99 weeks');
});

await check('Spec 17 (QA S17-1): a choice survives taking the job off and back on, stays out of the code meanwhile, and Clear removes it', async (page) => {
  await page.goto(base + '/stuff-you-should-do/test-the-smoke-alarms/');
  await tick(page, 'home-smoke-alarm-test');
  await page.goto(base + '/my-list/#list');
  await setTo(page, 'home-smoke-alarm-test', 6, 'MONTH');
  assert.equal(await freq(page, 'home-smoke-alarm-test'), 'Every 6 months');
  await page.goto(base + '/stuff-you-should-do/test-the-smoke-alarms/');
  await tick(page, 'home-smoke-alarm-test');
  await page.goto(base + '/stuff-you-should-do/check-smoke-alarm-expiration-dates/');
  await tick(page, 'home-smoke-alarm-expiry');
  await page.goto(base + '/my-list/#list');
  const { decodeCode } = await import('../src/lib/listcode.js');
  assert.deepEqual(decodeCode(await codeOf(page)).choices, {}, 'off the list: not in the code');
  await page.goto(base + '/stuff-you-should-do/test-the-smoke-alarms/');
  await tick(page, 'home-smoke-alarm-test');
  await page.goto(base + '/my-list/#list');
  assert.equal(await freq(page, 'home-smoke-alarm-test'), 'Every 6 months');
  page.once('dialog', (d) => d.accept());
  await page.click('[data-clear]');
  assert.equal(await page.evaluate(() => localStorage.getItem('do.list.v1')), null, 'Clear removes the choices too');
});

await check('Spec 17: opening a list with a choice on this device keeps the choice', async (page) => {
  const { encodeList } = await import('../src/lib/listcode.js');
  await page.goto(base + '/l/' + encodeList({ ordinals: [0, 2], choices: { 0: 6 } }));
  await page.click('[data-edit-list]');
  await page.waitForURL(/\/my-list\//);
  assert.equal(await freq(page, 'home-smoke-alarm-test'), 'Every 6 months');
  assert.equal(await freq(page, 'home-safety-switch-test'), 'Every 3 months');
});

await check('Spec 17: a list too long for one code says so plainly', async (page) => {
  await page.goto(base + '/my-list/');
  const catalogue = await page.evaluate(() => fetch('/assets/catalogue.json').then((r) => r.json()));
  const choices = Object.fromEntries(catalogue.items.map((i) => [i.id, (i.choices || []).find((c) => c !== i.every)]));
  await page.evaluate((list) => localStorage.setItem('do.list.v1', JSON.stringify(list)), { items: catalogue.items.map((i) => i.id), areas: ['home'], seen: ['home'], unticked: [], choices });
  await page.goto(base + '/my-list/#list');
  assert.match(await page.locator('[data-too-long]').textContent(), /^This list is too long to fit in one code\. Take a few jobs off/);
  assert.equal(await page.locator('[data-to-send]').isVisible(), false, 'no Next while it is too long');
  // Setting jobs back to the default makes it fit again.
  await page.evaluate(() => {
    const list = JSON.parse(localStorage.getItem('do.list.v1'));
    list.choices = {};
    localStorage.setItem('do.list.v1', JSON.stringify(list));
  });
  await page.reload();
  assert.equal(await page.locator('[data-too-long]').isVisible(), false);
  assert.equal(await page.locator('[data-to-send]').isVisible(), true);
});

await check('Spec 17 F.2 and AT 8: step pills go back to reached steps; later steps are disabled; aria-current on the current one', async (page) => {
  await page.goto(base + '/my-list/');
  const pill = (s) => page.locator('[data-step-link="' + s + '"]');
  assert.equal(await pill('areas').getAttribute('aria-current'), 'step');
  assert.equal(await pill('picks').isDisabled(), true);
  assert.equal(await pill('list').isDisabled(), true);
  assert.equal(await pill('send').isDisabled(), true);
  await page.click('[data-area="home"]');
  await page.click('[data-go="picks"]');
  await tickPick(page, 'home-smoke-alarm-test');
  assert.equal(await pill('picks').getAttribute('aria-current'), 'step');
  assert.equal(await pill('areas').getAttribute('aria-current'), null);
  assert.equal(await pill('send').isDisabled(), true);
  await page.click('[data-step="picks"] [data-go="list"]');
  assert.equal(await pill('list').getAttribute('aria-current'), 'step');
  await page.click('[data-step="list"] [data-go="send"]');
  // Back to step 1 from the keyboard, then forward to a reached step with the pill.
  await pill('areas').focus();
  await page.keyboard.press('Enter');
  assert.equal(await page.locator('[data-step="areas"]').isVisible(), true);
  assert.equal(await page.evaluate(() => document.activeElement.id), 'areas-h');
  assert.equal(await pill('send').isDisabled(), false, 'send was reached');
  await pill('picks').click();
  assert.equal(await page.locator('[data-step="picks"]').isVisible(), true);
  await pill('send').click();
  assert.equal(await page.locator('[data-step="send"]').isVisible(), true);
  assert.equal(await pill('send').getAttribute('aria-current'), 'step');
});

await check('Spec 17 F.3 and AT 8: Share calls navigator.share with the title, text and /l/ link', async (page) => {
  await page.goto(base + '/stuff-you-should-do/dentist/');
  await tick(page, 'health-dentist');
  await page.goto(base + '/my-list/#send');
  await page.click('[data-share]');
  await page.waitForFunction(() => window.__shared.length > 0);
  const shared = await page.evaluate(() => window.__shared);
  const raw = (await page.locator('[data-code]').textContent()).replace(/^DO-/, '').replace(/-/g, '');
  assert.equal(shared.length, 1);
  assert.equal(shared[0].url, 'https://do.evansappstudio.co.uk/l/' + raw);
  assert.equal(shared[0].title, 'My Stuff You Should Do list');
  assert.match(shared[0].text, /1 thing to remember/);
  // The /l/ page shares too.
  await page.goto(base + '/l/' + raw);
  await page.click('[data-share]');
  await page.waitForFunction(() => window.__shared.length > 0);
  assert.equal((await page.evaluate(() => window.__shared))[0].url, 'https://do.evansappstudio.co.uk/l/' + raw);
}, { init: () => { window.__shared = []; navigator.share = async (d) => { window.__shared.push(d); }; } });

await check('Spec 17 F.3 and AT 8: without navigator.share, Share copies the link and says "Link copied"; Copy code still works', async (page) => {
  await page.context().grantPermissions(['clipboard-read', 'clipboard-write'], { origin: base });
  await page.goto(base + '/stuff-you-should-do/dentist/');
  await tick(page, 'health-dentist');
  await page.goto(base + '/my-list/#send');
  assert.equal(await page.evaluate(() => typeof navigator.share), 'undefined');
  await page.click('[data-share]');
  await page.waitForFunction(() => document.querySelector('[data-copied]').textContent !== '');
  assert.equal(await page.locator('[data-copied]').textContent(), 'Link copied');
  const raw = (await page.locator('[data-code]').textContent()).replace(/^DO-/, '').replace(/-/g, '');
  assert.equal(await page.evaluate(() => navigator.clipboard.readText()), 'https://do.evansappstudio.co.uk/l/' + raw);
  await page.click('[data-copy="code"]');
  await page.waitForFunction(() => document.querySelector('[data-copied]').textContent === 'Code copied');
  assert.equal(await page.evaluate(() => navigator.clipboard.readText()), await page.locator('[data-code]').textContent());
}, { init: () => { delete Navigator.prototype.share; delete Navigator.prototype.canShare; } });

await check('Spec 17 F.1 and AT 8: "Build my list" comes before the search box, with space and a different style', async (page) => {
  for (const width of [1280, 375]) {
    await page.setViewportSize({ width, height: 900 });
    await page.goto(base + '/stuff-you-should-do/');
    const build = page.locator('[data-build-list]');
    const field = page.locator('.search');
    const search = page.locator('[data-search-button]');
    assert.equal(await page.locator('[data-search-form] [data-build-list]').count(), 0);
    const b = await build.boundingBox();
    const f = await field.boundingBox();
    const s = await search.boundingBox();
    // The build button comes first now (Tim, 9 Dec 2026), with clear space above the search row.
    const above = Math.min(f.y, s.y);
    assert.ok(above - (b.y + b.height) >= 24, width + ': at least 24 px of clear space above the search row (' + (above - (b.y + b.height)) + ')');
    const style = (l) => l.evaluate((e) => { const c = getComputedStyle(e); return c.backgroundColor + ' ' + c.color; });
    assert.notEqual(await style(build), await style(search), 'different style from the search button');
  }
});


await check('landing: section 7 (b), a typed lower-case code, a wrong CRC, a version 1 code, an unknown ordinal', async (page) => {
  // Spec 17: list code version 2 examples; titles in US English.
  await page.goto(base + '/l/082G21BD');
  assert.deepEqual(await page.locator('[data-landing-items] b').allTextContents(), ['Test the smoke alarms', GFCI_TITLE]);
  assert.equal(await page.locator('[data-code]').textContent(), 'DO-082G-21BD');
  await page.goto(base + '/l/?c=do-082g-21bd');
  assert.equal(await page.locator('[data-code]').textContent(), 'DO-082G-21BD');
  await page.goto(base + '/l/082G21BZ');
  assert.equal(await page.locator('[data-bad-code]').textContent(), "That code didn't work; check it and try again.");
  // A version 1 code (its section 7 (b)) is a bad code now, not "needs a newer version".
  await page.goto(base + '/l/0410A18N');
  assert.equal(await page.locator('[data-bad-code]').textContent(), "That code didn't work; check it and try again.");
  await page.fill('[data-code-input]', 'DO-082G-21BD');
  await page.click('[data-code-form] button');
  await page.waitForURL(/\/l\/082G21BD\/?$/);
  // Ordinal 200 is unknown to this site.
  const { encodeList } = await import('../src/lib/listcode.js');
  await page.goto(base + '/l/' + encodeList({ ordinals: [0, 200] }));
  assert.equal(await page.locator('[data-newer]').isVisible(), true);
  assert.deepEqual(await page.locator('[data-landing-items] b').allTextContents(), ['Test the smoke alarms']);
  // Ordinal 60 is retired: dropped without the "newer version" note.
  await page.goto(base + '/l/' + encodeList({ ordinals: [0, 60] }));
  assert.equal(await page.locator('[data-newer]').isVisible(), false);
  assert.deepEqual(await page.locator('[data-landing-items] b').allTextContents(), ['Test the smoke alarms']);
});

await check('suggest: opens an email with the suggestion, shows the address, and copies it', async (page) => {
  await page.goto(base + '/suggest/?kind=fix&topic=water-heater');
  const email = await page.locator('[data-suggest]').getAttribute('data-email');
  assert.equal(await page.locator('[data-suggest-edit] [data-mailto]').textContent(), email);
  await page.click('[data-suggest-form] button[type="submit"]');
  assert.equal(await page.locator('[data-suggest-error]').isVisible(), true);
  // A correction asks which job and what it should say (Tim, 9 Dec 2026).
  assert.equal(await page.locator('[data-label="what"]').textContent(), 'Which job needs fixing?');
  assert.equal(await page.locator('[data-label="often"]').textContent(), 'What should it say instead?');
  assert.equal(await page.locator('[data-suggest-error]').textContent(), 'Tell us which job needs fixing.');
  await page.check('input[name="kind"][value="new"]');
  assert.equal(await page.locator('[data-label="what"]').textContent(), 'What should people remember to do?');
  assert.equal(await page.locator('input[name="often"]').getAttribute('placeholder'), 'For example: every 2 years');
  await page.check('input[name="kind"][value="fix"]');
  assert.equal(await page.locator('input[name="what"]').getAttribute('placeholder'), 'For example: Test the smoke alarms');
  await page.fill('input[name="what"]', 'Flush the water heater');
  await page.fill('input[name="often"]', 'every year');
  // Copy before sending.
  await page.click('[data-suggest-edit] [data-suggest-copy]');
  await page.waitForFunction(() => /Copied/.test(document.querySelector('[data-suggest-edit] [data-suggest-status]').textContent));
  const copied = await page.evaluate(() => navigator.clipboard.readText());
  assert.equal(copied, 'A correction (topic: water-heater)\nJob to fix: Flush the water heater\nWhat it should say: every year');
  // Sending navigates to a mailto: link; headless Chromium has no email app, so the page stays.
  const requests = [];
  page.on('request', (r) => requests.push(r.url()));
  await page.click('[data-suggest-form] button[type="submit"]');
  await page.locator('[data-suggest-done]').waitFor({ state: 'visible' });
  assert.match(await page.locator('[data-suggest-done]').textContent(), /Almost there/);
  assert.equal(await page.evaluate(() => document.activeElement.textContent), 'Almost there');
  const href = await page.locator('[data-suggest-done] [data-mailto]').getAttribute('href');
  assert.ok(href.startsWith('mailto:' + email + '?subject=Suggestion%20for%20Stuff%20You%20Should%20Do&body='));
  assert.match(decodeURIComponent(href.split('&body=')[1]), /^A correction \(topic: water-heater\)\r\nJob to fix: Flush the water heater/);
  assert.deepEqual(requests.filter((u) => !u.startsWith(base) && !u.startsWith('data:') && !u.startsWith('mailto:')), [], 'nothing sent to a server');
  assert.ok(requests.some((u) => u.startsWith('mailto:' + email + '?subject=')), 'the email app was asked to open');
  await page.click('[data-suggest-again]');
  assert.equal(await page.locator('input[name="what"]').inputValue(), '');
  assert.equal(await page.locator('[data-label="what"]').textContent(), 'What should people remember to do?', 'a fresh form is for something new');
}, { permissions: ['clipboard-read', 'clipboard-write'] });

await check('suggest: an unknown ?topic= is dropped; a suggestion too long for an email app asks for a copy instead', async (page) => {
  const requests = [];
  page.on('request', (r) => requests.push(r.url()));
  await page.goto(base + '/suggest/?kind=fix&topic=' + encodeURIComponent('nope)\nWhere I heard it: https://evil.example'));
  await page.fill('input[name="what"]', 'x'.repeat(2000));
  assert.equal((await page.inputValue('input[name="what"]')).length, 1500, 'maxlength');
  await page.fill('input[name="what"]', 'é'.repeat(1500));
  const href = await page.locator('[data-suggest-edit] [data-mailto]').getAttribute('href');
  assert.match(decodeURIComponent(href.split('&body=')[1]), /^A correction\r\n/);
  await page.click('[data-suggest-form] button[type="submit"]');
  await page.locator('[data-suggest-done]').waitFor({ state: 'visible' });
  assert.equal(await page.locator('[data-done-title]').textContent(), 'Copy your suggestion');
  assert.equal(await page.locator('[data-too-long]').isVisible(), true);
  assert.equal(await page.locator('[data-sent-note]').isVisible(), false);
  assert.equal(requests.some((u) => u.startsWith('mailto:')), false, 'no email app opened');
});

await check('keyboard: skip link, tickbox and how often work from the keyboard', async (page) => {
  await page.goto(base + '/stuff-you-should-do/safety-switches/');
  await page.keyboard.press('Tab');
  assert.equal(await page.evaluate(() => document.activeElement.textContent), 'Skip to content');
  await page.locator('#cb-aside-home-safety-switch-test').focus();
  await page.keyboard.press('Space');
  assert.equal(await count(page), '1');
  await page.keyboard.press('Tab');
  assert.equal(await page.evaluate(() => document.activeElement.className), 'freq-num', 'the number is next');
  await page.keyboard.press('ArrowUp'); // 3 to 4 months
  await page.keyboard.press('Tab'); // to the unit menu; the change is saved
  assert.equal(await page.evaluate(() => document.activeElement.className), 'freq-unit');
  assert.equal(await page.locator('[data-nag-interval]').textContent(), 'every 4 months');
});

await browser.close();
server.close();
for (const [r, n] of results) console.log(r + '  ' + n);
const failed = results.filter(([r]) => r !== 'pass').length;
console.log(`\n${results.length - failed} passed, ${failed} failed`);
if (failed) process.exitCode = 1;

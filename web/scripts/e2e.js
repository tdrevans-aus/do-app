// Browser checks of the list, region panel, search, list builder and landing page, in
// Chromium against a local server. Usage: npm run build && node scripts/e2e.js
import assert from 'node:assert/strict';
import path from 'node:path';
import { execSync } from 'node:child_process';
import { pathToFileURL } from 'node:url';
import { createServer } from './serve.js';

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
  const context = await browser.newContext({ timezoneId: opts.tz || 'Australia/Perth', locale: 'en-AU' });
  const page = await context.newPage();
  const errors = [];
  page.on('pageerror', (e) => errors.push(e.message));
  try {
    await fn(page);
    assert.deepEqual(errors, []);
    results.push(['pass', name]);
  } catch (e) {
    results.push(['FAIL', name + ': ' + e.message.split('\n')[0]]);
  }
  await context.close();
}
const count = (page) => page.locator('.nav-actions [data-list-count]').textContent();

await check('topic page: add button updates the header count and survives a reload', async (page) => {
  await page.goto(base + '/stuff-you-should-do/safety-switches/');
  assert.equal(await count(page), '0');
  const btn = page.locator('[data-add="home-safety-switch-test"]');
  await btn.click();
  assert.equal(await btn.getAttribute('aria-pressed'), 'true');
  assert.equal(await count(page), '1');
  assert.match(await btn.textContent(), /On my list\. Tap to remove/);
  await page.reload();
  assert.equal(await count(page), '1');
  await page.locator('[data-add="home-safety-switch-test"]').click();
  assert.equal(await count(page), '0');
});

// Spec 17: the catalogue has no local rules, so the region panel (removed by the website's
// Spec 17 work) shows the one default everywhere and no local sources.
await check('region panel: no local rules; every place shows the default, and a choice is remembered', async (page) => {
  await page.goto(base + '/stuff-you-should-do/safety-switches/');
  assert.equal(await page.locator('[data-region-select]').inputValue(), 'AU-WA');
  assert.match(await page.locator('[data-local-notes]').textContent(), /Western Australia: every 3 months\. This one is the same wherever you live/);
  await page.selectOption('[data-region-select]', 'AU-NSW');
  assert.match(await page.locator('[data-local-notes]').textContent(), /New South Wales: every 3 months\./);
  assert.equal(await page.locator('[data-nag-interval]').textContent(), 'every 3 months');
  await page.reload();
  assert.equal(await page.locator('[data-region-select]').inputValue(), 'AU-NSW');
  assert.match(await page.locator('[data-region-source]').textContent(), /Your choice/);
  assert.equal(await page.locator('[data-local-sources]').isVisible(), false);
  await page.goto(base + '/stuff-you-should-do/roof-gutters/');
  assert.equal(await page.locator('[data-local-sources]').isVisible(), false);
  assert.equal(/starter notes/.test(await page.locator('main').innerText()), false);
});

await check('region panel: London gets the same default, and nothing is hidden by place', async (page) => {
  await page.goto(base + '/stuff-you-should-do/safety-switches/');
  assert.equal(await page.locator('[data-region-select]').inputValue(), 'GB');
  assert.match(await page.locator('[data-local-notes]').textContent(), /United Kingdom: every 3 months\./);
  await page.goto(base + '/stuff-you-should-do/car-registration/');
  assert.doesNotMatch(await page.locator('[data-local-notes]').textContent(), /only for now/);
}, { tz: 'Europe/London' });

await check('area page: "+1 more" expands, ticks and "Add all" share the list', async (page) => {
  await page.goto(base + '/stuff-you-should-do/home/');
  const more = page.locator('button[aria-controls="jobs-smoke-alarms"]');
  await more.click();
  assert.equal(await more.getAttribute('aria-expanded'), 'true');
  assert.equal(await page.locator('#jobs-smoke-alarms').isVisible(), true);
  await page.check('#cb-home-home-smoke-alarm-test');
  const all = page.locator('[data-add="home-smoke-alarm-test home-smoke-alarm-expiry"]');
  assert.equal(await all.getAttribute('aria-pressed'), 'mixed');
  assert.match(await all.textContent(), /Add the rest/);
  await all.click();
  assert.equal(await count(page), '2');
  assert.match(await page.locator('[data-list-phrase]').textContent(), /2 jobs on your list/);
  await all.click();
  assert.equal(await count(page), '0');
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

await check('build my list: areas, pre-ticked topic leads, code and links that decode back', async (page) => {
  await page.goto(base + '/my-list/');
  await page.click('[data-go="picks"]');
  assert.equal(await page.locator('[data-areas-error]').isVisible(), true);
  await page.click('[data-area="home"]');
  await page.click('[data-area="car"]');
  await page.click('[data-go="picks"]');
  const ticked = await page.locator('[data-picks] input:checked').count();
  assert.ok(ticked >= 1 && ticked <= 5, 'pre-ticked (Spec 15: at most 5): ' + ticked);
  await page.click('[data-step="picks"] [data-go="send"]');
  const code = await page.locator('[data-code]').textContent();
  assert.match(code, /^DO-[0-9A-Z]{4}(-[0-9A-Z]{1,4})+$/);
  const play = await page.locator('[data-play-link]').getAttribute('href');
  const raw = code.replace(/^DO-/, '').replace(/-/g, '');
  assert.equal(play, 'https://play.google.com/store/apps/details?id=com.evansappstudio.doapp&referrer=sysd%3D' + raw);
  assert.equal(await page.locator('[data-app-link]').getAttribute('href'), 'do://import?list=' + raw);
  const titles = await page.locator('[data-chosen] b').allTextContents();
  await page.goto(base + '/l/' + raw);
  assert.deepEqual(await page.locator('[data-landing-items] b').allTextContents(), titles);
  // Spec 17: the code carries no region, so the landing page names none.
  const meta = await page.locator('[data-landing-meta]').textContent();
  assert.doesNotMatch(meta, /Set up for|Western Australia/);
  assert.match(meta, /Looks after: a home I own and a car/);
});

await check('build my list: an unticked suggestion stays unticked after adding another area', async (page) => {
  await page.goto(base + '/my-list/');
  await page.click('[data-area="home"]');
  await page.click('[data-go="picks"]');
  const box = page.locator('#pick-home-smoke-alarm-test');
  assert.equal(await box.isChecked(), true);
  await box.uncheck();
  await page.click('[data-step="picks"] [data-go="areas"]');
  await page.click('[data-area="car"]');
  await page.click('[data-go="picks"]');
  assert.equal(await page.locator('#pick-home-smoke-alarm-test').isChecked(), false);
  assert.ok(await page.locator('[data-picks] input:checked').count() <= 5);
});

await check('landing: section 7 (b), a typed lower-case code, a wrong CRC, a version 1 code, an unknown ordinal', async (page) => {
  // Spec 17: list code version 2 examples; titles in US English.
  await page.goto(base + '/l/082G21BD');
  assert.deepEqual(await page.locator('[data-landing-items] b').allTextContents(), ['Test the smoke alarms', 'Test the GFCI outlets and safety switches']);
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

await check('suggest: says nothing was sent', async (page) => {
  await page.goto(base + '/suggest/');
  await page.click('[data-suggest-form] button[type="submit"]');
  assert.equal(await page.locator('[data-suggest-error]').isVisible(), true);
  await page.fill('input[name="what"]', 'Flush the hot water system');
  await page.click('[data-suggest-form] button[type="submit"]');
  assert.match(await page.locator('[data-suggest-done]').textContent(), /nothing left your browser/);
});

await check('keyboard: skip link and add button work from the keyboard', async (page) => {
  await page.goto(base + '/stuff-you-should-do/dentist/');
  await page.keyboard.press('Tab');
  assert.equal(await page.evaluate(() => document.activeElement.textContent), 'Skip to content');
  await page.locator('[data-add="health-dentist"]').focus();
  await page.keyboard.press('Enter');
  assert.equal(await count(page), '1');
});

await browser.close();
server.close();
for (const [r, n] of results) console.log(r + '  ' + n);
const failed = results.filter(([r]) => r !== 'pass').length;
console.log(`\n${results.length - failed} passed, ${failed} failed`);
if (failed) process.exitCode = 1;

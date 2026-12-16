// Browser checks for the landing redesign: the moving strip, its pause button, reduced motion,
// keyboard, phone width and accessibility. Run: npm run build && node --test test/landing.e2e.js
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { execSync } from 'node:child_process';
import { pathToFileURL } from 'node:url';
import { createRequire } from 'node:module';
import { createServer } from '../scripts/serve.js';

const require = createRequire(import.meta.url);
const axeSource = readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8');

async function loadPlaywright() {
  try { return await import('playwright'); } catch {
    const root = execSync('npm root -g').toString().trim();
    return import(pathToFileURL(path.join(root, 'playwright', 'index.mjs')).href);
  }
}

let browser; let server; let base;
before(async () => {
  const { chromium } = await loadPlaywright();
  browser = await chromium.launch();
  server = createServer();
  await new Promise((r) => server.listen(0, r));
  base = 'http://localhost:' + server.address().port;
});
after(async () => { await browser.close(); server.close(); });

async function open(opts = {}) {
  const context = await browser.newContext({ locale: 'en-US', ...opts });
  const page = await context.newPage();
  const errors = [];
  page.on('pageerror', (e) => errors.push(e.message));
  page.on('console', (m) => { if (m.type() === 'error' || /Content Security Policy|Refused to/.test(m.text())) errors.push(m.text()); });
  await page.goto(base + '/');
  return { context, page, errors };
}
const scrollX = (page) => page.$eval('[data-strip]', (s) => s.scrollLeft);
const wait = (ms) => new Promise((r) => setTimeout(r, ms));

test('landing e2e: the strip drifts, with no pause button; it starts again after a touch', async () => {
  const { context, page, errors } = await open({ viewport: { width: 1280, height: 900 } });
  await page.locator('#stuff').scrollIntoViewIfNeeded();
  await page.mouse.move(5, 5); // not over the strip
  assert.equal(await page.locator('[data-strip-toggle]').count(), 0, 'no pause button (Tim, 5 Dec 2026)');
  const a = await scrollX(page); await wait(900); const b = await scrollX(page);
  assert.ok(b > a + 5, `moved ${a} -> ${b}`);
  // Screen readers get one copy of the list; the loop copy is hidden and inert.
  assert.equal(await page.locator('[data-strip] ul').count(), 2);
  assert.equal(await page.locator('[data-strip] ul[aria-hidden="true"][inert]').count(), 1);
  assert.equal(await page.locator('[data-strip-list] li').count(), 150);
  assert.deepEqual(errors, []);
  await context.close();
});

test('landing e2e: the strip stops while it has keyboard focus or the pointer is over it', async () => {
  const { context, page } = await open({ viewport: { width: 1280, height: 900 } });
  await page.locator('#stuff').scrollIntoViewIfNeeded();
  await page.focus('[data-strip]');
  const a = await scrollX(page); await wait(700); const b = await scrollX(page);
  assert.ok(Math.abs(b - a) <= 1, `moved while focused ${a} -> ${b}`);
  // Arrow keys scroll it by hand.
  await page.keyboard.press('ArrowRight'); await page.keyboard.press('ArrowRight'); await wait(300);
  assert.ok(await scrollX(page) > b, 'arrow keys scroll the strip');
  await page.evaluate(() => document.activeElement.blur());
  await page.hover('[data-strip]');
  const c = await scrollX(page); await wait(700); const d = await scrollX(page);
  assert.ok(Math.abs(d - c) <= 1, `moved under the pointer ${c} -> ${d}`);
  await context.close();
});

test('landing e2e: with reduced motion the strip never moves', async () => {
  const { context, page, errors } = await open({ viewport: { width: 1280, height: 900 }, reducedMotion: 'reduce' });
  await page.locator('#stuff').scrollIntoViewIfNeeded();
  await page.mouse.move(5, 5);
  assert.equal(await page.locator('[data-strip-toggle]').count(), 0);
  const a = await scrollX(page); await wait(800);
  assert.equal(await scrollX(page), a);
  assert.equal(await page.locator('[data-strip] ul').count(), 1);
  assert.deepEqual(errors, []);
  await context.close();
});

test('landing e2e: the strip fade and arrow show that the cut-off cards continue', async () => {
  const { context, page, errors } = await open({ viewport: { width: 1280, height: 900 } });
  await page.locator('#stuff').scrollIntoViewIfNeeded();
  const fade = await page.evaluate(() => getComputedStyle(document.querySelector('.strip-frame'), '::after').backgroundImage);
  assert.match(fade, /linear-gradient/);
  await page.hover('[data-strip-next]');
  const a = await scrollX(page);
  await page.click('[data-strip-next]');
  await wait(700);
  assert.ok(await scrollX(page) > a + 80, `arrow scrolled ${a} -> ${await scrollX(page)}`);
  const cut = await page.evaluate(() => {
    const frame = document.querySelector('.strip-frame').getBoundingClientRect();
    return [...document.querySelectorAll('[data-strip-list] li')].some((el) => {
      const r = el.getBoundingClientRect();
      return r.left < frame.right - 8 && r.right > frame.right + 4;
    });
  });
  assert.equal(cut, true, 'a card runs past the right edge');
  assert.deepEqual(errors, []);
  await context.close();
});

test('landing e2e: the lock-screen date is current and Later... sits inside the phone', async () => {
  for (const width of [1280, 390]) {
    const { context, page } = await open({ viewport: { width, height: 900 } });
    assert.equal(await page.locator('.phone-date').textContent(), 'Wednesday, December 16');
    const fit = await page.locator('.nag-actions span', { hasText: 'Later...' }).evaluate((el) => {
      const screen = document.querySelector('.phone-screen').getBoundingClientRect();
      const r = el.getBoundingClientRect();
      return el.scrollWidth <= el.clientWidth + 1 && r.right <= screen.right + 0.5 && r.bottom <= screen.bottom + 0.5;
    });
    assert.equal(fit, true, 'Later... fits at ' + width);
    await context.close();
  }
});

test('landing e2e: at phone width the page does not scroll sideways, the header badge and Play badge show above the fold', async () => {
  const { context, page, errors } = await open({ viewport: { width: 375, height: 740 } });
  const wide = await page.evaluate(() => document.documentElement.scrollWidth);
  assert.ok(wide <= 375, 'page is ' + wide + ' px wide');
  for (const sel of ['.nav-get', '#get .play-badge', 'h1']) {
    const box = await page.locator(sel).first().boundingBox();
    assert.ok(box && box.y + box.height <= 740, sel + ' above the fold');
  }
  // The header stays to two rows.
  const h = await page.locator('.site-header').boundingBox();
  assert.ok(h.height < 130, 'header ' + h.height + ' px tall');
  assert.deepEqual(errors, []);
  await context.close();
});

test('landing e2e: the journey links go to the strip, the list builder and the store badges', async () => {
  const { context, page } = await open({ viewport: { width: 1280, height: 900 } });
  await page.click('.journey a[href="#stuff"]');
  assert.match(page.url(), /#stuff$/);
  await page.click('.journey a[href="#get"]');
  assert.match(page.url(), /#get$/);
  await page.click('.journey a[href="/my-list/"]');
  await page.waitForURL(/\/my-list\/$/);
  assert.equal(await page.locator('h1:visible').first().textContent(), 'What do you look after?');
  // The header badge goes straight to Google Play (not a jump down the page).
  assert.equal(await page.locator('.nav-get').getAttribute('href'), 'https://play.google.com/store/apps/details?id=com.evansappstudio.doapp');
  await context.close();
});

test('landing e2e: axe finds no violations on the home page at 375 and 1280 px', async () => {
  for (const width of [375, 1280]) {
    const { context, page } = await open({ viewport: { width, height: 900 } });
    await page.evaluate(axeSource);
    const r = await page.evaluate(async () => (await window.axe.run(document, { resultTypes: ['violations'] })).violations.map((v) => v.id + ': ' + v.nodes.length));
    assert.deepEqual(r, [], 'width ' + width);
    await context.close();
  }
});

test('landing e2e: on an iPhone the header badge is the App Store badge and goes to the iPhone page', async () => {
  const { context, page, errors } = await open({ viewport: { width: 390, height: 844 }, userAgent: 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1' });
  const img = page.locator('.nav-get img');
  await page.waitForFunction(() => document.querySelector('.nav-get img').classList.contains('is-ios'));
  assert.match(await img.getAttribute('src'), /app-store-badge\.svg$/);
  assert.equal(await img.getAttribute('alt'), 'App Store: coming soon');
  assert.equal(await page.locator('.nav-get').getAttribute('href'), '/iphone/');
  assert.ok(await img.evaluate((i) => i.complete && i.naturalWidth > 0), 'badge loaded');
  assert.deepEqual(errors, []);
  await context.close();
});

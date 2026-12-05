// Loads key pages from a local server at 1280 and 375 px, saves screenshots to screenshots/,
// runs axe-core on each, and writes screenshots/results.md. Needs Playwright with Chromium.
// Usage: npm run build && node scripts/screenshots.js
import { mkdirSync, writeFileSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { execSync } from 'node:child_process';
import { createRequire } from 'node:module';
import { createServer } from './serve.js';

const WEB = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const OUT = path.join(WEB, 'screenshots');
const require = createRequire(import.meta.url);

async function loadPlaywright() {
  try {
    return await import('playwright');
  } catch {
    const root = execSync('npm root -g').toString().trim();
    return import(pathToFileURL(path.join(root, 'playwright', 'index.mjs')).href);
  }
}

const PAGES = [
  { name: 'home', path: '/' },
  { name: 'guide', path: '/stuff-you-should-do/' },
  { name: 'guide-search', path: '/stuff-you-should-do/?q=gutters' },
  { name: 'area-home', path: '/stuff-you-should-do/home/', act: async (p) => { await p.click('button[aria-controls="jobs-smoke-alarms"]'); } },
  { name: 'topic-single-safety-switches', path: '/stuff-you-should-do/safety-switches/' },
  { name: 'topic-multi-smoke-alarms', path: '/stuff-you-should-do/smoke-alarms/' },
  { name: 'topic-health-dentist', path: '/stuff-you-should-do/dentist/' },
  { name: 'my-list-areas', path: '/my-list/#areas' },
  { name: 'my-list-picks', path: '/my-list/#areas', act: async (p) => {
    await p.click('[data-area="home"]');
    await p.click('[data-area="car"]');
    await p.click('[data-go="picks"]');
  } },
  { name: 'my-list-send', path: '/my-list/#send', list: ['home-smoke-alarm-test', 'home-safety-switch-test', 'car-tyre-pressure', 'health-dentist'], areas: ['home', 'car', 'health'] },
  // Spec 17: a less-often choice on a safety job shows the gentle note.
  { name: 'my-list-send-choice', path: '/my-list/#send', list: ['home-smoke-alarm-test', 'home-safety-switch-test', 'car-tyre-pressure', 'health-dentist'], areas: ['home', 'car', 'health'], choices: { 'home-smoke-alarm-test': '3months' } },
  { name: 'my-list-too-long', path: '/my-list/#send', tooLong: true },
  { name: 'list-landing', path: '/l/082G21BD' },
  { name: 'list-landing-choice', path: '/l/082G21800JWG' },
  { name: 'list-landing-bad', path: '/l/082G21BZ' },
  { name: 'suggest', path: '/suggest/' },
  { name: 'privacy', path: '/privacy/' },
];

const WIDTHS = [1280, 375];

async function main() {
  const { chromium } = await loadPlaywright();
  const axeSource = readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8');
  mkdirSync(OUT, { recursive: true });
  const server = createServer();
  await new Promise((r) => server.listen(0, r));
  const base = 'http://localhost:' + server.address().port;
  const browser = await chromium.launch();
  const rows = [];
  const problems = [];
  try {
    for (const width of WIDTHS) {
      for (const pg of PAGES) {
        const context = await browser.newContext({
          viewport: { width, height: width > 600 ? 900 : 812 },
          deviceScaleFactor: 1,
          timezoneId: 'America/New_York',
          locale: 'en-US',
          // Only so axe can be injected; the pages themselves run under the site's CSP rules.
          bypassCSP: true,
        });
        await context.addInitScript(({ list, areas, choices }) => {
          if (list) localStorage.setItem('do.list.v1', JSON.stringify({ items: list, areas: areas || [], seen: areas || [], choices: choices || {} }));
        }, { list: pg.list || null, areas: pg.areas || null, choices: pg.choices || null });
        if (pg.tooLong) {
          // Every job with a non-default choice: over 96 bytes, so the plain "too long" message shows.
          const cat = JSON.parse(readFileSync(path.join(WEB, 'dist/assets/catalogue.json'), 'utf8'));
          const choices = Object.fromEntries(cat.items.map((i) => [i.id, (i.choices || []).find((c) => c !== i.every)]));
          await context.addInitScript((list) => localStorage.setItem('do.list.v1', JSON.stringify(list)),
            { items: cat.items.map((i) => i.id), areas: ['home'], seen: ['home'], choices });
        }
        const page = await context.newPage();
        const errors = [];
        page.on('pageerror', (e) => errors.push(e.message));
        page.on('console', (m) => { if (m.type() === 'error') errors.push(m.text()); });
        await page.goto(base + pg.path, { waitUntil: 'networkidle' });
        if (pg.act) await pg.act(page);
        await page.waitForTimeout(150);
        const file = `${pg.name}-${width}.png`;
        await page.screenshot({ path: path.join(OUT, file), fullPage: true });
        const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
        await page.addScriptTag({ content: axeSource });
        const axe = await page.evaluate(async () => {
          const r = await window.axe.run(document, { runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'best-practice'] } });
          return r.violations.map((v) => ({ id: v.id, impact: v.impact, help: v.help, nodes: v.nodes.length, targets: v.nodes.slice(0, 3).map((n) => n.target.join(' ')) }));
        });
        rows.push({ page: pg.name, width, file, axe, overflow, errors });
        if (axe.length || overflow > 0 || errors.length) problems.push({ page: pg.name, width, axe, overflow, errors });
        await context.close();
      }
    }
    // The 320 px check: no sideways scrolling on any key page.
    for (const pg of PAGES) {
      const context = await browser.newContext({ viewport: { width: 320, height: 700 }, deviceScaleFactor: 1, timezoneId: 'America/New_York' });
      // The same stored list as the screenshot, so the 320 px check covers the "how often" choices.
      await context.addInitScript(({ list, areas, choices }) => {
        if (list) localStorage.setItem('do.list.v1', JSON.stringify({ items: list, areas: areas || [], seen: areas || [], choices: choices || {} }));
      }, { list: pg.list || null, areas: pg.areas || null, choices: pg.choices || null });
      const page = await context.newPage();
      await page.goto(base + pg.path, { waitUntil: 'networkidle' });
      if (pg.act) await pg.act(page);
      const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
      rows.push({ page: pg.name, width: 320, file: '', axe: [], overflow, errors: [] });
      if (overflow > 0) problems.push({ page: pg.name, width: 320, axe: [], overflow, errors: [] });
      await context.close();
    }
  } finally {
    await browser.close();
    server.close();
  }

  const lines = [
    '# Screenshots and accessibility smoke check',
    '',
    `Generated by \`npm run screenshots\` (Playwright Chromium, deviceScaleFactor 1, time zone America/New_York, locale en-US; axe-core ${JSON.parse(readFileSync(require.resolve('axe-core/package.json'), 'utf8')).version}, WCAG 2.1 A and AA plus best practice).`,
    '',
    '| Page | Width | Screenshot | axe violations | Sideways overflow (px) | Script errors |',
    '| --- | --- | --- | --- | --- | --- |',
    ...rows.map((r) => `| ${r.page} | ${r.width} | ${r.file ? '`' + r.file + '`' : '(checked only)'} | ${r.axe.length ? r.axe.map((v) => v.id + ' (' + v.nodes + ')').join(', ') : 'none'} | ${r.overflow} | ${r.errors.length ? r.errors.join('; ') : 'none'} |`),
    '',
    problems.length ? '## Problems\n\n```json\n' + JSON.stringify(problems, null, 2) + '\n```' : 'No axe violations, no sideways overflow and no script errors.',
    '',
  ];
  writeFileSync(path.join(OUT, 'results.md'), lines.join('\n'));
  console.log(lines.slice(4).join('\n'));
  if (problems.length) process.exitCode = 1;
}

main();

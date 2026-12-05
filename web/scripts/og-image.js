// Makes the social share image, assets/og.png (1200 by 630), from a simple branded HTML card,
// in Chromium with Playwright. The fonts are the site's own (from node_modules), so nothing is
// fetched. The image is committed; run this again only to change it.
// Usage: npm run og-image
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { execSync } from 'node:child_process';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { createRequire } from 'node:module';

const WEB = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const OUT = path.join(WEB, 'assets/og.png');
const require = createRequire(import.meta.url);

async function loadPlaywright() {
  try {
    return await import('playwright');
  } catch {
    const root = execSync('npm root -g').toString().trim();
    return import(pathToFileURL(path.join(root, 'playwright', 'index.mjs')).href);
  }
}

const font = (pkg, file) => 'data:font/woff2;base64,' + readFileSync(path.join(path.dirname(require.resolve(pkg + '/package.json')), 'files', file)).toString('base64');

export function cardHtml() {
  return `<!doctype html><html lang="en-US"><head><meta charset="utf-8"><style>
@font-face { font-family: 'Inter'; font-weight: 400; src: url('${font('@fontsource/inter', 'inter-latin-400-normal.woff2')}') format('woff2'); }
@font-face { font-family: 'Inter'; font-weight: 600; src: url('${font('@fontsource/inter', 'inter-latin-600-normal.woff2')}') format('woff2'); }
@font-face { font-family: 'Space Grotesk'; font-weight: 700; src: url('${font('@fontsource/space-grotesk', 'space-grotesk-latin-700-normal.woff2')}') format('woff2'); }
* { box-sizing: border-box; margin: 0; }
body { width: 1200px; height: 630px; background: #111827; color: #FFFFFF; font-family: Inter, sans-serif; display: flex; }
.card { flex: 1; display: flex; gap: 56px; align-items: center; padding: 72px 80px; }
.copy { flex: 1; display: flex; flex-direction: column; gap: 26px; }
.logo { display: flex; align-items: center; gap: 18px; }
.mark { position: relative; width: 84px; height: 84px; border-radius: 20px; background: #FFFFFF; color: #111827; font-family: 'Space Grotesk'; font-weight: 700; font-size: 40px; display: flex; align-items: center; justify-content: center; }
.mark i { position: absolute; top: 12px; right: 12px; width: 14px; height: 14px; border-radius: 50%; background: #C2391B; }
.name { font-family: 'Space Grotesk'; font-weight: 700; font-size: 40px; }
h1 { font-family: 'Space Grotesk'; font-weight: 700; font-size: 68px; line-height: 1.02; letter-spacing: -0.5px; }
p { font-size: 28px; line-height: 1.35; color: #D1D5DB; max-width: 640px; }
.tag { align-self: flex-start; font-size: 22px; font-weight: 600; color: #5C2E06; background: #FCEFD9; border-radius: 10px; padding: 8px 16px; }
.nag { width: 330px; background: #FFFFFF; color: #111827; border-radius: 26px; padding: 26px; display: flex; flex-direction: column; gap: 14px; box-shadow: 0 0 0 14px #2B3240; }
.top { display: flex; justify-content: space-between; font-size: 18px; color: #4B5563; }
.top b { color: #111827; } .top span { color: #C2391B; font-weight: 600; }
.t { font-size: 24px; font-weight: 600; } .s { font-size: 18px; color: #4B5563; }
.done { text-align: center; padding: 14px 0; border-radius: 14px; background: #111827; color: #FFFFFF; font-size: 20px; font-weight: 600; }
</style></head><body><div class="card">
<div class="copy">
<div class="logo"><span class="mark">Do<i></i></span><span class="name">Reminders for Android</span></div>
<h1>It won't let you forget.</h1>
<p>Do rings on time and nags until it's done. Start with Stuff You Should Do: the things people forget, and how often to do them.</p>
<span class="tag">Stuff You Should Do is always free</span>
</div>
<div class="nag"><div class="top"><b>Do</b><span>Nag 2</span></div><div class="t">Test the smoke alarms</div><div class="s">Nagging every 5 min until you mark it done.</div><div class="done">Done</div></div>
</div></body></html>`;
}

async function main() {
  const { chromium } = await loadPlaywright();
  const browser = await chromium.launch();
  try {
    const page = await browser.newPage({ viewport: { width: 1200, height: 630 }, deviceScaleFactor: 1 });
    await page.setContent(cardHtml(), { waitUntil: 'load' });
    await page.evaluate(() => document.fonts.ready);
    await page.screenshot({ path: OUT, clip: { x: 0, y: 0, width: 1200, height: 630 } });
    console.log('Wrote ' + path.relative(WEB, OUT) + ' (1200 by 630)');
  } finally {
    await browser.close();
  }
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) main();

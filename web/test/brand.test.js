// The locked logo (concept 2, docs/brand/BRAND.md section 11) in the header, hero and favicon.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync, existsSync } from 'node:fs';
import { renderSite } from '../src/build.js';
import { faviconSvg } from '../src/brand.js';

const pages = renderSite();
const BRAND = new URL('../assets/brand/', import.meta.url);
const DOCS = new URL('../../docs/brand/logo/', import.meta.url);
const FILES = ['do-icon.svg', 'do-icon-mono.svg', 'do-wordmark.svg', 'do-lockup.svg'];

test('brand: assets/brand/ holds the four logo files, unchanged copies of docs/brand/logo/', () => {
  assert.deepEqual(readdirSync(BRAND).sort(), [...FILES].sort());
  // The docs folder is there in a full checkout (not in a website-only deploy).
  if (existsSync(DOCS)) for (const f of FILES) assert.equal(readFileSync(new URL(f, BRAND), 'utf8'), readFileSync(new URL(f, DOCS), 'utf8'), f + ' differs from docs/brand/logo/');
});

test('brand: the icon is concept 2 (ink tile, white open ring, orange-red tick) with no letters', () => {
  const icon = readFileSync(new URL('do-icon.svg', BRAND), 'utf8');
  assert.match(icon, /<rect width="512" height="512" fill="#111827"\/>/);
  assert.match(icon, /stroke="#FFFFFF"/);
  assert.match(icon, /stroke="#C2391B"/);
  assert.equal(/<text|rx=|gradient|#1B4D3E/i.test(icon), false, 'no letters, baked-in corners, gradients or old green');
  const mono = readFileSync(new URL('do-icon-mono.svg', BRAND), 'utf8').replace(/<!--[\s\S]*?-->/g, '');
  assert.deepEqual([...new Set(mono.match(/#[0-9A-F]{6}/gi))], ['#111827'], 'single colour');
});

test('brand: every page header has the lockup, and the home hero has the icon', () => {
  for (const p of pages) {
    const header = p.html.slice(p.html.indexOf('<header'), p.html.indexOf('</header>'));
    assert.match(header, /<a class="logo" href="\/"><svg class="logo-lockup" aria-hidden="true" focusable="false"[^>]*>[\s\S]*?<\/svg><span class="sr-only">Do, home<\/span><\/a>/, p.path);
    assert.equal(/<title|id="t"/.test(header), false, p.path + ': no duplicate ids or titles inline');
  }
  const home = pages.find((p) => p.path === '/').html;
  assert.match(home, /<span class="app-mark"><svg class="app-icon"/);
});

test('brand: the favicon is the icon tile, rounded for the tab', () => {
  const fav = faviconSvg();
  assert.match(fav, /^<svg[^>]*viewBox="0 0 512 512"/);
  assert.match(fav, /rx="112" fill="#111827"/);
  assert.equal(/<text|Arial/.test(fav), false, 'no letters');
});

test('brand: inline logos keep every shape whole (the tile keeps its size)', async () => {
  const { inlineSvg } = await import('../src/brand.js');
  const lockup = String(inlineSvg('do-lockup.svg', 'x'));
  // Rounded everywhere on the web, with one radius (Tim, 5 Dec 2026): lockup, favicon and hero icon.
  assert.match(lockup, /<rect width="512" height="512" rx="112" fill="#111827"\/>/);
  assert.match(readFileSync(new URL('../assets/site.css', import.meta.url), 'utf8'), /\.app-mark \{[^}]*border-radius: 22%/);
  assert.match(lockup, /^<svg class="x" aria-hidden="true" focusable="false" xmlns="http:\/\/www.w3.org\/2000\/svg" viewBox="0 0 \d+ 512">/);
});

test('brand: the header menu and breadcrumbs keep "Do" as plain text, so links read as links', async () => {
  const { brandDoInPage } = await import('../src/brand.js');
  const out = brandDoInPage('<nav data-plain-do><a href="/x/">Stuff You Should Do</a></nav><p>Do nags you.</p>');
  assert.match(out, /<a href="\/x\/">Stuff You Should Do<\/a><\/nav>/);
  assert.match(out, /<p><span class="brand-run"><span class="brand-do">/);
});

test('brand: a branded run of text is one span, so a button lays it out as one piece', async () => {
  const { brandDoInPage, unbrandDo } = await import('../src/brand.js');
  const out = brandDoInPage('<a class="btn">Already have Do? Open it</a>');
  assert.match(out, /^<a class="btn"><span class="brand-run">Already have <span class="brand-do"><svg[\s\S]*?<\/svg><span class="sr-only">Do<\/span><\/span>\? Open it<\/span><\/a>$/);
  assert.equal(unbrandDo(out), '<a class="btn">Already have Do? Open it</a>');
});

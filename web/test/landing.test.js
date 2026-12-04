// The landing redesign (specs/web-landing-redesign.md on docs/web-landing-redesign, 4 Dec 2026)
// and the navigation fix: landing, then "pick what you forget", then Google Play.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { loadModel } from '../src/catalogue.js';
import { renderSite } from '../src/build.js';
import { notFoundPage, stripItems, JOURNEY } from '../src/pages.js';
import { SITE } from '../src/config.js';

const model = loadModel();
const pages = [...renderSite(model), { path: '/404', html: notFoundPage(model) }];
const byPath = new Map(pages.map((p) => [p.path, p]));
const home = byPath.get('/').html;
const main = home.slice(home.indexOf('<main'), home.indexOf('</main>'));
const text = (h) => h.replace(/<script[\s\S]*?<\/script>/g, ' ').replace(/<[^>]+>/g, ' ').replace(/&#39;|&rsquo;/g, "'").replace(/&quot;/g, '"').replace(/&amp;/g, '&').replace(/\s+/g, ' ');
// Everything a visitor or a search engine reads: page text plus meta and alt text.
const readable = (h) => text(h) + ' ' + [...h.matchAll(/(?:content|alt|aria-label|title)="([^"]*)"/g)].map((m) => m[1]).join(' ');
const stripStart = main.indexOf('data-strip-list');
const mainNoStrip = main.slice(0, stripStart) + main.slice(main.indexOf('</ul>', stripStart));

test('landing: the headline and lede are the spec\'s preferred ones', () => {
  assert.match(home, /<h1 id="hero-h" class="display h-hero">Your head is holding fifty things at once\.<\/h1>/);
  assert.ok(text(main).includes('The permission slip, the pest treatment, the dryer vent. Do is the Android reminder that keeps nagging until you mark it done.'));
  assert.equal((main.match(/<h1\b/g) || []).length, 1);
  // The old opener is now only the title tag.
  assert.match(home, /<title>Do\. It won(&#39;|')t let you forget\.<\/title>/);
});

test('landing: sections run hero, the strip, what Do does, how things get in, price, then the footer', () => {
  const order = ['id="hero-h"', 'id="stuff"', 'id="does"', 'id="how"', 'id="price"', '<footer'].map((m) => home.indexOf(m));
  for (const i of order) assert.ok(i > 0);
  assert.deepEqual([...order].sort((a, b) => a - b), order);
});

test('landing: cut from the old home page', () => {
  const t = text(main);
  for (const gone of ["Do. It won't let you forget.", 'Reminders for Android', 'Three ways things get into Do', 'needs no account', 'no account']) {
    assert.equal(t.includes(gone), false, gone);
  }
  assert.equal(/class="card"/.test(main), false, 'the six popular cards are gone');
});

test('landing: the strip lists every catalogue job once, with an area tag and no interval', () => {
  const items = [...main.matchAll(/<li class="strip-item"><span class="strip-tag">([^<]+)<\/span><span class="strip-title">([^<]+)<\/span><\/li>/g)];
  assert.equal(items.length, model.items.length);
  assert.equal(items.length, 150);
  const dec = (s) => s.replace(/&#39;/g, "'").replace(/&quot;/g, '"').replace(/&amp;/g, '&');
  assert.deepEqual(new Set(items.map((m) => dec(m[2]))), new Set(model.items.map((i) => i.title)));
  const tags = new Set(model.areas.map((a) => a.short));
  for (const m of items) assert.ok(tags.has(m[1]), m[1]);
  const titles = items.map((m) => dec(m[2]));
  for (const t of ['Book a pest control treatment', 'Clean the dryer vent and duct', 'Book the car service']) assert.ok(titles.slice(0, 10).includes(t), t + ' is near the start');
  const stripHtml = main.slice(stripStart, main.indexOf('</ul>', stripStart));
  assert.equal(/\bevery\b|\bmonth|\byear/i.test(text(stripHtml).replace(/Check whether you are due for any vaccines \(for example flu or COVID\)/, '')), false, 'no intervals on the strip');
  assert.ok(text(main).includes('One hundred and fifty things most people mean to do, and usually keep in their head.'));
  assert.ok(text(main).includes('Scroll them. Add the ones that are yours.'));
});

test('landing: stripItems mixes areas and has no repeats', () => {
  const s = stripItems(model);
  assert.equal(new Set(s.map((x) => x.id)).size, s.length);
  // After the lead jobs, no area repeats while others still have jobs left.
  const firstRound = s.slice(8, 8 + model.areas.length).map((x) => x.tag);
  assert.equal(new Set(firstRound).size, firstRound.length);
});

test('landing: the strip is a keyboard-reachable region with a pause button, and works without JavaScript', () => {
  assert.match(main, /<div class="strip" data-strip tabindex="0" role="region" aria-label="150 things people forget\. Scroll sideways to see them all\.">/);
  // The button is hidden until strip.js starts the movement, so no-JS and reduced motion get a still list.
  assert.match(main, /<button type="button" class="btn btn-outline strip-toggle" data-strip-toggle hidden>Pause<\/button>/);
  assert.match(home, /<script type="module" src="\/assets\/v\/[0-9a-f]+\/js\/strip\.js"><\/script>/);
  const css = readFileSync(new URL('../assets/site.css', import.meta.url), 'utf8');
  assert.match(css, /\.strip \{[^}]*overflow-x: auto/);
  const js = readFileSync(new URL('../assets/js/strip.js', import.meta.url), 'utf8');
  assert.match(js, /prefers-reduced-motion: reduce/);
  assert.match(js, /setAttribute\('aria-hidden', 'true'\)/);
  assert.match(js, /setAttribute\('inert', ''\)/);
});

test('navigation: three numbered steps take you from the landing page to your list to Google Play', () => {
  assert.deepEqual(JOURNEY.map((j) => j.href), ['#stuff', '/my-list/', '#get']);
  const nav = main.slice(main.indexOf('class="wrap journey"'), main.indexOf('</nav>'));
  assert.match(nav, /aria-label="How to get started"/);
  for (const j of JOURNEY) assert.ok(nav.includes(`href="${j.href}"`), j.href);
  assert.match(main, /id="get" class="hero-actions">\s*<div class="store-badges">\s*<a class="play-badge" href="[^"]+">/);
  assert.ok(main.includes('<a class="btn btn-dark btn-lg" href="/my-list/">Pick the ones that are yours</a>'));
  assert.ok(main.includes('href="/stuff-you-should-do/">See the whole guide</a>'));
  // The Play badge is on the page at least twice: the hero and the price band.
  assert.ok((main.match(/class="play-badge"/g) || []).length >= 2);
});

test('navigation: every page has the same short header: the guide, My list, and Get Do', () => {
  for (const p of pages) {
    const h = p.html.slice(p.html.indexOf('<header'), p.html.indexOf('</header>'));
    const hrefs = [...h.matchAll(/href="([^"]+)"/g)].map((m) => m[1]);
    const get = p.path === '/' ? '#get' : '/#get';
    assert.deepEqual(hrefs, ['/', '/stuff-you-should-do/', '/my-list/', get], p.path);
    assert.match(h, /Get Do<span class="nav-get-long"> for Android<\/span><\/a>/, p.path);
    assert.equal(/#how|#price/.test(h), false, p.path);
  }
  assert.match(byPath.get('/my-list/').html, /<a href="\/my-list\/" aria-current="page">My list/);
  assert.match(byPath.get('/stuff-you-should-do/').html, /<a href="\/stuff-you-should-do\/" aria-current="page">Stuff You Should Do/);
});

test('rules: no ADHD, body doubling or health claims anywhere, meta and alt text included', () => {
  const banned = /ADHD|attention deficit|body doubl|neurodiver|neurotypical|executive function|diagnos|designed for (people|brains)|for moms|anxiety|mental load relief|reduces stress|stress-free/i;
  for (const p of pages) {
    const m = readable(p.html).match(banned);
    assert.equal(m, null, p.path + ': ' + (m && m[0]));
  }
  assert.equal(banned.test(SITE.ogImageAlt), false);
});

test('rules: the home page has no prices, promises nothing about ads, and markets no widget, sharing or Gemini', () => {
  const t = readable(home);
  assert.equal(/\$\s?\d|A\$|AUD|USD|\d+\.\d\d\b/.test(t), false, 'no price');
  // Sponsored links are a planned revenue line (pricing decision, item 10), so no ad promise.
  assert.equal(/no ads|ad-free|ads, ever/i.test(text(main)), false);
  assert.ok(text(main).includes('Free to download.'));
  assert.ok(text(main).includes('Do Unlimited is an optional yearly subscription on Google Play.'));
  assert.equal(/widget|Gemini|share (it )?to Do|anything you share|share your list/i.test(t), false);
});

test('rules: no made-up proof on the home page (stats, ratings, testimonials)', () => {
  const t = text(mainNoStrip);
  assert.equal(/\d+\s?%|\b\d[\d,]*\+? (users|people|downloads|families|moms|reviews)\b|★|stars?\b|rated|testimonial|"[^"]{20,}"\s*[-—]\s*\w/i.test(t), false);
  // The only quote is the example of typing a reminder.
  assert.deepEqual([...t.matchAll(/"([^"]+)"/g)].map((m) => m[1]), ['Bins out every Thursday 7pm.']);
});

test('rules: the home page copy is US English', () => {
  const t = text(mainNoStrip) + ' ' + readable(home.slice(0, home.indexOf('<body')));
  const uk = /\b(colour|favourite|organis\w*|recognis\w*|realis\w*|behaviour|centre|licence|tyres?|mum|programme|catalogue|whilst|cheque)\b/i;
  const m = t.match(uk);
  assert.equal(m, null, m && m[0]);
});

// The landing redesign (specs/web-landing-redesign.md on docs/web-landing-redesign, 4 Dec 2026)
// and the navigation fix: landing, then "pick what you forget", then Google Play.
import { test } from 'node:test';
import { unbrandDo } from '../src/brand.js';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { loadModel } from '../src/catalogue.js';
import { renderSite } from '../src/build.js';
import { notFoundPage, stripItems, JOURNEY } from '../src/pages.js';
import { SITE } from '../src/config.js';

const model = loadModel();
// Wording checks read "Do" as the plain word; test/brand.test.js checks the wordmark markup.
const pages = [...renderSite(model), { path: '/404', html: notFoundPage(model) }].map((p) => ({ ...p, html: unbrandDo(p.html) }));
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
  assert.ok(text(main).includes('The permission slip, the pest treatment, the dryer vent. Put them in Do, the reminder app for your phone, and it keeps nagging until you mark each one done.'));
  // Tim, 4 Dec: make it obvious there's an app called Do. Its name and what it is sit above the headline.
  assert.match(main, /<p class="app-id"><span class="app-mark"><svg class="app-icon" aria-hidden="true" focusable="false"[^>]*>[\s\S]*?<\/svg><\/span><span><span class="app-name"><svg class="app-wordmark" aria-hidden="true" focusable="false"[^>]*>[\s\S]*?<\/svg><span class="sr-only">Do<\/span><\/span><span class="app-what">The reminder app that won(&#39;|')t let you forget<\/span><\/span><\/p>\s*<h1/);
  assert.ok(main.indexOf('class="hero-phone"') < main.indexOf('id="stuff"'), 'the app picture is in the hero');
  assert.equal((main.match(/<h1\b/g) || []).length, 1);
  // The old opener is now only the title tag.
  assert.match(home, /<title>Do\. It won(&#39;|')t let you forget\.<\/title>/);
});

test('landing: sections run hero, the strip, what Do does, how things get in, then the footer (no price band: Tim, 9 Dec 2026)', () => {
  assert.equal(home.includes('id="price"'), false);
  const order = ['id="hero-h"', 'id="stuff"', 'id="does"', 'id="how"', '<footer'].map((m) => home.indexOf(m));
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
  const items = [...main.matchAll(/<li class="strip-item area-[a-z]+"><span class="strip-tag">([^<]+)<\/span><span class="strip-title">([^<]+)<\/span><\/li>/g)];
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
  // No count: the catalogue grows (Tim, 4 Dec 2026).
  assert.ok(text(main).includes('The things most people mean to do, and usually keep in their head.'));
  assert.equal(/\b150\b|hundred and fifty/i.test(readable(home)), false, 'no job count on the home page');
  // No "pick the ones that apply to you" or "that are yours" (Tim, 9 Dec 2026).
  assert.equal(/apply to you|that are yours/i.test(text(main)), false);
});

test('landing: stripItems mixes areas and has no repeats', () => {
  const s = stripItems(model);
  assert.equal(new Set(s.map((x) => x.id)).size, s.length);
  // After the lead jobs, no area repeats while others still have jobs left.
  const firstRound = s.slice(8, 8 + model.areas.length).map((x) => x.tag);
  assert.equal(new Set(firstRound).size, firstRound.length);
});

test('landing: the strip is a keyboard-reachable region with no pause button, and works without JavaScript', () => {
  assert.match(main, /<div class="strip-frame">\s*<div class="strip" data-strip tabindex="0" role="region" aria-label="Things people forget\. Scroll sideways to see them all\.">/);
  // A fade and an arrow say the cut-off card continues. The arrow stays hidden until the script wires it up.
  assert.match(main, /<button type="button" class="strip-next" data-strip-next hidden>/);
  const css = readFileSync(new URL('../assets/site.css', import.meta.url), 'utf8');
  assert.match(css, /\.strip-frame::after \{[^}]*linear-gradient\(to right/);
  // No pause button (Tim, 5 Dec 2026): it stops on hover, focus and touch instead.
  assert.equal(/strip-toggle|Pause the moving list/.test(home), false);
  assert.match(home, /<script type="module" src="\/assets\/v\/[0-9a-f]+\/js\/strip\.js"><\/script>/);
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
  assert.ok(main.includes('<a class="btn btn-dark btn-lg" href="/my-list/">Make my list</a>'));
  assert.match(main, /<h2 id="does-h" class="display h-section does-sentences"><span>Then it keeps at you until it's done\.<\/span><span>You choose how often\.<\/span><\/h2>/);
  const sentences = readFileSync(new URL('../assets/site.css', import.meta.url), 'utf8').match(/\.does-sentences \{[^}]*\}/)[0];
  assert.equal(/font-family|font-size|font-weight/.test(sentences), false, sentences);
  assert.match(main, /<span class="phone-date">Wednesday, December 16<\/span>/);
  assert.match(main, /<span>Later\.\.\.<\/span>/);
  assert.ok(main.includes('href="/stuff-you-should-do/">See the whole guide</a>'));
  // The Play badge is in the hero (the price band went on 9 Dec 2026).
  assert.equal((main.match(/class="play-badge"/g) || []).length, 1);
});

test('navigation: every page has the same short header: the guide, My list, and the Google Play badge', () => {
  for (const p of pages) {
    const h = p.html.slice(p.html.indexOf('<header'), p.html.indexOf('</header>'));
    const hrefs = [...h.matchAll(/\shref="([^"]+)"/g)].map((m) => m[1]);
    // The header button is the Google Play badge and goes straight to Google Play, the same as the
    // badge on the page (Tim, 5 Dec 2026); site.js swaps in the App Store badge and the iPhone page on iOS.
    assert.deepEqual(hrefs, ['/', '/stuff-you-should-do/', '/my-list/', SITE.playUrl], p.path);
    assert.match(h, /<a class="nav-get" href="[^"]+" data-ios-href="\/iphone\/"><img class="nav-badge" src="[^"]*\/badges\/google-play-badge\.png" alt="Get it on Google Play"[^>]* data-ios-src="[^"]*\/badges\/app-store-badge\.svg" data-ios-alt="App Store: coming soon"><\/a>/, p.path);
    // Menu links stay plain text so they read as links (Tim, 5 Dec 2026); the logo carries the wordmark.
    assert.match(h, /<a href="\/stuff-you-should-do\/"[^>]*>Stuff You Should Do<\/a>/, p.path);
    assert.equal(/wordmark-inline|brand-do/.test(h), false, p.path);
    assert.equal(/#how|#price/.test(h), false, p.path);
  }
  assert.match(byPath.get('/my-list/').html, /<a href="\/my-list\/" aria-current="page">My list/);
  assert.match(byPath.get('/stuff-you-should-do/').html, /<a href="\/stuff-you-should-do\/" aria-current="page">Stuff You Should Do<\/a>/);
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
  // No pricing section (Tim, 9 Dec 2026): visitors don't know Stuff You Should Do or Do Unlimited yet.
  assert.equal(/Free to download|always free|Do Unlimited/.test(text(main)), false);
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

/* ---------- 4 Dec 2026 follow-ups (Tim): iPhone, video, wording ---------- */

test('iPhone: until Do is in the App Store, "Do for iPhone" goes to a coming-soon page that asks nothing and counts nothing by default', () => {
  const page = byPath.get('/iphone/');
  assert.ok(page, 'the /iphone/ page exists');
  const h = page.html;
  assert.match(h, /<meta name="robots" content="noindex">/);
  assert.match(h, /<h1 class="display h-flow">Do for iPhone is on its way<\/h1>/);
  assert.ok(text(h).includes("Do isn't in the App Store yet."));
  const mail = h.match(/href="(mailto:[^"]+)">Email me when it&#39;s out<\/a>|href="(mailto:[^"]+)">Email me when it's out<\/a>/);
  assert.ok(mail, 'email me button');
  assert.match(mail[1] || mail[2], /subject=Tell%20me%20when%20Do%20is%20on%20iPhone/);
  assert.equal(SITE.countIphoneVisits, false);
  assert.equal(/_vercel\/insights/.test(h), false, 'no counter until Tim turns on Vercel Web Analytics');
  assert.equal(byPath.get('/sitemap.xml') ? byPath.get('/sitemap.xml').html.includes('/iphone/') : false, false);
  // Home links to it twice (hero and price band).
  assert.equal((main.match(/<a class="iphone-soon" href="\/iphone\/">/g) || []).length, 1);
  // The privacy draft says what happens to that email.
  assert.ok(text(byPath.get('/privacy/').html).includes('we use your address only to tell you once when Do is in the App Store, then delete it'));
});

test('iPhone: with counting on, only the iPhone page loads Vercel\'s counter, and the privacy page says so', async () => {
  const { iphonePage, privacyPage, homePage } = await import('../src/pages.js');
  const saved = { ...SITE };
  try {
    SITE.countIphoneVisits = true;
    assert.match(iphonePage(model), /<script defer src="\/_vercel\/insights\/script\.js"><\/script>/);
    assert.equal(/_vercel\/insights/.test(homePage(model)), false);
    assert.ok(text(unbrandDo(privacyPage(model))).includes('We count visits to the "Do for iPhone" page with Vercel Web Analytics, which sets no cookies'));
  } finally {
    Object.assign(SITE, saved);
  }
});

test('video: no video until Tim sets one; then a play button that loads YouTube only when pressed', async () => {
  const { heroMedia, homePage, privacyPage } = await import('../src/pages.js');
  assert.equal(SITE.youtubeId, null);
  assert.equal(/youtube|data-video/.test(home), false, 'no video yet');
  const saved = { ...SITE };
  try {
    SITE.youtubeId = 'abcDEF12345';
    const m = String(heroMedia(SITE));
    assert.match(m, /data-video="abcDEF12345"/);
    // Without JavaScript the button is a plain link to the video on YouTube.
    assert.match(m, /<a class="video-play" href="https:\/\/www\.youtube\.com\/watch\?v=abcDEF12345" data-video-play>/);
    assert.equal(/<iframe/.test(m), false, 'no player until play is pressed');
    const h = unbrandDo(homePage(model));
    assert.match(h, /js\/video\.js"><\/script>/);
    assert.ok(text(unbrandDo(privacyPage(model))).includes("Nothing loads from YouTube until you press play."));
  } finally {
    Object.assign(SITE, saved);
  }
  const js = readFileSync(new URL('../assets/js/video.js', import.meta.url), 'utf8');
  assert.match(js, /https:\/\/www\.youtube-nocookie\.com\/embed\//);
  const vercel = JSON.parse(readFileSync(new URL('../vercel.json', import.meta.url), 'utf8'));
  assert.match(vercel.headers[0].headers[0].value, /frame-src https:\/\/www\.youtube-nocookie\.com;/);
});

test('wording: step 2 says what actually happens (no "we suggest the rest")', () => {
  assert.equal(/suggests? the rest/i.test(readable(home)), false);
  assert.ok(text(main).includes('Say what you look after, like a home, a car or kids, then tick the jobs you want reminders for.'));
});

test('wording: on the home page no sentence starts with "Do" meaning the app (it reads as the verb)', () => {
  const t = text(main);
  const hits = t.match(/(?:^|[.!?;:"]\s+)Do (?!Unlimited|Cloud|Not Disturb|for iPhone)[a-z]+/g) || [];
  // Job titles on the strip can start with the verb "Do" ("Do your tax return"); they're not about the app.
  const titles = new Set(model.items.map((i) => i.title.split(' ').slice(0, 2).join(' ')));
  assert.deepEqual(hits.map((h) => h.replace(/^[.!?;:"\s]+/, '')).filter((h) => !titles.has(h)), []);
});

test('strip: each card is shaded by its area', () => {
  const css = readFileSync(new URL('../assets/site.css', import.meta.url), 'utf8');
  // One tint, line and ink per area, shared by the strip and the list builder's groups.
  for (const a of model.areas) {
    assert.match(css, new RegExp(`\\.area-${a.id} \\{ --area-bg: #[0-9A-F]{6}; --area-line: #[0-9A-F]{6}; --area-ink: #[0-9A-F]{6}; \\}`), a.id);
  }
  assert.match(css, /\.strip-item\[class\*="area-"\] \{ background: var\(--area-bg\); border-color: var\(--area-line\); \}/);
  assert.match(css, /\.pick-toggle \{[^}]*background: var\(--area-bg/);
  const cards = [...main.matchAll(/<li class="strip-item area-([a-z]+)"><span class="strip-tag">([^<]+)<\/span>/g)];
  assert.equal(cards.length, model.items.length);
  for (const [, id, tag] of cards) assert.equal(model.areas.find((a) => a.id === id).short, tag);
});

// Launch preparation checks: privacy and terms drafts, "Last checked" from sourcesChecked,
// the suggest page by email, the home page, share image tags, caching headers, fingerprinted
// assets, the sitemap and robots.txt.
import { test } from 'node:test';
import { unbrandDo } from '../src/brand.js';
import assert from 'node:assert/strict';
import { readFileSync, mkdtempSync, rmSync, existsSync, readdirSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { loadModel, buildModel, loadJson, CATALOGUE_PATH, ORDINALS_PATH, FREQUENCIES_PATH, GUIDE_PATH, isIsoDate } from '../src/catalogue.js';
import { renderSite, build } from '../src/build.js';
import { notFoundPage } from '../src/pages.js';
import { SITE } from '../src/config.js';
import { ASSET_BASE, ASSET_VERSION, assetVersion } from '../src/assets.js';
import { suggestionText, suggestionMailto, knownTopic, SUGGEST_LIMITS, MAILTO_MAX } from '../src/lib/suggest.js';
import { goLiveProblems } from '../scripts/check-golive.js';
import { usDate } from '../src/lib/text.js';

const model = loadModel();
// Wording checks read "Do" as the plain word; test/brand.test.js checks the wordmark markup.
const pages = [...renderSite(model), { path: '/404', html: notFoundPage(model) }].map((p) => ({ ...p, html: unbrandDo(p.html) }));
const byPath = new Map(pages.map((p) => [p.path, p]));
const vercel = JSON.parse(readFileSync(new URL('../vercel.json', import.meta.url), 'utf8'));
const unescape = (s) => s.replace(/&#39;/g, "'").replace(/&quot;/g, '"').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&amp;/g, '&');
const mainOf = (h) => h.slice(h.indexOf('<main'), h.indexOf('</main>'));
const visible = (h) => unescape(h.replace(/<!--[\s\S]*?-->/g, ' ').replace(/<script[\s\S]*?<\/script>/g, ' ').replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' '));

/* ---------- Privacy and terms ---------- */

test('launch: the privacy page is a real draft covering the website, the app, Do Cloud and contact', () => {
  const h = byPath.get('/privacy/').html;
  const text = visible(mainOf(h));
  const must = [
    /No account, no cookies, no analytics/,
    /local storage on this device\. They are not sent to us/,
    /holds only item numbers from the guide, the areas you picked and any "how often" you changed/,
    /hosted by Vercel/, /IP address/,
    /Your reminders stay on your phone/,
    /Android's own backup/,
    /Google Play handles the payment/,
    /anonymous|random ID/i,
    /Firebase Cloud Messaging/,
    /plus the reminders it created and whether each is done\. It never sees the rest of your list/,
    /Sydney, Australia \(region australia-southeast1\)/,
    /deleted 7 days after/, /30 days/, /180 days/,
    /disconnecting an assistant in Do \(Assistants screen\) deletes its reminders, activity and requests straight away/,
    // QA launch prep P1 to P6: only what the code supports.
    /a record that its access was revoked, with no reminder details, is kept for 30 days/,
    /database and functions run on Google Cloud in Sydney/, /Google's global Firebase services/,
    /Google Cloud keeps standard logs of requests to Do Cloud, such as the IP address/,
    /handled by the assistant's own provider/,
    /when you start a Do Unlimited purchase/, /one-way hash of Do's anonymous device ID/,
    /never asks or works out where you live/,
  ];
  for (const re of must) assert.match(text, re);
  assert.equal(/email us|sooner if|on request/i.test(text.split('Contact')[0]), false, 'no deletion by email promise (QA P1)');
  assert.match(h, /<!-- TIM: this line must match the target audience set in the Play Console/);
  assert.ok(mainOf(h).includes(`<a href="mailto:${SITE.contactEmail}">${SITE.contactEmail}</a>`));
  // Approved by Tim on 5 Dec 2026: no draft marker, and a real date.
  assert.equal(/<!--\s*DRAFT/.test(h), false);
  assert.match(text, /Last updated: December 5, 2026/);
  assert.equal(/placeholder|draft|\[Tim/i.test(text), false, 'no visible draft or placeholder note');
});

test('launch: the terms page covers general information, local rules, no warranty and Google Play billing', () => {
  const h = byPath.get('/terms/').html;
  const text = visible(mainOf(h));
  for (const re of [/general information/, /not professional, legal, financial, medical or safety advice/, /check your local rules/,
    /without warranties of any kind/, /subscription billed by Google Play/, /Cancel any time in Google Play/]) assert.match(text, re);
  assert.equal(/<!--\s*DRAFT/.test(h), false, 'terms approved 5 Dec 2026');
  assert.match(text, /governed by the law of Western Australia, Australia/);
  assert.match(text, /Last updated: December 5, 2026/);
  assert.equal(/placeholder|draft|\[Tim|\[DATE\]/i.test(text) || h.includes('[Governing law'), false);
  assert.ok(mainOf(h).includes(`href="mailto:${SITE.contactEmail}"`));
});

/* ---------- "Last checked" from sourcesChecked ---------- */

test('launch: "Last checked" shows only for topics with a sourcesChecked date, in US style', () => {
  const catalogue = loadJson(CATALOGUE_PATH);
  const ordinals = loadJson(ORDINALS_PATH);
  const frequencies = loadJson(FREQUENCIES_PATH);
  for (const t of catalogue.topics) delete t.sourcesChecked;
  catalogue.topics.find((t) => t.id === 'smoke-alarms').sourcesChecked = '2026-12-03';
  const site = renderSite(buildModel(catalogue, ordinals, frequencies)).map((p) => ({ ...p, html: unbrandDo(p.html) }));
  const page = (id) => site.find((p) => p.kind === 'job' && p.topic.id === id).html;
  assert.ok(page('smoke-alarms').includes('<span data-sources-checked>Last checked <time datetime="2026-12-03">December 3, 2026</time>.</span>'));
  assert.equal(/Last checked/.test(page('dentist')), false, 'hidden without a date');
  assert.match(page('dentist'), /Spot something wrong\? Tell us\./);
  assert.equal(site.some((p) => /\[DATE\]/.test(p.html.replace(/Last updated: \[DATE\]/g, ''))), false, 'no [DATE] placeholder in topic pages');
  catalogue.topics.find((t) => t.id === 'smoke-alarms').sourcesChecked = '3 Dec 2026';
  assert.throws(() => buildModel(catalogue, ordinals, frequencies), /smoke-alarms has sourcesChecked "3 Dec 2026"/);
  assert.equal(isIsoDate('2026-02-30'), false);
  assert.equal(usDate('2026-01-09'), 'January 9, 2026');
});

/* ---------- Suggest by email ---------- */

test('launch: the suggest page works with no server: a mailto link with the address shown, and a copy button', () => {
  const h = mainOf(byPath.get('/suggest/').html);
  const email = SITE.contactEmail;
  assert.ok(h.includes(`data-email="${email}"`));
  const links = [...h.matchAll(/<a href="(mailto:[^"]+)" data-mailto>([^<]+)<\/a>/g)];
  assert.ok(links.length >= 2);
  for (const [, href, text] of links) {
    assert.equal(text, email, 'the address is shown as text');
    assert.ok(unescape(href).startsWith('mailto:' + email + '?subject=Suggestion%20for%20Stuff%20You%20Should%20Do'));
  }
  assert.match(h, /<button type="button" class="btn btn-outline btn-lg" data-suggest-copy>Copy my suggestion<\/button>/);
  assert.match(h, /data-suggest-status role="status"/);
  assert.equal(/doesn't send anything|not switched on/i.test(h), false);
  // CSP form-action 'self' blocks a mailto: form action, so the form has none.
  assert.equal(/<form[^>]*action="mailto:/.test(h), false);
});

test('launch: the suggestion email text and mailto link', () => {
  const text = suggestionText({ kind: 'fix', what: ' Flush the water heater ', often: 'every year', source: 'https://example.org/a?b=1&c=2', name: 'Sam', topic: 'water-heater' });
  assert.equal(text, 'A correction (topic: water-heater)\nWhat people should remember to do: Flush the water heater\nHow often: every year\nWhere I heard it: https://example.org/a?b=1&c=2\nFirst name for a thank-you: Sam');
  assert.equal(suggestionText({ what: 'x' }), 'Something new\nWhat people should remember to do: x');
  const href = suggestionMailto('a@example.com', text);
  assert.ok(href.startsWith('mailto:a@example.com?subject=Suggestion%20for%20Stuff%20You%20Should%20Do&body='));
  const body = decodeURIComponent(href.split('&body=')[1]);
  assert.equal(body, text.replace(/\n/g, '\r\n'));
  assert.equal(/[&?=#]/.test(href.split('&body=')[1]), false, 'the body is fully encoded');
});

/* ---------- Home page (Spec 17 F.1 applies to search, and the home page has none) ---------- */

test('launch: the home page has no search box, so no button can look attached to one', () => {
  const h = mainOf(byPath.get('/').html);
  assert.equal(/<form|<input|role="search"/.test(h), false);
  // Its buttons sit in their own row under the intro, not beside a field.
  // The hero's buttons are the store badges. No jump link under them: the journey's first step is
  // right below (Tim, 5 Dec 2026).
  assert.match(h, /<div id="get" class="hero-actions">\s*<div class="store-badges">[\s\S]*?<\/div>\s*<\/div>/);
  assert.equal(/<p class="small">Free to download\.<\/p>/.test(h), false, 'no "Free to download." under the badges (Tim, 9 Dec 2026)');
});

/* ---------- Share image and tags ---------- */

test('launch: every page has the share image and large Twitter card tags', () => {
  const img = SITE.origin + '/og.png';
  for (const p of pages) {
    assert.ok(p.html.includes(`<meta property="og:image" content="${img}">`), p.path);
    assert.ok(p.html.includes('<meta property="og:image:width" content="1200">'), p.path);
    assert.ok(p.html.includes('<meta property="og:image:height" content="630">'), p.path);
    assert.match(p.html, /<meta property="og:image:alt" content="[^"]{20,}">/, p.path);
    assert.ok(p.html.includes('<meta name="twitter:card" content="summary_large_image">'), p.path);
    assert.ok(p.html.includes(`<meta name="twitter:image" content="${img}">`), p.path);
    const title = p.html.match(/<title>([^<]+)<\/title>/)[1];
    assert.ok(p.html.includes(`<meta name="twitter:title" content="${title}">`), p.path);
  }
  const png = readFileSync(new URL('../assets/og.png', import.meta.url));
  assert.equal(png.subarray(1, 4).toString(), 'PNG');
  assert.deepEqual([png.readUInt32BE(16), png.readUInt32BE(20)], [1200, 630]);
  assert.ok(png.length < 300000, 'small enough for link previews');
});

/* ---------- Caching and fingerprinted assets ---------- */

/** Vercel header sources here are regular expressions after the path (path-to-regexp groups). */
const headersFor = (p) => vercel.headers.filter((h) => new RegExp('^' + h.source + '$').test(p)).flatMap((h) => h.headers);

test('launch: vercel.json caches fingerprinted assets and fonts for a year and revalidates everything else; CSP kept', () => {
  assert.equal(vercel.headers[0].source, '/(.*)');
  assert.ok(vercel.headers[0].headers.some((x) => x.key === 'Content-Security-Policy' && /default-src 'self'/.test(x.value)));
  const cache = (p) => headersFor(p).filter((x) => x.key === 'Cache-Control').map((x) => x.value);
  const year = 'public, max-age=31536000, immutable';
  const fresh = 'public, max-age=0, must-revalidate';
  for (const p of [ASSET_BASE + '/site.css', ASSET_BASE + '/js/site.js', ASSET_BASE + '/js/lib/listcode.js', '/assets/fonts/inter-latin-400-normal.woff2']) assert.deepEqual(cache(p), [year], p);
  for (const p of ['/', '/index.html', '/stuff-you-should-do/tires/', '/l/082G21BD', '/assets/catalogue.json', '/og.png', '/favicon.svg', '/sitemap.xml', '/robots.txt']) assert.deepEqual(cache(p), [fresh], p);
  for (const p of ['/', ASSET_BASE + '/site.css']) assert.ok(headersFor(p).some((x) => x.key === 'Content-Security-Policy'), p + ' keeps the CSP');
});

test('launch: pages load the stylesheet and scripts from the fingerprinted folder, and the build puts them there', () => {
  assert.match(ASSET_VERSION, /^[0-9a-f]{10}$/);
  assert.equal(assetVersion(), ASSET_VERSION, 'stable for the same files');
  for (const p of pages) {
    assert.ok(p.html.includes(`<link rel="stylesheet" href="${ASSET_BASE}/site.css">`), p.path);
    for (const m of p.html.matchAll(/<script type="module" src="([^"]+)"/g)) assert.ok(m[1].startsWith(ASSET_BASE + '/js/'), p.path);
  }
  const dir = mkdtempSync(path.join(tmpdir(), 'do-web-launch-'));
  try {
    build(dir);
    for (const f of ['site.css', 'js/site.js', 'js/mylist.js', 'js/share.js', 'js/lib/listcode.js', 'js/lib/suggest.js']) assert.ok(existsSync(path.join(dir, ASSET_BASE, f)), f);
    assert.equal(existsSync(path.join(dir, 'assets/js')), false, 'no unversioned copy to go stale');
    assert.equal(existsSync(path.join(dir, 'assets/site.css')), false);
    assert.ok(existsSync(path.join(dir, 'og.png')));
    // Sitemap and robots follow the renamed topics.
    const sitemap = readFileSync(path.join(dir, 'sitemap.xml'), 'utf8');
    for (const id of ['tires', 'air-conditioning', 'water-heater', 'renters-insurance']) assert.ok(sitemap.includes(`<loc>${SITE.origin}${model.topicMap.get(id).lead.path}</loc>`), id);
    for (const id of ['tyres', 'air-con', 'hot-water', 'contents-insurance']) assert.equal(sitemap.includes(`${GUIDE_PATH}${id}/<`), false, id);
    const locs = [...sitemap.matchAll(/<loc>([^<]+)<\/loc>/g)].map((m) => m[1]);
    assert.equal(new Set(locs).size, locs.length, 'no duplicates');
    for (const l of locs) assert.ok(existsSync(path.join(dir, l.replace(SITE.origin, ''), 'index.html')), l);
    assert.equal(readFileSync(path.join(dir, 'robots.txt'), 'utf8'), `User-agent: *\nAllow: /\n\nSitemap: ${SITE.origin}/sitemap.xml\n`);
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});

/* ---------- QA launch prep fixes ---------- */

test('launch (QA L1): only a known topic id goes into the suggestion; the fields have limits', () => {
  const ids = model.topics.map((t) => t.id);
  assert.equal(knownTopic('smoke-alarms', ids), 'smoke-alarms');
  for (const bad of ['smoke-alarms)\nWhere I heard it: x', 'nope', '', null, undefined, 'smoke']) assert.equal(knownTopic(bad, ids), '', String(bad));
  const h = mainOf(byPath.get('/suggest/').html);
  assert.ok(h.includes(`data-topics="${ids.join(' ')}"`));
  for (const [name, max] of Object.entries(SUGGEST_LIMITS)) assert.match(h, new RegExp(`name="${name}"[^>]*maxlength="${max}"`), name);
  assert.equal(SUGGEST_LIMITS.what, 1500);
  assert.match(h, /<p class="body-copy" data-too-long hidden>Your suggestion is too long to open in an email app\. Copy it/);
  // A lone surrogate doesn't break the link.
  assert.doesNotThrow(() => suggestionMailto('a@example.com', 'half \uD83D emoji'));
  // At the limit the link is too long for some email apps, so the page offers Copy instead.
  assert.ok(suggestionMailto(SITE.contactEmail, suggestionText({ what: 'é'.repeat(SUGGEST_LIMITS.what) })).length > MAILTO_MAX);
});

test('launch: the go-live guard lists what is left, and passes once it is all done', () => {
  // Tim confirmed the contact mailbox on 3 Dec 2026, and privacy, terms, the date and governing
  // law on 5 Dec 2026, so the real config leaves nothing.
  assert.equal(SITE.contactEmail, 'evansappstudio@gmail.com');
  const same = [{ name: 'sysd.json', ok: true, why: 'matches' }];
  assert.deepEqual(goLiveProblems(pages, SITE, same), []);
  // Each check still catches its placeholder.
  const marked = [{ path: '/x/', html: '<!-- DRAFT x --><p>Last updated: [DATE]</p><!-- [Governing law: x] -->' }];
  const left = goLiveProblems(marked, { ...SITE, contactEmailConfirmed: false }, same).map((l) => l.what);
  assert.equal(left.length, 4, left.join('; '));
  for (const re of [/DRAFT/, /\[DATE\]/, /Governing law/, /contact mailbox/]) assert.ok(left.some((w) => re.test(w)), String(re));
  assert.equal(left.some((w) => /badge/i.test(w)), false, 'the real store badges are in');
  const clean = [{ path: '/', html: '<p>Ready</p>' }];
  assert.deepEqual(goLiveProblems(clean, { ...SITE, contactEmailConfirmed: true }, same), []);
  // A catalogue snapshot that differs from the app blocks go-live.
  const differs = goLiveProblems(clean, { ...SITE, contactEmailConfirmed: true }, [{ name: 'sysd.json', ok: false, why: 'differs' }]);
  assert.equal(differs.length, 1);
  assert.match(differs[0].what, /catalogue snapshot differs/);
});

/* ---------- Store badges ---------- */

test('launch: the official store badges: Play links to the listing; iPhone goes to the coming-soon page until Do is in the App Store', () => {
  const sha = (f) => readFileSync(new URL('../assets/badges/' + f, import.meta.url));
  const play = sha('google-play-badge.png');
  assert.deepEqual([play.readUInt32BE(16), play.readUInt32BE(20)], [646, 250], 'Google\'s badge with its padding, not cropped');
  assert.match(sha('app-store-badge.svg').toString(), /^<svg[^>]*width="119\.66407" height="40"/);
  assert.equal(SITE.iphoneLive, false);
  let count = 0;
  for (const p of pages) {
    assert.equal(/data-placeholder="google-play-badge"|play-slot|badge goes here|Coming soon to iPhone/.test(p.html), false, p.path);
    // The privacy and terms drafts describe the Android app as it is; marketing pages don't say "for Android".
    if (!['/privacy/', '/terms/'].includes(p.path)) assert.equal(/for Android/.test(p.html), false, p.path);
    for (const [block] of p.html.matchAll(/<div class="store-badges">[\s\S]*?<\/div>/g)) {
      count++;
      const a = block.match(/<a class="play-badge" href="([^"]+)"( data-play-link)?><img src="([^"]+)" alt="Get it on Google Play" width="155" height="60"><\/a>/);
      assert.ok(a, p.path + ' Play badge');
      assert.equal(a[3], ASSET_BASE + '/badges/google-play-badge.png');
      if (!a[2]) assert.equal(unescape(a[1]), SITE.playUrl);
      if (p.path === '/iphone/') continue;
      // Apple's badge may only link to the app's App Store page, so until then it is a plain image
      // (not inside a link) with a "Coming soon" link to the iPhone page under it.
      assert.match(block, /<span class="app-store-soon"><img src="[^"]+\/badges\/app-store-badge\.svg" alt="App Store" width="120" height="40"><a class="iphone-soon" href="\/iphone\/">Coming soon<span class="sr-only"> to the App Store<\/span><\/a><\/span>/, p.path);
      assert.equal(/<a[^>]*>\s*<img[^>]*app-store-badge/.test(block), false, p.path + ': the badge is not a link yet');
      assert.equal(/tabindex|aria-disabled|opacity|filter|grayscale/.test(block), false, p.path);
    }
  }
  assert.equal(count, 4, 'home, My list, the list landing page and the iPhone page');
});

test('launch: with iphoneLive on, Apple\'s unmodified badge links to the App Store page', async () => {
  const { storeBadges } = await import('../src/pages.js');
  const saved = { ...SITE };
  try {
    Object.assign(SITE, { iphoneLive: true, appStoreUrl: 'https://apps.apple.com/app/id123456789' });
    const block = String(storeBadges());
    assert.ok(block.includes(`<a class="app-store-badge" href="https://apps.apple.com/app/id123456789"><img src="${ASSET_BASE}/badges/app-store-badge.svg" alt="Download on the App Store" width="120" height="40"></a>`));
    assert.equal(block.includes('iphone-soon'), false);
  } finally {
    Object.assign(SITE, saved);
  }
  const css = readFileSync(new URL('../assets/site.css', import.meta.url), 'utf8');
  const appCss = css.split('\n').filter((l) => /app-store-badge img/.test(l)).join(' ');
  assert.equal(/opacity|filter|mix-blend|background/.test(appCss), false, appCss);
});

/* ---------- No free limit anywhere (Tim, 3 Dec 2026) ---------- */

test('launch: no built page (text, meta, share tags) or visitor-facing script mentions a reminder limit', () => {
  const LIMIT = /\b(5|five)\b[^.<"]{0,40}\b(free|active|reminders?)\b|\b(free|active|reminders?)\b[^.<"]{0,40}\b(5|five)\b|free limit|free tier|free for|active reminders|\blimit\w*\b[^.<"]{0,40}\breminders?\b|\breminders?\b[^.<"]{0,40}\blimit/i;
  for (const p of pages) {
    // The whole page, so meta descriptions, og text and alt text count too.
    const m = unescape(p.html.replace(/<!--[\s\S]*?-->/g, ' ')).match(LIMIT);
    assert.equal(m, null, p.path + ': ' + (m && m[0]));
  }
  const dir = mkdtempSync(path.join(tmpdir(), 'do-web-limit-'));
  try {
    build(dir);
    const scripts = (d) => readdirSync(d, { withFileTypes: true }).flatMap((e) => (e.isDirectory() ? scripts(path.join(d, e.name)) : e.name.endsWith('.js') ? [path.join(d, e.name)] : []));
    for (const f of scripts(path.join(dir, ASSET_BASE))) {
      const strings = (readFileSync(f, 'utf8').replace(/\/\*[\s\S]*?\*\/|\/\/.*$/gm, '').match(/'[^'\n]*'|"[^"\n]*"|`[^`]*`/g) || []).join(' ');
      const m = strings.match(LIMIT);
      assert.equal(m, null, f + ': ' + (m && m[0]));
    }
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
  // The pricing section and the share image's "always free" tag are gone (Tim, 9 Dec 2026).
  assert.equal(/data-pricing-line/.test(byPath.get('/').html), false);
  assert.equal(/always free/.test(SITE.ogImageAlt + ' ' + readFileSync(new URL('../scripts/og-image.js', import.meta.url), 'utf8')), false);
  assert.equal(LIMIT.test(readFileSync(new URL('../scripts/og-image.js', import.meta.url), 'utf8')), false, 'share image text');
  assert.match('Your own reminders: 5 free, or go Unlimited.', LIMIT);
});

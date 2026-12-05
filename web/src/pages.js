// Page templates. Every page is plain HTML; site.js adds the list and search.

import { html, raw, jsonScript } from './html.js';
import { inlineSvg, brandDoInPage } from './brand.js';
import { SITE } from './config.js';
import { ASSET_BASE } from './assets.js';
import { GUIDE_PATH } from './catalogue.js';
import {
  howText, questionFor, questionForItem, oneOffPhrase, joinAnd, splitWhy, lowerFirst, intervalPhrase, sentences, addAllLabel, choicesPhrase, usDate,
} from './lib/text.js';
import { SUGGEST_LIMITS } from './lib/suggest.js';

/** The standard share icon (three linked dots), drawn inline: no icon library. */
export const SHARE_ICON = raw('<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false"><circle cx="18" cy="5" r="3"></circle><circle cx="6" cy="12" r="3"></circle><circle cx="18" cy="19" r="3"></circle><path d="M8.6 13.5l6.8 4M15.4 6.5l-6.8 4"></path></svg>');

const SEARCH_ICON = raw('<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#4B5563" stroke-width="2" stroke-linecap="round" aria-hidden="true" focusable="false"><circle cx="11" cy="11" r="7"></circle><path d="M21 21l-4.3-4.3"></path></svg>');

export const url = (path) => SITE.origin + path;

/** The iPhone coming-soon page, linked from the iPhone button until Do is in the App Store. */
export const IPHONE_PATH = '/iphone/';

/**
 * "Stuff You Should Do" as a name (menu, labels, breadcrumbs): its last word is the hand-drawn
 * wordmark with the underline (BRAND.md section 11). Screen readers hear the plain words.
 * Running text keeps the plain words.
 */
export function sysdName() {
  return html`Stuff You Should <span class="sysd-do">${inlineSvg('do-wordmark.svg', 'wordmark-inline')}<span class="sr-only">Do</span></span>`;
}


/** Keeps meta descriptions to a length search results show. */
export function clip(text, max = 160) {
  return text.length > max ? text.slice(0, max - 3).replace(/\s+\S*$/, '') + '...' : text;
}

/* ---------- Shared pieces ---------- */

/**
 * The header is the same on every page: the logo, the two places a visitor goes (the guide
 * and their list), and one badge to get the app. Three choices, no section anchors, so it
 * reads the same on a phone. The button is the Google Play badge (the App Store badge on iOS).
 */
function header(current) {
  const isHome = current === 'home';
  const guideCurrent = current === 'guide-index' ? raw(' aria-current="page"') : current === 'guide' ? raw(' aria-current="true"') : '';
  return html`<a class="skip" href="#main">Skip to content</a>
<header class="site-header">
<nav class="wrap nav" aria-label="Main" data-plain-do>
<a class="logo" href="/">${inlineSvg('do-lockup.svg', 'logo-lockup')}<span class="sr-only">Do, home</span></a>
<div class="nav-links">
<a href="${GUIDE_PATH}"${guideCurrent}>Stuff You Should Do</a>
<a href="/my-list/"${current === 'my-list' ? raw(' aria-current="page"') : ''}>My list <span class="count" data-list-count>0</span><span class="sr-only"> items</span></a>
</div>
<a class="nav-get" href="${SITE.playUrl}" data-ios-href="${SITE.iphoneLive ? SITE.appStoreUrl : IPHONE_PATH}"><img class="nav-badge" src="${ASSET_BASE}/badges/google-play-badge.png" alt="Get it on Google Play" width="155" height="60" data-ios-src="${ASSET_BASE}/badges/app-store-badge.svg" data-ios-alt="${SITE.iphoneLive ? 'Download on the App Store' : 'App Store: coming soon'}"></a>
</nav>
</header>`;
}

function footer(kind) {
  if (kind === 'home') {
    return html`<footer class="wrap site-footer">
<span>Do is made by Evans App Studio, Perth, Western Australia.</span>
<a href="/privacy/">Privacy</a>
<a href="/terms/">Terms</a>
<a href="/suggest/">Suggest something</a>
<a href="/privacy/#contact">Contact</a>
</footer>`;
  }
  return html`<footer class="wrap site-footer ruled">
<span>General guidance only. Advice varies by place, so check your local advice and ask a professional where it matters.</span>
<a href="/suggest/">Suggest something</a>
<a href="/privacy/">Privacy</a>
<a href="/terms/">Terms</a>
</footer>`;
}

/**
 * The store badges, both official and unmodified, served from this site: Google Play (a link
 * to the Play listing, or with data-play-link the listing with the list as referrer) and the
 * App Store. Until Do is in the App Store (SITE.iphoneLive), Apple's badge is shown as a plain
 * image, not a link (Apple's badge may only link to the app's App Store page), with a
 * "Coming soon" link under it to the iPhone page, whose visits show the demand (Tim, 5 Dec 2026).
 * Set SITE.iphoneLive and SITE.appStoreUrl and the badge becomes the link.
 * Sizing: the Play PNG (646 by 250) has Google's transparent padding built in; at 60 px tall
 * its visible badge is about 40 px, the same height as the App Store badge (Google asks for
 * the Play badge to be the same size or larger than other stores' badges, padding kept).
 */
export function storeBadges({ href = SITE.playUrl, attrs = '' } = {}) {
  return html`<div class="store-badges">
<a class="play-badge" href="${href}"${raw(attrs)}><img src="${ASSET_BASE}/badges/google-play-badge.png" alt="Get it on Google Play" width="155" height="60"></a>
${SITE.iphoneLive
    ? html`<a class="app-store-badge" href="${SITE.appStoreUrl}"><img src="${ASSET_BASE}/badges/app-store-badge.svg" alt="Download on the App Store" width="120" height="40"></a>`
    : html`<span class="app-store-soon"><img src="${ASSET_BASE}/badges/app-store-badge.svg" alt="App Store" width="120" height="40"><a class="iphone-soon" href="${IPHONE_PATH}">Coming soon<span class="sr-only"> to the App Store</span></a></span>`}
</div>`;
}

export function layout({ path, title, description, body, current = null, footerKind = 'guide', scripts = ['site.js'], jsonLd = [], noindex = false, ogType = 'website', canonicalUrl = true }) {
  const canonical = url(path);
  return brandDoInPage(`<!doctype html>
<html lang="en-US">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
${html`<title>${title}</title>
<meta name="description" content="${description}">
${canonicalUrl ? html`<link rel="canonical" href="${canonical}">
` : ''}${noindex ? raw('<meta name="robots" content="noindex">\n') : ''}<meta property="og:type" content="${ogType}">
<meta property="og:site_name" content="Do">
<meta property="og:locale" content="${SITE.locale}">
<meta property="og:title" content="${title}">
<meta property="og:description" content="${description}">
${canonicalUrl ? html`<meta property="og:url" content="${canonical}">
` : ''}<meta property="og:image" content="${url(SITE.ogImage)}">
<meta property="og:image:width" content="1200">
<meta property="og:image:height" content="630">
<meta property="og:image:alt" content="${SITE.ogImageAlt}">
<meta name="twitter:card" content="summary_large_image">
<meta name="twitter:title" content="${title}">
<meta name="twitter:description" content="${description}">
<meta name="twitter:image" content="${url(SITE.ogImage)}">
<meta name="twitter:image:alt" content="${SITE.ogImageAlt}">
<meta name="theme-color" content="#111827">
<link rel="icon" href="/favicon.svg" type="image/svg+xml">
<link rel="preload" href="/assets/fonts/inter-latin-400-normal.woff2" as="font" type="font/woff2" crossorigin>
<link rel="preload" href="/assets/fonts/space-grotesk-latin-700-normal.woff2" as="font" type="font/woff2" crossorigin>
<link rel="stylesheet" href="${ASSET_BASE}/site.css">
${jsonLd.map((d) => html`<script type="application/ld+json">${jsonScript(d)}</script>\n`)}${scripts.map((s) => s === 'vercel-insights'
  ? raw('<script defer src="/_vercel/insights/script.js"></script>\n')
  : html`<script type="module" src="${ASSET_BASE}/js/${s}"></script>\n`)}`}</head>
<body>
${header(current)}
${body}
${footer(footerKind)}
</body>
</html>
`);
}

function crumbs(trail) {
  return html`<nav class="crumbs" aria-label="Breadcrumb" data-plain-do><ol>${trail.map((c, i) =>
    i === trail.length - 1
      ? html`<li><span aria-current="page">${c.name}</span></li>`
      : html`<li><a href="${c.path}">${c.name}</a></li>`)}</ol></nav>`;
}

function breadcrumbLd(trail) {
  return {
    '@context': 'https://schema.org',
    '@type': 'BreadcrumbList',
    itemListElement: trail.map((c, i) => ({ '@type': 'ListItem', position: i + 1, name: c.name, item: url(c.path) })),
  };
}

/**
 * One job as a tickbox row (Spec 11b section A). Ticking puts it on the browser list at once;
 * site.js then shows the "how often" slider in its slot.
 */
function tickRow(item, prefix, label = item.title, { slider = true, why = '' } = {}) {
  const id = `cb-${prefix}-${item.id}`;
  return html`<li class="job-row"${slider ? raw(' data-row') : ''}><div class="job"><input type="checkbox" id="${id}" data-item="${item.id}"><label for="${id}"><span class="job-title">${label}</span>${label === item.title ? '' : html`<span class="sr-only">: ${item.title}</span>`}</label>${why ? html`<a class="pick-why" href="${why}">Why?<span class="sr-only"> ${item.title}</span></a>` : ''}</div>${slider ? raw('<div class="freq-slot" data-freq-slot></div>') : ''}</li>`;
}

const CHEVRON = raw('<svg class="chev" viewBox="0 0 16 16" aria-hidden="true" focusable="false"><path d="M4 6l4 4 4-4" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>');

/** "Select all" / "Clear" for a topic's jobs; site.js keeps its words in step with the list. */
function selectAll(items, name, controls = '') {
  return html`<button type="button" class="more" data-select-all="${items.map((i) => i.id).join(' ')}" data-topic-name="${name}"${controls ? raw(` aria-controls="${controls}"`) : ''}><span data-text>Select all</span><span class="sr-only" data-sr> in ${name}</span></button>`;
}

const GUIDE_CRUMB = { name: 'Stuff You Should Do', path: GUIDE_PATH };

/* ---------- Home ---------- */

// Landing redesign (specs/web-landing-redesign.md, 4 Dec 2026). The page recognizes the
// reader first, then shows the stuff people forget, then what Do does about it.

/** Jobs that lead the strip, so the first screen mixes everyday jobs with paid-for ones. */
const STRIP_LEAD = [
  'Book a pest control treatment',
  'Clean the dryer vent and duct',
  'Book the car service',
  'Test the smoke alarms',
  'Sort out school and childcare forms',
  'Get the gutters cleaned',
  'Book a furnace or heating system service',
];

/**
 * Every catalogue job for the strip, as [{ id, title, tag }]. Lead jobs first, then the
 * rest taken one area at a time in turn, so the strip never shows a long run of one area.
 */
export function stripItems(model) {
  const areaOf = (item) => model.areas.find((a) => a.id === item.areas[0]) || model.areas[0];
  const lead = [];
  for (const t of STRIP_LEAD) {
    const item = model.items.find((i) => i.title.toLowerCase().startsWith(t.toLowerCase()));
    if (item && !lead.includes(item)) lead.push(item);
  }
  const queues = model.areas.map((a) => model.items.filter((i) => !lead.includes(i) && areaOf(i).id === a.id));
  const rest = [];
  while (queues.some((q) => q.length)) for (const q of queues) if (q.length) rest.push(q.shift());
  return [...lead, ...rest].map((i) => ({ id: i.id, title: i.title, tag: areaOf(i).short, area: areaOf(i).id }));
}

/** The three steps from landing to the app, shown under the hero and linked. */
export const JOURNEY = [
  { n: 1, title: 'See what people forget', body: 'Scroll the jobs most people keep in their head.', href: '#stuff' },
  { n: 2, title: 'Pick yours', body: 'Say what you look after, like a home, a car or kids. Tick the jobs that are yours.', href: '/my-list/' },
  { n: 3, title: 'Get Do', body: (SITE.iphoneLive ? 'Install it from Google Play or the App Store' : 'Install it from Google Play') + ', then send your list to it.', href: '#get' },
];

/** The lock-screen nag, showing what the app does. Drawn in HTML, no image. */
function phoneMock() {
  return html`<div class="hero-phone">
<div class="phone" role="img" aria-label="A Do nag on a phone lock screen at 4:35 PM: Pick up the prescription, nagging every hour until you mark it done.">
<div class="phone-screen" aria-hidden="true">
<span class="phone-island"></span>
<span class="phone-date">Thursday, December 3</span>
<span class="phone-time">4:35<small>PM</small></span>
<div class="nag">
<div class="nag-top"><b>Do</b><span class="nag-n">Nag 2</span></div>
<span class="nag-title">Pick up the prescription</span>
<span class="nag-sub">Nagging every hour until you mark it done.</span>
<div class="nag-actions"><span class="nag-done">Done</span><span>+10 min</span><span>Later...</span></div>
</div>
<span class="phone-home"></span>
</div>
</div>
</div>`;
}

/**
 * The hero's picture: the video when there is one, otherwise the phone. The video is a
 * play button over the phone picture; video.js swaps in YouTube's privacy-enhanced player
 * only when it's pressed. Without JavaScript the button is a link to the video on YouTube.
 */
export function heroMedia(site = SITE) {
  if (!site.youtubeId) return phoneMock();
  const watch = 'https://www.youtube.com/watch?v=' + encodeURIComponent(site.youtubeId);
  return html`<div class="hero-phone hero-video" data-video="${site.youtubeId}" data-video-title="${site.videoTitle}">
<a class="video-play" href="${watch}" data-video-play>
${phoneMock()}
<span class="video-button"><svg width="28" height="28" viewBox="0 0 24 24" aria-hidden="true" focusable="false"><path d="M8 5v14l11-7z" fill="currentColor"></path></svg><span>${site.videoTitle}</span></span>
</a>
<p class="tiny">Plays from YouTube when you press play.</p>
</div>`;
}

export function homePage(model) {
  const pillars = [
    { chip: 'You', cls: 'chip-grey', title: 'Just say it', body: '"Bins out every Thursday 7pm." Say it or type it, and the app works out the when.' },
    { chip: sysdName(), cls: 'chip-amber', title: 'Start with what people forget', body: 'Say what you look after: a home, a car, kids. You see the jobs that come with them, and tick the ones you want.', link: { href: '/my-list/', text: 'Pick what you look after' } },
    { chip: 'Your AI assistant', cls: 'chip-blue', title: 'Let your assistant set it', body: 'Connect an AI assistant such as ChatGPT or Claude. It adds reminders through Do Cloud, and the app makes sure you actually hear about them.' },
  ];
  const strip = stripItems(model);
  const body = html`<main id="main">
<section class="wrap hero hero-text" aria-labelledby="hero-h">
<div class="hero-copy">
<p class="app-id"><span class="app-mark">${inlineSvg('do-icon.svg', 'app-icon')}</span><span><span class="app-name">${inlineSvg('do-wordmark.svg', 'app-wordmark')}<span class="sr-only">Do</span></span><span class="app-what">The reminder app that won't let you forget</span></span></p>
<h1 id="hero-h" class="display h-hero">Your head is holding fifty things at once.</h1>
<p class="lede">The permission slip, the pest treatment, the dryer vent. Put them in Do, the reminder app for your phone, and it keeps nagging until you mark each one done.</p>
<div id="get" class="hero-actions">
${storeBadges()}
</div>
<p class="small">Free to download.</p>
</div>
${heroMedia()}
</section>
<nav class="wrap journey" aria-label="How to get started">
<ol>
${JOURNEY.map((j) => html`<li><a class="journey-step" href="${j.href}"><span class="journey-n" aria-hidden="true">${j.n}</span><span><span class="journey-title">${j.title}</span><span class="journey-body">${j.body}</span></span></a></li>`)}
</ol>
</nav>
<section id="stuff" class="gasp" aria-labelledby="stuff-h">
<div class="wrap">
<p class="eyebrow eyebrow-amber">${sysdName()}</p>
<h2 id="stuff-h" class="display h-section maxw-760">The things most people mean to do, and usually keep in their head.</h2>
<p class="body-copy">Pick the ones that apply to you.</p>
<div class="strip-controls"><button type="button" class="strip-toggle" data-strip-toggle aria-label="Pause the moving list" aria-pressed="false" hidden><svg class="icon-pause" viewBox="0 0 16 16" aria-hidden="true" focusable="false"><rect x="3.5" y="2.5" width="3" height="11" rx="1"/><rect x="9.5" y="2.5" width="3" height="11" rx="1"/></svg><svg class="icon-play" viewBox="0 0 16 16" aria-hidden="true" focusable="false"><path d="M4.5 2.8v10.4a.8.8 0 0 0 1.2.7l8.3-5.2a.8.8 0 0 0 0-1.4L5.7 2.1a.8.8 0 0 0-1.2.7z"/></svg></button></div>
</div>
<div class="strip" data-strip tabindex="0" role="region" aria-label="Things people forget. Scroll sideways to see them all.">
<div class="strip-track" data-strip-track>
<ul class="strip-list" data-strip-list>
${strip.map((s) => html`<li class="strip-item area-${s.area}"><span class="strip-tag">${s.tag}</span><span class="strip-title">${s.title}</span></li>`)}
</ul>
</div>
</div>
<div class="wrap row gasp-actions">
<a class="btn btn-dark btn-lg" href="/my-list/">Pick the ones that are yours</a>
<a class="btn btn-outline btn-lg" href="${GUIDE_PATH}">See the whole guide</a>
</div>
</section>
<section id="does" class="band" aria-labelledby="does-h">
<div class="wrap section does">
<div class="does-copy">
<h2 id="does-h" class="display h-section">Then it keeps at you until it's done. You choose how often.</h2>
<p class="body-copy">Your reminders ring on time. The app can get through Do Not Disturb when you say it matters, and it respects your quiet hours. Then it nags until you mark it done.</p>
<p class="body-copy">The app works offline, with no sign-up or login. Do Cloud is optional, for people who connect an assistant.</p>
</div>
</div>
</section>
<section id="how" class="wrap section" aria-labelledby="how-h">
<h2 id="how-h" class="display h-section">How things get into Do</h2>
<div class="cards">
${pillars.map((p) => html`<div class="pillar"><span class="chip ${p.cls}">${p.chip}</span><h3>${p.title}</h3><p>${p.body}</p>${p.link ? html`<p><a href="${p.link.href}">${p.link.text}</a></p>` : ''}</div>`)}
</div>
</section>
<section id="price" class="price dark" aria-labelledby="price-h">
<div class="wrap section">
<div class="price-copy">
<h2 id="price-h" class="display h-section" data-pricing-line>Free to download. Stuff You Should Do is always free.</h2>
<p data-pricing-note>Do Unlimited is an optional subscription.</p>
</div>
${storeBadges()}
</div>
</section>
</main>`;
  return layout({
    path: '/',
    title: "Do. It won't let you forget.",
    description: 'Your head is holding fifty things at once. Do is the reminder app that keeps nagging until you mark it done. Start with the stuff most people forget.',
    body,
    current: 'home',
    footerKind: 'home',
    scripts: SITE.youtubeId ? ['site.js', 'strip.js', 'video.js'] : ['site.js', 'strip.js'],
    jsonLd: [{
      '@context': 'https://schema.org',
      '@type': 'WebSite',
      name: 'Do',
      url: url('/'),
      publisher: { '@type': 'Organization', name: SITE.publisher },
      potentialAction: {
        '@type': 'SearchAction',
        target: { '@type': 'EntryPoint', urlTemplate: url(GUIDE_PATH) + '?q={search_term_string}' },
        'query-input': 'required name=search_term_string',
      },
    }],
  });
}

/* ---------- Guide index ---------- */

function areaExamples(area) {
  const names = area.topics.filter((x) => x.topic.category === area.id).slice(0, 3).map((x) => x.topic.name);
  return names.map((n, i) => (i === 0 ? n : lowerFirst(n))).join(', ');
}

export function guidePage(model) {
  const body = html`<main id="main" class="wrap page">
<div class="intro">
<p class="eyebrow eyebrow-amber">${sysdName()}</p>
<h1 class="display h-guide">The things people forget, and how often to do them</h1>
<p class="lede">Jobs for your home, car, health, money, kids, pets and digital life, with more added as we check them. Each one comes with a sensible default for how often, and you choose what suits you. Pick what applies and Do will remind you.</p>
</div>
<form class="search-row" role="search" action="${GUIDE_PATH}" method="get" data-search-form>
<div class="search">
${SEARCH_ICON}
<label for="q" class="sr-only">Search the guide</label>
<input id="q" name="q" type="search" autocomplete="off" placeholder="Search, for example gutters or registration" data-search>
</div>
<button type="submit" class="btn btn-outline btn-lg" data-search-button>Search</button>
</form>
<div class="stack gap-8" data-results hidden>
<p class="small" data-result-line role="status"></p>
<ul class="results" data-result-list></ul>
</div>
<section class="build-cta" aria-labelledby="build-h" data-build-cta>
<div class="build-cta-text">
<h2 id="build-h" class="h-sub">Not sure where to start?</h2>
<p class="body-copy">Tell us what you look after and we'll suggest the things people forget.</p>
</div>
<a class="btn btn-accent btn-lg" href="/my-list/" data-build-list>Build my list in 30 seconds</a>
</section>
<section class="stack gap-16" aria-labelledby="areas">
<h2 id="areas" class="h-sub">Browse by what you look after</h2>
<div class="cards">
${model.areas.map((a) => html`<a class="card" href="${a.path}"><span class="card-title">${a.name}</span><span class="card-meta">${areaExamples(a)}</span><span class="card-count">${a.jobCount} ${a.jobCount === 1 ? 'job' : 'jobs'}</span></a>`)}
</div>
</section>
</main>`;
  return layout({
    path: GUIDE_PATH,
    title: 'Stuff You Should Do: the things people forget, and how often to do them',
    description: 'A free guide to looking after your home, car, health, money, kids, pets and digital life: what to do and how often, with sources.',
    body,
    current: 'guide-index',
    jsonLd: [breadcrumbLd([GUIDE_CRUMB]), {
      '@context': 'https://schema.org',
      '@type': 'CollectionPage',
      name: 'Stuff You Should Do',
      url: url(GUIDE_PATH),
      hasPart: model.areas.map((a) => ({ '@type': 'WebPage', name: a.h1, url: url(a.path) })),
    }],
  });
}

/* ---------- Area page ---------- */

/** "Test the smoke alarms every month. A working alarm gives you early warning of a fire." */
/** The first sentence of the lead job's why: no frequency in picker chrome (Spec 11b section D). */
function topicLead(item) {
  return sentences(item.why)[0] || '';
}

export function areaPage(model, area) {
  const trail = [GUIDE_CRUMB, { name: area.name, path: area.path }];
  const body = html`<main id="main" class="wrap page page-tight">
${crumbs(trail)}
<div class="intro">
<h1 class="display h-page">${area.h1}</h1>
<p class="body-copy">${area.intro} Tick the jobs you want on your list.</p>
</div>
<ul class="topic-rows">
${area.topics.map(({ topic, items }) => {
    if (items.length === 1) return tickRow(items[0], area.id, items[0].title, { why: topic.path });
    const listId = 'jobs-' + topic.id;
    return html`<li class="topic-row">
<button type="button" class="pick-topic-toggle" aria-expanded="false" aria-controls="${listId}" data-topic-toggle><span class="pick-topic-name">${topic.name}</span><span class="pick-topic-count" data-topic-count="${items.map((i) => i.id).join(' ')}">0 of ${items.length} ticked</span>${CHEVRON}</button>
<ul class="pick-more topic-jobs" id="${listId}" hidden>
${items.map((i) => tickRow(i, area.id, i.title, { why: topic.path + (topic.items.length > 1 ? '#' + i.id : '') }))}
<li class="topic-tools">${selectAll(items, topic.name, listId)}</li>
</ul>
</li>`;
  })}
</ul>
<div class="list-bar list-bar-sticky"><span data-list-phrase>0 jobs on your list</span><a class="btn btn-dark" href="/my-list/">Review my list</a></div>
</main>`;
  return layout({
    path: area.path,
    title: area.h1,
    description: clip(area.intro + ' A free guide from Do, the reminder app that nags until it is done.'),
    body,
    current: 'guide',
    jsonLd: [breadcrumbLd(trail), {
      '@context': 'https://schema.org',
      '@type': 'ItemList',
      name: area.h1,
      itemListElement: area.topics.map(({ topic }, i) => ({ '@type': 'ListItem', position: i + 1, name: topic.name, url: url(topic.path) })),
    }],
  });
}

/* ---------- Topic page ---------- */

function answerNote(item) {
  const parts = [];
  if (item.health) parts.push("This is a reminder, not medical advice: ask your doctor or health professional what's right for you.");
  else if (item.oneOff) parts.push("It doesn't repeat. Do asks for the date when you add it, then reminds you " + oneOffPhrase(item) + '.');
  else if (item.needsDate) parts.push('Go by your own due date, which is different for everyone.');
  else if (item.repeatFrom === 'COMPLETION') parts.push('Counted from the last time you did it.');
  return parts.join(' ');
}

/** "In Do you can choose every month, every 3 months or every year." */
function choicesLine(item, model) {
  if (!item.choices || item.choices.length < 2) return '';
  return 'In Do you can choose ' + choicesPhrase(item, model.frequencies) + '.';
}

/**
 * Sources (Spec 17): a few example links for the topic, US first, then the line saying advice
 * varies by place. No per-place rule notes.
 */
function sourcesSection(topic) {
  return html`<section class="prose" aria-labelledby="sources-h" data-sources>
<h2 class="h2" id="sources-h">Sources</h2>
${topic.sources.length ? html`<ul class="sources">
${topic.sources.map((src) => html`<li><a href="${src.url}" rel="noopener noreferrer">${src.label}</a></li>`)}
</ul>` : ''}
${topic.sourcesNote ? html`<p class="small" data-sources-note>${topic.sourcesNote}</p>` : ''}
<p class="small">${topic.sourcesChecked ? html`<span data-sources-checked>Last checked <time datetime="${topic.sourcesChecked}">${usDate(topic.sourcesChecked)}</time>.</span> ` : ''}<a href="/suggest/?kind=fix&amp;topic=${topic.id}">Spot something wrong? Tell us.</a></p>
</section>`;
}

function relatedSection(topic, heading) {
  if (!topic.related.length) return '';
  return html`<section class="prose gap-12" aria-labelledby="related-h">
<h2 class="h2" id="related-h">${heading}</h2>
<div class="cards cards-sm">
${topic.related.map((t) => html`<a class="card card-sm" href="${t.path}"><span class="card-title">${t.items.length > 1 ? t.name : t.lead.title}</span><span class="card-meta">${howText(t.lead)}</span></a>`)}
</div>
</section>`;
}

function safetyBlock(item, { heading = true } = {}) {
  const { safety } = splitWhy(item.why);
  if (!safety.length) return '';
  return html`${heading ? html`<p class="safe-title">Doing it safely</p>` : ''}<ul class="safety">${safety.map((s) => html`<li>${s}</li>`)}</ul>`;
}

function faqLd(topic) {
  return {
    '@context': 'https://schema.org',
    '@type': 'FAQPage',
    mainEntity: topic.items.map((i) => ({
      '@type': 'Question',
      name: questionForItem(i),
      // The same words as the page: the default frequency, then the whole why.
      acceptedAnswer: { '@type': 'Answer', text: howText(i) + '. ' + i.why },
    })),
  };
}

export function topicPage(model, topic) {
  const multi = topic.items.length > 1;
  const area = topic.area;
  const trail = [GUIDE_CRUMB, { name: area.name, path: area.path }, { name: topic.name, path: topic.path }];
  const lead = topic.lead;
  let main;
  let title;
  let description;
  let aside;

  if (!multi) {
    const { reason, safety } = splitWhy(lead.why);
    title = questionForItem(lead);
    description = howText(lead) + '. ' + reason;
    main = html`<h1 class="display h-page" id="${lead.id}">${title}</h1>
<div class="answer">
<p class="answer-label">SHORT ANSWER</p>
<p class="answer-big" data-how="${lead.id}">${howText(lead)}</p>
${choicesLine(lead, model) ? html`<p class="answer-note" data-choices="${lead.id}">${choicesLine(lead, model)}</p>` : ''}
${answerNote(lead) ? html`<p class="answer-note">${answerNote(lead)}</p>` : ''}
</div>
<section class="prose" aria-labelledby="why-h">
<h2 class="h2" id="why-h">Why it matters</h2>
<p class="body-copy">${reason}</p>
</section>
${safety.length ? html`<section class="prose" aria-labelledby="safe-h">
<h2 class="h2" id="safe-h">Doing it safely</h2>
${safetyBlock(lead, { heading: false })}
<p class="small">General guidance only. Follow your local safety advice.</p>
</section>` : ''}
${sourcesSection(topic)}
${relatedSection(topic, 'People who do this also')}`;
    aside = html`<aside class="aside dark" aria-label="Add to your reminders">
<p class="kicker">NEVER FORGET IT</p>
${lead.oneOff
    ? html`<p class="pitch">Do will remind you ${oneOffPhrase(lead)}.</p>`
    : html`<p class="pitch">Do will nag you <span data-nag-interval="${lead.id}">${intervalPhrase(lead.interval)}</span> until it's done.</p>`}
<ul class="jobs jobs-aside">${tickRow(lead, 'aside', 'Add to my list')}</ul>
<a class="btn btn-on-dark" href="/my-list/"><span>See my list (<span data-list-count>0</span>)</span></a>
<p class="tiny">Your list stays in this browser until you send it to Do. No account needed.</p>
</aside>`;
  } else {
    title = topic.name + ': what to do and how often';
    description = topic.name + ': ' + joinAnd(topic.items.map((i) => lowerFirst(i.title) + ' ' + lowerFirst(howText(i)))) + '. ' + sentences(lead.why)[0];
    main = html`<h1 class="display h-page">${topic.name}: what to do and how often</h1>
<div class="answer">
<p class="answer-label">SHORT ANSWER</p>
<ul class="answer-list">${topic.items.map((i) => html`<li>${i.title} ${lowerFirst(howText(i))}</li>`)}</ul>
${topic.health ? html`<p class="answer-note">${answerNote(lead)}</p>` : ''}
</div>
${topic.items.map((i) => html`<section class="jobcard" id="${i.id}" aria-labelledby="h-${i.id}">
<div class="jobcard-head">
<div><p class="job-q">${questionForItem(i)}</p><h2 id="h-${i.id}">${i.title}</h2><span class="how" data-how="${i.id}">${howText(i)}</span></div>
</div>
<ul class="jobs jobs-card">${tickRow(i, 'card', 'Add to my list')}</ul>
<p class="body-copy">${splitWhy(i.why).reason}</p>
${choicesLine(i, model) ? html`<p class="small" data-choices="${i.id}">${choicesLine(i, model)}</p>` : ''}
${safetyBlock(i)}
</section>`)}
${sourcesSection(topic)}
${relatedSection(topic, 'People who look after ' + lowerFirst(topic.name) + ' also')}`;
    aside = html`<aside class="aside dark" aria-label="Add to your reminders">
<p class="kicker">NEVER FORGET THEM</p>
<p class="pitch">Do nags you about each one until it's done.</p>
<ul class="jobs jobs-aside">${topic.items.map((i) => tickRow(i, 'aside', i.title, { slider: false }))}</ul>
<div class="topic-tools">${selectAll(topic.items, topic.name)}</div>
<a class="btn btn-on-dark" href="/my-list/"><span>See my list (<span data-list-count>0</span>)</span></a>
<p class="tiny">Your list stays in this browser until you send it to Do. No account needed.</p>
</aside>`;
  }

  const body = html`<main id="main" class="wrap page page-tight">
${crumbs(trail)}
<div class="topic-layout">
<article class="topic-main">
${main}
</article>
${aside}
</div>
</main>`;
  return layout({
    path: topic.path,
    title,
    description: clip(description),
    body,
    ogType: 'article',
    current: 'guide',
    jsonLd: [breadcrumbLd(trail), faqLd(topic)],
  });
}

/* ---------- Build my list ---------- */

export function myListPage(model) {
  const body = html`<main id="main" class="wrap wrap-narrow page gap-24" data-mylist>
<nav aria-label="Steps">
<ol class="steps">
<li><button type="button" class="step-pill" data-step-link="areas" disabled>1. What you look after</button></li>
<li><button type="button" class="step-pill" data-step-link="picks" disabled>2. Your suggestions</button></li>
<li><button type="button" class="step-pill" data-step-link="send" disabled>3. Send to Do</button></li>
</ol>
</nav>
<noscript><p class="notice">Building a list needs JavaScript. You can still <a href="${GUIDE_PATH}">browse the guide</a>.</p></noscript>
<section class="stack gap-20" data-step="areas" aria-labelledby="areas-h">
<h1 id="areas-h" class="display h-flow" tabindex="-1">What do you look after?</h1>
<p class="body-copy">Pick all that apply. This stays in your browser.</p>
<div class="area-grid">
${model.areas.map((a) => html`<button type="button" class="area-btn" data-area="${a.id}" aria-pressed="false">${a.name}</button>`)}
</div>
<p class="notice" data-areas-error hidden role="alert">Pick at least one thing you look after.</p>
<div class="row">
<button type="button" class="btn btn-dark btn-lg" data-go="picks">Show my suggestions</button>
</div>
</section>
<section class="stack gap-16" data-step="picks" aria-labelledby="picks-h" hidden>
<h1 id="picks-h" class="display h-flow" tabindex="-1">Things that are easy to forget</h1>
<p class="body-copy">Tick what you want on your list, then choose how often for each one.</p>
<ul class="picks" data-picks></ul>
<div class="row">
<button type="button" class="btn btn-outline btn-lg" data-go="areas">Back</button>
<button type="button" class="btn btn-dark btn-lg" data-go="send"><span>See my list (<span data-list-count>0</span>)</span></button>
</div>
</section>
<section class="stack gap-20" data-step="send" aria-labelledby="send-h" hidden>
<h1 id="send-h" class="display h-flow" tabindex="-1" data-send-title>Your list</h1>
<p class="body-copy" data-empty hidden>Your list is empty. Pick what you look after and we'll suggest the things people forget, or add jobs from <a href="${GUIDE_PATH}">the guide</a>.</p>
<p class="body-copy" data-choose-hint hidden>Each job starts at a sensible default. Change how often to suit you.</p>
<ul class="chosen chosen-choices" data-chosen></ul>
<p class="notice notice-error" data-too-long hidden role="alert"></p>
<div class="send dark" data-send-box>
<h2>Send it to Do</h2>
<p>Install Do, then open your list in it. On Android, installing from this button brings the list with it. You confirm each item before anything is added.</p>
<div class="row gap-10">
${storeBadges({ attrs: ' data-play-link' })}
<a class="btn btn-on-dark btn-lg" href="#" data-app-link>Already have Do? Open it</a>
</div>
<div class="qr-row">
<div class="qr" data-qr></div>
<p>On a computer? Point your phone's camera at this code to open the list on your phone.</p>
</div>
<div class="code-row">
<span>Or type this code in Do:</span>
<span class="code" data-code></span>
<button type="button" class="btn btn-on-dark" data-copy="code">Copy code</button>
</div>
<div class="share-row">
<button type="button" class="btn btn-on-dark" data-share>${SHARE_ICON}<span>Share</span></button>
<p class="tiny">Or send this link: <a class="link-on-dark" href="#" data-web-link></a></p>
</div>
<p class="tiny" data-copied role="status"></p>
</div>
<div class="row">
<button type="button" class="btn btn-outline" data-go="picks">Change my list</button>
<button type="button" class="btn btn-outline" data-clear>Clear my list</button>
</div>
</section>
</main>`;
  return layout({
    path: '/my-list/',
    title: 'Build your Stuff You Should Do list',
    description: 'Pick what you look after and get a list of the things people forget, then send it to Do with one tap or a short code. Your list stays in your browser.',
    body,
    current: 'my-list',
    scripts: ['site.js', 'mylist.js'],
  });
}

/* ---------- List landing (/l/<code>) ---------- */

export function landingPage() {
  const body = html`<main id="main" class="wrap wrap-narrow page gap-24" data-landing>
<noscript><p class="notice">Opening a list needs JavaScript. You can still <a href="${GUIDE_PATH}">browse the guide</a>.</p></noscript>
<section class="stack gap-16" data-landing-list hidden aria-labelledby="landing-h">
<p class="eyebrow eyebrow-amber">A list from ${sysdName()}</p>
<h1 id="landing-h" class="display h-flow" data-landing-title>A list for Do</h1>
<p class="body-copy" data-landing-meta></p>
<p class="notice" data-newer hidden>Some items need a newer version of Do.</p>
<ul class="chosen" data-landing-items></ul>
<div class="send dark">
<h2>Send it to Do</h2>
<p>Install Do, then open your list in it. On Android, installing from this button brings the list with it. You confirm each item before anything is added.</p>
<div class="row gap-10">
${storeBadges({ attrs: ' data-play-link' })}
<a class="btn btn-on-dark btn-lg" href="#" data-app-link>Already have Do? Open it</a>
</div>
<div class="qr-row">
<div class="qr" data-qr></div>
<p>On a computer? Point your phone's camera at this code to open the list on your phone.</p>
</div>
<div class="code-row">
<span>Or type this code in Do:</span>
<span class="code" data-code></span>
<button type="button" class="btn btn-on-dark" data-copy="code">Copy code</button>
</div>
<div class="share-row">
<button type="button" class="btn btn-on-dark" data-share>${SHARE_ICON}<span>Share</span></button>
</div>
<p class="tiny" data-copied role="status"></p>
</div>
<div class="row"><button type="button" class="btn btn-outline" data-edit-list>Change this list on this device</button></div>
</section>
<section class="stack gap-16" data-landing-form aria-labelledby="enter-h">
<h1 id="enter-h" class="display h-flow" data-form-title>Open a list</h1>
<p class="notice notice-error" data-bad-code hidden role="alert"></p>
<p class="body-copy">Type a code from Do or from this website, for example DO-082G-21BD.</p>
<form class="code-form" action="/l/" method="get" data-code-form>
<label>Code <input class="text-input" name="c" autocomplete="off" autocapitalize="characters" spellcheck="false" data-code-input></label>
<button type="submit" class="btn btn-dark btn-lg">Open list</button>
</form>
</section>
</main>`;
  return layout({
    path: '/l/',
    title: 'A list for Do',
    description: 'Open a Stuff You Should Do list and send it to the Do app.',
    body,
    scripts: ['site.js', 'landing.js'],
    noindex: true,
  });
}

/* ---------- Suggest ---------- */

/**
 * Suggestions go by email: there is no server. site.js opens the visitor's email app with the
 * suggestion filled in (a mailto: link), and "Copy my suggestion" copies the same text. The
 * address is shown as text too, so it works without either.
 */
export function suggestPage(model) {
  const email = SITE.contactEmail;
  const topicIds = model.topics.map((t) => t.id).join(' ');
  const mailto = 'mailto:' + email + '?subject=' + encodeURIComponent('Suggestion for Stuff You Should Do');
  const body = html`<main id="main" class="wrap wrap-form page gap-24" data-suggest data-email="${email}" data-topics="${topicIds}">
<div class="stack gap-24" data-suggest-edit>
<div class="stack gap-10">
<h1 class="display h-flow">Suggest something</h1>
<p class="body-copy">Something people forget that isn't here, or something we've got wrong? Tell us. Every suggestion is checked against a reliable source before it's added, so it can take a little while.</p>
<p class="body-copy">Suggestions come to us by email. Fill this in and we'll open your email app with it ready to send, or email us yourself at <a href="${mailto}" data-mailto>${email}</a>.</p>
</div>
<form class="form-card" data-suggest-form novalidate>
<fieldset class="kinds">
<legend>This is</legend>
<div class="radio-pills">
<label><input type="radio" name="kind" value="new" checked><span>Something new</span></label>
<label><input type="radio" name="kind" value="fix"><span>A correction</span></label>
</div>
</fieldset>
<label>What should people remember to do?
<input class="text-input" name="what" placeholder="For example: flush the water heater" required maxlength="${SUGGEST_LIMITS.what}">
</label>
<label>How often, if you know
<input class="text-input" name="often" placeholder="For example: every 2 years" maxlength="${SUGGEST_LIMITS.often}">
</label>
<label>Where did you hear that? (a link helps)
<input class="text-input" name="source" type="url" inputmode="url" placeholder="https://" maxlength="${SUGGEST_LIMITS.source}">
</label>
<label>Your first name, if you'd like a thank-you on the page
<input class="text-input" name="name" placeholder="Optional" autocomplete="given-name" maxlength="${SUGGEST_LIMITS.name}">
</label>
<p class="notice notice-error" data-suggest-error hidden role="alert">Tell us what people should remember to do.</p>
<div class="row gap-10">
<button type="submit" class="btn btn-dark btn-lg">Email my suggestion</button>
<button type="button" class="btn btn-outline btn-lg" data-suggest-copy>Copy my suggestion</button>
</div>
<p class="tiny" data-suggest-status role="status"></p>
<p class="tiny">Your email goes only to us. We don't publish what you send; only the job itself, if we add it, appears in the guide.</p>
</form>
</div>
<div class="form-card" data-suggest-done hidden>
<h1 class="display h-flow" tabindex="-1" data-done-title>Almost there</h1>
<p class="body-copy" data-sent-note>Your email app should now be open with your suggestion in it. Press send there and it comes to us. If it didn't open, copy your suggestion and email it to <a href="${mailto}" data-mailto>${email}</a>.</p>
<p class="body-copy" data-too-long hidden>Your suggestion is too long to open in an email app. Copy it, then paste it into an email to ${email}.</p>
<div class="row gap-10">
<button type="button" class="btn btn-outline" data-suggest-copy>Copy my suggestion</button>
<button type="button" class="btn btn-outline" data-suggest-again>Suggest another</button>
<a class="btn btn-dark" href="${GUIDE_PATH}">Back to the guide</a>
</div>
<p class="tiny" data-suggest-status role="status"></p>
</div>
</main>`;
  return layout({
    path: '/suggest/',
    title: 'Suggest something for Stuff You Should Do',
    description: "Something people forget that isn't in Stuff You Should Do, or something we've got wrong? Tell us by email.",
    body,
  });
}

/* ---------- Privacy and terms (drafts for Tim's review) ---------- */

// Privacy and terms were approved by Tim on 5 Dec 2026. Change LEGAL_UPDATED whenever privacy or terms change.
const LEGAL_UPDATED = '2026-12-05';
const lastUpdated = () => html`<p class="small">Last updated: <time datetime="${LEGAL_UPDATED}">${usDate(LEGAL_UPDATED)}</time></p>`;

export function privacyPage() {
  const email = SITE.contactEmail;
  const body = html`<main id="main" class="wrap wrap-form page legal">
<h1 class="display h-flow">Privacy</h1>
<p>Do is a reminder app for Android and iPhone, made by ${SITE.publisher}. This page explains what this website and the Do app do with your information. In short: no sign-up or login, no ads, no analytics, and your reminders stay on your phone unless you connect an AI assistant through Do Cloud.</p>

<h2 id="website">This website</h2>
<ul>
<li><strong>No account, no cookies, no analytics.</strong> The site has no sign-in, sets no cookies and uses no analytics, ads or tracking. Fonts and scripts are served from this site, so your browser doesn't contact anyone else while you use it.</li>
<li><strong>Your list stays in your browser.</strong> The jobs you pick, the things you look after and how often you choose for each job are kept in your browser's local storage on this device. They are not sent to us. "Clear my list" removes them, and so does clearing this site's data in your browser.</li>
<li><strong>List codes and links.</strong> A list code (like DO-082G-21BD) or a list link holds only item numbers from the guide, the areas you picked and any "how often" you changed. It has no name, email, dates or anything you typed. Anyone you share a code or link with can see that list.</li>
<li><strong>Your location.</strong> The site never asks or works out where you live.</li>
<li><strong>Server logs.</strong> The site is hosted by Vercel. Like any web host, Vercel's servers record standard request details, such as your IP address, the page asked for, the time and your browser type, to deliver the site and keep it secure. We don't use these logs to identify you.</li>
${SITE.youtubeId ? html`<li><strong>The video.</strong> The video on the home page is hosted by YouTube. Nothing loads from YouTube until you press play. Then it plays in YouTube's privacy-enhanced mode, and YouTube's privacy policy applies.</li>
` : ''}<li><strong>iPhone heads-up.</strong> If you send us an email from the "Do for iPhone" page, we use your address only to tell you once when Do is in the App Store, then delete it.</li>
${SITE.countIphoneVisits ? html`<li><strong>Counting iPhone interest.</strong> We count visits to the "Do for iPhone" page with Vercel Web Analytics, which sets no cookies and doesn't identify you. Nothing else on the site is counted.</li>
` : ''}<li><strong>Suggestions.</strong> The suggestion page opens your own email app. If you send it, we receive your email address and what you wrote, and use them only to look at your suggestion and reply if needed.</li>
<li><strong>Links to other sites.</strong> Topic pages link to outside sources, such as government and safety organizations. Their own privacy policies apply once you follow a link.</li>
</ul>

<h2 id="app">The Do app</h2>
<ul>
<li><strong>Your reminders stay on your phone.</strong> The Do app has no sign-up or login. Your reminders, settings and history are stored on your phone and are not sent to us, apart from the optional Do Cloud features below.</li>
<li><strong>Backups.</strong> Android's own backup can include Do's data in your Google account backup, if you have backup turned on in your phone's settings; Google handles that backup. You can also export or back up your reminders to a file or folder you choose. Those copies are yours, and we can't see them.</li>
<li><strong>Payments.</strong> Do Unlimited is a subscription sold through Google Play. Google Play handles the payment, and we never see your card or payment details. The app checks with Google Play whether your subscription is active. So that a purchase belongs to this installation of Do, Google Play receives a one-way hash of Do's anonymous device ID (see Do Cloud below), which can't be turned back into the ID.</li>
<li><strong>Saying a reminder.</strong> The microphone button uses your phone's own speech recognition app, which may be provided by Google or your phone maker under their terms. The Do app only receives the text it hears.</li>
<li><strong>Opening a list from this site.</strong> If you install Do from a list link, Google Play passes the list code to Do so your list is waiting when you open it. You confirm each item before anything is added.</li>
<li><strong>No ads or analytics</strong> in the app either.</li>
</ul>

<h2 id="cloud">Do Cloud (optional, for AI assistants)</h2>
<p>Do Cloud is a small service that lets an AI assistant you connect (such as ChatGPT or Claude) add and complete reminders in Do. You don't need it to use Do. It is only used if you connect an assistant, or when you start a Do Unlimited purchase (even if you then cancel it), so the purchase can be checked with Google Play.</p>
<ul>
<li><strong>An anonymous device ID, not an account.</strong> Do Cloud knows your phone by a random ID. It never asks for your name, email or phone number.</li>
<li><strong>Push messages.</strong> To wake Do when an assistant sends something, Do Cloud uses Firebase Cloud Messaging (a Google service) and stores your phone's messaging token. The push itself carries nothing about your reminders.</li>
<li><strong>What passes through.</strong> Requests from a connected assistant (for example a reminder title and time) pass through Do Cloud to your phone. Do Cloud keeps a copy of the reminders each assistant created, so that assistant can list them and see when they are done. Reminder titles are never written to our server logs.</li>
<li><strong>What an assistant sees.</strong> A connected assistant sees what you ask it to do, plus the reminders it created and whether each is done. It never sees the rest of your list. What you tell the assistant, and what it gets back from Do, is handled by the assistant's own provider (such as OpenAI or Anthropic) under that provider's privacy policy, not ours.</li>
<li><strong>Purchases.</strong> When you start a Do Unlimited purchase, Do signs in to Do Cloud with its anonymous ID. The app sends the purchase's Google Play purchase token to Do Cloud, which checks it with Google Play. Do Cloud then keeps a record of whether your subscription is active and when it ends.</li>
<li><strong>Connecting an assistant.</strong> The pairing code you type into the assistant is stored only as a hash. Do Cloud also keeps the assistant's name and its access tokens (also stored as hashes) until you disconnect it.</li>
<li><strong>Where it is kept.</strong> Do Cloud's database and functions run on Google Cloud in Sydney, Australia (region australia-southeast1). Sign-in (the anonymous ID), push messages and the pages you see when connecting an assistant use Google's global Firebase services, so they are not limited to Australia.</li>
<li><strong>Request logs.</strong> Like any web service, Google Cloud keeps standard logs of requests to Do Cloud, such as the IP address, the time and the address asked for, to run the service and keep it secure. We don't use them to identify you.</li>
<li><strong>How long it is kept.</strong> Requests are deleted 7 days after they finish or expire. Activity records (such as "done" or "snoozed", without titles) are kept for 30 days. An assistant's copy of its reminders is kept while it is connected. If a phone hasn't checked in for 180 days, everything about it is deleted.</li>
<li><strong>Deleting it.</strong> Do Cloud deletes data automatically after the periods above. To remove it yourself: disconnecting an assistant in Do (Assistants screen) deletes its reminders, activity and requests straight away, and ends its access; a record that its access was revoked, with no reminder details, is kept for 30 days. Disconnect your assistants before you uninstall Do. After you uninstall, whatever is left is deleted once your phone hasn't checked in for 180 days.</li>
</ul>

<h2 id="children">Children</h2>
<!-- TIM: this line must match the target audience set in the Play Console (App content, Target audience and content). Change it if that setting changes. -->
<p>Do and this website are not directed at children under 13, and we don't knowingly collect information from them.</p>

<h2 id="changes">Changes</h2>
<p>If this policy changes, we'll update this page and the date below.</p>

<h2 id="contact">Contact</h2>
<p>Questions or requests about privacy: email <a href="mailto:${email}">${email}</a>.</p>
${lastUpdated()}
</main>`;
  return layout({ path: '/privacy/', title: 'Privacy: Do', description: 'How the Do website and app handle your information: no sign-up, no ads, no analytics, and your reminders stay on your phone unless you connect an AI assistant.', body });
}

// Terms approved by Tim on 5 Dec 2026; governing law Australia (Western Australia).

export function termsPage() {
  const email = SITE.contactEmail;
  const body = html`<main id="main" class="wrap wrap-form page legal">
<h1 class="display h-flow">Terms</h1>
<p>These terms cover this website and the Do app, made by ${SITE.publisher}. By using them you agree to these terms.</p>

<h2 id="guide">The guide is general information</h2>
<p>Stuff You Should Do is general information to help you remember things. It is not professional, legal, financial, medical or safety advice, and it may not fit your situation. Advice and rules vary by place: check your local rules, follow the instructions for your home, car and appliances, and ask a qualified professional where it matters. Call emergency services in an emergency.</p>

<h2 id="warranty">No warranty</h2>
<p>We work to keep the guide accurate and the app reliable, but they are provided "as is", without warranties of any kind. Reminders depend on your phone, its settings and its battery, so don't rely on Do alone for anything critical, such as medication or safety checks. To the extent the law allows, we are not liable for loss or damage from using the site or the app. Nothing here limits rights you have under consumer law that can't be excluded.</p>

<h2 id="subscription">The app and Do Unlimited</h2>
<p>Do Unlimited is a subscription billed by Google Play. Prices are shown in Google Play before you buy. It renews automatically until you cancel. Cancel any time in Google Play (Payments and subscriptions, then Subscriptions); you keep Unlimited until the end of the period you paid for. Refunds follow Google Play's refund policies.</p>

<h2 id="use">Using the site and the app</h2>
<p>Please don't misuse them, for example by trying to break, overload or get around their security. Outside links go to sites we don't control.</p>

<h2 id="law">Governing law</h2>
<p>These terms are governed by the law of Western Australia, Australia, and the courts of Western Australia can hear any dispute about them. This doesn't take away consumer rights you have under the law where you live.</p>

<h2 id="changes">Changes</h2>
<p>We may update these terms. If we do, we'll change this page and the date below.</p>

<h2 id="contact">Contact</h2>
<p>Email <a href="mailto:${email}">${email}</a>.</p>
${lastUpdated()}
</main>`;
  return layout({ path: '/terms/', title: 'Terms: Do', description: 'Terms for the Do website and app: general information, not professional advice; subscriptions are billed and cancelled in Google Play.', body });
}

/* ---------- iPhone coming soon ---------- */

/**
 * Where the "Do for iPhone" button goes while Do isn't in the App Store (Tim, 4 Dec 2026).
 * Visits here show how many people want Do on iPhone. With SITE.countIphoneVisits on (after
 * Tim turns on Vercel Web Analytics for the project) this page alone loads Vercel's
 * cookieless page-view counter from the site's own origin.
 */
export const IPHONE_MAIL_SUBJECT = 'Tell me when Do is on iPhone';

export function iphonePage() {
  const mailto = 'mailto:' + SITE.contactEmail + '?subject=' + encodeURIComponent(IPHONE_MAIL_SUBJECT)
    + '&body=' + encodeURIComponent('Please email me when Do is in the App Store.');
  const body = html`<main id="main" class="wrap wrap-form page gap-24 stack">
<div class="stack gap-10">
<h1 class="display h-flow">Do for iPhone is on its way</h1>
<p class="body-copy">Do isn't in the App Store yet. Thanks for wanting it: every visit to this page tells us how many people are waiting.</p>
</div>
<div class="stack gap-10">
<h2 class="h-sub">Want to know when it's out?</h2>
<p class="body-copy">Email us and we'll write back once, when Do is in the App Store.</p>
<div class="row"><a class="btn btn-dark btn-lg" href="${mailto}">Email me when it's out</a></div>
</div>
<div class="stack gap-10">
<h2 class="h-sub">In the meantime</h2>
<p class="body-copy">Have a look at <a href="${GUIDE_PATH}">the stuff people forget</a>. Or, if you have an Android phone, Do is on Google Play.</p>
<div class="store-badges"><a class="play-badge" href="${SITE.playUrl}"><img src="${ASSET_BASE}/badges/google-play-badge.png" alt="Get it on Google Play" width="155" height="60"></a></div>
</div>
</main>`;
  return layout({
    path: IPHONE_PATH,
    title: 'Do for iPhone: coming soon',
    description: 'Do is not in the App Store yet. Find out when it is.',
    body,
    noindex: true,
    scripts: SITE.countIphoneVisits ? ['site.js', 'vercel-insights'] : ['site.js'],
  });
}

export function notFoundPage() {
  const body = html`<main id="main" class="wrap wrap-form page">
<h1 class="display h-flow">That page isn't here</h1>
<p class="body-copy">It may have moved. Try <a href="${GUIDE_PATH}">Stuff You Should Do</a> or the <a href="/">home page</a>.</p>
</main>`;
  // Vercel serves 404.html at whatever path was missed, so it has no canonical URL.
  return layout({ path: '/404', title: 'Page not found: Do', description: 'That page could not be found.', body, noindex: true, canonicalUrl: false });
}

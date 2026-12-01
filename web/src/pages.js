// Page templates. Every page is plain HTML; site.js adds the list, search and region panel.

import { html, raw, jsonScript } from './html.js';
import { SITE } from './config.js';
import { GUIDE_PATH } from './catalogue.js';
import { REGIONS } from './lib/regions.js';
import {
  howText, rangeText, questionFor, phraseFor, joinAnd, splitWhy, lowerFirst, capitalise,
  intervalPhrase, sentences, addAllLabel,
} from './lib/text.js';

// Markers around local (place-specific) content, so tests can check the shared text alone.
const LOCAL = raw('<!--local-->');
const END_LOCAL = raw('<!--/local-->');

const SEARCH_ICON = raw('<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#4B5563" stroke-width="2" stroke-linecap="round" aria-hidden="true" focusable="false"><circle cx="11" cy="11" r="7"></circle><path d="M21 21l-4.3-4.3"></path></svg>');

export const url = (path) => SITE.origin + path;

/** Keeps meta descriptions to a length search results show. */
export function clip(text, max = 220) {
  return text.length > max ? text.slice(0, max - 3).replace(/\s+\S*$/, '') + '...' : text;
}

/* ---------- Shared pieces ---------- */

function header(current) {
  const isHome = current === 'home';
  return html`<a class="skip" href="#main">Skip to content</a>
<header class="site-header">
<nav class="wrap nav" aria-label="Main">
<a class="logo" href="/">Do<span class="sr-only">, home</span></a>
<div class="nav-links">
<a href="${GUIDE_PATH}"${current === 'guide-index' ? raw(' aria-current="page"') : current === 'guide' ? raw(' aria-current="true"') : ''}>Stuff You Should Do</a>
<a href="/#how">How Do works</a>
${isHome ? html`<a href="#price">Price</a>` : ''}
</div>
<div class="nav-actions">
${isHome ? html`<a class="btn btn-dark" href="#get">Get Do for Android</a>` : ''}
<a class="btn btn-outline" href="/my-list/"${current === 'my-list' ? raw(' aria-current="page"') : ''}>My list <span class="count" data-list-count>0</span><span class="sr-only"> items</span></a>
</div>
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
<span>General guidance only. Check the rules where you live and ask a professional where it matters.</span>
<a href="/suggest/">Suggest something</a>
<a href="/privacy/">Privacy</a>
<a href="/terms/">Terms</a>
</footer>`;
}

/** The Google Play badge slot. TIM: replace with Google's official badge artwork. */
export function playSlot({ href = SITE.playUrl, note = "(Google's badge goes here)", attrs = '' } = {}) {
  // When the real badge is in: <a ...><img src="/assets/google-play-badge.png" alt="Get it on Google Play" width="180" height="54"></a>
  return html`<a class="play-slot" href="${href}" data-placeholder="google-play-badge"${raw(attrs)}><span class="p1">Get it on Google Play</span><span class="p2">${note}</span></a>`;
}

export function layout({ path, title, description, body, current = null, footerKind = 'guide', scripts = ['site.js'], jsonLd = [], noindex = false, ogType = 'website' }) {
  const canonical = url(path);
  return `<!doctype html>
<html lang="en-AU">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
${html`<title>${title}</title>
<meta name="description" content="${description}">
<link rel="canonical" href="${canonical}">
${noindex ? raw('<meta name="robots" content="noindex">\n') : ''}<meta property="og:type" content="${ogType}">
<meta property="og:site_name" content="Do">
<meta property="og:locale" content="${SITE.locale}">
<meta property="og:title" content="${title}">
<meta property="og:description" content="${description}">
<meta property="og:url" content="${canonical}">
<meta name="twitter:card" content="summary">
<meta name="theme-color" content="#111827">
<link rel="icon" href="/favicon.svg" type="image/svg+xml">
<link rel="preload" href="/assets/fonts/inter-latin-400-normal.woff2" as="font" type="font/woff2" crossorigin>
<link rel="preload" href="/assets/fonts/space-grotesk-latin-700-normal.woff2" as="font" type="font/woff2" crossorigin>
<link rel="stylesheet" href="/assets/site.css">
${jsonLd.map((d) => html`<script type="application/ld+json">${jsonScript(d)}</script>\n`)}${scripts.map((s) => html`<script type="module" src="/assets/js/${s}"></script>\n`)}`}</head>
<body>
${header(current)}
${body}
${footer(footerKind)}
</body>
</html>
`;
}

function crumbs(trail) {
  return html`<nav class="crumbs" aria-label="Breadcrumb"><ol>${trail.map((c, i) =>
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

function regionOptions() {
  const groups = [...new Set(REGIONS.map((r) => r.group))];
  return groups.map((g) => html`<optgroup label="${g}">${REGIONS.filter((r) => r.group === g).map((r) =>
    html`<option value="${r.code}">${r.name}</option>`)}</optgroup>`);
}

/** A list toggle button; site.js keeps its state and words in step with the list. */
function addButton({ ids, style, name, extraClass = '' }) {
  const initial = {
    single: 'Add to my list',
    job: 'Add to my list',
    topic: ids.length === 1 ? 'Add to my list' : 'Add all ' + ids.length,
    all: addAllLabel(ids.length),
  }[style];
  return html`<button type="button" class="add ${extraClass}" data-add="${ids.join(' ')}" data-style="${style}" aria-pressed="false"><span data-text>${initial}</span><span class="sr-only">: ${name}</span></button>`;
}

const GUIDE_CRUMB = { name: 'Stuff You Should Do', path: GUIDE_PATH };

/* ---------- Home ---------- */

export function homePage(model) {
  const pillars = [
    { chip: 'You', cls: 'chip-grey', title: 'Type it the way you say it', body: '"Bins out every Thursday 7pm." Do works out the when, from the app, a widget, or anything you share to it.' },
    { chip: 'Stuff You Should Do', cls: 'chip-amber', title: 'Start with what people forget', body: 'Pick what you look after and Do suggests the rest: smoke alarms, gutters, car registration, the dentist.' },
    { chip: 'Your AI assistant', cls: 'chip-blue', title: 'Let your assistant set it', body: 'Connect ChatGPT, Claude or Gemini. They add reminders; Do makes sure you actually hear about them.' },
  ];
  // The most important jobs that apply everywhere, one per topic.
  const popular = model.topics.filter((t) => t.lead.regions.includes('*')).slice(0, 6);
  const body = html`<main id="main">
<section class="wrap hero">
<div class="hero-copy">
<p class="eyebrow">Reminders for Android</p>
<h1 class="display h-hero">Do. It won't let you forget.</h1>
<p class="lede">Do rings on time and keeps nagging until you mark it done. Add things yourself, let your AI assistant add them, or start with the stuff most people forget.</p>
<div id="get" class="row">
${playSlot()}
<a class="btn btn-outline btn-lg" href="${GUIDE_PATH}">Browse Stuff You Should Do</a>
</div>
<p class="small">Free for up to 5 active reminders at a time. iPhone coming later.</p>
</div>
<div class="hero-phone">
<div class="phone" role="img" aria-label="A Do nag on a phone lock screen: Pick up the prescription, nagging every 5 minutes until you mark it done.">
<div class="phone-screen" aria-hidden="true">
<span class="phone-time">2:35</span>
<div class="nag">
<div class="nag-top"><b>Do</b><span class="nag-n">Nag 2</span></div>
<span class="nag-title">Pick up the prescription</span>
<span class="nag-sub">Nagging every 5 min until you mark it done.</span>
<div class="nag-actions"><span class="nag-done">Done</span><span>+10 min</span><span>Later...</span></div>
</div>
</div>
</div>
</div>
</section>
<section id="how" class="band" aria-labelledby="how-h">
<div class="wrap section">
<h2 id="how-h" class="display h-section">Three ways things get into Do. One way they get done.</h2>
<div class="cards">
${pillars.map((p) => html`<div class="pillar"><span class="chip ${p.cls}">${p.chip}</span><h3>${p.title}</h3><p>${p.body}</p></div>`)}
</div>
<p class="body-copy maxw-760">Then Do does the part a calendar or an assistant can't: it rings on time, gets through Do Not Disturb when you say it matters, respects your quiet hours, and nags until you mark it done. It works offline and needs no account.</p>
</div>
</section>
<section class="wrap section" aria-labelledby="sysd-h">
<div class="section-head">
<div>
<p class="eyebrow eyebrow-amber">Stuff You Should Do</p>
<h2 id="sysd-h" class="display h-section">The things most people forget, and how often to do them</h2>
<p class="body-copy">A free guide to looking after your home, car, health, money and more, with local rules where we have them.</p>
</div>
<a class="btn btn-dark" href="${GUIDE_PATH}">See the whole guide</a>
</div>
<div class="cards">
${popular.map((t) => html`<a class="card" href="${t.items.length > 1 ? t.path + '#' + t.lead.id : t.path}"><span class="card-kicker">${t.area.short}</span><span class="card-title">${t.lead.title}</span><span class="card-meta">${t.items.length > 1 ? howText(t.lead) : rangeText(t.lead)}</span></a>`)}
</div>
</section>
<section id="price" class="price dark" aria-labelledby="price-h">
<div class="wrap section">
<div class="price-copy">
<h2 id="price-h" class="display h-section">5 active reminders free. Unlimited for A$3.99 your first year.</h2>
<p>Free means up to 5 reminders on the go at once; finished ones don't count. Unlimited is A$3.99 for the first year, then A$9.99 a year. No ads, ever. AI assistants are free for everyone. If you stop paying, your reminders keep nagging.</p>
</div>
${playSlot()}
</div>
</section>
</main>`;
  return layout({
    path: '/',
    title: "Do: reminders that won't let you forget",
    description: 'Do is an Android reminder app that rings on time and nags until you mark it done. Start with Stuff You Should Do: the things most people forget, and how often to do them.',
    body,
    current: 'home',
    footerKind: 'home',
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
<p class="eyebrow eyebrow-amber">Stuff You Should Do</p>
<h1 class="display h-guide">The things people forget, and how often to do them</h1>
<p class="lede">Jobs for your home, car, health, money, kids, pets and digital life, with more added as we check them. Local rules are shown where we have them for where you live. Pick what applies and Do will remind you.</p>
</div>
<div class="row">
<form class="search" role="search" action="${GUIDE_PATH}" method="get" data-search-form>
${SEARCH_ICON}
<label for="q" class="sr-only">Search the guide</label>
<input id="q" name="q" type="search" autocomplete="off" placeholder="Search, for example gutters or registration" data-search>
</form>
<a class="btn btn-accent btn-lg" href="/my-list/">Build my list in 30 seconds</a>
</div>
<div class="stack gap-8" data-results hidden>
<p class="small" data-result-line role="status"></p>
<ul class="results" data-result-list></ul>
</div>
<section class="stack gap-16" aria-labelledby="areas">
<h2 id="areas" class="h-sub">Browse by what you look after</h2>
<div class="cards">
${model.areas.map((a) => html`<a class="card" href="${a.path}"><span class="card-title">${a.name}</span><span class="card-meta">${areaExamples(a)}</span><span class="card-count">${a.jobCount} ${a.jobCount === 1 ? 'job' : 'jobs'}</span></a>`)}
</div>
</section>
<section class="seasonal" aria-labelledby="seasonal-h" data-seasonal hidden>
<h2 id="seasonal-h" data-seasonal-title>Coming up soon</h2>
<p data-seasonal-text></p>
<div data-seasonal-button></div>
</section>
</main>`;
  return layout({
    path: GUIDE_PATH,
    title: 'Stuff You Should Do: the things people forget, and how often to do them',
    description: 'A free guide to looking after your home, car, health, money, kids, pets and digital life: what to do, how often, and local rules where we have them.',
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
function topicLead(item) {
  return item.title + ' ' + lowerFirst(howText(item)) + '. ' + (sentences(item.why)[0] || '');
}

export function areaPage(model, area) {
  const trail = [GUIDE_CRUMB, { name: area.name, path: area.path }];
  const body = html`<main id="main" class="wrap page page-tight">
${crumbs(trail)}
<div class="intro">
<h1 class="display h-page">${area.h1}</h1>
<p class="body-copy">${area.intro} Add a whole topic, or just the jobs you want.</p>
</div>
<div class="list-bar"><span data-list-phrase>0 jobs on your list</span><a class="btn btn-dark" href="/my-list/">Review my list</a></div>
<ul class="topics">
${area.topics.map(({ topic, items }) => {
    const multi = items.length > 1;
    const lead = items[0];
    const varies = items.some((i) => i.rulesVary);
    const listId = 'jobs-' + topic.id;
    return html`<li class="topic">
<div class="topic-head">
<div class="topic-text">
<h2><a href="${topic.path}">${topic.name}</a></h2>
<p class="topic-lead">${topicLead(lead)}</p>
${multi || varies ? html`<div class="topic-tools">
${multi ? html`<button type="button" class="more" aria-expanded="false" aria-controls="${listId}" data-more="+${items.length - 1} more"><span data-text>+${items.length - 1} more</span><span class="sr-only"> in ${topic.name}</span></button>` : ''}
${varies ? html`<span class="tag-vary">Local rules vary</span>` : ''}
</div>` : ''}
</div>
${addButton({ ids: items.map((i) => i.id), style: 'topic', name: topic.name })}
</div>
${multi ? html`<ul class="jobs" id="${listId}" hidden>
${items.map((i) => html`<li class="job"><input type="checkbox" id="cb-${area.id}-${i.id}" data-item="${i.id}"><label for="cb-${area.id}-${i.id}"><span class="job-title">${i.title}</span><span class="job-how">${howText(i)}</span></label></li>`)}
</ul>` : ''}
</li>`;
  })}
</ul>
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
  else if (item.needsDate) parts.push('Go by your own due date, which is different for everyone.');
  else if (item.repeatFrom === 'COMPLETION') parts.push('Counted from the last time you did it.');
  if (item.rulesVary) parts.push('Rules can differ where you live.');
  return parts.join(' ');
}

/** The data the region panel needs, without editorial source notes. */
function panelData(items) {
  return items.map((i) => ({
    id: i.id, title: i.title, interval: i.interval, needsDate: i.needsDate, suggestedMonth: i.suggestedMonth,
    health: i.health, regions: i.regions, hiddenIn: i.hiddenIn, rulesVary: i.rulesVary,
    localRules: Object.fromEntries(Object.entries(i.localRules || {}).map(([k, r]) => [k, { interval: r.interval, why: r.why }])),
  }));
}

function localPanel(topic, multi) {
  return html`${LOCAL}<section class="local" aria-labelledby="where-h" data-local-panel>
<div class="local-top">
<h2 class="local-title" id="where-h">Where you live</h2>
<label>Showing<span class="sr-only"> rules for</span> <select data-region-select>${regionOptions()}</select></label>
</div>
<ul class="local-notes" data-local-notes aria-live="polite"><li>${multi ? 'Choose where you live to see the local rules we have for these jobs.' : 'Choose where you live to see any local rules for this job.'}</li></ul>
<p class="tiny" data-region-source>Worked out from your browser's location settings. Change it any time.</p>
</section>
<script type="application/json" id="topic-data">${jsonScript({ topic: topic.id, multi, items: panelData(topic.items) })}</script>${END_LOCAL}`;
}

/** Each place's source notes once, even when several jobs share them. */
function localSources(topic) {
  const seen = new Map();
  for (const i of topic.items) {
    for (const [code, r] of Object.entries(i.localRules || {})) {
      if (r.source && !seen.has(code + '|' + r.source)) seen.set(code + '|' + r.source, { code, source: r.source });
    }
  }
  return [...seen.values()];
}

function sourcesSection(topic) {
  const regionLabel = (code) => (code === 'AU' ? 'Australia' : REGIONS.find((r) => r.code === code)?.name || code);
  const health = topic.health;
  return html`<section class="prose" aria-labelledby="sources-h">
<h2 class="h2" id="sources-h">Sources</h2>
<ul class="sources">
${topic.items.map((i) => html`<li>${health ? '[Source to add' : '[Link to add'}: general guidance for "${i.title}"]</li>`)}
${LOCAL}${localSources(topic).map(({ code, source }) =>
    html`<li>${health ? '[Source to add' : '[Link to add'} for ${regionLabel(code)}: ${source}]</li>`)}${END_LOCAL}
</ul>
<p class="small">Last checked [DATE]. <a href="/suggest/?kind=fix&amp;topic=${topic.id}">Spot something wrong? Tell us.</a></p>
</section>`;
}

function relatedSection(topic, heading) {
  if (!topic.related.length) return '';
  return html`<section class="prose gap-12" aria-labelledby="related-h">
<h2 class="h2" id="related-h">${heading}</h2>
<div class="cards cards-sm">
${topic.related.map((t) => html`<a class="card card-sm" href="${t.path}"><span class="card-title">${t.items.length > 1 ? t.name : t.lead.title}</span><span class="card-meta">${t.items.length > 1 ? howText(t.lead) : rangeText(t.lead)}</span></a>`)}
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
      name: questionFor(i.title),
      acceptedAnswer: { '@type': 'Answer', text: rangeText(i) + '. ' + i.why },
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
    title = questionFor(lead.title);
    description = rangeText(lead) + '. ' + reason;
    main = html`<h1 class="display h-page" id="${lead.id}">${title}</h1>
<div class="answer">
<p class="answer-label">SHORT ANSWER</p>
<p class="answer-big">${rangeText(lead)}</p>
<p class="answer-note">${answerNote(lead)}</p>
</div>
${localPanel(topic, false)}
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
<p class="pitch">Do will nag you <span data-nag-interval>${intervalPhrase(lead.interval)}</span> until it's done.</p>
${addButton({ ids: [lead.id], style: 'single', name: lead.title, extraClass: 'add-big' })}
<a class="btn btn-on-dark" href="/my-list/"><span>See my list (<span data-list-count>0</span>)</span></a>
<p class="tiny">Your list stays in this browser until you send it to Do. No account needed.</p>
</aside>`;
  } else {
    title = 'How often should you ' + joinAnd(topic.items.map((i) => phraseFor(i.title))) + '?';
    description = topic.name + ': ' + joinAnd(topic.items.map((i) => lowerFirst(i.title) + ' ' + lowerFirst(rangeText(i)))) + '. ' + sentences(lead.why)[0];
    main = html`<h1 class="display h-page">${topic.name}: what to do and how often</h1>
<div class="answer">
<p class="answer-label">SHORT ANSWER</p>
<ul class="answer-list">${topic.items.map((i) => html`<li>${i.title} ${lowerFirst(rangeText(i))}</li>`)}</ul>
${topic.health ? html`<p class="answer-note">${answerNote(lead)}</p>` : ''}
</div>
${localPanel(topic, true)}
${topic.items.map((i) => html`<section class="jobcard" id="${i.id}" aria-labelledby="h-${i.id}">
<div class="jobcard-head">
<div><h2 id="h-${i.id}">${i.title}</h2><span class="how" data-how="${i.id}">${rangeText(i)}</span></div>
${addButton({ ids: [i.id], style: 'job', name: i.title })}
</div>
<p class="body-copy">${splitWhy(i.why).reason}</p>
${safetyBlock(i)}
</section>`)}
${sourcesSection(topic)}
${relatedSection(topic, 'People who look after ' + lowerFirst(topic.name) + ' also')}`;
    aside = html`<aside class="aside dark" aria-label="Add to your reminders">
<p class="kicker">NEVER FORGET THEM</p>
<p class="pitch">Do nags you about each one until it's done.</p>
${addButton({ ids: topic.items.map((i) => i.id), style: 'all', name: topic.name, extraClass: 'add-big' })}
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
<ol class="steps" aria-label="Steps">
<li data-step-label="areas">1. What you look after</li>
<li data-step-label="picks">2. Your suggestions</li>
<li data-step-label="send">3. Send to Do</li>
</ol>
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
${LOCAL}<label class="field">Where you live <select data-region-select>${regionOptions()}</select></label>${END_LOCAL}
</div>
</section>
<section class="stack gap-16" data-step="picks" aria-labelledby="picks-h" hidden>
<h1 id="picks-h" class="display h-flow" tabindex="-1">Here's what people like you forget</h1>
<p class="body-copy">Tick what you want on your list. <span data-picks-region></span></p>
<ul class="picks" data-picks></ul>
<div class="row">
<button type="button" class="btn btn-outline btn-lg" data-go="areas">Back</button>
<button type="button" class="btn btn-dark btn-lg" data-go="send"><span>See my list (<span data-list-count>0</span>)</span></button>
</div>
</section>
<section class="stack gap-20" data-step="send" aria-labelledby="send-h" hidden>
<h1 id="send-h" class="display h-flow" tabindex="-1" data-send-title>Your list</h1>
<p class="body-copy" data-empty hidden>Your list is empty. Pick what you look after and we'll suggest the things people forget, or add jobs from <a href="${GUIDE_PATH}">the guide</a>.</p>
<ul class="chosen" data-chosen></ul>
<div class="send dark" data-send-box>
<h2>Send it to Do</h2>
<p>Install Do and your list is waiting when you open it. You confirm each item before anything is added.</p>
<div class="row gap-10">
${playSlot({ note: '(badge goes here; links with your list)', attrs: ' data-play-link' })}
<a class="btn btn-on-dark btn-lg" href="#" data-app-link>Already have Do? Open it</a>
</div>
<div class="code-row">
<span>On another device? Type this code in Do:</span>
<span class="code" data-code></span>
<button type="button" class="btn btn-on-dark" data-copy="code">Copy code</button>
</div>
<p class="tiny">Or share this list as a link: <a class="link-on-dark" href="#" data-web-link></a> <button type="button" class="btn btn-on-dark btn-sm" data-copy="link">Copy link</button></p>
<p class="tiny" data-copied role="status"></p>
<p class="tiny">Do is free for up to 5 active reminders at a time, so it pre-ticks up to 5. Add the rest any time, or go Unlimited.</p>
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
<p class="eyebrow eyebrow-amber">A list from Stuff You Should Do</p>
<h1 id="landing-h" class="display h-flow" data-landing-title>A list for Do</h1>
<p class="body-copy" data-landing-meta></p>
<p class="notice" data-newer hidden>Some items need a newer version of Do.</p>
<ul class="chosen" data-landing-items></ul>
<div class="send dark">
<h2>Send it to Do</h2>
<p>Install Do and your list is waiting when you open it. You confirm each item before anything is added.</p>
<div class="row gap-10">
${playSlot({ note: '(badge goes here; links with this list)', attrs: ' data-play-link' })}
<a class="btn btn-on-dark btn-lg" href="#" data-app-link>Already have Do? Open it</a>
</div>
<div class="code-row">
<span>On another device? Type this code in Do:</span>
<span class="code" data-code></span>
</div>
</div>
<div class="row"><button type="button" class="btn btn-outline" data-edit-list>Change this list on this device</button></div>
</section>
<section class="stack gap-16" data-landing-form aria-labelledby="enter-h">
<h1 id="enter-h" class="display h-flow" data-form-title>Open a list</h1>
<p class="notice notice-error" data-bad-code hidden role="alert"></p>
<p class="body-copy">Type a code from Do or from this website, for example DO-0410-A1CT.</p>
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

export function suggestPage() {
  const body = html`<main id="main" class="wrap wrap-form page gap-24">
<div class="stack gap-24" data-suggest-edit>
<div class="stack gap-10">
<h1 class="display h-flow">Suggest something</h1>
<p class="body-copy">Something people forget that isn't here, or something we've got wrong? Tell us. Every suggestion is checked against a reliable source before it's added, so it can take a little while.</p>
</div>
<p class="placeholder-note"><strong>Not switched on yet.</strong> This form doesn't send anything yet: nothing you type leaves your browser. Sending will be added before launch.</p>
<form class="form-card" data-suggest-form novalidate>
<fieldset class="kinds">
<legend>This is</legend>
<div class="radio-pills">
<label><input type="radio" name="kind" value="new" checked><span>Something new</span></label>
<label><input type="radio" name="kind" value="fix"><span>A correction</span></label>
</div>
</fieldset>
<label>What should people remember to do?
<input class="text-input" name="what" placeholder="For example: flush the hot water system" required>
</label>
<label>How often, if you know
<input class="text-input" name="often" placeholder="For example: every 2 years">
</label>
<label>Where did you hear that? (a link helps)
<input class="text-input" name="source" type="url" inputmode="url" placeholder="https://">
</label>
<label>Your first name, if you'd like a thank-you on the page
<input class="text-input" name="name" placeholder="Optional" autocomplete="given-name">
</label>
<p class="notice notice-error" data-suggest-error hidden role="alert">Tell us what people should remember to do.</p>
<button type="submit" class="btn btn-dark btn-lg">Send suggestion</button>
<p class="tiny">We don't ask for your email and we don't publish what you send. Only the job itself, if we add it, appears on the site.</p>
</form>
</div>
<div class="form-card" data-suggest-done hidden>
<h1 class="display h-flow" tabindex="-1" data-done-title>Not sent yet</h1>
<p class="body-copy">Thanks. Sending suggestions isn't switched on yet, so nothing left your browser. Once it is, we'll check each one, and if it checks out, it'll appear in the guide and in the Do app.</p>
<div class="row gap-10">
<button type="button" class="btn btn-outline" data-suggest-again>Suggest another</button>
<a class="btn btn-dark" href="${GUIDE_PATH}">Back to the guide</a>
</div>
</div>
</main>`;
  return layout({
    path: '/suggest/',
    title: 'Suggest something for Stuff You Should Do',
    description: "Something people forget that isn't in Stuff You Should Do, or something we've got wrong? Tell us.",
    body,
  });
}

/* ---------- Privacy and terms placeholders ---------- */

export function privacyPage() {
  const body = html`<main id="main" class="wrap wrap-form page legal">
<h1 class="display h-flow">Privacy</h1>
<p class="placeholder-note"><strong>Placeholder for Tim to complete.</strong> This page is not the final privacy policy. The notes below describe what this website does today, to help write it.</p>
<h2>What this website does</h2>
<ul>
<li>Your list, the areas you pick and where you live are kept in your browser (local storage). They are never sent to us or anyone else.</li>
<li>A list code or link holds only item numbers, a region and the areas you picked. No names, dates or reminders.</li>
<li>No cookies, ads, trackers or analytics. Fonts are served from this site.</li>
<li>The suggestion form doesn't send anything yet.</li>
<li>[Hosting: the host's standard server logs, for example IP address and pages requested. Tim to confirm with Vercel's terms.]</li>
</ul>
<h2>The Do app</h2>
<p>[Tim to add: what the app stores, backups, Do Cloud, AI assistants, billing.]</p>
<h2 id="contact">Contact</h2>
<p>[Tim to add: contact email or form for Evans App Studio.]</p>
<p>[Last updated: DATE]</p>
</main>`;
  return layout({ path: '/privacy/', title: 'Privacy: Do', description: 'How the Do website and app handle your information.', body });
}

export function termsPage() {
  const body = html`<main id="main" class="wrap wrap-form page legal">
<h1 class="display h-flow">Terms</h1>
<p class="placeholder-note"><strong>Placeholder for Tim to complete.</strong> These are not the final terms of use.</p>
<h2>The guide</h2>
<p>Stuff You Should Do is general guidance only. It is not professional, legal, financial or medical advice. Check the rules where you live, and ask a licensed professional where it matters.</p>
<h2>The app</h2>
<p>[Tim to add: terms for the Do app, subscriptions and refunds.]</p>
<p>[Last updated: DATE]</p>
</main>`;
  return layout({ path: '/terms/', title: 'Terms: Do', description: 'Terms for the Do website and app.', body });
}

export function notFoundPage() {
  const body = html`<main id="main" class="wrap wrap-form page">
<h1 class="display h-flow">That page isn't here</h1>
<p class="body-copy">It may have moved. Try <a href="${GUIDE_PATH}">Stuff You Should Do</a> or the <a href="/">home page</a>.</p>
</main>`;
  return layout({ path: '/404', title: 'Page not found: Do', description: 'That page could not be found.', body, noindex: true });
}

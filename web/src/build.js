// Builds the static site into dist/ from the app's catalogue asset.
// Usage: node src/build.js [outDir]

import { mkdirSync, rmSync, writeFileSync, copyFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';
import { loadModel, GUIDE_PATH } from './catalogue.js';
import { SITE } from './config.js';
import { ASSET_BASE, fingerprintedFiles } from './assets.js';
import { homePage, guidePage, areaPage, topicPage, myListPage, landingPage, suggestPage, privacyPage, termsPage, notFoundPage, iphonePage, IPHONE_PATH } from './pages.js';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const WEB = path.resolve(HERE, '..');
const require = createRequire(import.meta.url);

/** Every page the site builds: { path, html, sitemap }. Exported for the tests. */
export function renderSite(model = loadModel()) {
  const pages = [
    { path: '/', html: homePage(model), sitemap: true },
    { path: GUIDE_PATH, html: guidePage(model), sitemap: true, kind: 'guide' },
    ...model.areas.map((a) => ({ path: a.path, html: areaPage(model, a), sitemap: true, kind: 'area', area: a })),
    ...model.topics.map((t) => ({ path: t.path, html: topicPage(model, t), sitemap: true, kind: t.items.length > 1 ? 'topic-multi' : 'topic-single', topic: t })),
    { path: '/my-list/', html: myListPage(model), sitemap: true, kind: 'my-list' },
    { path: '/l/', html: landingPage(model), sitemap: false, kind: 'landing' },
    { path: '/suggest/', html: suggestPage(model), sitemap: true },
    { path: '/privacy/', html: privacyPage(model), sitemap: true },
    { path: IPHONE_PATH, html: iphonePage(model), sitemap: false },
    { path: '/terms/', html: termsPage(model), sitemap: true },
  ];
  const seen = new Set();
  for (const p of pages) {
    if (seen.has(p.path)) throw new Error('Two pages at ' + p.path);
    seen.add(p.path);
  }
  return pages;
}

/** The data the list builder, search and landing page read in the browser. */
export function clientCatalogue(model) {
  return {
    catalogueVersion: model.catalogueVersion,
    // The shared frequency table, indexed as list codes carry it (docs/catalogue/frequencies.json).
    frequencies: model.frequencies,
    retired: model.ordinals.retired || [],
    ordinals: model.ordinals.ordinals,
    areas: model.areas.map((a) => ({
      id: a.id, name: a.name, short: a.short, path: a.path,
      topics: a.topics.map(({ topic, items }) => ({ id: topic.id, items: items.map((i) => i.id) })),
    })),
    topics: model.topics.map((t) => ({ id: t.id, name: t.name, category: t.category, path: t.path, lead: t.lead.id })),
    items: model.items.map((i) => ({
      id: i.id, ordinal: i.ordinal, title: i.title, category: i.category, areas: i.areas,
      topic: i.topic.id, topicName: i.topic.name, interval: i.interval, repeatFrom: i.repeatFrom,
      needsDate: i.needsDate, health: i.health, priority: i.priority, preTick: i.preTick, fileIndex: i.fileIndex,
      every: i.every, choices: i.choices, oneOff: !!i.oneOff, remindDaysBefore: i.oneOff ? i.remindDaysBefore : null, recommendNote: i.recommendNote || null, keywords: i.keywords,
      url: model.topicMap.get(i.topic.id).items.length > 1 ? model.topicMap.get(i.topic.id).path + '#' + i.id : model.topicMap.get(i.topic.id).path,
    })),
  };
}

function write(out, rel, content) {
  const file = path.join(out, rel);
  mkdirSync(path.dirname(file), { recursive: true });
  writeFileSync(file, content);
}


const FAVICON = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"><rect width="64" height="64" rx="14" fill="#111827"/><text x="32" y="43" text-anchor="middle" font-family="Arial, Helvetica, sans-serif" font-size="30" font-weight="700" fill="#FFFFFF">Do</text><circle cx="51" cy="15" r="6" fill="#C2391B"/></svg>
`;

export function build(out = path.join(WEB, 'dist')) {
  const model = loadModel();
  rmSync(out, { recursive: true, force: true });
  mkdirSync(out, { recursive: true });

  const pages = renderSite(model);
  for (const p of pages) write(out, path.join(p.path, 'index.html'), p.html);
  write(out, '404.html', notFoundPage(model));

  // Assets: CSS, browser scripts (with the shared lib), fonts, data.
  // The stylesheet and scripts go into the fingerprinted folder (src/assets.js).
  for (const [served, file] of fingerprintedFiles()) {
    const dest = path.join(out, ASSET_BASE, served);
    mkdirSync(path.dirname(dest), { recursive: true });
    copyFileSync(file, dest);
  }
  const fonts = mkdirp(out, 'assets/fonts');
  const inter = path.dirname(require.resolve('@fontsource/inter/package.json'));
  const grotesk = path.dirname(require.resolve('@fontsource/space-grotesk/package.json'));
  for (const w of [400, 500, 600]) copyFileSync(path.join(inter, 'files', `inter-latin-${w}-normal.woff2`), path.join(fonts, `inter-latin-${w}-normal.woff2`));
  for (const w of [500, 700]) copyFileSync(path.join(grotesk, 'files', `space-grotesk-latin-${w}-normal.woff2`), path.join(fonts, `space-grotesk-latin-${w}-normal.woff2`));
  copyFileSync(path.join(inter, 'LICENSE'), path.join(fonts, 'LICENSE-inter.txt'));
  copyFileSync(path.join(grotesk, 'LICENSE'), path.join(fonts, 'LICENSE-space-grotesk.txt'));
  write(out, 'assets/catalogue.json', JSON.stringify(clientCatalogue(model)));
  write(out, 'favicon.svg', FAVICON);
  // The social share image (made by npm run og-image, committed in assets/).
  copyFileSync(path.join(WEB, 'assets/og.png'), path.join(out, SITE.ogImage.slice(1)));

  // SEO files.
  const urls = pages.filter((p) => p.sitemap).map((p) => `  <url><loc>${SITE.origin}${p.path}</loc></url>`);
  write(out, 'sitemap.xml', `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n${urls.join('\n')}\n</urlset>\n`);
  // /l/ stays crawlable so crawlers see its noindex (meta tag and X-Robots-Tag).
  write(out, 'robots.txt', `User-agent: *\nAllow: /\n\nSitemap: ${SITE.origin}/sitemap.xml\n`);

  const counts = pages.reduce((acc, p) => ((acc[p.kind || 'other'] = (acc[p.kind || 'other'] || 0) + 1), acc), {});
  return { out, pages: pages.length + 1, counts, items: model.items.length, topics: model.topics.length };
}

function mkdirp(out, rel) {
  const d = path.join(out, rel);
  mkdirSync(d, { recursive: true });
  return d;
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const result = build(process.argv[2] ? path.resolve(process.argv[2]) : undefined);
  console.log(`Built ${result.pages} pages (${Object.entries(result.counts).map(([k, v]) => k + ' ' + v).join(', ')}, plus 404) from ${result.items} items in ${result.topics} topics into ${path.relative(process.cwd(), result.out) || '.'}`);
}

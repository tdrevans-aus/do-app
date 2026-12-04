// The go-live guard: fails while anything marked for Tim is still in the site. Not part of
// npm test (the site is meant to carry these until launch); run it before the production deploy.
// It renders every page and lists what's left: DRAFT comments on privacy and terms, the
// "[DATE]" placeholders and the placeholder contact mailbox. (The store badges are the real ones.)
// Usage: npm run check-golive
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { loadModel } from '../src/catalogue.js';
import { renderSite } from '../src/build.js';
import { notFoundPage } from '../src/pages.js';
import { SITE } from '../src/config.js';
import { compareCatalogue } from './check-catalogue.js';

const CHECKS = [
  { what: 'DRAFT comment (privacy and terms drafts not yet signed off; remove DRAFT and TERMS_DRAFT in src/pages.js)', test: (h) => /<!--\s*DRAFT\b/.test(h) },
  { what: '"[DATE]" placeholder (set the "Last updated" date)', test: (h) => h.includes('[DATE]') },
  { what: 'Governing law placeholder in the terms', test: (h) => h.includes('[Governing law') },
];

/** What's left before going live, as [{ what, pages }]. Empty when ready. */
export function goLiveProblems(pages, site = SITE, catalogueRows = compareCatalogue()) {
  const left = [];
  const differs = catalogueRows.filter((r) => !r.ok);
  if (differs.length) {
    left.push({ what: 'Website catalogue snapshot differs from the app (list codes would not import correctly; see web/catalogue/SOURCE.md)', pages: differs.map((r) => 'web/catalogue/' + r.name + ': ' + r.why) });
  }
  for (const c of CHECKS) {
    const hits = pages.filter((p) => c.test(p.html)).map((p) => p.path);
    if (hits.length) left.push({ what: c.what, pages: hits });
  }
  if (!site.contactEmailConfirmed) {
    left.push({ what: `Placeholder contact mailbox ${site.contactEmail} (create it or change it, then set contactEmailConfirmed in src/config.js)`, pages: ['src/config.js'] });
  }
  return left;
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const model = loadModel();
  const pages = [...renderSite(model), { path: '/404', html: notFoundPage(model) }];
  const left = goLiveProblems(pages);
  if (!left.length) {
    console.log('Go-live check: nothing left to do.');
  } else {
    console.log(`Go-live check: ${left.length} thing${left.length === 1 ? '' : 's'} left before production.`);
    for (const l of left) {
      const shown = l.pages.slice(0, 5).join(', ') + (l.pages.length > 5 ? ` and ${l.pages.length - 5} more` : '');
      console.log(`- ${l.what}: ${shown}`);
    }
    process.exitCode = 1;
  }
}

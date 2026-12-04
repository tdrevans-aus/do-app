// Compares the website's catalogue snapshot (web/catalogue/) with the app's and docs' copies.
// List codes carry item ordinals, so the site and the app must agree before the site goes live.
// Exit code 0 when everything matches, 1 when anything differs or is missing.

import { existsSync, readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import path from 'node:path';
import { SNAPSHOT_DIR, APP_COPIES } from '../src/catalogue.js';

/** Compares each snapshot file with its app or docs copy. Returns one line per file. */
export function compareCatalogue(snapshotDir = SNAPSHOT_DIR, copies = APP_COPIES) {
  const rows = [];
  for (const [name, other] of Object.entries(copies)) {
    const mine = JSON.parse(readFileSync(path.join(snapshotDir, name), 'utf8'));
    if (!existsSync(other)) { rows.push({ name, ok: false, why: 'missing at ' + other }); continue; }
    const theirs = JSON.parse(readFileSync(other, 'utf8'));
    if (JSON.stringify(mine) === JSON.stringify(theirs)) { rows.push({ name, ok: true, why: 'matches' }); continue; }
    let why = 'differs';
    if (name === 'sysd.json') {
      why += ' (website: schema ' + mine.schema + ', version ' + mine.catalogueVersion + ', ' + (mine.items || []).length + ' items;'
        + ' app: schema ' + theirs.schema + ', version ' + theirs.catalogueVersion + ', ' + (theirs.items || []).length + ' items)';
    }
    rows.push({ name, ok: false, why });
  }
  return rows;
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const rows = compareCatalogue();
  for (const r of rows) console.log((r.ok ? 'ok    ' : 'DIFF  ') + r.name + ': ' + r.why);
  const bad = rows.filter((r) => !r.ok).length;
  console.log(bad ? bad + ' file(s) differ. Website list codes may not import into the app on this branch.' : 'The website and the app use the same catalogue.');
  process.exit(bad ? 1 : 0);
}

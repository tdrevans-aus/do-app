// The website builds from its own read-only catalogue snapshot (web/catalogue/SOURCE.md).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, writeFileSync, rmSync, copyFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { loadJson, CATALOGUE_PATH, ORDINALS_PATH, FREQUENCIES_PATH, SNAPSHOT_DIR } from '../src/catalogue.js';
import { compareCatalogue } from '../scripts/check-catalogue.js';

test('snapshot: the site reads the catalogue (schema 3 or 4, 150 items) from web/catalogue/', () => {
  for (const p of [CATALOGUE_PATH, ORDINALS_PATH, FREQUENCIES_PATH]) assert.ok(p.startsWith(SNAPSHOT_DIR), p);
  const c = loadJson(CATALOGUE_PATH);
  assert.ok(c.schema === 3 || c.schema === 4, 'schema ' + c.schema);
  assert.equal(c.items.length, 150);
});

test('snapshot: check-catalogue reports matching, differing and missing copies', () => {
  const dir = mkdtempSync(path.join(tmpdir(), 'cat-'));
  try {
    const same = path.join(dir, 'same.json');
    copyFileSync(path.join(SNAPSHOT_DIR, 'frequencies.json'), same);
    const old = path.join(dir, 'old.json');
    writeFileSync(old, JSON.stringify({ schema: 1, catalogueVersion: 1, items: [{}, {}] }));
    const rows = compareCatalogue(SNAPSHOT_DIR, {
      'frequencies.json': same,
      'sysd.json': old,
      'ordinals.json': path.join(dir, 'nope.json'),
    });
    const by = Object.fromEntries(rows.map((r) => [r.name, r]));
    assert.equal(by['frequencies.json'].ok, true);
    assert.equal(by['sysd.json'].ok, false);
    const web = loadJson(CATALOGUE_PATH);
    assert.ok(by['sysd.json'].why.includes('website: schema ' + web.schema + ', version ' + web.catalogueVersion + ', 150 items; app: schema 1, version 1, 2 items'), by['sysd.json'].why);
    assert.equal(by['ordinals.json'].ok, false);
    assert.match(by['ordinals.json'].why, /missing/);
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});

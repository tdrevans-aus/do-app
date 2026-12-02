// Revised 2 Dec 2026 by the website build agent for the LIST-FORMAT revision of that date
// (CRC over a length byte, recomputed section 7 codes); the checks themselves are unchanged.
// QA: an independent reader for docs/web/LIST-FORMAT.md version 1, written from the spec
// alone (not from src/lib/listcode.js), checked against the site's encoder and links.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { encodeList, encodePayload, decodeCode, listLinks, formatCode } from '../src/lib/listcode.js';

const ORD = JSON.parse(readFileSync(new URL('../../docs/catalogue/ordinals.json', import.meta.url), 'utf8'));
const SPEC = readFileSync(new URL('../../docs/web/LIST-FORMAT.md', import.meta.url), 'utf8');

/* ---------- The QA reader (spec sections 2 and 3) ---------- */

const ALPHABET = '0123456789ABCDEFGHJKMNPQRSTVWXYZ';
const REGIONS = [null, 'AU', 'AU-WA', 'AU-NSW', 'AU-VIC', 'AU-QLD', 'AU-SA', 'AU-TAS', 'AU-ACT', 'AU-NT', 'GB', 'US', 'NZ', 'CA', 'IE'];
const AREAS = ['home', 'renter', 'car', 'kids', 'pets', 'health', 'money', 'digital'];

// Table-driven CRC-8, poly 0x07, init 0, no reflection, no final xor.
const TABLE = Array.from({ length: 256 }, (_, n) => {
  let c = n;
  for (let i = 0; i < 8; i++) c = (c & 0x80) ? ((c << 1) ^ 0x07) & 0xff : (c << 1) & 0xff;
  return c;
});
const qaCrc = (bytes) => bytes.reduce((c, b) => TABLE[c ^ b], 0);
// Section 2 (revised): the check byte is CRC-8 over a leading length byte, then the body.
const qaListCrc = (body) => qaCrc([body.length, ...body]);

function qaClean(typed) {
  let s = typed.toUpperCase().replace(/[ \t\n-]/g, '');
  if (s.startsWith('DO')) s = s.slice(2);
  return s.replace(/I|L/g, '1').replace(/O/g, '0');
}

// Bit-string base32 reader, MSB first; partial final bits are padding.
function qaBase32(s) {
  let bits = '';
  for (const ch of s) {
    const v = ALPHABET.indexOf(ch);
    if (v < 0) return null;
    bits += v.toString(2).padStart(5, '0');
  }
  const out = [];
  for (let i = 0; i + 8 <= bits.length; i += 8) out.push(parseInt(bits.slice(i, i + 8), 2));
  return out;
}

function qaRead(typed) {
  const bytes = qaBase32(qaClean(typed));
  if (!bytes || bytes.length < 4) return { ok: false, why: 'bad' };
  const body = bytes.slice(0, -1);
  if (qaListCrc(body) !== bytes[bytes.length - 1]) return { ok: false, why: 'crc' };
  if (body[0] !== 1) return { ok: false, why: 'version' };
  const ordinals = [];
  body.slice(3).forEach((b, i) => { for (let k = 0; k < 8; k++) if (b & (1 << k)) ordinals.push(i * 8 + k); });
  return {
    ok: true,
    bytes,
    region: REGIONS[body[1]] ?? null,
    areas: AREAS.filter((_, k) => body[2] & (1 << k)),
    ordinals,
  };
}
const hex = (bytes) => [...bytes].map((b) => b.toString(16).padStart(2, '0')).join(' ');

/* ---------- Tests ---------- */

test('QA: CRC-8 check value and the spec examples, from an independent table', () => {
  assert.equal(qaCrc([...Buffer.from('123456789')]), 0xf4);
  assert.equal(qaListCrc([...Buffer.from('123456789')]), 0xd5);
  assert.equal(qaListCrc([1, 0, 0]), 0x51);
  assert.equal(qaListCrc([1, 2, 5, 5]), 0x15);
});

test('QA: section 7 table, parsed from LIST-FORMAT.md itself, matches the encoder and the QA reader', () => {
  const rows = [...SPEC.matchAll(/^\| \((\w)\) \|[^|]*\| `([0-9a-f ]+)` \| `(DO-[0-9A-Z-]+)` \| `([0-9A-Z]+)` \|$/gm)];
  assert.equal(rows.length, 4, 'four example rows in section 7');
  const lists = {
    a: { region: null, areas: [], ordinals: [] },
    b: { region: 'AU-WA', areas: ['home', 'car'], ordinals: [0, 2] },
    c: { region: 'GB', areas: [], ordinals: [ORD.ordinals['digital-account-recovery']] },
    d: { region: 'GB', areas: [], ordinals: [ORD.ordinals['renter-smoke-alarm-test']] },
  };
  for (const [, key, bytes, code, raw] of rows) {
    const list = lists[key];
    assert.equal(hex(encodePayload(list)), bytes, key + ' bytes');
    assert.equal(encodeList(list), raw, key + ' raw');
    assert.equal(formatCode(raw), code, key + ' code');
    const r = qaRead(code);
    assert.equal(r.ok, true, key);
    assert.equal(hex(r.bytes), bytes);
    assert.equal(r.region, list.region);
    assert.deepEqual(r.areas, list.areas);
    assert.deepEqual(r.ordinals, list.ordinals);
  }
  assert.equal(ORD.ordinals['digital-account-recovery'], 59);
  assert.equal(ORD.ordinals['renter-smoke-alarm-test'], 60);
});

test('QA: the wrong-CRC example and the typed forms', () => {
  assert.deepEqual(qaRead('DO-0410-A18P'), { ok: false, why: 'crc' });
  assert.equal(decodeCode('DO-0410-A18P').error, 'crc');
  for (const t of ['do-0410-a18n', ' do 0410 a18n ', '0410A18N', 'DO-O41O-A18N', 'do-o410-al8n']) {
    const mine = qaRead(t);
    const site = decodeCode(t);
    assert.equal(mine.ok, true, t);
    assert.equal(site.ok, true, t);
    assert.deepEqual(site.ordinals, [0, 2], t);
    assert.equal(site.raw, '0410A18N', t);
  }
});

test('QA: random lists round trip between the site encoder and the QA reader', () => {
  let seed = 12345;
  const rnd = (n) => ((seed = (seed * 1103515245 + 12345) & 0x7fffffff) % n);
  for (let i = 0; i < 500; i++) {
    const ordinals = [...new Set(Array.from({ length: rnd(12) }, () => rnd(64)))].sort((a, b) => a - b);
    const region = REGIONS[rnd(REGIONS.length)];
    const areas = AREAS.filter(() => rnd(2));
    const raw = encodeList({ region, areas, ordinals });
    assert.match(raw, /^[0-9A-HJKMNP-TV-Z]+$/);
    const r = qaRead('DO-' + raw.toLowerCase());
    assert.equal(r.ok, true);
    assert.deepEqual(r.ordinals, ordinals);
    assert.equal(r.region, region);
    assert.deepEqual(r.areas, areas);
    // Trailing zero bytes dropped: the last bitmap byte (if any) is never 0.
    if (r.bytes.length > 4) assert.notEqual(r.bytes[r.bytes.length - 2], 0);
  }
});

test('QA: a future version with a good CRC is "version", not a CRC failure, in both readers', () => {
  const body = [2, 0, 0, 1];
  // Encoded by hand on the QA side.
  let bits = [...body, qaListCrc(body)].map((b) => b.toString(2).padStart(8, '0')).join('');
  while (bits.length % 5) bits += '0';
  const raw = bits.match(/.{5}/g).map((b) => ALPHABET[parseInt(b, 2)]).join('');
  assert.equal(qaRead(raw).why, 'version');
  assert.equal(decodeCode(raw).error, 'version');
});

test('QA: links are exactly as section 4 and the (b) examples', () => {
  assert.deepEqual(listLinks('0410A18N'), {
    play: 'https://play.google.com/store/apps/details?id=com.evansappstudio.doapp&referrer=sysd%3D0410A18N',
    app: 'do://import?list=0410A18N',
    web: 'https://do.evansappstudio.co.uk/l/0410A18N',
  });
  for (const line of SPEC.match(/^- (Play|App|Web): `([^`]+)`$/gm)) {
    const [, kind, link] = line.match(/^- (\w+): `([^`]+)`$/);
    assert.equal(listLinks('0410A18N')[kind.toLowerCase() === 'app' ? 'app' : kind.toLowerCase()], link);
  }
});

test('QA: characters outside Crockford (U, punctuation) are refused, not misread', () => {
  for (const t of ['0410A18U', '0410A18!', 'DO-', '', '04']) assert.equal(decodeCode(t).ok, false, JSON.stringify(t));
});

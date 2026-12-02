// Revised 2 Dec 2026 by the website build agent for the LIST-FORMAT revision of that date
// (CRC over a length byte, recomputed section 7 codes); the checks themselves are unchanged.
// QA: an independent reader for docs/web/LIST-FORMAT.md version 1, written from the spec
// alone (not from src/lib/listcode.js), checked against the site's encoder and links.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { encodeList, encodePayload, decodeCode, listLinks, formatCode, listCrc } from '../src/lib/listcode.js';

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

// Section 3 (revised): dashes and any Unicode whitespace are ignored. JavaScript's \s covers
// Unicode White_Space plus U+FEFF; U+200B is not whitespace and stays (so it is refused).
function qaClean(typed) {
  let s = typed.toUpperCase().replace(/[\s-]/g, '');
  if (s.startsWith('DO')) s = s.slice(2);
  return s.replace(/I|L/g, '1').replace(/O/g, '0');
}

// Bit-string base32 reader, MSB first. Section 3 (revised): the leftover bits after the last
// whole byte must be fewer than 5 and all zero, or the code is not canonical.
function qaBase32(s) {
  let bits = '';
  for (const ch of s) {
    const v = ALPHABET.indexOf(ch);
    if (v < 0) return null;
    bits += v.toString(2).padStart(5, '0');
  }
  const whole = bits.length - (bits.length % 8);
  const rest = bits.slice(whole);
  if (rest.length >= 5 || /1/.test(rest)) return 'noncanonical';
  const out = [];
  for (let i = 0; i < whole; i += 8) out.push(parseInt(bits.slice(i, i + 8), 2));
  return out;
}

function qaRead(typed) {
  const clean = qaClean(typed);
  if (clean.length > 103) return { ok: false, why: 'long' };
  const bytes = qaBase32(clean);
  if (bytes === 'noncanonical') return { ok: false, why: 'noncanonical' };
  if (!bytes || bytes.length < 4 || bytes.length > 64) return { ok: false, why: 'bad' };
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
  // QA re-test (2 Dec): 'DO-0410-AI8N' restores the I-to-1 case the revision dropped from the old 'DO-O41O-AICT'.
  for (const t of ['do-0410-a18n', ' do 0410 a18n ', '0410A18N', 'DO-O41O-A18N', 'do-o410-al8n', 'DO-0410-AI8N', '\uFEFFdo\u00A00410\u3000a18n', 'do\t0410\n\u2003a18n']) {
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

/* ---------- QA re-test, 2 Dec 2026: the revised format (CRC over a length byte, 64-byte cap, canonical only) ---------- */

test('QA re-test: the "must fail" table in section 7 fails in both readers, for the stated reason', () => {
  const rows = [...SPEC.matchAll(/^\| `([0-9A-Z-]+)` \| ([^|]+) \|$/gm)];
  assert.ok(rows.length >= 6, 'must-fail rows: ' + rows.length);
  const want = { 'Wrong CRC': 'crc', 'CRC fails': 'crc', 'non-canonical': 'noncanonical' };
  for (const [, code, why] of rows) {
    assert.equal(decodeCode(code).ok, false, code);
    const mine = qaRead(code);
    assert.equal(mine.ok, false, code);
    const reason = Object.entries(want).find(([k]) => why.includes(k));
    assert.ok(reason, 'reason for ' + code);
    assert.equal(mine.why, reason[1], code + ' QA reader');
    assert.equal(decodeCode(code).error, reason[1], code + ' site reader');
  }
});

test('QA re-test: the longest code is 103 characters, reads as ordinal 479 in GB, and one more character is refused', () => {
  const longest = SPEC.match(/^`(0450{10,}[0-9A-Z]+)`$/m)[1];
  assert.equal(longest.length, 103);
  assert.equal(encodeList({ region: 'GB', ordinals: [479] }), longest);
  const r = qaRead(longest);
  assert.equal(r.ok, true);
  assert.equal(r.bytes.length, 64);
  assert.deepEqual(r.ordinals, [479]);
  assert.equal(hex(r.bytes.slice(-2)), '80 56');
  assert.equal(decodeCode(longest).ok, true);
  for (const extra of ['0', 'G', '00']) {
    assert.equal(qaRead(longest + extra).why, 'long');
    assert.equal(decodeCode(longest + extra).error, 'long');
  }
  assert.throws(() => encodeList({ ordinals: [480] }));
  assert.throws(() => encodePayload({ ordinals: [0, 480] }));
});

test('QA re-test: the CRC inputs and check values stated in section 7 are what the CRC actually covers', () => {
  assert.equal(qaCrc([0x09, ...Buffer.from('123456789')]), 0xd5);
  assert.equal(qaCrc([0x03, 0x01, 0x00, 0x00]), 0x51);
  assert.equal(qaCrc([0x04, 0x01, 0x02, 0x05, 0x05]), 0x15);
  assert.equal(listCrc([1, 2, 5, 5]), 0x15);
});

test('QA re-test: appending zeros ("0", "00", ...) to a valid code never reads as a list', () => {
  let seed = 99;
  const rnd = (n) => ((seed = (seed * 1103515245 + 12345) & 0x7fffffff) % n);
  for (let i = 0; i < 5000; i++) {
    const ordinals = [...new Set(Array.from({ length: rnd(14) }, () => rnd(200)))];
    const raw = encodeList({ region: REGIONS[rnd(REGIONS.length)], areas: AREAS.filter(() => rnd(2)), ordinals });
    for (const z of ['0', '00', '000', '0000', '00000000']) {
      assert.equal(decodeCode(raw + z).ok, false, raw + ' + ' + z);
      assert.equal(qaRead(raw + z).ok, false, raw + ' + ' + z);
    }
  }
});

test('QA re-test: one extra character never reads; two extra characters rarely can (an 8-bit check cannot rule it out)', () => {
  // A single extra character is always refused: it leaves 5 or more spare bits, or adds a byte
  // that fails the CRC. Two characters can, by chance, form a whole new byte that checks out:
  // for example (b) + "54" reads as a five-job list. Measured at about 1 in 8,000 random
  // two-character tails. This pins the rate so a regression shows; it is documented in the report.
  assert.equal(decodeCode('0410A18N54').ok, true);
  assert.deepEqual(decodeCode('0410A18N54').ordinals, [0, 2, 8, 10, 12]);
  let seed = 5;
  const rnd = (n) => ((seed = (seed * 1103515245 + 12345) & 0x7fffffff) % n);
  let two = 0;
  let tried = 0;
  for (let i = 0; i < 300; i++) {
    const raw = encodeList({ region: REGIONS[rnd(REGIONS.length)], ordinals: [...new Set(Array.from({ length: rnd(10) }, () => rnd(61)))] });
    for (const c of ALPHABET) {
      assert.equal(decodeCode(raw + c).ok, false, raw + ' + ' + c);
      for (const d of ALPHABET) { tried++; if (decodeCode(raw + c + d).ok) two++; }
    }
  }
  assert.ok(two / tried < 1 / 2000, two + ' of ' + tried);
});

test('QA re-test: every valid code is canonical, and changing its spare bits is refused', () => {
  let seed = 11;
  const rnd = (n) => ((seed = (seed * 1103515245 + 12345) & 0x7fffffff) % n);
  for (let i = 0; i < 2000; i++) {
    const raw = encodeList({ region: REGIONS[rnd(REGIONS.length)], ordinals: [...new Set(Array.from({ length: rnd(10) }, () => rnd(300)))] });
    assert.ok(raw.length <= 103);
    const spare = (raw.length * 5) % 8;
    if (spare === 0) continue;
    const last = ALPHABET.indexOf(raw[raw.length - 1]);
    for (let b = 0; b < spare; b++) {
      const bumped = raw.slice(0, -1) + ALPHABET[last ^ (1 << b)];
      assert.equal(decodeCode(bumped).error, 'noncanonical', bumped);
      assert.equal(qaRead(bumped).why, 'noncanonical', bumped);
    }
  }
});

test('QA re-test: Unicode spaces are ignored when reading a code', () => {
  // The site also drops U+200B (zero width space), which is not Unicode whitespace; the spec
  // doesn't say either way (see the report, info note on naming the exact set for the app).
  for (const sp of ['\u00A0', '\u1680', '\u2000', '\u200A', '\u2028', '\u2029', '\u202F', '\u205F', '\u3000', '\uFEFF', '\t', '\r\n']) {
    assert.equal(decodeCode('DO' + sp + '0410' + sp + 'A18N').raw, '0410A18N', JSON.stringify(sp));
    assert.equal(qaRead('DO' + sp + '0410' + sp + 'A18N').ok, true, JSON.stringify(sp));
  }
});

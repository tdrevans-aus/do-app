// Spec 17 (2 Dec 2026): updated by the foundation build agent for LIST-FORMAT version 2. Only
// codes or framing changed (no region byte; a bitmap length byte; frequency choices after the
// bitmap; 96-byte and 154-character limits; version 1 refused as a bad code). The checks are
// the same ones QA wrote, plus the version 2 structure rules in the same style.
// Revised 2 Dec 2026 by the website build agent for the LIST-FORMAT revision of that date
// (CRC over a length byte, recomputed section 7 codes); the checks themselves are unchanged.
// QA: an independent reader for docs/web/LIST-FORMAT.md, written from the spec alone (not from
// src/lib/listcode.js), checked against the site's encoder and links.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { encodeList, encodePayload, decodeCode, listLinks, formatCode, listCrc } from '../src/lib/listcode.js';

const ORD = JSON.parse(readFileSync(new URL('../catalogue/ordinals.json', import.meta.url), 'utf8'));
const SPEC = readFileSync(new URL('../catalogue/LIST-FORMAT.md', import.meta.url), 'utf8');

/* ---------- The QA reader (spec sections 2 and 3) ---------- */

const ALPHABET = '0123456789ABCDEFGHJKMNPQRSTVWXYZ';
const AREAS = ['home', 'renter', 'car', 'kids', 'pets', 'health', 'money', 'digital'];

// Table-driven CRC-8, poly 0x07, init 0, no reflection, no final xor.
const TABLE = Array.from({ length: 256 }, (_, n) => {
  let c = n;
  for (let i = 0; i < 8; i++) c = (c & 0x80) ? ((c << 1) ^ 0x07) & 0xff : (c << 1) & 0xff;
  return c;
});
const qaCrc = (bytes) => bytes.reduce((c, b) => TABLE[c ^ b], 0);
// Section 2: the check byte is CRC-8 over a leading length byte, then the body.
const qaListCrc = (body) => qaCrc([body.length, ...body]);

// Section 3: dashes, underscores and any Unicode whitespace are ignored. JavaScript's \s covers
// Unicode White_Space plus U+FEFF; the spec adds U+200B.
function qaClean(typed) {
  let s = typed.toUpperCase().replace(/[\s\u200B_-]/g, '');
  if (s.startsWith('DO')) s = s.slice(2);
  return s.replace(/I|L/g, '1').replace(/O/g, '0');
}

// Bit-string base32 reader, MSB first. Section 3: the leftover bits after the last whole byte
// must be fewer than 5 and all zero, or the code is not canonical.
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
  if (clean.length > 154) return { ok: false, why: 'long' };
  const bytes = qaBase32(clean);
  if (bytes === 'noncanonical') return { ok: false, why: 'noncanonical' };
  if (!bytes || bytes.length < 4 || bytes.length > 96) return { ok: false, why: 'bad' };
  const body = bytes.slice(0, -1);
  if (qaListCrc(body) !== bytes[bytes.length - 1]) return { ok: false, why: 'crc' };
  if (body[0] < 2) return { ok: false, why: 'old' };
  if (body[0] !== 2) return { ok: false, why: 'version' };
  const L = body[2];
  if (L > 60 || 3 + L > body.length || (L && body[2 + L] === 0)) return { ok: false, why: 'format' };
  const ordinals = [];
  body.slice(3, 3 + L).forEach((b, i) => { for (let k = 0; k < 8; k++) if (b & (1 << k)) ordinals.push(i * 8 + k); });
  const rest = body.slice(3 + L);
  if (rest.length % 2) return { ok: false, why: 'format' };
  const choices = {};
  let prev = -1;
  for (let i = 0; i < rest.length; i += 2) {
    const ordinal = (rest[i] << 1) | (rest[i + 1] >> 7);
    if (ordinal <= prev || !ordinals.includes(ordinal)) return { ok: false, why: 'format' };
    choices[ordinal] = rest[i + 1] & 0x7f;
    prev = ordinal;
  }
  return { ok: true, bytes, areas: AREAS.filter((_, k) => body[1] & (1 << k)), ordinals, choices };
}
const hex = (bytes) => [...bytes].map((b) => b.toString(16).padStart(2, '0')).join(' ');

/* ---------- Tests ---------- */

test('QA: CRC-8 check value and the spec examples, from an independent table', () => {
  assert.equal(qaCrc([...Buffer.from('123456789')]), 0xf4);
  assert.equal(qaListCrc([...Buffer.from('123456789')]), 0xd5);
  assert.equal(qaListCrc([2, 0, 0]), 0xec);
  assert.equal(qaListCrc([2, 5, 1, 5]), 0x6d);
});

test('QA: section 7 table, parsed from LIST-FORMAT.md itself, matches the encoder and the QA reader', () => {
  const rows = [...SPEC.matchAll(/^\| \((\w)\) \|[^|]*\| `([0-9a-f ]+)` \| `(DO-[0-9A-Z-]+)` \| `([0-9A-Z]+)` \|$/gm)];
  assert.equal(rows.length, 5, 'five example rows in section 7');
  const lists = {
    a: { areas: [], ordinals: [], choices: {} },
    b: { areas: ['home', 'car'], ordinals: [0, 2], choices: {} },
    c: { areas: ['home', 'car'], ordinals: [0, 2], choices: { 0: 4 } },
    d: { areas: [], ordinals: [ORD.ordinals['digital-account-recovery']], choices: { 59: 8 } },
    e: { areas: [], ordinals: [ORD.ordinals['renter-smoke-alarm-test']], choices: { 60: 4 } },
  };
  for (const [, key, bytes, code, raw] of rows) {
    const list = lists[key];
    assert.equal(hex(encodePayload(list)), bytes, key + ' bytes');
    assert.equal(encodeList(list), raw, key + ' raw');
    assert.equal(formatCode(raw), code, key + ' code');
    const r = qaRead(code);
    assert.equal(r.ok, true, key);
    assert.equal(hex(r.bytes), bytes);
    assert.deepEqual(r.areas, list.areas);
    assert.deepEqual(r.ordinals, list.ordinals);
    assert.deepEqual(r.choices, list.choices);
  }
  assert.equal(ORD.ordinals['digital-account-recovery'], 59);
  assert.equal(ORD.ordinals['renter-smoke-alarm-test'], 60);
});

test('QA: the wrong-CRC example and the typed forms', () => {
  assert.deepEqual(qaRead('DO-082G-21BZ'), { ok: false, why: 'crc' });
  assert.equal(decodeCode('DO-082G-21BZ').error, 'crc');
  for (const t of ['do-082g-21bd', ' do 082g 21bd ', '082G21BD', 'DO-O82G-21BD', '082g2lbd', '082G2IBD', 'DO_082G_21BD', '\uFEFFdo\u00A0082g\u300021bd', 'do\t082g\n\u2003' + '21bd']) {
    const mine = qaRead(t);
    const site = decodeCode(t);
    assert.equal(mine.ok, true, t);
    assert.equal(site.ok, true, t);
    assert.deepEqual(site.ordinals, [0, 2], t);
    assert.equal(site.raw, '082G21BD', t);
  }
});

test('QA: random lists round trip between the site encoder and the QA reader', () => {
  let seed = 12345;
  const rnd = (n) => ((seed = (seed * 1103515245 + 12345) & 0x7fffffff) % n);
  for (let i = 0; i < 500; i++) {
    const ordinals = [...new Set(Array.from({ length: rnd(12) }, () => rnd(64)))].sort((a, b) => a - b);
    const areas = AREAS.filter(() => rnd(2));
    const choices = Object.fromEntries(ordinals.filter(() => rnd(3) === 0).map((k) => [k, rnd(128)]));
    const raw = encodeList({ areas, ordinals, choices });
    assert.match(raw, /^[0-9A-HJKMNP-TV-Z]+$/);
    const r = qaRead('DO-' + raw.toLowerCase());
    assert.equal(r.ok, true);
    assert.deepEqual(r.ordinals, ordinals);
    assert.deepEqual(r.areas, areas);
    assert.deepEqual(r.choices, choices);
    // Trailing zero bytes dropped: the last bitmap byte (if any) is never 0.
    if (r.bytes[2] > 0) assert.notEqual(r.bytes[2 + r.bytes[2]], 0);
  }
});

test('QA: a future version with a good CRC is "version", not a CRC failure, in both readers', () => {
  const body = [3, 0, 1, 1];
  // Encoded by hand on the QA side.
  let bits = [...body, qaListCrc(body)].map((b) => b.toString(2).padStart(8, '0')).join('');
  while (bits.length % 5) bits += '0';
  const raw = bits.match(/.{5}/g).map((b) => ALPHABET[parseInt(b, 2)]).join('');
  assert.equal(qaRead(raw).why, 'version');
  assert.equal(decodeCode(raw).error, 'version');
});

test('QA: a version 1 code with a good CRC is a bad code in both readers (version 1 is retired)', () => {
  for (const code of ['DO-0410-A18N', 'DO-0400-0M8', 'DO-0450-0000-0000-0000-12ZG']) {
    assert.equal(qaRead(code).why, 'old', code);
    assert.equal(decodeCode(code).error, 'old', code);
  }
});

test('QA: links are exactly as section 4 and the (b) examples', () => {
  assert.deepEqual(listLinks('082G21BD'), {
    play: 'https://play.google.com/store/apps/details?id=com.evansappstudio.doapp&referrer=sysd%3D082G21BD',
    app: 'do://import?list=082G21BD',
    web: 'https://do.evansappstudio.co.uk/l/082G21BD',
  });
  for (const line of SPEC.match(/^- (Play|App|Web): `([^`]+)`$/gm)) {
    const [, kind, link] = line.match(/^- (\w+): `([^`]+)`$/);
    assert.equal(listLinks('082G21BD')[kind.toLowerCase()], link);
  }
});

test('QA: characters outside Crockford (U, punctuation) are refused, not misread', () => {
  for (const t of ['082G21BU', '082G21B!', 'DO-', '', '08']) assert.equal(decodeCode(t).ok, false, JSON.stringify(t));
});

/* ---------- QA re-test, 2 Dec 2026: CRC over a length byte, the payload cap, canonical only ---------- */

test('QA re-test: the "must fail" table in section 7 fails in both readers, for the stated reason', () => {
  const rows = [...SPEC.matchAll(/^\| `([0-9A-Z-]+)` \| (\w+) \| ([^|]+) \|$/gm)];
  assert.ok(rows.length >= 12, 'must-fail rows: ' + rows.length);
  for (const [, code, error] of rows) {
    assert.equal(decodeCode(code).ok, false, code);
    assert.equal(decodeCode(code).error, error, code + ' site reader');
    const mine = qaRead(code);
    assert.equal(mine.ok, false, code);
    assert.equal(mine.why, error, code + ' QA reader');
  }
});

test('QA re-test: the longest code is 154 characters, 96 bytes, and one more character is refused', () => {
  const longest = SPEC.match(/^`(0803R0{10,}[0-9A-Z]+)`$/m)[1];
  assert.equal(longest.length, 154);
  const ordinals = Array.from({ length: 16 }, (_, i) => 464 + i);
  const choices = Object.fromEntries(ordinals.map((k) => [k, k - 464]));
  assert.equal(encodeList({ ordinals, choices }), longest);
  const r = qaRead(longest);
  assert.equal(r.ok, true);
  assert.equal(r.bytes.length, 96);
  assert.deepEqual(r.ordinals, ordinals);
  assert.deepEqual(r.choices, choices);
  assert.equal(hex(r.bytes.slice(-3)), 'ef 8f 52');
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
  assert.equal(qaCrc([0x03, 0x02, 0x00, 0x00]), 0xec);
  assert.equal(qaCrc([0x04, 0x02, 0x05, 0x01, 0x05]), 0x6d);
  assert.equal(qaCrc([0x06, 0x02, 0x05, 0x01, 0x05, 0x00, 0x04]), 0xb9);
  assert.equal(listCrc([2, 5, 1, 5]), 0x6d);
});

test('QA re-test: appending zeros ("0", "00", ...) to a valid code never reads as a list', () => {
  let seed = 99;
  const rnd = (n) => ((seed = (seed * 1103515245 + 12345) & 0x7fffffff) % n);
  for (let i = 0; i < 5000; i++) {
    const ordinals = [...new Set(Array.from({ length: rnd(14) }, () => rnd(200)))];
    const choices = Object.fromEntries(ordinals.filter(() => rnd(4) === 0).map((k) => [k, rnd(12)]));
    const raw = encodeList({ areas: AREAS.filter(() => rnd(2)), ordinals, choices });
    for (const z of ['0', '00', '000', '0000', '00000000']) {
      assert.equal(decodeCode(raw + z).ok, false, raw + ' + ' + z);
      assert.equal(qaRead(raw + z).ok, false, raw + ' + ' + z);
    }
  }
});

test('QA re-test: one extra character never reads; two extra characters rarely can (an 8-bit check cannot rule it out)', () => {
  // A single extra character is always refused: it leaves 5 or more spare bits, or adds a byte
  // that fails the CRC. Two characters can, by chance, form a whole new byte that checks out
  // (version 2's structure rules refuse many of these too). This pins the rate so a regression shows.
  let seed = 5;
  const rnd = (n) => ((seed = (seed * 1103515245 + 12345) & 0x7fffffff) % n);
  let two = 0;
  let tried = 0;
  for (let i = 0; i < 300; i++) {
    const raw = encodeList({ ordinals: [...new Set(Array.from({ length: rnd(10) }, () => rnd(61)))] });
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
    const raw = encodeList({ ordinals: [...new Set(Array.from({ length: rnd(10) }, () => rnd(300)))] });
    assert.ok(raw.length <= 154);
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
  for (const sp of ['\u00A0', '\u1680', '\u2000', '\u200A', '\u200B', '\u2028', '\u2029', '\u202F', '\u205F', '\u3000', '\uFEFF', '\t', '\r\n']) {
    assert.equal(decodeCode('DO' + sp + '082G' + sp + '21BD').raw, '082G21BD', JSON.stringify(sp));
    assert.equal(qaRead('DO' + sp + '082G' + sp + '21BD').ok, true, JSON.stringify(sp));
  }
});

/* ---------- Spec 17 QA (2 Dec 2026, against 0b4658f) ---------- */

test('QA Spec 17: the site codec agrees with docs/catalogue/listcode_v2.py on encode and on decode, for 40,000 codes (valid, damaged, Unicode)', async (t) => {
  const { execFileSync } = await import('node:child_process');
  const { mkdtempSync, writeFileSync: write, rmSync } = await import('node:fs');
  const { tmpdir } = await import('node:os');
  const path = await import('node:path');
  try { execFileSync('python3', ['--version']); } catch { t.skip('python3 not available'); return; }
  const EXTRA = ['-', '_', ' ', '\t', ' ', '​', '‌', '\u0085', '᠎', ' ', '﻿', '　', 'I', 'L', 'O', 'U', 'i', 'l', 'o', 'ı', 'ſ', 'ß', 'ﬁ', 'D', 'd', 'Ǆ', '\u001C', '\u000B', '⁠', '.'];
  let seed = 4242;
  const rnd = (n) => ((seed = (seed * 1103515245 + 12345) & 0x7fffffff) % n);
  const lists = [];
  const codes = [];
  for (let i = 0; i < 3000; i++) {
    const ordinals = [...new Set(Array.from({ length: rnd(20) }, () => (rnd(10) === 0 ? rnd(480) : rnd(64))))].sort((a, b) => a - b);
    const choices = {};
    for (const k of ordinals) if (rnd(3) === 0) choices[k] = rnd(10) === 0 ? rnd(128) : rnd(12);
    const areas = AREAS.filter(() => rnd(3) === 0);
    let raw = null;
    try { raw = encodeList({ areas, ordinals, choices }); } catch { raw = null; }
    lists.push({ areas, ordinals, choices, raw });
    if (!raw) continue;
    const pos = rnd(raw.length);
    codes.push(raw, raw.slice(0, pos) + ALPHABET[rnd(32)] + raw.slice(pos + 1), raw + ALPHABET[rnd(32)] + ALPHABET[rnd(32)], raw.slice(0, -1),
      raw.slice(0, pos) + EXTRA[rnd(EXTRA.length)] + raw.slice(pos), 'do' + EXTRA[rnd(EXTRA.length)] + raw.toLowerCase());
  }
  for (let i = 0; i < 20000; i++) {
    let s = rnd(2) ? '08' : '';
    for (let k = rnd(12); k > 0; k--) s += rnd(4) ? ALPHABET[rnd(32)] : EXTRA[rnd(EXTRA.length)];
    codes.push(s);
  }
  const site = codes.map((c) => { const r = decodeCode(c); return r.ok ? { ok: true, areas: r.areas, ordinals: r.ordinals, choices: r.choices, raw: r.raw } : { ok: false, error: r.error }; });
  const dir = mkdtempSync(path.join(tmpdir(), 'qa17-'));
  try {
    write(path.join(dir, 'cases.json'), JSON.stringify({ lists, codes }));
    const ref = new URL('../catalogue/', import.meta.url).pathname;
    const py = [
      'import json, sys', 'sys.path.insert(0, sys.argv[1])', 'import listcode_v2 as L',
      'd = json.load(open(sys.argv[2]))', 'enc = []',
      'for l in d["lists"]:',
      '    try: enc.append(L.base32_encode(L.encode_payload(l["areas"], l["ordinals"], {int(k): v for k, v in l["choices"].items()})))',
      '    except ValueError: enc.append(None)',
      'dec = []',
      'for c in d["codes"]:',
      '    try:',
      '        r = L.decode(c); dec.append({"ok": True, "areas": r["areas"], "ordinals": r["ordinals"], "choices": {str(k): v for k, v in r["choices"].items()}, "raw": r["raw"]})',
      '    except L.ListCodeError as e: dec.append({"ok": False, "error": e.error})',
      'print(json.dumps({"enc": enc, "dec": dec}))',
    ].join('\n');
    const out = JSON.parse(execFileSync('python3', ['-I', '-c', py, ref, path.join(dir, 'cases.json')], { maxBuffer: 1 << 28 }).toString());
    const encDiff = lists.filter((l, i) => l.raw !== out.enc[i]);
    assert.deepEqual(encDiff, []);
    const decDiff = codes.map((c, i) => [c, site[i], out.dec[i]]).filter(([, a, b]) => JSON.stringify(a) !== JSON.stringify(b));
    assert.deepEqual(decDiff.slice(0, 5), []);
    assert.ok(site.filter((s) => s.ok).length > 3000);
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
});

test('QA Spec 17: the encoder refuses what section 7 says it must, and choice edge cases', () => {
  const full = Array.from({ length: 16 }, (_, i) => 464 + i);
  assert.throws(() => encodeList({ ordinals: [480] }));
  assert.throws(() => encodeList({ ordinals: [0], choices: { 0: 128 } }));
  assert.throws(() => encodeList({ ordinals: [0], choices: { 0: -1 } }));
  assert.throws(() => encodeList({ ordinals: [0], choices: { 0: 1.5 } }));
  assert.throws(() => encodeList({ ordinals: [0], choices: { 0: '4' } }));
  assert.throws(() => encodeList({ ordinals: [0], choices: { 2: 4 } }));
  assert.throws(() => encodeList({ ordinals: [...full, 463], choices: Object.fromEntries([...full, 463].map((k) => [k, 1])) }), '17 choices with the full bitmap');
  assert.equal(encodeList({ ordinals: full, choices: Object.fromEntries(full.map((k) => [k, 1])) }).length, 154);
  // Index 0 and 127 are both carried; choices come out sorted whatever order they were given in.
  const r = decodeCode(encodeList({ ordinals: [5, 0, 59], choices: { 59: 127, 0: 0 } }));
  assert.deepEqual(r.choices, { 0: 0, 59: 127 });
  assert.deepEqual(r.ordinals, [0, 5, 59]);
  // With today's 150 live items (ordinals 0-59 and 61-150, 19 bitmap bytes) there is room for 36 choices.
  const cat = JSON.parse(readFileSync(new URL('../catalogue/sysd.json', import.meta.url), 'utf8'));
  const all = cat.items.map((item) => item.ordinal).sort((a, b) => a - b);
  assert.ok(encodeList({ ordinals: all, choices: Object.fromEntries(all.slice(0, 36).map((k) => [k, 2])) }));
  assert.throws(() => encodeList({ ordinals: all, choices: Object.fromEntries(all.slice(0, 37).map((k) => [k, 2])) }));
});

test('QA Spec 17: frequencies.json is the section 1 table, and every item\'s every and choices fit it', () => {
  const freq = JSON.parse(readFileSync(new URL('../catalogue/frequencies.json', import.meta.url), 'utf8')).frequencies;
  assert.deepEqual(freq.map((f) => [f.index, f.key]), ['week', '2weeks', 'month', '2months', '3months', '4months', '6months', 'year', '2years', '3years', '5years', '10years'].map((k, i) => [i, k]));
  const months = (f) => f.every * { WEEK: 7 / 30.4, MONTH: 1, YEAR: 12 }[f.unit];
  for (let i = 1; i < freq.length; i++) assert.ok(months(freq[i]) > months(freq[i - 1]), freq[i].key);
  const cat = JSON.parse(readFileSync(new URL('../catalogue/sysd.json', import.meta.url), 'utf8'));
  const idx = Object.fromEntries(freq.map((f) => [f.key, f.index]));
  for (const item of cat.items) {
    if (item.oneOff) {
      // Spec 11b: a one-off has a date and no frequency at all.
      assert.equal(item.needsDate, true, item.id);
      for (const k of ['every', 'choices', 'interval']) assert.equal(item[k], undefined, item.id + ' ' + k);
      continue;
    }
    assert.ok(item.choices.length >= 3 && item.choices.length <= 5, item.id);
    assert.ok(item.choices.includes(item.every), item.id);
    for (const k of item.choices) assert.ok(k in idx, item.id + ' ' + k);
    for (let i = 1; i < item.choices.length; i++) assert.ok(idx[item.choices[i]] > idx[item.choices[i - 1]], item.id + ' choices run most to least often');
    const f = freq[idx[item.every]];
    assert.deepEqual(item.interval, { every: f.every, unit: f.unit }, item.id + ' interval matches every');
  }
});

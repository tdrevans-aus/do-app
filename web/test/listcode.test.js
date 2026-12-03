// List code version 2 (docs/web/LIST-FORMAT.md, Spec 17). The examples are the ones section 7
// publishes, computed with docs/catalogue/listcode_v2.py; the app pins the same bytes.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import {
  crc8, listCrc, base32Encode, base32Decode, encodePayload, encodeList, formatCode,
  normaliseCode, decodeCode, listLinks, choiceKey, AREA_BITS, MAX_PAYLOAD_BYTES, MAX_CODE_CHARS,
} from '../src/lib/listcode.js';

const ordinalsFile = JSON.parse(readFileSync(new URL('../../docs/catalogue/ordinals.json', import.meta.url)));
const ordinals = ordinalsFile.ordinals;
const retired = new Set(ordinalsFile.retired);
const live = Object.entries(ordinals).filter(([id]) => !retired.has(id)).map(([, n]) => n);
const highestLive = Math.max(...live);
const frequencyKeys = JSON.parse(readFileSync(new URL('../../docs/catalogue/frequencies.json', import.meta.url)))
  .frequencies.map((f) => f.key);
const asset = JSON.parse(readFileSync(new URL('../../app/src/main/assets/catalogue/sysd.json', import.meta.url)));
const assetById = new Map(asset.items.map((i) => [i.id, i]));

const hex = (bytes) => [...bytes].map((b) => b.toString(16).padStart(2, '0')).join(' ');

// Section 7: [list, payload hex, code, raw].
const EXAMPLES = {
  a: [{}, '02 00 00 ec', 'DO-0800-1V0', '08001V0'],
  b: [{ areas: ['home', 'car'], ordinals: [0, 2] }, '02 05 01 05 6d', 'DO-082G-21BD', '082G21BD'],
  c: [{ areas: ['home', 'car'], ordinals: [0, 2], choices: { 0: 4 } }, '02 05 01 05 00 04 b9', 'DO-082G-2180-0JWG', '082G21800JWG'],
  d: [{ ordinals: [59], choices: { 59: 8 } }, '02 00 08 00 00 00 00 00 00 00 08 1d 88 cc', 'DO-0800-G000-0000-0000-10ER-HK0', '0800G0000000000010ERHK0'],
  e: [{ ordinals: [60], choices: { 60: 4 } }, '02 00 08 00 00 00 00 00 00 00 10 1e 04 ad', 'DO-0800-G000-0000-0000-20F0-9B8', '0800G0000000000020F09B8'],
};
const LONGEST_LIST = {
  ordinals: Array.from({ length: 16 }, (_, i) => 464 + i),
  choices: Object.fromEntries(Array.from({ length: 16 }, (_, i) => [464 + i, i])),
};
const LONGEST = '0803R000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000003ZZZT00X20YJ0Q9GFN09TM5XC3EQ1ZC13P8KV8AXP5YW37EHQQGXVWFA8';
// Section 7 must-fail table: [code, error].
const MUST_FAIL = [
  ['0410A18N', 'old'],
  ['04000M8', 'old'],
  ['082G21BZ', 'crc'],
  ['082G21BD0', 'noncanonical'],
  ['082G21BD00', 'crc'],
  ['082G20810G3G', 'format'],
  ['082G21810G008A0', 'format'],
  ['082G21800G00CC0', 'format'],
  ['082G4180J0', 'format'],
  ['082GG1EG', 'format'],
  ['082G21805M', 'format'],
  ['0803T' + '0'.repeat(96) + '09S', 'format'],
  [LONGEST + '0', 'long'],
];

test('CRC-8 (poly 0x07, init 0) has the standard check value', () => {
  assert.equal(crc8(Buffer.from('123456789')), 0xf4);
  assert.equal(crc8([]), 0);
  assert.equal(listCrc([...Buffer.from('123456789')]), 0xd5);
  assert.equal(listCrc([...Buffer.from('123456789')]), crc8([9, ...Buffer.from('123456789')]));
  assert.equal(listCrc([2, 0, 0]), crc8([3, 2, 0, 0]));
});

test('Crockford base32 matches known vectors and round trips', () => {
  assert.equal(base32Encode([]), '');
  assert.equal(base32Encode([0xff]), 'ZW');
  assert.equal(base32Encode(Buffer.from('foobar')), 'CSQPYRK1E8');
  for (let len = 0; len < 40; len++) {
    const bytes = Uint8Array.from({ length: len }, (_, i) => (i * 37 + len * 11) & 0xff);
    assert.equal(hex(base32Decode(base32Encode(bytes))), hex(bytes));
  }
  assert.equal(base32Decode('0U'), null, 'U is not in the alphabet');
});

test('section 7 examples (a) to (e) encode and decode byte for byte', () => {
  assert.equal(ordinals['home-smoke-alarm-test'], 0);
  assert.equal(ordinals['home-safety-switch-test'], 2);
  assert.equal(ordinals['digital-account-recovery'], 59);
  assert.equal(highestLive, 150);
  assert.equal(ordinals['renter-smoke-alarm-test'], 60);
  for (const [label, [list, payload, code, raw]] of Object.entries(EXAMPLES)) {
    assert.equal(hex(encodePayload(list)), payload, label);
    assert.equal(encodeList(list), raw, label);
    assert.equal(formatCode(raw), code, label);
    const d = decodeCode(code);
    assert.equal(d.ok, true, label);
    assert.equal(d.raw, raw, label);
    assert.deepEqual(d.areas, list.areas || [], label);
    assert.deepEqual(d.ordinals, list.ordinals || [], label);
    assert.deepEqual(d.choices, list.choices || {}, label);
  }
});

test('section 7 choices name real items, frequencies and non-default choices', () => {
  const smoke = assetById.get('home-smoke-alarm-test');
  assert.equal(smoke.every, 'month');
  assert.equal(frequencyKeys[4], '3months');
  assert.ok(smoke.choices.includes('3months'));
  const recovery = assetById.get('digital-account-recovery');
  assert.equal(recovery.ordinal, 59);
  assert.equal(recovery.every, 'year');
  assert.equal(frequencyKeys[8], '2years');
  assert.ok(recovery.choices.includes('2years'));
});

test('the longest valid code is 154 characters and 96 bytes', () => {
  assert.equal(MAX_CODE_CHARS, 154);
  assert.equal(encodePayload(LONGEST_LIST).length, MAX_PAYLOAD_BYTES);
  assert.equal(encodeList(LONGEST_LIST), LONGEST);
  assert.equal(LONGEST.length, MAX_CODE_CHARS);
  const d = decodeCode(LONGEST);
  assert.deepEqual(d.ordinals, LONGEST_LIST.ordinals);
  assert.deepEqual(d.choices, LONGEST_LIST.choices);
  assert.equal(decodeCode('DO-' + LONGEST + '-0').error, 'long');
});

test('section 7 must-fail codes fail for the stated reason', () => {
  for (const [code, error] of MUST_FAIL) assert.equal(decodeCode(code).error, error, code);
});

test('version 1 codes are refused as bad codes, not "needs a newer Do"', () => {
  const v1 = ['DO-0400-0M8', 'DO-0410-A18N', 'DO-0450-0000-0000-0000-12ZG', 'DO-0450-0000-0000-0000-23VG',
    '045' + '0'.repeat(96) + '80NG'];
  for (const code of v1) {
    const r = decodeCode(code);
    assert.equal(r.ok, false, code);
    assert.notEqual(r.error, 'version', code);
  }
  assert.deepEqual(decodeCode('DO-0410-A18N'), { ok: false, error: 'old', version: 1 });
});

test('a newer version with a good check byte means a newer Do is needed', () => {
  const body = [3, 0, 0];
  assert.deepEqual(decodeCode(base32Encode([...body, listCrc(body)])), { ok: false, error: 'version', version: 3 });
});

test('typed codes: case, spaces, dashes, underscores, DO prefix, I L O are tolerated', () => {
  const variants = [
    'DO-082G-21BD', 'do-082g-21bd', ' do 082g 21bd ', '082G21BD', '082G-21BD', 'DO082G21BD', 'DO_082G_21BD',
    'DO-O82G-21BD', '082g2lbd', '082G2IBD', 'DO - 082G - 21BD',
    '\ufeffdo\u00a0082g\u300021bd', 'do\t082g\n\u2003' + '21bd\u202f', 'DO\u200b082G21BD',
  ];
  for (const v of variants) {
    const d = decodeCode(v);
    assert.ok(d.ok, v);
    assert.equal(d.raw, '082G21BD', v);
    assert.deepEqual(d.ordinals, [0, 2], v);
  }
  assert.equal(normaliseCode('do-0ilo'), '0110');
});

test('bad codes give a reason', () => {
  assert.equal(decodeCode('').error, 'empty');
  assert.equal(decodeCode('DO-').error, 'empty');
  assert.equal(decodeCode('DO-082G-21BU').error, 'chars');
  assert.equal(decodeCode('DO-08').error, 'short');
});

test('round trips for many lists, choices included', () => {
  for (let n = 0; n < 300; n++) {
    const picked = live.filter((k) => ((k * 7 + n * 13) % 5) === 0 || k === n % 60);
    const areas = AREA_BITS.filter((_, i) => (n >> i) & 1);
    const choices = Object.fromEntries(picked.filter((k) => (k + n) % 3 === 0).map((k) => [k, (k * n) % 12]));
    const raw = encodeList({ areas, ordinals: picked, choices });
    const d = decodeCode(formatCode(raw));
    assert.ok(d.ok);
    assert.deepEqual(d.areas, areas);
    assert.deepEqual(d.ordinals, [...new Set(picked)].sort((a, b) => a - b));
    assert.deepEqual(d.choices, choices);
  }
});

test('the encoder refuses bad lists', () => {
  assert.throws(() => encodeList({ ordinals: [480] }), /Bad ordinal/);
  assert.throws(() => encodeList({ ordinals: [0], choices: { 2: 1 } }), /not on the list/);
  assert.throws(() => encodeList({ ordinals: [0], choices: { 0: 128 } }), /Bad frequency index/);
  const full = Array.from({ length: 17 }, (_, i) => 463 + i);
  assert.throws(() => encodeList({ ordinals: full, choices: Object.fromEntries(full.map((k) => [k, 1])) }), /too long/);
});

test('unknown ordinals (from a newer website) decode, so the reader can ignore them', () => {
  const d = decodeCode(encodeList({ ordinals: [1, 200], choices: { 200: 3 } }));
  assert.deepEqual(d.ordinals, [1, 200]);
  const known = new Set(Object.values(ordinals));
  assert.deepEqual(d.ordinals.filter((k) => !known.has(k)), [200]);
});

test('unknown or invalid choices fall back to the default', () => {
  const smoke = assetById.get('home-smoke-alarm-test');
  assert.equal(choiceKey(smoke, 4, frequencyKeys), '3months');
  assert.equal(choiceKey(smoke, undefined, frequencyKeys), 'month');
  assert.equal(choiceKey(smoke, 0, frequencyKeys), 'month', 'week is not among its choices');
  assert.equal(choiceKey(smoke, 127, frequencyKeys), 'month', 'an index the table does not know');
});

test('trailing zero bitmap bytes are dropped', () => {
  assert.equal(encodePayload({ ordinals: [0] }).length, 5);
  assert.equal(encodePayload({ ordinals: [8] }).length, 6);
  assert.equal(encodePayload({ ordinals: [7] })[2], 1);
});

test('the three links (section 4)', () => {
  const l = listLinks('082G21BD');
  assert.equal(l.play, 'https://play.google.com/store/apps/details?id=com.evansappstudio.doapp&referrer=sysd%3D082G21BD');
  assert.equal(l.app, 'do://import?list=082G21BD');
  assert.equal(l.web, 'https://do.evansappstudio.co.uk/l/082G21BD');
});

test('ordinals.json is append-only shaped: unique whole numbers from 0 with no gaps', () => {
  const values = Object.values(ordinals).sort((a, b) => a - b);
  assert.deepEqual(values, values.map((_, i) => i));
  // Live items keep their first-assigned ordinals. Retired 60 is skipped in the asset,
  // so file order is 0-59 then 61-150, not 0-149.
  asset.items.forEach((item) => assert.equal(item.ordinal, ordinals[item.id]));
  const liveInFile = asset.items.map((item) => ordinals[item.id]);
  assert.deepEqual(liveInFile, [...Array(60).keys(), ...Array.from({ length: 90 }, (_, i) => 61 + i)]);
  assert.ok(retired.has('renter-smoke-alarm-test'));
  assert.equal(ordinals['renter-smoke-alarm-test'], 60);
});

test('appending zeros to any valid code never reads as a list', () => {
  for (let n = 0; n < 400; n++) {
    const picked = live.filter((k) => ((k * 11 + n * 7) % 9) === 0);
    const choices = Object.fromEntries(picked.filter((k) => k % 4 === n % 4).map((k) => [k, n % 12]));
    const raw = encodeList({ areas: AREA_BITS.filter((_, i) => (n >> i) & 1), ordinals: picked, choices });
    for (const extra of ['0', '00', '000', '0000']) assert.equal(decodeCode(raw + extra).ok, false, raw + extra);
  }
});

test('the section 7 codes in LIST-FORMAT.md are the encoder output', () => {
  const spec = readFileSync(new URL('../../docs/web/LIST-FORMAT.md', import.meta.url), 'utf8');
  assert.match(spec, /^Version 2,/m);
  for (const [, payload, code, raw] of Object.values(EXAMPLES)) {
    for (const s of [payload, code, raw]) assert.ok(spec.includes('`' + s + '`'), s);
  }
  assert.ok(spec.includes('`' + LONGEST + '`'));
  for (const [code] of MUST_FAIL) assert.ok(spec.includes('`' + code + '`'), code);
});

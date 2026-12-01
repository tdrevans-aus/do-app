import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import {
  crc8, base32Encode, base32Decode, encodePayload, decodePayload, encodeList, formatCode,
  normaliseCode, decodeCode, listLinks, REGION_INDEX, AREA_BITS,
} from '../src/lib/listcode.js';

const ordinalsFile = JSON.parse(readFileSync(new URL('../../docs/catalogue/ordinals.json', import.meta.url)));
const ordinals = ordinalsFile.ordinals;
const retired = new Set(ordinalsFile.retired);
const live = Object.entries(ordinals).filter(([id]) => !retired.has(id)).map(([, n]) => n);
const highestLive = Math.max(...live);

const hex = (bytes) => Buffer.from(bytes).toString('hex');

test('CRC-8 (poly 0x07, init 0) has the standard check value', () => {
  assert.equal(crc8(Buffer.from('123456789')), 0xf4);
  assert.equal(crc8([]), 0);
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

test('section 7 (a): empty list, region none', () => {
  const p = encodePayload({});
  assert.equal(hex(p), '0100006b');
  const raw = encodeList({});
  assert.equal(raw, '04000TR');
  assert.equal(formatCode(raw), 'DO-0400-0TR');
  const d = decodeCode('DO-0400-0TR');
  assert.ok(d.ok);
  assert.deepEqual([d.region, d.areas, d.ordinals], [null, [], []]);
});

test('section 7 (b): ordinals 0 and 2, AU-WA, home and car', () => {
  assert.equal(ordinals['home-smoke-alarm-test'], 0);
  assert.equal(ordinals['home-safety-switch-test'], 2);
  const list = { region: 'AU-WA', areas: ['home', 'car'], ordinals: [0, 2] };
  assert.equal(hex(encodePayload(list)), '010205059a');
  assert.equal(formatCode(encodeList(list)), 'DO-0410-A1CT');
  const d = decodeCode('DO-0410-A1CT');
  assert.ok(d.ok);
  assert.equal(d.region, 'AU-WA');
  assert.deepEqual(d.areas, ['home', 'car']);
  assert.deepEqual(d.ordinals, [0, 2]);
});

test('section 7 (c): the highest live ordinal alone, GB', () => {
  assert.equal(highestLive, 59);
  const list = { region: 'GB', ordinals: [highestLive] };
  assert.equal(hex(encodePayload(list)), '010a000000000000000008be');
  assert.equal(formatCode(encodeList(list)), 'DO-0450-0000-0000-0000-12Z0');
  const d = decodeCode('DO-0450-0000-0000-0000-12Z0');
  assert.deepEqual([d.ok, d.region, d.areas, d.ordinals], [true, 'GB', [], [59]]);
});

test('section 7 (d): the retired ordinal alone, GB, still decodes (the reader ignores it)', () => {
  assert.equal(ordinals['renter-smoke-alarm-test'], 60);
  assert.ok(retired.has('renter-smoke-alarm-test'));
  const list = { region: 'GB', ordinals: [60] };
  assert.equal(formatCode(encodeList(list)), 'DO-0450-0000-0000-0000-23V0');
  assert.deepEqual(decodeCode('045000000000000023V0').ordinals, [60]);
});

test('section 7: a wrong CRC is refused', () => {
  const d = decodeCode('DO-0410-A1CV');
  assert.deepEqual(d, { ok: false, error: 'crc' });
  // Any single changed character in a valid code is caught.
  const good = '0410A1CT';
  const alphabet = '0123456789ABCDEFGHJKMNPQRSTVWXYZ';
  for (let i = 0; i < good.length; i++) {
    for (const ch of alphabet) {
      if (ch === good[i]) continue;
      const bad = good.slice(0, i) + ch + good.slice(i + 1);
      const r = decodeCode(bad);
      // The last character carries 5 CRC bits, the rest change the body or the CRC.
      assert.equal(r.ok, false, bad + ' should fail');
    }
  }
});

test('typed codes: case, spaces, dashes, DO prefix, I L O are tolerated', () => {
  const variants = [
    'DO-0410-A1CT', 'do-0410-a1ct', ' do 0410 a1ct ', '0410A1CT', '0410-A1CT', 'DO0410A1CT',
    'DO-O41O-AICT', 'do-o410-alct', 'DO - 0410 - A1CT',
  ];
  for (const v of variants) {
    const d = decodeCode(v);
    assert.ok(d.ok, v);
    assert.equal(d.raw, '0410A1CT', v);
    assert.deepEqual(d.ordinals, [0, 2], v);
  }
  assert.equal(normaliseCode('do-0ilo'), '0110');
});

test('bad codes give a reason', () => {
  assert.equal(decodeCode('').error, 'empty');
  assert.equal(decodeCode('DO-').error, 'empty');
  assert.equal(decodeCode('DO-0410-A1CU').error, 'chars');
  assert.equal(decodeCode('DO-04').error, 'short');
  // Version 2 with a valid CRC.
  const body = [2, 0, 0];
  const v2 = base32Encode([...body, crc8(body)]);
  assert.deepEqual(decodeCode(v2), { ok: false, error: 'version', version: 2 });
});

test('round trips for many lists', () => {
  const regions = REGION_INDEX;
  for (let n = 0; n < 300; n++) {
    const picked = live.filter((k) => ((k * 7 + n * 13) % 5) === 0 || k === n % 61);
    const areas = AREA_BITS.filter((_, i) => (n >> i) & 1);
    const region = regions[n % regions.length];
    const raw = encodeList({ region, areas, ordinals: picked });
    const d = decodeCode(formatCode(raw));
    assert.ok(d.ok);
    assert.equal(d.region, region);
    assert.deepEqual(d.areas, areas);
    assert.deepEqual(d.ordinals, [...new Set(picked)].sort((a, b) => a - b));
  }
});

test('unknown ordinals (from a newer website) decode, so the reader can ignore them', () => {
  const raw = encodeList({ ordinals: [1, 200] });
  const d = decodeCode(raw);
  assert.deepEqual(d.ordinals, [1, 200]);
  const known = new Set(Object.values(ordinals));
  assert.deepEqual(d.ordinals.filter((k) => !known.has(k)), [200]);
});

test('an unknown region index reads as none; an unknown region code writes 0', () => {
  const body = [1, 99, 0];
  const d = decodeCode(base32Encode([...body, crc8(body)]));
  assert.equal(d.ok, true);
  assert.equal(d.region, null);
  assert.equal(encodePayload({ region: 'FR' })[1], 0);
});

test('trailing zero bytes are dropped and every region keeps its index', () => {
  assert.equal(encodePayload({ ordinals: [0] }).length, 5);
  assert.equal(encodePayload({ ordinals: [8] }).length, 6);
  assert.deepEqual(REGION_INDEX.slice(0, 3), [null, 'AU', 'AU-WA']);
  assert.equal(REGION_INDEX.indexOf('IE'), 14);
});

test('the three links (section 4)', () => {
  const l = listLinks('0410A1CT');
  assert.equal(l.play, 'https://play.google.com/store/apps/details?id=com.evansappstudio.doapp&referrer=sysd%3D0410A1CT');
  assert.equal(l.app, 'do://import?list=0410A1CT');
  assert.equal(l.web, 'https://do.evansappstudio.co.uk/l/0410A1CT');
});

test('ordinals.json is append-only shaped: unique whole numbers from 0 with no gaps', () => {
  const values = Object.values(ordinals).sort((a, b) => a - b);
  assert.deepEqual(values, values.map((_, i) => i));
  const asset = JSON.parse(readFileSync(new URL('../../app/src/main/assets/catalogue/sysd.json', import.meta.url)));
  asset.items.forEach((item, i) => assert.equal(ordinals[item.id], i, 'first assignment is asset order'));
});

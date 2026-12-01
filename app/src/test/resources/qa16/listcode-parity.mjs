// QA (Spec 16): makes listcode-parity.json from the website's own codec, so the app's decoder
// can be checked against it on the same inputs. Regenerate with:
//   git show origin/web/sysd-site:web/src/lib/listcode.js > /tmp/listcode.mjs
//   node app/src/test/resources/qa16/listcode-parity.mjs /tmp/listcode.mjs > app/src/test/resources/qa16/listcode-parity.json
import { pathToFileURL } from 'node:url';
const L = await import(pathToFileURL(process.argv[2]).href);
const b = (bytes) => L.base32Encode(Uint8Array.from([...bytes, L.crc8(bytes)]));
const inputs = [
  '', '   ', 'DO', 'DO-', 'do--', '-', '_',
  '04000TR', 'DO-0400-0TR', '0410A1CT', 'DO-0410-A1CT', '045000000000000012Z0', 'DO-0450-0000-0000-0000-12Z0',
  '045000000000000023V0', '0410A1CV', 'DO-0410-A1CV',
  'do-0410-a1ct', ' do 0410 a1ct ', 'DO-O41O-AICT', 'do-o410-alct', 'do_0410_a1ct', 'Do-0410-A1ct',
  'U', '0410A1CU', '0410A1C*', '0410A1CT!', '0410A1CT.', 'DO:0410A1CT', 'do://import?list=0410A1CT',
  '04000TS', '04000TT', '04000TV', '04000TZ', '04000TQ',
  '0410A1CT0', '0410A1CT00', '0410A1CT0000', '00410A1CT', 
  'D00410A1CT', 'DODO0410A1CT', 'DO DO 0410A1CT', 'DOO410A1CT',
  'DO 0410 A1CT', 'DO–0410–A1CT', 'DO‑0410‑A1CT', 'do\t0410\nA1CT', 'do\r\n0410A1CT',
  '0410　A1CT', '0410​A1CT', '﻿0410A1CT', '０４１０Ａ１ＣＴ',
  '0410aıct', '0410A1CТ', '0410A1CT\u0000', 'ß0410A1CT',
  '0000000', '00000000', '0', '00', '000', '0000', '00000', '000000',
  b([2, 0, 0]), b([0, 0, 0]), b([255, 0, 0]), b([2, 2, 5, 5]), b([1, 15, 0]), b([1, 255, 255, 255]), b([1, 0, 0, 0, 0]),
  b([1, 0, 0, 0x80]), b([1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0x10]), b([1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0x20]), b([1, 14, 0]),
  L.base32Encode(Uint8Array.from([1, 0, 0])), L.base32Encode(Uint8Array.from([1, 0])),
  '0'.repeat(1000), 'Z'.repeat(1000), b(Array.from({length: 300}, (_, i) => i < 3 ? [1, 2, 255][i] : 255)),
];
const prefixes = [];
for (const full of ['045000000000000012Z0', '0410A1CT']) for (let n = 0; n < full.length; n++) prefixes.push(full.slice(0, n));
const all = [...new Set([...inputs, ...prefixes])];
const out = all.map((input) => {
  const r = L.decodeCode(input);
  return r.ok
    ? { input, ok: true, raw: r.raw, version: r.version, regionIndex: r.regionIndex, region: r.region, areas: r.areas, ordinals: r.ordinals }
    : { input, ok: false, error: r.error, version: r.version ?? null };
});
// Encoder parity: random lists.
let seed = 16;
const rnd = (n) => { seed = (seed * 1103515245 + 12345) & 0x7fffffff; return seed % n; };
const regions = [null, ...L.REGION_INDEX.slice(1)];
const enc = [];
for (let i = 0; i < 200; i++) {
  const region = regions[rnd(regions.length)];
  const areas = L.AREA_BITS.filter(() => rnd(2) === 1);
  const ordinals = [...new Set(Array.from({ length: rnd(12) }, () => rnd(90)))];
  enc.push({ region, areas, ordinals, raw: L.encodeList({ region, areas, ordinals }), formatted: L.formatCode(L.encodeList({ region, areas, ordinals })) });
}
console.log(JSON.stringify({ source: 'web/src/lib/listcode.js on origin/web/sysd-site', decode: out, encode: enc }, null, 1));

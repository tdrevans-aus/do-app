// QA (Spec 16): makes listcode-parity.json from the website's own codec, so the app's decoder
// can be checked against it on the same inputs.
// Spec 17 (2 Dec 2026), foundation build agent: updated for LIST-FORMAT version 2. Only the codes
// and the framing changed (version 2 examples instead of version 1 ones, no region, frequency
// choices, the 154-character limit); the kinds of input are QA's. Non-ASCII inputs are built
// with code points so this file stays ASCII. Regenerate with:
//   node app/src/test/resources/qa16/listcode-parity.mjs web/src/lib/listcode.js > app/src/test/resources/qa16/listcode-parity.json
import { pathToFileURL } from 'node:url';
import path from 'node:path';
const L = await import(pathToFileURL(path.resolve(process.argv[2])).href);
const U = (...cps) => String.fromCodePoint(...cps);
// A body with its correct version 2 check byte (CRC over a leading length byte).
const b = (bytes) => L.base32Encode(Uint8Array.from([...bytes, L.listCrc(bytes)]));
const B = '082G21BD'; // section 7 (b)
const C = '0800G0000000000010ERHK0'; // section 7 (d)
const longest = L.encodeList({
  ordinals: Array.from({ length: 16 }, (_, i) => 464 + i),
  choices: Object.fromEntries(Array.from({ length: 16 }, (_, i) => [464 + i, i])),
});
// The section 7 lists as this codec encodes them, each with appended zeros, lower case and
// Unicode spaces around it (as QA's 2 Dec version of this file did for version 1).
const lists = [
  {},
  { areas: ['home', 'car'], ordinals: [0, 2] },
  { areas: ['home', 'car'], ordinals: [0, 2], choices: { 0: 4 } },
  { ordinals: [59], choices: { 59: 8 } },
  { ordinals: [60], choices: { 60: 4 } },
];
const fromEncoder = lists.map((l) => L.encodeList(l)).flatMap((raw) => [
  raw, L.formatCode(raw), raw + '0', raw + '00', raw + '0000', raw.toLowerCase(), U(0xa0) + L.formatCode(raw) + U(0x3000),
]);
const inputs = [
  ...fromEncoder,
  '', '   ', 'DO', 'DO-', 'do--', '-', '_',
  // Section 7 examples and must-fail codes.
  '08001V0', 'DO-0800-1V0', B, 'DO-082G-21BD', '082G21800JWG', 'DO-082G-2180-0JWG', C, 'DO-0800-G000-0000-0000-10ER-HK0',
  '0800G0000000000020F09B8', '082G21BZ', 'DO-082G-21BZ', '082G21BD0', '082G21BD00', '082G20810G3G', '082G21810G008A0',
  '082G21800G00CC0', '082G4180J0', '082GG1EG', '082G21805M', longest, longest + '0',
  // Version 1 codes (retired): every section 7 code from version 1, and its older forms.
  '0410A18N', 'DO-0410-A18N', '04000M8', 'DO-0400-0M8', '045000000000000012ZG', '045000000000000023VG',
  '04000TR', '0410A1CT', '045000000000000012Z0',
  // Typed forms.
  'do-082g-21bd', ' do 082g 21bd ', 'DO-O82G-21BD', '082g2lbd', '082G2IBD', 'do_082g_21bd', 'Do-082G-21bd',
  'U', '082G21BU', '082G21B*', '082G21BD!', '082G21BD.', 'DO:082G21BD', 'do://import?list=082G21BD',
  '082G21BD000', '082G21BD0000', '0082G21BD',
  'D0082G21BD', 'DODO082G21BD', 'DO DO 082G21BD', 'DOO82G21BD',
  'DO 082G 21BD', 'DO' + U(0x2013) + '082G' + U(0x2013) + '21BD', 'DO' + U(0x2011) + '082G' + U(0x2011) + '21BD',
  'do\t082g\n21BD', 'do\r\n082G21BD',
  'DO' + U(0xa0) + '082G' + U(0xa0) + '21BD', '082G' + U(0x3000) + '21BD', '082G' + U(0x200b) + '21BD', U(0xfeff) + '082G21BD',
  U(0xff10, 0xff18, 0xff12, 0xff27, 0xff12, 0xff11, 0xff22, 0xff24),
  '082g2' + U(0x131) + 'bd', '082G21B' + U(0x414), '082G21BD' + U(0), U(0xdf) + '082G21BD',
  '0000000', '00000000', '0', '00', '000', '0000', '00000', '000000',
  // Other versions, structure errors and edge cases, all with good check bytes.
  b([3, 0, 0]), b([0, 0, 0]), b([255, 0, 0]), b([1, 2, 5, 5]), b([1, 0, 0]), b([2, 255, 0]), b([2, 0, 1, 255]),
  b([2, 0, 0, 0, 0]), b([2, 0, 1, 1, 0, 4]), b([2, 0, 1, 1, 0, 0x84]), b([2, 0, 1, 1, 0, 0x7f]), b([2, 0, 1, 0x80]),
  b([2, 0, 8, 0, 0, 0, 0, 0, 0, 0, 0x10, 0x1e, 0x04]), b([2, 0, 60, ...new Array(59).fill(0), 0x80]),
  b([2, 0, 61, ...new Array(60).fill(0), 1]), b([2, 0, 2, 1, 0]), b([2, 0, 3, 1]),
  L.base32Encode(Uint8Array.from([2, 0, 0])), L.base32Encode(Uint8Array.from([2, 0])),
  '0'.repeat(1000), 'Z'.repeat(1000), b(Array.from({ length: 300 }, (_, i) => (i < 3 ? [2, 255, 60][i] : 255))),
];
const prefixes = [];
for (const full of [C, '082G21800JWG']) for (let n = 0; n < full.length; n++) prefixes.push(full.slice(0, n));
const all = [...new Set([...inputs, ...prefixes])];
const out = all.map((input) => {
  const r = L.decodeCode(input);
  return r.ok
    ? { input, ok: true, raw: r.raw, version: r.version, areas: r.areas, ordinals: r.ordinals, choices: r.choices }
    : { input, ok: false, error: r.error, version: r.version ?? null };
});
// Encoder parity: random lists, some with frequency choices.
let seed = 17;
const rnd = (n) => { seed = (seed * 1103515245 + 12345) & 0x7fffffff; return seed % n; };
const enc = [];
for (let i = 0; i < 200; i++) {
  const areas = L.AREA_BITS.filter(() => rnd(2) === 1);
  const ordinals = [...new Set(Array.from({ length: rnd(12) }, () => rnd(90)))];
  const choices = Object.fromEntries(ordinals.filter(() => rnd(3) === 0).map((k) => [k, rnd(128)]));
  const raw = L.encodeList({ areas, ordinals, choices });
  enc.push({ areas, ordinals, choices, raw, formatted: L.formatCode(raw) });
}
console.log(JSON.stringify({ source: 'web/src/lib/listcode.js (LIST-FORMAT version 2)', decode: out, encode: enc }, null, 1));

// QA (Spec 17): a seeded fuzz corpus for LIST-FORMAT version 2, with the website's own
// decodeCode result for each input. Regenerate with:
//   node app/src/test/resources/qa17/listcode-v2-fuzz.mjs web/src/lib/listcode.js > app/src/test/resources/qa17/listcode-v2-fuzz.json
// The same inputs were also run through docs/catalogue/listcode_v2.py (see specs/17-QA-REPORT-APP.md).
import { pathToFileURL } from 'node:url';
const L = await import(pathToFileURL(process.argv[2]).href);
let seed = 17;
const rnd = (n) => { seed = (seed * 1103515245 + 12345) & 0x7fffffff; return seed % n; };
const A = L.CROCKFORD;
const odd = ['I', 'L', 'O', 'U', 'i', 'l', 'o', '*', ' ', '　', '﻿', '​', '‌', '–', 'ı', 'ß', 'ſ', 'ẞ', '０', '\t', '-', '_'];
const inputs = new Set();
const valid = [];
for (let n = 0; n < 400; n++) {
  const areas = L.AREA_BITS.filter(() => rnd(3) === 0);
  const max = [8, 64, 480][rnd(3)];
  const ordinals = [...new Set(Array.from({ length: rnd(14) }, () => rnd(max)))].sort((a, b) => a - b);
  const choices = {};
  for (const k of ordinals) if (rnd(3) === 0) choices[k] = rnd(rnd(4) === 0 ? 128 : 12);
  try { valid.push(L.encodeList({ areas, ordinals, choices })); } catch { /* over 96 bytes */ }
}
for (const code of valid) {
  inputs.add(code);
  const at = rnd(code.length);
  inputs.add(code.slice(0, at) + A[rnd(32)] + code.slice(at + 1));         // one changed
  inputs.add(code.slice(0, at) + A[rnd(32)] + code.slice(at));             // one inserted
  inputs.add(code.slice(0, at) + code.slice(at + 1));                      // one dropped
  inputs.add(code + A[rnd(32)]);                                            // one appended
  inputs.add(code + A[rnd(32)] + A[rnd(32)]);                               // two appended
  inputs.add(code.slice(0, at));                                            // truncated
  inputs.add('do-' + code.slice(0, at).toLowerCase() + odd[rnd(odd.length)] + code.slice(at).toLowerCase());
}
for (let n = 0; n < 600; n++) {
  const len = rnd(170);
  let s = '';
  for (let i = 0; i < len; i++) s += rnd(10) === 0 ? odd[rnd(odd.length)] : A[rnd(32)];
  inputs.add('08' + s);
  inputs.add(s);
}
// Hand-built payloads: every version byte, odd lengths, choice edge cases.
const frame = (body) => L.base32Encode(Uint8Array.from([...body, L.listCrc(body)]));
for (let v = 0; v < 6; v++) inputs.add(frame([v, 0, 0]));
inputs.add(frame([2, 0, 1, 1, 0, 0x7f]));          // choice index 127 for ordinal 0
inputs.add(frame([2, 0, 1, 1, 0, 12]));            // unknown index 12
inputs.add(frame([2, 0xff, 0]));                   // every area
inputs.add(frame([2, 0, 0, 0, 0]));                // choice with empty bitmap
inputs.add(frame([2, 0, 60, ...Array(59).fill(0), 0x80]));
inputs.add(frame([2, 0, 60, ...Array(59).fill(0), 0x80, 0xef, 0x8f]));
inputs.add(frame([2, 0, 1, 1]));
const decode = [...inputs].map((input) => {
  const r = L.decodeCode(input);
  return r.ok
    ? { input, ok: true, raw: r.raw, version: r.version, areas: r.areas, ordinals: r.ordinals, choices: Object.fromEntries(Object.entries(r.choices).map(([k, v]) => [k, v])) }
    : { input, ok: false, error: r.error, version: r.version ?? null };
});
console.log(JSON.stringify({ source: 'web/src/lib/listcode.js (LIST-FORMAT version 2), seeded fuzz', decode }, null, 1));

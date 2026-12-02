# "My list" format: website to Do app

Version 1, 1 Dec 2026 (AWST), revised 2 Dec 2026 (see Revisions at the end). Shared by the website (`web/`) and the app (Spec 16). Both must follow this exactly; tests on both sides use the examples at the end.

## 1. Stable item numbers

- `docs/catalogue/ordinals.json` maps each catalogue item id to a small integer, its **ordinal**: `{ "home-smoke-alarm-test": 0, ... }`.
- **Append-only.** A new item gets the next unused number. An ordinal is never changed or reused, even if its item is removed or merged (keep the entry, add `"retired": true` in a separate `retired` list if needed).
- `convert_sysd.py` reads it, fails if any catalogue item lacks an ordinal or two items share one, and writes each item's `ordinal` into the asset.
- First assignment: today's items in their current asset order, then `renter-smoke-alarm-test` (merged in v1.1) reserved as retired.
- File shape (as created 1 Dec 2026): `{ "format": 1, "note": "...", "ordinals": { "<item id>": <ordinal>, ... }, "retired": ["renter-smoke-alarm-test"] }`. The map is under `ordinals`; retired ids keep their entry there and are also listed in `retired`. Ordinals 0 to 59 are the asset's 60 items in file order; 60 is `renter-smoke-alarm-test` (retired).

## 2. Payload (bytes)

| Byte | Meaning |
| --- | --- |
| 0 | Format version, `1` |
| 1 | Region index (table below) |
| 2 | Areas picked, bit flags: bit0 home, bit1 renter, bit2 car, bit3 kids, bit4 pets, bit5 health, bit6 money, bit7 digital (0 = not given) |
| 3 .. n-2 | Item bitmap: bit `k` (byte `3 + k / 8`, bit `k % 8`, least significant first) set when the item with ordinal `k` is on the list. Trailing zero bytes are dropped. |
| n-1 | Check byte: CRC-8 (polynomial 0x07, init 0x00, no reflection, no final xor) over one extra leading byte equal to `n-1` (the payload length without the CRC), followed by bytes 0 .. n-2. The length byte is not sent. |

- The payload is at most **64 bytes**, CRC included (so ordinals up to 479). An encoder must not produce a longer one.
- Why the length byte: with init 0 and no final xor, a plain CRC-8 over a payload that ends in its own CRC is 0, so adding `0` or `00` to a valid code still checked out and read as a different list. Folding the length in makes each length check differently.

Region indexes: 0 none or unknown (global wording only), 1 `AU`, 2 `AU-WA`, 3 `AU-NSW`, 4 `AU-VIC`, 5 `AU-QLD`, 6 `AU-SA`, 7 `AU-TAS`, 8 `AU-ACT`, 9 `AU-NT`, 10 `GB`, 11 `US`, 12 `NZ`, 13 `CA`, 14 `IE`. Append-only like ordinals.

## 3. Text form (the code)

- Crockford base32 of the payload bytes (alphabet `0123456789ABCDEFGHJKMNPQRSTVWXYZ`, no padding, most significant bit first), uppercase.
- Shown to people as `DO-` plus groups of 4 characters joined by `-`, for example `DO-0G2C-...`.
- When reading a typed code: ignore case, dashes (`-`), underscores (`_`) and exactly these spacing characters: U+0009 to U+000D, U+0020, U+00A0, U+1680, U+2000 to U+200B, U+2028, U+2029, U+202F, U+205F, U+3000 and U+FEFF (this is JavaScript's `\s` plus U+200B zero width space; the app must use this list, not its own idea of whitespace), drop a leading `DO`, map `I` and `L` to `1` and `O` to `0` (Crockford). Then, in this order:
  1. Refuse a code of more than **103** characters (the longest a 64-byte payload can be) before decoding.
  2. Decode, refusing any character outside the alphabet.
  3. Refuse a non-canonical code: the leftover bits after the last whole byte must be fewer than 5 and all zero. Equivalently, re-encoding the decoded bytes must give exactly the same characters.
  4. Refuse fewer than 4 bytes, or more than 64.
  5. Check the CRC (with the length byte, section 2).
  6. Check the version byte.
- Any refusal before the version check means "That code didn't work; check it and try again". A good CRC with a version other than 1 means the code needs a newer version of Do.

## 4. Carrying it

1. **Play Store link (app not installed):** `https://play.google.com/store/apps/details?id=com.evansappstudio.doapp&referrer=` + URL-encoded `sysd=<code without DO- and dashes>`. On first launch the app reads the install referrer (Google Play Install Referrer API) and looks for `sysd=`.
2. **App link (installed):** `do://import?list=<code without DO- and dashes>`.
3. **Web fallback page:** `https://do.evansappstudio.co.uk/l/<code without DO- and dashes>` shows the list with both buttons above and the typed code.
4. **Typed code:** in Do, Settings or the Catalogue tab, "Enter a code from the website".

## 5. On import (app)

- Unknown ordinals (from a newer website) are ignored with a note "Some items need a newer version of Do".
- Items not available in the person's region are skipped quietly.
- Items already added are shown as "Already added".
- The confirm screen is the picks screen: up to the free 5 pre-ticked (one per topic, as Spec 15), the rest listed unticked; nothing is added until the person confirms.
- The region and areas in the code are offered as the person's setting if they have none yet; never overwrite one they set.

## 6. Privacy

The code holds only item numbers, a region and area flags. No names, dates or reminders. The website keeps the list in the browser (localStorage) and never sends it to a server.

## 7. Examples (both sides test these)

Built from `docs/catalogue/ordinals.json` by the website encoder (`web/src/lib/listcode.js`), checked with an independent implementation, and pinned in `web/test/listcode.test.js` and `web/test/qa-listcode.test.js`. Bytes in hex; the length byte that goes into the CRC is shown separately, as it is not sent.

| | List | Payload bytes | Code | Raw (links) |
| --- | --- | --- | --- | --- |
| (a) | Empty list, region none, no areas | `01 00 00 51` | `DO-0400-0M8` | `04000M8` |
| (b) | Ordinals 0 (`home-smoke-alarm-test`) and 2 (`home-safety-switch-test`), region `AU-WA`, areas home and car | `01 02 05 05 15` | `DO-0410-A18N` | `0410A18N` |
| (c) | Highest live ordinal alone, 59 (`digital-account-recovery`), region `GB`, no areas | `01 0a 00 00 00 00 00 00 00 00 08 bf` | `DO-0450-0000-0000-0000-12ZG` | `045000000000000012ZG` |
| (d) | Highest ordinal of all, 60 (`renter-smoke-alarm-test`, retired, so the reader ignores it), region `GB` | `01 0a 00 00 00 00 00 00 00 00 10 f7` | `DO-0450-0000-0000-0000-23VG` | `045000000000000023VG` |

CRC inputs: (a) `03 01 00 00`, (b) `04 01 02 05 05`, (c) and (d) `0b` then the 11 bytes before the CRC.

Must fail ("That code didn't work"):

| Code | Why |
| --- | --- |
| `DO-0410-A18P` | Wrong CRC: (b) with its last character changed; the CRC byte reads `16`, computed `15` |
| `04000M80` | (a) plus `0`: decodes canonically to 5 bytes `01 00 00 51 00`, CRC fails |
| `04000M800` | (a) plus `00`: non-canonical (5 leftover bits) |
| `0410A18N0` | (b) plus `0`: non-canonical (5 leftover bits) |
| `0410A18N00` | (b) plus `00`: decodes canonically to 6 bytes `01 02 05 05 15 00`, CRC fails |
| `045000000000000012ZH` | (c) with a non-zero leftover bit in the last character: non-canonical |
| 104 characters: the longest valid code (below) plus `0` | Too long, refused before decoding |

The longest valid code: ordinal 479 alone, region `GB`, no areas. Payload 64 bytes: `01 0a 00`, 59 bytes of `00`, `80`, CRC `56`. Code (103 characters, raw):

`04500000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000080NG`

An encoder asked for ordinal 480 must refuse (65 bytes).

Links for (b):
- Play: `https://play.google.com/store/apps/details?id=com.evansappstudio.doapp&referrer=sysd%3D0410A18N`
- App: `do://import?list=0410A18N`
- Web: `https://do.evansappstudio.co.uk/l/0410A18N`

Typed forms that must read as (b): `do-0410-a18n`, ` do 0410 a18n `, `0410A18N`, `DO-O41O-A18N` (O to 0), `do-o410-al8n` (L to 1), `DO-0410-AI8N` (I to 1), and `\uFEFFdo\u00A00410\u3000a18n` (byte order mark, no-break space, ideographic space).

Check values:
- Plain CRC-8 (poly 0x07, init 0, no reflection, no final xor) of the ASCII bytes `123456789` is `f4`.
- The list check byte (section 2 framing) of the 9 bytes `123456789` is `d5`: plain CRC-8 of `09 31 32 33 34 35 36 37 38 39`.

The website treats a version byte other than 1 (with a valid CRC) as "needs a newer version of Do", not as a CRC failure.

## Revisions

- **2 Dec 2026 (AWST), still version 1** (nothing was live). Spec 16 QA found that adding `0` or `00` to a valid code could still pass the CRC and read as a different list (for example the old (a) code `04000TR0` read as five real jobs). Changed: the CRC now covers a leading length byte (section 2); payloads are at most 64 bytes and codes at most 103 characters (section 3); non-canonical codes are refused (section 3); all Unicode whitespace is ignored when reading (section 3). Every example in section 7 was recomputed. Codes made before this change (`DO-0400-0TR`, `DO-0410-A1CT`, `DO-0450-0000-0000-0000-12Z0`, `DO-0450-0000-0000-0000-23V0`) no longer read.
- **2 Dec 2026 (AWST), clarified (no format change).** Section 3 now names the exact characters ignored when reading, so both readers match. The check is still 8 bits: a code with one extra character never reads, but roughly 1 in 256 codes damaged in other ways (for example two extra characters, about 1 in 8,000 random endings) can still read as some list. That is accepted: codes are short to type, and nothing is added until the person confirms the list on Do's picks screen, which is the final check.

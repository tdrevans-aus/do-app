# "My list" format: website to Do app

Version 2, 2 Dec 2026 (AWST), from Spec 17 section C (see Revisions at the end). Shared by the website (`web/`) and the app (Spec 16, Spec 17). Both must follow this exactly; tests on both sides use the examples in section 7. Version 1 is retired: nothing was live, and a version 1 code now reads as "That code didn't work".

The reference implementation is `docs/catalogue/listcode_v2.py` (Python, standard library only), with its tests in `docs/catalogue/test_listcode_v2.py`. Every example in section 7 was computed with it.

## 1. Stable numbers

### Item ordinals

- `docs/catalogue/ordinals.json` maps each catalogue item id to a small integer, its **ordinal**: `{ "home-smoke-alarm-test": 0, ... }`.
- **Append-only.** A new item gets the next unused number. An ordinal is never changed or reused, even if its item is removed or merged (keep the entry, and list the id in `retired`).
- `convert_sysd.py` reads it, fails if any catalogue item lacks an ordinal or two items share one, and writes each item's `ordinal` into the asset.
- File shape: `{ "format": 1, "note": "...", "ordinals": { "<item id>": <ordinal>, ... }, "retired": ["renter-smoke-alarm-test"] }`. Ordinals 0 to 59 are the asset's 60 items in file order; 60 is `renter-smoke-alarm-test` (retired).

### Frequency indexes

- `docs/catalogue/frequencies.json` is the shared frequency table: `{ "format": 1, "note": "...", "frequencies": [ { "index": 0, "key": "week", "every": 1, "unit": "WEEK", "label": "Every week" }, ... ] }`.
- **Append-only**, like ordinals. Indexes run 0, 1, 2 ... with no gaps; an index or key is never changed or reused. At most 128 entries (7 bits).
- Today: 0 `week`, 1 `2weeks`, 2 `month`, 3 `2months`, 4 `3months`, 5 `4months`, 6 `6months`, 7 `year`, 8 `2years`, 9 `3years`, 10 `5years`, 11 `10years`.
- Each catalogue item has `every` (its default key) and `choices` (3 to 5 keys, the default among them). `convert_sysd.py` checks the file and every key the catalogue uses.

## 2. Payload (bytes)

| Byte | Meaning |
| --- | --- |
| 0 | Format version, `2` |
| 1 | Areas picked, bit flags: bit0 home, bit1 renter, bit2 car, bit3 kids, bit4 pets, bit5 health, bit6 money, bit7 digital (0 = not given) |
| 2 | Bitmap length `L` in bytes, 0 to 60 |
| 3 .. 2+L | Item bitmap: bit `k` (byte `3 + k / 8`, bit `k % 8`, least significant first) set when the item with ordinal `k` is on the list. Trailing zero bytes are dropped, so `L` is minimal: when `L` is not 0, the last bitmap byte is not 0. |
| then | Frequency choices, 2 bytes each, only for items on the list whose choice is not the default: a 16-bit big-endian word, the 9-bit ordinal in the high bits and the 7-bit frequency index (section 1) in the low bits (`word = ordinal * 128 + index`). Sorted by ordinal, smallest first, no ordinal twice, and every ordinal must be on the list (its bit set). |
| n-1 | Check byte: CRC-8 (polynomial 0x07, init 0x00, no reflection, no final xor) over one extra leading byte equal to `n-1` (the payload length without the CRC), followed by bytes 0 .. n-2. The length byte is not sent. |

- The payload is at most **96 bytes**, CRC included. An encoder must not produce a longer one; it refuses the list instead. Ordinals run 0 to 479 (60 bitmap bytes).
- Typical lists stay short, because most people keep the defaults: a list with no changed choices is the same size as in version 1 (the region byte is gone and the length byte is new). Each changed choice adds 2 bytes. With the full 60-byte bitmap there is room for 16 choices; with today's 150 live items (ordinals 0-59 and 61-150, 19 bitmap bytes), 36.
- An encoder leaves out a choice equal to the item's default. A reader does not have to check that (it needs the catalogue to know), and treats such a choice as the default anyway.
- Why the length byte: with init 0 and no final xor, a plain CRC-8 over a payload that ends in its own CRC is 0, so adding `0` or `00` to a valid code still checked out and read as a different list. Folding the length in makes each length check differently.

## 3. Text form (the code)

- Crockford base32 of the payload bytes (alphabet `0123456789ABCDEFGHJKMNPQRSTVWXYZ`, no padding, most significant bit first), uppercase.
- Shown to people as `DO-` plus groups of 4 characters joined by `-`, for example `DO-082G-21BD`.
- When reading a typed code: ignore case, dashes (`-`), underscores (`_`) and exactly these spacing characters: U+0009 to U+000D, U+0020, U+00A0, U+1680, U+2000 to U+200B, U+2028, U+2029, U+202F, U+205F, U+3000 and U+FEFF (this is JavaScript's `\s` plus U+200B zero width space; the app must use this list, not its own idea of whitespace), drop a leading `DO`, map `I` and `L` to `1` and `O` to `0` (Crockford). Then, in this order:
  1. Refuse a code of more than **154** characters (the longest a 96-byte payload can be) before decoding.
  2. Decode, refusing any character outside the alphabet.
  3. Refuse a non-canonical code: the leftover bits after the last whole byte must be fewer than 5 and all zero. Equivalently, re-encoding the decoded bytes must give exactly the same characters.
  4. Refuse fewer than 4 bytes, or more than 96.
  5. Check the CRC (with the length byte, section 2).
  6. Check the version byte: 2 reads on; 0 or 1 (a retired version 1 code) is refused like a bad code; 3 or more means the code needs a newer version of Do.
  7. Check the structure (section 2): `L` is at most 60 and the bitmap fits; `L` is minimal; the bytes after the bitmap come in pairs; the choices are sorted by ordinal with no repeats; each choice's ordinal is on the list.
- Any refusal except a version of 3 or more means "That code didn't work; check it and try again". A good CRC with a version of 3 or more means the code needs a newer version of Do.
- Only canonical codes read: one list has exactly one code (areas, bitmap and choices fully decide the bytes).

## 4. Carrying it

1. **Play Store link (app not installed):** `https://play.google.com/store/apps/details?id=com.evansappstudio.doapp&referrer=` + URL-encoded `sysd=<code without DO- and dashes>`. On first launch the app reads the install referrer (Google Play Install Referrer API) and looks for `sysd=`.
2. **App link (installed):** `do://import?list=<code without DO- and dashes>`.
3. **Web fallback page:** `https://do.evansappstudio.co.uk/l/<code without DO- and dashes>` shows the list with both buttons above and the typed code.
4. **Typed code:** in Do, Settings or the Catalogue tab, "Enter a code from the website".

## 5. On import (app)

- Unknown ordinals (from a newer website) are ignored with a note "Some items need a newer version of Do". Retired ordinals, and any choice for them, are ignored quietly.
- Items already added are shown as "Already added".
- **Frequency choices:** each item on the list uses the frequency the code carries for it, or its default (`every`) when the code carries none. A frequency index the app's table does not know, or a key that is not among that item's `choices`, falls back to the default without a message.
- The confirm screen is the picks screen (Spec 15 and Spec 17); nothing is added until the person confirms.
- The areas in the code are offered as the person's setting if they have none yet; never overwrite ones they set.
- There is no region: the code carries no place, and nothing is hidden by place.

## 6. Privacy

The code holds only item numbers, how often for each changed item, and area flags. No names, dates, places or reminders. The website keeps the list in the browser (localStorage) and never sends it to a server.

## 7. Examples (both sides test these)

Computed with `docs/catalogue/listcode_v2.py` and pinned byte for byte in `docs/catalogue/test_listcode_v2.py`, `web/test/listcode.test.js`, `web/test/qa-listcode.test.js`, the app's `ListCodeV2Test.kt` and QA's parity fixture (`app/src/test/resources/qa16/`). Bytes in hex; the length byte that goes into the CRC is shown separately, as it is not sent.

| | List | Payload bytes | Code | Raw (links) |
| --- | --- | --- | --- | --- |
| (a) | Empty list, no areas | `02 00 00 ec` | `DO-0800-1V0` | `08001V0` |
| (b) | Ordinals 0 (`home-smoke-alarm-test`) and 2 (`home-safety-switch-test`), areas home and car, no choices | `02 05 01 05 6d` | `DO-082G-21BD` | `082G21BD` |
| (c) | As (b), with ordinal 0 set to `3months` (index 4; its default is `month`) | `02 05 01 05 00 04 b9` | `DO-082G-2180-0JWG` | `082G21800JWG` |
| (d) | Highest live ordinal, 59 (`digital-account-recovery`), set to `2years` (index 8; its default is `year`), no areas | `02 00 08 00 00 00 00 00 00 00 08 1d 88 cc` | `DO-0800-G000-0000-0000-10ER-HK0` | `0800G0000000000010ERHK0` |
| (e) | Highest ordinal of all, 60 (`renter-smoke-alarm-test`, retired, so the reader ignores it and its choice), set to `3months` (index 4) | `02 00 08 00 00 00 00 00 00 00 10 1e 04 ad` | `DO-0800-G000-0000-0000-20F0-9B8` | `0800G0000000000020F09B8` |

CRC inputs: (a) `03 02 00 00`, (b) `04 02 05 01 05`, (c) `06 02 05 01 05 00 04`, (d) and (e) `0d` then the 13 bytes before the CRC.

Choice words: (c) ordinal 0, index 4: `0 * 128 + 4 = 0x0004`, bytes `00 04`. (d) ordinal 59, index 8: `59 * 128 + 8 = 7560 = 0x1d88`. (e) ordinal 60, index 4: `0x1e04`.

The longest valid code: ordinals 464 to 479 (no areas), each with a choice whose index is its ordinal minus 464 (0 to 15). Payload 96 bytes: `02 00 3c`, 58 bytes of `00`, `ff ff`, then the 16 choice words `e8 00 e8 81 e9 02 e9 83 ea 04 ea 85 eb 06 eb 87 ec 08 ec 89 ed 0a ed 8b ee 0c ee 8d ef 0e ef 8f`, CRC `52`. Code (154 characters, raw):

`0803R000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000003ZZZT00X20YJ0Q9GFN09TM5XC3EQ1ZC13P8KV8AXP5YW37EHQQGXVWFA8`

An encoder asked for ordinal 480, a frequency index over 127, a choice for an item not on the list, or a list over 96 bytes (for example 17 choices with the full bitmap) must refuse.

Must fail ("That code didn't work"). The error names are the reference decoder's.

| Code | Error | Why |
| --- | --- | --- |
| `0410A18N` | old | A version 1 code (version 1's example (b)): good check byte, version byte 1 |
| `04000M8` | old | Version 1's example (a), the shortest version 1 shape: good check byte, version byte 1 |
| `082G21BZ` | crc | (b) with its last character changed: wrong check byte |
| `082G21BD0` | noncanonical | (b) plus `0`: 5 leftover bits |
| `082G21BD00` | crc | (b) plus `00`: decodes canonically to 6 bytes, check byte fails |
| `082G20810G3G` | format | A choice for an item not on the list: only ordinal 0 is on the list (`02 05 01 01`); the choice `01 04` names ordinal 2 |
| `082G21810G008A0` | format | Choices not sorted: ordinal 2's choice (`01 04`) before ordinal 0's (`00 04`) |
| `082G21800G00CC0` | format | A repeated choice: ordinal 0 twice (`00 04 00 06`) |
| `082G4180J0` | format | Bitmap length not minimal: `L` is 2 and its last byte is zero (`02 05 02 05 00`) |
| `082GG1EG` | format | Bitmap length 8, but only 1 bitmap byte follows (`02 05 08 05`) |
| `082G21805M` | format | An odd number of choice bytes (`02 05 01 05 00`) |
| `0803T00000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000009S` | format | Bitmap length 61, over the limit of 60 |
| `0803R000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000003ZZZT00X20YJ0Q9GFN09TM5XC3EQ1ZC13P8KV8AXP5YW37EHQQGXVWFA80` | long | 155 characters: the longest valid code plus `0`, refused before decoding |

Every version 1 code from the 2 Dec revision also fails: `DO-0400-0M8`, `DO-0410-A18N`, `DO-0450-0000-0000-0000-12ZG`, `DO-0450-0000-0000-0000-23VG`, and version 1's longest code.

A code with a good CRC and version 3 or more (for example the payload `03 00 00` plus its check byte) is "needs a newer version of Do", not a bad code.

Links for (b):
- Play: `https://play.google.com/store/apps/details?id=com.evansappstudio.doapp&referrer=sysd%3D082G21BD`
- App: `do://import?list=082G21BD`
- Web: `https://do.evansappstudio.co.uk/l/082G21BD`

Typed forms that must read as (b): `do-082g-21bd`, ` do 082g 21bd `, `082G21BD`, `DO-O82G-21BD` (O to 0), `082g2lbd` (L to 1), `082G2IBD` (I to 1), `DO_082G_21BD`, and `\uFEFFdo\u00A0082g\u300021bd` (byte order mark, no-break space, ideographic space).

Check values:
- Plain CRC-8 (poly 0x07, init 0, no reflection, no final xor) of the ASCII bytes `123456789` is `f4`.
- The list check byte (section 2 framing) of the 9 bytes `123456789` is `d5`: plain CRC-8 of `09 31 32 33 34 35 36 37 38 39`.

## Revisions

- **2 Dec 2026 (AWST), version 2** (Spec 17 section C; nothing was live). No location: the region byte and the region index table are gone (Tim's decision of 2 Dec 2026, `docs/decisions/2026-12-02-no-location-choose-frequency-us-first.md`). Byte 2 is now the bitmap length, and frequency choices follow the bitmap (section 2), using the new shared table `docs/catalogue/frequencies.json` (section 1). The payload limit rises from 64 to 96 bytes and the code limit from 103 to 154 characters. Version 1 is retired: a version 1 code with a good check byte now reads as "That code didn't work", not "needs a newer version". Kept from the 2 Dec revisions of version 1: the CRC over a leading length byte, the exact list of ignored characters, canonical codes only, and the typed forms. Every example in section 7 is new, computed with `docs/catalogue/listcode_v2.py`.
- **2 Dec 2026 (AWST), version 1, clarified (no format change).** Section 3 named the exact characters ignored when reading, so both readers match. The check is still 8 bits: a code with one extra character never reads, but roughly 1 in 256 codes damaged in other ways (for example two extra characters, about 1 in 8,000 random endings) can still read as some list. That is accepted: codes are short to type, and nothing is added until the person confirms the list on Do's picks screen, which is the final check. Version 2 keeps this.
- **2 Dec 2026 (AWST), version 1 revised** (nothing was live). Spec 16 QA found that adding `0` or `00` to a valid code could still pass the CRC and read as a different list. The CRC then covered a leading length byte; payloads were at most 64 bytes and codes at most 103 characters; non-canonical codes were refused; all Unicode whitespace was ignored when reading.

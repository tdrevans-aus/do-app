# "My list" format: website to Do app

Version 1, 1 Dec 2026 (AWST). Shared by the website (`web/`) and the app (Spec 16). Both must follow this exactly; tests on both sides use the examples at the end.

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
| n-1 | CRC-8 (polynomial 0x07, init 0x00, no reflection, no final xor) over bytes 0 .. n-2 |

Region indexes: 0 none or unknown (global wording only), 1 `AU`, 2 `AU-WA`, 3 `AU-NSW`, 4 `AU-VIC`, 5 `AU-QLD`, 6 `AU-SA`, 7 `AU-TAS`, 8 `AU-ACT`, 9 `AU-NT`, 10 `GB`, 11 `US`, 12 `NZ`, 13 `CA`, 14 `IE`. Append-only like ordinals.

## 3. Text form (the code)

- Crockford base32 of the payload bytes (alphabet `0123456789ABCDEFGHJKMNPQRSTVWXYZ`, no padding, most significant bit first), uppercase.
- Shown to people as `DO-` plus groups of 4 characters joined by `-`, for example `DO-0G2C-...`.
- When reading a typed code: ignore case, spaces and dashes, drop a leading `DO`, map `I` and `L` to `1` and `O` to `0` (Crockford), then decode and check the CRC. A wrong CRC means "That code didn't work; check it and try again".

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

Built from `docs/catalogue/ordinals.json` by the website encoder (`web/src/lib/listcode.js`) and pinned in `web/test/listcode.test.js`. Bytes in hex.

| | List | Payload bytes | Code | Raw (links) |
| --- | --- | --- | --- | --- |
| (a) | Empty list, region none, no areas | `01 00 00 6b` | `DO-0400-0TR` | `04000TR` |
| (b) | Ordinals 0 (`home-smoke-alarm-test`) and 2 (`home-safety-switch-test`), region `AU-WA`, areas home and car | `01 02 05 05 9a` | `DO-0410-A1CT` | `0410A1CT` |
| (c) | Highest live ordinal alone, 59 (`digital-account-recovery`), region `GB`, no areas | `01 0a 00 00 00 00 00 00 00 00 08 be` | `DO-0450-0000-0000-0000-12Z0` | `045000000000000012Z0` |
| (d) | Highest ordinal of all, 60 (`renter-smoke-alarm-test`, retired, so the reader ignores it), region `GB` | `01 0a 00 00 00 00 00 00 00 00 10 f6` | `DO-0450-0000-0000-0000-23V0` | `045000000000000023V0` |
| Wrong CRC | (b) with its last character changed: CRC byte reads `9b`, computed `9a` | | `DO-0410-A1CV` | `0410A1CV` |

Links for (b):
- Play: `https://play.google.com/store/apps/details?id=com.evansappstudio.doapp&referrer=sysd%3D0410A1CT`
- App: `do://import?list=0410A1CT`
- Web: `https://do.evansappstudio.co.uk/l/0410A1CT`

Typed forms that must read as (b): `do-0410-a1ct`, ` do 0410 a1ct `, `0410A1CT`, `DO-O41O-AICT` (O to 0, I to 1), `do-o410-alct` (L to 1).

Check values: CRC-8 of the ASCII bytes `123456789` is `f4`. The website treats a version byte other than 1 (with a valid CRC) as "needs a newer version of Do", not as a CRC failure.

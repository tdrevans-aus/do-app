# Spec 21: Pick any interval (list code version 3)

Owner: Gareth (app). Website: Claude (`web/`). Decision: Tim. Status: **draft for Gareth, 7 December 2026 (AWST).**

Sources:
- Tim, 5 December 2026, on the website's frequency slider: "It's a low quality tri-state widget instead of a genuine slider widget that lets you pick whatever interval you like… The goal would be to let them put pretty much any interval they like."
- Tim tried a prototype on the dentist and eye test pages and is happy with it (5 December 2026).
- Tim, 7 December 2026: write the app side for Gareth, and go ahead with the website.

Builds on `docs/web/LIST-FORMAT.md` version 2 and Spec 17 section C. Customer-facing copy is US English.

## 1. Goal

A person chooses how often for each job: "Every [1 to 99] [days / weeks / months / years]". The catalogue's default (`every`) is shown as the recommended interval. Whatever they pick reaches Do through the list code.

Today the code carries an index into `frequencies.json`, and the app accepts it only when it is one of that job's 3 to 5 `choices`. Any other interval cannot travel.

## 2. The website (Claude, being built now)

- Every repeating job gets the new control in place of the slider: a number box, a unit menu, "Recommended" under the default, and "Recommended: every 6 months" plus **Use recommended** when the person picks something else.
- Until the app reads version 3, the website keeps writing version 2 codes. An interval that is one of the job's `choices` goes in the code as now. Any other interval stays on the website, and the control says so: "Do can't take this interval from a list yet, so it starts at every 6 months and you can change it in the app."
- Once the app ships the version 3 reader, the website switches its encoder (section 5) and that note goes away.

## 3. List code version 3

Version 3 is version 2 with one change: **a frequency choice carries the interval itself.** Areas, bitmap, CRC (with the length byte), base32, typed forms, the 96-byte and 154-character limits, and canonical codes are all unchanged.

| Byte | Meaning |
| --- | --- |
| 0 | Format version, `3` |
| 1, 2, bitmap | As version 2 |
| then | Choices, **3 bytes each**, only for items on the list whose interval is not their default. Each is a 24-bit big-endian word, `ordinal * 512 + unit * 128 + every`: the 9-bit ordinal, then a 2-bit unit (0 DAY, 1 WEEK, 2 MONTH, 3 YEAR), then a 7-bit `every` from 1 to 99. The top 6 bits are always 0. Sorted by ordinal, no ordinal twice, and every ordinal must be on the list. |
| n-1 | Check byte, as version 2 |

A reader refuses a version 3 code ("That code didn't work") when:
- the choice bytes are not a multiple of 3;
- a word's top 6 bits are not 0;
- `every` is 0 or over 99;
- or the version 2 rules are broken (sorting, repeats, an ordinal not on the list, the bitmap).

Size: each choice costs 3 bytes instead of 2. With today's 150 items (a 19-byte bitmap) a code holds 24 changed intervals. With the full 60-byte bitmap it holds 10.

## 4. The app (Gareth)

1. **Read version 3** in `ListCode.kt`, alongside version 2. Version 2 codes keep working exactly as now. A code of version 4 or more is "needs a newer version of Do". (Today's app already says that for version 3, so old installs fail safely.)
2. **On import**, each item uses the carried interval, or its default when none is carried. An interval equal to the default is the default. The app uses it as is: no rounding to the table, and no check against `choices`. Repeat-from, alert level, needs-date and the rest still come from the catalogue.
3. **Picks screen** (optional, Gareth's call): the same "Every [n] [unit]" control with "Recommended", so the app and website match. If it stays a slider, a carried interval that isn't a stop on it should still show, for example as an extra stop.
4. **Tests:** the examples below byte for byte, the must-fail list, and "a version 2 reader reports `version` for every version 3 example".

`RepeatUnit` already has DAY, WEEK, MONTH and YEAR, so no data model change should be needed.

## 5. Rollout

1. The app ships the version 3 reader.
2. Tim decides when enough people have updated. Then the website encoder writes **version 2 when every changed interval is one of its job's `choices`**, and **version 3 only when at least one is not**. Lists that fit version 2 keep working on older installs.
3. `docs/web/LIST-FORMAT.md` gets a version 3 section and a revision note, and `frequencies.json` stays as it is (the catalogue's `every` and `choices` still use it).

## 6. Reference implementation and examples

- `docs/catalogue/listcode_v3.py` (standard library only; reuses `listcode_v2.py`).
- Tests: `python3 docs/catalogue/test_listcode_v3.py`.
- Print the examples with `python3 docs/catalogue/listcode_v3.py --examples`.

| | List | Payload bytes | Code | Raw (links) |
| --- | --- | --- | --- | --- |
| (f) | Ordinals 0 and 2, areas home and car, ordinal 0 every 10 days | `03 05 01 05 00 00 0a 88` | `DO-0C2G-2180-0058-G` | `0C2G21800058G` |
| (g) | As (f), with ordinal 0 every 4 months and ordinal 2 every 3 weeks | `03 05 01 05 00 01 04 00 04 83 b3` | `DO-0C2G-2180-0420-0143-PC` | `0C2G218004200143PC` |
| (h) | Ordinal 149, every 99 years, no areas | `03 00 13`, 18 bytes of `00`, `20 01 2b e3 26` | `DO-0C01-6000-0000-0000-0000-0000-0000-0000-00G0-2AZ3-4R` | `0C01600000000000000000000000000000G02AZ34R` |
| (i) | Version 3 with no choices (a reader accepts it; the encoder uses version 2 for this) | `03 05 01 05 7b` | `DO-0C2G-21BV` | `0C2G21BV` |

Choice words:
- (f) ordinal 0, DAY, 10: `0x00000a`.
- (g) ordinal 0, MONTH, 4: `0x000104`; ordinal 2, WEEK, 3: `2 * 512 + 128 + 3 = 0x000483`.
- (h) ordinal 149, YEAR, 99: `149 * 512 + 384 + 99 = 0x012be3`.

Must fail:

| Code | Error | Why |
| --- | --- | --- |
| `0C2G2180000BW` | format | every 0 |
| `0C2G218001J8A` | format | every 100, over 99 |
| `0C2G218400526` | format | the word's top 6 bits are not 0 |
| `0C2G2180005027R` | format | choice bytes not in threes |
| `0C2G20840057P` | format | a choice for ordinal 2, which is not on the list |
| `0C2G2184061G008APC` | format | choices not sorted |
| `0C2G21800050000BY0` | format | ordinal 0 twice |
| `0G00148` | version | version 4: needs a newer version of Do |

## 7. Acceptance tests

1. **AT-1.** The app decodes (f), (g), (h) and (i) to the lists above. It refuses each must-fail code with the right message.
2. **AT-2.** Every version 2 example in `LIST-FORMAT.md` section 7 still imports exactly as before.
3. **AT-3.** Importing (g) adds `home-smoke-alarm-test` repeating every 4 months and `home-safety-switch-test` every 3 weeks, with nothing else changed.
4. **AT-4.** On the website, picking every 4 months for the dentist and sending the list gives the same interval in Do (after the switch in section 5).
5. **AT-5.** Before that switch, the website never writes a version 3 code.

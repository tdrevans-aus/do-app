# Spec 17: No location, choose how often, US first (draft)

Owner: Gareth (PM). Build: a Claude build agent (app) and the website builder. QA: a Claude test agent, then Mark on the phone. Status: **draft by Claude, 2 Dec 2026 (AWST)**, from Tim's decision of 2 Dec 2026: `docs/decisions/2026-12-02-no-location-choose-frequency-us-first.md`. Builds on Spec 16 (`do/spec-16-list-import-voice`) and the website branch (`web/sysd-site`). Tim said go on 2 Dec 2026. Also covers Tim's 2 Dec pricing change (catalogue always free) and three website fixes.

Sources: the decision record above; `specs/15-catalogue-v2.md`; `specs/16-list-import-and-voice.md`; `docs/web/LIST-FORMAT.md` (version 1, to be replaced by version 2 here); `docs/catalogue/` (converter, ordinals).

## 1. Goal

1. Do and the website never ask, or work out, where someone lives. One sound default per job, worded to work anywhere, US first when in doubt.
2. People choose how often each catalogue job repeats, on the website and in the app, with the recommendation shown gently.
3. Less to maintain: no per-place rules, just a few example source links per topic.

## 2. Scope

### A. Catalogue (schema 3)
1. Remove the `localRules` overlay, `rulesVary`, and all region availability and hiding. Keep the jobs, topics, areas, `preTick`, `needsDate` and ordinals (append-only; no ordinal is reused).
2. Each item gets:
   - `every`: the default frequency, a key from the frequency table (section C).
   - `choices`: 3 to 5 keys from the table, including the default, in order from most to least often.
   - `recommendNote` (optional, safety jobs only): one short line, for example "Most fire services say monthly."
3. Each topic gets `sources`: 2 or 3 example links with a short label, US first, then others where useful, and one line "Advice varies by place; check your local [fire service / health service / ...]." No per-place rule notes.
4. **Content pass** (the builder drafts, Tim and Gareth review): every title, "how" and "why" in US English; wording that works anywhere (for example "car registration", "retirement savings (401(k), pension or super)", "if termites are a risk where you live"); defaults set to a reasonable middle, US advice when in doubt; no emergency numbers ("call emergency services"); safety wording from Spec 15 kept. List every change in a review table: old text, new text, why.
5. `convert_sysd.py` validates: every item has `every` and `choices` with the default among them; every key is in the table; every topic has at least one source; no text contains an emergency number or the words "rego" or "Using ... rules".

### B. App
1. Remove region from the time zone, the region setting, the "Using ... rules" line, region-based hiding, and the region offer on import. Leave settings data written by older builds alone when reading it (no crash), and stop using it.
2. **Picks screen, import screen, and first-run steps 3 and 4:** each item shows its frequency ("Every month") as a tappable chip. Tapping it offers the item's `choices`. The `recommendNote` appears under the choices when one other than the default is picked. The chosen frequency is what gets saved.
3. **Edit** already changes how often a reminder repeats; no change apart from US English.
4. **Import** applies the frequency choices carried in the list code (section C). A key the app doesn't know, or one that isn't among that item's choices, falls back to the default without a message.
5. **US English** for all customer-facing strings (the default `values/` resources), the catalogue asset and notification text. Australian English stays in code comments and docs. Update the tests that pin wording (for example "Tyres") to the new text; don't delete them.
6. Adds still go through `ReminderCommands` with the catalogue origin, exactly as Spec 15 and 16.

### C. List code, version 2 (`docs/web/LIST-FORMAT.md`)
Nothing is live, so version 1 is retired: a version 1 code reads as "That code didn't work". Version 2 keeps the base32 text form, typed-code rules, ignored characters, canonical rule and the CRC over a leading length byte from the 2 Dec revision. Payload:

| Byte | Meaning |
| --- | --- |
| 0 | Format version, `2` |
| 1 | Areas picked, bit flags as version 1 (0 = not given) |
| 2 | Bitmap length L in bytes (0 to 60) |
| 3 .. 2+L | Item bitmap, as version 1 (ordinal k is bit k % 8 of byte 3 + k / 8). Trailing zero bytes dropped, so L is minimal. |
| then | Frequency choices, 2 bytes each, only for items on the list whose choice isn't the default: 9-bit ordinal (high bits) and 7-bit frequency key index (low bits), big-endian, sorted by ordinal, no repeats |
| last | CRC-8 as the 2 Dec revision |

- Payload at most 96 bytes, so codes are at most 154 characters (update the length limit). Typical lists stay short because most people keep the defaults.
- **Frequency table** (shared, append-only, in `docs/catalogue/frequencies.json`, index: key): 0 `week`, 1 `2weeks`, 2 `month`, 3 `2months`, 4 `3months`, 5 `4months`, 6 `6months`, 7 `year`, 8 `2years`, 9 `3years`, 10 `5years`, 11 `10years`. Both sides read this file; the converter checks it.
- The website builder writes LIST-FORMAT version 2 with recomputed examples (empty list; two items with no choices; two items, one with a non-default choice; the highest ordinal with a choice; must-fail codes including a version 1 code, a choice for an item not in the bitmap, unsorted or repeated choices, and a too-long code). The app pins the same examples byte for byte. QA's parity generator is updated to version 2.

### D. Website
1. Remove the region picker, the "Where you live" panel, region notes and region-based hiding. Keep the areas question ("What do you look after?").
2. Topic pages: show the default ("Every month") and a "Sources" section with the example links and the "check your local ..." line. Keep the FAQ data consistent with what's visible.
3. My list: each job has a "how often" choice from its `choices`, defaulting to `every`. `recommendNote` is shown when a less-often choice is picked. Choices are kept in the stored list (localStorage, try/catch as now) and carried in the list code.
4. US English throughout. Prices: say "Free for 5 active reminders. Unlimited: see Google Play for your price", or show US dollars once Tim sets them; never A$ by default.
5. Remove the `regions.js` module and the region index table; the `/l/` page no longer shows "Set up for ...".

### E. Catalogue always free; cap is 5 of your own Dos
1. A reminder created with `ReminderSource.CATALOGUE` (any path: picks, Catalogue tab, Today card, typing suggestion, import) does not count towards the free limit. Everything else counts as now (typed, share, widget, tile, voice, deep link, assistants).
2. Store which reminders are catalogue jobs on the reminder (schema change if needed; a Room migration with tests). Existing reminders whose origin shows the catalogue count as catalogue jobs.
3. **Renaming makes it yours:** when the title of a catalogue job is changed in Edit, show "This becomes one of your own Dos and counts towards your free 5" before saving. If saving would go over the limit for a free user, the paywall opens (Keep as it was / Unlock). Changing how often, the date, notes or alert level never changes it. Undo restores catalogue status. Record the change in the event log.
4. Remove the free-slot pre-tick cap from picks, import and first run: pre-ticking follows Spec 15's rule (one lead per topic, `preTick` only) with no limit of 5; "Keep 5 for free" disappears from the catalogue flows. The paywall no longer appears in catalogue flows at all.
5. The restore rule (27 Nov) still applies, counting only own Dos. Backups, Do Cloud mirror and assistant counts: catalogue jobs never count; check every place the limit is computed (`FreeTier`, cloud server limit checks, Spec 13 contract) and make them agree; update `cloud/CONTRACT.md` if the server counts.
6. Copy: the paywall and Settings say "5 of your own Dos free. Stuff You Should Do is always free." (US English.)

### F. Website fixes (Tim, 2 Dec)
1. The home page "Build my list in 30 seconds" button stands apart from the search box: its own row or section with clear space, a different style from the search button, and not visually attached to the field.
2. The step pills (1. What you look after, 2. Your suggestions, 3. Send to Do) are real navigation: steps already reached are links or buttons that go back to that step (keyboard and screen reader friendly, `aria-current="step"` on the current one); steps not reached yet are shown but disabled.
3. Sharing: a "Share" button with the standard share icon (an inline SVG, no icon library) that uses the Web Share API where available (title, text, the `/l/` link) and falls back to copying the link with a "Link copied" confirmation. Keep "Copy code".
4. Remove every mention of the free limit and the pre-tick limit from the website ("so we pre-tick up to 5", "Free for 5", and so on). The home page pricing section says "Stuff You Should Do is always free. Your own reminders: 5 free, or go Unlimited."

## 3. Out of scope
Tailoring suggestions by location (later, maybe). Other languages or `en-AU` / `en-GB` text. iPhone. Any server. Custom frequencies beyond an item's choices on the website (the app's Edit already allows any repeat).

## 4. Acceptance tests
Host (unit, Robolectric, website tests; CI):
1. Catalogue: schema 3 validates; every item has `every` and `choices` including it; every topic has a source; no emergency numbers, "rego" or region rules anywhere; ordinals unchanged.
2. No region code left: no region setting, no time-zone lookup, no "Using ... rules" string, and the website has no region picker (tests search the code and the built pages).
3. Picks, import and first run: the chip shows the default; choosing another saves it; the note appears for a less-often choice on a safety job; nothing is saved without confirm.
4. List code version 2: the examples decode and encode byte for byte on both sides; must-fail codes fail; version 1 codes fail; unknown or invalid choices fall back to the default; the parity fixture agrees on both sides.
5. Website: My list choices persist across reloads and carry into the code; the `/l/` page shows the chosen frequencies; axe clean; no broken links; no region text.
6. US English: tests that pinned Australian wording now pin the US wording; a check fails if "tyre", "colour" or "rego" appears in customer-facing text.
7. Catalogue jobs never count: a free user can add 40 catalogue jobs and 5 own Dos; the 6th own Do opens the paywall; renaming a catalogue job asks first and then counts; changing its frequency doesn't; Undo restores it; the server limit agrees.
8. Website fixes: the build-list button is separate from search (screenshot and DOM check); each reached step pill navigates back; Share calls `navigator.share` when present and copies otherwise; no page mentions a limit of 5 apart from the pricing line.
9. Existing tests pass; CI green (debug, SCHEDULE, release); website build, links, e2e and QA browser tests pass.

Phone (Mark with Tim): pick smoke alarms on the website, choose every 3 months, open the list in Do, confirm, and check the reminder repeats every 3 months; change it in Edit.

## 5. Calls (Claude's defaults for Gareth)
1. Version 2 list code, version 1 retired (nothing live).
2. Frequency choices are a fixed list per item, not free entry, on the website and picks screens.
3. Safety jobs allow less-often choices, with one gentle line, no warning dialog.
4. US English is the default text for the app and website; Australian English stays for internal docs.
5. Areas stay; only location goes.
6. Catalogue status is a flag on the reminder, lost only by renaming the title.

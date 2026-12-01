# Spec 16: List import from the website, and voice add (draft)

Owner: Gareth (PM). Build: a Claude build agent. QA: a Claude test agent, then Mark on the phone. Status: **draft by Claude, 1 Dec 2026 (AWST)**, from Tim's decisions of 1 Dec 2026 (the website builds a personal Stuff You Should Do list that carries into Do; voice was recommended to Tim as the first step towards "AI chat", and Tim asked Claude to keep building overnight without further questions). Builds on Spec 15 (`do/spec-15-catalogue-v2`).
Sources: `docs/web/LIST-FORMAT.md` (on branch `web/sysd-site`; the shared format, binding for both sides), `specs/15-catalogue-v2.md`, `specs/12-capture-surfaces.md` (the `do://` link handling), `specs/11-stuff-you-should-do.md` (picks screen), Android documentation for the Google Play Install Referrer library and `RecognizerIntent` (the builder confirms current APIs).

## 1. Goal
1. Someone who builds a list on the website gets that list in Do: through the Play install link on first launch, through a `do://import` link if Do is already installed, or by typing the code. They confirm on the familiar picks screen; nothing is added without a tap, and the free limit of 5 still applies.
2. A microphone button on Add lets people say a reminder instead of typing it, using the phone's own speech recognition, fed into the existing natural-language parser.

## 2. Scope

### A. Stable item numbers
- Copy `docs/catalogue/ordinals.json` from the website branch (`web/sysd-site`) if it exists there; otherwise create it per LIST-FORMAT section 1. `convert_sysd.py` reads it, fails if any item lacks an ordinal or two share one, and writes `ordinal` into each asset item. Bump nothing else.

### B. Decoder (pure Kotlin, on CorePurityTest's list)
- Decode the code text per LIST-FORMAT sections 2 and 3: normalise (case, spaces, dashes, `DO` prefix, Crockford I/L/O), base32 decode, check CRC-8, read version, region index, area flags and the item bitmap. Unknown version: refuse with a clear error. Also an encoder (for tests and a future "share my list").
- Map ordinals to catalogue items; collect unknown ordinals and region-unavailable items separately.

### C. Getting the code
1. **Install referrer:** on first launch (once only, remembered), read the Google Play install referrer with the Play Install Referrer library; if it holds `sysd=<code>`, start the import. Failures and non-Play installs are silent. Add the dependency to all variants; check `checkAlarmManifests` and list any merged permission (the library needs none beyond what Play uses; confirm).
2. **App link:** `do://import?list=<code>` through the existing deep-link handling (Spec 12), opening the import screen.
3. **Typed code:** "Enter a code from the website" on the Catalogue tab (and in Settings under Stuff You Should Do), a single field with the code format hint, error "That code didn't work; check it and try again".

### D. Confirming
- The import opens the picks screen (Spec 11/15) seeded with the imported items, grouped by topic, with: up to the free slots pre-ticked (at most one per topic, its lead, as Spec 15), the rest unticked, items already added shown as "Already added", a note when some items need a newer Do, region-unavailable items skipped quietly.
- If the person has no region or areas set, the code's region and areas are offered ("Use Western Australia rules?") and saved only on confirm; never overwrite ones they set.
- Adding goes through `ReminderCommands` with `Origin(Actor.USER, ReminderSource.CATALOGUE, sourceId = item id)` exactly like picks; date-needing items ask for dates through the existing queue.
- If the install-referrer import arrives during first run, it replaces steps 3 and 4 (the person already chose on the website), showing "Your list from the website" as the title.

### E. Voice add
- A microphone button in the Add field (and the first-reminder step), labelled "Say it". It launches the system speech recogniser (`RecognizerIntent.ACTION_RECOGNIZE_SPEECH`, free-form, the device language, prefer offline where supported). No `RECORD_AUDIO` permission (the system app handles the microphone). Hidden when no recogniser is available.
- The recognised text goes into the field exactly as if typed, so the Spec 14 parse preview, tidy title and Undo all apply. Nothing is saved automatically.
- Copy: the Add field hint becomes "Say it or type it" where space allows (keep "What needs doing?" as the label).

## 3. Out of scope
On-device or cloud AI parsing (a separate spike: test Google's on-device Gemini model APIs). Sending the list back to the website. A "share my list" feature (the encoder makes it easy later). iPhone. Any server.

## 4. Acceptance tests
Host (unit and Robolectric, CI):
1. Ordinals: every asset item has a unique ordinal; the converter fails on a missing or duplicate one.
2. Decoder: LIST-FORMAT section 7 examples decode exactly; the wrong-CRC example fails; Crockford tolerances (lower case, I/L/O, spaces, dashes, `DO` prefix); unknown version refused; round trip with the encoder for random lists.
3. Unknown ordinals and region-unavailable items are reported and skipped.
4. Install referrer: a referrer string with `sysd=` starts one import; a second launch doesn't; other referrers are ignored (fake referrer client).
5. `do://import?list=` opens the import screen; a bad code shows the error.
6. Confirm screen: pre-ticks within the free slots, one per topic; already-added items marked; nothing added without confirm; adds use the catalogue origin.
7. Region and areas offered only when unset, saved only on confirm.
8. First-run replacement when the referrer import is present.
9. Voice: the mic button launches the recogniser intent (Robolectric intent check); a result fills the field and triggers the normal parse preview; hidden when no recogniser resolves.
10. Existing tests pass; CI green (debug, SCHEDULE, release).

Phone (Mark with Tim): install from a Play internal-testing link with a referrer (once a Play listing exists); open a `do://import` link from the browser; type a code; say "bins out every Thursday at 7pm".

## 5. Calls (Claude's defaults for Gareth)
1. The shared format in LIST-FORMAT.md is binding; ordinals append-only.
2. System speech recogniser, no microphone permission in Do.
3. Referrer import replaces first-run steps 3 and 4.
4. Nothing is ever added without the person confirming.

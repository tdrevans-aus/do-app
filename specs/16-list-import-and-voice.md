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

## Build notes (Claude build agent, 2 Dec 2026)

Branch `do/spec-16-list-import-voice`, from Spec 15 at `c1bae60` (with the Back-on-paywall call). No Room migration, no change to the alarm engine, billing or cloud.

### Where things are
- `docs/catalogue/ordinals.json`: **copied exactly** from `origin/web/sysd-site` (head `fa16120`; identical to the file at `197fd29`). `{ "format": 1, "note", "ordinals": { id: n }, "retired": ["renter-smoke-alarm-test"] }`: 0 to 59 are the 60 asset items in file order, 60 is retired.
- `docs/catalogue/convert_sysd.py`: `add_ordinals` reads it and fails on a missing ordinal, two ids sharing one, a bad value, a retired id without an ordinal, or a retired id still in the catalogue; it writes `ordinal` on each item and a top-level `retiredOrdinals` (`[60]`). New flags `--ordinals` and `--out` let tests convert a copy. No other field or version changed.
- `catalogue/Catalogue.kt`: `CatalogueItem.ordinal`, `Catalogue.retiredOrdinals`, `byOrdinal`; a repeated ordinal skips the later item.
- `catalogue/ListCode.kt` (pure, added to `CorePurityTest`'s list): the LIST-FORMAT v1 codec (`crc8`, Crockford `base32Encode`/`base32Decode`, `normalise`, `decode`, `encodePayload`, `encode`, `format`), written to match the website's `web/src/lib/listcode.js` line for line; `ListImports.resolve` (unknown, retired, region-unavailable, already added), `ListImports.offer`, `ImportStarts.start` (the confirm screen's groups and pre-ticks), `ImportRoutes`, `ListLinks.codeFromReferrer`.
- `catalogue/InstallReferrerImport.kt` (no Android imports) and `catalogue/PlayReferrerSource.kt` (the Play library). `AppContainer.installReferrer`; the state is the setting `install_referrer_state` (never backed up).
- `capture/DeepLinks.kt`, `capture/CaptureEntry.kt`: `do://import?list=<code>` becomes `LaunchRequest.Import`; the manifest's `do` filter gains `host="import"`.
- `ui/ImportScreen.kt`: `ImportScreen` and `ImportContent` (code field; confirm screen). `ui/SysdViewModel.kt`: `ImportUi`, `openImport`, `submitCode`, `setUseRegionOffer`, `setUseAreasOffer`, `finishImport`, `cancelImport`, `waitingImport`. `ui/RemindersUi.kt`: `Screens.IMPORT`, `listArrived`, `startStep3`, the referrer check, the Catalogue tab and Settings entries.
- `ui/VoiceInput.kt`: `Speech` (the intent and its result) and `rememberSpeechInput`; `ReminderForm` gains `voice` (on for Add and the first reminder, off for Edit), the "Say it" microphone and the "Say it or type it" hint; `res/drawable/ic_mic.xml`.

### Checked against the Android documentation (2 Dec 2026)
- **Play Install Referrer library:** `com.android.installreferrer:installreferrer:2.2` is the latest on Google Maven (no newer release since 2020) and the version the "Play Install Referrer Library" page shows. Flow as documented: `InstallReferrerClient.newBuilder(context).build()`, `startConnection(InstallReferrerStateListener)`, `onInstallReferrerSetupFinished(responseCode)` with `InstallReferrerResponse.OK`, `FEATURE_NOT_SUPPORTED`, `SERVICE_UNAVAILABLE`, then `installReferrer` (`ReferrerDetails.installReferrer`), then `endConnection()`. The page asks apps to call it only once after install. The library's POM has no dependencies. **It merges one permission into every variant:** `com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE` (a normal permission for binding Play's referrer service; no runtime prompt). It is now on `checkAlarmManifests`' allowed list with a comment; nothing else was merged.
- **RecognizerIntent:** `ACTION_RECOGNIZE_SPEECH` must be started for a result (the docs say `startActivity` alone is not supported), so Do uses `ActivityResultContracts.StartActivityForResult`. `EXTRA_LANGUAGE_MODEL` is required (`LANGUAGE_MODEL_FREE_FORM`); `EXTRA_LANGUAGE` is the device locale; results are `EXTRA_RESULTS`, an `ArrayList<String>` best first, present only on `RESULT_OK`. On Android 11 and later, finding the recogniser needs a `<queries>` entry, added for the `android.speech.action.RECOGNIZE_SPEECH` intent. No `RECORD_AUDIO`: the recogniser app holds the microphone.

### Calls where the draft left room
1. **"Prefer offline" is not requested.** `EXTRA_PREFER_OFFLINE` means "only use an offline engine" (the docs), which fails on phones without an offline model; without it the recogniser uses offline when it can. For Gareth.
2. **Voice text is added as if typed:** into an empty field it is the field; after existing words it follows them with a space. The Spec 14 parse, tidy title and Undo then apply as for typing (AT-9). "Say it or type it" is the placeholder, which Material shows once the field has focus; the label stays "What needs doing?".
3. **Pre-tick is exactly Spec 15's** (leads, within the free slots, never `needsDate` or low confidence). Low-confidence jobs the person chose on the website are listed unticked like the rest. For Gareth: the person picked them, so pre-ticking them too is a fair alternative.
4. **"Unset" region:** nothing chosen by hand and no state from the time zone (outside Australia, or Sydney before "NSW or ACT?"). A Perth phone is set by its time zone, so a WA code offers nothing there. Only regions this build can use (Australia and its states) are offered; a `GB`, `US`, `NZ`, `CA` or `IE` code shows global wording and offers no region. The offer is a switch, on by default; while on, the list is shown for that region (its local wording and availability); it is saved only on Add. Areas likewise, only when none are picked.
5. **Any list that arrives while first run steps 3 and 4 are still due replaces them** (referrer, link or typed), titled "Your list from the website"; Add ends first run, Not now counts as a skip (the head-start card arms as before). A list arriving during steps 1 and 2 (or before they open; the referrer can answer first) waits and opens where step 3 would. "Your list from the website" is the title for every import.
6. **Referrer reads:** the first definite answer (a referrer, none, or not supported) ends it; "service unavailable", a disconnect, a timeout (10 s) or an exception is retried on the next launches, three tries in all. A missing Play Store is "not supported".
7. **Already added** jobs are listed under their own heading with a tick, not as rows. **Unknown ordinals** give "Some items need a newer version of Do."; **retired** ones (60) are ignored quietly; region-unavailable ones are skipped quietly. A code whose version byte is not 1 (with a valid CRC) shows "This list needs a newer version of Do."; any other bad code shows "That code didn't work; check it and try again." (the website's wording, with its full stop).
8. **Over the free cap** the confirm screen goes through the paywall as picks do ("Keep 5 for free" adds what fits; Back returns to the list).
9. **Typed normalising** also drops underscores, as the website does.

### For the website side to match
- Ordinals and `retired` as in `ordinals.json`; the app reads `retiredOrdinals` from the asset, so a retired number must stay in `retired`.
- Region indexes 1 to 9 are Australia and its states; the app offers only those. Area bits in LIST-FORMAT order.
- Links: `do://import?list=<raw>` (host `import`, parameter `list`); the Play referrer `sysd=<raw>` (the app accepts it plain, URL-encoded once, or among other `&` pairs).
- The section 7 examples, typed forms, wrong-CRC example and CRC check value are pinned in `Spec16ListImportTest` against the app's codec.

### Debug
No new hooks. To try the referrer path on a test phone, Play's internal testing link with `&referrer=sysd%3D...` is needed (Phone check 1). `adb shell am start -a android.intent.action.VIEW -d "do://import?list=0410A1CT"` opens the import screen.

### AT map
| AT | Tests |
| --- | --- |
| 1 | `Spec16ListImportTest.at1EveryAssetItemHasAUniqueOrdinalFromOrdinalsJson`, `at1TheConverterFailsOnAMissingOrSharedOrdinal` (runs `convert_sysd.py` with python3; also checks the asset regenerates byte for byte) |
| 2 | `at2TheSection7ExamplesDecodeExactly`, `at2WrongCrcAndBadInputFail`, `at2TypedFormsReadAsExampleB`, `at2AnUnknownVersionIsRefusedAsNeedingANewerDo`, `at2RandomListsRoundTrip` |
| 3 | `at3UnknownRetiredAndUnavailableAreReportedAndSkipped` |
| 4 | `at4TheReferrerStartsOneImportOnly`, `at4OtherReferrersAndFailuresAreIgnored`, `at4ReferrerStringsInTheFormsPlayGives` (fake referrer source) |
| 5 | `at5ImportLinksParse`; `Spec16RenderTest.at5ABadCodeShowsTheError`, `at5ANewerFormatSaysSo` |
| 6 | `at6PreTickWithinTheFreeSlotsOnePerTopicAndAddedItemsMarked`, `at6AddsUseTheCatalogueOriginAndNothingIsAddedBeforeConfirm`; `Spec16RenderTest.at6TheConfirmScreenPreTicksMarksAddedAndAddsOnlyOnConfirm` |
| 7 | `at7RegionAndAreasAreOfferedOnlyWhenUnset`, `at7OffersAreSavedOnlyOnConfirm`; `Spec16RenderTest.at7NoOfferWhenTheRegionAndAreasAreSet` |
| 8 | `at8AListDuringFirstRunReplacesSteps3And4` (routing and wiring) |
| 9 | `Spec16RenderTest.at9TheMicLaunchesTheRecogniserAndTheTextIsParsedAsIfTyped`, `at9ACancelledRecogniserLeavesTheFieldAlone`, `at9NoRecogniserNoMic` |
| 10 | Whole suite: 533 tests, 0 failures, 1 skipped (as before); `assembleDebug testDebugUnitTest lintDebug` in USE and SCHEDULE modes; `assembleRelease`; `checkAlarmManifests` with the one new permission |

AT-7's "saved only on confirm" and AT-8's first-run wiring are checked at the pure level and by source guards on `SysdViewModel` and `ReminderApp` (the view model needs the full app container, which the JVM tests do not build). Mark's phone checks cover them end to end.

### Phone checks (Mark with Tim)
1. A clean test install from a Play internal-testing link carrying `referrer=sysd%3D0410A1CT`: after the first reminder, "Your list from the website" instead of steps 3 and 4, with the smoke alarm and safety switch jobs.
2. `do://import?list=0410A1CT` from the browser with Do installed; then `do://import?list=0410A1CV` (the error).
3. Catalogue tab, "Enter a code from the website": `do-o410-alct` works; a mistyped code shows the error.
4. Add: the microphone, "bins out every Thursday at 7pm", the Do understood card, Undo; a phone or profile without a recogniser shows no microphone.

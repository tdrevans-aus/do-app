# Spec 16 QA report: list import from the website, and voice add

Tester: Claude (independent QA agent), 1 Dec 2026 (AWST).
Branch under test: `do/spec-16-list-import-voice` at `3665bbd`, built on `do/spec-15-catalogue-v2` (`c1bae60`).
Format checked against: `docs/web/LIST-FORMAT.md` and `web/src/lib/listcode.js` on `origin/web/sysd-site` (head `29d51ea`; neither file has changed since `fa16120`, which the builder used).
QA branch: `qa/spec-16`. Tests added: `app/src/test/java/com/evansappstudio/doapp/catalogue/Spec16QaTest.kt`, `app/src/test/java/com/evansappstudio/doapp/ui/Spec16RenderQaTest.kt`, fixture `app/src/test/resources/qa16/listcode-parity.json` (made by `listcode-parity.mjs` in the same folder, which runs the website's own `listcode.js` in node).

No phone was used. Nothing here was checked on a device; Mark's phone checks in the spec still stand.

## Summary

The codec is a faithful copy of the website's: on 101 decode inputs (section 7, wrong CRC, typed forms, empty, non-base32, every truncation of two codes, padding bits, extra characters, other versions, unknown regions, 1000-character codes) and 200 random encodes, the app and `listcode.js` agree on every ASCII input. Ordinals match `ordinals.json` exactly, 60 is retired and ignored, unknown ordinals are reported. Manifest, permissions and voice are as the spec asks. The existing suite still passes.

The real problems are in the wiring around the codec: the website list can be lost on first run, "Keep 5 for free" from an import brings the paywall straight back, the import screen can come back empty, and a huge code can crash Do. There is also a weakness in the shared format itself (appended zeros), for whoever owns LIST-FORMAT.

| # | Severity | Finding | Test (fails until fixed) |
| --- | --- | --- | --- |
| 1 | Medium | Website list lost if Do is closed or stopped during first run steps 1 and 2 | `Spec16QaTest.qaAWaitingListIsKeptAcrossAProcessRestart` |
| 2 | Medium | "Keep 5 for free" on a paywall opened from the import reopens the paywall | `Spec16QaTest.qaKeepFiveForFreeFromAnImportDoesNotReopenThePaywall` |
| 3 | Medium (format, both sides) | A code with "0" or "00" typed on the end reads as a different list with a valid CRC | none (needs a LIST-FORMAT change; see below) |
| 4 | Low | Referrer state is in Android's own backup, so a reinstall ignores the website list | `Spec16RenderQaTest.qaTheReferrerStateIsNotInAndroidBackup` |
| 5 | Low | Import screen is an empty page after the process is stopped | `Spec16RenderQaTest.qaAnEmptyImportStateStillOffersAWayOut` |
| 6 | Low | A huge code (from a link or another app) can run Do out of memory | `Spec16QaTest.qaAHugeCodeIsRefused` |
| 7 | Low | A cancelled referrer read (rotation on first launch) spends one of the three tries | `Spec16QaTest.qaACancelledReferrerReadDoesNotSpendATry` |
| 8 | Low | Unicode spaces (no-break space, U+3000, BOM) read on the website but not in Do | `Spec16QaTest.qaDecoderMatchesTheWebsiteOnUnicodeSpaces` |
| 9 | Low | Opening the empty code field and tapping Not now skips first run steps 3 and 4 | `Spec16QaTest.qaLeavingAnEmptyCodeFieldDoesNotSkipFirstRun` |
| 10 | Low | A list with nothing addable still replaces first run steps 3 and 4 | none (report only) |
| 11 | Info | Notes for Gareth (see the end) | none |

## Findings

### 1. Medium: the website list can be lost during first run

- `ui/RemindersUi.kt:284` (`ImportRoute.AFTER_FIRST_REMINDER -> sysd.waitingImport = code ?: ""`), `ui/SysdViewModel.kt:260` (`var waitingImport by mutableStateOf<String?>(null)`), `catalogue/InstallReferrerImport.kt:45` (`store.set(DONE)` before the list is used).
- The referrer is marked done the moment it is read. On a fresh install it is read while first run steps 1 and 2 are on screen, so the list waits in `waitingImport`, which is plain memory: not in `SavedStateHandle`, not in settings.
- Repro (reasoned from code; not run on a phone): install from the Play link with `referrer=sysd%3D0410A1CT`, open Do, then either swipe Do away from Recents on the intro, or go to a system settings page from the permissions step and let Android stop Do. Open Do again: first run continues with the normal steps 3 and 4, and the website list never appears. Its referrer is already "done", so it is never read again.
- Fix idea: keep the waiting code in settings (and clear it when the import is confirmed or dismissed), or mark the referrer done only once the list has been shown.

### 2. Medium: "Keep 5 for free" from an import brings the paywall straight back

- `ui/RemindersUi.kt:621` calls `finishImport(waiting)`; `ui/RemindersUi.kt:303` is `sysd.finishImport(plans) { blocked -> if (blocked) openUnlock() }`.
- The keep-free path hands over every ticked plan (more than fit, which is why the paywall opened). `CatalogueActions.add` adds until the cap and returns `blocked = true`, so the callback opens the paywall again over Today. Spec 15's picks path (`finishPicks`) has no such callback, so picks do not do this.
- Repro (reasoned from code): free user with 0 reminders, import a list and tick 6 or more, Add, then "Keep 5 for free". Five are added, and the paywall opens again. Tapping its "Keep 5 for free" a second time just closes it.
- Fix idea: in the keep-free branch, add without the blocked callback (as `finishPicks` does).

### 3. Medium (shared format): appended zeros give a different list with a valid CRC

- LIST-FORMAT section 2 CRC-8 has init 0x00 and no final xor. For any payload P, CRC-8 of (P plus its CRC byte) is 0, so P with a 0x00 byte added is also a valid payload, now reading the old CRC byte as part of the item bitmap.
- Checked with the website's own `listcode.js` (node), same result in the app:
  - `04000TR0` (example (a), the empty list, with one extra 0) reads as ordinals 0, 1, 3, 5, 6: five real jobs, which the confirm screen would pre-tick.
  - `0410A1CT00` (example (b) plus "00") reads as 0, 2, 9, 11, 12, 15.
  - `045000000000000012Z00` (example (c) with its final 0 doubled) reads as 59 plus unknown 65 to 71 ("Some items need a newer version of Do").
- Not an app bug (the app follows the binding format exactly, and nothing is added without a tap), so no failing app test. Recommendation for the format owners: in a version 2, start the CRC at 0xFF or add a final xor, or carry the byte count; the app already says "needs a newer version of Do" for a version it does not know, so a v2 can be rolled out website first only once the app reads it.
- Related, same on both sides and allowed by the format: a string of 7 or more zeros (`0000000`) has a valid CRC and version 0, so it shows "This list needs a newer version of Do." rather than "That code didn't work".

### 4. Low: the referrer state is in Android's own backup

- `data/SettingsStore.kt:59-63` stores `install_referrer_state` in `do_settings`, which `res/xml/backup_rules.xml:7` and `res/xml/data_extraction_rules.xml:7,16` include. The build notes say "never backed up"; that holds for Do's own backup file but not for Android Auto Backup or device transfer.
- Repro (reasoned): use Do, uninstall it, build a list on the website, reinstall through the Play link. Android restores `do_settings.xml` (with "done") before first launch, so the referrer is never read and the list is silently ignored. Same on a new phone set up from a backup.
- Fix idea: keep this key in a prefs file outside the backup rules (as `do_quiet.xml` is handled separately), or exclude the key's file.

### 5. Low: the import screen comes back as an empty page

- `ui/ImportScreen.kt:86` (`null -> Surface(...) {}`). The nav stack is saved (`rememberSaveable`, `ui/RemindersUi.kt:214`) but `SysdViewModel.importState` is not.
- Repro (reasoned): open "Enter a code from the website", switch to the browser to copy the code, Android stops Do in the background. Back in Do: an empty page with no title, field or Not now. System Back leaves it (cancels the import), so it is not a full trap, but it looks broken. The Spec 15 picks screen reloads in the same case (`PicksScreen` calls `loadPicks()`).
- Fix idea: show the code field (`ImportUi.Enter(null)`) when the state is null.

### 6. Low: a huge code can run Do out of memory

- `catalogue/ListCode.kt:166` (`decode`, no length limit), called on the main thread from `ui/SysdViewModel.kt:287`; `ListImports.resolve` then works on every ordinal.
- Measured on the JVM (Robolectric host): a valid-CRC code of 499,200 characters (small enough for one Intent from any app, or a long `do://import` link) decodes in about 0.6 s to 2,495,968 ordinals, and decode plus `resolve` grew the heap by about 300 MB. Most phones give an app 256 to 512 MB, so this is likely an out-of-memory crash. A 20,000-byte payload already decodes to about 160,000 ordinals.
- Fix idea: refuse anything longer than a generous cap (real codes are 7 to 20 characters today; a few hundred allows for years of new items) before decoding, and cap the typed field too.

### 7. Low: a cancelled referrer read spends a try

- `catalogue/InstallReferrerImport.kt:42` catches `Exception`, which includes `CancellationException`. The check runs in `LaunchedEffect(Unit)` (`ui/RemindersUi.kt:310`), which is cancelled on rotation or when the activity closes.
- Test result: cancelling a read leaves the state at `try:1` and the coroutine carries on after its cancellation. Three rotations during Play's answer on first launch give up the referrer for good. (`PlayReferrerSource` also catches `Exception` at `:46`; QA checked that a timeout still ends as "try later" because `withTimeoutOrNull` returns null, so that part is fine.)
- Fix idea: rethrow `CancellationException` in both catches.

### 8. Low: Unicode spaces read on the website but not in Do

- `catalogue/ListCode.kt:160`: `Regex("[\\s\\-_]+")`. Java's `\s` is ASCII only; JavaScript's `\s` (in `listcode.js` `normaliseCode`) also matches U+00A0 (no-break space), U+3000 and U+FEFF (byte order mark).
- Repro: `ListCode.decode("DO 0410 A1CT")` gives `CHARS` in the app; `decodeCode` on the website reads it as example (b). A code copied from a web page or a message often carries a no-break space.
- Fix idea: `Regex("(?U)[\\s\\-_\\uFEFF]+")` (Java's Unicode `\s` covers U+00A0 and U+3000 but not the byte order mark, which JavaScript's `\s` does). Neither side treats en dash or non-breaking hyphen (U+2013, U+2011) as a dash; both refuse them, so they are in parity.

### 9. Low: opening the empty code field can skip first run steps 3 and 4

- `ui/SysdViewModel.kt:276` sets `importReplacesFirstRun` from `onboardingPending()` even when no code was given; `:345` then calls `skipOnboarding()` on Not now.
- Reachable when first run steps 3 and 4 are still pending while the tabs are in use (a person with no active reminders yet). Tapping "Enter a code from the website" on the Catalogue tab or in Settings, then Not now without entering anything, marks steps 3 and 4 skipped and arms the head-start card.
- Fix idea: take over first run only once a list is shown (state `Ready`), or only for a list that arrived by referrer or link.

### 10. Low: a list with nothing to add still replaces first run

- When a website list arrives during first run but every job on it is retired, unknown to this build, or not available in the region, the confirm screen says "Nothing on this list can be added here." with Add disabled. The only way on is Not now, which skips steps 3 and 4 (`ui/SysdViewModel.kt:345`). The person never sees the normal picks. No test (it needs the app container); reasoned from code.
- Fix idea: if the import has nothing to add, fall back to the normal steps 3 and 4.

## Checks that passed

1. **Decoder parity** (`qaDecoderMatchesTheWebsiteOnEveryAsciiInput`, `qaEncoderMatchesTheWebsite`, `qaZeroPaddingAndExtraCharactersBehaveAsTheWebsiteDoes`): section 7 examples (a) to (d), wrong CRC `0410A1CV`, all five typed forms plus underscores, `U`, punctuation, `do://...` pasted whole, every prefix of (b) and (c) (short or CRC, never a crash), non-zero padding bits (accepted on both sides), version 0, 2 and 255 with valid CRC (`VERSION`), region indexes 14, 15 and 255 (unknown gives region null on both), 1000-character inputs. The CRC check value `f4` is pinned by the builder's tests.
2. **Ordinals** (`qaExampleDReadsAsRetiredOnlyAndUnknownOrdinalsAreReported`, plus a script check): the 60 asset items carry ordinals 0 to 59 exactly as `ordinals.json` on `origin/web/sysd-site` (byte-identical file), every item has areas, `retiredOrdinals` is `[60]`, and the asset diff from Spec 15 adds only `ordinal` and `retiredOrdinals`. Example (d) gives no items, no "newer" note, retired `[60]`. Duplicates in a payload are counted once.
3. **Install referrer** (`qaReferrerRetriesThreeTimesThenStopsForGood`, `qaReferrerParsingEdgeCases`): three tries then done, a thrown read counts as a try, an odd stored state does not crash. `sysd=` plain, encoded once, among other pairs, first one wins, `+` and spaces trimmed; `sysd` inside another pair's value is ignored; bad percent escapes do not throw; a 100,000-character value is passed on as text (see finding 6). Checked in the library's bytecode (2.2): no Play Store gives `FEATURE_NOT_SUPPORTED`, which the app treats as done, as the build notes say. Play is visible to the library through the Billing library's `<queries>` entry; worth knowing if Billing ever goes.
4. **do://import**: missing or empty `list` opens the code field with no error; a bad code shows the error. Any app can send the link (MainActivity is exported, as it was for `do://add`), but nothing is added without a tap on Add, so this is acceptable as briefed. A spoofed link during first run does take over steps 3 and 4 (see finding 9 for the related skip).
5. **Confirm screen** (`qaPreTicksFollowSpec15PicksWithinTheFreeSlots`, 200 random lists): pre-ticks equal Spec 15's `Picks.preTicked` on the items still to add, never more than the free slots (5 for Unlimited), one per topic, never `needsDate` or low-confidence, never an added item. Adds go through `CatalogueActions.add` with `Origin(Actor.USER, ReminderSource.CATALOGUE, sourceId = item.id)`. Region and areas are offered only when unset and saved only in `finishImport` (the builder's AT-7 tests, which QA read and agrees with).
6. **Voice** (`qaTheRecogniserIntentAndResults`, `qaNoMicrophonePermissionInTheManifest`): `ACTION_RECOGNIZE_SPEECH`, free-form model, device language tag, no `EXTRA_PREFER_OFFLINE`; cancelled, empty, blank and missing results give nothing; the best result is trimmed; nothing resolves on a device with no recogniser, so the mic is hidden. `<queries>` has the recognise-speech intent. No `RECORD_AUDIO` anywhere in the merged manifests.
7. **Manifest**: merged debug and release manifests request the same 14 permissions; the only new one is `com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE`, on `checkAlarmManifests`' allowed list. No new exported components; the `do` filter gains `host="import"` only.

## Builds and tests run

All run in this environment with `./gradlew --max-workers=2`, the same tasks as `.github/workflows/ci.yml`.

| Run | Result |
| --- | --- |
| Builder's branch as pushed, `assembleDebug testDebugUnitTest lintDebug` | Passed: 533 tests, 0 failures, 1 skipped (`CloudEmulatorE2ETest`, as before) |
| With the QA tests, `assembleDebug testDebugUnitTest lintDebug --continue` | `assembleDebug`, `checkAlarmManifests` and `lintDebug` passed; 550 tests, 8 failures (all 8 are the QA tests below), 1 skipped |
| With the QA tests, `-PexactAlarmMode=SCHEDULE assembleDebug testDebugUnitTest lintDebug --continue` | Same: build, manifest check and lint passed; 550 tests, the same 8 QA failures, 1 skipped |
| `assembleRelease` | Passed |
| `checkAlarmManifests` | Passed (one new allowed permission, the install referrer bind) |
| Website `npm test` | NOT RUN (out of scope; the parity fixture runs the website's `listcode.js` directly) |

QA tests that fail until fixed (8): `Spec16QaTest.qaAWaitingListIsKeptAcrossAProcessRestart`, `qaKeepFiveForFreeFromAnImportDoesNotReopenThePaywall`, `qaAHugeCodeIsRefused`, `qaACancelledReferrerReadDoesNotSpendATry`, `qaDecoderMatchesTheWebsiteOnUnicodeSpaces`, `qaLeavingAnEmptyCodeFieldDoesNotSkipFirstRun`; `Spec16RenderQaTest.qaAnEmptyImportStateStillOffersAWayOut`, `qaTheReferrerStateIsNotInAndroidBackup`.

QA tests that pass (9): `Spec16QaTest.qaDecoderMatchesTheWebsiteOnEveryAsciiInput`, `qaEncoderMatchesTheWebsite`, `qaZeroPaddingAndExtraCharactersBehaveAsTheWebsiteDoes`, `qaExampleDReadsAsRetiredOnlyAndUnknownOrdinalsAreReported`, `qaPreTicksFollowSpec15PicksWithinTheFreeSlots`, `qaReferrerParsingEdgeCases`, `qaReferrerRetriesThreeTimesThenStopsForGood`; `Spec16RenderQaTest.qaTheRecogniserIntentAndResults`, `qaNoMicrophonePermissionInTheManifest`.

Three of the failing tests (`qaKeepFive...`, `qaAWaitingList...`, `qaLeavingAnEmptyCodeField...`) are source guards, like the builder's AT-7 and AT-8 tests, because the JVM tests cannot build the app container. Rewrite them with the fix if the code moves; do not delete them without fixing the behaviour.

## Notes for Gareth (Info)

- A bad code in the Play referrer (for example a truncated link) opens the code field with "That code didn't work" on first launch. The spec says referrer failures are silent; this is a failure the person can act on, so it is arguably right, but it is a call.
- If a second list link arrives while a first-run import is open, `openImport` recomputes `importReplacesFirstRun` as false (first run is already "started"), so finishing or dismissing it leaves first run at "started": steps 3 and 4 do not come back and the head-start card is not armed. Narrow; reasoned from code, no test.
- After buying Do Unlimited from the paywall opened by an import, Back returns to the confirm screen, which still counts against the free cap until it is reopened (`ImportStart.unlocked` is worked out once). Spec 15's picks screen behaves the same way, so this is not new to Spec 16.

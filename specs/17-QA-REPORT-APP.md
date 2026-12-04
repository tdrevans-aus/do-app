# Spec 17 QA report: the app (no location, choose how often, catalogue always free)

Tester: Claude (independent QA agent), 2 Dec 2026 (AWST).
Branch under test: `do/spec-17-app` at `bb7d0a6`, built on `do/spec-17-no-location` (`84fc4c6`).
Website compared against: `origin/web/spec-17` at `56481d9` (its `docs/catalogue/` and `docs/web/` are identical to this branch's, and so is `web/src/lib/listcode.js`).
QA branch: `qa/spec-17-app`. Tests added: `app/src/test/java/com/evansappstudio/doapp/catalogue/Spec17AppQaTest.kt` and the fuzz corpus `app/src/test/resources/qa17/listcode-v2-fuzz.json`, made by `listcode-v2-fuzz.mjs` in the same folder from the website's own `listcode.js`.

No phone was used. Mark's phone check in the spec still stands.

## Summary

The core of section E is right. Every place the limit is counted (`Scheduler.add`, `restore`, the rename in `update`, the agent layer through `add`, the "x of 5 free" line, `DoAlarmLog`, the server's fallback text and `cloud/CONTRACT.md`) counts own Dos only. I couldn't get past 5 own Dos by renaming then undoing, restoring a deleted renamed job, a deep link, an assistant, Do Cloud or a typing suggestion. The migration backfill is sound. Region is gone from code, strings, settings and backup writing, and old backups with region keys still load. The list code agrees three ways (app, website, Python reference) on 2,657 fuzzed inputs. Frequency choices save with the catalogue origin and fall back quietly.

What is left: a renamed job is still treated as a Stuff You Should Do job in the rest of the app (including a Catalog "Remove" that deletes it), a backup can mark own Dos as catalogue jobs, one "tick" in the widget description, and the rename Undo window restarts on rotation.

| # | Severity | Finding | Test (fails until fixed) |
| --- | --- | --- | --- |
| 1 | Medium | A renamed own Do still shows, filters and is removed as a Stuff You Should Do job | `Spec17AppQaTest.qaARenamedJobIsNoLongerShownOrRemovedAsAStuffYouShouldDoJob` |
| 2 | Low | A backup can mark own Dos as catalogue jobs, so they never count | `Spec17AppQaTest.qaABackupCannotMarkAnOwnDoAsACatalogueJob` |
| 3 | Low | "tick to done" in the widget picker description | `Spec17AppQaTest.qaNoTickInCustomerFacingStrings` |
| 4 | Low | The rename Undo snackbar's 30 seconds restart on every rotation | none (report only) |
| 5 | Info | Pre-tick rule on import vs picks and the website (question from the website reviewer) | none |
| 6 | Info | Notes for Gareth | none |

## Findings

### 1. Medium: a renamed job is still treated as a Stuff You Should Do job

Renaming clears `Reminder.catalogueJob`, so the limit counts it, but everything else still reads `source` or `templateId`, which never change:
- `ui/DoLook.kt:237`: the row keeps the amber Stuff You Should Do chip.
- `ui/ListModel.kt:48`: the All tab's Stuff You Should Do filter lists it.
- `ui/ListModel.kt:102`: History still starts "Added from Stuff You Should Do" (fine as history), and `ReminderViewModel.catalogueWhy` (`ui/ReminderViewModel.kt:56`) still shows the catalogue's why in Edit.
- `catalogue/CatalogueActions.kt:72` (`addedIds`): the Catalog tab still shows the item as added, so the person can't add the real job back without first deleting their own Do.
- `catalogue/CatalogueActions.kt:48-51` (`remove`): **Remove on the Catalog tab soft-deletes the renamed own Do.**

How to reproduce (unit test, `schedulerFixture`; not run on a phone): add "Service the car" from the catalogue, rename it to "Pay rent" in Edit, then tap Remove on "Service the car" on the Catalog tab. "Pay rent" is deleted. The spec says renaming makes the job yours (E3, call 6), and the rename dialog tells the person so.

Fix idea: use `catalogueJob` (not `source` or `templateId`) for the chip, the filter, `addedIds` and `remove`. Keep `source` for History.

### 2. Low: a backup can make own Dos free

- `backup/BackupDocument.kt:94`: `catalogueJob ?: (source == CATALOGUE)`. A file's `"catalogueJob": true` is believed whatever the source.
- How to reproduce: export a backup, set `"catalogueJob": true` on your own reminders (source `USER`), import. None of them count any more, so the person can add 5 more own Dos, and repeat.
- Imports may go over the limit (27 Nov decision 12), but they shouldn't change what counts afterwards. A file can also set `"source": "CATALOGUE"`, so this only closes the obvious case. The check is a light one; hand-editing a backup is a determined user.
- Fix idea: treat `catalogueJob: true` as true only when `source` is `CATALOGUE`.

### 3. Low: "tick" left in customer-facing text

- `res/values/strings.xml:268` (`widget_large_description`): "What is overdue and next, with tick to done and a quick add". It shows in the widget picker. The build notes say Check and Uncheck replaced tick.
- I found no "tyre", "colour", "rego" or "Catalogue" in `strings.xml`, notification code or the catalogue asset's customer text. The asset's `keywords` still hold Australian spellings ("tyres", "rego"), which is right for matching what people type, and some item ids keep old spellings ("car-tyre-pressure"), which people never see.

### 4. Low: the rename Undo window restarts on rotation

- `ui/RemindersUi.kt:1065` (`UndoRenameSnackbar`): `LaunchedEffect(renamed)` with a 30-second `withTimeoutOrNull`. `renamedForUndo` lives in the view model, so a rotation cancels the effect without calling `onDone` and starts a fresh 30 seconds.
- `Scheduler.restoreCatalogueJob` has no time check of its own and takes any title.
- Not exploitable for the limit, because Undo puts the old title back. But "Undo for 30 seconds" can last as long as the person keeps rotating. Reasoned from code; no test.
- Fix idea: keep the rename time in `RenamedJob` and count down from it.

### 5. Info: the pre-tick rule on import, picks and the website

The website reviewer asked whether the app keeps the "first 4 lines per area" rule.
- **Picks (first-run step 4):** yes. `Picks.preTicked` takes the leads of the first 4 lines per area (`shownPerArea = SHOWN_PER_AREA`), `preTick` only, never `needsDate`, no cap of 5. That matches the website's My list `preTicked` (`web/assets/js/mylist.js:86-104` on `web/spec-17`) line for line in intent.
- **Import confirm screen:** no. `ImportStarts.start` passes `shownPerArea = null`, so every topic lead on the list with `preTick` is ticked.

My judgement: consistent with the spec, and the better choice.
- The 4-line rule exists only so that every pre-ticked job is on screen before "Show more" (Spec 15). The import screen has no "Show more", so the reason doesn't apply.
- The imported list is what the person already chose on the website, so ticking every lead adds nothing they didn't pick.
- Applying the limit would untick jobs they deliberately kept.
- The website's `/l/` page doesn't pre-tick at all; it just shows the list and the ways to send it.

So the website does **not** need to follow the import rule.

One remaining gap, for Gareth: jobs the person chose on the website that are not their topic's lead, or that have `preTick: false`, still arrive **unticked** (Spec 16 call 3). Pre-ticking everything on an imported list would match what the person picked.

### 6. Info: notes for Gareth

- **recommendNote (call 6):** shows only for a less-often choice. Spec B2 says "other than the default". The decision record supports the builder's reading ("less often is better than never").
- **Catalog tab adds:** "Add" on the Catalog tab and Today cards uses the default frequency with no chip. The spec lists picks, import and first run only, so this is as specified.
- **Ignored-character guard:** `ListCode.decode` refuses typed text over 4,096 characters before stripping ignored characters (`catalogue/ListCode.kt:238`), where the website and the Python reference strip first. A real code can't reach that length, so there is no parity gap in practice. It is a deliberate guard from Spec 16 QA.

## Checks that passed

1. **Catalogue always free** (`qaEveryCountingRouteAgreesAtTheLimit`, plus reading every counting site):
   - At 4 own Dos, a rename is allowed and makes 5. A deleted renamed job restored after the undo window at 5 is `BLOCKED_BY_CAP`. A second rename at 5 is blocked and nothing is saved. The flag stays.
   - Sources: deep links and the tile map to `USER` (`capture/CaptureEntry.kt:25-27`); agents and Do Cloud to `AGENT` (`capture/AgentFunctions.kt:63`, `cloud/CloudInbox.kt`); typing suggestions add the catalogue item, not the typed text.
   - The debug `setTitle` hook keeps the flag, and the release manifest has no debug receiver (`checkAlarmManifests`).
   - The server never counts; its fallback text and `cloud/CONTRACT.md` say own Dos only.
   - Migration 5 to 6: `ADD COLUMN ... NOT NULL DEFAULT 0`, then `catalogueJob = 1 WHERE source = 'CATALOGUE'`. That includes soft-deleted and done rows, which is right, since only live, not-done rows are counted. Every earlier catalogue path used `ReminderSource.CATALOGUE`. The builder's JDBC test checks the backfill and `schemas/6.json`.
2. **No region:**
   - No region setting, time-zone lookup, `RegionResolver` or "Using ... rules" text in `app/src/main`.
   - The catalogue parser still reads old schemas' `regions` and `localRules`, and never applies them.
   - The asset (schema 3) has no `localRules`, `rulesVary`, `hiddenIn` or `regions`, no emergency numbers and no "Using".
   - Old backups with `sysdRegion` keys, good or wrongly typed, still load (builder's `SysdBackupKeysTest.spec17OldRegionKeysAreReadSafelyAndNeverWritten`, which I read and agree with).
3. **Frequency chips** (`qaImportFrequencyChoicesFallBackQuietly`):
   - An unknown index (12, 127, -1), an index that is not among the item's choices, and an unknown key in the screen's map all fall back to the default.
   - Every asset item has 3 to 5 choices, most often first, with its default among them, and `interval` equals its `every`.
   - Choices live in `SysdViewModel` maps (rotation safe) and are applied only in `plan` on Add, through `CatalogueActions` with `Origin(USER, CATALOGUE, sourceId)`.
   - The chip is at least 48 dp, with role Button, a spoken "How often for <title>: Every month. Tap to change." and the selected state on the menu item (builder's `Spec17RenderTest`).
4. **List code version 2** (`qaListCodeV2MatchesTheWebsiteOnASeededFuzzCorpus`, `qaEveryValidCodeIsAtMost154CharactersAndTheEncoderRefusesMore`):
   - The corpus: 2,657 inputs (458 valid, the rest every error kind: crc, noncanonical, chars, short, format, long, old, version, empty). It covers valid lists with choices; one character changed, inserted, dropped or appended; truncations; typed forms with odd characters (no-break space, U+3000, BOM, U+200B, U+200C, en dash, dotless i, long s, capital sharp s, fullwidth digits); random strings up to 170 characters; and every version byte.
   - The app matches `listcode.js` on all of them, and `listcode.js` matches `docs/catalogue/listcode_v2.py` on all of them (run in this session with python3).
   - The longest valid code is 154 characters, and one more character is `LONG`. The encoder refuses ordinal 480, a frequency index of 128, a choice for an item not on the list, and 17 choices with the full bitmap.
   - The section 7 examples and the must-fail list are pinned by the builder's and the earlier QA tests, which pass.
5. **US English:** only the one "tick" above. Paywall and Settings copy: "5 of your own Dos free. Stuff You Should Do is always free." Rename: "This becomes one of your own Dos and counts towards your free 5." Both as the spec words them.

## Builds and tests run

All run in this environment with `./gradlew --max-workers=2`.

| Run | Result |
| --- | --- |
| Builder's branch as pushed, `assembleDebug testDebugUnitTest lintDebug checkAlarmManifests` | Passed: 582 tests, 0 failures, 1 skipped (`CloudEmulatorE2ETest`, as before) |
| With the QA tests, the same tasks with `--continue` | `assembleDebug`, `checkAlarmManifests` and `lintDebug` passed; 589 tests, 3 failures (all 3 are the QA tests below), 1 skipped |
| With the QA tests, `-PexactAlarmMode=SCHEDULE`, the same tasks | Same: build, manifest check and lint passed; 589 tests, the same 3 QA failures, 1 skipped |
| `assembleRelease` | Passed |
| Cloud: `npm ci`, `npm run typecheck`, `npm test` in `cloud/functions` (Firebase emulators) | Passed: 16 files, 87 tests passed, 1 skipped; AT-9 log check clean ("checked 31 titles ... none found") |
| Python reference: `listcode_v2.py` against the website on the QA fuzz corpus | Passed: 0 differences in 2,657 inputs |
| Website tests (`npm test` in `web/`) | NOT RUN (the website has its own QA) |
| Phone check | NOT RUN (no phone) |

QA tests that fail until fixed (3), all in `Spec17AppQaTest`: `qaARenamedJobIsNoLongerShownOrRemovedAsAStuffYouShouldDoJob`, `qaABackupCannotMarkAnOwnDoAsACatalogueJob`, `qaNoTickInCustomerFacingStrings`.

QA tests that pass (4): `qaListCodeV2MatchesTheWebsiteOnASeededFuzzCorpus`, `qaEveryValidCodeIsAtMost154CharactersAndTheEncoderRefusesMore`, `qaImportFrequencyChoicesFallBackQuietly`, `qaEveryCountingRouteAgreesAtTheLimit`.

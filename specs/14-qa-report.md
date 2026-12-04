# Spec 14 QA report: the new UI

QA: Claude test agent (independent of the build agent). Branch `do/spec-14-new-ui`, reviewed at be3a3b0 (`git diff 38a2847..HEAD`, 41 files). Run window: 30 Nov 2026, about 17:20 to 18:10 AWST. Host only (no phone, no PowerShell).

## Verdict

**Not ready to merge as is; close.** The nag engine is unchanged and every build is green. Five bugs found, none in the engine: two Medium (Edit silently moves a reminder after a small title edit; older backups and stored settings bring Due's twelve time labels back onto Add), one Medium in dark theme (Assistants approval card unreadable), and two Low (channel names on upgraded phones, a vacuous runner check). Five QA tests fail until those are fixed. The preview's "Save applies the tidy title" is a deliberate call but has a real cost (below) that Gareth should confirm.

## Commands

All from `/home/user/do-app-spec14`, JDK 21, Android SDK `/home/user/android-sdk`. No HTTP 429s.

| Command | Result |
| --- | --- |
| `./gradlew --no-daemon --max-workers=2 assembleDebug testDebugUnitTest lintDebug` (at be3a3b0) | BUILD SUCCESSFUL; 438 tests, 0 failed, 1 skipped; lint no errors |
| `./gradlew --no-daemon --max-workers=2 -PexactAlarmMode=SCHEDULE assembleDebug testDebugUnitTest --rerun lintDebug` | BUILD SUCCESSFUL; 438 tests rerun, 0 failed, 1 skipped |
| `./gradlew --no-daemon --max-workers=2 assembleRelease` | BUILD SUCCESSFUL |
| `./gradlew --no-daemon --max-workers=2 testDebugUnitTest` (with `ui/Spec14QaTest.kt`) | 450 tests, 5 failed (all QA-marked), 1 skipped |

## Acceptance tests

| AT | Verdict | Notes |
| --- | --- | --- |
| 1 Due wording gone | **WEAK** | `DueWordingTest` is real (scans `strings.xml` and every Kotlin literal, plants a phrase to prove the check bites). Gaps: it does not cover "Keep", "Set to" without a straight quote, "Auto Snooze", "Upgrade Pass", "Snooze to…", Due's repeat forms ("each month at", "Wednesdays ...", "after completion"). I added those (`qaNoOtherDueReviewPhraseInStringsOrSources`, passes: none are present). Its exclusions hide nothing user-facing in source (debug set is log text only; layouts and `res/xml` have no hard-coded text). But it only scans code: Due's twelve labels still reach the screen from stored settings and older backups (B1), and Due-derived channel names stay on upgraded phones (B4). "Week starts on" is still a Settings label; the Due review lists it under section 6 but Spec 14 B did not ask for it (observation O3). |
| 2 Tabs and navigation | PASS | Robolectric shell test is real; Catalogue tab is a stand-in there, covered by Spec 11's tests. `DoNav` back rules are pure and tested. |
| 3 Today grouping, chips, nagging | PASS | Pure model plus render with order. |
| 4 All filters, free indicator | PASS | |
| 5 Edit history, Delete then Undo | PASS | History comes from a real Scheduler event log; Undo uses Spec 9's restore with the 30 s window. |
| 6 Preview interaction | **FAIL** | Add path is real and compared to `DateParser.parse`. The Edit test only checks that an untouched saved title is not re-applied. A one-character edit before the date words re-applies them, moves the due date and strips the words (B2, failing test). |
| 7 Time shortcuts | PASS (logic) / see B1 | Arithmetic tests are real (Tonight after 7 pm, Saturday on a Saturday, Next week from Sunday and Monday, In an hour from a later draft). Upgraded data shows Due's grid (B1). |
| 8 Stop sound | PASS | Real Scheduler fixture: Stop arms the next nag one interval on, the reminder stays active, the next fire rings again. `Scheduler.stopAlert` and `StopReceiver` are unchanged. |
| 9 Dark theme contrast | **WEAK** | Every `DoPalette` text pair passes 4.5:1 and the screens I read use those tokens. But `AssistantsScreen.kt` keeps fixed light colours, so its approval card is about 1.05:1 in dark (B3). The test checks the palette, not the screens. |
| 10 Existing tests, CI | PASS | 438/438 (1 skipped as before) in USE and SCHEDULE; release builds. Test edits in `QuickTimesTest`, `RepeatMathTest`, `HealthEvaluatorTest`, `CloudOffTest` are rewording, not weakening (Spec 3 grid kept as a fixture with every assertion). |

## Nag engine (check 3)

- `alarm/` changes are limited to `HealthEvaluator` and `HealthMonitor` (copy and channel display names), `ProminentAlertActivity` (new screen), `QuickTimes` and `RepeatText` (draft-side helpers and wording), `SnoozeDue` (new `TEN_MINUTES` option, index 3) and `SnoozeReceiver` (accepts index 0 to 3). `Scheduler`, `NagSchedule`, `QuietHours`, `DateParser`, `AlertLevel`/`AlertPolicy`, `DoneReceiver`, `StopReceiver`, `ReminderCommands` are untouched.
- Notification actions: Done (`DoneReceiver`), +10 min (`SnoozeReceiver`, option 3, `doapp://snooze/<id>/3`, request code shared with option 2 but a distinct data URI so a distinct PendingIntent), Stop sound (`StopReceiver`, Alarm level only). All route through `ReminderCommands` with `Actor.NOTIFICATION`. Verified in `qaNotificationActionsAreDoneTenMinutesAndLaterWithTheirIntents`.
- **Later…** opens Do (`doapp://later/<id>`, `MainActivity.parseLaterId`) and the choice is applied by `ReminderViewModel.snooze` with `Actor.USER`, not NOTIFICATION (O1).
- Channel ids unchanged (`reminders`, `reminders_critical`, `reminders_prominent`, `reminders_summary`); names changed but only for new installs (B4).
- Snooze all on the summary: unchanged (option 0). Quiet hours and DND follow: no code change.
- Alarm screen's Snooze 10 min and Stop sound go through `commands.snooze/stopAlert(NOTIFICATION, ...)`.

## Bugs

### B1 (Medium) Due's twelve time labels come back from older data
- Where: `data/SettingsStore.kt:284-297` (`quickTimeSlot` reads a stored slot with no anchor as DRAFT), `backup/BackupCodec.kt:256` (same for backups), `SettingsStore.replacePortable` (`:73`) writes all twelve.
- Every backup written before Spec 14 contains all twelve slots at Spec 3's factory values, and the Spec 4 runner's old `Restore-QatDefaults` wrote all twelve explicitly to the phone. Restoring such a backup, or upgrading a phone the Spec 4 runner has touched (likely Tim's S24+), shows **9:30 am, 12:00 pm, 6:30 pm, 10:00 pm, +10 min** on Add, the exact Due row Spec 14 exists to remove.
- Repro: `Spec14QaTest.qaRestoringAPreSpec14BackupDoesNotBringBackDuesTwelve` (fails: `[9:30 am, 12:00 pm, 6:30 pm, 10:00 pm]`).
- Fix: when a slot set without anchors equals Spec 3's factory value at that index, treat it as unset (factory). Do it on read in `SettingsStore` and on decode in `BackupCodec` (a whole-set match is safest: all twelve equal the old factory means "never customised"). Customised slots keep DRAFT.

### B2 (Medium) Edit re-applies words already in a saved title after a small edit
- Where: `ui/ReminderForm.kt:102` (`ParsePreview.key` is `start:end:matched`) and `:157` (Edit seeds `undoneKey` from the saved title).
- The "already in the saved title" guard is keyed on character offsets. Any edit before the date words shifts them, so the guard no longer matches: the old words apply, the date moves and the words are stripped.
- Repro: Edit a reminder titled "Cal mum tomorrow" (saved after Undo), due next week. Fix the typo to "Call mum tomorrow", Save. Saved: title "Call mum", due tomorrow at 14:05 (test `qaEditFixingATypoBeforeTheDateWordsDoesNotMoveTheReminder`). Appending after the words is fine (`qaEditAppendingToASavedTitleDoesNotReapplyItsWords` passes).
- Fix: in Edit, remember the saved title's match by its text (`matched`, and its occurrence count), not its offsets, or only apply a match whose `matched` text is not already present in `initialTitle`. Add a render test for a prefix edit.

### B3 (Medium) Assistants approval card unreadable in dark theme
- Where: `ui/AssistantsScreen.kt:63-64` (fixed `AssistantInk`/`AssistantGround`), used at `:300` and `:335-343`.
- In dark mode the card ground stays light blue (#E8EFFB) while the title text takes the dark theme's ink (#F3F4F6, 1.05:1) and the body uses dark Secondary (1.69:1); the outlined and text buttons are near invisible. This is the card where the user allows or declines a Loud or Alarm request from an assistant.
- Repro: `qaAssistantsScreenUsesThePaletteSoDarkThemeTextIsReadable` (fails, reports the ratios); on a phone, dark mode, Assistants with a held request.
- Fix: use `LocalDoPalette.current.assistantInk/assistantGround` and set the card's content colour explicitly; add the approval card to a dark render test.

### B4 (Low) Upgraded phones keep "Critical reminders" and "Prominent reminders"
- Where: `notify/ReminderNotifier.kt:419-440` (`ensureSpecialChannel` only creates; an existing channel keeps its name).
- New installs get "Loud reminders" and "Alarm reminders"; every existing install (Tim's) still shows Due's "Prominent" in Android's notification settings.
- Repro: `qaUpgradedPhoneSeesDosChannelNames`.
- Fix: if `existing.name != name`, set `existing.name` and `existing.description` and call `createNotificationChannel(existing)`; Android allows renaming without touching the user's channel settings.

### B5 (Low) Spec 5 runner AT-09 Done check can't fail
- Where: `qa/run-spec-05.ps1:698`, `$done = $dump -match 'Done'`.
- PowerShell `-match` is case-insensitive, and `dumpsys notification` always contains `doapp://done/` and `DoneReceiver` for Do's own notification, so this passes even if the Done action is missing.
- Repro: `qaSpec05RunnerDoneCheckIsSpecific`.
- Fix: `$done = $dump -cmatch '"Done"'` (action titles are quoted in dumpsys `actions={ [0] "Done" ...`), or `-cmatch '\[\d+\] "Done"'`.

## Observations (no failing test)

- **O1 (Low)** Later… snoozes are logged as `Actor.USER` (`ui/ReminderViewModel.kt:59`) though they start from the notification. History still reads "Snoozed 1 hr"; cloud and audit see a user action. Fix if the actor matters: pass an origin into `snooze`.
- **O2 (design risk, Gareth's call)** The preview now saves a title the field does not show. "Watch Friday Night Lights" saves as "Watch Night Lights" due Friday; "Ring Wednesday Addams fan club" saves as "Ring Addams fan club" due today; "Fix the 5 pm train timetable" loses "5 pm". The "Do understood" card is the only sign. Spec 5's "Save does not silently apply" protected exactly this. Pinned by `qaPreviewSavesTheTidiedTitleNotWhatTheFieldShows` (passes). Suggest: show the tidied title in the field once typing pauses, or put the card's title on the Save button ("Save 'Watch Night Lights'").
- **O3** "Week starts on" (Settings, Helpers) is listed in the Due review (section 6) and remains. Health check row titles still say "Full-screen alerts" (`alarm/HealthEvaluator.kt:146,153`) while everything else says "Full-screen alarms".
- **O4** Lock screen: the old three one-tap snoozes worked from the lock screen without unlocking. Later… opens Do, which needs unlock; only +10 min stays one-tap. On the Alarm level the ringing continues while the user unlocks and chooses. By design, but check on the phone.
- **O5** One-tap Done on Today and All has no Undo; an accidental tap ends nagging. Consider a snackbar like Delete's.
- **O6** The comment at `notify/ReminderNotifier.kt:537` says the data URI keeps +10 min apart "from option 0"; it actually shares option 2's request code.
- **O7** First-run steps 1 and 2: existing installs with any reminder row are marked done at first launch, so Tim is not shown them (good). A fresh install that backs out of step 1 or 2 without Skip or Save sees step 1 again next launch until it has a reminder; not a trap (Back and Skip both work).

## Behaviour preserved (check 4)

- Repeat menu: all seven choices in Do's order, each clickable, each preset round-trips through `RepeatPresets.choice` (`qaRepeatMenuOffersEveryChoiceInDosOrderAndEachPresetRoundTrips`). Custom keeps every Spec 4 editor.
- Time shortcuts: twelve slots with anchors round-trip through backup and `SettingsStore` (`qaAllTwelveAnchoredSlotsRoundTripThroughABackupAndSettings`); older files read as DRAFT (but see B1).
- Preview: see B2 and O2.

## Accessibility (check 5)

- 48dp: `DoLook.MinTouch` is 48dp and is applied to chips, tab buttons, row buttons, form buttons, Later options; Material buttons and checkboxes enforce 48dp. Shortcut chips asserted at 48dp in the build's AT-7 test.
- Content descriptions: Undo ("Undo, put the words back"), row Done ("Done: <title>"), repeat glyph, custom repeat +/- and the free indicator have them. Notification actions have descriptions.
- TalkBack order: checked on Today by the build's render test; Edit not checked by a test (phone check).
- Dark contrast: palette passes; B3 is the exception found. Widgets keep their own (passing) dark scheme.

## Phone checks: NOT RUN (no phone, no PowerShell here)

| Check | Risk |
| --- | --- |
| Spec 4 runner on the S24+ (new factory table, `-Anchor`) | Read carefully: table labels match `QuickTimes.label` in 12 and 24-hour; the multi-line `-or` continues correctly; anchor lines do not match the `qat-config` patterns. Low risk. Note B1: before this runner restores, the phone may hold the old twelve. |
| Spec 5 runner AT-09 | B5: passes regardless. |
| Other runners (06, 07, 08) | No regex matches a changed UI string or log line. 07 and 08 restore snooze options by key, unchanged. Low risk. |
| Upgrade on Tim's phone | B1 (Due's labels on Add if runner 04 or a restore touched it), B4 (channel names). First run correctly skipped. |
| Notification buttons, Later…, Stop sound, Snooze all | O4 on the lock screen; Later… dialog over Edit. |
| Full-screen alarm locked | Stop sound then next nag one interval later (engine unchanged, AT-8 host PASS). |
| Dark mode on every screen | B3 on Assistants; DatePicker/TimePicker colours untested. |
| Large font | Shortcut chips and level lines wrap; untested. |
| TalkBack on Edit | Not covered by a test. |

## Files

- Tests: `app/src/test/java/com/evansappstudio/doapp/ui/Spec14QaTest.kt` (12 tests: 7 pass, 5 fail until B1 to B5 are fixed).
- No production code changed.

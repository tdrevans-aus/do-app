# Spec 14: The new UI (draft)

Owner: Gareth (PM). Build: a Claude build agent. QA: Mark, and a Claude test agent. Status: **draft by Claude, 28 Nov 2026 (AWST).** Builds on the whole stack, branch `do/spec-13-android-client` (Specs 9 to 13 integrated).
Sources: `docs/design/DESIGN-PASS-1.md` (all 14 screens, look, structure); `docs/strategy/DUE-DIFFERENTIATION-REVIEW.md` (every Due-derived name, string and layout to replace); strategy section 7; the screens Specs 11 to 13 already built in the new look (`ui/DoLook.kt`, `ui/SysdScreens.kt`, `ui/AssistantsScreen.kt`, the Do Unlimited paywall).

## 1. Goal
Bring every remaining screen to the design pass, and remove everything that copies Due. After this spec the app has Do's own structure, look and words throughout. No behaviour of the nag engine changes.

## 2. Scope

### A. Structure
- Four tabs: **Today**, **All**, **Catalogue**, **Settings**; a floating Add button on Today and All (design screens 5, 10, 7, 12). Spec 11's two-tab bar grows to four.
- **Today** (screen 5): Overdue, Later today, Coming up; source chip on every row (You, Catalogue, Assistant); nagging indicator with its interval; one-tap Done; the Stuff You Should Do card below Overdue (Spec 11).
- **All** (screen 10): search; filters Active, Repeating, Catalogue, Assistant, Done; "x of 5 free" indicator for free users that opens the paywall; repeat icon.
- **Edit** (screen 11): title; Next, Repeats, Nag until done, How it gets through; the "From Stuff You Should Do" box with the item's why for catalogue reminders; **History** from the Spec 9 event log (newest first, plain words: "Added from Stuff You Should Do", "Nagged 3 times", "Snoozed 10 min", "Done"); Mark done; Delete with an Undo snackbar for 30 seconds (Spec 9's undo window).
- **Settings** (screen 12): subscription card first (state and price line from Spec 10, never the intro price without the renewal price); Nagging (default nag interval, quiet hours, Do Not Disturb follow, snooze options and time shortcuts); Helpers (Assistants, Stuff You Should Do suggestions switch, Health check with its badge); Your data (Backup, About).
- First run keeps Specs 11's steps; step 1 is the permissions screen (screen 1) and step 2 the first reminder (screen 2) if they are not already in this form.

### B. Do's own words and layouts (replaces Due-derived ones)
- Add field label **"What needs doing?"** everywhere (add, edit, share sheet, widget, first reminder). No "Remind me to".
- Alert levels **Normal, Loud, Alarm** in all UI copy, with Do's own one-line explanations (design screen 6). Stored enum names stay as they are (STANDARD, CRITICAL, PROMINENT) so no migration is needed; only display text changes.
- **Natural-language preview**: replace "Set to / Keep / Set & Remove" with Do's interaction: the parse is applied as you type, the title is tidied automatically, and a single **Undo** puts the words back (screen 6). Keep Spec 5's behaviour underneath.
- **Time shortcuts** replace the 4 x 3 Quick Times grid and its twelve defaults: one wrapping row of chips with Do's defaults **In an hour, Tonight 7 pm, Tomorrow 9 am, Saturday morning, Next week, Choose...**. Users can still customise them (Spec 3's customisation, reworded as "Time shortcuts").
- **Notification actions**: Done, **+10 min**, **Later...** (replaces "Snooze to...").
- **Full-screen alarm** (screen 9): big Done; Snooze 10 min; **Stop sound**, which stops ringing but keeps nagging (confirm against Spec 5's Stop and make it behave this way).
- **Repeat menu**: Do's own wording and order (Never, Every day, Weekdays, Every week on ..., Every month on ..., Every year on ..., Custom...), keeping every Spec 4 capability.
- **Settings and other labels**: remove Due-style wording ("Postpone behaviour", "Quick Times", "Defaults for new reminders", "Parse dates", "Interval on time picker"); use plain Do wording. List every changed string in Build notes.
- A unit test fails if any known Due-derived string returns (`DueWordingTest`, a list of banned phrases checked against `strings.xml` and Kotlin sources).

### C. Look
- One theme from `ui/DoLook.kt` across all screens (ground, ink, secondary, alarm red only for overdue, nagging and buy; catalogue amber and assistant blue chips). Dark theme with matching tokens (new; check contrast 4.5:1 for text).
- 48dp touch targets, real buttons and labels, content descriptions on icon buttons, TalkBack order checked by Robolectric semantics tests.
- Fonts: system sans for now (adding Space Grotesk and Inter is a separate call).

## 3. Out of scope
Any change to alarms, nag maths, quiet hours, repeats logic, parsing logic (beyond the preview interaction), billing logic, cloud behaviour, catalogue content. Tablet layouts. iPhone.

## 4. Acceptance tests
Host (unit and Robolectric, CI):
1. **Due wording gone.** `DueWordingTest` passes; it fails if "Remind me to", "Set & Remove", "Quick Times", "Prominent", "Postpone behaviour" or the twelve old default time labels appear in strings or UI code.
2. **Tabs and navigation.** Robolectric: each tab renders; Add opens from Today and All; back behaviour is sensible.
3. **Today grouping** and chips for each source; nagging indicator only on nagging rows.
4. **All filters** each return the right rows; the free indicator shows only for free users.
5. **Edit history** renders the event log in plain words, newest first; Delete then Undo within 30 s restores.
6. **Preview interaction**: typing a date applies it and tidies the title; Undo restores the words; behaviour matches Spec 5's parse results.
7. **Time shortcuts** produce the right times (including Tonight after 7 pm and Saturday morning on a Saturday).
8. **Stop sound** stops the ringing and keeps the next nag scheduled.
9. **Dark theme** contrast checks for text tokens.
10. **Existing tests pass**; CI green (debug, SCHEDULE, release).

Phone (Mark with Tim): every screen on the S24+, light and dark, large font; the nag notification buttons; the full-screen alarm.

## 5. Calls (Claude's defaults for Gareth)
1. Display names change; stored enum names don't.
2. Undo snackbar uses Spec 9's 30-second window.
3. Dark theme included now.
4. System font until a font decision.
5. **What you see is what you save** (decided after QA, O2, for Gareth to confirm): when Do applies a parse, the field itself shows the tidied title, with the "Do understood" card and Undo. Save never stores text that is not visible in the field.
6. **Open question for Gareth** (QA O5): should one-tap Done on Today and All get an Undo snackbar like Delete's? Not built; an accidental tap ends nagging.

## Build notes (Claude build agent, 30 Nov 2026)

Branch `do/spec-14-new-ui`. No change to the nag engine: Scheduler, NagSchedule, quiet hours, repeats maths, parsing, billing and cloud are untouched except where noted. No Room migration: stored enum values (STANDARD, CRITICAL, PROMINENT, repeat units) are unchanged; only display text changed.

### Where things are
- `ui/DoLook.kt`: `DoPalette.Light` and `DoPalette.Dark` tokens, `DoContrast` (WCAG ratio), `DoLookTheme(dark = isSystemInDarkTheme())`, `SourceChip` (You, Catalogue, Assistant), the four `DoTabs` (48dp, `Role.Tab`, Settings badge for a health warning). `values-night/themes.xml` gives the window a dark background.
- `ui/RemindersUi.kt`: the navigation host. `DoNav` is a back stack whose root is a tab; system Back pops, goes from another tab to Today, and leaves the app from Today (`DoBackHandler`). Also `UndoDeleteSnackbar`, `LaterDialog`, Edit's `EditExtras` and first-run wiring.
- `ui/HomeScreens.kt`: `HomeScaffold` (tabs, floating Add on Today and All only), `TodayScreen`, `AllScreen`, `ReminderRow`.
- `ui/ListModel.kt`: pure `TodayGroups`, `isNagging`, `AllList` (filters, free indicator), `HistoryText` (event log to plain words).
- `ui/ReminderForm.kt`: Add, Edit and first reminder (one form), `ParsePreview`, `TimeShortcutRow`, `AlertLevelChooser`.
- `ui/SnoozeSettingsScreen.kt`: `SettingsScreen` (pure, `SettingsUi` plus `SettingsActions`) and the sub-screens Quiet hours, Later options, Time shortcuts, About.
- `ui/FirstRunScreens.kt`: first run step 1 (permissions).
- `alarm/QuickTimes.kt`: `ShortcutAnchor` and Do's factory shortcuts.
- `alarm/ProminentAlertActivity.kt`: `AlarmScreen` (class name kept: manifest and runners refer to it).

### Calls made where the draft was open
1. **Preview interaction.** (Superseded after QA: see "Fixes after QA", O2.) As first built, a parse was applied to the draft as you typed and the field kept what you typed, while the tidied title was what got saved. **Undo** puts the words back: the title is saved as typed, and the date and repeat go back to what they were. An undone parse stays undone until the words change. Picking a time, a shortcut or a repeat after a parse keeps the parse (the tidy title moves into the field). Edit never re-applies words already in a saved title (for example a title saved after Undo). This replaces Spec 5's "Save does not silently apply" on purpose; DateParser itself is unchanged and the form uses its results exactly (AT-6 compares against `DateParser.parse`). Spec 5's "Set, keep the words" is reached by Undo and then picking the time.
2. **Time shortcuts.** Twelve slots are still stored (backups, settings and the CONFIG_QAT, DUMP_QAT and APPLY_QAT hooks keep twelve); Add shows the first five plus Choose... (`QuickTimes.SHOWN_COUNT`); slots 5 to 11 are stored spares. A new `anchor` on each slot says where it lands: DRAFT (Spec 3, and any slot stored before Spec 14), NOW ("In an hour"), TODAY ("Tonight 7 pm": today, or tomorrow once 7 pm has passed, and the chip then reads "Tomorrow 7 pm"), TOMORROW, a weekday ("Saturday morning": today if it is that day and the time is still ahead, otherwise the next one), NEXT_WEEK (Monday of next week, 9 am; Monday whatever the week-start setting). Weekday shortcuts read "<Day> morning / afternoon / evening" (before 12, before 5 pm, later). Long press keeps Spec 3's one-tap override. The overdue rule (Postpone mode) is kept, reworded as "When a reminder is already overdue, shortcuts like +1 hr count from: Whichever makes sense / Its time / Now". The minus row is gone from the defaults but "Earlier" stays available when customising.
3. **Notification actions.** Done, **+10 min** (a fixed 10-minute snooze, `SnoozeDue.TEN_MINUTES`, logged as option 3), **Later...** (opens Do on that reminder with the three Spec 2 snooze options, now called "Later options", plus "Choose a time..."), and **Stop sound** on the Alarm level. Snooze all on the group summary is unchanged (option 0).
4. **Stop sound.** Spec 5's Stop already behaves as the design wants: `Scheduler.stopAlert` cancels the ring and dismisses, and arms the next nag one interval after the tap; the reminder is not done. No engine change; the full-screen alarm now offers Done, Snooze 10 min, Stop sound (the three snooze options moved to Later... on the notification).
5. **Default nag interval** in Settings offers 1 to 60 minutes; "Off" is not a default because `SettingsStore.defaultNagMinutes` has always read 0 back as 5 (unchanged).
6. **Settings layout.** Subscription card; Nagging (default nag, default level, Quiet hours, Do Not Disturb follow, Later options, Time shortcuts, full-screen and Do Not Disturb permission rows); Helpers (Assistants when the build has Do Cloud, Stuff You Should Do suggestions, Health check with "Needs a look", Understand dates as I type, Week starts on); Your data (Backup, About Do, Restore warnings and prompts). Export moved from the old top-left menu to Backup ("Export a copy"). The old top-left menu (HealthMenuButton) is gone; the Settings tab carries the health badge.
7. **First run.** Steps 1 (permissions, with Test in 1 min and a red dot for needed and missing) and 2 (first reminder, with four examples and Skip) show once, on a phone with no reminders and Spec 11 onboarding still pending. Existing installs skip them. Steps 3 and 4 follow as in Spec 11; Skip on step 2 goes to step 3.
8. **Catalogue tab** is Spec 11's screen inside the new shell (it no longer draws its own tab bar).
9. **Touch targets** are 48dp (`DoLook.MinTouch` was 44dp); the Spec 11 tests asserting 44 or 48 still pass.
10. **Share to Do** now uses `DoLookTheme` (its own colour scheme is gone). Widgets were already on "What needs doing?".

### Debug hooks and runners
- CONFIG_QAT accepts an optional `anchor` extra (absent means DRAFT, so Spec 3 and 4 runner calls behave as before). DUMP_QAT logs the same twelve `qat-config` lines (unchanged format; labels now Do's), then twelve new `DoAlarm qat-anchor slot=N anchor=X` lines, which the runner's `qat-config` patterns do not match.
- `qa/run-spec-04.ps1`: the factory table is Do's twelve slots with anchors (slot 1 accepts "Tomorrow 7 pm" after 7 pm), and the restore passes `-Anchor`. Hook names (CONFIG_QAT and so on) are unchanged.
- `qa/run-spec-05.ps1` AT-09 grepped `dumpsys notification` for "Mark Done"; the action is now "Done", so the match is now 'Done'. The human notes in the Spec 5 runner (AT-04, AT-08, AT-12) still describe the old Spec 5 UI (Set to, Keep, Standard/Critical/Prominent, three snoozes on the alarm); they are historical and were not rewritten.
- Log lines are unchanged except `DoAlarm snooze ... option=3` for +10 min.
- Notification channel names shown in system settings: "Critical reminders" is now "Loud reminders", "Prominent reminders" is now "Alarm reminders" (same channel ids).

### DueWordingTest scope
`ui/DueWordingTest` scans every string in `res/values/strings.xml` and every string literal in `src/main/java` (comments skipped). Not scanned: tests, specs, `src/debug` (debug-only log text). Banned: Remind me to, Set & Remove, Set to ", Quick Times, Quick Access, Prominent, Postpone behaviour/Behavior, Defaults for new reminders, Parse dates/Dates, Interval on time picker, Snooze to, Critical Alert, Standard Alert, Repeat Off, and the distinctive old labels 9:30 am, 12:00 pm, 6:30 pm, 10:00 pm, +10 min., -10 min., +3 hrs, -3 hrs. The generic labels (+1 hr, +1 day, -1 hr, -1 day) are ordinary words also used by Spec 2 snooze labels, so instead a separate check proves none of the twelve old labels (12 and 24-hour) is a label of Do's factory shortcuts, morning and evening. Case-sensitive, so stored enum names such as `PROMINENT` and class names such as `ProminentAlertActivity` are not hits.

### Tests changed to new wording (not weakened)
- `alarm/QuickTimesTest`: the factory test now checks Do's defaults; the Spec 3 arithmetic tests keep every assertion but run on Spec 3's twelve-slot grid kept as a test fixture (`grid`); "+10 min." is now "+10 min" (the "min." and "hrs" quirks were Due's).
- `alarm/RepeatMathTest`: menu labels and the completion phrase in Do's wording (see table).
- `alarm/HealthEvaluatorTest`: two health explanations reworded.
- `cloud/CloudOffTest`: the AT-12 wiring check now looks for `assistantsAvailable = container.cloudConfig.enabled` and the Settings row guard instead of the old `onOpenAssistants` parameter.

### AT map
| AT | Tests |
| --- | --- |
| 1 | `ui/DueWordingTest` (4 tests) |
| 2 | `Spec14RenderTest.at2EachTabRendersAndAddOpensFromTodayAndAll`, `at2NavBackStackIsSensible`, `at2SettingsHasTheDesignSectionsInOrder` |
| 3 | `Spec14LogicTest.at3TodayGroups...`, `at3NaggingOnly...`; `Spec14RenderTest.at3TodayGroupsChipsAndNaggingOnlyOnNaggingRows` (order checked for TalkBack) |
| 4 | `Spec14LogicTest.at4EachFilterReturnsTheRightRows`, `at4FreeIndicatorOnlyForFreeUsers`; `Spec14RenderTest.at4AllFiltersAndTheFreeIndicator` |
| 5 | `Spec14LogicTest.at5HistoryIsPlainWords...` (real event log from the Scheduler fixture), `at5DeleteThenUndoWithin30SecondsRestores`, `at5SnoozeSpansReadPlainly`; `Spec14RenderTest.at5EditShowsTheWhyAndHistoryNewestFirst`, `at5DeleteThenUndoWithin30Seconds` (snackbar gone after 30 s) |
| 6 | `Spec14RenderTest.at6TypingADateAppliesItAndUndoPutsTheWordsBack`, `at6RepeatsParseAsSpec5AndEditDoesNotReapplySavedWords` |
| 7 | `Spec14LogicTest.at7DosDefaultsLandWhereTheySay`, `at7TonightAfter7pmIsTomorrowAndSaysSo`, `at7SaturdayMorningOnASaturday`, `at7InAnHour...`, `at7CustomisedShortcutsKeepTheirAnchorThroughABackup`; `QuickTimesTest.factorySlotsAreDosTimeShortcuts`; `Spec14RenderTest.at7ShortcutChipsShowDosDefaultsAndApply` |
| 8 | `Spec14LogicTest.at8StopSoundStopsTheRingingAndKeepsTheNextNagScheduled`; `Spec14RenderTest.at8AlarmScreenHasDoneSnoozeAndStopSound` |
| 9 | `Spec14LogicTest.at9EveryTextTokenPasses45To1InLightAndDark` |
| 10 | Whole suite green (438 tests, 1 skipped as before); assembleDebug, testDebugUnitTest and lintDebug in USE and SCHEDULE modes; assembleRelease |

The Catalogue tab in the AT-2 shell test is a stand-in (the real screen needs the app container); Spec 11's own render tests cover its pieces.

### Every changed user-facing string
| Where | Old | New |
| --- | --- | --- |
| Add field (Add, Edit) | Title | What needs doing? |
| Add heading | Add reminder | Add a reminder |
| Level names | Standard Alert / Critical Alert !!! / Prominent Alert ⏰ | Normal / Loud / Alarm |
| Level lines (new) | (none) | A notification with your usual sound. / Rings at alarm volume and can get through Do Not Disturb. / Fills the screen and keeps ringing until you act. |
| Loud first-time explanation | Critical uses the alarm stream and can sound through Do Not Disturb. ... | Loud rings at alarm volume. To get through Do Not Disturb, Do needs Do Not Disturb access. The reminder stays Loud if you say no, but Do Not Disturb may keep it quiet. |
| Alarm first-time explanation | Prominent takes over the screen and keeps sounding until you act. ... | Alarm fills the screen and keeps ringing until you act. Do needs permission for full-screen alarms and Do Not Disturb access. Without full-screen permission it rings like Loud instead. |
| Level fallback | Falling back to %1$s. Tap to allow what is missing. | A permission is missing, so for now it gets through as %1$s. + Allow it |
| Notification label | Critical | Loud |
| Notification actions | Mark Done, +1 hour, +3 hours, +1 day, Stop | Done, +10 min, Later..., Stop sound |
| Channel names | Critical reminders / Prominent reminders | Loud reminders / Alarm reminders |
| Full-screen alarm | Mark Done, three snoozes, Stop | Done, Snooze 10 min, Stop sound, "Stop sound stops the ringing. Do keeps nagging until it is done." |
| Preview | Set to "...", Keep, Set, Set & Remove, Parse dates switch | Do understood card with Undo; switch moved to Settings as "Understand dates as I type" |
| Quick Times | Quick Times; 9:30 am, 12:00 pm, 6:30 pm, 10:00 pm, +10 min., +1 hr, +3 hrs, +1 day, -10 min., -1 hr, -3 hrs, -1 day | Time shortcuts; In an hour, Tonight 7 pm, Tomorrow 9 am, Saturday morning, Next week, Choose... |
| Postpone | Postpone behaviour: Auto / From due date / From now (if overdue) | When a reminder is already overdue, shortcuts like +1 hr count from: Whichever makes sense / Its time / Now |
| Customise | Customise times, Slot %d, Amount, Amount cannot be 0, +, -, Minute/Hour/Day/Week | Shortcut %d, At a time / After a while, From now / Added to its time, Later / Earlier, How many, Must be more than 0, Minutes/Hours/Days/Weeks, Its date / Today or tonight / Tomorrow / Monday... / Next week |
| Long-press override | From now / From due date / Today / Tomorrow / Due date | From now / From its time / Today / Tomorrow / On its date |
| Adjustment labels | +10 min., +3 hrs | +10 min, +3 hr |
| Repeat menu | Repeat Off, Daily 6:04 pm, Weekdays 6:04 pm, Wednesdays 6:04 pm, 25th each month at 6:04 pm, Every 25 Nov at 6:04 pm, Custom... | Never, Every day, Weekdays, Every week on Wednesday, Every month on the 25th, Every year on 25 Nov, Custom… |
| Repeat phrases | 25th each month at 5:30 pm; Repeat 3 months after completion | Every month on the 25th at 5:30 pm; 3 months after it's done |
| Repeat editor | ↻ Repeat, Repeat, ✓, From, Due Date, Completion, ⚠ | Repeats, Repeats, Use this, Counts from, Its date, When it's done, Check repeat |
| Snooze settings | Notification snooze, Option %d, From Now, At Time | Later options, Choice %d, From now, At a time |
| Default level | Default alert type | New reminders get through as |
| Default nag (new) | (none) | Nag new reminders every |
| Permission row | Full-screen alerts | Full-screen alarms |
| Quiet hours caption | Pauses repeat alerts during these hours. ... Critical alerts are not paused ... Prominent alerts are never paused. | Nags pause during these hours. The first reminder still comes. Loud reminders keep going unless you turn that on below, and Alarm reminders always ring. |
| Quiet hours switch | Critical alerts also pause during quiet hours / Applies to quiet hours and Do Not Disturb. Prominent alerts are never paused. | Loud reminders pause too / Applies to quiet hours and Do Not Disturb. Alarm reminders always ring. |
| Health check | Reminders, Critical and Prominent channels can alert. / Full-screen alerts are off, so Prominent reminders fall back to a Critical-style notification. / Do Not Disturb access is off, so Critical reminders may be silent when Do Not Disturb is on. | Normal, Loud and Alarm reminders can all alert. / Full-screen alarms are off, so Alarm reminders ring like Loud ones instead. / Do Not Disturb access is off, so Loud reminders may be silent when Do Not Disturb is on. |
| List | Long-press a reminder to delete it.; Nag %s; Alert menu; Snooze button; Menu, Tools, Export | Removed: one-tap Done, tap to Edit, Delete in Edit; Nagging every %d min; levels in Edit; Settings tab; Export a copy in Backup |
| Removed | Title, Date, Time, Nag interval, Overdue (sysd_overdue), Add (FAB) | Overdue / Later today / Coming up headings, Add (add_button), Next, Repeats, Nag until done, How it gets through |

New strings (no old equivalent) are in `strings.xml` under "Spec 14", including Today, All, filters, History, Edit, Settings, first run, Later and alarm copy.

### What Mark and Tim should look at on the phone (S24+, light, dark, large font)
1. First launch on a clean install: step 1 permissions (red dots, Allow buttons, Test in 1 min), step 2 first reminder with the examples, then Spec 11's steps 3 and 4.
2. Today: Overdue, the Stuff You Should Do card below it, Later today, Coming up; chips; "Nagging every 5 min" only on overdue nagging rows; one-tap Done; tap opens Edit.
3. Add: type "Collect passport next Monday 4pm": the card shows "Collect passport" and Monday 4 pm; Undo; Save stores the tidy title. Shortcut chips before and after 7 pm (Tonight 7 pm turns into Tomorrow 7 pm), Saturday morning on a Saturday, Choose....
4. Edit: History for a catalogue reminder that has nagged and been snoozed; the "From Stuff You Should Do" box; Delete then Undo on the snackbar within 30 s (and that it goes after 30 s).
5. All: filters, search, "x of 5 free" opening the paywall (free only).
6. Settings: every row; Time shortcuts editor (anchors), Later options, Quiet hours, About, Backup's Export a copy; the Settings tab badge when the health check warns.
7. The nag notification: Done, +10 min, Later... (opens Do with the three choices), Stop sound on Alarm; the grouped Snooze all.
8. Full-screen alarm locked: big Done, Snooze 10 min, Stop sound, and the next nag arriving one interval after Stop sound.
9. Dark mode on every screen including the alarm and Share to Do; large font (no clipped buttons); TalkBack order on Today and Edit.

## Fixes after QA (30 Nov 2026)

Against `specs/14-qa-report.md` and `ui/Spec14QaTest.kt` (all 12 QA tests now pass).

- **B1 (Medium), Due's twelve from older data.** `QuickTimes.SPEC3_FACTORY` holds Spec 3's factory set (values only, never shown) and `QuickTimes.upgrade` swaps a whole set equal to it for Do's factory shortcuts. Applied on settings read (`SettingsStore.quickTimes`), on restore (`replacePortable`) and on backup decode. A set with any customised slot is kept exactly as stored (DRAFT anchors).
- **B2 (Medium), Edit re-applying saved words.** In Edit, a match whose text is already in the saved title never applies, wherever the user edits (checked by matched text, not position). New date words still apply.
- **B3 (Medium), Assistants in dark theme.** `AssistantsScreen` has no fixed colours left: the approval card and the agent tag use `DoLook.AssistantInk` and `AssistantGround`, with the card's content colour set. Every other screen checked: the only fixed colours in UI code are the palette definitions in `DoLook.kt` and the widgets' own Glance scheme (already light and dark, unchanged).
- **B4 (Low), channel names on upgrade.** `ensureSpecialChannel` renames an existing channel to Do's name ("Loud reminders", "Alarm reminders"); ids and the user's channel settings are unchanged.
- **B5 (Low), runner check.** `qa/run-spec-05.ps1` AT-09 now uses `$dump -cmatch '\[\d+\] "Done"'` (case-sensitive, the quoted action title).
- **O1.** A Later... choice is logged as `Actor.NOTIFICATION`.
- **O2 (Gareth, section 5 call 5).** What you see is what you save. When typing pauses (1.2 s, `ParsePreview.SETTLE_MS`), the parse is applied and the field itself shows the tidied title, with the "Do understood" card and Undo. Undo puts the words, date and repeat back, and that parse is not applied again until the words change. Tapping Save while a parse is still waiting applies it to the field and does not save; the next Save stores exactly what the field shows. A time, shortcut or repeat chosen while a parse waits applies the parse first. Tests: `Spec14RenderTest.at6TypingADateAppliesItAndUndoPutsTheWordsBack`, `at6SaveWhileTypingShowsTheTidyTitleBeforeSaving`, and the QA pin renamed from `qaPreviewSavesTheTidiedTitleNotWhatTheFieldShows` to `qaPreviewSavesWhatTheFieldShows` (it pinned the first build's call, which O2 reversed; it now asserts the field and the saved title match).
- **O3.** "Week starts on" is now "First day of the week" (Due-derived, Due review section 6); Health check's "Full-screen alerts" rows are now "Full-screen alarms". Both phrases added to `DueWordingTest`'s banned list ("Full-screen alerts" for consistency, not because Due uses it).
- **O4.** Later... now goes through `notify/LaterActivity` (not exported, shows over the lock screen, no UI). On a ringing Alarm-level reminder it stops the sound first (`stopAlert`, so it keeps nagging), then opens Do, which asks for the unlock and shows the Later choices. Other levels just open Do.
- **O5.** No change; added to section 5 as a question for Gareth (Undo for one-tap Done).
- **O6.** The request-code comment now says +10 min shares option 2's request code and is kept distinct by its data URI.

Changed strings: "Week starts on" to "First day of the week"; Health check "Full-screen alerts" / "Full-screen alerts are allowed." to "Full-screen alarms" / "Full-screen alarms are allowed."

Phone checks added: Later... on a ringing Alarm while locked (sound stops before the unlock, nag continues); type a title with a date and pause (field tidies, Undo restores); an upgraded phone's channel names in Android settings; a phone the Spec 4 runner touched shows Do's shortcuts.

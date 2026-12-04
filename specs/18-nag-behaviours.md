# Spec 18: Nag behaviours (escalation, typed interval, heads-ups, stop after N)

Owner: Gareth (PM). Build: a later coding agent, on top of current `main` (Specs 1 to 10 and 11b). This does not depend on the parked Specs 12 to 17 stack. QA: unit tests in CI, then Mark on the phone. Status: **for Tim's review, 4 December 2026 (AWST).** Not yet approved to build.

Sources: Tim's direction of 4 December 2026 that there is no v1 release date and everything should go into v1, and his go-ahead the same day to write this spec (step 4 of the parked-item order). `ADHD-FRIENDLY-FINDINGS.md` (4 Dec 2026, design input only; not medical advice). `PARKED-ITEMS-AUDIT.md` (4 Dec 2026): the four unspecced reminder behaviours, and the note that "give up after N nags" fights nag-until-done if it is on by default. `DO-RESEARCH.md` s. 1.1 (Due Auto Snooze intervals and the 5-to-10 default cap), s. 1.2 (Due has no separate pre-alert: "The reminders in Due are the reminders before the event"), the feature table rows 1, 2 and 24, Should-have "optional give up after N nags", Could-have "escalation ladder". Naggit Play listing (optional give-up on Pro). Persistent and Nagbar (step-up if ignored). Pony ("call the dentist at 9, nag me every 15 minutes"). Spec 2 (`specs/02-notification-actions.md`: swipe does not mark done; the timed nag continues). Spec 5 (`specs/05-natural-language-add-and-alert-levels.md`: on-device parser, Set to / Keep / Set & Remove, three alert levels, fallbacks, "one match or none" for the date/repeat span). Spec 8 (`specs/08-quiet-hours-and-repeating-cap.md`: first fire always alerts; only nags pause; Critical and Prominent exemptions; "Escalation, give up after N nags" listed out of scope there). Spec 16 (`specs/16-list-import-and-voice.md` on `do/spec-16-list-import-voice`: voice text is added as if typed). Spec 14b (`specs/14b-busy-mind-adjustments.md` on `docs/spec-busy-mind`): in-scope work there is copy and list polish only; engine changes such as these were left for a later spec. Code facts below are from `main` `514aaf3`. Rule: if in doubt, copy Due, adapted to Android. Where Due has no feature, mark the behaviour as a Do addition, and follow the research only as design input. Never invent a Due, Play or policy fact: cite a source, or mark it assumed. Customer-facing copy is US English and must not mention ADHD, body doubling, or any medical claim. Internal docs stay in Australian English.

**Why 18.** Specs 11 to 17 already have numbers and open draft PRs, and 11b and 14b are lettered amendments of those. These four behaviours are new reminder-engine work, so they get the next free number.

## 1. Goal

Four additions to nag-until-done, all optional except the parser phrases, which only apply when the user types them:

1. **Step up an ignored nag.** After N ignored fires, the interval tightens by one allowed slot and the alert level steps up by one, with a cap at every 1 minute and Prominent.
2. **Say the nag interval in the same sentence as the reminder.** "Call the dentist at 9am, nag me every 15 minutes" sets the due time and the nag cadence. Bare "every 15 minutes" stays a Spec 4 / Spec 5 minute repeat.
3. **A heads-up before the due time.** One optional cue, then the due fire starts the usual nag. Due has no separate pre-alert; this is a Do addition.
4. **Optional stop after N nags.** The reminder stays on the list. Nagging itself does not stop unless the user turns this on.

Nag until done remains the default. Existing reminders keep their stored interval and alert level. Nothing here is on by default except the parser, which is already on with Parse dates.

## 2. Starts from

On `main` `514aaf3`:

- **Nag cadence.** `NagSchedule` anchors at `dueAt`, then `dueAt + k * interval`. Allowed intervals are 1, 5, 10, 15, 30 or 60 minutes, or off (`null`). Factory default for a new reminder is 5 minutes (`SettingsStore.DEFAULT_NAG_MINUTES`). A late delivery does not move the anchor. Nag off alerts once and does not reschedule. One outstanding `setAlarmClock` alarm per reminder (`AlarmScheduler`). If exact alarms are not allowed, the existing fallback is `setAndAllowWhileIdle`, and the list shows the Spec 6 / `ExactAlarmPolicy` banner. `USE` and `SCHEDULE` flavors are unchanged.
- **Alert levels.** Standard, Critical and Prominent, mutually exclusive, stored on the row, factory default Standard for new reminders. Fallbacks from Spec 5 still apply: Prominent without `USE_FULL_SCREEN_INTENT` becomes Critical-style; Critical without Do Not Disturb access still posts, and may be silent under DND. A fire is never skipped for want of a permission. Prominent holds until the user attends, then the Spec 1 cadence starts from that moment.
- **Quiet hours and DND.** One daily window, off by default, 22:00 to 07:00. The first fire at due always alerts, including inside the window and under DND. Only nags pause. Critical ignores both by default, with a setting to pause it. Prominent always ignores both. A nag held by DND is logged as `EventType.HELD`, not `NAGGED`.
- **Parser.** `DateParser` is on-device, English, no ML and no network. It returns at most one date/time/repeat `Match` (span, leftover title, `dueAt`, optional `RepeatRule`). "every 15 minutes" and "every 30 min" already parse as a `MINUTE` repeat from the draft due (`DateParserTest`; the Spec 5 phrase family, not one of the numbered fifty). Parse dates is on by default. Voice, once Spec 16 lands, is added as if typed.
- **Events and schema.** Room is version 5. Fires are `FIRED` (first) then `NAGGED`. User actions include `SNOOZED`, `ALERT_STOPPED`, `EDITED`, `DONE`, `ADVANCED`. The swipe-away of a notification is not a Done (Spec 2); the timed nag continues.
- **Backup.** Default nag minutes and default alert level already travel in `PortableSettings`. Reminder export already carries `nagMinutes` and `alertLevel`.

## 3. Scope

### A. Step up an ignored nag

**What counts as an ignore.** A delivered `FIRED` or `NAGGED` alert after which the user does not act before the next delivery. Swiping the notification away is an ignore: the timed nag already continues (Spec 2), and that is the case this feature is for. Opening the list without changing that reminder is an ignore.

**What is not an ignore.** `DONE`, a snooze, an edit of `dueAt`, `nagMinutes` or `alertLevel`, or deleting the reminder. `HELD` nags (DND) and nags deferred by quiet hours are not delivered, so they do not increment the ignore streak and do not count toward stop-after-N. A heads-up (section 3C) is not a `FIRED` or `NAGGED` and does not count. `ALERT_STOPPED` (Stop on a Prominent full-screen alert) means the user attended that fire: it does not increment the ignore streak, and it does not reset the episode (the already-applied step stays, because the reminder is still open).

**A step.** After every N consecutive ignores, one step is applied when that fire is delivered and the next alarm is armed:

- The nag interval moves to the next tighter value in `NagSchedule.ALLOWED_MINUTES` (60, 30, 15, 10, 5, 1). It never goes below 1 minute, and it never uses a value outside that set.
- The effective alert level moves one step along Standard → Critical → Prominent, and then stays at Prominent.

If only one of those can still move, the other still does. If both are already at the cap, further ignores change nothing. The stored `nagMinutes` and `alertLevel` on the row do not change; only the effective values for this episode do.

**When the tighter interval starts.** Re-anchor at the fire that triggered the step. The next fire is one new interval after that instant, not a leftover slot on the old `dueAt` grid. The reminder's `dueAt` (what the list shows) does not move. Quiet hours still apply to the new nag in the usual way, keyed on the *effective* level: an episode that has stepped to Critical or Prominent uses the Spec 8 exemptions for that effective level.

**Nag off.** If `nagMinutes` is off, there is no next fire, so escalation never runs.

**Reset the episode** (effective interval and level return to the stored values; ignore streak, step count and nags-this-episode return to 0):

- Mark Done, including a repeating reminder advancing to its next occurrence (`ADVANCED`).
- Snooze (the new due is a first fire, Spec 8).
- An edit of `dueAt`, of the stored `nagMinutes`, or of the stored `alertLevel`.
- Import or restore of the reminder (ephemeral episode state is not part of a backup).

**N and the on/off switch.** Settings hold:

- **Step up if ignored**, a toggle, factory **off**.
- **After how many ignored nags**, used only when the toggle is on: allowed 2, 3, 4 or 5, factory **3**.

Each reminder stores its own on/off, copied from the Settings toggle at create time, and editable later (On or Off). Changing the Settings toggle or the value of N later does not rewrite existing rows (same idea as "Only new reminders will be created with these settings", Spec 5). The value of N is read live from Settings when a step is decided, so a change of N applies to the next ignore on reminders that already have the feature on.

**Permissions.** Stepping to Critical or Prominent must not pop a system dialog from a background fire. At the moment the user turns the Settings toggle on, or turns the per-reminder switch on, reuse the Spec 5 explanations and send them to the missing `ACCESS_NOTIFICATION_POLICY` and full-screen-intent settings if those are not already granted. The toggle still saves if they refuse. At fire time, use the existing fallbacks and log `DoAlarm alert-fallback` as today. Never skip the fire.

**Copy, US English, factual.** Settings title: "Step up if ignored". Caption: "If you don't act, Do nags more often and uses a stronger alert, up to every 1 min and a Prominent alert." Per-reminder row: the same title, On or Off. Do not say "escalation", "ignored you", "you're late", or anything medical. The notification itself stays factual. It may show the current interval ("Nags every 1 min") but not an ignore count and not a step label.

### B. Nag interval in the typed sentence

A Do addition. Due's natural-date help covers dates and times, not Auto Snooze. Pony is the source for the idea, not for the exact phrases.

**How it sits on the Spec 5 parser.** The date/time/repeat match stays one span or none, with the same longest-span rule. `DateParser.Match` gains optional `nagMinutes: Int?` (and the section 3C / 3D fields). After the best date/repeat match is chosen (or if there is none), the parser also looks for a nag-cadence phrase in the title, in a span that does not overlap that match. If one is found, it is a second underlined span, it is stripped by Set & Remove along with the date span, and it sets `nagMinutes` on the match. A nag-cadence phrase is never a `RepeatRule`.

**Phrases,** case-insensitive, allowing the same minute-word family the parser already uses (`min`, `mins`, `minute`, `minutes`, `m`):

- "nag every 10 min", "nag me every 15 minutes", "nags every 5 minutes", "nag every 10m".
- "nag every hour" and "nag hourly" set 60 minutes.
- "nag off", "don't nag", "dont nag", "do not nag", "nag once" set nag off.

The interval must be in `ALLOWED_MINUTES`. "nag every 7 minutes" and "nag every 2 hours" do not parse a cadence and do not snap to a neighbour. "every 15 minutes" with no nag-word, and "hourly" / "every hour" with no nag-word, stay Spec 5 repeats. A sentence may carry both: "Bins out every Tuesday at 7am, nag every 15 minutes" sets the weekly rule *and* a 15-minute nag.

If the only parse in the title is a nag phrase, `dueAt` stays the draft (now plus 5 minutes on a new reminder, Spec 3) and there is no repeat. A stripped title that would be empty is still rejected on Save (Spec 5).

**Set to / Keep / Set & Remove.** Unchanged rule: the parse is not applied on Save alone. Set to applies the due, the rule *and* any nag / heads-up / stop-after fields. The Set to label shows the due time as today, then any extra parts, for example `Set to "Tue 9:00 AM · nag every 15 min"`. Keep leaves the words underlined and does not change the draft. Set & Remove applies and strips every matched span, collapsing leftover whitespace.

Parse dates off: no underline, no Set to, and no nag / heads-up / stop-after parse either.

**Voice.** When Spec 16 is present, spoken text is added as if typed, so these phrases work there with no extra engine. This PR does not implement voice itself.

**Unit tests.** Extend the Spec 5 table-driven parser test, same frozen clock: Wednesday 25 November 2026 at 18:03:00 in `Australia/Perth` (UTC+8), draft due now plus 5 minutes (18:08). Existing cases must still pass: the Spec 5 fifty, and the extra `DateParserTest` phrases already on `main` ("every 15 minutes" and "every 30 min" are `MINUTE` repeats; "hourly" and "every 2 hours" are `HOUR` repeats). New cases are in the table at the end of this section. Jim may add more, and must not delete these or the existing cases.

**Parser test table** (same clock and draft as Spec 5). `nag` is minutes or `off`. `rule` uses Spec 4 debug tokens, or `OFF`.

| # | Input | title | due | rule | nag | Notes |
| --- | --- | --- | --- | --- | --- | --- |
| 51 | nag every 10 min | (empty) | 2026-11-25 18:08 | OFF | 10 | Cadence only; due stays the draft |
| 52 | nag me every 15 minutes | (empty) | 2026-11-25 18:08 | OFF | 15 | |
| 53 | nags every 5 minutes | (empty) | 2026-11-25 18:08 | OFF | 5 | |
| 54 | nag every 10m | (empty) | 2026-11-25 18:08 | OFF | 10 | |
| 55 | nag every hour | (empty) | 2026-11-25 18:08 | OFF | 60 | Not a 1 HOUR repeat |
| 56 | nag hourly | (empty) | 2026-11-25 18:08 | OFF | 60 | |
| 57 | nag off | (empty) | 2026-11-25 18:08 | OFF | off | |
| 58 | don't nag | (empty) | 2026-11-25 18:08 | OFF | off | |
| 59 | do not nag | (empty) | 2026-11-25 18:08 | OFF | off | |
| 60 | nag once | (empty) | 2026-11-25 18:08 | OFF | off | |
| 61 | Call the dentist at 9am, nag me every 15 minutes | Call the dentist | 2026-11-26 09:00 | OFF | 15 | 9am already passed, so tomorrow (Spec 5 roll) |
| 62 | Bins out every Tuesday at 7am, nag every 15 minutes | Bins out | 2026-12-01 07:00 | 1 WEEK TUE | 15 | Repeat and nag together |
| 63 | every 15 minutes | (empty) | 2026-11-25 18:08 | 15 MINUTE | (none) | Regression: still a repeat |
| 64 | every 30 min | (empty) | 2026-11-25 18:08 | 30 MINUTE | (none) | Regression |
| 65 | every hour | (empty) | 2026-11-25 18:08 | 1 HOUR | (none) | Spec 5 case 41, still a repeat |
| 66 | nag every 7 minutes | nag every 7 minutes | no match for cadence | | (none) | Do not snap; no date either, so no match |
| 67 | Pay rent nag every 7 minutes | Pay rent nag every 7 minutes | no match | | (none) | Invalid interval, title unchanged |
| 68 | nag every 2 hours | nag every 2 hours | no match | | (none) | Above 60 minutes |
| 69 | Pay rent nag every 10 min | Pay rent | 2026-11-25 18:08 | OFF | 10 | |
| 70 | heads-up 15 minutes before | (empty) | 2026-11-25 18:08 | OFF | (none) | heads-up 15; see 3C |
| 71 | Call the dentist at 9am, heads-up 15 minutes before | Call the dentist | 2026-11-26 09:00 | OFF | (none) | heads-up 15 |
| 72 | stop after 5 nags | (empty) | 2026-11-25 18:08 | OFF | (none) | give-up 5; see 3D |
| 73 | give up after 8 nags | (empty) | 2026-11-25 18:08 | OFF | (none) | Alias of stop after |
| 74 | Call mum at 3pm, nag every 10 min, stop after 5 nags | Call mum | 2026-11-26 15:00 | OFF | 10 | give-up 5 as well |
| 75 | Nag me every 15 minutes | (empty) | 2026-11-25 18:08 | OFF | 15 | Leading capital |

Cases 70 to 74 also assert the heads-up or stop-after field described in 3C and 3D. "no match" means `parse` returns null (nothing to Set to).

### C. Heads-ups before the due time

A Do addition. Due's help refuses a separate pre-alert. Do ships one optional heads-up per reminder, a single offset before `dueAt`.

**Settings and storage.** Settings hold a default for new reminders: **Off**, or 5, 10, 15, 30 or 60 minutes before. Factory is **Off**. Each reminder stores `headsUpMinutes: Int?` (`null` is off), copied from that default at create, and editable in the editor. Changing the default does not rewrite existing rows. Allowed offsets are only those five values.

**Scheduling.** Still one outstanding exact alarm per reminder. If a heads-up is set and `dueAt - offset` is strictly after now, that instant is the next alarm. When it fires, the due fire is armed at `dueAt` (or now, if already late). If the heads-up instant is already past at create or edit, skip it and arm the due fire as today. Do not invent a second or third heads-up in this spec.

**What a heads-up is, and is not.** It posts once, at Standard, on the existing `reminders` channel, even if the reminder's stored (or effective) level is Critical or Prominent. It does not start the nag loop. It does not increment the ignore streak or the stop-after count. Notification copy is factual: the reminder title, and a line such as "Due at 3:00 PM" (use the same time format the list uses). Actions are Mark Done and the three snoozes, as on a normal fire. Do not use "Get ready", "you're late", or a different action set.

**Done and snooze from a heads-up.** Done completes the reminder and cancels the due alarm. A snooze moves `dueAt` in the usual way, resets the episode, and arms a new heads-up only if the new `dueAt - offset` is still strictly after now; otherwise the new due is armed directly. Swiping the heads-up away drops only that notification; `dueAt` stays put and the due alarm stays armed.

**Quiet hours and DND.** A heads-up that falls inside the quiet window, or while nags would be held for DND, is skipped, not moved to the window end. (Shifting it could place it after the due time, or only seconds before.) The due fire still alerts if it lands inside the window or under DND, because it is a first fire (Spec 8 call 3). Heads-ups are never exempt by Critical or Prominent, because they always post as Standard.

**Parser.** Phrases, case-insensitive, same minute-word family, offset in the allowed set only: "heads-up 15 minutes before", "heads up 15 min before", "a heads-up 10 minutes before". "pre-alert" is not accepted (jargon). An offset that is not in the allowed set does not parse. Underline, Set to and Set & Remove follow section 3B. The preview includes `· heads-up 15 min before` when this field is set.

### D. Optional stop after N nags

A Do addition, offered because Due caps Auto Snooze at 5 to 10 by default and Naggit sells a give-up limit. In Do the product default stays unlimited.

**Settings and storage.** Settings hold a default for new reminders: **Off**, or 3, 5, 8 or 10 nags. Factory is **Off**. Each reminder stores `giveUpAfterNags: Int?` (`null` is unlimited), copied from that default at create, and editable in the editor. Changing the default does not rewrite existing rows.

**Counting.** `FIRED` and `NAGGED` deliveries in the current episode count, including the first fire at due. Heads-ups, `HELD` nags and quiet-deferred nags do not. When the count reaches N, that fire is the last alert. Do not arm another nag. The reminder stays open and not done. `dueAt` does not move. Update the existing notification in place with a factual line: "Stopped nagging after N alerts. It's still on your list." Mark Done and the three snoozes remain. A snooze or a due-time edit starts a new episode, so nagging can start again from the new due. Do not auto-complete, auto-delete, or auto-snooze when the cap is reached. That would fight nag until done (Spec 14b).

**With escalation.** The cap counts every delivered fire in the episode, at whatever interval and level was in force. Example: stop after 5, step up after 3, stored interval 5 minutes, Standard. The user gets three Standard fires at 5 minutes, then two Critical fires at 1 minute, then a stop.

**Parser.** Phrases, case-insensitive: "stop after 5 nags", "stop after 5 nag", "give up after 8 nags". N must be 3, 5, 8 or 10; any other number does not parse this field and does not snap. "give up" is accepted as an alias in the parser only. The Settings and editor label is "Stop nagging after". The preview includes `· stop after 5 nags` when this field is set.

**Copy.** Settings and editor: "Stop nagging after", with Off and the four counts. Caption: "Leave the reminder on your list, but stop alerting after this many nags." Do not use "give up" in the UI, and do not talk about failure, streaks or shame.

### E. Settings, storage, backup, exact alarms and the engine

**Settings defaults, collected.**

| Setting | Allowed | Factory |
| --- | --- | --- |
| Default nag interval (already ships) | 1, 5, 10, 15, 30, 60 min, or off | 5 min |
| Default alert type (already ships) | Standard, Critical, Prominent | Standard |
| Step up if ignored | On / Off | **Off** |
| After how many ignored nags | 2, 3, 4, 5 | **3** |
| Default heads-up before due | Off, 5, 10, 15, 30, 60 min | **Off** |
| Default stop nagging after | Off, 3, 5, 8, 10 | **Off** |

All four new Settings rows live with the existing nag and alert rows. They are free; they are not an unlock feature.

**Room.** Version 6, with a migration from 5 that adds:

- `headsUpMinutes INTEGER` (null = off)
- `giveUpAfterNags INTEGER` (null = unlimited)
- `escalateEnabled INTEGER NOT NULL DEFAULT 0` (0 = off, 1 = on)

Existing rows therefore come through with heads-up off, stop-after off, and step-up off. Ephemeral episode state (ignore streak, step count, nags-this-episode, the re-anchor instant for a tightened grid) is stored so a process death or reboot does not forget a step, but it is not exported and is cleared on import or restore. Extend the device-protected mirror so a pre-unlock fire can use the effective level, the effective interval, a pending heads-up, or a reached stop cap. After unlock, Room remains the source of truth, as today.

**Backup.** Add the new Settings defaults to `PortableSettings` and the backup codec. Add the three stored reminder columns to export and import. A missing key in an older backup means the factory default (off / 3 / off / off, and off on each imported row). Replace restores these keys; they follow the same Replace-versus-Merge rule as the other portable settings. Episode counters are not in the backup.

**Exact alarms and Play policy.** Do not change `ExactAlarmPolicy`, the `USE` / `SCHEDULE` flavors, `setAlarmClock()` as the primary path, or the inexact fallback. Still check `canScheduleExactAlarms()` before scheduling, still show the banner when it is false, and still never crash. Still only one outstanding exact alarm per reminder: the soonest of a future heads-up, the due fire, or the next nag. Do not pre-schedule a chain of heads-ups or nags. Heads-ups and tightened nags are user-facing reminder actions, so they stay on the exact-alarm path; do not move them to `WorkManager` or an inexact window. 1-minute nags are already an allowed interval on `main`. This spec does not add a Play Console declaration, a publishing step, or a new permission. The existing exact-alarm and full-screen-intent declarations stay with Tim.

**Engine.** Put the step, ignore, cap and next-alarm rules in a pure policy object (working name `NagBehaviour`), beside `NagSchedule` and `QuietHours`, with the clock and zone passed in. `AlarmScheduler.schedule` / `cancel` stay the only place that talks to `AlarmManager`.

**List and notification chrome.** No new shame marks, no ignore count, no "escalated" badge. A reminder that has reached its stop cap may show a factual subtitle, "Nagging stopped", instead of "Nag 5 min". Red stays for the row that is actually alerting now, for a blocking permission, and for the free-tier cap line (Spec 14b). If 14b has not landed, do not invent a new Today layout here.

### F. Debug hooks, tests and events

Debug build only, same exported receiver as Specs 1 to 8. Keep every existing action. Add:

- `CONFIG_NAG_BEHAVIOUR` with extras for the four Settings keys (`escalate`, `escalateAfter`, `headsUp`, `giveUp`). A dump of those keys with no extras. Restore in `finally` in the runner.
- `ADD` extras `headsUpMinutes`, `giveUpAfter`, `escalate` (0 or 1), used by the scripted ATs.
- `DUMP_NAG --el id` showing stored and effective interval and level, ignore streak, step count, nags-this-episode, stop cap, next fire kind (`heads-up`, `due`, `nag`, `none`) and `nextFireAt`.

New event types, stored by name as today:

- `HEADS_UP` for a heads-up delivery.
- `NAG_STOPPED` when the stop cap is reached, at the same instant as the last `FIRED` or `NAGGED`.

Unit tests, JVM, no device clock: the parser table in 3B; `NagBehaviour` cases for a step, the cap, a reset, nag off, a skipped late heads-up, a heads-up that must not start a nag, a stop cap that leaves the row open, quiet-hours skipping a heads-up, `HELD` not counting, and "one next alarm" for a reminder with a heads-up and a nag. Manifest and backup tests: the new keys round-trip, an old document still loads, and the debug actions are absent from the release APK.

## 4. Out of scope

Escalation to a second device or a nominated person (Persistent's hook). More than one heads-up per reminder. A heads-up that uses Critical or Prominent. Parsing "pre-alert", or treating a bare "every 15 minutes" as a nag cadence. Custom nag intervals outside `ALLOWED_MINUTES`. Auto-completing, auto-deleting or auto-rescheduling when the stop cap is reached, or because a reminder has been open a long time (Spec 14b, not recommended). Instant re-post when a notification is swiped (the parked audit recommended no). The notification Quick Times grid, Custom Snooze, "Snooze to..." and typing a time into the notification (still deferred from Specs 2, 3 and 5). Hourly or minute repeats on chosen weekdays, and end date / end after N occurrences (still deferred from Spec 4). Changing quiet hours so that first fires pause. Changing `AlarmScheduler`, `ExactAlarmPolicy`, or the exact-alarm permission plan. New Play Console declarations, publishing, Vercel, Firebase, or any spending. Timers. Languages other than English. ML or a network parse. ADHD, body doubling, or medical claims in any user-facing string, including debug-only UI that a tester might screenshot. A health-check row dedicated to these features (the existing exact-alarm and notification rows stay). Making any of this an unlock feature. Catalogue template changes, and cloud / agent tool fields (those can follow once Spec 13 is recut onto `main`).

## 5. Acceptance tests (Mark)

Setup, package, tolerance and logcat (`adb logcat -s DoAlarm`) are as in Specs 1 to 8. Each test is marked **Scripted** (runner decides) or **Manual**. Fresh-install defaults are taken from a new install (after the downgrade uninstall if needed).

**AT-1. Unit tests and manifests. Scripted (CI).** Every parser case in section 3B, plus the existing Spec 5 fifty and the `DateParserTest` phrases already on `main`, passes. Every `NagBehaviour` unit case in 3F passes. The release APK has no `.debug` receiver and no `CONFIG_NAG_BEHAVIOUR` / `DUMP_NAG`. Room migration 5 to 6 is exercised in a JVM test. An older backup without the new keys loads as the factory defaults.

**AT-2. Settings defaults on a fresh install. Scripted.** `CONFIG_NAG_BEHAVIOUR` with no extras (or `DUMP` of the keys) shows step-up off, after 3, heads-up off, stop-after off. Default nag is still 5 minutes and default alert type is still Standard.

**AT-3. Step-up off: no change after many ignores. Scripted.** `ADD` a Standard reminder, nag 5, `escalate=0`, `inSeconds=20`. Let it fire four times with no action. `DUMP_NAG` still shows effective interval 5, effective level Standard, step 0.

**AT-4. First step: tighter interval and Critical. Scripted.** Settings: step-up on, after 3 (or `ADD` with `escalate=1`). `ADD` Standard, nag 5, `inSeconds=20`. Let three fires go with no action. The fourth is armed 1 minute after the third, `DUMP_NAG` shows effective interval 1, effective level Critical, and `dueAt` unchanged. The stored row is still nag 5 and Standard.

**AT-5. Second step reaches Prominent and stays at 1 minute. Scripted.** Continue AT-4. After three more ignored fires at the 1-minute interval, the effective level is Prominent and the interval is still 1. `DUMP_NAG` shows the cap.

**AT-6. Cap does not go further. Scripted.** Continue AT-5 for two more ignored fires. Effective interval and level do not change.

**AT-7. Snooze and a due-time edit reset the episode. Scripted.** From an escalated state, `SNOOZE` a short from-now option. The new due fires at stored Standard and stored nag interval, streak 0, step 0. Repeat the step-up until Critical, then edit `dueAt`. The same reset applies.

**AT-8. A repeating reminder starts a fresh episode on Done. Scripted.** Daily repeat, escalate on, Standard, nag 1, due in 20 s. Let it escalate one step, then `DONE`. `DUMP_REPEAT` shows the next due one day later, and `DUMP_NAG` on that occurrence shows step 0 and the stored level and interval.

**AT-9. Nag off never escalates. Scripted.** `ADD` Standard, nag off, escalate on, due in 20 s. It fires once and `DUMP_NAG` shows `nextFire kind=none`. No second fire.

**AT-10. Stop on Prominent is not an ignore and does not reset the step. Scripted for the dump, Manual for the screen.** Reach Prominent as in AT-5. Manual: Tim sees the full-screen alert (or the Spec 5 fallback), taps Stop. `DUMP_NAG` keeps the escalated interval and level, and the ignore streak is 0. The next nag comes after the effective interval.

**AT-11. Held and quiet-deferred nags do not count. Scripted.** Window around now with N long enough to cover several 1-minute slots. `ADD` Standard, nag 1, escalate on, after 3. Let the first fire at due go (first fires alert inside the window). Further nags are deferred. `DUMP_NAG` shows the streak still at 1 (the first fire only) and no step. A separate DND-held run (follow-DND on, filter on) increments nothing for `HELD` lines.

**AT-12. Typed nag cadence. Scripted.** Parse dates on. Type or `ADD` via the debug path that goes through `DateParser`: "Call the dentist at 9am, nag me every 15 minutes" at the frozen clock, or on-device with an equivalent Set & Remove. Title is "Call the dentist", nag is 15, no `MINUTE` repeat.

**AT-13. Bare "every 15 minutes" is still a repeat. Scripted.** "every 15 minutes" still sets rule `15 MINUTE`, draft due, and does not set a nag cadence. "every hour" still sets `1 HOUR`.

**AT-14. Repeat and nag in one sentence. Scripted.** "Bins out every Tuesday at 7am, nag every 15 minutes" sets the Tuesday rule, the first due at 7:00, and nag 15.

**AT-15. Invalid cadence does not snap. Scripted.** "Pay rent nag every 7 minutes" and "nag every 2 hours" do not change nag minutes and do not underline a cadence.

**AT-16. Set to, Keep, Set & Remove, and Parse dates off. Scripted for the draft, Manual for the underline.** Typing "Pay rent nag every 10 min" underlines the cadence, does not apply it until Set to or Set & Remove, and Keep leaves the draft nag at the default 5. Set & Remove leaves title "Pay rent" and nag 10. With Parse dates off, there is no underline, no Set to, and Save stores the default nag.

**AT-17. Heads-up then due, no early nag. Scripted.** `ADD` due in 120 s, `headsUpMinutes=1`, nag 5, Standard. A heads-up fires about 60 s after add (`EventType.HEADS_UP`), `DUMP_NAG` then shows next kind `due`. No `NAGGED` before the due fire. At due, `FIRED` starts the 5-minute nag grid.

**AT-18. Late heads-up is skipped. Scripted.** `ADD` due in 20 s, `headsUpMinutes=5`. No `HEADS_UP` event. The due fire happens at due (0 to 60 s).

**AT-19. Heads-up inside quiet hours is skipped; the due still fires. Scripted.** Window around now. `ADD` Standard, due just after the window end, heads-up 15 minutes before (so the heads-up sits inside the window). No `HEADS_UP`. The due fire still happens (first fire).

**AT-20. Done and snooze from a heads-up. Scripted for the dump, Manual for the shade.** From a heads-up notification, Mark Done: the reminder is done and the due alarm is cancelled. On a second reminder, snooze from the heads-up: `dueAt` moves, a new heads-up is armed only if it is still in the future, episode counters are 0.

**AT-21. Heads-up copy and level. Manual.** The heads-up is a Standard notification, with the title and a "Due at …" line, not a Critical label and not a full-screen alarm, even if the reminder itself is set to Prominent.

**AT-22. Stop after N, item stays open. Scripted.** `ADD` nag 1, `giveUpAfter=3`, escalate off, due in 20 s. Three delivered fires, then `NAG_STOPPED`, `DUMP_NAG` shows next kind `none`, `isDone=false`, and the notification text includes "Stopped nagging after 3 alerts". No fourth fire in the next two minutes.

**AT-23. Snooze after a stop starts a new episode. Scripted.** From AT-22, `SNOOZE` a short from-now option. The new due fires, and nags resume with the count at 1.

**AT-24. Stop after combined with a step-up. Scripted.** `giveUpAfter=5`, escalate on, after 3, Standard, nag 5, due in 20 s. Three Standard fires, then two Critical fires at 1 minute, then stop. No sixth fire.

**AT-25. One outstanding alarm. Scripted.** For a reminder with a future heads-up, then a due, then nags, `DUMP_NAG` always shows a single `nextFireAt`. There is never a second `AlarmManager` alarm for that id (the runner can compare `DUMP_NAG` with the scheduled extra on the pending intent).

**AT-26. Exact-alarm fallback is unchanged. Scripted if the runner can deny exact alarms, otherwise Manual.** With exact alarms denied, a heads-up, a due fire and a nag still post through the existing `setAndAllowWhileIdle` path, `DoAlarm exact-unavailable` is logged, and the list banner still shows. No crash.

**AT-27. Turning step-up on prompts for missing permissions. Manual.** On a device where Do Not Disturb access or full-screen intent is not granted, turn Settings "Step up if ignored" on. The existing Critical / Prominent explanations appear, and the system settings can be opened. Cancelling still saves the toggle. A later step to Critical or Prominent uses the Spec 5 fallback if the grant is still missing.

**AT-28. Changing defaults does not rewrite existing rows. Scripted.** `ADD` one reminder at factory defaults. Change Settings to step-up on, heads-up 15, stop after 5. `DUMP_NAG` on the existing id still shows escalate off, heads-up off, stop off. A new `ADD` with no extras picks up the new defaults.

**AT-29. Backup and restore. Scripted.** A backup taken after changing the four Settings keys and one reminder's stored fields restores them on Replace. Episode counters on a mid-episode reminder come back at 0. An older backup without the keys installs as factory defaults.

**AT-30. Copy check. Manual.** Settings, editor, heads-up, stop notification and parser preview use the US English strings in this spec. None of them say ADHD, body doubling, "you're late", "give up", or "escalation".

## 6. Risks

**Play exact-alarm review.** `USE_EXACT_ALARM` is a restricted permission, accepted for alarm, timer or calendar apps whose core, user-facing work needs precise timing ([Play policy](https://support.google.com/googleplay/android-developer/answer/16558241?hl=en), [Android 14 exact-alarm changes](https://developer.android.com/about/versions/14/changes/schedule-exact-alarms)). Do already uses that path for due fires and nags. This spec keeps to one `setAlarmClock` per reminder and does not add a new permission. The risk is a reviewer treating frequent 1-minute nags, or heads-ups, as background work. Mitigation: 1 minute is already a user-chosen interval on `main`; step-up is off by default; heads-ups are off by default and are an explicit per-reminder cue; nothing is scheduled as a chain.

**Permission surprise.** Automatic Critical or Prominent would be a shock if step-up were on by default. It is off, and the prompt happens when the user turns it on, not at fire time. Fallback still notifies.

**Stop-after fights nag until done** if it is on by default. It is off. The reminder is never auto-completed.

**Parser clash with minute repeats.** "every 15 minutes" is already a `MINUTE` repeat. Mitigation: only a nag-word phrase sets the cadence, and AT-13 is a regression lock.

**Battery.** Several reminders stepping to every 1 minute will wake the device more often. Cap is 1 minute, already allowed; the feature is off by default; quiet hours still pause Standard (and Critical, if that setting is on).

**Direct boot.** If the mirror omits episode state, a pre-unlock nag could sound at the stored level and interval, or fire after a stop cap. The migration and mirror work in 3E are required, not optional.

**Prominent plus a heads-up.** A tester may expect the heads-up to take over the screen too. It does not; AT-21 is there so that is deliberate.

## 7. Calls

Gareth's defaults for the builder, unless Tim walks them back. None of these needs an answer before the spec can be reviewed or, once approved, built.

1. **Step-up, heads-up and stop-after are all off by default**, and existing rows stay off after the Room migration. Nag until done, at the stored interval and level, remains the behaviour of a fresh install.
2. **A step happens after every 3 ignored fires**, with 2, 3, 4 or 5 offered in Settings. Each step tightens one allowed interval slot and raises the alert level by one, capped at 1 minute and Prominent. The tighter grid re-anchors at the fire that triggered the step. Stored `nagMinutes` and `alertLevel` do not change.
3. **Swiping away is an ignore; Stop on Prominent is not.** Snooze, Done, a due or interval or level edit, and a repeat advancing all reset the episode. Opening the list without changing that reminder does not.
4. **The Settings value of N is read live; the on/off flag is copied onto the row at create** and is not rewritten when the default later changes. Same for heads-up and stop-after offsets.
5. **Heads-ups are a Do addition**, one offset, always Standard, and they never start the nag. They are skipped when already past, and skipped (not shifted) inside quiet hours or while DND would hold a Standard nag. Done from a heads-up completes; snooze moves the due.
6. **Stop after N leaves the reminder open** and writes one factual "Stopped nagging after N alerts" line. Snooze can start a new episode. There is no auto-complete.
7. **Parser: a nag-word is required to set the cadence.** Bare "every 15 minutes" stays a repeat. The parse still applies only through Set to / Set & Remove. Allowed cadence, heads-up and stop-after values that are not in the discrete sets do not snap.
8. **UI wording is "Step up if ignored", "Heads-up before due", and "Stop nagging after".** "give up" is a parser alias only. No ADHD, body doubling, or medical claims, and no shame copy.
9. **Exact-alarm policy is unchanged:** one `setAlarmClock` per reminder, existing fallback, no new Play declaration in this PR.
10. **This can be built on current `main`.** It does not have to wait for the Spec 12 to 17 recut. Voice phrases start working when Spec 16 lands, with no extra engine. Cloud tool fields wait for the Spec 13 recut.
11. **Play declarations, publishing, Vercel and Firebase stay with Tim.**

No open questions that block a review. Tim can walk any of the calls back; the ones that would most change the build are 1 (anything on by default), 5 (heads-up alert level) and 6 (what happens when nagging stops).

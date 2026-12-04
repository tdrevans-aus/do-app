# Spec 14b: Busy-mind adjustments for v1

Owner: Gareth (PM). Build: a later coding agent, on top of Spec 14, not as a new v1 feature set. QA: unit and render tests in CI, then Mark on the phone. Status: **draft, 4 Dec 2026 (AWST).** Design input only. Nothing here adds a feature to the agreed v1 scope. Items marked New must not be built until Tim says so.

Sources: the agreed v1 scope (nag until done; exact alarms with a battery health check; notification actions; the 12-button quick times grid; natural-language add; repeats including hourly; three alert levels; quiet hours; Do Cloud; Do Unlimited). Specs 1 to 10 on `main` (head `538279b`), in particular `ui/RemindersUi.kt` and Specs 3 and 5. Spec 14 (`specs/14-new-ui.md`, `ui/HomeScreens.kt`, `ui/ListModel.kt` on `do/spec-14-new-ui`). Product copy in this spec, and in the app, must not mention ADHD, diagnosis, treatment or any medical claim. This amends Spec 14's home list and add flow only. It does not replace Spec 14, and it does not change the nag engine, billing, Do Cloud, quiet hours or repeats.

## 1. Goal

Make the first screen and the add flow easy to use when someone's mind is already full. Show what needs doing now, and what is next. Do not greet them with a long list of everything still open, a red overdue count, or copy that sounds like a telling off. Capture stays fast: type it the way you would say it, or tap a time shortcut. Nag until done stays exactly as it is.

## 2. What the current screens already do

**On `main` (Specs 1 to 10).** One flat list of every reminder, open and done, sorted open first then by due time (`ReminderDao.observeAll`). Done rows stay visible, struck through. There is no overdue grouping and no overdue colour on the row. Every row shows an absolute date, a "Nag N min" line even when it is not nagging, and an alert-level menu. The empty state is "No reminders". The notification group summary is already "%d overdue".

**On Spec 14 (`do/spec-14-new-ui`).** Four tabs: Today, All, Catalogue, Settings. Today groups reminders into Overdue, Later today and Coming up, hides done items, and puts one-tap Done on each row. The Overdue heading, overdue times and nagging rows use the alarm red. `whenLine` already prints "Today 4 pm" or "Yesterday 3:15 pm", not "Overdue since". Coming up is every future reminder that is not due today, with no cap, so Today can still become a long list of everything ahead. All is the full list. The empty Today line is already gentle: "Nothing to do. Tap Add when something comes up." Spec 12's widget, on the same stack, is "%d overdue". Add uses "What needs doing?", applies a natural-language parse as you type with a single Undo, and replaces the visible 4 by 3 grid with five spoken chips plus Choose..., while twelve slots stay stored.

## 3. Adjustments

Each item is labelled **In scope: polish of an existing v1 feature** or **New: needs Tim's OK**. Only the in-scope items are for v1.

### A. Natural-language add

**In scope: polish of Spec 5 (and the Spec 14 add field).** Keep parsing on the title field, on-device, as the person types. Keep Spec 14's apply-as-you-type behaviour and the single Undo. Do not bring back "Set to / Keep / Set & Remove", and do not add a confirm sheet. The title field stays first, labelled "What needs doing?", with time shortcuts directly under it. First-run copy can stay "Type it the way you would say it. Do will nag until it is done."

**New: needs Tim's OK.** An always-visible capture bar on every tab, voice as a primary add path (Spec 16), or a second add language besides English.

### B. Time shortcuts (the 12-button grid)

**In scope: polish of Spec 3, as already drafted in Spec 14.** The grid's job is still one or two taps to set a time, with taps that stack, customisation in Settings, and twelve stored slots. Showing five spoken defaults (In an hour, Tonight 7 pm, Tomorrow 9 am, Saturday morning, Next week) plus Choose... is the busy-mind version of that grid: fewer minus buttons in the person's face, labels that read like speech. Do not add a second time control on Add, and do not hide Choose....

**New: needs Tim's OK.** Dropping the twelve stored slots, removing customisation, or replacing shortcuts with a different picker.

### C. Nag until done

**In scope: polish of the nag copy and notification actions only.** The engine does not change. Reminders keep nagging until they are marked done. Notification actions stay Done, +10 min and Later... (Spec 14 names). Quiet hours and the three alert levels stay as they are. Copy stays factual: "Nags every 5 min until you mark it done." Do not add "you're late", "still not done", "overdue by 3 days", or any score for how long something has been open.

**New: needs Tim's OK, and not recommended.** Auto-stopping, auto-snoozing or auto-rescheduling a reminder because it has been open a long time. That would fight nag until done. Focus sessions, streaks and partner nudges are also out.

### D. The home list: now and next, not a shame dashboard

**In scope: polish of the Spec 14 Today tab and of `main`'s flat list.** Today is the first screen. It should answer two questions: what needs me now, and what is next.

1. **Now and next, not the whole future.** Retitle Overdue to **Now**, keep **Later today**, and tighten **Coming up** so Today shows only the next reminder after later today (or the next few, if several share the same time). Everything else already lives on All. Coming up must not list every future reminder. Done items stay off Today. `main`'s single list of open and done items must not be the first screen once Spec 14 lands.

2. **No red overdue counters.** Do not put a number on the Now heading, the Today tab, or any in-app badge that counts how many are open or late. Drop the alarm red from the section heading and the overdue time line. Keep red for the row that is actually nagging right now, for a permission that is blocking alarms, and for the free-tier cap line when the person is at the cap. Do not add a days-late line. If the Spec 12 widget and the notification group summary ship in v1, reword them as a factual count or the next title ("3 reminders", or the next thing due), not "%d overdue". That is polish of those existing surfaces, not a new widget.

3. **Gentle wording.** Keep Today's empty line. Do not replace it with "No reminders" or with praise that depends on a hidden backlog ("You're all caught up"). "Nag until done" stays, because that is the product.

4. **Collapse stale items; do not roll them.** If Now has more than a few rows, show the ones that are currently nagging first, then fold the rest behind a single line such as "N more still open". Tapping that line expands them. This is presentation only: due times, nags and All are unchanged.

**New: needs Tim's OK.** A fifth tab, or a separate Now and next screen that replaces Today and All. Hiding overdue items with no way to see them. Auto-rolling a stale reminder to a new due time. Overdue-day badges, weekly review charts, or a productivity dashboard.

## 4. Out of scope and acceptance

No change to the nag engine, exact alarms, the health check, repeats, quiet hours, Do Cloud, or Do Unlimited. No new v1 feature. No medical or ADHD language in the app, the website, or this spec's user-facing examples. Catalogue picker changes stay in Spec 11b.

Today opens on Now and next, not on a full dump of future or done reminders. No in-app overdue count or red overdue heading; a nagging row can still be red. Add still parses as the person types, with one Undo, and the spoken time shortcuts plus Choose... sit under the title. Marking done, nag intervals, notification actions, quiet hours and alert levels behave as they do today. Tests cover the Today grouping cap, the collapse of a long Now list, the absence of an overdue count on Today, and the banned late-shaming phrases (extend `DueWordingTest` or a small sister test). Phone check: a list with many open and future items still feels like now and next.

## Build notes (4 Dec 2026, AWST)

Built on `main` with Spec 14 in the v1 rebuild, in-scope items only. Not built: the always-visible capture bar, a fifth tab, or any other item marked New.

- **D1 Now and next.** `TodayGroups` has `now` (was `overdue`), `laterToday` and `comingUp`. Coming up holds only the next reminder after today, plus any that share its exact time. All is unchanged and still lists every open reminder.
- **D2 No red counts.** The Now heading is "Now", with no count and no alarm red. Due-time lines on rows are grey. Red stays on a nagging row's border and its "Nagging every N min" line, on permission banners and on the free-cap line. The Spec 12 widgets now show a factual count ("3 reminders", or the number with "reminders" on the small widget) in neutral colours, and their row due labels are no longer red. The notification group summary reads "3 reminders", not "3 overdue".
- **D3 Wording.** Today's empty line is unchanged. No "caught up", "late" or "overdue by" copy.
- **D4 Fold.** `NowFold` orders Now with nagging rows first, shows 3 and folds the rest behind "N more still open". Tapping it expands the list for the session (saved across rotation). Choice: when every Now row is nagging, which is the usual case because Do nags until done, the fold still applies after 3, so a long list stays short. Nags and notifications are not affected.
- **A, B, C.** Already met by Spec 14 (parse as you type with one Undo, five spoken shortcuts plus Choose..., factual nag copy "Nags every N min until you mark it done.").
- **Tests.** `Spec14bTest`: Coming up cap, the fold, Today render with no "Overdue" heading and no count, and a banned late-shaming phrase check on `strings.xml`. `Spec14LogicTest` and `Spec14RenderTest` updated for "Now".
- **Phone check (Tim).** With many open and future reminders, Today should feel like now and next: a short Now, one "N more still open" line, Later today, and one Coming up item.

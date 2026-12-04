# Spec 11b: Catalogue picker redesign

Owner: Gareth (PM). Build: a later coding agent, on top of the Spec 11, 15 and 17 picker (not against current `main`, which has no catalogue UI). QA: unit and website tests in CI, then Mark on the phone and a pass over the website. Status: **for Tim's review, 3 Dec 2026 (AWST).** Not yet approved to build.

Sources: Tim's feedback of 3 Dec 2026 (the grouping buttons feel weird; tickboxes on grouped jobs and Add buttons on ungrouped jobs are jarring; do not put the frequency in the item text; ticking an item such as the smoke alarm should reveal a slider that defaults to the recommended interval). The decided rental-inspection change (same day): `renter-inspection-prep` stops being a 3-monthly repeat and becomes a one-off that asks for the inspection date and reminds 2 days before. Spec 11 (`specs/11-stuff-you-should-do.md` on `do/spec-11-stuff-you-should-do`, draft PR #11); Spec 15 topics (`specs/15-catalogue-v2.md` on `do/spec-15-catalogue-v2`, draft PR #16); Spec 17 choose-how-often (`specs/17-no-location-frequency-us-first.md` on `do/spec-17-no-location`, draft PR #18) and `docs/decisions/2026-12-02-no-location-choose-frequency-us-first.md`; the website picker on `web/launch-prep` (`web/src/pages.js`, `web/assets/js/site.js`, `web/assets/js/mylist.js`), also live at the 3 Dec preview `https://do-website-beta.vercel.app/`; the shared table `docs/catalogue/frequencies.json`. Code facts below are from those branches, not from `main`.

**Why 11b, not 18.** Specs 11 to 17 already have numbers and open draft PRs. This is a redesign of the picker introduced in Spec 11 and later grouped (15) and given a frequency choice (17), the same lettered pattern as Spec 7b. It does not replace those specs. It amends their picker UI and one catalogue record, and should be built after they land, or as a follow-up on those branches.

## 1. Goal

One consistent way to pick Stuff You Should Do jobs, in the app and on the website. Every job is a tickbox row. Frequency is not written into titles, leads or row subtitles; when a repeating job is ticked, a slider offers that item's `choices` and starts on its `every` default. The awkward "Add the rest" / "Add all N" buttons go. The already-decided rental inspection change is included.

## 2. Starts from

The current picker, as built on the unmerged catalogue stack:

- **App (Specs 11, 15, 17).** First-run step 4 already uses tickboxes and a bottom "Add N reminders" action. Multi-job topics add "N more" / "Hide", plus "Check all" (step 4) or "Add all" (Catalogue tab and Today card). The Catalogue tab and Today card use Add / Added buttons for each job, which is the inconsistency Tim called out. Frequency is a tappable chip (`FrequencyChip`) that opens a dropdown of `choices`. `ItemText` also prints the interval under the title. `needsDate` opens `NeedsDateDialog`; cancelling leaves the job unticked. An item is added if any non-deleted catalogue reminder has its `templateId` (done or not). Touch targets already use `DoLook.MinTouch` (48dp).
- **Website (`web/launch-prep`, and the live preview).** Area pages are the surface in Tim's screenshots. A topic card shows the topic name, a lead of "Title every N. Why.", a "+N more" / "Hide jobs" toggle, and a button: "Add all N", "Add the rest", or "Add to my list" for a single-job topic. Expanding a multi-job card reveals tickbox rows with the frequency under the title (`howText`). Ticking a row, or pressing the button, writes the browser list immediately (`web/assets/js/site.js`). Topic pages and search results use "Add to my list" / "Add all" buttons. My list uses a "How often" `<select>`. Topic article bodies also discuss how often; that editorial copy is not the picker chrome (section 3E).

Customer-facing copy is already US English (Spec 17). Internal docs stay in Australian English.

## 3. Scope

### A. One selection pattern

Every job, grouped or on its own, is a tickbox row: title, optional why, then the control in section 3B or 3C once the row is ticked. No job uses an Add / Add all / Add the rest button as its way of being chosen.

**Multi-job topics** keep an expand/collapse text control ("+N more" / "Hide jobs"), with the count computed, never written into a string resource (Spec 15). They also get a **Select all** text toggle, not a filled button:

- None or some selected: "Select all" (TalkBack: "Select all in {topic}").
- All selected: "Clear" (TalkBack: "Clear selection in {topic}").
- Select all never says "Add the rest", "Add all N", "Tick all" or "Check all".
- Select all may be used while the topic is collapsed; doing so expands the topic so the chosen sliders or date fields are visible.
- Jobs already added (section 3D) are left as they are; Select all only changes jobs the person can still pick or clear.

**Single-job topics** are the same tickbox row, with no Select all and no expand control. They do not fall back to an Add button.

**App, confirm before creating reminders.** First-run step 4, the Catalogue tab, the Today card and the import confirm screen all use this pattern. Nothing is created until the person taps a sticky bottom action: "Add N reminders" (`sysd_add_n`, already in the app) when N is 1 or more, or a disabled "Nothing checked" when N is 0. The bar stays on screen while the list scrolls. Pre-ticked leads on first run stay as they are (Spec 15 / 17: one lead per topic, `preTick` only, never `needsDate`); each pre-ticked row already shows its slider at the default.

**Website, ticks update the browser list at once.** People build a list across area and topic pages, so a second confirm would fight that. Ticking adds the job to the browser list; unticking removes it (same as today's row tickboxes). There is no "Add all" / "Add the rest" / "Add to my list" button on area cards, topic asides, topic job cards or search results. A sticky bar (today's list bar, made sticky) shows "N jobs on your list" and "Review my list".

The Related suggestions under the Add field (Spec 11 section F5) stay one-tap "Add {title}" actions. They are not the catalogue picker.

### B. The frequency slider

When a repeating job is ticked (or is already on the website list), a slider appears under that row. It is the only place the picker shows how often the job will repeat.

- **Stops.** One discrete stop for each key in the item's `choices`, in that order (most often to least often, Spec 17). The thumb cannot sit between stops.
- **Default.** The thumb starts on `every`. If the person has already chosen a key (this session, a stored website choice, or a list-code choice on import), start on that key when it is still in `choices`; otherwise fall back to `every` with no message (Spec 17).
- **Label.** The current stop's plain-language `label` from `docs/catalogue/frequencies.json` is always visible, for example "Every month". Do not invent new wording; use the table. TalkBack names the job and the current label, and announces each change: "How often for Test the smoke alarms: Every month".
- **recommendNote.** If the item has one, show it under the slider when the chosen stop is less often than `every` (Spec 17). Hide it again if they return to the default or to a more-often stop.
- **Target and input.** The drag area is at least 48dp tall in the app (`DoLook.MinTouch`). Tapping a stop, dragging, and (where present) a key event all snap to a stop. On the website, a range input with `step="1"`, `aria-valuetext` set to the current label, and a visible `<label>` is enough; do not keep the My list `<select>` as the only control.
- **Saving.** The app writes the chosen key on Add, as Spec 17 already does through `CatalogueActions`. The website stores the choice with the list and carries a non-default choice in the list code (Spec 17 / `docs/web/LIST-FORMAT.md`). Edit in the app is unchanged: it already allows any repeat, including values outside `choices`.
- **This replaces** `FrequencyChip` and any printed interval on picker rows (`ItemText`'s interval line, website `howText` under tickboxes, "Every N" in `topicLead`).

### C. Edge cases

**One choice, or no choices.** If `choices` has fewer than two keys, show the one label as plain text and no slider. No current item is in this state (Spec 17 requires 3 to 5 choices). The rule exists for older files and for one-off items (section 3F).

**needsDate, still repeating** (lease end, insurance, car registration and the other current date jobs). Ticking reveals a date field, then the slider. The date is the next due date; the slider is how often it repeats after that. The existing date picker rules stay: today onwards, cancel leaves the job unticked (app) or, on the website, leaves it off the list. The website still does not put dates in the list code (section 4); Do asks for any missing date on import, one at a time, as Spec 15 already does.

**needsDate, one-off** (the rental inspection, section 3F). Ticking reveals a date field only: "Inspection date" (TalkBack includes the job title). No slider, no "Every 3 months". The reminder is due `remindDaysBefore` days before the date, at `suggestedTime`. If the picked date is fewer than `remindDaysBefore` days away, the reminder is due today at `suggestedTime` when that time is still ahead, otherwise in one hour, so it never starts already overdue. Cancel leaves the job unticked.

**Health items.** Same picker as everything else. Keep the existing health disclaimer on health topics ("This is a reminder, not medical advice..."). A `recommendNote` (for example the flu vaccine) still appears when a less-often stop is chosen. Health items are never sponsored (unchanged).

**Already added (app).** A job that already has a non-deleted catalogue reminder is shown ticked and marked "Added". It does not count towards N on the sticky button. It cannot be selected again. Unticking asks to remove it; confirming soft-deletes the reminder (Spec 11), after which it can be picked again. A one-off whose reminder is Done, or any soft-deleted reminder, does not count as added, so a new rental inspection can be picked with a new date. Repeating jobs still count as added when Done, because the next occurrence is already scheduled.

**Already on the website list.** The row is ticked. Unticking removes it from the browser list at once. "Added" in the app sense does not apply on the site.

**Undo (app).** After a successful "Add N reminders", a snackbar "N reminders added" with Undo soft-deletes just those new rows (Spec 9). After a confirmed remove of an already-added job, Undo restores that soft-deleted reminder. The website has no snackbar undo; unticking is immediate and is the undo.

**Rotation and process death.** Open topics, ticks, slider positions and typed dates are kept across rotation, as step 4 already keeps ticks. Website choices stay in `localStorage` (Spec 17).

### D. Copy rules

- **No frequency in titles, topic names, topic-card leads or picker row subtitles.** Do not write "every 3 months", "every year" or any other interval into that chrome. Area-page leads become the first sentence of the lead job's `why`, not "Title every N. Why."
- **US English** for every customer-facing string, catalogue text and website chrome (Spec 17). Internal docs and comments stay in Australian English.
- **Counts are computed**, never baked into a string resource (Spec 15 AT-12). "Add all 2" and "Add the rest" are removed, so they cannot come back as hard-coded phrases.
- **Buttons and toggles, exact words:** "Select all", "Clear", "+N more", "Hide jobs", "Add N reminders", "Nothing checked", "Review my list", "N jobs on your list", "Added". Do not invent marketing slogans.

Topic article pages may still discuss how often in the article body and in the short-answer list, because that is the guide, not the picker. Their add/pick chrome follows the same rules as area pages. FAQ structured data should not be the only place a frequency is stated if the visible article already states it.

### E. Data: how the picker uses each field

Unchanged fields keep their Spec 17 meanings. The picker reads them as follows:

| Field | In the picker |
| --- | --- |
| `id`, `version`, `title`, `why` | Identity, add metadata, row title, optional why. Title and why must not contain a frequency. |
| `topic` | Groups rows; supplies the topic name and Select all / expand controls. |
| `category` / `areas` | Which area page or first-run group the topic sits in. |
| `every` | Default slider stop. Required on repeating items. |
| `choices` | Slider stops, most often first. Required (3 to 5 keys, including `every`) on repeating items. |
| `interval` | Must match `every`, as today. Used when writing the reminder, not shown in picker chrome. |
| `recommendNote` | Under the slider when a less-often stop is chosen. |
| `needsDate` | Show a date field when ticked. |
| `oneOff` (new) | No repeat, no slider, no `every` / `choices` / `interval`. Requires `needsDate`. |
| `remindDaysBefore` (new) | Days before the picked date the reminder is due. Integer, 0 or more, default 0 (due on the date, today's behaviour). |
| `repeatFrom`, `suggestedTime`, `suggestedMonth`, `alertLevel`, `priority`, `preTick`, `related`, `keywords`, `health`, `link`, `ordinal` | Unchanged. `preTick` and lead order still decide first-run defaults. `health` still triggers the disclaimer. |

Schema 4, `catalogueVersion` 4. The parser still reads schema 3. `convert_sysd.py` validates the new rules: a one-off has `needsDate`, has no `every` / `choices` / `interval`, and may have `remindDaysBefore`; every other item still follows Spec 17. Existing reminder rows are not rewritten (Spec 15 section D).

### F. Rental inspection

Item `renter-inspection-prep`, current title **Get ready for the rental inspection**, topic "Inspections and condition". Today it is a repeating job (`every`: `3months`, `choices`: `3months`, `6months`, `year`, `needsDate`: false, `version`: 2).

Change it to a one-off date job, and bump `version` (to 3 or later, whatever the converter's next version is):

- `needsDate`: true, `oneOff`: true, `remindDaysBefore`: 2.
- No `every`, `choices`, `interval` or `repeatFrom`.
- Keep the title. Rewrite `why` so it does not imply a 3-month cadence, for example: "A tidy home and a list of issues makes inspections easier. Add the inspection date and Do reminds you two days before."
- `suggestedTime` stays 09:00. `preTick` stays false (it could not be pre-ticked once it is `needsDate` anyway).
- Its topic mate `renter-condition-photos` ("Take dated photos of the rental") stays a repeating job; only its row subtitle and the topic lead lose their frequencies, per section 3D.

A reminder already created from the old 3-monthly item is left alone. The Catalogue tab shows that item as added until that reminder is removed or, once this version ships and the new item is a one-off, until it is Done (section 3C).

## 4. Out of scope

Nico's 200 new items, and the separate wording pass (RCD/GFCI and other US-only terms). Custom frequencies outside an item's `choices` in the picker (Edit already allows any repeat). Carrying dates in the list code (the format has no date field; Do asks on import). Changing how repeating `needsDate` jobs other than this rental item work, except that they get a date field and a slider. The alarm engine, billing, Do Cloud, Play, Vercel and Firebase. Merging Specs 11 to 17. iPhone. New topics or a new information architecture. Sponsoring health items.

## 5. Acceptance tests

Host (unit, Robolectric, website tests; CI):

**AT-1. Asset.** The bundled catalogue parses as schema 4 with nothing skipped; ids are unchanged; `renter-inspection-prep` is one-off, `needsDate`, `remindDaysBefore` 2, no `every` / `choices` / `interval`; other items still have `every` and 3 to 5 `choices` including the default. A schema 3 file still loads.

**AT-2. Due date for a one-off.** Picking inspection date D at `suggestedTime` 09:00, when D is more than 2 days away, makes the reminder due on D minus 2 days at 09:00, with no repeat. When D is tomorrow, the due time follows section 3C (not already overdue, not D minus 2 if that is in the past). Cancel writes no reminder.

**AT-3. Slider values.** For an item whose `choices` are `6months`, `year`, `2years` and `every` is `year`, the slider has three stops, starts on "Every year", and saving with the thumb on "Every 2 years" writes that key. A stored or imported key that is not in `choices` falls back to `every` with no message.

**AT-4. No slider when there is nothing to choose.** A one-off shows only the date field. A fixture item with a single choice shows the label and no slider.

**AT-5. Selection pattern, app.** On a Robolectric render of step 4, the Catalogue tab, the Today card and import confirm: every visible job is a tickbox row; there is no "Add all", "Add the rest", "Check all", "Tick all" or per-row Add button; a two-job topic shows "Select all" / "Clear" and "+N more" / "Hide jobs"; a one-job topic shows neither; the sticky action reads "Add N reminders" and creates nothing until it is pressed; already-added rows are ticked, labelled Added, and excluded from N.

**AT-6. Selection pattern, website.** Built area, topic and search pages have a checkbox per job and no "Add all N", "Add the rest" or "Add to my list" button. Select all / Clear and Hide jobs are present only on multi-job topics. Axe (or the site's existing accessibility check) stays clean on an area page with one topic expanded and a row ticked.

**AT-7. Copy has no frequency in picker chrome.** Area-page leads, topic-card chrome, picker row titles and subtitles, and the corresponding app string resources do not contain "every 3 months", "every year", "every month" or "Every N" outside the slider label (and the allowed article body on topic pages). `renter-inspection-prep` title and why contain no interval. A test scans the built area pages and the catalogue titles / whys.

**AT-8. Undo and already-added.** Adding two ticked jobs, then Undo, soft-deletes both and they can be picked again. Removing an already-added repeating job, then Undo, restores it. A Done one-off does not appear as added, and a second add with a new date creates a new reminder.

**AT-9. Health and recommendNote.** A ticked health item still shows the disclaimer. For `health-flu-vaccine` (or any fixture with a `recommendNote`), the note is hidden at the default and visible on a less-often stop.

**AT-10. Existing tests and CI.** Catalogue purity, list-code fixtures, and the Spec 15 / 17 tests that still apply are updated for the new chrome and the rental item, not deleted. Debug and release unit tests and the website suite are green.

Phone (Mark with Tim) and a human website pass:

**AT-11. First run and Catalogue tab. Human.** On a test profile, step 4 and the Catalogue tab match AT-5 by eye. Ticking "Test the smoke alarms" reveals a slider on "Every month" that snaps to each choice and is usable with TalkBack (48dp target, label announced). Select all on "Inspections and condition" expands the topic, ticks both jobs, and shows a date field on the rental inspection and a slider on the photos job. The sticky button adds only the ticked, not-already-added jobs. Undo takes them off again.

**AT-12. Rental inspection on the phone. Human.** Picking a date 10 days ahead creates a one-off reminder due 2 days before, at 09:00, titled "Get ready for the rental inspection". It does not repeat. Marking it Done lets the item be picked again.

**AT-13. Website area page. Human.** On the built site (or a preview Tim has deployed; this work does not deploy to Vercel): a grouped card has no "Add the rest" or "Add all N"; a single-job card is a tickbox, not an Add button; the lead has no "every 3 months"; ticking a repeating job shows the slider; the sticky bar count updates; Review my list shows the same choice as a slider, and a reload keeps it.

## 6. Risks

- **An extra tap on the Catalogue tab.** Instant Add becomes tick, then "Add N reminders". That is the cost of one pattern. Mitigation: the sticky bar is always visible, and a single tick still only needs one confirm.
- **Website and app are slightly different on confirm.** The site writes the browser list on tick because the list is built across pages. If that feels inconsistent in review, the fallback is a per-page "Add N to my list" that still updates the same stored list.
- **List codes still cannot carry the inspection date.** People who build the list on the website will be asked for the date again in Do. Accepted, unless a later spec extends the list format.
- **Old 3-monthly rental reminders are not migrated.** Anyone who added the item before this change keeps the repeat until they remove it.

## 7. Calls

Defaults the builder should use, unless Tim walks them back:

1. **Spec number 11b**, built after (or on top of) Specs 11, 15 and 17, not against current `main`.
2. **Keep the title** "Get ready for the rental inspection". The shorter "Rental inspection" is available if Tim prefers it.
3. **Website ticks apply immediately**; the app confirms with "Add N reminders".
4. **Topic articles may still discuss how often** in the body. Picker chrome may not.
5. **`remindDaysBefore` is a general field**, used first on this rental item, default 0 elsewhere.
6. **A Done one-off can be added again.** Repeating jobs cannot, until they are removed.
7. **No Vercel, Firebase or Play work in this PR**, and no merge of this branch until Tim says so.

## Open questions for Tim

1. Is the 11b number right, or would you rather this was Spec 18?
2. Keep "Get ready for the rental inspection", or shorten it to "Rental inspection"?
3. On the website, is "tick updates the list at once" right, or do you want a confirm button there too?
4. Should topic guide pages still say how often in the article text?

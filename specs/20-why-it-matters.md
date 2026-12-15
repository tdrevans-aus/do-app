# Spec 20: "Why it matters" says why it matters

Owner: Gareth (catalogue and app). Website: Claude (`web/`). Decision: Tim. Status: **draft for Gareth, 5 December 2026 (AWST).**

Sources: Tim's feedback of 5 December 2026 on the website's job pages, about `digital-domain`: "This isn't a very good why it matters. 'Put the renewal date in Do...' sounds like more marketing. 'Use the real due date' also isn't why it matters. 'so a domain or personal website cannot silently expire' is why it matters but reads like technical shorthand." Tim asked for a spec for Gareth. Spec 15 (catalogue v2) and Spec 17 (US English, no location) set the catalogue's wording rules. Customer-facing copy is US English. Internal docs are Australian English.

## 1. The problem

Each catalogue item has one `why` string. The website shows it under **Why it matters** on every job page. The app shows it in Picks when asked (`SysdScreens.kt`). Many of the 150 `why` strings are not a reason:

- **Instructions.** "Turn off every faucet and water-using appliance… Read the water meter…" (`home-water-meter-test`).
- **Notes to us.** "This is separate from cleaning the dryer vent and duct" (`home-dryer-lint-filter`). "This sits beside the existing phone and computer backup reminders" (`digital-photo-offsite`).
- **Source citations.** "CSIA cites NFPA 211…" (`home-chimney-sweep`), "MedlinePlus covers carbon monoxide risks" (`home-co-alarm-test`), "Whirlpool publishes a clean-washer procedure" (`home-washer-clean`). The topic's Sources section already links these.
- **Do marketing.** "Put the renewal date in Do…" (`digital-domain`). "Add the inspection date and Do reminds you two days before" (`renter-inspection-prep`).
- **Safety steps mixed in.** The website guesses which sentences are safety advice with a word list (`splitWhy` in `web/src/lib/text.js`). That guess is fragile.

## 2. The rule for `why`

`why` answers one question: **what goes wrong if you forget this, or what do you get by doing it?**

- One or two short sentences, in plain words a non-expert would use.
- It is about the person's home, car, money, family or health, not about Do. It never names Do, the app or a reminder.
- No how-to steps, no safety steps, no source names, and no references to other items.
- Health items keep one short pointer to a professional (doctor, dentist, pharmacist and so on), as now.
- US English. The banned words of Spec 15 and Spec 17 still apply.

Example (`digital-domain`):

- Now: "Put the renewal date in Do so a domain or personal website cannot silently expire. Use the real due date."
- Proposed: "If a domain lapses, your website and any email on it stop working, and someone else can buy the name."

## 3. Two new optional fields

What moves out of `why` goes into two new optional fields, so nothing useful is lost:

| Field | Type | What it holds | Example (`home-gutters-clean`) |
|---|---|---|---|
| `how` | string or null | How to do it: steps and tips. At most three sentences. | null |
| `safety` | array of strings, may be empty | One safety step per string. | ["If you do it yourself, use a stable ladder, don't go up alone and keep clear of power lines.", "Hire a professional for a second story or a steep roof."] |

- Both fields are optional. An old app reading a new catalogue ignores them.
- The converter (`docs/catalogue/convert_sysd.py`) passes them through to `sysd.json`. It also checks the section 2 rules it can test: no "Do " as a word, no "reminder", no "separate from", no source names from the topic's `sources`, at most two sentences, at most 220 characters.

## 4. Where each field shows

| | App | Website job page |
|---|---|---|
| `why` | Picks, as now. It reads better because it is now one short reason. | **Why it matters** |
| `how` | Not in v1. Gareth decides later. | **How to do it** (new section, when present) |
| `safety` | Not in v1. Gareth decides later. | **Doing it safely** (from the field; the word-list guess is removed) |

The website changes are Claude's, made once the new catalogue lands in `web/catalogue/`.

## 5. Versions and codes

- Each item whose `why` changes goes up one `version`, following the existing rule in the converter.
- Ordinals and ids do not change, so list codes and shared lists are unaffected.
- `frequencies.json` does not change.

## 6. The draft rewrites

`docs/catalogue/why-rewrite-draft.json` has a proposed `why`, `how` and `safety` for all 150 items. It also has the current text (`whyNow`) for side-by-side review. It was checked against section 2:

- No Do, source names or "separate from".
- No banned words.
- Health items name a professional.
- `why` is at most two sentences.

Gareth owns the wording and makes the final call. Where a draft loses something that matters, put it back in `how` or `safety`, not in `why`.

## 7. Acceptance tests

1. **AT-1.** Every item's `why` passes the converter checks in section 3. The build fails if one does not.
2. **AT-2.** No `why` contains "Do" as a word, "reminder", "separate", or the name of any of its topic's sources.
3. **AT-3.** Every health item's `why` names a professional (the existing website test `QA: health pages … ask a health professional` keeps passing).
4. **AT-4.** Every sentence of the old `why` either stays in `why` or appears in `how` or `safety`, unless it is a source citation, a note about other items, or about Do. The draft file makes this easy to check side by side.
5. **AT-5.** The website shows **Why it matters**, then **How to do it** when `how` is set, then **Doing it safely** when `safety` is non-empty. `splitWhy` is gone.
6. **AT-6.** List codes made before the change still import unchanged (ordinals untouched).

## 8. Not in scope

- New items, merged topics and popularity ordering (already on #26).
- Showing `how` and `safety` in the app.

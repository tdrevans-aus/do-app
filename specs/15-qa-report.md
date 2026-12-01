# Spec 15 QA report: Stuff You Should Do catalogue v2

QA: Claude test agent. Branch `do/spec-15-catalogue-v2`, reviewed head `b0ad597` (base `cc94776`). Run window: Tue 1 Dec 2026, 17:34 to 17:55 AWST. No device: the phone checks in section 5 were not run.

## Verdict
**Pass with fixes.** The build is sound: every build and every one of the build agent's 485 tests pass, the asset regenerates byte-identically, the overlay model, topics and pre-tick rules behave as specified across every region and area pair, and the shared wording is global. Before release, fix one medium code bug (Today card loses the date questions after "Add all" on the head start), one medium safety wording gap (roof space and live wiring), and the low items below. QA added 16 tests; 4 fail on purpose and name the bug they expose.

## Commands
| Command | Result |
| --- | --- |
| `./gradlew --no-daemon --max-workers=2 assembleDebug testDebugUnitTest lintDebug` at `b0ad597` | BUILD SUCCESSFUL; 485 tests, 0 failed, 1 skipped |
| Same, with QA tests (`--continue`) | assembleDebug and lintDebug pass; 501 tests, 4 failed (the QA tests below), 1 skipped |
| `-PexactAlarmMode=SCHEDULE assembleDebug testDebugUnitTest lintDebug --continue` | Same: build and lint pass, the same 4 QA failures only |
| `assembleRelease` | BUILD SUCCESSFUL |
| `python3 -I docs/catalogue/convert_sysd.py` | "60 items, 40 topics"; `git status` clean afterwards, so the asset is byte-identical |
| Version check (script): v1 asset from `cc94776` against v2 | Every item whose title, why, interval, regions or other job fields changed is version 2; none unchanged is bumped; priorities and preTick unchanged |

No HTTP 429 seen.

## Acceptance tests
| AT | Verdict | Notes |
| --- | --- | --- |
| 1 Asset | Real | Parses clean, schema 2, ids stable, topics in the file |
| 2 Shared text global | Real | Gap: topic names are shared text too; QA `topicNamesAreSharedTextToo` (passes) |
| 3 Region keys | Real | |
| 4 Overlay | Real | NSW, AU, WA, outside all pinned. Schema-1 compatibility not tested by the build: see bug 2 |
| 5 Topics | Real | |
| 6 No duplicate topic | Real | WA only, 11 area sets. QA widens to 5 regions and all 37 single, pair and empty area sets (passes) |
| 7 Pre-tick | Real | QA adds the same across regions (passes) |
| 8 New items | Real | |
| 9 Safety wording | Real, but pins words only | Does not catch the roof-space gap (bug 3); QA adds a generic hazard-word check (passes) and the roof-space test (fails) |
| 10 Render | Real for the Catalogue tab and step 4; weak for the Today card | Today card test feeds a static card that never goes away, so it cannot see bug 1 |
| 11 Old reminders | Trivial | Loads the asset and checks an untouched Room row plus a source grep; nothing in the load path could touch the row. Acceptable as a guard, not as evidence |
| 12 No hard-coded counts | Real | |
| 13 Core purity | Real | |
| 14 Suite | Real | Confirmed independently (counts above) |

## Bugs
| # | Severity | Where | Bug | QA test |
| --- | --- | --- | --- | --- |
| 1 | Medium | `app/src/main/java/com/evansappstudio/doapp/ui/SysdScreens.kt:785` (`askQueue` inside `TodayCard`), with `SysdViewModel.addAll` and `SuggestionPolicy.headStart` (rule 1) | On the head-start card, "Add all" adds the jobs without a date, which marks the head start followed and adds a reminder; `refreshCard` then returns no card, `TodayCard` leaves composition and its date queue goes with it. The `needsDate` job is silently never asked for. Repro: WA, Pets only, skip first run, next day "Add all in Microchip and registration": the microchip check is added, the registration renewal is dropped. The Insurance topic (both jobs need a date) loses the second date the same way. Fix: hoist the queue (and `NeedsDateDialog`) to `ReminderApp` or the view model. | `Spec15QaRenderTest.headStartAddAllStillAsksForTheDateAfterTheCardGoes` (fails); control `todayCardAddAllAsksForTheDateWhileTheCardStays` (passes) |
| 2 | Low | `app/src/main/java/com/evansappstudio/doapp/catalogue/Catalogue.kt:166`, `Region.kt:144` | A schema-1 `stateRules.why` was a full replacement (v1 NSW: shared sentence plus the NSW line). Read as a v2 overlay it is appended, so a schema-1 file gives NSW "Pressing the test button ... Check your state's recommended interval. Pressing the test button ... NSW guidance says ...". Only bites if a schema-1 file is ever read (the bundled asset is schema 2), but the spec promises schema 1 still reads. Fix: for schema 1, keep the rule's why as a replacement (or strip a leading copy of the shared why). | `Spec15QaTest.schema1StateWhyIsNotDuplicatedWhenReadAsAnOverlay` (fails); `schema1FileStillParsesWithStateRulesAsLocalRules` (passes) |
| 3 | Medium (safety content) | `docs/catalogue/sysd-starter.json:192` (`home-roof-check`) | "check the roof space for leaks if you can reach it safely" invites people into the roof space with no electrical warning. WA Building and Energy reports five fatal electric shocks in Perth and South West roof spaces since 2011 and asks people to switch off at the switchboard first; Qld ESO says step only on joists. See the suggested wording below. | `Spec15QaTest.roofSpaceAdviceCarriesTheElectricalWarning` (fails) |
| 4 | Low (accessibility) | `SysdScreens.kt:534`, `:707`, Today card at `:817` | The jobs a topic reveals are placed above its "N more" / Hide button. After a TalkBack user activates "Show 1 more job in Smoke alarms", focus stays on the button and the new job is behind them in reading order. Fix: put the revealed rows after `TopicActions`, or move focus to the first revealed row. | `Spec15QaRenderTest.revealedJobsFollowTheButtonThatRevealedThem` (fails) |
| 5 | Low | `SysdScreens.kt:633` (Catalogue tab), `:785` | The date queue uses `remember`, not `rememberSaveable` (step 4 uses saveable): a rotation mid-queue drops the remaining dates. Tapping a single `needsDate` row on step 4 while a "Tick all" queue is showing replaces the queue. | Not tested (needs configuration change) |
| 6 | Info | `app/src/main/java/com/evansappstudio/doapp/ui/ReminderViewModel.kt:54` | `catalogueWhy` reads settings and filters all 60 items on every Edit recomposition. Cheap today; worth remembering. For an old reminder whose item changed, Edit shows the v2 why under the v1 title (for example "Clean out the gutters" with the ladder advice). That matches the spec and is safer; no version note is shown. A merged v1 id (`renter-smoke-alarm-test`) shows no box, as before. | `aV1IdThatWasMergedAwayHasNoItemSoEditShowsNoBox` (passes) |

Migration otherwise checked: no Room change, `templateVersion` is written from `item.version` and only read by backup and the debug log, `BackupCodec` is untouched, existing reminders are never rewritten.

## Accessibility
- Expand buttons: content descriptions name the topic and state ("Show 1 more job in Smoke alarms", "Hide the other jobs in Smoke alarms"), 48 dp minimum, label changes with state. No `stateDescription`/expanded semantics; acceptable since the label carries state.
- Add all / Tick all name the topic ("Add all in Air-con"); disabled when everything is added (QA `topicButtonsNameTheTopicAndTheirState`, passes).
- Reading order: bug 4. The topic name above a lead is plain text, not a heading; consider `semantics { heading() }` so TalkBack users can jump between topics.

## Content: items with problems
| Item | Problem | Suggested wording |
| --- | --- | --- |
| `home-roof-check` | Roof-space line has no electrical or fall warning (bug 3) | "From the ground or with binoculars, look for loose or cracked tiles, rust or lifted sheets. Check the roof space for leaks from the hatch with a torch; if you go in, switch the power off at the switchboard first and step only on the joists. Don't climb onto the roof: book a roofer if anything looks wrong." |
| `renter-report-problems` | "Fixing leaks, roofs and gutters is your landlord's job" is too absolute: a tenant who caused a blockage or damage can be liable (Qld RTA, Tas CBOS), and leases can assign small tasks. Title is 61 characters, the longest in the catalogue; check it wraps on step 4 | "Fixing leaks, roofs and gutters is usually your landlord's job, and a written report gets it done and keeps a record. Report before the wet or cold season and as soon as you spot a problem; don't climb up to check." Title option: "Report leaks, roof or gutter problems" |
| `home-gutters-clean` | Ladder rule is good; missing two common hazards: overhead power lines and second-storey gutters | "Blocked gutters can overflow into the roof and walls. If you do it yourself, use a stable ladder, don't go up alone and keep clear of power lines; book someone for a second storey or a steep roof." |
| `home-hot-water-check` | "as the maker's guide says" reads oddly; the v1 relief-valve check was dropped, and "keep clear of hot water from the relief valve" implies operating it without saying so. Many makers ask owners to ease the valve lever every 6 to 12 months | "Look around the unit for leaks, rust or scorch marks. If the maker's guide says to ease the relief valve lever, do it gently and keep clear of the hot water. Leave gas, electrical and valve repairs to a licensed plumber or electrician, and call your gas emergency line if you smell gas." |
| `home-water-meter-test` | Method is right in shape; one hour sits within utility advice (Water Corporation: an hour or longer; Yorkshire Water: 30 minutes; GWM Water: 2 hours). Missing: let cisterns refill first, turn off irrigation, check the low-flow dial. Apartments often have no own meter | "Turn off every tap and water-using appliance, including irrigation, and let toilets finish filling. Read the water meter, then again after an hour without using water. If it has moved, or its small leak dial is turning, call a licensed plumber." |
| `home-leak-check` | "the hot water system's drain" is vague | "... and at the hot water system's overflow pipe ..." |
| `home-safety-switch-test` | Shared 3-month interval is between overseas guidance: BS 7671:2018 (UK) and NICEIC now say every 6 months; US advice for GFCIs is monthly. "RCD" is the UK/AU name; US readers know GFCI | Keep 3 months for now (only Australia resolves), but source-check before any GB/US overlay; consider "safety switch (RCD or GFCI)". Optional: "Clocks and some appliances may need resetting afterwards." |
| `home-smoke-alarm-expiry` | Correct (Fire and Rescue NSW, ACT ESA, SA MFS: replace every 10 years). Gap: replaceable batteries | Optional addition: "Replace any replaceable battery every year." |
| `car-tyre-rotation`, `car-tyre-pressure` | "tyre" spelling; US "tire". Not a banned word and consistent with Australian English, but not neutral | Note for a US overlay; no change now |
| `kids-health-check` | "child health nurse" is an AU/NZ term (UK health visitor, US paediatrician) | "Ask your doctor or nurse how often." |
| `money-will-review` | "trustee service" is mainly an AU/NZ term | "Talk to a lawyer or a will-writing service." (optional) |
| `kids-school-forms`, `pets-microchip-details` AU overlay | "Check your state's rules." does not say which rules | Carried from Tim (28 Nov); fine, flag for Tim |

Checked and fine: all health items (each only defers to a doctor, dentist, nurse, pharmacist or optometrist; every Health item has `health` true and no link, so none can be sponsored); `pets-flea-tick` (permethrin dog spot-ons are toxic to cats: PDSA, iCatCare, VMD); `car-fluids-check`; `home-dryer-vent-clean`; `home-aircon-*`; `home-termite-inspection`; renter items other than the report; overlays attached to the right codes (`AU` everywhere, `AU-NSW` for the 6-month safety switch, energy plan hidden in `AU-WA`, `AU-TAS`, `AU-NT`); no banned word in any title, why or topic name; region moves to `"*"` match Spec section A.

## Safety findings
1. Medium: roof space and live wiring (`home-roof-check`), above.
2. Low: gutters omit power lines and second storey.
3. Low: hot water omits "if you smell gas".
4. Low: renter report wording overstates the landlord's duty.
5. Good: no item tells anyone to get on a roof; ladder, gas, electrical and chemical jobs each name a licensed professional or "don't climb" (QA `everyHazardJobNamesAProfessionalOrSaysNotToClimb`, passes).

## Source-check list (before release)
From the Build notes: the three new jobs; roof and gutter wording; every safety line; dog treatments and cats (spot-checked, true); hot water relief valve; 3 months as the shared safety switch interval (spot-checked: UK now 6 months, US monthly); skin cancer rate overlay (Cancer Council); CTP overlay (NSW buys CTP separately as a Green Slip, so "may" matters); bushfire gutters overlay; energy plan hidden in Tasmania and the NT.

QA adds:
- Roof-space electrical hazard advice (WA Building and Energy "Working in the roof space"; Electrical Safety Office Qld "Roof spaces").
- Gutter responsibility in rentals (Qld RTA "Drains and gutters", CBOS Tasmania repairs obligations, Victoria rental provider guidance).
- Water meter test duration and method (Water Corporation WA leaks page; local utility guidance varies from 15 minutes to overnight).
- Smoke alarm 10-year replacement (Fire and Rescue NSW, ACT ESA; spot-checked, true) and yearly battery replacement.
- Tax return dates (ATO: 30 June year end, 31 October for self-lodgers; matches).
- "child health nurse" and "trustee service" as global terms.

## QA tests added
`app/src/test/java/com/evansappstudio/doapp/catalogue/Spec15QaTest.kt` (two classes, 16 tests):
- `Spec15QaTest` (pure): schema-1 parse; **schema-1 why duplicated (fails, bug 2)**; merged v1 id; topic names banned-word check; local whys never repeat the shared why; health items defer and carry no link; hazard words need a professional; **roof-space warning (fails, bug 3)**; picks and pre-tick across 5 regions and 37 area sets; insurance lead by region; Today cards one job per topic for every month, area and region; head start stops after an add.
- `Spec15QaRenderTest` (Robolectric): Today card date dialog with the card kept (control); **head-start Add all loses the date (fails, bug 1)**; **revealed jobs above their toggle (fails, bug 4)**; topic button labels and disabled Add all.

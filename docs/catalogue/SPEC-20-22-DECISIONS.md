# Spec 20 and Spec 22 decisions

Tim approved both specs on 16 December 2026 and said the work could proceed without further sign-off. Customer-facing text is US English. This note is the record of the calls.

## Spec 20: why it matters

`docs/catalogue/why-rewrite-draft.json` had a proposed `why` for all 150 items. Each one was read against the current text.

- **142 applied.** The draft says what goes wrong if the job is forgotten, or what you get by doing it.
- **8 rewritten.** The draft was still an instruction, marketing, weaker than the current text, or ungrammatical.
- **0 rejected.** None of the current texts was kept in place. Where a draft lost a useful step, that step is in `how` or `safety`.

Rewrites:

| Job | Why it was rewritten |
| --- | --- |
| `renter-inspection-prep` | The draft's idea was right (the Do marketing had to go) but the grammar was wrong ("a list of issues ready makes"). |
| `home-house-cleaning` | "Without you having to think about it" is marketing. The new line says dirt builds up into a bigger job. |
| `home-lawn-care` | "Without you doing the work" is the same kind of line. The new line says a neglected lawn is harder to bring back. |
| `home-window-clean` | "They usually get left" is a note, and weaker than saying the glass gets hard to see through. The ladder warning stays in `safety`. |
| `home-bore-pump` | Missing comma after "If the pump fails". |
| `money-super-check` | The 401(k) or pension gloss had moved into `how`, so the page would have lost it. It is back in `why`. |
| `home-termite-inspection` | The draft dropped "where termites are a risk", which matters because termites are not a risk everywhere. |
| `health-hearing-test` | "Book a check" is an instruction. The second sentence now asks the doctor, which is what the other health items do. |

`digital-domain` was applied as written. It is the example in the spec:

> If a domain lapses, your website and any email on it stop working, and someone else can buy the name.

`how` and `safety` are in the catalogue data. The app does not show them. The website pages were not redesigned; that display is still Claude's.

Every item's `version` went up by one because every `why` changed. Ordinals did not change.

## Spec 22: sources

Every drafted link was opened. A link that returned 404, a redirect loop, an empty block page, or a timeout, or whose page did not support the note, was dropped or replaced. Notes were rewritten where the page said something different from the draft. The privacy note says NCSC, not "Centre", because that spelling is banned on the site. The IRS link is labelled "401(k) and IRA contribution limits" so the page does not show a dollar figure.

Fourteen links failed:

| Draft link | What happened | What replaced it |
| --- | --- | --- |
| DOE Energy Saver evaporative coolers | 404 | DOE Building America guide, `basc.pnnl.gov`. The page says service at least twice a year, not monthly, so the note says that. |
| HUD `KeepYourHomeHealthyandSafe.pdf` | 404 | HUD healthy-homes guide on govinfo, which lists tasks by day, week and month. |
| HUD top-ten renters PDF | 404, and the HTML shell has no tips | HUD renter guide that says keep records and put repair requests in writing. The note no longer claims a move-in checklist. |
| FTC data-breach PDF on bulkorder.ftc.gov | 404 | Dropped. IdentityTheft.gov already on that topic explains what to do after a breach. |
| UF/IFAS termite publication IN1277 | Redirect loop | Dropped. NC State Extension remains. |
| University of Maryland lawn aeration | Access denied | Dropped. Iowa State University Extension remains, and it is what the note cites. |
| AAA newsroom article on maintenance (2014) | 404 | Dropped. The AAA battery article remains. The note no longer says AAA sets a two-year brake-fluid interval. |
| Kelley Blue Book coolant flush | Did not load (access denied, then a timeout) | Dropped. The note no longer cites a two-year or five-year split. Coolant timing is left to the owner's manual. |
| MetLife beneficiaries | Access denied, and it is only a commercial page | IRS page on reviewing beneficiaries after marriage or a new child. |
| AVMA Check the Chip page | A block page with no article | AVMA microchipping brochure, which says to scan the chip at least once a year and to keep collar tags current. |
| Colorado State veterinary dental page | Blocked, no article | Dropped. The AVMA dental page remains. It does not set a yearly exam, so the note says the yearly exam is common practice. |
| FDIC Money Smart | Timed out | Dropped. The CFPB fees guide remains, and it does say to compare fees. |
| CDC bike-helmet PDF | Did not load | Dropped. The NHTSA fit guide remains. It shows how to fit a helmet and says not to buy one to grow into. It does not set six months. |
| New Jersey alignment PDF on njconsumeraffairs.gov | The file now loads from `dca.njoag.gov` | The URL is the address that serves the same PDF. It does say at least once a year, or every 10,000 miles. |

A few other addresses were updated to the page they redirect to on the same site (EPA sprinkler spruce-up, the EPA checklist, Colorado State winterizing, the DOE solar maintenance page, and the AAO vision statement). Those pages loaded.

Same-site redirects that still showed the right page were not counted as failures. Pages that answered only after a real browser got past a bot check, and whose text supported the note, were kept. That includes NADRA, the NAIC articles, NHTSA recalls and car seats, Safe Kids, the State Department child-passport page, and the NHTSA helmet guide.

Every one of the 41 topics now has `sources`, `sourcesNote` and `sourcesChecked` (`2026-12-16`). No topic note says "not a cited standard".

## The 10 intervals

The official or professional source wins when it clearly sets a different interval. The current interval stays when the sources do not agree on a replacement.

| Job | Decision | Reason |
| --- | --- | --- |
| `home-retic-service` | **Yearly** (was 6 months). 6 months and 3 months stay as choices. | EPA's WaterSense checklist puts "check the irrigation system for breaks and leaks" under "Do this once per year". |
| `home-garage-door` | **Monthly** (was yearly). Choices are month, 3 months, 6 months and year. | CPSC says inspect the door and opener every 30 days, including the reverse test. A professional service is for a door that is not balanced, not a yearly booking. The recommend note says so. |
| `home-pest-treatment` | **Stays at 3 months.** | NC State describes a professional inspection and does not set a spray interval. There is no source for a different number, so the default stays as common practice for a pest-control plan. |
| `home-security-system` | **Monthly** (was 6 months). Choices are month, 3 months, 6 months and year. | Calgary Police say test the system monthly. The backup battery is a yearly technician check and lasts about 3 to 5 years, which is a different action. |
| `home-solar-output` | **Monthly** (was 3 months). Month was already a choice. | The Department of Energy checklist says the owner should check AC output monthly, near noon on a clear day. |
| `home-solar-service` | **Stays at 2 years.** | The DOE maintenance page gives multi-year ranges for larger systems. It does not set a home service date, and a commercial "yearly" claim is not an official source. The installer's schedule still decides. |
| `car-coolant-flush` | **Stays at 3 years.** | The Kelley Blue Book page did not load, so the two-year versus five-year split was not confirmed. No opened source sets one interval. The owner's manual decides. |
| `health-hearing-test` | **Stays at 2 years.** | ASHA's current page says there is no single schedule for adults. The older "every 3 years after 50" line is not on that page, so it is not a reason to change. |
| `health-heart-check` | **Stays at 2 years.** | The American Heart Association says blood pressure at least yearly, and cholesterol every 4 to 6 years for adults at normal risk. Those are different tests, and each already has its own job. Neither number is the interval for this combined check. |
| `money-retirement-beneficiaries` | **Stays yearly.** | The IRS says to review beneficiaries after marriage or a new child. No regulator sets a yearly interval, so the yearly check stays as common practice. The MetLife link was replaced with the IRS page. |

The `home-garage-door` and `home-security-system` rows above are the Spec 22 call. Tim changed both again later the same day. The next section is the one in force.

## Two defaults changed back

Tim changed these two on 16 December 2026. Each default goes back to the interval it had before it was set to monthly. The choice lists already include the new default, so they stay. Each item's version goes up by one. Ordinals do not change.

| Job | Decision |
| --- | --- |
| `home-garage-door` | **Yearly** (was monthly). Choices stay month, 3 months, 6 months and year. |
| `home-security-system` | **Every 6 months** (was monthly). Choices stay month, 3 months, 6 months and year. |

The garage door recommend note still says "CPSC says inspect the door and opener every 30 days." The Garage and access source note still says CPSC says to inspect every 30 days, including the reverse test, and to have a professional service the door when it is not balanced. The Home security source note still says Calgary Police say to test the alarm monthly, and to have a technician check the backup battery every year. None of those lines says the catalogue default is monthly, so the wording is unchanged. No new source was added.

# Spec 22: Sources for the 41 topics without one

Owner: Gareth (catalogue). Draft: Claude. Decision: Tim. Status: **draft for Gareth, 7 December 2026 (AWST).**

Source: Tim, 7 December 2026: "Surely we need some kind of source - even if it's a link to a reddit that says this is common practice?" Tim approved this order: a government or official body, then a manufacturer or manual, then an industry or trade body, then a well-known consumer guide, and a forum only as a last resort.

## 1. The gap

41 of the 92 topics in `sysd.json` have no `sources`. Their pages say only "This interval is a common practice suggestion, not a cited standard."

## 2. The draft

[`docs/catalogue/sources-draft.json`](../docs/catalogue/sources-draft.json) has, for each of the 41 topics:
- `sources`: 1 to 4 links, mostly US government (EPA, CPSC, NHTSA, DOE, HUD, FTC, IRS, NAIC, CDC), then professional bodies (AAP, AVMA, AHA, ASHA, American Heartworm Society, NADRA, Carpet and Rug Institute), university extension services and AAA. Two topics have only a commercial source (MetLife for retirement beneficiaries; Kelley Blue Book alongside two official sources for coolant).
- `sourcesNote`: replaces the "common practice" line with what the sources say and which part is still common practice.
- `flags`: intervals the sources disagree with.

Every topic now has at least one source. No forum links were needed.

**The links have not been opened yet.** They come from web search results; this environment can't reach outside sites. Before they go in the catalogue, run `npm run check-sources -- --catalogue ../docs/catalogue/sources-draft.json` (the GitHub Actions source-links workflow can run it) and read each page against its `sourcesNote`.

## 3. Intervals to decide (Tim and Gareth)

| Job | Now | What the sources say |
| --- | --- | --- |
| `home-retic-service` | 6 months | EPA: check the irrigation system once a year |
| `home-garage-door` | yearly service | CPSC: test the auto-reverse monthly (maybe a separate job) |
| `home-pest-treatment` | 3 months | No source for routine treatment |
| `home-security-system` | 6 months | Police alarm guide: test monthly |
| `home-solar-output` | 3 months | DOE checklist: check output monthly |
| `home-solar-service` | 2 years | No source; commercial guides say yearly; installer warranty decides |
| `car-coolant-flush` | 3 years | 2 years (conventional) or 5+ years (long-life); owner's manual |
| `health-hearing-test` | 2 years | ASHA: no single schedule; older advice every 3 years after 50 |
| `health-heart-check` | 2 years | AHA: blood pressure yearly, cholesterol every 4 to 6 years |
| `money-retirement-beneficiaries` | yearly | Only a commercial source; keep "common practice"? |

## 4. Acceptance

1. Each URL in the draft loads and supports its `sourcesNote`; any that doesn't is replaced or dropped.
2. The 41 topics get `sources`, `sourcesNote` and `sourcesChecked` in `sysd.json`.
3. On the website, no topic page says "not a cited standard".

# Decision: no location, choose how often, US first

**Date:** 2 Dec 2026 (AWST, Australia/Perth)
**Decided by:** Tim Evans
**Status:** Decided. Building from 2 Dec (Tim: go). The spec is `specs-drafts/17-no-location-frequency-us-first.md`.

This replaces parts of the 28 Nov catalogue decisions and Spec 15 (catalogue v2): the local rules overlay, regions and "Using WA rules". It also replaces the 1 Dec global-first wording decision where the two disagree.

## Context

Spec 15 and the website both ask, or work out, where the person lives, so they can show local rules (Australian states so far). Tim's view: people don't want to tell Do where they live, and it doesn't scale. Australian states lead to US states, Canadian provinces and so on, which means a dropdown of hundreds of places and hundreds of rule sets to source and keep correct. A small studio can't keep that up, and a wrong local rule is worse than a sound general one.

Also, the catalogue sets one frequency per job (for example, test smoke alarms every month). Someone who never tests their smoke alarms might happily start doing it every 3 months, and that's far better than never. They should be able to choose.

## Decisions

1. **No location for now.** No "where you live" picker, no state or country rules, no region worked out from the time zone, and no region in the list code. Tailoring suggestions by location may come later; not yet.
2. **One sensible default per job, chosen for anywhere.** Where advice differs between countries, pick a reasonable middle. If in doubt, follow US advice.
3. **People choose how often.** Each job has a default and a few other choices (for example, every month, every 3 months, every 6 months, every year). This applies on the website list, on Do's picks and import screens, and (as now) in Edit. For safety jobs, show the recommended frequency gently (for example, "Most fire services say monthly") but allow any choice without fuss. Less often is better than never.
4. **Wording works anywhere.** Jobs that apply only in some places say so ("if termites are a risk where you live"; "your retirement savings (401(k), pension or super)"; "car registration", not "rego"). People who don't need a job don't add it. No job is hidden by place.
5. **US first.** The US is the biggest market, and people everywhere are used to US defaults. If in doubt, choose US jobs, wording and sources.
   - **Customer-facing text uses US English** (app, website, catalogue, store listing): "tires", "color", "organize". Internal documents stay in Australian English.
   - **Sources:** each topic shows 2 or 3 example links, US first, then others where useful (for example the UK or Australia), plus "check your local advice". No per-place rule notes.
   - **Never print an emergency number** (911, 000, 999). Say "call emergency services".
6. **Prices:** Google Play sets local prices, so nothing breaks. The website and US listing should show US dollars (about US$2.99 for the first year, then US$6.99; to confirm when Play prices are set) or say "see Google Play"; they should not show A$ to a US visitor.

7. **Catalogue jobs are always free; the cap is 5 of your own Dos** (also recorded in the 27 Nov pricing decision). Renaming a catalogue job makes it yours. No trial. The website never mentions the limit.
8. **Website fixes (2 Dec):** the "Build my list" button stands apart from search; the 1, 2, 3 step pills can be tapped to go back; sharing uses the standard share icon and the phone's share sheet.

## What this changes

- **Website:** the region picker, its rule notes and region-based hiding go; each job on My list gets a "how often" choice; the copy moves to US English; sources become example links.
- **Catalogue (Spec 15):** the `localRules` overlay, `rulesVary` and region availability go; each item gets a default frequency, its choices and example sources; wording is checked for anywhere and US English.
- **App:** region from the time zone, the region setting, "Using ... rules" and region-based hiding go; picks and import offer a frequency choice; customer-facing strings move to US English.
- **List code (LIST-FORMAT):** version 2, with no region byte and with frequency choices carried. Nothing is live, so version 1 is simply retired.

## Still open

- Whether to offer Australian or UK English text later (for example, `en-AU` resources). Not now.
- Exact US prices, when the Play products are created.

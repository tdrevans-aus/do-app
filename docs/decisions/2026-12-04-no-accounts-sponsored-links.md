# Decision: no accounts; sponsored links on Stuff You Should Do

**Date:** 4 Dec 2026 (AWST, Australia/Perth)
**Decided by:** Tim Evans
**Status:** Decided 4 Dec 2026. The no-accounts, no-list-database, no display ads, and no "no ads" promise points still stand. On 5 Dec 2026 Tim put sponsored links in v1; that supersedes the "later, not v1" line below. See `2026-12-05-sponsored-links-app-and-play.md`. The website follows the 4 Dec wording in PR #32. The app, the Play listing and the privacy draft follow-up is in that 5 Dec note.

This confirms and sharpens two parts of the 27 Nov pricing decision (`2026-11-27-pricing-and-tiers.md`): item 1 (no display ads) and item 10 (sponsors, affiliate and "Book it" links).

## Context

The website draft said "No ads, ever." That line came from a design mock that shortened item 1 ("No display ads, ever") and dropped item 10. The landing spec and the website brief repeated it. Tim pointed out that ads are one of the main reasons for Stuff You Should Do, so a "no ads" promise is wrong.

Tim also asked whether Do needs user accounts, or a database of people's lists, to earn from advertising. It doesn't: a sponsored link is matched to the job itself (a dryer vent cleaning sponsor on "Clean the dryer vent and duct"), so no personal profile is needed.

## Decisions

1. **No user accounts.** No sign-up or login in the app or on the website. The website list stays in the visitor's browser and reaches the app by list link, list code or the Google Play install. The app keeps reminders on the phone. Do Cloud keeps its anonymous device ID only.
2. **No database of people's lists.** The website doesn't store lists on a server. Reasons: the website list is short-lived and the app holds the real one; a server can't tell whose list is whose without an account; some jobs hint at health (screenings, prescriptions); and stored lists would need security, deletion tools and a heavier privacy policy.
3. **Revenue beside the subscription: sponsored links on Stuff You Should Do jobs.** Sponsored, affiliate and "Book it" links sit on catalogue jobs and are matched to the job, not to the person. The rules from the 27 Nov decision stand:
   - no display ads (no banner or pop-up ads, no ad SDK, no ad network profiling);
   - health jobs are never sponsored (the catalogue's `health` flag);
   - paid users can hide sponsored links;
   - a sponsor never changes when or how a reminder fires.
4. **No "no ads" promise anywhere customer-facing.** The website, the store listing and the app must not say "no ads" or "ad-free". Saying there are no banner or pop-up ads is fine if it stays true.

## What this changes

- **Website:** done in PR #32. The "No ads" lines are gone from the home page, and a test keeps them out. The privacy draft still says the app has no ads or analytics, which is true for v1; it must change before sponsored links ship.
- **Play listing (`docs/play/listing-plan.md`):** drop "No ads, ever." The planned Ads declaration answer ("No ads") must be checked when sponsored links ship; Google Play will probably count them as ads.
- **Catalogue:** the 26 jobs with `paidService: true` (catalogue v3) are the natural first places for "Book it" links.
- **Privacy and Play data safety:** when sponsored links ship, the privacy page must say what a tap on a sponsored link shares (for example, a referral code in the link) and that no profile is built.

## Still open

- **When sponsored links ship.** Item 10 of the 27 Nov decision said "later, not v1" on 4 Dec. **Changed 5 Dec 2026:** the links are in v1. See `2026-12-05-sponsored-links-app-and-play.md`.
- **Local services and location.** Item 10 said links come "after there is an audience in one region", but location was dropped on 2 Dec. Local "Book it" links (a pest control company near you) need at least a ZIP code. Options: ask for it only when someone taps "Book it", or start with national sponsors and affiliates that need no location.
- **What "hide sponsored links" looks like** for Do Unlimited users, and whether the website shows sponsored links too.

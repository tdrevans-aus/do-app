# App and Play follow-up: sponsored links on Stuff You Should Do

**Date:** 5 Dec 2026 (AWST, Australia/Perth)
**Decided by:** Tim Evans
**Status:** Decided for the Play listing plan and for app guardrails when the links are built. Docs only. Nothing has been entered in Play Console or published.

This is the app-side and Play-listing follow-up to Tim's 4 Dec 2026 decision, recorded by Claude in PR #36 as `docs/decisions/2026-12-04-no-accounts-sponsored-links.md`. It does not replace that note. Tim confirmed the 4 Dec decision again on 5 Dec 2026: Do has no user accounts, and shows labelled sponsored links on Stuff You Should Do only. The links must stay off nag, alert, notification and full-screen alarm screens, and must not appear inside reminders.

Item 10 of the 27 Nov pricing decision was changed the same day: the links are in v1. The placement and safety rules in this note and in that decision still stand.

## Play Ads declaration

**Planned answer, for the first release that shows sponsored links:** Yes, the app contains ads.

Checked against current Google Play policy on 5 Dec 2026 (AWST). The live form and policy must be re-checked on the day Tim fills in Play Console. Nothing has been submitted.

- [Prepare your app for review (Ads declaration)](https://support.google.com/googleplay/android-developer/answer/9859455). You must declare whether the app contains ads, including display, native or banner ads and ads from an ad SDK. Apps that contain ads show a "Contains ads" label on the store listing. One Yes example is native ads: "ads that are natively indistinguishable from other content, for example, sponsored articles or ads within a feed." Misrepresenting the presence of ads can lead to suspension.
- The same page notes that the "Contains ads" label is not meant to cover other commercial content such as paid product placement or offers to make in-app purchases. Sponsored or affiliate links on catalogue jobs sit in a content feed and match the native-ads example more closely than a "More Apps" menu or an in-app upgrade offer. Labelling them "Sponsored" is required for honesty, but it does not take them out of the declaration. The conservative and recommended answer is Yes when the links ship.
- [Ads policy](https://support.google.com/googleplay/android-developer/answer/9857753). Ads are treated as part of the app. They must not simulate or impersonate the app's UI or system notifications, must be clearly from this app, and must not be disruptive. That is a further reason to keep sponsored links off nag, alert, notification and full-screen alarm screens.
- [Families policies, Ads and Monetization](https://support.google.com/googleplay/android-developer/answer/9893335). These extra rules apply if the app targets children. The listing plan still drafts the audience as adults, not designed for children under 13. If that stays true, the Families ads-SDK and child-directed ad rules do not apply. If Tim later includes children in the target audience, ads must be clearly distinguishable from app content, must not use interest-based advertising or remarketing to children, and any ads SDK used to serve children must be Families self-certified. Keep the planned audience unless Tim decides otherwise.

**For the v1 store listing,** the planned answer is Yes, because the links are in v1. If an earlier test or internal build does not yet show the links, do not declare Yes for that build (that would be false), and do not put "No ads, ever" or "ad-free" in the listing. The planned Yes answer and the Sponsored-links listing copy go in together with the first build that shows the links.

## What the app must do

These are build rules for sponsored, affiliate or "Book it" links, which are in v1. They are not built yet.

1. **Label.** Every such link is clearly labelled "Sponsored" (or wording just as clear) and is visually distinct from the job itself. Do not blend a partner link into the catalogue so it looks like ordinary advice or a source link.
2. **Placement.** Links appear only in Stuff You Should Do (the catalogue, the picker and the job detail). They must never appear on nag, alert, notification or full-screen alarm screens, and never inside a reminder (title, notes, or the text of a notification or alarm).
3. **No display ads.** No banner or pop-up ads, no ad SDK, and no ad-network profiling, unless Tim later changes this. The 27 Nov "no display ads" rule still stands, as sharpened on 4 Dec.
4. **Health jobs are never sponsored** (the catalogue's `health` flag).
5. **Paid users can hide sponsored links.** What that control looks like is still open (see the 4 Dec note).
6. **A sponsor never changes when or how a reminder fires.**
7. **Customer-facing text must not say "no ads" or "ad-free"** in the app, the paywall, the store listing or the website. Saying there are no banner or pop-up ads is fine if it stays true. "No account needed" is fine and only means no sign-up or login (Do Cloud may still use an anonymous device id if a cloud feature is used).
8. **Ads in the catalogue must be appropriate for the app's content rating**, even if the destination would be fine on its own ([Ads policy](https://support.google.com/googleplay/android-developer/answer/9857753)).

The current paywall copy on `main` (`paywall_line` and nearby strings) does not say "no ads". Do not put that claim back.

## Data safety

The current Data safety draft in `docs/play/listing-plan.md` assumes no ad SDK, no advertising id and no analytics. That remains true of today's code.

When sponsored links ship, the privacy policy and the Data safety form must say what a tap shares. See [Provide information for Google Play's Data safety section](https://support.google.com/googleplay/android-developer/answer/10787469): collection includes data sent off the device by the app or by any SDK it uses; sharing includes transfers to a third party; using data to build advertising profiles cannot be treated as ephemeral.

- If the app only opens a partner URL in the system browser, and the URL has only a static referral or affiliate code with no device or user identifiers added by Do, there may be no new in-app collection to declare. The privacy page should still say that tapping a Sponsored link leaves Do and may let the partner see the visit (for example through a referral code in the link).
- If the app uses an affiliate or ads SDK, appends a device or advertising id, or otherwise sends user or device data to a partner or network, that must be declared. Purposes may include advertising or marketing. The "advertising id is not used" row in the listing plan would also need a review, and [the Ads policy rules on the Android advertising ID](https://support.google.com/googleplay/android-developer/answer/9857753) would apply.

The exact tracking method is still open, so the form cannot be filled in yet. Flag this before the first build that includes the links.

## Docs checked for "no ads" claims (outside `web/`)

Fixed in this follow-up:

- `docs/play/listing-plan.md` (listing copy and Ads declaration)
- `specs/07b-play-subscription.md` (paywall copy rule)
- `docs/strategy/DO-PRODUCT-STRATEGY.md` (business model line)
- `docs/roadmap/v1.md` (Play listing note)
- `docs/claude-handoff/DO-HANDOFF-for-Claude.md` (decisions log)
- `specs/07-unlock-and-backup.md` and `qa/spec-07-manual-checklist.md` (supersession notes only; the historical Spec 7 pitch is left as it was)

Left to other owners, not edited here:

- `docs/decisions/2026-11-27-pricing-and-tiers.md` and `docs/decisions/2026-12-04-no-accounts-sponsored-links.md` were completed in PR #36, keeping the 5 Dec changes (sponsored links in v1, iPhone in v1).
- `docs/web/Main.dc.html` still says "No ads, ever." It is website mock copy. Claude owns the website.

## Still open

- When the links are built, in the v1 build order. They are in v1, not deferred out of scope.
- Affiliate tracking and the Data safety form, as above.
- What "hide sponsored links" looks like for Do Unlimited users, and whether the website shows the links too.
- Local "Book it" links and location or ZIP, already listed in the 4 Dec note.

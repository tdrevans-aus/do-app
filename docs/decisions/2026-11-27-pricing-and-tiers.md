# Decision: pricing, free tier and AI access

**Date:** 27 Nov 2026 (AWST, Australia/Perth)
**Decided by:** Tim Evans
**Status:** Decided. Tim confirmed the subscription pricing and the dropped repeating cap on 3 Dec 2026 (AWST). On 5 Dec 2026 he decided the iPhone app is in v1 and both stores launch together, so the same prices and intro-offer shape are also set up in App Store Connect (see "Decided 5 Dec 2026" below). Prices are still to be tested before the first release. See "Still open" for items that remain.

This replaces the earlier plan of an A$12.99 one-time unlock with a free tier of 5 nagging and 2 repeating reminders (Specs 7 and 8). It settles the handoff note "re-decide monetisation with Tim before the first release".

## Context

Do has grown from "copy Due" into a bigger idea: the Due-style nag engine, the last mile for an AI assistant, and Stuff You Should Do (a catalogue of periodic life-maintenance tasks), with sponsors and links as a second revenue line (in v1 as of 5 Dec 2026). The revenue model had to be settled first, because it decides the free tier, onboarding, network use and the UI.

## Decisions

1. **No display ads, ever.** (4 Dec 2026: this means no banner or pop-up ads; it does not rule out sponsored links, see item 10 and `2026-12-04-no-accounts-sponsored-links.md`.) No ad SDK. Ads need daily use at scale, which a nag app does not get, and they damage trust in an app that rings through Do Not Disturb. "Ads" was a common 1-star theme in rival reviews.
2. **Freemium.** The app is free to install and use, and the main revenue is a paid tier.
3. **All AI assistant features are free.** That includes on-device capture (natural-language add, share sheet, shortcuts, widget, tile, AppFunctions) and, when built, the cloud agent API (MCP and REST), events back to the agent, and assistant-set alert levels. There is no separate paid "Do Connect" product. Rate limits apply to everyone, to stop abuse, and do not depend on paying.
4. **One paywall: the number of active reminders.** The free tier allows **5 active (not-done) reminders**. Paid is unlimited. **The repeating cap of 2 (Spec 8, `FreeTier.REPEATING_REMINDER_CAP`) is dropped.** Repeating reminders count towards the 5 like any other, with no separate limit. The catalogue is mostly repeating tasks, so a separate repeat cap would have worked against it.
5. **Reminders created by an AI agent count towards the free limit**, the same as any other reminder. The reasoning: people who connect an assistant and like it will want more than 5, and that is the natural upgrade moment. The cap also keeps free users' server load small.
6. **Stuff You Should Do (catalogue) is in the free tier.** ~~Items it creates count towards the same limit.~~ **Changed 2 Dec 2026:** catalogue jobs never count towards the limit (see below).
7. **Price: annual subscription only, auto-renewing. A$3.99 for the first year, then A$9.99 a year.** The first year uses Play's introductory pricing (once per user), and the same first-year price uses an [App Store Connect introductory offer](https://developer.apple.com/help/app-store-connect/manage-subscriptions/set-up-introductory-offers-for-auto-renewable-subscriptions/) (for a 1-year standard duration, a 1-year pay-up-front offer is the documented fit). Apple's help says each person may redeem only one introductory offer per subscription group. Over 3 years that is A$23.97, against about A$27 to A$34 for Due (A$12.99 up front plus its A$6.99 a year pass), and Do has a free tier. The ongoing A$9.99 is above Due's A$6.99 pass. The paywall, Play's renewal notice and the App Store subscription disclosure must state the A$9.99 renewal price clearly, so the jump at year 2 is not a surprise. Watch renewal churn at year 2.
8. **No lifetime option at launch.** A lifetime option can be considered in build order after launch; removing one after launch would upset people. A 3-year prepaid pass was considered and rejected, because Google Play subscriptions only go up to 1 year, so it could not auto-renew. Whether App Store Connect could offer a longer prepaid term has not been checked here and is not needed, because the lifetime and 3-year options were rejected for product reasons.
9. **A lapsed subscription never stops reminders.** Every existing reminder keeps nagging. The user cannot add more beyond 5 active until they renew. Backup and export always work.
10. **Sponsors, affiliate and "Book it" links are in v1** (changed 5 Dec 2026; they were previously a later revenue line). The 4 Dec note (`2026-12-04-no-accounts-sponsored-links.md`) records no accounts, no database of people's lists, and that customer text never promises "no ads". They sit on Stuff You Should Do only, are clearly labelled, and are plain links (a partner URL opened in the system browser, no ad SDK). They must never appear on nag, alert, notification or alarm screens, and never inside a reminder. Paid users can hide them. Health items are never sponsored. A sponsor never changes when or how a reminder fires.

## Decided 28 Nov 2026 (Tim)

11. **Play Console settings for the `annual` base plan:** Resubscribe **on** (lapsed users can rejoin from the Play Store in one tap; Do Cloud's server confirms the purchase straight away, so the 3-day acknowledgement gap closes once Do Cloud is live). Pause **off** (a paused plan would read as "ended" in Do, and pausing adds confusion on an annual plan; anyone wanting a break can cancel and resubscribe). **App Store Connect:** I have not found, and have not verified in App Store Connect, an equivalent pair of Resubscribe / Pause toggles. People manage and resubscribe to auto-renewable subscriptions through their Apple Account (Settings or the App Store). Do Cloud should confirm App Store purchases, renewals and expiry through [App Store Server Notifications V2](https://developer.apple.com/documentation/appstoreservernotifications/app-store-server-notifications-v2) and the [App Store Server API](https://developer.apple.com/documentation/appstoreserverapi/get-transaction-info), same idea as Play's RTDN. Whether any other App Store Connect offer type (for example a win-back offer) should be used is not decided and not set up.

12. **Restoring a deleted reminder and the free limit:** an immediate undo (within 30 seconds of deleting) always works; a later restore respects the free limit of 5, like adding. Imports are unchanged (allowed above the limit).

13. **Android Auto Backup restoring "has subscribed before":** acceptable. It only changes the paywall wording ("Renew" rather than "Get"); Google Play still decides whether a subscription is active, at the first successful query.

## Decided 2 Dec 2026 (Tim)

- **Stuff You Should Do is always free.** Catalogue jobs never count towards the limit, however and whenever they're added: the website, the Catalogue tab, Today suggestions, typing suggestions or later imports.
- **The cap is 5 of your own Dos.** Anything typed, shared, spoken, or added by an AI assistant counts (decision 5 stands).
- **Editing a catalogue job's title makes it yours,** and it then counts towards the 5. Do says so at the moment of editing. Changing how often, the date or notes doesn't change that.
- **No trial.** A 30-day reverse trial was considered and isn't needed. Revisit only if too few people pay after launch (Claude's suggested trigger: under about 2 to 3% of active users paying 6 months after launch).
- **The website never mentions the limit.** It says "Send it to Do" and sends the whole list.
- Spec: `specs-drafts/17-no-location-frequency-us-first.md`, section E.

## Confirmed 3 Dec 2026 (Tim)

Tim confirmed that the subscription pricing and dropping the repeating cap are his decisions. The current plan is an annual subscription only: **A$3.99 for the first year, then A$9.99 a year**, auto-renewing, with **no lifetime option** at launch. This replaces the A$12.99 one-time unlock. The free-tier limit is **5 active reminders only**. The 2-repeating cap is dropped.

The 28 Nov and 2 Dec additions in this document still stand, including: Resubscribe on and Pause off for the `annual` base plan; a lapsed subscription never stops existing reminders; catalogue jobs never count towards the 5 (editing a catalogue job's title makes it count); no trial; and **the website never mentions the limit**.

Housekeeping on "Still open" below: the free-trial bullet is already settled by the 2 Dec "No trial" decision. The bullet on where the repeating cap is removed: PR #8 already drops it in commit `ce9048a` (and `FreeTier` on that branch keeps only `ACTIVE_REMINDER_CAP = 5`). That can stay the place it is removed, once Tim says to merge.

## Decided 3 Dec 2026 (Tim)

Tim answered four questions (AWST, 3 Dec 2026). The support email was corrected a few minutes after the first answer; the corrected address is the one that counts.

1. **Do Cloud (the server) is IN v1.** This reverses the earlier PM plan of a no-server v1. Do Cloud is Spec 13 (`specs/13-do-cloud-v1.md`, draft PR #14, branch `do/spec-13-android-client`): Firebase Cloud Functions and Firestore, Firebase Anonymous Auth, FCM data pushes (Android, and on iOS via APNs once the iOS app is added), MCP and REST with OAuth for assistants, and server-side purchase checks for Google Play and the App Store. It is not deployed. Tim has not yet named a Firebase or Google Cloud account or approved any account setup, and has not enrolled in the Apple Developer Program. See `docs/roadmap/v1.md`.
2. **The paid product is named "Do Unlimited".** Play product id `do_unlimited`, base plan `annual`, intro offer `first-year`, as in Spec 7b and Spec 10. In App Store Connect, the equivalent is one subscription group containing a 1-year auto-renewable subscription at the same prices (A$3.99 introductory first year, then A$9.99 a year). The App Store product id is TBD when Tim creates it.
3. **The website is in US English** (and so is the Play listing copy). Internal docs stay in Australian English.
4. **Support email: `evansappstudio@gmail.com`.** It is used on the website (privacy, terms, suggest page) and the Play listing. The first address Tim typed (with a dot in it) was a typo and must not be used anywhere. The placeholder address on the studio domain in the website config is replaced.

Unchanged and still standing: A$3.99 the first year then A$9.99 a year, no lifetime option, no trial, the repeating cap dropped, the free limit is 5 active reminders and **the website never mentions it**.

Knock-on effects of decision 1 (details in `docs/roadmap/v1.md` and `docs/play/listing-plan.md`):

- Decision 3 above ("all AI assistant features are free", rate limits for everyone) and decision 5 (agent-made reminders count towards the 5) are now v1 behaviour, not v2.
- Spec 13's server only entitles a Play purchase that carries an obfuscated account id derived from the Do Cloud anonymous ID. Spec 7b's client-only billing is still the first step; the binding arrives with the Do Cloud client (see Spec 7b section 3F). For App Store purchases, StoreKit's [`appAccountToken`](https://developer.apple.com/documentation/storekit/product/purchaseoption/appaccounttoken(_:)) is the documented binding; the exact mapping from the anonymous ID is not designed here.
- "No account" can still be said in the sense of no sign-up or login (Anonymous Auth), but "your data never leaves your phone" and "no server" can no longer be said. The privacy policy, the Play Data safety form and the App Store Privacy Nutrition Label change.
- Hosting and accounts: Spec 13 uses Firebase in Sydney (`australia-southeast1`) on the Blaze plan. Tim must name the account before anything is created.

## Decided 5 Dec 2026 (Tim)

The iPhone app is in v1. Google Play and the App Store launch together. The paid product, prices and intro-offer shape above apply on both stores. App Store Connect subscription setup (subscription group, 1-year auto-renewable subscription, introductory offer, server verification) is in `docs/roadmap/v1.md` section 5 and `docs/appstore/listing-plan.md`. An Apple Developer Program membership needs Tim's go-ahead and has not been created.

The same day, decision 10 was changed: sponsors, affiliate and "Book it" links on Stuff You Should Do are in v1. The placement and safety rules in that decision still stand. Play's Ads declaration for the v1 listing is "Yes, the app contains ads." Details: `docs/decisions/2026-12-04-no-accounts-sponsored-links.md` and `docs/decisions/2026-12-05-sponsored-links-app-and-play.md`.

## Still open

- **Free trial:** whether to add a short free trial of the paid tier on top of the A$3.99 first year. **Settled 2 Dec 2026: no trial.** Revisit only if too few people pay after launch, as that day's note says.
- **Where the repeating cap is removed:** from open PR #8 before it merges, or in a later spec after it merges. **Update 3 Dec 2026:** PR #8 already removes it in `ce9048a`. Tim has confirmed the cap is dropped. Merge of PR #8 still needs his OK after the remaining quiet-hours tests.
- **Name of the paid product:** settled 3 Dec 2026, "Do Unlimited".
- **Name of the catalogue:** "Stuff You Should Do" or "Stuff You Can Do". A trademark check is needed either way ("Stuff You Should Know" is a well-known podcast).
- **Catalogue scope:** Australian-first (rego, state smoke alarm rules) or global.
- **Spec 9 groundwork and the cloud agent API:** settled 3 Dec 2026, Do Cloud is in v1. Still open: which Firebase / Google Cloud account hosts it. No hosting account may be used or created until Tim names it.

## What this changes in the code (for a later spec, not done here)

- Spec 7's one-time `do_unlock` product is replaced by an annual subscription in `billing`.
- Entitlement gains an "expired" state, which keeps existing reminders working and only blocks adding beyond 5.
- `FreeTier.REPEATING_REMINDER_CAP`, the `BLOCKED_REPEAT` result from `Scheduler.update`, and the repeat-cap path to the unlock screen (all from Spec 8) are removed. Spec 8 ATs 14 to 18 that test the repeat cap are retired, not rerun. `ACTIVE_REMINDER_CAP` stays at 5.
- Test prices before launch, with Play Console price experiments or a single-market launch.

## Reference prices (from research, not tested on Do users)

- Due (iOS): A$12.99 one-time plus an optional A$6.99 a year Annual Upgrade Pass. One reviewer reported widgets need the pass.
- Tody (chores): about US$10 a year.
- Home maintenance apps: mostly US$59 to US$199 a year.
- Android reminder rivals price low (for example BZ Reminder, US$2.49 to US$4.99 per item).

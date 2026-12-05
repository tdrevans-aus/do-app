# Spec 7b: Play subscription

Owner: Gareth (PM). Build: a later coding agent, one PR to `tdrevans-aus/do-app`. QA: Mark. Status: ready to build, 3 Dec 2026 (AWST).
Sources: Tim's pricing decision in `docs/decisions/2026-11-27-pricing-and-tiers.md` (written 27 Nov 2026, with additions on 28 Nov and 2 Dec, confirmed by Tim on 3 Dec 2026); Spec 7 (`specs/07-unlock-and-backup.md`) as built on `main` (`4cf0380e`); billing code on `main` listed in section 3B; PR #8 head `d553ff839c8b` for the direct-boot fix; Play Billing Library 9.1.0 already on `main` (`gradle/libs.versions.toml`); Play Billing subscription lifecycle (`https://developer.android.com/google/play/billing/lifecycle/subscriptions`, accessed 3 Dec 2026); Play Billing integrate guide (`https://developer.android.com/google/play/billing/integrate`, accessed 3 Dec 2026); Play Payments policy (support.google.com/googleplay/android-developer/answer/10281818, cited in Spec 7, 25 Nov 2026). Code facts are from `main` or from PR #8 where that is said. Never invent a price or a Play behaviour: cite a source, or mark it assumed.

**Related unreviewed work, not a starting point.** Claude has already drafted Spec 10 (`specs/10-subscription-billing.md` on branch `do/spec-10-subscription-billing`, draft PR https://github.com/tdrevans-aus/do-app/pull/10) and has built subscription billing there, stacked on Spec 9, not on `main`. That work is not approved and is not on `main`. This spec is the approved replacement for Spec 7's one-time purchase, written against the code on `main`. If that branch is later considered, it must be checked against this spec. Spec 10 predates the 2 Dec catalogue rules and Tim's 3 Dec confirmation.

## 1. Goal
Replace Spec 7's one-time Google Play product `do_unlock` (`ProductType.INAPP`) with one auto-renewing annual subscription: **A$3.99 for the first year, then A$9.99 a year**. The free tier stays at 5 active (not-done) reminders and is the only limit. A lapsed, cancelled, expired, or account-held subscription never deletes or silences an existing reminder; existing alarms keep firing. It only blocks adding past 5 active reminders until the user renews. Backup and export always work. Prices shown in the app always come from Play, never from a hard-coded amount. There is no lifetime option, and no trial. No real Play purchases are made in this work: licence testers only, and only with Tim's go-ahead.

## 2. Starts from
Build from `main` (tip `37e73c4`, docs-only handoff; last code merge is Spec 7, `4cf0380e45b07b1f`). Package `com.evansappstudio.doapp`. Play Billing Library 9.1.0 is already a **release** dependency. Debug builds use a fake and must not open a `BillingClient`.

PR #8 is still open (head `d553ff839c8b`, 2 Dec 2026, 09:22 AWST). It already drops the repeating cap (`ce9048a`) and makes entitlement prefs lazy so direct boot does not open credential storage at construct time. This billing change should land after PR #8 merges, or must include that cap removal and the direct-boot safety if it is built first. Quiet hours themselves are not in this spec. Backup, Auto Backup, the 5-active cap in `FreeTier.ACTIVE_REMINDER_CAP`, and Spec 7's "import may exceed the cap" rule stay.

Do has never been released, so there are no real `do_unlock` buyers to migrate. The old INAPP path is removed, not kept alongside.

## 3. Scope

### A. The Play product (Tim sets this up in Play Console, with his go-ahead; not by the code)
- One subscription product. One base plan, id `annual` (already named in the decision), auto-renewing, 1 year, A$9.99.
- One introductory offer on that base plan, for new customers only: one billing period of 1 year at A$3.99, then the base plan price. Play introductory pricing is once per user.
- Other countries' prices are Tim's call; Play converts by default. The app never hard-codes an amount.
- **Recommended product and offer ids**, already used on the unreviewed Spec 10 branch so work is not forked without cause: product `do_unlimited`, intro offer `first-year`. **The product's public name "Do Unlimited" was approved by Tim on 3 Dec 2026.** The decision itself only names the `annual` base plan and says Spec 7's `do_unlock` is replaced. Tim confirms the ids when he creates the product. Those ids live only in `FreeTier` (replace `PRODUCT_ID = "do_unlock"`; add `BASE_PLAN_ID = "annual"` and `INTRO_OFFER_ID` for the intro offer).
- Play Console for this base plan, already decided 28 Nov 2026: **Resubscribe on**, **Pause off**. Grace period may stay at Play's default; the app handles it as in section 3C. Account hold may stay at Play's default.
- This spec's PR has **no server** and no Play Developer API. **Update 3 Dec 2026:** Tim put Do Cloud (Spec 13) into v1, so a server will exist before release, but it is built and merged separately (see `docs/roadmap/v1.md`) and no hosting account is named or may be used yet. Decision 11 notes that Do Cloud can acknowledge a Play Store resubscribe sooner; that comes with Spec 13/Spec 10, not here. Until then, the app acknowledges when it next runs after a purchase, including a resubscribe from the Play Store. If the user never opens Do within three days of a new purchase, Play may refund it. That risk is accepted here and must be called out in QA, not papered over with an unapproved server.

### B. Migration from Spec 7 code on `main`
These are the real files on `main` today. Rename and rework them; do not leave a second INAPP purchase path.

| File on `main` | What it does today | What this spec does |
| --- | --- | --- |
| `app/src/main/java/com/evansappstudio/doapp/billing/UnlockBilling.kt` | Interface `UnlockBilling` and `UnlockUiState` (booleans `unlocked` / `pending`, one `price`) | Rename to `SubscriptionBilling` and `SubscriptionUiState`. Hold the entitlement state from section 3C, plus intro and renewal price text from Play. |
| `app/src/release/java/com/evansappstudio/doapp/billing/PlayUnlockBilling.kt` | `PlayUnlockBilling` and `createUnlockBilling`. Queries `ProductType.INAPP` for `FreeTier.PRODUCT_ID` (`do_unlock`). Uses `oneTimePurchaseOfferDetailsList`. `enablePendingPurchases(enableOneTimeProducts())`. | Rename to `PlaySubscriptionBilling` and `createSubscriptionBilling`. Query `ProductType.SUBS`. Pick the intro offer if Play returns it (Play only returns offers this user is eligible for), else the base plan offer. Keep that `offerToken` for `launchBillingFlow`. Read price text from the offer's `pricingPhases` (intro = first phase `formattedPrice` when an intro offer is used; renewal = last phase `formattedPrice`). Query purchases with `ProductType.SUBS`. Keep prepaid plans off. Keep the builder call Play still requires for pending purchases, without enabling a prepaid subscription plan. |
| `app/src/debug/java/com/evansappstudio/doapp/billing/FakeUnlockBilling.kt` | `FakeUnlockBilling`. Never opens Play. A fresh debug install starts unlocked. `buy()` is a no-op because price is always unknown. | Rename to `FakeSubscriptionBilling`. Still never opens Play. Starts in `ACTIVE`, so older runners that expect a debug install to be uncapped keep working. May report the agreed A$3.99 and A$9.99 as fake formatted prices so the paywall copy can be checked. |
| `app/src/main/java/com/evansappstudio/doapp/billing/FreeTier.kt` | `ACTIVE_REMINDER_CAP = 5`, `PRODUCT_ID = "do_unlock"`, `blocksAdd(activeCount, unlocked, cap)` | Keep the cap at 5. Change the product id. Only an `ACTIVE` entitlement lifts the cap. There is still no repeating cap on `main`; if this PR is built before PR #8 merges, do not add one. |
| `app/src/main/java/com/evansappstudio/doapp/billing/EntitlementPolicy.kt` | Grant only for `PurchaseViewState.PURCHASED`. Acknowledge only unacknowledged purchased tokens. A failed query keeps the cache. A successful query that no longer contains the product revokes it. Token is not stored. | Same rules, plus the `EXPIRED` / `everSubscribed` behaviour in section 3C. A successful query without the product is `EXPIRED` if the user has ever been granted, else `FREE`. Never treat a failed query as a revoke. |
| `app/src/main/java/com/evansappstudio/doapp/billing/EntitlementStore.kt` | Credential-protected SharedPreferences file `do_entitlement`. Keys: `unlocked`, `pending`, `last_query_at`, `grant_source`, `last_query_ok`. The purchase token is never written. On `main` the prefs are opened in the constructor. | Keep the file name and the rule that the token is never stored. Add a sticky `everSubscribed` (or equivalent) flag that is set on the first grant and never cleared. Open the prefs only after the user is unlocked (section 3D). The existing `unlocked` key can stay as the on-disk name for "currently active". |
| `app/src/main/java/com/evansappstudio/doapp/ui/UnlockScreen.kt` | Pitch: "Unlock Do for a one-time purchase. No ads, no account, and no subscription." One price, Buy, Restore purchases. | Keep a paywall screen in this file or a renamed one. Replace that pitch. Show intro and renewal prices, auto-renewal, and a cancel / manage control (section 3F). Restore purchases stays, and re-queries Play. |
| `app/src/main/java/com/evansappstudio/doapp/AppContainer.kt` | On `main`: `val entitlement = EntitlementStore(appContext)` and `val billing: UnlockBilling = createUnlockBilling(...)` are created at init; `start()` calls `billing.start()`. Scheduler cap check: `paidUnlocked = { entitlement.read().unlocked }`. | Wire the renamed types. Only an `ACTIVE` record lifts the cap. Do not start billing or open entitlement prefs before user unlock (section 3D). |
| `app/src/test/java/com/evansappstudio/doapp/billing/UnlockLogicTest.kt` | Unit tests for the Spec 7 policy | Update for the new states and names. Existing cap, acknowledge, pending, failed-query and revoke cases must still pass in their new form. |
| `app/src/main/res/values/strings.xml` | `unlock_do`, `unlock_done`, `unlock_pitch`, `unlock_buy`, and the other `unlock_*` strings | Replace the one-time / "no subscription" copy. Australian English. |
| `app/src/main/res/xml/backup_rules.xml` and `data_extraction_rules.xml` | Already include `sharedpref` path `do_entitlement.xml` | Leave it included. Decision 13: Auto Backup restoring "has subscribed before" is acceptable. Do's own JSON backup still must not grant entitlement. |

`Scheduler.add` already uses `FreeTier.blocksAdd`. Keep that as the only add cap, with `unlocked` meaning "entitlement is `ACTIVE`". Import above the cap stays allowed, as in Spec 7.

Debug hooks on the existing `DebugReceiver` (debug builds only):

- `FAKE_PURCHASE` accepts `free|active|pending|expired`. Spec 7's `locked` and `unlocked` remain aliases for `free` and `active` so older runners do not break. Release builds must not handle this action.
- `DUMP_UNLOCK` still logs a single line that older runners can parse, and also reports the new state, `everSubscribed`, intro price, renewal price, and the new product id.

`checkAlarmManifests` must still assert that the release APK has no debug receiver, no `FAKE_PURCHASE`, and no fake billing class (the new name).

### C. Entitlement handling
Derived UI / policy states:

| State | When | Cap | What already exists |
| --- | --- | --- | --- |
| `FREE` | Never subscribed, and not active | 5 active | Everything already on the device keeps working |
| `ACTIVE` | Play returns a `PURCHASED` subscription for this product (including a grace period, and including a cancelled subscription that has not yet ended) | Unlimited | Unchanged |
| `PENDING` | A purchase is `PENDING` and none is `PURCHASED` | 5 active | Unchanged; no grant |
| `EXPIRED` | Not active, and `everSubscribed` is true (lapse, expiry, refund, or account hold after a successful query) | 5 active | Every existing reminder keeps nagging; nothing is deleted or silenced |

Rules:

1. **Grant only for `PURCHASED`.** `PENDING` never grants. Play's docs (integrate guide, accessed 3 Dec 2026) require acknowledgement of a new subscription purchase within three days or Play refunds and revokes it. Acknowledge only unacknowledged `PURCHASED` tokens. Renewals typically arrive already acknowledged; do not acknowledge those again. Never acknowledge `PENDING`.
2. **Grace period.** Play's subscription lifecycle (accessed 3 Dec 2026) says `queryPurchasesAsync()` continues to return purchases in a grace period, and the user should keep entitlement. Treat them as `ACTIVE`. No extra code path is required if the app trusts a successful query.
3. **Account hold.** The same Play page says that after grace, the subscription enters account hold and the user should lose subscription entitlement, and `queryPurchasesAsync()` does not return the purchase. After a successful query, that is `EXPIRED` (if they have subscribed before). Existing reminders keep firing. The user cannot add past 5 until Play returns a `PURCHASED` purchase again.
4. **Cancel.** A cancelled subscription that is still in its paid period is still returned as held, so it stays `ACTIVE` until the period ends. The manage / cancel control in section 3F opens Play's own subscription page; the app does not invent its own cancel billing call.
5. **Expiry and lapse.** A successful query that no longer contains this product is `EXPIRED` or `FREE` as in the table. The user cannot add more than 5 active reminders until they renew. Reminders already on the device, including any above 5 left over from when they were paid, stay and keep their alarms.
6. **Restore on reinstall.** "Restore purchases" re-queries Play. Play is the source of truth for whether the subscription is active. A reinstall without a Play query does not grant `ACTIVE`.
7. **Offline cached entitlement.** A failed query, or no network, keeps the last cached record, including a cached `ACTIVE`. Refresh on start and on every resume once the user is unlocked. Do not invent a time-to-live that Play does not require. This is the same trade-off Spec 7 accepted: a refunded user could stay `ACTIVE` until the next successful query.
8. **`everSubscribed`.** Set the first time a grant happens. Never clear it. Auto Backup may restore it, because `do_entitlement.xml` is already in the Auto Backup rules; that is acceptable (decision 13). It only changes paywall wording ("Renew" rather than "Get"). The first successful Play query still decides whether the subscription is active. Do's user-visible JSON export / import must not write or restore a grant.
9. **Undo and restore of reminders** (decision 12). An immediate undo within 30 seconds of deleting a reminder always works, even at the free limit. A later restore respects the free limit of 5, like adding. Imports stay allowed above the limit. This spec does not invent a full undo feature if `main` does not already have one; any undo that already exists, or that lands in a later spec, must follow this rule.

When a catalogue exists (not on `main` today): catalogue jobs never count towards the 5, however they were added. Editing a catalogue job's title makes it count, and Do says so at that moment. Changing how often, the date or notes does not. Reminders the user types, shares, speaks, or that an AI assistant adds, do count. This spec does not build the catalogue; later catalogue work must honour the rule, and this billing code must not count those rows once they exist.

### D. Direct-boot safety
`EntitlementStore` is credential-protected (same rule as `SettingsStore`: "Preferences live in credential storage, so callers must be unlocked"). On `main`, `AppContainer` constructs `EntitlementStore` and `UnlockBilling` during start, and `EntitlementStore` opens `do_entitlement` in its constructor. Credential storage is not available before the first user unlock after boot, so that path can crash.

PR #8 (`d553ff8`) still constructs `EntitlementStore` at container init, but opens the prefs lazily, makes `UnlockBilling` lazy, and only calls `billing.start()` from `startBillingIfUnlocked()` after `UserUnlock.isUnlocked`. That is the behaviour to keep and tighten:

- Do not open `do_entitlement` and do not start a `BillingClient` before `UserUnlock.isUnlocked`.
- Alarms that fire during direct boot keep using the device-protected mirror. They must not read entitlement to decide whether to fire. Firing never depends on the paid state.
- After unlock (`ACTION_USER_UNLOCKED`, or the first `start()` / Activity start that sees the user unlocked), start billing and refresh purchases.
- A missing entitlement cache before unlock is not a revoke. Do not write `FREE` or `EXPIRED` just because prefs could not be opened yet.

### E. Free-tier behaviour on lapse
The cap is 5 active (not-done) reminders. `FreeTier.ACTIVE_REMINDER_CAP` stays 5. Repeating reminders count towards those 5 like any other; there is no separate repeating cap.

When the state is `FREE`, `PENDING`, or `EXPIRED`:

- Never delete a reminder as a result of the lapse.
- Never silence, cancel, or unschedule an existing alarm as a result of the lapse. Existing reminders keep firing and nagging, including any that already sit above the cap.
- Edit, Done, snooze, delete, backup and export keep working.
- Adding a new active reminder is blocked while there are 5 or more active. The paywall opens instead.
- Marking one Done frees a slot, as in Spec 7.

### F. Paywall copy and Play policy
Play's payments rules, already cited in Spec 7, still apply: in-app unlock of app functionality on a Play-distributed app must use Google Play's billing system. There must be no link, copy or button that sends the user to another way to pay.

On top of that, the paywall and the Settings row that opens it must, in Australian English:

- Show the price Play returns, not a hard-coded amount.
- State the first-year price and the renewal price clearly when the intro offer applies (decision 7: the A$9.99 renewal, or Play's formatted equivalent, must not be a surprise). If Play only returns the base plan, show that annual price and that it auto-renews.
- State that the plan auto-renews unless cancelled.
- Offer a control that opens Play's subscription management page for this product and package, in the documented form `https://play.google.com/store/account/subscriptions?sku=<productId>&package=com.evansappstudio.doapp`, built from `FreeTier.PRODUCT_ID` and the running package name. That is how the user cancels. The app does not cancel the billing itself.
- Use "Renew" rather than "Get" (or the equivalent verbs Tim confirms) when `everSubscribed` is true and the subscription is not `ACTIVE`.
- Drop Spec 7's pitch that this is a one-time purchase and that there is no subscription. "No account" may still be said, and only means no sign-up or login. Do not say "no ads" or "ad-free" (4 and 5 Dec 2026; `docs/decisions/2026-12-05-sponsored-links-app-and-play.md`).
- If Play cannot be reached and no price has been loaded, say so, keep Buy disabled, and do not invent a price. A later successful query fills it in.

Do not invent marketing slogans or Due copy. A short plain explanation is enough: what they get (unlimited active reminders), what they pay (Play's intro and renewal prices), that it renews, and how to cancel in Google Play. Also say that if they stop paying, reminders they already have keep nagging. Draft PR #10 uses the working name "Do Unlimited"; Tim confirms the Play product title when he creates it.

**The website never mentions the 5-reminder limit** (decision of 2 Dec 2026). This spec does not build or edit the website. Any later website work must follow that rule. The in-app paywall may describe the limit, because the user has already hit it.

### G. Debug, unit tests and licence testers
Ship unit tests (fake billing only) for every policy case in section 5 that does not need a device or Play. The debug fake never connects to Play.

Any test that talks to a real Play Billing flow, including an introductory price, a renewal, a cancel, a grace period or an account hold, is a **licence-tester** pass on an internal testing track, and only with Tim's go-ahead. **No real Play purchases. No spending. No licence-tester purchase without that go-ahead.** Those rows are not required to sign off the code PR.

## 4. Out of scope
A lifetime option. A monthly plan. A free trial. Promo-code UI (Play can add offers later without a code change; assumed). Price experiments. Family Library. Ads. A server, the Play Developer API, or real-time developer notifications (Do Cloud is in v1 as of 3 Dec 2026 but is Spec 13, not this PR). Creating the Play Console product or setting prices (Tim, with his go-ahead). Publishing, Data safety form changes, or a Play Console declaration. The website. The Stuff You Should Do catalogue, capture surfaces, and the new UI, except that this spec states the cap rules they must later honour. Changing backup, Auto Backup, or the alarm scheduler APIs. Building a 30-second undo if `main` does not already have one. iPhone billing. Any real or paid purchase.

## 5. Acceptance tests (Mark)
Setup, package, tolerance and the existing debug add / done hooks are as in Spec 7. New or updated: `FAKE_PURCHASE` and `DUMP_UNLOCK` as in section 3B. Capture `adb logcat -s DoAlarm`. The PR includes the unit tests and a small runner or an add-on to the Spec 7 runner for the scripted phone rows. Restore leftover `T_s7b_*` reminders and the fake billing state (back to `active`). Do not add a PIN on Tim's phone without his ok. Do not run a real Play purchase. Licence-tester rows are listed as later / MANUAL and are not part of this PR's sign-off.

1. **Unit tests and manifests.** CI covers the policy cases below. The release APK has no debug receiver, no `FAKE_PURCHASE`, and no fake billing class. `checkAlarmManifests` still passes in USE and SCHEDULE.

2. **Policy: grant, pending, failed query, lapse.** `EntitlementPolicy`: a `SUBS` purchase in `PURCHASED` grants `ACTIVE` and sets `everSubscribed`; `PENDING` does not grant; a successful query without the product gives `FREE` or `EXPIRED` depending on `everSubscribed`; a failed query keeps the cache, including a cached `ACTIVE`.

3. **`everSubscribed` is sticky.** Once granted, a later successful revoke or expiry is `EXPIRED`, not `FREE`. A process restart that rereads the store keeps the flag.

4. **Acknowledge only unacknowledged `PURCHASED` tokens**, as Spec 7. `PENDING` is never acknowledged.

5. **Offer choice.** Given product details with the intro offer and the base plan, the intro offer's token is chosen and both phase prices are taken from it; with only the base plan, the base token is chosen and there is no intro price. Pure function over a small view of the offer data, so it can be tested without Play.

6. **Free cap still holds, and lapse does not lift or tighten it wrongly.** Lock the fake to `free` or `expired`. Five active `T_s7b_*` adds succeed; a sixth is refused and the paywall would open. Mark one Done, then a further add succeeds. `active` lifts the cap. `pending` does not.

7. **Lapse never deletes or silences.** Set the fake to `active`, add more than 5 active `T_s7b_*` reminders (for example 7), then set `expired`. All 7 stay on the list. A short due-soon fire on one of them still alerts. A further add is blocked. Backup and export still work.

8. **Paywall copy. Human.** With the fake on `free` and intro prices available: the paywall shows the first-year price, the renewal price, that it auto-renews, and a control that would open Play's subscription page (the debug fake must not actually start billing). With intro off: only the annual renewal price and the cancel wording. On `expired`, the verb is Renew, not Get. The old "one-time purchase" / "no subscription" sentence is gone. No billing sheet appears. Buy stays disabled if the price has not loaded.

9. **Offline cache.** With a cached `ACTIVE` record, a failed query leaves the user uncapped. A later successful query without the product moves them to `EXPIRED` and the cap applies, without deleting reminders.

10. **Direct boot does not crash. Human / device**, on a PR that includes the PR #8 fix or this spec's section 3D, and **without setting a PIN**. After reboot, before or at first unlock as Tim allows, Do does not crash in `LOCKED_BOOT_COMPLETED`. Existing reminders still fire from the mirror. Billing and `do_entitlement` are not opened until the user is unlocked. After unlock, billing starts and the cached or Play state is used. If this row cannot be run without a PIN, mark it NOT RUN, not FAIL.

11. **Debug hooks absent in release.** Re-run the manifest check against the release APK from this PR (host is enough).

12. **Licence testers only, later, Tim's go-ahead only.** On an internal testing track, with a Play licence tester and no real money: buy at the intro offer, confirm acknowledgement, restore after a reinstall, cancel in the Play subscriptions page and confirm the app stays `ACTIVE` until the test period ends, then `EXPIRED`, with existing reminders still firing. Grace period and account hold, if they can be produced on the test track, follow section 3C. **This row is not part of this PR's sign-off. No real Play purchases.**

### 3F. Do Cloud and the obfuscated account id (added 3 Dec 2026, not part of this PR)
Spec 13's server (`cloud/CONTRACT.md`, "Binding a purchase to this installation") will not entitle a Play purchase unless it carries `obfuscatedAccountId = base64url(SHA-256("do-account:" + uid))`, where `uid` is the Firebase Anonymous Auth id Do Cloud gives the phone. So once Do Cloud is in v1, a purchase can be bound to an obfuscated account id without any user account. That is **not** built by this spec. The rules for whoever builds it (Spec 10 rebased, or a follow-up):

- The local Play query stays the fast path. Nothing in 7b depends on the server.
- Billing still starts only after the user has unlocked the phone (section 3D). Do not sign in to Do Cloud or start a `BillingClient` during direct boot or before `UserUnlock.isUnlocked`.
- Signing in (at most 10 seconds, as Spec 13's client does) happens when the user starts a purchase, never at app start for everyone.
- Offline, or with Do Cloud switched off, a purchase goes ahead unbound and 7b's local result is all there is.
- After a reinstall the anonymous id changes, so Spec 13 reports an existing subscription as `other_device` and only the local Play result applies. Do Unlimited must stay on in that case. Spec 13's build notes say this is tested.
- Do not store the raw anonymous id in `do_entitlement` or in any backup file.

## 6. Risks
- **Unacknowledged new purchases are refunded after three days.** Same risk as Spec 7, now also for a resubscribe started in the Play Store while Do is closed. Mitigation: acknowledge on the next start or resume. A server would close the gap; it is out of scope until Tim approves Do Cloud and names a host.
- **Account hold and pause.** Pause is off in Console. Account hold reads as `EXPIRED` in a client-only app. Existing reminders still fire, which is the product rule. If Play's behaviour changes, AT-12 is where it is checked.
- **Offline cache versus a refund.** A cached `ACTIVE` can outlast a refund until the next successful query. Accepted, as Spec 7.
- **Price jump at year 2.** The paywall must show the renewal price next to the intro price. Play also sends its own renewal notice.
- **Direct boot on current `main`.** Building this spec against `main` without the PR #8 lazy-prefs fix would reintroduce a credential-storage crash. Take that fix, or land after PR #8.
- **Unreviewed Spec 10 code.** Reusing it without checking the 2 Dec catalogue rule, the undo rule, and this spec's direct-boot requirement, and (since 3 Dec 2026) Spec 13's obfuscated account id binding, would ship the wrong product.

## 7. Gareth calls
Defaults the builder should use, unless Tim walks them back:

1. **Product ids.** Use `do_unlimited`, base plan `annual`, intro offer `first-year`, unless Tim has already created different ids in Play Console. Tell him those ids before he creates the product.
2. **No server in this PR** (Do Cloud is in v1 but separate, section 3F). "Active" means a successful `queryPurchasesAsync` for this `SUBS` product returned a `PURCHASED` purchase, or the cache still says so after a failed query.
3. **`EXPIRED` is the free cap plus different copy.** Nothing stops nagging. Nothing is deleted.
4. **Debug fake starts `ACTIVE`.** Tests that need the cap lock it first.
5. **The old `do_unlock` INAPP path is removed**, not kept beside the subscription.
6. **No real Play purchases.** Licence testers only, and only with Tim's go-ahead, and not required to merge the code PR.
7. **Play Console stays with Tim:** product creation, prices, Resubscribe on, Pause off, licence testers, and any later price test.
8. **Website and catalogue are not in this PR**, but the limit stays off the website, and catalogue jobs stay free of the cap when that work lands.

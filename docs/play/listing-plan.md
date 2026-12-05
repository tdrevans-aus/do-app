# Do: Google Play listing plan (draft)

Owner: Gareth (PM). Written 3 Dec 2026 (AWST). **A plan and drafts only.** Nothing here is submitted, entered in Play Console or published. Tim decides and does every Play Console step.
Language: this file is in Australian English. **The listing text itself (sections 2 and 3) is US English**, as Tim decided on 3 Dec 2026 (and as the 2 Dec decision P13 already said for store listings).
Sources: the code on branch `web/launch-prep` (head `5fba282`, which includes the Do Cloud client; call it "the app" below), `cloud/` at `5fba282` on the same branch, `specs/13-do-cloud-v1.md`, `cloud/README.md`, `cloud/CONTRACT.md`, `specs/05-natural-language-add-and-alert-levels.md` (full-screen intent policy notes) and `specs/07b-play-subscription.md`. **Play Console form wording and policy text change; every answer must be re-checked against the live form and Play policy on the day Tim fills it in.** The Ads declaration was checked against the live help pages on 5 Dec 2026 (see section 8) and must be checked again on the day Tim fills the form. Anything marked **TBD (Tim)** is unknown to me.

**Updated 5 Dec 2026 (AWST).** Tim confirmed the 4 Dec decision: no user accounts; labelled sponsored links on Stuff You Should Do only, never on nag, alert, notification or alarm screens. The listing copy and the planned Ads declaration below follow that. Details and policy URLs: `docs/decisions/2026-12-05-sponsored-links-app-and-play.md`. The 4 Dec decision itself is in PR #36. Nothing here is submitted, entered in Play Console or published.

The same day, Tim decided the iPhone app is in v1 and that Google Play and the App Store launch together. **This file stays Play-specific.** The App Store listing plan is `docs/appstore/listing-plan.md`.

## 1. Basics
| Field | Value |
| --- | --- |
| App name | Do |
| Package | `com.evansappstudio.doapp` |
| Developer / publisher name | Evans App Studio (as on the website). **TBD (Tim):** the name on the Play developer account, and whether it is a personal or organisation account |
| Support email | `evansappstudio@gmail.com` |
| Privacy policy URL | **TBD (Tim): placeholder.** The website draft has the policy at `/privacy/` on `https://do.evansappstudio.co.uk`, but hosting is not decided and I have not verified that Tim owns that domain or that anything is deployed |
| Website | **TBD (Tim)**, same reason |
| Category | Tools or Productivity: **TBD (Tim)** |
| Price | Free to download. In-app subscription "Do Unlimited" (section 6) |
| Countries | **TBD (Tim)** |
| Contact phone / address | **TBD (Tim)** (Play may require a developer address; not checked) |

## 2. Short description (US English, limit 80 characters)
> Reminders that ring on time and keep nagging until you mark them done.

(70 characters.) Alternative: "A reminder app that won't let you forget: it nags until it's done." (66.)

## 3. Full description draft (US English, limit 4,000 characters)
Rules applied: no mention of any free limit or reminder count; no "no server" claims; no mention of other apps by name; no price in the text (Play shows it); no "no ads" or "ad-free" promise; no ADHD or medical claims; only features that are in the v1 scope in `docs/roadmap/v1.md`, plus the planned Sponsored-links line for the first release that includes those links; no claims about assistants other than what Spec 13 builds. "No account needed" is allowed and only means no sign-up or login (roadmap section 6).

> Do is a reminder app for Android that doesn't give up. It rings on time, then keeps nagging until you mark the reminder done.
>
> **Reminders you can't miss**
> - Nags on a schedule you choose until you tap Done, snooze, or reschedule.
> - Pick the alert level for each reminder: Normal, Loud (rings at alarm volume and can get through Do Not Disturb) or Alarm (fills the screen and keeps ringing until you act).
> - Quiet hours keep the nagging away at night, with exceptions you control.
> - A health check screen tells you if your phone's settings, such as battery limits or notification permissions, could make a reminder late.
>
> **Add things the way you say them**
> - Type "Bins out every Thursday 7pm" and Do works out when.
> - Quick Times for the common ones, and repeats from every few minutes to every year.
> - Add from a widget, the share sheet, a shortcut or a Quick Settings tile.
>
> **Stuff You Should Do**
> - A free guide to the jobs most people forget, like smoke alarm checks and car registration, with how often most people should do each one. Pick what applies and Do sets up the reminders.
> - Some jobs may include labeled Sponsored links to partners. These appear only in Stuff You Should Do, never on your reminders or alarms.
>
> **Let your AI assistant add reminders**
> - Connect an assistant such as ChatGPT or Claude to Do. It can add and complete reminders it created, and Do rings on time and nags until you act. You approve anything that wants to ring loudly. Assistants never see the rest of your list and can't change your quiet hours.
>
> **Yours to control**
> - Free to download. No account needed.
> - Do Unlimited is an optional yearly subscription. Manage or cancel it any time in Google Play.
> - Back up and restore to a file or folder you choose.
>
> Questions or feedback: evansappstudio@gmail.com

Notes for Tim:
- The safer Do Unlimited line is now in the draft ("an optional yearly subscription"), so it no longer says "for more reminders at once."
- "No account needed" means no sign-up or login. Do Cloud may still use an anonymous device id if a cloud feature is used.
- Sponsored, affiliate and "Book it" links on Stuff You Should Do are in v1 (5 Dec 2026). They are clearly labelled, plain links (a partner URL opened in the system browser, no ad SDK), never on nag, alert, notification or alarm screens, and never inside a reminder. Health items are never sponsored. Paid users can hide them. The Sponsored-links bullet and the Yes Ads declaration in section 8 belong on the v1 store listing. If an earlier test build does not yet show the links, drop that bullet and do not declare ads, but still do not say "no ads" or "ad-free".
- Check each feature line against the build that actually ships ("Quick Settings tile", "widget", "share sheet" and "Stuff You Should Do" only stay if those features ship, which they now have on `main`).
- The levels shown to people in the UI strings are Normal, Loud and Alarm (`res/values/strings.xml`); the code's internal names STANDARD, CRITICAL and PROMINENT are not shown. Alarm is the full-screen one that uses the full-screen intent.
- Screenshots, feature graphic (1024x500) and icon (512x512): **TBD**, not made. The icon and name still need the Due-derived replacement check (decision P10) and a trademark search (P6, not done).

## 4. Data safety form (implied by the code; for Tim to check against the live form)
Principle: answer for the release build with Do Cloud on. If the release build ships with blank cloud values, none of the "collected" rows apply (`app/build.gradle.kts`: `cloud_enabled`); then the answer is "no data collected" except as noted. Tim decided Do Cloud is in v1, so I assume it ships on. **The final form is for Tim; I have not opened Play Console.**

### 4.1 Data that leaves the phone, and where
| What | When | Goes to | Evidence |
| --- | --- | --- | --- |
| Firebase Anonymous Auth id (random uid) | First use of a cloud feature: connecting an assistant, or starting a purchase | Firebase Authentication (Google) | `FirebaseCloud.kt`: `auth.signInAnonymously()` (line 75) |
| FCM registration token, platform (`android`), app version | When cloud is on; refreshed on token change | Do Cloud Firestore `devices/{uid}`; Google FCM | `registerDevice` callable (`cloud/functions/src/phone/device.ts`); Spec 13 section 3B |
| Assistant-created reminders (uuid, title, due time, status, version, updatedAt) and their events (created, fired, nagged, snoozed, done, deleted, no titles in logs) | Only reminders an assistant created, only to that assistant's mirror; only while connected | Do Cloud Firestore | `syncAgentMirror` (`cloud/functions/src/phone/mirror.ts`); Spec 13 section 3E and 3G |
| Requests from an assistant (text of a reminder request, such as "call Mum tomorrow 6pm") | When an assistant calls Do Cloud | Do Cloud Firestore inbox, then the phone; deleted 7 days after finish or expiry | `cloud/functions/src/phone/inbox.ts`; `inboxKeepMs` in `config.ts` |
| Pairing code (stored hashed), assistant name, OAuth grants and tokens (stored hashed) | When pairing | Do Cloud Firestore | Spec 13 section 3C; `cloud/functions/src/oauth/` |
| Play purchase token, product id, package name, and the obfuscated account id (a one-way hash of the anonymous uid) | When a subscription purchase starts or is checked | Do Cloud, which calls the Google Play Developer API; the hash also goes to Google Play in the billing flow | `verifyPurchase` (`cloud/functions/src/billing/verify.ts`); `CloudEntitlement.obfuscatedAccountId` (Spec 13 build notes) |
| Subscription state (`state`, `expiryTime`, `autoRenewing`, `productId`, `lastCheckedAt`) | After a check | Do Cloud Firestore `devices/{uid}/entitlement` | Spec 13 section 3F |
| Standard request logs (IP address, time, URL path) | Any call to Do Cloud | Google Cloud logging; not used by Do to identify people | `cloud/README.md` step 14 mentions logs; the website privacy draft says so; **confirm in Google Cloud** |
| Install referrer string (the list code from a website link) | First launch after install from a list link | Read from Google Play on the phone; stays on the phone | `PlayReferrerSource.kt`; `do_install.xml` excluded from backup |
| Speech for voice add | When the person taps the microphone | Handled by the phone's own speech recogniser app (a separate app, not Do); Do receives text only | Manifest `<queries>` for `RECOGNIZE_SPEECH`; website privacy draft |
| **Reminder photos (Spec 19)**: one optional photo per reminder | Never leaves the phone. Picked with the system Photo Picker or taken with the system camera app; copied into Do's private storage (cut to about 1600 px, location and camera details removed); shown in the notification and on the reminder. Included in the person's own Do backup file only if they make one | **Nowhere.** Do Cloud does not sync photos (`WireReminder` has no photo field). Not in Android cloud backup (`backup_rules.xml`, `data_extraction_rules.xml`); only in a phone-to-phone transfer. Not read by any model or SDK | `photo/PhotoStore.kt`, `PhotoBackupTest`, `PhotoManifestTest`; `specs/19-photo-reminders.md` |

Not collected (as far as the code shows): name, email, phone number, contacts, location (Spec 17 removed location), photos (Spec 19 reminder photos stay on the phone, see the row above; "collected" means sent off the device, which they never are), files, calendar, health data, advertising id, analytics. No ad SDK and no analytics SDK; `firebase_analytics_collection_deactivated` is set `true` in the manifest. **To check (not run):** the merged release manifest and dependency list, to confirm no other SDK collects data. Firebase Cloud Messaging uses Firebase Installations, which creates an installation id; whether Play expects this declared as "Device or other IDs" is **TBD (Tim / check the live form)**. I have assumed yes, to be safe. Sponsored or affiliate links are in v1 but not built yet; review section 4.3 before this "not collected" list is used on the v1 listing.

### 4.2 Suggested answers (draft)
| Form question | Draft answer | Why |
| --- | --- | --- |
| Does the app collect or share any of the required user data types? | **Yes, collects** (changed from "no" under the old client-only plan) | Do Cloud, section 4.1 |
| Is all of the data encrypted in transit? | Yes (HTTPS to Firebase and Cloud Functions; assumed, standard for those services, **confirm**) | |
| Do you provide a way for people to request that their data is deleted? | Yes: disconnecting an assistant deletes its mirror, events and requests straight away; everything else is deleted automatically (7, 30 and 180 days). **TBD (Tim):** whether Play also needs a web page or email route for deletion requests (the support email is the route in the privacy draft) | Spec 13 section 3G; `cleanup.ts` |
| Data type: **Personal info** | Not collected | No name, email, address |
| Data type: **App activity** (other user-generated content) | Collected, only if the person connects an assistant: reminder titles and due times of reminders an assistant created. Purpose: app functionality. Not shared. Not optional per request, but the whole feature is optional | Mirror and inbox |
| Data type: **App info and performance** | Not collected by Do (no crash reporting, no analytics) | Confirm no crash SDK in the release build |
| Data type: **Device or other IDs** | Collected: anonymous Firebase uid and FCM token. Purpose: app functionality. Not shared with third parties other than as service providers (Google). Optional (only when cloud features used) | Section 4.1 |
| Data type: **Financial info / purchase history** | Play handles payment; Do Cloud holds the subscription state and a purchase token. Whether to declare "Purchase history" is **TBD (Tim / check the live form)**; I lean to declare it | `verifyPurchase` |
| Data type: **Location, Contacts, Photos, Audio, Files, Calendar, Health, Messages, Web browsing** | Not collected. (Voice uses the phone's own recogniser; Do gets text only.) **Photos (Spec 19):** a reminder photo is processed and stored on the phone only. It is not transmitted to Do, Do Cloud, an assistant or any SDK, so it is not "collected" or "shared" under the Data safety definitions. No `CAMERA`, storage or media permission is requested. **Re-check the Play definition on the live form** (processing only on the device is generally "not collected"; not run against the live form) | `PhotoManifestTest`; Spec 19 section 7 |
| Is any data "shared" with third parties? | Service providers (Google Firebase / Cloud) are generally not counted as "sharing"; **TBD (Tim)**: confirm on the live form. Assistant providers (OpenAI, Anthropic and others) receive what the person tells their assistant and what Do returns, under their own policies; that is the person's own action, but **TBD (Tim / legal)** how to describe it | Website privacy draft |
| Is the app designed for children? | No (section 8) | |

Whether the Do Cloud server-side processing needs any additional disclosure for reminder text sent to assistants is a **legal question for Tim**.

### 4.3 Sponsored or affiliate links (in v1, not built yet)
Labelled sponsored, affiliate or "Book it" links are in v1 (5 Dec 2026). Before the first build that shows them, re-check this form against the [Data safety help page](https://support.google.com/googleplay/android-developer/answer/10787469). Collection includes data the app or any SDK sends off the device. Sharing includes transfers to a third party. Using data to build advertising profiles cannot be treated as ephemeral.

- If Do only opens a partner URL in the system browser, and the URL has only a static referral or affiliate code with no device or user identifiers added by Do, there may be no new in-app collection to declare. The privacy policy should still say that tapping a Sponsored link leaves Do and may let the partner see the visit.
- If a later build uses an affiliate or ads SDK, appends a device or advertising id, or otherwise sends user or device data to a partner or network, declare that collection and any sharing, including an advertising or marketing purpose if it applies. The "advertising id is not used" row above would then need a review.

The tracking method is still open, so these rows cannot be filled in yet. **TBD (Tim)** before the first v1 build that includes the links (the links are in v1). See `docs/decisions/2026-12-05-sponsored-links-app-and-play.md`.

## 5. Permission declarations
Source for all rows: `app/src/main/AndroidManifest.xml` and `app/build.gradle.kts` on `web/launch-prep`.

| Permission / feature | In the manifest? | What Do uses it for | Play Console action |
| --- | --- | --- | --- |
| `USE_EXACT_ALARM` (default build, `exactAlarmMode=USE`); plus `SCHEDULE_EXACT_ALARM` with `maxSdkVersion=32` | Generated by Gradle (`generateExactAlarmManifest`). The alternative `SCHEDULE` build declares only `SCHEDULE_EXACT_ALARM`. Release builds are checked by `checkAlarmManifests` | Reminders must ring at the time set | Play may ask for a **declaration** for `USE_EXACT_ALARM`: its core function must be an alarm or calendar-style use. Specs 1 and 5 call this a fair case but "a reminder app is not named in the policy". **TBD (Tim):** choose USE (needs a declaration, no user toggle) or SCHEDULE (user can revoke it; app has a fallback to inexact alarms). Policy text not re-read today |
| `USE_FULL_SCREEN_INTENT` | Yes | The Alarm level (internally Prominent) shows over the lock screen | Spec 5, line 209: from Android 14 this is auto-granted only when the core function is alarms or calls; otherwise the user must grant it. Play reviews a **declaration** at publish. Do's fallback if refused: Prominent degrades and the app stays publishable. **TBD (Tim)** |
| `POST_NOTIFICATIONS` | Yes | Reminders are notifications | Runtime permission on Android 13+. No declaration |
| `RECEIVE_BOOT_COMPLETED` (and `LOCKED_BOOT_COMPLETED` broadcast) | Yes | Reschedule alarms after a restart, including before first unlock (direct boot) | No declaration |
| `VIBRATE` | Yes | Alert vibration | None |
| `ACCESS_NOTIFICATION_POLICY` | Yes | The health check links to Do Not Disturb access so Do can ring through DND when the person allows it (`AlertPermissions.kt`, `HealthIntents.kt`) | Special access the person grants in Settings. No form, but be ready to explain |
| **Foreground service types** | **None.** `FOREGROUND_SERVICE` is removed from the merged manifest (`tools:node="remove"`), with the comment "Do runs no foreground work" | No foreground service | **Nothing to declare.** If any build adds a foreground service later, Play requires a type and a declaration |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Merged in from libraries (`build.gradle.kts` lines 313-314 list them in the manifest check) | Do Cloud, Play Billing | Normal permissions. Confirm in the final merged manifest |
| Battery optimisation exemption (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) | **Deliberately not requested** (a check forbids it in every variant) | Do opens the system exemption list instead | None |
| Microphone | **Not requested.** Voice uses the system speech recogniser | | None |
| Camera, photos and media (`CAMERA`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VISUAL_MEDIA`, `READ_EXTERNAL_STORAGE`) | **Not requested** (Spec 19). Photo reminders use the system Photo Picker (`PickVisualMedia`) and the system camera app (`TakePicture` into a private `FileProvider` URI). The build's permission allow-list (`checkAlarmManifests`, which fails on any permission outside the Spec 13 list) and `PhotoManifestTest` fail if one is added | Attach one photo to a reminder | None. No photo or video permissions declaration is needed because Do does not request those permissions. The only manifest additions are a `<queries>` entry for `IMAGE_CAPTURE` (to hide Take photo when there is no camera app), an unexported `FileProvider`, and an `image/*` Share filter |
| Exported components | `MainActivity` (do:// links), `ShareActivity` (plain-text share, and one image since Spec 19), the quick-settings tile, widgets, `RescheduleReceiver` | | None |

Boot, exact alarm and full-screen intent behaviour on real Android 14+ phones for non-Samsung devices has not been tested by me. **NOT RUN.**

## 6. Subscription disclosure
Source: `specs/07b-play-subscription.md`, `docs/decisions/2026-11-27-pricing-and-tiers.md`.
- **Product:** "Do Unlimited" (name approved 3 Dec 2026). Product id `do_unlimited`, base plan `annual`, intro offer `first-year`. Tim creates these; I have not.
- **Price:** A$3.99 for the first year (Play introductory pricing, once per user), then A$9.99 a year, auto-renewing. No lifetime option. No trial. Other countries' prices are Tim's call; the app shows prices from Play and never hard-codes one.
- **What the paywall and any listing text must say:** that it renews automatically, the renewal price next to the intro price, and how to cancel (Google Play, Payments and subscriptions, or the management link in the app). Spec 7b section 3 has the rules.
- **Lapse behaviour:** reminders keep ringing and nagging; the person only can't add past the free limit until they renew. Backup and export always work.
- **Play Console settings Tim sets:** Resubscribe on, Pause off (decision 11, 28 Nov).
- **Policy checks (TBD):** Play's Payments and Subscriptions policy text on disclosure of the free-to-paid price jump has not been re-read for this plan. **Spec 7b cites the Payments policy; verify on the day.**
- **No real purchases** until Tim says. Licence testers only.

## 7. Content rating (IARC questionnaire): draft answers, for Tim to submit
Based on what the app does, not on a form I have seen today. Do has no violence, sexual content, profanity, gambling, drugs or user-to-user features. Expect the lowest rating. Points to answer honestly:
- Does the app share user-generated content between users? No. (An assistant adds reminders to the person's own list.)
- Does it share location? No. Does it allow purchases? Yes (subscription).
- Does it have web browsing or links out? The app opens Play subscription pages and may open outside links from catalogue items. **TBD:** confirm in the final build.
- Stuff You Should Do includes health and safety reminders (for example checks and screenings). It gives general information, not medical advice (the website terms say so). Whether the questionnaire treats that as anything other than "none" is **TBD (Tim)**.
- **The IARC rating is issued when Tim submits; I have not submitted.**

## 8. Target audience and content
- **Draft:** adults and general audience, **not designed for children under 13**. This must match the website privacy line "Do and this website are not directed at children under 13" (`web/src/pages.js`, flagged `TIM`). Whether to target 13+ or 18+ is **TBD (Tim)**. Choosing a child-directed audience would trigger Play's Families policy and a different data safety stance; I recommend not doing that.
- **News app / COVID / government / financial features declarations:** none apply as far as I can see. Play asks; the answer is No.
- **Ads declaration:** **Yes, the app contains ads.** Sponsored links on Stuff You Should Do are in v1, so this is the planned answer for the v1 store listing. If an earlier test build does not yet show the links, that build must not declare ads. Never use "no ads" or "ad-free" in the listing.
  Policy checked 5 Dec 2026 (AWST), to be re-checked on the day Tim fills the form:
  - [Ads declaration help](https://support.google.com/googleplay/android-developer/answer/9859455). Sponsored links on catalogue jobs are commercial placements in a content feed and match the native-ads example ("sponsored articles or ads within a feed"). The page says the "Contains ads" label is not meant to cover paid product placement or in-app purchase offers; even so, the safer and recommended answer is Yes when the links ship. Labelling them "Sponsored" is required, but it does not remove the need to declare. Misrepresenting the presence of ads can lead to suspension.
  - [Ads policy](https://support.google.com/googleplay/android-developer/answer/9857753). Ads must not mimic notifications or the app's own UI, and must not be disruptive. Keep the links off nag, alert, notification and full-screen alarm screens.
  - [Families Ads and Monetization](https://support.google.com/googleplay/android-developer/answer/9893335). These extra rules apply only if the app targets children. The draft audience above is not designed for children under 13, so they should not apply unless Tim changes that.
  The planned Console wording is "Yes, the app contains ads." Apps that contain ads show a "Contains ads" label on the store listing. Nothing has been entered in Play Console.

## 9. Other App content items to expect
Data deletion URL, account deletion (no user accounts exist; anonymous ids only: **confirm how Play wants this answered**), health apps declaration (Do is not a health app, but has a "health check" of phone settings; **TBD** whether Play's wording could confuse this), financial features (none), advertising id (not used in today's code, **confirm in the merged release manifest**; review again if an affiliate or ads SDK is added), and the app access section (no login needed: Do Cloud features are optional and need Tim's real deploy to test, so Play reviewers may need a note explaining how to pair, **TBD**).

## 10. What has to exist before Tim can submit
1. A named Play developer account and the app created in Play Console (Tim).
2. Do Cloud deployed (roadmap section 5), because the privacy policy and data safety describe it.
3. A privacy policy URL that is live and matches section 4.
4. The `do_unlimited` subscription created and the release build signed (the keystore and the cloud values are not in the repo).
5. Screenshots, icon, feature graphic.
6. An internal test track run with licence testers (Spec 7b AT-11 on Spec 10's equivalent).
7. Tim's explicit go-ahead for each submission step.

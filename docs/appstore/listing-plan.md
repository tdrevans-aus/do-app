# Do: App Store listing plan (draft)

Owner: Gareth (PM). Written 5 Dec 2026 (AWST). **A plan and drafts only.** Nothing here is submitted, entered in App Store Connect or published. Tim decides and does every App Store Connect step. An Apple Developer Program membership needs Tim's explicit go-ahead and has not been created.
Language: this file is in Australian English. **The listing text itself (sections 2 to 5) is US English**, as Tim decided on 3 Dec 2026 (and as the 2 Dec decision P13 already said for store listings).
Sources: the Play listing plan in `docs/play/listing-plan.md` (this file mirrors it), `docs/roadmap/v1.md`, `docs/strategy/DO-PRODUCT-STRATEGY.md` section 9A, `docs/decisions/2026-11-27-pricing-and-tiers.md`, `docs/ios/IPHONE-ENGINE-TEST-PLAN.md`, Spec 19 photo reminders, and Apple's pages cited in place. **App Store Connect form wording, Review Guidelines and store policy change; every answer must be re-checked against the live forms and [App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/) on the day Tim fills them in.** Anything marked **TBD (Tim)** or **unverified** is unknown to me or not checked in App Store Connect.

**Context, 5 Dec 2026 (AWST).** Tim decided the iPhone app is in v1, and that Google Play and the App Store launch together. Build Android first, then iPhone; launch only once iPhone passes the same reliability bar. This file is the App Store counterpart of `docs/play/listing-plan.md`. It does not replace that file.

## 1. Basics
Field limits and required properties: [App information](https://developer.apple.com/help/app-store-connect/reference/app-information/app-information/) and [Platform version information](https://developer.apple.com/help/app-store-connect/reference/app-information/platform-version-information/). Marketing guidance: [Creating your product page](https://developer.apple.com/app-store/product-page/).

| Field | Value |
| --- | --- |
| App name | Do (2 to 30 characters; "Do" is 2). Appears on the product page and at install |
| Bundle ID | **TBD (Tim).** Must match the Xcode project and cannot be changed after the first build is uploaded. The Android package is `com.evansappstudio.doapp`; whether the iOS bundle ID should match is not decided. The engine test uses `com.evansappstudio.doenginetest`, which must not be reused for the product app |
| SKU | **TBD (Tim).** Internal, not visible to customers; cannot be changed after the app record is added |
| Apple ID | Assigned by App Store Connect when the app record is created; not editable |
| Developer / publisher name | Evans App Studio (as on the website). **TBD (Tim):** the legal name on the Apple Developer Program membership (individual or organisation) |
| Support URL | **Required.** **TBD (Tim):** must lead to actual contact information. The support email is `evansappstudio@gmail.com` |
| Privacy policy URL | **Required for iOS.** **TBD (Tim): placeholder.** The website draft has the policy at `/privacy/` on `https://do.evansappstudio.co.uk`, but hosting is not decided and I have not verified that Tim owns that domain or that anything is deployed. Must match the Privacy Nutrition Label in section 6 |
| Marketing URL | Optional. **TBD (Tim)**, same reason |
| Primary language | US English, to match the 3 Dec website and store-listing decision |
| Category | Productivity or Utilities: **TBD (Tim).** There is no "Tools" category on the App Store. Primary category is required; a secondary category is optional. See [Choosing a Category](https://developer.apple.com/app-store/categories/) (**unverified** that this is the current category list URL; re-check on the day) |
| Price | Free to download. In-app auto-renewable subscription "Do Unlimited" (section 8) |
| Countries | **TBD (Tim)** |
| iPhone, iPad or both | **TBD (Tim).** If the app supports iPad, a 13-inch iPad screenshot is required. This draft assumes an iPhone app until Tim says otherwise |
| Apple Developer Program | [99 USD per membership year](https://developer.apple.com/programs/whats-included/), or local currency where available. Needs Tim's go-ahead. Not created |

## 2. Subtitle (US English, limit 30 characters)
A subtitle appears under the app name throughout the App Store and can be up to 30 characters ([Creating your product page](https://developer.apple.com/app-store/product-page/); [App information](https://developer.apple.com/help/app-store-connect/reference/app-information/app-information/)). It can be changed when submitting a new version.

> Reminders that nag until done

(29 characters.) Alternative: "It nags until you mark it done" (30).

## 3. Promotional text (US English, limit 170 characters)
Promotional text appears above the description, is up to 170 characters, and can be updated at any time without submitting a new version ([Creating your product page](https://developer.apple.com/app-store/product-page/); [Platform version information](https://developer.apple.com/help/app-store-connect/reference/app-information/platform-version-information/)). It is optional. It does not affect search ranking, so it must not be used as a second keyword field.

Draft (121 characters):

> Reminders that ring on time and keep nagging until you mark them done. Type them in, or let an assistant send them to Do.

Leave it blank at first if there is no current news. **TBD (Tim).**

## 4. Keywords (US English)
App Store Connect Help says you can provide [up to 100 bytes](https://developer.apple.com/help/app-store-connect/reference/app-information/platform-version-information/) of keywords (each greater than two characters). Apple's product-page guide describes the same field as [limited to 100 characters total](https://developer.apple.com/app-store/product-page/), with terms separated by commas and no spaces between terms (spaces are allowed inside a phrase, for example `to do`). **Treat the App Store Connect Help "100 bytes" figure as the form limit** and re-check the live form. Do not repeat the app name or company name. Do not use competing app names, trademarked terms, or irrelevant terms (Apple lists these as common rejection reasons).

Draft (80 bytes, all ASCII):

> reminder,nag,alarm,to do,checklist,recurring,notification,repeat,schedule,backup

Do not include "Due" or other competitor names. **TBD (Tim)** after a pass for trademarks and relevance.

## 5. Description draft (US English, limit 4,000 characters)
Plain text only; HTML is not supported. Required and localisable. The first sentence is what people can read before they tap to read more ([Platform version information](https://developer.apple.com/help/app-store-connect/reference/app-information/platform-version-information/); [Creating your product page](https://developer.apple.com/app-store/product-page/)). Apple's product-page guide says to avoid specific prices in the description, because pricing is already shown on the product page and may not be accurate in every region.

Rules applied: no mention of any free limit or reminder count; no "no server" claims; no mention of other apps by name; no price in the text; no "no ads" or "ad-free" promise; no ADHD or medical claims; only features that will be in the iPhone v1 app (see notes); no claims about assistants other than what Spec 13 builds. "No account needed" is allowed and only means no sign-up or login (`docs/roadmap/v1.md` section 6).

> Do is a reminder app that doesn't give up. It rings on time, then keeps nagging until you mark the reminder done.
>
> **Reminders you can't miss**
> - Nags on a schedule you choose until you tap Done, snooze, or reschedule.
> - Pick the alert level for each reminder: Normal, Loud or Alarm.
> - Quiet hours keep the nagging away at night, with exceptions you control.
>
> **Add things the way you say them**
> - Type "Bins out every Thursday 7pm" and Do works out when.
> - Quick Times for the common ones, and repeats from every few minutes to every year.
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
> - Do Unlimited is an optional yearly subscription. Manage or cancel it any time in Settings or on the App Store.
> - Back up and restore to a file or folder you choose.
>
> Questions or feedback: evansappstudio@gmail.com

Notes for Tim:
- This is adapted from the Play description. Android-only surfaces (the Quick Settings tile, and any widget, share sheet or shortcut not yet designed for iPhone) are left out on purpose. Put a capture-surface line back only for what the iPhone build actually ships. **Unverified** until that app exists.
- Alert level behaviour on iOS (whether Loud gets through Focus, whether Alarm uses [AlarmKit](https://developer.apple.com/documentation/alarmkit) or another API, whether a health check of Focus and notification settings ships) is **unverified** until the engine test and the iPhone app are done. Do not claim "gets through Do Not Disturb" or "fills the screen" on the App Store listing until that is true on iPhone and allowed by Apple.
- "No account needed" means no sign-up or login. Do Cloud may still use an anonymous device id if a cloud feature is used.
- Sponsored, affiliate and "Book it" links on Stuff You Should Do are in v1 (5 Dec 2026). They are clearly labelled, plain links (a partner URL opened in the system browser, no ad SDK), never on nag, alert, notification or alarm screens, and never inside a reminder. Health items are never sponsored. Paid users can hide them. The Sponsored-links bullet belongs on the v1 listing. If an earlier test build does not yet show the links, drop that bullet, but still do not say "no ads" or "ad-free".
- Check each feature line against the iPhone build that actually ships.
- [Guideline 3.1.2](https://developer.apple.com/app-store/review/guidelines/#subscriptions) requires clear subscription disclosure (what is paid for, title, duration and price) before a customer subscribes, and links to the privacy policy and terms. Re-read the live guideline on the day. Prices stay out of this description; the in-app paywall and App Store product page carry them. **TBD (Tim / legal):** whether any extra auto-renewal wording must also appear in this description.
- Screenshots and the 1024x1024 App Store icon are **TBD**, not made. The icon and name still need the Due-derived replacement check (decision P10) and a trademark search (P6, not done).

## 6. Privacy Nutrition Label (App Privacy)
Apple calls these answers the Privacy Nutrition Label on the product page. You must disclose data you and any third-party partners (SDKs) collect, unless every optional-disclosure criterion is met. "Collect" means transmitting data off the device in a way that lets you or a partner access it for longer than is needed to service the request in real time. Answers can be updated without submitting an app update. Sources: [App privacy details on the App Store](https://developer.apple.com/app-store/app-privacy-details/) and [Manage app privacy](https://developer.apple.com/help/app-store-connect/manage-app-information/manage-app-privacy/). **I have not opened App Store Connect. The final answers are for Tim, re-checked on the live form, and in my view should have a legal read.**

Principle: answer for the release build with Do Cloud on, same assumption as the Play plan. If the iOS release ships with blank cloud values, only declare what that build actually transmits.

### 6.1 Data that leaves the iPhone, and where
Mirrored from the Play plan (`docs/play/listing-plan.md` section 4.1). The iPhone client is not built yet, so this is the intended Do Cloud behaviour, not observed iOS code. **Unverified on iOS.**

| What | When | Goes to | Notes |
| --- | --- | --- | --- |
| Firebase Anonymous Auth id (random uid) | First use of a cloud feature: connecting an assistant, or starting a purchase | Firebase Authentication (Google) | Same as Android. Likely declared as Identifiers: User ID |
| Push registration token, platform, app version | When cloud is on; refreshed on token change | Do Cloud Firestore; delivered via FCM over APNs | APNs is [Apple's push service](https://developer.apple.com/documentation/usernotifications). Likely Identifiers: Device ID. **TBD** exact label on the live form |
| Assistant-created reminders (uuid, title, due time, status, version, updatedAt) and their events | Only reminders an assistant created, only while connected | Do Cloud Firestore | User Content / other user-generated content. Same scope as Play |
| Requests from an assistant (text of a reminder request) | When an assistant calls Do Cloud | Do Cloud inbox, then the phone; deleted 7 days after finish or expiry | Same as Play |
| Pairing code (stored hashed), assistant name, OAuth grants and tokens (stored hashed) | When pairing | Do Cloud Firestore | Same as Play |
| App Store transaction identifiers and signed transaction / renewal data, plus an account binding token | When a subscription purchase starts or is checked | Do Cloud, which calls the App Store Server API and receives App Store Server Notifications V2 | Purchases. StoreKit [`appAccountToken`](https://developer.apple.com/documentation/storekit/product/purchaseoption/appaccounttoken(_:)) is the documented binding; mapping from the anonymous uid is not designed here |
| Subscription state | After a check | Do Cloud Firestore entitlement record | Same idea as Play |
| Standard request logs (IP address, time, URL path) | Any call to Do Cloud | Google Cloud logging | **Confirm in Google Cloud**, as on Play |
| Speech for voice add, if the iPhone app offers it | Only if that feature ships | The system speech recogniser; Do would receive text only | Do not declare until the iPhone app actually offers voice add. **Unverified** |
| **Reminder photos (Spec 19):** one optional photo per reminder | On Android these never leave the phone (copied into private storage, not synced by Do Cloud, not in iCloud-style Android backup; only in a person-made backup file if they make one). The iPhone app should follow the same rule | **Nowhere, if the iPhone build matches Android.** That is the intent, not observed iOS code | Apple's "collect" definition is transmission off the device. If photos stay on the device, they are not collected. Apple also says that if you ask people to upload a media type such as photos, you need to disclose that type. **TBD (Tim / legal):** re-check the live App Privacy questions. If a photo never leaves the device except in a backup file the person chooses to make and keep, my draft is "not collected". If iCloud backup, a share sheet or Do Cloud ever transmit the photo, declare User Content: Photos or Videos and say so in the privacy policy |

Not collected, if the iPhone app matches today's Android code: name, email, phone number, contacts, location, health data, advertising / tracking identifiers used for tracking. No ad SDK and no analytics SDK are planned. **To check** once an iOS dependency list exists, including Firebase Installations and any crash reporter. Sponsored or affiliate links are in v1 but not built yet; review this label before the first iPhone build that includes them.

### 6.2 Suggested answers (draft)
| Question (paraphrased) | Draft answer | Why |
| --- | --- | --- |
| Does the app collect data that must be disclosed? | Yes, if Do Cloud ships on | Section 6.1 |
| Used for tracking (linked with third-party data for advertising, or a data broker)? | No, on current design. Re-check if sponsored or affiliate links or an ads SDK are added | Same stance as the Play plan |
| Identifiers: User ID | Collected: anonymous Firebase uid. Purpose: App Functionality. Linked to the user: **TBD** (it is the device's anonymous id, not a name). Not used for tracking. Optional (only when a cloud feature is used) | |
| Identifiers: Device ID | Collected if an FCM / APNs token or Firebase installation id is sent. Purpose: App Functionality. **TBD** exact types on the live form | |
| Purchases | Collected if Do Cloud stores subscription state or transaction ids. Purpose: App Functionality. **TBD** on the live form; I lean to declare it | |
| User Content (other, and photos or videos) | Other user-generated content: assistant-created reminder titles and due times, only if an assistant is connected. Photos or Videos: not collected, if photos stay on the device (section 6.1). **TBD (Tim / legal)** | |
| Contact Info, Location, Health and Fitness, Financial Info (payment card details), Contacts, Browsing History, Search History, Usage Data, Diagnostics | Not collected by Do, on current design. Payment is handled by the App Store, not typed into Do. Confirm no crash or analytics SDK | |
| Third-party partners | Google Firebase / Cloud as service providers. Their collection counts as yours if their SDK is in the app. Assistant providers receive what the person tells their assistant; **TBD (Tim / legal)** how to describe that | |

## 7. Age rating
An age rating is required at the app level and applies across platforms. Tim completes the [age rating questionnaire](https://developer.apple.com/help/app-store-connect/manage-app-information/set-an-app-age-rating/) in App Store Connect (in-app controls, then frequency of each content description). Apple then assigns a global rating and any region-specific ratings (including Australia). Values and definitions: [Age ratings values and definitions](https://developer.apple.com/help/app-store-connect/reference/app-information/age-ratings-values-and-definitions/). An Unrated app cannot be published on the App Store.

Draft stance, not a completed questionnaire and **not a rating I can assign**:
- Do has no violence, sexual content, profanity, gambling, drugs or user-to-user features. I would expect a low rating, but **the rating is issued when Tim submits the questionnaire. I have not submitted it and must not invent a number such as 4+.**
- The app is not intended to be Made for Kids. Once Made for Kids is approved it cannot be changed. I recommend not selecting it, matching the Play plan's "not designed for children under 13".
- Stuff You Should Do includes health and safety reminders (for example checks and screenings). It gives general information, not medical advice. Whether any "Medical or Treatment Information" question applies, and whether a Health & Fitness or Medical category (not recommended here) would trigger a regulated medical device declaration, is **TBD (Tim)**. See also the [regulated medical devices](https://developer.apple.com/help/app-store-connect/reference/app-information/app-information/) note on the App information page.
- Does it allow unrestricted web access? The app may open outside links from catalogue items. **TBD** once the iPhone app exists.
- In-app purchases (the subscription) must be answered honestly.

## 8. Subscription group and Do Unlimited
Sources: [Offer auto-renewable subscriptions](https://developer.apple.com/help/app-store-connect/manage-subscriptions/offer-auto-renewable-subscriptions/), [Set up introductory offers](https://developer.apple.com/help/app-store-connect/manage-subscriptions/set-up-introductory-offers-for-auto-renewable-subscriptions/), [Auto-renewable subscriptions](https://developer.apple.com/app-store/subscriptions/), [Guideline 3.1.2](https://developer.apple.com/app-store/review/guidelines/#subscriptions), `docs/decisions/2026-11-27-pricing-and-tiers.md`. Tim creates these; I have not.

- **Product:** "Do Unlimited" (name approved 3 Dec 2026). One subscription group containing one 1-year auto-renewable subscription, the App Store equivalent of Play's product id `do_unlimited`, base plan `annual`, intro offer `first-year`. The App Store product id is **TBD (Tim)** when the product is created (matching the string `do_unlimited` is only a suggestion; I have not verified App Store Connect's product id rules).
- **Price:** A$3.99 for the first year, then A$9.99 a year, auto-renewing. No lifetime option. No trial (a free-trial introductory offer is a different type and is not used). Other countries' prices are Tim's call; the app should show prices from StoreKit and never hard-code one.
- **Introductory offer:** for a 1-year standard duration, a 1-year pay-up-front offer is the documented fit. Apple's help says each person may redeem only one introductory offer per subscription group. You can have one current and one future introductory offer per storefront.
- **Subscription group:** people can have only one active subscription in a group at a time. With a single annual product, one group is enough. The group display name is **TBD (Tim)**; "Do Unlimited" is the obvious candidate and must be counted against the live form's character limit.
- **In-app purchase display on the product page:** Apple's product-page guide says in-app purchase names are limited to 35 characters and descriptions to 55 characters. I have not opened App Store Connect to confirm those limits on the live form. **Unverified against the form.** Draft display name: "Do Unlimited" (12). Draft description, if 55 characters is correct: "Unlimited reminders. First year intro, then yearly." (50, US English). **TBD (Tim).**
- **What the paywall must say:** automatic renewal, the renewal price next to the intro price, duration, and how to cancel (Settings, or the App Store subscriptions page). Links to the privacy policy and terms of use must be available in the app ([Guideline 3.1.2](https://developer.apple.com/app-store/review/guidelines/#subscriptions)). Re-read the live guideline on the day.
- **Lapse behaviour:** same as Play: reminders keep ringing and nagging; the person only can't add past the free limit until they renew. Backup and export always work.
- **Server verification:** Do Cloud verifies signed transactions with the [App Store Server API](https://developer.apple.com/documentation/appstoreserverapi/get-transaction-info) (for example Get Transaction Info) and StoreKit 2 [`jwsRepresentation`](https://developer.apple.com/documentation/storekit/verificationresult/jwsrepresentation-21vgo) / [`JWSTransaction`](https://developer.apple.com/documentation/appstoreserverapi/jwstransaction), and follows renewals, refunds and expiry with [App Store Server Notifications V2](https://developer.apple.com/documentation/appstoreservernotifications/app-store-server-notifications-v2). Production and sandbox notification URLs are set in App Store Connect.
- **Play-only Console settings (Resubscribe on, Pause off) have no equivalent I have verified in App Store Connect.** People resubscribe through their Apple Account. Whether a win-back offer should be used is not decided.
- **No real purchases** until Tim says. Sandbox / TestFlight only.

## 9. Screenshots, previews and icon
Sources: [Screenshot specifications](https://developer.apple.com/help/app-store-connect/reference/app-information/screenshot-specifications/), [Creating your product page](https://developer.apple.com/app-store/product-page/).

- At least one and up to 10 screenshots per device size, `.jpeg`, `.jpg` or `.png`, no alpha channel or transparency. Must follow the App Store Review Guidelines.
- **Required to submit:** at least one screenshot for **iPhone with Dynamic Island (medium display)**. Accepted portrait sizes: **1179 x 2556** or **1206 x 2622** pixels (landscape is the swapped pair). Example devices on Apple's list: iPhone 18 Pro, 17 Pro, 17, 16 Pro, 16, 15 Pro, 15, 14 Pro.
- If the UI is consistent across sizes, those required screenshots can be scaled down by App Store Connect for smaller devices. Optional extra sizes (large Dynamic Island, Face ID, Home Button) are listed on the specifications page and are not required if the required set is provided.
- **If the app supports iPad:** at least one 13-inch iPad screenshot is required (2064 x 2752 or 2048 x 2732 portrait, or the swapped landscape pair). Not required if the app is iPhone-only. **TBD (Tim).**
- iPhone Duo screenshots become required from April 2027 for apps using the iOS 27.1 SDK or later. Not required for a first submission today. **Re-check if the first ship is after that date or uses that SDK.**
- App previews are optional: up to three per localisation per device size, up to 30 seconds, footage captured on the device. The website hero video is not a substitute unless it is actual app footage that meets preview rules. **TBD.**
- App icon: follow the [Human Interface Guidelines for app icons](https://developer.apple.com/design/human-interface-guidelines/app-icons). The commonly required App Store icon is 1024 x 1024 pixels; **re-check the HIG and the live form on the day** (I have not uploaded one).
- Screenshots, previews and the icon are **TBD**, not made.

## 10. App Review notes (alarms, notifications and testing)
The Notes field is not visible to customers, can be edited at any time, and can contain up to 4000 bytes ([Platform version information](https://developer.apple.com/help/app-store-connect/reference/app-information/platform-version-information/)). Draft for Tim to edit once the iPhone app exists. **Unverified against a real build.**

Suggested points to include:
- Do is a reminder app. Its core job is to fire at a set time and nag until the person marks the reminder done. Please allow notifications, Time Sensitive notifications if prompted, and any alarm permission the build requests, or the app cannot be reviewed fairly.
- There is no sign-up or login. Cloud features (assistant pairing and purchase restore) use an anonymous id. If a pairing-code walkthrough is needed, attach it here. **TBD** once Do Cloud is deployed.
- Subscription: sandbox / TestFlight account instructions, and that existing reminders keep nagging if a subscription lapses.
- **Time Sensitive notifications:** the Time Sensitive Notifications capability can be added by the developer. If the build uses `interruptionLevel = .timeSensitive` for Loud or similar, say so, and ask the reviewer to allow Time Sensitive for Do in Settings if a Focus is on.
- **[AlarmKit](https://developer.apple.com/documentation/alarmkit)** (iOS 26 and later): if the product app uses it, it needs `NSAlarmKitUsageDescription` in Info.plist and user authorisation through `AlarmManager.requestAuthorization` ([requestAuthorization()](https://developer.apple.com/documentation/alarmkit/alarmmanager/requestauthorization()), [NSAlarmKitUsageDescription](https://developer.apple.com/documentation/bundleresources/information-property-list/nsalarmkitusagedescription)). Explain which alert levels use it, and how to grant the permission. **Whether Do uses AlarmKit is unverified** until the engine test (`docs/ios/IPHONE-ENGINE-TEST-PLAN.md`) is done and the product app is built. Do not claim it in the notes until it is in the binary.
- **Critical Alerts** ([entitlement](https://developer.apple.com/documentation/bundleresources/entitlements/com.apple.developer.usernotifications.critical-alerts)): requested through [Capability Requests](https://developer.apple.com/help/account/capabilities/capability-requests/). This has not been applied for and has not been granted. The engine test plan notes that a general reminder app may be refused, and that AlarmKit may make it unnecessary. Include this in the review notes only if the entitlement is granted and the binary uses it.
- Local notifications are subject to Apple's 64 pending-request limit; if the build uses a rolling top-up, say so briefly so a long nag test is not read as a bug.
- Photo reminders, if present: one optional photo per reminder, stored on the device, not uploaded to Do Cloud, not analysed.
- A short test script: create a reminder due in one minute at each alert level; mark one done and confirm nags stop; try with the silent switch and with a Focus on, and note the expected behaviour for that build.

Contact name, email and phone for App Review are **TBD (Tim)**. Phone numbers must be in international format.

## 11. What has to exist before Tim can submit
1. Tim's go-ahead, then an Apple Developer Program membership, and the app record created in App Store Connect.
2. The iPhone app built and held to the same reliability bar as Android, including the engine test findings.
3. Someone with an iPhone to test it (Tim is on Android).
4. Do Cloud deployed (`docs/roadmap/v1.md` section 5), because the privacy policy and the Privacy Nutrition Label describe it, including the App Store purchase checks, App Store Server Notifications V2, APNs / FCM, and App Check (App Attest, with DeviceCheck only if a supported iOS version needs that fallback).
5. A privacy policy URL that is live and matches section 6.
6. The Do Unlimited subscription group and introductory offer created, plus a signed, TestFlight-ready build (certificates, profiles and cloud values are not in the repo).
7. Screenshots, icon, and completed age rating questionnaire and App Privacy answers.
8. App Review notes that match the binary (especially AlarmKit and Critical Alerts).
9. Tim's explicit go-ahead for each submission step.

Nothing in this file is submitted, paid for or created until Tim says so.

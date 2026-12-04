# Website landing page redesign

Owner: Gareth (PM). Status: draft spec only. Date: 4 Dec 2026 (AWST).
Base: `docs/web-copy-3dec` (PR #24). Catalogue: v3, 150 items (PR #26).
Do not deploy, touch Vercel, or publish anything. Build from `web/src/pages.js` on #24, not from the live beta at [do-website-beta.vercel.app](https://do-website-beta.vercel.app/), which still names Gemini, promises a widget, and says the app "needs no account."

## Job of the page

Move the first screen from selling the app to recognising the reader: an overwhelmed American mom, roughly 30 to 55, who is holding the household list in her head. The hook is "fifty things at once." The gasp is Stuff You Should Do: a scroll of 150 ordinary jobs (pest treatment, the dryer vent, the car service) that she suddenly realises are hers.

Speak to "you." Do not say "for moms" in the headline. Soft-associate with busy-mind and ADHD-style social content (the jolt of recognition, the list of things you have been meaning to do), but never name or claim ADHD, executive function, neurodivergence, diagnosis, or "designed for ADHD" on the page, in meta tags, or in the social-image alt text. Page copy is US English. No health claims, scare or urgency, invented stats or testimonials, or parked features (widgets, sharing, or iPhone as if it were available). Do not add site analytics; the privacy page still says there are none.

## Draft headlines

**Preferred:** Your head is holding fifty things at once.

Lede: The permission slip, the pest treatment, the dryer vent. Do is the Android reminder that keeps nagging until you mark it done.

**Alternatives:** (1) Fifty things at once. And you're the one remembering all of them. (2) It's not that you forget. It's that there are fifty things to remember. (3) Put the fifty things down. Do will keep at you until they're done.

Keep "Do. It won't let you forget." as a later brand line, or in the title tag, not as the H1. Drop the eyebrow "Reminders for Android" from the open; Android can sit under the buttons.

## Section outline and draft copy

**1. Hero (recognition).** Headline and lede as above. Primary CTA: official Google Play badge, Get Do for Android, with "For Android phones" under it. Secondary: See the stuff people forget, jumping to the catalogue scroll. The lock-screen nag (prescription, every 5 minutes until marked done) can stay as a quieter companion, not what the headline is about.

**2. The gasp (catalogue scroll).** The centre of the page, not a row of six cards. A continuous, slowly moving strip of all 150 titles from PR #26, pausable and keyboardable, with no auto-play trap. Mix everyday jobs with ones people pay a service for, so the strip includes "Book a pest control treatment," "Clean the dryer vent and duct," and "Book the car service" alongside smoke alarms, gutters, kids' forms and the furnace service. Show the title and a light area tag (Home, Car, Kids). Leave recommended intervals off the strip; "how often" lives on the guide and item pages. Line above: One hundred and fifty things most people mean to do, and usually keep in their head. Scroll them. Add the ones that are yours. End with See the whole guide. Take the six popular cards off the home page; the guide can keep a browsable layout.

**3. What Do actually does.** After the gasp, so the product is the relief, not the opener. Heading: Then it keeps at you until it's done. Body: Do rings on time. It can get through Do Not Disturb when you say it matters, and it respects your quiet hours. It nags until you mark it done. The app works offline, with no sign-up or login. Do not use "no account" as a slogan. Do Cloud is optional, for people who connect an assistant.

**4. How things get in.** Three short pillars, parked features cut.

- Type it the way you say it. "Bins out every Thursday 7pm." Do works out the when, from the app or anything you share to it.
- Start with what people forget. Pick what you look after. Do suggests the rest.
- Let your assistant set it. Connect an AI assistant such as ChatGPT or Claude. It adds reminders through Do Cloud; Do makes sure you actually hear about them.

Do not name Gemini until that connection is real. Do not mention a widget.

**5. Price and close.** The website never mentions the free limit of 5 of your own reminders (`docs/decisions/2026-11-27-pricing-and-tiers.md`, 2 Dec). Stuff You Should Do is always free, and catalogue jobs never count toward that limit. Writers should know the cap; the page should not say it. Heading: Free to download. Stuff You Should Do is always free. Do Unlimited is an optional yearly subscription on Google Play. Body: Do Unlimited is A$3.99 for the first year, then A$9.99 a year, in Australian dollars. Google Play shows the price where you are. No ads, ever. If you stop paying, your reminders keep nagging. Repeat the Play badge. Do not invent a US dollar price.

**6. Footer.** Unchanged: Evans App Studio, Perth, Western Australia; Privacy; Terms; Suggest something; Contact (evansappstudio@gmail.com, confirmed in #24).

## CTA, cuts, and success

Primary CTA, in the hero, the price band, and the home-page header: Get Do for Android, using Google's official Play badge and the listing URL already in `web/src/config.js`. The listing is not live until Tim says so; the badge can look ready but must not pretend the app is on sale. Secondary: See the stuff people forget (the scroll) and See the whole guide (the catalogue index). My list stays in the header, not as the hero CTA.

Cut from the #24 home page, and from the live beta where it still appears: the H1 "Do. It won't let you forget."; "Reminders for Android" as the first line; "Three ways things get into Do" as the first section after the hero; the six-card popular grid; the widget line; Gemini; "needs no account"; any promise of widgets or sharing; scare, urgency, health outcomes, made-up numbers, and quotes nobody said. Leave the guide, topic, item, my-list, privacy, terms and suggest pages alone except where a headline or nav label must stay consistent.

Do not add analytics to measure this. Success is a read-through with a handful of women in the target group ("that's me" at the headline, a stop or wince at the scroll, nobody scolded or medically labelled); once the Play listing is live, Play Console visitors from the site and the install rate from those visits; and a rules pass (no ADHD language, parked features, limit mention, or invented proof; US English; facts in line with #24 and catalogue v3).

Out of scope: building or deploying the page, a new social image, rewriting privacy or terms, the in-app picker (Spec 11b), and any Vercel or domain work, including do.evansappstudio.co.uk, which still hosts the live beta's share image. Open for Tim: whether the AUD prices belong on a US-facing page, or whether we keep only "see Google Play for the price where you are," as the #24 template does.

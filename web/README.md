# Do website

The website for Do at `https://do.evansappstudio.co.uk`: the home page, the Stuff You Should Do guide and the "build my list" flow that sends a list to the app.

It's a static site. `npm run build` reads a read-only snapshot of the catalogue in `catalogue/` (catalogue v3: `sysd.json`, schema 3, 150 items; `ordinals.json`; `frequencies.json`; see `catalogue/SOURCE.md`) and writes plain HTML into `dist/`. The app on `main` is being rebuilt separately and still has an older catalogue, so the site keeps its own copy and never edits the app's files. `npm run check-catalogue` compares the two. Adding or changing catalogue items needs no code change: rebuild and the new pages, counts, search, sitemap and list codes follow. The look, structure and wording come from `docs/web/*.dc.html`; the list code follows `docs/web/LIST-FORMAT.md`.

## Run it

Needs Node 20 or later (built and tested on Node 22).

```sh
cd web
npm install
npm run build        # writes dist/
npm run serve        # http://localhost:4321 (follows vercel.json's rewrites)
```

## Test it

```sh
npm test             # unit tests: list code, page generation, Spec 17 (test/spec17.test.js), launch prep (test/launch.test.js), source check script
npm run check-links  # every internal link, #fragment, asset and import in dist/ (after a build)
npm run verify       # build + test + link check
npm run e2e          # browser checks in Chromium (needs Playwright; see below)
npm run screenshots  # screenshots at 1280 and 375 px, plus axe-core checks, into screenshots/
npm run check-sources  # requests every topic source link (needs the internet; see "Source links" below)
npm run og-image     # remakes assets/og.png, the 1200 by 630 share image (needs Playwright)
npm run check-golive # fails while anything marked for Tim is left (drafts, [DATE], governing law, a catalogue that differs from the app); not part of npm test
npm run check-catalogue  # does web/catalogue/ match the app's catalogue? (list codes need them to match)
node --test test/landing.e2e.js  # browser checks for the landing page strip, pause, reduced motion, phone width, axe (after a build)
```

`e2e` and `screenshots` use Playwright with Chromium. They use a local `playwright` package if there is one, otherwise the global install (`npm i -g playwright && npx playwright install chromium`). They are not part of `npm test`, so the build doesn't need a browser. The latest results are in `screenshots/results.md`.

## What's where

| Path | What |
| --- | --- |
| `src/build.js` | The build: pages, `assets/catalogue.json`, `sitemap.xml`, `robots.txt`, `404.html` |
| `src/catalogue.js` | Loads and checks the catalogue, ordinals and frequency table (the build stops if an item has no ordinal, two items share one, a topic spans two areas, an item's default or choices are not in the frequency table or the default is not among its choices, or a topic has no sources); works out topics (with their sources), leads, area pages and related topics. Area names and intros are here. |
| `src/pages.js` | Page templates |
| `src/config.js` | Site origin, the Play listing URL, the contact email and the share image |
| `src/assets.js` | Fingerprinting: the stylesheet, scripts and store badges are served from `/assets/v/<hash>/`, where the hash comes from their contents |
| `assets/badges/` | The official Google Play and App Store badges, unmodified |
| `src/lib/suggest.js` | The suggestion email's text and `mailto:` link, shared by the tests and the browser |
| `src/lib/listcode.js` | The list code (LIST-FORMAT.md version 2, with frequency choices and `choiceKey()`). Shared by the build, the tests and the browser. |
| `src/lib/text.js` | Wording (interval phrases, frequency choices, the "How often should you ...?" question), shared with the browser |
| `assets/site.css` | All styles |
| `catalogue/` | The read-only catalogue snapshot the site builds from, the list code spec and the reference codec (`SOURCE.md` says where each came from) |
| `assets/js/` | Browser scripts: `strip.js` (the home page strip), `site.js` (list count, add buttons, search, suggest form), `mylist.js` (the three steps, step pills, "how often" choices, code, Share), `landing.js` (`/l/<code>`), `share.js` (Web Share API, or copy the link), `store.js` (localStorage) |
| `scripts/` | Link checker, local server, screenshots, browser checks, share image (`og-image.js`), source link check (`check-sources.js`) |
| `assets/og.png` | The share image for link previews (made by `npm run og-image`, committed) |
| `vercel.json` | Vercel settings: build, `/l/<code>` rewrite, trailing slashes, security headers, caching |

Pages: `/`, `/stuff-you-should-do/` (search), one page per area (`/stuff-you-should-do/home/` and so on), one per topic (`/stuff-you-should-do/<topic-id>/`), `/my-list/`, `/l/<code>`, `/suggest/`, `/privacy/`, `/terms/`.

## Landing redesign and navigation (4 Dec 2026)

From `specs/web-landing-redesign.md` (branch `docs/web-landing-redesign`), with Tim's rules: no prices anywhere, no free limit, no ADHD, body doubling or health claims, no invented stats or testimonials, US English, and no marketing of widgets, sharing or Gemini.

- **Home page, in order:** the hero ("Your head is holding fifty things at once."), three numbered steps, the strip of every catalogue job, what Do does, how things get in, price, and the footer. The old H1 is now the title tag. The six popular cards, the "Reminders for Android" eyebrow and the widget line are gone.
- **The strip** (`assets/js/strip.js`) shows all 150 job titles with an area tag, in three rows, lead jobs first and then one area at a time. It drifts slowly. It stops while the pointer is over it, while it has keyboard focus, for 4 seconds after a touch, wheel or key, when it is off screen and when the tab is hidden. The Pause button stops it until pressed again. With reduced motion, or without JavaScript, it is a still list you scroll sideways. A second copy for the loop is `aria-hidden` and `inert`.
- **Navigation:** every page has the same header: Do (home), Stuff You Should Do (the guide), My list (with the count) and a Get Do button that goes to the store badges on the home page. The home page shows the path as three linked steps: see what people forget (the strip), pick yours (`/my-list/`), get Do (the badges). After the strip, "Pick the ones that are yours" goes to `/my-list/`; the list's last step has the Play badge.
- **Tim's follow-ups (4 Dec):**
  - The hero names the app (a Do mark, "The reminder app that won't let you forget") and shows the lock-screen nag beside the headline.
  - No "for Android" or "Coming soon to iPhone". While `SITE.iphoneLive` is false, a "Do for iPhone" button (our own, not Apple's badge, which may only link to an App Store page) goes to `/iphone/`, a coming-soon page with an "Email me when it's out" link. With `countIphoneVisits` on, after Web Analytics is turned on for the Vercel project, that page alone loads Vercel's cookieless counter, and the privacy page says so. When Do is in the App Store, set `iphoneLive` and `appStoreUrl` and Apple's badge links there.
  - Video: set `SITE.youtubeId` and the hero shows a play button over the phone picture. Nothing loads from YouTube until it's pressed (`assets/js/video.js`, privacy-enhanced mode; the CSP allows only `www.youtube-nocookie.com` frames).
  - No job count on the page, because the catalogue grows. Strip cards are shaded by area.
  - No sentence starts with "Do" meaning the app (it reads as the verb): "the app" instead.
- Tests: `test/landing.test.js` (structure, strip, header on every page, the rules, iPhone, video, wording) and `test/landing.e2e.js` (in a browser).

## Spec 17: no location, choose how often, US first

- **No location.** The site never asks or works out where someone lives: no region picker, no "Where you live" panel, no region-based hiding, no region in the list code, and `regions.js` is gone. The areas question ("What do you look after?") stays. `test/spec17.test.js` searches the built pages and scripts for region code or text.
- **How often.** On My list (step 3) each job has a "How often" choice from its `choices`, starting at its default (`every`, marked "(suggested)"). Picking a less-often choice shows the job's `recommendNote`, if it has one. Only non-default choices are stored (`choices` in `do.list.v1`); a job taken off the list keeps its choice for when it comes back, and "Clear my list" removes them all. Only the choices of jobs on the list go into the code. A list too long for one code (over 96 bytes, possible only with many changed choices) shows a plain message instead of a code. The `/l/` page shows each job's frequency from the code (`choiceKey()`, which falls back to the default), and "Change this list on this device" keeps the choices.
- **Topic pages** show the default ("Every 3 months"), the other choices ("In Do you can choose ..."), and a Sources section from the catalogue's `topics` (2 or 3 example links, then "Advice varies by place; check your local ..."). The FAQ structured data uses the same default and why that the page shows. Sources link out from every topic, health included; nothing else on a topic page links off the site.
- **US English** (`lang="en-US"`, `og:locale` `en_US`). Prices: the home page says "Free to download. Stuff You Should Do is always free. Do Unlimited is an optional yearly subscription on Google Play." and points to Google Play for the price; the site never mentions the free limit (Tim, 3 Dec 2026, replacing Spec 17 F.4's "5 free" line); no A$.
- **Pre-ticks** follow Spec 15 and the app's `Picks.preTicked` (one per topic, its lead; only the first 4 lines per area; never `needsDate` or `preTick: false`) with no cap of 5 (Spec 17 E.4).
- **Section F:** "Build my list" is its own section below the search row (and the search form has its own Search button); the step pills are buttons in a `nav` (reached steps go back, `aria-current="step"` on the current one, later steps disabled); "Share" uses the phone's share sheet (`navigator.share` with a title, text and the `/l/` link) or copies the link ("Link copied"). "Copy code" stays.
- The "Coming up" box on the guide was removed: its suggested months depend on the hemisphere and tax year, which the site no longer knows.

QA's tests are in `test/qa-*.test.js` (run by `npm test`) and `test/qa-browser.e2e.js` (`npm run build && node --test test/qa-browser.e2e.js`); see `QA-REPORT.md`.

Privacy by design: the list, areas and "how often" choices live only in the visitor's browser (localStorage). No cookies, analytics, ads or third-party requests; fonts (Inter, Space Grotesk, SIL Open Font Licence) are served from the site. The Content Security Policy in `vercel.json` allows only the site itself.

## Launch prep (3 Dec 2026)

- **Privacy and terms are drafts for Tim to review.** `/privacy/` and `/terms/` are full drafts in plain US English, written from how the site, the app and Do Cloud work today (`cloud/README.md`, `specs/13`, the app code). Each page carries an HTML comment `<!-- DRAFT for Tim to review before launch ... -->`; the visible page has no draft note. Before launch: check each point against the live app, Do Cloud and Vercel, and replace `Last updated: [DATE]` on both pages (`privacyPage` and `termsPage` in `src/pages.js`). After QA's review (`QA-REPORT-LAUNCH-PREP.md`, P1 to P8) the privacy draft says only what the code supports. Nothing is deleted on request by email, because there is no tool for that; data goes automatically after the stated periods, or when you disconnect an assistant. Only Do Cloud's database and functions are in Sydney; sign-in, push and the connect pages use Google's global Firebase services. A revoked-access record is kept for 30 days. Google Cloud keeps request logs with IP addresses. The assistant's own provider handles what it sees. Do Cloud is also used when a purchase starts, and Google Play gets a one-way hash of the anonymous ID. The under-13 line has a comment: it must match the Play Console target audience. The terms' draft comment holds `[Governing law: to be decided by Tim]`, which is not shown on the page.
- **Contact email.** `contactEmail` in `src/config.js` is `evansappstudio@gmail.com`, given by Tim on 3 Dec 2026, and `contactEmailConfirmed` is `true`. It is used on the privacy, terms and suggest pages. Still to do: send a test suggestion from `/suggest/` and check the mailbox receives it.
- **"Last checked".** A topic page shows "Last checked December 3, 2026." only when its catalogue topic has an optional `sourcesChecked` ISO date (`"sourcesChecked": "2026-12-03"`); without one the line is hidden. The build stops on a date that isn't a real `YYYY-MM-DD`. On 3 Dec 2026, 22 of 40 topics got one: those whose every source answered ok in the Source links run. The other 18 have a link that blocks automated checks (see `docs/catalogue/CONTENT-REVIEW-SPEC17.md`). The dates are set in `docs/catalogue/convert_sysd.py` (`SOURCES_CHECKED`).
- **Suggestions go by email.** There is no server. "Email my suggestion" opens the visitor's email app with the suggestion filled in (a `mailto:` link to the contact address, which is also shown as text), and "Copy my suggestion" copies the same text. The link is opened from the script because the CSP's `form-action 'self'` blocks a form that posts to `mailto:`. `?topic=` is used only when it is a known topic id (the page lists them in `data-topics`), so a crafted link can't add text the visitor doesn't see. The fields have limits (1,500 characters for the suggestion), and if the email link would still be longer than 1,800 characters, too long for some email apps, the page doesn't open one; it asks the visitor to copy the suggestion instead.
- **Home page.** Spec 17 F.1 ("Build my list" looks attached to search) applies to the guide page only: the home page has no search box. Its Play button and "Browse Stuff You Should Do" sit in their own row. `test/launch.test.js` checks there is no form or input on it.
- **Caching.** The stylesheet and scripts are copied to `/assets/v/<hash>/` (`src/assets.js`), so a change gives a new URL. `vercel.json` serves `/assets/v/` and `/assets/fonts/` with `public, max-age=31536000, immutable`, and everything else (HTML, `catalogue.json`, `og.png`, the sitemap) with `public, max-age=0, must-revalidate`. The CSP block stays first in `headers` (`scripts/serve.js` reads it from there).
- **Share image.** `assets/og.png` (1200 by 630) is copied to `/og.png`; every page has `og:image` (with width, height and alt) and a `summary_large_image` Twitter card.
- **Sitemap and robots.** `sitemap.xml` lists every page with the renamed topic ids (`tires`, `air-conditioning`, `water-heater`, `renters-insurance`), and `robots.txt` allows everything and points to the sitemap. Both are tested.

QA test changes (noted at the top of `test/qa-site.test.js`): the placeholders test now expects the draft comment on privacy and terms, "Last checked" only with a `sourcesChecked` date, and the suggest page's mailto link; the CSP test accepts scripts from the fingerprinted folder.

## Source links

`npm run check-sources` (`scripts/check-sources.js`) requests every distinct topic `sources[].url` in the catalogue with a browser-like User-Agent: HEAD first, then GET when HEAD fails or answers 403 or 405 (also GET for the page title), following redirects, with a 20 second timeout, 2 tries and at most 4 requests at a time. It writes `source-check.json` (not committed) and, in GitHub Actions, a table in the job summary (result, status, final URL, page title, topics). It exits with an error only for 404, 410 or a DNS failure; 403, 429, timeouts and server errors are reported as "blocked or flaky" (many government sites block automated requests). A page that answers only after a redirect to another site, or to the site's home page, is "moved, check by hand": the run doesn't fail, but the link may be gone. The summary and the JSON (`topicsAllOk`) list the topics whose every source is ok; only those may carry a `sourcesChecked` date.

`.github/workflows/source-links.yml` runs it on a push that touches `web/`, the catalogue or the workflow, on demand (**Run workflow**), and every Monday at 21:17 UTC (Tuesday morning in Sydney). The JSON is kept as the `source-check` artifact. It runs on Node 22, with the actions pinned to commit SHAs (the version is in a comment) and `persist-credentials: false` on checkout. After a run, add topics whose links all came back ok to `SOURCES_CHECKED` in `docs/catalogue/convert_sysd.py` and regenerate the asset.

## Go live checklist (Tim)

Nothing here has been deployed.

1. **Vercel.** **Add New... > Project**, import the `do-app` GitHub repository, set **Root Directory** to `web`. Vercel picks up `web/vercel.json` (framework: none, install `npm ci`, build `npm run build`, output `dist`). The build reads `app/` and `docs/` outside `web/`; if it can't find `sysd.json`, turn on **Settings > General > Root Directory > Include files outside the root directory**.
2. **Check the preview:** the home page, a topic page, `/my-list/`, `/suggest/`, and `/l/082G21BD` and `/l/082G21BD/` (two jobs: the smoke alarms and the GFCI outlets and safety switches). The `/l/<code>` rewrite with `trailingSlash: true` has only been tested with `scripts/serve.js`. In the browser's network panel, check that `/assets/v/...` files come back with `max-age=31536000, immutable` and pages with `max-age=0, must-revalidate`, and that the CSP header is there.
3. **Domain.** **Settings > Domains**: add `do.evansappstudio.co.uk`. At the DNS host for `evansappstudio.co.uk`, add the **CNAME** for `do` that Vercel shows (normally `cname.vercel-dns.com`). Vercel issues the certificate once it sees the record. If the domain changes, change `SITE.origin` in `src/config.js`.
4. **Store badges.** Done (3 Dec 2026). `assets/badges/` holds the official badges, unmodified: Google Play's generic English badge (646 by 250 PNG with its transparent padding, from play.google.com/intl/en_us/badges) and Apple's black US-UK App Store badge (SVG, from tools.applemediaservices.com). `storeBadges()` in `src/pages.js` shows the Play badge as a link to the listing (with the list as referrer on My list and `/l/`), 155 by 60 px, so its visible badge is about as tall as the 40 px App Store badge. The App Store badge is a plain image (not a link), unchanged, next to "Coming soon to iPhone" in muted text. Both are served from the fingerprinted folder and cached for a year. When Do is on the App Store, make that badge a link to the listing and drop the label.
5. **The Play listing URL** once Do is live: `src/config.js` uses `https://play.google.com/store/apps/details?id=com.evansappstudio.doapp`. If the package id changes, change `PLAY_PACKAGE` in `src/lib/listcode.js` too (it is part of the list format).
6. **Privacy and terms.** Review both drafts (see "Launch prep"), decide the governing law for the terms, confirm the under-13 line against the Play Console, set the `Last updated` dates, and remove the draft comments (`DRAFT` and `TERMS_DRAFT` in `src/pages.js`; also update the tests that expect them).
7. **Contact mailbox.** The address is `evansappstudio@gmail.com` (set in `src/config.js`, 3 Dec 2026). Send a test suggestion from `/suggest/` from Android and from a desktop email app.
8. **Sources.** The last Source links run had 0 failed links. 18 topics have a link that blocks automated checks (403 or a bot check), so they show no "Last checked" line. Open those links by hand if you want dates on them.
9. **Share preview.** Paste the live URL into a link preview checker (or a message to yourself) and check that `og.png` shows.
10. **Go-live guard.** `npm run check-golive` must pass before the production deploy. It lists anything still left: a DRAFT comment, a `[DATE]`, the governing law placeholder, or an unconfirmed contact mailbox.
11. Optional: Google Search Console. Add the domain and submit `https://do.evansappstudio.co.uk/sitemap.xml`.

Also open, not blocking launch:

- **US prices**, if Tim wants them shown instead of "see Google Play" (the 2 Dec decision suggests about US$2.99 for the first year, then US$6.99, to confirm). The pricing copy is in `homePage` in `src/pages.js`.
- **Copy to check:** the area page headings and intros in `src/catalogue.js` (only Home's is from the design), the generated short-answer notes, the guide's "Not sure where to start?" box, and the Share text ("N things to remember, for the Do app. Open the link, or type DO-... in Do.").

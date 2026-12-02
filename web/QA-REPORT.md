# Do website: QA report

Independent QA of the Stuff You Should Do website on branch `web/sysd-site`, reviewed at head `fa16120`.

- Run window: 1 Dec 2026, 11:51 pm to 2 Dec 2026, 4:20 am AWST (the run was interrupted once by a usage limit and resumed).
- Environment: Node 22.23.5, Playwright 1.63.0 (global) with its Chromium, launched with no special options. Nothing deployed; no Vercel or DNS settings touched.
- Site source was not changed. QA added `web/test/qa-listcode.test.js`, `web/test/qa-site.test.js`, `web/test/qa-browser.e2e.js` and this report.

## Verdict

**Not ready to ship as is, but close.** The list code is right (checked with an independent reader), privacy and the CSP hold up in a real browser, and axe, 320 px and keyboard checks are clean. Two Medium bugs need fixing before launch: every topic page's breadcrumb links to itself instead of its area page (and the JSON-LD breadcrumb URL ends in `undefined`), and the list builder pre-ticks every topic lead (22 for four areas) instead of Spec 15's "at most 5, preTick only", which also makes the page's own "pre-ticks up to 5" copy false. A third Medium bug: a future-version code says "That code didn't work", which LIST-FORMAT section 7 rules out. Each fix is a line or two.

## Commands and results

| Command (in `web/`) | Result |
| --- | --- |
| `npm ci` | OK, 0 vulnerabilities |
| `npm test` at `fa16120` (before QA tests) | 30 tests, 30 pass |
| `npm run build` | 56 pages (other 4, guide 1, area 8, topic-multi 20, topic-single 20, my-list 1, landing 1, plus 404) from 60 items in 40 topics |
| `npm run check-links` | 1156 internal links, assets, imports and sitemap entries across 56 HTML files; none broken (but see bug 1: empty `href` is not caught) |
| `npm run e2e` | 9 pass, 0 fail |
| `npm test` with QA tests | 53 tests, 48 pass, **5 fail** (all QA tests marking real bugs, listed below) |
| `node --test test/qa-browser.e2e.js` (after a build) | 10 tests, 8 pass, **2 fail** (bugs 2 and 3) |

`qa-browser.e2e.js` is not named `*.test.js`, so `npm test` stays browser-free. Run it with `npm run build && node --test test/qa-browser.e2e.js`.

### Failing tests (each is a real bug; names say "QA: fails until ...")

| Test | File | Bug |
| --- | --- | --- |
| JSON-LD ... breadcrumbs point at real pages | `qa-site.test.js` | 1 |
| the visible breadcrumb on every topic page links to its area page | `qa-site.test.js` | 1 |
| no empty or "undefined" links anywhere | `qa-site.test.js` | 1 |
| a future-version code (good CRC) says it needs a newer Do | `qa-browser.e2e.js` | 2 |
| pre-ticks follow Spec 15 | `qa-browser.e2e.js` | 3 |
| FAQPage questions are shown on the page | `qa-site.test.js` | 4 |
| the 404 page is not given a canonical URL of /404 | `qa-site.test.js` | 6 |

## Bugs

### 1. Medium: topic page breadcrumbs link to the page itself; JSON-LD breadcrumb URL is `...co.ukundefined`

- Where: `web/src/catalogue.js:124` sets `t.area = AREAS.find(...)`, the raw area record, which has no `path` (only `model.areas` entries get one, at line 138). `web/src/pages.js:424` then builds the trail with `area.path` (undefined).
- Effect, on all 40 topic pages: the visible crumb is `<a href="">A home I own</a>` (a link to the current page), and the BreadcrumbList item is `"item":"https://do.evansappstudio.co.ukundefined"`, which Google will flag as an invalid URL. The link checker passes it because an empty `href` resolves to the current page (`web/scripts/check-links.js:39-44`).
- Repro: open `/stuff-you-should-do/flu-vaccine/`, click "My health" in the breadcrumb; you stay on the page. Or `grep -o 'ukundefined' dist/stuff-you-should-do/*/index.html`.
- Fix: in `buildModel`, after `areas` is built, set `t.area = areas.find((a) => a.id === t.category)` (or give `AREAS` entries their path up front). Also make `check-links.js` treat `href=""` and anything containing `undefined` as broken.

### 2. Medium: a future-version list code is reported as a bad code

- Where: `web/assets/js/landing.js:33-36`. `decodeCode` correctly returns `{ ok: false, error: 'version' }`, but the page shows `BAD_CODE_MESSAGE` for every error.
- Spec: LIST-FORMAT section 7, "The website treats a version byte other than 1 (with a valid CRC) as 'needs a newer version of Do', not as a CRC failure."
- Repro: open `/l/` + base32 of `02 00 00 01 <crc>` (the QA test builds it); the page says "That code didn't work".
- Fix: when `r.error === 'version'`, show the list section's "Some items need a newer version of Do" style message (for example "This list needs a newer version of Do.") with the Play and app buttons carrying the raw code, rather than the error form.

### 3. Medium: the list builder pre-ticks every topic lead, not at most 5 with `preTick`

- Where: `web/assets/js/mylist.js:58-73` (`pretick`). It ticks the first visible, non-`needsDate` lead of every topic in each new area. It ignores the catalogue's `preTick` field (19 items are `preTick: false`, low confidence) and has no cap.
- Spec: Spec 15 line 32 and AT-7, and the app's `Picks.preTicked` (`app/.../catalogue/Picks.kt:145-163`): at most one per topic, leads of the first 4 lines per area, never `needsDate` or `preTick: false`, never more than 5. The send box and the design both say "so it pre-ticks up to 5".
- Repro (Perth): `/my-list/`, pick Home, Car, Kids and Health, "Show my suggestions": 22 boxes are ticked, including `home-hot-water-check`, `home-dryer-vent-clean`, `kids-school-forms`, `kids-car-seat-check`, `kids-health-check`, `kids-clothes-shoes-sizes`, `health-skin-check` and `health-eye-test`, all `preTick: false`.
- Impact: the shared code carries 22 items; the app's confirm screen re-applies its own rule, so nothing is added without confirming, but the website contradicts its own copy and the spec, and pushes low-confidence jobs.
- Fix: send `preTick` in `clientCatalogue` (`web/src/build.js:51-58`), filter leads on `item.preTick && !item.needsDate`, take only the first 4 lines per area, order with the same picks order, and stop at 5 total across all fresh areas.

### 4. Low: FAQPage on multi-job topic pages uses questions that are not on the page

- Where: `web/src/pages.js:409-419` (`faqLd`), used for every topic page (line 505).
- On the 20 multi-job pages the visible page has the topic heading and job titles, not the questions ("How often should you test your smoke alarms?"). Google's FAQ guidelines require the questions and answers to be visible. Single-job pages are fine (h1 is the question, the answer and why are shown). Some generated questions also read oddly ("How often should you check your air pressure in each wheel?", "... check your tread and rotate the wheels?").
- Fix: either show each job's question as its card heading (or a visually small line) on multi-job pages, or use FAQPage only on single-job pages. HowTo is correctly not used.

### 5. Low: multi-job topic `<title>` is very long and differs from the design

- Where: `web/src/pages.js:461`. The title joins every job's question: `rental-repairs` is 138 characters ("How often should you report leaks, roof or gutter problems to your agent or landlord and send your repairs list to your agent or landlord?"); six titles are over 90. The design (`docs/web/Topic.dc.html`) uses "Smoke alarms: what to do and how often | Do", which matches the h1.
- Fix: use the h1 text (`<topic>: what to do and how often`) as the title on multi-job pages. Meta descriptions run to 223 characters (`clip` default 220, `pages.js:21`); 155 to 160 would show in full.

### 6. Low: the 404 page has `<link rel="canonical" href=".../404">`

- Where: `web/src/pages.js:714` via `layout()`. `/404` is not a real URL (Vercel serves `404.html` at whatever path was missed). It is noindexed, so the harm is small.
- Fix: let `layout` skip the canonical (and `og:url`) when `noindex` and the path is `/404`.

### 7. Low: local source notes show for every region, including "(starter notes)"

- Where: `web/src/pages.js:386-387`. The Sources list shows every region's editorial note (for example "WA Building and Energy, ... (starter notes)") to every visitor. The design says "[Links: local regulators, shown with each place's rules]". Placeholders are bracketed, so this is a content tidy-up for when real sources go in: show a region's source with that region's rule, and drop "(starter notes)".

### Info (no change needed now)

- `Permissions-Policy` includes `interest-cohort=()`, which Chrome no longer recognises; harmless, can be dropped.
- `robots.txt` disallows `/l/`, so crawlers never see the `noindex` header on those pages; a linked `/l/` URL could appear URL-only in results. Allowing `/l/` and relying on `noindex` is the stricter choice. Low priority either way.
- No `og:image` (already noted in the README).
- No dark mode: in a dark-scheme browser the site stays light and passes contrast; fine. Consider `<meta name="color-scheme" content="light">` so Chrome's auto-dark on Android doesn't repaint it.
- Non-canonical codes (non-zero padding bits in the last character) decode; LIST-FORMAT doesn't forbid it and the CRC still guards the bytes.

## What was checked and passed

### List code (LIST-FORMAT version 1)

- `qa-listcode.test.js` has its own reader written from the spec: table-driven CRC-8 (poly 0x07, check value `f4` for `123456789`), bit-string Crockford base32, the typed-form cleaning (case, spaces, dashes, `DO`, I/L to 1, O to 0) and the bitmap. It parses the section 7 table out of `LIST-FORMAT.md` itself and checks bytes, code and raw code for (a) to (d) against the site encoder and the QA reader; the wrong-CRC example; all five typed forms; 500 random lists round-tripping encoder to QA reader with trailing zero bytes dropped; the version byte; refusal of `U` and punctuation.
- Play, app and web links match section 4 and the (b) examples exactly (`referrer=sysd%3D0410A1CT`, `do://import?list=0410A1CT`). (Codes as at review time; the 2 Dec format revision changed every code, see Re-test 2.)
- `/l/<code>` in the browser: good code, trailing slash, `DO-` form, typed with O/L substitutions and `?c=` all show the two (b) jobs and the right links; bad CRC, `HELLO`, too short and `U` show "That code didn't work; check it and try again."; the retired-only (d) shows an empty list with no "newer" note; an unknown ordinal shows the note and the known job; an unknown region index reads as none. Future version: bug 2.

### Content

- Every catalogue item has exactly one add button, on `/stuff-you-should-do/<its topic>/`, and on no other topic page.
- Each area page lists exactly the items whose `areas` include it, each topic once (for example Smoke alarms shows on Rental with only the test job).
- Every sentence of every `why` appears on its topic page, so safety lines ("call a licensed electrician", "don't go up alone and keep clear of power lines") are all shown, under "Doing it safely".
- Health topics: no outbound, `mailto:` or `do:` links; every one shows "ask your doctor or health professional", and each health `why` names a doctor, dentist, optometrist, pharmacist or nurse.
- Where you live (safety switches): Perth gives Western Australia, every 3 months plus the Australian sentence; Sydney gives Australia (state not chosen), as the app's resolver does; Melbourne gives Victoria with the Australian rule; London, New York (en-US) and Auckland give UK, US and NZ with the shared wording and "We don't have local rules for ... yet", with no Australian words; Tokyo gives "where you are". Choosing NSW gives every 6 months plus the NSW sentence. The energy plan says it isn't suggested in WA; tax says Australia only.
- No em or en dashes in pages, scripts, CSS or the catalogue. No Australian-only words in shared text (the existing test covers guide, list, suggest and terms pages; I spot-checked topic pages too). Counts on the guide come from data.
- Placeholders are visibly marked: privacy and terms ("Placeholder for Tim to complete"), Sources ("[Link to add ...]", "Last checked [DATE]"), the Play badge (`data-placeholder="google-play-badge"`, "badge goes here"), and the suggest form ("Not switched on yet ... nothing you type leaves your browser"; the done screen says "Not sent yet").

### Security and privacy

- In Chromium, across 29 page loads (every area page, ten topic pages, home, guide and search, my list and the send step, landing good and bad, suggest, privacy, terms, 404) there were no requests to any other host, no CSP violations and no script errors, with `scripts/serve.js` sending `vercel.json`'s headers.
- After the list flow: no cookies, nothing in sessionStorage, only `do.list.v1` in localStorage. No analytics, beacons or third-party scripts in any browser script.
- CSP: `default-src`, `script-src`, `style-src`, `font-src`, `connect-src` are `'self'`; `object-src` and `frame-ancestors` `'none'`. Every page uses only `/assets/js/*.js` module scripts plus `application/json` and `application/ld+json` data blocks (not blocked by `script-src`); no `<style>`, no `style=""` attributes and no inline handlers (all would be blocked); CSS `url()`s are same-origin; fonts load from `/assets/fonts/`. The only outbound link host is `play.google.com`.

### SEO

- Titles and descriptions are present and unique on every page; canonical and `og:url` are the page's own `https://do.evansappstudio.co.uk/...` URL with a trailing slash; `og:title` matches the title.
- `sitemap.xml` has exactly the indexable pages (54: home, guide, 8 areas, 40 topics, my list, suggest, privacy, terms), all with trailing slashes; `/l/` and 404 are noindexed and left out. `robots.txt` points at the sitemap.
- JSON-LD parses on every page: WebSite with SearchAction (the guide does read `?q=`), CollectionPage, ItemList on area pages, BreadcrumbList (broken URL, bug 1), FAQPage (bug 4).

### Accessibility

- axe-core (WCAG 2.0 and 2.1 A and AA) at 375 and 1280 px on all 8 area pages (with every "+N more" opened), 10 topic pages (single, multi, health, Australia-only) and the 11 other pages: no violations.
- No horizontal scroll at 320 px on any of those pages, nor on the send step with four areas picked.
- Keyboard only: tab to "A home I own", Space toggles it (`aria-pressed`), Enter on "Show my suggestions" moves focus to the step heading, Space ticks a box, Enter on "See my list" moves focus to "Your list", the code is shown, and the buttons are reachable. Focus rings are visible (3 px outline) on buttons and checkboxes.
- Reduced motion: the only motion is smooth scrolling, gated on `prefers-reduced-motion: no-preference`; with "reduce" it is `auto` and there are no animations.
- Colour: the palette matches the designs; contrast passes in light and in a dark-scheme browser (the site stays light).

## Differences from the designs (`docs/web/*.dc.html`)

| Design | Built site | Justified? |
| --- | --- | --- |
| Item: "How to do it" numbered steps | "Doing it safely" from the safety sentences of `why` | Yes: the catalogue has no step data. Add steps later if a `steps` field arrives. |
| Item: hand-written short-answer note ("Most electrical safety guidance says ...") | Generated note ("Counted from the last time you did it. Rules can differ where you live.") | Yes, data-driven; Tim to check copy. |
| Topic: `<title>` "Smoke alarms: what to do and how often" | Long joined question (bug 5) | No. |
| Topic: short answer "Test them every month" | "Test the smoke alarms every month" | Yes, generated from titles. |
| Topic: related cards show topic names ("Safety switches", "Clothes dryer") | Single-job topics show the job title ("Book a termite inspection"); picks come from `related` ids | Acceptable; slight inconsistency between card styles. |
| Item: breadcrumb "Safety switches (RCDs)" | "Safety switches" (catalogue topic name) | Yes. |
| Guide footer "Check your state's rules" | "Check the rules where you live" | Yes: no Australian-only words in shared text. |
| Guide: fixed "Summer is coming" box | "Coming up in <month>" from `suggestedMonth`, by region | Yes, data-driven; Tim to check copy. |
| List builder: region list of 6 | Full list (8 states, Australia, UK, US, NZ, Canada, Ireland, somewhere else) | Yes, matches LIST-FORMAT. |
| List builder: "pre-ticks up to 5" | Pre-ticks every lead (bug 3) | No. |
| List builder send step: Play, app link, code | Adds Copy code, share link with Copy link, and Clear my list | Yes, helpful additions. |
| Suggest done: "Thanks. We'll check it." | "Not sent yet ... nothing left your browser" | Yes: honest while there is no backend. |
| Main: "(Google's artwork goes here)" | "(Google's badge goes here)" | Yes, trivial. |
| Category and Item: header without "How Do works" | Same header everywhere, including "How Do works" | Yes, consistent navigation. |
| Area pages other than Home | Headings and intros written to Home's pattern | Yes; flagged in the README for Tim. |

## Vercel `/l/<code>` (reasoned, not tested on Vercel)

`trailingSlash: true` makes Vercel answer `/l/0410A18N` with a 308 to `/l/0410A18N/` (query string kept), because the path has no file extension; list codes never contain a dot. Vercel checks the filesystem before rewrites, so `/l/` itself serves `dist/l/index.html`, and `/l/0410A18N/` (no such file) falls through to the rewrite `/l/:code/` to `/l/index.html`. The second rewrite, `/l/:code`, covers the case where the redirect doesn't apply. The page reads the code from `location.pathname`, which is the original URL, not the rewrite target. The `X-Robots-Tag: noindex` header on `/l/(.*)` and the security headers on `/(.*)` both apply to rewritten responses. Unknown paths get `dist/404.html`, which Vercel serves automatically for static output. Confidence: high that both `/l/<code>` and `/l/<code>/` work (one redirect for the first), medium-high that there are no surprises with the header ordering. `scripts/serve.js` mimics this and the browser checks pass on it.

## Deploy-time checks (after Tim's first preview deploy)

1. `curl -sI https://<preview>/l/0410A18N` gives a 308 to `/l/0410A18N/`; that URL gives 200, shows the two (b) jobs and the code `DO-0410-A18N`, and has `X-Robots-Tag: noindex`.
2. `https://<preview>/l/0410A18P/` shows "That code didn't work"; `https://<preview>/nope/` gives the 404 page with status 404; `https://<preview>/l/0410A18N0/` (an appended `0`) is refused.
3. Response headers on `/` include the CSP from `vercel.json`; DevTools console on a topic page and on `/my-list/` shows no CSP errors; Network shows no requests to other hosts.
4. The build log shows it found `app/src/main/assets/catalogue/sysd.json` (Root Directory `web`, files outside the root included).
5. `https://<preview>/sitemap.xml` and `/robots.txt` load; once on the real domain, the sitemap URLs resolve with 200 and no redirect.
6. Run the Rich Results Test on a single-job topic page and a multi-job one after fixes 1 and 4.
7. On an Android phone with Do installed, tap "Already have Do? Open it" on `/l/0410A18N/` (do:// link), and test the Play link's referrer with a test install once the listing is live.

## Re-test after the fixes (29d51ea)

Run window: 2 Dec 2026, about 4:40 to 5:10 am AWST, on `29d51ea` (the builder's fixes on top of QA's `2c22397`). Same environment as above.

### QA tests not weakened

`git diff 2c22397 29d51ea -- web/test/qa-*` is empty: the builder didn't touch any QA test. The builder's own changes to `test/pages.test.js` and `scripts/e2e.js` tighten checks: description length is now at most 160, breadcrumbs are checked, empty and undefined links are refused, robots doesn't disallow `/l/`, and e2e pre-ticks must be between 1 and 5 (it was at least 5).

### Commands

| Command (in `web/`) | Result |
| --- | --- |
| `npm run build` | 56 pages from 60 items in 40 topics (unchanged) |
| `npm test` | 53 tests, **53 pass**, 0 fail (the 5 QA tests that failed now pass) |
| `npm run check-links` | 1156 links, none broken; empty and `undefined` hrefs are now counted as broken (proved by the builder's injected-link test) |
| `npm run e2e` | 9 pass, 0 fail |
| `node --test test/qa-browser.e2e.js` | 12 tests, 11 pass, **1 fail** (new bug 8, below). The 2 QA tests that failed before now pass. |

### Per finding

| # | Finding | Result | How checked, beyond the tests |
| --- | --- | --- | --- |
| 1 | Topic breadcrumbs and BreadcrumbList URL | **PASS** | `t.area` now comes from `model.areas` (`src/catalogue.js:143`). Every topic page's crumb is `/stuff-you-should-do/<area>/`, `grep ukundefined dist` finds nothing, and the link checker now rejects `href=""`. |
| 2 | Future-version code | **PASS** | `/l/<version 2 code>` shows "This list needs a newer version of Do", with Play and app links carrying the code and the code shown. "Change this list" is hidden. The bad-code message is not shown. |
| 3 | Pre-ticks | **PASS** for the Spec 15 rule; see new bug 8 | New QA test: a line-by-line JavaScript port of the app's `Picks.preTicked` (`Picks.kt` lines 145 to 163, with `topicGroups`, `displayArea`, `displayOrder` and `ordered`; free user, nothing active, cap 5). It is compared with the site's ticks for 15 area sets (each area alone, six pairs and fours, all eight) in AU-WA, AU-NSW, AU, GB and none: identical in all 75 cases. The site caps at 5 minus what is already on the list, standing in for the app's free slots. Send box copy now reads "so we pre-tick up to 5". |
| 4 | FAQ questions visible | **PASS** | Each job card on multi-job pages shows its question in a small line above the job title, matching the FAQPage `name` exactly. The questions now read well ("check the air pressure in each wheel", "check the tread and rotate the wheels"). axe is clean, and the 375 px screenshot looks right. Single-job pages are unchanged. |
| 5 | Long multi-job titles, long descriptions | **PASS** | Multi-job titles are "<Topic>: what to do and how often" (as the design), all unique. Descriptions are at most 160 characters. |
| 6 | 404 canonical | **PASS** | `404.html` has no canonical and no `og:url`, and is still noindexed. |
| 7 | Source notes shown everywhere | **PASS** | The Sources list now shows only the visitor's region's notes, filled in the browser (inside the local markers). Internal notes ("starter notes", "v1 why", "Spec 15", "Tim, 28 Nov") become "[Sources to be added for <place>]". Only `home-roof-check`'s AU note is shown as written, and it is a real citation. Outside Australia the list stays hidden. Health pages still have no links. `starter notes` appears in no built page. |
| Info | `interest-cohort` | **PASS** | Removed from `Permissions-Policy`. |
| Info | `robots.txt` blocking `/l/` | **PASS** | `/l/` is no longer disallowed, so the `noindex` meta tag and `X-Robots-Tag` header are seen. |
| Info | `og:image`, `color-scheme` meta, non-canonical padding bits | Not changed | Still info only. |

### New bug found by the re-test

#### 8. Low to Medium: an unticked suggestion comes back ticked when another area is added

- Where: `web/assets/js/mylist.js`. `pretick` now passes all of `list.areas` to `preTicked`, not just the fresh ones, and excludes only what is still on the list. A job the visitor unticked is no longer on the list, so it is pre-ticked again.
- Repro (Perth): `/my-list/`, pick "A home I own", "Show my suggestions". Untick "Test the smoke alarms", press Back, also pick "A car", "Show my suggestions": "Test the smoke alarms" is ticked again. Before `29d51ea` only the fresh areas were pre-ticked, so this is new.
- Spec: the app pre-ticks once, on the first-run screen. Re-ticking something the person just unticked goes against "nothing is added until the person confirms" in spirit, and is annoying.
- Test: `qa-browser.e2e.js`, "a job the visitor unticked is not ticked again when they add another area. QA: fails until ...".
- Fix: when areas were already seen, pre-tick only leads whose display area is a fresh area. Or keep the full-areas rule (it matches the app's line ranking) but drop ids in an "unticked" set kept in the list record. Keep the cap counting the list.

### Anything else the fixes broke

Nothing else found:
- The CSP and network checks still show no other hosts and no violations; the source lines are built with `textContent`.
- axe at 375 and 1280, 320 px, keyboard and reduced-motion checks all still pass.
- Section 7 codes and links are unchanged.
- Shared text still has no Australian-only words, no dashes and no hard-coded counts.

One small note: the per-region source line uses the first rule with a source (state, then country). On a page where a state rule sets one field and the country rule another, only the state's source would show. No catalogue item does that today.

### Verdict after re-test

**Ready to ship once bug 8 is fixed** (or ready now if Tim accepts it as a known Low issue; it only affects someone who unticks and then adds another area, and the app's confirm screen still guards what gets added). All seven original findings are really fixed, not just passing tests. Deploy-time checks above still apply; Vercel itself was NOT RUN (no deploy allowed).

## Re-test 2 (03674ba): bug 8 fix and the list format revision

Run window: 2 Dec 2026, about 5:15 to 6:00 am AWST, on `03674ba`. `ec14128` fixes bug 8. `03674ba` revises LIST-FORMAT version 1 in place, after Spec 16 QA found that appended `0`/`00` still validated. The changes: the CRC now covers a leading length byte; payloads are at most 64 bytes (103 characters); only canonical codes are accepted; all Unicode whitespace is ignored. Same environment as above.

### Commands

| Command (in `web/`) | Result |
| --- | --- |
| `npm run build` | 56 pages from 60 items in 40 topics (unchanged) |
| `npm test` | 64 tests, **64 pass**, 0 fail (includes 7 new QA tests on the revised format) |
| `npm run check-links` | 1156 links, none broken |
| `npm run e2e` | 10 pass, 0 fail |
| `node --test test/qa-browser.e2e.js` | 15 tests, **15 pass**, 0 fail (includes 3 new tests) |

### The builder's edits to the QA tests

I diffed `qa-listcode.test.js` and `qa-browser.e2e.js` against `ce69741`. Each has a revision note at the top. The edits:
- moved my reader's CRC to the length-byte framing (`qaListCrc`);
- replaced the CRC check values and every pinned code with the recomputed ones;
- switched `crc8` to `listCrc` where the browser tests build codes by hand.

No assertion was removed or loosened, with one exception. The old typed form `DO-O41O-AICT` tested O to 0 and I to 1 in one string; its replacement `DO-O41O-A18N` has no `I`, so the I-to-1 case was lost. **I restored it** (`DO-0410-AI8N`). I also brought my independent reader up to the revised section 3: Unicode whitespace, the 103-character limit, canonical leftover bits and the 4 to 64 byte bounds. The reader is still written from the spec, not from `listcode.js`.

### Results

| Item | Result | How checked |
| --- | --- | --- |
| Bug 8: unticked suggestions come back | **PASS** | `pretick` now ticks only lines under fresh areas and never an id in the new `unticked` list (kept in localStorage). New browser sequences: untick two, remove home, add car, re-add home (neither comes back, at most 5 ticked); re-tick one by hand, then add pets (it stays ticked); Clear my list, then pick home (the original pre-ticks return); remove a job on a topic page (it stays unticked in the builder); open a shared list containing it and choose "Change this list" (it is back on the list and no longer marked unticked). The app-rule comparison (75 cases) still matches exactly. |
| LIST-FORMAT self-consistency | **PASS** | My reader recomputes, straight from the document: every section 7 row (bytes, code and raw); the stated CRC inputs; the check value `d5` (plain CRC-8 of `09` then `123456789`; plain `f4` still holds); every "Must fail" row, failing for its stated reason in both readers (`crc` or `noncanonical`); the 103-character longest code (ordinal 479 in GB, 64 bytes ending `80 56`); one more character refused as too long; ordinal 480 refused by the encoder; the (b) links; and all seven typed forms, including byte order mark, no-break space and ideographic space. |
| `listcode.js` matches the spec | **PASS** | The site's reader checks in the spec's order: length, characters, canonical form, byte count, CRC, version. Both readers agree on 500 random round trips and on every case above. Old codes (`0410A1CT` and the rest) no longer read, as the Revisions note says. No old code remains in `src`, `assets`, `scripts`, the README, `dist` or LIST-FORMAT outside its Revisions note. |
| Appended zeros | **PASS** | 5000 random lists with `0`, `00`, `000`, `0000` or `00000000` appended: none reads, in either reader. In the browser, `/l/<all 60 jobs>0` is refused. |
| Appended characters in general | **Mostly**; see note 9 | No single extra character ever reads: 96,000 tried, and it is structural, because 5 extra bits either leave 5 or more spare bits or must pass the CRC as a new byte. Two extra characters can, by chance: 39 of 307,200 random two-character tails read as a different list (about 1 in 8,000). For example (b) + `54` = `0410A18N54` reads as ordinals 0, 2, 8, 10 and 12. |
| Length cap and canonical rule | **PASS** | Every code from 2000 random lists is at most 103 characters and canonical; flipping any spare bit in the last character is refused as `noncanonical` by both readers. The site's code for all 60 jobs is within 103 characters and reads back in full on `/l/`. |
| Everything else | **PASS** | Region panel by time zone, network and CSP (no other hosts, no violations), all `/l/` cases with the new codes, future version, Spec 15 pre-ticks, axe at 375 and 1280, 320 px, keyboard, reduced motion: all as before. |

### Notes from this re-test

**9. Low (inherent, document it): an 8-bit check can't make tails impossible.** The revision does what it says: zeros, the realistic accident, never validate now, and one stray character never does. The coordinator's wording "appending characters to any valid code never yields a list" is not true for two or more arbitrary characters. About 1 in 8,000 two-character tails, and about 1 in 256 of the canonical longer ones, pass the CRC and read as a different list. Nothing in LIST-FORMAT claims otherwise, so this is not a spec bug. The suggested Revisions sentence: "CRC-8 still lets about 1 in 256 corrupted codes through; the app's confirm screen is the final check." If that rate isn't acceptable, a CRC-16 would need another format change, and now (before launch) is the cheap time. Pinned in `qa-listcode.test.js` ("two extra characters rarely can"), so a regression in the rate shows.

**Info: which "whitespace".** `normaliseCode` also drops U+200B (zero width space), which is not Unicode whitespace, and it doesn't drop U+180E (Mongolian vowel separator). Both are harmless. But the app (Spec 16) must match the website on what it ignores, so LIST-FORMAT should name the exact set (for example "Unicode White_Space, plus U+200B and U+FEFF").

**Info: the encoder now throws past 64 bytes.** That needs ordinal 480 or more, against 61 today. If the catalogue ever gets that big, `mylist.js` `renderSend` would throw rather than explain; a future concern only.

**Info: the app doesn't implement the format yet on this branch.** Spec 16 must build to the revised version; the old codes in any app-side drafts are now invalid.

**Deploy-time checks.** The list above is updated to the new codes (`0410A18N`, `0410A18P`, and an appended-`0` case).

### Verdict after re-test 2

**Ready to deploy** (preview first, with the deploy-time checks above). Bug 8 and all earlier findings are fixed. The revised list format is self-consistent, the site implements it exactly, and both are checked against an independent reader. Open items are a Low documentation point (note 9) and info notes; none blocks launch. NOT RUN: anything on Vercel itself, and the app side of the format (not built yet).

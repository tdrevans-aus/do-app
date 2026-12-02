# Do website, Spec 17: QA report

Independent QA of the website part of Spec 17 (no location, choose how often, US first) on `web/spec-17` at `0b4658f`. That branch is based on `do/spec-17-no-location` at `84fc4c6`. QA's tests and this report are on `qa/spec-17-web`.

- Run window: 3 Dec 2026, about 2:50 to 3:50 am AWST.
- Environment: Node 22.23.5, Python 3, Playwright 1.63.0 (global) with its Chromium, launched with no special options. Nothing was deployed, no PR was opened and no Vercel or DNS settings were touched. Site source was not changed.
- Read for this review: Spec 17 sections C, D, E and F; `docs/decisions/2026-12-02-no-location-choose-frequency-us-first.md`; `docs/web/LIST-FORMAT.md` (version 2); `docs/catalogue/frequencies.json`, `listcode_v2.py` and `test_listcode_v2.py`; the catalogue (schema 3).

## Verdict

**Ready to deploy (preview first), with one Low bug to fix when convenient.** Everything checked:

- The version 2 list code matches LIST-FORMAT and the Python reference exactly: 3,000 encodes and 20,000-plus decodes agree, including damaged and Unicode input.
- Choices persist, encode to the section 7 bytes and show on `/l/`.
- Share works with and without the Web Share API.
- The step pills are accessible.
- There is no region text or code left, and the free limit appears only in the pricing line.
- Source links are clean https links.
- CSP, third-party requests, axe, 320 px, keyboard and reduced motion all still hold.

The one bug: a job's "how often" choice is lost if the visitor unticks the job and ticks it again (bug S17-1, Low).

## Commands and results

| Command | Result |
| --- | --- |
| `npm ci` (in `web/`) | OK, 0 vulnerabilities |
| `npm test` at `0b4658f` (before QA's additions) | 82 tests, 82 pass |
| `npm test` with QA's additions | 91 tests, **91 pass** |
| `npm run build` | 56 pages from 60 items in 40 topics |
| `npm run check-links` | 1154 internal links, assets, imports and sitemap entries; none broken |
| `npm run e2e` | 17 pass, 0 fail |
| `python3 -I docs/catalogue/test_listcode_v2.py` | 15 tests, OK |
| `node --test test/qa-browser.e2e.js` (after a build) | 24 tests, 23 pass, **1 fail** (bug S17-1, on purpose) |
| App side (`do/spec-17-app`, `Picks.preTicked` without the cap) | **NOT RUN**: the branch isn't on the remote yet |

## The builder's edits to QA's tests

Each edited file has a note at the top saying what changed. I diffed each against QA's last version (`5988155`, merged into this branch).

| File and edit | Judgement |
| --- | --- |
| `qa-site.test.js`: the two "no outbound links" checks (health pages, and the CSP host check) now leave out the Sources section, which must load nothing (`src`). | **Legitimate.** Spec 17 A.3 gives every topic 2 or 3 example links, and the content review table includes health topics (dentist, kids' teeth and others). The old "health has no links" rule came from Spec 15, where the concern was sponsored item links (`link` is still null on every item). The exclusion covers that one section only. QA added a stricter replacement (below): every source link is https, has no query string or tracking, carries `rel="noopener noreferrer"`, matches the catalogue in order, and health topics link only to `.gov`, `.nhs.uk` or `.org` bodies. |
| `qa-site.test.js`: the dash check reads `assets/js/share.js` instead of the removed `regions.js`. | Legitimate. |
| `qa-browser.e2e.js`: the two region tests rewritten as "no time zone brings back a region picker" and "no job is hidden by place". | **Legitimate.** Spec 17 D.1 and D.5 remove what they tested. The new versions check six time zones for no `select`, the same default, and no region words. |
| `qa-browser.e2e.js`: the cap of 5 dropped from the pre-tick checks and from QA's port of `Picks.preTicked`; the port's region filter dropped. | **Legitimate** under Spec 17 E.4 ("no limit of 5") and with regions gone. The port keeps the rest of Spec 15's rule: leads only, the first 4 lines per area, `preTick` only, never `needsDate`. It still matches the site for all 15 area sets. When `do/spec-17-app` is pushed, check that its `Picks.preTicked` keeps the 4-lines-per-area rule; if it drops that too, the website must follow. |
| `qa-browser.e2e.js`: "at most 5 pre-ticked" became "at least one pre-ticked". | Legitimate, for the same reason. The `preTick` and `needsDate` checks are unchanged. |
| `qa-browser.e2e.js` and `qa-listcode.test.js`: new codes, version 3 as the future version, version 1 refused as `old`, 154 characters, 96 bytes. | **Legitimate, and in places stronger.** The must-fail test now compares the exact error name from the spec table in both readers. QA's reader gained the version 2 structure rules (bitmap length, pairs, sorted, on the list). The I-to-1 typed form QA restored last time is kept (`082G2IBD`), and `DO_082G_21BD` and U+200B were added as the spec now lists them. |

No edit weakened a check beyond what Spec 17 itself removed.

## What QA added

Every test name says "QA Spec 17".

`web/test/qa-listcode.test.js`:
- **Parity with the Python reference.** 3,000 random lists are encoded by both (up to ordinal 479, choices including indexes 12 to 127), with no differences. 22,000-plus codes are decoded by both and give the same result or error name for every one. The codes include valid ones, single-character changes, two-character tails, truncations, and inserted separators or look-alikes (U+0085, U+180E, U+200C, U+2060, dotless i, long s, eszett, the fi ligature, DŽ, U+001C). The test runs `docs/catalogue/listcode_v2.py` with `python3 -I`, and skips if Python is missing.
- **Encoder refusals.** Ordinal 480; indexes 128, -1, 1.5 and "4"; a choice for an item not on the list; 17 choices with the full bitmap (16 fit, at exactly 154 characters). Also: choices come out sorted; indexes 0 and 127 travel; and with today's 60 items, 42 choices fit and 43 are refused, as section 2 says.
- **`frequencies.json`.** It is the section 1 table, indexes 0 to 11 without gaps, running from most to least often. Every item has 3 to 5 choices, all in the table and running from most to least often, with the default among them. Each item's `interval` matches its `every`.

`web/test/qa-site.test.js`:
- **Sources.** Checked as above: present on every topic, 2 or 3 links, clean https, the right `rel`, and the "Advice varies by place; check your local ..." line. Health topics link only to public or professional bodies.
- **Defaults and FAQ.** Every topic page shows each job's default label, and every FAQPage question and the first sentence of its answer are visible on the page.
- **No region anywhere.** No region text or markers in any page, no region or time-zone code in any browser script, and no `localRules`, `rulesVary`, `regions` or `hiddenIn` on any catalogue item.
- **Free limit.** Mentioned only in the home pricing line, and no A$.
- **US English.** No tyre, colour, rego, licence, organise, centre, favour, metre, cheque, kerb, aluminium, petrol, ute, GP, Medicare or superannuation in visible text or in catalogue titles, whys and notes. Ids such as `car-tyre-pressure` are stable ordinal keys and are rightly unchanged.

`web/test/qa-browser.e2e.js`:
- **Choices.** Choosing "every 3 months" for the smoke alarm test on a list of (b) gives exactly section 7 (c), `DO-082G-2180-0JWG`; the default gives (b) again and clears the stored choice. The choice survives a reload. The note ("Most fire services say ...") shows for a less-often choice and not for the default. `/l/` shows "every 3 months".
- **`/l/` fallbacks.** A choice the item doesn't offer (`week`), an index the table doesn't have (12 and 127), and a retired item with a choice all fall back to the default quietly, with no "newer" note.
- **Bad stored choices.** A stored choice that isn't one of the job's choices (or isn't a key at all) is ignored and not sent.
- **Too long.** A list too long for one code says so and shows no code, Share button or links.
- **Share with Web Share.** `navigator.share` gets the title, text (with the code) and `https://do.evansappstudio.co.uk/l/082G21BD`. Cancelling the share sheet copies nothing. A `NotAllowedError` falls back to copying, with "Link copied". The icon is inline SVG marked `aria-hidden`, and the button's name is "Share".
- **Share without Web Share.** With `share` and `canShare` removed and a real clipboard, Share copies the exact `/l/` link on My list and on `/l/`, and "Copy code" copies `DO-...`.
- **Step pills.** Three `<button>`s in a labelled `nav`. Steps not reached yet are disabled, and `aria-current="step"` sits on the current one. Enter on pill 1 and Space on pill 3 go to that step and focus its heading. Browser Back still works.
- **Accessibility and layout.** axe (WCAG 2.1 A and AA) finds nothing on all three My list steps (with choices and a note showing) at 375 and 1280. Nothing scrolls sideways at 320 px, on those steps or on `/l/` with choices.

## Results by check

| # | Check | Result |
| --- | --- | --- |
| 1 | Version 2 codec vs LIST-FORMAT and `listcode_v2.py` | **PASS.** The section 7 examples (a) to (e), CRC inputs, choice words, longest code (154 characters, 96 bytes), every must-fail row (with the right error), version 1 codes refused as bad, version 3 as "needs a newer Do", typed forms, ignored characters (the exact list, including U+200B) and links all match. |
| 2 | Choices persist, encode, decode | **PASS**, except bug S17-1. |
| 3 | Share with and without Web Share | **PASS.** |
| 4 | Step pills accessible | **PASS.** Native buttons, disabled until reached, `aria-current="step"`, keyboard focus moves to the step heading. |
| 5 | No region or limit text | **PASS.** Remaining "where you live" and "local rules" wording is catalogue content Spec 17 asks for ("if termites are a risk where you live"). "Perth, Western Australia" in the home footer is the studio's address, not a region feature. |
| 6 | Source links well formed and safe | **PASS.** All 123 links (115 distinct) on the 40 topic pages are https with no query string or fragment, from government, public health or professional bodies, US first on every topic. They carry `rel="noopener noreferrer"` and open in the same tab (no `target`, which is fine; `noopener` then has no effect but does no harm). |
| 7 | Earlier checks | **PASS.** No third-party requests and no CSP violations on every page type (fonts are the site's own); only `do.list.v1` in localStorage, no cookies. axe on all area pages, 10 topic pages and the other pages at 375 and 1280; no sideways scroll at 320 px; keyboard list flow with visible focus; reduced motion; dark-scheme contrast. Unticks are still remembered (bug 8 from the last round). |
| F.1 | Build my list apart from search | **PASS.** The button is on the guide page, which is where search and the button both appear; the home page has no search box. It now sits in its own amber "Not sure where to start?" box below the search row, in a different style. Checked in the 375 px screenshot and the builder's DOM test. |

## Bugs

### S17-1. Low: a "how often" choice is lost when a job is unticked and ticked again

- Where: `web/assets/js/store.js`, `saveList` (`choices` filtered to `items`, around line 51). `removeItems` saves the list without the job, which drops its choice. Ticking it again brings it back at the default.
- Repro: on My list with the smoke alarm test, choose "Every 6 months". Go back to "Your suggestions", untick the smoke alarm test and tick it again. On "Send to Do" it shows "Every month (suggested)".
- Spec: D.3 says "choices are kept in the stored list". A misclick costs the visitor their choice without saying so. It is not shown wrongly anywhere: the code always matches what is shown.
- Test: `qa-browser.e2e.js`, "a choice survives taking the job off and putting it back. QA: fails until unticking keeps the job's choice ...".
- Fix: keep `choices` for jobs that are off the list (they are already excluded from the code by `codeChoices`, which only looks at listed ids). Or keep them alongside `unticked`, and clear them on "Clear my list".

### Info

- The pre-tick rule keeps "only the first 4 lines per area". That matches the current app and Spec 15, and Spec 17 E.4 only removes the cap. Re-run QA's port comparison once `do/spec-17-app` is pushed.
- If Web Share is refused with something other than `AbortError`, the copy fallback runs after an `await`. Some browsers then refuse the clipboard write for lack of a user gesture. The page then says "Couldn't copy. Select the text and copy it instead." with the link still shown, so nothing is lost.
- The checksum is still 8 bits (LIST-FORMAT Revisions: accepted, with Do's confirm screen as the final check).
- `Energy Made Easy` (Australia) is listed for Bills without a country in its label, unlike "NHS (UK)" elsewhere. A copy tweak only.

## Deploy-time checks (after a preview deploy)

1. `/l/082G21BD` and `/l/082G21BD/` show two jobs and `DO-082G-21BD`; `/l/082G21800JWG` shows the smoke alarm test "every 3 months"; `/l/0410A18N` (version 1) says "That code didn't work".
2. On an Android phone, Share on `/my-list/` opens the system share sheet with the `/l/` link; on desktop Firefox (no Web Share) it says "Link copied".
3. The response headers carry the CSP, and DevTools shows no CSP errors and no requests to other hosts on a topic page, `/my-list/` and `/l/`.
4. Click a source link on a health topic: it opens the public site, with no referrer sent.
5. Phone (Spec 17 section 4): pick the smoke alarm test, choose every 3 months, open the list in Do and confirm. NOT RUN here: it needs the app.

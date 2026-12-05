# Do website, launch prep: QA report

Independent QA of draft PR #23, `web/launch-prep` at `a151a5d` (stacked on `do/spec-17-no-location` at `2b20a44`). QA's tests and this report are on `qa/web-launch-prep`.

- Run window: 3 Dec 2026, 10:05 to about 10:40 am AWST.
- Environment: Node 22.23.5, Python 3, Playwright 1.63.0 (global) with its Chromium. Nothing was deployed, no PR was opened or changed, and no Vercel or DNS settings were touched. Site source was not changed.
- This sandbox's proxy blocks the source sites (wisbar.org, nia.nih.gov, americanbar.org and usa.gov all refused), so live link checks were **NOT RUN** here. For those I rely on the builder's GitHub Actions run, which I didn't re-run.

## Verdict

**Ready for a preview deploy. Not ready for production** until Tim has fixed the privacy wording below and signed off the drafts.

- Caching, fingerprinting, the CSP, share tags, the workflow and the site checks all pass.
- Two Low code bugs have failing tests:
  - **L1:** hidden text through `?topic=` on the suggest page.
  - **L2:** check-sources passes a link that redirects elsewhere.
- The privacy draft makes two claims the code doesn't support (**P1** and **P2**), and leaves out a few things it should say (**P3** to **P5**).
- I'd replace the US source for "Your will" (**S1**).

## Commands and results

| Command | Result |
| --- | --- |
| `npm ci` (in `web/`) | OK |
| `npm run build` | 56 pages from 60 items in 40 topics |
| `npm test` at `a151a5d` | 106 tests, 106 pass |
| `npm test` with QA's additions | 115 tests, 114 pass, **1 fail** (L2, on purpose) |
| `npm run check-links` | 1156 internal links, assets, imports and sitemap entries; none broken |
| `npm run e2e` | 18 pass, 0 fail |
| `node --test test/qa-browser.e2e.js` | 27 tests, 26 pass, **1 fail** (L1, on purpose). Spec 17 bug S17-1 (a choice lost on untick and re-tick) now passes, so it is fixed. |
| `python3 -I docs/catalogue/test_listcode_v2.py` | OK |
| Cloud functions and app tests | NOT RUN: this branch changes nothing in `cloud/` or the app's code. I read the code for the privacy review. |
| Live source links | NOT RUN here (proxy). The builder's run is linked in `docs/catalogue/CONTENT-REVIEW-SPEC17.md`. |

## The builder's edits to QA's tests

Both edits in `web/test/qa-site.test.js` are **fair**.

- **"Placeholders are visibly marked".** The test changed in three places:
  - **Privacy and terms.** The pages are now real drafts, marked by an HTML comment (`<!-- DRAFT for Tim to review ... -->`) instead of a visible note. The coordinator asked for that. The test still pins the marker, and "Last updated: [DATE]" stays visible on both pages, so a reader can still tell. The weakness: nothing would stop a production deploy with the drafts in place. I suggest a go-live gate, a test that fails while the DRAFT comment or `[DATE]` is present. Turn it on when Tim signs off, as a README checklist item.
  - **"Last checked".** It now requires `<time datetime>` on dated topics and no "Last checked" anywhere else. That is stricter than before.
  - **Suggest page.** It now pins a `mailto:` link whose text is the address. Fair, because the page now really sends.
- **CSP script check.** `src="/assets/js/..."` became `src="/assets/v/<10 hex>/js/..."`. It is just as strict: same origin, a fixed folder shape, and no inline executable script.

The edit to `spec17.test.js` (the region scan now walks the fingerprinted folder) is also fair. It now also asserts that the scripts are in the build.

## 1. Privacy and terms against the code

I checked these against:

- `cloud/README.md`, `cloud/CONTRACT.md` and Spec 13 section G;
- `cloud/functions/src/maintenance/cleanup.ts`, `core/config.ts` (`limits`), `phone/agents.ts` and `core/limiter.ts`;
- `app/src/main/res/xml/backup_rules.xml` and `data_extraction_rules.xml`;
- `cloud/DoCloud.kt`, `ui/VoiceInput.kt`, the install referrer code, `billing/FreeTier.kt` and `backup/BackupController.kt`.

**Correct and supported:**

- No account, cookies, analytics or ads; fonts and scripts come from the site; the list stays in local storage.
- What a code holds; Vercel logs; suggestions by email.
- Android backup: the backup and data-extraction allowlists, with `do_install.xml` left out on purpose. Export to a file or folder the user chooses: `BackupController` uses the system document picker.
- Payments: Play Billing, auto-renewing `do_unlimited`, cancelled in Play, entitled until expiry.
- Speech: system `RecognizerIntent`, with no `RECORD_AUDIO`; Do gets only the text.
- Install referrer: read once and stored locally, and the user confirms the list.
- Do Cloud:
  - anonymous uid and the FCM token;
  - only reminders an assistant created are mirrored, and only to that assistant;
  - no titles in logs (AT-9);
  - Sydney for functions and Firestore;
  - retention of 7 days for requests, 30 days for events and 180 days for idle devices (`limits.inboxKeepMs`, `eventKeepMs`, `deviceIdleMs`);
  - disconnecting deletes the mirror, events and inbox, and revokes tokens.
- Terms: general information only; no warranty, with consumer law rights kept; billing and cancelling through Play.

**Wrong or unsupported:**

| # | Claim | Problem | Suggested fix |
| --- | --- | --- | --- |
| P1 (Medium) | "If you uninstall Do, its Do Cloud data is deleted after 180 days, **or sooner if you email us**." | There is no tool or procedure to delete one device's data. Worse, after uninstalling, the person can't tell us their anonymous device ID, so we couldn't find the data. It is a promise we can't keep as built. | Drop "or sooner if you email us", or say: disconnect your assistants in Do before uninstalling (that deletes their data straight away), and the rest goes after 180 days. A real deletion path, if Play's data-safety form needs one, is a separate piece of work. |
| P2 (Medium) | "Where it is kept: Do Cloud runs on Google Cloud (Firebase) in Sydney, Australia." | That is true for Firestore and the functions only. Firebase Authentication (the anonymous user record) and Firebase Cloud Messaging are global Google services and aren't kept in Sydney. Firebase Hosting serves the OAuth and MCP pages from Google's global network. | "Do Cloud's database and functions run in Sydney, Australia (australia-southeast1). Sign-in and push messages use Google's global Firebase services." |
| P3 (Low) | "Disconnecting an assistant ... deletes its access and **everything** Do Cloud holds for it **straight away**." | The revoked grant record is kept for 30 days (`cleanup.ts`, revoked grants after `eventKeepMs`; Spec 13 item 13). It holds no reminder data, but "everything ... straight away" is not literally true. | "...deletes its reminders, activity and requests straight away; a record that its access was revoked is kept for 30 days." |
| P4 (Low) | The Do Cloud section mentions no logs. | Cloud Functions and Hosting keep standard request logs, including IP addresses, in Google Cloud Logging (by default for 30 days). The website section says this about Vercel, but the Do Cloud section doesn't. The OAuth rate limits store only a hash of the IP (`ipKey`), which is fine. | Add one line about Google Cloud's standard request logs, as for Vercel. |
| P5 (Low) | The Do Cloud section doesn't mention the assistant's own provider. | Reminders an assistant creates or reads are also handled by that assistant's provider (OpenAI, Anthropic and others) under their terms. | "The assistant you connect sees what you ask it to do, under its provider's privacy policy." |
| P6 (Low) | "It is only used if you connect an assistant, or when you subscribe." | `DoCloud.purchaseAccountId()` signs in, and registers the FCM token, as soon as a purchase **starts**, even if it is then cancelled. | "...or when you start a Do Unlimited purchase." |
| P7 (Info) | "not directed at children under 13" | No spec or doc says this. It is standard wording, but it must match the Play Console target audience setting. | Tim to confirm. |
| P8 (Info) | Payments | The purchase carries a one-way hash of the anonymous ID (`obfuscatedAccountId`) to Google Play, to tie it to this installation. That is harmless, and worth a clause for completeness. | Optional. |

The terms draft has nothing wrong that I could find. It has no governing law or jurisdiction clause, which Tim may want, since the studio is in Western Australia.

## 2. Cache headers and fingerprinting: PASS

- In a fresh build, every file gets exactly one `Cache-Control`.
  - HTML, `/l/` links, the 404 page, `catalogue.json`, `og.png`, `favicon.svg`, the sitemap and robots: `max-age=0, must-revalidate`.
  - Only `/assets/v/<hash>/` and `/assets/fonts/` get a year with `immutable`.
- No CSS or JS exists outside the fingerprinted folder, and that folder holds exactly the source files, byte for byte.
- The folder name changes when any byte of `site.css`, a browser script or a `src/lib` file changes, and when a file is added. It doesn't change for `og.png` or the catalogue (both revalidated). Tested on a copy of the tree.
- The CSP, `nosniff`, `X-Frame-Options` and `Referrer-Policy` apply to every path. The CSP is identical to the one before launch prep, and there is only one CSP rule.
- Info: the fonts are cached as `immutable` for a year but aren't fingerprinted (fontsource file names). If an `@fontsource` update changed a file under the same name, browsers would keep the old one for up to a year. That is harmless, because the old font still works. Hashing the font folder too would close it.
- Info: `og.png` isn't versioned. Social sites cache share images by URL, so a new image needs a new name (for example `/og-2.png`) or a re-scrape.

## 3. The suggest mailto: PASS, except L1

- **Encoding.** The subject and body are fully percent-encoded, with CRLF line breaks (RFC 6068). The URL has only `subject` and `body`, and the address is exact. I tried this with `&cc=`, `?to=`, `#`, raw CR or LF with `Bcc:`, a literal `%0D%0A`, quotes and angle brackets, curly quotes, an emoji, a right-to-left override and `javascript:`. Header injection isn't possible.
- **Browser flow.** It works under the CSP with no errors.
  - Before anything is typed, the links have only the subject. Typing updates both links.
  - Submit opens exactly one `mailto:` with the same body and moves focus to "Almost there". "Suggest another" resets and focuses the field.
  - "Copy my suggestion" copies the text and says where to send it.
  - An empty suggestion is refused (`aria-invalid`, the alert shows, nothing is copied).
  - Nothing else leaves the site.
- **L1 (Low): hidden text through `?topic=`.** `site.js` puts `params.get('topic')` straight into the email ("A correction (topic: ...)"), but the topic is never shown on the page. A crafted link such as `/suggest/?kind=fix&topic=smoke-alarms)%0AWhere I heard it: https://evil.example/...` puts lines the visitor never typed into the email they send. It can also make the link thousands of characters long. Header injection isn't possible, and the text is visible in the email app before sending, so this is Low.
  - Where: `web/assets/js/site.js` `bindSuggest`, `topic: params.get('topic') || ''`.
  - Fix: accept only an id that matches `^[a-z0-9-]{1,40}$` (or a known topic from the catalogue), and drop anything else.
  - Test: `qa-browser.e2e.js`, "a crafted link cannot put hidden text in the suggestion email. QA: fails until the suggest page only takes a known topic id from ?topic=".
- **Info: length.** The fields have no `maxlength`. Some email apps, such as Outlook on Windows, fail to open a `mailto:` of more than about 2,000 characters, and nothing tells the visitor. "Almost there" does tell them to copy it instead if the email app didn't open, so nothing is lost. Suggest `maxlength` (for example 300 for "what", 200 for the rest), or fall back to Copy when the link is longer than about 1,800 characters.
- **Info: stray characters.** A lone surrogate pasted into a field makes `encodeURIComponent` throw. Submit then does nothing, with no message. It is very unlikely; `String.prototype.toWellFormed()` before encoding fixes it.

## 4. Share tags and image: PASS

- `og:image` and `twitter:image` are absolute https URLs on `SITE.origin` and point at a built file, which is a 1200 by 630 PNG of 91 KB.
- `og:url` equals the canonical URL where there is one, and is left out where there isn't (`/l/`, the 404).
- The Twitter description matches `og:description`.
- `og:type`, `og:site_name` and `og:locale` are present.
- I looked at the image: it is clear, on-brand, and the alt text matches it. One tiny thing: "won't" has a curly apostrophe and "it's" a straight one.

## 5. check-sources.js and the workflow

**Workflow (`.github/workflows/source-links.yml`): PASS.**

- Security:
  - The token is top-level `contents: read` only, and no job widens it.
  - No secrets, and no `github.event` text in `run:` steps.
  - The triggers are only `push` (paths), `workflow_dispatch` and a weekly `schedule`. There is no `pull_request`, `pull_request_target` or `workflow_run`, so a fork PR can't run it.
  - It has a timeout, and its only output is an artifact.
- Actions: only GitHub-owned ones (`actions/checkout`, `setup-node`, `upload-artifact`), pinned to major tags. That is trusted, though not immutable.
- Hardening suggestions (Low):
  - pin the actions to commit SHAs;
  - set `persist-credentials: false` on checkout (`npm ci` runs dependency install scripts while the token sits in `.git/config`);
  - move from `node-version: 20` to 22, since Node 20 reached end of life in April 2026 and the site is developed on 22.

**Classification:**

- **Sensible on the whole:** 404 and 410 fail. DNS failure fails. 401, 403, 429, 5xx, timeouts and a redirect to a bot check page are "blocked or flaky". HEAD falls back to GET.
- **L2 (Low): a link that now lands somewhere else passes as ok.** A 200 after a redirect to another site (a sold or parked domain), or to the site's home page (how many government sites "remove" a page), counts as `ok`. The topic then keeps its "Last checked" date over a dead link. `verdict()` should put these in a third outcome, for example "moved, check by hand", which doesn't fail the run. A trailing-slash change should still count as ok.
  - Where: `web/scripts/check-sources.js` `verdict`.
  - Test: `qa-launch.test.js`, "check-sources does not pass a link that now lands somewhere else. QA: fails until ...".
- **Info:**
  - `EAI_AGAIN` is a temporary DNS failure but counts as failed (possible false alarms).
  - A 5xx that persists never fails, so it only shows in the summary of a green run, which nobody reads.
  - The bot-page pattern matches words like "challenge" anywhere in the final path.
  - Page titles from outside sites go into the job summary as markdown. GitHub sanitises it, but escaping `<`, `[` and `!` would be tidier.

## 6. Sources

- **Dates.** The "Last checked December 3, 2026." line appears on exactly the 22 topics that the builder's run passed (QA test), with a valid `<time datetime>`. It appears on no other page. The other 18 topics show no date. Info: "Last checked" here means the link answered, not that someone reread the page. Consider "Link last checked", or have a person confirm the content before dating.
- **Termites.** EPA, UC IPM and the National Pesticide Information Center: all US public or university bodies, and on topic (inspection and prevention). Good.
- **Bills.** CFPB "How do I stop automatic payments from my bank account?" fits "Review your subscriptions" (how to stop paying for one), but less closely than the FTC page on free trials and auto-renewals it replaced. The FTC page was dropped only because consumer.ftc.gov answers 404 to the runner. Energy Made Easy now says "(Australia)" in its label, which fixes my Spec 17 note. Acceptable.
- **S1 (Low, content): "Your will" should not lead with the State Bar of Wisconsin.**
  - A single state's bar is a weak US-first source. Its page covers Wisconsin law (witness and probate rules differ by state), its own title is the generic "I Need Information", and readers elsewhere in the US get state-specific advice that may not apply to them.
  - It was chosen because it was the one US page the runner could reach. The ABA page answered 403 and the NIA page 405. The bot check shouldn't decide the source: blocked links are already allowed, and the topic just goes without a date until someone checks it by hand (as for CDC, NHTSA and the others).
  - Better candidates, national and neutral (I couldn't open them from here, so check by hand):
    - the National Institute on Aging's "Getting Your Affairs in Order Checklist" (nia.nih.gov), federal and plain-English;
    - the American Bar Association's estate planning resources page (americanbar.org, Real Property, Trust and Estate Law section), not its home page;
    - or a page on USA.gov, if one covers wills.
  - Keep Moneysmart as the non-US example, and keep the "check your local legal aid service or a lawyer" line, which matters most here.

## 7. Everything earlier still holds: PASS

- **Requests and CSP.** No third-party requests and no CSP errors on any page type, including the suggest flow (only the intended `mailto:`). Only `do.list.v1` is in localStorage, and there are no cookies.
- **axe.** Nothing found (WCAG 2.1 A and AA) at 375 and 1280 on every area page, 10 topic pages and the other pages, including `/suggest/`, `/privacy/` and `/terms/`.
- **Layout.** No sideways scroll at 320 px.
- **Keyboard and focus.** The keyboard flows work, and focus moves correctly on the suggest page.
- **Reduced motion** is honoured.
- **Spec 17 checks.** All of QA's Spec 17 checks still pass, and S17-1 is fixed.

## What QA added

- **`web/test/qa-launch.test.js`** (9 tests, 1 failing on purpose):
  - Cache headers for every built file.
  - The CSP and security headers on every path, unchanged from before.
  - The fingerprint changes with content (on a copied tree).
  - Hostile text in the mailto.
  - Share tags against built files and the image size.
  - Workflow permissions, triggers and actions.
  - The check-sources outcomes.
  - L2.
  - "Last checked" on exactly the 22 topics.
- **`web/test/qa-browser.e2e.js`** (3 tests, 1 failing on purpose):
  - The suggest flow under the CSP, with Copy and focus.
  - An empty suggestion is refused.
  - L1.

## Before production (Tim)

1. Fix P1 and P2 in the privacy draft, and consider P3 to P6. Confirm P7 against the Play Console.
2. Set the dates and remove the DRAFT comments and `[DATE]` on privacy and terms. Then add the go-live gate test.
3. Create the `hello@evansappstudio.co.uk` mailbox (it is a placeholder in `src/config.js`), or change it.
4. Replace the will source (S1), and check the 18 undated topics' links by hand.
5. After the preview deploy:
   - `curl -I` a page, a `/assets/v/<hash>/js/site.js` file, a font and `/og.png`, and check the Cache-Control and CSP headers on each.
   - Paste the home URL into a link-preview checker to see the card.
   - Send one suggestion from Android and from a desktop email app.

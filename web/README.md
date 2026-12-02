# Do website

The website for Do at `https://do.evansappstudio.co.uk`: the home page, the Stuff You Should Do guide and the "build my list" flow that sends a list to the app.

It's a static site. `npm run build` reads the app's catalogue (`app/src/main/assets/catalogue/sysd.json`) and the shared ordinals (`docs/catalogue/ordinals.json`) and writes plain HTML into `dist/`. Adding or changing catalogue items needs no code change: rebuild and the new pages, counts, search, sitemap and list codes follow. The look, structure and wording come from `docs/web/*.dc.html`; the list code follows `docs/web/LIST-FORMAT.md`.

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
npm test             # unit tests: list code encoder/decoder and page generation
npm run check-links  # every internal link, #fragment, asset and import in dist/ (after a build)
npm run verify       # build + test + link check
npm run e2e          # browser checks in Chromium (needs Playwright; see below)
npm run screenshots  # screenshots at 1280 and 375 px, plus axe-core checks, into screenshots/
```

`e2e` and `screenshots` use Playwright with Chromium. They use a local `playwright` package if there is one, otherwise the global install (`npm i -g playwright && npx playwright install chromium`). They are not part of `npm test`, so the build doesn't need a browser. The latest results are in `screenshots/results.md`.

## What's where

| Path | What |
| --- | --- |
| `src/build.js` | The build: pages, `assets/catalogue.json`, `sitemap.xml`, `robots.txt`, `404.html` |
| `src/catalogue.js` | Loads and checks the catalogue and ordinals (the build stops if an item has no ordinal, two items share one, or a topic spans two areas); works out topics, leads, area pages and related topics. Area names and intros are here. |
| `src/pages.js` | Page templates |
| `src/config.js` | Site origin and the Play listing URL |
| `src/lib/listcode.js` | The list code (LIST-FORMAT.md version 1). Shared by the build, the tests and the browser. |
| `src/lib/regions.js`, `src/lib/text.js` | Regions and wording (interval phrases, the "How often should you ...?" question), shared with the browser |
| `assets/site.css` | All styles |
| `assets/js/` | Browser scripts: `site.js` (list count, add buttons, region panel, search, suggest form), `mylist.js`, `landing.js`, `store.js` (localStorage) |
| `scripts/` | Link checker, local server, screenshots, browser checks |
| `vercel.json` | Vercel settings: build, `/l/<code>` rewrite, trailing slashes, security headers |

Pages: `/`, `/stuff-you-should-do/` (search), one page per area (`/stuff-you-should-do/home/` and so on), one per topic (`/stuff-you-should-do/<topic-id>/`), `/my-list/`, `/l/<code>`, `/suggest/`, `/privacy/`, `/terms/`.

List builder pre-ticks follow Spec 15 and the app's `Picks.preTicked`: one per topic (its lead), only the first 4 lines per area, never `needsDate` or `preTick: false`, at most 5 counting what is already on the list.

QA's tests are in `test/qa-*.test.js` (run by `npm test`) and `test/qa-browser.e2e.js` (`npm run build && node --test test/qa-browser.e2e.js`); see `QA-REPORT.md`.

Privacy by design: the list, areas and region live only in the visitor's browser (localStorage). No cookies, analytics, ads or third-party requests; fonts (Inter, Space Grotesk, SIL Open Font Licence) are served from the site. The Content Security Policy in `vercel.json` allows only the site itself.

## Deploy to Vercel (Tim)

Nothing here has been deployed. To do it:

1. In Vercel, **Add New... > Project** and import the `do-app` GitHub repository.
2. Set **Root Directory** to `web`. Vercel picks up `web/vercel.json` (framework: none, install `npm ci`, build `npm run build`, output `dist`). Leave the rest as is.
3. Deploy, and check the preview URL: the home page, a topic page, `/my-list/`, and `/l/082G21BD` (should show two jobs: the smoke alarms and the GFCI outlets and safety switches; list code version 2).
4. **Settings > Domains**: add `do.evansappstudio.co.uk`. Vercel shows the DNS record to add; at the DNS host for `evansappstudio.co.uk`, add a **CNAME** record for `do` pointing to the target Vercel gives (normally `cname.vercel-dns.com`). Vercel issues the HTTPS certificate once it sees the record.
5. Optionally, in Google Search Console, add the domain and submit `https://do.evansappstudio.co.uk/sitemap.xml`.

Vercel builds from the repository, and the build reads `app/` and `docs/` outside `web/`. That works with a Root Directory of `web` because Vercel clones the whole repository; if a build ever says it can't find `sysd.json`, check **Settings > General > Root Directory > Include files outside the root directory** is on.

Not tested on Vercel itself (no deploy was allowed): the `/l/<code>` rewrite with `trailingSlash: true`. `scripts/serve.js` mimics it locally. After the first deploy, open `https://<preview>/l/082G21BD` and `https://<preview>/l/082G21BD/` to confirm.

## What Tim needs to supply

- **Google Play badge.** Every Play button is a dashed placeholder (`data-placeholder="google-play-badge"` in `src/pages.js`, function `playSlot`). Download the official badge from Google's badge generator (play.google.com/intl/en_us/badges), save it as `assets/google-play-badge.png`, copy it in the build (one line in `src/build.js`), and replace the two text spans with the `<img>` shown in the comment in `playSlot`. Keep Google's badge guidelines (no redrawing or recolouring).
- **The Play listing URL** once Do is live. `src/config.js` uses `https://play.google.com/store/apps/details?id=com.evansappstudio.doapp`, the standard URL for the package in LIST-FORMAT.md. If the package id changes, change `PLAY_PACKAGE` in `src/lib/listcode.js` too (it is part of the list format).
- **Privacy and terms text.** `/privacy/` and `/terms/` are marked placeholders; the privacy page lists what the site does today to help. Add a contact email there too (the home footer's Contact link goes to `/privacy/#contact`).
- **Sources.** Each topic page has a Sources list of bracketed placeholders, one per job, and "Last checked [DATE]". Below it, the visitor's region shows its rule's `source` note from `localRules`; internal notes ("starter notes", "needs a source check", "Spec 15", "v1 why", "Tim, ...") show as "[Sources to be added for <place>]" instead (`publicSource` in `src/lib/text.js`). Real links need a `sources` field in the catalogue (or a site-side map) once they are checked; health items must stay without links.
- **The suggest form** has no backend. It says so on the page. Wiring it up needs a small endpoint (for example a Vercel function or a form service) and a privacy page update.
- **Copy to check:** the area page headings and intros in `src/catalogue.js` (only Home's is from the design), the generated short-answer notes, and the "Coming up" box on the guide (it shows jobs with a suggested month this month or next, for the visitor's region).
- Optional: an Open Graph image (1200 by 630 PNG) for link previews; none is set.

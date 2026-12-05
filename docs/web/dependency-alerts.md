# Dependabot alerts and the website

Written 5 Dec 2026 (AWST) for Claude Code, after listing the 24 open Dependabot alerts on `main` at `8ad4470`. This is a hand-off note only. Do not treat it as a licence to deploy, change Vercel or GitHub settings, or dismiss alerts.

## 1. Where the 24 alerts actually are

`main` has no `web/` folder and no website `package-lock.json`. All 24 open alerts are in `cloud/functions/package-lock.json` (the Firebase Do Cloud functions, owned with the app). None are in Gradle, and none are in the catalogue.

Counts on `main` (state=open): 1 critical, 18 high, 4 moderate, 1 low. Every one is a transitive npm package.

Gareth is handling the cloud-functions side in [PR #44](https://github.com/tdrevans-aus/do-app/pull/44). That PR applies npm overrides for the safe patch and minor bumps (`cross-spawn` 7.0.6 to 7.1.2, and `websocket-driver` 0.8.1 to 0.8.3). The rest are major-version jumps of transitive packages still pinned by `firebase-tools`, `node-gyp`, `glob`, `gaxios` or `@firebase/firestore`, and those are left until the parent packages allow a patched line.

## 2. Website lockfile on PR #32 (no alerts to fix)

The website lives on [PR #32](https://github.com/tdrevans-aus/do-app/pull/32) (`web/landing-redesign`). Its `web/package-lock.json` only has:

- `@fontsource/inter` ^5.3.0
- `@fontsource/space-grotesk` ^5.3.0
- `axe-core` ^4.14.1 (dev)

There are no copies of the packages flagged on `main` (`cross-spawn`, `@grpc/grpc-js`, `tar`, `websocket-driver`, `minimatch`, `uuid`), and no other Dependabot alerts for `web/`. [PR #36](https://github.com/tdrevans-aus/do-app/pull/36) is docs only and adds no manifests.

You do not need to bump anything in `web/` for these 24 alerts. After #32 merges, Dependabot will start scanning `web/package-lock.json` on `main`. If new alerts appear then, fix them on a website branch in the usual way.

## 3. What not to do

- Do not edit `cloud/functions/` or the Android app for this.
- Do not dismiss or auto-close Dependabot alerts.
- Do not change repo or Vercel settings, and do not deploy.

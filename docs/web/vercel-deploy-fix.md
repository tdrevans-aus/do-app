# Vercel do-website deploy failures

Written 5 Dec 2026 (AWST) for Claude Code, after a read-only investigation of the `do-website` Vercel project and the GitHub bot comments on PRs #32, #38, #39 and #40. Do not treat this as a licence to deploy, promote, roll back, or change project settings, env vars or domains until you have followed the "What not to do" section below.

## 1. What is actually failing

There are two different failure types. They are easy to mix up because both show up as a red check on a pull request.

### Type A: Vercel `do-website` on main, and on any branch that does not contain `web/`

This is the failure the Vercel GitHub bot reported on PRs #38, #39 and #40, and on every production deploy of `main` since the project was connected.

The project Root Directory is `web`. `main` does not have a `web/` folder (the website still lives on PR #32). Vercel clones the commit, then immediately errors. It never reaches `npm ci` or `npm run build`.

Quoted log line, identical on the deploys below:

```
The specified Root Directory "web" does not exist. Please update your Project Settings. Learn More: https://vercel.com/docs/build-step#root-directory
```

Vercel error code: `NOW_SANDBOX_WORKER_ROOTDIR_NOT_EXIST`. Error step: `build-container-init`.

The failed logs go straight from "Cloning completed" to that error. There is no "Running vercel build" line and no ignored-build-step skip message.

| Kind | Git ref / SHA | Deployment id | Inspector | When (AWST) |
| --- | --- | --- | --- | --- |
| Preview, PR #38 | `docs/play-ads-sponsored-links` `8164503` | `dpl_BMrRr8MmejGBMMMx9NrBrEheYrBB` | https://vercel.com/tdrevans-7114s-projects/do-website/BMrRr8MmejGBMMMx9NrBrEheYrBB | Fri 5 Dec 2026 7:41 AM |
| Production, #38 merge | `main` `13ad98f` | `dpl_HUoWzenDkmLi1KYCZpjqubJdPBvZ` | https://vercel.com/tdrevans-7114s-projects/do-website/HUoWzenDkmLi1KYCZpjqubJdPBvZ | Sat 5 Dec 2026 7:53 AM |
| Preview, PR #39 | `fix/app-polish-batch` `c44fd2b` | `dpl_3BKnUKyPZsFZCbjyk7viX6aSpK5T` | https://vercel.com/tdrevans-7114s-projects/do-website/3BKnUKyPZsFZCbjyk7viX6aSpK5T | Sat 5 Dec 2026 12:17 PM |
| Production, #39 merge | `main` `5332129` | `dpl_DRyVdpzT591S8N7cZv9HZGGj62HJ` | https://vercel.com/tdrevans-7114s-projects/do-website/DRyVdpzT591S8N7cZv9HZGGj62HJ | Sat 5 Dec 2026 12:26 PM |
| Preview, PR #40 | `photo-reminders` `68eb159` | `dpl_DxKD4r35tg4EVFZ2DwzHFgRYTdWU` | https://vercel.com/tdrevans-7114s-projects/do-website/DxKD4r35tg4EVFZ2DwzHFgRYTdWU | Sat 5 Dec 2026 12:45 PM |
| Production, #40 merge | `main` `ada38a4` | `dpl_EgErRTP7inRKDuiMfi83UrWEm5fQ` | https://vercel.com/tdrevans-7114s-projects/do-website/EgErRTP7inRKDuiMfi83UrWEm5fQ | Sat 5 Dec 2026 12:56 PM |

This is older than 4 Dec. The `do-website` project was created at 10:37 AM AWST on Thu 3 Dec 2026 and immediately produced one successful production deploy from `web/launch-prep`. The first listed production error on `main` is `dpl_DXEHhXmgNWiEDoCZFyxgq82b9u4M` (`637e255`, Docs: subscription pricing, 12:15 PM AWST that same day). Every later production deploy of `main` in the listing is also `ERROR` with the same missing-`web/` pattern.

### Type B: PR #32's GitHub Actions `build` check (not Vercel)

PR #32's Vercel preview is not failing. The latest website commit, `75f1dd3` on `web/landing-redesign`, deployed successfully:

- Deployment: `dpl_46z9AEQDypM7NoKe4p8NM33evLT4`
- Inspector: https://vercel.com/tdrevans-7114s-projects/do-website/46z9AEQDypM7NoKe4p8NM33evLT4
- Preview: https://do-website-git-web-landing-redesign-tdrevans-7114s-projects.vercel.app
- State: `READY`, Fri 4 Dec 2026 8:16 PM AWST
- Build log (abbreviated): Root Directory `web` exists; `npm ci`; `> do-website@1.0.0 build` / `> node src/build.js`; `Built 109 pages ... into dist`; `Deployment completed`

The GitHub Actions workflow named **Website** (`web.yml` on the #32 branch) also passed on that commit (run 47332791971).

The red **build** check on #32 is the Android job in `.github/workflows/ci.yml`, run 47332791862, job https://github.com/tdrevans-aus/do-app/actions/runs/47332791862/job/145040441623. It checked out `refs/remotes/pull/32/merge` and failed in "Build, test and lint" with:

```
FAILURE: Build failed with an exception.
* Where:
Build file '/home/runner/work/do-app/do-app/build.gradle.kts' line: 1
* What went wrong:
Plugin [id: 'org.jetbrains.kotlin.plugin.compose', version: '2.4.20', apply: false] was not found in any of the following sources:
- Gradle Core Plugins (plugin is not in 'org.gradle' namespace)
- Included Builds (No included builds contain this plugin)
- Plugin Repositories (could not resolve plugin artifact 'org.jetbrains.kotlin.plugin.compose:org.jetbrains.kotlin.plugin.compose.gradle.plugin:2.4.20')
  Searched in the following repositories:
    Google
    MavenRepo
    Gradle Central Plugin Repository
BUILD FAILED in 16s
```

That is an app CI problem on a merge with `main` as it stood at 8:17 PM AWST on 4 Dec, not a `web/` compile error. Earlier the same day, CI on this PR was green (runs 47323765550, 47320229365, 47291752977). Later app PRs #39 and #40 built green on current `main`, so updating #32 onto current `main` and re-running CI is the first thing to try. Do not change app or catalogue code for this unless that update still fails.

## 2. Project settings as found (read-only)

Project `do-website`, id `prj_eZOwCTsZRen9P9OrEhxjdAFK73VW`, team `tdrevans-7114s-projects` (`team_YCexOW1VNP4oRoU056GhWiIK`). Git repo: `tdrevans-aus/do-app`. Dashboard: https://vercel.com/tdrevans-7114s-projects/do-website

| Setting | Value | How it was confirmed |
| --- | --- | --- |
| Framework | `null` (Other) | `get_project`; matches `web/vercel.json` on #32 |
| Node.js version | `26.x` | `get_project`. Successful #32 builds also warn that `package.json` `"engines": { "node": ">=20" }` will auto-upgrade. `web.yml` uses Node 22. |
| Root Directory | `web` | Failed log line and bot payload on #32/#39. The reduced `get_project` payload did not include this field. |
| Install command | `npm ci` | Successful #32 log: `Running "install" command: \`npm ci\`...`. Also in `web/vercel.json`. |
| Build command | `npm run build` (`node src/build.js`) | Successful #32 log and `web/vercel.json`. |
| Output directory | `dist` (that is `web/dist` when Root Directory is `web`) | Successful #32 log: `Built 109 pages ... into dist`; `web/vercel.json` `"outputDirectory": "dist"`. |
| Ignored Build Step / `commandForIgnoringBuildStep` | Not observed. No skip/cancel line in failed or successful logs. | Reduced `get_project` payload omitted the field. Behaviour is consistent with unset, or with a command that never runs because the Root Directory check fails first. |
| Production branch | `main` (pushes to `main` create `target: "production"` deployments) | Deployment listing. |
| SSO protection | On, `all_except_custom_domains` | `get_project` |
| Password protection | Off | `get_project` |
| Domains listed on the project | `do-website-tdrevans-7114s-projects.vercel.app`, `do-website-git-main-tdrevans-7114s-projects.vercel.app` | `get_project` |

`web/vercel.json` on #32 (do not rewrite this file except as in section 3) also sets `trailingSlash: true`, list-code rewrites for `/l/:code`, and security/cache headers including CSP.

## 3. What is live right now

Failed production deploys did not take over the production aliases.

The hostname `do-website-tdrevans-7114s-projects.vercel.app` still serves the only successful production deployment:

- `dpl_DmPE1ztVGXPLYKQ1oq2HVBqQZdbx`
- Inspector: https://vercel.com/tdrevans-7114s-projects/do-website/DmPE1ztVGXPLYKQ1oq2HVBqQZdbx
- Branch `web/launch-prep`, SHA `5fba282`, created 10:37 AM AWST on 3 Dec 2026, state `READY`, rollback candidate
- Aliases on that deployment: `do-website-beta.vercel.app`, `do-website-tdrevans-7114s-projects.vercel.app`, `do-website-git-web-launch-prep-tdrevans-7114s-projects.vercel.app`

## 4. Why an ignore command alone will not fix Type A today

Vercel runs the Ignored Build Step (and `ignoreCommand` in `vercel.json`) **inside the project Root Directory**. See https://vercel.com/kb/guide/how-do-i-use-the-ignored-build-step-field-on-vercel and https://vercel.com/docs/project-configuration/project-settings#ignored-build-step.

If Root Directory stays `web` and the commit has no `web/` folder, the Root Directory check fails at `build-container-init` before any ignore command can exit 0 and skip the build. Putting `"ignoreCommand"` only in `web/vercel.json` cannot help commits that do not contain that file.

Once `web/` is on `main` (when #32 merges), that check will pass, production builds of `main` will start succeeding, and an ignore command becomes useful so app-only and docs-only commits do not rebuild the site.

## 5. Recommended fix (Option B, preferred)

Keep Root Directory as `web`, so the existing `web/vercel.json` (rewrites, headers, CSP, `dist` output) keeps being read. Accept that Type A stays red until #32 lands. Then make later non-`web/` commits skip instead of build.

### 5.1 On PR #32, in `web/vercel.json`

Add an `ignoreCommand` that runs from inside `web/` (because that is the Root Directory):

```json
"ignoreCommand": "git diff HEAD^ HEAD --quiet -- ."
```

Exit code 0 means skip (no changes under `web/`). Exit code 1 means build. Do not write `-- web/` here: the command already runs inside `web/`, and `-- web/` would look for `web/web/`.

Do not remove or rewrite the existing `installCommand`, `buildCommand`, `outputDirectory`, rewrites or headers while doing this.

### 5.2 Update #32 onto current `main`

Rebase or merge current `main` into `web/landing-redesign` so the stale Android `CI / build` check can re-run. Do not change app or catalogue files unless that new run still fails, and if it does, stop and report rather than inventing a Kotlin fix in passing.

Website checks: `web.yml` should stay green. Vercel preview should stay `READY` (or become `READY` again after the next #32 commit).

### 5.3 Then merge #32

Tim said on 4 Dec 2026 that a Vercel production deploy of the website, such as merging #32, no longer needs a separate go-ahead, because nobody is looking at the site. Merging #32 is what puts `web/` on `main`. The next production deploy of `main` should then succeed and will replace the 3 Dec `web/launch-prep` site on `do-website-beta.vercel.app` and `do-website-tdrevans-7114s-projects.vercel.app`.

After the merge, confirm:

- Production deploy of that merge commit is `READY`, not `ERROR`.
- A later app-only or docs-only commit on `main` (or a PR based on `main` that does not touch `web/`) is **Canceled** / skipped, not `ERROR` and not a new production `READY`.
- A commit that does change `web/` still builds and, if it is on `main`, is a production `READY`.

## 6. Alternative if the red X must go away before #32 merges (Option A)

Only do this if someone has explicitly asked to stop the Type A errors before `web/` is on `main`. It is easy to break the live site or drop the CSP/rewrites in `web/vercel.json`, because Vercel only auto-loads `vercel.json` from the Root Directory.

Steps, if taken:

1. In Project Settings, set Root Directory to empty (repository root). Leave Framework as Other.
2. Set Install Command to `npm ci --prefix web`, Build Command to `npm run build --prefix web`, Output Directory to `web/dist`.
3. Set Ignored Build Step to Custom:

```bash
if [ ! -d web ]; then echo "No web/ directory; skipping do-website deploy"; exit 0; fi
git diff HEAD^ HEAD --quiet -- web/
```

4. Copy the rewrites, headers and `trailingSlash` from `web/vercel.json` into a new repo-root `vercel.json` (or they will stop applying). Point that file's install/build/output at `web/` as above, and use the same ignore command. Leave a comment in `web/vercel.json` so the two do not drift.
5. Do not promote or redeploy the live `dpl_DmPE1ztVGXPLYKQ1oq2HVBqQZdbx` launch-prep production deploy as a test.
6. Verify on the next non-`web/` commit: state is Canceled, not Error, and `do-website-beta.vercel.app` still serves `dpl_DmPE1ztVGXPLYKQ1oq2HVBqQZdbx`. Verify on a #32 commit: preview is `READY` and still has list-code rewrites and the CSP header.

Option A is more moving parts for a temporary gap. Prefer Option B unless the red checks themselves are blocking work.

## 7. What not to do

- Do not manually promote, roll back, or redeploy a production deployment, including the live launch-prep deploy, to "fix" the red X.
- Do not change domains, env vars, SSO, or password protection.
- Do not point Root Directory at the repo root without also moving install/build/output and the `vercel.json` rewrites/headers, as in Option A.
- Do not add `"ignoreCommand": "git diff HEAD^ HEAD --quiet -- web/"` to `web/vercel.json` while Root Directory is `web` (that path is wrong; see 5.1).
- Do not treat the Vercel check on app or docs PRs as a reason to revert those PRs. Ignore that red X until Option B or A is in place. GitHub Actions `build` on those PRs is the check that matters for the app.
- Do not edit the catalogue, and do not use Tim's Vercel account for any new project.

## 8. Optional tidy-ups (not required to fix the failures)

- Pin the project's Node.js version to `22.x` to match `web.yml`, instead of leaving `26.x` plus `"engines": { "node": ">=20" }` (the successful #32 log already warns about automatic major upgrades).
- After `web/` is on `main`, consider path filters or a similar skip so Android `ci.yml` does not have to go red on a website-only PR when `main` itself has a temporary Gradle issue. That is separate from Vercel.

## 9. How this was investigated

Read-only Vercel MCP (`list_deployments`, `get_deployment`, `get_project`, `list_projects`, `list_deployment_events`) on team `team_YCexOW1VNP4oRoU056GhWiIK`. GitHub `gh` for PR bot comments, check runs and the #32 Actions log. No project settings were changed, and nothing was deployed, promoted or rolled back.

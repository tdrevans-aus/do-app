# Catalogue snapshot (read-only)

The website builds from these three files, not from the app's copies:

| File | Copied from | Branch and commit |
| --- | --- | --- |
| `sysd.json` | `app/src/main/assets/catalogue/sysd.json` | Spec 20 and Spec 22 catalogue, then the 16 Dec 2026 defaults for the garage door (yearly) and the security system (6 months) |
| `ordinals.json` | `docs/catalogue/ordinals.json` | unchanged since `do/catalogue-sysd-v3` (PR #26) at 8cbcf5d; matches `main` at d11584a |
| `frequencies.json` | `docs/catalogue/frequencies.json` | same as `ordinals.json` |
| `listcode_v2.py` | `docs/catalogue/listcode_v2.py` (reference codec, used by a test) | same as `ordinals.json` |
| `LIST-FORMAT.md` | `docs/web/LIST-FORMAT.md` (the list code spec) | PR #26 at 8cbcf5d |

Catalogue schema 4 (Spec 11b), `catalogueVersion` 5, 150 items in 92 topics. One item is a
one-off: `renter-inspection-prep` (needsDate, remindDaysBefore 2, no frequency). Spec 20 adds
optional `how` and `safety` on items and rewrites `why`. Spec 22 gives every topic sources.

Why a copy: the app and the website ship separately, and the website owner must not edit the
app's files. The app on `main` now has the same catalogue (`npm run check-catalogue`).

Rules:

- Do not edit these files by hand. Replace them with a fresh copy when the catalogue changes.
- List codes carry item ordinals, so a code made on the website only imports correctly in an
  app that has the same catalogue. `npm run check-catalogue` compares this snapshot with the
  app's copies and lists any difference. `npm run check-golive` fails while they differ.

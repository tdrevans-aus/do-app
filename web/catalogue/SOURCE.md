# Catalogue snapshot (read-only)

The website builds from these three files, not from the app's copies:

| File | Copied from | Branch and commit |
| --- | --- | --- |
| `sysd.json` | `app/src/main/assets/catalogue/sysd.json` | `do/catalogue-sysd-v3` (PR #26) at 8cbcf5d |
| `ordinals.json` | `docs/catalogue/ordinals.json` | same |
| `frequencies.json` | `docs/catalogue/frequencies.json` | same |
| `listcode_v2.py` | `docs/catalogue/listcode_v2.py` (reference codec, used by a test) | same |
| `LIST-FORMAT.md` | `docs/web/LIST-FORMAT.md` (the list code spec) | same |

Catalogue v3: schema 3, `catalogueVersion` 4, 150 items in 92 topics.

Why a copy: the Android app on `main` is being rebuilt separately and still carries an
older catalogue (schema 1, 57 items). The website owner must not edit the app's files.

Rules:

- Do not edit these files by hand. Replace them with a fresh copy when the catalogue changes.
- List codes carry item ordinals, so a code made on the website only imports correctly in an
  app that has the same catalogue. `npm run check-catalogue` compares this snapshot with the
  app's copies and lists any difference. `npm run check-golive` fails while they differ.

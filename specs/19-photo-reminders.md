# Spec 19: Photo reminders (one photo per reminder)

Owner: Gareth (PM). Build: Grok (app). QA: unit tests in CI, then Tim on the phone. Status: **built on `photo-reminders`, 5 December 2026 (AWST), for Tim's check on the phone.**

Sources: Tim's direction of 5 December 2026: "remind me to fix this + photo", the title stays the user's own words ("Fix this"), the photo is attached beside it and is never turned into words, and everything wanted is in v1. Spec 12 (`specs/12-capture-surfaces.md`: Share to Do). Spec 14 (new UI: reminder cards, alarm screen). Spec 9 (`specs/09-data-foundation.md`: soft delete, purge, events). Spec 7 (backup). Spec 13 (`specs/13-do-cloud-v1.md`: what syncs). `docs/play/listing-plan.md` sections 4 and 5. Customer-facing copy is US English with no ADHD, body doubling or medical claims. Internal docs are Australian English.

## 1. Goal

A reminder can carry one photo, so "Fix this" shows the dripping tap, not just the words.

- One optional photo per reminder, added in Add or Edit, or shared to Do from another app.
- The photo shows as a thumbnail on the card, as the big picture in the notification, and on the full-screen alarm screen. Tap a thumbnail to see it full size.
- It stays on the phone, in Do's private storage. Do asks for no camera, photo or storage permission.
- The title is exactly what the person types. Do never reads the picture, so there is no AI, ML or OCR anywhere in this feature.

## 2. Starts from

On `main` `5332129`:

- Room is version 6. `Reminder` has no photo. Soft delete keeps a row for 30 days (`SoftDelete.PURGE_AFTER_DAYS`), then `Scheduler.purgeLocked` removes it. Undo works for the first 30 seconds of a delete, restore for the whole 30 days.
- `ShareActivity` is a bottom sheet over the sending app for `text/plain`. `CaptureCommands.saveShare` saves with the SHARE source.
- The notification uses `DecoratedCustomViewStyle` with a custom expanded layout. The alarm screen is `AlarmScreen` in `ProminentAlertActivity`, which reads the device-protected `ReminderMirror` (so it works before first unlock).
- Backup schema is 2 (`BackupNames.SCHEMA_VERSION`). Do Cloud sends `WireReminder`, an explicit field list.
- The build's permission allow-list (`checkAlarmManifests`) fails on any permission outside the Spec 13 list.

## 3. Scope

### A. Adding, replacing and removing a photo (Add and Edit)

- A **Photo** block sits under the title in Add and Edit (not in the first-run reminder). With no photo: **Choose photo** and **Take photo**. With a photo: a 120 dp preview (tap for full size), the same two buttons, and **Remove photo**.
- **Choose photo** uses the system Photo Picker (`ActivityResultContracts.PickVisualMedia`, image only). It needs no permission on any Android version Do supports (API 26 and up: on older phones androidx falls back to the system document picker).
- **Take photo** uses `ActivityResultContracts.TakePicture` into a `FileProvider` URI in `cache/camera/`. It is shown only when a camera app exists (a `<queries>` entry for `ACTION_IMAGE_CAPTURE`), and a missing app after the tap gives a short message. The temp file is deleted as soon as it has been read.
- Nothing is final until Save. A photo added in the form and then replaced or removed is deleted at once. The photo the reminder already had is kept until Save, so backing out of Edit loses nothing.
- A photo that is on the row but whose file is gone (for example after a restore from Android backup) shows "This photo is no longer on this phone" with Remove. Cards and notifications simply show nothing for it.

### B. Share an image to Do

- `ShareActivity` also takes `ACTION_SEND` with `image/*`: one image only. Not multiple images, not video, not other file types.
- It opens the same sheet with a small preview. Shared text, if any, becomes the title as now (links are kept, dates parsed as now). With no text the title is empty and **Save stays off until the person types one**: Do never writes a title from the picture.
- The picture is stored when the sheet opens (so rotation does not store it twice). Cancel, or **Remove photo**, deletes that stored copy. Over the free limit the paywall shows first, as for text.
- The reminder saves with the SHARE source and the sending app as `sourceId`, as for text.

### C. The photo file

- Stored in app-private `files/photos/` under a random name (32 hex digits and `.jpg`) that is never derived from the title or the picture. `PhotoNames.isValid` is checked on every read, so a name from the database or a backup can never be a path.
- Every photo goes through one pipeline (`PhotoStore.process`): decode a reduced copy (never the full 48 MP bitmap), apply the EXIF orientation to the pixels, cut the long edge to **1600 px** (never scaled up), draw on white if the source had transparency, and re-encode as **JPEG at quality 85**. A fresh JPEG carries no metadata, so EXIF, GPS, camera and time details are gone. No orientation tag is left to apply twice.
- Limits: sources over 64 MB or 20,000 px on an edge are refused ("Could not add that photo"). Anything that is not a picture is refused.
- Android cloud backup does not include `files/photos` (Auto Backup stops at 25 MB and a big photo set would stop the database backing up too). A phone-to-phone transfer does include it. Do's own backup file includes photos (section G).

### D. Where it shows

- **Cards (Today and All):** a 56 dp rounded thumbnail between the text and the Done button. Tap opens the full photo over everything; Close or a tap anywhere goes back. Done reminders keep their thumbnail.
- **Notification:** when the reminder has a photo the notification uses `BigPictureStyle` (the picture, the title, the due line) with a small large icon when collapsed. That style replaces the custom expanded layout, so for these notifications **Done, +10 min, Later and Stop sound** are the standard action row instead of buttons inside the card. Reminders without a photo are unchanged. The photo file name is kept in the device-protected mirror; the file is in credential storage, so a fire **before first unlock** posts the normal notification and the photo appears the next time it is re-posted after unlock.
- **Alarm screen (Alarm level):** a 160 dp photo above Done, tap for full size.

### E. Lifetime

- **Soft delete keeps the file**, so Undo and the 30-day restore still show the photo.
- **Purge deletes it**: when `purgeLocked` removes a soft-deleted row, its photo file goes with it.
- **Replacing or removing the photo** in Edit deletes the old file after the row is saved.
- **Repeats keep it**: a repeating reminder advances to its next time with the same photo. A finished reminder keeps its photo.
- **Replace-all import** deletes the old rows' files. **Merge import** never takes a local photo away when the file has none, and deletes the local file if the file brings a different one.
- **Sweep:** on every reschedule, files in `files/photos` that no row (soft-deleted ones included) names, and that are over 24 hours old, are deleted. That catches a cancelled form or a failed save.

### F. Do Cloud

Photos are not synced. A reminder with a photo syncs exactly as before (`WireReminder` has no photo field; comment in `CloudInbox.wire`). The photo stays on the phone.

### G. Backup (Do's own file)

- Backup schema goes **2 to 3** (`BackupNames.SCHEMA_VERSION`). Files of schema 1 and 2 still import (no photo key). A file newer than 3 is refused, as before.
- A reminder with a photo writes an optional `photoJpeg` key: the stored JPEG as standard Base64. Reminders without a photo write no key.
- On import the Base64 is decoded and run through the same pipeline again under a new file name (a file is untrusted). A wrong type, bad Base64 or a non-picture means that reminder imports **without** a photo; the reminder itself always imports. A photo missing on this phone at export time is left out the same way.
- Budget: photos past 24 million Base64 characters in one file (about 60 typical photos) are left out, reminders are not. The import limit stays 32 MB. This keeps writing and reading inside the phone's memory.
- `photoName` is not written to the file (it is a local file name).

### H. Accessibility

- Every photo has the content description **"Photo for <title>"** (cards, the full-size view, the alarm screen, the form preview). When the title is blank (the share preview of a picture with no text yet), the word "Photo" stands in for the title.
- Buttons are at least 48 dp. Tapping a thumbnail has the click label "View full size". Close has a text label.

## 4. Data and schema

- `Reminder.photoName TEXT NULL`. Room **7**. Migration 6 to 7 is `ALTER TABLE reminder ADD COLUMN photoName TEXT`, null for every existing row, no backfill. `schemas/.../7.json` is exported.
- `MirrorEntry.photo` (optional in the mirror JSON; older mirror files read as no photo).
- `ReminderCommands.add(..., photoName)` and `update(..., photo: PhotoEdit)` where `PhotoEdit` is `Keep` or `Set(name or null)`. An edit that only changes the photo is a saved edit (version and `updatedAt` go up, one EDITED event).

## 5. Out of scope, with reasons

- **More than one photo, video, drawing on a photo.** Not asked for.
- **Reading the picture** (a suggested title, OCR, labels). Tim ruled it out: no AI or ML here. An assistant can do that and hand Do the text.
- **Syncing photos through Do Cloud.** Photos would be personal files held on a server. Needs its own decision on storage, size and privacy.
- **Photos in Android cloud backup.** Quota risk to the database backup.
- **Share several images at once.** One photo per reminder.
- **A photo in the quick-add widget or tile.** Add and Share cover it.

## 6. Acceptance tests

Unit tests in CI (all in `app/src/test`):

1. `PhotoMathTest`: fit (large, small, thin), sample size, all eight EXIF orientations, size swap on a quarter turn, refused sizes, name rules.
2. `PhotoStoreTest` (Robolectric): downscale to 1600 on the long edge, small not scaled up, JPEG out, PNG becomes JPEG, orientations 2, 3, 6 and 8 applied to real pixels, rotated large photo, **EXIF including GPS and camera make stripped**, non-pictures refused, delete and path-name safety, sweep.
3. `PhotoBackupTest`: schema is 3 and 1 and 2 still decode, round trip with and without a photo, no key without a photo, old file imports, missing photo on export, bad photo on import, wrong-typed key, budget, replace-all deletes old files, merge keeps or swaps the local photo.
4. `PhotoRemindersTest`: add stores the name and the exact title, invalid names refused, edit keep or replace or remove, same photo is no change, soft delete keeps the file and Undo restores it, **purge deletes the file**, sweep gets the referenced set, done and repeat keep the photo, old mirror file reads.
5. `PhotoShareTest`: image share intent, other shares, text with an image, saving with a photo keeps title and SHARE source, blank title is refused.
6. `PhotoRenderTest`: thumbnail with "Photo for Fix this", full-size open and close, no photo and missing file draw nothing, alarm screen photo, form block (Choose, Take only with a camera app, Remove keeps the original file until Save and deletes one added in the form, missing photo message).
7. `PhotoMigrationTest`: 6 to 7 on a SQLite database, `7.json` matches, container registers it.
8. `PhotoManifestTest`: no camera, storage, media or microphone permission, private FileProvider limited to `cache/camera`, Share takes `image/*` and nothing more, Auto Backup leaves photos out.

On the phone (Tim): add a reminder with Choose photo and with Take photo; share a photo from the gallery; check the notification, the card thumbnail, the full-size view, the alarm screen; delete and Undo; backup and restore. **NOT RUN on a phone by the builder.**

## 7. Play policy and data safety

- **No new permissions.** The photo picker and the camera app do the reading and writing, so Do declares no `CAMERA`, `READ_MEDIA_*` or `READ_EXTERNAL_STORAGE`, and the Photo and video permissions declaration does not apply. The manifest gains a `<queries>` entry, a private `FileProvider` and an `image/*` Share filter.
- **Data safety:** photos are processed and stored on the phone only. They are not sent to Do, Do Cloud, an assistant or any SDK, so they are not "collected" or "shared". Section 4 of `docs/play/listing-plan.md` is updated with the row and the reasoning. The final answer is Tim's, against the live form (not checked today).
- **Privacy copy** (website, policy): one line is needed, "Photos you add to a reminder stay on your phone." The website is Claude's; flagged for the privacy page.
- **Copy rules:** no ADHD, body doubling or medical claims in any new string.

## 8. Calls made, so they can be walked back

1. **Share opens the existing sheet**, not the full Add screen, so the sender stays on screen as for text. It has the time chips and a title box.
2. **A picture with no text needs a typed title.** Never derive one.
3. **BigPictureStyle replaces the custom expanded notification layout** for photo reminders only. The custom layout cannot be combined with the picture.
4. **Soft delete keeps the file, purge removes it.** A reminder deleted for 30 days still holds its photo on the phone, as it holds its text.
5. **Photos travel in Do's backup file as Base64 JPEG** with a size budget, rather than a zip, so the file stays one JSON document and older readers' rules do not change.
6. **Android cloud backup skips photos** (quota), device transfer includes them.
7. **Re-encode on import**, so a hand-edited backup cannot put an unprocessed or hostile file into storage.

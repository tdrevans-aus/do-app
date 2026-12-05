# Do logo: Gemini prompt

Paste the block under "Prompt to paste" into Gemini as one request. Ask for still images, not video. Generate a 16:9 or square sheet first, then you can crop individual marks.

These are concepts only. AI image tools are good for direction and messy as final files. Once Tim picks one, Claude should redraw it as a clean SVG (and the app icon set) from the chosen still.

Four rough concepts are already in [`concepts/`](concepts/), as a starting point, not finished art:

1. `01-dark-tile.jpg`: the current dark "Do" tile, refined, with the accent dot.
2. `02-tick.jpg`: a white tick on the accent colour, with "Do" under it.
3. `03-nudge.jpg`: a pulse or target motif above "Do" on the dark tile.
4. `04-bell-wordmark.jpg`: a calm white bell on the dark tile, next to a "Do" wordmark.

## Constraints (read these before you paste)

- Brand personality: calm, dependable, warm, with a little persistent nag. Never anxious, never clinical, never loud.
- Colours to stay inside: ink `#111827`, ground `#F7F8FA`, white `#FFFFFF`, accent `#C2391B`. Do not use the current Android launcher green `#1B4D3E`.
- The only text allowed is the word "Do". No tagline, no "Reminders", no "app", no store badges.
- Flat, simple, vector-like. Solid colour, no gradients, no shadows, no gloss, no mockups, no phones, no keyboards, no kitchen scenes, no people.
- Plain background: solid `#F7F8FA` or solid white.
- The mark must still read at 16px (favicon), inside an Android adaptive-icon safe zone (the centre 66 dp of a 108 dp canvas), and as a 1024px iOS icon with no transparency.
- A single-colour version must work (one ink on a blank ground, and the reverse).

## Named directions

Ask Gemini for 6 to 10 concepts so there is variety, and include at least one of each of these four directions:

1. **Dark tile, refined.** The mark the website already almost has: a rounded-square `#111827` tile, white "Do" in a bold geometric sans (think Space Grotesk), optional small `#C2391B` reminder dot. Explore with and without the dot, and a tight wordmark lockup beside the tile.
2. **Tick or check.** A simple tick meaning "done", not a clipboard, not a medical cross, not a shield. Accent on ink, or white on accent. "Do" may sit under the tick or form part of it.
3. **Gentle tap or nudge.** A fingertip, a soft concentric pulse, or a small repeated tap, suggesting a calm reminder that comes back. Not a siren, not a bursting notification, not a target sight.
4. **Calm bell plus wordmark.** A simpler, friendlier bell than the current Android launcher icon, on the dark tile, locked up with "Do". Keep it quiet. No ringing lines, no exclamation.

Other simple ideas are welcome if they stay inside the constraints (a monogram "D", a small stacked lockup, a reversed white tile). Reject anything busy, 3D, or illustrative.

## Prompt to paste

```
Design 8 logo concepts for a mobile app called Do. Do is a calm, dependable, warm reminder app with a little persistent nag. It helps a busy parent who is holding fifty things in their head. The feeling is relief, not anxiety and not a medical or therapy product.

Deliver a single flat sheet of 8 distinct concepts on a plain solid off-white background (#F7F8FA). No mockups, no phones, no devices, no people, no scenes, no shadows, no gradients, no gloss, no photorealism. Vector-like, simple, geometric.

Each concept should include an app-icon mark and, where it helps, a short wordmark. The only text allowed anywhere is the word "Do". No tagline, no slogan, no "Remind", no "app", no store badges.

Stay inside this palette only: dark ink #111827, white #FFFFFF, off-white #F7F8FA, accent orange-red #C2391B. Do not use green. Do not introduce new brand colours.

Include at least one concept in each of these four directions:
1. Dark tile refined: a rounded-square #111827 tile with white "Do" in a bold geometric sans-serif (similar to Space Grotesk). Optionally a small solid #C2391B reminder dot in a corner. Also show a lockup with the tile beside the word "Do".
2. Tick or check: a simple, slightly rounded tick meaning done. Not a clipboard, not a medical cross, not a shield. White on #C2391B, or #C2391B on #111827. "Do" may sit under the tick or be integrated as a monogram.
3. Gentle tap or nudge: a fingertip, a soft concentric pulse of two or three rings, or a small repeated tap. This is a calm reminder that comes back, not a siren, not a bursting notification bell, not a gun or target sight.
4. Calm bell and wordmark: a simple friendly bell silhouette on the dark tile, locked up with the word "Do". Quiet, no ringing motion lines, no exclamation mark.

Also include a single-colour (ink-only) version of your strongest concept, and a reversed white-on-ink version of the same, so I can judge whether it works as a monochrome and themed app icon.

The mark must remain legible if shrunk to 16 pixels, must sit comfortably in the centre two-thirds of a square (for Android adaptive icons), and must work as a 1024-pixel app icon with no transparency and no baked-in rounded-corner mask.

Label each concept with a small number only (1, 2, 3...), not a title sentence. Leave generous space between concepts.
```

## After you have a take you like

Drop the sheet into the Do chat, or save it in Downloads on the PC with "do-logo" in the name. The chosen concept still needs a clean SVG redraw before it goes into the app, the favicon, or the stores.

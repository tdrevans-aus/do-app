# Do brand brief

**Date:** 5 Dec 2026 (AWST)
**Status:** Foundation for Tim's pick. This PR does not change app or website code.
**Tokens:** [`tokens.json`](tokens.json)
**Logo concepts:** [`logo-gemini-prompt.md`](logo-gemini-prompt.md) and roughs in [`concepts/`](concepts/)

## 1. Purpose

Do is a nag-until-done reminder app for Android and iPhone (both in v1, launching on Google Play and the App Store together). It rings on time, gets through when it matters, and keeps nagging until the person marks the reminder done.

Three ways work goes in: the person types it (including by voice), an AI assistant hands it over, or Do suggests it from Stuff You Should Do, a catalogue of life maintenance people forget. One thing comes out: a reminder that does not give up.

The brand should feel like relief: your head is holding fifty things, and Do takes them. It is a subscription product (Unlimited is A$3.99 for the first year, then A$9.99 a year). Sponsored and "Book it" links may appear on catalogue items in v1. They are clearly labelled, never on nag, alert, notification or alarm screens, and paid users can hide them. The Play listing declares that the app contains ads. Never promise "no ads" or "ad-free".

## 2. Audience

The face of the brand, matching the live site hero and the hero-video brief, is a busy US mum about 40 to 45, holding fifty things in her head. She wants relief, not another system to manage. She should think "that's me", then feel the weight lift.

The product strategy also names busy parents more broadly, people whose phone is their memory, and a secondary user who already plans with an AI assistant and wants what it sets to actually reach them. Marketing can speak to those people. It should still sound like it is talking to one person, not a committee.

## 3. Personality

Calm, dependable and warm, with a little persistent nag. Do is the friend who texts again, not the siren in the hallway.

- Quietly sure of itself. Short sentences. No shouting typography, no urgency theatre in the everyday UI.
- The nag is loyal, not anxious. Red is for "this is overdue or needs a decision now", not for decoration.
- Human and ordinary. Lived-in kitchen, not a wellness retreat. No glossy hustle.

Never anxious, never clinical, never cute at someone's expense.

## 4. Voice and copy rules

This file is in Australian English, like other internal docs.

**User-facing copy is US English.** That covers the app, the website, the catalogue, and store listings, as decided on 2 Dec 2026 and recorded again in the Play listing plan on 3 Dec 2026. Write "tires", "color", "organize", "checkups", "driver's license". Internal documents stay in Australian English.

**Lines already in use (do not rewrite lightly):**

- Site tagline, next to the hero mark: "The reminder app that won't let you forget"
- Hero headline: "Your head is holding fifty things at once."
- Strategy one-liner (also used as the site document title pattern): "Do. It won't let you forget."

**Do not, in any user-facing copy:**

- Mention ADHD, body doubling, therapy, diagnosis, treatment, or any medical claim.
- Imply Do is a health, mental-health or accessibility treatment.
- Promise that Do will change how someone's brain works.
- Use fear, shame or "you are failing" to sell the nag.
- Promise "no ads" or "ad-free".

The product strategy still lists "people with ADHD or similar" as a proposed audience for research. That is an internal note, not a line for the site, the stores or the app.

Tone: plain words, second person, short. Wit is fine if it stays kind. No jargon, no startup slogans, no exclamation marks in body copy unless the person is celebrating a done reminder.

## 5. Current state (inventoried 5 Dec 2026)

Nothing below is invented. Values are copied from the files named.

### 5.1 Website (`web/assets/site.css`, plus the favicon and share image)

`:root` tokens:

| Token | Hex or value |
| --- | --- |
| `--ink` | `#111827` |
| `--ink-2` | `#374151` |
| `--muted` | `#4B5563` |
| `--bg` | `#F7F8FA` |
| `--card` | `#FFFFFF` |
| `--line` | `#E3E6EB` |
| `--line-2` | `#C9CED6` |
| `--soft` | `#EEF0F3` |
| `--accent` | `#C2391B` |
| `--amber` | `#7A3E0B` |
| `--amber-bg` | `#FCEFD9` |
| `--amber-ink` | `#5C2E06` |
| `--amber-line` | `#E8C99A` |
| `--blue` | `#1E4FA0` |
| `--blue-bg` | `#E8EFFB` |
| `--blue-ink` | `#1E3A6E` |
| `--blue-line` | `#A9BEDF` |
| `--on-dark` | `#D1D5DB` |
| `--display` | `'Space Grotesk', Inter, system-ui, sans-serif` |
| `--body` | `Inter, system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif` |

Self-hosted files, copied at build time from `@fontsource/inter` and `@fontsource/space-grotesk`: Inter 400, 500, 600 and Space Grotesk 500, 700, all latin normal woff2.

Hard-coded extras in the same stylesheet (not in `:root`): button hover `#1F2937` (dark buttons) and `#A82F14` (accent buttons); on-dark button border and placeholder text `#6B7280`; marketing phone shell `#1F2430` / screen `#2B3240`; nag action border and some field borders `#D5D8DE`; theme-color and many on-ink surfaces use `--ink`; iPhone badge placeholder `#000000` / `#A6A6A6`; form error `#8A1F0E` on `#FDECEA`; video frame `#000000`. Catalogue strip area colours are listed in `tokens.json`.

There is no website dark-theme palette. The only `.dark` rule is a white focus ring.

**Logo and wordmark on the web, three different treatments:**

1. Header: the word "Do" only, Space Grotesk 700 at 26px, in `--ink`. No tile.
2. Hero mark (`.app-mark`): 48 by 48px tile, 12px radius, background `--ink` (`#111827`), white "Do" in Space Grotesk 700 at 22px. No accent dot.
3. Favicon (`web/src/build.js`): 64 by 64 SVG, rounded rect `rx="14"`, fill `#111827`, the word "Do" in Arial or Helvetica 700, white, plus a `#C2391B` circle at top right. This is the "dark Do tile" with a reminder dot.
4. Social image (`web/scripts/og-image.js`): inverted tile, 84px, radius 20px, white background, ink "Do" in Space Grotesk 700, `#C2391B` dot, sitting on an `#111827` canvas. The wordmark next to it currently says "Reminders for Android".

### 5.2 App (`DoLook.kt`, `colors.xml`, launcher drawables, widgets)

There is no `ui/theme/Color.kt`. Colour and type live in `app/src/main/java/com/evansappstudio/doapp/ui/DoLook.kt` (`DoPalette` and `DoLook.typography`).

**Light (`DoPalette.Light`):**

| Role | Hex |
| --- | --- |
| ground | `#F7F8FA` |
| ink | `#111827` |
| secondary | `#4B5563` |
| surface | `#FFFFFF` |
| line | `#E5E7EB` |
| alarm | `#C2391B` |
| onAlarm | `#FFFFFF` |
| catalogueInk | `#7A3E0B` |
| catalogueGround | `#FCEFD9` |
| assistantInk | `#1E4FA0` |
| assistantGround | `#E8EFFB` |
| youInk | `#374151` |
| youGround | `#EEF0F3` |

**Dark (`DoPalette.Dark`), also used as the night window background `#FF0F1115` in `values-night/themes.xml`:**

| Role | Hex |
| --- | --- |
| ground | `#0F1115` |
| ink | `#F3F4F6` |
| secondary | `#B4BAC4` |
| surface | `#1A1D23` |
| line | `#2E333B` |
| alarm | `#FF8A6B` |
| onAlarm | `#2A0A02` |
| catalogueInk | `#F7C98A` |
| catalogueGround | `#3A2610` |
| assistantInk | `#A9C4F5` |
| assistantGround | `#16284A` |
| youInk | `#D1D5DB` |
| youGround | `#2A2E36` |

**Type:** the design pass asked for Space Grotesk and Inter. The app comment in `DoLook.kt` says those would need the downloadable-fonts dependency, so headings and body both use `FontFamily.SansSerif` (the system sans). Heading sizes are 26 / 22 / 17 / 15 sp, body 16 / 14 / 13 sp, labels 15 / 12 sp, with slightly tight tracking on the larger headings.

**Shape:** chips 6dp, photo thumbs 8dp, most cards and buttons 12dp, some catalogue cards 14dp, the Done button 24dp, one sheet 20dp. Minimum touch target is 48dp (Spec 14).

**Launcher icon:** adaptive icon, foreground a white notification-bell vector on a 108dp canvas (`ic_launcher_foreground.xml`, fill `#FFFFFF`), background colour `#1B4D3E`. No monochrome or themed layer (Android 13+). No density-specific raster mipmaps, only the anydpi-v26 adaptive XML. Shortcuts use ink `#111827`. Notification action blue `#174EA6` on `#E8F0FE`. A critical label `#B00020` exists in `colors.xml` and is not part of `DoPalette`.

**Widgets** (`DoWidgets.kt`) reuse the light ink, ground and alarm values, but dark mode is a parallel palette: background and surface `#111827`, variant `#1F2937`, secondary and on-variant `#C7CCD4`, error `#FF8A70`, on-error `#111827`. That is not `DoPalette.Dark`.

### 5.3 Design pass (27 Nov 2026)

`docs/design/DESIGN-PASS-1.md` already set the look this inventory confirms: Space Grotesk and Inter; ground `#F7F8FA`, ink `#111827`, secondary `#4B5563`; one alarm colour `#C2391B` for overdue, nagging and the purchase button; catalogue chip `#7A3E0B` on `#FCEFD9`; assistant chip `#1E4FA0` on `#E8EFFB`.

## 6. Mismatches between app and web

1. **The icon is not the same brand.** The website's recognisable mark is a dark `#111827` tile with white "Do" (sometimes with a `#C2391B` dot). The installed app icon is a white bell on forest green `#1B4D3E`, a colour that appears nowhere else in the product. The favicon also draws "Do" in Arial or Helvetica, not Space Grotesk.
2. **The website mark is inconsistent with itself.** Header is a word only; hero tile has no dot; favicon has a dot and a different font; the OG image inverts the tile and still says "Reminders for Android" even though iPhone is in v1.
3. **Type is not shared.** The site ships Space Grotesk and Inter. The app uses the system sans.
4. **Line colour drifts by two hex digits:** web `--line` is `#E3E6EB`, app and light widgets use `#E5E7EB`.
5. **The site has no dark theme.** The app and the widgets do, and those two dark palettes do not match each other (see 5.2).
6. **Accent means two things.** On the web, `#C2391B` is a general accent (links, eyebrows, some buttons). In the app, the same colour is reserved for overdue, nagging and the buy button. Design pass 1 said red should always mean "act now".
7. **Touch targets:** site buttons are 44px; the app minimum is 48dp.
8. **Widgets and notifications** carry one-off colours (`#FF8A70`, `#174EA6`, `#B00020`) outside the shared tokens.

## 7. Proposed palette

Keep what already works. Do not add a new brand colour. The forest green launcher background is not part of the brand and should be replaced when the icon is redrawn.

Canonical light values follow the shared design-pass colours. The one unification is **line: `#E5E7EB`** (already in the app and the light widget). The website's `#E3E6EB` is visually the same role and should move to `#E5E7EB` when the site reads `tokens.json`. Canonical dark values are `DoPalette.Dark`, which is already contrast-tested in the app. Widgets should move onto that palette rather than keep a second dark scheme.

`#C2391B` stays the brand accent and the light-mode alarm. On the website, keep it for primary "Get Do" and similar acts, not for large areas of body text. In the app, keep reserving it for overdue, nagging and purchase. On dark surfaces, do not use `#C2391B` as text: it is only 3.50:1 on `#0F1115` and 3.13:1 on `#1A1D23`, so it fails WCAG AA for normal text. Use the dark alarm `#FF8A6B` instead.

Contrast below is WCAG 2.1, using the same relative-luminance formula as `DoContrast` in `DoLook.kt` (channel threshold 0.03928). AA normal text needs 4.5:1, AA large text 3:1, AAA normal 7:1.

| Role | Light | Dark | Light contrast (normal text) | Dark contrast (normal text) |
| --- | --- | --- | --- | --- |
| Ground | `#F7F8FA` | `#0F1115` | n/a | n/a |
| Surface / card | `#FFFFFF` | `#1A1D23` | n/a | n/a |
| Ink | `#111827` | `#F3F4F6` | 16.69:1 on ground, 17.74:1 on surface (AAA) | 17.17:1 on ground, 15.34:1 on surface (AAA) |
| Ink subtle (`ink-2` / you ink) | `#374151` | `#D1D5DB` | 9.70:1 on ground (AAA) | you chip 9.24:1 (AAA) |
| Muted / secondary | `#4B5563` | `#B4BAC4` | 7.11:1 on ground, 7.56:1 on surface (AAA) | 9.68:1 on ground, 8.65:1 on surface (AAA) |
| Line | `#E5E7EB` | `#2E333B` | Hairline only, not text | Hairline only |
| Accent / light alarm | `#C2391B` | use `#FF8A6B` for text | 5.07:1 on ground, 5.39:1 on surface; white on accent 5.39:1 (AA, not AAA) | Light accent fails AA on dark grounds; dark alarm is 8.19:1 on ground, 7.32:1 on surface (AAA). Dark on-alarm `#2A0A02` on `#FF8A6B` is 7.96:1 (AAA) |
| Catalogue chip | `#7A3E0B` on `#FCEFD9` | `#F7C98A` on `#3A2610` | 7.33:1 (AAA) | 9.34:1 (AAA) |
| Assistant chip | `#1E4FA0` on `#E8EFFB` | `#A9C4F5` on `#16284A` | 6.78:1 (AA, not AAA) | 8.28:1 (AAA) |
| You / soft chip | `#374151` on `#EEF0F3` | `#D1D5DB` on `#2A2E36` | 9.03:1 (AAA) | 9.24:1 (AAA) |
| Accent hover (web buttons) | `#A82F14` | n/a | White on hover 6.81:1 (AA) | n/a |
| Ink hover (web dark buttons) | `#1F2937` | n/a | White on ink is 17.74:1 (AAA) | n/a |

Placeholder grey `#6B7280` on `#F7F8FA` is 4.55:1, which only just passes AA. Prefer muted `#4B5563` for any text that must stay readable, and keep `#6B7280` for placeholders only.

Area colours for the Stuff You Should Do strip (website only today) all pass AA on their own backgrounds. They are recorded in `tokens.json` and are not used as the core brand palette. Dark-mode area colours have not been designed, so they are not invented here.

## 8. Type

- **Display and headings:** Space Grotesk, weights 500 and 700. This is already the website `--display` font.
- **Body, UI, labels:** Inter, weights 400, 500 and 600. This is already the website `--body` font.
- **App:** adopt the same two families, replacing `FontFamily.SansSerif`, when the theme is wired to these tokens. Until then the system sans remains a documented stand-in, not the brand.
- **Favicon and any logo word:** Space Grotesk 700, never Arial or Helvetica, once the mark is redrawn as a vector.
- **Sizes:** keep the current scales (site: hero clamp 40-64px, body 17px, lede 18-20px; app: the `DoLook.typography` sizes above). Do not invent a third scale.
- **Tracking:** slightly tight on large headings, as the app already does. Body stays open, line-height about 1.5 to 1.6.

## 9. Shape

A 4px base. Current radii in use, proposed as tokens:

| Token | Value | Used for |
| --- | --- | --- |
| `radius.xs` | 6 | Chips and tags |
| `radius.sm` | 8 | Tight thumbs, small controls |
| `radius.md` | 12 | Default buttons and app cards |
| `radius.lg` | 16 | Website cards, larger panels |
| `radius.xl` | 24 | Pills such as the Done button; large device corners sit above this |
| `radius.device` | 36 | Marketing phone bezel |
| `radius.pill` | 999 | Full pills |

Spacing token scale, from sizes already in heavy use: 4, 8, 12, 16, 24, 32, 48. The site also uses 6, 10, 14, 18 and 20; treat those as allowed exceptions, not a second scale. App touch targets stay 48dp. Website controls already meet 44px; moving primary buttons to 48px is optional polish when the site adopts the tokens.

## 10. Iconography

UI icons should stay simple, flat and a little rounded: one weight, no skeuomorphism, no emoji as icons. In the app they are mostly white or ink glyphs (delete, mic, shortcuts, notification stat). Catalogue areas may keep their colour chips, but do not rely on colour alone.

The launcher bell can remain a motif if Tim picks that direction. It is not the current brand mark on the website, so it should only appear as a chosen logo, not as a second unofficial icon.

## 11. Logo requirements

A final mark is not chosen in this PR. When it is, it must work in all of these forms:

- **Favicon at 16px.** The word "Do" or a very simple mark must still read. Fine dots and thin strokes will vanish.
- **Android adaptive icon.** Design on a 108 by 108 dp canvas. Keep the mark inside the 66 dp safe zone in the centre (the system may crop to a circle, squircle or rounded square). Provide a foreground and a background. Add a monochrome layer for Android 13 themed icons (single colour, no gradients, no anti-brand colours baked in).
- **iOS 1024px App Store icon.** No transparency, no rounded-corner mask in the file (Apple applies the mask). No baked-in shadows that fight the mask.
- **Single-colour / monochrome.** A one-ink version for official stamps, notifications and the themed Android icon, plus a reversed (white) version for dark and on-accent grounds.
- **Wordmark.** "Do" in Space Grotesk 700, with a clear lockup next to the mark and a stacked lockup for tight widths.
- **Clear space and contrast.** Do not put the dark tile on a dark ground without a light keyline. Do not put small "Do" lettering in `#C2391B` on `#0F1115`.

Avoid: readable text other than "Do", slogans in the icon, photographs, the forest green `#1B4D3E` unless Tim explicitly keeps it, and any medical or therapy cross.

## 12. Do and don't

**Do**

- Use the shared ink, ground, accent and chip colours on both the site and the app.
- Let red mean something that needs action.
- Speak in US English to users, Australian English in the repo docs.
- Label sponsored links clearly, and never put them on a nag screen.
- Keep layouts calm, with room to breathe, especially the left side of marketing heroes (the video brief already asks for this).
- Test text contrast at 4.5:1 or better before adding a new pair.

**Don't**

- Invent a second palette for widgets, notifications or dark mode.
- Use ADHD, body doubling, medical or therapy language in anything a user sees.
- Promise "no ads".
- Set body text in `#C2391B` on a dark surface.
- Draw a new logo that only works at large sizes, or that bakes in rounded corners for iOS.
- Change `web/` or app theme code in the same PR as a brand decision. Adopt tokens in follow-up work after Tim picks a mark.

## 13. How the tokens should be consumed

See the `notes` field in [`tokens.json`](tokens.json). In short: the website maps the file to CSS custom properties on `:root` and a dark class or `prefers-color-scheme`; the app maps it into `DoPalette` and `DoLook.typography` (and the widget colour scheme). This PR only adds the files. It does not edit `web/` or the app.

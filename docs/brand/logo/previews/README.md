# Adaptive icon previews

Rendered from the fixed foreground (scale 0.327, translate 14.76). The tick tip's outer edge, including the round cap, is 31.50dp from the 108dp centre (was 40.46dp at Gemini's original scale 0.42). The 33dp safe circle and 36dp visible circle are drawn on `adaptive-guides.png` (green and blue).

- `adaptive-circle.png`: 72dp circular mask, as many launchers crop it.
- `adaptive-squircle.png`: 72dp rounded square (18dp corners), as a squircle-style crop.
- `adaptive-small-48.png` and `adaptive-small-96.png`: the circle-masked icon at about 48dp, and the same at 2x, to check it still reads.
- `adaptive-guides.png`: unmasked 108dp canvas with the safe and visible circles.

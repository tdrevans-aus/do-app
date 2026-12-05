# Makes do-lockup.svg from do-icon.svg and do-wordmark.svg, so the lockup never drifts from them.
# Usage: python3 docs/brand/logo/make-lockup.py
import re
from pathlib import Path

HERE = Path(__file__).parent
icon = (HERE / 'do-icon.svg').read_text()
wm = (HERE / 'do-wordmark.svg').read_text()
inner = lambda s: re.sub(r'(?s)^.*?</title>\s*', '', s).rsplit('</svg>', 1)[0].strip()

# The tile is rounded in the lockup (rx 112 of 512, about 22%), as the app icon looks on a phone and
# the same as the favicon. do-icon.svg itself stays square: iOS applies its own mask.
RADIUS = 112
icon = icon.replace('<rect width="512" height="512"', f'<rect width="512" height="512" rx="{RADIUS}"', 1)

# The tile is 512 tall at x 0. The wordmark (viewBox 40 100 670 560) is scaled so the D is about
# 62% of the tile, 150 units to its right, and nudged down a little because the underline is light.
k = 0.78
wx = 512 + 150 - 40 * k
wy = 256 - 380 * k + 16
width = round(512 + 150 + 670 * k)
(HERE / 'do-lockup.svg').write_text(f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} 512" width="{width}" height="512" role="img" aria-labelledby="t">
  <title id="t">Do</title>
  <!-- Lockup: do-icon.svg plus do-wordmark.svg, made from them by make-lockup.py. Edit those, then run it again. -->
  <g>
  {inner(icon)}
  </g>
  <g transform="translate({wx:.1f} {wy:.1f}) scale({k})">
  {inner(wm)}
  </g>
</svg>
''')

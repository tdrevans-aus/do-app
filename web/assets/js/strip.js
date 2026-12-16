// The home page strip of every catalogue job (landing redesign). It drifts slowly sideways.
// It stops while visitors point at it, touch it, scroll it with a wheel or keys, or tab into
// it (no pause button: Tim, 5 Dec 2026). With reduced motion it never moves; it is still a
// plain list you can scroll. Without JavaScript it is the same scrollable list.

const SPEED = 28; // pixels a second
const RESUME_AFTER = 4000; // ms after the visitor last touched or scrolled it

export function initStrip(root = document) {
  const strip = root.querySelector('[data-strip]');
  const track = root.querySelector('[data-strip-track]');
  const list = root.querySelector('[data-strip-list]');
  if (!strip || !track || !list) return null;
  const reduced = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  const state = { hover: false, focus: false, offscreen: false, touchedAt: 0 };
  const touched = () => { state.touchedAt = Date.now(); };
  // The right-edge arrow is the cue that the row continues. It scrolls about one card.
  // Hidden in the HTML so a page without this script does not show a button that does nothing.
  const next = root.querySelector('[data-strip-next]');
  if (next) {
    next.hidden = false;
    next.addEventListener('pointerenter', () => { state.hover = true; });
    next.addEventListener('pointerleave', () => { state.hover = false; });
    next.addEventListener('click', () => {
      touched();
      strip.scrollBy({ left: 232, behavior: reduced ? 'auto' : 'smooth' });
    });
  }
  if (reduced) return { moving: () => false };

  // A second copy, hidden from screen readers and the keyboard, makes the loop seamless.
  const copy = list.cloneNode(true);
  copy.removeAttribute('data-strip-list');
  copy.setAttribute('aria-hidden', 'true');
  copy.setAttribute('inert', '');
  track.appendChild(copy);
  strip.classList.add('strip-moving');

  let pos = strip.scrollLeft;
  let last = 0;

  strip.addEventListener('pointerenter', () => { state.hover = true; });
  strip.addEventListener('pointerleave', () => { state.hover = false; });
  strip.addEventListener('focusin', () => { state.focus = true; });
  strip.addEventListener('focusout', () => { state.focus = false; });
  for (const e of ['pointerdown', 'wheel', 'touchstart', 'keydown']) strip.addEventListener(e, touched, { passive: true });
  if ('IntersectionObserver' in window) {
    new IntersectionObserver((entries) => { state.offscreen = !entries[0].isIntersecting; }).observe(strip);
  }

  const moving = () => !state.hover && !state.focus && !state.offscreen
    && !document.hidden && Date.now() - state.touchedAt > RESUME_AFTER;

  function frame(t) {
    const dt = last ? Math.min(t - last, 100) / 1000 : 0;
    last = t;
    if (moving()) {
      if (Math.abs(strip.scrollLeft - pos) > 2) pos = strip.scrollLeft; // the visitor scrolled
      pos += SPEED * dt;
      const loop = copy.offsetLeft - list.offsetLeft;
      if (loop > 0 && pos >= loop) pos -= loop;
      strip.scrollLeft = pos;
    }
    requestAnimationFrame(frame);
  }
  requestAnimationFrame(frame);
  return { moving, state };
}

if (typeof document !== 'undefined') initStrip();

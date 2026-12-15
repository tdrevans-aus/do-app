// A QR code for a list link, so someone building their list on a computer can point their
// phone's camera at it instead of typing the code (Tim, 5 Dec 2026).
// Encoding is qrcode-generator (MIT, vendored at build into js/vendor/); this draws it as one SVG path.
import qrcode from './vendor/qrcode.js';

const QUIET = 4; // modules of white border, as the QR standard asks

/** An SVG string for [text]: dark modules on white, with the standard quiet zone. */
export function qrSvg(text, label) {
  const qr = qrcode(0, 'M');
  qr.addData(text, 'Byte');
  qr.make();
  const n = qr.getModuleCount();
  const size = n + QUIET * 2;
  let d = '';
  for (let r = 0; r < n; r++) {
    for (let c = 0; c < n; c++) if (qr.isDark(r, c)) d += `M${c + QUIET} ${r + QUIET}h1v1h-1z`;
  }
  const esc = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/"/g, '&quot;');
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${size} ${size}" role="img" aria-label="${esc(label)}" shape-rendering="crispEdges"><rect width="${size}" height="${size}" fill="#FFFFFF"/><path d="${d}" fill="#111827"/></svg>`;
}

/** Fills every [data-qr] on the page with a code for [url]. */
export function showQr(url, root = document) {
  for (const el of root.querySelectorAll('[data-qr]')) el.innerHTML = qrSvg(url, 'QR code for this list. Scan it with your phone camera.');
}

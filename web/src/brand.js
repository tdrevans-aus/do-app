// The locked Do logo (concept 2, docs/brand/BRAND.md section 11). The SVGs in assets/brand/ are
// copies of docs/brand/logo/ (test/brand.test.js checks they match); edit them there, then copy.
import { readFileSync } from 'node:fs';
import { raw } from './html.js';

const read = (name) => readFileSync(new URL('../assets/brand/' + name, import.meta.url), 'utf8');

/**
 * An SVG for inline use: no title, ids or comments (the link or text next to it names it), hidden
 * from screen readers, with a class for sizing.
 */
export function inlineSvg(name, className) {
  let svg = read(name);
  // Inline, the wordmark's letters take the text colour (ink on light, white on dark buttons);
  // the underline stays orange-red.
  if (name === 'do-wordmark.svg') svg = svg.replace('stroke="#111827"', 'stroke="currentColor"');
  svg = svg
    .replace(/<!--[\s\S]*?-->/g, '')
    .replace(/<title[^>]*>[\s\S]*?<\/title>/, '')
    // Only the outer <svg> tag loses its size and labels; the shapes inside keep theirs.
    .replace(/<svg\b[^>]*>/, (tag) => tag.replace(/\s(role|aria-labelledby|width|height)="[^"]*"/g, '').replace('<svg', `<svg class="${className}" aria-hidden="true" focusable="false"`))
    .replace(/>\s+</g, '><')
    .trim();
  return raw(svg);
}

/** The favicon: the icon tile with rounded corners (a browser tab shows the square as is). */
export function faviconSvg() {
  return read('do-icon.svg')
    .replace(/<!--[\s\S]*?-->/g, '')
    .replace('<rect width="512" height="512"', '<rect width="512" height="512" rx="112"')
    .replace(/>\s+</g, '><')
    .trim() + '\n';
}

/** The app name "Do" as the hand-drawn wordmark, with the plain word for screen readers. */
export function brandDoHtml() {
  return '<span class="brand-do">' + String(inlineSvg('do-wordmark.svg', 'wordmark-inline')) + '<span class="sr-only">Do</span></span>';
}

// Elements whose text is never touched: not shown as page text, or can't hold markup.
const SKIP = new Set(['head', 'title', 'script', 'style', 'svg', 'textarea', 'option', 'select', 'noscript', 'code', 'pre']);
const VOID = new Set(['area', 'base', 'br', 'col', 'embed', 'hr', 'img', 'input', 'link', 'meta', 'source', 'track', 'wbr', 'path', 'rect', 'circle', 'ellipse', 'line', 'polyline', 'polygon']);
// "Do" as a verb, not the app: "Do your tax return", "Do a water meter leak test", "Do Not Disturb".
const APP_DO = /\bDo\b(?! (?:your|a|an|the|this|it|them|not|Not Disturb)\b)/g;

/**
 * Every visible "Do" that names the app becomes the hand-drawn wordmark with the orange-red
 * underline (Tim, 5 Dec 2026). Text in the head, attributes, scripts, form fields, inline SVGs
 * and screen-reader-only text is left as it is, and so is "Do" used as a verb. Navigation (the header
 * and breadcrumbs) is marked data-plain-do and keeps plain text, so links still read as links
 * (Tim, 5 Dec 2026); the header logo already shows the wordmark.
 */
export function brandDoInPage(page) {
  const out = [];
  const stack = [];
  let skip = 0;
  const parts = page.split(/(<[^>]+>)/);
  for (const part of parts) {
    if (part.startsWith('<!--') || part.startsWith('<!')) { out.push(part); continue; }
    if (part.startsWith('</')) {
      const name = part.slice(2).replace(/[\s>].*$/s, '').toLowerCase();
      // Pop to the matching open tag.
      for (let i = stack.length - 1; i >= 0; i--) {
        if (stack[i].name === name) {
          for (const t of stack.splice(i)) if (t.skips) skip--;
          break;
        }
      }
      out.push(part);
      continue;
    }
    if (part.startsWith('<')) {
      const name = part.slice(1).replace(/[\s/>].*$/s, '').toLowerCase();
      const selfClosing = part.endsWith('/>') || VOID.has(name);
      if (!selfClosing) {
        const skips = SKIP.has(name) || /\bclass="[^"]*\bsr-only\b/.test(part) || /\baria-hidden="true"/.test(part) || /\sdata-plain-do\b/.test(part);
        stack.push({ name, skips });
        if (skips) skip++;
      }
      out.push(part);
      continue;
    }
    if (skip > 0 || !part.includes('Do')) { out.push(part); continue; }
    const branded = part.replace(APP_DO, brandDoHtml);
    // One span around the whole run of text, so a flex parent (a .btn has a gap) lays it out as
    // one piece: "Already have Do? Open it" keeps the "?" against the wordmark.
    out.push(branded === part ? part : '<span class="brand-run">' + branded + '</span>');
  }
  return out.join('');
}

/** The reverse of brandDoInPage, for checks on page wording: each wordmark "Do" back to the word. */
export function unbrandDo(page) {
  return String(page)
    .replace(/<span class="brand-do"><svg[\s\S]*?<\/svg><span class="sr-only">Do<\/span><\/span>/g, 'Do')
    .replace(/<span class="brand-run">([^<]*)<\/span>/g, '$1');
}

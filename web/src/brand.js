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
  const svg = read(name)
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

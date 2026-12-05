// Fingerprinted asset paths (launch prep). The stylesheet, browser scripts and store badges are served from
// /assets/v/<hash>/, where the hash covers all of them, so vercel.json can cache that folder
// for a year: any change to a file gives every page a new folder name. Node only.

import { createHash } from 'node:crypto';
import { readFileSync, readdirSync, statSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
// The package exports only its main file (dist/qrcode.js), so find its folder from that.
const QR_DIST = path.dirname(require.resolve('qrcode-generator'));

const WEB = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');

function files(dir) {
  return readdirSync(dir).sort().flatMap((n) => {
    const p = path.join(dir, n);
    return statSync(p).isDirectory() ? files(p) : [p];
  });
}

/** The files that go into the fingerprinted folder, as [served path inside it, source file]. */
export function fingerprintedFiles() {
  return [
    ['site.css', path.join(WEB, 'assets/site.css')],
    ...files(path.join(WEB, 'assets/js')).map((f) => ['js/' + path.relative(path.join(WEB, 'assets/js'), f).split(path.sep).join('/'), f]),
    ...files(path.join(WEB, 'src/lib')).map((f) => ['js/lib/' + path.relative(path.join(WEB, 'src/lib'), f).split(path.sep).join('/'), f]),
    // The QR code encoder (qrcode-generator, MIT), unmodified; its licence is in its header.
    ['js/vendor/qrcode.js', path.join(QR_DIST, 'qrcode.mjs')],
    // The official store badges, unmodified (Google Play and Apple).
    ...files(path.join(WEB, 'assets/badges')).map((f) => ['badges/' + path.relative(path.join(WEB, 'assets/badges'), f).split(path.sep).join('/'), f]),
  ];
}

/** The first 10 hex characters of a SHA-256 over every fingerprinted file's path and bytes. */
export function assetVersion() {
  const h = createHash('sha256');
  for (const [served, file] of fingerprintedFiles()) {
    h.update(served + '\0');
    h.update(readFileSync(file));
    h.update('\0');
  }
  return h.digest('hex').slice(0, 10);
}

export const ASSET_VERSION = assetVersion();
/** Where the stylesheet and scripts are served from, for example /assets/v/0123456789. */
export const ASSET_BASE = '/assets/v/' + ASSET_VERSION;

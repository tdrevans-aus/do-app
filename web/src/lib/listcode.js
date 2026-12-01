// The "My list" code shared by the website and the Do app.
// Implements docs/web/LIST-FORMAT.md version 1 exactly. Runs in Node and in the browser
// (no imports, no Node-only APIs).

export const FORMAT_VERSION = 1;

/** Region indexes (section 2). Append-only: index 0 is "none or unknown". */
export const REGION_INDEX = [
  null, 'AU', 'AU-WA', 'AU-NSW', 'AU-VIC', 'AU-QLD', 'AU-SA', 'AU-TAS', 'AU-ACT', 'AU-NT',
  'GB', 'US', 'NZ', 'CA', 'IE',
];

/** Area bit flags (section 2): bit 0 home ... bit 7 digital. */
export const AREA_BITS = ['home', 'renter', 'car', 'kids', 'pets', 'health', 'money', 'digital'];

export const CROCKFORD = '0123456789ABCDEFGHJKMNPQRSTVWXYZ';

export const PLAY_PACKAGE = 'com.evansappstudio.doapp';
export const SITE_ORIGIN = 'https://do.evansappstudio.co.uk';

/** CRC-8: polynomial 0x07, init 0x00, no reflection, no final xor. */
export function crc8(bytes) {
  let crc = 0;
  for (const b of bytes) {
    crc ^= b & 0xff;
    for (let i = 0; i < 8; i++) {
      crc = crc & 0x80 ? ((crc << 1) ^ 0x07) & 0xff : (crc << 1) & 0xff;
    }
  }
  return crc;
}

/** Crockford base32, most significant bit first, no padding, uppercase. */
export function base32Encode(bytes) {
  let out = '';
  let buffer = 0;
  let bits = 0;
  for (const b of bytes) {
    buffer = (buffer << 8) | (b & 0xff);
    bits += 8;
    while (bits >= 5) {
      bits -= 5;
      out += CROCKFORD[(buffer >> bits) & 31];
    }
    buffer &= (1 << bits) - 1;
  }
  if (bits > 0) out += CROCKFORD[(buffer << (5 - bits)) & 31];
  return out;
}

/**
 * Decodes clean Crockford base32 (already normalised: uppercase, no separators, no I L O U).
 * Returns null on a character outside the alphabet. Leftover bits (under 8) are dropped.
 */
export function base32Decode(text) {
  const out = [];
  let buffer = 0;
  let bits = 0;
  for (const ch of text) {
    const v = CROCKFORD.indexOf(ch);
    if (v < 0) return null;
    buffer = (buffer << 5) | v;
    bits += 5;
    if (bits >= 8) {
      bits -= 8;
      out.push((buffer >> bits) & 0xff);
    }
    buffer &= (1 << bits) - 1;
  }
  return Uint8Array.from(out);
}

/** The region's index, or 0 for none or a region this table does not know. */
export function regionIndex(code) {
  const i = REGION_INDEX.indexOf(code || null);
  return i < 0 ? 0 : i;
}

/**
 * Builds the payload bytes for a list: { region, areas: [area ids], ordinals: [numbers] }.
 */
export function encodePayload({ region = null, areas = [], ordinals = [] } = {}) {
  let areaByte = 0;
  for (const a of areas) {
    const bit = AREA_BITS.indexOf(a);
    if (bit >= 0) areaByte |= 1 << bit;
  }
  const bitmap = [];
  for (const k of ordinals) {
    if (!Number.isInteger(k) || k < 0) throw new Error('Bad ordinal: ' + k);
    const byte = k >> 3;
    while (bitmap.length <= byte) bitmap.push(0);
    bitmap[byte] |= 1 << (k & 7);
  }
  while (bitmap.length && bitmap[bitmap.length - 1] === 0) bitmap.pop();
  const body = [FORMAT_VERSION, regionIndex(region), areaByte, ...bitmap];
  return Uint8Array.from([...body, crc8(body)]);
}

/**
 * Reads payload bytes. Returns { ok: true, version, region, regionIndex, areas, ordinals }
 * or { ok: false, error } where error is 'short', 'crc' or 'version'.
 */
export function decodePayload(bytes) {
  if (!bytes || bytes.length < 4) return { ok: false, error: 'short' };
  const body = bytes.slice(0, bytes.length - 1);
  if (crc8(body) !== bytes[bytes.length - 1]) return { ok: false, error: 'crc' };
  const version = body[0];
  if (version !== FORMAT_VERSION) return { ok: false, error: 'version', version };
  const idx = body[1];
  const region = REGION_INDEX[idx] ?? null;
  const areas = AREA_BITS.filter((_, bit) => body[2] & (1 << bit));
  const ordinals = [];
  for (let i = 3; i < body.length; i++) {
    for (let bit = 0; bit < 8; bit++) {
      if (body[i] & (1 << bit)) ordinals.push((i - 3) * 8 + bit);
    }
  }
  return { ok: true, version, region, regionIndex: idx, areas, ordinals };
}

/** The code without "DO-" and dashes, as carried in links. */
export function encodeList(list) {
  return base32Encode(encodePayload(list));
}

/** "DO-" plus groups of 4 characters joined by "-". */
export function formatCode(raw) {
  const groups = raw.match(/.{1,4}/g) || [];
  return ['DO', ...groups].join('-');
}

/**
 * Cleans a typed code: ignore case, spaces and dashes, drop a leading "DO", map I and L
 * to 1 and O to 0.
 */
export function normaliseCode(typed) {
  let s = String(typed || '').toUpperCase().replace(/[\s\-_]+/g, '');
  if (s.startsWith('DO')) s = s.slice(2);
  return s.replace(/[IL]/g, '1').replace(/O/g, '0');
}

/**
 * Reads a typed or linked code. Returns decodePayload's result plus { raw } (the clean code),
 * or { ok: false, error } with error 'empty', 'chars', 'short', 'crc' or 'version'.
 */
export function decodeCode(typed) {
  const raw = normaliseCode(typed);
  if (!raw) return { ok: false, error: 'empty' };
  const bytes = base32Decode(raw);
  if (!bytes) return { ok: false, error: 'chars' };
  const result = decodePayload(bytes);
  return result.ok ? { ...result, raw } : result;
}

/** The three ways to carry a code (section 4), from the clean code. */
export function listLinks(raw) {
  return {
    play: 'https://play.google.com/store/apps/details?id=' + PLAY_PACKAGE +
      '&referrer=' + encodeURIComponent('sysd=' + raw),
    app: 'do://import?list=' + raw,
    web: SITE_ORIGIN + '/l/' + raw,
  };
}

/** The message people see for any code that will not read. */
export const BAD_CODE_MESSAGE = "That code didn't work; check it and try again.";

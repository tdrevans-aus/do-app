// The "My list" code shared by the website and the Do app.
// Implements docs/web/LIST-FORMAT.md version 2 exactly (Spec 17); the reference is
// docs/catalogue/listcode_v2.py. Runs in Node and in the browser (no imports, no Node-only
// APIs). Version 1 is retired: a version 1 code reads as a bad code.

export const FORMAT_VERSION = 2;

/** Area bit flags (section 2): bit 0 home ... bit 7 digital. */
export const AREA_BITS = ['home', 'renter', 'car', 'kids', 'pets', 'health', 'money', 'digital'];

export const CROCKFORD = '0123456789ABCDEFGHJKMNPQRSTVWXYZ';

/** Longest payload, CRC included (section 2), and its longest code in characters. */
export const MAX_PAYLOAD_BYTES = 96;
export const MAX_CODE_CHARS = Math.ceil((MAX_PAYLOAD_BYTES * 8) / 5); // 154
/** The item bitmap is at most 60 bytes, so ordinals run 0 to 479 (section 2). */
export const MAX_BITMAP_BYTES = 60;
export const MAX_ORDINAL = MAX_BITMAP_BYTES * 8 - 1;
/** A choice carries a 7-bit index into docs/catalogue/frequencies.json. */
export const MAX_FREQUENCY_INDEX = 127;

export const PLAY_PACKAGE = 'com.evansappstudio.doapp';
export const SITE_ORIGIN = 'https://do.evansappstudio.co.uk';

/** Plain CRC-8: polynomial 0x07, init 0x00, no reflection, no final xor. */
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

/**
 * The list's check byte (section 2): CRC-8 over one leading length byte (the number of
 * payload bytes before the CRC) and then those bytes. The length byte is not sent. It stops
 * a code with zero bytes added on the end from still checking out.
 */
export function listCrc(body) {
  return crc8([body.length & 0xff, ...body]);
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

/**
 * Builds the payload bytes for a list: { areas: [area ids], ordinals: [numbers],
 * choices: { ordinal: frequency index } }. choices holds only items on the list whose
 * frequency is not their default (the caller leaves defaults out). Throws for a bad ordinal
 * or index, a choice for an item not on the list, or a list over 96 bytes.
 */
export function encodePayload({ areas = [], ordinals = [], choices = {} } = {}) {
  let areaByte = 0;
  for (const a of areas) {
    const bit = AREA_BITS.indexOf(a);
    if (bit >= 0) areaByte |= 1 << bit;
  }
  const bitmap = [];
  const onList = new Set();
  for (const k of ordinals) {
    if (!Number.isInteger(k) || k < 0 || k > MAX_ORDINAL) throw new Error('Bad ordinal: ' + k);
    const byte = k >> 3;
    while (bitmap.length <= byte) bitmap.push(0);
    bitmap[byte] |= 1 << (k & 7);
    onList.add(k);
  }
  while (bitmap.length && bitmap[bitmap.length - 1] === 0) bitmap.pop();
  const tail = [];
  const chosen = Object.keys(choices || {}).map(Number).sort((a, b) => a - b);
  for (const k of chosen) {
    const index = choices[k];
    if (!onList.has(k)) throw new Error('Choice for ordinal ' + k + ', which is not on the list');
    if (!Number.isInteger(index) || index < 0 || index > MAX_FREQUENCY_INDEX) throw new Error('Bad frequency index: ' + index);
    const word = (k << 7) | index;
    tail.push(word >> 8, word & 0xff);
  }
  const body = [FORMAT_VERSION, areaByte, bitmap.length, ...bitmap, ...tail];
  if (body.length + 1 > MAX_PAYLOAD_BYTES) throw new Error('List too long: ' + (body.length + 1) + ' bytes, at most ' + MAX_PAYLOAD_BYTES);
  return Uint8Array.from([...body, listCrc(body)]);
}

/**
 * Reads payload bytes. Returns { ok: true, version, areas, ordinals, choices } where
 * choices is { ordinal: frequency index }, or { ok: false, error } where error is 'short',
 * 'long', 'crc', 'old' (version 1 or lower: a bad code), 'version' (newer than this site:
 * needs a newer Do) or 'format' (the structure is wrong, section 3 step 7).
 */
export function decodePayload(bytes) {
  if (!bytes || bytes.length < 4) return { ok: false, error: 'short' };
  if (bytes.length > MAX_PAYLOAD_BYTES) return { ok: false, error: 'long' };
  const body = bytes.slice(0, bytes.length - 1);
  if (listCrc(body) !== bytes[bytes.length - 1]) return { ok: false, error: 'crc' };
  const version = body[0];
  if (version < FORMAT_VERSION) return { ok: false, error: 'old', version };
  if (version > FORMAT_VERSION) return { ok: false, error: 'version', version };
  const length = body[2];
  if (length > MAX_BITMAP_BYTES || 3 + length > body.length) return { ok: false, error: 'format' };
  if (length > 0 && body[2 + length] === 0) return { ok: false, error: 'format' };
  const ordinals = [];
  for (let i = 0; i < length; i++) {
    for (let bit = 0; bit < 8; bit++) {
      if (body[3 + i] & (1 << bit)) ordinals.push(i * 8 + bit);
    }
  }
  const onList = new Set(ordinals);
  const tail = body.slice(3 + length);
  if (tail.length % 2) return { ok: false, error: 'format' };
  const choices = {};
  let last = -1;
  for (let i = 0; i < tail.length; i += 2) {
    const word = (tail[i] << 8) | tail[i + 1];
    const k = word >> 7;
    if (k <= last || !onList.has(k)) return { ok: false, error: 'format' };
    choices[k] = word & 0x7f;
    last = k;
  }
  const areas = AREA_BITS.filter((_, bit) => body[1] & (1 << bit));
  return { ok: true, version, areas, ordinals, choices };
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
 * Cleans a typed code: ignore case, any Unicode whitespace (including no-break space, ideographic
 * space and the byte order mark), dashes and underscores, drop a leading "DO", map I and L to 1
 * and O to 0.
 */
export function normaliseCode(typed) {
  let s = String(typed || '').toUpperCase().replace(/[\s\u00A0\u1680\u2000-\u200B\u2028\u2029\u202F\u205F\u3000\uFEFF\-_]+/g, '');
  if (s.startsWith('DO')) s = s.slice(2);
  return s.replace(/[IL]/g, '1').replace(/O/g, '0');
}

/**
 * Reads a typed or linked code. Returns decodePayload's result plus { raw } (the clean code),
 * or { ok: false, error } with error 'empty', 'long', 'chars', 'noncanonical', 'short', 'crc',
 * 'old', 'version' or 'format'. Too long is refused before decoding; a code whose bytes would
 * not encode back to exactly the same characters (spare bits set, or a whole spare character)
 * is refused. Only 'version' means "needs a newer version of Do"; every other error is a bad code.
 */
export function decodeCode(typed) {
  const raw = normaliseCode(typed);
  if (!raw) return { ok: false, error: 'empty' };
  if (raw.length > MAX_CODE_CHARS) return { ok: false, error: 'long' };
  const bytes = base32Decode(raw);
  if (!bytes) return { ok: false, error: 'chars' };
  if (base32Encode(bytes) !== raw) return { ok: false, error: 'noncanonical' };
  const result = decodePayload(bytes);
  return result.ok ? { ...result, raw } : result;
}

/**
 * The frequency key to use for one item (LIST-FORMAT section 5): the key at `index` in the
 * frequency table when it is one of the item's choices, otherwise the item's default
 * (`item.every`), quietly. `index` is undefined when the code carried no choice for it.
 */
export function choiceKey(item, index, frequencyKeys) {
  if (item.oneOff) return undefined; // a one-off has no frequency (Spec 11b)
  const key = Number.isInteger(index) ? frequencyKeys[index] : undefined;
  return key && (item.choices || []).includes(key) ? key : item.every;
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

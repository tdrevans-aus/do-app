// Wording built from catalogue data. Runs in Node and the browser.

const UNITS = { DAY: ['day', 'days'], WEEK: ['week', 'weeks'], MONTH: ['month', 'months'], YEAR: ['year', 'years'] };

/** "every month", "every 3 months", "every 2 years". */
export function intervalPhrase(interval) {
  const [one, many] = UNITS[interval.unit] || [String(interval.unit).toLowerCase(), String(interval.unit).toLowerCase() + 's'];
  return interval.every === 1 ? 'every ' + one : 'every ' + interval.every + ' ' + many;
}

export function capitalise(s) {
  return s ? s.charAt(0).toUpperCase() + s.slice(1) : s;
}

export function lowerFirst(s) {
  // An acronym at the start ("RCD/GFCI checks") keeps its capitals.
  if (s && /^[A-Z]{2}/.test(s)) return s;
  return s ? s.charAt(0).toLowerCase() + s.slice(1) : s;
}

/**
 * When a one-off (Spec 11b) reminds you, as a phrase: "2 days before the date you add",
 * "the day before the date you add", "on the date you add".
 */
export function oneOffPhrase(item) {
  const n = Number.isInteger(item.remindDaysBefore) && item.remindDaysBefore > 0 ? item.remindDaysBefore : 0;
  if (n === 0) return 'on the date you add';
  if (n === 1) return 'the day before the date you add';
  return n + ' days before the date you add';
}

/**
 * How often, as a short line: "Every month", "Every year, on your due date",
 * "Every 6 months, or as advised" (health). A one-off has no frequency:
 * "Once, 2 days before the date you add".
 */
export function howText(item, interval = item.interval) {
  if (item.oneOff) return 'Once, ' + oneOffPhrase(item);
  let s = capitalise(intervalPhrase(interval));
  if (item.needsDate) s += ', on your due date';
  if (item.health) s += ', or as advised';
  return s;
}

/* ---------- Frequency choices (Spec 17) ---------- */

/**
 * The interval for a frequency key from the shared table (docs/catalogue/frequencies.json),
 * passed as an array or a list of { key, every, unit }. Null for a key not in the table.
 */
export function intervalFor(key, frequencies) {
  const f = (frequencies || []).find((x) => x && x.key === key);
  return f ? { every: f.every, unit: f.unit } : null;
}

/** "Every 3 months" for a frequency key, or the item's default when the key is unknown. */
export function howTextFor(item, key, frequencies) {
  if (item.oneOff) return howText(item);
  return howText(item, intervalFor(key, frequencies) || item.interval);
}

/** The table's index for a key (what a list code carries), or -1. */
export function frequencyIndex(key, frequencies) {
  const f = (frequencies || []).find((x) => x && x.key === key);
  return f ? f.index : -1;
}

/**
 * True when `key` is one of the item's choices and comes after its default. Choices run from
 * most to least often (Spec 17 section A), so a later one is less often.
 */
export function lessOften(item, key) {
  const choices = item.choices || [];
  const i = choices.indexOf(key);
  return i >= 0 && i > choices.indexOf(item.every);
}

/** "every month, every 3 months or every year": an item's choices as a phrase. */
export function choicesPhrase(item, frequencies) {
  return joinOr((item.choices || []).map((k) => intervalFor(k, frequencies)).filter(Boolean).map(intervalPhrase));
}

/**
 * The question people search for: "How often should you test your smoke alarms?"
 * The title's first word is lower-cased, and in a short title a "the" straight after the
 * verb becomes "your" ("test your smoke alarms", but "check the air pressure in each wheel").
 */
export function questionFor(title) {
  const words = lowerFirst(title).split(' ');
  if (words[1] === 'the' && words.length <= 5) words[1] = 'your';
  return 'How often should you ' + words.join(' ') + '?';
}

/**
 * The question for one job: "How often should you test your smoke alarms?", or for a one-off
 * (which has no "how often") "When should you get ready for the rental inspection?".
 */
export function questionForItem(item) {
  const q = questionFor(item.title);
  return item.oneOff ? q.replace(/^How often should you /, 'When should you ') : q;
}

/** The verb phrase from a title, as used inside a sentence ("test your smoke alarms"). */
export function phraseFor(title) {
  return questionFor(title).replace(/^How often should you /, '').replace(/\?$/, '');
}

/** Joins ["a", "b", "c"] as "a, b or c". */
export function joinOr(parts) {
  if (parts.length <= 1) return parts.join('');
  return parts.slice(0, -1).join(', ') + ' or ' + parts[parts.length - 1];
}

/** Joins ["a", "b", "c"] as "a, b and c". */
export function joinAnd(parts) {
  if (parts.length <= 1) return parts.join('');
  return parts.slice(0, -1).join(', ') + ' and ' + parts[parts.length - 1];
}

/** Splits text into sentences (on ". ", "? " and "! "). */
export function sentences(text) {
  return String(text).match(/[^.!?]+[.!?]+(\s|$)|[^.!?]+$/g)?.map((s) => s.trim()).filter(Boolean) || [];
}

// A sentence about doing the job safely: who to call, or what not to do.
const SAFETY = /\b(licensed|electrician|plumber|technician|roofer|inspector|mechanic|ladder|don't climb|switch it off|switch the power off|unplug|power lines|gas|poisonous|never open|engine cold|professional)\b/i;

/** Splits a why into the reason (first) and the safety lines (calls to a professional). */
export function splitWhy(why) {
  const all = sentences(why);
  const reason = [];
  const safety = [];
  all.forEach((s, i) => (i > 0 && SAFETY.test(s) ? safety : reason).push(s));
  return { reason: reason.join(' '), safety };
}

/** The number in words for small counts, as copy reads better ("Add both", "Add all 3"). */
export function addAllLabel(n) {
  if (n === 2) return 'Add both to my list';
  return 'Add all ' + n + ' to my list';
}

const MONTH_NAMES = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August',
  'September', 'October', 'November', 'December'];

/** "December 3, 2026" from "2026-12-03" (US style). */
export function usDate(iso) {
  const [y, m, d] = String(iso).split('-').map(Number);
  return MONTH_NAMES[m - 1] + ' ' + d + ', ' + y;
}

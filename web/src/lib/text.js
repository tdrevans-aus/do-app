// Wording built from catalogue data. Runs in Node and the browser.

const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August',
  'September', 'October', 'November', 'December'];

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
  return s ? s.charAt(0).toLowerCase() + s.slice(1) : s;
}

export function monthName(m) {
  return MONTHS[m - 1] || '';
}

/**
 * How often, as a short line: "Every month", "Every year, on your due date",
 * "Every year, in July" (only when a month applies), "Every 6 months, or as advised" (health).
 */
export function howText(item, interval = item.interval, { withMonth = false } = {}) {
  let s = capitalise(intervalPhrase(interval));
  if (item.needsDate) s += ', on your due date';
  else if (withMonth && item.suggestedMonth) s += ', in ' + monthName(item.suggestedMonth);
  if (item.health) s += ', or as advised';
  return s;
}

/** Months in an interval, for comparing intervals of different units. */
export function intervalMonths(interval) {
  const per = { DAY: 1 / 30, WEEK: 7 / 30, MONTH: 1, YEAR: 12 }[interval.unit] || 1;
  return interval.every * per;
}

/**
 * The short answer for an item across every place we have rules for: "Every 3 months", or
 * "Every 3 to 6 months" when local rules differ.
 */
export function rangeText(item) {
  const all = [item.interval, ...Object.values(item.localRules || {}).map((r) => r.interval).filter(Boolean)];
  const months = [...new Set(all.map(intervalMonths))].sort((a, b) => a - b);
  if (months.length < 2) return howText(item);
  const lo = months[0];
  const hi = months[months.length - 1];
  let s;
  if (lo % 12 === 0 && hi % 12 === 0) s = 'Every ' + lo / 12 + ' to ' + hi / 12 + ' years';
  else s = 'Every ' + lo + ' to ' + hi + ' months';
  if (item.needsDate) s += ', on your due date';
  if (item.health) s += ', or as advised';
  return s;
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

/** The verb phrase from a title, as used inside a sentence ("test your smoke alarms"). */
export function phraseFor(title) {
  return questionFor(title).replace(/^How often should you /, '').replace(/\?$/, '');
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

// Editorial notes in the catalogue that are for the team, not for readers.
const INTERNAL_SOURCE = /starter notes|source check|\bspec\s*\d+|\bv1 why\b|\bTim\b|\bQA\b|\bTODO\b/i;

/** A rule's source note if it can be shown to readers, or null when it is an internal note. */
export function publicSource(note) {
  if (!note || INTERNAL_SOURCE.test(note)) return null;
  return note;
}

/** The number in words for small counts, as copy reads better ("Add both", "Add all 3"). */
export function addAllLabel(n) {
  if (n === 2) return 'Add both to my list';
  return 'Add all ' + n + ' to my list';
}

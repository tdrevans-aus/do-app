// The suggestion email (no server: the suggest page opens the visitor's email app).
// Runs in Node and the browser.

export const SUGGEST_SUBJECT = 'Suggestion for Stuff You Should Do';

// Field limits (maxlength on the page). "what" is the suggestion itself.
export const SUGGEST_LIMITS = { what: 1500, often: 200, source: 500, name: 60 };

// Some email apps (Outlook on Windows, for one) won't open a mailto: link much longer than
// 2,000 characters. Past this, the page asks people to copy their suggestion instead.
export const MAILTO_MAX = 1800;

/** The form's wording for a new job and for a correction (Tim, 9 Dec 2026: "A correction" must change the form). */
export const SUGGEST_COPY = {
  new: {
    what: 'What should people remember to do?', whatHint: 'For example: flush the water heater',
    often: 'How often, if you know', oftenHint: 'For example: every 2 years',
    error: 'Tell us what people should remember to do.',
  },
  fix: {
    what: 'Which job needs fixing?', whatHint: 'For example: Test the smoke alarms',
    often: 'What should it say instead?', oftenHint: 'For example: every 6 months, not every month',
    error: 'Tell us which job needs fixing.',
  },
};

/** The topic from ?topic=, only if it is one of the known ids; anything else is dropped. */
export function knownTopic(value, ids) {
  return typeof value === 'string' && ids.includes(value) ? value : '';
}

// A lone surrogate (half an emoji) makes encodeURIComponent throw.
const wellFormed = (s) => (typeof s.toWellFormed === 'function' ? s.toWellFormed() : s);

/** The email text from the form's fields: { kind, what, often, source, name, topic }. */
export function suggestionText({ kind = 'new', what = '', often = '', source = '', name = '', topic = '' } = {}) {
  const fix = kind === 'fix';
  const lines = [
    fix ? 'A correction' + (topic ? ' (topic: ' + topic + ')' : '') : 'Something new',
    (fix ? 'Job to fix: ' : 'What people should remember to do: ') + what.trim(),
  ];
  if (often.trim()) lines.push((fix ? 'What it should say: ' : 'How often: ') + often.trim());
  if (source.trim()) lines.push('Where I heard it: ' + source.trim());
  if (name.trim()) lines.push('First name for a thank-you: ' + name.trim());
  return lines.join('\n');
}

/** A mailto: link with the subject and body filled in (RFC 6068: percent-encoded, CRLF lines). */
export function suggestionMailto(email, text) {
  return 'mailto:' + email + '?subject=' + encodeURIComponent(SUGGEST_SUBJECT) +
    '&body=' + encodeURIComponent(wellFormed(text).replace(/\r?\n/g, '\r\n'));
}

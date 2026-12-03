// The suggestion email (no server: the suggest page opens the visitor's email app).
// Runs in Node and the browser.

export const SUGGEST_SUBJECT = 'Suggestion for Stuff You Should Do';

/** The email text from the form's fields: { kind, what, often, source, name, topic }. */
export function suggestionText({ kind = 'new', what = '', often = '', source = '', name = '', topic = '' } = {}) {
  const lines = [
    kind === 'fix' ? 'A correction' + (topic ? ' (topic: ' + topic + ')' : '') : 'Something new',
    'What people should remember to do: ' + what.trim(),
  ];
  if (often.trim()) lines.push('How often: ' + often.trim());
  if (source.trim()) lines.push('Where I heard it: ' + source.trim());
  if (name.trim()) lines.push('First name for a thank-you: ' + name.trim());
  return lines.join('\n');
}

/** A mailto: link with the subject and body filled in (RFC 6068: percent-encoded, CRLF lines). */
export function suggestionMailto(email, text) {
  return 'mailto:' + email + '?subject=' + encodeURIComponent(SUGGEST_SUBJECT) +
    '&body=' + encodeURIComponent(text.replace(/\r?\n/g, '\r\n'));
}

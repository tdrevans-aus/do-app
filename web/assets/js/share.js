// Sharing a list (Spec 17 F.3): the phone's share sheet where there is one (Web Share API),
// otherwise the link is copied with a "Link copied" confirmation. Nothing is sent anywhere
// by the site itself.

/** Copies text and says so in the status element. Returns true when it worked. */
export async function copyText(text, status, done = 'Copied.') {
  try {
    await navigator.clipboard.writeText(text);
    if (status) status.textContent = done;
    return true;
  } catch {
    if (status) status.textContent = "Couldn't copy. Select the text and copy it instead.";
    return false;
  }
}

/**
 * Opens the share sheet with { title, text, url }, or copies the url when the browser has no
 * share sheet (or it fails for a reason other than the visitor closing it). Returns 'shared',
 * 'cancelled', 'copied' or 'failed'.
 */
export async function shareOrCopy(data, status) {
  const nav = window.navigator;
  const canShare = typeof nav.share === 'function' && (typeof nav.canShare !== 'function' || nav.canShare(data));
  if (canShare) {
    try {
      await nav.share(data);
      if (status) status.textContent = '';
      return 'shared';
    } catch (e) {
      if (e && e.name === 'AbortError') return 'cancelled';
      // Anything else (not allowed here, for example): copy instead.
    }
  }
  return (await copyText(data.url, status, 'Link copied')) ? 'copied' : 'failed';
}

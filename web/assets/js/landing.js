// /l/<code>: shows a shared list with the two buttons and the typed code.
// Vercel rewrites /l/<anything> to this page; ?c=<code> works too.
// Spec 17: each job shows the frequency the code carries (choiceKey falls back to the default).
import { decodeCode, formatCode, listLinks, normaliseCode, choiceKey, BAD_CODE_MESSAGE } from './lib/listcode.js';
import { getList, saveList, loadCatalogue } from './store.js';
import { joinAnd, lowerFirst, howTextFor } from './lib/text.js';
import { showQr } from './qr.js';
// "Already have Do? Open it" opens do://, which only Do on an Android phone answers (Tim, 9 Dec 2026).
const ON_ANDROID = /Android/i.test(navigator.userAgent);
import { copyText, shareOrCopy } from './share.js';

const $ = (sel) => document.querySelector(sel);
const page = $('[data-landing]');
if (page) start();

/** The code from /l/<code>, /l/<code>/ or ?c= (also ?code= and ?list=). */
export function codeFromLocation(loc) {
  const params = new URLSearchParams(loc.search);
  const q = params.get('c') || params.get('code') || params.get('list');
  if (q) return q;
  const m = loc.pathname.match(/^\/l\/([^/]+)\/?$/);
  return m ? decodeURIComponent(m[1]) : '';
}

async function start() {
  const typed = codeFromLocation(window.location);
  const form = $('[data-code-form]');
  const input = $('[data-code-input]');
  form.addEventListener('submit', (e) => {
    e.preventDefault();
    const r = decodeCode(input.value);
    if (r.ok) window.location.assign('/l/' + r.raw);
    else showError(input.value);
  });
  if (!typed) return;

  const r = decodeCode(typed);
  if (!r.ok && r.error === 'version') {
    // A good code from a newer website (LIST-FORMAT section 7): Do, once updated, can read it.
    showNewer(normaliseCode(typed));
    return;
  }
  if (!r.ok) {
    showError(typed);
    return;
  }

  let catalogue;
  try {
    catalogue = await loadCatalogue();
  } catch {
    catalogue = { items: [], retired: [], areas: [], frequencies: [] };
  }
  const frequencies = catalogue.frequencies || [];
  const frequencyKeys = frequencies.map((f) => (f ? f.key : undefined));
  /** The frequency key for an item on this list. */
  const keyFor = (item) => choiceKey(item, r.choices[item.ordinal], frequencyKeys);
  const byOrdinal = new Map(catalogue.items.map((i) => [i.ordinal, i]));
  // Same order as the list builder: by area, then topic line.
  const order = [];
  for (const a of catalogue.areas) for (const t of a.topics) for (const id of t.items) if (!order.includes(id)) order.push(id);
  const known = r.ordinals.map((k) => byOrdinal.get(k)).filter(Boolean).sort((x, y) => order.indexOf(x.id) - order.indexOf(y.id));
  // Retired items are dropped quietly; numbers this site doesn't know come from a newer one.
  const retired = new Set((catalogue.retired || []).map((id) => catalogue.ordinals?.[id]));
  const unknown = r.ordinals.filter((k) => !byOrdinal.has(k) && !retired.has(k)).length;
  const areaNames = Object.fromEntries(catalogue.areas.map((a) => [a.id, a.name]));

  $('[data-landing-form]').hidden = true;
  $('[data-landing-list]').hidden = false;
  const n = known.length;
  $('[data-landing-title]').textContent = n ? n + (n === 1 ? ' thing' : ' things') + ' to remember' : 'An empty list';
  const meta = [];
  if (r.areas.length) meta.push('Looks after: ' + joinAnd(r.areas.map((a) => lowerFirst(areaNames[a] || a))) + '.');
  $('[data-landing-meta]').textContent = meta.join(' ') || 'Open it in Do to add these reminders.';
  $('[data-newer]').hidden = unknown === 0;
  $('[data-landing-items]').replaceChildren(...known.map((item) => {
    const li = document.createElement('li');
    const a = document.createElement('a');
    a.href = item.url;
    a.textContent = item.title;
    const b = document.createElement('b');
    b.append(a);
    const how = document.createElement('span');
    how.className = 'landing-how';
    how.dataset.how = item.id;
    how.textContent = lowerFirst(howTextFor(item, keyFor(item), frequencies));
    li.append(b, ', ', how);
    return li;
  }));
  const links = listLinks(r.raw);
  $('[data-play-link]').href = links.play;
  $('[data-app-link]').href = links.app;
  $('[data-app-link]').hidden = !ON_ANDROID;
  $('[data-code]').textContent = formatCode(r.raw);
  showQr(links.web);
  document.title = 'A list for Do: ' + formatCode(r.raw);
  const status = $('[data-copied]');
  $('[data-copy="code"]').addEventListener('click', () => copyText(formatCode(r.raw), status, 'Code copied'));
  $('[data-share]').addEventListener('click', () => shareOrCopy({
    title: 'A Stuff You Should Do list',
    text: n + (n === 1 ? ' thing' : ' things') + ' to remember, for the Do app. Open the link, or type ' + formatCode(r.raw) + ' in Do.',
    url: links.web,
  }, status));

  $('[data-edit-list]').addEventListener('click', () => {
    const list = getList();
    list.items = [...list.items, ...known.map((i) => i.id)];
    list.areas = [...list.areas, ...r.areas];
    list.unticked = list.unticked.filter((id) => !known.some((i) => i.id === id));
    for (const item of known) {
      if (item.oneOff) continue;
      const key = keyFor(item);
      if (key === item.every) delete list.choices[item.id];
      else list.choices[item.id] = key;
    }
    saveList(list);
    window.location.assign('/my-list/#list');
  });
}

function showNewer(raw) {
  $('[data-landing-form]').hidden = true;
  $('[data-landing-list]').hidden = false;
  $('[data-landing-title]').textContent = 'This list needs a newer version of Do';
  $('[data-landing-meta]').textContent = 'It was made by a newer version of this website. Update Do from Google Play, then open the list or type the code.';
  $('[data-newer]').hidden = true;
  $('[data-landing-items]').replaceChildren();
  const links = listLinks(raw);
  $('[data-play-link]').href = links.play;
  $('[data-app-link]').href = links.app;
  $('[data-app-link]').hidden = !ON_ANDROID;
  $('[data-code]').textContent = formatCode(raw);
  showQr(links.web);
  $('[data-edit-list]').hidden = true;
  const status = $('[data-copied]');
  $('[data-copy="code"]').addEventListener('click', () => copyText(formatCode(raw), status, 'Code copied'));
  $('[data-share]').addEventListener('click', () => shareOrCopy({ title: 'A list for Do', text: 'A list for the Do app.', url: links.web }, status));
}

function showError(typed) {
  const bad = $('[data-bad-code]');
  bad.textContent = BAD_CODE_MESSAGE;
  bad.hidden = false;
  $('[data-form-title]').textContent = "That code didn't work";
  const input = $('[data-code-input]');
  input.value = typed;
  input.setAttribute('aria-invalid', 'true');
  input.focus();
}

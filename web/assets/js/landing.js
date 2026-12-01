// /l/<code>: shows a shared list with the two buttons and the typed code.
// Vercel rewrites /l/<anything> to this page; ?c=<code> works too.
import { decodeCode, formatCode, listLinks, normaliseCode, BAD_CODE_MESSAGE } from './lib/listcode.js';
import { regionName } from './lib/regions.js';
import { getList, saveList, getRegion, setRegion, loadCatalogue } from './store.js';
import { joinAnd, lowerFirst, howText } from './lib/text.js';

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
    catalogue = { items: [], retired: [], areas: [] };
  }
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
  if (r.region) meta.push('Set up for ' + regionName(r.region) + '.');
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
    li.append(b, ', ' + lowerFirst(howText(item)));
    return li;
  }));
  const links = listLinks(r.raw);
  $('[data-play-link]').href = links.play;
  $('[data-app-link]').href = links.app;
  $('[data-code]').textContent = formatCode(r.raw);
  document.title = 'A list for Do: ' + formatCode(r.raw);

  $('[data-edit-list]').addEventListener('click', () => {
    const list = getList();
    list.items = [...list.items, ...known.map((i) => i.id)];
    list.areas = [...list.areas, ...r.areas];
    list.unticked = list.unticked.filter((id) => !known.some((i) => i.id === id));
    saveList(list);
    // Offer the code's region only when this browser has no choice yet.
    if (r.region && !getRegion().chosen) setRegion(r.region);
    window.location.assign('/my-list/#send');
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
  $('[data-code]').textContent = formatCode(raw);
  $('[data-edit-list]').hidden = true;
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

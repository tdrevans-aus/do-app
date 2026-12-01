// The list and the chosen region, kept in this browser only (localStorage). Never sent anywhere.
import { guessRegion, cleanRegion } from './lib/regions.js';

const LIST_KEY = 'do.list.v1';
const REGION_KEY = 'do.region.v1';
const memory = {};

function read(key) {
  try {
    const v = window.localStorage.getItem(key);
    return v == null ? memory[key] ?? null : v;
  } catch {
    return memory[key] ?? null;
  }
}

function write(key, value) {
  memory[key] = value;
  try {
    if (value == null) window.localStorage.removeItem(key);
    else window.localStorage.setItem(key, value);
  } catch {
    // Storage blocked (private mode or settings): keep it for this page only.
  }
}

const uniq = (a) => [...new Set(a)];

/**
 * { items: [ids], areas: [area ids], seen: [area ids already suggested],
 *   unticked: [ids the visitor took off, so suggestions never tick them again] }
 */
export function getList() {
  try {
    const v = JSON.parse(read(LIST_KEY) || 'null') || {};
    return {
      items: Array.isArray(v.items) ? v.items.filter((x) => typeof x === 'string') : [],
      areas: Array.isArray(v.areas) ? v.areas.filter((x) => typeof x === 'string') : [],
      seen: Array.isArray(v.seen) ? v.seen.filter((x) => typeof x === 'string') : [],
      unticked: Array.isArray(v.unticked) ? v.unticked.filter((x) => typeof x === 'string') : [],
    };
  } catch {
    return { items: [], areas: [], seen: [], unticked: [] };
  }
}

export function saveList(list) {
  write(LIST_KEY, JSON.stringify({
    items: uniq(list.items), areas: uniq(list.areas), seen: uniq(list.seen || []), unticked: uniq(list.unticked || []),
  }));
  window.dispatchEvent(new CustomEvent('do:list'));
}

export function hasItem(id) {
  return getList().items.includes(id);
}

export function addItems(ids) {
  const list = getList();
  list.items = uniq([...list.items, ...ids]);
  list.unticked = list.unticked.filter((x) => !ids.includes(x));
  saveList(list);
}

export function removeItems(ids) {
  const list = getList();
  list.items = list.items.filter((x) => !ids.includes(x));
  list.unticked = uniq([...list.unticked, ...ids]);
  saveList(list);
}

export function clearList() {
  write(LIST_KEY, null);
  window.dispatchEvent(new CustomEvent('do:list'));
}

/** { code, chosen }: a stored choice, or a guess from the time zone and languages. */
export function getRegion() {
  const stored = read(REGION_KEY);
  if (stored && (stored === 'none' || cleanRegion(stored))) return { code: stored, chosen: true };
  let zone = '';
  try {
    zone = Intl.DateTimeFormat().resolvedOptions().timeZone || '';
  } catch {
    zone = '';
  }
  return { code: guessRegion(zone, navigator.languages || [navigator.language]), chosen: false };
}

export function setRegion(code) {
  write(REGION_KEY, code);
  window.dispatchEvent(new CustomEvent('do:region'));
}

/** Calls fn when the list changes here or in another tab. */
export function onListChange(fn) {
  window.addEventListener('do:list', fn);
  window.addEventListener('storage', (e) => {
    if (e.key === LIST_KEY || e.key === null) fn();
  });
}

export function onRegionChange(fn) {
  window.addEventListener('do:region', fn);
  window.addEventListener('storage', (e) => {
    if (e.key === REGION_KEY) fn();
  });
}

let cataloguePromise;
/** The catalogue as built for the browser (assets/catalogue.json). */
export function loadCatalogue() {
  cataloguePromise ||= fetch('/assets/catalogue.json').then((r) => {
    if (!r.ok) throw new Error('Catalogue ' + r.status);
    return r.json();
  });
  return cataloguePromise;
}

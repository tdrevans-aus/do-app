// The list, kept in this browser only (localStorage). Never sent anywhere. Spec 17: the site
// never asks or works out where someone lives, so there is nothing else to keep.

const LIST_KEY = 'do.list.v1';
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
 *   unticked: [ids the visitor took off, so suggestions never tick them again],
 *   choices: { id: frequency key } for jobs whose "how often" is not their default }
 */
export function getList() {
  const empty = { items: [], areas: [], seen: [], unticked: [], choices: {} };
  try {
    const v = JSON.parse(read(LIST_KEY) || 'null') || {};
    const strings = (a) => (Array.isArray(a) ? a.filter((x) => typeof x === 'string') : []);
    const choices = {};
    if (v.choices && typeof v.choices === 'object' && !Array.isArray(v.choices)) {
      for (const [id, key] of Object.entries(v.choices)) if (typeof key === 'string') choices[id] = key;
    }
    return { items: strings(v.items), areas: strings(v.areas), seen: strings(v.seen), unticked: strings(v.unticked), choices };
  } catch {
    return empty;
  }
}

export function saveList(list) {
  const items = uniq(list.items);
  // Choices are kept for jobs taken off the list too, so ticking a job again brings its choice
  // back (QA bug S17-1). The code only carries choices for jobs on the list, and "Clear my
  // list" removes them all.
  const choices = { ...(list.choices || {}) };
  write(LIST_KEY, JSON.stringify({
    items, areas: uniq(list.areas), seen: uniq(list.seen || []), unticked: uniq(list.unticked || []), choices,
  }));
  window.dispatchEvent(new CustomEvent('do:list'));
}

/** Sets how often for a job on the list; the default (or null) clears the choice. */
export function setChoice(id, key, defaultKey) {
  const list = getList();
  if (!key || key === defaultKey) delete list.choices[id];
  else list.choices[id] = key;
  saveList(list);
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

/** Calls fn when the list changes here or in another tab. */
export function onListChange(fn) {
  window.addEventListener('do:list', fn);
  window.addEventListener('storage', (e) => {
    if (e.key === LIST_KEY || e.key === null) fn();
  });
}

let cataloguePromise;
/** The catalogue as built for the browser (assets/catalogue.json). */
export function loadCatalogue() {
  cataloguePromise ||= fetch('/assets/catalogue.json').then((r) => {
    if (!r.ok) throw new Error('Could not load the data: ' + r.status);
    return r.json();
  });
  return cataloguePromise;
}

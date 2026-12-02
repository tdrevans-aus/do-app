// Build my list: 1. what you look after, 2. suggestions, 3. send to Do.
import { getList, saveList, addItems, removeItems, clearList, onListChange, getRegion, onRegionChange, loadCatalogue } from './store.js';
import { encodeList, formatCode, listLinks } from './lib/listcode.js';
import { regionName, visibleIn, localise, countryOf, cleanRegion } from './lib/regions.js';
import { howText, lowerFirst } from './lib/text.js';

const $ = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];
const STEPS = ['areas', 'picks', 'send'];

const page = $('[data-mylist]');
if (page) start();

async function start() {
  let catalogue;
  try {
    catalogue = await loadCatalogue();
  } catch {
    page.prepend(Object.assign(document.createElement('p'), { className: 'notice', textContent: "The list builder couldn't load. Check your connection and refresh the page." }));
    return;
  }
  const byId = new Map(catalogue.items.map((i) => [i.id, i]));
  const areaName = Object.fromEntries(catalogue.areas.map((a) => [a.id, a.short]));
  let step = null;

  /** The list's items in a stable order: by area, then topic line, as on the area pages. */
  function ordered(ids) {
    const order = [];
    for (const a of catalogue.areas) for (const t of a.topics) for (const id of t.items) if (!order.includes(id)) order.push(id);
    return ids.filter((id) => byId.has(id)).sort((x, y) => order.indexOf(x) - order.indexOf(y));
  }

  /** Suggestions for the chosen areas: [{ item, area }], plus anything already on the list. */
  function suggestions(areas, code) {
    const out = [];
    const seen = new Set();
    for (const a of catalogue.areas) {
      if (!areas.includes(a.id)) continue;
      for (const t of a.topics) {
        for (const id of t.items) {
          const item = byId.get(id);
          if (seen.has(id) || !visibleIn(item, code)) continue;
          seen.add(id);
          out.push({ item, area: a.id });
        }
      }
    }
    for (const id of ordered(getList().items)) {
      if (!seen.has(id)) {
        seen.add(id);
        out.push({ item: byId.get(id), area: byId.get(id).category });
      }
    }
    return out;
  }

  /**
   * Which jobs start ticked, as the app's Picks.preTicked (Spec 15): one line per topic under
   * its lead's area; only the leads of the first SHOWN_PER_AREA lines of each area; never a
   * needsDate or low-confidence (preTick false) job; highest priority first; at most
   * PRE_TICK_CAP in all, counting what is already on the list. Lines are ranked over all
   * chosen areas (as the app), but only lines listed under a [fresh] area are ticked, and
   * never a job the visitor unticked before.
   */
  const SHOWN_PER_AREA = 4;
  const PRE_TICK_CAP = 5;
  const byPicks = (a, b) => (a.needsDate === b.needsDate ? 0 : a.needsDate ? 1 : -1) || b.priority - a.priority || a.fileIndex - b.fileIndex;
  const byPriority = (a, b) => b.priority - a.priority || a.fileIndex - b.fileIndex;
  function preTicked(areas, code, already, fresh = areas, unticked = []) {
    const areaOrder = catalogue.areas.map((a) => a.id);
    const listed = catalogue.items.filter((i) => visibleIn(i, code) && i.areas.some((a) => areas.includes(a)));
    const topics = new Map();
    for (const i of listed) topics.set(i.topic, [...(topics.get(i.topic) || []), i]);
    const leadsByArea = new Map();
    for (const jobs of topics.values()) {
      const lead = [...jobs].sort(byPicks)[0];
      const area = areaOrder.find((a) => areas.includes(a) && lead.areas.includes(a));
      leadsByArea.set(area, [...(leadsByArea.get(area) || []), lead]);
    }
    const shown = [...leadsByArea.entries()]
      .filter(([area]) => fresh.includes(area))
      .flatMap(([, leads]) => leads.sort(byPicks).slice(0, SHOWN_PER_AREA));
    const limit = Math.max(0, PRE_TICK_CAP - already.length);
    return shown
      .filter((i) => i.preTick && !i.needsDate && !already.includes(i.id) && !unticked.includes(i.id))
      .sort(byPriority).slice(0, limit).map((i) => i.id);
  }

  /** The first time new areas are picked, pre-tick (as the app's confirm screen does). */
  function pretick(list, code) {
    const fresh = list.areas.filter((a) => !list.seen.includes(a));
    if (!fresh.length) return;
    list.items = [...list.items, ...preTicked(list.areas, code, list.items, fresh, list.unticked)];
    list.seen = [...list.seen, ...fresh];
    saveList(list);
  }

  function how(item, code) {
    const loc = localise(item, code);
    return howText(item, visibleIn(item, code) ? loc.interval : item.interval, { withMonth: visibleIn(item, code) && !!countryOf(code) });
  }

  /* Step 1 */
  function renderAreas() {
    const chosen = getList().areas;
    $$('[data-area]').forEach((b) => b.setAttribute('aria-pressed', String(chosen.includes(b.dataset.area))));
  }
  $$('[data-area]').forEach((b) => b.addEventListener('click', () => {
    const list = getList();
    const id = b.dataset.area;
    list.areas = list.areas.includes(id) ? list.areas.filter((a) => a !== id) : [...list.areas, id];
    saveList(list);
    $('[data-areas-error]').hidden = true;
    renderAreas();
  }));

  /* Step 2 */
  function renderPicks() {
    const { code } = getRegion();
    const list = getList();
    const region = cleanRegion(code);
    $('[data-picks-region]').textContent = countryOf(code) === 'AU'
      ? 'Local rules for ' + regionName(code) + ' are included where they apply.'
      : region
        ? "We don't have local rules for " + regionName(code) + ' yet, so this is the general advice.'
        : 'This is the general advice; choose where you live to see local rules.';
    const items = new Set(list.items);
    const ul = $('[data-picks]');
    ul.replaceChildren(...suggestions(list.areas, code).map(({ item, area }) => {
      const li = document.createElement('li');
      li.className = 'pick';
      const id = 'pick-' + item.id;
      li.innerHTML = '<input type="checkbox"><label><span class="job-title"></span><span class="job-how"></span></label><span class="pick-area"></span>';
      const box = li.querySelector('input');
      box.id = id;
      box.checked = items.has(item.id);
      box.addEventListener('change', () => (box.checked ? addItems([item.id]) : removeItems([item.id])));
      const label = li.querySelector('label');
      label.htmlFor = id;
      li.querySelector('.job-title').textContent = item.title;
      li.querySelector('.job-how').textContent = how(item, code);
      li.querySelector('.pick-area').textContent = areaName[area] || '';
      return li;
    }));
  }

  /* Step 3 */
  function renderSend() {
    const { code } = getRegion();
    const list = getList();
    const ids = ordered(list.items);
    const n = ids.length;
    $('[data-send-title]').textContent = n ? 'Your list: ' + n + (n === 1 ? ' thing' : ' things') : 'Your list';
    $('[data-empty]').hidden = n > 0;
    $('[data-send-box]').hidden = n === 0;
    $('[data-chosen]').replaceChildren(...ids.map((id) => {
      const item = byId.get(id);
      const li = document.createElement('li');
      const b = document.createElement('b');
      b.textContent = item.title;
      li.append(b, ', ' + lowerFirst(how(item, code)));
      return li;
    }));
    // Spec 17: list code version 2 carries no region. Frequency choices come with the My list work.
    const raw = encodeList({
      areas: list.areas,
      ordinals: ids.map((id) => byId.get(id).ordinal).filter((k) => Number.isInteger(k)),
    });
    const links = listLinks(raw);
    $('[data-code]').textContent = formatCode(raw);
    $('[data-play-link]').href = links.play;
    $('[data-app-link]').href = links.app;
    const web = $('[data-web-link]');
    web.href = '/l/' + raw;
    web.textContent = links.web;
    page.dataset.listCode = raw;
  }

  async function copy(text) {
    const status = $('[data-copied]');
    try {
      await navigator.clipboard.writeText(text);
      status.textContent = 'Copied.';
    } catch {
      status.textContent = "Couldn't copy. Select the text and copy it instead.";
    }
  }
  $$('[data-copy]').forEach((b) => b.addEventListener('click', () => {
    const raw = page.dataset.listCode;
    copy(b.dataset.copy === 'code' ? formatCode(raw) : listLinks(raw).web);
  }));
  $('[data-clear]').addEventListener('click', () => {
    if (window.confirm('Clear your list in this browser?')) {
      clearList();
      go('areas');
    }
  });

  /* Steps */
  function show(next, focus) {
    step = next;
    $$('[data-step]').forEach((s) => { s.hidden = s.dataset.step !== next; });
    $$('[data-step-label]').forEach((li) => {
      if (li.dataset.stepLabel === next) li.setAttribute('aria-current', 'step');
      else li.removeAttribute('aria-current');
    });
    if (next === 'areas') renderAreas();
    if (next === 'picks') renderPicks();
    if (next === 'send') renderSend();
    if (focus) $('[data-step="' + next + '"] h1').focus();
  }

  function go(next) {
    if (next === 'picks' && step === 'areas') {
      const list = getList();
      if (!list.areas.length && !list.items.length) {
        $('[data-areas-error]').hidden = false;
        return;
      }
      pretick(list, getRegion().code);
    }
    if (location.hash !== '#' + next) history.pushState(null, '', '#' + next);
    show(next, true);
  }

  $$('[data-go]').forEach((b) => b.addEventListener('click', () => go(b.dataset.go)));
  window.addEventListener('popstate', () => {
    const h = location.hash.slice(1);
    show(STEPS.includes(h) ? h : 'areas', true);
  });

  onListChange(() => {
    if (step === 'send') renderSend();
    if (step === 'areas') renderAreas();
  });
  onRegionChange(() => {
    if (step === 'picks') renderPicks();
    if (step === 'send') renderSend();
  });

  const h = location.hash.slice(1);
  show(STEPS.includes(h) ? h : getList().items.length ? 'send' : 'areas', false);
}

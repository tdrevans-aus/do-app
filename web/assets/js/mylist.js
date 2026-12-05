// Build my list: 1. what you look after, 2. suggestions, 3. send to Do.
// Spec 17: nothing about where people live; each job on the list has a "how often" choice from its choices.
import { getList, saveList, addItems, removeItems, clearList, onListChange, setChoice, loadCatalogue } from './store.js';
import { encodeList, formatCode, listLinks } from './lib/listcode.js';
import { howText, howTextFor, intervalFor, intervalPhrase, capitalise, frequencyIndex, lessOften } from './lib/text.js';
import { copyText, shareOrCopy } from './share.js';

const $ = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];
const STEPS = ['areas', 'picks', 'send'];

const page = $('[data-mylist]');
if (page) start();

/* Step 1 needs no catalogue, so its buttons work while the catalogue loads. */
function renderAreas() {
  const chosen = getList().areas;
  $$('[data-area]').forEach((b) => b.setAttribute('aria-pressed', String(chosen.includes(b.dataset.area))));
}

async function start() {
  $$('[data-area]').forEach((b) => b.addEventListener('click', () => {
    const list = getList();
    const id = b.dataset.area;
    list.areas = list.areas.includes(id) ? list.areas.filter((a) => a !== id) : [...list.areas, id];
    saveList(list);
    $('[data-areas-error]').hidden = true;
    renderAreas();
  }));
  let catalogue;
  try {
    catalogue = await loadCatalogue();
  } catch {
    page.prepend(Object.assign(document.createElement('p'), { className: 'notice', textContent: "The list builder couldn't load. Check your connection and refresh the page." }));
    return;
  }
  const byId = new Map(catalogue.items.map((i) => [i.id, i]));
  const areaName = Object.fromEntries(catalogue.areas.map((a) => [a.id, a.short]));
  const frequencies = catalogue.frequencies || [];
  let step = null;
  // The furthest step reached; the step pills go back to any step up to it (Spec 17 F.2).
  let reached = 0;

  /** The list's items in a stable order: by area, then topic line, as on the area pages. */
  function ordered(ids) {
    const order = [];
    for (const a of catalogue.areas) for (const t of a.topics) for (const id of t.items) if (!order.includes(id)) order.push(id);
    return ids.filter((id) => byId.has(id)).sort((x, y) => order.indexOf(x) - order.indexOf(y));
  }

  /** Suggestions for the chosen areas: [{ item, area }], plus anything already on the list. */
  function suggestions(areas) {
    const out = [];
    const seen = new Set();
    for (const a of catalogue.areas) {
      if (!areas.includes(a.id)) continue;
      for (const t of a.topics) {
        for (const id of t.items) {
          const item = byId.get(id);
          if (seen.has(id)) continue;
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
   * Which jobs start ticked, as the app's Picks.preTicked (Spec 15, with Spec 17's change):
   * one line per topic under its lead's area; only the leads of the first SHOWN_PER_AREA lines
   * of each area; never a needsDate or low-confidence (preTick false) job; highest priority
   * first. Spec 17 E.4 removed the cap, as catalogue jobs are always free. Lines are ranked
   * over all chosen areas (as the app), but only lines listed under a [fresh] area are
   * ticked, and never a job the visitor unticked before.
   */
  const SHOWN_PER_AREA = 4;
  const byPicks = (a, b) => (a.needsDate === b.needsDate ? 0 : a.needsDate ? 1 : -1) || b.priority - a.priority || a.fileIndex - b.fileIndex;
  const byPriority = (a, b) => b.priority - a.priority || a.fileIndex - b.fileIndex;
  function preTicked(areas, already, fresh = areas, unticked = []) {
    const areaOrder = catalogue.areas.map((a) => a.id);
    const listed = catalogue.items.filter((i) => i.areas.some((a) => areas.includes(a)));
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
    return shown
      .filter((i) => i.preTick && !i.needsDate && !already.includes(i.id) && !unticked.includes(i.id))
      .sort(byPriority).map((i) => i.id);
  }

  /** The first time new areas are picked, pre-tick (as the app's confirm screen does). */
  function pretick(list) {
    const fresh = list.areas.filter((a) => !list.seen.includes(a));
    if (!fresh.length) return;
    list.items = [...list.items, ...preTicked(list.areas, list.items, fresh, list.unticked)];
    list.seen = [...list.seen, ...fresh];
    saveList(list);
  }

  /** The job's chosen frequency key: the stored choice when it is one of its choices, else the default. */
  function chosenKey(item, list = getList()) {
    if (item.oneOff) return undefined;
    const key = list.choices[item.id];
    return key && (item.choices || []).includes(key) && intervalFor(key, frequencies) ? key : item.every;
  }

  /* Step 2 */
  function renderPicks() {
    const list = getList();
    const items = new Set(list.items);
    const ul = $('[data-picks]');
    ul.replaceChildren(...suggestions(list.areas).map(({ item, area }) => {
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
      li.querySelector('.job-how').textContent = howTextFor(item, chosenKey(item, list), frequencies);
      li.querySelector('.pick-area').textContent = areaName[area] || '';
      return li;
    }));
  }

  /* Step 3 */
  let shownIds = '';

  /** One job on the list, with its "how often" choice and the gentle note (Spec 17 D.3). */
  function chosenItem(item) {
    const li = document.createElement('li');
    li.className = 'chosen-item';
    li.dataset.item = item.id;
    const b = document.createElement('b');
    b.textContent = item.title;
    if (item.oneOff) {
      // A one-off has nothing to choose here: Do asks for the date (Spec 11b; a list code can't carry it).
      const when = document.createElement('p');
      when.className = 'how-field';
      when.dataset.oneOff = item.id;
      when.textContent = howText(item) + '. Do asks for the date when you add it.';
      li.append(b, when);
      return li;
    }
    const label = document.createElement('label');
    label.className = 'how-field';
    const select = document.createElement('select');
    select.dataset.choice = item.id;
    for (const key of item.choices || [item.every]) {
      const option = document.createElement('option');
      option.value = key;
      option.textContent = capitalise(intervalPhrase(intervalFor(key, frequencies))) + (key === item.every ? ' (suggested)' : '');
      select.append(option);
    }
    const sr = document.createElement('span');
    sr.className = 'sr-only';
    sr.textContent = ' for ' + item.title;
    label.append('How often', sr, select);
    select.addEventListener('change', () => setChoice(item.id, select.value, item.every));
    const note = document.createElement('p');
    note.className = 'recommend';
    note.dataset.recommend = item.id;
    note.setAttribute('aria-live', 'polite');
    li.append(b, label, note);
    return li;
  }

  /** Keeps each select and note in step with the stored choices, without rebuilding the list. */
  function syncChoices(list) {
    for (const li of $$('[data-chosen] li')) {
      const item = byId.get(li.dataset.item);
      if (!item || item.oneOff) continue;
      const key = chosenKey(item, list);
      const select = li.querySelector('select');
      if (select.value !== key) select.value = key;
      const note = li.querySelector('[data-recommend]');
      const text = lessOften(item, key) && item.recommendNote ? item.recommendNote : '';
      if (note.textContent !== text) note.textContent = text;
      note.hidden = !text;
    }
  }

  /** { ordinal: frequency index } for jobs whose choice is not their default (LIST-FORMAT section 2). */
  function codeChoices(ids, list) {
    const out = {};
    for (const id of ids) {
      const item = byId.get(id);
      if (!item || item.oneOff) continue;
      const key = chosenKey(item, list);
      const index = frequencyIndex(key, frequencies);
      if (key !== item.every && index >= 0 && Number.isInteger(item.ordinal)) out[item.ordinal] = index;
    }
    return out;
  }

  function renderSend() {
    const list = getList();
    const ids = ordered(list.items);
    const n = ids.length;
    $('[data-send-title]').textContent = n ? 'Your list: ' + n + (n === 1 ? ' thing' : ' things') : 'Your list';
    $('[data-empty]').hidden = n > 0;
    $('[data-choose-hint]').hidden = n === 0;
    if (ids.join(' ') !== shownIds) {
      shownIds = ids.join(' ');
      $('[data-chosen]').replaceChildren(...ids.map((id) => chosenItem(byId.get(id))));
    }
    syncChoices(list);
    let raw;
    try {
      raw = encodeList({
        areas: list.areas,
        ordinals: ids.map((id) => byId.get(id).ordinal).filter((k) => Number.isInteger(k)),
        choices: codeChoices(ids, list),
      });
    } catch {
      // Too long for one code (LIST-FORMAT: at most 96 bytes), or anything else the encoder refuses.
      raw = null;
    }
    const tooLong = $('[data-too-long]');
    tooLong.hidden = raw != null || n === 0;
    tooLong.textContent = raw == null
      ? "This list is too long to fit in one code. Take a few jobs off, or set some back to how often we suggest, and try again."
      : '';
    $('[data-send-box]').hidden = n === 0 || raw == null;
    if (raw == null) {
      delete page.dataset.listCode;
      return;
    }
    const links = listLinks(raw);
    $('[data-code]').textContent = formatCode(raw);
    $('[data-play-link]').href = links.play;
    $('[data-app-link]').href = links.app;
    const web = $('[data-web-link]');
    web.href = '/l/' + raw;
    web.textContent = links.web;
    page.dataset.listCode = raw;
  }

  $$('[data-copy]').forEach((b) => b.addEventListener('click', () => {
    const raw = page.dataset.listCode;
    if (raw) copyText(b.dataset.copy === 'code' ? formatCode(raw) : listLinks(raw).web, $('[data-copied]'), b.dataset.copy === 'code' ? 'Code copied' : 'Link copied');
  }));
  $('[data-share]').addEventListener('click', () => {
    const raw = page.dataset.listCode;
    if (!raw) return;
    const n = ordered(getList().items).length;
    shareOrCopy({
      title: 'My Stuff You Should Do list',
      text: n + (n === 1 ? ' thing' : ' things') + ' to remember, for the Do app. Open the link, or type ' + formatCode(raw) + ' in Do.',
      url: listLinks(raw).web,
    }, $('[data-copied]'));
  });
  $('[data-clear]').addEventListener('click', () => {
    if (window.confirm('Clear your list in this browser?')) {
      clearList();
      go('areas');
    }
  });

  /* Steps */
  /** The step pills: reached steps are buttons that go back there; later ones are disabled. */
  function renderPills() {
    $$('[data-step-link]').forEach((b) => {
      const i = STEPS.indexOf(b.dataset.stepLink);
      b.disabled = i > reached;
      if (b.dataset.stepLink === step) b.setAttribute('aria-current', 'step');
      else b.removeAttribute('aria-current');
    });
  }

  function show(next, focus) {
    step = next;
    reached = Math.max(reached, STEPS.indexOf(next));
    $$('[data-step]').forEach((s) => { s.hidden = s.dataset.step !== next; });
    renderPills();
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
      pretick(list);
    }
    if (location.hash !== '#' + next) history.pushState(null, '', '#' + next);
    show(next, true);
  }

  $$('[data-go]').forEach((b) => b.addEventListener('click', () => go(b.dataset.go)));
  $$('[data-step-link]').forEach((b) => b.addEventListener('click', () => {
    const next = b.dataset.stepLink;
    if (next === step || STEPS.indexOf(next) > reached) return;
    go(next);
  }));
  window.addEventListener('popstate', () => {
    const h = location.hash.slice(1);
    show(STEPS.includes(h) ? h : 'areas', true);
  });

  onListChange(() => {
    if (step === 'send') renderSend();
    if (step === 'areas') renderAreas();
  });

  const h = location.hash.slice(1);
  show(STEPS.includes(h) ? h : getList().items.length ? 'send' : 'areas', false);
}

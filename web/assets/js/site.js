// Runs on every page: the "My list" count, add buttons, area page expanders and ticks,
// the "Where you live" panel, guide search and the suggest form. The pages work as plain
// HTML without it; this adds the list.
import {
  getList, addItems, removeItems, onListChange, getRegion, setRegion, onRegionChange, loadCatalogue,
} from './store.js';
import { regionName, visibleIn, localise, stateOf, countryOf, cleanRegion } from './lib/regions.js';
import { howText, intervalPhrase, lowerFirst, joinAnd, monthName, addAllLabel } from './lib/text.js';

const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];
const el = (tag, attrs = {}, ...kids) => {
  const e = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs)) {
    if (k === 'text') e.textContent = v;
    else if (v !== false && v != null) e.setAttribute(k, v === true ? '' : v);
  }
  for (const k of kids) if (k != null) e.append(k);
  return e;
};

/* ---------- Counts ---------- */

function renderCounts() {
  const n = getList().items.length;
  $$('[data-list-count]').forEach((e) => { e.textContent = String(n); });
  $$('[data-list-phrase]').forEach((e) => { e.textContent = n + (n === 1 ? ' job' : ' jobs') + ' on your list'; });
}

/* ---------- Add buttons ---------- */

function buttonText(style, n, on) {
  const all = on === n;
  const some = on > 0 && !all;
  if (style === 'single') return all ? 'On my list. Tap to remove' : 'Add to my list';
  if (style === 'job' || n === 1) {
    if (style === 'all' && n === 1) return all ? 'On my list' : 'Add it to my list';
    return all ? 'On my list' : 'Add to my list';
  }
  if (style === 'topic') return all ? 'On my list' : some ? 'Add the rest' : 'Add all ' + n;
  // 'all'
  if (all) return n === 2 ? 'Both on my list' : 'All on my list';
  if (some) return n === 2 ? 'Add the other one' : 'Add the rest';
  return addAllLabel(n);
}

function renderButtons() {
  const items = new Set(getList().items);
  $$('[data-add]').forEach((b) => {
    const ids = b.dataset.add.split(' ').filter(Boolean);
    const on = ids.filter((id) => items.has(id)).length;
    b.setAttribute('aria-pressed', on === ids.length ? 'true' : on > 0 ? 'mixed' : 'false');
    const t = b.querySelector('[data-text]');
    if (t) t.textContent = buttonText(b.dataset.style, ids.length, on);
  });
  $$('input[data-item]').forEach((c) => { c.checked = items.has(c.dataset.item); });
}

export function bindAddButtons(root = document) {
  $$('[data-add]', root).forEach((b) => {
    if (b.dataset.bound) return;
    b.dataset.bound = '1';
    b.addEventListener('click', () => {
      const ids = b.dataset.add.split(' ').filter(Boolean);
      const items = getList().items;
      if (ids.every((id) => items.includes(id))) removeItems(ids);
      else addItems(ids);
    });
  });
  $$('input[data-item]', root).forEach((c) => {
    if (c.dataset.bound) return;
    c.dataset.bound = '1';
    c.addEventListener('change', () => (c.checked ? addItems([c.dataset.item]) : removeItems([c.dataset.item])));
  });
  renderButtons();
}

/* ---------- Area page: "+N more" ---------- */

function bindExpanders() {
  $$('button[data-more]').forEach((b) => {
    const list = document.getElementById(b.getAttribute('aria-controls'));
    if (!list) return;
    b.addEventListener('click', () => {
      const open = b.getAttribute('aria-expanded') !== 'true';
      b.setAttribute('aria-expanded', String(open));
      list.hidden = !open;
      b.querySelector('[data-text]').textContent = open ? 'Hide jobs' : b.dataset.more;
    });
  });
}

/* ---------- Region selects and the "Where you live" panel ---------- */

function bindRegionSelects() {
  const sync = () => {
    const { code } = getRegion();
    $$('select[data-region-select]').forEach((s) => { s.value = code; });
  };
  $$('select[data-region-select]').forEach((s) => s.addEventListener('change', () => setRegion(s.value)));
  sync();
  onRegionChange(sync);
}

function regionsText(regions) {
  return joinAnd(regions.map((r) => (r === 'AU' ? 'Australia' : regionName(r))));
}

/** The panel's lines for one region: [{ text, link }]. */
export function localNotes(data, code) {
  const place = regionName(code);
  const notes = [];
  let missing = false;
  for (const item of data.items) {
    const lead = data.multi ? item.title + ': ' : place + ': ';
    if (!visibleIn(item, code)) {
      const hidden = (item.hiddenIn || []).some((h) => h === stateOf(code) || h === countryOf(code));
      notes.push({ text: (data.multi ? item.title + ': ' : '') + (hidden
        ? "Do doesn't suggest this in " + place + ', as it may not apply there.'
        : 'Do suggests this in ' + regionsText(item.regions) + ' only for now.') });
      continue;
    }
    const loc = localise(item, code);
    const how = lowerFirst(howText(item, loc.interval, { withMonth: !!countryOf(code) }));
    if (loc.hasRule) {
      notes.push({ text: lead + how + '.' + (loc.localWhy ? ' ' + loc.localWhy : '') });
    } else if (item.rulesVary) {
      missing = true;
      if (data.multi) notes.push({ text: lead + how + '.' });
    } else {
      notes.push({ text: lead + how + '. This one is the same wherever you live.' });
    }
  }
  if (missing) {
    notes.push({
      text: "We don't have local rules for " + (cleanRegion(code) ? place : 'where you are') + ' yet. Follow your local advice, and ',
      link: { href: '/suggest/?kind=fix&topic=' + encodeURIComponent(data.topic), text: 'tell us what it says' },
      after: '.',
    });
  }
  return notes;
}

/** Source lines for the region's rules: [text], one per place and note. */
export function localSourceLines(data, code, health) {
  const lines = [];
  for (const item of data.items) {
    const key = [stateOf(code), countryOf(code)].filter(Boolean).find((k) => item.localRules?.[k]?.hasSource);
    if (!key) continue;
    const place = key === 'AU' ? 'Australia' : regionName(key);
    const source = item.localRules[key].source;
    const text = source
      ? '[' + (health ? 'Source' : 'Link') + ' to add for ' + place + ': ' + source + ']'
      : '[Sources to be added for ' + place + ']';
    if (!lines.includes(text)) lines.push(text);
  }
  return lines;
}

function bindTopicPanel() {
  const dataEl = document.getElementById('topic-data');
  const list = document.querySelector('[data-local-notes]');
  if (!dataEl || !list) return;
  const data = JSON.parse(dataEl.textContent);
  const render = () => {
    const { code, chosen } = getRegion();
    list.replaceChildren(...localNotes(data, code).map((n) => el('li', {}, n.text,
      n.link ? el('a', { href: n.link.href, text: n.link.text }) : null, n.after || null)));
    const src = document.querySelector('[data-region-source]');
    if (src) src.textContent = chosen
      ? 'Your choice, saved in this browser. Change it any time.'
      : "Worked out from your browser's location settings. Change it any time.";
    for (const item of data.items) {
      const loc = localise(item, code);
      const visible = visibleIn(item, code);
      const how = document.querySelector('[data-how="' + item.id + '"]');
      if (how && visible) how.textContent = howText(item, loc.interval, { withMonth: !!countryOf(code) });
    }
    const sources = document.querySelector('[data-local-sources]');
    if (sources) {
      const lines = localSourceLines(data, code, sources.dataset.health === 'true');
      sources.replaceChildren(...lines.map((t) => el('li', { text: t })));
      sources.hidden = lines.length === 0;
    }
    const nag = document.querySelector('[data-nag-interval]');
    if (nag && data.items.length === 1) nag.textContent = intervalPhrase(localise(data.items[0], code).interval);
  };
  render();
  onRegionChange(render);
}

/* ---------- Guide: search and "coming up" ---------- */

export function searchItems(items, query) {
  const words = query.toLowerCase().split(/\s+/).filter(Boolean);
  if (!words.length) return [];
  return items
    .filter((i) => {
      const hay = [i.title, i.topicName, ...(i.keywords || [])].join(' ').toLowerCase();
      return words.every((w) => hay.includes(w));
    })
    .sort((a, b) => b.priority - a.priority);
}

async function bindGuide() {
  const input = document.querySelector('[data-search]');
  if (!input) return;
  const form = document.querySelector('[data-search-form]');
  const box = document.querySelector('[data-results]');
  const line = document.querySelector('[data-result-line]');
  const out = document.querySelector('[data-result-list]');
  let catalogue;
  try {
    catalogue = await loadCatalogue();
  } catch {
    return; // Search stays a plain form; the area pages still list everything.
  }
  const run = () => {
    const q = input.value.trim();
    const url = new URL(window.location.href);
    if (q) url.searchParams.set('q', q);
    else url.searchParams.delete('q');
    history.replaceState(null, '', url);
    if (!q) {
      box.hidden = true;
      return;
    }
    const found = searchItems(catalogue.items, q);
    box.hidden = false;
    if (found.length) {
      line.replaceChildren(found.length + ' found');
    } else {
      line.replaceChildren('Nothing found. ', el('a', { href: '/suggest/?what=' + encodeURIComponent(q), text: 'Suggest it?' }));
    }
    out.replaceChildren(...found.slice(0, 20).map((i) => el('li', {}, el('a', { class: 'result', href: i.url },
      el('b', { text: i.title }), el('span', { text: howText(i) })))));
  };
  form.addEventListener('submit', (e) => {
    e.preventDefault();
    run();
  });
  input.addEventListener('input', run);
  const q = new URL(window.location.href).searchParams.get('q');
  if (q) {
    input.value = q;
    run();
  }

  const seasonal = document.querySelector('[data-seasonal]');
  const renderSeasonal = () => {
    const { code } = getRegion();
    const now = new Date().getMonth() + 1;
    const next = (now % 12) + 1;
    const soon = catalogue.items
      .filter((i) => i.suggestedMonth && (i.suggestedMonth === now || i.suggestedMonth === next) && visibleIn(i, code))
      .sort((a, b) => b.priority - a.priority);
    if (!soon.length) {
      seasonal.hidden = true;
      return;
    }
    const months = [...new Set(soon.map((i) => i.suggestedMonth))];
    seasonal.querySelector('[data-seasonal-title]').textContent = months.length === 1 ? 'Coming up in ' + monthName(months[0]) : 'Coming up soon';
    seasonal.querySelector('[data-seasonal-text]').textContent = 'Worth doing soon: ' + joinAnd(soon.map((i) => lowerFirst(i.title))) + '.';
    const ids = soon.map((i) => i.id);
    const name = joinAnd(soon.map((i) => i.title));
    const b = el('button', { type: 'button', class: 'btn btn-dark', 'data-add': ids.join(' '), 'data-style': 'all', 'aria-pressed': 'false' },
      el('span', { 'data-text': true }), el('span', { class: 'sr-only', text: ': ' + name }));
    seasonal.querySelector('[data-seasonal-button]').replaceChildren(b);
    bindAddButtons(seasonal);
    seasonal.hidden = false;
  };
  renderSeasonal();
  onRegionChange(renderSeasonal);
}

/* ---------- Suggest form (sending is not wired up yet) ---------- */

function bindSuggest() {
  const form = document.querySelector('[data-suggest-form]');
  if (!form) return;
  const edit = document.querySelector('[data-suggest-edit]');
  const done = document.querySelector('[data-suggest-done]');
  const err = document.querySelector('[data-suggest-error]');
  const params = new URL(window.location.href).searchParams;
  if (params.get('kind') === 'fix') form.querySelector('input[value="fix"]').checked = true;
  if (params.get('what')) form.elements.what.value = params.get('what');
  form.addEventListener('submit', (e) => {
    e.preventDefault();
    if (!form.elements.what.value.trim()) {
      err.hidden = false;
      form.elements.what.setAttribute('aria-invalid', 'true');
      form.elements.what.focus();
      return;
    }
    err.hidden = true;
    form.elements.what.removeAttribute('aria-invalid');
    // Nothing is sent: there is no backend yet.
    edit.hidden = true;
    done.hidden = false;
    done.querySelector('[data-done-title]').focus();
  });
  done.querySelector('[data-suggest-again]').addEventListener('click', () => {
    form.reset();
    done.hidden = true;
    edit.hidden = false;
    form.elements.what.focus();
  });
}

/* ---------- Start ---------- */

renderCounts();
bindAddButtons();
bindExpanders();
bindRegionSelects();
bindTopicPanel();
bindGuide();
bindSuggest();
onListChange(() => {
  renderCounts();
  renderButtons();
});

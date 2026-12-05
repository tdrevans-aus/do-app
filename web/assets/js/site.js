// Runs on every page: the "My list" count, job tickboxes and their sliders, area page expanders,
// guide search and the suggest form. The pages work as plain HTML without it; this adds the list.
import { INFO_ICON } from './info.js';
import { getList, addItems, removeItems, onListChange, loadCatalogue } from './store.js';
import { intervalFor, intervalPhrase } from './lib/text.js';
import { chosenKey, renderRowControls } from './freq.js';
import { suggestionText, suggestionMailto, knownTopic, MAILTO_MAX } from './lib/suggest.js';
import { copyText } from './share.js';

const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];

// The header badge is the Google Play badge and goes straight to Google Play; on an iPhone or iPad
// it becomes the App Store badge and goes to the iPhone page (or the App Store once it's live).
const IOS = /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
if (IOS) {
  for (const a of $$('[data-ios-href]')) a.href = a.dataset.iosHref;
  for (const img of $$('img[data-ios-src]')) {
    img.src = img.dataset.iosSrc;
    img.alt = img.dataset.iosAlt;
    img.classList.add('is-ios');
  }
}
/** The i link to a job's own page, on a search result row. */
function infoLink(item) {
  const a = el('a', { class: 'pick-why', href: item.url, title: 'About this job' });
  a.innerHTML = INFO_ICON;
  a.append(el('span', { class: 'sr-only', text: 'About ' + item.title }));
  return a;
}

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

/* ---------- Tickbox rows, Select all and the slider (Spec 11b) ---------- */

// Every job is a tickbox row: ticking puts it on the browser list at once (section A). My list
// builds its own rows and handles their ticks itself.
function renderTicks() {
  const items = new Set(getList().items);
  $$('input[data-item]').forEach((c) => { c.checked = items.has(c.dataset.item); });
  $$('[data-topic-count]').forEach((e) => {
    const ids = e.dataset.topicCount.split(' ').filter(Boolean);
    e.innerHTML = ids.filter((id) => items.has(id)).length + ' of ' + ids.length + '<span class="sr-only"> ticked</span>';
  });
  $$('[data-select-all]').forEach((b) => {
    const ids = b.dataset.selectAll.split(' ').filter(Boolean);
    const all = ids.every((id) => items.has(id));
    b.querySelector('[data-text]').textContent = all ? 'Clear' : 'Select all';
    b.querySelector('[data-sr]').textContent = (all ? ' selection in ' : ' in ') + b.dataset.topicName;
  });
}

function bindTicks() {
  document.addEventListener('change', (e) => {
    const c = e.target;
    if (!(c instanceof HTMLInputElement) || !c.dataset.item || c.closest('[data-mylist]')) return;
    if (c.checked) addItems([c.dataset.item]);
    else removeItems([c.dataset.item]);
  });
  $$('[data-select-all]').forEach((b) => b.addEventListener('click', () => {
    const ids = b.dataset.selectAll.split(' ').filter(Boolean);
    const items = getList().items;
    if (ids.every((id) => items.includes(id))) {
      removeItems(ids);
      return;
    }
    addItems(ids);
    // Select all on a rolled-up topic opens it, so the sliders it shows are in sight.
    const list = b.getAttribute('aria-controls') && document.getElementById(b.getAttribute('aria-controls'));
    const more = list && document.querySelector(`button[data-more][aria-controls="${list.id}"], button[data-topic-toggle][aria-controls="${list.id}"]`);
    if (more && more.getAttribute('aria-expanded') !== 'true') more.click();
  }));
  renderTicks();
}

// The slider under each ticked row, and "Do will nag you every month" following the choice.
let sliderData = null;
function renderSliders() {
  if (!sliderData) return;
  renderRowControls(document, sliderData.byId, sliderData.frequencies);
  const list = getList();
  $$('[data-nag-interval]').forEach((e) => {
    const item = sliderData.byId.get(e.dataset.nagInterval);
    const interval = item && intervalFor(chosenKey(item, sliderData.frequencies, list), sliderData.frequencies);
    if (interval) e.textContent = intervalPhrase(interval);
  });
}

async function bindSliders() {
  if (!document.querySelector('[data-freq-slot], [data-nag-interval]') || document.querySelector('[data-mylist]')) return;
  try {
    const catalogue = await loadCatalogue();
    sliderData = { byId: new Map(catalogue.items.map((i) => [i.id, i])), frequencies: catalogue.frequencies || [] };
  } catch {
    return; // The tickboxes still work; the list keeps each job's suggested frequency.
  }
  renderSliders();
}

/* ---------- Area page: "+N more" ---------- */

function bindExpanders() {
  // Area pages: a topic row opens to its jobs.
  $$('button[data-topic-toggle]').forEach((b) => {
    const list = document.getElementById(b.getAttribute('aria-controls'));
    if (!list) return;
    b.addEventListener('click', () => {
      const open = b.getAttribute('aria-expanded') !== 'true';
      b.setAttribute('aria-expanded', String(open));
      list.hidden = !open;
    });
  });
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
    const on = new Set(getList().items);
    out.replaceChildren(...found.slice(0, 20).map((i) => {
      const id = 'cb-search-' + i.id;
      const box = el('input', { type: 'checkbox', id, 'data-item': i.id });
      box.checked = on.has(i.id);
      return el('li', { class: 'job-row', 'data-row': '' },
        el('div', { class: 'job' }, box,
          el('label', { for: id }, el('span', { class: 'job-title', text: i.title })),
          infoLink(i)),
        el('div', { class: 'freq-slot', 'data-freq-slot': '' }));
    }));
    if (!sliderData) sliderData = { byId: new Map(catalogue.items.map((x) => [x.id, x])), frequencies: catalogue.frequencies || [] };
    renderSliders();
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
}

/* ---------- Suggest form (by email: there is no server) ---------- */

function bindSuggest() {
  const form = document.querySelector('[data-suggest-form]');
  if (!form) return;
  const main = document.querySelector('[data-suggest]');
  const email = main.dataset.email;
  const edit = document.querySelector('[data-suggest-edit]');
  const done = document.querySelector('[data-suggest-done]');
  const err = document.querySelector('[data-suggest-error]');
  const params = new URL(window.location.href).searchParams;
  // Only a known topic id goes into the email: the topic isn't shown on the page, so a crafted
  // link must not be able to add text the visitor never sees (QA launch prep L1).
  const topic = knownTopic(params.get('topic'), (main.dataset.topics || '').split(' '));
  if (params.get('kind') === 'fix') form.querySelector('input[value="fix"]').checked = true;
  if (params.get('what')) form.elements.what.value = params.get('what').slice(0, form.elements.what.maxLength > 0 ? form.elements.what.maxLength : 1500);
  const text = () => suggestionText({
    kind: form.elements.kind.value, what: form.elements.what.value, often: form.elements.often.value,
    source: form.elements.source.value, name: form.elements.name.value, topic,
  });
  const valid = () => {
    if (!form.elements.what.value.trim()) {
      err.hidden = false;
      form.elements.what.setAttribute('aria-invalid', 'true');
      form.elements.what.focus();
      return false;
    }
    err.hidden = true;
    form.elements.what.removeAttribute('aria-invalid');
    return true;
  };
  // Every mailto link carries the suggestion once there is one.
  const syncLinks = () => {
    const href = form.elements.what.value.trim() ? suggestionMailto(email, text()) : suggestionMailto(email, '').replace(/&body=$/, '');
    document.querySelectorAll('[data-mailto]').forEach((a) => { a.href = href; });
  };
  form.addEventListener('input', syncLinks);
  form.addEventListener('change', syncLinks);
  syncLinks();
  form.addEventListener('submit', (e) => {
    e.preventDefault();
    if (!valid()) return;
    syncLinks();
    const href = suggestionMailto(email, text());
    // Too long for some email apps: ask for a copy and paste instead of opening one.
    const tooLong = href.length > MAILTO_MAX;
    done.querySelector('[data-sent-note]').hidden = tooLong;
    done.querySelector('[data-too-long]').hidden = !tooLong;
    done.querySelector('[data-done-title]').textContent = tooLong ? 'Copy your suggestion' : 'Almost there';
    edit.hidden = true;
    done.hidden = false;
    done.querySelector('[data-done-title]').focus();
    if (!tooLong) window.location.href = href;
  });
  document.querySelectorAll('[data-suggest-copy]').forEach((b) => b.addEventListener('click', () => {
    if (!done.hidden || valid()) {
      const status = b.closest('[data-suggest-edit], [data-suggest-done]').querySelector('[data-suggest-status]');
      copyText(text(), status, 'Copied. Paste it into an email to ' + email + '.');
    }
  }));
  done.querySelector('[data-suggest-again]').addEventListener('click', () => {
    form.reset();
    syncLinks();
    document.querySelectorAll('[data-suggest-status]').forEach((p) => { p.textContent = ''; });
    done.hidden = true;
    edit.hidden = false;
    form.elements.what.focus();
  });
}

/* ---------- Start ---------- */

renderCounts();
bindTicks();
bindExpanders();
bindSliders();
bindGuide();
bindSuggest();
onListChange(() => {
  renderCounts();
  renderTicks();
  renderSliders();
});

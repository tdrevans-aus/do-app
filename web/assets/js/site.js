// Runs on every page: the "My list" count, add buttons, area page expanders and ticks,
// guide search and the suggest form. The pages work as plain HTML without it; this adds the list.
import { getList, addItems, removeItems, onListChange, loadCatalogue } from './store.js';
import { howText, addAllLabel } from './lib/text.js';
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
bindAddButtons();
bindExpanders();
bindGuide();
bindSuggest();
onListChange(() => {
  renderCounts();
  renderButtons();
});

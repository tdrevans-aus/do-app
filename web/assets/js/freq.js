// How often, under a ticked job (Spec 21, Tim, 7 Dec 2026): "Every [1 to 99] [days / weeks /
// months / years]", with the job's default shown as recommended and a way back to it. It
// replaced Spec 11b's slider of 3 to 5 stops. Used on area pages, job pages, search results and
// My list.
//
// Storage (store.js choices): an interval that is one of the job's `choices` is kept as its
// frequency key ("3months"), as before; any other is "custom:<every>:<UNIT>". The list code is
// still version 2 (Spec 21 section 5), so only the first kind travels to Do; the control says
// when a choice does not.
import { getList, setChoice } from './store.js';
import { howText, intervalFor, intervalPhrase, capitalise } from './lib/text.js';

let uid = 0;
const UNIT_KEYS = ['DAY', 'WEEK', 'MONTH', 'YEAR'];
const MAX_EVERY = 99;
// Rough days per unit, only to tell "less often than recommended" for the recommendNote.
const DAYS = { DAY: 1, WEEK: 7, MONTH: 30.4, YEAR: 365 };

const sameInterval = (a, b) => !!a && !!b && a.every === b.every && a.unit === b.unit;

/** { every, unit } from "custom:6:MONTH", or null. */
export function parseCustom(value) {
  const m = /^custom:(\d{1,2}):(DAY|WEEK|MONTH|YEAR)$/.exec(value || '');
  if (!m || Number(m[1]) < 1) return null;
  return { every: Number(m[1]), unit: m[2] };
}

/** The job's frequency key among its choices that is exactly this interval, if any. */
function keyFor(item, interval, frequencies) {
  return (item.choices || []).find((k) => sameInterval(intervalFor(k, frequencies), interval));
}

/** The stored key when it is one of the job's choices, else its default. */
function chosenKey(item, frequencies, list) {
  const key = list.choices[item.id];
  return key && (item.choices || []).includes(key) && intervalFor(key, frequencies) ? key : item.every;
}

/** The interval the visitor chose for the job, or its default. Null for a one-off. */
export function chosenInterval(item, frequencies, list = getList()) {
  if (item.oneOff) return null;
  return parseCustom(list.choices[item.id]) || intervalFor(chosenKey(item, frequencies, list), frequencies) || item.interval;
}

/** The frequency key the version 2 list code carries: the default when the choice can't travel. */
export function codeKey(item, frequencies, list = getList()) {
  const custom = parseCustom(list.choices[item.id]);
  if (!custom) return chosenKey(item, frequencies, list);
  return keyFor(item, custom, frequencies) || item.every;
}

/** The control for one job. A one-off says when Do reminds you. */
export function frequencyControl(item, frequencies) {
  const box = document.createElement('div');
  box.className = 'freq';
  box.dataset.freq = item.id;
  if (item.oneOff) {
    const p = document.createElement('p');
    p.className = 'freq-note';
    p.textContent = howText(item) + '. Do asks for the date when you add it.';
    box.append(p);
    return box;
  }
  const id = 'freq-' + item.id + '-' + ++uid;
  const rec = item.interval;
  box.innerHTML = '<div class="freq-line"><span class="freq-label" aria-hidden="true">How often</span>'
    + '<span class="freq-pick"><span class="freq-every">Every</span><input type="number" class="freq-num" inputmode="numeric" min="1" max="' + MAX_EVERY + '" step="1">'
    + '<select class="freq-unit"></select></span></div>'
    + '<p class="freq-recline"><span class="freq-rec"></span><button type="button" class="freq-reset" hidden>Use recommended</button></p>'
    + '<p class="recommend" hidden></p><p class="freq-hint freq-travel" hidden></p>';
  const num = box.querySelector('.freq-num');
  const unit = box.querySelector('.freq-unit');
  const recEl = box.querySelector('.freq-rec');
  const reset = box.querySelector('.freq-reset');
  const note = box.querySelector('.recommend');
  const travel = box.querySelector('.freq-travel');
  num.id = id;
  num.setAttribute('aria-label', 'How often for ' + item.title + ': every how many');
  unit.setAttribute('aria-label', 'How often for ' + item.title + ': days, weeks, months or years');
  // The name starts with the visible words (WCAG 2.5.3).
  reset.setAttribute('aria-label', 'Use recommended, ' + intervalPhrase(rec) + ', for ' + item.title);
  if (item.needsDate) {
    const date = document.createElement('p');
    date.className = 'freq-hint';
    date.textContent = 'Do asks for the next due date when you add it.';
    box.append(date);
  }
  // "day" or "days", to match the number.
  const fillUnits = (n) => {
    const keep = unit.value;
    unit.replaceChildren(...UNIT_KEYS.map((u) => Object.assign(document.createElement('option'), {
      value: u, textContent: intervalPhrase({ every: n, unit: u }).split(' ').pop(),
    })));
    if (keep) unit.value = keep;
  };
  const show = (interval) => {
    num.value = String(interval.every);
    fillUnits(interval.every);
    unit.value = interval.unit;
    box.dataset.label = capitalise(intervalPhrase(interval)); // "Every 3 months", for tests and tools
    const isRec = sameInterval(interval, rec);
    recEl.textContent = isRec ? 'Recommended' : 'Recommended: ' + intervalPhrase(rec);
    recEl.classList.toggle('is-rec', isRec);
    reset.hidden = isRec;
    const less = DAYS[interval.unit] * interval.every > DAYS[rec.unit] * rec.every;
    const noteText = less && item.recommendNote ? item.recommendNote : '';
    note.textContent = noteText;
    note.hidden = !noteText;
    const travels = isRec || !!keyFor(item, interval, frequencies);
    travel.textContent = travels ? '' : "Do can't take this interval from a list yet, so it starts at " + intervalPhrase(rec) + ' and you can change it in the app.';
    travel.hidden = travels;
  };
  const save = () => {
    const n = Math.max(1, Math.min(MAX_EVERY, Math.round(Number(num.value)) || 1));
    const interval = { every: n, unit: unit.value };
    const value = sameInterval(interval, rec) ? null : keyFor(item, interval, frequencies) || 'custom:' + n + ':' + unit.value;
    setChoice(item.id, value, item.every);
    show(interval);
  };
  num.addEventListener('input', () => { if (Number(num.value) >= 1) fillUnits(Number(num.value)); });
  num.addEventListener('change', save);
  unit.addEventListener('change', save);
  reset.addEventListener('click', () => { setChoice(item.id, null, item.every); show(rec); num.focus(); });
  box.sync = (list) => {
    if (box.contains(document.activeElement)) return; // not while someone is typing in it
    show(chosenInterval(item, frequencies, list));
  };
  box.sync(getList());
  return box;
}

/**
 * Every row with a job tickbox ([data-row] holding input[data-item] and a [data-freq-slot])
 * shows the control under it while ticked, and none while unticked.
 */
export function renderRowControls(root, byId, frequencies) {
  const list = getList();
  const on = new Set(list.items);
  for (const row of root.querySelectorAll('[data-row]')) {
    const box = row.querySelector('input[data-item]');
    const slot = row.querySelector('[data-freq-slot]');
    const item = box && byId.get(box.dataset.item);
    if (!slot || !item) continue;
    const ticked = on.has(item.id);
    const current = slot.querySelector('[data-freq]');
    if (!ticked) {
      if (current) slot.replaceChildren();
    } else if (!current) {
      slot.append(frequencyControl(item, frequencies));
    } else if (current.sync) {
      current.sync(list);
    }
  }
}

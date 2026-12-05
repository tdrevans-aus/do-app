// Spec 11b section B: how often, as a slider under a ticked job. One stop per key in the job's
// `choices` (most often first), starting on its `every` default or the visitor's stored choice.
// The label comes from the shared frequency table. A recommendNote shows when a less-often stop
// is chosen. Used on area pages, topic pages, search results and My list.
import { getList, setChoice } from './store.js';
import { howText, intervalFor, intervalPhrase, lessOften } from './lib/text.js';

let uid = 0;

/** The job's chosen key: the stored choice when it is one of its choices, else the default. */
export function chosenKey(item, frequencies, list = getList()) {
  if (item.oneOff) return undefined;
  const key = list.choices[item.id];
  return key && (item.choices || []).includes(key) && intervalFor(key, frequencies) ? key : item.every;
}

/*
 * Prototype (Tim, 5 Dec 2026): "pick any interval" on a couple of jobs, to try before it goes to
 * the app. A free choice is stored as "custom:<every>:<UNIT>". The list code can only carry the
 * shared table's intervals that the job offers, so a free choice that is not one of them travels
 * as the job's default for now, and the control says so.
 */
export const ANY_INTERVAL = new Set(['health-dentist', 'health-eye-test']);
const UNIT_KEYS = ['DAY', 'WEEK', 'MONTH', 'YEAR'];
const MAX_EVERY = 99;

/** { every, unit } from "custom:6:MONTH", or null. */
export function parseCustom(value) {
  const m = /^custom:(\d{1,2}):(DAY|WEEK|MONTH|YEAR)$/.exec(value || '');
  if (!m || Number(m[1]) < 1) return null;
  return { every: Number(m[1]), unit: m[2] };
}

const sameInterval = (a, b) => !!a && !!b && a.every === b.every && a.unit === b.unit;

/** The interval the visitor chose for the job, or its default. */
export function chosenInterval(item, frequencies, list = getList()) {
  if (item.oneOff) return null;
  return parseCustom(list.choices[item.id]) || intervalFor(chosenKey(item, frequencies, list), frequencies) || item.interval;
}

/** The frequency key the list code carries: a free choice only when it is one of the job's choices. */
export function codeKey(item, frequencies, list = getList()) {
  const custom = parseCustom(list.choices[item.id]);
  if (!custom) return chosenKey(item, frequencies, list);
  return (item.choices || []).find((k) => sameInterval(intervalFor(k, frequencies), custom)) || item.every;
}

/** "Every month", from the shared table (docs/catalogue/frequencies.json). */
export function labelFor(key, frequencies) {
  const f = (frequencies || []).find((x) => x && x.key === key);
  return f ? f.label : '';
}

/**
 * The control for one job. A one-off says when Do reminds you; a job with fewer than two
 * choices shows its one label; anything else is a slider.
 */
export function frequencyControl(item, frequencies) {
  if (ANY_INTERVAL.has(item.id) && !item.oneOff) return anyIntervalControl(item, frequencies);
  const box = document.createElement('div');
  box.className = 'freq';
  box.dataset.freq = item.id;
  const choices = (item.choices || []).filter((k) => intervalFor(k, frequencies));
  if (item.oneOff || choices.length < 2) {
    const p = document.createElement('p');
    p.className = 'freq-note';
    p.textContent = item.oneOff
      ? howText(item) + '. Do asks for the date when you add it.'
      : labelFor(chosenKey(item, frequencies), frequencies) || howText(item);
    box.append(p);
    return box;
  }
  const id = 'freq-' + item.id + '-' + ++uid;
  // One line: "How often", the slider, then the current label (Tim, 5 Dec 2026: keep it compact).
  box.innerHTML = '<div class="freq-line"><label class="freq-label">How often<span class="sr-only"></span></label>'
    + '<input type="range" class="freq-range" min="0" step="1"><span class="freq-read"><output class="freq-value"></output><span class="freq-rec"></span></span></div>'
    + '<p class="recommend" hidden></p>';
  const label = box.querySelector('label');
  const input = box.querySelector('input');
  const output = box.querySelector('output');
  const note = box.querySelector('.recommend');
  const rec = box.querySelector('.freq-rec');
  label.htmlFor = id;
  label.querySelector('.sr-only').textContent = ' for ' + item.title;
  input.id = id;
  input.max = String(choices.length - 1);
  // A tick mark at each stop (shown by Chromium browsers; the thumb snaps to them everywhere).
  const marks = document.createElement('datalist');
  marks.id = id + '-stops';
  marks.append(...choices.map((_, i) => Object.assign(document.createElement('option'), { value: String(i) })));
  input.setAttribute('list', marks.id);
  input.after(marks);
  output.htmlFor = id;
  if (item.needsDate) {
    const date = document.createElement('p');
    date.className = 'freq-hint';
    date.textContent = 'Do asks for the next due date when you add it.';
    box.append(date);
  }

  const show = (key) => {
    const text = labelFor(key, frequencies);
    input.value = String(choices.indexOf(key));
    input.setAttribute('aria-valuetext', text);
    output.textContent = text;
    // The catalogue default is the recommended interval (Tim, 5 Dec 2026): say so on it, and
    // name it when another stop is chosen.
    const isRec = key === item.every;
    rec.textContent = isRec ? 'Recommended' : 'Recommended: ' + labelFor(item.every, frequencies).toLowerCase();
    rec.classList.toggle('is-rec', isRec);
    const noteText = lessOften(item, key) && item.recommendNote ? item.recommendNote : '';
    note.textContent = noteText;
    note.hidden = !noteText;
  };
  const keyAt = () => choices[Math.max(0, Math.min(choices.length - 1, Number(input.value)))];
  input.addEventListener('input', () => show(keyAt()));
  input.addEventListener('change', () => setChoice(item.id, keyAt(), item.every));
  box.sync = (list) => {
    if (document.activeElement === input) return; // not while someone is dragging it
    show(chosenKey(item, frequencies, list));
  };
  box.sync(getList());
  return box;
}

/** "Every [n] [days/weeks/months/years]", with the recommended interval beside it. */
function anyIntervalControl(item, frequencies) {
  const box = document.createElement('div');
  box.className = 'freq freq-any';
  box.dataset.freq = item.id;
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
  const fillUnits = (n) => {
    const keep = unit.value;
    unit.replaceChildren(...UNIT_KEYS.map((u) => {
      const label = intervalPhrase({ every: n, unit: u }).split(' ').pop();
      return Object.assign(document.createElement('option'), { value: u, textContent: label });
    }));
    if (keep) unit.value = keep;
  };
  const show = (interval) => {
    num.value = String(interval.every);
    fillUnits(interval.every);
    unit.value = interval.unit;
    const isRec = sameInterval(interval, rec);
    recEl.textContent = isRec ? 'Recommended' : 'Recommended: ' + intervalPhrase(rec);
    recEl.classList.toggle('is-rec', isRec);
    reset.hidden = isRec;
    // Less often than recommended: the catalogue's note, when it has one.
    const days = (i) => i.every * { DAY: 1, WEEK: 7, MONTH: 30.4, YEAR: 365 }[i.unit];
    const noteText = days(interval) > days(rec) && item.recommendNote ? item.recommendNote : '';
    note.textContent = noteText;
    note.hidden = !noteText;
    const carried = (item.choices || []).some((k) => sameInterval(intervalFor(k, frequencies), interval)) || isRec;
    travel.textContent = carried ? '' : 'Test only: Do can\'t take this interval from a list yet, so it starts at ' + intervalPhrase(rec) + ' and you can change it in the app.';
    travel.hidden = carried;
  };
  const save = () => {
    const n = Math.max(1, Math.min(MAX_EVERY, Math.round(Number(num.value)) || 1));
    const interval = { every: n, unit: unit.value };
    setChoice(item.id, sameInterval(interval, rec) ? null : 'custom:' + n + ':' + unit.value, item.every);
    show(interval);
  };
  num.addEventListener('input', () => { if (Number(num.value) >= 1) fillUnits(Number(num.value)); });
  num.addEventListener('change', save);
  unit.addEventListener('change', save);
  reset.addEventListener('click', () => { setChoice(item.id, null, item.every); show(rec); num.focus(); });
  box.sync = (list) => {
    if (box.contains(document.activeElement)) return;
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

// Spec 11b section B: how often, as a slider under a ticked job. One stop per key in the job's
// `choices` (most often first), starting on its `every` default or the visitor's stored choice.
// The label comes from the shared frequency table. A recommendNote shows when a less-often stop
// is chosen. Used on area pages, topic pages, search results and My list.
import { getList, setChoice } from './store.js';
import { howText, intervalFor, lessOften } from './lib/text.js';

let uid = 0;

/** The job's chosen key: the stored choice when it is one of its choices, else the default. */
export function chosenKey(item, frequencies, list = getList()) {
  if (item.oneOff) return undefined;
  const key = list.choices[item.id];
  return key && (item.choices || []).includes(key) && intervalFor(key, frequencies) ? key : item.every;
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

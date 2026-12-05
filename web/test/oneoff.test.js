// Spec 11b: one-off items (schema 4). Built from a fixture made from the current snapshot, so
// these checks run before web/catalogue/ is refreshed from the app (PR #34).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { loadJson, buildModel, checkCatalogue, frequencyTable, CATALOGUE_PATH, ORDINALS_PATH, FREQUENCIES_PATH } from '../src/catalogue.js';
import { renderSite, clientCatalogue } from '../src/build.js';
import { howText, howTextFor, questionForItem, oneOffPhrase } from '../src/lib/text.js';
import { choiceKey } from '../src/lib/listcode.js';

const ID = 'renter-inspection-prep';
const ordinals = loadJson(ORDINALS_PATH);
const frequencyFile = loadJson(FREQUENCIES_PATH);
const frequencies = frequencyTable(frequencyFile);

/** The snapshot as schema 4, with the rental inspection as Spec 11b's one-off. */
function schema4(change = {}) {
  const c = structuredClone(loadJson(CATALOGUE_PATH));
  c.schema = 4;
  const item = c.items.find((i) => i.id === ID);
  delete item.every;
  delete item.choices;
  delete item.interval;
  Object.assign(item, { oneOff: true, needsDate: true, remindDaysBefore: 2 }, change);
  return c;
}

const model = buildModel(schema4(), ordinals, frequencyFile);
const pages = renderSite(model);
const item = model.byId.get(ID);
const unescape = (s) => s.replace(/&#39;/g, "'").replace(/&quot;/g, '"').replace(/&amp;/g, '&');

test('one-off: schema 4 loads, and schema 3 still does', () => {
  assert.equal(item.oneOff, true);
  assert.equal(item.remindDaysBefore, 2);
  assert.doesNotThrow(() => buildModel(loadJson(CATALOGUE_PATH), ordinals, frequencyFile));
  // remindDaysBefore defaults to 0.
  assert.equal(buildModel(schema4({ remindDaysBefore: undefined }), ordinals, frequencyFile).byId.get(ID).remindDaysBefore, 0);
});

test('one-off: the loader refuses a bad one-off', () => {
  const bad = (change, re) => assert.throws(() => checkCatalogue(schema4(change), ordinals, frequencies), re);
  bad({ needsDate: false }, /one-off without needsDate/);
  bad({ every: 'year' }, /one-off with every/);
  bad({ choices: ['year'] }, /one-off with choices/);
  bad({ interval: { every: 1, unit: 'YEAR' } }, /one-off with interval/);
  bad({ remindDaysBefore: -1 }, /remindDaysBefore/);
  bad({ remindDaysBefore: 1.5 }, /remindDaysBefore/);
  const s3 = schema4();
  s3.schema = 3;
  assert.throws(() => checkCatalogue(s3, ordinals, frequencies), /one-off in a schema 3/);
  const s5 = schema4();
  s5.schema = 5;
  assert.throws(() => checkCatalogue(s5, ordinals, frequencies), /expected 3 or 4/);
  // Repeating items still follow Spec 17.
  const rep = schema4();
  delete rep.items.find((i) => i.id === 'home-smoke-alarm-test').every;
  assert.throws(() => checkCatalogue(rep, ordinals, frequencies), /unknown default frequency/);
});

test('one-off: wording', () => {
  assert.equal(howText(item), 'Once, 2 days before the date you add');
  assert.equal(howTextFor(item, 'year', frequencies), 'Once, 2 days before the date you add');
  assert.equal(oneOffPhrase({ oneOff: true, remindDaysBefore: 1 }), 'the day before the date you add');
  assert.equal(oneOffPhrase({ oneOff: true, remindDaysBefore: 0 }), 'on the date you add');
  assert.equal(questionForItem(item), 'When should you get ready for the rental inspection?');
  assert.equal(choiceKey(item, 7, frequencies.map((f) => f.key)), undefined, 'a code carries no frequency for it');
});

test('one-off: AT-7, no frequency in the picker, leads or data for the rental inspection', () => {
  const freq = /every (3 months|year|\d+ \w+|month|week)/i;
  for (const p of pages) {
    const h = unescape(p.html);
    for (const m of h.matchAll(new RegExp('data-how="' + ID + '">([^<]+)<', 'g'))) assert.equal(m[1], howText(item), p.path);
    for (const m of h.matchAll(new RegExp('id="cb-[a-z]+-' + ID + '"[\\s\\S]*?class="job-how">([^<]+)<', 'g'))) assert.equal(m[1], howText(item), p.path);
    const lead = h.match(new RegExp('<p class="topic-lead">' + item.title + '([^<]*)<'));
    if (lead) assert.equal(freq.test(lead[1]), false, p.path + ': ' + lead[1]);
  }
  const topic = model.topicMap.get(item.topic.id);
  const page = unescape(pages.find((p) => p.path === topic.path).html);
  assert.equal(page.includes('data-choices="' + ID + '"'), false);
  assert.ok(page.includes(questionForItem(item)));
  if (topic.items.length === 1) assert.ok(page.includes('Do will remind you 2 days before the date you add.'));
  const client = clientCatalogue(model).items.find((i) => i.id === ID);
  assert.deepEqual([client.oneOff, client.remindDaysBefore, client.every, client.choices], [true, 2, undefined, undefined]);
  assert.equal(client.interval, undefined);
});

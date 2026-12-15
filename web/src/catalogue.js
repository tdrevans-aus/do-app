// Loads the app's catalogue asset and the shared ordinals, checks them, and works out the
// site's structure: areas, topics (with their lead), related topics. Node only (build time).

import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import path from 'node:path';
import { AREA_BITS } from './lib/listcode.js';

const HERE = path.dirname(fileURLToPath(import.meta.url));
export const REPO_ROOT = path.resolve(HERE, '..', '..');
// The website reads a read-only snapshot of the catalogue in web/catalogue/ (see
// web/catalogue/SOURCE.md). The app on main is being rebuilt separately; until its asset
// matches, the site builds from this copy. `npm run check-catalogue` compares them.
export const SNAPSHOT_DIR = path.join(REPO_ROOT, 'web/catalogue');
export const CATALOGUE_PATH = path.join(SNAPSHOT_DIR, 'sysd.json');
export const ORDINALS_PATH = path.join(SNAPSHOT_DIR, 'ordinals.json');
export const FREQUENCIES_PATH = path.join(SNAPSHOT_DIR, 'frequencies.json');
// Where the app and docs keep the same files (compared, never read for the build).
export const APP_COPIES = {
  'sysd.json': path.join(REPO_ROOT, 'app/src/main/assets/catalogue/sysd.json'),
  'ordinals.json': path.join(REPO_ROOT, 'docs/catalogue/ordinals.json'),
  'frequencies.json': path.join(REPO_ROOT, 'docs/catalogue/frequencies.json'),
};

/**
 * Areas in the app's fixed order. The ids are the catalogue's (and the list format's area
 * flags); the rest is site copy. Areas are fixed by the list format, so adding items never
 * needs a change here.
 */
export const AREAS = [
  { id: 'home', slug: 'home', name: 'A home I own', short: 'Home',
    h1: 'Home maintenance: what to do and how often',
    intro: "The jobs that keep a home safe and save money later." },
  { id: 'renter', slug: 'renting', name: 'A rental', short: 'Rental',
    h1: 'Renting: what to do and how often',
    intro: 'The jobs that keep a rental in good shape and your paperwork in order.' },
  { id: 'car', slug: 'car', name: 'A car', short: 'Car',
    h1: 'Car care: what to do and how often',
    intro: 'The checks and renewals that keep a car safe, legal and running well.' },
  { id: 'kids', slug: 'kids', name: 'Kids', short: 'Kids',
    h1: 'Kids: what to keep on top of and how often',
    intro: 'Check-ups, school paperwork and the gear they grow out of.' },
  { id: 'pets', slug: 'pets', name: 'Pets', short: 'Pets',
    h1: 'Pet care: what to do and how often',
    intro: 'The treatments, vet visits and paperwork that keep pets healthy and safe.' },
  { id: 'health', slug: 'health', name: 'My health', short: 'Health',
    h1: 'Your health: check-ups and how often',
    intro: 'The check-ups and health admin that are easy to put off. Your doctor or health professional can tell you what is right for you.' },
  { id: 'money', slug: 'money', name: 'Money and admin', short: 'Money',
    h1: 'Money and admin: what to check and how often',
    intro: 'Renewals, reviews and paperwork that cost you if they slip.' },
  { id: 'digital', slug: 'digital', name: 'Digital life', short: 'Digital',
    h1: 'Your digital life: what to do and how often',
    intro: 'Backups, passwords and updates that keep your devices and accounts safe.' },
];

export const GUIDE_PATH = '/stuff-you-should-do/';

export function loadJson(file) {
  return JSON.parse(readFileSync(file, 'utf8'));
}

/**
 * The shared frequency table (docs/catalogue/frequencies.json) as an array indexed by the
 * number a list code carries: [{ index, key, every, unit, label }].
 */
export function frequencyTable(file) {
  const table = [];
  for (const f of file.frequencies || []) table[f.index] = { index: f.index, key: f.key, every: f.every, unit: f.unit, label: f.label };
  return table;
}

/** True for a real calendar date written YYYY-MM-DD. */
export function isIsoDate(s) {
  if (typeof s !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(s)) return false;
  const d = new Date(s + 'T00:00:00Z');
  return !Number.isNaN(d.getTime()) && d.toISOString().slice(0, 10) === s;
}

/** Throws with every problem found, so a bad catalogue never builds. */
export function checkCatalogue(catalogue, ordinalsFile, frequencies = []) {
  const problems = [];
  // Schema 4 (Spec 11b) adds one-off items; a schema 3 file still loads.
  if (catalogue.schema !== 3 && catalogue.schema !== 4) problems.push('Catalogue schema is ' + catalogue.schema + ', expected 3 or 4');
  const byKey = new Map(frequencies.filter(Boolean).map((f) => [f.key, f]));
  const ordinals = ordinalsFile.ordinals || {};
  const seenIds = new Set();
  const seenOrdinals = new Map();
  for (const [id, n] of Object.entries(ordinals)) {
    if (!Number.isInteger(n) || n < 0) problems.push('Ordinal for ' + id + ' is not a whole number');
    if (seenOrdinals.has(n)) problems.push('Ordinal ' + n + ' is shared by ' + seenOrdinals.get(n) + ' and ' + id);
    seenOrdinals.set(n, id);
  }
  const retired = new Set(ordinalsFile.retired || []);
  for (const id of retired) if (!(id in ordinals)) problems.push('Retired id ' + id + ' has no ordinal');
  const topicNames = new Map();
  const topicCategory = new Map();
  for (const item of catalogue.items) {
    if (seenIds.has(item.id)) problems.push('Duplicate item id ' + item.id);
    seenIds.add(item.id);
    if (!(item.id in ordinals)) problems.push('Item ' + item.id + ' has no ordinal in docs/catalogue/ordinals.json');
    if (retired.has(item.id)) problems.push('Item ' + item.id + ' is marked retired');
    if (!item.topic || !item.topic.id) problems.push('Item ' + item.id + ' has no topic');
    else {
      const t = item.topic.id;
      if (topicNames.has(t) && topicNames.get(t) !== item.topic.name) problems.push('Topic ' + t + ' has two names');
      if (topicCategory.has(t) && topicCategory.get(t) !== item.category) problems.push('Topic ' + t + ' spans two categories');
      topicNames.set(t, item.topic.name);
      topicCategory.set(t, item.category);
    }
    if (!AREA_BITS.includes(item.category)) problems.push('Item ' + item.id + ' has unknown category ' + item.category);
    for (const a of item.areas) if (!AREA_BITS.includes(a)) problems.push('Item ' + item.id + ' has unknown area ' + a);
    if (item.oneOff != null && typeof item.oneOff !== 'boolean') problems.push('Item ' + item.id + ' has oneOff that is not true or false');
    if (item.oneOff === true) {
      // Spec 11b section E: a date job with no repeat, reminding remindDaysBefore days ahead.
      if (catalogue.schema !== 4) problems.push('Item ' + item.id + ' is a one-off in a schema ' + catalogue.schema + ' catalogue');
      if (item.needsDate !== true) problems.push('Item ' + item.id + ' is a one-off without needsDate');
      for (const k of ['every', 'choices', 'interval']) if (item[k] != null) problems.push('Item ' + item.id + ' is a one-off with ' + k);
      if (item.remindDaysBefore != null && !(Number.isInteger(item.remindDaysBefore) && item.remindDaysBefore >= 0)) problems.push('Item ' + item.id + ' has remindDaysBefore that is not a whole number of days');
      continue;
    }
    if (item.remindDaysBefore != null) problems.push('Item ' + item.id + ' has remindDaysBefore but is not a one-off');
    // Spec 17: a default frequency and its choices, all from the shared table.
    const choices = Array.isArray(item.choices) ? item.choices : [];
    if (!byKey.has(item.every)) problems.push('Item ' + item.id + ' has an unknown default frequency ' + item.every);
    if (!choices.includes(item.every)) problems.push('Item ' + item.id + ' has its default ' + item.every + ' missing from its choices');
    for (const c of choices) if (!byKey.has(c)) problems.push('Item ' + item.id + ' has an unknown frequency choice ' + c);
    const f = byKey.get(item.every);
    if (f && item.interval && (item.interval.every !== f.every || item.interval.unit !== f.unit)) problems.push('Item ' + item.id + ' has an interval that does not match ' + item.every);
  }
  for (const t of catalogue.topics || []) {
    if (!topicNames.has(t.id)) problems.push('Topic ' + t.id + ' in the topics list has no items');
    if (!Array.isArray(t.sources)) problems.push('Topic ' + t.id + ' has a bad sources list');
    if ((!t.sources || t.sources.length === 0) && !(t.sourcesNote || '').trim()) problems.push('Topic ' + t.id + ' has no sources or sourcesNote');
    // Optional (launch prep): the date the links were last checked, as an ISO date.
    if (t.sourcesChecked != null && !isIsoDate(t.sourcesChecked)) problems.push('Topic ' + t.id + ' has sourcesChecked ' + JSON.stringify(t.sourcesChecked) + ', not a date like 2026-12-03');
    for (const src of t.sources || []) if (!/^https:\/\//.test(src.url || '') || !src.label) problems.push('Topic ' + t.id + ' has a source without an https link or a label');
  }
  const listed = new Set((catalogue.topics || []).map((t) => t.id));
  for (const t of topicNames.keys()) if (!listed.has(t)) problems.push('Topic ' + t + ' has no entry (and no sources) in the topics list');
  const areaSlugs = new Set(AREAS.map((a) => a.slug));
  for (const t of topicNames.keys()) {
    if (areaSlugs.has(t)) problems.push('Topic id ' + t + ' clashes with an area page');
    if (!/^[a-z0-9-]+$/.test(t)) problems.push('Topic id ' + t + ' is not URL-safe');
  }
  if (problems.length) throw new Error('Catalogue problems:\n- ' + problems.join('\n- '));
}

/**
 * The topic lead order (Spec 15): jobs that can be pre-ticked first (not needsDate), then
 * highest priority, then file order.
 */
export function picksOrder(a, b) {
  if (a.needsDate !== b.needsDate) return a.needsDate ? 1 : -1;
  if (a.priority !== b.priority) return b.priority - a.priority;
  return a.fileIndex - b.fileIndex;
}

/** "Check your driver's license (expiration) date" -> "check-your-drivers-license-date". */
export function jobSlug(title) {
  return title.toLowerCase().replace(/\([^)]*\)/g, ' ').replace(/['\u2019]/g, '').replace(/&/g, ' and ')
    .replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '');
}

/** Builds the site model from the catalogue and ordinals. */
export function buildModel(catalogue, ordinalsFile, frequencyFile = loadJson(FREQUENCIES_PATH)) {
  const frequencies = frequencyTable(frequencyFile);
  checkCatalogue(catalogue, ordinalsFile, frequencies);
  const topicInfo = new Map((catalogue.topics || []).map((t) => [t.id, t]));
  const items = catalogue.items.map((it, fileIndex) => ({
    ...it, fileIndex, ordinal: ordinalsFile.ordinals[it.id],
    ...(it.oneOff ? { oneOff: true, remindDaysBefore: Number.isInteger(it.remindDaysBefore) ? it.remindDaysBefore : 0 } : {}),
  }));
  const byId = new Map(items.map((i) => [i.id, i]));

  const topicMap = new Map();
  for (const item of items) {
    let t = topicMap.get(item.topic.id);
    if (!t) {
      const info = topicInfo.get(item.topic.id) || {};
      t = { id: item.topic.id, name: item.topic.name, category: item.category, items: [], sources: info.sources || [], sourcesNote: info.sourcesNote || '', sourcesChecked: info.sourcesChecked || null };
      topicMap.set(t.id, t);
    }
    t.items.push(item);
  }
  const topics = [...topicMap.values()];
  for (const t of topics) {
    t.items.sort(picksOrder);
    t.lead = t.items[0];
    t.path = GUIDE_PATH + t.id + '/';
    t.health = t.items.some((i) => i.health);
    t.area = AREAS.find((a) => a.id === t.category);
  }
  // Lines are ordered by their lead (Spec 15 choice 3).
  topics.sort((a, b) => picksOrder(a.lead, b.lead));
  const topicOf = (item) => topicMap.get(item.topic.id);

  const areas = AREAS.map((area) => {
    // A topic is shown on an area page when any of its jobs is for that area; on that page
    // it lists only those jobs (the app does the same with one area picked).
    const areaTopics = topics
      .map((t) => ({ topic: t, items: t.items.filter((i) => i.areas.includes(area.id)) }))
      .filter((x) => x.items.length > 0)
      .sort((a, b) => (a.topic.category === area.id ? 0 : 1) - (b.topic.category === area.id ? 0 : 1) || picksOrder(a.items[0], b.items[0]));
    const jobCount = new Set(areaTopics.flatMap((x) => x.items.map((i) => i.id))).size;
    return { ...area, path: GUIDE_PATH + area.slug + '/', topics: areaTopics, jobCount };
  });

  // One page per job (Tim, 5 Dec 2026). A one-job topic keeps the topic's address; a job in a
  // bigger topic gets an address from its title, and the topic's old address redirects to its
  // lead job (vercel.json; test/pages.test.js checks the list).
  const taken = new Set([...topics.map((t) => t.id), ...AREAS.map((a) => a.slug)]);
  for (const t of topics) {
    for (const item of t.items) {
      if (t.items.length === 1) {
        item.path = t.path;
        continue;
      }
      const slug = jobSlug(item.title);
      if (taken.has(slug)) throw new Error('Two pages want ' + GUIDE_PATH + slug + '/ (' + item.id + ')');
      taken.add(slug);
      item.path = GUIDE_PATH + slug + '/';
    }
  }

  for (const t of topics) {
    // The area page the topic belongs to (with its path), for breadcrumbs.
    t.area = areas.find((a) => a.id === t.category);
    // Related: topics named by the jobs' related ids, then the strongest topics in the same area.
    const related = [];
    const add = (other) => {
      if (other && other !== t && !related.includes(other)) related.push(other);
    };
    for (const item of t.items) for (const rid of item.related || []) add(byId.get(rid) && topicOf(byId.get(rid)));
    for (const other of topics) if (other.category === t.category) add(other);
    t.related = related.slice(0, 3);
  }
  // A job page's related jobs: the rest of its topic, then the jobs it names, then the leads of
  // related topics.
  for (const item of items) {
    const t = topicOf(item);
    const out = [];
    const add = (other) => {
      if (other && other !== item && !out.includes(other)) out.push(other);
    };
    for (const other of t.items) add(other);
    for (const rid of item.related || []) add(byId.get(rid));
    for (const other of t.related) add(other.lead);
    item.relatedJobs = out.slice(0, 4);
  }

  return { items, byId, topics, topicMap, areas, frequencies, ordinals: ordinalsFile, catalogueVersion: catalogue.catalogueVersion };
}

export function loadModel() {
  return buildModel(loadJson(CATALOGUE_PATH), loadJson(ORDINALS_PATH), loadJson(FREQUENCIES_PATH));
}

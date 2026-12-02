// Regions: names, a guess from the browser, and how an item applies in one region.
// Mirrors the app's Region.kt (CatalogueFilter.visible and localise). Runs in Node and the browser.

/** Every region the site offers, in the order shown. Codes match LIST-FORMAT section 2. */
export const REGIONS = [
  { code: 'AU-WA', name: 'Western Australia', group: 'Australia' },
  { code: 'AU-NSW', name: 'New South Wales', group: 'Australia' },
  { code: 'AU-VIC', name: 'Victoria', group: 'Australia' },
  { code: 'AU-QLD', name: 'Queensland', group: 'Australia' },
  { code: 'AU-SA', name: 'South Australia', group: 'Australia' },
  { code: 'AU-TAS', name: 'Tasmania', group: 'Australia' },
  { code: 'AU-ACT', name: 'Australian Capital Territory', group: 'Australia' },
  { code: 'AU-NT', name: 'Northern Territory', group: 'Australia' },
  { code: 'AU', name: 'Australia, state not chosen', group: 'Australia' },
  { code: 'GB', name: 'United Kingdom', group: 'Elsewhere' },
  { code: 'US', name: 'United States', group: 'Elsewhere' },
  { code: 'NZ', name: 'New Zealand', group: 'Elsewhere' },
  { code: 'CA', name: 'Canada', group: 'Elsewhere' },
  { code: 'IE', name: 'Ireland', group: 'Elsewhere' },
  { code: 'none', name: 'Somewhere else', group: 'Elsewhere' },
];

const NAMES = Object.fromEntries(REGIONS.map((r) => [r.code, r.name]));

/** The name to show for a region code ("none" or null is "Somewhere else"). */
export function regionName(code) {
  if (code === 'AU') return 'Australia';
  return NAMES[code || 'none'] || NAMES.none;
}

/** null for "none", otherwise the code. */
export function cleanRegion(code) {
  return code && code !== 'none' && NAMES[code] ? code : null;
}

export function countryOf(code) {
  const c = cleanRegion(code);
  return c ? c.split('-')[0] : null;
}

export function stateOf(code) {
  const c = cleanRegion(code);
  return c && c.includes('-') ? c : null;
}

// Same table as the app's RegionResolver. Sydney (NSW or ACT) gets the country only.
const AU_ZONES = {
  'Australia/Perth': 'AU-WA', 'Australia/West': 'AU-WA', 'Australia/Eucla': 'AU-WA',
  'Australia/Brisbane': 'AU-QLD', 'Australia/Queensland': 'AU-QLD', 'Australia/Lindeman': 'AU-QLD',
  'Australia/Adelaide': 'AU-SA', 'Australia/South': 'AU-SA',
  'Australia/Darwin': 'AU-NT', 'Australia/North': 'AU-NT',
  'Australia/Hobart': 'AU-TAS', 'Australia/Tasmania': 'AU-TAS', 'Australia/Currie': 'AU-TAS',
  'Australia/Melbourne': 'AU-VIC', 'Australia/Victoria': 'AU-VIC',
  'Australia/Canberra': 'AU-ACT', 'Australia/ACT': 'AU-ACT',
  'Australia/Broken_Hill': 'AU-NSW', 'Australia/Yancowinna': 'AU-NSW',
  'Australia/Lord_Howe': 'AU-NSW', 'Australia/LHI': 'AU-NSW',
  'Australia/Sydney': 'AU', 'Australia/NSW': 'AU',
};
const OTHER_ZONES = {
  'Europe/London': 'GB', 'Europe/Belfast': 'GB', 'GB': 'GB',
  'Europe/Dublin': 'IE', 'Eire': 'IE',
  'Pacific/Auckland': 'NZ', 'Pacific/Chatham': 'NZ', 'NZ': 'NZ',
};
const LANG_COUNTRIES = ['AU', 'GB', 'US', 'NZ', 'CA', 'IE'];

/**
 * A first guess from the browser's time zone, then its languages. Returns a region code
 * or "none".
 */
export function guessRegion(timeZone, languages = []) {
  const zone = String(timeZone || '');
  if (AU_ZONES[zone]) return AU_ZONES[zone];
  if (OTHER_ZONES[zone]) return OTHER_ZONES[zone];
  const langRegion = (languages || [])
    .map((l) => String(l).split('-')[1])
    .map((c) => (c || '').toUpperCase())
    .find((c) => LANG_COUNTRIES.includes(c));
  if (zone.startsWith('America/')) {
    if (langRegion === 'CA' || langRegion === 'US') return langRegion;
    return 'none';
  }
  if (zone.startsWith('Australia/')) return 'AU';
  if (!zone && langRegion) return langRegion;
  return 'none';
}

/** False when the item does not apply in the region (as the app's CatalogueFilter.visible). */
export function visibleIn(item, code) {
  const state = stateOf(code);
  const country = countryOf(code);
  const hidden = item.hiddenIn || [];
  if (state && hidden.includes(state)) return false;
  if (country && hidden.includes(country)) return false;
  // Spec 17: catalogue schema 3 has no regions, so every item shows everywhere. The region
  // picker and this module go with the website's Spec 17 work.
  if (!item.regions || item.regions.includes('*')) return true;
  if (!country) return false;
  return item.regions.includes(country) || (state != null && item.regions.includes(state));
}

/**
 * The item as it applies in the region: the state's rule, then the country's, then the
 * shared value, field by field. The local why is added after the shared why.
 */
export function localise(item, code) {
  const rulesMap = item.localRules || {};
  const rules = [stateOf(code), countryOf(code)].filter(Boolean).map((k) => rulesMap[k]).filter(Boolean);
  const whyRule = rules.find((r) => r.why);
  const intervalRule = rules.find((r) => r.interval);
  const localWhy = whyRule ? whyRule.why : null;
  return {
    interval: intervalRule ? intervalRule.interval : item.interval,
    localInterval: intervalRule ? intervalRule.interval : null,
    localWhy,
    why: localWhy ? item.why + ' ' + localWhy : item.why,
    hasRule: rules.length > 0,
  };
}

/**
 * Reads a store's current leaflets off Blix: which leaflets to open, and the offers of each with the
 * picture of the page they are printed on.
 *
 * The Android app reads Blix the same way when the server cannot (`LiveCatalogSync.findCurrentLeaflets`,
 * `fetchLeafletOffers`, `leafletPageUrls`): a phone gets the same deals from either, so a change of the
 * rules here belongs there too.
 *
 * A store is read whole or not at all. The app takes a store with a dozen deals for a covered one, so
 * 41 deals of Dino's 406 would pass for all there is; a store that is missing it reads by itself.
 */
import { isNonFoodLeaflet } from './promo-mechanics.js';

/** Leaflets starting within this many days are read too; their offers are labelled "Od dd.MM". */
const UPCOMING_DAYS = 3;
const MAX_LEAFLETS_PER_STORE = 20;
/** Wide enough to read the small print of a page zoomed in (Blix serves 800, 1200, 2000 and 3000). */
const LEAFLET_PAGE_WIDTH = 2000;
/** Blix pages open at once, over all stores: some 50 are read for one refresh. */
const MAX_PARALLEL_REQUESTS = 8;
const REQUEST_TIMEOUT_MS = 8000;

const HEADERS = {
  'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36',
  Accept: 'text/html',
};

const LEAFLET_CARD_RX =
  /data-brand-slug="([a-z0-9-]+)"\s+data-leaflet-id="(\d+)"\s+data-leaflet-name="([^"]*)"[^>]*?data-date-start="([^"]+)"\s+data-date-end="([^"]+)"/g;
const CARD_DATE_RX = /^([A-Z][a-z]+) (\d{1,2}), (\d{4}) (\d{2}:\d{2})$/;
const MONTHS = [
  'January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December',
];

/**
 * "2026-12-09 01:13:47" in Warsaw, [plusDays] later: the shape of Blix's own `dateEnd.date`, so dates
 * compare as text.
 */
export function warsawStamp(now = new Date(), plusDays = 0) {
  const stamp = new Intl.DateTimeFormat('sv-SE', {
    timeZone: 'Europe/Warsaw',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hourCycle: 'h23',
  }).format(now);
  if (!plusDays) return stamp;
  const later = new Date(Date.parse(`${stamp.replace(' ', 'T')}Z`) + plusDays * 86_400_000);
  return later.toISOString().slice(0, 19).replace('T', ' ');
}

/** The last moment an offer or leaflet may start at to be shown now. */
export function upcomingLimit(now = new Date()) {
  return warsawStamp(now, UPCOMING_DAYS);
}

/** "December 22, 2026 00:00" of a leaflet card as "2026-12-22 00:00:00", or '' when it is no such date. */
function cardStamp(text) {
  const m = CARD_DATE_RX.exec(text.trim());
  const month = m ? MONTHS.indexOf(m[1]) + 1 : 0;
  return month ? `${m[3]}-${String(month).padStart(2, '0')}-${m[2].padStart(2, '0')} ${m[4]}:00` : '';
}

/** An offer's `dateStart` / `dateEnd` as a stamp, or '' when Blix gives none. */
export function offerStamp(date) {
  const raw = date?.date;
  return typeof raw === 'string' && raw.length >= 19 ? raw.slice(0, 19) : '';
}

/** The leaflets of a store page worth opening: not ended, starting soon at the latest, not a toy or wine catalogue. */
export function findCurrentLeaflets(storeId, storeHtml, now = new Date()) {
  const byUrl = new Map();
  for (const m of storeHtml.matchAll(LEAFLET_CARD_RX)) {
    if (m[1] !== storeId) continue;
    const url = `https://blix.pl/sklep/${storeId}/gazetka/${m[2]}/`;
    if (!byUrl.has(url)) {
      byUrl.set(url, { url, name: m[3].replace(/&amp;/g, '&'), start: cardStamp(m[4]), end: cardStamp(m[5]) });
    }
  }
  if (byUrl.size === 0) {
    // Page layout changed: every leaflet link, and the offers' own dates do the filtering.
    for (const m of storeHtml.matchAll(new RegExp(`/sklep/${storeId}/gazetka/\\d+/`, 'gi'))) {
      const url = `https://blix.pl${m[0]}`;
      if (!byUrl.has(url)) byUrl.set(url, { url, name: '', start: '', end: '' });
    }
  }
  const nowStamp = warsawStamp(now);
  const limit = upcomingLimit(now);
  return [...byUrl.values()]
    .filter((l) => (!l.end || l.end >= nowStamp) && l.start <= limit && !isNonFoodLeaflet(l.name))
    .slice(0, MAX_LEAFLETS_PER_STORE);
}

/** The picture of each page of a leaflet, by the page number its offers name. */
function pagePictures(html) {
  const line = /window\.leaflet\s*=[^\r\n]*/.exec(html)?.[0] ?? '';
  const from = line.indexOf('{');
  const to = line.lastIndexOf('}');
  const pictures = new Map();
  if (from < 0 || to <= from) return pictures;
  for (const page of JSON.parse(line.slice(from, to + 1)).pages ?? []) {
    const address = typeof page?.image_url === 'string' ? page.image_url.split('?')[0] : '';
    if (address && Number.isInteger(page.page)) {
      pictures.set(page.page, `${address}?ext=webp&bucket=${LEAFLET_PAGE_WIDTH}`);
    }
  }
  return pictures;
}

/**
 * The offers of a leaflet page, each with the picture of its page as `leafletPage`. A leaflet Blix
 * lists no offers for (`window.offers = []`) has none; a page that is no leaflet, or whose offers have
 * no page to open, throws: it was not read.
 */
export function parseLeafletPage(html) {
  const list = /window\.offers\s*=\s*(\[[^\r\n]*\])/.exec(html)?.[1];
  if (!list) throw new Error('no offers list on the page');
  const offers = JSON.parse(list).filter((o) => typeof o?.name === 'string' && o.name.trim());
  if (offers.length === 0) return [];
  const pictures = pagePictures(html);
  if (pictures.size === 0) throw new Error('no page pictures');
  return offers.map((o) => ({ ...o, name: o.name.trim(), leafletPage: pictures.get(o.pageNumber) ?? '' }));
}

/** Runs tasks at most [size] at a time, first come first served. */
function createSlots(size) {
  let free = size;
  const waiting = [];
  return async (task) => {
    if (free > 0) free -= 1;
    else await new Promise((resolve) => waiting.push(resolve));
    try {
      return await task();
    } finally {
      const next = waiting.shift();
      if (next) next();
      else free += 1;
    }
  };
}

const blixSlot = createSlots(MAX_PARALLEL_REQUESTS);

/** A Blix page, asked for once more when the connection or the server fails; null when it is gone. */
async function fetchPage(url, signal) {
  for (let attempt = 1; ; attempt += 1) {
    signal.throwIfAborted();
    let refused = false;
    try {
      const res = await fetch(url, {
        headers: HEADERS,
        signal: AbortSignal.any([signal, AbortSignal.timeout(REQUEST_TIMEOUT_MS)]),
      });
      if (res.ok) return await res.text();
      if (res.status === 404 || res.status === 410) return null;
      refused = res.status < 500;
      throw new Error(`HTTP ${res.status}`);
    } catch (err) {
      if (refused || attempt >= 2 || signal.aborted) throw new Error(`${url}: ${err.message}`);
    }
  }
}

/**
 * The offers of every current leaflet of a store, one list per leaflet. Throws when any of them could
 * not be read, and drops the requests still waiting: half a store is of no use.
 */
export async function readStoreLeaflets(storeId, { now = new Date(), signal } = {}) {
  const failed = new AbortController();
  const stop = signal ? AbortSignal.any([signal, failed.signal]) : failed.signal;
  try {
    const storeHtml = await blixSlot(() => fetchPage(`https://blix.pl/sklep/${storeId}/`, stop));
    const leaflets = findCurrentLeaflets(storeId, storeHtml ?? '', now);
    if (leaflets.length === 0) throw new Error(`no current leaflets for ${storeId}`);
    return await Promise.all(
      leaflets.map((leaflet) =>
        blixSlot(async () => {
          const html = await fetchPage(leaflet.url, stop);
          if (html === null) return [];
          try {
            return parseLeafletPage(html);
          } catch (err) {
            throw new Error(`${leaflet.url}: ${err.message}`);
          }
        })
      )
    );
  } catch (err) {
    failed.abort();
    throw err;
  }
}

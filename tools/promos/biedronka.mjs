/** Biedronka's current offers, read off the page pictures of the leaflets on its own site. */
import { createHash } from 'node:crypto';
import { listBiedronkaLeaflets } from '../../lib/chains/biedronka.js';
import { fetchBytes } from '../../lib/chains/http.js';
import { warsawToday } from '../../lib/promo-mechanics.js';
import { readPage } from './biedronka-page.mjs';

/** Raised when the reader gets better, so that pages read by an older one are read again. */
const READER_VERSION = 2;
const PAGES_AT_ONCE = 3;

export const pageKey = (url) => `${READER_VERSION}:${createHash('sha1').update(url).digest('hex')}`;

const dayOf = (now) => {
  const { year, month, day } = warsawToday(now);
  return `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
};

/**
 * @param {{now?:Date, ocr:Object, cache?:Object, fetchImpl?:Function, log?:Function}} options
 *   `cache`: page key → what was read off it. A page picture never changes its address, so it is read once.
 * @returns {Promise<{offers:import('../../lib/chains/offer.js').ChainOffer[], perPage:number, leafletUrl:string}>}
 *   `perPage`: how many offers a page gave, ended ones too, so that a holiday does not look like a failure
 */
export async function readBiedronkaOffers({ now = new Date(), ocr, cache = {}, fetchImpl = fetch, log = () => {} }) {
  const leaflets = await listBiedronkaLeaflets({ fetchImpl, log });
  const today = dayOf(now);
  const work = leaflets.flatMap((leaflet) => leaflet.pages.map((page) => ({ leaflet, page, key: pageKey(page.url) })));
  const skipped = {};
  let dated = 0;
  const readOne = async ({ leaflet, page, key }) => {
    if (cache[key]) return;
    const bytes = await fetchBytes(page.url, { fetchImpl });
    const { dates, offers, skipped: out } = await readPage(bytes, {
      ocr, pageNo: page.no, today, leaflet: { id: leaflet.id, name: leaflet.name, url: leaflet.url },
    });
    for (const { why } of out) skipped[why] = (skipped[why] ?? 0) + 1;
    cache[key] = { dates, offers, seen: today };
  };
  const queue = [...work];
  await Promise.all(Array.from({ length: PAGES_AT_ONCE }, async () => {
    while (queue.length) await readOne(queue.shift());
  }));

  const offers = [];
  for (const { page, key } of work) {
    const read = cache[key];
    read.seen = today;
    if (!read.dates) continue;
    dated += 1;
    for (const { area, ...offer } of read.offers) {
      // By its own days: a tab may let an offer run longer than its page.
      if (offer.to < today) continue;
      const { x, y, w, h } = area.box;
      offers.push({ ...offer, box: [x, y, w, h].map(Math.round).join('-'), picture: { url: page.url, page: page.no, area } });
    }
  }
  const all = work.reduce((n, { key }) => n + cache[key].offers.length, 0);
  log(`Biedronka: ${work.length} pages, ${dated} dated, ${all} offers read, ${offers.length} current; left out: ${JSON.stringify(skipped)}`);
  // A leaflet has several offers a page: a new layout nobody can read must not pass for an empty shop.
  if (all < work.length / 2) throw new Error(`Biedronka: only ${all} offers on ${work.length} pages, the layout must have changed`);
  return { offers, perPage: all / work.length, leafletUrl: leaflets[0].url };
}

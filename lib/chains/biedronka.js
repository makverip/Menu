/**
 * Which leaflets Biedronka publishes on its own site right now, and the addresses of their pages.
 * The site gives page pictures only, with no text behind them; tools/promos/biedronka-ocr.mjs reads
 * the prices off them. The pictures are read in memory and never stored or passed on.
 */
import { fetchText } from './http.js';

export const BIEDRONKA_LEAFLETS_URL = 'https://www.biedronka.pl/pl/gazetki';
const API = 'https://leaflet-api.prod.biedronka.cloud/api/leaflets';

/**
 * Not the shop's grocery offers: "biek" is the delivery app with prices of its own, "home" and "hity i
 * inspiracje" are clothes and household goods, the rest are catalogues without prices.
 */
const NOT_GROCERIES_RX = /(^|-)(biek|home|zabaw\w*|alko\w*|toast)(-|$)|hity-i-inspiracje|nie-do-wyrzucenia|dania-gotowe|too-good-to-go/;

/** The grocery leaflets linked from the leaflet list, without the alcohol ones ("pressadult"). */
export function parseLeafletLinks(html) {
  const byId = new Map();
  for (const m of String(html).matchAll(/href="(https:\/\/www\.biedronka\.pl)?(\/pl\/press,id,([a-z0-9]+),title,([a-z0-9-]+))/g)) {
    const [, , path, id, slug] = m;
    if (NOT_GROCERIES_RX.test(slug) || byId.has(id)) continue;
    byId.set(id, { id, slug, name: leafletName(slug), url: `https://www.biedronka.pl${path}` });
  }
  return [...byId.values()];
}

function leafletName(slug) {
  const words = slug.replace(/-p-oferta/, '-oferta').replace(/-(\d{1,2})-(\d{1,2})$/, ' $1.$2').replace(/-/g, ' ');
  return words.charAt(0).toUpperCase() + words.slice(1);
}

export const parseLeafletUuid = (html) =>
  /galleryLeaflet\.init\(\s*["']([0-9a-f-]{36})["']/.exec(String(html))?.[1] ?? '';

/** Page number → picture address. A spread lists several pictures, some of them empty. */
export function parseLeafletPages(json) {
  const pages = [];
  for (const spread of json?.images_desktop ?? []) {
    for (const url of spread?.images ?? []) {
      if (typeof url === 'string' && /^https:\/\/images\.biedronka\.cloud\//.test(url)) pages.push(url);
    }
  }
  return [...new Set(pages)].map((url, i) => ({ no: i + 1, url }));
}

/** Every grocery leaflet with its pages. Throws when the site cannot be read whole. */
export async function listBiedronkaLeaflets({ fetchImpl = fetch, log = () => {} } = {}) {
  const links = parseLeafletLinks(await fetchText(BIEDRONKA_LEAFLETS_URL, { fetchImpl }));
  if (links.length === 0) throw new Error('Biedronka: no leaflet found on the list page');
  const leaflets = [];
  for (const link of links) {
    const uuid = parseLeafletUuid(await fetchText(link.url, { fetchImpl }));
    if (!uuid) {
      // A leaflet that has ended keeps its link for a day or two and loses its pages.
      log(`Biedronka: ${link.name} has been withdrawn`);
      continue;
    }
    const pages = parseLeafletPages(JSON.parse(await fetchText(`${API}/${uuid}?ctx=web`, { fetchImpl })));
    log(`Biedronka: ${link.name}, ${pages.length} pages`);
    leaflets.push({ ...link, pages });
  }
  if (leaflets.length === 0) throw new Error('Biedronka: none of the linked leaflets has pages');
  return leaflets;
}

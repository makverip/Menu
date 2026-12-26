/**
 * Reads the current offers of every chain off the chain's own site and hands them to the server.
 *
 *   node tools/promos/collect.mjs [--only dino,lidl] [--out dist/promos] [--cutout-minutes 35]
 *
 * PROMO_PUSH_URL and PROMO_ADMIN_TOKEN: where the offers go; without them everything stays in --out.
 *
 * A chain that cannot be read changes nothing on the server, so its last good offers stay until they end.
 * The same goes for one that suddenly gives far fewer offers than usual. Either way the other chains are
 * sent as always, and the run ends red with the reason in its summary.
 * Every offer gets its photo from the leaflet while its chain's pictures stand at "leaflet". After the
 * offers are sent, the time left goes to cutting the products out of their pictures, so that they are
 * ready the moment a chain is switched to "cutout" (--cutout-minutes 0 leaves that out: it is heavy work).
 */
import { appendFile, mkdir, readFile, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { parseArgs } from 'node:util';
import { ProductCatalog, describe } from '../../lib/catalog/products.js';
import { readAuchanOffers } from '../../lib/chains/auchan.js';
import { readDinoOffers } from '../../lib/chains/dino.js';
import { CHAINS, LEAFLET_PAGES, readSwitches } from '../../lib/chains/feed.js';
import { fetchBytes } from '../../lib/chains/http.js';
import { readKauflandOffers } from '../../lib/chains/kaufland.js';
import { readLidlOffers } from '../../lib/chains/lidl.js';
import { readNettoOffers } from '../../lib/chains/netto.js';
import { groceriesOf, toPromos } from '../../lib/chains/to-promos.js';

const CACHE_DIR = process.env.PROMO_CACHE_DIR || '.cache';
const CACHE_FILE = join(CACHE_DIR, 'chains.json');
/** A leaflet page nobody has listed for so long will not come back. */
const FORGET_PAGES_AFTER_DAYS = 21;
const PHOTOS_PER_PUSH = 20;
/** Fewer offers than this were never seen in a leaflet read well. Biedronka's reader has a floor of its own. */
const FEWEST_OFFERS = { lidl: 10, kaufland: 40, dino: 30, auchan: 10, netto: 30 };
/** A reading under this share of the last good one is taken for a failure of the reader. */
const COLLAPSED_BELOW = 0.25;
/** After so long the last good reading says nothing about today's leaflets. */
const USUAL_FOR_DAYS = 14;

/** A long list of what was left out is cut: its beginning says enough. */
const log = (text) => console.log(text.length > 700 ? `${text.slice(0, 700)}…` : text);

async function readJson(path, otherwise) {
  try {
    return JSON.parse(await readFile(path, 'utf8'));
  } catch {
    return otherwise;
  }
}

/**
 * Why a reading must be a failure although nothing was thrown, or ''. `amount` is what the leaflets gave
 * (offers, or offers a page), `usual` the chain's last good reading `{ amount, day }`, kept between runs.
 */
export function collapseOf({ storeId, offers, amount, usual, today }) {
  // Only Auchan's reader answers with nothing: its list had no current leaflet. Said apart, for it is no misreading.
  if (amount === 0) return '';
  if (offers < (FEWEST_OFFERS[storeId] ?? 0)) return `only ${offers} offers were read, at least ${FEWEST_OFFERS[storeId]} are expected`;
  const isRecent = usual && Date.parse(today) - Date.parse(usual.day) <= USUAL_FOR_DAYS * 86_400_000;
  const short = (n) => String(Math.round(n * 10) / 10);
  return isRecent && amount < usual.amount * COLLAPSED_BELOW ? `${short(amount)} read, ${short(usual.amount)} on ${usual.day}` : '';
}

/** Whether a collapsed or empty reading may take the place of what the phones are shown: never of more. */
export const isWorthSending = (rows, rowsOnAir, isOn) => isOn && rows >= rowsOnAir;

/** The table shown on the page of the workflow's run. */
export const summaryOf = (states) =>
  ['## Chain leaflets', '', '| Chain | Groceries read | State |', '|---|---|---|', ...states.map((s) => `| ${s.storeId} | ${s.groceries ?? '–'} | ${s.isBad ? '❌ ' : ''}${s.text.replace(/\s+/g, ' ').replace(/\|/g, '/')} |`), ''].join('\n');

/** Each reader: the caches it keeps between runs → its offers, for Lidl with the pages' pictures, for Biedronka with how many a page gave. */
export const READERS = {
  async biedronka({ cache, now }) {
    const [{ createOcr }, { readBiedronkaOffers }] = await Promise.all([import('./ocr.mjs'), import('./biedronka.mjs')]);
    const ocr = await createOcr({ cacheDir: join(CACHE_DIR, 'tessdata'), workers: Number(process.env.PROMO_OCR_WORKERS) || 4 });
    try {
      return await readBiedronkaOffers({ now, ocr, cache: cache.biedronka ??= {}, log });
    } finally {
      await ocr.close();
    }
  },
  dino: ({ cache, now }) => readDinoOffers({ now, detailsCache: cache.dino ??= {}, log }),
  kaufland: ({ now }) => readKauflandOffers({ now, log }),
  netto: ({ now }) => readNettoOffers({ now, log }),
  lidl: async ({ now, pagesOf }) => {
    const { offers, leaflets } = await readLidlOffers({ now, log });
    for (const leaflet of leaflets) pagesOf[leaflet.id] = leaflet.pages;
    return { offers };
  },
  async auchan({ cache, now }) {
    const [{ createAuchanReader }, { openPage }] = await Promise.all([import('./auchan-page.mjs'), import('./site-page.mjs')]);
    const reader = await createAuchanReader({ cacheDir: join(CACHE_DIR, 'tessdata') });
    try {
      return { offers: await readAuchanOffers({ now, openPage, readPage: reader.read, cache: cache.auchan ??= {}, log }) };
    } finally {
      await reader.close();
    }
  },
};

class Server {
  constructor(url, token) {
    this.url = url;
    this.headers = { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' };
  }

  async #send(url, options = {}) {
    const res = await fetch(url, { ...options, headers: this.headers, signal: AbortSignal.timeout(60_000) });
    if (!res.ok) throw new Error(`the server answered ${res.status}`);
    return res.json();
  }

  async switches() {
    return (await this.#send(`${this.url}?switches=1`)).switches;
  }

  /** How many offers of a chain the phones are shown now. */
  async rowsOnAir(storeId) {
    return (await this.#send(`${this.url}?store=${storeId}`)).promos.length;
  }

  async leafletPhotos() {
    return new Set((await this.#send(`${this.url}?leafletPhotos=1`)).ids);
  }

  async products() {
    const all = [];
    for (let next = ''; ;) {
      const page = await this.#send(`${this.url}?products=1&after=${next}`);
      all.push(...page.products);
      next = page.next;
      if (!next) return all;
    }
  }

  put(body) {
    return this.#send(this.url, { method: 'PUT', body: JSON.stringify(body) });
  }
}

/** The offers whose product still needs a picture, each product once. */
export function picturesWanted(offers, catalog, chains) {
  const wanted = new Map();
  for (const offer of offers) {
    const product = catalog.products.get(offer.productId);
    // Netto gives a part of its page, price and all, and no picture of the product alone.
    if (!product || !offer.picture || offer.picture.area?.part || !chains.includes(offer.storeId) || wanted.has(product.id)) continue;
    // Refused once from this chain's material: its next leaflet shows the same package.
    if (product.photo === 'ok' || (product.photo === 'no' && product.photoFrom === offer.storeId)) continue;
    // "Wszystkie kawy": a picture of one of them would claim too much.
    if (describe(offer).range) continue;
    wanted.set(product.id, offer);
  }
  return [...wanted.values()];
}

/** Cuts out the pictures wanted, page by page. @returns {Promise<{id:string, from:string, webp:Buffer}[]>} */
async function cutPictures(wanted, allOffers, catalog, minutes) {
  const until = Date.now() + minutes * 60_000;
  const [{ createCutter, createSegmenter, loadPage }, { createMarkReader }] = await Promise.all([import('./cutout.mjs'), import('./chain-marks.mjs')]);
  // Most pictures of Dino come without a background: the network is only loaded for one that has it.
  let segmenter = null;
  const cutter = createCutter({
    maskOf: async (...picture) => {
      segmenter ??= await createSegmenter({ cacheDir: join(CACHE_DIR, 'models') });
      return segmenter.maskOf(...picture);
    },
  });
  const marks = await createMarkReader({ cacheDir: join(CACHE_DIR, 'tessdata') });
  const photos = [];
  const refused = {};
  const list = [...wanted].sort((a, b) => a.picture.url.localeCompare(b.picture.url));
  let page = null;
  let tried = 0;
  try {
    for (const offer of list) {
      if (Date.now() > until) break;
      tried += 1;
      let result;
      try {
        if (page?.url !== offer.picture.url) page = { url: offer.picture.url, bytes: await fetchBytes(offer.picture.url) };
        if (offer.picture.area) {
          page.data ??= await loadPage(page.bytes);
          const areas = allOffers.filter((o) => o.picture?.url === page.url).map((o) => o.picture.area);
          result = await cutter.fromPage(page.data, offer.picture.area, areas);
        } else {
          result = await cutter.fromProductPicture(page.bytes);
        }
        if (result.webp && (await marks.markOn(result.webp))) result = { why: "a chain's name stands on the picture" };
      } catch (err) {
        // Not reached today: tried again next time.
        log(`picture of ${offer.name}: ${err.message}`);
        continue;
      }
      catalog.setPhoto(offer.productId, result.webp ? 'ok' : 'no', offer.storeId);
      if (result.webp) photos.push({ id: offer.productId, from: offer.storeId, webp: result.webp });
      else refused[result.why] = (refused[result.why] ?? 0) + 1;
    }
  } finally {
    await Promise.all([segmenter?.close(), marks.close()]);
  }
  log(`pictures: ${photos.length} cut out of ${tried} tried, ${list.length - tried} left for the next run; refused: ${JSON.stringify(refused)}`);
  return photos;
}

/**
 * Names the leaflet photo of each offer in `offer.leafletPhoto`: those the server has already (`known`),
 * and those made and sent now. An offer without one keeps ''.
 */
export async function addLeafletPhotos(offers, { known, isWanted, pagesOf, putPhotos, make }) {
  const { leafletPhotoId, makeLeafletPhotos } = await import('./leaflet-photos.mjs');
  const wanted = [];
  for (const offer of offers) {
    const id = leafletPhotoId(offer);
    offer.leafletPhoto = known.has(id) ? id : '';
    if (!offer.leafletPhoto && isWanted(offer)) wanted.push(offer);
  }
  let made = 0;
  let waiting = [];
  const send = async () => {
    const batch = waiting;
    waiting = [];
    await putPhotos(batch.map(({ offer, webp }) => ({ id: leafletPhotoId(offer), from: offer.storeId, webp })));
    for (const { offer } of batch) offer.leafletPhoto = leafletPhotoId(offer);
    made += batch.length;
  };
  const onPhoto = async (offer, webp) => {
    waiting.push({ offer, webp });
    if (waiting.length >= PHOTOS_PER_PUSH) await send();
  };
  if (wanted.length) await (make ?? makeLeafletPhotos)(wanted, { onPhoto, pagesOf, cacheDir: join(CACHE_DIR, 'tessdata'), log });
  await send();
  log(`leaflet photos: ${made} made of ${wanted.length} wanted, ${offers.filter((o) => o.leafletPhoto).length} of ${offers.length} offers have one`);
  const bare = wanted.filter((o) => !o.leafletPhoto);
  if (bare.length) log(`leaflet photos: none for ${bare.map((o) => `${o.storeId} p${o.leaflet?.page ?? '?'} ${o.name}`).join('; ')}`);
}

const chunks = (list, size) => Array.from({ length: Math.ceil(list.length / size) }, (_, i) => list.slice(i * size, (i + 1) * size));

async function main() {
  const { values: args } = parseArgs({
    options: {
      only: { type: 'string' },
      out: { type: 'string', default: 'dist/promos' },
      'cutout-minutes': { type: 'string', default: '35' },
    },
  });
  const now = new Date();
  const chains = args.only ? args.only.split(',') : CHAINS;
  const unknown = chains.filter((id) => !READERS[id]);
  if (unknown.length) throw new Error(`unknown chain: ${unknown.join(', ')}`);
  const { PROMO_PUSH_URL: url, PROMO_ADMIN_TOKEN: token } = process.env;
  const server = url && token ? new Server(url, token) : null;
  if (url && !token) throw new Error('PROMO_PUSH_URL is set and PROMO_ADMIN_TOKEN is not');

  await mkdir(args.out, { recursive: true });
  // The OCR keeps its language model there, and without the folder silently fetches it anew every time.
  await mkdir(join(CACHE_DIR, 'tessdata'), { recursive: true });
  const cache = await readJson(CACHE_FILE, {});
  // Without the server's catalogue every product would look new and get a second card.
  const productsFile = join(args.out, 'products.json');
  const catalog = new ProductCatalog(server ? await server.products() : await readJson(productsFile, []));
  const switches = server ? await server.switches() : readSwitches(null);
  const pagesOf = {};

  const today = now.toISOString().slice(0, 10);
  const usual = cache.usual ??= {};
  const readings = [];
  const states = [];
  const fail = (storeId, text, groceries) => {
    states.push({ storeId, groceries, text, isBad: true });
    console.error(`::error title=${storeId}::${text.replace(/\s+/g, ' ')}`);
  };
  for (const storeId of chains) {
    const started = Date.now();
    try {
      const { offers: all, perPage } = await READERS[storeId]({ cache, now, pagesOf });
      const groceries = groceriesOf(all);
      const rows = toPromos(groceries).length;
      const amount = perPage ?? all.length;
      const collapse = collapseOf({ storeId, offers: all.length, amount, usual: usual[storeId], today });
      const isSent = (amount && !collapse) || !server || isWorthSending(rows, await server.rowsOnAir(storeId), switches[storeId].offers);
      if (collapse) fail(storeId, `far fewer offers than usual: ${collapse}; ${isSent ? 'sent all the same' : 'not sent, the offers from before stay'}`, groceries.length);
      else if (amount) {
        usual[storeId] = { amount, day: today };
        states.push({ storeId, groceries: groceries.length, text: 'read' });
      } else {
        states.push({ storeId, groceries: 0, text: 'no current leaflet was found' });
        console.log(`::warning title=${storeId}::no current leaflet was found`);
      }
      if (!isSent) continue;
      const offers = groceries.map((offer) => {
        const { product } = catalog.link(offer, now);
        return { ...offer, productId: product.id };
      });
      readings.push({ storeId, offers, leafletUrl: offers[0]?.leaflet.url || LEAFLET_PAGES[storeId] });
      log(`${storeId}: ${all.length} offers, ${offers.length} groceries, ${rows} rows, ${Math.round((Date.now() - started) / 1000)} s`);
    } catch (err) {
      fail(storeId, `not read: ${err.message}`);
    }
  }
  const oldest = new Date(now.getTime() - FORGET_PAGES_AFTER_DAYS * 86_400_000).toISOString().slice(0, 10);
  for (const pages of [cache.biedronka ?? {}, cache.auchan ?? {}]) for (const [key, page] of Object.entries(pages)) if (!(page?.seen >= oldest)) delete pages[key];
  await writeFile(CACHE_FILE, JSON.stringify(cache));

  await mkdir(join(args.out, 'photos'), { recursive: true });
  /** Sends pictures, or keeps them where there is no server. */
  const putPhotos = async (photos) => {
    if (server) for (const part of chunks(photos, PHOTOS_PER_PUSH)) await server.put({ photos: part.map((p) => ({ ...p, webp: p.webp.toString('base64') })) });
    else for (const p of photos) await writeFile(join(args.out, 'photos', `${p.id}.webp`), p.webp);
  };
  /** Sends the products changed since the last time, and the offers. */
  const putOffers = async () => {
    for (const reading of readings) await writeFile(join(args.out, `${reading.storeId}.json`), JSON.stringify(reading, null, 1));
    if (!server) return writeFile(productsFile, JSON.stringify(catalog, null, 1));
    const changed = [...catalog.changed].map((id) => catalog.products.get(id));
    catalog.changed.clear();
    for (const part of chunks(changed, 500)) await server.put({ products: part });
    for (const reading of readings) await server.put({ reading });
    return log(`sent: ${readings.map((r) => r.storeId).join(', ') || 'nothing'}; ${changed.length} products`);
  };

  const offers = readings.flatMap((r) => r.offers);
  const isShown = (offer, ...modes) => switches[offer.storeId].offers && modes.includes(switches[offer.storeId].photos);
  // A picture is always sent before the offer or the product that names it.
  await addLeafletPhotos(offers, { known: server ? await server.leafletPhotos() : new Set(), isWanted: (o) => isShown(o, 'leaflet'), pagesOf, putPhotos });
  await putOffers();
  // A red run is how the owner learns that a chain has changed its site. Said only now, with everything sent.
  if (states.some((s) => s.isBad)) process.exitCode = 1;
  if (process.env.GITHUB_STEP_SUMMARY) await appendFile(process.env.GITHUB_STEP_SUMMARY, summaryOf(states));

  const minutes = Number(args['cutout-minutes']);
  const wanted = minutes > 0 ? picturesWanted(offers, catalog, chains.filter((id) => switches[id].offers && switches[id].photos !== 'off')) : [];
  if (wanted.length) {
    const cutouts = await cutPictures(wanted, offers, catalog, minutes);
    await putPhotos(cutouts);
    await putOffers();
  }
}

if (process.argv[1]?.endsWith('collect.mjs')) await main();

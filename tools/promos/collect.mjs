/**
 * Reads the current offers of every chain off the chain's own site and hands them to the server.
 *
 *   node tools/promos/collect.mjs [--only dino,lidl] [--out dist/promos] [--photos biedronka] [--max-photos 60]
 *
 * PROMO_PUSH_URL and PROMO_ADMIN_TOKEN: where the offers go; without them everything stays in --out.
 *
 * A chain that cannot be read changes nothing on the server, so its last good offers stay until they end.
 * Pictures are cut out only for products the catalogue has none of, and only for chains whose pictures
 * are switched on at the server (--photos names chains for a local trial).
 */
import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import { parseArgs } from 'node:util';
import { ProductCatalog, describe } from '../../lib/catalog/products.js';
import { readAuchanOffers, tesseractTsv } from '../../lib/chains/auchan.js';
import { readDinoOffers } from '../../lib/chains/dino.js';
import { LEAFLET_PAGES, READ_CHAINS } from '../../lib/chains/feed.js';
import { fetchBytes } from '../../lib/chains/http.js';
import { readLidlOffers } from '../../lib/chains/lidl.js';
import { groceriesOf, toPromos } from '../../lib/chains/to-promos.js';

const CACHE_DIR = process.env.PROMO_CACHE_DIR || '.cache';
const CACHE_FILE = join(CACHE_DIR, 'chains.json');
/** A leaflet page nobody has listed for so long will not come back. */
const FORGET_PAGES_AFTER_DAYS = 21;
const PHOTOS_PER_PUSH = 20;

/** A long list of what was left out is cut: its beginning says enough. */
const log = (text) => console.log(text.length > 700 ? `${text.slice(0, 700)}…` : text);

async function readJson(path, otherwise) {
  try {
    return JSON.parse(await readFile(path, 'utf8'));
  } catch {
    return otherwise;
  }
}

/** Each reader: the caches it keeps between runs → its offers. */
const READERS = {
  async biedronka({ cache, now }) {
    const [{ createOcr }, { readBiedronkaOffers }] = await Promise.all([import('./ocr.mjs'), import('./biedronka.mjs')]);
    const ocr = await createOcr({ cacheDir: join(CACHE_DIR, 'tessdata'), workers: Number(process.env.PROMO_OCR_WORKERS) || 4 });
    try {
      return (await readBiedronkaOffers({ now, ocr, cache: cache.biedronka ??= {}, log })).offers;
    } finally {
      await ocr.close();
    }
  },
  dino: async ({ cache, now }) => (await readDinoOffers({ now, detailsCache: cache.dino ??= {}, log })).offers,
  lidl: async ({ now }) => (await readLidlOffers({ now, log })).offers,
  auchan: ({ cache, now }) => readAuchanOffers({ now, ended: cache.auchan ??= {}, ocrTsv: tesseractTsv, log }),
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
    if (!product || !offer.picture || !chains.includes(offer.storeId) || wanted.has(product.id)) continue;
    // Refused once from this chain's material: its next leaflet shows the same package.
    if (product.photo === 'ok' || (product.photo === 'no' && product.photoFrom === offer.storeId)) continue;
    // "Wszystkie kawy": a picture of one of them would claim too much.
    if (describe(offer).range) continue;
    wanted.set(product.id, offer);
  }
  return [...wanted.values()];
}

/** Cuts out the pictures wanted, page by page. @returns {Promise<{id:string, from:string, webp:Buffer}[]>} */
async function cutPictures(wanted, allOffers, catalog, max) {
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
  const list = wanted.slice(0, max).sort((a, b) => a.picture.url.localeCompare(b.picture.url));
  let page = null;
  try {
    for (const offer of list) {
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
  log(`pictures: ${photos.length} cut out of ${list.length} tried, ${wanted.length - list.length} left for the next run; refused: ${JSON.stringify(refused)}`);
  return photos;
}

const chunks = (list, size) => Array.from({ length: Math.ceil(list.length / size) }, (_, i) => list.slice(i * size, (i + 1) * size));

async function main() {
  const { values: args } = parseArgs({
    options: {
      only: { type: 'string' },
      out: { type: 'string', default: 'dist/promos' },
      photos: { type: 'string' },
      'max-photos': { type: 'string', default: '60' },
    },
  });
  const now = new Date();
  const chains = args.only ? args.only.split(',') : READ_CHAINS;
  const unknown = chains.filter((id) => !READERS[id]);
  if (unknown.length) throw new Error(`unknown chain: ${unknown.join(', ')}`);
  const { PROMO_PUSH_URL: url, PROMO_ADMIN_TOKEN: token } = process.env;
  const server = url && token ? new Server(url, token) : null;
  if (url && !token) throw new Error('PROMO_PUSH_URL is set and PROMO_ADMIN_TOKEN is not');

  await mkdir(args.out, { recursive: true });
  await mkdir(CACHE_DIR, { recursive: true });
  const cache = await readJson(CACHE_FILE, {});
  // Without the server's catalogue every product would look new and get a second card.
  const productsFile = join(args.out, 'products.json');
  const catalog = new ProductCatalog(server ? await server.products() : await readJson(productsFile, []));
  const switches = server ? await server.switches() : {};
  const photoChains = args.photos ? args.photos.split(',') : chains.filter((id) => switches[id]?.photos && switches[id].offers);

  const readings = [];
  const failed = [];
  for (const storeId of chains) {
    const started = Date.now();
    try {
      const all = await READERS[storeId]({ cache, now });
      const offers = groceriesOf(all).map((offer) => {
        const { product } = catalog.link(offer, now);
        return { ...offer, productId: product.id };
      });
      readings.push({ storeId, offers, leafletUrl: offers[0]?.leaflet.url || LEAFLET_PAGES[storeId] });
      log(`${storeId}: ${all.length} offers, ${offers.length} groceries, ${toPromos(offers).length} rows, ${Math.round((Date.now() - started) / 1000)} s`);
    } catch (err) {
      failed.push(storeId);
      console.error(`${storeId} not read: ${err.message}`);
    }
  }
  const oldest = new Date(now.getTime() - FORGET_PAGES_AFTER_DAYS * 86_400_000).toISOString().slice(0, 10);
  for (const [key, page] of Object.entries(cache.biedronka ?? {})) if (page.seen < oldest) delete cache.biedronka[key];
  await writeFile(CACHE_FILE, JSON.stringify(cache));

  const offers = readings.flatMap((r) => r.offers);
  const wanted = picturesWanted(offers, catalog, photoChains);
  const photos = wanted.length ? await cutPictures(wanted, offers, catalog, Number(args['max-photos'])) : [];

  for (const reading of readings) await writeFile(join(args.out, `${reading.storeId}.json`), JSON.stringify(reading, null, 1));
  if (server) {
    // The pictures first: a product is only said to have one once it is there.
    for (const part of chunks(photos, PHOTOS_PER_PUSH)) await server.put({ photos: part.map((p) => ({ ...p, webp: p.webp.toString('base64') })) });
    const changed = [...catalog.changed].map((id) => catalog.products.get(id));
    for (const part of chunks(changed, 500)) await server.put({ products: part });
    for (const reading of readings) await server.put({ reading });
    log(`sent: ${readings.map((r) => r.storeId).join(', ') || 'nothing'}; ${changed.length} products, ${photos.length} pictures`);
  } else {
    await writeFile(productsFile, JSON.stringify(catalog, null, 1));
    await mkdir(join(args.out, 'photos'), { recursive: true });
    for (const p of photos) await writeFile(join(args.out, 'photos', `${p.id}.webp`), p.webp);
    log(`kept in ${args.out}: no PROMO_PUSH_URL`);
  }
  // A red run is how the owner learns that a chain has changed its site.
  if (failed.length) process.exitCode = 1;
}

if (process.argv[1]?.endsWith('collect.mjs')) await main();

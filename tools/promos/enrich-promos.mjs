#!/usr/bin/env node
/**
 * Scrapes current & upcoming Biedronka/Lidl/Kaufland/Auchan/Dino leaflets from Blix, reads the price
 * box of every offer's leaflet cutout ("28% TANIEJ", "cena przed obniżką 1,39", "-47% przy zakupie
 * 6", "DRUGI PRODUKT 54% TANIEJ") and writes an enriched v3 promos feed plus the box readings.
 *
 *   node tools/promos/enrich-promos.mjs --out dist/promos/promos-v3.json
 *   node tools/promos/enrich-promos.mjs --out dist/promos/promos-v3.json --no-ocr
 *   node tools/promos/enrich-promos.mjs --max-new 200          # OCR at most 200 new cutouts
 *   node tools/promos/enrich-promos.mjs --auchan-pdf https://…/2617_INTERNET.pdf
 *   node tools/promos/enrich-promos.mjs --out dist/promos/promos-v3.json --pdf-offers dist/promos/pdf-offers.json
 *
 * `--pdf-offers` adds the offers OCR'd with RapidOCR from image-only PDF leaflets by
 * pdf-leaflets.mjs (Auchan's weekly gazetka, which Blix does not index). When they bring Auchan
 * above AUCHAN_BLIX_OFFER_FLOOR, the tesseract page reader below is not needed and is skipped.
 *
 * Needs `npm ci` in tools/promos (tesseract.js and sharp). Blix itself publishes only the promo
 * price; the cutout is where the discount is printed. Readings are cached per cutout, so a run
 * only reads the leaflets published since the last one.
 *
 * Auchan is a special case: Blix serves `window.offers = []` for all of its leaflets, so its offers
 * are OCR'd off the page images — from Auchan's own leaflet PDF (auto-discovered, or given with
 * `--auchan-pdf` / the comma-separated `AUCHAN_PDF_URLS` env var) or, failing that, from the page
 * JPEGs Blix still lists in `window.leaflet.pages`.
 *
 * When PROMO_PUSH_URL and PROMO_ADMIN_TOKEN are set, the box readings are PUT to `/api/promos`,
 * which lays them over the offers it scrapes from Blix itself. The feed stays the server's own: if
 * this job stops, the promos stay current and only lose their read discounts as the readings expire.
 */
import { execFile } from 'node:child_process';
import { createHash } from 'node:crypto';
import { mkdir, readFile, rm, writeFile } from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { promisify } from 'node:util';
import {
  deduplicateUmbrellaPromos,
  isNonFoodLeaflet,
  matchOfferToIngredient,
  normalize,
  parsePromoBannerText,
  resolveLeafletPricing,
  resolvePromoPackSize,
  selectGroceries,
} from './promo-mechanics.mjs';
import { mergePdfLeafletItems } from './pdf-offer-extractor.mjs';
import { cutoutIdOf, readLeafletBox, sanitizeLeafletReading } from '../../lib/leaflet-box.js';
import { createLeafletOcr, LEAFLET_OCR_VERSION } from './leaflet-ocr.mjs';
import {
  discoverActiveAuchanPdfUrls,
  extractBlixLeafletPageUrls,
  extractJpegsFromPdfBuffer,
  parseAuchanPageTsv,
} from './auchan-pdf-parser.mjs';

const execFileAsync = promisify(execFile);

const STORES = ['biedronka', 'lidl', 'kaufland', 'auchan', 'dino'];

/** Below this many Blix offers, Auchan is served `window.offers = []` and the PDF is the only source. */
const AUCHAN_BLIX_OFFER_FLOOR = 10;
const AUCHAN_PDF_MAX_BYTES = 80 * 1024 * 1024;
const AUCHAN_PDF_TIMEOUT_MS = 30_000;
const AUCHAN_MAX_PAGES = 60;
/** Bumped when `parseAuchanPageTsv` changes shape, so cached pages are re-read. */
const AUCHAN_TSV_CACHE_PREFIX = 'auchan-tsv-v1';
const UPCOMING_DAYS = 3;
const MAX_LEAFLETS_PER_STORE = 15;
const MAX_PRICE_GROSZE = 50_000;
/** New cutouts read per run; the rest wait for the next run (every 6 h), cached ones cost nothing. */
const MAX_NEW_CUTOUTS = 2500;
/** Stop starting new cutouts after this long, so the job always finishes and saves its cache. */
const CUTOUT_TIME_BUDGET_MS = 75 * 60 * 1000;
const OCR_CONCURRENCY = 6;
const CACHE_PATH = path.resolve(process.cwd(), '.cache', 'promo-ocr-cache.json');
const TESSDATA_DIR = path.resolve(process.cwd(), '.cache', 'tessdata');
/** Each pass's text is kept to this length in the cache; the price box is never further in. */
const MAX_PASS_TEXT = 1200;

function arg(name) {
  const i = process.argv.indexOf(name);
  return i >= 0 ? process.argv[i + 1] : undefined;
}

function hasFlag(name) {
  return process.argv.includes(name);
}

function sha1(text) {
  return createHash('sha1').update(text).digest('hex');
}

async function httpGetText(url, timeoutMs = 6000) {
  try {
    const res = await fetch(url, {
      headers: {
        'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36',
        Accept: 'text/html,application/json,*/*',
      },
      signal: AbortSignal.timeout(timeoutMs),
    });
    if (!res.ok) return null;
    return await res.text();
  } catch {
    return null;
  }
}

function parseDateOrNull(raw) {
  const d = new Date(String(raw).trim());
  return Number.isNaN(d.getTime()) ? null : d;
}

const LEAFLET_CARD_RX =
  /data-brand-slug="([a-z0-9-]+)"\s+data-leaflet-id="(\d+)"\s+data-leaflet-name="([^"]*)"[^>]*?data-date-start="([^"]+)"\s+data-date-end="([^"]+)"/g;

async function fetchLeafletsForStore(storeId) {
  const html = await httpGetText(`https://blix.pl/sklep/${storeId}/`);
  if (!html) return [];

  const now = new Date();
  const maxStart = new Date(now.getTime() + UPCOMING_DAYS * 86_400_000);
  const byUrl = new Map();

  for (const m of html.matchAll(LEAFLET_CARD_RX)) {
    if (m[1] !== storeId) continue;
    const url = `https://blix.pl/sklep/${storeId}/gazetka/${m[2]}/`;
    if (byUrl.has(url)) continue;
    byUrl.set(url, {
      url,
      name: m[3].replace(/&amp;/g, '&'),
      start: parseDateOrNull(m[4]),
      end: parseDateOrNull(m[5]),
    });
  }

  if (byUrl.size === 0) {
    const linkRx = new RegExp(`(?:https://blix\\.pl)?(/sklep/${storeId}/gazetka/\\d+/)`, 'gi');
    for (const m of html.matchAll(linkRx)) {
      const url = `https://blix.pl${m[1]}`;
      if (!byUrl.has(url)) byUrl.set(url, { url, name: '', start: null, end: null });
    }
  }

  return [...byUrl.values()]
    .filter((l) => !l.end || l.end >= now)
    .filter((l) => !l.start || l.start <= maxStart)
    .filter((l) => !isNonFoodLeaflet(l.name))
    .slice(0, MAX_LEAFLETS_PER_STORE);
}

async function fetchLeafletOffers(url) {
  const html = await httpGetText(url, 8000);
  if (!html) return [];
  const match = html.match(/window\.offers\s*=\s*(\[[^\r\n]+\])/);
  if (!match) return [];
  try {
    return JSON.parse(match[1]);
  } catch {
    return [];
  }
}

/**
 * All grocery offers across a store's current/upcoming leaflets, deduped per product name.
 * Biedronka in particular runs several active leaflets at once (e.g. "Od czwartku", "Świąteczna
 * Lista Zakupów", "Od poniedziałku") and the same product can appear in more than one with
 * different prices — including a multi-buy listing with price 0/null. Keep only the best priced
 * offer per name: a positive price always beats a 0/null one, and between two positive prices the
 * lower one wins.
 */
async function collectStoreOffers(storeId) {
  const leaflets = await fetchLeafletsForStore(storeId);
  const now = new Date();
  const byName = new Map();

  for (const leaflet of leaflets) {
    const offers = await fetchLeafletOffers(leaflet.url);
    const keep = selectGroceries(offers.map((o) => o?.name || ''));
    offers.forEach((o, i) => {
      if (!keep[i] || !o?.name) return;
      const priceGrosze = Number(o.price || 0);
      // Multi-buy deals (2+2 GRATIS, etc.) are listed with price 0/null — still a real promo.
      if (priceGrosze < 0 || priceGrosze > MAX_PRICE_GROSZE) return;

      const endRaw = o.dateEnd?.date;
      if (endRaw) {
        const end = parseDateOrNull(String(endRaw).replace(' ', 'T'));
        if (end && end < now) return;
      }

      const key = normalize(o.name);
      const existing = byName.get(key);
      if (existing) {
        const isBetter =
          (priceGrosze > 0 && existing.priceGrosze <= 0) ||
          (priceGrosze > 0 && existing.priceGrosze > 0 && priceGrosze < existing.priceGrosze);
        if (!isBetter) return;
      }

      byName.set(key, { storeId, leaflet, offer: o, priceGrosze });
    });
  }

  return [...byName.values()];
}

async function checkTesseractAvailable() {
  try {
    await execFileAsync('tesseract', ['--version']);
    return true;
  } catch {
    return false;
  }
}

async function loadOcrCache() {
  try {
    return JSON.parse(await readFile(CACHE_PATH, 'utf8'));
  } catch {
    return {};
  }
}

async function saveOcrCache(cache) {
  await mkdir(path.dirname(CACHE_PATH), { recursive: true });
  await writeFile(CACHE_PATH, JSON.stringify(cache), 'utf8');
}

/** Cache entries this version still uses: current cutout readings and Auchan page TSVs. */
function pruneOcrCache(cache, liveCutoutKeys) {
  for (const key of Object.keys(cache)) {
    if (key.startsWith(`${AUCHAN_TSV_CACHE_PREFIX}:`)) continue;
    if (!liveCutoutKeys.has(key)) delete cache[key];
  }
}

const cutoutCacheKey = (id) => `${LEAFLET_OCR_VERSION}:${id}`;

/**
 * Reads the price box of every offer's cutout not read before, most useful first: offers matched to
 * an ingredient (the ones a shopping list can use), then priced ones. Returns cutout uuid → the text
 * of each OCR pass.
 */
async function readCutouts(allOffers, cache, { maxNew = MAX_NEW_CUTOUTS } = {}) {
  const byId = new Map();
  for (const item of allOffers) {
    const id = cutoutIdOf(item.offer.image);
    if (!id) continue;
    const score = (matchOfferToIngredient(item.offer.name) ? 2 : 0) + (item.priceGrosze > 0 ? 1 : 0);
    if (!byId.has(id) || byId.get(id) < score) byId.set(id, score);
  }
  const ids = [...byId.entries()].sort((a, b) => b[1] - a[1]).map(([id]) => id);
  const textsById = new Map();
  const toRead = [];
  for (const id of ids) {
    const cached = cache[cutoutCacheKey(id)];
    if (cached) textsById.set(id, cached);
    else toRead.push(id);
  }
  const pending = toRead.slice(0, maxNew);
  console.log(`Cutouts: ${ids.length} live, ${textsById.size} read before, ${pending.length} to read now` +
    (toRead.length > pending.length ? ` (${toRead.length - pending.length} left for the next run)` : ''));
  if (pending.length === 0) return { textsById, liveKeys: new Set(ids.map(cutoutCacheKey)) };

  await mkdir(TESSDATA_DIR, { recursive: true });
  const ocr = await createLeafletOcr({ cacheDir: TESSDATA_DIR });
  const started = Date.now();
  let done = 0;
  let failed = 0;
  try {
    await runPool(
      pending,
      async (id) => {
        if (Date.now() - started > CUTOUT_TIME_BUDGET_MS) return;
        try {
          const jpeg = await httpGetBuffer(`https://imgproxy.blix.pl/product_occurrence//${id}.jpg?ext=jpg`, 15_000, 5 * 1024 * 1024);
          const passes = await ocr.read(jpeg);
          for (const name of Object.keys(passes)) passes[name] = passes[name].slice(0, MAX_PASS_TEXT);
          cache[cutoutCacheKey(id)] = passes;
          textsById.set(id, passes);
          done += 1;
          if (done % 250 === 0) console.log(`  ${done}/${pending.length} cutouts read (${Math.round((Date.now() - started) / 1000)} s)`);
        } catch (err) {
          failed += 1;
          if (failed <= 5) console.error(`Cutout ${id} failed:`, err.message || err);
        }
      },
      OCR_CONCURRENCY
    );
  } finally {
    await ocr.close();
  }
  console.log(`Cutouts: ${done} read in ${Math.round((Date.now() - started) / 1000)} s, ${failed} failed`);
  return { textsById, liveKeys: new Set(ids.map(cutoutCacheKey)) };
}

/** Simple fixed-size worker pool — runs `worker` over `items` with at most `concurrency` in flight. */
async function runPool(items, worker, concurrency) {
  let next = 0;
  async function take() {
    while (next < items.length) {
      const i = next++;
      await worker(items[i], i);
    }
  }
  await Promise.all(Array.from({ length: Math.min(concurrency, items.length) }, take));
}

// ---------------------------------------------------------------------------
// Auchan: the leaflet PDF and the Blix page images
// ---------------------------------------------------------------------------

async function httpGetBuffer(url, timeoutMs, maxBytes) {
  const res = await fetch(url, {
    headers: { 'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36' },
    signal: AbortSignal.timeout(timeoutMs),
  });
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  const declared = Number(res.headers.get('content-length') || 0);
  if (maxBytes && declared > maxBytes) throw new Error(`too large: ${declared} bytes`);
  const buf = Buffer.from(await res.arrayBuffer());
  if (maxBytes && buf.length > maxBytes) throw new Error(`too large: ${buf.length} bytes`);
  return buf;
}

/** `tesseract <page.jpg> stdout -l pol+eng --psm 11 tsv` — sparse-text mode, with word boxes. */
async function ocrPageTsv(jpegBuffer) {
  const tmpFile = path.join(os.tmpdir(), `auchan-page-${sha1(jpegBuffer)}.jpg`);
  await writeFile(tmpFile, jpegBuffer);
  try {
    const { stdout } = await execFileAsync(
      'tesseract',
      [tmpFile, 'stdout', '-l', 'pol+eng', '--psm', '11', 'tsv'],
      { maxBuffer: 32 * 1024 * 1024 }
    );
    return stdout;
  } finally {
    await rm(tmpFile, { force: true });
  }
}

/** The page JPEGs of every live Auchan leaflet PDF, newest catalogue first. */
async function fetchAuchanPdfPages(explicitUrls) {
  const urls = await discoverActiveAuchanPdfUrls({ explicitUrls });
  const pages = [];
  for (const url of urls) {
    try {
      const pdf = await httpGetBuffer(url, AUCHAN_PDF_TIMEOUT_MS, AUCHAN_PDF_MAX_BYTES);
      const jpegs = extractJpegsFromPdfBuffer(pdf);
      console.log(`[auchan] ${url} -> ${jpegs.length} page JPEGs`);
      for (const jpeg of jpegs) pages.push(jpeg);
    } catch (err) {
      console.error(`[auchan] PDF ${url} failed:`, err.message || err);
    }
    if (pages.length >= AUCHAN_MAX_PAGES) break;
  }
  return pages.slice(0, AUCHAN_MAX_PAGES);
}

/** Fallback when no PDF is reachable: the same pages as served by Blix's own leaflet viewer. */
async function fetchAuchanBlixPages() {
  const leaflets = await fetchLeafletsForStore('auchan');
  const pages = [];
  let validLabel = 'Gazetka tygodnia';
  for (const leaflet of leaflets) {
    const html = await httpGetText(leaflet.url, 8000);
    if (!html) continue;
    const parsed = extractBlixLeafletPageUrls(html);
    if (!parsed.offersEmpty || parsed.pageUrls.length === 0) continue;
    if (parsed.validLabel) validLabel = parsed.validLabel;
    for (const pageUrl of parsed.pageUrls) {
      if (pages.length >= AUCHAN_MAX_PAGES) break;
      try {
        pages.push(await httpGetBuffer(pageUrl, 15_000, AUCHAN_PDF_MAX_BYTES));
      } catch (err) {
        console.error(`[auchan] page ${pageUrl} failed:`, err.message || err);
      }
    }
    if (pages.length >= AUCHAN_MAX_PAGES) break;
  }
  console.log(`[auchan] ${pages.length} leaflet page images from Blix`);
  return { pages, validLabel };
}

/**
 * Auchan promos read off page images rather than `window.offers`. The TSV of each page is cached by
 * the hash of the JPEG itself, so a re-run of an unchanged leaflet costs no tesseract calls at all.
 */
async function collectAuchanPdfPromos(cache, explicitUrls) {
  let pages = await fetchAuchanPdfPages(explicitUrls);
  let validLabel = 'Gazetka tygodnia';
  if (pages.length === 0) {
    const fromBlix = await fetchAuchanBlixPages();
    pages = fromBlix.pages;
    validLabel = fromBlix.validLabel;
  }
  if (pages.length === 0) return [];

  const tsvByPage = new Array(pages.length).fill('');
  let newOcrCalls = 0;
  await runPool(
    pages.map((jpeg, index) => ({ jpeg, index })),
    async ({ jpeg, index }) => {
      const key = `${AUCHAN_TSV_CACHE_PREFIX}:${sha1(jpeg)}`;
      if (Object.prototype.hasOwnProperty.call(cache, key)) {
        tsvByPage[index] = cache[key];
        return;
      }
      try {
        const tsv = await ocrPageTsv(jpeg);
        cache[key] = tsv;
        tsvByPage[index] = tsv;
        newOcrCalls += 1;
      } catch (err) {
        console.error(`[auchan] OCR of page ${index + 1} failed:`, err.message || err);
      }
    },
    OCR_CONCURRENCY
  );

  const promos = tsvByPage.flatMap((tsv, index) =>
    tsv ? parseAuchanPageTsv(tsv, { pageNumber: index + 1, validLabel }) : []
  );
  console.log(
    `[auchan] ${promos.length} promos from ${pages.length} pages (${newOcrCalls} new OCR calls, ` +
      `${pages.length - newOcrCalls} cached)`
  );
  return promos;
}

function formatValidLabel(offer, now) {
  const startRaw = offer.dateStart?.date;
  const endRaw = offer.dateEnd?.date;
  const start = startRaw ? parseDateOrNull(String(startRaw).replace(' ', 'T')) : null;
  const end = endRaw ? parseDateOrNull(String(endRaw).replace(' ', 'T')) : null;
  const pad = (n) => String(n).padStart(2, '0');
  if (start && start > now) return `Od ${pad(start.getDate())}.${pad(start.getMonth() + 1)}`;
  if (end) return `Do ${pad(end.getDate())}.${pad(end.getMonth() + 1)}`;
  return 'Gazetka tygodnia';
}

/** What the leaflet box says about [item], or null when its readings confirm nothing. */
function readingFor(item, textsById) {
  const id = cutoutIdOf(item.offer.image);
  const passes = id ? textsById.get(id) : null;
  if (!passes) return null;
  const reading = readLeafletBox(Object.values(passes), { priceGrosze: item.priceGrosze, storeId: item.storeId });
  return sanitizeLeafletReading(reading) ? { id, reading } : null;
}

/**
 * The terms of an offer OCR'd from a PDF leaflet (pdf-offer-extractor.mjs): its banner text, plus
 * the pre-discount price printed next to the tag ("6,98*") when the banner names none. Null for
 * offers that came from Blix.
 */
function pdfLeafletMechanics(item, discountFromBlix) {
  if (item.bannerText == null) return null;
  const mechanics = parsePromoBannerText(item.bannerText, item.priceGrosze, discountFromBlix);
  const knownRegular = Number(item.offer.regularPriceGrosze || 0) / 100;
  if (!(mechanics.regularPrice > 0) && knownRegular > item.priceGrosze / 100) {
    return { ...mechanics, regularPrice: knownRegular };
  }
  return mechanics;
}

function buildPromo(item, boxReading) {
  const { storeId, offer, priceGrosze } = item;
  const matcher = matchOfferToIngredient(offer.name);
  const discountFromBlix = Number(offer.percentDiscount || 0);
  // The box's confirmed reading, else whatever the offer's own name says ("… 2+1 gratis").
  const mechanics =
    boxReading?.reading ??
    pdfLeafletMechanics(item, discountFromBlix) ??
    parsePromoBannerText(offer.name, priceGrosze, discountFromBlix);
  // Only what the leaflet box says (its percentage, its "przed obniżką" price, a multi-buy) or
  // Blix's own percentage — never the catalog reference price, which made "-90%" out of 0,99 zł/100 g.
  const pricing = resolveLeafletPricing({ priceGrosze, blixPercent: discountFromBlix, mechanics });
  const { promoPrice, regularPrice, discountPercent, discountSource } = pricing;

  const brandSuffix =
    offer.brandName && !offer.name.toLowerCase().includes(String(offer.brandName).toLowerCase())
      ? ` ${offer.brandName}`
      : '';
  const fullNamePl = `${offer.name}${brandSuffix}`.trim().slice(0, 80);
  const pack = resolvePromoPackSize(offer.name, matcher, promoPrice);
  const crc = sha1(`${storeId}|${offer.name}|${priceGrosze}`).slice(0, 10);

  return {
    id: `live_${storeId}_${offer.leafletId || 0}_${crc}`,
    storeId,
    ingredientId: matcher?.id || '',
    productTitlePl: fullNamePl,
    productTitleUk: matcher ? `${matcher.nameUk} · ${offer.name}`.slice(0, 64) : fullNamePl,
    packQty: pack.qty,
    packUnitCode: pack.unitCode,
    promoPrice,
    regularPrice,
    discountPercent,
    discountSource,
    validLabel: formatValidLabel(offer, new Date()),
    imageUrl: offer.image || '',
    mechanicType: mechanics.mechanicType || 'SINGLE_DISCOUNT',
    minBuyQty: mechanics.minBuyQty ?? 1,
    freeQty: mechanics.freeQty ?? 0,
    secondDiscountPercent: mechanics.secondDiscountPercent ?? 0,
    promoBadgePl: mechanics.promoBadgePl || pricing.promoBadgePl || '',
    promoBadgeUk: mechanics.promoBadgeUk || pricing.promoBadgeUk || '',
    loyaltyCard: mechanics.loyaltyCard || '',
    limitLabel: mechanics.limitLabel || '',
  };
}

/** PUTs the box readings to the live feed. Fails the run on a refusal, so a broken push is seen. */
async function pushReadings(readings) {
  const pushUrl = process.env.PROMO_PUSH_URL;
  const adminToken = process.env.PROMO_ADMIN_TOKEN;
  const count = Object.keys(readings).length;
  if (!pushUrl || !adminToken) {
    console.log(`Not pushing ${count} readings: PROMO_PUSH_URL or PROMO_ADMIN_TOKEN is not set.`);
    return true;
  }
  try {
    const res = await fetch(pushUrl, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${adminToken}` },
      body: JSON.stringify({ readings }),
      signal: AbortSignal.timeout(30_000),
    });
    const body = await res.text();
    console.log(`Pushed ${count} readings to ${pushUrl} -> HTTP ${res.status} ${body.slice(0, 200)}`);
    return res.ok;
  } catch (err) {
    console.error(`Push to ${pushUrl} failed:`, err.message || err);
    return false;
  }
}

async function main() {
  const outPath = path.resolve(arg('--out') || 'dist/promos/promos-v3.json');
  const noOcr = hasFlag('--no-ocr');

  // The tesseract binary reads Auchan's PDF pages; the cutouts are read with tesseract.js.
  const ocrAvailable = noOcr ? false : await checkTesseractAvailable();
  const maxNew = Number(arg('--max-new') ?? MAX_NEW_CUTOUTS);

  const perStore = await Promise.all(
    STORES.map(async (storeId) => {
      try {
        const offers = await collectStoreOffers(storeId);
        console.log(`[${storeId}] ${offers.length} grocery offers collected`);
        return offers;
      } catch (err) {
        console.error(`[${storeId}] scrape failed:`, err.message || err);
        return [];
      }
    })
  );
  const pdfOffersPath = arg('--pdf-offers');
  let pdfOffers = [];
  if (pdfOffersPath) {
    try {
      pdfOffers = JSON.parse(await readFile(path.resolve(pdfOffersPath), 'utf8')).offers || [];
    } catch (err) {
      console.error(`Could not read ${pdfOffersPath}:`, err.message || err);
    }
  }
  const allOffers = mergePdfLeafletItems(perStore.flat(), pdfOffers);
  if (pdfOffers.length) console.log(`PDF leaflets: ${pdfOffers.length} offers read, ${allOffers.filter((i) => i.bannerText != null).length} grocery offers kept`);

  const auchanBlixOffers = allOffers.filter((o) => o.storeId === 'auchan').length;
  const auchanExplicitPdfs = [arg('--auchan-pdf')].filter(Boolean);
  // An explicitly named PDF is always read; otherwise only when Blix left Auchan all but empty.
  const auchanNeedsPdf =
    auchanExplicitPdfs.length > 0 ||
    !!process.env.AUCHAN_PDF_URLS ||
    auchanBlixOffers < AUCHAN_BLIX_OFFER_FLOOR;
  if (auchanNeedsPdf && !ocrAvailable) {
    console.warn(
      `[auchan] only ${auchanBlixOffers} Blix offers and no tesseract — the leaflet PDF cannot be read.`
    );
  }

  const cache = noOcr ? {} : await loadOcrCache();
  let auchanPdfPromos = [];
  // Blix publishes `window.offers = []` for every Auchan leaflet while still serving the page
  // images, and Auchan's own national leaflet PDF is a stack of raw JPEGs — so for Auchan the
  // page pixels are the only place the offers exist at all.
  if (auchanNeedsPdf && ocrAvailable) {
    try {
      auchanPdfPromos = await collectAuchanPdfPromos(cache, auchanExplicitPdfs);
    } catch (err) {
      console.error('[auchan] PDF/page extraction failed:', err.message || err);
    }
  }

  let textsById = new Map();
  if (!noOcr) {
    const read = await readCutouts(allOffers, cache, { maxNew });
    textsById = read.textsById;
    pruneOcrCache(cache, read.liveKeys);
    await saveOcrCache(cache);
  }

  const readings = {};
  const promos = deduplicateUmbrellaPromos([
    ...allOffers.map((item) => {
      const boxReading = readingFor(item, textsById);
      if (boxReading) readings[boxReading.id] = sanitizeLeafletReading(boxReading.reading);
      return buildPromo(item, boxReading);
    }),
    ...auchanPdfPromos,
  ]);

  for (const storeId of STORES) {
    const own = promos.filter((p) => p.storeId === storeId);
    const printed = own.filter((p) => p.discountSource === 'leaflet').length;
    const mechanic = own.filter((p) => p.mechanicType && p.mechanicType !== 'SINGLE_DISCOUNT').length;
    console.log(`[${storeId}] ${own.length} promos: ${printed} with a printed discount, ${mechanic} multi-buy`);
  }

  const output = {
    version: 3,
    country: 'PL',
    currency: 'PLN',
    updatedAt: new Date().toISOString(),
    promos,
  };

  await mkdir(path.dirname(outPath), { recursive: true });
  await writeFile(outPath, JSON.stringify(output, null, 2), 'utf8');
  console.log(`Wrote ${promos.length} promos -> ${outPath}`);
  const readingsPath = path.join(path.dirname(outPath), 'leaflet-readings.json');
  await writeFile(readingsPath, JSON.stringify({ updatedAt: output.updatedAt, readings }, null, 1), 'utf8');
  console.log(`Wrote ${Object.keys(readings).length} box readings -> ${readingsPath}`);

  if (!(await pushReadings(readings))) process.exitCode = 1;
}

main().catch((err) => {
  console.error(err.message || err);
  process.exit(1);
});

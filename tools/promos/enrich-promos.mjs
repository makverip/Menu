#!/usr/bin/env node
/**
 * Scrapes current & upcoming Biedronka/Lidl/Kaufland/Auchan/Dino leaflets from Blix, OCRs the
 * multi-buy banner images with a local `tesseract` binary when available, and writes an enriched
 * v3 promos feed.
 *
 *   node tools/promos/enrich-promos.mjs --out dist/promos/promos-v3.json
 *   node tools/promos/enrich-promos.mjs --out dist/promos/promos-v3.json --no-ocr
 *   node tools/promos/enrich-promos.mjs --auchan-pdf https://…/2617_INTERNET.pdf
 *
 * Auchan is a special case: Blix serves `window.offers = []` for all of its leaflets, so its offers
 * are OCR'd off the page images — from Auchan's own leaflet PDF (auto-discovered, or given with
 * `--auchan-pdf` / the comma-separated `AUCHAN_PDF_URLS` env var) or, failing that, from the page
 * JPEGs Blix still lists in `window.leaflet.pages`.
 *
 * When PROMO_PUSH_URL and PROMO_ADMIN_TOKEN are set, the enriched promos are also PUT to
 * `/api/promos` so the live Redis-backed feed picks them up without waiting for its own cache TTL.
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
  resolvePromoPackSize,
  selectGroceries,
} from './promo-mechanics.mjs';
import {
  discoverActiveAuchanPdfUrls,
  extractBlixLeafletPageUrls,
  extractJpegsFromPdfBuffer,
  parseAuchanPageTsv,
} from './auchan-pdf-parser.mjs';

const execFileAsync = promisify(execFile);

const STORES = ['biedronka', 'lidl', 'kaufland', 'auchan', 'dino'];
const PRIORITY_OCR_STORES = new Set(['biedronka', 'lidl', 'kaufland', 'auchan']);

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
const MAX_NEW_OCR_CALLS = 250;
const OCR_CONCURRENCY = 6;
const CACHE_PATH = path.resolve(process.cwd(), '.cache', 'promo-ocr-cache.json');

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

async function ocrImage(imageUrl) {
  const res = await fetch(imageUrl, { signal: AbortSignal.timeout(10_000) });
  if (!res.ok) throw new Error(`image download failed: HTTP ${res.status}`);
  const buf = Buffer.from(await res.arrayBuffer());
  const tmpFile = path.join(os.tmpdir(), `promo-ocr-${sha1(imageUrl)}.jpg`);
  await writeFile(tmpFile, buf);
  try {
    const { stdout } = await execFileAsync('tesseract', [tmpFile, 'stdout', '-l', 'pol+eng', '--psm', '6']);
    return stdout.trim();
  } finally {
    await rm(tmpFile, { force: true });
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

function buildPromo(item, ocrText) {
  const { storeId, offer, priceGrosze } = item;
  const matcher = matchOfferToIngredient(offer.name);
  const discountFromBlix = Number(offer.percentDiscount || 0);
  const mechanics = parsePromoBannerText(ocrText || '', priceGrosze, discountFromBlix);

  const promoPriceFromBlix = priceGrosze > 0 ? Math.round(priceGrosze) / 100 : 0;
  let promoPrice = mechanics.promoPrice ?? promoPriceFromBlix;
  let regularPrice = mechanics.regularPrice;
  let discountPercent = mechanics.discountPercent;

  if (regularPrice == null) {
    if (discountFromBlix > 0 && discountFromBlix < 90 && promoPrice > 0) {
      regularPrice = Math.round((promoPrice / (1 - discountFromBlix / 100)) * 100) / 100;
    } else if (matcher && promoPrice > 0 && promoPrice < matcher.refPrice * 0.92) {
      regularPrice = matcher.refPrice;
    } else {
      regularPrice = promoPrice;
    }
  }
  if (!discountPercent && regularPrice > 0 && promoPrice > 0) {
    discountPercent = Math.round((1 - promoPrice / regularPrice) * 100);
  }
  discountPercent = Math.max(0, Math.min(90, discountPercent || 0));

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
    validLabel: formatValidLabel(offer, new Date()),
    imageUrl: offer.image || '',
    mechanicType: mechanics.mechanicType || 'SINGLE_DISCOUNT',
    minBuyQty: mechanics.minBuyQty ?? 1,
    freeQty: mechanics.freeQty ?? 0,
    secondDiscountPercent: mechanics.secondDiscountPercent ?? 0,
    promoBadgePl: mechanics.promoBadgePl || '',
    promoBadgeUk: mechanics.promoBadgeUk || '',
    loyaltyCard: mechanics.loyaltyCard || '',
    limitLabel: mechanics.limitLabel || '',
  };
}

async function pushToApi(promos) {
  const pushUrl = process.env.PROMO_PUSH_URL;
  const adminToken = process.env.PROMO_ADMIN_TOKEN;
  if (!pushUrl || !adminToken) return;
  try {
    const res = await fetch(pushUrl, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${adminToken}` },
      body: JSON.stringify({ promos }),
      signal: AbortSignal.timeout(15_000),
    });
    const body = await res.text();
    console.log(`Pushed ${promos.length} promos to ${pushUrl} -> HTTP ${res.status} ${body.slice(0, 200)}`);
  } catch (err) {
    console.error(`Push to ${pushUrl} failed:`, err.message || err);
  }
}

async function main() {
  const outPath = path.resolve(arg('--out') || 'dist/promos/promos-v3.json');
  const noOcr = hasFlag('--no-ocr');

  const ocrAvailable = noOcr ? false : await checkTesseractAvailable();
  if (!noOcr && !ocrAvailable) {
    console.warn('tesseract binary not found on PATH — continuing without OCR (pass --no-ocr to silence this).');
  }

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
  const allOffers = perStore.flat();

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

  const ocrTextByItem = new Map();
  let auchanPdfPromos = [];
  if (ocrAvailable) {
    const cache = await loadOcrCache();
    let newOcrCalls = 0;

    // Blix publishes `window.offers = []` for every Auchan leaflet while still serving the page
    // images, and Auchan's own national leaflet PDF is a stack of raw JPEGs — so for Auchan the
    // page pixels are the only place the offers exist at all.
    if (auchanNeedsPdf) {
      try {
        auchanPdfPromos = await collectAuchanPdfPromos(cache, auchanExplicitPdfs);
      } catch (err) {
        console.error('[auchan] PDF/page extraction failed:', err.message || err);
      }
    }

    // OCR offers with a banner image first; zero-price offers and Biedronka/Lidl/Kaufland first,
    // since those are the stores/offers most likely to be multi-buy deals worth decoding.
    const candidates = allOffers
      .map((item, index) => ({ item, index }))
      .filter(({ item }) => !!item.offer.image);
    candidates.sort((a, b) => {
      const score = ({ item }) => (item.priceGrosze === 0 ? 1 : 0) + (PRIORITY_OCR_STORES.has(item.storeId) ? 1 : 0);
      return score(b) - score(a);
    });

    await runPool(
      candidates,
      async ({ item }) => {
        const imageUrl = item.offer.image;
        const key = sha1(imageUrl);
        if (Object.prototype.hasOwnProperty.call(cache, key)) {
          ocrTextByItem.set(item, cache[key]);
          return;
        }
        if (newOcrCalls >= MAX_NEW_OCR_CALLS) return;
        newOcrCalls += 1;
        try {
          const text = await ocrImage(imageUrl);
          cache[key] = text;
          ocrTextByItem.set(item, text);
        } catch (err) {
          console.error('OCR failed for', imageUrl, err.message || err);
        }
      },
      OCR_CONCURRENCY
    );

    await saveOcrCache(cache);
    console.log(`OCR: ${newOcrCalls} new calls, ${ocrTextByItem.size - newOcrCalls} cache hits reused`);
  }

  const promos = deduplicateUmbrellaPromos([
    ...allOffers.map((item) => buildPromo(item, ocrTextByItem.get(item) || '')),
    ...auchanPdfPromos,
  ]);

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

  await pushToApi(promos);
}

main().catch((err) => {
  console.error(err.message || err);
  process.exit(1);
});

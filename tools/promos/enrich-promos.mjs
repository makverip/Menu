#!/usr/bin/env node
/**
 * Scrapes current & upcoming Biedronka/Lidl/Kaufland/Auchan/Dino leaflets from Blix, OCRs the
 * multi-buy banner images with a local `tesseract` binary when available, and writes an enriched
 * v3 promos feed.
 *
 *   node tools/promos/enrich-promos.mjs --out dist/promos/promos-v3.json
 *   node tools/promos/enrich-promos.mjs --out dist/promos/promos-v3.json --no-ocr
 *   node tools/promos/enrich-promos.mjs --out dist/promos/promos-v3.json --pdf-offers dist/promos/pdf-offers.json
 *
 * `--pdf-offers` adds the offers OCR'd from image-only PDF leaflets by pdf-leaflets.mjs (Auchan's
 * weekly gazetka, which Blix does not index).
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
  isNonFoodLeaflet,
  matchOfferToIngredient,
  normalize,
  parsePromoBannerText,
  resolvePromoPackSize,
  selectGroceries,
} from './promo-mechanics.mjs';
import { mergePdfLeafletItems } from './pdf-offer-extractor.mjs';

const execFileAsync = promisify(execFile);

const STORES = ['biedronka', 'lidl', 'kaufland', 'auchan', 'dino'];
const PRIORITY_OCR_STORES = new Set(['biedronka', 'lidl', 'kaufland']);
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

  const knownRegular = Number(offer.regularPriceGrosze || 0) / 100;
  if (regularPrice == null && knownRegular > 0 && knownRegular > promoPrice) {
    // PDF leaflets print the pre-discount price next to the tag ("6,98*").
    regularPrice = knownRegular;
  }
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

  const ocrTextByItem = new Map();
  if (ocrAvailable) {
    const cache = await loadOcrCache();
    let newOcrCalls = 0;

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

  const promos = allOffers.map((item) => buildPromo(item, item.bannerText ?? ocrTextByItem.get(item) ?? ''));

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

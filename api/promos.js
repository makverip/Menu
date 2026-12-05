import { Redis } from '@upstash/redis';
import { redisCredentials } from '../lib/redis-env.js';
import {
  matchOfferToIngredient,
  selectGroceries,
  normalize as normalizeOfferName,
  isNonFoodLeaflet,
  parsePromoBannerText,
  resolvePromoPackSize,
} from '../lib/promo-mechanics.js';

const STORES = ['biedronka', 'lidl', 'kaufland', 'auchan', 'dino'];
const PROMOS_REDIS_KEY = 'spizarnia:promos_pl_v4';

/** Fields every v3 promo must carry, even ones scraped before the mechanic-aware parser existed. */
const V3_FIELD_DEFAULTS = {
  mechanicType: 'SINGLE_DISCOUNT',
  minBuyQty: 1,
  freeQty: 0,
  secondDiscountPercent: 0,
  promoBadgePl: '',
  promoBadgeUk: '',
  loyaltyCard: '',
  limitLabel: '',
};

function withV3Defaults(promo) {
  return {
    ...V3_FIELD_DEFAULTS,
    ...promo,
    mechanicType: promo?.mechanicType || 'SINGLE_DISCOUNT',
    minBuyQty: promo?.minBuyQty ?? 1,
    freeQty: promo?.freeQty ?? 0,
    secondDiscountPercent: promo?.secondDiscountPercent ?? 0,
    promoBadgePl: promo?.promoBadgePl || '',
    promoBadgeUk: promo?.promoBadgeUk || '',
    loyaltyCard: promo?.loyaltyCard || '',
    limitLabel: promo?.limitLabel || '',
  };
}

const RAW_DEFAULT_POLISH_PROMOS = [
  {
    id: 'pr_bied_chicken',
    storeId: 'biedronka',
    ingredientId: 'chicken_fillet',
    productTitlePl: 'Filet z piersi kurczaka Kraina Mięs 500 g',
    productTitleUk: 'Куряче філе Kraina Mięs 500 г',
    packQty: 500,
    packUnitCode: 'g',
    promoPrice: 9.99,
    regularPrice: 13.49,
    discountPercent: 26,
    validLabel: 'Z kartą Moja Biedronka',
    imageUrl: 'https://imgproxy.blix.pl/product_occurrence//173c5164-3081-4810-b48a-d2e3c316ca68.jpg',
  },
  {
    id: 'pr_bied_butter',
    storeId: 'biedronka',
    ingredientId: 'butter',
    productTitlePl: 'Masło Ekstra Polskie Mlekovita 200 g',
    productTitleUk: 'Масло Mlekovita 82% 200 г',
    packQty: 200,
    packUnitCode: 'g',
    promoPrice: 4.99,
    regularPrice: 7.49,
    discountPercent: 33,
    validLabel: 'Przy zakupie 2 szt.',
    imageUrl: 'https://imgproxy.blix.pl/product_occurrence//234dc2c1-9323-4eac-9b2a-0de19e7571f8.jpg',
    mechanicType: 'MULTI_BUY_PRICE',
    minBuyQty: 2,
    promoBadgePl: 'Przy zakupie 2 szt.',
    promoBadgeUk: 'При купівлі 2 шт',
  },
  {
    id: 'pr_bied_milk_2plus2',
    storeId: 'biedronka',
    ingredientId: 'milk',
    productTitlePl: 'Mleko UHT 3,2% Łaciate 1 l',
    productTitleUk: 'Молоко Łaciate 3,2% 1 л',
    packQty: 1000,
    packUnitCode: 'ml',
    promoPrice: 1.99,
    regularPrice: 3.99,
    discountPercent: 50,
    validLabel: 'Z kartą Moja Biedronka',
    imageUrl: 'https://www.themealdb.com/images/ingredients/Milk.png',
    mechanicType: 'BUY_X_GET_Y_FREE',
    minBuyQty: 4,
    freeQty: 2,
    promoBadgePl: '2+2 GRATIS',
    promoBadgeUk: '2+2 БЕЗКОШТОВНО',
    loyaltyCard: 'Moja Biedronka',
    limitLabel: 'Limit dzienny 6 szt.',
  },
  {
    id: 'pr_bied_parowki_drugi70',
    storeId: 'biedronka',
    ingredientId: 'sausage',
    productTitlePl: 'Parówki drobiowe Berlinki 300 g',
    productTitleUk: 'Сосиски Berlinki 300 г',
    packQty: 300,
    packUnitCode: 'g',
    promoPrice: 4.54,
    regularPrice: 6.99,
    discountPercent: 35,
    validLabel: 'Drugi -70%',
    imageUrl: 'https://www.themealdb.com/images/ingredients/Sausage.png',
    mechanicType: 'SECOND_PERCENT_OFF',
    minBuyQty: 2,
    secondDiscountPercent: 70,
    promoBadgePl: 'Drugi -70%',
    promoBadgeUk: 'Другий -70%',
    loyaltyCard: 'Moja Biedronka',
    limitLabel: 'Limit dzienny 3 szt.',
  },
  {
    id: 'pr_bied_banana',
    storeId: 'biedronka',
    ingredientId: 'banana',
    productTitlePl: 'Banany na wagę (~4 szt.)',
    productTitleUk: 'Банани (~4 шт)',
    packQty: 4,
    packUnitCode: 'pcs',
    promoPrice: 2.99,
    regularPrice: 6.99,
    discountPercent: 57,
    validLabel: 'Gazetka tygodnia',
    imageUrl: 'https://imgproxy.blix.pl/product_occurrence//229531e6-54cd-40d0-a2c9-2f6cbcd591a1.jpg',
  },
  {
    id: 'pr_lidl_chicken',
    storeId: 'lidl',
    ingredientId: 'chicken_fillet',
    productTitlePl: 'Rzeźnik Filet z piersi kurczaka XXL 500 g',
    productTitleUk: 'Філе куряче Rzeźnik 500 г',
    packQty: 500,
    packUnitCode: 'g',
    promoPrice: 9.79,
    regularPrice: 13.29,
    discountPercent: 26,
    validLabel: 'Lidl Plus',
    imageUrl: 'https://imgproxy.blix.pl/product_occurrence//173c5164-3081-4810-b48a-d2e3c316ca68.jpg',
  },
  {
    id: 'pr_lidl_mushrooms',
    storeId: 'lidl',
    ingredientId: 'mushrooms',
    productTitlePl: 'Pieczarki świeże polskie 500 g',
    productTitleUk: 'Печериці свіжі 500 г',
    packQty: 500,
    packUnitCode: 'g',
    promoPrice: 5.49,
    regularPrice: 7.69,
    discountPercent: 29,
    validLabel: 'Ryneczek Lidla',
    imageUrl: 'https://www.themealdb.com/images/ingredients/Mushrooms.png',
  },
  {
    id: 'pr_lidl_milk',
    storeId: 'lidl',
    ingredientId: 'milk',
    productTitlePl: 'Mleko UHT Pilos 3,2% 1 l',
    productTitleUk: 'Молоко Pilos 3,2% 1 л',
    packQty: 1000,
    packUnitCode: 'ml',
    promoPrice: 2.79,
    regularPrice: 3.69,
    discountPercent: 24,
    validLabel: 'Przy zakupie 3 szt.',
    imageUrl: 'https://www.themealdb.com/images/ingredients/Milk.png',
  },
  {
    id: 'pr_lidl_avocado',
    storeId: 'lidl',
    ingredientId: 'avocado',
    productTitlePl: 'Awokado Hass dojrzałe 1 szt.',
    productTitleUk: 'Авокадо Hass стигле 1 шт',
    packQty: 1,
    packUnitCode: 'pcs',
    promoPrice: 3.99,
    regularPrice: 5.99,
    discountPercent: 33,
    validLabel: 'Ryneczek Lidla',
    imageUrl: 'https://www.themealdb.com/images/ingredients/Avocado.png',
  },
  {
    id: 'pr_kauf_pasta',
    storeId: 'kaufland',
    ingredientId: 'pasta',
    productTitlePl: 'Makaron Barilla Spaghetti nr 5 500 g',
    productTitleUk: 'Спагеті Barilla 500 г',
    packQty: 500,
    packUnitCode: 'g',
    promoPrice: 4.99,
    regularPrice: 7.69,
    discountPercent: 35,
    validLabel: 'Kaufland Card',
    imageUrl: 'https://www.themealdb.com/images/ingredients/Spaghetti.png',
  },
  {
    id: 'pr_auch_buckwheat',
    storeId: 'auchan',
    ingredientId: 'buckwheat',
    productTitlePl: 'Kasza gryczana prażona Kupiec 400 g',
    productTitleUk: 'Гречка Kupiec 400 г',
    packQty: 400,
    packUnitCode: 'g',
    promoPrice: 4.29,
    regularPrice: 5.99,
    discountPercent: 28,
    validLabel: 'Skarbonka',
    imageUrl: 'https://www.themealdb.com/images/ingredients/Buckwheat.png',
  },
  {
    id: 'pr_auch_oil',
    storeId: 'auchan',
    ingredientId: 'oil',
    productTitlePl: 'Olej Kujawski rzepakowy 1 l',
    productTitleUk: 'Олія Kujawski 1 л',
    packQty: 1000,
    packUnitCode: 'ml',
    promoPrice: 6.99,
    regularPrice: 9.89,
    discountPercent: 29,
    validLabel: 'Hit cenowy',
    imageUrl: 'https://www.themealdb.com/images/ingredients/Olive%20Oil.png',
  },
  {
    id: 'pr_auch_rice',
    storeId: 'auchan',
    ingredientId: 'rice',
    productTitlePl: 'Ryż Basmati Sonko 400 g',
    productTitleUk: 'Рис Басматі Sonko 400 г',
    packQty: 400,
    packUnitCode: 'g',
    promoPrice: 5.19,
    regularPrice: 7.29,
    discountPercent: 29,
    validLabel: 'Skarbonka',
    imageUrl: 'https://www.themealdb.com/images/ingredients/Rice.png',
  },
  {
    id: 'pr_auch_yogurt',
    storeId: 'auchan',
    ingredientId: 'yogurt',
    productTitlePl: 'Jogurt Grecki Bakoma 400 g',
    productTitleUk: 'Грецький йогурт Bakoma 400 г',
    packQty: 400,
    packUnitCode: 'g',
    promoPrice: 4.19,
    regularPrice: 5.69,
    discountPercent: 26,
    validLabel: 'Gazetka tygodnia',
    imageUrl: 'https://www.themealdb.com/images/ingredients/Greek%20Yogurt.png',
  },
  {
    id: 'pr_dino_chicken',
    storeId: 'dino',
    ingredientId: 'chicken_fillet',
    productTitlePl: 'Pierś z kurczaka świeża Agro-Rydzyna 500 g',
    productTitleUk: 'Куряче філе свіже 500 г',
    packQty: 500,
    packUnitCode: 'g',
    promoPrice: 9.89,
    regularPrice: 12.99,
    discountPercent: 24,
    validLabel: 'Lada mięsna Dino',
    imageUrl: 'https://www.themealdb.com/images/ingredients/Chicken%20Breast.png',
  },
];

const DEFAULT_POLISH_PROMOS = RAW_DEFAULT_POLISH_PROMOS.map(withV3Defaults);

let memoryCache = { promos: null, fetchedAt: 0 };
const CACHE_TTL_MS = 2 * 60 * 60 * 1000;

function getRedisClient() {
  const url = redisCredentials()?.url;
  const token = redisCredentials()?.token;
  if (!url || !token) return null;
  return new Redis({ url, token });
}

function formatValidLabel(dateEndObj) {
  const raw = dateEndObj?.date;
  if (typeof raw === 'string' && raw.length >= 10) {
    const [, mm, dd] = raw.slice(0, 10).split('-');
    if (mm && dd) return `Do ${dd}.${mm}`;
  }
  return 'Gazetka tygodnia';
}

const MAX_LEAFLETS_PER_STORE = 8;
const MAX_PRICE_GROSZE = 6500;

/**
 * All grocery promotions currently in a store's Blix leaflets — not only ones that map to a known
 * recipe ingredient (unmapped groceries are kept with `ingredientId: ''`, like the Android app's
 * LiveCatalogSync), and not stopping early once a handful of matches are found. Multi-buy offers
 * that Blix lists with `price: null` / `price: 0` are kept too.
 */
export async function scrapeLiveBlixPromosForStore(storeId) {
  const headers = {
    'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36',
    Accept: 'text/html',
  };
  const storeRes = await fetch(`https://blix.pl/sklep/${storeId}/`, {
    headers,
    signal: AbortSignal.timeout(4500),
  });
  if (!storeRes.ok) return [];
  const storeHtml = await storeRes.text();

  // Extract leaflet links with surrounding context so we skip wine/toys/non-food catalogs
  const urlRegex = new RegExp(
    `(?:https://blix\\.pl)?(/sklep/${storeId}/gazetka/\\d+/)`,
    'gi'
  );
  const candidates = [];
  const seen = new Set();
  for (const m of storeHtml.matchAll(urlRegex)) {
    const url = `https://blix.pl${m[1]}`;
    if (seen.has(url)) continue;
    seen.add(url);
    const idx = m.index || 0;
    const ctx = storeHtml.slice(Math.max(0, idx - 120), Math.min(storeHtml.length, idx + 320));
    const isNonFood =
      /wina|wino|alkohol|przemys[łl]|zabawk|moda|ogrod|narz[ęe]dz|kwiat/i.test(ctx) || isNonFoodLeaflet(ctx);
    candidates.push({ url, score: isNonFood ? 1 : 0 });
  }
  candidates.sort((a, b) => a.score - b.score);

  // Several leaflets can be active for the same store at once (e.g. "Od czwartku", "Świąteczna
  // Lista Zakupów", "Od poniedziałku"), and the same product can appear in more than one with
  // different prices — including a multi-buy listing with price 0/null. Keep only the best priced
  // offer per name across all leaflets: a positive price always beats a 0/null one, and between
  // two positive prices the lower one wins.
  const byName = new Map();
  const leafletPages = await Promise.all(
    candidates.slice(0, 5).map(async (cand) => {
      try {
        const lRes = await fetch(cand.url, { headers, signal: AbortSignal.timeout(3500) });
        return lRes.ok ? await lRes.text() : null;
      } catch {
        return null;
      }
    })
  );
  for (const lHtml of leafletPages) {
    if (!lHtml) continue;
    const match = lHtml.match(/window\.offers\s*=\s*(\[[^\r\n]+\])/);
    if (!match) continue;
    const offers = JSON.parse(match[1]);

    const keep = selectGroceries(offers.map((o) => o?.name || ''));
    offers.forEach((o, i) => {
      if (!keep[i] || !o?.name) return;
      const priceGrosze = Number(o.price || 0);
      // Blix lists multi-buy deals (2+2 GRATIS, etc.) with price 0/null — still a real promotion.
      if (priceGrosze < 0 || priceGrosze > MAX_PRICE_GROSZE) return;

      const key = normalizeOfferName(o.name);
      const existing = byName.get(key);
      if (existing) {
        const isBetter =
          (priceGrosze > 0 && existing.priceGrosze <= 0) ||
          (priceGrosze > 0 && existing.priceGrosze > 0 && priceGrosze < existing.priceGrosze);
        if (!isBetter) return;
      }
      byName.set(key, { offer: o, priceGrosze });
    });
  }

  const collected = [];
  for (const { offer: o, priceGrosze } of byName.values()) {
    const matcher = matchOfferToIngredient(o.name);
    const promoPrice = Math.round(priceGrosze) / 100;
    let discountPercent = Number(o.percentDiscount || 0);
    let regularPrice = promoPrice;
    if (promoPrice > 0) {
      if (discountPercent > 0 && discountPercent < 80) {
        regularPrice = Math.round((promoPrice / (1 - discountPercent / 100)) * 100) / 100;
      } else if (matcher && promoPrice < matcher.refPrice * 0.92) {
        regularPrice = matcher.refPrice;
        discountPercent = Math.round(((regularPrice - promoPrice) / regularPrice) * 100);
      } else {
        regularPrice = Math.round(promoPrice * 1.22 * 100) / 100;
        discountPercent = 18;
      }
      discountPercent = Math.max(0, Math.min(90, discountPercent));
    }

    const mechanics = parsePromoBannerText(o.name, priceGrosze, discountPercent);
    const brandSuffix = o.brandName && !o.name.toLowerCase().includes(o.brandName.toLowerCase())
      ? ` ${o.brandName}`
      : '';
    const pack = resolvePromoPackSize(o.name, matcher, promoPrice);

    collected.push(withV3Defaults({
      id: `live_${storeId}_${matcher?.id || 'grocery'}_${o.leafletId || 0}_${collected.length}`,
      storeId,
      ingredientId: matcher?.id || '',
      productTitlePl: `${o.name}${brandSuffix}`.trim().slice(0, 80),
      productTitleUk: matcher ? `${matcher.nameUk} · ${o.name}`.slice(0, 64) : `${o.name}${brandSuffix}`.trim().slice(0, 80),
      packQty: pack.qty,
      packUnitCode: pack.unitCode,
      promoPrice,
      regularPrice,
      discountPercent,
      validLabel: formatValidLabel(o.dateEnd),
      imageUrl: o.image || '',
      mechanicType: mechanics.mechanicType,
      minBuyQty: mechanics.minBuyQty,
      freeQty: mechanics.freeQty,
      secondDiscountPercent: mechanics.secondDiscountPercent,
      promoBadgePl: mechanics.promoBadgePl,
      promoBadgeUk: mechanics.promoBadgeUk,
      loyaltyCard: mechanics.loyaltyCard,
      limitLabel: mechanics.limitLabel,
    }));
  }

  return collected;
}

async function getHybridPolishPromos(liveEnabled = true) {
  if (memoryCache.promos && Date.now() - memoryCache.fetchedAt < CACHE_TTL_MS) {
    return memoryCache.promos;
  }

  if (!liveEnabled || process.env.NODE_ENV === 'test') {
    return DEFAULT_POLISH_PROMOS;
  }

  try {
    const perStoreResults = await Promise.all(
      STORES.map(async (storeId) => {
        try {
          const live = await scrapeLiveBlixPromosForStore(storeId);
          if (live.length > 0) return live;
          return DEFAULT_POLISH_PROMOS.filter((p) => p.storeId === storeId);
        } catch {
          return DEFAULT_POLISH_PROMOS.filter((p) => p.storeId === storeId);
        }
      })
    );
    const merged = perStoreResults.flat();
    if (merged.length > 0) {
      memoryCache = { promos: merged, fetchedAt: Date.now() };
      return merged;
    }
  } catch {
    // Fallback cleanly
  }
  return DEFAULT_POLISH_PROMOS;
}

export default async function handler(req, res) {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET, PUT, OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type, Authorization');

  if (req.method === 'OPTIONS') {
    return res.status(200).end();
  }

  const redis = getRedisClient();
  const storeFilter = req.query?.store ? String(req.query.store).toLowerCase() : null;
  const forceLive = req.query?.live !== '0' && !process.env.NODE_TEST_CONTEXT;

  try {
    if (req.method === 'GET') {
      let promos = null;
      if (redis && req.query?.refresh !== '1') {
        const raw = await redis.get(PROMOS_REDIS_KEY);
        if (raw) {
          const parsed = typeof raw === 'string' ? JSON.parse(raw) : raw;
          if (Array.isArray(parsed) && parsed.length > 0) {
            promos = parsed.map(withV3Defaults);
          }
        }
      }

      if (!promos) {
        promos = await getHybridPolishPromos(forceLive);
        if (redis && promos.length > 0) {
          await redis.set(PROMOS_REDIS_KEY, JSON.stringify(promos), { ex: 7200 });
        }
      }

      if (storeFilter) {
        promos = promos.filter((p) => p.storeId === storeFilter);
      }

      return res.status(200).json({
        version: 3,
        country: 'PL',
        currency: 'PLN',
        source: forceLive ? 'blix-live+hybrid' : 'curated',
        updatedAt: new Date().toISOString(),
        promos,
      });
    }

    if (req.method === 'PUT') {
      const adminToken = process.env.PROMO_ADMIN_TOKEN;
      const authHeader = req.headers.authorization || '';
      if (!adminToken || authHeader !== `Bearer ${adminToken}`) {
        return res.status(401).json({ error: 'Unauthorized' });
      }
      if (!redis) {
        return res.status(503).json({ error: 'Redis is not configured' });
      }
      const { promos } = req.body || {};
      if (!Array.isArray(promos)) {
        return res.status(400).json({ error: 'Expected promos array' });
      }
      const enriched = promos.map(withV3Defaults);
      await redis.set(PROMOS_REDIS_KEY, JSON.stringify(enriched));
      return res.status(200).json({ success: true, count: enriched.length });
    }

    return res.status(405).json({ error: 'Method not allowed' });
  } catch (err) {
    console.error('Promos API error:', err);
    return res.status(500).json({ error: 'Server error' });
  }
}

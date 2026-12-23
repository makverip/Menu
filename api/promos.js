import { Redis } from '@upstash/redis';
import { redisCredentials } from '../lib/redis-env.js';
import { isAdmin } from './_lib/security.js';
import { applyLeafletReadings, sanitizeLeafletReading } from '../lib/leaflet-box.js';
import {
  canonicalPhotoForIngredient,
  deduplicateUmbrellaPromos,
  leafletBoxKey,
  isPromoExpired,
  matchOfferToIngredient,
  selectGroceries,
  normalize as normalizeOfferName,
  isNonFoodLeaflet,
  parsePromoBannerText,
  resolveLeafletPricing,
  resolvePromoPackSize,
  withProvenDiscount,
} from '../lib/promo-mechanics.js';

const STORES = ['biedronka', 'lidl', 'kaufland', 'auchan', 'dino'];
// v5: discounts carry their source (see resolveLeafletPricing); v4 copies held made-up ones.
const PROMOS_REDIS_KEY = 'spizarnia:promos_pl_v5';
/**
 * What the promos-enrich workflow read off the leaflet cutouts (lib/leaflet-box.js), keyed by
 * cutout uuid. Kept apart from the feed so the feed stays fresh from Blix whether or not the
 * workflow runs; readings expire with the leaflets they were read from.
 */
const READINGS_REDIS_KEY = 'spizarnia:leaflet_readings_v1';
const READINGS_TTL_SECONDS = 14 * 24 * 60 * 60;
const MAX_READINGS = 20_000;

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
  /** 'leaflet' | 'mechanic' | '' — where `discountPercent` comes from; see resolveLeafletPricing. */
  discountSource: '',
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

/**
 * The 22 real deals of Auchan's December 2026 national leaflet (`2617_INTERNET.pdf`, "Do 09.12"),
 * transcribed from its pages. Written as a compact table because every row shares the same store,
 * label style and canonical studio photo lookup.
 *
 * `[idSuffix, ingredientId, titlePl, titleUk, packQty, packUnitCode, promoPrice, regularPrice,
 *   discountPercent, extras?]`
 */
const AUCHAN_DECEMBER_2026_ROWS = [
  ['cream', 'cream_30', 'Śmietana 30% Mlekovita lub 36% Piątnica 200 g', 'Вершки 30% Mlekovita / 36% Piątnica 200 г', 200, 'g', 3.13, 4.48, 30,
    { mechanicType: 'SECOND_PERCENT_OFF', minBuyQty: 2, secondDiscountPercent: 60, promoBadgePl: 'Drugi -60%', promoBadgeUk: 'Другий -60%' }],
  ['ribs', 'pork_ribs', 'Żeberka wieprzowe paski 1 kg', 'Свинячі реберця смужки 1 кг', 1000, 'g', 17.89, 23.98, 25],
  ['avocado', 'avocado', 'Awokado w siatce 700 g', 'Авокадо в сітці 700 г', 700, 'g', 9.79, 12.99, 24],
  ['apples', 'apples', 'Jabłka Red Prince polskie 1 kg', 'Яблука Red Prince польські 1 кг', 1000, 'g', 2.95, 5.75, 48],
  ['tomatoes', 'tomatoes', 'Pomidory podłużne Roma 500 g', 'Помідори Roma 500 г', 500, 'g', 4.99, 7.98, 37,
    { mechanicType: 'MULTI_BUY_PRICE', minBuyQty: 2, promoBadgePl: 'Przy zakupie 2 opak.', promoBadgeUk: 'При купівлі 2 упак.' }],
  ['pomelo', 'pomelo_fruit', 'Pomelo białe 1 kg', 'Помело біле 1 кг', 1000, 'g', 5.49, 7.99, 31],
  ['lettuce', 'lettuce', 'Sałata rzymska mini 2 szt.', 'Салат романо міні 2 шт', 2, 'pcs', 3.95, 5.98, 33],
  ['saladmix', 'salad_mix', 'Mix sałat z rukolą lub roszponką Auchan 140 g', 'Мікс салатів з рукколою Auchan 140 г', 140, 'g', 3.99, 5.29, 25],
  ['beetroot', 'beetroot', 'Buraki gotowane Auchan 500 g', 'Буряк варений Auchan 500 г', 500, 'g', 3.49, 4.19, 16],
  ['sauerkraut', 'sauerkraut', 'Bio kapusta kiszona Sątyrz 450 g', 'Біо капуста квашена Sątyrz 450 г', 450, 'g', 7.99, 9.99, 20,
    { validLabel: 'Skarbonka', loyaltyCard: 'Skarbonka' }],
  ['pickles', 'pickles', 'Ogórki kiszone Stefanek 600 g', 'Огірки квашені Stefanek 600 г', 600, 'g', 3.74, 4.99, 25,
    { mechanicType: 'SECOND_PERCENT_OFF', minBuyQty: 2, secondDiscountPercent: 50, promoBadgePl: 'Drugi -50%', promoBadgeUk: 'Другий -50%' }],
  ['juice', 'juice', 'Wszystkie soki tłoczone Cymes 1 l', 'Усі соки прямого віджиму Cymes 1 л', 1000, 'ml', 4.49, 5.99, 25,
    { mechanicType: 'SECOND_PERCENT_OFF', minBuyQty: 2, secondDiscountPercent: 50, promoBadgePl: 'Drugi -50%', promoBadgeUk: 'Другий -50%' }],
  ['salmonfresh', 'fresh_salmon', 'Polędwica z łososia świeża 100 g', 'Філе лосося свіже 100 г', 100, 'g', 9.99, 11.99, 16],
  ['salmonsmoked', 'smoked_salmon', 'Łosoś porcja wędzona na gorąco Auchan 100 g', 'Лосось гарячого копчення Auchan 100 г', 100, 'g', 13.99, 16.49, 15],
  ['herring', 'herring_fish', 'Filety śledziowe litewskie Dese 700 g', 'Філе оселедця литовське Dese 700 г', 700, 'g', 19.99, 24.99, 20],
  ['shrimp', 'shrimp_seafood', 'Krewetki parzone średnie 100 g', 'Креветки варені середні 100 г', 100, 'g', 4.99, 6.59, 24],
  ['poppy', 'poppy_seeds', 'Mak niebieski mielony Auchan 500 g', 'Мак синій мелений Auchan 500 г', 500, 'g', 11.99, 13.49, 11],
  ['almonds', 'almonds', 'Migdały w płatkach lub mąka migdałowa Auchan 125 g', 'Мигдаль пластівцями Auchan 125 г', 125, 'g', 7.99, 8.99, 11],
  ['apricots', 'dried_apricots', 'Morele suszone bez pestek Auchan 250 g', 'Абрикоси сушені без кісточок Auchan 250 г', 250, 'g', 15.99, 17.99, 11],
  ['toiletpaper', 'toilet_paper', 'Papier toaletowy rumiankowy 3-warstwowy Auchan 10 rolek', 'Туалетний папір 3-шаровий Auchan 10 рулонів', 10, 'pcs', 11.99, 13.98, 14],
  ['papertowels', 'paper_towels', 'Ręcznik kuchenny Regina 2 rolki', 'Рушник кухонний Regina 2 рулони', 2, 'pcs', 4.89, 6.49, 25],
  ['laundry', 'laundry_capsules', 'Kapsułki lub płyn do prania Ariel 50 szt.', 'Капсули або гель для прання Ariel 50 шт', 50, 'pcs', 59.98, 99.98, 40,
    { validLabel: 'Skarbonka', loyaltyCard: 'Skarbonka' }],
];

const AUCHAN_DECEMBER_2026_DEALS = AUCHAN_DECEMBER_2026_ROWS.map(
  ([idSuffix, ingredientId, productTitlePl, productTitleUk, packQty, packUnitCode, promoPrice, regularPrice, discountPercent, extras = {}]) => ({
    id: `pr_auch_${idSuffix}`,
    storeId: 'auchan',
    ingredientId,
    productTitlePl,
    productTitleUk,
    packQty,
    packUnitCode,
    promoPrice,
    regularPrice,
    discountPercent,
    // Transcribed from the PDF with its own "poza promocją" prices.
    discountSource: 'leaflet',
    validLabel: 'Do 09.12',
    imageUrl: canonicalPhotoForIngredient(ingredientId),
    ...extras,
  })
);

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
  // Auchan's national hypermarket leaflet 2617_INTERNET.pdf (valid to 09.12.2026), read straight
  // off the pages: Blix serves `window.offers = []` for every Auchan leaflet, so without these the
  // store had nothing but four stale pantry items to show.
  ...AUCHAN_DECEMBER_2026_DEALS,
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

/** "2026-12-09 01:13:47" in Warsaw: the same shape as Blix's `dateEnd.date`, so they compare as text. */
function warsawNowStamp(now = new Date()) {
  return new Intl.DateTimeFormat('sv-SE', {
    timeZone: 'Europe/Warsaw',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hourCycle: 'h23',
  }).format(now);
}

/** Whether a Blix offer's own end date (`dateEnd.date`, Warsaw time) has already passed. */
function offerHasEnded(offer, nowStamp) {
  const raw = offer?.dateEnd?.date;
  return typeof raw === 'string' && raw.length >= 19 && raw.slice(0, 19) < nowStamp;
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
  // Blix's store page still links leaflets that ended days ago; their offers must not be served
  // (nor win the cheapest-copy contest below against the current leaflet's copy).
  const nowStamp = warsawNowStamp();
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
      if (offerHasEnded(o, nowStamp)) return;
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
    // Blix gives a price and nothing else: no regular price and, so far, no percentage. A discount
    // is shown only when there is one to show — see resolveLeafletPricing.
    const mechanics = parsePromoBannerText(o.name, priceGrosze, Number(o.percentDiscount || 0));
    const pricing = resolveLeafletPricing({
      priceGrosze,
      blixPercent: Number(o.percentDiscount || 0),
      mechanics,
    });
    const { promoPrice, regularPrice, discountPercent, discountSource } = pricing;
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
      discountSource,
      validLabel: formatValidLabel(o.dateEnd),
      imageUrl: o.image || '',
      leafletBox: leafletBoxKey(o),
      mechanicType: mechanics.mechanicType,
      minBuyQty: mechanics.minBuyQty,
      freeQty: mechanics.freeQty,
      secondDiscountPercent: mechanics.secondDiscountPercent,
      promoBadgePl: mechanics.promoBadgePl || pricing.promoBadgePl,
      promoBadgeUk: mechanics.promoBadgeUk || pricing.promoBadgeUk,
      loyaltyCard: mechanics.loyaltyCard,
      limitLabel: mechanics.limitLabel,
    }));
  }

  // Blix indexes every flavour printed inside one multi-flavour promo box as its own offer, so
  // "WSZYSTKIE OLEJE WYBORNY — DRUGI ZA 1 ZŁ" arrives here as four identical-looking rows. They are
  // all kept: the handler folds them for clients that cannot list what a box contains.
  return collected;
}

async function getHybridPolishPromos(liveEnabled = true) {
  if (memoryCache.promos && Date.now() - memoryCache.fetchedAt < CACHE_TTL_MS) {
    return memoryCache.promos;
  }

  if (!liveEnabled || process.env.NODE_ENV === 'test') {
    return DEFAULT_POLISH_PROMOS;
  }

  // A store Blix could not be read for contributes nothing: the curated set is sample data with
  // made-up prices, and served as the live feed it would pass for this week's leaflet (the app
  // takes any feed of 30+ promos at face value). With too little here, the app reads Blix itself.
  try {
    const perStoreResults = await Promise.all(
      STORES.map(async (storeId) => {
        try {
          return await scrapeLiveBlixPromosForStore(storeId);
        } catch {
          return [];
        }
      })
    );
    const merged = perStoreResults.flat();
    if (merged.length > 0) {
      memoryCache = { promos: merged, fetchedAt: Date.now() };
      return merged;
    }
  } catch {
    // Nothing live to serve.
  }
  return [];
}

async function loadReadings(redis) {
  try {
    const raw = await redis.get(READINGS_REDIS_KEY);
    if (!raw) return null;
    return typeof raw === 'string' ? JSON.parse(raw) : raw;
  } catch (err) {
    console.error('Leaflet readings unreadable:', err.message || err);
    return null;
  }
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

      // Also applied to promos served straight from Redis: those were cached before this existed.
      // Ended deals go first, so a stale copy can never be picked to stand for a current group.
      // A discount nobody can vouch for (an older cache, a push from an older enricher) is dropped;
      // then the leaflet boxes add the ones they print.
      const readings = redis ? await loadReadings(redis) : null;
      promos = applyLeafletReadings(promos.map(withProvenDiscount), readings).filter((p) => !isPromoExpired(p));
      // boxes=1: every product with the leaflet box it is printed in, for an app that groups them itself.
      if (req.query?.boxes !== '1') promos = deduplicateUmbrellaPromos(promos);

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
      // PROMO_ADMIN_TOKEN when set, else the moderation ADMIN_TOKEN both GitHub and Vercel already hold.
      const promoToken = process.env.PROMO_ADMIN_TOKEN;
      const authHeader = req.headers.authorization || '';
      const authorized = (!!promoToken && authHeader === `Bearer ${promoToken}`) || isAdmin(req);
      if (!authorized) {
        return res.status(401).json({ error: 'Unauthorized' });
      }
      if (!redis) {
        return res.status(503).json({ error: 'Redis is not configured' });
      }
      const { promos, readings } = req.body || {};
      if (readings && typeof readings === 'object' && !Array.isArray(readings)) {
        const kept = {};
        for (const [id, raw] of Object.entries(readings).slice(0, MAX_READINGS)) {
          const reading = /^[0-9a-f-]{36}$/.test(id) ? sanitizeLeafletReading(raw) : null;
          if (reading) kept[id] = reading;
        }
        await redis.set(READINGS_REDIS_KEY, JSON.stringify(kept), { ex: READINGS_TTL_SECONDS });
        return res.status(200).json({ success: true, readings: Object.keys(kept).length });
      }
      if (!Array.isArray(promos)) {
        return res.status(400).json({ error: 'Expected promos array or readings object' });
      }
      // A whole feed replaces the live one for a while, never for good: the leaflets move on.
      const enriched = promos.map(withV3Defaults);
      await redis.set(PROMOS_REDIS_KEY, JSON.stringify(enriched), { ex: 6 * 60 * 60 });
      return res.status(200).json({ success: true, count: enriched.length });
    }

    return res.status(405).json({ error: 'Method not allowed' });
  } catch (err) {
    console.error('Promos API error:', err);
    return res.status(500).json({ error: 'Server error' });
  }
}

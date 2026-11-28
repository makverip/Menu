import { Redis } from '@upstash/redis';
import { redisCredentials } from '../lib/redis-env.js';

const STORES = ['biedronka', 'lidl', 'kaufland', 'auchan', 'dino'];

const INGREDIENT_MATCHERS = [
  { id: 'chicken_fillet', packQty: 500, unit: 'g', refPrice: 13.49, nameUk: 'Куряче філе', include: [/filet z piersi/i, /pier[śs] z kurczaka/i, /mi[ęe]so z piersi kurczaka/i], exclude: [/karm/i, /pies/i, /kot/i, /zupk/i] },
  { id: 'minced_meat', packQty: 500, unit: 'g', refPrice: 12.49, nameUk: 'Фарш м\'ясний', include: [/mi[ęe]so mielone/i, /mielon[ae] z [łl]opatki/i, /mielon[ae] wieprzow/i], exclude: [/karm/i] },
  { id: 'pork_loin', packQty: 500, unit: 'g', refPrice: 14.99, nameUk: 'Свинина свіжа', include: [/schab wieprzow/i, /[łl]opatka wieprzow/i, /kark[óo]wka wieprzow/i], exclude: [/karm/i] },
  { id: 'bacon_ham', packQty: 200, unit: 'g', refPrice: 8.99, nameUk: 'Шинка / Бекон', include: [/boczek/i, /szynka/i, /pol[ęe]dwica sopocka/i], exclude: [/karm/i, /chips/i] },
  { id: 'sausage', packQty: 400, unit: 'g', refPrice: 11.99, nameUk: 'Ковбаски / Сосиски', include: [/kie[łl]basa/i, /par[óo]wki/i, /kabanos/i], exclude: [/karm/i] },
  { id: 'butter', packQty: 200, unit: 'g', refPrice: 7.49, nameUk: 'Масло вершкове 82%', include: [/\bmas[łl]o\b/i], exclude: [/orzechow/i, /migda[łl]/i, /cia[łl]a/i, /kosmet/i, /maselnicz/i] },
  { id: 'milk', packQty: 1000, unit: 'ml', refPrice: 3.99, nameUk: 'Молоко свіже 1 л', include: [/\bmleko\b/i], exclude: [/kokosow/i, /zag[ęe]szcz/i, /proszk/i, /modyfikow/i, /czekolad/i, /do cia[łl]a/i, /czyszcz/i] },
  { id: 'eggs', packQty: 10, unit: 'pcs', refPrice: 10.49, nameUk: 'Яйця курячі 10 шт', include: [/\bjaja\b/i, /\bjajka\b/i], exclude: [/czekolad/i, /kinder/i, /niespodzian/i, /majonez/i, /makaron/i] },
  { id: 'twarog', packQty: 250, unit: 'g', refPrice: 5.49, nameUk: 'Сир кисломолочний', include: [/twar[óo]g/i, /ser bia[łl]y/i, /serek wiejski/i], exclude: [/sernik/i] },
  { id: 'hard_cheese', packQty: 300, unit: 'g', refPrice: 11.99, nameUk: 'Сир твердий', include: [/ser gouda/i, /ser edamski/i, /ser morski/i, /ser kr[óo]lewski/i, /ser [żz][óo][łl]ty/i, /ser w plastrach/i], exclude: [/topion/i, /ple[śs]niow/i] },
  { id: 'mozzarella', packQty: 125, unit: 'g', refPrice: 4.99, nameUk: 'Моцарела', include: [/mozzarella/i], exclude: [/pizza/i] },
  { id: 'sour_cream', packQty: 330, unit: 'g', refPrice: 5.99, nameUk: 'Сметана', include: [/[śs]mietana\s*1[28]%/i, /[śs]mietana/i], exclude: [/lod/i, /chips/i, /sos/i] },
  { id: 'yogurt', packQty: 400, unit: 'g', refPrice: 5.49, nameUk: 'Йогурт натуральний', include: [/jogurt naturalny/i, /jogurt grecki/i, /skyr/i], exclude: [/pitny/i] },
  { id: 'potatoes', packQty: 1500, unit: 'g', refPrice: 6.49, nameUk: 'Картопля', include: [/\bziemniaki\b/i], exclude: [/chips/i, /frytk/i, /puree/i] },
  { id: 'tomatoes', packQty: 4, unit: 'pcs', refPrice: 8.99, nameUk: 'Помідори свіжі', include: [/\bpomidory\b/i, /\bpomidor\b/i], exclude: [/passata/i, /koncentrat/i, /ketchup/i, /sos/i, /zupa/i, /pusz/i, /suszon/i] },
  { id: 'cucumber', packQty: 3, unit: 'pcs', refPrice: 6.49, nameUk: 'Огірки свіжі', include: [/\bog[óo]rki\b/i, /\bog[óo]rek\b/i], exclude: [/kiszon/i, /konserwow/i, /korniszon/i] },
  { id: 'mushrooms', packQty: 500, unit: 'g', refPrice: 7.49, nameUk: 'Печериці свіжі', include: [/\bpieczarki\b/i], exclude: [/marynowan/i, /sos/i, /zupa/i] },
  { id: 'onion', packQty: 4, unit: 'pcs', refPrice: 4.49, nameUk: 'Цибуля', include: [/\bcebula\b/i], exclude: [/chips/i, /pra[żz]on/i] },
  { id: 'carrot', packQty: 4, unit: 'pcs', refPrice: 4.29, nameUk: 'Морква', include: [/\bmarchew/i], exclude: [/sok/i, /nektar/i] },
  { id: 'cabbage', packQty: 800, unit: 'g', refPrice: 5.49, nameUk: 'Капуста свіжа', include: [/\bkapusta\b/i], exclude: [/kiszon/i] },
  { id: 'avocado', packQty: 1, unit: 'pcs', refPrice: 5.99, nameUk: 'Авокадо', include: [/\bawokado\b/i], exclude: [/olej/i, /krem/i] },
  { id: 'banana', packQty: 4, unit: 'pcs', refPrice: 6.99, nameUk: 'Банани', include: [/\bbanany\b/i, /\bbanan\b/i], exclude: [/sok/i, /nektar/i, /mus/i, /chips/i] },
  { id: 'apples', packQty: 5, unit: 'pcs', refPrice: 4.99, nameUk: 'Яблука польські', include: [/\bjab[łl]ka\b/i], exclude: [/sok/i, /ocet/i, /mus/i] },
  { id: 'berries', packQty: 250, unit: 'g', refPrice: 11.99, nameUk: 'Лохина / Полуниця', include: [/bor[óo]wk/i, /truskawk/i, /malin/i], exclude: [/d[żz]em/i, /sok/i, /jogurt/i, /herbat/i, /[żz]elk/i, /cukierk/i, /galaretk/i, /kisiel/i, /syrop/i] },
  { id: 'pasta', packQty: 500, unit: 'g', refPrice: 6.49, nameUk: 'Макарони / Паста', include: [/\bmakaron\b/i, /\bspaghetti\b/i], exclude: [/makaronik/i, /zupk/i] },
  { id: 'rice', packQty: 400, unit: 'g', refPrice: 6.29, nameUk: 'Рис', include: [/\bry[żz]\b/i], exclude: [/wafle/i, /nap[óo]j/i, /mleko/i] },
  { id: 'buckwheat', packQty: 400, unit: 'g', refPrice: 5.99, nameUk: 'Гречка', include: [/kasza gryczana/i], exclude: [] },
  { id: 'oatmeal', packQty: 500, unit: 'g', refPrice: 4.99, nameUk: 'Вівсяні пластівці', include: [/p[łl]atki owsiane/i], exclude: [/ciastk/i, /baton/i] },
  { id: 'flour', packQty: 1000, unit: 'g', refPrice: 3.99, nameUk: 'Борошно пшеничне', include: [/\bm[ąa]ka\b/i], exclude: [] },
  { id: 'pierogi_frozen', packQty: 400, unit: 'g', refPrice: 8.99, nameUk: 'Вареники / Pierogi', include: [/\bpierogi\b/i], exclude: [] },
  { id: 'oil', packQty: 1000, unit: 'ml', refPrice: 9.89, nameUk: 'Олія ріпакова / соняшникова', include: [/olej rzepakow/i, /olej s[łl]onecznikow/i, /olej kujawski/i], exclude: [/silnik/i] },
  { id: 'tomato_passata', packQty: 500, unit: 'g', refPrice: 6.29, nameUk: 'Томатна пасата', include: [/passata/i, /przecier pomidorow/i, /koncentrat pomidorow/i], exclude: [] },
  { id: 'coffee', packQty: 250, unit: 'g', refPrice: 19.99, nameUk: 'Кава мелена / зернова', include: [/kawa mielona/i, /kawa ziarnista/i], exclude: [/rozpuszczaln/i, /nap[óo]j/i] },
];

const DEFAULT_POLISH_PROMOS = [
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

let memoryCache = { promos: null, fetchedAt: 0 };
const CACHE_TTL_MS = 2 * 60 * 60 * 1000;

function getRedisClient() {
  const url = redisCredentials()?.url;
  const token = redisCredentials()?.token;
  if (!url || !token) return null;
  return new Redis({ url, token });
}

function matchOfferToIngredient(offerName) {
  if (!offerName) return null;
  for (const m of INGREDIENT_MATCHERS) {
    if (m.exclude.some((rx) => rx.test(offerName))) continue;
    if (m.include.some((rx) => rx.test(offerName))) return m;
  }
  return null;
}

function formatValidLabel(dateEndObj) {
  const raw = dateEndObj?.date;
  if (typeof raw === 'string' && raw.length >= 10) {
    const [, mm, dd] = raw.slice(0, 10).split('-');
    if (mm && dd) return `Do ${dd}.${mm}`;
  }
  return 'Gazetka tygodnia';
}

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

  // Extract leaflet links with surrounding context so we skip wine/non-food catalogs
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
    const ctx = storeHtml.slice(Math.max(0, idx - 120), Math.min(storeHtml.length, idx + 320)).toLowerCase();
    const isNonFood = /wina|wino|alkohol|przemys[łl]|zabawk|moda|ogrod|narz[ęe]dz|kwiat/i.test(ctx);
    candidates.push({ url, score: isNonFood ? 1 : 0 });
  }
  candidates.sort((a, b) => a.score - b.score);

  const collected = new Map();
  for (const cand of candidates.slice(0, 5)) {
    const lRes = await fetch(cand.url, { headers, signal: AbortSignal.timeout(4500) });
    if (!lRes.ok) continue;
    const lHtml = await lRes.text();
    const match = lHtml.match(/window\.offers\s*=\s*(\[[^\r\n]+\])/);
    if (!match) continue;
    const offers = JSON.parse(match[1]);

    for (const o of offers) {
      const priceGrosze = Number(o?.price || 0);
      if (priceGrosze <= 50 || priceGrosze > 6500) continue;
      const matcher = matchOfferToIngredient(o.name);
      if (!matcher) continue;

      const promoPrice = Math.round(priceGrosze) / 100;
      let discountPercent = Number(o.percentDiscount || 0);
      let regularPrice = promoPrice;
      if (discountPercent > 0 && discountPercent < 80) {
        regularPrice = Math.round((promoPrice / (1 - discountPercent / 100)) * 100) / 100;
      } else if (promoPrice < matcher.refPrice * 0.92) {
        regularPrice = matcher.refPrice;
        discountPercent = Math.round(((regularPrice - promoPrice) / regularPrice) * 100);
      } else {
        regularPrice = Math.round(promoPrice * 1.22 * 100) / 100;
        discountPercent = 18;
      }

      const existing = collected.get(matcher.id);
      if (!existing || promoPrice < existing.promoPrice) {
        const brandSuffix = o.brandName && !o.name.toLowerCase().includes(o.brandName.toLowerCase())
          ? ` ${o.brandName}`
          : '';
        collected.set(matcher.id, {
          id: `live_${storeId}_${matcher.id}_${o.leafletId || 0}`,
          storeId,
          ingredientId: matcher.id,
          productTitlePl: `${o.name}${brandSuffix}`.trim(),
          productTitleUk: `${matcher.nameUk} · ${o.name}`.slice(0, 64),
          packQty: matcher.packQty,
          packUnitCode: matcher.unit,
          promoPrice,
          regularPrice,
          discountPercent: Math.max(10, Math.min(70, discountPercent)),
          validLabel: formatValidLabel(o.dateEnd),
          imageUrl: o.image || '',
        });
      }
    }
    if (collected.size >= 10) break;
  }

  return [...collected.values()];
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
          const fallbacks = DEFAULT_POLISH_PROMOS.filter((p) => p.storeId === storeId);
          if (live.length >= 4) return live;
          const liveIds = new Set(live.map((x) => x.ingredientId));
          return [...live, ...fallbacks.filter((f) => !liveIds.has(f.ingredientId))];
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
        const raw = await redis.get('spizarnia:promos_pl_v2');
        if (raw) {
          const parsed = typeof raw === 'string' ? JSON.parse(raw) : raw;
          if (Array.isArray(parsed) && parsed.length > 0) {
            promos = parsed;
          }
        }
      }

      if (!promos) {
        promos = await getHybridPolishPromos(forceLive);
        if (redis && promos.length > 0) {
          await redis.set('spizarnia:promos_pl_v2', JSON.stringify(promos), { ex: 7200 });
        }
      }

      if (storeFilter) {
        promos = promos.filter((p) => p.storeId === storeFilter);
      }

      return res.status(200).json({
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
      await redis.set('spizarnia:promos_pl_v2', JSON.stringify(promos));
      return res.status(200).json({ success: true, count: promos.length });
    }

    return res.status(405).json({ error: 'Method not allowed' });
  } catch (err) {
    console.error('Promos API error:', err);
    return res.status(500).json({ error: 'Server error' });
  }
}

/**
 * Reads Dino's current in-store leaflet off marketdino.pl itself.
 *
 * The leaflet list page says which products each leaflet page advertises (its "hotspots"); the small
 * payload of each product page says what the printed tag says: the price, the price before, the lowest
 * price of 30 days and the "przy zakupie 3 sztuk" condition. A product's picture is passed on as the
 * address Dino serves it at, and is never fetched here.
 *
 * A wrong price is worse than a gap, so whatever does not add up is left out and counted in `log`.
 *
 * What the data does not carry, and so cannot be read here: a date a page prints for one product only
 * ("dostępne od 28.12"). The back cover, which prints a term of its own, is left out whole.
 */
import { fetchText } from './http.js';
import { agreesWithUnitPrice, cleanOffer, packFromText, round2 } from './offer.js';

const SITE = 'https://marketdino.pl';
export const DINO_LIST_URL = `${SITE}/gazetki/lista/standard`;
/** Leaflets starting within this many days are read too. */
const UPCOMING_DAYS = 7;
/** A leaflet longer than this ends in a back cover; see `advertised`. */
const BACK_COVER_FROM_PAGES = 8;

// ---------------------------------------------------------------------------------------------------
// Nuxt's "devalue" data: one flat array, in which a number inside an object or array is the index of
// the value meant, so that a value used twice is written once.

const WRAPPERS = new Set(['Ref', 'Reactive', 'ShallowReactive', 'ShallowRef', 'EmptyRef', 'EmptyShallowRef']);

/** The value a devalue array stands for. Cycles come out as cycles, nothing is evaluated. */
export function decodeDevalue(flat) {
  if (!Array.isArray(flat)) throw new Error('not a devalue array');
  const done = new Map();
  const at = (index) => {
    // Negative numbers are undefined, holes, NaN, the infinities and -0: none of them is a price.
    if (!Number.isInteger(index) || index < 0 || index >= flat.length) return null;
    if (done.has(index)) return done.get(index);
    const value = flat[index];
    if (Array.isArray(value)) return list(index, value);
    if (value && typeof value === 'object') {
      const out = {};
      done.set(index, out);
      for (const [key, ref] of Object.entries(value)) {
        if (key !== '__proto__') out[key] = at(ref);
      }
      return out;
    }
    return value;
  };
  const list = (index, value) => {
    // A real array holds indexes only, so a string in front names a type.
    const tag = typeof value[0] === 'string' ? value[0] : '';
    if (WRAPPERS.has(tag)) {
      done.set(index, null);
      const inner = at(value[1]);
      done.set(index, inner);
      return inner;
    }
    if (tag === 'Date') return typeof value[1] === 'string' ? value[1] : null;
    if (tag && tag !== 'Set') return null;
    const out = [];
    done.set(index, out);
    for (const ref of tag ? value.slice(1) : value) out.push(at(ref));
    return out;
  };
  return at(0);
}

/** The data a marketdino.pl page was rendered from. */
export function nuxtData(html) {
  const json = /<script\b[^>]*\bid="__NUXT_DATA__"[^>]*>([\s\S]*?)<\/script>/.exec(html)?.[1];
  if (!json) throw new Error('Dino: no __NUXT_DATA__ on the page');
  return decodeDevalue(JSON.parse(json));
}

// ---------------------------------------------------------------------------------------------------
// Which leaflets, which products.

/** "2026-12-24 05:00:00" in Warsaw, [plusDays] later. Dino writes its own dates the same way. */
function warsawStamp(now, plusDays = 0) {
  return new Intl.DateTimeFormat('sv-SE', {
    timeZone: 'Europe/Warsaw',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hourCycle: 'h23',
  }).format(new Date(now.getTime() + plusDays * 86_400_000));
}

/** Dino's "2026-12-23 00:00:00" is already Warsaw time; a stamp with a zone is moved there. */
function localStamp(text) {
  const raw = String(text ?? '');
  if (/(Z|[+-]\d\d:?\d\d)$/.test(raw)) return warsawStamp(new Date(raw));
  return /^\d{4}-\d\d-\d\d/.test(raw) ? raw.replace('T', ' ') : '';
}

/** The shop leaflets that have not ended and start within a week. Alcohol and fireworks catalogues are other types. */
export function currentLeaflets(leaflets, now = new Date()) {
  const nowStamp = warsawStamp(now);
  const lastStart = warsawStamp(now, UPCOMING_DAYS).slice(0, 10);
  return (leaflets ?? [])
    .filter((l) => l?.promoNewsType === 'in_store')
    .map((l) => ({
      id: String(l.id),
      name: String(l.name ?? ''),
      url: `${SITE}/gazetka/${l.id}`,
      from: localStamp(l.activeFrom).slice(0, 10),
      to: localStamp(l.activeTo).slice(0, 10),
      end: localStamp(l.activeTo),
      pages: l.pages ?? [],
    }))
    .filter((l) => l.from && l.end >= nowStamp && l.from <= lastStart);
}

/**
 * The products a leaflet advertises, once each. The last page of a long leaflet is left out: it is the
 * back cover, which repeats offers under a term of its own ("Promocja od 21.12. do 23.12." on a
 * leaflet valid 23-29.12) that the data does not carry.
 */
function advertised(leaflet, drop) {
  const last = leaflet.pages.length > BACK_COVER_FROM_PAGES ? Math.max(...leaflet.pages.map((p) => p.no ?? 0)) : 0;
  const bySlug = new Map();
  for (const page of leaflet.pages) {
    for (const spot of page.hotspots ?? []) {
      const slug = spot?.product?.slug;
      if (page.isAlcohol || spot?.isAlcohol || spot?.isActive === false || !/^[\w.-]+$/.test(slug ?? '')) continue;
      if (page.no === last) {
        drop('back cover, which has dates of its own', spot.product.name);
        continue;
      }
      const price = Number(spot.product.price) || 0;
      const seen = bySlug.get(slug);
      if (!seen) bySlug.set(slug, { slug, price, ean: spot.ean ?? '', page: page.no });
      else if (seen.price !== price) seen.clash = true;
    }
  }
  return [...bySlug.values()].filter((t) => {
    if (t.clash) drop('two prices for one product in one leaflet', t.slug);
    return !t.clash;
  });
}

// ---------------------------------------------------------------------------------------------------
// One product.

/** The product's own photo: the one marked main, or else the first that is not a backdrop or a banner. */
function photoUrl(photos) {
  const own = (photos ?? []).find((p) => p?.main) ?? (photos ?? []).find((p) => !p?.backgroundImage && !p?.heroBanner);
  const url = own?.file?.url ?? own?.file?.file ?? '';
  return /^https:\/\//.test(url) ? url : '';
}

/** The fields of a product payload that an offer is made of: all that is worth keeping between runs. */
function essentials(product) {
  const d = product.details ?? {};
  const p = product.price ?? {};
  return {
    name: String(d.name ?? ''),
    size: String(d.descriptionList ?? ''),
    brand: String(product.ownBrand?.name ?? ''),
    photo: photoUrl(product.photos),
    alcohol: Boolean(d.isAlcohol),
    active: product.isActive !== false,
    varWeight: (product.barcodes ?? []).some((b) => /var\. weight/i.test(b?.type ?? '')),
    price: p.price ?? null,
    oldPrice: p.oldPrice ?? null,
    omnibus: p.omnibusPrice ?? null,
    condition: p.specialPriceConditions ?? null,
    xy: p.xyPromo ?? null,
    isXy: Boolean(p.isXyPromo),
    multibuy: Boolean(p.multibuy),
    multibuyText: p.multibuyText ?? null,
    reduction: p.reductionValue ?? null,
    dinoUnit: p.dinoUnit ?? null,
    unit: p.unit ?? null,
    perUnit: p.pricePerUnit ?? null,
  };
}

const RANGE_RX = /\d+(?:,\d+)?\s*-\s*\d+(?:,\d+)?\s*(?:kg|dag|g|ml|l|szt)\.?(?![\p{L}\d])/giu;
/** "800/500 g", "500g/450g": the whole and what is left without brine or glaze. Dino's unit price is for the second. */
const DRAINED_RX = /\d+(?:,\d+)?\s*(?:kg|g|ml|l)?\s*\/\s*(\d+(?:,\d+)?\s*(?:kg|g|ml|l))(?![\p{L}\d])/giu;
const TIMES_RX = /(?<![\d,])(\d{1,3})\s*(?:szt\.?|torebek|saszetek)?\s*x\s*(\d+(?:,\d+)?)\s*(kg|g|ml|l)(?![\p{L}\d])/giu;
const SIZE_RX = /(?:\d{1,2}\s*x\s*)?\d{1,4}(?:[.,]\d{1,3})?\s*(?:kg|dag|g|ml|l|szt|rolek|rolki)(?![\p{L}\d])/giu;

/** The one size a text states, or null when it states none, or several ("2 x 50 g, 3 x 50 g"). */
function oneSize(text) {
  let t = String(text ?? '').split('*')[0];
  // "0,8/0,95/1,04 l" is three jars.
  if (/\d\s*\/\s*\d+(?:,\d+)?\s*\/\s*\d/.test(t)) return null;
  t = t.replace(RANGE_RX, ' ').replace(DRAINED_RX, ' $1 ');
  // "9 szt. x 45 ml" is 405 ml.
  t = t.replace(TIMES_RX, (_, n, size, unit) => ` ${round2(n * Number(size.replace(',', '.')))} ${unit} `);
  let sizes = (t.match(SIZE_RX) ?? []).map(packFromText).filter(Boolean);
  // "35l 34szt" of bin bags: the litres are what a bag holds, not what is bought.
  if (sizes.some((s) => s.unit === 'ml' && s.qty >= 10_000)) sizes = sizes.filter((s) => s.unit === 'pcs');
  const different = new Set(sizes.map((s) => `${s.qty}${s.unit}`));
  return different.size === 1 ? sizes[0] : null;
}

/** What one `price` buys, or null when the data does not say. */
export function dinoPack({ dinoUnit, size, name, varWeight, unit, perUnit }) {
  const sold = String(dinoUnit ?? '').replace(/[\s.]/g, '').toLowerCase();
  if (sold === 'kg') return { qty: 1000, unit: 'g' };
  if (sold === '100g') return { qty: 100, unit: 'g' };
  const stated = oneSize(size) ?? oneSize(name);
  if (stated) return stated;
  // "Ser Serenada Babumi Spomlek kg", and counter goods whose barcode carries the weight.
  const perKilo = /\skg$/i.test(name ?? '') || (varWeight && !perUnit && /^(kg|kilogramy)$/i.test(unit ?? ''));
  return perKilo ? { qty: 1000, unit: 'g' } : null;
}

const UNIT_PRICE_RX = /^(\d+(?:,\d+)?) zł\/(kg|l|szt\.?)$/;
const PER = { kg: { qty: 1000, unit: 'g' }, l: { qty: 1000, unit: 'ml' }, szt: { qty: 1, unit: 'pcs' } };

/** A size that contradicts the printed unit price was misread, so it is not claimed. */
function checkedPack(product, price) {
  const pack = dinoPack(product);
  const m = UNIT_PRICE_RX.exec(product.perUnit ?? '');
  const per = m && PER[m[2].replace('.', '')];
  // "2 l + 200 ml gratis": Dino's unit price counts the paid two litres, its leaflet the 2,2.
  if (!pack || !per || per.unit !== pack.unit || /gratis/i.test(product.name)) return pack;
  return agreesWithUnitPrice(price, pack, Number(m[1].replace(',', '.')), per) ? pack : null;
}

const BUY_RX = /^PRZY ZAKUPIE (\d{1,2}) (?:SZTUK|SZTUKI|OPAK\.?|OPAKOWAŃ|OPAKOWANIA|BUKIETÓW|BUKIETY)$/i;
const PER_ONE_RX = /^za (?:szt\.|opak\.|bukiet)$/i;

/**
 * The printed condition of the price: `{ condition }`, or `{ why }` when it is not understood or does
 * not fit the two prices.
 */
function conditionOf({ condition, xy, isXy, multibuy, multibuyText }, price, oldPrice) {
  const text = String(condition ?? '').trim();
  const set = String(xy ?? '').trim();
  const perOne = String(multibuyText ?? '').trim();
  if (perOne && !PER_ONE_RX.test(perOne)) return { why: 'unknown condition text', text: perOne };
  if (!text && !set) {
    return isXy || multibuy ? { why: 'multi-buy without its condition' } : { condition: { type: 'none' } };
  }
  const buy = text ? Number(BUY_RX.exec(text)?.[1] ?? 0) : 0;
  if (text && !buy) return { why: 'unknown condition text', text };
  // With a condition the price before is the price of one: a deal no cheaper than that is a typing error.
  if (!(oldPrice > price)) return { why: 'conditional price not below the price of one' };
  if (!set) return { condition: { type: 'min_qty', qty: buy } };
  const [, paid, free] = /^(\d{1,2})\s*\+\s*(\d{1,2})$/.exec(set) ?? [];
  if (!paid) return { why: 'unknown condition text', text: set };
  const qty = Number(paid) + Number(free);
  if (buy && buy !== qty) return { why: 'set and quantity disagree' };
  if (Math.abs((oldPrice * Number(paid)) / qty - price) > 0.015) return { why: 'set price does not add up' };
  return { condition: { type: 'x_plus_y', qty, free: Number(free) } };
}

/** The printed "-28%", when it fits the price and the price it is counted from. */
function printedPercent(reduction, price, from) {
  const percent = Number(/^-(\d{1,2})%$/.exec(String(reduction ?? '').trim())?.[1] ?? 0);
  return percent && from && Math.abs((1 - price / from) * 100 - percent) <= 1.5 ? percent : 0;
}

/** "Sok Pomarańczowy Hortex 1l" → "… 1 l"; Dino's season codes ("BN26") are no part of a name. */
function cleanName(name) {
  return name
    .replace(/\s+(?:BN|ZI|S)2\d$/, '')
    .replace(/(\d)(kg|g|ml|l|szt|cm|m)(?![\p{L}\d])/giu, '$1 $2');
}

/** `{ offer }` for a product as one leaflet advertises it, or `{ why }` it cannot be vouched for. */
export function dinoOffer(product, target, leaflet) {
  const price = round2(Number(product.price) || 0);
  if (!product.active) return { why: 'inactive product' };
  if (!price) return { why: 'no price' };
  // The product page shows today's price. Another one on the leaflet means these details are another
  // week's, and the hotspot's price alone does not say whether it needs three in the basket.
  if (Math.abs(target.price - price) > 0.005) return { why: 'details are of another price than the leaflet' };
  const oldPrice = round2(Number(product.oldPrice) || 0);
  const found = conditionOf(product, price, oldPrice);
  if (!found.condition) return found;
  const plain = found.condition.type === 'none';
  if (plain && oldPrice && price > oldPrice) return { why: 'dearer than the price before' };

  // No price before it, or the same one, and no condition: the leaflet prints the price alone.
  const isDeal = !plain || oldPrice > price;
  const lowest = round2(Number(product.omnibus) || 0);
  // Codes starting with 2 are the shop's own, for weighed goods; short ones are till codes.
  const ean = /^2\d{12}$/.test(target.ean) ? '' : target.ean;
  const offer = cleanOffer({
    storeId: 'dino',
    name: cleanName(product.name),
    ean,
    pack: checkedPack(product, price),
    price,
    singlePrice: isDeal ? oldPrice : 0,
    lowest30: isDeal && lowest <= oldPrice ? lowest : 0,
    percent: plain && isDeal ? printedPercent(product.reduction, price, lowest || oldPrice) : 0,
    condition: found.condition,
    loyalty: '',
    limit: 0,
    kind: isDeal ? 'promo' : 'regular',
    from: leaflet.from,
    to: leaflet.to,
    leaflet: { id: leaflet.id, name: leaflet.name, url: leaflet.url, page: target.page },
    source: 'data',
    brand: product.brand,
    picture: product.photo ? { url: product.photo } : null,
  });
  return offer ? { offer } : { why: 'rejected by cleanOffer' };
}

// ---------------------------------------------------------------------------------------------------
// The site.

/** The page as text, null when it is gone; asked once more when the connection or server fails. */
async function getPage(url, fetchImpl) {
  for (let attempt = 1; ; attempt += 1) {
    try {
      return await fetchText(url, { fetchImpl });
    } catch (err) {
      if (/^HTTP (404|410)\b/.test(err.message)) return null;
      if (/^HTTP 4/.test(err.message) || attempt >= 2) throw new Error(`Dino: ${url}: ${err.message}`);
    }
  }
}

/**
 * The offers of Dino's current leaflets. Throws when the site could not be read whole, so the caller
 * keeps what it had: it never answers with no offers.
 *
 * `detailsCache` is a plain object the caller keeps between runs; `${leafletId}:${slug}` → the fields
 * of that product. A run that fails half way leaves what it fetched in it.
 */
export async function readDinoOffers({ now = new Date(), fetchImpl = fetch, detailsCache = {}, log = console.warn } = {}) {
  const listHtml = await getPage(DINO_LIST_URL, fetchImpl);
  if (listHtml === null) throw new Error(`Dino: ${DINO_LIST_URL} is gone`);
  const leaflets = currentLeaflets(nuxtData(listHtml)?.pinia?.leaflet?.leaflets, now);
  if (leaflets.length === 0) throw new Error('Dino: no current leaflet on the list');

  const dropped = new Map();
  const drop = (why, what) => {
    if (!dropped.has(why)) dropped.set(why, []);
    dropped.get(why).push(what);
  };
  const today = warsawStamp(now).slice(0, 10);
  const offers = [];
  const read = [];
  const wanted = new Set();
  let asked = 0;
  let gone = 0;

  for (const leaflet of leaflets) {
    const before = offers.length;
    for (const target of advertised(leaflet, drop)) {
      const key = `${leaflet.id}:${target.slug}`;
      wanted.add(key);
      asked += 1;
      let product = detailsCache[key];
      // A leaflet is corrected now and then: a new price on it means the kept fields are old.
      if (!product || Math.abs(Number(product.price) - target.price) > 0.005) {
        const url = `${SITE}/produkt/${target.slug}/_payload.json`;
        const text = await getPage(url, fetchImpl);
        const data = text === null ? null : decodeDevalue(JSON.parse(text))?.data?.[`product-${target.slug}`];
        if (text !== null && !data) throw new Error(`Dino: ${url} is not a product payload`);
        if (!data) {
          gone += 1;
          drop('no product page', target.slug);
          continue;
        }
        product = essentials(data);
        // Before a leaflet starts the product page still shows this week: ask again once it has.
        if (leaflet.from <= today) detailsCache[key] = product;
      }
      if (product.alcohol) continue;
      const { offer, why, text } = dinoOffer(product, target, leaflet);
      if (offer) offers.push(offer);
      else drop(text ? `${why} "${text}"` : why, product.name);
    }
    read.push({ id: leaflet.id, name: leaflet.name, url: leaflet.url, from: leaflet.from, to: leaflet.to, offers: offers.length - before });
  }

  for (const [why, what] of dropped) log(`Dino: left out ${what.length} (${why}): ${what.slice(0, 8).join('; ')}`);
  if (gone > asked / 2) throw new Error(`Dino: ${gone} of ${asked} product pages are missing`);
  if (offers.length === 0) throw new Error('Dino: no offer could be read from the current leaflet');
  for (const key of Object.keys(detailsCache)) {
    if (!wanted.has(key)) delete detailsCache[key];
  }
  return { offers, leaflets: read };
}

/**
 * Reads Kaufland's current offers off the site of its shops, sklep.kaufland.pl.
 *
 * The page of the week's offers carries them as data: the name, the size, the price, the price before,
 * the price per kilo and the shop's own picture of the product. It is open to everyone; www.kaufland.pl,
 * the online market, asks its visitors for a captcha and is not touched. Whoever has not chosen a shop is
 * shown the offers of the one the site starts with, and so are we.
 *
 * A wrong price is worse than a gap, so whatever does not add up is left out and counted in `log`.
 */
import { classify } from '../promo-mechanics.js';
import { fold } from '../catalog/brands.js';
import { fetchText } from './http.js';
import { agreesWithUnitPrice, cleanOffer, packsFromText, round2, warsawDay } from './offer.js';

const SITE = 'https://sklep.kaufland.pl';
export const KAUFLAND_LEAFLETS_URL = `${SITE}/gazeta-reklamowa.html`;
const offersUrl = (week) => `${SITE}/oferta/przeglad.html?kloffer-week=${week}`;
/** Offers starting within this many days are read too. */
const UPCOMING_DAYS = 7;

/** Shelves without groceries. */
const OTHER_GOODS_RX = /elektro|agd|tekstyl|samochod|zabawk|odzie[żz]|ogr[oó]d/i;
/** Shelves where a kettle stands beside a coffee: only what is food by its name is taken from them. */
const MIXED_RX = /pozosta[łl]e|kaufland card/i;

/** The offers of the page, each with the name of its shelf. */
export function offersOf(html) {
  const found = [];
  for (const m of String(html).matchAll(/window\.SSR\['[^']+'\]\s*=\s*(\{[\s\S]*?\});?\s*<\/script>/g)) {
    const part = JSON.parse(m[1]);
    if (part?.component !== 'OfferTemplate') continue;
    for (const cycle of part.props?.offerData?.cycles ?? []) {
      for (const shelf of cycle?.categories ?? []) {
        for (const offer of shelf?.offers ?? []) found.push({ ...offer, shelf: String(shelf.displayName ?? '') });
      }
    }
  }
  return found;
}

const num = (text) => Number(String(text ?? '').replace(/[\s\u00a0.]/g, '').replace(',', '.')) || 0;
const flat = (text) => String(text ?? '').replace(/[\s\u00a0]+/g, ' ').trim();
/** The counter, where the brand of a packed product stands. */
const COUNTER_RX = /k-stoisko(?: mi[ęe]sne)?/giu;
/** "WINIARY" → "Winiary"; "MK", "XXL" and "BBQ" stay. */
const calm = (text) => text.replace(/\p{Lu}{4,}/gu, (word) => word[0] + word.slice(1).toLowerCase());

// ---------------------------------------------------------------------------------------------------
// The size.

const FACTORS = { kg: [1000, 'g'], g: [1, 'g'], l: [1000, 'ml'], ml: [1, 'ml'], szt: [1, 'pcs'], sztuk: [1, 'pcs'], rolka: [1, 'pcs'], rolki: [1, 'pcs'], rolek: [1, 'pcs'] };
const N = String.raw`\d{1,4}(?:,\d{1,3})?`;
const SIZE_RX = new RegExp(String.raw`(?<![\d,])(?:(\d{1,3}(?:[/-]\d{1,3})*)\s*x\s*)?(${N}(?:\s*[/-]\s*${N})*)\s*(kg|g|ml|l|szt|sztuk|rolka|rolki|rolek)(?![\p{L}\d])`, 'giu');

/** Every size a text states, smallest first: "120/92 x 2 g" gives 184 g and 240 g, "6 x 75/9 x 45 ml" 405 and 450 ml. */
export function sizesOf(text) {
  const spread = flat(text).replace(new RegExp(String.raw`(\d+\s*x\s*${N})\s*/\s*(?=\d+\s*x\s*${N}\s*(kg|g|ml|l)(?!\p{L}))`, 'giu'), '$1 $2/ ');
  const list = (part) => part.split(/\s*[/-]\s*/).map((n) => Number(n.replace(',', '.')));
  const sizes = [];
  for (const m of spread.matchAll(SIZE_RX)) {
    const [factor, unit] = FACTORS[m[3].toLowerCase()];
    for (const times of m[1] ? list(m[1]) : [1]) for (const each of list(m[2])) sizes.push({ qty: round2(times * each * factor), unit, times, each: round2(each * factor) });
  }
  // "250 g + 28 g sos" is one package.
  if (/\d\s*(?:g|ml)\s*\+\s*\d/.test(spread)) return packsFromText(spread).map((pack) => ({ ...pack, times: 1, each: pack.qty }));
  return sizes.filter((s, i) => s.qty > 0 && sizes.findIndex((o) => o.qty === s.qty && o.unit === s.unit) === i).sort((a, b) => a.qty - b.qty);
}

const amount = (qty, unit) => (unit === 'pcs' ? `${qty} szt.` : qty >= 1000 ? `${String(round2(qty / 1000)).replace('.', ',')} ${unit === 'g' ? 'kg' : 'l'}` : `${String(qty).replace('.', ',')} ${unit}`);

const BASE_RX = /=\s*(\d+)\s*(kg|g|l|ml|szt)\s+([\d,/]+)/i;

/**
 * What one `price` buys and how the name says it: `{ pack, text }`. Of several sizes under one price it is
 * the smallest, which promises nothing the shop does not keep. A size the printed unit price contradicts is null.
 */
export function packOf(raw, price) {
  const unit = flat(raw.unit);
  const base = BASE_RX.exec(flat(raw.formattedBasePrice ?? raw.basePrice));
  // Weighed at the counter.
  if (/^1 kg$/i.test(unit)) return { pack: { qty: 1000, unit: 'g' }, text: '' };
  if (/^100 g$/i.test(unit)) return { pack: { qty: 100, unit: 'g' }, text: '' };
  const [factor, perUnit] = base ? FACTORS[base[2].toLowerCase()] : [];
  const prices = base ? base[3].split('/').map(num) : [];
  const per = base && { qty: Number(base[1]) * factor, unit: perUnit };
  const isProved = (pack) => prices.some((p) => agreesWithUnitPrice(price, pack, p, per));

  // "8 x 0,5 l puszka 4 l opakowanie" says the same twice: the first says how it is packed.
  const sizes = sizesOf(unit).length ? sizesOf(unit) : sizesOf([raw.detailTitle, raw.detailDescription, raw.subtitle].map((t) => flat(t).replace(/(\d)x(?=\d)/g, '$1 x ')).join(' ; ').replace(/(\d)(kg|g|ml|l)(?!\p{L})/giu, '$1 $2'));
  const comparable = sizes.filter((s) => s.unit === perUnit);
  const [smallest] = comparable.length ? comparable : sizes;
  if (!smallest) return prices.length === 1 && perUnit === 'pcs' && isProved({ qty: 1, unit: 'pcs' }) ? { pack: { qty: 1, unit: 'pcs' }, text: '' } : { pack: null, text: '' };
  const pack = { qty: smallest.qty, unit: smallest.unit };
  if (comparable.length ? !isProved(pack) : sizes.length > 1) return { pack: null, text: '' };
  const same = sizes.filter((s) => s.unit === pack.unit);
  const text = same.length === 1 ? `${smallest.times > 1 ? `${smallest.times} x ` : ''}${amount(smallest.each, pack.unit)}` : `${amount(pack.qty, pack.unit)}/${amount(same.at(-1).qty, pack.unit)}`;
  return { pack, text: pack.unit === 'pcs' && pack.qty === 1 ? '' : text };
}

// ---------------------------------------------------------------------------------------------------
// The name.

/** "2 x 2 l opakowanie", "500g": the size is added to the name once, from where it is certain. */
const PRINTED_SIZE_RX = new RegExp(String.raw`(?<![\p{L}\d,])(?:\d{1,3}\s*x\s*)?${N}\s*(?:kg|g|ml|l)(?![\p{L}\d])(?:\s*(?:opakowanie|butelka|puszka))?`, 'giu');

/** The product, its brand and its kinds. The site writes a brand where the title of a product without one stands. */
export function namesOf(raw) {
  const clean = (text) => flat(flat(text).replace(COUNTER_RX, ' ').replace(PRINTED_SIZE_RX, ' '));
  const [title, subtitle] = [clean(raw.title), clean(raw.subtitle)];
  const full = /^ceni?a z kart/i.test(flat(raw.detailTitle)) ? '' : clean(raw.detailTitle);
  const lines = String(raw.detailDescription ?? '').split('\n').map(clean).filter(Boolean);
  const first = (text) => fold(text).split(' ')[0];
  const isBrand = title && subtitle && first(title) !== first(full || subtitle);
  let product = isBrand ? full || subtitle : [title, subtitle].filter(Boolean).join(' ') || full;
  let kinds = lines;
  // Now and then only the description says what it is: "Kruger, Cappuccino, Classico, 500g".
  if (!product) [product, kinds] = [lines.join(' '), []];
  const brand = isBrand ? calm(title) : '';
  const said = new Set(fold(`${product} ${brand}`).split(' '));
  return {
    product: calm(product).replace(/(?<=\p{L})\s+luzem$/iu, ''),
    brand,
    kinds: kinds.map((line) => line.replace(/,?\s*r[óo][żz]ne (?:rodzaje|smaki)\s*,?/giu, '').trim()).filter((line) => line && !fold(line).split(' ').every((word) => said.has(word))).join(' ').replace(/[\s,;]+$/, ''),
  };
}

// ---------------------------------------------------------------------------------------------------

/** Said of a deal beside the price. */
const DEAL_RX = /\bkup\b|gratis|przy zakupie|drug[iaą]\b|kupon/iu;
const SET_RX = /kup\s+(\d)\s*\+\s*(\d)\s*gratis/i;

/** The price, the one before and the deal: with the card when only its holders get it, or `{ why }`. */
function dealOf(raw) {
  const said = flat([raw.subtitle, raw.detailTitle, raw.detailDescription].join(' '));
  const isCard = !raw.price && raw.loyaltyFormattedPrice;
  const price = round2(isCard ? num(raw.loyaltyFormattedPrice) : Number(raw.price) || 0);
  if (!price) return { why: 'no price' };
  // Where the page prints "tylko" it does not show the price before, although the data has one.
  const before = num(isCard ? raw.loyaltyFormattedOldPrice : raw.showPriceOnly ? '' : raw.formattedOldPrice);
  if (before && before <= price) return { why: 'not below the price before' };
  const loyalty = isCard ? 'card' : '';
  if (DEAL_RX.test(said)) {
    const [, paid, free] = (SET_RX.exec(said) ?? []).map(Number);
    const qty = paid + free;
    // The price given is that of the whole set.
    if (!qty || Math.abs((before * paid) / qty - price) > 0.02) return { why: 'a deal not understood' };
    return { price: round2(price / qty), before: round2(before / qty), loyalty, condition: { type: 'x_plus_y', qty, free } };
  }
  return { price, before, loyalty, condition: { type: 'none' }, percent: Number(isCard ? raw.loyaltyDiscount : raw.discount) || 0 };
}

/** Meat is not sold at this price by the kilo: the unit beside it is wrong. */
const LEAST_PER_KILO = 4;
const MEAT_RX = /mi[ęe]so|w[ęe]dlin/i;

/** `{ offer }` for one offer of the page, or `{ why }` it cannot be vouched for. */
export function kauflandOffer(raw) {
  const deal = dealOf(raw);
  if (deal.why) return { why: deal.why };
  const { product, brand, kinds } = namesOf(raw);
  if (!product) return { why: 'no name' };
  const { pack, text } = packOf(raw, deal.price);
  const { price, before, percent } = deal;
  if (MEAT_RX.test(raw.shelf) && pack?.unit === 'g' && (price * 1000) / pack.qty < LEAST_PER_KILO) return { why: 'too cheap for its unit' };
  const picture = String(raw.listImage || raw.detailImages?.[0] || '');
  const offer = cleanOffer({
    storeId: 'kaufland',
    name: [product, brand, text].filter(Boolean).join(' '),
    pack,
    price,
    singlePrice: before,
    // For fresh goods the page calls it "cena przed obniżką", for the rest "najniższa cena z 30 dni przed obniżką".
    lowest30: before && deal.condition.type === 'none' && raw.perishability === 'A' ? before : 0,
    percent: percent && before && Math.abs((1 - price / before) * 100 - percent) <= 1.5 ? percent : 0,
    condition: deal.condition,
    loyalty: deal.loyalty,
    kind: 'promo',
    from: raw.dateFrom,
    to: raw.dateTo,
    leaflet: { id: `oferta-${raw.dateFrom}`, name: 'Oferta Kaufland', url: KAUFLAND_LEAFLETS_URL, page: 0 },
    source: 'data',
    brand,
    kinds,
    picture: picture ? { url: picture } : null,
  });
  return offer ? { offer } : { why: 'rejected by cleanOffer' };
}

/** Words that tell nothing apart: "lub", "z", "XXL". */
const SMALL_WORD_RX = /^(?:lub|oraz|x*l|.{0,2})$/;
const wordsOf = (offer) => new Set(fold(offer.name).split(' ').filter((word) => !SMALL_WORD_RX.test(word)));

/** The page gives some products twice, "Filet z piersi kurczaka" and "Filet z piersi polskiego kurczaka": once is enough. */
export function withoutRepeats(offers) {
  const kept = [];
  for (const offer of offers) {
    const words = wordsOf(offer);
    const same = kept.findIndex(({ offer: o, words: w }) => o.price === offer.price && o.singlePrice === offer.singlePrice && o.from === offer.from
      && o.pack?.qty === offer.pack?.qty && o.pack?.unit === offer.pack?.unit && Math.min(w.size, words.size) >= 3
      && ([...words].every((word) => w.has(word)) || [...w].every((word) => words.has(word))));
    if (same < 0) kept.push({ offer, words });
    else if (!kept[same].offer.picture && offer.picture) kept[same] = { offer, words };
  }
  return kept.map(({ offer }) => offer);
}

/**
 * This week's offers of Kaufland and the announced ones. Throws when the page could not be read, so the
 * caller keeps what it had: it never answers with no offers.
 */
export async function readKauflandOffers({ now = new Date(), fetchImpl = fetch, log = console.warn } = {}) {
  const today = warsawDay(now);
  const lastStart = warsawDay(new Date(now.getTime() + UPCOMING_DAYS * 86_400_000));
  const found = new Map();
  for (const week of ['current', 'next']) {
    const offers = offersOf(await fetchText(offersUrl(week), { fetchImpl }));
    if (!offers.length && week === 'current') throw new Error('Kaufland: the page of the offers carries none');
    for (const raw of offers) if (raw.offerId && !found.has(raw.offerId)) found.set(raw.offerId, raw);
  }

  const dropped = new Map();
  const offers = [];
  for (const raw of found.values()) {
    if (OTHER_GOODS_RX.test(raw.shelf) || raw.dateTo < today || raw.dateFrom > lastStart) continue;
    const { offer, why } = kauflandOffer(raw);
    if (offer && MIXED_RX.test(raw.shelf) && classify(offer.name) !== 'FOOD') continue;
    if (offer) offers.push(offer);
    else dropped.set(why, [...(dropped.get(why) ?? []), flat(`${raw.title ?? ''} ${raw.subtitle ?? ''}`) || raw.offerId]);
  }
  for (const [why, what] of dropped) log(`Kaufland: left out ${what.length} (${why}): ${what.slice(0, 8).join('; ')}`);
  if (!offers.length) throw new Error('Kaufland: no offer could be read from the page');
  return { offers: withoutRepeats(offers) };
}

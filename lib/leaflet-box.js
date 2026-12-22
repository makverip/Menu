/**
 * Reads what a leaflet's price box says about one offer — "28% TANIEJ", "cena przed obniżką 1,39",
 * "-47% przy zakupie 6", "DRUGI PRODUKT 54% TANIEJ", "Aktywuj kupon w aplikacji Lidl Plus" — from
 * the OCR text of the offer's leaflet cutout.
 *
 * Blix publishes only the promo price, so this box is the one place the discount exists. OCR of
 * leaflet fonts is noisy (a struck-through "18,99" comes out as "48,99", "28%" as "26%"), so the
 * cutout is read several times with different preprocessing and a discount is accepted only when
 * the readings back each other up:
 *
 *  - a printed percentage confirmed by a printed price before the deal that gives the same
 *    percentage against the Blix price (0,99 zł against 1,39 zł is 28%: "28% TANIEJ" is right);
 *  - or, failing that, one percentage in three readings or more and in at least twice as many as
 *    every other percentage together.
 *
 * A price before the deal on its own is never enough: the struck-through number is exactly what OCR
 * gets wrong, and a wrong one is a made-up discount. Anything unconfirmed reads as "no discount" —
 * showing none where there is one costs a user nothing, showing one that is not there misleads.
 *
 * Pure functions: the OCR itself lives in tools/promos/leaflet-ocr.mjs. The readings reach the
 * served feed through `PUT /api/promos` and `applyLeafletReadings`.
 */
import { resolveLeafletPricing } from './promo-mechanics.js';

const MIN_PERCENT = 5;
const MAX_PERCENT = 80;

/** Lower-cased, one line, with the OCR's usual slips in the words that matter undone. */
export function normalizeBoxText(text) {
  return String(text ?? '')
    .toLowerCase()
    .replace(/[\r\n]+/g, ' ')
    .replace(/ta[nń][il1!|]ej/g, 'taniej')
    .replace(/[|[\]{}]/g, ' ')
    .replace(/[–—]/g, '-')
    .replace(/\s+/g, ' ')
    .trim();
}

// A percentage that is a discount: "28% TANIEJ", "-35%", "30% rabatu". A bare "18%" is a fat content.
const PERCENT_RX = /(-\s?)?(?<![\d,.])(\d{1,2})\s?%(?!\d)/g;
// "DRUGI 42% TANIEJ", "drugi, tańszy produkt -60%", "-50% na drugi", "50% TANIEJ! DRUGI PRODUKT",
// "2. produkt -30%". Not the "PRODUKT POLSKI" logo after a date ("13.12 produkt -28%").
const SECOND_RX = [
  /\bdrugi\W{0,3}(?:ta[nń]szy\W{0,3})?(?:produkt\W{0,3})?(?:-\s?)?(\d{2})\s?%/,
  /(\d{2})\s?%\s*(?:taniej\W{0,3})?(?:na\s+)?drugi\b/,
  /(?<![\d.,])2\.\s*produkt\w*\s*-?\s?(\d{2})\s?%/,
];
const SECOND_CONTEXT_RX = /\bdrugi\b|ta[nń]szy\W{0,3}produkt|(?<![\d.,])2\.\s*produkt/;
const BUY_X_GET_Y_RX = [
  /(?<!\d)([1-5])\s?\+\s?([1-5])(?!\d)\s*(?:gratis|gr[a4]t[i1]s)/,
  /(?<!\d)([2-6])\s*(?:szt\.?\s*)?w\s*cenie\s*([1-5])(?!\d)/,
];
const BUY_QTY_RX = /(?:przy\s+zakupie|ka[zż]da\s+z|kup)\s+([2-9]|1[0-2])(?!\d)/;
// The big price of a set deal is each pack's when buying the set: Biedronka's "każda z 2 sztuk",
// Auchan's "cena za 1 szt. przy zakupie 2", Dino's "cena za szt. przy zakupie 4 szt.", Lidl's "to
// wychodzi za sztukę". Not Auchan's "cena przy zakupie 1 szt.", which is the price outside the deal.
const SET_PRICE_RX = /ka[zż]da\s*z\s*[2-9]|z[ae]\s*(?:1\s*)?(?:szt|opak)\w*[.,]?\s*przy\s*zakup|wychodzi\s*za\s*sztuk/;
const PRICE_RX = /(?<![\d,.])(\d{1,3})\s?[,.:]\s?(\d{2})(?![\d%])/g;
const BARE_PRICE_RX = /(?<![\d,.])(\d{1,2})(\d{2})(?![\d,.%])/g;
const UPTO_RX = /\bdo\s*-?\s?$/;

function countBy(items) {
  const counts = new Map();
  for (const item of items) counts.set(item, (counts.get(item) || 0) + 1);
  return counts;
}

/** The discount percentages a reading states, with the second-pack and "do -40%" kinds left out. */
function percentsIn(text) {
  const found = [];
  PERCENT_RX.lastIndex = 0;
  let m;
  while ((m = PERCENT_RX.exec(text))) {
    const value = Number(m[2]);
    if (value < MIN_PERCENT || value > MAX_PERCENT) continue;
    const before = text.slice(Math.max(0, m.index - 30), m.index);
    const after = text.slice(m.index + m[0].length, m.index + m[0].length + 16);
    const minus = !!m[1];
    const taniej = /^\s*(?:taniej|rabat|zni[zż]k)/.test(after) || /taniej\s+o\s*$/.test(before);
    if (!minus && !taniej) continue;
    if (UPTO_RX.test(before)) continue;
    if (SECOND_CONTEXT_RX.test(before.slice(-25)) || /^\s*(?:taniej\W{0,3})?(?:na\s+)?drugi\b/.test(after)) continue;
    found.push(value);
  }
  return found;
}

/**
 * The price before a deal, from the price and the printed percentage when the old price was not
 * read. Leaflets round the percentage down (1,99 against 2,99 is "33%", not 34%), so the old price
 * lies between price / (1 − p%) and price / (1 − (p + 1)%): the middle is never more than a few
 * grosze out.
 */
export function regularFromPercent(price, percent) {
  return Math.round((price / (1 - (percent + 0.5) / 100)) * 100) / 100;
}

function pricesIn(text, { bare = false } = {}) {
  const out = [];
  const rx = bare ? BARE_PRICE_RX : PRICE_RX;
  rx.lastIndex = 0;
  let m;
  while ((m = rx.exec(text))) out.push(Number(`${m[1]}.${m[2]}`));
  return out;
}

function firstMatch(texts, regexes, pick) {
  const values = [];
  for (const text of texts) {
    for (const [index, rx] of regexes.entries()) {
      const m = rx.exec(text);
      if (m) {
        values.push(pick(m, index));
        break;
      }
    }
  }
  if (values.length === 0) return null;
  const ranked = [...countBy(values.map((v) => JSON.stringify(v))).entries()].sort((a, b) => b[1] - a[1]);
  // Two readings that disagree on "2+1" vs "2+2" decide nothing.
  if (ranked.length > 1 && ranked[1][1] === ranked[0][1]) return null;
  return { value: JSON.parse(ranked[0][0]), votes: ranked[0][1] };
}

/** The store's own loyalty scheme, when the box says the deal needs it. */
export function detectLoyaltyCard(text, storeId = '') {
  if (/lidl\s*plus/.test(text) || (storeId === 'lidl' && /aktywuj\s*kupon|zeskanuj\s*aplikacj|w\s*aplikacji/.test(text))) {
    return 'Lidl Plus';
  }
  // Kaufland: "TYLKO Z KARTĄ XTRA … cena bez karty 9,99", "Aktywuj kupon w aplikacji".
  if (/kaufland\s*card/.test(text) || (storeId === 'kaufland' && /z\s*aplikacj|kupon|tylko\s*z\s*kart|bez\s*karty/.test(text))) {
    return 'Kaufland Card';
  }
  if (/moja\s*biedronka|kart[ąaęe]\s*mb\b|z\s*kart[ąa]\s*moj/.test(text)) return 'Moja Biedronka';
  // Biedronka's "Z KARTĄ LUB APKĄ" corner (often read as "zkartą"), "TYLKO Z APLIKACJĄ", "limit …
  // na konto MB". No \b after "ą": to a JavaScript regex it is not a word character.
  if (storeId === 'biedronka' && /\bz\s*kart[ąa](?![a-z])|\bapk[ąa](?![a-z])|\bz\s*aplikacj|kont[oa]\s*mb\b/.test(text)) {
    return 'Moja Biedronka';
  }
  if (/skarbonka/.test(text)) return 'Skarbonka'; // Auchan's "Z KARTĄ SKARBONKA"
  return null;
}

const LIMIT_RX = /limit\s+(?:dzienny\s+)?(\d{1,2})\s*(?:szt|opak)/;

/**
 * What the box says, from the OCR texts of one leaflet cutout and the offer's Blix price.
 *
 * Returns the same shape as `parsePromoBannerText`, with `discountPercent` and `regularPrice` set
 * only when the readings agree (see the module comment), and `evidence` telling which way.
 */
export function readLeafletBox(passTexts, { priceGrosze = 0, storeId = '' } = {}) {
  const texts = (Array.isArray(passTexts) ? passTexts : [passTexts]).map(normalizeBoxText).filter(Boolean);
  const all = texts.join(' ¦ ');
  const price = Math.round(Number(priceGrosze) || 0) / 100;
  const result = {
    mechanicType: null,
    minBuyQty: null,
    freeQty: null,
    secondDiscountPercent: null,
    discountPercent: 0,
    printedPercent: 0,
    promoPrice: price > 0 ? price : null,
    regularPrice: null,
    promoBadgePl: null,
    promoBadgeUk: null,
    loyaltyCard: null,
    limitLabel: null,
    evidence: '',
  };
  if (texts.length === 0) return result;

  // The small print of a deal that was read: a card or app it needs, a daily limit. Not on its own,
  // where it may belong to another deal in the same box (Kaufland's "0,01 zł z kartą XTRA" corner
  // next to a price anyone pays).
  const finePrint = () => {
    result.loyaltyCard = detectLoyaltyCard(all, storeId);
    const limit = LIMIT_RX.exec(all);
    if (limit) result.limitLabel = `Limit ${limit[1]} szt.`;
    return result;
  };

  // A set deal with a price: the app prices the set from one pack's shelf price, so the shelf price
  // must be known. It is the printed price before the deal that averages down to the set price, or
  // the one the deal implies when the box says its price is each pack's in the set. Otherwise the
  // price may as well be one pack's shelf price, and the deal is left out rather than guessed.
  const priceSet = (shelfPrice) => {
    const printed = pricesIn(all).find((r) => Math.abs(r - shelfPrice) / shelfPrice < 0.015);
    if (printed == null && !SET_PRICE_RX.test(all)) {
      return { ...result, mechanicType: null, minBuyQty: null, freeQty: null, secondDiscountPercent: null,
        discountPercent: 0, promoBadgePl: null, promoBadgeUk: null, evidence: `${result.evidence}, price unclear` };
    }
    result.regularPrice = printed ?? Math.round(shelfPrice * 100) / 100;
    return finePrint();
  };

  // "2+2 gratis" is buy 2 get 2; "3 w cenie 2" is buy 2 get 1.
  const buyXGetY = firstMatch(texts, BUY_X_GET_Y_RX, (m, kind) =>
    kind === 0 ? [Number(m[1]), Number(m[2])] : [Number(m[2]), Number(m[1]) - Number(m[2])]
  );
  const second = firstMatch(texts, SECOND_RX, (m) => Number(m[1]));
  const buyQty = firstMatch(texts, [BUY_QTY_RX], (m) => Number(m[1]));

  if (buyXGetY) {
    const [buy, free] = buyXGetY.value;
    if (buy >= 1 && free >= 1) {
      result.mechanicType = 'BUY_X_GET_Y_FREE';
      result.minBuyQty = buy + free;
      result.freeQty = free;
      result.discountPercent = Math.round((free / (buy + free)) * 100);
      result.promoBadgePl = `${buy}+${free} GRATIS`;
      result.promoBadgeUk = `${buy}+${free} БЕЗКОШТОВНО`;
      result.evidence = `buy-x-get-y ×${buyXGetY.votes}`;
      // "1+1 GRATIS — każda z 2 sztuk 7,49": the price before the deal is twice that.
      return price > 0 ? priceSet((price * (buy + free)) / buy) : finePrint();
    }
  }

  if (second && second.value >= 10 && second.value <= 100) {
    const q = second.value;
    result.mechanicType = 'SECOND_PERCENT_OFF';
    result.minBuyQty = 2;
    result.secondDiscountPercent = q;
    result.discountPercent = Math.round(q / 2);
    result.promoBadgePl = `Drugi -${q}%`;
    result.promoBadgeUk = `Другий -${q}%`;
    result.evidence = `second ${q}% ×${second.votes}`;
    // "DRUGI 20% TANIEJ — każda z 2 sztuk 17,99": 19,99 + 19,99 × 80% = 2 × 17,99.
    return price > 0 ? priceSet((2 * price) / (2 - q / 100)) : finePrint();
  }

  if (price <= 0) return result;

  // A plain discount, or one on each pack when buying several ("-47% przy zakupie 6").
  const votes = countBy(texts.flatMap((t) => [...new Set(percentsIn(t))]));
  if (votes.size === 0) return result;

  const printedPrices = [...new Set(texts.flatMap((t) => pricesIn(t)))];
  const barePrices = [...new Set(texts.flatMap((t) => pricesIn(t, { bare: true })))];
  const impliedPercent = (regular) => (regular > price ? (1 - price / regular) * 100 : -1);
  // Not a total for several packs: "cena za 2 opak. 12,72 zł" is 2 × 6,36 and would "confirm" any 50%.
  const isMultipleOfPrice = (regular) =>
    [2, 3, 4, 5, 6].some((k) => Math.abs(regular - k * price) < 0.015);
  const confirms = (p, regular) => !isMultipleOfPrice(regular) && Math.abs(impliedPercent(regular) - p) < 1.2;

  let chosen = null;
  // 1. A percentage and a price before the deal that agree.
  for (const [p] of [...votes.entries()].sort((a, b) => b[1] - a[1])) {
    const regular = printedPrices.find((r) => confirms(p, r));
    const bare = regular == null ? barePrices.find((r) => confirms(p, r)) : null;
    if (regular != null || bare != null) {
      chosen = { percent: p, regular: regular ?? null, evidence: `${p}% = ${regular ?? bare}` };
      break;
    }
  }
  // 2. Failing that, one percentage in three readings or more, and at least twice as many as all
  //    the others together (a "-47%" also read as "-7%" once).
  if (!chosen) {
    const [[p, n], ...others] = [...votes.entries()].sort((a, b) => b[1] - a[1]);
    const rest = others.reduce((sum, [, c]) => sum + c, 0);
    if (n >= 3 && n >= 2 * rest) chosen = { percent: p, regular: null, evidence: `${p}% ×${n}` };
  }
  if (!chosen) return result;

  result.discountPercent = chosen.percent;
  result.printedPercent = chosen.percent;
  result.regularPrice = chosen.regular ?? regularFromPercent(price, chosen.percent);
  result.evidence = chosen.evidence;
  if (buyQty && buyQty.value >= 2) {
    result.mechanicType = 'MULTI_BUY_PRICE';
    result.minBuyQty = buyQty.value;
    result.promoBadgePl = `Przy zakupie ${buyQty.value} szt.`;
    result.promoBadgeUk = `При купівлі ${buyQty.value} шт`;
  }
  return finePrint();
}

// ---------------------------------------------------------------------------
// Readings in the served feed
// ---------------------------------------------------------------------------

/** The uuid of a Blix leaflet cutout ("…/product_occurrence//<uuid>.jpg"), which readings are keyed by. */
export function cutoutIdOf(imageUrl) {
  const m = String(imageUrl || '').match(/product_occurrence\/+([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\.jpg/i);
  return m ? m[1].toLowerCase() : null;
}

const MECHANIC_TYPES = new Set(['SINGLE_DISCOUNT', 'MULTI_BUY_PRICE', 'BUY_X_GET_Y_FREE', 'SECOND_PERCENT_OFF']);

function boundedNumber(value, min, max) {
  const n = Number(value);
  return Number.isFinite(n) && n >= min && n <= max ? n : null;
}

function shortText(value, max = 40) {
  return typeof value === 'string' && value.trim() ? value.trim().slice(0, max) : null;
}

/**
 * A reading as the server keeps it: the fields `readLeafletBox` returns, checked and bounded, or null
 * when it says nothing (no discount, no mechanic). Readings arrive over an admin-only PUT, but the
 * server still never stores what it would not serve.
 */
export function sanitizeLeafletReading(raw) {
  if (!raw || typeof raw !== 'object') return null;
  const mechanicType = MECHANIC_TYPES.has(raw.mechanicType) ? raw.mechanicType : null;
  const printedPercent = boundedNumber(raw.printedPercent, 1, 89) ?? 0;
  if (!mechanicType && !printedPercent) return null;
  return {
    mechanicType,
    minBuyQty: boundedNumber(raw.minBuyQty, 1, 20),
    freeQty: boundedNumber(raw.freeQty, 0, 10),
    secondDiscountPercent: boundedNumber(raw.secondDiscountPercent, 1, 100),
    discountPercent: boundedNumber(raw.discountPercent, 0, 90) ?? 0,
    printedPercent,
    promoPrice: boundedNumber(raw.promoPrice, 0, 5000),
    regularPrice: boundedNumber(raw.regularPrice, 0, 5000),
    promoBadgePl: shortText(raw.promoBadgePl),
    promoBadgeUk: shortText(raw.promoBadgeUk),
    loyaltyCard: shortText(raw.loyaltyCard, 24),
    limitLabel: shortText(raw.limitLabel),
  };
}

/**
 * [promo] with what its leaflet box says, when there is a reading for its cutout taken at the same
 * price (a reading of last week's box says nothing about a new price).
 */
export function applyLeafletReading(promo, reading) {
  if (!promo || !reading) return promo;
  const price = Number(promo.promoPrice) || 0;
  const readAt = Number(reading.promoPrice) || 0;
  if (Math.abs(price - readAt) > 0.005) return promo;
  const pricing = resolveLeafletPricing({ priceGrosze: Math.round(price * 100), mechanics: reading });
  if (!pricing.discountSource && !reading.mechanicType) return promo;
  return {
    ...promo,
    mechanicType: reading.mechanicType || promo.mechanicType || 'SINGLE_DISCOUNT',
    minBuyQty: reading.minBuyQty ?? promo.minBuyQty ?? 1,
    freeQty: reading.freeQty ?? promo.freeQty ?? 0,
    secondDiscountPercent: reading.secondDiscountPercent ?? promo.secondDiscountPercent ?? 0,
    promoPrice: pricing.promoPrice,
    regularPrice: pricing.regularPrice,
    discountPercent: pricing.discountPercent,
    discountSource: pricing.discountSource,
    promoBadgePl: reading.promoBadgePl || promo.promoBadgePl || '',
    promoBadgeUk: reading.promoBadgeUk || promo.promoBadgeUk || '',
    loyaltyCard: reading.loyaltyCard || promo.loyaltyCard || '',
    limitLabel: reading.limitLabel || promo.limitLabel || '',
  };
}

/** Every promo with its reading, from a map of cutout uuid → reading. */
export function applyLeafletReadings(promos, readings) {
  if (!readings || typeof readings !== 'object') return promos;
  return promos.map((promo) => {
    const id = cutoutIdOf(promo.imageUrl);
    return id && readings[id] ? applyLeafletReading(promo, readings[id]) : promo;
  });
}

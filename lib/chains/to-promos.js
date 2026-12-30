/** Turns the offers read off the chains' own leaflets into the rows the app shows. No network, no storage. */
import { crc32 } from 'node:zlib';
import { cleanOffer, packsFromText, round2 } from './offer.js';
import { SHOWN_HOUSEHOLD_IDS, classify, isInfantFormula, matchOfferToIngredient, selectGroceries } from '../promo-mechanics.js';

/** What each chain calls the card, app or coupon its prices may need. */
const CARD_NAMES = {
  biedronka: { card: 'Moja Biedronka', app: 'Moja Biedronka' },
  lidl: { card: 'Lidl Plus', app: 'Lidl Plus', coupon: 'Lidl Plus' },
  kaufland: { card: 'Kaufland Card', app: 'Kaufland Card', coupon: 'Kaufland Card' },
  auchan: { card: 'Skarbonka Auchan', app: 'Skarbonka Auchan' },
  netto: { card: 'Netto+', app: 'Netto+', coupon: 'Netto+' },
};

/** Ingredients cooked by weight: a price for them without a size ("6,99" for carp) would be a guess. */
const WEIGHED_RX = /\b(?:filet|poledwic|szynk|schab|kielbas|boczek|karkowk|lopatk|losos|pstrag|dorsz|karp|sandacz|halibut|sledz|ser\b|sery|mies|mielon|wedlin|kurczak|indyk|kaczk|wolow)/;

/** Loose goods say what their price is for: "Salami za 100 g". Without it 3,49 zł would pass for a whole sausage. */
function shownName(offer, sizes) {
  const { qty, unit } = offer.pack ?? {};
  const weight = unit !== 'g' || sizes.length || /\bkg\b/i.test(offer.name) ? '' : { 100: ' za 100 g', 1000: ' za 1 kg' }[qty] ?? '';
  return (max, before = '') => `${`${before}${offer.name}`.slice(0, max - weight.length).trimEnd()}${weight}`;
}

/** What one pack costs under a set deal, given what it costs alone. */
function setPrice(condition, single) {
  if (condition.type === 'x_plus_y') return (single * (condition.qty - condition.free)) / condition.qty;
  if (condition.type === 'second_percent') return single * (1 - condition.percent / 200);
  if (condition.type === 'second_price') return (single + condition.price) / 2;
  return 0;
}

/** What one pack costs alone, given its price in the set. */
function alonePrice(condition, price) {
  if (condition.type === 'x_plus_y') return (price * condition.qty) / (condition.qty - condition.free);
  if (condition.type === 'second_percent') return price / (1 - condition.percent / 200);
  return price;
}

const zl = (n) => `${n.toFixed(2).replace('.', ',').replace(/,00$/, '')} zł`;

function mechanicOf(condition) {
  switch (condition.type) {
    case 'min_qty':
      return { mechanicType: 'MULTI_BUY_PRICE', minBuyQty: condition.qty, promoBadgePl: `Przy zakupie ${condition.qty} szt.`, promoBadgeUk: `При купівлі ${condition.qty} шт`, promoBadgeEn: `Buy ${condition.qty} pcs`, promoBadgeRu: `При покупке ${condition.qty} шт` };
    case 'x_plus_y': {
      const pay = condition.qty - condition.free;
      return { mechanicType: 'BUY_X_GET_Y_FREE', minBuyQty: condition.qty, freeQty: condition.free, promoBadgePl: `${pay}+${condition.free} GRATIS`, promoBadgeUk: `${pay}+${condition.free} БЕЗКОШТОВНО`, promoBadgeEn: `${pay}+${condition.free} FREE`, promoBadgeRu: `${pay}+${condition.free} БЕСПЛАТНО` };
    }
    case 'second_percent':
      return { mechanicType: 'SECOND_PERCENT_OFF', minBuyQty: 2, secondDiscountPercent: condition.percent, promoBadgePl: `Drugi -${condition.percent}%`, promoBadgeUk: `Другий -${condition.percent}%`, promoBadgeEn: `2nd -${condition.percent}%`, promoBadgeRu: `2-й -${condition.percent}%` };
    case 'second_price':
      return { mechanicType: 'MULTI_BUY_PRICE', minBuyQty: 2, promoBadgePl: `Drugi za ${zl(condition.price)}`, promoBadgeUk: `Другий за ${zl(condition.price)}`, promoBadgeEn: `2nd for ${zl(condition.price)}`, promoBadgeRu: `2-й за ${zl(condition.price)}` };
    default:
      return { mechanicType: 'SINGLE_DISCOUNT', minBuyQty: 1 };
  }
}

/** The price, the price without the deal and the discount: only what the leaflet prints or what follows from it. */
export function pricingOf(offer) {
  if (offer.kind === 'regular') return { promoPrice: offer.price, regularPrice: offer.price, discountPercent: 0, discountSource: '' };
  const { condition, singlePrice } = offer;
  const promoPrice = offer.price || (singlePrice ? round2(setPrice(condition, singlePrice)) : 0);
  if (!promoPrice) {
    const share = condition.type === 'x_plus_y' ? (condition.free / condition.qty) * 100 : condition.type === 'second_percent' ? condition.percent / 2 : 0;
    if (share) return { promoPrice: 0, regularPrice: 0, discountPercent: Math.floor(share), discountSource: 'mechanic' };
    return { promoPrice: 0, regularPrice: singlePrice, discountPercent: offer.percent, discountSource: offer.percent ? 'leaflet' : '' };
  }
  if (singlePrice > promoPrice) {
    // Rounded down, as the leaflets do: 0,99 zł against 1,39 zł is "28% TANIEJ".
    return { promoPrice, regularPrice: singlePrice, discountPercent: offer.percent || Math.floor((1 - promoPrice / singlePrice) * 100 + 1e-9), discountSource: 'leaflet' };
  }
  if (offer.percent) {
    // Without the price before, only the percentage is told: one worked out would look like a printed one.
    return { promoPrice, regularPrice: 0, discountPercent: offer.percent, discountSource: 'leaflet' };
  }
  const alone = round2(alonePrice(condition, promoPrice));
  return alone > promoPrice
    ? { promoPrice, regularPrice: alone, discountPercent: Math.floor((1 - promoPrice / alone) * 100 + 1e-9), discountSource: 'mechanic' }
    : { promoPrice, regularPrice: promoPrice, discountPercent: 0, discountSource: '' };
}

const plain = (text) => text.toLowerCase().replace(/ł/g, 'l').normalize('NFD').replace(/\p{M}/gu, '');

/**
 * One offer as the app's row, or null when the row would have to guess something.
 * @param {import('./offer.js').ChainOffer & {productId?:string}} offer
 */
export function toPromo(offer) {
  const matcher = matchOfferToIngredient(offer.name);
  const sizes = packsFromText(offer.name);
  // "160 g/180 g": the price is for either; the smaller promises nothing the shop does not keep.
  const pack = offer.pack ?? (sizes.length > 1 && sizes.every((s) => s.unit === sizes[0].unit) ? sizes.reduce((a, b) => (b.qty < a.qty ? b : a)) : null);
  if (!pack && offer.price && WEIGHED_RX.test(plain(offer.name))) return null;
  const mechanic = mechanicOf(offer.condition);
  const name = shownName(offer, sizes);
  const pricing = pricingOf(offer);
  const key = [offer.name, offer.price, JSON.stringify(offer.condition), offer.loyalty, offer.from, pack?.qty, pack?.unit].join('|');
  const area = offer.box ? `${offer.leaflet.id}/${offer.leaflet.page}/${offer.box}` : '';
  return {
    id: `chain_${offer.storeId}_${crc32(key).toString(16).padStart(8, '0')}`,
    productId: offer.productId || '',
    leafletPhoto: offer.leafletPhoto || '',
    storeId: offer.storeId,
    ingredientId: matcher?.id || '',
    productTitlePl: name(100),
    productTitleUk: name(100, matcher ? `${matcher.nameUk} · ` : ''),
    packQty: pack?.qty ?? 1,
    packUnitCode: pack?.unit ?? 'pcs',
    ...pricing,
    lowestPrice30: offer.lowest30,
    priceKind: offer.kind,
    startsAt: offer.from,
    endsAt: offer.to,
    imageUrl: '',
    leafletBox: area,
    leafletPage: '',
    leafletUrl: offer.leaflet.url,
    leafletPageNo: offer.leaflet.page,
    freeQty: 0,
    secondDiscountPercent: 0,
    promoBadgePl: '',
    promoBadgeUk: '',
    ...mechanic,
    loyaltyCard: offer.loyalty ? CARD_NAMES[offer.storeId]?.[offer.loyalty] ?? '' : '',
    limitPacks: offer.limit,
    limitLabel: offer.limit ? `Limit ${offer.limit} szt.` : '',
    conditionKnown: true,
  };
}

/** Fireworks, flowers and car goods, which a mostly-food leaflet carries along under names no one classified. */
const NEVER_RX = /petard|zimne ognie|rzymskie ognie|fajerwerk|wyrzutni|zestaw (?:rakiet|sylwestrow)|\bbalony?\b|balonow foliowych|girland|konfetti|gwizdk|^kurtyn|^tub[ay]\b|^czapeczk|^obrus|^talerzyk|^kielisz|wiaderk\w* do chlodzenia|prezerwatyw|\bpx[a-z]\d|odmrazacz|zapachow|tulipan|\broz[ay]l?\b|kwiat(?:y|ow)?\b(?! )|hairmimi|agent max|kreatyn|kolagen/;
/** Food whose brand or shape sounds like something else: "Orzeszki Felix", "Figurka czekoladowa miś". */
const FOOD_AFTER_ALL_RX = /^(?:orzeszki|orzechy)\b|^(?:figurka|cukierki)\b.*\b(?:czeko|czekolad|cukierki|owocowe)/;

/** The groceries among a chain's offers, checked. Alcohol, infant formula, cosmetics, toys and flowers stay out. */
export function groceriesOf(offers) {
  const checked = offers.map((raw) => {
    const offer = cleanOffer(raw);
    return offer && { ...offer, productId: String(raw.productId ?? ''), box: String(raw.box ?? ''), leafletPhoto: String(raw.leafletPhoto ?? '') };
  }).filter(Boolean);
  const grocery = selectGroceries(checked.map((o) => o.name));
  return checked.filter((offer, i) => {
    const name = plain(offer.name);
    if (NEVER_RX.test(name) || classify(offer.name) === 'ALCOHOL' || isInfantFormula(offer.name)) return false;
    return grocery[i] || FOOD_AFTER_ALL_RX.test(name) || SHOWN_HOUSEHOLD_IDS.has(matchOfferToIngredient(offer.name)?.id);
  });
}

/** The groceries of a chain as the app's rows, each once. */
export function toPromos(offers) {
  const rows = new Map();
  for (const offer of groceriesOf(offers)) {
    const row = toPromo(offer);
    if (row && !rows.has(row.id)) rows.set(row.id, row);
  }
  return [...rows.values()];
}

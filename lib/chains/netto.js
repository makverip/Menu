/**
 * Reads Netto's leaflets off the service that shows them on netto.pl.
 *
 * The leaflet on netto.pl is drawn from three open addresses of that service: the list of leaflets, the
 * offers of each (name, price, size and everything printed beside them as text) and the picture of the
 * part of the page an offer stands on. Nothing is read off a picture here.
 *
 * A wrong price is worse than a gap, so whatever does not add up is left out and counted in `log`.
 */
import { brandsIn } from '../catalog/brands.js';
import { saysLittle } from '../catalog/products.js';
import { fetchText } from './http.js';
import { agreesWithUnitPrice, cleanOffer, round2, warsawDay } from './offer.js';

const API = 'https://squid-api.tjek.com/v2';
/** Netto in Poland, as the service calls it. */
const DEALER = 'acc54D';
export const NETTO_LEAFLETS_URL = 'https://netto.pl/gazetka-netto/';
const OFFERS_PER_PAGE = 100;
/** Leaflets starting within this many days are read too. */
const UPCOMING_DAYS = 7;
const DAY_MS = 86_400_000;

/** "Netto_MK_Mocne", "Netto_MK_Wina", "Katalog Zabawki", "… NonFood": leaflets without groceries. */
const NOT_GROCERIES_RX = /mocne|win[ao]|piw[ao]|alko|zabaw|non[\s_-]?food/i;
/** Potted flowers, gift baskets and medicines stand among the groceries. */
const OTHER_GOODS_RX = /doniczk|kaliber|^zestaw prezentow|suplement diety|\d\s*(?:tabl|sasz|kaps)\.,\s*1\s*opak/i;

/** The leaflets with groceries that have not ended and start within a week. */
export function currentLeaflets(catalogs, now = new Date()) {
  const today = warsawDay(now);
  const lastStart = warsawDay(new Date(now.getTime() + UPCOMING_DAYS * DAY_MS));
  return (catalogs ?? [])
    .filter((c) => /^[\w-]+$/.test(c?.id ?? '') && Date.parse(c.run_from) && Date.parse(c.run_till) && !NOT_GROCERIES_RX.test(c.label ?? ''))
    .map((c) => ({ id: c.id, name: `Gazetka Netto od ${dayMonth(c.run_from)}`, label: String(c.label ?? ''), from: warsawDay(new Date(c.run_from)), to: warsawDay(new Date(c.run_till)) }))
    .filter((l) => l.to >= today && l.from <= lastStart);
}

function dayMonth(stamp) {
  const [, month, day] = warsawDay(new Date(stamp)).split('-');
  return `${Number(day)}.${month}`;
}

// ---------------------------------------------------------------------------------------------------
// What is printed beside a price.

const num = (text) => Number(String(text ?? '').replace(',', '.')) || 0;
const flat = (text) => String(text ?? '').replace(/[\s\u00a0]+/g, ' ').trim();
/** "4,69; 4,79; 4,99": several kinds, each with a price of its own. The lowest promises the smallest saving. */
const lowestOf = (list) => (list ? Math.min(...list.split(';').map(num)) : 0);

const PRICES = String.raw`(\d{1,4},\d{2}(?:;\s*\d{1,4},\d{2})*)`;
const LOWEST_RX = new RegExp(String.raw`najni[żz]sz\p{L}+ cen\p{L} z 30 dni(?: przed wprowadzeniem obni[żz]ki)?:?\s*${PRICES}`, 'iu');
const REGULAR_RX = new RegExp(String.raw`cena regularna(?: przy zakupie 1 szt\.)?:?\s*${PRICES}`, 'iu');
const SET_RX = /(?<!\d)(\d)\s*\+\s*(\d)\s*gratis/i;
const SEVERAL_FOR_RX = /kup\s+(\d{1,2})\s+za\s+(\d{1,4}(?:,\d{2})?)\s*zł/i;
const BUY_RX = /przy zakupie\s+(\d{1,2})\s*(?:szt|opak)/gi;
/** Said of a deal in a way not understood here. */
const OTHER_DEAL_RX = /gratis|\bdrug[iaą]\b|\bkup\b|tańsz|kupon|rabat/iu;
const APP_RX = /aplikacj|netto\s?\+/i;
const PERCENT_RX = /(?<!\bdo\s*)(?<!\d)(\d{1,2})\s*%\s*taniej/i;
const OWN_DAYS_RX = /od\s+(\d{1,2})\.(\d{2})(?:\.(\d{4}))?\s+do\s+(\d{1,2})\.(\d{2})\.(\d{4})/i;
const LIMIT_RX = /(?:cena promocyjna do|limit\D{0,20}?)\s*(\d{1,2})\s*(kg|szt|opak)/i;

/** The deal and the price of one pack in it and without it, or `{ why }` when they are not understood. */
function dealOf(text, price, pieces) {
  const regular = lowestOf(REGULAR_RX.exec(text)?.[1]);
  const set = SET_RX.exec(text);
  if (set) {
    const [paid, free] = [Number(set[1]), Number(set[2])];
    // Of a set the price given is that of one pack bought alone.
    if (!regular || Math.abs(regular - price) > 0.005) return { why: 'the price of one pack in the set is not certain' };
    return { condition: { type: 'x_plus_y', qty: paid + free, free }, price: round2((regular * paid) / (paid + free)), single: regular };
  }
  const several = SEVERAL_FOR_RX.exec(text);
  if (several) {
    const qty = Number(several[1]);
    if (Math.abs(num(several[2]) - price) > 0.005 || !(regular * qty > price)) return { why: 'the price of the set does not add up' };
    return { condition: { type: 'min_qty', qty }, price: round2(price / qty), single: regular, isSet: true };
  }
  if (OTHER_DEAL_RX.test(text)) return { why: 'a deal not understood' };
  const asked = [...text.matchAll(BUY_RX)].map((m) => Number(m[1])).filter((n) => n > 1);
  const least = Number(pieces?.min) || 0;
  if (!asked.length && least < 2) {
    // "Cena regularna: 2,99 za 1 szt." is said of a pack in a deal: here the deal stands on the picture only.
    return regular ? { why: 'a deal its text does not state' } : { condition: { type: 'none' }, price, single: 0 };
  }
  if (asked.some((n) => n !== asked[0]) || (least && least !== asked[0])) return { why: 'how many to buy is not certain' };
  const perOne = new RegExp(String.raw`przy zakupie ${asked[0]} szt\. (\d{1,4},\d{2})\/1 szt`, 'i').exec(text)?.[1];
  if (perOne && Math.abs(num(perOne) - price) > 0.005) return { why: 'two prices in the deal' };
  return { condition: { type: 'min_qty', qty: asked[0] }, price, single: regular };
}

/** The days printed for this offer alone, within its leaflet's, or null when they do not fit in. */
function daysOf(text, from, to) {
  const m = OWN_DAYS_RX.exec(text);
  if (!m) return { from, to };
  const day = (d, month, year) => `${year}-${month}-${d.padStart(2, '0')}`;
  const end = day(m[4], m[5], m[6]);
  const start = day(m[1], m[2], m[3] ?? String(Number(m[6]) - (m[2] > m[5] ? 1 : 0)));
  return start >= from && end <= to && start <= end ? { from: start, to: end } : null;
}

// ---------------------------------------------------------------------------------------------------
// The size.

const UNITS = { kg: [1000, 'g'], g: [1, 'g'], l: [1000, 'ml'], ml: [1, 'ml'], pcs: [1, 'pcs'] };
const UNIT_PRICE_RX = /(\d{1,4},\d{2})(?:\s*[–-]\s*(\d{1,4},\d{2}))?\s*\/\s*1\s*(kg|l|szt|tb|sasz|tabl|rolk)/gi;
const PER = { kg: { qty: 1000, unit: 'g' }, l: { qty: 1000, unit: 'ml' } };
const PIECES_RX = /(?<!\d)(\d{1,3})\s*(?:szt|rolek|rolki|tb|sasz|tabl)\.?,\s*1\s*opak/i;

const sizeText = ({ qty, unit }) => {
  if (unit === 'pcs') return `${qty} szt.`;
  const [n, name] = qty >= 1000 ? [qty / 1000, unit === 'g' ? 'kg' : 'l'] : [qty, unit];
  return `${String(round2(n)).replace('.', ',')} ${name}`;
};

/**
 * What one price buys and how the name says it: `{ pack, text }`. Of several sizes under one price it is
 * the smallest, which promises nothing the shop does not keep. A size that the printed unit prices contradict,
 * those of the deal and of one pack bought alone, is null.
 */
function packOf(quantity, text, prices, isSet) {
  const [factor, unit] = UNITS[quantity?.unit?.symbol] ?? [];
  if (!unit) return { pack: null, text: '' };
  const times = isSet ? 1 : Math.max(1, Number(quantity.pieces?.from) || 1);
  let sizes = [quantity.size?.from, quantity.size?.to].map((n) => round2((Number(n) || 0) * factor)).filter((n) => n > 0);
  if (unit === 'pcs' && Math.max(...sizes) <= 1) sizes = [Number(PIECES_RX.exec(text)?.[1]) || 1];
  sizes = [...new Set(sizes)].sort((a, b) => a - b);
  if (!sizes.length) return { pack: null, text: '' };
  const pack = { qty: round2(sizes[0] * times), unit };
  const printed = [...text.matchAll(UNIT_PRICE_RX)].flatMap(([, low, high, per]) => [low, high].filter(Boolean).map((p) => ({ price: num(p), per: PER[per.toLowerCase()] ?? { qty: 1, unit: 'pcs' } })))
    .filter(({ per }) => per.unit === unit);
  // "1,95/1 szt. (1,30/1 l)": of a pack in a deal both are printed, and only the second says how much is in it.
  if (printed.length && !printed.some((p) => prices.some((price) => price && agreesWithUnitPrice(price, pack, p.price, p.per)))) return { pack: null, text: '' };
  const each = sizes.map((n) => `${times > 1 ? `${times} x ` : ''}${sizeText({ qty: n, unit })}`).join('/');
  return { pack, text: (unit === 'pcs' && pack.qty === 1) || /\bluz\b/i.test(text) ? '' : each };
}

// ---------------------------------------------------------------------------------------------------
// The name.

/** The kinds listed under the name, each after a ">": "Coca-Cola, Fanta, Sprite". One with another price beside it is not sold at `price`. */
function kindsOf(description, price) {
  const kinds = String(description ?? '').split('\n').filter((line) => line.includes('>')).flatMap((line) => line.slice(line.indexOf('>') + 1).split('>'))
    .filter((kind) => [...kind.replace(/\d+,\d{2}\s*\/.*$/s, '').matchAll(/(?<![\d,])\d{1,3},\d{2}(?!\d)/g)].every((m) => num(m[0]) === price))
    .map((kind) => flat(kind.replace(/\(.*$|\*.*$|;.*$|\d{1,4},\d{2}\s.*$/s, '').replace(/(?<!\p{L})\d{1,4}(?:[,.–-]\d+)*\s*(?:×.*|kg|g|ml|l|szt)(?!\p{L}).*$/su, '').replace(/\s\d{1,3},\d{2}\s*$/, '')))
    .filter((kind) => /\p{L}{2}/u.test(kind));
  return [...new Set(kinds)].join(', ');
}

/** `{ offer }` for one offer of the service, or `{ why }` it cannot be vouched for. */
export function nettoOffer(raw, leaflet) {
  const heading = flat(raw?.heading).replace(/\s*\*+$/, '');
  const text = flat(raw?.description);
  if (OTHER_GOODS_RX.test(heading) || OTHER_GOODS_RX.test(text)) return { why: 'no groceries' };
  const listed = round2(Number(raw?.pricing?.price) || 0);
  if (raw?.pricing?.currency !== 'PLN' || !listed) return { why: 'no price' };
  // "od 4,37/1 l": the price of the cheapest kind only.
  if (/(?<!\p{L})od \d{1,4},\d{2}/iu.test(text)) return { why: 'a price from which the prices start' };

  const days = daysOf(text, warsawDay(new Date(raw.run_from)), warsawDay(new Date(raw.run_till)));
  if (!days) return { why: 'days of its own outside the leaflet' };
  const deal = dealOf(text, listed, raw.quantity?.pieces);
  if (deal.why) return { why: deal.why };
  const before = round2(Number(raw.pricing.pre_price) || 0);
  if (before && deal.single && Math.abs(before - deal.single) > 0.005) return { why: 'two prices before' };
  const single = deal.single || before;
  if (single && single <= deal.price) return { why: 'not below the price before' };

  const kinds = kindsOf(raw.description, listed);
  const brands = brandsIn(heading).length ? [] : brandsIn(kinds);
  // "Napój gazowany" is somebody's: the brands stand among the kinds, or the offer says nothing.
  if (!brands.length && saysLittle({ name: heading })) return { why: 'the name does not say what it is' };
  const { pack, text: size } = packOf(raw.quantity, text, [deal.price, single], deal.isSet);
  const name = [heading, brands.join(', '), size].filter(Boolean).join(' ');

  const percent = Number(PERCENT_RX.exec(text)?.[1]) || 0;
  const limit = LIMIT_RX.exec(text);
  const page = Number(raw.catalog_page) || 0;
  const picture = raw.images?.zoom || raw.images?.view || '';
  const offer = cleanOffer({
    storeId: 'netto',
    name,
    pack,
    price: deal.price,
    singlePrice: single,
    lowest30: lowestOf(LOWEST_RX.exec(text)?.[1]) || (/najni[żz]szej ceny z 30 dni/i.test(text) ? before : 0),
    percent: percent && (!single || Math.abs((1 - deal.price / single) * 100 - percent) <= 1.5) ? percent : 0,
    condition: deal.condition,
    loyalty: APP_RX.test(text) ? 'app' : '',
    limit: limit && (limit[2] !== 'kg' || pack?.qty === 1000) ? Number(limit[1]) : 0,
    kind: 'promo',
    from: days.from,
    to: days.to,
    leaflet: { id: leaflet.id, name: leaflet.name, url: `${NETTO_LEAFLETS_URL}?leafletid=${leaflet.id}&page=${page || 1}`, page },
    source: 'data',
    kinds,
    // A part of the page, with the price on it: not a picture of the product alone.
    picture: { url: picture, page, area: placeOf(picture) },
  });
  return offer ? { offer } : { why: 'rejected by cleanOffer' };
}

/** Which part of its page a picture shows, in shares of the page: its address says so. */
function placeOf(url) {
  const query = URL.canParse(url) ? new URL(url).searchParams : new URLSearchParams();
  const [x, r, y, b] = ['x1r', 'x2r', 'y1r', 'y2r'].map((key) => Number(query.get(key)));
  return r > x && b > y ? { part: { x, y, w: round4(r - x), h: round4(b - y) } } : { part: { x: 0, y: 0, w: 1, h: 1 } };
}

const round4 = (n) => Math.round(n * 1e4) / 1e4;

// ---------------------------------------------------------------------------------------------------
// The service.

/** The answer as data; asked once more when the connection or the server fails. */
async function getJson(url, fetchImpl) {
  for (let attempt = 1; ; attempt += 1) {
    try {
      const data = JSON.parse(await fetchText(url, { fetchImpl }));
      if (!Array.isArray(data)) throw new Error('not a list');
      return data;
    } catch (err) {
      if (/^HTTP 4/.test(err.message) || attempt >= 2) throw new Error(`Netto: ${url}: ${err.message}`);
    }
  }
}

/**
 * The offers of Netto's current leaflets. Throws when the service could not be read whole, so the caller
 * keeps what it had: it never answers with no offers.
 */
export async function readNettoOffers({ now = new Date(), fetchImpl = fetch, log = console.warn } = {}) {
  const catalogs = await getJson(`${API}/catalogs?dealer_id=${DEALER}&order_by=publication_date&offset=0&limit=24`, fetchImpl);
  const leaflets = currentLeaflets(catalogs, now);
  if (!leaflets.length) throw new Error('Netto: no current leaflet on the list');

  const dropped = new Map();
  const offers = [];
  for (const leaflet of leaflets) {
    for (let offset = 0; ; offset += OFFERS_PER_PAGE) {
      const part = await getJson(`${API}/offers?catalog_id=${leaflet.id}&limit=${OFFERS_PER_PAGE}&offset=${offset}`, fetchImpl);
      for (const raw of part) {
        const { offer, why } = nettoOffer(raw, leaflet);
        if (offer) offers.push(offer);
        else dropped.set(why, [...(dropped.get(why) ?? []), `p${raw?.catalog_page} ${flat(raw?.heading)}`]);
      }
      if (part.length < OFFERS_PER_PAGE) break;
    }
  }
  for (const [why, what] of dropped) log(`Netto: left out ${what.length} (${why}): ${what.slice(0, 8).join('; ')}`);
  if (!offers.length) throw new Error('Netto: no offer could be read from the current leaflets');
  return { offers, leaflets };
}

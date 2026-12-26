/**
 * One offer as a chain's own leaflet states it: the shared shape every reader in lib/chains/
 * returns. Facts only (product, price, condition, dates), never the leaflet's pictures or layout.
 *
 * @typedef {Object} ChainOffer
 * @property {string} storeId            'biedronka' | 'lidl' | 'kaufland' | 'auchan' | 'dino' | 'netto'
 * @property {string} name               Polish product name with brand and size, "Sok pomarańczowy Hortex 1 l"
 * @property {string} [ean]              barcode, when the chain gives it
 * @property {{qty:number, unit:'g'|'ml'|'pcs'}|null} pack  what `price` buys ONE of; null when not stated.
 *                                       Loose goods: {1000,'g'} for a price per kilo, {100,'g'} for one per 100 g
 * @property {number} price              zł for one pack once the condition is met; 0 when the leaflet prints no price
 *                                       ("wszystkie ryby mrożone 2+1 gratis")
 * @property {number} singlePrice        zł for one pack without the deal, as printed ("cena przed obniżką / poza
 *                                       promocją / przy zakupie 1 szt."); 0 when not printed. NEVER a unit price ("1 kg = …")
 * @property {number} lowest30           "najniższa cena z 30 dni przed obniżką" per pack; 0 when not printed
 * @property {number} percent            the percentage printed for a plain cut ("28% TANIEJ"); 0 when not printed
 * @property {ChainCondition} condition
 * @property {''|'card'|'app'|'coupon'} loyalty  what the customer must have
 * @property {number} limit              packs a customer may buy at this price; 0 when not printed
 * @property {'promo'|'regular'} kind    'regular': the leaflet itself calls it the (new) regular price, so no promotion
 * @property {string} from               'YYYY-MM-DD', first day (Warsaw)
 * @property {string} to                 'YYYY-MM-DD', last day (Warsaw)
 * @property {{id:string, name:string, url:string, page:number}} leaflet  `url`: the page of the CHAIN's own website a person can open
 * @property {'data'|'pdf'|'ocr'} source how it was read
 * @property {string} brand              the brand, when the chain's data names it apart; '' otherwise
 * @property {string} kinds              flavours or kinds listed under the name, "Pepsi, Mirinda, 7up"
 * @property {{url:string, page:number|null, area:Object|null}|null} picture  where the chain shows the product.
 *                                       For our own cropper only: never sent to a phone
 *
 * @typedef {Object} ChainCondition
 * @property {'none'|'min_qty'|'x_plus_y'|'second_percent'|'second_price'} type
 * @property {number} [qty]      min_qty: packs to buy; x_plus_y: all packs of the set (2+1 → 3)
 * @property {number} [free]     x_plus_y: packs that are free (2+1 → 1)
 * @property {number} [percent]  second_percent: "drugi 60% taniej" → 60
 * @property {number} [price]    second_price: "drugi za 5 zł" → 5
 *
 * A reader leaves out what it cannot vouch for: a missing offer is a gap, a wrong price is a lie.
 */

const STORES = new Set(['biedronka', 'lidl', 'kaufland', 'auchan', 'dino', 'netto']);
const LOYALTY = new Set(['', 'card', 'app', 'coupon']);
const DAY_RX = /^20\d\d-\d\d-\d\d$/;
const MAX_PRICE = 500;

/** The calendar day of a moment in Warsaw, 'YYYY-MM-DD'. */
export const warsawDay = (date) =>
  new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Warsaw', year: 'numeric', month: '2-digit', day: '2-digit' }).format(date);

export const round2 = (n) => Math.round((Number(n) + Number.EPSILON) * 100) / 100;

const money = (n) => (Number.isFinite(Number(n)) && Number(n) > 0 ? round2(n) : 0);

function cleanCondition(raw) {
  const c = raw ?? { type: 'none' };
  const qty = Math.round(Number(c.qty) || 0);
  const free = Math.round(Number(c.free) || 0);
  switch (c.type) {
    case 'none':
      return { type: 'none' };
    case 'min_qty':
      return qty >= 2 && qty <= 24 ? { type: 'min_qty', qty } : null;
    case 'x_plus_y':
      return free >= 1 && qty > free && qty <= 24 ? { type: 'x_plus_y', qty, free } : null;
    case 'second_percent':
      return c.percent > 0 && c.percent <= 100 ? { type: 'second_percent', percent: Math.round(c.percent) } : null;
    case 'second_price':
      return money(c.price) ? { type: 'second_price', price: money(c.price) } : null;
    default:
      return null;
  }
}

/** The offer with its fields checked and rounded, or null when it cannot be trusted as it stands. */
export function cleanOffer(raw) {
  if (!raw || !STORES.has(raw.storeId)) return null;
  const name = String(raw.name ?? '').replace(/\s+/g, ' ').trim();
  if (name.length < 3 || !/\p{L}{3}/u.test(name)) return null;
  if (!DAY_RX.test(raw.from) || !DAY_RX.test(raw.to) || raw.to < raw.from) return null;

  const condition = cleanCondition(raw.condition);
  if (!condition) return null;
  const price = money(raw.price);
  const singlePrice = money(raw.singlePrice);
  if (price > MAX_PRICE || singlePrice > MAX_PRICE) return null;
  const percent = raw.percent > 0 && raw.percent < 90 ? Math.round(raw.percent) : 0;
  // Something to tell the customer: a price, a set deal or a percentage.
  if (!price && condition.type === 'none' && !percent) return null;
  // A deal dearer than the price without it was misread.
  if (price && singlePrice && price > singlePrice + 0.005) return null;

  const pack = raw.pack && raw.pack.qty > 0 && ['g', 'ml', 'pcs'].includes(raw.pack.unit)
    ? { qty: round2(raw.pack.qty), unit: raw.pack.unit }
    : null;
  return {
    storeId: raw.storeId,
    name: name.slice(0, 120),
    ean: /^\d{8,14}$/.test(raw.ean ?? '') ? raw.ean : '',
    pack,
    price,
    singlePrice,
    lowest30: money(raw.lowest30),
    percent,
    condition,
    loyalty: LOYALTY.has(raw.loyalty) ? raw.loyalty : '',
    limit: raw.limit > 0 && raw.limit <= 99 ? Math.round(raw.limit) : 0,
    kind: raw.kind === 'regular' ? 'regular' : 'promo',
    from: raw.from,
    to: raw.to,
    leaflet: {
      id: String(raw.leaflet?.id ?? ''),
      name: String(raw.leaflet?.name ?? '').slice(0, 80),
      url: /^https:\/\//.test(raw.leaflet?.url ?? '') ? raw.leaflet.url : '',
      page: Math.max(0, Math.round(Number(raw.leaflet?.page) || 0)),
    },
    source: ['data', 'pdf', 'ocr'].includes(raw.source) ? raw.source : 'data',
    brand: String(raw.brand ?? '').replace(/\s+/g, ' ').trim().slice(0, 60),
    kinds: String(raw.kinds ?? '').replace(/\s+/g, ' ').trim().slice(0, 160),
    picture: /^https:\/\//.test(raw.picture?.url ?? '')
      ? { url: raw.picture.url, page: raw.picture.page ?? null, area: raw.picture.area ?? null }
      : null,
  };
}

const UNIT_FACTORS = { kg: [1000, 'g'], dag: [10, 'g'], g: [1, 'g'], l: [1000, 'ml'], ml: [1, 'ml'], szt: [1, 'pcs'], rolek: [1, 'pcs'], rolki: [1, 'pcs'] };

const PACK_RX = /(?<![\d.,])(?:(\d{1,2})\s*[x×]\s*)?(\d{1,4}(?:[.,]\d{1,3})?)\s*(kg|dag|g|ml|l|szt|rolek|rolki)(?![\p{L}\d])/giu;

/**
 * Every size a name states: "160 g/180 g" and "825 ml-1000 ml" give two, "750 g + 150 g" the sum,
 * "3x200 ml" the whole pack.
 */
export function packsFromText(text) {
  const packs = [];
  const source = String(text ?? '');
  // On a bag the litres are how much it holds, not how much is sold.
  const bag = /(?<!\p{L})wor(?:ki|ek|eczki|k[óo]w)(?!\p{L})/iu.test(source);
  let end = -1;
  for (const m of source.matchAll(PACK_RX)) {
    const [factor, unit] = UNIT_FACTORS[m[3].toLowerCase()];
    const qty = round2(Number(m[2].replace(',', '.')) * factor * Number(m[1] || 1));
    const last = packs.at(-1);
    if (last && last.unit === unit && /^\s*\+\s*$/.test(source.slice(end, m.index))) last.qty = round2(last.qty + qty);
    else if (qty > 0 && qty <= (unit === 'pcs' ? 1000 : 20_000) && !(bag && unit === 'ml')) packs.push({ qty, unit });
    end = m.index + m[0].length;
  }
  return packs.filter((p, i) => packs.findIndex((q) => q.qty === p.qty && q.unit === p.unit) === i);
}

/** "1,5 l", "10 szt." → the size of the whole pack, or null when none or several are stated. */
export function packFromText(text) {
  const packs = packsFromText(text);
  return packs.length === 1 ? packs[0] : null;
}

/**
 * Whether `price` for `pack` works out to the printed price per `per` (1000 g, 100 g, 1000 ml, 1 pcs).
 * Two readings that agree on this cannot both be wrong, so it is the proof of a price read off a picture.
 */
export function agreesWithUnitPrice(price, pack, unitPrice, per) {
  if (!price || !pack || !unitPrice || !per || per.unit !== pack.unit) return false;
  const computed = (price / pack.qty) * per.qty;
  // Half a grosz of rounding in the price, half a grosz in the unit price.
  // (a whole grosz where the chain rounds up, "0,63 zł/szt." for 19,99 / 32).
  const slack = (0.005 / pack.qty) * per.qty + (per.unit === 'pcs' ? 0.0101 : 0.0051);
  return Math.abs(computed - unitPrice) <= slack;
}

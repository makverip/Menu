/**
 * The catalogue of products: each kept once, with its one clean picture. An offer of a new leaflet is
 * first looked for here; only a product never seen before needs its picture cut out.
 *
 * Two different products under one card is the worse mistake, so everything that makes a product
 * another one has to agree exactly: the brand, the size, the number of packs in a set, the flavour or
 * kind. The rest of the name may differ a little ("Mleko UHT" / "Mleko"), and below SAME_FROM a new card
 * is made.
 */
import { createHash } from 'node:crypto';
import { brandsIn, fold } from './brands.js';

/** A likeness from which two names are one product. */
export const SAME_FROM = 0.85;

/** Words that tell two products of a brand apart: flavours, kinds, fat, processing. Stems, folded. */
const VARIANT_STEMS = `
truskawk malin wisni czeresni jagod borowk porzeczk jezyn zurawin brzoskwin morel ananas mango marakuj banan jablk gruszk sliwk winogron
pomarancz mandaryn cytryn limonk grejpfrut arbuz melon kokos granat aloes kiwi rabarbar owoc tropik egzotyk multiwitamin
wanili czekolad kakao karmel toff orzech pistacj migdal laskow ciastk stracciatell tiramisu kawow cappuccin latte espresso miet mietow miod cynamon piernik marcepan mak makow sernik
naturaln klasyczn oryginaln original classic bialy biale biala czarn zielon czerwon zolt rozow niebiesk
light zero lekk bez slodz niesol solon wedzon gotowan pieczon surow suszon mrozon marynowan kiszon konserwow kwaszon parzon grillow smazon
ostr lagodn pikant paprykow papryk cebulk cebul czosn pieprz ziol bazyli szczypior koper oregano chili chrzan musztard pomidor ogork szpinak brokul grzyb pieczark borowik kurk podgrzyb kapust miesem twarog serem ser szynk
kurczak indyk wolow wieprz jagniec cielec kaczk losos tunczyk pstrag dorsz sledz krewetk karp mintaj
pszenn zytni orkisz gryk owsian kukurydz ryzow sojow migdalow pelnoziarn razow graham durum bezglut laktoz bio ekologiczn eko wegan protein wysokobialk
gazowan niegazowan ziarnist mielon rozpuszczaln kapsul plastr kostk wiork tart plynn proszek zel kolor
spaghetti penne fusilli swiderk wstazk lazank farfalle kokardk nitk muszelk rigate
sensitive aqua fresh men women kids junior duo max
psa kota szczeni kociat dziec
`.split(/\s+/).filter(Boolean).sort((a, b) => b.length - a.length);

/** Words that say nothing about which product it is. */
const EMPTY_WORDS = new Set(('i z ze w we na do o od lub oraz dla po za sm smaku smak smaki rozne rodzaje rodzaj wybrane mix opak opakowanie szt sztuk op ' +
  'gaz niegaz mineral polski polska polskie produkt swiezy swieze swieza nowosc extra').split(' '));

/** Abbreviations the chains use, written out so that two chains' names can meet. */
const LONG_FORMS = new Map(Object.entries({ gaz: 'gazowana', niegaz: 'niegazowana', trusk: 'truskawka', cyt: 'cytryna', czeko: 'czekolada', wolow: 'wolowina', kur: 'kurczak', pomar: 'pomarancza', dekor: 'dekoracyjny' }));

const SIZE_RX = /(?<![\d.,])(?:(\d{1,2})\s*[x×]\s*)?(\d{1,4}(?:[.,]\d{1,3})?)\s*(kg|dag|g|ml|l|szt|rolek|rolki|rolka)\.?(?![\p{L}\d])/giu;
const FACTORS = { kg: [1000, 'g'], dag: [10, 'g'], g: [1, 'g'], l: [1000, 'ml'], ml: [1, 'ml'], szt: [1, 'pcs'], rolek: [1, 'pcs'], rolki: [1, 'pcs'], rolka: [1, 'pcs'] };

/** Names that stand for many products at once: "Wszystkie kawy MK Cafe", "160 g/180 g", "Szynka lub schab". */
const RANGE_RX = /^(?:wszystk|wybran|produkty |artykuly )|\blub\b|\d\s*(?:g|ml|kg|l)\s*[/-]\s*\d/;

const stem = (word) => (word.length <= 4 ? word : word.replace(/(?:owych|owymi|iego|iemu|ymi|imi|ych|ich|ego|emu|owa|owe|owy|ami|ach|iej|ej|ow|om|em|ie|a|e|y|i|o|u)$/, ''));

function variantsOf(words) {
  const found = new Set();
  for (const word of words) {
    if (/^\d+%$/.test(word)) found.add(word);
    const hit = VARIANT_STEMS.find((v) => (v.length <= 3 ? word === v : word.startsWith(v)));
    if (hit) found.add(hit);
  }
  return found;
}

/**
 * What an offer or a product is, in the terms the two are compared in.
 * @param {{name:string, brand?:string, ean?:string, pack?:{qty:number,unit:string}|null, kinds?:string}} item
 */
export function describe(item) {
  const name = String(item.name ?? '');
  const sizes = [...name.matchAll(SIZE_RX)].map((m) => {
    const [factor, unit] = FACTORS[m[3].toLowerCase()];
    return { count: Number(m[1] || 1), each: Math.round(Number(m[2].replace(',', '.')) * factor * 100) / 100, unit };
  });
  const one = sizes.length === 1 ? sizes[0] : null;
  const pack = one ?? (item.pack && sizes.length === 0 ? { count: 1, each: item.pack.qty, unit: item.pack.unit } : null);

  const given = fold(item.brand);
  const named = brandsIn(name).map(fold);
  const known = named.length ? named : brandsIn(item.brand).map(fold);
  const all = known.length || !given ? known : [given];
  const brand = [...new Set(all)].sort().join('+');

  // "3,2%" and "3.2 %" are one word.
  const text = name.replace(SIZE_RX, ' ').replace(/(\d)[.,](\d+)\s*%/g, '$1$2%').replace(/(\d)\s+%/g, '$1%');
  const brandWords = new Set(brand.split(/[+ ]/));
  const words = fold(text).split(' ').map((w) => LONG_FORMS.get(w) ?? w)
    .filter((w) => w && !brandWords.has(w) && !EMPTY_WORDS.has(w));
  const kinds = fold(item.kinds).split(' ').filter((w) => w && !EMPTY_WORDS.has(w));
  return {
    ean: String(item.ean ?? ''),
    brand,
    pack,
    words: [...new Set(words.map(stem))],
    variants: variantsOf(words),
    kinds: variantsOf(kinds),
    range: RANGE_RX.test(fold(name).replace(/ (?=%)/g, '')) || RANGE_RX.test(name.toLowerCase()) || /\bmix\b/i.test(name),
    /** The leaflet lists several kinds under one price: which one is on the picture is not said. */
    listed: kinds.length > 0,
  };
}

const trigrams = (word) => {
  const padded = `  ${word} `;
  const out = new Set();
  for (let i = 0; i + 3 <= padded.length; i += 1) out.add(padded.slice(i, i + 3));
  return out;
};

function likeness(a, b) {
  if (a === b) return 1;
  const [ta, tb] = [trigrams(a), trigrams(b)];
  let common = 0;
  for (const t of ta) if (tb.has(t)) common += 1;
  const dice = (2 * common) / (ta.size + tb.size);
  return dice >= 0.6 ? dice : 0;
}

/** Share of the words the two names have in common, 0..1, the longer words weighing more. */
function wordsInCommon(a, b) {
  if (!a.length || !b.length) return 0;
  const weight = (w) => Math.min(8, Math.max(2, w.length));
  const oneWay = (from, to) => {
    let sum = 0;
    let all = 0;
    for (const w of from) {
      sum += weight(w) * Math.max(...to.map((t) => likeness(w, t)));
      all += weight(w);
    }
    return sum / all;
  };
  return (oneWay(a, b) + oneWay(b, a)) / 2;
}

/** "Napój gazowany, 2 l" with no brand: whose drink it is was not read, so it is like nothing else. */
const SAYS_LITTLE = new Set('napoj napoje gazowan niegazowan energetyczn owocow bezalkoholow woda wody sok soki piwo piwa karma wszystk kosmetyk zestaw kwiat produkt przysmak'.split(' '));

const vague = (what) => !what.brand && what.words.every((w) => SAYS_LITTLE.has(w));

/** Whether a name leaves open what the product is: "Napój gazowany, 2 l", "Wszystkie polskie". */
export const saysLittle = (item) => vague(describe(item));

const sameSet = (a, b) => a.size === b.size && [...a].every((x) => b.has(x));

/** How sure it is that two descriptions are of one product, 0..1. */
export function confidence(a, b) {
  if (a.ean && b.ean) return a.ean === b.ean ? 1 : 0;
  if (a.brand !== b.brand) return 0;
  if (a.range !== b.range || a.listed !== b.listed) return 0;
  if (!sameSet(a.variants, b.variants) || !sameSet(a.kinds, b.kinds)) return 0;
  if (a.pack && b.pack) {
    if (a.pack.unit !== b.pack.unit || a.pack.count !== b.pack.count || Math.abs(a.pack.each - b.pack.each) > 0.01) return 0;
  }
  if (vague(a)) return 0;
  const score = a.words.length || b.words.length ? wordsInCommon(a.words, b.words) : 1;
  // A size only one of them states, or no brand on either: likely, never certain enough unless the names are the same.
  const unsure = Boolean(a.pack) !== Boolean(b.pack) || (!a.brand && score < 0.97);
  return Math.round(Math.min(score, unsure ? 0.8 : 1) * 1000) / 1000;
}

/** An address for the product that stays the same from one leaflet to the next. */
export function productId(what) {
  const key = what.ean
    ? `ean:${what.ean}`
    : [what.brand, [...what.words].sort().join(' '), [...what.variants].sort().join(' '), [...what.kinds].sort().join(' '),
      what.pack ? `${what.pack.count}x${what.pack.each}${what.pack.unit}` : '', what.range ? 'range' : ''].join('|');
  return `p${createHash('sha1').update(key).digest('hex').slice(0, 14)}`;
}

/** The catalogue in memory, searched by brand and size before any names are compared. */
export class ProductCatalog {
  /** @param {{id:string,name:string,brand?:string,ean?:string,pack?:Object|null,kinds?:string,photo?:string}[]} products */
  constructor(products = []) {
    this.products = new Map();
    this.shelves = new Map();
    this.byEan = new Map();
    /** ids of the products that are new or differ from what the catalogue was made of. */
    this.changed = new Set();
    for (const p of products) this.#put(p);
  }

  #put(product) {
    const what = describe(product);
    this.products.set(product.id, product);
    if (what.ean) this.byEan.set(what.ean, product.id);
    if (!this.shelves.has(what.brand)) this.shelves.set(what.brand, []);
    this.shelves.get(what.brand).push({ id: product.id, what });
  }

  /** The product the offer is for and how sure that is, or null when it is not in the catalogue. */
  find(offer) {
    const what = describe(offer);
    if (what.ean && this.byEan.has(what.ean)) return { product: this.products.get(this.byEan.get(what.ean)), confidence: 1 };
    let best = null;
    for (const entry of this.shelves.get(what.brand) ?? []) {
      const sure = confidence(what, entry.what);
      if (sure >= SAME_FROM && sure > (best?.confidence ?? 0)) best = { product: this.products.get(entry.id), confidence: sure };
    }
    return best;
  }

  /** Links an offer to its product, making a new card when none is certain enough. */
  link(offer, now = new Date()) {
    const found = this.find(offer);
    const day = now.toISOString().slice(0, 10);
    if (found) {
      // Told to the server once a week, not on every reading.
      if (Date.parse(day) - (Date.parse(found.product.seenAt) || 0) >= 7 * 86_400_000) {
        found.product.seenAt = day;
        this.changed.add(found.product.id);
      }
      if (!found.product.ean && offer.ean) {
        found.product.ean = offer.ean;
        this.changed.add(found.product.id);
        this.byEan.set(offer.ean, found.product.id);
      }
      return { product: found.product, confidence: found.confidence, isNew: false };
    }
    const what = describe(offer);
    let id = productId(what);
    // The same words but not surely the same product: a card of its own.
    for (let n = 2; this.products.has(id); n += 1) id = `${productId(what)}${n}`;
    const product = {
      id,
      name: offer.name,
      brand: offer.brand || brandsIn(offer.name).join(' '),
      ean: offer.ean || '',
      pack: offer.pack ?? null,
      kinds: offer.kinds || '',
      photo: '',
      photoFrom: '',
      addedAt: day,
      seenAt: day,
    };
    this.#put(product);
    this.changed.add(product.id);
    return { product, confidence: 1, isNew: true };
  }

  /** Notes how the attempt to get a picture of the product ended: 'ok' or 'no'. */
  setPhoto(id, photo, from) {
    Object.assign(this.products.get(id), { photo, photoFrom: from });
    this.changed.add(id);
  }

  toJSON() {
    return [...this.products.values()];
  }
}

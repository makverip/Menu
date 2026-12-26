/**
 * What the server keeps of the chains' offers, and the switches that take a chain off the air.
 *
 *   products   id → the product, once: name, brand, size, whether it has a clean picture and whose
 *   offers     chain → its current offers, each linked to a product by productId
 *   photos     product id → the cut-out picture (WebP), and the chain whose material it was cut from
 *   leaflet photos   offer's photo id → the fragment of the leaflet that shows the offer (WebP)
 *   revision   chain → a short print of its current offers, by which a phone sees that they are new ones
 *   switches   chain → { offers, photos }; read afresh all the time, so a flip works within a minute
 *
 * `photos` says which pictures of a chain are shown: "leaflet" (fragments of its leaflet, else cut-outs),
 * "cutout" (cut-out products only) or "off". A chain that objects to its leaflet being shown is moved to
 * "cutout": the fragments are no longer named or served, and are forgotten by themselves in two months.
 */
import { createHash } from 'node:crypto';
import { cleanOffer } from './offer.js';
import { toPromos } from './to-promos.js';
import { warsawToday } from '../promo-mechanics.js';

/** Chains the app knows, and those we read. Kaufland's site shows its leaflet only past a captcha. */
export const CHAINS = ['biedronka', 'lidl', 'kaufland', 'auchan', 'dino'];
export const READ_CHAINS = ['biedronka', 'lidl', 'auchan', 'dino'];

/** They always have a leaflet out: finding none of the day means that we missed it, not that there is none. */
const ALWAYS_WITH_LEAFLET = new Set(['auchan']);

/** Where a person finds each chain's leaflets, for when we have none of its offers. */
export const LEAFLET_PAGES = {
  biedronka: 'https://www.biedronka.pl/pl/gazetki',
  lidl: 'https://www.lidl.pl/c/nasze-gazetki/s10008614',
  kaufland: 'https://www.kaufland.pl/',
  auchan: 'https://www.auchan.pl/pl/gazetki',
  dino: 'https://marketdino.pl/gazetki/lista/standard',
};

export const KEYS = {
  switches: 'spizarnia:chain_switches_v1',
  products: 'spizarnia:products_v1',
  offers: (storeId) => `spizarnia:chain_offers_v1:${storeId}`,
  revision: (storeId) => `spizarnia:chain_revision_v1:${storeId}`,
  photo: (productId) => `spizarnia:product_photo_v1:${productId}`,
  leafletPhoto: (id) => `spizarnia:leaflet_photo_v1:${id}`,
};

const DAY = 24 * 60 * 60;
/** Leaflets run up to two weeks; a chain nobody managed to read for so long has nothing to say. */
const OFFERS_TTL_SECONDS = 16 * DAY;
const PHOTO_TTL_SECONDS = 200 * DAY;
const LEAFLET_PHOTO_TTL_SECONDS = 60 * DAY;
const FORGET_AFTER_DAYS = 180;
/** A page of the catalogue: an answer of the server may not be larger than 4.5 MB. */
const PRODUCTS_PER_PAGE = 5_000;
/** Without a successful reading for so long, "no offers" would be a claim nobody can make. */
const STALE_AFTER_MS = 5 * DAY * 1000;
/** How long one server instance trusts the switches it read. */
export const SWITCHES_FRESH_MS = 15_000;
const OFFERS_FRESH_MS = 60_000;

const MAX_OFFERS = 2_500;
const MAX_PRODUCTS_PER_PUSH = 1_000;
const MAX_PHOTOS_PER_PUSH = 60;
export const MAX_PHOTO_BYTES = 60_000;
const PRODUCT_ID_RX = /^p[0-9a-f]{14}\d{0,3}$/;
const LEAFLET_PHOTO_ID_RX = /^l[0-9a-f]{14}$/;

const parsed = (value) => {
  if (value == null) return null;
  if (typeof value === 'object') return value;
  try {
    return JSON.parse(value);
  } catch {
    return null;
  }
};

/** Which pictures of a chain are shown. */
export const PHOTO_MODES = ['leaflet', 'cutout', 'off'];

const DEFAULT_SWITCH = { offers: true, photos: 'leaflet' };

const isSetting = (what, value) => (what === 'offers' ? typeof value === 'boolean' : what === 'photos' && PHOTO_MODES.includes(value));

/** Every chain's switches; whatever is not plainly set stands at its default. */
export function readSwitches(raw) {
  const stored = parsed(raw) ?? {};
  return Object.fromEntries(CHAINS.map((id) => [id, {
    offers: isSetting('offers', stored[id]?.offers) ? stored[id].offers : DEFAULT_SWITCH.offers,
    photos: isSetting('photos', stored[id]?.photos) ? stored[id].photos : DEFAULT_SWITCH.photos,
  }]));
}

/** `now` with the wanted changes, or null when the request names no known chain and switch. */
export function changeSwitches(now, wanted) {
  if (!wanted || typeof wanted !== 'object' || Array.isArray(wanted)) return null;
  const next = structuredClone(now);
  let changed = 0;
  for (const [id, change] of Object.entries(wanted)) {
    if (!CHAINS.includes(id) || !change || typeof change !== 'object') return null;
    for (const [what, value] of Object.entries(change)) {
      if (!isSetting(what, value)) return null;
      next[id][what] = value;
      changed += 1;
    }
  }
  return changed ? next : null;
}

/**
 * The switches and the chains' revisions as one short word: a phone that finds another word than last
 * time fetches the offers anew.
 */
const changesMark = (switches, revisions) =>
  [...CHAINS.map((id) => `${id[0]}${Number(switches[id].offers)}${switches[id].photos[0]}`), ...READ_CHAINS.map((id) => `-${revisions[id] ?? ''}`)].join('');

/** Another one only when the offers themselves are others: a leaflet read again unchanged is no news. Starts with a letter, or the Redis client may take it for a number. */
const revisionOf = ({ offers, photos, leafletUrl }) =>
  `r${createHash('sha256').update(JSON.stringify([offers, Object.entries(photos).sort(([a], [b]) => (a < b ? -1 : 1)), leafletUrl])).digest('hex').slice(0, 10)}`;

/** A chain taken off altogether has no pictures on the air either. */
const showsCutouts = (switches, storeId) => Boolean(switches[storeId]?.offers && switches[storeId].photos !== 'off');
const showsLeaflet = (switches, storeId) => Boolean(switches[storeId]?.offers && switches[storeId].photos === 'leaflet');

const isoDay = (now) => {
  const { year, month, day } = warsawToday(now);
  return `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
};

/** "Od 28.12" for an offer that has not started, else "Do 30.12". */
export function validLabel(row, today) {
  const dayMonth = (d) => `${d.slice(8, 10)}.${d.slice(5, 7)}`;
  return row.startsAt > today ? `Od ${dayMonth(row.startsAt)}` : `Do ${dayMonth(row.endsAt)}`;
}

const text = (value, max) => String(value ?? '').replace(/\s+/g, ' ').trim().slice(0, max);

/** A pushed chain reading as it may be stored: every offer checked again, no address of the chain's pictures kept. */
export function sanitizeReading(body, now = new Date()) {
  if (!READ_CHAINS.includes(body?.storeId) || !Array.isArray(body.offers) || body.offers.length > MAX_OFFERS) return null;
  const offers = body.offers.map((raw) => {
    const offer = cleanOffer(raw);
    if (!offer || offer.storeId !== body.storeId) return null;
    const { picture, source, ...kept } = offer;
    return {
      ...kept,
      productId: PRODUCT_ID_RX.test(raw.productId ?? '') ? raw.productId : '',
      leafletPhoto: LEAFLET_PHOTO_ID_RX.test(raw.leafletPhoto ?? '') ? raw.leafletPhoto : '',
      box: /^\d+(?:-\d+){3}$/.test(raw.box ?? '') ? raw.box : '',
    };
  }).filter(Boolean);
  return {
    storeId: body.storeId,
    readAt: now.toISOString(),
    leafletUrl: /^https:\/\//.test(body.leafletUrl ?? '') ? body.leafletUrl.slice(0, 300) : '',
    offers,
  };
}

/** A pushed product as it may be stored, or null. */
export function sanitizeProduct(raw) {
  if (!PRODUCT_ID_RX.test(raw?.id ?? '') || text(raw.name, 120).length < 3) return null;
  const pack = raw.pack && raw.pack.qty > 0 && ['g', 'ml', 'pcs'].includes(raw.pack.unit) ? { qty: Number(raw.pack.qty), unit: raw.pack.unit } : null;
  const day = (d) => (/^20\d\d-\d\d-\d\d$/.test(d ?? '') ? d : '');
  return {
    id: raw.id,
    name: text(raw.name, 120),
    brand: text(raw.brand, 60),
    ean: /^\d{8,14}$/.test(raw.ean ?? '') ? raw.ean : '',
    pack,
    kinds: text(raw.kinds, 160),
    // '' none yet, 'ok' stored, 'no' none could be cut out cleanly.
    photo: ['ok', 'no'].includes(raw.photo) ? raw.photo : '',
    photoFrom: READ_CHAINS.includes(raw.photoFrom) ? raw.photoFrom : '',
    addedAt: day(raw.addedAt),
    seenAt: day(raw.seenAt),
  };
}

/** The bytes of a pushed picture when it is a WebP small enough, or null. */
export function webpBytes(base64) {
  if (typeof base64 !== 'string' || base64.length > MAX_PHOTO_BYTES * 1.4) return null;
  const bytes = Buffer.from(base64, 'base64');
  const isWebp = bytes.length > 100 && bytes.length <= MAX_PHOTO_BYTES && bytes.toString('latin1', 0, 4) === 'RIFF' && bytes.toString('latin1', 8, 12) === 'WEBP';
  return isWebp ? bytes : null;
}

/** Where a picture is kept, for how long and when it is shown, by the kind of its id. */
function photoPlace(id) {
  if (PRODUCT_ID_RX.test(id ?? '')) return { key: KEYS.photo(id), ttl: PHOTO_TTL_SECONDS, isShown: showsCutouts };
  if (LEAFLET_PHOTO_ID_RX.test(id ?? '')) return { key: KEYS.leafletPhoto(id), ttl: LEAFLET_PHOTO_TTL_SECONDS, isShown: showsLeaflet };
  return null;
}

export class ChainFeed {
  /** @param {{redis:Object, photoUrl:(id:string)=>string, now?:()=>Date}} options */
  constructor({ redis, photoUrl, now = () => new Date() }) {
    this.redis = redis;
    this.photoUrl = photoUrl;
    this.now = now;
    this.switchesCopy = null;
    this.offersCopy = null;
    this.revisionsCopy = null;
    this.photos = new Map();
  }

  async switches() {
    const at = this.now().getTime();
    if (this.switchesCopy && at - this.switchesCopy.at < SWITCHES_FRESH_MS) return this.switchesCopy.value;
    const value = readSwitches(await this.redis.get(KEYS.switches));
    this.switchesCopy = { at, value };
    return value;
  }

  async setSwitches(wanted) {
    const next = changeSwitches(readSwitches(await this.redis.get(KEYS.switches)), wanted);
    if (!next) return null;
    await this.redis.set(KEYS.switches, JSON.stringify(next));
    this.switchesCopy = { at: this.now().getTime(), value: next };
    return next;
  }

  /** Every chain's rows with the products they belong to, read again at most once a minute. */
  async #readings() {
    const at = this.now().getTime();
    if (this.offersCopy && at - this.offersCopy.at < OFFERS_FRESH_MS) return this.offersCopy.value;
    const readings = new Map();
    const stored = await Promise.all(READ_CHAINS.map((id) => this.redis.get(KEYS.offers(id))));
    READ_CHAINS.forEach((id, i) => {
      const reading = parsed(stored[i]);
      if (!reading || !Array.isArray(reading.offers)) return;
      const photos = reading.photos ?? {};
      readings.set(id, {
        readAt: reading.readAt,
        leafletUrl: reading.leafletUrl,
        revision: reading.revision ?? '',
        rows: toPromos(reading.offers).map((row) => ({ ...row, photoFrom: photos[row.productId] ?? '' })),
      });
    });
    this.offersCopy = { at, value: readings };
    return readings;
  }

  /** The word a phone compares with the one it was given with its offers (see changesMark). */
  async mark() {
    const [switches, revisions] = await Promise.all([this.switches(), this.#revisions()]);
    return changesMark(switches, revisions);
  }

  /** Kept beside the offers, so that a phone's short question does not read them all. */
  async #revisions() {
    const at = this.now().getTime();
    if (this.revisionsCopy && at - this.revisionsCopy.at < SWITCHES_FRESH_MS) return this.revisionsCopy.value;
    const stored = await this.redis.mget(...READ_CHAINS.map(KEYS.revision));
    const value = Object.fromEntries(READ_CHAINS.map((id, i) => [id, stored[i] ?? '']));
    this.revisionsCopy = { at, value };
    return value;
  }

  /** What the app is told: the offers that have not ended, and how each chain stands. */
  async current() {
    const now = this.now();
    const today = isoDay(now);
    const [switches, readings] = await Promise.all([this.switches(), this.#readings()]);
    const promos = [];
    const stores = CHAINS.map((storeId) => {
      if (!switches[storeId].offers) return { storeId, status: 'off', readAt: '', leafletUrl: '' };
      const reading = readings.get(storeId);
      if (!reading) return { storeId, status: 'unavailable', readAt: '', leafletUrl: LEAFLET_PAGES[storeId] };
      const rows = reading.rows.filter((row) => row.endsAt >= today);
      for (const { photoFrom, leafletPhoto, ...row } of rows) {
        const cutout = photoFrom && showsCutouts(switches, photoFrom) ? row.productId : '';
        const shown = (showsLeaflet(switches, storeId) && leafletPhoto) || cutout;
        promos.push({ ...row, validLabel: validLabel(row, today), imageUrl: shown ? this.photoUrl(shown) : '' });
      }
      const isStale = now.getTime() - Date.parse(reading.readAt) > STALE_AFTER_MS;
      const status = rows.length ? 'ok' : isStale || ALWAYS_WITH_LEAFLET.has(storeId) ? 'unavailable' : 'empty';
      return { storeId, status, readAt: reading.readAt, leafletUrl: reading.leafletUrl };
    });
    // Of the very offers sent, not of newer ones this instance has not read yet: the phone would miss those.
    const revisions = Object.fromEntries([...readings].map(([id, reading]) => [id, reading.revision]));
    return { promos, stores, mark: changesMark(switches, revisions) };
  }

  /** One chain's new offers. They take the place of its old ones; the other chains are not touched. */
  async saveReading(body) {
    const reading = sanitizeReading(body, this.now());
    if (!reading) return null;
    reading.photos = await this.#photoOwners(reading.offers.map((o) => o.productId));
    reading.revision = revisionOf(reading);
    await this.redis.set(KEYS.offers(reading.storeId), JSON.stringify(reading), { ex: OFFERS_TTL_SECONDS });
    // After the offers: a phone told of new ones must find them.
    await this.redis.set(KEYS.revision(reading.storeId), reading.revision, { ex: OFFERS_TTL_SECONDS });
    this.offersCopy = null;
    this.revisionsCopy = null;
    return reading.offers.length;
  }

  /** product id → the chain its picture is from, for the products that have one. */
  async #photoOwners(ids) {
    const wanted = [...new Set(ids.filter(Boolean))];
    if (!wanted.length) return {};
    const found = await this.redis.hmget(KEYS.products, ...wanted);
    const owners = {};
    wanted.forEach((id, i) => {
      const product = parsed(Array.isArray(found) ? found[i] : found?.[id]);
      if (product?.photo === 'ok' && product.photoFrom) owners[id] = product.photoFrom;
    });
    return owners;
  }

  /** The catalogue. Products no leaflet has carried for half a year are let go, so it stays a size that can be sent. */
  async #allProducts() {
    const all = (await this.redis.hgetall(KEYS.products)) ?? {};
    const oldest = new Date(this.now().getTime() - FORGET_AFTER_DAYS * DAY * 1000).toISOString().slice(0, 10);
    const products = Object.values(all).map(parsed).filter(Boolean);
    const gone = products.filter((p) => p.seenAt && p.seenAt < oldest).map((p) => p.id);
    if (gone.length) await this.redis.hdel(KEYS.products, ...gone);
    return products.filter((p) => !gone.includes(p.id));
  }

  /** The catalogue from the product after `after` on, a page at a time; `next` is '' on the last one. */
  async products(after = '') {
    const rest = (await this.#allProducts()).sort((a, b) => (a.id < b.id ? -1 : 1)).filter((p) => p.id > after);
    const products = rest.slice(0, PRODUCTS_PER_PAGE);
    return { products, next: rest.length > products.length ? products.at(-1).id : '' };
  }

  async saveProducts(list) {
    if (!Array.isArray(list) || list.length > MAX_PRODUCTS_PER_PUSH) return null;
    const kept = list.map(sanitizeProduct).filter(Boolean);
    if (kept.length) await this.redis.hset(KEYS.products, Object.fromEntries(kept.map((p) => [p.id, JSON.stringify(p)])));
    return kept.length;
  }

  /** The leaflet photos the stored offers name: the workflow makes and sends only the others. */
  async leafletPhotoIds() {
    const stored = await Promise.all(READ_CHAINS.map((id) => this.redis.get(KEYS.offers(id))));
    return [...new Set(stored.flatMap((raw) => (parsed(raw)?.offers ?? []).map((o) => o.leafletPhoto)).filter(Boolean))];
  }

  /** @param {{id:string, from:string, webp:string}[]} list cut-outs by product id, leaflet photos by their own */
  async savePhotos(list) {
    if (!Array.isArray(list) || list.length > MAX_PHOTOS_PER_PUSH) return null;
    let kept = 0;
    for (const photo of list) {
      const bytes = webpBytes(photo?.webp);
      const place = photoPlace(photo?.id);
      if (!bytes || !place || !READ_CHAINS.includes(photo.from)) continue;
      await this.redis.set(place.key, JSON.stringify({ from: photo.from, webp: bytes.toString('base64') }), { ex: place.ttl });
      this.photos.delete(photo.id);
      kept += 1;
    }
    return kept;
  }

  /** A picture, or null when there is none or the chain it is from has such pictures switched off. */
  async photo(id) {
    const place = photoPlace(id);
    if (!place) return null;
    let photo = this.photos.get(id);
    if (!photo) {
      const stored = parsed(await this.redis.get(place.key));
      const bytes = webpBytes(stored?.webp);
      if (!bytes) return null;
      photo = { from: stored.from, bytes };
      if (this.photos.size >= 400) this.photos.delete(this.photos.keys().next().value);
      this.photos.set(id, photo);
    }
    const switches = await this.switches();
    return place.isShown(switches, photo.from) ? photo.bytes : null;
  }
}

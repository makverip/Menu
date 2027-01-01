/**
 * The picture of each offer straight from its chain's leaflet: the fragment of the page with the package
 * and its price, or what the chain itself publishes with the offer (a photo of the product from Dino and
 * Kaufland, the part of its page from Netto). Shown while the chain's pictures stand at "leaflet"; the
 * cut-out products take their place when they are switched to "cutout".
 */
import { createHash } from 'node:crypto';
import sharp from 'sharp';
import { MAX_PHOTO_BYTES } from '../../lib/chains/feed.js';
import { fetchBytes } from '../../lib/chains/http.js';
import { findBoxes, loadPage } from './biedronka-ocr.mjs';
import { cutFragment, fragmentsBeside, fragmentsOf, fragmentsOfTiles, tilesOf } from './leaflet-crop.mjs';
import { createPageReader, hullOf, isTiled, placesOf, placesOnTiles } from './lidl-page.mjs';

/** Raised when the pictures get better, so that the ones already sent are made again. */
const VERSION = 2;

/** The same offer has the same id in every run, so a picture is made and sent once. */
export function leafletPhotoId(offer) {
  const key = [VERSION, offer.storeId, offer.leaflet.id, offer.leaflet.page, offer.box, offer.picture?.url ?? '', offer.name, offer.price].join('|');
  return `l${createHash('sha1').update(key).digest('hex').slice(0, 14)}`;
}

/** A picture the chain itself publishes with the offer, on white where it has no ground. */
async function ownPhoto(bytes) {
  // Kaufland gives an empty white picture for a product it has no photo of.
  const { channels } = await sharp(await sharp(bytes).flatten({ background: '#fff' }).png().toBuffer()).stats();
  if (channels.every((c) => c.stdev < 1)) return null;
  let webp;
  for (const [side, quality] of [[480, 80], [480, 65], [400, 55], [320, 45]]) {
    webp = await sharp(bytes).flatten({ background: '#fff' }).resize(side, side, { fit: 'inside', withoutEnlargement: true }).webp({ quality, effort: 5 }).toBuffer();
    if (webp.length <= MAX_PHOTO_BYTES) return webp;
  }
  return null;
}

const groupBy = (list, keyOf) => {
  const groups = new Map();
  for (const item of list) {
    const key = keyOf(item);
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key).push(item);
  }
  return groups;
};

/** Cuts `boxes` (offer → fragment) out of a page and hands them on. */
async function cutAll(bytes, fragments, onPhoto) {
  for (const [offer, box] of fragments) {
    const webp = await cutFragment(bytes, box);
    if (webp) await onPhoto(offer, webp);
  }
}

async function fromOwnPhotos(offers, { onPhoto, log, fetchPicture }) {
  for (const [url, same] of groupBy(offers, (o) => o.picture.url)) {
    try {
      const webp = await ownPhoto(await fetchPicture(url));
      if (!webp) log(`photo of ${same[0].name}: an empty picture`);
      else for (const offer of same) await onPhoto(offer, webp);
    } catch (err) {
      log(`photo of ${same[0].name}: ${err.message}`);
    }
  }
}

/** The price boxes a Biedronka page shows are found by their colour, so every neighbour is known. */
async function fromBiedronkaPages(offers, { onPhoto, log, fetchPicture }) {
  for (const [url, onPage] of groupBy(offers, (o) => o.picture.url)) {
    try {
      const bytes = await fetchPicture(url);
      const page = await loadPage(bytes);
      const placed = onPage.map((offer) => ({ id: offer, box: hullOf([offer.picture.area.box, offer.picture.area.words]), opens: 'round' }));
      const touches = (a, b) => a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h;
      const boxes = findBoxes(page).groups.map((g) => hullOf([g.price, ...g.boxes].filter(Boolean)));
      const others = boxes.filter((box) => !placed.some((p) => touches(p.box, box)));
      await cutAll(bytes, await fragmentsOf(bytes, placed, others), onPhoto);
    } catch (err) {
      log(`page ${url}: ${err.message}`);
    }
  }
}

/** The reader of Auchan's pages found every price box, so every neighbour is known. */
async function fromAuchanPages(offers, { onPhoto, log, fetchPicture }) {
  for (const [url, onPage] of groupBy(offers, (o) => o.picture.url)) {
    try {
      const bytes = await fetchPicture(url);
      const placed = onPage.map((offer) => ({ id: offer, price: offer.picture.area.box, words: offer.picture.area.words }));
      const isOwn = (box) => placed.some(({ price }) => price.x === box.x && price.y === box.y);
      await cutAll(bytes, await fragmentsBeside(bytes, placed, onPage[0].picture.area.others.filter((box) => !isOwn(box))), onPhoto);
    } catch (err) {
      log(`page ${url}: ${err.message}`);
    }
  }
}

async function onPage(bytes, wanted, words, size) {
  const { places, others } = placesOf(wanted, words, size);
  // Alone on its page a product stands under its words, large.
  const opens = wanted.length === 1 && !others.length ? 'round' : 'up';
  return fragmentsOf(bytes, wanted.map((offer, i) => ({ id: offer, box: places[i], opens })).filter((p) => p.box), others);
}

async function onTiles(bytes, wanted, words, size) {
  const tiles = await tilesOf(bytes);
  const { places, others } = placesOnTiles(wanted, words, size, tiles);
  return fragmentsOfTiles(bytes, tiles, wanted.flatMap((offer, i) => (places[i] ? [{ id: offer, ...places[i] }] : [])), others);
}

/** Lidl shows a product first alone on a page of its own, then among others on the next: looked for on both. */
async function fromLidlPages(offers, { onPhoto, log, fetchPicture, pagesOf, cacheDir, openReader }) {
  const reader = await openReader({ cacheDir });
  try {
    for (const [leafletId, ofLeaflet] of groupBy(offers, (o) => o.leaflet.id)) {
      const urls = pagesOf[leafletId] ?? [];
      const byPage = groupBy(ofLeaflet, (o) => o.leaflet.page);
      // Offers still to be found on the page after their own, each with the fragment to fall back on, if any.
      let left = new Map();
      for (let no = 1; no <= urls.length + 1; no += 1) {
        const before = left;
        left = new Map();
        const own = byPage.get(no) ?? [];
        const again = [...before.keys()].map((offer) => ({ ...offer, onOtherPage: true, original: offer }));
        const found = new Set();
        const fallBack = async () => {
          for (const [offer, spare] of before) if (spare && !found.has(offer)) await cutAll(spare.bytes, [[offer, spare.box]], onPhoto);
        };
        if (no > urls.length || !(own.length + again.length)) {
          await fallBack();
          continue;
        }
        try {
          const wanted = [...own, ...again];
          const bytes = await fetchPicture(urls[no - 1]);
          const words = await reader.wordsOf(bytes);
          const size = await sharp(bytes).metadata();
          const fragments = await (isTiled(words) ? onTiles : onPage)(bytes, wanted, words, size);
          for (const [offer, box] of fragments) {
            if (box.isAround && !offer.onOtherPage) left.set(offer, { bytes, box });
            else if (!box.isAround || !before.get(offer.original)) {
              await cutAll(bytes, [[offer.original ?? offer, box]], onPhoto);
              found.add(offer.original);
            }
          }
          for (const offer of own) if (!fragments.has(offer)) left.set(offer, null);
        } catch (err) {
          log(`Lidl ${leafletId} page ${no}: ${err.message}`);
        }
        await fallBack();
      }
    }
  } finally {
    await reader.close();
  }
}

/**
 * Makes the pictures of `offers`; one that cannot be made is left out and the app shows its own drawing.
 * @param {{storeId:string, leaflet:Object, picture:Object|null, name:string, price:number}[]} offers
 * @param {{onPhoto:(offer:Object, webp:Buffer)=>Promise<void>|void, pagesOf?:Object<string,string[]>, cacheDir?:string,
 *   log?:Function, fetchPicture?:(url:string)=>Promise<Buffer>, openReader?:typeof createPageReader}} options
 *   `pagesOf`: Lidl's leaflet id → its page pictures; `openReader`: what reads the words of those pages
 */
export async function makeLeafletPhotos(offers, { onPhoto, pagesOf = {}, cacheDir, log = () => {}, fetchPicture = (url) => fetchBytes(url), openReader = createPageReader }) {
  const options = { onPhoto, pagesOf, cacheDir, log, fetchPicture, openReader };
  const own = offers.filter((o) => o.picture && (!o.picture.area || o.picture.area.part));
  const biedronka = offers.filter((o) => o.storeId === 'biedronka' && o.picture?.area);
  const auchan = offers.filter((o) => o.storeId === 'auchan' && o.picture?.area);
  const lidl = offers.filter((o) => o.storeId === 'lidl');
  // Different sites: they do not wait for each other.
  await Promise.all([own.length && fromOwnPhotos(own, options), biedronka.length && fromBiedronkaPages(biedronka, options), auchan.length && fromAuchanPages(auchan, options), lidl.length && fromLidlPages(lidl, options)]);
}

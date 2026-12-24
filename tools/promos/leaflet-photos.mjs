/**
 * The picture of each offer straight from its chain's leaflet: the fragment of the page with the package
 * and its price, or the photo the chain itself publishes with the offer (Dino). Shown while the chain's
 * pictures stand at "leaflet"; the cut-out products take their place when they are switched to "cutout".
 */
import { createHash } from 'node:crypto';
import sharp from 'sharp';
import { MAX_PHOTO_BYTES } from '../../lib/chains/feed.js';
import { fetchBytes } from '../../lib/chains/http.js';
import { findBoxes, loadPage } from './biedronka-ocr.mjs';
import { cutFragment, fragmentsOf } from './leaflet-crop.mjs';
import { createPageReader, hullOf, placesOf } from './lidl-page.mjs';

/** Raised when the pictures get better, so that the ones already sent are made again. */
const VERSION = 1;

/** The same offer has the same id in every run, so a picture is made and sent once. */
export function leafletPhotoId(offer) {
  const key = [VERSION, offer.storeId, offer.leaflet.id, offer.leaflet.page, offer.box, offer.picture?.url ?? '', offer.name, offer.price].join('|');
  return `l${createHash('sha1').update(key).digest('hex').slice(0, 14)}`;
}

/** A chain's own product photo, on white where it has no ground. */
async function ownPhoto(bytes) {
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
      if (webp) for (const offer of same) await onPhoto(offer, webp);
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

/** Lidl shows a product first alone on a page of its own, then among others on the next: looked for on both. */
async function fromLidlPages(offers, { onPhoto, log, fetchPicture, pagesOf, cacheDir }) {
  const reader = await createPageReader({ cacheDir });
  try {
    for (const [leafletId, ofLeaflet] of groupBy(offers, (o) => o.leaflet.id)) {
      const urls = pagesOf[leafletId] ?? [];
      const byPage = groupBy(ofLeaflet, (o) => o.leaflet.page);
      let left = [];
      for (let no = 1; no <= urls.length; no += 1) {
        const wanted = [...(byPage.get(no) ?? []), ...left.map((offer) => ({ ...offer, onOtherPage: true, original: offer }))];
        left = [];
        if (!wanted.length) continue;
        try {
          const bytes = await fetchPicture(urls[no - 1]);
          const { places, others } = placesOf(wanted, await reader.wordsOf(bytes), await sharp(bytes).metadata());
          // Alone on its page a product stands under its words, large.
          const opens = wanted.length === 1 && !others.length ? 'round' : 'up';
          const fragments = await fragmentsOf(bytes, wanted.map((offer, i) => ({ id: offer, box: places[i], opens })).filter((p) => p.box), others);
          await cutAll(bytes, [...fragments].map(([offer, box]) => [offer.original ?? offer, box]), onPhoto);
          left = wanted.filter((offer) => !offer.onOtherPage && !fragments.has(offer));
        } catch (err) {
          log(`Lidl ${leafletId} page ${no}: ${err.message}`);
        }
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
 *   log?:Function, fetchPicture?:(url:string)=>Promise<Buffer>}} options `pagesOf`: Lidl's leaflet id → its page pictures
 */
export async function makeLeafletPhotos(offers, { onPhoto, pagesOf = {}, cacheDir, log = () => {}, fetchPicture = (url) => fetchBytes(url) }) {
  const options = { onPhoto, pagesOf, cacheDir, log, fetchPicture };
  const own = offers.filter((o) => o.picture && !o.picture.area);
  const biedronka = offers.filter((o) => o.storeId === 'biedronka' && o.picture?.area);
  const lidl = offers.filter((o) => o.storeId === 'lidl');
  // Different sites: they do not wait for each other.
  await Promise.all([own.length && fromOwnPhotos(own, options), biedronka.length && fromBiedronkaPages(biedronka, options), lidl.length && fromLidlPages(lidl, options)]);
}

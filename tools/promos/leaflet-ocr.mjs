/**
 * OCR of leaflet cutouts (Blix `product_occurrence` images: the offer's photo with its price box).
 *
 * Each cutout is read several times, each time prepared differently, because no single preparation
 * reads every chain's box: Biedronka prints black on yellow (the red channel keeps it), Lidl white
 * on red (the inverted green channel), Kaufland a tilted white-on-red badge (white kept, everything
 * coloured dropped, turned level). `readLeafletBox` (lib/leaflet-box.js) then accepts only what the
 * readings agree on.
 *
 * tesseract.js (WebAssembly) rather than the tesseract binary, so a local run reads exactly what the
 * GitHub Action reads. The Polish model is downloaded once into `cacheDir`.
 */
import os from 'node:os';
import sharp from 'sharp';
import { createScheduler, createWorker, PSM } from 'tesseract.js';

/** Bumped whenever the passes change, so cached readings are read again. */
export const LEAFLET_OCR_VERSION = 'box-v1';

/** min(R, G, B) inverted: white text dark, every coloured background light. */
async function whiteTextOnly(image) {
  const { data, info } = await image.clone().removeAlpha().raw().toBuffer({ resolveWithObject: true });
  const out = Buffer.alloc(info.width * info.height);
  for (let i = 0, j = 0; i < data.length; i += 3, j += 1) out[j] = 255 - Math.min(data[i], data[i + 1], data[i + 2]);
  return sharp(out, { raw: { width: info.width, height: info.height, channels: 1 } });
}

const WHITE = { r: 255, g: 255, b: 255 };

/** [name, page segmentation mode, preparation]. */
const PASSES = [
  ['red2', PSM.AUTO, (img, w) => img.clone().extractChannel('red').resize({ width: w * 2 })],
  ['red2s', PSM.SPARSE_TEXT, (img, w) => img.clone().extractChannel('red').resize({ width: w * 2 })],
  ['green2', PSM.AUTO, (img, w) => img.clone().extractChannel('green').negate().resize({ width: w * 2 })],
  ['green2s', PSM.SPARSE_TEXT, (img, w) => img.clone().extractChannel('green').negate().resize({ width: w * 2 })],
  ['white2', PSM.SINGLE_BLOCK, async (img, w) => (await whiteTextOnly(img)).resize({ width: w * 2 })],
  ['white06s', PSM.SPARSE_TEXT, async (img, w) => (await whiteTextOnly(img)).resize({ width: Math.round(w * 0.6) })],
  ['whiteCw', PSM.SINGLE_BLOCK, async (img) => (await whiteTextOnly(img)).rotate(5, { background: WHITE })],
  ['whiteCcw', PSM.SINGLE_BLOCK, async (img) => (await whiteTextOnly(img)).rotate(-5, { background: WHITE })],
];

/**
 * Starts the OCR workers: one pool per page segmentation mode, since tesseract.js sets the mode per
 * worker. Call `close()` when done.
 */
export async function createLeafletOcr({ workersPerMode = Math.max(1, Math.ceil(os.cpus().length / 2)), cacheDir } = {}) {
  const pools = new Map();
  for (const mode of new Set(PASSES.map(([, psm]) => psm))) {
    const scheduler = createScheduler();
    for (let i = 0; i < workersPerMode; i += 1) {
      const worker = await createWorker('pol', 1, cacheDir ? { cachePath: cacheDir } : {});
      await worker.setParameters({ tessedit_pageseg_mode: mode });
      scheduler.addWorker(worker);
    }
    pools.set(mode, scheduler);
  }

  /** The text of every pass over one cutout (JPEG/PNG/WebP bytes), keyed by pass name. */
  async function read(imageBytes) {
    const image = sharp(imageBytes);
    const { width } = await image.metadata();
    const entries = await Promise.all(
      PASSES.map(async ([name, mode, prepare]) => {
        const prepared = await (await prepare(image, width)).png().toBuffer();
        const { data } = await pools.get(mode).addJob('recognize', prepared);
        return [name, data.text || ''];
      })
    );
    return Object.fromEntries(entries);
  }

  async function close() {
    await Promise.all([...pools.values()].map((s) => s.terminate()));
  }

  return { read, close };
}

/**
 * The cutout of a Blix offer as JPEG ("…/product_occurrence//<uuid>.jpg" serves WebP unless asked
 * for `ext=jpg`), and its uuid, which is what readings are keyed by.
 */
export function cutoutOf(imageUrl) {
  const m = String(imageUrl || '').match(/product_occurrence\/+([0-9a-f-]{36})\.jpg/i);
  if (!m) return null;
  return { id: m[1].toLowerCase(), jpegUrl: `https://imgproxy.blix.pl/product_occurrence//${m[1]}.jpg?ext=jpg` };
}

/**
 * Whether a shop chain's name stands on a cut-out: "dostępne w marketach dino" printed on a package, or
 * a logo the leaflet put beside it. Such a picture is not shown. Reads the words by OCR, in grey and in
 * each colour, since a red name on a yellow package is lost in some of them.
 */
import sharp from 'sharp';
import { createWorker } from 'tesseract.js';

/** Not Netto: "masa netto" stands on every package, and Netto gives no pictures to cut products out of. */
const CHAIN_NAME = /biedronk|\bdino\b|\blidl\b|auchan|kaufland/i;
const SIDE = 1400;

export async function createMarkReader({ cacheDir } = {}) {
  const worker = await createWorker('pol', 1, { cachePath: cacheDir });
  // Words scattered over the picture, in no order.
  await worker.setParameters({ tessedit_pageseg_mode: '11', user_defined_dpi: '200' });

  /** @returns {Promise<string>} the name found, or '' */
  async function markOn(picture) {
    const large = await sharp(picture).flatten({ background: '#ffffff' }).resize({ width: SIDE, height: SIDE, fit: 'inside' }).png().toBuffer();
    for (const channel of ['grey', 'red', 'green', 'blue']) {
      const one = channel === 'grey' ? sharp(large).greyscale() : sharp(large).extractChannel(channel);
      const { data } = await worker.recognize(await one.png().toBuffer());
      const found = CHAIN_NAME.exec(data.text.replace(/\s+/g, ' '));
      if (found) return found[0].toLowerCase();
    }
    return '';
  }

  return { markOn, close: () => worker.terminate() };
}

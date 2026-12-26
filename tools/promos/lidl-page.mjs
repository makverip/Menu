/**
 * Where on a Lidl leaflet page each offer is printed. Lidl's data names the page, not the place, so the
 * page picture is read by OCR and an offer is only placed where its name stands together with its price
 * or its size: a picture of the wrong product is worse than none.
 */
import sharp from 'sharp';
import { createWorker } from 'tesseract.js';

const plain = (text) => String(text).toLowerCase().replace(/ł/g, 'l').normalize('NFD').replace(/\p{M}/gu, '');
const squashed = (text) => plain(text).replace(/[^\p{L}\d=]/gu, '');
const right = (b) => b.x + b.w;
const bottom = (b) => b.y + b.h;

/** Whether `b` stands, for the larger part, where `a` does. */
const overlaps = (a, b) => Math.max(0, Math.min(right(a), right(b)) - Math.max(a.x, b.x)) * Math.max(0, Math.min(bottom(a), bottom(b)) - Math.max(a.y, b.y)) > Math.min(a.w * a.h, b.w * b.h) * 0.4;

/** The box round several boxes. */
export function hullOf(boxes) {
  const x = Math.min(...boxes.map((b) => b.x));
  const y = Math.min(...boxes.map((b) => b.y));
  return { x, y, w: Math.max(...boxes.map(right)) - x, h: Math.max(...boxes.map(bottom)) - y };
}

/** Whether the brightest print in `box` is yellow (prices) and not white (everything else). */
function yellowIn({ data, info }, box) {
  let yellow = 0;
  let white = 0;
  for (let y = box.y; y < bottom(box); y += 1) {
    for (let x = box.x; x < right(box); x += 1) {
      const i = (y * info.width + x) * info.channels;
      if (data[i] < 200 || data[i + 1] < 180) continue;
      if (data[i + 2] < 110) yellow += 1;
      else if (data[i + 2] > 180) white += 1;
    }
  }
  return yellow > white;
}

/** Reads all words of a page with their places. */
export async function createPageReader({ cacheDir } = {}) {
  const worker = await createWorker('pol', 1, { cachePath: cacheDir });
  await worker.setParameters({ tessedit_pageseg_mode: '11', user_defined_dpi: '200' });

  /** @returns {Promise<{text:string, x:number, y:number, w:number, h:number, isYellow:boolean}[]>} in the page's own pixels */
  async function wordsOf(bytes) {
    const page = await sharp(bytes).flatten().toColourspace('srgb').raw().toBuffer({ resolveWithObject: true });
    const words = [];
    // White and yellow on red stand out best in the green light; the grey picture has the words lost there.
    for (const light of ['green', 'grey']) {
      const picture = light === 'grey' ? sharp(bytes).flatten().greyscale() : sharp(bytes).flatten().toColourspace('srgb').extractChannel(light);
      const { data } = await worker.recognize(await picture.png().toBuffer(), {}, { blocks: true, text: false });
      const before = words.length;
      for (const block of data.blocks ?? []) for (const paragraph of block.paragraphs) for (const line of paragraph.lines) for (const word of line.words) {
        const { x0, y0, x1, y1 } = word.bbox;
        if (word.confidence < 30 || !/[\p{L}\d]/u.test(word.text)) continue;
        const box = { x: x0, y: y0, w: x1 - x0, h: y1 - y0 };
        if (words.slice(0, before).some((w) => overlaps(w, box))) continue;
        words.push({ text: plain(word.text), ...box, isYellow: yellowIn(page, box) });
      }
    }
    return words;
  }

  return { wordsOf, close: () => worker.terminate() };
}

/** The white words of the page as the leaflet sets them: blocks of lines that begin at one left edge. */
function textBlocks(words, page) {
  const lines = [];
  for (const word of words.filter((w) => !w.isYellow && w.h < page.height * 0.02).sort((a, b) => a.x - b.x)) {
    const line = lines.find((l) => {
      const last = l.at(-1);
      const together = Math.min(bottom(last), bottom(word)) - Math.max(last.y, word.y);
      return together > Math.min(last.h, word.h) * 0.5 && word.x - right(last) < page.width * 0.02;
    });
    if (line) line.push(word);
    else lines.push([word]);
  }
  const blocks = [];
  for (const line of lines.map((l) => ({ box: hullOf(l), text: squashed(l.map((w) => w.text).join('')) })).sort((a, b) => a.box.y - b.box.y)) {
    const { x, y } = line.box;
    const block = blocks.find((b) => y - bottom(b.box) < page.height * 0.026 && x > b.left - page.width * 0.006 && x < b.left + page.width * 0.024);
    if (block) {
      block.lines.push(line.text);
      block.box = hullOf([block.box, line.box]);
    } else blocks.push({ left: x, box: line.box, lines: [line.text] });
  }
  return blocks;
}

/** Gives every price the block of words it belongs to. A price without one stands for a block of its own. */
function pricedBlocks(words, page) {
  // Scraps of print on a package are no words of the leaflet.
  const blocks = textBlocks(words, page).filter((b) => b.lines.length > 1 && b.lines.some((l) => /\p{L}{4}/u.test(l)));
  const yellow = words.filter((w) => w.isYellow);
  const items = [];
  // "Cena regularna" stands under every price.
  for (const end of yellow.filter((w) => /^regul?arna/.test(w.text))) {
    let best = null;
    for (const block of blocks) {
      const down = end.y - block.box.y;
      const aside = end.x - block.box.x;
      if (down < 0 || down > page.height * 0.24 || aside < -page.width * 0.24 || aside > page.width * 0.16) continue;
      const far = down + Math.abs(aside) * 2;
      if (!best || far < best.far) best = { block, far };
    }
    const box = best ? hullOf([best.block.box, end]) : end;
    const prices = yellow.filter((w) => w.y >= box.y && w.y < end.y && w.x > end.x - page.width * 0.03 && w.x < end.x + page.width * 0.12)
      .sort((a, b) => a.x - b.x).map((w) => w.text.replace(/\D/g, '')).filter(Boolean);
    items.push({ box, lines: best?.block.lines ?? [], prices });
    if (best) blocks.splice(blocks.indexOf(best.block), 1);
  }
  return items;
}

/** What is left of the item's name, line by line, without the offer's words: another brand or kind, if anything. */
function strangersIn(item, words, isSize) {
  const end = item.lines.findIndex(isSize);
  const longest = [...words].sort((a, b) => b.length - a.length);
  return item.lines.slice(0, end < 0 ? item.lines.length : end).map((line) => {
    const rest = longest.reduce((text, word) => text.replace(word, ' '), line);
    return { isWhole: rest === line, letters: rest.replace(/[^\p{L}]/gu, '').length };
  });
}

/**
 * How well an item of the page fits an offer: 0 when it cannot be the one. An offer looked for on a page
 * other than its own (`onOtherPage`) has to stand there at its very price.
 */
export function fit(offer, item) {
  const whole = item.lines.join('');
  const pack = /(?:\d+ ?x ?)?\d+(?:,\d+)? (?:kg|g|l|ml|szt\.?|rolek|role|opak\.?)$/i.exec(offer.name)?.[0] ?? '';
  const words = plain(offer.name.slice(0, offer.name.length - pack.length)).match(/\p{L}{3,}|\d+/gu) ?? [];
  const total = words.reduce((n, w) => n + w.length, 0);
  const share = total ? words.filter((w) => whole.includes(w)).reduce((n, w) => n + w.length, 0) / total : 0;
  const size = squashed(pack);
  // The unit is a small letter that OCR may lose. "1kg = 23,98" is the price of a kilogram, not the size.
  const number = /^\d+(?:x\d+)?/.exec(size)?.[0] ?? '';
  const isSize = (l) => (l.startsWith(size) && l[size.length] !== '=') || l === number;
  const hasSize = number.length > 1 && item.lines.some(isSize);
  // "1 L" comes out as "1", "11" or "1l": enough only beside the whole name.
  const mayBeSize = number.length === 1 && share > 0.9 && item.lines.some((l) => l === size || l === number || l === `${number}1`);
  const digits = String(Math.round(offer.price * 100));
  // The first "1" of a price is thin enough to be missed: "2,49" for "12,49". The zlotys may stand apart from the grosze.
  const hasPrice = item.prices.some((p, i) => p.startsWith(digits) || p + (item.prices[i + 1] ?? '') === digits || (p.length > 2 && digits === `1${p.slice(0, digits.length - 1)}`));
  const strangers = number ? strangersIn(item, words, isSize) : [];
  // OCR may miss a word of the name. With the very price and size, and no word of another product, it is still the one.
  if (share >= 0.45 && share < 0.85 && hasPrice && hasSize && strangers.every((s) => s.letters < 3)) return share;
  // "Vizir" over "Kapsułki do prania 38 szt." makes them no capsules of Ariel's.
  const begins = strangers.findIndex((s) => !s.isWhole);
  if (!hasPrice && strangers.slice(0, Math.max(0, begins)).some((s) => s.letters > 3)) return 0;
  // "Ser edam" and "Ser gouda" share all but one word, their size and their price.
  if (share < 0.85 || !(hasPrice || (!offer.onOtherPage && (hasSize || mayBeSize)))) return 0;
  return share + (hasPrice ? 1 : 0) + (hasSize || mayBeSize ? 1 : 0);
}

/**
 * @param {{name:string, price:number}[]} offers of one page
 * @param {{width:number, height:number}} page
 * @returns {{places:({x:number,y:number,w:number,h:number}|null)[], others:{x:number,y:number,w:number,h:number}[]}}
 *   the place of each offer, and what else is printed there
 */
export function placesOf(offers, words, page) {
  const items = pricedBlocks(words, page);
  const pairs = offers.flatMap((offer, i) => items.map((item) => ({ i, item, score: fit(offer, item) }))).filter((p) => p.score).sort((a, b) => b.score - a.score);
  const places = offers.map(() => null);
  const taken = new Set();
  for (const { i, item } of pairs) {
    if (places[i] || taken.has(item)) continue;
    places[i] = item.box;
    taken.add(item);
  }
  return { places, others: items.filter((item) => !taken.has(item)).map((item) => item.box) };
}

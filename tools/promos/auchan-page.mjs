/**
 * Reads the parts of one page of Auchan's leaflet that make its offers.
 *
 * The leaflets are built from the same parts every week, and their colours are exact. So the boxes are
 * found by colour, and only their insides and the words beside them go to the OCR:
 *
 *   [ 21% TANIEJ  PRZY ZAKUPIE 2 ]      the banner: yellow, red ("2+1") or pink (the Skarbonka card)
 *   [ 6,39 opak.            8,99*]      the price box: red, yellow, white or blue (with the card)
 *   [ cena za 1 opak. przy … 4,99]      now and then a second, small one
 *   * Najniższa cena z 30 dni …         small print in red
 *   Makarony 100% Durum …               the name, the kinds and sizes, the prices per kilo and per set
 *
 * lib/chains/auchan.js then puts the parts together and keeps only what checks out.
 */
import sharp from 'sharp';
import { createWorker } from 'tesseract.js';
import { readDigit } from './auchan-digits.mjs';
import { areas } from './biedronka-ocr.mjs';
import { glyphOf } from './digits.mjs';
import { hullOf } from './lidl-page.mjs';

/** The boxes are looked for on a page this wide; every length below is for it. */
const MAP_WIDTH = 1264;

const right = (b) => b.x + b.w;
const bottom = (b) => b.y + b.h;
const sharedWidth = (a, b) => Math.min(right(a), right(b)) - Math.max(a.x, b.x);
const isWithin = (a, b, slack = 3) => a.x >= b.x - slack && a.y >= b.y - slack && right(a) <= right(b) + slack && bottom(a) <= bottom(b) + slack;

const COLOURS = {
  red: (r, g, b) => r > 195 && g < 45 && b < 60,
  yellow: (r, g, b) => r > 235 && g > 215 && b < 70,
  blue: (r, g, b) => r < 60 && g > 125 && g < 180 && b > 190,
  pink: (r, g, b) => r > 205 && g < 45 && b > 95 && b < 170,
  white: (r, g, b) => r > 244 && g > 244 && b > 244,
};
/** How the print stands out in a box of each colour: 255 is print. */
const INK = {
  red: (r, g) => g,
  pink: (r, g) => g,
  blue: (r) => r,
  yellow: (r, g) => 255 - g,
  white: (r, g) => 255 - g,
};

async function rawOf(picture) {
  const { data, info } = await picture.removeAlpha().toColourspace('srgb').raw().toBuffer({ resolveWithObject: true });
  return { data, width: info.width, height: info.height };
}

/**
 * The rectangle in a patch of one colour that has something of the same colour against it: a blue bag of
 * nuts behind a blue box. Its rows start and end at the same two places; null when most rows do not.
 */
function boxWithin(map, width, area) {
  const ends = new Map();
  for (let y = area.y; y < bottom(area); y += 1) {
    for (let x = area.x, from = -1; x <= right(area); x += 1) {
      const isInk = x < right(area) && map[y * width + x];
      if (isInk && from < 0) from = x;
      else if (!isInk && from >= 0) {
        if (x - from >= 50) ends.set(`${from >> 1}-${x >> 1}`, [...(ends.get(`${from >> 1}-${x >> 1}`) ?? []), { from, to: x, y }]);
        from = -1;
      }
    }
  }
  const rows = [...ends.values()].sort((a, b) => b.length - a.length)[0];
  if (!rows || rows.length < 6) return null;
  const { from, to } = rows[Math.floor(rows.length / 2)];
  const isEdge = (y) => [from + 2, to - 3].every((x) => map[y * width + x]);
  let top = rows[0].y;
  let foot = rows.at(-1).y;
  while (top > area.y && isEdge(top - 1)) top -= 1;
  while (foot < bottom(area) - 1 && isEdge(foot + 1)) foot += 1;
  return { x: from, y: top, w: to - from, h: foot + 1 - top };
}

/** The boxes of the leaflet's own colours, in the pixels of `page`. */
export function colourBoxes(page) {
  const { data, width, height } = page;
  const found = [];
  for (const [colour, is] of Object.entries(COLOURS)) {
    const map = new Uint8Array(width * height);
    for (let i = 0; i < map.length; i += 1) map[i] = is(data[i * 3], data[i * 3 + 1], data[i * 3 + 2]) ? 1 : 0;
    for (const patch of areas(width, height, (i) => map[i] === 1, 900)) {
      if (patch.w < 50 || patch.h < 24) continue;
      const isBox = (a) => a.w >= 50 && a.h >= 24 && a.w <= width * 0.36 && a.h <= height * 0.14;
      const area = isBox(patch) && patch.area >= patch.w * patch.h * 0.4 ? patch : boxWithin(map, width, patch);
      if (!area || !isBox(area)) continue;
      found.push({ x: area.x, y: area.y, w: area.w, h: area.h, colour });
    }
  }
  return found;
}

/** The dark red bands that head a part of a page ("DOSTĘPNY OD 29 GRUDNIA"), in the pixels of `page`. */
export function headingBands(page) {
  const { data, width, height } = page;
  const isBand = (i) => data[i * 3] > 110 && data[i * 3 + 1] < 48 && data[i * 3 + 2] < 48;
  return areas(width, height, isBand, 3000)
    .filter((a) => a.w > width * 0.25 && a.h > 24 && a.h < height * 0.06 && a.area > a.w * a.h * 0.5)
    .map(({ x, y, w, h }) => ({ x, y, w, h, colour: 'red' }));
}

/** The print of a box as a grey picture `{ data, width, height }`, 255 where the ink is full. */
function inkOf(page, box) {
  const data = Buffer.alloc(box.w * box.h);
  const ink = INK[box.colour];
  for (let y = 0; y < box.h; y += 1) {
    for (let x = 0; x < box.w; x += 1) {
      const i = ((box.y + y) * page.width + box.x + x) * 3;
      data[y * box.w + x] = Math.max(0, Math.min(255, ink(page.data[i], page.data[i + 1], page.data[i + 2])));
    }
  }
  return { data, width: box.w, height: box.h };
}

/**
 * The digits of the price in a box: "6³⁹", big złote and small raised grosze without a comma. Each as its
 * place in the box, or null when the box holds no price. `ink` is the box's print.
 */
export function priceDigits(ink) {
  const { data, width, height } = ink;
  const all = areas(width, height, (i) => data[i] > 140, 40).filter((a) => a.x > 1 && a.y > 1 && right(a) < width - 1 && bottom(a) < height - 1);
  // Digits set close together print as one.
  const single = all.flatMap((a) => {
    const n = Math.round(a.w / (a.h * 0.62));
    return a.w > a.h * 0.95 && n > 1 && n < 4 ? Array.from({ length: n }, (_, k) => ({ ...a, x: a.x + Math.round((k * a.w) / n), w: Math.round(a.w / n) })) : [a];
  });
  const digits = single.filter((a) => a.w > a.h * 0.2 && a.w < a.h * 0.95);
  const tallest = Math.max(0, ...digits.map((a) => a.h));
  if (tallest < height * 0.2 || tallest < 40) return null;
  const whole = digits.filter((a) => a.h > tallest * 0.9).sort((a, b) => a.x - b.x);
  const grosze = digits
    .filter((a) => a.h >= tallest * 0.4 && a.h <= tallest * 0.8 && a.x >= right(whole.at(-1)) - 4 && a.x < right(whole.at(-1)) + tallest * 1.3 && Math.abs(a.y - whole[0].y) <= tallest * 0.12)
    .sort((a, b) => a.x - b.x);
  if (!whole.length || whole.length > 3 || grosze.length !== 2 || Math.abs(grosze[0].h - grosze[1].h) > grosze[0].h * 0.12) return null;
  return { whole, grosze };
}

/** A part of a grey picture, or null where nothing is left of it. */
function cropOf({ data, width }, { x, y, w, h }) {
  if (w < 12 || h < 12) return null;
  const out = Buffer.alloc(w * h);
  for (let row = 0; row < h; row += 1) data.copy(out, row * w, (y + row) * width + x, (y + row) * width + x + w);
  return { data: out, width: w, height: h };
}

/** One light of a part of the page, 0 the red and 1 the green one, as a picture. */
function channelOf(page, { x, y, w, h }, channel) {
  const out = Buffer.alloc(w * h);
  for (let row = 0; row < h; row += 1) for (let col = 0; col < w; col += 1) out[row * w + col] = page.data[((y + row) * page.width + x + col) * 3 + channel];
  return sharp(out, { raw: { width: w, height: h, channels: 1 } }).png().toBuffer();
}

/** `ink` as a picture for the OCR, dark on white, `erased` painted over. */
function forOcr(ink, { erased = [], scale = 1 } = {}) {
  const { data, width, height } = ink;
  const out = Buffer.alloc(data.length);
  for (let i = 0; i < data.length; i += 1) out[i] = 255 - data[i];
  for (const a of erased) for (let y = Math.max(0, a.y - 3); y < Math.min(height, bottom(a) + 3); y += 1) out.fill(255, y * width + Math.max(0, a.x - 3), y * width + Math.min(width, right(a) + 3));
  return sharp(out, { raw: { width, height, channels: 1 } }).resize({ width: Math.round(width * scale), kernel: 'cubic' }).extend({ top: 24, bottom: 24, left: 24, right: 24, background: '#fff' }).png().toBuffer();
}

/** The digits of a price side by side, all of one height: what an OCR reads best. */
async function digitRow(ink, digits) {
  const height = 56;
  const parts = [];
  let x = 30;
  for (const a of digits) {
    const width = Math.max(8, Math.round((a.w / a.h) * height));
    const input = await sharp(ink.data, { raw: { width: ink.width, height: ink.height, channels: 1 } }).extract({ left: a.x, top: a.y, width: Math.min(a.w, ink.width - a.x), height: a.h }).resize(width, height, { fit: 'fill' }).negate().png().toBuffer();
    parts.push({ input, left: x, top: 30 });
    x += width + 9;
  }
  return sharp({ create: { width: x + 21, height: height + 60, channels: 3, background: '#fff' } }).composite(parts).greyscale().png().toBuffer();
}

/**
 * The price boxes of a page with what belongs to each: `price` the box, `above` its banners from the top
 * down, `place` the hull of them all with the small box under the price.
 * `scale`: how much larger the page is than MAP_WIDTH.
 */
export function priceGroups(boxes, hasPrice, scale = 1) {
  const prices = boxes.filter((b) => b.colour !== 'pink' && hasPrice(b)).filter((b, _, all) => !all.some((o) => o !== b && isWithin(b, o) && o.w * o.h > b.w * b.h));
  const labels = boxes.filter((b) => b.colour !== 'white' && !prices.includes(b));
  return prices.map((price) => {
    const above = [];
    for (let top = price; ;) {
      const next = labels.filter((b) => !above.includes(b) && !above.some((a) => isWithin(b, a)) && sharedWidth(b, top) > Math.min(b.w, top.w) * 0.6 && Math.abs(top.y - bottom(b)) <= 14 * scale && b.y < top.y);
      if (!next.length) break;
      above.unshift(...next.sort((a, b) => a.x - b.x));
      top = { ...hullOf(next) };
    }
    const below = labels.filter((b) => b.colour === 'yellow' && Math.abs(b.y - bottom(price)) <= 12 * scale && sharedWidth(b, price) > b.w * 0.6);
    return { price, above, place: hullOf([price, ...above, ...below]) };
  });
}

/** The yellow strip in the end of a red "2+1", with "GRATIS" or "ZA 1 ZŁ" set upright in it, or null. */
export function giftStrip(page, banner) {
  const isYellow = (x, y) => COLOURS.yellow(...page.data.subarray((y * page.width + x) * 3, (y * page.width + x) * 3 + 3));
  const isStrip = (x) => {
    let n = 0;
    for (let y = banner.y; y < bottom(banner); y += 1) if (isYellow(x, y)) n += 1;
    return n > banner.h * 0.35;
  };
  // The letters leave little yellow in the middle of it, and the "1" before it is yellow, too.
  let end = right(banner) - 1;
  let from = Math.round(banner.x + banner.w * 0.79);
  while (end > from && !isStrip(end)) end -= 1;
  while (from < end && !isStrip(from)) from += 1;
  if (end - from < banner.w * 0.06 || end - from > banner.w * 0.25) return null;
  // Its own height only: the red over and under it would print as bars.
  const isRow = (y) => isYellow(from + 3, y) && isYellow(end - 3, y);
  let top = banner.y;
  let foot = bottom(banner) - 1;
  while (top < foot && !isRow(top)) top += 1;
  while (foot > top && !isRow(foot)) foot -= 1;
  return foot - top > banner.h * 0.5 ? { x: from + 2, y: top + 2, w: end - from - 3, h: foot - top - 3, colour: 'yellow' } : null;
}

/**
 * The digits of the percentage a banner prints ("21%"), as places in it: the tall ones that stand before
 * the small ring of the sign. Empty when it prints none.
 */
export function percentDigits(ink) {
  const { data, width, height } = ink;
  // The card's banner has its own name above the percentage.
  const all = areas(width, height, (i) => data[i] > 140, 30).filter((a) => a.x > 1 && a.y > 1 && right(a) < width - 1 && bottom(a) < height - 1);
  const tallest = Math.max(0, ...all.filter((a) => a.w < a.h * 0.95).map((a) => a.h));
  if (tallest < 26) return [];
  const row = all.filter((a) => a.h > tallest * 0.3).sort((a, b) => a.x - b.x);
  const digits = [];
  for (const a of row) {
    const isTall = a.h > tallest * 0.88 && a.w < a.h * 0.95;
    const isNext = digits.length && a.x - right(digits.at(-1)) < tallest * 0.4;
    const isBeside = isNext && Math.abs(a.y - digits[0].y) < tallest * 0.12;
    // The upper ring of the sign, set lower where the sign is small, or the whole sign where it printed as one.
    const isRing = isNext && a.h > tallest * 0.28 && a.h < tallest * 0.7 && Math.abs(a.w - a.h) < a.h * 0.3 && a.y - digits[0].y < tallest * 0.35;
    if (isRing || (isBeside && a.h > tallest * 0.8 && a.w >= a.h * 0.95)) return digits.length <= 2 ? digits : [];
    if (isTall && (!digits.length || isBeside)) digits.push(a);
    else if (isTall) return [];
  }
  return [];
}

/** The words of a recognised picture, line by line, moved to where the picture stands on the page. */
function linesOf(data, { x = 0, y = 0 } = {}) {
  const lines = [];
  for (const block of data.blocks ?? []) for (const paragraph of block.paragraphs) for (const line of paragraph.lines) {
    const words = line.words.filter((w) => w.text.trim()).map((w) => ({
      text: w.text, conf: Math.round(w.confidence), x: x + w.bbox.x0, y: y + w.bbox.y0, w: w.bbox.x1 - w.bbox.x0, h: w.bbox.y1 - w.bbox.y0,
    }));
    if (words.length) lines.push(words);
  }
  return lines;
}
const textOf = (lines) => lines.map((words) => words.map((w) => w.text).join(' ')).join(' ');

const middle = (values) => [...values].sort((a, b) => a - b)[Math.floor((values.length - 1) / 2)];

/**
 * Lines as pieces that stand together: cut where a gap shows that two columns were taken for one line, and
 * begun at their first letter or digit, not at a speck before it.
 */
export function piecesOf(lines) {
  return lines.flatMap((words) => {
    const height = middle(words.map((w) => w.h));
    const pieces = [];
    for (const word of [...words].sort((a, b) => a.x - b.x)) {
      const last = pieces.at(-1)?.at(-1);
      if (last && word.x - right(last) <= height * 1.1) pieces.at(-1).push(word);
      else pieces.push([word]);
    }
    return pieces.map((piece) => piece.slice(Math.max(0, piece.findIndex((w) => /[\p{L}\d(]/u.test(w.text))))).map((piece) => {
      const top = middle(piece.map((w) => w.y));
      return {
        left: piece[0].x, right: right(piece.at(-1)), top, bottom: top + middle(piece.map((w) => w.h)),
        text: piece.map((w) => w.text).join(' '), words: piece.map(({ text, conf }) => ({ text, conf })),
      };
    });
  });
}

/** The lines about the price before, which say nothing of the product. */
const SMALL_PRINT_RX = /cen[ao]\s+sprzed|najni[żz]sz|zastosowania|obni[żz]k/i;

/** A page at a time goes to each set of readers. */
const PAGES_AT_ONCE = 2;

/**
 * The reader of a leaflet's pages. `read(jpeg)` → `{ width, height, words, boxes, signs }`, every place in
 * the page's own pixels: `words` the whole page read roughly, for headings that say something of the boxes
 * under them, `boxes` as `readBox` below gives them, and `signs` the places of the percentages that stand
 * without a price ("-15%" on a whole counter).
 */
export async function createAuchanReader({ cacheDir } = {}) {
  const open = async (parameters) => {
    const worker = await createWorker('pol', 1, { cachePath: cacheDir });
    await worker.setParameters({ user_defined_dpi: '200', ...parameters });
    return worker;
  };
  const sets = [];
  // One after the other: the first downloads the language model the rest take from the cache.
  for (let i = 0; i < PAGES_AT_ONCE; i += 1) {
    sets.push({
      sparse: await open({ tessedit_pageseg_mode: '11' }),
      block: await open({ tessedit_pageseg_mode: '6' }),
      line: await open({ tessedit_pageseg_mode: '7' }),
      digit: await open({ tessedit_pageseg_mode: '7', tessedit_char_whitelist: '0123456789' }),
    });
  }
  const recognise = async (worker, png) => (await worker.recognize(png, {}, { blocks: true, text: false })).data;

  /** Digits read twice: by the OCR, set side by side in one size, and by their shape. */
  async function digitsOf(ocr, ink, places) {
    const words = linesOf(await recognise(ocr.digit, await digitRow(ink, places))).flat();
    return { ocr: words.map((w) => w.text).join(''), conf: Math.min(100, ...words.map((w) => w.conf)), shape: places.map((a) => readDigit(glyphOf(a, (i) => ink.data[i] > 140, ink.width))).join('') };
  }

  /**
   * One price box: `place` with all its labels, `price` and `colour` of the box itself, `digits` of the
   * price (the last two are grosze), `inBox` the small words beside them, `unit` the one under the grosze,
   * `banner` and `colours` of the labels above, `percent` printed there, `gift` the words set upright
   * beside a "2+1"; `under` and `beside`: two readings each of the words under and on the right of it, in
   * pieces of lines.
   */
  async function readBox(ocr, page, group, groups) {
    const { price, above, place } = group;
    const ink = inkOf(page, price);
    const { whole, grosze } = priceDigits(ink);
    const digits = await digitsOf(ocr, ink, [...whole, ...grosze]);
    const inBox = textOf(linesOf(await recognise(ocr.sparse, await forOcr(ink, { erased: [...whole, ...grosze] }))));
    const unitX = right(whole.at(-1)) + 4;
    const unitY = bottom(grosze[0]) + 5;
    const unitInk = cropOf(ink, { x: unitX, y: unitY, w: ink.width - unitX - 6, h: ink.height - unitY - 6 });
    const unit = unitInk ? textOf(linesOf(await recognise(ocr.line, await forOcr(unitInk)))) : '';
    const banner = [];
    let percent = null;
    for (const label of above) {
      const print = inkOf(page, label);
      banner.push(textOf(linesOf(await recognise(ocr.block, await forOcr(print, { scale: Math.min(1, 420 / label.w) })))));
      const from = label.colour === 'pink' ? Math.round(label.h * 0.55) : 0;
      const area = cropOf(print, { x: 0, y: from, w: print.width, h: print.height - from });
      const places = area && label.colour !== 'red' && label.colour !== 'blue' ? percentDigits(area) : [];
      if (places.length) percent = await digitsOf(ocr, area, places);
    }

    let gift = '';
    for (const label of above.filter((a) => a.colour === 'red')) {
      const strip = giftStrip(page, label);
      if (strip) gift += ` ${textOf(linesOf(await recognise(ocr.line, await sharp(await forOcr(inkOf(page, strip))).rotate(90).toBuffer())))}`;
    }

    // The words under the box, as far as the next box on the right and the next one below.
    const others = groups.filter((g) => g !== group).map((g) => g.place);
    const x = Math.max(0, price.x - Math.round(page.width * 0.012));
    const y = bottom(place) + 2;
    const limitX = Math.min(page.width, right(price) + page.width * 0.2, x + page.width * 0.34, ...others.filter((o) => o.x > right(place) && o.y < y + page.height * 0.09 && bottom(o) > y).map((o) => o.x - 6));
    const limitY = Math.min(page.height, y + page.height * 0.17, ...others.filter((o) => o.y > y && o.x < limitX && right(o) > x).map((o) => o.y - 4));
    const readWords = async (area) => {
      const readings = [];
      // Black print stands out in the red light, where the red small print and Auchan's red birds are gone;
      // the green light shows both.
      for (const [channel, worker] of [[0, ocr.block], [1, ocr.sparse]]) {
        const picture = area.w > 60 && area.h > 30 ? await channelOf(page, area, channel) : null;
        readings.push(picture ? piecesOf(linesOf(await recognise(worker, picture), area)).sort((a, b) => a.top - b.top) : []);
      }
      return readings;
    };
    const under = await readWords({ x, y, w: Math.round(limitX - x), h: Math.round(limitY - y) });
    const besideX = right(price) + 6;
    // A banner wider than its box would stand in the way of the words.
    const besideY = right(place) > besideX ? price.y : Math.max(0, place.y - Math.round(page.height * 0.01));
    const besideEnd = Math.min(page.width, besideX + page.width * 0.3, ...others.filter((o) => o.x > besideX && o.y < bottom(place) && bottom(o) > place.y).map((o) => o.x - 6));
    // Only where nothing begins at the box's own edge under it.
    const isWord = (w) => w.conf >= 75 && /\p{L}{4}/u.test(w.text);
    const isNamed = under.some((pieces) => {
      let end = y;
      let near = page.height * 0.05;
      for (const p of pieces.filter((o) => Math.abs(o.left - price.x) < page.width * 0.016 && (o.words.some(isWord) || SMALL_PRINT_RX.test(o.text)))) {
        if (p.top - end > near) return false;
        if (!SMALL_PRINT_RX.test(p.text)) return true;
        end = p.bottom;
        near = page.height * 0.02;
      }
      return false;
    });
    const beside = isNamed ? [[], []] : await readWords({ x: besideX, y: besideY, w: Math.round(besideEnd - besideX), h: Math.min(page.height, bottom(place) + Math.round(page.height * 0.05)) - besideY });
    return { place, price, colour: price.colour, digits, inBox, unit, banner: banner.join(' | '), colours: above.map((a) => a.colour), percent, gift: gift.trim(), under, beside };
  }

  async function readWith(ocr, jpeg) {
    const page = await rawOf(sharp(jpeg));
    const small = await rawOf(sharp(jpeg).resize({ width: MAP_WIDTH }));
    const scale = page.width / MAP_WIDTH;
    const toPage = ({ x, y, w, h }) => ({ x: Math.round(x * scale), y: Math.round(y * scale), w: Math.floor(w * scale), h: Math.floor(h * scale) });
    const boxes = colourBoxes(small).map((b) => ({ colour: b.colour, ...toPage(b) }));
    const groups = priceGroups(boxes, (b) => b.w >= page.width * 0.05 && b.h >= page.width * 0.04 && priceDigits(inkOf(page, b)) !== null, scale);
    const found = [];
    for (const group of groups) found.push(await readBox(ocr, page, group, groups));
    const rough = linesOf(await recognise(ocr.sparse, await sharp(jpeg).resize({ width: MAP_WIDTH }).png().toBuffer()));
    const words = rough.flat().map((w) => ({ ...w, ...toPage(w) }));
    // Light print on a dark band is lost in the reading of the whole page.
    for (const band of headingBands(small)) {
      const place = { ...toPage(band), colour: band.colour };
      words.push(...linesOf(await recognise(ocr.line, await forOcr(inkOf(page, place))), { x: place.x - 24, y: place.y - 24 }).flat());
    }
    const parts = groups.flatMap((g) => [g.price, ...g.above]);
    const signs = boxes.filter((b) => b.colour !== 'white' && !parts.includes(b) && percentDigits(inkOf(page, b)).length).map(({ x, y, w, h }) => ({ x, y, w, h }));
    return { width: page.width, height: page.height, words, boxes: found, signs };
  }

  const waiting = [];
  /** @param {Buffer} jpeg one page */
  async function read(jpeg) {
    const ocr = sets.pop() ?? (await new Promise((free) => waiting.push(free)));
    try {
      return await readWith(ocr, jpeg);
    } finally {
      const next = waiting.shift();
      if (next) next(ocr);
      else sets.push(ocr);
    }
  }

  return { read, close: () => Promise.all(sets.flatMap((set) => Object.values(set)).map((worker) => worker.terminate())) };
}

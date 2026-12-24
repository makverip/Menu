/**
 * Reads the offers off one page picture of a Biedronka leaflet.
 *
 * The leaflets are built from the same parts every week, so the page is not read as a whole (words on
 * packages would pass for offers) but part by part:
 *
 *   [Z KARTĄ LUB APKĄ]   yellow label, only when the card is needed
 *   [ 1+1 GRATIS     ]   yellow box with the condition
 *   [ KAŻDA Z 2 SZTUK]   red box with the price in white
 *   [      9,99      ]
 *   PALUSZKI Z FILETA Z DORSZA, 300 G       the name, under the boxes or to the right of them
 *   33,30 zł/kg
 *   [Cena za 1 szt. przed obniżką][19,99]   yellow pair: the price without the deal
 *
 * The colours of the boxes are exact, so the boxes are found by colour and only their insides go to
 * the OCR. `biedronka-page.mjs` then puts the texts together and keeps only what checks out.
 */
import sharp from 'sharp';

/** Every length below is meant for a page this wide. */
const PAGE_WIDTH = 1146;

const YELLOW = 1;
const RED = 2;

export async function loadPage(bytes) {
  const { data, info } = await sharp(bytes)
    .removeAlpha()
    .toColourspace('srgb')
    .resize({ width: PAGE_WIDTH })
    .raw()
    .toBuffer({ resolveWithObject: true });
  return { data, width: info.width, height: info.height };
}

function colourOf(r, g, b) {
  if (r > 230 && g > 210 && b < 100) return YELLOW;
  if (r > 185 && g < 60 && b < 70) return RED;
  return 0;
}

/** Bounding boxes of the connected areas for which `isInk(pixelIndex)` holds. */
export function areas(width, height, isInk, minArea = 1) {
  const seen = new Uint8Array(width * height);
  const stack = [];
  const found = [];
  for (let start = 0; start < seen.length; start += 1) {
    if (seen[start] || !isInk(start)) continue;
    seen[start] = 1;
    stack.push(start);
    let area = 0;
    let x0 = width;
    let x1 = 0;
    let y0 = height;
    let y1 = 0;
    while (stack.length) {
      const p = stack.pop();
      const x = p % width;
      const y = (p - x) / width;
      area += 1;
      if (x < x0) x0 = x;
      if (x > x1) x1 = x;
      if (y < y0) y0 = y;
      if (y > y1) y1 = y;
      for (const q of [x > 0 ? p - 1 : -1, x < width - 1 ? p + 1 : -1, p - width, p + width]) {
        if (q >= 0 && q < seen.length && !seen[q] && isInk(q)) {
          seen[q] = 1;
          stack.push(q);
        }
      }
    }
    if (area >= minArea) found.push({ x: x0, y: y0, w: x1 - x0 + 1, h: y1 - y0 + 1, area });
  }
  return found;
}

const right = (b) => b.x + b.w;
const bottom = (b) => b.y + b.h;
const sameColumn = (a, b) => Math.abs(a.x - b.x) <= 14 && Math.abs(right(a) - right(b)) <= 14;

/**
 * The groups of boxes on a page: `{ price, boxes }`, `price` the red box (or null), `boxes` the yellow
 * ones above it from the top down; the "cena przed obniżką" pairs; and the "najniższa cena" pairs.
 */
export function findBoxes(page) {
  const { data, width, height } = page;
  const colour = new Uint8Array(width * height);
  for (let i = 0; i < colour.length; i += 1) colour[i] = colourOf(data[i * 3], data[i * 3 + 1], data[i * 3 + 2]);
  const solid = (b, share) => b.area / (b.w * b.h) > share;

  const yellow = areas(width, height, (p) => colour[p] === YELLOW, 700).filter((b) => b.w >= 44 && b.h >= 34 && solid(b, 0.4));
  // The date ribbon and the page's foot are red too, and touch the edge.
  const red = areas(width, height, (p) => colour[p] === RED, 5000)
    .filter((b) => b.w >= 120 && b.w <= 340 && b.h >= 95 && b.h <= 440 && solid(b, 0.4) && b.x > 8 && right(b) < width - 8);

  // On a full-page offer the yellow box runs round the red one as a border: only its top is the box.
  for (const b of areas(width, height, (p) => colour[p] === YELLOW, 6000)) {
    const within = red.find((r) => r.x >= b.x && right(r) <= right(b) && r.y > b.y + 60 && bottom(r) <= bottom(b) + 2 && right(b) - right(r) <= 14);
    const at = yellow.findIndex((y) => y.x === b.x && y.y === b.y);
    if (within && at >= 0) yellow[at] = { ...b, h: within.y - 2 - b.y };
    else if (within) yellow.push({ ...b, h: within.y - 2 - b.y });
  }

  const pairs = [];
  const inPair = new Set();
  for (const label of yellow) {
    const value = yellow.find((v) => v !== label && !inPair.has(v) && v.x - right(label) >= 0 && v.x - right(label) <= 9 &&
      Math.abs(v.y - label.y) <= 4 && Math.abs(v.h - label.h) <= 5 && v.w < label.w && label.h <= 90);
    if (!value) continue;
    pairs.push({ label, value });
    inPair.add(label).add(value);
  }

  // "Najniższa cena z 30 dni przed obniżką" stands in the same kind of pair, yellow on red.
  const smallRed = areas(width, height, (p) => colour[p] === RED, 900).filter((b) => b.h >= 34 && b.h <= 70 && b.w >= 40 && b.w <= 140);
  const lowest = [];
  for (const label of smallRed) {
    const value = smallRed.find((v) => v !== label && v.x - right(label) >= 0 && v.x - right(label) <= 9 && Math.abs(v.y - label.y) <= 4 && Math.abs(v.h - label.h) <= 5 && v.w < label.w);
    if (value) lowest.push({ label, value });
  }

  // The card's label is yellow with the loyalty programme's red logo in it, the app's label is red.
  const logos = areas(width, height, (p) => colour[p] === RED, 350).filter((b) => b.w >= 24 && b.w <= 110 && b.h >= 14 && b.h <= 60 && b.w > b.h);
  const cardLabels = areas(width, height, (p) => colour[p] === YELLOW, 400)
    .filter((b) => b.w >= 40 && b.w <= 200 && b.h >= 34 && b.h <= 84 && !pairs.some((p) => p.label.x === b.x && p.label.y === b.y))
    .filter((b) => logos.some((l) => l.x > b.x + b.h * 0.6 && right(l) < b.x + b.h * 2.5 && l.y >= b.y && bottom(l) <= bottom(b) + 2));
  const redLabels = areas(width, height, (p) => colour[p] === RED, 1500).filter((b) => b.w >= 70 && b.w <= 200 && b.h >= 34 && b.h <= 84);

  const plain = yellow.filter((b) => !inPair.has(b) && b.w >= 120).sort((a, b) => a.y - b.y);
  const used = new Set();
  const stackAbove = (anchor, inside = []) => {
    const boxes = [...inside];
    let top = inside[0] ?? anchor;
    for (;;) {
      const next = plain.find((b) => !used.has(b) && b !== anchor && sameColumn(b, top) && top.y - bottom(b) >= -12 && top.y - bottom(b) <= 16);
      if (!next) return boxes;
      used.add(next);
      boxes.unshift(next);
      top = next;
    }
  };
  const groups = [];
  for (const price of red) {
    // The red runs round the yellow box above the price as a border, so that one lies inside its bounds.
    const inside = plain.filter((b) => !used.has(b) && b.y >= price.y - 6 && bottom(b) < bottom(price) - 40 && sameColumn(b, price));
    for (const b of inside) used.add(b);
    const boxes = stackAbove(price, inside);
    const top = inside.length ? bottom(inside.at(-1)) + 1 : price.y;
    groups.push({ price: { ...price, y: top, h: bottom(price) - top }, boxes });
  }
  // A deal without a price: the lowest yellow box of a column stands for the group.
  for (const box of [...plain].reverse()) {
    if (used.has(box)) continue;
    used.add(box);
    groups.push({ price: null, boxes: [...stackAbove(box), box] });
  }
  return { groups, pairs, lowest, cardLabels, redLabels };
}

/** How text stands out from its ground, as a grey picture with dark text on white. */
const INKS = {
  /** Red or black on yellow. */
  onYellow: (r, g) => g,
  /** White on red. */
  onRed: (r, g) => 255 - g,
  /** White on a photo or a dark ground: only what is nearly white stays. */
  white: (r, g, b) => 255 - Math.max(0, Math.min(255, (Math.min(r, g, b) - 150) * 3)),
  /** Thin print, whose strokes are only half as white or dark as thick ones. */
  softWhite: (r, g, b) => 255 - Math.max(0, Math.min(255, (Math.min(r, g, b) - 90) * 1.8)),
  softDark: (r, g, b) => Math.max(0, Math.min(255, (Math.max(r, g, b) - 60) * 1.6)),
  /** Black on a light ground. */
  dark: (r, g, b) => Math.max(0, Math.min(255, (Math.max(r, g, b) - 40) * 2)),
};

/**
 * The lines of text in a yellow box as `{ y, h }`, measured on its ink and not on what the OCR made
 * of it: they say how many lines there are to read and at what size. The asterisk of a footnote is
 * narrow and does not count.
 */
export function textRows(page, box) {
  const rows = [];
  let from = Infinity;
  let to = -Infinity;
  let run = 0;
  let lastY = box.y;
  const close = () => {
    if (run >= Math.max(8, box.h * 0.07) && to - from > box.w * 0.3) rows.push({ y: lastY - run, h: run });
    from = Infinity;
    to = -Infinity;
    run = 0;
  };
  for (let y = box.y + 4; y <= bottom(box) - 4; y += 1) {
    lastY = y;
    let ink = 0;
    // The left and right edges carry frames.
    for (let x = box.x + 8; x < right(box) - 8; x += 1) {
      if (page.data[(y * page.width + x) * 3 + 1] >= 110) continue;
      ink += 1;
      if (x < from) from = x;
      if (x > to) to = x;
    }
    if (ink >= 3) run += 1;
    else close();
  }
  close();
  return rows;
}

export async function cut(page, box, ink, scale = 3) {
  const x0 = Math.max(0, Math.floor(box.x));
  const y0 = Math.max(0, Math.floor(box.y));
  const w = Math.min(page.width, Math.ceil(right(box))) - x0;
  const h = Math.min(page.height, Math.ceil(bottom(box))) - y0;
  if (w < 8 || h < 8) return null;
  const out = Buffer.alloc(w * h);
  const toGrey = INKS[ink];
  for (let y = 0; y < h; y += 1) {
    for (let x = 0; x < w; x += 1) {
      const p = ((y0 + y) * page.width + x0 + x) * 3;
      out[y * w + x] = toGrey(page.data[p], page.data[p + 1], page.data[p + 2]);
    }
  }
  return sharp(out, { raw: { width: w, height: h, channels: 1 } })
    .resize({ width: Math.round(w * scale), kernel: 'cubic' })
    .extend({ top: 20, bottom: 20, left: 20, right: 20, background: '#fff' })
    .png()
    .toBuffer();
}

/** Side of the grid a digit is reduced to before it is compared. */
export const GLYPH_W = 12;
export const GLYPH_H = 18;

/** A digit's outline as shares of ink (0…9) on a GLYPH_W × GLYPH_H grid. */
function glyphOf(a, at, stride) {
  const cells = new Array(GLYPH_W * GLYPH_H);
  for (let gy = 0; gy < GLYPH_H; gy += 1) {
    for (let gx = 0; gx < GLYPH_W; gx += 1) {
      const x0 = a.x + Math.floor((gx * a.w) / GLYPH_W);
      const x1 = Math.max(x0 + 1, a.x + Math.floor(((gx + 1) * a.w) / GLYPH_W));
      const y0 = a.y + Math.floor((gy * a.h) / GLYPH_H);
      const y1 = Math.max(y0 + 1, a.y + Math.floor(((gy + 1) * a.h) / GLYPH_H));
      let ink = 0;
      for (let y = y0; y < y1; y += 1) for (let x = x0; x < x1; x += 1) if (at(y * stride + x)) ink += 1;
      cells[gy * GLYPH_W + gx] = Math.round((ink / ((x1 - x0) * (y1 - y0))) * 9);
    }
  }
  return { cells, aspect: a.w / a.h };
}

/**
 * The digits of the price in a box. Biedronka prints "9⁹⁹": big złote, small raised grosze and no
 * comma, which a general OCR misreads one time in ten. The digits come in one typeface only, so they
 * are cut out here and compared with samples (biedronka-digits.mjs) instead.
 * Returns `{ whole: glyph[], grosze: glyph[] }` or null when the box holds no price.
 */
export function priceGlyphs(page, box, ink = 'white') {
  const isInk = ink === 'white'
    ? (r, g, b) => r > 200 && g > 150 && b > 150
    : (r, g, b) => r > 150 && g < 110 && b < 110;
  const { x: bx, y: by, w: bw, h: bh } = box;
  const at = (p) => {
    const x = p % bw;
    const y = (p - x) / bw;
    const i = ((by + y) * page.width + bx + x) * 3;
    return isInk(page.data[i], page.data[i + 1], page.data[i + 2]);
  };
  const all = areas(bw, bh, at, 60).filter((a) => a.x > 1 && a.y > 1 && right(a) < bw - 1 && a.w < bw * 0.45);
  const tallest = Math.max(0, ...all.map((a) => a.h));
  if (tallest < 34) return null;
  const big = all.filter((a) => a.h > tallest * 0.88 && a.w < a.h).sort((a, b) => a.x - b.x);
  if (big.length === 0 || big.length > 3) return null;
  const small = all
    .filter((a) => a.h <= tallest * 0.88 && a.h >= tallest * 0.45 && a.w < a.h && a.x >= right(big.at(-1)) - 4 && Math.abs(a.y - big[0].y) <= tallest * 0.25)
    .sort((a, b) => a.x - b.x);
  if (small.length !== 2 && small.length !== 0) return null;
  return { whole: big.map((d) => glyphOf(d, at, bw)), grosze: small.map((d) => glyphOf(d, at, bw)) };
}

/**
 * The characters of one line of a yellow box as digits of the price's typeface, "2?1" for "2+1" and
 * "5??" for "5 zł": a second opinion on the numbers a deal turns on.
 */
export function rowGlyphs(page, box, row) {
  const at = (p) => {
    const x = p % box.w;
    const i = (((p - x) / box.w + row.y) * page.width + box.x + x) * 3;
    return page.data[i + 1] < 110;
  };
  return areas(box.w, row.h, at, 40)
    .filter((a) => a.x > 6 && right(a) < box.w - 6 && a.h >= row.h * 0.3)
    .sort((a, b) => a.x - b.x)
    .map((a) => ({ ...glyphOf(a, at, box.w), h: a.h / row.h }));
}

/**
 * Cuts the fragment of a leaflet page that shows one offer: the package with its price, as printed.
 * The page is divided between its offers along the emptiest lines, so a neighbour stays out of it.
 */
import sharp from 'sharp';
import { MAX_PHOTO_BYTES } from '../../lib/chains/feed.js';
import { hullOf } from './lidl-page.mjs';

const right = (b) => b.x + b.w;
const bottom = (b) => b.y + b.h;

/** Pages are measured at this width: enough to see where something is printed. */
const MAP_WIDTH = 400;

/**
 * How far a fragment may reach from the offer's words, as a share of the page, by where its package
 * stands: on their right and above ("up"), or on their right and anywhere round them ("round").
 */
const REACH = {
  up: { left: 0.02, right: 0.75, up: 0.3, down: 0.08 },
  round: { left: 0.02, right: 0.75, up: 0.18, down: 0.3 },
};
/** So much of the page's height with nothing on it, and what follows belongs to something else: a heading above, the page's foot below. */
const GAP = { up: 0.03, down: 0.012 };

/** A leaflet is set in rows: a line across is taken before one down. */
const ROWS_FIRST = 0.15;

/** The page in small: `data` its colours, `map` 1 for a pixel that differs from its neighbours. */
async function printedMap(bytes) {
  const { data, info } = await sharp(bytes).flatten({ background: '#fff' }).resize(MAP_WIDTH).removeAlpha().raw().toBuffer({ resolveWithObject: true });
  const { width, height } = info;
  const map = new Uint8Array(width * height);
  for (let y = 0; y < height - 1; y += 1) {
    for (let x = 0; x < width - 1; x += 1) {
      const i = y * width + x;
      let step = 0;
      for (let c = 0; c < 3; c += 1) step = Math.max(step, Math.abs(data[i * 3 + c] - data[(i + 1) * 3 + c]), Math.abs(data[i * 3 + c] - data[(i + width) * 3 + c]));
      if (step > 26) map[i] = 1;
    }
  }
  return { map, data, width, height };
}

/** Share of the line at `at` across `region` that has something printed on it. */
function busy({ map, width }, region, axis, at) {
  let n = 0;
  if (axis === 'x') {
    for (let y = region.y; y < bottom(region); y += 1) n += map[y * width + at];
    return n / region.h;
  }
  for (let x = region.x; x < right(region); x += 1) n += map[at * width + x];
  return n / region.w;
}

/** Divides `region` between the items: `{ hull }` → each gets its `cell`. */
function divide(page, region, items) {
  if (items.length === 1) {
    items[0].cell = region;
    return;
  }
  let best = null;
  for (const axis of ['x', 'y']) {
    const [from, size] = axis === 'x' ? ['x', 'w'] : ['y', 'h'];
    const sorted = [...items].sort((a, b) => a.hull[from] - b.hull[from]);
    for (let k = 1; k < sorted.length; k += 1) {
      const end = Math.max(...sorted.slice(0, k).map((i) => i.hull[from] + i.hull[size]));
      const start = Math.min(...sorted.slice(k).map((i) => i.hull[from]));
      if (start - end < 1) continue;
      // Each package stands on the right of its words. Where it stands above them, too, the line across
      // runs just under the price before; elsewhere the emptiest place between the two is taken.
      const isUp = sorted.slice(k).some((i) => i.opens === 'up');
      const wanted = axis === 'x' ? start - 2 : isUp ? end + 2 : (start + end) / 2;
      const pull = axis === 'x' || isUp ? 0.5 : 0.1;
      for (let at = Math.ceil(end); at < start; at += 1) {
        const cost = busy(page, region, axis, at) + (Math.abs(at - wanted) / region[size]) * pull + (axis === 'x' ? ROWS_FIRST : 0);
        if (!best || cost < best.cost) best = { cost, axis, at, first: sorted.slice(0, k), rest: sorted.slice(k) };
      }
    }
  }
  if (!best) {
    // Words that stand into each other: nobody could say whose package is whose.
    for (const item of items) item.cell = null;
    return;
  }
  const { axis, at } = best;
  const [one, two] = axis === 'x'
    ? [{ ...region, w: at - region.x }, { ...region, x: at, w: right(region) - at }]
    : [{ ...region, h: at - region.y }, { ...region, y: at, h: bottom(region) - at }];
  divide(page, one, best.first);
  divide(page, two, best.rest);
}

/** Moves the sides of a cell in to where something is printed, never into the offer's own words. */
function trimmed(page, cell, hull, opens) {
  const box = { ...cell };
  const blank = 0.012;
  while (box.x < hull.x && busy(page, box, 'x', box.x) < blank) { box.x += 1; box.w -= 1; }
  while (right(box) > right(hull) && busy(page, box, 'x', right(box) - 1) < blank) box.w -= 1;
  if (opens === 'round') {
    while (box.y < hull.y && busy(page, box, 'y', box.y) < blank) { box.y += 1; box.h -= 1; }
    while (bottom(box) > bottom(hull) && busy(page, box, 'y', bottom(box) - 1) < blank) box.h -= 1;
    return box;
  }
  // Up and down as far as the package goes on: what stands beyond a gap is not its own.
  let top = hull.y;
  for (let y = hull.y - 1; y >= box.y && top - y <= page.height * GAP.up; y -= 1) if (busy(page, box, 'y', y) >= blank) top = y;
  let foot = bottom(hull);
  for (let y = foot; y < bottom(box) && y - foot < page.height * GAP.down; y += 1) if (busy(page, box, 'y', y) >= blank) foot = y + 1;
  return { ...box, y: top, h: foot - top };
}

/** The leaflets' own colours for prices, ribbons and stickers: they are no package. */
const isLabel = ([r, g, b]) => (r > 170 && g < 60 && b < 70) || (r > 235 && g > 200 && b < 60);

/** Side of the squares a fragment is looked at in, and how many of them side by side make a package. */
const SQUARE = 3;
const PACKAGE_SQUARES = 32;

/**
 * Whether something solid stands beside the offer's words: without a package the fragment is only text.
 * Stars, twigs and lettering on the ground are scattered; a package is one patch of another colour.
 */
function showsPackage({ data, width }, box, hull) {
  const at = (x, y) => data.subarray((y * width + x) * 3, (y * width + x) * 3 + 3);
  const isBeside = (x, y) => x < hull.x - 2 || x > right(hull) + 2 || y < hull.y - 2 || y > bottom(hull) + 2;
  const shades = new Map();
  for (let y = box.y; y < bottom(box); y += 1) {
    for (let x = box.x; x < right(box); x += 1) {
      if (!isBeside(x, y)) continue;
      const [r, g, b] = at(x, y);
      const key = ((r >> 5) << 6) | ((g >> 5) << 3) | (b >> 5);
      shades.set(key, (shades.get(key) ?? 0) + 1);
    }
  }
  if (!shades.size) return false;
  const [most] = [...shades].reduce((a, b) => (b[1] > a[1] ? b : a));
  const ground = [most >> 6, (most >> 3) & 7, most & 7].map((v) => v * 32 + 16);
  const light = ground[0] + ground[1] + ground[2];
  const differs = (pixel) => {
    // The ground gets lighter and darker across a page, its hue stays.
    const f = Math.min(1.8, Math.max(0.55, (pixel[0] + pixel[1] + pixel[2]) / light));
    return ground.some((v, c) => Math.abs(pixel[c] - v * f) > 38) && !isLabel(pixel);
  };

  const columns = Math.floor(box.w / SQUARE);
  const rows = Math.floor(box.h / SQUARE);
  const solid = new Set();
  for (let square = 0; square < columns * rows; square += 1) {
    const left = box.x + (square % columns) * SQUARE;
    const top = box.y + Math.floor(square / columns) * SQUARE;
    let n = 0;
    for (let y = top; y < top + SQUARE; y += 1) for (let x = left; x < left + SQUARE; x += 1) if (isBeside(x, y) && differs(at(x, y))) n += 1;
    if (n >= SQUARE * SQUARE * 0.6) solid.add(square);
  }
  while (solid.size) {
    const [first] = solid;
    solid.delete(first);
    const patch = [first];
    for (let i = 0; i < patch.length; i += 1) {
      const x = patch[i] % columns;
      for (const next of [x > 0 && patch[i] - 1, x < columns - 1 && patch[i] + 1, patch[i] - columns, patch[i] + columns]) {
        if (next !== false && solid.delete(next)) patch.push(next);
      }
    }
    if (patch.length >= PACKAGE_SQUARES) return true;
  }
  return false;
}

/**
 * The fragments of one page.
 * @param {Buffer} bytes the page picture
 * @param {{id:any, box:{x:number,y:number,w:number,h:number}, opens?:'up'|'round'}[]} offers with the place of their words, in the page's pixels
 * @param {{x:number,y:number,w:number,h:number}[]} others what else stands on the page and must not be cut into
 * @returns {Promise<Map<any,{x:number,y:number,w:number,h:number}>>} id → the fragment, in the page's pixels
 */
export async function fragmentsOf(bytes, offers, others = []) {
  const { width: fullWidth, height: fullHeight } = await sharp(bytes).metadata();
  const page = await printedMap(bytes);
  const scale = page.width / fullWidth;
  const small = (box) => {
    const x = Math.max(0, Math.floor(box.x * scale));
    const y = Math.max(0, Math.floor(box.y * scale));
    return { x, y, w: Math.min(page.width, Math.ceil(right(box) * scale)) - x, h: Math.min(page.height, Math.ceil(bottom(box) * scale)) - y };
  };
  const most = offers.filter((o) => o.opens === 'round').length * 2 > offers.length ? 'round' : 'up';
  const items = others.map((box) => ({ ids: [], hull: small(box), opens: most }));
  for (const { id, box, opens = 'up' } of offers) {
    const hull = small(box);
    // Two kinds under one name share its words.
    const same = items.find((i) => i.ids.length && Math.abs(i.hull.x - hull.x) < 4 && Math.abs(i.hull.y - hull.y) < 4);
    if (same) same.ids.push(id);
    else items.push({ ids: [id], hull, opens });
  }
  const found = new Map();
  if (!offers.length) return found;
  divide(page, { x: 0, y: 0, w: page.width, h: page.height }, items);
  for (const { ids, hull, cell, opens } of items) {
    if (!ids.length || !cell) continue;
    const reach = REACH[opens];
    const x = Math.max(cell.x, Math.floor(hull.x - reach.left * page.width));
    const y = Math.max(cell.y, Math.floor(hull.y - reach.up * page.height));
    const near = { x, y, w: Math.min(right(cell), Math.ceil(right(hull) + reach.right * page.width)) - x, h: Math.min(bottom(cell), Math.ceil(bottom(hull) + reach.down * page.height)) - y };
    const box = trimmed(page, near, hull, opens);
    if (!showsPackage(page, box, hull)) continue;
    const pad = 3;
    const left = Math.max(cell.x, box.x - pad) / scale;
    const top = Math.max(cell.y, box.y - pad) / scale;
    const fragment = {
      x: Math.round(left),
      y: Math.round(top),
      w: Math.min(fullWidth, Math.round(Math.min(right(cell), right(box) + pad) / scale)) - Math.round(left),
      h: Math.min(fullHeight, Math.round(Math.min(bottom(cell), bottom(box) + pad) / scale)) - Math.round(top),
    };
    for (const id of ids) found.set(id, fragment);
  }
  return found;
}

/** The fragment as a WebP small enough for the server, or null. */
export async function cutFragment(bytes, box) {
  let webp;
  for (const [side, quality] of [[560, 78], [560, 62], [480, 55], [400, 45], [320, 40]]) {
    webp = await sharp(bytes).flatten({ background: '#fff' })
      .extract({ left: box.x, top: box.y, width: box.w, height: box.h })
      .resize(side, side, { fit: 'inside', withoutEnlargement: true })
      .webp({ quality, effort: 5 })
      .toBuffer();
    if (webp.length <= MAX_PHOTO_BYTES) return webp;
  }
  return null;
}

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

/** How far from its price a package may stand where none was found on the usual side, as a share of the page. */
const AROUND = { aside: 0.6, up: 0.4, down: 0.3 };
/** A package that far from the usual place has to be of some size: the letters of a heading are not. */
const AROUND_SQUARES = 120;
/** The gap between a price and its package, as a share of the page's width: beyond it stands someone else's. */
const FARTHEST = 0.14;
/** How far a fragment may follow a package that its edge cuts through, as a share of the page. */
const FURTHER = { aside: 0.6, up: 0.22, down: 0.1 };

const area = (b) => b.w * b.h;
const shared = (a, b) => Math.max(0, Math.min(right(a), right(b)) - Math.max(a.x, b.x)) * Math.max(0, Math.min(bottom(a), bottom(b)) - Math.max(a.y, b.y));
/** How far apart two boxes stand: 0 when they touch. */
const gapOf = (a, b) => Math.hypot(Math.max(0, a.x - right(b), b.x - right(a)), Math.max(0, a.y - bottom(b), b.y - bottom(a)));

/** A colour as one of 512 shades, and the colour in the middle of a shade. */
const shadeOf = ([r, g, b]) => ((r >> 5) << 6) | ((g >> 5) << 3) | (b >> 5);
const colourOf = (shade) => [shade >> 6, (shade >> 3) & 7, shade & 7].map((v) => v * 32 + 16);

/** Whether a pixel is of another colour than the ground, which gets lighter and darker across a page but keeps its hue. */
function isOther(pixel, ground) {
  const f = Math.min(1.8, Math.max(0.55, (pixel[0] + pixel[1] + pixel[2]) / (ground[0] + ground[1] + ground[2])));
  return ground.some((v, c) => Math.abs(pixel[c] - v * f) > 38);
}

/**
 * The colour of the ground a whole page is printed on: the one met all over it. White labels and photos
 * may well take more room on a page of gold.
 */
function groundOf({ data, width, height }) {
  const tile = 20;
  const shades = new Map();
  const tiles = [];
  for (let top = 0; top + tile <= height; top += tile) {
    for (let left = 0; left + tile <= width; left += tile) {
      const pixels = [];
      for (let y = top; y < top + tile; y += 3) for (let x = left; x < left + tile; x += 3) pixels.push(data.subarray((y * width + x) * 3, (y * width + x) * 3 + 3));
      for (const pixel of pixels) shades.set(shadeOf(pixel), (shades.get(shadeOf(pixel)) ?? 0) + 1);
      tiles.push(pixels);
    }
  }
  const likely = [...shades].sort((a, b) => b[1] - a[1]).slice(0, 8).map(([shade]) => colourOf(shade));
  const spread = likely.map((colour) => tiles.filter((pixels) => pixels.filter((p) => !isOther(p, colour)).length > pixels.length * 0.3).length);
  return likely[spread.indexOf(Math.max(...spread))];
}

/**
 * The solid things in `box` outside of `words`, each as its place and its size in squares. Stars, twigs and
 * lettering on the ground are scattered; a package is one patch of another colour. `ground`: its colour
 * where it is known; else the commonest one there is taken.
 */
function patchesOf({ data, width }, box, words, ground = null) {
  const at = (x, y) => data.subarray((y * width + x) * 3, (y * width + x) * 3 + 3);
  const isBeside = (x, y) => words.every((hull) => x < hull.x - 2 || x > right(hull) + 2 || y < hull.y - 2 || y > bottom(hull) + 2);
  if (!ground) {
    const shades = new Map();
    for (let y = box.y; y < bottom(box); y += 1) {
      for (let x = box.x; x < right(box); x += 1) {
        if (!isBeside(x, y)) continue;
        const key = shadeOf(at(x, y));
        shades.set(key, (shades.get(key) ?? 0) + 1);
      }
    }
    if (!shades.size) return [];
    ground = colourOf([...shades].reduce((a, b) => (b[1] > a[1] ? b : a))[0]);
  }
  const differs = (pixel) => isOther(pixel, ground) && !isLabel(pixel);

  return joined(box, 0.6, (x, y) => isBeside(x, y) && differs(at(x, y)));
}

/** The patches of squares in `box` that `is` holds for in at least `share` of their pixels. */
function joined(box, share, is) {
  const columns = Math.floor(box.w / SQUARE);
  const rows = Math.floor(box.h / SQUARE);
  const solid = new Set();
  for (let square = 0; square < columns * rows; square += 1) {
    const left = box.x + (square % columns) * SQUARE;
    const top = box.y + Math.floor(square / columns) * SQUARE;
    let n = 0;
    for (let y = top; y < top + SQUARE; y += 1) for (let x = left; x < left + SQUARE; x += 1) if (is(x, y)) n += 1;
    if (n >= SQUARE * SQUARE * share) solid.add(square);
  }
  const patches = [];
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
    if (patch.length < PACKAGE_SQUARES) continue;
    const place = hullOf(patch.map((square) => ({ x: box.x + (square % columns) * SQUARE, y: box.y + Math.floor(square / columns) * SQUARE, w: SQUARE, h: SQUARE })));
    patches.push({ ...place, squares: patch.length });
  }
  return patches;
}

/**
 * `box` with its edges moved out to the ends of the packages they cut through: a bottle's neck, a lid, a
 * box that stands on the other side of its price.
 */
function withWhole(page, box, cell, hull) {
  const x = Math.max(cell.x, Math.floor(box.x - FURTHER.aside * page.width));
  const y = Math.max(cell.y, Math.floor(box.y - FURTHER.up * page.height));
  const region = { x, y, w: Math.min(right(cell), Math.ceil(right(box) + FURTHER.aside * page.width)) - x, h: Math.min(bottom(cell), Math.ceil(bottom(box) + FURTHER.down * page.height)) - y };
  // Alone on its page an offer owns all of it. Among others a thing that stands mostly outside is not its own.
  const least = cell.w === page.width && cell.h === page.height ? 0.1 : 0.4;
  // What goes on beyond the offer's cell is a picture the neighbours share.
  const goesOn = (p) => (p.x <= cell.x + SQUARE && cell.x > 0) || (p.y <= cell.y + SQUARE && cell.y > 0) || (right(p) >= right(cell) - SQUARE && right(cell) < page.width) || (bottom(p) >= bottom(cell) - SQUARE && bottom(cell) < page.height);
  let grown = box;
  for (const patch of patchesOf(page, region, [hull])) {
    // A band across the page is its foot or its heading.
    if (patch.w > page.width * 0.9 || shared(patch, box) < area(patch) * least || goesOn(patch)) continue;
    grown = hullOf([grown, patch]);
  }
  return grown;
}

/**
 * The fragment for an offer whose package does not stand where packages usually do: the nearest one on any
 * side of its price that no other offer has (`pack`), in `box` together with the price when nothing else
 * stands between them.
 */
function packageAround(page, hull, others, taken) {
  const x = Math.max(0, Math.floor(hull.x - AROUND.aside * page.width));
  const y = Math.max(0, Math.floor(hull.y - AROUND.up * page.height));
  const region = { x, y, w: Math.min(page.width, Math.ceil(right(hull) + AROUND.aside * page.width)) - x, h: Math.min(page.height, Math.ceil(bottom(hull) + AROUND.down * page.height)) - y };
  const free = patchesOf(page, region, [hull, ...others]).filter((p) => !taken.some((t) => shared(p, t) > area(p) * 0.5));
  const near = free.filter((p) => p.squares >= AROUND_SQUARES && gapOf(p, hull) <= FARTHEST * page.width);
  if (!near.length) return null;
  // A large thing a little farther off is the package, a small one right beside the price an ornament.
  const worth = (p) => p.squares / (1 + (gapOf(p, hull) / (FARTHEST * page.width)) * 2);
  const best = near.reduce((a, b) => (worth(b) > worth(a) ? b : a));
  let found = { x: best.x, y: best.y, w: best.w, h: best.h };
  // The parts of a package whose print has the colour of the ground, and the packages that stand against it.
  const parts = free.filter((p) => p !== best);
  for (let next; (next = parts.findIndex((p) => gapOf(p, found) <= SQUARE)) >= 0;) found = hullOf([found, ...parts.splice(next, 1)]);
  const both = hullOf([found, hull]);
  return { pack: found, box: others.some((o) => shared(o, both)) ? found : both };
}

/** `box` cut back so that a neighbour's package stays out of it, unless that would cut into its own words. */
function without(box, hull, pack) {
  if (!shared(box, pack)) return box;
  const gap = 4;
  const sides = [
    { ...box, h: pack.y - gap - box.y },
    { ...box, w: pack.x - gap - box.x },
    { ...box, x: right(pack) + gap, w: right(box) - right(pack) - gap },
    { ...box, y: bottom(pack) + gap, h: bottom(box) - bottom(pack) - gap },
  ].filter((side) => side.x <= hull.x && side.y <= hull.y && right(side) >= right(hull) && bottom(side) >= bottom(hull));
  return sides.length ? sides.reduce((a, b) => (area(b) > area(a) ? b : a)) : box;
}

/**
 * The fragments of one page.
 * @param {Buffer} bytes the page picture
 * @param {{id:any, box:{x:number,y:number,w:number,h:number}, opens?:'up'|'round'}[]} offers with the place of their words, in the page's pixels
 * @param {{x:number,y:number,w:number,h:number}[]} others what else stands on the page and must not be cut into
 * @returns {Promise<Map<any,{x:number,y:number,w:number,h:number,isAround:boolean}>>} id → the fragment, in the page's
 *   pixels; `isAround` when its package was only found away from the usual place, perhaps with a neighbour's beside it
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
  const kept = [];
  const left = [];
  for (const item of items) {
    const { ids, hull, cell, opens } = item;
    if (!ids.length) continue;
    if (!cell) {
      left.push(item);
      continue;
    }
    const reach = REACH[opens];
    const x = Math.max(cell.x, Math.floor(hull.x - reach.left * page.width));
    const y = Math.max(cell.y, Math.floor(hull.y - reach.up * page.height));
    const near = { x, y, w: Math.min(right(cell), Math.ceil(right(hull) + reach.right * page.width)) - x, h: Math.min(bottom(cell), Math.ceil(bottom(hull) + reach.down * page.height)) - y };
    const box = trimmed(page, near, hull, opens);
    // A band across all of it is the page's foot.
    if (patchesOf(page, box, [hull]).some((p) => p.w < box.w * 0.95 || p.h > box.h * 0.4)) kept.push({ item, box: withWhole(page, box, cell, hull), within: cell });
    else left.push(item);
  }
  // Last, when it is known which packages belong to the others.
  const whole = { x: 0, y: 0, w: page.width, h: page.height };
  for (const item of left) {
    const others = items.filter((i) => i !== item).map((i) => i.hull);
    const own = packageAround(page, item.hull, others, kept.map((k) => k.box));
    // Two bottles of oil that stand together, each with a price: one picture shows both.
    const around = own ?? packageAround(page, item.hull, others, []);
    if (!around) continue;
    if (own) for (const other of kept) other.box = without(other.box, other.item.hull, own.pack);
    kept.push({ item, box: around.box, within: whole, isAround: true });
  }
  const pad = 3;
  for (const { item, box, within, isAround = false } of kept) {
    const x = Math.max(within.x, box.x - pad) / scale;
    const y = Math.max(within.y, box.y - pad) / scale;
    const fragment = {
      x: Math.round(x),
      y: Math.round(y),
      w: Math.min(fullWidth, Math.round(Math.min(right(within), right(box) + pad) / scale)) - Math.round(x),
      h: Math.min(fullHeight, Math.round(Math.min(bottom(within), bottom(box) + pad) / scale)) - Math.round(y),
      isAround,
    };
    for (const id of item.ids) found.set(id, fragment);
  }
  return found;
}

/** How far from its price or its words a package may stand on a page where every price is known, as a share of the page's width. */
const BESIDE = 0.07;
/** A package stands over its price or on the right of it: one as near to the words, or on the left, is likelier someone else's. */
const LESS_LIKELY = 0.02;
/** Where a package that has the colour of the ground is looked for round its price, as shares of the page. */
const ROUND = { left: 0.12, right: 0.3, up: 0.16 };
/** A patch of so many squares beside a price is a package: a small jar, seen from the side. */
const BESIDE_SQUARES = 40;

/**
 * The fragments of a page on which every price box is known: each package goes to the price it stands
 * nearest to, on whatever side, and what stands by no price to nobody.
 * @param {Buffer} bytes the page picture
 * @param {{id:any, price:Object, words:Object}[]} offers with the places of their price and words, in the page's pixels
 * @param {Object[]} others the places of the other price boxes
 * @returns {Promise<Map<any,{x:number,y:number,w:number,h:number}>>} id → the fragment, in the page's pixels
 */
export async function fragmentsBeside(bytes, offers, others = []) {
  const { width: fullWidth, height: fullHeight } = await sharp(bytes).metadata();
  const page = await printedMap(bytes);
  const scale = page.width / fullWidth;
  const small = (box) => {
    const x = Math.max(0, Math.floor(box.x * scale));
    const y = Math.max(0, Math.floor(box.y * scale));
    return { x, y, w: Math.min(page.width, Math.ceil(right(box) * scale)) - x, h: Math.min(page.height, Math.ceil(bottom(box) * scale)) - y };
  };
  const items = [...offers.map(({ id, price, words }) => ({ id, price: small(price), words: small(words) })), ...others.map((box) => ({ price: small(box), words: small(box) }))];
  for (const item of items) Object.assign(item, { hull: hullOf([item.price, item.words]), packs: [] });
  const whole = { x: 0, y: 0, w: page.width, h: page.height };
  const isBand = (p) => p.x < 3 && right(p) > page.width - 5;
  const all = patchesOf(page, whole, items.flatMap((i) => [i.price, i.words]), groundOf(page));
  const patches = all.filter((p) => p.squares >= BESIDE_SQUARES && !isBand(p));
  // Nothing under its words is an offer's own.
  const later = LESS_LIKELY * page.width;
  const farFrom = (patch, item) => (patch.y > bottom(item.words) - 3 && patch.y > bottom(item.price) ? Infinity : Math.min(gapOf(patch, item.price), gapOf(patch, item.words) + later) + (right(patch) <= item.price.x ? later : 0));
  const reach = BESIDE * page.width;
  for (const patch of patches) {
    const far = items.map((item) => farFrom(patch, item));
    const least = Math.min(...far);
    // A picture that two prices stand on is shown with both.
    if (least <= reach) items.forEach((item, i) => far[i] <= least + 1 && item.packs.push(patch));
  }
  const nearestTo = (item, free) => free.map((patch) => ({ patch, far: farFrom(patch, item) })).filter((p) => p.far <= reach).sort((a, b) => a.far - b.far)[0]?.patch;
  for (const item of items.filter((i) => !i.packs.length)) {
    // Nuts on a ground of gold have its colour, but not its smoothness.
    const taken = [...items.flatMap(({ price, words, packs }) => [price, words, ...packs]), ...all.filter(isBand)];
    const isFree = (x, y) => taken.every((b) => x < b.x - 2 || x > right(b) + 2 || y < b.y - 2 || y > bottom(b) + 2);
    const x = Math.max(0, Math.floor(item.price.x - ROUND.left * page.width));
    const y = Math.max(0, Math.floor(item.price.y - ROUND.up * page.height));
    const round = { x, y, w: Math.min(page.width, Math.ceil(right(item.price) + ROUND.right * page.width)) - x, h: bottom(item.hull) - y };
    const own = nearestTo(item, joined(round, 0.3, (px, py) => page.map[py * page.width + px] && isFree(px, py)).filter((p) => p.squares >= BESIDE_SQUARES));
    if (own) item.packs.push(own);
  }
  for (const item of items.filter((i) => !i.packs.length)) {
    // Between two prices stands the package of the one that would be left without any.
    const rich = items.filter((i) => i.packs.length > 1);
    const own = nearestTo(item, rich.flatMap((i) => i.packs));
    if (!own) continue;
    for (const other of rich) if (other.packs.length > 1) other.packs = other.packs.filter((p) => p !== own);
    item.packs.push(own);
  }
  const found = new Map();
  const pad = 3;
  for (const item of items) {
    if (item.id === undefined || !item.packs.length) continue;
    let box = hullOf([item.hull, ...item.packs]);
    for (const other of items) if (other !== item && shared(other.hull, box)) box = without(box, item.hull, other.hull);
    const x = Math.max(0, Math.round((box.x - pad) / scale));
    const y = Math.max(0, Math.round((box.y - pad) / scale));
    found.set(item.id, { x, y, w: Math.min(fullWidth, Math.round((right(box) + pad) / scale)) - x, h: Math.min(fullHeight, Math.round((bottom(box) + pad) / scale)) - y });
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

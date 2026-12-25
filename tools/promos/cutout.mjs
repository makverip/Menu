/**
 * Cuts a product's bare package out of a picture: no background, no price tag, no plate, no words of
 * the leaflet. Runs a background-removal network (BiRefNet lite, MIT licence) on this machine; nothing
 * is sent anywhere. A package that cannot be had whole and clean is refused: the app then shows its own
 * drawing of the product.
 */
import { createHash } from 'node:crypto';
import { existsSync } from 'node:fs';
import { mkdir, readFile, rename, writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import * as ort from 'onnxruntime-node';
import sharp from 'sharp';
import { MAX_PHOTO_BYTES } from '../../lib/chains/feed.js';
import { findBoxes, loadPage } from './biedronka-ocr.mjs';

const MODEL = {
  file: 'birefnet_lite.onnx',
  url: 'https://huggingface.co/onnx-community/BiRefNet_lite-ONNX/resolve/main/onnx/model.onnx',
  sha256: '5600024376f572a557870a5eb0afb1e5961636bef4e1e22132025467d0f03333',
};
const SIDE = 1024;
const MEAN = [0.485, 0.456, 0.406];
const STD = [0.229, 0.224, 0.225];

/** How far above and below its box and words a package may reach. */
const REACH = 130;
/** More of one flat colour than this is no package but something printed over it. */
const PLATE_SHARE = 0.04;
/** A colour step from the page's ground that no soft shadow makes. */
const UNLIKE_GROUND = 110;

const right = (b) => b.x + b.w;
const bottom = (b) => b.y + b.h;
const overlap = (a0, a1, b0, b1) => Math.min(a1, b1) - Math.max(a0, b0);

async function modelIn(dir) {
  const path = join(dir, MODEL.file);
  if (existsSync(path)) return path;
  await mkdir(dir, { recursive: true });
  const res = await fetch(MODEL.url);
  if (!res.ok) throw new Error(`HTTP ${res.status} ${MODEL.url}`);
  const bytes = Buffer.from(await res.arrayBuffer());
  const hash = createHash('sha256').update(bytes).digest('hex');
  if (hash !== MODEL.sha256) throw new Error(`the model downloaded has another hash: ${hash}`);
  await writeFile(`${path}.part`, bytes);
  await rename(`${path}.part`, path);
  return path;
}

/** The connected areas of a mask, largest first: {size, x, y, w, h, label}. */
function islands(solid, width, height) {
  const label = new Int32Array(width * height);
  const found = [];
  const stack = [];
  for (let start = 0; start < solid.length; start += 1) {
    if (!solid[start] || label[start]) continue;
    const id = found.length + 1;
    const box = { id, size: 0, x0: width, y0: height, x1: 0, y1: 0 };
    label[start] = id;
    stack.push(start);
    while (stack.length) {
      const p = stack.pop();
      const x = p % width;
      const y = (p - x) / width;
      box.size += 1;
      box.x0 = Math.min(box.x0, x);
      box.x1 = Math.max(box.x1, x);
      box.y0 = Math.min(box.y0, y);
      box.y1 = Math.max(box.y1, y);
      for (const [q, ok] of [[p - 1, x > 0], [p + 1, x < width - 1], [p - width, y > 0], [p + width, y < height - 1]]) {
        if (ok && solid[q] && !label[q]) {
          label[q] = id;
          stack.push(q);
        }
      }
    }
    found.push({ id, size: box.size, x: box.x0, y: box.y0, w: box.x1 - box.x0 + 1, h: box.y1 - box.y0 + 1 });
  }
  return { label, found: found.sort((a, b) => b.size - a.size) };
}

/**
 * The background-removal network: `(rgb, width, height)` → 0..255 a pixel, how surely it belongs to the
 * thing pictured. Needs about 6 GB of memory for a moment, so pictures go one after another.
 */
export async function createSegmenter({ cacheDir }) {
  const session = await ort.InferenceSession.create(await modelIn(cacheDir), { graphOptimizationLevel: 'all', enableCpuMemArena: false, enableMemPattern: false, intraOpNumThreads: 6 });

  async function maskOf(rgb, width, height) {
    const small = await sharp(rgb, { raw: { width, height, channels: 3 } }).resize(SIDE, SIDE, { fit: 'fill' }).raw().toBuffer();
    const input = new Float32Array(3 * SIDE * SIDE);
    for (let i = 0; i < SIDE * SIDE; i += 1) {
      for (let c = 0; c < 3; c += 1) input[c * SIDE * SIDE + i] = (small[i * 3 + c] / 255 - MEAN[c]) / STD[c];
    }
    const out = await session.run({ [session.inputNames[0]]: new ort.Tensor('float32', input, [1, 3, SIDE, SIDE]) });
    const raw = out[session.outputNames.at(-1)].data;
    let isLogit = false;
    for (let i = 0; i < raw.length; i += 97) if (raw[i] < -0.01 || raw[i] > 1.01) { isLogit = true; break; }
    const mask = Buffer.alloc(SIDE * SIDE);
    for (let i = 0; i < mask.length; i += 1) mask[i] = Math.round(255 * (isLogit ? 1 / (1 + Math.exp(-raw[i])) : raw[i]));
    return sharp(mask, { raw: { width: SIDE, height: SIDE, channels: 1 } }).resize(width, height, { fit: 'fill' }).extractChannel(0).raw().toBuffer();
  }

  return { maskOf, close: () => session.release() };
}

/** `maskOf`: see createSegmenter. */
export function createCutter({ maskOf }) {
  /** The picture with its mask for transparency, trimmed, as a small WebP. */
  async function pack(rgb, mask, width, height, box) {
    const rgba = Buffer.alloc(width * height * 4);
    for (let i = 0; i < mask.length; i += 1) {
      rgb.copy(rgba, i * 4, i * 3, i * 3 + 3);
      rgba[i * 4 + 3] = mask[i];
    }
    // A bag of nuts is all detail: such a picture is made plainer until the server takes it.
    let webp;
    for (const [side, quality] of [[420, 80], [420, 60], [360, 50], [260, 40]]) {
      webp = await sharp(rgba, { raw: { width, height, channels: 4 } })
        .extract({ left: box.x, top: box.y, width: box.w, height: box.h })
        .resize(side, side, { fit: 'inside', withoutEnlargement: true })
        .extend({ top: 6, bottom: 6, left: 6, right: 6, background: { r: 0, g: 0, b: 0, alpha: 0 } })
        .webp({ quality, alphaQuality: 85, effort: 5 })
        .toBuffer();
      if (webp.length <= MAX_PHOTO_BYTES) break;
    }
    return webp;
  }

  /** From a picture of the product alone on a plain ground. @returns {Promise<{webp:Buffer}|{why:string}>} */
  async function fromProductPicture(bytes) {
    const image = sharp(bytes, { limitInputPixels: 60_000_000 }).resize(900, 900, { fit: 'inside', withoutEnlargement: true });
    const { data, info } = await image.clone().ensureAlpha().raw().toBuffer({ resolveWithObject: true });
    const { width, height } = info;
    if (Math.min(width, height) < 60) return { why: 'the picture is too small' };
    const alpha = Buffer.alloc(width * height);
    let clear = 0;
    for (let i = 0; i < alpha.length; i += 1) {
      alpha[i] = data[i * 4 + 3];
      if (alpha[i] < 10) clear += 1;
    }
    const rgb = await sharp(data, { raw: { width, height, channels: 4 } }).flatten({ background: '#ffffff' }).raw().toBuffer();
    const mask = clear > alpha.length * 0.02 ? alpha : await maskOf(rgb, width, height);
    const { found } = islands(mask.map((m) => (m > 100 ? 1 : 0)), width, height);
    const kept = found.filter((b) => b.size > 0.02 * found[0].size);
    if (!kept.length || kept[0].size < width * height * 0.04) return { why: 'nothing stands out from the ground' };
    if (kept.length > 6) return { why: 'the picture is in pieces' };
    const x = Math.min(...kept.map((b) => b.x));
    const y = Math.min(...kept.map((b) => b.y));
    const box = { x, y, w: Math.max(...kept.map(right)) - x, h: Math.max(...kept.map(bottom)) - y };
    return { webp: await pack(rgb, mask, width, height, box) };
  }

  /** The part of the page the product of `area` stands in: beside its box, up to the next offers. */
  function cellOf(area, areas, page) {
    const own = [area.box, area.words].filter(Boolean);
    const top = Math.min(...own.map((b) => b.y));
    const foot = Math.max(...own.map(bottom));
    const left = Math.min(...own.map((b) => b.x));
    const others = areas.filter((a) => a !== area).flatMap((a) => [a.box, a.words]).filter(Boolean);
    // Bottles stand taller than their box and its words together.
    let cell = { x: Math.max(0, left - 16), y: Math.max(60, top - REACH), r: page.width, b: Math.min(page.height, foot + REACH) };
    for (const o of others) {
      const besides = overlap(o.y, bottom(o), top, foot) > 12;
      if (besides && o.x > left + 60) cell.r = Math.min(cell.r, o.x - 6);
    }
    for (const o of others) {
      if (overlap(o.x, right(o), cell.x, cell.r) <= 8) continue;
      if (bottom(o) <= top + 10) cell.y = Math.max(cell.y, bottom(o) + 4);
      if (o.y >= foot - 10) cell.b = Math.min(cell.b, o.y - 4);
    }
    cell = { x: cell.x, y: cell.y, w: Math.round(cell.r - cell.x), h: Math.round(cell.b - cell.y) };
    return cell.w >= 120 && cell.h >= 120 ? cell : null;
  }

  /**
   * From a leaflet page. `areas`: every offer's place on it; `words`: other printed words, {x,y,w,h}.
   * `hiddenLimit`: the share of the outline that may lie against a price box.
   * @returns {Promise<{webp:Buffer}|{why:string}>}
   */
  async function fromPage(page, area, areas, { words = [], hiddenLimit = 0.03 } = {}) {
    const cell = cellOf(area, areas, page);
    if (!cell) return { why: 'no room for a picture beside the offer' };
    const { x: left, y: top, w: width, h: height } = cell;
    const rgb = Buffer.alloc(width * height * 3);
    for (let y = 0; y < height; y += 1) page.data.copy(rgb, y * width * 3, ((top + y) * page.width + left) * 3, ((top + y) * page.width + left + width) * 3);

    // Everything printed over the picture: boxes, labels, words.
    const boxes = findBoxes(page);
    const columns = boxes.groups.flatMap((g) => [g.price, ...g.boxes]).filter(Boolean);
    const printed = [
      ...columns, ...boxes.pairs.flatMap((p) => [p.label, p.value]), ...boxes.lowest.flatMap((p) => [p.label, p.value]), ...boxes.cardLabels,
      // The app's label stands in line with a price box; anything else red of that size is a lid or a logo on the package.
      ...boxes.redLabels.filter((l) => columns.some((c) => Math.abs(c.x - l.x) <= 16)), ...areas.flatMap((a) => [a.box, a.words]), ...words,
    ].filter(Boolean).map((b) => ({ x: b.x - left - 3, y: b.y - top - 3, w: b.w + 6, h: b.h + 6 }));
    const covered = new Uint8Array(width * height);
    for (const b of printed) {
      for (let y = Math.max(0, b.y); y < Math.min(height, bottom(b)); y += 1) covered.fill(1, y * width + Math.min(width, Math.max(0, b.x)), y * width + Math.max(0, Math.min(width, right(b))));
    }
    const ground = groundColour(rgb, covered, width, height);
    const cleaned = Buffer.from(rgb);
    for (let i = 0; i < covered.length; i += 1) if (covered[i]) for (let c = 0; c < 3; c += 1) cleaned[i * 3 + c] = ground[c];

    const mask = await maskOf(cleaned, width, height);
    for (let i = 0; i < covered.length; i += 1) if (covered[i]) mask[i] = 0;
    const { label, found } = islands(mask.map((m) => (m > 110 ? 1 : 0)), width, height);
    // A neighbour's package looks in at the edge; this offer's own stands free in the middle.
    const atEdge = (b) => b.x <= 1 || b.y <= 1 || right(b) >= width - 1 || bottom(b) >= height - 1;
    const free = found.filter((b) => !atEdge(b));
    if (!free.length || free[0].size < 3500 || found[0].size > 2.5 * free[0].size) return { why: found[0]?.size >= 3500 ? 'the package runs into the next offer' : 'no package beside the offer' };
    const main = free[0];
    const kept = free.filter((b) => b.size >= main.size * 0.25);
    if (kept.length > 4) return { why: 'the picture is in pieces' };
    const ids = new Set(kept.map((b) => b.id));
    // A package that runs under a box or out of the cell is not whole.
    let hidden = 0;
    let rim = 0;
    let soft = 0;
    for (let y = 0; y < height; y += 1) {
      for (let x = 0; x < width; x += 1) {
        const i = y * width + x;
        if (!ids.has(label[i])) continue;
        if (mask[i] < 200) soft += 1;
        if (!label[i - 1] || !label[i + 1] || !label[i - width] || !label[i + width]) {
          rim += 1;
          if (covered[i - 1] || covered[i + 1] || covered[i - width] || covered[i + width]) hidden += 1;
        }
      }
    }
    const size = kept.reduce((n, b) => n + b.size, 0);
    const hiddenShare = hidden / rim;
    if (hiddenShare > hiddenLimit) return { why: 'a price box covers part of the package' };
    const flat = flatColourShare(rgb, label, ids);
    if (flat > PLATE_SHARE) return { why: 'a plate of the leaflet stands on the package' };
    if (soft > 0.25 * size) return { why: 'the outline is not certain' };
    for (let i = 0; i < mask.length; i += 1) if (!ids.has(label[i]) && mask[i] > 0 && !nearIsland(label, ids, i, width, height)) mask[i] = 0;
    const x = Math.max(0, Math.min(...kept.map((b) => b.x)) - 1);
    const y = Math.max(0, Math.min(...kept.map((b) => b.y)) - 1);
    const box = { x, y, w: Math.min(width, Math.max(...kept.map(right)) + 1) - x, h: Math.min(height, Math.max(...kept.map(bottom)) + 1) - y };
    if (Math.min(box.w, box.h) < 45) return { why: 'the package is too small' };
    // Something as unlike the ground as the package, left out right beside it: a dark foot the network took for shadow.
    let missed = 0;
    const [mx, my] = [Math.round(box.w * 0.08), Math.round(box.h * 0.08)];
    for (let py = Math.max(0, box.y - my); py < Math.min(height, bottom(box) + my); py += 1) {
      for (let px = Math.max(0, box.x - mx); px < Math.min(width, right(box) + mx); px += 1) {
        const i = py * width + px;
        if (mask[i] < 40 && !covered[i] && [0, 1, 2].some((c) => Math.abs(rgb[i * 3 + c] - ground[c]) > UNLIKE_GROUND)) missed += 1;
      }
    }
    if (missed > 0.05 * size) return { why: 'part of the package was missed' };
    return { webp: await pack(rgb, mask, width, height, box), marks: { hidden: hiddenShare, flat, missed: missed / size } };
  }

  return { fromProductPicture, fromPage };
}

/**
 * Share of the cut-out that is one and the same strong colour. Print a plate ("Tylko w wybranych
 * sklepach") and every pixel of it is equal; a package in a photograph has light and shade.
 */
function flatColourShare(rgb, label, ids) {
  const buckets = new Map();
  let size = 0;
  const strong = (i) => Math.max(rgb[i * 3], rgb[i * 3 + 1], rgb[i * 3 + 2]) - Math.min(rgb[i * 3], rgb[i * 3 + 1], rgb[i * 3 + 2]) > 110;
  for (let i = 0; i < label.length; i += 1) {
    if (!ids.has(label[i])) continue;
    size += 1;
    if (!strong(i)) continue;
    const key = (rgb[i * 3] << 16) | (rgb[i * 3 + 1] << 8) | rgb[i * 3 + 2];
    buckets.set(key, (buckets.get(key) ?? 0) + 1);
  }
  const [top] = [...buckets].sort((a, b) => b[1] - a[1]);
  if (!top) return 0;
  const [r, g, b] = [top[0] >> 16, (top[0] >> 8) & 255, top[0] & 255];
  let same = 0;
  for (const [key, count] of buckets) {
    if (Math.abs((key >> 16) - r) <= 2 && Math.abs(((key >> 8) & 255) - g) <= 2 && Math.abs((key & 255) - b) <= 2) same += count;
  }
  return same / size;
}

function nearIsland(label, ids, i, width, height) {
  const x = i % width;
  const y = (i - x) / width;
  for (let dy = -2; dy <= 2; dy += 1) {
    for (let dx = -2; dx <= 2; dx += 1) {
      const nx = x + dx;
      const ny = y + dy;
      if (nx >= 0 && ny >= 0 && nx < width && ny < height && ids.has(label[ny * width + nx])) return true;
    }
  }
  return false;
}

/** The middle colour of the uncovered pixels along the cell's edge. */
function groundColour(rgb, covered, width, height) {
  const seen = [[], [], []];
  for (let i = 0; i < covered.length; i += 1) {
    const x = i % width;
    const y = (i - x) / width;
    if (covered[i] || (x > 6 && y > 6 && x < width - 7 && y < height - 7)) continue;
    for (let c = 0; c < 3; c += 1) seen[c].push(rgb[i * 3 + c]);
  }
  return seen.map((s) => (s.length ? s.sort((a, b) => a - b)[s.length >> 1] : 255));
}

export { loadPage };

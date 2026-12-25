/** The rules of the cutter, with a made-up mask in place of the network. Run: npm test --prefix tools/promos */
import test from 'node:test';
import assert from 'node:assert/strict';
import sharp from 'sharp';
import { MAX_PHOTO_BYTES } from '../../lib/chains/feed.js';
import { createCutter, loadPage } from './cutout.mjs';

const noModel = createCutter({ maskOf: async () => assert.fail('the network was asked') });
const svg = (w, h, body) => sharp(Buffer.from(`<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}">${body}</svg>`)).png().toBuffer();

test('a picture that has no background needs no network and is cut to the package', async () => {
  const { webp } = await noModel.fromProductPicture(await svg(400, 400, '<rect x="100" y="50" width="200" height="300" fill="#336699"/>'));
  const { width, height, hasAlpha } = await sharp(webp).metadata();
  assert.ok(hasAlpha);
  assert.ok(Math.abs(width / height - 200 / 300) < 0.03, `${width}x${height}`);
});

test('a picture full of detail is made small enough for the server', async () => {
  const side = 500;
  const rgba = Buffer.alloc(side * side * 4);
  let seed = 7;
  for (let i = 0; i < side * side; i += 1) {
    const inside = i % side > 40 && i % side < 460 && i > side * 40 && i < side * 460;
    for (let c = 0; c < 3; c += 1) rgba[i * 4 + c] = (seed = (seed * 1103515245 + 12345) & 0x7fffffff) >> 16;
    rgba[i * 4 + 3] = inside ? 255 : 0;
  }
  const { webp } = await noModel.fromProductPicture(await sharp(rgba, { raw: { width: side, height: side, channels: 4 } }).png().toBuffer());
  assert.ok(webp.length <= MAX_PHOTO_BYTES, `${webp.length} bytes`);
});

test('a picture in pieces is refused', async () => {
  const dots = Array.from({ length: 9 }, (_, i) => `<rect x="${20 + (i % 3) * 130}" y="${20 + Math.floor(i / 3) * 130}" width="90" height="90" fill="#336699"/>`).join('');
  assert.match((await noModel.fromProductPicture(await svg(400, 400, dots))).why, /pieces/);
});

// A page: a yellow price box at the left, the package at `x`, `extra` on top.
const PAGE = { width: 1146, height: 1800 };
const area = { box: { x: 100, y: 800, w: 150, h: 150 }, words: { x: 100, y: 960, w: 180, h: 40 } };
async function cut({ x = 330, extra = '' } = {}) {
  const page = await loadPage(await svg(PAGE.width, PAGE.height,
    `<defs><linearGradient id="g"><stop offset="0" stop-color="#447755"/><stop offset="1" stop-color="#88bb99"/></linearGradient></defs>
     <rect width="100%" height="100%" fill="#fff4e0"/><rect x="${x}" y="760" width="200" height="260" fill="url(#g)"/>
     <rect x="100" y="800" width="150" height="150" fill="#ffff00"/>${extra}`));
  // The network sees whatever is unlike the ground.
  const maskOf = async (rgb, width, height) => {
    const mask = new Uint8Array(width * height);
    for (let i = 0; i < mask.length; i += 1) mask[i] = Math.abs(rgb[i * 3] - 0xff) + Math.abs(rgb[i * 3 + 2] - 0xe0) > 60 ? 255 : 0;
    return mask;
  };
  return createCutter({ maskOf }).fromPage(page, area, [area]);
}

test('the package beside a price box is cut out alone', async () => {
  const { webp, why } = await cut();
  assert.ok(webp, why);
  const { width, height } = await sharp(webp).metadata();
  assert.ok(Math.abs(width / height - 200 / 260) < 0.04, `${width}x${height}`);
});

test('a package under the price box is refused', async () => {
  assert.match((await cut({ x: 200 })).why, /price box/);
});

test('a plate of the leaflet on the package is refused', async () => {
  assert.match((await cut({ extra: '<rect x="350" y="860" width="160" height="60" fill="#ffcc00"/>' })).why, /plate/);
});

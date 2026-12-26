import test from 'node:test';
import assert from 'node:assert/strict';
import { fileURLToPath } from 'node:url';
import sharp from 'sharp';
import { colourBoxes, giftStrip, headingBands, percentDigits, piecesOf, priceGroups } from './auchan-page.mjs';
import { readDigit } from './auchan-digits.mjs';
import { GLYPH_H, GLYPH_W } from './digits.mjs';
import { findChrome } from './site-page.mjs';

// Drawn pages: no picture of a real leaflet is kept here.

const RED = '#e2001a';
const YELLOW = '#ffee00';
const BLUE = '#009fe3';
const GOLD = '#c9a24a';

async function drawn(inner, width = 1264, height = 1900, ground = GOLD) {
  const svg = `<svg width="${width}" height="${height}"><rect width="${width}" height="${height}" fill="${ground}"/>${inner}</svg>`;
  const { data, info } = await sharp(Buffer.from(svg)).removeAlpha().raw().toBuffer({ resolveWithObject: true });
  return { data, width: info.width, height: info.height };
}
const rect = (x, y, w, h, fill) => `<rect x="${x}" y="${y}" width="${w}" height="${h}" fill="${fill}"/>`;
const near = (a, b) => ['x', 'y', 'w', 'h'].every((k) => Math.abs(a[k] - b[k]) <= 3);

test('price boxes are found by their colour, and a page of that colour is none', async () => {
  const boxes = colourBoxes(await drawn(rect(100, 400, 190, 90, RED) + rect(100, 360, 200, 40, YELLOW) + rect(600, 400, 190, 90, BLUE) + rect(0, 1000, 1264, 500, RED)));
  assert.ok(boxes.some((b) => b.colour === 'red' && near(b, { x: 100, y: 400, w: 190, h: 90 })));
  assert.ok(boxes.some((b) => b.colour === 'yellow' && near(b, { x: 100, y: 360, w: 200, h: 40 })));
  assert.ok(boxes.some((b) => b.colour === 'blue' && near(b, { x: 600, y: 400, w: 190, h: 90 })));
  assert.equal(boxes.filter((b) => b.y >= 900).length, 0);
});

test('a box is still found when a package of its colour stands against it', async () => {
  const boxes = colourBoxes(await drawn(rect(100, 400, 190, 90, BLUE) + `<path d="M286 440L340 140L640 60L720 560L330 640z" fill="${BLUE}"/>`));
  const box = boxes.find((b) => b.colour === 'blue');
  assert.ok(box, 'the box is found');
  assert.ok(Math.abs(box.x - 100) <= 6 && Math.abs(box.y - 400) <= 6 && Math.abs(box.h - 90) <= 12, JSON.stringify(box));
});

test('banners over a price belong to it, in order, and those of the next price do not', () => {
  const box = (x, y, w, h, colour) => ({ x, y, w, h, colour });
  const price = box(100, 400, 190, 90, 'red');
  const second = box(100, 362, 200, 36, 'red');
  const percent = box(100, 320, 200, 40, 'yellow');
  const deal = box(200, 490, 90, 40, 'yellow');
  const other = box(500, 400, 190, 90, 'red');
  const far = box(500, 300, 190, 40, 'yellow');
  const groups = priceGroups([price, second, percent, deal, other, far], (b) => b === price || b === other);
  assert.equal(groups.length, 2);
  assert.deepEqual(groups[0].above, [percent, second]);
  assert.deepEqual(groups[0].place, { x: 100, y: 320, w: 200, h: 210 });
  assert.deepEqual(groups[1].above, []);
});

test('"GRATIS" set upright: the yellow strip in the end of the banner, not its yellow "1"', async () => {
  const banner = { x: 100, y: 200, w: 380, h: 190, colour: 'red' };
  const one = rect(330, 220, 40, 150, YELLOW);
  const page = await drawn(rect(100, 200, 380, 190, RED) + one + rect(425, 205, 46, 180, YELLOW));
  const strip = giftStrip(page, banner);
  assert.ok(strip && near(strip, { x: 427, y: 207, w: 42, h: 176 }), JSON.stringify(strip));
  assert.equal(giftStrip(await drawn(rect(100, 200, 380, 190, RED) + one), banner), null);
});

test('dark red bands with the headings of a page', async () => {
  const bands = headingBands(await drawn(rect(60, 300, 800, 60, '#8c1018') + rect(60, 600, 190, 90, '#8c1018')));
  assert.equal(bands.length, 1);
  assert.ok(near(bands[0], { x: 60, y: 300, w: 800, h: 60 }));
});

/** Light shapes on black, as the ink of a banner. */
async function ink(shapes, width = 400, height = 100) {
  const { data } = await drawn(shapes, width, height, '#000');
  return { data: Uint8Array.from({ length: width * height }, (_, i) => data[i * 3]), width, height };
}
const digit = (x, h = 60) => rect(x, 20, 34, h, '#fff');
const ring = (x, y, d) => `<circle cx="${x + d / 2}" cy="${y + d / 2}" r="${d / 2 - 4}" fill="none" stroke="#fff" stroke-width="8"/>`;

test('the digits of a percentage end at the ring of its sign', async () => {
  const found = percentDigits(await ink(digit(20) + digit(62) + ring(104, 20, 30) + rect(200, 40, 20, 30, '#fff')));
  assert.deepEqual(found.map((d) => Math.round(d.x / 10)), [2, 6]);
});

test('digits without the sign after them, or three of them, are no percentage', async () => {
  assert.deepEqual(percentDigits(await ink(digit(20) + digit(62))), []);
  assert.deepEqual(percentDigits(await ink(digit(20) + digit(62) + digit(104) + ring(146, 20, 30))), []);
});

test('columns standing side by side come apart, and a stray mark before a line goes', () => {
  const word = (text, x, conf = 95) => ({ text, conf, x, y: 100, w: text.length * 10, h: 14 });
  const [left, right] = piecesOf([[word('|', 10), word('Awokado', 30), word('hass', 106), word('Mango', 400)]]);
  assert.equal(left.text, 'Awokado hass');
  assert.equal(left.left, 30);
  assert.equal(right.text, 'Mango');
});

test('a shape like none of the samples is not guessed to be a digit', () => {
  assert.equal(readDigit({ cells: new Array(GLYPH_W * GLYPH_H).fill(9), aspect: 0.6 }), '');
});

test('Chrome is the one named, and its absence is told', async () => {
  const here = fileURLToPath(import.meta.url);
  assert.equal(await findChrome({ PROMO_CHROME: here }, 'linux'), here);
  await assert.rejects(findChrome({ PATH: '/nowhere' }, 'linux'), /Chrome is not installed/);
});

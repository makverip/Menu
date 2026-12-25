import test from 'node:test';
import assert from 'node:assert/strict';
import sharp from 'sharp';
import { MAX_PHOTO_BYTES } from '../../lib/chains/feed.js';
import { addLeafletPhotos } from './collect.mjs';
import { cutFragment, fragmentsOf } from './leaflet-crop.mjs';
import { leafletPhotoId, makeLeafletPhotos } from './leaflet-photos.mjs';
import { fit, placesOf } from './lidl-page.mjs';

const PAGE = { width: 1420, height: 2400 };
const inside = (a, b) => a.x >= b.x && a.y >= b.y && a.x + a.w <= b.x + b.w && a.y + a.h <= b.y + b.h;

/** Words of a product as Lidl prints them: white lines, the yellow price, "cena regularna". */
function printed(x, y, lines, price) {
  const words = lines.flatMap((line, i) => {
    let at = x;
    return line.split(' ').map((text) => {
      const word = { text, x: at, y: y + i * 28, w: text.length * 11, h: 20, isYellow: false };
      at += word.w + 6;
      return word;
    });
  });
  const foot = y + lines.length * 28 + 60;
  return [...words, { text: price, x, y: foot, w: 160, h: 90, isYellow: true }, { text: 'regularna', x, y: foot + 120, w: 123, h: 25, isYellow: true }];
}

const cheese = [
  ...printed(43, 200, ['pilos', 'ser gouda', 'w plastrach', '300 g', '1kg = 28,30'], '8,49'),
  ...printed(506, 200, ['pilos', 'ser gouda', 'w plastrach, xxl', '500 g', '1kg = 23,98'], '11,99'),
  ...printed(43, 1200, ['pilos', 'ser salami', 'w plastrach', '300 g'], '8,99'),
];

test('an offer is placed where its name stands with its own size and price', () => {
  const offers = [{ name: 'Ser gouda w plastrach, XXL Pilos 500 g', price: 11.99 }, { name: 'Ser gouda w plastrach Pilos 300 g', price: 8.49 }];
  const { places, others } = placesOf(offers, cheese, PAGE);
  assert.deepEqual(places.map((p) => [p.x, p.y]), [[506, 200], [43, 200]]);
  assert.equal(others.length, 1, 'the salami keeps its place');
});

test('what is not on the page gets no place, however alike', () => {
  assert.deepEqual(placesOf([{ name: 'Ser gouda w plastrach Pilos 150 g', price: 4.49 }, { name: 'Ser edam w plastrach Pilos 300 g', price: 8.49 }], cheese, PAGE).places, [null, null]);
  // On a page other than its own the price has to agree, not only the size.
  const other = { name: 'Ser gouda w plastrach Pilos 300 g', price: 7.99 };
  assert.ok(placesOf([other], cheese, PAGE).places[0]);
  assert.equal(placesOf([{ ...other, onOtherPage: true }], cheese, PAGE).places[0], null);
});

test('the price of a kilogram is not taken for the size', () => {
  const item = { lines: ['pilos', 'sergouda', '1kg=2398'], prices: ['1199'] };
  assert.equal(fit({ name: 'Ser gouda Pilos 1 kg', price: 22.99 }, item), 0);
  assert.ok(fit({ name: 'Ser gouda Pilos 1 kg', price: 11.99 }, item) > 0);
});

/** A page with two products in a row and one under them: words at the left, the package at the right. */
async function drawnPage() {
  const cell = (x, y, colour) => `<rect x="${x + 160}" y="${y}" width="200" height="260" fill="${colour}"/><path d="M${x + 170} ${y + 130}h180" stroke="#fff" stroke-width="250" stroke-dasharray="6 6"/><rect x="${x}" y="${y + 40}" width="120" height="180" fill="#fff"/>`;
  const svg = `<svg width="1000" height="1400"><rect width="1000" height="1400" fill="#e11"/>${cell(40, 200, '#00f')}${cell(540, 200, '#0a0')}${cell(40, 800, '#808')}</svg>`;
  return sharp(Buffer.from(svg)).png().toBuffer();
}
const wordsAt = (x, y) => ({ x, y: y + 40, w: 120, h: 180 });
const packAt = (x, y) => ({ x: x + 160, y, w: 200, h: 260 });

for (const opens of ['up', 'round']) {
  test(`a fragment holds the offer's package and no neighbour's (${opens})`, async () => {
    const bytes = await drawnPage();
    const found = await fragmentsOf(bytes, [{ id: 'blue', box: wordsAt(40, 200), opens }, { id: 'purple', box: wordsAt(40, 800), opens }], [wordsAt(540, 200)]);
    const near = (box) => ({ x: box.x - 8, y: box.y - 8, w: box.w + 16, h: box.h + 16 });
    for (const [id, x, y] of [['blue', 40, 200], ['purple', 40, 800]]) {
      assert.ok(inside(packAt(x, y), near(found.get(id))), `${id} is whole: ${JSON.stringify(found.get(id))}`);
      assert.ok(inside(wordsAt(x, y), near(found.get(id))));
    }
    assert.ok(found.get('blue').x + found.get('blue').w <= 545, 'the green one stays out');
    assert.ok(found.get('blue').y + found.get('blue').h <= 800, 'and the purple one');
    const webp = await cutFragment(bytes, found.get('blue'));
    assert.ok(webp.length <= MAX_PHOTO_BYTES);
    assert.equal((await sharp(webp).metadata()).format, 'webp');
  });
}

test('words with only a price label and stars beside them make no picture', async () => {
  const svg = '<svg width="1000" height="1400"><rect width="1000" height="1400" fill="#e11"/><rect x="40" y="240" width="120" height="180" fill="#fff"/><rect x="180" y="240" width="200" height="60" fill="#fd0"/><path d="M200 340h9M260 380h9M300 330h9M340 400h9" stroke="#fff" stroke-width="9"/></svg>';
  assert.equal((await fragmentsOf(await sharp(Buffer.from(svg)).png().toBuffer(), [{ id: 'a', box: wordsAt(40, 200) }])).size, 0);
});

const dino = (more = {}) => ({ storeId: 'dino', name: 'Kawa Tchibo 250 g', price: 9.99, box: '', leaflet: { id: '388', page: 3 }, picture: { url: 'https://dino.test/kawa.webp', page: null, area: null }, ...more });

test("a chain's own product photo comes on white", async () => {
  const clear = await sharp({ create: { width: 900, height: 600, channels: 4, background: { r: 0, g: 0, b: 0, alpha: 0 } } }).webp().toBuffer();
  const got = [];
  await makeLeafletPhotos([dino(), dino({ name: 'Kawa Tchibo 500 g' })], { fetchPicture: async () => clear, onPhoto: (offer, webp) => { got.push([offer.name, webp]); } });
  assert.deepEqual(got.map(([name]) => name), ['Kawa Tchibo 250 g', 'Kawa Tchibo 500 g']);
  const { data, info } = await sharp(got[0][1]).raw().toBuffer({ resolveWithObject: true });
  assert.deepEqual([info.width, info.height, info.channels], [480, 320, 3]);
  assert.ok(data[0] > 250);
});

test('a photo is made once, and only named once it has been sent', async () => {
  const [old, fresh, off, failing] = [dino(), dino({ name: 'Herbata Lipton' }), dino({ name: 'Kakao DecoMorreno' }), dino({ name: 'Cukier' })];
  const sent = [];
  const made = [];
  await addLeafletPhotos([old, fresh, off, failing], {
    known: new Set([leafletPhotoId(old)]),
    isWanted: (o) => o !== off,
    putPhotos: async (photos) => { sent.push(...photos.map((p) => p.id)); },
    make: async (offers, { onPhoto }) => { for (const o of offers) { made.push(o.name); if (o !== failing) await onPhoto(o, Buffer.from('x')); } },
  });
  assert.deepEqual(made, ['Herbata Lipton', 'Cukier']);
  assert.deepEqual(sent, [leafletPhotoId(fresh)]);
  assert.deepEqual([old, fresh, off, failing].map((o) => o.leafletPhoto), [leafletPhotoId(old), leafletPhotoId(fresh), '', '']);
});

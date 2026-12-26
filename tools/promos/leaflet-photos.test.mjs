import test from 'node:test';
import assert from 'node:assert/strict';
import sharp from 'sharp';
import { MAX_PHOTO_BYTES } from '../../lib/chains/feed.js';
import { addLeafletPhotos } from './collect.mjs';
import { cutFragment, fragmentsBeside, fragmentsOf } from './leaflet-crop.mjs';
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

test('a missed word does not lose the place, another brand does', () => {
  const offer = { name: 'Deser twarogowy wysokobiałkowy Pilos 125 g', price: 3.39 };
  // "twarogowy" came out as nothing.
  assert.ok(fit(offer, { lines: ['pilos', 'deser', 'wysokobialkowy', '125g'], prices: ['339'] }) > 0);
  assert.equal(fit(offer, { lines: ['pilos', 'deser', 'wysokobialkowy', '125g'], prices: ['449'] }), 0, 'not at another price');
  assert.equal(fit({ name: 'Kapsułki do prania Ariel 38 szt.', price: 49.99 }, { lines: ['vizir', 'kapsulkidoprania', '38szt'], prices: ['3999'] }), 0);
});

test('a price whose thin "1" was missed is still the price', () => {
  assert.ok(fit({ name: 'Ser gouda Pilos 500 g', price: 12.49, onOtherPage: true }, { lines: ['pilos', 'sergouda', '500g'], prices: ['249'] }) > 0);
  assert.equal(fit({ name: 'Ser gouda Pilos 500 g', price: 12.49, onOtherPage: true }, { lines: ['pilos', 'sergouda', '500g'], prices: ['349'] }), 0);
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

/** Boxes on a red page, each hatched so that it is no even ground. */
const packs = (...boxes) => boxes.map(([x, y, w, h, colour]) => `<rect x="${x}" y="${y}" width="${w}" height="${h}" fill="${colour}"/><path d="M${x + 10} ${y + h / 2}h${w - 20}" stroke="#fff" stroke-width="${h - 10}" stroke-dasharray="6 6"/>`).join('');
const pageOf = (inner, ground = '#e11') => sharp(Buffer.from(`<svg width="1000" height="1400"><rect width="1000" height="1400" fill="${ground}"/>${inner}</svg>`)).png().toBuffer();
const rim = (box, by = 10) => ({ x: box.x - by, y: box.y - by, w: box.w + by * 2, h: box.h + by * 2 });

test('the package may stand at the left of the words', async () => {
  const bytes = await pageOf(packs([60, 200, 220, 260, '#00f']) + '<rect x="320" y="240" width="140" height="180" fill="#fff"/>');
  const found = (await fragmentsOf(bytes, [{ id: 'sushi', box: { x: 320, y: 240, w: 140, h: 180 }, opens: 'round' }])).get('sushi');
  assert.ok(found, 'it is found');
  assert.ok(inside({ x: 60, y: 200, w: 220, h: 260 }, rim(found)), JSON.stringify(found));
});

/** A price box and the words under it. */
const priced = (id, x, y) => ({ id, price: { x, y, w: 150, h: 100 }, words: { x, y: y + 110, w: 170, h: 90 } });
const printedPrice = ({ price, words }) => `<rect x="${price.x}" y="${price.y}" width="${price.w}" height="${price.h}" fill="#fd0"/><path d="M${words.x} ${words.y + 45}h${words.w}" stroke="#111" stroke-width="70" stroke-dasharray="5 5"/>`;

test('beside a price: every package goes to the price it stands at', async () => {
  const milk = priced('milk', 100, 500);
  const bread = priced('bread', 600, 500);
  const bytes = await pageOf(packs([110, 260, 180, 230, '#00f'], [770, 420, 180, 260, '#0a0']) + printedPrice(milk) + printedPrice(bread), '#d8c08a');
  const found = await fragmentsBeside(bytes, [milk, bread]);
  assert.ok(inside({ x: 110, y: 260, w: 180, h: 230 }, rim(found.get('milk'))), JSON.stringify(found.get('milk')));
  assert.ok(inside({ x: 770, y: 420, w: 180, h: 260 }, rim(found.get('bread'))), JSON.stringify(found.get('bread')));
  assert.ok(found.get('milk').x + found.get('milk').w < 600);
  assert.ok(found.get('bread').x >= 590);
});

test('beside a price: what stands between two goes to the nearer, also when the other is no offer of ours', async () => {
  const milk = priced('milk', 100, 500);
  const toys = priced('', 600, 500);
  const bytes = await pageOf(packs([100, 250, 170, 240, '#00f'], [430, 430, 165, 240, '#0a0']) + printedPrice(milk) + printedPrice(toys), '#d8c08a');
  const found = await fragmentsBeside(bytes, [milk], [toys.price]);
  assert.deepEqual([...found.keys()], ['milk']);
  assert.ok(found.get('milk').x + found.get('milk').w < 430, JSON.stringify(found.get('milk')));
});

test('beside a price: with no package near there is no picture', async () => {
  const milk = priced('milk', 100, 500);
  assert.equal((await fragmentsBeside(await pageOf(packs([700, 1000, 200, 300, '#00f']) + printedPrice(milk), '#d8c08a'), [milk])).size, 0);
});

const dino = (more = {}) => ({ storeId: 'dino', name: 'Kawa Tchibo 250 g', price: 9.99, box: '', leaflet: { id: '388', page: 3 }, picture: { url: 'https://dino.test/kawa.webp', page: null, area: null }, ...more });

/** A red box in the middle of a ground, clear or of one colour. */
const pictureOf = async ({ width, height, background }) => sharp({ create: { width, height, channels: 4, background } })
  .composite([{ input: await sharp({ create: { width: 200, height: 200, channels: 3, background: '#c00' } }).png().toBuffer() }]).webp().toBuffer();

test('an empty picture is no photo of a product', async () => {
  const got = [];
  const empty = await sharp({ create: { width: 300, height: 300, channels: 3, background: '#fff' } }).jpeg().toBuffer();
  await makeLeafletPhotos([dino({ storeId: 'kaufland' })], { fetchPicture: async () => empty, onPhoto: () => { got.push(1); } });
  assert.deepEqual(got, []);
});

test('the part of its page that Netto gives is taken as it is', async () => {
  const part = await pictureOf({ width: 1000, height: 600, background: '#ffd950' });
  const offer = dino({ storeId: 'netto', picture: { url: 'https://netto.test/7.webp', page: 7, area: { part: { x: 0.5, y: 0.2, w: 0.4, h: 0.2 } } } });
  const got = [];
  await makeLeafletPhotos([offer], { fetchPicture: async () => part, onPhoto: (_, webp) => { got.push(webp); } });
  const { width, height } = await sharp(got[0]).metadata();
  assert.deepEqual([got.length, width, height], [1, 480, 288]);
});

test("a chain's own product photo comes on white", async () => {
  const clear = await pictureOf({ width: 900, height: 600, background: { r: 0, g: 0, b: 0, alpha: 0 } });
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

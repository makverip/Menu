import test from 'node:test';
import assert from 'node:assert/strict';
import { CHAINS } from '../../lib/chains/feed.js';
import { ProductCatalog } from '../../lib/catalog/products.js';
import { READERS, collapseOf, isWorthSending, picturesWanted, summaryOf } from './collect.mjs';

const today = '2026-12-25';
const read = (storeId, offers, more = {}) => collapseOf({ storeId, offers, amount: offers, today, ...more });

test('a chain that gives far fewer offers than the last time has collapsed', () => {
  const usual = { amount: 103, day: '2026-12-24' };
  assert.match(read('lidl', 20, { usual }), /20 read, 103 on 2026-12-24/);
  assert.equal(read('lidl', 40, { usual }), '');
  assert.equal(read('lidl', 20, { usual: { ...usual, day: '2026-12-01' } }), '', 'too long ago to compare with');
  assert.equal(read('dino', 237), '', 'the first reading');
});

test('a handful of offers is a failure even with nothing to compare with', () => {
  assert.match(read('lidl', 2), /only 2 offers/);
  assert.match(read('dino', 5), /only 5 offers/);
});

test('few offers left after a holiday are no failure while the pages are read as well as ever', () => {
  const usual = { amount: 3.7, day: '2026-12-22' };
  assert.equal(read('biedronka', 10, { amount: 3.6, usual }), '');
  assert.match(read('biedronka', 10, { amount: 0.6, usual }), /0\.6 read, 3\.7 on/);
  assert.match(read('biedronka', 0, { amount: 0.6, usual }), /0\.6 read/, 'also when none of them is current');
});

test('every chain of the app has a reader', () => {
  assert.deepEqual(Object.keys(READERS).sort(), [...CHAINS].sort());
});

test('a product is cut out of a picture of it, not out of a part of the page alone', () => {
  const catalog = new ProductCatalog([]);
  const offer = (storeId, name, area) => {
    const o = { storeId, name, brand: '', pack: null, kinds: '', from: today, to: today, picture: { url: `https://pictures.test/${name}`, page: 1, area } };
    return { ...o, productId: catalog.link(o, new Date(today)).product.id };
  };
  const offers = [offer('netto', 'Ser Gouda Mlekovita', { part: { x: 0, y: 0, w: 1, h: 1 } }), offer('kaufland', 'Kakao DecoMorreno', null)];
  assert.deepEqual(picturesWanted(offers, catalog, ['netto', 'kaufland']).map((o) => o.name), ['Kakao DecoMorreno']);
});

test('no leaflet found is not a collapse', () => {
  assert.equal(read('auchan', 0, { usual: { amount: 200, day: '2026-12-24' } }), '');
});

test('a collapsed or empty reading never takes the place of more offers', () => {
  assert.equal(isWorthSending(12, 98, true), false);
  assert.equal(isWorthSending(12, 0, true), true);
  assert.equal(isWorthSending(0, 5, true), false, 'no leaflet found: what still runs stays');
  assert.equal(isWorthSending(0, 0, true), true);
  assert.equal(isWorthSending(12, 0, false), false, 'a chain switched off shows none, whatever is stored');
});

test('the summary names every chain and why it failed', () => {
  const text = summaryOf([{ storeId: 'dino', groceries: 237, text: 'read' }, { storeId: 'lidl', text: 'not read: a | b\nc', isBad: true }]);
  assert.match(text, /\| dino \| 237 \| read \|/);
  assert.match(text, /\| lidl \| – \| ❌ not read: a \/ b c \|/);
});

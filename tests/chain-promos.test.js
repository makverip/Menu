import test from 'node:test';
import assert from 'node:assert/strict';
import { cleanOffer, packFromText, packsFromText } from '../lib/chains/offer.js';
import { groceriesOf, toPromo, toPromos } from '../lib/chains/to-promos.js';

const offer = (more = {}) => cleanOffer({
  storeId: 'biedronka', name: 'Kawa mielona Tchibo, 500 g', pack: { qty: 500, unit: 'g' }, price: 0, singlePrice: 0,
  condition: { type: 'none' }, from: '2026-12-22', to: '2026-12-27', source: 'ocr',
  leaflet: { id: '1', name: 'Gazetka', url: 'https://www.biedronka.pl/pl/gazetka', page: 7 }, ...more,
});
const prices = (more) => {
  const { promoPrice, regularPrice, discountPercent } = toPromo(offer(more));
  return [promoPrice, regularPrice, discountPercent];
};

test('a plain cut: the price printed and the price before it', () => {
  assert.deepEqual(prices({ price: 0.99, singlePrice: 1.39 }), [0.99, 1.39, 28]);
  assert.deepEqual(prices({ price: 0.99 }), [0.99, 0.99, 0]);
});

test('the lowest price of 30 days is no regular price and makes no discount', () => {
  const row = toPromo(offer({ price: 9.99, lowest30: 12.99 }));
  assert.deepEqual([row.regularPrice, row.discountPercent, row.lowestPrice30], [9.99, 0, 12.99]);
});

test('a price the chain calls regular is no promotion', () => {
  const row = toPromo(offer({ price: 9.99, singlePrice: 12.99, kind: 'regular' }));
  assert.deepEqual([row.priceKind, row.regularPrice, row.discountPercent], ['regular', 9.99, 0]);
});

test('set deals: what one pack costs when the whole set is bought', () => {
  assert.deepEqual(prices({ singlePrice: 6, condition: { type: 'x_plus_y', qty: 3, free: 1 } }), [4, 6, 33]);
  assert.deepEqual(prices({ singlePrice: 10, condition: { type: 'second_percent', percent: 60 } }), [7, 10, 30]);
  assert.deepEqual(prices({ singlePrice: 9, condition: { type: 'second_price', price: 1 } }), [5, 9, 44]);
  assert.deepEqual(prices({ price: 4, condition: { type: 'x_plus_y', qty: 3, free: 1 } }), [4, 6, 33], 'only the price in the set printed');
  assert.deepEqual(prices({ price: 4, condition: { type: 'min_qty', qty: 3 } }), [4, 4, 0], 'the price alone is not known');
});

test('a deal without any price promises only its percentage', () => {
  assert.deepEqual(prices({ condition: { type: 'x_plus_y', qty: 4, free: 2 } }), [0, 0, 50]);
  assert.deepEqual(prices({ percent: 40 }), [0, 0, 40]);
});

test('a percentage does not make up the price it was taken from', () => {
  assert.deepEqual(prices({ price: 5, percent: 40 }), [5, 0, 40]);
});

test('loose goods say in their name what the price is for', () => {
  const title = (name, pack) => toPromo(offer({ name, pack, price: 3.49 })).productTitlePl;
  assert.equal(title('Salami Gzella', { qty: 100, unit: 'g' }), 'Salami Gzella za 100 g');
  assert.equal(title('Cytryna', { qty: 1000, unit: 'g' }), 'Cytryna za 1 kg');
  assert.equal(title('Pomidor kg', { qty: 1000, unit: 'g' }), 'Pomidor kg');
  assert.equal(title('Mąka Lubella 1 kg', { qty: 1000, unit: 'g' }), 'Mąka Lubella 1 kg');
  assert.equal(title('Salami Gzella 150 g', { qty: 150, unit: 'g' }), 'Salami Gzella 150 g');
  assert.equal(title('Mango', { qty: 1, unit: 'pcs' }), 'Mango');
  const long = toPromo(offer({ name: `Kiełbasa ${'bardzo '.repeat(20)}długa`, pack: { qty: 100, unit: 'g' }, price: 3.49 }));
  for (const text of [long.productTitlePl, long.productTitleUk]) assert.ok(text.length <= 100 && text.endsWith(' za 100 g'), text);
});

test('two sizes at one price are two rows', () => {
  const [small, big] = [250, 500].map((qty) => toPromo(offer({ price: 5, pack: { qty, unit: 'g' } })));
  assert.notEqual(small.id, big.id);
});

test('an offer that cannot be trusted is refused', () => {
  assert.equal(offer({ price: 7, singlePrice: 6 }), null);
  assert.equal(offer({ price: 600 }), null);
  assert.equal(offer({ price: 5, to: '2026-12-01' }), null);
  assert.equal(offer({ price: 5, condition: { type: 'min_qty', qty: 1 } }), null);
  assert.equal(offer({ price: 5, storeId: 'tesco' }), null);
  assert.equal(offer({}), null, 'neither price nor deal');
});

test('food sold by weight is not shown while its size is unknown', () => {
  assert.equal(toPromo(offer({ name: 'Filet z kurczaka', pack: null, price: 6.99 })), null);
  assert.equal(toPromo(offer({ name: 'Filet z kurczaka', pack: { qty: 1000, unit: 'g' }, price: 19.99 })).packQty, 1000);
});

test('of two sizes at one price the smaller is promised', () => {
  const row = toPromo(offer({ name: 'Ser żółty Hochland, 160 g/180 g', pack: null, price: 6.99 }));
  assert.deepEqual([row.packQty, row.packUnitCode], [160, 'g']);
});

test('only groceries go to the app, never alcohol', () => {
  const names = ['Kawa mielona Tchibo, 500 g', 'Piwo Żywiec, 500 ml', 'Wódka Żołądkowa, 500 ml', 'Wino Carlo Rossi, 750 ml', 'Petardy, 10 szt.', 'Szampon Head & Shoulders, 400 ml', 'Orzeszki Felix, 240 g'];
  assert.deepEqual(groceriesOf(names.map((name) => offer({ name, price: 9.99 }))).map((o) => o.name), ['Kawa mielona Tchibo, 500 g', 'Orzeszki Felix, 240 g']);
});

test('party goods of a New Year leaflet are no groceries', () => {
  const party = ['Balony New Year 6 szt.', 'Tuba ze złotymi gwiazdkami', 'Czapeczki, trąbki lub gwizdki 4 szt.', 'Wiaderko do chłodzenia szampana', 'Prezerwatywy Durex 12 szt.', 'Zestaw balonów foliowych', 'Girlanda'];
  const food = ['Kurczak w tubce 100 g', 'Balonik gumy do żucia 20 g', 'Ryba w sosie po grecku 500 g', 'Krokiety z mięsem 400 g'];
  assert.deepEqual(groceriesOf([...party, ...food].map((name) => offer({ name, price: 9.99 }))).map((o) => o.name), food);
});

test('infant formula is never sent, food for babies is', () => {
  const rows = toPromos(['Mleko Nan Optipro plus 2, 800 g', 'Mleko początkowe Bebiko 1, 600 g', 'Kaszka mleczno-ryżowa BoboVita, 230 g', 'Mleko UHT Łaciate, 1 l']
    .map((name) => offer({ name, pack: null, price: 9.99 })));
  assert.deepEqual(rows.map((r) => r.productTitlePl), ['Kaszka mleczno-ryżowa BoboVita, 230 g', 'Mleko UHT Łaciate, 1 l']);
});

test('the same offer has the same id from run to run, and one row', () => {
  const rows = toPromos([offer({ price: 9.99 }), offer({ price: 9.99 })]);
  assert.equal(rows.length, 1);
  assert.equal(rows[0].id, toPromos([offer({ price: 9.99 })])[0].id);
  assert.notEqual(rows[0].id, toPromos([offer({ price: 9.98 })])[0].id);
});

test('sizes in a name', () => {
  assert.deepEqual(packFromText('Woda 6 x 1,5 l'), { qty: 9000, unit: 'ml' });
  assert.deepEqual(packFromText('Chipsy 130 g + 20 g'), { qty: 150, unit: 'g' });
  assert.equal(packsFromText('Ser 160 g/180 g').length, 2);
  assert.equal(packFromText('Ser 160 g/180 g'), null);
});

// Kaufland's offers off the site of its shops, over small made-up copies of its page.
import test from 'node:test';
import assert from 'node:assert/strict';
import { kauflandOffer, offersOf, readKauflandOffers, sizesOf } from '../lib/chains/kaufland.js';
import { toPromo } from '../lib/chains/to-promos.js';

/** 12:00 on 28.12.2026 in Warsaw. */
const NOW = new Date('2026-12-28T11:00:00Z');

/** An offer as the page carries it. */
const raw = (title, subtitle, unit, price, more = {}) => ({
  offerId: `${title}-${subtitle}-${unit}-${price}`,
  title,
  subtitle,
  detailTitle: subtitle,
  detailDescription: title,
  unit,
  price,
  dateFrom: '2026-12-28',
  dateTo: '2026-12-31',
  listImage: 'https://pictures.test/1',
  shelf: 'Nabiał',
  ...more,
});
const read = (...args) => kauflandOffer(raw(...args)).offer;
const why = (...args) => kauflandOffer(raw(...args)).why;
const page = (shelves) => `<html><script>window.SSR['other'] = {"component":"Header"}</script>
<script>window.SSR['a-1'] = ${JSON.stringify({ component: 'OfferTemplate', props: { offerData: { cycles: [{ categories: shelves.map(([displayName, offers]) => ({ displayName, offers })) }] } } })}</script></html>`;

test('the offers are taken from the page with their shelves', () => {
  const found = offersOf(page([['Nabiał', [raw('Turek', 'Ser Camembert', '120 g', 4.99)]], ['Napoje', [raw('Hortex', 'Sok', '1 l', 4.99)]]]));
  assert.deepEqual(found.map((o) => [o.title, o.shelf]), [['Turek', 'Nabiał'], ['Hortex', 'Napoje']]);
  assert.deepEqual(offersOf('<html>captcha</html>'), []);
});

test('the price before stands only where the page shows it', () => {
  const shown = { formattedOldPrice: '6,99', discount: 28, basePrice: '(=1 kg 41,58)' };
  const fresh = read('TUREK', 'Ser Camembert', '120 g opakowanie', 4.99, { ...shown, perishability: 'B' });
  assert.deepEqual([fresh.name, fresh.pack, fresh.price, fresh.singlePrice, fresh.lowest30, fresh.percent], ['Ser Camembert Turek 120 g', { qty: 120, unit: 'g' }, 4.99, 6.99, 0, 28]);
  assert.equal(read('Turek', 'Ser Camembert', '120 g', 4.99, { ...shown, perishability: 'A' }).lowest30, 6.99);
  const only = read('Turek', 'Ser Camembert', '120 g', 4.99, { ...shown, showPriceOnly: true });
  assert.deepEqual([only.singlePrice, only.percent, only.lowest30], [0, 0, 0], '"tylko 4,99": no discount is claimed');
  assert.equal(read('Turek', 'Ser Camembert', '120 g', 4.99, { ...shown, discount: 50 }).percent, 0, 'a percentage the prices do not bear out');
  assert.equal(why('Turek', 'Ser Camembert', '120 g', 4.99, { formattedOldPrice: '3,99' }), 'not below the price before');
});

test('a price for holders of the card, and a set', () => {
  const card = { price: undefined, detailTitle: 'Cena z kartą', detailDescription: '', loyaltyFormattedPrice: '7,99', loyaltyFormattedOldPrice: '9,99', loyaltyDiscount: 20 };
  const offer = read('Mlekovita', 'Ser Gouda', '300 g', 0, card);
  assert.deepEqual([offer.name, offer.price, offer.singlePrice, offer.loyalty, toPromo(offer).loyaltyCard], ['Ser Gouda Mlekovita 300 g', 7.99, 9.99, 'card', 'Kaufland Card']);
  const set = read('Zott', 'Jogurt', '150 g', 0, { ...card, loyaltyFormattedPrice: '11,96', loyaltyFormattedOldPrice: '23,92', detailDescription: 'Kup 2 + 2 gratis' });
  assert.deepEqual([set.condition, set.price, set.singlePrice], [{ type: 'x_plus_y', qty: 4, free: 2 }, 2.99, 5.98]);
  assert.equal(why('Zott', 'Jogurt', '150 g', 2.99, { detailDescription: 'drugi produkt za 1 zł' }), 'a deal not understood');
});

test('sizes as the page writes them', () => {
  const sizes = (text) => sizesOf(text).map((s) => `${s.qty}${s.unit}`).join(' ');
  assert.equal(sizes('450/400 g opakowanie'), '400g 450g');
  assert.equal(sizes('220-160 g'), '160g 220g');
  assert.equal(sizes('6 x 75/9 x 45 ml'), '405ml 450ml');
  assert.equal(sizes('120/92 x 2 g'), '184g 240g');
  assert.equal(sizes('8 x 0,5 l puszka 4 l opakowanie'), '4000ml');
  assert.equal(sizes('10 sztuk'), '10pcs');
});

test('a size the unit price contradicts is not stated', () => {
  assert.deepEqual(read('Lisner', 'Pasta jajeczna', '80 g', 4, { basePrice: '(=1 kg 50,00)' }).pack, { qty: 80, unit: 'g' });
  assert.equal(read('Lisner', 'Pasta jajeczna', '180 g', 4, { basePrice: '(=1 kg 50,00)' }).pack, null);
  const two = read('Tarczyński', 'Parówki', '220-160 g', 4.99, { basePrice: '(=1 kg 22,68/31,19)' });
  assert.deepEqual([two.name, two.pack], ['Parówki Tarczyński 160 g/220 g', { qty: 160, unit: 'g' }]);
});

test('weighed goods, and meat too cheap for its unit', () => {
  const ham = read('Gzella', 'Metka', '100 g', 2.49, { shelf: 'Mięso, Drób, Wędliny' });
  assert.deepEqual([ham.name, ham.pack], ['Metka Gzella', { qty: 100, unit: 'g' }]);
  assert.equal(why('Morliny', 'Boczek carski', '1 kg', 1.99, { shelf: 'Mięso, Drób, Wędliny' }), 'too cheap for its unit', 'the leaflet says 100 g');
});

test('names: no counter, no size twice, a description in place of a title', () => {
  assert.equal(read('K-STOISKO MIĘSNE', 'Burger wołowy', '220 g opakowanie', 6.99).name, 'Burger wołowy 220 g');
  assert.equal(read('Pepsi, Mirinda', 'Napój gazowany\n2 x 2 l opakowanie', undefined, 11.98, { basePrice: '(=1 l 3,00)' }).name, 'Napój gazowany Pepsi, Mirinda 2 x 2 l');
  const coffee = read('', '', undefined, 15.99, { detailTitle: '', detailDescription: 'Kruger\nCappuccino\nClassico\n500g' });
  assert.deepEqual([coffee.name, coffee.pack], ['Kruger Cappuccino Classico 500 g', { qty: 500, unit: 'g' }]);
  assert.equal(read('Mango', '', '1 szt', 4.99, { detailTitle: 'Mango', detailDescription: '' }).name, 'Mango');
  assert.equal(read('Arbuz', 'luzem', '1 kg', 5.99, { detailTitle: 'Arbuz luzem', detailDescription: '' }).name, 'Arbuz');
  assert.equal(why('', '', '1 szt', 4.99, { detailTitle: '', detailDescription: '' }), 'no name');
  assert.equal(read('Hortex', 'Sok', '1 l', 4.99, { detailDescription: 'Hortex\nróżne rodzaje\njabłkowy,' }).kinds, 'jabłkowy');
});

test('the page is read whole: shelves without food left out, nothing twice', async () => {
  const html = page([
    ['Nabiał', [raw('Rama', 'Tłuszcz do smarowania', '400 g', 6.99, { offerId: 'a' }), raw('Rama', 'Tłuszcz do smarowania', '400 g', 6.99, { offerId: 'b' }), raw('Turek', 'Ser', '120 g', 4.99, { dateTo: '2026-12-27' })]],
    ['Mięso, Drób, Wędliny', [raw('Filet z piersi', 'polskiego kurczaka', '1 kg', 14.99, { detailTitle: 'Filet z piersi polskiego kurczaka' }), raw('K-STOISKO MIĘSNE', 'Filet z piersi kurczaka', '1 kg', 14.99)]],
    ['Elektro, AGD', [raw('Gerlach', 'Czajnik', '', 59.99)]],
    ['Pozostałe', [raw('Gerlach', 'Garnek', '', 59.99), raw('Lubella', 'Makaron', '500 g', 3.99)]],
  ]);
  const { offers } = await readKauflandOffers({ now: NOW, fetchImpl: async () => new Response(html), log: () => {} });
  assert.deepEqual(offers.map((o) => o.name), ['Tłuszcz do smarowania Rama 400 g', 'Filet z piersi polskiego kurczaka', 'Makaron Lubella 500 g']);
  await assert.rejects(readKauflandOffers({ now: NOW, fetchImpl: async () => new Response('<html></html>'), log: () => {} }), /carries none/);
  await assert.rejects(readKauflandOffers({ now: NOW, fetchImpl: async () => new Response('', { status: 403 }), log: () => {} }), /HTTP 403/);
});

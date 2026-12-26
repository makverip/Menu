// Netto's leaflets off the service that draws them, over small made-up copies of its answers.
import test from 'node:test';
import assert from 'node:assert/strict';
import { currentLeaflets, nettoOffer, readNettoOffers } from '../lib/chains/netto.js';
import { toPromo } from '../lib/chains/to-promos.js';

/** 12:00 on 26.12.2026 in Warsaw. */
const NOW = new Date('2026-12-26T11:00:00Z');

const catalog = (id, label, more = {}) => ({ id, label, run_from: '2026-12-27T23:00:00+0000', run_till: '2027-01-02T22:59:59+0000', ...more });
const LEAFLET = { id: 'Food1', name: 'Gazetka Netto od 28.12', from: '2026-12-28', to: '2027-01-02' };
const PICTURE = 'https://pictures.test/?u=p-7.webp&x1r=0.5&x2r=0.9&y1r=0.25&y2r=0.5&s=abc';

/** An offer as the service gives it: `size` is "[number, unit]", `pieces` "[how many in a pack, how many to buy]". */
const raw = (heading, description, price, { before = null, size = [200, 'g'], to = size[0], pieces = [1, null], ...more } = {}) => ({
  id: heading,
  heading,
  description,
  catalog_page: 7,
  pricing: { price, pre_price: before, currency: 'PLN' },
  quantity: { unit: { symbol: size[1] }, size: { from: size[0], to }, pieces: { from: pieces[0], to: pieces[0], min: pieces[1], max: null } },
  images: { zoom: PICTURE },
  run_from: '2026-12-27T23:00:00+0000',
  run_till: '2027-01-02T22:59:59+0000',
  ...more,
});
const read = (...args) => nettoOffer(raw(...args), LEAFLET).offer;
const why = (...args) => nettoOffer(raw(...args), LEAFLET).why;

test('the leaflets with groceries are read, also one that starts within a week', () => {
  const list = [
    catalog('Food1', 'Netto Gazetka T53A Food 2026'), catalog('Fire2', 'Netto Gazetka T53A NonFood 2026'), catalog('Beer3', 'Netto_MK_Mocne_52-53/26'),
    catalog('Wine4', 'Netto_MK_Wina_52-53/26'), catalog('Toys5', 'Katalog Zabawki 2026'),
    catalog('Old6', 'Netto Gazetka T51 Food', { run_from: '2026-12-13T23:00:00+0000', run_till: '2026-12-20T22:59:59+0000' }),
    catalog('Far7', 'Netto Gazetka T02 Food', { run_from: '2027-01-10T23:00:00+0000', run_till: '2027-01-16T22:59:59+0000' }),
    catalog('../8', 'Netto Gazetka Food'),
  ];
  assert.deepEqual(currentLeaflets(list, NOW).map(({ id, name, from, to }) => ({ id, name, from, to })), [LEAFLET]);
});

test('a price before the promotion, and which price that is', () => {
  const lime = read('Parówki Krakus', '> z szynki\n> z kurczaka\n200 g; 29,95/1 kg\n23% TANIEJ', 5.99, { before: 7.789999961853027 });
  assert.deepEqual([lime.name, lime.price, lime.singlePrice, lime.lowest30, lime.percent, lime.kinds], ['Parówki Krakus 200 g', 5.99, 7.79, 0, 23, 'z szynki, z kurczaka']);
  assert.deepEqual([lime.from, lime.to, lime.leaflet.url], ['2026-12-28', '2027-01-02', 'https://netto.pl/gazetka-netto/?leafletid=Food1&page=7']);
  const biscuits = read('Herbatniki Jutrzenka', '100 g; 13,10/1 kg\nNajniższa cena z 30 dni przed wprowadzeniem obniżki: 2,19', 1.31, { before: 2.19, size: [100, 'g'] });
  assert.deepEqual([biscuits.singlePrice, biscuits.lowest30], [2.19, 2.19]);
  const upTo = read('Chipsy Lajkonik', '200 g\nDO 53% TANIEJ', 5.99);
  assert.deepEqual([upTo.percent, upTo.singlePrice], [0, 0], '"up to" promises nothing');
});

test('a price for whoever buys two', () => {
  const text = 'CENA ZA 1 SZT. PRZY ZAKUPIE 2 SZT.\n1,35 l; 4,44/1 l\n1,4 l; 4,28/1 l\nPrzy zakupie 2 szt. 5,99/1 szt.\nNajniższa cena z 30 dni przed wprowadzeniem obniżki: 6,49; 6,99\nCena regularna przy zakupie 1 szt.: 6,99; 7,49';
  const offer = read('Napój gazowany Schweppes', text, 5.99, { size: [1.35, 'l'], to: 1.4, pieces: [1, 2] });
  assert.deepEqual([offer.condition, offer.price, offer.singlePrice, offer.lowest30], [{ type: 'min_qty', qty: 2 }, 5.99, 6.99, 6.49], 'the smallest saving of the kinds');
  assert.deepEqual([offer.name, offer.pack], ['Napój gazowany Schweppes 1,35 l/1,4 l', { qty: 1350, unit: 'ml' }]);
  assert.equal(why('Ser Gouda', 'CENA ZA 1 SZT. PRZY ZAKUPIE 3 SZT.', 5.99, { pieces: [1, 2] }), 'how many to buy is not certain');
  assert.equal(why('Ser Gouda', 'Przy zakupie 2 szt. 4,99/1 szt.', 5.99, { pieces: [1, 2] }), 'two prices in the deal');
});

test('"2+1 gratis" is the price of three packs shared among them', () => {
  const offer = read('Makaron Primo', '500 g; 11,98/1 kg\n2+1 GRATIS\nCena regularna: 5,99 za 1 szt.', 5.99, { size: [500, 'g'] });
  assert.deepEqual([offer.condition, offer.price, offer.singlePrice], [{ type: 'x_plus_y', qty: 3, free: 1 }, 3.99, 5.99]);
  const row = toPromo(offer);
  assert.deepEqual([row.promoPrice, row.regularPrice, row.discountPercent, row.minBuyQty], [3.99, 5.99, 33, 3]);
  assert.equal(why('Makaron Primo', '2+1 GRATIS', 5.99), 'the price of one pack in the set is not certain');
});

test('"kup 2 za 6 zł" is half of it for each', () => {
  const offer = read('Lemoniada Oshee', 'KUP 2 ZA 6 zł\n> truskawka\n555 ml\nCena regularna:\n3,99 za 1 szt.; 7,19/1 l', 6, { size: [555, 'ml'], pieces: [2, null] });
  assert.deepEqual([offer.condition, offer.price, offer.singlePrice, offer.pack], [{ type: 'min_qty', qty: 2 }, 3, 3.99, { qty: 555, unit: 'ml' }]);
  assert.equal(why('Lemoniada Oshee', 'KUP 2 ZA 9 zł\nCena regularna: 3,99 za 1 szt.', 9, { pieces: [2, null] }), 'the price of the set does not add up');
});

test('what is not certain is left out', () => {
  assert.equal(why('Croissant 7Days', '60 g\nCena regularna: 2,99 za 1 szt.', 2.99), 'a deal its text does not state', 'the deal stands on the picture only');
  assert.equal(why('Napój Lipton', '> 1,5 l; od 4,37/1 l', 6.55), 'a price from which the prices start');
  assert.equal(why('Ser Gouda', 'DRUGI PRODUKT -50%', 5.99), 'a deal not understood');
  assert.equal(why('Ser Gouda', '200 g', 5.99, { before: 5.49 }), 'not below the price before');
  assert.equal(why('Ser Gouda', 'oferta od 20.12 do 24.12.2026', 5.99), 'days of its own outside the leaflet');
  assert.equal(why('Napój gazowany', '2 l', 5.99), 'the name does not say what it is');
  assert.equal(why('Anturium', 'śr. doniczki 12 cm', 29.99), 'no groceries');
  assert.equal(why('Gripex Zatoki**', '6 sasz., 1 opak.', 9.99, { size: [6, 'pcs'] }), 'no groceries');
});

test('the brands of a nameless product stand among its kinds', () => {
  const offer = read('Napój gazowany', '> Coca-Cola\n> Fanta\n> Sprite\n2 l; 4,50/1 l', 8.99, { size: [2, 'l'] });
  assert.equal(offer.name, 'Napój gazowany Coca-Cola, Fanta, Sprite 2 l');
  const pinsa = read('Pinsa Tesori', '> Integrale* 12,59\n> Classic 12,59\n230 g; 54,74/1 kg\n> Mini 14,99', 12.59, { size: [230, 'g'] });
  assert.equal(pinsa.kinds, 'Integrale, Classic', 'the third kind has another price');
});

test('days and limits of its own', () => {
  const kaczka = read('Kaczka do pieczenia', 'Oferta od 29.12.2026 do 2.01.2027\n1 kg', 16.99, { size: [1, 'kg'] });
  assert.deepEqual([kaczka.from, kaczka.to], ['2026-12-29', '2027-01-02']);
  const kurczak = read('Udo z kurczaka', '1 kg\nCena promocyjna do 6 kg. Oferta od 28.12 do 30.12.2026', 6.99, { size: [1, 'kg'] });
  assert.deepEqual([kurczak.limit, kurczak.from, kurczak.to], [6, '2026-12-28', '2026-12-30']);
  const jaja = read('Jogurt Zott', '200 g\nTylko z aplikacją Netto+', 1.99);
  assert.deepEqual([jaja.loyalty, toPromo(jaja).loyaltyCard], ['app', 'Netto+']);
});

test('sizes: packs of several, pieces, by weight, and one its unit price contradicts', () => {
  const kasza = read('Kasza gryczana Harvest', '4 × 100 g; 8,13/1 kg', 3.25, { size: [100, 'g'], pieces: [4, null] });
  assert.deepEqual([kasza.name, kasza.pack], ['Kasza gryczana Harvest 4 x 100 g', { qty: 400, unit: 'g' }]);
  const herbata = read('Herbata Lipton Yellow Label', '92 tb, 1 opak.; 0,24/1 tb', 21.99, { size: [1, 'pcs'] });
  assert.deepEqual([herbata.name, herbata.pack], ['Herbata Lipton Yellow Label 92 szt.', { qty: 92, unit: 'pcs' }]);
  const cytryna = read('Cytryna', 'luz, 1 kg', 5.99, { size: [1, 'kg'] });
  assert.deepEqual([cytryna.name, cytryna.pack], ['Cytryna', { qty: 1000, unit: 'g' }]);
  assert.equal(read('Ser Gouda', '200 g; 59,90/1 kg', 5.99).pack, null);
});

test('the picture is a part of the page and says so', () => {
  assert.deepEqual(read('Ser Gouda', '200 g', 5.99).picture, { url: PICTURE, page: 7, area: { part: { x: 0.5, y: 0.25, w: 0.4, h: 0.25 } } });
});

/** The service: its list of leaflets and `count` offers, given a hundred at a time. */
const service = (count, asked = []) => async (url) => {
  asked.push(url);
  const { pathname, searchParams } = new URL(url);
  const offers = Array.from({ length: count }, (_, i) => raw(`Ser Gouda ${i}`, '200 g', 5.99));
  const offset = Number(searchParams.get('offset'));
  return new Response(JSON.stringify(pathname.endsWith('/catalogs') ? [catalog('Food1', 'Netto Gazetka Food')] : offers.slice(offset, offset + 100)));
};

test('every page of the offers is asked for', async () => {
  const asked = [];
  const { offers } = await readNettoOffers({ now: NOW, fetchImpl: service(210, asked), log: () => {} });
  assert.equal(offers.length, 210);
  assert.equal(asked.length, 4);
});

test('an answer that cannot be read is an error, never "no offers"', async () => {
  const quiet = { now: NOW, log: () => {} };
  await assert.rejects(readNettoOffers({ ...quiet, fetchImpl: async () => new Response('[]') }), /no current leaflet/);
  await assert.rejects(readNettoOffers({ ...quiet, fetchImpl: async () => new Response('{"error":1}') }), /not a list/);
  await assert.rejects(readNettoOffers({ ...quiet, fetchImpl: async () => new Response('', { status: 403 }) }), /HTTP 403/);
  await assert.rejects(readNettoOffers({ ...quiet, fetchImpl: service(0) }), /no offer could be read/);
});

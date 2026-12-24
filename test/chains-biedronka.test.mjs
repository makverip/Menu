import test from 'node:test';
import assert from 'node:assert/strict';
import { listBiedronkaLeaflets, parseLeafletLinks, parseLeafletPages, parseLeafletUuid } from '../lib/chains/biedronka.js';
import {
  checkNumbers, dealFromDigits, finishName, kindsOf, packFromUnitPrice, parseCondition, parseOldPrice, parsePageDates, parsePercent,
  parseUnitPrice, prettyName, priceUnder, readBlock, tidyLine,
} from '../tools/promos/biedronka-page.mjs';

const UUID = '01234567-89ab-cdef-0123-456789abcdef';

test('grocery leaflets are followed, alcohol, delivery and household ones are not', () => {
  const link = (id, title) => `<a href="/pl/press,id,${id},title,${title}">`;
  const html = [link('a1', 'gazetka-od-22-12'), link('a1', 'gazetka-od-22-12'), link('b2', 'biek-oferta'), link('c3', 'home-od-22-12'),
    link('d4', 'alkohole-na-swieta'), link('e5', 'lada-tradycyjna-22-12')].join('');
  assert.deepEqual(parseLeafletLinks(html).map((l) => l.id), ['a1', 'e5']);
  assert.equal(parseLeafletLinks(html)[0].url, 'https://www.biedronka.pl/pl/press,id,a1,title,gazetka-od-22-12');
});

test('pages keep their order; only the chain\'s own picture addresses are taken', () => {
  const pages = parseLeafletPages({ images_desktop: [{ images: ['https://images.biedronka.cloud/1.png', null] }, { images: ['https://elsewhere.example/2.png', 'https://images.biedronka.cloud/3.png'] }] });
  assert.deepEqual(pages, [{ no: 1, url: 'https://images.biedronka.cloud/1.png' }, { no: 2, url: 'https://images.biedronka.cloud/3.png' }]);
  assert.equal(parseLeafletUuid(`galleryLeaflet.init("${UUID}")`), UUID);
  assert.equal(parseLeafletUuid('<html></html>'), '');
});

test('a site that lists no leaflet is an error, not an empty shop', async () => {
  const fetchImpl = async () => new Response('<html></html>');
  await assert.rejects(listBiedronkaLeaflets({ fetchImpl }), /no leaflet found/);
});

test('days of a page, across the new year too', () => {
  assert.deepEqual(parsePageDates('WTOREK – ŚRODA 22.12-23.12', '2026-12-22'), { from: '2026-12-22', to: '2026-12-23' });
  assert.deepEqual(parsePageDates('OFERTA WAŻNA 19-23.12', '2026-12-22'), { from: '2026-12-19', to: '2026-12-23' });
  assert.deepEqual(parsePageDates('28.12 - 2.01', '2026-12-24'), { from: '2026-12-28', to: '2027-01-02' });
  assert.deepEqual(parsePageDates('TYLKO W ŚRODĘ 23.12', '2026-12-22'), { from: '2026-12-23', to: '2026-12-23' });
  assert.equal(parsePageDates('Smacznego', '2026-12-22'), null);
  assert.equal(parsePageDates('31.02 - 32.13', '2026-12-22'), null);
});

test('conditions in the yellow box', () => {
  assert.deepEqual(parseCondition(['2+1 GRATIS']), { type: 'x_plus_y', qty: 3, free: 1 });
  assert.deepEqual(parseCondition(['I+I GRATIS']), { type: 'x_plus_y', qty: 2, free: 1 });
  assert.deepEqual(parseCondition(['DRUGI 60% TANIEJ']), { type: 'second_percent', percent: 60 });
  assert.deepEqual(parseCondition(['DRUGI ZA 1 zł']), { type: 'second_price', price: 1 });
  assert.deepEqual(parseCondition(['CENA PRZY ZAKUPIE 3']), { type: 'min_qty', qty: 3 });
  assert.deepEqual(parseCondition(['28% TANIEJ']), { type: 'none' });
});

test('a condition that is not understood is not guessed', () => {
  assert.equal(parseCondition(['GRATIS']), null);
  assert.equal(parseCondition(['DRUGI TANIEJ']), null);
  assert.equal(parseCondition(['DRUGI 60% TANIEJ', 'drugi 50% taniej']), null);
  assert.equal(parseCondition(['2+2 GRATIS', 'Najtańszy produkt gratis']), null, 'the note names one free pack, the box two');
});

test('a deal read from the digits themselves', () => {
  assert.deepEqual(dealFromDigits([{ h: 80, digits: '2?1' }, { h: 20, digits: '??????' }]), { type: 'x_plus_y', qty: 3, free: 1 });
  assert.deepEqual(dealFromDigits([{ h: 20, digits: '???????' }, { h: 80, digits: '5??' }]), { type: 'second_price', price: 5 });
  assert.equal(dealFromDigits([{ h: 20, digits: '2?1' }]), null);
});

test('numbers that disagree are caught', () => {
  const plain = { type: 'none' };
  assert.equal(checkNumbers({ price: 0.99, single: 1.39, percent: 28, condition: plain }), 'proved');
  assert.equal(checkNumbers({ price: 0.99, single: 1.39, percent: 48, condition: plain }), 'contradicted');
  assert.equal(checkNumbers({ price: 6.99, single: 4.99, percent: 0, condition: plain }), 'contradicted');
  assert.equal(checkNumbers({ price: 4, single: 6, percent: 0, condition: { type: 'x_plus_y', qty: 3, free: 1 } }), 'proved');
  assert.equal(checkNumbers({ price: 3, single: 6, percent: 0, condition: { type: 'x_plus_y', qty: 3, free: 1 } }), 'contradicted');
  const unitPrice = { price: 33.3, per: { qty: 1000, unit: 'g' } };
  assert.equal(checkNumbers({ price: 3.33, percent: 0, condition: plain, packs: [{ qty: 100, unit: 'g' }], unitPrice }), 'proved');
  assert.equal(checkNumbers({ price: 9.33, percent: 0, condition: plain, packs: [{ qty: 100, unit: 'g' }], unitPrice }), 'contradicted');
  assert.equal(checkNumbers({ price: 3.33, percent: 0, condition: plain }), 'single');
  assert.equal(priceUnder({ type: 'second_percent', percent: 60 }, 10), 7);
});

test('a price per kilo is never taken for the old price', () => {
  const old = parseOldPrice('Cena za 1 szt. poza promocją', '19,99\n66,63/kg');
  assert.equal(old.price, 19.99);
  assert.deepEqual(old.unit, { price: 66.63, per: { qty: 1000, unit: 'g' } });
  assert.deepEqual(parseUnitPrice('11,96 zł/100 ml'), { price: 11.96, per: { qty: 100, unit: 'ml' } });
  assert.equal(parseUnitPrice('19,99 zł'), null);
  assert.deepEqual(packFromUnitPrice(4.49, parseUnitPrice('44,90 zł/kg')), { qty: 100, unit: 'g' });
  assert.equal(packFromUnitPrice(4.49, parseUnitPrice('30,00 zł/kg')), null);
  assert.equal(parsePercent('28% TANIEJ'), 28);
});

test('names as they are printed', () => {
  assert.equal(tidyLine('Sok Hortex, 1 I'), 'Sok Hortex, 1 l');
  assert.equal(prettyName('SEREK MASCARPONE, 250 G'), 'Serek mascarpone, 250 g');
  assert.equal(finishName('Batonik Kinder, 40 g PP'), 'Batonik Kinder, 40 g');
  assert.equal(kindsOf('Pepsi, Mirinda, 7up 3,60/l'), 'Pepsi, Mirinda, 7up');
  assert.equal(kindsOf('różne rodzaje'), '');
  const block = readBlock([{ text: 'Kawa mielona Tchibo,', size: 20, weight: 1 }, { text: '500 g', size: 20, weight: 1 }, { text: '39,98 zł/kg', size: 12, weight: 0.5 }]);
  assert.equal(block.name, 'Kawa mielona Tchibo, 500 g');
  assert.match(block.small, /39,98/);
});

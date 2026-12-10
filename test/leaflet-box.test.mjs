import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import {
  applyLeafletReadings,
  cutoutIdOf,
  readLeafletBox,
  sanitizeLeafletReading,
} from '../lib/leaflet-box.js';

// Real OCR output of Biedronka, Lidl, Kaufland and Auchan leaflet cutouts from 9–10.12.2026, each
// read several ways (see tools/promos/leaflet-ocr.mjs). `leaflet` is what the box really says.
const fixtures = JSON.parse(readFileSync(new URL('./fixtures/leaflet-box-ocr.json', import.meta.url), 'utf8'));
const read = (start) => {
  const f = fixtures.find((x) => x.leaflet.startsWith(start));
  assert.ok(f, start);
  return readLeafletBox(f.passes, { priceGrosze: f.priceGrosze, storeId: f.storeId });
};

test('readLeafletBox: a printed percentage confirmed by the printed price before the deal', () => {
  const parowki = read('Biedronka, Parówki');
  assert.equal(parowki.discountPercent, 28, 'one reading says 26%, the price before the deal says 28%');
  assert.equal(parowki.printedPercent, 28);
  assert.equal(parowki.regularPrice, 1.39);
  assert.equal(parowki.mechanicType, null);

  const pomidory = read('Lidl, Polskie pomidory');
  assert.equal(pomidory.discountPercent, 28, 'the PRODUKT POLSKI logo is not a "2. produkt" deal');
  assert.equal(pomidory.regularPrice, 24.99);
});

test('readLeafletBox: a percentage on each pack when buying several, with the card it needs', () => {
  const maslo = read('Biedronka, Masło ekstra');
  assert.equal(maslo.mechanicType, 'MULTI_BUY_PRICE');
  assert.equal(maslo.minBuyQty, 3);
  assert.equal(maslo.printedPercent, 66);
  assert.equal(maslo.regularPrice, 5.99);
  assert.equal(maslo.loyaltyCard, 'Moja Biedronka');

  const lindt = read('Lidl, Czekolada Lindt');
  assert.equal(lindt.mechanicType, 'MULTI_BUY_PRICE');
  assert.equal(lindt.minBuyQty, 2);
  assert.equal(lindt.printedPercent, 25);
  assert.equal(lindt.regularPrice, 15.99);
  assert.equal(lindt.loyaltyCard, 'Lidl Plus');
});

test('readLeafletBox: "DRUGI … TANIEJ" is a second-pack deal, whichever side the percentage is on', () => {
  const krewetki = read('Biedronka, Krewetki');
  assert.equal(krewetki.mechanicType, 'SECOND_PERCENT_OFF');
  assert.equal(krewetki.secondDiscountPercent, 20);
  assert.equal(krewetki.regularPrice, 19.99, '19,99 + 15,99 = 2 × 17,99');
  assert.equal(krewetki.printedPercent, 0, 'the 20% is the second pack\'s, not each pack\'s');

  const majonez = read('Auchan, Majonez');
  assert.equal(majonez.mechanicType, 'SECOND_PERCENT_OFF');
  assert.equal(majonez.secondDiscountPercent, 80);
});

test('readLeafletBox: never a discount the readings do not agree on', () => {
  // "Cena za 2 opak. 12,72" is twice 6,36: it would "confirm" any 50%. The box is a second-pack deal.
  const pierogi = read('Auchan, Pierogi');
  assert.notEqual(pierogi.mechanicType, 'MULTI_BUY_PRICE');
  assert.notEqual(pierogi.regularPrice, 12.72);
  assert.equal(pierogi.printedPercent, 0);

  // A struck-through 18,99 read twice as 48,99, and no percentage: no discount rather than -69%.
  const mascarpone = read('Kaufland, Ser Mascarpone');
  assert.equal(mascarpone.discountPercent, 0);
  assert.equal(mascarpone.regularPrice, null);

  const queen = read('Biedronka, Papier toaletowy');
  assert.equal(queen.discountPercent, 0);
  assert.equal(queen.mechanicType, null);
  assert.equal(sanitizeLeafletReading(queen), null);
});

test('readLeafletBox: the rules, on hand-written readings', () => {
  const box = (passes, priceGrosze, storeId = 'biedronka') => readLeafletBox(passes, { priceGrosze, storeId });

  // One percentage, no price to confirm it: three readings and no other percentage needed.
  assert.equal(box(['50% TANIEJ', '50% TANIEJ!'], 1099).discountPercent, 0);
  assert.equal(box(['50% TANIEJ', '50% TANIEJ!', '-50%'], 1099).discountPercent, 50);
  assert.equal(box(['50% TANIEJ', '50% TANIEJ!', '-50%', '-5%', '10% TANIEJ'], 1099).discountPercent, 0);

  // A fat content is not a discount; "do -40%" is not this product's.
  assert.equal(box(['Śmietana 18% 400 g 1,39', 'Śmietana 18% 1,39', 'Śmietana 18%'], 299).discountPercent, 0);
  assert.equal(box(['do -40% na wybrane', 'do -40%', 'do -40% 4,99'], 299).discountPercent, 0);

  // A price before the deal alone is never enough.
  assert.equal(box(['cena przed obniżką 4,99', 'przed obniżką 4,99', 'cena przed obniżką: 4,99'], 299).discountPercent, 0);

  // "Taniej o 9%", Lidl's way of putting it, confirmed by the price before it.
  const lidl = box(['Taniej o 9%', '4,69 Cena za 1 opakowanie 5,19'], 469, 'lidl');
  assert.equal(lidl.discountPercent, 9);
  assert.equal(lidl.regularPrice, 5.19);

  // "1+1 GRATIS — każda z 2 sztuk 7,49": the price before the deal is twice the set price.
  const gratis = box(['1+1 GRATIS KAŻDA Z 2 SZTUK 7,49 Cena za 1 szt. przed obniżką 14,99'], 749);
  assert.equal(gratis.mechanicType, 'BUY_X_GET_Y_FREE');
  assert.equal(gratis.minBuyQty, 2);
  assert.equal(gratis.freeQty, 1);
  assert.equal(gratis.regularPrice, 14.99);
  // No price before the deal read: the one "każda z 2 sztuk" implies.
  assert.equal(box(['1+1 GRATIS', 'KAŻDA Z 2 SZTUK 7,49'], 749).regularPrice, 14.98);
  // Nothing says the price is each pack's in the set: it may be one pack's shelf price, so no deal.
  assert.equal(box(['2+1 GRATIS 4,99', '2+1 gratis'], 499, 'lidl').mechanicType, null);
  assert.equal(box(['drugi 50% taniej 4,99'], 499, 'lidl').mechanicType, null);
  // Dino's and Lidl's ways of saying the price is each pack's in the set.
  const dino = box(['2+2 GRATIS', 'Cena za szt. przy zakupie 4 szt. 1,49'], 149, 'dino');
  assert.equal(dino.mechanicType, 'BUY_X_GET_Y_FREE');
  assert.equal(dino.regularPrice, 2.98);
  assert.equal(box(['1 + 1 gratis Cena poza promocją 4,99 To wychodzi za sztukę 2,49'], 249, 'lidl').regularPrice, 4.99);

  // No old price read: the middle of the prices a rounded-down "33%" allows (1,99 against 2,99).
  assert.equal(box(['-33%', '-33%', '-33% 1,99'], 199).regularPrice, 2.99);

  // Kaufland's card deals: "TYLKO Z KARTĄ XTRA 30% TANIEJ 6,99 cena bez karty 9,99".
  assert.equal(box(['TYLKO Z KARTĄ XTRA 30% TANIEJ! 6,99 cena bez karty 9,99'], 699, 'kaufland').loyaltyCard, 'Kaufland Card');
  // Readings that disagree on the deal decide nothing.
  assert.equal(box(['2+1 gratis', '2+2 gratis'], 0).mechanicType, null);
  assert.equal(box(['3 w cenie 2'], 0).freeQty, 1);

  // Kaufland's "z kartą XTRA" corner belongs to another deal when the box itself reads none.
  assert.equal(box(['SUPERCENA 4,79 TYLKO Z KARTĄ XTRA 0,01 AKTYWUJ KUPON'], 479, 'kaufland').loyaltyCard, null);
});

test('cutoutIdOf: the uuid of a Blix leaflet cutout, whatever its query string', () => {
  const id = '42dffe51-1896-4401-ad44-345046cb0827';
  assert.equal(cutoutIdOf(`https://imgproxy.blix.pl/product_occurrence//${id}.jpg`), id);
  assert.equal(cutoutIdOf(`https://imgproxy.blix.pl/product_occurrence//${id.toUpperCase()}.jpg?ext=jpg`), id);
  assert.equal(cutoutIdOf('https://www.themealdb.com/images/ingredients/Butter.png'), null);
  assert.equal(cutoutIdOf(''), null);
});

test('applyLeafletReadings: a reading lays the printed discount over the scraped promo', () => {
  const id = '42dffe51-1896-4401-ad44-345046cb0827';
  const promo = {
    id: 'live_b', storeId: 'biedronka', productTitlePl: 'Parówki Gratka Sokołów',
    imageUrl: `https://imgproxy.blix.pl/product_occurrence//${id}.jpg`,
    promoPrice: 0.99, regularPrice: 0.99, discountPercent: 0, discountSource: '',
    mechanicType: 'SINGLE_DISCOUNT', minBuyQty: 1, freeQty: 0, secondDiscountPercent: 0,
    promoBadgePl: '', promoBadgeUk: '', loyaltyCard: '', limitLabel: '',
  };
  const reading = sanitizeLeafletReading(read('Biedronka, Parówki'));
  const [served] = applyLeafletReadings([promo], { [id]: reading });
  assert.equal(served.discountPercent, 28);
  assert.equal(served.regularPrice, 1.39);
  assert.equal(served.discountSource, 'leaflet');
  assert.equal(served.promoPrice, 0.99);

  // Read at another price (last week's box): left alone.
  const [moved] = applyLeafletReadings([{ ...promo, promoPrice: 1.19, regularPrice: 1.19 }], { [id]: reading });
  assert.equal(moved.discountPercent, 0);

  // A multi-buy needs its set size to be priced right in the app.
  const maslo = sanitizeLeafletReading(read('Biedronka, Masło ekstra'));
  const [multi] = applyLeafletReadings([{ ...promo, promoPrice: 1.99, regularPrice: 1.99 }], { [id]: maslo });
  assert.equal(multi.mechanicType, 'MULTI_BUY_PRICE');
  assert.equal(multi.minBuyQty, 3);
  assert.equal(multi.discountPercent, 66);
  assert.equal(multi.regularPrice, 5.99);
  assert.equal(multi.loyaltyCard, 'Moja Biedronka');
  assert.equal(multi.promoBadgePl, 'Przy zakupie 3 szt.');

  // A second-pack box: the price is each pack's in a pair, the shelf price is the one it averages from.
  const krewetki = sanitizeLeafletReading(read('Biedronka, Krewetki'));
  const [second] = applyLeafletReadings([{ ...promo, promoPrice: 17.99, regularPrice: 17.99 }], { [id]: krewetki });
  assert.equal(second.mechanicType, 'SECOND_PERCENT_OFF');
  assert.equal(second.secondDiscountPercent, 20);
  assert.equal(second.regularPrice, 19.99);
  assert.equal(second.promoBadgePl, 'Drugi -20%');

  // No readings at all: the feed as scraped.
  assert.deepEqual(applyLeafletReadings([promo], null), [promo]);
});

test('sanitizeLeafletReading: bounded numbers and short labels only', () => {
  assert.equal(sanitizeLeafletReading(null), null);
  assert.equal(sanitizeLeafletReading({ printedPercent: 0 }), null);
  assert.equal(sanitizeLeafletReading({ printedPercent: 95 }), null);
  assert.equal(sanitizeLeafletReading({ mechanicType: 'FREE_MONEY', printedPercent: 0 }), null);
  const kept = sanitizeLeafletReading({
    printedPercent: 30, discountPercent: 30, promoPrice: 3.49, regularPrice: 4.99,
    loyaltyCard: 'x'.repeat(200), promoBadgePl: '<b>-30%</b>', extra: 'dropped',
  });
  assert.equal(kept.printedPercent, 30);
  assert.equal(kept.loyaltyCard.length, 24);
  assert.equal(kept.extra, undefined);
});

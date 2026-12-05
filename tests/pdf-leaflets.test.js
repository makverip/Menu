import test from 'node:test';
import assert from 'node:assert/strict';
import {
  extractOffersFromOcrPage,
  mergePdfLeafletItems,
  pdfOfferBannerText,
  priceIsConsistent,
  readTagPrice,
} from '../tools/promos/pdf-offer-extractor.mjs';
import { parseGazetkiListing, selectCurrentLeaflets, PDF_LEAFLET_SOURCES } from '../tools/promos/pdf-leaflets.mjs';
import { parsePromoBannerText } from '../tools/promos/promo-mechanics.mjs';

const box = (x0, y0, x1, y1, text, conf = 0.98) => ({ x0, y0, x1, y1, text, conf });

/** Body text of a leaflet page is ~28 px tall at 150 dpi; filler boxes keep the median there. */
function filler(n = 12) {
  return Array.from({ length: n }, (_, i) => box(1500, 2600 + i * 40, 1700, 2628 + i * 40, 'tekst'));
}

test('readTagPrice joins a big integer with its superscript decimals', () => {
  assert.equal(readTagPrice([box(174, 1849, 230, 1960, '4'), box(237, 1840, 300, 1900, '49')]), 4.49);
  assert.equal(readTagPrice([box(140, 2458, 300, 2560, '899')]), 8.99);
  assert.equal(readTagPrice([box(140, 2458, 330, 2560, '1299')]), 12.99);
  assert.equal(readTagPrice([box(140, 2458, 200, 2560, '7')]), null);
});

test('priceIsConsistent rejects a misread price that does not fit the old price and percentage', () => {
  assert.ok(priceIsConsistent(4.49, 6.98, 35));
  assert.ok(priceIsConsistent(7.99, 17.28, 53));
  assert.ok(!priceIsConsistent(66.0, 17.28, 53));
  assert.ok(!priceIsConsistent(9.99, 6.98, 0), 'promo price above the old price');
  assert.ok(priceIsConsistent(2.46, 0, 0));
});

test('extractOffersFromOcrPage builds an offer from a price tag and the small print below it', () => {
  const page = {
    page: 1,
    boxes: [
      // price tag: 35% TANIEJ, old price 6,98*, price 4⁴⁹ szt.
      box(112, 1671, 260, 1760, '35%'),
      box(193, 1762, 300, 1798, 'TANIEJ'),
      box(312, 1814, 370, 1840, '6,98*'),
      box(174, 1849, 230, 1960, '4'),
      box(237, 1840, 300, 1900, '49'),
      box(274, 1912, 320, 1940, 'szt.'),
      // small print
      box(99, 1958, 260, 1984, '*Nojnizsza cena'),
      box(109, 1985, 330, 2012, 'z 30 dni przed obnizkq.'),
      box(98, 2020, 240, 2048, 'Zupa zurek'),
      box(98, 2059, 200, 2087, 'lub zupa'),
      box(98, 2101, 300, 2129, 'barszcz czerwony,'),
      box(96, 2141, 230, 2169, 'Krakus, 1 l'),
      ...filler(),
    ],
  };
  const [offer] = extractOffersFromOcrPage(page);
  assert.equal(offer.name, 'Zupa zurek lub zupa barszcz czerwony, Krakus, 1 l');
  assert.equal(offer.priceGrosze, 449);
  assert.equal(offer.regularPriceGrosze, 698);
  assert.equal(offer.discountPercent, 35);
  assert.equal(offer.unit, 'szt');
});

test('a misread big price is dropped, keeping the discount', () => {
  const page = {
    page: 1,
    boxes: [
      box(140, 913, 300, 1010, '66%'),
      box(222, 1012, 330, 1049, 'TANIEJ'),
      box(320, 1058, 400, 1088, '5,98*'),
      box(183, 1093, 300, 1200, '66'),
      box(312, 1163, 340, 1191, 'kg'),
      box(127, 1271, 260, 1299, 'Pomarancze'),
      box(128, 1309, 300, 1337, 'kraj pochodzenia'),
      ...filler(),
    ],
  };
  const [offer] = extractOffersFromOcrPage(page);
  assert.equal(offer.name, 'Pomarancze');
  assert.equal(offer.priceGrosze, 0);
  assert.equal(offer.regularPriceGrosze, 598);
  assert.equal(offer.discountPercent, 66);
  assert.match(offer.details, /kraj pochodzenia/);
});

test('pdfOfferBannerText restates multi-buy mechanics without any prices', () => {
  const text = pdfOfferBannerText({
    tagText: 'GRATIS(2) 2+1',
    details: 'cena za 1 szt. | przy zakupie 3 szt. | cena za 1 l przy zakupie 3 szt. - 7,45 zl',
  });
  assert.match(text, /^2\+1 GRATIS/);
  assert.doesNotMatch(text, /7,45/);
  const parsed = parsePromoBannerText(text, 246, 0);
  assert.equal(parsed.mechanicType, 'BUY_X_GET_Y_FREE');
  assert.equal(parsed.promoPrice, 2.46);

  const second = parsePromoBannerText(pdfOfferBannerText({ tagText: '50% TANIEJ! DRUGI TANSZY PRODUKT', details: '' }), 0, 50);
  assert.equal(second.mechanicType, 'SECOND_PERCENT_OFF');
  assert.equal(second.secondDiscountPercent, 50);
});

test('mergePdfLeafletItems keeps groceries only and lets a priced PDF offer replace an unpriced Blix one', () => {
  const blix = [{ storeId: 'auchan', priceGrosze: 0, offer: { name: 'Czekolada Lindt' } }];
  const pdf = [
    { storeId: 'auchan', name: 'Czekolada Lindt', priceGrosze: 799, discountPercent: 53, tagText: '', details: '' },
    { storeId: 'auchan', name: 'Odkurzacz warsztatowy do pracy na sucho', priceGrosze: 7950, tagText: '', details: '' },
    { storeId: 'auchan', name: 'NAKONTO SKARBONKA', priceGrosze: 0, tagText: '', details: '' },
    { storeId: 'auchan', name: 'Pomarancze', priceGrosze: 0, regularPriceGrosze: 598, discountPercent: 66, tagText: '', details: '' },
  ];
  const merged = mergePdfLeafletItems(blix, pdf);
  const names = merged.map((i) => i.offer.name).sort();
  assert.deepEqual(names, ['Czekolada Lindt', 'Pomarancze']);
  assert.equal(merged.find((i) => i.offer.name === 'Czekolada Lindt').priceGrosze, 799);
  assert.equal(merged.find((i) => i.offer.name === 'Pomarancze').offer.regularPriceGrosze, 598);
});

test('parseGazetkiListing and selectCurrentLeaflets pick the current weekly grocery leaflets', () => {
  const entry = (from, to, title, pdf) =>
    `<button aria-label="Przeglądaj gazetkę Auchan, ${from} – ${to}, ${title}" class="gp-leaflet-trigger"></button>` +
    `<div id="x" class="newspapper-preview"><a href="https://www.gazetkipromocyjne.net/wp-content/uploads/pdf/${pdf}.pdf">PDF</a></div>`;
  const html =
    entry('03/12/2026', '09/12/2026', 'Gazetka Auchan Hipermarket', 'hiper') +
    entry('03/12/2026', '09/12/2026', 'Gazetka Auchan Supermarket', 'super') +
    entry('23/11/2026', '23/12/2026', 'Prezenty? Na spokojnie', 'gifts') +
    entry('26/11/2026', '02/12/2026', 'Oferta zakończona, Gazetka Auchan Hipermarket', 'old');
  const listing = parseGazetkiListing(html);
  assert.equal(listing.length, 4);
  assert.equal(listing[3].ended, true);
  const auchan = PDF_LEAFLET_SOURCES.find((s) => s.storeId === 'auchan');
  const current = selectCurrentLeaflets(listing, auchan, new Date('2026-12-05T08:00:00'));
  assert.deepEqual(
    current.map((l) => l.pdfUrl.split('/').pop()),
    ['hiper.pdf', 'super.pdf']
  );
});

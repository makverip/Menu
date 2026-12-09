import test from 'node:test';
import assert from 'node:assert/strict';
import {
  auchanCatalogNumberRange,
  auchanPdfCandidateUrls,
  canonicalizeAuchanBanner,
  discoverActiveAuchanPdfUrls,
  extractBlixLeafletPageUrls,
  extractJpegsFromPdfBuffer,
  parseAuchanPageTsv,
} from '../lib/auchan-pdf-parser.js';
import { canonicalPhotoForIngredient, deduplicateUmbrellaPromos } from '../lib/promo-mechanics.js';

// ---------------------------------------------------------------------------
// extractJpegsFromPdfBuffer
// ---------------------------------------------------------------------------

/** A JPEG-ish payload: real SOI marker, then `size` bytes of filler. */
function fakeJpeg(size, fill = 0x41) {
  const buf = Buffer.alloc(size, fill);
  buf[0] = 0xff;
  buf[1] = 0xd8;
  return buf;
}

/** A minimal PDF whose page images are raw `/DCTDecode` streams, like Auchan's leaflet. */
function fakePdf(streams) {
  const parts = [Buffer.from('%PDF-1.4\n')];
  streams.forEach(({ filter, payload }, i) => {
    parts.push(Buffer.from(`${i + 1} 0 obj\n<< /Type /XObject /Subtype /Image /Filter ${filter} /Length ${payload.length} >>\nstream\r\n`));
    parts.push(payload);
    parts.push(Buffer.from('\nendstream\nendobj\n'));
  });
  parts.push(Buffer.from('%%EOF\n'));
  return Buffer.concat(parts);
}

test('extractJpegsFromPdfBuffer pulls full-page /DCTDecode JPEGs out of a PDF buffer', () => {
  const pageOne = fakeJpeg(120_000, 0x11);
  const pageTwo = fakeJpeg(200_000, 0x22);
  const pdf = fakePdf([
    { filter: '/DCTDecode', payload: pageOne },
    { filter: '/DCTDecode', payload: pageTwo },
  ]);

  const jpegs = extractJpegsFromPdfBuffer(pdf);
  assert.equal(jpegs.length, 2);
  assert.equal(jpegs[0].length, pageOne.length);
  assert.equal(jpegs[1].length, pageTwo.length);
  assert.ok(jpegs[0].equals(pageOne));
  assert.ok(jpegs[1].equals(pageTwo));
});

test('extractJpegsFromPdfBuffer skips logos, non-JPEG streams and other filters', () => {
  const page = fakeJpeg(150_000);
  const logo = fakeJpeg(4_000); // a real JPEG, but far too small to be a leaflet page
  const flate = Buffer.alloc(300_000, 0x7a); // no SOI marker
  const pdf = fakePdf([
    { filter: '/FlateDecode', payload: Buffer.alloc(400_000, 0x5a) },
    { filter: '/DCTDecode', payload: logo },
    { filter: '/DCTDecode', payload: page },
    { filter: '/DCTDecode', payload: flate },
  ]);

  const jpegs = extractJpegsFromPdfBuffer(pdf);
  assert.equal(jpegs.length, 1);
  assert.ok(jpegs[0].equals(page));
});

test('extractJpegsFromPdfBuffer tolerates a truncated trailing stream', () => {
  const pdf = Buffer.concat([
    fakePdf([{ filter: '/DCTDecode', payload: fakeJpeg(100_000) }]),
    Buffer.from('9 0 obj\n<< /Filter /DCTDecode >>\nstream\r\n'),
    fakeJpeg(90_000), // never closed by `endstream`
  ]);
  assert.equal(extractJpegsFromPdfBuffer(pdf).length, 1);
  assert.deepEqual(extractJpegsFromPdfBuffer(Buffer.alloc(0)), []);
});

// ---------------------------------------------------------------------------
// discoverActiveAuchanPdfUrls
// ---------------------------------------------------------------------------

const LIVE_PDF = 'https://aristorsmi001.blob.core.windows.net/cms-content/pl/2026/12/2617_INTERNET.pdf';

test('the catalogue number range rolls forward one per week from the verified 2617 anchor', () => {
  assert.ok(auchanCatalogNumberRange(new Date('2026-12-07T10:00:00Z')).includes(2617));
  // four weeks later the centre has moved to 2621, and 2617 has dropped out of the +-8 window
  assert.ok(auchanCatalogNumberRange(new Date('2027-01-04T10:00:00Z')).includes(2621));
  assert.ok(auchanCatalogNumberRange(new Date('2027-07-07T10:00:00Z')).includes(2648));
  assert.ok(!auchanCatalogNumberRange(new Date('2027-07-07T10:00:00Z')).includes(2617));
});

test('candidate URLs cover the current and adjacent months for every rolling catalogue number', () => {
  const urls = auchanPdfCandidateUrls(new Date('2026-12-07T10:00:00Z'));
  assert.ok(urls.includes(LIVE_PDF));
  assert.ok(urls.includes('https://aristorsmi001.blob.core.windows.net/cms-content/pl/2026/11/2617_INTERNET.pdf'));
  assert.ok(urls.includes('https://aristorsmi001.blob.core.windows.net/cms-content/pl/2027/01/2617_INTERNET.pdf'));
  assert.equal(new Set(urls).size, urls.length);
});

test('discoverActiveAuchanPdfUrls keeps explicit URLs first and only adds HTTP 200 probes', async () => {
  const probed = [];
  const fetchImpl = async (url, init) => {
    assert.equal(init.method, 'HEAD');
    probed.push(url);
    const ok = url === LIVE_PDF;
    return {
      status: ok ? 200 : 404,
      headers: { get: () => (ok ? 'application/pdf' : 'text/html') },
    };
  };

  const found = await discoverActiveAuchanPdfUrls({
    now: new Date('2026-12-07T10:00:00Z'),
    explicitUrls: ['https://example.test/manual.pdf'],
    fetchImpl,
  });

  assert.deepEqual(found, ['https://example.test/manual.pdf', LIVE_PDF]);
  assert.ok(probed.length > 10);
  assert.ok(!probed.includes('https://example.test/manual.pdf'));
});

test('discoverActiveAuchanPdfUrls survives a probe that throws', async () => {
  const found = await discoverActiveAuchanPdfUrls({
    now: new Date('2026-12-07T10:00:00Z'),
    fetchImpl: async () => {
      throw new Error('ENOTFOUND');
    },
  });
  assert.deepEqual(found, []);
});

// ---------------------------------------------------------------------------
// extractBlixLeafletPageUrls
// ---------------------------------------------------------------------------

test('extractBlixLeafletPageUrls reads the page JPEGs Blix keeps when window.offers is empty', () => {
  const html = [
    '<script>',
    'window.offers = [];',
    'window.leaflet = {"id":4242,"name":"Gazetka Auchan","date_end":{"date":"2026-12-09 23:59:59"},"pages":[' +
      '{"page":0,"image_url":"https://imgproxy.blix.pl/image/leaflet/4242/cover.jpg?ext=$$$EXT$$$&bucket=$$$BUCKET$$$"},' +
      '{"page":1,"image_url":"https://imgproxy.blix.pl/image/leaflet/4242/aaa-111.jpg?ext=$$$EXT$$$&bucket=$$$BUCKET$$$"},' +
      '{"page":2,"image_url":"https://imgproxy.blix.pl/image/leaflet/4242/bbb-222.jpg?ext=$$$EXT$$$&bucket=$$$BUCKET$$$"}]};',
    '</script>',
  ].join('\n');

  const { offersEmpty, pageUrls, validLabel } = extractBlixLeafletPageUrls(html);
  assert.equal(offersEmpty, true);
  assert.equal(validLabel, 'Do 09.12');
  assert.deepEqual(pageUrls, [
    'https://imgproxy.blix.pl/image/leaflet/4242/aaa-111.jpg?ext=jpg&bucket=2000',
    'https://imgproxy.blix.pl/image/leaflet/4242/bbb-222.jpg?ext=jpg&bucket=2000',
  ]);
  assert.equal(extractBlixLeafletPageUrls(html, { skipCover: false }).pageUrls.length, 3);
});

test('extractBlixLeafletPageUrls reports a leaflet that does have offers, and copes with junk', () => {
  const withOffers =
    'window.offers = [{"name":"Masło","price":499}];\nwindow.leaflet = {"pages":[{"image_url":"https://x/1.jpg"}]};';
  assert.equal(extractBlixLeafletPageUrls(withOffers).offersEmpty, false);

  assert.deepEqual(extractBlixLeafletPageUrls('<html>nothing here</html>').pageUrls, []);
  assert.deepEqual(extractBlixLeafletPageUrls('window.leaflet = {broken').pageUrls, []);
});

// ---------------------------------------------------------------------------
// parseAuchanPageTsv
// ---------------------------------------------------------------------------

const PAGE_W = 2480;
const PAGE_H = 3508;

/**
 * Builds Tesseract TSV (`--psm 11 tsv`) for a page laid out as `[text, left, top, width, height]`,
 * one text line per entry, each in its own block/paragraph the way sparse-text mode reports them.
 */
function tsv(boxes) {
  const header = 'level\tpage_num\tblock_num\tpar_num\tline_num\tword_num\tleft\ttop\twidth\theight\tconf\ttext';
  const rows = [`1\t1\t0\t0\t0\t0\t0\t0\t${PAGE_W}\t${PAGE_H}\t-1\t`];
  boxes.forEach(([text, left, top, width, height], blockIndex) => {
    const words = text.split(' ');
    const stride = width / words.length;
    words.forEach((word, wordIndex) => {
      rows.push(
        [
          5, 1, blockIndex + 1, 1, 1, wordIndex + 1,
          Math.round(left + wordIndex * stride), top, Math.round(stride), height, 92, word,
        ].join('\t')
      );
    });
  });
  return [header, ...rows].join('\n');
}

const AUCHAN_PAGE = tsv([
  // ── left column: a plain "48% TANIEJ" box with an Omnibus line ──────────────────────────────
  ['48% TANIEJ', 200, 400, 400, 60],
  ['5,75*', 200, 480, 150, 50],
  ['2 95 kg', 200, 540, 300, 120],
  ['* Cena sprzed pierwszego zastosowania obniżki.', 200, 680, 700, 30],
  ['Jabłka Red Prince polskie', 200, 720, 600, 40],
  ['1 kg', 200, 770, 100, 40],
  ['Kraj pochodzenia: Polska', 200, 820, 400, 30],

  // ── right column: "60% TANIEJ! DRUGI PRODUKT" ──────────────────────────────────────────────
  ['60% TANIEJ! DRUGI PRODUKT', 1400, 400, 700, 60],
  ['4,48*', 1400, 480, 150, 50],
  ['3 13 szt.', 1400, 540, 300, 120],
  ['cena za 1 szt. przy zakupie 2 szt.', 1400, 655, 500, 25],
  ['* Najniższa cena z 30 dni przed obniżką.', 1400, 690, 700, 30],
  ['Śmietana 30% Mlekovita lub 36% Piątnica 200 g', 1400, 730, 800, 40],

  // ── left column, lower: a SUPERCENA box (banner, then price, then title) ───────────────────
  ['SUPERCENA', 200, 1400, 400, 60],
  ['9 79 opak.', 200, 1470, 300, 110],
  ['Awokado w siatce 700 g', 200, 1600, 600, 40],

  // ── right column, lower: a loyalty-card box ────────────────────────────────────────────────
  ['Z KARTĄ SKARBONKA 20% TANIEJ', 1400, 1400, 800, 60],
  ['9,99*', 1400, 1480, 150, 50],
  ['7 99 opak.', 1400, 1540, 300, 110],
  ['* Cena sprzed pierwszego zastosowania obniżki.', 1400, 1680, 700, 30],
  ['Bio kapusta kiszona Sątyrz 450 g', 1400, 1720, 700, 40],

  // ── non-food boxes sharing the very same pages ─────────────────────────────────────────────
  ['37% TANIEJ', 200, 2300, 400, 60],
  ['199,00*', 200, 2380, 220, 50],
  ['125 00 szt.', 200, 2440, 320, 110],
  ['* Cena sprzed pierwszego zastosowania obniżki.', 200, 2580, 700, 30],
  ['Lalka Barbie Dreamtopia', 200, 2620, 600, 40],

  ['30% TANIEJ', 1400, 2300, 400, 60],
  ['159,00*', 1400, 2380, 220, 50],
  ['111 30 szt.', 1400, 2440, 320, 110],
  ['* Cena sprzed pierwszego zastosowania obniżki.', 1400, 2580, 700, 30],
  ['Czajnik elektryczny Zelmer 1,7 l', 1400, 2620, 700, 40],
]);

const page = parseAuchanPageTsv(AUCHAN_PAGE, { pageNumber: 7, validLabel: 'Do 09.12' });
const byTitle = (needle) => page.find((p) => p.productTitlePl.includes(needle));

test('parseAuchanPageTsv reads one promo per Auchan promo box, and only the food ones', () => {
  assert.equal(page.length, 4, page.map((p) => p.productTitlePl).join(' | '));
  assert.ok(page.every((p) => p.storeId === 'auchan'));
  assert.ok(page.every((p) => p.validLabel === 'Do 09.12'));
  assert.ok(page.every((p) => p.sourcePage === 7));
  assert.ok(page.every((p) => p.id.startsWith('auchan_pdf_p7_')));
});

test('parseAuchanPageTsv rejects the toys and appliances printed on the same pages', () => {
  assert.equal(byTitle('Barbie'), undefined);
  assert.equal(byTitle('Czajnik'), undefined);
});

test('an Omnibus-anchored box yields the title below it and both prices above it', () => {
  const apples = byTitle('Jabłka Red Prince');
  assert.equal(apples.productTitlePl, 'Jabłka Red Prince polskie 1 kg');
  assert.equal(apples.ingredientId, 'apples');
  assert.equal(apples.promoPrice, 2.95);
  assert.equal(apples.regularPrice, 5.75);
  assert.equal(apples.discountPercent, 48);
  assert.equal(apples.mechanicType, 'SINGLE_DISCOUNT');
  // "2 95 kg" is a per-kilo price, so one pack is a kilogram
  assert.equal(apples.packQty, 1000);
  assert.equal(apples.packUnitCode, 'g');
  // no leaflet cutout exists for a PDF-extracted promo, so it gets a canonical studio photo
  assert.equal(apples.imageUrl, canonicalPhotoForIngredient('apples'));
  assert.ok(apples.imageUrl.startsWith('https://'));
});

test('"60% TANIEJ! DRUGI PRODUKT" decodes into SECOND_PERCENT_OFF with a 2-pack minimum', () => {
  const cream = byTitle('Śmietana 30%');
  assert.equal(cream.promoPrice, 3.13);
  assert.equal(cream.regularPrice, 4.48);
  assert.equal(cream.mechanicType, 'SECOND_PERCENT_OFF');
  assert.equal(cream.secondDiscountPercent, 60);
  assert.equal(cream.minBuyQty, 2);
  assert.equal(cream.promoBadgePl, 'Drugi -60%');
  assert.equal(cream.packQty, 200);
  assert.equal(cream.packUnitCode, 'g');
});

test('a SUPERCENA box anchors on its price box, so the title below it is still read', () => {
  const avocado = byTitle('Awokado');
  assert.equal(avocado.productTitlePl, 'Awokado w siatce 700 g');
  assert.equal(avocado.ingredientId, 'avocado');
  assert.equal(avocado.promoPrice, 9.79);
  assert.equal(avocado.mechanicType, 'SINGLE_DISCOUNT');
  assert.equal(avocado.packQty, 700);
  assert.equal(avocado.packUnitCode, 'g');
});

test('"Z KARTĄ SKARBONKA" is carried through as the loyalty card', () => {
  const sauerkraut = byTitle('kapusta kiszona');
  assert.equal(sauerkraut.ingredientId, 'sauerkraut');
  assert.equal(sauerkraut.promoPrice, 7.99);
  assert.equal(sauerkraut.regularPrice, 9.99);
  assert.equal(sauerkraut.discountPercent, 20);
  assert.equal(sauerkraut.loyaltyCard, 'Skarbonka');
});

test('parseAuchanPageTsv returns nothing for a blank or offer-less page', () => {
  assert.deepEqual(parseAuchanPageTsv(''), []);
  assert.deepEqual(parseAuchanPageTsv(tsv([['Katalog świąteczny Auchan', 200, 400, 900, 80]])), []);
});

test('canonicalizeAuchanBanner rewrites Auchan word order into the shared parser dialect', () => {
  assert.equal(canonicalizeAuchanBanner('60% TANIEJ! DRUGI PRODUKT'), 'DRUGI PRODUKT 60% taniej');
  assert.equal(canonicalizeAuchanBanner('50% TANIEJ DRUGI TAŃSZY PRODUKT'), 'DRUGI TAŃSZY PRODUKT 50% taniej');
  assert.equal(canonicalizeAuchanBanner('37% TANIEJ PRZY ZAKUPIE 2'), '37% TANIEJ PRZY ZAKUPIE 2 szt.');
  assert.equal(canonicalizeAuchanBanner('PRZY ZAKUPIE 2 opak.'), 'PRZY ZAKUPIE 2 opak.');
  assert.equal(canonicalizeAuchanBanner('48% TANIEJ'), '48% TANIEJ');
});

// ---------------------------------------------------------------------------
// deduplicateUmbrellaPromos
// ---------------------------------------------------------------------------

const WYBORNY_DEAL = {
  storeId: 'biedronka',
  ingredientId: 'oil',
  packQty: 1000,
  packUnitCode: 'ml',
  promoPrice: 0,
  regularPrice: 0,
  discountPercent: 0,
  validLabel: 'Do 10.12',
  mechanicType: 'SECOND_PERCENT_OFF',
  minBuyQty: 2,
  freeQty: 0,
  secondDiscountPercent: 90,
  promoBadgePl: 'Drugi za 1 zł',
  promoBadgeUk: 'Другий за 1 zł',
};
// Blix indexes each flavour printed inside the one "WSZYSTKIE OLEJE WYBORNY" box as its own row,
// across two pages of active leaflets — hence two distinct cutouts for four rows.
const CUTOUT_A = 'https://imgproxy.blix.pl/product_occurrence//8e1f-aaa.jpg?size=400';
const CUTOUT_B = 'https://imgproxy.blix.pl/product_occurrence//7d2c-bbb.jpg';
const WYBORNY_ROWS = [
  { ...WYBORNY_DEAL, id: 'w1', productTitlePl: 'Olej rzepakowy Wyborny z oliwą z oliwek 1 l', productTitleUk: 'Олія · Olej rzepakowy Wyborny z oliwą', imageUrl: CUTOUT_A },
  { ...WYBORNY_DEAL, id: 'w2', productTitlePl: 'Olej rzepakowy Wyborny z pestek winogron 1 l', productTitleUk: 'Олія · Olej rzepakowy Wyborny z pestek', imageUrl: `${CUTOUT_A}&bucket=2000` },
  { ...WYBORNY_DEAL, id: 'w3', productTitlePl: 'Olej rzepakowy z oliwą z oliwek 5% 1 l', productTitleUk: 'Олія · Olej rzepakowy z oliwą z oliwek', imageUrl: CUTOUT_B },
  { ...WYBORNY_DEAL, id: 'w4', productTitlePl: 'Olej rzepakowy z pestek winogron 1 l', productTitleUk: 'Олія · Olej rzepakowy z pestek winogron', imageUrl: CUTOUT_B },
];

test('the four "Olej rzepakowy Wyborny" rows collapse into one promo card', () => {
  const deduped = deduplicateUmbrellaPromos(WYBORNY_ROWS);
  assert.equal(deduped.length, 1);
  const [promo] = deduped;
  assert.equal(promo.productTitlePl, 'Olej rzepakowy 1 l');
  assert.equal(promo.productTitleUk, 'Олія · Olej rzepakowy 1 l');
  assert.equal(promo.mechanicType, 'SECOND_PERCENT_OFF');
  assert.equal(promo.secondDiscountPercent, 90);
  assert.equal(promo.ingredientId, 'oil');
});

test('a base title never keeps the dangling connector two flavours happen to share', () => {
  // Both tails start with "z …", so the shared prefix is "Olej rzepakowy Wyborny z" — the "z" goes.
  const deduped = deduplicateUmbrellaPromos([WYBORNY_ROWS[0], WYBORNY_ROWS[1]]);
  assert.equal(deduped.length, 1);
  assert.equal(deduped[0].productTitlePl, 'Olej rzepakowy Wyborny 1 l');
});

test('two variants printed in one leaflet box collapse on the shared cutout alone', () => {
  const deduped = deduplicateUmbrellaPromos([
    { storeId: 'lidl', ingredientId: '', productTitlePl: 'Pasta Pikantna Pasztetowa 130 g', productTitleUk: '', promoPrice: 3.49, discountPercent: 20, mechanicType: 'SINGLE_DISCOUNT', minBuyQty: 1, imageUrl: CUTOUT_A },
    { storeId: 'lidl', ingredientId: '', productTitlePl: 'Pasta Drobiowa Delikatna 130 g', productTitleUk: '', promoPrice: 3.49, discountPercent: 20, mechanicType: 'SINGLE_DISCOUNT', minBuyQty: 1, imageUrl: CUTOUT_A },
  ]);
  assert.equal(deduped.length, 1);
});

test('the same cutout in two different stores is never merged', () => {
  const deduped = deduplicateUmbrellaPromos([
    { ...WYBORNY_ROWS[0], storeId: 'biedronka' },
    { ...WYBORNY_ROWS[0], id: 'w1b', storeId: 'lidl' },
  ]);
  assert.equal(deduped.length, 2);
});

test('genuinely different promos survive deduplication', () => {
  const others = [
    { storeId: 'biedronka', id: 'kuj', ingredientId: 'oil', productTitlePl: 'Olej Kujawski rzepakowy 1 l', productTitleUk: 'Олія · Olej Kujawski', promoPrice: 6.99, regularPrice: 9.89, discountPercent: 29, mechanicType: 'SINGLE_DISCOUNT', minBuyQty: 1, imageUrl: 'https://www.themealdb.com/images/ingredients/Olive%20Oil.png' },
    // the same generic TheMealDB fallback icon must never merge two different products
    { storeId: 'biedronka', id: 'milk', ingredientId: 'milk', productTitlePl: 'Mleko UHT 3,2% Łaciate 1 l', productTitleUk: 'Молоко · Łaciate', promoPrice: 3.49, regularPrice: 3.99, discountPercent: 12, mechanicType: 'SINGLE_DISCOUNT', minBuyQty: 1, imageUrl: 'https://www.themealdb.com/images/ingredients/Milk.png' },
    { storeId: 'biedronka', id: 'butter', ingredientId: 'butter', productTitlePl: 'Masło Ekstra Mlekovita 200 g', productTitleUk: 'Масло · Mlekovita', promoPrice: 4.99, regularPrice: 7.49, discountPercent: 33, mechanicType: 'SINGLE_DISCOUNT', minBuyQty: 1, imageUrl: 'https://www.themealdb.com/images/ingredients/Milk.png' },
  ];

  const deduped = deduplicateUmbrellaPromos([...WYBORNY_ROWS, ...others]);
  assert.equal(deduped.length, 4);
  assert.deepEqual(
    deduped.map((p) => p.id),
    ['w1', 'kuj', 'milk', 'butter']
  );
});

test('the representative of a collapsed group is the priced, deepest-discount entry', () => {
  const unpriced = { ...WYBORNY_DEAL, id: 'u', productTitlePl: 'Sok Tymbark jabłko 1 l', productTitleUk: 'Сік · Tymbark', ingredientId: 'juice', mechanicType: 'MULTI_BUY_PRICE', secondDiscountPercent: 0, imageUrl: '' };
  const deduped = deduplicateUmbrellaPromos([
    unpriced,
    { ...unpriced, id: 'p', productTitlePl: 'Sok Tymbark pomarańcza 1 l', promoPrice: 0, discountPercent: 25, promoBadgePl: 'Przy zakupie 2 szt.' },
  ]);
  assert.equal(deduped.length, 1);
  assert.equal(deduped[0].id, 'p');
  // "jabłko" / "pomarańcza" are bare flavour words, not a "z …" tail, so the shortest title wins
  assert.equal(deduped[0].productTitlePl, 'Sok Tymbark jabłko 1 l');
});

// The live Biedronka feed of 9 Dec 2026: Blix lists the "WSZYSTKIE OLEJE WYBORNY — DRUGI ZA 1 ZŁ"
// box as a header row plus one row per flavour, each with its own crop and none with a price.
const blindRow = (id, title, ingredientId, crop, extra = {}) => ({
  storeId: 'biedronka',
  id,
  ingredientId,
  productTitlePl: title,
  productTitleUk: title,
  promoPrice: 0,
  regularPrice: 0,
  discountPercent: 0,
  validLabel: 'Do 06.12',
  mechanicType: 'SINGLE_DISCOUNT',
  minBuyQty: 1,
  freeQty: 0,
  secondDiscountPercent: 0,
  imageUrl: `https://imgproxy.blix.pl/product_occurrence//${crop}.jpg`,
  ...extra,
});

test('a box header row and its flavours, each with its own crop, collapse into one card', () => {
  const deduped = deduplicateUmbrellaPromos([
    blindRow('h', 'Oleje Wyborny', '', '01084b95'),
    blindRow('a', 'Olej rzepakowy z oliwą z oliwek 5% Wyborny', 'oil', 'dc2ca131'),
    blindRow('b', 'Olej słonecznikowy Wyborny', 'oil', 'd8f3c281'),
    blindRow('c', 'Olej rzepakowy z pestek winogron Wyborny', 'oil', '99f6b938'),
    blindRow('d', 'Olej rzepakowy Wyborny z pestek winogron', 'oil', '28304480'),
  ]);
  assert.equal(deduped.length, 1);
  assert.equal(deduped[0].productTitlePl, 'Oleje Wyborny');
  // the header row maps to no ingredient; the card stays linked to dishes through a variant
  assert.equal(deduped[0].ingredientId, 'oil');
});

test('the same title words in another order are one offer', () => {
  const deduped = deduplicateUmbrellaPromos([
    blindRow('x', 'Ciasto Cytryniak Oskroba', '', 'f74a902a', { validLabel: 'Do 09.12' }),
    blindRow('y', 'Ciasto Oskroba Cytryniak', '', 'a46e363a', { validLabel: 'Do 10.12' }),
  ]);
  assert.equal(deduped.length, 1);
});

test('unpriced look-alikes of different brands stay apart, even next to a box header', () => {
  const deduped = deduplicateUmbrellaPromos([
    blindRow('j1', 'Kawa ziarnista Krönung Jacobs', 'coffee', 'j1'),
    blindRow('j2', 'Kawa ziarnista Café Crema Jacobs', 'coffee', 'j2'),
    blindRow('d1', 'Kawa ziarnista Home Barista Caffe Crema Forte Dallmayr', 'coffee', 'd1'),
    blindRow('n1', 'Kawa rozpuszczalna Classic Nescafé', '', 'n1'),
    // "d'Or" is too short to count, so this header's brand is just "cafe" — still not Jacobs' "Café Crema"
    blindRow('c0', "Kawy rozpuszczalne Cafe d'Or", '', 'c0'),
    blindRow('c1', "Kawa mielona Parana Cafe d'Or", 'coffee', 'c1'),
  ]);
  assert.deepEqual(deduped.map((p) => p.id), ['j1', 'd1', 'n1', 'c1']);
});

test('a priced or multi-buy deal needs no brand match: the signature itself is the evidence', () => {
  const deduped = deduplicateUmbrellaPromos([
    blindRow('m1', 'Czekoladki Merci klasyczne', 'milk_chocolate', 'm1', { promoPrice: 15.89 }),
    blindRow('m2', 'Czekoladki Merci świąteczne', 'milk_chocolate', 'm2', { promoPrice: 15.89 }),
  ]);
  assert.equal(deduped.length, 1);
});

test('a header only claims variants of its own store and leaflet run', () => {
  const deduped = deduplicateUmbrellaPromos([
    blindRow('h', 'Oleje Wyborny', '', 'h', { validLabel: 'Do 13.12' }),
    blindRow('v', 'Olej słonecznikowy Wyborny', 'oil', 'v'),
    blindRow('l', 'Olej słonecznikowy Wyborny', 'oil', 'l', { storeId: 'lidl', validLabel: 'Do 13.12' }),
  ]);
  assert.equal(deduped.length, 3);
});

test('deduplicateUmbrellaPromos is a no-op on short and empty inputs', () => {
  assert.deepEqual(deduplicateUmbrellaPromos([]), []);
  assert.deepEqual(deduplicateUmbrellaPromos(null), []);
  assert.equal(deduplicateUmbrellaPromos([WYBORNY_ROWS[0]]).length, 1);
});

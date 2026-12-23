import test from 'node:test';
import { mock } from 'node:test';
import assert from 'node:assert/strict';
import {
  matchOfferToIngredient,
  parsePromoBannerText,
  resolvePromoPackSize,
} from '../tools/promos/promo-mechanics.mjs';
import { leafletBoxKey } from '../lib/promo-mechanics.js';

const fakeRedisStore = new Map();

// api/promos.js imports @upstash/redis at module load time, so this mock must be registered
// before that import resolves — hence the dynamic import() below instead of a static one.
mock.module('@upstash/redis', {
  namedExports: {
    Redis: class {
      // eslint-disable-line no-unused-vars
      constructor() {}
      async get(key) {
        return fakeRedisStore.has(key) ? fakeRedisStore.get(key) : null;
      }
      async set(key, value) {
        fakeRedisStore.set(key, value);
        return 'OK';
      }
    },
  },
});

process.env.SPIZARNIA_KV_REST_API_URL = 'https://fake.upstash.local';
process.env.SPIZARNIA_KV_REST_API_TOKEN = 'fake-token';
process.env.PROMO_ADMIN_TOKEN = 'test-admin-token';

const { default: promosHandler } = await import('../api/promos.js');

function createMockRes() {
  return {
    statusCode: 200,
    headers: {},
    body: null,
    setHeader(k, v) {
      this.headers[k] = v;
    },
    status(code) {
      this.statusCode = code;
      return this;
    },
    json(payload) {
      this.body = payload;
      return this;
    },
    end() {
      return this;
    },
  };
}

test('GET /api/promos returns Polish PLN promotions and supports store filtering', async () => {
  const resAll = createMockRes();
  await promosHandler({ method: 'GET', query: {}, headers: {} }, resAll);

  assert.equal(resAll.statusCode, 200);
  assert.equal(resAll.body.country, 'PL');
  assert.equal(resAll.body.currency, 'PLN');
  assert.ok(Array.isArray(resAll.body.promos));
  assert.ok(resAll.body.promos.length >= 5);

  const resLidl = createMockRes();
  await promosHandler({ method: 'GET', query: { store: 'lidl' }, headers: {} }, resLidl);
  assert.equal(resLidl.statusCode, 200);
  assert.ok(resLidl.body.promos.every((p) => p.storeId === 'lidl'));
});

test('default promos carry v3 multi-buy mechanic fields', async () => {
  const res = createMockRes();
  await promosHandler({ method: 'GET', query: {}, headers: {} }, res);

  const buyXGetY = res.body.promos.find((p) => p.mechanicType === 'BUY_X_GET_Y_FREE');
  assert.ok(buyXGetY, 'expected a BUY_X_GET_Y_FREE promo among the defaults');
  assert.equal(buyXGetY.minBuyQty, 4);
  assert.equal(buyXGetY.freeQty, 2);
  assert.equal(buyXGetY.loyaltyCard, 'Moja Biedronka');

  const secondOff = res.body.promos.find((p) => p.mechanicType === 'SECOND_PERCENT_OFF');
  assert.ok(secondOff, 'expected a SECOND_PERCENT_OFF promo among the defaults');
  assert.equal(secondOff.minBuyQty, 2);
  assert.equal(secondOff.secondDiscountPercent, 70);

  const multiBuy = res.body.promos.find((p) => p.mechanicType === 'MULTI_BUY_PRICE');
  assert.ok(multiBuy, 'expected a MULTI_BUY_PRICE promo among the defaults');
  assert.equal(multiBuy.minBuyQty, 2);

  // Plain discount promos (no multi-buy mechanic) carry non-null typed v3 defaults for Kotlin @Serializable.
  const plain = res.body.promos.find((p) => p.id === 'pr_bied_chicken');
  assert.ok(plain);
  assert.equal(plain.mechanicType, 'SINGLE_DISCOUNT');
  assert.equal(plain.minBuyQty, 1);
});

test('PUT /api/promos requires the admin bearer token', async () => {
  const res = createMockRes();
  await promosHandler({ method: 'PUT', query: {}, headers: {}, body: { promos: [] } }, res);
  assert.equal(res.statusCode, 401);
});

test('PUT /api/promos stores v3 fields and GET round-trips them cleanly', async () => {
  const putPromos = [
    {
      id: 'pr_test_multibuy',
      storeId: 'biedronka',
      ingredientId: 'milk',
      productTitlePl: 'Mleko testowe 1 l',
      productTitleUk: 'Тестове молоко 1 л',
      packQty: 1000,
      packUnitCode: 'ml',
      promoPrice: 1.99,
      regularPrice: 3.99,
      discountPercent: 50,
      validLabel: 'Z kartą Moja Biedronka',
      imageUrl: 'https://example.com/milk.jpg',
      mechanicType: 'BUY_X_GET_Y_FREE',
      minBuyQty: 4,
      freeQty: 2,
      secondDiscountPercent: null,
      promoBadgePl: '2+2 GRATIS',
      promoBadgeUk: '2+2 БЕЗКОШТОВНО',
      loyaltyCard: 'Moja Biedronka',
      limitLabel: 'Limit dzienny 6 szt.',
    },
    {
      // Deliberately missing v3 fields, like an older v2 client would send.
      id: 'pr_test_plain',
      storeId: 'lidl',
      ingredientId: 'rice',
      productTitlePl: 'Ryż testowy',
      productTitleUk: 'Тестовий рис',
      packQty: 400,
      packUnitCode: 'g',
      promoPrice: 4.99,
      regularPrice: 6.99,
      discountPercent: 29,
      validLabel: 'Gazetka tygodnia',
      imageUrl: 'https://example.com/rice.jpg',
    },
  ];

  const putRes = createMockRes();
  await promosHandler(
    {
      method: 'PUT',
      query: {},
      headers: { authorization: 'Bearer test-admin-token' },
      body: { promos: putPromos },
    },
    putRes
  );
  assert.equal(putRes.statusCode, 200);
  assert.equal(putRes.body.count, 2);

  const getRes = createMockRes();
  await promosHandler({ method: 'GET', query: {}, headers: {} }, getRes);
  assert.equal(getRes.statusCode, 200);
  assert.equal(getRes.body.promos.length, 2);

  const multibuy = getRes.body.promos.find((p) => p.id === 'pr_test_multibuy');
  assert.ok(multibuy);
  assert.equal(multibuy.mechanicType, 'BUY_X_GET_Y_FREE');
  assert.equal(multibuy.minBuyQty, 4);
  assert.equal(multibuy.freeQty, 2);
  assert.equal(multibuy.promoBadgePl, '2+2 GRATIS');
  assert.equal(multibuy.loyaltyCard, 'Moja Biedronka');
  assert.equal(multibuy.limitLabel, 'Limit dzienny 6 szt.');

  const plain = getRes.body.promos.find((p) => p.id === 'pr_test_plain');
  assert.ok(plain);
  assert.equal(plain.mechanicType, 'SINGLE_DISCOUNT');
  assert.equal(plain.minBuyQty, 1);
  assert.equal(plain.loyaltyCard, '');
  // Pushed without saying where its -29% came from, so it is served without one.
  assert.equal(plain.promoPrice, 4.99);
  assert.equal(plain.regularPrice, 4.99);
  assert.equal(plain.discountPercent, 0);
  assert.equal(plain.discountSource, '');
});

test('GET /api/promos keeps a leaflet-printed discount and drops a made-up one', async () => {
  const putRes = createMockRes();
  await promosHandler(
    {
      method: 'PUT',
      query: {},
      headers: { authorization: 'Bearer test-admin-token' },
      body: {
        promos: [
          {
            id: 'pr_printed', storeId: 'auchan', ingredientId: 'cream_30', productTitlePl: 'Śmietana 30% 200 g',
            productTitleUk: 'Вершки 30%', packQty: 200, packUnitCode: 'g', promoPrice: 3.13, regularPrice: 4.48,
            discountPercent: 30, discountSource: 'leaflet', validLabel: 'Gazetka tygodnia',
          },
          {
            id: 'pr_reference', storeId: 'biedronka', ingredientId: 'sausage', productTitlePl: 'Parówki Gratka Sokołów',
            productTitleUk: 'Сосиски', packQty: 100, packUnitCode: 'g', promoPrice: 0.99, regularPrice: 11.99,
            discountPercent: 90, validLabel: 'Gazetka tygodnia',
          },
          {
            id: 'pr_token', storeId: 'biedronka', ingredientId: 'parmesan', productTitlePl: 'Ser Grana Padano Gusto Bello',
            productTitleUk: 'Пармезан', packQty: 150, packUnitCode: 'g', promoPrice: 1, regularPrice: 11.99,
            discountPercent: 90, validLabel: 'Gazetka tygodnia',
          },
        ],
      },
    },
    putRes
  );
  assert.equal(putRes.statusCode, 200);

  const getRes = createMockRes();
  await promosHandler({ method: 'GET', query: {}, headers: {} }, getRes);
  const byId = Object.fromEntries(getRes.body.promos.map((p) => [p.id, p]));

  assert.equal(byId.pr_printed.discountPercent, 30);
  assert.equal(byId.pr_printed.regularPrice, 4.48);

  assert.equal(byId.pr_reference.discountPercent, 0);
  assert.equal(byId.pr_reference.regularPrice, 0.99);

  assert.equal(byId.pr_token.promoPrice, 0);
  assert.equal(byId.pr_token.discountPercent, 0);
  assert.equal(byId.pr_token.promoBadgePl, 'Za 1 zł przy zakupie');
});

test('parsePromoBannerText: ignores per-kg reference prices like 17,45 zł/kg', () => {
  const result = parsePromoBannerText('Masło Ekstra 200 g 17,45 zł/kg Cena regularna: 4,99');
  assert.equal(result.promoPrice, null);
  assert.equal(result.regularPrice, 4.99);
});

test('parsePromoBannerText: Biedronka "2+2 GRATIS" multi-buy banner', () => {
  const result = parsePromoBannerText(
    'Z KARTĄ LUB APKĄ MOJA BIEDRONKA 2+2 GRATIS 2 najtańsze produkty gratis MLEKO UHT 3,2% Limit dzienny 6 szt.'
  );
  assert.equal(result.mechanicType, 'BUY_X_GET_Y_FREE');
  assert.equal(result.minBuyQty, 4);
  assert.equal(result.freeQty, 2);
  assert.equal(result.discountPercent, 50);
  assert.equal(result.loyaltyCard, 'Moja Biedronka');
  assert.equal(result.limitLabel, 'Limit dzienny 6 szt.');
});

test('parsePromoBannerText: Biedronka "DRUGI 70% TANIEJ" sausages banner', () => {
  const result = parsePromoBannerText(
    'DRUGI 70% TANIEJ Drugi tańszy produkt 70% taniej WSZYSTKIE PACZKOWANE PARÓWKI Limit dzienny 3 szt.'
  );
  assert.equal(result.mechanicType, 'SECOND_PERCENT_OFF');
  assert.equal(result.minBuyQty, 2);
  assert.equal(result.secondDiscountPercent, 70);
});

test('parsePromoBannerText: Biedronka butter banner with explicit multi-buy and omnibus prices', () => {
  const result = parsePromoBannerText(
    'DRUGI 60% TANIEJ KAŻDA Z 2 SZTUK 3,49 Masło Ekstra Mleczna Dolina 200 g Cena za 1 szt. przed obniżką / poza promocję: 4,99 Limit dzienny 10 szt. na kartę MB'
  );
  assert.equal(result.minBuyQty, 2);
  assert.equal(result.promoPrice, 3.49);
  assert.equal(result.regularPrice, 4.99);
  assert.equal(result.loyaltyCard, 'Moja Biedronka');
});

test('parsePromoBannerText: tolerant of OCR noise (GR4TIS, TANlEJ, spaced "2 + 2")', () => {
  const result = parsePromoBannerText('PROMOCJA 2 + 2 GR4TIS na wybrane jogurty');
  assert.equal(result.mechanicType, 'BUY_X_GET_Y_FREE');
  assert.equal(result.minBuyQty, 4);
  assert.equal(result.freeQty, 2);

  const second = parsePromoBannerText('Drugi produkt 40% TANlEJ');
  assert.equal(second.mechanicType, 'SECOND_PERCENT_OFF');
  assert.equal(second.secondDiscountPercent, 40);
});

test('parsePromoBannerText: returns null mechanic fields and falls back cleanly for plain text', () => {
  const result = parsePromoBannerText('', 999, 20);
  assert.equal(result.mechanicType, null);
  assert.equal(result.promoPrice, 9.99);
  assert.equal(result.discountPercent, 20);
});

test('pork_loin matches raw "Schab wieprzowy" on promo but not "Schab pieczony" deli cold cuts', () => {
  const rawName = 'Schab wieprzowy bez kości pakowany próżniowo Kraina Mięs';
  const rawPriceGrosze = 999;
  const matcher = matchOfferToIngredient(rawName);
  assert.ok(matcher, 'expected a matcher for raw pork loin');
  assert.equal(matcher.id, 'pork_loin');

  const pack = resolvePromoPackSize(rawName, matcher, rawPriceGrosze / 100);
  assert.equal(pack.qty, 1000);
  assert.equal(pack.unitCode, 'g');
  assert.equal(rawPriceGrosze / 100, 9.99);

  const deliMatcher = matchOfferToIngredient('Schab pieczony na maśle Biedronka');
  assert.notEqual(deliMatcher?.id, 'pork_loin');
});

test('matchOfferToIngredient: new produce & dairy/pantry matchers resolve to exact Android catalog ids', () => {
  assert.equal(matchOfferToIngredient('Granat')?.id, 'pomegranate_fruit');
  assert.equal(matchOfferToIngredient('Kaki')?.id, 'persimmon_fruit');
  assert.equal(matchOfferToIngredient('Mandarynki')?.id, 'mandarin');
  assert.equal(matchOfferToIngredient('Ser Mascarpone Galbani')?.id, 'mascarpone');
  assert.equal(matchOfferToIngredient('Cukier puder')?.id, 'powdered_sugar');
  assert.equal(matchOfferToIngredient('Kakao DecoMorreno')?.id, 'cocoa');
});

test('matchOfferToIngredient: "Serek Danio truskawka" does not match fresh berries', () => {
  assert.notEqual(matchOfferToIngredient('Serek Danio truskawka')?.id, 'berries');
});

test('PUT /api/promos with readings lays the leaflet box over the served promo', async () => {
  const cutout = 'c47ebfb4-664e-448f-8731-cd9df0098ddd';
  const putPromos = createMockRes();
  await promosHandler(
    {
      method: 'PUT',
      query: {},
      headers: { authorization: 'Bearer test-admin-token' },
      body: {
        promos: [
          {
            id: 'live_pasztet', storeId: 'biedronka', ingredientId: '', productTitlePl: 'Pasztet z całego kurczaka Sokołów',
            productTitleUk: 'Паштет', packQty: 100, packUnitCode: 'g', promoPrice: 2.49, regularPrice: 2.49,
            discountPercent: 0, discountSource: '', validLabel: 'Gazetka tygodnia',
            imageUrl: `https://imgproxy.blix.pl/product_occurrence//${cutout}.jpg`,
          },
        ],
      },
    },
    putPromos
  );
  assert.equal(putPromos.statusCode, 200);

  // Pushed by the promos-enrich workflow with the moderation token, which the API also accepts.
  process.env.ADMIN_TOKEN = 'moderation-token-of-at-least-24-chars';
  const putReadings = createMockRes();
  await promosHandler(
    {
      method: 'PUT',
      query: {},
      headers: { authorization: `Bearer ${process.env.ADMIN_TOKEN}` },
      body: {
        readings: {
          // "21% TANIEJ — cena za 100 g przed obniżką 3,19"
          [cutout]: { printedPercent: 21, discountPercent: 21, promoPrice: 2.49, regularPrice: 3.19 },
          'not-a-cutout': { printedPercent: 50, promoPrice: 1 },
          '0b8b4ffc-0000-4000-8000-000000000000': { printedPercent: 0 },
        },
      },
    },
    putReadings
  );
  delete process.env.ADMIN_TOKEN;
  assert.equal(putReadings.statusCode, 200);
  assert.equal(putReadings.body.readings, 1);

  const getRes = createMockRes();
  await promosHandler({ method: 'GET', query: {}, headers: {} }, getRes);
  const pasztet = getRes.body.promos.find((p) => p.id === 'live_pasztet');
  assert.equal(pasztet.discountPercent, 21);
  assert.equal(pasztet.regularPrice, 3.19);
  assert.equal(pasztet.discountSource, 'leaflet');
});

test('PUT /api/promos refuses readings without a valid token', async () => {
  const res = createMockRes();
  await promosHandler(
    { method: 'PUT', query: {}, headers: { authorization: 'Bearer nope' }, body: { readings: {} } },
    res
  );
  assert.equal(res.statusCode, 401);
});

test('boxes=1 serves every product of a leaflet box, other clients get one card per box', async () => {
  const key = 'spizarnia:promos_pl_v6';
  const before = fakeRedisStore.get(key);
  const row = (id, title, leafletBox) => ({
    id, storeId: 'lidl', ingredientId: '', productTitlePl: title, productTitleUk: title, packQty: 1,
    packUnitCode: 'pcs', promoPrice: 0, regularPrice: 0, discountPercent: 0, validLabel: 'Gazetka tygodnia',
    imageUrl: `https://imgproxy.blix.pl/product_occurrence//${id}.jpg`, leafletBox,
  });
  fakeRedisStore.set(key, JSON.stringify([
    row('a', 'Orzechy nerkowca Alesto', '1/7/0-0-1-1'),
    row('b', 'Pistacje kalifornijskie Alesto', '1/7/0-0-1-1'),
    row('c', 'Orzechy nerkowca prażone Alesto', '1/8/0-0-1-1'),
  ]));
  try {
    const get = async (query) => {
      const res = createMockRes();
      await promosHandler({ method: 'GET', query, headers: {} }, res);
      return res.body.promos.map((p) => p.id);
    };
    assert.deepEqual(await get({ boxes: '1' }), ['a', 'b', 'c']);
    assert.equal((await get({})).length, 2);
  } finally {
    if (before === undefined) fakeRedisStore.delete(key);
    else fakeRedisStore.set(key, before);
  }
});

test('the leaflet box key is the place on the page, and blank when Blix gives none', () => {
  const offer = { leafletId: 5, pageNumber: 7, area: { topLeftCorner: { x: 0.1, y: 0.2 }, bottomRightCorner: { x: 0.5, y: 0.6 } } };
  assert.equal(leafletBoxKey(offer), leafletBoxKey({ ...offer, name: 'inny produkt' }));
  assert.notEqual(leafletBoxKey(offer), leafletBoxKey({ ...offer, pageNumber: 8 }));
  assert.equal(leafletBoxKey({ leafletId: 5, pageNumber: 7 }), '');
});

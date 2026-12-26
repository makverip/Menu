import test from 'node:test';
import assert from 'node:assert/strict';
import { createPromosHandler } from '../api/promos.js';
import { CHAINS, ChainFeed, KEYS, SWITCHES_FRESH_MS } from '../lib/chains/feed.js';
import { createFakeRedis, createMockRes } from './helpers.js';

const TOKEN = 'a-test-token-of-enough-length';
process.env.ADMIN_TOKEN = TOKEN;
delete process.env.PROMO_ADMIN_TOKEN;

const PRODUCT = 'p0123456789abcd';
const WEBP = Buffer.concat([Buffer.from('RIFF'), Buffer.alloc(4), Buffer.from('WEBP'), Buffer.alloc(200, 7)]).toString('base64');

function setup(start = '2026-12-24T10:00:00Z') {
  const clock = { at: new Date(start) };
  const redis = createFakeRedis();
  redis.hmget = async (key, ...fields) => Promise.all(fields.map((f) => redis.hget(key, f)));
  const newFeed = () => new ChainFeed({ redis, now: () => clock.at, photoUrl: (id) => `https://menu-spizarnia.vercel.app/api/promos?photo=${id}` });
  const feed = newFeed();
  const ask = async (req, on = feed) => {
    const res = createMockRes();
    res.send = function send(bytes) { this.body = bytes; return this; };
    await createPromosHandler(() => on)({ headers: {}, query: {}, ...req }, res);
    return res;
  };
  const put = (body, token = TOKEN) => ask({ method: 'PUT', body, headers: { authorization: `Bearer ${token}` } });
  const get = (query = {}, on = feed) => ask({ method: 'GET', query }, on);
  const wait = (ms) => { clock.at = new Date(clock.at.getTime() + ms); };
  return { redis, feed, newFeed, put, get, wait };
}

const offer = (more = {}) => ({
  storeId: 'biedronka', name: 'Masło Ekstra Mleczna Dolina, 200 g', pack: { qty: 200, unit: 'g' }, price: 3.49, singlePrice: 6.99,
  condition: { type: 'min_qty', qty: 2 }, loyalty: 'card', limit: 4, from: '2026-12-22', to: '2026-12-27', productId: PRODUCT, box: '10-20-30-40',
  leaflet: { id: '1', name: 'Gazetka', url: 'https://www.biedronka.pl/pl/gazetka', page: 7 }, source: 'ocr',
  picture: { url: 'https://images.biedronka.cloud/page7.png', page: 7, area: {} }, ...more,
});
const reading = (offers = [offer()], storeId = 'biedronka') => ({ reading: { storeId, offers, leafletUrl: 'https://www.biedronka.pl/pl/gazetki' } });
const store = (res, id) => res.body.stores.find((s) => s.storeId === id);

test('an offer goes from the workflow to the phone as the app reads it', async () => {
  const { put, get } = setup();
  assert.equal((await put(reading())).statusCode, 200);
  const res = await get({ boxes: '1' });
  assert.equal(res.body.source, 'chains');
  assert.equal(res.headers['Cache-Control'], 'no-store');
  assert.deepEqual(res.body.stores.map((s) => s.storeId), CHAINS);
  const [row] = res.body.promos;
  assert.equal(row.ingredientId, 'butter');
  assert.deepEqual([row.promoPrice, row.regularPrice, row.discountPercent, row.mechanicType, row.minBuyQty], [3.49, 6.99, 50, 'MULTI_BUY_PRICE', 2]);
  assert.deepEqual([row.packQty, row.packUnitCode, row.loyaltyCard, row.limitPacks, row.validLabel], [200, 'g', 'Moja Biedronka', 4, 'Do 27.12']);
  assert.deepEqual([row.startsAt, row.endsAt, row.leafletPageNo, row.leafletBox], ['2026-12-22', '2026-12-27', 7, '1/7/10-20-30-40']);
  assert.equal(row.imageUrl, '');
});

test('nothing of the chain\'s own pictures is stored or sent', async () => {
  const { put, get, redis } = setup();
  await put(reading());
  assert.ok(!(await redis.get(KEYS.offers('biedronka'))).includes('images.biedronka.cloud'));
  assert.ok(!JSON.stringify((await get()).body).includes('images.biedronka.cloud'));
});

test('a chain switched off is gone within a minute, on every server instance, and the others stay', async () => {
  const { put, get, wait, newFeed } = setup();
  await put(reading());
  await put(reading([offer({ storeId: 'dino' })], 'dino'));
  const other = newFeed();
  assert.equal((await get({}, other)).body.promos.length, 2);

  assert.equal((await put({ switches: { biedronka: { offers: false } } })).statusCode, 200);
  const here = await get();
  assert.equal(store(here, 'biedronka').status, 'off');
  assert.deepEqual(here.body.promos.map((p) => p.storeId), ['dino']);

  assert.ok(SWITCHES_FRESH_MS < 60_000);
  wait(SWITCHES_FRESH_MS + 1);
  const there = await get({}, other);
  assert.equal(store(there, 'biedronka').status, 'off');
  assert.deepEqual(there.body.promos.map((p) => p.storeId), ['dino']);

  await put({ switches: { biedronka: { offers: true } } });
  assert.equal(store(await get(), 'biedronka').status, 'ok');
});

const LEAFLET = 'l0123456789abcd';
const photoAt = (id) => `https://menu-spizarnia.vercel.app/api/promos?photo=${id}`;

test('an offer shows its leaflet photo, and the cut-out product as soon as the chain is switched', async () => {
  const { put, get, newFeed } = setup();
  await put({ photos: [{ id: PRODUCT, from: 'biedronka', webp: WEBP }, { id: LEAFLET, from: 'biedronka', webp: WEBP }] });
  await put({ products: [{ id: PRODUCT, name: 'Masło Ekstra Mleczna Dolina, 200 g', photo: 'ok', photoFrom: 'biedronka' }] });
  await put(reading([offer({ leafletPhoto: LEAFLET })]));
  const [row] = (await get()).body.promos;
  assert.equal(row.imageUrl, photoAt(LEAFLET));
  assert.ok(!('leafletPhoto' in row));
  const photo = await get({ photo: LEAFLET });
  assert.equal(photo.statusCode, 200);
  assert.equal(photo.headers['Content-Type'], 'image/webp');
  assert.deepEqual(photo.body, Buffer.from(WEBP, 'base64'));

  // Another chain's switch changes nothing here.
  await put({ switches: { dino: { photos: 'cutout' } } });
  assert.equal((await get()).body.promos[0].imageUrl, photoAt(LEAFLET));

  await put({ switches: { biedronka: { photos: 'cutout' } } });
  assert.equal((await get()).body.promos[0].imageUrl, photoAt(PRODUCT));
  assert.equal((await get({ photo: LEAFLET })).statusCode, 404, 'the fragment is not served any more');
  assert.equal((await get({ photo: LEAFLET }, newFeed())).statusCode, 404);
  assert.equal((await get({ photo: PRODUCT })).statusCode, 200);

  await put({ switches: { biedronka: { photos: 'off' } } });
  assert.equal((await get()).body.promos[0].imageUrl, '');
  assert.equal((await get({ photo: PRODUCT })).statusCode, 404);
  // The offers themselves do not depend on the pictures.
  assert.equal((await get()).body.promos.length, 1);

  await put({ switches: { biedronka: { photos: 'leaflet' } } });
  assert.equal((await get()).body.promos[0].imageUrl, photoAt(LEAFLET));
});

test('an offer without a leaflet photo shows the cut-out product, and without that nothing', async () => {
  const { put, get } = setup();
  await put(reading());
  assert.equal((await get()).body.promos[0].imageUrl, '');
  await put({ photos: [{ id: PRODUCT, from: 'biedronka', webp: WEBP }] });
  await put({ products: [{ id: PRODUCT, name: 'Masło Ekstra Mleczna Dolina, 200 g', photo: 'ok', photoFrom: 'biedronka' }] });
  await put(reading([offer({ leafletPhoto: '../../secret' })]));
  assert.equal((await get()).body.promos[0].imageUrl, photoAt(PRODUCT));
});

test('a cut-out belongs to the chain it was cut from, whoever sells the product', async () => {
  const { put, get } = setup();
  await put({ photos: [{ id: PRODUCT, from: 'biedronka', webp: WEBP }] });
  await put({ products: [{ id: PRODUCT, name: 'Kawa Tchibo', photo: 'ok', photoFrom: 'biedronka' }] });
  await put(reading([offer({ storeId: 'dino' })], 'dino'));
  assert.ok((await get()).body.promos[0].imageUrl);
  await put({ switches: { biedronka: { photos: 'off' } } });
  assert.equal((await get()).body.promos[0].imageUrl, '');
  await put({ switches: { biedronka: { photos: 'cutout', offers: false } } });
  assert.equal((await get()).body.promos[0].imageUrl, '', 'a chain off altogether has no pictures either');
});

test('the workflow learns which leaflet photos are there already', async () => {
  const { put, get, feed } = setup();
  assert.deepEqual(await feed.leafletPhotoIds(), []);
  await put(reading([offer({ leafletPhoto: LEAFLET }), offer({ name: 'Kakao DecoMorreno, 150 g' })]));
  assert.deepEqual(await feed.leafletPhotoIds(), [LEAFLET]);
  assert.equal((await get({ leafletPhotos: '1' })).statusCode, 401);
});

test('ended offers go at midnight in Warsaw; a chain without any says so', async () => {
  const { put, get, wait } = setup('2026-12-27T22:30:00Z');
  await put(reading());
  assert.equal((await get()).body.promos.length, 1, '23:30 in Warsaw on the last day');
  wait(60 * 60_000);
  const res = await get();
  assert.equal(res.body.promos.length, 0);
  assert.equal(store(res, 'biedronka').status, 'empty');
  assert.equal(store(res, 'kaufland').status, 'unavailable');
  wait(6 * 24 * 60 * 60_000);
  assert.equal(store(await get(), 'biedronka').status, 'unavailable', 'nobody has looked for days');
});

test('Auchan without a leaflet found is not said to have none, and its page is named', async () => {
  const { put, get } = setup();
  await put({ reading: { storeId: 'auchan', offers: [], leafletUrl: 'https://www.auchan.pl/pl/gazetki' } });
  const auchan = store(await get(), 'auchan');
  assert.deepEqual([auchan.status, auchan.leafletUrl], ['unavailable', 'https://www.auchan.pl/pl/gazetki']);
  await put(reading([offer({ storeId: 'auchan' })], 'auchan'));
  assert.equal(store(await get(), 'auchan').status, 'ok');
});

test('"Od 28.12" turns to "Do 30.12" on the day', async () => {
  const { put, get, wait } = setup('2026-12-27T12:00:00Z');
  await put(reading([offer({ from: '2026-12-28', to: '2026-12-30' })]));
  assert.equal((await get()).body.promos[0].validLabel, 'Od 28.12');
  wait(24 * 60 * 60_000);
  assert.equal((await get()).body.promos[0].validLabel, 'Do 30.12');
});

test('a new reading replaces that chain only', async () => {
  const { put, get } = setup();
  await put(reading());
  await put(reading([offer({ storeId: 'dino' })], 'dino'));
  await put(reading([offer({ name: 'Kakao DecoMorreno, 150 g' })]));
  assert.deepEqual((await get()).body.promos.map((p) => p.productTitlePl).sort(), ['Kakao DecoMorreno, 150 g', 'Masło Ekstra Mleczna Dolina, 200 g']);
  assert.deepEqual((await get({ store: 'dino' })).body.stores.map((s) => s.storeId), ['dino']);
});

test('what cannot be vouched for is not stored', async () => {
  const { put, get } = setup();
  await put(reading([
    offer({ price: 9.99, singlePrice: 6.99 }), offer({ to: 'soon' }), offer({ storeId: 'lidl' }),
    offer({ name: 'Piwo Żywiec, 500 ml' }), offer({ name: 'Karp filet', pack: null, singlePrice: 0, condition: { type: 'none' } }),
  ]));
  assert.deepEqual((await get()).body.promos, []);
  for (const bad of [{}, { reading: { storeId: 'kaufland', offers: [] } }, { reading: { storeId: 'lidl' } }, { switches: { tesco: { offers: false } } },
    { switches: { lidl: { offers: 'no' } } }, { switches: { lidl: { photos: true } } }, { switches: { lidl: { photos: 'on' } } }, { switches: {} }, { products: 'all' }, { promos: [] }, { switches: { lidl: { offers: false } }, products: [] }]) {
    assert.equal((await put(bad)).statusCode, 400, JSON.stringify(bad));
  }
  const saved = await put({ photos: [{ id: PRODUCT, from: 'lidl', webp: Buffer.alloc(300).toString('base64') }, { id: '../x', from: 'lidl', webp: WEBP }] });
  assert.equal(saved.body.saved, 0);
});

test('managing needs the token, and no answer is given for "nothing stored" when there is no storage', async () => {
  const { put, get } = setup();
  assert.equal((await put({ switches: { lidl: { offers: false } } }, 'wrong')).statusCode, 401);
  assert.equal((await put({ switches: { lidl: { offers: false } } }, '')).statusCode, 401);
  assert.equal((await get({ switches: '1' })).statusCode, 401);
  assert.equal((await get({ products: '1' })).statusCode, 401);
  assert.equal((await get({}, null)).statusCode, 503);
});

test('products no leaflet has carried for half a year are let go', async () => {
  const { put, feed } = setup();
  await put({ products: [{ id: PRODUCT, name: 'Kawa stara', seenAt: '2026-05-01' }, { id: 'pabcdef01234567', name: 'Kawa nowa', seenAt: '2026-12-01' }] });
  assert.deepEqual((await feed.products()).products.map((p) => p.name), ['Kawa nowa']);
});

test('the catalogue comes in pages', async () => {
  const { feed } = setup();
  const id = (n) => `p${n.toString(16).padStart(14, '0')}`;
  for (let part = 0; part < 6; part += 1) await feed.saveProducts(Array.from({ length: 1000 }, (_, i) => ({ id: id(part * 1000 + i), name: 'Kawa Tchibo', seenAt: '2026-12-20' })));
  const first = await feed.products();
  const second = await feed.products(first.next);
  assert.deepEqual([first.products.length, second.products.length, second.next], [5000, 1000, '']);
  assert.equal(new Set([...first.products, ...second.products].map((p) => p.id)).size, 6000);
});

test('a phone learns of a flipped switch from a short answer', async () => {
  const { put, get } = setup();
  const before = (await get({ status: '1' })).body;
  assert.deepEqual(Object.keys(before), ['switchesMark']);
  assert.equal((await get()).body.switchesMark, before.switchesMark);
  await put({ switches: { lidl: { photos: 'cutout' } } });
  const photosOn = (await get({ status: '1' })).body.switchesMark;
  assert.notEqual(photosOn, before.switchesMark);
  await put({ switches: { lidl: { photos: 'leaflet', offers: false } } });
  assert.ok(![photosOn, before.switchesMark].includes((await get({ status: '1' })).body.switchesMark));
});

const mark = async (get, on) => (await get({ status: '1' }, on)).body.switchesMark;

test('a phone learns of newly read offers from the short answer, and finds them', async () => {
  const { put, get, wait, newFeed } = setup();
  const phone = (await get()).body.switchesMark;
  assert.equal(await mark(get), phone);

  await put(reading());
  const news = await mark(get);
  assert.notEqual(news, phone);
  const fetched = (await get()).body;
  assert.equal(fetched.promos.length, 1);
  assert.equal(fetched.switchesMark, news);

  // Another chain, and a price of the same one.
  await put(reading([offer({ storeId: 'dino' })], 'dino'));
  const withDino = await mark(get);
  await put(reading([offer({ price: 2.99 })]));
  const cheaper = await mark(get);
  assert.equal(new Set([phone, news, withDino, cheaper]).size, 4);
  wait(SWITCHES_FRESH_MS + 1);
  assert.equal(await mark(get, newFeed()), cheaper);
});

test('a leaflet read again with the same offers is no news', async () => {
  const { put, get, wait } = setup();
  await put(reading());
  const before = await mark(get);
  wait(24 * 60 * 60 * 1000);
  await put(reading());
  assert.equal(await mark(get), before);
});

test('an offer that got a picture is news', async () => {
  const { put, get } = setup();
  await put(reading());
  const before = await mark(get);
  await put(reading([offer({ leafletPhoto: 'l0123456789abcd' })]));
  const withLeaflet = await mark(get);
  await put({ products: [{ id: PRODUCT, name: 'Masło Ekstra', photo: 'ok', photoFrom: 'dino', seenAt: '2026-12-24' }] });
  await put(reading([offer({ leafletPhoto: 'l0123456789abcd' })]));
  assert.equal(new Set([before, withLeaflet, await mark(get)]).size, 3);
});

test('an instance that still has the old offers does not pass them off as the new ones', async () => {
  const { put, get, wait, newFeed } = setup();
  await put(reading());
  const other = newFeed();
  await get({}, other);
  await put(reading([offer({ price: 2.99 })]));
  wait(SWITCHES_FRESH_MS + 1);
  const stale = (await get({}, other)).body;
  assert.equal(stale.promos[0].promoPrice, 3.49);
  assert.notEqual(stale.switchesMark, await mark(get, other));
  wait(60_000);
  const fresh = (await get({}, other)).body;
  assert.equal(fresh.promos[0].promoPrice, 2.99);
  assert.equal(fresh.switchesMark, await mark(get, other));
});

test('offers stored before there were revisions do not make a phone ask for ever', async () => {
  const { put, get, redis, newFeed } = setup();
  await put(reading());
  const { revision, ...old } = JSON.parse(await redis.get(KEYS.offers('biedronka')));
  assert.match(revision, /^r[0-9a-f]{10}$/);
  await redis.set(KEYS.offers('biedronka'), JSON.stringify(old));
  await redis.del(KEYS.revision('biedronka'));
  const server = newFeed();
  assert.equal((await get({}, server)).body.switchesMark, await mark(get, server));
});

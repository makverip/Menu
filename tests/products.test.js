import test from 'node:test';
import assert from 'node:assert/strict';
import { createProductsHandler, sanitizeEan, sanitizeProduct } from '../api/products.js';
import { createAdminHandler } from '../api/admin.js';
import { computeConsensus, nameSimilarity, normalizeName } from '../api/_lib/consensus.js';
import { networkKey, textRejectionReason, verifyDeviceEnvelope } from '../api/_lib/security.js';
import { createDevice, createFakeRedis, createMockRes } from './helpers.js';

const NOW = Date.UTC(2026, 10, 28, 12, 0, 0);
const EAN = '5900000000017';
const ADMIN = 'test-admin-token-0123456789abcdef';

async function vote(handler, device, name, ip, extra = {}) {
  const res = createMockRes();
  await handler(
    {
      method: 'POST',
      query: {},
      headers: { 'x-forwarded-for': ip },
      body: device.envelope({ ean: EAN, name, quantity: 1000, unit: 'ml', ingredientId: 'milk', aisleId: 'dairy_eggs', ts: NOW, ...extra }),
    },
    res,
  );
  return res;
}

/** The names waiting for the moderator. */
async function waiting(redis) {
  process.env.ADMIN_TOKEN = ADMIN;
  const res = createMockRes();
  await createAdminHandler(() => redis)({ method: 'POST', headers: { authorization: `Bearer ${ADMIN}` }, body: { action: 'listNames' } }, res);
  delete process.env.ADMIN_TOKEN;
  return res.body.items;
}

async function approve(redis, product) {
  process.env.ADMIN_TOKEN = ADMIN;
  const res = createMockRes();
  await createAdminHandler(() => redis)({ method: 'POST', headers: { authorization: `Bearer ${ADMIN}` }, body: { action: 'lockEan', ean: EAN, product } }, res);
  delete process.env.ADMIN_TOKEN;
  return res;
}

async function lookup(handler, ean = EAN) {
  const res = createMockRes();
  await handler({ method: 'GET', query: { ean }, headers: {} }, res);
  return res.body;
}

test('sanitizers reject bad input', () => {
  assert.equal(sanitizeEan('59012345'), '59012345');
  assert.equal(sanitizeEan('5900-1234-5678-9'), '5900123456789');
  assert.equal(sanitizeEan('123'), '');
  assert.equal(sanitizeProduct({ name: 'x' }), null);
  const p = sanitizeProduct({ name: '  Mleko  3,2% ', unit: 'litres', aisleId: 'hack', quantity: -5, ingredientId: 'DROP TABLE' });
  assert.deepEqual(p, { name: 'Mleko 3,2%', quantity: 1, unit: 'pcs', ingredientId: '', aisleId: 'pantry_spices' });
});

test('name normalization and similarity tolerate spelling variants', () => {
  assert.equal(normalizeName('Mleko ŁACIATE 3,2%  1L'), 'mleko laciate 3.2% 1 l');
  assert.ok(nameSimilarity('Mleko Łaciate 3,2% 1l', 'mleko laciate 3.2% 1 l') === 1);
  assert.ok(nameSimilarity('Mleko Łaciate 3,2%', 'Mleko Laciate 3.2 % UHT') >= 0.72);
  assert.ok(nameSimilarity('Mleko Łaciate', 'Piwo Tyskie') < 0.4);
});

test('consensus needs 3 devices, 2 networks and a 70% majority', () => {
  const v = (deviceId, net, name) => ({ deviceId, net, name, quantity: 1, unit: 'pcs', ts: 1 });
  assert.equal(computeConsensus([v('a', 'n1', 'Skyr'), v('b', 'n2', 'Skyr')]).accepted, false);
  assert.equal(computeConsensus([v('a', 'n1', 'Skyr'), v('b', 'n1', 'Skyr'), v('c', 'n1', 'Skyr')]).accepted, false);
  const ok = computeConsensus([v('a', 'n1', 'Skyr naturalny'), v('b', 'n2', 'skyr naturalny'), v('c', 'n1', 'Skyr Naturalny')]);
  assert.equal(ok.accepted, true);
  assert.equal(ok.product.votes, 3);
  const split = computeConsensus([v('a', 'n1', 'Skyr'), v('b', 'n2', 'Skyr'), v('c', 'n3', 'Skyr'), v('d', 'n4', 'Kefir'), v('e', 'n5', 'Kefir')]);
  assert.equal(split.accepted, false, '60% is below the 70% majority');
});

test('signed envelope: tampering, foreign keys and stale timestamps are rejected', () => {
  const dev = createDevice();
  const env = dev.envelope({ ean: EAN, name: 'Mleko', ts: NOW });
  assert.ok(verifyDeviceEnvelope(env, NOW).deviceId);
  assert.equal(verifyDeviceEnvelope({ ...env, payload: env.payload.replace('Mleko', 'Spam') }, NOW).error, 'Bad signature');
  assert.equal(verifyDeviceEnvelope({ ...env, publicKey: createDevice().envelope({}).publicKey }, NOW).error, 'Bad signature');
  assert.equal(verifyDeviceEnvelope(env, NOW + 11 * 60 * 1000).error, 'Stale request');
});

test('a name is offered to the moderator once independent devices agree, and is public once approved', async () => {
  const redis = createFakeRedis();
  const handler = createProductsHandler(() => redis, () => NOW);
  const [a, b, c] = [createDevice(), createDevice(), createDevice()];

  assert.equal((await vote(handler, a, 'Mleko Łaciate 3,2%', '10.0.0.1')).body.accepted, false);
  assert.equal((await waiting(redis)).length, 0, 'one vote is not enough');
  await vote(handler, b, 'mleko laciate 3.2%', '10.0.0.2');
  assert.equal((await waiting(redis)).length, 0, 'same network, two devices');
  const third = await vote(handler, c, 'Mleko Łaciate 3,2%', '192.168.5.9');
  assert.equal(third.body.ok, true);
  assert.equal(third.body.accepted, false, 'agreeing is not approval');
  assert.equal((await lookup(handler)).found, false, 'no phone sees it before a person approved it');

  const [proposal] = await waiting(redis);
  await approve(redis, proposal);
  assert.equal((await waiting(redis)).length, 0);
  // Later votes for something else change nothing.
  for (const ip of ['1.1.1.1', '2.2.2.2', '3.3.3.3', '4.4.4.4']) await vote(handler, createDevice(), 'Trutka na szczury', ip);

  const found = await lookup(handler);
  assert.equal(found.found, true);
  assert.equal(found.product.name, 'Mleko Łaciate 3,2%');
  assert.equal(found.product.unit, 'ml');
  assert.equal(found.product.ingredientId, 'milk');
});

test('one device repeating its vote cannot reach consensus alone', async () => {
  const redis = createFakeRedis();
  const handler = createProductsHandler(() => redis, () => NOW);
  const a = createDevice();
  for (let i = 0; i < 5; i++) await vote(handler, a, 'Spam name', `10.0.${i}.1`);
  assert.equal((await lookup(handler)).found, false);
});

test('unsigned writes, abusive names and links are refused', async () => {
  const handler = createProductsHandler(() => createFakeRedis(), () => NOW);
  const unsigned = createMockRes();
  await handler({ method: 'POST', query: {}, headers: {}, body: { ean: EAN, name: 'Mleko' } }, unsigned);
  assert.equal(unsigned.statusCode, 401);
  assert.equal((await vote(handler, createDevice(), 'Kup tanio www.spam.pl', '1.1.1.1')).statusCode, 422);
  assert.equal(textRejectionReason('Chleb żytni 500 g'), null);
  assert.equal(textRejectionReason('zadzwoń 600 123 456'), 'phone');
});

test('rate limit per device', async () => {
  const redis = createFakeRedis();
  const handler = createProductsHandler(() => redis, () => NOW);
  const a = createDevice();
  let last;
  for (let i = 0; i < 301; i++) last = await vote(handler, a, `Produkt ${i}`, `1.2.3.${i % 200}`);
  assert.equal(last.statusCode, 429);
  assert.equal(last.body.error, 'Too many submissions');
});

test('admin can lock, ban, block a device and export; requires the token', async () => {
  process.env.ADMIN_TOKEN = ADMIN;
  const redis = createFakeRedis();
  const products = createProductsHandler(() => redis, () => NOW);
  const admin = createAdminHandler(() => redis);
  const call = async (body, token = ADMIN) => {
    const res = createMockRes();
    await admin({ method: 'POST', headers: { authorization: `Bearer ${token}` }, body }, res);
    return res;
  };

  assert.equal((await call({ action: 'banEan', ean: EAN }, 'wrong-token-wrong-token-wrong')).statusCode, 401);

  const devs = [createDevice(), createDevice(), createDevice()];
  for (const [i, d] of devs.entries()) await vote(products, d, 'Kefir', `10.${i}.0.1`);
  assert.equal((await waiting(redis)).length, 1);
  process.env.ADMIN_TOKEN = ADMIN;

  const details = await call({ action: 'eanDetails', ean: EAN });
  assert.equal(details.body.votes.length, 3);
  const blocked = await call({ action: 'blockDevice', deviceId: details.body.votes[0].deviceId });
  assert.equal(blocked.body.withdrawnVotes, 1);
  assert.equal((await waiting(redis)).length, 0, 'two remaining votes are below the threshold');
  process.env.ADMIN_TOKEN = ADMIN;

  await call({ action: 'lockEan', ean: EAN, product: { name: 'Kefir naturalny 400 g', quantity: 400, unit: 'g', aisleId: 'dairy_eggs' } });
  assert.equal((await lookup(products)).product.name, 'Kefir naturalny 400 g');

  const exportRes = createMockRes();
  await products({ method: 'GET', query: { export: '1' }, headers: { authorization: `Bearer ${ADMIN}` } }, exportRes);
  assert.equal(exportRes.body.products.length, 1);
  const noToken = createMockRes();
  await products({ method: 'GET', query: { export: '1' }, headers: {} }, noToken);
  assert.equal(noToken.statusCode, 401);

  await call({ action: 'banEan', ean: EAN });
  assert.equal((await lookup(products)).found, false);
  delete process.env.ADMIN_TOKEN;
});

/** Calls the moderation API; `call(action, fields)`. */
function moderator(redis) {
  const admin = createAdminHandler(() => redis);
  return async (action, fields = {}) => {
    process.env.ADMIN_TOKEN = ADMIN;
    const res = createMockRes();
    await admin({ method: 'POST', headers: { authorization: `Bearer ${ADMIN}` }, body: { action, ...fields } }, res);
    delete process.env.ADMIN_TOKEN;
    return res;
  };
}

test('refusing a name takes its votes back and leaves the barcode open for the right one', async () => {
  const redis = createFakeRedis();
  const handler = createProductsHandler(() => redis, () => NOW);
  const call = moderator(redis);
  for (let i = 0; i < 4; i++) await vote(handler, createDevice(), 'Trutka na szczury', `10.${i}.0.1`);
  await vote(handler, createDevice(), 'Kefir', '10.9.0.1');
  assert.equal((await waiting(redis))[0].name, 'Trutka na szczury');

  assert.equal((await call('refuseName', { ean: EAN, name: 'Kefir' })).statusCode, 409, 'not the name the moderator saw');
  assert.equal((await waiting(redis)).length, 1);
  const refused = await call('refuseName', { ean: EAN, name: 'Trutka na szczury' });
  assert.equal(refused.body.withdrawnVotes, 4);
  assert.equal((await waiting(redis)).length, 0);

  for (let i = 1; i < 3; i++) await vote(handler, createDevice(), 'Kefir', `10.1${i}.0.1`);
  assert.equal((await waiting(redis))[0].name, 'Kefir', 'with the honest vote that was there before');
});

test('all who gave a false name are blocked at once, with their votes for other barcodes', async () => {
  const redis = createFakeRedis();
  const handler = createProductsHandler(() => redis, () => NOW);
  const call = moderator(redis);
  const other = '5900000000024';
  const bad = [createDevice(), createDevice(), createDevice()];
  for (const [i, d] of bad.entries()) {
    await vote(handler, d, 'Trutka na szczury', `10.${i}.0.1`);
    await vote(handler, d, 'Spam', `10.${i}.0.1`, { ean: other });
  }
  const honest = createDevice();
  await vote(handler, honest, 'Kefir', '10.9.0.1');
  const out = await call('blockVoters', { ean: EAN, name: 'Trutka na szczury' });
  assert.deepEqual([out.body.blocked, out.body.withdrawnVotes], [3, 6]);
  assert.equal((await waiting(redis)).length, 0);
  assert.equal((await vote(handler, bad[0], 'Spam', '10.0.0.1')).statusCode, 403);
  assert.equal((await vote(handler, honest, 'Kefir', '10.9.0.1')).statusCode, 200);
});

test('every waiting name is on some page of the list', async () => {
  const redis = createFakeRedis();
  const names = Array.from({ length: 250 }, (_, i) => [String(5900000000000 + i), JSON.stringify({ name: `Nazwa ${i}`, votes: i === 7 ? 3 : 4 })]);
  await redis.hset('community:accepted', Object.fromEntries(names));
  const call = moderator(redis);
  const seen = [];
  for (let more = true; more; ) {
    const { body } = await call('listNames', { offset: seen.length });
    seen.push(...body.items.map((p) => p.name));
    more = body.more;
  }
  assert.equal(new Set(seen).size, 250);
  assert.equal(seen.at(-1), 'Nazwa 7', 'the one with the fewest votes is last, not missing');
});

test('a vote that finds the barcode full is told so', async () => {
  const redis = createFakeRedis();
  const handler = createProductsHandler(() => redis, () => NOW);
  await redis.hset(`ean:${EAN}:v`, Object.fromEntries(Array.from({ length: 60 }, (_, i) => [`d${i}`, JSON.stringify({ name: `N${i}` })])));
  const res = await vote(handler, createDevice(), 'Kefir', '10.0.0.1');
  assert.equal(res.statusCode, 200, 'an error would make the app send it again and again');
  assert.equal(res.body.stored, false);
  assert.equal(await redis.hlen(`ean:${EAN}:v`), 60);
});

test('blocking a device with many votes does not wait for them one after another', async () => {
  const redis = createFakeRedis();
  const id = 'a'.repeat(32);
  for (let i = 0; i < 100; i++) await redis.sadd(`dev:${id}:eans`, String(5900000000000 + i));
  let now = 0;
  let most = 0;
  const hgetall = redis.hgetall;
  redis.hgetall = async (k) => {
    most = Math.max(most, ++now);
    await new Promise((r) => setImmediate(r));
    now--;
    return hgetall(k);
  };
  const out = await moderator(redis)('blockDevice', { deviceId: id });
  assert.equal(out.body.withdrawnVotes, 100);
  assert.ok(most > 1 && most <= 25, `${most} at the same time`);
});

test('label data: sanitizers keep only sane values', () => {
  const p = sanitizeProduct({ name: 'Jogurt', ingredients: '  Mleko,   kultury bakterii  ', nutrition: { kcal: 60, protein: 4.5, fat: 'x', carbs: 500, junk: 1 } });
  assert.equal(p.ingredients, 'Mleko, kultury bakterii');
  assert.deepEqual(p.nutrition, { kcal: 60, protein: 4.5 });
  assert.equal(sanitizeProduct({ name: 'Jogurt', nutrition: { kcal: 60 } }).nutrition, undefined);
  assert.equal(sanitizeProduct({ name: 'Jogurt', ingredients: 'ab' }).ingredients, undefined);
});

test('label data reaches everyone only when phones agree on it', async () => {
  const redis = createFakeRedis();
  const h = createProductsHandler(() => redis, () => NOW);
  const label = (ing, kcal) => ({ ingredients: ing, nutrition: { kcal, protein: 3.4, fat: 3.2, carbs: 4.8 } });
  const ing = 'Mleko pasteryzowane, kultury bakterii jogurtowych, mleko w proszku';
  const r1 = await vote(h, createDevice(), 'Jogurt Polski 400 g', '1.1.1.1', label(ing, 61));
  assert.equal(r1.statusCode, 200);
  await vote(h, createDevice(), 'Jogurt Polski 400 g', '2.2.2.2', label(ing.replace('pasteryzowane', 'pasteryzowane '), 61));
  await vote(h, createDevice(), 'Jogurt Polski 400g', '3.3.3.3', label('Wrong text entirely about something else', 99));
  await approve(redis, (await waiting(redis))[0]);
  const found = await lookup(h);
  assert.equal(found.found, true);
  assert.equal(found.product.ingredients, ing);
  assert.equal(found.product.nutrition.kcal, 61);
});

test('the abuse filter matches whole words, not food names that contain a stem', () => {
  for (const ok of ['Grzyby shitake 150 g', 'Grzyby shiitake suszone', 'Marcipan', 'Masa marcipanowa']) {
    assert.equal(textRejectionReason(ok), null, ok);
  }
  for (const bad of ['kurwa', 'Ty CIPA', 'wypierdalaj', 'spierdalaj stąd', 'shit happens', 'нахуй', 'сука']) {
    assert.equal(textRejectionReason(bad), 'abuse', bad);
  }
});

test('a phone refused by the limit on new phones stays refused when it asks again', async () => {
  const redis = createFakeRedis();
  const handler = createProductsHandler(() => redis, () => NOW);
  for (let i = 0; i < 5; i++) assert.equal((await vote(handler, createDevice(), 'Kefir', '10.0.0.1')).statusCode, 200);
  const sixth = createDevice();
  assert.equal((await vote(handler, sixth, 'Kefir', '10.0.0.1')).statusCode, 429);
  assert.equal((await vote(handler, sixth, 'Kefir', '10.0.0.1')).statusCode, 429);
  assert.equal(await redis.hlen(`ean:${EAN}:v`), 5, 'nothing of it is stored');
});

test('the export for the signed pack holds only approved names', async () => {
  const redis = createFakeRedis();
  const handler = createProductsHandler(() => redis, () => NOW);
  for (let i = 0; i < 3; i++) await vote(handler, createDevice(), 'Kefir', `10.${i}.0.1`);
  const read = async () => {
    process.env.ADMIN_TOKEN = ADMIN;
    const res = createMockRes();
    await handler({ method: 'GET', query: { export: '1' }, headers: { authorization: `Bearer ${ADMIN}` } }, res);
    delete process.env.ADMIN_TOKEN;
    return res.body.products;
  };
  assert.deepEqual(await read(), []);
  await approve(redis, (await waiting(redis))[0]);
  const [product] = await read();
  assert.equal(product.name, 'Kefir');
  assert.equal(product.locked, true, 'the pack builder looks for this mark');
});

test('lookups from one address are limited without touching the database', async () => {
  let reads = 0;
  const redis = { async hget() { reads++; return null; } };
  const handler = createProductsHandler(() => redis, () => NOW);
  let last;
  for (let i = 0; i < 130; i++) {
    last = createMockRes();
    await handler({ method: 'GET', query: { ean: EAN }, headers: { 'x-forwarded-for': '9.9.9.9' } }, last);
  }
  assert.equal(last.statusCode, 429);
  assert.ok(Number(last.headers['Retry-After']) >= 1);
  assert.equal(reads, 120);
});

test('the salt of network hashes is a secret wherever there is a database', () => {
  const req = { headers: { 'x-forwarded-for': '10.1.2.3' } };
  const fallback = networkKey(req);
  process.env.KV_REST_API_URL = 'https://db.example';
  process.env.KV_REST_API_TOKEN = 'secret-of-the-database';
  const derived = networkKey(req);
  process.env.NETWORK_SALT = 'chosen';
  const chosen = networkKey(req);
  delete process.env.KV_REST_API_URL;
  delete process.env.KV_REST_API_TOKEN;
  delete process.env.NETWORK_SALT;
  assert.equal(new Set([fallback, derived, chosen]).size, 3);
});

import test from 'node:test';
import assert from 'node:assert/strict';
import { createProductsHandler, sanitizeEan, sanitizeProduct } from '../api/products.js';
import { createAdminHandler } from '../api/admin.js';
import { computeConsensus, nameSimilarity, normalizeName } from '../api/_lib/consensus.js';
import { textRejectionReason, verifyDeviceEnvelope } from '../api/_lib/security.js';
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

test('a product becomes public only after independent devices agree', async () => {
  const redis = createFakeRedis();
  const handler = createProductsHandler(() => redis, () => NOW);
  const [a, b, c] = [createDevice(), createDevice(), createDevice()];

  assert.equal((await vote(handler, a, 'Mleko Łaciate 3,2%', '10.0.0.1')).body.accepted, false);
  assert.equal((await lookup(handler)).found, false, 'one vote is not enough');
  await vote(handler, b, 'mleko laciate 3.2%', '10.0.0.2');
  assert.equal((await lookup(handler)).found, false, 'same network, two devices');
  const third = await vote(handler, c, 'Mleko Łaciate 3,2%', '192.168.5.9');
  assert.equal(third.body.accepted, true);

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
  for (let i = 0; i < 301; i++) last = await vote(handler, a, `Produkt ${i}`, '1.2.3.4');
  assert.equal(last.statusCode, 429);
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
  assert.equal((await lookup(products)).found, true);

  const details = await call({ action: 'eanDetails', ean: EAN });
  assert.equal(details.body.votes.length, 3);
  const blocked = await call({ action: 'blockDevice', deviceId: details.body.votes[0].deviceId });
  assert.equal(blocked.body.withdrawnVotes, 1);
  assert.equal((await lookup(products)).found, false, 'two remaining votes are below the threshold');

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

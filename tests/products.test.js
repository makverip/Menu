import test from 'node:test';
import assert from 'node:assert/strict';
import { createProductsHandler, sanitizeEan, sanitizeProduct } from '../api/products.js';

function createMockRes() {
  return {
    statusCode: 200,
    headers: {},
    body: null,
    setHeader(k, v) { this.headers[k] = v; },
    status(code) { this.statusCode = code; return this; },
    json(payload) { this.body = payload; return this; },
    end() { return this; },
  };
}

function createFakeRedis() {
  const hashes = new Map();
  const counters = new Map();
  return {
    async hgetall(k) { return hashes.has(k) ? { ...hashes.get(k) } : null; },
    async hset(k, obj) { hashes.set(k, { ...(hashes.get(k) || {}), ...obj }); },
    async hincrby(k, f, n) {
      const h = hashes.get(k) || {};
      h[f] = Number(h[f] || 0) + n;
      hashes.set(k, h);
      return h[f];
    },
    async incr(k) { counters.set(k, (counters.get(k) || 0) + 1); return counters.get(k); },
    async expire() { return 1; },
  };
}

test('sanitizers reject bad input', () => {
  assert.equal(sanitizeEan('59012345'), '59012345');
  assert.equal(sanitizeEan('5900-1234-5678-9'), '5900123456789');
  assert.equal(sanitizeEan('123'), '');
  assert.equal(sanitizeProduct({ name: 'x' }), null);
  const p = sanitizeProduct({ name: '  Mleko  3,2% ', unit: 'litres', aisleId: 'hack', quantity: -5, ingredientId: 'DROP TABLE' });
  assert.deepEqual(p, { name: 'Mleko 3,2%', quantity: 1, unit: 'pcs', ingredientId: '', aisleId: 'pantry_spices' });
});

test('POST then GET returns the most voted name', async () => {
  const redis = createFakeRedis();
  const handler = createProductsHandler(() => redis);
  const post = async (name) => {
    const res = createMockRes();
    await handler({ method: 'POST', query: {}, headers: {}, body: { ean: '5900000000017', name, unit: 'ml', quantity: 1000, ingredientId: 'milk', aisleId: 'dairy_eggs' } }, res);
    assert.equal(res.statusCode, 200);
  };
  await post('Mleko Łaciate 3,2%');
  await post('Mleko Łaciate 3,2%');
  await post('Spam name');

  const res = createMockRes();
  await handler({ method: 'GET', query: { ean: '5900000000017' }, headers: {} }, res);
  assert.equal(res.statusCode, 200);
  assert.equal(res.body.found, true);
  assert.equal(res.body.product.name, 'Mleko Łaciate 3,2%');
  assert.equal(res.body.product.votes, 2);
  assert.equal(res.body.product.unit, 'ml');
  assert.equal(res.body.product.ingredientId, 'milk');
});

test('unknown EAN is not found and invalid EAN is rejected', async () => {
  const handler = createProductsHandler(() => createFakeRedis());
  const res = createMockRes();
  await handler({ method: 'GET', query: { ean: '5900000000024' }, headers: {} }, res);
  assert.equal(res.body.found, false);
  const bad = createMockRes();
  await handler({ method: 'GET', query: { ean: 'abc' }, headers: {} }, bad);
  assert.equal(bad.statusCode, 400);
});

test('write rate limit per IP', async () => {
  const redis = createFakeRedis();
  const handler = createProductsHandler(() => redis);
  let last;
  for (let i = 0; i < 201; i++) {
    last = createMockRes();
    await handler({ method: 'POST', query: {}, headers: { 'x-forwarded-for': '1.2.3.4' }, body: { ean: '5900000000031', name: `Produkt ${i}` } }, last);
  }
  assert.equal(last.statusCode, 429);
});

import test from 'node:test';
import assert from 'node:assert/strict';
import promosHandler from '../api/promos.js';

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

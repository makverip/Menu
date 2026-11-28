import test from 'node:test';
import assert from 'node:assert/strict';
import {
  CODE_ALPHABET,
  CODE_LENGTH,
  MAX_STATE_BYTES,
  clientIp,
  createFamilyCreateHandler,
  createFamilyHandler,
  generateFamilyCode,
  normalizeFamilyCode,
} from '../lib/family.js';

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

// Minimal in-memory stand-in for @upstash/redis get/set with NX/XX semantics.
function createFakeRedis() {
  const store = new Map();
  return {
    store,
    async get(key) {
      return store.has(key) ? store.get(key) : null;
    },
    async set(key, value, opts = {}) {
      if (opts.nx && store.has(key)) return null;
      if (opts.xx && !store.has(key)) return null;
      store.set(key, value);
      return 'OK';
    },
  };
}

// Counts calls per identifier; allows `max` per test.
function createFakeLimiter(max = Infinity) {
  const calls = new Map();
  return {
    calls,
    async limit(id) {
      const n = (calls.get(id) || 0) + 1;
      calls.set(id, n);
      return { success: n <= max, reset: Date.now() + 30_000 };
    },
  };
}

function setup({ limit, createLimit, generate } = {}) {
  const redis = createFakeRedis();
  const limiter = createFakeLimiter(limit);
  const createLimiter = createFakeLimiter(createLimit);
  const deps = () => ({ redis, limiter, createLimiter });
  return {
    redis,
    limiter,
    createLimiter,
    family: createFamilyHandler(deps),
    create: createFamilyCreateHandler(deps, generate),
  };
}

function req(method, { code, body, ip = '203.0.113.7', headers = {} } = {}) {
  return {
    method,
    query: {},
    body,
    headers: {
      'x-forwarded-for': `${ip}, 10.0.0.1`,
      ...(code ? { 'x-family-code': code } : {}),
      ...headers,
    },
  };
}

async function call(handler, r) {
  const res = createMockRes();
  await handler(r, res);
  return res;
}

test('generateFamilyCode produces 12 chars from the unambiguous alphabet, all distinct', () => {
  const seen = new Set();
  for (let i = 0; i < 2000; i++) {
    const c = generateFamilyCode();
    assert.equal(c.length, CODE_LENGTH);
    assert.ok([...c].every((ch) => CODE_ALPHABET.includes(ch)), c);
    seen.add(c);
  }
  assert.equal(seen.size, 2000);
  assert.ok(CODE_LENGTH >= 10);
});

test('normalizeFamilyCode accepts dashed/lowercase input and rejects legacy or bad codes', () => {
  const c = generateFamilyCode();
  const dashed = `${c.slice(0, 4)}-${c.slice(4, 8)}-${c.slice(8)}`.toLowerCase();
  assert.equal(normalizeFamilyCode(dashed), c);
  assert.equal(normalizeFamilyCode(` ${c} `), c);
  assert.equal(normalizeFamilyCode('AB12CD'), null); // legacy 6-char client code
  assert.equal(normalizeFamilyCode('FAM-ABCDE'), null);
  assert.equal(normalizeFamilyCode('O0I1L' + c.slice(5)), null); // ambiguous chars
  assert.equal(normalizeFamilyCode(c + 'X'), null);
  assert.equal(normalizeFamilyCode(undefined), null);
  assert.equal(normalizeFamilyCode(['x']), null);
});

test('clientIp uses the first X-Forwarded-For hop', () => {
  assert.equal(clientIp({ headers: { 'x-forwarded-for': '1.2.3.4, 5.6.7.8' } }), '1.2.3.4');
  assert.equal(clientIp({ headers: { 'x-real-ip': '9.9.9.9' } }), '9.9.9.9');
  assert.equal(clientIp({ headers: {} }), 'unknown');
});

test('POST /api/family/create returns a server-generated code and stores initial state', async () => {
  const { create, redis } = setup();
  const res = await call(create, req('POST', { body: { state: { pantry: [{ id: 'p1' }] } } }));

  assert.equal(res.statusCode, 201);
  assert.ok(normalizeFamilyCode(res.body.code), res.body.code);
  const stored = JSON.parse(redis.store.get(`kitchen_family:${res.body.code}`));
  assert.deepEqual(stored.pantry, [{ id: 'p1' }]);
  assert.ok(stored.updatedAt);
});

test('POST /api/family/create ignores a client-supplied code', async () => {
  const { create } = setup();
  const res = await call(create, req('POST', { body: { code: 'MYFAMILY2222', state: {} } }));
  assert.equal(res.statusCode, 201);
  assert.notEqual(res.body.code, 'MYFAMILY2222');
});

test('POST /api/family/create never overwrites an existing family on collision', async () => {
  const codes = ['AAAAAAAAAAAA', 'AAAAAAAAAAAA', 'BBBBBBBBBBBB'];
  const { create, redis } = setup({ generate: () => codes.shift() });

  const first = await call(create, req('POST', { body: { state: { pantry: [{ id: 'a' }] } } }));
  const second = await call(create, req('POST', { body: { state: { pantry: [{ id: 'b' }] } } }));

  assert.equal(first.body.code, 'AAAAAAAAAAAA');
  assert.equal(second.body.code, 'BBBBBBBBBBBB');
  assert.deepEqual(JSON.parse(redis.store.get('kitchen_family:AAAAAAAAAAAA')).pantry, [{ id: 'a' }]);
});

test('POST /api/family/create rejects other methods', async () => {
  const { create } = setup();
  assert.equal((await call(create, req('GET'))).statusCode, 405);
  assert.equal((await call(create, req('PUT'))).statusCode, 405);
});

test('GET /api/family round-trips state and accepts dashed code', async () => {
  const { create, family } = setup();
  const { body } = await call(create, req('POST', { body: { state: { shoppingList: [{ id: 's1' }] } } }));
  const dashed = `${body.code.slice(0, 4)}-${body.code.slice(4, 8)}-${body.code.slice(8)}`;

  const res = await call(family, req('GET', { code: dashed }));
  assert.equal(res.statusCode, 200);
  assert.equal(res.body.found, true);
  assert.deepEqual(res.body.state.shoppingList, [{ id: 's1' }]);
});

test('GET /api/family returns 404 for unknown codes and 400 for missing/invalid codes', async () => {
  const { family } = setup();
  assert.equal((await call(family, req('GET', { code: generateFamilyCode() }))).statusCode, 404);
  assert.equal((await call(family, req('GET'))).statusCode, 400);
  assert.equal((await call(family, req('GET', { code: 'DOM-123' }))).statusCode, 400);
});

test('code in query string is not accepted (kept out of URLs/logs)', async () => {
  const { create, family } = setup();
  const { body } = await call(create, req('POST', { body: {} }));
  const r = req('GET');
  r.query = { code: body.code };
  assert.equal((await call(family, r)).statusCode, 400);
});

test('PUT /api/family updates an existing family', async () => {
  const { create, family, redis } = setup();
  const { body } = await call(create, req('POST', { body: { state: { pantry: [] } } }));

  const res = await call(family, req('PUT', { code: body.code, body: { state: { pantry: [{ id: 'x' }] } } }));
  assert.equal(res.statusCode, 200);
  assert.equal(res.body.success, true);
  assert.deepEqual(JSON.parse(redis.store.get(`kitchen_family:${body.code}`)).pantry, [{ id: 'x' }]);
});

test('PUT /api/family rejects client-chosen codes (cannot create a family)', async () => {
  const { family, redis } = setup();
  const chosen = 'ABCDEFGHJKMN'; // well-formed but never issued by the server
  const res = await call(family, req('PUT', { code: chosen, body: { state: { pantry: [] } } }));
  assert.equal(res.statusCode, 404);
  assert.equal(redis.store.size, 0);

  const legacy = await call(family, req('PUT', { code: 'AB12CD', body: { state: {} } }));
  assert.equal(legacy.statusCode, 400);
  assert.equal(redis.store.size, 0);
});

test('PUT /api/family validates state shape', async () => {
  const { create, family } = setup();
  const { body } = await call(create, req('POST', { body: {} }));
  for (const state of [undefined, null, 'x', [], { pantry: 'nope' }]) {
    const res = await call(family, req('PUT', { code: body.code, body: { state } }));
    assert.equal(res.statusCode, 400, JSON.stringify(state));
  }
});

test('state body is capped at 100 KB', async () => {
  const { create, family, redis } = setup();
  const { body } = await call(create, req('POST', { body: {} }));
  const before = redis.store.get(`kitchen_family:${body.code}`);

  const big = { pantry: [{ note: 'x'.repeat(MAX_STATE_BYTES) }] };
  const put = await call(family, req('PUT', { code: body.code, body: { state: big } }));
  assert.equal(put.statusCode, 413);
  assert.equal(redis.store.get(`kitchen_family:${body.code}`), before);

  const created = await call(create, req('POST', { body: { state: big } }));
  assert.equal(created.statusCode, 413);

  // Multi-byte characters count by UTF-8 bytes, not string length.
  const utf8 = { pantry: [{ note: 'ż'.repeat(MAX_STATE_BYTES / 2 + 10) }] };
  const putUtf8 = await call(family, req('PUT', { code: body.code, body: { state: utf8 } }));
  assert.equal(putUtf8.statusCode, 413);

  // Declared Content-Length over the limit is rejected before parsing state.
  const declared = await call(
    family,
    req('PUT', { code: body.code, body: { state: {} }, headers: { 'content-length': String(MAX_STATE_BYTES * 2) } })
  );
  assert.equal(declared.statusCode, 413);

  // Just under the limit is fine.
  const ok = { pantry: [{ note: 'x'.repeat(MAX_STATE_BYTES - 200) }] };
  assert.equal((await call(family, req('PUT', { code: body.code, body: { state: ok } }))).statusCode, 200);
});

test('requests are rate-limited per client IP with 429 + Retry-After', async () => {
  const { family, limiter } = setup({ limit: 3 });
  const code = generateFamilyCode();
  for (let i = 0; i < 3; i++) {
    assert.equal((await call(family, req('GET', { code, ip: '198.51.100.1' }))).statusCode, 404);
  }
  const blocked = await call(family, req('GET', { code, ip: '198.51.100.1' }));
  assert.equal(blocked.statusCode, 429);
  assert.ok(Number(blocked.headers['Retry-After']) >= 1);

  // A different IP is unaffected.
  assert.equal((await call(family, req('GET', { code, ip: '198.51.100.2' }))).statusCode, 404);
  assert.equal(limiter.calls.get('198.51.100.1'), 4);
});

test('family creation has its own tighter limit', async () => {
  const { create } = setup({ createLimit: 2 });
  assert.equal((await call(create, req('POST', { body: {} }))).statusCode, 201);
  assert.equal((await call(create, req('POST', { body: {} }))).statusCode, 201);
  assert.equal((await call(create, req('POST', { body: {} }))).statusCode, 429);
});

test('OPTIONS preflight allows the X-Family-Code header', async () => {
  const { family } = setup();
  const res = await call(family, req('OPTIONS'));
  assert.equal(res.statusCode, 204);
  assert.match(res.headers['Access-Control-Allow-Headers'], /X-Family-Code/);
});

test('returns 503 when Redis is not configured', async () => {
  const family = createFamilyHandler(() => ({ redis: null }));
  const res = await call(family, req('GET', { code: generateFamilyCode() }));
  assert.equal(res.statusCode, 503);
});

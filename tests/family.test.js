import test from 'node:test';
import assert from 'node:assert/strict';
import {
  CAS_SCRIPT,
  CODE_ALPHABET,
  CODE_LENGTH,
  MAX_RECIPES_BYTES,
  MAX_STATE_BYTES,
  parseKnownRevs,
  clientIp,
  createFamilyCreateHandler,
  createFamilyHandler,
  generateFamilyCode,
  normalizeFamilyCode,
} from '../lib/family.js';
import { addressPrefix, createMemoryLimiter, limitInOrder } from '../lib/request-guard.js';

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

// Minimal in-memory stand-in for @upstash/redis: get/set with NX/XX, mget, and
// the one Lua script the family API runs (compare-and-set of a document).
function createFakeRedis() {
  const store = new Map();
  return {
    store,
    async get(key) {
      return store.has(key) ? store.get(key) : null;
    },
    async mget(...keys) {
      return keys.map((k) => (store.has(k) ? store.get(k) : null));
    },
    async set(key, value, opts = {}) {
      if (opts.nx && store.has(key)) return null;
      if (opts.xx && !store.has(key)) return null;
      store.set(key, value);
      return 'OK';
    },
    async del(...keys) {
      return keys.filter((k) => store.delete(k)).length;
    },
    async eval(script, keys, args) {
      assert.equal(script, CAS_SCRIPT);
      const [docKey, revKey, familyKey] = keys;
      const [json, baseRev] = args;
      if (!store.has(familyKey)) return [-1];
      const cur = Number(store.get(revKey) ?? 0);
      if (Number(baseRev) !== cur) return [0, cur, store.get(docKey) ?? ''];
      store.set(docKey, json);
      store.set(revKey, String(cur + 1));
      return [1, cur + 1];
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

function setup({ limit, addressLimit, createLimit, generate } = {}) {
  const redis = createFakeRedis();
  const familyLimiter = createFakeLimiter(limit);
  const addressLimiter = createFakeLimiter(addressLimit);
  const createLimiter = createFakeLimiter(createLimit);
  const deps = () => ({ redis, familyLimiter, addressLimiter, createLimiter });
  return {
    redis,
    familyLimiter,
    addressLimiter,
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

  const res = await call(family, req('PUT', { code: body.code, body: { state: { pantry: [{ id: 'x' }] }, baseRev: 1 } }));
  assert.equal(res.statusCode, 200);
  assert.equal(res.body.success, true);
  assert.deepEqual(JSON.parse(redis.store.get(`kitchen_family:${body.code}`)).pantry, [{ id: 'x' }]);
});

test('PUT /api/family rejects client-chosen codes (cannot create a family)', async () => {
  const { family, redis } = setup();
  const chosen = 'ABCDEFGHJKMN'; // well-formed but never issued by the server
  const res = await call(family, req('PUT', { code: chosen, body: { state: { pantry: [] }, baseRev: 1 } }));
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

test('state body is capped at 300 KB', async () => {
  const { create, family, redis } = setup();
  const { body } = await call(create, req('POST', { body: {} }));
  const before = redis.store.get(`kitchen_family:${body.code}`);

  const big = { pantry: [{ note: 'x'.repeat(MAX_STATE_BYTES) }] };
  const put = await call(family, req('PUT', { code: body.code, body: { state: big, baseRev: 1 } }));
  assert.equal(put.statusCode, 413);
  assert.equal(redis.store.get(`kitchen_family:${body.code}`), before);

  const created = await call(create, req('POST', { body: { state: big } }));
  assert.equal(created.statusCode, 413);

  // Multi-byte characters count by UTF-8 bytes, not string length.
  const utf8 = { pantry: [{ note: 'ż'.repeat(MAX_STATE_BYTES / 2 + 10) }] };
  const putUtf8 = await call(family, req('PUT', { code: body.code, body: { state: utf8, baseRev: 1 } }));
  assert.equal(putUtf8.statusCode, 413);

  // Declared Content-Length over the limit is rejected before parsing state.
  const declared = await call(
    family,
    req('PUT', { code: body.code, body: { state: {}, baseRev: 1 }, headers: { 'content-length': String(MAX_STATE_BYTES * 2) } })
  );
  assert.equal(declared.statusCode, 413);

  // Just under the limit is fine.
  const ok = { pantry: [{ note: 'x'.repeat(MAX_STATE_BYTES - 200) }] };
  assert.equal((await call(family, req('PUT', { code: body.code, body: { state: ok, baseRev: 1 } }))).statusCode, 200);
});

test('requests are limited per family with 429 + Retry-After, whatever address they come from', async () => {
  const { create, family, familyLimiter, addressLimiter } = setup({ limit: 3 });
  const code = (await call(create, req('POST', { body: {} }))).body.code;
  for (let i = 0; i < 3; i++) {
    assert.equal((await call(family, req('GET', { code, ip: `198.51.100.${i}` }))).statusCode, 200);
  }
  const blocked = await call(family, req('GET', { code, ip: '198.51.100.9' }));
  assert.equal(blocked.statusCode, 429);
  assert.ok(Number(blocked.headers['Retry-After']) >= 1);

  // Another family behind the same address is unaffected.
  const other = (await call(create, req('POST', { body: {} }))).body.code;
  assert.equal((await call(family, req('GET', { code: other, ip: '198.51.100.9' }))).statusCode, 200);

  // Neither the code nor the address is written down for this.
  const names = [...familyLimiter.calls.keys(), ...addressLimiter.calls.keys()].join(' ');
  assert.ok(!names.includes(code) && !names.includes('198.51.100'), names);
});

test('one address trying many codes is stopped too', async () => {
  const { family } = setup({ addressLimit: 3 });
  const tries = [];
  for (let i = 0; i < 4; i++) tries.push((await call(family, req('GET', { code: generateFamilyCode() }))).statusCode);
  assert.deepEqual(tries, [404, 404, 404, 429]);
});

test('DELETE removes the family with all its documents, and later saves are refused', async () => {
  const { create, family, redis } = setup();
  const { code } = (await call(create, req('POST', { body: { state: { pantry: [{ id: 'x' }] } } }))).body;
  await call(family, req('PUT', { code, body: { doc: 'recipes', state: { recipes: [] }, baseRev: 0 } }));
  assert.equal((await call(family, req('DELETE', { code }))).statusCode, 200);
  assert.equal(redis.store.size, 0);

  const read = await call(family, req('GET', { code }));
  assert.equal(read.statusCode, 404);
  assert.equal(read.body.found, false, 'by this the app tells a deleted family from a broken address');
  const saved = await call(family, req('PUT', { code, body: { state: { pantry: [] }, baseRev: 1 } }));
  assert.equal(saved.statusCode, 404);
  assert.equal(saved.body.found, false);
  assert.equal(redis.store.size, 0);
  assert.equal((await call(family, req('DELETE', { code }))).statusCode, 404);
});

test('a database error is logged without the family code or its data', async (t) => {
  const code = generateFamilyCode();
  const lines = [];
  t.mock.method(console, 'error', (...args) => lines.push(args.join(' ')));
  const redis = { async mget() { throw new Error(`max requests limit exceeded, command was: ["mget","kitchen_family:${code}"]`); } };
  const family = createFamilyHandler(() => ({ redis }));
  assert.equal((await call(family, req('GET', { code }))).statusCode, 500);
  assert.match(lines.join(), /max requests limit exceeded/);
  assert.ok(!lines.join().includes(code));
});

test('a flood is stopped in memory, before the limiter that asks the database', async () => {
  const inDatabase = createFakeLimiter();
  const limiter = limitInOrder(createMemoryLimiter(3), inDatabase);
  const answers = [];
  for (let i = 0; i < 6; i++) answers.push((await limiter.limit('x')).success);
  assert.deepEqual(answers, [true, true, true, false, false, false]);
  assert.equal(inDatabase.calls.get('x'), 3);
});

test('changing the address inside one IPv6 network does not reset a limit', async () => {
  const { create } = setup({ createLimit: 2 });
  const from = async (ip) => (await call(create, req('POST', { body: {}, ip }))).statusCode;
  assert.deepEqual([await from('2001:db8:1:2::1'), await from('2001:db8:1:2:aaaa::7')], [201, 201]);
  assert.equal(await from('2001:0db8:0001:0002:9:9:9:9'), 429);
  assert.equal(await from('2001:db8:1:3::1'), 201, 'the next network is somebody else');

  assert.equal(addressPrefix('2a02::5', 4), addressPrefix('2a02:0:0:0:1:2:3:4', 4));
  assert.equal(addressPrefix('::ffff:10.1.2.3', 4), '10.1.2.3');
  assert.equal(addressPrefix('10.1.2.3', 4), '10.1.2.3');
});

test('names every object has are not documents', async () => {
  const { create, family, redis } = setup();
  const { code } = (await call(create, req('POST', { body: {} }))).body;
  for (const doc of ['__proto__', 'constructor', 'toString', ['recipes']]) {
    const res = await call(family, req('PUT', { code, body: { doc, state: { pantry: [] }, baseRev: 0 } }));
    assert.equal(res.statusCode, 400, String(doc));
  }
  assert.deepEqual([...redis.store.keys()].sort(), [`kitchen_family:${code}`, `kitchen_family_rev:${code}`]);
});

test('a family that does not exist is not found, whatever revisions the phone names', async () => {
  const { family } = setup();
  const res = await call(family, req('GET', { code: generateFamilyCode(), headers: { 'x-family-revs': '0,0' } }));
  assert.equal(res.statusCode, 404);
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

// --- Revisions and merging -------------------------------------------------

async function newFamily(env, state = { pantry: [] }) {
  const { body } = await call(env.create, req('POST', { body: { state } }));
  return body.code;
}

test('create starts the family at revision 1', async () => {
  const env = setup();
  const res = await call(env.create, req('POST', { body: { state: {} } }));
  assert.equal(res.body.rev, 1);
  const got = await call(env.family, req('GET', { code: res.body.code }));
  assert.equal(got.body.rev, 1);
  assert.equal(got.body.recipesRev, 0);
  assert.deepEqual(got.body.recipes, []);
});

test('PUT with the current baseRev succeeds and bumps the revision', async () => {
  const env = setup();
  const code = await newFamily(env);
  const res = await call(env.family, req('PUT', { code, body: { state: { pantry: [{ id: 'a' }] }, baseRev: 1 } }));
  assert.equal(res.statusCode, 200);
  assert.equal(res.body.rev, 2);
  const got = await call(env.family, req('GET', { code }));
  assert.equal(got.body.rev, 2);
  assert.deepEqual(got.body.state.pantry, [{ id: 'a' }]);
});

test('PUT with a stale baseRev is refused with 409 and the current state, nothing is overwritten', async () => {
  const env = setup();
  const code = await newFamily(env);
  // Phone A saves first.
  await call(env.family, req('PUT', { code, body: { state: { pantry: [{ id: 'from-a' }] }, baseRev: 1 } }));
  // Phone B still thinks the family is at revision 1.
  const res = await call(env.family, req('PUT', { code, body: { state: { pantry: [{ id: 'from-b' }] }, baseRev: 1 } }));
  assert.equal(res.statusCode, 409);
  assert.equal(res.body.rev, 2);
  assert.deepEqual(res.body.state.pantry, [{ id: 'from-a' }]);
  const stored = JSON.parse(env.redis.store.get(`kitchen_family:${code}`));
  assert.deepEqual(stored.pantry, [{ id: 'from-a' }]);
  // B merges and retries against revision 2.
  const retry = await call(
    env.family,
    req('PUT', { code, body: { state: { pantry: [{ id: 'from-a' }, { id: 'from-b' }] }, baseRev: 2 } })
  );
  assert.equal(retry.statusCode, 200);
  assert.equal(retry.body.rev, 3);
});

test('PUT without baseRev is refused, so nobody overwrites the family unchecked', async () => {
  const env = setup();
  const code = await newFamily(env);
  const res = await call(env.family, req('PUT', { code, body: { state: { pantry: [{ id: 'legacy' }] } } }));
  assert.equal(res.statusCode, 400);
  assert.deepEqual((await call(env.family, req('GET', { code }))).body.state.pantry, []);
});

test('PUT rejects a malformed baseRev and an unknown document', async () => {
  const env = setup();
  const code = await newFamily(env);
  for (const baseRev of [-1, 1.5, 'x', {}]) {
    const res = await call(env.family, req('PUT', { code, body: { state: {}, baseRev } }));
    assert.equal(res.statusCode, 400, JSON.stringify(baseRev));
  }
  const res = await call(env.family, req('PUT', { code, body: { doc: 'secrets', state: {} } }));
  assert.equal(res.statusCode, 400);
});

test('recipes live in their own document with their own revision', async () => {
  const env = setup();
  const code = await newFamily(env);
  const recipes = [{ id: 'custom-1', titlePl: 'Zupa' }];
  const put = await call(env.family, req('PUT', { code, body: { doc: 'recipes', state: { recipes }, baseRev: 0 } }));
  assert.equal(put.statusCode, 200);
  assert.equal(put.body.rev, 1);

  const got = await call(env.family, req('GET', { code }));
  assert.equal(got.body.rev, 1, 'main revision untouched');
  assert.equal(got.body.recipesRev, 1);
  assert.deepEqual(got.body.recipes, recipes);

  const stale = await call(env.family, req('PUT', { code, body: { doc: 'recipes', state: { recipes: [] }, baseRev: 0 } }));
  assert.equal(stale.statusCode, 409);
  assert.deepEqual(stale.body.state.recipes, recipes);
});

test('recipes document is validated and capped separately from the pantry', async () => {
  const env = setup();
  const code = await newFamily(env);
  for (const state of [undefined, {}, { recipes: 'x' }, { recipes: [{ title: 'no id' }] }]) {
    const res = await call(env.family, req('PUT', { code, body: { doc: 'recipes', state, baseRev: 0 } }));
    assert.equal(res.statusCode, 400, JSON.stringify(state));
  }
  // Just under the limit is fine.
  const roomy = { recipes: [{ id: 'r', note: 'x'.repeat(MAX_RECIPES_BYTES - 200) }] };
  assert.equal((await call(env.family, req('PUT', { code, body: { doc: 'recipes', state: roomy, baseRev: 0 } }))).statusCode, 200);
  const huge = { recipes: [{ id: 'r', note: 'x'.repeat(MAX_RECIPES_BYTES) }] };
  assert.equal((await call(env.family, req('PUT', { code, body: { doc: 'recipes', state: huge, baseRev: 1 } }))).statusCode, 413);
});

test('writing recipes for a family that does not exist is refused', async () => {
  const env = setup();
  const res = await call(
    env.family,
    req('PUT', { code: generateFamilyCode(), body: { doc: 'recipes', state: { recipes: [] }, baseRev: 0 } })
  );
  assert.equal(res.statusCode, 404);
  assert.equal(env.redis.store.size, 0);
});

test('families saved by older apps offer their customRecipes until the recipes document exists', async () => {
  const env = setup();
  const code = await newFamily(env, { pantry: [], customRecipes: [{ id: 'custom-old' }] });
  const got = await call(env.family, req('GET', { code }));
  assert.equal(got.body.recipesRev, 0);
  assert.deepEqual(got.body.recipes, [{ id: 'custom-old' }]);
});

test('a poll with known revisions skips unchanged documents', async () => {
  const env = setup();
  const code = await newFamily(env);
  const same = await call(env.family, req('GET', { code, headers: { 'x-family-revs': '1,0' } }));
  assert.equal(same.statusCode, 200);
  assert.equal(same.body.stateUnchanged, true);
  assert.equal(same.body.recipesUnchanged, true);
  assert.equal(same.body.state, undefined);

  await call(env.family, req('PUT', { code, body: { doc: 'recipes', state: { recipes: [{ id: 'r1' }] }, baseRev: 0 } }));
  const changed = await call(env.family, req('GET', { code, headers: { 'x-family-revs': '1,0' } }));
  assert.equal(changed.body.stateUnchanged, true);
  assert.equal(changed.body.state, undefined);
  assert.deepEqual(changed.body.recipes, [{ id: 'r1' }]);
  assert.equal(changed.body.recipesRev, 1);

  // A malformed header is ignored: full response.
  const bad = await call(env.family, req('GET', { code, headers: { 'x-family-revs': 'x' } }));
  assert.ok(bad.body.state);
});

test('parseKnownRevs accepts only "<main>,<recipes>"', () => {
  assert.deepEqual(parseKnownRevs('5,3'), { main: 5, recipes: 3 });
  assert.deepEqual(parseKnownRevs(' 0 , 0 '), { main: 0, recipes: 0 });
  assert.equal(parseKnownRevs('5'), null);
  assert.equal(parseKnownRevs('5,-1'), null);
  assert.equal(parseKnownRevs(undefined), null);
});

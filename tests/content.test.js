import test from 'node:test';
import assert from 'node:assert/strict';
import { generateKeyPairSync } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { createSuggestionsHandler } from '../api/suggestions.js';
import { createAdminHandler } from '../api/admin.js';
import { createContentHandler } from '../api/content.js';
import { buildPack, signBytes, verifyBytes } from '../tools/content/pack-lib.mjs';
import { githubContentClient } from '../lib/github-content.js';
import { createDevice, createFakeRedis, createMockRes } from './helpers.js';

const NOW = Date.UTC(2026, 10, 28, 12, 0, 0);
const WEBP = Buffer.concat([Buffer.from('RIFF'), Buffer.alloc(4), Buffer.from('WEBPVP8 '), Buffer.alloc(32)]);

const recipe = {
  id: 'pl_zurek',
  titlePl: 'Żurek',
  titleUk: 'Журек',
  categoryId: 'lunch',
  timeMinutes: 60,
  baseServings: 4,
  ingredients: [{ ingredientId: 'sausage', namePl: 'Kiełbasa', nameUk: 'Ковбаса', quantity: 300, unitCode: 'g' }],
  stepsPl: ['Gotuj.'],
  stepsUk: ['Варіть.'],
  photo: 'photos/zurek.webp',
  photoCredit: '© Autor · CC BY-SA 4.0 · Wikimedia Commons',
};

test('pack build validates recipes and names photos by content hash', () => {
  const { pack, photos, errors } = buildPack(
    { recipes: [recipe], photoOverrides: [{ recipeId: 'rec_bigos', photo: 'photos/zurek.webp', photoCredit: '© A · CC0' }] },
    [{ ean: '5900000000017', name: 'Kefir', quantity: 400, unit: 'g' }],
    () => WEBP,
    1764331200,
  );
  assert.deepEqual(errors, []);
  assert.match(pack.recipes[0].photo, /^photos\/[0-9a-f]{64}\.webp$/);
  assert.equal(Object.keys(photos).length, 1, 'same bytes are stored once');
  assert.equal(pack.barcodes[0].ean, '5900000000017');

  const bad = buildPack(
    { recipes: [{ ...recipe, id: 'Bad Id', categoryId: 'dinner', photo: '../../etc/passwd', ingredients: [] }] },
    [],
    () => Buffer.from('not an image'),
    1,
  );
  assert.ok(bad.errors.length >= 4);
  assert.equal(buildPack({ recipes: [{ ...recipe, photoCredit: '' }] }, [], () => WEBP, 1).errors.length, 1, 'photo credit is required');
  assert.equal(buildPack({ recipes: [recipe] }, [], () => Buffer.from('plain text'), 1).errors.length, 1, 'non-image rejected');
});

test('pack recipes may count bread in slices and garlic in cloves (fixture shared with ContentPackTest)', () => {
  const source = JSON.parse(readFileSync(new URL('../test/fixtures/recipe-units.json', import.meta.url), 'utf8'));
  const { pack, errors } = buildPack(
    source,
    [{ ean: '5900000000031', name: 'Chleb tostowy', quantity: 8, unit: 'slice' }],
    () => WEBP,
    1,
  );
  assert.deepEqual(errors, []);
  assert.deepEqual(pack.recipes[0].ingredients.map((i) => i.unitCode), ['slice', 'clove', 'g']);
  assert.equal(pack.barcodes[0].unit, 'pcs', 'barcodes never count slices');
});

test('pack signature verifies and detects any change', () => {
  const { privateKey, publicKey } = generateKeyPairSync('ec', { namedCurve: 'prime256v1' });
  const pem = privateKey.export({ type: 'pkcs8', format: 'pem' });
  const pub = publicKey.export({ type: 'spki', format: 'der' }).toString('base64');
  const bytes = Buffer.from(JSON.stringify({ format: 1, version: 5, recipes: [] }));
  const sig = signBytes(bytes, pem);
  assert.equal(verifyBytes(bytes, sig, pub), true);
  assert.equal(verifyBytes(Buffer.from(bytes.toString().replace('5', '6')), sig, pub), false);
});

test('suggestions are signed, filtered, rate limited and listed for the admin', async () => {
  process.env.ADMIN_TOKEN = 'test-admin-token-0123456789abcdef';
  const redis = createFakeRedis();
  const handler = createSuggestionsHandler(() => redis, () => NOW);
  const dev = createDevice();
  const send = async (payload, ip = '10.0.0.1') => {
    const res = createMockRes();
    await handler({ method: 'POST', headers: { 'x-forwarded-for': ip }, body: dev.envelope({ ts: NOW, ...payload }) }, res);
    return res;
  };

  const ok = await send({ kind: 'recipe_photo', recipeId: 'rec_bigos', text: 'Фото не відповідає страві', lang: 'uk' });
  assert.equal(ok.statusCode, 200);
  assert.equal((await send({ kind: 'other', text: 'x'.repeat(900), pad: 'y'.repeat(4000) })).statusCode, 400, 'text suggestions stay small');
  assert.equal((await send({ kind: 'hack', text: 'x' })).statusCode, 400);
  assert.equal((await send({ kind: 'other', text: 'see https://evil.example' })).statusCode, 422);
  for (let i = 0; i < 9; i++) await send({ kind: 'other', text: `idea ${i}` });
  assert.equal((await send({ kind: 'other', text: 'one too many' })).statusCode, 429);

  const admin = createAdminHandler(() => redis);
  const res = createMockRes();
  await admin({ method: 'POST', headers: { authorization: `Bearer ${process.env.ADMIN_TOKEN}` }, body: { action: 'listSuggestions' } }, res);
  assert.equal(res.body.items.length, 10);
  const target = res.body.items.find((s) => s.kind === 'recipe_photo');
  assert.equal(target.recipeId, 'rec_bigos');
  const resolved = createMockRes();
  await admin({ method: 'POST', headers: { authorization: `Bearer ${process.env.ADMIN_TOKEN}` }, body: { action: 'resolveSuggestion', id: target.id } }, resolved);
  assert.equal(resolved.body.ok, true);
  delete process.env.ADMIN_TOKEN;
});

test('every kind of note the app can send is taken by the server and named in the panel', async () => {
  const app = readFileSync(new URL('../android/app/src/main/kotlin/pl/spizarnia/app/data/CommunityClient.kt', import.meta.url), 'utf8');
  const kinds = [...app.match(/enum class SuggestionKind[^{]*\{([^}]*)\}/)[1].matchAll(/\("(\w+)"\)/g)].map((m) => m[1]);
  assert.ok(kinds.includes('report'), 'objectionable content can be reported');
  const panel = readFileSync(new URL('../public/admin.js', import.meta.url), 'utf8');
  const handler = createSuggestionsHandler(() => createFakeRedis(), () => NOW);
  for (const kind of kinds) {
    const res = createMockRes();
    await handler({ method: 'POST', headers: { 'x-forwarded-for': '10.0.0.7' }, body: createDevice().envelope({ ts: NOW, kind, text: 'some text', lang: 'pl' }) }, res);
    assert.equal(res.statusCode, 200, kind);
    assert.match(panel, new RegExp(`\\b${kind}: '`), kind);
  }
});

const offered = {
  titleUk: 'Сирники бабусі',
  categoryId: 'breakfast',
  timeMinutes: 25,
  baseServings: 2,
  ingredients: [
    { ingredientId: 'cottage_cheese', namePl: 'Twaróg', nameUk: 'Сир кисломолочний', quantity: 400, unitCode: 'g' },
    { ingredientId: 'eggs', namePl: 'Jajka', nameUk: 'Яйця', quantity: 2, unitCode: 'pcs' },
  ],
  stepsUk: ['Змішати сир з яйцями.', 'Обсмажити з двох боків.'],
};

function adminCall(admin, body) {
  return (async () => {
    const res = createMockRes();
    await admin({ method: 'POST', headers: { authorization: `Bearer ${process.env.ADMIN_TOKEN}` }, body }, res);
    return res;
  })();
}

test('a recipe offered for everyone is validated like the pack and waits for the moderator', async () => {
  process.env.ADMIN_TOKEN = 'test-admin-token-0123456789abcdef';
  const redis = createFakeRedis();
  const handler = createSuggestionsHandler(() => redis, () => NOW);
  const dev = createDevice();
  const send = async (payload) => {
    const res = createMockRes();
    await handler({ method: 'POST', headers: { 'x-forwarded-for': '10.0.0.2' }, body: dev.envelope({ ts: NOW, kind: 'recipe_submission', lang: 'uk', ...payload }) }, res);
    return res;
  };
  const statuses = async (ids) => {
    const res = createMockRes();
    await handler({ method: 'GET', headers: {}, query: { ids: ids.join(',') } }, res);
    return res.body.statuses;
  };

  assert.equal((await send({ recipe: offered })).statusCode, 400, 'consent is required');
  assert.equal((await send({ recipe: { ...offered, ingredients: [{ ...offered.ingredients[0], ingredientId: '' }] }, consent: true })).statusCode, 400, 'every ingredient must be a catalog product');
  assert.equal((await send({ recipe: { ...offered, stepsUk: ['Пишіть на www.example.com'] }, consent: true })).statusCode, 422, 'no links');
  assert.equal((await send({ recipe: { ...offered, timeMinutes: 900 }, consent: true })).statusCode, 400);

  const ok = await send({ recipe: { ...offered, id: 'rec_bigos', photo: 'https://tracker.example/x.png' }, consent: true });
  assert.equal(ok.statusCode, 200);
  const id = ok.body.id;
  assert.deepEqual(await statuses([id, 's_unknown_1', '../../etc']), { [id]: { status: 'pending' } });

  const admin = createAdminHandler(() => redis, () => null, () => NOW);
  const list = await adminCall(admin, { action: 'listSuggestions' });
  const item = list.body.items.find((s) => s.id === id);
  assert.equal(list.body.publishing, false);
  assert.equal(item.status, 'pending');
  assert.equal(item.text, 'Сирники бабусі');
  assert.match(item.recipe.id, /^community_[a-z0-9_]+$/, 'the server picks the id, so a built-in recipe cannot be replaced');
  assert.equal(item.recipe.titlePl, 'Сирники бабусі', 'one language fills the other for the moderator to translate');
  assert.deepEqual(item.recipe.stepsPl, offered.stepsUk);
  assert.equal(item.recipe.photo, undefined, 'users never send photos');

  const noGithub = await adminCall(admin, { action: 'createRecipePr', id });
  assert.equal(noGithub.statusCode, 503);

  const prs = [];
  const withGithub = createAdminHandler(() => redis, () => ({
    async addRecipePullRequest(recipe, meta) { prs.push({ recipe, meta }); return { url: 'https://github.com/o/r/pull/7', branch: 'community/x' }; },
  }), () => NOW);
  const bad = await adminCall(withGithub, { action: 'createRecipePr', id, recipe: { ...item.recipe, categoryId: 'dessert' } });
  assert.equal(bad.statusCode, 400, 'the moderator edit is validated too');
  const edited = { ...item.recipe, titlePl: 'Serniczki babci', stepsPl: ['Wymieszaj twaróg z jajkami.', 'Smaż z obu stron.'] };
  const pr = await adminCall(withGithub, { action: 'createRecipePr', id, recipe: edited });
  assert.equal(pr.statusCode, 200);
  assert.equal(prs.length, 1);
  assert.equal(prs[0].recipe.titlePl, 'Serniczki babci');
  assert.ok(!prs[0].meta.body.includes(item.deviceId), 'the pull request does not name the device');
  assert.deepEqual(await statuses([id]), { [id]: { status: 'accepted', packRecipeId: item.recipe.id } });
  assert.equal((await adminCall(admin, { action: 'listSuggestions' })).body.items.length, 0, 'done items leave the queue');

  const second = await send({ recipe: offered, consent: true });
  await adminCall(admin, { action: 'rejectSuggestion', id: second.body.id });
  assert.deepEqual(await statuses([second.body.id]), { [second.body.id]: { status: 'rejected' } });
  const third = await send({ recipe: offered, consent: true });
  await adminCall(admin, { action: 'resolveSuggestion', id: third.body.id });
  assert.equal((await statuses([third.body.id]))[third.body.id].status, 'rejected', 'closing an offer without a PR declines it');
  delete process.env.ADMIN_TOKEN;
});

test('the GitHub client adds the recipe on a new branch and opens a pull request', async () => {
  const calls = [];
  const file = { recipes: [{ id: 'pl_zurek' }], photoOverrides: [], removedRecipeIds: [] };
  const fetchImpl = async (url, init) => {
    const path = url.replace('https://api.github.com/repos/o/r', '');
    calls.push({ method: init.method, path, body: init.body ? JSON.parse(init.body) : null, auth: init.headers.Authorization });
    const reply = (data, status = 200) => ({ ok: status < 300, status, json: async () => data });
    if (init.method === 'GET' && path === '') return reply({ default_branch: 'main' });
    if (init.method === 'GET' && path.startsWith('/contents/')) return reply({ sha: 'filesha', content: Buffer.from(JSON.stringify(file)).toString('base64') });
    if (init.method === 'GET' && path.startsWith('/git/ref/')) return reply({ object: { sha: 'headsha' } });
    if (init.method === 'POST' && path === '/git/refs') return reply({}, 201);
    if (init.method === 'PUT') return reply({}, 200);
    if (init.method === 'POST' && path === '/pulls') return reply({ html_url: 'https://github.com/o/r/pull/9' }, 201);
    return reply({ message: 'unexpected' }, 500);
  };
  assert.equal(githubContentClient({ token: '', repo: 'o/r', fetchImpl }), null);
  assert.equal(githubContentClient({ token: 't', repo: 'not a repo', fetchImpl }), null);
  const gh = githubContentClient({ token: 'secret-token', repo: 'o/r', fetchImpl });
  const out = await gh.addRecipePullRequest({ id: 'community_abc' }, { title: 'T', body: 'B' });
  assert.equal(out.url, 'https://github.com/o/r/pull/9');
  const put = calls.find((c) => c.method === 'PUT');
  assert.equal(put.body.branch, 'community/community_abc');
  assert.equal(put.body.sha, 'filesha');
  const written = JSON.parse(Buffer.from(put.body.content, 'base64').toString('utf8'));
  assert.deepEqual(written.recipes.map((r) => r.id), ['pl_zurek', 'community_abc']);
  assert.deepEqual(calls.find((c) => c.path === '/git/refs').body, { ref: 'refs/heads/community/community_abc', sha: 'headsha' });
  assert.ok(calls.every((c) => c.auth === 'Bearer secret-token'));
  await assert.rejects(gh.addRecipePullRequest({ id: 'pl_zurek' }, { title: 'T', body: 'B' }), (e) => e.status === 409);
});

test('/content relays the signed pack from the content-pack branch and lets the CDN cache it', async () => {
  const seen = [];
  const files = { 'pack.json': '{"format":1}', 'pack.json.sig': 'c2ln' };
  const fetchImpl = async (url, init) => {
    seen.push({ url, auth: init.headers.Authorization, accept: init.headers.Accept });
    const path = decodeURIComponent(new URL(url).pathname.replace('/repos/o/r/contents/', ''));
    if (!(path in files)) return { ok: false, status: 404, arrayBuffer: async () => new ArrayBuffer(0) };
    return { ok: true, status: 200, arrayBuffer: async () => new TextEncoder().encode(files[path]).buffer };
  };
  const handler = createContentHandler(fetchImpl, { GITHUB_CONTENT_REPO: 'o/r', GITHUB_CONTENT_TOKEN: 'tok' });
  const get = async (path, method = 'GET') => {
    const res = createMockRes();
    res.sent = null;
    res.end = function (b) { this.sent = b; return this; };
    await handler({ method, query: { path } }, res);
    return res;
  };

  const pack = await get('pack.json');
  assert.equal(pack.statusCode, 200);
  assert.equal(pack.sent.toString(), '{"format":1}');
  assert.equal(pack.headers['Content-Type'], 'application/json');
  assert.match(pack.headers['Cache-Control'], /s-maxage=600/);
  assert.equal(seen[0].url, 'https://api.github.com/repos/o/r/contents/pack.json?ref=content-pack');
  assert.equal(seen[0].auth, 'Bearer tok');
  assert.equal(seen[0].accept, 'application/vnd.github.raw');

  assert.equal((await get('pack.json.sig')).headers['Content-Type'], 'text/plain; charset=utf-8');
  assert.equal((await get(`photos/${'a'.repeat(64)}.webp`)).statusCode, 404, 'missing on the branch');
  const before = seen.length;
  const res = createMockRes();
  await handler({ method: 'GET', query: { path: 'pack.json', x: '1' } }, res);
  assert.equal(res.statusCode, 404, 'an address with something added to it has no copy at the CDN');
  for (const bad of ['../secrets', 'content/recipes.json', 'photos/x.webp', 'pack.json?x', `photos/${'a'.repeat(64)}.svg`]) {
    assert.equal((await get(bad)).statusCode, 404, bad);
  }
  assert.equal(seen.length, before, 'only pack files are ever requested from GitHub');
  assert.equal((await get('pack.json', 'POST')).statusCode, 405);
  const unconfigured = createMockRes();
  await createContentHandler(fetchImpl, {})({ method: 'GET', query: { path: 'pack.json' } }, unconfigured);
  assert.equal(unconfigured.statusCode, 503);
});

test('nothing pushes an offered recipe out of the queue: when it is full, new ones wait', async () => {
  process.env.ADMIN_TOKEN = 'test-admin-token-0123456789abcdef';
  const redis = createFakeRedis();
  let clock = NOW;
  const handler = createSuggestionsHandler(() => redis, () => clock, { limit: () => ({ success: true }) });
  let n = 0;
  const send = async (payload) => {
    n++;
    const res = createMockRes();
    await handler({ method: 'POST', headers: { 'x-forwarded-for': `10.${n >> 8}.${n & 255}.1` }, body: createDevice().envelope({ ts: clock, ...payload }) }, res);
    return res.body.id ?? res.statusCode;
  };
  const first = await send({ kind: 'recipe_submission', recipe: offered, consent: true });
  // Stand-ins for a full queue of notes.
  await redis.lpush('suggestions:ids', ...Array.from({ length: 2000 }, (_, i) => `s_note_${i}`));
  await send({ kind: 'other', text: 'one more note' });
  const admin = createAdminHandler(() => redis, () => null, () => NOW);
  const items = async () => (await adminCall(admin, { action: 'listSuggestions' })).body.items.map((s) => s.id);
  assert.ok((await items()).includes(first));

  await redis.lpush('suggestions:recipe_ids', ...Array.from({ length: 499 }, (_, i) => `s_recipe_${i}`));
  assert.equal(await send({ kind: 'recipe_submission', recipe: offered, consent: true }), 429);
  assert.equal(JSON.parse(await redis.hget('suggestion_status', first)).status, 'pending');
  assert.ok(!(await items()).includes(first), 'the oldest is on the last page');
  const last = await adminCall(admin, { action: 'listSuggestions', limit: 100, offset: 400 });
  assert.ok(last.body.items.some((s) => s.id === first));
  delete process.env.ADMIN_TOKEN;
});

test('one network cannot fill the queue of recipes', async () => {
  const redis = createFakeRedis();
  const handler = createSuggestionsHandler(() => redis, () => NOW);
  const send = async (ip) => {
    const res = createMockRes();
    const body = createDevice().envelope({ ts: NOW, kind: 'recipe_submission', recipe: offered, consent: true });
    await handler({ method: 'POST', headers: { 'x-forwarded-for': ip }, body }, res);
    return res.statusCode;
  };
  const answers = [];
  for (let i = 0; i < 12; i++) answers.push(await send(`10.0.0.${i}`));
  assert.deepEqual(answers, [...Array(10).fill(200), 429, 429]);
  assert.equal(await send('10.0.1.1'), 200);
});

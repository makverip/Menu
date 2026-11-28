import test from 'node:test';
import assert from 'node:assert/strict';
import { generateKeyPairSync } from 'node:crypto';
import { createSuggestionsHandler, issueBody } from '../api/suggestions.js';
import { createAdminHandler } from '../api/admin.js';
import { buildPack, signBytes, verifyBytes } from '../tools/content/pack-lib.mjs';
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
  const mirrored = [];
  const handler = createSuggestionsHandler(() => redis, () => NOW, async (s) => mirrored.push(s));
  const dev = createDevice();
  const send = async (payload, ip = '10.0.0.1') => {
    const res = createMockRes();
    await handler({ method: 'POST', headers: { 'x-forwarded-for': ip }, body: dev.envelope({ ts: NOW, ...payload }) }, res);
    return res;
  };

  const ok = await send({ kind: 'recipe_photo', recipeId: 'rec_bigos', text: 'Фото не відповідає страві', lang: 'uk' });
  assert.equal(ok.statusCode, 200);
  assert.equal(mirrored.length, 1);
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

test('GitHub issue body cannot mention users or inject markup', () => {
  const body = issueBody({ id: 's_1', kind: 'other', text: '@owner ``` <img src=x>', recipeId: '', ean: '', lang: '' });
  assert.ok(!body.includes('@owner'));
  assert.ok(!body.includes('<img'));
  assert.equal(body.match(/```/g).length, 2);
});

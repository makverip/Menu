import test from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import {
  ASSET_FILE,
  ROOT,
  buildCatalog,
  contentHash,
  readCatalogDir,
  renderAsset,
} from '../tools/content/build-catalog.mjs';

const recipe = (id, extra = {}) => ({
  id,
  titlePl: 'Żurek',
  titleUk: 'Журек',
  categoryId: 'soup',
  cuisineId: 'polish',
  timeMinutes: 60,
  baseServings: 4,
  imageUrl: `asset:///recipes/${id}.webp`,
  ingredients: [{ ingredientId: 'sausage', namePl: 'Kiełbasa', nameUk: 'Ковбаса', quantity: 300, unitCode: 'g' }],
  stepsPl: ['Gotuj.'],
  stepsUk: ['Варіть.'],
  ...extra,
});

test('built-in catalog asset is up to date with content/catalog (build-catalog --check)', () => {
  const r = spawnSync(process.execPath, [join(ROOT, 'tools', 'content', 'build-catalog.mjs'), '--check'], { encoding: 'utf8' });
  assert.equal(r.status, 0, r.stderr || r.stdout);
});

test('built-in catalog asset: 635 unique recipes and a matching content hash', () => {
  const asset = JSON.parse(readFileSync(ASSET_FILE, 'utf8'));
  assert.equal(asset.format, 1);
  assert.equal(asset.recipes.length, 635);
  assert.equal(new Set(asset.recipes.map((r) => r.id)).size, 635);
  assert.equal(asset.contentHash, contentHash(asset.recipes));
  const { order } = readCatalogDir();
  assert.deepEqual(asset.recipes.map((r) => r.id), order, 'asset keeps the _index.json order');
});

test('built-in recipes have no warnings: every amount a step shows is whole or a named portion', () => {
  const { files, order } = readCatalogDir();
  const built = buildCatalog(files, order, () => true);
  assert.deepEqual(built.errors, []);
  assert.deepEqual(built.warnings, []);
});

test('a recipe with potatoes says to wash them', () => {
  const { recipes } = JSON.parse(readFileSync(join(ROOT, 'android', 'app', 'src', 'main', 'assets', 'recipes', 'catalog.json'), 'utf8'));
  const says = (steps, wash, potato) => steps.some((t) => t.toLowerCase().split(/(?<=\.)\s/).some((s) => wash.test(s) && potato.test(s)));
  const silent = recipes.filter((r) => r.ingredients.some((i) => i.ingredientId === 'potatoes')).filter((r) => (
    !says(r.steps.map((s) => s.textPl), /umy[jt]|myj|opłucz|wyszoruj/, /ziemniak|potatoes|warzywa/)
    || !says(r.steps.map((s) => s.textUk), /помий|помит|промий|вимий/, /картоп|potatoes|овочі/)));
  assert.deepEqual(silent.map((r) => r.id), []);
});

test('bundler orders by _index.json, then by id, and passes unknown fields through', () => {
  const files = {
    'b_recipe.json': recipe('b_recipe', { schema: 2, tags: ['kids'], futureField: { x: 1 } }),
    'a_recipe.json': recipe('a_recipe'),
    'c_recipe.json': recipe('c_recipe'),
  };
  const { recipes, errors } = buildCatalog(files, ['c_recipe'], () => true);
  assert.deepEqual(errors, []);
  assert.deepEqual(recipes.map((r) => r.id), ['c_recipe', 'a_recipe', 'b_recipe']);
  assert.deepEqual(recipes[2].tags, ['kids']);
  assert.equal(recipes[2].schema, 2);
  assert.deepEqual(recipes[2].futureField, { x: 1 });
  const parsed = JSON.parse(renderAsset(recipes));
  assert.deepEqual(parsed.recipes, recipes);
  assert.equal(parsed.contentHash, contentHash(recipes));
});

test('bundler rejects bad recipes, wrong file names, stale index entries and missing photos', () => {
  const files = {
    'x_recipe.json': recipe('other_id'),
    'bad_unit.json': recipe('bad_unit', { ingredients: [{ ingredientId: 'salt', namePl: 'Sól', nameUk: 'Сіль', quantity: 1, unitCode: 'cup' }] }),
    'no_photo.json': recipe('no_photo'),
    'steps_mismatch.json': recipe('steps_mismatch', { stepsUk: ['Раз.', 'Два.'] }),
  };
  const { errors } = buildCatalog(files, ['ghost'], (rel) => rel !== 'recipes/no_photo.webp');
  const text = errors.join('\n');
  assert.match(text, /file name must be other_id\.json/);
  assert.match(text, /bad_unit\.json\.ingredients\[0\]: unitCode/);
  assert.match(text, /missing photo asset recipes\/no_photo\.webp/);
  assert.match(text, /same number of steps/);
  assert.match(text, /ghost has no catalog\/ghost\.json/);
});

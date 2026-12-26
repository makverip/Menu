import test from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, readFileSync } from 'node:fs';
import { ASPECT_RATIO, STYLE, promptFor } from '../tools/recipe-photos/style.mjs';
import {
  GENERATED_LICENSE, applyGeneratedPhoto, catalogIds, loadDishes, missingPhotoIds,
} from '../tools/recipe-photos/photos-lib.mjs';

test('every recipe without a photo has a dish description, and no description is orphaned', () => {
  const dishes = loadDishes();
  const missing = missingPhotoIds();
  const known = new Set(catalogIds());
  const undescribed = missing.filter((id) => !dishes[id]);
  assert.deepEqual(undescribed, [], 'add these to tools/recipe-photos/dishes.json');
  assert.deepEqual(Object.keys(dishes).filter((id) => !known.has(id)), [], 'descriptions of recipes that do not exist');
  for (const [id, text] of Object.entries(dishes)) {
    assert.ok(text.length >= 30 && text.length <= 400, `${id}: description length ${text.length}`);
    assert.doesNotMatch(text, /\b(photo|photograph|illustration|cartoon|emoji)\b/i, `${id}: the style belongs in style.mjs`);
  }
});

test('the prompt is photorealistic, 4:3, without text or people, and names the dish', () => {
  const p = promptFor('rec_x', { rec_x: 'a bowl of clear chicken broth with noodles' });
  assert.equal(ASPECT_RATIO, '4:3');
  assert.match(p, /^Photorealistic food photograph of a bowl of clear chicken broth with noodles\./);
  assert.match(p, /4:3 landscape/);
  assert.match(p, /No text.*no people, no hands\./);
  assert.equal(p, STYLE('a bowl of clear chicken broth with noodles'));
  assert.throws(() => promptFor('rec_y', {}), /No description for rec_y/);
});

test('applying a generated photo sets imageUrl and one generated credit, idempotently', () => {
  const recipe = { schema: 2, imageUrl: '', id: 'rec_pl_test', titlePl: 'Test', emoji: '🍲' };
  const first = applyGeneratedPhoto(recipe, [{ asset: 'recipes/other.webp', license: 'CC BY-SA 4.0' }], { model: 'm' });
  assert.equal(first.changed, true);
  assert.equal(first.recipe.imageUrl, 'asset:///recipes/rec_pl_test.webp');
  assert.deepEqual(Object.keys(first.recipe), Object.keys(recipe), 'key order is kept');
  assert.equal(first.recipe.emoji, '🍲', 'the emoji stays as the fallback');
  const credit = first.credits.find((c) => c.asset === 'recipes/rec_pl_test.webp');
  assert.equal(credit.source, 'generated');
  assert.equal(credit.license, GENERATED_LICENSE);
  assert.doesNotMatch(credit.license.toLowerCase(), /nc|nd/);

  const again = applyGeneratedPhoto(first.recipe, first.credits, { model: 'm' });
  assert.equal(again.changed, false);
  assert.equal(again.credits.length, 2);

  // A real photo is never replaced.
  const real = applyGeneratedPhoto({ ...recipe, imageUrl: 'asset:///recipes/rec_pl_test.jpg' }, [], { model: 'm' });
  assert.equal(real.changed, false);
  const credited = applyGeneratedPhoto(recipe, [{ asset: 'recipes/rec_pl_test.webp', source: 'https://commons.wikimedia.org/x' }]);
  assert.equal(credited.changed, false);
});

test('a real photo is replaced only when asked for, and its credit goes with it', () => {
  const recipe = { imageUrl: 'asset:///recipes/rec_pl_test.jpg', id: 'rec_pl_test', titlePl: 'Test' };
  const real = { asset: 'recipes/rec_pl_test.jpg', source: 'https://commons.wikimedia.org/x', license: 'CC BY 4.0' };
  const other = { asset: 'recipes/other.webp', license: 'CC BY-SA 4.0' };
  const moved = applyGeneratedPhoto(recipe, [real, other], { model: 'm', replaceReal: true });
  assert.equal(moved.recipe.imageUrl, 'asset:///recipes/rec_pl_test.webp');
  assert.deepEqual(moved.credits.map((c) => c.asset), ['recipes/other.webp', 'recipes/rec_pl_test.webp']);

  const same = { ...recipe, imageUrl: 'asset:///recipes/rec_pl_test.webp' };
  const inPlace = applyGeneratedPhoto(same, [{ ...real, asset: 'recipes/rec_pl_test.webp' }, other], { model: 'm', replaceReal: true });
  assert.equal(inPlace.changed, true);
  assert.deepEqual(inPlace.credits.map((c) => [c.asset, c.source]), [['recipes/rec_pl_test.webp', 'generated'], ['recipes/other.webp', undefined]]);
  assert.equal(applyGeneratedPhoto(inPlace.recipe, inPlace.credits, { model: 'm', replaceReal: true }).changed, false);
});

// The everyday recipes live in Kotlin, not in the catalog; each needs a photo of that very dish.
const ROOT = new URL('../', import.meta.url);
const EVERYDAY_SOURCE = readFileSync(new URL('android/app/src/main/kotlin/pl/spizarnia/app/data/EverydayHomeRecipes.kt', ROOT), 'utf8');
const EVERYDAY = [...EVERYDAY_SOURCE
  .matchAll(/"(rec_eh_\w+)",\s*"[^"]+",\s*"[^"]+",\s*RecipeCategory\.\w+, \d+, \d+, "([^"]*)"/g)]
  .map(([, id, image]) => ({ id, image }));

/** Word for word the catalog's rec_french_toast: the lists show the two as one dish (RecipeVariants.kt). */
const SAME_DISH_AS_IN_CATALOG = ['rec_eh_french_toast_milk'];

test('every everyday recipe is described and shows a credited photo of its own', () => {
  assert.equal(EVERYDAY.length, 56);
  const dishes = JSON.parse(readFileSync(new URL('tools/recipe-photos/everyday-dishes.json', ROOT), 'utf8'));
  assert.deepEqual(Object.keys(dishes).sort(), EVERYDAY.map((r) => r.id).sort());
  const assets = new URL('android/app/src/main/assets/', ROOT);
  const credits = JSON.parse(readFileSync(new URL('recipes/CREDITS.json', assets), 'utf8'));
  assert.deepEqual(EVERYDAY.filter((r) => r.image !== `${r.id}.webp`).map((r) => r.id), SAME_DISH_AS_IN_CATALOG);
  for (const { id, image } of EVERYDAY) {
    assert.ok(existsSync(new URL(`recipes/${image}`, assets)), `${id}: no file ${image}`);
    assert.ok(credits.some((c) => c.asset === `recipes/${image}`), `${id}: no credit for ${image}`);
  }
});

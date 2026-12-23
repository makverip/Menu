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

// The everyday recipes live in Kotlin, not in the catalog; each needs a photo of that very dish.
const ROOT = new URL('../', import.meta.url);
const EVERYDAY = [...readFileSync(new URL('android/app/src/main/kotlin/pl/spizarnia/app/data/EverydayHomeRecipes.kt', ROOT), 'utf8')
  .matchAll(/"(rec_eh_\w+)",\s*"[^"]+",\s*"[^"]+",\s*RecipeCategory\.\w+, \d+, \d+, "([^"]+)"/g)]
  .map(([, id, image]) => ({ id, image }));

/** Still showing the photo of a similar dish. */
const WAITING_FOR_PHOTO = [
  'rec_eh_banana_milkshake', 'rec_eh_banana_pancakes', 'rec_eh_cheese_toast_pan',
  'rec_eh_cocoa_pancakes', 'rec_eh_fluffy_omelette', 'rec_eh_french_toast_milk',
  'rec_eh_fried_fish_potatoes', 'rec_eh_lazy_dumplings', 'rec_eh_pasta_egg_pan',
  'rec_eh_pasta_tomato_butter', 'rec_eh_pierogi_butter_fried', 'rec_eh_scrambled_tomatoes_butter',
  'rec_eh_sweet_milk_rice', 'rec_eh_thin_pancakes', 'rec_eh_tomato_egg_salad',
  'rec_eh_twarog_syrnyky',
];

test('every everyday recipe is described and shows a credited photo of its own', () => {
  assert.equal(EVERYDAY.length, 56);
  const dishes = JSON.parse(readFileSync(new URL('tools/recipe-photos/everyday-dishes.json', ROOT), 'utf8'));
  assert.deepEqual(Object.keys(dishes).sort(), EVERYDAY.map((r) => r.id).sort());
  const assets = new URL('android/app/src/main/assets/', ROOT);
  const credits = JSON.parse(readFileSync(new URL('recipes/CREDITS.json', assets), 'utf8'));
  const borrowed = EVERYDAY.filter((r) => r.image !== `${r.id}.webp`).map((r) => r.id).sort();
  assert.deepEqual(borrowed, WAITING_FOR_PHOTO);
  for (const { id, image } of EVERYDAY) {
    assert.ok(existsSync(new URL(`recipes/${image}`, assets)), `${id}: no file ${image}`);
    assert.ok(credits.some((c) => c.asset === `recipes/${image}`), `${id}: no credit for ${image}`);
  }
});

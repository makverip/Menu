import test from 'node:test';
import assert from 'node:assert/strict';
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

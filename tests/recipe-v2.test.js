import test from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import {
  categoryForCourse,
  formatQuantity,
  legacyStepText,
  parseStepText,
  renderStepText,
  tokenProblems,
  tokenSignature,
  unitLabel,
  withGeneratedFields,
} from '../lib/recipe-render.js';
import { CATEGORIES, stepTimeLowerBound, validateRecipeFields, validateRecipeV2Full } from '../lib/recipe-validate.js';
import { buildPack } from '../tools/content/pack-lib.mjs';
import { ROOT, buildCatalog } from '../tools/content/build-catalog.mjs';
import { loadVocab } from '../tools/content/vocab.mjs';

const FIXTURE_FILE = join(ROOT, 'test', 'fixtures', 'pack-v2.json');
const fixture = JSON.parse(readFileSync(FIXTURE_FILE, 'utf8'));
const vocab = loadVocab();

test('vocabulary: every course maps to an old category, lists have no duplicates', () => {
  for (const c of vocab.courses) assert.ok(CATEGORIES.has(c.categoryId), c.id);
  for (const key of ['mealTimes', 'tags', 'actions', 'tools', 'heat', 'ovenModes', 'scaling', 'yieldModes', 'sections']) {
    assert.ok(Array.isArray(vocab[key]) && vocab[key].length > 0, key);
    assert.equal(new Set(vocab[key]).size, vocab[key].length, `${key} has duplicates`);
  }
  assert.equal(categoryForCourse('sandwich', vocab), 'breakfast');
  assert.equal(categoryForCourse('main', vocab), 'lunch');
  assert.equal(categoryForCourse('dessert', vocab), 'snack');
  assert.equal(categoryForCourse('brunch', vocab), '');
});

test('step tokens parse into text, ingredient and quantity segments', () => {
  assert.deepEqual(parseStepText('Podsmaż {i:onion|cebulę} i wlej {q:1800 ml} wody, dodaj {i:salt}.'), [
    { type: 'text', text: 'Podsmaż ' },
    { type: 'ingredient', key: 'onion', form: 'cebulę' },
    { type: 'text', text: ' i wlej ' },
    { type: 'quantity', amount: 1800, unit: 'ml' },
    { type: 'text', text: ' wody, dodaj ' },
    { type: 'ingredient', key: 'salt', form: '' },
    { type: 'text', text: '.' },
  ]);
  assert.deepEqual(parseStepText('{q:0.5 l}'), [{ type: 'quantity', amount: 0.5, unit: 'l' }]);
  assert.deepEqual(parseStepText('Bez tokenów'), [{ type: 'text', text: 'Bez tokenów' }]);
  assert.deepEqual(parseStepText('{i:Bad Key}'), [{ type: 'text', text: '{i:Bad Key}' }], 'malformed token stays text');

  assert.deepEqual(tokenProblems('Pokrój {i:onion|cebulę}.'), []);
  assert.equal(tokenProblems('{i:}').length, 1);
  assert.equal(tokenProblems('{q:dużo ml}').length, 1);
  assert.equal(tokenProblems('{x:1}').length, 1);
  assert.equal(tokenProblems('Pokrój {i:onion.').length, 1, 'unclosed token');
  assert.deepEqual(tokenSignature('{q:2 l} {i:b|x} {i:a}'), tokenSignature('{i:a|y} {i:b} {q:2 l}'));
  assert.notDeepEqual(tokenSignature('{i:a}'), tokenSignature('{i:a} {i:a}'));
});

test('quantities are formatted like the app (KitchenEngine.formatQty)', () => {
  assert.equal(formatQuantity(2, 'pcs', 'pl'), '2 szt.');
  assert.equal(formatQuantity(2, 'pcs', 'uk'), '2 шт');
  assert.equal(formatQuantity(1500, 'ml', 'pl'), '1,5 l');
  assert.equal(formatQuantity(1000, 'g', 'uk'), '1 кг');
  assert.equal(formatQuantity(0.25, 'tsp', 'pl'), '0,25 łyżeczki');
  assert.equal(formatQuantity(2, 'clove', 'pl'), '2 ząbki');
});

test('step text renders with base quantities, parts, forms and to-taste ingredients', () => {
  const recipe = {
    ingredients: [
      { ingredientId: 'onion', namePl: 'Cebula', nameUk: 'Цибуля', quantity: 2, unitCode: 'pcs' },
      { ingredientId: 'sugar', namePl: 'Cukier', nameUk: 'Цукор', quantity: 60, unitCode: 'g' },
      { ingredientId: 'salt', namePl: 'Sól', nameUk: 'Сіль', quantity: 5, unitCode: 'g', scaling: 'to_taste' },
      { ingredientId: 'butter', key: 'butter_fry', namePl: 'Masło', nameUk: 'Масло', quantity: 20, unitCode: 'g' },
    ],
  };
  const step = { uses: [{ key: 'sugar', part: 0.5 }] };
  assert.equal(renderStepText('Podsmaż {i:onion|cebulę}.', recipe, {}, 'pl'), 'Podsmaż cebulę (2 szt.).');
  assert.equal(renderStepText('{i:onion} pokrój.', recipe, {}, 'pl'), 'Cebula (2 szt.) pokrój.');
  assert.equal(renderStepText('Dodaj {i:onion}.', recipe, {}, 'uk'), 'Dodaj цибуля (2 шт).');
  assert.equal(renderStepText('Dodaj połowę {i:sugar|cukru}.', recipe, step, 'pl'), 'Dodaj połowę cukru (30 g).');
  assert.equal(renderStepText('Dopraw {i:salt|solą}.', recipe, {}, 'pl'), 'Dopraw solą (do smaku).');
  assert.equal(renderStepText('На {i:butter_fry|маслі}.', recipe, {}, 'uk'), 'На маслі (20 г).');
  assert.equal(renderStepText('Wlej {q:1800 ml} wody.', recipe, {}, 'pl'), 'Wlej 1,8 l wody.');
});

test('a mention (part 0) names a product without an amount', () => {
  const recipe = {
    ingredients: [
      { ingredientId: 'couscous', namePl: 'Kuskus', nameUk: 'Кускус', quantity: 200, unitCode: 'g' },
      { ingredientId: 'salt', namePl: 'Sól', nameUk: 'Сіль', quantity: 3, unitCode: 'g', scaling: 'to_taste' },
    ],
  };
  const step = { uses: [{ key: 'couscous', part: 0 }, { key: 'salt', part: 0 }] };
  assert.equal(renderStepText('Rozluźnij {i:couscous|kuskus} z {i:salt|solą}.', recipe, step, 'pl'), 'Rozluźnij kuskus z solą.');
  assert.equal(renderStepText('{i:couscous} розпушіть.', recipe, step, 'uk'), 'Кускус розпушіть.');
});

test('a part is a portion the text names; a re-mention is part 0', () => {
  const recipe = (first, second, textPl, textUk) => ({
    id: 'mention_test', courseId: 'side', titlePl: 'Kuskus', titleUk: 'Кускус', timeMinutes: 10, baseServings: 4,
    ingredients: [{ ingredientId: 'couscous', namePl: 'Kuskus', nameUk: 'Кускус', quantity: 200, unitCode: 'g' }],
    steps: [
      { id: 's1', action: 'soak', uses: [{ key: 'couscous', part: first }], textPl: 'Wsyp {i:couscous|kuskus} do miski.', textUk: 'Висипте {i:couscous|кускус} у миску.' },
      { id: 's2', action: 'mix', uses: [{ key: 'couscous', part: second }], textPl, textUk },
    ],
  });
  const check = (r) => {
    const errors = [];
    const warnings = [];
    validateRecipeV2Full(r, 'r', errors, warnings, vocab);
    return { errors, warnings: warnings.join('\n') };
  };
  const fluff = ['Rozluźnij {i:couscous|kuskus} widelcem.', 'Розпушіть {i:couscous|кускус} виделкою.'];
  assert.deepEqual(check(recipe(1, 0, ...fluff)), { errors: [], warnings: '' });
  assert.match(check(recipe(0.5, 0.5, ...fluff)).warnings, /shows only part of "couscous"/);
  const rest = check(recipe(0.5, 0.5, 'Dosyp resztę {i:couscous|kuskusu}.', 'Досипте решту {i:couscous|кускусу}.'));
  assert.doesNotMatch(rest.warnings, /s2.*shows only part/);
  assert.match(check(recipe(0, 0, ...fluff)).warnings, /is not used in any step with an amount/);
  assert.match(check(recipe(1, -0.5, ...fluff)).errors.join(), /part must be 0 \(a mention\) to 1/);
});

test('old text adds the timer and oven when the text does not say them, then the cue', () => {
  const recipe = { ingredients: [] };
  const step = { textPl: 'Piecz', textUk: 'Випікайте', timer: { minSec: 900, maxSec: 1200 }, oven: { celsius: 180 }, cuePl: 'aż się zarumieni', cueUk: 'до рум’яності' };
  assert.equal(legacyStepText(step, recipe, 'pl'), 'Piecz (180°C, 15–20 min). Aż się zarumieni.');
  assert.equal(legacyStepText(step, recipe, 'uk'), 'Випікайте (180°C, 15–20 хв). До рум’яності.');
  const said = { textPl: 'Piecz 20 minut w 180°C.', textUk: 'Випікайте 20 хвилин при 180°C.', timer: { minSec: 1200 }, oven: { celsius: 180 } };
  assert.equal(legacyStepText(said, recipe, 'pl'), 'Piecz 20 minut w 180°C.');
  assert.equal(legacyStepText({ textPl: 'Odstaw.', timer: { minSec: 7200 } }, recipe, 'pl'), 'Odstaw (2 godz.).');
});

test('v1 recipes are left exactly as they are by the generator', () => {
  const v1 = fixture.source.recipes.find((r) => !r.steps && !r.courseId) ?? { id: 'x', categoryId: 'soup', stepsPl: ['a'] };
  assert.equal(withGeneratedFields(v1, vocab), v1);
  const mizeria = fixture.source.recipes.find((r) => r.id === 'fx_mizeria');
  const g = withGeneratedFields(mizeria, vocab);
  assert.equal(g.categoryId, 'snack', 'categoryId from courseId');
  assert.deepEqual(g.stepsPl, mizeria.stepsPl, 'text-only recipe keeps its text steps');
});

test('shared fixture: the pack built from the source matches test/fixtures/pack-v2.json', () => {
  const built = buildPack(fixture.source, [], () => {
    throw new Error('no photos in the fixture');
  }, fixture.pack.version);
  assert.deepEqual(built.errors, []);
  assert.deepEqual(built.warnings, []);
  if (process.env.UPDATE_FIXTURES === '1') {
    writeFileSync(FIXTURE_FILE, `${JSON.stringify({ ...fixture, pack: built.pack }, null, 2)}\n`);
    return;
  }
  assert.deepEqual(built.pack, fixture.pack, 'stale fixture: run UPDATE_FIXTURES=1 npm test');
});

test('shared fixture: every pack recipe still passes the v1 rules (old apps)', () => {
  for (const r of fixture.pack.recipes) {
    const errors = [];
    validateRecipeFields(r, r.id, errors);
    assert.deepEqual(errors, [], r.id);
    assert.ok(CATEGORIES.has(r.categoryId));
    assert.ok(r.stepsPl.length >= 1 && r.stepsPl.length === r.stepsUk.length);
    for (const s of [...r.stepsPl, ...r.stepsUk]) assert.doesNotMatch(s, /[{}]/, `${r.id}: token left in old text: ${s}`);
  }
  const rosol = fixture.pack.recipes.find((r) => r.id === 'fx_rosol');
  assert.equal(rosol.stepsPl[0], 'Obierz marchew (3 szt.) i opal cebulę (1 szt.) na maśle (20 g).');
  assert.equal(rosol.categoryId, 'soup');
  assert.equal(rosol.steps.length, 5);
  assert.equal(rosol.ingredients.find((i) => i.key === 'butter_serve').scaling, 'fixed');
});

test('shared fixture cases: errors and warnings', () => {
  for (const c of fixture.cases) {
    const errors = [];
    const warnings = [];
    const out = validateRecipeV2Full(c.recipe, c.recipe.id, errors, warnings, vocab);
    assert.ok(out, c.name);
    const errorText = errors.join('\n');
    if (c.jsErrors.length === 0) assert.deepEqual(errors, [], c.name);
    for (const e of c.jsErrors) assert.match(errorText, new RegExp(e), `${c.name}: expected an error about ${e}`);
    const warningText = warnings.join('\n');
    for (const w of c.jsWarnings || []) assert.match(warningText, new RegExp(w), `${c.name}: expected a warning about ${w}`);
  }
});

test('unknown vocabulary values are dropped from the pack output, not the recipe', () => {
  const c = fixture.cases.find((x) => x.recipe.id === 'case_unknown_vocab');
  const errors = [];
  const out = validateRecipeV2Full(c.recipe, 'r', errors, [], vocab);
  assert.deepEqual(errors, []);
  assert.equal(out.courseId, undefined);
  assert.deepEqual(out.tags, ['kids']);
  assert.equal(out.steps[0].action, '');
  assert.deepEqual(out.steps[0].tools, ['bowl']);
  assert.equal(out.steps[1].oven.mode, undefined);
  assert.equal(out.ingredients[0].section, undefined);
});

test('a tool named twice stays twice: the step needs a second pot', () => {
  const r = structuredClone(fixture.cases[0].recipe);
  r.steps[0].tools = ['pot', 'sieve', 'pot', 'pot', 'pot', 'cauldron'];
  const errors = [];
  const warnings = [];
  const out = validateRecipeV2Full(r, 'r', errors, warnings, vocab);
  assert.deepEqual(errors, []);
  assert.deepEqual(out.steps[0].tools, ['pot', 'sieve', 'pot', 'pot'], 'three of one kind at most');
  assert.match(warnings.join(), /cauldron/);
});

test('more than 40 steps is an error', () => {
  const r = structuredClone(fixture.cases[0].recipe);
  r.steps = Array.from({ length: 41 }, (_, i) => ({ id: `s${i}`, action: 'mix', textPl: 'Mieszaj.', textUk: 'Мішайте.' }));
  const errors = [];
  validateRecipeV2Full(r, 'r', errors, [], vocab);
  assert.match(errors.join('\n'), /at most 40 steps/);
});

test('total time: never shorter than the step timers, chilling for hours allowed', () => {
  const step = (id, minSec, background = false) => ({
    id, action: 'cool', textPl: 'Chłodź.', textUk: 'Охолоджуйте.',
    ...(minSec ? { timer: { minSec, maxSec: minSec } } : {}), ...(background ? { background: true } : {}),
  });
  // In order: 10 min, then a 60-min background step while 15 + 20 min run alongside.
  assert.equal(stepTimeLowerBound([step('a', 600), step('b', 3600, true), step('c', 900), step('d', 1200)]), 70);
  assert.equal(stepTimeLowerBound([step('a', 600), step('b', 0), step('c', 4 * 3600, true)]), 250);

  const r = structuredClone(fixture.cases[0].recipe);
  r.steps = [step('s1', 900), step('s2', 4 * 3600, true)];
  r.timeMinutes = 40;
  r.activeMinutes = 15;
  const errors = [];
  validateRecipeV2Full(r, 'r', errors, [], vocab);
  assert.match(errors.join('\n'), /timeMinutes 40 is shorter than its step timers \(at least 255\)/);

  r.timeMinutes = 270;
  const ok = [];
  validateRecipeV2Full(r, 'r', ok, [], vocab);
  assert.deepEqual(ok, []);

  // A user suggestion (v1 rules) keeps the 600-minute limit.
  const v1 = [];
  validateRecipeFields({ ...r, steps: undefined, timeMinutes: 900 }, 'r', v1);
  assert.match(v1.join('\n'), /timeMinutes 1-600/);
});

test('catalog: v2 recipe files get generated old fields in the bundle', () => {
  const rosol = { ...fixture.source.recipes[0], imageUrl: '' };
  delete rosol.emoji;
  const { recipes, errors } = buildCatalog({ 'fx_rosol.json': rosol }, [], () => true, vocab);
  assert.deepEqual(errors, []);
  assert.equal(recipes[0].categoryId, 'soup');
  assert.equal(recipes[0].stepsPl.length, 5);
  assert.deepEqual(recipes[0].steps, rosol.steps, 'structured steps pass through');
});

test('build-catalog --validate checks files without touching the asset', () => {
  const run = (...args) => spawnSync(process.execPath, [join(ROOT, 'tools', 'content', 'build-catalog.mjs'), '--validate', ...args], { encoding: 'utf8' });
  const all = run();
  assert.equal(all.status, 0, all.stdout + all.stderr);
  assert.match(all.stdout, /recipe file\(s\) checked: 0 error\(s\)/);
  const some = run('--only', 'rec_bigos,rec_borscht');
  assert.equal(some.status, 0, some.stdout + some.stderr);
  assert.match(some.stdout, /2 recipe file\(s\) checked/);
  const missing = run('--only', 'no_such_recipe');
  assert.equal(missing.status, 1);
  assert.match(missing.stdout, /no such recipe file/);
});

test('sandwiches take their old category from mealTimes', () => {
  assert.equal(categoryForCourse('sandwich', vocab, ['breakfast', 'second_breakfast']), 'breakfast');
  assert.equal(categoryForCourse('sandwich', vocab, ['lunch', 'dinner']), 'lunch');
  assert.equal(categoryForCourse('sandwich', vocab, ['dinner', 'snack']), 'snack');
  assert.equal(categoryForCourse('sandwich', vocab, ['dinner']), 'lunch');
  assert.equal(categoryForCourse('sandwich', vocab, []), 'breakfast');
  assert.equal(categoryForCourse('main', vocab, ['breakfast']), 'lunch');
});

test('Polish counted units agree with the number; Ukrainian abbreviations stay', () => {
  assert.equal(unitLabel('tbsp', 1, 'pl'), 'łyżka');
  assert.equal(unitLabel('tbsp', 1.5, 'pl'), 'łyżki');
  assert.equal(unitLabel('tbsp', 3, 'pl'), 'łyżki');
  assert.equal(unitLabel('tbsp', 5, 'pl'), 'łyżek');
  assert.equal(unitLabel('tbsp', 12, 'pl'), 'łyżek');
  assert.equal(unitLabel('tbsp', 22, 'pl'), 'łyżki');
  assert.equal(unitLabel('slice', 4, 'pl'), 'kromki');
  assert.equal(unitLabel('clove', 5, 'pl'), 'ząbków');
  assert.equal(unitLabel('clove', 2, 'uk'), 'зубч.');
  assert.equal(formatQuantity(2, 'tsp', 'pl'), '2 łyżeczki');
  assert.equal(formatQuantity(1500, 'ml', 'pl'), '1,5 l');
});

test('legacy text: odd durations read as minutes and seconds, no double brackets', () => {
  const recipe = {
    baseServings: 2,
    ingredients: [{ ingredientId: 'garlic', namePl: 'Czosnek', nameUk: 'Часник', quantity: 1, unitCode: 'clove' }],
  };
  const step = {
    id: 's1',
    action: 'saute',
    textPl: 'Podsmaż {i:garlic|czosnek}.',
    textUk: 'Обсмажте {i:garlic|часник}.',
    uses: [{ key: 'garlic' }],
    timer: { minSec: 390 },
  };
  assert.equal(legacyStepText(step, recipe, 'pl'), 'Podsmaż czosnek (1 ząbek) – 6 min 30 s.');
  assert.equal(legacyStepText(step, recipe, 'uk'), 'Обсмажте часник (1 зубч.) – 6 хв 30 с.');
  const plain = { ...step, textPl: 'Smaż.', textUk: 'Смажте.', uses: [], timer: { minSec: 90, maxSec: 120 } };
  assert.equal(legacyStepText(plain, recipe, 'pl'), 'Smaż (1 min 30 s – 2 min).');
});

test('a time in the text asks for a timer, except in a washing step', () => {
  const warningsFor = (action, textPl, textUk) => {
    const warnings = [];
    validateRecipeV2Full({ ...structuredClone(fixture.cases[0].recipe), steps: [{ id: 's1', action, textPl, textUk }] }, 'r', [], warnings, vocab);
    return warnings.filter((w) => w.includes('mentions a duration'));
  };
  assert.equal(warningsFor('boil', 'Gotuj 2 min.', 'Варіть 2 хвилини.').length, 1);
  assert.deepEqual(warningsFor('wash', 'Płucz na sitku 2 min.', 'Промивайте в ситі 2 хвилини.'), []);
});

test('tags that the steps contradict are reported', () => {
  const warningsFor = (tags, step) => {
    const warnings = [];
    validateRecipeV2Full({ ...structuredClone(fixture.cases[0].recipe), tags, steps: [step] }, 'r', [], warnings, vocab);
    return warnings.filter((w) => w.startsWith('r.tags:'));
  };
  const step = (action, extra) => ({ id: 's1', action, textPl: 'Przygotuj danie.', textUk: 'Приготуйте страву.', ...extra });
  assert.equal(warningsFor(['no_cook'], step('boil')).length, 1);
  assert.equal(warningsFor(['no_cook'], step('toast')).length, 0);
  assert.equal(warningsFor(['air_fryer'], step('bake', { tools: ['oven'] })).length, 1);
  assert.equal(warningsFor(['air_fryer'], step('bake', { tools: ['air_fryer'] })).length, 0);
});

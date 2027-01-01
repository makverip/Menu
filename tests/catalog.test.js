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
import { renderStepText } from '../lib/recipe-render.js';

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

const builtIn = () => JSON.parse(readFileSync(ASSET_FILE, 'utf8')).recipes;
const bothTexts = (r) => ({ pl: r.steps.map((s) => s.textPl).join(' '), uk: r.steps.map((s) => s.textUk).join(' ') });
const rendered = (r) => r.steps.flatMap((s) => [renderStepText(s.textPl, r, s, 'pl'), renderStepText(s.textUk, r, s, 'uk')]);

test('a new user starts with no favourite dish', () => {
  assert.deepEqual(builtIn().filter((r) => r.isFavorite).map((r) => r.id), []);
});

/** amount of each ingredient a step takes: [step, ingredient, quantity x part] */
const portions = (r) => r.steps.flatMap((step) => (step.uses || []).map((use) => {
  const ing = r.ingredients.find((i) => (i.key || i.ingredientId) === use.key);
  const part = use.part ?? 1;
  return ing && part && ing.scaling !== 'to_taste' ? [step, ing, ing.quantity * part] : null;
})).filter(Boolean);
const multipleOf = (n, unit) => Math.abs(n / unit - Math.round(n / unit)) * unit < 0.01;

test('a step takes whole eggs at the base servings', () => {
  const bad = builtIn().flatMap((r) => portions(r)
    .filter(([, ing, n]) => ing.ingredientId === 'eggs' && ing.unitCode === 'pcs' && !multipleOf(n, 1))
    .map(([step, , n]) => `${r.id} ${step.id}: ${n}`));
  assert.deepEqual(bad, []);
});

test('split amounts are round at the base servings', () => {
  // these once came out as 1,02 and 1,98 spoons, 197,6 g or 99 ml
  const split = {
    rec_as_kurczak_kung_pao: 'soy_sauce', rec_pl_fale_dunaju: 'butter flour', rec_pl_ciasto_z_truskawkami: 'sugar',
    rec_it_parmigiana: 'oil', rec_hc_mus_czekoladowy: 'cream_30',
  };
  const bad = [];
  for (const r of builtIn().filter((x) => split[x.id])) {
    const found = portions(r).filter(([, ing]) => split[r.id].split(' ').includes(ing.ingredientId));
    assert.ok(found.length >= 2, `${r.id}: nothing to check`);
    for (const [step, ing, n] of found) {
      if (!multipleOf(n, ['g', 'ml'].includes(ing.unitCode) ? 5 : 0.5)) bad.push(`${r.id} ${step.id} ${ing.ingredientId}: ${n}`);
    }
  }
  assert.deepEqual(bad, []);
});

test('kharcho is seasoned and its beef gets time to become tender', () => {
  const r = builtIn().find((x) => x.id === 'rec_ge_kharcho');
  for (const id of ['salt', 'black_pepper', 'coriander_seed', 'paprika_sweet']) {
    assert.ok(r.ingredients.some((i) => i.ingredientId === id), `no ${id}`);
    assert.ok(r.steps.some((s) => (s.uses || []).some((u) => u.key === id)), `${id} is never added`);
  }
  assert.ok(r.steps.some((s) => s.timer?.minSec >= 75 * 60), 'beef needs at least 75 minutes');
  assert.ok(r.timeMinutes >= 100);
});

test('a dish with raw or runny egg warns the people it can hurt', () => {
  const recipes = builtIn();
  for (const id of ['rec_uk_paska', 'rec_hc_jajko_w_chlebie', 'rec_carbonara']) {
    const t = bothTexts(recipes.find((r) => r.id === id));
    assert.match(t.pl, /ciąży/, id);
    assert.match(t.uk, /вагітн/, id);
  }
});

test('raw chicken marinates in the refrigerator', () => {
  const r = builtIn().find((x) => x.id === 'rec_uk_kurczak_z_ziemniakami_z_piekarnika');
  assert.match(r.steps[0].textPl, /lodówk/);
  assert.match(r.steps[0].textUk, /холодильник/);
});

test('a step never puts two brackets in a row or one inside another', () => {
  const named = ['rec_hc_brokuly_z_czosnkiem', 'rec_pl_fasolka_szparagowa', 'rec_it_gnocchi_ze_szpinakiem',
    'rec_it_makaron_z_krewetkami', 'rec_it_makaron_z_kurczakiem_i_szpinakiem', 'rec_it_makaron_z_lososiem',
    'rec_it_makaron_z_sosem_serowym', 'rec_it_spaghetti_aglio_olio', 'rec_it_tortellini_w_sosie'];
  const bad = builtIn().filter((r) => named.includes(r.id))
    .flatMap((r) => rendered(r).filter((t) => /\)\s*\(|\([^()]*\(/.test(t)).map((t) => `${r.id}: ${t}`));
  assert.deepEqual(bad, []);
});

test('everyday recipes: amounts follow the servings and raw meat is not rinsed', () => {
  const source = readFileSync(join(ROOT, 'android', 'app', 'src', 'main', 'kotlin', 'pl', 'spizarnia', 'app', 'data', 'EverydayHomeRecipes.kt'), 'utf8');
  // step texts are the lines that are one quoted sentence
  const steps = source.split(/\r?\n/).map((l) => l.trim()).filter((l) => /^".*[.!]",?$/.test(l));
  assert.ok(steps.length > 400, `only ${steps.length} step lines found`);
  // an amount typed as text stays the same for 2 and for 8 servings; {q:300 ml} is scaled
  const typed = steps.filter((l) => /\d ?(ml|мл|g|г|l|л)(?![\p{L}}])/u.test(l.replace(/\{q:[^}]*\}/g, '')));
  assert.deepEqual(typed, []);
  // water splashes the bacteria of raw meat over the kitchen: it is only patted dry
  const rinsed = /(?:(?<!\p{L})(?:umyj|myj|opłucz|przepłucz|wypłucz|płucz) |(?<!\p{L})(?:по|про|об|ви)?мийте )[^.,]*(?<!\p{L})(?:kurcz|skrzyd|udk|pałk|wątr|mięs|schab|żeber|karków|wieprz|wołow|ryb|куряч|курк|крил|гоміл|стегн|печінк|м'яс|свин|ялович|ребер|фарш|риб)/iu;
  assert.match('Промийте курячу печінку, зріжте плівки.', rinsed);
  assert.match('Umyj pierś z kurczaka, osusz ją.', rinsed);
  assert.doesNotMatch('Помийте помідори і наріжте кубиками приблизно по 2 см.', rinsed);
  assert.deepEqual(steps.filter((l) => rinsed.test(l)), []);
});

const WASHES = /(?<!\p{L})(?:umyj|obmyj|wymyj|opłucz|przepłucz|wypłucz|spłucz|płucz|(?:по|про|об|ви)?мийте|(?:о|с|про)?полосніть)(?!\p{L})/giu;
const firstProduct = (t) => /\{i:(\w+)/.exec(t)?.[1];
/** What a text washes: the product named after the verb or, when its sentence names none there, the last one before it. */
const washed = (text) => text.split(/(?<=[.!?])\s+/).flatMap((sentence) => [...sentence.matchAll(WASHES)].map((m) => {
  const after = sentence.slice(m.index);
  return firstProduct(after.split(/[,;]/)[0]) ?? firstProduct(after)
    ?? [...sentence.slice(0, m.index).matchAll(/\{i:(\w+)/g)].at(-1)?.[1];
}));

test('built-in recipes do not wash raw meat', () => {
  assert.deepEqual(washed('Oczyść {i:chicken_liver|wątróbkę} z błonek, opłucz i osusz.'), ['chicken_liver']);
  assert.deepEqual(washed('Покладіть {i:pork_ribs|ребра} в миску. Помийте й наріжте {i:potatoes|картоплю}.'), ['potatoes']);
  const kotlin = ['SeedCatalog.kt', 'ExtendedCatalogFood.kt']
    .map((f) => readFileSync(join(ROOT, 'android', 'app', 'src', 'main', 'kotlin', 'pl', 'spizarnia', 'app', 'data', f), 'utf8')).join('\n');
  const meat = new Set([...kotlin.matchAll(/CanonicalIngredient\(\s*"(\w+)"[\s\S]*?AisleCategory\.(\w+)/g)]
    .filter((m) => m[2] === 'MEAT_FISH').map((m) => m[1]));
  assert.ok(['whole_chicken', 'chicken_liver', 'pork_ribs'].every((id) => meat.has(id)), `only ${meat.size} meats found`);
  // Tripe has to be rinsed. Fish is not checked: some recipes still rinse it.
  const isLeftOut = (id) => id === 'beef_tripe' || /fish|mackerel|pollock|shrimp|squid/.test(id);
  const bad = builtIn().flatMap((r) => r.steps.flatMap((s) => [s.textPl, s.textUk].flatMap(washed)
    .map((key) => r.ingredients.find((i) => (i.key || i.ingredientId) === key)?.ingredientId)
    .filter((id) => meat.has(id) && !isLeftOut(id)).map((id) => `${r.id} ${s.id}: ${id}`)));
  assert.deepEqual(bad, []);
});

test('washing has no timer, even when the step names a time', () => {
  const timed = builtIn().flatMap((r) => r.steps
    .filter((s) => s.timer && /płuk|myci|промив|митт/iu.test(`${s.timer.labelPl} ${s.timer.labelUk}`)).map((s) => `${r.id} ${s.id}`));
  assert.deepEqual(timed, []);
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

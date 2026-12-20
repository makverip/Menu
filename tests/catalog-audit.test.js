import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { fold, nameSimilarity, parseCsv, parseDishList } from '../tools/content/catalog-audit.mjs';

const here = path.dirname(fileURLToPath(import.meta.url));
const SCRIPT = path.resolve(here, '../tools/content/catalog-audit.mjs');
const FIX = path.resolve(here, 'fixtures/catalog-audit');

const fixtureArgs = [
  '--catalog', path.join(FIX, 'catalog'),
  '--pack', path.join(FIX, 'recipes.json'),
  '--dish-list', path.join(FIX, 'dish-list.csv'),
  '--assets', path.join(FIX, 'assets/recipes'),
  '--kotlin', path.join(FIX, 'kotlin'),
];
const run = (args) => execFileSync(process.execPath, [SCRIPT, ...args], { encoding: 'utf8' });

test('report on the fixture catalog has the expected totals and findings', () => {
  const md = run(fixtureArgs);
  assert.match(md, /^# Catalog audit/);
  assert.match(md, /\| Built-in recipes \(content\/catalog\) \| 3 \|/); // _index.json is skipped
  assert.match(md, /\| Pack recipes \(content\/recipes\.json\) \| 2 \|/);
  assert.match(md, /override a built-in id \| 1 \|/);
  assert.match(md, /\| Effective recipes .* \| 4 \|/);
  assert.match(md, /Pack overrides built-in ids: rec_a/);

  // 1. coverage: Rosół and Kotlety are missing, Jajecznica / Zupa pomidorowa / Sernik are covered
  assert.match(md, /\| core \| 3 \| 2 \| 1 \| 67% \|/);
  assert.match(md, /\| 97 \| core \| Rosół z kurczaka /);
  assert.match(md, /\| 88 \| common \| Kotlety mielone /); // its recipe_id names no recipe, so it stays missing
  assert.match(md, /\| common \| 3 \| 2 \| 1 \| 67% \|/); // "Chleb z żółtym serem" is covered by its recipe_id alone
  assert.doesNotMatch(md, /Chleb z żółtym serem/);
  assert.doesNotMatch(md, /\| Sernik \|/);
  assert.doesNotMatch(md, /Pierogi ruskie/); // niche tier is not listed as missing

  // 1b. where the list can fill the gaps: recipes now, wave 1 target, deficit, uncovered core / common
  assert.match(md, /Where the list can fill the gaps/);
  assert.match(md, /\| courseId \| Recipes now \| Wave 1 target \| Deficit \| Uncovered core \| Uncovered common \|/);
  assert.match(md, /\| soup \| 1 \| 35 \| 34 \| 1 \| 0 \|/); // Rosół is the uncovered core dish
  assert.match(md, /\| main \| 0 \| 105 \| 105 \| 0 \| 1 \|/); // Kotlety mielone is the uncovered common dish
  assert.match(md, /\| baking \| 1 \| 15 \| 14 \| 0 \| 0 \|/); // Sernik is covered
  assert.match(md, /\| \*\*total\*\* \| 4 \| 300 \| 296 \| 1 \| 1 \|/);

  // 2. matrix: derived courses and the v2 course
  assert.match(md, /2 of 4 recipes have no courseId/);
  assert.match(md, /\| baking \| \. \| 1 \|/);
  assert.match(md, /\| sandwich \|.* \| 1 \| \. \| 25 \| -24 \|/);

  // 3. meal times exist (rec_c), goals
  assert.match(md, /courseId x mealTimes/);
  assert.match(md, /Recipes <= 20 min \| 2 \(50%\)/);

  // 4. placeholder
  assert.match(md, /## 4\. Pantry readiness \(READY\/ALMOST per meal\)/);
  assert.match(md, /Kotlin unit test/);

  // 5. data quality
  assert.match(md, /- rec_b: PL 1 vs UK 2/);
  assert.match(md, /- rec_b: 1 step\(s\)/);
  assert.match(md, /- rec_b: Marchew, Przyprawa tajemnicza/);
  assert.match(md, /- rec_b: recipes\/rec_b_missing\.webp not found/);
  assert.match(md, /- rec_c: recipes\/rec_c\.webp has no CREDITS\.json entry/);
  assert.match(md, /- rec_a \(pack\): no structured steps; text mentions a duration/);
  // rec_c times its baking step; only the overnight chill ("przez noc", no digits) has no timer
  assert.match(md, /- rec_c: 1 of 4 structured step\(s\) mention a duration without a timer/);
  assert.match(md, /- rec_c: s4 cool/);
  assert.match(md, /Structured steps with a timer: 1 of 4\./);

  // 6. ingredient gaps
  assert.match(md, /Canonical ids extracted from SeedCatalog\.kt \(7\)/);
  assert.match(md, /\| mystery_spice \| Przyprawa tajemnicza \| 1 \| rec_b \|/);
  assert.match(md, /\| tomato_passata \|/);
  assert.doesNotMatch(md, /\| eggs \| Jajka/);
  assert.doesNotMatch(md, /extraction looks unreliable/);
});

test('--out writes the report to a file', () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'catalog-audit-'));
  try {
    const out = path.join(dir, 'sub', 'report.md');
    const stdout = run([...fixtureArgs, '--out', out]);
    assert.equal(stdout, '');
    assert.match(fs.readFileSync(out, 'utf8'), /^# Catalog audit/);
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
});

test('missing inputs produce notes instead of failures', () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'catalog-audit-'));
  try {
    const md = run([
      '--catalog', path.join(dir, 'none'), '--pack', path.join(dir, 'none.json'),
      '--dish-list', path.join(dir, 'none.csv'), '--assets', path.join(dir, 'a'), '--kotlin', path.join(dir, 'k'),
    ]);
    assert.match(md, /Skipped: research list not found/);
    assert.match(md, /no mealTimes yet/);
    assert.match(md, /extraction looks unreliable/);
    assert.match(md, /Effective recipes .* \| 0 \|/);
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
});

test('fold strips Polish and Ukrainian diacritics', () => {
  assert.equal(fold('Rosół Żółć'), 'rosol zolc');
  assert.equal(fold('Йогурт'), 'иогурт');
});

test('nameSimilarity: containment, stems, and generic one-word dishes', () => {
  assert.equal(nameSimilarity('Sernik', 'Sernik krakowski') >= 0.6, true);
  assert.equal(nameSimilarity('Kotlety mielone', 'Kotlet mielony') >= 0.6, true);
  assert.equal(nameSimilarity('Zupa', 'Zupa pomidorowa') < 0.6, true);
  assert.equal(nameSimilarity('Rosół', 'Zupa pomidorowa'), 0);
});

test('parseCsv handles quotes, embedded commas, BOM and semicolons', () => {
  assert.deepEqual(parseCsv('\uFEFFa,b\r\n"x, y","he said ""hi"""\r\n'), [['a', 'b'], ['x, y', 'he said "hi"']]);
  assert.deepEqual(parseCsv('a;b\n1;2\n'), [['a', 'b'], ['1', '2']]);
  const { dishes } = parseDishList('Name PL,Name UK,Synonyms,Score,Tier\nRosół,Бульйон,"rosol; zupa rosołowa","97,5",core\n');
  assert.equal(dishes.length, 1);
  assert.deepEqual(dishes[0].synonyms, ['rosol', 'zupa rosołowa']);
  assert.equal(dishes[0].score, 97.5);
  assert.equal(dishes[0].tier, 'core');
});

/**
 * Recipe rules shared by the signed content pack (tools/content/pack-lib.mjs) and the server,
 * which checks recipes users offer for everyone (api/suggestions.js) and the moderator's edit
 * before a pull request (api/admin.js). Lives in lib/ so the Vercel functions can import it.
 */
import { DURATION_RX, parseStepText, tokenProblems, tokenSignature, withGeneratedFields } from './recipe-render.js';

export const UNITS = new Set(['g', 'kg', 'ml', 'l', 'pcs', 'tbsp', 'tsp', 'pack']);
/** Recipes may also count slices of bread and cloves of garlic; barcodes may not. */
export const RECIPE_UNITS = new Set([...UNITS, 'slice', 'clove']);
export const CATEGORIES = new Set(['breakfast', 'soup', 'lunch', 'snack']);
export const CUISINES = new Set(['ukrainian', 'polish', 'italian', 'asian', 'mexican', 'mediterranean', 'georgian', 'home_classic']);
export const AISLES = new Set(['veg_fruit', 'meat_fish', 'dairy_eggs', 'grains_bakery', 'pantry_spices', 'drinks']);
export const ID_RX = /^[a-z0-9_]{3,60}$/;

export function text(v, min, max, where, errors) {
  const s = typeof v === 'string' ? v.trim() : '';
  if (s.length < min || s.length > max) errors.push(`${where}: expected text of ${min}-${max} characters`);
  return s;
}

export function steps(v, where, errors, max = 30) {
  if (!Array.isArray(v) || v.length < 1 || v.length > max) {
    errors.push(`${where}: expected 1-${max} steps`);
    return [];
  }
  return v.map((s, i) => text(s, 2, 600, `${where}[${i}]`, errors));
}

/**
 * Checks every field of a pack recipe except its photo and returns the clean copy
 * (with empty photo / photoCredit). Problems are pushed to `errors`.
 */
export function validateRecipeFields(r, where, errors, maxSteps = 30, maxMinutes = 600) {
  if (!r || typeof r !== 'object') {
    errors.push(`${where}: not an object`);
    return null;
  }
  if (!ID_RX.test(String(r.id || ''))) errors.push(`${where}: id must match ${ID_RX}`);
  if (!CATEGORIES.has(r.categoryId)) errors.push(`${where}: categoryId must be one of ${[...CATEGORIES].join(', ')}`);
  const timeMinutes = Number(r.timeMinutes);
  const baseServings = Number(r.baseServings);
  if (!Number.isInteger(timeMinutes) || timeMinutes < 1 || timeMinutes > maxMinutes) errors.push(`${where}: timeMinutes 1-${maxMinutes}`);
  if (!Number.isInteger(baseServings) || baseServings < 1 || baseServings > 20) errors.push(`${where}: baseServings 1-20`);
  if (!Array.isArray(r.ingredients) || r.ingredients.length < 1 || r.ingredients.length > 40) errors.push(`${where}: 1-40 ingredients`);
  const ingredients = (Array.isArray(r.ingredients) ? r.ingredients : []).map((ing, j) => {
    const w = `${where}.ingredients[${j}]`;
    if (!ID_RX.test(String(ing?.ingredientId || ''))) errors.push(`${w}: ingredientId`);
    const quantity = Number(ing?.quantity);
    if (!(quantity > 0 && quantity < 100000)) errors.push(`${w}: quantity`);
    if (!RECIPE_UNITS.has(ing?.unitCode)) errors.push(`${w}: unitCode must be one of ${[...RECIPE_UNITS].join(', ')}`);
    return {
      ingredientId: String(ing?.ingredientId || ''),
      namePl: text(ing?.namePl, 1, 80, `${w}.namePl`, errors),
      nameUk: text(ing?.nameUk, 1, 80, `${w}.nameUk`, errors),
      quantity,
      unitCode: ing?.unitCode,
    };
  });
  const cuisineId = r.cuisineId ? String(r.cuisineId) : 'home_classic';
  if (!CUISINES.has(cuisineId)) errors.push(`${where}: cuisineId must be one of ${[...CUISINES].join(', ')}`);
  return {
    id: r.id,
    titlePl: text(r.titlePl, 2, 120, `${where}.titlePl`, errors),
    titleUk: text(r.titleUk, 2, 120, `${where}.titleUk`, errors),
    categoryId: r.categoryId,
    cuisineId,
    timeMinutes,
    baseServings,
    emoji: typeof r.emoji === 'string' ? r.emoji.slice(0, 8) : '',
    ingredients,
    stepsPl: steps(r.stepsPl, `${where}.stepsPl`, errors, maxSteps),
    stepsUk: steps(r.stepsUk, `${where}.stepsUk`, errors, maxSteps),
    photo: '',
    photoCredit: '',
  };
}

/** Every user-visible string of a recipe, for the link / contact / abuse filter. */
export function recipeTexts(r) {
  return [
    r.titlePl,
    r.titleUk,
    ...(r.ingredients || []).flatMap((i) => [i.namePl, i.nameUk]),
    ...(r.stepsPl || []),
    ...(r.stepsUk || []),
  ].filter(Boolean);
}

// ---------------------------------------------------------------------------------------------
// Recipe v2 (structured steps and taxonomy). See content/README.md and content/schema/vocab.json.
//
// The vocabulary is passed in (tools/content/vocab.mjs reads content/schema/vocab.json): lib/ is
// deployed to Vercel, content/ is not.
//
// Errors are problems an author must fix (the pack / catalog build fails). Warnings are reported
// but do not fail the build. As in the app's parser, an unknown vocabulary value in a new field is
// dropped (with a warning) instead of the recipe, so a newer vocabulary never breaks older readers.
// ---------------------------------------------------------------------------------------------

export const MAX_STEPS_V2 = 40;
/**
 * Longest total time of a catalog recipe: 48 h. `timeMinutes` is the whole time from the first step to the
 * plate, chilling, rising and steeping included (`activeMinutes` is the hands-on part), so a jelly that sets
 * for 4 h or cucumbers that stand a day stay honest. Soaking or thawing done before the first step lives in
 * `prepAhead` and is not counted. Suggestions from users keep the old 600-minute limit.
 */
export const MAX_TOTAL_MINUTES_V2 = 2880;

/**
 * The shortest the steps can take, in minutes: steps run in order, each timer at its `minSec`, and a
 * background step lets the next steps start while its timer runs. `after` only says what may be done
 * meanwhile, so it never makes the path longer. A recipe's `timeMinutes` must not be shorter.
 */
export function stepTimeLowerBound(steps) {
  let cursor = 0;
  let finish = 0;
  for (const s of Array.isArray(steps) ? steps : []) {
    const min = Number(s?.timer?.minSec);
    const end = cursor + (Number.isFinite(min) && min > 0 ? min / 60 : 0);
    if (s?.background !== true) cursor = end;
    finish = Math.max(finish, end);
  }
  return Math.ceil(finish);
}
export const TIMER_MIN_SEC = 5;
export const TIMER_MAX_SEC = 24 * 60 * 60;
export const OVEN_MIN_C = 50;
export const OVEN_MAX_C = 300;
export const PART_TOLERANCE = 0.05;
/**
 * A step shows the amount `quantity × part`, so a part below 1 has to be a real portion that the text
 * names ("half", "the rest", "a spoon of it"). A step that only handles a product measured in another
 * step lists it with `part: 0`: a mention, shown without an amount.
 */
const PORTION_PL = /poł(ow|ów|ówk)|\bpół|resz[tc]|częś|pozosta|większ|troch|odrobin|łyż|szczypt|garś|kilk|drug|pierwsz|trzec|czwart|porcj|warstw|nieco|krop|ostatni|[½⅓¼¾]|\d\/\d/i;
const PORTION_UK = /полов|(^|[^\p{L}])пів|решт|частин|залиш|більш|трохи|дрібк|щіпк|ложк|ложц|кільк|жмен|друг|перш|трет|чверт|порці|шар|крапл|останн|[½⅓¼¾]|\d\/\d/iu;
const KEY_RX = /^[a-z0-9_]{1,60}$/;
const STEP_ID_RX = /^[a-z0-9_]{1,20}$/;

export function hasStructuredSteps(r) {
  return Array.isArray(r?.steps) && r.steps.length > 0;
}

/** Sets for quick lookups, built once per vocabulary object. */
const vocabSets = new WeakMap();
export function vocabularySets(vocab) {
  let sets = vocabSets.get(vocab);
  if (!sets) {
    const set = (k) => new Set(Array.isArray(vocab?.[k]) ? vocab[k] : []);
    sets = {
      courses: new Set((vocab?.courses || []).map((c) => c.id)),
      mealTimes: set('mealTimes'),
      tags: set('tags'),
      actions: set('actions'),
      tools: set('tools'),
      heat: set('heat'),
      ovenModes: set('ovenModes'),
      scaling: set('scaling'),
      yieldModes: set('yieldModes'),
      sections: set('sections'),
    };
    vocabSets.set(vocab, sets);
  }
  return sets;
}

function int(v) {
  const n = Number(v);
  return Number.isInteger(n) ? n : NaN;
}

function optText(v, max, where, errors) {
  if (v === undefined || v === null || v === '') return '';
  if (typeof v !== 'string') {
    errors.push(`${where}: expected text`);
    return '';
  }
  const s = v.trim();
  if (s.length > max) errors.push(`${where}: at most ${max} characters`);
  return s;
}

/** Keeps the known values of a vocabulary list, warning about the rest. */
function vocabList(v, set, where, warnings) {
  if (v === undefined) return [];
  if (!Array.isArray(v)) {
    warnings.push(`${where}: expected a list, ignored`);
    return [];
  }
  const out = [];
  for (const x of v) {
    if (!set.has(x)) warnings.push(`${where}: unknown value "${x}" dropped`);
    else if (!out.includes(x)) out.push(x);
  }
  return out;
}

/** Most of one vessel a step can need: two pots on the stove at once is the real case. */
const TOOL_COPIES = 3;

/** Like [vocabList], but a tool may repeat: `["pot", "pot"]` means the step needs a second pot. */
function toolList(v, set, where, warnings) {
  const known = vocabList(v, set, where, warnings);
  if (!known.length) return known;
  const seen = {};
  return v.filter((x) => known.includes(x) && (seen[x] = (seen[x] || 0) + 1) <= TOOL_COPIES);
}

function vocabValue(v, set, where, warnings, fallback = '') {
  if (v === undefined || v === null || v === '') return fallback;
  if (!set.has(v)) {
    warnings.push(`${where}: unknown value "${v}" dropped`);
    return fallback;
  }
  return v;
}

/** Ingredient v2 fields (key, section, optional, scaling, notes); only non-defaults are returned. */
function ingredientV2(ing, where, errors, warnings, sets) {
  const out = {};
  if (ing?.key !== undefined && ing.key !== '') {
    if (!KEY_RX.test(String(ing.key))) errors.push(`${where}.key must match ${KEY_RX}`);
    else out.key = ing.key;
  }
  const section = vocabValue(ing?.section, sets.sections, `${where}.section`, warnings);
  if (section) out.section = section;
  if (ing?.optional !== undefined && typeof ing.optional !== 'boolean') errors.push(`${where}.optional must be true/false`);
  if (ing?.optional === true) out.optional = true;
  const scaling = vocabValue(ing?.scaling, sets.scaling, `${where}.scaling`, warnings, 'linear');
  if (scaling !== 'linear') out.scaling = scaling;
  const notePl = optText(ing?.notePl, 120, `${where}.notePl`, errors);
  const noteUk = optText(ing?.noteUk, 120, `${where}.noteUk`, errors);
  if (notePl) out.notePl = notePl;
  if (noteUk) out.noteUk = noteUk;
  return out;
}

function timerV2(t, where, errors) {
  if (t === undefined || t === null) return null;
  if (typeof t !== 'object') {
    errors.push(`${where}: expected { minSec, maxSec }`);
    return null;
  }
  const minSec = int(t.minSec);
  const maxSec = t.maxSec === undefined ? minSec : int(t.maxSec);
  if (!(minSec >= TIMER_MIN_SEC && minSec <= TIMER_MAX_SEC)) errors.push(`${where}.minSec must be ${TIMER_MIN_SEC}-${TIMER_MAX_SEC} s`);
  if (!(maxSec >= minSec && maxSec <= TIMER_MAX_SEC)) errors.push(`${where}.maxSec must be minSec-${TIMER_MAX_SEC} s`);
  const out = { minSec };
  if (maxSec !== minSec) out.maxSec = maxSec;
  const labelPl = optText(t.labelPl, 40, `${where}.labelPl`, errors);
  const labelUk = optText(t.labelUk, 40, `${where}.labelUk`, errors);
  if (labelPl) out.labelPl = labelPl;
  if (labelUk) out.labelUk = labelUk;
  return out;
}

function ovenV2(o, where, errors, warnings, sets) {
  if (o === undefined || o === null) return null;
  if (typeof o !== 'object') {
    errors.push(`${where}: expected { celsius, mode, preheat }`);
    return null;
  }
  const celsius = int(o.celsius);
  if (!(celsius >= OVEN_MIN_C && celsius <= OVEN_MAX_C)) errors.push(`${where}.celsius must be ${OVEN_MIN_C}-${OVEN_MAX_C}`);
  const out = { celsius };
  const mode = vocabValue(o.mode, sets.ovenModes, `${where}.mode`, warnings, 'top_bottom');
  if (mode !== 'top_bottom') out.mode = mode;
  if (o.preheat !== undefined && typeof o.preheat !== 'boolean') errors.push(`${where}.preheat must be true/false`);
  if (o.preheat === false) out.preheat = false;
  return out;
}

/**
 * Validates the v2 fields of a recipe. Returns { fields, ingredients }: the clean recipe-level v2
 * fields (only those set) and, per ingredient index, its clean v2 fields.
 * `r` must already carry the generated old fields (see withGeneratedFields).
 */
export function validateRecipeV2(r, where, errors, warnings, vocab) {
  const sets = vocabularySets(vocab);
  const fields = {};
  if (!r || typeof r !== 'object') return { fields, ingredients: [] };

  if (r.schema !== undefined) {
    const schema = int(r.schema);
    if (!(schema >= 1 && schema <= 99)) errors.push(`${where}.schema must be a positive integer`);
    else fields.schema = schema;
  }
  if (r.courseId !== undefined && r.courseId !== '') {
    const courseId = vocabValue(r.courseId, sets.courses, `${where}.courseId`, warnings);
    if (courseId) fields.courseId = courseId;
  }
  const mealTimes = vocabList(r.mealTimes, sets.mealTimes, `${where}.mealTimes`, warnings);
  if (mealTimes.length) fields.mealTimes = mealTimes;
  const tags = vocabList(r.tags, sets.tags, `${where}.tags`, warnings);
  if (tags.length) fields.tags = tags;
  if (r.difficulty !== undefined && r.difficulty !== 0) {
    const d = int(r.difficulty);
    if (!(d >= 1 && d <= 3)) errors.push(`${where}.difficulty must be 1-3`);
    else fields.difficulty = d;
  }
  if (r.activeMinutes !== undefined && r.activeMinutes !== 0) {
    const a = int(r.activeMinutes);
    if (!(a >= 1 && a <= 600)) errors.push(`${where}.activeMinutes must be 1-600`);
    else {
      fields.activeMinutes = a;
      if (a > Number(r.timeMinutes)) warnings.push(`${where}.activeMinutes is more than timeMinutes`);
    }
  }
  if (r.prepAhead !== undefined) {
    if (!Array.isArray(r.prepAhead) || r.prepAhead.length > 10) errors.push(`${where}.prepAhead: expected up to 10 entries`);
    const list = (Array.isArray(r.prepAhead) ? r.prepAhead : []).map((p, i) => {
      const w = `${where}.prepAhead[${i}]`;
      const minutesBefore = int(p?.minutesBefore);
      if (!(minutesBefore >= 1 && minutesBefore <= 10080)) errors.push(`${w}.minutesBefore must be 1-10080`);
      return {
        textPl: text(p?.textPl, 2, 200, `${w}.textPl`, errors),
        textUk: text(p?.textUk, 2, 200, `${w}.textUk`, errors),
        minutesBefore,
      };
    });
    if (list.length) fields.prepAhead = list;
  }
  const yieldMode = vocabValue(r.yieldMode, sets.yieldModes, `${where}.yieldMode`, warnings, 'portions');
  if (yieldMode !== 'portions') fields.yieldMode = yieldMode;
  if (r.yieldCount !== undefined && r.yieldCount !== 0) {
    const y = int(r.yieldCount);
    if (!(y >= 1 && y <= 1000)) errors.push(`${where}.yieldCount must be 1-1000`);
    else fields.yieldCount = y;
  }
  if (r.seasonMonths !== undefined) {
    if (!Array.isArray(r.seasonMonths)) errors.push(`${where}.seasonMonths must be a list of months 1-12`);
    const months = [];
    for (const m of Array.isArray(r.seasonMonths) ? r.seasonMonths : []) {
      const n = int(m);
      if (!(n >= 1 && n <= 12)) errors.push(`${where}.seasonMonths: ${m} is not a month 1-12`);
      else if (!months.includes(n)) months.push(n);
    }
    if (months.length) fields.seasonMonths = months.sort((a, b) => a - b);
  }
  if (r.popularity !== undefined && r.popularity !== 0) {
    const p = int(r.popularity);
    if (!(p >= 0 && p <= 100)) errors.push(`${where}.popularity must be 0-100`);
    else fields.popularity = p;
  }

  const ings = Array.isArray(r.ingredients) ? r.ingredients : [];
  const ingredients = ings.map((ing, j) => ingredientV2(ing, `${where}.ingredients[${j}]`, errors, warnings, sets));
  const byKey = new Map();
  ings.forEach((ing, j) => {
    const key = ingredients[j].key || String(ing?.ingredientId ?? '');
    if (byKey.has(key)) errors.push(`${where}.ingredients[${j}]: key "${key}" is used twice (give one a distinct "key")`);
    else byKey.set(key, { ing, v2: ingredients[j] });
  });

  if (r.steps !== undefined) {
    const steps = validateStepsV2(r.steps, byKey, `${where}.steps`, errors, warnings, sets);
    if (steps.length) {
      fields.steps = steps;
      if (fields.schema === undefined) fields.schema = 2;
    }
  }
  return { fields, ingredients };
}

/** The sentence of a step text that names {i:key}, or the whole text when no token does. */
function sentenceWith(t, key) {
  const token = new RegExp(`\\{i:${key}[|}]`);
  return t.split(/(?<=[.!?;])\s+/).find((s) => token.test(s)) ?? t;
}

function validateStepsV2(v, byKey, where, errors, warnings, sets) {
  if (!Array.isArray(v)) {
    errors.push(`${where}: expected a list`);
    return [];
  }
  if (v.length === 0) return [];
  if (v.length > MAX_STEPS_V2) errors.push(`${where}: at most ${MAX_STEPS_V2} steps`);
  const ids = new Set();
  const partSum = new Map();
  const out = v.map((s, i) => {
    const w = `${where}[${i}]${s?.id ? ` (${s.id})` : ''}`;
    if (!s || typeof s !== 'object') {
      errors.push(`${w}: not an object`);
      return null;
    }
    const id = String(s.id ?? '');
    if (!STEP_ID_RX.test(id)) errors.push(`${w}.id must match ${STEP_ID_RX}`);
    else if (ids.has(id)) errors.push(`${w}.id "${id}" is used twice`);
    const step = { id };
    const action = vocabValue(s.action, sets.actions, `${w}.action`, warnings);
    if (!s.action) warnings.push(`${w}: no action`);
    step.action = action;
    step.textPl = text(s.textPl, 2, 600, `${w}.textPl`, errors);
    step.textUk = text(s.textUk, 2, 600, `${w}.textUk`, errors);

    for (const [lang, t] of [['textPl', step.textPl], ['textUk', step.textUk]]) {
      for (const p of tokenProblems(t)) errors.push(`${w}.${lang}: ${p}`);
      for (const seg of parseStepText(t)) {
        if (seg.type === 'ingredient' && !byKey.has(seg.key)) errors.push(`${w}.${lang}: {i:${seg.key}} is not an ingredient key of this recipe`);
        if (seg.type === 'quantity' && !RECIPE_UNITS.has(seg.unit)) errors.push(`${w}.${lang}: {q:…} unit "${seg.unit}" must be one of ${[...RECIPE_UNITS].join(', ')}`);
      }
    }
    if (tokenSignature(step.textPl).join() !== tokenSignature(step.textUk).join()) {
      errors.push(`${w}: textPl and textUk must use the same {i:…} and {q:…} tokens`);
    }

    if (s.uses !== undefined) {
      if (!Array.isArray(s.uses)) errors.push(`${w}.uses: expected a list`);
      const uses = [];
      for (const [k, u] of (Array.isArray(s.uses) ? s.uses : []).entries()) {
        const key = String(u?.key ?? '');
        const part = u?.part === undefined ? 1 : Number(u.part);
        if (!byKey.has(key)) errors.push(`${w}.uses[${k}]: "${key}" is not an ingredient key of this recipe`);
        if (!(part >= 0 && part <= 1)) errors.push(`${w}.uses[${k}].part must be 0 (a mention) to 1`);
        if (uses.some((x) => x.key === key)) errors.push(`${w}.uses[${k}]: "${key}" listed twice`);
        uses.push(part === 1 ? { key } : { key, part });
        partSum.set(key, (partSum.get(key) || 0) + (part > 0 ? part : 0));
      }
      if (uses.length) step.uses = uses;
    }
    for (const u of step.uses || []) {
      const used = byKey.get(u.key);
      if (!(u.part > 0 && u.part < 1) || !used || used.v2.scaling === 'to_taste') continue;
      for (const [lang, t, rx] of [['textPl', step.textPl, PORTION_PL], ['textUk', step.textUk, PORTION_UK]]) {
        if (!rx.test(sentenceWith(t, u.key))) {
          warnings.push(`${w}.${lang}: shows only part of "${u.key}" but does not say which (use part 0 for a mention)`);
        }
      }
    }
    const usedKeys = new Set((step.uses || []).map((u) => u.key));
    for (const seg of parseStepText(step.textPl)) {
      if (seg.type === 'ingredient' && byKey.has(seg.key) && !usedKeys.has(seg.key)) {
        warnings.push(`${w}: {i:${seg.key}} is in the text but not in this step's uses`);
      }
    }

    const timer = timerV2(s.timer, `${w}.timer`, errors);
    if (timer) step.timer = timer;
    const heat = vocabValue(s.heat, sets.heat, `${w}.heat`, warnings);
    if (heat) step.heat = heat;
    const oven = ovenV2(s.oven, `${w}.oven`, errors, warnings, sets);
    if (oven) step.oven = oven;
    const tools = toolList(s.tools, sets.tools, `${w}.tools`, warnings);
    if (tools.length) step.tools = tools;
    if (s.background !== undefined && typeof s.background !== 'boolean') errors.push(`${w}.background must be true/false`);
    if (s.background === true) step.background = true;
    if (s.after !== undefined) {
      const after = Array.isArray(s.after) ? s.after.map(String) : [];
      if (!Array.isArray(s.after)) errors.push(`${w}.after: expected a list of earlier step ids`);
      for (const a of after) if (!ids.has(a)) errors.push(`${w}.after: "${a}" is not an earlier step`);
      if (after.length) step.after = after;
    }
    for (const k of ['sectionPl', 'sectionUk']) {
      const t = optText(s[k], 40, `${w}.${k}`, errors);
      if (t) step[k] = t;
    }
    for (const k of ['cuePl', 'cueUk']) {
      const t = optText(s[k], 200, `${w}.${k}`, errors);
      if (t) step[k] = t;
    }
    if (s.photo) warnings.push(`${w}.photo: step photos are not supported yet, dropped`);
    // Nobody rinses rice by the clock: the minute a washing step names is only a guide.
    if (!timer && action !== 'wash' && (DURATION_RX.test(step.textPl) || DURATION_RX.test(step.textUk))) {
      warnings.push(`${w}: the text mentions a duration but the step has no timer`);
    }
    if (STEP_ID_RX.test(id)) ids.add(id);
    return step;
  });

  for (const [key, { ing, v2 }] of byKey) {
    if (v2.optional) continue;
    const sum = partSum.get(key) || 0;
    if (sum === 0) warnings.push(`${where}: ingredient "${key}" (${ing?.namePl ?? ''}) is not used in any step with an amount`);
    else if (Math.abs(sum - 1) > PART_TOLERANCE) warnings.push(`${where}: parts of "${key}" add up to ${Math.round(sum * 100) / 100}, expected 1`);
  }
  return out.filter(Boolean);
}

const COOKING_ACTIONS = new Set(['boil', 'blanch', 'fry', 'saute', 'simmer', 'stew', 'bake', 'roast', 'grill', 'steam']);
const AIR_FRYER_RX = /frytkownic|air ?fry|аерогрил/i;

/** Tags that the steps of a recipe contradict. */
function tagWarnings(tags = [], steps = []) {
  const found = [];
  if (tags.includes('no_cook') && steps.some((s) => COOKING_ACTIONS.has(s.action))) {
    found.push('"no_cook" but a step cooks');
  }
  if (tags.includes('air_fryer') && !steps.some((s) => s.tools?.includes('air_fryer') || AIR_FRYER_RX.test(s.textPl))) {
    found.push('"air_fryer" but no step says how to use one');
  }
  return found;
}

/**
 * Full check of a v2-capable recipe: generated old fields, v1 rules, then v2 rules.
 * Returns the clean recipe (v1 fields + v2 fields, ingredients with their v2 fields) or null.
 */
export function validateRecipeV2Full(r, where, errors, warnings, vocab) {
  const generated = withGeneratedFields(r, vocab);
  // Text generated from up to MAX_STEPS_V2 structured steps (apps before v2 show the first 30).
  const structured = hasStructuredSteps(generated);
  const out = validateRecipeFields(generated, where, errors, structured ? MAX_STEPS_V2 : 30, MAX_TOTAL_MINUTES_V2);
  if (!out) return null;
  if (structured) {
    const bound = stepTimeLowerBound(generated.steps);
    if (Number(generated.timeMinutes) < bound) {
      errors.push(`${where}: timeMinutes ${generated.timeMinutes} is shorter than its step timers (at least ${bound})`);
    }
  }
  const v2 = validateRecipeV2(generated, where, errors, warnings, vocab);
  out.ingredients = out.ingredients.map((ing, j) => ({ ...ing, ...(v2.ingredients[j] || {}) }));
  Object.assign(out, v2.fields);
  for (const w of tagWarnings(out.tags, out.steps)) warnings.push(`${where}.tags: ${w}`);
  return out;
}

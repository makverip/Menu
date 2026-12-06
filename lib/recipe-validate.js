/**
 * Recipe rules shared by the signed content pack (tools/content/pack-lib.mjs) and the server,
 * which checks recipes users offer for everyone (api/suggestions.js) and the moderator's edit
 * before a pull request (api/admin.js). Lives in lib/ so the Vercel functions can import it.
 */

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

export function steps(v, where, errors) {
  if (!Array.isArray(v) || v.length < 1 || v.length > 30) {
    errors.push(`${where}: expected 1-30 steps`);
    return [];
  }
  return v.map((s, i) => text(s, 2, 600, `${where}[${i}]`, errors));
}

/**
 * Checks every field of a pack recipe except its photo and returns the clean copy
 * (with empty photo / photoCredit). Problems are pushed to `errors`.
 */
export function validateRecipeFields(r, where, errors) {
  if (!r || typeof r !== 'object') {
    errors.push(`${where}: not an object`);
    return null;
  }
  if (!ID_RX.test(String(r.id || ''))) errors.push(`${where}: id must match ${ID_RX}`);
  if (!CATEGORIES.has(r.categoryId)) errors.push(`${where}: categoryId must be one of ${[...CATEGORIES].join(', ')}`);
  const timeMinutes = Number(r.timeMinutes);
  const baseServings = Number(r.baseServings);
  if (!Number.isInteger(timeMinutes) || timeMinutes < 1 || timeMinutes > 600) errors.push(`${where}: timeMinutes 1-600`);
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
    stepsPl: steps(r.stepsPl, `${where}.stepsPl`, errors),
    stepsUk: steps(r.stepsUk, `${where}.stepsUk`, errors),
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

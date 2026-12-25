/**
 * Pure business logic engine for "Кухня & Меню":
 * - Ingredient name normalization & synonym matching
 * - Unit dimension & conversion (г/кг, мл/л/ст.л./ч.л., шт, уп)
 * - Recipe readiness evaluation against pantry
 * - Cooking deduction & automatic shopping list generation
 * - Closing the loop: moving purchased items into pantry
 */

const INGREDIENT_ALIASES = new Map([
  ['яйце', 'яйця'],
  ['яйця курячі', 'яйця'],
  ['курячі яйця', 'яйця'],
  ['помідор', 'помідори'],
  ['томат', 'помідори'],
  ['томати', 'помідори'],
  ['огірок', 'огірки'],
  ['банани', 'банан'],
  ['яблуко', 'яблука'],
  ['картоплі', 'картопля'],
  ['цибулина', 'цибуля'],
  ['морквина', 'морква'],
  ['філе курки', 'куряче філе'],
  ['курка', 'куряче філе'],
  ['курятина', 'куряче філе'],
  ['гриби', 'гриби печериці'],
  ['печериці', 'гриби печериці'],
  ['шампіньйони', 'гриби печериці'],
  ['сир', 'сир твердий'],
  ['творог', 'сир кисломолочний'],
  ['білий сир', 'сир кисломолочний'],
  ['масло', 'вершкове масло'],
  ['масло вершкове', 'вершкове масло'],
  ['соняшникова олія', 'олія'],
  ['олія соняшникова', 'олія'],
  ['макарони', 'спагеті / макарони'],
  ['спагеті', 'спагеті / макарони'],
  ['паста', 'спагеті / макарони'],
  ['хліб', 'хліб / тости'],
  ['тости', 'хліб / тости'],
  ['тостовий хліб', 'хліб / тости'],
  ['вареники', 'вареники заморожені'],
  ['кава', 'кава мелена / еспресо'],
  ['еспресо', 'кава мелена / еспресо'],
  ['вівсяні пластівці', 'вівсянка'],
  ['гречана крупа', 'гречка'],
  ['рисова крупа', 'рис'],
]);

const UNIT_META = {
  'г': { group: 'mass', factor: 1 },
  'кг': { group: 'mass', factor: 1000 },
  'мл': { group: 'volume', factor: 1 },
  'л': { group: 'volume', factor: 1000 },
  'ст.л.': { group: 'volume', factor: 15 },
  'ч.л.': { group: 'volume', factor: 5 },
  'шт': { group: 'count', factor: 1 },
  'уп': { group: 'pack', factor: 1 },
};

export function roundQty(val) {
  return Math.round((val + Number.EPSILON) * 100) / 100;
}

export function normalizeName(rawName) {
  if (!rawName || typeof rawName !== 'string') return '';
  const cleaned = rawName
    .toLowerCase()
    .replace(/[’`]/g, "'")
    .replace(/\([^)]*\)/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();

  return INGREDIENT_ALIASES.get(cleaned) || cleaned;
}

export function getUnitMeta(unit) {
  return UNIT_META[unit] || { group: `custom:${unit || 'шт'}`, factor: 1 };
}

export function areUnitsCompatible(unitA, unitB) {
  if (unitA === unitB) return true;
  return getUnitMeta(unitA).group === getUnitMeta(unitB).group;
}

export function toBaseUnit(qty, unit) {
  const meta = getUnitMeta(unit);
  return Number(qty || 0) * meta.factor;
}

export function fromBaseUnit(baseQty, targetUnit) {
  const meta = getUnitMeta(targetUnit);
  return roundQty(baseQty / meta.factor);
}

export function formatQty(qty, unit) {
  const rounded = roundQty(Number(qty || 0));
  // The result goes into the page as HTML, and a stored unit can be any text.
  return `${rounded} ${String(unit ?? '').replace(/[<>&"']/g, '')}`;
}

export function getSmartStep(unit) {
  switch (unit) {
    case 'г':
      return 50;
    case 'кг':
      return 0.5;
    case 'мл':
      return 100;
    case 'л':
      return 0.5;
    case 'шт':
    case 'ст.л.':
    case 'ч.л.':
    case 'уп':
    default:
      return 1;
  }
}

export function findPantryMatch(pantry, ingredientName) {
  const target = normalizeName(ingredientName);
  if (!target) return null;

  const exact = pantry.find((item) => normalizeName(item.name) === target);
  if (exact) return exact;

  // Fallback: partial inclusion for multi-word names like "зелень" vs "свіжа зелень"
  return (
    pantry.find((item) => {
      const n = normalizeName(item.name);
      return n.length >= 3 && target.length >= 3 && (n.includes(target) || target.includes(n));
    }) || null
  );
}

/**
 * Evaluate how well a recipe matches the current pantry for a given serving count.
 */
export function evaluateRecipe(recipe, pantry = [], targetServings = null) {
  const baseServings = recipe.servings || 1;
  const servings = targetServings && targetServings > 0 ? targetServings : baseServings;
  const scale = servings / baseServings;

  const ingredients = Array.isArray(recipe.ingredients) ? recipe.ingredients : [];
  const totalCount = ingredients.length;

  if (totalCount === 0) {
    return {
      servings,
      readiness: 'ready',
      matchPercent: 100,
      matchedCount: 0,
      missingCount: 0,
      totalCount: 0,
      details: [],
      missingItems: [],
      depletedAfterCook: [],
    };
  }

  let coverageSum = 0;
  let matchedCount = 0;
  let missingCount = 0;
  const details = [];
  const missingItems = [];
  const depletedAfterCook = [];

  for (const ing of ingredients) {
    const neededQty = roundQty((ing.qty || 0) * scale);
    const pantryItem = findPantryMatch(pantry, ing.name);
    const haveRaw = pantryItem ? Number(pantryItem.qty || 0) : 0;

    if (!pantryItem || haveRaw <= 0) {
      missingCount += 1;
      missingItems.push({
        name: ing.name,
        qty: neededQty,
        unit: ing.unit,
        category: pantryItem?.category || ing.category || 'pantry',
      });
      details.push({
        name: ing.name,
        neededQty,
        neededUnit: ing.unit,
        haveQty: 0,
        haveUnit: ing.unit,
        status: 'missing',
        missingQty: neededQty,
        willRemain: 0,
        pantryId: pantryItem?.id || null,
      });
      continue;
    }

    if (!areUnitsCompatible(pantryItem.unit, ing.unit)) {
      // Compatible presence, incompatible units (e.g. уп vs г)
      coverageSum += 1;
      matchedCount += 1;
      details.push({
        name: ing.name,
        neededQty,
        neededUnit: ing.unit,
        haveQty: haveRaw,
        haveUnit: pantryItem.unit,
        status: 'enough-approx',
        missingQty: 0,
        willRemain: haveRaw,
        unitMismatch: true,
        pantryId: pantryItem.id,
      });
      continue;
    }

    const needBase = toBaseUnit(neededQty, ing.unit);
    const haveBase = toBaseUnit(haveRaw, pantryItem.unit);

    if (haveBase >= needBase) {
      coverageSum += 1;
      matchedCount += 1;
      const remainQty = Math.max(0, fromBaseUnit(haveBase - needBase, pantryItem.unit));
      if (remainQty === 0) {
        depletedAfterCook.push({
          name: pantryItem.name,
          qty: neededQty,
          unit: ing.unit,
          category: pantryItem.category || 'pantry',
        });
      }
      details.push({
        name: ing.name,
        neededQty,
        neededUnit: ing.unit,
        haveQty: haveRaw,
        haveUnit: pantryItem.unit,
        status: 'enough',
        missingQty: 0,
        willRemain: remainQty,
        pantryId: pantryItem.id,
      });
    } else {
      const ratio = needBase > 0 ? haveBase / needBase : 0;
      coverageSum += ratio;
      missingCount += 1;
      const deficitQty = fromBaseUnit(needBase - haveBase, ing.unit);
      missingItems.push({
        name: ing.name,
        qty: deficitQty,
        unit: ing.unit,
        category: pantryItem.category || 'pantry',
      });
      depletedAfterCook.push({
        name: pantryItem.name,
        qty: haveRaw,
        unit: pantryItem.unit,
        category: pantryItem.category || 'pantry',
      });
      details.push({
        name: ing.name,
        neededQty,
        neededUnit: ing.unit,
        haveQty: haveRaw,
        haveUnit: pantryItem.unit,
        status: 'partial',
        missingQty: deficitQty,
        willRemain: 0,
        pantryId: pantryItem.id,
      });
    }
  }

  const matchPercent = Math.round((coverageSum / totalCount) * 100);
  let readiness = 'missing';
  if (missingCount === 0) {
    readiness = 'ready';
  } else if (missingCount <= 2) {
    readiness = 'almost';
  }

  return {
    servings,
    readiness,
    matchPercent,
    matchedCount,
    missingCount,
    totalCount,
    details,
    missingItems,
    depletedAfterCook,
  };
}

export function createId(prefix = 'id') {
  return `${prefix}-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 7)}`;
}

/**
 * Merge/upsert an item into a list (pantry or shoppingList) by normalized name + compatible unit.
 */
export function mergeItemIntoList(list, incoming, { idPrefix = 'item', defaultChecked = false } = {}) {
  const next = list.map((item) => ({ ...item }));
  const targetNorm = normalizeName(incoming.name);
  const incomingQty = roundQty(Number(incoming.qty || 0));

  const idx = next.findIndex(
    (item) => normalizeName(item.name) === targetNorm && areUnitsCompatible(item.unit, incoming.unit)
  );

  if (idx !== -1) {
    const existing = next[idx];
    const combinedBase = toBaseUnit(existing.qty, existing.unit) + toBaseUnit(incomingQty, incoming.unit);
    existing.qty = fromBaseUnit(combinedBase, existing.unit);
    if (defaultChecked === false) {
      existing.checked = false;
    }
    return next;
  }

  next.push({
    id: incoming.id || createId(idPrefix),
    name: incoming.name.trim(),
    qty: incomingQty > 0 ? incomingQty : 1,
    unit: incoming.unit || 'шт',
    category: incoming.category || 'pantry',
    ...(defaultChecked !== undefined ? { checked: Boolean(incoming.checked) } : {}),
  });

  return next;
}

/**
 * Add missing recipe ingredients to shopping list without deducting from pantry.
 */
export function addMissingToShopping(state, recipe, targetServings = null) {
  const evalResult = evaluateRecipe(recipe, state.pantry, targetServings);
  let nextShopping = [...state.shoppingList];

  for (const missing of evalResult.missingItems) {
    nextShopping = mergeItemIntoList(nextShopping, missing, {
      idPrefix: 'shop',
      defaultChecked: false,
    });
  }

  return {
    state: {
      ...state,
      shoppingList: nextShopping,
    },
    addedCount: evalResult.missingItems.length,
    addedItems: evalResult.missingItems,
  };
}

/**
 * Cook a recipe:
 * 1) Deduct available quantities from pantry (items reaching 0 are removed from active pantry)
 * 2) Optionally add missing items & newly depleted items to shoppingList
 * 3) Append an entry to cookedHistory
 */
export function cookRecipe(
  state,
  recipe,
  targetServings = null,
  { addMissingToShoppingList = true, addDepletedToShoppingList = true } = {}
) {
  const evalResult = evaluateRecipe(recipe, state.pantry, targetServings);
  let nextPantry = state.pantry.map((item) => ({ ...item }));
  let nextShopping = state.shoppingList.map((item) => ({ ...item }));

  const deducted = [];
  const depletedNames = new Set();

  for (const d of evalResult.details) {
    if (!d.pantryId || d.unitMismatch || d.status === 'missing') continue;

    const pIdx = nextPantry.findIndex((p) => p.id === d.pantryId);
    if (pIdx === -1) continue;

    const pantryItem = nextPantry[pIdx];
    const haveBase = toBaseUnit(pantryItem.qty, pantryItem.unit);
    const needBase = toBaseUnit(d.neededQty, d.neededUnit);
    const remainQty = Math.max(0, fromBaseUnit(haveBase - needBase, pantryItem.unit));

    deducted.push({
      name: pantryItem.name,
      usedQty: d.status === 'enough' ? d.neededQty : pantryItem.qty,
      usedUnit: d.status === 'enough' ? d.neededUnit : pantryItem.unit,
      remainQty,
      remainUnit: pantryItem.unit,
    });

    if (remainQty <= 0) {
      depletedNames.add(normalizeName(pantryItem.name));
      nextPantry.splice(pIdx, 1);
    } else {
      pantryItem.qty = remainQty;
    }
  }

  let addedToShoppingCount = 0;

  if (addMissingToShoppingList) {
    for (const missing of evalResult.missingItems) {
      nextShopping = mergeItemIntoList(nextShopping, missing, {
        idPrefix: 'shop',
        defaultChecked: false,
      });
      addedToShoppingCount += 1;
    }
  }

  if (addDepletedToShoppingList) {
    for (const dep of evalResult.depletedAfterCook) {
      // Avoid duplicating if it was already added as partial/missing
      const alreadyMissing = evalResult.missingItems.some(
        (m) => normalizeName(m.name) === normalizeName(dep.name)
      );
      if (!alreadyMissing) {
        nextShopping = mergeItemIntoList(nextShopping, dep, {
          idPrefix: 'shop',
          defaultChecked: false,
        });
        addedToShoppingCount += 1;
      }
    }
  }

  const historyEntry = {
    id: createId('hist'),
    recipeId: recipe.id,
    title: recipe.title,
    emoji: recipe.emoji || '🍽️',
    servings: evalResult.servings,
    cookedAt: new Date().toISOString(),
  };

  const nextHistory = [historyEntry, ...(state.history || [])].slice(0, 30);

  return {
    state: {
      ...state,
      pantry: nextPantry,
      shoppingList: nextShopping,
      history: nextHistory,
    },
    deducted,
    depletedCount: depletedNames.size,
    addedToShoppingCount,
  };
}

/**
 * Move all checked shopping list items into pantry, removing them from shoppingList.
 */
export function moveCheckedToPantry(state) {
  const checkedItems = state.shoppingList.filter((item) => item.checked);
  if (checkedItems.length === 0) {
    return { state, movedCount: 0 };
  }

  let nextPantry = state.pantry.map((item) => ({ ...item }));
  for (const item of checkedItems) {
    nextPantry = mergeItemIntoList(
      nextPantry,
      {
        name: item.name,
        qty: item.qty,
        unit: item.unit,
        category: item.category || 'pantry',
      },
      { idPrefix: 'pan', defaultChecked: undefined }
    );
  }

  const remainingShopping = state.shoppingList.filter((item) => !item.checked);

  return {
    state: {
      ...state,
      pantry: nextPantry,
      shoppingList: remainingShopping,
    },
    movedCount: checkedItems.length,
  };
}

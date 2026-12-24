import test from 'node:test';
import assert from 'node:assert/strict';
import {
  normalizeName,
  evaluateRecipe,
  cookRecipe,
  addMissingToShopping,
  moveCheckedToPantry,
} from '../public/engine.js';

const SAMPLE_RECIPE = {
  id: 'rec-omelette',
  title: 'Яєчня з помідорами',
  servings: 2,
  ingredients: [
    { name: 'Яйця', qty: 4, unit: 'шт' },
    { name: 'Помідори', qty: 2, unit: 'шт' },
    { name: 'Сир твердий', qty: 100, unit: 'г' },
  ],
};

test('normalizeName maps Ukrainian singular/plural and synonyms', () => {
  assert.equal(normalizeName('Яйце'), 'яйця');
  assert.equal(normalizeName('  Помідор '), 'помідори');
  assert.equal(normalizeName('Томати'), 'помідори');
  assert.equal(normalizeName('Творог'), 'сир кисломолочний');
});

test('evaluateRecipe handles unit conversions (кг <-> г) and readiness states', () => {
  const pantryReady = [
    { id: 'p1', name: 'Яйце', qty: 6, unit: 'шт', category: 'dairy' },
    { id: 'p2', name: 'Помідори', qty: 4, unit: 'шт', category: 'veg' },
    { id: 'p3', name: 'Сир твердий', qty: 0.25, unit: 'кг', category: 'dairy' },
  ];

  const evalReady = evaluateRecipe(SAMPLE_RECIPE, pantryReady, 2);
  assert.equal(evalReady.readiness, 'ready');
  assert.equal(evalReady.matchPercent, 100);
  assert.equal(evalReady.missingCount, 0);

  // Scale to 4 servings (needs 8 eggs, only have 6)
  const evalScaled = evaluateRecipe(SAMPLE_RECIPE, pantryReady, 4);
  assert.equal(evalScaled.readiness, 'almost');
  assert.equal(evalScaled.missingItems.length, 1);
  assert.equal(evalScaled.missingItems[0].name, 'Яйця');
  assert.equal(evalScaled.missingItems[0].qty, 2);
});

test('cookRecipe deducts from pantry and auto-adds missing/depleted to shopping list', () => {
  const initialState = {
    pantry: [
      { id: 'p1', name: 'Яйця', qty: 4, unit: 'шт', category: 'dairy' },
      { id: 'p2', name: 'Помідори', qty: 1, unit: 'шт', category: 'veg' },
    ],
    shoppingList: [],
    history: [],
  };

  const result = cookRecipe(initialState, SAMPLE_RECIPE, 2, {
    addMissingToShoppingList: true,
    addDepletedToShoppingList: true,
  });

  // Both eggs (used all 4) and tomatoes (used 1 of 2 needed) should be removed from active pantry
  assert.equal(result.state.pantry.length, 0);
  assert.equal(result.state.history.length, 1);

  // Shopping list should have: Помідори (1 шт missing), Сир твердий (100 г missing), Яйця (4 шт depleted)
  const shopByName = Object.fromEntries(result.state.shoppingList.map((i) => [i.name, i]));
  assert.equal(shopByName['Помідори'].qty, 1);
  assert.equal(shopByName['Сир твердий'].qty, 100);
  assert.equal(shopByName['Яйця'].qty, 4);
});

test('addMissingToShopping aggregates quantities across multiple recipes', () => {
  let state = {
    pantry: [{ id: 'p1', name: 'Яйця', qty: 1, unit: 'шт', category: 'dairy' }],
    shoppingList: [],
    history: [],
  };

  // Recipe needs 4 eggs, pantry has 1 -> adds 3 eggs
  state = addMissingToShopping(state, SAMPLE_RECIPE, 2).state;
  const eggShop1 = state.shoppingList.find((i) => i.name === 'Яйця');
  assert.equal(eggShop1.qty, 3);

  // Plan another recipe needing 3 eggs (still 1 in pantry -> missing 2 -> total 3 + 2 = 5 eggs)
  const secondRecipe = {
    id: 'rec-2',
    title: 'Панкейки',
    servings: 2,
    ingredients: [{ name: 'Яйця', qty: 3, unit: 'шт' }],
  };
  state = addMissingToShopping(state, secondRecipe, 2).state;
  const eggItems = state.shoppingList.filter((i) => i.name === 'Яйця');
  assert.equal(eggItems.length, 1);
  assert.equal(eggItems[0].qty, 5);
});

test('moveCheckedToPantry merges purchased items back into pantry', () => {
  const state = {
    pantry: [{ id: 'p1', name: 'Молоко', qty: 0.5, unit: 'л', category: 'dairy' }],
    shoppingList: [
      { id: 's1', name: 'Молоко', qty: 1000, unit: 'мл', category: 'dairy', checked: true },
      { id: 's2', name: 'Банан', qty: 4, unit: 'шт', category: 'fruit', checked: false },
    ],
    history: [],
  };

  const { state: nextState, movedCount } = moveCheckedToPantry(state);
  assert.equal(movedCount, 1);
  assert.equal(nextState.shoppingList.length, 1);
  assert.equal(nextState.shoppingList[0].name, 'Банан');

  const milk = nextState.pantry.find((i) => i.name === 'Молоко');
  assert.equal(milk.qty, 1.5);
  assert.equal(milk.unit, 'л');
});

test('formatQty never passes markup on: its result goes into the page as HTML', async () => {
  const { formatQty } = await import('../public/engine.js');
  assert.equal(formatQty(2, 'кг'), '2 кг');
  assert.doesNotMatch(formatQty(1, '<img src=x onerror="x">'), /[<>"]/);
});

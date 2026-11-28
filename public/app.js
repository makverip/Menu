import {
  PANTRY_CATEGORIES,
  RECIPE_CATEGORIES,
  AVAILABLE_UNITS,
  COMMON_PRODUCTS,
  PANTRY_STARTER_PACKS,
  DEFAULT_RECIPES,
} from './recipes-data.js';

import {
  normalizeName,
  formatQty,
  getSmartStep,
  evaluateRecipe,
  createId,
  mergeItemIntoList,
  addMissingToShopping,
  cookRecipe,
  moveCheckedToPantry,
  roundQty,
} from './engine.js';

const STORAGE_KEY = 'kitchen_menu_state_v2';
const FAMILY_CODE_KEY = 'kitchen_family_code_v1';

const DEFAULT_STATE = {
  pantry: [],
  shoppingList: [],
  customRecipes: [],
  favoriteIds: ['rec-syrnyky', 'rec-buckwheat-chicken'],
  history: [],
};

// Runtime UI state
let state = loadLocalState();
// Family codes are issued by the server (POST /api/family/create): 12 chars, shown as XXXX-XXXX-XXXX.
const FAMILY_CODE_ALPHABET = '23456789ABCDEFGHJKMNPQRSTUVWXYZ';
function normalizeFamilyCode(raw) {
  const cleaned = String(raw || '').toUpperCase().replace(/[\s-]/g, '');
  if (cleaned.length !== 12) return null;
  return [...cleaned].every((ch) => FAMILY_CODE_ALPHABET.includes(ch)) ? cleaned : null;
}
function formatFamilyCode(code) {
  return code && code.length === 12 ? code.match(/.{4}/g).join('-') : code;
}
// Older versions let users pick short codes; the server no longer accepts them.
let familyCode = normalizeFamilyCode(localStorage.getItem(FAMILY_CODE_KEY)) || '';
if (!familyCode) localStorage.removeItem(FAMILY_CODE_KEY);
let syncTimer = null;
let lastSyncStatus = familyCode ? 'Готово до синхронізації' : 'Локальний режим';

let activeTab = 'recipes';
let recipeSearchQuery = '';
let readinessFilter = 'all';
let recipeCategoryFilter = 'all';
let pantrySearchQuery = '';
let pantryCategoryFilter = 'all';

let activeModalRecipeId = null;
let activeModalServings = 2;
let selectedCustomEmoji = '🍽️';

// Helpers
function escapeHtml(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

function getAllRecipes() {
  return [...state.customRecipes, ...DEFAULT_RECIPES];
}

function getCategoryMeta(catId) {
  return PANTRY_CATEGORIES.find((c) => c.id === catId) || { id: 'pantry', label: 'Бакалія', emoji: '📦' };
}

function loadLocalState() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return structuredClone(DEFAULT_STATE);
    const parsed = JSON.parse(raw);
    return {
      pantry: Array.isArray(parsed.pantry) ? parsed.pantry : [],
      shoppingList: Array.isArray(parsed.shoppingList) ? parsed.shoppingList : [],
      customRecipes: Array.isArray(parsed.customRecipes) ? parsed.customRecipes : [],
      favoriteIds: Array.isArray(parsed.favoriteIds) ? parsed.favoriteIds : [],
      history: Array.isArray(parsed.history) ? parsed.history : [],
    };
  } catch {
    return structuredClone(DEFAULT_STATE);
  }
}

function saveState({ syncCloud = true } = {}) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
  if (syncCloud && familyCode) {
    scheduleCloudPush();
  }
}

function showToast(message, type = 'info') {
  const container = document.getElementById('toastContainer');
  const el = document.createElement('div');
  el.className = `toast ${type}`;
  el.textContent = message;
  container.appendChild(el);
  setTimeout(() => {
    el.remove();
  }, 3200);
}

// Cloud Sync (/api/family)
function scheduleCloudPush() {
  clearTimeout(syncTimer);
  syncTimer = setTimeout(() => pushCloudState(true), 800);
}

async function readApiError(res) {
  const err = await res.json().catch(() => ({}));
  return new Error(err.error || `HTTP ${res.status}`);
}

function applyCloudState(cloud) {
  state = {
    pantry: Array.isArray(cloud.pantry) ? cloud.pantry : [],
    shoppingList: Array.isArray(cloud.shoppingList) ? cloud.shoppingList : [],
    customRecipes: Array.isArray(cloud.customRecipes) ? cloud.customRecipes : [],
    favoriteIds: Array.isArray(cloud.favoriteIds) ? cloud.favoriteIds : [],
    history: Array.isArray(cloud.history) ? cloud.history : [],
  };
  saveState({ syncCloud: false });
}

function syncTime() {
  return new Date().toLocaleTimeString('uk-UA', { hour: '2-digit', minute: '2-digit' });
}

// Returns 'ok' | 'not_found' | 'error'.
async function pullCloudState(code, { silent = false } = {}) {
  if (!code) return 'error';
  try {
    const res = await fetch('/api/family', { headers: { 'X-Family-Code': code } });
    if (res.status === 404) {
      if (!silent) showToast("Такого коду сім'ї не існує", 'error');
      return 'not_found';
    }
    if (!res.ok) throw await readApiError(res);
    const data = await res.json();
    if (data.state) applyCloudState(data.state);
    lastSyncStatus = `Синхронізовано (${syncTime()})`;
    if (!silent) showToast('Сімейні дані завантажено', 'success');
    renderAll();
    return 'ok';
  } catch (err) {
    lastSyncStatus = `Офлайн / Локально (${err.message})`;
    updateSyncUI();
    if (!silent) showToast(`Не вдалося синхронізувати: ${err.message}`, 'error');
    return 'error';
  }
}

async function createCloudFamily() {
  try {
    const res = await fetch('/api/family/create', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ state }),
    });
    if (!res.ok) throw await readApiError(res);
    const data = await res.json();
    const code = normalizeFamilyCode(data.code);
    if (!code) throw new Error('Сервер повернув некоректний код');
    familyCode = code;
    localStorage.setItem(FAMILY_CODE_KEY, familyCode);
    lastSyncStatus = `Створено нову сімейну кімнату (${syncTime()})`;
    showToast('Нову сімейну кімнату створено!', 'success');
    renderAll();
    return code;
  } catch (err) {
    showToast(`Не вдалося створити кімнату: ${err.message}`, 'error');
    return null;
  }
}

async function pushCloudState(silent = true) {
  if (!familyCode) return;
  try {
    const res = await fetch('/api/family', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json', 'X-Family-Code': familyCode },
      body: JSON.stringify({ state }),
    });
    if (!res.ok) throw await readApiError(res);
    lastSyncStatus = `Збережено в хмарі (${syncTime()})`;
    updateSyncUI();
  } catch (err) {
    lastSyncStatus = `Локально (хмара недоступна)`;
    updateSyncUI();
    if (!silent) showToast(`Помилка хмари: ${err.message}`, 'error');
  }
}

function updateSyncUI() {
  const dot = document.getElementById('syncDot');
  const label = document.getElementById('syncLabel');
  const statusBox = document.getElementById('syncStatusBox');

  if (familyCode) {
    dot.classList.add('online');
    label.textContent = `Сім'я: ${formatFamilyCode(familyCode)}`;
  } else {
    dot.classList.remove('online');
    label.textContent = 'Локально';
  }
  if (statusBox) {
    statusBox.textContent = `Статус: ${lastSyncStatus}`;
  }
}

// Navigation
function switchTab(tabName) {
  activeTab = tabName;
  document.querySelectorAll('.tab-view').forEach((v) => {
    v.classList.toggle('active', v.id === `view-${tabName}`);
  });
  document.querySelectorAll('.nav-tab, .mobile-tab').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.tab === tabName);
  });
}

// Init Static Controls
function initStaticControls() {
  // Populate unit selects
  const unitOptionsHtml = AVAILABLE_UNITS.map((u) => `<option value="${u}">${u}</option>`).join('');
  document.getElementById('pantryUnitSelect').innerHTML = unitOptionsHtml;
  document.getElementById('shoppingUnitSelect').innerHTML = unitOptionsHtml;

  // Populate pantry category select
  document.getElementById('pantryCategorySelect').innerHTML = PANTRY_CATEGORIES.map(
    (c) => `<option value="${c.id}">${c.emoji} ${c.label}</option>`
  ).join('');

  // Datalist autocomplete
  document.getElementById('commonProductsDatalist').innerHTML = COMMON_PRODUCTS.map(
    (p) => `<option value="${escapeHtml(p.name)}"></option>`
  ).join('');

  // Recipe category filter chips
  document.getElementById('recipeCategoryFilters').innerHTML = RECIPE_CATEGORIES.map(
    (c) =>
      `<button type="button" class="chip ${c.id === 'all' ? 'active' : ''}" data-cat="${c.id}">${c.emoji} ${c.label}</button>`
  ).join('');

  // Pantry category filter chips
  const pantryFilterChips = [{ id: 'all', label: 'Усі', emoji: '✨' }, ...PANTRY_CATEGORIES];
  document.getElementById('pantryCategoryFilters').innerHTML = pantryFilterChips
    .map(
      (c) =>
        `<button type="button" class="chip ${c.id === 'all' ? 'active' : ''}" data-pcat="${c.id}">${c.emoji} ${c.label}</button>`
    )
    .join('');

  // Starter packs
  document.getElementById('starterPackChips').innerHTML = PANTRY_STARTER_PACKS.map(
    (pack) =>
      `<button type="button" class="chip" data-pack="${pack.id}" title="${escapeHtml(pack.subtitle)}">+ ${escapeHtml(pack.title)}</button>`
  ).join('');
}

// Rendering
function renderAll() {
  const allRecipes = getAllRecipes();
  const evaluations = allRecipes.map((recipe) => ({
    recipe,
    eval: evaluateRecipe(recipe, state.pantry, recipe.servings),
  }));

  const readyCount = evaluations.filter((x) => x.eval.readiness === 'ready').length;
  const almostCount = evaluations.filter((x) => x.eval.readiness === 'almost').length;
  const uncheckedShoppingCount = state.shoppingList.filter((i) => !i.checked).length;

  // Header & badges
  document.getElementById('headerStats').textContent = `${readyCount} рецептів готові · ${state.pantry.length} продуктів у коморі`;
  document.getElementById('badgeRecipesDesktop').textContent = readyCount;
  document.getElementById('badgeRecipesMobile').textContent = readyCount;
  document.getElementById('badgePantryDesktop').textContent = state.pantry.length;
  document.getElementById('badgePantryMobile').textContent = state.pantry.length;
  document.getElementById('badgeShoppingDesktop').textContent = uncheckedShoppingCount;
  document.getElementById('badgeShoppingMobile').textContent = uncheckedShoppingCount;
  document.getElementById('countReady').textContent = readyCount;
  document.getElementById('countAlmost').textContent = almostCount;

  // Empty pantry banner
  document.getElementById('emptyPantryBanner').classList.toggle('hidden', state.pantry.length > 0);

  renderRecipesGrid(evaluations);
  renderPantryList();
  renderShoppingList();
  renderFamilyMenu(evaluations);
  updateSyncUI();
}

function renderRecipesGrid(evaluations) {
  const grid = document.getElementById('recipesGrid');
  const q = recipeSearchQuery.trim().toLowerCase();

  const filtered = evaluations
    .filter(({ recipe, eval: ev }) => {
      if (readinessFilter === 'ready' && ev.readiness !== 'ready') return false;
      if (readinessFilter === 'almost' && ev.readiness !== 'almost') return false;
      if (recipeCategoryFilter !== 'all' && recipe.category !== recipeCategoryFilter) return false;
      if (q) {
        const inTitle = recipe.title.toLowerCase().includes(q);
        const inIng = recipe.ingredients.some((i) => i.name.toLowerCase().includes(q));
        if (!inTitle && !inIng) return false;
      }
      return true;
    })
    .sort((a, b) => {
      const rank = { ready: 0, almost: 1, missing: 2 };
      if (rank[a.eval.readiness] !== rank[b.eval.readiness]) {
        return rank[a.eval.readiness] - rank[b.eval.readiness];
      }
      if (b.eval.matchPercent !== a.eval.matchPercent) {
        return b.eval.matchPercent - a.eval.matchPercent;
      }
      return (a.recipe.timeMinutes || 30) - (b.recipe.timeMinutes || 30);
    });

  if (filtered.length === 0) {
    grid.innerHTML = `
      <div class="empty-state" style="grid-column: 1 / -1;">
        <div class="empty-state-emoji">🍽️</div>
        <strong>Рецептів за цим фільтром не знайдено</strong>
        <p class="muted-text">Спробуйте скинути фільтри або додати більше продуктів у комору.</p>
      </div>
    `;
    return;
  }

  grid.innerHTML = filtered
    .map(({ recipe, eval: ev }) => {
      const isFav = state.favoriteIds.includes(recipe.id);
      const pillClass = ev.readiness;
      const pillText =
        ev.readiness === 'ready'
          ? '🟢 Можна приготувати'
          : ev.readiness === 'almost'
          ? `🟡 Бракує ${ev.missingCount}`
          : `⚪ Є ${ev.matchedCount} з ${ev.totalCount}`;

      const missingPreview =
        ev.missingItems.length > 0
          ? `<p class="missing-hint">Потрібно: ${ev.missingItems
              .slice(0, 3)
              .map((m) => `${escapeHtml(m.name)} (${formatQty(m.qty, m.unit)})`)
              .join(', ')}${ev.missingItems.length > 3 ? '…' : ''}</p>`
          : `<p class="missing-hint">Усі ${ev.totalCount} інгредієнтів є вдома (${ev.servings} порц.)</p>`;

      return `
        <article class="recipe-card ${ev.readiness === 'ready' ? 'is-ready' : ''}" data-recipe-id="${escapeHtml(recipe.id)}">
          <div class="recipe-top">
            <div class="recipe-emoji-badge">${escapeHtml(recipe.emoji || '🍽️')}</div>
            <div class="recipe-meta-right">
              <span class="time-pill">⏱ ${recipe.timeMinutes || 15} хв</span>
              <button type="button" class="fav-mini-btn" data-fav-id="${escapeHtml(recipe.id)}" title="У сімейне меню">
                ${isFav ? '❤️' : '🤍'}
              </button>
            </div>
          </div>

          <h3 class="recipe-title">${escapeHtml(recipe.title)}</h3>
          <span class="readiness-pill ${pillClass}">${pillText}</span>
          ${missingPreview}

          <div class="progress-track" aria-hidden="true">
            <div class="progress-fill ${pillClass}" style="width: ${ev.matchPercent}%"></div>
          </div>

          <div class="recipe-card-actions">
            <button type="button" class="btn btn-primary" data-open-recipe="${escapeHtml(recipe.id)}">
              ${ev.readiness === 'ready' ? '🍳 Приготувати' : 'Детальніше'}
            </button>
            ${
              ev.missingItems.length > 0
                ? `<button type="button" class="btn btn-outline" data-quick-shop="${escapeHtml(recipe.id)}">+ В покупки</button>`
                : ''
            }
          </div>
        </article>
      `;
    })
    .join('');
}

function renderPantryList() {
  const container = document.getElementById('pantryList');
  const q = pantrySearchQuery.trim().toLowerCase();

  const items = state.pantry
    .filter((item) => {
      if (pantryCategoryFilter !== 'all' && item.category !== pantryCategoryFilter) return false;
      if (q && !item.name.toLowerCase().includes(q)) return false;
      return true;
    })
    .sort((a, b) => a.name.localeCompare(b.name, 'uk'));

  if (items.length === 0) {
    container.innerHTML = `
      <div class="empty-state">
        <div class="empty-state-emoji">🧺</div>
        <strong>${state.pantry.length === 0 ? 'У коморі ще немає продуктів' : 'Нічого не знайдено'}</strong>
        <p class="muted-text">Додайте продукти вище або скористайтеся кнопками "Швидкий старт".</p>
      </div>
    `;
    return;
  }

  container.innerHTML = items
    .map((item) => {
      const cat = getCategoryMeta(item.category);
      return `
        <div class="item-card" data-pantry-id="${escapeHtml(item.id)}">
          <div class="item-left">
            <span class="item-emoji">${cat.emoji}</span>
            <div class="item-info">
              <div class="item-name">${escapeHtml(item.name)}</div>
              <div class="item-sub">${escapeHtml(cat.label)}</div>
            </div>
          </div>

          <div class="item-controls">
            <div class="stepper">
              <button type="button" data-pantry-step="-1" data-id="${escapeHtml(item.id)}" aria-label="Зменшити">−</button>
              <span>${formatQty(item.qty, item.unit)}</span>
              <button type="button" data-pantry-step="1" data-id="${escapeHtml(item.id)}" aria-label="Збільшити">+</button>
            </div>
            <button type="button" class="icon-btn" data-pantry-del="${escapeHtml(item.id)}" title="Видалити" aria-label="Видалити">🗑️</button>
          </div>
        </div>
      `;
    })
    .join('');
}

function renderShoppingList() {
  const container = document.getElementById('shoppingListContainer');
  const summaryEl = document.getElementById('shoppingSummaryText');
  const moveBar = document.getElementById('moveToPantryBar');
  const checkedLabel = document.getElementById('checkedCountLabel');

  const total = state.shoppingList.length;
  const checkedCount = state.shoppingList.filter((i) => i.checked).length;
  const remaining = total - checkedCount;

  summaryEl.textContent = `${remaining} потрібно купити · ${checkedCount} у кошику`;
  checkedLabel.textContent = checkedCount;
  moveBar.classList.toggle('hidden', checkedCount === 0);

  if (total === 0) {
    container.innerHTML = `
      <div class="empty-state">
        <div class="empty-state-emoji">🛒</div>
        <strong>Список покупок порожній</strong>
        <p class="muted-text">Оберіть рецепт — і бракуючі продукти з'являться тут автоматично!</p>
      </div>
    `;
    return;
  }

  // Unchecked first, then checked
  const sorted = [...state.shoppingList].sort((a, b) => Number(a.checked) - Number(b.checked));

  container.innerHTML = sorted
    .map((item) => {
      const cat = getCategoryMeta(item.category);
      return `
        <div class="item-card ${item.checked ? 'checked' : ''}">
          <div class="item-left">
            <input
              type="checkbox"
              class="check-toggle"
              data-shop-check="${escapeHtml(item.id)}"
              ${item.checked ? 'checked' : ''}
              aria-label="Позначити купленим"
            />
            <span class="item-emoji">${cat.emoji}</span>
            <div class="item-info">
              <div class="item-name">${escapeHtml(item.name)}</div>
              <div class="item-sub">${escapeHtml(cat.label)}</div>
            </div>
          </div>

          <div class="item-controls">
            <div class="stepper">
              <button type="button" data-shop-step="-1" data-id="${escapeHtml(item.id)}" aria-label="Зменшити">−</button>
              <span>${formatQty(item.qty, item.unit)}</span>
              <button type="button" data-shop-step="1" data-id="${escapeHtml(item.id)}" aria-label="Збільшити">+</button>
            </div>
            <button type="button" class="icon-btn" data-shop-del="${escapeHtml(item.id)}" title="Видалити" aria-label="Видалити">🗑️</button>
          </div>
        </div>
      `;
    })
    .join('');
}

function renderFamilyMenu(evaluations) {
  const favContainer = document.getElementById('favoriteRecipesList');
  const histContainer = document.getElementById('cookedHistoryList');

  const favEvals = evaluations.filter((x) => state.favoriteIds.includes(x.recipe.id));
  if (favEvals.length === 0) {
    favContainer.innerHTML = `<p class="muted-text">Натисніть 🤍 на будь-якому рецепті, щоб додати його в постійне меню сім'ї.</p>`;
  } else {
    favContainer.innerHTML = favEvals
      .map(
        ({ recipe, eval: ev }) => `
        <div class="mini-row">
          <div class="mini-row-left">
            <span>${escapeHtml(recipe.emoji || '🍽️')}</span>
            <div>
              <strong>${escapeHtml(recipe.title)}</strong>
              <div class="item-sub">${ev.readiness === 'ready' ? '🟢 Можна готувати зараз' : `Є ${ev.matchedCount}/${ev.totalCount} продуктів`}</div>
            </div>
          </div>
          <button type="button" class="btn btn-outline btn-sm" data-open-recipe="${escapeHtml(recipe.id)}">Відкрити</button>
        </div>
      `
      )
      .join('');
  }

  if (!state.history || state.history.length === 0) {
    histContainer.innerHTML = `<p class="muted-text">Тут з'явиться історія страв після натискання «Приготувати (списати)».</p>`;
  } else {
    histContainer.innerHTML = state.history
      .slice(0, 12)
      .map((entry) => {
        const dt = new Date(entry.cookedAt);
        const dateStr = dt.toLocaleString('uk-UA', {
          day: '2-digit',
          month: '2-digit',
          hour: '2-digit',
          minute: '2-digit',
        });
        return `
          <div class="mini-row">
            <div class="mini-row-left">
              <span>${escapeHtml(entry.emoji || '🍽️')}</span>
              <div>
                <strong>${escapeHtml(entry.title)}</strong>
                <div class="item-sub">${entry.servings} порц. · ${dateStr}</div>
              </div>
            </div>
            <button type="button" class="btn btn-ghost btn-sm" data-open-recipe="${escapeHtml(entry.recipeId)}">Ще раз</button>
          </div>
        `;
      })
      .join('');
  }
}

// Recipe Detail & Cook Modal
function openRecipeModal(recipeId) {
  const recipe = getAllRecipes().find((r) => r.id === recipeId);
  if (!recipe) return;

  activeModalRecipeId = recipe.id;
  activeModalServings = recipe.servings || 2;
  renderRecipeModalContent();
  document.getElementById('recipeModal').classList.remove('hidden');
}

function closeRecipeModal() {
  document.getElementById('recipeModal').classList.add('hidden');
  activeModalRecipeId = null;
}

function renderRecipeModalContent() {
  const recipe = getAllRecipes().find((r) => r.id === activeModalRecipeId);
  if (!recipe) return;

  const ev = evaluateRecipe(recipe, state.pantry, activeModalServings);
  const isFav = state.favoriteIds.includes(recipe.id);
  const isCustom = state.customRecipes.some((r) => r.id === recipe.id);

  document.getElementById('modalRecipeEmoji').textContent = recipe.emoji || '🍽️';
  document.getElementById('modalRecipeTitle').textContent = recipe.title;
  document.getElementById('modalRecipeMeta').textContent = `⏱ ${recipe.timeMinutes || 15} хв · Готовність: ${ev.matchPercent}%`;
  document.getElementById('modalFavoriteBtn').textContent = isFav ? '❤️' : '🤍';
  document.getElementById('servingsValue').textContent = activeModalServings;
  document.getElementById('modalDeleteCustomBtn').classList.toggle('hidden', !isCustom);

  const listEl = document.getElementById('modalIngredientsList');
  listEl.innerHTML = ev.details
    .map((d) => {
      let rowClass = 'missing';
      let statusText = `Немає (потрібно ${formatQty(d.neededQty, d.neededUnit)})`;

      if (d.status === 'enough') {
        rowClass = 'enough';
        statusText = `Є ${formatQty(d.haveQty, d.haveUnit)} → залишиться ${formatQty(d.willRemain, d.haveUnit)}`;
      } else if (d.status === 'enough-approx') {
        rowClass = 'enough';
        statusText = `Є ${formatQty(d.haveQty, d.haveUnit)} (інша одиниця)`;
      } else if (d.status === 'partial') {
        rowClass = 'partial';
        statusText = `Є ${formatQty(d.haveQty, d.haveUnit)} · бракує ${formatQty(d.missingQty, d.neededUnit)}`;
      }

      return `
        <li class="ing-row ${rowClass}">
          <div>
            <strong>${escapeHtml(d.name)}</strong>
            <div class="item-sub">Потрібно: ${formatQty(d.neededQty, d.neededUnit)}</div>
          </div>
          <div class="ing-status-tag">${escapeHtml(statusText)}</div>
        </li>
      `;
    })
    .join('');

  const stepsEl = document.getElementById('modalStepsList');
  const steps = Array.isArray(recipe.steps) ? recipe.steps : [];
  document.getElementById('modalStepsSection').classList.toggle('hidden', steps.length === 0);
  stepsEl.innerHTML = steps.map((s) => `<li>${escapeHtml(s)}</li>`).join('');
}

// Custom Recipe Modal
function addDynamicIngredientRow(name = '', qty = 100, unit = 'г') {
  const container = document.getElementById('newRecipeIngredientsContainer');
  const row = document.createElement('div');
  row.className = 'dynamic-ing-row';
  row.innerHTML = `
    <input type="text" class="ing-name" list="commonProductsDatalist" placeholder="Продукт" value="${escapeHtml(name)}" required />
    <input type="number" class="ing-qty" min="0.1" step="any" value="${qty}" required />
    <select class="ing-unit">${AVAILABLE_UNITS.map(
      (u) => `<option value="${u}" ${u === unit ? 'selected' : ''}>${u}</option>`
    ).join('')}</select>
    <button type="button" class="icon-btn remove-ing-row" title="Прибрати">✕</button>
  `;
  row.querySelector('.remove-ing-row').addEventListener('click', () => {
    if (container.children.length > 1) row.remove();
  });
  container.appendChild(row);
}

function openNewRecipeModal() {
  document.getElementById('newRecipeForm').reset();
  const container = document.getElementById('newRecipeIngredientsContainer');
  container.innerHTML = '';
  addDynamicIngredientRow('', 2, 'шт');
  addDynamicIngredientRow('', 100, 'г');
  document.getElementById('newRecipeModal').classList.remove('hidden');
}

function closeNewRecipeModal() {
  document.getElementById('newRecipeModal').classList.add('hidden');
}

// Event Listeners Setup
function setupEventListeners() {
  // Navigation tabs
  document.querySelectorAll('.nav-tab, .mobile-tab').forEach((btn) => {
    btn.addEventListener('click', () => switchTab(btn.dataset.tab));
  });

  // Onboarding shortcuts
  document.getElementById('quickFillAllBtn').addEventListener('click', () => {
    for (const pack of PANTRY_STARTER_PACKS) {
      for (const item of pack.items) {
        state.pantry = mergeItemIntoList(state.pantry, item, { idPrefix: 'pan', defaultChecked: undefined });
      }
    }
    saveState();
    renderAll();
    showToast('Додано базові продукти! Дивіться готові рецепти', 'success');
  });

  document.getElementById('goToPantryBtn').addEventListener('click', () => switchTab('pantry'));

  // Recipe search & filters
  document.getElementById('recipeSearch').addEventListener('input', (e) => {
    recipeSearchQuery = e.target.value;
    renderAll();
  });

  document.getElementById('readinessFilters').addEventListener('click', (e) => {
    const btn = e.target.closest('[data-readiness]');
    if (!btn) return;
    readinessFilter = btn.dataset.readiness;
    document.querySelectorAll('#readinessFilters .chip').forEach((c) => c.classList.remove('active'));
    btn.classList.add('active');
    renderAll();
  });

  document.getElementById('recipeCategoryFilters').addEventListener('click', (e) => {
    const btn = e.target.closest('[data-cat]');
    if (!btn) return;
    recipeCategoryFilter = btn.dataset.cat;
    document.querySelectorAll('#recipeCategoryFilters .chip').forEach((c) => c.classList.remove('active'));
    btn.classList.add('active');
    renderAll();
  });

  // Recipe Grid delegation
  document.getElementById('recipesGrid').addEventListener('click', (e) => {
    const favBtn = e.target.closest('[data-fav-id]');
    if (favBtn) {
      e.stopPropagation();
      toggleFavorite(favBtn.dataset.favId);
      return;
    }

    const quickShopBtn = e.target.closest('[data-quick-shop]');
    if (quickShopBtn) {
      e.stopPropagation();
      const recipe = getAllRecipes().find((r) => r.id === quickShopBtn.dataset.quickShop);
      if (recipe) {
        const res = addMissingToShopping(state, recipe, recipe.servings);
        state = res.state;
        saveState();
        renderAll();
        showToast(`Додано у покупки: ${res.addedCount} поз.`, 'success');
      }
      return;
    }

    const openBtn = e.target.closest('[data-open-recipe]') || e.target.closest('.recipe-card');
    if (openBtn) {
      const id = openBtn.dataset.openRecipe || openBtn.dataset.recipeId;
      if (id) openRecipeModal(id);
    }
  });

  // Family Menu delegation
  document.getElementById('view-menu').addEventListener('click', (e) => {
    const btn = e.target.closest('[data-open-recipe]');
    if (btn) openRecipeModal(btn.dataset.openRecipe);
  });

  // Pantry Auto-fill unit/category when typing known product
  document.getElementById('pantryNameInput').addEventListener('input', (e) => {
    const norm = normalizeName(e.target.value);
    const match = COMMON_PRODUCTS.find((p) => normalizeName(p.name) === norm);
    if (match) {
      document.getElementById('pantryUnitSelect').value = match.unit;
      document.getElementById('pantryQtyInput').value = match.defaultQty;
      document.getElementById('pantryCategorySelect').value = match.category;
    }
  });

  // Pantry Add Form
  document.getElementById('pantryAddForm').addEventListener('submit', (e) => {
    e.preventDefault();
    const nameEl = document.getElementById('pantryNameInput');
    const qtyEl = document.getElementById('pantryQtyInput');
    const unitEl = document.getElementById('pantryUnitSelect');
    const catEl = document.getElementById('pantryCategorySelect');

    const name = nameEl.value.trim();
    const qty = Number(qtyEl.value);
    if (!name || !(qty > 0)) return;

    state.pantry = mergeItemIntoList(
      state.pantry,
      { name, qty, unit: unitEl.value, category: catEl.value },
      { idPrefix: 'pan', defaultChecked: undefined }
    );
    saveState();
    renderAll();
    nameEl.value = '';
    qtyEl.value = 1;
    nameEl.focus();
    showToast(`Додано в комору: ${name}`, 'success');
  });

  // Starter packs
  document.getElementById('starterPackChips').addEventListener('click', (e) => {
    const btn = e.target.closest('[data-pack]');
    if (!btn) return;
    const pack = PANTRY_STARTER_PACKS.find((p) => p.id === btn.dataset.pack);
    if (!pack) return;
    for (const item of pack.items) {
      state.pantry = mergeItemIntoList(state.pantry, item, { idPrefix: 'pan', defaultChecked: undefined });
    }
    saveState();
    renderAll();
    showToast(`Додано набір «${pack.title}»`, 'success');
  });

  // Pantry Filters & List controls
  document.getElementById('pantrySearch').addEventListener('input', (e) => {
    pantrySearchQuery = e.target.value;
    renderPantryList();
  });

  document.getElementById('pantryCategoryFilters').addEventListener('click', (e) => {
    const btn = e.target.closest('[data-pcat]');
    if (!btn) return;
    pantryCategoryFilter = btn.dataset.pcat;
    document.querySelectorAll('#pantryCategoryFilters .chip').forEach((c) => c.classList.remove('active'));
    btn.classList.add('active');
    renderPantryList();
  });

  document.getElementById('pantryList').addEventListener('click', (e) => {
    const stepBtn = e.target.closest('[data-pantry-step]');
    if (stepBtn) {
      const id = stepBtn.dataset.id;
      const dir = Number(stepBtn.dataset.pantryStep);
      const item = state.pantry.find((p) => p.id === id);
      if (!item) return;
      const step = getSmartStep(item.unit);
      const nextQty = roundQty(item.qty + dir * step);
      if (nextQty <= 0) {
        state.pantry = state.pantry.filter((p) => p.id !== id);
        showToast(`${item.name} закінчився у коморі`);
      } else {
        item.qty = nextQty;
      }
      saveState();
      renderAll();
      return;
    }

    const delBtn = e.target.closest('[data-pantry-del]');
    if (delBtn) {
      state.pantry = state.pantry.filter((p) => p.id !== delBtn.dataset.pantryDel);
      saveState();
      renderAll();
      showToast('Продукт видалено з комори');
    }
  });

  // Shopping Add Form
  document.getElementById('shoppingNameInput').addEventListener('input', (e) => {
    const norm = normalizeName(e.target.value);
    const match = COMMON_PRODUCTS.find((p) => normalizeName(p.name) === norm);
    if (match) {
      document.getElementById('shoppingUnitSelect').value = match.unit;
      document.getElementById('shoppingQtyInput').value = match.defaultQty;
    }
  });

  document.getElementById('shoppingAddForm').addEventListener('submit', (e) => {
    e.preventDefault();
    const nameEl = document.getElementById('shoppingNameInput');
    const qtyEl = document.getElementById('shoppingQtyInput');
    const unitEl = document.getElementById('shoppingUnitSelect');

    const name = nameEl.value.trim();
    const qty = Number(qtyEl.value);
    if (!name || !(qty > 0)) return;

    const known = COMMON_PRODUCTS.find((p) => normalizeName(p.name) === normalizeName(name));
    state.shoppingList = mergeItemIntoList(
      state.shoppingList,
      {
        name,
        qty,
        unit: unitEl.value,
        category: known?.category || 'pantry',
      },
      { idPrefix: 'shop', defaultChecked: false }
    );
    saveState();
    renderAll();
    nameEl.value = '';
    qtyEl.value = 1;
    showToast(`Додано у покупки: ${name}`, 'success');
  });

  // Shopping List actions
  document.getElementById('shoppingListContainer').addEventListener('change', (e) => {
    const cb = e.target.closest('[data-shop-check]');
    if (!cb) return;
    const item = state.shoppingList.find((s) => s.id === cb.dataset.shopCheck);
    if (item) {
      item.checked = cb.checked;
      saveState();
      renderAll();
    }
  });

  document.getElementById('shoppingListContainer').addEventListener('click', (e) => {
    const stepBtn = e.target.closest('[data-shop-step]');
    if (stepBtn) {
      const item = state.shoppingList.find((s) => s.id === stepBtn.dataset.id);
      if (!item) return;
      const step = getSmartStep(item.unit);
      const nextQty = roundQty(item.qty + Number(stepBtn.dataset.shopStep) * step);
      if (nextQty <= 0) {
        state.shoppingList = state.shoppingList.filter((s) => s.id !== item.id);
      } else {
        item.qty = nextQty;
      }
      saveState();
      renderAll();
      return;
    }

    const delBtn = e.target.closest('[data-shop-del]');
    if (delBtn) {
      state.shoppingList = state.shoppingList.filter((s) => s.id !== delBtn.dataset.shopDel);
      saveState();
      renderAll();
    }
  });

  document.getElementById('moveCheckedToPantryBtn').addEventListener('click', () => {
    const { state: nextState, movedCount } = moveCheckedToPantry(state);
    state = nextState;
    saveState();
    renderAll();
    showToast(`Перенесено в комору: ${movedCount} продуктів!`, 'success');
  });

  document.getElementById('clearShoppingBtn').addEventListener('click', () => {
    if (state.shoppingList.length === 0) return;
    state.shoppingList = [];
    saveState();
    renderAll();
    showToast('Список покупок очищено');
  });

  document.getElementById('shareShoppingBtn').addEventListener('click', async () => {
    const toBuy = state.shoppingList.filter((i) => !i.checked);
    if (toBuy.length === 0) {
      showToast('Немає активних покупок для надсилання');
      return;
    }
    const text =
      '🛒 Список покупок:\n' +
      toBuy.map((i) => `• ${i.name} — ${formatQty(i.qty, i.unit)}`).join('\n');

    if (navigator.share) {
      try {
        await navigator.share({ title: 'Список покупок', text });
        return;
      } catch {
        // Fallback to clipboard
      }
    }
    try {
      await navigator.clipboard.writeText(text);
      showToast('Список скопійовано в буфер обміну!', 'success');
    } catch {
      showToast('Не вдалося скопіювати список', 'error');
    }
  });

  // Recipe Modal Controls
  document.getElementById('modalCloseBtn').addEventListener('click', closeRecipeModal);
  document.getElementById('recipeModal').addEventListener('click', (e) => {
    if (e.target.id === 'recipeModal') closeRecipeModal();
  });

  document.getElementById('servingsMinusBtn').addEventListener('click', () => {
    if (activeModalServings > 1) {
      activeModalServings -= 1;
      renderRecipeModalContent();
    }
  });

  document.getElementById('servingsPlusBtn').addEventListener('click', () => {
    if (activeModalServings < 20) {
      activeModalServings += 1;
      renderRecipeModalContent();
    }
  });

  document.getElementById('modalFavoriteBtn').addEventListener('click', () => {
    if (activeModalRecipeId) {
      toggleFavorite(activeModalRecipeId);
      renderRecipeModalContent();
    }
  });

  document.getElementById('modalAddMissingOnlyBtn').addEventListener('click', () => {
    const recipe = getAllRecipes().find((r) => r.id === activeModalRecipeId);
    if (!recipe) return;
    const res = addMissingToShopping(state, recipe, activeModalServings);
    state = res.state;
    saveState();
    renderAll();
    closeRecipeModal();
    if (res.addedCount > 0) {
      showToast(`Додано у список покупок: ${res.addedCount} позицій`, 'success');
    } else {
      showToast('Усі інгредієнти вже є вдома!');
    }
  });

  document.getElementById('modalCookBtn').addEventListener('click', () => {
    const recipe = getAllRecipes().find((r) => r.id === activeModalRecipeId);
    if (!recipe) return;

    const addMissing = document.getElementById('optAddMissing').checked;
    const addDepleted = document.getElementById('optAddDepleted').checked;

    const res = cookRecipe(state, recipe, activeModalServings, {
      addMissingToShoppingList: addMissing,
      addDepletedToShoppingList: addDepleted,
    });
    state = res.state;
    saveState();
    renderAll();
    closeRecipeModal();

    let msg = `Приготовано «${recipe.title}»! Списано ${res.deducted.length} прод.`;
    if (res.addedToShoppingCount > 0) {
      msg += ` У покупки додано ${res.addedToShoppingCount}.`;
    }
    showToast(msg, 'success');
  });

  document.getElementById('modalDeleteCustomBtn').addEventListener('click', () => {
    if (!activeModalRecipeId) return;
    state.customRecipes = state.customRecipes.filter((r) => r.id !== activeModalRecipeId);
    state.favoriteIds = state.favoriteIds.filter((id) => id !== activeModalRecipeId);
    saveState();
    renderAll();
    closeRecipeModal();
    showToast('Власний рецепт видалено');
  });

  // New Recipe Modal
  document.getElementById('openNewRecipeBtn').addEventListener('click', openNewRecipeModal);
  document.getElementById('newRecipeCloseBtn').addEventListener('click', closeNewRecipeModal);
  document.getElementById('newRecipeCancelBtn').addEventListener('click', closeNewRecipeModal);
  document.getElementById('newRecipeModal').addEventListener('click', (e) => {
    if (e.target.id === 'newRecipeModal') closeNewRecipeModal();
  });

  document.getElementById('emojiPicker').addEventListener('click', (e) => {
    const btn = e.target.closest('[data-emoji]');
    if (!btn) return;
    selectedCustomEmoji = btn.dataset.emoji;
    document.querySelectorAll('#emojiPicker .emoji-opt').forEach((b) => b.classList.remove('active'));
    btn.classList.add('active');
  });

  document.getElementById('addIngredientRowBtn').addEventListener('click', () => {
    addDynamicIngredientRow('', 100, 'г');
  });

  document.getElementById('newRecipeForm').addEventListener('submit', (e) => {
    e.preventDefault();
    const title = document.getElementById('newRecTitle').value.trim();
    const category = document.getElementById('newRecCategory').value;
    const timeMinutes = Number(document.getElementById('newRecTime').value) || 20;
    const servings = Number(document.getElementById('newRecServings').value) || 2;
    const stepsRaw = document.getElementById('newRecSteps').value
      .split('\n')
      .map((s) => s.trim())
      .filter(Boolean);

    const ingredients = Array.from(document.querySelectorAll('#newRecipeIngredientsContainer .dynamic-ing-row'))
      .map((row) => ({
        name: row.querySelector('.ing-name').value.trim(),
        qty: Number(row.querySelector('.ing-qty').value) || 1,
        unit: row.querySelector('.ing-unit').value,
      }))
      .filter((ing) => ing.name);

    if (!title || ingredients.length === 0) {
      showToast('Додайте назву та хоча б один інгредієнт', 'error');
      return;
    }

    const newRecipe = {
      id: createId('custom-rec'),
      title,
      category,
      timeMinutes,
      servings,
      emoji: selectedCustomEmoji,
      ingredients,
      steps: stepsRaw,
    };

    state.customRecipes.unshift(newRecipe);
    saveState();
    renderAll();
    closeNewRecipeModal();
    showToast(`Рецепт «${title}» збережено!`, 'success');
  });

  // Family Sync Modal
  document.getElementById('openSyncBtn').addEventListener('click', () => {
    document.getElementById('familyCodeInput').value = formatFamilyCode(familyCode);
    updateSyncUI();
    document.getElementById('syncModal').classList.remove('hidden');
  });

  document.getElementById('syncCloseBtn').addEventListener('click', () => {
    document.getElementById('syncModal').classList.add('hidden');
  });

  document.getElementById('syncModal').addEventListener('click', (e) => {
    if (e.target.id === 'syncModal') {
      document.getElementById('syncModal').classList.add('hidden');
    }
  });

  document.getElementById('generateCodeBtn').addEventListener('click', async () => {
    const btn = document.getElementById('generateCodeBtn');
    btn.disabled = true;
    const code = await createCloudFamily();
    btn.disabled = false;
    if (code) document.getElementById('familyCodeInput').value = formatFamilyCode(code);
  });

  document.getElementById('connectSyncBtn').addEventListener('click', async () => {
    const code = normalizeFamilyCode(document.getElementById('familyCodeInput').value);
    if (!code) {
      showToast('Код має формат XXXX-XXXX-XXXX (12 символів)', 'error');
      return;
    }
    // Only remember the code once the server confirms the family exists.
    if ((await pullCloudState(code)) === 'ok') {
      familyCode = code;
      localStorage.setItem(FAMILY_CODE_KEY, familyCode);
      updateSyncUI();
    }
  });

  document.getElementById('disconnectSyncBtn').addEventListener('click', () => {
    familyCode = '';
    localStorage.removeItem(FAMILY_CODE_KEY);
    lastSyncStatus = 'Локальний режим';
    updateSyncUI();
    document.getElementById('syncModal').classList.add('hidden');
    showToast('Увімкнено локальний режим');
  });
}

function toggleFavorite(recipeId) {
  if (state.favoriteIds.includes(recipeId)) {
    state.favoriteIds = state.favoriteIds.filter((id) => id !== recipeId);
    showToast('Прибрано з Сімейного меню');
  } else {
    state.favoriteIds.push(recipeId);
    showToast('Додано в Сімейне меню ⭐', 'success');
  }
  saveState();
  renderAll();
}

// Service Worker
function registerServiceWorker() {
  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('/sw.js').catch(() => {});
  }
}

// Bootstrap
document.addEventListener('DOMContentLoaded', () => {
  initStaticControls();
  setupEventListeners();
  renderAll();
  registerServiceWorker();

  if (familyCode) {
    pullCloudState(familyCode, { silent: true });
  }
});

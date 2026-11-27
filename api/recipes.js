const MEAL_INGREDIENT_MAP = {
  chicken: { id: 'chicken_fillet', pl: 'Pierś z kurczaka', uk: 'Куряче філе', qty: 400, unit: 'g' },
  'chicken breast': { id: 'chicken_fillet', pl: 'Pierś z kurczaka', uk: 'Куряче філе', qty: 400, unit: 'g' },
  'chicken breasts': { id: 'chicken_fillet', pl: 'Pierś z kurczaka', uk: 'Куряче філе', qty: 400, unit: 'g' },
  'minced beef': { id: 'minced_meat', pl: 'Mięso mielone', uk: 'Фарш', qty: 400, unit: 'g' },
  'minced pork': { id: 'minced_meat', pl: 'Mięso mielone', uk: 'Фарш', qty: 400, unit: 'g' },
  pork: { id: 'pork_loin', pl: 'Schab wieprzowy', uk: 'Свинина', qty: 400, unit: 'g' },
  bacon: { id: 'bacon_ham', pl: 'Boczek', uk: 'Бекон', qty: 150, unit: 'g' },
  kielbasa: { id: 'sausage', pl: 'Kiełbasa', uk: 'Ковбаса', qty: 300, unit: 'g' },
  sausages: { id: 'sausage', pl: 'Kiełbasa', uk: 'Ковбаски', qty: 300, unit: 'g' },
  butter: { id: 'butter', pl: 'Masło', uk: 'Вершкове масло', qty: 30, unit: 'g' },
  milk: { id: 'milk', pl: 'Mleko', uk: 'Молоко', qty: 250, unit: 'ml' },
  eggs: { id: 'eggs', pl: 'Jajka', uk: 'Яйця', qty: 2, unit: 'pcs' },
  egg: { id: 'eggs', pl: 'Jajka', uk: 'Яйця', qty: 1, unit: 'pcs' },
  'sour cream': { id: 'sour_cream', pl: 'Śmietana', uk: 'Сметана', qty: 100, unit: 'g' },
  cheese: { id: 'hard_cheese', pl: 'Ser żółty', uk: 'Сир твердий', qty: 80, unit: 'g' },
  parmesan: { id: 'hard_cheese', pl: 'Ser twardy', uk: 'Сир твердий', qty: 60, unit: 'g' },
  mozzarella: { id: 'mozzarella', pl: 'Mozzarella', uk: 'Моцарела', qty: 125, unit: 'g' },
  potatoes: { id: 'potatoes', pl: 'Ziemniaki', uk: 'Картопля', qty: 500, unit: 'g' },
  mushrooms: { id: 'mushrooms', pl: 'Pieczarki', uk: 'Печериці', qty: 300, unit: 'g' },
  onion: { id: 'onion', pl: 'Cebula', uk: 'Цибуля', qty: 1, unit: 'pcs' },
  onions: { id: 'onion', pl: 'Cebula', uk: 'Цибуля', qty: 1, unit: 'pcs' },
  carrots: { id: 'carrot', pl: 'Marchew', uk: 'Морква', qty: 1, unit: 'pcs' },
  carrot: { id: 'carrot', pl: 'Marchew', uk: 'Морква', qty: 1, unit: 'pcs' },
  cabbage: { id: 'cabbage', pl: 'Kapusta', uk: 'Капуста', qty: 400, unit: 'g' },
  beetroot: { id: 'beetroot', pl: 'Buraki', uk: 'Буряк', qty: 2, unit: 'pcs' },
  tomatoes: { id: 'tomatoes', pl: 'Pomidory', uk: 'Помідори', qty: 2, unit: 'pcs' },
  cucumber: { id: 'cucumber', pl: 'Ogórki', uk: 'Огірки', qty: 2, unit: 'pcs' },
  garlic: { id: 'garlic', pl: 'Czosnek', uk: 'Часник', qty: 1, unit: 'pcs' },
  flour: { id: 'flour', pl: 'Mąka pszenna', uk: 'Борошно', qty: 200, unit: 'g' },
  spaghetti: { id: 'pasta', pl: 'Makaron', uk: 'Макарони', qty: 300, unit: 'g' },
  pasta: { id: 'pasta', pl: 'Makaron', uk: 'Макарони', qty: 300, unit: 'g' },
  rice: { id: 'rice', pl: 'Ryż', uk: 'Рис', qty: 250, unit: 'g' },
  'tomato puree': { id: 'tomato_passata', pl: 'Passata pomidorowa', uk: 'Томатна пасата', qty: 200, unit: 'g' },
  'olive oil': { id: 'oil', pl: 'Olej', uk: 'Олія', qty: 20, unit: 'ml' },
  'vegetable oil': { id: 'oil', pl: 'Olej', uk: 'Олія', qty: 20, unit: 'ml' },
};

let cachedMeals = null;
let cachedAt = 0;

function normalizeMeal(m) {
  const ingredients = [];
  const seen = new Set();
  for (let i = 1; i <= 20; i++) {
    const rawIng = (m[`strIngredient${i}`] || '').trim().toLowerCase();
    if (!rawIng) continue;
    const mapped = MEAL_INGREDIENT_MAP[rawIng];
    if (mapped && !seen.has(mapped.id)) {
      seen.add(mapped.id);
      ingredients.push({
        ingredientId: mapped.id,
        namePl: mapped.pl,
        nameUk: mapped.uk,
        quantity: mapped.qty,
        unitCode: mapped.unit,
      });
    }
  }
  if (ingredients.length < 2) return null;

  const steps = String(m.strInstructions || '')
    .split(/\r?\n|\.\s+/)
    .map((s) => s.trim())
    .filter((s) => s.length > 12)
    .slice(0, 6);

  const catRaw = (m.strCategory || '').toLowerCase();
  const categoryId = catRaw.includes('breakfast')
    ? 'breakfast'
    : catRaw.includes('dessert') || catRaw.includes('side')
      ? 'snack'
      : 'lunch';

  return {
    id: `mealdb_${m.idMeal}`,
    titlePl: m.strMeal,
    titleUk: m.strMeal,
    categoryId,
    timeMinutes: 30,
    baseServings: 3,
    emoji: '',
    imageUrl: m.strMealThumb || '',
    ingredients,
    stepsPl: steps,
    stepsUk: steps,
    isCustom: false,
    isFavorite: false,
  };
}

export default async function handler(req, res) {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET, OPTIONS');
  if (req.method === 'OPTIONS') return res.status(200).end();
  if (req.method !== 'GET') return res.status(405).json({ error: 'Method not allowed' });

  try {
    if (cachedMeals && Date.now() - cachedAt < 6 * 3600 * 1000) {
      return res.status(200).json({ source: 'themealdb', recipes: cachedMeals });
    }

    const queries = ['Polish', 'Ukrainian'];
    const ids = new Set();
    for (const area of queries) {
      const r = await fetch(`https://www.themealdb.com/api/json/v1/1/filter.php?a=${area}`, {
        signal: AbortSignal.timeout(4500),
      });
      if (r.ok) {
        const d = await r.json();
        for (const item of (d.meals || []).slice(0, 8)) ids.add(item.idMeal);
      }
    }

    const details = await Promise.all(
      [...ids].slice(0, 12).map(async (id) => {
        const r = await fetch(`https://www.themealdb.com/api/json/v1/1/lookup.php?i=${id}`, {
          signal: AbortSignal.timeout(4500),
        });
        if (!r.ok) return null;
        const d = await r.json();
        return d.meals?.[0] ? normalizeMeal(d.meals[0]) : null;
      })
    );

    const recipes = details.filter(Boolean);
    cachedMeals = recipes;
    cachedAt = Date.now();
    return res.status(200).json({ source: 'themealdb', recipes });
  } catch (err) {
    return res.status(500).json({ error: err.message });
  }
}

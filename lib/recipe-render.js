/**
 * Recipe v2 step text: tokens, and the old text fields generated from structured steps.
 *
 * Step text (textPl / textUk) may hold three tokens:
 *   {i:key}         an ingredient of the recipe (by its key): its name and quantity
 *   {i:key|form}    the same, written in the inflected form the author chose ("cebulę")
 *   {q:1800 ml}     a free quantity (water, stock) that scales with the servings
 *
 * Old app versions only read stepsPl / stepsUk and categoryId, so the content tools
 * (tools/content/pack-lib.mjs, tools/content/build-catalog.mjs) generate them here from
 * `steps` and `courseId`: authors write only the structured form.
 *
 * Pure module, no file access: the vocabulary (content/schema/vocab.json) is passed in by the
 * caller, because lib/ is deployed to Vercel and content/ is not.
 *
 * The Kotlin twin of the parser is pl.spizarnia.app.domain.StepTokens.
 */

/** Unit labels as the app shows them (UnitCode.labelPl / labelUk). */
export const UNIT_LABELS = {
  g: { pl: 'g', uk: 'г' },
  kg: { pl: 'kg', uk: 'кг' },
  ml: { pl: 'ml', uk: 'мл' },
  l: { pl: 'l', uk: 'л' },
  pcs: { pl: 'szt.', uk: 'шт' },
  slice: { pl: 'kromka', uk: 'скиб.' },
  clove: { pl: 'ząbek', uk: 'зубч.' },
  tbsp: { pl: 'łyżka', uk: 'ст. л.' },
  tsp: { pl: 'łyżeczka', uk: 'ч. л.' },
  pack: { pl: 'opak.', uk: 'уп' },
};

const TO_TASTE = { pl: 'do smaku', uk: 'за смаком' };

/** Anything in braces that starts like a token; malformed ones are reported by tokenProblems. */
const TOKEN_RX = /\{([a-z]):([^{}]*)\}/g;
const KEY_RX = /^[a-z0-9_]{1,60}$/;
const QTY_RX = /^(\d+(?:\.\d+)?) ([a-z]+)$/;

/**
 * Splits step text into segments:
 *   { type: 'text', text }
 *   { type: 'ingredient', key, form }      form is '' when the token has none
 *   { type: 'quantity', amount, unit }
 * A malformed token stays a text segment (see tokenProblems).
 */
export function parseStepText(text) {
  const s = String(text ?? '');
  const out = [];
  let last = 0;
  const push = (t) => {
    if (!t) return;
    const prev = out[out.length - 1];
    if (prev && prev.type === 'text') prev.text += t;
    else out.push({ type: 'text', text: t });
  };
  for (const m of s.matchAll(TOKEN_RX)) {
    push(s.slice(last, m.index));
    last = m.index + m[0].length;
    const token = parseToken(m[1], m[2]);
    if (token) out.push(token);
    else push(m[0]);
  }
  push(s.slice(last));
  return out;
}

function parseToken(kind, body) {
  if (kind === 'i') {
    const bar = body.indexOf('|');
    const key = (bar < 0 ? body : body.slice(0, bar)).trim();
    const form = bar < 0 ? '' : body.slice(bar + 1).trim();
    if (!KEY_RX.test(key)) return null;
    if (bar >= 0 && !form) return null;
    return { type: 'ingredient', key, form };
  }
  if (kind === 'q') {
    const m = QTY_RX.exec(body.trim());
    if (!m) return null;
    const amount = Number(m[1]);
    if (!(amount > 0)) return null;
    return { type: 'quantity', amount, unit: m[2] };
  }
  return null;
}

/** Malformed tokens in a text ("{i:}", "{q:abc}", "{x:1}", an unclosed "{i:onion"). */
export function tokenProblems(text) {
  const s = String(text ?? '');
  const problems = [];
  for (const m of s.matchAll(TOKEN_RX)) {
    if (!parseToken(m[1], m[2])) problems.push(`malformed token ${m[0]}`);
  }
  // A brace left over once the well-formed tokens are removed is a typo ("{i:onion" or "i:onion}").
  const rest = s.replace(TOKEN_RX, '');
  if (/[{}]/.test(rest)) problems.push('unbalanced { or } in step text');
  return problems;
}

/**
 * What the PL and UK texts of one step must agree on: the ingredient keys and free quantities,
 * as a sorted list (forms are language-specific and not compared).
 */
export function tokenSignature(text) {
  return parseStepText(text)
    .filter((seg) => seg.type !== 'text')
    .map((seg) => (seg.type === 'ingredient' ? `i:${seg.key}` : `q:${seg.amount} ${seg.unit}`))
    .sort();
}

function round2(v) {
  return Math.round(v * 100) / 100;
}

function decimal(v) {
  const r = round2(v);
  if (Number.isInteger(r)) return String(r);
  return r.toFixed(2).replace(/0+$/, '').replace(/\.$/, '').replace('.', ',');
}

/**
 * Polish counted units agree with the number: [one, fraction, few (2–4), many].
 * Ukrainian labels are abbreviations and do not change.
 */
const PL_UNIT_FORMS = {
  slice: ['kromka', 'kromki', 'kromki', 'kromek'],
  clove: ['ząbek', 'ząbka', 'ząbki', 'ząbków'],
  tbsp: ['łyżka', 'łyżki', 'łyżki', 'łyżek'],
  tsp: ['łyżeczka', 'łyżeczki', 'łyżeczki', 'łyżeczek'],
};

/** The unit label for a quantity: "1 łyżka", "1,5 łyżki", "3 łyżki", "5 łyżek". */
export function unitLabel(unit, qty, lang) {
  const forms = lang === 'pl' ? PL_UNIT_FORMS[unit] : null;
  if (!forms) return UNIT_LABELS[unit]?.[lang] ?? unit;
  const r = round2(qty);
  if (r === 1) return forms[0];
  if (!Number.isInteger(r)) return forms[1];
  const last = r % 10;
  const lastTwo = r % 100;
  return last >= 2 && last <= 4 && !(lastTwo >= 12 && lastTwo <= 14) ? forms[2] : forms[3];
}

/** Same output as the app's KitchenEngine.formatQty: "2 szt.", "1,5 l", "250 г" (Polish counted units agree). */
export function formatQuantity(qty, unit, lang) {
  const r = round2(qty);
  const label = (u) => (u === unit ? unitLabel(u, r, lang) : UNIT_LABELS[u]?.[lang] ?? u);
  if (unit === 'ml' && r >= 1000 && r % 100 === 0) return `${decimal(r / 1000)} ${label('l')}`;
  if (unit === 'g' && r >= 1000 && r % 100 === 0) return `${decimal(r / 1000)} ${label('kg')}`;
  return `${decimal(r)} ${label(unit)}`;
}

/** The key a step uses for an ingredient: its own `key`, else its ingredientId. */
export function ingredientKey(ing) {
  return (ing?.key ? String(ing.key) : '') || String(ing?.ingredientId ?? '');
}

function lowerFirst(s) {
  return s ? s.charAt(0).toLocaleLowerCase() + s.slice(1) : s;
}

/**
 * Renders one step text with base quantities: "Podsmaż {i:onion|cebulę}" → "Podsmaż cebulę (2 szt.)".
 * The quantity is the ingredient's quantity × the step's `part` for it (1 if the step does not list it).
 * `part: 0` is a mention of a product measured in another step: the name alone, no amount.
 */
export function renderStepText(text, recipe, step, lang) {
  const byKey = new Map((recipe?.ingredients || []).map((ing) => [ingredientKey(ing), ing]));
  const parts = new Map((step?.uses || []).map((u) => [String(u?.key ?? ''), Number(u?.part ?? 1)]));
  const segments = parseStepText(text);
  return segments
    .map((seg, i) => {
      if (seg.type === 'text') return seg.text;
      if (seg.type === 'quantity') return formatQuantity(seg.amount, seg.unit, lang);
      const ing = byKey.get(seg.key);
      if (!ing) return seg.form || seg.key;
      const name = lang === 'pl' ? ing.namePl || ing.nameUk : ing.nameUk || ing.namePl;
      const atStart = i === 0 || (segments[i - 1].type === 'text' && /[.!?]\s*$/.test(segments[i - 1].text));
      const label = seg.form || (atStart ? name : lowerFirst(name));
      if (parts.get(seg.key) === 0) return label;
      if (ing.scaling === 'to_taste') return `${label} (${TO_TASTE[lang]})`;
      const part = parts.has(seg.key) && parts.get(seg.key) > 0 ? parts.get(seg.key) : 1;
      return `${label} (${formatQuantity(Number(ing.quantity) * part, ing.unitCode, lang)})`;
    })
    .join('')
    .replace(/[ \t]+/g, ' ')
    .trim();
}

/** "15 minut", "8–10 min", "2 godziny", "30 хвилин", "1 год", "45 s". */
export const DURATION_RX =
  /\d+(?:[.,]\d+)?\s*(?:[-–]\s*\d+(?:[.,]\d+)?\s*)?(?:min|godz|sek|хв|год|сек|(?:h|s|с)(?!\p{L}))/iu;

/** "6 min 30 s" / "6 хв 30 с" for a duration that is not a whole number of minutes. */
function mixedDuration(sec, lang) {
  const m = Math.floor(sec / 60);
  const s = sec % 60;
  const [mu, su] = lang === 'pl' ? ['min', 's'] : ['хв', 'с'];
  if (m === 0) return `${s} ${su}`;
  return s === 0 ? `${m} ${mu}` : `${m} ${mu} ${s} ${su}`;
}

/**
 * "10 min", "8–10 min", "1–2 godz.", "90–120 хв": one unit that fits both ends; durations that are not whole
 * minutes read as "6 min 30 s" instead of "390 s".
 */
function durationLabel(timer, lang) {
  const min = Number(timer.minSec);
  const max = Math.max(min, Number(timer.maxSec ?? timer.minSec));
  if (min % 60 !== 0 || max % 60 !== 0) {
    if (max < 60) return max > min ? `${min}–${max} ${lang === 'pl' ? 's' : 'с'}` : `${min} ${lang === 'pl' ? 's' : 'с'}`;
    return max > min ? `${mixedDuration(min, lang)} – ${mixedDuration(max, lang)}` : mixedDuration(min, lang);
  }
  const [div, u] =
    min % 3600 === 0 && max % 3600 === 0
      ? [3600, lang === 'pl' ? 'godz.' : 'год']
      : [60, lang === 'pl' ? 'min' : 'хв'];
  return max > min ? `${min / div}–${max / div} ${u}` : `${min / div} ${u}`;
}

function sentence(s) {
  const t = String(s ?? '').trim();
  if (!t) return '';
  const up = t.charAt(0).toLocaleUpperCase() + t.slice(1);
  return /[.!?…]$/.test(up) ? up : `${up}.`;
}

/**
 * The old text form of one structured step, for apps that only read stepsPl / stepsUk:
 * the rendered text, then the timer and oven setting when the text does not say them, then the cue.
 */
export function legacyStepText(step, recipe, lang) {
  const raw = lang === 'pl' ? step?.textPl : step?.textUk;
  let out = renderStepText(raw, recipe, step, lang);
  const extras = [];
  if (step?.oven && Number(step.oven.celsius) > 0 && !/\d\s*°/.test(out)) extras.push(`${Number(step.oven.celsius)}°C`);
  if (step?.timer && Number(step.timer.minSec) > 0 && !DURATION_RX.test(out)) extras.push(durationLabel(step.timer, lang));
  if (extras.length) {
    // "czosnek (1 ząbek) – 6 min." rather than a second pair of brackets right after a quantity.
    out = out.replace(/[.!]?$/, (end) =>
      /\)$/.test(out.slice(0, out.length - end.length)) ? ` – ${extras.join(', ')}${end}` : ` (${extras.join(', ')})${end}`
    );
  }
  const cue = lang === 'pl' ? step?.cuePl : step?.cueUk;
  if (cue) out = `${sentence(out)} ${sentence(cue)}`;
  return out;
}

/**
 * courseId → the old categoryId (breakfast | soup | lunch | snack), or '' if unknown. Sandwiches
 * (toasts, wraps, shawarma, zapiekanka) are eaten at any time of day, so their old category follows
 * mealTimes: breakfast first, then lunch, then snack, then dinner (counted as lunch).
 */
export function categoryForCourse(courseId, vocab, mealTimes = []) {
  const course = (vocab?.courses || []).find((c) => c.id === courseId);
  if (!course) return '';
  if (courseId === 'sandwich' && Array.isArray(mealTimes) && mealTimes.length > 0) {
    if (mealTimes.includes('breakfast') || mealTimes.includes('second_breakfast')) return 'breakfast';
    if (mealTimes.includes('lunch')) return 'lunch';
    if (mealTimes.includes('snack')) return 'snack';
    if (mealTimes.includes('dinner')) return 'lunch';
  }
  return course.categoryId;
}

/**
 * Returns the recipe with the old fields generated from the new ones: categoryId from courseId,
 * stepsPl / stepsUk from steps. A recipe with neither is returned as it is (same object), so
 * v1 recipes and their key order never change.
 */
export function withGeneratedFields(recipe, vocab) {
  if (!recipe || typeof recipe !== 'object') return recipe;
  const hasSteps = Array.isArray(recipe.steps) && recipe.steps.length > 0;
  const category = recipe.courseId ? categoryForCourse(recipe.courseId, vocab, recipe.mealTimes) : '';
  if (!hasSteps && !category) return recipe;
  const out = { ...recipe };
  if (category) out.categoryId = category;
  if (hasSteps) {
    out.stepsPl = recipe.steps.map((s) => legacyStepText(s, recipe, 'pl'));
    out.stepsUk = recipe.steps.map((s) => legacyStepText(s, recipe, 'uk'));
  }
  return out;
}

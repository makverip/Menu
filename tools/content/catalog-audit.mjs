#!/usr/bin/env node
/**
 * Read-only audit of the recipe catalog (plan stage 0c, section A5). No network, no dependencies.
 *
 *   node tools/content/catalog-audit.mjs [--out report.md] [--catalog dir] [--pack file]
 *        [--dish-list file] [--assets dir] [--kotlin dir] [--limit N]
 *
 * Inputs (all optional on disk; a missing input produces a note in the matching section):
 *   content/catalog/*.json                 built-in recipes, one object per file (files starting with "_" are skipped)
 *   content/recipes.json                   pack overrides / additions / removals
 *   content/research/dish-list.csv         research list (PL/UK names, synonyms, courseId, cuisineId, score, tier)
 *   android/app/src/main/assets/recipes/   photos + CREDITS.json
 *   android/app/src/main/kotlin/.../data/  SeedCatalog.kt + ExtendedCatalog*.kt (canonical ingredient ids)
 *
 * The report is Markdown on stdout, or a file with --out. Nothing in the repo is modified.
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');

// ---------------------------------------------------------------------------------------------
// Taxonomy and targets (plan A3 / A4)
// ---------------------------------------------------------------------------------------------

const COURSES = ['breakfast', 'sandwich', 'soup', 'main', 'side', 'salad', 'snack', 'dessert', 'baking', 'drink', 'sauce'];
const CUISINES = ['ukrainian', 'polish', 'italian', 'asian', 'mexican', 'mediterranean', 'georgian', 'home_classic'];
const MEAL_TIMES = ['breakfast', 'second_breakfast', 'lunch', 'dinner', 'snack'];
/** courseId -> [wave 1, wave 2] */
const TARGETS = {
  breakfast: [35, 50], sandwich: [25, 45], soup: [35, 55], main: [105, 160], side: [20, 35], salad: [25, 40],
  snack: [15, 30], dessert: [15, 30], baking: [15, 40], drink: [8, 15], sauce: [2, 10],
};
/** Old category -> course. The reverse mapping in A3 is ambiguous, so this is the best guess ("derived"). */
const LEGACY_TO_COURSE = { breakfast: 'breakfast', soup: 'soup', lunch: 'main', snack: 'snack' };
const CUISINE_SHARES = 'polish ~40%, ukrainian ~25%, all other cuisines together ~35%';
const GOAL_QUICK = 35; // % of recipes <= 20 min
const GOAL_FEW_STEPS = 20; // % of recipes with 1-3 steps

// ---------------------------------------------------------------------------------------------
// CLI
// ---------------------------------------------------------------------------------------------

function parseArgs(argv) {
  const o = {
    catalog: path.join(ROOT, 'content', 'catalog'),
    pack: path.join(ROOT, 'content', 'recipes.json'),
    dishList: path.join(ROOT, 'content', 'research', 'dish-list.csv'),
    assets: path.join(ROOT, 'android', 'app', 'src', 'main', 'assets', 'recipes'),
    kotlin: path.join(ROOT, 'android', 'app', 'src', 'main', 'kotlin', 'pl', 'spizarnia', 'app', 'data'),
    out: '',
    limit: 40,
    help: false,
  };
  const keys = { '--catalog': 'catalog', '--pack': 'pack', '--dish-list': 'dishList', '--assets': 'assets', '--kotlin': 'kotlin', '--out': 'out', '--limit': 'limit' };
  for (let i = 0; i < argv.length; i++) {
    let a = argv[i];
    if (a === '-h' || a === '--help') { o.help = true; continue; }
    let val;
    const eq = a.indexOf('=');
    if (a.startsWith('--') && eq > 0) { val = a.slice(eq + 1); a = a.slice(0, eq); }
    const key = keys[a];
    if (!key) throw new Error(`Unknown option: ${argv[i]}`);
    if (val === undefined) {
      val = argv[++i];
      if (val === undefined) throw new Error(`Missing value for ${a}`);
    }
    o[key] = key === 'limit' ? Math.max(1, parseInt(val, 10) || 40) : path.resolve(val);
  }
  return o;
}

const USAGE = `Usage: node tools/content/catalog-audit.mjs [options]
  --out <file>        write the Markdown report to a file instead of stdout
  --catalog <dir>     built-in recipes (default content/catalog)
  --pack <file>       pack recipes (default content/recipes.json)
  --dish-list <file>  research list (default content/research/dish-list.csv)
  --assets <dir>      recipe photos + CREDITS.json (default android/app/src/main/assets/recipes)
  --kotlin <dir>      directory with SeedCatalog.kt / ExtendedCatalog*.kt (default android/.../data)
  --limit <n>         max items listed per offender list (default 40)`;

// ---------------------------------------------------------------------------------------------
// Text helpers
// ---------------------------------------------------------------------------------------------

const FOLD = { 'ł': 'l', 'đ': 'd', 'ø': 'o', 'ß': 'ss', 'ё': 'е' };

/** Lowercase and strip Polish/Ukrainian diacritics (ą->a, ł->l, й->и, ї->і ...). */
export function fold(s) {
  return String(s ?? '')
    .toLowerCase()
    .replace(/[łđøßё]/g, (c) => FOLD[c])
    .normalize('NFD')
    .replace(/\p{M}/gu, '');
}

/** Folded text with every run of non-letters/digits collapsed to one space. */
export function norm(s) {
  return fold(s).replace(/['’ʼ`]/g, '').replace(/[^\p{L}\p{N}]+/gu, ' ').trim();
}

const STOPWORDS = new Set(['z', 'ze', 'w', 'we', 'na', 'do', 'po', 'i', 'a', 'oraz', 'od', 'dla', 'bez', 'pod', 'u', 'по', 'на', 'до', 'в', 'у', 'з', 'із', 'зі', 'і', 'та', 'й', 'для', 'без', 'від', 'с', 'и']);
/** Single-word dish names that are too generic to count a longer recipe title as "covering" them. */
const GENERIC_STEMS = new Set(['zupa', 'salatka', 'ciasto', 'kanapka', 'sos', 'surowka', 'napoj', 'danie', 'kasza', 'makaron', 'суп', 'салат', 'соус', 'напій', 'каша', 'пиріг'].map((w) => fold(w).slice(0, 5)));

function titleTokens(s) {
  const out = new Set();
  for (const t of norm(s).split(' ')) {
    if (t.length > 1 && !STOPWORDS.has(t)) out.add(t.slice(0, 5));
  }
  return out;
}

/** Similarity 0..1 between a dish name and a recipe title (equality, containment, then Jaccard on 5-letter stems). */
export function nameSimilarity(dish, title) {
  const nd = norm(dish);
  const nt = norm(title);
  if (!nd || !nt) return 0;
  if (nd === nt) return 1;
  const a = titleTokens(dish);
  const b = titleTokens(title);
  if (!a.size || !b.size) return 0;
  let inter = 0;
  for (const t of a) if (b.has(t)) inter++;
  const jacc = inter / (a.size + b.size - inter);
  const dishInTitle = inter === a.size && !(a.size === 1 && GENERIC_STEMS.has([...a][0]));
  const titleInDish = inter === b.size && b.size >= 2;
  if (dishInTitle) return Math.max(jacc, 0.9);
  if (titleInDish) return Math.max(jacc, 0.85);
  return jacc;
}

const COVERED_AT = 0.6;
const CLOSE_AT = 0.34;

const esc = (v) => String(v ?? '').replace(/\|/g, '\\|').replace(/\r?\n/g, ' ');
const pct = (n, d) => (d ? `${Math.round((100 * n) / d)}%` : '-');

function table(headers, rows) {
  const lines = [`| ${headers.map(esc).join(' | ')} |`, `|${headers.map(() => '---').join('|')}|`];
  for (const r of rows) lines.push(`| ${r.map(esc).join(' | ')} |`);
  return lines;
}

function listCapped(items, limit, fmt = (x) => x) {
  const shown = items.slice(0, limit).map((x) => `- ${fmt(x)}`);
  if (items.length > limit) shown.push(`- ... and ${items.length - limit} more`);
  return shown;
}

// ---------------------------------------------------------------------------------------------
// CSV
// ---------------------------------------------------------------------------------------------

/** Quoted-CSV parser (RFC 4180 style, "" escapes, CRLF/LF, BOM, "," or ";" delimiter). Returns string[][]. */
export function parseCsv(text) {
  text = String(text).replace(/^﻿/, '');
  const first = text.split(/\r?\n/, 1)[0] || '';
  const delim = first.split(';').length > first.split(',').length ? ';' : ',';
  const rows = [];
  let row = [];
  let cell = '';
  let quoted = false;
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (quoted) {
      if (c === '"') {
        if (text[i + 1] === '"') { cell += '"'; i++; } else quoted = false;
      } else cell += c;
    } else if (c === '"' && cell === '') {
      quoted = true;
    } else if (c === delim) {
      row.push(cell); cell = '';
    } else if (c === '\n' || c === '\r') {
      if (c === '\r' && text[i + 1] === '\n') i++;
      row.push(cell); cell = '';
      rows.push(row); row = [];
    } else cell += c;
  }
  if (cell !== '' || row.length) { row.push(cell); rows.push(row); }
  return rows.filter((r) => r.some((x) => x.trim() !== ''));
}

const HEADER_ALIASES = {
  pl: ['titlepl', 'namepl', 'plname', 'pl', 'dishpl', 'polish', 'namepolish', 'nazwa', 'name', 'dish', 'dishname'],
  uk: ['titleuk', 'nameuk', 'ukname', 'uk', 'ua', 'dishuk', 'ukrainian', 'nameukrainian'],
  course: ['courseid', 'course'],
  cuisine: ['cuisineid', 'cuisine'],
  score: ['score', 'popularity', 'ball'],
  tier: ['tier'],
  recipe: ['recipeid', 'recipe'],
};

export function parseDishList(text) {
  const rows = parseCsv(text);
  if (!rows.length) return { dishes: [], headers: [], problem: 'the file is empty' };
  const headers = rows[0].map((h) => h.trim());
  const keyed = headers.map((h) => fold(h).replace(/[^a-z0-9]/g, ''));
  const col = (names) => keyed.findIndex((k) => names.includes(k));
  const idx = {};
  for (const [k, names] of Object.entries(HEADER_ALIASES)) idx[k] = col(names);
  const synCols = keyed.map((k, i) => (k.startsWith('synonym') || k.startsWith('alias') ? i : -1)).filter((i) => i >= 0);
  if (idx.pl < 0 && idx.uk < 0) return { dishes: [], headers, problem: `no Polish/Ukrainian name column found (headers: ${headers.join(', ')})` };
  const dishes = [];
  for (const r of rows.slice(1)) {
    const get = (i) => (i >= 0 && r[i] !== undefined ? r[i].trim() : '');
    const synonyms = synCols.flatMap((i) => (r[i] || '').split(/[;|]/)).map((s) => s.trim()).filter(Boolean);
    const score = parseFloat(get(idx.score).replace(',', '.'));
    dishes.push({
      pl: get(idx.pl), uk: get(idx.uk), synonyms,
      courseId: get(idx.course), cuisineId: get(idx.cuisine),
      score: Number.isFinite(score) ? score : 0,
      tier: get(idx.tier).toLowerCase(),
      recipeId: get(idx.recipe),
    });
  }
  return { dishes, headers, problem: '' };
}

// ---------------------------------------------------------------------------------------------
// Loading
// ---------------------------------------------------------------------------------------------

function readJson(file) {
  return JSON.parse(fs.readFileSync(file, 'utf8').replace(/^﻿/, ''));
}

function loadCatalog(dir) {
  const res = { dir, exists: fs.existsSync(dir), recipes: [], problems: [] };
  if (!res.exists) return res;
  const files = fs.readdirSync(dir).filter((f) => f.endsWith('.json') && !f.startsWith('_')).sort();
  for (const f of files) {
    try {
      const j = readJson(path.join(dir, f));
      if (!j || typeof j !== 'object' || Array.isArray(j)) { res.problems.push(`${f}: expected one recipe object`); continue; }
      if (typeof j.id !== 'string' || !j.id) { res.problems.push(`${f}: missing "id"`); j.id = path.basename(f, '.json'); }
      res.recipes.push({ r: j, file: f, source: 'catalog' });
    } catch (e) {
      res.problems.push(`${f}: ${e.message}`);
    }
  }
  return res;
}

function loadPack(file) {
  const res = { file, exists: fs.existsSync(file), recipes: [], removed: [], photoOverrides: [], problems: [] };
  if (!res.exists) return res;
  try {
    const j = readJson(file);
    for (const r of Array.isArray(j.recipes) ? j.recipes : []) {
      if (r && typeof r === 'object') res.recipes.push({ r, file: path.basename(file), source: 'pack' });
    }
    res.removed = Array.isArray(j.removedRecipeIds) ? j.removedRecipeIds : [];
    res.photoOverrides = Array.isArray(j.photoOverrides) ? j.photoOverrides : [];
  } catch (e) {
    res.problems.push(`${path.basename(file)}: ${e.message}`);
  }
  return res;
}

/** Pulls every canonical ingredient id out of the Kotlin catalog sources. */
export function extractIngredientIds(kotlinDir) {
  const res = { dir: kotlinDir, files: [], ids: new Set(), declared: 0, reliable: true, notes: [] };
  if (!fs.existsSync(kotlinDir)) { res.reliable = false; res.notes.push(`directory not found: ${kotlinDir}`); return res; }
  const files = fs.readdirSync(kotlinDir).filter((f) => f === 'SeedCatalog.kt' || /^ExtendedCatalog.*\.kt$/.test(f)).sort();
  for (const f of files) {
    const src = fs.readFileSync(path.join(kotlinDir, f), 'utf8');
    const calls = (src.match(/CanonicalIngredient\s*\(/g) || []).length;
    const ids = [...src.matchAll(/CanonicalIngredient\s*\(\s*"([^"]+)"/g)].map((m) => m[1]);
    res.declared += calls;
    ids.forEach((id) => res.ids.add(id));
    res.files.push({ file: f, calls, ids: ids.length });
    if (calls !== ids.length) {
      res.reliable = false;
      res.notes.push(`${f}: ${calls} "CanonicalIngredient(" call(s) but ${ids.length} literal id(s) matched`);
    }
  }
  if (!files.length) { res.reliable = false; res.notes.push('no SeedCatalog.kt / ExtendedCatalog*.kt files found'); }
  return res;
}

// ---------------------------------------------------------------------------------------------
// Recipe analysis
// ---------------------------------------------------------------------------------------------

// A duration written as a number ("10 minut", "2–3 godz.") or in words ("godzinę", "pół godziny", "kilka
// minut", "kwadrans", "na noc", "dobę"; Ukrainian alike). Structured (v2) steps keep their time in `timer`,
// so their text rarely says it: the count below is about text, the timer checks are about steps.
const DURATION_RX = new RegExp(
  '(?<![\\p{L}\\d])\\d+(?:[.,]\\d+)?(?:\\s*[–\\-]\\s*\\d+(?:[.,]\\d+)?)?\\s*' +
  '(?:minut\\p{L}*|min|godz\\p{L}*|h|sek\\p{L}*|хвилин\\p{L}*|хв|годин\\p{L}*|год|секунд\\p{L}*|сек)(?!\\p{L})',
  'iu',
);
const DURATION_WORDS_RX = new RegExp(
  '(?<!\\p{L})(?:(?:pół|półtorej|kilka|kilku|kilkanaście|kilkunastu|parę|paru|kilkadziesiąt|пів|півтори|кілька|кількох|декілька|кільканадцять)\\s+' +
  '(?:minut\\p{L}*|godzin\\p{L}*|хвилин\\p{L}*|годин\\p{L}*)|godzinę|kwadrans\\p{L}*|dob[ęy]|' +
  '(?:na|przez)\\s+noc|годину|добу|на\\s+ніч|через\\s+ніч)(?!\\p{L})',
  'iu',
);

const hasDuration = (text) => DURATION_RX.test(String(text ?? '')) || DURATION_WORDS_RX.test(String(text ?? ''));

// Actions that are mostly waiting: such a structured step needs a timer, or the cook has no idea how long.
const WAIT_ACTIONS = new Set(['bake', 'roast', 'simmer', 'stew', 'rest', 'cool', 'soak', 'marinate', 'freeze', 'proof']);

function textSteps(r, lang) {
  const legacy = r[`steps${lang}`];
  if (Array.isArray(legacy) && legacy.length) return legacy.map((s) => String(s ?? ''));
  if (Array.isArray(r.steps)) return r.steps.map((s) => String(s?.[`text${lang}`] ?? ''));
  return [];
}

const structuredSteps = (r) => (Array.isArray(r.steps) ? r.steps.filter((s) => s && typeof s === 'object') : []);
const stepCount = (r) => structuredSteps(r).length || textSteps(r, 'Pl').length;

/** [courseId, derived?] */
function courseOf(r) {
  if (typeof r.courseId === 'string' && r.courseId) return [r.courseId, false];
  const c = LEGACY_TO_COURSE[r.categoryId];
  return c ? [c, true] : ['(unknown)', true];
}

/** First two significant tokens of a Polish ingredient name -> short stems that should show up in the steps. */
function ingredientStems(namePl) {
  const toks = norm(namePl).split(' ').filter((t) => t.length >= 3 && !STOPWORDS.has(t)).slice(0, 2);
  return toks.map((t) => (t.length >= 7 ? t.slice(0, 5) : t.length >= 5 ? t.slice(0, 4) : t.length === 4 ? t.slice(0, 3) : t));
}

function isIngredientMentioned(ing, normPlSteps, usedKeys) {
  const keys = [ing.key, ing.ingredientId].filter(Boolean);
  if (keys.some((k) => usedKeys.has(k))) return true;
  const stems = ingredientStems(ing.namePl);
  if (!stems.length) return true; // nothing to test against
  return stems.some((s) => (` ${normPlSteps}`).includes(` ${s}`));
}

function usedKeysOf(r) {
  const used = new Set();
  for (const s of structuredSteps(r)) {
    for (const u of Array.isArray(s.uses) ? s.uses : []) if (u?.key) used.add(u.key);
    for (const lang of ['textPl', 'textUk']) {
      for (const m of String(s[lang] ?? '').matchAll(/\{i:([^}|]+)/g)) used.add(m[1].trim());
    }
  }
  return used;
}

function loadCredits(assetsDir) {
  const f = path.join(assetsDir, 'CREDITS.json');
  if (!fs.existsSync(f)) return { exists: false, assets: new Set() };
  try {
    const j = readJson(f);
    return { exists: true, assets: new Set((Array.isArray(j) ? j : []).map((c) => c?.asset).filter(Boolean)) };
  } catch (e) {
    return { exists: true, assets: new Set(), error: e.message };
  }
}

function analyze(entry, ctx) {
  const { r } = entry;
  const q = { missingImage: '', missingCredit: '', stepRange: '', plUkDiff: '', durationNoTimer: '', waitNoTimer: '', unmentioned: [] };
  const plSteps = textSteps(r, 'Pl');
  const ukSteps = textSteps(r, 'Uk');
  const n = stepCount(r);

  if (n < 2 || n > 15) q.stepRange = `${n} step(s)`;
  if (plSteps.length !== ukSteps.length) q.plUkDiff = `PL ${plSteps.length} vs UK ${ukSteps.length}`;

  const structured = structuredSteps(r);
  if (structured.length) {
    // Washing is not timed, whatever its text says (the same in lib/recipe-validate.js).
    const bad = structured.filter((s) => !s.timer && s.action !== 'wash' && (hasDuration(s.textPl) || hasDuration(s.textUk)));
    if (bad.length) q.durationNoTimer = `${bad.length} of ${structured.length} structured step(s) mention a duration without a timer`;
    const waits = structured.filter((s) => !s.timer && WAIT_ACTIONS.has(s.action));
    if (waits.length) q.waitNoTimer = waits.map((s) => `${s.id} ${s.action}`).join(', ');
  } else if ([...plSteps, ...ukSteps].some(hasDuration)) {
    q.durationNoTimer = 'no structured steps; text mentions a duration';
  }

  const normPl = norm(plSteps.join(' ') + ' ' + structured.map((s) => s.textPl ?? '').join(' '));
  const used = usedKeysOf(r);
  for (const ing of Array.isArray(r.ingredients) ? r.ingredients : []) {
    if (!ing || ing.optional === true) continue;
    if (!isIngredientMentioned(ing, normPl, used)) q.unmentioned.push(ing.namePl || ing.ingredientId || '?');
  }

  // Photo
  // A pack recipe that replaces a built-in one without its own photo keeps the built-in image.
  const inherited = entry.source === 'pack' && !r.photo && !r.imageUrl ? ctx.builtIn.get(r.id) : null;
  const url = typeof r.imageUrl === 'string' && r.imageUrl ? r.imageUrl : typeof inherited?.imageUrl === 'string' ? inherited.imageUrl : '';
  const photoOverride = ctx.photoOverrideIds.has(r.id);
  if (url.startsWith('asset:///')) {
    const rel = url.slice('asset:///'.length); // recipes/<file>
    const file = path.join(ctx.assetsDir, rel.replace(/^recipes\//, ''));
    const alt = path.join(ctx.catalogDir, 'photos', path.basename(rel));
    if (!fs.existsSync(file) && !fs.existsSync(alt)) q.missingImage = `${rel} not found`;
    else if (ctx.credits.exists && !ctx.credits.assets.has(rel)) q.missingCredit = `${rel} has no CREDITS.json entry`;
  } else if (/^https?:\/\//.test(url)) {
    // external image: nothing to verify offline
  } else if (typeof r.photo === 'string' && r.photo) {
    const rel = r.photo;
    if (!fs.existsSync(path.join(ctx.packDir, rel))) q.missingImage = `${rel} not found next to the pack`;
    if (!r.photoCredit) q.missingCredit = `${rel} has no photoCredit`;
  } else if (!photoOverride) {
    q.missingImage = 'no imageUrl / photo';
  }
  return q;
}

// ---------------------------------------------------------------------------------------------
// Report
// ---------------------------------------------------------------------------------------------

export function buildReport(opts) {
  const catalog = loadCatalog(opts.catalog);
  const pack = loadPack(opts.pack);
  const credits = loadCredits(opts.assets);
  const kt = extractIngredientIds(opts.kotlin);
  const out = [];
  const L = (...lines) => out.push(...lines);

  // Effective recipe set: built-in, minus removed, with pack entries replacing or adding.
  const builtInIds = new Set(catalog.recipes.map((e) => e.r.id));
  const dupes = catalog.recipes.map((e) => e.r.id).filter((id, i, a) => a.indexOf(id) !== i);
  const overrides = pack.recipes.filter((e) => builtInIds.has(e.r.id)).map((e) => e.r.id);
  const additions = pack.recipes.filter((e) => !builtInIds.has(e.r.id));
  const effective = new Map();
  for (const e of catalog.recipes) effective.set(e.r.id, e);
  for (const id of pack.removed) effective.delete(id);
  for (const e of pack.recipes) effective.set(e.r.id, e);
  const all = [...effective.values()].sort((a, b) => String(a.r.id).localeCompare(String(b.r.id)));
  const total = all.length;
  const tag = (e) => (e.source === 'pack' ? `${e.r.id} (pack)` : e.r.id);

  // ---- header
  L('# Catalog audit', '');
  L(`Generated at: ${new Date().toISOString()}`, '');
  L(...table(['Metric', 'Count'], [
    ['Built-in recipes (content/catalog)', catalog.exists ? catalog.recipes.length : '0 (directory missing)'],
    ['Pack recipes (content/recipes.json)', pack.exists ? pack.recipes.length : '0 (file missing)'],
    ['  of which override a built-in id', overrides.length],
    ['  of which are new additions', additions.length],
    ['Pack removedRecipeIds', pack.removed.length],
    ['Pack photoOverrides', pack.photoOverrides.length],
    ['Effective recipes (built-in - removed + pack)', total],
    ['Recipes with schema 2 / structured steps', all.filter((e) => structuredSteps(e.r).length).length],
  ]), '');
  if (overrides.length) L(`Pack overrides built-in ids: ${overrides.join(', ')}`, '');
  const loadProblems = [...catalog.problems, ...pack.problems, ...dupes.map((d) => `duplicate built-in id: ${d}`)];
  if (loadProblems.length) L('Load problems:', ...loadProblems.map((p) => `- ${p}`), '');
  if (!catalog.exists) L(`> Note: built-in catalog directory not found (${path.relative(ROOT, catalog.dir) || catalog.dir}); reporting pack recipes only.`, '');

  // ---- 1. coverage
  L('## 1. Coverage of the research list', '');
  if (!fs.existsSync(opts.dishList)) {
    L(`Skipped: research list not found (${path.relative(ROOT, opts.dishList) || opts.dishList}). It is produced by the research stage.`, '');
  } else {
    const parsed = parseDishList(fs.readFileSync(opts.dishList, 'utf8'));
    if (parsed.problem) {
      L(`Skipped: could not use the research list: ${parsed.problem}.`, '');
    } else {
      const titles = all.map((e) => ({ id: e.r.id, names: [e.r.titlePl, e.r.titleUk].filter(Boolean) }));
      const rated = parsed.dishes.map((d) => {
        // the list's own recipe_id is the answer when it names a recipe the app has
        if (d.recipeId && effective.has(d.recipeId)) return { ...d, best: { score: 1, id: d.recipeId, title: '' }, covered: true };
        const dishNames = [d.pl, d.uk, ...d.synonyms].filter(Boolean);
        let best = { score: 0, id: '', title: '' };
        for (const t of titles) {
          for (const dn of dishNames) for (const tn of t.names) {
            const s = nameSimilarity(dn, tn);
            if (s > best.score) best = { score: s, id: t.id, title: tn };
          }
        }
        return { ...d, best, covered: best.score >= COVERED_AT };
      });
      L(`Research list: ${parsed.dishes.length} dishes. A dish is covered when its recipe_id names an effective recipe, or else by name: after lowercasing and stripping diacritics, equality, containment of all word stems (first 5 letters) or Jaccard overlap >= ${COVERED_AT}.`, '');
      const tiers = ['core', 'common', 'niche'];
      L(...table(['Tier', 'Dishes', 'Covered', 'Missing', 'Coverage'], tiers.map((t) => {
        const ds = rated.filter((d) => d.tier === t);
        const cov = ds.filter((d) => d.covered).length;
        return [t, ds.length, cov, ds.length - cov, pct(cov, ds.length)];
      })), '');
      const untiered = rated.filter((d) => !tiers.includes(d.tier)).length;
      if (untiered) L(`${untiered} dish(es) have an empty or unknown tier and are ignored.`, '');
      const missing = rated.filter((d) => (d.tier === 'core' || d.tier === 'common') && !d.covered).sort((a, b) => b.score - a.score || a.pl.localeCompare(b.pl));
      if (!missing.length) L('No core/common dish is missing.', '');
      else {
        const shown = missing.slice(0, Math.max(opts.limit, 60));
        L(`Missing core/common dishes, by score (${shown.length} of ${missing.length} shown):`, '');
        L(...table(['Score', 'Tier', 'PL', 'UK', 'courseId', 'cuisineId', 'Closest recipe (not counted)'], shown.map((d) => [
          d.score, d.tier, d.pl, d.uk, d.courseId, d.cuisineId,
          d.best.score >= CLOSE_AT ? `${d.best.id} (${d.best.score.toFixed(2)})` : '',
        ])), '');
      }

      // where the list can fill the gaps: recipes now vs wave 1, and the uncovered core/common dishes per course
      const recipesNow = (c) => all.filter((e) => courseOf(e.r)[0] === c).length;
      const uncovered = (c, tier) => rated.filter((d) => d.courseId === c && d.tier === tier && !d.covered).length;
      const knownCourse = new Set(COURSES);
      const strays = rated.filter((d) => !knownCourse.has(d.courseId) && (d.tier === 'core' || d.tier === 'common') && !d.covered);
      const gapRows = COURSES.map((c) => {
        const n = recipesNow(c);
        return [c, n, TARGETS[c][0], Math.max(0, TARGETS[c][0] - n), uncovered(c, 'core'), uncovered(c, 'common')];
      });
      if (strays.length) {
        gapRows.push(['(other / empty courseId)', '-', '-', '-', strays.filter((d) => d.tier === 'core').length, strays.filter((d) => d.tier === 'common').length]);
      }
      const colSum = (i) => gapRows.reduce((a, r) => a + (Number.isFinite(r[i]) ? r[i] : 0), 0);
      gapRows.push(['**total**', colSum(1), colSum(2), colSum(3), colSum(4), colSum(5)]);
      L('Where the list can fill the gaps (recipes now = effective recipes per course, derived from categoryId where there is no courseId; deficit = wave 1 target minus recipes now; uncovered = core/common dishes of the list that no recipe covers yet):', '');
      L(...table(['courseId', 'Recipes now', 'Wave 1 target', 'Deficit', 'Uncovered core', 'Uncovered common'], gapRows), '');
    }
  }

  // ---- 2. course x cuisine
  L('## 2. courseId x cuisineId', '');
  const withCourse = all.map((e) => ({ e, course: courseOf(e.r)[0], derived: courseOf(e.r)[1], cuisine: e.r.cuisineId || '(none)' }));
  const derivedCount = withCourse.filter((x) => x.derived).length;
  if (derivedCount) {
    L(`${derivedCount} of ${total} recipes have no courseId; it is derived from categoryId (breakfast->breakfast, soup->soup, lunch->main, snack->snack). Counts marked "derived" are approximate: sandwich, side, salad, dessert, baking, drink and sauce cannot be derived.`, '');
  }
  const knownCuisines = new Set(CUISINES);
  const extraCuisines = [...new Set(withCourse.map((x) => x.cuisine).filter((c) => !knownCuisines.has(c)))].sort();
  const cuisineCols = [...CUISINES, ...extraCuisines];
  const extraCourses = [...new Set(withCourse.map((x) => x.course).filter((c) => !COURSES.includes(c)))].sort();
  const courseRows = [...COURSES, ...extraCourses];
  const counts = (course) => withCourse.filter((x) => x.course === course);
  const gaps = COURSES.map((c) => ({ c, n: counts(c).length, w1: TARGETS[c][0], w2: TARGETS[c][1] }))
    .map((g) => ({ ...g, g1: Math.max(0, g.w1 - g.n), g2: Math.max(0, g.w2 - g.n) }));
  const worst = new Set(gaps.filter((g) => g.g1 > 0).sort((a, b) => b.g1 - a.g1).slice(0, 3).map((g) => g.c));
  const matrix = courseRows.map((c) => {
    const rows = counts(c);
    const t = TARGETS[c];
    const flag = worst.has(c) ? ' (!)' : '';
    return [
      worst.has(c) ? `**${c}**${flag}` : c,
      ...cuisineCols.map((cu) => rows.filter((x) => x.cuisine === cu).length || '.'),
      rows.length,
      rows.filter((x) => x.derived).length || '.',
      t ? t[0] : '-', t ? signed(rows.length - t[0]) : '-',
      t ? t[1] : '-', t ? signed(rows.length - t[1]) : '-',
    ];
  });
  const sum = (f) => withCourse.filter(f).length;
  matrix.push([
    '**total**', ...cuisineCols.map((cu) => sum((x) => x.cuisine === cu)), total, derivedCount || '.',
    Object.values(TARGETS).reduce((a, t) => a + t[0], 0), signed(total - Object.values(TARGETS).reduce((a, t) => a + t[0], 0)),
    Object.values(TARGETS).reduce((a, t) => a + t[1], 0), signed(total - Object.values(TARGETS).reduce((a, t) => a + t[1], 0)),
  ]);
  L(...table(['courseId', ...cuisineCols, 'Total', 'of which derived', 'Wave 1', 'vs wave 1', 'Wave 2', 'vs wave 2'], matrix), '');
  const shortfalls = gaps.filter((g) => g.g1 > 0).sort((a, b) => b.g1 - a.g1);
  if (shortfalls.length) {
    L('Biggest shortfalls against wave 1 (marked (!) above are the top 3):');
    L(...shortfalls.map((g) => `- ${g.c}: ${g.n} / ${g.w1} (missing ${g.g1}); wave 2 needs ${g.g2} more`), '');
  } else L('All courses meet their wave 1 targets.', '');
  L(`Cuisine shares (orientation, not a quota: ${CUISINE_SHARES}):`, '');
  L(...table(['cuisineId', 'Recipes', 'Share'], cuisineCols.map((cu) => {
    const n = sum((x) => x.cuisine === cu);
    return [cu, n, pct(n, total)];
  })), '');

  // ---- 3. meal times, time, difficulty, goals
  L('## 3. Meal times, time, difficulty, simplicity', '');
  const anyMeal = all.some((e) => Array.isArray(e.r.mealTimes) && e.r.mealTimes.length);
  if (!anyMeal) {
    L('courseId x mealTimes: no mealTimes yet (no recipe has the field).', '');
  } else {
    const mealCols = [...MEAL_TIMES, ...new Set(all.flatMap((e) => e.r.mealTimes || []).filter((m) => !MEAL_TIMES.includes(m)))];
    L('courseId x mealTimes (a recipe counts once per meal time it lists):', '');
    L(...table(['courseId', ...mealCols, '(none)'], courseRows.map((c) => {
      const rows = counts(c);
      return [c,
        ...mealCols.map((m) => rows.filter((x) => (x.e.r.mealTimes || []).includes(m)).length || '.'),
        rows.filter((x) => !(x.e.r.mealTimes || []).length).length || '.'];
    })), '');
  }
  const time = (e) => (Number.isFinite(e.r.timeMinutes) ? e.r.timeMinutes : NaN);
  const buckets = [['<= 15 min', (m) => m <= 15], ['16-30 min', (m) => m > 15 && m <= 30], ['31-45 min', (m) => m > 30 && m <= 45], ['> 45 min', (m) => m > 45]];
  L('Total time (timeMinutes):', '');
  L(...table(['Bucket', 'Recipes', 'Share'], [
    ...buckets.map(([name, f]) => { const n = all.filter((e) => Number.isFinite(time(e)) && f(time(e))).length; return [name, n, pct(n, total)]; }),
    ['unknown', all.filter((e) => !Number.isFinite(time(e))).length, ''],
  ]), '');
  L('Difficulty:', '');
  L(...table(['difficulty', 'Recipes', 'Share'], [1, 2, 3].map((d) => {
    const n = all.filter((e) => e.r.difficulty === d).length;
    return [d, n, pct(n, total)];
  }).concat([['unset', all.filter((e) => ![1, 2, 3].includes(e.r.difficulty)).length, '']])), '');
  const quick = all.filter((e) => Number.isFinite(time(e)) && time(e) <= 20).length;
  const few = all.filter((e) => { const n = stepCount(e.r); return n >= 1 && n <= 3; }).length;
  const share = (n) => (total ? (100 * n) / total : 0);
  L('Goals (plan A4):', '');
  L(...table(['Goal', 'Now', 'Target', 'Status'], [
    ['Recipes <= 20 min', `${quick} (${pct(quick, total)})`, `>= ${GOAL_QUICK}%`, share(quick) >= GOAL_QUICK ? 'met' : `short by ${Math.max(0, Math.ceil((GOAL_QUICK / 100) * total - quick))}`],
    ['Recipes with 1-3 steps', `${few} (${pct(few, total)})`, `>= ${GOAL_FEW_STEPS}%`, share(few) >= GOAL_FEW_STEPS ? 'met' : `short by ${Math.max(0, Math.ceil((GOAL_FEW_STEPS / 100) * total - few))}`],
  ]), '');

  // ---- 4. pantry placeholder
  L('## 4. Pantry readiness (READY/ALMOST per meal)', '');
  L('Not computed here: this section is produced by a Kotlin unit test (it runs `KitchenEngine.evaluateRecipe` against the reference pantries) in a later step.', '');

  // ---- 5. data quality
  L('## 5. Data quality', '');
  const ctx = {
    assetsDir: opts.assets, catalogDir: opts.catalog, packDir: path.dirname(opts.pack), credits,
    builtIn: new Map(catalog.recipes.map((e) => [e.r.id, e.r])),
    photoOverrideIds: new Set(pack.photoOverrides.map((o) => o?.recipeId).filter(Boolean)),
  };
  const analysed = all.map((e) => ({ e, q: analyze(e, ctx) }));
  const checks = [
    ['Fewer than 2 or more than 15 steps', (a) => a.q.stepRange, (a) => a.q.stepRange],
    ['PL and UK step counts differ', (a) => a.q.plUkDiff, (a) => a.q.plUkDiff],
    ['Step text mentions a duration but no structured timer', (a) => a.q.durationNoTimer, (a) => a.q.durationNoTimer],
    ['Waiting step (bake, simmer, rest, cool, soak, marinate…) without a timer', (a) => a.q.waitNoTimer, (a) => a.q.waitNoTimer],
    ['Ingredient not mentioned in any step', (a) => a.q.unmentioned.length, (a) => a.q.unmentioned.join(', ')],
    ['imageUrl / photo file missing', (a) => a.q.missingImage, (a) => a.q.missingImage],
    [credits.exists ? 'Photo credit missing' : 'Photo credit missing (skipped: no CREDITS.json)', (a) => a.q.missingCredit, (a) => a.q.missingCredit],
  ];
  L(...table(['Check', 'Recipes affected', 'Share'], checks.map(([name, test]) => {
    const n = analysed.filter(test).length;
    return [name, n, pct(n, total)];
  })), '');
  if (!credits.exists) L(`CREDITS.json not found in ${path.relative(ROOT, opts.assets) || opts.assets}; credit check skipped for asset photos.`, '');
  if (credits.error) L(`CREDITS.json could not be parsed: ${credits.error}`, '');
  const noSteps = all.filter((e) => !structuredSteps(e.r).length).length;
  L(`Recipes without structured steps (no \`steps\`): ${noSteps} of ${total}.`, '');
  const durationSteps = all.reduce((n, e) => n + textSteps(e.r, 'Pl').filter(hasDuration).length, 0);
  const allPlSteps = all.reduce((n, e) => n + textSteps(e.r, 'Pl').length, 0);
  const allStructured = all.flatMap((e) => structuredSteps(e.r));
  const timed = allStructured.filter((s) => s.timer).length;
  L(`Polish step texts that state a duration in numbers or words: ${durationSteps} of ${allPlSteps}. ` +
    'Structured steps keep their time in `timer`, not in the text, so a low number here is expected.', '');
  L(`Structured steps with a timer: ${timed} of ${allStructured.length}.`, '');
  for (const [name, test, fmt] of checks) {
    const bad = analysed.filter(test);
    if (!bad.length) continue;
    L(`### ${name} (${bad.length})`, '', ...listCapped(bad, opts.limit, (a) => `${tag(a.e)}: ${fmt(a)}`), '');
  }

  // ---- 6. ingredient gaps
  L('## 6. Ingredient catalog gaps', '');
  L(`Canonical ids extracted from ${kt.files.map((f) => `${f.file} (${f.ids})`).join(', ') || 'no files'}: ${kt.ids.size} unique.`, '');
  if (!kt.reliable || kt.ids.size === 0) {
    L('', `> Warning: ingredient id extraction looks unreliable (${kt.notes.join('; ') || 'no ids found'}); the gap list below may be wrong.`);
  }
  L('');
  const used = new Map();
  const noId = [];
  for (const e of all) {
    for (const ing of Array.isArray(e.r.ingredients) ? e.r.ingredients : []) {
      const id = ing?.ingredientId;
      if (!id) { noId.push(`${tag(e)}: ${ing?.namePl || '?'}`); continue; }
      if (!kt.ids.has(id)) {
        if (!used.has(id)) used.set(id, { names: new Set(), recipes: [] });
        const u = used.get(id);
        u.names.add(ing.namePl || id);
        if (!u.recipes.includes(tag(e))) u.recipes.push(tag(e));
      }
    }
  }
  if (!used.size) L('Every recipe ingredientId exists in the Kotlin catalog.', '');
  else {
    const rows = [...used.entries()].sort((a, b) => b[1].recipes.length - a[1].recipes.length || a[0].localeCompare(b[0]));
    L(`Ingredient ids used by recipes but absent from the catalog (${rows.length}):`, '');
    L(...table(['ingredientId', 'namePl', 'Recipes', 'Used in'], rows.slice(0, Math.max(opts.limit, 60)).map(([id, u]) => [
      id, [...u.names].join(' / '), u.recipes.length, u.recipes.slice(0, 4).join(', ') + (u.recipes.length > 4 ? ', ...' : ''),
    ])), '');
    if (rows.length > Math.max(opts.limit, 60)) L(`... and ${rows.length - Math.max(opts.limit, 60)} more.`, '');
  }
  if (noId.length) L(`Ingredients without an ingredientId (${noId.length}):`, '', ...listCapped(noId, opts.limit), '');

  return out.join('\n').replace(/\n{3,}/g, '\n\n').trimEnd() + '\n';
}

function signed(n) {
  return n > 0 ? `+${n}` : String(n);
}

// ---------------------------------------------------------------------------------------------

function main() {
  let opts;
  try {
    opts = parseArgs(process.argv.slice(2));
  } catch (e) {
    console.error(`${e.message}\n\n${USAGE}`);
    process.exit(2);
  }
  if (opts.help) { console.log(USAGE); return; }
  const report = buildReport(opts);
  if (opts.out) {
    fs.mkdirSync(path.dirname(opts.out), { recursive: true });
    fs.writeFileSync(opts.out, report, 'utf8');
    console.error(`Wrote ${opts.out}`);
  } else {
    process.stdout.write(report);
  }
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) main();

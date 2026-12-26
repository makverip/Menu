import { randomBytes } from 'node:crypto';
import { defaultRedis, inBatches, isDeviceBlocked, sanitizeEan } from './_lib/catalog-store.js';
import { networkKey, parseStored, setCors, textRejectionReason, verifyDeviceEnvelope, withinLimit } from './_lib/security.js';
import { allowCaller, createMemoryLimiter } from '../lib/request-guard.js';
import { recipeTexts, validateRecipeFields } from '../lib/recipe-validate.js';

/**
 * Change requests from the app ("this photo is wrong", "fix this recipe", "add a dish") and
 * recipes users offer for everyone.
 *
 * POST /api/suggestions        signed envelope, payload: { kind, recipeId?, ean?, text, lang?, ts }
 *                              or { kind: 'recipe_submission', recipe, consent: true, text?, lang?, ts }
 * GET  /api/suggestions?ids=   status of up to 20 recipe submissions:
 *                              { statuses: { [id]: { status: pending|accepted|rejected, packRecipeId? } } }
 *
 * Nothing here reaches other phones by itself. Text goes to the moderation queue (/admin.html);
 * an offered recipe becomes a pull request only when the moderator opens one, and phones get it
 * only after that pull request is merged and the signed content pack is rebuilt. Photos are never
 * uploaded by users: the moderator picks a licensed photo for the pack.
 */

export const KINDS = new Set(['recipe_photo', 'recipe_fix', 'new_recipe', 'report', 'barcode', 'other', 'recipe_submission']);
export const STATUS_KEY = 'suggestion_status';
export const SUGGESTION_ID_RX = /^s_[a-z0-9_]{4,40}$/;
const DAY = 60 * 60 * 24;
/**
 * Texts and offered recipes wait in lists of their own. A full list of texts loses its oldest one; a
 * full list of recipes takes no new ones, because each author waits for an answer.
 */
export const QUEUES = { text: 'suggestions:ids', recipe: 'suggestions:recipe_ids' };
const MAX_STORED = { text: 2000, recipe: 500 };
/** A day, from one network. Recipes have a number of their own, so one place cannot fill their list. */
const PER_NETWORK = { all: 40, recipe: 10 };
/** A recipe with 40 ingredients and 30 steps in two languages fits; a vote needs far less. */
const MAX_PAYLOAD = 24000;
const MAX_STATUS_IDS = 20;

export function sanitizeSuggestion(p) {
  const kind = KINDS.has(p?.kind) ? p.kind : '';
  if (!kind) return null;
  const text = String(p?.text || '').replace(/\r/g, '').replace(/[ \t]+/g, ' ').trim().slice(0, 1000);
  if (kind !== 'recipe_submission' && text.length < 3) return null;
  const recipeId = /^[a-zA-Z0-9_-]{2,60}$/.test(String(p?.recipeId || '')) ? p.recipeId : '';
  const ean = sanitizeEan(p?.ean);
  const lang = ['uk', 'pl', 'en'].includes(p?.lang) ? p.lang : '';
  return { kind, text, recipeId, ean, lang };
}

/** The pack id a submission would get: stable, so a re-opened pull request reuses it. */
export function packRecipeIdFor(suggestionId) {
  return `community_${suggestionId.slice(2)}`.slice(0, 60);
}

/**
 * An offered recipe in content-pack shape, checked by the same rules as the pack itself.
 * Returns { recipe } or { errors }. A title or steps sent in one language fill the other,
 * so the moderator only has to translate.
 */
export function sanitizeSubmittedRecipe(r, packRecipeId) {
  if (!r || typeof r !== 'object') return { errors: ['recipe: missing'] };
  const titlePl = typeof r.titlePl === 'string' && r.titlePl.trim() ? r.titlePl : r.titleUk;
  const titleUk = typeof r.titleUk === 'string' && r.titleUk.trim() ? r.titleUk : r.titlePl;
  const stepsPl = Array.isArray(r.stepsPl) && r.stepsPl.length ? r.stepsPl : r.stepsUk;
  const stepsUk = Array.isArray(r.stepsUk) && r.stepsUk.length ? r.stepsUk : r.stepsPl;
  const errors = [];
  const recipe = validateRecipeFields(
    {
      id: packRecipeId,
      titlePl,
      titleUk,
      categoryId: r.categoryId,
      cuisineId: r.cuisineId,
      timeMinutes: r.timeMinutes,
      baseServings: r.baseServings,
      emoji: r.emoji,
      ingredients: Array.isArray(r.ingredients) ? r.ingredients : [],
      stepsPl,
      stepsUk,
    },
    'recipe',
    errors,
  );
  if (errors.length) return { errors };
  for (const t of recipeTexts(recipe)) {
    const reason = textRejectionReason(t);
    if (reason) return { errors: [`recipe: text rejected (${reason})`], reason };
  }
  delete recipe.photo;
  delete recipe.photoCredit;
  return { recipe };
}

export async function setSubmissionStatus(redis, id, status) {
  await redis.hset(STATUS_KEY, { [id]: JSON.stringify(status) });
}

async function readStatuses(redis, query) {
  const ids = String(query?.ids || '')
    .split(',')
    .map((s) => s.trim())
    .filter((s) => SUGGESTION_ID_RX.test(s))
    .slice(0, MAX_STATUS_IDS);
  const statuses = {};
  await inBatches(ids, MAX_STATUS_IDS, async (id) => {
    const s = parseStored(await redis.hget(STATUS_KEY, id));
    if (!s?.status) return;
    statuses[id] = s.packRecipeId ? { status: s.status, packRecipeId: s.packRecipeId } : { status: s.status };
  });
  return statuses;
}

export function createSuggestionsHandler(getRedis = defaultRedis, now = () => Date.now(), limiter = createMemoryLimiter(60)) {
  return async function handler(req, res) {
    setCors(res, 'GET, POST, OPTIONS');
    if (req.method === 'OPTIONS') return res.status(200).end();
    if (req.method !== 'POST' && req.method !== 'GET') return res.status(405).json({ error: 'Method not allowed' });
    if (!allowCaller(limiter, req, res)) return;

    const redis = getRedis();
    if (!redis) return res.status(503).json({ error: 'Suggestions are not configured' });

    try {
      if (req.method === 'GET') return res.status(200).json({ statuses: await readStatuses(redis, req.query) });

      const env = verifyDeviceEnvelope(req.body, now(), MAX_PAYLOAD);
      if (env.error) return res.status(401).json({ error: env.error });
      const s = sanitizeSuggestion(env.payload);
      if (!s) return res.status(400).json({ error: 'Invalid suggestion' });
      // Text-only kinds stay small, as before; only a whole recipe needs the larger envelope.
      if (s.kind !== 'recipe_submission' && req.body.payload.length > 4000) {
        return res.status(400).json({ error: 'Invalid suggestion' });
      }
      if (s.text) {
        const rejected = textRejectionReason(s.text);
        if (rejected) return res.status(422).json({ error: 'Text rejected', reason: rejected });
      }

      const id = `s_${now().toString(36)}_${randomBytes(4).toString('hex')}`;
      let recipe = null;
      if (s.kind === 'recipe_submission') {
        if (env.payload.consent !== true) return res.status(400).json({ error: 'Consent required' });
        const checked = sanitizeSubmittedRecipe(env.payload.recipe, packRecipeIdFor(id));
        if (checked.reason) return res.status(422).json({ error: 'Text rejected', reason: checked.reason });
        if (checked.errors) return res.status(400).json({ error: 'Invalid recipe', details: checked.errors.slice(0, 10) });
        recipe = checked.recipe;
      }

      // Read only: a suggestion does not make a phone known to the barcode votes, which limit new phones.
      if (await isDeviceBlocked(redis, env.deviceId)) return res.status(403).json({ error: 'Device blocked' });
      // 429 is what the app answers with "try tomorrow".
      if (recipe && (await redis.lrange(QUEUES.recipe, MAX_STORED.recipe - 1, MAX_STORED.recipe - 1))?.length) {
        return res.status(429).json({ error: 'Too many recipes are waiting' });
      }
      const net = networkKey(req);
      const day = new Date(now()).toISOString().slice(0, 10);
      if (!(await withinLimit(redis, `rl:sdev:${env.deviceId}:${day}`, 10, DAY))) {
        return res.status(429).json({ error: 'Too many suggestions' });
      }
      if (!(await withinLimit(redis, `rl:snet:${net}:${day}`, PER_NETWORK.all, DAY))) {
        return res.status(429).json({ error: 'Too many suggestions' });
      }
      if (recipe && !(await withinLimit(redis, `rl:srnet:${net}:${day}`, PER_NETWORK.recipe, DAY))) {
        return res.status(429).json({ error: 'Too many suggestions' });
      }

      const stored = { ...s, id, deviceId: env.deviceId, createdAt: now(), ...(recipe ? { recipe } : {}) };
      if (recipe && !stored.text) stored.text = recipe.titleUk;
      await redis.hset('suggestions', { [id]: JSON.stringify(stored) });
      if (recipe) {
        await setSubmissionStatus(redis, id, { status: 'pending', ts: now() });
        await redis.lpush(QUEUES.recipe, id);
      } else {
        await redis.lpush(QUEUES.text, id);
        const overflow = await redis.lrange(QUEUES.text, MAX_STORED.text, -1);
        if (overflow?.length) {
          await redis.ltrim(QUEUES.text, 0, MAX_STORED.text - 1);
          await redis.hdel('suggestions', ...overflow);
        }
      }
      return res.status(200).json({ ok: true, id });
    } catch {
      return res.status(500).json({ error: 'Suggestion error' });
    }
  };
}

export default createSuggestionsHandler();

// Shared logic for the family sync API (/api/family and /api/family/create).
//
// Security model: a family code is a bearer secret. Codes are generated
// server-side only (crypto-random, ~59 bits of entropy), clients can never
// choose their own, and writes are only accepted for codes that already exist.
// Requests are limited per family, and more loosely per address, because one address can be a whole
// home or a mobile operator's customers. Neither the address nor the code is stored for that.
//
// Concurrency: a family holds two documents, each with its own revision number.
//   main    — pantry + shopping list   (kitchen_family:<code>, max 300 KB)
//   recipes — the family's own recipes (kitchen_family_recipes:<code>, max 300 KB)
// A client sends the revision it last saw (`baseRev`); a write against an older
// revision is refused with 409 and the current document, so the client merges
// and retries instead of silently overwriting another phone's changes. A write
// without `baseRev` is refused.
//
// Anybody who knows the code can delete the family (DELETE /api/family). The phones keep their own
// copies and learn from the 404 that the family is gone.

import { randomInt } from 'node:crypto';
import { Redis } from '@upstash/redis';
import { Ratelimit } from '@upstash/ratelimit';
import { redisCredentials } from './redis-env.js';
import { callerAddress, clientIp, createMemoryLimiter, errorForLog, limitInOrder, limitKey, sendTooMany } from './request-guard.js';

export { clientIp };

// Unambiguous uppercase alphabet: no 0/O, 1/I/L.
export const CODE_ALPHABET = '23456789ABCDEFGHJKMNPQRSTUVWXYZ';
export const CODE_LENGTH = 12;
export const MAX_STATE_BYTES = 300 * 1024;
export const MAX_RECIPES_BYTES = 300 * 1024;
export const KEY_PREFIX = 'kitchen_family:';
export const REV_PREFIX = 'kitchen_family_rev:';
export const RECIPES_PREFIX = 'kitchen_family_recipes:';
export const RECIPES_REV_PREFIX = 'kitchen_family_recipes_rev:';

/**
 * Compare-and-set for one document, atomic on the Redis side.
 * KEYS: doc, rev, family (the main doc, which must exist).
 * ARGV: json, baseRev.
 * Returns {1, newRev} on success, {0, currentRev, currentJson} on a stale
 * baseRev, {-1} when the family does not exist.
 */
export const CAS_SCRIPT = `
if redis.call('EXISTS', KEYS[3]) == 0 then return {-1} end
local cur = tonumber(redis.call('GET', KEYS[2]) or '0')
if tonumber(ARGV[2]) ~= cur then
  return {0, cur, redis.call('GET', KEYS[1]) or ''}
end
redis.call('SET', KEYS[1], ARGV[1])
return {1, redis.call('INCR', KEYS[2])}
`;

const CODE_RE = new RegExp(`^[${CODE_ALPHABET}]{${CODE_LENGTH}}$`);
const STATE_ARRAY_FIELDS = ['pantry', 'shoppingList', 'customRecipes', 'favoriteIds', 'history'];
const DOCS = {
  main: { prefix: KEY_PREFIX, revPrefix: REV_PREFIX, maxBytes: MAX_STATE_BYTES },
  recipes: { prefix: RECIPES_PREFIX, revPrefix: RECIPES_REV_PREFIX, maxBytes: MAX_RECIPES_BYTES },
};
const MAX_CREATE_ATTEMPTS = 5;

export function generateFamilyCode() {
  let out = '';
  for (let i = 0; i < CODE_LENGTH; i++) {
    out += CODE_ALPHABET[randomInt(CODE_ALPHABET.length)];
  }
  return out;
}

/**
 * Normalizes user input ("abcd-efgh-jkmn", "ABCD EFGH JKMN") to the canonical
 * 12-character form. Returns null if the result is not a valid code.
 */
export function normalizeFamilyCode(raw) {
  if (typeof raw !== 'string') return null;
  const cleaned = raw.toUpperCase().replace(/[\s-]/g, '');
  return CODE_RE.test(cleaned) ? cleaned : null;
}

function setCors(res, methods) {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', `${methods}, OPTIONS`);
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type, X-Family-Code, X-Family-Revs');
  res.setHeader('Cache-Control', 'no-store');
}

/**
 * Validates and serializes a client-supplied state object.
 * Returns { payload, json } or { status, error }.
 */
export function prepareState(state) {
  if (!state || typeof state !== 'object' || Array.isArray(state)) {
    return { status: 400, error: 'Invalid state format' };
  }
  for (const field of STATE_ARRAY_FIELDS) {
    if (state[field] !== undefined && !Array.isArray(state[field])) {
      return { status: 400, error: `state.${field} must be an array` };
    }
  }
  const payload = { ...state, updatedAt: new Date().toISOString() };
  const json = JSON.stringify(payload);
  if (Buffer.byteLength(json, 'utf8') > MAX_STATE_BYTES) {
    return { status: 413, error: `State is too large (max ${MAX_STATE_BYTES / 1024} KB)` };
  }
  return { payload, json };
}

/**
 * Validates the recipes document ({ recipes: [...] }). Every recipe needs a
 * string id, which is what clients merge on.
 */
export function prepareRecipes(state) {
  if (!state || typeof state !== 'object' || Array.isArray(state) || !Array.isArray(state.recipes)) {
    return { status: 400, error: 'state.recipes must be an array' };
  }
  if (!state.recipes.every((r) => r && typeof r === 'object' && typeof r.id === 'string' && r.id)) {
    return { status: 400, error: 'Every recipe needs an id' };
  }
  const payload = { recipes: state.recipes, updatedAt: new Date().toISOString() };
  const json = JSON.stringify(payload);
  if (Buffer.byteLength(json, 'utf8') > MAX_RECIPES_BYTES) {
    return { status: 413, error: 'Recipes are too large (max 300 KB)' };
  }
  return { payload, json };
}

function bodyTooLarge(req, maxBytes = MAX_STATE_BYTES) {
  const len = Number(req.headers?.['content-length']);
  // Allow a little headroom for the JSON envelope around `state`.
  return Number.isFinite(len) && len > maxBytes + 1024;
}

/** Upstash parses JSON values on read; a plain client returns the string. */
function asObject(raw) {
  if (raw === null || raw === undefined || raw === '') return null;
  if (typeof raw === 'string') {
    try {
      return JSON.parse(raw);
    } catch {
      return null;
    }
  }
  return typeof raw === 'object' ? raw : null;
}

function asRev(raw) {
  const n = Number(raw ?? 0);
  return Number.isFinite(n) && n >= 0 ? n : 0;
}

/** "5,3" → { main: 5, recipes: 3 }; anything else → null. */
export function parseKnownRevs(raw) {
  if (typeof raw !== 'string') return null;
  const parts = raw.split(',').map((p) => p.trim());
  if (parts.length !== 2 || !parts.every((p) => /^\d{1,15}$/.test(p))) return null;
  return { main: Number(parts[0]), recipes: Number(parts[1]) };
}

function parseBaseRev(raw) {
  if (raw === undefined || raw === null) return null;
  const n = Number(raw);
  return Number.isInteger(n) && n >= 0 ? String(n) : null;
}

async function enforceLimit(limiter, value, res) {
  if (!limiter) return true;
  const { success, reset } = await limiter.limit(limitKey(value));
  if (success) return true;
  sendTooMany(res, reset);
  return false;
}

let shared = null;

/** One set per server instance, so the limiters remember whom they have already refused. */
export function defaultDeps() {
  if (shared) return shared;
  const creds = redisCredentials();
  if (!creds) return { redis: null };
  const { url, token } = creds;
  const redis = new Redis({ url, token });
  shared = {
    redis,
    // Every phone of a family polls once a minute and saves a second after each change.
    // Each limit is counted in this instance's memory first, so a flood stops before the database.
    familyLimiter: limitInOrder(
      createMemoryLimiter(120),
      new Ratelimit({
        redis,
        limiter: Ratelimit.slidingWindow(120, '1 m'),
        prefix: 'ratelimit:family',
      })
    ),
    addressLimiter: createMemoryLimiter(300),
    // Creating families is rarer; cap it harder to stop key-space spam.
    createLimiter: limitInOrder(
      createMemoryLimiter(10, 60 * 60_000),
      new Ratelimit({
        redis,
        limiter: Ratelimit.slidingWindow(10, '1 h'),
        prefix: 'ratelimit:family-create',
      })
    ),
  };
  return shared;
}

function notConfigured(res) {
  return res.status(503).json({
    error: 'Cloud sync is not configured (missing Upstash Redis environment variables)',
  });
}

/** GET / PUT / DELETE /api/family — code is passed in the X-Family-Code header. */
export function createFamilyHandler(getDeps = defaultDeps) {
  return async function familyHandler(req, res) {
    setCors(res, 'GET, PUT, DELETE');
    if (req.method === 'OPTIONS') return res.status(204).end();
    if (!['GET', 'PUT', 'DELETE'].includes(req.method)) {
      return res.status(405).json({ error: 'Method not allowed' });
    }

    const { redis, familyLimiter, addressLimiter } = getDeps();
    if (!redis) return notConfigured(res);

    try {
      if (!(await enforceLimit(addressLimiter, callerAddress(req), res))) return;
      const code = normalizeFamilyCode(req.headers?.['x-family-code']);
      if (!code) {
        return res.status(400).json({ error: 'Missing or invalid family code' });
      }
      if (!(await enforceLimit(familyLimiter, code, res))) return;
      const key = KEY_PREFIX + code;

      if (req.method === 'DELETE') {
        const removed = await redis.del(key, REV_PREFIX + code, RECIPES_PREFIX + code, RECIPES_REV_PREFIX + code);
        if (!removed) return res.status(404).json({ found: false, error: 'Family not found' });
        return res.status(200).json({ deleted: true });
      }

      if (req.method === 'GET') {
        const known = parseKnownRevs(req.headers?.['x-family-revs']);
        // A family that exists has a revision of 1 or more; 0 has to be looked up in full.
        if (known && known.main > 0) {
          // Cheap poll: two small reads, and the documents only when something changed.
          const [mainRev, recipesRev] = await redis.mget(REV_PREFIX + code, RECIPES_REV_PREFIX + code);
          if (asRev(mainRev) === known.main && asRev(recipesRev) === known.recipes) {
            return res.status(200).json({
              found: true,
              now: Date.now(),
              rev: known.main,
              recipesRev: known.recipes,
              stateUnchanged: true,
              recipesUnchanged: true,
            });
          }
        }
        const [rawMain, rawRev, rawRecipes, rawRecipesRev] = await redis.mget(
          key,
          REV_PREFIX + code,
          RECIPES_PREFIX + code,
          RECIPES_REV_PREFIX + code
        );
        const state = asObject(rawMain);
        if (!state) return res.status(404).json({ found: false, state: null });
        const rev = asRev(rawRev);
        const recipesRev = asRev(rawRecipesRev);
        // Families written only by older apps keep their recipes inside the main
        // document; offer those until a new client saves the recipes document.
        const recipesDoc = asObject(rawRecipes);
        const recipes = Array.isArray(recipesDoc?.recipes)
          ? recipesDoc.recipes
          : Array.isArray(state.customRecipes)
            ? state.customRecipes
            : [];
        const body = { found: true, now: Date.now(), rev, recipesRev };
        if (known && known.main === rev) body.stateUnchanged = true;
        else body.state = state;
        if (known && known.recipes === recipesRev) body.recipesUnchanged = true;
        else body.recipes = recipes;
        return res.status(200).json(body);
      }

      // PUT — body: { doc?: 'main' | 'recipes', state, baseRev }
      const docName = req.body?.doc ?? 'main';
      // Only the table's own names: "constructor" is in every object.
      const doc = typeof docName === 'string' && Object.hasOwn(DOCS, docName) ? DOCS[docName] : null;
      if (!doc) return res.status(400).json({ error: 'Unknown document' });
      if (bodyTooLarge(req, doc.maxBytes)) {
        return res.status(413).json({ error: `State is too large (max ${doc.maxBytes / 1024} KB)` });
      }
      const baseRev = parseBaseRev(req.body?.baseRev);
      if (baseRev === null) return res.status(400).json({ error: 'Missing or invalid baseRev' });
      const prepared = docName === 'recipes' ? prepareRecipes(req.body?.state) : prepareState(req.body?.state);
      if (prepared.error) return res.status(prepared.status).json({ error: prepared.error });

      const result = await redis.eval(
        CAS_SCRIPT,
        [doc.prefix + code, doc.revPrefix + code, key],
        [prepared.json, baseRev]
      );
      const [outcome, revValue, current] = Array.isArray(result) ? result : [];
      if (Number(outcome) === -1) return res.status(404).json({ found: false, error: 'Family not found' });
      if (Number(outcome) === 0) {
        // Someone else saved first: hand back their version to merge with.
        const currentDoc = asObject(current);
        const state = docName === 'recipes' ? { recipes: currentDoc?.recipes ?? [] } : currentDoc ?? {};
        return res.status(409).json({ error: 'Conflict', now: Date.now(), rev: asRev(revValue), state });
      }
      if (Number(outcome) !== 1) throw new Error('Unexpected CAS result');
      return res.status(200).json({
        success: true,
        rev: asRev(revValue),
        updatedAt: prepared.payload.updatedAt,
      });
    } catch (error) {
      console.error('Family API error:', errorForLog(error));
      return res.status(500).json({ error: 'Sync server error' });
    }
  };
}

/** POST /api/family/create — body: { state? }. Returns { code, updatedAt }. */
export function createFamilyCreateHandler(getDeps = defaultDeps, generate = generateFamilyCode) {
  return async function familyCreateHandler(req, res) {
    setCors(res, 'POST');
    if (req.method === 'OPTIONS') return res.status(204).end();
    if (req.method !== 'POST') return res.status(405).json({ error: 'Method not allowed' });

    const { redis, addressLimiter, createLimiter } = getDeps();
    if (!redis) return notConfigured(res);

    try {
      if (!(await enforceLimit(addressLimiter, callerAddress(req), res))) return;
      if (!(await enforceLimit(createLimiter, callerAddress(req), res))) return;

      if (bodyTooLarge(req)) {
        return res.status(413).json({ error: `State is too large (max ${MAX_STATE_BYTES / 1024} KB)` });
      }
      const prepared = prepareState(req.body?.state ?? {});
      if (prepared.error) return res.status(prepared.status).json({ error: prepared.error });

      for (let attempt = 0; attempt < MAX_CREATE_ATTEMPTS; attempt++) {
        const code = generate();
        // NX: never overwrite an existing family on the (astronomically rare) collision.
        const result = await redis.set(KEY_PREFIX + code, prepared.json, { nx: true });
        if (result !== null) {
          await redis.set(REV_PREFIX + code, '1');
          return res.status(201).json({ code, rev: 1, updatedAt: prepared.payload.updatedAt });
        }
      }
      return res.status(500).json({ error: 'Could not allocate a family code' });
    } catch (error) {
      console.error('Family create API error:', errorForLog(error));
      return res.status(500).json({ error: 'Sync server error' });
    }
  };
}

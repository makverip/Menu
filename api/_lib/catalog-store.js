import { Redis } from '@upstash/redis';
import { computeConsensus } from './consensus.js';
import { parseStored, withinLimit } from './security.js';
import { redisCredentials } from '../../lib/redis-env.js';

/**
 * Redis layout (Upstash):
 *   dev:{deviceId}              hash  { firstSeen, blocked }   (forgotten after a year, unless blocked)
 *   dev:{deviceId}:eans         set   barcodes this device voted on (to undo votes of a blocked device)
 *   ean:{ean}:v                 hash  deviceId -> vote JSON { name, quantity, unit, ingredientId, aisleId, net, ts }
 *   ean:{ean}:admin             str   { status: 'locked', product } | { status: 'banned' }
 *   community:accepted          hash  ean -> product JSON several phones agreed on. Phones see it, and the signed
 *                                     pack takes it, only once a moderator approved it (`locked: true`); until
 *                                     then it waits in the list on /admin.html
 *
 * Votes and the device records behind them are kept for a year after the last one.
 */

export const UNITS = new Set(['g', 'kg', 'ml', 'l', 'pcs', 'pack']);
export const AISLES = new Set(['veg_fruit', 'meat_fish', 'dairy_eggs', 'grains_bakery', 'pantry_spices', 'drinks']);
export const MAX_VOTERS_PER_EAN = 60;
export const KEEP_SECONDS = 365 * 24 * 60 * 60;
const DAY = 24 * 60 * 60;
const NEW_DEVICES_PER_NETWORK = 5;
/** Barcodes, devices or suggestions handled at the same time. */
export const BATCH = 25;

/** Runs [work] on every item, [size] at a time: one after another is slow, all at once is a flood. */
export async function inBatches(items, size, work) {
  const out = [];
  for (let i = 0; i < items.length; i += size) out.push(...(await Promise.all(items.slice(i, i + size).map(work))));
  return out;
}

export function defaultRedis() {
  const url = redisCredentials()?.url;
  const token = redisCredentials()?.token;
  if (!url || !token) return null;
  return new Redis({ url, token });
}

export function sanitizeEan(raw) {
  const digits = String(raw || '').replace(/\D/g, '');
  return [8, 12, 13, 14].includes(digits.length) ? digits : '';
}

/** Nutrition facts per 100 g / 100 ml read from the label, with the largest value that makes sense. */
export const NUTRITION_LIMITS = { kcal: 900, fat: 100, saturated: 100, carbs: 100, sugars: 100, fiber: 100, protein: 100, salt: 100 };
export const MAX_INGREDIENTS_LEN = 1500;

/** Keeps only known numeric fields inside a sane range. Returns null unless it holds enough to be useful. */
export function sanitizeNutrition(raw) {
  if (!raw || typeof raw !== 'object') return null;
  const out = {};
  for (const [key, max] of Object.entries(NUTRITION_LIMITS)) {
    const n = Number(raw[key]);
    if (raw[key] !== null && raw[key] !== '' && Number.isFinite(n) && n >= 0 && n <= max) out[key] = Math.round(n * 100) / 100;
  }
  const count = Object.keys(out).length;
  return out.kcal !== undefined ? (count >= 2 ? out : null) : count >= 3 ? out : null;
}

export function sanitizeIngredients(raw) {
  const text = String(raw || '').replace(/\s+/g, ' ').trim().slice(0, MAX_INGREDIENTS_LEN);
  return text.length >= 5 ? text : '';
}

export function sanitizeProduct(body) {
  const name = String(body?.name || '').replace(/\s+/g, ' ').trim().slice(0, 120);
  if (name.length < 2) return null;
  const quantity = Number(body?.quantity);
  const unit = UNITS.has(body?.unit) ? body.unit : 'pcs';
  const ingredientId = /^[a-z0-9_]{2,40}$/.test(String(body?.ingredientId || '')) ? body.ingredientId : '';
  const aisleId = AISLES.has(body?.aisleId) ? body.aisleId : 'pantry_spices';
  const product = {
    name,
    quantity: Number.isFinite(quantity) && quantity > 0 && quantity < 100000 ? Math.round(quantity * 100) / 100 : 1,
    unit,
    ingredientId,
    aisleId,
  };
  // Label data comes from the phone's on-device OCR (the photos themselves never leave it).
  const ingredients = sanitizeIngredients(body?.ingredients);
  if (ingredients) product.ingredients = ingredients;
  const nutrition = sanitizeNutrition(body?.nutrition);
  if (nutrition) product.nutrition = nutrition;
  return product;
}

export async function loadVotes(redis, ean) {
  const raw = (await redis.hgetall(`ean:${ean}:v`)) || {};
  return Object.entries(raw)
    .map(([deviceId, v]) => {
      const vote = parseStored(v);
      return vote ? { ...vote, deviceId } : null;
    })
    .filter(Boolean);
}

/** Re-evaluates one barcode and updates the public catalog. Admin decisions always win. */
export async function recomputeEan(redis, ean) {
  const admin = parseStored(await redis.get(`ean:${ean}:admin`));
  if (admin?.status === 'locked' && admin.product) {
    await redis.hset('community:accepted', { [ean]: JSON.stringify({ ...admin.product, ean, locked: true }) });
    return { accepted: true, locked: true };
  }
  if (admin?.status === 'banned') {
    await redis.hdel('community:accepted', ean);
    return { accepted: false, banned: true };
  }
  const consensus = computeConsensus(await loadVotes(redis, ean));
  if (consensus.accepted) {
    await redis.hset('community:accepted', {
      [ean]: JSON.stringify({ ...consensus.product, ean, updatedAt: Date.now() }),
    });
  } else {
    await redis.hdel('community:accepted', ean);
  }
  return consensus;
}

/** The name a moderator approved for everybody, or null. */
export async function getApproved(redis, ean) {
  const product = parseStored(await redis.hget('community:accepted', ean));
  return product?.locked === true ? product : null;
}

/** Every name of the shared catalogue: `approved` for all phones, `waiting` for the moderator. */
export async function listAccepted(redis) {
  const all = Object.entries((await redis.hgetall('community:accepted')) || {})
    .map(([ean, v]) => ({ ...(parseStored(v) || {}), ean }))
    .filter((p) => p.name);
  return { approved: all.filter((p) => p.locked === true), waiting: all.filter((p) => p.locked !== true) };
}

export async function isDeviceBlocked(redis, deviceId) {
  return String(await redis.hget(`dev:${deviceId}`, 'blocked')) === '1';
}

/**
 * Whether this device may vote: 'ok', 'blocked', or 'limited' when too many new devices came from its
 * network today. A device is written down only after it passed, so a refused one stays new.
 */
export async function admitDevice(redis, deviceId, net, now = Date.now()) {
  const key = `dev:${deviceId}`;
  const dev = (await redis.hgetall(key)) || {};
  if (String(dev.blocked) === '1') return 'blocked';
  if (dev.firstSeen) return 'ok';
  const day = new Date(now).toISOString().slice(0, 10);
  if (!(await withinLimit(redis, `rl:newdev:${net}:${day}`, NEW_DEVICES_PER_NETWORK, DAY))) return 'limited';
  await redis.hset(key, { firstSeen: now, blocked: 0 });
  await redis.expire(key, KEEP_SECONDS);
  return 'ok';
}

/** Blocks devices and withdraws all of their barcode votes. Returns the number of votes. */
export async function blockDevices(redis, deviceIds) {
  // All are blocked before the first vote goes, so none of them can vote again meanwhile.
  await inBatches(deviceIds, BATCH, async (id) => {
    await redis.hset(`dev:${id}`, { blocked: 1 });
    await redis.persist(`dev:${id}`);
  });
  const votersOf = new Map();
  await inBatches(deviceIds, BATCH, async (id) => {
    for (const ean of (await redis.smembers(`dev:${id}:eans`)) || []) {
      const ids = votersOf.get(String(ean)) || [];
      votersOf.set(String(ean), [...ids, id]);
    }
  });
  await inBatches([...votersOf], BATCH, async ([ean, ids]) => {
    await redis.hdel(`ean:${ean}:v`, ...ids);
    await recomputeEan(redis, ean);
  });
  return [...votersOf.values()].reduce((n, ids) => n + ids.length, 0);
}

/**
 * The devices that agreed on the waiting name [name] of a barcode, or null when the votes now say
 * something else than the moderator saw.
 */
export async function votersForName(redis, ean, name) {
  const consensus = computeConsensus(await loadVotes(redis, ean));
  if (!consensus.accepted) return [];
  return consensus.product.name === name ? consensus.voters : null;
}

/** Withdraws the votes of [deviceIds] for one barcode; later votes count as usual. */
export async function withdrawVotes(redis, ean, deviceIds) {
  if (deviceIds.length) await redis.hdel(`ean:${ean}:v`, ...deviceIds);
  return recomputeEan(redis, ean);
}

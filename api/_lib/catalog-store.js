import { Redis } from '@upstash/redis';
import { computeConsensus } from './consensus.js';
import { parseStored } from './security.js';
import { redisCredentials } from '../../lib/redis-env.js';

/**
 * Redis layout (Upstash):
 *   dev:{deviceId}              hash  { firstSeen, blocked }
 *   dev:{deviceId}:eans         set   barcodes this device voted on (to undo votes of a blocked device)
 *   ean:{ean}:v                 hash  deviceId -> vote JSON { name, quantity, unit, ingredientId, aisleId, net, ts }
 *   ean:{ean}:admin             str   { status: 'locked', product } | { status: 'banned' }
 *   community:accepted          hash  ean -> product JSON (what every phone sees, exported to the signed pack)
 *   suggestions                 list  newest first, capped
 */

export const UNITS = new Set(['g', 'kg', 'ml', 'l', 'pcs', 'pack']);
export const AISLES = new Set(['veg_fruit', 'meat_fish', 'dairy_eggs', 'grains_bakery', 'pantry_spices', 'drinks']);
export const MAX_VOTERS_PER_EAN = 60;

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

export async function getAccepted(redis, ean) {
  return parseStored(await redis.hget('community:accepted', ean));
}

/** Registers a device on first sight. Returns { ok, blocked, isNew }. */
export async function touchDevice(redis, deviceId) {
  const dev = (await redis.hgetall(`dev:${deviceId}`)) || {};
  if (String(dev.blocked) === '1' || dev.blocked === 1) return { ok: false, blocked: true };
  if (!dev.firstSeen) {
    await redis.hset(`dev:${deviceId}`, { firstSeen: Date.now(), blocked: 0 });
    return { ok: true, isNew: true };
  }
  return { ok: true, isNew: false };
}

/** Blocks a device and withdraws all of its barcode votes. */
export async function blockDevice(redis, deviceId) {
  await redis.hset(`dev:${deviceId}`, { blocked: 1 });
  const eans = (await redis.smembers(`dev:${deviceId}:eans`)) || [];
  for (const ean of eans) {
    await redis.hdel(`ean:${ean}:v`, deviceId);
    await recomputeEan(redis, ean);
  }
  return eans.length;
}

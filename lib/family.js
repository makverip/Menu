// Shared logic for the family sync API (/api/family and /api/family/create).
//
// Security model: a family code is a bearer secret. Codes are generated
// server-side only (crypto-random, ~59 bits of entropy), clients can never
// choose their own, and writes are only accepted for codes that already exist.
// All requests are rate-limited per client IP.

import { randomInt } from 'node:crypto';
import { Redis } from '@upstash/redis';
import { Ratelimit } from '@upstash/ratelimit';
import { redisCredentials } from './redis-env.js';

// Unambiguous uppercase alphabet: no 0/O, 1/I/L.
export const CODE_ALPHABET = '23456789ABCDEFGHJKMNPQRSTUVWXYZ';
export const CODE_LENGTH = 12;
export const MAX_STATE_BYTES = 100 * 1024;
export const KEY_PREFIX = 'kitchen_family:';

const CODE_RE = new RegExp(`^[${CODE_ALPHABET}]{${CODE_LENGTH}}$`);
const STATE_ARRAY_FIELDS = ['pantry', 'shoppingList', 'customRecipes', 'favoriteIds', 'history'];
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

export function clientIp(req) {
  const fwd = req.headers?.['x-forwarded-for'];
  const first = (Array.isArray(fwd) ? fwd[0] : fwd || '').split(',')[0].trim();
  return first || req.headers?.['x-real-ip'] || req.socket?.remoteAddress || 'unknown';
}

function setCors(res, methods) {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', `${methods}, OPTIONS`);
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type, X-Family-Code');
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
    return { status: 413, error: 'State is too large (max 100 KB)' };
  }
  return { payload, json };
}

function bodyTooLarge(req) {
  const len = Number(req.headers?.['content-length']);
  // Allow a little headroom for the JSON envelope around `state`.
  return Number.isFinite(len) && len > MAX_STATE_BYTES + 1024;
}

async function enforceLimit(limiter, req, res) {
  if (!limiter) return true;
  const { success, reset } = await limiter.limit(clientIp(req));
  if (success) return true;
  const retryAfter = Math.max(1, Math.ceil(((reset ?? Date.now()) - Date.now()) / 1000));
  res.setHeader('Retry-After', String(retryAfter));
  res.status(429).json({ error: 'Too many requests' });
  return false;
}

export function defaultDeps() {
  const creds = redisCredentials();
  if (!creds) return { redis: null };
  const { url, token } = creds;
  const redis = new Redis({ url, token });
  return {
    redis,
    // 30 requests / minute / IP across all family endpoints.
    limiter: new Ratelimit({
      redis,
      limiter: Ratelimit.slidingWindow(30, '1 m'),
      prefix: 'ratelimit:family',
    }),
    // Creating families is rarer; cap it harder to stop key-space spam.
    createLimiter: new Ratelimit({
      redis,
      limiter: Ratelimit.slidingWindow(10, '1 h'),
      prefix: 'ratelimit:family-create',
    }),
  };
}

function notConfigured(res) {
  return res.status(503).json({
    error: 'Cloud sync is not configured (missing Upstash Redis environment variables)',
  });
}

/** GET / PUT /api/family — code is passed in the X-Family-Code header. */
export function createFamilyHandler(getDeps = defaultDeps) {
  return async function familyHandler(req, res) {
    setCors(res, 'GET, PUT');
    if (req.method === 'OPTIONS') return res.status(204).end();
    if (req.method !== 'GET' && req.method !== 'PUT') {
      return res.status(405).json({ error: 'Method not allowed' });
    }

    const { redis, limiter } = getDeps();
    if (!redis) return notConfigured(res);

    try {
      if (!(await enforceLimit(limiter, req, res))) return;

      const code = normalizeFamilyCode(req.headers?.['x-family-code']);
      if (!code) {
        return res.status(400).json({ error: 'Missing or invalid family code' });
      }
      const key = KEY_PREFIX + code;

      if (req.method === 'GET') {
        const raw = await redis.get(key);
        if (!raw) return res.status(404).json({ found: false, state: null });
        const state = typeof raw === 'string' ? JSON.parse(raw) : raw;
        return res.status(200).json({ found: true, state });
      }

      // PUT
      if (bodyTooLarge(req)) {
        return res.status(413).json({ error: 'State is too large (max 100 KB)' });
      }
      const prepared = prepareState(req.body?.state);
      if (prepared.error) return res.status(prepared.status).json({ error: prepared.error });

      // XX: only overwrite an existing family — clients cannot create codes here.
      const result = await redis.set(key, prepared.json, { xx: true });
      if (result === null) return res.status(404).json({ error: 'Family not found' });
      return res.status(200).json({ success: true, updatedAt: prepared.payload.updatedAt });
    } catch (error) {
      console.error('Family API error:', error);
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

    const { redis, limiter, createLimiter } = getDeps();
    if (!redis) return notConfigured(res);

    try {
      if (!(await enforceLimit(limiter, req, res))) return;
      if (!(await enforceLimit(createLimiter, req, res))) return;

      if (bodyTooLarge(req)) {
        return res.status(413).json({ error: 'State is too large (max 100 KB)' });
      }
      const prepared = prepareState(req.body?.state ?? {});
      if (prepared.error) return res.status(prepared.status).json({ error: prepared.error });

      for (let attempt = 0; attempt < MAX_CREATE_ATTEMPTS; attempt++) {
        const code = generate();
        // NX: never overwrite an existing family on the (astronomically rare) collision.
        const result = await redis.set(KEY_PREFIX + code, prepared.json, { nx: true });
        if (result !== null) {
          return res.status(201).json({ code, updatedAt: prepared.payload.updatedAt });
        }
      }
      return res.status(500).json({ error: 'Could not allocate a family code' });
    } catch (error) {
      console.error('Family create API error:', error);
      return res.status(500).json({ error: 'Sync server error' });
    }
  };
}

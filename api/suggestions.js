import { randomBytes } from 'node:crypto';
import { defaultRedis, sanitizeEan, touchDevice } from './_lib/catalog-store.js';
import { networkKey, setCors, textRejectionReason, verifyDeviceEnvelope, withinLimit } from './_lib/security.js';

/**
 * Change requests from the app ("this photo is wrong", "fix this recipe", "add a dish").
 *
 * POST /api/suggestions  signed envelope, payload: { kind, recipeId?, ean?, text, lang?, ts }
 *
 * Suggestions are text only. Photos are never uploaded by users: a moderator picks a
 * licensed photo and publishes it through the signed content pack, so nobody can push
 * an image (or anything else) to other phones without review.
 * Optionally mirrored to GitHub issues (GITHUB_ISSUES_TOKEN + GITHUB_ISSUES_REPO).
 */

export const KINDS = new Set(['recipe_photo', 'recipe_fix', 'new_recipe', 'barcode', 'other']);
const DAY = 60 * 60 * 24;
const MAX_STORED = 2000;

export function sanitizeSuggestion(p) {
  const kind = KINDS.has(p?.kind) ? p.kind : '';
  if (!kind) return null;
  const text = String(p?.text || '').replace(/\r/g, '').replace(/[ \t]+/g, ' ').trim().slice(0, 1000);
  if (text.length < 3) return null;
  const recipeId = /^[a-zA-Z0-9_-]{2,60}$/.test(String(p?.recipeId || '')) ? p.recipeId : '';
  const ean = sanitizeEan(p?.ean);
  const lang = ['uk', 'pl', 'en'].includes(p?.lang) ? p.lang : '';
  return { kind, text, recipeId, ean, lang };
}

/** Markdown-safe issue body: no mentions, no HTML, text kept inside a fenced block. */
export function issueBody(s) {
  const safe = s.text.replace(/`/g, "'").replace(/@/g, '@​').replace(/</g, '‹').replace(/>/g, '›');
  const meta = [`Kind: ${s.kind}`];
  if (s.recipeId) meta.push(`Recipe: ${s.recipeId}`);
  if (s.ean) meta.push(`EAN: ${s.ean}`);
  if (s.lang) meta.push(`Language: ${s.lang}`);
  return [...meta, '', 'User text (unverified):', '```text', safe, '```', '', `Suggestion id: ${s.id}`].join('\n');
}

async function mirrorToGitHub(s) {
  const token = process.env.GITHUB_ISSUES_TOKEN;
  const repo = process.env.GITHUB_ISSUES_REPO;
  if (!token || !/^[\w.-]+\/[\w.-]+$/.test(repo || '')) return;
  const title = `[${s.kind}] ${s.recipeId || s.ean || s.text.slice(0, 50)}`.replace(/@/g, '@​');
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), 4000);
  try {
    await fetch(`https://api.github.com/repos/${repo}/issues`, {
      method: 'POST',
      signal: ctrl.signal,
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: 'application/vnd.github+json',
        'User-Agent': 'spizarnia-suggestions',
      },
      body: JSON.stringify({ title, body: issueBody(s), labels: ['suggestion', s.kind] }),
    });
  } catch {
    // best effort: the suggestion is already stored in Redis
  } finally {
    clearTimeout(timer);
  }
}

export function createSuggestionsHandler(getRedis = defaultRedis, now = () => Date.now(), mirror = mirrorToGitHub) {
  return async function handler(req, res) {
    setCors(res, 'POST, OPTIONS');
    if (req.method === 'OPTIONS') return res.status(200).end();
    if (req.method !== 'POST') return res.status(405).json({ error: 'Method not allowed' });

    const redis = getRedis();
    if (!redis) return res.status(503).json({ error: 'Suggestions are not configured' });

    try {
      const env = verifyDeviceEnvelope(req.body, now());
      if (env.error) return res.status(401).json({ error: env.error });
      const s = sanitizeSuggestion(env.payload);
      if (!s) return res.status(400).json({ error: 'Invalid suggestion' });
      const rejected = textRejectionReason(s.text);
      if (rejected) return res.status(422).json({ error: 'Text rejected', reason: rejected });

      const dev = await touchDevice(redis, env.deviceId);
      if (dev.blocked) return res.status(403).json({ error: 'Device blocked' });
      const net = networkKey(req);
      const day = new Date(now()).toISOString().slice(0, 10);
      if (!(await withinLimit(redis, `rl:sdev:${env.deviceId}:${day}`, 10, DAY))) {
        return res.status(429).json({ error: 'Too many suggestions' });
      }
      if (!(await withinLimit(redis, `rl:snet:${net}:${day}`, 40, DAY))) {
        return res.status(429).json({ error: 'Too many suggestions' });
      }

      const id = `s_${now().toString(36)}_${randomBytes(4).toString('hex')}`;
      const stored = { ...s, id, deviceId: env.deviceId, createdAt: now() };
      await redis.hset('suggestions', { [id]: JSON.stringify(stored) });
      await redis.lpush('suggestions:ids', id);
      const overflow = await redis.lrange('suggestions:ids', MAX_STORED, -1);
      if (overflow?.length) {
        await redis.ltrim('suggestions:ids', 0, MAX_STORED - 1);
        await redis.hdel('suggestions', ...overflow);
      }
      await mirror(stored);
      return res.status(200).json({ ok: true, id });
    } catch {
      return res.status(500).json({ error: 'Suggestion error' });
    }
  };
}

export default createSuggestionsHandler();

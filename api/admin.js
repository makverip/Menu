import { blockDevice, defaultRedis, getAccepted, loadVotes, recomputeEan, sanitizeEan, sanitizeProduct } from './_lib/catalog-store.js';
import { isAdmin, parseStored, setCors } from './_lib/security.js';

/**
 * Moderation API, protected by ADMIN_TOKEN (Authorization: Bearer ...; at least 24 characters).
 *
 * POST /api/admin { action, ... }
 *   listSuggestions { limit }        resolveSuggestion { id }
 *   eanDetails { ean }               lockEan { ean, product }   banEan { ean }   clearEan { ean }
 *   blockDevice { deviceId }
 */

export function createAdminHandler(getRedis = defaultRedis) {
  return async function handler(req, res) {
    setCors(res, 'POST, OPTIONS');
    if (req.method === 'OPTIONS') return res.status(200).end();
    if (req.method !== 'POST') return res.status(405).json({ error: 'Method not allowed' });
    if (!isAdmin(req)) return res.status(401).json({ error: 'Unauthorized' });
    const redis = getRedis();
    if (!redis) return res.status(503).json({ error: 'Not configured' });

    const body = req.body || {};
    try {
      switch (body.action) {
        case 'listSuggestions': {
          const limit = Math.min(Math.max(Number(body.limit) || 50, 1), 200);
          const ids = (await redis.lrange('suggestions:ids', 0, limit - 1)) || [];
          const items = [];
          for (const id of ids) {
            const s = parseStored(await redis.hget('suggestions', String(id)));
            if (s) items.push(s);
          }
          return res.status(200).json({ items });
        }
        case 'resolveSuggestion': {
          const id = String(body.id || '');
          if (!/^s_[a-z0-9_]+$/.test(id)) return res.status(400).json({ error: 'Invalid id' });
          await redis.hdel('suggestions', id);
          await redis.lrem('suggestions:ids', 0, id);
          return res.status(200).json({ ok: true });
        }
        case 'eanDetails': {
          const ean = sanitizeEan(body.ean);
          if (!ean) return res.status(400).json({ error: 'Invalid EAN' });
          const votes = (await loadVotes(redis, ean)).map((v) => ({
            deviceId: v.deviceId,
            name: v.name,
            quantity: v.quantity,
            unit: v.unit,
            net: v.net,
            ts: v.ts,
          }));
          return res.status(200).json({
            ean,
            accepted: await getAccepted(redis, ean),
            admin: parseStored(await redis.get(`ean:${ean}:admin`)),
            votes,
          });
        }
        case 'lockEan': {
          const ean = sanitizeEan(body.ean);
          const product = sanitizeProduct(body.product);
          if (!ean || !product) return res.status(400).json({ error: 'Invalid input' });
          await redis.set(`ean:${ean}:admin`, JSON.stringify({ status: 'locked', product }));
          return res.status(200).json({ ok: true, result: await recomputeEan(redis, ean) });
        }
        case 'banEan':
        case 'clearEan': {
          const ean = sanitizeEan(body.ean);
          if (!ean) return res.status(400).json({ error: 'Invalid EAN' });
          if (body.action === 'banEan') await redis.set(`ean:${ean}:admin`, JSON.stringify({ status: 'banned' }));
          else await redis.del(`ean:${ean}:admin`);
          return res.status(200).json({ ok: true, result: await recomputeEan(redis, ean) });
        }
        case 'blockDevice': {
          const deviceId = String(body.deviceId || '');
          if (!/^[a-f0-9]{32}$/.test(deviceId)) return res.status(400).json({ error: 'Invalid device id' });
          const withdrawn = await blockDevice(redis, deviceId);
          return res.status(200).json({ ok: true, withdrawnVotes: withdrawn });
        }
        default:
          return res.status(400).json({ error: 'Unknown action' });
      }
    } catch {
      return res.status(500).json({ error: 'Admin error' });
    }
  };
}

export default createAdminHandler();

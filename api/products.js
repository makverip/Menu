import { Redis } from '@upstash/redis';

/**
 * Shared Spiżarnia product catalog for barcodes that Open Food Facts does not know.
 *
 * GET  /api/products?ean=5900000000000  -> { found, product }
 * POST /api/products { ean, name, quantity, unit, ingredientId, aisleId }
 *
 * Every submitted name is a vote; the most voted name wins, so one bad entry
 * cannot overwrite what other households confirmed. Only the barcode and product
 * data are stored — no user or family identifiers.
 */

const UNITS = new Set(['g', 'kg', 'ml', 'l', 'pcs', 'pack']);
const AISLES = new Set(['veg_fruit', 'meat_fish', 'dairy_eggs', 'grains_bakery', 'pantry_spices', 'drinks']);
const WRITES_PER_IP_PER_DAY = 200;

function defaultRedis() {
  const url = process.env.UPSTASH_REDIS_REST_URL;
  const token = process.env.UPSTASH_REDIS_REST_TOKEN;
  if (!url || !token) return null;
  return new Redis({ url, token });
}

export function sanitizeEan(raw) {
  const digits = String(raw || '').replace(/\D/g, '');
  return [8, 12, 13, 14].includes(digits.length) ? digits : '';
}

export function sanitizeProduct(body) {
  const name = String(body?.name || '').replace(/\s+/g, ' ').trim().slice(0, 120);
  if (name.length < 2) return null;
  const quantity = Number(body?.quantity);
  const unit = UNITS.has(body?.unit) ? body.unit : 'pcs';
  const ingredientId = /^[a-z0-9_]{2,40}$/.test(String(body?.ingredientId || '')) ? body.ingredientId : '';
  const aisleId = AISLES.has(body?.aisleId) ? body.aisleId : 'pantry_spices';
  return {
    name,
    quantity: Number.isFinite(quantity) && quantity > 0 && quantity < 100000 ? Math.round(quantity * 100) / 100 : 1,
    unit,
    ingredientId,
    aisleId,
  };
}

function clientIp(req) {
  const fwd = String(req.headers?.['x-forwarded-for'] || '');
  return (fwd.split(',')[0] || req.socket?.remoteAddress || 'unknown').trim().slice(0, 64);
}

export function createProductsHandler(getRedis = defaultRedis) {
  return async function handler(req, res) {
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader('Access-Control-Allow-Methods', 'GET, POST, OPTIONS');
    res.setHeader('Access-Control-Allow-Headers', 'Content-Type');
    if (req.method === 'OPTIONS') return res.status(200).end();

    const redis = getRedis();
    if (!redis) return res.status(503).json({ error: 'Product catalog is not configured' });

    const ean = sanitizeEan(req.query?.ean || req.body?.ean);
    if (!ean) return res.status(400).json({ error: 'Invalid EAN' });

    try {
      if (req.method === 'GET') {
        const votes = (await redis.hgetall(`ean:${ean}:votes`)) || {};
        const entries = Object.entries(votes);
        if (entries.length === 0) return res.status(200).json({ found: false });
        entries.sort((a, b) => Number(b[1]) - Number(a[1]));
        const [bestKey, bestVotes] = entries[0];
        const product = (await redis.hgetall(`ean:${ean}:p:${bestKey}`)) || {};
        return res.status(200).json({
          found: true,
          product: {
            ean,
            name: product.name || bestKey,
            quantity: Number(product.quantity) || 1,
            unit: product.unit || 'pcs',
            ingredientId: product.ingredientId || '',
            aisleId: product.aisleId || 'pantry_spices',
            votes: Number(bestVotes) || 1,
          },
        });
      }

      if (req.method === 'POST') {
        const product = sanitizeProduct(req.body);
        if (!product) return res.status(400).json({ error: 'Invalid product' });

        const day = new Date().toISOString().slice(0, 10);
        const rlKey = `rl:products:${clientIp(req)}:${day}`;
        const writes = await redis.incr(rlKey);
        if (writes === 1) await redis.expire(rlKey, 60 * 60 * 26);
        if (writes > WRITES_PER_IP_PER_DAY) return res.status(429).json({ error: 'Too many submissions' });

        const nameKey = product.name.toLowerCase();
        await redis.hincrby(`ean:${ean}:votes`, nameKey, 1);
        await redis.hset(`ean:${ean}:p:${nameKey}`, product);
        return res.status(200).json({ ok: true });
      }

      return res.status(405).json({ error: 'Method not allowed' });
    } catch (err) {
      return res.status(500).json({ error: 'Catalog error' });
    }
  };
}

export default createProductsHandler();

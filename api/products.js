import {
  KEEP_SECONDS,
  MAX_VOTERS_PER_EAN,
  admitDevice,
  defaultRedis,
  getApproved,
  listAccepted,
  recomputeEan,
  sanitizeEan,
  sanitizeProduct,
} from './_lib/catalog-store.js';
import { allowCaller, createMemoryLimiter } from '../lib/request-guard.js';
import { isAdmin, networkKey, setCors, textRejectionReason, verifyDeviceEnvelope, withinLimit } from './_lib/security.js';

export { sanitizeEan, sanitizeProduct };

/**
 * Shared Spiżarnia product catalog for barcodes that Open Food Facts does not know.
 *
 * GET  /api/products?ean=5900000000000   -> { found, product }   (only names a moderator approved)
 * GET  /api/products?export=1            -> { products }         (admin token; used to build the signed pack)
 * POST /api/products  signed envelope    -> { ok, accepted }   (accepted: this barcode has an approved name;
 *                                           with stored: false the barcode has enough votes and this one was not kept)
 *      payload: { ean, name, quantity, unit, ingredientId, aisleId, ts }
 *
 * Votes only propose: when several phones agree, the name waits for the moderator (/admin.html).
 */

const DAY = 60 * 60 * 24;
const LIMITS = { perDevice: 300, perNetwork: 1000 };

export function createProductsHandler(getRedis = defaultRedis, now = () => Date.now(), limiter = createMemoryLimiter(120)) {
  return async function handler(req, res) {
    setCors(res);
    if (req.method === 'OPTIONS') return res.status(200).end();
    if (!allowCaller(limiter, req, res)) return;

    const redis = getRedis();
    if (!redis) return res.status(503).json({ error: 'Product catalog is not configured' });

    try {
      if (req.method === 'GET') {
        if (req.query?.export) {
          if (!isAdmin(req)) return res.status(401).json({ error: 'Unauthorized' });
          return res.status(200).json({ products: (await listAccepted(redis)).approved });
        }
        const ean = sanitizeEan(req.query?.ean);
        if (!ean) return res.status(400).json({ error: 'Invalid EAN' });
        const product = await getApproved(redis, ean);
        if (!product?.name) return res.status(200).json({ found: false });
        return res.status(200).json({ found: true, product: { ...product, ean } });
      }

      if (req.method === 'POST') {
        const env = verifyDeviceEnvelope(req.body, now());
        if (env.error) return res.status(401).json({ error: env.error });
        const { deviceId, payload } = env;

        const ean = sanitizeEan(payload.ean);
        if (!ean) return res.status(400).json({ error: 'Invalid EAN' });
        const product = sanitizeProduct(payload);
        if (!product) return res.status(400).json({ error: 'Invalid product' });
        const rejected = textRejectionReason(product.name);
        if (rejected) return res.status(422).json({ error: 'Name rejected', reason: rejected });
        // Label text is a bonus: if OCR noise trips the filter, keep the name vote and drop the text.
        if (product.ingredients && textRejectionReason(product.ingredients)) delete product.ingredients;

        const net = networkKey(req);
        const day = new Date(now()).toISOString().slice(0, 10);
        // Every limit comes before the first write.
        if (!(await withinLimit(redis, `rl:pnet:${net}:${day}`, LIMITS.perNetwork, DAY))) {
          return res.status(429).json({ error: 'Too many submissions' });
        }
        const admitted = await admitDevice(redis, deviceId, net, now());
        if (admitted === 'blocked') return res.status(403).json({ error: 'Device blocked' });
        if (admitted === 'limited') return res.status(429).json({ error: 'Too many new devices' });
        if (!(await withinLimit(redis, `rl:pdev:${deviceId}:${day}`, LIMITS.perDevice, DAY))) {
          return res.status(429).json({ error: 'Too many submissions' });
        }

        const votesKey = `ean:${ean}:v`;
        const already = await redis.hget(votesKey, deviceId);
        if (!already && (await redis.hlen(votesKey)) >= MAX_VOTERS_PER_EAN) {
          // Still 200: the app would take an error for a bad connection and send the vote again and again.
          return res.status(200).json({ ok: true, stored: false, accepted: Boolean(await getApproved(redis, ean)) });
        }
        await redis.hset(votesKey, { [deviceId]: JSON.stringify({ ...product, net, ts: now() }) });
        await redis.sadd(`dev:${deviceId}:eans`, ean);
        await redis.expire(votesKey, KEEP_SECONDS);
        await redis.expire(`dev:${deviceId}:eans`, KEEP_SECONDS);
        const result = await recomputeEan(redis, ean);
        return res.status(200).json({ ok: true, accepted: Boolean(result.locked) });
      }

      return res.status(405).json({ error: 'Method not allowed' });
    } catch (err) {
      return res.status(500).json({ error: 'Catalog error' });
    }
  };
}

export default createProductsHandler();

import { Redis } from '@upstash/redis';
import { redisCredentials } from '../lib/redis-env.js';
import { ChainFeed } from '../lib/chains/feed.js';
import { allowCaller, createMemoryLimiter } from '../lib/request-guard.js';
import { isAdmin } from './_lib/security.js';

/**
 * The supermarkets' current offers, gathered from the chains' own leaflets by the promos workflow
 * (tools/promos/collect.mjs) and pushed here. Nothing is scraped while a phone waits.
 *
 *   GET                       the offers of every chain, and how each chain stands (`stores`)
 *   GET ?store=lidl           one chain
 *   GET ?status=1             only `switchesMark`, by which a phone sees that a switch was flipped or that
 *                             a chain's offers are new ones, and fetches them
 *   GET ?photo=<id>           a fragment of a leaflet or a cut-out product, while its chain's switch allows it
 *   GET ?products=1           the product catalogue, on from `&after=<id>` (token)
 *   GET ?leafletPhotos=1      ids of the leaflet photos the current offers have (token)
 *   GET ?switches=1           the switches (token)
 *   PUT { switches: { lidl: { offers: false } } }   takes a chain's offers off (token)
 *   PUT { switches: { lidl: { photos: 'cutout' } } }   'leaflet', 'cutout' or 'off' (token)
 *   PUT { reading | products | photos }             from the workflow (token)
 */

/** The app shows pictures from this address only. */
const PUBLIC_URL = 'https://menu-spizarnia.vercel.app';
const photoUrl = (id) => `${PUBLIC_URL}/api/promos?photo=${id}`;

let shared = null;

function defaultFeed() {
  if (shared) return shared;
  const credentials = redisCredentials();
  if (!credentials) return null;
  shared = new ChainFeed({ redis: new Redis(credentials), photoUrl });
  return shared;
}

export function createPromosHandler(getFeed = defaultFeed, limiter = createMemoryLimiter(600)) {
  return async function handler(req, res) {
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader('Access-Control-Allow-Methods', 'GET, PUT, OPTIONS');
    res.setHeader('Access-Control-Allow-Headers', 'Content-Type, Authorization');
    // A switch has to work at once: no copy of an answer may outlive it.
    res.setHeader('Cache-Control', 'no-store');
    if (req.method === 'OPTIONS') return res.status(200).end();
    if (req.method !== 'GET' && req.method !== 'PUT') return res.status(405).json({ error: 'Method not allowed' });
    // Room for a screen full of product pictures; the workflow's pushes carry a token instead.
    if (req.method === 'GET' && !allowCaller(limiter, req, res)) return;

    // PROMO_ADMIN_TOKEN when set, else the moderation ADMIN_TOKEN both GitHub and Vercel already hold.
    const mayManage = () => isAdmin(req, process.env.PROMO_ADMIN_TOKEN) || isAdmin(req);
    const isManaging = req.method === 'PUT' || ['products', 'switches', 'leafletPhotos'].some((what) => req.query?.[what] === '1');
    if (isManaging && !mayManage()) return res.status(401).json({ error: 'Unauthorized' });

    const feed = getFeed();
    // Not an empty list: the phone would take it for "no offers" and throw away the ones it has.
    if (!feed) return res.status(503).json({ error: 'Storage is not configured' });

    try {
      if (req.method === 'PUT') return await save(feed, req.body || {}, res);
      if (req.query?.photo) return await sendPhoto(feed, String(req.query.photo), res);
      if (req.query?.products === '1') return res.status(200).json(await feed.products(String(req.query.after ?? '')));
      if (req.query?.leafletPhotos === '1') return res.status(200).json({ ids: await feed.leafletPhotoIds() });
      if (req.query?.switches === '1') return res.status(200).json({ switches: await feed.switches() });

      if (req.query?.status === '1') return res.status(200).json({ switchesMark: await feed.mark() });

      const { promos, stores, mark } = await feed.current();
      const wanted = req.query?.store ? String(req.query.store).toLowerCase() : '';
      const ofStore = (row) => !wanted || row.storeId === wanted;
      return res.status(200).json({
        version: 3,
        country: 'PL',
        currency: 'PLN',
        source: 'chains',
        updatedAt: stores.map((s) => s.readAt).sort().at(-1) || new Date().toISOString(),
        switchesMark: mark,
        stores: stores.filter(ofStore),
        promos: promos.filter(ofStore),
      });
    } catch (err) {
      console.error('Promos API error:', err.message || err);
      return res.status(500).json({ error: 'Server error' });
    }
  };
}

async function sendPhoto(feed, id, res) {
  const bytes = await feed.photo(id);
  if (!bytes) return res.status(404).json({ error: 'No picture' });
  res.setHeader('Content-Type', 'image/webp');
  // The edge asks again after a minute, so a chain's pictures are gone from here soon after the switch.
  res.setHeader('Cache-Control', 'public, max-age=3600, s-maxage=60');
  return res.status(200).send(bytes);
}

async function save(feed, body, res) {
  const jobs = [
    ['switches', (v) => feed.setSwitches(v)],
    ['products', (v) => feed.saveProducts(v)],
    ['photos', (v) => feed.savePhotos(v)],
    ['reading', (v) => feed.saveReading(v)],
  ].filter(([name]) => body[name] !== undefined);
  if (jobs.length !== 1) return res.status(400).json({ error: 'Expected one of: switches, products, photos, reading' });
  const [name, run] = jobs[0];
  const saved = await run(body[name]);
  if (saved === null) return res.status(400).json({ error: `Invalid ${name}` });
  return res.status(200).json({ success: true, [name === 'switches' ? 'switches' : 'saved']: saved });
}

export default createPromosHandler();

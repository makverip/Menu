/**
 * Serves the signed content pack at /content/* (see vercel.json), so phones keep getting recipes,
 * photos and community barcodes when the repository is private and GitHub Pages is off.
 *
 * The Content pack workflow builds and signs the pack in GitHub Actions (the signing key never
 * reaches Vercel) and pushes it to the `content-pack` branch; this function only relays those
 * files from GitHub and lets the CDN cache them. Phones verify the signature and every photo's
 * SHA-256 themselves, so this relay does not need to be trusted.
 *
 * Needs GITHUB_CONTENT_REPO ("owner/name") and, for a private repository, GITHUB_CONTENT_TOKEN
 * with "Contents: read".
 */

import { allowCaller, createMemoryLimiter } from '../lib/request-guard.js';

export const PACK_BRANCH = 'content-pack';
const PATH_RX = /^(pack\.json|pack\.json\.sig|photos\/[0-9a-f]{64}\.(webp|jpg|png))$/;
const TYPES = { json: 'application/json', sig: 'text/plain; charset=utf-8', webp: 'image/webp', jpg: 'image/jpeg', png: 'image/png' };
/** Vercel functions answer with at most 4.5 MB; photos are capped at 700 KB by the pack builder. */
const MAX_BYTES = 4 * 1024 * 1024;

/**
 * The CDN keeps one copy per address, query string included, so only the plain address is served:
 * anything added to it would reach GitHub each time. (`path` comes from the rewrite in vercel.json,
 * which may repeat it under the number of the matched group.)
 */
function hasExtraQuery(query, path) {
  return Object.entries(query || {}).some(([key, value]) => key !== 'path' && !(/^\d$/.test(key) && value === path));
}

export function createContentHandler(fetchImpl = globalThis.fetch, env = process.env, limiter = createMemoryLimiter(60)) {
  return async function handler(req, res) {
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader('X-Content-Type-Options', 'nosniff');
    if (req.method !== 'GET' && req.method !== 'HEAD') {
      res.setHeader('Cache-Control', 'no-store');
      return res.status(405).json({ error: 'Method not allowed' });
    }
    const path = String(req.query?.path || '');
    if (!PATH_RX.test(path) || hasExtraQuery(req.query, path)) {
      res.setHeader('Cache-Control', 'public, s-maxage=3600');
      return res.status(404).json({ error: 'Not found' });
    }
    const repo = env.GITHUB_CONTENT_REPO || '';
    if (!/^[\w.-]+\/[\w.-]+$/.test(repo)) {
      res.setHeader('Cache-Control', 'no-store');
      return res.status(503).json({ error: 'Content hosting is not configured' });
    }

    // Only what the CDN has no copy of comes here.
    if (!allowCaller(limiter, req, res)) return;

    const headers = {
      Accept: 'application/vnd.github.raw',
      'User-Agent': 'spizarnia-content',
      'X-GitHub-Api-Version': '2022-11-28',
    };
    if (env.GITHUB_CONTENT_TOKEN) headers.Authorization = `Bearer ${env.GITHUB_CONTENT_TOKEN}`;
    let r;
    try {
      r = await fetchImpl(`https://api.github.com/repos/${repo}/contents/${path}?ref=${PACK_BRANCH}`, {
        headers,
        signal: AbortSignal.timeout(8000),
      });
    } catch {
      res.setHeader('Cache-Control', 'no-store');
      return res.status(502).json({ error: 'Content source unavailable' });
    }
    if (r.status === 404) {
      res.setHeader('Cache-Control', 'public, s-maxage=60');
      return res.status(404).json({ error: 'Not found' });
    }
    const bytes = r.ok ? Buffer.from(await r.arrayBuffer()) : null;
    if (!bytes || bytes.length > MAX_BYTES) {
      res.setHeader('Cache-Control', 'no-store');
      return res.status(502).json({ error: 'Content source unavailable' });
    }

    res.setHeader('Content-Type', TYPES[path.split('.').pop()]);
    // Photos are named by their SHA-256, so a name never changes meaning. The pack itself is
    // re-read every few minutes; phones check for a newer one every 6 hours anyway.
    res.setHeader(
      'Cache-Control',
      path.startsWith('photos/')
        ? 'public, max-age=86400, s-maxage=31536000, immutable'
        : 'public, max-age=0, s-maxage=600, stale-while-revalidate=3600',
    );
    res.status(200);
    return res.end(req.method === 'HEAD' ? undefined : bytes);
  };
}

export default createContentHandler();

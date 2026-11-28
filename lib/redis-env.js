/**
 * Upstash REST credentials. Vercel Storage names the variables after the prefix chosen when the
 * database is connected (SPIZARNIA_KV_REST_API_*); older setups use UPSTASH_REDIS_REST_* or KV_REST_API_*.
 * A URL and token are always taken from the same pair.
 */
const PAIRS = [
  ['SPIZARNIA_KV_REST_API_URL', 'SPIZARNIA_KV_REST_API_TOKEN'],
  ['UPSTASH_REDIS_REST_URL', 'UPSTASH_REDIS_REST_TOKEN'],
  ['KV_REST_API_URL', 'KV_REST_API_TOKEN'],
];

export function redisCredentials(env = process.env) {
  for (const [u, t] of PAIRS) {
    if (env[u] && env[t]) return { url: env[u], token: env[t] };
  }
  return null;
}

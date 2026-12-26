import { generateKeyPairSync, sign } from 'node:crypto';

export function createMockRes() {
  return {
    statusCode: 200,
    headers: {},
    body: null,
    setHeader(k, v) { this.headers[k] = v; },
    status(code) { this.statusCode = code; return this; },
    json(payload) { this.body = payload; return this; },
    end() { return this; },
  };
}

/** In-memory subset of the Upstash Redis client (values kept as strings, like Redis). */
export function createFakeRedis() {
  const hashes = new Map();
  const strings = new Map();
  const sets = new Map();
  const lists = new Map();
  const hash = (k) => { if (!hashes.has(k)) hashes.set(k, new Map()); return hashes.get(k); };
  const list = (k) => { if (!lists.has(k)) lists.set(k, []); return lists.get(k); };
  const norm = (i, len) => (i < 0 ? len + i : i);
  return {
    async hget(k, f) { return hashes.get(k)?.get(f) ?? null; },
    async hset(k, obj) { for (const [f, v] of Object.entries(obj)) hash(k).set(f, String(v)); return 1; },
    async hgetall(k) { const h = hashes.get(k); return h && h.size ? Object.fromEntries(h) : null; },
    async hdel(k, ...fs) { let n = 0; for (const f of fs) if (hashes.get(k)?.delete(f)) n++; return n; },
    async hlen(k) { return hashes.get(k)?.size || 0; },
    async get(k) { return strings.get(k) ?? null; },
    async mget(...ks) { return ks.map((k) => strings.get(k) ?? null); },
    async set(k, v) { strings.set(k, String(v)); return 'OK'; },
    async del(k) { return strings.delete(k) ? 1 : 0; },
    async incr(k) { const n = Number(strings.get(k) || 0) + 1; strings.set(k, String(n)); return n; },
    async expire() { return 1; },
    async persist() { return 1; },
    async sadd(k, m) { if (!sets.has(k)) sets.set(k, new Set()); sets.get(k).add(m); return 1; },
    async smembers(k) { return [...(sets.get(k) || [])]; },
    async lpush(k, ...vs) { list(k).unshift(...vs.reverse()); return list(k).length; },
    async lrange(k, a, b) { const l = list(k); return l.slice(norm(a, l.length), norm(b, l.length) + 1); },
    async ltrim(k, a, b) { const l = list(k); lists.set(k, l.slice(norm(a, l.length), norm(b, l.length) + 1)); return 'OK'; },
    async lrem(k, _c, v) { const l = list(k); lists.set(k, l.filter((x) => x !== v)); return l.length - lists.get(k).length; },
  };
}

/** A phone: EC P-256 key pair, signs envelopes exactly like the Android client. */
export function createDevice() {
  const { privateKey, publicKey } = generateKeyPairSync('ec', { namedCurve: 'prime256v1' });
  const publicKeyB64 = publicKey.export({ type: 'spki', format: 'der' }).toString('base64');
  return {
    envelope(payloadObj) {
      const payload = JSON.stringify(payloadObj);
      const signature = sign('sha256', Buffer.from(payload), { key: privateKey, dsaEncoding: 'der' }).toString('base64');
      return { payload, publicKey: publicKeyB64, signature };
    },
  };
}

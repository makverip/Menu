import { createHash, createPublicKey, timingSafeEqual, verify } from 'node:crypto';

/**
 * Shared request security for the community endpoints.
 *
 * Every write from the app is a signed envelope:
 *   { payload: "<JSON string>", publicKey: "<base64 X.509 SPKI, EC P-256>", signature: "<base64 DER ECDSA-SHA256>" }
 * The key pair lives in the phone's Android Keystore and never leaves it, so the device id
 * (hash of the public key) is stable and cannot be borrowed by another client.
 * No account, name, e-mail or raw IP address is stored.
 */

export const MAX_CLOCK_SKEW_MS = 10 * 60 * 1000;

export function sha256Hex(input) {
  return createHash('sha256').update(input).digest('hex');
}

export function parseStored(value) {
  if (value == null) return null;
  if (typeof value === 'object') return value;
  try {
    return JSON.parse(value);
  } catch {
    return null;
  }
}

/**
 * Verifies a signed envelope. Returns { deviceId, payload } or { error }.
 * `maxPayload` is in characters; a whole recipe offered for everyone needs more than a vote.
 */
export function verifyDeviceEnvelope(body, now = Date.now(), maxPayload = 4000) {
  if (!body || typeof body !== 'object') return { error: 'Missing body' };
  const { payload, publicKey, signature } = body;
  if (typeof payload !== 'string' || payload.length > maxPayload) return { error: 'Invalid payload' };
  if (typeof publicKey !== 'string' || publicKey.length > 400) return { error: 'Invalid key' };
  if (typeof signature !== 'string' || signature.length > 200) return { error: 'Invalid signature' };

  let keyDer;
  let key;
  try {
    keyDer = Buffer.from(publicKey, 'base64');
    key = createPublicKey({ key: keyDer, format: 'der', type: 'spki' });
  } catch {
    return { error: 'Invalid key' };
  }
  if (key.asymmetricKeyType !== 'ec' || key.asymmetricKeyDetails?.namedCurve !== 'prime256v1') {
    return { error: 'Unsupported key' };
  }

  let ok = false;
  try {
    ok = verify('sha256', Buffer.from(payload, 'utf8'), { key, dsaEncoding: 'der' }, Buffer.from(signature, 'base64'));
  } catch {
    ok = false;
  }
  if (!ok) return { error: 'Bad signature' };

  let parsed;
  try {
    parsed = JSON.parse(payload);
  } catch {
    return { error: 'Invalid payload' };
  }
  if (!parsed || typeof parsed !== 'object') return { error: 'Invalid payload' };
  const ts = Number(parsed.ts);
  if (!Number.isFinite(ts) || Math.abs(now - ts) > MAX_CLOCK_SKEW_MS) return { error: 'Stale request' };

  return { deviceId: sha256Hex(keyDer).slice(0, 32), payload: parsed };
}

/**
 * Coarse network id: IPv4 /24 or IPv6 /48, salted and hashed. Used only to require that
 * agreeing votes come from different networks and for rate limits; the address itself is never stored.
 */
export function networkKey(req, salt = process.env.NETWORK_SALT || 'spizarnia-network-v1') {
  const fwd = String(req.headers?.['x-forwarded-for'] || '');
  const ip = (fwd.split(',')[0] || req.socket?.remoteAddress || 'unknown').trim();
  let prefix = ip;
  if (/^\d+\.\d+\.\d+\.\d+$/.test(ip)) {
    prefix = ip.split('.').slice(0, 3).join('.');
  } else if (ip.includes(':')) {
    const v4 = ip.match(/(\d+\.\d+\.\d+)\.\d+$/);
    prefix = v4 ? v4[1] : ip.split(':').slice(0, 3).join(':');
  }
  return sha256Hex(`${salt}|${prefix}`).slice(0, 16);
}

/** Constant-time check of "Authorization: Bearer <ADMIN_TOKEN>". */
export function isAdmin(req, token = process.env.ADMIN_TOKEN) {
  if (!token || token.length < 24) return false;
  const header = String(req.headers?.authorization || '');
  const given = header.startsWith('Bearer ') ? header.slice(7) : '';
  const a = createHash('sha256').update(given).digest();
  const b = createHash('sha256').update(token).digest();
  return given.length > 0 && timingSafeEqual(a, b);
}

const BLOCKED_WORDS = [
  'kurw', 'chuj', 'huj', 'pierdol', 'pierdal', 'jeban', 'jebac', 'jebie', 'pizd', 'cipa', 'spierdal',
  'хуй', 'хуё', 'пизд', 'бляд', 'єбан', 'ебан', 'ебат', 'єбат', 'сука',
  'fuck', 'shit', 'cunt', 'nigger', 'nigga',
];

// Food words that start with a blocked stem ("shitake" mushrooms).
const ALLOWED_WORDS = ['shiitake', 'shitake'];

// Stems count where a word starts, also after a Polish or Ukrainian verb prefix ("wypierdalaj",
// "нахуй"), not anywhere inside a word: "marcipan" contains "cipa".
const VERB_PREFIXES = [
  'wy', 'od', 'ode', 'za', 'roz', 'prze', 'po', 'na', 'do', 'pod', 'nad', 'przy', 'ob', 'ws', 'ze', 'we', 'u', 'w', 's', 'z', 'o',
  'на', 'по', 'за', 'від', 'роз', 'ви', 'при', 'до', 'об', 'у', 'с', 'з', 'о',
];
const BLOCKED_RX = new RegExp(`(?:^|[^\\p{L}])(?:${VERB_PREFIXES.join('|')})?(?:${BLOCKED_WORDS.join('|')})`, 'u');
const ALLOWED_RX = new RegExp(`(?:^|[^\\p{L}])(?:${ALLOWED_WORDS.join('|')})\\p{L}*`, 'gu');

/** Rejects links, contact details and obvious abuse in user-provided text. */
export function textRejectionReason(text) {
  const t = String(text || '').toLowerCase();
  if (/(https?:\/\/|www\.|\b[a-z0-9-]+\.(com|pl|net|org|ru|ua|io|info|xyz|top|link|ly)\b)/i.test(t)) return 'links';
  if (/[a-z0-9._%+-]+@[a-z0-9.-]+\.[a-z]{2,}/i.test(t)) return 'email';
  if (/(\+?\d[\s-]?){9,}/.test(t)) return 'phone';
  if (/[<>{}]|javascript:/i.test(t)) return 'markup';
  if (BLOCKED_RX.test(t.replace(ALLOWED_RX, ' '))) return 'abuse';
  return null;
}

/** Fixed-window counter. Returns true while the caller is within `limit` per `windowSec`. */
export async function withinLimit(redis, key, limit, windowSec) {
  const n = await redis.incr(key);
  if (n === 1) await redis.expire(key, windowSec);
  return n <= limit;
}

export function setCors(res, methods = 'GET, POST, OPTIONS') {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', methods);
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type, Authorization');
  res.setHeader('Cache-Control', 'no-store');
}

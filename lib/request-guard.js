// What every public endpoint does with a caller's address, kept in one place: how it is hidden,
// how often it may ask, and what may reach the log when something fails.

import { createHash } from 'node:crypto';
import { redisCredentials } from './redis-env.js';

export function sha256Hex(input) {
  return createHash('sha256').update(input).digest('hex');
}

/**
 * The secret mixed into every stored address hash. NETWORK_SALT when it is set; otherwise it is
 * derived from the database token, which exists wherever there is a database to store a hash in.
 * The constant is left only for a machine with neither (tests).
 */
export function networkSalt(env = process.env) {
  if (env.NETWORK_SALT) return env.NETWORK_SALT;
  const token = redisCredentials(env)?.token;
  return token ? sha256Hex(`spizarnia-network|${token}`) : 'spizarnia-network-v1';
}

export function clientIp(req) {
  const fwd = req.headers?.['x-forwarded-for'];
  const first = (Array.isArray(fwd) ? fwd[0] : fwd || '').split(',')[0].trim();
  return first || req.headers?.['x-real-ip'] || req.socket?.remoteAddress || 'unknown';
}

/**
 * The first [groups] groups of an IPv6 address, zeros left out by "::" included; an IPv4 address as it
 * is, also when it is written inside an IPv6 one.
 */
export function addressPrefix(ip, groups) {
  const v4 = ip.match(/\d+\.\d+\.\d+\.\d+$/);
  if (v4) return v4[0];
  if (!ip.includes(':')) return ip;
  const [head, tail] = ip.toLowerCase().split('%')[0].split('::');
  const left = head ? head.split(':') : [];
  const right = tail ? tail.split(':') : [];
  const zeros = tail === undefined ? 0 : Math.max(0, 8 - left.length - right.length);
  return [...left, ...Array(zeros).fill('0'), ...right]
    .slice(0, groups)
    .map((g) => g.replace(/^0+(?=.)/, ''))
    .join(':');
}

/** Whom a limit per address counts: one IPv6 customer has a whole /64 and can change addresses at will. */
export function callerAddress(req) {
  return addressPrefix(clientIp(req), 4);
}

/** Name of a limit's counter for [value] (an address, a family code): the value itself is not in it. */
export function limitKey(value, salt = networkSalt()) {
  return sha256Hex(`${salt}|limit|${value}`).slice(0, 32);
}

/**
 * A limit kept in the memory of one server instance: it costs no database command, so a flood of
 * requests stops here and does not use up the database that also holds the families' lists.
 */
export function createMemoryLimiter(max, windowMs = 60_000, now = () => Date.now()) {
  const MAX_CALLERS = 5000;
  const callers = new Map();
  return {
    limit(key) {
      const t = now();
      let seen = callers.get(key);
      if (!seen || t >= seen.reset) {
        if (callers.size >= MAX_CALLERS) {
          for (const [k, v] of callers) if (t >= v.reset) callers.delete(k);
          if (callers.size >= MAX_CALLERS) callers.delete(callers.keys().next().value);
        }
        seen = { count: 0, reset: t + windowMs };
        callers.set(key, seen);
      }
      seen.count += 1;
      return { success: seen.count <= max, reset: seen.reset };
    },
  };
}

/**
 * [first] is asked before [second]: a memory limiter in front of a database one, so that a caller who is
 * already over the limit costs no database command.
 */
export function limitInOrder(first, second) {
  return {
    async limit(key) {
      const answer = await first.limit(key);
      return answer.success ? second.limit(key) : answer;
    },
  };
}

export function sendTooMany(res, reset, now = Date.now()) {
  const retryAfter = Math.max(1, Math.ceil(((reset ?? now) - now) / 1000));
  res.setHeader('Retry-After', String(retryAfter));
  return res.status(429).json({ error: 'Too many requests' });
}

/** True when the caller may go on; otherwise the 429 is already sent. */
export function allowCaller(limiter, req, res) {
  const { success, reset } = limiter.limit(callerAddress(req));
  if (success) return true;
  sendTooMany(res, reset);
  return false;
}

/**
 * An error for the log. The database client repeats the whole command in its message ("command
 * was: ..."), and a command holds the family code and everything the family saved.
 */
export function errorForLog(error) {
  const name = error?.name || 'Error';
  const message = String(error?.message ?? error ?? '').split(/,?\s*command was/i)[0].slice(0, 300);
  return `${name}: ${message}`;
}

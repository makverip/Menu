import { Redis } from '@upstash/redis';
import { redisCredentials } from '../lib/redis-env.js';

function getRedisClient() {
  const url = redisCredentials()?.url;
  const token = redisCredentials()?.token;
  if (!url || !token) return null;
  return new Redis({ url, token });
}

function sanitizeCode(raw) {
  return String(raw || '')
    .toUpperCase()
    .replace(/[^A-Z0-9_-]/g, '')
    .slice(0, 24);
}

export default async function handler(req, res) {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET, PUT, OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type');

  if (req.method === 'OPTIONS') {
    return res.status(200).end();
  }

  const redis = getRedisClient();
  if (!redis) {
    return res.status(503).json({
      error: 'Cloud sync is not configured (missing Upstash Redis environment variables)',
    });
  }

  try {
    const code = sanitizeCode(req.query?.code || req.body?.code);
    if (!code || code.length < 3) {
      return res.status(400).json({ error: 'Вкажіть сімейний код (мін. 3 символи)' });
    }

    const key = `kitchen_family:${code}`;

    if (req.method === 'GET') {
      const raw = await redis.get(key);
      if (!raw) {
        return res.status(200).json({ found: false, state: null });
      }
      const state = typeof raw === 'string' ? JSON.parse(raw) : raw;
      return res.status(200).json({ found: true, state });
    }

    if (req.method === 'PUT') {
      const { state } = req.body || {};
      if (!state || typeof state !== 'object') {
        return res.status(400).json({ error: 'Некоректний формат стану' });
      }

      const payload = {
        ...state,
        updatedAt: new Date().toISOString(),
      };

      await redis.set(key, JSON.stringify(payload));
      return res.status(200).json({ success: true, updatedAt: payload.updatedAt });
    }

    return res.status(405).json({ error: 'Метод не підтримується' });
  } catch (error) {
    console.error('Family API error:', error);
    return res.status(500).json({ error: 'Помилка сервера синхронізації' });
  }
}

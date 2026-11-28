// /api/menu.js
import { Redis } from '@upstash/redis';
import { redisCredentials } from '../lib/redis-env.js';

const redis = new Redis({
  url: redisCredentials()?.url,
  token: redisCredentials()?.token,
});

export default async function handler(req, res) {
  // Додаємо CORS заголовки для роботи з різних доменів
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET, POST, PUT, DELETE, OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type');

  // Обробка preflight запитів
  if (req.method === 'OPTIONS') {
    return res.status(200).end();
  }

  try {
    if (req.method === 'GET') {
      // Отримуємо всі дані меню
      const menu = (await redis.hgetall('menu')) || {};
      
      // Парсимо JSON дані
      const parsedMenu = {};
      for (const [key, value] of Object.entries(menu)) {
        try {
          parsedMenu[key] = JSON.parse(value);
        } catch (e) {
          parsedMenu[key] = { title: value, price: null };
        }
      }
      
      return res.status(200).json(parsedMenu);
    }

    if (req.method === 'POST') {
      // Додаємо нову позицію в меню
      const { id, title, price, category } = req.body;
      
      if (!id || !title) {
        return res.status(400).json({ error: 'ID та title обов\'язкові' });
      }

      await redis.hset('menu', { 
        [id]: JSON.stringify({ 
          title, 
          price: price || null, 
          category: category || 'other',
          createdAt: new Date().toISOString()
        }) 
      });
      
      return res.status(201).json({ success: true, id });
    }

    if (req.method === 'PUT') {
      // Оновлюємо існуючу позицію
      const { id, title, price, category } = req.body;
      
      if (!id) {
        return res.status(400).json({ error: 'ID обов\'язковий для оновлення' });
      }

      // Перевіряємо чи існує позиція
      const existing = await redis.hget('menu', id);
      if (!existing) {
        return res.status(404).json({ error: 'Позицію не знайдено' });
      }

      const existingData = JSON.parse(existing);
      const updatedData = {
        ...existingData,
        title: title || existingData.title,
        price: price !== undefined ? price : existingData.price,
        category: category || existingData.category,
        updatedAt: new Date().toISOString()
      };

      await redis.hset('menu', { [id]: JSON.stringify(updatedData) });
      return res.status(200).json({ success: true, data: updatedData });
    }

    if (req.method === 'DELETE') {
      // Видаляємо позицію з меню
      const { id } = req.body;
      
      if (!id) {
        return res.status(400).json({ error: 'ID обов\'язковий для видалення' });
      }

      const deleted = await redis.hdel('menu', id);
      
      if (deleted === 0) {
        return res.status(404).json({ error: 'Позицію не знайдено' });
      }

      return res.status(204).end();
    }

    // Метод не підтримується
    return res.status(405).json({ error: 'Метод не підтримується' });

  } catch (error) {
    console.error('API Error:', error);
    return res.status(500).json({ 
      error: 'Внутрішня помилка сервера',
      details: process.env.NODE_ENV === 'development' ? error.message : undefined
    });
  }
}

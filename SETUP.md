# 🔧 Налаштування змінних середовища

## 📋 Необхідні змінні

Для роботи API потрібні наступні змінні середовища:

```bash
UPSTASH_REDIS_REST_URL=https://your-redis-url.upstash.io
UPSTASH_REDIS_REST_TOKEN=your_redis_token_here
```

## 🚀 Отримання облікових даних Upstash

### 1. Реєстрація та створення бази даних

1. Перейдіть на [https://console.upstash.com/](https://console.upstash.com/)
2. Зареєструйтеся або увійдіть в систему
3. Натисніть **"Create Database"**
4. Введіть назву бази даних (наприклад: `menu-app`)
5. Виберіть регіон найближчий до ваших користувачів
6. Натисніть **"Create"**

### 2. Копіювання облікових даних

1. На сторінці вашої бази даних знайдіть розділ **"REST API"**
2. Скопіюйте:
   - **UPSTASH_REDIS_REST_URL** - URL для підключення
   - **UPSTASH_REDIS_REST_TOKEN** - токен авторизації

## ⚙️ Налаштування у Vercel

### Через веб-інтерфейс:

1. Відкрийте ваш проект у [Vercel Dashboard](https://vercel.com/dashboard)
2. Перейдіть в **Settings**
3. Оберіть **Environment Variables**
4. Додайте змінні:

```
Name: UPSTASH_REDIS_REST_URL
Value: https://your-redis-url.upstash.io

Name: UPSTASH_REDIS_REST_TOKEN  
Value: your_redis_token_here
```

5. Натисніть **Add** для кожної змінної
6. **Redeploy** проект для застосування змін

### Через Vercel CLI:

```bash
vercel env add UPSTASH_REDIS_REST_URL
# Введіть значення URL

vercel env add UPSTASH_REDIS_REST_TOKEN  
# Введіть значення токена

# Перевірка змінних
vercel env ls

# Redeploy з новими змінними
vercel --prod
```

## 🏠 Локальна розробка

### 1. Створіть файл `.env.local`:

```bash
# .env.local
UPSTASH_REDIS_REST_URL=https://your-redis-url.upstash.io
UPSTASH_REDIS_REST_TOKEN=your_redis_token_here
```

### 2. Додайте до .gitignore:

```bash
# Вже додано у .gitignore
.env.local
.env
```

### 3. Локальний запуск:

```bash
# Встановіть залежності  
npm install

# Запустіть локальний сервер
npm run dev
```

## 🔍 Перевірка конфігурації

### 1. Тест API в браузері:

Відкрийте у браузері:
```
https://your-app.vercel.app/api/promos
```

Повинен повернути JSON з полем `promos`.

### 2. Перевірка сімейної синхронізації в консолі браузера:

```javascript
// Сервер сам генерує код сім'ї (клієнт не може обрати свій)
const { code } = await fetch('/api/family/create', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ state: { pantry: [] } }),
}).then(r => r.json());

// Код передається в заголовку, а не в URL
fetch('/api/family', { headers: { 'X-Family-Code': code } })
  .then(r => r.json())
  .then(console.log);
```

## 🚨 Вирішення проблем

### Помилка "UPSTASH_REDIS_REST_URL is not defined"

- ✅ Перевірте правильність назв змінних
- ✅ Переконайтеся що змінні додані в Vercel
- ✅ Зробіть redeploy після додавання змінних

### Помилка 401 Unauthorized

- ✅ Перевірте правильність UPSTASH_REDIS_REST_TOKEN
- ✅ Переконайтеся що токен не містить зайвих пробілів

### Помилка 500 Internal Server Error

- ✅ Перевірте логи у Vercel Dashboard → Functions
- ✅ Переконайтеся що база Redis активна у Upstash

### API не відповідає

- ✅ Перевірте що файли `api/family/index.js`, `api/family/create.js` та `api/promos.js` існують
- ✅ Переконайтеся у правильності структури проекту

## 📊 Моніторинг використання

### Upstash Dashboard:
- Кількість запитів
- Розмір даних
- Пропускна здатність

### Vercel Analytics:
- Кількість викликів функцій
- Час виконання
- Помилки

## 💡 Поради з оптимізації

1. **Кешування**: Upstash автоматично кешує дані
2. **Ліміти**: Безкоштовний план має обмеження на кількість запитів
3. **Регіон**: Виберіть регіон ближче до ваших користувачів
4. **Backup**: Upstash автоматично створює резервні копії

---

**💬 Потрібна допомога?** Перевірте [документацію Upstash](https://docs.upstash.com/) або [підтримку Vercel](https://vercel.com/support).

## 🛡️ Спільний каталог, пропозиції та модерація

Додаткові змінні у Vercel:

```
ADMIN_TOKEN=<випадковий рядок, щонайменше 24 символи>   # /admin.html та експорт штрихкодів
NETWORK_SALT=<випадковий рядок>                          # бажано: сіль для хешів мереж; без неї береться похідна від токена бази
PROMO_ADMIN_TOKEN=<інший випадковий рядок>               # окремий токен для збору акцій; той самий задайте в секретах GitHub
GITHUB_CONTENT_TOKEN=<fine-grained token лише на цей репозиторій: Contents + Pull requests, read and write>
GITHUB_CONTENT_REPO=makverip/Menu                        # для кнопки «Створити PR» у /admin.html
```

Підписаний пакет зі стравами, фото й штрихкодами та налаштування GitHub описані в [content/README.md](content/README.md).

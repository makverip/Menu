# Вміст застосунку: страви, фото, спільні штрихкоди

Усе, що застосунок отримує віддалено, приходить **одним підписаним пакетом** (`pack.json` + `pack.json.sig`).
Телефон приймає пакет лише тоді, коли підпис збігається з публічним ключем, вшитим у застосунок
(`content/signing-public-key.txt` = `ContentPackSync.PUBLIC_KEY_B64`), а версія новіша за поточну.
Кожне фото перевіряється за SHA-256 з підписаного пакета. Тому хостинг (GitHub Pages, Vercel)
не має змоги щось підмінити.

## Як змінити вміст (запит на зміну = pull request)

1. Відредагуйте `content/recipes.json` і/або покладіть фото в `content/photos/` (WebP/JPEG/PNG, до 700 КБ).
2. Відкрийте pull request: GitHub Actions перевірить формат (`node tools/content/build-pack.mjs --check`), секрети при цьому не використовуються.
3. Після злиття в `main` workflow **Content pack** збере, підпише й опублікує пакет. Телефони підхоплять його протягом ~6 годин після запуску застосунку.

`recipes.json` описує **повний стан** змін (не різницю): якщо прибрати запис, зміна зникне з телефонів.

```json
{
  "recipes": [
    {
      "id": "pl_zurek",
      "titlePl": "Żurek", "titleUk": "Журек",
      "categoryId": "lunch", "timeMinutes": 60, "baseServings": 4, "emoji": "🥣",
      "ingredients": [
        { "ingredientId": "sausage", "namePl": "Kiełbasa", "nameUk": "Ковбаса", "quantity": 300, "unitCode": "g" }
      ],
      "stepsPl": ["…"], "stepsUk": ["…"],
      "photo": "photos/zurek.webp",
      "photoCredit": "© Автор · CC BY-SA 4.0 · Wikimedia Commons"
    }
  ],
  "photoOverrides": [
    { "recipeId": "rec_bigos", "photo": "photos/bigos.webp", "photoCredit": "© Автор · CC0 · Wikimedia Commons" }
  ],
  "removedRecipeIds": []
}
```

- `id` з тим самим значенням, що й у вбудованого рецепта (`rec_…`), повністю замінює його. Рецепти, які користувач створив сам, пакет ніколи не змінює і не видаляє.
- `categoryId`: `breakfast` | `lunch` | `snack`; `unitCode`: `g kg ml l pcs tbsp tsp`.
- `photoCredit` обов'язковий для кожного фото, бо ліцензії CC BY/BY-SA вимагають вказувати автора.

## Спільні штрихкоди

Назви, які користувачі дають невідомим штрихкодам, надходять на `/api/products` як **голоси, підписані ключем пристрою**
(Android Keystore). Для всіх назва з'являється, лише коли:

- ≥ 3 різні пристрої дали схожу назву (нечітке порівняння),
- ці пристрої з ≥ 2 різних мереж,
- ця назва має ≥ 70% усіх голосів за штрихкод.

Один пристрій має один голос на штрихкод. Щодня workflow додає прийняті штрихкоди в підписаний пакет,
тож вони працюють офлайн. Модерація (зафіксувати чи заблокувати назву, заблокувати пристрій): `/admin.html`.

## Пропозиції користувачів

У застосунку є «Запропонувати зміну» на сторінці рецепта і «Запропонувати страву» в профілі.
Пропозиції бувають лише текстовими: фото користувачі не завантажують. Вони потрапляють у чергу `/admin.html`,
а якщо задано `GITHUB_ISSUES_TOKEN`, ще й у GitHub Issues. Схвалену зміну ви вносите pull request'ом у цю папку.

## Налаштування (одноразово)

| Де | Назва | Значення |
|---|---|---|
| GitHub → Settings → Secrets → Actions | `CONTENT_SIGNING_KEY` | вміст приватного ключа (PEM) |
| GitHub → Settings → Secrets → Actions | `ADMIN_TOKEN` | той самий токен, що у Vercel |
| GitHub → Settings → Variables → Actions | `PRODUCTS_EXPORT_URL` | `https://<ваш-домен-vercel>/api/products?export=1` |
| GitHub → Settings → Pages | Source | **GitHub Actions** |
| Vercel → Environment Variables | `ADMIN_TOKEN` | випадковий рядок ≥ 24 символів |
| Vercel → Environment Variables | `NETWORK_SALT` | випадковий рядок (необов'язково) |
| Vercel → Environment Variables | `GITHUB_ISSUES_TOKEN`, `GITHUB_ISSUES_REPO` | необов'язково, для дублювання пропозицій в Issues |

Ключ підпису створюють один раз: `node tools/content/keygen.mjs <шлях-поза-репозиторієм>.pem`.
Приватний ключ **ніколи** не комітьте. Якщо він загубиться, створіть новий, а новий публічний ключ
доведеться випустити в оновленні застосунку.

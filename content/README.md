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

### Де лежить пакет

Пакет підписується лише в GitHub Actions: приватний ключ ніколи не потрапляє у Vercel. Workflow кладе готові файли
в гілку `content-pack` (один коміт, без історії), а Vercel віддає їх за адресою `https://<домен>/content/…`
(`api/content.js`, кеш CDN: пакет — 10 хв, фото — назавжди, бо назва = SHA-256). Поки репозиторій публічний,
той самий пакет іде ще й на GitHub Pages. Застосунок пробує спершу Vercel, потім GitHub Pages; старі версії —
навпаки, тож після закриття репозиторію вони теж перейдуть на Vercel.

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
- `categoryId`: `breakfast` | `soup` | `lunch` | `snack`; `cuisineId` (необов'язково, за замовчуванням `home_classic`):
  `ukrainian polish italian asian mexican mediterranean georgian home_classic`.
- `unitCode`: `g kg ml l pcs tbsp tsp pack`, а також `slice` (kromka) і `clove` (ząbek). Останні дві лише в рецептах, не в штрихкодах.
  Повний перелік правил: `lib/recipe-validate.js`, а на телефоні `ContentPackParser`; ці два переліки мають збігатися.
- `photoCredit` обов'язковий для кожного фото, бо ліцензії CC BY/BY-SA вимагають вказувати автора.

## Вбудовані рецепти (`content/catalog/`)

Рецепти, що входять в APK, лежать у `content/catalog/<id>.json` (один файл на рецепт; поля як у `Recipe`:
`id, titlePl, titleUk, categoryId, cuisineId, timeMinutes, baseServings, emoji, imageUrl, ingredients, stepsPl, stepsUk`).
Фото лишаються в `android/app/src/main/assets/recipes/` (`imageUrl = "asset:///recipes/…"`), атрибуція — у `CREDITS.json` там само.
Порядок задає `content/catalog/_index.json` (`order`); файли, яких там немає, ідуть після них за алфавітом id.

Після зміни запустіть `node tools/content/build-catalog.mjs`: він перевіряє рецепти (`lib/recipe-validate.js`) і збирає
`android/app/src/main/assets/recipes/catalog.json` (`format`, `contentHash` = SHA-256 масиву рецептів, `recipes`).
Невідомі поля передаються без змін. `--check` (його запускає `npm test`) падає, якщо asset застарів.
Застосунок при кожному відкритті БД порівнює `contentHash` зі збереженим і за потреби оновлює вбудовані рецепти
(улюблені зберігаються), тож нова версія БД для нових рецептів не потрібна.

## Спільні штрихкоди

Назви, які користувачі дають невідомим штрихкодам, надходять на `/api/products` як **голоси, підписані ключем пристрою**
(ключ зберігається в захищеному сховищі телефона). Голоси лише пропонують. Назва стає в чергу до модератора, коли:

- ≥ 3 різні пристрої дали схожу назву (нечітке порівняння),
- ці пристрої з ≥ 2 різних мереж,
- ця назва має ≥ 70% усіх голосів за штрихкод.

Один пристрій має один голос на штрихкод. Для всіх назва з'являється лише після кнопки **«Схвалити»** у `/admin.html`
(розділ «Назви штрихкодів, що чекають схвалення»); перед цим її можна виправити. Щодня workflow додає схвалені штрихкоди
в підписаний пакет, тож вони працюють офлайн. Там само можна зафіксувати чи заблокувати назву й заблокувати пристрій.
Голоси й записи про пристрої зберігаються рік після останнього голосу.

## Пропозиції користувачів

У застосунку є «Запропонувати зміну» на сторінці рецепта і «Запропонувати страву» в профілі.
Ці пропозиції бувають лише текстовими: фото користувачі не завантажують. Вони потрапляють у чергу `/admin.html`,
а схвалену зміну ви вносите pull request'ом у цю папку.

### Рецепти «для всіх»

Власний рецепт можна «Запропонувати для всіх» зі сторінки рецепта. Телефон надсилає лише назву, інгредієнти
(тільки продукти з каталогу) і кроки, причому тільки після позначки згоди. Фото, ім'я та сім'я не надсилаються.
Сервер перевіряє рецепт тими самими правилами, що й `build-pack.mjs` (`lib/recipe-validate.js`), і сам дає йому id
`community_…`, тож користувач не може підмінити вбудований рецепт.

У `/admin.html` такий рецепт показується з переглядом і JSON, який можна виправити (переклад `titlePl`/`stepsPl`).
Кнопка **«Створити PR»** відкриває pull request, що додає рецепт у `content/recipes.json` у гілці `community/<id>`.
На телефони рецепт потрапляє лише після того, як ви переглянете й зіллєте цей PR. Фото (з ліцензією) за бажання
додайте в ту саму гілку. **«Відхилити»** прибирає рецепт із черги. Автор бачить статус у застосунку:
«На розгляді», «Прийнято», «Додано для всіх» або «Не прийнято».

Що й де зберігається, описано для користувачів у `public/privacy.html` (`/privacy.html`).

## Налаштування (одноразово)

| Де | Назва | Значення |
|---|---|---|
| GitHub → Settings → Secrets → Actions | `CONTENT_SIGNING_KEY` | вміст приватного ключа (PEM) |
| GitHub → Settings → Secrets → Actions | `ADMIN_TOKEN` | той самий токен, що у Vercel |
| GitHub → Settings → Variables → Actions | `PRODUCTS_EXPORT_URL` | `https://<ваш-домен-vercel>/api/products?export=1` |
| GitHub → Settings → Pages | Source | **GitHub Actions** (поки репозиторій публічний) |
| Vercel → Environment Variables | `ADMIN_TOKEN` | випадковий рядок ≥ 24 символів |
| Vercel → Environment Variables | `NETWORK_SALT` | випадковий рядок (бажано) |
| Vercel → Environment Variables | `GITHUB_CONTENT_TOKEN` | fine-grained токен лише на цей репозиторій: Contents і Pull requests — Read and write (для `/content` і «Створити PR») |
| Vercel → Environment Variables | `GITHUB_CONTENT_REPO` | `власник/репозиторій`, напр. `makverip/Menu` |

### Як зробити репозиторій приватним

1. Задайте у Vercel `GITHUB_CONTENT_REPO` і `GITHUB_CONTENT_TOKEN` та задеплойте `main`.
2. Запустіть workflow **Content pack** вручну (Actions → Content pack → Run workflow), щоб з'явилася гілка `content-pack`.
3. Перевірте, що `https://<домен>/content/pack.json` відкривається.
4. GitHub → Settings → General → Danger Zone → **Change visibility → Private**.
5. GitHub → Settings → Secrets and variables → Actions → Variables: `PUBLISH_TO_PAGES` = `false`
   (на безкоштовному плані GitHub Pages для приватних репозиторіїв недоступні).

Ключ підпису створюють один раз: `node tools/content/keygen.mjs <шлях-поза-репозиторієм>.pem`.
Приватний ключ **ніколи** не комітьте. Якщо він загубиться, створіть новий, а новий публічний ключ
доведеться випустити в оновленні застосунку.

## Рецепт v2: структуровані кроки й таксономія

Нові поля необов'язкові, `format: 1` пакета не змінюється. Словники (тип страви, прийоми їжі, теги, дії, посуд,
вогонь, режими духовки, масштабування, вихід, розділи) лежать у `content/schema/vocab.json`; застосунок має ту саму
копію в `RecipeVocab.kt` (тест звіряє їх). Повний приклад: `test/fixtures/pack-v2.json` (`source`).

- Рецепт: `schema: 2`, `courseId`, `mealTimes`, `tags`, `difficulty` (1–3), `activeMinutes`, `prepAhead`
  (`[{textPl, textUk, minutesBefore}]`), `yieldMode` (`portions|pieces|pan`) і `yieldCount`, `seasonMonths`,
  `popularity` (0–100), `steps`.
- Інгредієнт: `key` (коли той самий продукт іде у два місця), `section`, `optional`, `scaling`
  (`linear|fixed|to_taste`), `notePl/noteUk`.
- Крок: `{ id, action, textPl, textUk, uses: [{key, part}], timer: {minSec, maxSec, labelPl, labelUk}, heat,
  oven: {celsius, mode, preheat}, tools, background, after, sectionPl/Uk, cuePl/Uk }`.
- `tools` — посуд для кроку. Якщо потрібна друга така сама каструля чи сковорода, поки перша зайнята, впишіть її двічі:
  `["pot", "pot"]`; у списку перед готуванням буде «каструля ×2». Маленька каструля для яєць чи соусу — `saucepan`.
- Токени в тексті кроку: `{i:key}`, `{i:key|відмінкова форма}`, `{q:1800 ml}`.
- `part` — яку частину продукту крок кладе: частки одного продукту разом дають 1. Частка менша за 1 лише там, де
  текст називає порцію («половину», «решту»). Крок, який тільки згадує продукт, відміряний в іншому кроці
  («розпушіть кускус»), пише `"part": 0`: застосунок показує назву без кількості. Старі версії відкидають таке
  значення й показують біля згадки всю кількість.

Автор пише лише `courseId` і `steps`: `categoryId` і `stepsPl/stepsUk` для старих версій застосунку генеруються
(`lib/recipe-render.js`) і в пакеті, і у вбудованому каталозі («Podsmaż cebulę (2 szt.)»).

Перевірка (`lib/recipe-validate.js`): невідоме значення словника відкидається з попередженням (рецепт лишається);
помилки — токен із неіснуючим `key`, різні токени в PL і UK, таймер поза 5 с – 24 год або `maxSec < minSec`,
духовка поза 50–300 °C, `after` не на попередній крок, понад 40 кроків. Попередження — інгредієнт не використано
в жодному кроці, сума `part` ≠ 1 (±0,05), частка без слова про порцію в тексті, тривалість у тексті без таймера
(крім кроку `wash`: миття таймера не має, навіть коли текст називає час).
У вбудованому каталозі попереджень не має бути жодного (`tests/catalog.test.js`).

Перевірити окремі файли каталогу, не чіпаючи asset (зручно, коли кілька людей конвертують рецепти паралельно):

```
node tools/content/build-catalog.mjs --validate                       # усі файли
node tools/content/build-catalog.mjs --validate --only rec_bigos,rec_borscht
```

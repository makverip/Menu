// Writes PROMPTS.md: every product picture with its full prompt and target file name, ticked when
// raw/ already has the picture. For checking and generating the pack by hand.
//   node tools/product-pack/export-prompts.mjs
import { existsSync, readFileSync, readdirSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { STYLE } from './style.mjs';

const here = dirname(fileURLToPath(import.meta.url));
const products = JSON.parse(readFileSync(join(here, 'products.json'), 'utf8'));
// A picture that stands for several products has its own wording, as in generate.mjs.
const shared = JSON.parse(readFileSync(join(here, 'shared-subjects.json'), 'utf8'));
const rawDir = join(here, 'raw');
const done = new Set(existsSync(rawDir) ? readdirSync(rawDir).map((f) => f.replace(/\.[a-z]+$/i, '')) : []);

// Ukrainian names: catalog ingredients from SeedCatalog.kt, the rest listed here.
const seed = readFileSync(join(here, '../../android/app/src/main/kotlin/pl/spizarnia/app/data/SeedCatalog.kt'), 'utf8');
const names = Object.fromEntries([...seed.matchAll(/CanonicalIngredient\("([a-z_0-9]+)", "[^"]*", "([^"]*)"/g)].map((m) => [m[1], m[2]]));
Object.assign(names, {
  ice_cream: 'Морозиво', pudding: 'Пудинг / десерт', chocolate: 'Шоколад', cookies: 'Печиво', candy: 'Цукерки',
  cake: 'Торт / випічка', croissant: 'Круасани', spices: 'Спеції', soda: 'Газовані напої', beer: 'Пиво',
  wine: 'Вино', pizza: 'Піца', chips: 'Чипси', shrimp: 'Креветки', root_vegetables: 'Коренеплоди (селера, петрушка)',
  dried_fruit: 'Сухофрукти', coconut: 'Кокос', nuts: 'Горіхи', groats: 'Крупи', vinegar: 'Оцет',
  green_peas: 'Зелений горошок', lentils: 'Сочевиця', sauce_jar: 'Соус у банці', canned_goods: 'Консерви (загальне)',
  aisle_veg_fruit: 'Відділ: овочі та фрукти', aisle_meat_fish: "Відділ: м'ясо та риба",
  aisle_dairy_eggs: 'Відділ: молочне та яйця', aisle_grains_bakery: 'Відділ: крупи та хліб',
  aisle_pantry_spices: 'Відділ: бакалія', aisle_drinks: 'Відділ: напої',
});

const sections = {
  eggs: 'Молочне та яйця', chicken_fillet: "М'ясо та риба", potatoes: 'Овочі', avocado: 'Фрукти',
  oatmeal: 'Крупи, макарони, хліб', oil: 'Бакалія та соуси', coffee: 'Напої',
  ice_cream: 'Поза каталогом (впізнаються за назвою)', aisle_veg_fruit: 'Загальні картинки відділів',
};

const keys = Object.keys(products);
let out = `# Промпти для пака продуктів\n\n` +
  `Усього ${keys.length}, готово ${keys.filter((k) => done.has(k)).length}. ` +
  `Згенероване зберігайте в \`tools/product-pack/raw/\` з назвою з заголовка (.png, .jpg або .webp), співвідношення 1:1.\n` +
  `Опис продукту (частина після "photograph of") живе в \`products.json\` (для спільних картинок — у \`shared-subjects.json\`); спільний стиль — у \`style.mjs\`. ` +
  `Якщо правите промпт, поправте й там, щоб наступна генерація була такою ж. Файл перезбирається командою ` +
  `\`node tools/product-pack/export-prompts.mjs\`.\n`;
for (const key of keys) {
  if (sections[key]) out += `\n## ${sections[key]}\n`;
  out += `\n### [${done.has(key) ? 'x' : ' '}] ${names[key] || key} — \`${key}.png\`\n\n\`\`\`text\n${STYLE(shared[key] ?? products[key])}\n\`\`\`\n`;
}
const outName = process.argv[2] || 'PROMPTS.md'; // another name when PROMPTS.md is open and locked
writeFileSync(join(here, outName), out);
console.log(`${outName}:${keys.length} prompts, ${keys.filter((k) => done.has(k)).length} done`);

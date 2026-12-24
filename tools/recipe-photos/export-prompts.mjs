// Writes PROMPTS.md: the full image prompt of every catalog recipe, those with a photo included.
//
//   node tools/recipe-photos/export-prompts.mjs
import { writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { promptFor } from './style.mjs';
import { HERE, catalogIds, loadDishes, loadRecipe, missingPhotoIds } from './photos-lib.mjs';

const dishes = loadDishes();
const missing = new Set(missingPhotoIds());
const ids = catalogIds();
const blocks = ids.map((id) =>
  `## ${id} — ${loadRecipe(id).titlePl}${missing.has(id) ? '' : ' (вже має фото)'}\n\n${promptFor(id, dishes)}\n`);
writeFileSync(join(HERE, 'PROMPTS.md'),
  `# Промти фото рецептів\n\nРецептів: ${ids.length}, без фото: ${missing.size}. На рецепт — одне фото 720×540 (4:3).\n` +
  `Файл створює \`export-prompts.mjs\`; описи страв редагуйте в \`dishes.json\`.\n\n${blocks.join('\n')}`);
console.log(`PROMPTS.md: ${ids.length} prompts`);

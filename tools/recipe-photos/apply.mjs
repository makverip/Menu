// Points recipes at the photos build_photos.py made, credits them, and rebuilds the catalog asset.
//
//   node tools/recipe-photos/apply.mjs                 every recipe without a photo whose WebP is in assets/recipes/
//   node tools/recipe-photos/apply.mjs --only rec_pl_rosol
//   node tools/recipe-photos/apply.mjs --dry-run       list what would change
//
// For each one: content/catalog/<id>.json gets imageUrl asset:///recipes/<id>.webp, CREDITS.json gets an
// entry marked "source": "generated" (the app captions it as an AI photo, not Wikimedia), then
// tools/content/build-catalog.mjs rebuilds android/app/src/main/assets/recipes/catalog.json.
// The recipe's emoji stays: it is what the app shows until a photo loads.
import { spawnSync } from 'node:child_process';
import { existsSync, readFileSync, statSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import {
  ASSETS_DIR, CATALOG_DIR, CREDITS_FILE, ROOT, applyGeneratedPhoto, catalogIds, loadRecipe, missingPhotoIds, readJson,
} from './photos-lib.mjs';

const args = process.argv.slice(2);
const flag = (name) => args.includes(name);
const opt = (name) => {
  const i = args.indexOf(name);
  return i >= 0 ? args[i + 1] : undefined;
};

const candidates = opt('--only') ? opt('--only').split(',').map((s) => s.trim()).filter(Boolean) : missingPhotoIds();
const known = new Set(catalogIds());
let credits = readJson(CREDITS_FILE);
const applied = [];
for (const id of candidates) {
  if (!known.has(id)) throw new Error(`Not in content/catalog: ${id}`);
  const file = join(ASSETS_DIR, `${id}.webp`);
  if (!existsSync(file)) continue;
  if (statSync(file).size <= 5000) {
    console.warn(`skip ${id}: ${file} is under 5 KB, build it again`);
    continue;
  }
  const result = applyGeneratedPhoto(loadRecipe(id), credits);
  if (!result.changed) {
    if (result.reason) console.log(`skip ${id}: ${result.reason}`);
    continue;
  }
  applied.push(id);
  if (flag('--dry-run')) continue;
  writeFileSync(join(CATALOG_DIR, `${id}.json`), JSON.stringify(result.recipe, null, 2) + '\n');
  credits = result.credits;
}

console.log(`${flag('--dry-run') ? 'Would apply' : 'Applied'} ${applied.length} photo(s)${applied.length ? `: ${applied.join(', ')}` : ''}`);
if (flag('--dry-run') || applied.length === 0) process.exit(0);

// Keep the file's own line endings so only the new entries show up in a diff.
const eol = readFileSync(CREDITS_FILE, 'utf8').includes('\r\n') ? '\r\n' : '\n';
writeFileSync(CREDITS_FILE, (JSON.stringify(credits, null, 2) + '\n').replace(/\n/g, eol));
const build = spawnSync(process.execPath, [join(ROOT, 'tools', 'content', 'build-catalog.mjs')], { stdio: 'inherit' });
if (build.status !== 0) process.exit(build.status ?? 1);
console.log(`Still without a photo: ${missingPhotoIds().length}`);

// Shared paths and pure helpers of the recipe photo pipeline (used by the scripts and by tests).
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

export const HERE = dirname(fileURLToPath(import.meta.url));
export const ROOT = join(HERE, '..', '..');
export const RAW_DIR = join(HERE, 'raw');
export const CATALOG_DIR = join(ROOT, 'content', 'catalog');
export const ASSETS_DIR = join(ROOT, 'android', 'app', 'src', 'main', 'assets', 'recipes');
export const CREDITS_FILE = join(ASSETS_DIR, 'CREDITS.json');
export const MODEL = process.env.RECIPE_PHOTO_MODEL || 'gemini-nano-banana-3';
export const PRICE_PER_IMAGE_USD = 0.039; // estimated Vertex AI rate per 1K image
export const GENERATED_SOURCE = 'generated';
export const GENERATED_LICENSE = 'CC0 1.0';
export const GENERATED_LICENSE_URL = 'https://creativecommons.org/publicdomain/zero/1.0/';

/** Everyday recipes whose file is shared with a catalog recipe (see RecipeVariants.kt and tests/recipe-photos.test.js). */
export const EVERYDAY_SHARED = new Set(['rec_eh_french_toast_milk']);

export const readJson = (file) => JSON.parse(readFileSync(file, 'utf8').replace(/^﻿/, ''));
export const loadDishes = () => readJson(join(HERE, 'dishes.json'));
export const loadEverydayDishes = () => readJson(join(HERE, 'everyday-dishes.json'));

/** Recipe ids in catalog order (content/catalog/_index.json). */
export function catalogIds(catalogDir = CATALOG_DIR) {
  const idx = readJson(join(catalogDir, '_index.json'));
  return (Array.isArray(idx) ? idx : idx.order).map((e) => (typeof e === 'string' ? e : e.id));
}

export const loadRecipe = (id, catalogDir = CATALOG_DIR) => readJson(join(catalogDir, `${id}.json`));

/** Ids of catalog recipes that still show an emoji: no `imageUrl` yet. */
export function missingPhotoIds(catalogDir = CATALOG_DIR) {
  return catalogIds(catalogDir).filter((id) => !String(loadRecipe(id, catalogDir).imageUrl || '').trim());
}

/** Raw pictures already generated, by recipe id → file name. */
export function rawImages(rawDir = RAW_DIR) {
  if (!existsSync(rawDir)) return new Map();
  return new Map(
    readdirSync(rawDir)
      .filter((f) => /\.(png|jpe?g|webp)$/i.test(f))
      .map((f) => [f.replace(/\.[a-z]+$/i, ''), f]),
  );
}

/**
 * Points a recipe at its generated photo and credits it. Returns the changed recipe and credits list;
 * running it twice changes nothing more. A real photo the recipe already has stays, unless [replaceReal]:
 * then its credit goes with it.
 */
export function applyGeneratedPhoto(recipe, credits, { model = MODEL, replaceReal = false } = {}) {
  const asset = `recipes/${recipe.id}.webp`;
  const url = `asset:///${asset}`;
  const current = String(recipe.imageUrl || '').trim();
  const existing = credits.find((c) => c && c.asset === asset);
  if (!replaceReal) {
    if (current && current !== url) return { recipe, credits, changed: false, reason: `already has ${current}` };
    if (existing && existing.source !== GENERATED_SOURCE) return { recipe, credits, changed: false, reason: 'credited to a real photo' };
  }
  const credit = {
    asset,
    title: recipe.titlePl,
    source: GENERATED_SOURCE,
    generator: model,
    author: '',
    license: GENERATED_LICENSE,
    licenseUrl: GENERATED_LICENSE_URL,
    changes: 'generated for Spiżarnia from a text prompt (tools/recipe-photos), cropped to 4:3, resized to 720x540, converted to WebP',
  };
  const nextCredits = (existing ? credits.map((c) => (c === existing ? credit : c)) : [...credits, credit])
    .filter((c) => c.asset === asset || `asset:///${c.asset}` !== current);
  const changed = current !== url || JSON.stringify(existing) !== JSON.stringify(credit);
  return { recipe: { ...recipe, imageUrl: url }, credits: nextCredits, changed };
}

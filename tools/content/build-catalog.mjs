#!/usr/bin/env node
/**
 * Bundles the built-in recipes (content/catalog/<id>.json, one file per recipe) into the app asset
 * android/app/src/main/assets/recipes/catalog.json, which the app seeds its database from.
 *
 *   node tools/content/build-catalog.mjs           rebuild the asset
 *   node tools/content/build-catalog.mjs --check   validate and fail if the asset is stale
 *
 * Order: ids listed in content/catalog/_index.json ("order") come first in that order, then any
 * other recipe files sorted by id. Fields the bundler does not know are passed through unchanged,
 * so later schema versions only need a newer app, not a newer bundler.
 *
 * contentHash = SHA-256 (hex) of JSON.stringify(recipes): the compact JSON of the recipes array,
 * keys in file order. The app re-seeds its built-in recipes whenever this hash changes.
 */
import { createHash } from 'node:crypto';
import { existsSync, readdirSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { validateRecipeFields } from '../../lib/recipe-validate.js';

export const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..', '..');
export const CATALOG_DIR = join(ROOT, 'content', 'catalog');
export const ASSETS_DIR = join(ROOT, 'android', 'app', 'src', 'main', 'assets');
export const ASSET_FILE = join(ASSETS_DIR, 'recipes', 'catalog.json');
export const INDEX_FILE = '_index.json';
const ASSET_PREFIX = 'asset:///';

export function contentHash(recipes) {
  return createHash('sha256').update(JSON.stringify(recipes), 'utf8').digest('hex');
}

/**
 * Validates and orders recipes. `files` maps a file name (`<id>.json`) to its parsed content;
 * `order` is the id list from _index.json; `assetExists(rel)` checks a path under assets/.
 * Returns { recipes, errors }; recipes keep every field of their file as it is.
 */
export function buildCatalog(files, order, assetExists) {
  const errors = [];
  const byId = new Map();
  for (const [name, r] of Object.entries(files)) {
    const where = `catalog/${name}`;
    validateRecipeFields(r, where, errors);
    if (!r || typeof r !== 'object') continue;
    if (name !== `${r.id}.json`) errors.push(`${where}: file name must be ${r.id}.json`);
    if (byId.has(r.id)) errors.push(`${where}: duplicate id ${r.id}`);
    if (Array.isArray(r.stepsPl) && Array.isArray(r.stepsUk) && r.stepsPl.length !== r.stepsUk.length) {
      errors.push(`${where}: stepsPl and stepsUk must have the same number of steps`);
    }
    if (r.isFavorite !== undefined && typeof r.isFavorite !== 'boolean') errors.push(`${where}: isFavorite must be true/false`);
    const img = r.imageUrl ?? '';
    if (typeof img !== 'string') {
      errors.push(`${where}: imageUrl must be text`);
    } else if (img) {
      const rel = img.startsWith(ASSET_PREFIX) ? img.slice(ASSET_PREFIX.length) : '';
      if (!rel.startsWith('recipes/') || rel.includes('..')) {
        errors.push(`${where}: imageUrl must be asset:///recipes/<file>`);
      } else if (!assetExists(rel)) {
        errors.push(`${where}: missing photo asset ${rel}`);
      }
    }
    byId.set(r.id, r);
  }

  const seen = new Set();
  const recipes = [];
  for (const id of order) {
    if (seen.has(id)) {
      errors.push(`${INDEX_FILE}: ${id} listed twice`);
      continue;
    }
    seen.add(id);
    const r = byId.get(id);
    if (!r) errors.push(`${INDEX_FILE}: ${id} has no catalog/${id}.json`);
    else recipes.push(r);
  }
  const rest = [...byId.keys()].filter((id) => !seen.has(id)).sort();
  for (const id of rest) recipes.push(byId.get(id));
  return { recipes, errors };
}

/** The asset text: one compact recipe per line, so a diff shows which recipes changed. */
export function renderAsset(recipes) {
  const lines = recipes.map((r, i) => `    ${JSON.stringify(r)}${i < recipes.length - 1 ? ',' : ''}`);
  return [
    '{',
    '  "format": 1,',
    `  "contentHash": "${contentHash(recipes)}",`,
    '  "recipes": [',
    ...lines,
    '  ]',
    '}',
    '',
  ].join('\n');
}

export function readCatalogDir(dir = CATALOG_DIR) {
  const files = {};
  const errors = [];
  for (const name of readdirSync(dir).sort()) {
    if (!name.endsWith('.json') || name === INDEX_FILE) continue;
    try {
      files[name] = JSON.parse(readFileSync(join(dir, name), 'utf8').replace(/^﻿/, ''));
    } catch (e) {
      errors.push(`catalog/${name}: ${e.message}`);
    }
  }
  const indexPath = join(dir, INDEX_FILE);
  const order = existsSync(indexPath) ? JSON.parse(readFileSync(indexPath, 'utf8')).order || [] : [];
  return { files, order, errors };
}

function main() {
  const checkOnly = process.argv.includes('--check');
  const read = readCatalogDir();
  const built = buildCatalog(read.files, read.order, (rel) => existsSync(join(ASSETS_DIR, rel)));
  const errors = [...read.errors, ...built.errors];
  if (errors.length) {
    console.error(`Recipe catalog has ${errors.length} problem(s):`);
    for (const e of errors) console.error(`  - ${e}`);
    process.exit(1);
  }
  const text = renderAsset(built.recipes);
  // A Windows checkout (core.autocrlf) may turn the asset's line ends into CRLF: that is not stale.
  const current = existsSync(ASSET_FILE) ? readFileSync(ASSET_FILE, 'utf8').replace(/\r\n/g, '\n') : '';
  if (checkOnly) {
    if (current !== text) {
      console.error('android/app/src/main/assets/recipes/catalog.json is stale: run node tools/content/build-catalog.mjs');
      process.exit(1);
    }
    console.log(`OK: ${built.recipes.length} built-in recipes, asset up to date`);
    return;
  }
  if (current === text) {
    console.log(`Unchanged: ${built.recipes.length} built-in recipes`);
  } else {
    writeFileSync(ASSET_FILE, text, 'utf8');
    console.log(`Wrote ${built.recipes.length} built-in recipes -> ${ASSET_FILE}`);
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) main();

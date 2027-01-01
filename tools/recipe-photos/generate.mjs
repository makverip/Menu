// Generates photorealistic recipe photos with Gemini, in the style of the app's existing photos (style.mjs).
//
//   node tools/recipe-photos/generate.mjs --missing --dry-run       how many recipes still need a photo, and the cost
//   node tools/recipe-photos/generate.mjs --missing                 every recipe without a photo and without a raw image yet
//   node tools/recipe-photos/generate.mjs --all --force             all 635 catalog recipes
//   node tools/recipe-photos/generate.mjs --everyday --force        all 55 unique everyday recipes
//   node tools/recipe-photos/generate.mjs --all-recipes --force     all 690 recipes (catalog + everyday)
//   node tools/recipe-photos/generate.mjs --only rec_pl_rosol,rec_it_tiramisu
//   options: --force (generate again even if raw/ has it), --concurrency N (default 4), --show, --dry-run
//
// The API key comes from GEMINI_API_KEY, or a GEMINI_API_KEY=... line in tools/recipe-photos/.env.local,
// tools/product-pack/.env.local or .env.local at the repository root (git ignores all of them).
// Vertex AI express keys (starting with "AQ.") or GOOGLE_VERTEX=1 automatically route to aiplatform.googleapis.com.
// Raw pictures go to tools/recipe-photos/raw/ (ignored by git); build_photos.py turns them into app assets.
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { ASPECT_RATIO, promptFor } from './style.mjs';
import {
  EVERYDAY_SHARED, HERE, MODEL, PRICE_PER_IMAGE_USD, RAW_DIR, ROOT,
  catalogIds, loadDishes, loadEverydayDishes, missingPhotoIds, rawImages,
} from './photos-lib.mjs';

const args = process.argv.slice(2);
const flag = (name) => args.includes(name);
const opt = (name) => {
  const i = args.indexOf(name);
  return i >= 0 ? args[i + 1] : undefined;
};

function apiKey() {
  if (process.env.GEMINI_API_KEY) return process.env.GEMINI_API_KEY.trim();
  for (const file of [join(HERE, '.env.local'), join(ROOT, 'tools', 'product-pack', '.env.local'), join(ROOT, '.env.local')]) {
    if (!existsSync(file)) continue;
    const text = readFileSync(file, 'utf8').replace(/^﻿/, '');
    for (const line of text.split(/\r?\n/)) {
      const m = line.match(/^\s*GEMINI_API_KEY\s*=\s*(.+?)\s*$/);
      if (m) return m[1].replace(/^["']|["']$/g, '');
    }
  }
  throw new Error('No GEMINI_API_KEY: set the variable or add GEMINI_API_KEY=... to tools/recipe-photos/.env.local');
}

const catalogDishes = loadDishes();
const everydayDishes = loadEverydayDishes();
const allDishes = { ...catalogDishes, ...everydayDishes };
const everydayIds = Object.keys(everydayDishes).filter((id) => !EVERYDAY_SHARED.has(id));
const known = new Set([...catalogIds(), ...everydayIds]);

let ids;
if (opt('--only')) {
  ids = opt('--only').split(',').map((k) => k.trim()).filter(Boolean);
  const unknown = ids.filter((id) => !known.has(id));
  if (unknown.length) throw new Error(`Unknown recipe id(s): ${unknown.join(', ')}`);
} else if (flag('--all-recipes')) {
  ids = [...catalogIds(), ...everydayIds];
} else if (flag('--all')) {
  ids = catalogIds();
} else if (flag('--everyday')) {
  ids = everydayIds;
} else if (flag('--missing')) {
  ids = missingPhotoIds();
} else {
  console.error('Pass --missing, --all, --everyday, --all-recipes, or --only id1,id2 (add --dry-run to preview).');
  process.exit(2);
}

const noText = ids.filter((id) => !allDishes[id]);
if (noText.length) throw new Error(`Missing description in dishes.json / everyday-dishes.json for: ${noText.join(', ')}`);

const concurrency = Math.max(1, Math.min(12, Number(opt('--concurrency') || 1)));

mkdirSync(RAW_DIR, { recursive: true });
const existing = rawImages();
const todo = flag('--force') ? ids : ids.filter((id) => !existing.has(id));
console.log(
  `${todo.length} photo(s) to generate with ${MODEL} (concurrency ${concurrency}), about $${(todo.length * PRICE_PER_IMAGE_USD).toFixed(2)}` +
  (todo.length < ids.length ? ` (${ids.length - todo.length} already in raw/)` : ''),
);
if (flag('--show')) for (const id of todo) console.log(`\n## ${id}\n${promptFor(id, allDishes)}`);
if (flag('--dry-run') || todo.length === 0) process.exit(0);

const KEY = apiKey();
const VERTEX = process.env.GOOGLE_VERTEX === '1' || KEY.startsWith('AQ.');
const API = VERTEX ? 'https://aiplatform.googleapis.com/v1/publishers/google' : 'https://generativelanguage.googleapis.com/v1beta';
const delayMs = Math.max(0, Number(opt('--delay') ?? (VERTEX ? 15000 : 1200)));
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
console.log(`Endpoint: ${VERTEX ? 'Vertex AI' : 'Gemini Developer API'} (delay ${delayMs}ms)`);

/** Finds the first inline image anywhere in a response, whatever the exact field names are. */
function findImage(node) {
  if (!node || typeof node !== 'object') return null;
  const mime = node.mimeType || node.mime_type;
  if (typeof node.data === 'string' && node.data.length > 1000 && (!mime || String(mime).startsWith('image/'))) {
    return { data: node.data, mime: mime || 'image/png' };
  }
  for (const v of Object.values(node)) {
    const found = findImage(v);
    if (found) return found;
  }
  return null;
}

async function post(url, body, extraHeaders = {}) {
  for (let attempt = 0; ; attempt++) {
    let res;
    try {
      res = await fetch(url, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'x-goog-api-key': KEY, ...extraHeaders },
        body: JSON.stringify(body),
      });
    } catch (err) {
      if (attempt < 5) {
        const wait = Math.min(3000 * 2 ** attempt, 30000) + Math.floor(Math.random() * 1500);
        console.warn(`  network error (${err.message}), retrying in ${(wait / 1000).toFixed(1)}s`);
        await sleep(wait);
        continue;
      }
      throw err;
    }
    if (attempt < (res.status === 429 ? 25 : res.status >= 500 ? 6 : 0)) {
      const wait = Math.min(10000 * 1.5 ** attempt, 60000) + Math.floor(Math.random() * 3000);
      console.warn(`  HTTP ${res.status}, retrying in ${(wait / 1000).toFixed(1)}s`);
      await sleep(wait);
      continue;
    }
    const text = await res.text();
    return { status: res.status, json: (() => { try { return JSON.parse(text); } catch { return { raw: text }; } })() };
  }
}

let useInteractions = false;
async function generate(prompt) {
  if (!useInteractions) {
    const r = await post(`${API}/models/${MODEL}:generateContent`, {
      contents: [{ role: 'user', parts: [{ text: prompt }] }],
      generationConfig: { responseModalities: ['TEXT', 'IMAGE'], imageConfig: { aspectRatio: ASPECT_RATIO } },
    });
    if (r.status === 200) return findImage(r.json);
    if (r.status === 401 || r.status === 402 || r.status === 403) {
      throw Object.assign(new Error(`HTTP ${r.status}: ${r.json?.error?.message || JSON.stringify(r.json).slice(0, 300)}`), { fatal: true });
    }
    if (VERTEX || (r.status !== 404 && r.status !== 400)) {
      throw new Error(`generateContent HTTP ${r.status}: ${JSON.stringify(r.json).slice(0, 400)}`);
    }
    console.warn(`  generateContent answered ${r.status}; switching to the Interactions API`);
    useInteractions = true;
  }
  const r = await post(`${API}/interactions`, {
    model: MODEL,
    input: [{ type: 'text', text: prompt }],
    response_format: { type: 'image', aspect_ratio: ASPECT_RATIO, image_size: '1K' },
  }, { 'Api-Revision': '2026-05-20' });
  if (r.status !== 200) throw new Error(`interactions HTTP ${r.status}: ${JSON.stringify(r.json).slice(0, 300)}`);
  return findImage(r.json);
}

let nextIndex = 0;
let done = 0;
let fatalError = null;
const failed = [];
const startedAt = Date.now();

async function worker(workerNo) {
  await sleep(workerNo * 400);
  while (!fatalError) {
    const i = nextIndex++;
    if (i >= todo.length) return;
    const id = todo[i];
    try {
      const img = await generate(promptFor(id, allDishes));
      if (!img) throw new Error('no image in the response');
      const ext = img.mime.includes('jpeg') ? 'jpg' : img.mime.includes('webp') ? 'webp' : 'png';
      writeFileSync(join(RAW_DIR, `${id}.${ext}`), Buffer.from(img.data, 'base64'));
      done++;
      const elapsedSec = ((Date.now() - startedAt) / 1000).toFixed(0);
      console.log(`[${done}/${todo.length} | ${elapsedSec}s] ${id} ok`);
    } catch (e) {
      failed.push(id);
      console.error(`[${id}] failed: ${e.message}`);
      if (e.fatal) {
        fatalError = e;
        console.error('Stopping: fix the API key or billing first.');
        return;
      }
    }
    if (delayMs > 0) await sleep(delayMs);
  }
}

await Promise.all(Array.from({ length: Math.min(concurrency, todo.length) }, (_, idx) => worker(idx)));
console.log(`Generated ${done}/${todo.length}, about $${(done * PRICE_PER_IMAGE_USD).toFixed(2)}.`);
if (failed.length) {
  console.log(`Failed (${failed.length}): ${failed.join(',')}`);
  process.exit(1);
}

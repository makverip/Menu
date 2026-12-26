// Generates photorealistic recipe photos with Gemini, in the style of the app's existing photos (style.mjs).
//
//   node tools/recipe-photos/generate.mjs --missing --dry-run   how many recipes still need a photo, and the cost
//   node tools/recipe-photos/generate.mjs --missing             every recipe without a photo and without a raw image yet
//   node tools/recipe-photos/generate.mjs --only rec_pl_rosol,rec_it_tiramisu
//   options: --force (generate again even if raw/ has it), --show (print the full prompts), --dry-run
//
// The API key comes from GEMINI_API_KEY, or a GEMINI_API_KEY=... line in tools/recipe-photos/.env.local,
// tools/product-pack/.env.local or .env.local at the repository root (git ignores all of them).
// Raw pictures go to tools/recipe-photos/raw/ (ignored by git); build_photos.py turns them into app assets.
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { ASPECT_RATIO, promptFor } from './style.mjs';
import { HERE, MODEL, PRICE_PER_IMAGE_USD, RAW_DIR, ROOT, catalogIds, loadDishes, missingPhotoIds, rawImages } from './photos-lib.mjs';

// GOOGLE_VERTEX=1 sends the requests to Vertex AI instead (a Google Cloud API key, billed to that Cloud project).
const VERTEX = process.env.GOOGLE_VERTEX === '1';
const API = VERTEX ? 'https://aiplatform.googleapis.com/v1/publishers/google' : 'https://generativelanguage.googleapis.com/v1beta';
const args = process.argv.slice(2);
const flag = (name) => args.includes(name);
const opt = (name) => {
  const i = args.indexOf(name);
  return i >= 0 ? args[i + 1] : undefined;
};

const dishes = loadDishes();
let ids;
if (opt('--only')) {
  ids = opt('--only').split(',').map((k) => k.trim()).filter(Boolean);
  const known = new Set(catalogIds());
  const unknown = ids.filter((id) => !known.has(id));
  if (unknown.length) throw new Error(`Not in content/catalog: ${unknown.join(', ')}`);
} else if (flag('--missing')) {
  ids = missingPhotoIds();
} else {
  console.error('Pass --missing or --only id1,id2 (add --dry-run to see the count and cost first).');
  process.exit(2);
}
const noText = ids.filter((id) => !dishes[id]);
if (noText.length) throw new Error(`Add a description to tools/recipe-photos/dishes.json for: ${noText.join(', ')}`);

mkdirSync(RAW_DIR, { recursive: true });
const existing = rawImages();
const todo = flag('--force') ? ids : ids.filter((id) => !existing.has(id));
console.log(`${todo.length} photo(s) to generate with ${MODEL}, about $${(todo.length * PRICE_PER_IMAGE_USD).toFixed(2)}` +
  (todo.length < ids.length ? ` (${ids.length - todo.length} already in raw/)` : ''));
if (flag('--show')) for (const id of todo) console.log(`\n## ${id}\n${promptFor(id, dishes)}`);
if (flag('--dry-run') || todo.length === 0) process.exit(0);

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
const KEY = apiKey();
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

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
    const res = await fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'x-goog-api-key': KEY, ...extraHeaders },
      body: JSON.stringify(body),
    });
    // 429 is the per-minute limit: it passes, so it gets more patience than a server error.
    if (attempt < (res.status === 429 ? 12 : res.status >= 500 ? 4 : 0)) {
      const wait = Math.min(5000 * 2 ** attempt, 30000);
      console.warn(`  HTTP ${res.status}, retrying in ${wait / 1000}s`);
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
      // Billing or key problem: every further request would fail the same way.
      throw Object.assign(new Error(`HTTP ${r.status}: ${r.json?.error?.message || JSON.stringify(r.json).slice(0, 300)}`), { fatal: true });
    }
    if (VERTEX || (r.status !== 404 && r.status !== 400)) throw new Error(`generateContent HTTP ${r.status}: ${JSON.stringify(r.json).slice(0, 300)}`);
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

let done = 0;
const failed = [];
for (const id of todo) {
  process.stdout.write(`${id} … `);
  try {
    const img = await generate(promptFor(id, dishes));
    if (!img) throw new Error('no image in the response');
    const ext = img.mime.includes('jpeg') ? 'jpg' : img.mime.includes('webp') ? 'webp' : 'png';
    writeFileSync(join(RAW_DIR, `${id}.${ext}`), Buffer.from(img.data, 'base64'));
    done++;
    console.log('ok');
  } catch (e) {
    failed.push(id);
    console.log(`failed: ${e.message}`);
    if (e.fatal) {
      console.log('Stopping: fix the API key or billing first.');
      break;
    }
  }
  await sleep(1200);
}
console.log(`Generated ${done}/${todo.length}, about $${(done * PRICE_PER_IMAGE_USD).toFixed(2)}.`);
if (failed.length) {
  console.log(`Failed (run again with --only to retry): ${failed.join(',')}`);
  process.exit(1);
}

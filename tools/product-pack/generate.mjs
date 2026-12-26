// Generates the pantry product pictures with Gemini, one studio style for every product.
//
//   node tools/product-pack/generate.mjs --only eggs,milk     generate just these keys
//   node tools/product-pack/generate.mjs --all                every key in products.json that has no raw image yet
//   options: --force (regenerate existing), --dry-run (print what would be generated and the cost)
//
// The API key is read from GEMINI_API_KEY, or from a GEMINI_API_KEY=... line in tools/product-pack/.env.local
// or tools/recipe-photos/.env.local, which git ignores. Raw images go to tools/product-pack/raw/ (also ignored); build_pack.py turns
// them into the app assets.
import { existsSync, mkdirSync, readFileSync, writeFileSync, readdirSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { STYLE } from './style.mjs';

const here = dirname(fileURLToPath(import.meta.url));
const RAW_DIR = join(here, 'raw');
const MODEL = process.env.PACK_MODEL || 'gemini-3.1-flash-lite-image';
const PRICE_PER_IMAGE_USD = 0.0336; // Google's standard rate for a 1K image of this model, Nov 2026
// GOOGLE_VERTEX=1 sends the requests to Vertex AI instead (a Google Cloud API key, billed to that Cloud project).
const VERTEX = process.env.GOOGLE_VERTEX === '1';
const API = VERTEX ? 'https://aiplatform.googleapis.com/v1/publishers/google' : 'https://generativelanguage.googleapis.com/v1beta';

const args = process.argv.slice(2);
const flag = (name) => args.includes(name);
const opt = (name) => {
  const i = args.indexOf(name);
  return i >= 0 ? args[i + 1] : undefined;
};

const products = JSON.parse(readFileSync(join(here, 'products.json'), 'utf8'));
// A picture several products share is described for all of them, not just for the one it is named after.
const shared = JSON.parse(readFileSync(join(here, 'shared-subjects.json'), 'utf8'));
let keys;
if (opt('--only')) {
  keys = opt('--only').split(',').map((k) => k.trim()).filter(Boolean);
  const unknown = keys.filter((k) => !(k in products));
  if (unknown.length) throw new Error(`Unknown keys: ${unknown.join(', ')}`);
} else if (flag('--all')) {
  keys = Object.keys(products);
} else {
  console.error('Pass --only key1,key2 or --all (add --dry-run to see the cost first).');
  process.exit(2);
}

mkdirSync(RAW_DIR, { recursive: true });
const existing = new Set(readdirSync(RAW_DIR).map((f) => f.replace(/\.[a-z]+$/, '')));
const todo = flag('--force') ? keys : keys.filter((k) => !existing.has(k));
console.log(`${todo.length} image(s) to generate with ${MODEL}, about $${(todo.length * PRICE_PER_IMAGE_USD).toFixed(2)}`);
if (flag('--dry-run') || todo.length === 0) process.exit(0);

function apiKey() {
  if (process.env.GEMINI_API_KEY) return process.env.GEMINI_API_KEY.trim();
  for (const envFile of [join(here, '.env.local'), join(here, '..', 'recipe-photos', '.env.local')]) {
    if (!existsSync(envFile)) continue;
    const text = readFileSync(envFile, 'utf8').replace(/^﻿/, '');
    for (const line of text.split(/\r?\n/)) {
      const m = line.match(/^\s*GEMINI_API_KEY\s*=\s*(.+?)\s*$/);
      if (m) return m[1].replace(/^["']|["']$/g, '');
    }
    // The file may hold just the key itself, without "GEMINI_API_KEY=".
    const bare = text.trim();
    if (bare && !/[\s=]/.test(bare)) return bare;
  }
  throw new Error('No GEMINI_API_KEY: set the variable or add it to tools/product-pack/.env.local');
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
      generationConfig: { responseModalities: ['TEXT', 'IMAGE'], imageConfig: { aspectRatio: '1:1' } },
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
    response_format: { type: 'image', aspect_ratio: '1:1', image_size: '1K' },
  }, { 'Api-Revision': '2026-05-20' });
  if (r.status !== 200) throw new Error(`interactions HTTP ${r.status}: ${JSON.stringify(r.json).slice(0, 300)}`);
  return findImage(r.json);
}

let done = 0;
const failed = [];
for (const key of todo) {
  process.stdout.write(`${key} … `);
  try {
    const img = await generate(STYLE(shared[key] ?? products[key]));
    if (!img) throw new Error('no image in the response');
    const ext = img.mime.includes('jpeg') ? 'jpg' : img.mime.includes('webp') ? 'webp' : 'png';
    writeFileSync(join(RAW_DIR, `${key}.${ext}`), Buffer.from(img.data, 'base64'));
    done++;
    console.log('ok');
  } catch (e) {
    failed.push(key);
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
  console.log(`Failed: ${failed.join(',')}`);
  process.exit(1);
}

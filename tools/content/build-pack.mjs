#!/usr/bin/env node
/**
 * Builds and signs the content pack from content/recipes.json + content/photos/.
 *
 *   node tools/content/build-pack.mjs --check            validate only (pull requests)
 *   node tools/content/build-pack.mjs --out dist/content build + sign
 *
 * Signing key: CONTENT_SIGNING_KEY (PEM, from a GitHub secret) or --key <file>.
 * Community barcodes: fetched from PRODUCTS_EXPORT_URL with ADMIN_TOKEN when both are set,
 * otherwise read from content/barcodes.json if present.
 */
import { existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { buildPack, signBytes, verifyBytes } from './pack-lib.mjs';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..', '..');
const CONTENT = join(ROOT, 'content');

function arg(name) {
  const i = process.argv.indexOf(name);
  return i > 0 ? process.argv[i + 1] : undefined;
}

async function loadBarcodes() {
  const url = process.env.PRODUCTS_EXPORT_URL;
  const token = process.env.ADMIN_TOKEN;
  if (url && token) {
    const r = await fetch(url, { headers: { Authorization: `Bearer ${token}` } });
    if (!r.ok) throw new Error(`Barcode export failed: HTTP ${r.status}`);
    const body = await r.json();
    // Signed names go to every phone, so the pack takes only those a moderator approved.
    const approved = (body.products || []).filter((p) => p.locked === true);
    console.log(`Fetched ${body.products?.length || 0} community barcodes, ${approved.length} approved`);
    return approved;
  }
  const file = join(CONTENT, 'barcodes.json');
  return existsSync(file) ? JSON.parse(readFileSync(file, 'utf8')).barcodes || [] : [];
}

async function main() {
  const checkOnly = process.argv.includes('--check');
  const out = resolve(arg('--out') || join(ROOT, 'dist', 'content'));
  const source = JSON.parse(readFileSync(join(CONTENT, 'recipes.json'), 'utf8'));
  const barcodes = checkOnly ? [] : await loadBarcodes();
  const version = Number(process.env.PACK_VERSION) || Math.floor(Date.now() / 1000);

  const { pack, photos, errors, warnings } = buildPack(source, barcodes, (rel) => readFileSync(join(CONTENT, rel)), version);
  if (warnings.length) {
    console.warn(`Content pack has ${warnings.length} warning(s):`);
    for (const w of warnings) console.warn(`  - ${w}`);
  }
  if (errors.length) {
    console.error(`Content pack has ${errors.length} problem(s):`);
    for (const e of errors) console.error(`  - ${e}`);
    process.exit(1);
  }
  console.log(`OK: ${pack.recipes.length} recipes, ${pack.photoOverrides.length} photo changes, ` +
    `${pack.removedRecipeIds.length} removals, ${pack.barcodes.length} barcodes, ${Object.keys(photos).length} photos`);
  if (checkOnly) return;

  const keyFile = arg('--key');
  const privateKey = keyFile ? readFileSync(keyFile, 'utf8') : process.env.CONTENT_SIGNING_KEY;
  if (!privateKey) throw new Error('Missing CONTENT_SIGNING_KEY (or --key <file>)');
  const publicKey = readFileSync(join(CONTENT, 'signing-public-key.txt'), 'utf8').trim();

  rmSync(out, { recursive: true, force: true });
  mkdirSync(join(out, 'photos'), { recursive: true });
  for (const [name, p] of Object.entries(photos)) writeFileSync(join(out, name), p.bytes);
  const bytes = Buffer.from(JSON.stringify(pack), 'utf8');
  const signature = signBytes(bytes, privateKey);
  if (!verifyBytes(bytes, signature, publicKey)) {
    throw new Error('Signature does not match content/signing-public-key.txt — wrong signing key?');
  }
  writeFileSync(join(out, 'pack.json'), bytes);
  writeFileSync(join(out, 'pack.json.sig'), signature);
  writeFileSync(join(out, '.nojekyll'), '');
  console.log(`Signed pack v${version} -> ${out}`);
}

main().catch((e) => {
  console.error(e.message || e);
  process.exit(1);
});

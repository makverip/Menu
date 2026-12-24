import { createHash, createPrivateKey, createPublicKey, sign, verify } from 'node:crypto';
import { AISLES, CATEGORIES, CUISINES, ID_RX, UNITS, text, validateRecipeV2Full } from '../../lib/recipe-validate.js';
import { loadVocab } from './vocab.mjs';

export { AISLES, CATEGORIES, CUISINES, UNITS };

/**
 * Signed content pack: the only way recipes, recipe photos and community barcodes reach phones.
 *
 * pack.json      UTF-8 JSON, see buildPack()
 * pack.json.sig  base64 DER ECDSA P-256 / SHA-256 signature over the exact bytes of pack.json
 *
 * The app ships with the public key and ignores any pack whose signature, format or
 * version does not check out, so the hosting (GitHub Pages, Vercel, any CDN) does not need to be trusted.
 */

export const PACK_FORMAT = 1;
export const MAX_PHOTO_BYTES = 700 * 1024;

export function sha256Hex(buf) {
  return createHash('sha256').update(buf).digest('hex');
}

export function photoType(buf) {
  if (buf.length > 12 && buf.toString('ascii', 0, 4) === 'RIFF' && buf.toString('ascii', 8, 12) === 'WEBP') return 'webp';
  if (buf.length > 3 && buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff) return 'jpg';
  if (buf.length > 8 && buf.toString('hex', 0, 8) === '89504e470d0a1a0a') return 'png';
  return null;
}

/** Reads a photo through `readPhoto(relPath) -> Buffer` and returns its pack entry. */
function photoEntry(rel, readPhoto, where, errors, photos) {
  if (typeof rel !== 'string' || !/^photos\/[A-Za-z0-9_.-]+$/.test(rel) || rel.includes('..')) {
    errors.push(`${where}: photo must be "photos/<file>"`);
    return '';
  }
  let buf;
  try {
    buf = readPhoto(rel);
  } catch {
    errors.push(`${where}: ${rel} not found`);
    return '';
  }
  const type = photoType(buf);
  if (!type) errors.push(`${where}: ${rel} is not a WebP, JPEG or PNG image`);
  if (buf.length > MAX_PHOTO_BYTES) errors.push(`${where}: ${rel} is ${Math.round(buf.length / 1024)} KB, max ${MAX_PHOTO_BYTES / 1024} KB`);
  const sha = sha256Hex(buf);
  const name = `photos/${sha}.${type || 'bin'}`;
  photos[name] = { sha256: sha, size: buf.length, source: rel, bytes: buf };
  return name;
}

/**
 * Validates one pack recipe. A v2 recipe (steps / courseId) gets its old fields generated
 * (categoryId, stepsPl, stepsUk: lib/recipe-render.js) so apps with the v1 parser still read it.
 */
export function validateRecipe(r, i, readPhoto, errors, photos, warnings = [], vocab = loadVocab()) {
  const where = `recipes[${i}]${r?.id ? ` (${r.id})` : ''}`;
  const out = validateRecipeV2Full(r, where, errors, warnings, vocab);
  if (!out) return null;
  if (r.photo) {
    out.photo = photoEntry(r.photo, readPhoto, `${where}.photo`, errors, photos);
    out.photoCredit = text(r.photoCredit, 3, 200, `${where}.photoCredit (author · licence · source)`, errors);
  }
  return out;
}

function validateBarcode(b, i, errors) {
  const where = `barcodes[${i}]`;
  const ean = String(b?.ean || '').replace(/\D/g, '');
  if (![8, 12, 13, 14].includes(ean.length)) {
    errors.push(`${where}: invalid ean`);
    return null;
  }
  const name = String(b?.name || '').replace(/\s+/g, ' ').trim();
  if (name.length < 2 || name.length > 120) {
    errors.push(`${where}: name`);
    return null;
  }
  const quantity = Number(b?.quantity);
  return {
    ean,
    name,
    quantity: quantity > 0 && quantity < 100000 ? quantity : 1,
    unit: UNITS.has(b?.unit) ? b.unit : 'pcs',
    ingredientId: ID_RX.test(String(b?.ingredientId || '')) ? b.ingredientId : '',
    aisleId: AISLES.has(b?.aisleId) ? b.aisleId : 'pantry_spices',
  };
}

/**
 * source: { recipes, photoOverrides, removedRecipeIds } (content/recipes.json)
 * barcodes: [{ ean, name, quantity, unit, ingredientId, aisleId }]
 * Returns { pack, photos, errors, warnings }; photos maps the published path to { bytes, ... }.
 */
export function buildPack(source, barcodes, readPhoto, version, vocab = loadVocab()) {
  const errors = [];
  const warnings = [];
  const photos = {};
  const recipes = (source?.recipes || [])
    .map((r, i) => validateRecipe(r, i, readPhoto, errors, photos, warnings, vocab))
    .filter(Boolean);
  const ids = new Set();
  for (const r of recipes) {
    if (ids.has(r.id)) errors.push(`recipes: duplicate id ${r.id}`);
    ids.add(r.id);
  }
  const photoOverrides = (source?.photoOverrides || []).map((o, i) => {
    const where = `photoOverrides[${i}]`;
    if (!ID_RX.test(String(o?.recipeId || ''))) errors.push(`${where}: recipeId`);
    return {
      recipeId: String(o?.recipeId || ''),
      photo: photoEntry(o?.photo, readPhoto, `${where}.photo`, errors, photos),
      photoCredit: text(o?.photoCredit, 3, 200, `${where}.photoCredit (author · licence · source)`, errors),
    };
  });
  const removedRecipeIds = (source?.removedRecipeIds || []).filter((id) => {
    const ok = ID_RX.test(String(id));
    if (!ok) errors.push(`removedRecipeIds: invalid id ${id}`);
    return ok;
  });
  const cleanBarcodes = [];
  const seen = new Set();
  (barcodes || []).forEach((b, i) => {
    const v = validateBarcode(b, i, errors);
    if (v && !seen.has(v.ean)) {
      seen.add(v.ean);
      cleanBarcodes.push(v);
    }
  });
  cleanBarcodes.sort((a, b) => a.ean.localeCompare(b.ean));

  const pack = {
    format: PACK_FORMAT,
    version,
    generatedAt: new Date(version * 1000).toISOString(),
    recipes,
    photoOverrides,
    removedRecipeIds,
    barcodes: cleanBarcodes,
    photos: Object.fromEntries(Object.entries(photos).map(([k, v]) => [k, { sha256: v.sha256, size: v.size }])),
  };
  return { pack, photos, errors, warnings };
}

export function signBytes(bytes, privateKeyPem) {
  const key = createPrivateKey(privateKeyPem);
  if (key.asymmetricKeyType !== 'ec' || key.asymmetricKeyDetails?.namedCurve !== 'prime256v1') {
    throw new Error('Signing key must be an EC P-256 private key');
  }
  return sign('sha256', bytes, { key, dsaEncoding: 'der' }).toString('base64');
}

export function verifyBytes(bytes, signatureB64, publicKeyB64) {
  const key = createPublicKey({ key: Buffer.from(publicKeyB64, 'base64'), format: 'der', type: 'spki' });
  return verify('sha256', bytes, { key, dsaEncoding: 'der' }, Buffer.from(signatureB64, 'base64'));
}

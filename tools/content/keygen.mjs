#!/usr/bin/env node
/**
 * One-time: creates the content signing key pair.
 *
 *   node tools/content/keygen.mjs <private-key-output.pem>
 *
 * - The private key is written to the given path (keep it OUT of the repository,
 *   store it as the GitHub secret CONTENT_SIGNING_KEY and in a password manager).
 * - The public key is written to content/signing-public-key.txt; the Android app embeds it
 *   (ContentPackSync.PUBLIC_KEY_B64).
 */
import { generateKeyPairSync } from 'node:crypto';
import { existsSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..', '..');
const target = process.argv[2];
if (!target) {
  console.error('Usage: node tools/content/keygen.mjs <private-key-output.pem>');
  process.exit(1);
}
if (resolve(target).startsWith(ROOT)) {
  console.error('Refusing to write the private key inside the repository.');
  process.exit(1);
}
if (existsSync(target)) {
  console.error(`${target} already exists; not overwriting.`);
  process.exit(1);
}
const { privateKey, publicKey } = generateKeyPairSync('ec', { namedCurve: 'prime256v1' });
writeFileSync(target, privateKey.export({ type: 'pkcs8', format: 'pem' }), { mode: 0o600 });
const pub = publicKey.export({ type: 'spki', format: 'der' }).toString('base64');
writeFileSync(join(ROOT, 'content', 'signing-public-key.txt'), `${pub}\n`);
console.log(`Private key: ${resolve(target)}`);
console.log(`Public key (content/signing-public-key.txt): ${pub}`);

import test from 'node:test';
import assert from 'node:assert/strict';
import { brandsIn, repairBrands } from '../lib/catalog/brands.js';
import { ProductCatalog, SAME_FROM, confidence, describe, saysLittle } from '../lib/catalog/products.js';

const sure = (a, b) => confidence(describe(typeof a === 'string' ? { name: a } : a), describe(typeof b === 'string' ? { name: b } : b));
const same = (a, b) => assert.ok(sure(a, b) >= SAME_FROM, `${JSON.stringify(a)} and ${JSON.stringify(b)}: ${sure(a, b)}`);
const apart = (a, b) => assert.ok(sure(a, b) < SAME_FROM, `${JSON.stringify(a)} and ${JSON.stringify(b)}: ${sure(a, b)}`);

test('two names of one product meet', () => {
  same('Masło Ekstra Łaciate, 200 g', 'MASŁO EKSTRA ŁACIATE 200g');
  same('Kawa mielona Tchibo Exclusive, 500 g', 'Tchibo Exclusive kawa mielona 0,5 kg');
  same('Mleko UHT Łaciate 3,2%, 1 l', 'Mleko UHT Łaciate 3.2 % 1 l');
  same({ name: 'Kawa mielona, 500 g', brand: 'Tchibo' }, 'Kawa mielona Tchibo, 500 g');
});

test('another flavour is another product', () => {
  apart('Jogurt Zott Jogobella truskawka, 150 g', 'Jogurt Zott Jogobella wanilia, 150 g');
  apart('Jogurt Zott Jogobella truskawka, 150 g', 'Jogurt Zott Jogobella, 150 g');
  apart('Mleko Łaciate 3,2%, 1 l', 'Mleko Łaciate 2%, 1 l');
  apart('Coca-Cola, 1,5 l', 'Coca-Cola Zero, 1,5 l');
  apart({ name: 'Napój Tymbark, 1 l', kinds: 'jabłko-mięta' }, { name: 'Napój Tymbark, 1 l', kinds: 'pomarańcza' });
});

test('another package is another product', () => {
  apart('Mleko Łaciate 3,2%, 1 l', 'Mleko Łaciate 3,2%, 6 x 1 l');
  apart('Masło Ekstra Łaciate, 200 g', 'Masło Ekstra Łaciate, 170 g');
  apart('Jogurt naturalny Bakoma, 4 x 150 g', 'Jogurt naturalny Bakoma, 600 g');
  apart('Masło Ekstra Łaciate, 200 g', 'Masło Ekstra Łaciate');
});

test('another brand, or none, is another product', () => {
  apart('Kawa mielona Tchibo, 500 g', 'Kawa mielona Jacobs, 500 g');
  apart('Kawa mielona Tchibo, 500 g', 'Kawa mielona, 500 g');
});

test('a barcode settles it either way', () => {
  same({ name: 'Mleko 1 l', ean: '5900000000001' }, { name: 'Mleko UHT wiejskie', ean: '5900000000001' });
  apart({ name: 'Mleko Łaciate, 1 l', ean: '5900000000001' }, { name: 'Mleko Łaciate, 1 l', ean: '5900000000002' });
});

test('a name that does not say what the product is matches nothing', () => {
  assert.equal(saysLittle({ name: 'Napój gazowany, 2 l' }), true);
  assert.equal(saysLittle({ name: 'Napój gazowany Pepsi, 2 l' }), false);
  apart('Napój gazowany, 2 l', 'Napój gazowany, 2 l');
});

test('an offer finds its card, a doubtful one gets a card of its own', () => {
  const first = new ProductCatalog();
  const now = new Date('2026-12-01T10:00:00Z');
  const made = first.link({ name: 'Jogurt Zott Jogobella truskawka, 150 g', brand: 'Zott' }, now);
  assert.equal(made.isNew, true);
  first.setPhoto(made.product.id, 'ok', 'dino');

  const later = new ProductCatalog(JSON.parse(JSON.stringify(first)));
  const hit = later.link({ name: 'Zott Jogobella jogurt truskawka 150g' }, now);
  assert.deepEqual([hit.isNew, hit.product.id, hit.product.photo], [false, made.product.id, 'ok']);
  assert.equal(later.changed.size, 0, 'nothing to tell the server');

  const vanilla = later.link({ name: 'Jogurt Zott Jogobella wanilia, 150 g' }, now);
  assert.equal(vanilla.isNew, true);
  assert.notEqual(vanilla.product.id, made.product.id);
  assert.equal(vanilla.product.photo, '');
  assert.deepEqual([...later.changed], [vanilla.product.id]);
});

test('a card seen again after a week says so; ids stay the same from run to run', () => {
  const offer = { name: 'Masło Ekstra Łaciate, 200 g' };
  const a = new ProductCatalog().link(offer, new Date('2026-12-01T10:00:00Z')).product;
  const b = new ProductCatalog().link(offer, new Date('2026-12-09T10:00:00Z')).product;
  assert.equal(a.id, b.id);
  const catalog = new ProductCatalog([a]);
  catalog.link(offer, new Date('2026-12-05T10:00:00Z'));
  assert.equal(catalog.changed.size, 0);
  catalog.link(offer, new Date('2026-12-09T10:00:00Z'));
  assert.deepEqual([...catalog.changed], [a.id]);
  assert.equal(a.seenAt, '2026-12-09');
});

test('brands are found in a name and mended after a misreading', () => {
  assert.deepEqual(brandsIn('Kawa Tchibo Exclusive, 500 g').length, 1);
  assert.match(repairBrands('Kawa mielona Tchlbo, 500 g'), /Tchibo/);
});

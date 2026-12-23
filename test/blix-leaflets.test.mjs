// The server's reading of Blix leaflets, over small copies of the pages Blix serves.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { getLivePromos, scrapeLiveBlixPromosForStore } from '../api/promos.js';
import { findCurrentLeaflets, parseLeafletPage, warsawStamp } from '../lib/blix-leaflets.js';
import { INGREDIENT_MATCHERS, classify, matchOfferToIngredient, resolvePromoPackSize } from '../lib/promo-mechanics.js';

const STORES = ['biedronka', 'lidl', 'kaufland', 'auchan', 'dino'];
const DAY = 86_400_000;
/** 17:00 on 23.12.2026 in Warsaw. */
const NOW = new Date('2026-12-23T16:00:00Z');

const cardDate = (stamp) => {
  const date = new Date(`${stamp.replace(' ', 'T')}Z`);
  return `${date.toLocaleString('en-US', { month: 'long', timeZone: 'UTC' })} ${date.getUTCDate()}, ${date.getUTCFullYear()} ${stamp.slice(11, 16)}`;
};
const card = (store, id, name, start, end) =>
  `<div data-brand-slug="${store}" data-leaflet-id="${id}" data-leaflet-name="${name}" data-x="1" ` +
  `data-date-start="${cardDate(start)}" data-date-end="${cardDate(end)}"><a href="/sklep/${store}/gazetka/${id}/"></a></div>\n`;

const offer = (leafletId, name, price, extra = {}) => ({
  name,
  price,
  percentDiscount: 0,
  brandName: null,
  leafletId,
  pageNumber: 0,
  image: `https://imgproxy.blix.pl/product_occurrence//${leafletId}.jpg`,
  dateStart: { date: '2026-12-21 00:00:00.000000' },
  dateEnd: { date: '2026-12-29 23:59:59.000000' },
  area: { topLeftCorner: { x: 0, y: 0.5 }, bottomRightCorner: { x: 0.2, y: 0.9 } },
  ...extra,
});
const leafletPage = (id, offers, pages = 2) =>
  `<html>\n  window.leaflet = ${JSON.stringify({
    pages: Array.from({ length: pages }, (_, page) => ({
      page,
      image_url: `https://imgproxy.blix.pl/image/leaflet/${id}/p${page}.jpg?ext=$$$EXT$$$&bucket=$$$BUCKET$$$`,
    })),
  })};\n  window.offers = ${JSON.stringify(offers)};\n</html>`;

/** Blix made of `path → page text`; anything else is a 404, a number is that status, a function decides. */
async function withBlix(pages, run) {
  const real = globalThis.fetch;
  const blix = { asked: [], open: 0, mostOpen: 0 };
  globalThis.fetch = async (url) => {
    const path = new URL(url).pathname;
    blix.asked.push(path);
    blix.mostOpen = Math.max(blix.mostOpen, ++blix.open);
    await new Promise((resolve) => setTimeout(resolve, 1));
    blix.open -= 1;
    let page = pages[path] ?? 404;
    if (typeof page === 'function') page = page();
    return typeof page === 'number'
      ? { ok: false, status: page, text: async () => '' }
      : { ok: true, status: 200, text: async () => page };
  };
  const { error } = console;
  console.error = () => {};
  try {
    return await run(blix);
  } finally {
    globalThis.fetch = real;
    console.error = error;
  }
}

/** Every store with one leaflet of one cheese, valid the week around [day]. */
function fiveStores(day, change = {}) {
  const at = (days) => new Date(day.getTime() + days * DAY).toISOString().slice(0, 10);
  const pages = {};
  STORES.forEach((store, i) => {
    const id = 100 + i;
    pages[`/sklep/${store}/`] = card(store, id, 'Gazetka', `${at(-3)} 00:00:00`, `${at(3)} 23:59:00`);
    pages[`/sklep/${store}/gazetka/${id}/`] = leafletPage(id, [
      offer(id, 'Ser gouda', 599, {
        dateStart: { date: `${at(-3)} 00:00:00.000000` },
        dateEnd: { date: `${at(3)} 23:59:59.000000` },
      }),
    ]);
  });
  return { ...pages, ...change };
}
const storesOf = (promos) => [...new Set(promos.map((p) => p.storeId))];

test('stamps are Warsaw time and may be days ahead', () => {
  assert.equal(warsawStamp(NOW), '2026-12-23 17:00:00');
  assert.equal(warsawStamp(new Date('2026-12-30T23:30:00Z'), 3), '2027-01-03 00:30:00');
});

test('only current and about-to-start grocery leaflets are opened', () => {
  const html = [
    card('dino', 1, 'Od środy', '2026-12-16 00:00:00', '2026-12-22 23:00:00'),
    card('dino', 2, 'Gazetka 52', '2026-12-23 00:00:00', '2026-12-29 22:30:00'),
    card('dino', 3, 'Happy Hours', '2026-12-23 00:00:00', '2026-12-23 16:59:00'),
    card('dino', 4, 'Warzywa &amp; owoce', '2026-12-26 00:00:00', '2026-12-31 23:59:00'),
    card('dino', 5, 'Nowy Rok', '2026-12-28 00:00:00', '2027-01-03 23:59:00'),
    card('dino', 6, 'Katalog alkoholowy', '2026-12-14 00:00:00', '2026-12-31 23:59:00'),
    card('lidl', 7, 'Oferta', '2026-12-21 00:00:00', '2026-12-31 23:59:00'),
    card('dino', 2, 'Gazetka 52', '2026-12-23 00:00:00', '2026-12-29 22:30:00'),
  ].join('');
  const found = findCurrentLeaflets('dino', html, NOW);
  assert.deepEqual(found.map((l) => l.url), [
    'https://blix.pl/sklep/dino/gazetka/2/',
    'https://blix.pl/sklep/dino/gazetka/4/',
  ]);
  assert.equal(found[1].name, 'Warzywa & owoce');
});

test('more than five leaflets are read, and twenty at most', () => {
  const html = Array.from({ length: 30 }, (_, i) =>
    card('biedronka', 500 + i, 'Od wtorku', '2026-12-22 00:00:00', '2026-12-30 23:59:00')).join('');
  assert.equal(findCurrentLeaflets('biedronka', html, NOW).length, 20);
});

test('without leaflet cards the links on the store page are followed', () => {
  const html = '<a href="https://blix.pl/sklep/lidl/gazetka/9/">x</a><a href="/sklep/lidl/gazetka/9/">x</a><a href="/sklep/dino/gazetka/8/">x</a>';
  assert.deepEqual(findCurrentLeaflets('lidl', html, NOW).map((l) => l.url), ['https://blix.pl/sklep/lidl/gazetka/9/']);
});

test('an offer carries the picture of the page it is printed on', () => {
  const [first, second] = parseLeafletPage(leafletPage(7, [offer(7, 'Ser', 100), offer(7, 'Kefir', 200, { pageNumber: 1 })]));
  assert.equal(first.leafletPage, 'https://imgproxy.blix.pl/image/leaflet/7/p0.jpg?ext=webp&bucket=2000');
  assert.equal(second.leafletPage, 'https://imgproxy.blix.pl/image/leaflet/7/p1.jpg?ext=webp&bucket=2000');
});

test('a leaflet without offers is read, a page that is no leaflet is not', () => {
  assert.deepEqual(parseLeafletPage(leafletPage(7, [])), []);
  assert.throws(() => parseLeafletPage('<html>Just a moment...</html>'), /no offers list/);
  assert.throws(() => parseLeafletPage(leafletPage(7, [offer(7, 'Ser', 100)], 0)), /no page pictures/);
});

test('a store row has its page, price up to 500 zł and an id that survives the next read', async () => {
  const offers = [
    offer(2, 'Szynka świąteczna', 8999, { brandName: 'Dino' }),
    offer(2, 'Kawa ziarnista 5 kg', 50_001),
    offer(2, 'Ser grana padano', 997),
    offer(2, 'Jogurt naturalny', 249, { dateEnd: { date: '2026-12-23 16:00:00.000000' } }),
    offer(2, 'Kefir', 299, { dateStart: { date: '2026-12-27 00:00:00.000000' } }),
    offer(2, 'Kapsułki do prania Persil', 3999),
    offer(2, 'Płyn do mycia naczyń Fairy Cytryna', 599),
    offer(2, 'Żel pod prysznic Kozie mleko', 799),
    offer(2, 'Piwo Argus grejpfrut', 349),
  ];
  const pages = (list) => ({
    '/sklep/dino/':
      card('dino', 2, 'Gazetka', '2026-12-21 00:00:00', '2026-12-29 23:59:00') +
      card('dino', 3, 'Od czwartku', '2026-12-24 00:00:00', '2026-12-29 23:59:00'),
    '/sklep/dino/gazetka/2/': leafletPage(2, list),
    // "DRUGI ZA 1 ZŁ" is listed at 1,00 zł: no price of the cheese.
    '/sklep/dino/gazetka/3/': leafletPage(3, [offer(3, 'Ser grana padano', 100), offer(3, 'Ser gouda', null)]),
  });
  const read = (list) => withBlix(pages(list), () => scrapeLiveBlixPromosForStore('dino', { now: NOW }));
  const rows = await read(offers);
  const byTitle = Object.fromEntries(rows.map((r) => [r.productTitlePl, r]));

  assert.deepEqual(Object.keys(byTitle).sort(), [
    'Kapsułki do prania Persil', 'Płyn do mycia naczyń Fairy Cytryna', 'Ser gouda', 'Ser grana padano', 'Szynka świąteczna',
  ]);
  assert.equal(byTitle['Szynka świąteczna'].promoPrice, 89.99);
  assert.equal(byTitle['Ser grana padano'].promoPrice, 9.97);
  assert.equal(byTitle['Ser gouda'].promoPrice, 0);
  assert.equal(byTitle['Płyn do mycia naczyń Fairy Cytryna'].ingredientId, 'dish_soap');
  assert.ok(rows.every((r) => /^https:\/\/imgproxy\.blix\.pl\/image\/leaflet\/\d\/p0\.jpg\?ext=webp&bucket=2000$/.test(r.leafletPage)));
  assert.ok(rows.every((r) => r.leafletBox));

  const again = await read([...offers].reverse());
  assert.deepEqual(again.map((r) => r.id).sort(), rows.map((r) => r.id).sort());
});

test('the id of an offer is the one the app gives it', async () => {
  // LiveCatalogSync.toStorePromo: CRC-32 of "normalized name|price", here "ser zolty|599".
  const pages = {
    '/sklep/lidl/': card('lidl', 2, 'Oferta', '2026-12-21 00:00:00', '2026-12-29 23:59:00'),
    '/sklep/lidl/gazetka/2/': leafletPage(2, [offer(2, 'Ser żółty', 599)]),
  };
  const [row] = await withBlix(pages, () => scrapeLiveBlixPromosForStore('lidl', { now: NOW }));
  assert.equal(row.id, 'live_lidl_2_4741887b');
});

test('a deal is labelled by the day it is served on, not the day it was read', async () => {
  const day = new Date('2026-03-02T08:00:00Z');
  const pages = fiveStores(day, {
    '/sklep/dino/gazetka/104/': leafletPage(104, [
      offer(104, 'Ser gouda', 599, { dateStart: { date: '2026-03-02 12:00:00.000000' }, dateEnd: { date: '2026-03-05 23:59:59.000000' } }),
      offer(104, 'Kefir', 299, { dateStart: { date: '2026-03-01 00:00:00.000000' }, dateEnd: { date: '2026-03-02 10:00:00.000000' } }),
    ]),
  });
  await withBlix(pages, async (blix) => {
    const labels = async (now) =>
      (await getLivePromos({ now })).filter((p) => p.storeId === 'dino').map((p) => `${p.productTitlePl} ${p.validLabel}`);
    assert.deepEqual(await labels(day), ['Ser gouda Od 02.03', 'Kefir Do 02.03']);
    const asked = blix.asked.length;
    assert.deepEqual(await labels(new Date('2026-03-02T09:59:00Z')), ['Ser gouda Od 02.03']);
    assert.equal(blix.asked.length, asked, 'a copy younger than two hours is served without asking Blix');
    assert.deepEqual(await labels(new Date('2026-03-02T11:30:00Z')), ['Ser gouda Do 05.03']);
  });
  const [row] = await getLivePromos({ now: new Date('2026-03-02T11:31:00Z') });
  assert.ok(!('startsAt' in row) && !('endsAt' in row));
});

test('a store with one unread leaflet contributes nothing, and no sample deals take its place', async () => {
  const day = new Date('2026-04-06T08:00:00Z');
  const pages = fiveStores(day);
  pages['/sklep/dino/'] += card('dino', 200, 'Gazetka 2', '2026-04-05 00:00:00', '2026-04-08 23:59:00');
  pages['/sklep/dino/gazetka/200/'] = 503;
  await withBlix(pages, async (blix) => {
    assert.deepEqual(storesOf(await getLivePromos({ now: day })), ['biedronka', 'lidl', 'kaufland', 'auchan']);
    assert.equal(blix.asked.filter((p) => p === '/sklep/dino/gazetka/200/').length, 2, 'asked once more, then given up');

    // Blix is left alone for a while, and read again after it.
    const asked = blix.asked.length;
    await getLivePromos({ now: new Date(day.getTime() + 60_000) });
    assert.equal(blix.asked.length, asked);
    pages['/sklep/dino/gazetka/200/'] = leafletPage(200, []);
    assert.ok(storesOf(await getLivePromos({ now: new Date(day.getTime() + 6 * 60_000) })).includes('dino'));
    assert.equal(blix.asked.length, asked + 3, 'only the missing store is read');
  });
});

test('one failed answer is asked for again; a refusal and a leaflet that is gone are not', async () => {
  const day = new Date('2026-05-04T08:00:00Z');
  const pages = fiveStores(day);
  const lidl = pages['/sklep/lidl/gazetka/101/'];
  let answers = 0;
  pages['/sklep/lidl/gazetka/101/'] = () => (++answers === 1 ? 502 : lidl);
  pages['/sklep/kaufland/'] = 403;
  pages['/sklep/auchan/'] += card('auchan', 300, 'Usunięta', '2026-05-03 00:00:00', '2026-05-06 23:59:00');
  await withBlix(pages, async (blix) => {
    assert.deepEqual(storesOf(await getLivePromos({ now: day })), ['biedronka', 'lidl', 'auchan', 'dino']);
    assert.equal(blix.asked.filter((p) => p === '/sklep/kaufland/').length, 1);
    assert.equal(blix.asked.filter((p) => p === '/sklep/auchan/gazetka/300/').length, 1);
  });
});

test('a store that fails later keeps its copy for the day, never into the next one', async () => {
  const day = new Date('2026-06-01T17:00:00Z');
  const redis = new Map();
  const client = {
    mget: async (...keys) => keys.map((k) => redis.get(k) ?? null),
    set: async (key, value) => redis.set(key, value),
  };
  await withBlix(fiveStores(day), () => getLivePromos({ redis: client, now: day }));
  assert.equal(redis.size, 5);

  await withBlix({}, async () => {
    // 22:00 the same day, then 00:30: the leaflets of the day are over and what is left is no full store.
    assert.equal(storesOf(await getLivePromos({ redis: client, now: new Date('2026-06-01T20:00:00Z') })).length, 5);
    assert.deepEqual(await getLivePromos({ redis: client, now: new Date('2026-06-01T22:30:00Z') }), []);
  });
});

test('Redis that cannot be reached costs the cache, not the feed', async () => {
  const day = new Date('2026-07-06T08:00:00Z');
  const down = async () => {
    throw new Error('max request size exceeded');
  };
  await withBlix(fiveStores(day), async () => {
    assert.equal((await getLivePromos({ redis: { mget: down, set: down }, now: day })).length, 5);
  });
});

test('Blix is asked for a few pages at a time, and once for requests that come together', async () => {
  const day = new Date('2026-08-03T08:00:00Z');
  const pages = fiveStores(day);
  for (let id = 400; id < 415; id++) {
    pages['/sklep/biedronka/'] += card('biedronka', id, 'Gazetka', '2026-08-02 00:00:00', '2026-08-05 23:59:00');
    pages[`/sklep/biedronka/gazetka/${id}/`] = leafletPage(id, []);
  }
  await withBlix(pages, async (blix) => {
    const [a, b] = await Promise.all([getLivePromos({ now: day }), getLivePromos({ now: day })]);
    assert.deepEqual(a, b);
    assert.equal(blix.asked.length, 5 + 5 + 15);
    assert.ok(blix.mostOpen <= 8, `${blix.mostOpen} at once`);

    // refresh=1 cannot be used to hammer Blix: a copy is read again after ten minutes at the earliest.
    await getLivePromos({ refresh: true, now: new Date(day.getTime() + 9 * 60_000) });
    assert.equal(blix.asked.length, 25);
    await getLivePromos({ refresh: true, now: new Date(day.getTime() + 11 * 60_000) });
    assert.equal(blix.asked.length, 50);
  });
});

test('baking powder is food, and cosmetics are no ingredient', () => {
  assert.equal(classify('Proszek do pieczenia Gellwe 4-pak'), 'FOOD');
  assert.equal(classify('Proszek do czyszczenia'), 'NON_FOOD');
  assert.equal(matchOfferToIngredient('Maszynka do golenia BIC3 Hybrid'), null);
  assert.equal(matchOfferToIngredient('Żel pod prysznic Kozie mleko Ziaja'), null);
  assert.equal(matchOfferToIngredient('Płyn do mycia naczyń Fairy Cytryna')?.id, 'dish_soap');
});

test('a deal without a size in its name is the pack the app takes it for', () => {
  // The app keeps the served pack where both name the same product, and prices the shopping list by it.
  const kotlin = readFileSync(
    new URL('../android/app/src/main/kotlin/pl/spizarnia/app/data/LiveCatalogSync.kt', import.meta.url), 'utf8');
  const appPacks = new Map();
  for (const [, id, qty, unit] of kotlin.matchAll(/OfferRule\(\s*"([a-z0-9_]+)", ([\d.]+), "([a-z]+)"/g)) {
    if (!appPacks.has(id)) appPacks.set(id, `${Number(qty)} ${unit}`);
  }
  assert.ok(appPacks.size > 150, 'the rules of the app are found');
  const different = INGREDIENT_MATCHERS.filter((m) => appPacks.has(m.id) && appPacks.get(m.id) !== `${m.packQty} ${m.unit}`);
  assert.deepEqual(different.map((m) => m.id), []);

  const pack = (name, price) => {
    const { qty, unitCode } = resolvePromoPackSize(name, matchOfferToIngredient(name), price);
    return `${qty} ${unitCode}`;
  };
  assert.equal(pack('Croissant maślany', 1.59), '1 pcs');
  assert.equal(pack('Tuńczyk w kawałkach w oleju Lisner', 4.32), '160 g');
  assert.equal(pack('Szynka wieprzowa', 3.99), '100 g');
  assert.equal(pack('Śmietanka do kawy UHT Łaciata 10x10 ml 10%', 1.29), '100 ml');
  assert.equal(pack('Jogurt naturalny 4 x 150 g', 4.99), '600 g');
});

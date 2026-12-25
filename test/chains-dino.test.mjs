// Dino's leaflet read off marketdino.pl, over small hand-made copies of its two kinds of answers.
import test from 'node:test';
import assert from 'node:assert/strict';
import { currentLeaflets, decodeDevalue, dinoPack, nuxtData, readDinoOffers } from '../lib/chains/dino.js';

/** 12:00 on 24.12.2026 in Warsaw. */
const NOW = new Date('2026-12-24T11:00:00Z');

/** A value written the way Nuxt writes it: one flat array, members named by their index. */
function devalue(value) {
  const flat = [];
  const add = (v) => {
    const i = flat.length;
    flat.push(v);
    if (Array.isArray(v)) flat[i] = v.map(add);
    else if (v && typeof v === 'object') flat[i] = Object.fromEntries(Object.entries(v).map(([k, x]) => [k, add(x)]));
    return i;
  };
  add(value);
  return flat;
}

const spot = (slug, price, extra = {}) => ({
  ean: '5900000000001',
  product: { slug, name: slug, price },
  isActive: true,
  isAlcohol: false,
  ...extra,
});

const leaflet = (extra = {}) => ({
  id: 388,
  name: 'Gazetka 52 / 2026',
  promoNewsType: 'in_store',
  activeFrom: '2026-12-23 00:00:00',
  activeTo: '2026-12-29 22:30:00',
  pages: [],
  ...extra,
});

const listPage = (leaflets) =>
  `<html><script type="application/json" id="__NUXT_DATA__">${JSON.stringify(devalue({ pinia: { leaflet: { leaflets } } }))}</script></html>`;

const product = (slug, price, { details = {}, ...extra } = {}) =>
  JSON.stringify(
    devalue({
      data: {
        [`product-${slug}`]: {
          details: { name: `Produkt ${slug} 200g`, descriptionList: '200 g', isAlcohol: false, ...details },
          price: { dinoUnit: 'szt.', unit: 'kg', multibuy: false, isXyPromo: false, ...price },
          photos: [
            { main: false, backgroundImage: true, file: { url: 'https://api.marketdino.pl/media/back.png' } },
            { main: true, file: { url: `https://api.marketdino.pl/media/${slug}.png` } },
          ],
          barcodes: [],
          isActive: true,
          ...extra,
        },
      },
    })
  );

const JUICE = {
  details: { name: 'Sok Pomarańczowy Hortex 1l', descriptionList: '1 l' },
  price: '4.49',
  oldPrice: '6.49',
  omnibusPrice: '5.49',
  specialPriceConditions: 'PRZY ZAKUPIE 3 SZTUK',
  multibuy: true,
  multibuyText: 'za szt.',
};
const juice = () => {
  const { details, ...price } = JUICE;
  return product('sok', price, { details });
};

/** `url → text`, a number is that status, anything missing is a 404. Every address asked is noted. */
function site(pages) {
  const asked = [];
  const fetchImpl = async (url) => {
    asked.push(url);
    const slug = /\/produkt\/([^/]+)\/_payload\.json$/.exec(url)?.[1];
    const page = pages[slug ?? 'list'] ?? 404;
    const ok = typeof page === 'string';
    return { ok, status: ok ? 200 : page, arrayBuffer: async () => Buffer.from(ok ? page : '') };
  };
  return { asked, fetchImpl };
}

const shop = (spots, products) => site({ list: listPage([leaflet({ pages: [{ no: 1, hotspots: spots }] })]), ...products });

const read = (s, options = {}) => readDinoOffers({ now: NOW, fetchImpl: s.fetchImpl, log: () => {}, ...options });

test('devalue: wrappers, sets, shared values, negatives and cycles', () => {
  const out = decodeDevalue([{ a: 1, b: 3, c: 3, gone: -1, self: 0, when: 6 }, ['ShallowReactive', 2], ['Set', 4, 5], [4, 5], 'x', 7, ['Date', '2026-12-23T00:00:00.000Z']]);
  assert.deepEqual(out.a, ['x', 7]);
  assert.equal(out.b, out.c);
  assert.equal(out.gone, null);
  assert.equal(out.self, out);
  assert.equal(out.when, '2026-12-23T00:00:00.000Z');
  assert.throws(() => nuxtData('<html></html>'), /__NUXT_DATA__/);
});

test('each kind of price tag', async () => {
  const s = shop(
    [spot('sok', '4.49'), spot('jablkowy', '1.24'), spot('pomidor', '8.99'), spot('chleb', '1.99')],
    {
      sok: juice(),
      jablkowy: product('jablkowy', {
        price: '1.24', oldPrice: '2.49', omnibusPrice: '1.85', reductionValue: '-32%',
        specialPriceConditions: 'PRZY ZAKUPIE 6 SZTUK', xyPromo: '3+3', isXyPromo: true, multibuy: true,
      }),
      pomidor: product('pomidor', { price: '8.99', oldPrice: '12.99', reductionValue: '-30%' }, { details: { name: 'Pomidor kg', descriptionList: '1 kg' } }),
      chleb: product('chleb', { price: '1.99', oldPrice: '1.99', omnibusPrice: '1.79' }),
    }
  );
  const { offers, leaflets } = await read(s);
  const [sok, apple, tomato, bread] = offers;

  assert.deepEqual(sok, {
    storeId: 'dino',
    name: 'Sok Pomarańczowy Hortex 1 l',
    ean: '5900000000001',
    pack: { qty: 1000, unit: 'ml' },
    price: 4.49,
    singlePrice: 6.49,
    lowest30: 5.49,
    percent: 0,
    condition: { type: 'min_qty', qty: 3 },
    loyalty: '',
    limit: 0,
    kind: 'promo',
    from: '2026-12-23',
    to: '2026-12-29',
    leaflet: { id: '388', name: 'Gazetka 52 / 2026', url: 'https://marketdino.pl/gazetka/388', page: 1 },
    source: 'data',
    brand: '',
    kinds: '',
    picture: { url: 'https://api.marketdino.pl/media/sok.png', page: null, area: null },
  });
  assert.deepEqual(apple.condition, { type: 'x_plus_y', qty: 6, free: 3 });
  assert.deepEqual([apple.price, apple.singlePrice, apple.lowest30, apple.percent], [1.24, 2.49, 1.85, 0]);
  assert.deepEqual([tomato.percent, tomato.singlePrice, tomato.lowest30, tomato.pack], [30, 12.99, 0, { qty: 1000, unit: 'g' }]);
  // The same price before and no condition: the leaflet prints the price alone.
  assert.deepEqual([bread.kind, bread.price, bread.singlePrice, bread.lowest30], ['regular', 1.99, 0, 0]);
  assert.equal(leaflets[0].offers, 4);
});

test('what does not add up is left out, and said', async () => {
  const bad = {
    tekst: { price: '1.00', oldPrice: '2.00', specialPriceConditions: 'Z APLIKACJĄ' },
    bezwarunku: { price: '1.00', oldPrice: '2.00', multibuy: true },
    zestaw: { price: '1.50', oldPrice: '2.00', xyPromo: '1+1' },
    niemniej: { price: '2.00', oldPrice: '2.00', specialPriceConditions: 'PRZY ZAKUPIE 2 SZTUK' },
    drozej: { price: '8.99', oldPrice: '5.75' },
    inny: { price: '3.00', oldPrice: '4.00' },
  };
  const products = Object.fromEntries(Object.entries(bad).map(([slug, price]) => [slug, product(slug, price)]));
  const spots = Object.entries(bad).map(([slug, p]) => spot(slug, slug === 'inny' ? '2.50' : p.price));
  const logged = [];
  const s = shop([...spots, spot('sok', '4.49'), spot('dwa', '1.00'), spot('dwa', '2.00')], { ...products, sok: juice() });
  const { offers } = await read(s, { log: (m) => logged.push(m) });

  assert.deepEqual(offers.map((o) => o.name), ['Sok Pomarańczowy Hortex 1 l']);
  const said = logged.join('\n');
  for (const part of ['"Z APLIKACJĄ"', 'without its condition', 'does not add up', 'not below the price of one', 'dearer than', 'another price than the leaflet', 'two prices']) {
    assert.ok(said.includes(part), part);
  }
});

test('alcohol, inactive hotspots and the back cover are not read', async () => {
  const pages = Array.from({ length: 10 }, (_, i) => ({ no: i + 1, hotspots: [] }));
  pages[0].hotspots = [spot('sok', '4.49'), spot('piwo', '3.00', { isAlcohol: true }), spot('stare', '3.00', { isActive: false }), spot('wino', '9.00')];
  pages[1] = { no: 2, isAlcohol: true, hotspots: [spot('wodka', '30.00')] };
  pages[9].hotspots = [spot('tyl', '17.99')];
  const s = site({
    list: listPage([leaflet({ pages })]),
    sok: juice(),
    wino: product('wino', { price: '9.00' }, { details: { isAlcohol: true } }),
  });
  const { offers } = await read(s);
  assert.equal(offers.length, 1);
  assert.deepEqual(s.asked.map((u) => u.split('/').at(-2)), ['lista', 'sok', 'wino']);
});

test('only shop leaflets that have not ended and start within a week', () => {
  const list = [
    leaflet(),
    leaflet({ id: 1, promoNewsType: 'alcohol_catalog' }),
    leaflet({ id: 2, promoNewsType: 'catalog' }),
    leaflet({ id: 3, activeFrom: '2026-12-14 00:00:00', activeTo: '2026-12-23 23:30:00' }),
    leaflet({ id: 4, activeFrom: '2026-12-31 00:00:00', activeTo: '2027-01-05 22:30:00' }),
    leaflet({ id: 5, activeFrom: '2027-01-02 00:00:00', activeTo: '2027-01-09 22:30:00' }),
    // 23:00 UTC is already the next day in Warsaw.
    leaflet({ id: 6, activeFrom: '2026-12-27T23:00:00.000Z', activeTo: '2027-01-03 22:30:00' }),
  ];
  assert.deepEqual(
    currentLeaflets(list, NOW).map((l) => [l.id, l.from, l.to]),
    [['388', '2026-12-23', '2026-12-29'], ['4', '2026-12-31', '2027-01-05'], ['6', '2026-12-28', '2027-01-03']]
  );
});

test('details are kept between runs, and asked again when the leaflet changes its price', async () => {
  const detailsCache = { '1:dawne': {} };
  const first = shop([spot('sok', '4.49')], { sok: juice() });
  await read(first, { detailsCache });
  assert.deepEqual(Object.keys(detailsCache), ['388:sok']);

  const second = shop([spot('sok', '4.49')], {});
  const { offers } = await read(second, { detailsCache });
  assert.equal(second.asked.length, 1);
  assert.equal(offers[0].price, 4.49);
  assert.equal(offers[0].picture.url, 'https://api.marketdino.pl/media/sok.png');

  const third = shop([spot('sok', '3.99')], { sok: product('sok', { price: '3.99', oldPrice: '6.49' }) });
  assert.equal((await read(third, { detailsCache })).offers[0].price, 3.99);
  assert.equal(third.asked.length, 2);
});

test('details of a leaflet not yet started are not kept', async () => {
  const detailsCache = {};
  const s = site({
    list: listPage([leaflet({ id: 390, activeFrom: '2026-12-30 00:00:00', activeTo: '2027-01-05 22:30:00', pages: [{ no: 1, hotspots: [spot('sok', '4.49')] }] })]),
    sok: juice(),
  });
  const { offers } = await read(s, { detailsCache });
  assert.equal(offers[0].from, '2026-12-30');
  assert.deepEqual(detailsCache, {});
});

test('a failure throws instead of answering with no offers', async () => {
  await assert.rejects(read(site({ list: 500 })), /HTTP 500/);
  await assert.rejects(read(site({})), /gone/);
  await assert.rejects(read(site({ list: listPage([]) })), /no current leaflet/);
  await assert.rejects(read(shop([spot('sok', '4.49')], { sok: 503 })), /HTTP 503/);
  await assert.rejects(read(shop([spot('sok', '4.49')], { sok: 403 })), /HTTP 403/);
  await assert.rejects(read(shop([spot('sok', '4.49')], { sok: '<html>are you a robot</html>' })));
  await assert.rejects(read(shop([spot('sok', '4.49')], {})), /product pages are missing/);
  await assert.rejects(read(shop([], {})), /no offer/);
});

test('the size of what one price buys', () => {
  const pack = (name, size = '', extra = {}) => dinoPack({ name, size, dinoUnit: 'szt.', ...extra });
  const g = (qty) => ({ qty, unit: 'g' });
  assert.deepEqual(pack('Korniszony Vera 680/370g', '680 / 370 g'), g(370));
  assert.deepEqual(pack('Krewetki 40-60szt 778/700g'), g(700));
  assert.deepEqual(pack('Herbata 100x2g'), g(200));
  assert.deepEqual(pack('Lody Kaktus 8+1 gratis x45ml', '2 rodzaje, 9 szt. x 45 ml / 1 opak.'), { qty: 405, unit: 'ml' });
  assert.deepEqual(pack('Pieluchomajtki 11-17kg Pampers 32szt'), { qty: 32, unit: 'pcs' });
  assert.deepEqual(pack('Worki na śmieci Liff 35l 34szt'), { qty: 34, unit: 'pcs' });
  assert.deepEqual(pack('Kiełbasa Śląska extra', '1 kg * dostępne również opakowanie 0,57 kg'), g(1000));
  assert.deepEqual(pack('Ser Serenada Spomlek kg'), g(1000));
  assert.deepEqual(pack('Szynka Boryny', '', { varWeight: true, unit: 'Kilogramy' }), g(1000));
  assert.deepEqual(pack('Banany', '', { dinoUnit: 'kg' }), g(1000));
  assert.deepEqual(pack('Oliwki', '', { dinoUnit: '100 g' }), g(100));
  assert.equal(pack('Pojemnik 0,8/0,95/1,04l mix'), null);
  assert.equal(pack('Zestaw kokard'), null);
});

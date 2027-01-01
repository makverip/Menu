// Lidl's leaflets, over short made-up pages laid out the way `pdftotext -raw` gives them.
import test from 'node:test';
import assert from 'node:assert/strict';
import { LIDL_LIST_URL, parseLidlPages, readLidlOffers, requireXpdf } from '../lib/chains/lidl.js';

const LEAFLET = { id: 'gazetka', name: 'Gazetka', url: 'https://www.lidl.pl/l/pl/gazetki/gazetka/ar/0', from: '2026-12-21', to: '2027-01-03' };

const page = (...lines) => lines.join('\n');
const block = (brand, name, pack, unit, old) => page(brand, name, pack, ...(unit ? [unit] : []), ...(old ? [old] : []));
const oldPrice = (opak, unit) => page('* stara cena', 'regularna/', 'cena przed obniżką:', `${opak}/opak.,`, unit);
const cut = (percent, price, old) => page(`-${percent}%`, price, 'Nowa cena', 'regularna', `${old}*`);
const regular = (price) => page(price, 'Cena', 'regularna');

const read = (text) => {
  const notes = [];
  return { offers: parseLidlPages(text, LEAFLET, notes), notes: notes.map((n) => `${n.name}: ${n.why}`) };
};
const prices = (offers) => offers.map((o) => [o.name, o.price]);

test('a new regular price is paired by arithmetic, wherever the tags stand', () => {
  const { offers, notes } = read(
    page(
      'ceny',
      'Twoje',
      'niskie PILOS',
      'Ser gouda',
      'w plastrach',
      '300 g',
      '1 kg = 28,30',
      oldPrice('9,99', '1 kg = 33,30'),
      block('MILKA', 'Pieguski z czekoladą', '135 g', '100 g = 4,44', page('* stara cena regularna/najniższa', 'cena z 30 dni przed obniżką:', '6,99/opak., 100 g = 5,18')),
      // Two tags sharing a line, the other product's first.
      page('-14%', '5,99', 'Nowa cena', 'regularna', '6,99* -15%'),
      page('8,49', 'Nowa cena', 'regularna', '9,99*')
    )
  );
  assert.deepEqual(notes, []);
  assert.deepEqual(offers[0], {
    storeId: 'lidl',
    name: 'Ser gouda w plastrach Pilos 300 g',
    ean: '',
    pack: { qty: 300, unit: 'g' },
    price: 8.49,
    singlePrice: 0,
    lowest30: 0,
    percent: 0,
    condition: { type: 'none' },
    loyalty: '',
    limit: 0,
    kind: 'regular',
    from: '2026-12-21',
    to: '2027-01-03',
    leaflet: { id: 'gazetka', name: 'Gazetka', url: LEAFLET.url, page: 1 },
    source: 'pdf',
    brand: 'Pilos',
    kinds: '',
    picture: null,
  });
  assert.deepEqual([offers[1].price, offers[1].lowest30, offers[1].brand], [5.99, 6.99, 'Milka']);
});

test('litre packs have only the old price to go by', () => {
  const milk = (name, old) => block('VEMONDO', name, '1 L', '', page('* stara cena regularna/', 'najniższa cena z 30 dni', 'przed obniżką:', `1 L = ${old}`));
  const good = read(page(milk('Napój kokosowy', '6,19'), milk('Napój migdałowy', '6,19'), cut(19, '4,99', '6,19'), cut(19, '4,99', '6,19')));
  assert.deepEqual(good.offers.map((o) => [o.price, o.lowest30, o.pack.qty]), [[4.99, 6.19, 1000], [4.99, 6.19, 1000]]);

  const differ = read(page(milk('Napój kokosowy', '6,19'), cut(19, '4,99', '6,19'), cut(3, '5,99', '6,19')));
  assert.equal(differ.offers.length, 0);
  assert.match(differ.notes[0], /several price tags/);

  const missing = read(page(milk('Napój kokosowy', '6,19'), milk('Napój migdałowy', '6,19'), cut(19, '4,99', '6,19')));
  assert.equal(missing.offers.length, 0);
  assert.match(missing.notes[0], /fewer tags/);
});

test('an everyday price', () => {
  const croissant = block('', 'Croissant maślany', '60 g', '100 g = 2,65');
  const soap = block('PERSIL', 'Żel do prania', '2,475 L, 2,475 kg, 2,75 kg', page('1 L = 20,20', '1 kg = 20,20/18,18'));
  const { offers, notes } = read(page(regular('49,99'), croissant, soap, block('SOLEVITA', 'Sok jabłkowy', '1 L', ''), '1,59 2,49', 'Cena', 'regularna', 'Cena', 'regularna'));
  assert.deepEqual(prices(offers), [['Croissant maślany 60 g', 1.59], ['Żel do prania Persil', 49.99]]);
  assert.deepEqual([offers[0].kind, offers[0].singlePrice, offers[1].pack], ['regular', 0, null]);
  assert.deepEqual(notes, ['Sok jabłkowy Solevita 1 L: no unit price to prove the price by']);

  // A price nothing calls regular (a coupon's) leaves the page's other prices in doubt.
  assert.equal(read(page(croissant, '1,59', regular('2,49'))).offers.length, 0);
});

test("a sponsor's slogan is no part of the name", () => {
  const { offers } = read(page('Oficjalny dostawca', 'świeżych warzyw i owoców', 'dla Reprezentacji Polski', block('', 'Croissant maślany', '60 g', '100 g = 2,65'), regular('1,59')));
  assert.deepEqual(prices(offers), [['Croissant maślany 60 g', 1.59]]);
});

test('what cannot be proven is left out', () => {
  const gouda = (unit, old) => block('PILOS', 'Ser gouda', '300 g', unit, old);
  const good = oldPrice('9,99', '1 kg = 33,30');
  const why = (...parts) => {
    const { offers, notes } = read(page(...parts));
    assert.equal(offers.length, 0);
    return notes.join(' ');
  };
  assert.match(why(gouda('1 kg = 28,30', good), cut(15, '7,49', '9,99')), /no price tag agrees/);
  assert.match(why(gouda('1 kg = 28,30', good), cut(40, '8,49', '9,99')), /does not add up/);
  assert.match(why(gouda('1 kg = 28,30', oldPrice('9,99', '1 kg = 35,00')), cut(15, '8,49', '9,99')), /disagree/);
  assert.match(why(gouda('', good), cut(15, '8,49', '9,99')), /no unit price/);
  assert.match(why(block('PERŁA', 'Piwo jasne', '500 ml', '1 L = 5,98'), regular('2,99')), /alcohol/);
  // Another shop's prices next to Lidl's are a comparison, not an offer.
  assert.equal(read(page('Sprawdziliśmy 10 Biedronek.', gouda('1 kg = 28,30', ''), regular('8,49'))).offers.length, 0);
});

test('a promotion, and a coupon that cannot be tied to it', () => {
  const text = page(
    block('PILOS', 'Ser gouda', '300 g', '1 kg = 23,30', page('* najniższa cena z 30 dni przed obniżką:', '9,99/opak., 1 kg = 33,30')),
    page('-30%', '6,99', '9,99*')
  );
  const [offer] = read(text).offers;
  assert.deepEqual([offer.kind, offer.price, offer.singlePrice, offer.lowest30, offer.percent], ['promo', 6.99, 9.99, 9.99, 30]);

  const coupon = read(page(text, 'Aktywuj kupon Lidl Plus'));
  assert.equal(coupon.offers.length, 0);
  assert.match(coupon.notes[0], /coupon or a multi-buy/);
});

test('a page with its own days, and one product at two prices', () => {
  const gouda = block('PILOS', 'Ser gouda', '300 g', '1 kg = 28,30');
  const dated = (line) => parseLidlPages(page(line, gouda, regular('8,49')), LEAFLET)[0];
  assert.deepEqual([dated('Od wtorku, 29.12').from, dated('Od wtorku, 29.12').to], ['2026-12-29', '2027-01-03']);
  assert.deepEqual([dated('Od poniedziałku, 28.12 do czwartku, 31.12').from, dated('Od poniedziałku, 28.12 do czwartku, 31.12').to], ['2026-12-28', '2026-12-31']);
  assert.equal(dated('Od pon., 28.12 do 2.01').to, '2027-01-02');

  const other = block('PILOS', 'Ser gouda', '300 g', '1 kg = 26,63');
  const twice = read([page(gouda, regular('8,49')), page(other, regular('7,99'))].join('\f'));
  assert.equal(twice.offers.length, 0);
  assert.deepEqual(twice.notes, ['Ser gouda Pilos 300 g: two prices in one leaflet']);
});

/* ---------- the weekly leaflets, whose tags run two prices together ---------- */

const terms = (offers) => offers.map((o) => [o.name, o.price, o.singlePrice, o.condition.qty ?? 1, o.loyalty, o.limit]);
const several = (qty, ...more) => page(`* cena za 1 szt. przy zakupie ${qty} szt.`, `lub wielokrotności ${qty} szt.`, ...more);
const roll = page('Bułka fitness', '80 g', '100 g = 1,11', 'Cena przed obniżką/', 'cena poza promocją:', '0,99/szt., 100 g = 1,24', several(4), '0,89*0,99', 'Taniej', 'przy zakupie 4');

test('two prices run together: a cut, a price for several, a price as it is', () => {
  const { offers, notes } = read(
    page(
      page('Winogrona jasne', 'bezpestkowe', '500 g', '1 kg = 17,98', '* cena przed obniżką:', '14,99/opak., 1 kg = 29,98', '8,9914,99*', '-40%'),
      page('Miniarbuzy, luzem', '1 kg', '* cena przed obniżką/', 'cena poza promocją:', '1 kg = 9,99', 'Limit: 3 kg na paragon.', '7,999,99*', '-20% DESKA SERÓW'),
      page('Ser gran reserva', '100 g', '1 kg = 99,90', '* cena przed obniżką:', '12,99/100 g, 1 kg = 129,90', '9,9912,99*', '-23%'),
      roll,
      page('LET’S HAVE', 'A PARTY!', 'Churrosy', '200 g', '1 kg = 49,95', '9,99', 'Supercena'),
      page('Bułka typu górskiego', '75 g', '100 g = 1,32', '0,99', '75 g')
    )
  );
  assert.deepEqual(notes, []);
  assert.deepEqual(terms(offers), [
    ['Winogrona jasne bezpestkowe 500 g', 8.99, 14.99, 1, '', 0],
    ['Miniarbuzy, luzem 1 kg', 7.99, 9.99, 1, '', 0],
    ['Ser gran reserva Deska Serów 100 g', 9.99, 12.99, 1, '', 0],
    ['Bułka fitness 80 g', 0.89, 0.99, 4, '', 0],
    ['Churrosy Let’S Have A Party! 200 g', 9.99, 0, 1, '', 0],
    ['Bułka typu górskiego 75 g', 0.99, 0, 1, '', 0],
  ]);
  assert.deepEqual(offers.map((o) => [o.kind, o.percent]), [['promo', 40], ['promo', 20], ['promo', 23], ['promo', 0], ['regular', 0], ['regular', 0]]);
});

const APP = page('Szczegóły promocji dostępne', 'w aplikacji Lidl Plus.');
const tartare = page('SOKOŁÓW', 'Tatar wołowy', '200 g', '100 g = 2,50', 'Cena przed obniżką/cena poza', 'promocją: 9,99/opak., 100 g = 5,00', '* cena za 1 opak. przy zakupie', '2 opak. lub wielokrotności 2 opak.', 'Limit: 4 opak. na ofertę.', APP);
const tripe = page('RZEŹNIK', 'Flaki wołowe', '500 g', '1 kg = 17,98', '* cena przed obniżką:', '10,99/opak., 1 kg = 21,98', '8,9910,99*', '-18%');

test('a coupon and a number of packs belong to the product whose footnote names them', () => {
  const free = page('Awokado Hass', '1 szt.', 'Cena poza promocją: 6,99/szt.', 'Cena za 1 szt. przy zakupie 2 szt.', 'lub wielokrotności 2 szt.: 3,49/szt.', 'Limit: 3 szt. gratis na kupon.', APP, 'Aktywuj kupon i zeskanuj aplikację', '1 + 1 gratis', '6,99', 'Cena poza promocją', '3,49', 'To wychodzi', 'za sztukę');
  const { offers, notes } = read(page('4,99*9,99', 'Zeskanuj aplikację', '-50%', 'przy zakupie 2', tartare, tripe, free));
  assert.deepEqual(notes, []);
  assert.deepEqual(terms(offers), [
    ['Tatar wołowy Sokołów 200 g', 4.99, 9.99, 2, 'app', 4],
    ['Flaki wołowe Rzeźnik 500 g', 8.99, 10.99, 1, '', 0],
    ['Awokado Hass 1 szt.', 3.49, 6.99, 2, 'coupon', 0],
  ]);

  // A coupon no footnote explains could be anyone's.
  const stray = read(page(tripe, 'Aktywuj kupon', 'i zeskanuj aplikację'));
  assert.equal(stray.offers.length, 0);
  assert.match(stray.notes[0], /coupon or a multi-buy/);
});

test('prices of the weekly leaflet that prove nothing are left out', () => {
  const why = (text) => {
    const { offers, notes } = read(text);
    assert.equal(offers.length, 0);
    return notes.join(' ');
  };
  assert.match(why(roll.replace('0,89*0,99', '0,79*0,99')), /no price tag agrees/);
  assert.match(why(roll.replace('100 g = 1,24', '100 g = 1,50')), /disagree/);
  assert.match(why(roll.replace('lub wielokrotności 4', 'lub wielokrotności 6')), /number of packs/);
  // The tags of two cuts mixed up, without a percentage to tell: 12,99 is not the price of the first.
  assert.match(why(page('Karkówka', '1 kg', '* cena przed obniżką:', '1 kg = 18,49', '11,99', '12,99', 'j p n', '18,49*')), /unclear/);
  // Days in letters the PDF does not name.
  assert.match(why(page(tripe, 'd d . d .')), /days of the page/);
  assert.match(why(page('Corona', '330 ml', '1 L = 12,09', '3,99', 'Supercena', 'Piwa')), /alcohol/);
});

/* ---------- reading the site ---------- */

const NOW = new Date('2026-12-24T11:00:00Z');
const PAGE = page(block('PILOS', 'Ser gouda', '300 g', '1 kg = 28,30'), regular('8,49'));

const flyer = (slug, extra = {}) =>
  JSON.stringify({
    success: true,
    flyer: { name: 'Gazetka', title: slug, offerStartDate: '2026-12-21', offerEndDate: '2027-01-03', pdfUrl: `https://assets.example/${slug}.pdf`,
      pages: [{ number: 1, image: 'https://imgproxy.example/small.jpg', zoom: `https://imgproxy.example/${slug}-1.jpg` }], ...extra },
  });
const related = (slug, extra = {}) => ({ slug, name: 'Gazetka', title: slug, endDate: '2027-01-03T23:59:59+01:00', ...extra });
const link = (slug) => `<a href="/l/pl/gazetki/${slug}/ar/0">x</a>`;

function site(pages) {
  const asked = [];
  const fetchImpl = async (url) => {
    const key = url === LIDL_LIST_URL ? 'list' : new URL(url).searchParams.get('flyer_identifier');
    asked.push(key);
    const body = pages[key] ?? 404;
    const ok = typeof body === 'string';
    return { ok, status: ok ? 200 : body, arrayBuffer: async () => Buffer.from(ok ? body : '') };
  };
  return { asked, fetchImpl };
}

const run = (s, pdfToText = async () => PAGE) => readLidlOffers({ now: NOW, fetchImpl: s.fetchImpl, pdfToText, log: () => {} });

test('leaflets of the list and the related ones, without alcohol and ended ones', async () => {
  const s = site({
    list: link('jedzenie') + link('katalog-alkoholi-i-win') + link('stara') + link('zdjeta'),
    jedzenie: flyer('jedzenie', {
      relatedFlyers: [related('nastepna'), related('wina'), related('dawna', { endDate: '2026-12-20T23:59:59+01:00' }), related('mocne', { name: 'Katalog alkoholi' })],
    }),
    stara: flyer('stara', { offerEndDate: '2026-12-23' }),
    nastepna: flyer('nastepna', { offerStartDate: '2026-12-28' }),
  });
  const read = [];
  const { offers, leaflets } = await run(s, async (url) => (read.push(url), PAGE));
  assert.deepEqual(s.asked, ['list', 'jedzenie', 'stara', 'zdjeta', 'nastepna']);
  assert.deepEqual(read, ['https://assets.example/jedzenie.pdf', 'https://assets.example/nastepna.pdf']);
  assert.deepEqual(offers.map((o) => [o.leaflet.id, o.from, o.price]), [['jedzenie', '2026-12-21', 8.49], ['nastepna', '2026-12-28', 8.49]]);
  assert.deepEqual(leaflets[0], {
    id: 'jedzenie',
    name: 'Gazetka jedzenie',
    url: 'https://www.lidl.pl/l/pl/gazetki/jedzenie/ar/0',
    from: '2026-12-21',
    to: '2027-01-03',
    pages: ['https://imgproxy.example/jedzenie-1.jpg'],
    offers: 1,
  });
});

test('a failure throws instead of answering with no offers', async () => {
  const good = { list: link('a'), a: flyer('a') };
  await assert.rejects(run(site({ list: 503 })), /HTTP 503/);
  await assert.rejects(run(site({ list: '<html></html>' })), /names none/);
  await assert.rejects(run(site({ list: link('a'), a: 500 })), /HTTP 500/);
  await assert.rejects(run(site({ list: link('a'), a: '{}' })), /no leaflet in the answer/);
  await assert.rejects(run(site({ list: link('a'), a: flyer('a', { offerEndDate: '2026-12-01' }) })), /no current leaflet/);
  await assert.rejects(run(site(good), async () => { throw new Error('pdftotext failed'); }), /pdftotext failed/);
  await assert.rejects(run(site(good), async () => 'Baterie i fajerwerki'), /no offer/);
});

test('a leaflet most of whose products find no price tag is a failure, a few are not', async () => {
  const s = () => site({ list: link('a'), a: flyer('a') });
  const lost = (n) => Array.from({ length: n }, (_, i) => page(block('PILOS', `Serek numer ${'abc'[i]}`, '200 g', '1 kg = 10,00'), regular('7,77'))).join('\f');
  assert.equal((await run(s(), async () => `${PAGE}\f${lost(1)}`)).offers.length, 1);
  await assert.rejects(run(s(), async () => `${PAGE}\f${lost(3)}`), /3 products without a price tag that agrees, only 1/);
});

test('only the pdftotext of xpdf is accepted', async () => {
  const says = (error, stdout, stderr) => (command, args, options, done) => done(error, stdout, stderr);
  await requireXpdf(says(new Error('exit 99'), 'pdftotext version 4.06 [www.xpdfreader.com]\nCopyright 1996-2025 Glyph & Cog, LLC\n', ''));
  await assert.rejects(requireXpdf(says(null, '', 'pdftotext version 26.12.0\nCopyright 2005-2026 The Poppler Developers\n')), /xpdf is needed, found: pdftotext version 26\.12\.0/);
  await assert.rejects(requireXpdf(says(new Error('spawn pdftotext ENOENT'), '', '')), /ENOENT/);
});

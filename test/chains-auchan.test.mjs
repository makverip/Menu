import test from 'node:test';
import assert from 'node:assert/strict';
import { AUCHAN_LEAFLETS_URL, listAuchanLeaflets, offersOfPage, readAuchanOffers, readDetails, readLaterStarts, readSections } from '../lib/chains/auchan.js';

// What tools/promos/auchan-page.mjs gives of a page, made up by hand for a page as wide as the measures.

const PAGE = { width: 910, height: 1390 };

/** Lines of words one under another from x,y. */
const lines = (x, y, texts, conf = 95) =>
  texts.map((text, i) => ({
    left: x, right: x + text.length * 7, top: y + i * 16, bottom: y + i * 16 + 12, text, words: text.split(' ').map((word) => ({ text: word, conf })),
  }));

/** A word of the page as a whole. */
const word = (text, x, y, h = 22) => ({ text, conf: 95, x, y, w: text.length * h * 0.6, h });

const FIRST = ['* Cena sprzed pierwszego', 'zastosowania obniżki.'];
const LOWEST = ['* Najniższa cena', 'z 30 dni przed obniżką.'];
const digits = (text, more = {}) => ({ ocr: text, shape: text, conf: 95, ...more });

/** One price box with its small print, name and detail lines. */
function box({ x = 40, y = 340, price, before = '', unit = 'opak.', banner = '', percent = '', colour = 'red', colours = [], small = FIRST, words, inBox, gift = '', beside = [] }) {
  const read = lines(x, y + 84, [...small, ...words]);
  return {
    place: { x, y: y - 40, w: 160, h: 120 },
    price: { x, y, w: 160, h: 80 },
    colour,
    digits: typeof price === 'string' ? digits(price) : price,
    inBox: inBox ?? `${before ? `${before}* ` : ''}${unit}`,
    unit,
    banner,
    colours,
    percent: typeof percent === 'string' ? (percent ? digits(percent) : null) : percent,
    gift,
    under: [read, read],
    beside: [beside, beside],
  };
}

const LEAFLET = { id: 'swieta-0312', name: 'Święta', url: 'https://www.auchan.pl/pl/gazetka/swieta-0312', page: 4, from: '2026-12-03', to: '2026-12-09' };

function parse(boxes, words = []) {
  const dropped = [];
  const found = offersOfPage({ ...PAGE, words, boxes: [boxes].flat(), signs: [] }, LEAFLET, (why) => dropped.push(why));
  return { found, offers: found.map((f) => f.offer), dropped };
}

const avocado = { price: '979', before: '12,99', banner: '24% TANIEJ', percent: '24', colours: ['yellow'], words: ['Awokado', '700 g, w siatce', '(13,99 zł/kg)'] };

test('a price box becomes an offer, with the place of its price and of its words', () => {
  const { found, dropped } = parse(box(avocado));
  assert.deepEqual(dropped, []);
  assert.equal(found.length, 1);
  const { offer: o, box: place, words } = found[0];
  assert.equal(o.name, 'Awokado 700 g');
  assert.deepEqual(o.pack, { qty: 700, unit: 'g' });
  assert.deepEqual([o.price, o.singlePrice, o.percent, o.lowest30, o.loyalty, o.source], [9.79, 12.99, 24, 0, '', 'ocr']);
  assert.deepEqual(o.condition, { type: 'none' });
  assert.deepEqual([o.from, o.to], ['2026-12-03', '2026-12-09']);
  assert.deepEqual(o.leaflet, { id: 'swieta-0312', name: 'Święta', url: LEAFLET.url, page: 4 });
  assert.deepEqual(place, { x: 40, y: 300, w: 160, h: 120 });
  assert.ok(words.y > place.y + place.h && words.h > 20, 'the words stand under the box');
});

test('places are told in the pixels of the page, however large it is', () => {
  const twice = (v) => (Array.isArray(v) ? v.map(twice) : v && typeof v === 'object' ? Object.fromEntries(Object.entries(v).map(([k, w]) => [k, ['x', 'y', 'w', 'h', 'left', 'right', 'top', 'bottom', 'width', 'height'].includes(k) && typeof w === 'number' ? w * 2 : twice(w)])) : v);
  const [one] = offersOfPage(twice({ ...PAGE, words: [], boxes: [box(avocado)], signs: [] }), LEAFLET);
  assert.equal(one.offer.price, 9.79);
  assert.deepEqual(one.box, { x: 80, y: 600, w: 320, h: 240 });
});

test('"najniższa cena z 30 dni" fills lowest30', () => {
  const [o] = parse(box({ ...avocado, small: LOWEST })).offers;
  assert.equal(o.lowest30, 12.99);
});

test('a price counts only when its digits were read alike twice', () => {
  for (const price of [digits('979', { shape: '879' }), digits('979', { shape: '97' }), digits('979', { conf: 60 })]) {
    const { offers, dropped } = parse(box({ ...avocado, price }));
    assert.deepEqual([offers.length, dropped], [0, ['the price was not read']]);
  }
});

test('numbers that contradict each other drop the offer', () => {
  const why = ['the numbers do not bear each other out'];
  assert.deepEqual(parse(box({ ...avocado, price: '879' })).dropped, why, 'the percentage');
  assert.deepEqual(parse(box({ ...avocado, words: ['Awokado', '700 g, w siatce', '(15,99 zł/kg)'] })).dropped, why, 'the price per kilo');
  assert.deepEqual(parse(box({ ...avocado, before: '8,99', percent: '' })).dropped, why, 'a price before that is lower');
});

test('a price before that no percentage confirms is not told', () => {
  const [o] = parse(box({ ...avocado, percent: digits('24', { shape: '74' }) })).offers;
  assert.deepEqual([o.price, o.singlePrice, o.percent], [9.79, 0, 0]);
});

test('SUPERCENA: the big price alone', () => {
  const [o] = parse(box({ price: '1999', banner: 'SUPERCENA', colour: 'white', colours: ['yellow'], small: [], words: ['Filety śledziowe', '700 g (2,86 zł/100 g)'] })).offers;
  assert.deepEqual([o.price, o.singlePrice, o.percent], [19.99, 0, 0]);
  assert.deepEqual(o.pack, { qty: 700, unit: 'g' });
});

const OUTSIDE = 'cena za 1 opak. poza promocją opak.';
const crisps = { price: '947', banner: '60% TANIEJ! | DRUGI PRODUKT', percent: '60', colours: ['yellow', 'red'], small: [], inBox: OUTSIDE, words: ["Chipsy Lay's, wybrane rodzaje,", '180-200 g (5,26-4,74 zł/100 g)', 'cena za 2 opak. - 13,26 zł (3,68-3,32 zł/100 g)'] };

test('the second one cheaper: the big price is the one without the deal', () => {
  const [o] = parse(box(crisps)).offers;
  assert.deepEqual([o.price, o.singlePrice, o.percent], [6.63, 9.47, 0]);
  assert.deepEqual(o.condition, { type: 'second_percent', percent: 60 });
  assert.equal(o.name, "Chipsy Lay's 180 g/200 g", 'the price is for either size');
  assert.equal(o.pack, null);
});

test('a leaflet that sets it the other way round: the big price is the one in the deal', () => {
  const two = { price: '200', before: '2,27', banner: '11% TANIEJ PRZY ZAKUPIE 2', percent: '11', colours: ['yellow'], words: ['Surimi paluszki', '100 g', 'cena za 2 opak. - 4,00 zł (2,00 zł/100 g)', 'cena przy zakupie 1 opak. - 2,27 zł'] };
  const [o] = parse(box(two)).offers;
  assert.deepEqual([o.price, o.singlePrice], [2, 2.27]);
  assert.deepEqual(o.condition, { type: 'min_qty', qty: 2 });
  assert.equal(o.percent, 0, 'the percentage belongs to a plain cut only');
});

test('a price for two packs, with the lowest one of 30 days in the small print', () => {
  const pasta = { price: '639', banner: '21% TANIEJ PRZY ZAKUPIE 2', percent: '21', inBox: OUTSIDE, colours: ['yellow'], small: ['Najniższa cena z 30 dni', 'przed obniżką - 6,39 zł.'], words: ['Makarony 100% Durum', 'al Bronzo Molisana', 'wybrane rodzaje, 500 g (12,78 zł/kg)', 'cena za 2 opak. - 9,98 zł (9,98 zł/kg)'] };
  const [o] = parse(box(pasta)).offers;
  assert.equal(o.name, 'Makarony 100% Durum al Bronzo Molisana 500 g');
  assert.deepEqual([o.price, o.singlePrice, o.lowest30], [4.99, 6.39, 6.39]);
  assert.deepEqual(o.condition, { type: 'min_qty', qty: 2 });
});

test('two and one: free, or for a złoty', () => {
  const bars = { price: '348', banner: '2+1', gift: 'GRATIS(1)', colours: ['red'], colour: 'yellow', small: [], inBox: OUTSIDE, words: ['Baton czekoladowy', '45 g', 'cena za 1 opak. przy zakupie', '3 opak. - 2,32 zł'] };
  const [free] = parse(box(bars)).offers;
  assert.deepEqual([free.price, free.singlePrice, free.condition], [2.32, 3.48, { type: 'x_plus_y', qty: 3, free: 1 }]);
  const [zloty] = parse(box({ ...bars, price: '999', gift: 'ZA1ZŁO', words: ['Tortilla chips', '400 g', 'cena za 1 opak. przy zakupie', '3 opak. - 6,99 zł'] })).offers;
  assert.deepEqual([zloty.price, zloty.condition], [6.99, { type: 'min_qty', qty: 3 }], 'no pack of it is free');
});

test('the second one for a price of its own', () => {
  const [o] = parse(box({ price: '996', banner: 'DRUGI ZA 5 ZŁ', colours: ['red', 'yellow'], colour: 'white', small: [], inBox: 'szt.', unit: 'szt.', words: ['Passata Mutti', 'wybrane rodzaje, 700 g (14,23 zł/kg)', 'cena za 1 szt. przy zakupie', '2 szt. - 7,48 zł'] })).offers;
  assert.deepEqual([o.price, o.singlePrice, o.condition], [7.48, 9.96, { type: 'second_price', price: 5 }]);
});

test('a deal that cannot be read whole, or whose price does not follow from it, is dropped', () => {
  assert.deepEqual(parse(box({ ...crisps, words: crisps.words.slice(0, 2) })).dropped, ['the price in the deal was not read']);
  assert.deepEqual(parse(box({ ...crisps, percent: '50' })).dropped, ['the deal and the price in it do not fit']);
  assert.deepEqual(parse(box({ ...crisps, banner: '60% TANIEJ!' })).dropped, ['a condition that could not be read whole']);
  assert.deepEqual(parse(box({ ...crisps, banner: 'TRZECI ZA GROSZ', percent: '' })).dropped, ['a condition that could not be read whole']);
});

test('Skarbonka: the till price, the price without the card, the star above it', () => {
  const card = { price: '5998', before: '99,98', banner: 'Z KARTĄ SKARBONKA 40% TANIEJ', percent: '40', colour: 'blue', colours: ['pink'], small: LOWEST, words: ['Kapsułki do prania', '50 szt.', 'cena bez karty - 89,99 zł'] };
  const [o] = parse(box(card)).offers;
  assert.deepEqual([o.loyalty, o.price, o.singlePrice, o.lowest30], ['card', 59.98, 89.99, 99.98]);
});

test('loose goods are sold by the kilo, others of unknown size by the piece', () => {
  const pears = { price: '489', before: '6,98', banner: '29% TANIEJ', percent: '29', colours: ['yellow'], words: ['Gruszki', 'luzem,', 'kraj pochodzenia: Polska'] };
  assert.deepEqual(parse(box({ ...pears, unit: '' })).dropped, ['loose goods, and the unit of the price was not read']);
  const [o] = parse(box({ ...pears, unit: 'kg' })).offers;
  assert.deepEqual([o.name, o.pack], ['Gruszki 1 kg', { qty: 1000, unit: 'g' }]);
  const [piece] = parse(box({ ...pears, unit: 'szt.', words: ['Awokado hass', 'kraj pochodzenia', 'w zależności od danej partii'] })).offers;
  assert.deepEqual([piece.name, piece.pack], ['Awokado hass', null]);
});

test('a name beside the box, past the words of a package', () => {
  const beside = [...lines(230, 330, ['NAŁĘCZOWIANKA']), ...lines(236, 372, ['Woda Nałęczowianka', 'gazowana, lekko gazowana', 'lub niegazowana, 6 x 1,5 l (1,67 zł/l)', 'cena za 2 opak. - 20,28 zł (1,13 zł/l)'])];
  const [o] = parse(box({ price: '1499', banner: '32% TANIEJ PRZY ZAKUPIE 2', percent: '32', inBox: OUTSIDE, words: [], small: ['Najniższa cena z 30 dni', 'przed obniżką - 14,99 zł.'], beside })).offers;
  assert.equal(o.name, 'Woda Nałęczowianka gazowana, lekko gazowana lub niegazowana 9 l');
  assert.deepEqual([o.price, o.singlePrice], [10.14, 14.99]);
});

test('what stands far below a box is not its name', () => {
  const far = box({ ...avocado, words: [] });
  far.under = far.under.map((read) => [...read, ...lines(40, 500, ['Czystego alkoholu', '700 g'])]);
  assert.deepEqual(parse(far).dropped, ['no name read under the price']);
});

test('of two readings the one with the spaces and the marks is taken, and different sizes drop the box', () => {
  const twice = (a, b) => {
    const one = box({ ...avocado, words: a });
    return parse({ ...one, under: [one.under[0], box({ ...avocado, words: b }).under[0]] });
  };
  assert.equal(twice(['Awokadohass', '700 g'], ['Awokado hass', '700 g']).offers[0].name, 'Awokado hass 700 g');
  assert.equal(twice(['Losos wedzony', '700 g'], ['Łosoś wędzony', '700 g']).offers[0].name, 'Łosoś wędzony 700 g');
  assert.equal(twice(['Zeberka', '700 g'], ['Zeberka', '700 g']).offers[0].name, 'Żeberka 700 g');
  assert.deepEqual(twice(['Awokado', '700 g'], ['Awokado', '100 g']).dropped, ['two readings of a number differ']);
});

test('alcohol is left out: by its name, and all that stands under the warning', () => {
  assert.deepEqual(parse(box({ ...avocado, words: ['Piwo jasne', '500 ml'] })).dropped, ['alcohol']);
  const warning = [word('ALKOHOLU', 300, 600)];
  const { offers, dropped } = parse([box({ ...avocado, y: 300 }), box({ ...avocado, y: 800 })], warning);
  assert.deepEqual([offers.length, dropped], [1, ['alcohol']]);
});

test('a name that breaks off, and two prices under one name, are not published', () => {
  assert.deepEqual(parse(box({ ...avocado, words: ['Praliny, lub', '700 g'] })).dropped, ['the name is not whole']);
  assert.deepEqual(parse(box({ ...avocado, words: ['Lampki', 'dł.: 5 m - 44,99 zł'] })).dropped, ['several prices under one name']);
});

/* ---------- days ---------- */

test('a weekday heading narrows the days', () => {
  for (const date of ['7-9.12', '7-912']) {
    const [o] = parse(box(avocado), [word('PONIEDZIAŁEK-', 50, 100), word('-ŚRODA', 50, 136), word(date, 290, 96, 40)]).offers;
    assert.deepEqual([o.from, o.to], ['2026-12-07', '2026-12-09'], date);
  }
});

test('nothing is taken from under a heading whose days cannot be read or do not fit its weekdays', () => {
  const heading = (first, second, date) => [word(first, 50, 100), word(second, 50, 136), ...(date ? [word(date, 290, 96, 40)] : [])];
  // 7 December 2026 is a Monday; the 14th is past the leaflet.
  for (const words of [heading('PONIEDZIAŁEK-', '-ŚRODA', ''), heading('PIĄTEK-', '-NIEDZIELA', '7-9.12'), heading('PONIEDZIAŁEK-', '-ŚRODA', '14-16.12')]) {
    assert.equal(readSections(words, LEAFLET)[0].days, null);
    assert.deepEqual(parse(box(avocado), words).dropped, ['under a heading whose days were not read']);
  }
});

test('"dostępny od" moves the first day of what stands under it, and of nothing beside it', () => {
  const heading = (...texts) => texts.map((text, i) => word(text, 60 + i * 130, 210));
  const boxes = [box({ ...avocado, x: 40 }), box({ ...avocado, x: 640, words: ['Mango', '700 g'] })];
  const { offers } = parse(boxes, heading('DOSTĘPNY', 'OD', '5', 'GRUDNIA'));
  assert.deepEqual(offers.map((o) => [o.name, o.from]), [['Awokado 700 g', '2026-12-05'], ['Mango 700 g', '2026-12-03']]);
  const unread = heading('DOSTĘPNY', 'OD', 'S', 'GRUDNIA');
  assert.equal(readLaterStarts(unread, LEAFLET)[0].from, '');
  assert.deepEqual(parse(boxes, unread).offers.map((o) => o.name), ['Mango 700 g'], 'a day that was not read hides the offer');
});

/* ---------- details ---------- */

test('detail lines: the set, the price of one, the unit prices, the grams and litres OCR reads as digits', () => {
  const info = readDetails('4009 (4,25 zł/100 9) cena za 2 opak. - 7,48 zł (6,23 zł/kg) cena przy zakupie 1 opak. - 4,98 zł (8,30 zł/kg)');
  assert.deepEqual(info.deal, { n: 2, each: 3.74 });
  assert.equal(info.single, 4.98);
  assert.deepEqual(info.units.map((u) => u.value), [4.25, 6.23], 'the unit price of one pack is not the deal’s');
  assert.equal(readDetails('4509, 2 rodzaje').packs[0].qty, 450);
  assert.deepEqual(readDetails('wybrane rodzaje, 11 cena za 2 szt. - 7,16 zł').packs, [{ qty: 1000, unit: 'ml' }]);
});

/* ---------- the site ---------- */

const STORE = 'https://aristorsmi001.blob.core.windows.net/cms-content/pl/2026/12';
const card = ({ id = 'swieta-0312', cover = `${STORE}/GAZ-INTERNET-SWIETA_INT-1796000000-0001-354x540.jpg`, title = 'Święta &amp; Nowy Rok', from = '03.12.2026', to = '09.12.2026' } = {}) =>
  `<a class="card" href="/pl/gazetka/${id}" title="x"><picture><source data-srcset="${cover}"><img alt=""></picture><span class="coming-soon-flag"> Wkrótce </span><p class="s1-subtitle light">${title}</p><span> ${from} </span><span class="mx-1">-</span><span> ${to} </span></a>`;

test('the list of leaflets: names, days, and where the pages are', () => {
  const [one] = listAuchanLeaflets(`<main>${card()}</main>`);
  assert.deepEqual([one.id, one.name, one.url, one.from, one.to], ['swieta-0312', 'Święta & Nowy Rok', 'https://www.auchan.pl/pl/gazetka/swieta-0312', '2026-12-03', '2026-12-09']);
  assert.equal(one.pageUrl(12), `${STORE}/GAZ-INTERNET-SWIETA_INT-1796000000-0012.jpg`);
});

test('a cover put up anew, with a time in its address, leads to the same pages', () => {
  const [one] = listAuchanLeaflets(card({ cover: `${STORE}/2629_INT-1798712880-0001-354x540.1798713031.jpg` }));
  assert.equal(one.pageUrl(1), `${STORE}/2629_INT-1798712880-0001.jpg`);
  assert.equal(one.pageUrl(12), `${STORE}/2629_INT-1798712880-0012.jpg`);
});

test('a card that cannot be read is told of, and a page without any is a failure', () => {
  const logs = [];
  const html = card() + card({ id: 'bez-okladki', cover: 'https://www.auchan.pl/x.svg' }) + card({ id: 'bez-dat', to: 'wkrótce' });
  assert.deepEqual(listAuchanLeaflets(html, (m) => logs.push(m)).map((l) => l.id), ['swieta-0312']);
  assert.deepEqual(logs, ['Auchan bez-okladki: its cover could not be read off the list', 'Auchan bez-dat: its days could not be read off the list']);
  assert.throws(() => listAuchanLeaflets('<main>Sprawdzamy, czy jesteś człowiekiem</main>'), /shows none/);
  assert.throws(() => listAuchanLeaflets(card({ to: '' })), /could be read/);
});

test('a list longer than its first page is told of', () => {
  const logs = [];
  listAuchanLeaflets(`${card()}<p>1-10 z 14</p>`, (m) => logs.push(m));
  assert.match(logs[0], /10 of its 14/);
});

/** The site with one leaflet of `pages`: page number → what the reader gives of it. */
function site({ html = card(), pages = { 1: [], 2: [box(avocado)] } } = {}) {
  const asked = [];
  const read = [];
  const logs = [];
  return {
    asked, read, logs,
    openPage: async (url) => { asked.push(url); return typeof html === 'function' ? html() : html; },
    fetchImpl: async (url) => {
      asked.push(url);
      const no = Number(/-(\d{4})\.jpg$/.exec(url)[1]);
      return pages[no] ? { ok: true, status: 200, arrayBuffer: async () => Buffer.from(String(no)) } : { ok: false, status: 404 };
    },
    readPage: async (jpeg) => {
      read.push(Number(jpeg.toString()));
      const boxes = pages[jpeg.toString()];
      if (boxes instanceof Error) throw boxes;
      return { ...PAGE, words: [], boxes, signs: [{ x: 700, y: 900, w: 90, h: 40 }] };
    },
    log: (message) => logs.push(message),
  };
}
const during = new Date('2026-12-05T10:00:00Z');

test('the offers of a current leaflet, each with its page and its place there', async () => {
  const s = site();
  const offers = await readAuchanOffers({ now: during, ...s });
  assert.equal(offers.length, 1);
  const [{ leaflet, picture }] = offers;
  assert.deepEqual([leaflet.page, leaflet.url], [2, 'https://www.auchan.pl/pl/gazetka/swieta-0312']);
  assert.equal(picture.url, `${STORE}/GAZ-INTERNET-SWIETA_INT-1796000000-0002.jpg`);
  assert.deepEqual(picture.area.others, [{ x: 40, y: 300, w: 160, h: 120 }, { x: 700, y: 900, w: 90, h: 40 }]);
  assert.equal(s.asked[0], AUCHAN_LEAFLETS_URL);
  assert.equal(s.asked.length, 4, 'the list, two pages, and the one after the last');
});

test('a page read once is not read again while its leaflet runs', async () => {
  const cache = {};
  const first = await readAuchanOffers({ now: during, cache, ...site() });
  const again = site();
  assert.deepEqual(await readAuchanOffers({ now: during, cache: JSON.parse(JSON.stringify(cache)), ...again }), first);
  assert.deepEqual(again.read, []);
});

test('an ended leaflet gives nothing; its last day still counts, in Warsaw', async () => {
  assert.equal((await readAuchanOffers({ now: new Date('2026-12-09T22:30:00Z'), ...site() })).length, 1);
  const s = site();
  assert.deepEqual(await readAuchanOffers({ now: new Date('2026-12-09T23:30:00Z'), ...s }), []);
  assert.deepEqual(s.asked, [AUCHAN_LEAFLETS_URL]);
  assert.deepEqual(s.logs, ['Auchan swieta-0312: ended 2026-12-09', 'Auchan: no current leaflet']);
});

test('the list is asked for again when the page came without it', async () => {
  let n = 0;
  const s = site({ html: () => ((n += 1) < 3 ? '<main></main>' : card()) });
  assert.equal((await readAuchanOffers({ now: during, ...s })).length, 1);
  assert.equal(n, 3);
  await assert.rejects(readAuchanOffers({ now: during, ...site({ html: '<main></main>' }) }), /shows none/);
});

test('a leaflet that is there and cannot be read is a failure, never "no leaflet"', async () => {
  await assert.rejects(readAuchanOffers({ now: during, ...site({ pages: {} }) }), /pages are not where its cover is/);
  await assert.rejects(readAuchanOffers({ now: during, ...site({ pages: { 1: [] } }) }), /no offer could be read/);
  await assert.rejects(readAuchanOffers({ now: during, ...site({ pages: { 1: [], 2: new Error('a broken picture'), 3: [], 4: [], 5: [] } }) }), /a broken picture/);
});

test('one offer with two prices in a week is left out', async () => {
  const s = site({ pages: { 1: [box(avocado), box({ ...avocado, x: 400, words: ['Mango', '700 g'] })], 2: [box({ ...avocado, price: '969', percent: '25', words: ['Awokado', '700 g'] })] } });
  assert.deepEqual((await readAuchanOffers({ now: during, ...s })).map((o) => o.name), ['Mango 700 g']);
  assert.ok(s.logs.some((l) => /two prices in one week/.test(l)));
});

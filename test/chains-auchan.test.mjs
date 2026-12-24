import test from 'node:test';
import assert from 'node:assert/strict';
import {
  AUCHAN_LEAFLETS_URL,
  parseAuchanOffersPage,
  pdfPageImages,
  readAuchanOffers,
  readDetails,
  readLeafletDays,
  tesseractTsv,
} from '../lib/chains/auchan.js';

// Tesseract's TSV typed by hand: a few words of a price box where a leaflet would have them.

/** A line of words starting at x,y. */
const line = (x, y, text, h = 13) => ({ x, y, h, words: String(text).split(' ') });

function tsv(lines) {
  const rows = ['1\t1\t0\t0\t0\t0\t0\t0\t910\t1390\t-1\t'];
  lines.forEach((l, i) => {
    let { x } = l;
    l.words.forEach((word, k) => {
      const w = Math.round(word.length * l.h * 0.55);
      rows.push([5, 1, i + 1, 1, 1, k + 1, x, l.y, w, l.h, 95, word].join('\t'));
      x += w + 5;
    });
  });
  return rows.join('\n');
}

/**
 * One box with its small print: banner, price before, big price, name and detail lines. `dy` moves it
 * down the page.
 */
function box({ banner = [], before, zl, gr, footnote = 'first', name, details = [], dy = 0 }) {
  const lines = banner.map((text, i) =>
    /^\d/.test(text) ? line(40, 262 + dy + i * 20, text, 34) : line(40, 298 + dy + (i % 2) * 14, text, 11)
  );
  if (before) lines.push(line(132, 326 + dy, `${before}*`, 12));
  if (zl) lines.push(line(48, 342 + dy, zl, 46));
  if (gr) lines.push(line(zl && zl.length > 1 ? 104 : 82, 342 + dy, gr, 24));
  if (footnote === 'first') {
    lines.push(line(40, 392 + dy, '* Cena sprzed pierwszego'), line(40, 406 + dy, 'zastosowania obniżki.'));
  } else {
    lines.push(line(40, 392 + dy, '* Najniższa cena'), line(40, 406 + dy, 'z 30 dni przed obniżką.'));
  }
  lines.push(line(40, 423 + dy, name, 14));
  details.forEach((text, i) => lines.push(line(40, 439 + dy + i * 16, text)));
  return lines;
}

/** A SUPERCENA box: the label, the price in its own white box, the name under it. */
const superBox = ({ zl, gr, name, details = [] }) => [
  line(45, 300, 'SUPERCENA', 20),
  line(48, 332, zl, 40),
  line(104, 332, gr, 24),
  line(40, 392, name, 14),
  ...details.map((text, i) => line(40, 408 + i * 16, text)),
];

const LEAFLET = {
  id: '2617',
  name: 'Gazetka Auchan 2617',
  url: AUCHAN_LEAFLETS_URL,
  page: 4,
  from: '2026-12-03',
  to: '2026-12-09',
};

function parse(lines) {
  const dropped = [];
  const offers = parseAuchanOffersPage(typeof lines === 'string' ? lines : tsv(lines), LEAFLET, (why) => dropped.push(why));
  return { offers, dropped };
}

const avocado = {
  banner: ['24% TANIEJ'],
  before: '12,99',
  zl: '9',
  gr: '79',
  name: 'Awokado',
  details: ['700 g, w siatce', '(13,99 zł/kg)'],
};

test('a price the percentage and the unit price bear out becomes an offer', () => {
  const { offers, dropped } = parse(box(avocado));
  assert.deepEqual(dropped, []);
  assert.equal(offers.length, 1);
  const [o] = offers;
  assert.equal(o.name, 'Awokado 700 g');
  assert.deepEqual(o.pack, { qty: 700, unit: 'g' });
  assert.equal(o.price, 9.79);
  assert.equal(o.singlePrice, 12.99);
  assert.equal(o.percent, 24);
  assert.equal(o.lowest30, 0);
  assert.deepEqual(o.condition, { type: 'none' });
  assert.equal(o.loyalty, '');
  assert.equal(o.source, 'ocr');
  assert.equal(o.picture, null);
  assert.equal(o.from, '2026-12-03');
  assert.equal(o.to, '2026-12-09');
  assert.deepEqual(o.leaflet, { id: '2617', name: 'Gazetka Auchan 2617', url: AUCHAN_LEAFLETS_URL, page: 4 });
});

test('"najniższa cena z 30 dni" fills lowest30', () => {
  const [o] = parse(box({ ...avocado, footnote: 'lowest' })).offers;
  assert.equal(o.lowest30, 12.99);
});

test('big digits that the percentage and the unit price contradict are dropped', () => {
  const { offers, dropped } = parse(box({ ...avocado, zl: '8' }));
  assert.equal(offers.length, 0);
  assert.deepEqual(dropped, ['the numbers do not bear each other out']);
});

test('only the printed total of a set outweighs a big digit read otherwise', () => {
  const [o] = parse(box({ ...surimi, gr: '09' })).offers;
  assert.equal(o.price, 2);
});

test('a unit price that does not fit the price is enough to drop it', () => {
  const { offers } = parse(box({ ...avocado, details: ['700 g, w siatce', '(15,99 zł/kg)'] }));
  assert.equal(offers.length, 0);
});

test('a price with nothing to bear it out is dropped', () => {
  const { offers, dropped } = parse(superBox({ zl: '58', gr: '99', name: 'Sople zewnętrzne', details: ['54 LED'] }));
  assert.equal(offers.length, 0);
  assert.equal(dropped.length, 1);
});

test('SUPERCENA: the big price and the unit price', () => {
  const [o] = parse(superBox({ zl: '19', gr: '99', name: 'Filety śledziowe', details: ['700 g (2,86 zł/100 g)'] })).offers;
  assert.equal(o.price, 19.99);
  assert.equal(o.singlePrice, 0, 'no price before is printed, and the unit price is not one');
  assert.equal(o.percent, 0);
  assert.deepEqual(o.pack, { qty: 700, unit: 'g' });
});

const surimi = {
  banner: ['11% TANIEJ', 'PRZY ZAKUPIE 2'],
  before: '2,27',
  zl: '2',
  gr: '00',
  name: 'Surimi paluszki',
  details: ['100 g', 'cena za 2 opak. - 4,00 zł (2,00 zł/100 g)', 'cena przy zakupie 1 opak. - 2,27 zł'],
};

test('a price for two packs', () => {
  const [o] = parse(box(surimi)).offers;
  assert.equal(o.price, 2);
  assert.equal(o.singlePrice, 2.27);
  assert.deepEqual(o.condition, { type: 'min_qty', qty: 2 });
  assert.equal(o.percent, 0, 'the percentage belongs to a plain cut only');
});

test('a percentage whose sign was lost is still told by the "TANIEJ" after it', () => {
  const [o] = parse(box({ ...surimi, banner: ['11 o TANIEJ', 'PRZY ZAKUPIE 2'], details: ['100 g', 'cena przy zakupie 1 opak. - 2,27 zł'] })).offers;
  assert.equal(o?.price, 2);
  assert.deepEqual(o.condition, { type: 'min_qty', qty: 2 });
});

test('the second one cheaper', () => {
  const [o] = parse(
    box({
      banner: ['60% TANIEJ!', 'DRUGI PRODUKT'],
      before: '4,48',
      zl: '3',
      gr: '13',
      name: 'Śmietana Piątnica',
      details: ['200 g', 'cena za 2 szt. - 6,26 zł (15,65 zł/kg)', 'cena przy zakupie 1 szt. - 4,47 zł'],
    })
  ).offers;
  assert.equal(o.price, 3.13);
  assert.equal(o.singlePrice, 4.47);
  assert.deepEqual(o.condition, { type: 'second_percent', percent: 60 });
});

test('two and one free', () => {
  const [o] = parse(
    box({
      banner: ['2+1', 'GRATIS'],
      zl: '2',
      gr: '32',
      name: 'Baton czekoladowy',
      details: ['45 g', 'cena za 3 szt. - 6,96 zł', 'cena przy zakupie 1 szt. - 3,48 zł'],
    })
  ).offers;
  assert.equal(o.price, 2.32);
  assert.equal(o.singlePrice, 3.48);
  assert.deepEqual(o.condition, { type: 'x_plus_y', qty: 3, free: 1 });
});

test('a condition that was not read whole drops the offer', () => {
  // "przy zakupie 1 …" says there is a deal, and nothing says which.
  const { offers, dropped } = parse(
    box({ ...surimi, banner: ['11% TANIEJ'], details: ['100 g (2,00 zł/100 g)', 'cena przy zakupie 1 opak. - 2,27 zł'] })
  );
  assert.equal(offers.length, 0);
  assert.deepEqual(dropped, ['a condition that could not be read whole']);
});

test('Skarbonka: loyalty card, the till price, the price without the card', () => {
  const [o] = parse(
    box({
      banner: ['20% TANIEJ', 'Z KARTĄ SKARBONKA'],
      before: '9,99',
      zl: '7',
      gr: '99',
      name: 'Bio kapusta kiszona',
      details: ['450 g, 2 rodzaje', 'cena za 1 kg z kartą - 17,76 zł', 'cena bez karty - 9,99 zł'],
    })
  ).offers;
  assert.equal(o.loyalty, 'card');
  assert.equal(o.price, 7.99);
  assert.equal(o.singlePrice, 9.99);
});

test('a card deal whose starred price is above the price without the card', () => {
  const [o] = parse(
    box({
      banner: ['40% TANIEJ', 'Z KARTĄ SKARBONKA'],
      before: '99,98',
      zl: '59',
      gr: '98',
      footnote: 'lowest',
      name: 'Kapsułki do prania',
      details: ['50 szt.', 'cena bez karty - 89,99 zł'],
    })
  ).offers;
  assert.equal(o.price, 59.98);
  assert.equal(o.singlePrice, 89.99);
  assert.equal(o.lowest30, 99.98);
});

test('loose goods need the unit of the price read', () => {
  const apples = { banner: ['48% TANIEJ'], before: '5,75', zl: '2', gr: '95', name: 'Jabłka red prince', details: ['kraj pochodzenia: Polska'] };
  assert.equal(parse(box(apples)).offers.length, 0);
  const [o] = parse([...box(apples), line(100, 372, 'kg', 14)]).offers;
  assert.deepEqual(o.pack, { qty: 1000, unit: 'g' });
  assert.equal(o.price, 2.95);
});

test('alcohol is left out', () => {
  const { offers, dropped } = parse(box({ ...avocado, name: 'Piwo jasne' }));
  assert.equal(offers.length, 0);
  assert.deepEqual(dropped, ['alcohol']);
});

test('a name that breaks off is not published', () => {
  const { offers, dropped } = parse(box({ ...avocado, name: 'Praliny, lub' }));
  assert.equal(offers.length, 0);
  assert.deepEqual(dropped, ['the name is not whole']);
});

test('two readings of a page complete each other, and their disagreement drops the box', () => {
  const noPercent = tsv(box({ ...avocado, banner: [], details: ['700 g, w siatce'] }));
  const percentOnly = tsv(box({ ...avocado, zl: '', gr: '', details: ['700 g, w siatce'] }));
  assert.equal(parse(noPercent).offers.length, 0);
  assert.equal(parse(percentOnly).offers.length, 0);
  const both = parse(`${noPercent}\n${percentOnly}`);
  assert.equal(both.offers.length, 1);
  assert.equal(both.offers[0].price, 9.79);

  const otherBefore = tsv(box({ ...avocado, before: '13,99' }));
  assert.equal(parse(`${tsv(box(avocado))}\n${otherBefore}`).offers.length, 0);
});

/* ---------- weekday headings ---------- */

const heading = (first, second, date) => [
  line(50, 100, first, 22),
  ...(second ? [line(50, 136, second, 22)] : []),
  ...(date ? [line(290, 96, date, 40)] : []),
];

test('a weekday heading narrows the days', () => {
  for (const date of ['7-9.12', '7-912']) {
    const [o] = parse([...heading('PONIEDZIAŁEK-', '-ŚRODA', date), ...box(avocado)]).offers;
    assert.equal(o.from, '2026-12-07', date);
    assert.equal(o.to, '2026-12-09', date);
  }
  const [o] = parse([...heading('NIEDZIELA', 'HANDLOWA', '6.12'), ...box(avocado)]).offers;
  assert.deepEqual([o.from, o.to], ['2026-12-06', '2026-12-06']);
});

test('nothing is taken from under a heading whose days cannot be read or do not fit its weekdays', () => {
  for (const top of [
    heading('PONIEDZIAŁEK-', '-ŚRODA', ''),
    // 7 December 2026 is a Monday.
    heading('PIĄTEK-', '-NIEDZIELA', '7-9.12'),
    // Outside the leaflet's own days.
    heading('PONIEDZIAŁEK-', '-ŚRODA', '14-16.12'),
  ]) {
    const { offers, dropped } = parse([...top, ...box(avocado)]);
    assert.equal(offers.length, 0);
    assert.deepEqual(dropped, ['under a day heading whose days were not read']);
  }
});

/* ---------- details and dates ---------- */

test('detail lines: the set, the price of one, the unit prices, the grams OCR reads as 9', () => {
  const info = readDetails('4009 (4,25 zł/100 9) cena za 2 opak. - 7,48 zł (6,23 zł/kg) cena przy zakupie 1 opak. - 4,98 zł (8,30 zł/kg)');
  assert.deepEqual(info.set, { n: 2, total: 7.48 });
  assert.equal(info.one, 4.98);
  assert.deepEqual(info.units.map((u) => u.value), [4.25, 6.23], 'the unit price of one pack is not the deal’s');
  assert.equal(readDetails('4509, 2 rodzaje').packs[0].qty, 450);
});

test('the leaflet’s days as the cover and the back cover print them', () => {
  const week = { from: '2026-12-03', to: '2026-12-09' };
  assert.deepEqual(readLeafletDays(['Data obowiązywania: 3-9.12.2026 r.']), week);
  assert.deepEqual(
    readLeafletDays(['Oferta ważna od 3.12.2026 r. do wyczerpania zapasów, ale nie dłużej niż do9.12.2026 r.']),
    week
  );
  const folder = { year: 2026, month: 11 };
  assert.deepEqual(readLeafletDays(['od 27.11 do 9.12'], folder), { from: '2026-11-27', to: '2026-12-09' });
  assert.deepEqual(readLeafletDays(['Oferta od 3 do 9 grudnia'], folder), null, '"od 3" names no month');
  assert.deepEqual(readLeafletDays(['3-9 grudnia'], folder), week);
  assert.deepEqual(readLeafletDays(['od 28.12 do 6.01'], { year: 2026, month: 12 }), { from: '2026-12-28', to: '2027-01-06' });
});

test('no guessed days', () => {
  assert.equal(readLeafletDays(['do 9 grudnia'], { year: 2026, month: 12 }), null, 'the first day is not printed');
  assert.equal(readLeafletDays(['od 3.12 do 9.12']), null, 'no year printed and none known');
  assert.equal(
    readLeafletDays(['Oferta ważna 3-9.12.2026', 'Data obowiązywania: 10-16.12.2026']),
    null,
    'the two covers disagree'
  );
  assert.equal(readLeafletDays(['GODZ. 12:00, 05.11 i 9.12']), null);
});

/* ---------- the site ---------- */

/** A PDF of objects only: the pages' pictures stored in the reverse of their order. */
function fakePdf(pictures) {
  const count = pictures.length;
  const objects = [
    '1 0 obj <</Type/Catalog/Pages 2 0 R>> endobj',
    `2 0 obj <</Type/Pages/Count ${count}/Kids[${pictures.map((_, i) => `${10 + i} 0 R`).join(' ')}]>> endobj`,
    ...pictures.map((_, i) => `${10 + i} 0 obj <</Type/Page/Parent 2 0 R/Resources<</XObject<</Im0 ${30 + i} 0 R>>>>>> endobj`),
    ...pictures
      .map((p, i) => `${30 + i} 0 obj <</Subtype/Image/Filter/DCTDecode/Length ${Buffer.byteLength(p)}>>stream\n${p}\nendstream endobj`)
      .reverse(),
  ];
  return Buffer.from(`%PDF-1.6\n${objects.join('\n')}\n`);
}

test('pages come in the order of the page tree', () => {
  const images = pdfPageImages(fakePdf(['cover', 'inside', 'back']));
  assert.deepEqual(images.map((i) => [i.page, i.jpeg.toString()]), [[1, 'cover'], [2, 'inside'], [3, 'back']]);
});

const PDF_URL = 'https://aristorsmi001.blob.core.windows.net/cms-content/pl/2026/12/2617_INTERNET.pdf';
const COVER = tsv([line(33, 35, 'Data obowiązywania: 3-9.12.2026 r.', 23)]);
const PAGES = { cover: COVER, inside: tsv(box(avocado)), back: tsv([line(245, 1177, 'Regulamin')]) };

/** The storage with one leaflet (or none), and what was asked of it. */
function site({ live = true, pages = PAGES, uploaded = 'Fri, 27 Nov 2026 10:00:00 GMT' } = {}) {
  const read = [];
  const logs = [];
  const fetchImpl = async (url, options) => {
    const there = live && url === PDF_URL;
    if (options?.method === 'HEAD') {
      return { status: there ? 200 : 404, headers: { get: () => (there ? uploaded : null) } };
    }
    assert.ok(there, `asked for ${url}`);
    return { ok: true, status: 200, arrayBuffer: async () => fakePdf(Object.keys(pages)) };
  };
  const ocrTsv = async (jpeg) => {
    read.push(jpeg.toString());
    return pages[jpeg.toString()];
  };
  return { fetchImpl, ocrTsv, log: (message) => logs.push(message), read, logs };
}

test('the offers of a current leaflet', async () => {
  const s = site();
  const offers = await readAuchanOffers({ now: new Date('2026-12-05T10:00:00Z'), ...s });
  assert.equal(offers.length, 1);
  assert.equal(offers[0].price, 9.79);
  assert.equal(offers[0].leaflet.page, 2);
  assert.equal(offers[0].leaflet.url, 'https://www.auchan.pl/pl/gazetki');
  assert.deepEqual(s.read, ['cover', 'back', 'inside'], 'each page is read once, the covers first');
});

test('an ended leaflet gives nothing after its covers are read; its last day still counts, in Warsaw', async () => {
  const last = await readAuchanOffers({ now: new Date('2026-12-09T22:30:00Z'), ...site() });
  assert.equal(last.length, 1);
  const s = site();
  assert.deepEqual(await readAuchanOffers({ now: new Date('2026-12-09T23:30:00Z'), ...s }), []);
  assert.deepEqual(s.read, ['cover', 'back']);
  assert.ok(s.logs.includes('Auchan 2617: ended 2026-12-09'));
  assert.ok(s.logs.includes('Auchan: no current leaflet'));
});

test('an ended leaflet is not downloaded a second time, one put up anew under its number is', async () => {
  const now = new Date('2026-12-20T10:00:00Z');
  const ended = {};
  await readAuchanOffers({ now, ended, ...site() });
  const again = site();
  assert.deepEqual(await readAuchanOffers({ now, ended, ...again }), []);
  assert.deepEqual(again.read, []);
  const anew = site({ uploaded: 'Sat, 19 Dec 2026 10:00:00 GMT' });
  await readAuchanOffers({ now, ended, ...anew });
  assert.deepEqual(anew.read, ['cover', 'back']);
});

test('a leaflet whose days are not read gives nothing', async () => {
  const s = site({ pages: { ...PAGES, cover: tsv([line(33, 35, 'do 9 grudnia', 23)]) } });
  assert.deepEqual(await readAuchanOffers({ now: new Date('2026-12-05T10:00:00Z'), ...s }), []);
  assert.deepEqual(s.read, ['cover', 'back']);
});

test('no leaflet, or only a stale upload, is an empty list and a log line', async () => {
  const none = site({ live: false });
  assert.deepEqual(await readAuchanOffers({ now: new Date('2026-12-24T10:00:00Z'), ...none }), []);
  assert.deepEqual(none.logs, ['Auchan: no current leaflet']);

  const stale = site({ uploaded: 'Mon, 05 Oct 2026 10:00:00 GMT' });
  assert.deepEqual(await readAuchanOffers({ now: new Date('2026-12-24T10:00:00Z'), ...stale }), []);
  assert.deepEqual(stale.read, []);
});

test('a storage that cannot be read throws', async () => {
  const now = new Date('2026-12-05T10:00:00Z');
  const quiet = { now, log: () => {}, ocrTsv: async () => '' };
  let asked = 0;
  const offline = async () => {
    asked += 1;
    throw new Error('fetch failed');
  };
  await assert.rejects(readAuchanOffers({ ...quiet, fetchImpl: offline }), /could not be read \(fetch failed\)/);
  assert.equal(asked, 3, 'it is not asked for every candidate');
  const erring = async () => ({ status: 503, headers: { get: () => null } });
  await assert.rejects(readAuchanOffers({ ...quiet, fetchImpl: erring }), /HTTP 503/);
});

test('a current leaflet with no offer read is a failure, not an empty week', async () => {
  const s = site({ pages: { ...PAGES, inside: tsv([line(40, 40, 'Świąteczne gotowanie?')]) } });
  await assert.rejects(readAuchanOffers({ now: new Date('2026-12-05T10:00:00Z'), ...s }), /no offer could be read/);
});

test('tesseract is run without a shell, twice, on the picture from stdin', async () => {
  const calls = [];
  const run = (command, args, options, done) => {
    const call = { command, args };
    calls.push(call);
    return {
      stdin: {
        on() {},
        end(bytes) {
          call.input = bytes.toString();
          done(null, `pass ${calls.length}`);
        },
      },
    };
  };
  assert.equal(await tesseractTsv(Buffer.from('jpeg'), { run }), 'pass 1\npass 2');
  assert.deepEqual(calls[0], { command: 'tesseract', args: ['stdin', 'stdout', '-l', 'pol+eng', '--psm', '11', 'tsv'], input: 'jpeg' });
  assert.deepEqual(calls[1].args, ['stdin', 'stdout', '-l', 'pol+eng', '--psm', '11', '-c', 'thresholding_method=1', 'tsv']);
});

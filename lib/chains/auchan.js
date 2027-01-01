/**
 * The offers of Auchan's leaflets, put together from the list on its site and from what
 * tools/promos/auchan-page.mjs reads off the page pictures. No picture is looked at here.
 *
 *     48% TANIEJ                     the banner: percentage and condition
 *     [2 95 kg   5,75*]              the price box: the big price and, starred, the price before
 *     * Cena sprzed pierwszego …     small print: what the star means
 *     Jabłka red prince …            the name, the size, the price per kilo, "cena za 2 szt. – …"
 *
 * On a deal the big price is that of one pack without it ("cena za 1 szt. poza promocją"), and what one
 * costs with it stands under the name; in some leaflets it is the other way round.
 *
 * A wrong price is worse than a gap. The digits have to be read alike by two readers, and nothing else on
 * the box may speak against them: the percentage against the price before, the price per kilo against the
 * size, the price in the deal against the deal. The rest is left out and counted in `log`.
 *
 * Dates are those of the list. On a page split by weekday headings ("PONIEDZIAŁEK-ŚRODA 7-9.12"), or with
 * goods "DOSTĘPNE OD 29 GRUDNIA", they are those of the heading; where it cannot be read, nothing under it
 * is kept.
 */
import { createHash } from 'node:crypto';

import { warsawToday } from '../promo-mechanics.js';
import { fetchBytes } from './http.js';
import { agreesWithUnitPrice, cleanOffer, packsFromText, round2 } from './offer.js';

export const AUCHAN_LEAFLETS_URL = 'https://www.auchan.pl/pl/gazetki';
/** Raised when the reader gets better, so that pages read by an older one are read again. */
const READER_VERSION = 1;
/** No leaflet is longer; a server that answered every page number would be asked for ever. */
const MOST_PAGES = 120;
/** How wide the pages are taken to be: every measure below is for this width. */
const PAGE_WIDTH = 910;
/** The page of leaflets is put together by its scripts, which now and then fail. */
const LIST_ATTEMPTS = 3;
/** A digit read with less confidence than this proves nothing. */
const DIGIT_CONF = 80;

/* ---------- the list of leaflets ---------- */

const decoded = (text) => text.replace(/&quot;/g, '"').replace(/&#0?39;/g, "'").replace(/&nbsp;/g, ' ').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&amp;/g, '&');
/** "…-0001-354x540.jpg"; a cover put up anew has the time of it as well, "…-0001-354x540.1798713031.jpg". */
const COVER_RX = /https:\/\/[^"'\s]+\/cms-content\/pl\/[^"'\s]+?-0001(?:-\d+x\d+)?(?:\.\d+)?\.jpe?g/i;

/**
 * The leaflets on the list page, as a browser shows it: `{ id, name, url, from, to, pageUrl(no) }`.
 * `log` is told of one that cannot be read. Throws when the page shows none at all: it never does.
 */
export function listAuchanLeaflets(html, log = () => {}) {
  const cards = [...String(html).matchAll(/<a\b[^>]*\bhref="(\/pl\/gazetka\/([\w-]+))"[^>]*>(.*?)<\/a>/gs)];
  if (!cards.length) throw new Error('Auchan: the page of leaflets shows none');
  const found = new Map();
  for (const [, path, id, card] of cards) {
    const cover = COVER_RX.exec(card)?.[0];
    const words = decoded(card.replace(/<[^>]*>/g, ' ')).replace(/\s+/g, ' ').trim();
    const days = [...words.matchAll(/(\d{2})\.(\d{2})\.(20\d\d)/g)].map((m) => isoDay(m[3], m[2], m[1]));
    if (!cover || days.length !== 2 || !days[0] || !days[1] || days[1] < days[0]) {
      log(`Auchan ${id}: ${cover ? 'its days' : 'its cover'} could not be read off the list`);
      continue;
    }
    const title = decoded((/<p\b[^>]*>(.*?)<\/p>/s.exec(card)?.[1] ?? '').replace(/<[^>]*>/g, ' ')).replace(/\s+/g, ' ').trim();
    found.set(id, {
      id,
      name: title || `Gazetka Auchan ${id}`,
      url: new URL(path, AUCHAN_LEAFLETS_URL).href,
      from: days[0],
      to: days[1],
      pageUrl: (no) => cover.replace(/-0001(?:-\d+x\d+)?(?:\.\d+)?(\.jpe?g)$/i, `-${String(no).padStart(4, '0')}$1`),
    });
  }
  if (!found.size) throw new Error('Auchan: no leaflet on the page could be read');
  const count = /(?<!\d)\d+-(\d+) z (\d+)(?!\d)/.exec(decoded(String(html).replace(/<script\b.*?<\/script>/gs, ' ').replace(/<[^>]*>/g, ' ')).replace(/\s+/g, ' '));
  if (count && Number(count[2]) > Number(count[1])) log(`Auchan: the list goes on, ${count[1]} of its ${count[2]} leaflets are on the first page`);
  return [...found.values()];
}

/* ---------- dates ---------- */

const MONTHS = ['stycz', 'lut', 'mar', 'kwie', 'maj', 'czerw', 'lip', 'sierp', 'wrze', 'paźdz', 'listop', 'grud'];
const monthOf = (word) => MONTHS.findIndex((stem) => word.toLowerCase().startsWith(stem)) + 1;

/** `YYYY-MM-DD`, or '' when there is no such day. */
function isoDay(year, month, day) {
  const iso = `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
  const at = new Date(`${iso}T00:00:00Z`);
  return !Number.isNaN(at.getTime()) && at.toISOString().startsWith(iso) ? iso : '';
}

/** The day `day.month` within the leaflet, or ''. */
const dayWithin = (leaflet, month, day) => [leaflet.from.slice(0, 4), leaflet.to.slice(0, 4)].map((year) => isoDay(year, month, day)).find((iso) => iso && iso >= leaflet.from && iso <= leaflet.to) ?? '';

const WEEKDAYS = [/^niedziel/i, /^poniedzia/i, /^wtor/i, /^[śs]rod/i, /^czwart/i, /^pi[ąa]t/i, /^sobot/i];
const weekdayOf = (word) => WEEKDAYS.findIndex((rx) => rx.test(word.replace(/^[^\p{L}]+/u, '')));

/** The weekdays a heading's text names, first and last. */
function namedWeekdays(words) {
  const named = words.flatMap((w) => w.text.split(/[-–]/)).map(weekdayOf).filter((d) => d >= 0);
  return named.length ? { first: named[0], last: named.at(-1), count: named.length } : null;
}

/**
 * The weekday headings of a page, each with the days it prints ("7-9.12", "6.12", the dot sometimes
 * lost), or with null when they cannot be read or do not fall on the weekdays named.
 */
export function readSections(words, leaflet) {
  const headings = words.filter((w) => w.h >= 17 && /\p{Lu}{4}/u.test(w.text) && weekdayOf(w.text) >= 0);
  const groups = [];
  for (const word of headings.sort((a, b) => a.y - b.y)) {
    const group = groups.at(-1);
    if (group && word.y - group.at(-1).y < 60) group.push(word);
    else groups.push([word]);
  }
  return groups.map((group) => {
    const top = Math.min(...group.map((w) => w.y));
    const bottom = Math.max(...group.map((w) => w.y + w.h));
    const near = words.filter((w) => w.h >= 17 && w.y + w.h > top - 60 && w.y < bottom + 40);
    const found = [];
    for (const word of near) {
      const m = /^\W*(?:(\d{1,2})\s*[-–]\s*)?(\d{1,2})[.,]?(\d{2})\W*$/.exec(word.text);
      if (!m) continue;
      const to = dayWithin(leaflet, Number(m[3]), Number(m[2]));
      const from = m[1] ? dayWithin(leaflet, Number(m[3]), Number(m[1])) : to;
      if (from && to && from <= to) found.push({ from, to });
    }
    let days = found.length === 1 ? found[0] : null;
    const names = namedWeekdays(group);
    if (days && names) {
      const first = new Date(`${days.from}T00:00:00Z`).getUTCDay();
      const last = new Date(`${days.to}T00:00:00Z`).getUTCDay();
      // A range needs both its names, or one that fits its end; a single day its one.
      const fits = names.count > 1 ? names.first === first && names.last === last : names.first === first || names.first === last;
      if (!fits) days = null;
    }
    return { top, days };
  });
}

/**
 * The headings "DOSTĘPNY OD 29 GRUDNIA": where each stands and the first day of what is under it, '' when
 * that could not be read.
 */
export function readLaterStarts(words, leaflet) {
  const isInLine = (a, b) => Math.abs(a.y + a.h / 2 - b.y - b.h / 2) < Math.max(a.h, b.h) * 0.6;
  return words.filter((w) => /^\P{L}*DOST[ĘE]PN/u.test(w.text) && w.h >= 14).map((word) => {
    const line = words.filter((w) => w !== word && w.x > word.x && w.x < word.x + 420 && isInLine(w, word)).sort((a, b) => a.x - b.x);
    const text = line.map((w) => w.text).join(' ');
    const m = /^OD\s+(\d{1,2})(?:[.,](\d{2})(?!\d)|\s+(\p{L}{3,}))/iu.exec(text);
    const month = m ? (m[2] ? Number(m[2]) : monthOf(m[3])) : 0;
    return { left: word.x, right: Math.max(word.x + word.w, ...line.map((w) => w.x + w.w)), top: word.y, from: month ? dayWithin(leaflet, month, Number(m[1])) : '' };
  });
}

/* ---------- the words under a price ---------- */

const SMALL_PRINT_RX = /cen[ao]\s+sprzed|sprzed\s+pierwsz|najni[żz]sz|zastosowania|obni[żz]k|30\s*dni/i;
const SIZE_START_RX = /^\W*[\dOl][\d,.\s–-]*(?:x\s*[\d,.]+\s*)?(?:g|9|kg|dag|ml|l|szt|opak|rolek|rolki|cm|m|rodzaj\p{L}*)(?![\p{L}])/iu;
const DETAIL_RX = /^\W*(?:\([\d,.\s–-]*(?:z[łl]|\d)|(?:cena|kraj|luzem|w siatce|r[óo][żz]ne|wybrane|gotowe|od danej|w zale[żz]no[śs]ci|limit|produkt dost\p{L}*|rozm|wym|d[łl]|wys|śr|dzia[łl]|stoisko|w butelce|w puszce)(?![\p{L}]))/iu;
const ALCOHOL_RX = /(?<!\p{L})(?:piwo|piwa|piw|wino|wina|win|wódka|whisky|whiskey|likier|szampan|prosecco|nalewka|rum|gin|cydr|brandy|koniak|aperitif|vodka)(?!\p{L})|(?<!\p{L})alk\./iu;
const ALCOHOL_LAW_RX = /ALKOHOLU|ETYLOWEGO|PRZEST[ĘE]PSTWEM/;
const LOOSE_RX = /luzem|w opakowaniu 1 kg/i;

const num = (text) => Number(String(text).replace(',', '.'));
const right = (b) => b.x + b.w;
const bottom = (b) => b.y + b.h;

/** A line without what the OCR made of pictures and ornaments at its end. */
function tidied(piece) {
  const words = [...piece.words];
  while (words.length && (words.at(-1).conf < 45 || !/[\p{L}\d]/u.test(words.at(-1).text) || /^\P{L}*\p{L}\P{L}*$/u.test(words.at(-1).text)) && !/^\P{L}*[lg]\P{L}*$/u.test(words.at(-1).text)) words.pop();
  while (words.length && !/[\p{L}\d(]/u.test(words[0].text)) words.shift();
  return { ...piece, words, text: words.map((w) => w.text).join(' ') };
}

/**
 * The lines that start at `left`, give or take `slack`, one under another, from the first that names
 * something. It stands not far below `from`, and close below the small print where there is any.
 */
function columnAt(pieces, left, from, slack = 14) {
  const lines = [];
  let start = from;
  let near = 70;
  for (const piece of pieces) {
    if (Math.abs(piece.left - left) > slack || piece.right - piece.left < 8) continue;
    if (!lines.length) {
      if (piece.top - start > near) break;
      if (SMALL_PRINT_RX.test(piece.text)) {
        start = piece.bottom;
        near = 28;
        continue;
      }
      const line = tidied(piece);
      if (!/^\P{L}*\p{Lu}/u.test(line.text) || !/\p{L}{3}/u.test(line.text)) continue;
      const mean = line.words.reduce((sum, w) => sum + w.conf, 0) / line.words.length;
      if (mean >= 60) lines.push(line);
      continue;
    }
    if (piece.top - lines.at(-1).bottom > 13) break;
    if (piece.top > lines.at(-1).top + 6) lines.push(tidied(piece));
  }
  return lines.filter((l) => l.text);
}

/** The first lines of at least two that start at `left`: a word off a package stands alone. */
function columnBeside(pieces, left) {
  for (let from = 0; from < pieces.length;) {
    const lines = columnAt(pieces.slice(from), left, pieces[from].top, 5);
    if (lines.length > 1) return lines;
    from = lines.length ? pieces.findIndex((p) => p.top > lines[0].top) : from + 1;
    if (from < 0) break;
  }
  return [];
}

/** The left edge most of the pieces beside a box share. */
function edgeOf(pieces) {
  const sure = pieces.filter((p) => p.words.some((w) => w.conf >= 75 && /\p{L}{4}/u.test(w.text)));
  const counts = sure.map((p) => sure.filter((o) => Math.abs(o.left - p.left) <= 4).length);
  const best = Math.max(0, ...counts);
  return best >= 2 ? sure[counts.indexOf(best)].left : null;
}

/** Lines → the name as its words, and the rest as one text. */
function splitLines(lines) {
  const title = [];
  const details = [];
  for (const line of lines) {
    if (details.length || DETAIL_RX.test(line.text) || SIZE_START_RX.test(line.text) || title.length === 4) {
      details.push(line.text);
      continue;
    }
    // "Surimi paluszki o smaku / krabowym, 100 g": the name ends where the size or the origin begins.
    const cut = line.text.search(/,\s*(?=\d|luzem|Dział|Stoisko|kraj|r[óo][żz]ne|wybrane|w siatce)|(?<=\p{L})\s+(?=[\dO]+(?:[.,]\d+)?\s?(?:g|kg|ml|l|szt)(?![\p{L}]))|\s+(?=wybrane\s|r[óo][żz]ne\s)/iu);
    if (cut === -1) title.push(line);
    else {
      title.push({ ...line, text: line.text.slice(0, cut) });
      details.push(line.text.slice(cut).replace(/^[,\s]+/, ''));
    }
  }
  return { title, details: details.join(' ').replace(/\s+/g, ' ') };
}

function nameOf(title) {
  const words = title.flatMap((l) => l.words).filter((w) => /\p{L}{2}/u.test(w.text));
  const conf = words.reduce((sum, w) => sum + w.conf, 0) / (words.length || 1);
  const name = title
    .map((l) => l.text)
    .join(' ')
    .replace(/\(\d\)|[*"„”|_~=<>«»©®#$€¥{}[\]\\?]+/g, ' ')
    .replace(/\s+/g, ' ')
    .replace(/^[^\p{L}\d]+|[^\p{L}\d%)]+$/gu, '')
    // The bird beside Auchan's own goods reads as a "4" or a lone letter.
    .replace(/(?:\s+(?:4|\p{Ll}))+$/u, '')
    .trim();
  return conf >= 70 && /^\p{Lu}/u.test(name) && /\p{L}{3}/u.test(name) ? { name, conf } : { name: '', conf };
}

/* ---------- the numbers under a price ---------- */

const PER = { kg: [1000, 'g'], '100g': [100, 'g'], '100ml': [100, 'ml'], l: [1000, 'ml'], szt: [1, 'pcs'], rolk: [1, 'pcs'] };
const MONEY = '(\\d{1,3}[,.]\\d{2})';
const COUNTED = '(?:szt|opak|but|pusz|zest|sztuk)\\p{L}*\\.?';
/** "cena za 1 kg z kartą - 17,76 zł": the price per kilo once the card is shown. */
const CARD_UNIT_RX = new RegExp(`cena za (1\\s?kg|1\\s?l|100\\s?g|100\\s?ml|1\\s?szt\\.?) z kart[ąa]\\s*[-–—:]?\\s*${MONEY}`, 'i');
const UNIT_PRICE_RX = /(?<![\d,.])(\d{1,3}[,.]\d{2})(?:\s*-\s*(\d{1,3}[,.]\d{2}))?\s*z[łl]\s*\/\s*(100\s?g|100\s?ml|kg|l(?![\p{L}])|szt|rolk)/giu;
/** "cena za 1 opak. przy zakupie 3 opak. z kartą Skarbonka - 2,66 zł". */
const DEAL_ONE_RX = new RegExp(`cena za (?:1|l|I)\\s?${COUNTED} przy zakupie (\\d{1,2})\\s?${COUNTED}(?:\\s*z kart[ąa](?: Skarbonka)?)?\\s*[-–—:]*\\s*${MONEY}`, 'iu');
/** "cena za 2 opak. - 9,98 zł". */
const DEAL_ALL_RX = new RegExp(`cena za ([2-9]|1\\d|2[0-4])\\s?${COUNTED}\\s*[-–—:]*\\s*${MONEY}\\s*z[łl]`, 'iu');

/**
 * OCR takes the "g" of "400 g" for a 9, and "1 l" for 11 or 1I. Gram sizes end in 0 or 5, and a number
 * without a unit is no size, so nothing real is lost.
 */
const repairSizes = (text) =>
  String(text)
    .replace(/(?<![\d,.])(\d*[05])\s?9(?=\s*(?:[,;)(]|$|[-–]|cena\b|przy\b))/g, '$1 g')
    .replace(/(?<=(?:^|,)\s*)1\s?[1I|](?=\s*(?:$|\(|cena\b))/g, '1 l');

/** The dot over a capital Ż is lost more often than any other mark. */
const repairMarks = (text) => text.replace(/(?<!\p{L})Z(?=eberk|urek|urk|elk|elek|uraw|ółt|yto|ytni|ywiec)/gu, 'Ż');

function unitPrices(text) {
  const units = [...text.matchAll(UNIT_PRICE_RX)].flatMap((m) => {
    const [qty, unit] = PER[m[3].toLowerCase().replace(/\s/g, '')];
    return [m[1], m[2]].filter(Boolean).map((v) => ({ value: num(v), per: { qty, unit } }));
  });
  const card = CARD_UNIT_RX.exec(text);
  if (card) {
    const [qty, unit] = PER[card[1].toLowerCase().replace(/^1(?!0)|[\s.]/g, '')];
    units.push({ value: num(card[2]), per: { qty, unit } });
  }
  return units;
}

/** What the lines under the name state: the sizes, the price in the deal, without the card, per kilo. */
export function readDetails(details) {
  const text = repairSizes(details);
  const one = DEAL_ONE_RX.exec(text);
  const all = DEAL_ALL_RX.exec(text);
  const single = new RegExp(`przy zakupie 1 ${COUNTED}\\s*[-–—:]*\\s*${MONEY}`, 'iu').exec(text);
  const noCard = new RegExp(`cena bez karty\\s*[-–—:]*\\s*${MONEY}`, 'i').exec(text);
  // What follows "przy zakupie 1" or "bez karty" is about one pack without the deal.
  const split = text.search(/(?:cena )?przy zakupie 1 |cena (?:za \d+ \p{L}+\.? )?bez karty/iu);

  const sized = text
    .replace(/\([^)]*\)?/g, ' ')
    .replace(/(?:cena|limit)[^,]*?(?:z[łl]\b|kg\b|szt\.?|opak\.?|$)/gi, ' ')
    .replace(/w opakowaniu 1 kg.*$/i, ' ')
    .replace(/przy zakupie.*$/i, ' ')
    .replace(/[-–]\s*\d{1,3}[,.]\d{2}\s*z[łl]/gi, ' ');
  const range = /(\d+(?:[,.]\d+)?)\s*[-–]\s*(\d+(?:[,.]\d+)?)\s*(kg|g|ml|l|szt)(?![\p{L}])/iu.exec(sized);
  return {
    text,
    packs: range ? [1, 2].flatMap((i) => packsFromText(`${range[i]} ${range[3]}`)) : packsFromText(sized),
    range: Boolean(range),
    deal: one ? { n: Number(one[1]), each: num(one[2]) } : all ? { n: Number(all[1]), each: round2(num(all[2]) / Number(all[1])) } : null,
    single: single ? num(single[1]) : 0,
    noCard: noCard ? num(noCard[1]) : 0,
    units: unitPrices(split === -1 ? text : text.slice(0, split)),
    conditional: /przy zakupie|cena za (?:[2-9]|\d\d) (?!\p{L}*g)|gratis|drugi|trzeci/iu.test(text),
    card: /z kart[ąa]|bez karty|skarbonk/i.test(text),
    // "dł.: 5 m – 44,99 zł": another size with another price, under the same name.
    variants: /(?<!\p{L})(?:dł|poj|rozm|wym)\.?[^–-]{0,16}[-–]\s*\d{1,3}[,.]\d{2}\s*z[łl]/iu.test(text),
    ownDays: /(?<!\p{L})(?:od|do|tylko|w dniach)\s*\d{1,2}\.\d{2}/iu.test(text),
    limit: Number(/limit[^0-9]{0,30}(\d{1,2})\s*(?:szt|opak)/i.exec(text)?.[1] ?? 0),
  };
}

/* ---------- a price box ---------- */

/** Digits both readers saw alike, or ''. */
const sure = (digits) => (digits && digits.ocr && digits.ocr === digits.shape && digits.conf >= DIGIT_CONF ? digits.ocr : '');

/** What the box itself states: the price, the price before, the unit, the percentage, whether a deal is needed. */
function readBox(box) {
  const digits = sure(box.digits);
  const small = [...box.inBox.matchAll(/(?<![\d,.])(\d{1,3}[,.]\d{2})(?!\d)\s*([*'"’”°¥»]?)/g)].map((m) => num(m[1]));
  const unit = /(?<![\p{L}\d])(kg|100\s?[g9]|szt|opak|zestaw|kpl|para|p[ąa]czek|rolka)(?!\p{L})/iu.exec(box.unit) ?? /(?<![\p{L}\d])(kg|100\s?[g9]|szt|opak|zestaw|kpl|para|p[ąa]czek|rolka)(?!\p{L})/iu.exec(box.inBox.replace(/cena za.*?(?:szt|opak)\p{L}*\.?/iu, ' '));
  const banner = box.banner.toUpperCase();
  const printed = /(\d{1,2})\s?%/.exec(banner);
  return {
    price: digits.length >= 3 ? Number(digits) / 100 : 0,
    before: small.length === 1 ? small[0] : 0,
    unit: unit ? unit[1].toLowerCase().replace(/\s/g, '').replace('1009', '100g') : '',
    percent: Number(sure(box.percent)) || 0,
    // A percentage of which only the OCR of the whole banner says something is no proof of anything.
    hasPercent: Boolean(box.percent || printed),
    isOutside: /poza\s+promocj/i.test(box.inBox),
    banner,
    isCard: box.colour === 'blue' || box.colours.includes('pink') || /SKARB|KART[ĄA]/.test(banner),
    toAccount: /KONTO/.test(banner),
  };
}

/** Whether `percent` is what Auchan prints for this cut: the whole percent, rounded down or nearly. */
const percentFits = (price, before, percent) => {
  const cut = (1 - price / before) * 100;
  return cut >= percent - 0.05 && cut < percent + 1;
};
const isClose = (a, b, by = 0.0101) => Math.abs(a - b) <= by;

/**
 * The deal of a box, `{ condition, price, single }`: the condition its banner prints, the price of one pack
 * under it and without it. `{ type: 'none' }` where there is no condition; `{ why }` when it cannot be read
 * whole or the price in it does not follow from it.
 */
function dealOf(box, seen, info) {
  const { banner } = seen;
  const plus = /(?<![\d,])([1-9])\s?\+\s?([1-9])(?![\d,])/.exec(banner);
  const second = /DRUGI|TA[ŃN]SZY/.test(banner);
  const needed = Number(/ZAKUPIE\s+(\d{1,2})/.exec(banner)?.[1] ?? 0);
  if (/TRZECI|CZWARTY/.test(banner)) return { why: 'a condition that could not be read whole' };
  if (!plus && !second && !needed) {
    if (info.deal || info.conditional || seen.isOutside || /ZAKUPIE|GRATIS/.test(banner)) return { why: 'a condition that could not be read whole' };
    return { condition: { type: 'none' }, price: seen.price, single: 0 };
  }
  const qty = plus ? Number(plus[1]) + Number(plus[2]) : second ? 2 : needed;
  // The big price is the one without the deal, unless the small print names that one beside it.
  const isAlone = seen.isOutside || (info.deal && info.deal.each < seen.price - 0.02);
  if (isAlone && !info.deal) return { why: 'the price in the deal was not read' };
  const each = isAlone ? info.deal.each : seen.price;
  const alone = isAlone ? seen.price : info.single || seen.before;
  if (!alone) return { why: 'the price without the deal was not read' };
  if (each >= alone || (info.deal && (info.deal.n !== qty || !isClose(info.deal.each, each)))) return { why: 'the deal and the price in it do not fit' };
  // "ZA 1 ZŁ" and "ZA GROSZ" are set like "GRATIS"; the price says the same of all of them.
  const free = plus ? Number(plus[2]) : 0;
  const owed = (forFree) => (alone * (qty - free) + forFree * free) / qty;
  if (plus) {
    if (/GRAT/i.test(`${box.gift} ${banner}`) && isClose(each, owed(0))) return { condition: { type: 'x_plus_y', qty, free }, price: each, single: alone };
    if ([0, 0.01, 1].some((forFree) => isClose(each, owed(forFree)))) return { condition: { type: 'min_qty', qty }, price: each, single: alone };
    return { why: 'the deal and the price in it do not fit' };
  }
  if (second) {
    const price = Number(/DRUGI\s+(?:PRODUKT\s+)?ZA\W+(\d{1,2})\s*Z/.exec(banner)?.[1] ?? 0);
    if (price && isClose(each, (alone + price) / 2)) return { condition: { type: 'second_price', price }, price: each, single: alone };
    if (seen.percent && isClose(each, (alone * (2 - seen.percent / 100)) / 2)) return { condition: { type: 'second_percent', percent: seen.percent }, price: each, single: alone };
    return { why: 'the deal and the price in it do not fit' };
  }
  if (seen.percent && !percentFits(each, alone, seen.percent)) return { why: 'the deal and the price in it do not fit' };
  return seen.percent || (info.deal && !seen.hasPercent) ? { condition: { type: 'min_qty', qty }, price: each, single: alone } : { why: 'the percentage was not read' };
}

const SIZE_LABEL = (pack) =>
  (pack.unit === 'pcs' ? `${pack.qty} szt.` : pack.qty >= 1000 ? `${pack.qty / 1000} ${pack.unit === 'g' ? 'kg' : 'l'}` : `${pack.qty} ${pack.unit}`).replace(/(?<=\d)\.(?=\d)/, ',');

/** What one `price` buys: `{ pack }`, pack null for "a piece, of no stated size"; `{ why }` when unknown. */
function packOf(unit, info) {
  if (unit === '100g') return { pack: { qty: 100, unit: 'g' } };
  const one = !info.range && info.packs.length === 1 ? info.packs[0] : null;
  if (unit === 'kg' && (!one || LOOSE_RX.test(info.text))) return { pack: { qty: 1000, unit: 'g' } };
  if (LOOSE_RX.test(info.text)) return { why: 'loose goods, and the unit of the price was not read' };
  if (one) return { pack: one };
  // A size range, or several sizes, or a piece: a price for one of them.
  if (info.range || info.packs.length > 1 || unit) return { pack: null };
  return { why: 'what the price is for was not read' };
}

/** `{ offer, conf }` as one reading of the words has it, or `{ why, what }`. */
function offerFrom(box, seen, lines, smallPrint, leaflet, days) {
  const { title, details } = splitLines(lines.map((l) => ({ ...l, text: repairMarks(repairSizes(l.text)) })));
  const { name, conf } = nameOf(title);
  const what = name || title.map((l) => l.text).join(' ') || `box at ${Math.round(box.price.x)},${Math.round(box.price.y)}`;
  const no = (why) => ({ why, what });
  if (!name) return no('no name read under the price');
  const info = readDetails(details);
  if (ALCOHOL_RX.test(`${name} ${info.text}`)) return no('alcohol');
  if (info.ownDays) return no('days of its own');
  // "poj.: 64 GB - 44,99": a second variant with a price of its own.
  if (/\s[-–]\s*\d/.test(name) || info.variants) return no('several prices under one name');
  if (/(?:,|(?<!\p{L})(?:lub|i|z|ze|w|na|do|dla|od|o))(?:\s+\d+\s?(?:g|kg|ml|l))?$/iu.test(name)) return no('the name is not whole');

  const deal = dealOf(box, seen, info);
  if (deal.why) return no(deal.why);
  const isPlain = deal.condition.type === 'none';
  const { price } = deal;
  const isLowest = /najni/i.test(smallPrint);
  // The star is the price before, or the lowest one of 30 days: either way what the percentage is counted from.
  if (isPlain && seen.before && !seen.toAccount) {
    if (price >= seen.before) return no('the numbers do not bear each other out');
    if (seen.percent && !percentFits(price, seen.before, seen.percent)) return no('the numbers do not bear each other out');
  }
  if (info.noCard && price >= info.noCard) return no('the numbers do not bear each other out');
  if (isPlain) {
    const units = info.units.filter((u) => info.packs.some((p) => p.unit === u.per.unit));
    if (units.length && !units.every((u) => info.packs.some((p) => agreesWithUnitPrice(price, p, u.value, u.per)))) return no('the numbers do not bear each other out');
  }
  const size = packOf(seen.unit, info);
  if (size.why) return no(size.why);

  // A price before that no percentage confirms was read once only: it is not told.
  const starred = isPlain && seen.percent && !seen.toAccount ? seen.before : 0;
  const lowestInText = num(new RegExp(`obni[żz]k\\p{L}*\\W{1,5}${MONEY}`, 'iu').exec(smallPrint)?.[1] ?? 0);
  // "90-100 g": the price is for either, so the name has both.
  const isEither = !size.pack && info.range && info.packs.length === 2 && info.packs[0].unit === info.packs[1].unit;
  const label = isEither ? info.packs.map(SIZE_LABEL).join('/') : size.pack && !(info.packs.length > 1) && !info.range ? SIZE_LABEL(size.pack) : '';
  const offer = cleanOffer({
    storeId: 'auchan',
    name: label ? `${name.slice(0, 119 - label.length)} ${label}` : name,
    pack: size.pack,
    price,
    // "50% na konto Skarbonka" is money back later: the till takes the price as printed.
    singlePrice: seen.toAccount ? 0 : isPlain ? info.noCard || starred : deal.single,
    lowest30: isPlain ? (isLowest ? starred : 0) : isLowest && isClose(lowestInText, deal.single, deal.single * 0.5) ? lowestInText : 0,
    percent: isPlain && !seen.toAccount && starred ? seen.percent : 0,
    condition: deal.condition,
    loyalty: seen.isCard || info.card ? 'card' : '',
    limit: info.limit,
    kind: 'promo',
    from: days.from,
    to: days.to,
    leaflet: { id: leaflet.id, name: leaflet.name, url: leaflet.url, page: leaflet.page },
    source: 'ocr',
    picture: null,
  });
  if (!offer) return no('refused by the offer checks');
  const textBottom = Math.max(bottom(box.place), ...lines.map((l) => l.bottom));
  return { offer, conf, words: { x: Math.min(...lines.map((l) => l.left)), y: Math.min(...lines.map((l) => l.top)), right: Math.max(...lines.map((l) => l.right)), bottom: textBottom } };
}

/** The better of two readings of one box: both have the digits of the price, but one may have lost a space or a size. */
function betterOf(found) {
  const [a, b] = found;
  if (!b) return a;
  const { offer: one } = a;
  const { offer: other } = b;
  if (one.price !== other.price || one.condition.type !== other.condition.type) return { why: 'two readings of a number differ', what: one.name };
  const squashed = (offer) => offer.name.replace(/\s/g, '');
  if (squashed(one) === squashed(other)) return other.name.length > one.name.length ? b : a;
  // "Zeberka" beside "Żeberka": a mark is lost more often than made up.
  const bare = (offer) => squashed(offer).normalize('NFD').replace(/\p{M}/gu, '').replace(/ł/g, 'l').replace(/Ł/g, 'L');
  if (bare(one) === bare(other)) return squashed(other).normalize('NFD').length > squashed(one).normalize('NFD').length ? b : a;
  if (Boolean(one.pack) !== Boolean(other.pack)) return one.pack ? a : b;
  if (one.pack && (one.pack.qty !== other.pack.qty || one.pack.unit !== other.pack.unit)) return { why: 'two readings of a number differ', what: one.name };
  return b.conf > a.conf ? b : a;
}

/** The page's measures brought to PAGE_WIDTH. */
function scaled(reading) {
  const k = PAGE_WIDTH / reading.width;
  const area = (b) => ({ ...b, x: b.x * k, y: b.y * k, w: b.w * k, h: b.h * k });
  const pieces = (list) => list.map((p) => ({ ...p, left: p.left * k, right: p.right * k, top: p.top * k, bottom: p.bottom * k }));
  return {
    height: reading.height * k,
    words: reading.words.map(area),
    boxes: reading.boxes.map((b) => ({ ...b, place: area(b.place), price: area(b.price), under: b.under.map(pieces), beside: b.beside.map(pieces) })),
  };
}

/**
 * The offers on one page.
 * @param {Object} reading what tools/promos/auchan-page.mjs made of the page
 * @param {{id:string, name:string, url:string, page:number, from:string, to:string}} leaflet
 * @param {(why:string, what:string)=>void} [drop] told of every box left out
 * @returns {{offer:import('./offer.js').ChainOffer, box:Object, words:Object}[]} each with where its price
 *   box and its words stand, in the page's own pixels
 */
export function offersOfPage(reading, leaflet, drop = () => {}) {
  const { words, boxes, height } = scaled(reading);
  const back = (b) => {
    const k = reading.width / PAGE_WIDTH;
    return { x: Math.round(b.x * k), y: Math.round(b.y * k), w: Math.round(b.w * k), h: Math.round(b.h * k) };
  };
  // The warning the law wants stands over a page's alcohol, or at the foot of a page that is full of it.
  const law = words.filter((w) => ALCOHOL_LAW_RX.test(w.text));
  const alcoholFrom = !law.length ? Infinity : Math.min(...law.map((w) => w.y)) > height * 0.8 ? 0 : Math.min(...law.map((w) => w.y));
  const sections = readSections(words, leaflet);
  const later = readLaterStarts(words, leaflet);

  const offers = [];
  for (const box of boxes) {
    const at = `p${leaflet.page} box at ${Math.round(box.price.x)},${Math.round(box.price.y)}`;
    if (box.price.y > alcoholFrom) {
      drop('alcohol', at);
      continue;
    }
    let days = { from: leaflet.from, to: leaflet.to };
    if (sections.length) days = sections.filter((s) => s.top < box.place.y).at(-1)?.days;
    const middle = box.price.x + box.price.w / 2;
    const start = later.find((h) => h.top < box.place.y && box.place.y - h.top < 330 && middle > h.left - 40 && middle < h.right + 40);
    if (start && days) days = start.from && start.from <= days.to ? { ...days, from: start.from } : null;
    if (!days) {
      drop('under a heading whose days were not read', at);
      continue;
    }
    const seen = readBox(box);
    if (!seen.price) {
      drop('the price was not read', at);
      continue;
    }
    const smallPrint = [...box.under, ...box.beside].flatMap((pieces) => pieces.filter((p) => SMALL_PRINT_RX.test(p.text)).map((p) => p.text)).join(' ');
    const columns = [
      ...box.under.map((pieces) => columnAt(pieces, box.price.x, bottom(box.place))),
      ...box.beside.map((pieces) => {
        const left = edgeOf(pieces);
        return left === null ? [] : columnBeside(pieces, left);
      }),
    ].filter((lines) => lines.length);
    const readings = columns.map((lines) => offerFrom(box, seen, lines, smallPrint, leaflet, days));
    const found = readings.filter((r) => r.offer);
    const best = found.length ? betterOf(found) : (readings.find((r) => !/no name/.test(r.why)) ?? readings[0] ?? { why: 'no name read under the price', what: at });
    if (!best.offer) {
      drop(best.why, `p${leaflet.page} ${best.what}`);
      continue;
    }
    const { x, y, right: end, bottom: foot } = best.words;
    offers.push({ offer: best.offer, box: back(box.place), words: back({ x, y, w: end - x, h: foot - y }) });
  }
  return offers;
}

/* ---------- the site ---------- */

const dayOf = (now) => {
  const { year, month, day } = warsawToday(now);
  return `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
};

/** The list of leaflets, asked for again when the page came without it. */
async function openList(openPage, log) {
  for (let attempt = 1; ; attempt += 1) {
    try {
      return listAuchanLeaflets(await openPage(AUCHAN_LEAFLETS_URL), log);
    } catch (error) {
      if (attempt === LIST_ATTEMPTS) throw error;
      log(`${error.message}; asked for again`);
    }
  }
}

/** A page picture, or null after the last page. */
async function pagePicture(url, options) {
  try {
    return await fetchBytes(url, options);
  } catch (error) {
    if (/^HTTP 404\b/.test(error.message)) return null;
    throw error;
  }
}

/**
 * The offers of the Auchan leaflets that have not ended. `[]` when the list shows only ended ones, which is
 * logged; throws when the list cannot be read, or a current leaflet gives no offer at all.
 *
 * @param {{now?:Date, openPage:(url:string)=>Promise<string>, readPage:(jpeg:Buffer)=>Promise<Object>, cache?:Object,
 *   fetchImpl?:typeof fetch, log?:(message:string)=>void}} options
 *   `openPage`: a page of the site as a browser shows it; `readPage`: the reader of auchan-page.mjs;
 *   `cache`: page address → what was read off it. A page picture never changes its address, so it is read once.
 * @returns {Promise<import('./offer.js').ChainOffer[]>}
 */
export async function readAuchanOffers({ now = new Date(), openPage, readPage, cache = {}, fetchImpl = fetch, log = console.warn }) {
  const today = dayOf(now);
  const leaflets = await openList(openPage, log);
  const current = leaflets.filter((l) => l.to >= today);
  for (const l of leaflets) if (l.to < today) log(`Auchan ${l.id}: ended ${l.to}`);

  const dropped = new Map();
  const found = new Map();
  for (const leaflet of current) {
    const reading = [];
    for (let no = 1; no <= MOST_PAGES; no += 1) {
      const url = leaflet.pageUrl(no);
      const key = `${READER_VERSION}:${createHash('sha1').update(`${url} ${leaflet.from} ${leaflet.to}`).digest('hex')}`;
      if (!cache[key]) {
        const jpeg = await pagePicture(url, { fetchImpl });
        if (!jpeg) break;
        const left = [];
        const work = readPage(jpeg).then((read) => {
          const { id, name, from, to } = leaflet;
          const offers = offersOfPage(read, { id, name, url: leaflet.url, page: no, from, to }, (why, what) => left.push([why, what]));
          cache[key] = { offers, places: [...read.boxes.map((b) => b.place), ...read.signs], left };
          return { no, url, key };
        });
        // Its failure is met below, where the page is waited for.
        work.catch(() => {});
        reading.push(work);
        // Two are read while the next is fetched: more would only pile up in memory.
        if (reading.length > 2) await reading.at(-3);
      } else reading.push({ no, url, key });
    }
    const pages = await Promise.all(reading);
    if (!pages.length) throw new Error(`Auchan ${leaflet.id}: its pages are not where its cover is`);
    for (const { no, url, key } of pages) {
      const page = cache[key];
      page.seen = today;
      for (const [why, what] of page.left) dropped.set(why, [...(dropped.get(why) ?? []), what]);
      for (const { offer, box, words } of page.offers) {
        if (offer.to < today) continue;
        const whole = { ...offer, box: [box.x, box.y, box.w, box.h].join('-'), picture: { url, page: no, area: { box, words, others: page.places } } };
        const same = `${offer.name.toLowerCase()}|${offer.from}|${offer.to}`;
        const before = found.get(same);
        if (!before) found.set(same, whole);
        else if (before.price !== offer.price) found.set(same, { ...before, disputed: true });
      }
    }
    log(`Auchan ${leaflet.id}: ${pages.length} pages, ${leaflet.from} – ${leaflet.to}`);
  }

  for (const [why, what] of dropped) log(`Auchan: left out ${what.length} (${why}): ${what.slice(0, 12).join('; ')}`);
  const offers = [...found.values()].filter((o) => {
    if (o.disputed) log(`Auchan: left out ${o.name} (two prices in one week)`);
    return !o.disputed;
  });
  if (!current.length) log('Auchan: no current leaflet');
  else if (!offers.length) throw new Error('Auchan: no offer could be read from the current leaflet');
  return offers;
}

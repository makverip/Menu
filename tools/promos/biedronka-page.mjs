/**
 * Turns one page picture of a Biedronka leaflet into offers (lib/chains/offer.js).
 *
 * Reading a picture goes wrong now and then, so nothing is taken on the word of one reading: the
 * leaflet prints every price at least twice (the price and the old price give the percentage or the
 * "1+1", the price and the pack give the price per kilo), and an offer whose numbers contradict each
 * other, or whose condition was seen but not understood, is left out.
 */
import { brandsIn, repairBrands } from '../../lib/catalog/brands.js';
import { saysLittle } from '../../lib/catalog/products.js';
import { agreesWithUnitPrice, cleanOffer, packsFromText, round2 } from '../../lib/chains/offer.js';
import { cut, findBoxes, loadPage, priceGlyphs, rowGlyphs, textRows } from './biedronka-ocr.mjs';
import { readDigit } from './biedronka-digits.mjs';
import { lineImage, textBlocks } from './page-text.mjs';

const right = (b) => b.x + b.w;
const bottom = (b) => b.y + b.h;
const flat = (text) => String(text ?? '').replace(/\s+/g, ' ').trim();
const ascii = (text) => flat(text).toLowerCase().normalize('NFD').replace(/\p{M}/gu, '').replace(/ł/g, 'l');

// ---------------------------------------------------------------------------
// The parts of an offer
// ---------------------------------------------------------------------------

/** "WTOREK – ŚRODA 22.12-23.12", "OFERTA WAŻNA 19-23.12", "TYLKO W ŚRODĘ 23.12" → first and last day. */
export function parsePageDates(text, today) {
  const t = flat(text).replace(/[—–=]/g, '-');
  const m = /(?<!\d)(\d{1,2})(?:[.,](\d{1,2}))?\s*-\s*(\d{1,2})[.,](\d{1,2})(?!\d)/.exec(t) ?? /(?:tylko|dzi[sś]|wa[zż]na)\D{0,30}(\d{1,2})[.,](\d{1,2})(?!\d)/i.exec(t);
  if (!m) return null;
  const [d1, m1, d2, m2] = m.length > 3 ? [m[1], m[2] ?? m[4], m[3], m[4]] : [m[1], m[2], m[1], m[2]];
  const from = nearestDay(d1, m1, today);
  const to = nearestDay(d2, m2, today);
  if (!from || !to || to < from) return null;
  const days = (Date.parse(to) - Date.parse(from)) / 86_400_000;
  return days <= 31 ? { from, to } : null;
}

/**
 * The days on an offer's own tab: "OFERTA OD 23.12", "OFERTA DO 24.12", "OFERTA OD 22.12 DO 3.01". What it
 * does not say stands as on the page. Null when no day was read, or none that fits the page's.
 */
export function parseOwnDays(text, page, today) {
  const t = ascii(text);
  const both = parsePageDates(t.replace(/\s*(?<![a-z])do(?![a-z])\s*/g, '-').replace(/(?<=\d)\.(?=-)/g, ''), today);
  if (both) return both;
  const m = /(?<![a-z])(od|do)\D{0,16}?(\d{1,2})[.,](\d{1,2})(?!\d)/.exec(t);
  const day = m && nearestDay(m[2], m[3], today);
  if (!day) return null;
  const days = m[1] === 'od' ? { from: day, to: page.to } : { from: page.from, to: day };
  return days.from <= days.to ? days : null;
}

/** The leaflet prints no year: the one that puts the day nearest to `today`. */
function nearestDay(day, month, today) {
  const year = Number(today.slice(0, 4));
  let best = null;
  for (const y of [year - 1, year, year + 1]) {
    const iso = `${y}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
    const time = Date.parse(iso);
    if (Number.isNaN(time) || new Date(time).toISOString().slice(0, 10) !== iso) continue;
    if (!best || Math.abs(time - Date.parse(today)) < Math.abs(Date.parse(best) - Date.parse(today))) best = iso;
  }
  return best;
}

const ONE = /[TIl|](?=\s*\+)|(?<=\+\s*)[TIl|]/g;

/**
 * The condition in a yellow box and the note under it. Null when the box says something that is not
 * understood, `{ type: 'none' }` for a plain cut.
 */
export function parseCondition(boxTexts) {
  const text = boxTexts.map(flat).join(' | ');
  const t = ascii(text);
  const set = /(?<![\d,.])(\d{1,2})\s*\+\s*(\d{1,2})(?![\d,.])/.exec(text.replace(ONE, '1'));
  if (set && /grat|crat/.test(t)) {
    const buy = Number(set[1]);
    const free = Number(set[2]);
    // The note counts the free ones once more: "Najtańszy produkt gratis", "2 najtańsze produkty gratis".
    const noted = /(\d+)?\s*(naj)?tansz(y|e|ych)\s*prod/.exec(t);
    if (noted && Number(noted[1] || 1) !== free) return null;
    if (noted && noted[3] === 'y' && !noted[2] && buy + free !== 2) return null;
    return { type: 'x_plus_y', qty: buy + free, free };
  }
  if (/grat/.test(t)) return null;

  if (/drug/.test(t)) {
    const percents = [...t.replace(/\b[s$5][o0](?=\s*%)/g, '50').matchAll(/(\d{2})\s*%/g)].map((m) => Number(m[1]));
    if (percents.length) return percents.every((p) => p === percents[0]) ? { type: 'second_percent', percent: percents[0] } : null;
    const amounts = [...t.replace(/za\s*[li|!]\s*zl/g, 'za 1 zl').matchAll(/za\s*(\d{1,2}(?:[.,]\d{2})?)\s*(zl|gr)/g)]
      .map((m) => round2(Number(m[1].replace(',', '.')) / (m[2] === 'gr' ? 100 : 1)));
    return amounts.length && amounts.every((a) => a === amounts[0]) ? { type: 'second_price', price: amounts[0] } : null;
  }
  if (/zakup|kazd/.test(t)) {
    const qty = /(?:zakupie|kazda z|kazde z)\s*(\d{1,2})(?!\d)/.exec(t);
    return qty ? { type: 'min_qty', qty: Number(qty[1]) } : null;
  }
  return { type: 'none' };
}

/**
 * The deal as the digits themselves show it, `rows` being the lines of the box as "5??" (rowGlyphs):
 * "2?1" over "GRATIS", "5??" ("5 zł") under "DRUGI ZA", "60??" ("60%") under "DRUGI". Null when the box
 * is built otherwise. The free packs are always one or more of a whole set, so "2+1" cannot be a price.
 */
export function dealFromDigits(rows) {
  const big = rows.toSorted((a, b) => b.h - a.h)[0];
  if (!big || big.h < 40) return null;
  const above = rows[rows.indexOf(big) - 1];
  const set = /^(\d{1,2})\?(\d{1,2})$/.exec(big.digits);
  if (set && !above) return { type: 'x_plus_y', qty: Number(set[1]) + Number(set[2]), free: Number(set[2]) };
  if (!above) return null;
  const amount = /^(\d{1,2})\?\?$/.exec(big.digits);
  if (amount && above.digits.length === 7) return { type: 'second_price', price: Number(amount[1]) };
  // The per cent sign falls into two or three parts, one of which may pass for a nought.
  const percent = /^(\d0|\d5)[?0]{2,3}$/.exec(big.digits);
  if (percent && above.digits.length === 5) return { type: 'second_percent', percent: Number(percent[1]) };
  return null;
}

/** "28% TANIEJ" → 28. */
export function parsePercent(text) {
  const m = /(?<!\d)(\d{2})\s*%/.exec(flat(text));
  return m ? Number(m[1]) : 0;
}

/** "Cena za 1 szt. poza promocją" + "19,99 / 66,63/kg" → price, its unit price and what it is for. */
export function parseOldPrice(label, value) {
  const [first = '', ...rest] = String(value).split(/\s*\n\s*/).map((l) => l.trim()).filter(Boolean);
  const m = /^\D{0,2}(\d{1,3})[.,](\d{2})(?!\d)/.exec(first) ?? /^(\d{1,2})(\d{2})$/.exec(first);
  if (!m) return null;
  return {
    price: Number(`${m[1]}.${m[2]}`),
    // Without its comma the number is a guess until something confirms it.
    sure: /[.,]/.test(first),
    unit: parseUnitPrice(rest.join(' ')),
    per: priceUnitOf(label),
  };
}

function priceUnitOf(text) {
  const t = ascii(text).replace(/za(?=\d)/g, 'za ');
  const m = /(?:za|\/)\s*(1?\s*kg|1?\s*ka|100\s*[g9]|1?\s*l(?![a-z])|1?\s*szt|1?\s*opak)/.exec(t);
  if (!m) return null;
  if (/k[ga]/.test(m[1])) return { qty: 1000, unit: 'g' };
  if (/100/.test(m[1])) return { qty: 100, unit: 'g' };
  return null;
}

/** "33,30 zł/kg", "0,70/100g", "3,60/l", "11,96 zł/100 ml". */
export function parseUnitPrice(text) {
  const m = /(\d{1,4})[.,](\d{2})\s*(?:z[łl])?\s*[/f]\s*(kg|k[aąqg]|100\s*[g9](?!\d)|100\s*ml|[l|](?![a-z])|szt|rolk|r[oó]lk|pranie|m)/i.exec(flat(text));
  if (!m) return null;
  const unit = m[3].toLowerCase();
  const per = /^k/.test(unit) ? { qty: 1000, unit: 'g' }
    : /ml/.test(unit) ? { qty: 100, unit: 'ml' }
      : /^100/.test(unit) ? { qty: 100, unit: 'g' }
        : /^[l|]/.test(unit) ? { qty: 1000, unit: 'ml' }
          : { qty: 1, unit: 'pcs' };
  return { price: Number(`${m[1]}.${m[2]}`), per };
}

// ---------------------------------------------------------------------------
// The words next to the boxes
// ---------------------------------------------------------------------------

/** The kinds listed under a name, "Pepsi, Mirinda, 7up", without prices, limits and "różne rodzaje". */
export function kindsOf(small) {
  const text = flat(small).replace(/limit.*$/i, '').replace(/\d{1,4}[.,]\s?\d{2}\s*(z[łl])?\s*\/?.*$/i, '').trim();
  return /^r[oó][zżź]ne/i.test(text) || text.length < 4 ? '' : prettyName(text.replace(/[\s,;:.]+$/, '')).slice(0, 120);
}

/** What Tesseract makes of "1 l", "500 ml" and the footnote's asterisks. */
export function tidyLine(text) {
  return flat(text)
    .replace(/(?<=\p{L})[%*°"„”“]+,?(?=\s*\d)/gu, ',')
    .replace(/[*°"„”“|_~=]+/g, (m) => (m === '|' ? 'l' : ' '))
    .replace(/(\d)\s*[Il](?![\p{L}\d])/gu, '$1 l')
    .replace(/(\d[.,]\d{1,2})[1Il](?![\p{L}\d.,])/gu, '$1 l')
    .replace(/(\d)\s*m[il1]{1,2}(?![\p{L}\d])/giu, '$1 ml')
    .replace(/(\d)\s*(k?g|szt)(?![\p{L}\d])/giu, '$1 $2')
    .replace(/\s+([,.;:])/g, '$1')
    .replace(/\s+/g, ' ')
    .trim();
}

const DETAIL_RX = /^(z\s+)?(r[oó][zżź]ne|limit|cena|produkt[yu]? (dost|obj)|oferta|rabat|szczeg)/i;

/**
 * Splits a block's lines `{ text, size, weight }` into the product's name (bold, on top) and the small
 * print under it (kinds, unit price).
 */
export function readBlock(lines) {
  const name = [];
  const rest = [];
  for (const line of lines) {
    const text = tidyLine(line.text);
    const isDetail = rest.length > 0 || parseUnitPrice(text) || /^\d{1,4}[.,]\d{1,2}(?!\d*\s*(k?g|m?l|%))/.test(text) || DETAIL_RX.test(text) ||
      (name.length > 0 && (/[:;]$/.test(name.at(-1)) || line.weight < lines[0].weight * 0.72));
    if (isDetail) rest.push(text);
    else name.push(text);
  }
  return { name: prettyName(name.join(' ').replace(/[\s:;,.]+$/, (m) => (/szt\.$|opak\.$/i.test(name.join(' ')) ? '.' : '')).trim()), small: rest.join(' ') };
}

const KEEP_LOWER = new Set(['z', 'ze', 'i', 'w', 'we', 'na', 'do', 'od', 'o', 'u', 'dla', 'lub', 'bez', 'po', 'oraz']);

/** "SEREK MASCARPONE DELIKATE, 250 G" → "Serek mascarpone delikate, 250 g"; the catalogue restores the brand's capital. */
export function prettyName(text) {
  const letters = text.replace(/[^\p{L}]/gu, '');
  const capitals = letters.replace(/[^\p{Lu}]/gu, '').length;
  if (!letters || capitals / letters.length < 0.7) return text;
  const words = text.toLowerCase().split(' ');
  return words.map((w, i) => (i === 0 && !KEEP_LOWER.has(w) ? w.charAt(0).toUpperCase() + w.slice(1) : w)).join(' ');
}

// ---------------------------------------------------------------------------
// Putting an offer together
// ---------------------------------------------------------------------------

const closeTo = (a, b, slack = 0.011) => Math.abs(a - b) <= slack;

/** What one pack costs under the condition when it costs `single` without it. */
export function priceUnder(condition, single) {
  switch (condition.type) {
    case 'x_plus_y':
      return (single * (condition.qty - condition.free)) / condition.qty;
    case 'second_percent':
      return single * (1 - condition.percent / 200);
    case 'second_price':
      return (single + condition.price) / 2;
    default:
      return null;
  }
}

/**
 * Checks the numbers of an offer against each other.
 * Returns 'proved' (two printed numbers agree), 'single' (nothing to compare with) or 'contradicted'.
 */
export function checkNumbers({ price, single, percent, condition, packs = [], unitPrice, singleUnit }) {
  let proofs = 0;
  if (price && single) {
    if (single <= price) return 'contradicted';
    if (condition.type === 'second_percent') {
      // The second pack's price is brought to ",99" and its percentage to a round number.
      if (Math.abs((1 - price / single) * 200 - condition.percent) > 3) return 'contradicted';
      proofs += 1;
    } else if (condition.type !== 'none' && condition.type !== 'min_qty') {
      if (!closeTo(price, priceUnder(condition, single), 0.02)) return 'contradicted';
      proofs += 1;
    }
    if (percent) {
      const real = (1 - price / single) * 100;
      if (Math.abs(real - percent) > 1.01) return 'contradicted';
      proofs += 1;
    }
  }
  const comparable = unitPrice ? packs.filter((p) => p.unit === unitPrice.per.unit) : [];
  if (price && comparable.length) {
    if (comparable.some((p) => agreesWithUnitPrice(price, p, unitPrice.price, unitPrice.per))) proofs += 1;
    else return 'contradicted';
  }
  // The two unit prices stand in the ratio of the two prices.
  if (price && single && unitPrice && singleUnit && unitPrice.per.unit === singleUnit.per.unit && unitPrice.per.qty === singleUnit.per.qty) {
    if (Math.abs(unitPrice.price / singleUnit.price - price / single) <= 0.02) proofs += 1;
  }
  return proofs ? 'proved' : 'single';
}

const isCardLabel = (text) => /kart|apk|moja|aplikac/.test(ascii(text));
const isNoise = (text) => /mieszaj|dowoln|codziennie|niskie ceny|biedronk/.test(ascii(text));
export const saysEveryday = (text) => /super\s*cena|niskie\s*cen/.test(ascii(text));
const isDealBox = (text) => /%|[\dtil]\s*\+|\+\s*[\dtil]|grat|taniej|drug|zakup|cena|za\s*\d|zl\b/.test(ascii(text));

/** A line the OCR read, however short: "2+1" counts, a speck does not. */
const readLines = (text) => text.split('\n').filter((l) => /[\p{L}\d]{2}|[\p{L}\d|]\s*\+\s*[\p{L}\d|]/u.test(l)).length;

/**
 * The offers on a page. `ocr` is `{ block(png) → text, line(png) → { text, confidence } }`; `leaflet`
 * the leaflet's id, name and url; `today` 'YYYY-MM-DD'. Returns `{ dates, offers, skipped }`, `skipped`
 * saying why. An offer carries `area`, where on the page its boxes and words lie.
 */
/** Counter goods state only "4,49 /100 g" in the box and "44,90 zł/kg" under the name: the two give the size. */
export function packFromUnitPrice(price, unitPrice) {
  if (!price || unitPrice?.per.unit !== 'g' || unitPrice.per.qty !== 1000) return null;
  return [{ qty: 100, unit: 'g' }, { qty: 1000, unit: 'g' }].find((p) => agreesWithUnitPrice(price, p, unitPrice.price, unitPrice.per)) ?? null;
}

const AFTER_SIZE_RX = /^(.*\d\s*(?:kg|g|ml|l|szt\.?|rolek|rolki))(?![\p{L}\d])(.*)$/iu;

/** The name with its brand put right and without the specks of picture read after its size ("40 g PP"). */
export function finishName(name) {
  const m = AFTER_SIZE_RX.exec(name);
  const rest = m ? m[2] : '';
  const cut = m && rest && !/\p{Ll}{4}|\b(?:lub|i)\b|[+/]/u.test(rest) ? m[1] : name;
  // A second size of another kind is the unit price: "520 g 44,2 l".
  const doubled = /^(.*\d\s*(?:g|kg|szt\.))\s+\d+[.,]\d+\s*l$/i.exec(cut);
  return repairBrands((doubled ? doubled[1] : cut).replace(/['’]\s/g, ' ').replace(/\s*['’\-–.,:;]+$/, (t) => (/(?:szt|opak)$/i.test(cut.slice(0, -t.length)) ? '.' : '')).trim());
}

export async function readPage(bytes, { ocr, leaflet, pageNo, today }) {
  const page = await loadPage(bytes);
  const skipped = [];
  const dates = await readDates(page, ocr, today);
  if (!dates) return { dates: null, offers: [], skipped: [{ why: 'no dates on the page' }] };

  const found = findBoxes(page);
  const texts = new Map();
  await Promise.all(found.groups.flatMap((g) => g.boxes).map(async (b) => texts.set(b, await readYellow(page, b, ocr))));

  const groups = [];
  for (const g of found.groups) {
    const everyday = g.boxes.some((b) => saysEveryday(texts.get(b).text));
    const boxes = g.boxes.filter((b) => {
      const { text, deal } = texts.get(b);
      return deal || (!isNoise(text) && !(isCardLabel(text) && !/%|\+|zakup/.test(ascii(text))));
    });
    // Red digits on yellow, without a deal: "2,99 /kg".
    const plain = !g.price && boxes.length === 1 && !texts.get(boxes[0]).deal && !/%|taniej|grat|drug|zakup/.test(ascii(texts.get(boxes[0]).text))
      ? priceGlyphs(page, boxes[0], 'red') : null;
    if (plain?.grosze.length === 2) groups.push({ price: boxes[0], ink: 'red', boxes: [], everyday });
    else if (g.price || boxes.some((b) => texts.get(b).deal || isDealBox(texts.get(b).text))) groups.push({ price: g.price, ink: 'white', boxes, everyday });
  }
  const onTop = (l, box) => Math.abs(l.x - box.x) <= 24 && box.y - bottom(l) >= -14 && box.y - bottom(l) <= 30;
  await Promise.all(groups.map(async (g) => {
    g.box = outline(g);
    g.label = found.cardLabels.find((l) => onTop(l, g.box));
    if (g.label) {
      g.loyalty = 'card';
      return;
    }
    const red = found.redLabels.find((l) => onTop(l, g.box));
    // "TYLKO Z APLIKACJĄ"; the other label in red is "PRODUKT POLSKI".
    if (red && /tylko|aplik/.test(ascii(await ocr.block(await cut(page, red, 'onRed', 2.5))))) {
      g.label = red;
      g.loyalty = 'app';
    }
  }));

  await Promise.all(groups.map(async (g) => { g.ownDays = await readOwnDays(page, g, ocr, dates, today); }));
  await matchWords(page, groups, found, ocr);

  const offers = [];
  for (const group of groups) {
    const offer = group.ownDays === null ? { why: 'its own days were not read', seen: group.name ?? '' } : await readGroup(page, group, { ocr, texts });
    if (offer.why) {
      skipped.push({ why: offer.why, seen: offer.seen });
      continue;
    }
    const clean = cleanOffer({ ...offer, storeId: 'biedronka', ...dates, ...group.ownDays, leaflet: { ...leaflet, page: pageNo }, source: 'ocr' });
    // Where the offer stands on the page: what the picture is cut out by (tools/promos/cutout.mjs).
    if (clean) offers.push({ ...clean, area: { box: group.label ? outline({ boxes: [group.label, group.box] }) : group.box, words: offer.words } });
    else skipped.push({ why: 'not a usable offer', seen: offer.name });
  }
  return { dates, offers, skipped };
}

async function readDates(page, ocr, today) {
  const strip = { x: 0, y: 14, w: page.width, h: 78 };
  for (const [ink, scale] of [['white', 1], ['white', 2], ['onRed', 1]]) {
    const dates = parsePageDates(await ocr.block(await cut(page, strip, ink, scale)), today);
    if (dates) return dates;
  }
  return null;
}

/** The black tab with yellow words that stands on some boxes, or null. */
export function findTab(page, box) {
  const h = 40;
  const y0 = box.y - h - 1;
  if (y0 < 0) return null;
  let black = 0;
  let yellow = 0;
  for (let y = y0; y < y0 + h; y += 1) {
    for (let x = box.x; x < right(box); x += 1) {
      const i = (y * page.width + x) * 3;
      const [r, g, b] = [page.data[i], page.data[i + 1], page.data[i + 2]];
      if (Math.max(r, g, b) < 60) black += 1;
      else if (r > 150 && g > 130 && b < 110) yellow += 1;
    }
  }
  const all = box.w * h;
  return black > all * 0.4 && yellow > all * 0.1 ? { x: box.x, y: y0, w: box.w, h } : null;
}

/** The days on the tab of a group: undefined when it has none, null when there are some that were not read. */
async function readOwnDays(page, group, ocr, dates, today) {
  const tab = findTab(page, group.box) ?? (group.label && findTab(page, { ...group.label, w: group.box.w }));
  if (!tab) return undefined;
  let isDated = false;
  for (const scale of [3, 2, 4]) {
    const text = await ocr.block(await cut(page, tab, 'onRed', scale));
    const days = parseOwnDays(text, dates, today);
    if (days) return days;
    isDated ||= /ofert|\d[.,]\d/.test(ascii(text));
  }
  return isDated ? null : undefined;
}

/** A yellow box, enlarged or reduced to the size the OCR reads best; `complete` when no line is missing. */
async function readYellow(page, box, ocr) {
  const rows = textRows(page, box);
  const deal = dealFromDigits(rows.map((r) => ({ h: r.h, digits: r.h >= 16 ? rowGlyphs(page, box, r).map((g) => readDigit(g) || '?').join('') : '' })));
  const median = rows.map((r) => r.h).sort((a, b) => a - b)[Math.floor(rows.length / 2)] ?? 16;
  let best = null;
  for (const height of [36, 26, 50]) {
    const text = await ocr.block(await cut(page, box, 'onYellow', Math.min(4, height / median)));
    const lines = readLines(text);
    if (!best || lines > best.lines) best = { text, lines, deal, complete: Boolean(deal) || lines >= rows.length };
    if (best.complete) break;
  }
  return best;
}

function outline(group) {
  const parts = [...group.boxes, ...(group.price ? [group.price] : [])];
  const x = Math.min(...parts.map((b) => b.x));
  const y = Math.min(...parts.map((b) => b.y));
  return { x, y, w: Math.max(...parts.map(right)) - x, h: Math.max(...parts.map(bottom)) - y };
}

const inside = (b, box, slack = 4) => b.x >= box.x - slack && right(b) <= right(box) + slack && b.y >= box.y - slack && bottom(b) <= bottom(box) + slack;

/**
 * How well a block of words sits where the leaflet puts an offer's name: flush under the boxes, or to
 * their right starting near the top. 0 when it does not belong to them.
 */
export function placeScore(block, box, label) {
  const top = label ? label.y : box.y;
  const dy = block.y - (box.y + box.h);
  if (Math.abs(block.x - box.x) <= 16 && dy >= -4 && dy <= 60) return 100 - Math.max(0, dy) * 0.5;
  const dx = block.x - (box.x + box.w);
  if (dx >= 0 && dx <= 60 && block.y >= top - 80 && block.y <= box.y + box.h - 8) return 92 - dx * 0.4 - Math.abs(block.y - top) * 0.12;
  return 0;
}

/** Gives every group its words (`group.words`) and old price (`group.old`): the best-placed pairs first. */
async function matchWords(page, groups, found, ocr) {
  const taken = [...groups.map((g) => g.box), ...groups.flatMap((g) => (g.label ? [g.label] : [])), ...found.pairs.flatMap((p) => [p.label, p.value]), ...found.lowest.flatMap((p) => [p.label, p.value])];
  const blocks = textBlocks(page).filter((b) => b.w >= 46 && b.lines[0].size >= 9 && b.lines[0].size <= 40 && !taken.some((t) => inside(b, t)));
  const options = [];
  for (const group of groups) for (const block of blocks) {
    const score = placeScore(block, group.box, group.label);
    if (score > 0) options.push({ group, block, score });
  }
  const readings = new Map();
  await Promise.all([...new Set(options.map((o) => o.block))].map(async (block) => {
    const lines = await Promise.all(block.lines.slice(0, 9).map(async (l) => ({ ...(await ocr.line(await lineImage(page, l))), size: l.size, weight: l.weight })));
    // Below the name a speck of the picture may stand in line with it.
    while (lines.length > 1 && lines.at(-1).confidence < 45) lines.pop();
    readings.set(block, lines);
  }));
  const used = new Set();
  for (const { group, block } of options.sort((a, b) => b.score - a.score)) {
    if (group.words || used.has(block) || /^\W*limit/i.test(readings.get(block)[0].text)) continue;
    const lines = readings.get(block);
    const { name, small } = readBlock(lines);
    const bold = lines.slice(0, 1 + lines.findLastIndex((l) => name && l.weight >= lines[0].weight * 0.72));
    const confidence = bold.reduce((sum, l) => sum + l.confidence, 0) / (bold.length || 1);
    if (name.replace(/[^\p{L}]/gu, '').length < 4 || confidence < 62 || lines[0].confidence < 50 || DETAIL_RX.test(name) || /taniej|gratis|zakupie|supercena/i.test(name)) continue;
    used.add(block);
    const under = (p) => Math.abs(p.label.x - block.x) <= 14 && p.label.y >= block.y + block.lines[0].size && p.label.y - bottom(block) <= 62;
    const lowest = found.lowest.find(under);
    // With a lowest price printed, the old price stands right of it or under it.
    const beside = (p) => lowest && p.label.x >= lowest.label.x - 14 && p.label.x - lowest.label.x <= 200 && (
      (Math.abs(p.label.y - lowest.label.y) <= 6 && p.label.x > lowest.label.x + 20) ||
      (Math.abs(p.label.x - lowest.label.x) <= 14 && p.label.y - bottom(lowest.label) >= -4 && p.label.y - bottom(lowest.label) <= 24));
    const pair = found.pairs.find(under) ?? found.pairs.find(beside);
    const foot = Math.min(pair?.label.y ?? Infinity, lowest?.label.y ?? Infinity);
    // The unit price is printed too thin to be found letter by letter: read the strip it stands in.
    let unitText = small;
    if (!parseUnitPrice(small)) {
      const last = block.lines.at(-1);
      const strip = { x: block.x - 6, y: bottom(last) - 1, w: 230, h: Math.min(40, Math.max(14, foot < Infinity ? foot - bottom(last) : 26)) };
      unitText = tidyLine(await ocr.block(await cut(page, strip, block.ink === 'white' ? 'softWhite' : 'softDark', 3)));
    }
    group.words = { x: block.x, y: block.y, w: block.w, h: block.h };
    group.name = name;
    group.lines = lines;
    group.small = small;
    group.unitPrice = parseUnitPrice(unitText);
    group.pair = pair;
    group.old = pair ? await readOld(page, pair, ocr, 'onYellow') : [];
    group.lowest = lowest ? (await readOld(page, lowest, ocr, 'onRed'))[0]?.price ?? 0 : 0;
  }
  await findLimits(page, groups, blocks, ocr);
}

/** "Limit dzienny 6 szt. na kartę MB." stands apart from the name: under the old price or right of it. */
async function findLimits(page, groups, blocks, ocr) {
  await Promise.all(groups.filter((g) => g.words && !/limit/i.test(g.small)).map(async (g) => {
    const foot = Math.max(bottom(g.words), g.pair ? bottom(g.pair.label) : 0);
    const near = blocks.filter((b) => b.y >= bottom(g.words) - 4 && b.y <= foot + 46 && b.x >= g.words.x - 14 && b.x <= g.words.x + 190 && b.lines[0].size <= 15 && b.w >= 90 && b.w <= 330)
      .sort((a, b) => a.y - b.y || a.x - b.x).slice(0, 3);
    for (const b of near) {
      const { text } = await ocr.line(await lineImage(page, b.lines[0]));
      if (/^limit/i.test(text.trim())) {
        g.small += ` ${text}`;
        return;
      }
    }
  }));
}

/** The readings of an old-price pair at several sizes, without repeats: the numbers decide between them. */
async function readOld(page, pair, ocr, ink) {
  const label = await ocr.block(await cut(page, pair.label, ink, 3));
  const found = [];
  for (const scale of [4, 3, 2]) {
    const old = parseOldPrice(label, await ocr.block(await cut(page, pair.value, ink, scale)));
    if (old && !found.some((f) => f.price === old.price && f.unit?.price === old.unit?.price)) found.push(old);
  }
  return found;
}

/** "SUPERCENA" and "Zawsze niskie ceny" that promise no saving are what the shop always asks, no promotion. */
export function kindOf({ everyday, price, condition, percent, pair, lowest, loyalty }) {
  return everyday && price && condition.type === 'none' && !percent && !pair && !lowest && !loyalty ? 'regular' : 'promo';
}

async function readGroup(page, group, { ocr, texts }) {
  const read = group.boxes.map((b) => texts.get(b));
  const boxTexts = read.map((r) => r.text);
  const seen = boxTexts.map(flat).join(' | ');

  const inPrice = group.price ? await ocr.block(await cut(page, group.price, group.ink === 'red' ? 'onYellow' : 'onRed', 2)) : '';
  const deal = read.find((r) => r.deal)?.deal;
  let condition = deal ?? parseCondition(boxTexts);
  if (!condition) return { why: 'condition not understood', seen };
  // The note under the deal repeats it: "Drugi tańszy produkt za 5 zł".
  const noted = deal && parseCondition(read.filter((r) => !r.deal).map((r) => r.text));
  if (noted && noted.type === deal.type && JSON.stringify(noted) !== JSON.stringify(deal)) return { why: 'the deal and its note differ', seen };
  // A line the OCR passed over ("DRUGI" above "60% TANIEJ") would change the deal, unless the note
  // under it says the same in full.
  if (read.some((r) => !r.complete)) {
    const note = read.find((r) => r.complete && /tansz/.test(ascii(r.text)));
    if (!note || condition.type === 'none') return { why: 'a line of the condition was not read', seen };
  }
  const each = /ka[zż]d[aey]\s*z\s*(\d{1,2})/i.exec(flat(inPrice));
  if (each) {
    const qty = Number(each[1]);
    if (condition.type === 'none') condition = { type: 'min_qty', qty };
    else if (condition.type.startsWith('second') ? qty !== 2 : condition.qty !== qty) return { why: 'the boxes name two quantities', seen: `${seen} | ${flat(inPrice)}` };
  } else if (/ka[zż]d/i.test(inPrice) && condition.type === 'none') return { why: 'quantity not read', seen: `${seen} | ${flat(inPrice)}` };

  let price = 0;
  if (group.price) {
    const glyphs = priceGlyphs(page, group.price, group.ink);
    const whole = glyphs?.whole.map(readDigit) ?? [];
    const grosze = glyphs?.grosze.map(readDigit) ?? [];
    if (!glyphs || [...whole, ...grosze].includes('')) return { why: 'price not read', seen: `${group.name ?? ''} ${seen}` };
    price = Number(`${whole.join('')}.${grosze.join('') || '00'}`);
  }
  const { name, small, unitPrice } = group;
  if (!name) return { why: 'no name found', seen: `${seen} ${price}` };
  // "na wagę", "Wędlin", "z migdałami": the end of a name whose beginning was not found.
  if (/^\p{Ll}/u.test(name) || (!/[\s,]/.test(name) && name.length < 7 && !small)) return { why: 'the name is cut short', seen: name };

  const kinds = kindsOf(small);
  // "Napój gazowany, 2 l" is somebody's: the brands stand among the kinds, or the offer says nothing.
  const vague = saysLittle({ name });
  const whose = vague ? brandsIn(kinds) : [];
  if (vague && !whose.length) return { why: 'the name does not say what it is', seen: name };

  const percent = condition.type === 'none' || condition.type === 'min_qty' ? parsePercent(seen) : 0;
  let per = /\/\s*(kg|100\s*g)/i.exec(flat(inPrice))?.[1];
  if (!per && price && !packsFromText(name).length) {
    // "/100 g" is the smallest print of the box: once more, alone and larger.
    const box = group.price;
    const strip = { x: box.x + Math.round(box.w * 0.3), y: box.y + Math.round(box.h * 0.76), w: Math.round(box.w * 0.68), h: Math.round(box.h * 0.22) };
    per = /(?:^|[/|lI1\s])(kg|100\s*g)\b/i.exec(flat(await ocr.block(await cut(page, strip, group.ink === 'red' ? 'onYellow' : 'onRed', 4))))?.[1];
  }
  const perPrinted = priceUnitOf(`/${per ?? 'x'}`) ?? group.old.find((o) => o.per)?.per ?? null;
  const packs = perPrinted ? [] : packsFromText(name).length ? packsFromText(name) : packsFromText(small.replace(/limit.*$/i, '').replace(/\d+[.,]\d{2}\s*(z[łl])?\s*\/.*$/i, ''));

  // Of the readings of the old price, the one the other numbers bear out.
  const numbers = { price, single: 0, percent, condition, packs, unitPrice };
  const tries = group.old.map((old) => ({ old, verdict: checkNumbers({ ...numbers, single: old.price, singleUnit: old.unit }) }));
  let chosen = tries.find((t) => t.verdict === 'proved') ?? tries.find((t) => t.verdict === 'single' && t.old.sure);
  let verdict = chosen?.verdict;
  if (!chosen) {
    // The deal stands without its old price only when the unit price proves it.
    verdict = checkNumbers(numbers);
    if (verdict === 'contradicted') return { why: 'the numbers contradict each other', seen: `${name}: ${JSON.stringify(numbers)}` };
    if (group.pair && verdict !== 'proved') return { why: group.old.length ? 'old price not certain' : 'old price not read', seen: `${name} ${JSON.stringify(group.old)}` };
  }
  const single = chosen?.old.price ?? 0;
  const pack = perPrinted ?? (packs.length ? null : packFromUnitPrice(price, unitPrice)) ?? packs.find((p) => unitPrice && agreesWithUnitPrice(price, p, unitPrice.price, unitPrice.per)) ?? (packs.length === 1 ? packs[0] : null);

  const limit = /limit[^\d]{0,30}(\d{1,2})\s*(szt|opak|2pak)/i.exec(small);
  return {
    name: vague ? `${finishName(name)}: ${whose.join(', ')}` : finishName(name),
    pack,
    price,
    singlePrice: single,
    lowest30: group.lowest >= price ? group.lowest : 0,
    percent,
    condition,
    kind: kindOf({ ...group, price, condition, percent }),
    loyalty: group.loyalty || (/kart[eęa]\s*mb|konto\s*mb/i.test(small) ? 'card' : ''),
    limit: limit ? Number(limit[1]) : 0,
    words: group.words,
    kinds,
  };
}

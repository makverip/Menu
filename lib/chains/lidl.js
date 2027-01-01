// Lidl's leaflets read off lidl.pl: the list page names them, the flyer service gives each one's dates
// and PDF, and the text of the PDF gives the prices.
//
// `pdftotext -raw` keeps a product's description together but puts the price tags elsewhere on the
// page, so nothing is paired by position. A tag belongs to a description only when the numbers prove
// it: the crossed-out price is the description's old price and the tag's price over the pack is the
// printed price per kilo or litre. Whatever cannot be proven is left out.
//
// The tags come in two hands. The price cuts of the everyday leaflets give each number a line of its own
// ("8,49", "Nowa cena", "regularna", "9,99*"). The weekly leaflets run a tag's two prices together, and
// there the star stands by the price that has a footnote: "8,9914,99*" is a cut from 14,99 to 8,99, while
// "5,65*6,29" is 5,65 a piece when several are bought, as the footnote under the product says.

import { execFile } from 'node:child_process';
import { mkdtemp, rm, writeFile } from 'node:fs/promises';
import { get } from 'node:https';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { promisify } from 'node:util';

import { fetchBytes, fetchText } from './http.js';
import { agreesWithUnitPrice, cleanOffer, packsFromText, warsawDay } from './offer.js';

export const LIDL_LIST_URL = 'https://www.lidl.pl/c/nasze-gazetki/s10008614';
const FLYER_URL = 'https://endpoints.leaflets.schwarz/v4/flyer';
const LEAFLET_URL = 'https://www.lidl.pl/l/pl/gazetki';
/** A stop for related leaflets that point at each other without end. */
const MAX_FLYERS = 20;

/* ---------- the lines of a page ---------- */

/** Slogans, footnotes and legal text: never part of a product's name. */
const NOISE_RX = /^(?:Co to jest|uzupełnienie klasycznej|jednak, czy|Lista produktów|i u asystenta|Sprzedaż produktów|Więcej |Rewolucja|cenowa|Każdego dnia|także|bez promocji|Na etykietach|Logo |nasze |niższych|niskich|w jeszcze|Produkty |cenach|Sprawdź|ceny(?!\p{L})|Twoje$|niskie(?!\p{L})|R \d{1,2}\/\d\d|\*\*|Dostępność|Chronić|Znaki |Szczegół|Grafika|Od |Tylko |Cena za|Supercena$|Nowość$|Premiera$|Szukaj$|na standzie|[Ww] Lidlu$|Produkt$|mrożony$|chłodzony$|Aktywuj kupon|i zeskanuj|Zeskanuj aplikację|przy zakupie \d+$|Limit|Oficjalny dostawca|świeżych warzyw i owoców$|dla Reprezentacji|Cena poza promocją$|To wychodzi|za (?:sztukę|opakowanie)$)/u;
const BRAND_RX = /^(?=(?:.*\p{Lu}){2})[\p{Lu}\d '’&.!-]+$/u;
const NOT_A_BRAND_RX = /^(?:XXL|XL|XS|BIO|HL|CHOG|UHT|PDO|DOP|IGP)$/;
const PACK_LINE_RX = /^(?:\d{1,2}\s*[x×]\s*)?\d{1,4}(?:[.,]\d{1,3})?\s*(?:kg|dag|g|ml|l|L|szt\.|rolka|rolki|rolek|zestaw)(?:\s*[/,+].*)?$/;
const UNIT_LINE_RX = /^\d{1,3}\s*(?:kg|g|ml|l|L|szt\.?|rolka)\s*=\s*\d{1,4},\d\d/;
const UNITS_RX = /(\d{1,3})\s*(kg|g|ml|l|L|szt|rolka)\.?\s*=\s*(\d{1,4},\d\d)((?:\s*\/\s*\d{1,4},\d\d)*)/g;
const OLD_START_RX = /^(?:\*\s*(?:stara cena|najniższa cena|cena przed)|najniższa cena\s*(?:$|z 30 dni)|cena przed obniżką|cena poza promocją:)/i;
const OLD_PACK_RX = /(\d{1,4},\d\d)\s*\/\s*(?:opak|but|szt|pusz|zest|karton|słoik|kubek)/;
const OLD_100_RX = /(\d{1,4},\d\d)\s*\/\s*100\s*(?:g|ml)(?!\p{L})/u;
const OLD_PACK_LINE_RX = /^\d{1,4},\d\d\s*\/\s*(?:100\s*)?\p{L}+\.?,?/u;
/** The old price's words broken over the next lines: "obniżką/cena poza promocją:", "promocją: 4,99/opak.". */
const OLD_MORE_RX = /^(?:z 30 dni|przed obniżką|obniżką|cena poza|poza promocją|promocją)/i;
/** The footnotes under an old price: how many to buy, the limit, the app. */
const TERMS_RX = /^(?:\*?\s*cena za 1 |przy zakupie(?:$| \d+ \p{L})|lub wielokrotno|wielokrotno|Limit|Szczegóły promocji|promocji dostępne|dostępne w aplikacji|w aplikacji|Promocja nie|promocjami|\d{1,2} \p{L}+\.(?:$|:| lub wielokrotno))/iu;
const SEVERAL_RX = /cena za 1 \p{L}+\.? przy zakupie (\d{1,2})(?!\d)(?: \p{L}+\.?)?(?: lub wielokrotności (\d{1,2}) \p{L}+\.?)?(?:\s*:\s*(\d{1,3},\d\d)\s*\/)?/iu;
const LIMIT_RX = /Limit:\s*(\d{1,2})\s*(?:opak|szt|but|pusz)\.(?!\s*gratis)/i;
const PRICE = '\\d{1,3},\\d\\d';
/** Two prices run together, and which of them has the star. */
const GLUED_RX = new RegExp(`^(${PRICE})(\\*{0,2})(${PRICE})(\\*{0,2})$`);
const TOKEN = `(?:${PRICE}\\*{0,2}(?:${PRICE}\\*{0,2})?|-\\d{1,2}%)`;
const TAG_LINE_RX = new RegExp(`^${TOKEN}(?:\\s+${TOKEN})*$`);
/** A price tag with the next product's brand on its line: "-23% DESKA SERÓW". */
const TAG_THEN_WORDS_RX = new RegExp(`^(${TOKEN})\\s+(\\p{Lu}{2}.*)$`, 'u');
/** What stands under a price that is simply the price; there the size may be said again. */
const PLAIN_LABEL_RX = /^(?:Supercena|Nowość|Premiera|Aż \d.*)$/;
const ALCOHOL_RX = /(?<!\p{L})(?:piwo|piwa|wino|wina|wódka|whisky|whiskey|likier|szampan|prosecco|nalewka|rum|gin|cydr|brandy|koniak|aperitif|tyskie|żubr|perła|argus|namysłów|perlenbacher|desperados|corona extra|1664 blanc|żywiec|warka|heineken|carlsberg)(?!\p{L})/iu;
/** The heading of a page of beers or wines, whose names alone do not say what they are. */
const ALCOHOL_PAGE_RX = /^(?:Piwa|Wina|Alkohole|Piwa i wina|Wina i alkohole)$/mu;
/** Deals that hang on a coupon or a number of packs: unless a footnote says whose they are, they could be anyone's. */
const STRINGS_RX = /Lidl\s*Plus|kupon|gratis|(?<!\p{L})drug[ia](?!\p{L})|przy zakupie|\d\s*\+\s*\d\s*(?:$|gratis)/imu;

const num = (text) => Number(String(text).replace(',', '.'));
const FACTORS = { kg: [1000, 'g'], g: [1, 'g'], l: [1000, 'ml'], ml: [1, 'ml'], szt: [1, 'pcs'], rolka: [1, 'pcs'] };

/** "1 kg = 14,26/1 L = 15,12" → each price per unit the line states. */
function unitPrices(text) {
  return [...String(text).matchAll(UNITS_RX)].flatMap((m) => {
    const [factor, unit] = FACTORS[m[2].toLowerCase()];
    const per = { qty: Number(m[1]) * factor, unit };
    return [m[3], ...(m[4].match(/\d{1,4},\d\d/g) ?? [])].map((value) => ({ per, value: num(value) }));
  });
}

/**
 * The page's price tags apart from its other lines. A tag with a crossed-out ("starred") price is a
 * cut; one "Cena regularna" says of each remaining price that it is the everyday one.
 * `several` are the prices for one of several packs, `starred` every price with a star, `plain` those
 * labelled as simply the price.
 */
function readTags(lines) {
  const cuts = [];
  const bare = [];
  const several = [];
  const starred = [];
  const plain = [];
  const rest = [];
  const taken = new Set();
  let tag = {};
  let marks = 0;
  const shelve = () => {
    if (tag.price !== undefined) bare.push(tag.price);
    tag = {};
  };
  const close = () => {
    if (tag.price === undefined || tag.old === undefined) return;
    cuts.push(tag);
    tag = {};
  };

  /** Two prices run together prove each other: the percentage is theirs only when it follows and fits. */
  const readGlued = ([, first, firstStar, second, secondStar], at) => {
    const pair = firstStar ? { price: num(first), old: num(second) } : { price: num(first), old: num(second), glued: true };
    if (!firstStar === !secondStar || pair.price >= pair.old) return;
    for (let i = at + 1; i <= at + 4 && i < lines.length && !/^\d{1,3},\d\d/.test(lines[i]); i += 1) {
      const percent = /^-(\d{1,2})%$/.exec(lines[i]);
      if (!percent) continue;
      if (percentFits({ ...pair, percent: Number(percent[1]) }, pair.old)) {
        pair.percent = Number(percent[1]);
        taken.add(i);
      }
      break;
    }
    (firstStar ? several : cuts).push(pair);
  };

  for (let i = 0; i < lines.length; i += 1) {
    const line = lines[i];
    const next = lines[i + 1] ?? '';
    if (taken.has(i)) continue;
    if (TAG_LINE_RX.test(line)) {
      if (new RegExp(`^${PRICE}$`).test(line) && (PLAIN_LABEL_RX.test(next) || (PACK_LINE_RX.test(next) && lines.indexOf(next) < i))) {
        shelve();
        plain.push(num(line));
        i += 1;
        continue;
      }
      for (const token of line.split(/\s+/)) {
        const glued = GLUED_RX.exec(token);
        for (const m of token.matchAll(new RegExp(`(${PRICE})\\*`, 'g'))) starred.push(num(m[1]));
        if (glued) readGlued(glued, i);
        else if (token.endsWith('%')) tag.percent = Number(token.slice(1, -1));
        else if (token.endsWith('*')) {
          tag.old = num(token.replace(/\*+$/, ''));
          close();
        } else {
          if (tag.price !== undefined) shelve();
          tag.price = num(token);
          close();
        }
      }
    } else if (/^Nowa cena(?: regularna)?$/i.test(line)) {
      tag.nowa = true;
      if (/^regularna$/i.test(next)) i += 1;
    } else if (/^Cena regularna$/i.test(line) || (/^Cena$/i.test(line) && /^regularna$/i.test(next))) {
      marks += 1;
      shelve();
      if (/^regularna$/i.test(next)) i += 1;
    } else if (!/^Taniej$/i.test(line)) {
      rest.push(line);
    }
  }
  shelve();
  // A price nobody called regular (a coupon's, a comparison's) makes every bare price doubtful.
  return { cuts, regulars: marks > 0 && marks === bare.length ? bare : [], bare, several, starred, plain, rest };
}

/** "* stara cena … przed obniżką: 9,99/opak., 1 kg = 33,30", however many lines it was broken into. */
function readOldPrice(lines, start) {
  const taken = [lines[start]];
  let i = start;
  while (!/obniżką|poza promocją/i.test(taken.join(' ')) && i + 1 < lines.length && i - start < 4) taken.push(lines[(i += 1)]);
  while (i + 1 < lines.length && (OLD_PACK_LINE_RX.test(lines[i + 1]) || UNIT_LINE_RX.test(lines[i + 1]) || OLD_MORE_RX.test(lines[i + 1]))) taken.push(lines[(i += 1)]);
  const text = taken.join(' ').replace(/\s+/g, ' ');
  const opak = OLD_PACK_RX.exec(text);
  const per100 = OLD_100_RX.exec(text);

  const footnotes = [];
  while (i + 1 < lines.length && (TERMS_RX.test(lines[i + 1]) || (footnotes.length && /^\d{1,3},\d\d\s*\/\s*\p{L}/u.test(lines[i + 1])))) footnotes.push(lines[(i += 1)]);
  const old = { text, pack: opak ? num(opak[1]) : null, per100: per100 ? num(per100[1]) : null, units: unitPrices(text) };
  return { old, terms: readTerms(footnotes.join(' ').replace(/\s+/g, ' ')), end: i };
}

/** What the footnotes ask of the customer. `qty` is null when a number of packs is asked but not understood. */
function readTerms(text) {
  const several = SEVERAL_RX.exec(text);
  const qty = several && (several[2] === undefined || several[2] === several[1]) ? Number(several[1]) : null;
  return {
    asksSeveral: /przy zakupie|wielokrotno/i.test(text),
    qty,
    price: several?.[3] ? num(several[3]) : null,
    units: several?.[3] ? unitPrices(text) : [],
    loyalty: /kupon/i.test(text) ? 'coupon' : /Lidl\s*Plus|aplikacj/i.test(text) ? 'app' : '',
    limit: Number(LIMIT_RX.exec(text)?.[1] ?? 0),
  };
}

const NO_TERMS = readTerms('');

/** The product descriptions of a page: a brand, name lines, the pack, the unit price, the old price. */
function readBlocks(lines) {
  const blocks = [];
  let buffer = [];
  let block = null;
  for (let i = 0; i < lines.length; i += 1) {
    const line = lines[i];
    if (NOISE_RX.test(line)) buffer = [];
    else if (BRAND_RX.test(line) && !NOT_A_BRAND_RX.test(line)) {
      // A long brand takes two lines: "LET’S HAVE", "A PARTY!".
      buffer = buffer.length === 1 && BRAND_RX.test(buffer[0]) && lines[i - 1] === buffer[0] ? [`${buffer[0]} ${line}`] : [line];
    }
    else if (PACK_LINE_RX.test(line) && !UNIT_LINE_RX.test(line)) {
      if (block && !buffer.length && !block.units.length && !block.old) block.packLines.push(line);
      else {
        block = { ...readName(buffer), packLines: [line], units: [], old: null, terms: NO_TERMS };
        blocks.push(block);
      }
      buffer = [];
    } else if (UNIT_LINE_RX.test(line)) {
      block?.units.push(...unitPrices(line));
      buffer = [];
    } else if (OLD_START_RX.test(line)) {
      const read = readOldPrice(lines, i);
      if (block && !block.old) Object.assign(block, { old: read.old, terms: read.terms });
      i = read.end;
      buffer = [];
    } else if (/^\+\s*kaucj/i.test(line)) buffer = [];
    else buffer.push(line);
  }
  return blocks.filter((b) => b.words);
}

const titleCase = (text) => text.toLowerCase().replace(/(^|[\s'’.-])(\p{Ll})/gu, (_, gap, letter) => gap + letter.toUpperCase());

function readName(buffer) {
  const branded = buffer.length && BRAND_RX.test(buffer[0]) && !NOT_A_BRAND_RX.test(buffer[0]);
  const lines = branded ? buffer.slice(1) : buffer.slice(Math.max(0, buffer.findIndex((l) => /^\p{Lu}/u.test(l))));
  const words = lines
    .join(' ')
    .replace(/\*+|(?<!\p{L})r[óź][żz]ne rodzaje/giu, '')
    .replace(/\s+/g, ' ')
    .replace(/[\s,]+$/, '')
    .trim();
  // A name starts with a capital; anything else is the tail of the product before.
  return { brand: branded ? titleCase(buffer[0]) : '', words: /^\p{Lu}/u.test(words) ? words : '' };
}

/* ---------- pairing ---------- */

const NO_TAG = 'no price tag agrees';

const same = (a, b) => Math.abs(a - b) < 0.005;

/** Whether every printed unit price comes out of `price` over one of the pack sizes. */
const proves = (price, packs, units) =>
  units.length > 0 && units.every(({ per, value }) => packs.some((pack) => agreesWithUnitPrice(price, pack, value, per)));

/** A long list of dishes is cut before an "lub …", so that the brand and size still fit the name. */
function shorten(words, room) {
  if (words.length <= room) return words;
  const head = words.slice(0, room + 1);
  const cut = head.lastIndexOf(' lub ');
  return head.slice(0, cut > 20 ? cut : head.lastIndexOf(' ')).replace(/(?:\s+(?:i|z|ze|lub|w|na|do))?[\s,:]*$/, '');
}

function describe(block) {
  const packs = packsFromText(block.packLines.join(', '));
  const one = block.packLines.length === 1 && (packs.length === 1 || /^1 rolka$/.test(block.packLines[0]));
  const pack = packs.length === 1 ? packs[0] : one && !packs.length ? { qty: 1, unit: 'pcs' } : null;
  const end = [block.brand, one ? block.packLines[0].replace(/[\s,]+$/, '') : ''].filter(Boolean).join(' ');
  const name = [shorten(block.words, 119 - end.length), end].filter(Boolean).join(' ');
  // "1 L" and "1 kg" packs print no unit price: their old price per litre is the old price of the pack.
  const perOne = block.old?.units.length === 1 ? block.old.units[0] : null;
  const perWhole =
    !!perOne && !block.units.length && block.old.pack === null && pack?.qty === 1000 && perOne.per.qty === 1000 && perOne.per.unit === pack.unit;
  const perPack = block.old?.pack ?? (pack?.qty === 100 ? block.old?.per100 : null) ?? null;
  // A piece and 100 g print none either, for the price itself says it.
  const oneUnit = perWhole || (perPack !== null && !block.units.length && !block.old.units.length && (pack?.qty === 100 || (pack?.unit === 'pcs' && pack.qty === 1)));
  return { ...block, packs, pack, name, oneUnit, oldPrice: perWhole ? perOne.value : perPack };
}

const percentFits = (tag, old) => tag.percent === undefined || Math.abs(Math.round((1 - tag.price / old) * 100) - tag.percent) <= 1;

/**
 * Whether a coupon or a multi-buy on the page could be a product's that does not say so. It cannot when
 * every footnote on the page belongs to a product and no tag asks for more than the footnotes do.
 */
function hasStrayDeals(text, described) {
  if (!STRINGS_RX.test(text)) return false;
  const count = (rx) => (text.match(rx) ?? []).length;
  const loyal = described.filter((b) => b.terms.loyalty).length;
  const several = described.filter((b) => b.terms.asksSeveral).length;
  const isLoyalKnown = count(/Szczegóły\s+promocji/g) === loyal && count(/Aktywuj\s+kupon|Zeskanuj\s+aplikację/g) <= loyal;
  const isSeveralKnown = count(/cena\s+za\s+1\s/gi) === several && count(/^przy zakupie \d+$/gm) <= several;
  const isFreeKnown = count(/gratis\s+na/g) >= count(/\d\s*\+\s*\d\s*gratis/g);
  return !(loyal + several && isLoyalKnown && isSeveralKnown && isFreeKnown && !/(?<!\p{L})drug[ia](?!\p{L})/iu.test(text));
}

const lowestOf = (block) => (/najniższa cena z 30 dni/i.test(block.old.text) ? block.oldPrice : 0);

/** One pack's price when several are bought. The footnote under the product says how many. */
function pairSeveral(block, described, tags) {
  const { oldPrice, terms } = block;
  if (oldPrice === null) return { why: 'no old price per pack' };
  if (terms.qty === null) return { why: 'the number of packs to buy is not clear' };
  if (block.old.units.length && !proves(oldPrice, block.packs, block.old.units)) return { why: 'the old price and its unit price disagree' };
  let prices;
  if (terms.price !== null) {
    // The footnote names the price itself; the tag must show it too.
    if (terms.units.length && !proves(terms.price, block.packs, terms.units)) return { why: 'the price and its unit price disagree' };
    prices = [...tags.plain, ...tags.bare].filter((price) => same(price, terms.price));
  } else if (block.units.length) {
    prices = tags.starred.filter((price) => proves(price, block.packs, block.units));
  } else if (block.oneUnit) {
    prices = tags.several.filter((t) => same(t.old, oldPrice)).map((t) => t.price);
    if (prices.length < described.filter((b) => b.terms.asksSeveral && b.oldPrice !== null && same(b.oldPrice, oldPrice)).length) {
      return { why: 'fewer tags than products with this old price' };
    }
  } else return { why: 'no unit price to prove the price by' };
  if (!prices.length) return { why: NO_TAG };
  if (prices.some((price) => !same(price, prices[0]))) return { why: 'several price tags could be its own' };
  const price = prices[0];
  if (price >= oldPrice) return { why: 'the tag does not add up' };
  return { offer: { price, singlePrice: oldPrice, lowest30: lowestOf(block), percent: 0, kind: 'promo', condition: { type: 'min_qty', qty: terms.qty } } };
}

function pairCut(block, described, tags, page) {
  const { oldPrice } = block;
  if (oldPrice === null) return { why: 'no old price per pack' };
  if (block.old.units.length && !block.oneUnit && !proves(oldPrice, block.packs, block.old.units)) {
    return { why: 'the old price and its unit price disagree' };
  }
  let candidates = tags.cuts.filter((t) => same(t.old, oldPrice));
  if (block.oneUnit) {
    // Nothing but the old price ties them: every such tag must say the same, and none may be missing.
    if (candidates.length < described.filter((b) => !b.terms.asksSeveral && b.oldPrice !== null && same(b.oldPrice, oldPrice)).length) {
      return { why: 'fewer tags than products with this old price' };
    }
  } else {
    if (!block.units.length) return { why: 'no unit price to prove the price by' };
    candidates = candidates.filter((t) => proves(t.price, block.packs, block.units));
  }
  if (!candidates.length) return { why: NO_TAG };
  if (candidates.some((t) => !same(t.price, candidates[0].price))) return { why: 'several price tags could be its own' };
  const tag = candidates.find((t) => t.nowa) ?? candidates[0];
  if (tag.price >= oldPrice || !percentFits(tag, oldPrice)) return { why: 'the tag does not add up' };

  const lowest30 = lowestOf(block);
  if (tag.nowa) return { offer: { price: tag.price, singlePrice: 0, lowest30, percent: 0, kind: 'regular' } };
  // A promotion only when nothing on the page speaks of a new regular price.
  const promo = (tag.percent !== undefined || tag.glued) && /przed\s+obniżką/i.test(block.old.text) && !/cena regularna/i.test(block.old.text) && !page.newPrices;
  if (!promo) return { why: 'unclear whether it is a promotion' };
  if (page.strays && !block.terms.loyalty) return { why: 'a coupon or a multi-buy on the page' };
  return { offer: { price: tag.price, singlePrice: oldPrice, lowest30, percent: tag.percent ?? 0, kind: 'promo' } };
}

function pairRegular(block, tags, page) {
  // A price labelled as simply the price hangs on nothing, whatever else the page has.
  const plain = tags.plain.filter((price) => proves(price, block.packs, block.units));
  if (plain.length && plain.every((price) => same(price, plain[0]))) {
    return { offer: { price: plain[0], singlePrice: 0, lowest30: 0, percent: 0, kind: 'regular' } };
  }
  const candidates = tags.regulars.filter((price) => proves(price, block.packs, block.units));
  if (!candidates.length) return { why: block.units.length ? NO_TAG : 'no unit price to prove the price by' };
  if (candidates.some((price) => !same(price, candidates[0]))) return { why: 'several price tags could be its own' };
  if (page.strays) return { why: 'a coupon or a multi-buy on the page' };
  return { offer: { price: candidates[0], singlePrice: 0, lowest30: 0, percent: 0, kind: 'regular' } };
}

/* ---------- dates ---------- */

const WEEKDAY = '(?:pon\\.|wt\\.|śr\\.|czw\\.|pt\\.|sob\\.|niedz\\.|poniedziałku|wtorku|środy|czwartku|piątku|soboty|niedzieli|poniedziałek|wtorek|środę|czwartek|piątek|sobotę|niedzielę)';
const FROM_RX = new RegExp(`(?<!\\p{L})od\\s+${WEEKDAY},?\\s*(\\d{1,2})\\.(\\d{2})`, 'giu');
const TO_RX = new RegExp(`(?<!\\p{L})do\\s+(?:${WEEKDAY},?\\s*)?(\\d{1,2})\\.(\\d{2})`, 'giu');
const ONLY_RX = new RegExp(`(?<!\\p{L})(?:tylko\\s+)?w(?:e)?\\s+${WEEKDAY},?\\s*(\\d{1,2})\\.(\\d{2})`, 'giu');

/** "Od środy, 30.12 do 31.12" set in a font whose letters and digits the PDF does not name: "d d . d .". */
const LOST_DAYS_RX = /^d(?: \p{Ll}*)* ?\. d \.$/mu;

/** "29.12" as the day nearest the leaflet's first one. */
function dayNear(day, month, anchor) {
  const year = Number(anchor.slice(0, 4));
  const at = Date.parse(anchor);
  return [year - 1, year, year + 1]
    .map((y) => `${y}-${month.padStart(2, '0')}-${day.padStart(2, '0')}`)
    .filter((d) => !Number.isNaN(Date.parse(d)))
    .sort((a, b) => Math.abs(Date.parse(a) - at) - Math.abs(Date.parse(b) - at))[0];
}

/** A page's own days inside the leaflet's; with several, the narrowest, so no price is shown too early. */
function pageDays(text, leaflet) {
  const days = (rx) => [...text.matchAll(rx)].map((m) => dayNear(m[1], m[2], leaflet.from)).filter(Boolean);
  const only = days(ONLY_RX);
  const from = [leaflet.from, ...days(FROM_RX), ...only].sort().at(-1);
  const to = [leaflet.to, ...days(TO_RX), ...only].sort()[0];
  return { from, to };
}

/**
 * The offers in the text of one leaflet's PDF, pages separated by form feeds.
 * `notes` collects what was left out as `{page, name, why}`.
 *
 * @param {string} rawText `pdftotext -raw -enc UTF-8`
 * @param {{id:string, name:string, url:string, from:string, to:string}} leaflet
 * @returns {(import('./offer.js').ChainOffer & {brand:string, picture:null})[]}
 */
export function parseLidlPages(rawText, leaflet, notes = []) {
  const found = new Map();
  const disputed = new Set();
  String(rawText).split('\f').forEach((text, index) => {
    // A comparison with another shop states no offer.
    if (/Biedron/i.test(text)) return;
    const lines = text
      .split('\n')
      .map((l) => l.trim().replace(/^(?:ceny|Twoje|niskie)\s+(?=\p{Lu}{2})/u, ''))
      .flatMap((l) => TAG_THEN_WORDS_RX.exec(l)?.slice(1) ?? [l])
      .filter(Boolean);
    const tags = readTags(lines);
    const described = readBlocks(tags.rest).map(describe);
    const page = { strays: hasStrayDeals(text, described), newPrices: /Nowa cena/i.test(text) };
    const { from, to } = pageDays(text, leaflet);
    const isAlcohol = ALCOHOL_PAGE_RX.test(text);
    const areDaysLost = LOST_DAYS_RX.test(text);

    for (const block of described) {
      const note = (why) => notes.push({ page: index + 1, name: block.name, why });
      if (isAlcohol || ALCOHOL_RX.test(block.name)) {
        note('alcohol');
        continue;
      }
      const paired = block.terms.asksSeveral ? pairSeveral(block, described, tags) : block.old ? pairCut(block, described, tags, page) : pairRegular(block, tags, page);
      if (!paired.offer) {
        note(paired.why);
        continue;
      }
      // The leaflet's own days would show a two-day price for the whole week.
      if (areDaysLost) {
        note('the days of the page cannot be read');
        continue;
      }
      const offer = cleanOffer({
        storeId: 'lidl',
        name: block.name,
        pack: block.pack,
        condition: { type: 'none' },
        ...paired.offer,
        loyalty: block.terms.loyalty,
        limit: block.terms.limit,
        from,
        to,
        leaflet: { id: leaflet.id, name: leaflet.name, url: leaflet.url, page: index + 1 },
        source: 'pdf',
        brand: block.brand,
      });
      if (!offer) {
        note('refused by the offer checks');
        continue;
      }
      const key = `${offer.name}|${offer.from}`;
      const before = found.get(key);
      if (!before) found.set(key, offer);
      else if (!same(before.price, offer.price)) disputed.add(key);
    }
  });
  for (const key of disputed) {
    notes.push({ page: found.get(key).leaflet.page, name: found.get(key).name, why: 'two prices in one leaflet' });
    found.delete(key);
  }
  return [...found.values()];
}

/* ---------- reading the site ---------- */

/**
 * The list page answers with a 21 KB Content-Security-Policy header, and Node's `fetch` gives up past
 * 16 KB. This is the little of `fetch` that http.js uses, with more room for headers. It is asked once
 * a run, so it needs no pause of its own.
 */
function fetchWithLongHeaders(url, { headers, signal }, redirects = 3) {
  return new Promise((resolve, reject) => {
    get(url, { headers, signal, maxHeaderSize: 64 * 1024 }, (res) => {
      const { statusCode: status, headers: answer } = res;
      if (status >= 300 && status < 400 && answer.location && redirects > 0) {
        res.resume();
        resolve(fetchWithLongHeaders(new URL(answer.location, url).href, { headers, signal }, redirects - 1));
        return;
      }
      const chunks = [];
      res.on('data', (chunk) => chunks.push(chunk));
      res.on('error', reject);
      res.on('end', () => resolve({ ok: status >= 200 && status < 300, status, arrayBuffer: async () => Buffer.concat(chunks) }));
    }).on('error', reject);
  });
}

/**
 * Throws unless `pdftotext` is xpdf's. Poppler has a program of the same name whose `-raw` glues words
 * together and tears the price tags apart, so that nearly every product is lost without an error.
 */
export async function requireXpdf(run = execFile) {
  // xpdf ends `-v` with code 99, so only what it prints counts.
  const said = await new Promise((resolve) => {
    run('pdftotext', ['-v'], { encoding: 'utf8', timeout: 20_000 }, (error, stdout, stderr) => resolve(`${stdout ?? ''}${stderr ?? ''}` || error?.message || ''));
  });
  if (!/xpdfreader\.com/i.test(said)) throw new Error(`Lidl: pdftotext of xpdf is needed, found: ${said.split('\n')[0].trim() || 'nothing'}`);
}

/** Downloads the PDF and returns its text; needs the `pdftotext` program of xpdf. */
export async function pdfToTextWithXpdf(url, { fetchImpl = fetch } = {}) {
  await requireXpdf();
  const bytes = await fetchBytes(url, { fetchImpl, timeoutMs: 180_000 });
  const folder = await mkdtemp(join(tmpdir(), 'lidl-'));
  const file = join(folder, 'leaflet.pdf');
  try {
    await writeFile(file, bytes);
    const { stdout } = await promisify(execFile)('pdftotext', ['-raw', '-enc', 'UTF-8', file, '-'], {
      encoding: 'utf8',
      maxBuffer: 64 * 1024 * 1024,
      timeout: 120_000,
    });
    return stdout;
  } finally {
    await rm(folder, { recursive: true, force: true });
  }
}

const aboutAlcohol = (...texts) => /alkohol|(?<!\p{L})(?:win|wina|wino|piw|piwa)(?!\p{L})/iu.test(texts.filter(Boolean).join(' '));

/** The leaflets of the list page and of their "related" shelves, without alcohol and ended ones. */
async function readFlyers(today, fetchImpl) {
  const html = await fetchText(LIDL_LIST_URL, { fetchImpl: fetchImpl === fetch ? fetchWithLongHeaders : fetchImpl });
  const listed = [...new Set([...html.matchAll(/\/l\/pl\/gazetki\/([\w-]+)\//g)].map((m) => m[1]))];
  if (!listed.length) throw new Error('Lidl: the list of leaflets names none');

  const queue = listed.filter((slug) => !aboutAlcohol(slug));
  const seen = new Set(queue);
  const flyers = [];
  for (let i = 0; i < queue.length && i < MAX_FLYERS; i += 1) {
    const url = `${FLYER_URL}?flyer_identifier=${encodeURIComponent(queue[i])}&region_id=0`;
    let text;
    try {
      text = await fetchText(url, { fetchImpl });
    } catch (error) {
      // A shelf may still point at a leaflet taken down.
      if (/^HTTP (?:404|410) /.test(error.message)) continue;
      throw error;
    }
    const flyer = JSON.parse(text).flyer;
    if (!flyer) throw new Error(`Lidl: no leaflet in the answer for ${queue[i]}`);

    for (const related of flyer.relatedFlyers ?? []) {
      const slug = related.slug ?? /\/gazetki\/([\w-]+)\//.exec(related.url ?? '')?.[1];
      if (!slug || seen.has(slug)) continue;
      seen.add(slug);
      if (!aboutAlcohol(slug, related.name, related.title) && String(related.endDate).slice(0, 10) >= today) queue.push(slug);
    }

    const from = flyer.offerStartDate ?? flyer.startDate;
    const to = flyer.offerEndDate ?? flyer.endDate;
    if (aboutAlcohol(queue[i], flyer.name, flyer.title) || !from || !to || to < today) continue;
    flyers.push({
      id: queue[i],
      name: [flyer.name, flyer.title].filter(Boolean).join(' '),
      url: `${LEAFLET_URL}/${queue[i]}/ar/0`,
      from,
      to,
      pdfUrl: flyer.pdfUrl,
      pages: (flyer.pages ?? []).map((page) => page.zoom ?? page.image ?? ''),
    });
  }
  if (!flyers.length) throw new Error('Lidl: no current leaflet');
  return flyers;
}

/**
 * Today's and the announced offers of Lidl's leaflets. Throws when anything needed cannot be read, so
 * that the caller keeps the copy it has instead of showing a shop with no offers.
 *
 * @param {{now?:Date, fetchImpl?:typeof fetch, pdfToText?:(url:string)=>Promise<string>, log?:(message:string)=>void}} [options]
 */
export async function readLidlOffers({ now = new Date(), fetchImpl = fetch, pdfToText, log = console.warn } = {}) {
  const toText = pdfToText ?? ((url) => pdfToTextWithXpdf(url, { fetchImpl }));
  const offers = [];
  const leaflets = [];
  let tagless = 0;
  for (const flyer of await readFlyers(warsawDay(now), fetchImpl)) {
    const { pdfUrl, pages, ...leaflet } = flyer;
    if (!pdfUrl) {
      log(`Lidl ${leaflet.id}: no PDF`);
      continue;
    }
    const notes = [];
    const read = parseLidlPages(await toText(pdfUrl), leaflet, notes);
    offers.push(...read);
    leaflets.push({ ...leaflet, pages, offers: read.length });
    tagless += notes.filter((n) => n.why === NO_TAG).length;
    for (const why of new Set(notes.map((n) => n.why))) {
      const names = notes.filter((n) => n.why === why);
      log(`Lidl ${leaflet.id}: left out ${names.length} (${why}): ${names.map((n) => `p${n.page} ${n.name}`).join('; ')}`);
    }
  }
  if (!offers.length) throw new Error('Lidl: no offer could be read from the leaflets');
  // A few tags are always missed. When most are, the text is not laid out the way it is read here.
  if (tagless > offers.length) throw new Error(`Lidl: ${tagless} products without a price tag that agrees, only ${offers.length} with one`);
  return { offers, leaflets };
}

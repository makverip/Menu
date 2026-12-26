// Lidl's leaflets read off lidl.pl: the list page names them, the flyer service gives each one's dates
// and PDF, and the text of the PDF gives the prices.
//
// `pdftotext -raw` keeps a product's description together but puts the price tags elsewhere on the
// page, so nothing is paired by position. A tag belongs to a description only when the numbers prove
// it: the crossed-out price is the description's old price and the tag's price over the pack is the
// printed price per kilo or litre. Whatever cannot be proven is left out.

import { execFile } from 'node:child_process';
import { mkdtemp, rm, writeFile } from 'node:fs/promises';
import { get } from 'node:https';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { promisify } from 'node:util';

import { fetchBytes, fetchText } from './http.js';
import { agreesWithUnitPrice, cleanOffer, packsFromText } from './offer.js';

export const LIDL_LIST_URL = 'https://www.lidl.pl/c/nasze-gazetki/s10008614';
const FLYER_URL = 'https://endpoints.leaflets.schwarz/v4/flyer';
const LEAFLET_URL = 'https://www.lidl.pl/l/pl/gazetki';
/** A stop for related leaflets that point at each other without end. */
const MAX_FLYERS = 20;

/* ---------- the lines of a page ---------- */

/** Slogans, footnotes and legal text: never part of a product's name. */
const NOISE_RX = /^(?:Co to jest|uzupełnienie klasycznej|jednak, czy|Lista produktów|i u asystenta|Sprzedaż produktów|Więcej |Rewolucja|cenowa|Każdego dnia|także|bez promocji|Na etykietach|Logo |nasze |niższych|niskich|w jeszcze|Produkty |cenach|Sprawdź|ceny(?!\p{L})|Twoje$|niskie(?!\p{L})|R \d{1,2}\/\d\d|\*\*|Dostępność|Chronić|Znaki |Szczegół|Grafika|Od |Tylko |Cena za)/u;
const BRAND_RX = /^(?=(?:.*\p{Lu}){2})[\p{Lu}\d '’&.-]+$/u;
const NOT_A_BRAND_RX = /^(?:XXL|XL|XS|BIO|HL|CHOG|UHT|PDO|DOP|IGP)$/;
const PACK_LINE_RX = /^(?:\d{1,2}\s*[x×]\s*)?\d{1,4}(?:[.,]\d{1,3})?\s*(?:kg|dag|g|ml|l|L|szt\.|rolka|rolki|rolek|zestaw)(?:\s*[/,+].*)?$/;
const UNIT_LINE_RX = /^\d{1,3}\s*(?:kg|g|ml|l|L|szt\.?|rolka)\s*=\s*\d{1,4},\d\d/;
const UNITS_RX = /(\d{1,3})\s*(kg|g|ml|l|L|szt|rolka)\.?\s*=\s*(\d{1,4},\d\d)((?:\s*\/\s*\d{1,4},\d\d)*)/g;
const OLD_START_RX = /^\*\s*(?:stara cena|najniższa cena|cena przed)/i;
const OLD_PACK_RX = /(\d{1,4},\d\d)\s*\/\s*(?:opak|but|szt|pusz|zest|karton|słoik|kubek)/;
const OLD_PACK_LINE_RX = /^\d{1,4},\d\d\s*\/\s*\p{L}+\.?,?/u;
const TAG_LINE_RX = /^(?:\d{1,3},\d\d\*?|-\d{1,2}%)(?:\s+(?:\d{1,3},\d\d\*?|-\d{1,2}%))*$/;
const ALCOHOL_RX = /(?<!\p{L})(?:piwo|piwa|wino|wina|wódka|whisky|whiskey|likier|szampan|prosecco|nalewka|rum|gin|cydr|brandy|koniak|aperitif)(?!\p{L})/iu;
/** Deals that hang on a coupon or a number of packs; the text cannot say which tag they belong to. */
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
 */
function readTags(lines) {
  const cuts = [];
  const bare = [];
  const rest = [];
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

  for (let i = 0; i < lines.length; i += 1) {
    const line = lines[i];
    const next = lines[i + 1] ?? '';
    if (TAG_LINE_RX.test(line)) {
      for (const token of line.split(/\s+/)) {
        if (token.endsWith('%')) tag.percent = Number(token.slice(1, -1));
        else if (token.endsWith('*')) {
          tag.old = num(token.slice(0, -1));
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
  return { cuts, regulars: marks > 0 && marks === bare.length ? bare : [], rest };
}

/** "* stara cena … przed obniżką: 9,99/opak., 1 kg = 33,30", however many lines it was broken into. */
function readOldPrice(lines, start) {
  const taken = [lines[start]];
  let i = start;
  while (!/obniżką/i.test(taken.join(' ')) && i + 1 < lines.length && i - start < 4) taken.push(lines[(i += 1)]);
  while (i + 1 < lines.length && (OLD_PACK_LINE_RX.test(lines[i + 1]) || UNIT_LINE_RX.test(lines[i + 1]))) taken.push(lines[(i += 1)]);
  const text = taken.join(' ').replace(/\s+/g, ' ');
  const opak = OLD_PACK_RX.exec(text);
  return { old: { text, pack: opak ? num(opak[1]) : null, units: unitPrices(text) }, end: i };
}

/** The product descriptions of a page: a brand, name lines, the pack, the unit price, the old price. */
function readBlocks(lines) {
  const blocks = [];
  let buffer = [];
  let block = null;
  for (let i = 0; i < lines.length; i += 1) {
    const line = lines[i];
    if (NOISE_RX.test(line)) buffer = [];
    else if (BRAND_RX.test(line) && !NOT_A_BRAND_RX.test(line)) buffer = [line];
    else if (PACK_LINE_RX.test(line) && !UNIT_LINE_RX.test(line)) {
      if (block && !buffer.length && !block.units.length && !block.old) block.packLines.push(line);
      else {
        block = { ...readName(buffer), packLines: [line], units: [], old: null };
        blocks.push(block);
      }
      buffer = [];
    } else if (UNIT_LINE_RX.test(line)) {
      block?.units.push(...unitPrices(line));
      buffer = [];
    } else if (OLD_START_RX.test(line)) {
      const read = readOldPrice(lines, i);
      if (block && !block.old) block.old = read.old;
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
  const oneUnit =
    !!perOne && !block.units.length && block.old.pack === null && pack?.qty === 1000 && perOne.per.qty === 1000 && perOne.per.unit === pack.unit;
  return { ...block, packs, pack, name, oneUnit, oldPrice: oneUnit ? perOne.value : (block.old?.pack ?? null) };
}

const percentFits = (tag, old) => tag.percent === undefined || Math.abs(Math.round((1 - tag.price / old) * 100) - tag.percent) <= 1;

function pairCut(block, described, tags, page) {
  const { oldPrice } = block;
  if (oldPrice === null) return { why: 'no old price per pack' };
  if (block.old.units.length && !block.oneUnit && !proves(oldPrice, block.packs, block.old.units)) {
    return { why: 'the old price and its unit price disagree' };
  }
  let candidates = tags.cuts.filter((t) => same(t.old, oldPrice));
  if (block.oneUnit) {
    // Nothing but the old price ties them: every such tag must say the same, and none may be missing.
    if (candidates.length < described.filter((b) => b.oldPrice !== null && same(b.oldPrice, oldPrice)).length) {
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

  const lowest30 = /najniższa cena z 30 dni/i.test(block.old.text) ? oldPrice : 0;
  if (tag.nowa) return { offer: { price: tag.price, singlePrice: 0, lowest30, percent: 0, kind: 'regular' } };
  // A promotion only when nothing on the page speaks of a new regular price.
  const promo = tag.percent !== undefined && lowest30 && !/cena regularna/i.test(block.old.text) && !page.newPrices;
  if (!promo) return { why: 'unclear whether it is a promotion' };
  if (page.strings) return { why: 'a coupon or a multi-buy on the page' };
  return { offer: { price: tag.price, singlePrice: oldPrice, lowest30, percent: tag.percent, kind: 'promo' } };
}

function pairRegular(block, tags, page) {
  const candidates = tags.regulars.filter((price) => proves(price, block.packs, block.units));
  if (!candidates.length) return { why: block.units.length ? NO_TAG : 'no unit price to prove the price by' };
  if (candidates.some((price) => !same(price, candidates[0]))) return { why: 'several price tags could be its own' };
  if (page.strings) return { why: 'a coupon or a multi-buy on the page' };
  return { offer: { price: candidates[0], singlePrice: 0, lowest30: 0, percent: 0, kind: 'regular' } };
}

/* ---------- dates ---------- */

const WEEKDAY = '(?:pon\\.|wt\\.|śr\\.|czw\\.|pt\\.|sob\\.|niedz\\.|poniedziałku|wtorku|środy|czwartku|piątku|soboty|niedzieli|poniedziałek|wtorek|środę|czwartek|piątek|sobotę|niedzielę)';
const FROM_RX = new RegExp(`(?<!\\p{L})od\\s+${WEEKDAY},?\\s*(\\d{1,2})\\.(\\d{2})`, 'giu');
const TO_RX = new RegExp(`(?<!\\p{L})do\\s+(?:${WEEKDAY},?\\s*)?(\\d{1,2})\\.(\\d{2})`, 'giu');
const ONLY_RX = new RegExp(`(?<!\\p{L})(?:tylko\\s+)?w(?:e)?\\s+${WEEKDAY},?\\s*(\\d{1,2})\\.(\\d{2})`, 'giu');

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
      .filter(Boolean);
    const tags = readTags(lines);
    const described = readBlocks(tags.rest).map(describe);
    const page = { strings: STRINGS_RX.test(text), newPrices: /Nowa cena/i.test(text) };
    const { from, to } = pageDays(text, leaflet);

    for (const block of described) {
      const note = (why) => notes.push({ page: index + 1, name: block.name, why });
      if (ALCOHOL_RX.test(block.name)) {
        note('alcohol');
        continue;
      }
      const paired = block.old ? pairCut(block, described, tags, page) : pairRegular(block, tags, page);
      if (!paired.offer) {
        note(paired.why);
        continue;
      }
      const offer = cleanOffer({
        storeId: 'lidl',
        name: block.name,
        pack: block.pack,
        ...paired.offer,
        condition: { type: 'none' },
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

const warsawDay = (date) =>
  new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Warsaw', year: 'numeric', month: '2-digit', day: '2-digit' }).format(date);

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

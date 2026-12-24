/**
 * Reads Auchan's hypermarket leaflet out of the PDF Auchan publishes.
 *
 * The PDF has no text: every page is one JPEG, so the words come from OCR (`ocrTsv`, Tesseract's TSV).
 * An offer is put together around the small print that stands in the same place in every box:
 *
 *     48% TANIEJ                     the banner: percentage and condition
 *     [5,75*]  [2 95 kg]             the price before and the big price
 *     * Cena sprzed pierwszego …     the anchor (a SUPERCENA box has no small print and anchors itself)
 *     Jabłka red prince …            the name, the size, the price per kilo, "cena za 2 szt. – …"
 *
 * A wrong price is worse than a gap. A price is kept only when two printed numbers agree on it (the
 * big digits, the percentage against the price before, the price per kilo against the size, the price
 * of the set), and nothing on the box speaks against it. The rest is left out and counted in `log`.
 *
 * Dates are only what the leaflet prints: its own on the cover or the back cover, and on a page split
 * by weekday headings ("PONIEDZIAŁEK-ŚRODA 7-9.12") those of the heading. Where a heading's days
 * cannot be read, nothing under it is kept.
 */
import { execFile } from 'node:child_process';
import { inflateSync } from 'node:zlib';

import { auchanPdfCandidateUrls, extractJpegsFromPdfBuffer } from '../auchan-pdf-parser.js';
import { fetchBytes } from './http.js';
import { agreesWithUnitPrice, cleanOffer, packsFromText, round2 } from './offer.js';

export const AUCHAN_LEAFLETS_URL = 'https://www.auchan.pl/pl/gazetki';
const HEAD_PAUSE_MS = 300;
/** A PDF put up longer ago than this is not downloaded: a leaflet runs a few weeks at most. */
const STALE_UPLOAD_DAYS = 45;
/** How wide the pages are taken to be: every measure below is for this width. */
const PAGE_WIDTH = 910;
/** The digits of a price read with less confidence than this prove nothing. */
const DIGIT_CONF = 60;

/* ---------- OCR ---------- */

/**
 * TSV of one page picture from the `tesseract` program, read twice: with its default thresholding and
 * with `thresholding_method=1` (Leptonica's tiled Otsu). Each makes out white digits in red price
 * boxes that the other misses. The two outputs are returned one after the other.
 */
export async function tesseractTsv(jpeg, options) {
  const passes = [await onePass(jpeg, [], options), await onePass(jpeg, ['-c', 'thresholding_method=1'], options)];
  return passes.join('\n');
}

function onePass(jpeg, extra, { command = 'tesseract', run = execFile } = {}) {
  const args = ['stdin', 'stdout', '-l', 'pol+eng', '--psm', '11', ...extra, 'tsv'];
  return new Promise((resolve, reject) => {
    const child = run(command, args, { encoding: 'utf8', maxBuffer: 32 * 1024 * 1024, timeout: 120_000 }, (error, stdout) => {
      if (error) reject(new Error(`Auchan: tesseract failed: ${error.message}`));
      else resolve(stdout);
    });
    child.stdin?.on('error', () => {});
    child.stdin?.end(jpeg);
  });
}

/**
 * A page's TSV may hold several readings of the picture, one after the other. Each starts with the
 * row of level 1, which describes the whole page.
 */
export function readPasses(tsv) {
  const passes = [[]];
  for (const row of String(tsv ?? '').split(/\r?\n/)) {
    if (row.startsWith('1\t') && passes.at(-1).some((r) => r.startsWith('1\t'))) passes.push([]);
    passes.at(-1).push(row);
  }
  return passes.map((rows) => readTsv(rows.join('\n')));
}

/**
 * The words of a page, and the same words as runs of one line: Tesseract's lines, cut where a wide
 * gap shows that two columns were taken for one. All measures are for a page [PAGE_WIDTH] wide.
 */
export function readTsv(tsv) {
  const rows = String(tsv ?? '').split(/\r?\n/).map((row) => row.split('\t'));
  const width = Number(rows.find((c) => c[0] === '1')?.[8]) || PAGE_WIDTH;
  const scale = PAGE_WIDTH / width;
  const byLine = new Map();
  const words = [];
  for (const c of rows) {
    const text = c.slice(11).join(' ').trim();
    if (c[0] !== '5' || !text) continue;
    const word = {
      x: c[6] * scale,
      y: c[7] * scale,
      w: c[8] * scale,
      h: c[9] * scale,
      conf: Number(c[10]),
      text,
    };
    words.push(word);
    const key = `${c[2]}|${c[3]}|${c[4]}`;
    if (!byLine.has(key)) byLine.set(key, []);
    byLine.get(key).push(word);
  }
  const runs = [];
  for (const line of byLine.values()) {
    let run = [];
    const close = () => {
      if (!run.length) return;
      // Medians: a single word is now and then boxed far taller than its line.
      const middle = (values) => values.sort((a, b) => a - b)[Math.floor((values.length - 1) / 2)];
      const top = middle(run.map((w) => w.y));
      runs.push({
        words: run,
        left: Math.min(...run.map((w) => w.x)),
        top,
        right: Math.max(...run.map((w) => w.x + w.w)),
        bottom: top + Math.min(20, middle(run.map((w) => w.h))),
        text: run.map((w) => w.text).join(' '),
      });
      run = [];
    };
    for (const word of line.sort((a, b) => a.x - b.x)) {
      const last = run.at(-1);
      if (last && word.x - (last.x + last.w) > 24) close();
      run.push(word);
    }
    close();
  }
  runs.sort((a, b) => a.top - b.top || a.left - b.left);
  return { words, runs };
}

/** The whole page as one string, top to bottom, every reading of it in turn. */
const pageText = (tsv) => readPasses(tsv).map((page) => page.runs.map((r) => r.text).join(' ')).join(' ');

/* ---------- the pages of the PDF ---------- */

/**
 * The page pictures in the order of the PDF's page tree: the file itself stores them in any order.
 * `page` is 0 when the tree cannot be followed.
 */
export function pdfPageImages(pdf) {
  const text = pdf.toString('latin1');
  const objects = new Map();
  const streams = new Map();
  for (const m of text.matchAll(/(?<![\d])(\d+) 0 obj\b/g)) {
    const start = m.index + m[0].length;
    const end = text.indexOf('endobj', start);
    let at = text.indexOf('stream', start);
    if (at === -1 || (end !== -1 && end < at)) {
      objects.set(Number(m[1]), text.slice(start, end));
      continue;
    }
    const head = text.slice(start, at);
    at += 'stream'.length;
    if (text[at] === '\r') at += 1;
    if (text[at] === '\n') at += 1;
    objects.set(Number(m[1]), head);
    streams.set(Number(m[1]), at);
    if (!/\/Type\s*\/ObjStm/.test(head)) continue;
    try {
      const length = Number(/\/Length (\d+)/.exec(head)?.[1]);
      const packed = inflateSync(pdf.subarray(at, at + length)).toString('latin1');
      const first = Number(/\/First (\d+)/.exec(head)?.[1]);
      const index = packed.slice(0, first).trim().split(/\s+/).map(Number);
      for (let i = 0; i + 1 < index.length; i += 2) {
        const to = i + 3 < index.length ? first + index[i + 3] : packed.length;
        objects.set(index[i], packed.slice(first + index[i + 1], to));
      }
    } catch {
      // A stream of objects that cannot be unpacked leaves the tree incomplete: the fallback below.
    }
  }

  const root = [...objects.values()].find((o) => /\/Type\s*\/Catalog/.test(o));
  const pages = [];
  const visit = (number, depth) => {
    const object = objects.get(number);
    if (!object || depth > 10 || pages.length > 500) return;
    const kids = /\/Kids\s*\[([^\]]*)\]/.exec(object)?.[1];
    if (kids !== undefined) {
      for (const kid of kids.matchAll(/(\d+) 0 R/g)) visit(Number(kid[1]), depth + 1);
    } else pages.push(object);
  };
  visit(Number(/\/Pages\s+(\d+) 0 R/.exec(root ?? '')?.[1]), 0);

  const images = pages.map((page, i) => {
    const names = /\/XObject\s*<<([^>]*)>>/.exec(page)?.[1] ?? '';
    for (const ref of names.matchAll(/(\d+) 0 R/g)) {
      const head = objects.get(Number(ref[1])) ?? '';
      const at = streams.get(Number(ref[1]));
      const length = Number(/\/Length (\d+)(?! 0 R)/.exec(head)?.[1]);
      if (at && length && /\/DCTDecode/.test(head)) return { page: i + 1, jpeg: pdf.subarray(at, at + length) };
    }
    return null;
  });
  const found = images.filter(Boolean);
  if (found.length) return found;
  return extractJpegsFromPdfBuffer(pdf).map((jpeg) => ({ page: 0, jpeg }));
}

/* ---------- dates ---------- */

const MONTHS = ['stycz', 'lut', 'mar', 'kwie', 'maj', 'czerw', 'lip', 'sierp', 'wrze', 'paźdz', 'listop', 'grud'];
const MONTH_WORD = '(?:stycznia|lutego|marca|kwietnia|maja|czerwca|lipca|sierpnia|września|października|listopada|grudnia)';
const DATE = `(\\d{1,2})(?:\\.(\\d{2})(?:\\.(20\\d\\d))?|\\s+(${MONTH_WORD})(?:\\s+(20\\d\\d))?)`;
const PHRASE_RX = /obowiązyw|obowiązuj|ważn|oferta|promocj/i;
/** "od 3.12.2026 r. do wyczerpania zapasów, ale nie dłużej niż do 9.12.2026", "od 27.11 do 9.12". */
const FROM_TO_RX = new RegExp(`(?<!\\p{L})od\\s*${DATE}.{0,120}?(?<!\\p{L})do\\s*${DATE}`, 'giu');
/** "3-9.12.2026", "27.11-9.12", "3-9 grudnia". */
const RANGE_RX = new RegExp(`(?<![\\d.,])(\\d{1,2})(?:\\.(\\d{2})(?:\\.(20\\d\\d))?)?\\s*[-–]\\s*${DATE}`, 'giu');

const monthOf = (word) => MONTHS.findIndex((stem) => word.toLowerCase().startsWith(stem)) + 1;

/** `YYYY-MM-DD`, or '' when there is no such day. */
function isoDay(year, month, day) {
  const iso = `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
  const at = new Date(`${iso}T00:00:00Z`);
  return !Number.isNaN(at.getTime()) && at.toISOString().startsWith(iso) ? iso : '';
}

/** A printed year, else the year of the folder the PDF was put up in ("…/2026/12/2617_INTERNET.pdf"). */
function yearOf(printed, month, folder) {
  if (printed) return Number(printed);
  if (!folder) return 0;
  if (month - folder.month > 6) return folder.year - 1;
  if (folder.month - month > 6) return folder.year + 1;
  return folder.year;
}

function span(a, b, folder) {
  if (!a.month) a.month = b.month;
  if (!a.month || !b.month) return null;
  const toYear = yearOf(b.year, b.month, folder);
  const fromYear = a.year ? Number(a.year) : a.month > b.month ? toYear - 1 : toYear;
  if (!toYear) return null;
  const from = isoDay(fromYear, a.month, a.day);
  const to = isoDay(toYear, b.month, b.day);
  const days = (Date.parse(to) - Date.parse(from)) / 86_400_000;
  return from && to && days >= 0 && days <= 45 ? { from, to } : null;
}

const dateAt = (m, i) => ({
  day: Number(m[i]),
  month: m[i + 3] ? monthOf(m[i + 3]) : Number(m[i + 1] ?? 0),
  year: m[i + 2] ?? m[i + 4] ?? '',
});

/**
 * The leaflet's first and last day as its cover and back cover print them, or null when they are not
 * both read, or two readings differ. A range that follows "obowiązywania", "ważna", "oferta" counts
 * before a bare one.
 */
export function readLeafletDays(texts, folder = null) {
  const phrased = new Map();
  const bare = new Map();
  for (const text of texts) {
    const source = String(text ?? '').replace(/\s+/g, ' ');
    const keep = (m, days) => {
      if (!days) return;
      const before = source.slice(Math.max(0, m.index - 45), m.index);
      (PHRASE_RX.test(before) ? phrased : bare).set(`${days.from} ${days.to}`, days);
    };
    for (const m of source.matchAll(FROM_TO_RX)) keep(m, span(dateAt(m, 1), dateAt(m, 6), folder));
    for (const m of source.matchAll(RANGE_RX)) {
      const first = { day: Number(m[1]), month: Number(m[2] ?? 0), year: m[3] ?? '' };
      keep(m, span(first, dateAt(m, 4), folder));
    }
  }
  const best = phrased.size ? phrased : bare;
  return best.size === 1 ? [...best.values()][0] : null;
}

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
export function readSections(page, leaflet) {
  const headings = page.words.filter((w) => w.h >= 17 && /\p{Lu}{4}/u.test(w.text) && weekdayOf(w.text) >= 0);
  const groups = [];
  for (const word of headings.sort((a, b) => a.y - b.y)) {
    const group = groups.at(-1);
    if (group && word.y - group.at(-1).y < 60) group.push(word);
    else groups.push([word]);
  }
  return groups.map((group) => {
    const top = Math.min(...group.map((w) => w.y));
    const bottom = Math.max(...group.map((w) => w.y + w.h));
    const near = page.words.filter((w) => w.h >= 17 && w.y + w.h > top - 60 && w.y < bottom + 40);
    const found = [];
    for (const word of near) {
      const m = /^\W*(?:(\d{1,2})\s*[-–]\s*)?(\d{1,2})[.,]?(\d{2})\W*$/.exec(word.text);
      if (!m) continue;
      const month = Number(m[3]);
      const year = leaflet.from.slice(0, 4);
      const to = isoDay(year, month, Number(m[2]));
      const from = m[1] ? isoDay(year, month, Number(m[1])) : to;
      if (from && to && from <= to && from >= leaflet.from && to <= leaflet.to) found.push({ from, to });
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

/* ---------- boxes ---------- */

const FOOTNOTE_RX = /(?:cen[ao]\s+sprzed|sprzed\s+pierwsz|najni[żz]sza\s+cen|30\s+dni\s+przed)/i;
const FOOTNOTE_REST_RX = /zastosowania|obni[żz]k|30\s+dni/i;
const SUPERCENA_RX = /SUPER\s?CENA/i;
const DETAIL_RX = /^\W*(?:\d|(?:cena|kraj|luzem|w siatce|r[óo][żz]ne|wybrane|od danej|w zale[żz]no[śs]ci|limit|produkt dost\p{L}*|rozm|wym|d[łl]|wys|śr|dział|stoisko)(?![\p{L}]))/iu;
const ALCOHOL_RX = /(?<!\p{L})(?:piwo|piwa|piw|wino|wina|win|wódka|whisky|whiskey|likier|szampan|prosecco|nalewka|rum|gin|cydr|brandy|koniak|aperitif|vodka)(?!\p{L})|\balk\./iu;
const ALCOHOL_PAGE_RX = /ZAWIERA\s+\d+\s+GRAM|ALKOHOLU\s+(?:OSOBOM|ETYLOWEGO)/i;
const LOOSE_RX = /luzem|w opakowaniu 1 kg/i;

const num = (text) => Number(String(text).replace(',', '.'));
const has = (run, left, slack) => Math.abs(run.left - left) <= slack;

/** The lines under [from] that start at the box's left edge and follow each other closely. */
function column(page, from, left) {
  const taken = [];
  let bottom = from;
  for (const run of page.runs) {
    if (run.top < bottom - 6 || !has(run, left, 14) || run.right - run.left < 8) continue;
    if (run.top - bottom > 14) break;
    if (FOOTNOTE_RX.test(run.text) || SUPERCENA_RX.test(run.text) || /TANIEJ/.test(run.text)) break;
    taken.push(run);
    bottom = Math.max(bottom, run.bottom);
  }
  return taken;
}

/** `{ left, top, bottom, kind }` of every box's small print or SUPERCENA label. */
function anchorsOf(page) {
  const anchors = [];
  for (const run of page.runs) {
    if (SUPERCENA_RX.test(run.text)) {
      anchors.push({ kind: 'super', left: run.left, top: run.top, bottom: run.bottom });
      continue;
    }
    if (!FOOTNOTE_RX.test(run.text)) continue;
    if (anchors.some((a) => a.kind !== 'super' && has(run, a.left, 14) && run.top >= a.top - 4 && run.top <= a.bottom + 8)) continue;
    const rest = page.runs.find(
      (r) => has(r, run.left, 14) && r.top > run.top + 5 && r.top - run.bottom < 10 && FOOTNOTE_REST_RX.test(r.text)
    );
    const text = `${run.text} ${rest?.text ?? ''}`;
    anchors.push({
      kind: /najni|30\s+dni/i.test(text) ? 'lowest' : 'first',
      left: run.left,
      top: run.top,
      // The small print takes two lines; the second is not always read.
      bottom: rest?.bottom ?? (/30\s+dni|obni[żz]k/i.test(run.text) ? run.bottom : run.top + 27),
    });
  }
  return anchors;
}

/** The name lines and the detail lines of the box under [anchor]. */
function textOf(page, anchor) {
  let lines;
  if (anchor.kind === 'super') {
    const first = page.runs.find(
      (r) => r.top > anchor.bottom + 50 && r.top < anchor.bottom + 150 && has(r, anchor.left, 16) && /\p{L}{3}/u.test(r.text)
    );
    lines = first ? [first, ...column(page, first.bottom, first.left).filter((r) => r !== first)] : [];
  } else lines = column(page, anchor.bottom, anchor.left);

  const title = [];
  const details = [];
  for (const run of lines) {
    if (details.length || DETAIL_RX.test(run.text) || title.length === 4) {
      details.push(run.text);
      continue;
    }
    // "Surimi paluszki o smaku / krabowym, 100 g": the name ends where the size or the origin begins.
    const cut = run.text.search(/,\s*(?=\d|luzem|Dział|Stoisko|kraj|r[óo][żz]ne|wybrane|w siatce)|(?<=\p{L})\s+(?=[\dO]+(?:[.,]\d+)?\s?(?:g|kg|ml|l|szt)\b)|\s+(?=wybrane\s|r[óo][żz]ne\s)/iu);
    if (cut === -1) title.push(run);
    else {
      title.push({ ...run, text: run.text.slice(0, cut), words: run.words });
      details.push(run.text.slice(cut).replace(/^[,\s]+/, ''));
    }
  }
  return { title, details: details.join(' ').replace(/\s+/g, ' '), top: lines[0]?.top ?? Infinity };
}

/** What stands in the price box and its banner. */
function priceBox(page, anchor, anchors, textTop) {
  const above = anchors.filter((a) => a !== anchor && has(a, anchor.left, 60) && a.bottom < anchor.top);
  let top = anchor.kind === 'super' ? anchor.bottom - 2 : Math.max(anchor.top - 190, ...above.map((a) => a.bottom + 40));
  const bottom = anchor.kind === 'super' ? Math.min(textTop - 2, anchor.bottom + 110) : anchor.top - 1;
  const inBox = (w) => w.x + w.w / 2 > anchor.left - 14 && w.x + w.w / 2 < anchor.left + 180;
  const words = page.words.filter((w) => inBox(w) && w.y >= top && w.y + w.h / 2 <= bottom);
  const banner = words.map((w) => w.text).join(' ');

  const olds = [];
  const full = [];
  const grosze = [];
  const percents = [];
  for (const w of words) {
    const beforeTaniej = words.some(
      (o) => /ANIE/i.test(o.text) && o.x > w.x + w.w - 6 && o.x - (w.x + w.w) < 60 && o.y < w.y + w.h && w.y < o.y + o.h
    );
    const percent = /^\W*(\d{1,2})\s?%/.exec(w.text) ?? (beforeTaniej ? /^(\d{2})$/.exec(w.text) : null);
    if (percent && w.h >= 17) {
      percents.push(Number(percent[1]));
      continue;
    }
    if (w.conf < DIGIT_CONF) continue;
    const small = /^\W?(\d{1,3}[,.]\d{2})[*'"’”°¥»]{0,2}$/.exec(w.text);
    if (small && w.h < 24 && anchor.kind !== 'super') olds.push(num(small[1]));
    const merged = /^(\d{1,3})[,.]?(\d{2})$/.exec(w.text);
    if (merged && w.h >= 30) full.push(round2(Number(merged[1]) + merged[2] / 100));
    const two = /^(\d{2})\D?$/.exec(w.text);
    if (two && !/%/.test(w.text) && w.h >= 17 && w.h <= 44) {
      const whole = words.find(
        (o) =>
          o !== w && o.conf >= DIGIT_CONF && /^\d{1,3}$/.test(o.text) && o.h >= 30 &&
          o.x + o.w <= w.x + 8 && w.x - (o.x + o.w) < 40 && o.y < w.y + w.h && w.y < o.y + o.h
      );
      if (whole) full.push(round2(Number(whole.text) + two[1] / 100));
      grosze.push(Number(two[1]));
    }
  }
  const unit = words.map((w) => /^\/?(kg|100\s?[g9]|szt|opak|zestaw|kpl|para|p[ąa]czek|rolka)\b\.?$/i.exec(w.text)).find((m) => m);
  return {
    banner,
    olds: [...new Set(olds)],
    full: [...new Set(full)],
    grosze: [...new Set(grosze)],
    percents: [...new Set(percents)],
    unit: unit ? unit[1].toLowerCase().replace(/\s/g, '').replace('1009', '100g') : '',
  };
}

/* ---------- the numbers of a box ---------- */

const PER = { kg: [1000, 'g'], '100g': [100, 'g'], '100ml': [100, 'ml'], l: [1000, 'ml'], szt: [1, 'pcs'], rolk: [1, 'pcs'] };
/** "cena za 1 kg z kartą - 17,76 zł": the price per kilo once the card is shown. */
const CARD_UNIT_RX = /cena za (1\s?kg|1\s?l|100\s?g|100\s?ml|1\s?szt\.?) z kart[ąa]\s*[-–—:]?\s*(\d{1,3}[,.]\d{2})/i;
const UNIT_PRICE_RX = /(?<![\d,.])(\d{1,3}[,.]\d{2})(?:\s*-\s*(\d{1,3}[,.]\d{2}))?\s*z[łl]\s*\/\s*(100\s?g|100\s?ml|kg|l(?![\p{L}])|szt|rolk)/giu;

/** OCR takes the "g" of "400 g" for a 9; gram sizes end in 0 or 5, so no real number is lost. */
const repairGrams = (text) => String(text).replace(/(?<![\d,.])(\d*[05])\s?9(?=\s*(?:[,;)(]|$|[-–]|cena\b))/g, '$1 g');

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

/** What the detail lines state: the sizes, the set, the price of one, the card, the prices per unit. */
export function readDetails(details) {
  const text = repairGrams(details);
  const set = /cena za (\d{1,2}) (?:szt|opak|but|pusz|zest|sztuk)\p{L}*\.?\s*[-–—:]?\s*(\d{1,3}[,.]\d{2})\s*z[łl]/iu.exec(text);
  const one = /przy zakupie 1 (?:szt|opak|but|pusz|zest)\p{L}*\.?\s*[-–—:]?\s*(\d{1,3}[,.]\d{2})\s*z[łl]/iu.exec(text);
  const noCard = /cena bez karty\s*[-–—:]?\s*(\d{1,3}[,.]\d{2})/i.exec(text);
  // What follows "przy zakupie 1" or "bez karty" is about one pack without the deal.
  const split = text.search(/(?:cena )?przy zakupie 1 |cena (?:za 1 \p{L}+ )?bez karty/iu);
  const deal = split === -1 ? text : text.slice(0, split);

  const sized = text
    .replace(/\([^)]*\)?/g, ' ')
    .replace(/(?:cena|limit)[^,]*?(?:z[łl]\b|kg\b|szt\.?|opak\.?|$)/gi, ' ')
    .replace(/w opakowaniu 1 kg.*$/i, ' ')
    .replace(/[-–]\s*\d{1,3}[,.]\d{2}\s*z[łl]/gi, ' ');
  const range = /\d\s*[-–]\s*\d+(?:[,.]\d+)?\s*(?:kg|g|ml|l|szt)(?![\p{L}])/iu.test(sized);
  const packs = packsFromText(sized);
  return {
    text,
    packs,
    range,
    set: set ? { n: Number(set[1]), total: num(set[2]) } : null,
    one: one ? num(one[1]) : 0,
    noCard: noCard ? num(noCard[1]) : 0,
    units: unitPrices(deal),
    conditional: /przy zakupie|cena za (?:[2-9]|\d\d) |gratis|drugi|trzeci/i.test(text),
    card: /z kart[ąa]|bez karty|skarbonk/i.test(text),
    // "dł.: 5 m – 44,99 zł": another size with another price, under the same name.
    variants: /(?<!\p{L})(?:dł|poj|rozm|wym)\.?[^–-]{0,16}[-–]\s*\d{1,3}[,.]\d{2}\s*z[łl]/iu.test(text),
    ownDays: /(?<!\p{L})(?:od|do|tylko|w dniach)\s*\d{1,2}\.\d{2}/iu.test(text),
    limit: /limit[^0-9]{0,30}(\d{1,2})\s*(szt|opak)/i.exec(text)?.[1] ?? 0,
  };
}

/** The percentages read by the box; a lone digit beside a two-digit one is a torn reading. */
const percentsOf = (box) => {
  const whole = box.percents.filter((p) => p >= 10);
  return whole.length ? whole : box.percents;
};

/** The condition the box prints, `{ type: 'none' }`, or null when there is one that cannot be read whole. */
function conditionOf(box, info) {
  const banner = box.banner.toUpperCase();
  if (/DRUGI\s+ZA|TRZECI|CZWARTY/.test(banner)) return null;
  const plus = /(?<![\d,])([1-9])\s?\+\s?([1-9])(?![\d,])/.exec(banner);
  const printed = [...banner.matchAll(/(?:PRZY\s+)?ZAKUPIE\s+(\d{1,2})/g)].map((m) => Number(m[1])).filter((n) => n > 1);
  const counts = new Set([...printed, ...(info.set && info.set.n > 1 ? [info.set.n] : [])]);
  if (plus) {
    const condition = { type: 'x_plus_y', qty: Number(plus[1]) + Number(plus[2]), free: Number(plus[2]) };
    return [...counts].every((n) => n === condition.qty) ? condition : null;
  }
  if (/GRATIS/.test(banner)) return null;
  if (/DRUGI|TAŃSZY/.test(banner)) {
    if (![...counts].every((n) => n === 2)) return null;
    let percents = percentsOf(box);
    if (percents.length > 1 && info.set && info.one) {
      percents = percents.filter((p) => Math.abs(info.one * (2 - p / 100) - info.set.total) <= 0.04);
    }
    if (percents.length === 1) return { type: 'second_percent', percent: percents[0] };
    // The percentage was not read, but the price of both was: then it is a price for two.
    return info.set?.n === 2 ? { type: 'min_qty', qty: 2 } : null;
  }
  if (counts.size === 1) return { type: 'min_qty', qty: [...counts][0] };
  return counts.size === 0 && !info.conditional && !info.one && !/ZAKUPIE/.test(banner) ? { type: 'none' } : null;
}

/** Whether [percent] is what Auchan prints for this cut: the whole percent, rounded down or nearly. */
const percentFits = (price, before, percent) => {
  const cut = (1 - price / before) * 100;
  return cut >= percent - 0.05 && cut < percent + 1;
};

/** Every price with [grosze] for which [percent] is the cut from [before]: at most one below 100 zł. */
function fromPercent(before, percent, grosze) {
  const out = [];
  for (let cents = Math.floor(before * (99 - percent)); cents <= Math.ceil(before * (100 - percent)); cents += 1) {
    if (cents % 100 === grosze && percentFits(cents / 100, before, percent)) out.push(cents / 100);
  }
  return out;
}

/** The one price that gives the printed unit price over the pack, when only one does. */
function fromUnit(pack, unit) {
  const middle = Math.round(((unit.value * pack.qty) / unit.per.qty) * 100);
  const fits = [];
  for (let cents = middle - 3; cents <= middle + 3; cents += 1) {
    const computed = ((cents / 100) / pack.qty) * unit.per.qty;
    if (cents > 0 && Math.abs(computed - unit.value) <= 0.00501) fits.push(cents / 100);
  }
  return fits.length === 1 ? fits[0] : 0;
}

const same = (a, b) => Math.abs(a - b) < 0.005;

/**
 * `{ price, before, percent }` when exactly one price is borne out by two printed numbers, else
 * `{ why }`. A big digit read otherwise speaks against a price, unless the small print gives the
 * total of the set and a second number (the price of one, the percentage, the unit price) agrees.
 */
function provePrice(box, info, condition) {
  if (box.olds.length > 1) return { why: 'two prices before by one box' };
  const percents = percentsOf(box);
  // The price of one without the deal: as the detail lines print it, else the starred price.
  const starred = box.olds[0] ?? 0;
  const before = info.noCard || info.one || starred;
  // On a card deal the star may mark the lowest price of 30 days, above the price without the card;
  // the percentage is then counted from the star.
  const cutFrom = info.noCard && starred > info.noCard ? starred : before;
  if (starred && info.one && Math.abs(starred - info.one) > 0.0201) return { why: 'the two prices before disagree' };
  if (starred && info.noCard && info.noCard > starred + 0.005) return { why: 'the two prices before disagree' };

  const { type, qty, free, percent: second } = condition;
  const set = type === 'none' ? null : info.set;
  const setSize = type === 'second_percent' ? 2 : qty;
  // "2 szt., 150 g": the unit price tells which of the sizes it is over.
  const { packs } = info;
  // Each reading of the page gives its own unit prices; one of them has to fit.
  const readings = info.unitReads.map((units) => units.filter((u) => packs.some((p) => p.unit === u.per.unit))).filter((u) => u.length);
  const plainCut = type === 'none' || type === 'min_qty';

  // What the whole set must cost, going by the price of one.
  const owed = !before ? 0 : type === 'x_plus_y' ? before * (qty - free) : type === 'second_percent' ? before * (2 - second / 100) : 0;
  const setFits = (price) => Boolean(set) && Math.abs(price * setSize - set.total) <= 0.005 * setSize + 0.001;
  const owedFits = (price) => Boolean(owed) && Math.abs(price * setSize - owed) <= 0.005 * setSize + 0.0151;
  const cutOf = (price) => (plainCut && cutFrom ? percents.find((p) => percentFits(price, cutFrom, p)) : undefined);
  const unitFits = (price) => readings.some((units) => units.every((u) => packs.some((p) => agreesWithUnitPrice(price, p, u.value, u.per))));

  const candidates = [
    ...box.full,
    set ? round2(set.total / setSize) : 0,
    ...(!info.range && packs.length === 1 ? readings.map((units) => (units.length === 1 ? fromUnit(packs[0], units[0]) : 0)) : []),
    ...(type === 'none' && cutFrom ? percents.flatMap((p) => box.grosze.flatMap((g) => fromPercent(cutFrom, p, g))) : []),
  ].filter((p) => p > 0);

  const proven = [...new Set(candidates)].filter((price) => {
    if (set && !setFits(price)) return false;
    if (owed && !owedFits(price)) return false;
    if (plainCut && percents.length && before && !cutOf(price)) return false;
    if (readings.length && !unitFits(price)) return false;
    if (before && price >= before) return false;
    const small = [setFits(price), owedFits(price), Boolean(cutOf(price)), unitFits(price)].filter(Boolean).length;
    // The set's total is the deal price itself in small print: with a second proof it stands alone.
    if (setFits(price) && small >= 2) return true;
    const cents = Math.round(price * 100) % 100;
    if (box.full.length && !box.full.some((p) => same(p, price))) return false;
    if (box.grosze.length && !box.grosze.includes(cents)) return false;
    return small + (box.full.length || box.grosze.length ? 1 : 0) >= 2;
  });
  if (proven.length !== 1) {
    return { why: proven.length ? 'two prices fit' : candidates.length ? 'the numbers do not bear each other out' : 'the price was not read' };
  }
  const price = proven[0];
  return { price, before, percent: type === 'none' ? (cutOf(price) ?? 0) : 0, starred };
}

/* ---------- an offer ---------- */

const SIZE_LABEL = (pack) =>
  pack.unit === 'pcs' ? `${pack.qty} szt.` : pack.qty >= 1000 ? `${pack.qty / 1000} ${pack.unit === 'g' ? 'kg' : 'l'}`.replace('.', ',') : `${pack.qty} ${pack.unit}`;

function nameOf(title) {
  // Only real words count: a maple leaf read as "b" says nothing about the name beside it.
  const words = title.flatMap((r) => r.words).filter((w) => /\p{L}{2}/u.test(w.text));
  const confidence = words.reduce((sum, w) => sum + w.conf, 0) / (words.length || 1);
  const name = title
    .map((r) => r.text)
    .join(' ')
    .replace(/\(\d\)|[*"„”|_~=<>«»©®#$€¥{}[\]\\]+/g, ' ')
    .replace(/\s+/g, ' ')
    .replace(/[^\p{L}\d%)]+$/u, '')
    // The maple leaf beside Auchan's own goods reads as a "4" or a lone letter.
    .replace(/(?:\s+(?:4|\p{Ll}))+$/u, '')
    .trim();
  return confidence >= 70 && /^\p{Lu}/u.test(name) && /\p{L}{3}/u.test(name) ? name : '';
}

const union = (lists) => [...new Set(lists.flat())];

/** One value out of several readings: 0 when none has it, null when two differ. */
function agreed(values) {
  const read = union(values.filter(Boolean));
  return read.length > 1 ? null : (read[0] ?? 0);
}

/**
 * The boxes of a page over all its readings. Each has the small print's place, the price box as every
 * reading saw it, and the text of the reading that made out the most of the name.
 */
function boxesOf(passes) {
  const anchors = [];
  for (const page of passes) {
    for (const anchor of anchorsOf(page)) {
      const seen = anchors.find(
        (a) => (a.kind === 'super') === (anchor.kind === 'super') && Math.abs(a.left - anchor.left) <= 18 && Math.abs(a.top - anchor.top) <= 22
      );
      if (!seen) anchors.push({ ...anchor });
      else if (anchor.kind === 'lowest') seen.kind = 'lowest';
    }
  }
  return anchors.map((anchor) => {
    const texts = passes.map((page) => {
      const text = textOf(page, anchor);
      return { ...text, name: nameOf(text.title), info: readDetails(text.details) };
    });
    const textTop = Math.min(...texts.map((t) => t.top));
    const seen = passes.map((page) => priceBox(page, anchor, anchors, textTop));
    const box = {
      banner: seen.map((b) => b.banner).join(' | '),
      olds: union(seen.map((b) => b.olds)),
      full: union(seen.map((b) => b.full)),
      grosze: union(seen.map((b) => b.grosze)),
      percents: union(seen.map((b) => b.percents)),
      unit: seen.find((b) => b.unit)?.unit ?? '',
    };
    return { anchor, box, texts };
  });
}

/** The detail lines of all readings as one; `clash` when two readings give a number differently. */
function mergeDetails(texts) {
  const ranked = [...texts].sort((a, b) => Boolean(b.name) - Boolean(a.name) || b.name.length + b.details.length - a.name.length - a.details.length);
  const infos = ranked.map((t) => t.info);
  const sets = union([infos.filter((i) => i.set).map((i) => `${i.set.n} ${i.set.total}`)]);
  const noCard = agreed(infos.map((i) => i.noCard));
  const sized = infos.find((i) => i.packs.length) ?? infos[0];
  const [n, total] = (sets[0] ?? '').split(' ').map(Number);
  // One pack of a set cannot cost more than the set: such a reading lost its comma or gained a digit.
  const plausible = agreed(infos.map((i) => (sets.length && i.one > total + 0.02 ? 0 : i.one)));
  return {
    name: ranked[0].name,
    title: ranked[0].title.map((r) => r.text).join(' '),
    clash: sets.length > 1 || plausible === null || noCard === null,
    info: {
      text: infos.map((i) => i.text).join(' | '),
      packs: sized.packs,
      range: sized.range,
      set: sets.length ? { n, total } : null,
      one: plausible ?? 0,
      noCard: noCard ?? 0,
      unitReads: infos.map((i) => i.units),
      variants: infos.some((i) => i.variants),
      conditional: infos.some((i) => i.conditional),
      card: infos.some((i) => i.card),
      ownDays: infos.some((i) => i.ownDays),
      limit: agreed(infos.map((i) => Number(i.limit))) ?? 0,
    },
  };
}

/** What one `price` buys: `{ pack }`, pack null for "a piece, of no stated size"; `{ why }` when unknown. */
function packOf(box, info) {
  if (box.unit === '100g') return { pack: { qty: 100, unit: 'g' } };
  const one = !info.range && info.packs.length === 1 ? info.packs[0] : null;
  if (box.unit === 'kg' && (!one || LOOSE_RX.test(info.text))) return { pack: { qty: 1000, unit: 'g' } };
  if (LOOSE_RX.test(info.text)) return { why: 'loose goods, and the unit of the price was not read' };
  if (one) return { pack: one };
  // A size range, or several sizes, or a piece: a price for one of them.
  if (info.range || info.packs.length > 1 || /^(szt|opak|zestaw|kpl|para|p[ąa]czek)$/.test(box.unit)) return { pack: null };
  return { why: 'what the price is for was not read' };
}

/** `{ offer }` for one box, or `{ why }` it is left out. */
function offerOf({ anchor, box, texts }, leaflet, days) {
  const { name, title, info, clash } = mergeDetails(texts);
  const what = name || title || `box at ${Math.round(anchor.left)},${Math.round(anchor.top)}`;
  if (!name) return { why: 'no name read under the price', what };
  if (ALCOHOL_RX.test(`${name} ${info.text}`)) return { why: 'alcohol', what };
  if (info.ownDays) return { why: 'days of its own', what };
  // "poj.: 64 GB - 44,99": a second variant with a price of its own.
  if (/\s[-–]\s*\d/.test(name) || info.variants) return { why: 'several prices under one name', what };
  if (/(?:,|(?<!\p{L})(?:lub|i|z|ze|w|na|do|dla|od))(?:\s+\d+\s?(?:g|kg|ml|l))?$/iu.test(name)) return { why: 'the name is not whole', what };
  if (clash) return { why: 'two readings of a number differ', what };
  const condition = conditionOf(box, info);
  if (!condition) return { why: 'a condition that could not be read whole', what };
  const proof = provePrice(box, info, condition);
  if (!proof.price) return { why: proof.why, what };
  const size = packOf(box, info);
  if (size.why) return { why: size.why, what };

  const card = info.card || /SKARB|KART[ĄA]|NA\s+KONTO/i.test(box.banner);
  // "50% na konto Skarbonka" is money back later: the till takes the price as printed.
  const cashback = /NA\s+KONTO/i.test(box.banner);
  const label = size.pack && !(info.packs.length > 1) && !info.range ? SIZE_LABEL(size.pack) : '';
  const offer = cleanOffer({
    storeId: 'auchan',
    name: label ? `${name.slice(0, 119 - label.length)} ${label}` : name,
    pack: size.pack,
    price: proof.price,
    singlePrice: cashback || anchor.kind === 'super' ? 0 : proof.before,
    lowest30: cashback || anchor.kind !== 'lowest' ? 0 : proof.starred,
    percent: cashback ? 0 : proof.percent,
    condition,
    loyalty: card ? 'card' : '',
    limit: info.limit,
    kind: 'promo',
    from: days.from,
    to: days.to,
    leaflet: { id: leaflet.id, name: leaflet.name, url: leaflet.url, page: leaflet.page },
    source: 'ocr',
    picture: null,
  });
  return offer ? { offer } : { why: 'refused by the offer checks', what };
}

/** The day headings of all readings: one per place, with its days when the readings that got them agree. */
function daysByHeading(passes, leaflet) {
  const headings = [];
  for (const section of passes.flatMap((page) => readSections(page, leaflet)).sort((a, b) => a.top - b.top)) {
    let heading = headings.at(-1);
    if (!heading || section.top - heading.top > 60) headings.push((heading = { top: section.top, read: new Map() }));
    if (section.days) heading.read.set(`${section.days.from} ${section.days.to}`, section.days);
  }
  return headings.map((h) => ({ top: h.top, days: h.read.size === 1 ? [...h.read.values()][0] : null }));
}

/**
 * The offers on one page. `leaflet` is `{id, name, url, page, from, to}`; `drop(why, what)` is told
 * of every box left out.
 */
export function parseAuchanOffersPage(tsv, leaflet, drop = () => {}) {
  const passes = readPasses(tsv);
  if (ALCOHOL_PAGE_RX.test(pageText(tsv))) return [];
  const sections = daysByHeading(passes, leaflet);
  const offers = [];
  for (const found of boxesOf(passes)) {
    let days = leaflet;
    if (sections.length) {
      days = sections.filter((s) => s.top < found.anchor.top).at(-1)?.days;
      if (!days) {
        drop('under a day heading whose days were not read', `p${leaflet.page} box at ${Math.round(found.anchor.left)},${Math.round(found.anchor.top)}`);
        continue;
      }
    }
    const read = offerOf(found, leaflet, days);
    if (read.offer) offers.push(read.offer);
    else drop(read.why, `p${leaflet.page} ${read.what}`);
  }
  return offers;
}

/* ---------- the site ---------- */

const warsawDay = (date) =>
  new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Warsaw', year: 'numeric', month: '2-digit', day: '2-digit' }).format(date);

/**
 * The candidate PDFs that are there, asked for one at a time. Throws when none is and the storage did
 * not say "no such file" to every question: then nothing is known.
 */
async function findPdfs(now, fetchImpl, log, ended) {
  const found = [];
  let failed = 0;
  let failure = '';
  for (const url of auchanPdfCandidateUrls(now)) {
    try {
      const res = await fetchImpl(url, { method: 'HEAD', signal: AbortSignal.timeout(15_000) });
      if (res.status === 200) {
        const stamp = res.headers?.get?.('last-modified') ?? '';
        const put = Date.parse(stamp);
        if (stamp && ended[url] === stamp) log(`Auchan: ${url} had ended when last read, not downloaded again`);
        else if (put && now.getTime() - put > STALE_UPLOAD_DAYS * 86_400_000) log(`Auchan: ${url} is old, not downloaded`);
        else found.push({ url, stamp });
      } else if (res.status !== 404 && res.status !== 410) {
        failed += 1;
        failure = `HTTP ${res.status}`;
      }
    } catch (error) {
      failed += 1;
      failure = error.message;
    }
    // Three failures in a row's worth: the storage is down, so it is not asked fifty times.
    if (failed >= 3 && !found.length) break;
    if (fetchImpl === fetch) await new Promise((done) => setTimeout(done, HEAD_PAUSE_MS));
  }
  if (!found.length && failed) throw new Error(`Auchan: the leaflet storage could not be read (${failure})`);
  return found;
}

/**
 * The offers of the Auchan leaflets that have not ended. `[]` when there is none, which is logged;
 * throws when the site cannot be read, or a current leaflet gives no offer at all.
 *
 * `ended` is filled with the PDFs found to be over (address → upload time) and, given again, spares
 * downloading them: each is some 56 MB.
 *
 * @param {{now?:Date, ended?:Object<string,string>, fetchImpl?:typeof fetch, ocrTsv?:(jpeg:Buffer)=>Promise<string>, log?:(message:string)=>void}} [options]
 * @returns {Promise<import('./offer.js').ChainOffer[]>}
 */
export async function readAuchanOffers({ now = new Date(), fetchImpl = fetch, ocrTsv = tesseractTsv, log = console.warn, ended = {} } = {}) {
  const today = warsawDay(now);
  const dropped = new Map();
  const drop = (why, what) => {
    if (!dropped.has(why)) dropped.set(why, []);
    dropped.get(why).push(what);
  };
  const found = new Map();
  let current = 0;

  for (const { url, stamp } of await findPdfs(now, fetchImpl, log, ended)) {
    const [, year, month, id] = /\/(20\d\d)\/(\d\d)\/(\d+)_INTERNET\.pdf$/.exec(url) ?? [];
    const images = pdfPageImages(await fetchBytes(url, { fetchImpl, timeoutMs: 180_000 }));
    if (!images.length) throw new Error(`Auchan: no page pictures in ${url}`);

    // The cover and the back cover first: an ended leaflet costs two pages of OCR, not fifty.
    const covers = images[0].page ? [...new Set([images[0], images.at(-1)])] : images;
    const read = new Map();
    for (const image of covers) read.set(image, await ocrTsv(image.jpeg));
    const days = readLeafletDays(
      covers.map((image) => pageText(read.get(image))),
      year ? { year: Number(year), month: Number(month) } : null
    );
    if (!days) {
      log(`Auchan ${id}: the first and last day were not read, so nothing is taken from it`);
      continue;
    }
    if (days.to < today) {
      log(`Auchan ${id}: ended ${days.to}`);
      if (stamp) ended[url] = stamp;
      continue;
    }

    current += 1;
    for (const image of images) {
      const tsv = read.get(image) ?? (await ocrTsv(image.jpeg));
      const leaflet = { id, name: `Gazetka Auchan ${id}`, url: AUCHAN_LEAFLETS_URL, page: image.page, ...days };
      for (const offer of parseAuchanOffersPage(tsv, leaflet, drop)) {
        const key = `${offer.name.toLowerCase()}|${offer.from}|${offer.to}`;
        const before = found.get(key);
        if (!before) found.set(key, offer);
        else if (before.price !== offer.price) found.set(key, { ...before, disputed: true });
      }
    }
  }

  for (const [why, what] of dropped) log(`Auchan: left out ${what.length} (${why}): ${what.slice(0, 8).join('; ')}`);
  const offers = [...found.values()].filter((o) => {
    if (o.disputed) log(`Auchan: left out ${o.name} (two prices in one week)`);
    return !o.disputed;
  });
  if (!current) log('Auchan: no current leaflet');
  else if (!offers.length) throw new Error('Auchan: no offer could be read from the current leaflet');
  return offers;
}

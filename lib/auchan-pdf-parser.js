/**
 * Auchan Poland publishes its national hypermarket weekly leaflet as a plain PDF on Azure Blob
 * Storage — `https://aristorsmi001.blob.core.windows.net/cms-content/pl/<YYYY>/<MM>/<NNNN>_INTERNET.pdf`
 * — and every page of it is a single raw `/DCTDecode` JPEG with `/Font = 0`: there is no text layer
 * at all. Blix, meanwhile, serves `window.offers = []` for all Auchan leaflets while still listing
 * the full-page JPEGs in `window.leaflet.pages`, which is why the app kept falling back to a
 * handful of hardcoded Auchan defaults.
 *
 * This module turns both of those into offers:
 *   - `extractJpegsFromPdfBuffer`  — pull the page JPEGs out of the PDF with a linear buffer scan
 *   - `extractBlixLeafletPageUrls` — the same page images from a Blix leaflet page, as a fallback
 *   - `discoverActiveAuchanPdfUrls` — find this week's catalogue number without hardcoding it
 *   - `parseAuchanPageTsv`         — read promo boxes out of Tesseract's TSV for one page image
 *
 * Pure ES module: no external npm packages, no filesystem. Network is only touched by
 * `discoverActiveAuchanPdfUrls`, whose `fetchImpl` is injectable so it stays testable.
 */
import {
  canonicalPhotoForIngredient,
  classify,
  matchOfferToIngredient,
  normalize,
  parsePromoBannerText,
  resolvePromoPackSize,
} from './promo-mechanics.js';

// ---------------------------------------------------------------------------
// 1. Page JPEGs out of the PDF
// ---------------------------------------------------------------------------

const DCT_MARKER = '/DCTDecode';
/** Smaller DCT streams in an Auchan leaflet are logos and icons, not a scanned page. */
const MIN_PAGE_JPEG_BYTES = 80_000;

/**
 * Every full-page JPEG stored as a raw `/DCTDecode` stream in `pdfBuffer`.
 *
 * Deliberately a linear `Buffer.indexOf` walk rather than a regex: a 50 MB leaflet would make any
 * `stream([\s\S]*?)endstream` pattern backtrack catastrophically, and binary JPEG bytes are not
 * safe to put through a string regex in the first place.
 */
export function extractJpegsFromPdfBuffer(pdfBuffer, { minBytes = MIN_PAGE_JPEG_BYTES } = {}) {
  const buf = Buffer.isBuffer(pdfBuffer) ? pdfBuffer : Buffer.from(pdfBuffer ?? []);
  const jpegs = [];
  let cursor = 0;

  while (cursor < buf.length) {
    const dct = buf.indexOf(DCT_MARKER, cursor, 'latin1');
    if (dct === -1) break;

    // `/DCTDecode` lives in the stream dictionary, so the payload starts at the next `stream`.
    const streamKeyword = buf.indexOf('stream', dct, 'latin1');
    if (streamKeyword === -1) break;

    let start = streamKeyword + 'stream'.length;
    if (buf[start] === 0x0d) start += 1;
    if (buf[start] === 0x0a) start += 1;

    const end = buf.indexOf('endstream', start, 'latin1');
    if (end === -1) break;

    // Writers put an EOL between the payload and `endstream`; it is not part of the JPEG.
    let payloadEnd = end;
    if (buf[payloadEnd - 1] === 0x0a) payloadEnd -= 1;
    if (buf[payloadEnd - 1] === 0x0d) payloadEnd -= 1;

    const jpeg = buf.subarray(start, payloadEnd);
    // SOI marker + a page-sized payload: anything else is a logo, an ICC profile or a mask.
    if (jpeg.length > minBytes && jpeg[0] === 0xff && jpeg[1] === 0xd8) {
      jpegs.push(Buffer.from(jpeg));
    }
    cursor = end + 'endstream'.length;
  }

  return jpegs;
}

// ---------------------------------------------------------------------------
// 2. Finding this week's catalogue PDF
// ---------------------------------------------------------------------------

const AUCHAN_PDF_BASE = 'https://aristorsmi001.blob.core.windows.net/cms-content/pl';
/** `2617_INTERNET.pdf` is the leaflet valid in the week of 2026-12-03. */
const BASE_CATALOG_NUMBER = 2617;
const BASE_WEEK_MS = Date.UTC(2026, 11, 3);
const CATALOG_NUMBER_SPREAD = 8;
const WEEK_MS = 7 * 86_400_000;

const pad2 = (n) => String(n).padStart(2, '0');

function auchanPdfUrl(year, month, number) {
  return `${AUCHAN_PDF_BASE}/${year}/${pad2(month)}/${number}_INTERNET.pdf`;
}

/**
 * The catalogue numbers plausibly active around `now`. Auchan increments the number by one every
 * week, so the current week's number is derived from the verified 2026-12-03 → 2617 anchor and
 * probed with a ±8 cushion; nothing has to be edited by hand week after week.
 */
export function auchanCatalogNumberRange(now = new Date()) {
  const weeks = Math.floor((now.getTime() - BASE_WEEK_MS) / WEEK_MS);
  const center = BASE_CATALOG_NUMBER + weeks;
  const numbers = [];
  for (let n = center - CATALOG_NUMBER_SPREAD; n <= center + CATALOG_NUMBER_SPREAD; n += 1) {
    if (n > 0) numbers.push(n);
  }
  return numbers;
}

/** Current month plus the adjacent ones, because a leaflet can straddle a month boundary. */
function auchanMonthsToProbe(now) {
  const months = [];
  for (const offset of [0, -1, 1]) {
    const d = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth() + offset, 1));
    months.push({ year: d.getUTCFullYear(), month: d.getUTCMonth() + 1 });
  }
  return months;
}

/** Every `<YYYY>/<MM>/<NNNN>_INTERNET.pdf` URL worth a HEAD request around `now`. */
export function auchanPdfCandidateUrls(now = new Date()) {
  const numbers = auchanCatalogNumberRange(now);
  const urls = [];
  const seen = new Set();
  for (const { year, month } of auchanMonthsToProbe(now)) {
    for (const number of numbers) {
      const url = auchanPdfUrl(year, month, number);
      if (seen.has(url)) continue;
      seen.add(url);
      urls.push(url);
    }
  }
  return urls;
}

function explicitUrlsFromEnv() {
  return String(process.env.AUCHAN_PDF_URLS ?? '')
    .split(',')
    .map((u) => u.trim())
    .filter(Boolean);
}

/** Runs `worker` over `items` with at most `concurrency` requests in flight. */
async function probePool(items, worker, concurrency) {
  let next = 0;
  const take = async () => {
    while (next < items.length) {
      const i = next;
      next += 1;
      await worker(items[i]);
    }
  };
  await Promise.all(Array.from({ length: Math.min(concurrency, items.length) }, take));
}

/**
 * The Auchan leaflet PDFs that are live right now: anything passed in explicitly (CLI flag or
 * `AUCHAN_PDF_URLS`) first, then whichever probed candidate URLs answer HTTP 200 to a HEAD request.
 */
export async function discoverActiveAuchanPdfUrls({
  now = new Date(),
  explicitUrls = [],
  fetchImpl = fetch,
  timeoutMs = 3500,
  concurrency = 8,
} = {}) {
  const found = [];
  const seen = new Set();
  const add = (url) => {
    if (url && !seen.has(url)) {
      seen.add(url);
      found.push(url);
    }
  };

  for (const url of [...explicitUrls, ...explicitUrlsFromEnv()]) add(url);

  const candidates = auchanPdfCandidateUrls(now).filter((u) => !seen.has(u));
  const live = new Set();
  await probePool(
    candidates,
    async (url) => {
      try {
        const res = await fetchImpl(url, { method: 'HEAD', signal: AbortSignal.timeout(timeoutMs) });
        const type = String(res?.headers?.get?.('content-type') ?? '');
        if (res?.status === 200 && (!type || /pdf|octet-stream/i.test(type))) live.add(url);
      } catch {
        // an unpublished catalogue number simply 404s or times out
      }
    },
    concurrency
  );

  for (const url of candidates) {
    if (live.has(url)) add(url);
  }
  return found;
}

// ---------------------------------------------------------------------------
// 3. Blix page images, when `window.offers` is empty
// ---------------------------------------------------------------------------

/** Reads the `{…}` that starts at `from`, honouring strings and escapes, or `null`. */
function sliceJsonObject(text, from) {
  const open = text.indexOf('{', from);
  if (open === -1) return null;
  let depth = 0;
  let inString = false;
  let escaped = false;
  for (let i = open; i < text.length; i += 1) {
    const ch = text[i];
    if (inString) {
      if (escaped) escaped = false;
      else if (ch === '\\') escaped = true;
      else if (ch === '"') inString = false;
      continue;
    }
    if (ch === '"') inString = true;
    else if (ch === '{') depth += 1;
    else if (ch === '}') {
      depth -= 1;
      if (depth === 0) return text.slice(open, i + 1);
    }
  }
  return null;
}

function formatValidLabelFromDateEnd(dateEnd) {
  const raw = typeof dateEnd === 'string' ? dateEnd : dateEnd?.date;
  if (typeof raw === 'string' && raw.length >= 10) {
    const [, mm, dd] = raw.slice(0, 10).split('-');
    if (mm && dd) return `Do ${dd}.${mm}`;
  }
  return 'Gazetka tygodnia';
}

/**
 * The high-res page images of a Blix leaflet, for the Auchan leaflets where `window.offers` is an
 * empty array and the pages are the only thing left to read. `$$$EXT$$$` / `$$$BUCKET$$$` are the
 * placeholders Blix's own viewer fills in; `bucket=2000` is its largest rendition.
 *
 * Page 0 is the marketing cover (no promo boxes at all), so it is dropped by default.
 */
export function extractBlixLeafletPageUrls(leafletHtml, { skipCover = true } = {}) {
  const html = String(leafletHtml ?? '');
  const offersMatch = html.match(/window\.offers\s*=\s*(\[[^\r\n]*\])/);
  const offersEmpty = !offersMatch || /^\[\s*\]$/.test(offersMatch[1].trim());

  const marker = html.search(/window\.leaflet\s*=/);
  if (marker === -1) return { offersEmpty, pageUrls: [], validLabel: 'Gazetka tygodnia' };

  const raw = sliceJsonObject(html, marker);
  let leaflet = null;
  try {
    leaflet = raw ? JSON.parse(raw) : null;
  } catch {
    leaflet = null;
  }
  if (!leaflet) return { offersEmpty, pageUrls: [], validLabel: 'Gazetka tygodnia' };

  const pages = Array.isArray(leaflet.pages) ? leaflet.pages : [];
  const urls = pages
    .map((p) => String(p?.image_url ?? p?.imageUrl ?? ''))
    .filter(Boolean)
    .map((u) => u.replace(/\$\$\$EXT\$\$\$/g, 'jpg').replace(/\$\$\$BUCKET\$\$\$/g, '2000'));

  return {
    offersEmpty,
    pageUrls: skipCover && urls.length > 1 ? urls.slice(1) : urls,
    validLabel: formatValidLabelFromDateEnd(leaflet.date_end ?? leaflet.dateEnd),
  };
}

// ---------------------------------------------------------------------------
// 4. Promo boxes out of one page's Tesseract TSV
// ---------------------------------------------------------------------------

/**
 * Every promo box on an Auchan page follows the same typography, top to bottom:
 *
 *     ┌ yellow banner ─ "48% TANIEJ" / "60% TANIEJ! DRUGI PRODUKT" / "Z KARTĄ SKARBONKA 20% TANIEJ"
 *     │ price box      ─ "5,75*"  then the big "2 95 kg"
 *     │ Omnibus line   ─ "* Cena sprzed pierwszego zastosowania obniżki."   ← the anchor
 *     └ product title  ─ "Jabłka Red Prince polskie 1 kg"
 *
 * The Omnibus small print is the one element printed in a fixed place for every discounted box, so
 * it is what we anchor on: the title is the block directly below it in the same column, the banner
 * and prices are the lines directly above it. `SUPERCENA` boxes carry no Omnibus line (the price is
 * not a reduction), so their white price box anchors them instead.
 */

const OMNIBUS_RX = /cena sprzed pierwszego|najni[zż]sza cena z 30 dni/i;
const SUPERCENA_RX = /supercena/i;
const SECOND_CHEAPER_BANNER_RX = /drugi ta[nń]szy produkt/i;
const FINE_PRINT_RX =
  /^(?:cena za|cena przy zakupie 1|najni[zż]sza cena|kraj pochodzenia|wym\.:|produkt dost[ęe]pny|oferta wa[zż]na)/i;

const REGULAR_PRICE_STAR_RX = /(\d{1,3})[,.](\d{2})\s*\*/;
const NO_CARD_PRICE_RX = /cena bez karty[^0-9]{0,14}(\d{1,3})[,.](\d{2})/i;
const DECIMAL_PRICE_RX = /(?:^|[^\d])(\d{1,3})[,.](\d{2})(?![\d*])/;
/** The big price is set as an integer and a raised 2-digit grosze part: "17 89", "2 95", "59 98". */
const SPLIT_PRICE_RX = /(?:^|\s)(\d{1,3})\s+(\d{2})(?=\s|$)/;
const PRICE_UNIT_RX = /\b(kg|szt\.?|opak\.?|100\s*g|100\s*ml|kpl\.?|p[ąa]czek|paczek|l)\b/i;
const PERCENT_OFF_RX = /(\d{1,3})\s*%\s*ta[nń]iej/i;

/** Tesseract TSV → one record per text line, with its bounding box and joined text. */
export function parseTsvLines(tsvText) {
  const rows = String(tsvText ?? '').split(/\r?\n/);
  const byLine = new Map();
  let pageWidth = 0;
  let pageHeight = 0;

  for (const row of rows) {
    const cols = row.split('\t');
    if (cols.length < 12) continue;
    const level = Number(cols[0]);
    if (!Number.isFinite(level)) continue;

    const [left, top, width, height] = [cols[6], cols[7], cols[8], cols[9]].map(Number);
    if (level === 1) {
      pageWidth = Math.max(pageWidth, width || 0);
      pageHeight = Math.max(pageHeight, height || 0);
      continue;
    }
    if (level !== 5) continue;

    const text = cols.slice(11).join('\t').trim();
    if (!text) continue;

    const key = `${cols[1]}|${cols[2]}|${cols[3]}|${cols[4]}`;
    const line = byLine.get(key);
    if (!line) {
      byLine.set(key, {
        key,
        left,
        top,
        right: left + width,
        bottom: top + height,
        words: [text],
      });
    } else {
      line.left = Math.min(line.left, left);
      line.top = Math.min(line.top, top);
      line.right = Math.max(line.right, left + width);
      line.bottom = Math.max(line.bottom, top + height);
      line.words.push(text);
    }
  }

  const lines = [...byLine.values()].map((line) => ({
    left: line.left,
    top: line.top,
    right: line.right,
    bottom: line.bottom,
    centerX: (line.left + line.right) / 2,
    text: line.words.join(' '),
  }));
  lines.sort((a, b) => a.top - b.top || a.left - b.left);

  for (const line of lines) {
    pageWidth = Math.max(pageWidth, line.right);
    pageHeight = Math.max(pageHeight, line.bottom);
  }
  return { lines, pageWidth, pageHeight };
}

/**
 * Auchan prints the percentage before the mechanic ("60% TANIEJ! DRUGI PRODUKT") and leaves the
 * unit off its multi-buy wording ("PRZY ZAKUPIE 2"), while `parsePromoBannerText` expects the
 * Biedronka/Lidl phrasing. Rewriting the banner is cheaper than teaching the shared parser a second
 * word order.
 */
export function canonicalizeAuchanBanner(text) {
  return String(text ?? '')
    .replace(
      /(\d{1,3})\s*%\s*ta[nń]iej!?\s*(drugi(?:\s+ta[nń]szy)?(?:\s+produkt)?)/gi,
      (_m, pct, mechanic) => `${mechanic} ${pct}% taniej`
    )
    .replace(
      /(przy zakupie\s*)(\d+)(?!\s*(?:szt|opak|butel|pusz))/gi,
      (_m, lead, qty) => `${lead}${qty} szt.`
    )
    .replace(/\s+/g, ' ')
    .trim();
}

function parsePriceParts(whole, grosze) {
  const value = Number(`${whole}.${grosze}`);
  return Number.isFinite(value) && value > 0 ? Math.round(value * 100) / 100 : null;
}

/** `resolvePromoPackSize` reads per-kg / per-100 g cues out of the name, so spell them out. */
function unitCue(unitText) {
  const unit = normalize(unitText);
  if (/^kg$/.test(unit)) return ' /kg';
  if (/^100\s*g$/.test(unit)) return ' za 100 g';
  if (/^100\s*ml$/.test(unit)) return ' za 100 ml';
  return '';
}

/** Regular price, promo price and the unit the promo price is per, from the lines above an anchor. */
function readPriceRegion(regionLines) {
  let regularPrice = null;
  let promoPrice = null;
  let priceUnitText = '';
  let fallbackPrice = null;

  for (let i = 0; i < regionLines.length; i += 1) {
    const text = regionLines[i].text;

    if (regularPrice == null) {
      const star = REGULAR_PRICE_STAR_RX.exec(text);
      if (star) regularPrice = parsePriceParts(star[1], star[2]);
      else {
        const noCard = NO_CARD_PRICE_RX.exec(text);
        if (noCard) regularPrice = parsePriceParts(noCard[1], noCard[2]);
      }
    }

    if (promoPrice != null) continue;

    // The unit can be set on the same line as the price or on the line right under it.
    const withNext = `${text} ${regionLines[i + 1]?.text ?? ''}`;
    const unit = PRICE_UNIT_RX.exec(withNext);
    const stripped = text.replace(REGULAR_PRICE_STAR_RX, ' ').replace(NO_CARD_PRICE_RX, ' ');

    const split = SPLIT_PRICE_RX.exec(stripped);
    const decimal = DECIMAL_PRICE_RX.exec(stripped);
    const candidate = split ? parsePriceParts(split[1], split[2]) : decimal ? parsePriceParts(decimal[1], decimal[2]) : null;
    if (candidate == null) continue;

    if (unit) {
      promoPrice = candidate;
      priceUnitText = unit[1];
    } else if (fallbackPrice == null) {
      fallbackPrice = candidate;
    }
  }

  if (promoPrice == null) promoPrice = fallbackPrice;
  return { regularPrice, promoPrice, priceUnitText };
}

function shortHash(text) {
  let h = 0;
  for (let i = 0; i < text.length; i += 1) {
    h = (h * 31 + text.charCodeAt(i)) >>> 0;
  }
  return h.toString(16).padStart(8, '0');
}

/**
 * The grocery promos printed on one Auchan leaflet page, read from Tesseract's TSV output
 * (`tesseract page.jpg stdout -l pol+eng --psm 11 tsv`).
 *
 * Only `classify() === 'FOOD'` titles survive, which keeps the household groceries Auchan sells
 * next to food (toilet paper, kitchen towel, laundry capsules, dish soap, foil) and drops the toys,
 * kettles, air fryers, hair dryers, mops and Christmas baubles sharing the same pages.
 */
export function parseAuchanPageTsv(
  tsvText,
  { pageNumber = 1, validLabel = 'Gazetka tygodnia', storeId = 'auchan' } = {}
) {
  const { lines, pageWidth, pageHeight } = parseTsvLines(tsvText);
  if (lines.length === 0 || pageWidth <= 0 || pageHeight <= 0) return [];

  const titleColumnSlack = pageWidth * 0.24;
  const titleReach = pageHeight * 0.16;
  const priceColumnSlack = pageWidth * 0.25;
  const priceReach = pageHeight * 0.22;

  const isAnchorLine = (line) =>
    OMNIBUS_RX.test(line.text) || SUPERCENA_RX.test(line.text) || SECOND_CHEAPER_BANNER_RX.test(line.text);
  const isPriceLike = (text) =>
    SPLIT_PRICE_RX.test(text) || DECIMAL_PRICE_RX.test(text) || PRICE_UNIT_RX.test(text);

  /**
   * A `SUPERCENA` box prints banner → price → title, so the boundary between "prices above" and
   * "title below" is the bottom of its price box, not of the banner word itself. Walk down over the
   * contiguous price lines of the same column to find it.
   */
  function priceBoxBottom(line) {
    let bottom = line.bottom;
    for (let guard = 0; guard < 6; guard += 1) {
      const next = lines.find(
        (other) =>
          other.top - bottom > 0 &&
          other.top - bottom < pageHeight * 0.05 &&
          other.bottom > bottom &&
          Math.abs(other.left - line.left) < titleColumnSlack &&
          isPriceLike(other.text)
      );
      if (!next) break;
      bottom = next.bottom;
    }
    return bottom;
  }

  // `{ left, priceTop, titleTop, centerX }`: prices are read above `priceTop`, the title below
  // `titleTop`. For an Omnibus line those straddle the line itself; for a SUPERCENA box both sit
  // under its price box.
  const anchors = [];
  for (const line of lines) {
    if (OMNIBUS_RX.test(line.text)) {
      anchors.push({ left: line.left, priceTop: line.top, titleTop: line.bottom, centerX: line.centerX });
      continue;
    }
    // A SUPERCENA / "DRUGI TAŃSZY PRODUKT" box prints no Omnibus line of its own (its price is not a
    // reduction), so it anchors itself — unless an Omnibus line right under it already anchors it.
    if (SUPERCENA_RX.test(line.text) || SECOND_CHEAPER_BANNER_RX.test(line.text)) {
      const omnibusBelow = lines.some(
        (other) =>
          OMNIBUS_RX.test(other.text) &&
          Math.abs(other.centerX - line.centerX) < priceColumnSlack &&
          other.top > line.top &&
          other.top - line.bottom < priceReach
      );
      if (omnibusBelow) continue;
      const bottom = priceBoxBottom(line);
      anchors.push({ left: line.left, priceTop: bottom, titleTop: bottom, centerX: line.centerX });
    }
  }

  const promos = [];
  const seenTitles = new Set();

  anchors.forEach((anchor, anchorIndex) => {
    // Title block: the bold lines directly under the anchor, in the same column, stopping at the
    // fine print or at the next box's anchor.
    const titleLines = [];
    const titleCandidates = lines
      .filter(
        (line) =>
          line.top - anchor.titleTop > 0 &&
          line.top - anchor.titleTop < titleReach &&
          Math.abs(line.left - anchor.left) < titleColumnSlack
      )
      .sort((a, b) => a.top - b.top);
    for (const line of titleCandidates) {
      if (isAnchorLine(line) || FINE_PRINT_RX.test(line.text.trim())) break;
      titleLines.push(line);
    }
    const title = titleLines
      .map((l) => l.text)
      .join(' ')
      .replace(/\s+/g, ' ')
      .trim();
    if (title.length < 4) return;
    if (classify(title) !== 'FOOD') return;

    const titleKey = normalize(title);
    if (seenTitles.has(titleKey)) return;
    seenTitles.add(titleKey);

    // Price & mechanic region: banner, struck-through price and big price, directly above.
    const priceLines = lines
      .filter(
        (line) =>
          anchor.priceTop - line.top > 0 &&
          anchor.priceTop - line.top < priceReach &&
          Math.abs(line.centerX - anchor.centerX) < priceColumnSlack
      )
      .sort((a, b) => a.top - b.top);

    const { regularPrice, promoPrice, priceUnitText } = readPriceRegion(priceLines);
    if (promoPrice == null) return;

    const finePrintLines = titleCandidates.filter((line) => FINE_PRINT_RX.test(line.text.trim()));

    const bannerText = canonicalizeAuchanBanner(
      [...priceLines, ...finePrintLines].map((l) => l.text).join(' ')
    );

    let discountPct = 0;
    const printedPct = PERCENT_OFF_RX.exec(bannerText);
    if (printedPct) discountPct = Number(printedPct[1]);
    else if (regularPrice && regularPrice > promoPrice) {
      discountPct = Math.round((1 - promoPrice / regularPrice) * 100);
    }
    discountPct = Math.max(0, Math.min(90, discountPct));

    const mechanics = parsePromoBannerText(bannerText, Math.round(promoPrice * 100), discountPct);
    const matcher = matchOfferToIngredient(title);
    const pack = resolvePromoPackSize(`${title}${unitCue(priceUnitText)}`, matcher, promoPrice);
    const finalPromoPrice = mechanics.promoPrice ?? promoPrice;
    const printedRegular = regularPrice ?? mechanics.regularPrice;
    const finalDiscount = mechanics.discountPercent || discountPct;
    // Only a printed "-30%" with no printed regular price: the regular price follows from it.
    const finalRegularPrice =
      printedRegular ??
      (finalDiscount > 0 && finalDiscount < 90 && finalPromoPrice > 0
        ? Math.round((finalPromoPrice / (1 - finalDiscount / 100)) * 100) / 100
        : finalPromoPrice);

    promos.push({
      id: `auchan_pdf_p${pageNumber}_${anchorIndex}_${shortHash(titleKey)}`,
      storeId,
      ingredientId: matcher?.id || '',
      productTitlePl: title.slice(0, 80),
      productTitleUk: matcher ? `${matcher.nameUk} · ${title}`.slice(0, 64) : title.slice(0, 80),
      packQty: pack.qty,
      packUnitCode: pack.unitCode,
      promoPrice: finalPromoPrice,
      regularPrice: finalRegularPrice,
      discountPercent: finalDiscount,
      // Every number here is printed on the leaflet page: its "-30%", its "*" price, its banner.
      discountSource: finalDiscount > 0 ? 'leaflet' : '',
      validLabel,
      imageUrl: canonicalPhotoForIngredient(matcher?.id),
      mechanicType: mechanics.mechanicType || 'SINGLE_DISCOUNT',
      minBuyQty: mechanics.minBuyQty ?? 1,
      freeQty: mechanics.freeQty ?? 0,
      secondDiscountPercent: mechanics.secondDiscountPercent ?? 0,
      promoBadgePl: mechanics.promoBadgePl || '',
      promoBadgeUk: mechanics.promoBadgeUk || '',
      loyaltyCard: mechanics.loyaltyCard || '',
      limitLabel: mechanics.limitLabel || '',
      sourcePage: pageNumber,
    });
  });

  return promos;
}

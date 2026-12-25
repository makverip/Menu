/**
 * Auchan publishes its weekly leaflet as a PDF on its own storage,
 * `https://aristorsmi001.blob.core.windows.net/cms-content/pl/<YYYY>/<MM>/<NNNN>_INTERNET.pdf`.
 * Where this week's one may lie, and its page pictures. The offers are read in lib/chains/auchan.js.
 */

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

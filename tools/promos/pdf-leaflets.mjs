#!/usr/bin/env node
/**
 * Promotions from image-only PDF leaflets — stores whose weekly gazetka Blix does not index
 * (Auchan's Hipermarket/Supermarket leaflets have no product data on Blix at all).
 *
 *   1. find the current leaflets and their direct PDF links on gazetkipromocyjne.net;
 *   2. OCR every page locally with RapidOCR (free, CPU only — see pdf_leaflets/ocr_leaflet.py);
 *   3. group the OCR text boxes into offers (pdf-offer-extractor.mjs).
 *
 *   node tools/promos/pdf-leaflets.mjs --out dist/promos/pdf-offers.json
 *
 * OCR results are cached per PDF in .cache/pdf-ocr/, so a leaflet is OCR'd only once however
 * often the workflow runs. Set PDF_OCR_PYTHON to the interpreter that has the requirements
 * from pdf_leaflets/requirements.txt (default: python3, or python on Windows).
 */
import { execFile } from 'node:child_process';
import { createHash } from 'node:crypto';
import { mkdir, readdir, readFile, rm, stat, writeFile } from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { promisify } from 'node:util';
import { isNonFoodLeaflet } from './promo-mechanics.mjs';
import { extractOffersFromOcrPages } from './pdf-offer-extractor.mjs';

const execFileAsync = promisify(execFile);
const HERE = path.dirname(fileURLToPath(import.meta.url));
const OCR_SCRIPT = path.join(HERE, 'pdf_leaflets', 'ocr_leaflet.py');
const CACHE_DIR = path.resolve(process.cwd(), '.cache', 'pdf-ocr');
const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36';
const UPCOMING_DAYS = 3;
const MAX_PDF_BYTES = 150 * 1024 * 1024;

/** Stores read from PDF leaflets, and where their leaflet list lives. */
export const PDF_LEAFLET_SOURCES = [
  {
    storeId: 'auchan',
    listingUrl: 'https://www.gazetkipromocyjne.net/auchan/',
    // Only the weekly grocery leaflets; themed catalogues (toys, gifts, decorations) are skipped.
    leafletTitleRx: /gazetka auchan (hipermarket|supermarket)/i,
  },
];

function sha1(text) {
  return createHash('sha1').update(text).digest('hex');
}

function parsePlDate(ddmmyyyy, endOfDay) {
  const m = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(String(ddmmyyyy).trim());
  if (!m) return null;
  const [, dd, mm, yyyy] = m;
  return new Date(`${yyyy}-${mm}-${dd}T${endOfDay ? '23:59:59' : '00:00:00'}`);
}

/**
 * Leaflets listed on a gazetkipromocyjne.net store page: each one is a cover button labelled
 * "Przeglądaj gazetkę Auchan, 03/12/2026 – 09/12/2026, Gazetka Auchan Hipermarket" followed by its
 * preview panel, which links the leaflet's PDF.
 */
export function parseGazetkiListing(html) {
  const entries = [];
  const rx =
    /aria-label="Przeglądaj gazetkę [^,"]+, (\d{2}\/\d{2}\/\d{4}) – (\d{2}\/\d{2}\/\d{4}), ([^"]*)"[\s\S]*?class="newspapper-preview"([\s\S]*?)(?=aria-label="Przeglądaj gazetkę|$)/g;
  for (const m of String(html).matchAll(rx)) {
    const pdf = /https?:\/\/[^"'\s]+?\.pdf|\/wp-content\/uploads\/pdf\/[^"'\s]+?\.pdf/.exec(m[4]);
    if (!pdf) continue;
    const title = m[3].replace(/&amp;/g, '&').trim();
    entries.push({
      title: title.replace(/^Oferta zakończona,\s*/i, ''),
      ended: /^Oferta zakończona/i.test(title),
      start: parsePlDate(m[1], false),
      end: parsePlDate(m[2], true),
      pdfUrl: pdf[0].startsWith('http') ? pdf[0] : `https://www.gazetkipromocyjne.net${pdf[0]}`,
    });
  }
  return entries;
}

/** Leaflets valid now or starting within [UPCOMING_DAYS], matching the source's title filter. */
export function selectCurrentLeaflets(entries, source, now = new Date()) {
  const maxStart = new Date(now.getTime() + UPCOMING_DAYS * 86_400_000);
  const seen = new Set();
  return entries.filter((e) => {
    if (e.ended || !e.start || !e.end) return false;
    if (e.end < now || e.start > maxStart) return false;
    if (isNonFoodLeaflet(e.title)) return false;
    if (source.leafletTitleRx && !source.leafletTitleRx.test(e.title)) return false;
    if (seen.has(e.pdfUrl)) return false;
    seen.add(e.pdfUrl);
    return true;
  });
}

async function fetchText(url) {
  const res = await fetch(url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(30_000) });
  if (!res.ok) throw new Error(`GET ${url}: HTTP ${res.status}`);
  return res.text();
}

async function downloadPdf(url, file) {
  const res = await fetch(url, { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(180_000) });
  if (!res.ok) throw new Error(`GET ${url}: HTTP ${res.status}`);
  const buf = Buffer.from(await res.arrayBuffer());
  if (buf.length > MAX_PDF_BYTES) throw new Error(`${url}: ${buf.length} bytes is too large`);
  if (buf.subarray(0, 5).toString('latin1') !== '%PDF-') throw new Error(`${url}: not a PDF`);
  await writeFile(file, buf);
}

function pythonCommand() {
  return process.env.PDF_OCR_PYTHON || (process.platform === 'win32' ? 'python' : 'python3');
}

/** OCR boxes for a PDF, from the cache when this exact URL was already processed. */
async function ocrPdf(pdfUrl) {
  const key = sha1(pdfUrl);
  const cacheFile = path.join(CACHE_DIR, `${key}.json`);
  try {
    await stat(cacheFile);
    return { pages: JSON.parse(await readFile(cacheFile, 'utf8')).pages, cached: true };
  } catch {
    // not cached yet
  }

  await mkdir(CACHE_DIR, { recursive: true });
  const pdfFile = path.join(os.tmpdir(), `leaflet-${key}.pdf`);
  try {
    await downloadPdf(pdfUrl, pdfFile);
    await execFileAsync(pythonCommand(), [OCR_SCRIPT, pdfFile, cacheFile], {
      maxBuffer: 16 * 1024 * 1024,
      timeout: 60 * 60 * 1000,
    });
  } finally {
    await rm(pdfFile, { force: true });
  }
  return { pages: JSON.parse(await readFile(cacheFile, 'utf8')).pages, cached: false };
}

/** Every grocery-leaflet offer of one PDF-leaflet store, tagged with its leaflet's dates. */
export async function collectPdfLeafletOffers(source, now = new Date()) {
  const listing = parseGazetkiListing(await fetchText(source.listingUrl));
  const leaflets = selectCurrentLeaflets(listing, source, now);
  console.log(`[${source.storeId}/pdf] ${leaflets.length} current leaflet(s): ${leaflets.map((l) => l.title).join('; ')}`);

  const offers = [];
  for (const leaflet of leaflets) {
    try {
      const { pages, cached } = await ocrPdf(leaflet.pdfUrl);
      const extracted = extractOffersFromOcrPages(pages);
      console.log(
        `[${source.storeId}/pdf] ${leaflet.title}: ${pages.length} pages (${cached ? 'cached OCR' : 'OCR'}), ${extracted.length} offers`
      );
      for (const o of extracted) {
        offers.push({
          ...o,
          storeId: source.storeId,
          leafletTitle: leaflet.title,
          leafletKey: sha1(leaflet.pdfUrl).slice(0, 10),
          dateStart: leaflet.start.toISOString(),
          dateEnd: leaflet.end.toISOString(),
        });
      }
    } catch (err) {
      console.error(`[${source.storeId}/pdf] ${leaflet.title} failed:`, err.message || err);
    }
  }
  return offers;
}

/** Drops OCR results of leaflets that ended long ago, so the CI cache does not grow forever. */
async function pruneOcrCache(maxAgeDays = 30) {
  let files = [];
  try {
    files = await readdir(CACHE_DIR);
  } catch {
    return;
  }
  const cutoff = Date.now() - maxAgeDays * 86_400_000;
  for (const f of files) {
    const file = path.join(CACHE_DIR, f);
    try {
      if ((await stat(file)).mtimeMs < cutoff) await rm(file, { force: true });
    } catch {
      // ignore
    }
  }
}

async function main() {
  await pruneOcrCache();
  const i = process.argv.indexOf('--out');
  const outPath = path.resolve(i >= 0 ? process.argv[i + 1] : 'dist/promos/pdf-offers.json');
  const offers = [];
  for (const source of PDF_LEAFLET_SOURCES) {
    try {
      offers.push(...(await collectPdfLeafletOffers(source)));
    } catch (err) {
      console.error(`[${source.storeId}/pdf] failed:`, err.message || err);
    }
  }
  await mkdir(path.dirname(outPath), { recursive: true });
  await writeFile(outPath, JSON.stringify({ updatedAt: new Date().toISOString(), offers }, null, 1), 'utf8');
  console.log(`Wrote ${offers.length} PDF-leaflet offers -> ${outPath}`);
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main().catch((err) => {
    console.error(err.message || err);
    process.exit(1);
  });
}

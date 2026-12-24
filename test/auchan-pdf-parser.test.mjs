import test from 'node:test';
import assert from 'node:assert/strict';
import { auchanCatalogNumberRange, auchanPdfCandidateUrls, extractJpegsFromPdfBuffer } from '../lib/auchan-pdf-parser.js';

// ---------------------------------------------------------------------------
// extractJpegsFromPdfBuffer
// ---------------------------------------------------------------------------

/** A JPEG-ish payload: real SOI marker, then `size` bytes of filler. */
function fakeJpeg(size, fill = 0x41) {
  const buf = Buffer.alloc(size, fill);
  buf[0] = 0xff;
  buf[1] = 0xd8;
  return buf;
}

/** A minimal PDF whose page images are raw `/DCTDecode` streams, like Auchan's leaflet. */
function fakePdf(streams) {
  const parts = [Buffer.from('%PDF-1.4\n')];
  streams.forEach(({ filter, payload }, i) => {
    parts.push(Buffer.from(`${i + 1} 0 obj\n<< /Type /XObject /Subtype /Image /Filter ${filter} /Length ${payload.length} >>\nstream\r\n`));
    parts.push(payload);
    parts.push(Buffer.from('\nendstream\nendobj\n'));
  });
  parts.push(Buffer.from('%%EOF\n'));
  return Buffer.concat(parts);
}

test('extractJpegsFromPdfBuffer pulls full-page /DCTDecode JPEGs out of a PDF buffer', () => {
  const pageOne = fakeJpeg(120_000, 0x11);
  const pageTwo = fakeJpeg(200_000, 0x22);
  const pdf = fakePdf([
    { filter: '/DCTDecode', payload: pageOne },
    { filter: '/DCTDecode', payload: pageTwo },
  ]);

  const jpegs = extractJpegsFromPdfBuffer(pdf);
  assert.equal(jpegs.length, 2);
  assert.equal(jpegs[0].length, pageOne.length);
  assert.equal(jpegs[1].length, pageTwo.length);
  assert.ok(jpegs[0].equals(pageOne));
  assert.ok(jpegs[1].equals(pageTwo));
});

test('extractJpegsFromPdfBuffer skips logos, non-JPEG streams and other filters', () => {
  const page = fakeJpeg(150_000);
  const logo = fakeJpeg(4_000); // a real JPEG, but far too small to be a leaflet page
  const flate = Buffer.alloc(300_000, 0x7a); // no SOI marker
  const pdf = fakePdf([
    { filter: '/FlateDecode', payload: Buffer.alloc(400_000, 0x5a) },
    { filter: '/DCTDecode', payload: logo },
    { filter: '/DCTDecode', payload: page },
    { filter: '/DCTDecode', payload: flate },
  ]);

  const jpegs = extractJpegsFromPdfBuffer(pdf);
  assert.equal(jpegs.length, 1);
  assert.ok(jpegs[0].equals(page));
});

test('extractJpegsFromPdfBuffer tolerates a truncated trailing stream', () => {
  const pdf = Buffer.concat([
    fakePdf([{ filter: '/DCTDecode', payload: fakeJpeg(100_000) }]),
    Buffer.from('9 0 obj\n<< /Filter /DCTDecode >>\nstream\r\n'),
    fakeJpeg(90_000), // never closed by `endstream`
  ]);
  assert.equal(extractJpegsFromPdfBuffer(pdf).length, 1);
  assert.deepEqual(extractJpegsFromPdfBuffer(Buffer.alloc(0)), []);
});

// ---------------------------------------------------------------------------
// discoverActiveAuchanPdfUrls
// ---------------------------------------------------------------------------

const LIVE_PDF = 'https://aristorsmi001.blob.core.windows.net/cms-content/pl/2026/12/2617_INTERNET.pdf';

test('the catalogue number range rolls forward one per week from the verified 2617 anchor', () => {
  assert.ok(auchanCatalogNumberRange(new Date('2026-12-07T10:00:00Z')).includes(2617));
  // four weeks later the centre has moved to 2621, and 2617 has dropped out of the +-8 window
  assert.ok(auchanCatalogNumberRange(new Date('2027-01-04T10:00:00Z')).includes(2621));
  assert.ok(auchanCatalogNumberRange(new Date('2027-07-07T10:00:00Z')).includes(2648));
  assert.ok(!auchanCatalogNumberRange(new Date('2027-07-07T10:00:00Z')).includes(2617));
});

test('candidate URLs cover the current and adjacent months for every rolling catalogue number', () => {
  const urls = auchanPdfCandidateUrls(new Date('2026-12-07T10:00:00Z'));
  assert.ok(urls.includes(LIVE_PDF));
  assert.ok(urls.includes('https://aristorsmi001.blob.core.windows.net/cms-content/pl/2026/11/2617_INTERNET.pdf'));
  assert.ok(urls.includes('https://aristorsmi001.blob.core.windows.net/cms-content/pl/2027/01/2617_INTERNET.pdf'));
  assert.equal(new Set(urls).size, urls.length);
});

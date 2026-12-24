/**
 * Finds the printed words of a leaflet page by their letters: small areas of one colour standing in a
 * row, rows standing flush left under each other. Words are cut out letter by letter, so the photo
 * behind them never reaches the OCR.
 */
import sharp from 'sharp';
import { areas } from './biedronka-ocr.mjs';

const right = (b) => b.x + b.w;
const bottom = (b) => b.y + b.h;

/** Capital letters of the small print are about 11 px high, those of the largest names about 40. */
const MIN_LETTER = 7;
const MAX_LETTER = 52;

const INK = {
  white: (r, g, b) => Math.min(r, g, b) >= 200,
  dark: (r, g, b) => Math.max(r, g, b) <= 95,
};

function linesOf(page, ink) {
  const isInk = INK[ink];
  const { data, width, height } = page;
  const mask = new Uint8Array(width * height);
  for (let i = 0; i < mask.length; i += 1) mask[i] = isInk(data[i * 3], data[i * 3 + 1], data[i * 3 + 2]) ? 1 : 0;
  const parts = areas(width, height, (p) => mask[p] === 1, 3).filter((a) => a.h <= MAX_LETTER && a.w <= MAX_LETTER * 2.2);
  const letters = parts.filter((a) => a.h >= MIN_LETTER && a.w <= a.h * 2.6).sort((a, b) => a.x - b.x);

  // Letters → rows: the next letter stands close by at about the same height.
  const rows = [];
  for (const letter of letters) {
    let best = null;
    for (const row of rows) {
      const last = row.letters.at(-1);
      const gap = letter.x - right(last);
      // A comma is no letter here, so the gap may hold one and the space after it.
      if (gap > row.cap || gap < -row.h * 0.6) continue;
      const overlap = Math.min(bottom(letter), row.base) - Math.max(letter.y, row.base - row.h);
      if (overlap < Math.min(letter.h, row.h) * 0.6 || letter.h > row.h * 1.75 || letter.h < row.h * 0.4) continue;
      if (Math.abs(bottom(letter) - row.base) > row.h * 0.6) continue;
      if (!best || gap < letter.x - right(best.letters.at(-1))) best = row;
    }
    if (best) {
      best.letters.push(letter);
      const tall = best.letters.map((l) => l.h).sort((a, b) => a - b);
      best.h = tall[Math.floor(tall.length * 0.75)];
      best.cap = Math.min(best.h * 1.6, Math.max(...best.letters.map((l) => l.h)));
      const feet = best.letters.map(bottom).sort((a, b) => a - b);
      best.base = feet[Math.floor((feet.length - 1) / 2)];
    } else rows.push({ letters: [letter], h: letter.h, cap: letter.h, base: bottom(letter) });
  }
  return rows
    .filter((r) => r.letters.length >= 3)
    .map((r) => {
      const x = Math.min(...r.letters.map((l) => l.x));
      const y = Math.min(...r.letters.map((l) => l.y));
      // Capitals and b, d, k, l stand on the line and give its size; p and y hang below it.
      const tall = r.letters.filter((l) => bottom(l) <= r.base + 2).map((l) => l.h).sort((a, b) => a - b);
      const size = tall[Math.floor(tall.length * 0.9)] ?? r.h;
      return { ink, mask, parts, letters: r.letters, x, y, w: Math.max(...r.letters.map(right)) - x, h: Math.max(...r.letters.map(bottom)) - y, size, base: r.base, weight: strokeOf(r, mask, width) / size };
    });
}

/** Thickness of the strokes in pixels; as a share of the letters' height it tells bold names from kinds. */
function strokeOf(row, mask, width) {
  let area = 0;
  let edge = 0;
  for (const l of row.letters) {
    for (let y = l.y; y < bottom(l); y += 1) {
      for (let x = l.x; x < right(l); x += 1) {
        const p = y * width + x;
        if (!mask[p]) continue;
        area += 1;
        for (const q of [p - 1, p + 1, p - width, p + width]) if (!mask[q]) edge += 1;
      }
    }
  }
  return edge ? (2 * area) / edge : 0;
}

/** Lines standing flush left under each other, `{ x, y, w, h, lines }`, from the top down. */
export function textBlocks(page) {
  const blocks = [];
  for (const ink of ['white', 'dark']) {
    const open = [];
    for (const line of linesOf(page, ink).sort((a, b) => a.base - b.base)) {
      const block = open.find((b) => {
        const last = b.lines.at(-1);
        const step = line.base - last.base;
        const size = Math.max(line.size, last.size);
        return Math.abs(line.x - b.x) <= Math.max(5, size * 0.35) && step > size * 0.8 && step <= size * 1.9;
      });
      if (block) block.lines.push(line);
      else open.push({ ink, x: line.x, lines: [line] });
    }
    blocks.push(...open);
  }
  return blocks.map((b) => {
    const y = Math.min(...b.lines.map((l) => l.y));
    return { ...b, y, w: Math.max(...b.lines.map(right)) - b.x, h: Math.max(...b.lines.map(bottom)) - y };
  });
}

/** One line as a clean picture for the OCR: its letters, their dots and tails, and nothing else. */
export async function lineImage(page, line, capital = 34) {
  const pad = Math.ceil(line.size * 0.5);
  const x0 = Math.max(0, line.x - pad);
  const y0 = Math.max(0, line.y - pad);
  const w = Math.min(page.width, right(line) + pad) - x0;
  const h = Math.min(page.height, bottom(line) + pad) - y0;
  const keep = new Uint8Array(w * h);
  const mine = new Set(line.letters);
  for (const part of line.parts) {
    if (right(part) < line.x - 1 || part.x > right(line) + line.size * 0.4) continue;
    const isMark = part.h <= line.size * 0.6 && part.w <= line.size && part.y >= line.base - line.size * 1.5 && bottom(part) <= line.base + line.size * 0.45;
    if (!mine.has(part) && !isMark) continue;
    for (let y = part.y; y < bottom(part); y += 1) {
      for (let x = part.x; x < right(part); x += 1) {
        if (!line.mask[y * page.width + x]) continue;
        // With the soft edge of the letter.
        for (let dy = -1; dy <= 1; dy += 1) for (let dx = -1; dx <= 1; dx += 1) {
          const kx = x + dx - x0;
          const ky = y + dy - y0;
          if (kx >= 0 && ky >= 0 && kx < w && ky < h) keep[ky * w + kx] = 1;
        }
      }
    }
  }
  const out = Buffer.alloc(w * h, 255);
  for (let i = 0; i < keep.length; i += 1) {
    if (!keep[i]) continue;
    const p = ((y0 + Math.floor(i / w)) * page.width + x0 + (i % w)) * 3;
    const [r, g, b] = [page.data[p], page.data[p + 1], page.data[p + 2]];
    out[i] = line.ink === 'white' ? 255 - Math.max(0, Math.min(255, (Math.min(r, g, b) - 90) * 1.6)) : Math.min(255, Math.max(0, (Math.max(r, g, b) - 30) * 1.7));
  }
  return sharp(out, { raw: { width: w, height: h, channels: 1 } })
    .resize({ width: Math.max(12, Math.round((w * capital) / line.size)), kernel: 'cubic' })
    .extend({ top: 14, bottom: 14, left: 14, right: 14, background: '#fff' })
    .png()
    .toBuffer();
}

/**
 * The digits of a chain's price boxes, told by their shape. A chain prints its prices in one typeface, so
 * a digit is cut out and compared with samples: a reading of its own beside that of the OCR.
 */

/** Side of the grid a digit is reduced to before it is compared. */
export const GLYPH_W = 12;
export const GLYPH_H = 18;

/** A digit's outline as shares of ink (0…9) on a GLYPH_W × GLYPH_H grid. `at(i)`: whether pixel i of a picture `stride` wide is ink. */
export function glyphOf(a, at, stride) {
  const cells = new Array(GLYPH_W * GLYPH_H);
  for (let gy = 0; gy < GLYPH_H; gy += 1) {
    for (let gx = 0; gx < GLYPH_W; gx += 1) {
      const x0 = a.x + Math.floor((gx * a.w) / GLYPH_W);
      const x1 = Math.max(x0 + 1, a.x + Math.floor(((gx + 1) * a.w) / GLYPH_W));
      const y0 = a.y + Math.floor((gy * a.h) / GLYPH_H);
      const y1 = Math.max(y0 + 1, a.y + Math.floor(((gy + 1) * a.h) / GLYPH_H));
      let ink = 0;
      for (let y = y0; y < y1; y += 1) for (let x = x0; x < x1; x += 1) if (at(y * stride + x)) ink += 1;
      cells[gy * GLYPH_W + gx] = Math.round((ink / ((x1 - x0) * (y1 - y0))) * 9);
    }
  }
  return { cells, aspect: a.w / a.h };
}

/** A glyph further than this from every sample is no digit of the typeface. */
const MAX_DISTANCE = 0.13;
/** How much nearer the best digit must be than the second best. */
const MIN_LEAD = 0.05;

function distance(glyph, sample) {
  let sum = 0;
  for (let i = 0; i < sample.cells.length; i += 1) sum += Math.abs(glyph.cells[i] - sample.cells[i]);
  return sum / sample.cells.length / 9 + Math.abs(glyph.aspect - sample.aspect) * 0.3;
}

/** `glyph` → the digit it shows, or '' when it is none or could be two. */
export const digitReader = (samples) => (glyph) => {
  const nearest = new Map();
  for (const sample of samples) {
    const d = distance(glyph, sample);
    if (d < (nearest.get(sample.digit) ?? Infinity)) nearest.set(sample.digit, d);
  }
  const [best, second] = [...nearest].sort((a, b) => a[1] - b[1]);
  return best[1] <= MAX_DISTANCE && second[1] - best[1] >= MIN_LEAD ? best[0] : '';
};

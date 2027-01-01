/**
 * Where on a Lidl leaflet page each offer is printed. Lidl's data names the page, not the place, so the
 * page picture is read by OCR and an offer is only placed where its name stands together with its price
 * or its size: a picture of the wrong product is worse than none.
 */
import sharp from 'sharp';
import { createWorker } from 'tesseract.js';

const plain = (text) => String(text).toLowerCase().replace(/ł/g, 'l').normalize('NFD').replace(/\p{M}/gu, '');
const squashed = (text) => plain(text).replace(/[^\p{L}\d=]/gu, '');
const right = (b) => b.x + b.w;
const bottom = (b) => b.y + b.h;

/** Whether `b` stands, for the larger part, where `a` does. */
const overlaps = (a, b) => Math.max(0, Math.min(right(a), right(b)) - Math.max(a.x, b.x)) * Math.max(0, Math.min(bottom(a), bottom(b)) - Math.max(a.y, b.y)) > Math.min(a.w * a.h, b.w * b.h) * 0.4;

/** The box round several boxes. */
export function hullOf(boxes) {
  const x = Math.min(...boxes.map((b) => b.x));
  const y = Math.min(...boxes.map((b) => b.y));
  return { x, y, w: Math.max(...boxes.map(right)) - x, h: Math.max(...boxes.map(bottom)) - y };
}

/** Whether the brightest print in `box` is yellow (prices) and not white (everything else). */
function yellowIn({ data, info }, box) {
  let yellow = 0;
  let white = 0;
  for (let y = box.y; y < bottom(box); y += 1) {
    for (let x = box.x; x < right(box); x += 1) {
      const i = (y * info.width + x) * info.channels;
      if (data[i] < 200 || data[i + 1] < 180) continue;
      if (data[i + 2] < 110) yellow += 1;
      else if (data[i + 2] > 180) white += 1;
    }
  }
  return yellow > white;
}

/** Reads all words of a page with their places. */
export async function createPageReader({ cacheDir } = {}) {
  const worker = await createWorker('pol', 1, { cachePath: cacheDir });
  await worker.setParameters({ tessedit_pageseg_mode: '11', user_defined_dpi: '200' });

  /** @returns {Promise<{text:string, x:number, y:number, w:number, h:number, isYellow:boolean}[]>} in the page's own pixels */
  async function wordsOf(bytes) {
    const page = await sharp(bytes).flatten().toColourspace('srgb').raw().toBuffer({ resolveWithObject: true });
    const words = [];
    // White and yellow on red stand out best in the green light; the grey picture has the words lost there.
    for (const light of ['green', 'grey']) {
      const picture = light === 'grey' ? sharp(bytes).flatten().greyscale() : sharp(bytes).flatten().toColourspace('srgb').extractChannel(light);
      const { data } = await worker.recognize(await picture.png().toBuffer(), {}, { blocks: true, text: false });
      const before = words.length;
      for (const block of data.blocks ?? []) for (const paragraph of block.paragraphs) for (const line of paragraph.lines) for (const word of line.words) {
        const { x0, y0, x1, y1 } = word.bbox;
        if (word.confidence < 30 || !/[\p{L}\d]/u.test(word.text)) continue;
        const box = { x: x0, y: y0, w: x1 - x0, h: y1 - y0 };
        if (words.slice(0, before).some((w) => overlaps(w, box))) continue;
        words.push({ text: plain(word.text), ...box, isYellow: yellowIn(page, box) });
      }
    }
    return words;
  }

  return { wordsOf, close: () => worker.terminate() };
}

/** The small words of the page as the leaflet sets them: blocks of lines that begin at one left edge. */
function textBlocks(words, page) {
  const lines = [];
  for (const word of words.filter((w) => w.h < page.height * 0.02).sort((a, b) => a.x - b.x)) {
    const line = lines.find((l) => {
      const last = l.at(-1);
      const together = Math.min(bottom(last), bottom(word)) - Math.max(last.y, word.y);
      return together > Math.min(last.h, word.h) * 0.5 && word.x - right(last) < page.width * 0.02;
    });
    if (line) line.push(word);
    else lines.push([word]);
  }
  const blocks = [];
  for (const line of lines.map((l) => ({ box: hullOf(l), text: squashed(l.map((w) => w.text).join('')) })).sort((a, b) => a.box.y - b.box.y)) {
    const { x, y } = line.box;
    const block = blocks.find((b) => y - bottom(b.box) < page.height * 0.026 && x > b.left - page.width * 0.006 && x < b.left + page.width * 0.024);
    if (block) {
      block.lines.push(line.text);
      block.box = hullOf([block.box, line.box]);
    } else blocks.push({ left: x, box: line.box, lines: [line.text] });
  }
  return blocks;
}

const isWording = (block) => block.lines.length > 1 && block.lines.some((l) => /\p{L}{4}/u.test(l));

/** The size of a product on a line of its own: "500g", "4x125g", "390g,410g". */
const SIZE_LINE_RX = /^(?:\d{1,2}x)?\d{1,4}(?:kg|g|ml|l|szt)(?:\d{1,4}(?:kg|g|ml|l))*$/;

/** What else only a product's words have: its old price and its price per kilo. */
const PRODUCT_LINE_RX = /^(?:cena(?:przed|poza)|najnizszacena|limit|(?:1|100)(?:kg|g|l|ml)=\d)/;

/** The large figures of the page, those of one price together: "18", "99" → "1899". */
function bigPrices(words, page) {
  const figures = words.filter((w) => w.h > page.height * 0.03 && w.h < page.height * 0.1 && w.w < page.width * 0.35 && /\d/.test(w.text) && !/\p{L}{2}|%/u.test(w.text));
  const prices = [];
  for (const word of figures.sort((a, b) => a.x - b.x)) {
    const price = prices.find(({ box }) => word.x - right(box) < page.width * 0.03 && Math.abs(word.y - box.y) < page.height * 0.012);
    const text = word.text.replace(/\D/g, '');
    if (price) Object.assign(price, { box: hullOf([price.box, word]), digits: price.digits + text });
    else prices.push({ box: hullOf([word]), digits: text });
  }
  return prices;
}

const gapOf = (a, b) => Math.hypot(Math.max(0, a.x - right(b), b.x - right(a)), Math.max(0, a.y - bottom(b), b.y - bottom(a)));

/**
 * The products of a page of the weekly leaflet. Its words and prices have the colours of the tile they stand
 * on. A price goes to the product of its tile that it is printed for, as far as `offers` tell, else to the
 * nearest; the one over a product's words is mostly the price of the product above.
 */
function tiledBlocks(offers, words, page, tiles) {
  const tileOf = (b) => tiles.findIndex((t) => b.x + b.w / 2 >= t.x && b.x + b.w / 2 <= right(t) && b.y + b.h / 2 >= t.y && b.y + b.h / 2 <= bottom(t));
  const items = textBlocks(words, page).filter((b) => isWording(b) && b.lines.some((l) => SIZE_LINE_RX.test(l) || PRODUCT_LINE_RX.test(l)))
    .map((b) => ({ words: b.box, box: b.box, price: null, lines: b.lines, prices: [], tile: tileOf(b.box) }));
  const prices = bigPrices(words, page);
  const pairs = prices.flatMap((price) => items.filter((item) => item.tile === tileOf(price.box)).map((item) => {
    const isIts = offers.some((offer) => fit(offer, { ...item, prices: [price.digits] }) > fit(offer, item));
    const gap = gapOf(price.box, item.words);
    return { price, item, gap, far: gap * (isIts ? 0.1 : 1) * (bottom(price.box) < item.words.y ? 3 : 1) };
  }));
  const taken = new Set();
  for (const { price, item, gap } of pairs.sort((a, b) => a.far - b.far)) {
    if (gap > page.height * 0.12 || taken.has(price) || item.price) continue;
    taken.add(price);
    item.prices.push(price.digits);
    item.price = price.box;
    item.box = hullOf([item.words, price.box]);
  }
  return { items, loose: prices.filter((p) => !taken.has(p)) };
}

/** Whether the page is one of the weekly leaflet's: the others print "Cena regularna" under their prices. */
export const isTiled = (words) => !words.some((w) => w.isYellow && /^regul?arna/.test(w.text));

/** Gives every price the block of words it belongs to. A price without one stands for a block of its own. */
function pricedBlocks(words, page) {
  // Scraps of print on a package are no words of the leaflet.
  const blocks = textBlocks(words.filter((w) => !w.isYellow), page).filter(isWording);
  const yellow = words.filter((w) => w.isYellow);
  const items = [];
  // "Cena regularna" stands under every price.
  for (const end of yellow.filter((w) => /^regul?arna/.test(w.text))) {
    let best = null;
    for (const block of blocks) {
      const down = end.y - block.box.y;
      const aside = end.x - block.box.x;
      if (down < 0 || down > page.height * 0.24 || aside < -page.width * 0.24 || aside > page.width * 0.16) continue;
      const far = down + Math.abs(aside) * 2;
      if (!best || far < best.far) best = { block, far };
    }
    const box = best ? hullOf([best.block.box, end]) : end;
    const prices = yellow.filter((w) => w.y >= box.y && w.y < end.y && w.x > end.x - page.width * 0.03 && w.x < end.x + page.width * 0.12)
      .sort((a, b) => a.x - b.x).map((w) => w.text.replace(/\D/g, '')).filter(Boolean);
    items.push({ box, lines: best?.block.lines ?? [], prices });
    if (best) blocks.splice(blocks.indexOf(best.block), 1);
  }
  return items;
}

/** What is left of the item's name, line by line, without the offer's words: another brand or kind, if anything. */
function strangersIn(item, words, isSize) {
  const end = item.lines.findIndex(isSize);
  const longest = [...words].sort((a, b) => b.length - a.length);
  return item.lines.slice(0, end < 0 ? item.lines.length : end).map((line) => {
    const rest = longest.reduce((text, word) => text.replace(word, ' '), line);
    return { isWhole: rest === line, letters: rest.replace(/[^\p{L}]/gu, '').length };
  });
}

/**
 * How well an item of the page fits an offer: 0 when it cannot be the one. An offer looked for on a page
 * other than its own (`onOtherPage`) has to stand there at its very price.
 */
export function fit(offer, item) {
  const whole = item.lines.join('');
  const pack = /(?:\d+ ?x ?)?\d+(?:,\d+)? (?:kg|g|l|ml|szt\.?|rolek|role|opak\.?)$/i.exec(offer.name)?.[0] ?? '';
  const words = plain(offer.name.slice(0, offer.name.length - pack.length)).match(/\p{L}{3,}|\d+/gu) ?? [];
  const total = words.reduce((n, w) => n + w.length, 0);
  const share = total ? words.filter((w) => whole.includes(w)).reduce((n, w) => n + w.length, 0) / total : 0;
  const size = squashed(pack);
  // The unit is a small letter that OCR may lose. "1kg = 23,98" is the price of a kilogram, not the size.
  const number = /^\d+(?:x\d+)?/.exec(size)?.[0] ?? '';
  const isSize = (l) => (l.startsWith(size) && l[size.length] !== '=') || l === number;
  const hasSize = number.length > 1 && item.lines.some(isSize);
  // "1 L" comes out as "1", "11" or "1l": enough only beside the whole name.
  const mayBeSize = number.length === 1 && share > 0.9 && item.lines.some((l) => l === size || l === number || l === `${number}1`);
  const digits = String(Math.round(offer.price * 100));
  // The first "1" of a price is thin enough to be missed: "2,49" for "12,49". The zlotys may stand apart from the grosze.
  const hasPrice = item.prices.some((p, i) => p.startsWith(digits) || p + (item.prices[i + 1] ?? '') === digits || (p.length > 2 && digits === `1${p.slice(0, digits.length - 1)}`));
  const strangers = number ? strangersIn(item, words, isSize) : [];
  // OCR may miss a word of the name. With the very price and size, and no word of another product, it is still the one.
  if (share >= 0.45 && share < 0.85 && hasPrice && hasSize && strangers.every((s) => s.letters < 3)) return share;
  // "Vizir" over "Kapsułki do prania 38 szt." makes them no capsules of Ariel's.
  const begins = strangers.findIndex((s) => !s.isWhole);
  if (!hasPrice && strangers.slice(0, Math.max(0, begins)).some((s) => s.letters > 3)) return 0;
  // "Ser edam" and "Ser gouda" share all but one word, their size and their price.
  if (share < 0.85 || !(hasPrice || (!offer.onOtherPage && (hasSize || mayBeSize)))) return 0;
  return share + (hasPrice ? 1 : 0) + (hasSize || mayBeSize ? 1 : 0);
}

/** The place of the whole price where only its last figures were read: "99", small and high, of "6,99". */
function wholePrice({ price, prices: [digits] }, offer, page) {
  const missing = Math.max(0, String(Math.round(offer.price * 100)).length - digits.length);
  const left = Math.min(price.x, missing * page.height * 0.032);
  return { x: price.x - left, y: price.y, w: price.w + left, h: Math.max(price.h, page.height * 0.056) };
}

/** The share of the offer's words, by letters, that stand among the item's. */
function shareOf(offer, item) {
  const whole = item.lines.join('');
  const words = plain(offer.name).match(/\p{L}{3,}/gu) ?? [];
  const letters = (list) => list.reduce((n, w) => n + w.length, 0);
  return letters(words.filter((w) => whole.includes(w))) / Math.max(1, letters(words));
}

/**
 * Pairs what is left by the name alone: the offers are known to be on this page, so one that only one item
 * resembles is that item, though OCR lost its size and its price.
 */
function pairByName(offers, own, left) {
  for (const [i, offer] of offers.entries()) {
    if (own[i] || offer.onOtherPage) continue;
    const near = left.map((item) => ({ item, share: shareOf(offer, item) })).sort((a, b) => b.share - a.share);
    if (!near.length || near[0].share < 0.45 || near[1]?.share > near[0].share * 0.6) continue;
    if (offers.some((other, k) => k !== i && !own[k] && shareOf(other, near[0].item) >= near[0].share)) continue;
    own[i] = near[0].item;
    left.splice(left.indexOf(near[0].item), 1);
  }
}

/** Gives each offer the item it fits best, no item twice. */
function matched(offers, items) {
  const pairs = offers.flatMap((offer, i) => items.map((item) => ({ i, item, score: fit(offer, item) }))).filter((p) => p.score).sort((a, b) => b.score - a.score);
  const own = offers.map(() => null);
  const taken = new Set();
  for (const { i, item } of pairs) {
    if (own[i] || taken.has(item)) continue;
    own[i] = item;
    taken.add(item);
  }
  return { own, left: items.filter((item) => !taken.has(item)) };
}

/**
 * @param {{name:string, price:number}[]} offers of one page
 * @param {{width:number, height:number}} page
 * @returns {{places:({x:number,y:number,w:number,h:number}|null)[], others:{x:number,y:number,w:number,h:number}[]}}
 *   the place of each offer, and what else is printed there
 */
export function placesOf(offers, words, page) {
  const { own, left } = matched(offers, pricedBlocks(words, page));
  return { places: own.map((item) => item?.box ?? null), others: left.map((item) => item.box) };
}

/**
 * The same for a page of the weekly leaflet, with the price and the words of each offer apart.
 * @returns {{places:({price:Object, words:Object}|null)[], others:Object[]}}
 */
export function placesOnTiles(offers, words, page, tiles) {
  const { items, loose } = tiledBlocks(offers, words, page, tiles);
  const { own, left } = matched(offers, items);
  pairByName(offers, own, left);
  // "6,99, and 3,49 apiece when you take two" stand side by side: both are the offer's.
  const isBeside = (price) => own.some((item) => item?.price && Math.abs(bottom(item.price) - bottom(price.box)) < page.height * 0.03 && gapOf(item.price, price.box) < page.width * 0.2);
  return {
    places: own.map((item, i) => item && { price: item.price ? wholePrice(item, offers[i], page) : item.words, words: item.words }),
    others: [...left.map((item) => item.price ?? item.words), ...loose.filter((p) => /^\d{3,4}$/.test(p.digits) && !isBeside(p)).map((p) => p.box)],
  };
}

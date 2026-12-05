/**
 * Turns the OCR text boxes of a leaflet page (see pdf_leaflets/ocr_leaflet.py) into offers.
 *
 * A Polish gazetka lays every offer out the same way: a price tag made of large print — the
 * percentage ("35% TANIEJ"), the price split into a big integer and small superscript decimals
 * ("4" + "49"), the pre-discount price ("6,98*"), multi-buy banners ("2+1 GRATIS", "DRUGI TAŃSZY
 * PRODUKT") — with the product description in small print right below it: the Omnibus note
 * ("Najniższa cena z 30 dni przed obniżką"), the product name, then pack size and conditions.
 *
 * So: large-print boxes that touch are merged into price tags, every small-print box is given to
 * the closest price tag above it, and each tag + its description becomes one offer. The price is
 * cross-checked against the old price and the percentage, since big stylised digits are the one
 * thing OCR misreads; an offer whose price does not add up keeps its discount but no price.
 *
 * Pure functions only — no network, no filesystem.
 */
import { classify, matchOfferToIngredient, normalize, selectGroceries } from './promo-mechanics.mjs';

// OCR often garbles these notes ("Nojnizsza ceno", "zostosowanio"), so match loosely.
const LEGAL_RX =
  /n.jni.?.?sz.? cen|cena sprzed|sprzed pierw|z ?30 ?dni|30 ?dni prze|z.st.sow|obnizk|zdjecie|sztucznej inteligencji|regulamin|szczegol|nie dotyczy|dostepny w sklepach|na ?konto/;
const OLD_PRICE_RX = /^\*?\s*(\d{1,3})[,.](\d{2})\s*\*$/;
const PERCENT_RX = /(\d{1,2})\s*%/;
const MECHANIC_RX = /\b\d ?\+ ?\d\b|gratis|drugi|druga|trzeci|supercena|taniej|miksuj|dowolnie|z ?karta|skarbonk/;
const UNIT_RX = /^(szt|kg|opak|op|para|kpl|zestaw|l)\.?$/;
const DIGITS_RX = /^\d{1,4}$/;
/** Lines in a description that are conditions or pack details, not the product name. */
const DETAIL_LINE_RX = /^(\d|\(|cena|przy zakupie|limit|z ?karta|bez karty|w opak|op\.|wybrane|rozne|dostepn|kraj ?pochodz|w ?zaleznosc|wys\.|\*)/;

const BIG = 1.6; // × median text height: large print
const MAX_NAME_LINES = 4;

function median(values) {
  if (!values.length) return 0;
  const s = [...values].sort((a, b) => a - b);
  return s[Math.floor(s.length / 2)];
}

function height(b) {
  return b.y1 - b.y0;
}

function cleanDigits(text) {
  return String(text).replace(/[^\d]/g, '');
}

/** Sorts boxes into reading lines (top to bottom, then left to right). */
function toLines(boxes, lineTolerance) {
  const sorted = [...boxes].sort((a, b) => a.y0 - b.y0 || a.x0 - b.x0);
  const lines = [];
  for (const b of sorted) {
    const line = lines.find((l) => Math.abs(l.y0 - b.y0) <= lineTolerance && !(b.x0 > l.x1 + lineTolerance * 12));
    if (line) {
      line.boxes.push(b);
      line.x0 = Math.min(line.x0, b.x0);
      line.x1 = Math.max(line.x1, b.x1);
      line.y1 = Math.max(line.y1, b.y1);
    } else {
      lines.push({ y0: b.y0, y1: b.y1, x0: b.x0, x1: b.x1, boxes: [b] });
    }
  }
  for (const l of lines) {
    l.boxes.sort((a, b) => a.x0 - b.x0);
    l.text = l.boxes.map((b) => b.text).join(' ').replace(/\s+/g, ' ').trim();
    l.norm = normalize(l.text);
  }
  return lines.sort((a, b) => a.y0 - b.y0);
}

/** Price from the large digit boxes of one tag: "4"+"49", "399", "1299", "12"+"99". */
export function readTagPrice(digitBoxes) {
  if (!digitBoxes.length) return null;
  const byHeight = [...digitBoxes].sort((a, b) => height(b) - height(a));
  const main = byHeight[0];
  const mainDigits = cleanDigits(main.text);
  const decimals = digitBoxes.find(
    (b) =>
      b !== main &&
      b.x0 >= main.x1 - height(main) * 0.4 &&
      b.x0 <= main.x1 + height(main) * 0.8 &&
      Math.abs(b.y0 - main.y0) <= height(main) * 0.6 &&
      cleanDigits(b.text).length === 2
  );
  if (decimals && mainDigits.length >= 1 && mainDigits.length <= 3) {
    return Number(`${mainDigits}.${cleanDigits(decimals.text)}`);
  }
  if (!decimals && mainDigits.length >= 3 && mainDigits.length <= 5) {
    return Number(`${mainDigits.slice(0, -2)}.${mainDigits.slice(-2)}`);
  }
  return null;
}

/**
 * Candidate prices from a crop re-reading, most likely first: "199" → 1.99, "7 99" → 7.99, and
 * for a stray extra digit ("19 99" for 1⁹⁹) also 1.99 and 9.99. Only ever used after a check
 * against the tag's old price, which settles which (if any) is right.
 */
export function readAltPrices(alt) {
  const tokens = String(alt || '').split(/\s+/).filter((t) => /^\d+$/.test(t));
  const out = [];
  if (tokens.length >= 2 && tokens[0].length <= 3 && tokens[1].length === 2) {
    out.push(Number(`${tokens[0]}.${tokens[1]}`));
    if (tokens[0].length >= 2) {
      out.push(Number(`${tokens[0].slice(0, -1)}.${tokens[1]}`), Number(`${tokens[0].slice(1)}.${tokens[1]}`));
    }
  } else if (tokens.length >= 1 && tokens[0].length >= 3 && tokens[0].length <= 5) {
    out.push(Number(`${tokens[0].slice(0, -2)}.${tokens[0].slice(-2)}`));
  }
  return out.filter((p) => p > 0);
}

/**
 * Whether an OCR'd price agrees with the tag's old price and percentage. The percentage on a tag
 * is rounded, so the price must fall within one percentage point of it (plus a grosz or two).
 * `percent` is the discount on the unit price — for "DRUGI -60%" or "2+1" deals the caller passes
 * the effective per-unit discount, not the headline one.
 *
 * Without an old price there is nothing to check against, so only reject what OCR typically
 * invents: implausibly high prices and the "66" that RapidOCR reads for stylised superscripts.
 */
export function priceIsConsistent(price, oldPrice, percent) {
  if (!(price > 0)) return false;
  if (oldPrice > 0 && percent > 0) {
    if (price >= oldPrice) return false;
    const low = oldPrice * (1 - (percent + 1) / 100) - 0.02;
    const high = oldPrice * (1 - (percent - 1) / 100) + 0.02;
    return price >= low && price <= high;
  }
  const cents = String(Math.round(price * 100));
  if (cents.includes('66')) return false;
  if (oldPrice > 0) return price < oldPrice && price >= oldPrice * 0.4;
  return price >= 0.3 && price <= 150;
}

/** Unit-price discount of a tag: half of "DRUGI -60%", the free share of "2+1", else the headline. */
function effectivePercent(percent, tagNorm) {
  const plus = /(\d) ?\+ ?(\d)/.exec(tagNorm);
  if (plus) return Math.round((Number(plus[2]) / (Number(plus[1]) + Number(plus[2]))) * 100);
  if (/drugi|druga/.test(tagNorm) && percent > 0) return Math.round(percent / 2);
  return percent;
}

/** "35%", "1O%" (letter O), "2 2%" (split digits) → 35, 10, 22. */
function readPercent(text) {
  const t = normalize(text).replace(/(\d)o|o(\d)/g, (m, a, b) => (a ? `${a}0` : `0${b}`)).replace(/(\d) (\d) ?%/, '$1$2%');
  const m = PERCENT_RX.exec(t);
  return m ? Number(m[1]) : 0;
}

function classifyBox(b, H) {
  const n = normalize(b.text).trim();
  const big = height(b) >= BIG * H;
  if (LEGAL_RX.test(n)) return 'legal';
  if (OLD_PRICE_RX.test(n)) return 'old';
  if ((big && readPercent(n) > 0) || /[\do] ?% ?taniej/.test(n)) return 'percent';
  if (big && DIGITS_RX.test(cleanDigits(n)) && /^[\d\s.,]+\D?$/.test(n)) return 'digits';
  if (MECHANIC_RX.test(n) && (big || /^\d ?\+ ?\d$|^gratis|^drugi|^supercena|taniej!?$/.test(n))) return 'mechanic';
  if (UNIT_RX.test(n)) return 'unit';
  return big ? 'bigtext' : 'text';
}

const TAG_KINDS = new Set(['old', 'digits', 'percent', 'mechanic', 'unit']);

/** Merges touching price-tag boxes into tags (union-find over boxes expanded by `pad`). */
function clusterTags(boxes, pad) {
  const parent = boxes.map((_, i) => i);
  const find = (i) => (parent[i] === i ? i : (parent[i] = find(parent[i])));
  for (let i = 0; i < boxes.length; i++) {
    for (let j = i + 1; j < boxes.length; j++) {
      const a = boxes[i];
      const b = boxes[j];
      const touch = a.x0 - pad <= b.x1 && b.x0 - pad <= a.x1 && a.y0 - pad <= b.y1 && b.y0 - pad <= a.y1;
      if (touch) parent[find(i)] = find(j);
    }
  }
  const groups = new Map();
  boxes.forEach((b, i) => {
    const root = find(i);
    if (!groups.has(root)) groups.set(root, []);
    groups.get(root).push(b);
  });
  return [...groups.values()].map((members) => ({
    members,
    x0: Math.min(...members.map((m) => m.x0)),
    x1: Math.max(...members.map((m) => m.x1)),
    y0: Math.min(...members.map((m) => m.y0)),
    y1: Math.max(...members.map((m) => m.y1)),
  }));
}

/**
 * Undoes the OCR slips that are safe to undo in Polish text: "q" is not a Polish letter, so a
 * lower-case q inside a word is an "ą" ("Piqtnica" → "Piątnica", "kapustq" → "kapustą"); "zt"
 * after an amount is "zł"; "Dziat" is the "Dział" of "Dział Samoobsługi"; and glued words get a
 * space back where a capital starts a new one ("OgorkikiszoneStefanek" → "Ogorkikiszone Stefanek").
 */
export function tidyOcrText(text) {
  return String(text)
    .replace(/([a-ząćęłńóśźż])q(?=[a-ząćęłńóśźż]|\b)/g, '$1ą')
    .replace(/(\d)\s?zt\b/g, '$1 zł')
    .replace(/\bDziat\b/g, 'Dział')
    .replace(/([a-ząćęłńóśźż]{3})([A-ZĄĆĘŁŃÓŚŹŻ][a-ząćęłńóśźż])/g, '$1 $2');
}

const SIZE_RX = /(\d+(?:[.,]\d+)?(?:\s?-\s?\d+(?:[.,]\d+)?)?\s?(?:kg|g|ml|l)\b)/i;

/** Pack size from the first detail line that starts with one ("120-140 g, różne rodzaje" → "120-140 g"). */
function packSizeFrom(detailLines) {
  for (const line of detailLines) {
    const m = /^\s*(\d+(?:[.,]\d+)?(?:\s?-\s?\d+(?:[.,]\d+)?)?\s?(?:kg|g|ml|l))(?![a-z])/i.exec(line);
    if (m) return m[1].replace(/(\d)(kg|g|ml|l)$/i, '$1 $2');
  }
  return '';
}

function cleanName(text) {
  return tidyOcrText(text)
    .replace(/przy ?z.{0,2}kupie ?\d+ ?(szt|opak)\.?/gi, '')
    .replace(/^z[łt]\/szt\.?\s*/i, '')
    .replace(/\(\d\)|\(\s*\)|[¹²³⁽⁾]+/g, '')
    .replace(/[*�]+/g, '')
    .replace(/\s+,/g, ',')
    .replace(/[,;\s]+$/g, '')
    .replace(/\s+/g, ' ')
    .trim();
}

/** Offers on one OCR'd page. */
export function extractOffersFromOcrPage(page) {
  const boxes = (page.boxes || []).filter((b) => b.conf >= 0.5 && String(b.text).trim());
  if (!boxes.length) return [];
  const H = median(boxes.map(height)) || 20;

  for (const b of boxes) b.kind = classifyBox(b, H);

  // A unit ("szt.", "kg") or old price only belongs to a tag when it sits right next to big digits.
  const tagBoxes = boxes.filter((b) => TAG_KINDS.has(b.kind));
  const tags = clusterTags(tagBoxes, H * 1.2).filter((t) =>
    t.members.some((m) => m.kind === 'digits' || m.kind === 'percent' || (m.kind === 'mechanic' && height(m) >= BIG * H))
  );
  if (!tags.length) return [];

  // Small print goes to the closest tag above it whose column it starts in.
  const descByTag = new Map(tags.map((t) => [t, []]));
  for (const b of boxes) {
    if (TAG_KINDS.has(b.kind)) continue;
    // Some pages set product names in large bold type; headlines are larger still.
    if (b.kind === 'bigtext' && height(b) > H * 2.1) continue;
    // Low-confidence small print is almost always packaging text or rotated notes read as noise.
    if (b.conf < 0.75) continue;
    let best = null;
    let bestDy = Infinity;
    for (const t of tags) {
      const dy = b.y0 - t.y1;
      if (dy < -H * 1.2 || dy > H * 9) continue;
      if (b.x0 < t.x0 - H * 3 || b.x0 > t.x1 + H * 0.5) continue;
      // Ignore small print inside the tag's own box that sits above its digits (e.g. "TANIEJ").
      if (dy < 0 && b.y1 < t.y1 - H * 2) continue;
      if (dy < bestDy) {
        bestDy = dy;
        best = t;
      }
    }
    if (best) descByTag.get(best).push(b);
  }

  const offers = [];
  for (const tag of tags) {
    const lines = toLines(descByTag.get(tag), H * 0.6);
    // Stop the description at the first large vertical gap after it started.
    const desc = [];
    for (const line of lines) {
      const prev = desc[desc.length - 1];
      if (prev && line.y0 - prev.y1 > H * 2.2) break;
      desc.push(line);
    }

    const nameLines = [];
    const details = [];
    let nameDone = false;
    for (const line of desc) {
      if (line.boxes.every((b) => b.kind === 'legal') || LEGAL_RX.test(line.norm)) continue;
      const isDetail = DETAIL_LINE_RX.test(line.norm);
      if (!nameDone && !isDetail && nameLines.length < MAX_NAME_LINES) {
        nameLines.push(line.text);
      } else {
        if (nameLines.length) nameDone = true;
        details.push(line.text);
      }
    }
    const name = cleanName(nameLines.join(' '));
    if (name.length < 3 || !/[a-ząćęłńóśźż]{3}/i.test(name)) continue;

    const members = tag.members;
    const digitBoxes = members.filter((m) => m.kind === 'digits');
    let price = readTagPrice(digitBoxes);
    const oldBox = members.find((m) => m.kind === 'old');
    const oldMatch = oldBox ? OLD_PRICE_RX.exec(normalize(oldBox.text).trim()) : null;
    const oldPrice = oldMatch ? Number(`${oldMatch[1]}.${oldMatch[2]}`) : 0;
    const percents = members
      .filter((m) => m.kind === 'percent')
      .map((m) => readPercent(m.text))
      .filter((p) => p > 0 && p < 90);
    const percent = percents.length ? Math.max(...percents) : 0;
    const tagText = members
      .filter((m) => m.kind === 'mechanic' || m.kind === 'percent')
      .map((m) => m.text)
      .join(' ');

    const unitPercent = effectivePercent(percent, normalize(tagText));
    if (price != null && !priceIsConsistent(price, oldPrice, unitPercent)) price = null;
    if (price == null && oldPrice > 0) {
      // Second reading of the big digits from a high-resolution crop (ocr_leaflet.py `alt`) —
      // only where the old price can confirm it, since a crop also picks up neighbouring digits.
      const candidates = [...digitBoxes].sort((a, c) => height(c) - height(a)).flatMap((b) => readAltPrices(b.alt));
      price = candidates.find((p) => priceIsConsistent(p, oldPrice, unitPercent)) ?? null;
    }
    const unit = members.find((m) => m.kind === 'unit');

    offers.push({
      name,
      size: packSizeFrom(details),
      details: details.join(' | '),
      tagText,
      priceGrosze: price != null ? Math.round(price * 100) : 0,
      regularPriceGrosze: oldPrice > 0 ? Math.round(oldPrice * 100) : 0,
      discountPercent: percent,
      unit: unit ? normalize(unit.text).replace(/\.$/, '') : '',
      page: page.page,
    });
  }
  return offers;
}

/** Offers across all pages, one per product name (the priced copy wins). */
export function extractOffersFromOcrPages(pages) {
  const byName = new Map();
  for (const page of pages || []) {
    for (const offer of extractOffersFromOcrPage(page)) {
      const key = normalize(offer.name).replace(/[^a-z0-9]+/g, '');
      const existing = byName.get(key);
      if (!existing || (offer.priceGrosze > 0 && existing.priceGrosze <= 0)) byName.set(key, offer);
    }
  }
  return [...byName.values()];
}

/**
 * Banner text for `parsePromoBannerText`, rebuilt from a PDF offer's tag and conditions. OCR reads
 * a tag's parts in layout order ("GRATIS 2+1"), so the mechanic is restated in the order the parser
 * expects, and every price is dropped: the tag's own price is already known, while the small print
 * holds unit prices ("cena za 1 l przy zakupie 3 szt. – 7,45 zł") that must not replace it.
 */
export function pdfOfferBannerText(offer) {
  const tag = normalize(offer.tagText || '');
  const details = normalize(offer.details || '');
  const parts = [];
  const plus = /(\d) ?\+ ?(\d)/.exec(tag) || /(\d) ?\+ ?(\d)/.exec(details);
  if (plus && /gratis|\+/.test(tag + details)) parts.push(`${plus[1]}+${plus[2]} GRATIS`);
  const second = /(drugi|druga)/.test(tag) && /(\d{2}) ?%/.exec(tag);
  if (second) parts.push(`Drugi tańszy produkt ${second[1]}% taniej`);
  for (const line of details.split('|')) {
    if (/przy zakupie|z ?karta|skarbonk|limit/.test(line)) parts.push(line.replace(/\d{1,3}[,.]\d{2}/g, '').trim());
  }
  if (/z ?karta|skarbonk/.test(tag)) parts.push('z kartą Skarbonka');
  return parts.join('\n');
}

/** A PDF offer in the shape enrich-promos uses for Blix offers (`{ storeId, leaflet, offer, priceGrosze }`). */
export function pdfOfferToLeafletItem(o) {
  return {
    storeId: o.storeId,
    leaflet: { url: '', name: o.leafletTitle || '', start: null, end: null },
    priceGrosze: o.priceGrosze || 0,
    bannerText: pdfOfferBannerText(o),
    offer: {
      name: o.size && !SIZE_RX.test(o.name) ? `${o.name}, ${o.size}` : o.name,
      brandName: '',
      price: o.priceGrosze || 0,
      percentDiscount: o.discountPercent || 0,
      regularPriceGrosze: o.regularPriceGrosze || 0,
      image: '',
      leafletId: `pdf${o.leafletKey || ''}`,
      dateStart: { date: o.dateStart },
      dateEnd: { date: o.dateEnd },
    },
  };
}

/**
 * A real product name rather than an OCR'd fragment of packaging or a banner ("WISNIA", "NA KONTO
 * SKARBONKA"): leaflet names are set in sentence case, packaging and banners in capitals.
 */
function looksLikeProductName(name) {
  const text = String(name).trim();
  if (!/[a-ząćęłńóśźż]{3}/.test(text)) return false;
  // A single lower-case word is the tail of a name whose start OCR lost ("kurczaka").
  return /\s/.test(text) || /^[A-ZĄĆĘŁŃÓŚŹŻ]/.test(text);
}

/**
 * Which PDF offers are groceries. Leaflet pages are themed (fresh food, deli, sweets … then
 * household goods), so decide per page like `selectGroceries` decides per Blix leaflet: food is
 * always kept, and a name the classifier cannot place — usually OCR having glued words together
 * ("BiokapustakiszonaSątyrz") — is kept only on a page that is mostly food.
 */
export function selectPdfGroceries(pdfOffers) {
  const byPage = new Map();
  pdfOffers.forEach((o, i) => {
    const key = `${o.storeId}|${o.leafletKey || ''}|${o.page ?? ''}`;
    if (!byPage.has(key)) byPage.set(key, []);
    byPage.get(key).push(i);
  });
  const keep = pdfOffers.map(() => false);
  for (const idx of byPage.values()) {
    const verdict = selectGroceries(idx.map((i) => pdfOffers[i].name));
    idx.forEach((i, j) => {
      const o = pdfOffers[i];
      keep[i] = looksLikeProductName(o.name) && (verdict[j] || !!matchOfferToIngredient(o.name)) && classify(o.name) !== 'ALCOHOL';
    });
  }
  return keep;
}

/**
 * Adds PDF-leaflet offers to the Blix ones: groceries only (see `selectPdfGroceries`), one per
 * product name and store, a priced copy beating an unpriced one.
 */
export function mergePdfLeafletItems(blixItems, pdfOffers) {
  const keyOf = (storeId, name) => `${storeId}|${normalize(name).replace(/[^a-z0-9]+/g, '')}`;
  const byKey = new Map();
  for (const item of blixItems) byKey.set(keyOf(item.storeId, item.offer.name), item);
  const offers = (pdfOffers || []).filter((o) => o?.name && o.storeId);
  const keep = selectPdfGroceries(offers);
  for (const [i, o] of offers.entries()) {
    if (!keep[i]) continue;
    const item = pdfOfferToLeafletItem(o);
    const key = keyOf(item.storeId, o.name);
    const existing = byKey.get(key);
    if (existing && !(item.priceGrosze > 0 && !(existing.priceGrosze > 0))) continue;
    byKey.set(key, item);
  }
  return [...byKey.values()];
}

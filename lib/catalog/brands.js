/**
 * Brands of Polish groceries and household goods, spelled as their owners spell them. Used to tell
 * whose product an offer is (lib/catalog/products.js) and to put right what OCR did to a name.
 * A brand that is missing here only means that its products are matched by their names alone.
 */
const BRANDS = `
7up|4Move|Abba|Abraline|Activ Pet|Activia|Actimel|Agent Max|Ajax|Almette|Alpro|Always|Amber|Ambition|Aquafresh|Aqua Fruta|Ariel|Auchan|Aviko|
BA!|Bakador|Bakalland|Bakello|Bakoma|Barilla|Be Beauty Care|Be Beauty|Be Power|Bebiko|Bebilon|Berlinki|Bic|Biedronka|Big Snack|Biorepair|Bobovita|Bonduelle|Bona Vita|Brauni|Bref|Brześć|
Cafe d'Or|Calgon|Carte D'Or|Cechini Muszyna|Celther|Cheetos|Chef Select|Cif|Cisowianka|Coca-Cola Zero|Coca-Cola|Colgate|Combino|Crownfield|Culineo|Cymes|Czaniecki|
Dada|Dakri|Dan Cake|Danio|Danone|Dawtona|DecoMorreno|Dega|Delecta|Delikate|Deliss|Delma|Deluxe|Desperados|Diamant|Doogy|Dolina Noteci|Dolina Dobra|Domestos|Dove|Dreamies|Drosed|Dr Witt|Dr. Oetker|Dr.Ensa|Dzik|
E. Wedel|Eden|Ektos|Elmex|Elseve|Eurosnack|Eveline|
Fa|Fairy|Family Fish|Fanta|Farmona|Felix|Figand|Finish|Finuu|Fizz Up|Foxy|Fritt|Frolic|Frosta|Frubella|Frugo|Frutino|Fruvita|
Galbani|Gallo|Garnier|Gellwe|Gerber|Gillette|Go Active|Go Bio|Good Lood|Goong|Graal|Gran-Pik|Grand|Grycan|Guinness|Gusto Bello|
Haribo|Head & Shoulders|Heineken|Heinz|Hellena|Henglein|Herbapol|Herbarium|Hipp|Hochland|Hoop Cola|Hoop|Hortex|
Inka|Ice Tea Lipton|
Jacobs Krönung|Jacobs|JBB|Joko|Jurajski|Jutrzenka|
Kania|Kasia|Kinder|Kitty|KitKat|Knoppers|Knorr|Kotlin|Koral|Kraina Mięs Select|Kraina Mięs Nature|Kraina Mięs|Kraina Wędlin Select|Kraina Wędlin Na co dzień|Kraina Wędlin|Krakus|Krasula|Królewski|Kruszwica|Krzepki Radek|Kubuś|Kuchnia Smaku|Kujawski|Kupiec|
La Roche-Posay|Lactovit|Lajkonik|Lay's|Lavazza|Laciate|Łaciate|Łowicz|Lech Free|Lech|Lenor|Liff|Lindt|Lipton|Lisner|Listerine|Lovela|Lubella|Lumia|Lyomousse|
Madero|Maggi|Magnetic|Magnum|Marinero|Marletto|Mars|Maxi Natural|Melvit|Michaszki|Mieszko|Milka|Mill|Millano|Mirinda|Miss Soleil|MK Cafe|Mleczna Dolina|Mlekovita|Moja Kurka|Mokate|Monini|Monster|Monte Snack|Monte|Morliny|Mroźna Kraina|Mutti|Muszynianka|
Nadir|Nałęczowianka|Nan Optipro|Nasza Spiżarnia|Nasze Smaki|Nescafe Dolce Gusto|Nescafé|Nesquik|Nestea|Nestlé|Nivea|Niuqi|Nutella|Nutricia|
O.B.|Oceania|Okocim|Old Spice|Olewnik|Olza|Oral-B|Oreo|Orlen|Orlando|Orva|Oshee|OSM Łowicz|Ostrowia|
Palmolive|Pampers|Pantene|Pastani|Pedigree|Pepsi Max|Pepsi|Persil|Perwoll|Pet Republic|Piątnica|Piccolo Ice|Piccolo|Pilos|Plony Natury|Podravka|Polmak|Polmlek|Polska Mlekovita|Pringles|Pronto|Proste Historie|Prymat|Prince Polo|Princessa|Pudliszki|Puffi|Purina|Purina One|
Queen|Quadrucci|
Radical|Rama|Red Bull|Regina|Roleski|
Sakura|Schauma|Schogetten|Schweppes|Sego|Sensodyne|Serenada|Sheba|Sidolux|Signal|Słodka Kraina Select|Słodka Kraina|Smakowita|Sofin|Sokołów|Solevita|Solidarność|Somersby|Somat|Sondey|Sprite|Storck|Suszone z natury|Swojska Chata|Sweet Catty|
Tarczyński|Tassimo|Tastino|Tchibo Exclusive|Tchibo|Teekanne|Temar|Tic Tac|Tiger|Tommy Cafe|Toshii|Tropical|Trybunał|Turek|Tymbark|Tyskie|
Uncle Ben's|
Vanish|Velvet|Vemondo|Vileda|Vital Fresh|Vizir|Volvic|
W5|Wedel|Whiskas|Wilkinson Sword|Winiary|Wilk|Wojak|Wojna|Wosana|Wyborny|
Zanetti|Zielona Budka|Zott|Żubr|Żywiec Zdrój|Żywiec
`.split('|').map((b) => b.trim()).filter(Boolean);

/** Lowercase latin letters and digits only, words apart by one space. */
export function fold(text) {
  return String(text ?? '')
    .toLowerCase()
    .replace(/ł/g, 'l')
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .replace(/['’`´.]/g, '')
    .replace(/[^a-z0-9%]+/g, ' ')
    .trim();
}

/** Longest first, so that "Kraina Wędlin Select" is not taken for "Kraina Wędlin". */
const FOLDED = BRANDS.map((name) => ({ name, words: fold(name).split(' ') }))
  .sort((a, b) => b.words.join('').length - a.words.join('').length);

/** Edits (one letter changed, added, dropped, or two swapped) between two words, counted up to 2. */
export function editsBetween(a, b) {
  if (a === b) return 0;
  if (Math.abs(a.length - b.length) > 1) return 2;
  let start = 0;
  while (start < a.length && a[start] === b[start]) start += 1;
  let endA = a.length;
  let endB = b.length;
  while (endA > start && endB > start && a[endA - 1] === b[endB - 1]) {
    endA -= 1;
    endB -= 1;
  }
  if (endA - start <= 1 && endB - start <= 1) return 1;
  const swapped = endA - start === 2 && endB - start === 2 && a[start] === b[start + 1] && a[start + 1] === b[start];
  return swapped ? 1 : 2;
}

/** A misread letter is forgiven only in a word long enough to be no other word. */
const alike = (word, brandWord) => word === brandWord || (brandWord.length >= 6 && editsBetween(word, brandWord) === 1);

/** Where in the folded `words` the brand stands, or -1. With `fuzzy` one misread letter a word is forgiven. */
function placeOf(words, brand, fuzzy) {
  for (let i = 0; i + brand.words.length <= words.length; i += 1) {
    if (brand.words.every((w, k) => (fuzzy ? alike(words[i + k], w) : words[i + k] === w))) return i;
  }
  return -1;
}

/** Every brand a name states, the longer of overlapping ones: ["Kraina Wędlin Select"]. */
export function brandsIn(name) {
  const words = fold(name).split(' ');
  const found = [];
  for (const brand of FOLDED) {
    const at = placeOf(words, brand, false);
    if (at < 0) continue;
    found.push({ name: brand.name, at });
    words.fill('\u0000', at, at + brand.words.length);
  }
  return found.sort((a, b) => a.at - b.at).map((b) => b.name);
}

/** "Kawa ziarnista Jacobs Krónung, 1 kg" → "Kawa ziarnista Jacobs Krönung, 1 kg". */
export function repairBrands(name) {
  const tokens = [...String(name ?? '').matchAll(/[^\s,;:/()*]+/g)].map((m) => ({ text: m[0], at: m.index }));
  const words = [];
  tokens.forEach((t, i) => {
    for (const w of fold(t.text).split(' ')) if (w) words.push({ w, i });
  });
  const taken = new Set();
  const changes = [];
  for (const brand of FOLDED) {
    const at = placeOf(words.map(({ w, i }) => (taken.has(i) ? '\u0000' : w)), brand, true);
    if (at < 0) continue;
    // One common word that only looks like a brand ("grand", "mars", "inka") keeps its own spelling.
    const single = brand.words.length === 1;
    const first = words[at].i;
    const last = words[at + brand.words.length - 1].i;
    const from = tokens[first].at;
    const to = tokens[last].at + tokens[last].text.length;
    const printed = name.slice(from, to);
    for (let i = first; i <= last; i += 1) taken.add(i);
    if (single && (brand.words[0].length < 5 || /^\p{Ll}/u.test(printed)) && fold(printed) !== brand.words[0]) continue;
    if (single && brand.words[0].length < 4) continue;
    if (fold(printed).split(' ').length === brand.words.length) changes.push({ from, to, text: brand.name });
  }
  let out = String(name ?? '');
  for (const c of changes.sort((a, b) => b.from - a.from)) out = out.slice(0, c.from) + c.text + out.slice(c.to);
  return out;
}

/**
 * Consensus for crowd-sourced barcode names.
 *
 * A name is put before the moderator only when several independent phones agree (nothing here
 * reaches other phones by itself):
 *  - at least MIN_DEVICES different device keys gave a similar name,
 *  - those devices come from at least MIN_NETWORKS different networks,
 *  - and the agreeing group holds at least MIN_SHARE of all votes for the barcode.
 * One device has exactly one vote per barcode (re-voting replaces it), so a single
 * person cannot outvote others by repeating the submission.
 */

export const MIN_DEVICES = 3;
export const MIN_NETWORKS = 2;
export const MIN_SHARE = 0.7;
export const SIMILARITY_THRESHOLD = 0.72;
/** Every label text is compared with every other, so only the newest few are. */
const MAX_LABEL_TEXTS = 12;

const FOLD = { ł: 'l', Ł: 'l', đ: 'd', ß: 'ss', ø: 'o', æ: 'ae', œ: 'oe' };

export function normalizeName(raw) {
  let s = String(raw || '').toLowerCase();
  s = s.replace(/[łŁđßøæœ]/g, (c) => FOLD[c] || c);
  s = s.normalize('NFD').replace(/[̀-ͯ]/g, '');
  s = s.replace(/(\d)[.,](\d)/g, '$1.$2');
  s = s.replace(/(\d)\s*(kg|g|gr|ml|l|szt|pcs|%)\b/g, '$1 $2').replace(/\bgr\b/g, 'g').replace(/\bszt\b/g, 'pcs');
  s = s.replace(/[^\p{L}\p{N}.%]+/gu, ' ').replace(/\s+/g, ' ').trim();
  return s;
}

function bigrams(s) {
  const out = new Map();
  const t = ` ${s} `;
  for (let i = 0; i < t.length - 1; i++) {
    const g = t.slice(i, i + 2);
    out.set(g, (out.get(g) || 0) + 1);
  }
  return out;
}

/** 0..1, max of character-bigram Dice and token Jaccard on normalized names. */
export function nameSimilarity(a, b) {
  const x = normalizeName(a);
  const y = normalizeName(b);
  if (!x || !y) return 0;
  if (x === y) return 1;
  const bx = bigrams(x);
  const by = bigrams(y);
  let inter = 0;
  let total = 0;
  for (const [g, n] of bx) {
    inter += Math.min(n, by.get(g) || 0);
    total += n;
  }
  for (const n of by.values()) total += n;
  const dice = total ? (2 * inter) / total : 0;
  const tx = new Set(x.split(' '));
  const ty = new Set(y.split(' '));
  let common = 0;
  for (const t of tx) if (ty.has(t)) common++;
  const jaccard = common / (tx.size + ty.size - common);
  return Math.max(dice, jaccard);
}

function majority(values) {
  const counts = new Map();
  for (const v of values) counts.set(v, (counts.get(v) || 0) + 1);
  let best = null;
  let bestN = 0;
  for (const [v, n] of counts) {
    if (n > bestN) {
      best = v;
      bestN = n;
    }
  }
  return { value: best, count: bestN };
}

/**
 * votes: [{ deviceId, net, name, quantity, unit, ingredientId, aisleId, ts }]
 * Returns { accepted: boolean, product?, voters?, devices, networks, share, totalVotes }; `voters` are the
 * device ids behind the accepted name.
 */
export function computeConsensus(votes, opts = {}) {
  const minDevices = opts.minDevices ?? MIN_DEVICES;
  const minNetworks = opts.minNetworks ?? MIN_NETWORKS;
  const minShare = opts.minShare ?? MIN_SHARE;
  const valid = (votes || []).filter((v) => v && v.deviceId && normalizeName(v.name));
  if (valid.length === 0) return { accepted: false, devices: 0, networks: 0, share: 0, totalVotes: 0 };

  const sorted = [...valid].sort((a, b) => (a.ts || 0) - (b.ts || 0));
  const clusters = [];
  for (const vote of sorted) {
    let best = null;
    let bestSim = 0;
    for (const c of clusters) {
      const sim = Math.max(...c.members.slice(0, 5).map((m) => nameSimilarity(m.name, vote.name)));
      if (sim > bestSim) {
        bestSim = sim;
        best = c;
      }
    }
    if (best && bestSim >= SIMILARITY_THRESHOLD) best.members.push(vote);
    else clusters.push({ members: [vote] });
  }

  clusters.sort((a, b) => b.members.length - a.members.length);
  const top = clusters[0].members;
  const devices = new Set(top.map((m) => m.deviceId)).size;
  const networks = new Set(top.map((m) => m.net || '')).size;
  const share = top.length / valid.length;
  const accepted = devices >= minDevices && networks >= minNetworks && share >= minShare;

  const result = { accepted, devices, networks, share: Math.round(share * 100) / 100, totalVotes: valid.length };
  if (!accepted) return result;
  result.voters = top.map((m) => m.deviceId);

  const nameByKey = new Map();
  for (const m of top) {
    const k = normalizeName(m.name);
    if (!nameByKey.has(k)) nameByKey.set(k, []);
    nameByKey.get(k).push(m.name.trim());
  }
  const topKey = majority(top.map((m) => normalizeName(m.name))).value;
  const name = majority(nameByKey.get(topKey)).value;
  const qty = majority(top.map((m) => `${Number(m.quantity) || 1}|${m.unit || 'pcs'}`)).value.split('|');
  const ing = majority(top.map((m) => m.ingredientId || ''));
  const aisle = majority(top.map((m) => m.aisleId || 'pantry_spices')).value;

  result.product = {
    name,
    quantity: Number(qty[0]) || 1,
    unit: qty[1] || 'pcs',
    ingredientId: ing.value && ing.count * 2 >= top.length ? ing.value : '',
    aisleId: aisle,
    votes: devices,
  };
  const ingredients = consensusIngredients(top);
  if (ingredients) result.product.ingredients = ingredients;
  const nutrition = consensusNutrition(top);
  if (nutrition) result.product.nutrition = nutrition;
  return result;
}

/** OCR never reads a label the same way twice: take the text the others resemble most, if at least two agree. */
export function consensusIngredients(members) {
  const texts = members.map((m) => (typeof m.ingredients === 'string' ? m.ingredients.trim() : '')).filter(Boolean).slice(-MAX_LABEL_TEXTS);
  if (texts.length < 2) return '';
  let best = '';
  let bestScore = -1;
  let bestAgree = 0;
  for (const a of texts) {
    let score = 0;
    let agree = 0;
    for (const b of texts) {
      const s = nameSimilarity(a, b);
      score += s;
      if (s >= 0.6) agree++;
    }
    if (score > bestScore) {
      best = a;
      bestScore = score;
      bestAgree = agree;
    }
  }
  return bestAgree >= 2 ? best : '';
}

/** The nutrition table that two or more phones read with the same energy (kcal) and protein values. */
export function consensusNutrition(members) {
  const withTable = members.filter((m) => m.nutrition && typeof m.nutrition === 'object' && Number.isFinite(m.nutrition.kcal));
  const key = (m) => `${m.nutrition.kcal}|${m.nutrition.protein ?? ''}`;
  const { value, count } = majority(withTable.map(key));
  if (value === null || count < 2) return null;
  return withTable.find((m) => key(m) === value).nutrition;
}

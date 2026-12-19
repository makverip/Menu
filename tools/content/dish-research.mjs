#!/usr/bin/env node
/**
 * Scoring tool for the stage-6 dish research list (content/research/). No network, no dependencies.
 *
 *   node tools/content/dish-research.mjs build  --candidates <dir|file...> --sources <dir> --out <csv>
 *                                               [--date YYYY-MM-DD] [--core 150] [--common 250] [--catalog dir]
 *   node tools/content/dish-research.mjs gaps   --candidates <dir|file...> --sources <dir> --out <tsv>
 *                                               [--limit 400] [--catalog dir]
 *   node tools/content/dish-research.mjs rescore [--in content/research/dish-list.csv] [--out file]
 *                                               [--core 150] [--common 250]
 *
 * Inputs of build/gaps:
 *   candidates-*.csv   one row per dish (id, names, synonyms, stop words, course, cuisine, ... , notes), written by hand
 *   <sources>/sites.json, urls-<site>.tsv (url TAB title), top-<site>.tsv (rank TAB url): facts about recipe sites.
 *   A site in sites.json may say "cross": false (its list is only its own ranking: no s_cross) and "volume": true
 *   (a big recipe-sharing site: how many recipes it has for a dish feeds s_engage).
 * Output of build: content/research/dish-list.csv = candidate columns + the signals, score and tier.
 * rescore recomputes s_staple, score and tier from the stored signal columns after a human edits
 * staple / school_menu / home_filter. Only dish names and up to 3 URLs per dish are kept from the sources.
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { loadVocab } from './vocab.mjs';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');

// ---------------------------------------------------------------------------------------------
// Constants
// ---------------------------------------------------------------------------------------------

export const CANDIDATE_COLS = [
  'id', 'name_pl', 'name_uk', 'synonyms_pl', 'synonyms_uk', 'stop_words', 'course_id', 'cuisine_id', 'meal_times', 'tags',
  'season_months', 'staple', 'school_menu', 'home_filter', 'recipe_id', 'notes',
];
/** Candidate columns a file may leave out (taken as empty). */
const OPTIONAL_CANDIDATE_COLS = ['stop_words'];
export const SIGNAL_COLS = [
  's_cross_pl', 's_cross_uk', 's_cross', 's_engage', 's_search', 's_staple', 'score', 'tier', 'source_count', 'sources', 'checked_at',
];
export const OUT_COLS = [...CANDIDATE_COLS, ...SIGNAL_COLS];

export const CUISINES = ['ukrainian', 'polish', 'italian', 'asian', 'mexican', 'mediterranean', 'georgian', 'home_classic'];
export const HOME_FILTERS = ['holiday', 'regional', 'long', 'equipment', 'ingredient', 'restaurant'];
/** Diet tags exist in vocab.json but are derived by the app, so a candidate must not set them. */
export const DIET_TAGS = ['vegetarian', 'vegan', 'gluten_free', 'lactose_free', 'high_protein', 'light'];
export const WEIGHTS = { cross: 0.35, engage: 0.25, search: 0.25, staple: 0.15 };
export const DEFAULT_CORE = 150;
export const DEFAULT_COMMON = 250;
/** s_engage of a dish that is on a site with a top list but not in it, and the neutral value when no site qualifies. */
export const ENGAGE_NEUTRAL = 0.2;
const ID_RX = /^[a-z0-9]+(?:_[a-z0-9]+)*$/;
const MAX_SOURCES = 3;

// ---------------------------------------------------------------------------------------------
// Text normalization: percent-decode, lowercase, Cyrillic -> Latin, fold diacritics, phonetic skeleton
// ---------------------------------------------------------------------------------------------

/** Ukrainian (plus the Russian letters ы э ъ ё) -> Latin, close to the official 2010 transliteration. */
const CYRILLIC = {
  'а': 'a', 'б': 'b', 'в': 'v', 'г': 'h', 'ґ': 'g', 'д': 'd', 'е': 'e', 'є': 'ye', 'ж': 'zh', 'з': 'z', 'и': 'y', 'і': 'i',
  'ї': 'yi', 'й': 'y', 'к': 'k', 'л': 'l', 'м': 'm', 'н': 'n', 'о': 'o', 'п': 'p', 'р': 'r', 'с': 's', 'т': 't', 'у': 'u',
  'ф': 'f', 'х': 'kh', 'ц': 'ts', 'ч': 'ch', 'ш': 'sh', 'щ': 'shch', 'ь': '', 'ъ': '', 'ю': 'yu', 'я': 'ya',
  'ы': 'y', 'э': 'e', 'ё': 'yo',
};
/** Polish letters that NFD does not decompose. The rest (é, ö, ü ...) is folded by NFD. */
const POLISH = { 'ą': 'a', 'ć': 'c', 'ę': 'e', 'ł': 'l', 'ń': 'n', 'ó': 'o', 'ś': 's', 'ź': 'z', 'ż': 'z' };

/** Percent-decodes (twice at most, tolerant of malformed sequences). */
export function safeDecode(s) {
  let out = String(s ?? '');
  for (let i = 0; i < 2 && /%[0-9a-f]{2}/i.test(out); i++) {
    try {
      out = decodeURIComponent(out);
    } catch {
      out = out.replace(/(?:%[0-9a-f]{2})+/gi, (m) => {
        try { return decodeURIComponent(m); } catch { return ' '; }
      });
    }
  }
  return out;
}

/**
 * Lowercase ASCII Latin text: percent-decoded, Ukrainian transliterated, Polish and other diacritics folded,
 * apostrophes removed. Everything that is not a-z / 0-9 is left in place (the caller splits on it).
 */
export function latinize(s) {
  let out = '';
  for (const ch of safeDecode(s).normalize('NFC').toLowerCase()) {
    if (ch in CYRILLIC) out += CYRILLIC[ch];
    else if (ch in POLISH) out += POLISH[ch];
    else out += ch;
  }
  return out
    .replace(/['’ʼ`´]/g, '')
    .normalize('NFD')
    .replace(/\p{M}/gu, '');
}

/** Consonant digraphs, longest first; one left-to-right pass so nothing is rewritten twice. */
const DIGRAPHS = { shch: 's', szcz: 's', sch: 's', shh: 's', sh: 's', sz: 's', ch: 'c', cz: 'c', zh: 'z', rz: 'z', kh: 'h', ts: 'c' };
const DIGRAPH_RX = new RegExp(Object.keys(DIGRAPHS).join('|'), 'g');

/**
 * The phonetic skeleton of one Latin token (output of latinize), so different transliterations meet:
 *   1. shch szcz sch shh sh sz -> s;  ch cz -> c;  zh rz -> z;  kh -> h;  ts -> c      (one pass, longest first)
 *   2. w -> v
 *   3. ya ia ja / ye ie je / yu iu ju -> a / e / u;  yo jo -> o                        (glide + vowel)
 *   4. remaining y j -> i
 *   5. h -> g                                                                        (Ukrainian "h" vs Russian-style "g")
 *   6. doubled letters collapse (ss -> s, ii -> i)
 */
export function skeleton(token) {
  return String(token)
    .replace(DIGRAPH_RX, (m) => DIGRAPHS[m])
    .replace(/w/g, 'v')
    .replace(/[yji]([aeu])/g, '$1')
    .replace(/[yj]o/g, 'o')
    .replace(/[yj]/g, 'i')
    .replace(/h/g, 'g')
    .replace(/([a-z])\1+/g, '$1');
}

/**
 * Stop words (Polish, Ukrainian, web noise). An entry ending in "*" is a stem: every token that starts with its
 * skeleton is dropped (przepis* covers przepis, przepisy, przepisów). Others must equal the token's skeleton.
 */
const STOPWORD_LIST = [
  // Polish
  'z', 'ze', 'w', 'we', 'na', 'do', 'i', 'a', 'o', 'po', 'od', 'bez', 'dla', 'pod', 'oraz', 'jak',
  'przepis*', 'najlepsz*', 'domow*', 'szybk*', 'pyszn*', 'smaczn*', 'babcin*', 'babci', 'babcia',
  'prosty', 'prosta', 'proste', 'prostego', 'prostym', 'prosto', 'latwy', 'latwa', 'latwe',
  // Ukrainian
  'з', 'із', 'зі', 'в', 'у', 'на', 'до', 'і', 'та', 'по', 'й', 'від', 'без', 'для', 'с', 'и',
  'рецепт*', 'найкращ*', 'домашн*', 'швидк*', 'смачн*', 'бабусин*', 'бабусі', 'бабуся',
  'простий', 'проста', 'просте', 'прості', 'простого', 'легкий', 'легка', 'легке',
  // web noise in slugs
  'recipe', 'recipes', 'html', 'htm', 'php', 'aspx', 'index', 'amp',
];
let stopExact = null;
let stopStems = null;
function initStopwords() {
  stopExact = new Set();
  stopStems = [];
  for (const w of STOPWORD_LIST) {
    if (w.endsWith('*')) stopStems.push(skeleton(latinize(w.slice(0, -1))));
    else stopExact.add(skeleton(latinize(w)));
  }
}
export function isStopword(sk) {
  if (!stopExact) initStopwords();
  return stopExact.has(sk) || stopStems.some((s) => sk.startsWith(s));
}

/**
 * Significant tokens of a text, in order and without repeats: [{raw, sk}] where raw is the latinized token and
 * sk its skeleton. Dropped: stop words, pure numbers, one-letter tokens.
 */
export function significantTokenPairs(text) {
  const out = [];
  const seen = new Set();
  for (const raw of latinize(text).split(/[^a-z0-9]+/)) {
    if (raw.length < 2 || /^\d+$/.test(raw)) continue;
    const sk = skeleton(raw);
    // a one-letter skeleton of a longer word ("jaja" -> "a") must not be taken for the stop word "a"
    if (!sk || (sk.length > 1 && isStopword(sk)) || seen.has(sk)) continue;
    seen.add(sk);
    out.push({ raw, sk });
  }
  return out;
}
export const significantTokens = (text) => significantTokenPairs(text).map((p) => p.sk);

// ---------------------------------------------------------------------------------------------
// Matching a dish name against a page
// ---------------------------------------------------------------------------------------------

/**
 * Inflection endings (as skeletons) that a 4-5 letter word may take: zupa -> zupy, rosół -> rosołu, masło -> masłem,
 * паста -> пастою, lody -> lodów, białej, białym, młodych, молодих, сирників. Not "ka" (zupka, ciastka) and not
 * word endings like "du" or "et", so "kakao" does not meet "kakadu" and "pasta" does not meet "pasztet".
 */
const ENDINGS = new Set(['', 'a', 'e', 'i', 'o', 'u', 'em', 'om', 'am', 'im', 'ou', 'ei', 'ov', 'ac', 'ag', 'ic', 'ig', 'iv']);

/**
 * One requirement per significant token of a name, on its skeleton: roughly the stem, i.e. the word without its
 * inflection ending, and how a page token must meet it:
 *   <= 2 letters  "exact";
 *   3 letters     "short": the page token starts with it and has at most 5 letters ("ser" meets "sera"/"serem",
 *                 not "sernik");
 *   4-5 letters   "short" without the last letter, the page token at most one letter longer than the name's and
 *                 the rest an inflection ending (ENDINGS): "zupa" meets "zupy", "rosol" meets "rosolu" but not
 *                 "rosolowka", "kakao" meets neither "kakaowe" nor "kakadu";
 *   6-8 letters   "prefix" without the last letter ("owsianka" meets "owsianki", not "owsiane");
 *   9+ letters    "prefix" without the last two ("nalesniki" meets "nalesnik", "pomidorowa" meets "pomidorowej").
 */
export function nameRequirements(name) {
  const seen = new Set();
  const reqs = [];
  for (const sk of significantTokens(name)) {
    let req;
    if (sk.length <= 2) req = { cut: sk, mode: 'exact' };
    else if (sk.length === 3) req = { cut: sk, mode: 'short', max: 5 };
    else if (sk.length <= 5) req = { cut: sk.slice(0, -1), mode: 'short', max: sk.length + 1, word: sk };
    else if (sk.length <= 8) req = { cut: sk.slice(0, -1), mode: 'prefix' };
    else req = { cut: sk.slice(0, -2), mode: 'prefix' };
    const key = `${req.mode}:${req.cut}:${req.max || ''}`;
    if (seen.has(key)) continue;
    seen.add(key);
    reqs.push(req);
  }
  return reqs;
}

function reqAccepts(req, token) {
  if (req.mode === 'exact') return token === req.cut;
  if (!token.startsWith(req.cut)) return false;
  if (req.mode !== 'short') return true;
  if (token.length > req.max) return false;
  if (!req.word) return true;
  // an ending after the stem ("zup|y") or after the whole word ("rosół|u"); the name's word may itself be inflected
  // ("w sosie": "sos|em" is an ending, "sosie|m" is not)
  return ENDINGS.has(token.slice(req.cut.length))
    || (token.startsWith(req.word) && ENDINGS.has(token.slice(req.word.length)));
}

/** True when some requirement accepts some token (stop words of a dish against a page). */
const anyAccepts = (reqs, tokens) => reqs.some((r) => tokens.some((t) => reqAccepts(r, t)));

/** True when every requirement is met by its own (distinct) page token. */
export function requirementsMatch(reqs, tokens) {
  if (!reqs.length) return false;
  const cand = reqs.map((r) => {
    const list = [];
    for (let i = 0; i < tokens.length; i++) if (reqAccepts(r, tokens[i])) list.push(i);
    return list;
  });
  if (cand.some((l) => !l.length)) return false;
  if (reqs.length === 1) return true;
  const owner = new Array(tokens.length).fill(-1);
  const assign = (r, seen) => {
    for (const t of cand[r]) {
      if (seen[t]) continue;
      seen[t] = true;
      if (owner[t] < 0 || assign(owner[t], seen)) { owner[t] = r; return true; }
    }
    return false;
  };
  for (let r = 0; r < reqs.length; r++) if (!assign(r, new Array(tokens.length).fill(false))) return false;
  return true;
}

/** Splits a ";"-separated cell. */
export const splitList = (s) => String(s ?? '').split(';').map((x) => x.trim()).filter(Boolean);

/** The requirements of a dish's stop words: a page with a word they accept is not this dish ("Варення": "вареники"). */
export const stopRequirements = (dish) => splitList(dish.stop_words).flatMap((w) => nameRequirements(w));

/**
 * Every name of a dish as a requirement list, tagged with its language: name_pl and synonyms_pl are looked up on
 * Polish sites only, name_uk and synonyms_uk on Ukrainian ones (Ukrainian "шарлотка" is not Polish "szarlotka").
 * Each matcher also carries the dish's stop-word requirements. Names without tokens are skipped.
 */
export function dishMatchers(dish) {
  const names = [
    ...[dish.name_pl, ...splitList(dish.synonyms_pl)].map((n) => ['pl', n]),
    ...[dish.name_uk, ...splitList(dish.synonyms_uk)].map((n) => ['uk', n]),
  ];
  const stops = stopRequirements(dish);
  const seen = new Set();
  const out = [];
  for (const [lang, n] of names) {
    const reqs = nameRequirements(n);
    if (!reqs.length) continue;
    const key = `${lang}#${reqs.map((r) => `${r.mode}:${r.cut}`).sort().join('|')}`;
    if (seen.has(key)) continue;
    seen.add(key);
    out.push({ name: n, lang, reqs, stops });
  }
  return out;
}

/**
 * A one-word name is met only by the page's head words, the words before "with", "without" or "for" (HEAD_END_WORDS):
 * "pechyvo z kakao" and "gofry owsiane z kakao" are cookies and waffles, not cocoa. Longer names use all the page's words.
 */
const tokensFor = (reqs, page) => (reqs.length === 1 ? page.head : page.tokens);

/** A name against one page given as { url, title }. */
export function nameMatchesPage(name, page) {
  const reqs = nameRequirements(name);
  const p = { tokens: pageTokens(page.url, page.title), head: pageHeadTokens(page.url, page.title) };
  return requirementsMatch(reqs, tokensFor(reqs, p));
}

// ---------------------------------------------------------------------------------------------
// Pages and the corpus
// ---------------------------------------------------------------------------------------------

const EXT_RX = /\.(html?|php|aspx?)$/i;

/**
 * Decoded path segments of a URL without the extension: "https://x.pl/a/b%20c.html?q=1" -> ["a", "b c"].
 * A segment is cut at its first comma: gotujmy.pl writes "slug,category,id" and smaker.pl "slug,id,author", and
 * neither the category nor the author is part of the dish's name.
 */
export function slugSegments(url) {
  let p = String(url ?? '');
  try {
    p = new URL(p).pathname;
  } catch {
    p = p.replace(/^[a-z]+:\/\/[^/]*/i, '').replace(/[?#].*$/, '');
  }
  return safeDecode(p).split('/').map((s) => s.replace(EXT_RX, '').split(',')[0].trim()).filter(Boolean);
}

/** The unique skeleton tokens of a page: all path segments plus the title. */
export function pageTokens(url, title = '') {
  return [...new Set([...significantTokens(slugSegments(url).join(' ')), ...significantTokens(title)])];
}

/**
 * Words after which a title names what goes with the dish, not the dish, latinized: "with" z, ze, з (z), із (iz),
 * зі (zi), с (s); "without" bez, без (bez); "for" do, до (do): "pechyvo z kakao", "pierniczki bez kakao", "sos do pizzy".
 */
const HEAD_END_WORDS = new Set(['z', 'ze', 'iz', 'zi', 's', 'bez', 'do']);

/** The words of a text before its first HEAD_END_WORDS word: "pechyvo z kakao" -> "pechyvo". */
function headText(text) {
  const words = latinize(text).split(/[^a-z0-9]+/);
  const k = words.findIndex((w) => HEAD_END_WORDS.has(w));
  return (k < 0 ? words : words.slice(0, k)).join(' ');
}

/** The unique skeleton tokens of a page's head words: each path segment and the title up to "with", "without" or "for". */
export function pageHeadTokens(url, title = '') {
  return [...new Set([...slugSegments(url), title].flatMap((t) => significantTokens(headText(t))))];
}

/** "slug,category,123" (gotujmy.pl, one recipe under several categories) -> "slug,123"; other segments as they are. */
function commaSegmentKey(seg) {
  const parts = seg.replace(EXT_RX, '').split(',');
  if (parts.length < 2) return seg;
  const id = parts.slice(1).find((x) => /^\d+$/.test(x));
  return id ? `${parts[0]},${id}` : seg;
}

/**
 * Key for deduplicating URLs and joining top lists to url lists: no scheme, no www, no hash, decoded, lowercase, and
 * a last segment with commas reduced to its slug and number, so one recipe listed under several categories is one page.
 */
export function urlKey(url) {
  let s = String(url ?? '').trim();
  s = s.replace(/#.*$/, '').replace(/^[a-z]+:\/\//i, '').replace(/^www\./i, '');
  const slash = s.indexOf('/');
  const host = (slash < 0 ? s : s.slice(0, slash)).toLowerCase();
  const rest = slash < 0 ? '' : s.slice(slash);
  const segs = safeDecode(rest).toLowerCase().replace(/\/+$/, '').split('/');
  segs[segs.length - 1] = commaSegmentKey(segs[segs.length - 1]);
  return host + segs.join('/');
}

const siteKey = (s) => String(s ?? '').trim().toLowerCase().replace(/^www\./, '');

export function siteCovers(site, course) {
  const c = site.covers;
  if (c === 'all' || c === undefined || c === null) return true;
  if (Array.isArray(c)) return c.includes('all') || c.includes(course);
  return false;
}

const indexKey = (tok) => (tok.length < 3 ? tok : tok.slice(0, 3));

/**
 * Builds the in-memory corpus.
 *   sites: [{ site, lang, kind, covers }]   urls: { [site]: [{ url, title }] }   tops: { [site]: [{ rank, url }] }
 * Result: { sites: [{ ..., urlCount, topN, hasTop }], pages: [{ site, url, title, tokens, rank }], index }
 * A top-list URL that is missing from the site's url list becomes a page too.
 */
export function buildCorpus({ sites, urls = {}, tops = {} }) {
  const corpus = { sites: [], pages: [], index: new Map() };
  const urlsByKey = new Map(Object.entries(urls).map(([k, v]) => [siteKey(k), v]));
  const topsByKey = new Map(Object.entries(tops).map(([k, v]) => [siteKey(k), v]));
  sites.forEach((meta, si) => {
    const pageByUrl = new Map();
    const add = (url, title) => {
      const k = urlKey(url);
      if (!k) return null;
      let pid = pageByUrl.get(k);
      if (pid === undefined) {
        pid = corpus.pages.length;
        corpus.pages.push({
          site: si, url, title: title || '', tokens: pageTokens(url, title), head: pageHeadTokens(url, title), rank: undefined,
        });
        pageByUrl.set(k, pid);
      } else if (title && !corpus.pages[pid].title) {
        const p = corpus.pages[pid];
        p.title = title;
        p.tokens = pageTokens(p.url, title);
        p.head = pageHeadTokens(p.url, title);
      }
      return pid;
    };
    for (const r of urlsByKey.get(siteKey(meta.site)) || []) add(r.url, r.title);
    const top = topsByKey.get(siteKey(meta.site)) || [];
    let maxRank = 0;
    for (const t of top) {
      const rank = Number(t.rank);
      if (!Number.isFinite(rank) || rank < 1) continue;
      maxRank = Math.max(maxRank, rank);
      const pid = add(t.url, '');
      if (pid !== null) {
        const p = corpus.pages[pid];
        p.rank = p.rank === undefined ? rank : Math.min(p.rank, rank);
      }
    }
    corpus.sites.push({
      ...meta,
      urlCount: pageByUrl.size,
      hasTop: top.length > 0,
      topN: Math.max(top.length, maxRank),
    });
  });
  corpus.pages.forEach((p, pid) => {
    for (const t of p.tokens) {
      const k = indexKey(t);
      const list = corpus.index.get(k);
      if (list) list.push(pid); else corpus.index.set(k, [pid]);
    }
  });
  return corpus;
}

/**
 * Page ids matched by any name of the dish (ascending). A matcher with a `lang` only looks at sites of that language;
 * a one-word name only at the page's head words; a page with one of the dish's stop words is skipped.
 */
export function findDishPages(matchers, corpus) {
  const found = new Set();
  for (const m of matchers) {
    let best = null;
    for (const r of m.reqs) {
      const list = corpus.index.get(indexKey(r.cut));
      if (!list) { best = []; break; }
      if (best === null || list.length < best.length) best = list;
    }
    for (const pid of best || []) {
      if (found.has(pid)) continue;
      const page = corpus.pages[pid];
      if (m.lang && corpus.sites[page.site].lang !== m.lang) continue;
      if (!requirementsMatch(m.reqs, tokensFor(m.reqs, page))) continue;
      if (m.stops?.length && anyAccepts(m.stops, page.tokens)) continue;
      found.add(pid);
    }
  }
  return [...found].sort((a, b) => a - b);
}

/**
 * Per volume site, a function count -> percentile of that count among all dishes (0 for no recipe at all; ties take
 * the middle of their range). `pageIdsPerDish` is the list of matched page ids of every dish.
 */
export function volumePercentiles(corpus, pageIdsPerDish) {
  const tables = new Map();
  corpus.sites.forEach((s, si) => {
    if (s.volume) tables.set(si, []);
  });
  if (!tables.size) return null;
  for (const pids of pageIdsPerDish) {
    const counts = new Map();
    for (const pid of pids) {
      const si = corpus.pages[pid].site;
      if (tables.has(si)) counts.set(si, (counts.get(si) || 0) + 1);
    }
    for (const [si, list] of tables) list.push(counts.get(si) || 0);
  }
  for (const list of tables.values()) list.sort((a, b) => a - b);
  const bound = (list, c, upper) => {
    let lo = 0;
    let hi = list.length;
    while (lo < hi) {
      const mid = (lo + hi) >> 1;
      if (upper ? list[mid] <= c : list[mid] < c) lo = mid + 1; else hi = mid;
    }
    return lo;
  };
  return (si, count) => {
    const list = tables.get(si);
    if (!list || !list.length || !count) return 0;
    const below = bound(list, count, false);
    const upTo = bound(list, count, true);
    return (below + 0.5 * (upTo - below)) / list.length;
  };
}

// ---------------------------------------------------------------------------------------------
// Signals, score, tier
// ---------------------------------------------------------------------------------------------

/** s_engage contribution of one site: rank r of n -> 1 - 0.5 (r - 1) / n (1.0 .. 0.5); not in the top list -> 0.2. */
export function engageValue(rank, n) {
  if (rank === undefined || rank === null || !Number.isFinite(rank)) return ENGAGE_NEUTRAL;
  const size = Math.max(n, rank, 1);
  return Math.max(0.5, 1 - (0.5 * (rank - 1)) / size);
}

/** min(1, staple + 0.5 school_menu) */
export const stapleSignal = (staple, school) => Math.min(1, (Number(staple) || 0) + 0.5 * (Number(school) || 0));

const round1 = (n) => Math.round((n + 1e-9) * 10) / 10;
const fmt3 = (n) => String(Math.round((n + 1e-9) * 1000) / 1000);

/** 0..100, one decimal. Signals that are null/undefined/NaN drop out and the remaining weights are renormalized. */
export function computeScore({ cross, engage, search, staple }) {
  const parts = [['cross', cross], ['engage', engage], ['search', search], ['staple', staple]]
    .filter(([, v]) => v !== null && v !== undefined && v !== '' && Number.isFinite(Number(v)));
  const wsum = parts.reduce((a, [k]) => a + WEIGHTS[k], 0);
  if (!wsum) return 0;
  return round1((100 * parts.reduce((a, [k, v]) => a + WEIGHTS[k] * Number(v), 0)) / wsum);
}

/**
 * Evaluates one dish against the corpus.
 * Returns { cross_pl, cross_uk (number|null when no site of that language covers the course), cross, engage,
 *           source_count, sources: [url], pageIds }.
 */
export function evaluateDish(dish, corpus, matchers = dishMatchers(dish), volumePct = null, pageIds = findDishPages(matchers, corpus)) {
  const bySite = new Map();
  for (const pid of pageIds) {
    const si = corpus.pages[pid].site;
    if (!bySite.has(si)) bySite.set(si, []);
    bySite.get(si).push(pid);
  }
  const covering = corpus.sites.map((s, si) => [s, si]).filter(([s]) => siteCovers(s, dish.course_id));
  // A site whose list is only its own ranking ("cross": false in sites.json) says how popular a dish is there,
  // not whether the site has it, so it feeds s_engage but not s_cross.
  const crossFor = (lang) => {
    const sites = covering.filter(([s]) => s.lang === lang && s.cross !== false);
    if (!sites.length) return null;
    return sites.filter(([, si]) => bySite.has(si)).length / sites.length;
  };
  const cross_pl = crossFor('pl');
  const cross_uk = crossFor('uk');
  const present = [cross_pl, cross_uk].filter((v) => v !== null);
  const cross = present.length ? Math.max(...present) : 0;

  // s_engage per language: the mean of (a) the dish's percentile by number of recipes on each big recipe-sharing
  // ("volume") site and (b) its place in the ranking of each site with one, where the site has the dish at all.
  // The dish takes the better of the two languages, like s_cross.
  const engageFor = (lang) => {
    const parts = [];
    for (const [s, si] of covering) {
      if (s.lang !== lang) continue;
      if (s.volume && volumePct) parts.push(volumePct(si, bySite.get(si)?.length || 0));
      if (s.hasTop && bySite.has(si)) {
        const ranks = bySite.get(si).map((pid) => corpus.pages[pid].rank).filter((r) => r !== undefined);
        parts.push(engageValue(ranks.length ? Math.min(...ranks) : undefined, s.topN));
      }
    }
    return parts.length ? parts.reduce((a, b) => a + b, 0) / parts.length : null;
  };
  const engages = [engageFor('pl'), engageFor('uk')].filter((v) => v !== null);
  const engage = engages.length ? Math.max(...engages) : ENGAGE_NEUTRAL;

  // up to 3 URLs from different sites, sites with more URLs first; per site the most specific page
  const order = [...bySite.keys()].sort((a, b) => corpus.sites[b].urlCount - corpus.sites[a].urlCount
    || corpus.sites[a].site.localeCompare(corpus.sites[b].site));
  const pick = (pids) => [...pids].sort((a, b) => {
    const pa = corpus.pages[a];
    const pb = corpus.pages[b];
    return (pa.rank ?? Infinity) - (pb.rank ?? Infinity) || pa.tokens.length - pb.tokens.length
      || pa.url.length - pb.url.length || pa.url.localeCompare(pb.url);
  })[0];
  const sources = order.slice(0, MAX_SOURCES).map((si) => corpus.pages[pick(bySite.get(si))].url);
  return { cross_pl, cross_uk, cross, engage, source_count: bySite.size, sources, pageIds };
}

const num = (s) => {
  const t = String(s ?? '').trim().replace(',', '.');
  if (t === '') return null;
  const n = Number(t);
  return Number.isFinite(n) ? n : null;
};

/**
 * Fills s_staple, score and tier of rows (objects keyed by OUT_COLS) from their stored signal columns and sorts them
 * (score desc, name_pl). Returns { rows, problems }. Rows are modified in place.
 * Tier: home_filter set -> niche; the others ranked by score (ties: s_cross, then name_pl): `core`, then `common`, rest niche.
 */
export function rescoreRows(rows, { core = DEFAULT_CORE, common = DEFAULT_COMMON } = {}) {
  const problems = [];
  const cmpName = (a, b) => String(a.name_pl).localeCompare(String(b.name_pl), 'pl');
  for (const r of rows) {
    const where = `row ${r.id || r.name_pl || '?'}`;
    const flag = (v, col) => {
      const t = String(v ?? '').trim();
      if (t === '' || t === '0') return 0;
      if (t === '1') return 1;
      problems.push({ level: 'error', where, msg: `${col} must be 0 or 1, got "${t}"` });
      return 0;
    };
    const staple = flag(r.staple, 'staple');
    const school = flag(r.school_menu, 'school_menu');
    const hf = String(r.home_filter ?? '').trim();
    if (hf && !HOME_FILTERS.includes(hf)) problems.push({ level: 'error', where, msg: `unknown home_filter "${hf}" (${HOME_FILTERS.join(', ')})` });
    const pl = num(r.s_cross_pl);
    const uk = num(r.s_cross_uk);
    const stored = num(r.s_cross);
    const crossPresent = [pl, uk].filter((v) => v !== null);
    const cross = stored !== null ? stored : crossPresent.length ? Math.max(...crossPresent) : 0;
    const sStaple = stapleSignal(staple, school);
    r.s_staple = fmt3(sStaple);
    r.score = computeScore({ cross, engage: num(r.s_engage), search: num(r.s_search), staple: sStaple }).toFixed(1);
    r._cross = cross;
  }
  const byScore = (a, b) => Number(b.score) - Number(a.score) || cmpName(a, b);
  const ranked = rows.filter((r) => !String(r.home_filter ?? '').trim())
    .sort((a, b) => Number(b.score) - Number(a.score) || b._cross - a._cross || cmpName(a, b));
  const tierOf = new Map(ranked.map((r, i) => [r, i < core ? 'core' : i < core + common ? 'common' : 'niche']));
  for (const r of rows) {
    r.tier = tierOf.get(r) || 'niche';
    delete r._cross;
  }
  rows.sort(byScore);
  return { rows, problems };
}

// ---------------------------------------------------------------------------------------------
// CSV / TSV
// ---------------------------------------------------------------------------------------------

/** RFC 4180 parser (quotes, "" escapes, CRLF/LF, BOM) with a fixed delimiter. Returns { rows, lines } (first line of each row). */
export function parseCsvRows(text, delim = ',') {
  text = String(text).replace(/^﻿/, '');
  const rows = [];
  const lines = [];
  let row = [];
  let cell = '';
  let quoted = false;
  let atStart = true;
  let line = 1;
  let rowLine = 1;
  const pushRow = () => {
    if (row.some((x) => x.trim() !== '')) { rows.push(row); lines.push(rowLine); }
    row = [];
  };
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (quoted) {
      if (c === '"') {
        if (text[i + 1] === '"') { cell += '"'; i++; } else quoted = false;
      } else {
        cell += c;
        if (c === '\n') line++;
      }
    } else if (c === '"' && atStart) {
      quoted = true;
      atStart = false;
    } else if (c === delim) {
      row.push(cell); cell = ''; atStart = true;
    } else if (c === '\n' || c === '\r') {
      if (c === '\r' && text[i + 1] === '\n') i++;
      row.push(cell); cell = ''; atStart = true;
      pushRow();
      line++;
      rowLine = line;
    } else {
      cell += c;
      atStart = false;
    }
  }
  if (cell !== '' || row.length) { row.push(cell); pushRow(); }
  return { rows, lines };
}
export const parseCsv = (text, delim = ',') => parseCsvRows(text, delim).rows;

/** A cell is quoted only when it has a comma, a quote, a line break, or leading/trailing whitespace. */
export function csvCell(v) {
  const s = v === null || v === undefined ? '' : String(v);
  return /[",\r\n]/.test(s) || /^\s|\s$/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
}

/** Header + rows (objects keyed by cols) -> CSV text with LF line ends and a final newline, no BOM. */
export function toCsv(cols, rows) {
  const out = [cols.join(',')];
  for (const r of rows) out.push(cols.map((c) => csvCell(r[c])).join(','));
  return out.join('\n') + '\n';
}

function parseTsv(text) {
  return String(text).replace(/^﻿/, '').split(/\r?\n/).filter((l) => l.trim() !== '').map((l) => l.split('\t'));
}

// ---------------------------------------------------------------------------------------------
// Candidates: parsing and validation
// ---------------------------------------------------------------------------------------------

export function loadCatalogIds(dir) {
  if (!fs.existsSync(dir)) return null;
  const ids = new Set();
  for (const f of fs.readdirSync(dir)) {
    if (!f.endsWith('.json') || f.startsWith('_')) continue;
    try {
      const j = JSON.parse(fs.readFileSync(path.join(dir, f), 'utf8').replace(/^﻿/, ''));
      ids.add(typeof j?.id === 'string' && j.id ? j.id : path.basename(f, '.json'));
    } catch {
      ids.add(path.basename(f, '.json'));
    }
  }
  return ids;
}

/** Everything a candidate row is validated against. */
export function defaultContext({ catalogIds = null } = {}) {
  const v = loadVocab();
  return {
    courses: v.courses.map((c) => c.id),
    cuisines: CUISINES,
    mealTimes: v.mealTimes,
    tags: v.tags.filter((t) => !DIET_TAGS.includes(t)),
    catalogIds,
  };
}

/**
 * Validates one candidate (an object keyed by CANDIDATE_COLS, raw strings).
 * Returns { row, problems }; row is null when there is an error (the row is left out of the output).
 * Errors: id, names, course_id, cuisine_id, staple / school_menu, home_filter.
 * Warnings (the offending value is dropped): meal_times, tags, season_months, recipe_id.
 */
export function validateCandidate(raw, ctx, where = '') {
  const problems = [];
  const id = String(raw.id ?? '').trim();
  const at = `${where}${where ? ' ' : ''}[${id || '?'}]`;
  const err = (msg) => problems.push({ level: 'error', where: at, msg });
  const warn = (msg) => problems.push({ level: 'warn', where: at, msg });
  const row = {};
  for (const c of CANDIDATE_COLS) row[c] = String(raw[c] ?? '').trim();

  if (!id) err('missing id');
  else if (!ID_RX.test(id)) err(`id "${id}" must be ASCII snake_case`);
  else if (id.length > 40) err(`id "${id}" is longer than 40 characters`);
  if (!row.name_pl) err('missing name_pl');
  if (!row.name_uk) err('missing name_uk');
  if (!ctx.courses.includes(row.course_id)) err(`unknown course_id "${row.course_id}" (${ctx.courses.join(', ')})`);
  if (!ctx.cuisines.includes(row.cuisine_id)) err(`unknown cuisine_id "${row.cuisine_id}" (${ctx.cuisines.join(', ')})`);
  for (const col of ['staple', 'school_menu']) {
    if (row[col] === '') { warn(`${col} is empty, taken as 0`); row[col] = '0'; }
    else if (row[col] !== '0' && row[col] !== '1') err(`${col} must be 0 or 1, got "${row[col]}"`);
  }
  if (row.home_filter && !HOME_FILTERS.includes(row.home_filter)) err(`unknown home_filter "${row.home_filter}" (${HOME_FILTERS.join(', ')})`);

  const list = (col, allowed, what, silent = []) => {
    const kept = [];
    for (const v of splitList(row[col])) {
      if (silent.includes(v)) continue;
      if (allowed.includes(v)) { if (!kept.includes(v)) kept.push(v); } else warn(`${what} "${v}" dropped`);
    }
    row[col] = kept.join(';');
  };
  list('meal_times', ctx.mealTimes, 'unknown meal time');
  if (!row.meal_times) warn('no meal_times');
  const tagsBefore = splitList(row.tags);
  for (const t of tagsBefore) if (DIET_TAGS.includes(t)) warn(`diet tag "${t}" dropped (the app derives diet tags)`);
  list('tags', ctx.tags, 'unknown tag', DIET_TAGS);
  const months = [];
  for (const m of splitList(row.season_months)) {
    if (/^\d+$/.test(m) && +m >= 1 && +m <= 12) { if (!months.includes(String(+m))) months.push(String(+m)); } else warn(`season month "${m}" dropped (1-12)`);
  }
  row.season_months = months.join(';');
  for (const col of ['synonyms_pl', 'synonyms_uk']) {
    const items = splitList(row[col]);
    if (items.length > 6) warn(`${col} has ${items.length} entries (0-6 expected)`);
    row[col] = items.join(';');
  }
  // a stop word that meets one of the dish's own names would hide the dish's pages
  const stops = [];
  for (const w of splitList(row.stop_words)) {
    const reqs = nameRequirements(w);
    const own = [row.name_pl, row.name_uk, ...splitList(row.synonyms_pl), ...splitList(row.synonyms_uk)]
      .find((n) => anyAccepts(reqs, significantTokens(n)));
    if (!reqs.length) warn(`stop word "${w}" has no significant word, dropped`);
    else if (own) warn(`stop word "${w}" meets the dish's own name "${own}", dropped`);
    else stops.push(w);
  }
  row.stop_words = stops.join(';');
  if (row.recipe_id && ctx.catalogIds && !ctx.catalogIds.has(row.recipe_id)) {
    warn(`recipe_id "${row.recipe_id}" is not in content/catalog, dropped`);
    row.recipe_id = '';
  }
  return { row: problems.some((p) => p.level === 'error') ? null : row, problems };
}

/**
 * Parses one candidate CSV file's text. Returns { rows: [{ raw, where }], problems }.
 * Header: all CANDIDATE_COLS in any order (extra columns are ignored with a warning).
 */
export function parseCandidateText(text, fileName = 'candidates') {
  const problems = [];
  const { rows, lines } = parseCsvRows(text);
  if (!rows.length) { problems.push({ level: 'error', where: fileName, msg: 'the file is empty' }); return { rows: [], problems }; }
  const header = rows[0].map((h) => h.trim().toLowerCase());
  const missing = CANDIDATE_COLS.filter((c) => !header.includes(c) && !OPTIONAL_CANDIDATE_COLS.includes(c));
  if (missing.length) {
    problems.push({ level: 'error', where: fileName, msg: `header lacks: ${missing.join(', ')}` });
    return { rows: [], problems };
  }
  const extra = header.filter((h) => !CANDIDATE_COLS.includes(h));
  if (extra.length) problems.push({ level: 'warn', where: fileName, msg: `extra columns ignored: ${extra.join(', ')}` });
  const out = [];
  for (let i = 1; i < rows.length; i++) {
    const where = `${fileName}:${lines[i]}`;
    let cells = rows[i];
    if (cells.length === header.length - 1) cells = [...cells, ''];
    if (cells.length !== header.length) {
      problems.push({ level: 'error', where, msg: `${cells.length} cells, the header has ${header.length} (an unquoted comma?): ${cells[0] || ''}` });
      continue;
    }
    const raw = {};
    header.forEach((h, k) => { raw[h] = cells[k]; });
    out.push({ raw, where });
  }
  return { rows: out, problems };
}

/** Candidate files from dirs (every candidates-*.csv, sorted) and files, in the given order. */
export function listCandidateFiles(inputs) {
  const files = [];
  for (const p of inputs) {
    if (fs.existsSync(p) && fs.statSync(p).isDirectory()) {
      files.push(...fs.readdirSync(p).filter((f) => /^candidates-.*\.csv$/.test(f)).sort().map((f) => path.join(p, f)));
    } else files.push(p);
  }
  return files;
}

/** Normalized dish name for the "same name under two ids" check. */
/** Two names with the same key match the same pages. */
export const nameKey = (name) => nameRequirements(name).map((r) => `${r.cut}${r.mode === 'prefix' ? '*' : ''}`).join(' ');

/**
 * Validates and merges parsed candidate files (array of { file, rows, problems }).
 * Duplicate id: warn, keep the first. Same normalized name_pl under two ids: warn (both kept).
 */
export function mergeCandidates(parsed, ctx) {
  const problems = [];
  const dishes = [];
  const ids = new Map();
  const names = new Map();
  const recipes = new Map();
  for (const f of parsed) {
    problems.push(...f.problems);
    for (const { raw, where } of f.rows) {
      const { row, problems: p } = validateCandidate(raw, ctx, where);
      problems.push(...p);
      if (!row) continue;
      if (ids.has(row.id)) {
        problems.push({ level: 'warn', where: `${where} [${row.id}]`, msg: `duplicate id, the first one (${ids.get(row.id)}) is kept` });
        continue;
      }
      ids.set(row.id, where);
      const nk = nameKey(row.name_pl);
      if (nk && names.has(nk)) {
        problems.push({ level: 'warn', where: `${where} [${row.id}]`, msg: `same name_pl as ${names.get(nk).id} ("${row.name_pl}")` });
      } else if (nk) names.set(nk, row);
      if (row.recipe_id) {
        if (recipes.has(row.recipe_id)) {
          problems.push({ level: 'warn', where: `${where} [${row.id}]`, msg: `recipe_id ${row.recipe_id} is already used by ${recipes.get(row.recipe_id)}` });
        } else recipes.set(row.recipe_id, row.id);
      }
      dishes.push(row);
    }
  }
  return { dishes, problems };
}

export function loadCandidates(inputs, ctx) {
  const files = listCandidateFiles(inputs);
  const parsed = [];
  const problems = [];
  if (!files.length) problems.push({ level: 'error', where: inputs.join(' '), msg: 'no candidates-*.csv files found' });
  for (const f of files) {
    if (!fs.existsSync(f)) { problems.push({ level: 'error', where: f, msg: 'file not found' }); continue; }
    parsed.push({ file: f, ...parseCandidateText(fs.readFileSync(f, 'utf8'), path.basename(f)) });
  }
  const merged = mergeCandidates(parsed, ctx);
  return { files, dishes: merged.dishes, problems: [...problems, ...merged.problems] };
}

// ---------------------------------------------------------------------------------------------
// Sources on disk
// ---------------------------------------------------------------------------------------------

/** Reads sites.json, urls-*.tsv, top-*.tsv. Returns { sites, urls, tops, problems } (input of buildCorpus). */
export function loadSources(dir, courses = defaultContext().courses) {
  const problems = [];
  const res = { sites: [], urls: {}, tops: {}, problems };
  const sitesFile = path.join(dir, 'sites.json');
  if (!fs.existsSync(sitesFile)) {
    problems.push({ level: 'error', where: sitesFile, msg: 'sites.json not found' });
    return res;
  }
  let list;
  try {
    list = JSON.parse(fs.readFileSync(sitesFile, 'utf8').replace(/^﻿/, ''));
    if (!Array.isArray(list)) throw new Error('expected an array');
  } catch (e) {
    problems.push({ level: 'error', where: sitesFile, msg: e.message });
    return res;
  }
  const known = new Map();
  for (const s of list) {
    const site = String(s?.site ?? '').trim();
    if (!site) { problems.push({ level: 'warn', where: 'sites.json', msg: 'an entry without "site" is ignored' }); continue; }
    if (s.lang !== 'pl' && s.lang !== 'uk') { problems.push({ level: 'warn', where: `sites.json ${site}`, msg: `lang "${s.lang}" is neither pl nor uk, the site is ignored` }); continue; }
    if (known.has(siteKey(site))) { problems.push({ level: 'warn', where: `sites.json ${site}`, msg: 'duplicate site, the first entry is kept' }); continue; }
    let covers = s.covers ?? 'all';
    if (covers !== 'all') {
      if (!Array.isArray(covers)) { problems.push({ level: 'warn', where: `sites.json ${site}`, msg: 'covers must be "all" or an array, taken as "all"' }); covers = 'all'; }
      else {
        const bad = covers.filter((c) => c !== 'all' && !courses.includes(c));
        if (bad.length) problems.push({ level: 'warn', where: `sites.json ${site}`, msg: `unknown course in covers: ${bad.join(', ')}` });
      }
    }
    known.set(siteKey(site), site);
    // cross: false = the list is only the site's ranking, so it says nothing about presence (no s_cross);
    // volume: true = a big recipe-sharing site whose number of recipes per dish is an engagement signal.
    res.sites.push({ site, lang: s.lang, kind: s.kind || '', covers, cross: s.cross !== false, volume: s.volume === true });
  }
  const files = fs.readdirSync(dir);
  const read = (prefix, parseRow, target, what) => {
    for (const f of files.filter((x) => x.startsWith(prefix) && x.endsWith('.tsv')).sort()) {
      const key = siteKey(f.slice(prefix.length, -4));
      const site = known.get(key);
      if (!site) { problems.push({ level: 'warn', where: f, msg: `no site "${f.slice(prefix.length, -4)}" in sites.json, the file is ignored` }); continue; }
      const rows = [];
      let skipped = 0;
      for (const cells of parseTsv(fs.readFileSync(path.join(dir, f), 'utf8'))) {
        const r = parseRow(cells);
        if (r) rows.push(r); else skipped++;
      }
      target[site] = rows;
      if (!rows.length) problems.push({ level: 'warn', where: f, msg: `no usable ${what} rows` });
      else if (skipped > rows.length / 10 + 1) problems.push({ level: 'warn', where: f, msg: `${skipped} unusable ${what} lines skipped` });
    }
  };
  const isUrl = (u) => /^https?:\/\//i.test(String(u ?? '').trim());
  read('urls-', (c) => (isUrl(c[0]) ? { url: c[0].trim(), title: (c[1] || '').trim() } : null), res.urls, 'url');
  read('top-', (c) => {
    const rank = parseInt(String(c[0] ?? '').trim(), 10);
    return Number.isFinite(rank) && rank >= 1 && isUrl(c[1]) ? { rank, url: c[1].trim() } : null;
  }, res.tops, 'top-list');
  for (const s of res.sites) {
    if (!(s.site in res.urls) && !(s.site in res.tops)) problems.push({ level: 'warn', where: `sites.json ${s.site}`, msg: 'no urls-/top- file for this site' });
  }
  return res;
}

// ---------------------------------------------------------------------------------------------
// build
// ---------------------------------------------------------------------------------------------

/** Row of the output (strings) with the stored signals, before s_staple / score / tier. */
function signalRow(dish, ev, date) {
  const row = { ...dish };
  row.s_cross_pl = ev.cross_pl === null ? '' : fmt3(ev.cross_pl);
  row.s_cross_uk = ev.cross_uk === null ? '' : fmt3(ev.cross_uk);
  row.s_cross = fmt3(ev.cross);
  row.s_engage = fmt3(ev.engage);
  row.s_search = '';
  row.s_staple = '';
  row.score = '';
  row.tier = '';
  row.source_count = String(ev.source_count);
  row.sources = ev.sources.map((u) => u.replace(/;/g, '%3B')).join(';');
  row.checked_at = date;
  return row;
}

/**
 * Scores the dishes against the corpus. Returns { rows (sorted, with tier), matched: Set of page ids matched by any
 * dish, problems }.
 */
export function buildRows(dishes, corpus, { date, core = DEFAULT_CORE, common = DEFAULT_COMMON } = {}) {
  const matched = new Set();
  // Two passes: the volume percentiles need every dish's recipe counts first.
  const matchers = dishes.map((d) => dishMatchers(d));
  const pageIds = matchers.map((m) => findDishPages(m, corpus));
  const volumePct = volumePercentiles(corpus, pageIds);
  const rows = dishes.map((d, i) => {
    const ev = evaluateDish(d, corpus, matchers[i], volumePct, pageIds[i]);
    for (const pid of ev.pageIds) matched.add(pid);
    return signalRow(d, ev, date);
  });
  const { problems } = rescoreRows(rows, { core, common });
  return { rows, matched, problems };
}

export function todayLocal() {
  const d = new Date();
  const p = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

/** Plain-text summary of a built list (printed to stderr by the CLI). */
export function summarize(rows, corpus = null) {
  const L = [];
  const courses = [...new Set(rows.map((r) => r.course_id))].sort();
  const tiers = ['core', 'common', 'niche'];
  const pad = (s, n) => String(s).padEnd(n);
  const pct = (n, d) => (d ? `${Math.round((100 * n) / d)}%` : '-');
  L.push(`rows: ${rows.length}`);
  L.push(`per tier: ${tiers.map((t) => `${t} ${rows.filter((r) => r.tier === t).length}`).join(', ')}`);
  L.push('', `${pad('course', 12)}${tiers.map((t) => pad(t, 8)).join('')}total`);
  for (const c of courses) {
    const rs = rows.filter((r) => r.course_id === c);
    L.push(`${pad(c, 12)}${tiers.map((t) => pad(rs.filter((r) => r.tier === t).length, 8)).join('')}${rs.length}`);
  }
  const cuisines = [...new Set(rows.map((r) => r.cuisine_id))].sort();
  const top = rows.filter((r) => r.tier !== 'niche');
  L.push('', `${pad('cuisine', 14)}${pad('rows', 7)}${pad('share', 7)}${pad('core+common', 13)}share`);
  for (const c of cuisines) {
    const n = rows.filter((r) => r.cuisine_id === c).length;
    const m = top.filter((r) => r.cuisine_id === c).length;
    L.push(`${pad(c, 14)}${pad(n, 7)}${pad(pct(n, rows.length), 7)}${pad(m, 13)}${pct(m, top.length)}`);
  }
  const zero = rows.filter((r) => r.source_count === '0');
  L.push('', `rows with zero matching sites: ${zero.length}${zero.length ? ` (${zero.slice(0, 25).map((r) => r.id).join(', ')}${zero.length > 25 ? ', ...' : ''})` : ''}`);
  if (corpus) {
    for (const lang of ['pl', 'uk']) {
      const none = courses.filter((c) => !corpus.sites.some((s) => s.lang === lang && siteCovers(s, c)));
      if (none.length) L.push(`no ${lang} site covers: ${none.join(', ')} (s_cross_${lang} is empty for them)`);
    }
  }
  L.push('', '15 best-scored rows:');
  for (const r of rows.slice(0, 15)) L.push(`  ${pad(r.score, 6)}${pad(r.tier, 8)}${pad(r.course_id, 11)}${r.name_pl} (${r.source_count} sites)`);
  return L.join('\n');
}

// ---------------------------------------------------------------------------------------------
// gaps
// ---------------------------------------------------------------------------------------------

/** First two significant tokens of a page, from its title when it has one, else from its last meaningful path segment. */
function pageKeyPairs(page) {
  const fromTitle = significantTokenPairs(page.title);
  if (fromTitle.length) return fromTitle.slice(0, 2);
  const segs = slugSegments(page.url);
  for (let i = segs.length - 1; i >= 0; i--) {
    const pairs = significantTokenPairs(segs[i]);
    if (pairs.length) return pairs.slice(0, 2);
  }
  return [];
}

/**
 * Recipe pages that no candidate matched, grouped by their first two significant tokens (skeleton, cut to 5).
 * Returns rows { key, sites, urls, langs, examples } sorted by sites desc, urls desc.
 */
export function findGaps(corpus, matched, { limit = 400 } = {}) {
  const groups = new Map();
  corpus.pages.forEach((p, pid) => {
    if (matched.has(pid)) return;
    const pairs = pageKeyPairs(p);
    if (!pairs.length) return;
    const gk = pairs.map((x) => x.sk.slice(0, 5)).join(' ');
    let g = groups.get(gk);
    if (!g) { g = { key: pairs.map((x) => x.raw).join(' '), sites: new Set(), langs: new Set(), items: [] }; groups.set(gk, g); }
    g.sites.add(p.site);
    g.langs.add(corpus.sites[p.site].lang);
    g.items.push({ site: p.site, url: p.url });
  });
  const rows = [...groups.values()].map((g) => {
    const first = g.items[0];
    const other = g.items.find((i) => i.site !== first.site) || g.items[1];
    return {
      key: g.key, sites: g.sites.size, urls: g.items.length, langs: [...g.langs].sort().join(','),
      examples: [first.url, other ? other.url : ''],
    };
  });
  rows.sort((a, b) => b.sites - a.sites || b.urls - a.urls || a.key.localeCompare(b.key));
  return rows.slice(0, limit);
}

export function gapsToTsv(rows) {
  const clean = (s) => String(s).replace(/[\t\r\n]+/g, ' ');
  const lines = [['key', 'sites', 'urls', 'langs', 'example_1', 'example_2'].join('\t')];
  for (const r of rows) lines.push([r.key, r.sites, r.urls, r.langs, r.examples[0], r.examples[1]].map(clean).join('\t'));
  return lines.join('\n') + '\n';
}

// ---------------------------------------------------------------------------------------------
// rescore
// ---------------------------------------------------------------------------------------------

/**
 * Recomputes s_staple, score and tier of an existing dish-list.csv text. Every other cell stays as it is.
 * Returns { text, rows, problems }; text is null when the file cannot be used.
 */
export function rescoreText(text, opts = {}) {
  const { rows: cells, lines } = parseCsvRows(text);
  const problems = [];
  if (!cells.length) return { text: null, rows: [], problems: [{ level: 'error', where: 'dish-list', msg: 'the file is empty' }] };
  const header = cells[0].map((h) => h.trim());
  const missing = OUT_COLS.filter((c) => !header.includes(c) && !OPTIONAL_CANDIDATE_COLS.includes(c));
  if (missing.length) return { text: null, rows: [], problems: [{ level: 'error', where: 'dish-list', msg: `header lacks: ${missing.join(', ')}` }] };
  const cols = [...OUT_COLS, ...header.filter((h) => !OUT_COLS.includes(h))];
  const rows = [];
  for (let i = 1; i < cells.length; i++) {
    if (cells[i].length !== header.length) {
      problems.push({ level: 'error', where: `line ${lines[i]}`, msg: `${cells[i].length} cells, the header has ${header.length}` });
      continue;
    }
    const r = {};
    header.forEach((h, k) => { r[h] = cells[i][k]; });
    rows.push(r);
  }
  const res = rescoreRows(rows, opts);
  problems.push(...res.problems);
  if (problems.some((p) => p.level === 'error')) return { text: null, rows, problems };
  return { text: toCsv(cols, rows), rows, problems };
}

// ---------------------------------------------------------------------------------------------
// CLI
// ---------------------------------------------------------------------------------------------

const USAGE = `Usage:
  node tools/content/dish-research.mjs build  --candidates <dir|file...> --sources <dir> --out <csv>
        [--date YYYY-MM-DD] [--core ${DEFAULT_CORE}] [--common ${DEFAULT_COMMON}] [--catalog <dir>]
  node tools/content/dish-research.mjs gaps   --candidates <dir|file...> --sources <dir> --out <tsv> [--limit 400] [--catalog <dir>]
  node tools/content/dish-research.mjs rescore [--in content/research/dish-list.csv] [--out <csv>] [--core ${DEFAULT_CORE}] [--common ${DEFAULT_COMMON}]

  build    scores the candidates against the recipe sites (sites.json, urls-*.tsv, top-*.tsv) and writes the dish list
  gaps     lists recipe URLs that match no candidate, grouped by their first two words (input for a manual pass)
  rescore  recomputes s_staple, score and tier of a dish list after staple / school_menu / home_filter were edited`;

export function parseArgs(argv) {
  const o = {
    cmd: '', candidates: [], sources: '', out: '', in: path.join(ROOT, 'content', 'research', 'dish-list.csv'),
    date: '', core: DEFAULT_CORE, common: DEFAULT_COMMON, limit: 400, catalog: path.join(ROOT, 'content', 'catalog'), help: false,
  };
  const args = [...argv];
  if (args.length && !args[0].startsWith('-')) o.cmd = args.shift();
  const nat = (name, v) => {
    if (!/^\d+$/.test(String(v))) throw new Error(`${name} must be a non-negative integer, got "${v}"`);
    return parseInt(v, 10);
  };
  for (let i = 0; i < args.length; i++) {
    let a = args[i];
    if (a === '-h' || a === '--help') { o.help = true; continue; }
    let val;
    const eq = a.indexOf('=');
    if (a.startsWith('--') && eq > 0) { val = a.slice(eq + 1); a = a.slice(0, eq); }
    if (a === '--candidates') {
      if (val !== undefined) o.candidates.push(path.resolve(val));
      while (i + 1 < args.length && !args[i + 1].startsWith('--')) o.candidates.push(path.resolve(args[++i]));
      continue;
    }
    if (!['--sources', '--out', '--in', '--date', '--core', '--common', '--limit', '--catalog'].includes(a)) throw new Error(`Unknown option: ${args[i]}`);
    if (val === undefined) {
      val = args[++i];
      if (val === undefined) throw new Error(`Missing value for ${a}`);
    }
    switch (a) {
      case '--sources': o.sources = path.resolve(val); break;
      case '--out': o.out = path.resolve(val); break;
      case '--in': o.in = path.resolve(val); break;
      case '--catalog': o.catalog = path.resolve(val); break;
      case '--date':
        if (!/^\d{4}-\d{2}-\d{2}$/.test(val)) throw new Error(`--date must be YYYY-MM-DD, got "${val}"`);
        o.date = val;
        break;
      case '--core': o.core = nat(a, val); break;
      case '--common': o.common = nat(a, val); break;
      case '--limit': o.limit = Math.max(1, nat(a, val)); break;
      default: break;
    }
  }
  return o;
}

function printProblems(problems) {
  const errors = problems.filter((p) => p.level === 'error');
  const warns = problems.filter((p) => p.level !== 'error');
  for (const p of problems) console.error(`${p.level === 'error' ? 'ERROR' : 'warn '} ${p.where}: ${p.msg}`);
  if (problems.length) console.error(`${errors.length} error(s), ${warns.length} warning(s)`);
  return errors.length;
}

function writeFile(file, text) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, text, 'utf8');
}

function prepare(o) {
  const ctx = defaultContext({ catalogIds: loadCatalogIds(o.catalog) });
  const problems = [];
  if (!ctx.catalogIds) problems.push({ level: 'warn', where: o.catalog, msg: 'catalog directory not found, recipe_id is not checked' });
  const cand = loadCandidates(o.candidates, ctx);
  const src = loadSources(o.sources, ctx.courses);
  problems.push(...cand.problems, ...src.problems);
  const corpus = buildCorpus(src);
  return { cand, src, corpus, problems };
}

function main() {
  let o;
  try {
    o = parseArgs(process.argv.slice(2));
  } catch (e) {
    console.error(`${e.message}\n\n${USAGE}`);
    process.exit(2);
  }
  if (o.help || !o.cmd) { console.log(USAGE); process.exit(o.help ? 0 : 2); }
  const need = (cond, msg) => { if (!cond) { console.error(`${msg}\n\n${USAGE}`); process.exit(2); } };

  if (o.cmd === 'rescore') {
    need(fs.existsSync(o.in), `Input not found: ${o.in}`);
    const res = rescoreText(fs.readFileSync(o.in, 'utf8'), { core: o.core, common: o.common });
    const errors = printProblems(res.problems);
    if (res.text === null) process.exit(1);
    writeFile(o.out || o.in, res.text);
    console.error(`Rescored ${res.rows.length} rows -> ${o.out || o.in}`);
    console.error(summarize(res.rows));
    process.exit(errors ? 1 : 0);
  }

  if (o.cmd === 'build' || o.cmd === 'gaps') {
    need(o.candidates.length, 'Missing --candidates');
    need(o.sources, 'Missing --sources');
    need(o.out, 'Missing --out');
    const { cand, src, corpus, problems } = prepare(o);
    if (!src.sites.length) problems.push({ level: 'error', where: o.sources, msg: 'no usable sites' });
    if (o.cmd === 'build') {
      const built = buildRows(cand.dishes, corpus, { date: o.date || todayLocal(), core: o.core, common: o.common });
      problems.push(...built.problems);
      const errors = printProblems(problems);
      writeFile(o.out, toCsv(OUT_COLS, built.rows));
      console.error(`Wrote ${built.rows.length} rows -> ${o.out} (${corpus.pages.length} recipe pages from ${corpus.sites.length} sites)`);
      console.error(summarize(built.rows, corpus));
      process.exit(errors ? 1 : 0);
    }
    const matched = new Set();
    for (const d of cand.dishes) for (const pid of findDishPages(dishMatchers(d), corpus)) matched.add(pid);
    const gaps = findGaps(corpus, matched, { limit: o.limit });
    const errors = printProblems(problems);
    writeFile(o.out, gapsToTsv(gaps));
    console.error(`Wrote ${gaps.length} groups -> ${o.out} (${corpus.pages.length - matched.size} of ${corpus.pages.length} pages match no candidate)`);
    process.exit(errors ? 1 : 0);
  }

  console.error(`Unknown command: ${o.cmd}\n\n${USAGE}`);
  process.exit(2);
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) main();

import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync, spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import {
  CANDIDATE_COLS, OUT_COLS, buildCorpus, buildRows, computeScore, csvCell, defaultContext, dishMatchers, engageValue,
  evaluateDish, findDishPages, findGaps, mergeCandidates, nameMatchesPage, nameRequirements, parseCandidateText, parseCsv,
  rescoreRows, rescoreText, significantTokens, skeleton, slugSegments, stapleSignal, toCsv, urlKey, validateCandidate,
  volumePercentiles,
} from '../tools/content/dish-research.mjs';

const here = path.dirname(fileURLToPath(import.meta.url));
const SCRIPT = path.resolve(here, '../tools/content/dish-research.mjs');

const match = (name, url, title = '') => nameMatchesPage(name, { url, title });
const dish = (over = {}) => ({
  id: 'dish', name_pl: 'Kotlety mielone', name_uk: 'Котлети з фаршу', synonyms_pl: '', synonyms_uk: '', course_id: 'main',
  cuisine_id: 'polish', meal_times: 'lunch', tags: '', season_months: '', staple: '1', school_menu: '0', home_filter: '',
  recipe_id: '', notes: '', stop_words: '', ...over,
});
const site = (name, lang, covers = 'all') => ({ site: name, lang, kind: 'blog', covers });

// ---------------------------------------------------------------------------------------------
// normalization and matching
// ---------------------------------------------------------------------------------------------

test('skeleton table: digraphs, glides, w/v, h/g, doubled letters', () => {
  assert.equal(skeleton('borshch'), 'bors');
  assert.equal(skeleton('borsch'), 'bors');
  assert.equal(skeleton('borshh'), 'bors');
  assert.equal(skeleton('barszcz'), 'bars');
  assert.equal(skeleton('kurczak'), skeleton('kurchak'));
  assert.equal(skeleton('zhurek'), skeleton('zurek'));
  assert.equal(skeleton('rzodkiewka'), 'zodkevka');
  assert.equal(skeleton('wolowina'), 'volovina');
  assert.equal(skeleton('kartoplya'), skeleton('kartopla'));
  assert.equal(skeleton('yuyka'), skeleton('uika'));
  assert.equal(skeleton('kasza'), skeleton('kasha'));
  assert.equal(skeleton('kotlety'), 'kotleti');
  assert.equal(skeleton('spaghetti'), skeleton('spageti'));
  assert.equal(skeleton('golubtsi'), skeleton('holubci'));
});

test('significantTokens: percent-decoding, transliteration, diacritics, stop words, numbers', () => {
  assert.deepEqual(significantTokens('Борщ'), ['bors']);
  assert.deepEqual(significantTokens('/%D0%B1%D0%BE%D1%80%D1%89/'), ['bors']);
  assert.deepEqual(significantTokens('Rosół z kurczaka'), ['rosol', 'kurcaka']);
  assert.deepEqual(significantTokens('/przepis/123-najlepsze-domowe-pierogi-babci.html'), ['perogi']);
  assert.deepEqual(significantTokens('Простий домашній борщ з м\'ясом'), ['bors', 'masom']);
  assert.deepEqual(significantTokens('Zupa w 30 minut i na szybko'), ['zupa', 'minut']);
  assert.deepEqual(significantTokens('jaja'), ['a']); // a one-letter skeleton of a longer word is not the stop word "a"
});

test('PL inflections: "Kotlety mielone" meets "/kotlet-mielony-z-cebula/"', () => {
  assert.equal(match('Kotlety mielone', 'https://aniagotuje.pl/przepis/kotlet-mielony-z-cebula/'), true);
  assert.equal(match('Kotlety mielone', 'https://x.pl/kotlety-mielone-w-sosie'), true);
  assert.equal(match('Kotlet mielony', 'https://x.pl/przepis/kotlety-mielone.html'), true);
  assert.equal(match('Zupa pomidorowa', 'https://x.pl/zupa-pomidorowa-z-makaronem'), true);
  assert.equal(match('Rosół', 'https://x.pl/rosol-z-kury'), true);
  assert.equal(match('Rosół', 'https://x.pl/rosolu-babci'), true);
});

test('UA transliteration variants and a percent-encoded Cyrillic slug meet "Борщ"', () => {
  for (const slug of ['borshch', 'borsch', 'borshh', 'borsh', 'borshchu-ukrainskoho']) {
    assert.equal(match('Борщ', `https://x.ua/recipe/${slug}`), true, slug);
  }
  assert.equal(match('Борщ', 'https://x.ua/%D0%B1%D0%BE%D1%80%D1%89/'), true);
  assert.equal(match('Борщ', 'https://x.ua/recipe/12345', 'Червоний борщ з пампушками'), true);
  assert.equal(match('Голубці', 'https://x.ua/golubtsi-v-sousi'), true);
  assert.equal(match('Голубці', 'https://x.ua/holubci'), true);
  // a transliterated title and a Latin name written differently also meet
  assert.equal(match('Zurek', 'https://x.ua/%D0%B6%D1%83%D1%80%D0%B5%D0%BA'), true);
});

test('both tokens are needed: one of two present is not a match', () => {
  assert.equal(match('Kotlety mielone', 'https://x.pl/kotlety-schabowe'), false);
  assert.equal(match('Kotlety mielone', 'https://x.pl/mielone-mieso-na-pizze'), false);
  assert.equal(match('Zupa pomidorowa', 'https://x.pl/zupa-ogorkowa'), false);
  assert.equal(match('Борщ український', 'https://x.ua/borshch-zelenyi'), false);
  // two name tokens cannot be served by one page token ("kasza" alone is not "kasza gryczana")
  assert.equal(findDishPagesFor('Kasza gryczana', ['kasza']), false);
});

function findDishPagesFor(name, tokens) {
  const corpus = buildCorpus({ sites: [site('a.pl', 'pl')], urls: { 'a.pl': [{ url: `https://a.pl/${tokens.join('-')}`, title: '' }] } });
  return findDishPages(dishMatchers(dish({ name_pl: name, name_uk: name })), corpus).length > 0;
}

test('stop words never decide a match; short tokens are strict', () => {
  assert.deepEqual(nameRequirements('Naleśniki z serem'), [
    { cut: 'nalesni', mode: 'prefix' }, { cut: 'sere', mode: 'short', max: 6, word: 'serem' },
  ]);
  assert.equal(match('Naleśniki z serem', 'https://x.pl/nalesniki-na-szybko-z-serem-przepis'), true);
  assert.equal(match('Naleśniki z serem', 'https://x.pl/nalesniki-z-dzemem'), false);
  assert.equal(match('Ser', 'https://x.pl/sernik-krakowski'), false);
  assert.equal(match('Ser', 'https://x.pl/ser-zolty'), true);
  assert.equal(match('Ser', 'https://x.pl/sera-domowego-krok-po-kroku'), true);
  assert.equal(nameRequirements('z na do i').length, 0);
  assert.equal(match('z na do i', 'https://x.pl/z-na-do-i'), false);
});

test('a token matches its own inflections, not a longer word that shares its start', () => {
  assert.equal(match('Zupa pomidorowa', 'https://x.pl/zupy-pomidorowe-na-zime'), true);
  assert.equal(match('Rosół', 'https://x.pl/rosolu-z-kury'), true);
  assert.equal(match('Kasza gryczana', 'https://x.pl/kaszy-gryczanej-z-grzybami'), true);
  assert.equal(match('Kotlety mielone', 'https://x.pl/kotlet-mielony'), true);
  assert.equal(match('Owsianka', 'https://x.pl/owsianki-nocne'), true);
  assert.equal(match('Rosół', 'https://x.pl/rosolowka-domowa'), false);
  assert.equal(match('Tort', 'https://x.pl/tortilla-z-kurczakiem'), false);
  assert.equal(match('Kakao', 'https://x.pl/ciasto-kakaowe'), false);
  assert.equal(match('Owsianka', 'https://x.pl/ciasteczka-owsiane'), false);
});

test('a 4-5 letter word takes only inflection endings', () => {
  // the extra letter of a longer page word must be an ending, not the start of another word
  assert.equal(match('Kakao', 'https://x.pl/kakadu'), false);
  assert.equal(match('Pasta z makreli', 'https://x.pl/pasztet-z-makreli'), false);
  assert.equal(match('Pasta z makreli', 'https://x.pl/pasty-z-makreli'), true);
  assert.equal(match('Zupa pomidorowa', 'https://x.pl/zupka-pomidorowa'), false);
  assert.equal(match('Zupa pomidorowa', 'https://x.pl/zupie-pomidorowej'), true);
  assert.equal(match('Dżem truskawkowy', 'https://x.pl/dla-dzieci-truskawkowy'), false);
  // instrumental and adjective endings; the name's own word may be inflected ("w sosie" meets "z sosem")
  assert.equal(match('Kotlety z masłem', 'https://x.pl/kotlety-z-maslem'), true);
  assert.equal(match('Makaron w sosie serowym', 'https://x.pl/makaron-z-sosem-serowym'), true);
  assert.equal(match('Młode ziemniaki', 'https://x.pl/salatka-z-mlodych-ziemniakow'), true);
  assert.equal(match('Паста зі скумбрії', 'https://x.ua/pastoyu-zi-skumbriyi'), true);
});

test('a one-word name meets only the head of a page name, before "with", "without" or "for"', () => {
  assert.equal(match('Kakao', 'https://x.pl/gofry-owsiane-z-kakao'), false);
  assert.equal(match('Kakao', 'https://x.pl/pierniczki-bez-kakao'), false);
  assert.equal(match('Kakao', 'https://x.pl/kakao-owsiane'), true);
  assert.equal(match('Kakao', 'https://x.pl/przepis/goraco-kakao-z-cynamonem'), true);
  assert.equal(match('Pizza', 'https://x.pl/sos-do-pizzy'), false);
  assert.equal(match('Варення', 'https://x.ua/pechyvo-z-varennyam'), false);
  assert.equal(match('Варення', 'https://x.ua/varennya-z-vyshen'), true);
  assert.equal(match('Bigos', 'https://x.pl/kopytka-z-bigosem'), false);
  // the title too; a longer name still uses every word of the page
  assert.equal(match('Варення', 'https://x.ua/recipe/1', 'Печиво з варенням'), false);
  assert.equal(match('Kopytka z bigosem', 'https://x.pl/kopytka-z-bigosem'), true);
});

test('a URL segment ends at its first comma; one gotujmy recipe under several categories is one page', () => {
  assert.deepEqual(slugSegments('https://gotujmy.pl/kakadu,przepisy-papryka-przepis,152579.html'), ['kakadu']);
  assert.deepEqual(slugSegments('https://smaker.pl/przepisy-zupy/przepis-zupa-ogorkowa,168679,tradycyjna-kuchnia.html'),
    ['przepisy-zupy', 'przepis-zupa-ogorkowa']);
  assert.equal(urlKey('https://gotujmy.pl/kakadu,przepisy-papryka-przepis,152579.html'), 'gotujmy.pl/kakadu,152579');
  assert.equal(urlKey('https://gotujmy.pl/kakadu,przepisy-szybkie-i-smaczne-przepis,152579.html'), 'gotujmy.pl/kakadu,152579');
  assert.notEqual(urlKey('https://gotujmy.pl/kakadu,przepisy-papryka-przepis,1.html'), urlKey('https://gotujmy.pl/kakadu,przepisy-papryka-przepis,2.html'));
  // the category is not part of the name: "mielone" in "przepisy-mieso-mielone-przepis" does not make a melon salad cutlets
  assert.equal(match('Mięso mielone', 'https://gotujmy.pl/salatka-z-melona,przepisy-mieso-mielone-przepis,77.html'), false);
  const corpus = buildCorpus({
    sites: [site('gotujmy.pl', 'pl')],
    urls: {
      'gotujmy.pl': [
        { url: 'https://gotujmy.pl/rosol,przepisy-zupy-przepis,5.html', title: '' },
        { url: 'https://gotujmy.pl/rosol,przepisy-szybkie-i-smaczne-przepis,5.html', title: '' },
        { url: 'https://gotujmy.pl/rosol,przepisy-zupy-przepis,6.html', title: '' },
      ],
    },
  });
  assert.equal(corpus.pages.length, 2);
});

test('a dish\'s stop words remove pages its names would meet', () => {
  const corpus = buildCorpus({
    sites: [site('b.ua', 'uk')],
    urls: { 'b.ua': [{ url: 'https://b.ua/varennya-z-vyshen', title: '' }, { url: 'https://b.ua/varenyky-z-vyshneyu', title: '' }] },
  });
  const urls = (d) => findDishPages(dishMatchers(d), corpus).map((p) => corpus.pages[p].url);
  // "Варення" and "вареники" share their stem
  assert.deepEqual(urls(dish({ name_pl: 'Konfitura', name_uk: 'Варення' })), ['https://b.ua/varennya-z-vyshen', 'https://b.ua/varenyky-z-vyshneyu']);
  assert.deepEqual(urls(dish({ name_pl: 'Konfitura', name_uk: 'Варення', stop_words: 'вареники' })), ['https://b.ua/varennya-z-vyshen']);
});

test('Polish names are looked up on Polish sites and Ukrainian names on Ukrainian ones', () => {
  const d = dish({ name_pl: 'Szarlotka biszkoptowa', name_uk: 'Шарлотка' });
  const corpus = buildCorpus({
    sites: [site('a.pl', 'pl'), site('b.ua', 'uk')],
    urls: {
      'a.pl': [{ url: 'https://a.pl/szarlotka-na-kruchym-spodzie', title: '' }],
      'b.ua': [{ url: 'https://b.ua/sharlotka-z-yablukamy', title: '' }],
    },
  });
  const pages = findDishPages(dishMatchers(d), corpus);
  assert.deepEqual(pages.map((p) => corpus.pages[p].url), ['https://b.ua/sharlotka-z-yablukamy']);
});

test('volume sites rank dishes by their number of recipes; a ranking-only site gives no s_cross', () => {
  const sites = [
    { ...site('big.pl', 'pl'), volume: true },
    { ...site('top.pl', 'pl'), cross: false },
    site('blog.pl', 'pl'),
  ];
  const corpus = buildCorpus({
    sites,
    urls: {
      'big.pl': [
        { url: 'https://big.pl/rosol-1', title: '' }, { url: 'https://big.pl/rosol-2', title: '' },
        { url: 'https://big.pl/rosol-3', title: '' }, { url: 'https://big.pl/bigos-1', title: '' },
      ],
      'blog.pl': [{ url: 'https://blog.pl/bigos', title: '' }],
    },
    tops: { 'top.pl': [{ rank: 1, url: 'https://top.pl/rosol' }] },
  });
  const dishes = [dish({ id: 'rosol', name_pl: 'Rosół' }), dish({ id: 'bigos', name_pl: 'Bigos' }), dish({ id: 'kutia', name_pl: 'Kutia' })];
  const pageIds = dishes.map((d) => findDishPages(dishMatchers(d), corpus));
  const pct = volumePercentiles(corpus, pageIds);
  // counts on big.pl: rosol 3, bigos 1, kutia 0 -> percentiles 5/6, 3/6, 0
  assert.equal(pct(0, 3).toFixed(3), (2.5 / 3).toFixed(3));
  assert.equal(pct(0, 1).toFixed(3), (1.5 / 3).toFixed(3));
  assert.equal(pct(0, 0), 0);
  const rosol = evaluateDish(dishes[0], corpus, undefined, pct, pageIds[0]);
  // s_cross ignores top.pl: big.pl yes, blog.pl no
  assert.equal(rosol.cross_pl, 0.5);
  // s_engage: mean of the big.pl percentile and the top.pl rank value (rank 1 of 1 -> 1)
  assert.equal(rosol.engage.toFixed(3), ((2.5 / 3 + 1) / 2).toFixed(3));
  const bigos = evaluateDish(dishes[1], corpus, undefined, pct, pageIds[1]);
  assert.equal(bigos.cross_pl, 1);
  assert.equal(bigos.engage.toFixed(3), (1.5 / 3).toFixed(3));
});

test('a dish matches by name_pl, name_uk or any synonym, each on sites of its language', () => {
  const d = dish({ name_pl: 'Gołąbki', name_uk: 'Голубці', synonyms_pl: 'gołąbki w sosie pomidorowym', synonyms_uk: 'голубці в томатному соусі' });
  const corpus = buildCorpus({
    sites: [site('a.pl', 'pl'), site('b.ua', 'uk')],
    urls: {
      'a.pl': [{ url: 'https://a.pl/golabki-w-sosie', title: '' }, { url: 'https://a.pl/pierogi', title: '' }],
      'b.ua': [{ url: 'https://b.ua/recipe/1', title: 'Голубці з м\'ясом' }, { url: 'https://b.ua/recipe/2', title: 'Вареники' }],
    },
  });
  const pages = findDishPages(dishMatchers(d), corpus);
  assert.deepEqual(pages.map((p) => corpus.pages[p].url), ['https://a.pl/golabki-w-sosie', 'https://b.ua/recipe/1']);
});

// ---------------------------------------------------------------------------------------------
// signals
// ---------------------------------------------------------------------------------------------

test('per-course denominators: a baking-only site does not count for other courses', () => {
  const corpus = buildCorpus({
    sites: [site('all.pl', 'pl'), site('bake.pl', 'pl', ['baking']), site('uk-all.ua', 'uk'), site('uk-main.ua', 'uk', ['main'])],
    urls: {
      'all.pl': [{ url: 'https://all.pl/kotlet-mielony', title: '' }, { url: 'https://all.pl/sernik', title: '' }],
      'bake.pl': [{ url: 'https://bake.pl/sernik-krakowski', title: '' }],
      'uk-all.ua': [{ url: 'https://uk-all.ua/syrnyk', title: '' }],
      'uk-main.ua': [{ url: 'https://uk-main.ua/kotlety', title: '' }],
    },
  });
  // main: PL covering sites = all.pl only (bake.pl is out), matched -> 1; UK: uk-all (no match) + uk-main (match) -> 0.5
  const kotlety = evaluateDish(dish({ course_id: 'main', name_pl: 'Kotlety mielone', name_uk: 'Котлети', synonyms_uk: '' }), corpus);
  assert.equal(kotlety.cross_pl, 1);
  assert.equal(kotlety.cross_uk, 0.5);
  assert.equal(kotlety.cross, 1);
  // baking: PL covering = all.pl + bake.pl, both match sernik -> 1; UK covering = uk-all only (uk-main is main only)
  const sernik = evaluateDish(dish({ course_id: 'baking', name_pl: 'Sernik', name_uk: 'Сирник', synonyms_uk: 'сирник' }), corpus);
  assert.equal(sernik.cross_pl, 1);
  assert.equal(sernik.cross_uk, 1); // "syrnyk" is "Сирник" in Latin letters
  // half covered: only bake.pl of {all.pl, bake.pl} has "sernik krakowski"
  const half = evaluateDish(dish({ course_id: 'baking', name_pl: 'Sernik krakowski', name_uk: 'Сирник' }), corpus);
  assert.equal(half.cross_pl, 0.5);
});

test('a language with no site covering the course is absent; both absent gives 0', () => {
  const corpus = buildCorpus({
    sites: [site('bake.pl', 'pl', ['baking']), site('main.ua', 'uk', ['main'])],
    urls: { 'bake.pl': [{ url: 'https://bake.pl/sernik', title: '' }], 'main.ua': [{ url: 'https://main.ua/kotlety', title: '' }] },
  });
  const baking = evaluateDish(dish({ course_id: 'baking', name_pl: 'Sernik', name_uk: 'Сирник' }), corpus);
  assert.equal(baking.cross_pl, 1);
  assert.equal(baking.cross_uk, null);
  assert.equal(baking.cross, 1); // the other language is used
  const sauce = evaluateDish(dish({ course_id: 'sauce', name_pl: 'Sos czosnkowy', name_uk: 'Часниковий соус' }), corpus);
  assert.equal(sauce.cross_pl, null);
  assert.equal(sauce.cross_uk, null);
  assert.equal(sauce.cross, 0);
});

test('engageValue: rank 1 of 10 = 1.0, rank 10 of 10 = 0.55, present but unranked = 0.2', () => {
  assert.equal(engageValue(1, 10), 1);
  assert.equal(engageValue(10, 10), 0.55);
  assert.equal(engageValue(undefined, 10), 0.2);
  assert.equal(engageValue(5, 10), 0.8);
});

test('s_engage over sites with a top list: rank, not in the list, no top site', () => {
  const top = (...extra) => [...extra, ...Array.from({ length: 9 }, (_, i) => ({ rank: i + 2, url: `https://a.pl/other-${i}` }))];
  const mk = (rank1Url, extraUrls = [], topRows) => buildCorpus({
    sites: [site('a.pl', 'pl')],
    urls: { 'a.pl': [{ url: rank1Url, title: '' }, ...extraUrls.map((u) => ({ url: u, title: '' }))] },
    tops: { 'a.pl': topRows },
  });
  const d = dish({ name_pl: 'Kotlety mielone', name_uk: 'Котлети' });
  // rank 1 of 10
  assert.equal(evaluateDish(d, mk('https://a.pl/kotlet-mielony', [], top({ rank: 1, url: 'https://a.pl/kotlet-mielony' }))).engage, 1);
  // rank 10 of 10
  const last = [...Array.from({ length: 9 }, (_, i) => ({ rank: i + 1, url: `https://a.pl/other-${i}` })), { rank: 10, url: 'https://a.pl/kotlet-mielony' }];
  assert.equal(evaluateDish(d, mk('https://a.pl/kotlet-mielony', [], last)).engage, 0.55);
  // present on the site but not in its top list
  const notIn = Array.from({ length: 10 }, (_, i) => ({ rank: i + 1, url: `https://a.pl/other-${i}` }));
  assert.equal(evaluateDish(d, mk('https://a.pl/kotlet-mielony', [], notIn)).engage, 0.2);
  // no site with a top list
  assert.equal(evaluateDish(d, mk('https://a.pl/kotlet-mielony', [], [])).engage, 0.2);
  // a site with a top list where the dish does not match at all does not take part: the neutral 0.2 as well
  assert.equal(evaluateDish(dish({ name_pl: 'Sernik', name_uk: 'Сирник' }), mk('https://a.pl/kotlet-mielony', [], last)).engage, 0.2);
  // mean over qualifying sites: 1.0 and 0.2 -> 0.6; a third site without a top list is ignored
  const two = buildCorpus({
    sites: [site('a.pl', 'pl'), site('b.pl', 'pl'), site('c.pl', 'pl')],
    urls: {
      'a.pl': [{ url: 'https://a.pl/kotlet-mielony', title: '' }],
      'b.pl': [{ url: 'https://b.pl/kotlet-mielony', title: '' }, { url: 'https://b.pl/x', title: '' }],
      'c.pl': [{ url: 'https://c.pl/kotlet-mielony', title: '' }],
    },
    tops: { 'a.pl': [{ rank: 1, url: 'https://a.pl/kotlet-mielony' }], 'b.pl': [{ rank: 1, url: 'https://b.pl/x' }] },
  });
  assert.equal(Math.round(evaluateDish(d, two).engage * 1000) / 1000, 0.6);
});

test('a top-list URL missing from the url list still becomes a page', () => {
  const corpus = buildCorpus({
    sites: [site('a.pl', 'pl')],
    urls: { 'a.pl': [] },
    tops: { 'a.pl': [{ rank: 1, url: 'https://www.a.pl/kotlet-mielony/' }, { rank: 2, url: 'https://a.pl/sernik' }] },
  });
  assert.equal(corpus.pages.length, 2);
  const ev = evaluateDish(dish(), corpus);
  assert.equal(ev.source_count, 1);
  assert.equal(ev.engage, 1);
});

test('computeScore: weights, renormalization when s_search is empty, staple signal', () => {
  // all four signals: 100 * (0.35*1 + 0.25*0.5 + 0.25*0.2 + 0.15*1)
  assert.equal(computeScore({ cross: 1, engage: 0.5, search: 0.2, staple: 1 }), 67.5);
  // search empty: the other three weights (0.75) are renormalized
  assert.equal(computeScore({ cross: 1, engage: 0.5, search: null, staple: 1 }), 83.3);
  assert.equal(computeScore({ cross: 1, engage: 0.5, search: '', staple: 1 }), 83.3);
  assert.equal(computeScore({ cross: 0, engage: 0.2, search: null, staple: 0 }), 6.7);
  assert.equal(computeScore({ cross: 1, engage: 1, search: null, staple: 1 }), 100);
  assert.equal(stapleSignal(0, 1), 0.5);
  assert.equal(stapleSignal(1, 1), 1);
  assert.equal(stapleSignal(0, 0), 0);
  assert.equal(stapleSignal(1, 0), 1);
});

// ---------------------------------------------------------------------------------------------
// tiers, rescore, CSV
// ---------------------------------------------------------------------------------------------

const outRow = (over) => {
  const r = Object.fromEntries(OUT_COLS.map((c) => [c, '']));
  return Object.assign(r, { staple: '0', school_menu: '0', course_id: 'main', cuisine_id: 'polish', s_engage: '0.2', source_count: '0', checked_at: '2026-12-19' }, over);
};

test('tiers: sizes are parameters, home_filter forces niche and takes no slot', () => {
  const rows = [
    outRow({ id: 'a', name_pl: 'A', s_cross: '1', s_engage: '1', staple: '1' }),
    outRow({ id: 'b', name_pl: 'B', s_cross: '0.6' }),
    outRow({ id: 'c', name_pl: 'C', s_cross: '0.5' }),
    outRow({ id: 'd', name_pl: 'D', s_cross: '1', s_engage: '1', staple: '1', home_filter: 'holiday' }),
  ];
  const { rows: sorted, problems } = rescoreRows(rows, { core: 1, common: 1 });
  assert.deepEqual(problems, []);
  const tier = Object.fromEntries(sorted.map((r) => [r.id, r.tier]));
  assert.deepEqual(tier, { a: 'core', b: 'common', c: 'niche', d: 'niche' });
  assert.deepEqual(sorted.map((r) => r.id), ['a', 'd', 'b', 'c']); // by score desc then name_pl; d keeps its score
  assert.equal(sorted[0].score, '100.0');
  assert.equal(sorted[2].score, '34.7');
  // other sizes
  rescoreRows(rows, { core: 2, common: 0 });
  assert.deepEqual(Object.fromEntries(rows.map((r) => [r.id, r.tier])), { a: 'core', b: 'core', c: 'niche', d: 'niche' });
  rescoreRows(rows, { core: 0, common: 3 });
  assert.deepEqual(Object.fromEntries(rows.map((r) => [r.id, r.tier])), { a: 'common', b: 'common', c: 'common', d: 'niche' });
});

test('tier ties are broken by s_cross, then by name_pl', () => {
  const hi = outRow({ id: 'hi', name_pl: 'Zebra', s_cross: '0.5', s_engage: '0.2' }); // 30.0
  const lo = outRow({ id: 'lo', name_pl: 'Aaa', s_cross: '0.3', s_engage: '0.5' }); // (0.105+0.125)/0.75 = 30.7
  assert.equal(rescoreRows([hi, lo], { core: 1, common: 0 }).rows[0].id, 'lo'); // a higher score beats s_cross
  const tie1 = outRow({ id: 't1', name_pl: 'Zebra', s_cross: '0.5', s_engage: '0.2' });
  const tie2 = outRow({ id: 't2', name_pl: 'Aaa', s_cross: '0.5', s_engage: '0.2' });
  const res = rescoreRows([tie1, tie2], { core: 1, common: 0 });
  assert.equal(res.rows[0].id, 't2'); // equal score and s_cross: name_pl decides
  assert.equal(res.rows[0].tier, 'core');
  assert.equal(res.rows[1].tier, 'niche');
  // equal score 30.0, different s_cross: the higher s_cross takes the tier slot although its name sorts later
  const p = outRow({ id: 'p', name_pl: 'Zebra', s_cross: '0.5', s_engage: '0.2' }); // 0.175 + 0.05
  const q = outRow({ id: 'q', name_pl: 'Aaa', s_cross: '0.2', s_engage: '0.62' }); // 0.07 + 0.155
  const both = rescoreRows([q, p], { core: 1, common: 0 }).rows;
  assert.deepEqual(both.map((r) => r.score), ['30.0', '30.0']);
  assert.deepEqual(Object.fromEntries(both.map((r) => [r.id, r.tier])), { p: 'core', q: 'niche' });
  assert.deepEqual(both.map((r) => r.id), ['q', 'p']); // the file itself is ordered by score, then name_pl
});

test('rescore: a staple edit changes the tier, other cells stay untouched', () => {
  const rows = [
    outRow({ id: 'a', name_pl: 'A', name_uk: 'А', s_cross: '1', s_engage: '1', staple: '1', sources: 'https://a.pl/x;https://b.pl/y', notes: 'has, comma and "quotes"' }),
    outRow({ id: 'b', name_pl: 'B', name_uk: 'Б', s_cross: '0.6', s_cross_pl: '0.6' }),
    outRow({ id: 'c', name_pl: 'C', name_uk: 'В', s_cross: '0.5', s_cross_pl: '0.5', s_cross_uk: '' }),
  ];
  rescoreRows(rows, { core: 1, common: 1 });
  const text = toCsv(OUT_COLS, rows);
  assert.deepEqual(Object.fromEntries(rows.map((r) => [r.id, r.tier])), { a: 'core', b: 'common', c: 'niche' });

  const edited = text.replace(/^c,C,В,(.*)$/m, (line) => line); // sanity: the row exists
  assert.ok(edited.includes('\nc,C,В,'));
  const parsed = parseCsv(text);
  const header = parsed[0];
  const cRow = parsed.find((r) => r[0] === 'c');
  cRow[header.indexOf('staple')] = '1';
  const editedText = toCsv(OUT_COLS, parsed.slice(1).map((r) => Object.fromEntries(header.map((h, i) => [h, r[i]]))));

  const res = rescoreText(editedText, { core: 1, common: 1 });
  assert.deepEqual(res.problems, []);
  const out = parseCsv(res.text);
  const idx = (c) => out[0].indexOf(c);
  const byId = Object.fromEntries(out.slice(1).map((r) => [r[0], r]));
  assert.equal(byId.c[idx('tier')], 'common'); // 50.0 now beats b (34.7)
  assert.equal(byId.b[idx('tier')], 'niche');
  assert.equal(byId.c[idx('s_staple')], '1');
  assert.equal(byId.c[idx('score')], '50.0');
  assert.equal(byId.a[idx('notes')], 'has, comma and "quotes"');
  assert.equal(byId.a[idx('sources')], 'https://a.pl/x;https://b.pl/y');
  assert.equal(byId.a[idx('checked_at')], '2026-12-19');
  assert.deepEqual(out.slice(1).map((r) => r[0]), ['a', 'c', 'b']); // re-sorted
  // school_menu half counts too
  const school = rescoreRows([outRow({ id: 's', name_pl: 'S', s_cross: '0', school_menu: '1' })]).rows[0];
  assert.equal(school.s_staple, '0.5');
  // a bad flag is an error and nothing is written
  const bad = rescoreText(editedText.replace(/,1,0,,/, ',2,0,,'), { core: 1, common: 1 });
  assert.equal(bad.text, null);
  assert.equal(bad.problems.some((p) => p.level === 'error'), true);
});

test('CSV round trip: quoting happens only where needed', () => {
  assert.equal(csvCell('plain'), 'plain');
  assert.equal(csvCell('a,b'), '"a,b"');
  assert.equal(csvCell('say "hi"'), '"say ""hi"""');
  assert.equal(csvCell('two\nlines'), '"two\nlines"');
  assert.equal(csvCell(' padded'), '" padded"');
  assert.equal(csvCell(''), '');
  const rows = [
    { a: 'x', b: 'with, comma', c: 'say "hi"' },
    { a: 'multi\nline', b: '', c: 'Борщ; Żurek' },
  ];
  const text = toCsv(['a', 'b', 'c'], rows);
  assert.equal(text, 'a,b,c\nx,"with, comma","say ""hi"""\n"multi\nline",,Борщ; Żurek\n');
  assert.equal(text.includes('\r'), false);
  assert.equal(text.charCodeAt(0) === 0xfeff, false);
  const back = parseCsv(text);
  assert.deepEqual(back, [['a', 'b', 'c'], ['x', 'with, comma', 'say "hi"'], ['multi\nline', '', 'Борщ; Żurek']]);
  assert.deepEqual(parseCsv('﻿a,b\r\n1,2\r\n'), [['a', 'b'], ['1', '2']]);
});

// ---------------------------------------------------------------------------------------------
// candidates and validation
// ---------------------------------------------------------------------------------------------

const ctx = defaultContext({ catalogIds: new Set(['rec_a']) });
const candCsv = (rows) => `${CANDIDATE_COLS.join(',')}\n${rows.map((r) => CANDIDATE_COLS.map((c) => csvCell(r[c] ?? '')).join(',')).join('\n')}\n`;

test('validateCandidate: errors exclude the row, warnings drop the value', () => {
  const ok = validateCandidate(dish({ id: 'kotlety_mielone', meal_times: 'lunch;dinner', tags: 'quick;kids', season_months: '5;6', home_filter: '' }), ctx);
  assert.deepEqual(ok.problems, []);
  assert.equal(ok.row.id, 'kotlety_mielone');

  const bad = (over) => validateCandidate(dish(over), ctx);
  for (const over of [
    { id: 'Bad Id' }, { id: '' }, { id: 'a'.repeat(41) }, { name_pl: '' }, { name_uk: '' }, { course_id: 'desserts' },
    { cuisine_id: 'french' }, { staple: 'yes' }, { school_menu: '2' }, { home_filter: 'rare' },
  ]) {
    const r = bad(over);
    assert.equal(r.row, null, JSON.stringify(over));
    assert.equal(r.problems.some((p) => p.level === 'error'), true, JSON.stringify(over));
  }
  const soft = validateCandidate(dish({ meal_times: 'lunch;brunch', tags: 'quick;spicy;vegan', season_months: '5;13;x', recipe_id: 'rec_zzz' }), ctx);
  assert.equal(soft.problems.every((p) => p.level === 'warn'), true);
  assert.equal(soft.problems.length, 6);
  assert.equal(soft.row.meal_times, 'lunch');
  assert.equal(soft.row.tags, 'quick');
  assert.equal(soft.row.season_months, '5');
  assert.equal(soft.row.recipe_id, '');
  assert.equal(validateCandidate(dish({ recipe_id: 'rec_a' }), ctx).row.recipe_id, 'rec_a');
});

test('validateCandidate: a stop word that meets the dish\'s own name is dropped with a warning', () => {
  const r = validateCandidate(dish({ name_uk: 'Варення', synonyms_uk: 'варення з вишень', stop_words: 'вареники; варення ;печиво' }), ctx);
  assert.equal(r.row.stop_words, 'вареники;печиво');
  assert.equal(r.problems.length, 1);
  assert.match(r.problems[0].msg, /stop word "варення" meets the dish's own name/);
});

test('mergeCandidates: duplicate id keeps the first, same name_pl under two ids warns', () => {
  const f1 = parseCandidateText(candCsv([dish({ id: 'a', name_pl: 'Sernik' }), dish({ id: 'b', name_pl: 'Rosół' })]), 'candidates-1.csv');
  const f2 = parseCandidateText(candCsv([dish({ id: 'a', name_pl: 'Inny' }), dish({ id: 'c', name_pl: 'Sernik' }), dish({ id: 'd', course_id: 'nope' })]), 'candidates-2.csv');
  const res = mergeCandidates([{ file: 'candidates-1.csv', ...f1 }, { file: 'candidates-2.csv', ...f2 }], ctx);
  assert.deepEqual(res.dishes.map((d) => d.id), ['a', 'b', 'c']);
  assert.equal(res.dishes[0].name_pl, 'Sernik');
  assert.equal(res.problems.some((p) => p.level === 'warn' && /duplicate id/.test(p.msg) && /candidates-2\.csv:2/.test(p.where)), true);
  assert.equal(res.problems.some((p) => p.level === 'warn' && /same name_pl as a/.test(p.msg)), true);
  assert.equal(res.problems.some((p) => p.level === 'error' && /unknown course_id/.test(p.msg)), true);
});

test('parseCandidateText: header problems and row width', () => {
  assert.equal(parseCandidateText('id,name_pl\nx,y\n', 'f.csv').problems[0].level, 'error');
  const wide = `${CANDIDATE_COLS.join(',')}\nid1,a,b,c,d,,main,polish,lunch,,,1,0,,,notes,extra\n`;
  const r = parseCandidateText(wide, 'f.csv');
  assert.equal(r.rows.length, 0);
  assert.match(r.problems[0].msg, /unquoted comma/);
  // stop_words is optional in a candidate file
  const noStops = CANDIDATE_COLS.filter((c) => c !== 'stop_words');
  const old = parseCandidateText(`${noStops.join(',')}\nid1,a,b,c,d,main,polish,lunch,,,1,0,,,notes\n`, 'f.csv');
  assert.deepEqual(old.problems, []);
  assert.equal(old.rows[0].raw.course_id, 'main');
});

// ---------------------------------------------------------------------------------------------
// build rows, sources, gaps
// ---------------------------------------------------------------------------------------------

test('sources: up to 3 URLs from different sites, bigger sites first, most specific page per site', () => {
  const many = (host, n, extra) => [...extra, ...Array.from({ length: n }, (_, i) => ({ url: `https://${host}/filler-${i}`, title: '' }))];
  const corpus = buildCorpus({
    sites: [site('small.pl', 'pl'), site('big.pl', 'pl'), site('mid.pl', 'pl'), site('tiny.pl', 'pl'), site('none.pl', 'pl')],
    urls: {
      'small.pl': many('small.pl', 2, [{ url: 'https://small.pl/kotlet-mielony', title: '' }]),
      'big.pl': many('big.pl', 20, [{ url: 'https://big.pl/kotlety-mielone-z-grzybami-i-cebula', title: '' }, { url: 'https://big.pl/kotlet-mielony', title: '' }]),
      'mid.pl': many('mid.pl', 10, [{ url: 'https://mid.pl/kotlet-mielony-babci', title: '' }]),
      'tiny.pl': [{ url: 'https://tiny.pl/kotlet-mielony', title: '' }],
      'none.pl': many('none.pl', 5, []),
    },
  });
  const ev = evaluateDish(dish(), corpus);
  assert.equal(ev.source_count, 4);
  assert.deepEqual(ev.sources, ['https://big.pl/kotlet-mielony', 'https://mid.pl/kotlet-mielony-babci', 'https://small.pl/kotlet-mielony']);
  assert.equal(ev.cross_pl, 0.8);
});

test('buildRows: sorted by score then name, tiers, the full column set, sources without ";"', () => {
  const corpus = buildCorpus({
    sites: [site('a.pl', 'pl'), site('b.ua', 'uk')],
    urls: {
      'a.pl': [{ url: 'https://a.pl/kotlet-mielony', title: '' }, { url: 'https://a.pl/sernik;v=2', title: '' }],
      'b.ua': [{ url: 'https://b.ua/kotlety', title: 'Котлети з фаршу' }],
    },
  });
  const dishes = [
    dish({ id: 'sernik', name_pl: 'Sernik', name_uk: 'Сирник', course_id: 'baking', staple: '0' }),
    dish({ id: 'kotlety', staple: '1' }),
    dish({ id: 'rzadkie', name_pl: 'Nic', name_uk: 'Ніщо', home_filter: 'long', staple: '1' }),
  ];
  const { rows, matched, problems } = buildRows(dishes, corpus, { date: '2026-12-19', core: 1, common: 1 });
  assert.deepEqual(problems, []);
  assert.deepEqual(rows.map((r) => r.id), ['kotlety', 'sernik', 'rzadkie']);
  assert.deepEqual(rows.map((r) => r.tier), ['core', 'common', 'niche']);
  assert.equal(rows[0].source_count, '2');
  assert.equal(rows[0].checked_at, '2026-12-19');
  assert.equal(rows[0].s_search, '');
  assert.equal(rows[0].s_cross_pl, '1');
  assert.equal(rows[0].s_cross_uk, '1');
  assert.equal(rows[2].source_count, '0');
  assert.equal(rows[2].sources, '');
  assert.equal(rows[1].sources.includes('%3B'), true);
  assert.equal(matched.size, 3);
  assert.deepEqual(Object.keys(rows[0]).filter((k) => !OUT_COLS.includes(k)), []);
});

test('findGaps: unmatched pages grouped by their first two tokens, sites then urls', () => {
  const corpus = buildCorpus({
    sites: [site('a.pl', 'pl'), site('b.pl', 'pl'), site('c.ua', 'uk')],
    urls: {
      'a.pl': [
        { url: 'https://a.pl/przepis/kotlet-mielony', title: '' },
        { url: 'https://a.pl/przepis/zapiekanka-brokulowa', title: '' },
        { url: 'https://a.pl/przepis/zapiekanka-brokulowa-z-serem', title: '' },
        { url: 'https://a.pl/przepis/leczo', title: '' },
      ],
      'b.pl': [{ url: 'https://b.pl/zapiekanka-brokulowa.html', title: '' }, { url: 'https://b.pl/leczo-z-kielbasa', title: '' }],
      'c.ua': [{ url: 'https://c.ua/%D0%BB%D0%B5%D1%87%D0%BE/', title: '' }, { url: 'https://c.ua/r/1', title: 'Запіканка з броколі' }],
    },
  });
  const matched = new Set(findDishPages(dishMatchers(dish()), corpus));
  const gaps = findGaps(corpus, matched, { limit: 10 });
  assert.equal(gaps.some((g) => /kotlet/.test(g.key)), false); // the matched page is not a gap
  assert.equal(gaps[0].key, 'zapiekanka brokulowa');
  assert.equal(gaps[0].sites, 2);
  assert.equal(gaps[0].urls, 3);
  assert.equal(gaps[0].langs, 'pl');
  assert.notEqual(gaps[0].examples[0], gaps[0].examples[1]);
  const leczo = gaps.find((g) => g.key === 'leczo'); // a.pl "leczo" + c.ua "лечо"
  assert.equal(leczo.sites, 2); // "лечо" meets "leczo" through the skeleton
  assert.equal(leczo.langs, 'pl,uk');
  assert.equal(findGaps(corpus, matched, { limit: 1 }).length, 1);
});

// ---------------------------------------------------------------------------------------------
// CLI end to end
// ---------------------------------------------------------------------------------------------

function withTempDir(fn) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'dish-research-'));
  try { return fn(dir); } finally { fs.rmSync(dir, { recursive: true, force: true }); }
}
const run = (args) => spawnSync(process.execPath, [SCRIPT, ...args], { encoding: 'utf8' });

test('CLI build / gaps / rescore on inline fixtures', () => withTempDir((dir) => {
  const src = path.join(dir, 'sources');
  fs.mkdirSync(src);
  fs.writeFileSync(path.join(src, 'sites.json'), JSON.stringify([
    { site: 'a.pl', lang: 'pl', kind: 'blog', covers: 'all', urls: 3, top: 2, fetchedAt: '2026-12-19', robots: 'ok' },
    { site: 'b.ua', lang: 'uk', kind: 'portal', covers: 'all', urls: 2, top: 0, fetchedAt: '2026-12-19', robots: 'ok' },
  ]));
  fs.writeFileSync(path.join(src, 'urls-a.pl.tsv'), [
    'https://a.pl/przepis/kotlet-mielony\tKotlet mielony', 'https://a.pl/przepis/rosol', 'https://a.pl/przepis/leczo\t',
  ].join('\n') + '\n');
  fs.writeFileSync(path.join(src, 'urls-b.ua.tsv'), 'https://b.ua/%D0%B1%D0%BE%D1%80%D1%89/\t\nhttps://b.ua/recipe/kotlety\tКотлети з фаршу\n');
  fs.writeFileSync(path.join(src, 'top-a.pl.tsv'), '1\thttps://a.pl/przepis/rosol\n2\thttps://a.pl/przepis/kotlet-mielony\n');
  const cand = path.join(dir, 'cand');
  fs.mkdirSync(cand);
  fs.writeFileSync(path.join(cand, 'candidates-one.csv'), candCsv([
    dish({ id: 'kotlety_mielone', staple: '1', school_menu: '1', recipe_id: 'rec_a' }),
    dish({ id: 'rosol', name_pl: 'Rosół', name_uk: 'Курячий бульйон', course_id: 'soup', staple: '1' }),
  ]));
  fs.writeFileSync(path.join(cand, 'candidates-two.csv'), candCsv([
    dish({ id: 'borshch', name_pl: 'Barszcz ukraiński', name_uk: 'Борщ', synonyms_uk: 'борщ український', course_id: 'soup', cuisine_id: 'ukrainian' }),
    dish({ id: 'kutia', name_pl: 'Kutia', name_uk: 'Кутя', course_id: 'dessert', home_filter: 'holiday', staple: '0' }),
  ]));
  const catalog = path.join(dir, 'catalog');
  fs.mkdirSync(catalog);
  fs.writeFileSync(path.join(catalog, 'rec_a.json'), JSON.stringify({ id: 'rec_a' }));
  const out = path.join(dir, 'out', 'dish-list.csv');

  const built = run(['build', '--candidates', cand, '--sources', src, '--out', out, '--date', '2026-12-19', '--core', '2', '--common', '1', '--catalog', catalog]);
  assert.equal(built.status, 0, built.stderr);
  const text = fs.readFileSync(out, 'utf8');
  assert.equal(text.includes('\r'), false);
  assert.equal(text.startsWith(OUT_COLS.join(',') + '\n'), true);
  const rows = parseCsv(text).slice(1).map((r) => Object.fromEntries(OUT_COLS.map((c, i) => [c, r[i]])));
  assert.deepEqual(rows.map((r) => r.id), ['rosol', 'kotlety_mielone', 'borshch', 'kutia']);
  assert.deepEqual(rows.map((r) => r.tier), ['core', 'core', 'common', 'niche']);
  const by = Object.fromEntries(rows.map((r) => [r.id, r]));
  assert.equal(by.kotlety_mielone.source_count, '2');
  assert.equal(by.kotlety_mielone.recipe_id, 'rec_a');
  assert.equal(by.kotlety_mielone.s_engage, '0.75'); // rank 2 of 2 on a.pl: 1 - 0.5/2
  assert.equal(by.rosol.s_engage, '1');
  assert.equal(by.borshch.sources, 'https://b.ua/%D0%B1%D0%BE%D1%80%D1%89/');
  assert.equal(by.kutia.source_count, '0');
  assert.equal(by.kutia.checked_at, '2026-12-19');
  assert.match(built.stderr, /rows: 4/);
  assert.match(built.stderr, /rows with zero matching sites: 1/);
  assert.match(built.stderr, /15 best-scored rows/);

  const gapsOut = path.join(dir, 'gaps.tsv');
  const gaps = run(['gaps', '--candidates', cand, '--sources', src, '--out', gapsOut, '--limit', '5']);
  assert.equal(gaps.status, 0, gaps.stderr);
  const g = fs.readFileSync(gapsOut, 'utf8').trim().split('\n');
  assert.equal(g[0], 'key\tsites\turls\tlangs\texample_1\texample_2');
  assert.equal(g.length, 2);
  assert.match(g[1], /^leczo\t1\t1\tpl\thttps:\/\/a\.pl\/przepis\/leczo$/);

  // a human edit, then rescore in place
  const edited = text.replace(/^kutia,(.*)$/m, (l) => l.replace(',holiday,', ',,'));
  fs.writeFileSync(out, edited);
  const re = run(['rescore', '--in', out, '--core', '2', '--common', '1']);
  assert.equal(re.status, 0, re.stderr);
  const after = parseCsv(fs.readFileSync(out, 'utf8')).slice(1).map((r) => Object.fromEntries(OUT_COLS.map((c, i) => [c, r[i]])));
  assert.equal(after.find((r) => r.id === 'kutia').home_filter, '');
  assert.equal(after.find((r) => r.id === 'kutia').tier, 'niche'); // lowest score, no longer forced but ranked last
  assert.equal(after.find((r) => r.id === 'borshch').tier, 'common');
}));

test('CLI build: an unknown course exits 1 and the row is left out; usage errors exit 2', () => withTempDir((dir) => {
  const src = path.join(dir, 's');
  fs.mkdirSync(src);
  fs.writeFileSync(path.join(src, 'sites.json'), JSON.stringify([{ site: 'a.pl', lang: 'pl', kind: 'blog', covers: 'all' }]));
  fs.writeFileSync(path.join(src, 'urls-a.pl.tsv'), 'https://a.pl/kotlet-mielony\t\n');
  const file = path.join(dir, 'candidates-x.csv');
  fs.writeFileSync(file, candCsv([dish({ id: 'ok' }), dish({ id: 'bad', course_id: 'lunch' })]));
  const out = path.join(dir, 'o.csv');
  const r = run(['build', '--candidates', file, '--sources', src, '--out', out, '--date', '2026-12-19', '--catalog', path.join(dir, 'nocatalog')]);
  assert.equal(r.status, 1);
  assert.match(r.stderr, /ERROR .*\[bad\].*unknown course_id "lunch"/);
  assert.equal(parseCsv(fs.readFileSync(out, 'utf8')).length, 2);
  assert.equal(run(['build', '--sources', src]).status, 2);
  assert.equal(run(['frobnicate']).status, 2);
  assert.equal(run(['build', '--bogus']).status, 2);
  assert.equal(run(['--help']).status, 0);
  assert.equal(execFileSync(process.execPath, [SCRIPT, '--help'], { encoding: 'utf8' }).includes('rescore'), true);
}));

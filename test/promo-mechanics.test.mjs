import test from 'node:test';
import assert from 'node:assert/strict';
import {
  isPromoExpired,
  matchOfferToIngredient,
  parsePromoBannerText,
  productHead,
  resolveLeafletPricing,
  warsawToday,
  withProvenDiscount,
} from '../lib/promo-mechanics.js';

const id = (name) => matchOfferToIngredient(name)?.id ?? null;

test('productHead drops the flavour / filling / seasoning tail a leaflet title tacks on', () => {
  assert.equal(
    productHead('Ser Koryciński swojski Zarzeccy: kozieradka, czosnek niedźwiedzi, pomidor, bazylia, czosnek'),
    'Ser Koryciński swojski Zarzeccy'
  );
  assert.equal(productHead('Alpejskie Mleczko Milka o smaku czekoladowo-pomarańczowym'), 'Alpejskie Mleczko Milka');
  assert.equal(productHead('Jogurt pitny smak truskawkowy'), 'Jogurt pitny');
  assert.equal(productHead('Czekolada z dodatkiem orzechów'), 'Czekolada');
  assert.equal(productHead('Rogalik nadzienie malinowe'), 'Rogalik');
  assert.equal(productHead('Ciastko w polewie czekoladowej'), 'Ciastko');
  assert.equal(productHead('Chleb z musztardą francuską Deluxe'), 'Chleb');
  assert.equal(productHead('Bułka ze skyrem Lidl'), 'Bułka');
});

test('productHead keeps "z …" when it names the cut, oil or grain itself', () => {
  assert.equal(productHead('Filet z piersi kurczaka'), 'Filet z piersi kurczaka');
  assert.equal(productHead('Udka z kurczaka świeże'), 'Udka z kurczaka świeże');
  assert.equal(productHead('Mięso mielone z łopatki'), 'Mięso mielone z łopatki');
  assert.equal(productHead('Oliwa z oliwek extra virgin'), 'Oliwa z oliwek extra virgin');
  assert.equal(productHead('Płatki z pszenicy Nestlé'), 'Płatki z pszenicy Nestlé');
});

test('a cheese whose name lists its seasoning is cheese, never a tomato or garlic', () => {
  const offer = 'Ser Koryciński swojski Zarzeccy: kozieradka, czosnek niedźwiedzi, pomidor, bazylia, czosnek';
  assert.equal(id(offer), 'hard_cheese');
  assert.notEqual(id(offer), 'tomatoes');
  assert.notEqual(id(offer), 'garlic');
});

test('regional Polish ripened cheeses all resolve to hard_cheese', () => {
  for (const name of [
    'Ser Podlaski Mlekovita',
    'Ser Rycki Edam',
    'Ser Liliput',
    'Ser Maasdam w plastrach',
    'Ser Radamer',
    'Ser Tylżycki',
    'Ser Dziugas',
    'Ser Bursztyn',
    'Ser Gouda w kawałku',
    'Ser salami',
    'Ser żółty w plastrach',
  ]) {
    assert.equal(id(name), 'hard_cheese', name);
  }
});

test('flavoured bakery, snacks, sweets and teas never claim the fruit or condiment they name', () => {
  assert.equal(id('Chleb z musztardą francuską Deluxe'), 'bread');
  assert.notEqual(id('Chleb z musztardą francuską Deluxe'), 'mustard');

  assert.notEqual(id('Bułka ze skyrem Lidl'), 'yogurt');

  assert.equal(id('Chipsy miód na ostro Przysnacki'), 'potato_chips_salted');
  assert.notEqual(id('Chipsy miód na ostro Przysnacki'), 'honey');

  assert.equal(id('Alpejskie Mleczko Milka o smaku czekoladowo-pomarańczowym'), null);

  assert.notEqual(id('Batonik owocowy banan-jabłko-aronia Lupilu'), 'banana');
  assert.notEqual(id('Herbatka owocowo-ziołowa Herbapol Śliwka z Cynamonem'), 'plum');
  assert.notEqual(id('Bagietka czosnkowa'), 'garlic');
  assert.notEqual(id('Pomidory suszone z czosnkiem Łowicz'), 'garlic');
});

test('"Śledzie ze śliwką" is herring, not a plum', () => {
  assert.equal(id('Śledzie ze śliwką'), 'herring_fish');
  assert.notEqual(id('Śledzie ze śliwką'), 'plum');
});

test('kefir and buttermilk get their own matcher, flavoured ones are left out', () => {
  assert.equal(id('Kefir 2% Piątnica 400 g'), 'kefir');
  assert.equal(id('Maślanka naturalna Mlekovita 1000 g'), 'kefir');
  assert.notEqual(id('Kefir truskawkowy Bakoma'), 'kefir');
  assert.notEqual(id('Kefir o smaku malinowym'), 'kefir');
});

test('plain produce and condiments still match after the head is extracted', () => {
  assert.equal(id('Pomidory malinowe luzem'), 'tomatoes');
  assert.equal(id('Czosnek luzem'), 'garlic');
  assert.equal(id('Miód wielokwiatowy Sądecki Bartnik'), 'honey');
  assert.equal(id('Musztarda sarepska Roleski'), 'mustard');
  assert.equal(id('Pomarańcze luzem'), 'orange');
  assert.equal(id('Banany luzem'), 'banana');
  assert.equal(id('Śliwki węgierki'), 'plum');
  assert.equal(id('Filet z piersi kurczaka Kraina Mięs'), 'chicken_fillet');
});

test('"Śmietana 30%" / "36%" / "kremówka" is whipping cream, plain śmietana stays sour cream', () => {
  assert.equal(id('Śmietana 30% Mlekovita lub 36% Piątnica 200 g'), 'cream_30');
  assert.equal(id('Śmietana 36 % Łaciata 500 ml'), 'cream_30');
  assert.equal(id('Śmietana kremówka 30% Piątnica'), 'cream_30');
  assert.equal(id('Śmietanka 30% Łaciata 200 ml'), 'cream_30');
  assert.equal(id('Śmietana 18% Piątnica 330 g'), 'sour_cream');
  assert.equal(id('Śmietana 12% Mlekovita 400 g'), 'sour_cream');
  assert.equal(id('Śmietana 18% 300 g'), 'sour_cream');
});

test('isPromoExpired: a "Do dd.mm" deal runs to the end of its last day, across the new year too', () => {
  const today = { year: 2026, month: 12, day: 9 };
  assert.equal(isPromoExpired({ validLabel: 'Do 06.12' }, today), true);
  assert.equal(isPromoExpired({ validLabel: 'Do 08.12' }, today), true);
  assert.equal(isPromoExpired({ validLabel: 'Do 09.12' }, today), false);
  assert.equal(isPromoExpired({ validLabel: 'Do 16.12' }, today), false);
  assert.equal(isPromoExpired({ validLabel: 'Do 31.12' }, { year: 2027, month: 1, day: 2 }), true);
  assert.equal(isPromoExpired({ validLabel: 'Do 05.01' }, { year: 2026, month: 12, day: 28 }), false);
  for (const label of ['Skarbonka', 'Od 11.12', 'Gazetka tygodnia', '', 'Do 31.02']) {
    assert.equal(isPromoExpired({ validLabel: label }, today), false, label);
  }
});

test('warsawToday: the calendar date in Warsaw, not in UTC', () => {
  assert.deepEqual(warsawToday(new Date('2026-12-08T23:30:00Z')), { year: 2026, month: 12, day: 9 });
  assert.deepEqual(warsawToday(new Date('2026-07-01T21:59:00Z')), { year: 2026, month: 7, day: 1 });
});

// Biedronka 7.12–13.12.2026, page 39: "Parówki Gratka Sokołów 0,99 zł/100 g, 28% TANIEJ, cena za 100 g
// przed obniżką 1,39". Blix lists it as `price: 99`, `percentDiscount: 0` and nothing else.
test('resolveLeafletPricing: a bare Blix price is a price, not a discount', () => {
  const pricing = resolveLeafletPricing({ priceGrosze: 99, blixPercent: 0, mechanics: parsePromoBannerText('', 99, 0) });
  assert.equal(pricing.promoPrice, 0.99);
  assert.equal(pricing.regularPrice, 0.99);
  assert.equal(pricing.discountPercent, 0);
  assert.equal(pricing.discountSource, '');
  assert.equal(pricing.promoBadgePl, null);
});

test('resolveLeafletPricing: the regular price printed on the leaflet gives the discount, rounded down like the leaflet', () => {
  const box = 'Cena za 100g przed obniżką / poza promocją: 1,39';
  const pricing = resolveLeafletPricing({ priceGrosze: 99, mechanics: parsePromoBannerText(box, 99, 0) });
  assert.equal(pricing.promoPrice, 0.99);
  assert.equal(pricing.regularPrice, 1.39);
  assert.equal(pricing.discountPercent, 28);
  assert.equal(pricing.discountSource, 'leaflet');
  // Pasztet Sokołów: 2,49 zł against 3,19 zł is printed as "21% TANIEJ" (21.9 rounded down).
  const pasztet = resolveLeafletPricing({ priceGrosze: 249, mechanics: { promoPrice: 2.49, regularPrice: 3.19 } });
  assert.equal(pasztet.discountPercent, 21);
});

test('resolveLeafletPricing: Blix\'s own percentage and a multi-buy mechanic are discounts too', () => {
  const blix = resolveLeafletPricing({ priceGrosze: 750, blixPercent: 25 });
  assert.equal(blix.discountPercent, 25);
  assert.equal(blix.regularPrice, 10);
  assert.equal(blix.discountSource, 'leaflet');

  const twoPlusTwo = resolveLeafletPricing({
    priceGrosze: 0,
    mechanics: parsePromoBannerText('2+2 GRATIS MLEKO UHT 3,2%', 0, 0),
  });
  assert.equal(twoPlusTwo.promoPrice, 0);
  assert.equal(twoPlusTwo.discountPercent, 50);
  assert.equal(twoPlusTwo.discountSource, 'mechanic');
});

// Same leaflet, page 51: "DRUGI ZA 1 zł — Ser Grana Padano Gusto Bello 200 g, przed obniżką 16,19".
// Blix: `price: 100`. The card used to read "1,00 zł, -90%" against an 11,99 zł reference price.
test('resolveLeafletPricing: a 1,00 zł token price is the second pack\'s price, so the pack has none', () => {
  const pricing = resolveLeafletPricing({ priceGrosze: 100, mechanics: parsePromoBannerText('', 100, 0) });
  assert.equal(pricing.promoPrice, 0);
  assert.equal(pricing.discountPercent, 0);
  assert.equal(pricing.promoBadgePl, 'Za 1 zł przy zakupie');
  assert.equal(pricing.promoBadgeUk, 'За 1 zł при покупці');

  const grosz = resolveLeafletPricing({ priceGrosze: 1 });
  assert.equal(grosz.promoPrice, 0);
  assert.equal(grosz.promoBadgePl, 'Za 1 gr przy zakupie');

  // 0,99 zł and 1,49 zł are ordinary prices.
  assert.equal(resolveLeafletPricing({ priceGrosze: 99 }).promoPrice, 0.99);
  assert.equal(resolveLeafletPricing({ priceGrosze: 149 }).promoBadgePl, null);
});

test('withProvenDiscount: a cached promo that cannot say where its discount came from loses it', () => {
  // What the old scraper served for three quarters of the feed: a flat -18% on promo × 1,22.
  const flat = withProvenDiscount({ id: 'a', promoPrice: 12.89, regularPrice: 15.73, discountPercent: 18 });
  assert.equal(flat.discountPercent, 0);
  assert.equal(flat.regularPrice, 12.89);
  assert.equal(flat.promoPrice, 12.89);

  const token = withProvenDiscount({ id: 'b', promoPrice: 1, regularPrice: 11.99, discountPercent: 90 });
  assert.equal(token.promoPrice, 0);
  assert.equal(token.discountPercent, 0);
  assert.equal(token.promoBadgePl, 'Za 1 zł przy zakupie');

  const printed = { id: 'c', promoPrice: 3.13, regularPrice: 4.48, discountPercent: 30, discountSource: 'leaflet' };
  assert.deepEqual(withProvenDiscount(printed), printed);

  // A multi-buy keeps its mechanic; the app derives "2+2 = -50%" from it.
  const multi = withProvenDiscount({
    id: 'd', promoPrice: 0, regularPrice: 0, discountPercent: 50,
    mechanicType: 'BUY_X_GET_Y_FREE', minBuyQty: 4, freeQty: 2, promoBadgePl: '2+2 GRATIS',
  });
  assert.equal(multi.mechanicType, 'BUY_X_GET_Y_FREE');
  assert.equal(multi.freeQty, 2);
  assert.equal(multi.promoBadgePl, '2+2 GRATIS');
});

test('baby formula, porridge, jars and seasoning mixes are no recipe ingredient', () => {
  for (const name of [
    'Mleko Bebiko 2', 'Mleko następne Bio Combiotik 2 po 6 m-cu HiPP', 'Mleko następne Bebilon Advance 3 po 6 m-cu',
    'Mleko Nan Optipro Plus 2 Nestlé', 'Kaszka mleczno-ryżowa malina mniam BoboVita',
    'Danie dla niemowląt Spaghetti z kurczakiem Gerber', 'Pomysł na... soczysty kurczak z papryką i ziołami Winiary', 'Double Wrap Sakura pieczony łosoś i awokado Sushi Sakura', 'Lunchbox makaron oliwki ser mozzarella kurczak Vital Fresh',
  ]) assert.equal(id(name), null, name);
  assert.equal(id('Mleko UHT Łaciate 2%'), 'milk');
  assert.equal(id('Papier toaletowy nawilżany dla niemowląt'), 'toilet_paper');
});

test('an offer goes to the product it is, not to the one it is named after', () => {
  const expected = {
    'Filet z piersi kaczki bez kości ze skórą Kaufland': null,
    'Indyk - filet z piersi XXL Rzeźnik': 'turkey_breast_fillet',
    'Udo z indyka Kaufland': null,
    'Danie kurczak po chińsku Goong': null,
    'Cukier wanilinowy Gellwe': 'vanilla_sugar',
    'Soda oczyszczona Bakello': 'baking_soda',
    'Koncentrat pomidorowy Dawtona': 'tomato_paste',
    'Czekolada gorzka 70% Deliss': 'dark_chocolate',
    'Czekolada biała Allegro': null,
    'Łosoś norweski wędzony na zimno w plastrach Marinero': 'smoked_salmon',
    'Łosoś atlantycki filet bez skóry Deluxe': 'salmon_fish',
    'Orzechy nerkowca Alesto': 'cashews',
    'Ciastka Delicje Szampańskie o smaku pomarańczowym': null,
    'Herbatniki Petit Beurre Bonitki': 'butter_biscuits',
    'Puszysty serek twarogowy Almette': 'cream_cheese',
    'Gin Ameris Grapefruit': null,
    'Polędwiczka łososiowa wiśnią wędzona Sława': null,
    'Łososie wędzone Nautica i Deluxe': 'smoked_salmon',
    'Chipsy z jabłek': null,
    'Kapusta z grzybami Taurus': null,
    'Pomidory cherry gałązka': 'cherry_tomatoes',
    'Pomidory śliwkowe': 'tomatoes',
  };
  for (const [name, ingredient] of Object.entries(expected)) assert.equal(id(name), ingredient, name);
});

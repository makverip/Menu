import test from 'node:test';
import assert from 'node:assert/strict';
import { isPromoExpired, matchOfferToIngredient, productHead, warsawToday } from '../lib/promo-mechanics.js';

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

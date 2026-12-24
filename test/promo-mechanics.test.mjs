import test from 'node:test';
import assert from 'node:assert/strict';
import { classify, matchOfferToIngredient, productHead, warsawToday } from '../lib/promo-mechanics.js';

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

test('warsawToday: the calendar date in Warsaw, not in UTC', () => {
  assert.deepEqual(warsawToday(new Date('2026-12-08T23:30:00Z')), { year: 2026, month: 12, day: 9 });
  assert.deepEqual(warsawToday(new Date('2026-07-01T21:59:00Z')), { year: 2026, month: 7, day: 1 });
});

test('baby formula, porridge, jars and seasoning mixes are no recipe ingredient', () => {
  for (const name of [
    'Mleko Bebiko 2', 'Mleko następne Bio Combiotik 2 po 6 m-cu HiPP', 'Mleko następne Bebilon Advance 3 po 6 m-cu',
    'Mleko Nan Optipro Plus 2 Nestlé', 'Kaszka mleczno-ryżowa malina mniam BoboVita',
    'Danie dla niemowląt Spaghetti z kurczakiem Gerber', 'Pomysł na... soczysty kurczak z papryką i ziołami Winiary', 'Double Wrap Sakura pieczony łosoś i awokado Sushi Sakura', 'Lunchbox makaron oliwki ser mozzarella kurczak Vital Fresh',
  ]) assert.equal(id(name), null, name);
  assert.equal(id('Mleko UHT Łaciate 2%'), 'milk');
  assert.equal(id('Papier toaletowy nawilżany dla niemowląt'), 'moist_toilet_paper');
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

test('raw pork loin is pork loin, a roast from the deli is not', () => {
  assert.equal(id('Schab wieprzowy bez kości pakowany próżniowo Kraina Mięs'), 'pork_loin');
  assert.notEqual(id('Schab pieczony na maśle Biedronka'), 'pork_loin');
});

test('matchOfferToIngredient: new produce & dairy/pantry matchers resolve to exact Android catalog ids', () => {
  assert.equal(matchOfferToIngredient('Granat')?.id, 'pomegranate_fruit');
  assert.equal(matchOfferToIngredient('Kaki')?.id, 'persimmon_fruit');
  assert.equal(matchOfferToIngredient('Mandarynki')?.id, 'mandarin');
  assert.equal(matchOfferToIngredient('Ser Mascarpone Galbani')?.id, 'mascarpone');
  assert.equal(matchOfferToIngredient('Cukier puder')?.id, 'powdered_sugar');
  assert.equal(matchOfferToIngredient('Kakao DecoMorreno')?.id, 'cocoa');
});

test('matchOfferToIngredient: "Serek Danio truskawka" does not match fresh berries', () => {
  assert.notEqual(matchOfferToIngredient('Serek Danio truskawka')?.id, 'berries');
});

test('baking powder is food, and cosmetics are no ingredient', () => {
  assert.equal(classify('Proszek do pieczenia Gellwe 4-pak'), 'FOOD');
  assert.equal(classify('Proszek do czyszczenia'), 'NON_FOOD');
  assert.equal(matchOfferToIngredient('Maszynka do golenia BIC3 Hybrid'), null);
  assert.equal(matchOfferToIngredient('Żel pod prysznic Kozie mleko Ziaja'), null);
  assert.equal(matchOfferToIngredient('Płyn do mycia naczyń Fairy Cytryna')?.id, 'dish_soap');
});

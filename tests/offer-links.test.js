import { test } from 'node:test';
import assert from 'node:assert/strict';
import { matchOfferToIngredient } from '../lib/promo-mechanics.js';
import { packsFromText } from '../lib/chains/offer.js';

const id = (name) => matchOfferToIngredient(name)?.id ?? '';
const links = (pairs) => {
  for (const [name, expected] of pairs) assert.equal(id(name), expected, name);
};

test('a product is not taken for another one it resembles', () => {
  links([
    ['Oliwa z oliwek extra virgin Enzo Mucelli 0,5 l', ''],
    ['Melon kg', ''],
    ['Nasza Spiżarnia borówka 280 g', ''],
    ['Konfitura z malin Stovit 260 g', ''],
    ['Borówka amerykańska 500 g', 'berries'],
    ['Papier toaletowy nawilżany, dla dzieci Floralys 60 szt.', 'moist_toilet_paper'],
    ['Papier toaletowy rumiankowy Floralys 8 rolek', 'toilet_paper'],
    ['Worki na śmieci Liff 60 l 22 szt', 'trash_bags_60l'],
    ['Worki na śmieci Liff 35 l 34 szt', 'trash_bags_35l'],
    ['Worki na śmieci z taśmą 20 l', ''],
    ['Kabanosy wegańskie Tarczyński 90 g', ''],
    ['Parówki roślinne 200 g', ''],
  ]);
});

test('raw pork is not sliced ham or smoked bacon', () => {
  links([
    ['Boczek wieprzowy bez żeberek', 'raw_bacon'],
    ['Boczek surowy kg', 'raw_bacon'],
    ['Boczek ze skórą do pieczenia', 'raw_bacon'],
    ['Boczek wędzony bez żeberek', 'bacon_ham'],
    ['Boczek w plastrach 150 g', 'bacon_ham'],
    ['Szynka wieprzowa z kością kg', ''],
    ['Szynka wieprzowa bez kości', ''],
    ['Szynka surowa dojrzewająca w plastrach', 'bacon_ham'],
    ['Szynka z kurcząt mielona Drosed 110 g', ''],
    ['Szynka Boryny', 'bacon_ham'],
  ]);
});

test('cream, wings and cherry tomatoes are found under their usual names', () => {
  links([
    ['Śmietanka Polska Mlekovita 30% 330 ml', 'cream_30'],
    ['Śmietanka UHT bez laktozy Mlekovita 30%', 'cream_30'],
    ['Śmietana 18% Polska Mlekovita 200 g', 'sour_cream'],
    ['Skrzydło z kurczaka', 'chicken_wings'],
    ['Pomidor koktajlowy gałązka 250 g', 'cherry_tomatoes'],
  ]);
});

test('the litres of a bag are not the size of the pack', () => {
  assert.deepEqual(packsFromText('Worki na śmieci 20 l 30 szt'), [{ qty: 30, unit: 'pcs' }]);
  assert.deepEqual(packsFromText('Worki na śmieci 20 l'), []);
  assert.deepEqual(packsFromText('Ziemniaki worek 5 kg'), [{ qty: 5000, unit: 'g' }]);
});

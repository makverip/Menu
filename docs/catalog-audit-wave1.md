# Catalog audit

Generated at: 2026-12-20T04:29:31.227Z

| Metric | Count |
|---|---|
| Built-in recipes (content/catalog) | 299 |
| Pack recipes (content/recipes.json) | 0 |
|   of which override a built-in id | 0 |
|   of which are new additions | 0 |
| Pack removedRecipeIds | 0 |
| Pack photoOverrides | 0 |
| Effective recipes (built-in - removed + pack) | 299 |
| Recipes with schema 2 / structured steps | 299 |

## 1. Coverage of the research list

Research list: 774 dishes. A dish is covered when its recipe_id names an effective recipe, or else by name: after lowercasing and stripping diacritics, equality, containment of all word stems (first 5 letters) or Jaccard overlap >= 0.6.

| Tier | Dishes | Covered | Missing | Coverage |
|---|---|---|---|---|
| core | 150 | 150 | 0 | 100% |
| common | 250 | 154 | 96 | 62% |
| niche | 374 | 99 | 275 | 26% |

Missing core/common dishes, by score (60 of 96 shown):

| Score | Tier | PL | UK | courseId | cuisineId | Closest recipe (not counted) |
|---|---|---|---|---|---|---|
| 78.9 | common | Dżem domowy | Джем | sauce | polish |  |
| 77.5 | common | Zupa gryczana | Гречаний суп | soup | ukrainian | rec_buckwheat_chicken (0.40) |
| 77.4 | common | Zupa rybna | Юшка рибна | soup | ukrainian |  |
| 77.1 | common | Naleśniki z mięsem | Налисники з м'ясом | main | ukrainian | rec_uk_zapiekanka_ziemniaczana_z_miesem (0.40) |
| 76.8 | common | Cukinia duszona | Тушковані кабачки | side | ukrainian |  |
| 76.8 | common | Makaron z truskawkami | Макарони з полуницею | main | polish | rec_pl_truskawki_ze_smietana (0.50) |
| 76.8 | common | Zrazy ziemniaczane z mięsem | Зрази картопляні з м'ясом | main | ukrainian | rec_uk_zapiekanka_ziemniaczana_z_miesem (0.50) |
| 76.4 | common | Dynia pieczona | Запечений гарбуз | side | home_classic |  |
| 76.2 | common | Gyros z kurczaka | Гірос з курки | main | mediterranean |  |
| 76.2 | common | Roladki z kurczaka | Курячі рулетики | main | polish | rec_buckwheat_chicken (0.40) |
| 75.9 | common | Stek wołowy z patelni | Стейк з яловичини на пательні | main | home_classic |  |
| 75.8 | common | Majonez domowy | Домашній майонез | sauce | home_classic |  |
| 75.7 | common | Knedle ze śliwkami | Кнедлі зі сливами | main | polish |  |
| 75.6 | common | Sos musztardowy | Гірчичний соус | sauce | home_classic |  |
| 75.4 | common | Sos serowy | Сирний соус | sauce | home_classic |  |
| 75.1 | common | Sos chrzanowy | Хріновий соус | sauce | polish |  |
| 74.9 | common | Bułki domowe | Домашні булочки | baking | polish |  |
| 74.6 | common | Cynamonki | Булочки з корицею | baking | home_classic |  |
| 74.5 | common | Jajka w sosie musztardowym z ziemniakami | Яйця в гірчичному соусі з картоплею | main | polish |  |
| 74.4 | common | Ciasto z rabarbarem | Пиріг з ревенем | baking | polish |  |
| 74.4 | common | Makaron z kiełbasą w sosie pomidorowym | Макарони з ковбасою в томатному соусі | main | polish | rec_pl_parowki (0.50) |
| 74.4 | common | Pirożki z ziemniakami | Пиріжки з картоплею | baking | ukrainian | rec_uk_smazena_kartoplia_z_hrybamy (0.50) |
| 74.2 | common | Wątróbka duszona w śmietanie | Печінка тушкована в сметані | main | ukrainian | rec_pl_watrobka_z_cebula (0.50) |
| 74 | common | Krem z cukinii | Крем-суп з кабачків | soup | polish | rec_hc_krem_z_marchewki (0.50) |
| 73.7 | common | Pieguski | Печиво з шоколадними краплями | baking | home_classic |  |
| 73.4 | common | Cannelloni z mięsem | Канелоні з фаршем | main | italian |  |
| 73.4 | common | Ciasto czekoladowe | Шоколадний пиріг | baking | home_classic |  |
| 73.4 | common | Zupa porowa | Суп з пореєм | soup | polish |  |
| 73.3 | common | Sałatka z brokułem | Салат з броколі | salad | polish |  |
| 73.3 | common | Szaszłyk wieprzowy po ukraińsku | Шашлик | main | ukrainian |  |
| 73.3 | common | Zupa cebulowa | Цибулевий суп | soup | home_classic |  |
| 72.9 | common | Masło orzechowe domowe | Домашня арахісова паста | sauce | home_classic |  |
| 72.8 | common | Sos beszamelowy | Соус бешамель | sauce | home_classic |  |
| 72.7 | common | Ciasto z truskawkami | Полуничний пиріг | baking | polish | rec_pl_ciasto_ucierane_z_owocami (0.50) |
| 72.7 | common | Murzynek | Шоколадний пиріг на какао | baking | polish |  |
| 72.5 | common | Makaron z kurczakiem i szpinakiem w sosie śmietanowym | Паста з куркою та шпинатом у вершковому соусі | main | italian | rec_it_pasta_alfredo (0.57) |
| 72.4 | common | Pierogi z wiśniami | Вареники з вишнями | main | ukrainian | rec_uk_pierogi_z_serem (0.50) |
| 72.3 | common | Makaron z krewetkami | Паста з креветками | main | italian | rec_it_makaron_ze_szpinakiem (0.50) |
| 72 | common | Ciasto cytrynowe | Лимонний пиріг | baking | home_classic |  |
| 71.8 | common | Tort biszkoptowy z kremem | Бісквітний торт з кремом | baking | polish |  |
| 71.7 | common | Ratatouille | Рататуй | main | mediterranean |  |
| 71.5 | common | Ketchup domowy | Домашній кетчуп | sauce | home_classic |  |
| 71.4 | common | Focaccia | Фокача | baking | italian |  |
| 71.4 | common | Sałatka z rukolą i parmezanem | Салат з руколою та пармезаном | salad | italian |  |
| 71 | common | Zupa owocowa | Фруктовий холодний суп | soup | polish | rec_hc_chicken_noodle_soup (0.40) |
| 70.9 | common | Kurczak w sosie słodko-kwaśnym | Курка в кисло-солодкому соусі | main | asian |  |
| 70.9 | common | Plov z kurczakiem | Плов з куркою | main | ukrainian | rec_pl_ryz_z_kurczakiem_i_warzywami (0.50) |
| 70.8 | common | Bezy | Безе | baking | polish |  |
| 70.8 | common | Ciasto Zebra | Пиріг «Зебра» | baking | ukrainian |  |
| 70.8 | common | Warzywa z grilla | Овочі на грилі | side | home_classic |  |
| 70.7 | common | Ciasto marchewkowe | Морквяний пиріг | baking | home_classic |  |
| 70.7 | common | Jagodzianki | Булочки з чорницями | baking | polish |  |
| 70.6 | common | Keks | Кекс з родзинками і цукатами | baking | polish |  |
| 70.4 | common | Żeberka pieczone | Свинячі реберця запечені | main | polish |  |
| 70.2 | common | Kapusta marynowana na szybko | Маринована капуста швидкого приготування | sauce | ukrainian |  |
| 70.2 | common | Rolada biszkoptowa | Бісквітний рулет | baking | home_classic |  |
| 70.2 | common | Sałatka z cukinii | Салат з кабачків | salad | home_classic |  |
| 70.1 | common | Pierś z kurczaka z patelni | Куряче філе на пательні | main | home_classic | rec_hc_piers_z_indyka (0.50) |
| 69.8 | common | Polędwiczki wieprzowe w sosie śmietanowym | Свиняча вирізка у вершковому соусі | main | polish |  |
| 69.6 | common | Krem ze szparagów | Крем-суп зі спаржі | soup | polish | rec_hc_krem_z_marchewki (0.50) |

Where the list can fill the gaps (recipes now = effective recipes per course, derived from categoryId where there is no courseId; deficit = wave 1 target minus recipes now; uncovered = core/common dishes of the list that no recipe covers yet):

| courseId | Recipes now | Wave 1 target | Deficit | Uncovered core | Uncovered common |
|---|---|---|---|---|---|
| breakfast | 32 | 35 | 3 | 0 | 0 |
| sandwich | 25 | 25 | 0 | 0 | 0 |
| soup | 35 | 35 | 0 | 0 | 11 |
| main | 105 | 105 | 0 | 0 | 37 |
| side | 20 | 20 | 0 | 0 | 4 |
| salad | 25 | 25 | 0 | 0 | 4 |
| snack | 14 | 15 | 1 | 0 | 0 |
| dessert | 14 | 15 | 1 | 0 | 2 |
| baking | 15 | 15 | 0 | 0 | 22 |
| drink | 8 | 8 | 0 | 0 | 2 |
| sauce | 6 | 2 | 0 | 0 | 14 |
| **total** | 299 | 300 | 5 | 0 | 96 |

## 2. courseId x cuisineId

| courseId | ukrainian | polish | italian | asian | mexican | mediterranean | georgian | home_classic | Total | of which derived | Wave 1 | vs wave 1 | Wave 2 | vs wave 2 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| **breakfast** (!) | 5 | 10 | 1 | 2 | 2 | 1 | 3 | 8 | 32 | . | 35 | -3 | 50 | -18 |
| sandwich | 2 | 8 | 1 | 1 | 3 | 1 | 1 | 8 | 25 | . | 25 | 0 | 45 | -20 |
| soup | 8 | 14 | 2 | 2 | 2 | 3 | 2 | 2 | 35 | . | 35 | 0 | 55 | -20 |
| main | 25 | 30 | 13 | 7 | 7 | 7 | 6 | 10 | 105 | . | 105 | 0 | 160 | -55 |
| side | 2 | 14 | . | . | . | 1 | . | 3 | 20 | . | 20 | 0 | 35 | -15 |
| salad | 4 | 5 | 2 | 2 | 1 | 2 | 1 | 8 | 25 | . | 25 | 0 | 40 | -15 |
| **snack** (!) | 1 | 7 | . | 2 | . | 1 | 1 | 2 | 14 | . | 15 | -1 | 30 | -16 |
| **dessert** (!) | . | 8 | 2 | . | . | . | . | 4 | 14 | . | 15 | -1 | 30 | -16 |
| baking | 3 | 10 | . | . | . | . | . | 2 | 15 | . | 15 | 0 | 40 | -25 |
| drink | 2 | 3 | . | . | . | . | . | 3 | 8 | . | 8 | 0 | 15 | -7 |
| sauce | . | 5 | 1 | . | . | . | . | . | 6 | . | 2 | +4 | 10 | -4 |
| **total** | 52 | 114 | 22 | 16 | 15 | 16 | 14 | 50 | 299 | . | 300 | -1 | 510 | -211 |

Biggest shortfalls against wave 1 (marked (!) above are the top 3):
- breakfast: 32 / 35 (missing 3); wave 2 needs 18 more
- snack: 14 / 15 (missing 1); wave 2 needs 16 more
- dessert: 14 / 15 (missing 1); wave 2 needs 16 more

Cuisine shares (orientation, not a quota: polish ~40%, ukrainian ~25%, all other cuisines together ~35%):

| cuisineId | Recipes | Share |
|---|---|---|
| ukrainian | 52 | 17% |
| polish | 114 | 38% |
| italian | 22 | 7% |
| asian | 16 | 5% |
| mexican | 15 | 5% |
| mediterranean | 16 | 5% |
| georgian | 14 | 5% |
| home_classic | 50 | 17% |

## 3. Meal times, time, difficulty, simplicity

courseId x mealTimes (a recipe counts once per meal time it lists):

| courseId | breakfast | second_breakfast | lunch | dinner | snack | (none) |
|---|---|---|---|---|---|---|
| breakfast | 32 | 3 | 2 | 12 | 9 | . |
| sandwich | 16 | 11 | 7 | 19 | 4 | . |
| soup | . | . | 35 | 12 | . | . |
| main | 1 | 9 | 105 | 96 | . | . |
| side | . | . | 20 | 20 | 2 | . |
| salad | 1 | 3 | 25 | 24 | 1 | . |
| snack | 2 | 2 | 1 | 9 | 9 | . |
| dessert | . | 2 | 2 | 3 | 14 | . |
| baking | 4 | 4 | 1 | 1 | 14 | . |
| drink | 2 | . | 6 | . | 8 | . |
| sauce | . | . | 6 | 4 | . | . |

Total time (timeMinutes):

| Bucket | Recipes | Share |
|---|---|---|
| <= 15 min | 55 | 18% |
| 16-30 min | 75 | 25% |
| 31-45 min | 54 | 18% |
| > 45 min | 115 | 38% |
| unknown | 0 |  |

Difficulty:

| difficulty | Recipes | Share |
|---|---|---|
| 1 | 187 | 63% |
| 2 | 111 | 37% |
| 3 | 1 | 0% |
| unset | 0 |  |

Goals (plan A4):

| Goal | Now | Target | Status |
|---|---|---|---|
| Recipes <= 20 min | 75 (25%) | >= 35% | short by 30 |
| Recipes with 1-3 steps | 33 (11%) | >= 20% | short by 27 |

## 4. Pantry readiness (READY/ALMOST per meal)

Not computed here: this section is produced by a Kotlin unit test (it runs `KitchenEngine.evaluateRecipe` against the reference pantries) in a later step.

## 5. Data quality

| Check | Recipes affected | Share |
|---|---|---|
| Fewer than 2 or more than 15 steps | 0 | 0% |
| PL and UK step counts differ | 0 | 0% |
| Step text mentions a duration but no structured timer | 1 | 0% |
| Waiting step (bake, simmer, rest, cool, soak, marinate…) without a timer | 0 | 0% |
| Ingredient not mentioned in any step | 0 | 0% |
| imageUrl / photo file missing | 187 | 63% |
| Photo credit missing | 0 | 0% |

Recipes without structured steps (no `steps`): 0 of 299.

Polish step texts that state a duration in numbers or words: 10 of 1758. Structured steps keep their time in `timer`, not in the text, so a low number here is expected.

Structured steps with a timer: 773 of 1758.

### Step text mentions a duration but no structured timer (1)

- rec_uk_uzvar: 1 of 8 structured step(s) mention a duration without a timer

### imageUrl / photo file missing (187)

- rec_as_marchewka_po_koreansku: no imageUrl / photo
- rec_as_sajgonki: no imageUrl / photo
- rec_hc_brownie: no imageUrl / photo
- rec_hc_burger_domowy: no imageUrl / photo
- rec_hc_chipsy_ziemniaczane: no imageUrl / photo
- rec_hc_deser_truskawkowy: no imageUrl / photo
- rec_hc_frytki: no imageUrl / photo
- rec_hc_herbata_z_imbirem: no imageUrl / photo
- rec_hc_hot_dog: no imageUrl / photo
- rec_hc_jajka_w_koszulce: no imageUrl / photo
- rec_hc_jogurt_z_granola: no imageUrl / photo
- rec_hc_kanapka_z_kurczakiem: no imageUrl / photo
- rec_hc_krem_z_marchewki: no imageUrl / photo
- rec_hc_kurczak_pieczony_w_calosci: no imageUrl / photo
- rec_hc_lemoniada: no imageUrl / photo
- rec_hc_lody_domowe: no imageUrl / photo
- rec_hc_muffinki: no imageUrl / photo
- rec_hc_mus_czekoladowy: no imageUrl / photo
- rec_hc_nuggetsy_domowe: no imageUrl / photo
- rec_hc_omlet_z_serem_i_szynka: no imageUrl / photo
- rec_hc_parowki_w_ciescie: no imageUrl / photo
- rec_hc_piers_z_indyka: no imageUrl / photo
- rec_hc_piers_z_kurczaka_pieczona: no imageUrl / photo
- rec_hc_placuszki_bananowe: no imageUrl / photo
- rec_hc_quiche: no imageUrl / photo
- rec_hc_ryz_gotowany: no imageUrl / photo
- rec_hc_salata_zielona: no imageUrl / photo
- rec_hc_salatka_cezar: no imageUrl / photo
- rec_hc_salatka_makaronowa: no imageUrl / photo
- rec_hc_salatka_owocowa: no imageUrl / photo
- rec_hc_salatka_z_awokado: no imageUrl / photo
- rec_hc_salatka_z_kapusty_pekinskiej: no imageUrl / photo
- rec_hc_salatka_z_kurczakiem: no imageUrl / photo
- rec_hc_salatka_z_tunczykiem: no imageUrl / photo
- rec_hc_tosty_z_serem: no imageUrl / photo
- rec_hc_udka_z_kurczaka_pieczone: no imageUrl / photo
- rec_hc_wrap_z_kurczakiem: no imageUrl / photo
- rec_hc_ziemniaki_po_wiejsku: no imageUrl / photo
- rec_it_makaron_z_brokulami: no imageUrl / photo
- rec_it_makaron_z_cukinia: no imageUrl / photo
- ... and 147 more

## 6. Ingredient catalog gaps

Canonical ids extracted from ExtendedCatalog.kt (9), ExtendedCatalogFood.kt (241), ExtendedCatalogHome.kt (154), SeedCatalog.kt (98): 502 unique.

Every recipe ingredientId exists in the Kotlin catalog.

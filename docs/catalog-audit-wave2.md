# Catalog audit

Generated at: 2026-12-22T03:56:54.044Z

| Metric | Count |
|---|---|
| Built-in recipes (content/catalog) | 534 |
| Pack recipes (content/recipes.json) | 0 |
|   of which override a built-in id | 0 |
|   of which are new additions | 0 |
| Pack removedRecipeIds | 0 |
| Pack photoOverrides | 0 |
| Effective recipes (built-in - removed + pack) | 534 |
| Recipes with schema 2 / structured steps | 534 |

## 1. Coverage of the research list

Research list: 774 dishes. A dish is covered when its recipe_id names an effective recipe, or else by name: after lowercasing and stripping diacritics, equality, containment of all word stems (first 5 letters) or Jaccard overlap >= 0.6.

| Tier | Dishes | Covered | Missing | Coverage |
|---|---|---|---|---|
| core | 150 | 150 | 0 | 100% |
| common | 250 | 225 | 25 | 90% |
| niche | 374 | 250 | 124 | 67% |

Missing core/common dishes, by score (25 of 25 shown):

| Score | Tier | PL | UK | courseId | cuisineId | Closest recipe (not counted) |
|---|---|---|---|---|---|---|
| 76.2 | common | Roladki z kurczaka | Курячі рулетики | main | polish | rec_hc_piers_z_kurczaka_z_patelni (0.50) |
| 75.4 | common | Sos serowy | Сирний соус | sauce | home_classic | rec_mx_nachos_z_sosem (0.50) |
| 73.4 | common | Cannelloni z mięsem | Канелоні з фаршем | main | italian |  |
| 73.3 | common | Zupa cebulowa | Цибулевий суп | soup | home_classic |  |
| 72.9 | common | Masło orzechowe domowe | Домашня арахісова паста | sauce | home_classic |  |
| 72.7 | common | Ciasto z truskawkami | Полуничний пиріг | baking | polish | rec_pl_ciasto_ucierane_z_owocami (0.50) |
| 72 | common | Ciasto cytrynowe | Лимонний пиріг | baking | home_classic |  |
| 71.8 | common | Tort biszkoptowy z kremem | Бісквітний торт з кремом | baking | polish |  |
| 71.5 | common | Ketchup domowy | Домашній кетчуп | sauce | home_classic |  |
| 70.8 | common | Bezy | Безе | baking | polish |  |
| 70.6 | common | Keks | Кекс з родзинками і цукатами | baking | polish |  |
| 70.4 | common | Żeberka pieczone | Свинячі реберця запечені | main | polish | rec_hc_kurczak_w_miodzie_i_musztardzie (0.40) |
| 70.2 | common | Rolada biszkoptowa | Бісквітний рулет | baking | home_classic |  |
| 69.5 | common | Powidła śliwkowe | Сливове повидло | sauce | polish |  |
| 69.4 | common | Grzybki marynowane | Мариновані гриби | sauce | polish |  |
| 69.3 | common | Pieczeń rzymska | М'ясний рулет з фаршу | main | polish |  |
| 68 | common | Zupa miso | Місо-суп | soup | asian |  |
| 67.7 | common | Strudel jabłkowy | Яблучний штрудель | baking | home_classic |  |
| 67.3 | common | Chleb na zakwasie | Хліб на заквасці | baking | polish |  |
| 66.9 | common | Tom yum | Том ям | soup | asian |  |
| 66.8 | common | Kiełbasa z ziemniakami z piekarnika | Ковбаса з картоплею в духовці | main | polish | rec_uk_kurczak_z_ziemniakami_z_piekarnika (0.50) |
| 66.6 | common | Cukinia faszerowana | Фаршировані кабачки | main | polish |  |
| 66.6 | common | Ryba po grecku | Риба під маринадом | main | polish |  |
| 65.9 | common | Tarta z owocami | Тарт з фруктами | baking | home_classic |  |
| 65.8 | common | Wołowina po burgundzku | Яловичина по-бургундськи | main | home_classic |  |

Where the list can fill the gaps (recipes now = effective recipes per course, derived from categoryId where there is no courseId; deficit = wave 1 target minus recipes now; uncovered = core/common dishes of the list that no recipe covers yet):

| courseId | Recipes now | Wave 1 target | Deficit | Uncovered core | Uncovered common |
|---|---|---|---|---|---|
| breakfast | 55 | 35 | 0 | 0 | 0 |
| sandwich | 49 | 25 | 0 | 0 | 0 |
| soup | 54 | 35 | 0 | 0 | 3 |
| main | 149 | 105 | 0 | 0 | 8 |
| side | 40 | 20 | 0 | 0 | 0 |
| salad | 44 | 25 | 0 | 0 | 0 |
| snack | 30 | 15 | 0 | 0 | 0 |
| dessert | 36 | 15 | 0 | 0 | 0 |
| baking | 35 | 15 | 0 | 0 | 9 |
| drink | 23 | 8 | 0 | 0 | 0 |
| sauce | 19 | 2 | 0 | 0 | 5 |
| **total** | 534 | 300 | 0 | 0 | 25 |

## 2. courseId x cuisineId

| courseId | ukrainian | polish | italian | asian | mexican | mediterranean | georgian | home_classic | Total | of which derived | Wave 1 | vs wave 1 | Wave 2 | vs wave 2 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| breakfast | 13 | 18 | 1 | 2 | 2 | 2 | 3 | 14 | 55 | . | 35 | +20 | 50 | +5 |
| sandwich | 9 | 13 | 3 | 1 | 3 | 2 | 1 | 17 | 49 | . | 25 | +24 | 45 | +4 |
| soup | 15 | 23 | 2 | 2 | 2 | 3 | 2 | 5 | 54 | . | 35 | +19 | 55 | -1 |
| main | 42 | 39 | 20 | 10 | 7 | 9 | 6 | 16 | 149 | . | 105 | +44 | 160 | -11 |
| side | 6 | 20 | . | . | . | 2 | . | 12 | 40 | . | 20 | +20 | 35 | +5 |
| salad | 11 | 8 | 3 | 2 | 1 | 6 | 1 | 12 | 44 | . | 25 | +19 | 40 | +4 |
| snack | 8 | 10 | . | 2 | 1 | 4 | 1 | 4 | 30 | . | 15 | +15 | 30 | 0 |
| dessert | 7 | 14 | 2 | . | . | . | . | 13 | 36 | . | 15 | +21 | 30 | +6 |
| baking | 12 | 15 | 1 | . | . | . | . | 7 | 35 | . | 15 | +20 | 40 | -5 |
| drink | 5 | 8 | . | . | . | . | . | 10 | 23 | . | 8 | +15 | 15 | +8 |
| sauce | 4 | 9 | 1 | . | 1 | . | . | 4 | 19 | . | 2 | +17 | 10 | +9 |
| **total** | 132 | 177 | 33 | 19 | 17 | 28 | 14 | 114 | 534 | . | 300 | +234 | 510 | +24 |

All courses meet their wave 1 targets.

Cuisine shares (orientation, not a quota: polish ~40%, ukrainian ~25%, all other cuisines together ~35%):

| cuisineId | Recipes | Share |
|---|---|---|
| ukrainian | 132 | 25% |
| polish | 177 | 33% |
| italian | 33 | 6% |
| asian | 19 | 4% |
| mexican | 17 | 3% |
| mediterranean | 28 | 5% |
| georgian | 14 | 3% |
| home_classic | 114 | 21% |

## 3. Meal times, time, difficulty, simplicity

courseId x mealTimes (a recipe counts once per meal time it lists):

| courseId | breakfast | second_breakfast | lunch | dinner | snack | (none) |
|---|---|---|---|---|---|---|
| breakfast | 55 | 6 | 2 | 18 | 16 | . |
| sandwich | 30 | 15 | 9 | 38 | 15 | . |
| soup | 1 | . | 53 | 15 | 1 | . |
| main | 1 | 13 | 147 | 132 | . | . |
| side | . | . | 40 | 37 | 3 | . |
| salad | 1 | 4 | 44 | 43 | 3 | . |
| snack | 3 | 2 | 2 | 24 | 25 | . |
| dessert | 4 | 4 | 2 | 5 | 34 | . |
| baking | 9 | 5 | 5 | 4 | 31 | . |
| drink | 5 | . | 12 | 1 | 21 | . |
| sauce | 3 | . | 15 | 16 | 3 | . |

Total time (timeMinutes):

| Bucket | Recipes | Share |
|---|---|---|
| <= 15 min | 134 | 25% |
| 16-30 min | 135 | 25% |
| 31-45 min | 77 | 14% |
| > 45 min | 188 | 35% |
| unknown | 0 |  |

Difficulty:

| difficulty | Recipes | Share |
|---|---|---|
| 1 | 373 | 70% |
| 2 | 158 | 30% |
| 3 | 3 | 1% |
| unset | 0 |  |

Goals (plan A4):

| Goal | Now | Target | Status |
|---|---|---|---|
| Recipes <= 20 min | 194 (36%) | >= 35% | met |
| Recipes with 1-3 steps | 148 (28%) | >= 20% | met |

## 4. Pantry readiness (READY/ALMOST per meal)

Not computed here: this section is produced by a Kotlin unit test (it runs `KitchenEngine.evaluateRecipe` against the reference pantries) in a later step.

## 5. Data quality

| Check | Recipes affected | Share |
|---|---|---|
| Fewer than 2 or more than 15 steps | 0 | 0% |
| PL and UK step counts differ | 0 | 0% |
| Step text mentions a duration but no structured timer | 2 | 0% |
| Waiting step (bake, simmer, rest, cool, soak, marinate…) without a timer | 0 | 0% |
| Ingredient not mentioned in any step | 0 | 0% |
| imageUrl / photo file missing | 422 | 79% |
| Photo credit missing | 0 | 0% |

Recipes without structured steps (no `steps`): 0 of 534.

Polish step texts that state a duration in numbers or words: 17 of 2751. Structured steps keep their time in `timer`, not in the text, so a low number here is expected.

Structured steps with a timer: 1228 of 2751.

### Step text mentions a duration but no structured timer (2)

- rec_uk_svynyna_z_kartopleiu_v_dukhovtsi: 1 of 5 structured step(s) mention a duration without a timer
- rec_uk_uzvar: 1 of 8 structured step(s) mention a duration without a timer

### imageUrl / photo file missing (422)

- rec_as_curry_z_ciecierzycy: no imageUrl / photo
- rec_as_kurczak_po_chinsku: no imageUrl / photo
- rec_as_kurczak_slodko_kwasny: no imageUrl / photo
- rec_as_marchewka_po_koreansku: no imageUrl / photo
- rec_as_sajgonki: no imageUrl / photo
- rec_hc_bagietka_czosnkowa: no imageUrl / photo
- rec_hc_bajgiel_z_lososiem: no imageUrl / photo
- rec_hc_banana_bread: no imageUrl / photo
- rec_hc_bataty_pieczone: no imageUrl / photo
- rec_hc_befstroganov: no imageUrl / photo
- rec_hc_beszamel: no imageUrl / photo
- rec_hc_brokuly_z_czosnkiem: no imageUrl / photo
- rec_hc_brownie: no imageUrl / photo
- rec_hc_burger_domowy: no imageUrl / photo
- rec_hc_camembert_pieczony: no imageUrl / photo
- rec_hc_chipsy_ziemniaczane: no imageUrl / photo
- rec_hc_ciasto_marchewkowe: no imageUrl / photo
- rec_hc_coleslaw: no imageUrl / photo
- rec_hc_croque_monsieur: no imageUrl / photo
- rec_hc_crumble_jablkowe: no imageUrl / photo
- rec_hc_cynamonki: no imageUrl / photo
- rec_hc_deser_truskawkowy: no imageUrl / photo
- rec_hc_deser_z_mascarpone_i_owocami: no imageUrl / photo
- rec_hc_dynia_pieczona: no imageUrl / photo
- rec_hc_frytki: no imageUrl / photo
- rec_hc_gofry: no imageUrl / photo
- rec_hc_goraca_czekolada: no imageUrl / photo
- rec_hc_granola: no imageUrl / photo
- rec_hc_grillowane_owoce: no imageUrl / photo
- rec_hc_herbata_z_imbirem: no imageUrl / photo
- rec_hc_hot_dog: no imageUrl / photo
- rec_hc_indyk_w_sosie: no imageUrl / photo
- rec_hc_jajka_w_koszulce: no imageUrl / photo
- rec_hc_jajka_zapiekane_w_kokilkach: no imageUrl / photo
- rec_hc_jajko_w_chlebie: no imageUrl / photo
- rec_hc_jogurt_z_granola: no imageUrl / photo
- rec_hc_kanapka_klubowa: no imageUrl / photo
- rec_hc_kanapka_z_kurczakiem: no imageUrl / photo
- rec_hc_kanapka_z_lososiem: no imageUrl / photo
- rec_hc_kanapka_z_maslem_orzechowym: no imageUrl / photo
- ... and 382 more

## 6. Ingredient catalog gaps

Canonical ids extracted from ExtendedCatalog.kt (9), ExtendedCatalogFood.kt (254), ExtendedCatalogHome.kt (154), SeedCatalog.kt (98): 515 unique.

Every recipe ingredientId exists in the Kotlin catalog.

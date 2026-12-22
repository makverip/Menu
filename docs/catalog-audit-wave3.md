# Catalog audit

Generated at: 2026-12-22T05:34:09.047Z

| Metric | Count |
|---|---|
| Built-in recipes (content/catalog) | 635 |
| Pack recipes (content/recipes.json) | 0 |
|   of which override a built-in id | 0 |
|   of which are new additions | 0 |
| Pack removedRecipeIds | 0 |
| Pack photoOverrides | 0 |
| Effective recipes (built-in - removed + pack) | 635 |
| Recipes with schema 2 / structured steps | 635 |

## 1. Coverage of the research list

Research list: 774 dishes. A dish is covered when its recipe_id names an effective recipe, or else by name: after lowercasing and stripping diacritics, equality, containment of all word stems (first 5 letters) or Jaccard overlap >= 0.6.

| Tier | Dishes | Covered | Missing | Coverage |
|---|---|---|---|---|
| core | 150 | 150 | 0 | 100% |
| common | 250 | 250 | 0 | 100% |
| niche | 374 | 326 | 48 | 87% |

No core/common dish is missing.

Where the list can fill the gaps (recipes now = effective recipes per course, derived from categoryId where there is no courseId; deficit = wave 1 target minus recipes now; uncovered = core/common dishes of the list that no recipe covers yet):

| courseId | Recipes now | Wave 1 target | Deficit | Uncovered core | Uncovered common |
|---|---|---|---|---|---|
| breakfast | 60 | 35 | 0 | 0 | 0 |
| sandwich | 51 | 25 | 0 | 0 | 0 |
| soup | 65 | 35 | 0 | 0 | 0 |
| main | 187 | 105 | 0 | 0 | 0 |
| side | 42 | 20 | 0 | 0 | 0 |
| salad | 52 | 25 | 0 | 0 | 0 |
| snack | 32 | 15 | 0 | 0 | 0 |
| dessert | 36 | 15 | 0 | 0 | 0 |
| baking | 59 | 15 | 0 | 0 | 0 |
| drink | 25 | 8 | 0 | 0 | 0 |
| sauce | 26 | 2 | 0 | 0 | 0 |
| **total** | 635 | 300 | 0 | 0 | 0 |

## 2. courseId x cuisineId

| courseId | ukrainian | polish | italian | asian | mexican | mediterranean | georgian | home_classic | Total | of which derived | Wave 1 | vs wave 1 | Wave 2 | vs wave 2 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| breakfast | 14 | 19 | 1 | 2 | 2 | 2 | 3 | 17 | 60 | . | 35 | +25 | 50 | +10 |
| sandwich | 10 | 13 | 3 | 1 | 3 | 2 | 1 | 18 | 51 | . | 25 | +26 | 45 | +6 |
| soup | 15 | 28 | 2 | 6 | 2 | 3 | 2 | 7 | 65 | . | 35 | +30 | 55 | +10 |
| main | 42 | 63 | 24 | 14 | 7 | 12 | 6 | 19 | 187 | . | 105 | +82 | 160 | +27 |
| side | 6 | 20 | . | . | . | 2 | . | 14 | 42 | . | 20 | +22 | 35 | +7 |
| salad | 13 | 9 | 4 | 2 | 1 | 7 | 1 | 15 | 52 | . | 25 | +27 | 40 | +12 |
| snack | 8 | 10 | . | 2 | 1 | 4 | 1 | 6 | 32 | . | 15 | +17 | 30 | +2 |
| dessert | 7 | 14 | 2 | . | . | . | . | 13 | 36 | . | 15 | +21 | 30 | +6 |
| baking | 12 | 32 | 1 | . | . | . | . | 14 | 59 | . | 15 | +44 | 40 | +19 |
| drink | 5 | 10 | . | . | . | . | . | 10 | 25 | . | 8 | +17 | 15 | +10 |
| sauce | 4 | 12 | 1 | . | 1 | . | . | 8 | 26 | . | 2 | +24 | 10 | +16 |
| **total** | 136 | 230 | 38 | 27 | 17 | 32 | 14 | 141 | 635 | . | 300 | +335 | 510 | +125 |

All courses meet their wave 1 targets.

Cuisine shares (orientation, not a quota: polish ~40%, ukrainian ~25%, all other cuisines together ~35%):

| cuisineId | Recipes | Share |
|---|---|---|
| ukrainian | 136 | 21% |
| polish | 230 | 36% |
| italian | 38 | 6% |
| asian | 27 | 4% |
| mexican | 17 | 3% |
| mediterranean | 32 | 5% |
| georgian | 14 | 2% |
| home_classic | 141 | 22% |

## 3. Meal times, time, difficulty, simplicity

courseId x mealTimes (a recipe counts once per meal time it lists):

| courseId | breakfast | second_breakfast | lunch | dinner | snack | (none) |
|---|---|---|---|---|---|---|
| breakfast | 60 | 6 | 2 | 18 | 17 | . |
| sandwich | 30 | 15 | 10 | 40 | 16 | . |
| soup | 1 | . | 64 | 20 | 1 | . |
| main | 1 | 15 | 183 | 155 | . | . |
| side | . | . | 42 | 39 | 3 | . |
| salad | 1 | 6 | 52 | 51 | 3 | . |
| snack | 3 | 2 | 2 | 24 | 27 | . |
| dessert | 4 | 4 | 2 | 5 | 34 | . |
| baking | 13 | 5 | 5 | 5 | 53 | . |
| drink | 5 | . | 14 | 1 | 23 | . |
| sauce | 5 | . | 19 | 21 | 5 | . |

Total time (timeMinutes):

| Bucket | Recipes | Share |
|---|---|---|
| <= 15 min | 141 | 22% |
| 16-30 min | 159 | 25% |
| 31-45 min | 79 | 12% |
| > 45 min | 256 | 40% |
| unknown | 0 |  |

Difficulty:

| difficulty | Recipes | Share |
|---|---|---|
| 1 | 421 | 66% |
| 2 | 199 | 31% |
| 3 | 15 | 2% |
| unset | 0 |  |

Goals (plan A4):

| Goal | Now | Target | Status |
|---|---|---|---|
| Recipes <= 20 min | 224 (35%) | >= 35% | met |
| Recipes with 1-3 steps | 182 (29%) | >= 20% | met |

## 4. Pantry readiness (READY/ALMOST per meal)

Not computed here: this section is produced by a Kotlin unit test (it runs `KitchenEngine.evaluateRecipe` against the reference pantries) in a later step.

## 5. Data quality

| Check | Recipes affected | Share |
|---|---|---|
| Fewer than 2 or more than 15 steps | 0 | 0% |
| PL and UK step counts differ | 0 | 0% |
| Step text mentions a duration but no structured timer | 3 | 0% |
| Waiting step (bake, simmer, rest, cool, soak, marinate…) without a timer | 0 | 0% |
| Ingredient not mentioned in any step | 0 | 0% |
| imageUrl / photo file missing | 523 | 82% |
| Photo credit missing | 0 | 0% |

Recipes without structured steps (no `steps`): 0 of 635.

Polish step texts that state a duration in numbers or words: 28 of 3212. Structured steps keep their time in `timer`, not in the text, so a low number here is expected.

Structured steps with a timer: 1496 of 3212.

### Step text mentions a duration but no structured timer (3)

- rec_pl_tort_biszkoptowy: 1 of 7 structured step(s) mention a duration without a timer
- rec_uk_svynyna_z_kartopleiu_v_dukhovtsi: 1 of 5 structured step(s) mention a duration without a timer
- rec_uk_uzvar: 1 of 8 structured step(s) mention a duration without a timer

### imageUrl / photo file missing (523)

- rec_as_curry_z_ciecierzycy: no imageUrl / photo
- rec_as_dal_z_soczewicy: no imageUrl / photo
- rec_as_kurczak_kung_pao: no imageUrl / photo
- rec_as_kurczak_po_chinsku: no imageUrl / photo
- rec_as_kurczak_slodko_kwasny: no imageUrl / photo
- rec_as_lagman: no imageUrl / photo
- rec_as_marchewka_po_koreansku: no imageUrl / photo
- rec_as_pad_thai: no imageUrl / photo
- rec_as_pho: no imageUrl / photo
- rec_as_sajgonki: no imageUrl / photo
- rec_as_sushi_domowe: no imageUrl / photo
- rec_as_tom_yum: no imageUrl / photo
- rec_as_zupa_miso: no imageUrl / photo
- rec_hc_bagietka_czosnkowa: no imageUrl / photo
- rec_hc_bajgiel_z_lososiem: no imageUrl / photo
- rec_hc_banana_bread: no imageUrl / photo
- rec_hc_bataty_pieczone: no imageUrl / photo
- rec_hc_befstroganov: no imageUrl / photo
- rec_hc_beszamel: no imageUrl / photo
- rec_hc_brokuly_z_czosnkiem: no imageUrl / photo
- rec_hc_brownie: no imageUrl / photo
- rec_hc_burger_domowy: no imageUrl / photo
- rec_hc_burger_z_kurczakiem: no imageUrl / photo
- rec_hc_camembert_pieczony: no imageUrl / photo
- rec_hc_chipsy_z_jarmuzu: no imageUrl / photo
- rec_hc_chipsy_ziemniaczane: no imageUrl / photo
- rec_hc_ciasto_cytrynowe: no imageUrl / photo
- rec_hc_ciasto_marchewkowe: no imageUrl / photo
- rec_hc_coleslaw: no imageUrl / photo
- rec_hc_cordon_bleu: no imageUrl / photo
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
- ... and 483 more

## 6. Ingredient catalog gaps

Canonical ids extracted from ExtendedCatalog.kt (9), ExtendedCatalogFood.kt (261), ExtendedCatalogHome.kt (154), SeedCatalog.kt (98): 522 unique.

Every recipe ingredientId exists in the Kotlin catalog.

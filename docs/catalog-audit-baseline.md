# Catalog audit

Generated at: 2026-12-18T05:39:54.582Z

| Metric | Count |
|---|---|
| Built-in recipes (content/catalog) | 112 |
| Pack recipes (content/recipes.json) | 0 |
|   of which override a built-in id | 0 |
|   of which are new additions | 0 |
| Pack removedRecipeIds | 0 |
| Pack photoOverrides | 0 |
| Effective recipes (built-in - removed + pack) | 112 |
| Recipes with schema 2 / structured steps | 0 |

## 1. Coverage of the research list

Skipped: research list not found (content\research\dish-list.csv). It is produced by the research stage.

## 2. courseId x cuisineId

112 of 112 recipes have no courseId; it is derived from categoryId (breakfast->breakfast, soup->soup, lunch->main, snack->snack). Counts marked "derived" are approximate: sandwich, side, salad, dessert, baking, drink and sauce cannot be derived.

| courseId | ukrainian | polish | italian | asian | mexican | mediterranean | georgian | home_classic | Total | of which derived | Wave 1 | vs wave 1 | Wave 2 | vs wave 2 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| breakfast | 2 | 3 | 2 | 3 | 3 | 3 | 3 | 7 | 26 | 26 | 35 | -9 | 50 | -24 |
| **sandwich** (!) | . | . | . | . | . | . | . | . | 0 | . | 25 | -25 | 45 | -45 |
| soup | 2 | 3 | 2 | 2 | 2 | 2 | 2 | 1 | 16 | 16 | 35 | -19 | 55 | -39 |
| **main** (!) | 8 | 6 | 8 | 7 | 7 | 6 | 7 | 4 | 53 | 53 | 105 | -52 | 160 | -107 |
| side | . | . | . | . | . | . | . | . | 0 | . | 20 | -20 | 35 | -35 |
| **salad** (!) | . | . | . | . | . | . | . | . | 0 | . | 25 | -25 | 40 | -40 |
| snack | 2 | 2 | 2 | 2 | 2 | 3 | 2 | 2 | 17 | 17 | 15 | +2 | 30 | -13 |
| dessert | . | . | . | . | . | . | . | . | 0 | . | 15 | -15 | 30 | -30 |
| baking | . | . | . | . | . | . | . | . | 0 | . | 15 | -15 | 40 | -40 |
| drink | . | . | . | . | . | . | . | . | 0 | . | 8 | -8 | 15 | -15 |
| sauce | . | . | . | . | . | . | . | . | 0 | . | 2 | -2 | 10 | -10 |
| **total** | 14 | 14 | 14 | 14 | 14 | 14 | 14 | 14 | 112 | 112 | 300 | -188 | 510 | -398 |

Biggest shortfalls against wave 1 (marked (!) above are the top 3):
- main: 53 / 105 (missing 52); wave 2 needs 107 more
- sandwich: 0 / 25 (missing 25); wave 2 needs 45 more
- salad: 0 / 25 (missing 25); wave 2 needs 40 more
- side: 0 / 20 (missing 20); wave 2 needs 35 more
- soup: 16 / 35 (missing 19); wave 2 needs 39 more
- dessert: 0 / 15 (missing 15); wave 2 needs 30 more
- baking: 0 / 15 (missing 15); wave 2 needs 40 more
- breakfast: 26 / 35 (missing 9); wave 2 needs 24 more
- drink: 0 / 8 (missing 8); wave 2 needs 15 more
- sauce: 0 / 2 (missing 2); wave 2 needs 10 more

Cuisine shares (orientation, not a quota: polish ~40%, ukrainian ~25%, all other cuisines together ~35%):

| cuisineId | Recipes | Share |
|---|---|---|
| ukrainian | 14 | 13% |
| polish | 14 | 13% |
| italian | 14 | 13% |
| asian | 14 | 13% |
| mexican | 14 | 13% |
| mediterranean | 14 | 13% |
| georgian | 14 | 13% |
| home_classic | 14 | 13% |

## 3. Meal times, time, difficulty, simplicity

courseId x mealTimes: no mealTimes yet (no recipe has the field).

Total time (timeMinutes):

| Bucket | Recipes | Share |
|---|---|---|
| <= 15 min | 31 | 28% |
| 16-30 min | 49 | 44% |
| 31-45 min | 23 | 21% |
| > 45 min | 9 | 8% |
| unknown | 0 |  |

Difficulty:

| difficulty | Recipes | Share |
|---|---|---|
| 1 | 0 | 0% |
| 2 | 0 | 0% |
| 3 | 0 | 0% |
| unset | 112 |  |

Goals (plan A4):

| Goal | Now | Target | Status |
|---|---|---|---|
| Recipes <= 20 min | 46 (41%) | >= 35% | met |
| Recipes with 1-3 steps | 36 (32%) | >= 20% | met |

## 4. Pantry readiness (READY/ALMOST per meal)

Not computed here: this section is produced by a Kotlin unit test (it runs `KitchenEngine.evaluateRecipe` against the reference pantries) in a later step.

## 5. Data quality

| Check | Recipes affected | Share |
|---|---|---|
| Fewer than 2 or more than 15 steps | 0 | 0% |
| PL and UK step counts differ | 0 | 0% |
| Step text mentions a duration but no structured timer | 93 | 83% |
| Ingredient not mentioned in any step | 65 | 58% |
| imageUrl / photo file missing | 0 | 0% |
| Photo credit missing | 0 | 0% |

Recipes without structured steps (no `steps`): 112 of 112.

Polish steps that mention a duration: 210 of 424.

### Step text mentions a duration but no structured timer (93)

- rec_as_beef_broccoli: no structured steps; text mentions a duration
- rec_as_chicken_congee: no structured steps; text mentions a duration
- rec_as_chicken_teriyaki: no structured steps; text mentions a duration
- rec_as_crispy_pork_rice: no structured steps; text mentions a duration
- rec_as_fried_rice: no structured steps; text mentions a duration
- rec_as_gilgeori_toast: no structured steps; text mentions a duration
- rec_as_honey_garlic_salmon: no structured steps; text mentions a duration
- rec_as_quick_ramen: no structured steps; text mentions a duration
- rec_as_scallion_pancakes: no structured steps; text mentions a duration
- rec_as_thai_curry: no structured steps; text mentions a duration
- rec_as_tom_kha: no structured steps; text mentions a duration
- rec_as_wok_noodles: no structured steps; text mentions a duration
- rec_berry_smoothie: no structured steps; text mentions a duration
- rec_bigos: no structured steps; text mentions a duration
- rec_borscht: no structured steps; text mentions a duration
- rec_buckwheat_chicken: no structured steps; text mentions a duration
- rec_chicken_mushroom_rice: no structured steps; text mentions a duration
- rec_ge_chakhokhbili: no structured steps; text mentions a duration
- rec_ge_chashushuli: no structured steps; text mentions a duration
- rec_ge_chikhirtma: no structured steps; text mentions a duration
- rec_ge_chirbuli: no structured steps; text mentions a duration
- rec_ge_chkmeruli: no structured steps; text mentions a duration
- rec_ge_chvishtari: no structured steps; text mentions a duration
- rec_ge_home_shawarma: no structured steps; text mentions a duration
- rec_ge_kharcho: no structured steps; text mentions a duration
- rec_ge_lazy_khachapuri: no structured steps; text mentions a duration
- rec_ge_lobio: no structured steps; text mentions a duration
- rec_ge_lula_kebab: no structured steps; text mentions a duration
- rec_ge_ojakhuri: no structured steps; text mentions a duration
- rec_ge_pkhali: no structured steps; text mentions a duration
- rec_golabki: no structured steps; text mentions a duration
- rec_hc_chicken_noodle_soup: no structured steps; text mentions a duration
- rec_hc_choco_banana_pancakes: no structured steps; text mentions a duration
- rec_hc_fish_mash: no structured steps; text mentions a duration
- rec_hc_mac_cheese: no structured steps; text mentions a duration
- rec_hc_oven_chicken_veg: no structured steps; text mentions a duration
- rec_hc_tuna_melt: no structured steps; text mentions a duration
- rec_it_arrabbiata: no structured steps; text mentions a duration
- rec_it_frittata: no structured steps; text mentions a duration
- rec_it_gnocchi_tomato: no structured steps; text mentions a duration
- ... and 53 more

### Ingredient not mentioned in any step (65)

- rec_as_beef_broccoli: Cukier
- rec_as_chicken_congee: Zielenina
- rec_as_crispy_pork_rice: Olej
- rec_as_fried_rice: Zielenina, Olej
- rec_as_gilgeori_toast: Zielenina, Cukier
- rec_as_scallion_pancakes: Zielenina
- rec_as_tamagoyaki: Cukier, Zielenina
- rec_berry_smoothie: Borówki / Truskawki
- rec_buckwheat_chicken: Olej, Sól
- rec_carbonara: Sól
- rec_fresh_salad: Zielenina, Sól
- rec_ge_chashushuli: Zielenina
- rec_ge_chikhirtma: Sól
- rec_ge_home_shawarma: Olej
- rec_ge_lula_kebab: Olej
- rec_ge_ojakhuri: Zielenina
- rec_hc_chicken_noodle_soup: Zielenina
- rec_hc_choco_banana_pancakes: Cukier
- rec_hc_cottage_bowl: Zielenina, Chleb / Tosty
- rec_hc_fish_mash: Mąka pszenna, Sól
- rec_it_arrabbiata: Zielenina
- rec_it_bruschetta: Olej
- rec_it_caprese: Olej
- rec_it_gnocchi_tomato: Olej
- rec_it_lasagna_skillet: Olej
- rec_it_minestrone: Olej
- rec_it_panzanella: Zielenina, Olej, Sól
- rec_it_pappa_pomodoro: Olej, Zielenina
- rec_it_pasta_pesto: Sól
- rec_kotlet_ziemniaki: Pierś z kurczaka, Olej
- rec_md_baked_salmon: Olej
- rec_md_chicken_paella: Olej
- rec_md_chickpea_bowl: Olej, Zielenina
- rec_md_gazpacho: Olej
- rec_md_gemista: Zielenina, Olej
- rec_md_greek_salad: Olej
- rec_md_hummus_plate: Olej
- rec_md_lemon_herb_chicken: Olej
- rec_md_shakshuka: Olej, Zielenina
- rec_md_souvlaki_tzatziki: Olej
- ... and 25 more

## 6. Ingredient catalog gaps

Canonical ids extracted from ExtendedCatalog.kt (9), ExtendedCatalogFood.kt (235), ExtendedCatalogHome.kt (150), SeedCatalog.kt (98): 492 unique.

Every recipe ingredientId exists in the Kotlin catalog.

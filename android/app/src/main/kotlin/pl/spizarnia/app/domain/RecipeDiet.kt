package pl.spizarnia.app.domain

import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.CanonicalIngredient
import pl.spizarnia.app.model.Recipe

/** What a product contains that matters for a diet. [UNSURE] = the composition varies; never claim anything for it. */
/** [RENNET] = a cheese curdled with calf rennet: dairy, but not vegetarian. */
enum class DietFlag { MEAT, FISH, DAIRY, EGG, GLUTEN, ANIMAL_OTHER, RENNET, UNSURE }

/**
 * Diet tags are derived from the ingredients, never trusted from the content: a wrong "vegetarian"
 * is an allergy and trust problem. An unknown ingredient (no id, or an id outside the catalog)
 * counts as [DietFlag.UNSURE], and an unsure product blocks every positive claim.
 */
object RecipeDiet {
  const val VEGETARIAN = "vegetarian"
  const val VEGAN = "vegan"
  const val GLUTEN_FREE = "gluten_free"
  const val LACTOSE_FREE = "lactose_free"
  const val OVEN = "oven"
  const val NO_OVEN = "no_oven"

  /** Content never sets these; they are always derived. */
  val DIET_TAGS: Set<String> = setOf(VEGETARIAN, VEGAN, GLUTEN_FREE, LACTOSE_FREE)

  private val UNSURE_ONLY: Set<DietFlag> = setOf(DietFlag.UNSURE)

  private fun flags(vararg f: DietFlag): Set<DietFlag> = f.toSet()

  private val NONE = emptySet<DietFlag>()
  private val MEAT = flags(DietFlag.MEAT)
  private val FISH = flags(DietFlag.FISH)
  private val DAIRY = flags(DietFlag.DAIRY)
  private val EGG = flags(DietFlag.EGG)
  private val GLUTEN = flags(DietFlag.GLUTEN)

  /** Explicit flags per canonical ingredient id; anything not listed falls back to its aisle default. */
  private val overrides: Map<String, Set<DietFlag>> = HashMap<String, Set<DietFlag>>().apply {
    fun put(f: Set<DietFlag>, ids: String) {
      for (id in ids.split(' ', '\n', '\t')) {
        if (id.isEmpty()) continue
        check(id !in this) { "RecipeDiet: duplicate entry for $id" }
        this[id] = f
      }
    }

    // --- Plain plant products (no flags) ---
    put(
      NONE,
      """
      potatoes onion carrot tomatoes cucumber bell_pepper mushrooms beetroot cabbage garlic chili_pepper
      herbs zucchini broccoli lettuce spinach radish corn ginger pumpkin avocado banana apples lemon lime
      berries sweet_potato cherry_tomatoes
      salt black_pepper oil sugar tomato_passata canned_tomatoes canned_beans chickpeas coconut_milk
      olives sesame walnuts cocoa ketchup pickles sauerkraut mustard french_mustard dijon_mustard
      rice buckwheat rice_noodles cornmeal millet_groats quinoa lentils_red lentils_green dry_peas
      potato_starch cornstarch rice_cakes
      sun_dried_tomatoes capers pickled_jalapenos marinated_mushrooms pickled_bell_pepper canned_green_peas
      hummus peanut_butter strawberry_jam raspberry_jam plum_butter maple_syrup
      asparagus_vegetable celery_stalk currants_fruit eggplant_vegetable fresh_cilantro
      frozen_stir_fry_vegetables peach pineapple pomegranate_fruit sour_cherries
      tea tortilla_chips water watermelon
      apple_cider_vinegar balsamic_vinegar spirit_vinegar rice_vinegar
      coconut_oil sesame_oil linseed_oil baking_soda dry_yeast fresh_yeast vanilla_sugar powdered_sugar
      brown_sugar cane_sugar sweetener_erythritol agar_agar citric_acid poppy_seeds coconut_flakes almonds
      cashews pistachios hazelnuts peanuts_raw pumpkin_seeds sunflower_seeds chia_seeds flaxseed raisins
      dried_dates prunes dried_apricots dried_cranberries
      paprika_sweet paprika_smoked paprika_hot turmeric cumin coriander_seed granulated_garlic dried_onion
      dried_oregano dried_basil thyme_dried rosemary_dried marjoram herbes_de_provence bay_leaf allspice
      cinnamon cloves_spice nutmeg ground_ginger cardamom
      sweet_chili_sauce sriracha_sauce adjika
      soy_milk coconut_barista_drink rice_drink almond_milk tofu_smoked
      frozen_spinach frozen_broccoli frozen_cauliflower frozen_green_beans frozen_green_peas
      frozen_soup_vegetables frozen_strawberries frozen_raspberries frozen_cherries frozen_forest_berries
      roasted_peanuts_salted potato_chips_salted
      """.trimIndent()
    )

    // --- Dairy ---
    put(
      DAIRY,
      """
      butter cream_30 sour_cream kefir yogurt twarog cottage_cheese cream_cheese feta_cheese mozzarella
      hard_cheese milk
      maasdam_cheese radamer_cheese mozzarella_grated mozzarella_mini burrata_cheese
      mascarpone ricotta_cheese brie_cheese camembert_cheese halloumi_cheese processed_cheese
      goat_cheese lactose_free_milk condensed_milk kajmak_spread cream_12 cream_18 spray_whipped_cream
      ayran_drink skyr_fruit fruit_yogurt drinking_yogurt protein_pudding chocolate_dessert curd_snack
      clarified_butter cheddar cheese_sauce hot_chocolate_drink chocolate_hazelnut_spread milk_chocolate
      white_chocolate chocolate_with_nuts
      """.trimIndent()
    )
    // Parmesan and grana padano (the cheese of a shop pesto) are made with calf rennet by law, and so
    // are gorgonzola and oscypek, which the catalog names as its blue and its smoked cheese.
    put(flags(DietFlag.DAIRY, DietFlag.RENNET), "parmesan pesto blue_cheese smoked_cheese")
    put(flags(DietFlag.EGG), "eggs quail_eggs mayo")
    put(flags(DietFlag.ANIMAL_OTHER), "honey")
    // Gingerbread: honey, usually egg, often a glaze or a filling with milk.
    put(flags(DietFlag.ANIMAL_OTHER, DietFlag.GLUTEN, DietFlag.DAIRY, DietFlag.EGG), "gingerbread_cookies")
    put(flags(DietFlag.ANIMAL_OTHER), "honey_mustard")
    // Plant drinks: oats are never claimed gluten-free (cross-contamination).
    put(GLUTEN, "oat_milk")
    // Margarine may contain whey or milk fat, and jarred horseradish milk powder or cream; both are
    // vegetarian: block only the dairy-free and vegan claims.
    put(DAIRY, "margarine horseradish")

    // --- Meat (gelatin counts as meat) ---
    put(
      MEAT,
      """
      chicken_fillet minced_meat pork_loin beef_meat
      chicken_drumsticks chicken_thighs chicken_wings whole_chicken chicken_hearts chicken_liver
      turkey_breast_fillet minced_turkey duck_breast pork_neck pork_shoulder pork_ribs pork_tenderloin
      pork_knuckle veal_meat lamb_meat raw_bacon prosciutto_ham
      gelatin gummy_bears marshmallows_sweet
      """.trimIndent()
    )
    // Cold cuts: Polish wędliny often carry milk protein, lactose or wheat fibre, so no
    // gluten-free or dairy-free claim for them.
    put(
      flags(DietFlag.MEAT, DietFlag.UNSURE),
      """
      bacon_ham smoked_bacon_slices pork_ham_cooked poultry_ham poledwica_sopocka salami_sliced
      pepperoni_sliced chorizo_sausage kabanosy_sausage
      """.trimIndent()
    )
    put(
      flags(DietFlag.MEAT, DietFlag.GLUTEN, DietFlag.UNSURE),
      "sausage frankfurters_thin silesian_sausage white_sausage krakowska_sausage blood_sausage pate_liver burger_patties chicken_nuggets"
    )
    put(flags(DietFlag.MEAT, DietFlag.GLUTEN, DietFlag.DAIRY, DietFlag.EGG), "cordon_bleu_frozen")
    // Stock cubes: meat-based, with fillers; never vegetarian.
    // Ready stock is often made from such a cube.
    put(flags(DietFlag.MEAT, DietFlag.UNSURE), "stock_cubes chicken_stock")

    // --- Fish and seafood ---
    put(
      FISH,
      """
      salmon_fish tuna_canned smoked_mackerel smoked_salmon fresh_salmon pollock_fillet trout_fish
      carp_fish halibut_fish canned_sardines canned_sprats_tomato canned_mackerel shrimp_seafood seafood_mix
      """.trimIndent()
    )
    // The catalog's herring is sold in oil or in cream.
    put(flags(DietFlag.FISH, DietFlag.DAIRY), "herring_fish")
    put(flags(DietFlag.FISH, DietFlag.GLUTEN, DietFlag.EGG), "crab_sticks")
    put(flags(DietFlag.FISH, DietFlag.GLUTEN), "fish_fingers worcestershire_sauce oyster_sauce")

    // --- Gluten (wheat, rye, barley, oats) ---
    put(
      GLUTEN,
      """
      soy_sauce teriyaki_sauce oatmeal zurek_starter tortilla flour pasta baguette ciabatta pita_bread
      rye_bread sourdough_bread pizza_dough filo_dough crispbread
      couscous bulgur pearl_barley semolina fusilli ramen_noodles wholewheat_flour
      rye_flour grain_coffee kvass_drink non_alcoholic_beer salted_sticks pretzels_snack
      """.trimIndent()
    )
    // Butter, milk and egg are what makes them. Shop puff pastry comes with butter or with margarine.
    put(flags(DietFlag.GLUTEN, DietFlag.DAIRY, DietFlag.EGG), "croissant brioche_buns garlic_baguette sweet_bun paczek_donut")
    put(flags(DietFlag.GLUTEN, DietFlag.DAIRY), "puff_pastry")
    // Loaves, rolls and what is made of them often hold milk powder or whey: vegetarian, but no
    // dairy-free or vegan claim.
    put(
      flags(DietFlag.GLUTEN, DietFlag.DAIRY),
      "bread rolls breadcrumbs burger_buns hotdog_buns graham_rolls bagel_roll croutons crackers"
    )
    // Rusks are often baked with egg as well.
    put(flags(DietFlag.GLUTEN, DietFlag.DAIRY, DietFlag.EGG), "bread_rusks")
    // Shop "corn" tortillas are usually part wheat; Polish baking powder is often bulked with wheat starch.
    put(GLUTEN, "corn_tortilla baking_powder")
    // Spice mixes are vegetarian but often carry wheat flour and milk powder (whey, lactose).
    put(
      flags(DietFlag.GLUTEN, DietFlag.DAIRY),
      "chicken_seasoning grill_seasoning gyros_seasoning fish_seasoning"
    )
    put(flags(DietFlag.GLUTEN, DietFlag.EGG), "gnocchi egg_noodles tagliatelle lasagna_sheets")
    // Frozen dumplings: the filling varies (meat, cheese, mushrooms), so never vegetarian or vegan.
    put(
      flags(DietFlag.GLUTEN, DietFlag.UNSURE),
      "pierogi_frozen pelmeni_dumplings uszka_mushroom pyzy_dumplings instant_soup"
    )
    put(flags(DietFlag.GLUTEN, DietFlag.DAIRY, DietFlag.UNSURE), "frozen_pizza zapiekanka_frozen")
    put(flags(DietFlag.GLUTEN, DietFlag.DAIRY, DietFlag.EGG), "butter_biscuits chocolate_chip_cookies sandwich_cookies jaffa_cakes")
    put(flags(DietFlag.GLUTEN, DietFlag.DAIRY), "chocolate_wafers ice_cream_cones")
    // Bars often have whipped egg white in the filling, boxed pralines a wafer or a biscuit.
    put(flags(DietFlag.GLUTEN, DietFlag.DAIRY, DietFlag.EGG), "chocolate_bar_snack pralines_boxed")
    put(flags(DietFlag.DAIRY, DietFlag.EGG), "vanilla_ice_cream")

    // --- Mayonnaise-based and creamy sauces ---
    put(
      flags(DietFlag.EGG, DietFlag.UNSURE),
      "tartar_sauce thousand_island_sauce kebab_sauce remoulade_sauce garlic_sauce burger_sauce"
    )
    put(flags(DietFlag.EGG, DietFlag.DAIRY, DietFlag.FISH), "caesar_dressing")

    // --- Products the first recipe wave brought in ---
    put(
      NONE,
      """
      beet_greens cauliflower celeriac chinese_cabbage leek_vegetable parsley_root red_cabbage romaine_lettuce
      salad_mix sorrel spring_onion green_beans_fresh fresh_basil_plant fresh_mint pickled_gherkins
      grapes green_grapes kiwi orange plum sweet_cherries dried_apples dried_pears dried_forest_mushrooms
      coffee juice tomato_paste dry_beans
      """.trimIndent()
    )
    put(FISH, "mackerel_fresh")
    // Dark chocolate often holds milk fat or milk traces: vegetarian, but no dairy-free or vegan claim.
    put(DAIRY, "dark_chocolate")
    // Ladyfingers are wheat flour, eggs and sugar.
    put(flags(DietFlag.GLUTEN, DietFlag.EGG), "lady_fingers")
    // Granola: oats (never gluten-free), usually honey, sometimes a yoghurt or milk-chocolate coating.
    put(flags(DietFlag.GLUTEN, DietFlag.DAIRY, DietFlag.ANIMAL_OTHER), "granola")

    // --- Products the second recipe wave brought in ---
    put(NONE, "rhubarb kohlrabi arugula cranberries cranberry_sauce")
    // Fruit jelly powder sets with pork gelatin, which counts as meat here.
    put(MEAT, "salo lard jelly_powder")
    put(FISH, "sprats_in_oil red_caviar")
    put(GLUTEN, "lavash wheat_grain")
    // Tortellini: egg pasta with a meat or a cheese filling, so never a vegetarian claim.
    put(flags(DietFlag.GLUTEN, DietFlag.EGG, DietFlag.DAIRY, DietFlag.UNSURE), "tortellini")

    // --- Products the third recipe wave brought in ---
    put(NONE, "nori tofu kale parsnip_root chanterelle_mushrooms shallots baked_beans popcorn_snack")
    put(MEAT, "beef_tripe")
    put(FISH, "cod_liver squid")
    // Miso is often fermented with barley.
    put(flags(DietFlag.GLUTEN, DietFlag.UNSURE), "miso_paste")

    // --- Composition varies: never claim anything ---
    // curry paste: Thai pastes often hold shrimp paste; bbq sauce: some contain Worcestershire (anchovies).
    put(UNSURE_ONLY, "curry_paste_spice bbq_sauce")
  }

  private val fishWords = listOf(
    "fish", "salmon", "tuna", "herring", "mackerel", "sardine", "sprat", "shrimp", "seafood", "crab",
    "trout", "carp", "halibut", "pollock", "cod"
  )

  private fun defaultFor(ingredient: CanonicalIngredient): Set<DietFlag> = when (ingredient.aisle) {
    AisleCategory.VEG_FRUIT, AisleCategory.DRINKS, AisleCategory.HOUSEHOLD -> NONE
    AisleCategory.MEAT_FISH -> if (fishWords.any { it in ingredient.id }) FISH else MEAT
    AisleCategory.DAIRY_EGGS -> if ("egg" in ingredient.id) EGG else DAIRY
    AisleCategory.GRAINS_BAKERY -> GLUTEN
    AisleCategory.PANTRY_SPICES, AisleCategory.FROZEN, AisleCategory.SWEETS_SNACKS -> UNSURE_ONLY
  }

  private val aisleDefaults: Map<String, Set<DietFlag>> by lazy {
    SeedCatalog.ingredients.associate { it.id to defaultFor(it) }
  }

  /** The ids with an explicit entry (the table above); the rest come from their aisle default. */
  val explicitIngredientIds: Set<String> get() = overrides.keys

  fun hasExplicitFlags(ingredientId: String?): Boolean = ingredientId != null && ingredientId in overrides

  /** The flags of a product. No id or an id outside the catalog is [DietFlag.UNSURE]. */
  fun flagsOf(ingredientId: String?): Set<DietFlag> {
    if (ingredientId.isNullOrBlank()) return UNSURE_ONLY
    return overrides[ingredientId] ?: aisleDefaults[ingredientId] ?: UNSURE_ONLY
  }

  /**
   * vegetarian / vegan / gluten_free / lactose_free from every ingredient (optional ones count: the
   * stricter reading is the safe one), plus oven / no_oven from the structured steps, or from the
   * words of the text when there are no others and the content does not say.
   */
  fun derivedTags(recipe: Recipe): Set<String> {
    val out = LinkedHashSet<String>()
    if (recipe.ingredients.isNotEmpty()) {
      val all = HashSet<DietFlag>()
      for (ing in recipe.ingredients) all += flagsOf(ing.ingredientId)
      val unsure = DietFlag.UNSURE in all
      val vegetarian = !unsure && DietFlag.MEAT !in all && DietFlag.FISH !in all && DietFlag.RENNET !in all
      if (vegetarian) out += VEGETARIAN
      if (vegetarian && DietFlag.DAIRY !in all && DietFlag.EGG !in all && DietFlag.ANIMAL_OTHER !in all) out += VEGAN
      if (!unsure && DietFlag.GLUTEN !in all) out += GLUTEN_FREE
      if (!unsure && DietFlag.DAIRY !in all) out += LACTOSE_FREE
    }
    if (recipe.steps.isNotEmpty()) {
      val usesOven = recipe.steps.any { it.oven != null || "oven" in it.tools }
      out += if (usesOven) OVEN else NO_OVEN
    } else if (OVEN !in recipe.tags && NO_OVEN !in recipe.tags) {
      val texts = recipe.stepsPl + recipe.stepsUk
      if (texts.any { text -> text.any { it.isLetter() } }) {
        out += if (texts.any(StepTextAnalyzer::usesOven)) OVEN else NO_OVEN
      }
    }
    return out
  }

  /**
   * The content tags without the four diet tags (never trusted), plus the derived ones. With
   * structured steps the steps also decide oven / no_oven, so a stale content "oven" tag can never
   * sit next to a derived "no_oven".
   */
  fun effectiveTags(recipe: Recipe): Set<String> {
    val out = LinkedHashSet<String>()
    val stepsDecideOven = recipe.steps.isNotEmpty()
    for (tag in recipe.tags) {
      if (tag in DIET_TAGS) continue
      if (stepsDecideOven && (tag == OVEN || tag == NO_OVEN)) continue
      out += tag
    }
    out += derivedTags(recipe)
    return out
  }
}

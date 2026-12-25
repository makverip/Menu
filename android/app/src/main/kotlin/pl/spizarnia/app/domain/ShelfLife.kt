package pl.spizarnia.app.domain

import pl.spizarnia.app.model.AisleCategory

/**
 * How long a kind of product usually lasts in a home.
 *
 * - [useDays] (U): days a household of two takes to finish [refBaseQty] of it.
 * - [shelfDays] (S): days after buying it is still good; null when it hardly spoils.
 * - [refBaseQty]: the amount (grams or millilitres, or pieces) [useDays] is measured for. Null means
 *   "the catalog's typical pack"; sauces are measured per litre so a half-litre bottle lasts half as long.
 * - [push]: false keeps the product out of system notifications (spices, household goods): the
 *   in-app check still lists it.
 */
data class ShelfProfile(
  val useDays: Double,
  val shelfDays: Int?,
  val refBaseQty: Double? = null,
  val push: Boolean = true
)

/** One group of products that share a [ShelfProfile]. */
data class ShelfClass(val key: String, val profile: ShelfProfile, val ids: Set<String>)

object ShelfLife {

  private fun cls(key: String, use: Double, shelf: Int?, ref: Double? = null, push: Boolean = true, ids: Array<String>) =
    ShelfClass(key, ShelfProfile(use, shelf, ref, push), ids.toSet())

  /** Every catalog product that has its own place in the table. Order does not matter. */
  val classes: List<ShelfClass> = listOf(
    // ---- dairy & eggs
    cls("milk", 3.0, 7, ids = arrayOf(
      "milk", "lactose_free_milk", "soy_milk", "coconut_barista_drink", "rice_drink", "almond_milk", "oat_milk"
    )),
    cls("cultured_dairy", 4.0, 14, ids = arrayOf(
      "yogurt", "kefir", "ayran_drink", "drinking_yogurt", "skyr_fruit", "fruit_yogurt", "protein_pudding",
      "chocolate_dessert", "curd_snack"
    )),
    cls("cream", 7.0, 12, ids = arrayOf(
      "sour_cream", "cream_30", "cream_12", "cream_18", "kajmak_spread", "spray_whipped_cream"
    )),
    cls("eggs", 6.7, 28, ids = arrayOf("eggs", "quail_eggs")),
    cls("butter", 8.0, 60, ids = arrayOf("butter", "margarine", "clarified_butter", "lard")),
    cls("fresh_cheese", 4.0, 10, ids = arrayOf(
      "twarog", "cottage_cheese", "cream_cheese", "mascarpone", "ricotta_cheese", "tofu_smoked",
      "tofu"
    )),
    cls("brine_cheese", 4.0, 7, ids = arrayOf(
      "mozzarella", "mozzarella_grated", "mozzarella_mini", "burrata_cheese", "feta_cheese"
    )),
    cls("ripened_cheese", 5.0, 14, ids = arrayOf("brie_cheese", "camembert_cheese", "blue_cheese", "goat_cheese")),
    cls("hard_cheese", 6.7, 30, ids = arrayOf(
      "hard_cheese", "maasdam_cheese", "radamer_cheese", "smoked_cheese", "processed_cheese", "halloumi_cheese", "cheddar"
    )),
    cls("parmesan", 21.0, 60, ids = arrayOf("parmesan")),

    // ---- meat & fish
    cls("raw_meat", 2.0, 3, ids = arrayOf(
      "chicken_fillet", "minced_meat", "pork_loin", "beef_meat", "chicken_drumsticks", "chicken_thighs",
      "chicken_wings", "whole_chicken", "chicken_hearts", "chicken_liver", "turkey_breast_fillet", "minced_turkey",
      "duck_breast", "pork_neck", "pork_shoulder", "pork_ribs", "pork_tenderloin", "pork_knuckle", "veal_meat",
      "lamb_meat", "burger_patties", "raw_bacon",
      "beef_tripe"
    )),
    cls("fresh_fish", 1.5, 2, ids = arrayOf(
      "salmon_fish", "fresh_salmon", "pollock_fillet", "trout_fish", "carp_fish", "halibut_fish", "shrimp_seafood",
      "seafood_mix",
      "squid", "mackerel_fresh"
    )),
    cls("cold_cuts", 5.0, 7, ids = arrayOf(
      "bacon_ham", "sausage", "smoked_bacon_slices", "pork_ham_cooked", "poultry_ham", "poledwica_sopocka",
      "salami_sliced", "pepperoni_sliced", "prosciutto_ham", "frankfurters_thin", "silesian_sausage",
      "white_sausage", "krakowska_sausage", "blood_sausage", "pate_liver", "crab_sticks", "smoked_salmon",
      "herring_fish", "smoked_mackerel"
    )),
    cls("dry_sausage", 8.0, 30, ids = arrayOf("chorizo_sausage", "kabanosy_sausage", "salo")),
    cls("canned_fish", 8.0, 730, ids = arrayOf("tuna_canned", "canned_sardines", "canned_sprats_tomato", "canned_mackerel", "cod_liver", "sprats_in_oil")),

    // ---- vegetables & fruit
    cls("leafy_berries", 3.0, 5, ids = arrayOf(
      "herbs", "lettuce", "spinach", "mushrooms", "brown_champignons", "oyster_mushrooms", "chanterelle_mushrooms",
      "berries", "blackberries_fresh", "currants_fruit", "salad_mix", "romaine_lettuce", "fresh_basil_plant",
      "fresh_cilantro", "fresh_mint", "spring_onion", "asparagus_vegetable",
      "kale", "arugula", "sorrel", "beet_greens"
    )),
    cls("soft_fruit", 4.0, 6, ids = arrayOf(
      "banana", "avocado", "mango_fruit", "papaya_fruit", "persimmon_fruit", "kiwi", "plum", "peach", "apricot_fresh",
      "figs_fresh", "pear"
    )),
    cls("juicy_veg", 5.0, 10, ids = arrayOf(
      "tomatoes", "cucumber", "bell_pepper", "zucchini", "broccoli", "cauliflower", "cherry_tomatoes",
      "eggplant_vegetable", "squash_pattypan", "green_beans_fresh", "brussels_sprouts", "corn", "chili_pepper",
      "leek_vegetable", "celery_stalk", "radish", "fennel_bulb", "artichoke_vegetable", "grapes", "green_grapes",
      "red_grapes", "sweet_cherries", "sour_cherries", "watermelon",
      "rhubarb", "chinese_cabbage"
    )),
    cls("hardy_produce", 6.7, 21, ids = arrayOf(
      "carrot", "cabbage", "red_cabbage", "savoy_cabbage", "apples", "lemon", "lime", "orange", "mandarin",
      "pineapple", "grapefruit_fruit", "pomelo_fruit", "pomegranate_fruit", "celeriac", "parsley_root",
      "parsnip_root", "ginger",
      "kohlrabi", "cranberries"
    )),
    cls("storage_veg", 14.0, 60, ids = arrayOf(
      "potatoes", "onion", "garlic", "shallots", "beetroot", "sweet_potato", "pumpkin"
    )),
    cls("pickled_jar", 8.0, 60, ids = arrayOf(
      "sauerkraut", "pickles", "pickled_gherkins", "olives", "capers", "pickled_jalapenos", "marinated_mushrooms",
      "pickled_bell_pepper", "sun_dried_tomatoes", "horseradish", "adjika",
      "cranberry_sauce"
    )),
    cls("fresh_dip", 4.0, 7, ids = arrayOf("hummus")),

    // ---- bread & grains
    cls("bread", 3.0, 5, ids = arrayOf("bread", "rye_bread", "sourdough_bread", "graham_rolls")),
    cls("rolls", 2.0, 3, ids = arrayOf(
      "rolls", "brioche_buns", "croissant", "baguette", "garlic_baguette", "ciabatta", "sweet_bun", "paczek_donut",
      "bagel_roll", "burger_buns", "hotdog_buns"
    )),
    cls("flatbread", 7.0, 14, ids = arrayOf("tortilla", "pita_bread", "corn_tortilla", "lavash")),
    cls("dough", 5.0, 14, ids = arrayOf("puff_pastry", "pizza_dough", "filo_dough", "gnocchi", "tortellini")),
    cls("groats", 25.0, 365, ids = arrayOf(
      "oatmeal", "buckwheat", "rice", "cornmeal", "couscous", "bulgur", "pearl_barley", "millet_groats", "semolina",
      "quinoa", "lentils_red", "lentils_green", "dry_peas", "rice_noodles",
      "dry_beans", "wheat_grain"
    )),
    cls("cereal", 12.0, 120, ids = arrayOf("granola")),
    cls("pasta", 8.0, 730, ids = arrayOf(
      "pasta", "lasagna_sheets", "tagliatelle", "fusilli", "egg_noodles", "ramen_noodles"
    )),
    cls("flour", 30.0, 270, ids = arrayOf(
      "flour", "wholewheat_flour", "rye_flour", "potato_starch", "cornstarch", "breadcrumbs", "bread_rusks", "croutons"
    )),

    // ---- pantry, oils, sauces
    cls("oil", 45.0, 365, ids = arrayOf("oil", "coconut_oil", "sesame_oil", "linseed_oil")),
    cls("sauce", 60.0, 180, ref = 1000.0, ids = arrayOf(
      "ketchup", "mustard", "tartar_sauce", "sweet_chili_sauce", "sriracha_sauce", "teriyaki_sauce",
      "worcestershire_sauce", "oyster_sauce", "caesar_dressing", "thousand_island_sauce", "kebab_sauce",
      "remoulade_sauce", "french_mustard", "dijon_mustard", "honey_mustard", "garlic_sauce", "burger_sauce",
      "bbq_sauce", "maple_syrup"
    )),
    cls("mayo", 30.0, 60, ids = arrayOf("mayo")),
    cls("vinegar_soy", 90.0, 365, ids = arrayOf(
      "soy_sauce", "apple_cider_vinegar", "balsamic_vinegar", "spirit_vinegar", "rice_vinegar",
      "miso_paste"
    )),
    cls("opened_short", 7.0, 10, ids = arrayOf(
      "tomato_passata", "pesto", "cheese_sauce", "zurek_starter", "chicken_stock", "fresh_yeast", "condensed_milk",
      "tomato_paste", "red_caviar"
    )),
    cls("honey_jam", 45.0, 365, ids = arrayOf(
      "honey", "strawberry_jam", "raspberry_jam", "plum_butter", "peanut_butter", "chocolate_hazelnut_spread"
    )),
    cls("canned", 8.0, 730, ids = arrayOf(
      "canned_tomatoes", "canned_beans", "chickpeas", "canned_green_peas", "baked_beans", "coconut_milk"
    )),
    cls("nuts_dried", 30.0, 180, ids = arrayOf(
      "walnuts", "sesame", "almonds", "cashews", "pistachios", "hazelnuts", "peanuts_raw", "pumpkin_seeds",
      "sunflower_seeds", "chia_seeds", "flaxseed", "coconut_flakes", "raisins", "dried_dates", "prunes",
      "dried_apricots", "dried_cranberries", "dried_forest_mushrooms",
      "dried_apples", "dried_pears"
    )),
    cls("sugar", 45.0, 1095, ids = arrayOf(
      "sugar", "powdered_sugar", "brown_sugar", "cane_sugar", "sweetener_erythritol"
    )),
    cls("dry_goods", 30.0, 365, ids = arrayOf("cocoa", "instant_soup", "gelatin", "agar_agar", "poppy_seeds", "nori", "jelly_powder")),
    cls("spices", 180.0, 730, push = false, ids = arrayOf(
      "salt", "black_pepper", "curry_paste_spice", "baking_powder", "baking_soda", "dry_yeast", "vanilla_sugar",
      "citric_acid", "paprika_sweet", "paprika_smoked", "paprika_hot", "turmeric", "cumin", "coriander_seed",
      "granulated_garlic", "dried_onion", "dried_oregano", "dried_basil", "thyme_dried", "rosemary_dried",
      "marjoram", "herbes_de_provence", "bay_leaf", "allspice", "cinnamon", "cloves_spice", "nutmeg",
      "ground_ginger", "cardamom", "chicken_seasoning", "grill_seasoning", "gyros_seasoning", "fish_seasoning",
      "stock_cubes"
    )),

    // ---- drinks
    cls("coffee", 8.0, 180, ids = arrayOf(
      "coffee", "whole_bean_coffee", "coffee_capsules", "grain_coffee", "hot_chocolate_drink", "yerba_mate"
    )),
    cls("tea", 45.0, 365, ids = arrayOf("tea", "earl_grey_tea", "fruit_tea", "herbal_tea")),
    cls("water", 3.0, 365, ref = 1500.0, ids = arrayOf("water", "water_5l")),
    cls("juice", 4.0, 7, ids = arrayOf(
      "juice", "tomato_juice", "grapefruit_juice", "multivitamin_juice", "blackcurrant_nectar", "kids_fruit_drink",
      "smoothie_drink", "iced_tea_drink", "isotonic_drink"
    )),
    cls("soda", 4.0, 14, ids = arrayOf(
      "cola_drink", "cola_zero", "orange_soda", "lemon_lime_soda", "tonic_water", "energy_drink",
      "non_alcoholic_beer", "kvass_drink"
    )),

    // ---- frozen
    cls("frozen_produce", 8.0, 240, ids = arrayOf(
      "frozen_spinach", "frozen_broccoli", "frozen_cauliflower", "frozen_green_beans", "frozen_green_peas",
      "frozen_soup_vegetables", "frozen_stir_fry_vegetables", "frozen_strawberries", "frozen_raspberries",
      "frozen_cherries", "frozen_forest_berries"
    )),
    cls("frozen_ready", 7.0, 90, ids = arrayOf(
      "frozen_fries", "frozen_fries_crinkle", "potato_wedges", "pelmeni_dumplings", "uszka_mushroom",
      "pyzy_dumplings", "frozen_pizza", "zapiekanka_frozen", "fish_fingers", "chicken_nuggets",
      "cordon_bleu_frozen", "pierogi_frozen"
    )),
    cls("ice_cream", 7.0, 90, ids = arrayOf("vanilla_ice_cream")),

    // ---- sweets & snacks
    cls("chocolate", 4.0, 180, ids = arrayOf(
      "milk_chocolate", "dark_chocolate", "white_chocolate", "chocolate_with_nuts", "chocolate_bar_snack",
      "protein_bar", "muesli_bar", "chocolate_wafers"
    )),
    cls("cookies_chips", 5.0, 60, ids = arrayOf(
      "butter_biscuits", "chocolate_chip_cookies", "sandwich_cookies", "jaffa_cakes", "gingerbread_cookies",
      "ptasie_mleczko", "potato_chips_salted", "potato_chips_paprika", "tortilla_chips", "corn_puffs",
      "popcorn_snack", "salted_sticks", "pretzels_snack", "rice_crisps", "crackers", "roasted_peanuts_salted",
      "sesame_snaps", "ice_cream_cones", "rice_cakes", "crispbread",
      "lady_fingers"
    )),
    cls("candy", 6.7, 270, ids = arrayOf(
      "pralines_boxed", "gummy_bears", "marshmallows_sweet", "hard_candies", "chewing_gum", "halva_sweet"
    )),

    // ---- home & household: in-app only, they never spoil
    cls("house_liquid", 30.0, null, push = false, ids = arrayOf(
      "dish_soap", "dishwasher_rinse_aid", "stain_remover", "toilet_cleaner_gel", "bathroom_cleaner",
      "glass_cleaner", "floor_cleaner", "all_purpose_cleaner", "hand_soap_liquid", "shower_gel", "shampoo_bottle",
      "hair_conditioner", "mouthwash", "shaving_foam", "toothpaste_tube", "deodorant_stick", "bar_soap"
    )),
    cls("house_laundry", 60.0, null, push = false, ids = arrayOf(
      "laundry_liquid", "washing_powder", "laundry_capsules", "fabric_softener", "dishwasher_tablets",
      "dishwasher_salt", "colour_catcher_sheets", "toilet_rim_block"
    )),
    cls("house_paper", 20.0, null, push = false, ids = arrayOf(
      "toilet_paper", "moist_toilet_paper", "paper_towels", "facial_tissues", "wet_wipes", "table_napkins",
      "diapers_pack", "sanitary_pads", "cotton_pads", "cotton_buds"
    )),
    cls("house_pet", 20.0, null, push = false, ids = arrayOf(
      "cat_wet_food", "cat_dry_food", "cat_litter", "dog_food"
    )),
    cls("house_small", 30.0, null, push = false, ids = arrayOf(
      "aluminum_foil", "baking_parchment", "cling_wrap", "roasting_sleeve", "food_storage_bags", "ice_cube_bags",
      "trash_bags_35l", "trash_bags_60l", "kitchen_sponges", "cleaning_cloths", "toothbrush_item", "batteries_aa",
      "tealights_matches"
    ))
  )

  private val byId: Map<String, ShelfProfile> =
    classes.flatMap { c -> c.ids.map { it to c.profile } }.toMap()

  /** Aisle-wide defaults for anything the table does not name (typed by hand, scanned, new in the catalog). */
  private val aisleDefaults: Map<AisleCategory, ShelfProfile> = mapOf(
    AisleCategory.DAIRY_EGGS to ShelfProfile(5.0, 14),
    AisleCategory.MEAT_FISH to ShelfProfile(3.0, 5),
    AisleCategory.VEG_FRUIT to ShelfProfile(6.0, 14),
    AisleCategory.GRAINS_BAKERY to ShelfProfile(20.0, 365),
    AisleCategory.PANTRY_SPICES to ShelfProfile(30.0, 365),
    AisleCategory.FROZEN to ShelfProfile(10.0, 120),
    AisleCategory.SWEETS_SNACKS to ShelfProfile(7.0, 90),
    AisleCategory.DRINKS to ShelfProfile(7.0, 30),
    AisleCategory.HOUSEHOLD to ShelfProfile(30.0, null, push = false)
  )

  /** How words of a hand-typed name (Polish or Ukrainian) begin when they pin down what the product is. */
  private val keywordRules: List<Pair<Regex, ShelfProfile>> = listOf(
    // What the seasoning or the pet food is for comes later in the name.
    "przypraw|приправ|bulion|бульйон" to ShelfProfile(180.0, 730, push = false),
    "karma|корм" to ShelfProfile(20.0, null, push = false),
    "mleko|молоко" to ShelfProfile(3.0, 7),
    "jajk|jaja|яйц|яєц" to ShelfProfile(6.7, 28),
    "chleb|хліб|bułk|булоч" to ShelfProfile(3.0, 5),
    "mrożon|заморож" to ShelfProfile(8.0, 240),
    "ryb|риб|łosoś|лосос" to ShelfProfile(1.5, 2),
    "kurczak|wieprzow|wołow|mięs|курк(?!ум)|свинин|яловичин|м'яс|фарш" to ShelfProfile(2.0, 3),
    "szynk|kiełbas|парів|ковбас|шинк" to ShelfProfile(5.0, 7),
    "jogurt|kefir|йогурт|кефір|twaróg|сир кисл" to ShelfProfile(4.0, 14),
    "(?:sery?|сир)(?!\\p{L})" to ShelfProfile(6.7, 30),
    "sok |sok$|сік|сок" to ShelfProfile(4.0, 7),
    "piwo|wino(?!gr)|пиво|вино(?!гр)" to ShelfProfile(8.0, 1095),
    "wódk|whisk|koniak|горілк|віскі|коньяк" to ShelfProfile(60.0, 1825),
    "sos |sos$|ketchup|кетчуп|соус" to ShelfProfile(60.0, 180, refBaseQty = 1000.0),
    "sałat|zieleni|салат|зелень|гриб|grzyb" to ShelfProfile(3.0, 5)
  ).map { (words, profile) -> Regex("(?<!\\p{L})(?:$words)") to profile }

  /**
   * The profile for a pantry product: the table by catalog id, then the words in its name, then the
   * defaults of its aisle. [levelFor] tells tests and tuning which level answered.
   */
  fun profileFor(ingredientId: String?, namePl: String, nameUk: String, aisle: AisleCategory): ShelfProfile =
    resolve(ingredientId, namePl, nameUk, aisle).first

  /** 1 = the table named this catalog id, 2 = a word in its name did, 3 = only its aisle default applies. */
  fun levelFor(ingredientId: String?, namePl: String, nameUk: String, aisle: AisleCategory): Int =
    resolve(ingredientId, namePl, nameUk, aisle).second

  private fun resolve(
    ingredientId: String?,
    namePl: String,
    nameUk: String,
    aisle: AisleCategory
  ): Pair<ShelfProfile, Int> {
    ingredientId?.let { id -> byId[id]?.let { return it to 1 } }
    val text = "${namePl.lowercase()} ${nameUk.lowercase()}"
    keywordRules.firstOrNull { it.first.containsMatchIn(text) }?.let { return it.second to 2 }
    return (aisleDefaults[aisle] ?: ShelfProfile(30.0, 365)) to 3
  }
}

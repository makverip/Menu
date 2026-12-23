package pl.spizarnia.app.data

import pl.spizarnia.app.model.AisleCategory

/**
 * Decides which picture a pantry product gets. Every product resolves to one key of the product
 * image pack (assets/products/<key>.webp, generated in one studio style by tools/product-pack):
 *
 * 1. its catalog ingredient id ("eggs", "hard_cheese", …);
 * 2. otherwise a keyword in its PL/UK name, for scanned or hand-typed products outside the catalog
 *    ("Udka z kurczaka" → chicken_fillet, "Lody waniliowe" → ice_cream);
 * 3. otherwise a generic picture of its aisle ("aisle_dairy_eggs", …).
 *
 * Each key also has an emoji, shown while the pack has no picture for that key.
 */
object ProductVisuals {

  /** Emoji per catalog ingredient. Unicode 13 or older, so they render on every supported Android. */
  private val ingredientEmoji: Map<String, String> = mapOf(
    // Dairy & eggs
    "eggs" to "🥚", "milk" to "🥛", "butter" to "🧈", "twarog" to "🧀", "cottage_cheese" to "🥣",
    "hard_cheese" to "🧀", "sour_cream" to "🥄", "cream_30" to "🥛", "yogurt" to "🥣", "kefir" to "🥛",
    "mozzarella" to "🧀", "parmesan" to "🧀", "feta_cheese" to "🧀", "cream_cheese" to "🧀",
    // Meat & fish
    "chicken_fillet" to "🍗", "minced_meat" to "🥩", "bacon_ham" to "🥓", "pork_loin" to "🥩",
    "beef_meat" to "🥩", "sausage" to "🌭", "salmon_fish" to "🐟", "tuna_canned" to "🐟",
    // Vegetables
    "potatoes" to "🥔", "onion" to "🧅", "carrot" to "🥕", "tomatoes" to "🍅", "cucumber" to "🥒",
    "bell_pepper" to "🫑", "mushrooms" to "🍄", "beetroot" to "🍠", "cabbage" to "🥬", "sauerkraut" to "🥬",
    "pickles" to "🥒", "garlic" to "🧄", "chili_pepper" to "🌶️", "herbs" to "🌿", "zucchini" to "🥒",
    "broccoli" to "🥦", "cauliflower" to "🥦", "lettuce" to "🥬", "spinach" to "🥬", "radish" to "🌱",
    "corn" to "🌽", "ginger" to "🌿", "pumpkin" to "🎃",
    // Fruit
    "avocado" to "🥑", "banana" to "🍌", "apples" to "🍎", "pear" to "🍐", "lemon" to "🍋", "lime" to "🍋",
    "orange" to "🍊", "mandarin" to "🍊", "berries" to "🍓", "grapes" to "🍇", "peach" to "🍑",
    "plum" to "🍑", "kiwi" to "🥝", "pineapple" to "🍍", "watermelon" to "🍉",
    // Grains, pasta & bakery
    "oatmeal" to "🥣", "buckwheat" to "🌾", "rice" to "🍚", "pasta" to "🍝", "flour" to "🌾", "bread" to "🍞",
    "rolls" to "🥖", "pierogi_frozen" to "🥟", "breadcrumbs" to "🍞", "tortilla" to "🫓",
    "rice_noodles" to "🍜", "gnocchi" to "🥟", "cornmeal" to "🌽",
    // Pantry, oils & sauces
    "oil" to "🌻", "salt" to "🧂", "black_pepper" to "🧂", "sugar" to "🍬", "honey" to "🍯",
    "tomato_passata" to "🥫", "tomato_paste" to "🥫", "canned_tomatoes" to "🥫", "canned_beans" to "🥫", "chickpeas" to "🥫",
    "soy_sauce" to "🍶", "coconut_milk" to "🥥", "pesto" to "🌿", "olives" to "🫒", "zurek_starter" to "🍶",
    "sesame" to "🌾", "walnuts" to "🌰", "curry_paste_spice" to "🍛", "cocoa" to "🍫", "ketchup" to "🍅",
    "mayo" to "🧴", "mustard" to "🧴",
    // Drinks
    "coffee" to "☕", "tea" to "🍵", "water" to "💧", "juice" to "🧃",
    // Wider shop assortment (ExtendedCatalog)
    "burger_buns" to "🍔", "hotdog_buns" to "🌭", "garlic_sauce" to "🧄", "burger_sauce" to "🍔",
    "bbq_sauce" to "🍖", "cheddar" to "🧀", "burger_patties" to "🥩", "almond_milk" to "🥛",
    "oat_milk" to "🥛",
    // GRAINS_BAKERY
    "brioche_buns" to "🥐", "croissant" to "🥐", "baguette" to "🥖", "garlic_baguette" to "🥖", "ciabatta" to "🍞",
    "pita_bread" to "🫓", "graham_rolls" to "🥖", "rye_bread" to "🍞", "sourdough_bread" to "🍞",
    "sweet_bun" to "🧁", "paczek_donut" to "🍩", "puff_pastry" to "🥐", "pizza_dough" to "🍕",
    "filo_dough" to "🥟", "croutons" to "🍞", "rice_cakes" to "🍘", "crispbread" to "🍘",
    "couscous" to "🌾", "bulgur" to "🌾", "pearl_barley" to "🌾", "millet_groats" to "🌾",
    "semolina" to "🌾", "quinoa" to "🌾", "lentils_red" to "🫘", "lentils_green" to "🫘",
    "salo" to "🥓", "lard" to "🧈", "lavash" to "🫓", "rhubarb" to "🌿", "kohlrabi" to "🥬", "arugula" to "🥬", "tortellini" to "🥟",
    "sprats_in_oil" to "🐟", "red_caviar" to "🐟", "cranberries" to "🍒", "cranberry_sauce" to "🍒", "jelly_powder" to "🍮", "wheat_grain" to "🌾",
    "nori" to "🌿", "miso_paste" to "🥣", "tofu" to "🫘", "beef_tripe" to "🥩", "cod_liver" to "🐟", "squid" to "🦑", "kale" to "🥬",
    "dry_peas" to "🫛", "dry_beans" to "🫘", "lasagna_sheets" to "🍝", "tagliatelle" to "🍝", "fusilli" to "🍝",
    "egg_noodles" to "🍜", "ramen_noodles" to "🍜", "instant_soup" to "🍜", "wholewheat_flour" to "🌾", "rye_flour" to "🌾",
    "potato_starch" to "🥔", "cornstarch" to "🌽", "corn_tortilla" to "🫓", "bagel_roll" to "🥯",
    "bread_rusks" to "🍘",
    // PANTRY_SPICES
    "cheese_sauce" to "🧀", "tartar_sauce" to "🥄", "sweet_chili_sauce" to "🌶️", "sriracha_sauce" to "🌶️",
    "teriyaki_sauce" to "🍶", "worcestershire_sauce" to "🍶", "oyster_sauce" to "🍶", "caesar_dressing" to "🥗",
    "thousand_island_sauce" to "🥄", "kebab_sauce" to "🌯", "remoulade_sauce" to "🥄", "french_mustard" to "🍯",
    "dijon_mustard" to "🍯", "honey_mustard" to "🍯", "horseradish" to "🌿", "adjika" to "🌶️",
    "sun_dried_tomatoes" to "🍅", "capers" to "🫒", "pickled_jalapenos" to "🌶️", "marinated_mushrooms" to "🍄",
    "pickled_bell_pepper" to "🫑", "canned_green_peas" to "🫛", "baked_beans" to "🫘", "hummus" to "🧆",
    "peanut_butter" to "🥜", "chocolate_hazelnut_spread" to "🍫", "strawberry_jam" to "🍓", "raspberry_jam" to "🍓",
    "plum_butter" to "🍑", "maple_syrup" to "🍯", "apple_cider_vinegar" to "🍏", "balsamic_vinegar" to "🍇",
    "spirit_vinegar" to "🍶", "rice_vinegar" to "🍶", "coconut_oil" to "🥥", "sesame_oil" to "🌾",
    "linseed_oil" to "🌿", "baking_powder" to "🧁", "baking_soda" to "🧂", "dry_yeast" to "🍞",
    "vanilla_sugar" to "🍬", "powdered_sugar" to "🍬", "brown_sugar" to "🍬", "cane_sugar" to "🍬",
    "sweetener_erythritol" to "🍬", "gelatin" to "🍮", "agar_agar" to "🍮", "citric_acid" to "🍋",
    "poppy_seeds" to "🫘", "coconut_flakes" to "🥥", "almonds" to "🌰", "cashews" to "🌰",
    "pistachios" to "🌰", "hazelnuts" to "🌰", "peanuts_raw" to "🥜", "pumpkin_seeds" to "🎃",
    "sunflower_seeds" to "🌻", "chia_seeds" to "🌱", "flaxseed" to "🌱", "raisins" to "🍇",
    "dried_dates" to "🌴", "prunes" to "🍑", "dried_apricots" to "🍑", "dried_cranberries" to "🍒",
    "dried_apples" to "🍎", "dried_pears" to "🍐", "granola" to "🥣",
    "paprika_sweet" to "🧂", "paprika_smoked" to "🧂", "paprika_hot" to "🌶️", "turmeric" to "🟡",
    "cumin" to "🧂", "coriander_seed" to "🌿", "granulated_garlic" to "🧄", "dried_onion" to "🧅",
    "dried_oregano" to "🌿", "dried_basil" to "🌿", "thyme_dried" to "🌿", "rosemary_dried" to "🌿",
    "marjoram" to "🌿", "herbes_de_provence" to "🌿", "bay_leaf" to "🍃", "allspice" to "🧂",
    "cinnamon" to "🧂", "cloves_spice" to "🧂", "nutmeg" to "🧂", "ground_ginger" to "🧂",
    "cardamom" to "🧂", "chicken_seasoning" to "🧂", "grill_seasoning" to "🧂", "gyros_seasoning" to "🧂",
    "fish_seasoning" to "🧂", "stock_cubes" to "🍲", "chicken_stock" to "🍲",
    // DAIRY_EGGS (ExtendedCatalog)
    "maasdam_cheese" to "🧀", "radamer_cheese" to "🧀", "smoked_cheese" to "🧀", "mozzarella_grated" to "🧀",
    "mozzarella_mini" to "🧀", "burrata_cheese" to "🧀", "mascarpone" to "🧀", "ricotta_cheese" to "🧀",
    "brie_cheese" to "🧀", "camembert_cheese" to "🧀", "blue_cheese" to "🧀", "halloumi_cheese" to "🧀",
    "processed_cheese" to "🧀", "goat_cheese" to "🧀", "lactose_free_milk" to "🥛", "condensed_milk" to "🥫",
    "kajmak_spread" to "🍯", "cream_12" to "🥛", "cream_18" to "🥛", "spray_whipped_cream" to "🥫",
    "ayran_drink" to "🥛", "skyr_fruit" to "🥣", "fruit_yogurt" to "🍓", "drinking_yogurt" to "🥛",
    "protein_pudding" to "🍮", "chocolate_dessert" to "🍫", "curd_snack" to "🧀", "margarine" to "🧈",
    "clarified_butter" to "🧈", "fresh_yeast" to "🍞", "quail_eggs" to "🥚", "soy_milk" to "🥛",
    "coconut_barista_drink" to "🥥", "rice_drink" to "🍚", "tofu_smoked" to "🫘",
    // MEAT_FISH (ExtendedCatalog)
    "chicken_drumsticks" to "🍗", "chicken_thighs" to "🍗", "chicken_wings" to "🍗", "whole_chicken" to "🍗",
    "chicken_hearts" to "🍗", "chicken_liver" to "🍗", "turkey_breast_fillet" to "🍗", "minced_turkey" to "🥩",
    "duck_breast" to "🦆", "pork_neck" to "🥩", "pork_shoulder" to "🥩", "pork_ribs" to "🍖",
    "pork_tenderloin" to "🥩", "pork_knuckle" to "🍖", "veal_meat" to "🥩", "lamb_meat" to "🥩",
    "raw_bacon" to "🥓", "smoked_bacon_slices" to "🥓", "pork_ham_cooked" to "🥩", "poultry_ham" to "🍗",
    "poledwica_sopocka" to "🥩", "salami_sliced" to "🍖", "pepperoni_sliced" to "🍕", "chorizo_sausage" to "🌶️",
    "prosciutto_ham" to "🍖", "kabanosy_sausage" to "🌭", "frankfurters_thin" to "🌭", "silesian_sausage" to "🌭",
    "white_sausage" to "🌭", "krakowska_sausage" to "🍖", "blood_sausage" to "🍖", "pate_liver" to "🥫",
    "herring_fish" to "🐟", "smoked_mackerel" to "🐟", "smoked_salmon" to "🐟", "fresh_salmon" to "🐟",
    "pollock_fillet" to "🐟", "trout_fish" to "🐟", "mackerel_fresh" to "🐟", "carp_fish" to "🐟", "halibut_fish" to "🐟",
    "canned_sardines" to "🐟", "canned_sprats_tomato" to "🐟", "canned_mackerel" to "🐟", "crab_sticks" to "🦀",
    "shrimp_seafood" to "🦐", "seafood_mix" to "🦪",
    // FROZEN (ExtendedCatalog)
    "frozen_fries" to "🍟", "frozen_fries_crinkle" to "🍟", "potato_wedges" to "🥔", "pelmeni_dumplings" to "🥟",
    "uszka_mushroom" to "🥟", "pyzy_dumplings" to "🥟", "frozen_pizza" to "🍕", "zapiekanka_frozen" to "🥖",
    "fish_fingers" to "🐟", "chicken_nuggets" to "🍗", "cordon_bleu_frozen" to "🍗", "frozen_spinach" to "🥬",
    "frozen_broccoli" to "🥦", "frozen_cauliflower" to "🥦", "frozen_green_beans" to "🫛", "frozen_green_peas" to "🫛",
    "frozen_soup_vegetables" to "🥕", "frozen_stir_fry_vegetables" to "🥘", "frozen_strawberries" to "🍓", "frozen_raspberries" to "🍓",
    "frozen_cherries" to "🍒", "frozen_forest_berries" to "🫐", "vanilla_ice_cream" to "🍨", "ice_cream_cones" to "🍦",
    // VEG_FRUIT (ExtendedCatalog)
    "sweet_potato" to "🍠", "cherry_tomatoes" to "🍅", "shallots" to "🧅", "spring_onion" to "🧅", "leek_vegetable" to "🥬",
    "celery_stalk" to "🥬", "celeriac" to "🥔", "parsley_root" to "🥕", "parsnip_root" to "🥕",
    "eggplant_vegetable" to "🍆", "squash_pattypan" to "🥒", "asparagus_vegetable" to "🥬", "green_beans_fresh" to "🫛",
    "brussels_sprouts" to "🥬", "red_cabbage" to "🥬", "savoy_cabbage" to "🥬", "romaine_lettuce" to "🥬",
    "salad_mix" to "🥗", "pickled_gherkins" to "🥒", "fresh_basil_plant" to "🌿", "fresh_cilantro" to "🌿",
    "fresh_mint" to "🌿", "brown_champignons" to "🍄", "oyster_mushrooms" to "🍄", "chanterelle_mushrooms" to "🍄",
    "dried_forest_mushrooms" to "🍄", "fennel_bulb" to "🥬", "artichoke_vegetable" to "🥬", "mango_fruit" to "🥭",
    "pomegranate_fruit" to "🍎", "grapefruit_fruit" to "🍊", "pomelo_fruit" to "🍊", "apricot_fresh" to "🍑",
    "sweet_cherries" to "🍒", "sour_cherries" to "🍒", "blackberries_fresh" to "🫐", "currants_fruit" to "🍇",
    "papaya_fruit" to "🥭", "persimmon_fruit" to "🍊", "figs_fresh" to "🍐", "green_grapes" to "🍇",
    "red_grapes" to "🍇", "sorrel" to "🌿", "beet_greens" to "🥬", "chinese_cabbage" to "🥬",
    // SWEETS_SNACKS (ExtendedCatalog)
    "milk_chocolate" to "🍫", "dark_chocolate" to "🍫", "white_chocolate" to "🍫", "chocolate_with_nuts" to "🍫",
    "chocolate_bar_snack" to "🍫", "protein_bar" to "🍫", "muesli_bar" to "🍫", "chocolate_wafers" to "🍫",
    "butter_biscuits" to "🍪", "lady_fingers" to "🍪", "chocolate_chip_cookies" to "🍪", "sandwich_cookies" to "🍪", "jaffa_cakes" to "🍪",
    "gingerbread_cookies" to "🍪", "ptasie_mleczko" to "🍬", "pralines_boxed" to "🍬", "gummy_bears" to "🍬",
    "marshmallows_sweet" to "🍬", "hard_candies" to "🍬", "chewing_gum" to "🍬", "halva_sweet" to "🍬",
    "sesame_snaps" to "🍬", "potato_chips_salted" to "🍟", "potato_chips_paprika" to "🍟", "tortilla_chips" to "🌽",
    "corn_puffs" to "🌽", "popcorn_snack" to "🍿", "salted_sticks" to "🥨", "pretzels_snack" to "🥨",
    "rice_crisps" to "🍘", "crackers" to "🍘", "roasted_peanuts_salted" to "🥜",
    // DRINKS (ExtendedCatalog)
    "water_5l" to "💧", "cola_drink" to "🥤", "cola_zero" to "🥤", "orange_soda" to "🍊",
    "lemon_lime_soda" to "🥤", "tonic_water" to "🥤", "iced_tea_drink" to "🧊", "tomato_juice" to "🍅",
    "grapefruit_juice" to "🍊", "multivitamin_juice" to "🧃", "blackcurrant_nectar" to "🧃", "kids_fruit_drink" to "🧃",
    "smoothie_drink" to "🧃", "energy_drink" to "⚡", "isotonic_drink" to "🥤", "whole_bean_coffee" to "☕",
    "coffee_capsules" to "☕", "grain_coffee" to "☕", "earl_grey_tea" to "🍵", "fruit_tea" to "🍵",
    "herbal_tea" to "🍵", "yerba_mate" to "🧉", "hot_chocolate_drink" to "🍫", "kvass_drink" to "🍺",
    "non_alcoholic_beer" to "🍺",
    // HOUSEHOLD (ExtendedCatalog)
    "toilet_paper" to "🧻", "moist_toilet_paper" to "🧻", "paper_towels" to "🧻", "facial_tissues" to "🧻",
    "wet_wipes" to "🧻", "table_napkins" to "🧻", "aluminum_foil" to "🧻", "baking_parchment" to "🧻",
    "cling_wrap" to "🧻", "roasting_sleeve" to "🧻", "food_storage_bags" to "🧻", "ice_cube_bags" to "🧊",
    "trash_bags_35l" to "🗑️", "trash_bags_60l" to "🗑️", "dish_soap" to "🧴", "dishwasher_tablets" to "🧴",
    "dishwasher_salt" to "🧴", "dishwasher_rinse_aid" to "🧴", "kitchen_sponges" to "🧽", "cleaning_cloths" to "🧽",
    "laundry_capsules" to "🧴", "laundry_liquid" to "🧴", "washing_powder" to "🧴", "fabric_softener" to "🧴",
    "stain_remover" to "🧴", "colour_catcher_sheets" to "🧴", "toilet_cleaner_gel" to "🧴", "toilet_rim_block" to "🧴",
    "bathroom_cleaner" to "🧴", "glass_cleaner" to "🧴", "floor_cleaner" to "🧴", "all_purpose_cleaner" to "🧴",
    "hand_soap_liquid" to "🧴", "bar_soap" to "🧼", "shower_gel" to "🧴", "shampoo_bottle" to "🧴",
    "hair_conditioner" to "🧴", "deodorant_stick" to "🧴", "toothpaste_tube" to "🧴", "toothbrush_item" to "🪥",
    "mouthwash" to "🧴", "cotton_pads" to "🧴", "cotton_buds" to "🧴", "shaving_foam" to "🪒",
    "diapers_pack" to "🧴", "sanitary_pads" to "🧴", "cat_wet_food" to "🐱", "cat_dry_food" to "🐱",
    "cat_litter" to "🐱", "dog_food" to "🐶", "batteries_aa" to "🔋", "tealights_matches" to "🕯️"
  )

  /** Products the catalog does not have, recognised only by keyword. */
  private val conceptEmoji: Map<String, String> = mapOf(
    "ice_cream" to "🍨", "pudding" to "🍮", "chocolate" to "🍫", "cookies" to "🍪", "candy" to "🍬",
    "cake" to "🍰", "croissant" to "🥐", "spices" to "🧂", "soda" to "🥤", "beer" to "🍺", "wine" to "🍷",
    "pizza" to "🍕", "chips" to "🍟", "shrimp" to "🦐", "root_vegetables" to "🥕", "dried_fruit" to "🍇",
    "coconut" to "🥥", "nuts" to "🌰", "groats" to "🌾", "vinegar" to "🍶", "green_peas" to "🥫",
    "lentils" to "🥫", "sauce_jar" to "🥫", "canned_goods" to "🥫"
  )

  private fun aisleKey(aisle: AisleCategory) = "aisle_${aisle.id}"

  private val aisleEmoji: Map<String, String> = mapOf(
    aisleKey(AisleCategory.VEG_FRUIT) to "🥬",
    aisleKey(AisleCategory.MEAT_FISH) to "🥩",
    aisleKey(AisleCategory.DAIRY_EGGS) to "🥛",
    aisleKey(AisleCategory.GRAINS_BAKERY) to "🌾",
    aisleKey(AisleCategory.PANTRY_SPICES) to "🥫",
    aisleKey(AisleCategory.FROZEN) to "🧊",
    aisleKey(AisleCategory.SWEETS_SNACKS) to "🍫",
    aisleKey(AisleCategory.DRINKS) to "🥤",
    aisleKey(AisleCategory.HOUSEHOLD) to "🧽"
  )

  /**
   * Keyword rules for names that did not resolve to a catalog ingredient. A keyword matches the
   * start of any word in the name; a leading '=' means the whole word must match; a keyword with a
   * space matches that phrase. Earlier rules win, so specific products come before generic words
   * such as "ser" or "sos".
   */
  private val keywordRules: List<Pair<String, List<String>>> = listOf(
    // Compound products first: "sos czosnkowy" is a sauce, not garlic, and "napój owsiany" is not milk
    "garlic_sauce" to listOf("sos czosnkowy", "czosnkowy sos", "часниковий соус", "соус часников"),
    "burger_sauce" to listOf("sos do burger", "sos burger", "бургерний соус", "соус бургер"),
    "bbq_sauce" to listOf("sos bbq", "=bbq", "barbecue", "barbeque", "барбекю"),
    "burger_patties" to listOf("burgery wołow", "burger wołow", "kotlety do burger", "котлети для бургер"),
    "burger_buns" to listOf("bułki do burger", "bułki burgerow", "bułki hamburger", "булочки для бургер"),
    "red_caviar" to listOf("kawior łosos", "kawior z łosos", "ikra łosos", "червона ікра", "червоної ікри", "ікра лосос"),
    "sprats_in_oil" to listOf("szproty w olej", "szprotki w olej", "szprot w olej", "шпроти в олії"),
    "cranberry_sauce" to listOf("żurawina do", "konfitura żurawin", "журавлиний соус", "соус журавлин"),
    "dried_cranberries" to listOf("żurawina suszon", "suszona żurawin", "сушена журавлин"),
    "cranberries" to listOf("żurawin", "zurawin", "журавлин"),
    "jelly_powder" to listOf("galaretk", "желе"),
    "wheat_grain" to listOf("pszenica", "pszenicy", "пшениця", "пшениці"),
    "salo" to listOf("słonin", "slonin", "=сало", "=сала"),
    "lard" to listOf("smalec", "smalc", "смалец", "смальц"),
    "rhubarb" to listOf("rabarbar", "ревін", "ревен"),
    "kohlrabi" to listOf("kalarep", "кольрабі"),
    "tortellini" to listOf("tortellin", "тортелін"),
    "cod_liver" to listOf("wątróbka z dorsz", "wątróbki z dorsz", "wątroba dorsz", "печінка тріски", "печінку тріски", "печінки тріски"),
    "squid" to listOf("kalmar", "кальмар"),
    "miso_paste" to listOf("pasta miso", "=miso", "=місо"),
    "nori" to listOf("=nori", "=норі"),
    "tofu_smoked" to listOf("tofu wędz", "копчений тофу", "тофу копчен"),
    "tofu" to listOf("=tofu", "=тофу"),
    "beef_tripe" to listOf("=flaki", "=flaków", "рубець", "рубця"),
    "kale" to listOf("jarmuż", "jarmuz", "=кейл", "капуста кейл"),
    "hotdog_buns" to listOf("bułki do hot", "bułki hot dog", "булочки для хот"),
    "cheddar" to listOf("cheddar", "чедер", "чеддер"),
    "almond_milk" to listOf("napój migdałowy", "mleko migdałowe", "мигдальне молоко", "мигдалеве молоко"),
    "oat_milk" to listOf("napój owsiany", "mleko owsiane", "вівсяне молоко"),
    // Sweets & bakery first: "przyprawa do pizzy", "herbatniki", "ciasto" must not fall into other rules
    "ice_cream" to listOf("lody", "морозив"),
    "pudding" to listOf("deser", "budyń", "pudding", "пудинг", "десерт"),
    "cocoa" to listOf("kakao", "какао"),
    "chocolate" to listOf("czekolad", "шоколад", "nutell", "baton"),
    "cookies" to listOf("ciastk", "herbatnik", "печив", "wafl", "вафл", "krakers", "крекер"),
    "candy" to listOf("cukierk", "цукерк", "żelk", "жуйк"),
    "sugar" to listOf("cukier", "цукор"),
    "cake" to listOf("ciasto", "=tort", "торт", "sernik", "babk", "пиріг", "пиріж"),
    "croissant" to listOf("rogal", "croissant", "круасан", "drożdżówk"),
    // Spices
    "salt" to listOf("=sól", "=sol", "сіль"),
    "black_pepper" to listOf("pieprz", "перець чорн", "чорний перець"),
    "spices" to listOf("przypraw", "приправ", "спеці", "kmin", "oregano", "bazyli", "базилік", "papryka słodka", "papryka ostra"),
    // Drinks
    "coffee" to listOf("=kawa", "=kawy", "espresso", "cappuccino", "=кава", "=кави", "капучино"),
    "tea" to listOf("herbat", "=чай", "чаю", "matcha"),
    "juice" to listOf("=sok", "=soki", "=сік", "=соки", "=nektar", "=нектар", "smoothie", "смузі"),
    "soda" to listOf("cola", "кола", "napój gazowany", "lemoniad", "лимонад", "oranżad", "izotonik", "energetyk", "напій"),
    "water" to listOf("woda", "wody", "вода", "води"),
    "beer" to listOf("=piwo", "=piwa", "=пиво"),
    "wine" to listOf("=wino", "=wina", "=вино"),
    // Ready food
    "pizza" to listOf("pizz", "піц"),
    "chips" to listOf("chips", "чипс", "frytk", "=фрі"),
    "pierogi_frozen" to listOf("pierog", "варени", "pielmen", "пельмен", "uszk"),
    "gnocchi" to listOf("kopytk", "gnocchi", "ньок"),
    // Fish & meat
    "shrimp" to listOf("krewet", "кревет", "owoce morza", "морепродукт"),
    "tuna_canned" to listOf("tuńczyk", "tunczyk", "тунець"),
    "salmon_fish" to listOf("ryb", "риб", "łoso", "лосос", "dorsz", "тріск", "makrel", "скумбрі", "śledź", "śledzi", "оселед", "pstrąg", "форел", "mintaj", "минтай", "sardyn", "сардин"),
    "chicken_fillet" to listOf("kurcz", "drob", "drób", "indyk", "udk", "skrzydeł", "skrzydełk", "=курка", "=курки", "куряч", "курчат", "курин", "індич", "гомілк", "крильц", "стегн"),
    "bacon_ham" to listOf("boczek", "boczk", "бекон", "szynk", "шинк", "polędwic", "салям", "salami", "грудинк"),
    "sausage" to listOf("kiełbas", "kielbas", "parów", "kabanos", "ковбас", "сосис", "сардель", "hot dog", "хот-дог"),
    "minced_meat" to listOf("фарш", "mielon"),
    "pork_loin" to listOf("schab", "wieprz", "свинин", "karków", "łopatk", "żeberk", "ребр"),
    "beef_meat" to listOf("wołow", "wolow", "яловичин", "stek", "стейк", "telęc", "теляч", "baranin", "баранин", "mięs", "м'яс", "мяс"),
    // Dairy & eggs: soft cheeses and creams before the generic "ser", "сир", "śmietan"
    "cream_cheese" to listOf("serek śmietankowy", "serek kremowy", "almette", "philadelphia", "крем-сир", "крем сир", "вершковий сир"),
    "cottage_cheese" to listOf("serek wiejski", "serek ziarnisty", "зернистий сир"),
    "butter" to listOf("masło", "maslo", "=масло", "margaryn", "маргарин"),
    "eggs" to listOf("jaj", "jajk", "яйц", "яєць", "яйце"),
    "yogurt" to listOf("jogurt", "йогурт", "skyr"),
    "granola" to listOf("granol", "грано", "musli", "müsli", "мюслі"),
    "oatmeal" to listOf("owsian", "płatki", "platki", "вівсян", "пластівц"),
    "coconut_milk" to listOf("mleko kokosowe", "mleczko kokosowe", "кокосове молоко"),
    "milk" to listOf("mlek", "mleko", "молок", "napój owsiany", "napój sojowy"),
    "kefir" to listOf("kefir", "кефір", "maślank", "маслянк", "ряжанк"),
    "cream_30" to listOf("śmietank", "smietank", "kremówk", "вершк"),
    "sour_cream" to listOf("śmietan", "smietan", "сметан"),
    "twarog" to listOf("twaróg", "twarog", "twarożek", "сир кисломолочн", "кисломолочний сир"),
    "mozzarella" to listOf("mozzarel", "моцарел"),
    "parmesan" to listOf("parmezan", "пармезан", "=grana"),
    "feta_cheese" to listOf("feta", "фета", "brynz", "бринз"),
    "hard_cheese" to listOf("ser", "сир", "gouda", "гауда", "camembert", "brie"),
    // Vegetables
    "potatoes" to listOf("ziemniak", "kartofl", "картопл", "батат", "batat"),
    "onion" to listOf("cebul", "цибул", "=por", "порей"),
    "root_vegetables" to listOf("seler", "селер", "pietruszka korzeń", "korzeń pietruszki", "пастернак"),
    "carrot" to listOf("marchew", "marchw", "морк"),
    "ketchup" to listOf("ketchup", "кетчуп"),
    "tomato_paste" to listOf("koncentrat pomid", "томатна паста", "томатної пасти"),
    "tomato_passata" to listOf("passat", "пасат", "przecier"),
    "tomatoes" to listOf("pomidor", "помідор", "томат"),
    "pickles" to listOf("ogórki kiszone", "ogórek kiszony", "ogórki konserwowe", "квашені огірки", "мариновані огірки", "солоні огірки"),
    "zucchini" to listOf("cukini", "цукіні", "kabacz", "кабач"),
    "cucumber" to listOf("ogór", "ogor", "огір"),
    "bell_pepper" to listOf("papryk", "болгарськ", "=перець"),
    "chili_pepper" to listOf("chili", "чилі", "jalapeñ", "халапеньо"),
    "mushrooms" to listOf("pieczark", "grzyb", "печериц", "гриб", "шампін", "boczniak", "гливи"),
    "broccoli" to listOf("brokuł", "brokul", "броколі"),
    "cauliflower" to listOf("kalafior", "цвітна"),
    "sauerkraut" to listOf("kapusta kiszona", "квашена капуста"),
    "chinese_cabbage" to listOf("pekińsk", "pekinsk", "pekink", "пекінськ", "пекінк"),
    "cabbage" to listOf("kapust", "капуст"),
    "arugula" to listOf("rukol", "рукол", "rokiet"),
    "lettuce" to listOf("sałat", "salat", "салат", "roszponk"),
    "spinach" to listOf("szpinak", "шпинат"),
    "sorrel" to listOf("szczaw", "щавел"),
    "beet_greens" to listOf("botwin", "бурячинн"),
    "garlic" to listOf("czosn", "часник"),
    "cornmeal" to listOf("polent", "полент", "kasza kukurydziana"),
    "corn" to listOf("kukurydz", "кукурудз"),
    "pumpkin" to listOf("dyni", "dynia", "гарбуз"),
    "beetroot" to listOf("burak", "буряк", "бурак"),
    // Fruit
    "avocado" to listOf("awokado", "avocado", "авокадо"),
    "banana" to listOf("banan", "банан"),
    "apples" to listOf("jabłk", "jablk", "яблук", "яблуч"),
    "pear" to listOf("grusz", "груш"),
    "lime" to listOf("limonk", "лайм"),
    "lemon" to listOf("cytryn", "лимон"),
    "mandarin" to listOf("mandaryn", "мандарин", "klementyn"),
    "orange" to listOf("pomarańcz", "pomarancz", "апельсин", "грейпфрут", "grejpfrut"),
    "berries" to listOf("truskaw", "полуниц", "malin", "малин", "borów", "borow", "лохин", "ягід", "ягод", "jagod", "porzeczk", "смородин", "wiśni", "вишн", "czereśn", "черешн"),
    "dried_fruit" to listOf("rodzynk", "родзинк", "ізюм", "suszon", "сушен", "курага", "чорнослив"),
    "grapes" to listOf("winogr", "виноград"),
    "plum" to listOf("śliwk", "сливи", "слива"),
    "peach" to listOf("brzoskw", "персик", "nektaryn", "нектарин", "morel", "абрикос"),
    "kiwi" to listOf("kiwi", "ківі"),
    "pineapple" to listOf("ananas", "ананас"),
    "watermelon" to listOf("arbuz", "кавун", "melon", "диня"),
    "coconut" to listOf("kokos", "кокос"),
    "olives" to listOf("oliwk", "оливк", "маслин"),
    "walnuts" to listOf("orzechy włoskie", "orzech włoski", "волоськ"),
    "nuts" to listOf("orzech", "горіх", "migdał", "мигдал", "pistacj", "фісташ", "nerkowc", "кешью", "arachid", "арахіс"),
    // Grains, pasta & bakery
    "rice_noodles" to listOf("makaron ryżowy", "noodl", "ramen", "рамен", "локшин", "udon", "удон", "zupka"),
    "rice" to listOf("ryż", "=ryz", "рис"),
    "pasta" to listOf("makaron", "spaghett", "макарон", "спагеті", "penne", "паста", "lasagn", "лазань", "tagliatel", "fusilli", "świderk"),
    "flour" to listOf("mąk", "борошн"),
    "buckwheat" to listOf("gryczan", "гречк", "гречан"),
    "groats" to listOf("kasz", "круп", "kuskus", "кускус", "bulgur", "булгур", "pęczak", "перлов", "jagla", "пшон"),
    "sesame" to listOf("sezam", "кунжут"),
    "lavash" to listOf("lawasz", "лаваш"),
    "tortilla" to listOf("tortill", "тортиль", "wrap", "=pita", "=піта"),
    "breadcrumbs" to listOf("bułka tarta", "сухар"),
    "rolls" to listOf("bułk", "bulk", "булк", "булочк", "kajzer", "bagiet", "багет", "grahamk", "bajgiel", "бейгл"),
    "bread" to listOf("chleb", "хліб", "tost", "тост", "pieczyw"),
    // Pantry
    "honey" to listOf("miód", "miod", "=мед", "медов"),
    "oil" to listOf("olej", "олі", "oliw", "оливков"),
    "soy_sauce" to listOf("sos sojowy", "соєв"),
    "vinegar" to listOf("ocet", "оцет"),
    "zurek_starter" to listOf("zakwas", "закваск"),
    "mayo" to listOf("majonez", "майонез"),
    "mustard" to listOf("musztard", "гірчиц", "chrzan", "хрін"),
    "chickpeas" to listOf("ciecierz", "=нут", "hummus", "хумус"),
    "dry_beans" to listOf("fasola sucha", "fasola jaś", "квасоля суха"),
    "canned_beans" to listOf("fasol", "квасол"),
    "green_peas" to listOf("groszek", "горош"),
    "lentils" to listOf("soczewic", "сочевиц"),
    "pesto" to listOf("pesto", "песто"),
    "curry_paste_spice" to listOf("curry", "карі", "каррі"),
    "sauce_jar" to listOf("sos", "соус"),
    "canned_goods" to listOf("konserw", "консерв", "puszk")
  )

  /** Every key that can be returned by [resolveKey]; the image pack must cover exactly these. */
  val allKeys: Set<String> get() = ingredientEmoji.keys + conceptEmoji.keys + aisleEmoji.keys

  /** Keys that are products outside the catalog (for tests and the pack generator). */
  val conceptKeys: Set<String> get() = conceptEmoji.keys

  val aisleKeys: Set<String> get() = aisleEmoji.keys

  val keywordTargets: Set<String> get() = keywordRules.map { it.first }.toSet()

  fun resolveKey(
    ingredientId: String?,
    namePl: String?,
    nameUk: String?,
    aisle: AisleCategory
  ): String =
    ingredientId?.takeIf { it in ingredientEmoji }
      ?: keyForName(namePl, nameUk)
      ?: aisleKey(aisle)

  /** Key for a free-text product name, or null when no keyword matches. */
  fun keyForName(vararg names: String?): String? {
    val words = names.filterNotNull().flatMap { tokenize(it) }
    if (words.isEmpty()) return null
    val phrase = words.joinToString(" ")
    for ((key, keywords) in keywordRules) {
      if (keywords.any { matches(it, words, phrase) }) return key
    }
    return null
  }

  fun emojiFor(key: String): String =
    ingredientEmoji[key] ?: conceptEmoji[key] ?: aisleEmoji[key] ?: "🛒"

  private fun matches(keyword: String, words: List<String>, phrase: String): Boolean = when {
    keyword.startsWith("=") -> words.any { it == keyword.substring(1) }
    ' ' in keyword -> phrase.contains(keyword)
    else -> words.any { it.startsWith(keyword) }
  }

  private fun tokenize(raw: String): List<String> =
    raw.lowercase()
      .replace('’', '\'')
      .replace('ʼ', '\'')
      .split(Regex("[^\\p{L}']+"))
      .filter { it.isNotBlank() }
}

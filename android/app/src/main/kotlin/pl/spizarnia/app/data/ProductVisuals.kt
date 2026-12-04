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
    "tomato_passata" to "🥫", "canned_tomatoes" to "🥫", "canned_beans" to "🥫", "chickpeas" to "🥫",
    "soy_sauce" to "🍶", "coconut_milk" to "🥥", "pesto" to "🌿", "olives" to "🫒", "zurek_starter" to "🍶",
    "sesame" to "🌾", "walnuts" to "🌰", "curry_paste_spice" to "🍛", "cocoa" to "🍫", "ketchup" to "🍅",
    "mayo" to "🧴", "mustard" to "🧴",
    // Drinks
    "coffee" to "☕", "tea" to "🍵", "water" to "💧", "juice" to "🧃",
    // Wider shop assortment (ExtendedCatalog)
    "burger_buns" to "🍔", "hotdog_buns" to "🌭", "garlic_sauce" to "🧄", "burger_sauce" to "🍔",
    "bbq_sauce" to "🍖", "cheddar" to "🧀", "burger_patties" to "🥩", "almond_milk" to "🥛",
    "oat_milk" to "🥛"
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
    "oatmeal" to listOf("owsian", "płatki", "platki", "вівсян", "пластівц", "musli", "müsli", "мюслі", "granol", "грано"),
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
    "tomato_passata" to listOf("passat", "пасат", "przecier", "koncentrat", "томатна паста"),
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
    "cabbage" to listOf("kapust", "капуст"),
    "lettuce" to listOf("sałat", "salat", "салат", "rukol", "рукол", "roszponk"),
    "spinach" to listOf("szpinak", "шпинат", "jarmuż", "кейл"),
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
    "tortilla" to listOf("tortill", "тортиль", "лаваш", "wrap", "=pita", "=піта"),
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

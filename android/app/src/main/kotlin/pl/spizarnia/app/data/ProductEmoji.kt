package pl.spizarnia.app.data

import pl.spizarnia.app.model.AisleCategory

/**
 * Picks an emoji for a pantry / shopping product so lists can be scanned by eye.
 *
 * Order: canonical ingredient id → keywords in the PL/UK name (for scanned or hand-typed
 * products that are not in the catalog) → the product's aisle.
 *
 * Only emoji from Unicode 13 or older are used, so they render on every supported
 * Android version (Compose ships EmojiCompat for the older ones).
 */
object ProductEmoji {

  private val byIngredientId: Map<String, String> = mapOf(
    // Dairy & eggs
    "eggs" to "🥚",
    "milk" to "🥛",
    "butter" to "🧈",
    "twarog" to "🧀",
    "cottage_cheese" to "🥣",
    "hard_cheese" to "🧀",
    "sour_cream" to "🥄",
    "cream_30" to "🥛",
    "yogurt" to "🥣",
    "kefir" to "🥛",
    "mozzarella" to "🧀",
    "parmesan" to "🧀",
    "feta_cheese" to "🧀",
    "cream_cheese" to "🧀",

    // Meat & fish
    "chicken_fillet" to "🍗",
    "minced_meat" to "🥩",
    "bacon_ham" to "🥓",
    "pork_loin" to "🥩",
    "beef_meat" to "🥩",
    "sausage" to "🌭",
    "salmon_fish" to "🐟",
    "tuna_canned" to "🐟",

    // Vegetables
    "potatoes" to "🥔",
    "onion" to "🧅",
    "carrot" to "🥕",
    "tomatoes" to "🍅",
    "cucumber" to "🥒",
    "bell_pepper" to "🫑",
    "mushrooms" to "🍄",
    "beetroot" to "🍠",
    "cabbage" to "🥬",
    "sauerkraut" to "🥬",
    "pickles" to "🥒",
    "garlic" to "🧄",
    "chili_pepper" to "🌶️",
    "herbs" to "🌿",
    "zucchini" to "🥒",
    "broccoli" to "🥦",
    "cauliflower" to "🥦",
    "lettuce" to "🥬",
    "spinach" to "🥬",
    "radish" to "🌱",
    "corn" to "🌽",
    "ginger" to "🌿",
    "pumpkin" to "🎃",

    // Fruit
    "avocado" to "🥑",
    "banana" to "🍌",
    "apples" to "🍎",
    "pear" to "🍐",
    "lemon" to "🍋",
    "lime" to "🍋",
    "orange" to "🍊",
    "mandarin" to "🍊",
    "berries" to "🍓",
    "grapes" to "🍇",
    "peach" to "🍑",
    "plum" to "🍑",
    "kiwi" to "🥝",
    "pineapple" to "🍍",
    "watermelon" to "🍉",

    // Grains, pasta & bakery
    "oatmeal" to "🥣",
    "buckwheat" to "🌾",
    "rice" to "🍚",
    "pasta" to "🍝",
    "flour" to "🌾",
    "bread" to "🍞",
    "rolls" to "🥖",
    "pierogi_frozen" to "🥟",
    "breadcrumbs" to "🍞",
    "tortilla" to "🫓",
    "rice_noodles" to "🍜",
    "gnocchi" to "🥟",
    "cornmeal" to "🌽",

    // Pantry, oils & sauces
    "oil" to "🌻",
    "salt" to "🧂",
    "black_pepper" to "🧂",
    "sugar" to "🍬",
    "honey" to "🍯",
    "tomato_passata" to "🥫",
    "canned_tomatoes" to "🥫",
    "canned_beans" to "🥫",
    "chickpeas" to "🥫",
    "soy_sauce" to "🍶",
    "coconut_milk" to "🥥",
    "pesto" to "🌿",
    "olives" to "🫒",
    "zurek_starter" to "🍶",
    "sesame" to "🌾",
    "walnuts" to "🌰",
    "curry_paste_spice" to "🍛",
    "cocoa" to "🍫",
    "ketchup" to "🍅",
    "mayo" to "🧴",
    "mustard" to "🧴",

    // Drinks
    "coffee" to "☕",
    "tea" to "🍵",
    "water" to "💧",
    "juice" to "🧃"
  )

  /**
   * Keyword rules for names that did not resolve to a catalog ingredient. A keyword matches the
   * start of any word in the name; a leading '=' means the whole word must match. Earlier rules
   * win, so specific products come before generic words such as "ser" or "sos".
   */
  private val keywordRules: List<Pair<String, List<String>>> = listOf(
    "🍨" to listOf("lody", "морозив"),
    "🍮" to listOf("deser", "budyń", "pudding", "пудинг", "десерт"),
    "🍫" to listOf("czekolad", "шоколад", "kakao", "какао", "nutell", "baton"),
    "🍪" to listOf("ciastk", "herbatnik", "печив", "wafl", "вафл", "krakers", "крекер"),
    "🍬" to listOf("cukierk", "цукерк", "żelk", "жуйк", "cukier", "цукор"),
    "🍰" to listOf("ciasto", "=tort", "торт", "sernik", "babk", "пиріг", "пиріж"),
    "🥐" to listOf("rogal", "croissant", "круасан", "drożdżówk"),
    "🧂" to listOf("=sól", "=sol", "сіль", "pieprz", "перець чорн", "чорний перець", "przypraw", "приправ", "спеці", "kmin", "oregano", "bazyli", "базилік", "papryka słodka", "papryka ostra"),
    "☕" to listOf("=kawa", "=kawy", "espresso", "cappuccino", "=кава", "=кави", "капучино"),
    "🍵" to listOf("herbat", "=чай", "чаю", "matcha"),
    "🧃" to listOf("=sok", "=soki", "=сік", "=соки", "=nektar", "=нектар", "smoothie", "смузі"),
    "🥤" to listOf("cola", "кола", "napój", "napoj", "напій", "lemoniad", "лимонад", "oranżad", "izotonik", "energetyk"),
    "💧" to listOf("woda", "wody", "вода", "води"),
    "🍺" to listOf("=piwo", "=piwa", "=пиво"),
    "🍷" to listOf("=wino", "=wina", "=вино"),
    "🍕" to listOf("pizz", "піц"),
    "🍟" to listOf("chips", "чипс", "frytk", "=фрі"),
    "🥟" to listOf("pierog", "варени", "pielmen", "пельмен", "uszk", "kopytk", "gnocchi", "ньок"),
    "🦐" to listOf("krewet", "кревет", "owoce morza", "морепродукт"),
    "🐟" to listOf("ryb", "риб", "łoso", "лосос", "dorsz", "тріск", "tuńczyk", "тунець", "makrel", "скумбрі", "śledź", "śledzi", "оселед", "pstrąg", "форел", "mintaj", "минтай", "sardyn", "сардин", "paluszki rybne"),
    "🍗" to listOf("kurcz", "drob", "drób", "indyk", "udk", "skrzydeł", "skrzydełk", "=курка", "=курки", "куряч", "курчат", "курин", "індич", "гомілк", "крильц", "стегн"),
    "🥓" to listOf("boczek", "boczk", "бекон", "szynk", "шинк", "polędwic", "салям", "salami", "грудинк"),
    "🌭" to listOf("kiełbas", "kielbas", "parów", "kabanos", "ковбас", "сосис", "сардель", "hot dog", "хот-дог"),
    "🥩" to listOf("wołow", "wolow", "яловичин", "mięs", "м'яс", "мяс", "фарш", "mielon", "schab", "wieprz", "свинин", "karków", "łopatk", "żeberk", "ребр", "stek", "стейк", "telęc", "теляч", "baranin", "баранин"),
    "🧈" to listOf("masło", "maslo", "=масло", "margaryn", "маргарин"),
    "🥚" to listOf("jaj", "jajk", "яйц", "яєць", "яйце"),
    "🥣" to listOf("jogurt", "йогурт", "skyr", "owsian", "płatki", "platki", "вівсян", "пластівц", "musli", "müsli", "мюслі", "granol", "грано"),
    "🥛" to listOf("mlek", "mleko", "молок", "kefir", "кефір", "maślank", "маслянк", "śmietan", "smietan", "сметан", "вершк", "ряжанк", "napój owsiany", "napój sojowy"),
    "🧀" to listOf("ser", "сир", "twaróg", "twarog", "mozzarel", "моцарел", "parmezan", "пармезан", "feta", "фета", "brynz", "бринз", "gouda", "гауда", "camembert", "brie"),
    "🥔" to listOf("ziemniak", "kartofl", "картопл", "батат", "batat"),
    "🧅" to listOf("cebul", "цибул", "=por", "порей"),
    "🥕" to listOf("marchew", "marchw", "морк", "seler", "селер", "pietruszk", "пастернак"),
    "🍅" to listOf("pomidor", "помідор", "томат", "ketchup", "кетчуп"),
    "🥒" to listOf("ogór", "ogor", "огір", "cukini", "цукіні", "kabacz", "кабач"),
    "🫑" to listOf("papryk", "болгарськ", "=перець"),
    "🌶️" to listOf("chili", "чилі", "jalapeñ", "халапеньо"),
    "🍄" to listOf("pieczark", "grzyb", "печериц", "гриб", "шампін", "boczniak", "гливи"),
    "🥦" to listOf("brokuł", "brokul", "броколі", "kalafior", "цвітна"),
    "🥬" to listOf("kapust", "капуст", "sałat", "salat", "салат", "szpinak", "шпинат", "rukol", "рукол", "roszponk", "jarmuż", "кейл"),
    "🧄" to listOf("czosn", "часник"),
    "🌽" to listOf("kukurydz", "кукурудз", "polent", "полент"),
    "🎃" to listOf("dyni", "dynia", "гарбуз"),
    "🍠" to listOf("burak", "буряк", "бурак"),
    "🥑" to listOf("awokado", "avocado", "авокадо"),
    "🍌" to listOf("banan", "банан"),
    "🍎" to listOf("jabłk", "jablk", "яблук", "яблуч"),
    "🍐" to listOf("grusz", "груш"),
    "🍋" to listOf("cytryn", "лимон", "limonk", "лайм"),
    "🍊" to listOf("pomarańcz", "pomarancz", "апельсин", "mandaryn", "мандарин", "klementyn", "грейпфрут", "grejpfrut"),
    "🍓" to listOf("truskaw", "полуниц", "malin", "малин", "borów", "borow", "лохин", "ягід", "ягод", "jagod", "porzeczk", "смородин", "wiśni", "вишн", "czereśn", "черешн"),
    "🍇" to listOf("winogr", "виноград", "rodzynk", "родзинк", "ізюм"),
    "🍑" to listOf("brzoskw", "персик", "nektaryn", "нектарин", "śliwk", "сливи", "слива", "morel", "абрикос"),
    "🥝" to listOf("kiwi", "ківі"),
    "🍍" to listOf("ananas", "ананас"),
    "🍉" to listOf("arbuz", "кавун", "melon", "диня"),
    "🥥" to listOf("kokos", "кокос"),
    "🫒" to listOf("oliwk", "оливк", "маслин"),
    "🌰" to listOf("orzech", "горіх", "migdał", "мигдал", "pistacj", "фісташ", "nerkowc", "кешью"),
    "🍚" to listOf("ryż", "=ryz", "рис"),
    "🍝" to listOf("makaron", "spaghett", "макарон", "спагеті", "penne", "паста", "lasagn", "лазань", "tagliatel", "fusilli", "świderk"),
    "🍜" to listOf("noodl", "ramen", "рамен", "локшин", "udon", "удон", "zupka"),
    "🌾" to listOf("mąk", "борошн", "kasz", "гречк", "круп", "kuskus", "кускус", "bulgur", "булгур", "pęczak", "перлов", "jagla", "пшон", "sezam", "кунжут"),
    "🫓" to listOf("tortill", "тортиль", "лаваш", "wrap", "=pita", "=піта"),
    "🥖" to listOf("bułk", "bulk", "булк", "булочк", "kajzer", "bagiet", "багет", "grahamk", "bajgiel", "бейгл"),
    "🍞" to listOf("chleb", "хліб", "tost", "тост", "pieczyw", "сухар", "bułka tarta"),
    "🍯" to listOf("miód", "miod", "=мед", "медов"),
    "🌻" to listOf("olej", "олі", "oliw", "оливков"),
    "🍶" to listOf("sos sojowy", "соєв", "ocet", "оцет", "zakwas", "закваск"),
    "🧴" to listOf("majonez", "майонез", "musztard", "гірчиц", "chrzan", "хрін"),
    "🥫" to listOf("sos", "соус", "passat", "пасат", "przecier", "koncentrat", "fasol", "квасол", "ciecierz", "=нут", "groszek", "горош", "konserw", "консерв", "puszk", "soczewic", "сочевиц", "hummus", "хумус"),
    "🍛" to listOf("curry", "карі", "каррі")
  )

  fun forIngredientId(ingredientId: String?): String? =
    ingredientId?.let { byIngredientId[it] }

  fun forAisle(aisle: AisleCategory): String = when (aisle) {
    AisleCategory.VEG_FRUIT -> "🥬"
    AisleCategory.MEAT_FISH -> "🥩"
    AisleCategory.DAIRY_EGGS -> "🥛"
    AisleCategory.GRAINS_BAKERY -> "🌾"
    AisleCategory.PANTRY_SPICES -> "🥫"
    AisleCategory.DRINKS -> "🥤"
  }

  /** Emoji for a free-text product name, or null when no keyword matches. */
  fun forName(vararg names: String?): String? {
    val words = names
      .filterNotNull()
      .flatMap { tokenize(it) }
    if (words.isEmpty()) return null
    val phrase = words.joinToString(" ")
    for ((emoji, keywords) in keywordRules) {
      for (kw in keywords) {
        if (matches(kw, words, phrase)) return emoji
      }
    }
    return null
  }

  fun resolve(
    ingredientId: String?,
    namePl: String?,
    nameUk: String?,
    aisle: AisleCategory
  ): String =
    forIngredientId(ingredientId)
      ?: forName(namePl, nameUk)
      ?: forAisle(aisle)

  /** Ingredient ids that have a dedicated emoji (used by tests to keep the catalog covered). */
  val coveredIngredientIds: Set<String> get() = byIngredientId.keys

  private fun matches(keyword: String, words: List<String>, phrase: String): Boolean {
    if (keyword.startsWith("=")) {
      val exact = keyword.substring(1)
      return words.any { it == exact }
    }
    if (' ' in keyword) {
      return phrase.contains(keyword)
    }
    return words.any { it.startsWith(keyword) }
  }

  private fun tokenize(raw: String): List<String> =
    raw.lowercase()
      .replace('’', '\'')
      .replace('ʼ', '\'')
      .split(Regex("[^\\p{L}']+"))
      .filter { it.isNotBlank() }
}

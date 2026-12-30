package pl.spizarnia.app.domain

import java.util.concurrent.ConcurrentHashMap
import pl.spizarnia.app.data.LiveCatalogSync
import pl.spizarnia.app.data.EanProductResult
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.CanonicalIngredient
import pl.spizarnia.app.model.CatalogItemVariant
import pl.spizarnia.app.model.CatalogSourceKind
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.model.UnitCode

/**
 * Search behind the full-screen product catalog.
 *
 * The user types Ukrainian; the shelves, leaflets and the bundled Open Food Facts extract are all
 * Polish. So every query is folded to plain ASCII-ish letters (SQLite's `LOWER()` only handles
 * ASCII, which would leave "Ł", "Ś" and Cyrillic untouched) and its Ukrainian stems are translated
 * into Polish ones, so "часниковий соус" finds "Sos czosnkowy Roleski".
 */
object ProductSearchEngine {

  // ---------------------------------------------------------------- folding & tokens

  /**
   * Polish and Ukrainian letters folded to a comparable base form.
   * Polish diacritics lose their mark (ł→l, ś→s, ż/ź→z, ć→c, ń→n, ą→a, ę→e, ó→o); Cyrillic is kept
   * as-is apart from case and the apostrophe variants, so Ukrainian words stay searchable.
   */
  fun foldDiacritics(raw: String): String {
    val sb = StringBuilder(raw.length)
    for (ch in raw.lowercase()) {
      sb.append(
        when (ch) {
          'ł' -> 'l'
          'ś' -> 's'
          'ż', 'ź' -> 'z'
          'ć' -> 'c'
          'ń' -> 'n'
          'ą' -> 'a'
          'ę' -> 'e'
          'ó' -> 'o'
          'á', 'à', 'ä', 'â', 'ã', 'å' -> 'a'
          'é', 'è', 'ë', 'ê' -> 'e'
          'í', 'ì', 'ï', 'î' -> 'i'
          'ô', 'ö', 'ò', 'õ' -> 'o'
          'ú', 'ù', 'ü', 'û' -> 'u'
          'ç' -> 'c'
          'š' -> 's'
          'ž' -> 'z'
          'ё' -> 'е'
          // Apostrophes (and the Russian hard sign standing in for one) become word breaks.
          'ъ', '’', '`', '\'', 'ʼ' -> ' '
          else -> ch
        }
      )
    }
    return sb.toString()
  }

  private val splitRx = Regex("[^\\p{L}\\p{Nd}]+")

  /** Lowercased, diacritic-folded words. Pure punctuation and empty parts are dropped. */
  fun tokenize(raw: String): List<String> =
    foldDiacritics(raw).split(splitRx).filter { it.isNotBlank() }

  /** Folded words joined by single spaces — the form two names are compared by. */
  fun normalizeName(raw: String): String = tokenize(raw).joinToString(" ")

  /** Grammar words and pack sizes that never identify a product. */
  private val stopWords: Set<String> = setOf(
    // Polish
    "z", "ze", "do", "w", "we", "na", "i", "oraz", "dla", "bez", "od", "po", "lub", "a", "o", "u",
    "szt", "sztuk", "sztuki", "opak", "opakowanie", "kg", "ml", "gr", "proc",
    // Ukrainian
    "з", "із", "зі", "та", "і", "й", "для", "без", "до", "на", "у", "в", "або", "по", "шт", "уп",
    "г", "кг", "мл", "л"
  )

  /**
   * Words that carry the product's identity. Numbers, percentages and grammar words are dropped,
   * so "Mleko 3,2% 1 l" and "Mleko" are the same product but "Sos czosnkowy" and "Czosnek" are not.
   */
  fun significantWords(raw: String): List<String> =
    tokenize(raw)
      .filter { w -> w.none { it.isDigit() } && w.length >= 2 && w !in stopWords }

  private fun commonPrefixLength(a: String, b: String): Int {
    var i = 0
    while (i < a.length && i < b.length && a[i] == b[i]) i++
    return i
  }

  /** Same word in another inflection: "jajko"/"jajka", "помідор"/"помідори". */
  fun sameStem(a: String, b: String): Boolean {
    if (a == b) return true
    if (a.length < 3 || b.length < 3) return false
    val p = commonPrefixLength(a, b)
    if (p < 3) return false
    val endA = a.substring(p)
    val endB = b.substring(p)
    return endA in caseEndings && endB in caseEndings ||
      (endA to endB) in vowelEndings || (endB to endA) in vowelEndings
  }

  /** What is left of a noun or an adjective after its stem. "ек", "ad" or "оп" make another word: ser and serek. */
  private val caseEndings: Set<String> = setOf(
    "", "a", "e", "i", "o", "u", "y", "ow", "om", "ie", "ia", "iu", "io", "ii", "ej", "ym", "im", "ych", "ich", "ami", "ach",
    "а", "е", "и", "і", "о", "у", "ю", "я", "є", "ї", "й", "ь", "ів", "ив", "ей", "ам", "ям", "ою", "ею", "ій", "ий", "их", "ої", "ои", "ьо"
  )

  /** Pairs of endings with a vowel that comes and goes: ogórek/ogórki, банка/банок, marchew/marchwi. */
  private val vowelEndings: Set<Pair<String, String>> = buildSet {
    for (end in listOf("", "a", "i", "o", "u", "ow")) add("ek" to "k$end")
    for (end in listOf("а", "и", "і", "о", "у", "ів", "ив")) {
      add("ок" to "к$end")
      add("ек" to "к$end")
    }
    add("ew" to "wi")
    add("ec" to "ce")
    add("ець" to "ці")
  }

  /**
   * True when [queryWords] and the significant words of [candidateName] are the same multiset of
   * stems. Equal word counts are required, which is what stops "Булочки для бургерів" from
   * collapsing into "Булочки".
   */
  fun sameWordSet(queryWords: List<String>, candidateName: String): Boolean {
    val candidate = significantWords(candidateName)
    if (candidate.isEmpty() || candidate.size != queryWords.size) return false
    val remaining = candidate.toMutableList()
    for (word in queryWords) {
      val idx = remaining.indexOfFirst { sameStem(it, word) }
      if (idx < 0) return false
      remaining.removeAt(idx)
    }
    return true
  }

  // ---------------------------------------------------------------- UA → PL culinary stems

  /**
   * Ukrainian stem → Polish stems, for the words that actually appear on Polish shelf labels and
   * in leaflets. Both sides are prefixes, so one entry covers every inflection of the word.
   */
  private val uaToPlStems: List<Pair<String, List<String>>> = listOf(
    // Dairy & eggs
    // "mlek" would also pull in the brand Mlekovita and "czekolada mleczna"; milk is "mleko"/"mleka".
    "молок" to listOf("mleko", "mleka"),
    "молоч" to listOf("mlecz", "nabial"),
    "масл" to listOf("maslo", "masla"),
    "вершков" to listOf("smietank", "kremow"),
    "вершк" to listOf("smietank"),
    "сметан" to listOf("smietan"),
    "йогурт" to listOf("jogurt"),
    "кефір" to listOf("kefir"),
    "ряжанк" to listOf("maslank"),
    "маслянк" to listOf("maslank"),
    "сир" to listOf("ser", "twarog"),
    "сирок" to listOf("serek"),
    "творог" to listOf("twarog"),
    "бринз" to listOf("feta", "bryndz"),
    "фет" to listOf("feta"),
    "моцарел" to listOf("mozzarell"),
    "пармезан" to listOf("parmezan", "grana"),
    "чедер" to listOf("cheddar"),
    "чеддер" to listOf("cheddar"),
    "гауд" to listOf("gouda"),
    "яйц" to listOf("jaj", "jajk"),
    "яєц" to listOf("jaj"),
    "безлактозн" to listOf("bezlaktoz"),
    "мигдальн" to listOf("migdalow"),
    "мигдалев" to listOf("migdalow"),
    "мигдал" to listOf("migdal"),
    "вівсян" to listOf("owsian", "platki"),
    "соєв" to listOf("sojow"),
    "кокосов" to listOf("kokosow"),
    // Meat, cold cuts & fish
    "курк" to listOf("kurczak", "kurcza"),
    "куряч" to listOf("kurczak", "kurcza"),
    "курин" to listOf("kurczak"),
    "філе" to listOf("filet"),
    "фарш" to listOf("mielon"),
    // The apostrophe of "м'ясо" cuts the word in two.
    "ясо" to listOf("mies"),
    "мясо" to listOf("mies"),
    "свинин" to listOf("wieprz", "schab"),
    "яловичин" to listOf("wolow"),
    "теляч" to listOf("cielec"),
    "баранин" to listOf("baranin"),
    "індич" to listOf("indyk"),
    "ковбас" to listOf("kielbas"),
    "сосис" to listOf("parow", "kielbask"),
    "сардель" to listOf("kielbas"),
    "бекон" to listOf("boczek", "boczk"), // cured belly is "boczek" on Polish labels
    "шинк" to listOf("szynk"),
    "салям" to listOf("salami"),
    "грудинк" to listOf("boczek", "piers"),
    "стегн" to listOf("udk", "udo"),
    "крильц" to listOf("skrzydelk", "skrzydl"),
    "котлет" to listOf("kotlet", "burger"),
    "стейк" to listOf("stek"),
    "риб" to listOf("ryb"),
    "лосос" to listOf("losos"),
    "тріск" to listOf("dorsz"),
    "оселед" to listOf("sledz", "sledzi"),
    "скумбрі" to listOf("makrel"),
    "форел" to listOf("pstrag"),
    "тунець" to listOf("tunczyk"),
    "кревет" to listOf("krewet"),
    // Vegetables
    "картопл" to listOf("ziemniak", "kartofl"),
    "kartofl" to listOf("ziemniak"),
    "цибул" to listOf("cebul"),
    "лук" to listOf("cebul"),
    // Deliberately NOT "czosnk": that is a prefix of "czosnkowy", so "часник" used to find every
    // garlic-flavoured sauce, bread and crisp. The adjective keeps its own entry below.
    "часник" to listOf("czosnek", "czosnku"),
    "часников" to listOf("czosnkow"),
    "морк" to listOf("marchew", "marchw"),
    "помідор" to listOf("pomidor"),
    "томат" to listOf("pomidor", "passat"),
    "огірк" to listOf("ogork", "ogorek"),
    "огірок" to listOf("ogorek"),
    "перець" to listOf("papryk", "pieprz"),
    "перц" to listOf("papryk", "pieprz"),
    "болгарськ" to listOf("papryk"),
    "чилі" to listOf("chili", "chilli"),
    "капуст" to listOf("kapust"),
    "квашен" to listOf("kiszon"),
    "маринован" to listOf("marynowan"),
    "буряк" to listOf("burak"),
    "гриб" to listOf("grzyb", "pieczark"),
    "печериц" to listOf("pieczark"),
    "шампіньйон" to listOf("pieczark"),
    "броколі" to listOf("brokul"),
    "цвітн" to listOf("kalafior"),
    "салат" to listOf("salat", "salata"),
    "рукол" to listOf("rukol"),
    "шпинат" to listOf("szpinak"),
    "редис" to listOf("rzodkiew"),
    "кабач" to listOf("cukini", "kabacz"),
    "цукіні" to listOf("cukini"),
    "гарбуз" to listOf("dyni", "dynia"),
    "кукурудз" to listOf("kukurydz"),
    "імбир" to listOf("imbir"),
    "зелен" to listOf("zielenin", "natk"),
    "кріп" to listOf("koperek", "koperk"),
    "петрушк" to listOf("pietruszk", "natk"),
    "авокадо" to listOf("awokado"),
    "оливк" to listOf("oliwk"),
    "маслин" to listOf("oliwk"),
    // Fruit
    "яблук" to listOf("jablk", "jablek"),
    "груш" to listOf("grusz"),
    "банан" to listOf("banan"),
    "лимон" to listOf("cytryn"),
    "лайм" to listOf("limonk"),
    "апельсин" to listOf("pomarancz"),
    "мандарин" to listOf("mandaryn"),
    "грейпфрут" to listOf("grejpfrut"),
    "полуниц" to listOf("truskawk"),
    "лохин" to listOf("borow", "jagod"),
    "малин" to listOf("malin"),
    "смородин" to listOf("porzeczk"),
    "вишн" to listOf("wisni", "wisnie"),
    "черешн" to listOf("czeresn"),
    "виноград" to listOf("winogron"),
    "слив" to listOf("sliwk"),
    "персик" to listOf("brzoskwin"),
    "нектарин" to listOf("nektaryn"),
    "абрикос" to listOf("morel"),
    "ківі" to listOf("kiwi"),
    "ананас" to listOf("ananas"),
    "кавун" to listOf("arbuz"),
    "дин" to listOf("melon"),
    "родзинк" to listOf("rodzynk"),
    "горіх" to listOf("orzech"),
    "фісташ" to listOf("pistacj"),
    "кешью" to listOf("nerkowc"),
    "арахіс" to listOf("arachid", "orzeszk"),
    // Grains, pasta & bakery
    "хліб" to listOf("chleb"),
    "булочк" to listOf("bulk", "bulecz"),
    "булк" to listOf("bulk"),
    "багет" to listOf("bagiet"),
    "тост" to listOf("tost"),
    "борошн" to listOf("maka", "maki"),
    "мука" to listOf("maka", "maki"),
    "рис" to listOf("ryz"),
    "гречк" to listOf("gryczan", "kasza"),
    "гречан" to listOf("gryczan"),
    "макарон" to listOf("makaron"),
    "спагет" to listOf("spaghett"),
    "локшин" to listOf("makaron", "noodl"),
    "крупа" to listOf("kasza"),
    "круп" to listOf("kasz"),
    "пластівц" to listOf("platki"),
    "сухар" to listOf("bulka tarta", "sucharki"),
    "лаваш" to listOf("tortill", "pita"),
    "тортиль" to listOf("tortill"),
    "варени" to listOf("pierog"),
    "пельмен" to listOf("pierog", "pielmen"),
    "ньок" to listOf("gnocchi", "kopytk"),
    "тіст" to listOf("ciast"),
    "печив" to listOf("ciastk", "herbatnik"),
    "вафл" to listOf("wafl"),
    "круасан" to listOf("croissant", "rogal"),
    "пиріг" to listOf("ciasto", "placek"),
    // Pantry, sauces & spices
    "соус" to listOf("sos"),
    "олі" to listOf("olej", "oliw"),
    "оливков" to listOf("oliwk", "oliwa"),
    "оцет" to listOf("ocet", "octu"),
    "сіль" to listOf("sol"),
    "цукор" to listOf("cukier"),
    "мед" to listOf("miod", "miodu"),
    "кетчуп" to listOf("ketchup"),
    "майонез" to listOf("majonez"),
    "гірчиц" to listOf("musztard"),
    "хрін" to listOf("chrzan"),
    "песто" to listOf("pesto"),
    "барбекю" to listOf("bbq", "barbecue"),
    "бургерн" to listOf("burger", "burgerow"),
    "бургер" to listOf("burger"),
    "хот" to listOf("hot"),
    "квасол" to listOf("fasol"),
    "горош" to listOf("groszek", "groch"),
    "сочевиц" to listOf("soczewic"),
    "нут" to listOf("ciecierzyc"),
    "консерв" to listOf("konserw", "puszk"),
    "паста" to listOf("pasta", "passat", "koncentrat"),
    "приправ" to listOf("przypraw"),
    "спеці" to listOf("przypraw"),
    "карі" to listOf("curry"),
    "кунжут" to listOf("sezam"),
    "какао" to listOf("kakao"),
    "шоколад" to listOf("czekolad"),
    "цукерк" to listOf("cukierk"),
    "морозив" to listOf("lody"),
    "десерт" to listOf("deser"),
    "чипс" to listOf("chips"),
    "чіпс" to listOf("chips"),
    "попкорн" to listOf("popcorn"),
    "крекер" to listOf("krakers"),
    "фрі" to listOf("frytk"),
    "нагетс" to listOf("nugget"),
    "паличк" to listOf("paluszk"),
    "тартар" to listOf("tatarsk", "tatar"),
    "теріяк" to listOf("teriyaki"),
    "шрірач" to listOf("sriracha"),
    "хумус" to listOf("hummus"),
    "бріош" to listOf("brioche"),
    "піц" to listOf("pizz"),
    "суп" to listOf("zupa", "zupy", "zupk"),
    "закваск" to listOf("zakwas"),
    "заморожен" to listOf("mrozon", "mrozonk"),
    // Drinks
    "кава" to listOf("kawa", "kawy"),
    "кави" to listOf("kawa", "kawy"),
    "чай" to listOf("herbat"),
    "вода" to listOf("woda", "wody"),
    "води" to listOf("woda", "wody"),
    "сік" to listOf("sok", "soku"),
    "соки" to listOf("sok"),
    "нектар" to listOf("nektar"),
    "напій" to listOf("napoj"),
    "напо" to listOf("napoj"),
    "пиво" to listOf("piwo", "piwa"),
    "вино" to listOf("wino", "wina"),
    "лимонад" to listOf("lemoniad"),
    // Household
    "порошок" to listOf("proszek"),
    "миюч" to listOf("plyn", "myjac"),
    "мил" to listOf("mydl"),
    "папір" to listOf("papier"),
    "туалетн" to listOf("toalet"),
    "рушник" to listOf("recznik"),
    "серветк" to listOf("serwetk", "chusteczk"),
    "фольг" to listOf("folia", "aluminiow"),
    "плівк" to listOf("folia", "spozywcz"),
    "смітт" to listOf("smieci"),
    "посуд" to listOf("naczyn"),
    "посудомий" to listOf("zmywark"),
    "пранн" to listOf("prani"),
    "капсул" to listOf("kapsulk", "tabletk"),
    "шампун" to listOf("szampon"),
    "зубн" to listOf("zebow"),
    "пакет" to listOf("worek", "worki")
  )

  /**
   * The Polish stems of one typed word. The longest Ukrainian stem in it decides: "маслини" are
   * olives and not "масло", although they begin alike.
   */
  private fun polishStemsOf(word: String): List<String> {
    val met = uaToPlStems.filter { (ua, _) -> word.startsWith(ua) || ua.startsWith(word) }
    val longest = met.filter { word.startsWith(it.first) }.maxOfOrNull { it.first.length } ?: 0
    return met.filter { (ua, _) -> !word.startsWith(ua) || ua.length == longest }.flatMap { it.second }
  }

  /**
   * Query stems to match product names by: the typed words plus their Polish equivalents.
   * Matching is prefix-based in both directions, so a stem finds every inflection on the label.
   */
  fun searchStems(query: String): List<String> {
    val words = significantWords(query)
    if (words.isEmpty()) return emptyList()
    val out = LinkedHashSet<String>()
    for (word in words) {
      out.add(word)
      out.addAll(polishStemsOf(word))
    }
    return out.toList()
  }

  // ---------------------------------------------------------------- primary product head

  /**
   * Prepositions that belong to the product's own name rather than to a flavour or filling:
   * "Filet z kurczaka", "Mielone z łopatki", "Oliwa z oliwek", "Sok z aronii", "Філе з індички".
   */
  private val keptPrepositionRx = Regex(
    "(?:filet|fileci|pier[śs]|piers|udka|udo|udziec|mi[ęe]so|mieso|mielone|mielona|mielon|" +
      "oliwa|sok|soki|przecier|koncentrat|філе|сік|олія)\\s*$",
    RegexOption.IGNORE_CASE
  )

  private val headSeparatorRx = Regex(
    "\\s+(?:z|ze|w|we|o\\s+smaku|smak)\\s+",
    RegexOption.IGNORE_CASE
  )

  /**
   * The product a label is really about, without the flavour / filling / packaging tail after a
   * colon or a "z …" / "w …" / "o smaku …" phrase. "Pomidory suszone z czosnkiem" is dried
   * tomatoes, not garlic; "Śledź w sosie pomidorowym" is herring, not a tomato.
   */
  fun primaryProductHead(text: String): String {
    val raw = text.trim()
    val whole = raw.substringBefore(':').trim()
    var from = 0
    while (from <= whole.length) {
      val m = headSeparatorRx.find(whole, from) ?: break
      val before = whole.substring(0, m.range.first)
      if (!keptPrepositionRx.containsMatchIn(before)) {
        return before.trim().ifEmpty { whole }
      }
      from = m.range.last + 1
    }
    return whole.ifEmpty { raw }
  }

  /**
   * Processed products that merely carry a produce or staple name. A one-word query for raw produce
   * ("помідори", "часник") must not drag in soups, sauces, ketchup, juice, bread or crisps — unless
   * the query itself asked for one ("помідоровий сік", "суп", "соус", "кетчуп").
   */
  private val processedFormRx = Regex(
    "zup[aeky]|sos\\b|sosie|sosow|ketchup|\\bsok\\b|soku|sokow|nap[oó]j|napoj|chleb|bu[lł]k|bagiet|" +
      "chips|chrupk|pasta|przecier|koncentrat|passat|d[zż]em|syrop|herbat|baton|cukierk|ciast|" +
      "pizz|sa[lł]atk|przyprawa|mieszank|" +
      // The Ukrainian title of a generic tile too: "Часниковий соус" must not answer "часник".
      "соус|суп(?!ер)|кетчуп|сік|соку|хліб|булк|багет|чипс|сироп|джем|батон|піц|салат|приправ",
    RegexOption.IGNORE_CASE
  )

  /** Whether the query itself names a processed form, which switches the guard off. */
  private fun queryAsksForProcessedForm(queryWords: List<String>, stems: List<List<String>>): Boolean =
    queryWords.any { processedFormRx.containsMatchIn(it) } ||
      stems.any { group -> group.any { processedFormRx.containsMatchIn(it) } }

  private fun wordMatchesStem(word: String, stem: String): Boolean =
    word.startsWith(stem) || (stem.length >= 4 && stem.startsWith(word) && word.length >= 3)

  /** Titles already cut into words: each search goes through the same offers and catalog names again. */
  private val wordsOfTitle = ConcurrentHashMap<String, List<String>>()

  private fun wordsOf(title: String): List<String> {
    if (wordsOfTitle.size > MAX_REMEMBERED_TITLES) wordsOfTitle.clear()
    return wordsOfTitle.getOrPut(title) { tokenize(title) }
  }

  /** How many of the typed words this text satisfies, counting a word as met by any of its stems. */
  private fun matchScore(queryWords: List<String>, stemsPerWord: List<List<String>>, text: String): Int {
    if (queryWords.isEmpty()) return 0
    val words = wordsOf(text)
    if (words.isEmpty()) return 0
    var hits = 0
    for (stems in stemsPerWord) {
      if (words.any { w -> stems.any { wordMatchesStem(w, it) } }) hits++
    }
    return hits
  }

  /**
   * Grouped Latin/Polish search stems per typed word (for AND-combining SQL queries against
   * `off_poland_ean.db`, so "булочки для бургера" narrows directly to rows matching BOTH "bulk"
   * and "burger" instead of scanning any 600 bread rolls).
   */
  fun polishStemGroups(query: String): List<List<String>> {
    val (_, groups) = stemsPerWord(query)
    return groups.map { group ->
      group.filter { stem -> stem.length >= 2 && stem.all { ch -> ch in 'a'..'z' || ch.isDigit() } }
    }.filter { it.isNotEmpty() }
  }

  /**
   * The words the user actually typed in Latin letters. Only these may be matched against a product
   * *brand*: an auto-translated stem must not, or "молоко" → "mleko" would find every Mlekovita item.
   */
  fun latinTypedStems(query: String): Set<String> =
    significantWords(query)
      .filter { w -> w.length >= 2 && w.all { ch -> ch in 'a'..'z' || ch.isDigit() } }
      .toSet()

  private fun stemsPerWord(query: String): Pair<List<String>, List<List<String>>> {
    val words = significantWords(query)
    val stems = words.map { word ->
      val set = LinkedHashSet<String>()
      set.add(word)
      set.addAll(polishStemsOf(word))
      set.toList()
    }
    return words to stems
  }

  // ---------------------------------------------------------------- natural input

  private val trailingQtyRx = Regex(
    """(?:\s+|(?<!\d),\s*|,\s+)(?:(\d{1,2})\s*[xх×*]\s*)?(\d+(?:[.,]\d+)?)\s*(kg|gr|g|ml|l|szt\.?|sztuk[ai]?|pcs|opak\.?|шт\.?|гр|г|кг|мл|л|уп\.?)?\s*$""",
    RegexOption.IGNORE_CASE
  )

  /** What makes a bare number after it part of the name: "typ 500", "nr 1", "3 w 1". */
  private val numberInNameRx = Regex("""(?:^|\s)(?:typ|тип|nr|№|номер|\d+\s*[wвz])\.?$""", RegexOption.IGNORE_CASE)

  /** Without a unit only so many pieces are believed; "Mąka 500" is a kind of flour. */
  private const val MAX_BARE_PIECES = 99.0

  /**
   * Splits "Булочки для бургерів 4 шт" into the product name and `(4.0, PCS)`.
   * Returns a null quantity when the text has no trailing amount, so "Mleko 3,2%" stays whole.
   */
  fun parseNaturalInput(raw: String): Pair<String, Pair<Double, UnitCode>?> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "" to null
    val m = trailingQtyRx.find(trimmed) ?: return trimmed to null
    val name = trimmed.substring(0, m.range.first).trim()
    if (name.isEmpty()) return trimmed to null
    val each = m.groupValues[2].replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
      ?: return trimmed to null
    val qty = each * (m.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: 1)
    val unitRaw = m.groupValues[3].trim().trimEnd('.')
    if (unitRaw.isEmpty() && (qty > MAX_BARE_PIECES || qty % 1.0 != 0.0 || numberInNameRx.containsMatchIn(name))) return trimmed to null
    val unit = if (unitRaw.isEmpty()) UnitCode.PCS else UnitCode.fromAny(unitRaw)
    return name to (qty to unit)
  }

  // ---------------------------------------------------------------- Open Food Facts photos

  /**
   * Folder URL of an Open Food Facts product photo: EAN `5900242006189` with revision `front_pl.3`
   * lives at `…/products/590/024/200/6189/front_pl.3.200.jpg`. Codes of 8 digits or fewer are one
   * flat folder; longer ones are padded to 13 digits and split 3/3/3/rest.
   */
  fun buildOffImageUrl(ean: String, imgRev: String?): String {
    val rev = imgRev?.trim().orEmpty()
    if (rev.isEmpty()) return ""
    val digits = ean.filter { it.isDigit() }
    if (digits.isEmpty()) return ""
    val folder = if (digits.length <= 8) {
      digits
    } else {
      val padded = digits.take(13).padStart(13, '0')
      "${padded.substring(0, 3)}/${padded.substring(3, 6)}/${padded.substring(6, 9)}/${padded.substring(9)}"
    }
    return "$OFF_IMAGE_BASE/$folder/$rev.200.jpg"
  }

  const val OFF_IMAGE_BASE = "https://images.openfoodfacts.org/images/products"

  // ---------------------------------------------------------------- catalog results

  /**
   * Ranked rows for the full-screen catalog: matching store deals first (those on the product itself
   * before the ones that only name it, then the best discount, so Biedronka / Lidl / Kaufland can be
   * compared at a glance), then the user's own saved products,
   * the generic catalog entry, and finally branded shelf products from Open Food Facts.
   *
   * The typed text is always offered last as a [CatalogSourceKind.USER_CUSTOM] row, kept 1:1, so a
   * product nobody has heard of can still go on the list.
   */
  fun buildCatalogResults(
    query: String,
    storeFilter: String?,
    onlyPromos: Boolean,
    allPromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>,
    brandedMatches: List<EanProductResult>,
    customProducts: List<CatalogItemVariant>,
    lang: AppLanguage
  ): List<CatalogItemVariant> {
    val cleanQuery = query.trim()
    val (queryWords, stems) = stemsPerWord(cleanQuery)
    val results = ArrayList<CatalogItemVariant>()

    fun score(vararg texts: String): Int =
      texts.maxOfOrNull { matchScore(queryWords, stems, it) } ?: 0

    // A single typed noun must land on the product itself, not inside a ": …" or "z …" flavour
    // tail, and must not pull in a processed look-alike of the raw produce it names.
    val singleNounQuery = queryWords.size == 1 && !queryAsksForProcessedForm(queryWords, stems)
    fun isPrimaryProduct(vararg titles: String): Boolean {
      if (!singleNounQuery) return true
      val onPoint = titles.filter { matchScore(queryWords, stems, primaryProductHead(it)) > 0 }
      return onPoint.isNotEmpty() && onPoint.any { !processedFormRx.containsMatchIn(foldDiacritics(it)) }
    }

    // Eggs answer "jajka" before a pasta of five eggs does, whatever the discounts.
    val isItself = HashMap<String, Boolean>()
    fun isDealOnItself(ing: CanonicalIngredient?): Boolean =
      ing != null && isItself.getOrPut(ing.id) { plainness(queryWords, stems, ing) >= NAMED_SO }

    // 1. Store deals, best discount first so the cheapest shop is obvious.
    val promoRows = allPromos
      .filter { storeFilter == null || it.storeId == storeFilter }
      .mapNotNull { promo ->
        val canonical = with(KitchenEngine) { catalog.withId(promo.ingredientId) }
        val hits = if (queryWords.isEmpty()) 0 else maxOf(
          score(promo.productTitlePl, promo.productTitleUk),
          canonical?.let { maxOf(score(it.namePl, it.nameUk, it.nameEn, it.nameRu), scoreAliases(queryWords, stems, it)) } ?: 0
        )
        if (queryWords.isNotEmpty() && hits == 0) return@mapNotNull null
        // "Jaja świeże" are the eggs asked for, though "jajka" is written otherwise.
        val isNamedOtherwise = isDealOnItself(canonical) && !processedFormRx.containsMatchIn(foldDiacritics(primaryProductHead(promo.productTitlePl)))
        if (!isNamedOtherwise && !isPrimaryProduct(promo.productTitlePl, promo.productTitleUk)) return@mapNotNull null
        val strong = queryWords.isEmpty() || hits >= queryWords.size
        Triple(promo, canonical, strong)
      }
      .sortedWith(
        compareByDescending<Triple<StorePromo, CanonicalIngredient?, Boolean>> { it.third }
          .thenByDescending { isDealOnItself(it.second) }
          .thenByDescending { it.first.effectiveDiscountPercent }
          .thenBy { if (it.first.hasPrice) it.first.promoPrice else Double.MAX_VALUE }
          .thenBy { it.first.storeId }
      )
    // Products of one leaflet box share its photo: several hits in it are one row, a single hit is itself.
    val canonicalOf = promoRows.associate { it.first.id to it.second }
    for (promo in LiveCatalogSync.foldBoxes(promoRows.map { it.first })) {
      val canonical = canonicalOf[promo.id]
      results.add(
        CatalogItemVariant(
          key = "promo:${promo.id}",
          sourceKind = CatalogSourceKind.STORE_PROMO,
          ingredientId = promo.ingredientId,
          namePl = promo.productTitlePl,
          nameUk = promo.productTitleUk.ifBlank { promo.productTitlePl },
          aisle = canonical?.aisle ?: AisleCategory.PANTRY_SPICES,
          packQty = promo.packQty,
          packUnit = promo.packUnit,
          storeId = promo.storeId,
          promo = promo,
          estimatedPricePln = if (promo.hasPrice) promo.promoPrice else canonical?.referencePackPricePln ?: 0.0,
          imageUrl = promo.imageUrl,
          nameEn = canonical?.nameEn.orEmpty(),
          nameRu = canonical?.nameRu.orEmpty()
        )
      )
    }

    if (!onlyPromos) {
      // 2. Products the user saved before, so repeat purchases are one tap.
      results.addAll(
        customProducts
          .filter { queryWords.isEmpty() || score(it.namePl, it.nameUk, it.nameEn, it.nameRu) > 0 }
          .sortedByDescending { score(it.namePl, it.nameUk, it.nameEn, it.nameRu) }
      )

      // 3. The generic catalog entry, which is what multi-store auto-matching works on.
      val generics = catalog
        .mapNotNull { ing ->
          val hits = maxOf(score(ing.namePl, ing.nameUk, ing.nameEn, ing.nameRu), scoreAliases(queryWords, stems, ing))
          if (queryWords.isNotEmpty() && hits == 0) return@mapNotNull null
          val rank = plainness(queryWords, stems, ing)
          if (rank < NAMED_SO && !isPrimaryProduct(ing.namePl, ing.nameUk, ing.nameEn, ing.nameRu)) return@mapNotNull null
          Triple(ing, hits, rank)
        }
        .sortedWith(compareByDescending<Triple<CanonicalIngredient, Int, Int>> { it.second }.thenByDescending { it.third })
        .map { it.first }
        .take(GENERIC_LIMIT)
        // Nothing at all by these letters: perhaps one of them is wrong.
        .ifEmpty { if (results.isEmpty() && brandedMatches.isEmpty()) misspelt(queryWords, catalog) else emptyList() }
      for (ing in generics) {
        if (results.any { it.sourceKind == CatalogSourceKind.CANONICAL_GENERIC && it.ingredientId == ing.id }) continue
        results.add(
          CatalogItemVariant(
            key = "generic:${ing.id}",
            sourceKind = CatalogSourceKind.CANONICAL_GENERIC,
            ingredientId = ing.id,
            namePl = ing.namePl,
            nameUk = ing.nameUk,
            aisle = ing.aisle,
            packQty = ing.typicalPackQty,
            packUnit = ing.defaultUnit,
            estimatedPricePln = ing.referencePackPricePln,
            imageUrl = ing.imageUrl,
            nameEn = ing.nameEn,
            nameRu = ing.nameRu
          )
        )
      }

      // 4. Branded shelf products with their real Open Food Facts photo (never on promo).
      //    Open Food Facts carries several barcode revisions of the same pack, so the same name +
      //    brand + pack size is collapsed into one tile (the one that has a photo), and the list is
      //    capped once the generic tile and the store deals already answered the query — a curated
      //    grid, not a barcode dump.
      val seenIdentities = results.mapTo(HashSet()) {
        variantIdentity(it.namePl, it.brand, it.packQty, it.packUnit)
      }
      val curatedBranded = LinkedHashMap<String, EanProductResult>()
      for (p in brandedMatches) {
        if (!isPrimaryProduct(p.namePl)) continue
        val key = variantIdentity(p.namePl, p.brand, p.quantity, p.unit)
        if (key in seenIdentities) continue
        val kept = curatedBranded[key]
        if (kept == null || (kept.imageUrl.isBlank() && p.imageUrl.isNotBlank())) {
          curatedBranded[key] = p
        }
      }
      val brandedLimit =
        if (generics.isNotEmpty() || promoRows.isNotEmpty()) CURATED_BRANDED_LIMIT else curatedBranded.size

      for (p in curatedBranded.values.take(brandedLimit)) {
        results.add(
          CatalogItemVariant(
            key = "ean:${p.ean}",
            sourceKind = CatalogSourceKind.BRANDED_PRODUCT,
            ingredientId = p.ingredientId,
            ean = p.ean,
            namePl = p.namePl,
            nameUk = p.nameUk.ifBlank { p.namePl },
            brand = p.brand,
            aisle = p.aisle,
            packQty = p.quantity,
            packUnit = p.unit,
            promo = null,
            estimatedPricePln = 0.0,
            imageUrl = p.imageUrl
          )
        )
      }
    }

    // 5. The typed text itself, preserved exactly, unless something already carries that name.
    if (cleanQuery.length >= 2) {
      val typed = normalizeName(cleanQuery)
      val alreadyThere = results.any {
        normalizeName(it.displayName(lang)) == typed ||
          normalizeName(it.namePl) == typed ||
          normalizeName(it.nameUk) == typed ||
          (it.nameEn.isNotBlank() && normalizeName(it.nameEn) == typed) ||
          (it.nameRu.isNotBlank() && normalizeName(it.nameRu) == typed)
      }
      if (!alreadyThere) {
        val guess = catalog.firstOrNull { ing ->
          queryWords.isNotEmpty() && (sameWordSet(queryWords, ing.namePl) || sameWordSet(queryWords, ing.nameEn) || sameWordSet(queryWords, ing.nameRu))
        }
        results.add(
          CatalogItemVariant(
            key = "custom:$typed",
            sourceKind = CatalogSourceKind.USER_CUSTOM,
            ingredientId = null,
            namePl = cleanQuery,
            nameUk = cleanQuery,
            aisle = guess?.aisle ?: AisleCategory.PANTRY_SPICES,
            packQty = 1.0,
            packUnit = UnitCode.PCS,
            estimatedPricePln = 0.0,
            nameEn = cleanQuery,
            nameRu = cleanQuery
          )
        )
      }
    }

    return results
  }

  private const val NAMED_SO = 2

  /** 4 = one of the names letter for letter, 3 = the typed words are the product's whole name, 2 = one of its other names, 1 = its first word, 0 = somewhere in it. */
  private fun plainness(queryWords: List<String>, stems: List<List<String>>, ing: CanonicalIngredient): Int {
    if (queryWords.isEmpty()) return 0
    val names = listOf(ing.namePl, ing.nameUk, ing.nameEn, ing.nameRu).filter { it.isNotBlank() }
    // A stem of the dictionary is the word without its ending: "maka" for "mąka", "oliwk" for "oliwki".
    fun isWord(word: String, group: List<String>) = group.any { sameStem(it, word) }
    fun isWhole(name: String): Boolean {
      val words = significantWords(name)
      return words.size == queryWords.size && stems.all { group -> words.any { isWord(it, group) } }
    }
    fun isExact(name: String): Boolean {
      val words = significantWords(name)
      return words.size == queryWords.size && stems.all { group -> words.any { it in group } }
    }
    return when {
      (names + ing.aliases).any(::isExact) -> 4
      names.any(::isWhole) -> 3
      ing.aliases.any { sameWordSet(queryWords, it) } -> NAMED_SO
      names.any { name -> significantWords(name).firstOrNull()?.let { first -> stems.any { isWord(first, it) } } == true } -> 1
      else -> 0
    }
  }

  /** Products whose name or alias has every typed word with one letter wrong, missing, added or swapped. */
  private fun misspelt(queryWords: List<String>, catalog: List<CanonicalIngredient>): List<CanonicalIngredient> {
    if (queryWords.isEmpty() || queryWords.any { it.length < 4 }) return emptyList()
    return catalog
      .mapNotNull { ing ->
        val fitting = (ing.aliases + listOf(ing.namePl, ing.nameUk, ing.nameEn, ing.nameRu).filter { it.isNotBlank() }).map(::wordsOf)
          .filter { words -> queryWords.all { typed -> words.any { isOneLetterOff(typed, it) } } }
        fitting.minOfOrNull { it.size }?.let { ing to it }
      }
      .sortedBy { it.second }.map { it.first }.take(GENERIC_LIMIT)
  }

  internal fun isOneLetterOff(a: String, b: String): Boolean {
    if (a == b) return true
    if (kotlin.math.abs(a.length - b.length) > 1 || a.first() != b.first()) return false
    val i = commonPrefixLength(a, b)
    val restA = a.substring(i)
    val restB = b.substring(i)
    return when {
      a.length > b.length -> restA.drop(1) == restB
      a.length < b.length -> restA == restB.drop(1)
      restA.drop(1) == restB.drop(1) -> true
      else -> restA.length >= 2 && restA[0] == restB[1] && restA[1] == restB[0] && restA.drop(2) == restB.drop(2)
    }
  }

  private fun scoreAliases(
    queryWords: List<String>,
    stems: List<List<String>>,
    ing: CanonicalIngredient
  ): Int = ing.aliases.maxOfOrNull { matchScore(queryWords, stems, it) } ?: 0

  /**
   * Identity of a shelf product for de-duplication: five barcode revisions of
   * "Mleko UHT 3,2% Mlekovita 1 l" are one tile in the grid.
   */
  fun variantIdentity(namePl: String, brand: String, packQty: Double, packUnit: UnitCode): String =
    "${normalizeName(namePl)}|${normalizeName(brand)}|${packQty.toInt()}|${packUnit.id}"

  /** A week's offers and the catalog are some 6 000 titles; this only keeps old weeks from piling up. */
  private const val MAX_REMEMBERED_TITLES = 20_000

  private const val GENERIC_LIMIT = 6

  /** Branded rows kept once the generic tile and the store deals already answered the query. */
  private const val CURATED_BRANDED_LIMIT = 10
}

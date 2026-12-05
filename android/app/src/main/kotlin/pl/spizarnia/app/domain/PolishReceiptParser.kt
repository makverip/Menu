package pl.spizarnia.app.domain

import java.text.Normalizer
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import pl.spizarnia.app.data.GroceryClassifier
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.CanonicalIngredient
import pl.spizarnia.app.model.UnitCode

data class LearnedReceiptMapping(
  val rawKey: String,
  val ingredientId: String?,
  val namePl: String,
  val nameUk: String,
  val unitCode: String,
  val aisleId: String
)

data class RecognizedReceiptLine(
  val id: String = "rcpt-${UUID.randomUUID()}",
  val rawLine: String,
  val normalizedKey: String,
  val ingredientId: String?,
  val namePl: String,
  val nameUk: String,
  val quantity: Double,
  val unitCode: String,
  val aisleId: String,
  val unitPricePln: Double? = null,
  val lineTotalPln: Double? = null,
  val confidence: Double = 0.0,
  val isSelected: Boolean = true,
  /** Set when the line was hidden from the review list as something nobody cooks with. */
  val skipReason: ReceiptSkipReason? = null
) {
  val unit: UnitCode get() = UnitCode.fromAny(unitCode)
  val aisle: AisleCategory get() = AisleCategory.fromId(aisleId)
}

/** Why a receipt line is kept out of the pantry by default. */
enum class ReceiptSkipReason {
  /** Pastries, sweets, snacks, flavoured dairy desserts and food to go: eaten as bought, never cooked with. */
  READY_TO_EAT,
  /** Household chemistry, cosmetics, pet food, kitchenware, tobacco, press. */
  NON_FOOD,
  ALCOHOL
}

data class ParsedPolishReceipt(
  val detectedStoreId: String?,
  val items: List<RecognizedReceiptLine>,
  val totalPln: Double?,
  /** Lines hidden from [items]; the review screen can bring them back. */
  val skippedItems: List<RecognizedReceiptLine> = emptyList()
)

object PolishReceiptParser {

  // Built-in Polish supermarket receipt abbreviation stems -> canonical ingredient ID
  // Covers Biedronka, Lidl, Kaufland, Dino, and Auchan thermal printer abbreviations.
  private val receiptAbbreviationRules: List<Pair<String, List<String>>> = listOf(
    "chicken_fillet" to listOf(
      "filet z piersi kurcz", "fil z piersi kurcz", "fil piersi kurcz", "piers z kurcz",
      "piers kurcz", "filet kurcz", "kraina mies filet", "rzeznik filet", "kurczak filet",
      "mieso z piersi kurcz", "polfilet z kurcz"
    ),
    "minced_meat" to listOf(
      "mieso miel", "mielone wieprz", "miel z lopatki", "mielone wolow", "mielone drobiow",
      "rzeznik mielone", "kraina mies miel"
    ),
    "pork_loin" to listOf(
      "schab wieprz", "schab b/k", "schab bez kosci", "lopatka wieprz", "karkowka wieprz",
      "szynka wieprz swiez"
    ),
    "bacon_ham" to listOf(
      "boczek wedz", "boczek surow", "boczek kroj", "boczek plastry", "szynka konserw",
      "szynka gotow", "szynka z indyka", "szynka wiejska", "poledwica sopock", "poledwica lososiow"
    ),
    "sausage" to listOf(
      "kielbasa slask", "kielbasa podwaw", "kielbasa wiejsk", "kielbasa torun", "parowki berlinki",
      "parowki z szynk", "parowki drobiow", "parowki wieprz", "kabanosy", "frankfurterki"
    ),
    "salmon_fish" to listOf(
      "losos norwesk", "losos wedz", "filet z losos", "filet z dorsz", "filet z mintaj",
      "tunczyk w sos", "tunczyk w olej", "makrela wedz", "sledz w olej", "plat sledziow"
    ),
    "milk" to listOf(
      "mleko uht", "mleko swieze", "mleko pasteryz", "mleko laciate", "mleko pilos",
      "mleko prawdziwe", "mleko wypasione", "mleko bez laktoz", "mleko polskie", "mleko wiejsk"
    ),
    "butter" to listOf(
      "maslo ekstra", "maslo polskie", "maslo ose", "maslo smietank", "mlekovita maslo",
      "laciate maslo", "pilos maslo", "maslo 82", "maslo 83"
    ),
    "cottage_cheese" to listOf(
      "serek wiejski", "serek ziarnist", "piatnica serek wiej", "delikate serek wiej"
    ),
    "twarog" to listOf(
      "twarog poltl", "twarog chud", "twarog tlust", "twarog sernik", "twarog krajank",
      "twarog klinek", "delikate twarog", "piatnica twarog", "pilos twarog", "ser bialy"
    ),
    "hard_cheese" to listOf(
      "ser zolty", "ser gouda", "ser edamsk", "ser morsk", "ser krolewsk", "ser salami",
      "ser cheddar", "ser radamer", "ser tylzyck", "swiatowid gouda", "pilos gouda", "ser w plastr"
    ),
    "mozzarella" to listOf(
      "ser mozzarella", "mozzarella kulk", "mozzarella light", "mozzarella klas", "mozzarella w zalew"
    ),
    "sour_cream" to listOf(
      "smietana 18", "smietana 12", "smietana 22", "smietana do zup", "piatnica smietan",
      "pilos smietana", "krasnystaw smietan", "delikate smietana"
    ),
    "cream_30" to listOf(
      "smietanka 30", "smietanka 36", "smietanka uht", "smietanka kremow", "laciata smietanka"
    ),
    "yogurt" to listOf(
      "jogurt natural", "jogurt greck", "jogurt typu greck", "skyr natural", "bakoma jogurt",
      "pilos jogurt", "zott primo jogurt"
    ),
    "kefir" to listOf(
      "kefir natural", "kefir luksus", "kefir krasnystaw", "maslanka natural", "maslanka mrago"
    ),
    "eggs" to listOf(
      "jaja sciolk", "jaja z chowu", "jaja wolny wyb", "jaja kl m", "jaja kl l", "jaja swieze",
      "moja kurka", "jaja wiejskie", "jajka kl"
    ),
    "potatoes" to listOf(
      "ziemniaki jadal", "ziemniaki myte", "ziemniaki wczesn", "ziemniaki mlode", "ziemniaki luz",
      "ziemniak luz", "ziemniaki siatk", "ziemniaki worek"
    ),
    "tomatoes" to listOf(
      "pomidor malin", "pomidory malin", "pomidor galazk", "pomidory galazk", "pomidor luz",
      "pomidorki koktajl", "pomidorki paprycz", "pomidor czerw", "pomidor polsk",
      // Biedronka prints plum tomatoes as "Pomidor śliwk"
      "pomidor sliwk", "pomidory sliwk"
    ),
    "cucumber" to listOf(
      "ogorek ziel", "ogorek dlug", "ogorek szklarn", "ogorki grunt", "ogorek grunt", "ogorek krotk", "ogorek luz"
    ),
    "bell_pepper" to listOf(
      "papryka czerw", "papryka zolt", "papryka ziel", "papryka mix", "papryka slodk", "papryka luz"
    ),
    "mushrooms" to listOf(
      "pieczarki swiez", "pieczarka bial", "pieczarki biale", "pieczarki tack", "pieczarki brunat", "pieczarki polsk"
    ),
    "onion" to listOf(
      "cebula zolt", "cebula czerw", "cebula luz", "cebula siatk", "cebula mlod", "cebula czosnk"
    ),
    "carrot" to listOf(
      "marchew luz", "marchew myta", "marchew mlod", "marchew polsk", "marchewka"
    ),
    "beetroot" to listOf(
      "burak czerw", "buraki czerw", "burak luz", "buraki gotow", "burak myty"
    ),
    "cabbage" to listOf(
      "kapusta bial", "kapusta mlod", "kapusta pekinsk", "kapusta kiszon", "kapusta czerw"
    ),
    "garlic" to listOf(
      "czosnek polsk", "czosnek glowk", "czosnek siatk", "czosnek szt", "czosnek luz"
    ),
    "herbs" to listOf(
      "koperek peczek", "szczypiorek pecz", "natka pietruszk", "pietruszka natk", "bazylia donicz", "kolendra"
    ),
    "zucchini" to listOf("cukinia ziel", "cukinia luz"),
    "broccoli" to listOf("brokul szt", "brokul swiez", "brokuly"),
    "cauliflower" to listOf("kalafior szt", "kalafior bial", "kalafior swiez"),
    // Before "lettuce": a bag of baby leaves is its own product, not a head of lettuce.
    "salad_mix" to listOf("salata baby", "mix salat"),
    "lettuce" to listOf("salata maslow", "salata lodow", "salata rzymsk", "rukola", "roszponka"),
    "spinach" to listOf("szpinak baby", "szpinak swiez", "szpinak lisci"),
    "radish" to listOf("rzodkiewka pecz", "rzodkiewka czerw"),
    "corn" to listOf("kukurydza konserw", "kukurydza zlocist", "kolba kukurydz"),
    "ginger" to listOf("imbir luz", "imbir korzen"),
    "pumpkin" to listOf("dynia hokkaido", "dynia pizmow", "dynia luz"),
    "avocado" to listOf("awokado hass", "awokado ziel", "awokado dojrz", "awokado szt"),
    "banana" to listOf("banany luz", "banan luz", "banany waga", "banany bio", "banany premium"),
    "apples" to listOf(
      "jablka polsk", "jablka gala", "jablka ligol", "jablka szampion", "jablka jonagold",
      "jablko luz", "jablka luz", "jablka czerw"
    ),
    "pear" to listOf("gruszka konfer", "gruszki konfer", "gruszka lukas", "gruszki luz", "gruszka luz"),
    "lemon" to listOf("cytryna luz", "cytryny luz", "cytryny siatk"),
    "orange" to listOf("pomarancze deser", "pomarancza luz", "pomarancze luz", "pomarancze siatk"),
    "mandarin" to listOf("mandarynki luz", "mandarynka luz", "klementynki"),
    "berries" to listOf(
      "borowka ameryk", "borowki ameryk", "truskawki polsk", "truskawka kosz", "truskawki luz", "maliny swiez"
    ),
    "grapes" to listOf("winogrona jasn", "winogrona bezpestk", "winogrona ciemn", "winogrono luz"),
    "peach" to listOf("brzoskwinia luz", "brzoskwinie", "nektarynki luz", "nektarynka"),
    "plum" to listOf("sliwki polsk", "sliwka wegierk", "sliwki luz"),
    "kiwi" to listOf("kiwi szt", "kiwi luz", "kiwi koszyk"),
    "pineapple" to listOf("ananas swiez", "ananas szt"),
    "watermelon" to listOf("arbuz luz", "arbuz bezpestk", "melon zolt", "melon ziel"),
    "oatmeal" to listOf("platki owsian", "platki gorsk", "platki blyskaw"),
    "buckwheat" to listOf("kasza grycz", "gryczana prazon", "kasza biala grycz"),
    "rice" to listOf("ryz bialy", "ryz basmati", "ryz jasmin", "ryz parboiled", "ryz dlugoz"),
    "pasta" to listOf("makaron spagh", "makaron swider", "makaron penne", "makaron kokard", "makaron nitki", "combino makaron", "lubella makaron"),
    // Leading/trailing spaces mark word boundaries: " maka " is flour, never "makaron".
    "flour" to listOf(
      "maka pszen", "maka tortow", "maka poznan", "maka luksus", "maka krupcz", "maka chleb", "maka zytn",
      "maka orkisz", "maka razow", "maka pelnoziarn", " maka "
    ),
    // Loaves: Polish receipts print the Ukrainian "батон" as BAGIETKA / WEKA / BUŁKA PARYSKA.
    "bread" to listOf(
      "chleb tost", "chleb balton", "chleb zytn", "chleb wiejsk", "chleb kroj", "chleb razow", "chleb slonecz",
      "chleb", "baltonowsk", "bagietk", "polbagietk", " weka ", "bulka paryska", "pieczywo", "razowiec",
      // Biedronka's toast loaves print as "Tost Maślany" / "Tost pszenny"
      "tost maslan", "tost pszen"
    ),
    "breadcrumbs" to listOf("bulka tarta", "bulki tarte"),
    "rolls" to listOf(
      "kajzerka", "bulka pszen", "bulka graham", "bulka poznan", "bulka wieloziarn", "ciabatta",
      "kajzer", "grahamk", "bajgiel", "bagel", " bulka ", " bulki "
    ),
    "pierogi_frozen" to listOf("pierogi rusk", "pierogi z mies", "pierogi z kapust", "nasze smaki pierogi", "pierogi", "pierozk"),
    "oil" to listOf("olej rzepak", "olej kujawsk", "olej slonecz", "oliwa z oliw", "olej wyhorny"),
    "tomato_passata" to listOf(
      "passata pomid", "przecier pomid", "koncentrat pomid", "przecier lowicz", "pudliszki koncentr",
      "sos basil", "sos pomidor", "sos barilla", "sos bologn"
    ),
    "ketchup" to listOf("ketchup lagod", "ketchup pikant", "ketchup pudlisz", "ketchup kotlin", "ketchup roleski"),
    "mayo" to listOf("majonez dekor", "majonez kieleck", "majonez winiary", "majonez winary", "majonez stołow"),
    "mustard" to listOf("musztarda sarep", "musztarda stolow", "musztarda franc", "musztarda delik"),
    // Before "sugar": icing sugar is its own product, and "cukier puder" must not read as plain sugar.
    "powdered_sugar" to listOf("cukier puder"),
    "sugar" to listOf("cukier bialy", "cukier kryszt", "polski cukier", "cukier slodka"),
    "cocoa" to listOf("kakao decomor", "kakao ciemne", "kakao natural", "kakao"),
    "salt" to listOf("sol warzon", "sol jodow", "sol kuchen", "sol morsk", "sol kamien"),
    "black_pepper" to listOf("pieprz czarn", "pieprz mielon", "pieprz ziarn"),
    "honey" to listOf("miod wielokw", "miod lipow", "miod rzepak", "miod akacj"),
    "coffee" to listOf("kawa mielon", "kawa ziarn", "kawa rozpusz", "jacobs kronung", "mk cafe", "tchibo family"),
    "tea" to listOf("herbata czarn", "herbata zielon", "herbata lipton", "herbata remsey", "herbata minutk"),
    "water" to listOf("woda niegaz", "woda gazow", "woda lekko gaz", "zywiec zdroj", "cisowianka", "muszynianka", "polaris woda"),
    "juice" to listOf("sok jablk", "sok pomaran", "sok 100", "sok tymbark", "sok hortex", "sok riviva")
  )

  // "NON-FISCAL RECEIPT" / "PARAGON NIEFISKALNY": the header of a Moja Biedronka digital e-receipt.
  private val headerMarkerRx = Regex(
    """PARAG[O0]N\s+F[I1L]SKALNY|^\s*F[I1L]SKALNY\s*$|NON-?F[I1L]SCAL\s+RECEIPT|PARAG[O0]N\s+N[I1L]EF[I1L]SKALNY""",
    RegexOption.IGNORE_CASE
  )

  private val headerMetadataSkipRx = Regex(
    """(\bNIP[\s:.-]*\d|\bSP\.\s*Z\s*O\.?\s*O|\bS\.A\.\b|JERONIMO\s+MARTINS|SKLEP\s+BIEDRONKA|LIDL\s+SP|KAUFLAND\s+POLSKA|DINO\s+POLSKA|MARKET\s+DINO|AUCHAN\s+POLSKA|^\s*UL\.|^\s*AL\.|\b\d{2}-\d{3}\b\s+[A-ZĄĆĘŁŃÓŚŹŻ]|^\s*\d{4}[-./]\d{2}[-./]\d{2}|\bNR\s+SYS|\bKASA\s*\d|\bKASJER)""",
    RegexOption.IGNORE_CASE
  )

  private val footerMarkerRx = Regex(
    """(SPRZEDA[ŻZ]\s+OPODATK|^\s*SP\.?\s*OP\.?\s*[A-G]|^\s*PTU\s+[A-G]\b|^\s*SUMA\s+PTU\b|^\s*PODATEK\s+PTU\b|^\s*SUMA\s*(?:PLN|:|\d)|\bSUMA\s+PLN\b|^\s*RAZEM\b|\bDO\s+ZAP[ŁL]ATY\b|^\s*GOT[ÓO]WKA\b|^\s*KARTA\s+P[ŁL]AT|^\s*ROZLICZENIE\s+P[ŁL]AT)""",
    RegexOption.IGNORE_CASE
  )

  /**
   * A bare "NIEFISKALNY" only ends the item list when nothing stronger does: on a Moja Biedronka
   * e-receipt that word sits in the *header*, above the first product.
   */
  private val weakFooterMarkerRx = Regex("""^\s*NIEFISKALNY\b""", RegexOption.IGNORE_CASE)

  private val discountOrRebateRx = Regex(
    """(^\s*OPUST\b|^\s*RABAT\b|^\s*ZNI[ŻZ]KA\b|^\s*PROMOCJA\b|^\s*DISCOUNT\b|CENA\s+PO\s+OPU|RABAT\s+LIDL|LIDL\s+PLUS|MOJA\s+BIEDRONKA|KAUFLAND\s+CARD|SKARBONKA|UPUST\b)""",
    RegexOption.IGNORE_CASE
  )

  /** A lone amount such as "1.49C" printed under a discount line: the price after the discount. */
  private val standalonePriceRx = Regex("""^\s*(\d+[.,]\d{2})\s*[A-G]?\s*$""")

  /**
   * A wrapped pack-size tail of the previous item: the Moja Biedronka app breaks
   * "Tost Maślany 500g" after the price column and prints "500g" on its own line
   * (also "kg", "150g", "0ml", "400 g", "pak").
   */
  private val wrappedPackSuffixRx = Regex(
    """^\d*\s*(?:kg|g|ml|l|szt\.?|pak|op\.?|opak\.?)$""",
    RegexOption.IGNORE_CASE
  )

  private val voidStornoRx = Regex(
    """(\bSTORNO\b|\bANULOWAN|\bWYCOFAN)""",
    RegexOption.IGNORE_CASE
  )

  private val nonFoodSkipRx = Regex(
    """(REKLAM[ÓO]WKA|TORBA\s+(?:FOLIOW|PAPIEROW|ZAKUP|EKO|BAWE|CHLODN)|SIATKA\s+ZAKUP|OP[ŁL]ATA\s+RECYKL|OP[ŁL]\.?\s*RECYKL|\bKAUCJA\b|DO[ŁL]ADOWANIE|KARTA\s+PODARUNK)""",
    RegexOption.IGNORE_CASE
  )

  // ---- Food eaten as bought (pastries, sweets, snacks, food to go) ----
  // All patterns run on normalizeReceiptKey() output: lowercase, no diacritics, words split by single spaces.

  /**
   * Sweet pastries and cakes, wherever the word sits ("7DAYS CROISSANT", "ROGALIK Z JABŁKIEM").
   * Whole words where a longer word is a cooking product: "tortilla", "twaróg sernikowy", "bezalkoholowe".
   */
  private val sweetBakeryRx = Regex(
    """\b(?:crois|rogal|drozdzowk|paczek|paczki|paczus|donut|muffin|babeczk|ptys|eklerk|jagodzian|szarlotk|""" +
      """makowiec|strucl|brownie|torcik|ciastk|ciastecz|herbatnik|wafel|wafl|gofr|precel|precl|pierniczk)|""" +
      """\b(?:sernik|sernika|tort|torty|keks|piernik|pierniki|beza|bezy)\b"""
  )

  /** Bread words: plain bread stays in the pantry unless it carries a sweet filling. */
  private val breadWordRx = Regex("""\b(?:chleb|bulk|bulecz|bagietk|polbagietk|weka|kajzer|grahamk|ciabatt|bajgiel|bagel)""")
  private val sweetFillingRx = Regex(
    """\b(?:slodk|budyn|cynamon|z dzem|z marmolad|z serem|z jabl|jablkow|z jagod|jagodow|z czekolad|czekoladow|""" +
      """kakaow|z kremem|z nadzien|nadziew|z owoc|owocow|z wisn|wisniow|z truskaw|truskawkow|z rodzynk|z kruszonk|""" +
      """lukrow|waniliow|z nutell|drozdzow)"""
  )

  /** Sweets and salty snacks; chocolate counts only as the product itself, not "jogurt z czekoladą". */
  private val snackRx = Regex(
    """\b(?:chips|czips|prazynk|popcorn|nachos|krakers|paluszki slon|czekoladk|cukierk|lizak|zelk|draze|pralin|""" +
      """bombonier|gum[ay] do zucia)|(?<!\bz )\bczekolada\b|""" +
      """\b(?:baton|batonik|batoniki|batony|chrupki|lody|snickers|twix|bounty|kit ?kat|prince polo|grzeski|kinder|""" +
      """milka|ferrero|raffaello|toffifee|merci|skittles|haribo|mentos|orbit|tic ?tac|pringles|lay ?s|crunchips|""" +
      """cheetos|doritos|magnum|algida|grycan|zielona budka)\b"""
  )

  /** Ready meals and food or drinks to go. Nominative "pizza" only: "mąka do pizzy" stays flour. */
  private val readyMealRx = Regex(
    """\b(?:zapiekank[aiy]?|kanapk[aiy]?|hot ?dog|kebab|wrap z|sushi|salatk[aiy]?|surowk[aiy]?|pizza|zupa|zupka|""" +
      """latte|cappuccino|americano|flat white|frappe)\b"""
  )
  private val toGoRx = Regex("""\bna wynos\b""")

  /** Dairy desserts and flavoured yoghurts or kefirs; natural ones are cooking staples. */
  private val dairyDessertRx = Regex(
    """\b(?:serek homog|danio\b|deser\b|deserek|monte\b|jogurt pitny|actimel|danonk)|""" +
      """\b(?:jogurt\w*|skyr\w*|kefir\w*|maslank\w*|serek|serki)\b.*\b(?:owoc|truskaw|brzoskw|wisn|malin|jagod|""" +
      """borowk|wanil|czekolad|kakao|cytryn|mango|banan|kokos|stracciatel|karmel|musli|granol|zboz|pitn|smakow)"""
  )

  /** What a product is for ("przyprawa do piernika", "mąka do pizzy") is not what it is. */
  private val purposeSplitRx = Regex("""\s(?:do|na)\s""")

  /** Non-food the leaflet classifier does not cover: tobacco, lottery, press, tickets. */
  private val extraNonFoodRx = Regex("""\b(?:papieros|tyton|heets|terea|iqos|marlboro|lotto|zdrapk|gazeta|czasopism|bilet)""")

  // ---- Look-alike products that must not stand for a cooking ingredient ----

  /** Per ingredient: names that look like it but are another product ("masło orzechowe" is not butter). */
  private val excludedLookAlikes: Map<String, Regex> = mapOf(
    "butter" to Regex("""\bmasl[oa] (?:orzech|arachid|shea|kakao)|\bmaslan"""),
    "milk" to Regex(
      """\bmleko (?:kokos|owsian|sojow|migdal|ryzow|roslin|zageszcz|skondens|w proszku|czekolad|kakao|truskaw|banan|wanil)|""" +
        """\bmleczk|\bmleczn|\bnapoj"""
    ),
    "bread" to Regex("""\bkwas chleb|\bmaka\b|\bzakwas|\bprzypraw|\bchlebow"""),
    "rolls" to Regex("""\bbulk[aiy] tart|\bmaka\b"""),
    "hard_cheese" to Regex("""\bserek|\bsernik|\bserow"""),
    "coffee" to Regex("""\bcukierk|\blatte\b|\bcappuccino\b"""),
    "yogurt" to Regex("""\bjogurt pitny""")
  )

  /** Processed products named after a fruit or vegetable: tomato juice is not tomatoes, pumpkin seeds are not pumpkin. */
  private val processedProduceRx = Regex(
    """\b(?:sok|soki|nektar|napoj|syrop|dzem|konfitur|powidl|kompot|lemoniad|herbat\w*|zupa|zupka|sos|mus|musy|musik|""" +
      """przecier|platki|galaretk|kisiel|budyn|przypraw\w*|aromat|pestk\w*|suszon\w*|kandyzow\w*|liofiliz\w*|chips\w*|chrupk\w*)\b"""
  )

  /** Words after which the name lists a filling or purpose: "pierogi z serem" are pierogi, not cheese. */
  private val qualifierSplitRx = Regex("""\s(?:z|ze|w|we|na|do|o smaku)\s""")

  private fun isExcludedLookAlike(ingredientId: String?, aisle: AisleCategory?, normKey: String): Boolean {
    if (ingredientId == null) return false
    if (excludedLookAlikes[ingredientId]?.containsMatchIn(normKey) == true) return true
    return aisle == AisleCategory.VEG_FRUIT && processedProduceRx.containsMatchIn(normKey)
  }

  /** True for food that is eaten as bought and never cooked with. */
  fun isReadyToEat(titleRaw: String): Boolean = isReadyToEatKey(normalizeReceiptKey(titleRaw))

  private fun isReadyToEatKey(normKey: String): Boolean {
    if (normKey.isBlank()) return false
    if (toGoRx.containsMatchIn(normKey)) return true
    val product = normKey.split(purposeSplitRx, limit = 2).first()
    return sweetBakeryRx.containsMatchIn(product) ||
      snackRx.containsMatchIn(product) ||
      readyMealRx.containsMatchIn(product) ||
      dairyDessertRx.containsMatchIn(product) ||
      (breadWordRx.containsMatchIn(product) && sweetFillingRx.containsMatchIn(product))
  }

  /**
   * Whether a receipt line should be hidden from the pantry review, and why. Plain bread and rolls are kept;
   * a line that matches a known cooking product by its receipt abbreviation is never treated as non-food.
   */
  fun skipReasonFor(titleRaw: String, catalog: List<CanonicalIngredient>): ReceiptSkipReason? {
    val normKey = normalizeReceiptKey(titleRaw)
    if (normKey.isBlank()) return null
    if (isReadyToEatKey(normKey)) return ReceiptSkipReason.READY_TO_EAT
    if (extraNonFoodRx.containsMatchIn(normKey)) return ReceiptSkipReason.NON_FOOD
    if (abbreviationRuleMatch(titleRaw, normKey, catalog) != null) return null
    return when (GroceryClassifier.classify(titleRaw)) {
      GroceryClassifier.Kind.NON_FOOD -> ReceiptSkipReason.NON_FOOD
      GroceryClassifier.Kind.ALCOHOL -> ReceiptSkipReason.ALCOHOL
      else -> null
    }
  }

  private fun abbreviationRuleMatch(
    titleRaw: String,
    normKey: String,
    catalog: List<CanonicalIngredient>
  ): CanonicalIngredient? {
    val exactFolded = foldPolishDiacritics(splitGluedWords(titleRaw)).trim()
    val padded = " $normKey "
    for ((ingId, patterns) in receiptAbbreviationRules) {
      if (patterns.none { pat -> exactFolded.contains(pat) || padded.contains(pat) }) continue
      val c = catalog.firstOrNull { it.id == ingId } ?: continue
      if (isExcludedLookAlike(c.id, c.aisle, normKey)) continue
      return c
    }
    return null
  }

  private fun exactLearnedMapping(
    titleRaw: String,
    userDictionary: Map<String, LearnedReceiptMapping>
  ): LearnedReceiptMapping? =
    userDictionary[normalizeReceiptKey(titleRaw)] ?: userDictionary[foldPolishDiacritics(titleRaw).trim()]

  private val sumaAmountRx = Regex(
    """(?:SUMA\s*(?:PLN)?|RAZEM\s*(?:PLN)?|DO\s+ZAP[ŁL]ATY)\s*[:=]?\s*(\d+[.,]\d{2})""",
    RegexOption.IGNORE_CASE
  )

  // Pure continuation line: e.g. "  2 * 3,29   6,58 C" or "0,645 kg x 6,99 = 4,51C"
  private val pureQtyPriceContinuationRx = Regex(
    """^\s*(\d+(?:[.,]\d{1,3})?)\s*(?:szt\.?|kg|g|l|op\.?)?\s*[*xX×]\s*(\d+[.,]\d{2})(?:\s*=?\s*(\d+[.,]\d{2}))?\s*[A-G]?\s*$""",
    RegexOption.IGNORE_CASE
  )

  // Inline qty * unitPrice [total] [VAT]: e.g. "MLEKO UHT 3,2% 1L  2 * 3,49  6,98 C"
  private val inlineQtyPriceRx = Regex(
    """^(.*?)\s+(\d+(?:[.,]\d{1,3})?)\s*(?:szt\.?|kg|g|l|op\.?)?\s*[*xX×]\s*(\d+[.,]\d{2})(?:\s*=?\s*(\d+[.,]\d{2}))?\s*[A-G]?\s*$""",
    RegexOption.IGNORE_CASE
  )

  // Fallback single-price line: e.g. "CHLEB WIEJSKI 500G   4,49 C"
  private val trailingSinglePriceRx = Regex(
    """^(.*?)\s+(\d+[.,]\d{2})\s*[A-G]?\s*$"""
  )

  private val negativeAmountRx = Regex("""(-\s*\d+[.,]\d{2}|\d+[.,]\d{2}\s*-)\s*[A-G]?\s*$""")

  // Embedded pack size in title: e.g. "1L", "1,5L", "500ML", "200G", "1,5KG", "10SZT"
  private val embeddedPackRx = Regex(
    """(?<!\d[.,])(\d+(?:[.,]\d+)?)\s*(kg|g|ml|l|szt\.?)\b""",
    RegexOption.IGNORE_CASE
  )

  // ---- Precompiled patterns -------------------------------------------------------------------
  // Every Regex used while parsing is a property: a 15-line receipt runs fuzzy matching over 492
  // catalog entries, so a `Regex(...)` built inside a loop would be compiled hundreds of
  // thousands of times and freeze the UI thread.

  private val combiningMarksRx = Regex("""\p{Mn}+""")
  private val trailingVatLowerRx = Regex("""\s+[a-g]$""")
  private val trailingVatUpperRx = Regex("""\s+[A-G]$""")
  private val percentageRx = Regex("""\b\d+(?:[.,]\d+)?\s*%""")
  private val packWeightRx = Regex("""\b\d+(?:[.,]\d+)?\s*(?:kg|g|ml|l|szt\.?|op\.?|opak\.?)\b""")
  private val looseWeightWordRx = Regex("""\b(?:luz|na wage|waga)\b""")
  private val nonKeyCharRx = Regex("""[^a-z0-9]+""")
  private val whitespaceRx = Regex("""\s+""")
  private val anyAmountRx = Regex("""(\d+[.,]\d{2})""")
  private val dinoWordRx = Regex("""\bdino\b""")
  private val fractionalKgWordRx = Regex("""\b(luz|na wage|waga)\b""")
  private val kgInLineRx = Regex("""\d+[.,]\d+\s*kg\b""")
  private val threeDecimalsRx = Regex("""^\d+[.,]\d{3}$""")

  // CamelCase and glued word/digit boundaries, as printed by the Moja Biedronka app:
  // "MąkaT450PlonNat1kg" -> "Mąka T450 Plon Nat 1kg", "MajonezWinary500ml" -> "Majonez Winary 500ml".
  private val lowerUpperRx = Regex("""([a-ząćęłńóśźż])([A-ZĄĆĘŁŃÓŚŹŻ])""")
  private val digitUpperRx = Regex("""(\d)([A-ZĄĆĘŁŃÓŚŹŻ])""")
  private val lowerDigitRx = Regex("""([a-ząćęłńóśźż])(\d)""")

  /** Splits names the printer glued together, so "SosBasilBarilla" reads as "Sos Basil Barilla". */
  fun splitGluedWords(raw: String): String =
    lowerDigitRx.replace(digitUpperRx.replace(lowerUpperRx.replace(raw, "$1 $2"), "$1 $2"), "$1 $2")

  fun foldPolishDiacritics(raw: String): String {
    val sb = StringBuilder(raw.length)
    var hasNonAscii = false
    for (ch in raw.lowercase()) {
      val mapped = when (ch) {
        'ł' -> 'l'
        'ś' -> 's'
        'ż', 'ź' -> 'z'
        'ć' -> 'c'
        'ń' -> 'n'
        'ą' -> 'a'
        'ę' -> 'e'
        'ó', 'ø' -> 'o'
        'á', 'à', 'ä', 'â', 'ã', 'å' -> 'a'
        'é', 'è', 'ë', 'ê' -> 'e'
        'í', 'ì', 'ï', 'î' -> 'i'
        'ô', 'ö', 'ò', 'õ' -> 'o'
        'ú', 'ù', 'ü', 'û' -> 'u'
        'ý' -> 'y'
        'ñ' -> 'n'
        'ç' -> 'c'
        'š' -> 's'
        'ž' -> 'z'
        else -> ch
      }
      if (mapped.code > 127) hasNonAscii = true
      sb.append(mapped)
    }
    val folded = sb.toString()
    // Only pay for Unicode decomposition when something non-ASCII (e.g. Cyrillic) is still there.
    if (!hasNonAscii) return folded
    return combiningMarksRx.replace(Normalizer.normalize(folded, Normalizer.Form.NFD), "")
  }

  /**
   * Produces a stable lookup key for user correction dictionary learning:
   * splits glued words, folds Polish diacritics, removes percentages, weights, VAT codes,
   * and extra punctuation.
   */
  fun normalizeReceiptKey(rawProductTitle: String): String {
    var s = foldPolishDiacritics(splitGluedWords(rawProductTitle))
    // Remove trailing single VAT letter (A/B/C/D)
    s = s.replace(trailingVatLowerRx, "")
    // Remove percentages like 3,2% or 18%
    s = s.replace(percentageRx, " ")
    // Remove pack weights like 500g, 1l, 1,5kg, 10szt
    s = s.replace(packWeightRx, " ")
    // Remove standalone LUZ / WAGA / KL M / KL L
    s = s.replace(looseWeightWordRx, " ")
    s = s.replace(nonKeyCharRx, " ")
    return s.trim().replace(whitespaceRx, " ")
  }

  private fun trigramCounts(s: String): Map<String, Int> {
    if (s.isEmpty()) return emptyMap()
    val padded = "  $s "
    val counts = HashMap<String, Int>(padded.length * 2)
    for (i in 0..padded.length - 3) {
      val tri = padded.substring(i, i + 3)
      counts[tri] = (counts[tri] ?: 0) + 1
    }
    return counts
  }

  /** Sørensen–Dice overlap of two already-built trigram bags. */
  private fun diceFromCounts(a: Map<String, Int>, aTotal: Int, b: Map<String, Int>, bTotal: Int): Double {
    if (aTotal == 0 || bTotal == 0) return 0.0
    var intersection = 0
    for ((k, va) in a) intersection += min(va, b[k] ?: 0)
    return (2.0 * intersection) / (aTotal + bTotal).toDouble()
  }

  fun trigramSimilarity(aRaw: String, bRaw: String): Double {
    val a = foldPolishDiacritics(aRaw).trim()
    val b = foldPolishDiacritics(bRaw).trim()
    if (a.isEmpty() || b.isEmpty()) return 0.0
    if (a == b) return 1.0
    val ta = trigramCounts(a)
    val tb = trigramCounts(b)
    return diceFromCounts(ta, ta.values.sum(), tb, tb.values.sum())
  }

  fun levenshteinDistance(aRaw: String, bRaw: String): Int =
    levenshteinOnFolded(foldPolishDiacritics(aRaw).trim(), foldPolishDiacritics(bRaw).trim())

  /** [a] and [b] must already be folded and trimmed. */
  private fun levenshteinOnFolded(a: String, b: String): Int {
    if (a == b) return 0
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length

    val s1 = if (a.length <= b.length) a else b
    val s2 = if (a.length <= b.length) b else a
    var prev = IntArray(s1.length + 1) { it }
    var curr = IntArray(s1.length + 1)

    for (j in 1..s2.length) {
      curr[0] = j
      val c2 = s2[j - 1]
      for (i in 1..s1.length) {
        val cost = if (s1[i - 1] == c2) 0 else 1
        curr[i] = minOf(
          curr[i - 1] + 1,
          prev[i] + 1,
          prev[i - 1] + cost
        )
      }
      val tmp = prev
      prev = curr
      curr = tmp
    }
    return prev[s1.length]
  }

  fun normalizedLevenshteinSimilarity(aRaw: String, bRaw: String): Double =
    levenshteinSimilarityOnFolded(foldPolishDiacritics(aRaw).trim(), foldPolishDiacritics(bRaw).trim())

  /** [a] and [b] must already be folded and trimmed. */
  private fun levenshteinSimilarityOnFolded(a: String, b: String): Double {
    val maxLen = max(a.length, b.length)
    if (maxLen == 0) return 1.0
    return 1.0 - (levenshteinOnFolded(a, b).toDouble() / maxLen.toDouble())
  }

  /**
   * The highest [levenshteinSimilarityOnFolded] two strings of these lengths can reach: the edit
   * distance is at least their length difference. Used to skip the O(n·m) matrix for pairs that
   * cannot beat the best score found so far.
   */
  private fun levenshteinSimilarityCeiling(aLen: Int, bLen: Int): Double {
    val maxLen = max(aLen, bLen)
    if (maxLen == 0) return 1.0
    return 1.0 - (kotlin.math.abs(aLen - bLen).toDouble() / maxLen.toDouble())
  }

  fun detectStoreFromReceipt(rawText: String): String? {
    val folded = foldPolishDiacritics(rawText)
    return when {
      folded.contains("jeronimo martins") || folded.contains("biedronka") -> "biedronka"
      folded.contains("lidl") -> "lidl"
      folded.contains("kaufland") -> "kaufland"
      folded.contains("dino polska") || folded.contains("market dino") || dinoWordRx.containsMatchIn(folded) -> "dino"
      folded.contains("auchan") -> "auchan"
      else -> null
    }
  }

  private data class RawExtractedItem(
    val rawSource: String,
    /** Grows when the printer wrapped the pack size onto the next line ("Tost Maślany" + "500g"). */
    var titleRaw: String,
    val receiptMultiplier: Double,
    val isWeightedKg: Boolean,
    val unitPricePln: Double?,
    var lineTotalPln: Double?
  )

  fun parseReceipt(
    rawText: String,
    catalog: List<CanonicalIngredient>,
    userDictionary: Map<String, LearnedReceiptMapping> = emptyMap()
  ): ParsedPolishReceipt {
    val allLines = rawText.lines().map { normalizeOcrLine(it.trim()) }.filter { it.isNotBlank() }
    if (allLines.isEmpty()) {
      return ParsedPolishReceipt(detectedStoreId = null, items = emptyList(), totalPln = null)
    }

    val detectedStore = detectStoreFromReceipt(rawText)

    // 1. Locate header boundary (after PARAGON FISKALNY if present)
    val headerIdx = allLines.indexOfFirst { headerMarkerRx.containsMatchIn(it) }
    val startIdx = if (headerIdx >= 0) headerIdx + 1 else 0

    // 2. Locate footer boundary (before SUMA PLN / SPRZEDAŻ OPODATKOWANA / PTU)
    var footerIdx = allLines.size
    for (i in startIdx until allLines.size) {
      if (footerMarkerRx.containsMatchIn(allLines[i])) {
        footerIdx = i
        break
      }
    }
    if (footerIdx == allLines.size) {
      for (i in startIdx until allLines.size) {
        if (weakFooterMarkerRx.containsMatchIn(allLines[i])) {
          footerIdx = i
          break
        }
      }
    }

    // Extract receipt total from footer (or anywhere after startIdx)
    var receiptTotal: Double? = null
    for (i in footerIdx until allLines.size) {
      val m = sumaAmountRx.find(allLines[i])
      if (m != null) {
        receiptTotal = m.groupValues[1].replace(',', '.').toDoubleOrNull()
        if (receiptTotal != null) break
      }
    }

    // 3. Parse item lines between startIdx and footerIdx (supporting 1-line & 2-line Polish items)
    val extracted = ArrayList<RawExtractedItem>()
    var pendingTitleLine: String? = null
    // Set by an OPUST / RABAT / Discount line, so the lone "1.49C" printed under it on a
    // Moja Biedronka e-receipt is read as the price after the discount, not as a new product.
    var afterDiscountLine = false

    for (i in startIdx until footerIdx) {
      val line = allLines[i]

      // Skip obvious store header lines when PARAGON FISKALNY was cropped out
      if (headerIdx < 0 && extracted.isEmpty() && headerMetadataSkipRx.containsMatchIn(line)) {
        continue
      }

      // Handle STORNO / voided lines
      if (voidStornoRx.containsMatchIn(line)) {
        pendingTitleLine = null
        afterDiscountLine = false
        val cleanedVoid = normalizeReceiptKey(line.replace(voidStornoRx, " "))
        if (cleanedVoid.isNotBlank()) {
          val matchIdx = extracted.indexOfLast {
            val k = normalizeReceiptKey(it.titleRaw)
            k.contains(cleanedVoid) || cleanedVoid.contains(k)
          }
          if (matchIdx >= 0) extracted.removeAt(matchIdx)
          else if (extracted.isNotEmpty()) extracted.removeAt(extracted.lastIndex)
        } else if (extracted.isNotEmpty()) {
          extracted.removeAt(extracted.lastIndex)
        }
        continue
      }

      // Handle OPUST / RABAT / Discount / negative discount lines
      if (discountOrRebateRx.containsMatchIn(line) || negativeAmountRx.containsMatchIn(line)) {
        pendingTitleLine = null
        afterDiscountLine = true
        val negMatch = anyAmountRx.findAll(line).lastOrNull()
        val discVal = negMatch?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
        if (discVal != null && extracted.isNotEmpty()) {
          val last = extracted.last()
          if (last.lineTotalPln != null && discVal < last.lineTotalPln!!) {
            last.lineTotalPln = KitchenEngine.roundQty(last.lineTotalPln!! - discVal)
          }
        }
        continue
      }

      // A lone amount under a discount line ("1.49C"): the price actually paid. It is an absolute
      // amount, so assigning it can never subtract the discount twice — and it is never a product.
      val standalonePrice = standalonePriceRx.matchEntire(line)
      if (standalonePrice != null) {
        if (afterDiscountLine && extracted.isNotEmpty()) {
          val paid = standalonePrice.groupValues[1].replace(',', '.').toDoubleOrNull()
          if (paid != null && paid > 0.0) extracted.last().lineTotalPln = KitchenEngine.roundQty(paid)
        }
        afterDiscountLine = false
        continue
      }

      // Check if line is a pure 2nd-line qty * price continuation
      val contMatch = pureQtyPriceContinuationRx.matchEntire(line)
      if (contMatch != null) {
        afterDiscountLine = false
        val pending = pendingTitleLine
        if (pending != null) {
          val mult = contMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 1.0
          val uPrice = contMatch.groupValues[2].replace(',', '.').toDoubleOrNull()
          val tot = contMatch.groupValues[3].replace(',', '.').toDoubleOrNull()
            ?: (if (uPrice != null) KitchenEngine.roundQty(mult * uPrice) else null)
          val isWeighted = isFractionalKg(contMatch.groupValues[1], line, pending)
          if (!nonFoodSkipRx.containsMatchIn(pending)) {
            extracted.add(
              RawExtractedItem(
                rawSource = "$pending  $line",
                titleRaw = stripTrailingVat(pending),
                receiptMultiplier = mult,
                isWeightedKg = isWeighted,
                unitPricePln = uPrice,
                lineTotalPln = tot
              )
            )
          }
          pendingTitleLine = null
        }
        continue
      }

      // Check single-line item with inline "qty * unitPrice [total] [VAT]"
      val inlineMatch = inlineQtyPriceRx.matchEntire(line)
      if (inlineMatch != null) {
        pendingTitleLine = null
        afterDiscountLine = false
        val rawTitle = stripTrailingVat(inlineMatch.groupValues[1].trim())
        if (rawTitle.length >= 2 && !nonFoodSkipRx.containsMatchIn(rawTitle)) {
          val multStr = inlineMatch.groupValues[2]
          val mult = multStr.replace(',', '.').toDoubleOrNull() ?: 1.0
          val uPrice = inlineMatch.groupValues[3].replace(',', '.').toDoubleOrNull()
          val tot = inlineMatch.groupValues[4].replace(',', '.').toDoubleOrNull()
            ?: (if (uPrice != null) KitchenEngine.roundQty(mult * uPrice) else null)
          val isWeighted = isFractionalKg(multStr, line, rawTitle)
          extracted.add(
            RawExtractedItem(
              rawSource = line,
              titleRaw = rawTitle,
              receiptMultiplier = mult,
              isWeightedKg = isWeighted,
              unitPricePln = uPrice,
              lineTotalPln = tot
            )
          )
        }
        continue
      }

      // Check single-price line: "PRODUCT NAME 4,99 C"
      val singlePriceMatch = trailingSinglePriceRx.matchEntire(line)
      if (singlePriceMatch != null) {
        pendingTitleLine = null
        afterDiscountLine = false
        val rawTitle = stripTrailingVat(singlePriceMatch.groupValues[1].trim())
        val price = singlePriceMatch.groupValues[2].replace(',', '.').toDoubleOrNull()
        val hasLetters = rawTitle.count { it.isLetter() } >= 3
        if (hasLetters && price != null && price in 0.20..999.0 && !nonFoodSkipRx.containsMatchIn(rawTitle)) {
          extracted.add(
            RawExtractedItem(
              rawSource = line,
              titleRaw = rawTitle,
              receiptMultiplier = 1.0,
              isWeightedKg = false,
              unitPricePln = price,
              lineTotalPln = price
            )
          )
        }
        continue
      }

      // A wrapped pack-size tail of the item above ("Tost Maślany …" / "500g"): it belongs to that
      // item's name, so the printed size still lands in the quantity instead of being lost.
      if (extracted.isNotEmpty() && pendingTitleLine == null && wrappedPackSuffixRx.matches(line)) {
        afterDiscountLine = false
        extracted.last().let { it.titleRaw = joinWrappedSuffix(it.titleRaw, line) }
        continue
      }

      // Otherwise, if line has letters (at least 3) and isn't non-food, hold it as pending 1st line of a 2-line item
      if (line.count { it.isLetter() } >= 3 && !nonFoodSkipRx.containsMatchIn(line)) {
        pendingTitleLine = stripTrailingVat(line)
        afterDiscountLine = false
      }
    }

    val resolvedItems = ArrayList<RecognizedReceiptLine>(extracted.size)
    val skippedItems = ArrayList<RecognizedReceiptLine>()
    for (raw in extracted) {
      // A name the user corrected by hand is never hidden, even if it looks like a pastry or snack
      val reason = if (exactLearnedMapping(raw.titleRaw, userDictionary) != null) null else skipReasonFor(raw.titleRaw, catalog)
      if (reason == null) {
        resolvedItems += resolveReceiptItem(raw, catalog, userDictionary)
      } else {
        skippedItems += hiddenReceiptLine(raw, reason)
      }
    }

    return ParsedPolishReceipt(
      detectedStoreId = detectedStore,
      items = resolvedItems,
      totalPln = receiptTotal,
      skippedItems = skippedItems
    )
  }

  private val splitDecimalRx = Regex("""(?<=\d)\s*([.,])\s+(?=\d{2}(?!\d))|(?<=\d)\s+([.,])\s*(?=\d{2}(?!\d))""")
  private val noisyNumberRx = Regex("""(?<![A-Za-zĄĆĘŁŃÓŚŹŻąćęłńóśźż])[0-9OoIlS]{1,4}[.,][0-9OoIlS]{2,3}(?![A-Za-zĄĆĘŁŃÓŚŹŻąćęłńóśźż])""")

  /**
   * Repairs typical OCR damage in price/quantity columns of crumpled or low-contrast receipts:
   * "3 ,49" / "3, 49" -> "3,49" and look-alike letters inside numbers ("O,99" -> "0,99", "l,49" -> "1,49").
   */
  fun normalizeOcrLine(line: String): String {
    if (line.isEmpty()) return line
    var out = splitDecimalRx.replace(line) { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }
    out = noisyNumberRx.replace(out) { m ->
      val token = m.value
      if (token.none { it.isDigit() }) token
      else token.map {
        when (it) {
          'O', 'o' -> '0'
          'I', 'l' -> '1'
          'S' -> '5'
          else -> it
        }
      }.joinToString("")
    }
    return out
  }

  private fun stripTrailingVat(s: String): String =
    s.trim().replace(trailingVatUpperRx, "").trim()

  /**
   * Glues a wrapped pack-size tail back onto the item's name. The printer breaks mid-token, so
   * "MajonezWinary50" + "0ml" is one word again, while "Tost Maślany" + "500g" needs a space.
   */
  private fun joinWrappedSuffix(title: String, suffix: String): String {
    val head = title.trimEnd()
    val tail = suffix.trim()
    if (head.isEmpty()) return tail
    if (tail.isEmpty()) return head
    val glued = (head.last().isDigit() && (tail.first().isDigit() || tail.first().isLetter())) ||
      (head.last().isLetter() && tail.equals("pak", ignoreCase = true))
    return if (glued) head + tail else "$head $tail"
  }

  private fun isFractionalKg(multRaw: String, fullLine: String, titleRaw: String): Boolean {
    val foldedTitle = foldPolishDiacritics(titleRaw)
    val foldedLine = foldPolishDiacritics(fullLine)
    if (fractionalKgWordRx.containsMatchIn(foldedTitle)) return true
    if (kgInLineRx.containsMatchIn(foldedLine)) return true
    // On Polish fiscal printers, 3 decimal places like "0,645" or "1,240" without 'szt' means kg weight
    if (threeDecimalsRx.matches(multRaw.trim())) {
      val v = multRaw.replace(',', '.').toDoubleOrNull() ?: 1.0
      // Note: some printers print "1,000 * 3,49" for 1 szt of packaged goods!
      // Only treat whole ".000" as kg if title explicitly says kg/luz/wag; fractional e.g. 0,645 is always kg!
      if (v % 1.0 != 0.0) return true
    }
    if ((multRaw.contains(',') || multRaw.contains('.')) && (multRaw.replace(',', '.').toDoubleOrNull() ?: 1.0) % 1.0 != 0.0) {
      return true
    }
    return false
  }

  // Multipacks: "JOGURT NAT. 4X150G", "WODA 6x1,5L"
  private val multipackPrefixRx = Regex("""(\d{1,2})\s*[xX×*]\s*$""")

  private fun parseEmbeddedPackSize(titleRaw: String): Pair<Double, UnitCode>? {
    // Find last valid pack size in title (avoiding fat percentages because % isn't matched by embeddedPackRx)
    val matches = embeddedPackRx.findAll(titleRaw).toList()
    val m = matches.lastOrNull() ?: return null
    val num = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
    if (num <= 0.0) return null
    val packs = multipackPrefixRx.find(titleRaw.substring(0, m.range.first))
      ?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 2..48 } ?: 1
    val total = num * packs
    return when (m.groupValues[2].lowercase().trimEnd('.')) {
      "kg" -> KitchenEngine.roundQty(total * 1000.0) to UnitCode.GRAM
      "g" -> KitchenEngine.roundQty(total) to UnitCode.GRAM
      "l" -> KitchenEngine.roundQty(total * 1000.0) to UnitCode.MILLILITER
      "ml" -> KitchenEngine.roundQty(total) to UnitCode.MILLILITER
      "szt" -> KitchenEngine.roundQty(total) to UnitCode.PCS
      else -> null
    }
  }

  /**
   * Weighed items keep their grams. Counted items multiply the printed pack size ("MASŁO 200G  2 x") when the
   * product is kept in grams or millilitres, so a receipt and a barcode scan of the same pack store the same
   * unit and merge into one pantry row. Products kept in pieces (bread, eggs, tomatoes) and names without a
   * printed size keep the receipt's count.
   */
  private fun receiptQuantity(
    raw: RawExtractedItem,
    targetUnit: UnitCode?,
    aisle: AisleCategory? = null
  ): Pair<Double, UnitCode> {
    if (raw.isWeightedKg) {
      // Sold by weight ("0,456 kg x 6,99"): keep the weighed amount in grams
      return KitchenEngine.roundQty(raw.receiptMultiplier * 1000.0) to UnitCode.GRAM
    }
    // Sold by count ("2 x 3,49"): the receipt's quantity column says how many packs
    val count = KitchenEngine.roundQty(raw.receiptMultiplier.coerceAtLeast(1.0))
    val pack = parseEmbeddedPackSize(raw.titleRaw) ?: return count to UnitCode.PCS
    // Multi-piece packs such as "JAJA L 10SZT": count the pieces inside
    if (pack.second == UnitCode.PCS) return KitchenEngine.roundQty(pack.first * count) to UnitCode.PCS
    if (targetUnit == null || KitchenEngine.areUnitsCompatible(targetUnit, pack.second)) {
      return KitchenEngine.roundQty(pack.first * count) to pack.second
    }
    // The receipt printed a weight or volume the catalog unit disagrees with. Trust the receipt for
    // weighed produce ("Pomidor śliwk 500g" against a per-piece entry) and whenever the catalog
    // also measures the product ("Majonez … 500ml" against a 400 g jar) — a half-kilo of tomatoes
    // is not one tomato. Counted staples such as bread keep the receipt's count.
    if (targetUnit != UnitCode.PCS || aisle == AisleCategory.VEG_FRUIT) {
      return KitchenEngine.roundQty(pack.first * count) to pack.second
    }
    return count to UnitCode.PCS
  }

  data class MatchCandidate(
    val canonical: CanonicalIngredient?,
    val learned: LearnedReceiptMapping?,
    val confidence: Double
  )

  fun matchProductToCatalog(
    titleRaw: String,
    catalog: List<CanonicalIngredient>,
    userDictionary: Map<String, LearnedReceiptMapping> = emptyMap()
  ): MatchCandidate {
    val normKey = normalizeReceiptKey(titleRaw)

    // 1. The user's own correction for exactly this name
    exactLearnedMapping(titleRaw, userDictionary)?.let {
      return MatchCandidate(
        canonical = catalog.firstOrNull { c -> c.id == it.ingredientId },
        learned = it,
        confidence = 1.0
      )
    }

    // Pastries, sweets, snacks and food to go never stand for a cooking ingredient ("croissant maślany" is not kefir)
    if (isReadyToEatKey(normKey)) return MatchCandidate(null, null, 0.0)

    // 2. Corrections saved for a shorter or longer version of the name
    if (normKey.isNotEmpty()) {
      for ((savedKey, mapping) in userDictionary) {
        if (savedKey.length >= 5 && (normKey.contains(savedKey) || savedKey.contains(normKey))) {
          val c = catalog.firstOrNull { it.id == mapping.ingredientId }
          if (isExcludedLookAlike(mapping.ingredientId, c?.aisle, normKey)) continue
          return MatchCandidate(canonical = c, learned = mapping, confidence = 0.97)
        }
      }
    }

    // 3. Built-in Polish receipt abbreviation stems
    abbreviationRuleMatch(titleRaw, normKey, catalog)?.let {
      return MatchCandidate(canonical = it, learned = null, confidence = 0.93)
    }

    // 4. Fuzzy search (Trigram Sorensen-Dice + Word-level Normalized Levenshtein) over catalog.
    //    Only the product part of the name counts: "pierogi z serem" are pierogi, not cheese.
    if (normKey.isEmpty()) return MatchCandidate(null, null, 0.0)
    val productKey = normKey.split(qualifierSplitRx, limit = 2).first()
      .takeIf { head -> head.split(' ').any { it.length >= 3 } } ?: normKey
    val receiptTokens = productKey.split(' ').filter { it.length >= 3 }

    var bestCanonical: CanonicalIngredient? = null
    var bestScore = 0.0

    for (ing in catalog) {
      if (isExcludedLookAlike(ing.id, ing.aisle, normKey)) continue
      val candidatePhrases = buildList {
        add(foldPolishDiacritics(ing.namePl))
        add(foldPolishDiacritics(ing.nameUk))
        for (al in ing.aliases) add(foldPolishDiacritics(al))
      }.filter { it.isNotBlank() }

      for (phrase in candidatePhrases) {
        // Exact word containment check (e.g., "twarog", "banany", "awokado", "brokul")
        val phraseWords = phrase.split(' ').filter { it.length >= 3 }
        val fullTrigram = trigramSimilarity(productKey, phrase)
        val fullLev = normalizedLevenshteinSimilarity(productKey, phrase)

        var tokenBest = 0.0
        if (receiptTokens.isNotEmpty() && phraseWords.isNotEmpty()) {
          // Compare main noun (first word of canonical phrase) & all words against receipt tokens
          var sumBest = 0.0
          for (pw in phraseWords) {
            val bestForPw = receiptTokens.maxOf { rt ->
              max(
                normalizedLevenshteinSimilarity(rt, pw),
                trigramSimilarity(rt, pw)
              )
            }
            sumBest += bestForPw
          }
          tokenBest = sumBest / phraseWords.size.toDouble()
          // Bonus if single-word canonical name matches first/key receipt token closely (e.g. "cebula", "marchew")
          if (phraseWords.size == 1 && phraseWords[0].length >= 4) {
            val headSim = receiptTokens.maxOf { rt -> normalizedLevenshteinSimilarity(rt, phraseWords[0]) }
            if (headSim >= 0.80) tokenBest = max(tokenBest, headSim * 0.96)
          }
        }

        val combined = maxOf(
          fullTrigram * 0.55 + fullLev * 0.45,
          tokenBest * 0.92
        )
        if (combined > bestScore) {
          bestScore = combined
          bestCanonical = ing
        }
      }
    }

    return if (bestCanonical != null && bestScore >= 0.62) {
      MatchCandidate(canonical = bestCanonical, learned = null, confidence = bestScore.coerceAtMost(0.90))
    } else {
      MatchCandidate(canonical = null, learned = null, confidence = bestScore)
    }
  }

  private fun resolveReceiptItem(
    raw: RawExtractedItem,
    catalog: List<CanonicalIngredient>,
    userDictionary: Map<String, LearnedReceiptMapping>
  ): RecognizedReceiptLine {
    val normKey = normalizeReceiptKey(raw.titleRaw)
    val match = matchProductToCatalog(raw.titleRaw, catalog, userDictionary)
    val canonical = match.canonical
    val learned = match.learned
    // The unit the user chose for this product before wins over the catalog's unit
    val targetUnit = learned?.let { UnitCode.fromAny(it.unitCode) } ?: canonical?.defaultUnit
    val (finalQty, finalUnit) = receiptQuantity(raw, targetUnit)

    val cleanFallbackName = prettifyRawReceiptTitle(raw.titleRaw)
    val namePl = learned?.namePl?.ifBlank { null }
      ?: canonical?.namePl
      ?: cleanFallbackName
    val nameUk = learned?.nameUk?.ifBlank { null }
      ?: canonical?.nameUk
      ?: cleanFallbackName
    val aisleId = learned?.aisleId
      ?: canonical?.aisle?.id
      ?: AisleCategory.PANTRY_SPICES.id

    return RecognizedReceiptLine(
      rawLine = raw.rawSource,
      normalizedKey = normKey.ifBlank { foldPolishDiacritics(raw.titleRaw).trim() },
      ingredientId = learned?.ingredientId ?: canonical?.id,
      namePl = namePl,
      nameUk = nameUk,
      quantity = finalQty.coerceAtLeast(0.1),
      unitCode = finalUnit.id,
      aisleId = aisleId,
      unitPricePln = raw.unitPricePln,
      lineTotalPln = raw.lineTotalPln,
      confidence = match.confidence,
      // Tick only real matches; weak look-alikes ("LODY ZIELONA" ~ "mielone") are suggested but left unticked
      isSelected = learned != null || (canonical != null && match.confidence >= AUTO_SELECT_CONFIDENCE)
    )
  }

  /** A line hidden from the review list. Shown again on request, unticked and under its own name. */
  private fun hiddenReceiptLine(raw: RawExtractedItem, reason: ReceiptSkipReason): RecognizedReceiptLine {
    val normKey = normalizeReceiptKey(raw.titleRaw)
    val (qty, unit) = receiptQuantity(raw, targetUnit = null)
    val name = prettifyRawReceiptTitle(raw.titleRaw)
    return RecognizedReceiptLine(
      rawLine = raw.rawSource,
      normalizedKey = normKey.ifBlank { foldPolishDiacritics(raw.titleRaw).trim() },
      ingredientId = null,
      namePl = name,
      nameUk = name,
      quantity = qty.coerceAtLeast(0.1),
      unitCode = unit.id,
      aisleId = AisleCategory.PANTRY_SPICES.id,
      unitPricePln = raw.unitPricePln,
      lineTotalPln = raw.lineTotalPln,
      confidence = 0.0,
      isSelected = false,
      skipReason = reason
    )
  }

  /** Fuzzy matches below this are shown as a suggestion without the tick. Rule and dictionary hits are 0.93+. */
  private const val AUTO_SELECT_CONFIDENCE = 0.70

  // The pack size goes into the quantity, so it is left out of the name: "TOFU NATURALNE 180G" -> "Tofu naturalne"
  private val namePackSizeRx = Regex(
    """(?:\b\d{1,2}\s*[xX×*]\s*)?(?<![\d.,])\d+(?:[.,]\d+)?\s*(?:kg|g|ml|l|szt\.?)(?![a-zA-ZĄĆĘŁŃÓŚŹŻąćęłńóśźż])|\b(?:LUZ|luz)\b""",
    RegexOption.IGNORE_CASE
  )

  private fun prettifyRawReceiptTitle(raw: String): String {
    val base = raw.replace(Regex("""\s+[A-G]$"""), "")
    val cleaned = base
      .replace(namePackSizeRx, " ")
      .replace(Regex("""\s+"""), " ")
      .trim()
      .ifEmpty { base.replace(Regex("""\s+"""), " ").trim() }
    if (cleaned.isEmpty()) return raw
    return cleaned.lowercase().replaceFirstChar { it.titlecase() }
  }
}

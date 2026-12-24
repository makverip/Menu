package pl.spizarnia.app.data

import java.text.Normalizer
import java.util.Locale

/**
 * Decides whether a Blix leaflet offer is a grocery item (food or drink) or something else the
 * stores also advertise: appliances, cosmetics, cleaning products, pet food, toys, clothes, plants.
 *
 * Blix offers carry no category, so this works on the product name. Polish leaflet names start with
 * the product-type noun ("Dezodorant w sprayu…", "Pierniki choinki…", "Mikser z misą…"), so the first
 * word is the strongest signal; the rest of the name is a fallback.
 *
 * Patterns are matched against [normalize]d names (lowercase, no diacritics, "ł" → "l") at the start of
 * a word. A trailing "$" means the word must end there. Tuned against ~13k real offers from
 * Biedronka, Lidl, Kaufland and Dino leaflets (Nov 2026).
 */
object GroceryClassifier {

  enum class Kind { FOOD, NON_FOOD, ALCOHOL, UNKNOWN }

  /** Product-type words and food brands that make an offer a grocery item. */
  private val FOOD_STEMS = listOf(
    // meat & cold cuts
    "mies[oa]$", "miesn", "filet", "fileci", "piers(?:i)?$", "udk[aio]", "udziec", "podudz", "skrzyd", "cwiartk", "kurcz", "drobiow",
    "indyk", "kaczk[ai]$", "kaczy", "noga z", "nogi z", "ges$", "gesi", "perliczk", "krolik", "wolow", "wieprz", "cielec", "jagniec",
    "schab", "karkowk", "karczek", "lopatk", "boczek", "boczk", "bekon", "szynk", "poledwic", "kielbas", "parow", "serdel", "kabanos",
    "salami", "mortadel", "pasztet", "mielonk", "golonk", "zeber", "watrob", "zoladk", "kotlet", "stek", "burger", "gulasz", "rostbef",
    "ligaw", "medalion", "gyros", "nugget", "kebab", "wedlin", "wedzonk", "chorizo", "coppa", "prosciutto", "pulpet", "klops", "sznycel",
    "tatar", "kaszank", "salceson", "baleron", "frankfurter", "hot dog", "pieczen", "mielon",
    // ready meals, dough, sauces
    "pierog", "pierozk", "uszk[ai]$", "kopytk", "knedl", "nalesnik", "krokiet", "golab", "lazank", "bigos", "zup[aky]", "barszcz",
    "zurek", "rosol", "bulion", "sos$", "sosy$", "sosem", "ketchup", "majonez", "musztard", "chrzan", "ocet", "octem", "pesto", "dip$",
    "hummus", "guacamole", "tofu", "pizz", "pinsa", "zapiekank", "tortill", "wrap", "frytk", "pyzy", "plack", "racuch", "danie", "dania",
    "obiad", "posil", "sushi", "leczo", "risotto", "lasagne", "pasztecik", "kanapk", "tost(?:y|ow[a-z]*)?$", "grzank", "kluski",
    "gnocchi", "tortellini", "ravioli", "cappelletti", "fix$", "fixy", "wegan", "wegetarian", "roslinn", "falafel", "zapiekan", "kimchi",
    // dairy, eggs, fats
    "mlek", "mlecz", "smietan", "jogurt", "kefir", "maslank", "ser(?:y|a|ow|em|ek|ki|kow|ka)?$", "twarog", "mozzarel", "gouda", "feta",
    "parmezan", "parmigian", "gorgonzol", "camembert", "brie$", "mascarpone", "ricott", "havarti", "halloumi", "skyr", "deser", "budyn",
    "kisiel", "galaret", "jaj", "maslo", "masla", "margaryn", "tluszcz", "smalec", "olej", "oliw", "formul[a-z]* na bazie",
    // fish & seafood
    "ryb(?:a|y|ny|ne|na|ki)$", "losos", "dorsz", "sledz", "sledzi", "makrel", "tunczyk", "szprot", "krewet", "karp", "mintaj", "pstrag",
    "sum$", "tilapi", "morszczuk", "halibut", "paluszk", "surimi", "kalmar", "malz", "owoce morza", "krajank", "koreczk", "matjas",
    "dorad", "witlin", "okon", "szczupak", "sandacz", "flader", "sardyn", "anchois", "kawior", "srebrzyk",
    // bakery & sweets
    "chleb", "bulk", "bulecz", "bagiet", "polbagiet", "ciabatt", "grissini", "rogal", "croissant", "paczek", "paczk", "drozdzow", "ciast",
    "herbatnik", "wafel", "wafl", "wafelk", "rurk", "sernik", "makowiec", "szarlotk", "piernik", "pierniczk", "babk", "babecz", "muffin",
    "tort(?:y|u|ik)?$", "torcik", "keks$", "chalk", "strucl", "brownie", "biszkopt", "faworki", "chrust", "barylk", "warkocz", "krakers",
    "precl", "chips", "chrup", "prazyn", "popcorn", "nachos", "orzech", "orzesz", "migdal", "pistacj", "nerkow", "slonecznik", "pestk",
    "bakali", "rodzyn", "daktyl", "suszon", "zurawin", "zelk", "cukier", "cukierk", "lizak", "czekolad", "pralin", "bombonier", "baton",
    "lod(?:y|ow)?$", "rozek", "rozki", "gum(?:a|y) do zucia", "marcepan", "chalw", "krowk", "kajmak", "masa$", "masy$", "dzem",
    "konfitur", "powidl", "miod", "krem do smarow", "krem czekolad", "slodycz", "trufl", "drazet", "mochi", "lukier", "posypk", "polew",
    "aromat", "drozdz", "proszek do piecz", "erytrytol", "ksylitol", "slodzik", "panierk", "bulka tart", "wiork", "skork",
    "kalendarz adwentowy z", "kalendarz adwentowy (?:kinder|milka|lindt|wedel|wawel|haribo|m&m)", "dekoracj[ae] cukrow",
    "dekoracje do ciast", "ptys",
    // pantry, spices, drinks
    "sol$", "pieprz", "przypraw", "ziol", "cynamon", "wanili", "kakao", "kaw(?:a|y|ie|owy|owe)$", "herbat", "napar", "yerba", "napoj",
    "napoi", "sok(?:i|u|ow|iem)?$", "nektar", "wod(?:a|y|e)$", "lemoniad", "syrop", "smoothie", "koktajl", "shot", "energety", "cola$",
    "oranzad", "kompot", "kwas chlebow", "izoton", "mak[ai]$", "mak$", "makow", "makaron", "spaghetti", "penne", "tagliatell", "fusill",
    "swiderk", "nitki", "ryz(?:u|e|ow[a-z]*)?$", "kasz", "platk", "musli", "granol", "owsian", "otreb", "fasol", "groch", "groszek",
    "ciecierzyc", "soczewic", "kukurydz", "przecier", "passat", "koncentrat pomidor", "pulpa", "antipast", "oliwk", "kapar", "korniszon",
    "konserw", "pikl", "mrozon", "mus(?:y|ik)?$", "puree", "obiadek", "deserek", "kaszk", "odzywka bialk", "bialko", "protein",
    // fruit & veg
    "warzyw", "wloszczyzn", "owoc", "ziemniak", "batat", "pomidor", "ogork", "ogorek", "ogoreczk", "cebul", "czosn", "marchew", "marchw",
    "burak", "buracz", "kapust", "brokul", "kalafior", "cukini", "papryk", "pietrusz", "seler", "salat", "surowk", "rukol", "szpinak",
    "dyni", "imbir", "rzodkiew", "pieczark", "boczniak", "grzyb", "kurki", "borowik", "jablk", "grusz", "banan", "pomarancz", "mandaryn",
    "klementyn", "cytryn", "limonk", "grejpfrut", "grapefruit", "pomelo", "kiwi", "mango", "ananas", "melon", "arbuz", "winogron",
    "sliwk", "brzoskwin", "morel", "wisni", "czeresn", "truskaw", "malin", "borowk", "jagod", "porzecz", "granat", "awokado", "kokos",
    "szparag", "por(?:y|u)?$", "kalarep", "koper(?:ek|ku)?$", "szczypior", "natk", "bazyli", "rzezuch", "roszponk", "fenkul", "karczoch",
    "baklazan", "figi$", "liczi", "marakuj", "kaki$", "persymon", "physalis", "dymk", "kielk", "mikroliscie",
    // food brands that often stand in for the product type ("Produkty Lay's", "Artykuły marki Milka")
    "lay's", "bonduelle", "winiary", "knorr", "milka", "kinder", "mentos", "alpro", "haribo", "wedel", "wawel", "lindt", "nescafe",
    "jacobs", "tchibo", "hochland", "piatnica", "mlekovita", "danone", "hortex", "tymbark", "kubus", "lajkonik", "sonko", "lubella",
    "lowicz", "pudliszki", "kotlin", "prymat", "kamis", "hipp", "bobovita", "gerber", "nutella", "oreo", "lotus", "m&m", "snickers",
    "twix", "prince polo", "grzeski", "dr gerard", "bakalland", "helio", "gellwe", "dr. oetker", "magnetic", "goplana", "kopernik",
    "sokolow", "krakus", "tarczynski", "morliny", "berlinki", "zott", "bakoma", "almette", "president", "delicje", "ferrero",
    "raffaello", "merci", "toffifee", "skittles", "maoam", "chupa chups", "pringles", "crunchips", "red bull",
    "pepsi", "coca-cola", "fanta", "sprite", "mirinda", "7up", "kinley", "schweppes", "oshee", "nalecz", "muszyn", "cisowianka",
    "zywiec zdr", "kropla beskidu", "staropolanka", "polaris", "magnesia", "saguaro", "primavera"
  )

  /** Phrases that are never groceries, even when the name also mentions a food word. */
  private val NON_FOOD_STRONG = listOf(
    // pets
    "karm[aey]$", "dla (?:psa|psow|kota|kotow|zwierz|ptak|gryzon|szczeni|kociat)", "pedigree", "whiskas", "felix", "sheba", "purina",
    "kitekat", "friskies", "dentastix", "gourmet perle", "zwirek", "kuwet", "przysmak(?:i)? dla",
    // baby care, hygiene, cosmetics
    "pieluch", "pieluszk", "chusteczk", "podpask", "wkladk", "tampon", "papier toalet", "papiery toalet", "recznik", "przewijan",
    "dezodorant", "antyperspirant", "roll-on", "szampon", "odzywk[ai] do", "pod prysznic", "do golenia", "po goleniu", "mydl",
    "pasta do zeb", "szczotecz", "nici dent", "jamy ustnej", "do ust", "perfum", "wod[ay] toalet", "wod[ay] perfum", "zapach do",
    "krem (?:do|pod|na) (?:twarz|rak|ciala|stop|golenia|protez|oczy|dzien|noc)", "krem bb", "balsam (?:do|po)", "serum", "maseczk",
    "maska do", "maska hydro", "lakier", "paznokc", "kosmety", "makijaz", "tusz do", "pomadk", "blyszczyk", "esencja tonizuj",
    "pianka do (?:mycia|golenia|wlos|kapieli)", "maszynk", "golark", "micelarn", "do kapieli", "kapiel", "do wlosow", "stylizuj",
    "modelujac", "suplement", "do ciala", "do mycia", "myjac", "do twarzy", "na usta", "toner", "protez", "corega", "masc$",
    "nivea", "rexona", "gillette", "colgate", "blend-a-med", "sensodyne", "oral-b", "listerine", "elmex", "elseve", "garnier", "ziaja",
    "pantene", "head & shoulders", "old spice", "syoss", "taft", "wellaflex", "loreal", "l'oreal", "eveline", "bielenda", "niuqi",
    "pampers", "dada extra", "kuniboo", "kindii", "always", "bioelixire", "gliss", "schauma", "jordan$", "bepanthen", "dove",
    // cleaning & laundry
    "plyn do", "plyny do", "kapsulki do (?:prania|zmyw)", "proszek do (?:prania|zmyw)", "tabletki do", "zmywar", "do prania",
    "do tkanin", "do wc", "srodek do", "srodki do", "do czyszcz", "czyszcz", "odplamiacz", "wybielacz", "odswiezacz", "persil",
    "ariel", "vizir", "lenor", "perwoll", "bryza", "lovela", "domestos", "vileda", "coccolino", "frosch", "beckmann", "air wick",
    "ambi pur", "bref", "cillit", "somat", "calgon", "vanish", "silan", "finish", "fairy", "kret$", "pronto", "felce azzurra", "eden$",
    "cif$", "glade", "do konserwacji",
    // home, decorations, plants, gadgets, toys
    "znicz", "wklad olej", "wklad(?:y)? do", "swiec", "lampk", "led$", "girland", "lancuch swietl", "swietln", "doniczk", "w kryzie",
    "w ceramice", "zabaw", "lego", "klocki", "puzzle", "pluszak", "plusz", "maskotk", "lalk", "barbie", "hot wheels",
    "play-doh", "ciastolin", "zuru", "disney", "kolejk", "drewnian", "imitujac", "masa (?:plastyczn|sensoryczn)", "formul[a-z]* 1",
    "parkside", "silvercrest", "livarno", "esmara", "crivit", "smukee", "wild trek", "zestaw obiadowy", "sprzet", "akumulator", "bateri",
    "zestaw kreatywny", "ksiazk", "kolorowank", "gra planszowa", "silnik", "samochodow", "kaczuszk", "podkolanowk", "skarpet",
    "zapalniczk"
  )

  /** If the product-type word (first word) is one of these, it is not a grocery item. */
  private val NON_FOOD_HEAD = listOf(
    // kitchenware & appliances
    "garn", "patel", "minipatel", "rondel", "noz", "sztuc", "kub(?!us)", "szklan", "kielisz", "filizan", "talerz", "misk[ai]$", "misecz",
    "pojemnik", "form(?!ul[a-z]* na bazie)", "blach", "naczyn", "salaterk", "serwis", "akcesori", "woreczk", "wykrawacz", "lyzk",
    "lopatk[ai]$", "keksowk", "tortownic", "desk", "stolnic", "tluczek", "wyciskar", "sitk", "sitek", "dzban", "czajnik", "ekspres",
    "blender", "mikser", "robot", "termorobot", "frytkownic", "toster", "opiekacz", "gofrownic", "wolnowar", "multicooker", "sokowir",
    "rozdrabniacz", "odkurzacz", "zelazk", "parownic", "generator", "suszark", "prostownic", "lokowk", "urzadzen", "dziadek do",
    // electronics & tools
    "lamp", "latar", "zarowk", "kabel", "kable", "ladowar", "sluchawk", "glosnik", "telewizor", "smartfon", "telefon", "tablet",
    "laptop", "drukar", "kamer", "zegar", "projektor", "wiertar", "wkretar", "mlotowiertar", "szlifier", "pila$", "pilark", "spawar",
    "klucz", "narzedz", "silikon", "opaski",
    // clothes & accessories
    "koszul", "spodni", "legginsy", "rajstop", "skarpet", "bokserk", "majtk", "biustonosz", "pizam", "bluz", "kurtk", "sweter", "czapk",
    "szalik", "komin", "rekawic", "kapci", "buty", "obuwi", "sniegow", "kozak", "torb", "torebk", "plecak", "portfel", "pasek",
    "saszetk", "okular", "bizuter", "szkatulk", "kuferek", "balaklaw",
    // home textiles & cleaning tools
    "posciel", "komplet", "przescierad", "koc$", "kocyk", "koldr", "poduszk", "poszewk", "obrus", "serwet", "bieznik", "dywan", "firan",
    "zaslon", "mata$", "wycieraczk", "wieszak", "mop", "miotl", "zmiotk", "szczotk", "sciereczk", "scierk", "gabk", "worki", "folia",
    "rekaw", "termofor", "parasol", "podstawk",
    // toys, stationery
    "pojazd", "samochod", "dron", "kolejk", "bolid", "tor ", "gra$", "gry$", "wyrzutni", "gniotek", "piasek", "domek", "sklep",
    "stoisko", "koszyk", "model ", "zeszyt", "kredk", "flamastr", "marker", "dlugopis", "farb", "plastelin",
    "figurk[ai]? (?!czekolad|z czekolad|mikolaj)", "figurka (?:pop|teleskop|dinozaur|interaktyw)",
    // plants & decorations
    "poinsecj", "gwiazda betlejem", "gwiazda (?!czekol)", "grudnik", "anturium", "cyprys", "golteri", "amarylis", "roslin(?!n)",
    "kwiat", "storczyk", "szlumberger", "kalanchoe", "vriesea", "ostrokrzew", "roza$", "roze$", "aranzacj", "kompozycj", "wianek",
    "wieniec", "stroik", "jodl", "choink(?![a-z]* z pralin)", "swierk", "galazk", "oslonk", "nawoz", "ziemia", "skrzat", "drzewko",
    "kurtyn", "obrecz", "kula led", "bombk(?![a-z]* z pralin)", "kokard", "dekoracj(?![ae] (?:cukrow|do ciast))", "ozdob",
    "kalendarz (?:scienn|ksiazkow|adwentowy (?:lego|disney|korean|beauty))",
    // furniture, storage, misc
    "stolek", "stol$", "krzesl", "polk", "organizer", "kosz$", "kosze$", "pudel", "pudl", "opakowan", "papier", "sznurek", "klej",
    "tasm", "nozyczk", "ksiazecz", "wklad", "zawieszk", "brokat", "saturator", "butelk", "filtr", "grzejnik", "wentylator", "nawilzacz",
    "oczyszczacz", "waga$", "termometr", "pilot", "antena", "rower", "hulajnog", "deskorolk", "sanki", "narty", "pilka", "kask$",
    "namiot", "spiwor", "materac", "lorneto", "mikroskop",
    // cosmetics / cleaning by product-type word
    "plyn", "zel ", "krem do (?!smarow|picia)", "balsam", "mleczko do", "kapsulki dolce", "kapsulki do", "puder", "podklad", "korektor",
    "paletk", "mgielk"
  )

  /** Alcohol is left out: it isn't cooking groceries and it would affect the app's content rating. */
  private val ALCOHOL = listOf(
    "piw(?:o|a|em)$", "piwn", "win(?:o|a)$", "winiak", "wodk", "whisk", "likier", "brandy", "koniak", "cognac", "gin$", "rum$", "tequil",
    "wermut", "nalewk", "prosecco", "szampan$", "champagne", "cydr", "miod pitny", "spumante", "cava$", "porto$", "sherry", "aperol",
    "jagermeister", "soplica", "zoladkowa", "napoj[a-z]* (?:alkohol|winn|piwn)", "grzaniec", "radler", "somersby", "aperitivo",
    "martini", "johnnie walker", "jameson", "ballantine", "jack daniel", "absolut", "wyborowa", "finlandia",
    "lubelska (?:cytryn|grejpfrut|wisn|pigw|gruszk)"
  )

  private const val WORD_END = "(?![a-z0-9])"

  private fun alternation(stems: List<String>): String =
    stems.joinToString("|") { if (it.endsWith("$")) it.dropLast(1) + WORD_END else it }

  private fun anywhere(stems: List<String>) = Regex("(?:^|[^a-z0-9])(?:${alternation(stems)})")
  private fun atStart(stems: List<String>) = Regex("^(?:${alternation(stems)})")

  private val foodAnyRx = anywhere(FOOD_STEMS)
  private val foodHeadRx = atStart(FOOD_STEMS)
  private val nonFoodStrongRx = anywhere(NON_FOOD_STRONG)
  private val nonFoodHeadRx = atStart(NON_FOOD_HEAD)
  private val alcoholAnyRx = anywhere(ALCOHOL)
  private val alcoholHeadRx = atStart(ALCOHOL)
  private val alcoholFreeRx = Regex("bezalkohol|0[,.]0 ?%")
  private val zestawRx = Regex("^zestaw")
  private val leadingJunkRx = Regex("^[^a-z0-9]+")
  private val combiningMarksRx = Regex("[\\u0300-\\u036f]")

  /** Leading words that don't say what the product is ("Zestaw …", "Produkty marki …", "Świeży …"). */
  private val neutralHeadRx = Regex(
    "^(?:zestaw[a-z]*|produkt[a-z]*|artykul[a-z]*|wszystkie|wybrane|pomysl na\\.*|mix|miks|oferta|paczka|kolekcj[a-z]*|seria|linia|" +
      "asortyment|swiateczn[a-z]*|swiez[a-z]*|mrozon[a-z]*|polsk[a-z]*|domow[a-z]*|klasyczn[a-z]*|tradycyjn[a-z]*|mini|maxi|xxl|" +
      "duz[a-z]*|mal[aey]|nowy|nowe|nowa|ekstra|extra|premium|bio|eko|marki|marek|chlodzon[a-z]*|niechlodzon[a-z]*|pakowan[a-z]*|" +
      "sucha|sucho|mokra)$WORD_END"
  )

  private val nonFoodLeafletRx = Regex(
    "zabaw|non.?food|drogeri|dekoracj|modow|(?:^|[^a-z])moda(?![a-z])|do domu|karta win|(?:^|[^a-z])win[ao]?(?![a-z])|" +
      "alkohol|whisk|barek|plakat|marzen|^katalog$"
  )

  fun normalize(text: String): String {
    val lower = text.lowercase(Locale.ROOT).replace('ł', 'l')
    return Normalizer.normalize(lower, Normalizer.Form.NFD)
      .replace(combiningMarksRx, "")
      .replace("&amp;", "&")
  }

  fun classify(productName: String): Kind {
    val n = normalize(productName).replace(leadingJunkRx, "")
    if (n.isEmpty()) return Kind.UNKNOWN
    if (nonFoodStrongRx.containsMatchIn(n)) return Kind.NON_FOOD
    val alcoholFree = alcoholFreeRx.containsMatchIn(n)

    var head = n
    var hadNeutralHead = false
    repeat(4) {
      if (neutralHeadRx.containsMatchIn(head)) {
        head = head.replace(neutralHeadRx, "").replace(leadingJunkRx, "")
        hadNeutralHead = true
      }
    }
    if (nonFoodHeadRx.containsMatchIn(head)) return Kind.NON_FOOD
    if (!alcoholFree && alcoholHeadRx.containsMatchIn(head)) return Kind.ALCOHOL
    // A food head wins over a flavour note ("Czekolada z nadzieniem whisky").
    if (foodHeadRx.containsMatchIn(head)) return Kind.FOOD
    if (alcoholFree) return Kind.FOOD
    if (alcoholAnyRx.containsMatchIn(n)) return Kind.ALCOHOL
    if (foodAnyRx.containsMatchIn(n)) return Kind.FOOD
    // "Zestaw <brand>" with nothing edible in the name is almost always a cosmetics or gift set.
    if (hadNeutralHead && zestawRx.containsMatchIn(n)) return Kind.NON_FOOD
    return Kind.UNKNOWN
  }

  /** Cosmetics, cleaning products and pet food, whatever food their name mentions ("Żel pod prysznic Kozie mleko"). */
  fun isNeverGrocery(productName: String): Boolean = nonFoodStrongRx.containsMatchIn(normalize(productName))

  /** Leaflets that are clearly not groceries (toys, drugstore, non-food, alcohol catalogues). */
  fun isNonFoodLeaflet(leafletName: String): Boolean =
    nonFoodLeafletRx.containsMatchIn(normalize(leafletName).trim())

  /**
   * Which offers of one leaflet to show. Food is always shown; names the classifier can't place are
   * shown only when the leaflet is mostly groceries (the weekly food gazetka), and hidden in
   * catalogues that are mostly toys, home goods or cosmetics.
   */
  fun selectGroceries(names: List<String>): List<Boolean> {
    val kinds = names.map { classify(it) }
    val known = kinds.count { it != Kind.UNKNOWN }
    val food = kinds.count { it == Kind.FOOD }
    val mostlyFood = known > 0 && food.toDouble() / known >= MOSTLY_FOOD_RATIO
    return kinds.map { it == Kind.FOOD || (it == Kind.UNKNOWN && mostlyFood) }
  }

  private const val MOSTLY_FOOD_RATIO = 0.5

  data class PackSize(val qty: Double, val unitCode: String)

  private val sizeRx = Regex("(\\d+(?:[.,]\\d+)?) ?(kg|g|ml|l)$WORD_END")
  private val piecesRx = Regex("(\\d+) ?(?:szt|sztuk)$WORD_END")
  // "4 x 150 g", "4x150g", "6x", "4-pak".
  private val multipackRx = Regex("(\\d+) ?(?:[x×*] ?(?=\\d)|(?:x|-pak|pak)$WORD_END)")

  /** Pack size written in the name ("… 500 g", "… 4-pak 500 ml", "… 10 szt."), or null. */
  fun parsePackSize(productName: String): PackSize? {
    val n = normalize(productName)
    val multiplier = multipackRx.find(n)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 2..48 } ?: 1
    sizeRx.find(n)?.let { m ->
      val value = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@let
      if (value <= 0) return@let
      val (qty, unit) = when (m.groupValues[2]) {
        "kg" -> value * 1000 to "g"
        "l" -> value * 1000 to "ml"
        else -> value to m.groupValues[2]
      }
      return PackSize(qty * multiplier, unit)
    }
    piecesRx.find(n)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it > 0 }?.let {
      return PackSize(it * multiplier, "pcs")
    }
    return null
  }
}

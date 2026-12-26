package pl.spizarnia.app.domain

import java.text.Normalizer
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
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
  val skipReason: ReceiptSkipReason? = null,
  /** Sold by weight: the amount is what the scales said, not the size of a pack. */
  val isWeighed: Boolean = false,
  /** The user typed this row's name, amount or unit: nothing may guess over it. */
  val isEdited: Boolean = false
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
  // Covers Biedronka, Lidl, Kaufland, Dino, Auchan and Netto thermal printer abbreviations.
  private val receiptAbbreviationRules: List<Pair<String, List<String>>> = listOf(
    // ---- Fillets first: a weighed, unqualified "Filet" is chicken breast on every Polish POS,
    // so the fish and turkey fillets must claim their names before that fallback runs.
    "turkey_breast_fillet" to listOf(
      "filet z indyk", "fil z indyk", "fil indyk", "indyk filet", "piers z indyk", "filet indyk"
    ),
    "pollock_fillet" to listOf("filet z mintaj", "fil mintaj", "mintaj filet", "mintaj fil"),
    "salmon_fish" to listOf(
      "filet z losos", "filet ryb"
    ),
    "trout_fish" to listOf("filet z pstrag"),
    "halibut_fish" to listOf("filet z halibut"),
    "herring_fish" to listOf(
      "filet sledz", "plat sledz", "sledz w olej", "sledz po wiejsk", "sledzie ", "platki sledziow"
    ),
    "chicken_fillet" to listOf(
      "filet z piersi kurcz", "fil z piersi kurcz", "fil piersi kurcz", "piers z kurcz",
      "piers kurcz", "piersi kurcz", "filet kurcz", "fil kurcz", "fi p kurcz", "fil z piersi",
      "kraina mies filet", "kr mies filet", "krmies filet", "agro filet", "rzeznik filet",
      "kurczak filet", "mieso z piersi kurcz", "polfilet z kurcz", "filet mega pak", "filet pak",
      " filet "
    ),
    "chicken_drumsticks" to listOf("palki z kurcz", "palki kurcz", "podudzie z kurcz", "podudzia z kurcz"),
    "chicken_thighs" to listOf("udka z kurcz", "udka kurcz", "udziec z kurcz", "cwiartka z kurcz"),
    "chicken_wings" to listOf("skrzydelka z kurcz", "skrzydla z kurcz", "skrzydelka kurcz"),
    "chicken_liver" to listOf("watrobka drobiow", "watrobka z kurcz", "watrobka kurcz"),
    "minced_turkey" to listOf("mielone z indyk", "mielone indyk", "mieso miel z indyk"),
    "minced_meat" to listOf(
      "mieso miel", "mielone wieprz", "miel z lopatki", "mielone wolow", "mielone drobiow",
      "rzeznik mielone", "kraina mies miel", "mielone miesz"
    ),
    "beef_meat" to listOf(
      "wolowina", "rostbef", "antrykot", "ligawa", "udziec wolow", "lopatka wolow", "pieczen wolow"
    ),
    "pork_ribs" to listOf("zeberka wieprz", "zeberka surow", "zeberka wedz"),
    "pork_tenderloin" to listOf("poledwiczka wieprz", "poledwiczki wieprz", "poledwiczka surow"),
    "pork_loin" to listOf(
      "schab wieprz", "schab b/k", "schab bez kosci", "szynka wieprz swiez"
    ),
    "pork_neck" to listOf("karkowk"),
    "pork_shoulder" to listOf("lopatka wieprz", "lopatka wp", "lopatka b/k", "lopatka b k", "lopatka bez kosci", "lopatka swiez"),
    "raw_bacon" to listOf("boczek surow"),
    "poultry_ham" to listOf("szynka z indyk", "szynka z kurcz", "szynka drobiow"),
    "poledwica_sopocka" to listOf("poledwica sopock"),
    "bacon_ham" to listOf(
      "boczek wedz", "boczek kroj", "boczek plastry", "szynka konserw",
      "szynka gotow", "szynka wiejska", "poledwica lososiow"
    ),
    "sausage" to listOf(
      "kielbasa slask", "kielbasa podwaw", "kielbasa wiejsk", "kielbasa torun", "parowki berlinki",
      "parowki z szynk", "parowki drobiow", "parowki wieprz", "frankfurterki"
    ),
    "kabanosy_sausage" to listOf("kabanos"),
    "smoked_salmon" to listOf("losos wedz"),
    "smoked_mackerel" to listOf("makrela wedz"),
    "tuna_canned" to listOf("tunczyk w sos", "tunczyk w olej"),
    "salmon_fish" to listOf("losos norwesk", "losos atlant", "losos porcj"),
    // Before "milk": a lactose-free carton is its own product on the shelf and in the pantry.
    "lactose_free_milk" to listOf("mleko bez laktoz", "mleko bezlaktoz", "mleko lactose free", "mleko b lakt", "mleko uht b lakt"),
    "milk" to listOf(
      "mleko uht", "mleko swieze", "mleko pasteryz", "mleko laciate", "mleko pilos",
      "mleko prawdziwe", "mleko wypasione", "mleko polskie", "mleko wiejsk", "mleko mlekovita",
      "mleko mlekpol", "mleko lowick", "mleko 3 2", "mleko 2 0"
    ),
    // Before "butter": clarified butter and ghee are a different jar than a block of butter.
    "clarified_butter" to listOf("maslo klarow", "masl klarow", "maslo ghee", "ghee klarow"),
    "butter" to listOf(
      "maslo ekstra", "maslo extra", "masl extra", "masl ekst", "msl ex", "maslo polskie",
      "maslo polsk", "maslo ose", "maslo smietank", "mlekovita maslo", "laciate maslo",
      "pilos maslo", "maslo 82", "maslo 83", "maslo mldol", "masl mldol", "maslo mlekov",
      "maslo laciate", "maslo pilos", "maslo bez lakt", "maslo wyborow"
    ),
    "cottage_cheese" to listOf(
      "serek wiejski", "serek ziarnist", "piatnica serek wiej", "delikate serek wiej"
    ),
    "mascarpone" to listOf("mascarpone", "serek mascarpone"),
    // Before "hard_cheese": brined, blue and melted cheeses are not a block of Gouda.
    "feta_cheese" to listOf("ser salatkow", "ser typu greck", "ser greck", "favita", "feta ", "feta w zalew"),
    "parmesan" to listOf("parmezan", "grana padano", "parmigiano"),
    "halloumi_cheese" to listOf("halloumi", "ser halloumi", "ser do grill"),
    "brie_cheese" to listOf("ser brie", "brie "),
    "camembert_cheese" to listOf("camembert", "ser camembert"),
    "processed_cheese" to listOf("ser topion", "serek topion", "hochland", "ser topiony plastr"),
    "cream_cheese" to listOf("serek smietank", "serek kanapkow", "almette", "philadelphia", "twarozek smietank"),
    "cheddar" to listOf("ser cheddar", "cheddar plastr"),
    "twarog" to listOf(
      "twarog poltl", "twarog chud", "twarog tlust", "twarog sernik", "twarog krajank",
      "twarog klinek", "delikate twarog", "piatnica twarog", "pilos twarog", "ser bialy"
    ),
    "hard_cheese" to listOf(
      "ser zolty", "ser gouda", "ser edamsk", "ser morsk", "ser krolewsk", "ser salami",
      "ser tylzyck", "swiatowid gouda", "pilos gouda", "ser w plastr"
    ),
    "mozzarella" to listOf(
      "ser mozzarella", "mozzarella kulk", "mozzarella light", "mozzarella klas", "mozzarella w zalew"
    ),
    "sour_cream" to listOf(
      "smietana 18", "smietana 12", "smietana 22", "smiet 18", "smiet 12", "smiet 22", "smietana do zup", "piatnica smietan",
      "pilos smietana", "krasnystaw smietan", "delikate smietana"
    ),
    "cream_12" to listOf("smietanka 12"),
    "cream_18" to listOf("smietanka 18"),
    "cream_30" to listOf(
      "smietanka 30", "smietanka 36", "smiet 30", "smiet 36", "smietanka uht", "smietanka kremow", "laciata smietanka"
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
    // Before "tomatoes": a punnet of cocktail tomatoes is its own product on the shelf.
    "cherry_tomatoes" to listOf(
      "pomidorki koktajl", "pomidor koktajl", "pomidory koktajl", "pomidorki cherry", "pomidory cherry", "pomidorki czereni"
    ),
    "tomatoes" to listOf(
      "pomidor malin", "pomidory malin", "pomidor galazk", "pomidory galazk", "pomidor luz",
      "pomidorki paprycz", "pomidor czerw", "pomidor polsk", "pomidor lima", "pomidory luz",
      // Biedronka prints plum tomatoes as "Pomidor śliwk"
      "pomidor sliwk", "pomidory sliwk"
    ),
    "cucumber" to listOf(
      "ogorek ziel", "ogorek dlug", "ogorek szklarn", "ogorki grunt", "ogorek grunt", "ogorek krotk", "ogorek luz"
    ),
    "bell_pepper" to listOf(
      "papryka czerw", "papryka zolt", "papryka ziel", "papryka mix", "papryka slodk", "papryka luz",
      "papr czerw", "papr zolt", "papr ziel"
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
    "chinese_cabbage" to listOf("kapusta pek", "kap pek"),
    "red_cabbage" to listOf("kapusta czerw"),
    // "kapusta kiszona" belongs to sauerkraut, which claims it further down the list.
    "cabbage" to listOf("kapusta bial", "kapusta mlod", "kapusta glow"),
    "garlic" to listOf(
      "czosnek polsk", "czosnek glowk", "czosnek siatk", "czosnek szt", "czosnek luz"
    ),
    "coriander_seed" to listOf("kolendra miel", "kolendra ziarn"),
    "fresh_cilantro" to listOf("kolendra swiez", "kolendra pecz", "kolendra donicz"),
    "herbs" to listOf(
      "koperek peczek", "szczypiorek pecz", "natka pietruszk", "pietruszka natk", "bazylia donicz", "kolendra"
    ),
    "zucchini" to listOf("cukinia ziel", "cukinia luz"),
    "broccoli" to listOf("brokul szt", "brokul swiez", "brokuly"),
    "cauliflower" to listOf("kalafior szt", "kalafior bial", "kalafior swiez"),
    // Before "lettuce": a bag of baby leaves is its own product, not a head of lettuce.
    "salad_mix" to listOf("salata baby", "mix salat"),
    "arugula" to listOf("rukola", "rokietta"),
    "romaine_lettuce" to listOf("salata rzymsk"),
    "lettuce" to listOf("salata maslow", "salata lodow", "roszponka"),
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
    "pomegranate_fruit" to listOf("granat szt", "granat owoc", "granaty szt"),
    "persimmon_fruit" to listOf("kaki szt", "persymona", "szaron", "kaki owoc"),
    "mango_fruit" to listOf("mango szt", "mango dojrz", "mango luz"),
    "grapefruit_fruit" to listOf("grejpfrut", "grapefruit"),
    "pomelo_fruit" to listOf("pomelo"),
    "lime" to listOf("limonka", "limonki luz"),
    "sweet_potato" to listOf("batat", "bataty", "slodki ziemniak"),
    "leek_vegetable" to listOf("por szt", "por luz", "por mlod", "por polsk"),
    "celeriac" to listOf("seler korzen", "seler luz", "seler bulw"),
    "celery_stalk" to listOf("seler naciow"),
    "parsley_root" to listOf("pietruszka korz", "pietruszka luz", "pietruszka szt"),
    "eggplant_vegetable" to listOf("baklazan"),
    "oatmeal" to listOf("platki owsian", "platki gorsk", "platki blyskaw"),
    "buckwheat" to listOf("kasza grycz", "gryczana prazon", "kasza biala grycz"),
    "rice" to listOf("ryz bialy", "ryz basmati", "ryz jasmin", "ryz parboiled", "ryz dlugoz"),
    // Biedronka prints "Makaron" as "Mak" ("MakSpagPastani500g"), which must never read as poppy seeds.
    "rice_noodles" to listOf("makaron ryz", "mak ryz"),
    "pasta" to listOf(
      "makaron", "spaghetti", "pastani",
      "mak spag", "mak penne", "mak swid", "mak kokard", "mak nitk", "mak rurk", "mak pior",
      "mak muszl", "mak fusil", "mak lasag", "mak tagliat", "mak lazank", "mak farfal",
      "mak gniazd", "mak wstazk", "mak jaj", "mak durum", "mak pelnoz",
      "combino mak", "combino spag", "combino penne", "lubella mak", "barilla spag", "barilla penne"
    ),
    "poppy_seeds" to listOf("mak niebieski", "mak do strucli", "mak mielon", "mak konopn", "mak piekar"),
    // Before "flour": potato starch is also sold as "mąka ziemniaczana", but it is not flour.
    "potato_starch" to listOf("maka ziemniacz", "skrobia ziemniacz", "krochmal"),
    "rye_flour" to listOf("maka zytn"),
    "wholewheat_flour" to listOf("maka pelnoziarn"),
    // Leading/trailing spaces mark word boundaries: " maka " is flour, never "makaron".
    "flour" to listOf(
      "maka pszen", "maka tortow", "maka poznan", "maka luksus", "maka krupcz", "maka chleb",
      "maka orkisz", "maka razow", " maka "
    ),
    "rye_bread" to listOf("chleb zytn"),
    // Loaves: Polish receipts print the Ukrainian "батон" as BAGIETKA / WEKA / BUŁKA PARYSKA.
    "bread" to listOf(
      "chleb tost", "chleb balton", "chleb wiejsk", "chleb kroj", "chleb razow", "chleb slonecz",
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
    "tomato_paste" to listOf("koncentrat pomid", "pudliszki koncentr"),
    "tomato_passata" to listOf(
      "passata pomid", "przecier pomid", "przecier lowicz",
      "sos basil", "sos pomidor", "sos barilla", "sos bologn"
    ),
    "ketchup" to listOf("ketchup lagod", "ketchup pikant", "ketchup pudlisz", "ketchup kotlin", "ketchup roleski"),
    "mayo" to listOf("majonez dekor", "majonez kieleck", "majonez winiary", "majonez winary", "majonez stołow"),
    "mustard" to listOf("musztarda sarep", "musztarda stolow", "musztarda franc", "musztarda delik"),
    // Ready sauces: a jar of "sos czosnkowy" is a product, never a head of garlic.
    "garlic_sauce" to listOf("sos czosnk", "sos z czosnk", "dip czosnk", "kania czosnk"),
    "burger_sauce" to listOf("sos burger", "sos ameryk", "sos do burger"),
    "bbq_sauce" to listOf("sos bbq", "sos barbecue", "sos grill"),
    "soy_sauce" to listOf("sos sojow", "sos soja", "kikkoman"),
    "sweet_chili_sauce" to listOf("sos sweet chili", "sos slodko kwas", "sos chili slodk"),
    "kebab_sauce" to listOf("sos kebab", "sos do kebab"),
    "tartar_sauce" to listOf("sos tatarsk", "sos tartar"),
    "pesto" to listOf("pesto ziel", "pesto czerw", "pesto alla genov", "pesto genov", "pesto bazyl"),
    "hummus" to listOf("hummus klas", "hummus", "humus natural"),
    "peanut_butter" to listOf("maslo orzech", "krem arachid", "maslo arachid", "masl orzech"),
    "canned_tomatoes" to listOf("pomidory krojon", "pomidory pelati", "pomidory w puszc", "pomidory cale"),
    "dry_beans" to listOf("fasola jas", "fasola sucha"),
    "salo" to listOf("slonina"),
    "lard" to listOf("smalec"),
    "lavash" to listOf("lawasz"),
    "rhubarb" to listOf("rabarbar"),
    "kohlrabi" to listOf("kalarep"),
    "tortellini" to listOf("tortellini"),
    "sprats_in_oil" to listOf("szproty w ol", "szprotki w ol", "szprot w ol"),
    "red_caviar" to listOf("kawior losos", "kawior z losos", "ikra losos"),
    "cranberry_sauce" to listOf("zurawina do", "konfitura zurawin"),
    "cranberries" to listOf("zurawina swiez", "zurawina mroz"),
    "jelly_powder" to listOf("galaretka"),
    "wheat_grain" to listOf("pszenica"),
    "tofu" to listOf("tofu natural"),
    "miso_paste" to listOf("pasta miso"),
    "beef_tripe" to listOf("flaki wolow"),
    "cod_liver" to listOf("watrobka z dorsz", "watrobki z dorsz", "watroba z dorsz"),
    "squid" to listOf("kalmar"),
    "kale" to listOf("jarmuz"),
    "canned_beans" to listOf("fasola czerw", "fasola bial", "fasola konser", "fasolka w sos"),
    "frozen_green_peas" to listOf("groszek mroz", "groszek ziel mroz", "groszek zielony mroz"),
    "canned_green_peas" to listOf("groszek konser", "groszek zielon", "groszek w puszc"),
    "chickpeas" to listOf("ciecierzyc", "cieciorka"),
    "olives" to listOf("oliwki ziel", "oliwki czarn", "oliwki bez pestek", "oliwki z pestk"),
    "pickles" to listOf("ogorki kisz", "ogorki kwasz", "ogorek kisz", "ogorki konser"),
    "pickled_gherkins" to listOf("korniszon"),
    "sauerkraut" to listOf("kapusta kiszon", "kapusta kwasz", "kapusta z beczk"),
    "maple_syrup" to listOf("syrop klonow"),
    "brown_sugar" to listOf("cukier trzcin", "cukier brazow", "cukier demerara"),
    "vanilla_sugar" to listOf("cukier wanilin", "cukier waniliow", "cukier z wanili"),
    "baking_powder" to listOf("proszek do piecz", "proszek do ciast"),
    "baking_soda" to listOf("soda oczyszcz", "soda spozyw"),
    "dry_yeast" to listOf("drozdze susz", "drozdze instant", "drozdze w prosz"),
    "fresh_yeast" to listOf("drozdze swiez", "drozdze babuni", "drozdze prasow", "drozdze 100", "drozdze 42"),
    "citric_acid" to listOf("kwasek cytryn", "kwas cytrynow"),
    "gelatin" to listOf("zelatyna", "zelatyn wieprz"),
    "pearl_barley" to listOf("kasza jeczm", "kasza perlow", "kasza wiejsk", "kasza mazursk"),
    "millet_groats" to listOf("kasza jaglan"),
    "semolina" to listOf("kasza manna"),
    "couscous" to listOf("kasza kuskus", "kuskus"),
    "bulgur" to listOf("kasza bulgur", "bulgur"),
    "tortilla" to listOf("tortilla pszen", "tortilla wieloz", "placki tortilla", "tortille pszen"),
    "frozen_fries" to listOf("frytki prost", "frytki karbow", "frytki mroz", "frytki do piek"),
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
    """(\bNIP[\s:.-]*\d|\bSP\.\s*Z\s*O\.?\s*O|\bS\.A\.\b|JERONIMO\s+MARTINS|SKLEP\s+BIEDRONKA|LIDL\s+SP|KAUFLAND\s+POLSKA|DINO\s+POLSKA|MARKET\s+DINO|AUCHAN\s+POLSKA|NETTO\s+INDYGO|^\s*UL\.|^\s*AL\.|\b\d{2}-\d{3}\b\s+[A-ZĄĆĘŁŃÓŚŹŻ]|^\s*\d{4}[-./]\d{2}[-./]\d{2}|\bNR\s+SYS|\bKASA\s*\d|\bKASJER)""",
    RegexOption.IGNORE_CASE
  )

  private val footerMarkerRx = Regex(
    """(SPRZED(?:A[ŻZ]|\.)?\s*OPOD|^\s*KWOTA\s+(?:PTU\s+)?[A-G]\b|^\s*P[ŁL]ATNO[ŚS][ĆC]\b|^\s*RESZTA\b|^\s*SP\.?\s*OP\.?\s*[A-G]|^\s*PTU\s+[A-G]\b|^\s*SUMA\s+PTU\b|^\s*PODATEK\s+PTU\b|^\s*SUMA\s*(?:PLN|:|\d)|\bSUMA\s+PLN\b|^\s*RAZEM\b|\bDO\s+ZAP[ŁL]ATY\b|^\s*GOT[ÓO]WKA\b|^\s*KARTA\s+(?:P[ŁL]AT|VISA|MASTER)|^\s*ROZLICZENIE\s+P[ŁL]AT)""",
    RegexOption.IGNORE_CASE
  )

  /**
   * A bare "NIEFISKALNY" only ends the item list when nothing stronger does: on a Moja Biedronka
   * e-receipt that word sits in the *header*, above the first product.
   */
  private val weakFooterMarkerRx = Regex("""^\s*NIEFISKALNY\b""", RegexOption.IGNORE_CASE)

  private val discountOrRebateRx = Regex(
    """(^\s*OPUST\b|^\s*RABAT\b|^\s*ZNI[ŻZ]KA\b|^\s*PROMOCJA\b|^\s*DISCOUNT\b|CENA\s+PO\s+OPU|RABAT\s+LIDL|LIDL\s+PLUS|MOJA\s+BIEDRONKA|KAUFLAND\s+CARD|SKARBONKA|NETTO\+|UPUST\b)""",
    RegexOption.IGNORE_CASE
  )

  /** A lone amount such as "1.49C" printed under a discount line: the price after the discount. */
  private val standalonePriceRx = Regex("""^\s*(\d+[.,]\d{2})\s*[A-G]?\s*$""")

  /**
   * A wrapped pack-size tail of the previous item: the Moja Biedronka app breaks
   * "Tost Maślany 500g" after the price column and prints "500g" on its own line
   * (also "kg", "150g", "0ml", "400 g", "pak").
   */
  /**
   * That tail as ML Kit actually reads it: a standalone "0" comes back as "O", and a two-letter
   * unit is often split ("k g", "m l", "o pak").
   */
  private val wrappedSuffixCandidateRx = Regex(
    """^[0-9Oo]*(?:[.,][0-9Oo]+)?\s*(?:k\s*g|m\s*l|g|l|szt\.?|o\s*pak\.?|opak\.?|op\.?|pak)$""",
    RegexOption.IGNORE_CASE
  )

  private val wrappedSuffixPartsRx = Regex(
    """^([0-9Oo.,]*)(kg|ml|szt\.?|opak\.?|op\.?|pak|g|l)$""",
    RegexOption.IGNORE_CASE
  )

  /** Units that count packs, where a leading "O" is a letter the printer meant, not a zero. */
  private val countingPackUnits = setOf("pak", "op", "opak", "szt")

  /**
   * Cleans a short line that is the wrapped pack-size tail of the item above, or returns null when
   * the line is an ordinary word. "Og" -> "0g", "O0g" -> "00g", "Oml" -> "0ml", "O,5l" -> "0,5l",
   * "k g" -> "kg", "m l" -> "ml", "o pak" -> "opak"; "500g", "kg" and "pak" pass through unchanged.
   */
  fun normalizeWrappedSuffix(line: String): String? {
    val trimmed = line.trim()
    if (trimmed.isEmpty() || trimmed.length > 10) return null
    if (!wrappedSuffixCandidateRx.matches(trimmed)) return null
    // A split unit is one token again: the printer never puts a space inside "kg" on purpose.
    val collapsed = whitespaceRx.replace(trimmed, "")
    val parts = wrappedSuffixPartsRx.matchEntire(collapsed) ?: return null
    val unit = parts.groupValues[2]
    if (unit.lowercase().trimEnd('.') in countingPackUnits) return collapsed
    val digits = parts.groupValues[1].map { if (it == 'O' || it == 'o') '0' else it }.joinToString("")
    return digits + unit
  }

  private val voidStornoRx = Regex(
    """(\bSTORNO\b|\bANULOWAN|\bWYCOFAN)""",
    RegexOption.IGNORE_CASE
  )

  private val nonFoodSkipRx = Regex(
    """(REKLAM[ÓO]WKA|TORBA\s+(?:FOLIOW|PAPIEROW|ZAKUP|EKO|BAWE|CHLODN)|SIATKA\s+ZAKUP|OP[ŁL]ATA\s+RECYKL|OP[ŁL]\.?\s*RECYKL|\bKAUCJA\b|\b(?:OPAK\w*|BUT\w*)\.?\s+(?:ZWROTN|KAUCYJ)|DO[ŁL]ADOWANIE|KARTA\s+PODARUNK)""",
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
  private val extraNonFoodRx = Regex("""\b(?:papieros|tyton|heets|terea|iqos|marlboro|lotto|zdrapk|gazeta|czasopism|bilet|karma\b|dla (?:kot|psa\b|psow)|whiskas|pedigree|friskies|szampon|odzywka do|mydl[oa]\b|dezodorant|woda utlenion|balsam do|krem do (?:rak|twarzy|stop|ciala)|zel (?:pod|do)\b|past[ay] do zeb|plyn do)""")

  // ---- Look-alike products that must not stand for a cooking ingredient ----

  /** Per ingredient: names that look like it but are another product ("masło orzechowe" is not butter). */
  private val excludedLookAlikes: Map<String, Regex> = mapOf(
    "butter" to Regex(
      """\bmasl[oa] ?(?:orzech|arachid|shea|kakao|kakaow|ghee|klarow)|\bmaslan|\bghee\b|""" +
        """\btost masl|\bbulka masl|\brogal masl|\bciastk|\bherbatnik"""
    ),
    // A weighed "Filet" is chicken breast, but a named fish or turkey fillet never is.
    "chicken_fillet" to Regex(
      """\b(?:indyk|indi|losos|dorsz|mintaj|sledz|makrel|pstrag|morszczuk|mirun|tilapi|halibut|""" +
        """ryb|karp|sandacz|tuncz|wieprz|wolow|kaczk|gesi|anchov)"""
    ),
    "salmon_fish" to Regex("""\b(?:dorsz|mintaj|sledz|makrel|pstrag|morszczuk|mirun|tilapi|halibut|karp|sandacz|tuncz)"""),
    "halibut_fish" to Regex("""\b(?:dorsz|mintaj|makrel|pstrag|morszczuk|mirun|tilapi|karp|sandacz)"""),
    "pollock_fillet" to Regex("""\b(?:dorsz|makrel|pstrag|morszczuk|mirun|tilapi|halibut|karp|sandacz)"""),
    "bell_pepper" to Regex("""\bmiel|\bwedz|\bkonserw|\bmarynow"""),
    "dried_onion" to Regex("""\bprazon"""),
    "cabbage" to Regex("""\bkisz|\bkwasz"""),
    "canned_green_peas" to Regex("""\bmroz"""),
    "corn_puffs" to Regex("""\bplatki"""),
    // "Mak" on a Biedronka receipt is nearly always "Makaron": poppy seeds say so by name.
    "poppy_seeds" to Regex(
      """\bmak(?:aron|\s*(?:spag|penne|swid|fusil|pior|rurk|kokard|nitk|muszl|lasag|tagliat|lazank|""" +
        """farfal|gniazd|wstazk|pastani|lubella|barilla|combino|kuch\s*smak|durum|jaj|pelnoz|pszen|""" +
        """ryzow|sojow|azjat|ramen|udon))|\bmaka\b|\bmakrel|\bmakaronik|\bmakowiec|\bbig\s*mac"""
    ),
    "plum" to Regex("""\bpomid|\bschab|\bsledz|\bherbat|\bczekolad|\bcukierk|\bpowidl"""),
    "milk" to Regex(
      """\bmleko (?:kokos|owsian|sojow|migdal|ryzow|roslin|zag\b|zageszcz|skondens|w proszku|czekolad|kakao|truskaw|banan|wanil)|""" +
        """\bmleczk|\bmleczn|\bnapoj|\bb(?:ez)? ?lakt"""
    ),
    "coconut_milk" to Regex("""\b(?:czekolad|kakao|wanil|truskaw|banan)"""),
    "bread" to Regex("""\bkwas chleb|\bmaka\b|\bzakwas|\bprzypraw|\bchlebow"""),
    "rolls" to Regex("""\bbulk[aiy] tart|\bmaka\b"""),
    "hard_cheese" to Regex("""\bserek|\bsernik|\bserow"""),
    "coffee" to Regex("""\bcukierk|\blatte\b|\bcappuccino\b"""),
    "yogurt" to Regex("""\bjogurt pitny""")
  )

  /** Processed products named after a fruit or vegetable: tomato juice is not tomatoes, pumpkin seeds are not pumpkin. */
  private val processedProduceRx = Regex(
    """\b(?:sok|soki|nektar|napoj|syrop|dzem|konfitur|powidl|kompot|lemoniad|herbat\w*|zupa|zupka|sos|mus|musy|musik|""" +
      """przecier|platki|galaretk|kisiel|budyn|przypraw\w*|aromat|pestk\w*|suszon\w*|prazon\w*|granulowan\w*|kandyzow\w*|liofiliz\w*|chips\w*|chrupk\w*)\b"""
  )

  /**
   * Private labels and manufacturer names that open a Polish receipt line before the product does
   * ("Pilos Mleko UHT", "Pastani Makaron"). Everywhere else the first word *is* the product.
   */
  private val knownReceiptBrands = setOf(
    "pilos", "pikok", "combino", "freshona", "belbake", "kania", "alesto", "vemondo", "delikate",
    "swiatowid", "pastani", "culineo", "marinero", "fruvita", "riviva", "polaris", "govege", "klc",
    "mlekovita", "mlekpol", "laciate", "piatnica", "lowicz", "winiary", "winary", "pudliszki",
    "lubella", "sokolow", "tarczynski", "biedronka", "lidl", "kaufland", "auchan", "dino", "hortex",
    "tymbark", "bakoma", "zott", "danone", "krasnystaw", "roleski", "kotlin", "decomorreno",
    "decomor", "wedel", "milka", "knorr", "kamis", "prymat", "kucharek", "bonduelle", "dawtona",
    "krakus", "barilla", "rzeznik", "crownfield", "hochland", "almette", "nestle", "jacobs",
    "tchibo", "activia", "primo", "mrowka", "ryneczek"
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
    if (Lookalikes.isBabyFood(normKey)) return true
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
    // Before the abbreviations: "KARMA DLA KOTA FILET" is not a chicken fillet.
    if (extraNonFoodRx.containsMatchIn(normKey)) return ReceiptSkipReason.NON_FOOD
    catalogNameMatch(titleRaw, normKey, catalog)?.let {
      if (it.ingredient.aisle == AisleCategory.HOUSEHOLD) return ReceiptSkipReason.NON_FOOD
      if (it.isExact) return null
    }
    if (abbreviationRuleMatch(titleRaw, normKey, catalog) != null) return null
    return when (GroceryClassifier.classify(titleRaw)) {
      GroceryClassifier.Kind.NON_FOOD -> ReceiptSkipReason.NON_FOOD
      GroceryClassifier.Kind.ALCOHOL -> ReceiptSkipReason.ALCOHOL
      else -> null
    }
  }

  // ---- Products printed under the catalog's own name ----

  private class NameMatch(val ingredient: CanonicalIngredient, val isExact: Boolean)

  /** The tax letter at the end of a line, but not the grams of "200 G". */
  private val trailingVatNotGramsRx = Regex("""\s+[a-f]$|(?<!\d)\s+g$""")
  private val percentValueRx = Regex("""(\d+)(?:[.,](\d+))?\s*%""")
  private val eitherWordRx = Regex("""([^\s/()]+)/([^\s/()]+)""")
  private val bracketsRx = Regex("""\([^)]*\)""")

  /**
   * The words of a name to compare it by. The fat content stays, as the one word "p18" or "p3x2":
   * it is all that tells one cream from another.
   */
  private fun nameWords(raw: String): List<String> {
    var s = repairPolishReceiptOcr(foldPolishDiacritics(splitGluedWords(raw))).replace(trailingVatNotGramsRx, "")
    s = percentValueRx.replace(s) { m ->
      val tenths = m.groupValues[2].trimEnd('0')
      " p${m.groupValues[1]}${if (tenths.isEmpty()) "" else "x$tenths"} "
    }
    s = s.replace(packWeightRx, " ").replace(looseWeightWordRx, " ").replace(nonKeyCharRx, " ").trim()
    return if (s.isEmpty()) emptyList() else s.split(whitespaceRx)
  }

  /** The catalog's names cut into words once: every line of a receipt is held against all of them. */
  private val spellingsOf = ConcurrentHashMap<String, List<List<String>>>()

  /** The ways a catalog name can be printed: without its note in brackets, by either side of a "/". */
  private fun spellings(name: String): List<List<String>> = spellingsOf.getOrPut(name) {
    val whole = listOf(name, name.replace(bracketsRx, " "))
    (whole + whole.flatMap { it.split(" / ") })
      .flatMap { listOf(it, eitherWordRx.replace(it, "$1"), eitherWordRx.replace(it, "$2")) }
      .map { nameWords(it) }.filter { it.isNotEmpty() }.distinct()
  }

  private const val WHOLE_WORD_FIT = 9

  /** How well a printed word stands for a word of the name: as it is, in another case, cut short; 0 = not at all. */
  private fun wordFit(printed: String, word: String): Int = when {
    printed == word -> 10
    word.length < 4 || word.any { it.isDigit() } -> 0
    ProductSearchEngine.sameStem(printed, word) -> WHOLE_WORD_FIT
    printed.length >= 4 && word.startsWith(printed) -> 5
    else -> 0
  }

  private val qualifierWords = setOf("z", "ze", "w", "we", "na", "do", "o")

  @Volatile private var wordsOfCatalog: Pair<List<CanonicalIngredient>, Set<String>>? = null

  /** Every word of the catalog's names: "kasza" is one, so it is no cut-short "kaszanka". */
  private fun catalogWords(catalog: List<CanonicalIngredient>): Set<String> {
    wordsOfCatalog?.takeIf { it.first === catalog }?.let { return it.second }
    val words = catalog.flatMapTo(HashSet()) { ing -> (ing.aliases + ing.namePl).flatMap { spellings(it).flatten() } }
    // Nor is "wino białe" a cut-short "winogrona białe".
    words += "wino"
    wordsOfCatalog = catalog to words
    return words
  }

  /** The sum of [wordFit] when every word of [name] is printed in [line], or 0. A filling ("z …") is not the product. */
  private fun allWordsFit(line: List<String>, name: List<String>, known: Set<String>): Int {
    val tail = line.indexOfFirst { it in qualifierWords && it !in name }.let { if (it < 0) line.size else it }
    val free = line.subList(0, tail).toMutableList()
    var sum = 0
    for (word in name) {
      val best = free.maxByOrNull { wordFit(it, word) } ?: return 0
      val fit = wordFit(best, word)
      if (fit == 0 || (fit < WHOLE_WORD_FIT && best in known)) return 0
      sum += fit
      free.remove(best)
    }
    return sum
  }

  /**
   * The product whose own name or alias the line prints, in any order and with anything added to it:
   * "PAPRYKA MIEL SŁODKA" is the spice, whatever the abbreviations below make of "papryka slodk".
   * Two products named equally well leave the line to those abbreviations.
   */
  private fun catalogNameMatch(titleRaw: String, normKey: String, catalog: List<CanonicalIngredient>): NameMatch? {
    val printed = nameWords(titleRaw)
    val line = printed.dropWhile { w -> knownReceiptBrands.any { w.startsWith(it) } }.ifEmpty { printed }
    if (line.isEmpty()) return null
    val sorted = line.sorted()
    fun isPrinted(name: String) = spellings(name).any { it.size == line.size && it.sorted() == sorted }
    catalog.firstOrNull { isPrinted(it.namePl) }?.let { return NameMatch(it, isExact = true) }
    catalog.firstOrNull { ing -> ing.aliases.any(::isPrinted) }?.let { return NameMatch(it, isExact = true) }

    val known = catalogWords(catalog)
    var best: CanonicalIngredient? = null
    var bestScore = 0
    var isTie = false
    for (ing in catalog) {
      var own = 0
      for (i in -1 until ing.aliases.size) {
        for (words in spellings(if (i < 0) ing.namePl else ing.aliases[i])) {
          // One word alone is too little: "masło" is in "masło orzechowe" as well.
          if (words.size < 2 || words.none { wordFit(line[0], it) > 0 }) continue
          val fit = allWordsFit(line, words, known)
          // A name goes before an alias, but not when it is a guess: "SMIET" is śmietana and śmietanka.
          val isOwnName = i < 0 && fit >= words.size * WHOLE_WORD_FIT
          if (fit > 0) own = max(own, words.size * 1000 + fit * 2 + if (isOwnName) 1 else 0)
        }
      }
      if (own == 0 || own < bestScore || isExcludedLookAlike(ing.id, ing.aisle, normKey)) continue
      isTie = own == bestScore
      best = ing
      bestScore = own
    }
    return best?.takeUnless { isTie }?.let { NameMatch(it, isExact = false) }
  }

  /** Every ingredient the built-in abbreviation rules point at, so a test can check they all exist. */
  fun abbreviationRuleIngredientIds(): List<String> = receiptAbbreviationRules.map { it.first }.distinct()

  private fun abbreviationRuleMatch(
    titleRaw: String,
    normKey: String,
    catalog: List<CanonicalIngredient>
  ): CanonicalIngredient? {
    val exactFolded = repairPolishReceiptOcr(foldPolishDiacritics(splitGluedWords(titleRaw))).trim()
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

  /** The company or a heading of its name alone: "netto" by itself is also the price without tax and the net weight. */
  private val nettoShopRx = Regex("""\bnetto\s+(?:indygo\b|sp\.?\s*z\b)|\bnetto\+|\A\s*netto\s*\n""")
  private val fractionalKgWordRx = Regex("""\b(luz|na wage|waga)\b""")
  private val kgInLineRx = Regex("""\d+[.,]\d+\s*kg\b""")
  private val threeDecimalsRx = Regex("""^\d+[.,]\d{3}$""")

  // CamelCase and glued word/digit boundaries, as printed by the Moja Biedronka app:
  // "MąkaT450PlonNat1kg" -> "Mąka T450 Plon Nat 1kg", "MajonezWinary500ml" -> "Majonez Winary 500ml".
  private val lowerUpperRx = Regex("""([a-ząćęłńóśźż])([A-ZĄĆĘŁŃÓŚŹŻ])""")
  private val digitUpperRx = Regex("""(\d)([A-ZĄĆĘŁŃÓŚŹŻ])""")
  private val lowerDigitRx = Regex("""([a-ząćęłńóśźż])(\d)""")

  // ---- ML Kit Latin OCR repair on Polish product names ---------------------------------------
  // ML Kit reads Polish diacritics with the nearest Latin shape ("ł" -> "t", "ą" -> "q"/"g") and
  // drops a space into the middle of a word when the thermal print smears. Both wreck fuzzy
  // matching ("Pomi dor śliwk" scored as "śliwki", the plum). Each pattern is a property: a single
  // receipt runs this over hundreds of catalog comparisons.
  private val ocrSpaceFixes: List<Pair<Regex, String>> = listOf(
    Regex("""\bpomi\s+dor""") to "pomidor",
    Regex("""\bd[lt]\s+ug""") to "dlug",
    Regex("""\bpl\s+on\s*nat""") to "plon nat",
    Regex("""\bml\s+dol""") to "mldol",
    Regex("""\bog[o0]\s+rek""") to "ogorek",
    Regex("""\bpie\s+czark""") to "pieczark",
    Regex("""\bziem\s+niak""") to "ziemniak",
    Regex("""\bkur\s+czak""") to "kurczak",
    Regex("""\bma\s+karon""") to "makaron",
    Regex("""\bswie\s+z""") to "swiez",
    Regex("""\bsli\s+wk""") to "sliwk",
    Regex("""\bsmiet\s+an""") to "smietan",
    Regex("""\btwar\s+og""") to "twarog"
  )

  /** "ą" printed as "q" or "g": "MqkaT450" / "MgkaT450" are both "Mąka T450". */
  private val ocrOgonekFixes: List<Pair<Regex, String>> = listOf(
    Regex("""\bm[qg]k([aiy]?)\b""") to "mak$1",
    Regex("""\bsl[qg]sk""") to "slask",
    Regex("""\bp[qg]cz""") to "pacz",
    Regex("""\bw[qg]tr""") to "watr",
    Regex("""\bpi[qg]tnic""") to "piatnic",
    Regex("""\bmosi[qg]dz""") to "mosiadz"
  )

  /** "ł" printed as "t": "Mast Extra" is "Masło Extra", "Ryż Biaty Dtugo" is "Ryż Biały Długo". */
  private val ocrStrokeLFixes: List<Pair<Regex, String>> = listOf(
    Regex(
      """\bmas[tl](?=\s*(?:ekst|extra|ex\b|polsk|ose|smiet|klar|82|83|bez|mldol|ml\b|pilos|laci|mlekov))"""
    ) to "maslo ",
    Regex("""\bmastan""") to "maslan",
    Regex("""\bbiat([yiae])\b""") to "bial$1",
    Regex("""\bdtug""") to "dlug",
    Regex("""\bbutk([aiy])\b""") to "bulk$1",
    Regex("""\bjabtk""") to "jablk",
    Regex("""\bkietb""") to "kielb",
    Regex("""\bsatat""") to "salat",
    Regex("""\bptatk""") to "platk",
    Regex("""\bptyn\b""") to "plyn",
    Regex("""\btosos""") to "losos",
    Regex("""(?<=\bser |\bcebula |\bpapryka |\bmelon )zott([yiae])\b""") to "zolt$1"
  )

  /**
   * Repairs ML Kit's systematic misreadings of Polish product names. [foldedAndSplit] must already
   * be lower case with diacritics folded and glued words split.
   */
  fun repairPolishReceiptOcr(foldedAndSplit: String): String {
    if (foldedAndSplit.isEmpty()) return foldedAndSplit
    var s = foldedAndSplit
    for ((rx, repl) in ocrSpaceFixes) s = rx.replace(s, repl)
    for ((rx, repl) in ocrOgonekFixes) s = rx.replace(s, repl)
    for ((rx, repl) in ocrStrokeLFixes) s = rx.replace(s, repl)
    return s
  }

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
    var s = repairPolishReceiptOcr(foldPolishDiacritics(splitGluedWords(rawProductTitle)))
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
      nettoShopRx.containsMatchIn(folded) -> "netto"
      else -> null
    }
  }

  /** What the whole receipt came to, when its total is in [rawText]. */
  internal fun totalOf(rawText: String): Double? =
    rawText.lineSequence().firstNotNullOfOrNull { sumaAmountRx.find(normalizeOcrLine(it.trim())) }
      ?.let { it.groupValues[1].replace(',', '.').toDoubleOrNull() }

  /** Whether a receipt begins in [rawText]. */
  internal fun hasHeading(rawText: String): Boolean = rawText.lineSequence().any { headerMarkerRx.containsMatchIn(normalizeOcrLine(it.trim())) }

  /** Whether [rawText] reaches the end of the products. */
  internal fun hasTotal(rawText: String): Boolean = rawText.lineSequence().any { footerMarkerRx.containsMatchIn(normalizeOcrLine(it.trim())) }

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
          val isWeighted = isFractionalKg(multStr, line.trim().removePrefix(rawTitle), rawTitle)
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
      if (extracted.isNotEmpty() && pendingTitleLine == null) {
        val suffix = normalizeWrappedSuffix(line)
        if (suffix != null) {
          afterDiscountLine = false
          extracted.last().let { it.titleRaw = joinWrappedSuffix(it.titleRaw, suffix) }
          continue
        }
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
      // Hidden lines stay one per printed row, so the review screen's "N hidden" count is exact.
      items = mergeDuplicateReceiptLines(resolvedItems),
      totalPln = receiptTotal,
      skippedItems = skippedItems
    )
  }

  /** "0,850 >x17,99": a speck read as a sign between the amount and its "x". */
  private val speckBeforeTimesRx = Regex("""(?<=\d)\s*[<>«»‹›|·•~^'`"]\s*(?=[xX×*]\s*\d)""")

  /** "0, 850 x17,99": the weight of loose goods, told by the "x" after it. */
  private val splitWeightRx = Regex("""(?<=\d)\s*[.,]\s*(?=\d{3}\s*(?:kg\s*)?[xX×*]\s*\d)""")
  private val splitDecimalRx = Regex("""(?<=\d)\s*([.,])\s+(?=\d{2}(?!\d))|(?<=\d)\s+([.,])\s*(?=\d{2}(?!\d))""")
  private val noisyNumberRx = Regex("""(?<![A-Za-zĄĆĘŁŃÓŚŹŻąćęłńóśźż])[0-9OoIlS]{1,4}[.,][0-9OoIlS]{2,3}(?![A-Za-zĄĆĘŁŃÓŚŹŻąćęłńóśźż])""")

  /** "Mleko 3,2% ll": no Polish word is written so, it is one litre. */
  private val oneLitreRx = Regex("""(?<=\s)[lI]l(?=\s|$)""")

  private val litresRx = Regex("""\d{1,2}[.,]\d{1,2}l""")
  private val timesAheadRx = Regex("""\d\s*(?:szt\.?|op\.?)?\s*[xX×*]\s*\d""")
  private val timesJustBeforeRx = Regex("""\d\s+[xX×*]\s*$|[xX×*]\s+$""")
  private val amountBeforeRx = Regex("""\d[.,]\d{2}(?!\d)""")
  private val bottleSizes = setOf(
    "0,2", "0,25", "0,3", "0,33", "0,4", "0,5", "0,7", "0,75", "0,9", "0,95", "1,0", "1,25", "1,5", "1,75", "2,0", "2,25", "2,5", "3,0", "5,0"
  )

  /** The "l" of a bottle in a product's name ("Woda 1,5l"), not a misread 1 at the end of a price. */
  private fun isLitres(token: String, before: String, after: String): Boolean {
    if (!litresRx.matches(token) || before.count { it.isLetter() } < 3) return false
    if (after.trimStart().firstOrNull()?.let { it in "xX×*" } == true) return false
    // The quantity and the price are still to come, so this is the name.
    if (timesAheadRx.containsMatchIn(after)) return true
    return token.dropLast(1).replace('.', ',') in bottleSizes &&
      !timesJustBeforeRx.containsMatchIn(before) && !amountBeforeRx.containsMatchIn(before)
  }

  /**
   * Repairs typical OCR damage in price/quantity columns of crumpled or low-contrast receipts:
   * "3 ,49" / "3, 49" -> "3,49" and look-alike letters inside numbers ("O,99" -> "0,99", "l,49" -> "1,49").
   */
  fun normalizeOcrLine(line: String): String {
    if (line.isEmpty()) return line
    var out = splitDecimalRx.replace(line) { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }
    out = speckBeforeTimesRx.replace(out, " ")
    out = splitWeightRx.replace(out) { it.value.trim() }
    out = oneLitreRx.replace(out, "1l")
    out = noisyNumberRx.replace(out) { m ->
      val token = m.value
      if (token.none { it.isDigit() } || isLitres(token, out.substring(0, m.range.first), out.substring(m.range.last + 1))) token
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
  /** A name cut inside its unit: "…ugo1k" + "g" is "1kg", "…500m" + "l" is "500ml". */
  private val cutUnitHeadRx = Regex("""\d\s*[kKmM]$""")

  private fun joinWrappedSuffix(title: String, suffix: String): String {
    val head = title.trimEnd()
    val tail = suffix.trim()
    if (head.isEmpty()) return tail
    if (tail.isEmpty()) return head
    val headLast = head.last()
    val tailFirst = tail.first()
    val glued =
      // "50" + "0g" -> "500g", "1" + "kg" -> "1kg"
      (headLast.isDigit() && (tailFirst.isDigit() || tailFirst.isLetter())) ||
        // "…1k" + "g" -> "…1kg", "…500m" + "l" -> "…500ml"
        (cutUnitHeadRx.containsMatchIn(head) && (tailFirst == 'g' || tailFirst == 'G' || tailFirst == 'l' || tailFirst == 'L')) ||
        // "4sztO" + "pak" -> "4sztOpak"
        (tail.equals("pak", ignoreCase = true) && (headLast.isLetter() || headLast == '0' || headLast == 'O'))
    return if (glued) head + tail else "$head $tail"
  }

  /** [amounts]: the line without the name, for "2,5kg" in a name is the size of a counted pack. */
  private fun isFractionalKg(multRaw: String, amounts: String, titleRaw: String): Boolean {
    val foldedTitle = foldPolishDiacritics(titleRaw)
    val foldedLine = foldPolishDiacritics(amounts)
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

  /** "SalataBaby4szt0pak": the printer glued the pack word onto the piece count, hiding "4szt". */
  private val gluedPackWordRx = Regex("""(?<=szt)[0O]?(?:opak|pak|op)\.?$""", RegexOption.IGNORE_CASE)

  private fun parseEmbeddedPackSize(titleRaw: String): Pair<Double, UnitCode>? {
    val title = titleRaw.trimEnd().replace(gluedPackWordRx, "")
    // Find last valid pack size in title (avoiding fat percentages because % isn't matched by embeddedPackRx)
    val matches = embeddedPackRx.findAll(title).toList()
    val m = matches.lastOrNull() ?: return null
    val num = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
    if (num <= 0.0) return null
    val packs = multipackPrefixRx.find(title.substring(0, m.range.first))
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
  // The Moja Biedronka app cuts the name column at 16 characters, so the pack size can be left
  // half-printed when its wrapped tail was cropped out of the photo: "…Dlugo1k" is 1 kg of rice,
  // "…PlonNat1" a 1 kg bag of flour, "…MlDol20" a 200 g block of butter.
  private val cutKiloTailRx = Regex("""[a-zA-Z]\s*(\d{1,2})\s*[kK]$""")
  private val cutThousandTailRx = Regex("""[a-zA-Z]1$""")
  private val cutHundredsTailRx = Regex("""[a-zA-Z\s](20|50)$""")

  /**
   * The pack size of a name whose last digits were cut off mid-number. Only fires on a trailing
   * truncated number, so "SER GOUDA PLASTRY" never gains an invented weight.
   */
  private fun truncatedPackSize(
    titleRaw: String,
    canonical: CanonicalIngredient?
  ): Pair<Double, UnitCode>? {
    val title = titleRaw.trimEnd()
    val unit = canonical?.defaultUnit?.takeIf { it == UnitCode.GRAM || it == UnitCode.MILLILITER }
    cutKiloTailRx.find(title)?.let { m ->
      val kilos = m.groupValues[1].toDoubleOrNull() ?: return@let
      if (kilos in 1.0..5.0) return KitchenEngine.roundQty(kilos * 1000.0) to (unit ?: UnitCode.GRAM)
    }
    if (unit == null) return null
    val pack = canonical.typicalPackQty
    if (cutThousandTailRx.containsMatchIn(title) && pack == 1000.0) return 1000.0 to unit
    val hundreds = cutHundredsTailRx.find(title)?.groupValues?.get(1)
    if (hundreds == "20" && pack in 180.0..250.0) return 200.0 to unit
    if (hundreds == "50" && pack in 400.0..500.0) return 500.0 to unit
    return null
  }

  private fun receiptQuantity(
    raw: RawExtractedItem,
    targetUnit: UnitCode?,
    aisle: AisleCategory? = null,
    canonical: CanonicalIngredient? = null
  ): Pair<Double, UnitCode> {
    if (raw.isWeightedKg) {
      // Sold by weight ("0,456 kg x 6,99"): keep the weighed amount in grams
      return KitchenEngine.roundQty(raw.receiptMultiplier * 1000.0) to UnitCode.GRAM
    }
    // Sold by count ("2 x 3,49"): the receipt's quantity column says how many packs
    val count = KitchenEngine.roundQty(raw.receiptMultiplier.coerceAtLeast(1.0))
    val pack = parseEmbeddedPackSize(raw.titleRaw)
      ?: truncatedPackSize(raw.titleRaw, canonical)
      ?: return count to UnitCode.PCS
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

  // ---- Grouping the same product bought twice on one receipt ----------------------------------

  /** How close two names must read before two rows count as the same product. */
  private const val DUPLICATE_KEY_SIMILARITY = 0.85

  /** Two rows of the same product are priced within this much of each other. */
  private const val SIBLING_PRICE_TOLERANCE = 0.25

  private fun sameProductName(a: String, b: String): Boolean {
    if (a.isBlank() || b.isBlank()) return false
    if (a == b) return true
    return max(trigramSimilarity(a, b), normalizedLevenshteinSimilarity(a, b)) >= DUPLICATE_KEY_SIMILARITY
  }

  private fun pricesWithinTolerance(a: Double?, b: Double?): Boolean {
    if (a == null || b == null || a <= 0.0 || b <= 0.0) return false
    return kotlin.math.abs(a - b) / max(a, b) <= SIBLING_PRICE_TOLERANCE
  }

  /** How many packs the amount of a row covers, by what one costs and what was paid. */
  private fun packsIn(line: RecognizedReceiptLine): Int {
    val one = line.unitPricePln?.takeIf { it > 0.0 } ?: return 1
    val packs = (line.lineTotalPln ?: return 1) / one
    val whole = kotlin.math.round(packs)
    return if (whole >= 2.0 && kotlin.math.abs(packs - whole) < 0.02) whole.toInt() else 1
  }

  /**
   * Gives a row its pack size back from its own twin. Screen and paper OCR often reads the wrapped
   * tail of one row ("MąkaT450PlonNat1" + "kg" -> 1 000 g) and loses it on the identical row below
   * ("MgkaT450Pl onNat1" -> 1 pc), which would otherwise stop the two from merging.
   */
  private fun inferSiblingPackSizes(lines: List<RecognizedReceiptLine>): List<RecognizedReceiptLine> {
    if (lines.size < 2) return lines
    if (lines.none { it.unit == UnitCode.PCS && it.ingredientId != null }) return lines
    // A weighed row says nothing about a pack, and neither does an amount typed by hand.
    val packs = lines.filter { it.unit != UnitCode.PCS && !it.isWeighed && !it.isEdited }
    return lines.map { line ->
      if (line.ingredientId == null || line.unit != UnitCode.PCS || line.isEdited) return@map line
      val sibling = packs.firstOrNull { other ->
        other.id != line.id &&
          other.ingredientId == line.ingredientId &&
          (sameProductName(line.normalizedKey, other.normalizedKey) ||
            max(
              trigramSimilarity(line.normalizedKey, other.normalizedKey),
              normalizedLevenshteinSimilarity(line.normalizedKey, other.normalizedKey)
            ) >= if (pricesWithinTolerance(line.unitPricePln, other.unitPricePln)) 0.6 else 0.75)
      } ?: return@map line
      line.copy(
        quantity = KitchenEngine.roundQty(line.quantity * sibling.quantity / packsIn(sibling)),
        unitCode = sibling.unitCode
      )
    }
  }

  private val mergedRowsRx = Regex("^(\\d{1,3})× ")

  /** How many rows of the receipt [line] stands for: it may have been put together before. */
  private fun rowsIn(line: RecognizedReceiptLine): Int = mergedRowsRx.find(line.rawLine)?.groupValues?.get(1)?.toInt() ?: 1

  /**
   * Collapses rows of the same product into one. Self-checkout tills and the Moja Biedronka app
   * print two identical packs as two "1.0 x" rows, which must reach the pantry as one row of two.
   */
  fun mergeDuplicateReceiptLines(lines: List<RecognizedReceiptLine>): List<RecognizedReceiptLine> {
    if (lines.size < 2) return lines
    val prepared = inferSiblingPackSizes(lines)

    // Bucket by product and measurement kind, then split each bucket by how the name actually
    // reads: six different loaves are all "bread", but they are six products on the shelf.
    val buckets = LinkedHashMap<String, MutableList<MutableList<RecognizedReceiptLine>>>()
    val order = ArrayList<MutableList<RecognizedReceiptLine>>()
    for (line in prepared) {
      val bucketKey = when {
        line.ingredientId != null -> "i:${line.ingredientId}|${line.unit.group}"
        line.normalizedKey.isNotBlank() -> "k:${line.normalizedKey}|${line.unit.group}"
        else -> "u:${line.id}"
      }
      val groups = buckets.getOrPut(bucketKey) { ArrayList() }
      val existing = groups.firstOrNull { g ->
        line.ingredientId == null || sameProductName(g[0].normalizedKey, line.normalizedKey)
      }
      if (existing != null) {
        existing += line
      } else {
        val fresh = arrayListOf(line)
        groups += fresh
        order += fresh
      }
    }

    return order.map { group ->
      if (group.size == 1) return@map group[0]
      val first = group[0]
      var qty = 0.0
      for (l in group) {
        qty += if (l.unit == first.unit) l.quantity
        else KitchenEngine.fromBaseUnit(KitchenEngine.toBaseUnit(l.quantity, l.unit), first.unit)
      }
      val hasTotal = group.any { it.lineTotalPln != null }
      first.copy(
        quantity = KitchenEngine.roundQty(qty),
        lineTotalPln = if (hasTotal) KitchenEngine.roundQty(group.sumOf { it.lineTotalPln ?: 0.0 }) else null,
        confidence = group.maxOf { it.confidence },
        isSelected = group.any { it.isSelected },
        isWeighed = group.any { it.isWeighed },
        isEdited = group.any { it.isEdited },
        rawLine = "${group.sumOf(::rowsIn)}× ${mergedRowsRx.replace(first.rawLine, "")}"
      )
    }
  }

  data class MatchCandidate(
    val canonical: CanonicalIngredient?,
    val learned: LearnedReceiptMapping?,
    val confidence: Double
  )

  /** "cukier puder" is not "cukier", so a word may be missing only when it is a brand or the size ("400"). */
  private fun sameProductWords(a: String, b: String): Boolean {
    fun words(key: String) = key.split(' ').filter { w -> w.any { it.isLetter() } && knownReceiptBrands.none { w.startsWith(it) } }.sorted()
    if (a.replace(" ", "") == b.replace(" ", "")) return true
    return words(a).let { it.isNotEmpty() && it == words(b) }
  }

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

    // 2. Corrections saved for the same words: in another order, cut apart by the OCR, or with a brand
    if (normKey.isNotEmpty()) {
      for ((savedKey, mapping) in userDictionary) {
        if (savedKey.length >= 5 && sameProductWords(savedKey, normKey)) {
          val c = catalog.firstOrNull { it.id == mapping.ingredientId }
          if (isExcludedLookAlike(mapping.ingredientId, c?.aisle, normKey)) continue
          return MatchCandidate(canonical = c, learned = mapping, confidence = 0.97)
        }
      }
    }

    // 3. The catalog's own name for it
    catalogNameMatch(titleRaw, normKey, catalog)?.let {
      return MatchCandidate(canonical = it.ingredient, learned = null, confidence = if (it.isExact) 0.96 else 0.94)
    }

    // 4. Built-in Polish receipt abbreviation stems
    abbreviationRuleMatch(titleRaw, normKey, catalog)?.let {
      return MatchCandidate(canonical = it, learned = null, confidence = 0.93)
    }

    // 5. Fuzzy search (Trigram Sorensen-Dice + Word-level Normalized Levenshtein) over catalog.
    //    Only the product part of the name counts: "pierogi z serem" are pierogi, not cheese.
    if (normKey.isEmpty()) return MatchCandidate(null, null, 0.0)
    val productKey = normKey.split(qualifierSplitRx, limit = 2).first()
      .takeIf { head -> head.split(' ').any { it.length >= 3 } } ?: normKey
    val receiptTokens = productKey.split(' ').filter { it.length >= 3 }
    // Private labels and big brands lead the name instead of the product ("Pilos Mleko UHT"),
    // so for those the head-noun rule has to look past the first word.
    val firstTokenIsBrand = receiptTokens.isNotEmpty() &&
      knownReceiptBrands.any { receiptTokens[0].startsWith(it) }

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
          // — but only when it is the receipt's own head noun. On a Polish till the first word is
          // the product and the rest qualifies it, so "Pomidor śliwk" is a tomato, not a plum, and
          // "Cebula czosnkowa" is an onion, not garlic. A leading brand ("Pilos Mleko") is skipped.
          if (phraseWords.size == 1 && phraseWords[0].length >= 4) {
            val headIdx = receiptTokens.indices.maxByOrNull { i ->
              normalizedLevenshteinSimilarity(receiptTokens[i], phraseWords[0])
            } ?: 0
            val headSim = normalizedLevenshteinSimilarity(receiptTokens[headIdx], phraseWords[0])
            if (headSim >= 0.80 && (headIdx == 0 || firstTokenIsBrand)) {
              tokenBest = max(tokenBest, headSim * 0.96)
            }
          }
          // The receipt's head noun is this entry's head noun: a small nudge over the look-alikes.
          if (normalizedLevenshteinSimilarity(receiptTokens[0], phraseWords[0]) >= 0.82) {
            tokenBest = min(1.0, tokenBest + 0.05)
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
    val (finalQty, finalUnit) = receiptQuantity(raw, targetUnit, canonical?.aisle, canonical)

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
      isSelected = learned != null || (canonical != null && match.confidence >= AUTO_SELECT_CONFIDENCE),
      isWeighed = raw.isWeightedKg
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

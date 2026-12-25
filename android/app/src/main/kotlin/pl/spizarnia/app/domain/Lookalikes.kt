package pl.spizarnia.app.domain

import java.util.concurrent.ConcurrentHashMap
import pl.spizarnia.app.data.GroceryClassifier
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AisleCategory

/**
 * Tells a product from the offers that only name it: baby formula is no milk, a drink is no lemon.
 * Leaflet rows stored on the phone or sent by the server may still carry the product's id, so both
 * the sync and the engine ask here.
 */
object Lookalikes {

  private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

  private val householdIds: Set<String> =
    SeedCatalog.ingredients.filter { it.aisle == AisleCategory.HOUSEHOLD }.mapTo(HashSet()) { it.id }

  /**
   * Formula, baby porridge and jars, by brand or by what the label calls them. No recipe is cooked
   * from them. Tested on the folded name; "kaszka manna" is plain semolina and must not match.
   */
  private val babyFood = rx(
    "\\bbebi(?:ko|lon)|\\bhipp\\b|\\bgerber\\b|bobovita|enfamil|\\bhumana\\b|\\bholle\\b(?! beek)|kabrita|neocate|sinlac|optipro|" +
      "\\bmleko\\s+(?:nan\\b|modyf|nast|poczatk|junior)|formula na bazie mleka|niemowl|dla juniora|" +
      "\\bpo \\d+\\.? ?(?:m-cu|mies)|\\bkaszka (?:mleczn|zboz|wieloz|ryz|owsian)"
  )

  /** Sold under the name of a dish or its parts: "Pomysł na… soczysty kurczak", "Lunchbox … kurczak pomidory". */
  private val seasoningMix = rx("^(?:pomysl na|fix|lunch ?box)\\b")

  /** Fruit and vegetables: ids that only the fresh (or plain frozen) product may claim. */
  private val ids: Set<String> =
    SeedCatalog.ingredients.filter { it.aisle == AisleCategory.VEG_FRUIT }.mapTo(HashSet()) { it.id }

  /**
   * Words that make an offer something else than the fruit or vegetable it names: "Sok pomidor",
   * "Napój 3 Cytryny", "Serek … pomidory", "Cukierki Śliwka", "Pestki dyni". "Na sok", "deserowe"
   * and "bezpestkowe" describe fresh fruit and must not match.
   */
  private val notFreshProduce = listOf(
    // Biedronka's own name for what comes in jars: "Nasza Spiżarnia borówka" is a jam
    rx("nasza spi[żz]arni"), rx("konfitur"), rx("powid[łl]"),
    // drinks
    rx("(?<!\\bna )(?<!\\bdo )\\bsok(?:i|u|iem)?\\b"), rx("nap[óo]j"), rx("\\bnektar\\b"), rx("oran[żz]ad"),
    rx("lemoniad"), rx("\\bpiwo\\b"), rx("radler"), rx("\\bwino\\b"), rx("(?<!\\bna )kompot"), rx("herbat"),
    rx("ice tea"), rx("izotoni"), rx("energetyczn"), rx("smoothie"), rx("koktajl\\b"), rx("\\bsyrop\\b"),
    rx("\\blikier"), rx("w[óo]dk"), rx("\\brum\\b"), rx("\\bgin\\b"),
    // dairy, desserts, baby food
    rx("\\bserek\\b"), rx("jogurt"), rx("\\bskyr\\b"), rx("\\bdeser(?:ek|y|ki)?\\b"), rx("\\blody\\b"),
    rx("\\bmus\\b"), rx("kaszk"), rx("obiadek"), rx("\\bkrem\\b"),
    // sweets, bakery, snacks, ready dishes
    rx("baton"), rx("cukierk"), rx("bombonier"), rx("czekolad"), rx("[żz]elk"), rx("galaretk"),
    rx("\\bciast"), rx("\\bbabka\\b"), rx("d[żz]em"), rx("konfitur"), rx("\\bwafl"), rx("pralin"), rx("na[łl][ęe]czowsk"), rx("polew"), rx("do mi[ęe]s"), rx("chips"),
    rx("chrupk"), rx("p[łl]atk"), rx("pierog"), rx("krokiet"), rx("\\bpizza\\b"), rx("frytk"),
    rx("\\bsur[óo]wk[ai]\\b"), rx("\\bsa[łl]atk[ai]\\b"), rx("\\bzupa\\b"), rx("barszcz"), rx("pan pomidor"), rx("o smaku"),
    // meat, pasta and snacks with the taste of something: "Pasztet drobiowy pomidor"
    rx("\\bpasztet"), rx("kie[łl]bas"), rx("\\bpar[óo]wk"), rx("\\bszynk"), rx("\\bkabanos"), rx("makaron"),
    rx("\\bkasza\\b"), rx("hummus"), rx("guacamole"), rx("kraker"), rx("paluszki"), rx("tortill"), rx("kanapk"),
    // fish and sushi with a slice of something
    rx("[śs]led[źz]"), rx("[śs]ledzi"), rx("[łl]oso[śs]"), rx("\\bryb[aęy]\\b"), rx("\\bsushi\\b"), rx("\\bwrap\\b"),
    // dried, spices, sauces, oils
    rx("^sk[óo]rka"),
    rx("suszon"), rx("pra[żz]on"), rx("kandyzow"), rx("\\bpestki\\b"), rx("mielon"), rx("granulow"),
    rx("w proszku"), rx("w syropie"), rx("bakaliow"), rx("\\bsos(?:ie)?\\b"), rx("ketchup"), rx("\\bpasta\\b"), rx("\\bolej\\b"), rx("\\bocet\\b"),
    // household
    rx("k[ąa]piel"), rx("prysznic"), rx("o zapachu"), rx("zapachow"), rx("[śs]wiec[ae]"),
    rx("p[łl]yn"), rx("[śs]ciereczk"), rx("\\bsod[ay]\\b"), rx("\\bkwas(?:ek|ki)\\b"), rx("myd[łl]"),
    rx("szampon"), rx("balsam"), rx("od[śs]wie[żz]acz"), rx("kapsu[łl]k"), rx("tabletk"), rx("\\bkarma\\b")
  )

  /** Tinned tomatoes are the catalog's `canned_tomatoes`, not the fresh ones. */
  private val tinnedTomatoes = listOf(rx("pelati"), rx("pomidory (?:ca[łl]e|krojone)"), rx("bez sk[óo]r"), rx("w puszce"))

  /** The engine asks about the same few hundred rows for every recipe, so each is decided once. */
  private val decided = ConcurrentHashMap<String, Boolean>()

  /** Whether [title] is formula, a baby porridge or a jar for babies. */
  fun isBabyFood(title: String): Boolean = babyFood.containsMatchIn(GroceryClassifier.normalize(title))

  /** Whether [title] is something else than the product [ingredientId] stands for. */
  fun isLookalike(ingredientId: String?, title: String): Boolean {
    if (ingredientId.isNullOrBlank() || ingredientId in householdIds) return false
    return decided.getOrPut("$ingredientId|$title") { decide(ingredientId, title) }
  }

  private fun decide(ingredientId: String, title: String): Boolean {
    val norm = GroceryClassifier.normalize(title)
    if (babyFood.containsMatchIn(norm) || seasoningMix.containsMatchIn(norm.trim())) return true
    if (ingredientId !in ids) return false
    val patterns = if (ingredientId == "tomatoes") notFreshProduce + tinnedTomatoes else notFreshProduce
    return patterns.any { it.containsMatchIn(title) || it.containsMatchIn(norm) }
  }
}

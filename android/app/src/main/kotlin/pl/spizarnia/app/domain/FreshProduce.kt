package pl.spizarnia.app.domain

import java.util.concurrent.ConcurrentHashMap
import pl.spizarnia.app.data.GroceryClassifier
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AisleCategory

/**
 * Tells a fruit or vegetable from the offers that only name one. Leaflet rows stored on the phone or
 * sent by the server may still carry the fresh product's id, so both the sync and the engine ask here.
 */
object FreshProduce {

  private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

  /** Fruit and vegetables: ids that only the fresh (or plain frozen) product may claim. */
  private val ids: Set<String> =
    SeedCatalog.ingredients.filter { it.aisle == AisleCategory.VEG_FRUIT }.mapTo(HashSet()) { it.id }

  /**
   * Words that make an offer something else than the fruit or vegetable it names: "Sok pomidor",
   * "Napój 3 Cytryny", "Serek … pomidory", "Cukierki Śliwka", "Pestki dyni". "Na sok", "deserowe"
   * and "bezpestkowe" describe fresh fruit and must not match.
   */
  private val notFreshProduce = listOf(
    // drinks
    rx("(?<!\\bna )(?<!\\bdo )\\bsok(?:i|u|iem)?\\b"), rx("nap[óo]j"), rx("\\bnektar\\b"), rx("oran[żz]ad"),
    rx("lemoniad"), rx("\\bpiwo\\b"), rx("radler"), rx("\\bwino\\b"), rx("(?<!\\bna )kompot"), rx("herbat"),
    rx("ice tea"), rx("izotoni"), rx("energetyczn"), rx("smoothie"), rx("koktajl\\b"), rx("\\bsyrop\\b"),
    rx("\\blikier"), rx("w[óo]dk"), rx("\\brum\\b"),
    // dairy, desserts, baby food
    rx("\\bserek\\b"), rx("jogurt"), rx("\\bskyr\\b"), rx("\\bdeser(?:ek|y|ki)?\\b"), rx("\\blody\\b"),
    rx("\\bmus\\b"), rx("kaszk"), rx("obiadek"), rx("\\bkrem\\b"),
    // sweets, bakery, snacks, ready dishes
    rx("baton"), rx("cukierk"), rx("bombonier"), rx("czekolad"), rx("[żz]elk"), rx("galaretk"),
    rx("\\bciast"), rx("\\bbabka\\b"), rx("d[żz]em"), rx("konfitur"), rx("\\bwafl"), rx("pralin"), rx("na[łl][ęe]czowsk"), rx("polew"), rx("do mi[ęe]s"), rx("chips"),
    rx("chrupk"), rx("p[łl]atk"), rx("pierog"), rx("krokiet"), rx("\\bpizza\\b"), rx("frytk"),
    rx("\\bsur[óo]wk[ai]\\b"), rx("\\bsa[łl]atk[ai]\\b"), rx("\\bzupa\\b"), rx("barszcz"), rx("pan pomidor"), rx("o smaku"),
    // fish and sushi with a slice of something
    rx("[śs]led[źz]"), rx("[śs]ledzi"), rx("[łl]oso[śs]"), rx("\\bryb[aęy]\\b"), rx("\\bsushi\\b"), rx("\\bwrap\\b"),
    // dried, spices, sauces, oils
    rx("^sk[óo]rka"),
    rx("suszon"), rx("pra[żz]on"), rx("kandyzow"), rx("\\bpestki\\b"), rx("mielon"), rx("granulow"),
    rx("w proszku"), rx("\\bsos\\b"), rx("ketchup"), rx("\\bpasta\\b"), rx("\\bolej\\b"), rx("\\bocet\\b"),
    // household
    rx("k[ąa]piel"), rx("prysznic"), rx("o zapachu"), rx("zapachow"), rx("[śs]wiec[ae]"),
    rx("p[łl]yn"), rx("[śs]ciereczk"), rx("\\bsod[ay]\\b"), rx("\\bkwas(?:ek|ki)\\b"), rx("myd[łl]"),
    rx("szampon"), rx("balsam"), rx("od[śs]wie[żz]acz"), rx("kapsu[łl]k"), rx("tabletk"), rx("\\bkarma\\b")
  )

  /** Tinned tomatoes are the catalog's `canned_tomatoes`, not the fresh ones. */
  private val tinnedTomatoes = listOf(rx("pelati"), rx("pomidory (?:ca[łl]e|krojone)"), rx("bez sk[óo]r"), rx("w puszce"))

  /** The engine asks about the same few hundred rows for every recipe, so each is decided once. */
  private val decided = ConcurrentHashMap<String, Boolean>()

  /** Whether [title] is something else than the fresh product [ingredientId] stands for. */
  fun isLookalike(ingredientId: String?, title: String): Boolean {
    if (ingredientId == null || ingredientId !in ids) return false
    return decided.getOrPut("$ingredientId|$title") { decide(ingredientId, title) }
  }

  private fun decide(ingredientId: String, title: String): Boolean {
    val patterns = if (ingredientId == "tomatoes") notFreshProduce + tinnedTomatoes else notFreshProduce
    val norm = GroceryClassifier.normalize(title)
    return patterns.any { it.containsMatchIn(title) || it.containsMatchIn(norm) }
  }
}

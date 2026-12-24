package pl.spizarnia.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import pl.spizarnia.app.domain.StepSegment
import pl.spizarnia.app.domain.StepTokens
import pl.spizarnia.app.model.OvenSetting
import pl.spizarnia.app.model.PrepAhead
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.RecipeStep
import pl.spizarnia.app.model.RecipeVocab
import pl.spizarnia.app.model.StepTimer
import pl.spizarnia.app.model.StepUse

/**
 * Reads the recipe v2 fields of a recipe JSON object (content pack, built-in catalog) leniently:
 * a v2 value that is unknown or out of range is dropped (the field falls back to its default),
 * never the recipe. When the structured steps as a whole cannot be trusted (bad token, a token for
 * an ingredient the recipe lacks, PL and UK tokens that differ, bad step ids, more than
 * [MAX_STEPS] steps) the recipe keeps only its text steps (stepsPl / stepsUk).
 *
 * The same rules, as errors and warnings for authors, are in lib/recipe-validate.js.
 */
object RecipeV2Parser {
  const val MAX_STEPS = 40
  const val TIMER_MIN_SEC = 5
  const val TIMER_MAX_SEC = 24 * 60 * 60
  const val OVEN_MIN_C = 50
  const val OVEN_MAX_C = 300
  private val KEY_RX = Regex("^[a-z0-9_]{1,60}$")
  private val STEP_ID_RX = Regex("^[a-z0-9_]{1,20}$")
  private val RECIPE_UNITS = setOf("g", "kg", "ml", "l", "pcs", "tbsp", "tsp", "pack", "slice", "clove")

  /** The v2 keys of a recipe object; [stripV2] removes them before strict decoding. */
  val RECIPE_KEYS = setOf(
    "schema", "courseId", "mealTimes", "tags", "difficulty", "activeMinutes", "prepAhead",
    "yieldMode", "yieldCount", "seasonMonths", "popularity", "steps"
  )
  val INGREDIENT_KEYS = setOf("key", "section", "optional", "scaling", "notePl", "noteUk")

  /** [o] without its v2 fields (recipe and ingredients), so a malformed one cannot fail decoding. */
  fun stripV2(o: JsonObject): JsonObject {
    val ings = o["ingredients"] as? JsonArray
    val rest = o.filterKeys { it !in RECIPE_KEYS }.toMutableMap()
    if (ings != null) {
      rest["ingredients"] = JsonArray(ings.map { el -> (el as? JsonObject)?.let { io -> JsonObject(io.filterKeys { it !in INGREDIENT_KEYS }) } ?: el })
    }
    return JsonObject(rest)
  }

  /**
   * [base] with the v2 fields of [o]. [ingredientObjects] are the JSON objects [base]'s ingredients
   * were read from, in the same order. [photoOk] says whether a step photo path may be kept.
   */
  fun apply(
    base: Recipe,
    o: JsonObject,
    ingredientObjects: List<JsonObject>,
    photoOk: (String) -> Boolean = { false }
  ): Recipe {
    val ingredients = base.ingredients.mapIndexed { i, ing ->
      ingredientObjects.getOrNull(i)?.let { ingredient(ing, it) } ?: ing
    }
    val withIngredients = base.copy(ingredients = ingredients)
    val steps = steps(o["steps"], withIngredients, photoOk)
    val schema = o.int("schema")?.takeIf { it in 1..99 } ?: 1
    return withIngredients.copy(
      schema = if (steps.isNotEmpty()) maxOf(schema, 2) else schema,
      courseId = o.str("courseId").takeIf { it in RecipeVocab.COURSES }.orEmpty(),
      mealTimes = o.strList("mealTimes").filter { it in RecipeVocab.MEAL_TIMES }.distinct(),
      tags = o.strList("tags").filter { it in RecipeVocab.TAGS }.distinct(),
      difficulty = o.int("difficulty")?.takeIf { it in 1..3 } ?: 0,
      activeMinutes = o.int("activeMinutes")?.takeIf { it in 1..600 } ?: 0,
      prepAhead = prepAhead(o["prepAhead"]),
      yieldMode = o.str("yieldMode").takeIf { it in RecipeVocab.YIELD_MODES } ?: Recipe.YIELD_PORTIONS,
      yieldCount = o.int("yieldCount")?.takeIf { it in 1..1000 } ?: 0,
      seasonMonths = (o["seasonMonths"] as? JsonArray).orEmpty()
        .mapNotNull { it.intOrNull()?.takeIf { m -> m in 1..12 } }.distinct().sorted(),
      popularity = o.int("popularity")?.takeIf { it in 0..100 } ?: 0,
      steps = steps
    )
  }

  private fun ingredient(ing: RecipeIngredient, io: JsonObject) = ing.copy(
    key = io.str("key").takeIf { KEY_RX.matches(it) }.orEmpty(),
    section = io.str("section").takeIf { it in RecipeVocab.SECTIONS }.orEmpty(),
    optional = io.bool("optional") ?: false,
    scaling = io.str("scaling").takeIf { it in RecipeVocab.SCALING } ?: RecipeIngredient.SCALING_LINEAR,
    notePl = io.str("notePl").trim().take(120),
    noteUk = io.str("noteUk").trim().take(120)
  )

  private fun prepAhead(el: JsonElement?): List<PrepAhead> =
    (el as? JsonArray).orEmpty().take(10).mapNotNull { e ->
      val p = e as? JsonObject ?: return@mapNotNull null
      val pl = p.str("textPl").trim().take(200)
      val uk = p.str("textUk").trim().take(200)
      val minutes = p.int("minutesBefore")
      if ((pl.isEmpty() && uk.isEmpty()) || minutes == null || minutes !in 1..10080) null
      else PrepAhead(pl, uk, minutes)
    }

  /** Structured steps, or empty when they cannot be trusted as a whole. */
  private fun steps(el: JsonElement?, recipe: Recipe, photoOk: (String) -> Boolean): List<RecipeStep> {
    val arr = el as? JsonArray ?: return emptyList()
    if (arr.isEmpty() || arr.size > MAX_STEPS) return emptyList()
    val keys = recipe.ingredients.map { it.effectiveKey }
    // Two ingredients answering to one key make every reference to it ambiguous.
    if (keys.any { it.isBlank() } || keys.toSet().size != keys.size) return emptyList()
    val keySet = keys.toSet()
    val seen = HashSet<String>()
    val out = ArrayList<RecipeStep>(arr.size)
    for (e in arr) {
      val s = e as? JsonObject ?: return emptyList()
      val id = s.str("id")
      if (!STEP_ID_RX.matches(id) || id in seen) return emptyList()
      val textPl = s.str("textPl").trim()
      val textUk = s.str("textUk").trim()
      if (textPl.length !in 2..600 || textUk.length !in 2..600) return emptyList()
      if (!tokensOk(textPl, keySet) || !tokensOk(textUk, keySet)) return emptyList()
      if (StepTokens.signature(textPl) != StepTokens.signature(textUk)) return emptyList()
      out += RecipeStep(
        id = id,
        action = s.str("action").takeIf { it in RecipeVocab.ACTIONS }.orEmpty(),
        textPl = textPl,
        textUk = textUk,
        uses = uses(s["uses"], keySet),
        timer = timer(s["timer"]),
        heat = s.str("heat").takeIf { it in RecipeVocab.HEAT }.orEmpty(),
        oven = oven(s["oven"]),
        // a repeated tool is meant: ["pot", "pot"] is a second pot
        tools = s.strList("tools").filter { it in RecipeVocab.TOOLS }.take(12),
        background = s.bool("background") ?: false,
        after = s.strList("after").filter { it in seen }.distinct(),
        sectionPl = s.str("sectionPl").trim().take(40),
        sectionUk = s.str("sectionUk").trim().take(40),
        cuePl = s.str("cuePl").trim().take(200),
        cueUk = s.str("cueUk").trim().take(200),
        photo = s.str("photo").takeIf { it.isNotEmpty() && photoOk(it) }.orEmpty()
      )
      seen += id
    }
    return out
  }

  private fun tokensOk(text: String, keys: Set<String>): Boolean =
    StepTokens.problems(text).isEmpty() && StepTokens.parse(text).all {
      when (it) {
        is StepSegment.Ingredient -> it.key in keys
        is StepSegment.Quantity -> it.unitCode in RECIPE_UNITS
        is StepSegment.Text -> true
      }
    }

  private fun uses(el: JsonElement?, keys: Set<String>): List<StepUse> =
    (el as? JsonArray).orEmpty().mapNotNull { e ->
      val u = e as? JsonObject ?: return@mapNotNull null
      val key = u.str("key")
      val part = if (u["part"] == null) 1.0 else u.double("part") ?: return@mapNotNull null
      if (key !in keys || part <= 0.0 || part > 1.0) null else StepUse(key, part)
    }.distinctBy { it.key }

  private fun timer(el: JsonElement?): StepTimer? {
    val t = el as? JsonObject ?: return null
    val min = t.int("minSec") ?: return null
    val max = if (t["maxSec"] == null) min else t.int("maxSec") ?: return null
    if (min !in TIMER_MIN_SEC..TIMER_MAX_SEC || max < min || max > TIMER_MAX_SEC) return null
    return StepTimer(min, max, t.str("labelPl").trim().take(40), t.str("labelUk").trim().take(40))
  }

  private fun oven(el: JsonElement?): OvenSetting? {
    val o = el as? JsonObject ?: return null
    val c = o.int("celsius") ?: return null
    if (c !in OVEN_MIN_C..OVEN_MAX_C) return null
    return OvenSetting(
      celsius = c,
      mode = o.str("mode").takeIf { it in RecipeVocab.OVEN_MODES } ?: "top_bottom",
      preheat = o.bool("preheat") ?: true
    )
  }

  private fun JsonObject.prim(k: String) = this[k] as? JsonPrimitive
  private fun JsonObject.str(k: String) = prim(k)?.takeIf { it.isString }?.contentOrNull.orEmpty()
  private fun JsonObject.bool(k: String) = prim(k)?.takeIf { !it.isString }?.booleanOrNull
  private fun JsonObject.double(k: String) = prim(k)?.takeIf { !it.isString }?.doubleOrNull
  private fun JsonObject.int(k: String) = this[k]?.intOrNull()
  private fun JsonObject.strList(k: String) =
    (this[k] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.contentOrNull }

  /** A whole number (5 or 5.0), not a string. */
  private fun JsonElement.intOrNull(): Int? {
    val p = this as? JsonPrimitive ?: return null
    if (p.isString) return null
    val d = p.doubleOrNull ?: return null
    return if (d % 1.0 == 0.0 && d >= Int.MIN_VALUE && d <= Int.MAX_VALUE) d.toInt() else null
  }
}

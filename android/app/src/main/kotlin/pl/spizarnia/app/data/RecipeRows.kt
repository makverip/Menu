package pl.spizarnia.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import pl.spizarnia.app.model.PrepAhead
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeCuisine
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.RecipeStep

/**
 * Recipe ⇄ SQLite row mapping (tables `recipes` and `recipe_ingredients`), kept free of Android
 * types so a JVM test can check that every field round-trips. Values are String, Int, Long or Double.
 *
 * Recipe v2 (DB version 9): `recipes.course_id` is a column of its own (the app filters by it); the
 * other v2 recipe fields live in `recipes.detail_json` ("" when all are defaults). Ingredient v2
 * fields are columns of `recipe_ingredients`.
 */
object RecipeRows {
  private val json = Json { ignoreUnknownKeys = true }
  private val strList = ListSerializer(String.serializer())

  /** The v2 recipe fields stored in `detail_json`; defaults are left out of the JSON. */
  @Serializable
  internal data class Detail(
    val schema: Int = 1,
    val mealTimes: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val difficulty: Int = 0,
    val activeMinutes: Int = 0,
    val prepAhead: List<PrepAhead> = emptyList(),
    val yieldMode: String = Recipe.YIELD_PORTIONS,
    val yieldCount: Int = 0,
    val seasonMonths: List<Int> = emptyList(),
    val popularity: Int = 0,
    val steps: List<RecipeStep> = emptyList()
  )

  private val EMPTY_DETAIL = Detail()

  fun encodeDetail(r: Recipe): String {
    val d = Detail(
      schema = r.schema,
      mealTimes = r.mealTimes,
      tags = r.tags,
      difficulty = r.difficulty,
      activeMinutes = r.activeMinutes,
      prepAhead = r.prepAhead,
      yieldMode = r.yieldMode,
      yieldCount = r.yieldCount,
      seasonMonths = r.seasonMonths,
      popularity = r.popularity,
      steps = r.steps
    )
    return if (d == EMPTY_DETAIL) "" else json.encodeToString(Detail.serializer(), d)
  }

  /** [r] with the fields of a `detail_json` value; an empty or unreadable value leaves the defaults. */
  fun applyDetail(r: Recipe, text: String?): Recipe {
    if (text.isNullOrBlank()) return r
    val d = runCatching { json.decodeFromString(Detail.serializer(), text) }.getOrNull() ?: return r
    return r.copy(
      schema = d.schema,
      mealTimes = d.mealTimes,
      tags = d.tags,
      difficulty = d.difficulty,
      activeMinutes = d.activeMinutes,
      prepAhead = d.prepAhead,
      yieldMode = d.yieldMode,
      yieldCount = d.yieldCount,
      seasonMonths = d.seasonMonths,
      popularity = d.popularity,
      steps = d.steps
    )
  }

  /** Columns of the `recipes` row. */
  fun recipeColumns(r: Recipe): LinkedHashMap<String, Any?> = linkedMapOf(
    "id" to r.id,
    "title_pl" to r.titlePl,
    "title_uk" to r.titleUk,
    "category_id" to r.categoryId,
    "time_minutes" to r.timeMinutes,
    "base_servings" to r.baseServings,
    "emoji" to r.emoji,
    "steps_pl_json" to json.encodeToString(strList, r.stepsPl),
    "steps_uk_json" to json.encodeToString(strList, r.stepsUk),
    "is_custom" to if (r.isCustom) 1 else 0,
    "is_favorite" to if (r.isFavorite) 1 else 0,
    "image_url" to r.imageUrl,
    "cuisine_id" to r.cuisineId,
    "shared_with_family" to if (r.sharedWithFamily) 1 else 0,
    "course_id" to r.courseId,
    "detail_json" to encodeDetail(r)
  )

  /** Columns of one `recipe_ingredients` row. */
  fun ingredientColumns(recipeId: String, ing: RecipeIngredient): LinkedHashMap<String, Any?> = linkedMapOf(
    "recipe_id" to recipeId,
    "ingredient_id" to ing.ingredientId,
    "name_pl" to ing.namePl,
    "name_uk" to ing.nameUk,
    "quantity" to ing.quantity,
    "unit_code" to ing.unitCode,
    "ing_key" to ing.key,
    "section" to ing.section,
    "optional" to if (ing.optional) 1 else 0,
    "scaling" to ing.scaling,
    "note_pl" to ing.notePl,
    "note_uk" to ing.noteUk
  )

  /** Column lists for the SELECTs that feed [recipeFromRow] / [ingredientFromRow]. */
  val RECIPE_SELECT: List<String> = listOf(
    "id", "title_pl", "title_uk", "category_id", "time_minutes", "base_servings", "emoji",
    "steps_pl_json", "steps_uk_json", "is_custom", "is_favorite", "image_url", "cuisine_id",
    "shared_with_family", "course_id", "detail_json"
  )
  val INGREDIENT_SELECT: List<String> = listOf(
    "recipe_id", "ingredient_id", "name_pl", "name_uk", "quantity", "unit_code",
    "ing_key", "section", "optional", "scaling", "note_pl", "note_uk"
  )

  fun ingredientFromRow(row: Map<String, Any?>): RecipeIngredient = RecipeIngredient(
    ingredientId = row["ingredient_id"] as String?,
    namePl = row.str("name_pl"),
    nameUk = row.str("name_uk"),
    quantity = (row["quantity"] as? Number)?.toDouble() ?: 0.0,
    unitCode = row.str("unit_code"),
    key = row.str("ing_key"),
    section = row.str("section"),
    optional = row.int("optional") != 0,
    scaling = row.str("scaling").ifBlank { RecipeIngredient.SCALING_LINEAR },
    notePl = row.str("note_pl"),
    noteUk = row.str("note_uk")
  )

  fun recipeFromRow(row: Map<String, Any?>, ingredients: List<RecipeIngredient>): Recipe {
    val stepsPl = runCatching { json.decodeFromString(strList, row.str("steps_pl_json")) }.getOrDefault(emptyList())
    val stepsUk = runCatching { json.decodeFromString(strList, row.str("steps_uk_json")) }.getOrDefault(emptyList())
    val base = Recipe(
      id = row.str("id"),
      titlePl = row.str("title_pl"),
      titleUk = row.str("title_uk"),
      categoryId = row.str("category_id"),
      timeMinutes = row.int("time_minutes"),
      baseServings = row.int("base_servings"),
      emoji = row.str("emoji"),
      ingredients = ingredients,
      stepsPl = stepsPl,
      stepsUk = stepsUk,
      isCustom = row.int("is_custom") != 0,
      isFavorite = row.int("is_favorite") != 0,
      imageUrl = row.str("image_url"),
      cuisineId = row.str("cuisine_id").ifBlank { RecipeCuisine.HOME_CLASSIC.id },
      sharedWithFamily = row.int("shared_with_family") != 0,
      courseId = row.str("course_id")
    )
    return applyDetail(base, row["detail_json"] as String?)
  }

  private fun Map<String, Any?>.str(k: String): String = (this[k] as? String).orEmpty()
  private fun Map<String, Any?>.int(k: String): Int = (this[k] as? Number)?.toInt() ?: 0
}

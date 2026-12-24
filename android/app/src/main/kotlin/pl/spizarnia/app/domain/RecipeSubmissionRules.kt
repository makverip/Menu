package pl.spizarnia.app.domain

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import pl.spizarnia.app.model.Recipe

/** What keeps a custom recipe from being offered for everyone; the server checks the same rules. */
enum class SubmissionProblem { TITLE, NO_INGREDIENTS, TOO_MANY_INGREDIENTS, NOT_IN_CATALOG, AMOUNT, NO_STEPS, STEPS, TIME, SERVINGS }

data class SubmissionCheck(
  val problems: List<SubmissionProblem>,
  /** Ingredients typed as free text: the moderator can only publish products from the catalog. */
  val unlinkedIngredients: List<String>
) {
  val canSend: Boolean get() = problems.isEmpty()
}

/**
 * Mirrors lib/recipe-validate.js (the content pack's rules), so the phone explains what to fix
 * before sending instead of the server answering "invalid recipe".
 */
object RecipeSubmissionRules {
  val UNITS = setOf("g", "kg", "ml", "l", "pcs", "tbsp", "tsp", "pack", "slice", "clove")
  private val ID_RX = Regex("^[a-z0-9_]{3,60}$")
  const val MAX_TIME_MINUTES = 600
  const val MAX_SERVINGS = 20
  const val MAX_INGREDIENTS = 40
  const val MAX_STEPS = 30

  fun check(recipe: Recipe): SubmissionCheck {
    val problems = LinkedHashSet<SubmissionProblem>()
    val titles = listOf(recipe.titlePl, recipe.titleUk).map { it.trim() }.filter { it.isNotEmpty() }
    if (titles.isEmpty() || titles.any { it.length !in 2..120 }) problems += SubmissionProblem.TITLE

    val ings = recipe.ingredients
    if (ings.isEmpty()) problems += SubmissionProblem.NO_INGREDIENTS
    if (ings.size > MAX_INGREDIENTS) problems += SubmissionProblem.TOO_MANY_INGREDIENTS
    val unlinked = ings.filter { !ID_RX.matches(it.ingredientId.orEmpty()) }.map { it.nameUk.ifBlank { it.namePl } }
    if (unlinked.isNotEmpty()) problems += SubmissionProblem.NOT_IN_CATALOG
    if (ings.any { !(it.quantity > 0.0 && it.quantity < 100_000.0) || it.unitCode !in UNITS }) problems += SubmissionProblem.AMOUNT

    val steps = stepsOf(recipe)
    if (steps.isEmpty()) problems += SubmissionProblem.NO_STEPS
    else if (steps.size > MAX_STEPS || steps.any { it.length !in 2..600 }) problems += SubmissionProblem.STEPS

    if (recipe.timeMinutes !in 1..MAX_TIME_MINUTES) problems += SubmissionProblem.TIME
    if (recipe.baseServings !in 1..MAX_SERVINGS) problems += SubmissionProblem.SERVINGS
    return SubmissionCheck(problems.toList(), unlinked)
  }

  /** The recipe in content-pack shape, without its photo, favourite mark or any local id. */
  fun payload(recipe: Recipe): JsonObject = buildJsonObject {
    put("titlePl", recipe.titlePl.trim().ifEmpty { recipe.titleUk.trim() })
    put("titleUk", recipe.titleUk.trim().ifEmpty { recipe.titlePl.trim() })
    put("categoryId", recipe.categoryId)
    put("cuisineId", recipe.cuisineId)
    put("timeMinutes", recipe.timeMinutes)
    put("baseServings", recipe.baseServings)
    if (recipe.emoji.isNotBlank()) put("emoji", recipe.emoji)
    put("ingredients", buildJsonArray {
      for (ing in recipe.ingredients) {
        add(buildJsonObject {
          put("ingredientId", ing.ingredientId.orEmpty())
          put("namePl", ing.namePl.trim())
          put("nameUk", ing.nameUk.trim())
          put("quantity", ing.quantity)
          put("unitCode", ing.unitCode)
        })
      }
    })
    put("stepsPl", buildJsonArray { recipe.stepsPl.map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(JsonPrimitive(it)) } })
    put("stepsUk", buildJsonArray { recipe.stepsUk.map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(JsonPrimitive(it)) } })
  }

  private fun stepsOf(recipe: Recipe): List<String> =
    (recipe.stepsUk.ifEmpty { recipe.stepsPl }).map { it.trim() }.filter { it.isNotEmpty() }
}

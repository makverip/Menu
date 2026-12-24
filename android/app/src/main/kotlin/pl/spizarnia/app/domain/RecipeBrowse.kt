package pl.spizarnia.app.domain

import java.time.LocalTime
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeCuisine
import pl.spizarnia.app.model.RecipeEvaluation
import pl.spizarnia.app.model.RecipeTimeFilter

/**
 * The meal a local time of day calls for. The ids are RecipeVocab.MEAL_TIMES values:
 * 04:00–10:59 breakfast, 11:00–12:59 second breakfast, 13:00–17:59 lunch (the Polish obiad),
 * 18:00–21:59 dinner (kolacja); at night there is no slot, so no hint and no boost.
 */
object MealSlot {
  const val BREAKFAST = "breakfast"
  const val SECOND_BREAKFAST = "second_breakfast"
  const val LUNCH = "lunch"
  const val DINNER = "dinner"

  fun at(time: LocalTime): String? = when (time.hour) {
    in 4..10 -> BREAKFAST
    in 11..12 -> SECOND_BREAKFAST
    in 13..17 -> LUNCH
    in 18..21 -> DINNER
    else -> null
  }
}

/**
 * Whether a recipe suits a meal time. The one rule behind both the filter and the sort boost:
 * its (effective) meal times say so, and in the morning (breakfast, second breakfast) every
 * breakfast and sandwich course counts too, because in Poland sandwiches are the default breakfast.
 */
fun fitsMealTime(recipe: Recipe, mealTime: String): Boolean {
  if (mealTime in recipe.effectiveMealTimes) return true
  return (mealTime == MealSlot.BREAKFAST || mealTime == MealSlot.SECOND_BREAKFAST) &&
    recipe.effectiveCourseId in MORNING_COURSES
}

private val MORNING_COURSES = setOf("breakfast", "sandwich")

/** What the recipe list is narrowed to. Every field is "no filter" when empty / null / ANY. */
data class RecipeQuery(
  val cuisines: Set<RecipeCuisine> = emptySet(),
  val time: RecipeTimeFilter = RecipeTimeFilter.ANY,
  val courseId: String? = null,
  val mealTime: String? = null,
  /** All of them must be in the recipe's effective tags (AND). */
  val tags: Set<String> = emptySet(),
  val search: String = ""
)

object RecipeBrowse {
  /**
   * Narrows [evaluations] by [query], keeping their order. Cuisine, time and search behave as they
   * always did; course, meal time and tags are the taxonomy filters. [tagsOf] lets a caller that
   * evaluates many recipes at once reuse the tags it already computed.
   */
  fun filterRecipeEvaluations(
    evaluations: List<RecipeEvaluation>,
    query: RecipeQuery,
    tagsOf: (Recipe) -> Set<String> = RecipeDiet::effectiveTags
  ): List<RecipeEvaluation> {
    val q = query.search.trim().lowercase()
    return evaluations.filter { ev ->
      val recipe = ev.recipe
      (query.cuisines.isEmpty() || recipe.cuisine in query.cuisines) &&
        query.time.matches(recipe.timeMinutes) &&
        (query.courseId == null || recipe.effectiveCourseId == query.courseId) &&
        (query.mealTime == null || fitsMealTime(recipe, query.mealTime)) &&
        (query.tags.isEmpty() || tagsOf(recipe).containsAll(query.tags)) &&
        (q.isEmpty() || matchesSearch(recipe, q))
    }
  }

  private fun matchesSearch(recipe: Recipe, q: String): Boolean =
    recipe.titlePl.lowercase().contains(q) ||
      recipe.titleUk.lowercase().contains(q) ||
      recipe.cuisine.titlePl.lowercase().contains(q) ||
      recipe.cuisine.titleUk.lowercase().contains(q) ||
      recipe.ingredients.any { it.namePl.lowercase().contains(q) || it.nameUk.lowercase().contains(q) }

  /** How many items at the head of [evaluations] fit [slot]; 0 without a slot. */
  fun leadingSlotMatches(evaluations: List<RecipeEvaluation>, slot: String?): Int {
    if (slot == null) return 0
    return evaluations.takeWhile { fitsMealTime(it.recipe, slot) }.size
  }
}

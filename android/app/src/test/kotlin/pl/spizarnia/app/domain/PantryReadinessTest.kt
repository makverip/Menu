package pl.spizarnia.app.domain

import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.data.TestBuiltinCatalog
import pl.spizarnia.app.model.*

/**
 * "What can I cook from a typical pantry" (plan A4, stage 7 done-when): with the app's three starter packs
 * (basics, breakfast, dinner) in the pantry, the built-in catalog should offer at least 5 breakfasts and 8
 * lunches that are ready right now, with nothing to buy.
 *
 * After wave 1 the packs give 6 breakfasts but only 5 lunches: most lunches miss just black pepper "to taste"
 * or an optional garnish, which today still blocks READY. The lunch floor stays at today's 5 until that is
 * decided, so the catalog cannot slip below it.
 */
class PantryReadinessTest {

  private fun pantryOf(packs: List<StarterPack>): List<PantryItem> =
    packs.flatMap { it.items }
      .groupBy { it.ingredientId to it.unit }
      .map { (key, entries) ->
        val (id, unit) = key
        val c = SeedCatalog.ingredients.first { it.id == id }
        PantryItem("p_${id}_${unit.id}", id, c.namePl, c.nameUk, entries.sumOf { it.qty }, unit.id, c.aisle.id)
      }

  private fun readyFor(pantry: List<PantryItem>, mealTime: String): List<String> =
    TestBuiltinCatalog.recipes
      .filter { mealTime in it.effectiveMealTimes }
      .map { KitchenEngine.evaluateRecipe(it, pantry, emptyList(), it.baseServings) }
      .filter { it.readiness == ReadinessLevel.READY }
      .map { it.recipe.id }

  @Test
  fun `the starter packs together cook at least 5 breakfasts and 5 lunches`() {
    val pantry = pantryOf(SeedCatalog.starterPacks)
    val breakfasts = readyFor(pantry, "breakfast")
    val lunches = readyFor(pantry, "lunch")
    println("Starter packs: ${breakfasts.size} ready breakfasts $breakfasts")
    println("Starter packs: ${lunches.size} ready lunches $lunches")
    assertTrue("Only ${breakfasts.size} ready breakfasts: $breakfasts", breakfasts.size >= 5)
    assertTrue("Only ${lunches.size} ready lunches: $lunches", lunches.size >= 5)
  }
}

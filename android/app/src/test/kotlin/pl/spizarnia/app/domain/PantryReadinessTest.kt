package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.data.TestBuiltinCatalog
import pl.spizarnia.app.model.*

/**
 * "What can I cook from a typical pantry" (plan A4, stage 7 done-when): with the app's three starter packs
 * (basics, breakfast, dinner) in the pantry, the built-in catalog offers at least 5 breakfasts and 8 lunches
 * that are ready right now, with nothing to buy. Optional lines and salt or pepper "to taste" never keep a
 * recipe from READY.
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
  fun `the starter packs together cook at least 5 breakfasts and 8 lunches`() {
    val pantry = pantryOf(SeedCatalog.starterPacks)
    val breakfasts = readyFor(pantry, "breakfast")
    val lunches = readyFor(pantry, "lunch")
    println("Starter packs: ${breakfasts.size} ready breakfasts $breakfasts")
    println("Starter packs: ${lunches.size} ready lunches $lunches")
    assertTrue("Only ${breakfasts.size} ready breakfasts: $breakfasts", breakfasts.size >= 5)
    assertTrue("Only ${lunches.size} ready lunches: $lunches", lunches.size >= 8)
  }

  @Test
  fun `the basics pack holds black pepper`() {
    val basics = SeedCatalog.starterPacks.first { it.id == "pack_basics" }
    assertTrue(basics.items.any { it.ingredientId == "black_pepper" })
  }

  // --- Which lines block READY ---

  private fun line(id: String, scaling: String = RecipeIngredient.SCALING_LINEAR, optional: Boolean = false) =
    SeedCatalog.ri(id, 10.0, UnitCode.GRAM).copy(scaling = scaling, optional = optional)

  private fun recipeOf(vararg lines: RecipeIngredient) = Recipe(
    id = "rec_test", titlePl = "Test", titleUk = "Тест", categoryId = "lunch", timeMinutes = 10, baseServings = 2,
    ingredients = lines.toList(), stepsPl = listOf("a", "b"), stepsUk = listOf("а", "б")
  )

  private val onlyFlour = listOf(PantryItem("p_flour", "flour", "Mąka", "Борошно", 1000.0, "g", AisleCategory.GRAINS_BAKERY.id))

  @Test
  fun `an optional line or salt and pepper to taste do not block READY`() {
    val recipe = recipeOf(
      line("flour"),
      line("sour_cream", optional = true),
      line("salt", scaling = RecipeIngredient.SCALING_TO_TASTE),
      line("black_pepper", scaling = RecipeIngredient.SCALING_TO_TASTE)
    )
    val eval = KitchenEngine.evaluateRecipe(recipe, onlyFlour, emptyList())
    assertEquals(ReadinessLevel.READY, eval.readiness)
    assertEquals(0, eval.missingCount)
    // They still show as missing, but nothing is put on the shopping list for them.
    assertEquals(3, eval.details.count { it.status == IngredientStatus.MISSING })
    assertTrue(eval.details.none { it.blocksReady })
  }

  @Test
  fun `salt measured into a dough and other to-taste spices still block READY`() {
    val salted = KitchenEngine.evaluateRecipe(recipeOf(line("flour"), line("salt")), onlyFlour, emptyList())
    assertEquals(1, salted.missingCount)
    assertFalse(salted.readiness == ReadinessLevel.READY)

    val paprika = recipeOf(line("flour"), line("paprika_sweet", scaling = RecipeIngredient.SCALING_TO_TASTE))
    assertEquals(1, KitchenEngine.evaluateRecipe(paprika, onlyFlour, emptyList()).missingCount)
  }
}

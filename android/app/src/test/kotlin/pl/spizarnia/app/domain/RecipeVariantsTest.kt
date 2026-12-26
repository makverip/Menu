package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.EverydayHomeRecipes
import pl.spizarnia.app.data.TestBuiltinCatalog
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.ReadinessLevel
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeEvaluation

class RecipeVariantsTest {

  private val recipes: List<Recipe> = TestBuiltinCatalog.recipes + EverydayHomeRecipes.all
  private val byId = recipes.associateBy { it.id }

  private fun evaluate(pantry: List<PantryItem> = emptyList()): List<RecipeEvaluation> =
    recipes.map { KitchenEngine.evaluateRecipe(it, pantry, emptyList(), it.baseServings) }

  private fun evaluation(id: String, readiness: ReadinessLevel): RecipeEvaluation =
    KitchenEngine.evaluateRecipe(byId.getValue(id), emptyList<PantryItem>(), emptyList(), 2).copy(readiness = readiness)

  private fun ids(list: List<RecipeEvaluation>) = list.map { it.recipe.id }

  @Test
  fun `every way to cook a dish is a recipe the app has, and stands in one group only`() {
    val all = RecipeVariants.groupIds.flatten()
    assertEquals(emptyList<String>(), all.filter { it !in byId })
    assertEquals(all.size, all.toSet().size)
    for (group in RecipeVariants.groupIds) assertTrue("$group", group.size > 1)
  }

  @Test
  fun `the page offers the ways with labels that tell them apart in both languages`() {
    for (group in RecipeVariants.groupIds) {
      val offered = RecipeVariants.of(group.first(), recipes)
      for (lang in AppLanguage.entries) {
        val labels = offered.map { it.label(lang) }
        assertTrue("$group in $lang: $labels", labels.all { it.isNotBlank() } && labels.toSet().size == labels.size)
      }
      // The same choice whichever of them is open.
      for (id in group) assertEquals(offered, RecipeVariants.of(id, recipes))
    }
    assertEquals(
      listOf("rec_syrnyky", "rec_eh_twarog_syrnyky", "rec_uk_syrniki_z_piekarnika"),
      RecipeVariants.of("rec_eh_twarog_syrnyky", recipes).map { it.recipe.id }
    )
  }

  @Test
  fun `there is no choice for a dish that stands alone, a word-for-word copy, or when the others are gone`() {
    assertTrue(RecipeVariants.of("rec_borscht", recipes).isEmpty())
    assertTrue(RecipeVariants.of("rec_french_toast", recipes).isEmpty())
    assertTrue(RecipeVariants.of("rec_eh_french_toast_milk", recipes).isEmpty())
    assertTrue(RecipeVariants.of("rec_nalesniki", recipes.filter { it.id != "rec_eh_thin_pancakes" }).isEmpty())
  }

  @Test
  fun `every recipe has a photo, and only word-for-word copies share one`() {
    assertEquals(emptyList<String>(), recipes.filter { it.imageUrl.isBlank() }.map { it.id })
    val sharing = recipes.groupBy { it.imageUrl }.values.filter { it.size > 1 }.map { same -> same.map { it.id } }
    assertEquals(listOf(listOf("rec_french_toast", "rec_eh_french_toast_milk")), sharing)
  }

  @Test
  fun `a list shows every dish once and drops no other dish`() {
    val shown = ids(RecipeVariants.onePerDish(evaluate()))
    assertEquals(shown.size, shown.toSet().size)
    val grouped = RecipeVariants.groupIds.flatten().toSet()
    assertEquals(recipes.map { it.id }.filter { it !in grouped }, shown.filter { it !in grouped })
    for (group in RecipeVariants.groupIds) assertEquals("$group", 1, group.count { it in shown })
    assertEquals(recipes.size - RecipeVariants.groupIds.sumOf { it.size - 1 }, shown.size)
  }

  @Test
  fun `the way that can be cooked now stands for the dish, at its own place in the list`() {
    val list = listOf(
      evaluation("rec_nalesniki", ReadinessLevel.MISSING),
      evaluation("rec_borscht", ReadinessLevel.ALMOST),
      evaluation("rec_eh_thin_pancakes", ReadinessLevel.READY)
    )
    assertEquals(listOf("rec_borscht", "rec_eh_thin_pancakes"), ids(RecipeVariants.onePerDish(list)))
    // Equally close: the one the list puts first.
    val equal = listOf(
      evaluation("rec_eh_thin_pancakes", ReadinessLevel.ALMOST),
      evaluation("rec_nalesniki", ReadinessLevel.ALMOST)
    )
    assertEquals(listOf("rec_eh_thin_pancakes"), ids(RecipeVariants.onePerDish(equal)))
    val alone = listOf(evaluation("rec_borscht", ReadinessLevel.READY))
    assertSame(alone, RecipeVariants.onePerDish(alone))
  }

  @Test
  fun `the ready dishes counted are the dishes shown as ready`() {
    val pantry = listOf("eggs" to 10.0, "milk" to 2000.0, "flour" to 1000.0, "sugar" to 500.0, "butter" to 200.0, "oil" to 500.0, "bread" to 500.0)
      .map { (id, qty) ->
        PantryItem("p_$id", id, id, id, qty, if (id == "eggs") "pcs" else if (id == "milk" || id == "oil") "ml" else "g", AisleCategory.DAIRY_EGGS.id)
      }
    val evaluations = evaluate(pantry)
    val readyRecipes = evaluations.filter { it.readiness == ReadinessLevel.READY }
    val readyDishes = RecipeVariants.onePerDish(evaluations).filter { it.readiness == ReadinessLevel.READY }
    assertTrue("pancakes can be cooked both ways", ids(readyRecipes).containsAll(listOf("rec_nalesniki", "rec_eh_thin_pancakes")))
    // No dish that can be cooked now is hidden behind a way that cannot.
    assertEquals(readyRecipes.map { RecipeVariants.dishIdOf(it.recipe.id) }.toSet(), readyDishes.map { RecipeVariants.dishIdOf(it.recipe.id) }.toSet())
    assertTrue(readyDishes.size < readyRecipes.size)
  }

  @Test
  fun `an offer counts a dish once, however many ways there are to cook it`() {
    val pancakes = listOf(byId.getValue("rec_nalesniki"), byId.getValue("rec_eh_thin_pancakes"))
    assertEquals(1, KitchenEngine.countRecipesUsingIngredient("milk", pancakes))
    assertEquals(1, KitchenEngine.recipeCountsByIngredient(pancakes)["milk"])
    // Only one of the two is made with butter: the dish still counts for it.
    assertEquals(1, KitchenEngine.recipeCountsByIngredient(pancakes)["butter"])
    assertNotEquals(pancakes.size, KitchenEngine.countRecipesUsingAny(setOf("milk", "butter"), pancakes))
    // The number on an offer is the number of dishes its sheet lists.
    val listed = RecipeVariants.onePerDish(evaluate().filter { ev -> ev.recipe.ingredients.any { it.ingredientId == "eggs" } })
    assertEquals(listed.size, KitchenEngine.countRecipesUsingIngredient("eggs", recipes))
  }
}

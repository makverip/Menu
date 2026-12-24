package pl.spizarnia.app.domain

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeIngredient

class RecipeSubmissionRulesTest {

  private val eggs = RecipeIngredient("eggs", "Jajka", "Яйця", 3.0, "pcs")

  private fun recipe(
    ingredients: List<RecipeIngredient> = listOf(eggs),
    steps: List<String> = listOf("Збити яйця", "Смажити"),
    minutes: Int = 15,
    servings: Int = 2,
    title: String = "Омлет"
  ) = Recipe(
    id = "custom-1",
    titlePl = title,
    titleUk = title,
    categoryId = "breakfast",
    timeMinutes = minutes,
    baseServings = servings,
    ingredients = ingredients,
    stepsPl = steps,
    stepsUk = steps,
    isCustom = true,
    isFavorite = true,
    imageUrl = "file:///data/photo.jpg"
  )

  @Test
  fun `a recipe built from catalog products with steps can be sent`() {
    val check = RecipeSubmissionRules.check(recipe())
    assertTrue(check.problems.toString(), check.canSend)
  }

  @Test
  fun `free-text ingredients are named so the user can pick them from the catalog`() {
    val check = RecipeSubmissionRules.check(recipe(listOf(eggs, RecipeIngredient(null, "Sos babci", "Соус бабусі", 1.0, "tbsp"))))
    assertEquals(listOf(SubmissionProblem.NOT_IN_CATALOG), check.problems)
    assertEquals(listOf("Соус бабусі"), check.unlinkedIngredients)
  }

  @Test
  fun `the pack's limits are explained before sending`() {
    assertEquals(listOf(SubmissionProblem.NO_STEPS), RecipeSubmissionRules.check(recipe(steps = listOf("  "))).problems)
    assertEquals(listOf(SubmissionProblem.STEPS), RecipeSubmissionRules.check(recipe(steps = listOf("x"))).problems)
    assertEquals(listOf(SubmissionProblem.TIME), RecipeSubmissionRules.check(recipe(minutes = 900)).problems)
    assertEquals(listOf(SubmissionProblem.SERVINGS), RecipeSubmissionRules.check(recipe(servings = 30)).problems)
    assertEquals(listOf(SubmissionProblem.TITLE), RecipeSubmissionRules.check(recipe(title = "О")).problems)
    assertEquals(listOf(SubmissionProblem.NO_INGREDIENTS), RecipeSubmissionRules.check(recipe(ingredients = emptyList())).problems)
    val tooMany = List(41) { eggs }
    assertEquals(listOf(SubmissionProblem.TOO_MANY_INGREDIENTS), RecipeSubmissionRules.check(recipe(ingredients = tooMany)).problems)
    assertFalse(RecipeSubmissionRules.check(recipe(listOf(eggs.copy(unitCode = "szt")))).canSend)
  }

  @Test
  fun `what is sent has no photo, id or favourite mark`() {
    val payload = RecipeSubmissionRules.payload(recipe())
    assertEquals(
      setOf("titlePl", "titleUk", "categoryId", "cuisineId", "timeMinutes", "baseServings", "ingredients", "stepsPl", "stepsUk"),
      payload.keys
    )
    val ing = payload["ingredients"]!!.jsonArray.single().jsonObject
    assertEquals("eggs", ing["ingredientId"]!!.jsonPrimitive.content)
    assertEquals("pcs", ing["unitCode"]!!.jsonPrimitive.content)
    assertEquals(listOf("Збити яйця", "Смажити"), payload["stepsUk"]!!.jsonArray.map { it.jsonPrimitive.content })
  }
}

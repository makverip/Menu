package pl.spizarnia.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.domain.StepRenderer
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.StepUse

class RecipeMentionTest {

  @Test
  fun `the parser keeps a mention, a use with part 0`() {
    val base = Recipe(
      id = "m1", titlePl = "Kuskus", titleUk = "Кускус", categoryId = "lunch", timeMinutes = 10, baseServings = 4,
      ingredients = listOf(RecipeIngredient("couscous", "Kuskus", "Кускус", 200.0, "g")),
      stepsPl = listOf("x"), stepsUk = listOf("x")
    )
    val json = Json.parseToJsonElement(
      """{"ingredients":[{}],"steps":[
        {"id":"s1","textPl":"Wsyp {i:couscous}.","textUk":"Всипте {i:couscous}.","uses":[{"key":"couscous"}]},
        {"id":"s2","textPl":"Rozluźnij {i:couscous}.","textUk":"Розпушіть {i:couscous}.","uses":[{"key":"couscous","part":0}]}
      ]}"""
    ).jsonObject
    val parsed = RecipeV2Parser.apply(base, json, json["ingredients"]!!.jsonArray.map { it.jsonObject })
    assertEquals(listOf(StepUse("couscous", 0.0)), parsed.steps[1].uses)
  }

  @Test
  fun `no built-in step shows a zero amount, and a mention shows none`() {
    var mentions = 0
    for (recipe in TestBuiltinCatalog.recipes.filter { it.hasStructuredSteps }) {
      val views = StepRenderer.render(recipe, recipe.baseServings, AppLanguage.PL)
      for ((step, view) in recipe.steps.zip(views)) {
        for (card in view.ingredients) {
          assertTrue("${recipe.id} ${step.id} ${card.key}: ${card.amountText}", !card.amountText.startsWith("0 "))
          if (step.uses.any { it.key == card.key && it.part == 0.0 }) {
            mentions++
            assertEquals("${recipe.id} ${step.id} ${card.key}", "", card.amountText)
          }
        }
      }
    }
    assertTrue("expected mentions in the catalog, found $mentions", mentions > 0)
  }
}

package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.OvenSetting
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.RecipeStep
import pl.spizarnia.app.model.StepTimer
import pl.spizarnia.app.model.StepUse

class StepRendererTest {

  private val onion = RecipeIngredient("onion", "Cebula", "Цибуля", 2.0, "pcs")
  private val oil = RecipeIngredient("oil", "Olej", "Олія", 2.0, "tbsp")
  private val butter = RecipeIngredient("butter", "Masło", "Масло", 100.0, "g")

  private val structured = Recipe(
    id = "r1", titlePl = "Test", titleUk = "Тест", categoryId = "lunch", timeMinutes = 30, baseServings = 4,
    ingredients = listOf(onion, oil, butter),
    stepsPl = listOf("x"), stepsUk = listOf("x"),
    schema = 2,
    steps = listOf(
      RecipeStep(
        id = "s1", action = "fry", heat = "medium",
        textPl = "Podsmaż {i:onion|cebulę} na {i:oil} i dodaj {i:butter|masło}, wlej {q:1800 ml} wody.",
        textUk = "Підсмажте {i:onion|цибулю} на {i:oil} і додайте {i:butter|масло}, влийте {q:1800 ml} води.",
        uses = listOf(StepUse("onion"), StepUse("oil"), StepUse("butter", 0.5)),
        timer = StepTimer(300, 300, "Cebula", "Цибуля"),
        cuePl = "aż się zeszkli"
      ),
      RecipeStep(
        id = "s2", action = "simmer", background = true, textPl = "Gotuj.", textUk = "Варіть.",
        timer = StepTimer(1200)
      ),
      RecipeStep(id = "s3", action = "chop", after = listOf("s1"), textPl = "Pokrój resztę.", textUk = "Наріжте решту."),
      RecipeStep(
        id = "s4", action = "bake", oven = OvenSetting(180, "fan"), textPl = "Piecz.", textUk = "Запікайте.",
        uses = listOf(StepUse("butter", 0.5))
      )
    )
  )

  @Test
  fun `tokens render as scaled chips and quantities`() {
    val views = StepRenderer.render(structured, servings = 6, lang = AppLanguage.PL)
    val s1 = views[0]
    val chips = s1.segments.filterIsInstance<RenderedSegment.IngredientChip>()
    assertEquals(listOf("cebulę", "olej", "masło"), chips.map { it.label })
    assertEquals("3 szt.", chips[0].amountText) // 2 × 6/4
    assertEquals("3 łyżki", chips[1].amountText)
    assertEquals("75 g", chips[2].amountText) // 100 × 0.5 × 1.5
    val q = s1.segments.filterIsInstance<RenderedSegment.Quantity>().single()
    assertEquals("2,7 l", q.text) // 1800 × 1.5
    assertEquals("aż się zeszkli", s1.cue)
    assertEquals(3, s1.ingredients.size)
  }

  @Test
  fun `a mention names a product without an amount, on the chip and on the card`() {
    val recipe = structured.copy(
      steps = listOf(
        RecipeStep(id = "s1", textPl = "Roztop {i:butter|masło}.", textUk = "Розтопіть {i:butter|масло}.", uses = listOf(StepUse("butter"))),
        RecipeStep(id = "s2", textPl = "Zdejmij {i:butter|masło}.", textUk = "Зніміть {i:butter|масло}.", uses = listOf(StepUse("butter", 0.0)))
      )
    )
    val views = StepRenderer.render(recipe, servings = 6, lang = AppLanguage.PL)
    assertEquals("Roztop masło (150 g).", views[0].plainText)
    assertEquals("Zdejmij masło.", views[1].plainText)
    assertEquals("", views[1].segments.filterIsInstance<RenderedSegment.IngredientChip>().single().amountText)
    assertEquals("", views[1].ingredients.single().amountText)
  }

  @Test
  fun `servings change rescales chips but not timers`() {
    val four = StepRenderer.render(structured, 4, AppLanguage.PL)[0]
    val eight = StepRenderer.render(structured, 8, AppLanguage.PL)[0]
    assertEquals("2 szt.", four.ingredients[0].amountText)
    assertEquals("4 szt.", eight.ingredients[0].amountText)
    assertEquals(four.timers, eight.timers)
    assertEquals(300, eight.timers.single().minSec)
  }

  @Test
  fun `ukrainian text renders with its own forms`() {
    val s1 = StepRenderer.render(structured, 4, AppLanguage.UK)[0]
    assertTrue(s1.plainText.startsWith("Підсмажте цибулю (2 шт)"))
  }

  @Test
  fun `oven hint counts the work and the waiting before the first oven step`() {
    val views = StepRenderer.render(structured, 4, AppLanguage.PL)
    val hint = CookingFlow.ovenHint(views)!!
    assertEquals(3, hint.stepIndex)
    assertEquals(180, hint.oven.celsius)
    // s1 timer 5 min + s2 simmering 20 min; s3 is done meanwhile.
    assertEquals(25, hint.minutesUntil)
  }

  @Test
  fun `parallel hint while a background step runs`() {
    val views = StepRenderer.render(structured, 4, AppLanguage.PL)
    assertEquals(2, CookingFlow.parallelStep(views, 1))
    assertNull(CookingFlow.parallelStep(views, 0))
  }

  @Test
  fun `a second pot is counted only when one step needs both`() {
    fun step(id: String, vararg tools: String) =
      RecipeStep(id = id, textPl = "Gotuj.", textUk = "Варіть.", tools = tools.toList())
    fun tools(vararg steps: RecipeStep) =
      CookingFlow.tools(StepRenderer.render(structured.copy(steps = steps.toList()), 4, AppLanguage.UK))
    assertEquals(listOf(ToolNeed("pot", 1)), tools(step("s1", "pot"), step("s2", "pot")))
    assertEquals(
      listOf(ToolNeed("pot", 2), ToolNeed("sieve", 1), ToolNeed("saucepan", 1)),
      tools(step("s1", "pot"), step("s2", "pot", "sieve", "pot"), step("s3", "saucepan"))
    )
  }

  @Test
  fun `text-only steps get timers and chips without rewriting the text`() {
    val legacy = structured.copy(
      steps = emptyList(),
      stepsPl = listOf("Pokrój cebulę i smaż na oleju na średnim ogniu 8–10 min."),
      stepsUk = listOf("Наріжте цибулю й смажте на олії на середньому вогні 8–10 хвилин.")
    )
    val pl = StepRenderer.render(legacy, 8, AppLanguage.PL).single()
    assertTrue(pl.fromText)
    assertEquals("Pokrój cebulę i smaż na oleju na średnim ogniu 8–10 min.", pl.plainText)
    assertEquals(listOf(StepTimer(480, 600)), pl.timers)
    assertEquals("medium", pl.heat)
    assertEquals(listOf("onion", "oil"), pl.ingredients.map { it.key })
    assertEquals("4 szt.", pl.ingredients[0].amountText) // chips scale, text does not
    assertEquals("chop", pl.action)

    val uk = StepRenderer.render(legacy, 4, AppLanguage.UK).single()
    assertEquals(listOf(StepTimer(480, 600)), uk.timers)
    assertEquals("medium", uk.heat)
    assertEquals(listOf("onion", "oil"), uk.ingredients.map { it.key })
  }

  @Test
  fun `water of an everyday dish grows with the servings`() {
    val dish = pl.spizarnia.app.data.EverydayHomeRecipes.all.single { it.id == "rec_eh_buckwheat_minced" }
    val text = StepRenderer.render(dish, 8, AppLanguage.PL).joinToString(" ") { it.plainText }
    assertTrue(text, "1 l wrzątku" in text)
  }
}

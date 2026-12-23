package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeIngredient

class StepTextAnalyzerTest {

  private fun durations(text: String) = StepTextAnalyzer.findDurations(text).map { it.minSec to it.maxSec }

  @Test
  fun `polish durations, ranges and hours`() {
    assertEquals(listOf(900 to 900), durations("Gotuj 15 minut pod przykryciem."))
    assertEquals(listOf(480 to 600), durations("Smaż 8-10 min."))
    assertEquals(listOf(480 to 600), durations("Smaż 8–10 minut, aż się zrumieni."))
    assertEquals(listOf(7200 to 7200), durations("Piecz 2 godziny."))
    assertEquals(listOf(5400 to 5400), durations("Duś 1,5 godziny."))
    assertEquals(listOf(300 to 600), durations("Odstaw na 5 do 10 minut."))
    assertEquals(listOf(30 to 30), durations("Blenduj 30 sekund."))
    assertEquals(listOf(1800 to 1800), durations("Gotuj pół godziny."))
  }

  @Test
  fun `ukrainian durations, ranges and hours`() {
    assertEquals(listOf(600 to 600), durations("Варіть 10 хвилин."))
    assertEquals(listOf(3600 to 3600), durations("Тушкуйте 1 годину."))
    assertEquals(listOf(480 to 600), durations("Смажте 8–10 хв."))
    assertEquals(listOf(7200 to 10800), durations("Запікайте 2-3 години."))
    assertEquals(listOf(1800 to 1800), durations("Залиште на півгодини."))
  }

  @Test
  fun `several durations in one step, numbers that are not times are ignored`() {
    assertEquals(
      listOf(300 to 300, 1200 to 1200),
      durations("Dodaj 2 łyżki oleju i 200 g mąki, smaż 5 min, potem gotuj 20 minut.")
    )
    assertTrue(durations("Pokrój 3 marchewki w kostkę 1 cm.").isEmpty())
  }

  private val recipe = Recipe(
    id = "r", titlePl = "T", titleUk = "T", categoryId = "lunch", timeMinutes = 10, baseServings = 2,
    ingredients = listOf(
      RecipeIngredient("chicken_fillet", "Pierś z kurczaka", "Куряче філе", 400.0, "g"),
      RecipeIngredient("potatoes", "Ziemniaki", "Картопля", 500.0, "g"),
      RecipeIngredient("carrot", "Marchew", "Морква", 1.0, "pcs"),
      RecipeIngredient(null, "Pieprz", "Перець", 1.0, "g")
    ),
    stepsPl = emptyList(), stepsUk = emptyList()
  )

  @Test
  fun `oven temperature and heat words`() {
    val pl = StepTextAnalyzer.analyze("Piecz w 180°C z termoobiegiem przez 40 minut.", recipe, AppLanguage.PL)
    assertEquals(180, pl.celsius)
    assertEquals("fan", pl.ovenMode)
    assertEquals("bake", pl.action)
    val pl2 = StepTextAnalyzer.analyze("Nagrzej piekarnik do 200 stopni.", recipe, AppLanguage.PL)
    assertEquals(200, pl2.celsius)
    val uk = StepTextAnalyzer.analyze("Запікайте при 190 °С. Потім на малому вогні.", recipe, AppLanguage.UK)
    assertEquals(190, uk.celsius)
    assertEquals("low", uk.heat)
    assertEquals("high", StepTextAnalyzer.analyze("Smaż na dużym ogniu.", recipe, AppLanguage.PL).heat)
    assertEquals("high", StepTextAnalyzer.analyze("Смажте на сильному вогні.", recipe, AppLanguage.UK).heat)
    assertNull(StepTextAnalyzer.analyze("Dodaj 2 jajka.", recipe, AppLanguage.PL).celsius)
  }

  @Test
  fun `mentions of the recipe's ingredients by inflected names`() {
    val pl = StepTextAnalyzer.analyze(
      "Ugotuj ziemniaki, dodaj marchewkę i kurczaka, dopraw pieprzem.", recipe, AppLanguage.PL
    )
    assertEquals(listOf("potatoes", "carrot", "chicken_fillet", "#3"), pl.ingredientKeys)
    val uk = StepTextAnalyzer.analyze("Додайте моркву і картоплю.", recipe, AppLanguage.UK)
    assertEquals(listOf("carrot", "potatoes"), uk.ingredientKeys)
  }
}

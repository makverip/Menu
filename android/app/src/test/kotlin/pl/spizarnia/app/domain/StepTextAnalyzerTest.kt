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

  @Test
  fun `salt and pepper are found in all their forms and pepper not in turning over`() {
    fun ing(id: String, pl: String, uk: String) = RecipeIngredient(id, pl, uk, 5.0, "g")
    val dish = recipe.copy(ingredients = listOf(ing("salt", "Sól", "Сіль"), ing("black_pepper", "Pieprz czarny", "Перець чорний")))
    fun found(text: String, lang: AppLanguage) = StepTextAnalyzer.mentionedIngredients(text, dish, lang)
    val both = listOf("salt", "black_pepper")
    assertEquals(both, found("Dopraw mięso solą i pieprzem.", AppLanguage.PL))
    assertEquals(both, found("Dodaj sól i czarny pieprz.", AppLanguage.PL))
    assertEquals(listOf("salt"), found("Dodaj szczyptę soli.", AppLanguage.PL))
    assertEquals(both, found("Приправте сіллю та чорним перцем.", AppLanguage.UK))
    assertEquals(both, found("Додайте сіль і перець.", AppLanguage.UK))
    assertEquals(listOf("salt"), found("Додайте дрібку солі.", AppLanguage.UK))
    assertEquals(emptyList<String>(), found("Переверніть, перемішайте й перекладіть на тарілку.", AppLanguage.UK))
  }

  @Test
  fun `fractions and hours with minutes are one wait`() {
    assertEquals(listOf(1800 to 1800), durations("Gotuj 1/2 godziny."))
    assertEquals(listOf(5400 to 5400), durations("Варіть 1½ години."))
    assertEquals(listOf(5400 to 5400), durations("Gotuj 1 1/2 godziny."))
    assertEquals(listOf(5400 to 5400), durations("Piecz 1 godzinę 30 minut."))
    assertEquals(listOf(4800 to 4800), durations("Печіть 1 годину і 20 хвилин."))
    assertEquals(listOf(4500 to 4500), durations("Piecz 1 h 15 min"))
    assertEquals(listOf(3600 to 3600), durations("Piecz godzinę."))
    // Two waits stay two.
    assertEquals(listOf(3600 to 3600, 600 to 600), durations("Piecz 1 godzinę, potem jeszcze 10 minut."))
  }

  @Test
  fun `how often and how long before the end are not waits`() {
    assertEquals(listOf(1200 to 1200), durations("Gotuj 20 minut, mieszając co 5 minut."))
    assertEquals(emptyList<Pair<Int, Int>>(), durations("Помішуйте кожні 5 хвилин."))
    assertEquals(emptyList<Pair<Int, Int>>(), durations("Dodaj śmietanę 10 minut przed końcem."))
    assertEquals(emptyList<Pair<Int, Int>>(), durations("Додайте зелень за 5 хвилин до кінця."))
  }

  @Test
  fun `only the oven's temperature switches the oven on`() {
    fun celsius(text: String, lang: AppLanguage = AppLanguage.PL) = StepTextAnalyzer.analyze(text, recipe, lang).celsius
    assertNull(celsius("Podgrzej mleko do 60°C."))
    assertNull(celsius("Розігрійте олію до 170°C.", AppLanguage.UK))
    assertNull(celsius("Piecz, aż w środku będzie 75°C."))
    assertEquals(180, celsius("Natrzyj olejem, piecz w 180°C."))
    assertEquals(200, celsius("Włącz piekarnik. Rozgrzej do 200°C."))
    assertEquals(180, celsius("Поставте в духовку при 180°C.", AppLanguage.UK))
  }

  @Test
  fun `the temperature inside the meat is not that of the oven`() {
    fun celsius(text: String, lang: AppLanguage = AppLanguage.PL) = StepTextAnalyzer.analyze(text, recipe, lang).celsius
    assertNull(celsius("Piecz do 75°C w środku."))
    assertNull(celsius("Запікайте до 75°C всередині.", AppLanguage.UK))
    assertEquals(180, celsius("Piecz w 180°C w środku piekarnika."))
    assertEquals(180, celsius("Piecz w 180°C do 75°C w środku."))
  }
}

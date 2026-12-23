package pl.spizarnia.app.data

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.OvenSetting
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeStep
import pl.spizarnia.app.model.StepTimer
import pl.spizarnia.app.model.StepUse

/**
 * The shared fixture test/fixtures/pack-v2.json, also checked by npm test (tests/recipe-v2.test.js):
 * "pack" is what tools/content/pack-lib.mjs builds from "source"; "cases" say what the parsers must
 * do with broken v2 data (drop the value, never the recipe).
 */
class RecipeV2FixtureTest {

  private val fixture = Json.parseToJsonElement(TestRepo.text("test/fixtures/pack-v2.json")).jsonObject
  private val packJson = fixture["pack"]!!.jsonObject
  private val packText = packJson.toString()
  private val withDefaults = Json { encodeDefaults = true }

  private fun parsed() = requireNotNull(ContentPackParser.parse(packText)) { "v2 pack must parse" }
  private fun recipe(id: String) = parsed().recipes.single { it.recipe.id == id }.recipe

  /** The recipe as an app without v2 support would hold it. */
  private fun Recipe.v1Only(): Recipe {
    val d = Recipe(id, titlePl, titleUk, categoryId, timeMinutes, baseServings, emoji, emptyList(), stepsPl, stepsUk)
    return copy(
      ingredients = ingredients.map { it.copy(key = "", section = "", optional = false, scaling = "linear", notePl = "", noteUk = "") },
      schema = d.schema, courseId = d.courseId, mealTimes = d.mealTimes, tags = d.tags, difficulty = d.difficulty,
      activeMinutes = d.activeMinutes, prepAhead = d.prepAhead, yieldMode = d.yieldMode, yieldCount = d.yieldCount,
      seasonMonths = d.seasonMonths, popularity = d.popularity, steps = d.steps
    )
  }

  @Test
  fun `new app parses the v2 pack with every v2 field`() {
    val rosol = recipe("fx_rosol")
    assertEquals(2, rosol.schema)
    assertEquals("soup", rosol.courseId)
    assertEquals("soup", rosol.categoryId)
    assertEquals(listOf("lunch"), rosol.mealTimes)
    assertEquals(listOf("one_pot", "make_ahead", "kids"), rosol.tags)
    assertEquals(1, rosol.difficulty)
    assertEquals(20, rosol.activeMinutes)
    assertEquals(97, rosol.popularity)
    assertEquals(listOf(1, 11, 12), rosol.seasonMonths)
    assertEquals(720, rosol.prepAhead.single().minutesBefore)
    assertTrue(rosol.hasStructuredSteps)
    assertEquals(listOf("s1", "s2", "s3", "s4", "s5"), rosol.steps.map { it.id })

    val butterServe = rosol.ingredientByKey("butter_serve")!!
    assertEquals("butter", butterServe.ingredientId)
    assertEquals("fixed", butterServe.scaling)
    assertEquals("serve", butterServe.section)
    assertEquals("carrot", rosol.ingredients[1].effectiveKey)
    assertEquals("opalona", rosol.ingredientByKey("onion")!!.notePl)
    assertEquals("to_taste", rosol.ingredientByKey("salt")!!.scaling)
    assertTrue(rosol.ingredientByKey("parsley")!!.optional)

    val simmer = rosol.steps[2]
    assertEquals(
      RecipeStep(
        id = "s3", action = "simmer", textPl = "Dodaj warzywa i gotuj na małym ogniu.",
        textUk = "Додайте овочі й варіть на малому вогні.",
        timer = StepTimer(5400, 7200, "Rosół", "Бульйон"), heat = "low", background = true,
        after = listOf("s1", "s2"), cuePl = "wywar ma ledwo mrugać", cueUk = "бульйон має ледь кипіти"
      ),
      simmer
    )
    assertEquals(listOf(StepUse("butter_serve"), StepUse("parsley")), rosol.steps[4].uses)
    assertEquals("Podanie", rosol.steps[4].sectionPl)

    val buns = recipe("fx_drozdzowki")
    assertEquals("baking", buns.courseId)
    assertEquals("snack", buns.categoryId)
    assertEquals("pieces", buns.yieldMode)
    assertEquals(12, buns.yieldCount)
    assertEquals(OvenSetting(180, "fan", true), buns.steps[2].oven)
    assertEquals(StepTimer(900, 1200), buns.steps[2].timer)
    assertEquals(StepTimer(3600), buns.steps[1].timer)
    assertEquals(listOf(StepUse("sugar", 0.5)), buns.steps[2].uses)

    val mizeria = recipe("fx_mizeria")
    assertEquals("salad", mizeria.courseId)
    assertEquals("snack", mizeria.categoryId)
    assertFalse(mizeria.hasStructuredSteps)
    assertEquals(1, mizeria.schema)
  }

  @Test
  fun `parsed steps equal the steps the pack carries`() {
    for (pr in parsed().recipes) {
      val expected = packJson["recipes"]!!.jsonArray.single { it.jsonObject["id"]!!.jsonPrimitive.content == pr.recipe.id }
        .jsonObject["steps"] ?: JsonArray(emptyList())
      val actual = Json.encodeToJsonElement(ListSerializer(RecipeStep.serializer()), pr.recipe.steps)
      assertTrue("${pr.recipe.id}: $actual != $expected", sameJson(expected, actual))
    }
  }

  @Test
  fun `old app parser reads the same v2 pack as the same recipes with text steps`() {
    val old = requireNotNull(ContentPackParserV1Snapshot.parse(packText)) { "old apps must still accept the pack" }
    val new = parsed()
    assertEquals(3, old.recipes.size)
    assertEquals(new.recipes.map { it.recipe.id }, old.recipes.map { it.recipe.id })
    for ((o, n) in old.recipes.zip(new.recipes)) {
      assertEquals(n.recipe.v1Only(), o.recipe)
      assertEquals(n.photo, o.photo)
      assertTrue(o.recipe.stepsPl.isNotEmpty() && o.recipe.stepsPl.size == o.recipe.stepsUk.size)
      for (s in o.recipe.stepsPl + o.recipe.stepsUk) assertFalse("token left in old text: $s", s.contains('{'))
    }
    val oldRosol = old.recipes.first().recipe
    assertEquals("Obierz marchew (3 szt.) i opal cebulę (1 szt.) na maśle (20 g).", oldRosol.stepsPl[0])
    assertEquals("Dodaj warzywa i gotuj na małym ogniu (90–120 min). Wywar ma ledwo mrugać.", oldRosol.stepsPl[2])
  }

  @Test
  fun `broken v2 data drops the value, never the recipe, in the pack and the built-in catalog`() {
    for (case in fixture["cases"]!!.jsonArray.map { it.jsonObject }) {
      val name = case["name"]!!.jsonPrimitive.content
      val recipeJson = case["recipe"]!!.jsonObject
      val pack = ContentPackParser.parse("""{"format":1,"version":1,"photos":{},"recipes":[$recipeJson]}""")
      val fromPack = pack?.recipes?.singleOrNull()?.recipe
      assertNotNull("$name: recipe dropped from the pack", fromPack)
      val catalog = BuiltinRecipeCatalog.parse("""{"format":1,"contentHash":"x","recipes":[$recipeJson]}""")
      assertEquals("$name: ${catalog.skipped}", 1, catalog.recipes.size)
      for (r in listOf(fromPack!!, catalog.recipes.single())) checkExpectations(name, r, case["kotlin"]!!.jsonObject)
    }
  }

  private fun checkExpectations(name: String, r: Recipe, expect: JsonObject) {
    val json = withDefaults.encodeToJsonElement(Recipe.serializer(), r).jsonObject
    for ((key, value) in expect) {
      when {
        key == "stepCount" -> assertEquals("$name: steps", value.jsonPrimitive.int, r.steps.size)
        key.startsWith("step") -> partial("$name $key", value.jsonObject, json["steps"]!!.jsonArray[key.removePrefix("step").toInt()].jsonObject)
        key.startsWith("ingredient") -> partial("$name $key", value.jsonObject, json["ingredients"]!!.jsonArray[key.removePrefix("ingredient").toInt()].jsonObject)
        else -> assertTrue("$name: $key = ${json[key]}, expected $value", sameJson(value, json[key] ?: JsonNull))
      }
    }
  }

  private fun partial(what: String, expected: JsonObject, actual: JsonObject) {
    for ((k, v) in expected) assertTrue("$what.$k = ${actual[k]}, expected $v", sameJson(v, actual[k] ?: JsonNull))
  }

  /** JSON equality where 5 and 5.0 are the same number. */
  private fun sameJson(a: JsonElement, b: JsonElement): Boolean = when {
    a is JsonObject && b is JsonObject -> a.keys == b.keys && a.keys.all { sameJson(a[it]!!, b[it]!!) }
    a is JsonArray && b is JsonArray -> a.size == b.size && a.indices.all { sameJson(a[it], b[it]) }
    a is JsonPrimitive && b is JsonPrimitive && !a.isString && !b.isString && a.doubleOrNull != null && b.doubleOrNull != null ->
      a.doubleOrNull == b.doubleOrNull
    else -> a == b
  }
}

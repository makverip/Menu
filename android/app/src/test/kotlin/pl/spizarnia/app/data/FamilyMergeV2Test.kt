package pl.spizarnia.app.data

import java.lang.reflect.Modifier
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.spizarnia.app.model.OvenSetting
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeStep
import pl.spizarnia.app.model.StepTimer

/** Family sync of recipe v2 fields: JSON round trip and three-way merge. */
class FamilyMergeV2Test {

  private val base = RecipeV2Samples.full

  @Test
  fun `family JSON keeps every v2 field and old JSON still decodes`() {
    val json = Json { ignoreUnknownKeys = true }
    val ser = ListSerializer(Recipe.serializer())
    assertEquals(listOf(base), json.decodeFromString(ser, json.encodeToString(ser, listOf(base))))
    val oldJson = """[{"id":"r","titlePl":"A","titleUk":"Б","categoryId":"soup","timeMinutes":5,"baseServings":1,
      "ingredients":[{"ingredientId":null,"namePl":"W","nameUk":"В","quantity":1.0,"unitCode":"l"}],
      "stepsPl":["a"],"stepsUk":["б"],"isCustom":true}]"""
    val old = json.decodeFromString(ser, oldJson).single()
    assertEquals(emptyList<RecipeStep>(), old.steps)
    assertEquals("", old.courseId)
    assertEquals("soup", old.effectiveCourseId)
    assertEquals("r", old.id)
  }

  @Test
  fun `three-way merge keeps v2 fields changed on either phone`() {
    val local = base.copy(titlePl = "Naleśniki babci", tags = listOf("kids"), difficulty = 3)
    val newSteps = base.steps.map { if (it.id == "s2") it.copy(timer = StepTimer(120), oven = OvenSetting(180)) else it }
    val remote = base.copy(steps = newSteps, courseId = "dessert", seasonMonths = listOf(12), prepAhead = emptyList())
    val merged = FamilyMerge.mergeRecipe(base, local, remote)
    assertEquals(
      base.copy(
        titlePl = "Naleśniki babci", tags = listOf("kids"), difficulty = 3,
        steps = newSteps, courseId = "dessert", seasonMonths = listOf(12), prepAhead = emptyList()
      ),
      merged
    )
    // The phone that only changed the steps gets the other phone's edits and keeps its own.
    assertEquals(merged, FamilyMerge.mergeRecipe(base, remote, local))
  }

  @Test
  fun `a v2 field both phones changed goes to the server's copy`() {
    val local = base.copy(tags = listOf("party"))
    val remote = base.copy(tags = listOf("budget"))
    assertEquals(listOf("budget"), FamilyMerge.mergeRecipe(base, local, remote).tags)
  }

  @Test
  fun `every recipe field is merged except the ones kept on this phone`() {
    // A remote copy that differs from the base in every field; the local copy is unchanged.
    val other = RecipeV2Samples.full
    val local = Recipe(
      id = other.id, titlePl = "x", titleUk = "x", categoryId = "soup", timeMinutes = 1, baseServings = 1,
      ingredients = emptyList(), stepsPl = emptyList(), stepsUk = emptyList()
    )
    val remote = other
    val merged = FamilyMerge.mergeRecipe(local, local, remote)
    val fields = Recipe::class.java.declaredFields.filter { !Modifier.isStatic(it.modifiers) }
    val checked = ArrayList<String>()
    for (f in fields) {
      f.isAccessible = true
      val expected = if (f.name in FamilyMerge.RECIPE_FIELDS_KEPT_LOCAL) f.get(local) else f.get(remote)
      assertEquals("field ${f.name}", expected, f.get(merged))
      checked += f.name
    }
    // Guard against the reflection silently finding nothing.
    assertEquals(true, checked.containsAll(listOf("steps", "tags", "courseId", "prepAhead", "titlePl")))
  }
}

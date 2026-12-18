package pl.spizarnia.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.spizarnia.app.model.RecipeVocab

/** The app's vocabulary must equal content/schema/vocab.json, which the content tools validate against. */
class RecipeVocabTest {

  private val vocab = Json.parseToJsonElement(TestRepo.text("content/schema/vocab.json")).jsonObject

  private fun list(key: String): List<String> = vocab[key]!!.jsonArray.map { it.jsonPrimitive.content }

  @Test
  fun `courses and their old categories match vocab json`() {
    val courses = vocab["courses"]!!.jsonArray.associate {
      val o = it.jsonObject
      o["id"]!!.jsonPrimitive.content to o["categoryId"]!!.jsonPrimitive.content
    }
    assertEquals(courses, RecipeVocab.COURSE_CATEGORY)
    assertEquals(courses.keys.toList(), RecipeVocab.COURSES.toList())
  }

  @Test
  fun `every list matches vocab json in order`() {
    assertEquals(list("mealTimes"), RecipeVocab.MEAL_TIMES.toList())
    assertEquals(list("tags"), RecipeVocab.TAGS.toList())
    assertEquals(list("actions"), RecipeVocab.ACTIONS.toList())
    assertEquals(list("tools"), RecipeVocab.TOOLS.toList())
    assertEquals(list("heat"), RecipeVocab.HEAT.toList())
    assertEquals(list("ovenModes"), RecipeVocab.OVEN_MODES.toList())
    assertEquals(list("scaling"), RecipeVocab.SCALING.toList())
    assertEquals(list("yieldModes"), RecipeVocab.YIELD_MODES.toList())
    assertEquals(list("sections"), RecipeVocab.SECTIONS.toList())
  }

  @Test
  fun `no vocabulary key is left unchecked`() {
    assertEquals(
      setOf("version", "courses", "mealTimes", "tags", "actions", "tools", "heat", "ovenModes", "scaling", "yieldModes", "sections"),
      vocab.keys
    )
  }

  @Test
  fun `old categories map to a course and back`() {
    for (category in listOf("breakfast", "soup", "lunch", "snack")) {
      assertEquals(category, RecipeVocab.categoryForCourse(RecipeVocab.courseForCategory(category)))
    }
  }
}

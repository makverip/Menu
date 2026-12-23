package pl.spizarnia.app.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.TestRepo
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.RecipeVocab
import pl.spizarnia.app.ui.i18n.TagGroups
import pl.spizarnia.app.ui.i18n.courseLabel
import pl.spizarnia.app.ui.i18n.mealSlotHint
import pl.spizarnia.app.ui.i18n.mealTimeLabel
import pl.spizarnia.app.ui.i18n.tagLabel

class TaxonomyLabelsTest {

  private val vocab = Json.parseToJsonElement(TestRepo.text("content/schema/vocab.json")).jsonObject

  @Test
  fun `course labels equal vocab json`() {
    val courses = vocab["courses"]!!.jsonArray.map { it.jsonObject }
    assertEquals(RecipeVocab.COURSES.toList(), courses.map { it["id"]!!.jsonPrimitive.content })
    for (c in courses) {
      val id = c["id"]!!.jsonPrimitive.content
      assertEquals(c["pl"]!!.jsonPrimitive.content, courseLabel(id, AppLanguage.PL))
      assertEquals(c["uk"]!!.jsonPrimitive.content, courseLabel(id, AppLanguage.UK))
    }
  }

  @Test
  fun `every tag and meal time has a Polish and an Ukrainian label`() {
    for (lang in AppLanguage.entries) {
      for (id in RecipeVocab.TAGS) {
        val label = tagLabel(id, lang)
        assertTrue("tag $id $lang", label.isNotBlank())
        assertNotEquals("tag $id $lang is still its id", id, label)
      }
      for (id in RecipeVocab.MEAL_TIMES) {
        val label = mealTimeLabel(id, lang)
        assertTrue(label.isNotBlank())
        assertNotEquals("meal time $id $lang is still its id", id, label)
      }
      for (id in RecipeVocab.COURSES) assertNotEquals(id, courseLabel(id, lang))
    }
  }

  @Test
  fun `slot hints cover every slot the clock can give`() {
    for (id in listOf(MealSlot.BREAKFAST, MealSlot.SECOND_BREAKFAST, MealSlot.LUNCH, MealSlot.DINNER)) {
      assertNotEquals(id, mealSlotHint(id, AppLanguage.PL))
      assertNotEquals(id, mealSlotHint(id, AppLanguage.UK))
    }
    assertEquals("Na śniadanie", mealSlotHint("breakfast", AppLanguage.PL))
    assertEquals("На вечерю", mealSlotHint("dinner", AppLanguage.UK))
  }

  @Test
  fun `an unknown id is shown as itself`() {
    assertEquals("mystery", tagLabel("mystery", AppLanguage.PL))
    assertEquals("mystery", courseLabel("mystery", AppLanguage.UK))
    assertEquals("mystery", mealTimeLabel("mystery", AppLanguage.PL))
  }

  @Test
  fun `the sheet groups hold only vocabulary tags, each once`() {
    val all = TagGroups.DIET + TagGroups.QUICK_EASY + TagGroups.FOR_WHOM + TagGroups.EQUIPMENT +
      TagGroups.HOLIDAYS + TagGroups.CUISINE_NUANCES
    assertEquals(all.size, all.toSet().size)
    assertTrue(RecipeVocab.TAGS.containsAll(all))
    // Every vocabulary tag can be reached from the sheet.
    assertEquals(RecipeVocab.TAGS, all.toSet())
  }
}

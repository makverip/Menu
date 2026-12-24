package pl.spizarnia.app.ui.components

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.TestRepo

/** Every action and tool id of content/schema/vocab.json must have its own icon, not the generic one. */
class CookingIconsTest {

  private val vocab = Json.parseToJsonElement(TestRepo.text("content/schema/vocab.json")).jsonObject

  private fun ids(key: String): List<String> = vocab[key]!!.jsonArray.map { it.jsonPrimitive.content }

  @Test
  fun `every action id has a real icon`() {
    for (id in ids("actions")) {
      assertNotEquals("action $id", CookingIcons.GENERIC_ACTION, CookingIcons.actionIconName(id))
      val icon = CookingIcons.action(id)
      assertNotEquals("action $id", CookingIcons.GENERIC_ACTION, icon.name)
      assertTrue("action $id has no paths", icon.root.size > 0)
    }
  }

  @Test
  fun `every tool id has a real icon`() {
    for (id in ids("tools")) {
      assertNotEquals("tool $id", CookingIcons.GENERIC_TOOL, CookingIcons.toolIconName(id))
      val icon = CookingIcons.tool(id)
      assertNotEquals("tool $id", CookingIcons.GENERIC_TOOL, icon.name)
      assertTrue("tool $id has no paths", icon.root.size > 0)
    }
  }

  @Test
  fun `unknown ids fall back to the generic icons`() {
    assertEquals(CookingIcons.GENERIC_ACTION, CookingIcons.action("no_such_action").name)
    assertEquals(CookingIcons.GENERIC_TOOL, CookingIcons.tool("no_such_tool").name)
  }

  @Test
  fun `the icon tables cover exactly the vocabulary`() {
    assertEquals(ids("actions").toSet(), CookingIcons.actionIds)
    assertEquals(ids("tools").toSet(), CookingIcons.toolIds)
  }

  @Test
  fun `fixed icons all build`() {
    val fixed = listOf(
      CookingIcons.Flame, CookingIcons.Oven, CookingIcons.Timer, CookingIcons.TimerDone,
      CookingIcons.Ingredients, CookingIcons.Servings, CookingIcons.Background, CookingIcons.SpeakerOn
    )
    assertEquals(fixed.size, fixed.map { it.name }.toSet().size)
    // Every drawing in the table parses and builds.
    for (name in CookingIcons.iconNames) assertTrue(name, CookingIcons.iconByName(name).root.size > 0)
  }
}

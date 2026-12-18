package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StepTokensTest {

  @Test
  fun `parses text, ingredient and quantity segments`() {
    assertEquals(
      listOf(
        StepSegment.Text("Podsmaż "),
        StepSegment.Ingredient("onion", "cebulę"),
        StepSegment.Text(" i wlej "),
        StepSegment.Quantity(1800.0, "ml"),
        StepSegment.Text(" wody, dodaj "),
        StepSegment.Ingredient("salt"),
        StepSegment.Text(".")
      ),
      StepTokens.parse("Podsmaż {i:onion|cebulę} i wlej {q:1800 ml} wody, dodaj {i:salt}.")
    )
    assertEquals(listOf(StepSegment.Quantity(0.5, "l")), StepTokens.parse("{q:0.5 l}"))
    assertEquals(listOf(StepSegment.Text("Bez tokenów")), StepTokens.parse("Bez tokenów"))
    assertEquals(emptyList<StepSegment>(), StepTokens.parse(""))
  }

  @Test
  fun `malformed tokens stay text and are reported`() {
    assertEquals(listOf(StepSegment.Text("a {i:Bad Key} b")), StepTokens.parse("a {i:Bad Key} b"))
    assertEquals(emptyList<String>(), StepTokens.problems("Pokrój {i:onion|cebulę}."))
    for (bad in listOf("{i:}", "{i:onion|}", "{q:dużo ml}", "{q:0 ml}", "{x:1}", "Pokrój {i:onion.", "a } b")) {
      assertTrue(bad, StepTokens.problems(bad).isNotEmpty())
    }
  }

  @Test
  fun `ingredient keys and the PL-UK signature`() {
    assertEquals(listOf("onion", "salt", "onion"), StepTokens.ingredientKeys("{i:onion} {i:salt|solą} {i:onion|cebulę}"))
    assertEquals(StepTokens.signature("{q:2 l} {i:b|x} {i:a}"), StepTokens.signature("{i:a|y} {i:b} {q:2 l}"))
    assertEquals(listOf("i:a", "q:1800 ml"), StepTokens.signature("{q:1800 ml} {i:a}"))
    assertNotEquals(StepTokens.signature("{i:a}"), StepTokens.signature("{i:a} {i:a}"))
    assertNotEquals(StepTokens.signature("{q:1 l}"), StepTokens.signature("{q:2 l}"))
  }
}

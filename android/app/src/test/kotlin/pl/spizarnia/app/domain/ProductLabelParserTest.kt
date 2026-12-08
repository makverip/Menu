package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductLabelParserTest {

  @Test
  fun `parses a Polish nutrition table`() {
    val ocr = """
      Wartość odżywcza w 100 g produktu
      Wartość energetyczna 1046 kJ / 250 kcal
      Tłuszcz 3,5 g
      w tym kwasy tłuszczowe nasycone 1,2 g
      Węglowodany 40 g
      w tym cukry 5,1 g
      Błonnik 6 g
      Białko 9,5 g
      Sól 0,9 g
    """.trimIndent()
    val n = ProductLabelParser.parseNutrition(ocr)!!
    assertEquals(250.0, n.kcal!!, 0.0)
    assertEquals(3.5, n.fat!!, 0.0)
    assertEquals(1.2, n.saturated!!, 0.0)
    assertEquals(40.0, n.carbs!!, 0.0)
    assertEquals(5.1, n.sugars!!, 0.0)
    assertEquals(6.0, n.fiber!!, 0.0)
    assertEquals(9.5, n.protein!!, 0.0)
    assertEquals(0.9, n.salt!!, 0.0)
  }

  @Test
  fun `parses a Ukrainian table and takes the per 100 g column`() {
    val ocr = """
      Харчова цінність на 100 г / на порцію 30 г
      Енергетична цінність 520 кДж / 124 ккал 156 кДж / 37 ккал
      Жири 4,0 г 1,2 г
      Вуглеводи 18 г 5,4 г
      Білки 2,5 г 0,8 г
      Сіль 0,3 г 0,1 г
    """.trimIndent()
    val n = ProductLabelParser.parseNutrition(ocr)!!
    assertEquals(124.0, n.kcal!!, 0.0)
    assertEquals(4.0, n.fat!!, 0.0)
    assertEquals(18.0, n.carbs!!, 0.0)
    assertEquals(2.5, n.protein!!, 0.0)
    assertEquals(0.3, n.salt!!, 0.0)
  }

  @Test
  fun `ignores nonsense values and thin results`() {
    assertNull(ProductLabelParser.parseNutrition("Tłuszcz 4500 g\nBiałko 3 g"))
    assertNull(ProductLabelParser.parseNutrition("Mleko UHT 3,2% 1 l"))
    assertNull(ProductLabelParser.parseNutrition("250 kcal"))
  }

  @Test
  fun `extracts ingredients up to the nutrition section`() {
    val ocr = """
      Mleczna Krówka 200 g
      Składniki: mleko pełne w proszku, cukier,
      tłusz-
      cze roślinne, emulgator: lecytyny (soja).
      Może zawierać orzechy.
      Wartość odżywcza w 100 g
      Tłuszcz 3 g
    """.trimIndent()
    assertEquals(
      "mleko pełne w proszku, cukier, tłuszcze roślinne, emulgator: lecytyny (soja). Może zawierać orzechy.",
      ProductLabelParser.parseIngredients(ocr)
    )
  }

  @Test
  fun `ingredients in Ukrainian and English and missing marker`() {
    assertTrue(ProductLabelParser.parseIngredients("Склад: борошно пшеничне, вода, сіль").startsWith("борошно"))
    assertTrue(ProductLabelParser.parseIngredients("Ingredients: wheat flour, water, salt").startsWith("wheat"))
    assertEquals("", ProductLabelParser.parseIngredients("Chleb pszenny 500 g"))
    assertEquals("", ProductLabelParser.parseIngredients("Skład: x"))
  }

  @Test
  fun `guesses a name from the front of the pack`() {
    val name = ProductLabelParser.guessProductName("Mleczna\nKrówka\n200 g\n24,99 zł\nnowość!")
    assertNotNull(name)
    assertTrue(name.startsWith("Mleczna Krówka"))
    assertEquals("", ProductLabelParser.guessProductName("200 g\n12\n"))
  }
}

package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.UnitCode

class CookingScalerTest {

  private fun ing(
    id: String,
    qty: Double,
    unit: String,
    scaling: String = RecipeIngredient.SCALING_LINEAR,
    pl: String = id,
    uk: String = id
  ) = RecipeIngredient(id, pl, uk, qty, unit, scaling = scaling)

  @Test
  fun `factor is servings over base and never divides by zero`() {
    assertEquals(2.0, CookingScaler.factor(8, 4), 1e-9)
    assertEquals(0.5, CookingScaler.factor(2, 4), 1e-9)
    assertEquals(3.0, CookingScaler.factor(3, 0), 1e-9)
  }

  @Test
  fun `linear scales, fixed does not, to_taste has no number`() {
    val onion = CookingScaler.scale(ing("onion", 1.0, "pcs"), 3.0)
    assertEquals(3.0, onion.qty, 1e-9)
    val bayLeaf = CookingScaler.scale(ing("bay_leaf", 1.0, "pcs", RecipeIngredient.SCALING_FIXED), 3.0)
    assertEquals(1.0, bayLeaf.qty, 1e-9)
    val salt = CookingScaler.scale(ing("salt", 10.0, "g", RecipeIngredient.SCALING_TO_TASTE), 3.0)
    assertTrue(salt.toTaste)
    assertEquals("do smaku", CookingScaler.format(salt, AppLanguage.PL))
    assertEquals("за смаком", CookingScaler.format(salt, AppLanguage.UK))
  }

  @Test
  fun `step part multiplies the amount`() {
    val butter = CookingScaler.scale(ing("butter", 100.0, "g"), 1.0, part = 0.5)
    assertEquals(50.0, butter.qty, 1e-9)
  }

  @Test
  fun `pieces round to halves and show kitchen fractions`() {
    // 1 onion for 4, cooked for 6 → 1.5
    val a = CookingScaler.scale(ing("onion", 1.0, "pcs"), 6.0 / 4.0)
    assertEquals(1.5, a.qty, 1e-9)
    assertEquals("1½ szt.", CookingScaler.format(a, AppLanguage.PL))
    // 2 carrots × 5/4 = 2.5; 3 × 5/4 = 3.75 → 4
    assertEquals(4.0, CookingScaler.scale(ing("carrot", 3.0, "pcs"), 1.25).qty, 1e-9)
    // Never below a quarter of a piece.
    assertEquals(0.25, CookingScaler.scale(ing("lemon", 1.0, "pcs"), 0.1).qty, 1e-9)
  }

  @Test
  fun `eggs round to whole ones with a note when the change is large`() {
    val eggs = ing("eggs", 3.0, "pcs", pl = "Jajka", uk = "Яйця")
    val forTwo = CookingScaler.scale(eggs, 2.0 / 4.0) // 1.5 → 2 (+33%)
    assertEquals(2.0, forTwo.qty, 1e-9)
    assertTrue(forTwo.roughlyRounded)
    val forFive = CookingScaler.scale(eggs, 5.0 / 4.0) // 3.75 → 4 (+7%)
    assertEquals(4.0, forFive.qty, 1e-9)
    assertFalse(forFive.roughlyRounded)
    // Never zero eggs.
    assertEquals(1.0, CookingScaler.scale(eggs, 0.1).qty, 1e-9)
  }

  @Test
  fun `grams and millilitres round to 5 or 10, small amounts stay exact`() {
    assertEquals(330.0, CookingScaler.round(333.3, UnitCode.GRAM, false).qty, 1e-9)
    assertEquals(65.0, CookingScaler.round(63.0, UnitCode.MILLILITER, false).qty, 1e-9)
    assertEquals(7.0, CookingScaler.round(7.2, UnitCode.GRAM, false).qty, 1e-9)
    assertEquals(1.0, CookingScaler.round(0.3, UnitCode.GRAM, false).qty, 1e-9)
  }

  @Test
  fun `spoons round to quarters`() {
    val oil = CookingScaler.scale(ing("oil", 2.0, "tbsp"), 3.0 / 4.0) // 1.5
    assertEquals("1½ łyżki", CookingScaler.format(oil, AppLanguage.PL))
    val tsp = CookingScaler.scale(ing("pepper", 1.0, "tsp"), 0.7) // 0.7 → 0.75
    assertEquals(0.75, tsp.qty, 1e-9)
    assertEquals("¾ ч. л.", CookingScaler.format(tsp, AppLanguage.UK))
  }

  @Test
  fun `large volumes still show in litres`() {
    val water = CookingScaler.scaleFree(1500.0, UnitCode.MILLILITER, 2.0)
    assertEquals("3 l", CookingScaler.format(water, AppLanguage.PL))
  }

  @Test
  fun `polish unit labels agree with the number, ukrainian stay abbreviated`() {
    fun pl(q: Double, u: UnitCode) = CookingScaler.unitLabel(u, q, AppLanguage.PL)
    assertEquals("łyżka", pl(1.0, UnitCode.TBSP))
    assertEquals("łyżki", pl(1.5, UnitCode.TBSP))
    assertEquals("łyżki", pl(2.0, UnitCode.TBSP))
    assertEquals("łyżek", pl(5.0, UnitCode.TBSP))
    assertEquals("łyżek", pl(12.0, UnitCode.TBSP))
    assertEquals("łyżki", pl(22.0, UnitCode.TBSP))
    assertEquals("kromka", pl(1.0, UnitCode.SLICE))
    assertEquals("kromki", pl(4.0, UnitCode.SLICE))
    assertEquals("kromek", pl(14.0, UnitCode.SLICE))
    assertEquals("ząbek", pl(1.0, UnitCode.CLOVE))
    assertEquals("ząbka", pl(0.5, UnitCode.CLOVE))
    assertEquals("ząbki", pl(3.0, UnitCode.CLOVE))
    assertEquals("ząbków", pl(6.0, UnitCode.CLOVE))
    assertEquals("łyżeczka", pl(1.0, UnitCode.TSP))
    assertEquals("łyżeczki", pl(0.25, UnitCode.TSP))
    assertEquals("łyżeczek", pl(11.0, UnitCode.TSP))
    assertEquals("szt.", pl(5.0, UnitCode.PCS))
    assertEquals("ст. л.", CookingScaler.unitLabel(UnitCode.TBSP, 5.0, AppLanguage.UK))
    assertEquals("2 ząbki", CookingScaler.formatQty(2.0, UnitCode.CLOVE, AppLanguage.PL))
  }

  @Test
  fun `fraction text`() {
    assertEquals("2", CookingScaler.fractionText(2.0))
    assertEquals("½", CookingScaler.fractionText(0.5))
    assertEquals("2¼", CookingScaler.fractionText(2.25))
    assertEquals(null, CookingScaler.fractionText(1.3))
  }

  @Test
  fun `ingredient key falls back to position`() {
    assertEquals("onion", CookingScaler.ingredientKey(ing("onion", 1.0, "pcs"), 0))
    val custom = RecipeIngredient(null, "Coś", "Щось", 1.0, "pcs")
    assertEquals("#3", CookingScaler.ingredientKey(custom, 3))
  }

  @Test
  fun `a few tea bags of a packet are not rounded up to half a packet`() {
    val tea = RecipeIngredient("tea", "Herbata", "Чай", 0.06, "pack")
    assertEquals(0.06, CookingScaler.scale(tea, 1.0).qty, 1e-9)
    assertEquals(0.12, CookingScaler.scale(tea, 2.0).qty, 1e-9)
    assertEquals(0.5, CookingScaler.round(0.4, UnitCode.PACK, egg = false).qty, 1e-9)
  }

  @Test
  fun `less than half a piece keeps its quarter`() {
    assertEquals(0.25, CookingScaler.round(0.25, UnitCode.PCS, egg = false).qty, 1e-9)
    assertEquals(0.5, CookingScaler.round(0.4, UnitCode.PCS, egg = false).qty, 1e-9)
    assertEquals(1.0, CookingScaler.round(0.25, UnitCode.PCS, egg = true).qty, 1e-9)
  }

  @Test
  fun `the plain amounts decline too`() {
    fun pl(qty: Double, unit: UnitCode) = KitchenEngine.formatQty(qty, unit, AppLanguage.PL)
    assertEquals("6 ząbków", pl(6.0, UnitCode.CLOVE))
    assertEquals("2 łyżki", pl(2.0, UnitCode.TBSP))
    assertEquals("4 kromki", pl(4.0, UnitCode.SLICE))
    assertEquals("1,5 łyżeczki", pl(1.5, UnitCode.TSP))
    assertEquals("2 szt.", pl(2.0, UnitCode.PCS))
    assertEquals("6 зубч.", KitchenEngine.formatQty(6.0, UnitCode.CLOVE, AppLanguage.UK))
    assertEquals("2 ст. л.", KitchenEngine.formatQty(2.0, UnitCode.TBSP, AppLanguage.UK))
  }
}

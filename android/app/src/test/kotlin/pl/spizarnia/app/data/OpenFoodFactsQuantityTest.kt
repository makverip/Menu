package pl.spizarnia.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import pl.spizarnia.app.domain.ProductSearchEngine
import org.junit.Assert.assertNull
import org.junit.Test

class OpenFoodFactsQuantityTest {

  private fun q(raw: String) = OpenFoodFactsRepository.parseOffQuantity(raw)

  @Test
  fun `parses common Open Food Facts quantity strings`() {
    assertEquals(500.0 to "g", q("500 g"))
    assertEquals(1500.0 to "g", q("1,5 kg"))
    assertEquals(1000.0 to "ml", q("1 l"))
    assertEquals(330.0 to "ml", q("33 cl"))
    assertEquals(10.0 to "pcs", q("10 szt"))
    // multipacks keep the size of one pack
    assertEquals(1500.0 to "ml", q("6 x 1,5 l"))
  }

  @Test
  fun `unknown quantity yields no unit`() {
    val (qty, unit) = q("duże opakowanie")
    assertEquals(0.0, qty, 0.0)
    assertNull(unit)
  }

  private fun canonicalId(name: String) = OpenFoodFactsRepository.resolveCanonicalFromOffName(name)?.id

  @Test
  fun `english Open Food Facts names resolve to the catalog ingredient`() {
    assertEquals("maple_syrup", canonicalId("Maple Syrup"))
    assertEquals("soy_sauce", canonicalId("Premium soy sauce less salt"))
    assertEquals("soy_sauce", canonicalId("Tamari"))
    assertEquals("coconut_milk", canonicalId("Coconut milk 17% fat"))
    assertEquals("peanut_butter", canonicalId("Peanut Butter Crunchy"))
    assertEquals("oil", canonicalId("Extra virgin olive oil"))
    // A snack flavoured with maple syrup is not maple syrup.
    assertNotEquals("maple_syrup", canonicalId("Maple syrup chips"))
    assertNotEquals("maple_syrup", canonicalId("Maple bacon"))
  }

  @Test
  fun `a row without a size takes quantity and unit from the catalog together`() {
    val soy = OpenFoodFactsRepository.resolveCanonicalFromOffName("Soy sauce")!!
    // qty = 0 with a stray "pcs" must never become "150 pcs"
    assertEquals(soy.typicalPackQty to soy.defaultUnit.id, OpenFoodFactsRepository.resolvePackSize(0.0, "pcs", soy))
    assertEquals(500.0 to "ml", OpenFoodFactsRepository.resolvePackSize(500.0, "ml", soy))
    assertEquals(500.0 to soy.defaultUnit.id, OpenFoodFactsRepository.resolvePackSize(500.0, "", soy))
    assertEquals(1.0 to "pcs", OpenFoodFactsRepository.resolvePackSize(0.0, null, null))
  }

  @Test
  fun `junk and unbranded bundled rows do not get a tile`() {
    val garlic = ProductSearchEngine.polishStemGroups("часник").take(4).map { it.take(4) }
    fun curated(name: String, brand: String, ingredientId: String? = null) =
      OpenFoodFactsRepository.isCuratedBundledRow(name, brand, ingredientId, garlic, emptySet())

    assertTrue(curated("Czosnek polski", "Kraina Warzyw"))
    assertFalse("Unbranded duplicate of the generic tile", curated("Czosnek", ""))
    assertFalse("Too short to be a name", curated("Cz", "Brand"))
    assertFalse("Test junk", curated("test czosnek", "Brand"))
    assertFalse("Garlic only in the flavour tail", curated("Pomidory suszone z czosnkiem", "Łowicz"))
    assertFalse("Foreign category word", curated("Gemüse czosnek", "Brand"))
  }
}

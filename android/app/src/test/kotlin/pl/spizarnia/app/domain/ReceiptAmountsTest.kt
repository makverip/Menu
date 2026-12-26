package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.domain.LearnedReceiptMapping
import pl.spizarnia.app.model.UnitCode

/** How much of a product a receipt row stands for, and whose name it gets. */
class ReceiptAmountsTest {
  private val catalog = SeedCatalog.ingredients

  private fun rows(vararg lines: String, dict: Map<String, LearnedReceiptMapping> = emptyMap()) =
    PolishReceiptParser.parseReceipt("PARAGON FISKALNY\n${lines.joinToString("\n")}\nSUMA PLN 99,99", catalog, dict).items

  private fun amount(vararg lines: String) = rows(*lines).single().let { it.quantity to it.unitCode }

  private fun mapping(key: String, id: String?) = LearnedReceiptMapping(
    rawKey = key, ingredientId = id, namePl = key, nameUk = key, unitCode = "g", aisleId = "pantry_spices"
  )

  @Test
  fun `the kilos in the name of a counted pack are its size`() {
    assertEquals(2500.0 to "g", amount("Ziemniaki 2,5kg 1 x 8,99 8,99C"))
    assertEquals(5000.0 to "g", amount("Ziemniaki 2,5kg 2 x 8,99 17,98C"))
    assertEquals(456.0 to "g", amount("Ziemniaki luz 0,456 x 3,99 1,82C"))
    assertEquals(456.0 to "g", amount("Ziemniaki 0,456 kg x 3,99 1,82C"))
  }

  @Test
  fun `a weight the camera read with a gap is still a weight`() {
    assertEquals(850.0 to "g", amount("LOPATKA WIEPRZ B/K C 0, 850 x17,99 15,29C"))
    assertEquals(850.0 to "g", amount("LOPATKA WIEPRZ B/K C 0 ,850 kg x 17,99 15,29C"))
    assertEquals(850.0 to "g", amount("LOPATKA WIEPRZ B/KC   0, 850 >x17,99 15,29C"))
    assertEquals("Ser 10, 250 g", PolishReceiptParser.normalizeOcrLine("Ser 10, 250 g"))
  }

  @Test
  fun `the l after the size of a bottle stays a litre`() {
    assertEquals("Woda 1,5l 6 x 1,99 11,94C", PolishReceiptParser.normalizeOcrLine("Woda 1,5l 6 x 1,99 11,94C"))
    assertEquals("Woda 1,5l", PolishReceiptParser.normalizeOcrLine("Woda 1,5l"))
    assertEquals("Cola 0,33l 2 x 3,99 7,98", PolishReceiptParser.normalizeOcrLine("Cola 0,33l 2 x 3,99 7,98"))
    assertEquals("Olej 1,5l 12,99", PolishReceiptParser.normalizeOcrLine("Olej 1,5l 12,99"))
    // A price is still put right.
    assertEquals("Maslo 1 x 3,41", PolishReceiptParser.normalizeOcrLine("Maslo 1 x 3,4l"))
    assertEquals("Maslo 7,91", PolishReceiptParser.normalizeOcrLine("Maslo 7,9l"))
    assertEquals("Maslo 2 x 1,49 2,51", PolishReceiptParser.normalizeOcrLine("Maslo 2 x 1,49 2,5l"))
    assertEquals(9000.0 to "ml", amount("Woda 1,5l 6 x 1,99 11,94C"))
  }

  @Test
  fun `a weighed row does not give its weight to a counted one`() {
    val onions = rows("Cebula luz 0,350 x 3,99 1,40C", "Cebula siatka 1 x 4,99 4,99C")
    assertTrue(onions.any { it.quantity == 350.0 && it.unit == UnitCode.GRAM })
    assertTrue(onions.any { it.quantity == 1.0 && it.unit == UnitCode.PCS })
  }

  @Test
  fun `a row typed by hand is not guessed over`() {
    val (a, b) = rows("Maka tortowa 1kg 1 x 3,99 3,99C", "Cukier 1kg 1 x 4,49 4,49C")
    val twin = a.copy(id = "twin", quantity = 3.0, unitCode = UnitCode.PCS.id)
    assertEquals(3000.0, PolishReceiptParser.mergeDuplicateReceiptLines(listOf(a, twin, b)).first().quantity - 1000.0, 0.01)
    val kept = PolishReceiptParser.mergeDuplicateReceiptLines(listOf(a, twin.copy(isEdited = true), b))
    assertTrue(kept.any { it.quantity == 3.0 && it.unit == UnitCode.PCS })
  }

  @Test
  fun `a correction holds for the same words only`() {
    fun learned(title: String, saved: String) =
      PolishReceiptParser.matchProductToCatalog(title, catalog, mapOf(saved to mapping(saved, null))).learned
    assertNull(learned("CUKIER 1KG", "cukier puder"))
    assertNull(learned("CUKIER PUDER 400G", "cukier"))
    assertNull(learned("MLEKO BEZ LAKTOZY 1L", "mleko"))
    assertEquals("cukier puder", learned("PUDER CUKIER 400G", "cukier puder")?.rawKey)
    assertEquals("maslo ekstra", learned("MASLO EKSTRA MLEKOVITA 200G", "maslo ekstra")?.rawKey)
  }

  @Test
  fun `pet food and cosmetics are not food`() {
    for (title in listOf("KARMA FELIX FILET", "KARMA DLA KOTA FILET", "BALSAM DO CIALA KAKAO")) {
      assertEquals(title, ReceiptSkipReason.NON_FOOD, PolishReceiptParser.skipReasonFor(title, catalog))
    }
    for (title in listOf("FILET Z KURCZAKA", "OCET BALSAMICZNY", "KARMAZYN FILET", "KAKAO")) {
      assertNotEquals(title, ReceiptSkipReason.NON_FOOD, PolishReceiptParser.skipReasonFor(title, catalog))
    }
  }

  @Test
  fun `a typed name is not taken for a word that begins alike`() {
    for (name in listOf("Cukierki", "сироп", "лимонад", "Serek", "Karma", "Mus")) {
      assertNull(name, KitchenEngine.resolveCanonical(name, catalog))
    }
    assertNotEquals("pork_fat", KitchenEngine.resolveCanonical("салат", catalog)?.id)
    // Cases of the same word still are.
    for ((name, same) in listOf("jajka" to "jajko", "ogórki" to "ogórek", "помідори" to "помідор", "цибулі" to "цибуля", "ziemniaka" to "ziemniaki")) {
      val id = KitchenEngine.resolveCanonical(same, catalog)?.id
      assertTrue(same, id != null)
      assertEquals(name, id, KitchenEngine.resolveCanonical(name, catalog)?.id)
    }
  }

  @Test
  fun `a corrected barcode name is the user's own`() {
    val named = ScannedProduct.named("Кефір бабусин", AppLanguage.UK, catalog)
    assertEquals("Кефір бабусин", named.nameUk)
    val milk = ScannedProduct.named("mleko", AppLanguage.PL, catalog)
    assertEquals("mleko", milk.namePl)
    assertEquals(milk.canonical?.nameUk, milk.nameUk)
    assertTrue(ScannedProduct.isSizeCorrected(1.0, UnitCode.PCS, 400.0, UnitCode.GRAM))
    assertTrue(ScannedProduct.isSizeCorrected(500.0, UnitCode.GRAM, 400.0, UnitCode.GRAM))
    assertFalse(ScannedProduct.isSizeCorrected(400.0, UnitCode.GRAM, 800.0, UnitCode.GRAM))
    assertFalse(ScannedProduct.isSizeCorrected(1.0, UnitCode.PCS, 1.0, UnitCode.PCS))
  }

  @Test
  fun `a litre written with a decimal is a litre`() {
    assertEquals(1000.0 to "ml", amount("Olej Kujawski 1,0l 8,99"))
    assertEquals(2000.0 to "ml", amount("Woda mineralna 2,0l 1 x 1,99 1,99C"))
    assertEquals(1000.0 to "ml", amount("Mleko 3,2% ll 1 x 3,99 3,99C"))
    assertEquals(100.0 to "g", amount("Drożdże 100g 1 x 1,99 1,99C"))
  }
}

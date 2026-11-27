package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog

/**
 * Synthetic receipts modelled on Polish fiscal printer layouts (OCR-like text, upper case,
 * abbreviated names, VAT letters). Real photographed receipts should be added as fixtures later.
 */
class PolishReceiptParserTest {

  private val catalog = SeedCatalog.ingredients

  private fun parse(text: String, dict: Map<String, LearnedReceiptMapping> = emptyMap()) =
    PolishReceiptParser.parseReceipt(text.trimIndent(), catalog, dict)

  @Test
  fun `biedronka single-line items between header and SUMA PLN`() {
    val r = parse(
      """
      Jeronimo Martins Polska S.A.
      Biedronka nr 1234
      ul. Marszalkowska 1, Warszawa
      NIP 779-10-11-327
      PARAGON FISKALNY
      MLEKO UHT 3,2% 1L        2 * 3,49   6,98 C
      JAJA ŚWIEŻE L 10SZT      1 * 9,99   9,99 C
      MASLO EXTRA 200G         1 * 7,49   7,49 C
      SPRZEDAZ OPODATKOWANA C  24,46
      PTU C 5%   1,16
      SUMA PLN  24,46
      """
    )
    assertEquals("biedronka", r.detectedStoreId)
    assertEquals(24.46, r.totalPln!!, 0.001)
    assertEquals(listOf("milk", "eggs", "butter"), r.items.map { it.ingredientId })
    assertEquals(6.98, r.items[0].lineTotalPln!!, 0.001)
  }

  @Test
  fun `lidl two-line item and weighted kg produce`() {
    val r = parse(
      """
      LIDL sp. z o.o. sp.k.
      PARAGON FISKALNY
      SER ŻÓŁTY GOUDA PL
      1 * 5,99 5,99 C
      BANANY LUZ  0,845 * 4,99  4,22 C
      SUMA PLN 10,21
      """
    )
    assertEquals("lidl", r.detectedStoreId)
    val ids = r.items.map { it.ingredientId }
    assertTrue("got $ids", "hard_cheese" in ids)
    assertTrue("got $ids", "banana" in ids)
    val banana = r.items.first { it.ingredientId == "banana" }
    // 0,845 kg on a scale must not become "0.845 pcs"
    assertTrue("unit=${banana.unitCode} qty=${banana.quantity}", banana.quantity >= 0.8)
  }

  @Test
  fun `storno removes the voided line and rabat lowers line total`() {
    val r = parse(
      """
      Kaufland Polska Markety
      PARAGON FISKALNY
      MLEKO UHT 3,2% 1L   1 * 3,49  3,49 C
      CHLEB TOSTOWY 500G  1 * 4,99  4,99 C
      STORNO CHLEB TOSTOWY 500G  4,99
      MASLO EXTRA 200G    1 * 7,49  7,49 C
      RABAT  -1,50
      SUMA PLN 9,48
      """
    )
    assertEquals("kaufland", r.detectedStoreId)
    val ids = r.items.map { it.ingredientId }
    assertTrue("bread should be voided, got $ids", "bread" !in ids)
    val butter = r.items.first { it.ingredientId == "butter" }
    assertEquals(5.99, butter.lineTotalPln!!, 0.001)
  }

  @Test
  fun `non-food lines like bags and deposits are skipped`() {
    val r = parse(
      """
      DINO POLSKA S.A.
      PARAGON FISKALNY
      TORBA FOLIOWA        1 * 0,99  0,99 A
      POMIDORY LUZ  0,512 * 9,99  5,11 C
      SUMA PLN 6,10
      """
    )
    assertEquals("dino", r.detectedStoreId)
    assertEquals(listOf("tomatoes"), r.items.map { it.ingredientId })
  }

  @Test
  fun `learned user correction overrides fuzzy matching`() {
    val raw = "KAJZERKA PSZENNA 60G"
    val key = PolishReceiptParser.normalizeReceiptKey(raw)
    val dict = mapOf(
      key to LearnedReceiptMapping(
        rawKey = key, ingredientId = "rolls", namePl = "Bułki", nameUk = "Булочки",
        unitCode = "pcs", aisleId = "bakery"
      )
    )
    val r = parse(
      """
      PARAGON FISKALNY
      $raw   4 * 0,59  2,36 C
      SUMA PLN 2,36
      """,
      dict
    )
    assertEquals("rolls", r.items.single().ingredientId)
  }

  @Test
  fun `empty text yields empty receipt`() {
    val r = parse("")
    assertTrue(r.items.isEmpty())
    assertNull(r.totalPln)
  }

  @Test
  fun `fuzzy helpers tolerate OCR noise and diacritics`() {
    assertEquals("zolty", PolishReceiptParser.foldPolishDiacritics("ŻÓŁTY").lowercase())
    assertTrue(PolishReceiptParser.trigramSimilarity("MLEKO UHT", "mleko") > 0.3)
    assertEquals(1, PolishReceiptParser.levenshteinDistance("MLEK0", "MLEKO"))
    val m = PolishReceiptParser.matchProductToCatalog("MLEK0 UHT 3,2% 1L", catalog)
    assertNotNull(m.canonical)
    assertEquals("milk", m.canonical?.id)
  }
}

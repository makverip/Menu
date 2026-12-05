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
    // Weighed produce keeps the weight from the receipt
    assertEquals("g", banana.unitCode)
    assertEquals(845.0, banana.quantity, 0.001)
    // Counted item keeps the count from the receipt, not an invented gram amount
    val cheese = r.items.first { it.ingredientId == "hard_cheese" }
    assertEquals("pcs", cheese.unitCode)
    assertEquals(1.0, cheese.quantity, 0.001)
  }

  @Test
  fun `counted packs use the printed size and multi-piece packs count pieces`() {
    val r = parse(
      """
      PARAGON FISKALNY
      MASLO EXTRA 200G         2 * 7,49  14,98 C
      JAJA ŚWIEŻE L 10SZT      1 * 9,99   9,99 C
      POMIDORY LUZ  0,512 * 9,99  5,11 C
      SUMA PLN 30,08
      """
    )
    // Two 200 g packs: stored in grams like a barcode scan of the same pack, so both merge into one row
    val butter = r.items.first { it.ingredientId == "butter" }
    assertEquals("g", butter.unitCode)
    assertEquals(400.0, butter.quantity, 0.001)
    val eggs = r.items.first { it.ingredientId == "eggs" }
    assertEquals("pcs", eggs.unitCode)
    assertEquals(10.0, eggs.quantity, 0.001)
    val tomatoes = r.items.first { it.ingredientId == "tomatoes" }
    assertEquals("g", tomatoes.unitCode)
    assertEquals(512.0, tomatoes.quantity, 0.001)
  }

  @Test
  fun `ocr noise in price columns is repaired`() {
    assertEquals("MLEKO 2 * 3,49 6,98 C", PolishReceiptParser.normalizeOcrLine("MLEKO 2 * 3 ,49 6, 98 C"))
    assertEquals("CHLEB 1 * 0,99 0,99 A", PolishReceiptParser.normalizeOcrLine("CHLEB 1 * O,99 0,99 A"))
    assertEquals("MASLO 1 * 1,49", PolishReceiptParser.normalizeOcrLine("MASLO 1 * l,49"))
    // Words are left alone
    assertEquals("SER GOUDA PL", PolishReceiptParser.normalizeOcrLine("SER GOUDA PL"))

    val r = parse(
      """
      PARAGON FISKALNY
      MLEKO UHT 3,2% 1L   2 * 3 ,49   6,98 C
      SUMA PLN 6,98
      """
    )
    val milk = r.items.single()
    assertEquals("milk", milk.ingredientId)
    assertEquals("ml", milk.unitCode)
    assertEquals(2000.0, milk.quantity, 0.001)
    assertEquals(6.98, milk.lineTotalPln!!, 0.001)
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

  /**
   * A Moja Biedronka digital receipt: no "PARAGON FISKALNY" header, pack sizes wrapped onto their own
   * line because the app truncates the name column, and "Discount" rows followed by the price actually
   * paid. Parsing stays well under a fifth of a second so the review screen opens instantly.
   */
  @Test
  fun `moja biedronka e-receipt parses with exact pack sizes and discounted totals`() {
    val text = """
      Moja Biedronka
      NON-FISCAL RECEIPT
      Tost Maślany   1 * 4,99   4,99 C
      500g
      MąkaT450PlonNat1   1 * 1,79   1,79 C
      kg
      Discount -0,30
      1.49C
      Kakao Decomor   1 * 12,99   12,99 A
      150g
      Discount -3,00
      9.99A
      MajonezWinary50   1 * 7,49   7,49 C
      0ml
      Cukier Puder   1 * 2,99   2,99 C
      500g
      SUMA PLN 26,95
    """
    parse(text) // warm up the parser's regexes, as they are on a device that already scanned once
    val t0 = System.nanoTime()
    val r = parse(text)
    val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0

    assertEquals("biedronka", r.detectedStoreId)
    assertEquals(26.95, r.totalPln!!, 0.001)
    assertEquals(
      listOf("bread", "flour", "cocoa", "mayo", "powdered_sugar"),
      r.items.map { it.ingredientId }
    )

    fun item(id: String) = r.items.first { it.ingredientId == id }
    // A toast loaf is a counted staple, so it keeps the receipt's count instead of 500 g of crumbs
    assertEquals(1.0, item("bread").quantity, 0.001)
    assertEquals("pcs", item("bread").unitCode)
    // The wrapped sizes land on the quantity: "kg" -> 1 000 g, "150g" -> 150 g, "500g" -> 500 g
    assertEquals(1000.0, item("flour").quantity, 0.001)
    assertEquals("g", item("flour").unitCode)
    assertEquals(150.0, item("cocoa").quantity, 0.001)
    assertEquals("g", item("cocoa").unitCode)
    assertEquals(500.0, item("powdered_sugar").quantity, 0.001)
    assertEquals("g", item("powdered_sugar").unitCode)
    // The app cut "Majonez Winiary 500 ml" mid-number, so "50" + "0ml" is put back together
    assertEquals(500.0, item("mayo").quantity, 0.001)
    assertEquals("ml", item("mayo").unitCode)

    // Discounts: the lone amount under a "Discount" row is the price really paid
    assertEquals(4.99, item("bread").lineTotalPln!!, 0.001)
    assertEquals(1.49, item("flour").lineTotalPln!!, 0.001)
    assertEquals(9.99, item("cocoa").lineTotalPln!!, 0.001)
    assertEquals(7.49, item("mayo").lineTotalPln!!, 0.001)
    assertEquals(2.99, item("powdered_sugar").lineTotalPln!!, 0.001)

    assertTrue("Parsing took $elapsedMs ms, expected under 200 ms", elapsedMs < 200.0)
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

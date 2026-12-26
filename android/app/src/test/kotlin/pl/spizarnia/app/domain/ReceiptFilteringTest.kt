package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog

/**
 * What a receipt puts into the pantry: food people cook with goes in, pastries, snacks, food to go,
 * household goods and alcohol are hidden, and products that only look like an ingredient
 * ("masło orzechowe", "sok pomidorowy") don't become one.
 */
class ReceiptFilteringTest {

  private val catalog = SeedCatalog.ingredients

  /** One single-line item per title, the way Biedronka and Lidl print them. */
  private fun receipt(vararg titles: String, dict: Map<String, LearnedReceiptMapping> = emptyMap()) =
    PolishReceiptParser.parseReceipt(
      "PARAGON FISKALNY\n" + titles.joinToString("\n") { "$it   1 * 2,49  2,49 C" } + "\nSUMA PLN 99,99",
      catalog,
      dict
    )

  private fun ParsedPolishReceipt.item(title: String): RecognizedReceiptLine =
    items.firstOrNull { it.rawLine.startsWith(title) } ?: error("$title not in items; hidden: ${skippedItems.map { it.rawLine }}")

  @Test
  fun `pastries sweets snacks and food to go are hidden`() {
    val readyToEat = listOf(
      "CROISSANT MASLANY", "ROGALIK Z JABLKIEM", "7DAYS ROGAL KAKAO", "DROZDZOWKA Z SEREM", "PACZEK Z NADZIENIEM",
      "BULKA Z BUDYNIEM", "BULKA SLODKA", "BULKA CYNAMONOWA", "DONUT CZEKOLAD", "MUFFIN CZEKOLADOWY",
      "BATON SNICKERS 50G", "BATON MUSLI", "CHIPSY PAPRYKOWE LAYS", "CZEKOLADA MLECZNA MILKA", "LODY ZIELONA BUDKA",
      "ZAPIEKANKA Z PIECZARK", "KANAPKA Z SZYNKA", "HOT DOG", "KAWA LATTE NA WYNOS", "SALATKA GRECKA",
      "SEREK HOMOGENIZOWANY WANIL", "JOGURT OWOCOWY TRUSKAWK", "JOGURT PITNY MALINA"
    )
    val r = receipt(*readyToEat.toTypedArray())
    assertEquals(emptyList<String>(), r.items.map { it.rawLine })
    assertEquals(readyToEat.size, r.skippedItems.size)
    for (line in r.skippedItems) {
      assertEquals(line.rawLine, ReceiptSkipReason.READY_TO_EAT, line.skipReason)
      assertFalse(line.rawLine, line.isSelected)
      assertNull(line.rawLine, line.ingredientId)
    }
    // Hidden lines keep their own name, not a guessed ingredient
    assertEquals("Croissant maslany", r.skippedItems.first().nameUk)
  }

  @Test
  fun `plain bread and rolls stay and are recognised`() {
    val expected = linkedMapOf(
      "CHLEB PSZENNY 500G" to "bread",
      "CHLEB TOSTOWY 500G" to "bread",
      "BAGIETKA PSZENNA" to "baguette",
      "POLBAGIETKA" to "bread",
      "WEKA" to "bread",
      "BULKA PARYSKA" to "bread",
      "KAJZERKA" to "rolls",
      "BULKA WROCLAWSKA" to "rolls",
      "CIABATTA" to "ciabatta",
      "GRAHAMKA" to "rolls",
      "BULKA DO HAMBURGEROW" to "rolls",
      "BULKA TARTA 450G" to "breadcrumbs"
    )
    val r = receipt(*expected.keys.toTypedArray())
    assertTrue("hidden: ${r.skippedItems.map { it.rawLine }}", r.skippedItems.isEmpty())
    for ((title, id) in expected) {
      val line = r.item(title)
      assertEquals(title, id, line.ingredientId)
      assertTrue(title, line.isSelected)
    }
  }

  @Test
  fun `household goods and alcohol are hidden but food named like a tool stays`() {
    val r = receipt(
      "PLYN DO NACZYN FAIRY", "PAPIER TOALETOWY", "KARMA DLA KOTA", "PAPIEROSY LM", "PIWO TYSKIE",
      "LOPATKA WIEPRZOWA", "PIWO BEZALKOHOLOWE 0,0%"
    )
    val reasons = r.skippedItems.associate { it.rawLine.substringBefore("   ") to it.skipReason }
    assertEquals(ReceiptSkipReason.NON_FOOD, reasons["PLYN DO NACZYN FAIRY"])
    assertEquals(ReceiptSkipReason.NON_FOOD, reasons["PAPIER TOALETOWY"])
    assertEquals(ReceiptSkipReason.NON_FOOD, reasons["KARMA DLA KOTA"])
    assertEquals(ReceiptSkipReason.NON_FOOD, reasons["PAPIEROSY LM"])
    assertEquals(ReceiptSkipReason.ALCOHOL, reasons["PIWO TYSKIE"])
    // "Łopatka" is also a spatula, but the receipt abbreviation rules know it as pork shoulder
    assertEquals("pork_shoulder", r.item("LOPATKA WIEPRZOWA").ingredientId)
    r.item("PIWO BEZALKOHOLOWE 0,0%")
  }

  @Test
  fun `look-alike products do not become cooking ingredients`() {
    val r = receipt(
      "MASLO ORZECHOWE 350G", "MLEKO KOKOSOWE 400ML", "MLEKO ZAGESZCZONE", "SOK POMIDOROWY", "PESTKI DYNI",
      "KWAS CHLEBOWY", "PRZYPRAWA DO PIERNIKA", "TORTILLA PSZENNA",
      "PIEROGI Z SEREM", "MAKA DO PIZZY", "TWAROG SERNIKOWY",
      "MASLO EXTRA 200G", "MLEKO UHT 3,2% 1L", "POMIDORY MALINOWE"
    )
    assertTrue("hidden: ${r.skippedItems.map { it.rawLine }}", r.skippedItems.isEmpty())
    assertNotEquals("butter", r.item("MASLO ORZECHOWE 350G").ingredientId)
    assertNotEquals("milk", r.item("MLEKO KOKOSOWE 400ML").ingredientId)
    assertNotEquals("milk", r.item("MLEKO ZAGESZCZONE").ingredientId)
    assertNotEquals("tomatoes", r.item("SOK POMIDOROWY").ingredientId)
    assertNotEquals("pumpkin", r.item("PESTKI DYNI").ingredientId)
    assertNotEquals("bread", r.item("KWAS CHLEBOWY").ingredientId)
    assertNotEquals("bread", r.item("PRZYPRAWA DO PIERNIKA").ingredientId)
    r.item("TORTILLA PSZENNA")
    // The product, not its filling or purpose
    assertEquals("pierogi_frozen", r.item("PIEROGI Z SEREM").ingredientId)
    assertEquals("flour", r.item("MAKA DO PIZZY").ingredientId)
    assertEquals("twarog", r.item("TWAROG SERNIKOWY").ingredientId)
    // The real things still match
    assertEquals("butter", r.item("MASLO EXTRA 200G").ingredientId)
    assertEquals("milk", r.item("MLEKO UHT 3,2% 1L").ingredientId)
    assertEquals("tomatoes", r.item("POMIDORY MALINOWE").ingredientId)
  }

  @Test
  fun `only real matches are ticked`() {
    val r = receipt("FASOLKA ZIELONA", "TORTILLA PSZENNA", "SEITAN NATURALNY 180G", "KAJZERKA", "MASLO EXTRA 200G")
    for (line in r.items) {
      if (line.ingredientId == null || line.confidence < 0.70) {
        assertFalse("${line.rawLine} -> ${line.ingredientId} ${line.confidence}", line.isSelected)
      }
    }
    assertTrue(r.item("KAJZERKA").isSelected)
    assertTrue(r.item("MASLO EXTRA 200G").isSelected)
  }

  @Test
  fun `printed pack size becomes the quantity for gram and millilitre products`() {
    val r = PolishReceiptParser.parseReceipt(
      """
      PARAGON FISKALNY
      MASLO EXTRA 200G          2 * 7,49  14,98 C
      MLEKO UHT 3,2% 1L         2 * 3,49   6,98 C
      JOGURT NATURALNY 4X150G   1 * 5,99   5,99 C
      JAJA SWIEZE L 10SZT       1 * 9,99   9,99 C
      CHLEB TOSTOWY 500G        1 * 4,99   4,99 C
      SER GOUDA PLASTRY         1 * 5,99   5,99 C
      SEITAN NATURALNY 180G       1 * 6,49   6,49 C
      SUMA PLN 54,40
      """.trimIndent(),
      catalog
    )
    fun line(id: String?) = r.items.first { it.ingredientId == id }
    assertEquals(400.0 to "g", line("butter").let { it.quantity to it.unitCode })
    assertEquals(2000.0 to "ml", line("milk").let { it.quantity to it.unitCode })
    assertEquals(600.0 to "g", line("yogurt").let { it.quantity to it.unitCode })
    assertEquals(10.0 to "pcs", line("eggs").let { it.quantity to it.unitCode })
    // Bread is kept in pieces; a name without a printed size keeps the receipt's count
    assertEquals(1.0 to "pcs", line("bread").let { it.quantity to it.unitCode })
    assertEquals(1.0 to "pcs", line("hard_cheese").let { it.quantity to it.unitCode })
    // Unknown product: the size moves from the name into the quantity
    val unknown = line(null)
    assertEquals(180.0 to "g", unknown.quantity to unknown.unitCode)
    assertEquals("Seitan naturalny", unknown.namePl)
  }

  @Test
  fun `a unit the user chose before still wins over the printed size`() {
    val raw = "KAJZERKA PSZENNA 60G"
    val key = PolishReceiptParser.normalizeReceiptKey(raw)
    val dict = mapOf(
      key to LearnedReceiptMapping(
        rawKey = key, ingredientId = "rolls", namePl = "Bułki", nameUk = "Булочки", unitCode = "pcs", aisleId = "grains_bakery"
      )
    )
    val r = PolishReceiptParser.parseReceipt("PARAGON FISKALNY\n$raw   4 * 0,59  2,36 C\nSUMA PLN 2,36", catalog, dict)
    val rolls = r.items.single()
    assertEquals(4.0 to "pcs", rolls.quantity to rolls.unitCode)
  }

  @Test
  fun `a name the user corrected by hand is never hidden`() {
    val key = PolishReceiptParser.normalizeReceiptKey("CROISSANT MASLANY")
    val dict = mapOf(
      key to LearnedReceiptMapping(
        rawKey = key, ingredientId = null, namePl = "Croissant", nameUk = "Круасан", unitCode = "pcs", aisleId = "grains_bakery"
      )
    )
    val r = receipt("CROISSANT MASLANY", "PACZEK Z ROZA", dict = dict)
    val croissant = r.item("CROISSANT MASLANY")
    assertEquals("Круасан", croissant.nameUk)
    assertTrue(croissant.isSelected)
    assertEquals(1, r.skippedItems.size)
  }

  @Test
  fun `a receipt with only food to go has nothing to add but keeps the lines`() {
    val r = receipt("CROISSANT MASLANY", "KAWA LATTE NA WYNOS")
    assertTrue(r.items.isEmpty())
    assertEquals(2, r.skippedItems.size)
  }

  @Test
  fun `barcode names of pastries and look-alikes find no ingredient`() {
    assertNull(PolishReceiptParser.matchProductToCatalog("Croissant maślany", catalog).canonical)
    assertNull(PolishReceiptParser.matchProductToCatalog("Rogal 7 Days z kremem kakaowym", catalog).canonical)
    assertNotEquals("butter", PolishReceiptParser.matchProductToCatalog("Masło orzechowe kremowe", catalog).canonical?.id)
    assertNotEquals("milk", PolishReceiptParser.matchProductToCatalog("Mleko kokosowe 17%", catalog).canonical?.id)
    assertEquals("milk", PolishReceiptParser.matchProductToCatalog("Mleko UHT Pilos 3,2%", catalog).canonical?.id)
  }

  @Test
  fun `a product printed under its own catalog name is that product or nothing`() {
    val bracketsRx = Regex("\\([^)]*\\)")
    val ways = listOf<(String) -> String>(
      { it }, { PolishReceiptParser.foldPolishDiacritics(it).uppercase() }, { "$it 200G" }, { it.replace(bracketsRx, "").trim() }
    )
    val wrong = ArrayList<String>()
    var recognised = 0
    for (product in catalog) for (way in ways) {
      val title = way(product.namePl)
      val line = receipt(title).items.firstOrNull { it.isSelected } ?: continue
      if (line.ingredientId == product.id) recognised++ else wrong += "$title -> ${line.ingredientId}"
    }
    assertEquals(emptyList<String>(), wrong)
    // Household goods, sweets and food to go are hidden; the other four fifths come back as themselves.
    assertTrue("only $recognised of ${catalog.size * ways.size}", recognised > catalog.size * ways.size * 0.75)
  }

  @Test
  fun `the full name goes before the abbreviations`() {
    val expected = linkedMapOf(
      "Karkówka" to "pork_neck", "KARKÓWKA B/K" to "pork_neck", "Karkówka wp" to "pork_neck",
      "Łopatka" to "pork_shoulder", "ŁOPATKA B/K" to "pork_shoulder",
      "Papryka słodka mielona" to "paprika_sweet", "PAPRYKA MIEL SŁODKA" to "paprika_sweet",
      "Papryka mielona ostra Prymat" to "paprika_hot", "Papryka czerwona" to "bell_pepper",
      "Kapusta pekińska" to "chinese_cabbage", "KAPUSTA CZERWONA" to "red_cabbage",
      "KAPUSTA BIALA KISZONA" to "sauerkraut", "Makrela wędzona" to "smoked_mackerel",
      "LOSOS WEDZONY PLASTRY" to "smoked_salmon", "FILET Z PSTRAGA" to "trout_fish", "Tunczyk w oleju" to "tuna_canned",
      "Śmietana 12%" to "sour_cream", "Śmietana 18%" to "sour_cream", "Śmietanka 12%" to "cream_12",
      "Śmietanka 18%" to "cream_18", "Śmietanka 30%" to "cream_30",
      "Groszek mrozony" to "frozen_green_peas", "Groszek konserwowy" to "canned_green_peas",
      "Kasza jęczmienna wiejska" to "pearl_barley", "SZYNKA Z INDYKA" to "poultry_ham"
    )
    for ((title, id) in expected) assertEquals(title, id, receipt(title).item(title).ingredientId)
  }

  @Test
  fun `abbreviations are still understood`() {
    val expected = linkedMapOf(
      "PAPR CZERW" to "bell_pepper", "SMIET 18%" to "sour_cream", "SMIET 30%" to "cream_30", "KURCZ FILET" to "chicken_fillet",
      "GROSZEK ZIEL MROZ 450G" to "frozen_green_peas", "MIESO MIEL WP" to "minced_meat", "SER GOUDA PL" to "hard_cheese"
    )
    for ((title, id) in expected) {
      val line = receipt(title).item(title)
      assertEquals(title, id, line.ingredientId)
      assertTrue(title, line.isSelected)
    }
  }

  @Test
  fun `what is no product of the catalog is not ticked as its neighbour`() {
    val r = receipt("Filet z dorsza", "FILET Z MORSZCZUKA", "Cebula prażona", "Płatki kukurydziane", "Mleko czekoladowe")
    assertEquals(emptyList<String>(), r.items.filter { it.isSelected }.map { "${it.rawLine} -> ${it.ingredientId}" })
    assertEquals(ReceiptSkipReason.NON_FOOD, receipt("Woda utleniona").skippedItems.single().skipReason)
    assertEquals(ReceiptSkipReason.ALCOHOL, receipt("Wino biale 0,75l").skippedItems.single().skipReason)
  }

  @Test
  fun `the tax and payment lines at the foot are no products`() {
    val r = PolishReceiptParser.parseReceipt(
      """
      PARAGON FISKALNY
      Mleko UHT 1 x3,99 3,99C
      Opak. zwrotne PET 1 x0,50 0,50C
      SPRZED. OPOD. PTU C 3,99
      Kwota C 05,00% 0,19
      SUMA PLN 3,99
      Płatność kartą 3,99
      Karta VISA 3,99
      """.trimIndent(),
      catalog
    )
    assertEquals(listOf("milk"), r.items.map { it.ingredientId })
  }
}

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
  fun `a Netto receipt is told from the word netto on others`() {
    val r = parse(
      """
      NETTO SP. Z O.O.
      MOTANIEC 30, 73-108 KOBYLANKA
      PARAGON FISKALNY
      MLEKO UHT 3,2% 1L   1 * 3,49  3,49 C
      MASLO EXTRA 200G    1 * 7,49  7,49 C
      SUMA PLN 10,98
      """
    )
    assertEquals("netto", r.detectedStoreId)
    assertEquals(listOf("milk", "butter"), r.items.map { it.ingredientId })
    assertEquals("netto", PolishReceiptParser.detectStoreFromReceipt("Netto\nul. Morska 12\nPARAGON FISKALNY"))
    assertEquals("netto", PolishReceiptParser.detectStoreFromReceipt("NETTO INDYGO Sp. z o.o."))
    for (other in listOf("WARTOSC NETTO 9,99\nVAT 23%", "SPRZEDAZ NETTO + PODATEK", "KAWA 500 G NETTO SPECJAL")) {
      assertEquals(other, null, PolishReceiptParser.detectStoreFromReceipt(other))
    }
    assertEquals("lidl", PolishReceiptParser.detectStoreFromReceipt("LIDL SP. Z O.O. SP. K.\nRAZEM NETTO 8,12"))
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

  /**
   * The user's first real phone scan of a Moja Biedronka screen. Two packs of the same product are
   * printed as two "1.0 x" rows, the pack sizes wrap at 16 characters and come back from ML Kit with
   * "0" read as "O" and "kg" split into "k g", and Polish diacritics are read as the nearest Latin
   * shape ("ą" as "q"/"g", "ł" as "t") with spaces dropped into the middle of words.
   */
  @Test
  fun `real user screenshot 1 receipt groups duplicates and fixes pomidor sliwk and OCR maka`() {
    val text = """
      NON-FISCAL RECEIPT
      Tost Maślany C 1.0 x 3,99 3,99C
      500g
      Tost Maślany C 1.0 x 3,99 3,99C
      500g
      Pomi dor śliwk C 1.0 x 8,99 8,99C
      500g
      MqkaT450PlonNat1 C 1.0 x 1,79 1,79C
      kg
      Discount -0,30
      1.49C
      MgkaT450Pl onNat1 C 1.0 x 1,79 1,79C
      k g
      Discount -0,30
      1.49C
      Kakao Decomor A 1.0 x 12,99 12,99A
      150g
      Discount -3,00
      9.99A
      SalataBaby4szt0 C 1.0 x 7,99 7,99C
      pak
      MajonezWinary50 B 1.0 x 10,99 10,99B
      0ml
      Cukier Puder B 1.0 x 2,49 2,49B
      500g
      Cukier Biały 1kg B 1.0 x 1,99 1,99B
      Cukier Biały 1kg B 1.0 x 1,99 1,99B
      SosBasilBarilla B 1.0 x 9,49 9,49B
      400 g
    """
    parse(text) // warm up the regexes, as on a device that already scanned once
    val t0 = System.nanoTime()
    val r = parse(text)
    val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0

    fun item(id: String) = r.items.first { it.ingredientId == id }

    // Two identical toast loaves are one row of two, not two rows of one
    val bread = item("bread")
    assertEquals(2.0, bread.quantity, 0.001)
    assertEquals("pcs", bread.unitCode)
    assertEquals(7.98, bread.lineTotalPln!!, 0.001)
    assertTrue(bread.isSelected)

    // "Pomi dor śliwk" is a plum *tomato*, never a plum
    val tomatoes = item("tomatoes")
    assertEquals(500.0, tomatoes.quantity, 0.001)
    assertEquals("g", tomatoes.unitCode)
    assertTrue(tomatoes.isSelected)
    assertTrue("got ${r.items.map { it.ingredientId }}", r.items.none { it.ingredientId == "plum" })

    // "MqkaT450PlonNat1" + "kg" and "MgkaT450Pl onNat1" + "k g" are the same 1 kg bag of flour
    val flour = item("flour")
    assertEquals(2000.0, flour.quantity, 0.001)
    assertEquals("g", flour.unitCode)
    assertEquals(2.98, flour.lineTotalPln!!, 0.001)
    assertTrue(flour.isSelected)

    val sugar = item("sugar")
    assertEquals(2000.0, sugar.quantity, 0.001)
    assertEquals("g", sugar.unitCode)
    assertEquals(3.98, sugar.lineTotalPln!!, 0.001)
    assertTrue(sugar.isSelected)

    // The wrapped tails still land on the quantity, noisy or not
    assertEquals(150.0, item("cocoa").quantity, 0.001)
    assertEquals(500.0, item("mayo").quantity, 0.001)
    assertEquals("ml", item("mayo").unitCode)
    assertEquals(500.0, item("powdered_sugar").quantity, 0.001)
    assertEquals(4.0, item("salad_mix").quantity, 0.001)
    assertEquals("pcs", item("salad_mix").unitCode)
    assertEquals(400.0, item("tomato_passata").quantity, 0.001)

    // 12 printed rows, 9 products
    assertEquals("got ${r.items.map { "${it.ingredientId}=${it.quantity}" }}", 9, r.items.size)
    assertTrue("Parsing took $elapsedMs ms, expected under 200 ms", elapsedMs < 200.0)
  }

  /**
   * The user's second real phone scan: Biedronka's 16-character column shortens "Makaron" to "Mak"
   * and "Masło Extra Mleczna Dolina" to "MasłExtraMlDol", a weighed "Filet" is chicken breast, and
   * the wrapped "g" of "Ryż Biały Długoziarnisty 1kg" lands on its own line.
   */
  @Test
  fun `real user screenshot 2 receipt fixes MakSpagPastani MastExtraMlDol Filet and RyzBiatyDlugo1k`() {
    val r = parse(
      """
      NON-FISCAL RECEIPT
      MakSpagPastani50 C 1.0 x 2,00 2,00C
      Og
      MastExtraMl Dol20 C 1.0 x 3,49 3,49C
      Og
      MastExtraMl Dol20 C 1.0 x 3,49 3,49C
      Og
      Filet C 1.71 x 24,90 42,58C
      Discount -20,25
      22.33C
      RyżBiatyDł ugo1k C 1.0 x 2,59 2,59C
      g
      RyżBiatyDł ugo1k C 1.0 x 2,59 2,59C
      g
      """
    )
    fun item(id: String) = r.items.first { it.ingredientId == id }

    // "Mak" is short for "Makaron", not the poppy seed
    val pasta = item("pasta")
    assertEquals(500.0, pasta.quantity, 0.001)
    assertEquals("g", pasta.unitCode)
    assertTrue(pasta.isSelected)
    assertTrue("got ${r.items.map { it.ingredientId }}", r.items.none { it.ingredientId == "poppy_seeds" })

    val butter = item("butter")
    assertEquals(400.0, butter.quantity, 0.001)
    assertEquals("g", butter.unitCode)
    assertEquals(6.98, butter.lineTotalPln!!, 0.001)
    assertTrue(butter.isSelected)

    // A weighed, unqualified "Filet" is chicken breast on every Polish meat counter
    val filet = item("chicken_fillet")
    assertEquals(1710.0, filet.quantity, 0.001)
    assertEquals("g", filet.unitCode)
    assertEquals(22.33, filet.lineTotalPln!!, 0.001)
    assertTrue(filet.isSelected)

    val rice = item("rice")
    assertEquals(2000.0, rice.quantity, 0.001)
    assertEquals("g", rice.unitCode)
    assertEquals(5.18, rice.lineTotalPln!!, 0.001)
    assertTrue(rice.isSelected)

    assertEquals("got ${r.items.map { "${it.ingredientId}=${it.quantity}" }}", 4, r.items.size)
  }

  @Test
  fun `wrapped pack suffixes survive ML Kit noise`() {
    assertEquals("0g", PolishReceiptParser.normalizeWrappedSuffix("Og"))
    assertEquals("00g", PolishReceiptParser.normalizeWrappedSuffix("O0g"))
    assertEquals("0ml", PolishReceiptParser.normalizeWrappedSuffix("Oml"))
    assertEquals("0,5l", PolishReceiptParser.normalizeWrappedSuffix("O,5l"))
    assertEquals("kg", PolishReceiptParser.normalizeWrappedSuffix("k g"))
    assertEquals("ml", PolishReceiptParser.normalizeWrappedSuffix("m l"))
    assertEquals("opak", PolishReceiptParser.normalizeWrappedSuffix("o pak"))
    assertEquals("500g", PolishReceiptParser.normalizeWrappedSuffix("500g"))
    assertEquals("400g", PolishReceiptParser.normalizeWrappedSuffix("400 g"))
    assertEquals("pak", PolishReceiptParser.normalizeWrappedSuffix("pak"))
    // Ordinary words are not pack sizes
    assertNull(PolishReceiptParser.normalizeWrappedSuffix("Chleb"))
    assertNull(PolishReceiptParser.normalizeWrappedSuffix("Mleko"))
    assertNull(PolishReceiptParser.normalizeWrappedSuffix("Discount"))
    assertNull(PolishReceiptParser.normalizeWrappedSuffix(""))
  }

  @Test
  fun `ML Kit misreadings of Polish letters are repaired before matching`() {
    fun key(raw: String) = PolishReceiptParser.normalizeReceiptKey(raw)
    assertEquals("pomidor sliwk", key("Pomi dor śliwk"))
    assertEquals("maka t450 plon nat", key("MqkaT450PlonNat1kg"))
    assertEquals("maka t450 plon nat", key("MgkaT450Pl onNat1kg"))
    assertEquals("ryz bialy dlugo", key("RyżBiatyDł ugo1kg"))
    assertTrue(key("MastExtraMl Dol200g").startsWith("maslo extra mldol"))
    assertEquals("tost maslany", key("Tost Mastany"))
    assertEquals("kielbasa slaska", key("Kietbasa Slqska"))
    // Plain words keep their shape
    assertEquals("ser gouda pl", key("SER GOUDA PL"))
    assertEquals("SER GOUDA PL", PolishReceiptParser.normalizeOcrLine("SER GOUDA PL"))
  }

  @Test
  fun `every receipt abbreviation rule points to a valid SeedCatalog ingredient`() {
    val known = catalog.map { it.id }.toSet()
    val unknown = PolishReceiptParser.abbreviationRuleIngredientIds().filter { it !in known }
    assertEquals("rules point at missing ingredients: $unknown", emptyList<String>(), unknown)
  }

  @Test
  fun `polish POS abbreviations across the big five chains resolve to the right ingredient`() {
    val expected = linkedMapOf(
      // Fillets: the specific fish and bird win over the weighed "Filet" fallback
      "Filet z łososia 400g" to "salmon_fish",
      "Filet z indyka 500g" to "turkey_breast_fillet",
      "Filet z mintaja mrożony" to "pollock_fillet",
      "Filet KrMięs 1kg" to "chicken_fillet",
      "Fil kurcz Pikok" to "chicken_fillet",
      "Filet śledziowy w oleju" to "herring_fish",
      // Mak / Makaron
      "Mak niebieski 200g" to "poppy_seeds",
      "MakPennePastani500g" to "pasta",
      "Combino Spaghetti 500g" to "pasta",
      // Produce head nouns
      "Śliwki węgierki luz" to "plum",
      "Pomidor śliwkowy 500g" to "tomatoes",
      "Pomidorki koktajlowe 250g" to "cherry_tomatoes",
      "Baklazan szt" to "eggplant_vegetable",
      "Batat luz" to "sweet_potato",
      "Seler naciowy szt" to "celery_stalk",
      "Seler korzeniowy luz" to "celeriac",
      "Pietruszka korzeń luz" to "parsley_root",
      "Por szt" to "leek_vegetable",
      "Limonka szt" to "lime",
      "Grejpfrut czerwony luz" to "grapefruit_fruit",
      // Dairy
      "MasłExtraMlDol 200g" to "butter",
      "Masło klarowane 500g" to "clarified_butter",
      "Mleko bez laktozy UHT 1L" to "lactose_free_milk",
      "Ser sałatkowy Pilos 270g" to "feta_cheese",
      "Parmezan Grana Padano 100g" to "parmesan",
      "Serek śmietankowy Almette" to "cream_cheese",
      "Ser topiony Hochland plastry" to "processed_cheese",
      "Mascarpone 250g" to "mascarpone",
      // Meat counter
      "Pałki z kurczaka KrMięs" to "chicken_drumsticks",
      "Udka z kurczaka świeże" to "chicken_thighs",
      "Skrzydełka z kurczaka" to "chicken_wings",
      "Wątróbka drobiowa 400g" to "chicken_liver",
      "Mielone z indyka 500g" to "minced_turkey",
      "Żeberka wieprzowe surowe" to "pork_ribs",
      "Polędwiczka wieprzowa" to "pork_tenderloin",
      "Rostbef wołowy" to "beef_meat",
      "Łopatka wieprzowa" to "pork_shoulder",
      // Pantry & jars
      "Sos czosnkowy Kania 300g" to "garlic_sauce",
      "Sos sojowy Kikkoman" to "soy_sauce",
      "Sos BBQ Roleski" to "bbq_sauce",
      "Pesto alla Genovese 190g" to "pesto",
      "Pomidory krojone 400g" to "canned_tomatoes",
      "Groszek konserwowy 400g" to "canned_green_peas",
      "Ciecierzyca konserwowa" to "chickpeas",
      "Oliwki zielone bez pestek" to "olives",
      "Ogórki kiszone 900g" to "pickles",
      "Kapusta kiszona 500g" to "sauerkraut",
      "Hummus klasyczny 200g" to "hummus",
      "Syrop klonowy 250ml" to "maple_syrup",
      "Cukier trzcinowy 500g" to "cane_sugar",
      "Cukier wanilinowy 32g" to "vanilla_sugar",
      "Proszek do pieczenia 30g" to "baking_powder",
      "Soda oczyszczona 70g" to "baking_soda",
      "Drożdże suszone 7g" to "dry_yeast",
      "Drożdże świeże 100g" to "fresh_yeast",
      "Kwasek cytrynowy 20g" to "citric_acid",
      "Żelatyna wieprzowa 50g" to "gelatin",
      "Mąka ziemniaczana 500g" to "potato_starch",
      "Kasza jęczmienna wiejska" to "pearl_barley",
      "Kasza jaglana 400g" to "millet_groats",
      "Kasza manna 500g" to "semolina",
      "Kuskus 400g" to "couscous",
      "Bulgur 400g" to "bulgur",
      "Frytki proste mrożone 750g" to "frozen_fries",
      "Masło orzechowe 350g" to "peanut_butter"
    )
    val wrong = expected.entries.mapNotNull { (title, id) ->
      val got = PolishReceiptParser.matchProductToCatalog(title, catalog).canonical?.id
      if (got == id) null else "$title -> $got (expected $id)"
    }
    assertEquals(emptyList<String>(), wrong)
  }

  @Test
  fun `duplicate rows merge but different products of the same ingredient stay apart`() {
    val loaves = PolishReceiptParser.parseReceipt(
      """
      PARAGON FISKALNY
      CHLEB PSZENNY 500G   1 * 4,99  4,99 C
      CHLEB ZYTNI 500G     1 * 5,49  5,49 C
      BAGIETKA PSZENNA     1 * 2,99  2,99 C
      SUMA PLN 13,47
      """.trimIndent(),
      catalog
    )
    assertEquals(3, loaves.items.size)

    val merged = PolishReceiptParser.parseReceipt(
      """
      PARAGON FISKALNY
      CHLEB PSZENNY 500G   1 * 4,99  4,99 C
      CHLEB PSZENNY 500G   1 * 4,99  4,99 C
      SUMA PLN 9,98
      """.trimIndent(),
      catalog
    )
    val one = merged.items.single()
    assertEquals(2.0, one.quantity, 0.001)
    assertEquals(9.98, one.lineTotalPln!!, 0.001)
    assertTrue(one.rawLine, one.rawLine.startsWith("2×"))
  }

  @Test
  fun `a row that lost its wrapped pack size takes it from its twin`() {
    // Only the first row's "150g" tail survived the photo; both are the same tin of cocoa.
    val r = parse(
      """
      NON-FISCAL RECEIPT
      Kakao Decomor A 1.0 x 12,99 12,99A
      150g
      Kakao Decomor A 1.0 x 12,99 12,99A
      """
    )
    val cocoa = r.items.single()
    assertEquals("cocoa", cocoa.ingredientId)
    assertEquals(300.0, cocoa.quantity, 0.001)
    assertEquals("g", cocoa.unitCode)
    assertEquals(25.98, cocoa.lineTotalPln!!, 0.001)
  }

  @Test
  fun `a cut 16-character pack size is read from the catalog pack`() {
    val r = parse(
      """
      NON-FISCAL RECEIPT
      MakSpagPastani50 C 1.0 x 2,00 2,00C
      MastExtraMl Dol20 C 1.0 x 3,49 3,49C
      MgkaT450Pl onNat1 C 1.0 x 1,79 1,79C
      SER GOUDA PLASTRY C 1.0 x 5,99 5,99C
      """
    )
    fun item(id: String) = r.items.first { it.ingredientId == id }
    assertEquals(500.0, item("pasta").quantity, 0.001)
    assertEquals(200.0, item("butter").quantity, 0.001)
    assertEquals(1000.0, item("flour").quantity, 0.001)
    // A name without trailing truncated digits never gains an invented weight
    val cheese = item("hard_cheese")
    assertEquals(1.0, cheese.quantity, 0.001)
    assertEquals("pcs", cheese.unitCode)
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

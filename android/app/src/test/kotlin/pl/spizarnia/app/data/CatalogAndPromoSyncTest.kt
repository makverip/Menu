package pl.spizarnia.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.PromoMechanicType
import pl.spizarnia.app.model.StorePromo

class CatalogAndPromoSyncTest {

  @Test
  fun `catalog has at least 450 unique canonical ingredients`() {
    assertTrue(
      "Expected SeedCatalog.ingredients.size >= 450, got ${SeedCatalog.ingredients.size}",
      SeedCatalog.ingredients.size >= 450
    )
  }

  @Test
  fun `catalog has zero duplicate ingredient ids`() {
    val ids = SeedCatalog.ingredients.map { it.id }
    val duplicates = ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    assertTrue("Duplicate ingredient ids found: $duplicates", duplicates.isEmpty())
  }

  @Test
  fun `every catalog ingredient resolves its own picture key`() {
    for (c in SeedCatalog.ingredients) {
      assertEquals(c.id, ProductVisuals.resolveKey(c.id, c.namePl, c.nameUk, c.aisle))
    }
  }

  private val sync = LiveCatalogSync()

  private fun promoJson(extra: String): kotlinx.serialization.json.JsonObject =
    Json.parseToJsonElement(
      """
      {
        "id": "pr_test",
        "storeId": "biedronka",
        "ingredientId": "milk",
        "productTitlePl": "Mleko UHT 3,2% 1 l",
        "productTitleUk": "Молоко 3,2% 1 л",
        "packQty": 1000,
        "packUnitCode": "ml",
        "promoPrice": 1.99,
        "regularPrice": 3.99,
        "discountPercent": 50,
        "validLabel": "Z kartą Moja Biedronka",
        "imageUrl": "",
        $extra
      }
      """.trimIndent()
    ).jsonObject

  // ── Umbrella promo deduplication ────────────────────────────────────────────────────────────

  private fun oilVariant(id: String, titlePl: String, titleUk: String, imageUrl: String) = StorePromo(
    id = id,
    storeId = "biedronka",
    ingredientId = "oil",
    productTitlePl = titlePl,
    productTitleUk = titleUk,
    packQty = 1000.0,
    packUnitCode = "ml",
    promoPrice = 0.0,
    regularPrice = 0.0,
    discountPercent = 0,
    validLabel = "Do 10.12",
    imageUrl = imageUrl,
    mechanicType = PromoMechanicType.SECOND_PERCENT_OFF,
    minBuyQty = 2,
    secondDiscountPercent = 90,
    promoBadgePl = "Drugi za 1 zł",
    promoBadgeUk = "Другий за 1 zł"
  )

  /**
   * Blix indexes every flavour printed inside the one "WSZYSTKIE OLEJE WYBORNY, 1 L — DRUGI ZA 1 ZŁ"
   * box as its own offer row, across two pages of active leaflets — hence two cutouts for four rows.
   */
  private val cutoutA = "https://imgproxy.blix.pl/product_occurrence//8e1f-aaa.jpg?size=400"
  private val cutoutB = "https://imgproxy.blix.pl/product_occurrence//7d2c-bbb.jpg"
  private val wybornyRows = listOf(
    oilVariant("w1", "Olej rzepakowy Wyborny z oliwą z oliwek 1 l", "Олія · Olej rzepakowy Wyborny z oliwą", cutoutA),
    oilVariant("w2", "Olej rzepakowy Wyborny z pestek winogron 1 l", "Олія · Olej rzepakowy Wyborny z pestek", "$cutoutA&bucket=2000"),
    oilVariant("w3", "Olej rzepakowy z oliwą z oliwek 5% 1 l", "Олія · Olej rzepakowy z oliwą z oliwek", cutoutB),
    oilVariant("w4", "Olej rzepakowy z pestek winogron 1 l", "Олія · Olej rzepakowy z pestek winogron", cutoutB)
  )

  @Test
  fun `the four Olej rzepakowy Wyborny variants collapse into one promo card`() {
    val deduped = LiveCatalogSync.deduplicateUmbrellaPromos(wybornyRows)
    assertEquals(1, deduped.size)
    val promo = deduped.first()
    assertEquals("Olej rzepakowy 1 l", promo.productTitlePl)
    assertEquals("Олія · Olej rzepakowy 1 l", promo.productTitleUk)
    assertEquals("oil", promo.ingredientId)
    assertEquals(PromoMechanicType.SECOND_PERCENT_OFF, promo.mechanicType)
    assertEquals(90, promo.secondDiscountPercent)
    assertEquals(2, promo.minBuyQty)
  }

  @Test
  fun `genuinely different promos survive deduplication`() {
    val others = listOf(
      StorePromo("kuj", "biedronka", "oil", "Olej Kujawski rzepakowy 1 l", "Олія · Olej Kujawski", 1000.0, "ml", 6.99, 9.89, 29, "Do 10.12", "https://www.themealdb.com/images/ingredients/Olive%20Oil.png"),
      // the same generic TheMealDB fallback icon must never merge two different products
      StorePromo("milk", "biedronka", "milk", "Mleko UHT 3,2% Łaciate 1 l", "Молоко · Łaciate", 1000.0, "ml", 3.49, 3.99, 12, "Do 10.12", "https://www.themealdb.com/images/ingredients/Milk.png"),
      StorePromo("butter", "biedronka", "butter", "Masło Ekstra Mlekovita 200 g", "Масло · Mlekovita", 200.0, "g", 4.99, 7.49, 33, "Do 10.12", "https://www.themealdb.com/images/ingredients/Milk.png")
    )
    val deduped = LiveCatalogSync.deduplicateUmbrellaPromos(wybornyRows + others)
    assertEquals(4, deduped.size)
    assertEquals(listOf("w1", "kuj", "milk", "butter"), deduped.map { it.id })
  }

  @Test
  fun `the same leaflet cutout in two different stores is never merged`() {
    val deduped = LiveCatalogSync.deduplicateUmbrellaPromos(
      listOf(wybornyRows[0], wybornyRows[0].copy(id = "w1b", storeId = "lidl"))
    )
    assertEquals(2, deduped.size)
  }

  @Test
  fun `the representative of a collapsed group is the priced, deepest-discount entry`() {
    // Both rows are the same leaflet crop, so they group even though only one carries a price.
    val unpriced = oilVariant("u", "Olej rzepakowy Wyborny z oliwą z oliwek 1 l", "Олія · x", cutoutA)
    val priced = unpriced.copy(id = "p", productTitlePl = "Olej rzepakowy Wyborny z pestek winogron 1 l", promoPrice = 7.99, discountPercent = 25)
    val deduped = LiveCatalogSync.deduplicateUmbrellaPromos(listOf(unpriced, priced))
    assertEquals(1, deduped.size)
    assertEquals("p", deduped.first().id)
    assertEquals(7.99, deduped.first().promoPrice, 0.001)
    assertEquals("Olej rzepakowy Wyborny 1 l", deduped.first().productTitlePl)
  }

  @Test
  fun `deduplicateUmbrellaPromos is a no-op on short inputs`() {
    assertTrue(LiveCatalogSync.deduplicateUmbrellaPromos(emptyList()).isEmpty())
    assertEquals(1, LiveCatalogSync.deduplicateUmbrellaPromos(listOf(wybornyRows[0])).size)
  }

  /**
   * A "Cena w gazetce" row of the live Biedronka feed of 9 Dec 2026: no price, no multi-buy, its
   * own crop. Blix lists the "WSZYSTKIE OLEJE WYBORNY — DRUGI ZA 1 ZŁ" box as a header row plus one
   * such row per flavour.
   */
  private fun blindRow(
    id: String,
    titlePl: String,
    ingredientId: String,
    crop: String,
    validLabel: String = "Do 06.12",
    storeId: String = "biedronka",
    promoPrice: Double = 0.0
  ) = StorePromo(
    id, storeId, ingredientId, titlePl, titlePl, 1.0, "pcs", promoPrice, promoPrice, 0, validLabel,
    "https://imgproxy.blix.pl/product_occurrence//$crop.jpg"
  )

  @Test
  fun `a box header row and its flavours, each with its own crop, collapse into one card`() {
    val deduped = LiveCatalogSync.deduplicateUmbrellaPromos(
      listOf(
        blindRow("h", "Oleje Wyborny", "", "01084b95"),
        blindRow("a", "Olej rzepakowy z oliwą z oliwek 5% Wyborny", "oil", "dc2ca131"),
        blindRow("b", "Olej słonecznikowy Wyborny", "oil", "d8f3c281"),
        blindRow("c", "Olej rzepakowy z pestek winogron Wyborny", "oil", "99f6b938"),
        blindRow("d", "Olej rzepakowy Wyborny z pestek winogron", "oil", "28304480")
      )
    )
    assertEquals(1, deduped.size)
    assertEquals("Oleje Wyborny", deduped.first().productTitlePl)
    // the header row maps to no ingredient; the card stays linked to dishes through a variant
    assertEquals("oil", deduped.first().ingredientId)
  }

  @Test
  fun `the same title words in another order are one offer`() {
    val deduped = LiveCatalogSync.deduplicateUmbrellaPromos(
      listOf(
        blindRow("x", "Ciasto Cytryniak Oskroba", "", "f74a902a", validLabel = "Do 09.12"),
        blindRow("y", "Ciasto Oskroba Cytryniak", "", "a46e363a", validLabel = "Do 10.12")
      )
    )
    assertEquals(1, deduped.size)
  }

  @Test
  fun `unpriced look-alikes of different brands stay apart, even next to a box header`() {
    val deduped = LiveCatalogSync.deduplicateUmbrellaPromos(
      listOf(
        blindRow("j1", "Kawa ziarnista Krönung Jacobs", "coffee", "j1"),
        blindRow("j2", "Kawa ziarnista Café Crema Jacobs", "coffee", "j2"),
        blindRow("d1", "Kawa ziarnista Home Barista Caffe Crema Forte Dallmayr", "coffee", "d1"),
        blindRow("n1", "Kawa rozpuszczalna Classic Nescafé", "", "n1"),
        // "d'Or" is too short to count, so this header's brand is just "cafe" — still not Jacobs' "Café Crema"
        blindRow("c0", "Kawy rozpuszczalne Cafe d'Or", "", "c0"),
        blindRow("c1", "Kawa mielona Parana Cafe d'Or", "coffee", "c1")
      )
    )
    assertEquals(listOf("j1", "d1", "n1", "c1"), deduped.map { it.id })
  }

  @Test
  fun `a priced deal needs no brand match - the signature itself is the evidence`() {
    val deduped = LiveCatalogSync.deduplicateUmbrellaPromos(
      listOf(
        blindRow("m1", "Czekoladki Merci klasyczne", "milk_chocolate", "m1", promoPrice = 15.89),
        blindRow("m2", "Czekoladki Merci świąteczne", "milk_chocolate", "m2", promoPrice = 15.89)
      )
    )
    assertEquals(1, deduped.size)
  }

  @Test
  fun `a header only claims variants of its own store and leaflet run`() {
    val deduped = LiveCatalogSync.deduplicateUmbrellaPromos(
      listOf(
        blindRow("h", "Oleje Wyborny", "", "h", validLabel = "Do 13.12"),
        blindRow("v", "Olej słonecznikowy Wyborny", "oil", "v"),
        blindRow("l", "Olej słonecznikowy Wyborny", "oil", "l", validLabel = "Do 13.12", storeId = "lidl")
      )
    )
    assertEquals(3, deduped.size)
  }

  @Test
  fun `a Do dd-mm deal runs to the end of its last day, across the new year too`() {
    val today = LocalDate.of(2026, 12, 9)
    assertTrue(LiveCatalogSync.isExpiredLabel("Do 06.12", today))
    assertTrue(LiveCatalogSync.isExpiredLabel("Do 08.12", today))
    assertFalse(LiveCatalogSync.isExpiredLabel("Do 09.12", today))
    assertFalse(LiveCatalogSync.isExpiredLabel("Do 16.12", today))
    assertTrue(LiveCatalogSync.isExpiredLabel("Do 31.12", LocalDate.of(2027, 1, 2)))
    assertFalse(LiveCatalogSync.isExpiredLabel("Do 05.01", LocalDate.of(2026, 12, 28)))
    for (label in listOf("Skarbonka", "Od 11.12", "Gazetka tygodnia", "", "Do 31.02")) {
      assertFalse(label, LiveCatalogSync.isExpiredLabel(label, today))
    }
  }

  // ── Curated Auchan leaflet defaults ─────────────────────────────────────────────────────────

  @Test
  fun `Auchan ships the full December leaflet, not a handful of pantry items`() {
    val auchan = SeedCatalog.defaultPromos.filter { it.storeId == "auchan" }
    assertEquals(22, auchan.size)
    val catalogIds = SeedCatalog.ingredients.mapTo(HashSet()) { it.id }
    for (promo in auchan) {
      assertTrue("${promo.id} has no ingredient id", promo.ingredientId.isNotBlank())
      assertTrue("${promo.ingredientId} is not a catalog ingredient", promo.ingredientId in catalogIds)
      assertTrue("${promo.id} has no photo", promo.imageUrl.startsWith("https://"))
      assertTrue("${promo.id} has no price", promo.promoPrice > 0.0)
      assertTrue("${promo.id} is not cheaper than its regular price", promo.regularPrice > promo.promoPrice)
    }
    assertEquals(22, auchan.map { it.id }.distinct().size)
    // Deduplication must not swallow any of them: 22 genuinely different products
    assertEquals(22, LiveCatalogSync.deduplicateUmbrellaPromos(auchan).size)
  }

  @Test
  fun `the curated Auchan deals carry their real v3 mechanics`() {
    val byId = SeedCatalog.defaultPromos.associateBy { it.id }

    val cream = requireNotNull(byId["pr_auch_cream"])
    assertEquals(PromoMechanicType.SECOND_PERCENT_OFF, cream.mechanicType)
    assertEquals(60, cream.secondDiscountPercent)
    assertEquals(2, cream.minBuyQty)
    assertEquals(3.13, cream.promoPrice, 0.001)

    val tomatoes = requireNotNull(byId["pr_auch_tomatoes"])
    assertEquals(PromoMechanicType.MULTI_BUY_PRICE, tomatoes.mechanicType)
    assertEquals(2, tomatoes.minBuyQty)

    val apples = requireNotNull(byId["pr_auch_apples"])
    assertEquals(PromoMechanicType.SINGLE_DISCOUNT, apples.mechanicType)
    assertEquals(48, apples.discountPercent)
    assertEquals(1000.0, apples.packQty, 0.001)

    val laundry = requireNotNull(byId["pr_auch_laundry"])
    assertEquals("Skarbonka", laundry.loyaltyCard)
    assertEquals("Skarbonka", laundry.validLabel)
  }

  @Test
  fun `v3 feed decodes BUY_X_GET_Y_FREE promos`() {
    val obj = promoJson(
      """
      "mechanicType": "BUY_X_GET_Y_FREE",
      "minBuyQty": 4,
      "freeQty": 2,
      "promoBadgePl": "2+2 GRATIS",
      "promoBadgeUk": "2+2 БЕЗКОШТОВНО",
      "loyaltyCard": "Moja Biedronka",
      "limitLabel": "Limit dzienny 6 szt."
      """.trimIndent()
    )
    val promo = sync.parseServerPromo(obj)
    requireNotNull(promo)
    assertEquals(PromoMechanicType.BUY_X_GET_Y_FREE, promo.mechanicType)
    assertEquals(4, promo.minBuyQty)
    assertEquals(2, promo.freeQty)
    assertEquals("2+2 GRATIS", promo.promoBadgePl)
    assertEquals("Moja Biedronka", promo.loyaltyCard)
    assertEquals("Limit dzienny 6 szt.", promo.limitLabel)
    assertTrue(promo.isMultiBuy)
  }

  @Test
  fun `a server feed without boxes or pages does not replace reading the leaflets`() {
    fun feed(size: Int, box: String, page: String) = List(size) { i ->
      requireNotNull(
        sync.parseServerPromo(
          promoJson(""""productTitlePl": "Ser $i", "leafletBox": "$box", "leafletPage": "$page"""")
        )
      )
    }
    assertFalse(sync.isFullFeed(feed(40, box = "", page = "")))
    assertFalse(sync.isFullFeed(feed(40, box = "1/2/0-0-1-1", page = "")))
    assertFalse(sync.isFullFeed(feed(5, box = "1/2/0-0-1-1", page = "https://imgproxy.blix.pl/p.jpg")))
    assertTrue(sync.isFullFeed(feed(40, box = "1/2/0-0-1-1", page = "https://imgproxy.blix.pl/p.jpg")))
  }

  @Test
  fun `v3 feed decodes SECOND_PERCENT_OFF promos`() {
    val obj = Json.parseToJsonElement(
      """
      {
        "id": "pr_test_second_off",
        "storeId": "biedronka",
        "ingredientId": "sausage",
        "productTitlePl": "Parówki drobiowe Berlinki 300 g",
        "productTitleUk": "Сосиски Berlinki 300 г",
        "packQty": 300,
        "packUnitCode": "g",
        "promoPrice": 4.54,
        "regularPrice": 6.99,
        "discountPercent": 0,
        "validLabel": "Drugi -70%",
        "imageUrl": "",
        "mechanicType": "SECOND_PERCENT_OFF",
        "minBuyQty": 2,
        "secondDiscountPercent": 70,
        "promoBadgePl": "Drugi -70%",
        "promoBadgeUk": "Другий -70%"
      }
      """.trimIndent()
    ).jsonObject
    val promo = sync.parseServerPromo(obj)
    requireNotNull(promo)
    assertEquals(PromoMechanicType.SECOND_PERCENT_OFF, promo.mechanicType)
    assertEquals(2, promo.minBuyQty)
    assertEquals(70, promo.secondDiscountPercent)
    assertEquals(35, promo.effectiveDiscountPercent)
  }

  @Test
  fun `v3 feed decodes MULTI_BUY_PRICE promos`() {
    val obj = promoJson(
      """
      "mechanicType": "MULTI_BUY_PRICE",
      "minBuyQty": 2,
      "promoBadgePl": "Przy zakupie 2 szt.",
      "promoBadgeUk": "При купівлі 2 шт"
      """.trimIndent()
    )
    val promo = sync.parseServerPromo(obj)
    requireNotNull(promo)
    assertEquals(PromoMechanicType.MULTI_BUY_PRICE, promo.mechanicType)
    assertEquals(2, promo.minBuyQty)
    assertTrue(promo.isMultiBuy)
  }

  @Test
  fun `v3 feed links blank ingredientId against expanded catalog rules`() {
    val obj = Json.parseToJsonElement(
      """
      {
        "id": "pr_test_buns",
        "storeId": "lidl",
        "ingredientId": "",
        "productTitlePl": "Bułki do burgerów pszenne 4 szt.",
        "productTitleUk": "Булочки для бургерів 4 шт",
        "packQty": 4,
        "packUnitCode": "pcs",
        "promoPrice": 4.99,
        "regularPrice": 6.99,
        "discountPercent": 29,
        "validLabel": "Gazetka tygodnia",
        "imageUrl": ""
      }
      """.trimIndent()
    ).jsonObject
    val promo = sync.parseServerPromo(obj)
    requireNotNull(promo)
    assertEquals("burger_buns", promo.ingredientId)
  }

  @Test
  fun `multi-buy title hints are parsed from leaflet offer names`() {
    val buyXGetY = sync.parseMultiBuyHints("Mleko UHT Łaciate 1 l 2+2 gratis")
    requireNotNull(buyXGetY)
    assertEquals(PromoMechanicType.BUY_X_GET_Y_FREE, buyXGetY.mechanicType)
    assertEquals(4, buyXGetY.minBuyQty)
    assertEquals(2, buyXGetY.freeQty)

    val secondOff = sync.parseMultiBuyHints("Parówki drobiowe Berlinki 300 g drugi produkt 70% taniej")
    requireNotNull(secondOff)
    assertEquals(PromoMechanicType.SECOND_PERCENT_OFF, secondOff.mechanicType)
    assertEquals(70, secondOff.secondDiscountPercent)

    val multiBuy = sync.parseMultiBuyHints("Masło Ekstra 200 g przy zakupie 2 szt.")
    requireNotNull(multiBuy)
    assertEquals(PromoMechanicType.MULTI_BUY_PRICE, multiBuy.mechanicType)
    assertEquals(2, multiBuy.minBuyQty)

    assertNull(sync.parseMultiBuyHints("Jogurt naturalny Bakoma 400 g"))
  }

  @Test
  fun `raw meat is read per kilogram while its deli namesakes are not meat at all`() {
    val schab = sync.resolveOffer("Schab wieprzowy bez kości pakowany próżniowo Kraina Mięs", 9.99)
    assertEquals("pork_loin", schab.ingredientId)
    assertEquals(1000.0, schab.packQty, 0.001)
    assertEquals("g", schab.unitCode)

    val fillet = sync.resolveOffer("Filet z piersi kurczaka świeży", 24.99)
    assertEquals("chicken_fillet", fillet.ingredientId)
    assertEquals(1000.0, fillet.packQty, 0.001)

    // Deli counter products share the word but are never raw meat sold by the kilo
    assertEquals("", sync.resolveOffer("Schab pieczony na maśle", 7.49).ingredientId)
    assertEquals("", sync.resolveOffer("Schab wędzony w plastrach", 5.99).ingredientId)
  }

  @Test
  fun `whipping cream printed as smietana 30 or 36 percent is cream, not sour cream`() {
    for (name in listOf(
      "Śmietana 30% Mlekovita lub 36% Piątnica 200 g",
      "Śmietana 36 % Łaciata 500 ml",
      "Śmietana kremówka 30% Piątnica",
      "Śmietanka 30% Łaciata 200 ml"
    )) {
      assertEquals(name, "cream_30", sync.resolveOffer(name, 4.48).ingredientId)
    }
    for (name in listOf("Śmietana 18% Piątnica 330 g", "Śmietana 12% Mlekovita 400 g", "Śmietana 18% 300 g")) {
      assertEquals(name, "sour_cream", sync.resolveOffer(name, 5.49).ingredientId)
    }
  }

  @Test
  fun `loose fruit and vegetables are read per kilogram, piece produce per piece`() {
    for (name in listOf("Ziemniaki luzem", "Pomidory malinowe", "Banany", "Jabłka Szampion", "Gruszki Konferencja")) {
      val r = sync.resolveOffer(name, 4.99)
      assertEquals("$name must be priced per kilo", 1000.0, r.packQty, 0.001)
      assertEquals("$name must be weighed in grams", "g", r.unitCode)
    }
    for (name in listOf("Awokado", "Kiwi", "Ananas", "Granaty", "Brokuł", "Kalafior", "Czosnek")) {
      val r = sync.resolveOffer(name, 4.99)
      assertEquals("$name is sold by the piece", 1.0, r.packQty, 0.001)
      assertEquals("$name is sold by the piece", "pcs", r.unitCode)
    }
  }

  @Test
  fun `per-kilo and per-100g counter prices are read from the leaflet title`() {
    assertEquals(1000.0, sync.resolveOffer("Łopatka wieprzowa na wagę", 13.99).packQty, 0.001)
    assertEquals(1000.0, sync.resolveOffer("Udka z kurczaka 9,99 zł/kg", 9.99).packQty, 0.001)
    assertEquals(100.0, sync.resolveOffer("Szynka konserwowa za 100 g", 2.49).packQty, 0.001)
    // A nameless size with a counter-sized price: 3,99 zł is 100 g of ham, never a whole kilo
    val ham = sync.resolveOffer("Szynka z indyka Kraina Wędlin", 3.99)
    assertEquals("bacon_ham", ham.ingredientId)
    assertEquals(100.0, ham.packQty, 0.001)
    assertEquals("g", ham.unitCode)
  }

  @Test
  fun `berries only match fresh fruit, never the desserts named after it`() {
    assertEquals("berries", sync.resolveOffer("Truskawki świeże", 11.99).ingredientId)
    assertEquals("berries", sync.resolveOffer("Borówka amerykańska", 9.99).ingredientId)
    assertEquals("berries", sync.resolveOffer("Maliny", 12.99).ingredientId)
    for (name in listOf(
      "Serek Danio truskawkowy 140 g",
      "Lody malinowe 500 ml",
      "Budyń truskawkowy",
      "Napój truskawkowy 1 l",
      "Pierogi z truskawkami 400 g",
      "Płatki śniadaniowe z malinami",
      "Balsam do ciała malinowy",
      "Deser borówkowy"
    )) {
      assertTrue(
        "$name must not be fresh berries",
        sync.resolveOffer(name, 5.99).ingredientId != "berries"
      )
    }
  }

  @Test
  fun `pantry and bakery basics get their standard polish pack size`() {
    assertEquals("powdered_sugar", sync.resolveOffer("Cukier puder", 3.49).ingredientId)
    assertEquals(400.0, sync.resolveOffer("Cukier puder", 3.49).packQty, 0.001)
    assertEquals(1000.0, sync.resolveOffer("Cukier biały Diamant", 4.49).packQty, 0.001)
    assertEquals("cocoa", sync.resolveOffer("Kakao ciemne Decomor", 9.99).ingredientId)
    assertEquals(150.0, sync.resolveOffer("Kakao ciemne Decomor", 9.99).packQty, 0.001)
    assertEquals("mayo", sync.resolveOffer("Majonez dekoracyjny Winiary", 9.97).ingredientId)
    assertEquals(400.0, sync.resolveOffer("Majonez dekoracyjny Winiary", 9.97).packQty, 0.001)
    assertEquals("honey", sync.resolveOffer("Miód wielokwiatowy", 16.99).ingredientId)
    assertEquals("salt", sync.resolveOffer("Sól kuchenna jodowana", 2.49).ingredientId)
    assertEquals("breadcrumbs", sync.resolveOffer("Bułka tarta", 3.99).ingredientId)
    assertEquals("bread", sync.resolveOffer("Chleb baltonowski", 4.99).ingredientId)
    assertEquals("croissant", sync.resolveOffer("Croissant z kremem", 3.49).ingredientId)
    assertEquals("baguette", sync.resolveOffer("Bagietka francuska", 2.99).ingredientId)
    // "Kakao" the drink, the cake and the croissant are other products
    assertEquals("", sync.resolveOffer("Napój kakaowy 1 l", 5.99).ingredientId)
    assertEquals("", sync.resolveOffer("Rogal z kakao", 3.49).ingredientId)
    // Dishwasher salt is not food
    assertEquals("", sync.resolveOffer("Sól do zmywarki 1,5 kg", 9.99).ingredientId)
  }

  @Test
  fun `productHead drops the flavour tail but keeps the cut a product is made of`() {
    assertEquals(
      "Ser Koryciński swojski Zarzeccy",
      sync.productHead("Ser Koryciński swojski Zarzeccy: kozieradka, czosnek niedźwiedzi, pomidor, bazylia, czosnek")
    )
    assertEquals("Alpejskie Mleczko Milka", sync.productHead("Alpejskie Mleczko Milka o smaku czekoladowo-pomarańczowym"))
    assertEquals("Chleb", sync.productHead("Chleb z musztardą francuską Deluxe"))
    assertEquals("Bułka", sync.productHead("Bułka ze skyrem Lidl"))
    assertEquals("Rogalik", sync.productHead("Rogalik nadzienie malinowe"))
    assertEquals("Filet z piersi kurczaka", sync.productHead("Filet z piersi kurczaka"))
    assertEquals("Mięso mielone z łopatki", sync.productHead("Mięso mielone z łopatki"))
    assertEquals("Oliwa z oliwek extra virgin", sync.productHead("Oliwa z oliwek extra virgin"))
  }

  @Test
  fun `a cheese whose name lists its seasoning is cheese, never a tomato or garlic`() {
    val offer = "Ser Koryciński swojski Zarzeccy: kozieradka, czosnek niedźwiedzi, pomidor, bazylia, czosnek"
    val resolved = sync.resolveOffer(offer, 6.49)
    assertEquals("hard_cheese", resolved.ingredientId)
    assertNotEquals("tomatoes", resolved.ingredientId)
    assertNotEquals("garlic", resolved.ingredientId)
  }

  @Test
  fun `regional polish ripened cheeses all resolve to hard cheese`() {
    for (name in listOf(
      "Ser Podlaski Mlekovita",
      "Ser Rycki Edam",
      "Ser Liliput",
      "Ser Maasdam w plastrach",
      "Ser Radamer",
      "Ser Tylżycki",
      "Ser Dziugas",
      "Ser Bursztyn",
      "Ser Gouda w kawałku",
      "Ser żółty w plastrach"
    )) {
      assertEquals(name, "hard_cheese", sync.resolveOffer(name, 11.99).ingredientId)
    }
  }

  @Test
  fun `flavoured bakery, snacks, sweets and teas never claim the fruit or condiment they name`() {
    assertEquals("bread", sync.resolveOffer("Chleb z musztardą francuską Deluxe", 5.99).ingredientId)
    assertNotEquals("mustard", sync.resolveOffer("Chleb z musztardą francuską Deluxe", 5.99).ingredientId)

    assertNotEquals("yogurt", sync.resolveOffer("Bułka ze skyrem Lidl", 1.99).ingredientId)

    assertEquals("potato_chips_salted", sync.resolveOffer("Chipsy miód na ostro Przysnacki", 6.99).ingredientId)
    assertNotEquals("honey", sync.resolveOffer("Chipsy miód na ostro Przysnacki", 6.99).ingredientId)

    assertEquals("", sync.resolveOffer("Alpejskie Mleczko Milka o smaku czekoladowo-pomarańczowym", 9.99).ingredientId)

    assertNotEquals("banana", sync.resolveOffer("Batonik owocowy banan-jabłko-aronia Lupilu", 2.49).ingredientId)
    assertNotEquals("plum", sync.resolveOffer("Herbatka owocowo-ziołowa Herbapol Śliwka z Cynamonem", 7.99).ingredientId)
    assertNotEquals("plum", sync.resolveOffer("Śledzie ze śliwką", 7.49).ingredientId)
    assertNotEquals("garlic", sync.resolveOffer("Bagietka czosnkowa", 2.99).ingredientId)
    assertNotEquals("garlic", sync.resolveOffer("Pomidory suszone z czosnkiem Łowicz", 8.99).ingredientId)
  }

  @Test
  fun `kefir and buttermilk get their own rule, flavoured ones are left out`() {
    assertEquals("kefir", sync.resolveOffer("Kefir 2% Piątnica 400 g", 3.49).ingredientId)
    assertEquals(400.0, sync.resolveOffer("Kefir 2% Piątnica 400 g", 3.49).packQty, 0.001)
    assertEquals("kefir", sync.resolveOffer("Maślanka naturalna Mlekovita 1000 g", 3.99).ingredientId)
    assertEquals(1000.0, sync.resolveOffer("Maślanka naturalna Mlekovita 1000 g", 3.99).packQty, 0.001)
    assertNotEquals("kefir", sync.resolveOffer("Kefir truskawkowy Bakoma", 2.99).ingredientId)
    assertNotEquals("kefir", sync.resolveOffer("Kefir o smaku malinowym", 2.99).ingredientId)
  }

  @Test
  fun `plain produce and condiments still resolve once the head is extracted`() {
    assertEquals("tomatoes", sync.resolveOffer("Pomidory malinowe luzem", 8.99).ingredientId)
    assertEquals("garlic", sync.resolveOffer("Czosnek luzem", 3.49).ingredientId)
    assertEquals("orange", sync.resolveOffer("Pomarańcze luzem", 6.99).ingredientId)
    assertEquals("banana", sync.resolveOffer("Banany luzem", 6.99).ingredientId)
    assertEquals("plum", sync.resolveOffer("Śliwki węgierki", 7.99).ingredientId)
    assertEquals("mustard", sync.resolveOffer("Musztarda sarepska Roleski", 3.99).ingredientId)
    assertEquals("chicken_fillet", sync.resolveOffer("Filet z piersi kurczaka Kraina Mięs", 24.99).ingredientId)
    assertEquals("minced_meat", sync.resolveOffer("Mięso mielone z łopatki wieprzowej", 12.49).ingredientId)
  }

  // ── Discounts only from the leaflet ──────────────────────────────────────────────────────────

  private fun serverPromo(json: String): StorePromo =
    sync.parseServerPromo(Json.parseToJsonElement(json).jsonObject)!!

  @Test
  fun `a server promo that does not say where its discount came from keeps its price and loses the discount`() {
    // What the old server sent for Olej Wyborny: 12,89 zł "-18%" off a made-up 15,73 zł.
    val flat = serverPromo(
      """{"id":"live_a","storeId":"biedronka","productTitlePl":"Olej rzepakowy Wyborny 1 l","productTitleUk":"",
         "packQty":1000,"packUnitCode":"ml","promoPrice":12.89,"regularPrice":15.73,"discountPercent":18}"""
    )
    assertEquals(12.89, flat.promoPrice, 0.001)
    assertEquals(12.89, flat.regularPrice, 0.001)
    assertEquals(0, flat.discountPercent)
    assertEquals(0, flat.effectiveDiscountPercent)

    val printed = serverPromo(
      """{"id":"pr_auch_cream","storeId":"auchan","productTitlePl":"Śmietana 30% 200 g","productTitleUk":"",
         "packQty":200,"packUnitCode":"g","promoPrice":3.13,"regularPrice":4.48,"discountPercent":30,
         "discountSource":"leaflet"}"""
    )
    assertEquals(30, printed.discountPercent)
    assertEquals(4.48, printed.regularPrice, 0.001)
  }

  @Test
  fun `a 1,00 zl token price is a za 1 zl przy zakupie deal with no pack price`() {
    // Biedronka 7.12-13.12: "DRUGI ZA 1 zł" Grana Padano, 16,19 zł before the deal; Blix says 1,00 zł.
    val grana = serverPromo(
      """{"id":"live_b","storeId":"biedronka","productTitlePl":"Ser Grana Padano Gusto Bello","productTitleUk":"",
         "packQty":150,"packUnitCode":"g","promoPrice":1.0,"regularPrice":11.99,"discountPercent":90}"""
    )
    assertEquals(0.0, grana.promoPrice, 0.001)
    assertFalse(grana.hasPrice)
    assertEquals(0, grana.discountPercent)
    assertEquals("Za 1 zł przy zakupie", grana.promoBadgePl)
    assertEquals("За 1 zł при покупці", grana.promoBadgeUk)

    assertEquals("Za 1 zł przy zakupie" to "За 1 zł при покупці", LiveCatalogSync.tokenPriceBadge(100.0))
    assertEquals("Za 1 gr przy zakupie" to "За 1 gr при покупці", LiveCatalogSync.tokenPriceBadge(1.0))
    assertNull(LiveCatalogSync.tokenPriceBadge(99.0))
    assertNull(LiveCatalogSync.tokenPriceBadge(149.0))
  }

  // ── Fresh fruit and vegetables versus products that only name them ──────────────────────────

  @Test
  fun `drinks sweets and preserves are not the fresh fruit or vegetable they name`() {
    val lookalikes = listOf(
      "Sok pomidor Fortuna 100%" to "tomatoes",
      "Serek kremowy pomidory i bazylia Arla Apetina" to "tomatoes",
      "Pomidory bez skórki całe Pelati Mutti" to "tomatoes",
      "Napój gazowany 3 Cytryny Zbyszko" to "lemon",
      "Nawilżane ściereczki uniwersalne Mr Magic cytrynowy" to "lemon",
      "Jabłka prażone Rapsodia" to "apples",
      "Jabłka suszone Auchan" to "apples",
      "Babka marchewkowa z pomarańczą Gmurczyk" to "carrot",
      "Napój marchew banan jabłko Riviva" to "carrot",
      "Syrop Kiwi Herbapol" to "kiwi",
      "Cukierki Śliwka Nałęczowska" to "plum",
      "Śliwka Nałęczowska Solidarność" to "plum",
      "Pestki dyni Bakad'Or" to "pumpkin",
      "Napój owocowy białe winogrono Tymbark" to "grapes"
    )
    for ((title, fresh) in lookalikes) {
      assertNotEquals(title, fresh, sync.resolveOffer(title, 3.49).ingredientId)
    }
  }

  @Test
  fun `fresh fruit and vegetables keep their product`() {
    val fresh = listOf(
      "Pomidory malinowe polskie Jedyne" to "tomatoes",
      "Pomidory truskawkowe Lidl" to "tomatoes",
      "Cytryny Kaufland" to "lemon",
      "Winogrona jasne bezpestkowe luzem Lidl" to "grapes",
      "Pomarańcze deserowe Auchan" to "orange",
      "Ziemniaki sałatkowe polskie Ryneczek Lidla" to "potatoes"
    )
    for ((title, id) in fresh) assertEquals(title, id, sync.resolveOffer(title, 3.49).ingredientId)
  }

  @Test
  fun `the server's link from a drink to a fresh product is dropped with its label`() {
    fun served(ingredientId: String, titlePl: String, titleUk: String) = sync.parseServerPromo(
      Json.parseToJsonElement(
        """{"id":"pr_x","storeId":"kaufland","ingredientId":"$ingredientId","productTitlePl":"$titlePl",
          "productTitleUk":"$titleUk","packQty":1,"packUnitCode":"pcs","promoPrice":3.49}"""
      ).jsonObject
    )!!

    val drink = served("lemon", "Napój gazowany 3 Cytryny Zbyszko", "Лимон · Napój gazowany")
    assertNotEquals("lemon", drink.ingredientId)
    assertEquals("Napój gazowany 3 Cytryny Zbyszko", drink.productTitleUk)

    val lemons = served("lemon", "Cytryny Kaufland", "Лимон · Cytryny")
    assertEquals("lemon", lemons.ingredientId)
    assertEquals("Лимон · Cytryny", lemons.productTitleUk)
  }

  // ── Leaflet boxes ───────────────────────────────────────────────────────────────────────────

  private fun boxRow(id: String, titlePl: String, box: String, ingredientId: String = "", price: Double = 0.0) =
    blindRow(id, titlePl, ingredientId, "crop-$id", promoPrice = price).copy(boxKey = box)

  @Test
  fun `the box key is the place on the leaflet page`() {
    fun offer(page: Int, x: String = "0.12") = kotlinx.serialization.json.Json.parseToJsonElement(
      """{"leafletId":545214,"pageNumber":$page,"area":{"topLeftCorner":{"x":$x,"y":0.2},"bottomRightCorner":{"x":0.5,"y":0.61}}}"""
    ) as kotlinx.serialization.json.JsonObject
    assertEquals(LiveCatalogSync.leafletBoxKey(offer(7)), LiveCatalogSync.leafletBoxKey(offer(7)))
    assertTrue(LiveCatalogSync.leafletBoxKey(offer(7)) != LiveCatalogSync.leafletBoxKey(offer(8)))
    assertTrue(LiveCatalogSync.leafletBoxKey(offer(7)) != LiveCatalogSync.leafletBoxKey(offer(7, "0.13")))
    assertEquals("", LiveCatalogSync.leafletBoxKey(kotlinx.serialization.json.JsonObject(emptyMap())))
  }

  @Test
  fun `products of one leaflet box stay separate rows under one key`() {
    val grouped = LiveCatalogSync.groupUmbrellaPromos(
      listOf(
        boxRow("n1", "Orzechy nerkowca Alesto", "1/7/a"),
        boxRow("m1", "Mleko UHT Pilos", "1/9/a", "milk", 1.99),
        boxRow("n2", "Pistacje kalifornijskie Alesto", "1/7/a")
      )
    )
    assertEquals(listOf("n1", "n2", "m1"), grouped.map { it.id })
    assertEquals(listOf("n1", "n1", ""), grouped.map { it.boxKey })
  }

  @Test
  fun `unpriced look-alikes printed in two different boxes are two promotions`() {
    val rows = listOf(
      boxRow("a", "Orzechy nerkowca Alesto", "1/7/a"),
      boxRow("b", "Orzechy nerkowca prażone Alesto", "1/8/a")
    )
    assertEquals(2, LiveCatalogSync.deduplicateUmbrellaPromos(rows).size)
    assertEquals(1, LiveCatalogSync.deduplicateUmbrellaPromos(rows.map { it.copy(boxKey = "") }).size)
  }

  @Test
  fun `a promotion lists its products once, without the row that names the box`() {
    val box = listOf(
      boxRow("h", "Dżemy Łowicz", "k"),
      boxRow("a", "Dżem truskawkowy Łowicz", "k"),
      boxRow("b", "Dżem wiśniowy Łowicz", "k"),
      boxRow("c", "Dżem Łowicz wiśniowy", "k")
    )
    assertEquals(listOf("a", "b"), LiveCatalogSync.promotionContents(box).map { it.id })
    assertEquals("Dżemy Łowicz", LiveCatalogSync.boxCard(box).productTitlePl)
  }

  @Test
  fun `a box title keeps the words all its products share`() {
    val box = listOf("edam", "gouda", "salami").map { boxRow(it, "Ser $it w plastrach XXL Pilos", "k", price = 11.99) }
    assertEquals("Ser w plastrach XXL Pilos", LiveCatalogSync.boxCard(box).productTitlePl)
  }

  @Test
  fun `a search hit on one product of a box shows that product, several hits show the box`() {
    val box = listOf("edam", "gouda", "salami").map { boxRow(it, "Ser $it w plastrach XXL Pilos", "k", price = 11.99) }
    assertEquals(listOf("Ser gouda w plastrach XXL Pilos"), LiveCatalogSync.foldBoxes(box.filter { it.id == "gouda" }).map { it.productTitlePl })
    assertEquals(1, LiveCatalogSync.foldBoxes(box).size)
  }

  @Test
  fun `cosmetics that name a food are not linked to it`() {
    fun served(title: String, ingredientId: String) = requireNotNull(
      LiveCatalogSync().parseServerPromo(
        kotlinx.serialization.json.Json.parseToJsonElement(
          """{"id":"x","storeId":"auchan","ingredientId":"$ingredientId","productTitlePl":"$title","productTitleUk":"$title","promoPrice":3.99}"""
        ) as kotlinx.serialization.json.JsonObject
      )
    ).ingredientId
    assertEquals("", served("Kula do kąpieli Auchan o zapachu jabłka i cynamonu", "apples"))
    assertEquals("", served("Żel pod prysznic Kozie mleko Ziaja", "milk"))
    assertEquals("", served("Barszcz czerwony Pan Pomidor", "tomatoes"))
    assertEquals("milk", served("Mleko UHT Łaciate 3,2%", "milk"))
    assertEquals("toilet_paper", served("Papier toaletowy Queen", "toilet_paper"))
  }

  @Test
  fun `a long leaflet title is cut between words`() {
    assertEquals("Oliwa z oliwek z pierwszego", LiveCatalogSync.shortTitle("Oliwa z oliwek z pierwszego tłoczenia Gallo Classico"))
    assertEquals("Masło ekstra", LiveCatalogSync.shortTitle("Masło ekstra"))
  }

  @Test
  fun `liqueurs, sauces, seasonings and snacks are not the food they are named after`() {
    val sync = LiveCatalogSync()
    listOf(
      "Likier Soplica Party wiśnia cytryna 21%", "Likier Soplica Party limonka mięta 21%",
      "Likier Soplica Egzotyczna kaktus arbuz 21%", "Zestaw Rum Bacardí Carta Blanca + Coca-Cola Zero",
      "Koktajl Jack Daniel's & Coca-Cola", "Śledź filety z żurawiną kolendrą liśćmi limonki",
      "Skórka pomarańczowa Bakalland", "Patyczki zapachowe D-Aroma Pomarańcza z cynamonem",
      "Chrupki kukurydziane Cheetos Ketchup", "Pomysł na... Pełne danie Karkówka Winiary",
      "Pomysł na... Spaghetti po bolońsku Winiary", "Sos spaghetti Culineo",
      "Danie dla niemowląt spaghetti po bolońsku BoboVita", "Oliwki bez pestek z pesto Deluxe",
      "Double Wrap Sakura pieczony łosoś i awokado Sushi Sakura"
    ).forEach { assertFalse(it, sync.resolveOffer(it, 9.99).ingredientId in setOf("lemon", "lime", "watermelon", "cola_drink", "orange", "ketchup", "pork_neck", "pasta", "pesto", "salmon_fish", "avocado")) }
    mapOf(
      "Cytryny" to "lemon", "Limonki" to "lime", "Pomarańcze deserowe" to "orange", "Napój Coca-Cola" to "cola_drink",
      "Ketchup łagodny Pudliszki" to "ketchup", "Karkówka wieprzowa bez kości" to "pork_neck", "Makaron spaghetti Barilla" to "pasta",
      "Pesto Genovese Barilla" to "pesto", "Łosoś atlantycki filet bez skóry" to "salmon_fish", "Awokado" to "avocado"
    ).forEach { (name, id) -> assertEquals(name, id, sync.resolveOffer(name, 9.99).ingredientId) }
  }

  private fun linked(ingredientId: String, titlePl: String, titleUk: String = titlePl, pack: Double = 1000.0, unit: String = "ml") =
    sync.parseServerPromo(
      Json.parseToJsonElement(
        """{"id":"live_x","storeId":"lidl","ingredientId":"$ingredientId","productTitlePl":"$titlePl",
          "productTitleUk":"$titleUk","packQty":$pack,"packUnitCode":"$unit","promoPrice":32.99}"""
      ).jsonObject
    )!!

  @Test
  fun `baby formula, porridge and jars are no milk, rice or pasta`() {
    val baby = listOf(
      "milk" to "Mleko Bebiko 2", "milk" to "Mleko następne Bio Combiotik 2 po 6 m-cu HiPP",
      "milk" to "Mleko następne Bebilon Advance 3 po 6 m-cu", "milk" to "Mleko Nan Optipro Plus 2 Nestlé",
      "milk" to "Mleko modyfikowane NAN Optipro 2 Nestlé", "milk" to "Mleko początkowe Humana 1",
      "berries" to "Kaszka mleczno-ryżowa malina mniam BoboVita", "rice" to "Kaszka mleczno-ryżowa Nestlé",
      "pasta" to "Danie dla niemowląt Spaghetti z kurczakiem Gerber", "plum" to "Deserek Śliwki Gerber",
      "pasta" to "Słoiczek Pasta Bambini spaghetti z pomidorami i mozzarellą HiPP"
    )
    for ((servedId, title) in baby) {
      val promo = linked(servedId, title, "Молоко свіже 1 л · $title")
      assertEquals(title, "", promo.ingredientId)
      assertEquals("the title must not call it milk", title, promo.productTitleUk)
      assertEquals("a box is not a litre: $title", 1.0 to "pcs", promo.packQty to promo.packUnitCode)
      assertEquals(title, "", sync.resolveOffer(title, 32.99).ingredientId)
    }
    for (title in listOf("Mleko UHT Łaciate 2%", "Mleko świeże bez laktozy Mleczna Dolina 2,0%")) {
      assertEquals(title, "milk", linked("milk", title).ingredientId)
    }
    assertEquals("toilet_paper", linked("toilet_paper", "Papier toaletowy nawilżany dla niemowląt", pack = 8.0, unit = "pcs").ingredientId)
  }

  @Test
  fun `the app's own rule outweighs the server's link`() {
    val moved = listOf(
      Triple("whole_chicken", "Pomysł na... soczysty kurczak z papryką i ziołami Winiary", ""),
      Triple("whole_chicken", "Danie kurczak po chińsku Goong", ""),
      Triple("chicken_fillet", "Filet z piersi kaczki bez kości ze skórą Kaufland", ""),
      Triple("chicken_fillet", "Indyk - filet z piersi XXL Rzeźnik", "turkey_breast_fillet"),
      Triple("turkey_breast_fillet", "Udo z indyka Kaufland", ""),
      Triple("sugar", "Cukier wanilinowy Gellwe", "vanilla_sugar"),
      Triple("baking_powder", "Soda oczyszczona Bakello", "baking_soda"),
      Triple("tomato_passata", "Koncentrat pomidorowy Dawtona", "tomato_paste"),
      Triple("milk_chocolate", "Czekolada gorzka 70% Deliss", "dark_chocolate"),
      Triple("milk_chocolate", "Czekolada biała Allegro", ""),
      Triple("salmon_fish", "Łosoś norweski wędzony na zimno w plastrach Marinero", "smoked_salmon"),
      Triple("salmon_fish", "Łosoś pieczony z grzybami Marinero", ""),
      Triple("walnuts", "Orzechy nerkowca Alesto", "cashews"),
      Triple("butter", "Masło klarowane Mlekovita", "clarified_butter"),
      Triple("butter", "Chipsy Wiejskie Ziemniaczki masło z solą Lorenz", "potato_chips_salted"),
      Triple("butter_biscuits", "Ciastka Delicje Szampańskie o smaku pomarańczowym", ""),
      Triple("cabbage", "Kapusta czerwona Dino", "red_cabbage"),
      Triple("spirit_vinegar", "Ocet jabłkowy 6% Culineo", "apple_cider_vinegar"),
      Triple("twarog", "Puszysty serek twarogowy Almette", "cream_cheese"),
      Triple("plum", "Śliwki Bakaliowy Targ", "prunes"),
      Triple("sausage", "Kabanosy Exclusive Tarczyński", "kabanosy_sausage"),
      Triple("grapefruit_fruit", "Gin Ameris Grapefruit", ""),
      Triple("juice", "Ser Sokół w plastrach Mlekovita", ""),
      Triple("salmon_fish", "Polędwiczka łososiowa wiśnią wędzona Sława", ""),
      Triple("salmon_fish", "Łososie wędzone Nautica i Deluxe", "smoked_salmon"),
      Triple("potato_chips_salted", "Chipsy z jabłek", ""),
      Triple("cabbage", "Kapusta zasmażana z grzybami Stąd Takie Dobre!", ""),
      Triple("tomatoes", "Pomidory cherry gałązka", "cherry_tomatoes"),
      Triple("pork_neck", "Karkówka ze śliwką Gzella", "")
    )
    for ((servedId, title, id) in moved) assertEquals(title, id, linked(servedId, title).ingredientId)

    val kept = listOf(
      "bread" to "Chleb litewski na zakwasie żytnim Oskroba", "mayo" to "Majonezy Kaufland", "yogurt" to "Skyry Kaufland",
      "cola_drink" to "Napój gazowany Pepsi", "frozen_fries" to "Frytki karbowane Hortex", "sugar" to "Cukier Królewski",
      "butter_biscuits" to "Herbatniki Petit Beurre Bonitki", "sausage" to "Kiełbasa śląska extra XXL Morliny",
      // No rule of the app's own: the server's word is all there is.
      "herring_fish" to "Śledzie Biedronka", "water" to "Woda mineralna niegazowana Cisowianka"
    )
    for ((id, title) in kept) assertEquals(title, id, linked(id, title).ingredientId)
  }

  @Test
  fun `an offer moved to another product is named and packed as that product`() {
    val soda = linked("baking_powder", "Soda oczyszczona Bakello", "Розпушувач · Soda oczyszczona Bakello", 30.0, "g")
    assertEquals("Харчова сода · Soda oczyszczona Bakello", soda.productTitleUk)
    assertEquals(80.0 to "g", soda.packQty to soda.packUnitCode)
    // Where both agree, the server's pack stays: it may come from the leaflet.
    val milk = linked("milk", "Mleko UHT Łaciate 2%", "Молоко · Mleko UHT", 500.0)
    assertEquals(500.0 to "ml", milk.packQty to milk.packUnitCode)
    assertEquals("Молоко · Mleko UHT", milk.productTitleUk)
  }

  @Test
  fun `no catalog product is taken for a lookalike of itself`() {
    for (c in SeedCatalog.ingredients) {
      assertFalse(c.id, pl.spizarnia.app.domain.Lookalikes.isBabyFood(c.namePl))
    }
    assertFalse(pl.spizarnia.app.domain.Lookalikes.isBabyFood("Kaszka manna błyskawiczna"))
    assertFalse(pl.spizarnia.app.domain.Lookalikes.isBabyFood("Chleb nan z czosnkiem"))
  }

  @Test
  fun `a box is not named after the ingredient of one of its products`() {
    fun row(n: Int, title: String, id: String = "", uk: String = title) = StorePromo(
      id = "r$n", storeId = "biedronka", ingredientId = id, productTitlePl = title, productTitleUk = uk, packQty = 1.0,
      packUnitCode = "pcs", promoPrice = 0.0, regularPrice = 0.0, discountPercent = 0, validLabel = "", imageUrl = "x", boxKey = "b"
    )
    val box = listOf(
      row(1, "Śledź w sosie pomidorowym Marinero"), row(2, "Śledzie po kołobrzesku Kapitan Navi"), row(3, "Śledzie"),
      row(4, "Śledź z limonką Marinero", "lime", "Лайм · Śledź z limonką"), row(5, "Śledź filety a'la matjas Marinero")
    )
    assertEquals("Śledzie", LiveCatalogSync.boxCard(box).productTitleUk)
    // Only the row that names the whole box is left out of its contents.
    assertEquals(listOf("r1", "r2", "r4", "r5"), LiveCatalogSync.promotionContents(box).map { it.id })
  }
}

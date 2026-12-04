package pl.spizarnia.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.PromoMechanicType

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
}

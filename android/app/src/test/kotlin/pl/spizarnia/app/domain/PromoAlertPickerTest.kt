package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.PriceKind
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.StorePromo

class PromoAlertPickerTest {

  private val catalog = SeedCatalog.ingredients.associateBy { it.id }
  private val now = 1_767_000_000_000L

  private fun promo(
    id: String,
    storeId: String,
    ingredientId: String,
    price: Double = 9.99,
    discount: Int = 30,
    priceKind: PriceKind = PriceKind.PROMO,
    cardMissing: Boolean = false
  ) = StorePromo(
    id = id,
    storeId = storeId,
    ingredientId = ingredientId,
    productTitlePl = "Produkt $ingredientId",
    productTitleUk = "Продукт $ingredientId",
    packQty = 1.0,
    packUnitCode = "pcs",
    promoPrice = price,
    regularPrice = price * 1.4,
    discountPercent = discount,
    validLabel = "Do 31.12",
    priceKind = priceKind,
    cardMissing = cardMissing
  )

  private fun shopping(id: String, ingredientId: String, checked: Boolean = false) = ShoppingItem(
    id = id,
    ingredientId = ingredientId,
    namePl = ingredientId,
    nameUk = ingredientId,
    neededQty = 1.0,
    unitCode = "pcs",
    aisleId = "dairy_eggs",
    isChecked = checked,
    nameEn = "Milk",
    nameRu = "Молоко"
  )

  private fun pantry(id: String, ingredientId: String, qty: Double, unit: String = "ml") = PantryItem(
    id = id,
    ingredientId = ingredientId,
    namePl = ingredientId,
    nameUk = ingredientId,
    quantity = qty,
    unitCode = unit,
    aisleId = "dairy_eggs",
    nameEn = "Milk",
    nameRu = "Молоко"
  )

  @Test
  fun `shopping match beats low pantry match beats general fallback`() {
    val promos = listOf(
      promo("p_milk", "lidl", "milk", price = 2.99, discount = 25),
      promo("p_egg", "lidl", "eggs", price = 7.99, discount = 40)
    )
    val pick = PromoAlertPicker.pick(
      promos = promos,
      watchedStoreIds = setOf("lidl"),
      seenPromoIds = emptySet(),
      shopping = listOf(shopping("s1", "milk")),
      pantry = listOf(pantry("pan1", "eggs", qty = 1.0, unit = "pcs")),
      duePantryIds = setOf("pan1"),
      catalog = catalog,
      now = now,
      lastAlertAt = 0L,
      allowGeneralFallback = true
    )
    assertTrue(pick is PromoAlertPicker.Pick.ShoppingMatch)
    assertEquals("p_milk", (pick as PromoAlertPicker.Pick.ShoppingMatch).promo.id)
  }

  @Test
  fun `low pantry match triggers when shopping list has no matching deal`() {
    val promos = listOf(promo("p_milk", "dino", "milk", price = 2.89, discount = 28))
    val pick = PromoAlertPicker.pick(
      promos = promos,
      watchedStoreIds = setOf("dino"),
      seenPromoIds = emptySet(),
      shopping = listOf(shopping("s1", "milk", checked = true)),
      pantry = listOf(pantry("pan1", "milk", qty = 100.0, unit = "ml")),
      duePantryIds = emptySet(),
      catalog = catalog,
      now = now,
      lastAlertAt = 0L,
      allowGeneralFallback = true
    )
    assertTrue(pick is PromoAlertPicker.Pick.LowPantryMatch)
    assertEquals("p_milk", (pick as PromoAlertPicker.Pick.LowPantryMatch).promo.id)
  }

  @Test
  fun `general fallback respects allowGeneralFallback flag`() {
    val promos = listOf(promo("p_pasta", "biedronka", "pasta", price = 3.99, discount = 20))
    val silent = PromoAlertPicker.pick(
      promos = promos,
      watchedStoreIds = setOf("biedronka"),
      seenPromoIds = emptySet(),
      shopping = emptyList(),
      pantry = emptyList(),
      duePantryIds = emptySet(),
      catalog = catalog,
      now = now,
      lastAlertAt = 0L,
      allowGeneralFallback = false
    )
    assertNull(silent)

    val fallback = PromoAlertPicker.pick(
      promos = promos,
      watchedStoreIds = setOf("biedronka"),
      seenPromoIds = emptySet(),
      shopping = emptyList(),
      pantry = emptyList(),
      duePantryIds = emptySet(),
      catalog = catalog,
      now = now,
      lastAlertAt = 0L,
      allowGeneralFallback = true
    )
    assertTrue(fallback is PromoAlertPicker.Pick.NewOffers)
    assertEquals(1, (fallback as PromoAlertPicker.Pick.NewOffers).newCount)
    assertEquals("biedronka", fallback.primaryStoreId)
  }

  @Test
  fun `daily throttle, watched stores, seen ids, regular price, and missing card are enforced`() {
    val promos = listOf(
      promo("p_seen", "lidl", "milk"),
      promo("p_other_store", "kaufland", "milk"),
      promo("p_regular", "lidl", "milk", priceKind = PriceKind.REGULAR),
      promo("p_card", "lidl", "milk", cardMissing = true)
    )
    val noneLeft = PromoAlertPicker.pick(
      promos = promos,
      watchedStoreIds = setOf("lidl"),
      seenPromoIds = setOf("p_seen"),
      shopping = listOf(shopping("s1", "milk")),
      pantry = emptyList(),
      duePantryIds = emptySet(),
      catalog = catalog,
      now = now,
      lastAlertAt = 0L,
      allowGeneralFallback = true
    )
    assertNull(noneLeft)

    val throttled = PromoAlertPicker.pick(
      promos = listOf(promo("p_new", "lidl", "milk")),
      watchedStoreIds = setOf("lidl"),
      seenPromoIds = emptySet(),
      shopping = listOf(shopping("s1", "milk")),
      pantry = emptyList(),
      duePantryIds = emptySet(),
      catalog = catalog,
      now = now,
      lastAlertAt = now - PromoAlertPicker.MIN_GAP_MS + 1000L,
      allowGeneralFallback = true
    )
    assertNull(throttled)

    val allowed = PromoAlertPicker.pick(
      promos = listOf(promo("p_new", "lidl", "milk")),
      watchedStoreIds = setOf("lidl"),
      seenPromoIds = emptySet(),
      shopping = listOf(shopping("s1", "milk")),
      pantry = emptyList(),
      duePantryIds = emptySet(),
      catalog = catalog,
      now = now,
      lastAlertAt = now - PromoAlertPicker.MIN_GAP_MS - 1000L,
      allowGeneralFallback = true
    )
    assertTrue(allowed is PromoAlertPicker.Pick.ShoppingMatch)
  }

  @Test
  fun `formatText produces non-blank emoji-free notifications in every language`() {
    val emojiRange = 0x1F300..0x1FAFF
    val picks = listOf(
      PromoAlertPicker.Pick.ShoppingMatch(promo("p1", "kaufland", "chicken_breast", 14.99), shopping("s1", "milk"), 1),
      PromoAlertPicker.Pick.LowPantryMatch(promo("p2", "dino", "milk", 2.99), pantry("pan1", "milk", 100.0), 0),
      PromoAlertPicker.Pick.NewOffers(listOf("lidl", "biedronka"), 14, "lidl")
    )
    for (lang in AppLanguage.entries) {
      for (p in picks) {
        val (title, body) = PromoAlertPicker.formatText(p, lang, SeedCatalog.stores)
        assertTrue("$lang title blank", title.isNotBlank())
        assertTrue("$lang body blank", body.isNotBlank())
        (title + body).codePoints().forEach { cp ->
          assertTrue("Emoji in $lang notification: $title / $body", cp !in emojiRange)
        }
      }
    }
  }
}

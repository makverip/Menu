package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.LiveCatalogSync
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.data.keepingUnread
import pl.spizarnia.app.data.offersReadDay
import pl.spizarnia.app.model.PromoFeed
import pl.spizarnia.app.model.PromoMechanicType
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.StoreFeed
import pl.spizarnia.app.model.StoreFeedStatus
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.ui.i18n.PlStrings
import pl.spizarnia.app.ui.i18n.promoPriceNote

/** What a new download may and may not take away, and what stands beside a price. */
class PromoRefreshTest {
  private fun promo(id: String, price: Double, title: String = "Masło Łaciate 200 g", store: String = "dino", pack: Double = 200.0) =
    StorePromo(
      id = id, storeId = store, ingredientId = "butter", productTitlePl = title, productTitleUk = title,
      packQty = pack, packUnitCode = "g", promoPrice = price, regularPrice = 0.0, discountPercent = 0
    )

  private val picked = ShoppingItem(
    id = "row", ingredientId = "butter", namePl = "Masło Łaciate 200 g", nameUk = "Masło Łaciate 200 g",
    neededQty = 200.0, unitCode = "g", aisleId = "dairy", attachedPromoId = "a", buyPackQty = 200.0,
    buyPackUnitCode = "g", assignedStoreId = "dino", isStoreLocked = true
  )

  private fun rebound(row: ShoppingItem, offers: List<StorePromo>) =
    KitchenEngine.rebindShoppingPromos(listOf(row), offers, "dino", SeedCatalog.ingredients).single()

  @Test
  fun `a picked offer missing from one download is kept and comes back`() {
    val other = promo("b", 3.0, "Masło Mlekovita 200 g")
    val without = rebound(picked, listOf(other))
    assertEquals("a", without.attachedPromoId)
    val (price, deal) = KitchenEngine.estimateShoppingItemPrice(without, listOf(other), SeedCatalog.ingredients)
    assertNull("another product's deal does not stand in", deal)
    assertTrue(price > other.promoPrice)
    assertEquals("a", rebound(without, listOf(other, promo("a", 4.0))).attachedPromoId)
  }

  @Test
  fun `a plain row held to a shop still takes that shop's next deal`() {
    val plain = picked.copy(namePl = SeedCatalog.ingredient("butter")!!.namePl, attachedPromoId = "gone")
    assertEquals("b", rebound(plain, listOf(promo("b", 3.0, "Masło Mlekovita 200 g"))).attachedPromoId)
  }

  @Test
  fun `a chain that could not be read keeps what is stored`() {
    val stored = listOf(promo("old", 3.0), promo("lidl-old", 3.0, store = "lidl"), promo("off-old", 3.0, store = "auchan"))
    val feed = PromoFeed(
      listOf(promo("lidl-new", 4.0, store = "lidl")),
      listOf(
        StoreFeed("dino", StoreFeedStatus.UNAVAILABLE),
        StoreFeed("lidl", StoreFeedStatus.OK),
        StoreFeed("auchan", StoreFeedStatus.OFF)
      )
    )
    assertEquals(listOf("lidl-new", "old"), feed.keepingUnread(stored).promos.map { it.id })
  }

  @Test
  fun `one name at two prices or sizes is two products`() {
    val box = listOf(
      promo("a", 3.0), promo("b", 5.0), promo("c", 3.0, "Łaciate Masło 200 g"), promo("d", 3.0, pack = 300.0)
    )
    assertEquals(listOf("a", "b", "d"), LiveCatalogSync.promotionContents(box).map { it.id })
  }

  @Test
  fun `a price quoted on its own carries its condition and card`() {
    val multi = promo("a", 3.0).copy(mechanicType = PromoMechanicType.MULTI_BUY_PRICE, minBuyQty = 3, loyaltyCard = "Moja Biedronka")
    assertEquals("${PlStrings.perPackWhenBuying(3)} · ${PlStrings.onlyWithCard("Moja Biedronka")}", promoPriceNote(multi, PlStrings))
    assertEquals("", promoPriceNote(promo("a", 3.0), PlStrings))
  }

  @Test
  fun `the day the chain was read`() {
    assertEquals("24.12", offersReadDay("2026-12-24T11:05:00.000Z"))
    assertEquals("", offersReadDay(""))
  }
}

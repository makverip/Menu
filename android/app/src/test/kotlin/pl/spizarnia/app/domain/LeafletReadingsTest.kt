package pl.spizarnia.app.domain

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.BoxReadingStatus
import pl.spizarnia.app.model.PromoMechanicType
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.model.UnitCode
import pl.spizarnia.app.ui.components.leafletBoxArea
import pl.spizarnia.app.ui.i18n.promoLimit
import pl.spizarnia.app.ui.i18n.promoTerms
import pl.spizarnia.app.ui.i18n.stringsFor

/** The small print of the leaflet, put into the offers and into the price of the shopping list. */
class LeafletReadingsTest {

  private val catalog = SeedCatalog.ingredients

  private fun offer(id: String, price: Double, store: String = "biedronka", ingredient: String = "butter", pack: Double = 200.0) = StorePromo(
    id = id, storeId = store, ingredientId = ingredient,
    productTitlePl = "Masło ekstra $id 200 g", productTitleUk = "Масло $id 200 г",
    packQty = pack, packUnitCode = UnitCode.GRAM.id,
    promoPrice = price, regularPrice = 0.0, discountPercent = 0,
    imageUrl = "https://example.test/$id.jpg", leafletPlace = "545463/0/0.05-0.06-0.56-0.47"
  )

  private val forThree = LeafletBoxReading(
    status = BoxReadingStatus.READ, mechanicType = PromoMechanicType.MULTI_BUY_PRICE, minBuyQty = 3,
    regularPrice = 5.99, discountPercent = 66, needsCard = true, limitPacks = 9
  )

  private fun butter(grams: Double) = ShoppingItem(
    id = "s_butter", ingredientId = "butter", namePl = "Masło", nameUk = "Масло",
    neededQty = grams, unitCode = UnitCode.GRAM.id, aisleId = AisleCategory.DAIRY_EGGS.id
  )

  private fun price(grams: Double, vararg promos: StorePromo) =
    KitchenEngine.estimateShoppingItemPrice(butter(grams), promos.toList(), catalog)

  @Test
  fun `one pack of butter for three costs what one costs, three cost the deal`() {
    val butter = LeafletReadings.apply(offer("deal", 1.99), forThree)
    assertEquals(5.99, price(200.0, butter).first, 0.001)
    assertEquals(11.98, price(400.0, butter).first, 0.001)
    assertEquals(5.97, price(600.0, butter).first, 0.001)
    assertEquals("The fourth pack is outside the set", 5.97 + 5.99, price(800.0, butter).first, 0.001)
    val str = stringsFor(AppLanguage.UK)
    assertEquals(listOf("за 1 шт при купівлі 3", "1 шт — ${KitchenEngine.formatPln(5.99)}"), promoTerms(butter, str))
    assertEquals("Ліміт: 9 шт", promoLimit(butter, str))
    assertEquals("Moja Biedronka", butter.loyaltyCard)
  }

  @Test
  fun `the cheapest offer depends on how much is needed`() {
    val deal = LeafletReadings.apply(offer("deal", 1.99), forThree)
    val plain = offer("plain", 4.49)
    assertEquals("plain", price(200.0, deal, plain).second?.id)
    assertEquals("deal", price(600.0, deal, plain).second?.id)
    // An offer the app attached by itself gives way once the small print is known.
    val attached = butter(200.0).copy(attachedPromoId = "deal")
    assertEquals("plain", KitchenEngine.attachPromoAndPackSize(attached, listOf(deal, plain), catalog).attachedPromoId)
    assertEquals(
      "One picked by hand stays", "deal",
      KitchenEngine.attachPromoAndPackSize(attached.copy(isStoreLocked = true), listOf(deal, plain), catalog).attachedPromoId
    )
  }

  @Test
  fun `the comparison does not count a deal the list is too short for`() {
    val deal = LeafletReadings.apply(offer("deal", 1.99), forThree)
    val stores = SeedCatalog.stores.filter { it.id == "biedronka" }
    val one = KitchenEngine.compareStoresForShoppingList(listOf(butter(200.0)), stores, listOf(deal), catalog).single()
    assertEquals(0, one.promoMatchesCount)
    assertEquals(5.99, one.totalPln, 0.001)
    assertFalse(one.lines.single().isDealPrice)
    val three = KitchenEngine.compareStoresForShoppingList(listOf(butter(600.0)), stores, listOf(deal), catalog).single()
    assertEquals(1, three.promoMatchesCount)
    assertEquals(5.97, three.totalPln, 0.001)
    assertTrue(three.lines.single().isDealPrice)
  }

  @Test
  fun `without the card the usual price is counted`() {
    val feed = listOf(offer("deal", 1.99))
    val readings = mapOf(LeafletReadings.keyOf(feed[0]) to forThree)
    val without = LeafletReadings.applyAll(feed, readings, setOf("biedronka")).single()
    assertTrue(without.cardMissing)
    assertNull(KitchenEngine.bestPromoForNeed("butter", 600.0, UnitCode.GRAM, listOf(without), catalog))
    assertFalse(LeafletReadings.applyAll(feed, readings).single().cardMissing)
  }

  @Test
  fun `a price with a condition nobody could read is not counted`() {
    val unclear = LeafletReadings.apply(offer("deal", 1.35), LeafletBoxReading(BoxReadingStatus.UNCLEAR))
    assertTrue(unclear.hasUnclearCondition)
    val (cost, promo) = price(200.0, unclear)
    assertNull(promo)
    assertTrue("The usual price, not 1,35 zł: $cost", cost > 3.0)
    assertEquals(listOf("Є умова, дивіться в газетці"), promoTerms(unclear, stringsFor(AppLanguage.UK)))
  }

  @Test
  fun `the second for one zloty is a price for two`() {
    val reading = LeafletBoxReading(
      status = BoxReadingStatus.READ, mechanicType = PromoMechanicType.MULTI_BUY_PRICE, minBuyQty = 2,
      secondPrice = 1.0, regularPrice = 6.99
    )
    val two = LeafletReadings.apply(offer("deal", 0.0), reading)
    assertEquals(6.99, price(200.0, two).first, 0.001)
    assertEquals(8.0, price(400.0, two).first, 0.011)
    assertEquals("Другий за 1 zł", two.badgeText(AppLanguage.UK))
    // With no price for the first one there is nothing to work it out from.
    val unknown = LeafletReadings.apply(offer("deal", 0.0), reading.copy(regularPrice = 0.0))
    assertTrue(unknown.hasUnclearCondition)
    assertEquals("Другий за 1 zł", unknown.badgeText(AppLanguage.UK))
  }

  @Test
  fun `thirty percent off a whole line is taken off the usual price`() {
    val line = LeafletReadings.apply(offer("deal", 0.0), LeafletBoxReading(BoxReadingStatus.READ, discountPercent = 30))
    val usual = price(200.0).first
    assertEquals(usual * 0.7, price(200.0, line).first, 0.02)
    assertEquals(listOf("−30% від звичайної ціни"), promoTerms(line, stringsFor(AppLanguage.UK)))
  }

  @Test
  fun `a pack over the daily limit costs the usual price`() {
    val deal = LeafletReadings.apply(offer("deal", 1.99), forThree.copy(limitPacks = 3))
    assertEquals(5.97 + 3 * 5.99, price(1200.0, deal).first, 0.001)
  }

  @Test
  fun `a pack the unit price proves replaces a guessed one, not one the title states`() {
    val reading = LeafletBoxReading(BoxReadingStatus.READ, packQty = 100.0, packUnitCode = "g")
    val ham = offer("ham", 1.99, pack = 250.0).copy(productTitlePl = "Szynka farmerska Duda")
    assertEquals(100.0, LeafletReadings.apply(ham, reading).packQty, 0.0)
    assertEquals(200.0, LeafletReadings.apply(offer("butter", 1.99), reading).packQty, 0.0)
  }

  @Test
  fun `the place on the page is read back from the box's key`() {
    assertEquals(Rect(0.05f, 0.06f, 0.56f, 0.47f), leafletBoxArea("545463/0/0.05-0.06-0.56-0.47"))
    assertEquals(Rect(0.0001f, 0.5f, 0.4f, 0.9f), leafletBoxArea("545463/12/1.0E-4-0.5-0.4-0.9"))
    assertNull(leafletBoxArea(""))
    assertNull(leafletBoxArea("545463/12/0.1-0.5"))
  }
}

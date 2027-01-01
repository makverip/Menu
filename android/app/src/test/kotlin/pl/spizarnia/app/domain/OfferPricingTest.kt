package pl.spizarnia.app.domain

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
import pl.spizarnia.app.ui.i18n.promoLimit
import pl.spizarnia.app.ui.i18n.promoTerms
import pl.spizarnia.app.ui.i18n.stringsFor

/** The conditions the server states for an offer, put into the price of the shopping list. */
class OfferPricingTest {

  private val catalog = SeedCatalog.ingredients

  private fun offer(id: String, price: Double, ingredient: String = "butter", pack: Double = 200.0) = StorePromo(
    id = id, storeId = "biedronka", ingredientId = ingredient,
    productTitlePl = "Masło ekstra $id 200 g", productTitleUk = "Масло $id 200 г",
    packQty = pack, packUnitCode = UnitCode.GRAM.id,
    promoPrice = price, regularPrice = 0.0, discountPercent = 0
  )

  private val forThree = offer("deal", 1.99).copy(
    mechanicType = PromoMechanicType.MULTI_BUY_PRICE, minBuyQty = 3, regularPrice = 5.99, discountPercent = 66,
    loyaltyCard = "Moja Biedronka", limitPacks = 9, boxStatus = BoxReadingStatus.READ
  )

  private fun butter(grams: Double) = ShoppingItem(
    id = "s_butter", ingredientId = "butter", namePl = "Masło", nameUk = "Масло",
    neededQty = grams, unitCode = UnitCode.GRAM.id, aisleId = AisleCategory.DAIRY_EGGS.id
  )

  private fun price(grams: Double, vararg promos: StorePromo) =
    KitchenEngine.estimateShoppingItemPrice(butter(grams), promos.toList(), catalog)

  @Test
  fun `one pack of butter for three costs what one costs, three cost the deal`() {
    assertEquals(5.99, price(200.0, forThree).first, 0.001)
    assertEquals(11.98, price(400.0, forThree).first, 0.001)
    assertEquals(5.97, price(600.0, forThree).first, 0.001)
    assertEquals("The fourth pack is outside the set", 5.97 + 5.99, price(800.0, forThree).first, 0.001)
    val str = stringsFor(AppLanguage.UK)
    assertEquals(listOf("за 1 шт при купівлі 3", "1 шт — ${KitchenEngine.formatPln(5.99)}"), promoTerms(forThree, str))
    assertEquals("Ліміт: 9 шт", promoLimit(forThree, str))
  }

  @Test
  fun `the limit is told in the phone's language, not in the feed's Polish`() {
    val served = forThree.copy(limitLabel = "Limit 9 szt.")
    val told = AppLanguage.entries.associateWith { promoLimit(served, stringsFor(it)) }
    assertEquals(mapOf(AppLanguage.PL to "Limit: 9 szt.", AppLanguage.UK to "Ліміт: 9 шт", AppLanguage.EN to "Limit: 9 pcs", AppLanguage.RU to "Лимит: 9 шт."), told)
    assertEquals("Limit na paragon", promoLimit(served.copy(limitPacks = 0, limitLabel = "Limit na paragon"), stringsFor(AppLanguage.EN)))
  }

  @Test
  fun `the cheapest offer depends on how much is needed`() {
    val plain = offer("plain", 4.49)
    assertEquals("plain", price(200.0, forThree, plain).second?.id)
    assertEquals("deal", price(600.0, forThree, plain).second?.id)
    // An offer the app attached by itself gives way to a cheaper one.
    val attached = butter(200.0).copy(attachedPromoId = "deal")
    assertEquals("plain", KitchenEngine.attachPromoAndPackSize(attached, listOf(forThree, plain), catalog).attachedPromoId)
    assertEquals(
      "One picked by hand stays", "deal",
      KitchenEngine.attachPromoAndPackSize(attached.copy(isStoreLocked = true), listOf(forThree, plain), catalog).attachedPromoId
    )
  }

  @Test
  fun `the comparison does not count a deal the list is too short for`() {
    val stores = SeedCatalog.stores.filter { it.id == "biedronka" }
    val one = KitchenEngine.compareStoresForShoppingList(listOf(butter(200.0)), stores, listOf(forThree), catalog).single()
    assertEquals(0, one.promoMatchesCount)
    assertEquals(5.99, one.totalPln, 0.001)
    assertFalse(one.lines.single().isDealPrice)
    val three = KitchenEngine.compareStoresForShoppingList(listOf(butter(600.0)), stores, listOf(forThree), catalog).single()
    assertEquals(1, three.promoMatchesCount)
    assertEquals(5.97, three.totalPln, 0.001)
    assertTrue(three.lines.single().isDealPrice)
  }

  @Test
  fun `a price with a condition nobody could read is not counted`() {
    val unclear = offer("deal", 1.35).copy(boxStatus = BoxReadingStatus.UNCLEAR)
    assertTrue(unclear.hasUnclearCondition)
    val (cost, promo) = price(200.0, unclear)
    assertNull(promo)
    assertTrue("The usual price, not 1,35 zł: $cost", cost > 3.0)
    assertEquals(listOf("Є умова, дивіться в газетці"), promoTerms(unclear, stringsFor(AppLanguage.UK)))
  }

  @Test
  fun `thirty percent off a whole line is taken off the usual price`() {
    val line = offer("deal", 0.0).copy(discountPercent = 30, boxStatus = BoxReadingStatus.READ)
    val usual = price(200.0).first
    assertEquals(usual * 0.7, price(200.0, line).first, 0.02)
    assertEquals(listOf("−30% від звичайної ціни"), promoTerms(line, stringsFor(AppLanguage.UK)))
  }

  @Test
  fun `a pack over the daily limit costs the usual price`() {
    assertEquals(5.97 + 3 * 5.99, price(1200.0, forThree.copy(limitPacks = 3)).first, 0.001)
  }

  @Test
  fun `a box picked from the leaflet stays one box when its size changes`() {
    val before = offer("tomatoes", 8.99, ingredient = "tomatoes", pack = 1000.0).copy(productTitlePl = "Pomidory śliwkowe")
    val after = before.copy(packQty = 500.0)
    fun row(name: String, grams: Double) = ShoppingItem(
      id = "t", ingredientId = "tomatoes", namePl = name, nameUk = "Помідор", neededQty = grams, unitCode = UnitCode.GRAM.id,
      aisleId = AisleCategory.VEG_FRUIT.id, attachedPromoId = before.id, isStoreLocked = true
    )
    fun needed(row: ShoppingItem) = KitchenEngine.inNewPacks(listOf(row), listOf(before), listOf(after)).single().neededQty
    assertEquals(500.0, needed(row("Pomidory śliwkowe", 1000.0)), 0.0)
    assertEquals(1000.0, needed(row("Pomidory śliwkowe", 2000.0)), 0.0)
    assertEquals("A weight somebody typed", 700.0, needed(row("Pomidory śliwkowe", 700.0)), 0.0)
    assertEquals("What a recipe needs", 1000.0, needed(row("Pomidor", 1000.0)), 0.0)
  }

  @Test
  fun `a price that starts next week does not lower today's basket`() {
    val next = offer("next", 1.99).copy(startsAt = "2026-12-28", endsAt = "2027-01-03", validLabel = "Od 28.12")
    assertEquals(price(200.0).first, price(200.0, next).first, 0.001)
    assertEquals(1.99, price(200.0, next.copy(validLabel = "Do 03.01")).first, 0.001)
  }
}

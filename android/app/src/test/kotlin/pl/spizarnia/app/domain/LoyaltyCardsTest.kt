package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.model.UnitCode

class LoyaltyCardsTest {

  private fun butter(store: String, card: String) = StorePromo(
    id = "butter_$store", storeId = store, ingredientId = "butter",
    productTitlePl = "Masło ekstra 200 g", productTitleUk = "Масло 200 г",
    packQty = 200.0, packUnitCode = UnitCode.GRAM.id,
    promoPrice = 1.99, regularPrice = 5.99, discountPercent = 66, loyaltyCard = card
  )

  private fun best(promos: List<StorePromo>) =
    KitchenEngine.bestPromoForNeed("butter", 200.0, UnitCode.GRAM, promos, SeedCatalog.ingredients)

  @Test
  fun `without the card the usual price is counted`() {
    val offers = listOf(butter("biedronka", "Moja Biedronka"))
    val without = LoyaltyCards.mark(offers, setOf("biedronka"))
    assertTrue(without.single().cardMissing)
    assertNull(best(without))
    val again = LoyaltyCards.mark(without, emptySet())
    assertFalse(again.single().cardMissing)
    assertEquals("butter_biedronka", best(again)?.id)
  }

  @Test
  fun `only an offer that needs the card of that shop is left out`() {
    val marked = LoyaltyCards.mark(
      listOf(butter("biedronka", ""), butter("lidl", "Lidl Plus")),
      setOf("biedronka")
    )
    assertEquals(listOf(false, false), marked.map { it.cardMissing })
  }

  @Test
  fun `the shops with a card of their own are named`() {
    assertTrue("biedronka" in LoyaltyCards.storesWithCard)
    for (store in LoyaltyCards.storesWithCard) assertTrue(store, LoyaltyCards.cardName(store).isNotBlank())
  }
}

package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.StorePromo

/** Offers stored before the fix (or sent by the server) still carry the fresh product's id. */
class FreshProduceTest {

  private fun offer(id: String, title: String, price: Double) =
    StorePromo(id, "kaufland", "lemon", title, title, 1000.0, "g", price, price, 0, "Do 10.12")

  private val drink = offer("pr_drink", "Napój gazowany 3 Cytryny Zbyszko", 3.49)
  private val lemons = offer("pr_lemons", "Cytryny Kaufland", 7.99)

  private fun row(attached: String?) = ShoppingItem(
    id = "s1", ingredientId = "lemon", namePl = "Cytryna", nameUk = "Лимон",
    neededQty = 2.0, unitCode = "pcs", aisleId = AisleCategory.VEG_FRUIT.id, attachedPromoId = attached
  )

  @Test
  fun `a drink is never the best offer for lemons`() {
    val best = KitchenEngine.bestPromoForIngredient("lemon", listOf(drink, lemons), SeedCatalog.ingredients)
    assertEquals("pr_lemons", best?.id)
    assertFalse(FreshProduce.isLookalike("juice", drink.productTitlePl))
    assertTrue(FreshProduce.isLookalike("lemon", drink.productTitlePl))
  }

  @Test
  fun `a list row tied to the drink moves to real lemons`() {
    val fixed = KitchenEngine.withoutLookalikeOffers(listOf(row("pr_drink")), listOf(drink, lemons), SeedCatalog.ingredients)
    assertEquals("pr_lemons", fixed.single().attachedPromoId)

    val alone = KitchenEngine.withoutLookalikeOffers(listOf(row("pr_drink")), listOf(drink), SeedCatalog.ingredients)
    assertEquals(null, alone.single().attachedPromoId)
  }

  @Test
  fun `a list row with a real offer is left as it is`() {
    val rows = listOf(row("pr_lemons"), row(null))
    assertEquals(rows, KitchenEngine.withoutLookalikeOffers(rows, listOf(drink, lemons), SeedCatalog.ingredients))
  }
}

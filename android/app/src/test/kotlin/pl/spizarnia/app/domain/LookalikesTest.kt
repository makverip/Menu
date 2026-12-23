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
class LookalikesTest {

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
    assertFalse(Lookalikes.isLookalike("juice", drink.productTitlePl))
    assertTrue(Lookalikes.isLookalike("lemon", drink.productTitlePl))
  }

  @Test
  fun `pate, ready salads and pasta that name a vegetable are not that vegetable`() {
    assertTrue(Lookalikes.isLookalike("tomatoes", "Pasztet drobiowy pomidor Profi"))
    assertTrue(Lookalikes.isLookalike("beetroot", "Lunchbox kasza bulgur słonecznik ser solankowy buraki Vital Fresh"))
    assertTrue(Lookalikes.isLookalike("cherry_tomatoes", "Lunchbox gyros pomidory koktajlowe kukurydza cebula"))
    assertTrue(Lookalikes.isLookalike("mozzarella", "Lunchbox makaron oliwki ser mozzarella kurczak"))
    assertTrue(Lookalikes.isLookalike("spinach", "Makaron świeży szpinak ricotta"))
    assertFalse(Lookalikes.isLookalike("pate_liver", "Pasztet drobiowy pomidor Profi"))
    for (title in listOf("Pomidory malinowe polskie luzem", "Pomidor gałązka", "Pomidory śliwkowe")) {
      assertFalse(title, Lookalikes.isLookalike("tomatoes", title))
    }
    assertFalse(Lookalikes.isLookalike("beetroot", "Buraki czerwone gotowane Warzywniak"))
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

  private fun milk(id: String, ingredientId: String, title: String, price: Double) =
    StorePromo(id, "lidl", ingredientId, title, title, 1000.0, "ml", price, price, 0, "Do 31.12")

  private val formula = milk("pr_bebiko", "", "Mleko Bebiko 2", 32.99)
  private val realMilk = milk("pr_milk", "milk", "Mleko UHT Łaciate 2%", 3.49)
  private fun milkRow(name: String, isLocked: Boolean) = ShoppingItem(
    id = "s2", ingredientId = "milk", namePl = name, nameUk = name, neededQty = 1000.0, unitCode = "ml",
    aisleId = AisleCategory.DAIRY_EGGS.id, attachedPromoId = "pr_bebiko", assignedStoreId = "lidl".takeIf { isLocked }, isStoreLocked = isLocked
  )

  @Test
  fun `a milk row tied to baby formula moves to real milk`() {
    for (isLocked in listOf(false, true)) {
      val row = KitchenEngine.attachPromoAndPackSize(milkRow("Mleko", isLocked), listOf(formula, realMilk), SeedCatalog.ingredients)
      assertEquals("pr_milk", row.attachedPromoId)
      assertEquals("milk", row.ingredientId)
    }
  }

  @Test
  fun `formula picked from the leaflet stays on the list but is not milk`() {
    val picked = milkRow("Mleko Bebiko 2", isLocked = true)
    val row = KitchenEngine.attachPromoAndPackSize(picked, listOf(formula, realMilk), SeedCatalog.ingredients)
    assertEquals("pr_bebiko", row.attachedPromoId)
    assertEquals(null, row.ingredientId)

    // Offers stored before the fix still call it milk, and an old one may be gone from the feed.
    val stored = KitchenEngine.withoutLookalikeOffers(listOf(picked), listOf(formula.copy(ingredientId = "milk")), SeedCatalog.ingredients)
    assertEquals("pr_bebiko" to null, stored.single().attachedPromoId to stored.single().ingredientId)
    assertEquals(null, KitchenEngine.withoutLookalikeOffers(listOf(picked), emptyList(), SeedCatalog.ingredients).single().ingredientId)
  }

  @Test
  fun `formula alone gives nothing to compare the stores by`() {
    val formulaRow = milkRow("Mleko Bebiko 2", isLocked = true).copy(ingredientId = null)
    fun isCompared(vararg rows: ShoppingItem) = KitchenEngine
      .compareStoresForShoppingList(rows.toList(), SeedCatalog.stores, listOf(formula, realMilk), SeedCatalog.ingredients)
      .any { it.hasComparedDeal }
    assertEquals(false, isCompared(formulaRow))
    assertEquals(true, isCompared(formulaRow, milkRow("Mleko", isLocked = false).copy(id = "s3", attachedPromoId = null)))
  }

  @Test
  fun `a receipt line or a scanned box of formula is not milk`() {
    for (title in listOf("MLEKO BEBIKO 2 550G A", "BEBILON 2 PRONUTRA 800G", "Mleko następne HiPP 2 Bio Combiotik", "Mleko modyfikowane NAN Optipro 2")) {
      assertEquals(title, null, PolishReceiptParser.matchProductToCatalog(title, SeedCatalog.ingredients).canonical?.id)
    }
    assertEquals("milk", PolishReceiptParser.matchProductToCatalog("MLEKO UHT 3,2% 1L A", SeedCatalog.ingredients).canonical?.id)
  }
}

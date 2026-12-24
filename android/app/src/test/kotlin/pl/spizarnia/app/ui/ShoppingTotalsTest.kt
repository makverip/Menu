package pl.spizarnia.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.StorePromo

/** What the list shows right after a tap, before anything else is worked out. */
class ShoppingTotalsTest {
  private fun promo(storeId: String, ingredientId: String, price: Double) = StorePromo(
    id = "$storeId-$ingredientId", storeId = storeId, ingredientId = ingredientId, productTitlePl = ingredientId,
    productTitleUk = ingredientId, packQty = 1.0, packUnitCode = "pcs", promoPrice = price, regularPrice = 0.0,
    discountPercent = 0
  )

  private fun row(ingredientId: String, qty: Double = 1.0) = ShoppingItem(
    id = "row-$ingredientId", ingredientId = ingredientId, namePl = ingredientId, nameUk = ingredientId,
    neededQty = qty, unitCode = "pcs", aisleId = "pantry"
  )

  private val promos = listOf(
    promo("biedronka", "butter", 1.0), promo("biedronka", "coffee", 2.0),
    promo("kaufland", "oil", 1.0), promo("kaufland", "hard_cheese", 1.0)
  )

  private fun state(split: Boolean) = KitchenUiState(
    promos = promos,
    selectedStoreId = "kaufland",
    isMultiStoreSplitEnabled = split,
    splitAllowedStoreIds = setOf("biedronka", "kaufland"),
    shoppingList = listOf(row("butter"), row("coffee"), row("oil"), row("hard_cheese")),
    sortedStorePromos = promos.filter { it.storeId == "kaufland" }.map { PromoWithUsage(it, 0, false) }
  ).withShoppingTotals()

  private fun KitchenUiState.shown(id: String) = multiStorePlan!!.reassignedItems.first { it.id == id }

  @Test
  fun `a tick is on the split list at once and the row stays with its shop`() {
    val before = state(split = true)
    assertEquals("biedronka", before.shown("row-butter").assignedStoreId)
    assertEquals(5.0, before.multiStorePlan!!.totalSplitCostPln, 0.001)

    val ticked = before.withTickToggled("row-butter", 7L).withShoppingTotals()
    assertTrue(ticked.shown("row-butter").isChecked)
    assertEquals("biedronka", ticked.shown("row-butter").assignedStoreId)
    assertEquals(4.0, ticked.multiStorePlan!!.totalSplitCostPln, 0.001)
    assertEquals(before.multiStorePlan!!.reassignedItems.map { it.id }, ticked.multiStorePlan!!.reassignedItems.map { it.id })

    val back = ticked.withTickToggled("row-butter", 8L).withShoppingTotals()
    assertFalse(back.shown("row-butter").isChecked)
    assertNull(back.shoppingList.first { it.id == "row-butter" }.assignedStoreId)
    assertEquals(before.multiStorePlan!!.totalSplitCostPln, back.multiStorePlan!!.totalSplitCostPln, 0.001)
  }

  @Test
  fun `ticking things off one by one never moves the others to another shop`() {
    val start = state(split = true).let {
      // Milk has no offer anywhere and butter alone is not worth a second shop: both could move.
      it.copy(shoppingList = it.shoppingList + row("milk"))
    }.withShoppingTotals()
    val shopOf = start.multiStorePlan!!.reassignedItems.associate { it.id to it.assignedStoreId }
    assertEquals(setOf("biedronka", "kaufland"), shopOf.values.toSet())
    for (order in listOf(start.shoppingList, start.shoppingList.reversed())) {
      var s = start
      for (item in order) {
        s = s.withTickToggled(item.id, 1L).withShoppingTotals()
        assertEquals("after ${item.id}", shopOf, s.multiStorePlan!!.reassignedItems.associate { it.id to it.assignedStoreId })
      }
    }
  }

  @Test
  fun `a shop the user chose survives the tick and back`() {
    val start = state(split = true)
    val pinned = start.copy(
      shoppingList = start.shoppingList.map {
        if (it.id == "row-oil") it.copy(assignedStoreId = "biedronka", isStoreLocked = true) else it
      }
    ).withShoppingTotals()
    val back = pinned.withTickToggled("row-oil", 1L).withShoppingTotals().withTickToggled("row-oil", 2L)
    assertEquals("biedronka", back.shoppingList.first { it.id == "row-oil" }.assignedStoreId)
    assertTrue(back.shoppingList.first { it.id == "row-oil" }.isStoreLocked)
  }

  @Test
  fun `in one shop a tick changes the total and nothing about the shop`() {
    val before = state(split = false)
    assertNull(before.multiStorePlan)
    val ticked = before.withTickToggled("row-oil", 1L).withShoppingTotals()
    assertNull(ticked.shoppingList.first { it.id == "row-oil" }.assignedStoreId)
    assertEquals(before.basketEstimate.estimatedTotalPln - 1.0, ticked.basketEstimate.estimatedTotalPln, 0.001)
  }

  @Test
  fun `a new or changed row is on the split list and in the total at once`() {
    val before = state(split = true)
    val more = before.copy(shoppingList = before.shoppingList.map { if (it.id == "row-oil") it.copy(neededQty = 3.0, buyPackQty = 3.0) else it } + row("milk"))
      .withShoppingTotals()
    assertEquals(3.0, more.shown("row-oil").neededQty, 0.0)
    assertEquals("row-milk", more.multiStorePlan!!.reassignedItems.last().id)
    assertTrue(more.multiStorePlan!!.totalSplitCostPln > before.multiStorePlan!!.totalSplitCostPln)
  }

  @Test
  fun `offers are marked while their product is still to buy`() {
    val before = state(split = false)
    assertTrue(before.sortedStorePromos.all { it.isInShoppingList })
    val ticked = before.withTickToggled("row-oil", 1L).withShoppingTotals()
    assertEquals(listOf(false, true), ticked.sortedStorePromos.map { it.isInShoppingList })
    assertEquals(before.sortedStorePromos.map { it.promo }, ticked.sortedStorePromos.map { it.promo })
  }

  @Test
  fun `a shop's tab closes only when it has no row left, ticked or not`() {
    val before = state(split = true).copy(activeShoppingStoreTab = "biedronka").withShoppingTotals()
    assertEquals("biedronka", before.activeShoppingStoreTab)
    val one = before.withTickToggled("row-butter", 1L).withShoppingTotals()
    assertEquals("biedronka", one.activeShoppingStoreTab)
    val all = one.withTickToggled("row-coffee", 2L).withShoppingTotals()
    assertEquals("biedronka", all.activeShoppingStoreTab)
    assertEquals(setOf("row-butter", "row-coffee"), all.shoppingItemsForActiveTab.map { it.id }.toSet())
    val emptied = all.copy(shoppingList = all.shoppingList.filter { !it.isChecked }).withShoppingTotals()
    assertNull(emptied.activeShoppingStoreTab)
  }

  @Test
  fun `a shop's tab does not show what was bought in another shop`() {
    val s = state(split = true).withTickToggled("row-butter", 1L).copy(activeShoppingStoreTab = "kaufland").withShoppingTotals()
    assertEquals(setOf("row-oil", "row-hard_cheese"), s.shoppingItemsForActiveTab.map { it.id }.toSet())
  }

  @Test
  fun `a shared list names the shop its rows are for`() {
    val split = state(split = true)
    val name = split.stores.associate { it.id to it.name }
    val tab = split.copy(activeShoppingStoreTab = "biedronka")
    val one = tab.shoppingShareText(tab.shoppingItemsForActiveTab).lines()
    assertEquals("Spiżarnia · ${name["biedronka"]}", one.first())
    assertTrue(one.any { "butter" in it } && one.none { "oil" in it })
    val all = split.shoppingShareText(split.multiStorePlan!!.reassignedItems).lines()
    assertEquals("Spiżarnia", all.first())
    assertTrue(all.indexOf(name["biedronka"]) in 0 until all.indexOfFirst { "butter" in it })
    assertTrue(all.indexOf(name["kaufland"]) in 0 until all.indexOfFirst { "oil" in it })
  }

  @Test
  fun `only what the dishes depend on asks to compare them again`() {
    val s = state(split = true)
    val ticked = s.withTickToggled("row-oil", 1L)
    assertTrue(ticked.sameKitchenAs(s))
    assertFalse(ticked.sameBasketAs(s))
    assertTrue(s.copy(keepScreenOn = false).let { it.sameKitchenAs(s) && it.sameBasketAs(s) })
    assertFalse(s.copy(pantry = ArrayList(s.pantry)).sameKitchenAs(s))
    assertFalse(s.copy(selectedStoreId = "lidl").let { it.sameKitchenAs(s) || it.sameBasketAs(s) })
  }
}

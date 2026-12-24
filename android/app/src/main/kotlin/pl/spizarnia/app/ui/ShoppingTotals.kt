package pl.spizarnia.app.ui

import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.domain.WeekOffers
import pl.spizarnia.app.model.ShoppingItem

/** Whether two states would give the same totals, shop comparison and split. */
internal fun KitchenUiState.sameBasketAs(other: KitchenUiState): Boolean =
  shoppingList === other.shoppingList && promos === other.promos && stores === other.stores &&
    selectedStoreId == other.selectedStoreId && isMultiStoreSplitEnabled == other.isMultiStoreSplitEnabled &&
    splitAllowedStoreIds == other.splitAllowedStoreIds

/** Whether two states would compare the dishes with the same pantry and the same offers. */
internal fun KitchenUiState.sameKitchenAs(other: KitchenUiState): Boolean =
  pantry === other.pantry && recipes === other.recipes && promos === other.promos &&
    selectedStoreId == other.selectedStoreId

/**
 * Everything that follows from the shopping list alone: the total, the shops compared, the split
 * between them and which offers are already on the list. It takes a few lookups per row, so it is done
 * together with the tap: the tick, the row's price and the total change in the same frame, and the
 * rows never come from a plan made for an older list. The dishes are not touched by any of this.
 */
internal fun KitchenUiState.withShoppingTotals(): KitchenUiState {
  val week = WeekOffers.of(promos)
  val plan = if (isMultiStoreSplitEnabled) {
    KitchenEngine.optimizeMultiStoreSplit(
      shopping = shoppingList,
      stores = stores,
      allowedStoreIds = splitAllowedStoreIds,
      allPromos = promos,
      catalog = SeedCatalog.ingredients,
      fallbackPrimaryStoreId = selectedStoreId
    )
  } else {
    null
  }
  return copy(
    basketEstimate = KitchenEngine.estimateShoppingBasket(
      shopping = shoppingList,
      offers = week.forStore(selectedStoreId),
      catalog = SeedCatalog.ingredients,
      week = week
    ),
    storeBasketSummaries = KitchenEngine.compareStoresForShoppingList(
      shopping = shoppingList,
      stores = stores,
      allPromos = promos,
      catalog = SeedCatalog.ingredients
    ),
    sortedStorePromos = markedInList(sortedStorePromos, shoppingList),
    multiStorePlan = plan,
    // A tab for a store that is no longer in the plan would show an empty list forever.
    // One whose last row was just ticked stays until the basket is emptied.
    activeShoppingStoreTab = activeShoppingStoreTab?.takeIf { tab ->
      plan == null || plan.allocations.any { it.store.id == tab } ||
        shoppingList.any { it.isChecked && it.assignedStoreId == tab }
    }
  )
}

/** [offers] with the "already on the list" mark set for [shopping]; their order does not depend on it. */
private fun markedInList(offers: List<PromoWithUsage>, shopping: List<ShoppingItem>): List<PromoWithUsage> {
  val toBuy = shopping.filter { !it.isChecked }
  val ingredientIds = toBuy.mapNotNullTo(HashSet()) { it.ingredientId?.ifBlank { null } }
  val promoIds = toBuy.mapNotNullTo(HashSet()) { it.attachedPromoId }
  // A card of several products is ticked only for the very product that was picked from it.
  fun inList(o: PromoWithUsage) =
    o.rowIds.any { it in promoIds } || (o.variants.size == 1 && o.variants.first().ingredientId in ingredientIds)
  if (offers.none { it.isInShoppingList != inList(it) }) return offers
  return offers.map { o -> inList(o).let { if (it == o.isInShoppingList) o else o.copy(isInShoppingList = it) } }
}

/**
 * The tick on or off. With the list split between shops, a ticked row remembers the shop it was
 * bought in: the plan covers only what is still to buy, and without this the row would leave its
 * shop's block, and change its price, right under the finger.
 */
internal fun KitchenUiState.withTickToggled(itemId: String, now: Long): KitchenUiState = copy(
  shoppingList = shoppingList.map { item ->
    if (item.id != itemId) return@map item
    val storeId = when {
      item.isStoreLocked -> item.assignedStoreId
      item.isChecked -> null
      isMultiStoreSplitEnabled ->
        multiStorePlan?.reassignedItems?.firstOrNull { it.id == itemId }?.assignedStoreId ?: item.assignedStoreId
      else -> item.assignedStoreId
    }
    item.copy(isChecked = !item.isChecked, assignedStoreId = storeId, updatedAt = now)
  }
)

package pl.spizarnia.app.ui

import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.model.ShoppingItem

/** The list as a message: what is still to buy in the open shop's tab, or under the name of each shop of a split. */
internal fun KitchenUiState.shoppingShareText(toBuy: List<ShoppingItem>): String = buildString {
  fun rows(items: List<ShoppingItem>) = items.forEach { i ->
    appendLine("• ${i.displayName(language)} — ${KitchenEngine.formatQty(i.neededQty, i.unit, language)}")
  }
  val tab = activeShoppingStoreTab.takeIf { isMultiStoreSplitEnabled }
  if (!isMultiStoreSplitEnabled || tab != null) {
    val store = if (tab == null) selectedStore else stores.firstOrNull { it.id == tab }
    appendLine(listOfNotNull("Spiżarnia", store?.name).joinToString(" · "))
    rows(toBuy)
    return@buildString
  }
  appendLine("Spiżarnia")
  val byStore = toBuy.groupBy { item -> stores.firstOrNull { it.id == item.assignedStoreId } }
  for ((store, items) in byStore.entries.sortedBy { it.key == null }) {
    appendLine()
    if (store != null) appendLine(store.name)
    rows(items)
  }
}

package pl.spizarnia.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.data.ProductVisuals
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.domain.StoreOffers
import pl.spizarnia.app.domain.WeekOffers
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.CatalogTarget
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.Store
import pl.spizarnia.app.model.StoreBasketLine
import pl.spizarnia.app.model.StoreBasketSummary
import pl.spizarnia.app.model.UnitCode
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.promoTerms
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

/**
 * Offers that can apply to [item]: the shop the split (or the user) pinned it to, otherwise the
 * shop selected for the whole app.
 */
private fun offersFor(state: KitchenUiState, item: ShoppingItem): StoreOffers =
  WeekOffers.of(state.promos).forStore(item.assignedStoreId ?: state.selectedStoreId)

private fun byAisle(items: List<ShoppingItem>): List<Pair<AisleCategory, List<ShoppingItem>>> =
  AisleCategory.entries
    .sortedBy { it.orderIndex }
    .mapNotNull { aisle -> items.filter { it.aisle == aisle }.takeIf { it.isNotEmpty() }?.let { aisle to it } }

@Composable
fun ShoppingScreen(
  state: KitchenUiState,
  vm: KitchenViewModel
) {
  val lang = state.language
  val str = stringsFor(lang)
  val context = LocalContext.current

  var showCheckedItems by remember { mutableStateOf(false) }
  var showStoreSheet by remember { mutableStateOf(false) }
  var showSplitStoresSheet by remember { mutableStateOf(false) }
  var editingItem by remember { mutableStateOf<ShoppingItem?>(null) }

  val plan = state.multiStorePlan

  // In split mode the rows carry the shop the optimizer picked, so their badges and promos match.
  val visibleItems = if (state.isMultiStoreSplitEnabled) {
    if (state.activeShoppingStoreTab != null) {
      state.shoppingItemsForActiveTab
    } else {
      plan?.reassignedItems ?: state.shoppingList
    }
  } else {
    state.shoppingList
  }

  val unchecked = remember(visibleItems) { visibleItems.filter { !it.isChecked } }
  val checked = remember(state.shoppingList) { state.shoppingList.filter { it.isChecked } }
  val uncheckedTotalCount = state.uncheckedShoppingCount
  val groupedActive = remember(unchecked) { byAisle(unchecked) }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(
        start = Dims.Screen,
        end = Dims.Screen,
        top = 16.dp,
        bottom = if (state.shoppingList.isEmpty()) Dims.TabBottom else 196.dp
      ),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // 1. Title + the shop (or shops) the prices are for
      item(key = "shopping_header") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = str.shoppingTitle,
            style = MaterialTheme.typography.headlineLarge,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
          )
          if (state.isMultiStoreSplitEnabled) {
            StorePill(
              label = str.splitStoresPill(state.splitAllowedStoreIds.size),
              storeId = null,
              onClick = { showSplitStoresSheet = true }
            )
          } else {
            StorePill(
              label = state.selectedStore.name,
              storeId = state.selectedStore.id,
              onClick = { showStoreSheet = true }
            )
          }
        }
      }

      // 2. One shop or several + what it all costs
      item(key = "shopping_estimate_card") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          SegmentedTabBar(
            items = listOf(str.singleStoreModeTab, str.splitStoreModeTab),
            selectedIndex = if (state.isMultiStoreSplitEnabled) 1 else 0,
            onSelect = { vm.setMultiStoreSplitEnabled(it == 1) }
          )
          if (state.isMultiStoreSplitEnabled) {
            // "Is the extra stop worth it?" is the question here; plain savings only without an answer.
            val extra = plan?.extraSavingsVsSingleStorePln ?: 0.0
            val savings = plan?.totalSplitSavingsPln ?: 0.0
            TotalCard(
              label = str.splitTotalLabel,
              total = state.shoppingTotalPln,
              savings = when {
                extra > 0.0 -> str.splitExtraSavings(KitchenEngine.formatPln(extra))
                savings > 0.0 -> str.savingsLabel(KitchenEngine.formatPln(savings))
                else -> ""
              }
            )
          } else {
            val savings = state.basketEstimate.estimatedSavingsPln
            TotalCard(
              label = str.estimatedTotalLabel,
              total = state.shoppingTotalPln,
              savings = if (savings > 0.0) str.savingsLabel(KitchenEngine.formatPln(savings)) else ""
            )
          }
          // Until the leaflet boxes are read, a "buy three" price still passes for the price of one.
          if (state.unreadListDeals > 0) {
            Text(
              text = str.readingDealTerms(state.unreadListDeals),
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary
            )
          }
          val cheapest = state.storeBasketSummaries.firstOrNull()
          if (!state.isMultiStoreSplitEnabled && cheapest != null && state.storeBasketSummaries.any { it.hasComparedDeal }) {
            CompareStoresRow(cheapest, lang, onClick = { showStoreSheet = true })
          }
        }
      }

      if (state.shoppingList.isEmpty()) {
        item(key = "empty_shopping") {
          EmptyStateCard(
            title = str.emptyShoppingTitle,
            body = str.emptyShoppingBody,
            actionText = str.addFromCatalogCta,
            actionIcon = SpizarniaIcons.Plus,
            onAction = { vm.openCatalog(CatalogTarget.SHOPPING) }
          )
        }
      } else {
        // 3. The one way into the catalog
        item(key = "shopping_add_from_catalog") {
          SecondaryGrayButton(
            text = str.addFromCatalogCta,
            leadingIcon = SpizarniaIcons.Plus,
            onClick = { vm.openCatalog(CatalogTarget.SHOPPING) },
            modifier = Modifier.fillMaxWidth()
          )
        }

        // 4. One chip per shop the plan uses
        if (state.isMultiStoreSplitEnabled) {
          item(key = "shopping_store_tabs") {
            LazyRow(
              modifier = Modifier.edgeToEdge(),
              contentPadding = PaddingValues(horizontal = Dims.Screen),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              item(key = "tab_all") {
                AppChip(
                  label = str.allStoresTab(uncheckedTotalCount),
                  selected = state.activeShoppingStoreTab == null,
                  onClick = { vm.setActiveShoppingStoreTab(null) }
                )
              }
              items(plan?.allocations.orEmpty(), key = { "tab_${it.store.id}" }) { alloc ->
                AppChip(
                  label = "${alloc.store.name} · ${KitchenEngine.formatPln(alloc.subtotalPln)}",
                  selected = state.activeShoppingStoreTab == alloc.store.id,
                  storeId = alloc.store.id,
                  onClick = { vm.setActiveShoppingStoreTab(alloc.store.id) }
                )
              }
            }
          }
        }

        // 5. What is still to buy, in the order of the shop's departments
        groupedActive.forEach { (aisle, itemsInAisle) ->
          item(key = "shop_aisle_${aisle.id}") {
            Column(modifier = Modifier.fillMaxWidth()) {
              SectionEyebrow(text = aisle.title(lang), modifier = Modifier.padding(bottom = 4.dp))
              itemsInAisle.forEachIndexed { idx, item ->
                key(item.id) {
                  ShoppingRow(
                    item = item,
                    state = state,
                    lang = lang,
                    onOpen = { editingItem = item },
                    onNudge = { requiredPacks -> vm.applyMultiBuyNudge(item.id, requiredPacks) },
                    onDelete = { vm.deleteShoppingItemWithUndo(item) },
                    onMoveToPantry = { vm.moveShoppingItemToPantryWithUndo(item) }
                  )
                }
                if (idx < itemsInAisle.lastIndex) {
                  HorizontalDivider(thickness = 1.dp, color = LineSubtle)
                }
              }
            }
          }
        }

        // 6. Already in the basket: folded away, the same rows inside
        if (checked.isNotEmpty()) {
          item(key = "in_cart_section") {
            Column(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .clip(AppShapes.Badge)
                  .clickable(role = Role.Button) { showCheckedItems = !showCheckedItems },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = str.inCartHeader(checked.size),
                  style = MaterialTheme.typography.titleSmall,
                  color = TextSecondary
                )
                Icon(
                  imageVector = if (showCheckedItems) SpizarniaIcons.ChevronUp else SpizarniaIcons.ChevronDown,
                  contentDescription = null,
                  tint = TextSecondary,
                  modifier = Modifier.size(20.dp)
                )
              }
              if (showCheckedItems) {
                checked.forEachIndexed { idx, item ->
                  key(item.id) {
                    ShoppingRow(
                      item = item,
                      state = state,
                      lang = lang,
                      onOpen = { editingItem = item },
                      onNudge = {},
                      onDelete = { vm.deleteShoppingItemWithUndo(item) },
                      onMoveToPantry = { vm.moveShoppingItemToPantryWithUndo(item) }
                    )
                  }
                  if (idx < checked.lastIndex) HorizontalDivider(thickness = 1.dp, color = LineSubtle)
                }
              }
              // With everything ticked the main button below does the same thing.
              if (uncheckedTotalCount > 0) {
                Spacer(Modifier.height(8.dp))
                SecondaryGrayButton(
                  text = str.moveBoughtToPantryBtn(checked.size),
                  leadingIcon = SpizarniaIcons.Check,
                  onClick = vm::moveCheckedShoppingToPantry,
                  modifier = Modifier.fillMaxWidth()
                )
              }
            }
          }
        }

        item(key = "shopping_utilities") {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            TextLinkButton(
              text = str.shareListBtn,
              onClick = {
                val shareBody = buildString {
                  appendLine("Spiżarnia · ${state.selectedStore.name}")
                  unchecked.forEach { i ->
                    appendLine("• ${i.displayName(lang)} — ${KitchenEngine.formatQty(i.neededQty, i.unit, lang)}")
                  }
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_TEXT, shareBody)
                }
                context.startActivity(Intent.createChooser(intent, str.shareListBtn))
              }
            )
            TextLinkButton(text = str.clearListBtn, onClick = vm::clearShoppingListWithUndo)
          }
        }
      }
    }

    // The screen's one green button, on its own bar: rows never show through or under it.
    if (state.shoppingList.isNotEmpty()) {
      val allInCart = uncheckedTotalCount == 0 && checked.isNotEmpty()
      BottomActionBar(
        aboveSystemBar = false,
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .navigationBarsPadding()
          .padding(bottom = Dims.BottomNav)
      ) {
        PrimaryGreenButton(
          text = if (allInCart) str.moveBoughtToPantryBtn(checked.size) else str.iAmInStoreBtn,
          onClick = {
            if (allInCart) vm.moveCheckedShoppingToPantry() else vm.setInStoreModeOpen(true)
          },
          modifier = Modifier.fillMaxWidth()
        )
      }
    }
  }

  if (showStoreSheet) {
    StoreSelectorBottomSheet(
      stores = state.stores,
      selectedStoreId = state.selectedStoreId,
      summaries = state.storeBasketSummaries,
      activeItemCount = state.uncheckedShoppingCount,
      unreadDeals = state.unreadListDeals,
      lang = lang,
      onSelect = { id ->
        vm.selectStore(id)
        showStoreSheet = false
      },
      onDismiss = { showStoreSheet = false }
    )
  }

  if (showSplitStoresSheet) {
    SplitStoresBottomSheet(
      stores = state.stores,
      allowedStoreIds = state.splitAllowedStoreIds,
      lang = lang,
      onToggle = { id -> vm.toggleSplitAllowedStore(id) },
      onDismiss = { showSplitStoresSheet = false }
    )
  }

  editingItem?.let { item ->
    ShoppingItemSheet(
      item = item,
      state = state,
      lang = lang,
      step = vm.stepFor(state, item),
      onDismiss = { editingItem = null },
      onSave = { qty, unit, storeId ->
        vm.updateShoppingItemDetails(item.id, qty, unit, storeId, storeId != null)
        editingItem = null
      },
      onDelete = {
        vm.deleteShoppingItemWithUndo(item)
        editingItem = null
      },
      onUntick = {
        vm.toggleShoppingItemChecked(item.id)
        editingItem = null
      }
    )
  }
}

/** Which shop the prices are for: logo (or a shop icon for several), name, chevron. */
@Composable
private fun StorePill(label: String, storeId: String?, onClick: () -> Unit) {
  Row(
    modifier = Modifier
      .height(Dims.ButtonSmall)
      .clip(AppShapes.Pill)
      .background(BgInput)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(start = if (storeId != null) 8.dp else 14.dp, end = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    if (storeId != null) {
      StoreLogoTile(storeId = storeId, storeName = "", size = 28.dp)
    } else {
      Icon(SpizarniaIcons.Storefront, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(20.dp))
    }
    Text(text = label, style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1)
    Icon(
      imageVector = SpizarniaIcons.ChevronDown,
      contentDescription = null,
      tint = TextSecondary,
      modifier = Modifier.size(18.dp)
    )
  }
}

@Composable
private fun TotalCard(label: String, total: Double, savings: String) {
  AppCard(spacing = 2.dp) {
    Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    Text(
      text = KitchenEngine.formatPln(total),
      style = MaterialTheme.typography.headlineMedium,
      color = TextPrimary
    )
    if (savings.isNotBlank()) {
      Text(text = savings, style = MaterialTheme.typography.titleSmall, color = SoftGreenText)
    }
  }
}

/** Where the whole list is cheapest this week; opens the comparison. */
@Composable
private fun CompareStoresRow(cheapest: StoreBasketSummary, lang: AppLanguage, onClick: () -> Unit) {
  val str = stringsFor(lang)
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(AppShapes.Card)
      .background(BgCard)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(16.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    StoreLogoTile(storeId = cheapest.store.id, storeName = cheapest.store.name)
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(text = str.compareStoresTitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
      Text(
        text = str.cheapestStoreLine(cheapest.store.name, KitchenEngine.formatPln(cheapest.totalPln)),
        style = MaterialTheme.typography.titleSmall,
        color = TextPrimary
      )
    }
    Icon(SpizarniaIcons.ChevronRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
  }
}

/**
 * One thing to buy. Left: what and how much. Right: the price, alone. The quantity stands once and
 * has no buttons around it: tapping the row opens [ShoppingItemSheet], where − and + are big.
 *
 * On the list the row is swiped: to the right to delete it, to the left ([onMoveToPantry]) once it is
 * at home. Ticking ([onToggleChecked]) is for the shop only, where [large] makes everything you look
 * at or touch while walking bigger, not only the row.
 */
@Composable
private fun ShoppingRow(
  item: ShoppingItem,
  state: KitchenUiState,
  lang: AppLanguage,
  onOpen: () -> Unit,
  onNudge: (Int) -> Unit,
  onDelete: () -> Unit,
  onToggleChecked: (() -> Unit)? = null,
  onMoveToPantry: (() -> Unit)? = null,
  large: Boolean = false,
  showStore: Boolean = true
) {
  val str = stringsFor(lang)

  val offers = offersFor(state, item)
  val (estPrice, promo) = remember(item, offers) {
    KitchenEngine.estimateShoppingItemPrice(item, offers, SeedCatalog.ingredients)
  }
  val packs = remember(item, promo) {
    if (promo != null) KitchenEngine.packsNeededForMissing(item.neededQty, item.unit, promo) else 1
  }
  // "Add one more pack and the till honours 2+2" — the nudge that otherwise gets missed at the shelf.
  val nudge = remember(packs, promo, item.ingredientId, item.isChecked) {
    promo?.takeIf { !item.isChecked }?.let {
      KitchenEngine.calculatePromoCost(
        packs,
        it,
        KitchenEngine.referencePackPrice(item.ingredientId, SeedCatalog.ingredients)
      ).nudge
    }
  }
  // One pack of butter "1,99 zł przy zakupie 3" is charged 5,99 zł: the row says what the deal takes.
  val shortOfDeal = promo?.takeIf { it.isMultiBuy && !KitchenEngine.dealApplies(packs, it) }
  val badge = if (shortOfDeal != null) "" else promo?.badgeText(lang).orEmpty()
  val dealNotes = if (promo == null || item.isChecked) emptyList() else listOfNotNull(
    shortOfDeal?.let { p ->
      listOfNotNull(
        if (p.hasPrice) KitchenEngine.formatPln(p.promoPrice) else p.badgeText(lang),
        promoTerms(p, str).firstOrNull()
      ).joinToString(if (p.hasPrice) " " else " · ")
    },
    if (promo.needsLoyaltyCard) str.onlyWithCard(promo.loyaltyCard) else null
  )
  // The split assigns a shop to every active row, and a hand-pinned row keeps its own.
  val assignedStore = remember(item.assignedStoreId, state.stores, showStore) {
    item.assignedStoreId?.takeIf { showStore }?.let { id -> state.stores.firstOrNull { it.id == id } }
  }
  val visualKey = remember(item.ingredientId, item.namePl, item.nameUk, item.aisleId) {
    ProductVisuals.resolveKey(item.ingredientId, item.namePl, item.nameUk, item.aisle)
  }
  // "Молоко 1 л · Mleko UHT Łaciate 3,2%": the short half is the row title, the Polish shelf name
  // is in the sheet.
  val fullName = item.displayName(lang)
  val shortName = remember(fullName) { fullName.substringBefore(" · ").trim().ifBlank { fullName } }
  val dim = item.isChecked

  SwipeableRow(
    itemKey = item.id,
    toRight = deleteSwipe(str.deleteBtn, onDelete),
    toLeft = onMoveToPantry?.let {
      SwipeAction(
        icon = SpizarniaIcons.PantryJar,
        label = str.swipeToPantry,
        armedColor = AccentGreen,
        iconColor = AccentGreen,
        onSwiped = it
      )
    },
    minHeight = if (large) 88.dp else 68.dp
  ) {
    if (onToggleChecked != null) {
      // The tick zone is the whole left end of the row, not just the little square.
      Box(
        modifier = Modifier
          .size(width = if (large) 44.dp else 36.dp, height = if (large) 72.dp else 56.dp)
          .clickable(role = Role.Checkbox, onClick = onToggleChecked),
        contentAlignment = Alignment.CenterStart
      ) {
        SpizarniaCheckbox(checked = item.isChecked, onToggle = onToggleChecked, size = if (large) 28.dp else 24.dp)
      }
    }

    Row(
      modifier = Modifier
        .weight(1f)
        .heightIn(min = if (large) 88.dp else 68.dp)
        .clickable(role = Role.Button, onClick = onOpen)
        .padding(vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      ProductThumb(
        imageUrl = item.imageUrl.ifBlank { promo?.imageUrl.orEmpty() },
        visualKey = visualKey,
        aisle = item.aisle,
        size = if (large) 60.dp else Dims.ProductPhoto
      )

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = shortName,
          fontFamily = InterFamily,
          fontSize = if (large) 18.sp else 16.sp,
          lineHeight = if (large) 23.sp else 21.sp,
          fontWeight = FontWeight.Medium,
          color = if (dim) TextTertiary else TextPrimary,
          textDecoration = if (dim) TextDecoration.LineThrough else null,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = listOfNotNull(
            KitchenEngine.formatQty(item.buyPackQty, item.buyPackUnit, lang),
            assignedStore?.name
          ).joinToString(" · "),
          fontFamily = InterFamily,
          fontSize = if (large) 16.sp else 14.sp,
          lineHeight = if (large) 21.sp else 18.sp,
          color = if (dim) TextTertiary else TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        dealNotes.forEach { line ->
          Text(
            text = line,
            fontFamily = InterFamily,
            fontSize = if (large) 16.sp else 14.sp,
            lineHeight = if (large) 21.sp else 18.sp,
            color = TextSecondary
          )
        }
        if (nudge != null) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
              .padding(top = 4.dp)
              .height(Dims.Pill)
              .clip(AppShapes.Pill)
              .background(BgInput)
              .clickable(role = Role.Button) { onNudge(nudge.requiredPacks) }
              .padding(horizontal = 12.dp)
          ) {
            Icon(SpizarniaIcons.Sparkle, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(14.dp))
            Text(
              text = str.multiBuyNudgeChip(
                if (lang == AppLanguage.PL) nudge.badgeLabelPl else nudge.badgeLabelUk,
                nudge.extraPacksNeeded
              ),
              style = MaterialTheme.typography.labelSmall,
              color = TextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }

      Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // A leaflet item with no printed price: never pass a generic shelf estimate off as the
        // discount the shop promised.
        val isUnpricedPromo = promo != null && ((!promo.hasPrice && !promo.isMultiBuy) || !promo.isCountable)
        val price = when {
          isUnpricedPromo && estPrice > 0.0 -> "~${KitchenEngine.formatPln(estPrice)}"
          isUnpricedPromo -> str.priceInLeaflet
          estPrice > 0.0 -> KitchenEngine.formatPln(estPrice)
          else -> ""
        }
        if (price.isNotBlank()) {
          Text(
            text = price,
            fontFamily = ManropeFamily,
            fontSize = if (isUnpricedPromo && estPrice <= 0.0) 12.sp else 16.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (dim || isUnpricedPromo) TextSecondary else TextPrimary,
            maxLines = 1
          )
        }
        if (badge.isNotBlank() && !dim) PromoBadgeChip(text = badge)
      }
    }
  }
}

/**
 * Walking around the shop. Rows are grouped the way the shop is, and a ticked one stays where it is,
 * crossed out: nothing slides under the finger, and a second tap takes the tick back.
 */
@Composable
fun InStoreModeScreen(
  state: KitchenUiState,
  vm: KitchenViewModel
) {
  val lang = state.language
  val str = stringsFor(lang)

  val activeTabStoreId = state.activeShoppingStoreTab.takeIf { state.isMultiStoreSplitEnabled }
  val sourceItems = if (activeTabStoreId != null) {
    // The tab holds only what is still to buy; keep what was ticked off for this shop in view.
    val open = state.shoppingItemsForActiveTab
    open + state.shoppingList.filter { item ->
      item.isChecked && item.assignedStoreId == activeTabStoreId && open.none { it.id == item.id }
    }
  } else if (state.isMultiStoreSplitEnabled) {
    val planned = state.multiStorePlan?.reassignedItems ?: state.shoppingList
    planned + state.shoppingList.filter { item -> planned.none { it.id == item.id } }
  } else {
    state.shoppingList
  }
  val checkedCount = sourceItems.count { it.isChecked }

  // Several shops at once: one block per shop. One shop: its logo stands in the header instead.
  val byStore: List<Pair<Store?, List<ShoppingItem>>> =
    if (state.isMultiStoreSplitEnabled && activeTabStoreId == null) {
      val known = state.stores.mapNotNull { store ->
        sourceItems.filter { it.assignedStoreId == store.id }.takeIf { it.isNotEmpty() }?.let { store to it }
      }
      val ids = known.mapTo(HashSet()) { it.first.id }
      val rest = sourceItems.filter { it.assignedStoreId !in ids }
      if (rest.isEmpty()) known else known + (null to rest)
    } else {
      listOf(null to sourceItems)
    }
  val headerStore = when {
    activeTabStoreId != null -> state.stores.firstOrNull { it.id == activeTabStoreId }
    state.isMultiStoreSplitEnabled -> null
    else -> state.selectedStore
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
      .statusBarsPadding()
  ) {
    SubScreenHeader(
      title = str.iAmInStoreBtn,
      subtitle = str.inStoreProgress(checkedCount, sourceItems.size),
      backDescription = str.exitStoreModeBtn,
      onBack = { vm.setInStoreModeOpen(false) },
      trailing = headerStore?.let { store -> { StoreLogoTile(storeId = store.id, storeName = store.name) } }
    )
    HorizontalDivider(thickness = 1.dp, color = LineSubtle)

    LazyColumn(
      modifier = Modifier.weight(1f),
      contentPadding = PaddingValues(start = Dims.Screen, end = Dims.Screen, top = 16.dp, bottom = 24.dp)
    ) {
      byStore.forEachIndexed { index, (store, items) ->
        if (store != null) {
          item(key = "instore_store_${store.id}") {
            Row(
              modifier = Modifier.padding(top = if (index == 0) 0.dp else 24.dp, bottom = 12.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              StoreLogoTile(storeId = store.id, storeName = "")
              Text(text = store.name, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            }
          }
        }
        inStoreRows(prefix = store?.id.orEmpty(), items = items, state = state, vm = vm, lang = lang)
      }
    }

    // One button in one place. It waits, switched off, until something is in the basket; leaving
    // the shop is the arrow at the top.
    BottomActionBar {
      PrimaryGreenButton(
        text = str.moveBoughtToPantryBtn(checkedCount),
        leadingIcon = SpizarniaIcons.Check,
        enabled = checkedCount > 0,
        onClick = vm::moveCheckedShoppingToPantry,
        modifier = Modifier.fillMaxWidth()
      )
    }
  }
}

private fun LazyListScope.inStoreRows(
  prefix: String,
  items: List<ShoppingItem>,
  state: KitchenUiState,
  vm: KitchenViewModel,
  lang: AppLanguage
) {
  byAisle(items).forEachIndexed { index, (aisle, inAisle) ->
    item(key = "instore_${prefix}_${aisle.id}") {
      SectionEyebrow(
        text = aisle.title(lang),
        modifier = Modifier.padding(top = if (index == 0) 0.dp else 20.dp, bottom = 4.dp)
      )
    }
    items(inAisle, key = { it.id }) { item ->
      Column {
        ShoppingRow(
          item = item,
          state = state,
          lang = lang,
          onToggleChecked = { vm.toggleShoppingItemChecked(item.id) },
          onOpen = { vm.toggleShoppingItemChecked(item.id) },
          onNudge = { requiredPacks -> vm.applyMultiBuyNudge(item.id, requiredPacks) },
          onDelete = { vm.deleteShoppingItemWithUndo(item) },
          large = true,
          showStore = false
        )
        if (item.id != inAisle.last().id) HorizontalDivider(thickness = 1.dp, color = LineSubtle)
      }
    }
  }
}

/** Quantity, unit and shop of one row, plus the leaflet picture to recognise the product by. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShoppingItemSheet(
  item: ShoppingItem,
  state: KitchenUiState,
  lang: AppLanguage,
  step: Pair<Double, UnitCode>,
  onDismiss: () -> Unit,
  onSave: (Double, UnitCode, String?) -> Unit,
  onDelete: () -> Unit,
  onUntick: () -> Unit
) {
  val str = stringsFor(lang)
  val promo = remember(item, state.promos) {
    KitchenEngine.estimateShoppingItemPrice(item, offersFor(state, item), SeedCatalog.ingredients).second
  }
  val photoUrl = item.imageUrl.ifBlank { promo?.imageUrl.orEmpty() }
  val visualKey = remember(item.ingredientId, item.namePl, item.nameUk, item.aisleId) {
    ProductVisuals.resolveKey(item.ingredientId, item.namePl, item.nameUk, item.aisle)
  }
  // The same number the row shows. What the recipes ask for is only a note when it is less.
  val buyQty = item.buyPackQty
  val buyUnit = item.buyPackUnit
  val needsLess = KitchenEngine.formatQty(item.neededQty, item.unit, lang) != KitchenEngine.formatQty(buyQty, buyUnit, lang)
  val fullName = item.displayName(lang)
  val promoTitle = promo?.productTitle(lang).orEmpty()
  val note = listOfNotNull(
    promoTitle.takeIf { it.isNotBlank() && it != fullName },
    if (needsLess) str.neededQtyNote(KitchenEngine.formatQty(item.neededQty, item.unit, lang)) else null
  ).joinToString("\n")

  var chosenStoreId by remember(item.id) {
    mutableStateOf(item.assignedStoreId?.takeIf { item.isStoreLocked })
  }

  QuantitySheet(
    title = fullName,
    note = note,
    initialQty = buyQty,
    initialUnit = buyUnit,
    lang = lang,
    photoUrl = photoUrl,
    thumb = if (photoUrl.isBlank()) {
      { ProductThumb(visualKey = visualKey, aisle = item.aisle, size = 56.dp) }
    } else {
      null
    },
    step = { unit ->
      if (KitchenEngine.areUnitsCompatible(unit, step.second)) {
        KitchenEngine.fromBaseUnit(KitchenEngine.toBaseUnit(step.first, step.second), unit)
      } else {
        unit.smartStep
      }
    },
    onDismiss = onDismiss,
    onDelete = onDelete,
    onSave = { qty, unit ->
      // An untouched quantity keeps what the recipes really need, so only the shop changes.
      if (qty == buyQty && unit == buyUnit) onSave(item.neededQty, item.unit, chosenStoreId)
      else onSave(qty, unit, chosenStoreId)
    }
  ) {
    // Ticked by mistake: with everything in the basket there is no way back into the shop screen.
    if (item.isChecked) {
      SecondaryGrayButton(text = str.backToListBtn, onClick = onUntick, modifier = Modifier.fillMaxWidth())
    }
    if (promo != null) {
      PromoOfferSummary(promo, lang)
      if (promo.leafletPageUrl.isNotBlank()) {
        var isLeafletOpen by remember { mutableStateOf(false) }
        ShowInLeafletButton(lang, onClick = { isLeafletOpen = true })
        if (isLeafletOpen) LeafletPageDialog(promo, lang, onDismiss = { isLeafletOpen = false })
      }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      SectionEyebrow(text = str.pinToStoreLabel)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        AppChip(label = str.autoStoreOption, selected = chosenStoreId == null, onClick = { chosenStoreId = null })
        state.stores.forEach { store ->
          AppChip(
            label = store.name,
            selected = chosenStoreId == store.id,
            storeId = store.id,
            onClick = { chosenStoreId = store.id }
          )
        }
      }
    }
  }
}

/** Which chains the split may use — "do których sklepów wejdziesz". */
@Composable
fun SplitStoresBottomSheet(
  stores: List<Store>,
  allowedStoreIds: Set<String>,
  lang: AppLanguage,
  onToggle: (String) -> Unit,
  onDismiss: () -> Unit
) {
  AppSheet(onDismiss = onDismiss, title = stringsFor(lang).splitPickStoresTitle, spacing = 8.dp) {
    stores.forEach { store ->
      StoreChoiceRow(
        store = store,
        subtitle = store.subtitle(lang),
        checked = store.id in allowedStoreIds,
        onClick = { onToggle(store.id) }
      )
    }
  }
}

/**
 * Picks the shop. With something on the list it is also the comparison: every store's total for the
 * whole list, the cheapest first, each opening into the prices it is made of.
 */
@Composable
fun StoreSelectorBottomSheet(
  stores: List<Store>,
  selectedStoreId: String,
  summaries: List<StoreBasketSummary>,
  activeItemCount: Int,
  unreadDeals: Int,
  lang: AppLanguage,
  onSelect: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val str = stringsFor(lang)
  if (summaries.none { it.hasComparedDeal }) {
    AppSheet(onDismiss = onDismiss, title = str.myStoreRow, spacing = 8.dp) {
      stores.forEach { store ->
        StoreChoiceRow(
          store = store,
          subtitle = store.subtitle(lang),
          selected = store.id == selectedStoreId,
          onClick = { onSelect(store.id) }
        )
      }
    }
    return
  }

  val cheapestTotal = summaries.minOf { it.totalPln }
  var openedStoreId by rememberSaveable { mutableStateOf<String?>(null) }
  AppSheet(onDismiss = onDismiss, title = str.compareStoresTitle, subtitle = str.compareStoresHint, spacing = 8.dp) {
    val unpriced = activeItemCount - summaries.first().lines.size
    val caveats = listOfNotNull(
      if (unreadDeals > 0) str.readingDealTerms(unreadDeals) else null,
      if (unpriced > 0) str.itemsWithoutPrice(unpriced) else null
    )
    caveats.forEach { Text(text = it, style = MaterialTheme.typography.bodyMedium, color = TextSecondary) }
    summaries.forEachIndexed { index, summary ->
      val store = summary.store
      val opened = openedStoreId == store.id
      StoreChoiceRow(
        store = store,
        subtitle = str.dealsOfTotal(summary.lines.count { it.isDealPrice }, summary.lines.size),
        selected = store.id == selectedStoreId,
        isCompact = true,
        onClick = { onSelect(store.id) },
        trailing = {
          val extra = summary.totalPln - cheapestTotal
          // Most of the sum is the usual price, so a few groszy say nothing.
          val isTie = extra < STORE_TOTAL_TIE_PLN
          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "~${KitchenEngine.formatPln(summary.totalPln)}",
              fontFamily = ManropeFamily,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 16.sp,
              color = TextPrimary
            )
            Text(
              text = when {
                index == 0 -> str.cheapestTag
                isTie -> str.aboutTheSameTag
                else -> "+${KitchenEngine.formatPln(extra)}"
              },
              style = MaterialTheme.typography.labelMedium,
              color = if (isTie) SoftGreenText else TextSecondary
            )
          }
          Box(
            modifier = Modifier
              .size(width = 32.dp, height = Dims.ButtonSmall)
              .clip(AppShapes.Badge)
              .clickable(role = Role.Button) { openedStoreId = if (opened) null else store.id },
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = if (opened) SpizarniaIcons.ChevronUp else SpizarniaIcons.ChevronDown,
              contentDescription = str.showStorePrices,
              tint = TextSecondary,
              modifier = Modifier.size(20.dp)
            )
          }
        }
      )
      if (opened) {
        Column(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          summary.lines.sortedBy { !it.isDealPrice }.forEach { line -> StoreBasketLineRow(line, lang) }
        }
      }
    }
  }
}

/** Totals closer than this are the same for a shopper: the sums are estimates. */
private const val STORE_TOTAL_TIE_PLN = 1.0

@Composable
private fun StoreBasketLineRow(line: StoreBasketLine, lang: AppLanguage) {
  val str = stringsFor(lang)
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = line.item.displayName(lang),
        style = MaterialTheme.typography.bodyMedium,
        color = TextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        // Butter for one pack is not "1,99 zł przy zakupie 3": the price beside it is the usual one.
        text = line.promo?.let { p ->
          if (line.isDealPrice) p.productTitlePl else "${str.dealFromPacks(p.minBuyQty)} · ${p.productTitlePl}"
        } ?: str.usualPriceLabel,
        style = MaterialTheme.typography.labelMedium,
        color = if (line.isDealPrice) SoftGreenText else TextTertiary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
    Text(
      text = KitchenEngine.formatPln(line.pricePln),
      fontFamily = ManropeFamily,
      fontWeight = if (line.isDealPrice) FontWeight.ExtraBold else FontWeight.Normal,
      fontSize = 14.sp,
      color = if (line.isDealPrice) TextPrimary else TextSecondary
    )
  }
}

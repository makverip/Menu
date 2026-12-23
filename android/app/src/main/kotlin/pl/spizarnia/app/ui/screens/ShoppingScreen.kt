package pl.spizarnia.app.ui.screens

import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import pl.spizarnia.app.data.ProductVisuals
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.CatalogTarget
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.Store
import pl.spizarnia.app.model.StoreBasketLine
import pl.spizarnia.app.model.StoreBasketSummary
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.model.UnitCode
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.promoTerms
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

/**
 * Promos that can apply to [item]: the shop the split (or the user) pinned it to, otherwise the
 * shop selected for the whole app.
 */
private fun promosForItem(state: KitchenUiState, item: ShoppingItem): List<StorePromo> {
  val storeId = item.assignedStoreId ?: state.selectedStoreId
  return state.promos.filter { it.storeId == storeId }
}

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

  val groupedActive = remember(unchecked) {
    AisleCategory.entries
      .sortedBy { it.orderIndex }
      .mapNotNull { aisle ->
        val items = unchecked.filter { it.aisle == aisle }
        if (items.isEmpty()) null else aisle to items
      }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(
        start = 20.dp,
        end = 20.dp,
        top = 16.dp,
        bottom = 172.dp
      ),
      verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
      // 1. Header: H1 "Список" + store pill (or split filter) + the green "add product" button
      item(key = "shopping_header") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = str.shoppingTitle,
            style = MaterialTheme.typography.headlineLarge,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
          )
          Spacer(Modifier.width(10.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            if (state.isMultiStoreSplitEnabled) {
              Row(
                modifier = Modifier
                  .height(44.dp)
                  .clip(CircleShape)
                  .background(BgInput)
                  .clickable { showSplitStoresSheet = true }
                  .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Icon(
                  imageVector = SpizarniaIcons.Sliders,
                  contentDescription = str.splitPickStoresTitle,
                  tint = TextPrimary,
                  modifier = Modifier.size(18.dp)
                )
                Text(
                  text = state.splitAllowedStoreIds.size.toString(),
                  fontFamily = ManropeFamily,
                  fontSize = 14.sp,
                  fontWeight = FontWeight.ExtraBold,
                  color = TextPrimary
                )
              }
            } else {
              Row(
                modifier = Modifier
                  .height(44.dp)
                  .clip(CircleShape)
                  .background(BgInput)
                  .clickable { showStoreSheet = true }
                  .padding(start = 6.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                StoreLogoTile(
                  storeId = state.selectedStore.id,
                  storeName = state.selectedStore.name,
                  size = 32.dp,
                  padding = 4.dp,
                  isCircular = true
                )
                Icon(
                  imageVector = SpizarniaIcons.ChevronDown,
                  contentDescription = state.selectedStore.name,
                  tint = TextSecondary,
                  modifier = Modifier.size(18.dp)
                )
              }
            }

            Box(
              modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(AccentGreen)
                .clickable { vm.openCatalog(CatalogTarget.SHOPPING) },
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = SpizarniaIcons.Plus,
                contentDescription = str.addFromCatalogCta,
                tint = OnAccentDark,
                modifier = Modifier.size(22.dp)
              )
            }
          }
        }
      }

      // 2. Mode switch + basket / multi-store summary
      item(key = "shopping_estimate_card") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          SegmentedTabBar(
            items = listOf(str.singleStoreModeTab, str.splitStoreModeTab),
            selectedIndex = if (state.isMultiStoreSplitEnabled) 1 else 0,
            onSelect = { vm.setMultiStoreSplitEnabled(it == 1) }
          )

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(BgCard)
              .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
          ) {
            if (!state.isMultiStoreSplitEnabled) {
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = str.estimatedTotalLabel,
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary
                )
                Text(
                  text = KitchenEngine.formatPln(state.basketEstimate.estimatedTotalPln),
                  fontFamily = ManropeFamily,
                  fontSize = 26.sp,
                  fontWeight = FontWeight.ExtraBold,
                  color = TextPrimary
                )
              }
              if (state.basketEstimate.estimatedSavingsPln > 0.0) {
                Text(
                  text = str.savingsLabel(KitchenEngine.formatPln(state.basketEstimate.estimatedSavingsPln)),
                  fontFamily = InterFamily,
                  fontSize = 14.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = SoftGreenText
                )
              }
            } else {
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = str.splitTotalLabel,
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary
                )
                Text(
                  text = KitchenEngine.formatPln(plan?.totalSplitCostPln ?: 0.0),
                  fontFamily = ManropeFamily,
                  fontSize = 26.sp,
                  fontWeight = FontWeight.ExtraBold,
                  color = TextPrimary
                )
              }
              Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(3.dp)
              ) {
                val splitSavings = plan?.totalSplitSavingsPln ?: 0.0
                if (splitSavings > 0.0) {
                  Text(
                    text = str.savingsLabel(KitchenEngine.formatPln(splitSavings)),
                    fontFamily = InterFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SoftGreenText
                  )
                }
                // The only number that answers "is the extra stop worth it?".
                val extra = plan?.extraSavingsVsSingleStorePln ?: 0.0
                if (extra > 0.0) {
                  Text(
                    text = str.splitExtraSavings(KitchenEngine.formatPln(extra)),
                    fontFamily = ManropeFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = SoftGreenText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
            }
          }

          // Until the leaflet boxes are read, a "buy three" price still passes for the price of one.
          if (state.unreadListDeals > 0) {
            Text(
              text = str.readingDealTerms(state.unreadListDeals),
              style = MaterialTheme.typography.bodySmall,
              color = SoftGreenText,
              modifier = Modifier.padding(horizontal = 18.dp)
            )
          }

          val cheapest = state.storeBasketSummaries.firstOrNull()
          if (!state.isMultiStoreSplitEnabled && cheapest != null && state.storeBasketSummaries.any { it.promoMatchesCount > 0 }) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(BgCard)
                .clickable { showStoreSheet = true }
                .padding(horizontal = 18.dp, vertical = 12.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              StoreLogoTile(
                storeId = cheapest.store.id,
                storeName = cheapest.store.name,
                size = 36.dp,
                cornerRadius = 10.dp
              )
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = str.compareStoresTitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary
                )
                Text(
                  text = str.cheapestStoreLine(cheapest.store.name, KitchenEngine.formatPln(cheapest.totalPln)),
                  fontFamily = InterFamily,
                  fontSize = 14.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = TextPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
              Icon(
                imageVector = SpizarniaIcons.ChevronRight,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(18.dp)
              )
            }
          }
        }
      }

      // 3. Store split tabs: "Усі (N)" + one pill per shop the plan uses
      if (state.isMultiStoreSplitEnabled) {
        item(key = "shopping_store_tabs") {
          LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            item(key = "tab_all") {
              StoreSplitTabPill(
                label = str.allStoresTab(uncheckedTotalCount),
                active = state.activeShoppingStoreTab == null,
                onClick = { vm.setActiveShoppingStoreTab(null) }
              )
            }
            items(plan?.allocations.orEmpty(), key = { "tab_${it.store.id}" }) { alloc ->
              StoreSplitTabPill(
                label = "${alloc.store.name} (${alloc.items.size}) · ${KitchenEngine.formatPln(alloc.subtotalPln)}",
                active = state.activeShoppingStoreTab == alloc.store.id,
                storeId = alloc.store.id,
                onClick = { vm.setActiveShoppingStoreTab(alloc.store.id) }
              )
            }
          }
        }
      }

      if (state.shoppingList.isEmpty()) {
        item(key = "empty_shopping") {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(BgCard)
              .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            Text(
              text = str.emptyShoppingTitle,
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary
            )
            Text(
              text = str.emptyShoppingBody,
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary
            )
            PrimaryGreenButton(
              text = str.addFromCatalogCta,
              leadingIcon = SpizarniaIcons.Plus,
              onClick = { vm.openCatalog(CatalogTarget.SHOPPING) },
              modifier = Modifier.fillMaxWidth()
            )
          }
        }
      } else {
        // 4. A second, always-visible way into the catalog, right above the aisles
        item(key = "shopping_add_from_catalog") {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .height(46.dp)
              .clip(RoundedCornerShape(14.dp))
              .border(1.dp, LineRegular, RoundedCornerShape(14.dp))
              .clickable { vm.openCatalog(CatalogTarget.SHOPPING) }
              .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = SpizarniaIcons.Plus,
              contentDescription = null,
              tint = AccentGreen,
              modifier = Modifier.size(18.dp)
            )
            Text(
              text = str.addFromCatalogCta,
              fontFamily = InterFamily,
              fontSize = 14.sp,
              fontWeight = FontWeight.SemiBold,
              color = TextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        // 5. Aisle-grouped swipeable rows with steppers
        groupedActive.forEach { (aisle, itemsInAisle) ->
          item(key = "shop_aisle_${aisle.id}") {
            Column(modifier = Modifier.fillMaxWidth()) {
              SectionEyebrow(
                text = aisle.title(lang),
                modifier = Modifier.padding(bottom = 2.dp)
              )
              itemsInAisle.forEachIndexed { idx, item ->
                key(item.id) {
                  SwipeableShoppingRow(
                    item = item,
                    state = state,
                    lang = lang,
                    onToggleChecked = { vm.toggleShoppingItemChecked(item.id) },
                    onOpenEdit = { editingItem = item },
                    onIncrement = { vm.incrementShoppingItemPacks(item.id) },
                    onDecrement = { vm.decrementShoppingItemPacks(item.id) },
                    onNudge = { requiredPacks -> vm.applyMultiBuyNudge(item.id, requiredPacks) },
                    onSwipeDelete = { vm.deleteShoppingItemWithUndo(item) }
                  )
                }
                if (idx < itemsInAisle.lastIndex) {
                  HorizontalDivider(thickness = 1.dp, color = LineSubtle)
                }
              }
            }
          }
        }

        // 6. Collapsible "У кошику · N" + Unpack to Pantry
        if (checked.isNotEmpty()) {
          item(key = "in_cart_section") {
            Column(modifier = Modifier.fillMaxWidth()) {
              HorizontalDivider(thickness = 1.dp, color = LineSubtle)
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .clickable { showCheckedItems = !showCheckedItems },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = str.inCartHeader(checked.size),
                  fontFamily = InterFamily,
                  fontSize = 14.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = TextTertiary
                )
                Icon(
                  imageVector = if (showCheckedItems) SpizarniaIcons.ChevronUp else SpizarniaIcons.ChevronDown,
                  contentDescription = null,
                  tint = TextTertiary,
                  modifier = Modifier.size(18.dp)
                )
              }

              if (showCheckedItems) {
                checked.forEach { item ->
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                  ) {
                    SpizarniaCheckbox(
                      checked = true,
                      onToggle = { vm.toggleShoppingItemChecked(item.id) }
                    )
                    Text(
                      text = item.displayName(lang),
                      style = MaterialTheme.typography.bodyLarge,
                      color = TextTertiary,
                      textDecoration = TextDecoration.LineThrough,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f)
                    )
                    Text(
                      text = KitchenEngine.formatQty(item.buyPackQty, item.buyPackUnit, lang),
                      style = MaterialTheme.typography.bodySmall,
                      color = TextTertiary
                    )
                    // Bought-by-mistake items can leave the list without landing in the pantry.
                    Box(
                      modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { vm.deleteShoppingItemWithUndo(item) },
                      contentAlignment = Alignment.Center
                    ) {
                      Icon(
                        imageVector = SpizarniaIcons.Trash,
                        contentDescription = str.deleteBtn,
                        tint = TextTertiary,
                        modifier = Modifier.size(17.dp)
                      )
                    }
                  }
                }
              }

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

        // Utility links (Share / Clear)
        item(key = "shopping_utilities") {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
              text = str.shareListBtn,
              fontFamily = InterFamily,
              fontSize = 13.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = TextSecondary,
              textDecoration = TextDecoration.Underline,
              modifier = Modifier.clickable {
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
            Text(
              text = str.clearListBtn,
              fontFamily = InterFamily,
              fontSize = 13.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = TextTertiary,
              textDecoration = TextDecoration.Underline,
              modifier = Modifier.clickable(onClick = vm::clearShoppingList)
            )
          }
        }
      }
    }

    // Floating Primary Green CTA: "Я в магазині"
    if (state.shoppingList.isNotEmpty()) {
      Box(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(start = 20.dp, end = 20.dp, bottom = 86.dp)
      ) {
        PrimaryGreenButton(
          text = if (uncheckedTotalCount == 0 && checked.isNotEmpty()) {
            str.moveBoughtToPantryBtn(checked.size)
          } else {
            str.iAmInStoreBtn
          },
          onClick = {
            if (uncheckedTotalCount == 0 && checked.isNotEmpty()) {
              vm.moveCheckedShoppingToPantry()
            } else {
              vm.setInStoreModeOpen(true)
            }
          },
          height = 52.dp,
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
      activeItemCount = state.shoppingList.count { !it.isChecked },
      lang = lang,
      onSelect = { id ->
        vm.selectStore(id)
        showStoreSheet = false
      },
      onDismiss = { showStoreSheet = false },
      unreadDeals = state.unreadListDeals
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

  val editTarget = editingItem
  if (editTarget != null) {
    // Re-read from state so the sheet shows the live quantity after a stepper tap.
    val live = state.shoppingList.firstOrNull { it.id == editTarget.id } ?: editTarget
    ShoppingItemEditSheet(
      item = live,
      state = state,
      lang = lang,
      onDismiss = { editingItem = null },
      onSave = { qty, unit, storeId ->
        vm.updateShoppingItemDetails(live.id, qty, unit, storeId, storeId != null)
        editingItem = null
      },
      onDelete = {
        vm.deleteShoppingItemWithUndo(live)
        editingItem = null
      }
    )
  }
}

@Composable
private fun StoreSplitTabPill(
  label: String,
  active: Boolean,
  onClick: () -> Unit,
  storeId: String? = null
) {
  Row(
    modifier = Modifier
      .height(36.dp)
      .clip(CircleShape)
      .background(if (active) TextPrimary else BgInput)
      .clickable(onClick = onClick)
      .padding(start = if (storeId != null) 5.dp else 14.dp, end = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    if (storeId != null) {
      StoreLogoTile(
        storeId = storeId,
        storeName = label,
        size = 20.dp,
        padding = 2.dp,
        isCircular = true
      )
    }
    Text(
      text = label,
      fontFamily = InterFamily,
      fontSize = 13.sp,
      fontWeight = FontWeight.SemiBold,
      color = if (active) OnAccentDark else TextSecondary,
      maxLines = 1
    )
  }
}

/**
 * Shopping row in the shape a delivery app uses: checkbox · product photo · name with store badge,
 * quantity and promo badge · a `− N +` stepper with the price. Swipe right to delete.
 */
@Composable
private fun SwipeableShoppingRow(
  item: ShoppingItem,
  state: KitchenUiState,
  lang: AppLanguage,
  onToggleChecked: () -> Unit,
  onOpenEdit: () -> Unit,
  onIncrement: () -> Unit,
  onDecrement: () -> Unit,
  onNudge: (Int) -> Unit,
  onSwipeDelete: () -> Unit,
  largeTouch: Boolean = false
) {
  val str = stringsFor(lang)
  val density = LocalDensity.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()

  val itemPromos = remember(item, state.promos, state.selectedStoreId) { promosForItem(state, item) }
  val (estPrice, promo) = remember(item, itemPromos) {
    KitchenEngine.estimateShoppingItemPrice(item, itemPromos, SeedCatalog.ingredients)
  }
  val packs = remember(item, promo) {
    if (promo != null) KitchenEngine.packsNeededForMissing(item.neededQty, item.unit, promo) else 1
  }
  // "Add one more pack and the till honours 2+2" — the nudge that otherwise gets missed at the shelf.
  val nudge = remember(packs, promo, item.ingredientId) {
    promo?.let {
      KitchenEngine.calculatePromoCost(
        packs,
        it,
        KitchenEngine.referencePackPrice(item.ingredientId, SeedCatalog.ingredients)
      ).nudge
    }
  }
  // One pack of butter "1,99 zł przy zakupie 3" is charged 5,99 zł: the row says what the deal takes.
  val isShortOfDeal = promo != null && promo.isMultiBuy && !KitchenEngine.dealApplies(packs, promo)
  val badge = if (isShortOfDeal) "" else promo?.badgeText(lang).orEmpty()
  // The split assigns a shop to every active row, and a hand-pinned row keeps its own.
  val assignedStore = remember(item.assignedStoreId, state.stores) {
    item.assignedStoreId?.let { id -> state.stores.firstOrNull { it.id == id } }
  }
  val visualKey = remember(item.ingredientId, item.namePl, item.nameUk, item.aisleId) {
    ProductVisuals.resolveKey(item.ingredientId, item.namePl, item.nameUk, item.aisle)
  }
  // "Молоко 1 л · Mleko UHT Łaciate 3,2%": the short half is the row title, the Polish shelf name
  // belongs on the detail line below it.
  val fullName = item.displayName(lang)
  val shortName = remember(fullName) { fullName.substringBefore(" · ").trim().ifBlank { fullName } }
  val detailName = remember(fullName) {
    if (fullName.contains(" · ")) fullName.substringAfter(" · ").trim() else ""
  }
  val promoTitle = promo?.productTitle(lang).orEmpty()
  val subtitleText = when {
    promo != null && isShortOfDeal -> listOfNotNull(
      if (promo.hasPrice) KitchenEngine.formatPln(promo.promoPrice) else promo.badgeText(lang),
      promoTerms(promo, str).firstOrNull()
    ).joinToString(if (promo.hasPrice) " " else " · ")
    promoTitle.isNotBlank() && promoTitle != fullName && promoTitle != shortName -> promoTitle
    else -> detailName
  }

  val rowHeight = when {
    nudge != null -> if (largeTouch) 100.dp else 94.dp
    largeTouch -> 82.dp
    else -> 74.dp
  }

  val dismissThresholdPx = with(density) { 104.dp.toPx() }
  val offsetX = remember { Animatable(0f) }
  var rowWidthPx by remember { mutableFloatStateOf(0f) }
  var crossedThreshold by remember { mutableStateOf(false) }

  val progress = (offsetX.value / dismissThresholdPx).coerceIn(0f, 1f)

  // The row grows with its content — three lines or a nudge chip must never be clipped — but keeps
  // the comfortable tap height as a floor.
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .defaultMinSize(minHeight = rowHeight)
      .onSizeChanged { rowWidthPx = it.width.toFloat() }
      .clip(RoundedCornerShape(12.dp))
  ) {
    SwipeDeleteReveal(
      revealedPx = offsetX.value,
      progress = progress,
      label = str.deleteBtn,
      modifier = Modifier.matchParentSize()
    )

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .offset { IntOffset(offsetX.value.roundToInt(), 0) }
        .clip(RoundedCornerShape(12.dp))
        .background(BgPrimary)
        .pointerInput(item.id) {
          val velocityTracker = VelocityTracker()
          detectHorizontalDragGestures(
            onDragStart = {
              crossedThreshold = false
              velocityTracker.resetTracking()
            },
            onHorizontalDrag = { change, dragAmount ->
              change.consume()
              velocityTracker.addPosition(change.uptimeMillis, change.position)
              val next = (offsetX.value + dragAmount).coerceAtLeast(0f)
              val nowCrossed = next >= dismissThresholdPx
              if (nowCrossed != crossedThreshold) {
                crossedThreshold = nowCrossed
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              }
              scope.launch { offsetX.snapTo(next) }
            },
            onDragCancel = {
              crossedThreshold = false
              scope.launch { offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
            },
            onDragEnd = {
              val velocityX = velocityTracker.calculateVelocity().x
              val minFlingOffsetPx = dismissThresholdPx * 0.42f
              val shouldDelete = offsetX.value >= dismissThresholdPx ||
                (velocityX > 1100f && offsetX.value >= minFlingOffsetPx)
              if (shouldDelete) {
                val targetOut = if (rowWidthPx > 0f) rowWidthPx else dismissThresholdPx * 3f
                scope.launch {
                  offsetX.animateTo(targetOut, tween(durationMillis = 165))
                  onSwipeDelete()
                }
              } else {
                crossedThreshold = false
                scope.launch { offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
              }
            }
          )
        },
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      // Only the checkbox ticks the item off, so the rest of the row can open the editor.
      SpizarniaCheckbox(
        checked = item.isChecked,
        onToggle = onToggleChecked,
        size = if (largeTouch) 28.dp else 24.dp
      )

      ProductThumb(
        imageUrl = item.imageUrl.ifBlank { promo?.imageUrl.orEmpty() },
        visualKey = visualKey,
        aisle = item.aisle,
        size = 42.dp
      )

      Column(
        modifier = Modifier
          .weight(1f)
          .clickable(onClick = onOpenEdit)
          .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        // Always what the user added — the promo wording goes on the line below.
        Text(
          text = shortName,
          fontFamily = InterFamily,
          fontSize = if (largeTouch) 16.5.sp else 15.sp,
          fontWeight = FontWeight.Medium,
          color = if (item.isChecked) TextTertiary else TextPrimary,
          textDecoration = if (item.isChecked) TextDecoration.LineThrough else null,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )

        // Line 2 is only ever "[logo] Shop · 1 кг", so it can safely ellipsise.
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          if (assignedStore != null) {
            StoreLogoTile(
              storeId = assignedStore.id,
              storeName = assignedStore.name,
              size = 16.dp,
              padding = 2.dp,
              isCircular = true
            )
          }
          Text(
            text = listOfNotNull(
              assignedStore?.name,
              KitchenEngine.formatQty(item.buyPackQty, item.buyPackUnit, lang)
            ).joinToString(" · "),
            fontFamily = InterFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        // Line 3 gives the badge its own uncompressed slot: squeezed between the thumb and the
        // stepper it used to collapse into an 8 dp white sliver, hiding "−37%" / "2+2 GRATIS".
        if (badge.isNotBlank() || subtitleText.isNotBlank()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            if (badge.isNotBlank()) {
              PromoBadgeChip(text = badge, compact = true)
            }
            if (subtitleText.isNotBlank()) {
              Text(
                text = subtitleText,
                fontFamily = InterFamily,
                fontSize = 11.5.sp,
                color = if (isShortOfDeal) TextSecondary else TextTertiary,
                maxLines = if (isShortOfDeal) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
              )
            }
          }
        }

        if (promo != null && promo.needsLoyaltyCard) {
          Text(
            text = str.onlyWithCard(promo.loyaltyCard),
            fontFamily = InterFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        if (nudge != null) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
              .clip(CircleShape)
              .background(SoftGreenBg)
              .border(1.dp, SoftGreenText.copy(alpha = 0.35f), CircleShape)
              .clickable { onNudge(nudge.requiredPacks) }
              .padding(horizontal = 8.dp, vertical = 3.dp)
          ) {
            Icon(
              imageVector = SpizarniaIcons.Sparkle,
              contentDescription = null,
              tint = SoftGreenText,
              modifier = Modifier.size(11.dp)
            )
            Text(
              text = str.multiBuyNudgeChip(
                if (lang == AppLanguage.PL) nudge.badgeLabelPl else nudge.badgeLabelUk,
                nudge.extraPacksNeeded
              ),
              fontFamily = InterFamily,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              color = SoftGreenText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }

      Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        CompactStepper(
          label = KitchenEngine.formatQty(item.buyPackQty, item.buyPackUnit, lang),
          onIncrement = onIncrement,
          onDecrement = onDecrement,
          onLabelTap = onOpenEdit
        )
        // A leaflet item with no printed price: never pass a generic shelf estimate off as the
        // discount the shop promised.
        val isUnpricedPromo = promo != null && ((!promo.hasPrice && !promo.isMultiBuy) || !promo.isCountable)
        if (isUnpricedPromo) {
          Text(
            text = if (estPrice > 0.0) "~${KitchenEngine.formatPln(estPrice)}" else str.priceInLeaflet,
            fontFamily = if (estPrice > 0.0) ManropeFamily else InterFamily,
            fontSize = if (estPrice > 0.0) 13.5.sp else 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (estPrice > 0.0) TextSecondary else SoftGreenText,
            maxLines = 1
          )
        } else if (estPrice > 0.0) {
          Text(
            text = KitchenEngine.formatPln(estPrice),
            fontFamily = ManropeFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextPrimary,
            maxLines = 1
          )
        }
      }
    }
  }
}

@Composable
private fun CompactStepper(
  label: String,
  onIncrement: () -> Unit,
  onDecrement: () -> Unit,
  onLabelTap: () -> Unit
) {
  Row(
    modifier = Modifier
      .height(34.dp)
      .clip(RoundedCornerShape(11.dp))
      .background(BgInput)
      .border(1.dp, LineRegular, RoundedCornerShape(11.dp)),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(
      modifier = Modifier
        .fillMaxHeight()
        .width(30.dp)
        .clickable(onClick = onDecrement),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = SpizarniaIcons.Minus,
        contentDescription = null,
        tint = AccentGreen,
        modifier = Modifier.size(15.dp)
      )
    }
    Box(
      modifier = Modifier
        .fillMaxHeight()
        .widthIn(min = 38.dp)
        .clickable(onClick = onLabelTap)
        .padding(horizontal = 2.dp),
      contentAlignment = Alignment.Center
    ) {
      Text(
        text = label,
        fontFamily = ManropeFamily,
        fontSize = 12.sp,
        fontWeight = FontWeight.ExtraBold,
        color = TextPrimary,
        maxLines = 1
      )
    }
    Box(
      modifier = Modifier
        .fillMaxHeight()
        .width(30.dp)
        .clickable(onClick = onIncrement),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = SpizarniaIcons.Plus,
        contentDescription = null,
        tint = AccentGreen,
        modifier = Modifier.size(15.dp)
      )
    }
  }
}

/**
 * Second-level Screen: Я в магазині -> Розкласти в комору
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
    state.shoppingItemsForActiveTab
  } else if (state.isMultiStoreSplitEnabled) {
    state.multiStorePlan?.reassignedItems ?: state.shoppingList
  } else {
    state.shoppingList
  }
  val unchecked = sourceItems.filter { !it.isChecked }
  val checked = sourceItems.filter { it.isChecked }

  // Walking around one shop: show that shop, not the app-wide selection.
  val headerStore = activeTabStoreId?.let { id -> state.stores.firstOrNull { it.id == id } }
    ?: state.selectedStore

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
      .statusBarsPadding()
      .navigationBarsPadding()
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Row(
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        CircleIconButton(
          icon = SpizarniaIcons.ChevronLeft,
          contentDescription = str.exitStoreModeBtn,
          onClick = { vm.setInStoreModeOpen(false) }
        )
        Column {
          Text(
            text = str.iAmInStoreBtn,
            style = MaterialTheme.typography.headlineSmall,
            color = TextPrimary
          )
          Text(
            text = if (activeTabStoreId != null) headerStore.name else str.inStoreModeSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = SoftGreenText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
      StoreLogoTile(
        storeId = headerStore.id,
        storeName = headerStore.name,
        size = 42.dp,
        cornerRadius = 12.dp
      )
    }

    HorizontalDivider(thickness = 1.dp, color = LineSubtle)

    LazyColumn(
      modifier = Modifier.weight(1f),
      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      items(unchecked, key = { it.id }) { item ->
        SwipeableShoppingRow(
          item = item,
          state = state,
          lang = lang,
          onToggleChecked = { vm.toggleShoppingItemChecked(item.id) },
          onOpenEdit = { vm.toggleShoppingItemChecked(item.id) },
          onIncrement = { vm.incrementShoppingItemPacks(item.id) },
          onDecrement = { vm.decrementShoppingItemPacks(item.id) },
          onNudge = { requiredPacks -> vm.applyMultiBuyNudge(item.id, requiredPacks) },
          onSwipeDelete = { vm.deleteShoppingItemWithUndo(item) },
          largeTouch = true
        )
        HorizontalDivider(thickness = 1.dp, color = LineSubtle)
      }

      if (checked.isNotEmpty()) {
        item(key = "instore_checked_header") {
          SectionEyebrow(
            text = str.inCartHeader(checked.size),
            modifier = Modifier.padding(top = 18.dp, bottom = 6.dp)
          )
        }
        items(checked, key = { "chk_${it.id}" }) { item ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            SpizarniaCheckbox(
              checked = true,
              onToggle = { vm.toggleShoppingItemChecked(item.id) },
              size = 28.dp
            )
            Text(
              text = item.displayName(lang),
              style = MaterialTheme.typography.bodyLarge,
              color = TextTertiary,
              textDecoration = TextDecoration.LineThrough,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
            Text(
              text = KitchenEngine.formatQty(item.buyPackQty, item.buyPackUnit, lang),
              style = MaterialTheme.typography.bodySmall,
              color = TextTertiary
            )
            Box(
              modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { vm.deleteShoppingItemWithUndo(item) },
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = SpizarniaIcons.Trash,
                contentDescription = str.deleteBtn,
                tint = TextTertiary,
                modifier = Modifier.size(18.dp)
              )
            }
          }
        }
      }
    }

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(BgPrimary)
    ) {
      HorizontalDivider(thickness = 1.dp, color = LineSubtle)
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 14.dp)
      ) {
        if (checked.isNotEmpty()) {
          PrimaryGreenButton(
            text = str.moveBoughtToPantryBtn(checked.size),
            leadingIcon = SpizarniaIcons.Check,
            onClick = vm::moveCheckedShoppingToPantry,
            height = 54.dp,
            modifier = Modifier.fillMaxWidth()
          )
        } else {
          SecondaryGrayButton(
            text = str.exitStoreModeBtn,
            onClick = { vm.setInStoreModeOpen(false) },
            height = 52.dp,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    }
  }
}

/** Exact quantity, unit and store for one list row — plus the shelf photo to recognise it by. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShoppingItemEditSheet(
  item: ShoppingItem,
  state: KitchenUiState,
  lang: AppLanguage,
  onDismiss: () -> Unit,
  onSave: (Double, UnitCode, String?) -> Unit,
  onDelete: () -> Unit
) {
  val str = stringsFor(lang)
  val promo = remember(item, state.promos) {
    item.attachedPromoId?.let { pid -> state.promos.firstOrNull { it.id == pid } }
  }
  val photoUrl = item.imageUrl.ifBlank { promo?.imageUrl.orEmpty() }
  val visualKey = remember(item.ingredientId, item.namePl, item.nameUk, item.aisleId) {
    ProductVisuals.resolveKey(item.ingredientId, item.namePl, item.nameUk, item.aisle)
  }

  var unit by remember(item.id) { mutableStateOf(item.unit) }
  var qtyText by remember(item.id) {
    val start = item.neededQty
    mutableStateOf(if (start % 1.0 == 0.0) start.toInt().toString() else start.toString())
  }
  var chosenStoreId by remember(item.id) {
    mutableStateOf(item.assignedStoreId?.takeIf { item.isStoreLocked })
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = BgCard,
    contentColor = TextPrimary
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Text(
        text = str.editShoppingItemTitle,
        style = MaterialTheme.typography.titleLarge,
        color = TextPrimary
      )

      // The real shelf package, large enough to recognise in the aisle.
      if (photoUrl.isNotBlank()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(PureWhite)
        ) {
          AsyncNetworkImage(
            url = photoUrl,
            contentDescription = item.displayName(lang),
            contentScale = ContentScale.Fit,
            backgroundColor = PureWhite,
            modifier = Modifier
              .fillMaxSize()
              .padding(10.dp)
          )
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (photoUrl.isBlank()) {
          ProductThumb(visualKey = visualKey, aisle = item.aisle, size = 48.dp)
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.displayName(lang),
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      if (promo != null) {
        PromoOfferSummary(promo, lang)
        if (promo.leafletPageUrl.isNotBlank()) {
          var isLeafletOpen by remember { mutableStateOf(false) }
          ShowInLeafletButton(lang, onClick = { isLeafletOpen = true })
          if (isLeafletOpen) LeafletPageDialog(promo, lang, onDismiss = { isLeafletOpen = false })
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Box(
          modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(BgInput)
            .clickable {
              val cur = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
              val next = (cur - unit.smartStep).coerceAtLeast(0.0)
              qtyText = if (next % 1.0 == 0.0) next.toInt().toString() else next.toString()
            },
          contentAlignment = Alignment.Center
        ) {
          Icon(SpizarniaIcons.Minus, contentDescription = null, tint = TextPrimary)
        }

        SpizarniaInputField(
          value = qtyText,
          onValueChange = { qtyText = it },
          placeholder = str.qtyLabel,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          trailingClear = false,
          modifier = Modifier.weight(1f)
        )

        Box(
          modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(BgInput)
            .clickable {
              val cur = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
              val next = cur + unit.smartStep
              qtyText = if (next % 1.0 == 0.0) next.toInt().toString() else next.toString()
            },
          contentAlignment = Alignment.Center
        ) {
          Icon(SpizarniaIcons.Plus, contentDescription = null, tint = TextPrimary)
        }
      }

      UnitPickerRow(selected = unit, lang = lang, onSelect = { unit = it })

      SectionEyebrow(text = str.pinToStoreLabel)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "store_auto") {
          StoreSplitTabPill(
            label = str.autoStoreOption,
            active = chosenStoreId == null,
            onClick = { chosenStoreId = null }
          )
        }
        items(state.stores, key = { "pin_${it.id}" }) { store ->
          StoreSplitTabPill(
            label = store.name,
            active = chosenStoreId == store.id,
            storeId = store.id,
            onClick = { chosenStoreId = store.id }
          )
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        SecondaryGrayButton(
          text = str.deleteBtn,
          leadingIcon = SpizarniaIcons.Trash,
          onClick = onDelete,
          modifier = Modifier.weight(1f)
        )
        PrimaryGreenButton(
          text = str.saveProductBtn,
          onClick = {
            val parsed = qtyText.replace(',', '.').toDoubleOrNull() ?: item.neededQty
            onSave(parsed, unit, chosenStoreId)
          },
          modifier = Modifier.weight(1.4f)
        )
      }
    }
  }
}

/** Which chains the split may use — "do których sklepów wejdziesz". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitStoresBottomSheet(
  stores: List<Store>,
  allowedStoreIds: Set<String>,
  lang: AppLanguage,
  onToggle: (String) -> Unit,
  onDismiss: () -> Unit
) {
  val str = stringsFor(lang)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = BgCard,
    contentColor = TextPrimary
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Text(
        text = str.splitPickStoresTitle,
        style = MaterialTheme.typography.titleLarge,
        color = TextPrimary,
        modifier = Modifier.padding(bottom = 4.dp)
      )
      stores.forEach { store ->
        val active = store.id in allowedStoreIds
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) BgInput else Color.Transparent)
            .border(
              width = if (active) 1.5.dp else 1.dp,
              color = if (active) AccentGreen else LineRegular,
              shape = RoundedCornerShape(16.dp)
            )
            .clickable { onToggle(store.id) }
            .padding(12.dp),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          StoreLogoTile(
            storeId = store.id,
            storeName = store.name,
            size = 44.dp,
            cornerRadius = 12.dp
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = store.name,
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary
            )
            Text(
              text = store.subtitle(lang),
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          SpizarniaCheckbox(checked = active, onToggle = { onToggle(store.id) })
        }
      }
      Spacer(Modifier.height(12.dp))
    }
  }
}

/**
 * Picks the shop. With something on the list it is also the comparison: every store's total for the
 * whole list, the cheapest first, each opening into the prices it is made of.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreSelectorBottomSheet(
  stores: List<Store>,
  selectedStoreId: String,
  summaries: List<StoreBasketSummary>,
  activeItemCount: Int,
  lang: AppLanguage,
  onSelect: (String) -> Unit,
  onDismiss: () -> Unit,
  unreadDeals: Int = 0
) {
  val str = stringsFor(lang)
  val isComparison = summaries.any { it.promoMatchesCount > 0 && it.lines.isNotEmpty() }
  val ordered = if (isComparison) summaries.map { it.store } else stores
  val cheapestTotal = summaries.minOfOrNull { it.totalPln } ?: 0.0
  var openedStoreId by rememberSaveable { mutableStateOf<String?>(null) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = BgCard,
    contentColor = TextPrimary
  ) {
    LazyColumn(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding(),
      contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      item(key = "title") {
        Column(
          modifier = Modifier.padding(bottom = 4.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Text(
            text = if (isComparison) str.compareStoresTitle else str.myStoreRow,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary
          )
          if (isComparison) {
            Text(
              text = str.compareStoresHint,
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary
            )
            if (unreadDeals > 0) {
              Text(
                text = str.readingDealTerms(unreadDeals),
                style = MaterialTheme.typography.bodySmall,
                color = SoftGreenText
              )
            }
            val unpriced = activeItemCount - (summaries.firstOrNull()?.lines?.size ?: 0)
            if (unpriced > 0) {
              Text(
                text = str.itemsWithoutPrice(unpriced),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
              )
            }
          }
        }
      }
      items(ordered, key = { it.id }) { store ->
        val active = store.id == selectedStoreId
        val summary = summaries.firstOrNull { it.store.id == store.id }?.takeIf { isComparison }
        val opened = summary != null && openedStoreId == store.id
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) BgInput else Color.Transparent)
            .border(
              width = if (active) 1.5.dp else 1.dp,
              color = if (active) TextPrimary else LineRegular,
              shape = RoundedCornerShape(16.dp)
            )
            .clickable { onSelect(store.id) }
            .padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            StoreLogoTile(
              storeId = store.id,
              storeName = store.name,
              size = 48.dp,
              cornerRadius = 12.dp
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = store.name,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
              )
              Text(
                text = summary?.let { s -> str.dealsOfTotal(s.lines.count { it.isDealPrice }, s.lines.size) } ?: store.subtitle(lang),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            if (summary != null) {
              val extra = summary.totalPln - cheapestTotal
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
                    store.id == ordered.first().id -> str.cheapestTag
                    // Most of the sum is the usual price, so a few groszy say nothing.
                    extra < STORE_TOTAL_TIE_PLN -> str.aboutTheSameTag
                    else -> "+${KitchenEngine.formatPln(extra)}"
                  },
                  fontFamily = InterFamily,
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 12.sp,
                  color = if (extra < STORE_TOTAL_TIE_PLN) SoftGreenText else TextSecondary
                )
              }
              Box(
                modifier = Modifier
                  .size(40.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { openedStoreId = if (opened) null else store.id },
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
          }
          if (opened) {
            summary?.lines.orEmpty().sortedBy { !it.isDealPrice }.forEach { line -> StoreBasketLineRow(line, lang) }
          }
        }
      }
    }
  }
}

/** Totals closer than this are the same for a shopper: the sums are estimates. */
private const val STORE_TOTAL_TIE_PLN = 1.0

@Composable
private fun StoreBasketLineRow(line: StoreBasketLine, lang: AppLanguage) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = line.item.displayName(lang),
        fontFamily = InterFamily,
        fontSize = 13.5.sp,
        color = TextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        // Butter for one pack is not "1,99 zł przy zakupie 3": the price beside it is the usual one.
        text = line.promo?.let { p ->
          if (line.isDealPrice) p.productTitlePl else "${stringsFor(lang).dealFromPacks(p.minBuyQty)} · ${p.productTitlePl}"
        } ?: stringsFor(lang).usualPriceLabel,
        fontFamily = InterFamily,
        fontSize = 12.sp,
        color = if (line.isDealPrice) SoftGreenText else TextTertiary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
    Text(
      text = KitchenEngine.formatPln(line.pricePln),
      fontFamily = ManropeFamily,
      fontWeight = if (line.isDealPrice) FontWeight.ExtraBold else FontWeight.Normal,
      fontSize = 13.5.sp,
      color = if (line.isDealPrice) TextPrimary else TextSecondary
    )
  }
}

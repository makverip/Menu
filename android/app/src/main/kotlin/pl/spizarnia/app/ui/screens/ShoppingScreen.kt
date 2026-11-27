package pl.spizarnia.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.Store
import pl.spizarnia.app.model.StoreBasketSummary
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

@Composable
fun ShoppingScreen(
  state: KitchenUiState,
  vm: KitchenViewModel
) {
  val lang = state.language
  val str = stringsFor(lang)
  val context = LocalContext.current

  var quickInput by remember { mutableStateOf("") }
  var showCheckedItems by remember { mutableStateOf(false) }
  var showStoreSheet by remember { mutableStateOf(false) }

  val unchecked = remember(state.shoppingList) { state.shoppingList.filter { !it.isChecked } }
  val checked = remember(state.shoppingList) { state.shoppingList.filter { it.isChecked } }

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
      // 1. Header: H1 "Список" + Store Logo Pill button
      item(key = "shopping_header") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = str.shoppingTitle,
            style = MaterialTheme.typography.headlineLarge,
            color = TextPrimary
          )
          Row(
            modifier = Modifier
              .height(44.dp)
              .clip(CircleShape)
              .background(BgInput)
              .clickable { showStoreSheet = true }
              .padding(start = 6.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            StoreLogoTile(
              storeId = state.selectedStore.id,
              storeName = state.selectedStore.name,
              size = 32.dp,
              padding = 4.dp,
              isCircular = true
            )
            Text(
              text = state.selectedStore.name,
              fontFamily = InterFamily,
              fontSize = 15.sp,
              fontWeight = FontWeight.SemiBold,
              color = TextPrimary
            )
            Icon(
              imageVector = SpizarniaIcons.ChevronDown,
              contentDescription = null,
              tint = TextSecondary,
              modifier = Modifier.size(18.dp)
            )
          }
        }
      }

      // 2. Estimated Total & Savings Card (#141414, radius 18dp)
      item(key = "shopping_estimate_card") {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(BgCard)
            .padding(horizontal = 18.dp, vertical = 16.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Bottom
        ) {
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
        }
      }

      // 3. Quick Add Row (52dp #1C1C1C input + 52x52 #1C1C1C plus button)
      item(key = "shopping_quick_add") {
        val submitQuick = {
          if (quickInput.isNotBlank()) {
            vm.addQuickShoppingItem(quickInput)
            quickInput = ""
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          SpizarniaInputField(
            value = quickInput,
            onValueChange = { quickInput = it },
            placeholder = str.addShoppingInputHint,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submitQuick() }),
            modifier = Modifier.weight(1f)
          )
          Box(
            modifier = Modifier
              .size(52.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(BgInput)
              .clickable(onClick = submitQuick),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = SpizarniaIcons.Plus,
              contentDescription = str.addShoppingInputHint,
              tint = TextPrimary,
              modifier = Modifier.size(22.dp)
            )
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
            verticalArrangement = Arrangement.spacedBy(6.dp)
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
          }
        }
      } else {
        // 4. Aisle-grouped 60dp Shopping Rows
        groupedActive.forEach { (aisle, itemsInAisle) ->
          item(key = "shop_aisle_${aisle.id}") {
            Column(modifier = Modifier.fillMaxWidth()) {
              SectionEyebrow(
                text = aisle.title(lang),
                modifier = Modifier.padding(bottom = 2.dp)
              )
              itemsInAisle.forEachIndexed { idx, item ->
                ShoppingListRow(
                  item = item,
                  state = state,
                  lang = lang,
                  onToggle = { vm.toggleShoppingItemChecked(item.id) },
                  onDelete = { vm.deleteShoppingItem(item.id) }
                )
                if (idx < itemsInAisle.lastIndex) {
                  HorizontalDivider(thickness = 1.dp, color = LineSubtle)
                }
              }
            }
          }
        }

        // 5. Collapsible "У кошику · N" + Unpack to Pantry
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
                      .height(48.dp)
                      .clickable { vm.toggleShoppingItemChecked(item.id) },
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
                      modifier = Modifier.weight(1f)
                    )
                    Text(
                      text = KitchenEngine.formatQty(item.buyPackQty, item.buyPackUnit, lang),
                      style = MaterialTheme.typography.bodySmall,
                      color = TextTertiary
                    )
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

    // Floating Primary Green CTA: "Я в магазині" (exact position from 03_shopping.clean.html)
    if (state.shoppingList.isNotEmpty()) {
      Box(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(start = 20.dp, end = 20.dp, bottom = 86.dp)
      ) {
        PrimaryGreenButton(
          text = if (unchecked.isEmpty() && checked.isNotEmpty()) {
            str.moveBoughtToPantryBtn(checked.size)
          } else {
            str.iAmInStoreBtn
          },
          onClick = {
            if (unchecked.isEmpty() && checked.isNotEmpty()) {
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
      lang = lang,
      onSelect = { id ->
        vm.selectStore(id)
        showStoreSheet = false
      },
      onDismiss = { showStoreSheet = false }
    )
  }
}

@Composable
private fun ShoppingListRow(
  item: ShoppingItem,
  state: KitchenUiState,
  lang: AppLanguage,
  onToggle: () -> Unit,
  onDelete: () -> Unit,
  largeTouch: Boolean = false
) {
  val str = stringsFor(lang)
  val (estPrice, promo) = remember(item, state.selectedStorePromos) {
    KitchenEngine.estimateShoppingItemPrice(item, state.selectedStorePromos, SeedCatalog.ingredients)
  }
  val packs = if (promo != null) {
    KitchenEngine.packsNeededForMissing(item.neededQty, item.unit, promo)
  } else 1

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = if (largeTouch) 70.dp else 60.dp)
      .clickable(onClick = onToggle)
      .padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    SpizarniaCheckbox(
      checked = item.isChecked,
      onToggle = onToggle,
      size = if (largeTouch) 28.dp else 24.dp
    )

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
      Text(
        text = promo?.productTitle(lang) ?: item.displayName(lang),
        fontFamily = InterFamily,
        fontSize = if (largeTouch) 16.5.sp else 15.sp,
        fontWeight = FontWeight.Medium,
        color = if (item.isChecked) TextTertiary else TextPrimary,
        textDecoration = if (item.isChecked) TextDecoration.LineThrough else null,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      val subNote = if (promo != null) {
        val qtyPart = KitchenEngine.formatQty(item.buyPackQty, item.buyPackUnit, lang)
        "$qtyPart · ${str.packsNote(packs, promo.validLabel)}"
      } else {
        KitchenEngine.formatQty(item.neededQty, item.unit, lang)
      }
      Text(
        text = subNote,
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }

    if (estPrice > 0.0) {
      Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        Text(
          text = KitchenEngine.formatPln(estPrice),
          fontFamily = InterFamily,
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
          color = TextPrimary
        )
        if (promo != null) {
          DiscountBadge(percent = promo.discountPercent, compact = true)
        }
      }
    } else if (!largeTouch) {
      Icon(
        imageVector = SpizarniaIcons.Close,
        contentDescription = str.deleteBtn,
        tint = TextTertiary,
        modifier = Modifier
          .size(18.dp)
          .clickable(onClick = onDelete)
      )
    }
  }
}

/**
 * Second-level Screen: Я в магазині -> Розкласти в комору (from 06_screen_map.clean.html)
 */
@Composable
fun InStoreModeScreen(
  state: KitchenUiState,
  vm: KitchenViewModel
) {
  val lang = state.language
  val str = stringsFor(lang)
  val unchecked = state.shoppingList.filter { !it.isChecked }
  val checked = state.shoppingList.filter { it.isChecked }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
      .statusBarsPadding()
      .navigationBarsPadding()
  ) {
    // Top Header
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Row(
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
            text = str.inStoreModeSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = SoftGreenText
          )
        }
      }
      StoreLogoTile(
        storeId = state.selectedStore.id,
        storeName = state.selectedStore.name,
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
        ShoppingListRow(
          item = item,
          state = state,
          lang = lang,
          onToggle = { vm.toggleShoppingItemChecked(item.id) },
          onDelete = { vm.deleteShoppingItem(item.id) },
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
          ShoppingListRow(
            item = item,
            state = state,
            lang = lang,
            onToggle = { vm.toggleShoppingItemChecked(item.id) },
            onDelete = { vm.deleteShoppingItem(item.id) },
            largeTouch = true
          )
        }
      }
    }

    // Bottom Unpack CTA -> Розкласти в комору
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreSelectorBottomSheet(
  stores: List<Store>,
  selectedStoreId: String,
  summaries: List<StoreBasketSummary>,
  lang: AppLanguage,
  onSelect: (String) -> Unit,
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
        text = str.myStoreRow,
        style = MaterialTheme.typography.titleLarge,
        color = TextPrimary,
        modifier = Modifier.padding(bottom = 4.dp)
      )
      stores.forEach { store ->
        val active = store.id == selectedStoreId
        val summary = summaries.firstOrNull { it.store.id == store.id }
        Row(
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
          horizontalArrangement = Arrangement.spacedBy(14.dp),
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
              text = store.subtitle(lang),
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          if (summary != null && summary.estimatedSavings > 0.0) {
            Text(
              text = "−${KitchenEngine.formatPln(summary.estimatedSavings)}",
              fontFamily = ManropeFamily,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 14.sp,
              color = SoftGreenText
            )
          }
        }
      }
      Spacer(Modifier.height(12.dp))
    }
  }
}

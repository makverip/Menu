package pl.spizarnia.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.spizarnia.app.domain.CheckupItem
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.domain.NameSearch
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.CatalogTarget
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.ScannerMode
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

@Composable
fun PantryScreen(
  state: KitchenUiState,
  vm: KitchenViewModel
) {
  val lang = state.language
  val str = stringsFor(lang)

  var editingItem by remember { mutableStateOf<PantryItem?>(null) }

  val q = NameSearch.wordsOf(state.pantryQuery)
  val visibleItems = remember(state.pantry, q) {
    if (q.isEmpty()) state.pantry
    else state.pantry.filter { NameSearch.matches(q, listOf(it.namePl, it.nameUk)) }
  }

  // Days lying for the products the check-up wants to ask about; their row says so.
  val dueDays = remember(state.checkupItems) { state.checkupItems.associate { it.item.id to it.daysLying } }

  val groupedByAisle = remember(visibleItems) {
    AisleCategory.entries
      .sortedBy { it.orderIndex }
      .mapNotNull { aisle ->
        val items = visibleItems.filter { it.aisle == aisle }
        if (items.isEmpty()) null else aisle to items
      }
  }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary),
    contentPadding = PaddingValues(
      start = Dims.Screen,
      end = Dims.Screen,
      top = 16.dp,
      bottom = Dims.TabBottom
    )
  ) {
    item(key = "pantry_header") {
      Column(
        modifier = Modifier.padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Text(
          text = str.pantryTitle,
          style = MaterialTheme.typography.headlineLarge,
          color = TextPrimary
        )
        Text(
          text = if (q.isEmpty()) str.pantryCountSubtitle(state.pantry.size) else str.foundCount(visibleItems.size),
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary
        )
      }
    }

    // "Is anything finished?": only when something has lain long enough to ask about.
    if (state.checkupItems.isNotEmpty() && q.isEmpty()) {
      item(key = "pantry_checkup_banner") {
        PantryCheckupBanner(items = state.checkupItems, lang = lang, onClick = vm::openCheckup)
      }
    }

    // The field filters the pantry; "+" opens the catalog with the same word already typed.
    item(key = "pantry_input_row") {
      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        SpizarniaInputField(
          value = state.pantryQuery,
          onValueChange = vm::setPantryQuery,
          placeholder = str.pantrySearchHint,
          leadingIcon = SpizarniaIcons.Search,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          modifier = Modifier.weight(1f)
        )
        Box(
          modifier = Modifier
            .size(Dims.Button)
            .clip(AppShapes.Control)
            .background(AccentGreen)
            .clickable(role = Role.Button) { vm.openCatalog(CatalogTarget.PANTRY, state.pantryQuery) },
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = SpizarniaIcons.Plus,
            contentDescription = str.catalogAddToPantryTitle,
            tint = OnAccentDark,
            modifier = Modifier.size(22.dp)
          )
        }
      }
    }

    item(key = "pantry_scan_row") {
      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        ScanShortcutTile(
          label = str.scanQuickReceiptBtn,
          icon = SpizarniaIcons.Receipt,
          onClick = { vm.openScanner(ScannerMode.RECEIPT) },
          modifier = Modifier.weight(1f)
        )
        ScanShortcutTile(
          label = str.scanQuickBarcodeBtn,
          icon = SpizarniaIcons.Barcode,
          onClick = { vm.openScanner(ScannerMode.BARCODE) },
          modifier = Modifier.weight(1f)
        )
        ScanShortcutTile(
          label = str.scanQuickPhotoBtn,
          icon = SpizarniaIcons.Camera,
          onClick = { vm.openScanner(ScannerMode.PHOTO_PRODUCE) },
          modifier = Modifier.weight(1f)
        )
      }
    }

    if (groupedByAisle.isEmpty()) {
      item(key = "pantry_empty") {
        if (q.isNotEmpty()) {
          // Searched for something the pantry does not have: offer it from the catalog, already typed.
          EmptyStateCard(
            title = str.pantryNothingFound,
            actionText = str.pantryAddFromCatalogBtn(state.pantryQuery.trim()),
            actionIcon = SpizarniaIcons.Plus,
            onAction = { vm.openCatalog(CatalogTarget.PANTRY, state.pantryQuery) }
          )
        } else {
          EmptyStateCard(title = str.emptyPantryTitle, body = str.emptyPantryHint)
        }
      }
    }

    groupedByAisle.forEach { (aisle, itemsInAisle) ->
      item(key = "aisle_${aisle.id}") {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
          SectionEyebrow(text = aisle.title(lang), modifier = Modifier.padding(bottom = 4.dp))
          itemsInAisle.forEachIndexed { idx, item ->
            key(item.id) {
              PantryRow(
                item = item,
                lang = lang,
                daysLying = dueDays[item.id],
                onOpen = { editingItem = item },
                onDelete = { vm.deletePantryItemWithUndo(item) }
              )
            }
            if (idx < itemsInAisle.lastIndex) {
              HorizontalDivider(thickness = 1.dp, color = LineSubtle)
            }
          }
        }
      }
    }
  }

  if (state.isCheckupOpen) PantryCheckupSheet(state = state, vm = vm)

  editingItem?.let { item ->
    QuantitySheet(
      title = item.displayName(lang),
      initialQty = item.quantity,
      initialUnit = item.unit,
      lang = lang,
      thumb = { ProductThumb(item = item, size = 56.dp) },
      onDismiss = { editingItem = null },
      onSave = { qty, unit ->
        vm.updatePantryItemExact(item.id, qty, unit)
        editingItem = null
      },
      onDelete = {
        vm.deletePantryItemWithUndo(item)
        editingItem = null
      }
    )
  }
}

/** "Check the pantry: maybe milk and eggs are finished". Opens the questions. */
@Composable
private fun PantryCheckupBanner(items: List<CheckupItem>, lang: AppLanguage, onClick: () -> Unit) {
  val str = stringsFor(lang)
  val shown = items.take(3).map { it.item.displayName(lang).substringBefore(" · ").trim() }
  Row(
    modifier = Modifier
      .padding(bottom = 16.dp)
      .fillMaxWidth()
      .clip(AppShapes.Card)
      .background(BgCard)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Box(
      modifier = Modifier.size(44.dp).clip(AppShapes.Control).background(BgOnCard),
      contentAlignment = Alignment.Center
    ) {
      Icon(SpizarniaIcons.Clock, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(22.dp))
    }
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(text = str.checkupBannerTitle, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
      Text(
        text = str.checkupBannerSubtitle(shown, items.size - shown.size),
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary
      )
    }
    Icon(SpizarniaIcons.ChevronRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
  }
}

/** Picture · name · how much. Tapping it opens the sheet where the amount is changed. */
@Composable
private fun PantryRow(
  item: PantryItem,
  lang: AppLanguage,
  daysLying: Int?,
  onOpen: () -> Unit,
  onDelete: () -> Unit
) {
  val fullName = item.displayName(lang)
  val shortName = remember(fullName) { fullName.substringBefore(" · ").trim().ifBlank { fullName } }
  SwipeableRow(itemKey = item.id, toRight = deleteSwipe(stringsFor(lang).deleteBtn, onDelete)) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 64.dp)
        .clickable(role = Role.Button, onClick = onOpen)
        .padding(vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      ProductThumb(item = item, size = Dims.ProductPhoto)
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = shortName,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.Medium,
          color = TextPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
        if (daysLying != null) {
          Text(
            text = stringsFor(lang).checkupLyingShort(daysLying),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
          )
        }
      }
      Text(
        text = KitchenEngine.formatQty(item.quantity, item.unit, lang),
        style = MaterialTheme.typography.bodyLarge,
        color = TextSecondary,
        maxLines = 1
      )
    }
  }
}

@Composable
private fun ScanShortcutTile(
  label: String,
  icon: ImageVector,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Column(
    modifier = modifier
      .fillMaxHeight()
      .heightIn(min = 68.dp)
      .clip(AppShapes.Control)
      .background(BgInput)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 4.dp, vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
  ) {
    Icon(imageVector = icon, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(22.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = TextPrimary,
      textAlign = TextAlign.Center,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis
    )
  }
}

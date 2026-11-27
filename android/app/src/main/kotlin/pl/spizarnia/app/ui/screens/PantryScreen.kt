package pl.spizarnia.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.UnitCode
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.ScannerMode
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantryScreen(
  state: KitchenUiState,
  vm: KitchenViewModel
) {
  val lang = state.language
  val str = stringsFor(lang)

  var showAddSheet by remember { mutableStateOf(false) }
  var editingItem by remember { mutableStateOf<PantryItem?>(null) }

  val q = state.pantryQuery.trim().lowercase()
  val visibleItems = remember(state.pantry, q) {
    if (q.isEmpty()) state.pantry
    else state.pantry.filter {
      it.namePl.lowercase().contains(q) || it.nameUk.lowercase().contains(q)
    }
  }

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
      start = 20.dp,
      end = 20.dp,
      top = 16.dp,
      bottom = 108.dp
    ),
    verticalArrangement = Arrangement.spacedBy(20.dp)
  ) {
    // Header
    item(key = "pantry_header") {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = str.pantryTitle,
          style = MaterialTheme.typography.headlineLarge,
          color = TextPrimary
        )
        Text(
          text = str.pantryCountSubtitle(state.pantry.size),
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary
        )
      }
    }

    // Input + 52x52 #3FD37A Plus button (the single green button on Pantry screen)
    item(key = "pantry_input_row") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        SpizarniaInputField(
          value = state.pantryQuery,
          onValueChange = vm::setPantryQuery,
          placeholder = str.pantryInputHint,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
          keyboardActions = KeyboardActions(onDone = { showAddSheet = true }),
          modifier = Modifier.weight(1f)
        )
        Box(
          modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(AccentGreen)
            .clickable { showAddSheet = true },
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = SpizarniaIcons.Plus,
            contentDescription = str.addProductTitle,
            tint = OnAccentDark,
            modifier = Modifier.size(22.dp)
          )
        }
      }
    }

    // Offline scanner quick actions: receipt OCR, EAN barcode, produce photo
    item(key = "pantry_scan_row") {
      Row(
        modifier = Modifier.fillMaxWidth(),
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

    // ЗАКІНЧУЄТЬСЯ (Low stock card)
    if (q.isEmpty() && state.lowStockItems.isNotEmpty()) {
      item(key = "running_low_card") {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(BgCard)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)
        ) {
          SectionEyebrow(
            text = str.runningLowSection,
            modifier = Modifier.padding(bottom = 4.dp)
          )
          state.lowStockItems.forEach { lowItem ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = lowItem.displayName(lang),
                  style = MaterialTheme.typography.bodyLarge,
                  color = TextPrimary
                )
                Text(
                  text = str.remainingQty(KitchenEngine.formatQty(lowItem.quantity, lowItem.unit, lang)),
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary
                )
              }
              Row(
                modifier = Modifier
                  .height(40.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(BgInput)
                  .clickable { vm.addLowStockItemToShopping(lowItem) }
                  .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Icon(
                  imageVector = SpizarniaIcons.Plus,
                  contentDescription = null,
                  tint = TextPrimary,
                  modifier = Modifier.size(18.dp)
                )
                Text(
                  text = str.toListBtn,
                  fontFamily = InterFamily,
                  fontSize = 14.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = TextPrimary
                )
              }
            }
          }
        }
      }
    }

    if (groupedByAisle.isEmpty()) {
      item(key = "empty_pantry_hint") {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(BgCard)
            .padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Text(
            text = str.emptyPantryHint,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
          )
          if (state.pantry.isEmpty()) {
            SecondaryGrayButton(
              text = str.fillBasicsCta,
              leadingIcon = SpizarniaIcons.Plus,
              onClick = vm::applyAllBasicPacks,
              modifier = Modifier.fillMaxWidth()
            )
          }
        }
      }
    } else {
      groupedByAisle.forEach { (aisle, itemsInAisle) ->
        item(key = "aisle_${aisle.id}") {
          Column(modifier = Modifier.fillMaxWidth()) {
            SectionEyebrow(
              text = aisle.title(lang),
              modifier = Modifier.padding(bottom = 4.dp)
            )
            itemsInAisle.forEachIndexed { idx, item ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .clickable { editingItem = item },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = item.displayName(lang),
                  style = MaterialTheme.typography.bodyLarge,
                  color = TextPrimary
                )
                Text(
                  text = KitchenEngine.formatQty(item.quantity, item.unit, lang),
                  style = MaterialTheme.typography.bodyMedium,
                  color = TextSecondary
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
  }

  // Second-level sheet: Додати продукт / Редагувати продукт
  if (showAddSheet || editingItem != null) {
    PantryProductSheet(
      initialName = editingItem?.displayName(lang) ?: state.pantryQuery,
      initialQty = editingItem?.quantity,
      initialUnit = editingItem?.unit,
      isEditing = editingItem != null,
      lang = lang,
      onDismiss = {
        showAddSheet = false
        editingItem = null
      },
      onSave = { name, qty, unit ->
        val editTarget = editingItem
        if (editTarget != null) {
          vm.updatePantryItemExact(editTarget.id, qty, unit)
        } else {
          vm.addPantryItem(name, qty, unit)
        }
        showAddSheet = false
        editingItem = null
      },
      onDelete = editingItem?.let { target ->
        {
          vm.deletePantryItem(target.id)
          editingItem = null
        }
      }
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PantryProductSheet(
  initialName: String,
  initialQty: Double?,
  initialUnit: UnitCode?,
  isEditing: Boolean,
  lang: AppLanguage,
  onDismiss: () -> Unit,
  onSave: (String, Double, UnitCode) -> Unit,
  onDelete: (() -> Unit)?
) {
  val str = stringsFor(lang)
  var name by remember { mutableStateOf(initialName) }

  val matchedCanonical = remember(name) {
    KitchenEngine.resolveCanonical(name, SeedCatalog.ingredients)
  }
  var unit by remember {
    mutableStateOf(initialUnit ?: matchedCanonical?.defaultUnit ?: UnitCode.GRAM)
  }
  var qtyText by remember {
    val startQty = initialQty ?: matchedCanonical?.typicalPackQty ?: 200.0
    val formatted = if (startQty % 1.0 == 0.0) startQty.toInt().toString() else startQty.toString()
    mutableStateOf(formatted)
  }

  // Update default unit/qty automatically when user types a known product on Add
  LaunchedEffect(matchedCanonical?.id) {
    if (!isEditing && matchedCanonical != null) {
      unit = matchedCanonical.defaultUnit
      val def = matchedCanonical.typicalPackQty
      qtyText = if (def % 1.0 == 0.0) def.toInt().toString() else def.toString()
    }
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
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      Text(
        text = if (isEditing) name else str.addProductTitle,
        style = MaterialTheme.typography.titleLarge,
        color = TextPrimary
      )

      if (!isEditing) {
        SpizarniaInputField(
          value = name,
          onValueChange = { name = it },
          placeholder = str.productNameLabel,
          modifier = Modifier.fillMaxWidth()
        )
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

      // Unit Selector pills
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        for (u in listOf(UnitCode.GRAM, UnitCode.KILOGRAM, UnitCode.MILLILITER, UnitCode.LITER, UnitCode.PCS)) {
          val active = u == unit
          Box(
            modifier = Modifier
              .weight(1f)
              .height(40.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(if (active) TextPrimary else BgInput)
              .clickable { unit = u },
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = u.label(lang),
              fontFamily = InterFamily,
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = if (active) OnAccentDark else TextSecondary
            )
          }
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (onDelete != null) {
          SecondaryGrayButton(
            text = str.deleteBtn,
            leadingIcon = SpizarniaIcons.Trash,
            onClick = onDelete,
            modifier = Modifier.weight(1f)
          )
        }
        PrimaryGreenButton(
          text = str.saveProductBtn,
          enabled = name.trim().isNotEmpty(),
          onClick = {
            val parsed = qtyText.replace(',', '.').toDoubleOrNull() ?: 1.0
            onSave(name, parsed, unit)
          },
          modifier = Modifier.weight(1.4f)
        )
      }
    }
  }
}

@Composable
private fun ScanShortcutTile(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Column(
    modifier = modifier
      .height(64.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(BgInput)
      .clickable(onClick = onClick)
      .padding(horizontal = 6.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
  ) {
    Icon(imageVector = icon, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(20.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = TextPrimary,
      maxLines = 1,
      overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
    )
  }
}

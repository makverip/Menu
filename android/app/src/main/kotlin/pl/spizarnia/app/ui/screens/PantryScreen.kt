package pl.spizarnia.app.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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

  var editingItem by remember { mutableStateOf<PantryItem?>(null) }

  val q = state.pantryQuery.trim().lowercase()
  val visibleItems = remember(state.pantry, q) {
    if (q.isEmpty()) state.pantry
    else state.pantry.filter {
      it.namePl.lowercase().contains(q) || it.nameUk.lowercase().contains(q)
    }
  }

  // Days lying for the products the check-up wants to ask about; their row says so.
  val dueDays = remember(state.checkupItems) {
    state.checkupItems.associate { it.item.id to it.daysLying }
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

    // "Is anything finished?" card: only when something has lain long enough to ask about
    if (state.remindersInApp && state.checkupItems.isNotEmpty()) {
      item(key = "pantry_checkup_banner") {
        PantryCheckupBanner(
          items = state.checkupItems,
          lang = lang,
          onClick = vm::openCheckup
        )
      }
    }

    // Search field (filters the pantry) + 52x52 #3FD37A Plus button -> full-screen catalog
    item(key = "pantry_input_row") {
      Row(
        modifier = Modifier.fillMaxWidth(),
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
            .size(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(AccentGreen)
            .clickable { vm.openCatalog(CatalogTarget.PANTRY, state.pantryQuery) },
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

    if (groupedByAisle.isEmpty() && q.isNotEmpty()) {
      // Searched for something the pantry does not have: offer it from the catalog, already typed.
      item(key = "pantry_search_empty") {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(BgCard)
            .padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          Text(
            text = str.pantryNothingFound,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
          )
          PrimaryGreenButton(
            text = str.pantryAddFromCatalogBtn(state.pantryQuery.trim()),
            onClick = { vm.openCatalog(CatalogTarget.PANTRY, state.pantryQuery) },
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    } else if (groupedByAisle.isEmpty()) {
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
              key(item.id) {
                SwipeablePantryRow(
                  item = item,
                  lang = lang,
                  daysLying = dueDays[item.id],
                  onEdit = { editingItem = item },
                  onIncrement = { vm.incrementPantryItem(item.id) },
                  onDecrement = { vm.decrementPantryItem(item.id) },
                  onSwipeDelete = { vm.deletePantryItemWithUndo(item) }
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

  if (state.isCheckupOpen) {
    PantryCheckupSheet(state = state, vm = vm)
  }

  // Second-level sheet: Редагувати продукт (adding now happens in the full-screen catalog)
  val editTarget = editingItem
  if (editTarget != null) {
    PantryProductSheet(
      initialName = editTarget.displayName(lang),
      initialQty = editTarget.quantity,
      initialUnit = editTarget.unit,
      editingItem = editTarget,
      isEditing = true,
      lang = lang,
      onDismiss = { editingItem = null },
      onSave = { _, qty, unit ->
        vm.updatePantryItemExact(editTarget.id, qty, unit)
        editingItem = null
      },
      onDelete = {
        vm.deletePantryItemWithUndo(editTarget)
        editingItem = null
      }
    )
  }
}

@Composable
private fun SwipeablePantryRow(
  item: PantryItem,
  lang: AppLanguage,
  daysLying: Int?,
  onEdit: () -> Unit,
  onIncrement: () -> Unit,
  onDecrement: () -> Unit,
  onSwipeDelete: () -> Unit
) {
  val str = stringsFor(lang)
  val density = LocalDensity.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()

  val dismissThresholdPx = with(density) { 104.dp.toPx() }
  val offsetX = remember { Animatable(0f) }
  var rowWidthPx by remember { mutableFloatStateOf(0f) }
  var crossedThreshold by remember { mutableStateOf(false) }

  val progress = (offsetX.value / dismissThresholdPx).coerceIn(0f, 1f)
  val deleteBg = lerp(Color(0xFF2B1216), Color(0xFFD63B4B), progress)
  val deleteFg = lerp(Color(0xFFFF7A88), PureWhite, progress)

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(58.dp)
      .onSizeChanged { rowWidthPx = it.width.toFloat() }
      .clip(RoundedCornerShape(12.dp))
  ) {
    // Swipe right (Start -> End) delete background
    if (offsetX.value > 1f) {
      Row(
        modifier = Modifier
          .matchParentSize()
          .background(deleteBg)
          .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Icon(
          imageVector = SpizarniaIcons.Trash,
          contentDescription = str.deleteBtn,
          tint = deleteFg,
          modifier = Modifier
            .size(18.dp)
            .graphicsLayer {
              val s = 0.86f + 0.18f * progress
              scaleX = s
              scaleY = s
            }
        )
        Text(
          text = str.deleteBtn,
          fontFamily = InterFamily,
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
          color = deleteFg
        )
      }
    }

    // Foreground row: tap the name to edit, `−` / `+` on the right step the quantity
    Row(
      modifier = Modifier
        .matchParentSize()
        .offset { IntOffset(offsetX.value.roundToInt(), 0) }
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
              scope.launch {
                offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
              }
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
                scope.launch {
                  offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                }
              }
            }
          )
        },
      verticalAlignment = Alignment.CenterVertically
    ) {
      Row(
        modifier = Modifier
          .weight(1f)
          .fillMaxHeight()
          .clickable(onClick = onEdit)
          .padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        ProductThumb(item = item, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.displayName(lang),
            style = MaterialTheme.typography.bodyLarge,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (daysLying != null) {
            Text(
              text = str.checkupLyingShort(daysLying),
              fontFamily = InterFamily,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
              color = SoftGreenText,
              maxLines = 1
            )
          }
        }
      }

      PantryQtyStepper(
        label = KitchenEngine.formatQty(item.quantity, item.unit, lang),
        decrementDesc = str.decrementQtyContentDesc(item.displayName(lang)),
        incrementDesc = str.incrementQtyContentDesc(item.displayName(lang)),
        onDecrement = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onDecrement()
        },
        onIncrement = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onIncrement()
        },
        onLabelTap = onEdit
      )
    }
  }
}

/** Tappable card at the top of the pantry: "Check the pantry — maybe milk and eggs are finished". */
@Composable
private fun PantryCheckupBanner(
  items: List<pl.spizarnia.app.domain.CheckupItem>,
  lang: AppLanguage,
  onClick: () -> Unit
) {
  val str = stringsFor(lang)
  val shown = items.take(3).map { it.item.displayName(lang) }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .background(BgCard)
      .clickable(onClick = onClick)
      .padding(14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Box(
      modifier = Modifier
        .size(44.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(SoftGreenBg),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = SpizarniaIcons.Clock,
        contentDescription = null,
        tint = SoftGreenText,
        modifier = Modifier.size(22.dp)
      )
    }
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = str.checkupBannerTitle(),
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary
      )
      Text(
        text = str.checkupBannerSubtitle(shown, items.size - shown.size),
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
    }
    Icon(
      imageVector = SpizarniaIcons.ChevronRight,
      contentDescription = null,
      tint = TextTertiary,
      modifier = Modifier.size(18.dp)
    )
  }
}

/** `−  qty  +` pill, the same shape as the shopping list's stepper. */
@Composable
private fun PantryQtyStepper(
  label: String,
  decrementDesc: String,
  incrementDesc: String,
  onDecrement: () -> Unit,
  onIncrement: () -> Unit,
  onLabelTap: () -> Unit
) {
  Row(
    modifier = Modifier
      .height(36.dp)
      .clip(RoundedCornerShape(11.dp))
      .background(BgInput)
      .border(1.dp, LineRegular, RoundedCornerShape(11.dp)),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(
      modifier = Modifier
        .fillMaxHeight()
        .width(32.dp)
        .clickable(onClick = onDecrement),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = SpizarniaIcons.Minus,
        contentDescription = decrementDesc,
        tint = TextSecondary,
        modifier = Modifier.size(15.dp)
      )
    }
    Box(
      modifier = Modifier
        .fillMaxHeight()
        .widthIn(min = 40.dp, max = 96.dp)
        .clickable(onClick = onLabelTap)
        .padding(horizontal = 2.dp),
      contentAlignment = Alignment.Center
    ) {
      Text(
        text = label,
        fontFamily = ManropeFamily,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold,
        color = TextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
    Box(
      modifier = Modifier
        .fillMaxHeight()
        .width(32.dp)
        .clickable(onClick = onIncrement),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = SpizarniaIcons.Plus,
        contentDescription = incrementDesc,
        tint = AccentGreen,
        modifier = Modifier.size(15.dp)
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PantryProductSheet(
  initialName: String,
  initialQty: Double?,
  initialUnit: UnitCode?,
  editingItem: PantryItem?,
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
  // Live preview of the tile the product will get in the pantry list
  val previewAisle = editingItem?.aisle ?: matchedCanonical?.aisle ?: AisleCategory.PANTRY_SPICES
  val previewKey = remember(name, matchedCanonical?.id, editingItem?.id) {
    if (editingItem != null) {
      ProductVisuals.resolveKey(editingItem.ingredientId, editingItem.namePl, editingItem.nameUk, editingItem.aisle)
    } else {
      ProductVisuals.resolveKey(matchedCanonical?.id, name, null, previewAisle)
    }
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
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        ProductThumb(visualKey = previewKey, aisle = previewAisle, size = 48.dp)
        Text(
          text = if (isEditing) name else str.addProductTitle,
          style = MaterialTheme.typography.titleLarge,
          color = TextPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
      }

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

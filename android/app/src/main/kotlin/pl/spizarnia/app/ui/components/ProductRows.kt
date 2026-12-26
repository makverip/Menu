package pl.spizarnia.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.OfferPictures
import pl.spizarnia.app.model.UnitCode
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

/** What the pantry and the shopping list both do on a swipe to the right. */
fun deleteSwipe(label: String, onDelete: () -> Unit) =
  SwipeAction(icon = SpizarniaIcons.Trash, label = label, armedColor = StateDanger, onSwiped = onDelete)

/**
 * A list row with an action under each end: [toRight] runs on a swipe to the right, [toLeft] on one
 * to the left. Without [toLeft] the row does not move that way. The same two actions are offered to
 * TalkBack by name.
 */
@Composable
fun SwipeableRow(
  itemKey: Any,
  toRight: SwipeAction,
  modifier: Modifier = Modifier,
  toLeft: SwipeAction? = null,
  minHeight: Dp = 64.dp,
  content: @Composable RowScope.() -> Unit
) {
  val density = LocalDensity.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val currentToRight by rememberUpdatedState(toRight)
  val currentToLeft by rememberUpdatedState(toLeft)

  val dismissThresholdPx = with(density) { 104.dp.toPx() }
  val offsetX = remember { Animatable(0f) }
  var rowWidthPx by remember { mutableFloatStateOf(0f) }
  var crossedThreshold by remember { mutableStateOf(false) }

  Box(
    modifier = modifier
      .fillMaxWidth()
      .onSizeChanged { rowWidthPx = it.width.toFloat() }
      .semantics {
        customActions = listOfNotNull(toRight, toLeft).map { action ->
          CustomAccessibilityAction(action.label) {
            action.onSwiped()
            true
          }
        }
      }
  ) {
    val revealed = if (offsetX.value < 0f) toLeft else toRight
    if (revealed != null) {
      SwipeReveal(
        action = revealed,
        revealedPx = abs(offsetX.value),
        progress = (abs(offsetX.value) / dismissThresholdPx).coerceIn(0f, 1f),
        atEnd = offsetX.value < 0f,
        modifier = Modifier.matchParentSize()
      )
    }
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = minHeight)
        .offset { IntOffset(offsetX.value.roundToInt(), 0) }
        .background(BgPrimary)
        .pointerInput(itemKey) {
          val velocityTracker = VelocityTracker()
          detectHorizontalDragGestures(
            onDragStart = {
              crossedThreshold = false
              velocityTracker.resetTracking()
            },
            onHorizontalDrag = { change, dragAmount ->
              change.consume()
              velocityTracker.addPosition(change.uptimeMillis, change.position)
              val dragged = offsetX.value + dragAmount
              val next = if (currentToLeft == null) dragged.coerceAtLeast(0f) else dragged
              val nowCrossed = abs(next) >= dismissThresholdPx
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
              // The same rule for both ways: far enough, or a quick flick in the same direction.
              val side = if (offsetX.value < 0f) -1f else 1f
              val pulled = abs(offsetX.value)
              val velocity = velocityTracker.calculateVelocity().x * side
              val minFlingOffsetPx = dismissThresholdPx * 0.42f
              val action = if (side < 0f) currentToLeft else currentToRight
              val isSwiped = pulled >= dismissThresholdPx || (velocity > 1100f && pulled >= minFlingOffsetPx)
              if (isSwiped && action != null) {
                val targetOut = if (rowWidthPx > 0f) rowWidthPx else dismissThresholdPx * 3f
                scope.launch {
                  offsetX.animateTo(targetOut * side, tween(durationMillis = 165))
                  action.onSwiped()
                }
              } else {
                crossedThreshold = false
                scope.launch { offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
              }
            }
          )
        },
      verticalAlignment = Alignment.CenterVertically,
      content = content
    )
  }
}

/** "1,5" or "1.5" as typed; null when it is not a number. */
fun parseQty(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()

fun qtyFieldText(qty: Double): String {
  val rounded = (qty * 100).roundToInt() / 100.0
  return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString().replace('.', ',')
}

/**
 * How much of a product: the same sheet for the pantry, the shopping list and the catalog, so a
 * quantity is changed the same way wherever it stands. Rows only show the number and open this.
 *
 * [step] says what one tap on − / + is worth in the chosen unit. [note] is one line under the name,
 * [extra] is whatever else a screen lets you set here. [onSave] gets the typed quantity.
 */
@Composable
fun QuantitySheet(
  title: String,
  initialQty: Double,
  initialUnit: UnitCode,
  lang: AppLanguage,
  onDismiss: () -> Unit,
  onSave: (Double, UnitCode) -> Unit,
  note: String? = null,
  thumb: (@Composable () -> Unit)? = null,
  photoUrl: String = "",
  step: (UnitCode) -> Double = { it.smartStep },
  onDelete: (() -> Unit)? = null,
  extra: (@Composable ColumnScope.() -> Unit)? = null
) {
  val str = stringsFor(lang)
  var unit by remember { mutableStateOf(initialUnit) }
  var qtyText by remember { mutableStateOf(qtyFieldText(initialQty)) }
  val parsed = parseQty(qtyText)

  AppSheet(
    onDismiss = onDismiss,
    title = title,
    subtitle = note,
    leading = thumb,
    footer = {
      if (onDelete != null) {
        SecondaryGrayButton(str.deleteBtn, onDelete, Modifier.weight(1f), leadingIcon = SpizarniaIcons.Trash, danger = true)
      } else {
        SecondaryGrayButton(str.cancelBtn, onDismiss, Modifier.weight(1f))
      }
      PrimaryGreenButton(
        text = str.saveBtn,
        enabled = parsed != null && parsed > 0.0,
        onClick = { parsed?.let { onSave(it, unit) } },
        modifier = Modifier.weight(1f)
      )
    }
  ) {
    if (photoUrl.isNotBlank()) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(200.dp)
          .clip(AppShapes.Control)
          .background(PureWhite)
      ) {
        AsyncNetworkImage(
          url = photoUrl,
          contentDescription = title,
          contentScale = ContentScale.Fit,
          backgroundColor = PureWhite,
          modifier = Modifier.fillMaxSize().padding(8.dp)
        )
      }
    }
    QuantityEditor(
      qtyText = qtyText,
      onQtyTextChange = { qtyText = it },
      unit = unit,
      onUnitChange = { unit = it },
      name = title,
      lang = lang,
      step = step
    )
    extra?.invoke(this)
  }
}

/** `− [ 200 ] +` over the units: how a quantity is typed everywhere. */
@Composable
fun QuantityEditor(
  qtyText: String,
  onQtyTextChange: (String) -> Unit,
  unit: UnitCode,
  onUnitChange: (UnitCode) -> Unit,
  name: String,
  lang: AppLanguage,
  step: (UnitCode) -> Double = { it.smartStep }
) {
  val str = stringsFor(lang)
  val current = parseQty(qtyText) ?: 0.0
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      SquareIconButton(
        icon = SpizarniaIcons.Minus,
        contentDescription = str.decrementQtyContentDesc(name),
        onClick = { onQtyTextChange(qtyFieldText((current - step(unit)).coerceAtLeast(0.0))) },
        size = Dims.Button
      )
      SpizarniaInputField(
        value = qtyText,
        onValueChange = { onQtyTextChange(it.take(8)) },
        placeholder = str.qtyLabel,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        trailingClear = false,
        centered = true,
        modifier = Modifier.weight(1f)
      )
      SquareIconButton(
        icon = SpizarniaIcons.Plus,
        contentDescription = str.incrementQtyContentDesc(name),
        onClick = { onQtyTextChange(qtyFieldText(current + step(unit))) },
        size = Dims.Button
      )
    }
    UnitPickerRow(selected = unit, lang = lang, onSelect = onUnitChange)
  }
}

/** The six units a shopper actually writes on a list: г · кг · мл · л · шт · уп. Tap one or drag the tile. */
@Composable
fun UnitPickerRow(
  selected: UnitCode,
  lang: AppLanguage,
  onSelect: (UnitCode) -> Unit,
  modifier: Modifier = Modifier
) {
  val units = listOf(
    UnitCode.GRAM,
    UnitCode.KILOGRAM,
    UnitCode.MILLILITER,
    UnitCode.LITER,
    UnitCode.PCS,
    UnitCode.PACK
  )
  SegmentedSlider(
    items = units.map { it.label(lang) },
    selectedIndex = units.indexOf(selected),
    onSelect = { onSelect(units[it]) },
    modifier = modifier
  )
}

/**
 * One product in a two-column shelf, the same in the catalog and in the promotions: picture, name,
 * one grey line, then the price on the left and [action] on the right. [terms] go under the price:
 * how many packs it takes and what a single one costs.
 */
@Composable
fun ProductTile(
  name: String,
  meta: String,
  price: String,
  imageUrl: String,
  visualKey: String,
  aisle: AisleCategory?,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  oldPrice: String = "",
  badge: String = "",
  storeId: String? = null,
  storeName: String = "",
  inBasket: Boolean = false,
  note: String = "",
  terms: List<String> = emptyList(),
  action: @Composable () -> Unit
) {
  CompositionLocalProvider(LocalControlColor provides BgOnCard) {
    Column(
      modifier = modifier
        .fillMaxWidth()
        .clip(AppShapes.Card)
        .background(BgCard)
        .border(1.5.dp, if (inBasket) TextPrimary else Color.Transparent, AppShapes.Card)
        .clickable(role = Role.Button, onClick = onClick)
    ) {
      // A piece of a leaflet is higher than wide and has the package on its right: it gets more height,
      // and leaves the left side to the badge.
      val isLeafletPhoto = OfferPictures.isLeafletPhoto(imageUrl)
      Box(modifier = Modifier.fillMaxWidth().height(if (isLeafletPhoto) 168.dp else 128.dp)) {
        ProductThumb(
          imageUrl = imageUrl,
          visualKey = visualKey,
          aisle = aisle,
          size = 112.dp,
          fillContainer = true,
          photoAlignment = if (isLeafletPhoto && badge.isNotBlank()) BiasAlignment(0.8f, 0f) else Alignment.Center,
          modifier = Modifier.fillMaxSize().padding(8.dp)
        )
        if (badge.isNotBlank()) {
          PromoBadgeChip(text = badge, modifier = Modifier.align(Alignment.TopStart).padding(12.dp))
        }
        if (storeId != null) {
          StoreLogoTile(
            storeId = storeId,
            storeName = storeName,
            size = 24.dp,
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
          )
        }
      }
      Column(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)) {
        Text(
          text = name,
          fontFamily = InterFamily,
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          lineHeight = 18.sp,
          color = TextPrimary,
          minLines = 2,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = meta,
          fontFamily = InterFamily,
          fontSize = 12.sp,
          lineHeight = 16.sp,
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(top = 4.dp)
        )
        if (note.isNotBlank()) {
          Text(
            text = note,
            fontFamily = InterFamily,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = price,
              fontFamily = ManropeFamily,
              fontSize = if (price.length > 9) 14.sp else 16.sp,
              lineHeight = 20.sp,
              fontWeight = FontWeight.ExtraBold,
              color = TextPrimary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
            if (oldPrice.isNotBlank()) {
              Text(
                text = oldPrice,
                fontFamily = InterFamily,
                fontSize = 12.sp,
                color = TextTertiary,
                textDecoration = TextDecoration.LineThrough,
                maxLines = 1
              )
            }
          }
          action()
        }
        terms.forEachIndexed { i, line ->
          Text(
            text = line,
            fontFamily = InterFamily,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal,
            color = if (i == 0) TextPrimary else TextSecondary,
            modifier = Modifier.padding(top = if (i == 0) 6.dp else 0.dp)
          )
        }
      }
    }
  }
}

/** The "+" of a tile. [count] > 0 shows how many packs are already in the basket. */
@Composable
fun AddToBasketButton(count: Int, contentDescription: String, onClick: () -> Unit) {
  Box {
    SquareIconButton(SpizarniaIcons.Plus, contentDescription, onClick)
    if (count > 0) {
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .offset(x = 6.dp, y = (-6).dp)
          .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
          .clip(AppShapes.Pill)
          .background(TextPrimary)
          .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = count.toString(),
          fontFamily = ManropeFamily,
          fontSize = 12.sp,
          fontWeight = FontWeight.ExtraBold,
          color = OnAccentDark,
          maxLines = 1
        )
      }
    }
  }
}

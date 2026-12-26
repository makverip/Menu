package pl.spizarnia.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import pl.spizarnia.app.model.Store
import pl.spizarnia.app.ui.theme.*

/** Grey card. Controls inside it take the lighter fill by themselves. */
@Composable
fun AppCard(
  modifier: Modifier = Modifier,
  padding: PaddingValues = PaddingValues(16.dp),
  spacing: androidx.compose.ui.unit.Dp = 12.dp,
  content: @Composable ColumnScope.() -> Unit
) {
  CompositionLocalProvider(LocalControlColor provides BgOnCard) {
    Column(
      modifier = modifier
        .fillMaxWidth()
        .clip(AppShapes.Card)
        .background(BgCard)
        .padding(padding),
      verticalArrangement = Arrangement.spacedBy(spacing),
      content = content
    )
  }
}

/**
 * The one bottom sheet. It opens at the full height of its content, scrolls when that is taller than
 * the screen, and keeps [footer] (its buttons) in view all the time.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(
  onDismiss: () -> Unit,
  title: String,
  subtitle: String? = null,
  leading: (@Composable () -> Unit)? = null,
  scrollable: Boolean = true,
  spacing: androidx.compose.ui.unit.Dp = 16.dp,
  footer: (@Composable RowScope.() -> Unit)? = null,
  /** Asked when the sheet is swiped down or left by a tap outside: false keeps it where it is. "Back" goes to [onDismiss]. */
  canDismiss: () -> Boolean = { true },
  content: @Composable ColumnScope.() -> Unit
) {
  val latestCanDismiss by rememberUpdatedState(canDismiss)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(
      skipPartiallyExpanded = true,
      confirmValueChange = { it != SheetValue.Hidden || latestCanDismiss() }
    ),
    shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    containerColor = BgCard,
    contentColor = TextPrimary
  ) {
    CompositionLocalProvider(LocalControlColor provides BgOnCard) {
      Column(modifier = Modifier.fillMaxWidth().imePadding()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = Dims.Screen).padding(bottom = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          leading?.invoke()
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleLarge,
              color = TextPrimary,
              maxLines = 3,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.semantics { heading() }
            )
            if (!subtitle.isNullOrBlank()) {
              Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
          }
        }
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = Dims.Screen)
            .padding(bottom = 16.dp),
          verticalArrangement = Arrangement.spacedBy(spacing),
          content = content
        )
        if (footer != null) {
          HorizontalDivider(thickness = 1.dp, color = LineRegular)
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dims.Screen, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = footer
          )
        }
      }
    }
  }
}

/**
 * The one dialog: title and text on the left, buttons at the bottom right. Deleting is never green:
 * pass [confirmDanger] and the button turns grey with a red label. With [extraText] the answers stack
 * over the full width: confirm, extra, dismiss.
 */
@Composable
fun AppDialog(
  title: String,
  onDismiss: () -> Unit,
  confirmText: String,
  onConfirm: () -> Unit,
  text: String? = null,
  confirmEnabled: Boolean = true,
  confirmDanger: Boolean = false,
  dismissText: String? = null,
  onDismissButton: () -> Unit = onDismiss,
  extraText: String? = null,
  onExtra: () -> Unit = {},
  dismissDanger: Boolean = false,
  /** Cooking mode asks for taller buttons here too. */
  buttonHeight: androidx.compose.ui.unit.Dp = Dims.Button,
  content: (@Composable ColumnScope.() -> Unit)? = null
) {
  Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    CompositionLocalProvider(LocalControlColor provides BgOnCard) {
      Column(
        modifier = Modifier
          .padding(horizontal = Dims.Screen, vertical = 24.dp)
          .imePadding()
          .widthIn(max = 420.dp)
          .fillMaxWidth()
          .clip(AppShapes.Card)
          .background(BgCard)
          .border(1.dp, LineRegular, AppShapes.Card)
          .padding(20.dp)
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          color = TextPrimary,
          modifier = Modifier.semantics { heading() }
        )
        Column(
          modifier = Modifier
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
          if (!text.isNullOrBlank()) {
            Text(text = text, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
          }
          content?.invoke(this)
        }
        Spacer(Modifier.height(20.dp))
        if (extraText != null) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val wide = Modifier.fillMaxWidth()
            PrimaryGreenButton(confirmText, onConfirm, wide, height = buttonHeight, enabled = confirmEnabled)
            SecondaryGrayButton(extraText, onExtra, wide, height = buttonHeight)
            if (dismissText != null) {
              SecondaryGrayButton(dismissText, onDismissButton, wide, height = buttonHeight, danger = dismissDanger)
            }
          }
        } else {
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            if (dismissText != null) {
              SecondaryGrayButton(dismissText, onDismissButton, height = Dims.ButtonSmall)
            }
            if (confirmDanger) {
              SecondaryGrayButton(confirmText, onConfirm, height = Dims.ButtonSmall, enabled = confirmEnabled, danger = true)
            } else {
              PrimaryGreenButton(confirmText, onConfirm, height = Dims.ButtonSmall, enabled = confirmEnabled)
            }
          }
        }
      }
    }
  }
}

/** Second-level screen header: back arrow, title, and an optional thing on the right. */
@Composable
fun SubScreenHeader(
  title: String,
  backDescription: String,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  trailing: (@Composable () -> Unit)? = null
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = Dims.Screen, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    CircleIconButton(SpizarniaIcons.ChevronLeft, backDescription, onBack)
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        color = TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() }
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    trailing?.invoke()
  }
}

/** The bar a screen's main button stands on: page colour, a line above, nothing shows through. */
@Composable
fun BottomActionBar(
  modifier: Modifier = Modifier,
  aboveSystemBar: Boolean = true,
  caption: String? = null,
  content: @Composable RowScope.() -> Unit
) {
  Column(modifier = modifier.fillMaxWidth().background(BgPrimary)) {
    HorizontalDivider(thickness = 1.dp, color = LineSubtle)
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .then(if (aboveSystemBar) Modifier.navigationBarsPadding() else Modifier)
        .padding(horizontal = Dims.Screen, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
      )
      if (caption != null) {
        Text(
          text = caption,
          style = MaterialTheme.typography.labelMedium,
          color = TextTertiary,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth()
        )
      }
    }
  }
}

/** Nothing to show: says what happened and gives one button that helps. */
@Composable
fun EmptyStateCard(
  title: String,
  modifier: Modifier = Modifier,
  body: String? = null,
  actionText: String? = null,
  actionIcon: ImageVector? = null,
  onAction: () -> Unit = {}
) {
  AppCard(modifier = modifier, padding = PaddingValues(20.dp), spacing = 8.dp) {
    Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
    if (!body.isNullOrBlank()) {
      Text(text = body, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    }
    if (actionText != null) {
      Spacer(Modifier.height(4.dp))
      SecondaryGrayButton(
        text = actionText,
        onClick = onAction,
        leadingIcon = actionIcon,
        modifier = Modifier.fillMaxWidth()
      )
    }
  }
}

/**
 * The shops side by side, in two rows where their names do not fit one. The chosen one is outlined
 * in white. In one row a longer name gets a wider tile, so the outline goes round "Biedronka", not
 * through it.
 */
@Composable
fun StorePickerRow(stores: List<Store>, selectedId: String, onSelect: (String) -> Unit) {
  val measurer = rememberTextMeasurer()
  val nameStyle = MaterialTheme.typography.labelSmall
  val widths = with(LocalDensity.current) {
    stores.associate { it.id to max(measurer.measure(it.name, nameStyle, maxLines = 1).size.width.toDp(), 44.dp) + 9.dp }
  }
  val gap = 2.dp
  BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    val isOneRow = stores.fold(-gap) { sum, store -> sum + widths.getValue(store.id) + gap } <= maxWidth
    val perRow = if (isOneRow) stores.size.coerceAtLeast(1) else (stores.size + 1) / 2
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      stores.chunked(perRow).forEach { row ->
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
          row.forEach { store ->
            StorePickerTile(
              store = store,
              active = store.id == selectedId,
              onSelect = onSelect,
              modifier = Modifier.weight(if (isOneRow) widths.getValue(store.id).value else 1f)
            )
          }
          repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
        }
      }
    }
  }
}

@Composable
private fun StorePickerTile(store: Store, active: Boolean, onSelect: (String) -> Unit, modifier: Modifier) {
  Column(
    modifier = modifier
      .clip(AppShapes.Control)
      .background(if (active) BgInput else Color.Transparent)
      .border(1.5.dp, if (active) TextPrimary else Color.Transparent, AppShapes.Control)
      .selectable(selected = active, role = Role.RadioButton) { onSelect(store.id) }
      .padding(vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    StoreLogoTile(storeId = store.id, storeName = store.name)
    Text(
      text = store.name,
      style = MaterialTheme.typography.labelSmall,
      color = if (active) TextPrimary else TextSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 4.dp)
    )
  }
}

/**
 * A shop to choose. One choice: white outline. Several ([checked] not null): a checkbox instead.
 * [isCompact] leaves the tick out where [trailing] needs the room.
 */
@Composable
fun StoreChoiceRow(
  store: Store,
  subtitle: String,
  onClick: () -> Unit,
  selected: Boolean = false,
  checked: Boolean? = null,
  isCompact: Boolean = false,
  trailing: (@Composable () -> Unit)? = null
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(AppShapes.Control)
      .background(LocalControlColor.current)
      .border(1.5.dp, if (selected) TextPrimary else Color.Transparent, AppShapes.Control)
      .then(
        if (checked == null) Modifier.clickable(role = Role.Button, onClick = onClick)
        else Modifier.toggleable(value = checked, role = Role.Checkbox) { onClick() }
      )
      .padding(12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    StoreLogoTile(storeId = store.id, storeName = store.name)
    Column(modifier = Modifier.weight(1f)) {
      Text(text = store.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
      if (subtitle.isNotBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
    trailing?.invoke()
    if (checked != null) SpizarniaCheckbox(checked = checked)
    else if (selected && !isCompact) {
      Icon(SpizarniaIcons.Check, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(20.dp))
    }
  }
}

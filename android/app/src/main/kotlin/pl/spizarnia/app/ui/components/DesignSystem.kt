package pl.spizarnia.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.R
import pl.spizarnia.app.ui.theme.*

/**
 * Fill of a grey control: a step lighter than whatever it lies on. The page uses [BgInput]; cards,
 * sheets and dialogs provide [BgOnCard], so a chip or a button never sinks into its card.
 */
val LocalControlColor = compositionLocalOf { BgInput }

@DrawableRes
fun storeLogoRes(storeId: String): Int = when (storeId.lowercase()) {
  "biedronka" -> R.drawable.logo_biedronka
  "lidl" -> R.drawable.logo_lidl
  "kaufland" -> R.drawable.logo_kaufland
  "auchan" -> R.drawable.logo_auchan
  "dino" -> R.drawable.logo_dino
  "netto" -> R.drawable.logo_netto
  else -> R.drawable.logo_lidl
}

/** Shop logo on white, always a rounded square: a circle crops the wide logos into a blot. */
@Composable
fun StoreLogoTile(
  storeId: String,
  storeName: String,
  size: Dp = 44.dp,
  modifier: Modifier = Modifier
) {
  Box(
    modifier = modifier
      .size(size)
      .clip(RoundedCornerShape(size * 0.28f))
      .background(PureWhite)
      .padding(size * 0.1f),
    contentAlignment = Alignment.Center
  ) {
    Image(
      painter = painterResource(id = storeLogoRes(storeId)),
      contentDescription = storeName,
      contentScale = ContentScale.Fit,
      modifier = Modifier.fillMaxSize()
    )
  }
}

/** One frame for every button, so a green and a grey one side by side always match. */
@Composable
private fun ButtonFrame(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier,
  height: Dp,
  enabled: Boolean,
  icon: ImageVector?,
  iconAtEnd: Boolean,
  fill: Color,
  content: Color,
  weight: FontWeight
) {
  val shape = AppShapes.Control
  val fg = if (enabled) content else TextDisabled
  // A switched-off button is an outline: it must not look like the grey button next to it.
  val surface = if (enabled) Modifier.background(fill) else Modifier.border(1.dp, LineRegular, shape)
  Row(
    modifier = modifier
      .heightIn(min = height)
      .clip(shape)
      .then(surface)
      .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically
  ) {
    val glyph: @Composable () -> Unit = {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = fg,
          modifier = Modifier.size(if (height < Dims.Button) 18.dp else 20.dp)
        )
      }
    }
    if (!iconAtEnd) glyph()
    val fontSize = when {
      height >= Dims.ButtonLarge -> 18.sp
      height >= Dims.Button -> 16.sp
      else -> 14.sp
    }
    // One word cannot go on two lines: with a very large font it is made to fit instead of being cut in two.
    val isOneWord = ' ' !in text
    BasicText(
      text = text,
      style = TextStyle(
        fontFamily = InterFamily,
        fontWeight = weight,
        fontSize = fontSize,
        lineHeight = if (height >= Dims.ButtonLarge) 22.sp else 20.sp,
        color = fg,
        textAlign = TextAlign.Center
      ),
      maxLines = if (isOneWord) 1 else 2,
      softWrap = !isOneWord,
      overflow = TextOverflow.Ellipsis,
      autoSize = if (isOneWord) TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = fontSize, stepSize = 0.5.sp) else null,
      modifier = Modifier.weight(1f, fill = false)
    )
    if (iconAtEnd) glyph()
  }
}

/** What a screen reader calls the "×" that empties a field, in the app's language. */
val LocalClearLabel = staticCompositionLocalOf { "" }

/** The one main action of a screen, sheet or dialog. Never two at once, never for deleting. */
@Composable
fun PrimaryGreenButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  height: Dp = Dims.Button,
  enabled: Boolean = true,
  leadingIcon: ImageVector? = null,
  trailingIcon: ImageVector? = null
) = ButtonFrame(
  text = text,
  onClick = onClick,
  modifier = modifier,
  height = height,
  enabled = enabled,
  icon = leadingIcon ?: trailingIcon,
  iconAtEnd = leadingIcon == null && trailingIcon != null,
  fill = AccentGreen,
  content = OnAccentDark,
  weight = FontWeight.Bold
)

/** Everything else. [danger] is for deleting: the same button with a red label. */
@Composable
fun SecondaryGrayButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  height: Dp = Dims.Button,
  enabled: Boolean = true,
  leadingIcon: ImageVector? = null,
  danger: Boolean = false
) = ButtonFrame(
  text = text,
  onClick = onClick,
  modifier = modifier,
  height = height,
  enabled = enabled,
  icon = leadingIcon,
  iconAtEnd = false,
  fill = LocalControlColor.current,
  content = if (danger) StateDanger else TextPrimary,
  weight = FontWeight.SemiBold
)

/** Quiet underlined link with a full-size touch area. */
@Composable
fun TextLinkButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  danger: Boolean = false
) {
  Box(
    modifier = modifier
      .heightIn(min = Dims.ButtonSmall)
      .clip(AppShapes.Badge)
      .clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.CenterStart
  ) {
    Text(
      text = text,
      fontFamily = InterFamily,
      fontWeight = FontWeight.SemiBold,
      fontSize = 14.sp,
      color = if (danger) StateDanger else TextSecondary,
      textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline
    )
  }
}

/** Square icon button: 52 beside a field, 44 on a card or in a stepper. Always grey. */
@Composable
fun SquareIconButton(
  icon: ImageVector,
  contentDescription: String?,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  size: Dp = Dims.ButtonSmall,
  enabled: Boolean = true
) {
  Box(
    modifier = modifier
      .size(size)
      .clip(AppShapes.Control)
      .background(LocalControlColor.current)
      .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = if (enabled) TextPrimary else TextDisabled,
      modifier = Modifier.size(if (size >= Dims.ButtonLarge) 26.dp else 20.dp)
    )
  }
}

/** The one way to change a number with buttons: `−  value  +`, the value always in the middle. */
@Composable
fun ValueStepper(
  value: String,
  onDecrement: () -> Unit,
  onIncrement: () -> Unit,
  modifier: Modifier = Modifier,
  size: Dp = Dims.ButtonSmall,
  decrementEnabled: Boolean = true,
  incrementEnabled: Boolean = true,
  decrementDesc: String? = null,
  incrementDesc: String? = null
) {
  val large = size >= Dims.ButtonLarge
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically
  ) {
    SquareIconButton(SpizarniaIcons.Minus, decrementDesc, onDecrement, size = size, enabled = decrementEnabled)
    Text(
      text = value,
      fontFamily = ManropeFamily,
      fontWeight = FontWeight.ExtraBold,
      fontSize = if (large) 30.sp else 16.sp,
      color = TextPrimary,
      textAlign = TextAlign.Center,
      maxLines = 1,
      modifier = Modifier.widthIn(min = if (large) 96.dp else 48.dp).padding(horizontal = 4.dp)
    )
    SquareIconButton(SpizarniaIcons.Plus, incrementDesc, onIncrement, size = size, enabled = incrementEnabled)
  }
}

/** One of several views of the same screen. Three or more labels share the width by their length. */
@Composable
fun SegmentedTabBar(
  items: List<String>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(AppShapes.Control)
      .background(LocalControlColor.current)
      .padding(4.dp),
    horizontalArrangement = Arrangement.spacedBy(2.dp)
  ) {
    items.forEachIndexed { idx, label ->
      val active = idx == selectedIndex
      Box(
        modifier = Modifier
          .weight(if (items.size > 2) label.length + 4f else 1f)
          .heightIn(min = 44.dp)
          .clip(AppShapes.Inner)
          .background(if (active) TextPrimary else Color.Transparent)
          .selectable(selected = active, role = Role.Tab) { onSelect(idx) }
          .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = label,
          fontFamily = InterFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = 14.sp,
          color = if (active) OnAccentDark else TextSecondary,
          lineHeight = 17.sp,
          textAlign = TextAlign.Center,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

/** The one chip you tap to choose. Chosen = white, everywhere. */
@Composable
fun AppChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  leadingIcon: ImageVector? = null,
  storeId: String? = null,
  trailingIcon: ImageVector? = null
) {
  val fg = if (selected) OnAccentDark else TextPrimary
  Row(
    modifier = modifier
      .heightIn(min = Dims.Chip)
      .clip(AppShapes.Pill)
      .background(if (selected) TextPrimary else LocalControlColor.current)
      .selectable(selected = selected, role = Role.Button, onClick = onClick)
      .padding(start = if (storeId != null) 6.dp else 14.dp, end = if (trailingIcon != null) 10.dp else 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
  ) {
    if (storeId != null) StoreLogoTile(storeId = storeId, storeName = "", size = 24.dp)
    if (leadingIcon != null) {
      Icon(leadingIcon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
    }
    Text(
      text = label,
      fontFamily = InterFamily,
      fontSize = 14.sp,
      fontWeight = FontWeight.SemiBold,
      color = fg,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
    if (trailingIcon != null) {
      Icon(trailingIcon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
    }
  }
}

@Composable
fun DiscountBadge(
  percent: Int,
  compact: Boolean = false,
  modifier: Modifier = Modifier
) {
  if (percent <= 0) return
  Box(
    modifier = modifier
      .clip(AppShapes.Badge)
      .background(TextPrimary)
      .padding(
        horizontal = if (compact) 6.dp else 8.dp,
        vertical = if (compact) 2.dp else 3.dp
      ),
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = "−$percent%",
      fontFamily = ManropeFamily,
      fontWeight = FontWeight.ExtraBold,
      fontSize = 12.sp,
      color = OnAccentDark
    )
  }
}

/**
 * Leaflet badge in its own words: "2+2 GRATIS", "2-й −70%", "Від 2 шт", "−33%".
 *
 * Unlike [DiscountBadge] this never needs a percentage, so multi-buy mechanics whose
 * `discountPercent` is 0 still get a badge.
 */
@Composable
fun PromoBadgeChip(
  text: String,
  isAccent: Boolean = false,
  compact: Boolean = false,
  modifier: Modifier = Modifier
) {
  if (text.isBlank()) return
  Box(
    modifier = modifier
      .clip(AppShapes.Badge)
      .background(if (isAccent) AccentGreen else TextPrimary)
      .padding(
        horizontal = if (compact) 6.dp else 8.dp,
        vertical = if (compact) 2.dp else 3.dp
      ),
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = text,
      fontFamily = ManropeFamily,
      fontWeight = FontWeight.ExtraBold,
      fontSize = 12.sp,
      color = OnAccentDark,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

@Composable
fun SoftGreenPill(
  text: String,
  darkBackdrop: Boolean = false,
  showCheck: Boolean = true,
  modifier: Modifier = Modifier
) {
  Row(
    modifier = modifier
      .height(Dims.Pill)
      .clip(CircleShape)
      .background(if (darkBackdrop) BgPrimary.copy(alpha = 0.92f) else SoftGreenBg)
      .padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    if (showCheck) {
      Icon(
        imageVector = SpizarniaIcons.Check,
        contentDescription = null,
        tint = SoftGreenText,
        modifier = Modifier.size(16.dp)
      )
    }
    Text(
      text = text,
      fontFamily = InterFamily,
      fontWeight = FontWeight.SemiBold,
      fontSize = 14.sp,
      color = SoftGreenText,
      maxLines = 1
    )
  }
}

@Composable
fun NeutralMetaPill(
  text: String,
  leadingIcon: ImageVector? = null,
  darkBackdrop: Boolean = false,
  brightText: Boolean = false,
  modifier: Modifier = Modifier
) {
  Row(
    modifier = modifier
      .height(Dims.Pill)
      .clip(CircleShape)
      .background(if (darkBackdrop) BgPrimary.copy(alpha = 0.92f) else BgInput)
      .padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    if (leadingIcon != null) {
      Icon(
        imageVector = leadingIcon,
        contentDescription = null,
        tint = if (brightText) TextPrimary else TextSecondary,
        modifier = Modifier.size(16.dp)
      )
    }
    Text(
      text = text,
      fontFamily = InterFamily,
      fontWeight = if (brightText) FontWeight.SemiBold else FontWeight.Medium,
      fontSize = 14.sp,
      color = if (brightText) TextPrimary else TextSecondary,
      maxLines = 1
    )
  }
}

@Composable
fun SpizarniaInputField(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  modifier: Modifier = Modifier,
  leadingIcon: ImageVector? = null,
  singleLine: Boolean = true,
  /** Only with `singleLine = false`: the field starts this tall and grows with the text. */
  minLines: Int = 1,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  keyboardActions: KeyboardActions = KeyboardActions.Default,
  trailingClear: Boolean = true,
  /** Short numbers between a − and a + read better in the middle. */
  centered: Boolean = false,
  /** Applied to the inner text field, so callers can request focus or observe focus changes. */
  textFieldModifier: Modifier = Modifier
) {
  Row(
    modifier = modifier
      .heightIn(min = Dims.Button)
      .clip(AppShapes.Control)
      .background(LocalControlColor.current)
      .padding(start = 16.dp, end = if (trailingClear && value.isNotEmpty()) 4.dp else 16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    if (leadingIcon != null) {
      Icon(
        imageVector = leadingIcon,
        contentDescription = null,
        tint = TextTertiary,
        modifier = Modifier.size(20.dp)
      )
    }
    Box(
      modifier = Modifier.weight(1f).padding(vertical = if (singleLine) 0.dp else 14.dp),
      contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart
    ) {
      if (value.isEmpty()) {
        Text(
          text = placeholder,
          fontFamily = InterFamily,
          fontSize = 16.sp,
          lineHeight = 22.sp,
          color = TextTertiary,
          maxLines = if (singleLine) 1 else 3,
          overflow = TextOverflow.Ellipsis
        )
      }
      BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        minLines = if (singleLine) 1 else minLines,
        textStyle = TextStyle(
          fontFamily = InterFamily,
          fontSize = 16.sp,
          fontWeight = FontWeight.Normal,
          lineHeight = 22.sp,
          textAlign = if (centered) TextAlign.Center else TextAlign.Start,
          color = TextPrimary
        ),
        cursorBrush = SolidColor(AccentGreen),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        modifier = Modifier
          .fillMaxWidth()
          .then(textFieldModifier)
      )
    }
    if (trailingClear && value.isNotEmpty()) {
      Box(
        modifier = Modifier
          .size(Dims.ButtonSmall)
          .clip(CircleShape)
          .clickable(role = Role.Button) { onValueChange("") },
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = SpizarniaIcons.Close,
          contentDescription = LocalClearLabel.current,
          tint = TextTertiary,
          modifier = Modifier.size(18.dp)
        )
      }
    }
  }
}

/** Only the picture of the tick: the row around it is what is tapped, and says what it is about. */
@Composable
fun SpizarniaCheckbox(
  checked: Boolean,
  size: Dp = 24.dp,
  modifier: Modifier = Modifier
) {
  Box(
    modifier = modifier
      .size(size)
      .clip(AppShapes.Badge)
      .background(if (checked) AccentGreen else Color.Transparent)
      .border(
        width = if (checked) 0.dp else 1.75.dp,
        color = if (checked) AccentGreen else TextTertiary,
        shape = AppShapes.Badge
      ),
    contentAlignment = Alignment.Center
  ) {
    if (checked) {
      Icon(
        imageVector = SpizarniaIcons.Check,
        contentDescription = null,
        tint = OnAccentDark,
        modifier = Modifier.size(size * 0.68f)
      )
    }
  }
}

@Composable
fun CircleIconButton(
  icon: ImageVector,
  contentDescription: String?,
  onClick: () -> Unit,
  backgroundColor: Color = LocalControlColor.current,
  iconTint: Color = TextPrimary
) {
  Box(
    modifier = Modifier
      .size(Dims.ButtonSmall)
      .clip(CircleShape)
      .background(backgroundColor)
      .clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = iconTint,
      modifier = Modifier.size(22.dp)
    )
  }
}

@Composable
fun SectionEyebrow(
  text: String,
  modifier: Modifier = Modifier
) {
  Text(
    text = text.uppercase(),
    style = MaterialTheme.typography.labelMedium,
    color = TextTertiary,
    modifier = modifier.semantics { heading() }
  )
}

/** On / off for a setting; the row around it is what is tapped. A checkbox is only for picking things from a list. */
@Composable
fun AppSwitch(checked: Boolean, modifier: Modifier = Modifier) {
  Box(
    modifier = modifier
      .size(width = 48.dp, height = 28.dp)
      .clip(CircleShape)
      .background(if (checked) TextPrimary else LocalControlColor.current)
      .then(if (checked) Modifier else Modifier.border(1.5.dp, TextTertiary, CircleShape))
      .padding(4.dp),
    contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
  ) {
    Box(
      modifier = Modifier
        .size(20.dp)
        .clip(CircleShape)
        .background(if (checked) OnAccentDark else TextTertiary)
    )
  }
}

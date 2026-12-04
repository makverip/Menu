package pl.spizarnia.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.R
import pl.spizarnia.app.ui.theme.*

@DrawableRes
fun storeLogoRes(storeId: String): Int = when (storeId.lowercase()) {
  "biedronka" -> R.drawable.logo_biedronka
  "lidl" -> R.drawable.logo_lidl
  "kaufland" -> R.drawable.logo_kaufland
  "auchan" -> R.drawable.logo_auchan
  "dino" -> R.drawable.logo_dino
  else -> R.drawable.logo_lidl
}

@Composable
fun StoreLogoTile(
  storeId: String,
  storeName: String,
  size: Dp = 48.dp,
  cornerRadius: Dp = 14.dp,
  padding: Dp = 6.dp,
  isCircular: Boolean = false,
  modifier: Modifier = Modifier
) {
  val shape = if (isCircular) CircleShape else RoundedCornerShape(cornerRadius)
  Box(
    modifier = modifier
      .size(size)
      .clip(shape)
      .background(PureWhite)
      .padding(padding),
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

@Composable
fun PrimaryGreenButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  height: Dp = 52.dp,
  enabled: Boolean = true,
  leadingIcon: ImageVector? = null
) {
  val bg = if (enabled) AccentGreen else BgInput
  val fg = if (enabled) OnAccentDark else TextTertiary
  Row(
    modifier = modifier
      .height(height)
      .clip(RoundedCornerShape(16.dp))
      .background(bg)
      .clickable(enabled = enabled, onClick = onClick)
      .padding(horizontal = 20.dp),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically
  ) {
    if (leadingIcon != null) {
      Icon(
        imageVector = leadingIcon,
        contentDescription = null,
        tint = fg,
        modifier = Modifier.size(20.dp)
      )
      Spacer(Modifier.width(8.dp))
    }
    Text(
      text = text,
      fontFamily = InterFamily,
      fontWeight = FontWeight.Bold,
      fontSize = 16.sp,
      color = fg,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

@Composable
fun SecondaryGrayButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  height: Dp = 52.dp,
  leadingIcon: ImageVector? = null
) {
  Row(
    modifier = modifier
      .height(height)
      .clip(RoundedCornerShape(14.dp))
      .background(BgInput)
      .clickable(onClick = onClick)
      .padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically
  ) {
    if (leadingIcon != null) {
      Icon(
        imageVector = leadingIcon,
        contentDescription = null,
        tint = TextPrimary,
        modifier = Modifier.size(18.dp)
      )
      Spacer(Modifier.width(6.dp))
    }
    Text(
      text = text,
      fontFamily = InterFamily,
      fontWeight = FontWeight.SemiBold,
      fontSize = 15.sp,
      color = TextPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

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
      .clip(RoundedCornerShape(14.dp))
      .background(BgCard)
      .padding(4.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    items.forEachIndexed { idx, label ->
      val active = idx == selectedIndex
      Box(
        modifier = Modifier
          .weight(1f)
          .height(40.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (active) TextPrimary else Color.Transparent)
          .clickable { onSelect(idx) }
          .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = label,
          fontFamily = InterFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = 12.5.sp,
          color = if (active) OnAccentDark else TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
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
      .clip(RoundedCornerShape(if (compact) 6.dp else 8.dp))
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
      fontSize = if (compact) 12.sp else 13.sp,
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
      .clip(RoundedCornerShape(if (compact) 6.dp else 8.dp))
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
      fontSize = if (compact) 11.sp else 12.5.sp,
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
      .height(30.dp)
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
      fontSize = 13.sp,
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
      .height(30.dp)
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
      fontSize = 13.sp,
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
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  keyboardActions: KeyboardActions = KeyboardActions.Default,
  trailingClear: Boolean = true,
  /** Applied to the inner text field, so callers can request focus or observe focus changes. */
  textFieldModifier: Modifier = Modifier
) {
  Row(
    modifier = modifier
      .height(52.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(BgInput)
      .padding(horizontal = 16.dp),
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
      modifier = Modifier.weight(1f),
      contentAlignment = Alignment.CenterStart
    ) {
      if (value.isEmpty()) {
        Text(
          text = placeholder,
          fontFamily = InterFamily,
          fontSize = 16.sp,
          color = TextTertiary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        textStyle = TextStyle(
          fontFamily = InterFamily,
          fontSize = 16.sp,
          fontWeight = FontWeight.Normal,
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
          .size(24.dp)
          .clip(CircleShape)
          .clickable { onValueChange("") },
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = SpizarniaIcons.Close,
          contentDescription = null,
          tint = TextTertiary,
          modifier = Modifier.size(16.dp)
        )
      }
    }
  }
}

@Composable
fun SpizarniaCheckbox(
  checked: Boolean,
  onToggle: () -> Unit,
  size: Dp = 24.dp
) {
  Box(
    modifier = Modifier
      .size(size)
      .clip(RoundedCornerShape(7.dp))
      .background(if (checked) AccentGreen else Color.Transparent)
      .border(
        width = if (checked) 0.dp else 1.75.dp,
        color = if (checked) AccentGreen else TextTertiary,
        shape = RoundedCornerShape(7.dp)
      )
      .clickable(onClick = onToggle),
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
  backgroundColor: Color = BgInput,
  iconTint: Color = TextPrimary,
  size: Dp = 44.dp
) {
  Box(
    modifier = Modifier
      .size(size)
      .clip(CircleShape)
      .background(backgroundColor)
      .clickable(onClick = onClick),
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
    modifier = modifier
  )
}

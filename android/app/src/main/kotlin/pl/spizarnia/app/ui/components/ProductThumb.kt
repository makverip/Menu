package pl.spizarnia.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.data.ProductEmoji
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.PantryItem

/** Very dark aisle tints: enough to group products by colour without breaking the monochrome UI. */
private fun aisleTint(aisle: AisleCategory): Pair<Color, Color> = when (aisle) {
  AisleCategory.VEG_FRUIT -> Color(0xFF14231A) to Color(0xFF1D3326)
  AisleCategory.MEAT_FISH -> Color(0xFF2A1718) to Color(0xFF3A2022)
  AisleCategory.DAIRY_EGGS -> Color(0xFF172030) to Color(0xFF212C40)
  AisleCategory.GRAINS_BAKERY -> Color(0xFF2A2214) to Color(0xFF3A2F1C)
  AisleCategory.PANTRY_SPICES -> Color(0xFF241C26) to Color(0xFF332838)
  AisleCategory.DRINKS -> Color(0xFF132428) to Color(0xFF1C3338)
}

/**
 * Square emoji tile for a product. Purely decorative: the product name is always shown next to it,
 * so it is hidden from screen readers.
 */
@Composable
fun ProductThumb(
  emoji: String,
  aisle: AisleCategory,
  modifier: Modifier = Modifier,
  size: Dp = 40.dp
) {
  val (bg, line) = aisleTint(aisle)
  val corner = RoundedCornerShape(size * 0.3f)
  Box(
    modifier = modifier
      .size(size)
      .clip(corner)
      .background(bg)
      .border(1.dp, line, corner)
      .clearAndSetSemantics { },
    contentAlignment = Alignment.Center
  ) {
    Text(
      text = emoji,
      style = TextStyle(
        fontSize = (size.value * 0.5f).sp,
        lineHeight = (size.value * 0.6f).sp,
        textAlign = TextAlign.Center
      )
    )
  }
}

@Composable
fun ProductThumb(
  item: PantryItem,
  modifier: Modifier = Modifier,
  size: Dp = 40.dp
) {
  val emoji = remember(item.ingredientId, item.namePl, item.nameUk, item.aisleId) {
    ProductEmoji.resolve(item.ingredientId, item.namePl, item.nameUk, item.aisle)
  }
  ProductThumb(emoji = emoji, aisle = item.aisle, modifier = modifier, size = size)
}

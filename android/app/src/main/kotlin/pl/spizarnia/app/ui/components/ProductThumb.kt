package pl.spizarnia.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pl.spizarnia.app.data.CanonicalPhotoCatalog
import pl.spizarnia.app.data.ProductVisuals
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.OfferPictures
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.ui.theme.LineRegular
import pl.spizarnia.app.ui.theme.PureWhite

/** Dark aisle tints for the vector-icon fallback, so placeholder tiles still group by colour. */
private fun aisleTint(aisle: AisleCategory?): Pair<Color, Color> = when (aisle) {
  AisleCategory.VEG_FRUIT -> Color(0xFF14231A) to Color(0xFF1D3326)
  AisleCategory.MEAT_FISH -> Color(0xFF2A1718) to Color(0xFF3A2022)
  AisleCategory.DAIRY_EGGS -> Color(0xFF172030) to Color(0xFF212C40)
  AisleCategory.GRAINS_BAKERY -> Color(0xFF2A2214) to Color(0xFF3A2F1C)
  AisleCategory.PANTRY_SPICES -> Color(0xFF241C26) to Color(0xFF332838)
  AisleCategory.FROZEN -> Color(0xFF13222B) to Color(0xFF1B303C)
  AisleCategory.SWEETS_SNACKS -> Color(0xFF2B1D14) to Color(0xFF3C291C)
  AisleCategory.DRINKS -> Color(0xFF132428) to Color(0xFF1C3338)
  AisleCategory.HOUSEHOLD, null -> Color(0xFF1C2024) to Color(0xFF282E34)
}

/**
 * [aisleAccentColor] darkened for the white photo stage, where the pale greys and blues that read
 * well on the dark tile all but vanish.
 */
fun aisleAccentOnLight(aisle: AisleCategory?): Color = lerp(aisleAccentColor(aisle), Color.Black, 0.38f)

/** Per-department icon tint for the dark [aisleTint] tile; see [aisleAccentOnLight] for white. */
fun aisleAccentColor(aisle: AisleCategory?): Color = when (aisle) {
  AisleCategory.VEG_FRUIT -> Color(0xFF6BD98A)
  AisleCategory.MEAT_FISH -> Color(0xFFE2767D)
  AisleCategory.DAIRY_EGGS -> Color(0xFF8FB4E8)
  AisleCategory.GRAINS_BAKERY -> Color(0xFFE0B868)
  AisleCategory.PANTRY_SPICES -> Color(0xFFC9A6E0)
  AisleCategory.FROZEN -> Color(0xFF7FD4E8)
  AisleCategory.SWEETS_SNACKS -> Color(0xFFE09A6B)
  AisleCategory.DRINKS -> Color(0xFF6BC9D9)
  AisleCategory.HOUSEHOLD, null -> Color(0xFFB8C2CC)
}

/** The aisle's icon, or a price tag for an offer whose aisle is not known: a bottle would say that sushi is oil. */
private fun thumbIcon(aisle: AisleCategory?): ImageVector = aisle?.let(SpizarniaIcons::forAisle) ?: SpizarniaIcons.PromoTag

/**
 * Square product tile: the product's canonical picture on a white stage, or the aisle's vector icon
 * when there is none. Purely decorative (the name is always next to it), so hidden from screen readers.
 *
 * With `fillContainer = true` the tile drops its own `.size(size)` and fills whatever box the
 * caller gives it (the catalog's wide photo stage); `size` then only scales the corner radius,
 * padding and icon.
 */
@Composable
fun ProductThumb(
  visualKey: String,
  aisle: AisleCategory?,
  modifier: Modifier = Modifier,
  size: Dp = 40.dp,
  fillContainer: Boolean = false
) {
  val canonicalUrl = remember(visualKey) { CanonicalPhotoCatalog.photoUrlFor(visualKey) }
  if (canonicalUrl.isNotBlank()) {
    NetworkPhotoStage(
      url = canonicalUrl,
      aisle = aisle,
      modifier = modifier,
      size = size,
      fillContainer = fillContainer
    )
    return
  }

  // A small tile is almost a circle; a wide photo stage keeps a card-like radius instead.
  val corner = RoundedCornerShape(if (fillContainer) 14.dp else size * 0.3f)
  val (bg, line) = aisleTint(aisle)
  Box(
    modifier = modifier
      .thenSize(fillContainer, size)
      .clip(corner)
      .clearAndSetSemantics { }
      .background(bg)
      .border(1.dp, line, corner),
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = thumbIcon(aisle),
      contentDescription = null,
      tint = aisleAccentColor(aisle),
      modifier = Modifier.size(size * 0.46f)
    )
  }
}

/** `.size(size)` unless the caller asked the tile to fill the box it was handed. */
private fun Modifier.thenSize(fillContainer: Boolean, size: Dp): Modifier =
  if (fillContainer) this else this.size(size)

/**
 * One photo on a clean light stage, with the aisle's icon showing through until the picture is
 * decoded (or forever, when the phone is offline and the disk cache is empty) — so the tile is
 * never an empty white box.
 */
@Composable
private fun NetworkPhotoStage(
  url: String,
  aisle: AisleCategory?,
  modifier: Modifier,
  size: Dp,
  fillContainer: Boolean,
  photoAlignment: Alignment = Alignment.Center,
  onFailed: (() -> Unit)? = null
) {
  // A fragment of a leaflet fills the tile and brings its own ground.
  val isLeafletPhoto = OfferPictures.isLeafletPhoto(url)
  // Catalog photos are shot on white or shipped with a transparent background, so the tile keeps a
  // clean light surface instead of the dark card colour.
  val corner = RoundedCornerShape(if (fillContainer) 14.dp else size * 0.28f)
  Box(
    modifier = modifier
      .thenSize(fillContainer, size)
      .clip(corner)
      .background(PureWhite)
      .border(1.dp, LineRegular, corner)
      .clearAndSetSemantics { },
    contentAlignment = Alignment.Center
  ) {
    AsyncNetworkImage(
      url = url,
      contentDescription = null,
      contentScale = ContentScale.Fit,
      alignment = photoAlignment,
      backgroundColor = PureWhite,
      isGroundMatched = isLeafletPhoto,
      placeholderIconSize = 0.dp,
      onFailed = onFailed,
      fallbackPlaceholder = {
        Icon(
          imageVector = thumbIcon(aisle),
          contentDescription = null,
          tint = aisleAccentOnLight(aisle),
          modifier = Modifier.size(size * 0.46f)
        )
      },
      modifier = Modifier
        .fillMaxSize()
        .padding(if (isLeafletPhoto) 0.dp else size * 0.08f)
    )
  }
}

/**
 * Tile that prefers the real product photo stored with the item (bundled Open Food Facts extract,
 * the server's picture of an offer's package or a picture fetched online and cached in SQLite) and
 * falls back to the canonical picture or the aisle icon when there is no picture or it does
 * not load.
 */
@Composable
fun ProductThumb(
  imageUrl: String,
  visualKey: String,
  aisle: AisleCategory?,
  modifier: Modifier = Modifier,
  size: Dp = 40.dp,
  fillContainer: Boolean = false,
  /** Where in a wider tile the photo stands. */
  photoAlignment: Alignment = Alignment.Center
) {
  var isBroken by remember(imageUrl) { mutableStateOf(false) }
  if (imageUrl.isBlank() || isBroken) {
    ProductThumb(
      visualKey = visualKey,
      aisle = aisle,
      modifier = modifier,
      size = size,
      fillContainer = fillContainer
    )
    return
  }
  NetworkPhotoStage(
    url = imageUrl,
    aisle = aisle,
    modifier = modifier,
    size = size,
    fillContainer = fillContainer,
    photoAlignment = photoAlignment,
    onFailed = { isBroken = true }
  )
}

@Composable
fun ProductThumb(
  item: PantryItem,
  modifier: Modifier = Modifier,
  size: Dp = 40.dp
) {
  val key = remember(item.ingredientId, item.namePl, item.nameUk, item.aisleId) {
    ProductVisuals.resolveKey(item.ingredientId, item.namePl, item.nameUk, item.aisle)
  }
  ProductThumb(
    imageUrl = item.imageUrl,
    visualKey = key,
    aisle = item.aisle,
    modifier = modifier,
    size = size
  )
}

@Composable
fun ProductThumb(
  item: ShoppingItem,
  modifier: Modifier = Modifier,
  size: Dp = 40.dp
) {
  val key = remember(item.ingredientId, item.namePl, item.nameUk, item.aisleId) {
    ProductVisuals.resolveKey(item.ingredientId, item.namePl, item.nameUk, item.aisle)
  }
  ProductThumb(
    imageUrl = item.imageUrl,
    visualKey = key,
    aisle = item.aisle,
    modifier = modifier,
    size = size
  )
}

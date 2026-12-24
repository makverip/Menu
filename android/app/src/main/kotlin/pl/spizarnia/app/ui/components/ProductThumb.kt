package pl.spizarnia.app.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.spizarnia.app.data.CanonicalPhotoCatalog
import pl.spizarnia.app.data.ProductVisuals
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.OfferPictures
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.ui.theme.BgInput
import pl.spizarnia.app.ui.theme.LineRegular
import pl.spizarnia.app.ui.theme.PureWhite

/** Product pictures bundled in assets/products/<key>.webp (one studio style, see tools/product-pack). */
private object ProductImagePack {
  private const val DIR = "products"

  @Volatile
  private var available: Set<String>? = null
  private val cache = LruCache<String, ImageBitmap>(48)

  fun has(context: Context, key: String): Boolean {
    val keys = available ?: synchronized(this) {
      available ?: runCatching { context.assets.list(DIR)?.toList().orEmpty() }
        .getOrDefault(emptyList())
        .filter { it.endsWith(".webp") }
        .map { it.removeSuffix(".webp") }
        .toSet()
        .also { available = it }
    }
    return key in keys
  }

  fun cached(key: String): ImageBitmap? = cache.get(key)

  suspend fun load(context: Context, key: String): ImageBitmap? = withContext(Dispatchers.IO) {
    cache.get(key)?.let { return@withContext it }
    runCatching {
      context.assets.open("$DIR/$key.webp").use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
    }.getOrNull()?.also { cache.put(key, it) }
  }
}

/** Dark aisle tints for the vector-icon fallback, so placeholder tiles still group by colour. */
private fun aisleTint(aisle: AisleCategory): Pair<Color, Color> = when (aisle) {
  AisleCategory.VEG_FRUIT -> Color(0xFF14231A) to Color(0xFF1D3326)
  AisleCategory.MEAT_FISH -> Color(0xFF2A1718) to Color(0xFF3A2022)
  AisleCategory.DAIRY_EGGS -> Color(0xFF172030) to Color(0xFF212C40)
  AisleCategory.GRAINS_BAKERY -> Color(0xFF2A2214) to Color(0xFF3A2F1C)
  AisleCategory.PANTRY_SPICES -> Color(0xFF241C26) to Color(0xFF332838)
  AisleCategory.FROZEN -> Color(0xFF13222B) to Color(0xFF1B303C)
  AisleCategory.SWEETS_SNACKS -> Color(0xFF2B1D14) to Color(0xFF3C291C)
  AisleCategory.DRINKS -> Color(0xFF132428) to Color(0xFF1C3338)
  AisleCategory.HOUSEHOLD -> Color(0xFF1C2024) to Color(0xFF282E34)
}

/**
 * [aisleAccentColor] darkened for the white photo stage, where the pale greys and blues that read
 * well on the dark tile all but vanish.
 */
fun aisleAccentOnLight(aisle: AisleCategory): Color = lerp(aisleAccentColor(aisle), Color.Black, 0.38f)

/** Per-department icon tint for the dark [aisleTint] tile; see [aisleAccentOnLight] for white. */
fun aisleAccentColor(aisle: AisleCategory): Color = when (aisle) {
  AisleCategory.VEG_FRUIT -> Color(0xFF6BD98A)
  AisleCategory.MEAT_FISH -> Color(0xFFE2767D)
  AisleCategory.DAIRY_EGGS -> Color(0xFF8FB4E8)
  AisleCategory.GRAINS_BAKERY -> Color(0xFFE0B868)
  AisleCategory.PANTRY_SPICES -> Color(0xFFC9A6E0)
  AisleCategory.FROZEN -> Color(0xFF7FD4E8)
  AisleCategory.SWEETS_SNACKS -> Color(0xFFE09A6B)
  AisleCategory.DRINKS -> Color(0xFF6BC9D9)
  AisleCategory.HOUSEHOLD -> Color(0xFFB8C2CC)
}

/**
 * Square product tile: the canonical studio photo on a white stage, the bundled product-pack render
 * for keys without one, or the aisle's vector icon when there is no picture at all. Purely
 * decorative (the name is always next to it), so hidden from screen readers.
 *
 * With `fillContainer = true` the tile drops its own `.size(size)` and fills whatever box the
 * caller gives it (the catalog's wide photo stage); `size` then only scales the corner radius,
 * padding and icon.
 */
@Composable
fun ProductThumb(
  visualKey: String,
  aisle: AisleCategory,
  modifier: Modifier = Modifier,
  size: Dp = 40.dp,
  fillContainer: Boolean = false
) {
  val context = LocalContext.current
  // A small tile is almost a circle; a wide photo stage keeps a card-like radius instead.
  val corner = RoundedCornerShape(if (fillContainer) 14.dp else size * 0.3f)

  // The canonical studio photo comes first, so every generic product sits on the same clean white
  // stage; the dark bundled renders are only a fallback for keys that have no studio photo.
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

  val hasPhoto = remember(visualKey) { ProductImagePack.has(context, visualKey) }
  val photo by produceState(initialValue = ProductImagePack.cached(visualKey), visualKey, hasPhoto) {
    // produceState keeps its value across key changes, so always replace it with this key's picture.
    value = if (hasPhoto) ProductImagePack.cached(visualKey) ?: ProductImagePack.load(context, visualKey) else null
  }

  val base = modifier
    .thenSize(fillContainer, size)
    .clip(corner)
    .clearAndSetSemantics { }

  if (hasPhoto) {
    Box(
      modifier = base
        .background(BgInput)
        .border(1.dp, LineRegular, corner)
    ) {
      photo?.let {
        Image(
          bitmap = it,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
      }
      // Vignette: every photo fades into the same tile colour at the edges, so small differences in
      // the generated backgrounds never show between neighbouring rows.
      Box(
        modifier = Modifier
          .matchParentSize()
          .background(
            Brush.radialGradient(
              0.0f to Color.Transparent,
              0.62f to Color.Transparent,
              1.0f to BgInput.copy(alpha = 0.85f)
            )
          )
      )
    }
  } else {
    val (bg, line) = aisleTint(aisle)
    Box(
      modifier = base
        .background(bg)
        .border(1.dp, line, corner),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = SpizarniaIcons.forAisle(aisle),
        contentDescription = null,
        tint = aisleAccentColor(aisle),
        modifier = Modifier.size(size * 0.46f)
      )
    }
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
  aisle: AisleCategory,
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
          imageVector = SpizarniaIcons.forAisle(aisle),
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
 * falls back to the canonical photo / bundled pack / aisle icon when there is no picture or it does
 * not load.
 */
@Composable
fun ProductThumb(
  imageUrl: String,
  visualKey: String,
  aisle: AisleCategory,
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

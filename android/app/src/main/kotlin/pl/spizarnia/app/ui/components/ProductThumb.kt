package pl.spizarnia.app.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.spizarnia.app.data.ProductVisuals
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.ui.theme.BgInput
import pl.spizarnia.app.ui.theme.LineRegular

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

/** Dark aisle tints for the emoji fallback, so emoji tiles still group by colour. */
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
 * Square product tile: the studio photo from the product pack, or the key's emoji while the pack
 * has no picture for it. Purely decorative (the name is always next to it), so hidden from
 * screen readers.
 */
@Composable
fun ProductThumb(
  visualKey: String,
  aisle: AisleCategory,
  modifier: Modifier = Modifier,
  size: Dp = 40.dp
) {
  val context = LocalContext.current
  val corner = RoundedCornerShape(size * 0.3f)
  val hasPhoto = remember(visualKey) { ProductImagePack.has(context, visualKey) }
  val photo by produceState(initialValue = ProductImagePack.cached(visualKey), visualKey, hasPhoto) {
    // produceState keeps its value across key changes, so always replace it with this key's picture.
    value = if (hasPhoto) ProductImagePack.cached(visualKey) ?: ProductImagePack.load(context, visualKey) else null
  }

  val base = modifier
    .size(size)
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
      Text(
        text = ProductVisuals.emojiFor(visualKey),
        style = TextStyle(
          fontSize = (size.value * 0.5f).sp,
          lineHeight = (size.value * 0.6f).sp,
          textAlign = TextAlign.Center
        )
      )
    }
  }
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
  ProductThumb(visualKey = key, aisle = item.aisle, modifier = modifier, size = size)
}

package pl.spizarnia.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.AccentGreen
import pl.spizarnia.app.ui.theme.InterFamily

/** Where on its page an offer is printed, in shares of the page's width and height; null when unknown. */
internal fun leafletBoxArea(place: String): Rect? {
  // A corner next to the edge may be written "1.0E-4": that minus is no separator.
  val corners = place.substringAfterLast('/').split(Regex("(?<![eE])-")).mapNotNull { it.toFloatOrNull() }
  if (corners.size != 4) return null
  val (x1, y1, x2, y2) = corners
  return Rect(x1.coerceIn(0f, 1f), y1.coerceIn(0f, 1f), x2.coerceIn(0f, 1f), y2.coerceIn(0f, 1f))
    .takeIf { it.width > 0.01f && it.height > 0.005f }
}

/** The leaflet page [promo] is printed on, opened at the offer itself: pinch to zoom, drag to look around. */
@Composable
fun LeafletPageDialog(promo: StorePromo, lang: AppLanguage, onDismiss: () -> Unit) {
  val str = stringsFor(lang)
  val context = LocalContext.current
  var page by remember(promo.leafletPageUrl) { mutableStateOf<ImageBitmap?>(null) }
  var failed by remember(promo.leafletPageUrl) { mutableStateOf(false) }
  LaunchedEffect(promo.leafletPageUrl) {
    page = withContext(Dispatchers.Default) {
      ImageCacheManager.photoBytes(context, promo.leafletPageUrl)?.let { bytes ->
        // A page is six megapixels: two bytes a pixel are plenty for a leaflet.
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
      }
    }
    failed = page == null
  }

  Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black),
      contentAlignment = Alignment.Center
    ) {
      val bitmap = page
      when {
        bitmap != null -> LeafletPage(bitmap, leafletBoxArea(promo.leafletPlace), promo.productTitle(lang))
        failed -> Text(
          text = str.leafletPageFailed,
          color = Color.White,
          fontFamily = InterFamily,
          fontSize = 15.sp,
          modifier = Modifier.padding(24.dp)
        )
        else -> CircularProgressIndicator(color = AccentGreen)
      }
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .statusBarsPadding()
          .navigationBarsPadding()
          .padding(12.dp)
          .size(48.dp)
          .clip(CircleShape)
          .background(Color.Black.copy(alpha = 0.65f))
          .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
      ) {
        Icon(SpizarniaIcons.Close, contentDescription = str.closeBtn, tint = Color.White, modifier = Modifier.size(22.dp))
      }
    }
  }
}

@Composable
private fun LeafletPage(page: ImageBitmap, area: Rect?, title: String) {
  var view by remember { mutableStateOf(IntSize.Zero) }
  var scale by remember { mutableFloatStateOf(0f) }
  var offset by remember { mutableStateOf(Offset.Zero) }

  /** Shows the whole page. */
  fun fitScale() = minOf(view.width / page.width.toFloat(), view.height / page.height.toFloat())

  /** Keeps the page on the screen: centred while it is smaller, without gaps at the edges once bigger. */
  fun clamped(o: Offset, s: Float): Offset {
    fun axis(v: Float, screen: Float, size: Float) =
      if (size <= screen) (screen - size) / 2f else v.coerceIn(screen - size, 0f)
    return Offset(axis(o.x, view.width.toFloat(), page.width * s), axis(o.y, view.height.toFloat(), page.height * s))
  }

  fun centreOn(area: Rect) {
    val w = area.width * page.width
    val h = area.height * page.height
    val s = (minOf(view.width / w, view.height / h) * 0.86f).coerceIn(fitScale(), fitScale() * MAX_ZOOM)
    scale = s
    offset = clamped(
      Offset(
        view.width / 2f - area.center.x * page.width * s,
        view.height / 2f - area.center.y * page.height * s
      ),
      s
    )
  }

  LaunchedEffect(view, page) {
    if (view != IntSize.Zero) centreOn(area ?: Rect(0f, 0f, 1f, 1f))
  }

  Canvas(
    modifier = Modifier
      .fillMaxSize()
      .semantics { contentDescription = title }
      .onSizeChanged { view = it }
      .pointerInput(page) {
        detectTransformGestures { centroid, pan, zoom, _ ->
          val next = (scale * zoom).coerceIn(fitScale(), fitScale() * MAX_ZOOM)
          // The point under the fingers stays under them.
          offset = clamped(centroid + pan - (centroid - offset) * (next / scale), next)
          scale = next
        }
      }
      .pointerInput(page) {
        // A double tap goes from the offer to the whole page and back.
        detectTapGestures(onDoubleTap = {
          if (scale > fitScale() * 1.05f) centreOn(Rect(0f, 0f, 1f, 1f)) else area?.let { centreOn(it) }
        })
      }
  ) {
    if (scale <= 0f) return@Canvas
    drawImage(
      image = page,
      dstOffset = IntOffset(offset.x.roundToInt(), offset.y.roundToInt()),
      dstSize = IntSize((page.width * scale).roundToInt(), (page.height * scale).roundToInt()),
      filterQuality = FilterQuality.Medium
    )
    if (area != null) {
      drawRoundRect(
        color = AccentGreen,
        topLeft = Offset(offset.x + area.left * page.width * scale, offset.y + area.top * page.height * scale),
        size = Size(area.width * page.width * scale, area.height * page.height * scale),
        cornerRadius = CornerRadius(10.dp.toPx()),
        style = Stroke(width = 4.dp.toPx())
      )
    }
  }
}

private const val MAX_ZOOM = 6f

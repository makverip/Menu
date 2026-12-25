package pl.spizarnia.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.spizarnia.app.ui.theme.BgPhotoSlot
import pl.spizarnia.app.ui.theme.TextTertiary
import pl.spizarnia.app.data.MAX_PHOTO_BYTES
import pl.spizarnia.app.data.readAtMost

internal object ImageCacheManager {
  // 20 MB in-memory bitmap cache
  private val memoryCache = object : LruCache<String, Bitmap>(20 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
  }

  fun getFromMemory(url: String): Bitmap? =
    if (url.isBlank()) null else synchronized(memoryCache) { memoryCache.get(url) }

  private fun putInMemory(url: String, bmp: Bitmap) {
    synchronized(memoryCache) { memoryCache.put(url, bmp) }
  }

  private fun cacheFile(context: Context, url: String): File {
    val dir = File(context.cacheDir, "spizarnia_img_cache").apply { mkdirs() }
    val digest = MessageDigest.getInstance("SHA-256")
      .digest(url.toByteArray(Charsets.UTF_8))
      .joinToString("") { "%02x".format(it) }
      .take(32)
    return File(dir, "$digest.bin")
  }

  private fun decodeDownsampled(bytes: ByteArray, maxDimPx: Int = 720): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (bounds.outWidth / sample > maxDimPx || bounds.outHeight / sample > maxDimPx) {
      sample *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply {
      inSampleSize = sample
      inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return try {
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    } catch (_: OutOfMemoryError) {
      null
    }
  }

  suspend fun loadBitmap(context: Context, url: String): Bitmap? {
    if (url.isBlank()) return null
    getFromMemory(url)?.let { return it }

    if (url.startsWith("asset://")) {
      return withContext(Dispatchers.IO) {
        getFromMemory(url)?.let { return@withContext it }
        val assetPath = url.removePrefix("asset://").trimStart('/')
        val bytes = runCatching {
          context.assets.open(assetPath).use { it.readBytes() }
        }.getOrNull() ?: return@withContext null
        val bmp = decodeDownsampled(bytes)
        if (bmp != null) putInMemory(url, bmp)
        bmp
      }
    }

    if (url.startsWith("file://")) {
      return withContext(Dispatchers.IO) {
        getFromMemory(url)?.let { return@withContext it }
        val f = File(url.removePrefix("file://"))
        if (!f.exists()) return@withContext null
        val bytes = runCatching { f.readBytes() }.getOrNull() ?: return@withContext null
        val bmp = decodeDownsampled(bytes)
        if (bmp != null) putInMemory(url, bmp)
        bmp
      }
    }

    if (!url.startsWith("http")) return null

    return withContext(Dispatchers.IO) {
      getFromMemory(url)?.let { return@withContext it }
      val bmp = photoBytes(context, url)?.let { decodeDownsampled(it) } ?: return@withContext null
      putInMemory(url, bmp)
      bmp
    }
  }

  /** The photo's file as the server has it, from the disk cache or else the network. */
  private suspend fun photoBytes(context: Context, url: String): ByteArray? = withContext(Dispatchers.IO) {
    val diskFile = cacheFile(context, url)
    if (diskFile.exists() && diskFile.length() in 201..MAX_PHOTO_BYTES.toLong()) {
      runCatching { diskFile.readBytes() }.getOrNull()?.takeIf { isPicture(it) }?.let { return@withContext it }
    }
    val conn = runCatching {
      (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 6000
        readTimeout = 6000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "Mozilla/5.0 (Android 15; Spizarnia/2.0)")
        setRequestProperty("Accept", "image/webp,image/png,image/jpeg,*/*")
      }
    }.getOrNull() ?: return@withContext null
    try {
      if (conn.responseCode !in 200..299) return@withContext null
      val bytes = conn.inputStream.use { it.readAtMost(MAX_PHOTO_BYTES) }
      if (bytes.size <= 200) return@withContext null
      runCatching { diskFile.writeBytes(bytes) }
      bytes
    } catch (_: Exception) {
      null
    } finally {
      conn.disconnect()
    }
  }

  private fun isPicture(bytes: ByteArray): Boolean {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    return bounds.outWidth > 0 && bounds.outHeight > 0
  }
}

/** The middle colour of the picture's left and right edges, channel by channel. */
private fun ImageBitmap.sideColor(): Color {
  val sides = listOf(0, width - 1).flatMap { x ->
    val column = toPixelMap(startX = x, startY = 0, width = 1, height = height)
    (0 until height).map { column[0, it] }
  }
  fun middle(channel: (Color) -> Float): Float = sides.map(channel).sorted()[sides.size / 2]
  return Color(middle { it.red }, middle { it.green }, middle { it.blue })
}

@Composable
fun AsyncNetworkImage(
  url: String,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Crop,
  alignment: Alignment = Alignment.Center,
  placeholderIconSize: Dp = 28.dp,
  backgroundColor: Color = BgPhotoSlot,
  /** Whether what the picture leaves free takes the colour of its sides, as for a piece cut from a page. */
  isGroundMatched: Boolean = false,
  fallbackPlaceholder: (@Composable () -> Unit)? = null,
  onFailed: (() -> Unit)? = null
) {
  val context = LocalContext.current
  var bitmap by remember(url) {
    mutableStateOf<ImageBitmap?>(ImageCacheManager.getFromMemory(url)?.asImageBitmap())
  }

  LaunchedEffect(url) {
    if (bitmap == null && (url.startsWith("http") || url.startsWith("asset://") || url.startsWith("file://"))) {
      val loaded = ImageCacheManager.loadBitmap(context, url)
      if (loaded != null) {
        bitmap = loaded.asImageBitmap()
      } else {
        onFailed?.invoke()
      }
    }
  }

  val ground = remember(bitmap, isGroundMatched) { bitmap?.takeIf { isGroundMatched }?.sideColor() }
  Box(
    modifier = modifier.background(ground ?: backgroundColor),
    contentAlignment = Alignment.Center
  ) {
    val currentBmp = bitmap
    if (currentBmp != null) {
      Image(
        bitmap = currentBmp,
        contentDescription = contentDescription,
        contentScale = contentScale,
        alignment = alignment,
        modifier = Modifier.fillMaxSize()
      )
    } else if (fallbackPlaceholder != null) {
      fallbackPlaceholder()
    } else if (placeholderIconSize > 0.dp) {
      Icon(
        imageVector = SpizarniaIcons.Camera,
        contentDescription = contentDescription,
        tint = TextTertiary,
        modifier = Modifier.size(placeholderIconSize)
      )
    }
  }
}

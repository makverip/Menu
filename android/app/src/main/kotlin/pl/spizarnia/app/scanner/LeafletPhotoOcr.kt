package pl.spizarnia.app.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import pl.spizarnia.app.domain.OcrLine
import pl.spizarnia.app.ui.components.ImageCacheManager

/** Finds the text on a leaflet box's photo, on the phone itself. */
class LeafletPhotoOcr(context: Context) {

  private val appContext = context.applicationContext
  private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

  fun close() {
    runCatching { recognizer.close() }
  }

  /**
   * The lines on the photo at [url]: one look at it as it is and, when that [isEnough] not, a second one
   * at a small photo enlarged. Null when it could not be fetched or read, so it is worth another try.
   */
  suspend fun read(url: String, keepPhoto: Boolean, isEnough: (List<OcrLine>) -> Boolean): List<List<OcrLine>>? {
    val bytes = ImageCacheManager.photoBytes(appContext, url, keepPhoto) ?: return null
    return withContext(Dispatchers.Default) {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
      var sample = 1
      while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE_PX) sample *= 2
      val photo = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: return@withContext null
      try {
        val first = linesOn(photo) ?: return@withContext null
        if (maxOf(photo.width, photo.height) >= SMALL_SIDE_PX || isEnough(first)) return@withContext listOf(first)
        val enlarged = Bitmap.createScaledBitmap(photo, photo.width * 2, photo.height * 2, true)
        val second = try { linesOn(enlarged) } finally { enlarged.recycle() }
        listOfNotNull(first, second)
      } finally {
        photo.recycle()
      }
    }
  }

  private suspend fun linesOn(bitmap: Bitmap): List<OcrLine>? {
    val text = runCatching {
      withTimeoutOrNull(TIMEOUT_MS) { recognizer.process(InputImage.fromBitmap(bitmap, 0)).await() }
    }.getOrNull() ?: return null
    return text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
      line.boundingBox?.let { OcrLine(line.text, it.left, it.top, it.right, it.bottom) }
    }
  }

  private companion object {
    /** Most boxes are 400 px high, and some of their small print is only read when enlarged. */
    const val SMALL_SIDE_PX = 800

    /** The photos are 400 to 1200 px wide; their small print needs every pixel. */
    const val MAX_SIDE_PX = 2400
    const val TIMEOUT_MS = 15_000L
  }
}

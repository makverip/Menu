package pl.spizarnia.app.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_PAGES = 10
private const val PAGE_WIDTH_PX = 1600
private const val MAX_PAGE_PIXELS = 14_000_000.0

/**
 * The pages of a PDF as pictures on white. False when it cannot be opened: damaged, or behind a password.
 * [onLeftOut] hears how many pages were not read: too many, or damaged.
 */
internal suspend fun forEachPdfPage(
  context: Context,
  pdf: ByteArray,
  onLeftOut: (Int) -> Unit,
  onPage: suspend (Bitmap) -> Unit
): Boolean = withContext(Dispatchers.IO) {
  // The renderer wants a real file, not bytes.
  val file = File.createTempFile("receipt", ".pdf", context.cacheDir)
  try {
    file.writeBytes(pdf)
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { source ->
      PdfRenderer(source).use { document ->
        if (document.pageCount > MAX_PAGES) onLeftOut(document.pageCount - MAX_PAGES)
        val count = min(document.pageCount, MAX_PAGES)
        var damaged = 0
        for (i in 0 until count) {
          val picture = runCatching { pictureOf(document, i) }.getOrNull()
          if (picture == null) damaged++ else onPage(picture)
        }
        if (damaged in 1 until count) onLeftOut(damaged)
        damaged < count
      }
    }
  } catch (e: CancellationException) {
    throw e
  } catch (_: Exception) {
    false
  } finally {
    file.delete()
  }
}

private fun pictureOf(document: PdfRenderer, index: Int): Bitmap = document.openPage(index).use { page ->
  // A till roll of a hundred products is one page a metre long.
  val scale = min(PAGE_WIDTH_PX.toDouble() / page.width, sqrt(MAX_PAGE_PIXELS / (page.width.toDouble() * page.height)))
  Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888).also {
    it.eraseColor(Color.WHITE)
    page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
  }
}

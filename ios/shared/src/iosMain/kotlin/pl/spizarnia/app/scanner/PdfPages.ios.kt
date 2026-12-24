@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package pl.spizarnia.app.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.toBitmap
import java.io.toNSData
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGSizeMake
import platform.PDFKit.PDFDocument
import platform.PDFKit.kPDFDisplayBoxMediaBox

private const val MAX_PAGES = 10
private const val PAGE_WIDTH_PX = 1600
private const val MAX_PAGE_PIXELS = 14_000_000.0

/** The pages of a PDF as pictures on white. False when it cannot be opened: damaged, or behind a password. [onLeftOut] hears how many pages were too many. */
internal suspend fun forEachPdfPage(
  context: Context,
  pdf: ByteArray,
  onLeftOut: (Int) -> Unit,
  onPage: suspend (Bitmap) -> Unit
): Boolean {
  val document = PDFDocument(data = pdf.toNSData())
  if (document.isLocked() || document.pageCount.toInt() == 0) return false
  val tooMany = document.pageCount.toInt() - MAX_PAGES
  if (tooMany > 0) onLeftOut(tooMany)
  for (i in 0 until min(document.pageCount.toInt(), MAX_PAGES)) {
    val page = document.pageAtIndex(i.toULong()) ?: continue
    val (width, height) = page.boundsForBox(kPDFDisplayBoxMediaBox).useContents { size.width to size.height }
    // A till roll of a hundred products is one page a metre long.
    val scale = min(PAGE_WIDTH_PX / width, sqrt(MAX_PAGE_PIXELS / (width * height)))
    val picture = page.thumbnailOfSize(CGSizeMake(width * scale, height * scale), kPDFDisplayBoxMediaBox)
    onPage(picture.toBitmap((maxOf(width, height) * scale).roundToInt()))
  }
  return true
}

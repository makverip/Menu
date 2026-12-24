package pl.spizarnia.app.scanner

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Receipts that come as files: photos, long pictures saved by a shop's app, and PDFs. */
object ReceiptFiles {

  /** Files taken at once. */
  const val MAX_FILES = 10

  private const val MAX_BYTES = 40 * 1024 * 1024
  private const val PHOTO_SIDE_PX = 2200

  /** Taller than this for its width, a picture is a receipt drawn by an app, not a photo. */
  private const val PRINTOUT_RATIO = 2.4

  /** A piece this high is read without being made smaller. */
  private const val PIECE_PX = 2400

  /** Two pixels side by side this different are the edge of a letter. */
  private const val INK_STEP = 40

  /**
   * Hands over the pictures to read in the file at [uri], one at a time: a long one in pieces cut
   * between its rows. `isPrintout` is true for pictures that are sharp and the right way up already.
   * False when the file cannot be opened; [onLeftOut] hears how many pages of a long PDF are not read.
   */
  suspend fun forEachPicture(
    context: Context,
    uri: Uri,
    onLeftOut: (Int) -> Unit,
    onPicture: suspend (Bitmap, isPrintout: Boolean) -> Unit
  ): Boolean {
    val bytes = withContext(Dispatchers.IO) {
      runCatching { context.contentResolver.openInputStream(uri)?.use { it.readAtMost(MAX_BYTES) } }.getOrNull()
    } ?: return false
    if (isPdf(bytes)) return forEachPdfPage(context, bytes, onLeftOut) { page -> forEachPiece(page) { onPicture(it, true) } }
    val picture = withContext(Dispatchers.IO) { BitmapLoader.decodeOriented(bytes, PHOTO_SIDE_PX, PRINTOUT_RATIO) } ?: return false
    if (picture.height < picture.width * PRINTOUT_RATIO) onPicture(picture, false) else forEachPiece(picture) { onPicture(it, true) }
    return true
  }

  internal fun isPdf(bytes: ByteArray): Boolean {
    val mark = byteArrayOf('%'.code.toByte(), 'P'.code.toByte(), 'D'.code.toByte(), 'F'.code.toByte())
    return (0..min(1024, bytes.size) - mark.size).any { at -> mark.indices.all { bytes[at + it] == mark[it] } }
  }

  private fun InputStream.readAtMost(limit: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
      val n = read(buffer)
      if (n < 0) return out.toByteArray()
      if (out.size() + n > limit) return null
      out.write(buffer, 0, n)
    }
  }

  private suspend fun forEachPiece(picture: Bitmap, onPiece: suspend (Bitmap) -> Unit) {
    val row = IntArray(picture.width)
    val pieces = withContext(Dispatchers.Default) {
      pieces(picture.height, PIECE_PX) { y ->
        picture.getPixels(row, 0, picture.width, 0, y, picture.width, 1)
        inkOf(row)
      }
    }
    for (piece in pieces) onPiece(Bitmap.createBitmap(picture, 0, piece.first, picture.width, piece.last - piece.first + 1))
  }

  private fun inkOf(row: IntArray): Int = (1 until row.size).count { x ->
    val a = row[x - 1]
    val b = row[x]
    max(max(abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)), abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF))), abs((a and 0xFF) - (b and 0xFF))) > INK_STEP
  }

  /**
   * The rows of a picture [height] px high in pieces of at most [most], each cut where [inkOf] a row is
   * least within its last third, in the middle of the widest such gap: a line of text is never halved.
   */
  internal fun pieces(height: Int, most: Int, inkOf: (Int) -> Int): List<IntRange> {
    val pieces = ArrayList<IntRange>()
    var from = 0
    while (height - from > most) {
      val last = from + most - 1
      val ink = (last - most / 3..last).map { it to inkOf(it) }
      val least = ink.minOf { it.second }
      var gap = IntRange.EMPTY
      var start = -1
      for ((y, amount) in ink) {
        if (amount > least) {
          start = -1
          continue
        }
        if (start < 0) start = y
        if (gap.isEmpty() || y - start > gap.last - gap.first) gap = start..y
      }
      val cut = (gap.first + gap.last) / 2
      pieces += from..cut
      from = cut + 1
    }
    if (from < height) pieces += from until height
    return pieces
  }
}

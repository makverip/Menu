package pl.spizarnia.app.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptFilesTest {

  /** Rows of text 30 px high with 12 px between them. */
  private fun ink(y: Int) = if (y % 42 < 30) 50 else 0

  @Test
  fun `a long receipt is cut between its rows`() {
    val pieces = ReceiptFiles.pieces(10_000, 2400, ::ink)
    assertEquals(0, pieces.first().first)
    assertEquals(9_999, pieces.last().last)
    pieces.zipWithNext { a, b -> assertEquals(a.last + 1, b.first) }
    assertTrue(pieces.all { it.last - it.first < 2400 })
    assertTrue(pieces.dropLast(1).all { ink(it.last) == 0 && ink(it.last + 1) == 0 })
  }

  @Test
  fun `a short one stays whole`() {
    assertEquals(listOf(0..2399), ReceiptFiles.pieces(2400, 2400, ::ink))
  }

  @Test
  fun `a picture without a gap is cut all the same`() {
    val pieces = ReceiptFiles.pieces(5000, 2400) { 7 }
    assertEquals(4_999, pieces.last().last)
    assertTrue(pieces.size in 3..4)
  }

  @Test
  fun `a PDF is told by its first bytes`() {
    assertTrue(ReceiptFiles.isPdf("%PDF-1.7\n".encodeToByteArray()))
    assertTrue(ReceiptFiles.isPdf("\r\n%PDF-1.4".encodeToByteArray()))
    assertFalse(ReceiptFiles.isPdf(byteArrayOf(-1, -40, -1, -32)))
    assertFalse(ReceiptFiles.isPdf(ByteArray(0)))
  }
}

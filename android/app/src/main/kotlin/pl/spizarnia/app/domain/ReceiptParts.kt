package pl.spizarnia.app.domain

import kotlin.math.max
import kotlin.math.min

/**
 * One receipt from several pictures, or several receipts at once.
 *
 * A long receipt is photographed in parts that overlap a little: the rows on two of them are bought
 * once. The parts may come in any order, and the same picture may be picked twice.
 */
object ReceiptParts {

  /** An edge row is often cut in half and unreadable, so the overlap may begin this many rows in. */
  private const val EDGE_ROWS = 2
  private const val MAX_GAP = 3
  private const val MIN_COMMON_ROWS = 2
  private const val MIN_DENSITY = 0.6
  private const val ROW_SIMILARITY = 0.8

  private val notKeyRx = Regex("[^a-z0-9]")
  private val amountRx = Regex("\\d+[.,]\\d{2}(?!\\d)")
  private val dateRx = Regex("\\b(?:20\\d{2}[-./]\\d{2}[-./]\\d{2}|\\d{2}[-./]\\d{2}[-./]20\\d{2})\\b")
  private val timeRx = Regex("(?<![\\d:.,])(?:[01]?\\d|2[0-3]):[0-5]\\d(?![\\d])")
  private val digitsRx = Regex("\\d+")

  private class Row(val text: String) {
    val key = notKeyRx.replace(PolishReceiptParser.foldPolishDiacritics(text), "")
    val amount = amountRx.findAll(text).lastOrNull()?.value?.replace(',', '.')
    val isWords = text.count { it.isLetter() } >= 3
  }

  /** The rows both texts have, from the first common one to the last. */
  private class Overlap(val count: Int, val fromA: Int, val toA: Int, val fromB: Int, val toB: Int) {
    val density get() = count.toDouble() / (max(toA - fromA, toB - fromB) + 1)
  }

  /**
   * The receipts in one file, from the texts of its pages or of the pieces a long picture was cut in.
   * They follow one another without overlapping: the same row on two of them was bought twice.
   */
  fun receiptsIn(pieces: List<String>): List<String> {
    val receipts = ArrayList<String>()
    for (piece in pieces) {
      val last = receipts.lastOrNull()
      if (last == null || PolishReceiptParser.hasTotal(last) && PolishReceiptParser.hasHeading(piece)) receipts += piece
      else receipts[receipts.lastIndex] = last + "\n" + piece
    }
    return receipts
  }

  /** The text of the picture [next] without the rows that the pictures [read] before already have. */
  fun withoutRepeats(read: List<String>, next: String): String = read.fold(next) { rest, before -> withoutRepeats(before, rest) }

  private fun withoutRepeats(before: String, next: String): String {
    val a = rows(before)
    val b = rows(next)
    if (a.size < MIN_COMMON_ROWS || b.size < MIN_COMMON_ROWS || areDifferentReceipts(before, next)) return next
    val common = overlap(a, b) ?: return next

    // Rows before and after the common ones: where the other picture has at least as many, these are its own, badly read.
    val from = if (common.fromA >= common.fromB) 0 else common.fromB
    val lastA = a.lastIndex - common.toA
    val lastB = b.lastIndex - common.toB
    val to = if (lastA >= lastB) b.lastIndex else common.toB
    val head = b.subList(0, from)
    var tail = b.subList(to + 1, b.size)
    // Under the total there is only the payment.
    if (tail.isNotEmpty() && PolishReceiptParser.hasTotal(before)) tail = emptyList()
    // A name at the bottom of one picture, its price at the top of the next one.
    val waiting = a.last().takeIf { tail.isNotEmpty() && it.isWords && it.amount == null }
    return (head + listOfNotNull(waiting) + tail).joinToString("\n") { it.text }
  }

  private fun rows(text: String) = text.lineSequence().filter { it.isNotBlank() }.map { Row(it.trim()) }.toList()

  /** Two visits to one shop have the same heading, and may have the same products. */
  private fun areDifferentReceipts(a: String, b: String): Boolean {
    fun differ(rx: Regex): Boolean {
      val x = rx.find(a)?.value ?: return false
      val y = rx.find(b)?.value ?: return false
      return digitsRx.findAll(x).map { it.value.toInt() }.toSet() != digitsRx.findAll(y).map { it.value.toInt() }.toSet()
    }
    if (differ(dateRx) || differ(timeRx)) return true
    val totalA = PolishReceiptParser.totalOf(a) ?: return false
    val totalB = PolishReceiptParser.totalOf(b) ?: return false
    return totalA != totalB
  }

  private fun overlap(a: List<Row>, b: List<Row>): Overlap? {
    val best = Array(a.size) { arrayOfNulls<Overlap>(b.size) }
    var found: Overlap? = null
    for (i in a.indices) for (j in b.indices) {
      if (!isSameRow(a[i], b[j])) continue
      var longest: Overlap? = null
      for (di in 1..min(MAX_GAP, i)) for (dj in 1..min(MAX_GAP, j)) {
        val prev = best[i - di][j - dj] ?: continue
        if (longest == null || prev.count > longest.count) longest = prev
      }
      val chain = Overlap((longest?.count ?: 0) + 1, longest?.fromA ?: i, i, longest?.fromB ?: j, j)
      best[i][j] = chain
      if (isAtEdges(chain, a, b) && chain.count > (found?.count ?: 0)) found = chain
    }
    return found?.takeIf { it.count >= MIN_COMMON_ROWS && it.density >= MIN_DENSITY }
  }

  /** The common rows have to begin at the top of one picture and end at the bottom of one. */
  private fun isAtEdges(o: Overlap, a: List<Row>, b: List<Row>) =
    min(o.fromA, o.fromB) <= EDGE_ROWS && min(a.lastIndex - o.toA, b.lastIndex - o.toB) <= EDGE_ROWS

  private fun isSameRow(a: Row, b: Row): Boolean {
    if (a.key.length < 3 || b.key.length < 3 || a.amount != b.amount && a.amount != null && b.amount != null) return false
    if (a.key == b.key) return true
    // A price misread is another price; a letter misread is the same product.
    if (!a.isWords || !b.isWords) return false
    if (min(a.key.length, b.key.length) < ROW_SIMILARITY * max(a.key.length, b.key.length)) return false
    return PolishReceiptParser.normalizedLevenshteinSimilarity(a.key, b.key) >= ROW_SIMILARITY
  }

  /** What was read from each picture, as one list to go through. */
  fun combine(parts: List<ParsedPolishReceipt>): ParsedPolishReceipt {
    val totals = parts.mapNotNull { it.totalPln }
    return ParsedPolishReceipt(
      detectedStoreId = parts.mapNotNull { it.detectedStoreId }.distinct().singleOrNull(),
      items = PolishReceiptParser.mergeDuplicateReceiptLines(parts.flatMap { it.items }),
      totalPln = if (totals.isEmpty()) null else KitchenEngine.roundQty(totals.sum()),
      skippedItems = parts.flatMap { it.skippedItems }
    )
  }
}

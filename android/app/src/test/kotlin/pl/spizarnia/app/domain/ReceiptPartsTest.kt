package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog

/** One receipt from several pictures, and several receipts at once. */
class ReceiptPartsTest {

  private val top = """
    JERONIMO MARTINS POLSKA S.A.
    NIP 779-10-11-327
    2026-12-23 14:05
    PARAGON FISKALNY
    Mleko UHT 3,2% 1L 2 x3,49 6,98C
    Masło Ekstra 200g 1 x7,99 7,99C
    Chleb Żytni 500g 1 x4,99 4,99C
    Pomidory Luz 0,645 x8,99 5,80C
  """.trimIndent()

  private val bottom = """
    Chleb Zytni 500g 1 x4,99 4,99C
    Pomidory Luz 0,645 x8,99 5,80C
    Cebula Luz 1,020 x3,49 3,56C
    Ryż Biały 1kg 1 x5,99 5,99C
    SUMA PLN 35,31
    Karta płatnicza 35,31
  """.trimIndent()

  /** Each picture as the app takes it: without the rows the ones before it have. */
  private fun read(vararg pictures: String): ParsedPolishReceipt {
    val texts = ArrayList<String>()
    return ReceiptParts.combine(pictures.map { picture ->
      val fresh = ReceiptParts.withoutRepeats(texts, picture)
      texts += picture
      PolishReceiptParser.parseReceipt(fresh, SeedCatalog.ingredients)
    })
  }

  private fun ParsedPolishReceipt.amounts() = items.associate { it.namePl to it.lineTotalPln }

  /** In grams, millilitres and pieces: a loaf is kept as one. */
  private val whole = mapOf("milk" to 2000.0, "butter" to 200.0, "rye_bread" to 1.0, "tomatoes" to 645.0, "onion" to 1020.0, "rice" to 1000.0)

  private fun ParsedPolishReceipt.stock() = items.associate { it.ingredientId to KitchenEngine.toBaseUnit(it.quantity, it.unit) }

  @Test
  fun `rows on two photos of one receipt are taken once`() {
    val receipt = read(top, bottom)
    assertEquals(whole, receipt.stock())
    assertEquals(35.31, receipt.totalPln!!, 0.001)
    assertEquals("biedronka", receipt.detectedStoreId)
    assertEquals(35.31, receipt.amounts().values.sumOf { it ?: 0.0 }, 0.02)
  }

  @Test
  fun `the parts may come in any order`() {
    assertEquals(whole, read(bottom, top).stock())
  }

  @Test
  fun `the same receipt picked twice is one receipt`() {
    val receipt = read(top, top, bottom, bottom)
    assertEquals(whole, receipt.stock())
    assertEquals(35.31, receipt.totalPln!!, 0.001)
  }

  @Test
  fun `parts without a common row are put one after the other`() {
    val rest = bottom.lines().drop(2).joinToString("\n")
    assertEquals(whole, read(top, rest).stock())
  }

  @Test
  fun `a half-cut row at the edge does not hide the overlap`() {
    val receipt = read("$top\nCeb la L", "asło Ekstr\n$bottom")
    assertEquals(whole, receipt.stock())
  }

  @Test
  fun `a price at the top of the next photo belongs to the name above it`() {
    val first = "PARAGON FISKALNY\nMleko UHT 3,2% 1L\n2 x 3,49 6,98C\nMasło Ekstra 200g"
    val second = "Mleko UHT 3,2% 1L\n2 x 3,49 6,98C\nMasło Ekstra 200g\n1 x 7,99 7,99C\nSUMA PLN 14,97"
    assertEquals(mapOf("milk" to 2000.0, "butter" to 200.0), read(first, second).stock())
    // Taken edge to edge, the name stays on the first photo alone.
    val overlapping = "2 x 3,49 6,98C\nMasło Ekstra 200g\n1 x 7,99 7,99C\nSUMA PLN 14,97"
    assertEquals(mapOf("milk" to 2000.0, "butter" to 200.0), read(first, overlapping).stock())
  }

  @Test
  fun `two receipts of one shop both count`() {
    val monday = "$top\n${bottom.lines().drop(2).joinToString("\n")}"
    val tuesday = monday.replace("2026-12-23 14:05", "2026-12-24 09:12")
    val receipt = read(monday, tuesday)
    assertEquals(whole.mapValues { it.value * 2 }, receipt.stock())
    assertEquals(70.62, receipt.totalPln!!, 0.001)
  }

  @Test
  fun `the same rows in two pieces of one file were bought twice`() {
    val rows = top.lines().drop(4)
    val pieces = listOf((top.lines() + rows).joinToString("\n"), (rows + "SUMA PLN 77,28").joinToString("\n"), "Karta płatnicza 77,28")
    val receipt = ReceiptParts.receiptsIn(pieces).single().let { read(it) }
    assertEquals(mapOf("milk" to 6000.0, "butter" to 600.0, "rye_bread" to 3.0, "tomatoes" to 1935.0), receipt.stock())
    assertEquals(77.28, receipt.totalPln!!, 0.001)
    val twice = ReceiptParts.combine(listOf(receipt, read(bottom)))
    assertEquals("4× Chleb Żytni 500g 1 x4,99 4,99C", twice.items.single { it.ingredientId == "rye_bread" }.rawLine)
  }

  @Test
  fun `a name and its price on two pages are one row`() {
    val pages = listOf("PARAGON FISKALNY\nMasło Ekstra 200g", "1 x 7,99 7,99C\nSUMA PLN 7,99")
    assertEquals(mapOf("butter" to 200.0), ReceiptParts.receiptsIn(pages).single().let { read(it) }.stock())
  }

  @Test
  fun `two receipts in one PDF`() {
    val monday = "$top\n${bottom.lines().drop(2).joinToString("\n")}"
    val pages = ReceiptParts.receiptsIn(listOf(monday, monday.replace("2026-12-23 14:05", "2026-12-24 09:12")))
    assertEquals(2, pages.size)
    assertEquals(whole.mapValues { it.value * 2 }, read(*pages.toTypedArray()).stock())
  }

  @Test
  fun `receipts of two shops have no one logo`() {
    val lidl = "LIDL SP. Z O.O.\n2026-12-23 15:40\nPARAGON FISKALNY\nMleko UHT 3,2% 1L 1 x3,29 3,29C\nSUMA PLN 3,29"
    val receipt = read(top, lidl)
    assertNull(receipt.detectedStoreId)
    assertEquals(3000.0, receipt.stock()["milk"]!!, 0.001)
  }
}

package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.PantryItem

class PantryCheckupTest {

  private val catalog = SeedCatalog.ingredients.associateBy { it.id }
  private val day = PantryCheckup.DAY_MS
  private val now = 1_000 * day

  private fun item(id: String, daysAgo: Int, remindAfter: Long = 0L, snoozes: Int = 0, qty: Double? = null): PantryItem {
    val c = catalog.getValue(id)
    return PantryItem(
      id = "p-$id",
      ingredientId = id,
      namePl = c.namePl,
      nameUk = c.nameUk,
      quantity = qty ?: c.typicalPackQty,
      unitCode = c.defaultUnit.id,
      aisleId = c.aisle.id,
      updatedAt = now,
      stockedAt = now - daysAgo * day,
      remindAfter = remindAfter,
      snoozeCount = snoozes
    )
  }

  private fun due(vararg items: PantryItem, household: Int = 2) =
    PantryCheckup.due(items.toList(), now, household, catalog)

  @Test
  fun `nothing is asked before the first-question day`() {
    assertTrue(due(item("milk", 4)).isEmpty())
    assertEquals(1, due(item("milk", 5)).size)
  }

  @Test
  fun `a product that lasts long is not asked about early`() {
    assertTrue(due(item("rice", 30)).isEmpty())
    assertEquals(1, due(item("rice", 38)).size)
  }

  @Test
  fun `a perishable past its shelf life becomes a freshness question`() {
    assertEquals(CheckupKind.FINISHED, due(item("milk", 5)).single().kind)
    assertEquals(CheckupKind.FRESHNESS, due(item("milk", 7)).single().kind)
    assertEquals(CheckupKind.FINISHED, due(item("rice", 400)).single().kind)
  }

  @Test
  fun `an answer of still-have keeps the product quiet until its reminder time`() {
    val quiet = item("milk", 6, remindAfter = now + day)
    assertTrue(due(quiet).isEmpty())
    val back = item("milk", 6, remindAfter = now - 1)
    assertEquals(1, due(back).size)
  }

  @Test
  fun `freshness doubts come first, then the most overdue`() {
    val result = due(
      item("rice", 80),
      item("eggs", 10),
      item("milk", 8),
      item("butter", 24)
    )
    assertEquals(listOf("p-milk", "p-butter", "p-eggs", "p-rice").first(), result.first().item.id)
    assertEquals(CheckupKind.FRESHNESS, result.first().kind)
    assertEquals(4, result.size)
  }

  @Test
  fun `days lying counts from the stock time, not from the last edit`() {
    val edited = item("milk", 6).copy(updatedAt = now)
    assertEquals(6, due(edited).single().daysLying)
  }

  @Test
  fun `a still-have answer pushes the next question out by half the usual use time`() {
    val checkup = due(item("rice", 38)).single()
    val next = PantryCheckup.nextRemindAfter(checkup, now, 2, catalog)
    // rice: U = 25 days → half = 12.5 → 13 days
    assertEquals(now + 13 * day, next)
    val snoozed = PantryCheckup.snoozed(checkup, now, 2, catalog)
    assertEquals(1, snoozed.snoozeCount)
    assertEquals(next, snoozed.remindAfter)
  }

  @Test
  fun `after three answers in a row the product is asked about monthly`() {
    val checkup = due(item("rice", 100, snoozes = 2)).single()
    assertEquals(now + 30 * day, PantryCheckup.nextRemindAfter(checkup, now, 2, catalog))
  }

  @Test
  fun `a freshness doubt is repeated after a third of the shelf life`() {
    val checkup = due(item("milk", 8)).single()
    // shelf 7 days → 7/3 = 2.33 → 2 days
    assertEquals(now + 2 * day, PantryCheckup.nextRemindAfter(checkup, now, 2, catalog))
  }

  @Test
  fun `batch size constant matches the plan`() {
    assertEquals(5, PantryCheckup.MAX_QUESTIONS)
  }

  private fun answer(vararg items: PantryItem, id: String, a: CheckupAnswer): List<PantryItem> {
    val pantry = items.toList()
    val checkup = PantryCheckup.due(pantry, now, 2, catalog).first { it.item.id == id }
    return PantryCheckup.applyAnswer(pantry, checkup, a, now, 2, catalog)
  }

  @Test
  fun `finished and thrown away take the product out, others stay`() {
    val milk = item("milk", 8)
    val rice = item("rice", 5)
    assertEquals(listOf("p-rice"), answer(milk, rice, id = "p-milk", a = CheckupAnswer.FINISHED).map { it.id })
    assertEquals(listOf("p-rice"), answer(milk, rice, id = "p-milk", a = CheckupAnswer.WASTED).map { it.id })
  }

  @Test
  fun `still have snoozes and counts the answer`() {
    val result = answer(item("rice", 40), id = "p-rice", a = CheckupAnswer.STILL_HAVE).single()
    assertEquals(1, result.snoozeCount)
    assertTrue(result.remindAfter > now)
    assertEquals(now - 40 * day, result.stockedAt)
    assertEquals(400.0, result.quantity, 1e-9)
  }

  @Test
  fun `a little left keeps a quarter and asks again in three days`() {
    val result = answer(item("rice", 40), id = "p-rice", a = CheckupAnswer.LITTLE_LEFT).single()
    assertEquals(100.0, result.quantity, 1e-9)
    assertEquals(now + 3 * day, result.remindAfter)
    assertEquals(1, result.snoozeCount)
  }

  @Test
  fun `a little left of countable things keeps at least one`() {
    val result = answer(item("eggs", 12), id = "p-eggs", a = CheckupAnswer.LITTLE_LEFT).single()
    assertEquals(3.0, result.quantity, 1e-9)
    val one = answer(item("eggs", 12, qty = 2.0), id = "p-eggs", a = CheckupAnswer.LITTLE_LEFT).single()
    assertEquals(1.0, one.quantity, 1e-9)
  }

  @Test
  fun `a product answered about is no longer due right away`() {
    val after = answer(item("rice", 40), id = "p-rice", a = CheckupAnswer.STILL_HAVE)
    assertTrue(PantryCheckup.due(after, now, 2, catalog).isEmpty())
    val little = answer(item("rice", 40), id = "p-rice", a = CheckupAnswer.LITTLE_LEFT)
    assertTrue(PantryCheckup.due(little, now, 2, catalog).isEmpty())
    assertEquals(1, PantryCheckup.due(little, now + 4 * day, 2, catalog).size)
  }
}

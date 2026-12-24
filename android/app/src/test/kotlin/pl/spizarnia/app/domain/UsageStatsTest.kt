package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.FamilyMerge
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.UsageObservation

class UsageStatsTest {

  private val catalog = SeedCatalog.ingredients.associateBy { it.id }
  private val day = PantryCheckup.DAY_MS
  private val now = 1_000 * day
  private val ingredient = catalog.values.first { ShelfLife.profileFor(it.id, it.namePl, it.nameUk, it.aisle).refBaseQty == null }

  private fun obs(id: String, days: Double, at: Long = now) = UsageObservation(id, ingredient.id, days, at)

  private fun checkup(daysLying: Int, ingredientId: String? = ingredient.id) = CheckupItem(
    item = PantryItem(
      id = "p1",
      ingredientId = ingredientId,
      namePl = ingredient.namePl,
      nameUk = ingredient.nameUk,
      quantity = ingredient.typicalPackQty,
      unitCode = ingredient.defaultUnit.id,
      aisleId = ingredient.aisle.id,
      updatedAt = now,
      stockedAt = now - daysLying * day
    ),
    kind = CheckupKind.FINISHED,
    daysLying = daysLying,
    askAfterDays = 5,
    push = true
  )

  @Test fun `no history keeps the table`() {
    assertEquals(10.0, UsageStats.learnedUseDays(10.0, emptyList()), 1e-9)
  }

  @Test fun `one answer only nudges the table`() {
    val learned = UsageStats.learnedUseDays(10.0, listOf(obs("a", 20.0)))
    assertEquals(12.5, learned, 1e-9) // (1*20 + 3*10) / 4
  }

  @Test fun `many answers move towards the family`() {
    val log = (1..5).map { obs("o$it", 16.0) }
    assertTrue(UsageStats.learnedUseDays(10.0, log) > 13.0)
  }

  @Test fun `learned value never leaves half to double of the table`() {
    val slow = (1..5).map { obs("s$it", 500.0) }
    val fast = (1..5).map { obs("f$it", 0.1) }
    assertEquals(20.0, UsageStats.learnedUseDays(10.0, slow), 1e-9)
    assertEquals(5.0, UsageStats.learnedUseDays(10.0, fast), 1e-9)
  }

  @Test fun `the median ignores one odd answer`() {
    val log = listOf(obs("a", 10.0), obs("b", 10.0), obs("c", 400.0))
    assertTrue(UsageStats.learnedUseDays(10.0, log) < 12.0)
  }

  @Test fun `a yes to the first question never makes the known time longer`() {
    val table = ShelfLife.profileFor(ingredient.id, ingredient.namePl, ingredient.nameUk, ingredient.aisle).useDays
    var log = emptyList<UsageObservation>()
    repeat(10) { n ->
      val days = kotlin.math.ceil(1.5 * UsageStats.learnedUseDays(table, log)).toInt()
      log = UsageStats.trimmed(log + UsageStats.observationFor(checkup(days), now + n, 2, catalog, log)!!)
    }
    assertEquals(table, UsageStats.learnedUseDays(table, log), 1e-6)
  }

  @Test fun `four packs in twelve days are three days a pack`() {
    val c = checkup(daysLying = 12).let { it.copy(item = it.item.copy(quantity = it.item.quantity * 4, snoozeCount = 1)) }
    assertEquals(3.0, UsageStats.observationFor(c, now, 2, catalog)!!.useDays, 1e-9)
  }

  @Test fun `finished answer after still have gives an observation for two people`() {
    val asked = checkup(daysLying = 8).let { it.copy(item = it.item.copy(snoozeCount = 1)) }
    val o = UsageStats.observationFor(asked, now, householdSize = 4, catalog)
    assertNotNull(o)
    assertEquals(ingredient.id, o!!.ingredientId)
    // 8 days for four people is 16 days for the baseline household of two.
    assertEquals(16.0, o.useDays, 1e-9)
  }

  @Test fun `hand typed products and same day answers teach nothing`() {
    assertNull(UsageStats.observationFor(checkup(daysLying = 8, ingredientId = null), now, 2, catalog))
    assertNull(UsageStats.observationFor(checkup(daysLying = 0), now, 2, catalog))
  }

  @Test fun `only the newest answers of a product are kept`() {
    val log = (1..8).map { obs("o$it", it.toDouble(), at = it * day) }
    val kept = UsageStats.trimmed(log)
    assertEquals(UsageStats.MAX_PER_PRODUCT, kept.size)
    assertEquals(listOf("o4", "o5", "o6", "o7", "o8"), kept.map { it.id })
  }

  @Test fun `usage from two phones is combined and a cleared log stays cleared`() {
    val base = listOf(obs("a", 5.0, 1 * day))
    val merged = FamilyMerge.mergeUsage(base, base + obs("b", 6.0, 2 * day), base + obs("c", 7.0, 3 * day))
    assertEquals(setOf("a", "b", "c"), merged.map { it.id }.toSet())

    val cleared = FamilyMerge.mergeUsage(base, emptyList(), base)
    assertTrue(cleared.isEmpty())
  }
}

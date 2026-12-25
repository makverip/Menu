package pl.spizarnia.app.domain

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.PantryItem

class PushPolicyTest {

  private val day = PantryCheckup.DAY_MS
  private val now = 1_000 * day

  private fun due(id: String, push: Boolean = true) = CheckupItem(
    item = PantryItem(id = id, ingredientId = null, namePl = id, nameUk = id, quantity = 1.0, unitCode = "pcs", aisleId = "other", updatedAt = now),
    kind = CheckupKind.FINISHED,
    daysLying = 10,
    askAfterDays = 6,
    push = push
  )

  @Test fun `nothing due means no push`() {
    assertNull(PushPolicy.pick(emptyList(), now, 0L, 0))
  }

  @Test fun `products that must not push are left to the in-app card`() {
    assertNull(PushPolicy.pick(listOf(due("spice", push = false)), now, 0L, 0))
    val picked = PushPolicy.pick(listOf(due("spice", push = false), due("milk")), now, 0L, 0)
    assertEquals(listOf("milk"), picked!!.map { it.item.id })
  }

  @Test fun `one push a day at most`() {
    val list = listOf(due("milk"))
    assertNull(PushPolicy.pick(list, now, lastPushAt = now - 5 * 60 * 60 * 1000, ignoredInRow = 0))
    assertNotNull(PushPolicy.pick(list, now, lastPushAt = now - day, ignoredInRow = 0))
  }

  @Test fun `ignored pushes slow down to once a week`() {
    val list = listOf(due("milk"))
    assertNull(PushPolicy.pick(list, now, lastPushAt = now - 2 * day, ignoredInRow = PushPolicy.IGNORED_LIMIT))
    assertNotNull(PushPolicy.pick(list, now, lastPushAt = now - 8 * day, ignoredInRow = PushPolicy.IGNORED_LIMIT))
    assertNotNull(PushPolicy.pick(list, now, lastPushAt = now - 2 * day, ignoredInRow = PushPolicy.IGNORED_LIMIT - 1))
  }

  @Test fun `delay lands on the chosen hour`() {
    val zone = TimeZone.getTimeZone("Europe/Warsaw")
    val morning = Calendar.getInstance(zone).apply { clear(); set(2026, Calendar.MARCH, 10, 9, 30) }.timeInMillis
    assertEquals(8.5 * 60 * 60 * 1000, PushPolicy.delayUntilHour(morning, 18, zone).toDouble(), 1.0)
    // Past the hour: tomorrow's.
    val evening = Calendar.getInstance(zone).apply { clear(); set(2026, Calendar.MARCH, 10, 19, 0) }.timeInMillis
    assertEquals(23.0 * 60 * 60 * 1000, PushPolicy.delayUntilHour(evening, 18, zone).toDouble(), 1.0)
    assertTrue(PushPolicy.delayUntilHour(evening, 18, zone) > 0)
  }

  @Test fun `a check held back until the night does not ask`() {
    val zone = TimeZone.getTimeZone("Europe/Warsaw")
    fun at(hour: Int) = Calendar.getInstance(zone).apply { clear(); set(2026, Calendar.MARCH, 10, hour, 30) }.timeInMillis
    assertTrue(PushPolicy.isAround(at(18), 18, zone))
    assertTrue(PushPolicy.isAround(at(20), 18, zone))
    assertEquals(false, PushPolicy.isAround(at(23), 18, zone))
    assertEquals(false, PushPolicy.isAround(at(3), 18, zone))
    assertTrue(PushPolicy.isAround(at(0), 23, zone))
  }
}

package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.AppLanguage

class CookingTimersTest {

  private val t0 = 1_000_000L
  private fun session() = CookingTimers.newSession("rec_borscht", 4, t0)

  @Test
  fun `remaining time comes from the clock, so a restore keeps it`() {
    var s = CookingTimers.start(session(), "s2", "s2", 2, minSec = 300, labelPl = "Wywar", now = t0)
    assertEquals(300_000L, CookingTimers.remainingMs(s.timers.single(), t0))
    assertEquals(180_000L, CookingTimers.remainingMs(s.timers.single(), t0 + 120_000))

    // Process death: the row is written and read back; nothing else is kept.
    val restored = CookingTimers.decode(CookingTimers.encode(s.timers))
    s = s.copy(timers = restored)
    assertEquals(60_000L, CookingTimers.remainingMs(s.timers.single(), t0 + 240_000))
    assertFalse(CookingTimers.isFinished(s.timers.single(), t0 + 240_000))
    assertTrue(CookingTimers.isFinished(s.timers.single(), t0 + 300_000))
  }

  @Test
  fun `two timers run at once and ring in order`() {
    var s = CookingTimers.start(session(), "a", "s2", 2, minSec = 600, now = t0)
    s = CookingTimers.start(s, "b", "s4", 4, minSec = 120, now = t0 + 1_000)
    assertEquals(2, CookingTimers.running(s, t0 + 2_000).size)
    assertEquals(listOf("b"), CookingTimers.finished(s, t0 + 200_000).map { it.id })
    // Both finished: the earlier one is shown first, the other waits (alerts never overwrite).
    assertEquals(listOf("b", "a"), CookingTimers.finished(s, t0 + 700_000).map { it.id })
    s = CookingTimers.dismiss(s, "b", t0 + 700_000)
    assertEquals(listOf("a"), CookingTimers.finished(s, t0 + 700_000).map { it.id })
  }

  @Test
  fun `pause, resume and add time`() {
    var s = CookingTimers.start(session(), "a", "s1", 1, minSec = 300, now = t0)
    s = CookingTimers.pause(s, "a", t0 + 100_000)
    assertTrue(s.timers.single().isPaused)
    // Time passes while paused.
    assertEquals(200_000L, CookingTimers.remainingMs(s.timers.single(), t0 + 900_000))
    assertTrue(CookingTimers.finished(s, t0 + 900_000).isEmpty())
    s = CookingTimers.resume(s, "a", t0 + 900_000)
    assertEquals(200_000L, CookingTimers.remainingMs(s.timers.single(), t0 + 900_000))
    s = CookingTimers.addTime(s, "a", 60_000, t0 + 900_000)
    assertEquals(260_000L, CookingTimers.remainingMs(s.timers.single(), t0 + 900_000))
  }

  @Test
  fun `plus one minute on a finished timer restarts it from now`() {
    var s = CookingTimers.start(session(), "a", "s1", 1, minSec = 60, now = t0)
    val late = t0 + 90_000
    assertTrue(CookingTimers.isFinished(s.timers.single(), late))
    s = CookingTimers.addTime(s, "a", 60_000, late)
    assertEquals(60_000L, CookingTimers.remainingMs(s.timers.single(), late))
    assertFalse(CookingTimers.isFinished(s.timers.single(), late))
  }

  @Test
  fun `a range rings at the minimum and reminds at the maximum`() {
    var s = CookingTimers.start(session(), "a", "s1", 1, minSec = 480, maxSec = 600, now = t0)
    val atMin = t0 + 480_000
    assertTrue(CookingTimers.isFinished(s.timers.single(), atMin))
    s = CookingTimers.dismiss(s, "a", atMin)
    val reminder = s.timers.single()
    assertTrue(reminder.isReminder)
    assertEquals(120_000L, CookingTimers.remainingMs(reminder, atMin))
    s = CookingTimers.dismiss(s, "a", t0 + 600_000)
    assertTrue(s.timers.isEmpty())
  }

  @Test
  fun `servings and step changes keep the timers`() {
    var s = CookingTimers.start(session(), "a", "s1", 1, minSec = 300, now = t0)
    s = CookingTimers.withServings(s, 8, t0 + 10)
    s = CookingTimers.withStep(s, 3, t0 + 20)
    assertEquals(8, s.servings)
    assertEquals(3, s.stepIndex)
    assertEquals(t0 + 300_000, s.timers.single().endsAtEpochMs)
  }

  @Test
  fun `clock and spec formatting`() {
    assertEquals("5:00", CookingTimers.formatClock(300_000))
    assertEquals("12:30", CookingTimers.formatClock(750_000))
    assertEquals("1:05:00", CookingTimers.formatClock(3_900_000))
    assertEquals("0:01", CookingTimers.formatClock(400))
    assertEquals("-0:05", CookingTimers.formatClock(-5_000))
    assertEquals("8–10 min", CookingTimers.formatSpec(480, 600, AppLanguage.PL))
    assertEquals("8–10 хв", CookingTimers.formatSpec(480, 600, AppLanguage.UK))
    assertEquals("20:00", CookingTimers.formatSpec(1200, 1200, AppLanguage.PL))
  }

  @Test
  fun `bad json decodes to no timers`() {
    assertTrue(CookingTimers.decode("not json").isEmpty())
    assertTrue(CookingTimers.decode("").isEmpty())
  }

  @Test
  fun `a moved clock leaves what was left on the timers`() {
    val s = CookingTimers.start(CookingTimers.newSession("r", 2, t0), "a", "s2", 1, minSec = 300, maxSec = 600, now = t0)
    val moved = CookingTimers.movedBy(s, 3_600_000)
    assertEquals(300_000, CookingTimers.remainingMs(moved.timers.single(), t0 + 3_600_000))
    assertEquals(t0 + 3_600_000 + 600_000, moved.timers.single().reminderAtEpochMs)
  }
}

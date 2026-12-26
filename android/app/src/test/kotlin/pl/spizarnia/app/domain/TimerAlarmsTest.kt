package pl.spizarnia.app.domain

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.PrepAhead

class TimerAlarmsTest {

  private val t0 = 10_000_000L
  private val ring = TimerAlarms.RING_DURATION_MS
  private fun session() = CookingTimers.newSession("rec_pancakes", 2, t0)

  @Test
  fun `no timers, nothing to wake up for`() {
    assertNull(TimerAlarms.nextWakeUp(null, t0))
    assertNull(TimerAlarms.nextWakeUp(session(), t0))
    assertFalse(TimerAlarms.needsService(session(), t0))
  }

  @Test
  fun `the earliest end of a running timer is the next wake-up`() {
    var s = CookingTimers.start(session(), "a", "s2", 1, minSec = 600, now = t0)
    s = CookingTimers.start(s, "b", "s4", 3, minSec = 120, now = t0)
    assertEquals(t0 + 120_000, TimerAlarms.nextWakeUp(s, t0))
    assertTrue(TimerAlarms.needsService(s, t0))
  }

  @Test
  fun `a paused timer never wakes the phone`() {
    var s = CookingTimers.start(session(), "a", "s2", 1, minSec = 300, now = t0)
    s = CookingTimers.pause(s, "a", t0 + 60_000)
    assertNull(TimerAlarms.nextWakeUp(s, t0 + 60_000))
    assertFalse(TimerAlarms.needsService(s, t0 + 60_000))
  }

  @Test
  fun `a finished timer rings for five minutes, then goes quiet but stays finished`() {
    val s = CookingTimers.start(session(), "a", "s2", 1, minSec = 60, now = t0)
    val end = t0 + 60_000
    assertTrue(TimerAlarms.ringing(s, end - 1).isEmpty())
    assertEquals(listOf("a"), TimerAlarms.ringing(s, end).map { it.id })
    assertEquals(end, TimerAlarms.ringStartedAt(s.timers.single(), end + 1_000))
    // While it rings the next wake-up is the end of the ring (to withdraw the notification).
    assertEquals(end + ring, TimerAlarms.nextWakeUp(s, end + 1_000))
    assertTrue(TimerAlarms.needsService(s, end + 1_000))

    assertTrue(TimerAlarms.ringing(s, end + ring).isEmpty())
    assertEquals(listOf("a"), CookingTimers.finished(s, end + ring).map { it.id })
    assertNull(TimerAlarms.nextWakeUp(s, end + ring))
    assertFalse(TimerAlarms.needsService(s, end + ring))
  }

  @Test
  fun `a range rings at its minimum and again at its maximum`() {
    val s = CookingTimers.start(session(), "a", "s2", 1, minSec = 480, maxSec = 600, now = t0)
    val min = t0 + 480_000
    val max = t0 + 600_000
    val t = s.timers.single()
    assertEquals(min, TimerAlarms.nextWakeUp(s, t0))
    // Rang at the minimum, nobody reacted: the reminder at the maximum is the next wake-up.
    assertEquals(max, TimerAlarms.nextWakeUp(s, min + 1_000))
    assertFalse(TimerAlarms.isReminderRing(t, min + 1_000))
    assertTrue(TimerAlarms.isRinging(t, max))
    assertEquals(max, TimerAlarms.ringStartedAt(t, max + 1))
    assertTrue(TimerAlarms.isReminderRing(t, max + 1))

    // "Stop" at the minimum: the timer now counts to the maximum as a reminder.
    val stopped = CookingTimers.dismiss(s, "a", min + 1_000)
    assertTrue(TimerAlarms.ringing(stopped, min + 1_000).isEmpty())
    assertEquals(max, TimerAlarms.nextWakeUp(stopped, min + 1_000))
    assertTrue(TimerAlarms.isReminderRing(stopped.timers.single(), max))
  }

  @Test
  fun `several ringing timers come out in the order they started ringing`() {
    var s = CookingTimers.start(session(), "late", "s2", 1, minSec = 120, now = t0)
    s = CookingTimers.start(s, "early", "s3", 2, minSec = 60, now = t0)
    assertEquals(listOf("early", "late"), TimerAlarms.ringing(s, t0 + 130_000).map { it.id })
  }

  @Test
  fun `ongoing focus is the ringing timer first, else the nearest running one, plus the others`() {
    var s = CookingTimers.start(session(), "a", "s2", 1, minSec = 600, now = t0)
    s = CookingTimers.start(s, "b", "s3", 2, minSec = 120, now = t0)
    s = CookingTimers.start(s, "c", "s4", 3, minSec = 900, now = t0)
    s = CookingTimers.pause(s, "c", t0)
    val running = TimerAlarms.ongoingFocus(s, t0 + 1_000)!!
    assertEquals("b", running.timer.id)
    assertFalse(running.ringing)
    assertEquals(2, running.others)

    val ringingNow = TimerAlarms.ongoingFocus(s, t0 + 121_000)!!
    assertEquals("b", ringingNow.timer.id)
    assertTrue(ringingNow.ringing)
    assertNull(TimerAlarms.ongoingFocus(session(), t0))
  }

  @Test
  fun `prepare-ahead reminder comes after the longest lead time`() {
    val items = listOf(PrepAhead("Namocz fasolę", "Замочіть квасолю", 480), PrepAhead("Zamarynuj", "Замаринуйте", 120))
    assertEquals(480, PrepAheadPlan.leadMinutes(items))
    val at = PrepAheadPlan.reminder(items, t0, LocalTime.of(9, 30))!!
    assertEquals(t0 + 480 * 60_000L, at.at)
    assertEquals("17:30", at.clock)
    assertEquals(0, at.inDays)
    assertNull(PrepAheadPlan.reminder(emptyList(), t0, LocalTime.of(9, 30)))
  }

  @Test
  fun `a reminder that would come at night waits for the morning`() {
    val beans = listOf(PrepAhead("Namocz fasolę", "Замочіть квасолю", 600))
    // 17:00 + 10 h = 3:00: at 8:00 instead, five hours later.
    val night = PrepAheadPlan.reminder(beans, t0, LocalTime.of(17, 0))!!
    assertEquals(t0 + 15 * 3_600_000L, night.at)
    assertEquals("8:00", night.clock)
    assertEquals(1, night.inDays)
    // 13:00 + 10 h = 23:00, too late as well.
    assertEquals(t0 + 19 * 3_600_000L, PrepAheadPlan.reminder(beans, t0, LocalTime.of(13, 0))!!.at)
  }

  @Test
  fun `waiting reminders survive the settings`() {
    val waiting = mapOf("rec_pl_fasolka" to 5L, "custom 1" to 7L)
    assertEquals(waiting, PrepReminders.decode(PrepReminders.encode(waiting)))
    assertTrue(PrepReminders.decode("").isEmpty())
  }

  @Test
  fun `a ring that came too late is told once`() {
    val s = CookingTimers.start(session(), "a", "s2", 1, minSec = 60, now = t0)
    val late = t0 + 60_000 + ring + 60_000
    val missed = TimerAlarms.missed(s, late, told = emptySet())
    assertEquals(listOf("a"), missed.values.map { it.id })
    assertTrue(TimerAlarms.missed(s, late, told = missed.keys).isEmpty())
    // While it rings there is nothing to catch up on, and the next day it is of no use.
    assertTrue(TimerAlarms.missed(s, t0 + 61_000, told = emptySet()).isEmpty())
    assertTrue(TimerAlarms.missed(s, t0 + 24 * 3_600_000L, told = emptySet()).isEmpty())
  }

  @Test
  fun `a range prolonged past its maximum rings at its new end`() {
    var s = CookingTimers.start(session(), "a", "s2", 1, minSec = 480, maxSec = 600, now = t0)
    repeat(10) { s = CookingTimers.addTime(s, "a", 60_000, t0) } // 18 minutes
    assertTrue(TimerAlarms.ringing(s, t0 + 601_000).isEmpty())
    assertEquals(listOf("a"), TimerAlarms.ringing(s, t0 + 18 * 60_000L + 1_000).map { it.id })
    // Paused, prolonged and resumed: the same.
    var p = CookingTimers.start(session(), "a", "s2", 1, minSec = 480, maxSec = 600, now = t0)
    p = CookingTimers.pause(p, "a", t0)
    repeat(10) { p = CookingTimers.addTime(p, "a", 60_000, t0) }
    p = CookingTimers.resume(p, "a", t0)
    assertEquals(listOf("a"), TimerAlarms.ringing(p, t0 + 18 * 60_000L + 1_000).map { it.id })
  }

  @Test
  fun `between the two rings of a wide range the service stays and counts to the second`() {
    val s = CookingTimers.start(session(), "a", "s2", 1, minSec = 600, maxSec = 1800, now = t0)
    val quiet = t0 + 600_000 + ring + 1_000
    assertTrue(TimerAlarms.ringing(s, quiet).isEmpty())
    assertTrue(TimerAlarms.needsService(s, quiet))
    val focus = TimerAlarms.ongoingFocus(s, quiet)!!
    assertFalse(focus.ringing)
    assertEquals(t0 + 1_800_000, focus.timer.endsAtEpochMs)
    assertEquals(0, focus.others)
    assertFalse(TimerAlarms.needsService(s, t0 + 1_800_000 + ring))
  }
}

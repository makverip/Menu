package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import pl.spizarnia.app.domain.CookingSessionAge.Freshness

class CookingSessionAgeTest {

  private val hour = 60 * 60_000L
  private val now = 1_800_000_000_000L

  private fun session(updatedAgo: Long, vararg timers: CookingTimer) = CookingSessionState(
    recipeId = "rec_nalesniki",
    servings = 3,
    stepIndex = 2,
    startedAt = now - updatedAgo - hour,
    timers = timers.toList(),
    updatedAt = now - updatedAgo
  )

  private fun timer(id: String, endsIn: Long, pausedLeft: Long? = null, reminderIn: Long? = null) = CookingTimer(
    id = id,
    stepId = id,
    stepIndex = 1,
    endsAtEpochMs = now + endsIn,
    pausedRemainingMs = pausedLeft,
    reminderAtEpochMs = reminderIn?.let { now + it }
  )

  @Test
  fun `a session touched an hour ago is active`() {
    assertEquals(Freshness.ACTIVE, CookingSessionAge.freshness(session(hour), now))
  }

  @Test
  fun `idle for six hours is stale, for a day expired`() {
    assertEquals(Freshness.ACTIVE, CookingSessionAge.freshness(session(6 * hour - 1), now))
    assertEquals(Freshness.STALE, CookingSessionAge.freshness(session(6 * hour), now))
    assertEquals(Freshness.STALE, CookingSessionAge.freshness(session(24 * hour - 1), now))
    assertEquals(Freshness.EXPIRED, CookingSessionAge.freshness(session(24 * hour), now))
  }

  @Test
  fun `a timer still counting down keeps an old session active`() {
    // A long braise started 30 hours ago would be odd, but a running timer always wins.
    val s = session(30 * hour, timer("s3", endsIn = 10 * 60_000L))
    assertEquals(Freshness.ACTIVE, CookingSessionAge.freshness(s, now))
  }

  @Test
  fun `a timer that rang recently counts as activity`() {
    val s = session(10 * hour, timer("s2", endsIn = -hour))
    assertEquals(Freshness.ACTIVE, CookingSessionAge.freshness(s, now))
  }

  @Test
  fun `a range timer waiting for its reminder keeps the session active`() {
    val s = session(10 * hour, timer("s2", endsIn = -7 * hour, reminderIn = 5 * 60_000L))
    assertEquals(Freshness.ACTIVE, CookingSessionAge.freshness(s, now))
  }

  @Test
  fun `the emulator case - a timer overdue by almost eleven hours makes the session stale`() {
    val overdue = 10 * hour + 48 * 60_000L
    val s = session(overdue + 5 * 60_000L, timer("s2", endsIn = -overdue))
    assertEquals(Freshness.STALE, CookingSessionAge.freshness(s, now))
  }

  @Test
  fun `a paused timer does not keep a session alive, the pause itself is the activity`() {
    val s = session(7 * hour, timer("s4", endsIn = -7 * hour, pausedLeft = 120_000L))
    assertEquals(Freshness.STALE, CookingSessionAge.freshness(s, now))
  }

  @Test
  fun `tidying drops long-finished timers, keeps paused ones and the last change time`() {
    val rang = timer("s2", endsIn = -8 * hour)
    val paused = timer("s4", endsIn = -7 * hour, pausedLeft = 120_000L)
    val s = session(9 * hour, rang, paused)
    val tidy = CookingSessionAge.withoutFinishedTimers(s, now)
    assertEquals(listOf("s4"), tidy.timers.map { it.id })
    assertEquals(s.updatedAt, tidy.updatedAt)
    assertEquals(s.stepIndex, tidy.stepIndex)
    // Tidying never makes it look fresh: still stale, and it still expires at 24 hours of idleness.
    assertEquals(Freshness.STALE, CookingSessionAge.freshness(tidy, now))
    assertEquals(Freshness.EXPIRED, CookingSessionAge.freshness(tidy, now + 16 * hour))
  }

  @Test
  fun `tidying a session with nothing to drop returns it unchanged`() {
    val s = session(9 * hour, timer("s4", endsIn = -7 * hour, pausedLeft = 120_000L))
    assertSame(s, CookingSessionAge.withoutFinishedTimers(s, now))
  }
}

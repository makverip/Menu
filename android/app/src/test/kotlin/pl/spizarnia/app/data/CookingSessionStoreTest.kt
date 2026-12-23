package pl.spizarnia.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.domain.CookingSessionState
import pl.spizarnia.app.domain.CookingTimers
import pl.spizarnia.app.domain.TimerAlarms

@OptIn(ExperimentalCoroutinesApi::class)
class CookingSessionStoreTest {

  private class FakeRow(var row: CookingSessionState? = null) : CookingSessionPersistence {
    var loads = 0
    val saves = mutableListOf<CookingSessionState?>()
    override fun load(): CookingSessionState? {
      loads++
      return row
    }
    override fun save(session: CookingSessionState?) {
      saves += session
      row = session
    }
  }

  private val t0 = 2_000_000L

  private fun TestScope.store(row: FakeRow, clock: () -> Long, effects: CookingSessionEffects = CookingSessionEffects { _, _ -> }) =
    // The store's writes run on the test scheduler, so advanceUntilIdle() runs them.
    CookingSessionStore(row, CoroutineScope(StandardTestDispatcher(testScheduler)), clock, effects)

  @Test
  fun `the row is read once, lazily`() = runTest {
    val stored = CookingTimers.newSession("rec_bigos", 4, t0)
    val row = FakeRow(stored)
    val store = store(row, { t0 })
    assertNull(store.current())
    assertEquals(stored, store.load())
    assertEquals(stored, store.load())
    assertEquals(1, row.loads)
  }

  @Test
  fun `a mutation is applied with the pure timer functions and persisted`() = runTest {
    var now = t0
    val row = FakeRow(CookingTimers.newSession("rec_bigos", 4, t0))
    val store = store(row, { now })
    store.load()
    now = t0 + 1_000
    val next = store.mutate { s, at -> CookingTimers.start(s, "s2", "s2", 1, minSec = 600, now = at) }!!
    assertEquals(t0 + 1_000 + 600_000, next.timers.single().endsAtEpochMs)
    assertEquals(next, store.state.value)
    advanceUntilIdle()
    assertEquals(next, row.row)
  }

  @Test
  fun `writes never go backwards`() = runTest {
    var now = t0
    val row = FakeRow(CookingTimers.newSession("rec_bigos", 4, t0))
    val store = store(row, { now })
    store.load()
    store.mutate { s, at -> CookingTimers.start(s, "a", "s2", 1, minSec = 300, now = at) }
    now += 1_000
    store.mutate { s, at -> CookingTimers.pause(s, "a", at) }
    now += 1_000
    store.mutate { s, at -> CookingTimers.withStep(s, 3, at) }
    advanceUntilIdle()
    // Every write wrote the newest state, so the last one (and the row) is the final state.
    assertEquals(store.current(), row.saves.last())
    assertTrue(row.saves.all { it == store.current() })
    assertEquals(3, row.row!!.stepIndex)
    assertTrue(row.row!!.timers.single().isPaused)
  }

  @Test
  fun `an unchanged state is not written, and nothing happens without a session`() = runTest {
    val row = FakeRow(null)
    val store = store(row, { t0 })
    store.load()
    assertNull(store.mutate { s, at -> CookingTimers.withStep(s, 2, at) })
    advanceUntilIdle()
    assertTrue(row.saves.isEmpty())

    store.replace(CookingTimers.newSession("rec_bigos", 4, t0))
    advanceUntilIdle()
    val before = row.saves.size
    store.mutate { s, at -> CookingTimers.withStep(s, 0, at) }
    advanceUntilIdle()
    assertEquals(before, row.saves.size)
  }

  @Test
  fun `replace with null clears the row and the effects see it`() = runTest {
    val seen = mutableListOf<CookingSessionState?>()
    val row = FakeRow(CookingTimers.newSession("rec_bigos", 4, t0))
    val store = store(row, { t0 }) { s, _ -> seen += s }
    store.load()
    store.replace(null)
    advanceUntilIdle()
    assertNull(row.row)
    assertNull(store.current())
    assertEquals(listOf<CookingSessionState?>(null), seen)
  }

  @Test
  fun `effects follow every change and a resync, with the store's clock`() = runTest {
    var now = t0
    val wakeUps = mutableListOf<Long?>()
    val row = FakeRow(CookingTimers.newSession("rec_bigos", 4, t0))
    val store = store(row, { now }) { s, at -> wakeUps += TimerAlarms.nextWakeUp(s, at) }
    store.load()
    store.mutate { s, at -> CookingTimers.start(s, "a", "s2", 1, minSec = 60, now = at) }
    advanceUntilIdle()
    assertEquals(listOf<Long?>(t0 + 60_000), wakeUps)

    // The wake-up fired: no change of state, but the effects run again (notifications, next alarm).
    now = t0 + 60_000
    val savesBefore = row.saves.size
    store.resync()
    store.flush()
    advanceUntilIdle()
    assertEquals(t0 + 60_000 + TimerAlarms.RING_DURATION_MS, wakeUps.last())
    assertEquals(savesBefore, row.saves.size)

    // "Stop" from the notification: the timer is gone, no alarm is left.
    store.mutate { s, at -> CookingTimers.dismiss(s, "a", at) }
    advanceUntilIdle()
    assertNull(wakeUps.last())
    assertTrue(row.row!!.timers.isEmpty())
  }

  @Test
  fun `a resync before anything else loads the row first, so it never clears alarms by mistake`() = runTest {
    val stored = CookingTimers.start(CookingTimers.newSession("rec_bigos", 4, t0), "a", "s2", 1, minSec = 60, now = t0)
    val seen = mutableListOf<CookingSessionState?>()
    val store = store(FakeRow(stored), { t0 }) { s, _ -> seen += s }
    store.resync()
    advanceUntilIdle()
    assertEquals(listOf<CookingSessionState?>(stored), seen)
  }
}

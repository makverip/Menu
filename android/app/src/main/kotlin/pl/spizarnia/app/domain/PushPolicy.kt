package pl.spizarnia.app.domain

import java.util.Calendar
import java.util.TimeZone

/**
 * When the phone may nudge the user about the pantry. Kept apart from Android so the rules can be
 * tested: at most one push a day, only about products that merit one, and it backs off when the
 * user keeps ignoring it.
 */
object PushPolicy {

  /** Never closer together than this (a little under a day, so a daily slot is never skipped). */
  const val MIN_GAP_MS = 20L * 60 * 60 * 1000

  /** After this many pushes in a row that the user never opened the app after, slow down. */
  const val IGNORED_LIMIT = 3

  /** While ignored, one push a week is still allowed so the app is not forgotten completely. */
  const val IGNORED_GAP_MS = 7L * PantryCheckup.DAY_MS

  const val MAX_NAMES = 3

  /** A reminder later than this after its hour is skipped until the next day. */
  private const val LATE_HOURS = 3

  /** The products to mention now, or null when this is not the moment for a push. */
  fun pick(
    due: List<CheckupItem>,
    now: Long,
    lastPushAt: Long,
    ignoredInRow: Int
  ): List<CheckupItem>? {
    val worth = due.filter { it.push }
    if (worth.isEmpty()) return null
    val gap = if (ignoredInRow >= IGNORED_LIMIT) IGNORED_GAP_MS else MIN_GAP_MS
    if (lastPushAt > 0L && now - lastPushAt < gap) return null
    return worth
  }

  /** Whether it is [hour] or not much later. */
  fun isAround(nowMs: Long, hour: Int, zone: TimeZone = TimeZone.getDefault()): Boolean {
    val at = Calendar.getInstance(zone).apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY)
    return (at - hour).mod(24) < LATE_HOURS
  }

  /** Milliseconds from [nowMs] to the next [hour]:00 on the local clock, at least a minute away. */
  fun delayUntilHour(nowMs: Long, hour: Int, zone: TimeZone = TimeZone.getDefault()): Long {
    val cal = Calendar.getInstance(zone).apply {
      timeInMillis = nowMs
      set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    var target = cal.timeInMillis
    if (target - nowMs < 60_000L) {
      cal.add(Calendar.DAY_OF_YEAR, 1)
      target = cal.timeInMillis
    }
    return target - nowMs
  }
}

package pl.spizarnia.app.timers

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import kotlin.math.abs
import pl.spizarnia.app.data.SpizarniaDatabase
import pl.spizarnia.app.domain.CookingSessionState

/**
 * The timers end at a time of the wall clock, which the cook or the network may move. While there are
 * timers, the difference to the time since the phone was started (which nobody can move) is kept, so
 * that the move can be measured.
 */
internal object CookingTimerClock {
  private const val KEY = "cooking_timer_clock"

  /** The network corrects the clock by less than this all the time. */
  private const val TOLERANCE_MS = 2_000L

  fun keep(context: Context, db: SpizarniaDatabase, session: CookingSessionState?) {
    val stored = db.getSetting(KEY, "")
    if (session?.timers.isNullOrEmpty()) {
      if (stored.isNotEmpty()) db.setSetting(KEY, "")
    } else if (difference(context, stored) == null) {
      store(context, db)
    }
  }

  /** How far the clock was moved since [keep]; 0 when hardly at all, or when nothing was kept. */
  fun movedBy(context: Context, db: SpizarniaDatabase): Long {
    val before = difference(context, db.getSetting(KEY, "")) ?: return 0L
    val moved = now() - before
    if (abs(moved) < TOLERANCE_MS) return 0L
    store(context, db)
    return moved
  }

  private fun store(context: Context, db: SpizarniaDatabase) = db.setSetting(KEY, "${boot(context)} ${now()}")

  private fun now(): Long = System.currentTimeMillis() - SystemClock.elapsedRealtime()

  /** Null when nothing was kept since the phone was last started. */
  private fun difference(context: Context, stored: String): Long? =
    if (stored.substringBefore(' ') == boot(context).toString()) stored.substringAfter(' ').toLongOrNull() else null

  private fun boot(context: Context): Int = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
}

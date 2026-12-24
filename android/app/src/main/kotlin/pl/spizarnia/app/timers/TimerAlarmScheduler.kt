package pl.spizarnia.app.timers

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build

/**
 * The one wake-up alarm of the cooking timers (plan §B4) and the one-off "prepare ahead" reminder.
 *
 * With the exact-alarm permission (or below Android 12) the alarm is exact and fires in Doze;
 * without it, an inexact `setAndAllowWhileIdle` is the backup and the foreground service keeps the
 * CPU awake with a wake lock until the moment (see [CookingTimerService]).
 */
object TimerAlarmScheduler {
  private const val REQUEST_WAKE = 1
  private const val REQUEST_PREP = 2

  fun canScheduleExact(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val am = context.getSystemService(AlarmManager::class.java) ?: return false
    return am.canScheduleExactAlarms()
  }

  /** Schedules the wake-up for [at], or cancels it when nothing is pending (null). */
  fun scheduleWake(context: Context, at: Long?) {
    val am = context.getSystemService(AlarmManager::class.java) ?: return
    val pi = PendingIntent.getBroadcast(
      context,
      REQUEST_WAKE,
      Intent(context, CookingTimerReceiver::class.java).setAction(CookingTimerReceiver.ACTION_WAKE),
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
    if (at == null) {
      am.cancel(pi)
      return
    }
    set(context, am, at, pi)
  }

  /** "Remind me in N h" for [recipeId] at [at]; replaces an earlier reminder of the same dish. */
  fun schedulePrepReminder(context: Context, recipeId: String, at: Long) {
    val am = context.getSystemService(AlarmManager::class.java) ?: return
    set(context, am, at, prepIntent(context, recipeId))
  }

  fun cancelPrepReminder(context: Context, recipeId: String) {
    context.getSystemService(AlarmManager::class.java)?.cancel(prepIntent(context, recipeId))
  }

  private fun prepIntent(context: Context, recipeId: String): PendingIntent {
    val intent = Intent(context, CookingTimerReceiver::class.java)
      .setAction(CookingTimerReceiver.ACTION_PREP_READY)
      .setData(Uri.parse("spizarnia://prep/$recipeId"))
      .putExtra(CookingTimerReceiver.EXTRA_RECIPE_ID, recipeId)
    return PendingIntent.getBroadcast(
      context,
      REQUEST_PREP,
      intent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
  }

  private fun set(context: Context, am: AlarmManager, at: Long, pi: PendingIntent) {
    if (canScheduleExact(context)) {
      try {
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        return
      } catch (_: SecurityException) {
        // The permission was taken back meanwhile: fall through to the inexact alarm.
      }
    }
    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
  }
}

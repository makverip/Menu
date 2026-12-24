package pl.spizarnia.app.timers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import pl.spizarnia.app.data.SpizarniaDatabase
import pl.spizarnia.app.domain.CookingTimers
import pl.spizarnia.app.domain.PrepAheadPlan
import pl.spizarnia.app.domain.PrepReminders
import pl.spizarnia.app.model.AppLanguage

/**
 * Not exported. Receives the wake-up alarm (something must ring now), the ring notification's
 * "Stop" / "+1 min" / swipe-away, the "prepare ahead" reminder, and the system's own news: the phone
 * was restarted (its alarms are gone) or its clock was moved. Works in a fresh process too: the store
 * reads the session from the database first.
 */
class CookingTimerReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    val app = context.applicationContext
    val pending = goAsync()
    scope.launch {
      try {
        withTimeoutOrNull(HANDLE_TIMEOUT_MS) { handle(app, intent) }
      } finally {
        pending.finish()
      }
    }
  }

  private suspend fun handle(context: Context, intent: Intent) {
    val store = TimerRuntime.store(context)
    store.load()
    val timerId = intent.getStringExtra(EXTRA_TIMER_ID).orEmpty()
    when (intent.action) {
      ACTION_WAKE -> store.resync()
      ACTION_STOP -> {
        TimerNotifications.cancelRing(context, intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0))
        store.mutate { s, now -> CookingTimers.dismiss(s, timerId, now) }
      }
      ACTION_PLUS_MINUTE -> {
        TimerNotifications.cancelRing(context, intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0))
        store.mutate { s, now -> CookingTimers.addTime(s, timerId, 60_000L, now) }
      }
      ACTION_SILENCE -> intent.getStringExtra(EXTRA_RING_KEY)?.let { TimerNotifications.silence(it) }
      ACTION_PREP_READY -> {
        val recipeId = intent.getStringExtra(EXTRA_RECIPE_ID) ?: return
        val db = SpizarniaDatabase.shared(context)
        db.setSetting(PrepReminders.KEY, PrepReminders.encode(PrepReminders.decode(db.getSetting(PrepReminders.KEY, "")) - recipeId))
        val lang = AppLanguage.fromCode(db.getSetting(SpizarniaDatabase.KEY_LANGUAGE, "uk"))
        val (pl, uk) = db.loadRecipeTitle(recipeId) ?: return
        TimerNotifications.postPrepReady(context, recipeId, if (lang == AppLanguage.PL) pl.ifBlank { uk } else uk.ifBlank { pl }, lang)
      }
      Intent.ACTION_BOOT_COMPLETED -> {
        store.resync()
        restorePrepReminders(context)
      }
      Intent.ACTION_TIME_CHANGED -> {
        val movedBy = CookingTimerClock.movedBy(context, SpizarniaDatabase.shared(context))
        if (movedBy != 0L) store.mutate { s, _ -> CookingTimers.movedBy(s, movedBy) }
        store.resync()
      }
    }
    // The row is written and the alarm, notifications and service are in step before we return.
    store.flush()
  }

  /** One that came due while the phone was off is given now (in the morning, if that is the night). */
  private fun restorePrepReminders(context: Context) {
    val db = SpizarniaDatabase.shared(context)
    val now = System.currentTimeMillis()
    for ((recipeId, at) in PrepReminders.decode(db.getSetting(PrepReminders.KEY, ""))) {
      val next = if (at > now) at else PrepAheadPlan.awake(now + 60_000L, now, LocalTime.now()).at
      TimerAlarmScheduler.schedulePrepReminder(context, recipeId, next)
    }
  }

  companion object {
    const val ACTION_WAKE = "pl.spizarnia.app.timers.WAKE"
    const val ACTION_STOP = "pl.spizarnia.app.timers.STOP"
    const val ACTION_PLUS_MINUTE = "pl.spizarnia.app.timers.PLUS_MINUTE"
    const val ACTION_SILENCE = "pl.spizarnia.app.timers.SILENCE"
    const val ACTION_PREP_READY = "pl.spizarnia.app.timers.PREP_READY"

    const val EXTRA_TIMER_ID = "timer_id"
    const val EXTRA_NOTIFICATION_ID = "notification_id"
    const val EXTRA_RING_KEY = "ring_key"
    const val EXTRA_RECIPE_ID = "recipe_id"

    /** goAsync() leaves about 10 s; keep well inside it. */
    private const val HANDLE_TIMEOUT_MS = 8_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  }
}

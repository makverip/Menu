package pl.spizarnia.app.timers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import pl.spizarnia.app.data.SpizarniaDatabase
import pl.spizarnia.app.domain.CookingTimers
import pl.spizarnia.app.model.AppLanguage

/**
 * Not exported. Receives the wake-up alarm (something must ring now), the ring notification's
 * "Stop" / "+1 min" / swipe-away, and the "prepare ahead" reminder. Works in a fresh process too:
 * the store reads the session from the database first.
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
        val lang = AppLanguage.fromCode(db.getSetting(SpizarniaDatabase.KEY_LANGUAGE, "uk"))
        val (pl, uk) = db.loadRecipeTitle(recipeId) ?: return
        TimerNotifications.postPrepReady(context, recipeId, if (lang == AppLanguage.PL) pl.ifBlank { uk } else uk.ifBlank { pl }, lang)
      }
    }
    // The row is written and the alarm, notifications and service are in step before we return.
    store.flush()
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

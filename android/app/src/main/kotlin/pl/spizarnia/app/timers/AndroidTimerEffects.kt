package pl.spizarnia.app.timers

import android.content.Context
import pl.spizarnia.app.data.CookingSessionEffects
import pl.spizarnia.app.data.SpizarniaDatabase
import pl.spizarnia.app.domain.CookingSessionState
import pl.spizarnia.app.domain.TimerAlarms
import pl.spizarnia.app.model.AppLanguage

/**
 * After every change of the cooking session (and on every re-sync): one wake-up alarm for the next
 * moment something must ring, the ring notifications, and the foreground service while a timer
 * counts down or rings. Runs on the store's IO scope.
 */
class AndroidTimerEffects(
  private val context: Context,
  private val db: SpizarniaDatabase
) : CookingSessionEffects {

  override fun apply(session: CookingSessionState?, now: Long) {
    val (lang, dish) = display(db, session).also { TimerRuntime.display = it }

    runCatching { TimerAlarmScheduler.scheduleWake(context, TimerAlarms.nextWakeUp(session, now)) }
    runCatching { CookingTimerClock.keep(context, db, session) }
    runCatching {
      val isVisible = TimerRuntime.appVisible.value
      TimerNotifications.ensureChannels(context, lang)
      TimerNotifications.syncRinging(context, session, now, lang, dish, isVisible)
      val canTell = isVisible || TimerNotifications.enabled(context)
      val told = db.getSetting(KEY_TOLD, "").split('\n').filterTo(LinkedHashSet()) { it.isNotEmpty() }
      if (!isVisible && canTell) TimerNotifications.postMissed(context, TimerAlarms.missed(session, now, told), now, lang, dish)
      val nowTold = TimerAlarms.begun(session, now).keys.filterTo(LinkedHashSet()) { canTell || it in told }
      if (nowTold != told) db.setSetting(KEY_TOLD, nowTold.joinToString("\n"))
    }
    if (TimerAlarms.needsService(session, now)) CookingTimerService.ensureStarted(context)
  }

  companion object {
    /** The rings the cook was told of, by [TimerAlarms.ringKey]. */
    private const val KEY_TOLD = "cooking_rings_told"

    /** The app's language and the session's dish name in it (blocking database reads). */
    fun display(db: SpizarniaDatabase, session: CookingSessionState?): TimerRuntime.Display {
      val lang = runCatching { AppLanguage.fromCode(db.getSetting(SpizarniaDatabase.KEY_LANGUAGE, "uk")) }
        .getOrDefault(AppLanguage.UK)
      val dish = session?.let { s ->
        runCatching { db.loadRecipeTitle(s.recipeId) }.getOrNull()
          ?.let { (pl, uk) -> if (lang == AppLanguage.PL) pl.ifBlank { uk } else uk.ifBlank { pl } }
      }.orEmpty()
      return TimerRuntime.Display(lang, dish)
    }
  }
}

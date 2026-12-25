package pl.spizarnia.app.timers

import android.content.Context
import pl.spizarnia.app.data.SpizarniaDatabase

object TimerAlarmScheduler {
  /** iOS delivers its notifications on the second; there is nothing to allow. */
  fun canScheduleExact(context: Context): Boolean = true

  /** "Remind me in N h" for [recipeId] at [at]; replaces an earlier reminder of the same dish. */
  fun schedulePrepReminder(context: Context, recipeId: String, at: Long) {
    // Called from the screen, and the database may be busy with a long write.
    background {
      val db = SpizarniaDatabase.shared(context)
      val lang = TimerRuntime.language(db)
      TimerRuntime.recipeTitle(db, recipeId, lang)?.let { TimerNotifications.schedulePrepReady(recipeId, it, at, lang) }
    }
  }

  @Suppress("UNUSED_PARAMETER")
  fun cancelPrepReminder(context: Context, recipeId: String) = TimerNotifications.cancelPrepReady(recipeId)
}

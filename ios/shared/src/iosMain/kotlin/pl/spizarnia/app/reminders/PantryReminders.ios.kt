package pl.spizarnia.app.reminders

import android.content.Context

const val DEFAULT_REMINDER_HOUR = 18

/**
 * iOS runs no code at a set hour, so it cannot look into the pantry before it reminds. The questions
 * inside the app work as on Android; the daily notification is not offered.
 */
object PantryReminderScheduler {
  val isSupported: Boolean get() = false

  @Suppress("UNUSED_PARAMETER")
  fun apply(context: Context, enabled: Boolean, hour: Int, replace: Boolean) = Unit

  @Suppress("UNUSED_PARAMETER")
  fun canPost(context: Context): Boolean = false
}

package pl.spizarnia.app.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import pl.spizarnia.app.MainActivity
import pl.spizarnia.app.R
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.data.SpizarniaDatabase
import pl.spizarnia.app.domain.PantryCheckup
import pl.spizarnia.app.domain.PushPolicy
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.ui.i18n.stringsFor

/** Intent extra: the notification was tapped, so the app opens straight on the check-up. */
const val EXTRA_OPEN_CHECKUP = "pl.spizarnia.app.OPEN_CHECKUP"

private const val CHANNEL_ID = "pantry_checkup"
// 4101 is the cooking timers' (TimerNotifications.ONGOING_ID).
private const val NOTIFICATION_ID = 4102
private const val WORK_NAME = "pantry_reminder_next"

/** The check of older versions: it repeated every 24 hours from the last run, later and later. */
private const val OLD_WORK_NAME = "pantry_reminder_daily"

const val DEFAULT_REMINDER_HOUR = 18

/** Schedules (or cancels) the daily "is anything finished?" check. */
object PantryReminderScheduler {

  /** False where the system cannot run the daily check (iPhone); the settings then leave the notification out. */
  val isSupported: Boolean get() = true

  /**
   * One check a day at [hour]. [replace] moves an already scheduled check to the new hour;
   * otherwise the existing schedule is left alone (cheap to call on every app start).
   */
  fun apply(context: Context, enabled: Boolean, hour: Int, replace: Boolean) {
    val work = WorkManager.getInstance(context)
    if (!enabled) {
      work.cancelUniqueWork(WORK_NAME)
      return
    }
    work.cancelUniqueWork(OLD_WORK_NAME)
    enqueue(context, hour, if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP)
  }

  /** The next day's check, asked for by the one that is running: always at [hour], however late this one came. */
  internal fun scheduleNext(context: Context, hour: Int) = enqueue(context, hour, ExistingWorkPolicy.APPEND_OR_REPLACE)

  private fun enqueue(context: Context, hour: Int, policy: ExistingWorkPolicy) {
    val request = OneTimeWorkRequestBuilder<PantryReminderWorker>()
      .setInitialDelay(PushPolicy.delayUntilHour(System.currentTimeMillis(), hour), TimeUnit.MILLISECONDS)
      .build()
    WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, policy, request)
  }

  fun canPost(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < 33) return true
    return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
      PackageManager.PERMISSION_GRANTED
  }
}

/**
 * Runs once a day: if something in the pantry has lain long enough to ask about (and the policy
 * allows a nudge today), shows one notification. Opening it lands on the check-up sheet.
 */
class PantryReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

  override suspend fun doWork(): Result {
    val context = applicationContext
    // The app's own instance, left open: two helpers must never upgrade the file at once.
    val db = SpizarniaDatabase.shared(context)
    if (db.getSetting(SpizarniaDatabase.KEY_REMINDERS_PUSH, "false") != "true") return Result.success()
    val now = System.currentTimeMillis()
    val hour = db.getSetting(SpizarniaDatabase.KEY_REMINDERS_HOUR, "").toIntOrNull()?.coerceIn(0, 23) ?: DEFAULT_REMINDER_HOUR
    PantryReminderScheduler.scheduleNext(context, hour)
    if (db.getSetting(SpizarniaDatabase.KEY_REMINDERS_IN_APP, "true") != "true") return Result.success()
    if (!PantryReminderScheduler.canPost(context)) return Result.success()
    // The system may hold work back for hours: a question for the evening is not asked at night.
    if (!PushPolicy.isAround(now, hour)) return Result.success()

    val household = db.getSetting(SpizarniaDatabase.KEY_HOUSEHOLD_SIZE, "").toIntOrNull()?.coerceIn(1, 5)
      ?: PantryCheckup.BASELINE_HOUSEHOLD
    val due = PantryCheckup.due(
      db.loadPantry(),
      now,
      household,
      SeedCatalog.ingredients.associateBy { it.id },
      db.loadUsage()
    )
    val lastAt = db.getSetting(SpizarniaDatabase.KEY_PUSH_LAST_AT, "0").toLongOrNull() ?: 0L
    val ignored = db.getSetting(SpizarniaDatabase.KEY_PUSH_IGNORED, "0").toIntOrNull() ?: 0
    val picked = PushPolicy.pick(due, now, lastAt, ignored) ?: return Result.success()

    val lang = AppLanguage.fromCode(db.getSetting(SpizarniaDatabase.KEY_LANGUAGE, "uk"))
    show(context, lang, picked.map { it.item.displayName(lang) })
    db.setSetting(SpizarniaDatabase.KEY_PUSH_LAST_AT, now.toString())
    db.setSetting(SpizarniaDatabase.KEY_PUSH_IGNORED, (ignored + 1).toString())
    return Result.success()
  }

  private fun show(context: Context, lang: AppLanguage, names: List<String>) {
    val str = stringsFor(lang)
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= 26) {
      manager.createNotificationChannel(
        NotificationChannel(CHANNEL_ID, str.pushChannelName, NotificationManager.IMPORTANCE_DEFAULT)
      )
    }
    val shown = names.take(PushPolicy.MAX_NAMES)
    val open = PendingIntent.getActivity(
      context,
      0,
      Intent(context, MainActivity::class.java)
        .putExtra(EXTRA_OPEN_CHECKUP, true)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_pantry)
      .setContentTitle(str.pushTitle)
      .setContentText(str.checkupBannerSubtitle(shown, names.size - shown.size))
      .setStyle(NotificationCompat.BigTextStyle().bigText(str.checkupBannerSubtitle(shown, names.size - shown.size)))
      .setContentIntent(open)
      .setAutoCancel(true)
      .setOnlyAlertOnce(true)
      .build()
    manager.notify(NOTIFICATION_ID, notification)
  }
}

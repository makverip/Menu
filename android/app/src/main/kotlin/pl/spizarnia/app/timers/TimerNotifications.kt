package pl.spizarnia.app.timers

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.concurrent.ConcurrentHashMap
import pl.spizarnia.app.MainActivity
import pl.spizarnia.app.R
import pl.spizarnia.app.domain.CookingSessionState
import pl.spizarnia.app.domain.CookingTimer
import pl.spizarnia.app.domain.TimerAlarms
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.ui.i18n.stringsFor

/**
 * The cooking timer notifications (plan §B4):
 * - the silent ongoing one of the foreground service, channel "Готування / Gotowanie";
 * - one ringing notification per finished timer, channel "Minutnik" (alarm sound, vibration,
 *   repeating until acted on), with "Stop" and "+1 min";
 * - the one-off "you can cook now" reminder of a dish prepared ahead, same channel, rung once.
 *
 * The in-app alert and the notification never sound together: while the app is on screen no ring
 * notification is posted (the in-app alert rings), once it goes away the notification rings.
 */
object TimerNotifications {
  const val CHANNEL_ONGOING = "cooking_ongoing"
  const val CHANNEL_ALARM = "cooking_timer_alarm"
  const val ONGOING_ID = 4101

  /** Extras of the intents that open the app from a notification (read by MainActivity). */
  const val EXTRA_OPEN = "pl.spizarnia.app.extra.OPEN"
  const val OPEN_COOKING = "cooking"
  const val OPEN_RECIPE = "recipe"
  const val EXTRA_STEP_INDEX = "pl.spizarnia.app.extra.STEP_INDEX"
  const val EXTRA_RECIPE_ID = "pl.spizarnia.app.extra.RECIPE_ID"

  private const val RING_TAG = "cooking_ring"
  private const val PREP_TAG = "cooking_prep"
  private const val REQUEST_OPEN_ONGOING = 10
  private val VIBRATION = longArrayOf(0, 700, 500, 700, 500, 700, 500)

  /** Rings the cook swiped away: not posted again for the same ring. */
  private val silenced: MutableSet<String> = ConcurrentHashMap.newKeySet()

  fun ringKey(timer: CookingTimer, ringStart: Long): String = "${timer.id}@$ringStart"

  fun enabled(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

  /** Creates (or renames, after a language change) both channels. */
  fun ensureChannels(context: Context, lang: AppLanguage) {
    val nm = context.getSystemService(NotificationManager::class.java) ?: return
    val str = stringsFor(lang)
    val ongoing = NotificationChannel(CHANNEL_ONGOING, str.notifChannelCooking, NotificationManager.IMPORTANCE_LOW).apply {
      setShowBadge(false)
      setSound(null, null)
      enableVibration(false)
    }
    val alarm = NotificationChannel(CHANNEL_ALARM, str.notifChannelTimer, NotificationManager.IMPORTANCE_HIGH).apply {
      val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
      setSound(
        sound,
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_ALARM)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build()
      )
      enableVibration(true)
      vibrationPattern = VIBRATION
      lockscreenVisibility = Notification.VISIBILITY_PUBLIC
    }
    nm.createNotificationChannels(listOf(ongoing, alarm))
  }

  /**
   * Makes the ring notifications match the session: one per ringing timer while the app is away,
   * none while it is on screen; rings that ended (stopped, +1 min, timed out) are withdrawn.
   */
  fun syncRinging(
    context: Context,
    session: CookingSessionState?,
    now: Long,
    lang: AppLanguage,
    dish: String,
    appVisible: Boolean
  ) {
    val nm = context.getSystemService(NotificationManager::class.java) ?: return
    val ringing = TimerAlarms.ringing(session, now).associateBy { ringKey(it, TimerAlarms.ringStartedAt(it, now)!!) }
    silenced.retainAll(ringing.keys)
    val wanted = if (appVisible || !enabled(context)) emptyMap() else ringing.filterKeys { it !in silenced }
    val wantedIds = wanted.keys.associateBy { it.hashCode() }

    val active = runCatching { nm.activeNotifications.filter { it.tag == RING_TAG } }.getOrDefault(emptyList())
    for (n in active) {
      if (n.id !in wantedIds) nm.cancel(RING_TAG, n.id)
    }
    val shown = active.map { it.id }.toSet()
    for ((key, timer) in wanted) {
      if (key.hashCode() in shown) continue
      nm.notify(RING_TAG, key.hashCode(), buildRing(context, timer, key, now, lang, dish))
    }
  }

  /** The cook swiped a ring away: it stays quiet until the timer rings again (+1 min, the range maximum). */
  fun silence(key: String) {
    silenced += key
  }

  fun cancelRing(context: Context, notificationId: Int) {
    context.getSystemService(NotificationManager::class.java)?.cancel(RING_TAG, notificationId)
  }

  private fun buildRing(
    context: Context,
    timer: CookingTimer,
    key: String,
    now: Long,
    lang: AppLanguage,
    dish: String
  ): Notification {
    val str = stringsFor(lang)
    val id = key.hashCode()
    val ringStart = TimerAlarms.ringStartedAt(timer, now) ?: now
    val leftMs = (ringStart + TimerAlarms.RING_DURATION_MS - now).coerceAtLeast(1_000L)
    val notification = NotificationCompat.Builder(context, CHANNEL_ALARM)
      .setSmallIcon(R.drawable.ic_stat_timer)
      .setContentTitle(TimerTexts.ringTitle(dish, timer, lang))
      .setContentText(TimerTexts.ringText(timer, now, lang))
      .setCategory(NotificationCompat.CATEGORY_ALARM)
      .setPriority(NotificationCompat.PRIORITY_MAX)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setWhen(ringStart)
      .setShowWhen(true)
      .setOnlyAlertOnce(true)
      .setAutoCancel(false)
      // A safety net: the wake-up at the ring's end withdraws it anyway.
      .setTimeoutAfter(leftMs + 5_000L)
      .setContentIntent(openApp(context, id, OPEN_COOKING, stepIndex = timer.stepIndex))
      .setDeleteIntent(receiverIntent(context, CookingTimerReceiver.ACTION_SILENCE, timer.id, id, key))
      .addAction(0, str.timerStopBtn, receiverIntent(context, CookingTimerReceiver.ACTION_STOP, timer.id, id, key))
      .addAction(0, str.timerPlusMinuteBtn, receiverIntent(context, CookingTimerReceiver.ACTION_PLUS_MINUTE, timer.id, id, key))
      .build()
    // The sound repeats until the cook reacts (or the ring times out).
    notification.flags = notification.flags or Notification.FLAG_INSISTENT
    return notification
  }

  /** The foreground service's silent notification: dish, nearest timer, countdown in the chronometer. */
  fun buildOngoing(
    context: Context,
    session: CookingSessionState?,
    now: Long,
    lang: AppLanguage,
    dish: String
  ): Notification {
    val str = stringsFor(lang)
    val focus = TimerAlarms.ongoingFocus(session, now)
    val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING)
      .setSmallIcon(R.drawable.ic_stat_timer)
      .setContentTitle(dish.ifBlank { str.appName })
      .setContentText(focus?.let { TimerTexts.ongoingText(it, now, lang) } ?: str.timerNotifRunningText)
      .setOngoing(true)
      .setSilent(true)
      .setOnlyAlertOnce(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
      .setContentIntent(openApp(context, REQUEST_OPEN_ONGOING, OPEN_COOKING, stepIndex = null))
    if (focus != null && !focus.ringing && !focus.timer.isPaused) {
      // The system counts down by itself: no per-second updates.
      builder.setUsesChronometer(true)
        .setChronometerCountDown(true)
        .setWhen(focus.timer.endsAtEpochMs)
        .setShowWhen(true)
    } else {
      builder.setShowWhen(false)
    }
    return builder.build()
  }

  /** "Можна готувати: <dish>": rung once (no FLAG_INSISTENT), tap opens the recipe. */
  fun postPrepReady(context: Context, recipeId: String, dish: String, lang: AppLanguage) {
    if (!enabled(context)) return
    val nm = context.getSystemService(NotificationManager::class.java) ?: return
    ensureChannels(context, lang)
    val str = stringsFor(lang)
    val id = recipeId.hashCode()
    val notification = NotificationCompat.Builder(context, CHANNEL_ALARM)
      .setSmallIcon(R.drawable.ic_stat_timer)
      .setContentTitle(TimerTexts.prepReadyTitle(dish, lang))
      .setContentText(str.prepReadyNotifText)
      .setCategory(NotificationCompat.CATEGORY_REMINDER)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setAutoCancel(true)
      .setContentIntent(openApp(context, id, OPEN_RECIPE, recipeId = recipeId))
      .build()
    nm.notify(PREP_TAG, id, notification)
  }

  private fun openApp(
    context: Context,
    requestCode: Int,
    open: String,
    stepIndex: Int? = null,
    recipeId: String? = null
  ): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
      action = Intent.ACTION_MAIN
      addCategory(Intent.CATEGORY_LAUNCHER)
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra(EXTRA_OPEN, open)
      if (stepIndex != null) putExtra(EXTRA_STEP_INDEX, stepIndex)
      if (recipeId != null) putExtra(EXTRA_RECIPE_ID, recipeId)
    }
    return PendingIntent.getActivity(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
  }

  private fun receiverIntent(context: Context, action: String, timerId: String, notificationId: Int, key: String): PendingIntent {
    val intent = Intent(context, CookingTimerReceiver::class.java)
      .setAction(action)
      .setData(Uri.parse("spizarnia://timer/${Uri.encode(key)}"))
      .putExtra(CookingTimerReceiver.EXTRA_TIMER_ID, timerId)
      .putExtra(CookingTimerReceiver.EXTRA_NOTIFICATION_ID, notificationId)
      .putExtra(CookingTimerReceiver.EXTRA_RING_KEY, key)
    return PendingIntent.getBroadcast(
      context,
      notificationId,
      intent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
  }
}

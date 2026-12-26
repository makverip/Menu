package pl.spizarnia.app.timers

import android.content.Context
import android.util.Log
import kotlin.concurrent.Volatile
import pl.spizarnia.app.domain.CookingSessionState
import pl.spizarnia.app.domain.CookingTimer
import pl.spizarnia.app.domain.CookingTimers
import pl.spizarnia.app.domain.TimerAlarms
import pl.spizarnia.app.ios.NotificationPermission
import pl.spizarnia.app.ios.onMain
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.i18n.stringsFor
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationAction
import platform.UserNotifications.UNNotificationActionOptionNone
import platform.UserNotifications.UNNotificationCategory
import platform.UserNotifications.UNNotificationCategoryOptionNone
import platform.UserNotifications.UNNotificationPresentationOptionNone
import platform.UserNotifications.UNNotificationPresentationOptionSound
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

/**
 * The cooking timers' notifications. A ring is a row of them, one every [REPEAT_MS] while the timer would
 * ring (iOS plays a notification's sound once, for at most 30 s), and "Stop" or "+1 min" takes the rest back.
 * While the app is open they stay silent: the in-app alert rings instead.
 */
object TimerNotifications {
  /** iOS gives an ordinary app no way to sound on a muted phone or through a Focus. */
  const val MUTE_SILENCES_RING = true
  private const val RING_CATEGORY = "cooking_ring"
  private const val PREP_CATEGORY = "cooking_prep"
  private const val ACTION_STOP = "stop"
  private const val ACTION_PLUS_MINUTE = "plus_minute"
  private const val KEY_TIMER = "timer"
  private const val KEY_STEP = "step"
  private const val KEY_RECIPE = "recipe"
  private const val REPEAT_MS = 30_000L

  /** iOS keeps at most 64 waiting notifications of an app; a few are left for the "prepare ahead" ones. */
  private const val MAX_WAITING = 56

  private val center get() = UNUserNotificationCenter.currentNotificationCenter()

  /** What was asked for last, so that an unchanged session asks iOS for nothing; null before the first time. */
  @Volatile
  private var planned: Map<String, Ring>? = null

  private data class Ring(val at: Long, val title: String, val text: String, val timerId: String, val stepIndex: Int)

  fun enabled(context: Context): Boolean = NotificationPermission.granted

  fun prepEnabled(context: Context): Boolean = NotificationPermission.granted

  /** The rings are iOS's own notifications: they need nothing of the app in the background. */
  @Suppress("UNUSED_PARAMETER")
  fun isBackgroundRestricted(context: Context): Boolean = false

  internal fun sync(session: CookingSessionState?, now: Long, lang: AppLanguage, dish: String, appVisible: Boolean) {
    // iOS loses what is asked for without the permission, so rings are planned only with it. The app asks
    // for its state on every return, and comes here again with the answer and after the cook's "Allow".
    if (!NotificationPermission.known) return
    val wanted = if (NotificationPermission.granted) plan(session, now, lang, dish, appVisible) else emptyMap()
    val last = planned
    planned = wanted
    if (last == null) forgetOldRings()
    val before = last.orEmpty()
    if (wanted == before) return
    Log.i("TimerNotifications", "${wanted.size} rings planned, the first in ${wanted.values.firstOrNull()?.let { (it.at - now) / 1000 }} s")
    val gone = before.keys.filter { wanted[it] != before[it] }
    center.removePendingNotificationRequestsWithIdentifiers(gone)
    center.removeDeliveredNotificationsWithIdentifiers(gone)
    if (wanted.isEmpty()) return
    registerActions(lang)
    for ((id, ring) in wanted) if (before[id] != ring) schedule(id, ring, now)
  }

  /** After a new start of the app: nothing from the last one is kept that the session no longer needs. */
  private fun forgetOldRings() {
    center.getPendingNotificationRequestsWithCompletionHandler { requests ->
      val old = requests.orEmpty().map { (it as UNNotificationRequest).identifier }.filter { it.startsWith("ring|") && it !in planned.orEmpty() }
      center.removePendingNotificationRequestsWithIdentifiers(old)
      center.removeDeliveredNotificationsWithIdentifiers(old)
    }
  }

  private fun plan(session: CookingSessionState?, now: Long, lang: AppLanguage, dish: String, appVisible: Boolean): Map<String, Ring> {
    class Start(val timer: CookingTimer, val at: Long, val until: Long, val first: Long)

    val starts = session?.timers.orEmpty().filterNot { it.isPaused }.flatMap { t ->
      val current = TimerAlarms.ringStartedAt(t, now)
      buildList {
        if (current == null) {
          val reminder = t.reminderAtEpochMs
          add(Start(t, t.endsAtEpochMs, minOf(t.endsAtEpochMs + TimerAlarms.RING_DURATION_MS, reminder ?: Long.MAX_VALUE), t.endsAtEpochMs))
          if (reminder != null) add(Start(t, reminder, reminder + TimerAlarms.RING_DURATION_MS, reminder))
        } else {
          // Ringing already. On screen the alert does it; once the cook leaves, the notifications go on from here.
          val until = current + TimerAlarms.RING_DURATION_MS
          if (!appVisible && now < until) {
            val passed = (now - current) / REPEAT_MS
            add(Start(t, current, until, if (planned.isNullOrEmpty()) now + 1_000L else current + (passed + 1) * REPEAT_MS))
          }
          t.reminderAtEpochMs?.takeIf { it > now }?.let { add(Start(t, it, it + TimerAlarms.RING_DURATION_MS, it)) }
        }
      }
    }
    if (starts.isEmpty()) return emptyMap()
    val each = (MAX_WAITING / starts.size).coerceAtLeast(1)
    val rings = LinkedHashMap<String, Ring>()
    for (s in starts) {
      val title = TimerTexts.ringTitle(dish, s.timer, lang)
      val text = TimerTexts.ringText(s.timer, s.at, lang)
      generateSequence(s.first) { it + REPEAT_MS }.takeWhile { it < s.until }.take(each).forEach { at ->
        rings["ring|${s.timer.id}|${s.at}|$at"] = Ring(at, title, text, s.timer.id, s.timer.stepIndex)
      }
    }
    return rings
  }

  private fun schedule(id: String, ring: Ring, now: Long) {
    val content = UNMutableNotificationContent().apply {
      setTitle(ring.title)
      setBody(ring.text)
      setSound(UNNotificationSound.soundNamed("timer.wav"))
      setCategoryIdentifier(RING_CATEGORY)
      setThreadIdentifier("ring|${ring.timerId}")
      setUserInfo(mapOf(KEY_TIMER to ring.timerId, KEY_STEP to ring.stepIndex))
    }
    add(id, content, ring.at - now)
  }

  internal fun schedulePrepReady(recipeId: String, dish: String, at: Long, lang: AppLanguage) {
    val content = UNMutableNotificationContent().apply {
      setTitle(TimerTexts.prepReadyTitle(dish, lang))
      setBody(stringsFor(lang).prepReadyNotifText)
      setSound(UNNotificationSound.defaultSound)
      setCategoryIdentifier(PREP_CATEGORY)
      setUserInfo(mapOf(KEY_RECIPE to recipeId))
    }
    add("prep|$recipeId", content, at - System.currentTimeMillis())
  }

  internal fun cancelPrepReady(recipeId: String) =
    center.removePendingNotificationRequestsWithIdentifiers(listOf("prep|$recipeId"))

  private fun add(id: String, content: UNMutableNotificationContent, inMs: Long) {
    val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval((inMs / 1000.0).coerceAtLeast(0.5), repeats = false)
    center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id, content, trigger)) { error ->
      if (error != null) Log.w("TimerNotifications", "Not scheduled: ${error.localizedDescription}")
    }
  }

  private fun registerActions(lang: AppLanguage) {
    val str = stringsFor(lang)
    val ring = UNNotificationCategory.categoryWithIdentifier(
      RING_CATEGORY,
      actions = listOf(
        UNNotificationAction.actionWithIdentifier(ACTION_STOP, str.timerStopBtn, UNNotificationActionOptionNone),
        UNNotificationAction.actionWithIdentifier(ACTION_PLUS_MINUTE, str.timerPlusMinuteBtn, UNNotificationActionOptionNone)
      ),
      intentIdentifiers = emptyList<Any?>(),
      options = UNNotificationCategoryOptionNone
    )
    center.setNotificationCategories(setOf(ring))
  }

  /** Answers iOS about the notifications: which to show over the open app, and what a tap on one does. */
  internal class Delegate(
    private val context: Context,
    private val open: (KitchenViewModel.LaunchRequest) -> Unit
  ) : NSObject(), UNUserNotificationCenterDelegateProtocol {

    override fun userNotificationCenter(
      center: UNUserNotificationCenter,
      willPresentNotification: UNNotification,
      withCompletionHandler: (UNNotificationPresentationOptions) -> Unit
    ) {
      val prep = willPresentNotification.request.content.categoryIdentifier == PREP_CATEGORY
      withCompletionHandler(
        if (prep) UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList or UNNotificationPresentationOptionSound
        else UNNotificationPresentationOptionNone
      )
    }

    override fun userNotificationCenter(
      center: UNUserNotificationCenter,
      didReceiveNotificationResponse: UNNotificationResponse,
      withCompletionHandler: () -> Unit
    ) {
      val info = didReceiveNotificationResponse.notification.request.content.userInfo
      val timerId = info[KEY_TIMER] as? String
      val recipeId = info[KEY_RECIPE] as? String
      when {
        recipeId != null -> open(KitchenViewModel.LaunchRequest.OpenRecipe(recipeId))
        timerId == null -> Unit
        didReceiveNotificationResponse.actionIdentifier == ACTION_STOP ->
          return change(withCompletionHandler) { s, now -> CookingTimers.dismiss(s, timerId, now) }
        didReceiveNotificationResponse.actionIdentifier == ACTION_PLUS_MINUTE ->
          return change(withCompletionHandler) { s, now -> CookingTimers.addTime(s, timerId, 60_000L, now) }
        else -> open(KitchenViewModel.LaunchRequest.Cooking((info[KEY_STEP] as? Number)?.toInt()))
      }
      withCompletionHandler()
    }

    /** Changes the session from outside the app, and tells iOS it may suspend it only when all is written. */
    private fun change(done: () -> Unit, change: (CookingSessionState, Long) -> CookingSessionState) {
      // iOS may have started the app just for this.
      NotificationPermission.refresh {
        background {
          val store = TimerRuntime.store(context)
          store.load()
          store.mutate(change)
          store.resync()
          store.flush()
          // Answered after everything asked for above.
          center.getPendingNotificationRequestsWithCompletionHandler { onMain(done) }
        }
      }
    }
  }
}

package pl.spizarnia.app.timers

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.spizarnia.app.data.SpizarniaDatabase
import pl.spizarnia.app.domain.CookingSessionState
import pl.spizarnia.app.domain.TimerAlarms

/**
 * Foreground service while a cooking timer counts down or rings (plan §B4). It shows the silent
 * ongoing notification (dish, nearest timer, system-driven countdown), follows the session store,
 * and stops itself when nothing counts down or rings any more.
 *
 * Without the exact-alarm permission it also holds a partial wake lock until the next moment
 * something must ring (plus a margin), so its own countdown keeps running in deep sleep; the
 * inexact alarm is the backup. Ringing itself always goes through the store's effects, so a
 * service that could not start does not stop the alarm path.
 */
class CookingTimerService : Service() {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var observer: Job? = null
  private var wakeLock: PowerManager.WakeLock? = null
  private var lastStartId = 0

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    running = true
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    stopping = false
    lastStartId = startId
    val store = TimerRuntime.store(this)
    // One row; usually already in memory. A restart after process death needs it read again.
    val session = runCatching { store.load() }.getOrNull()
    val now = System.currentTimeMillis()
    // Always promote first: a startForegroundService() must be answered by startForeground().
    if (!promote(session, now)) {
      stopNow()
      return START_NOT_STICKY
    }
    if (!TimerAlarms.needsService(session, now)) {
      stopNow()
      return START_NOT_STICKY
    }
    // Afresh each time: the last one may have ended the service just before this start came.
    observer?.cancel()
    observer = scope.launch { follow() }
    return START_STICKY
  }

  private fun promote(session: CookingSessionState?, now: Long): Boolean {
    val display = TimerRuntime.display
    TimerNotifications.ensureChannels(this, display.lang)
    val notification = TimerNotifications.buildOngoing(this, session, now, display.lang, display.dish)
    wasRefused = !areNotificationsOn(this)
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ServiceCompat.startForeground(
          this,
          TimerNotifications.ONGOING_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        )
      } else {
        startForeground(TimerNotifications.ONGOING_ID, notification)
      }
      true
    } catch (_: Exception) {
      // ForegroundServiceStartNotAllowedException (Android 12+, started from the background) or a
      // missing permission: the alarm and the ring notifications still work without the service.
      false
    }
  }

  /** Re-renders on every session change (or when asked to) and wakes itself for the next ring / ring end. */
  private suspend fun follow() {
    val store = TimerRuntime.store(this)
    val db = SpizarniaDatabase.shared(this)
    combine(store.state, redraws) { session, _ -> session }.collectLatest { session ->
      // Dish name and language for the notification (also right after a restart of the process).
      TimerRuntime.display = withContext(Dispatchers.IO) { AndroidTimerEffects.display(db, session) }
      while (true) {
        val now = System.currentTimeMillis()
        if (!TimerAlarms.needsService(session, now)) {
          stopNow()
          return@collectLatest
        }
        render(session, now)
        val next = TimerAlarms.nextWakeUp(session, now) ?: return@collectLatest
        holdWakeLockUntil(next, now)
        delay((next - now).coerceAtLeast(0L) + 250L)
        // The moment came: ring notifications, next alarm (the state itself does not change).
        store.resync()
      }
    }
  }

  // Without the permission the phone shows nothing or refuses, and the refusal is caught.
  @android.annotation.SuppressLint("MissingPermission")
  private fun render(session: CookingSessionState?, now: Long) {
    val display = TimerRuntime.display
    val notification = TimerNotifications.buildOngoing(this, session, now, display.lang, display.dish)
    wasRefused = !areNotificationsOn(this)
    runCatching { NotificationManagerCompat.from(this).notify(TimerNotifications.ONGOING_ID, notification) }
  }

  private fun holdWakeLockUntil(next: Long, now: Long) {
    if (TimerAlarmScheduler.canScheduleExact(this)) {
      releaseWakeLock()
      return
    }
    val pm = getSystemService(PowerManager::class.java) ?: return
    val lock = wakeLock ?: pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Spizarnia:cookingTimer").also {
      it.setReferenceCounted(false)
      wakeLock = it
    }
    // Re-arming a non-counted lock moves its timeout: it can never outlive the next ring by much.
    runCatching { lock.acquire((next - now).coerceAtLeast(0L) + WAKE_LOCK_MARGIN_MS) }
  }

  private fun releaseWakeLock() {
    wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
  }

  private fun stopNow() {
    stopping = true
    releaseWakeLock()
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    // Not when another start is already on its way: Android wants every one of them answered.
    stopSelf(lastStartId)
  }

  override fun onDestroy() {
    running = false
    stopping = false
    releaseWakeLock()
    scope.cancel()
    super.onDestroy()
  }

  companion object {
    private const val WAKE_LOCK_MARGIN_MS = 30_000L

    @Volatile
    private var running = false

    @Volatile
    private var stopping = false

    /** The notification was last drawn while the app might not show any, so nobody saw it. */
    @Volatile
    private var wasRefused = false

    /** Counts the requests to draw the notification again although the session has not changed. */
    private val redraws = MutableStateFlow(0)

    private fun areNotificationsOn(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /**
     * Starts the service unless it already runs (it follows the store by itself). Allowed while the
     * app is on screen, from an exact alarm and from a notification action; otherwise Android 12+
     * refuses, which is fine: the alarm path rings anyway.
     *
     * One that runs is asked to draw its notification again if the cook has allowed notifications
     * since: the first timer starts before that question is answered, and Android does not bring a
     * refused notification back by itself.
     */
    fun ensureStarted(context: Context) {
      if (running && !stopping) {
        if (wasRefused && areNotificationsOn(context)) redraws.update { it + 1 }
        return
      }
      try {
        ContextCompat.startForegroundService(context, Intent(context, CookingTimerService::class.java))
      } catch (_: Exception) {
        // ForegroundServiceStartNotAllowedException / IllegalStateException: see above.
      }
    }
  }
}

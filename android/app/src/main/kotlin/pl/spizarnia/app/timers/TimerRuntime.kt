package pl.spizarnia.app.timers

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pl.spizarnia.app.data.CookingSessionStore
import pl.spizarnia.app.data.DbCookingSessionPersistence
import pl.spizarnia.app.data.SpizarniaDatabase
import pl.spizarnia.app.model.AppLanguage

/**
 * Process-wide wiring of the background timers: the single [CookingSessionStore] (with the
 * database and the Android effects) and whether the app is on screen.
 */
object TimerRuntime {
  @Volatile
  private var store: CookingSessionStore? = null

  private val _appVisible = MutableStateFlow(false)

  /** True while an activity of the app is started (on screen): the in-app alert rings, not the notification. */
  val appVisible: StateFlow<Boolean> = _appVisible.asStateFlow()

  /** Language and dish name of the last sync, for the foreground service's notification. */
  @Volatile
  var display: Display = Display(AppLanguage.UK, "")
    internal set

  data class Display(val lang: AppLanguage, val dish: String)

  fun store(context: Context): CookingSessionStore =
    store ?: synchronized(this) {
      store ?: run {
        val app = context.applicationContext
        val db = SpizarniaDatabase.shared(app)
        CookingSessionStore(
          persistence = DbCookingSessionPersistence(db),
          scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
          effects = AndroidTimerEffects(app, db)
        ).also { store = it }
      }
    }

  private var startedActivities = 0

  /** Counted, because a new activity starts before the one it replaces stops. */
  fun activityStarted(context: Context) {
    startedActivities++
    setAppVisible(context, true)
  }

  /** [isRecreated]: a rotation is not leaving, the same screen is back in a moment. */
  fun activityStopped(context: Context, isRecreated: Boolean) {
    startedActivities = (startedActivities - 1).coerceAtLeast(0)
    if (startedActivities == 0 && !isRecreated) setAppVisible(context, false)
  }

  /** The app came or went: hand the ringing over between the in-app alert and the notification. */
  fun setAppVisible(context: Context, visible: Boolean) {
    if (_appVisible.value == visible) return
    _appVisible.value = visible
    store(context).resync()
  }
}

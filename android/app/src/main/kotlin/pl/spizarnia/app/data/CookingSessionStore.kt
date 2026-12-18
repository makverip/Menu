package pl.spizarnia.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pl.spizarnia.app.domain.CookingSessionState

/** Where the session row lives (the `cooking_session` table; a fake in tests). Blocking calls. */
interface CookingSessionPersistence {
  fun load(): CookingSessionState?

  /** Writes the row; null clears it. */
  fun save(session: CookingSessionState?)
}

/** What has to follow every change: the wake-up alarm, the notifications, the foreground service. */
fun interface CookingSessionEffects {
  fun apply(session: CookingSessionState?, now: Long)
}

/** [CookingSessionPersistence] over the app database. */
class DbCookingSessionPersistence(private val db: SpizarniaDatabase) : CookingSessionPersistence {
  override fun load(): CookingSessionState? = db.loadCookingSession()

  override fun save(session: CookingSessionState?) {
    if (session == null) db.clearCookingSession() else db.saveCookingSession(session)
  }
}

/**
 * The one owner of the cooking session (plan §B4). The ViewModel, the timer notification actions,
 * the alarm receiver and the foreground service all read [state] and change it only through
 * [mutate] / [replace], with the pure [pl.spizarnia.app.domain.CookingTimers] functions.
 *
 * Every change is written to the database on [scope], one write at a time and always the newest
 * state (a slow write can never put an older one back), and then [effects] re-sync the alarm, the
 * notifications and the service. One instance per process: see `TimerRuntime.store`.
 */
class CookingSessionStore(
  private val persistence: CookingSessionPersistence,
  private val scope: CoroutineScope,
  private val clock: () -> Long = System::currentTimeMillis,
  private val effects: CookingSessionEffects = CookingSessionEffects { _, _ -> }
) {
  private val _state = MutableStateFlow<CookingSessionState?>(null)
  val state: StateFlow<CookingSessionState?> = _state.asStateFlow()

  @Volatile
  var isLoaded: Boolean = false
    private set

  private val loadLock = Any()
  private val writeMutex = Mutex()

  @Volatile
  private var lastWrite: Job? = null

  /**
   * The session, read from the database once per process (blocking: call it off the main thread).
   * Later calls just return the live state.
   */
  fun load(): CookingSessionState? {
    if (!isLoaded) {
      synchronized(loadLock) {
        if (!isLoaded) {
          val stored = runCatching { persistence.load() }.getOrNull()
          _state.compareAndSet(null, stored)
          isLoaded = true
        }
      }
    }
    return _state.value
  }

  fun current(): CookingSessionState? = _state.value

  /** A new session (or none): replaces whatever was there, timers and all. */
  fun replace(session: CookingSessionState?) {
    synchronized(loadLock) { isLoaded = true }
    _state.value = session
    write(save = true)
  }

  /**
   * Applies [change] to the current session (nothing happens without one) and persists the result
   * if it differs. Returns the new state.
   */
  fun mutate(change: (CookingSessionState, Long) -> CookingSessionState): CookingSessionState? {
    val now = clock()
    var changed = false
    val next = _state.updateAndGet { s ->
      if (s == null) {
        changed = false
        null
      } else {
        val n = change(s, now)
        changed = n != s
        n
      }
    }
    if (changed) write(save = true)
    return next
  }

  /**
   * Re-applies the effects to the current state without changing it: the app came to the
   * foreground or went away, the wake-up alarm fired, the process started again.
   */
  fun resync() = write(save = false)

  /** Suspends until every write and re-sync asked for so far has finished. */
  suspend fun flush() {
    lastWrite?.join()
  }

  private fun write(save: Boolean) {
    lastWrite = scope.launch {
      writeMutex.withLock {
        load()
        // The newest state, not the one of the call that asked: writes never go backwards.
        val latest = _state.value
        if (save) runCatching { persistence.save(latest) }
        runCatching { effects.apply(latest, clock()) }
      }
    }
  }
}

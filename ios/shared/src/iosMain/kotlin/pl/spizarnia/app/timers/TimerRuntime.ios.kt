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
import pl.spizarnia.app.domain.CookingSessionState
import pl.spizarnia.app.model.AppLanguage

/**
 * The iPhone's side of android/…/timers/TimerRuntime.kt: the one cooking session of the app. iOS does not
 * run the app in the background, so every coming ring is handed to the system in advance as a notification.
 */
object TimerRuntime {
  @Volatile
  private var store: CookingSessionStore? = null

  private val _appVisible = MutableStateFlow(false)

  /** True while the app is on screen: the in-app alert rings, not the notification. */
  val appVisible: StateFlow<Boolean> = _appVisible.asStateFlow()

  fun store(context: Context): CookingSessionStore =
    store ?: synchronized(this) {
      store ?: run {
        val db = SpizarniaDatabase.shared(context.applicationContext)
        CookingSessionStore(
          persistence = DbCookingSessionPersistence(db),
          scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
          effects = { session, now ->
            val lang = language(db)
            TimerNotifications.sync(session, now, lang, dish(db, session, lang), appVisible.value)
          }
        ).also { store = it }
      }
    }

  fun setAppVisible(context: Context, visible: Boolean) {
    if (_appVisible.value == visible) return
    _appVisible.value = visible
    store(context).resync()
  }

  internal fun language(db: SpizarniaDatabase): AppLanguage =
    runCatching { AppLanguage.fromCode(db.getSetting(SpizarniaDatabase.KEY_LANGUAGE, "uk")) }.getOrDefault(AppLanguage.UK)

  private fun dish(db: SpizarniaDatabase, session: CookingSessionState?, lang: AppLanguage): String =
    session?.let { recipeTitle(db, it.recipeId, lang) }.orEmpty()

  internal fun recipeTitle(db: SpizarniaDatabase, recipeId: String, lang: AppLanguage): String? =
    runCatching { db.loadRecipeTitle(recipeId) }.getOrNull()
      ?.let { (pl, uk) -> if (lang == AppLanguage.PL) pl.ifBlank { uk } else uk.ifBlank { pl } }
}

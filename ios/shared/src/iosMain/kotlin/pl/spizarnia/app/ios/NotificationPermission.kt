package pl.spizarnia.app.ios

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.concurrent.Volatile
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNUserNotificationCenter

/** iOS tells the state of the permission only later, so the last answer is kept and refreshed on every return to the app. */
internal object NotificationPermission {
  /** Read by a screen it is watched, so a warning goes as soon as the answer comes. */
  var granted by mutableStateOf(false)
    private set

  /** False until iOS has answered for the first time. */
  @Volatile
  var known = false
    private set

  fun refresh(done: () -> Unit = {}) {
    UNUserNotificationCenter.currentNotificationCenter().getNotificationSettingsWithCompletionHandler { settings ->
      val status = settings?.authorizationStatus
      granted = status == UNAuthorizationStatusAuthorized || status == UNAuthorizationStatusProvisional
      known = true
      onMain(done)
    }
  }

  fun request(answer: (Boolean) -> Unit) {
    UNUserNotificationCenter.currentNotificationCenter()
      .requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { ok, _ ->
        granted = ok
        known = true
        onMain { answer(ok) }
      }
  }
}

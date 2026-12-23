package pl.spizarnia.app

import android.app.Activity
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import pl.spizarnia.app.ios.NotificationPermission
import pl.spizarnia.app.timers.TimerNotifications
import pl.spizarnia.app.timers.TimerRuntime
import pl.spizarnia.app.timers.background
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.screens.SpizarniaApp
import pl.spizarnia.app.ui.theme.SpizarniaTheme
import platform.UIKit.UIViewController
import platform.UserNotifications.UNUserNotificationCenter

/** The app's one screen on iPhone; what MainActivity does on Android. */
@Suppress("FunctionName", "unused")
fun MainViewController(): UIViewController = ComposeUIViewController {
  SpizarniaTheme {
    val vm = viewModel { KitchenViewModel(Activity.applicationContext as android.app.Application) }
    LifecycleStartEffect(vm) {
      NotificationPermission.refresh()
      TimerRuntime.setAppVisible(Activity, true)
      vm.refreshMealSlot()
      vm.tidyStaleCookingSession()
      onStopOrDispose {
        TimerRuntime.setAppVisible(Activity, false)
        background { TimerRuntime.store(Activity).flush() }
      }
    }
    DisposableEffect(vm) {
      Notifications.handler = vm::handleLaunchRequest
      onDispose { Notifications.handler = null }
    }
    SpizarniaApp(vm = vm)
  }
}

/** Called once by Swift, before the first screen: a tap on a notification may be what started the app. */
@Suppress("unused")
fun startNotifications() {
  UNUserNotificationCenter.currentNotificationCenter().delegate = Notifications.delegate
  TimerNotifications.forgetOldRings()
}

private object Notifications {
  private var waiting: KitchenViewModel.LaunchRequest? = null

  var handler: ((KitchenViewModel.LaunchRequest) -> Unit)? = null
    set(value) {
      field = value
      if (value != null) waiting?.let { waiting = null; value(it) }
    }

  // iOS keeps only a weak reference to it.
  val delegate = TimerNotifications.Delegate(Activity.applicationContext) { request ->
    handler?.invoke(request) ?: run { waiting = request }
  }
}

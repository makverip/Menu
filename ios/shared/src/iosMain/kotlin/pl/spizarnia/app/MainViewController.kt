package pl.spizarnia.app

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import pl.spizarnia.app.ios.FamilyCodeLostDialog
import pl.spizarnia.app.ios.NotificationPermission
import pl.spizarnia.app.ios.prepareStorage
import pl.spizarnia.app.timers.TimerNotifications
import pl.spizarnia.app.timers.TimerRuntime
import pl.spizarnia.app.timers.background
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.screens.SpizarniaApp
import pl.spizarnia.app.ui.theme.BgPrimary
import pl.spizarnia.app.ui.theme.SpizarniaTheme
import platform.UIKit.UIViewController
import platform.UserNotifications.UNUserNotificationCenter

/** The app's one screen on iPhone; what MainActivity does on Android. */
@Suppress("FunctionName", "unused")
fun MainViewController(): UIViewController = ComposeUIViewController(
  // The app makes room for the keyboard itself (below, and in its own dialogs and sheets).
  configure = { onFocusBehavior = OnFocusBehavior.DoNothing }
) {
  SpizarniaTheme {
    val vm = viewModel { KitchenViewModel(Activity.applicationContext as android.app.Application) }
    LifecycleStartEffect(vm) {
      NotificationPermission.refresh { TimerRuntime.store(Activity).resync() }
      TimerRuntime.setAppVisible(Activity, true)
      vm.refreshMealSlot()
      vm.tidyStaleCookingSession()
      onStopOrDispose {
        TimerRuntime.setAppVisible(Activity, false)
        background { TimerRuntime.store(Activity).flush() }
        // iOS stops the app within a second or two: keep it going until the family has the last change.
        vm.sendFamilyChangesNow()?.let { sending -> background { sending.join() } }
      }
    }
    DisposableEffect(vm) {
      Notifications.handler = vm::handleLaunchRequest
      onDispose { Notifications.handler = null }
    }
    // An iPhone's keyboard has no key that hides it (the number one has not even "return"), so the screen
    // ends above the keyboard, and scrolling or touching an empty place closes it.
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime
    val typing by remember(keyboard, density) { derivedStateOf { keyboard.getBottom(density) > 0 } }
    Box(Modifier.fillMaxSize().background(BgPrimary).closesKeyboard(LocalFocusManager.current).imePadding()) {
      SpizarniaApp(vm = vm, showBottomBars = !typing)
    }
    FamilyCodeLostDialog(vm)
  }
}

private fun Modifier.closesKeyboard(focus: FocusManager): Modifier =
  nestedScroll(object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
      if (source == NestedScrollSource.UserInput && available.y != 0f) focus.clearFocus()
      return Offset.Zero
    }
  }).pointerInput(focus) { detectTapGestures { focus.clearFocus() } }

/** Called once by Swift, before the first screen: a tap on a notification may be what started the app. */
@Suppress("unused")
fun startNotifications() {
  prepareStorage()
  UNUserNotificationCenter.currentNotificationCenter().delegate = Notifications.delegate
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

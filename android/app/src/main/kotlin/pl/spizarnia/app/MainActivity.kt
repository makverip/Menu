package pl.spizarnia.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import pl.spizarnia.app.reminders.EXTRA_OPEN_CHECKUP
import pl.spizarnia.app.reminders.EXTRA_OPEN_PROMOS
import pl.spizarnia.app.reminders.EXTRA_PROMOS_STORE_ID
import pl.spizarnia.app.timers.TimerNotifications
import pl.spizarnia.app.timers.TimerRuntime
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.screens.SpizarniaApp
import pl.spizarnia.app.ui.theme.SpizarniaTheme

class MainActivity : ComponentActivity() {
  /** The same instance SpizarniaApp gets from viewModel() (same owner, same key). */
  private val vm: KitchenViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    // The launch theme was only for the splash screen, which the system draws before this runs.
    setTheme(R.style.Theme_Spizarnia)
    super.onCreate(savedInstanceState)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      // Our first frame (LoadingScreen) is the same picture, so the splash screen just goes: the
      // system's own exit animation would fade and move the jar first.
      splashScreen.setOnExitAnimationListener { it.remove() }
    }
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
    )
    setContent {
      SpizarniaTheme {
        SpizarniaApp(vm = vm)
      }
    }
    // A notification tap that launched the app; not again after a rotation or from Recents.
    val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
    if (savedInstanceState == null && !fromHistory) handleLaunchIntent(intent)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleLaunchIntent(intent)
  }

  override fun onStart() {
    super.onStart()
    // The in-app alert takes over the ringing from the notifications (one sound at a time).
    TimerRuntime.activityStarted(this)
    // Back in the afternoon: the morning's "for breakfast" lead-in must not linger.
    vm.refreshMealSlot()
    // Back the next morning: yesterday's finished session must not be what greets the cook.
    vm.tidyStaleCookingSession()
  }

  override fun onStop() {
    // A rotation is not leaving: no notification blip while the activity is recreated.
    TimerRuntime.activityStopped(this, isRecreated = isChangingConfigurations)
    super.onStop()
  }

  private fun handleLaunchIntent(intent: Intent?) {
    val receipts = intent?.let { IntentCompat.getParcelableArrayListExtra(it, ReceiptShareActivity.EXTRA_RECEIPTS, Uri::class.java) }
      // Any app can start this screen, so the addresses are checked here too.
      ?.filter { ReceiptShareActivity.isFromAnotherApp(it, packageName) }
    if (!receipts.isNullOrEmpty()) {
      vm.handleLaunchRequest(KitchenViewModel.LaunchRequest.Receipts(receipts))
      return
    }
    if (intent?.getBooleanExtra(EXTRA_OPEN_CHECKUP, false) == true) {
      vm.handleLaunchRequest(KitchenViewModel.LaunchRequest.PantryCheckup)
      return
    }
    if (intent?.getBooleanExtra(EXTRA_OPEN_PROMOS, false) == true) {
      vm.handleLaunchRequest(KitchenViewModel.LaunchRequest.Promos(intent.getStringExtra(EXTRA_PROMOS_STORE_ID)))
      return
    }
    when (intent?.getStringExtra(TimerNotifications.EXTRA_OPEN)) {
      TimerNotifications.OPEN_COOKING -> {
        val step = intent.getIntExtra(TimerNotifications.EXTRA_STEP_INDEX, -1)
        vm.handleLaunchRequest(KitchenViewModel.LaunchRequest.Cooking(step.takeIf { it >= 0 }))
      }
      TimerNotifications.OPEN_RECIPE -> {
        val id = intent.getStringExtra(TimerNotifications.EXTRA_RECIPE_ID) ?: return
        vm.handleLaunchRequest(KitchenViewModel.LaunchRequest.OpenRecipe(id))
      }
    }
  }
}

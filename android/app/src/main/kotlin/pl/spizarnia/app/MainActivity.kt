package pl.spizarnia.app

import android.graphics.Color
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import pl.spizarnia.app.reminders.EXTRA_OPEN_CHECKUP
import pl.spizarnia.app.ui.screens.SpizarniaApp
import pl.spizarnia.app.ui.theme.SpizarniaTheme

class MainActivity : ComponentActivity() {

  /** Set when a pantry notification opened the app; the screen consumes it once. */
  private var openCheckupRequested by mutableStateOf(false)

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    if (intent.getBooleanExtra(EXTRA_OPEN_CHECKUP, false)) openCheckupRequested = true
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    openCheckupRequested = intent?.getBooleanExtra(EXTRA_OPEN_CHECKUP, false) == true
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
    )
    setContent {
      SpizarniaTheme {
        SpizarniaApp(
          openCheckupRequested = openCheckupRequested,
          onCheckupRequestHandled = { openCheckupRequested = false }
        )
      }
    }
  }
}

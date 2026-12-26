package pl.spizarnia.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Nobody reads a question and answers it this fast: the system refused by itself, without asking. */
private const val NOT_ASKED_MS = 400L

/**
 * Asks for the camera. After it was refused for good the system no longer shows its question, so a
 * press of the button opens the app's page in the settings instead of doing nothing.
 */
@Composable
internal fun rememberCameraRequest(onAnswer: (Boolean) -> Unit): (openSettings: Boolean) -> Unit {
  val context = LocalContext.current
  val answer by rememberUpdatedState(onAnswer)
  var askedAt by remember { mutableStateOf<Long?>(null) }
  val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    val asked = askedAt
    askedAt = null
    if (!granted && asked != null && System.currentTimeMillis() - asked < NOT_ASKED_MS) openAppSettings(context)
    answer(granted)
  }
  return { openSettings ->
    askedAt = if (openSettings) System.currentTimeMillis() else null
    launcher.launch(Manifest.permission.CAMERA)
  }
}

internal fun openAppSettings(context: Context) {
  val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  runCatching { context.startActivity(intent) }
}

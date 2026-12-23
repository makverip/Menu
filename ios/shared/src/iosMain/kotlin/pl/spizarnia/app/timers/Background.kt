package pl.spizarnia.app.timers

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import pl.spizarnia.app.ios.onMain
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskInvalid

private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Finishes [work] even if the cook leaves the app meanwhile (iOS gives it some seconds). */
internal fun background(work: suspend () -> Unit) = onMain {
  val app = UIApplication.sharedApplication
  var task = UIBackgroundTaskInvalid
  fun end() {
    if (task == UIBackgroundTaskInvalid) return
    app.endBackgroundTask(task)
    task = UIBackgroundTaskInvalid
  }
  task = app.beginBackgroundTaskWithExpirationHandler { end() }
  scope.launch {
    try {
      work()
    } finally {
      onMain { end() }
    }
  }
}

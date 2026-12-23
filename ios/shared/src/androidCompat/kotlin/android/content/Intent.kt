@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package android.content

import android.net.Uri
import android.provider.Settings
import pl.spizarnia.app.ios.present
import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UIKit.UIApplicationOpenSettingsURLString

/** What the app asks iOS to do: share a text, open a link or its own page in Settings. */
class Intent(var action: String? = null, var data: Uri? = null) {
  var type: String? = null
  private val extras = HashMap<String, Any?>()

  fun putExtra(name: String, value: Any?): Intent = apply { extras[name] = value }
  fun getStringExtra(name: String): String? = extras[name] as? String
  fun addFlags(flags: Int): Intent = this
  fun setAction(action: String): Intent = apply { this.action = action }

  internal fun start() {
    when (action) {
      ACTION_CHOOSER -> (extras[EXTRA_INTENT] as Intent).start()
      ACTION_SEND -> present(UIActivityViewController(listOf(getStringExtra(EXTRA_TEXT).orEmpty()), null))
      ACTION_VIEW -> open(data.toString())
      Settings.ACTION_APP_NOTIFICATION_SETTINGS -> open(UIApplicationOpenNotificationSettingsURLString)
      Settings.ACTION_APPLICATION_DETAILS_SETTINGS -> open(UIApplicationOpenSettingsURLString)
      else -> throw ActivityNotFoundException("Nothing on iOS answers $action")
    }
  }

  private fun open(url: String) {
    val target = NSURL.URLWithString(url) ?: throw ActivityNotFoundException(url)
    UIApplication.sharedApplication.openURL(target, emptyMap<Any?, Any>(), null)
  }

  companion object {
    const val ACTION_SEND = "android.intent.action.SEND"
    const val ACTION_VIEW = "android.intent.action.VIEW"
    const val EXTRA_TEXT = "android.intent.extra.TEXT"
    const val EXTRA_SUBJECT = "android.intent.extra.SUBJECT"
    const val FLAG_ACTIVITY_NEW_TASK = 0x10000000
    private const val ACTION_CHOOSER = "android.intent.action.CHOOSER"
    private const val EXTRA_INTENT = "android.intent.extra.INTENT"

    fun createChooser(target: Intent, title: CharSequence?): Intent = Intent(ACTION_CHOOSER).putExtra(EXTRA_INTENT, target)
  }
}

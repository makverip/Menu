package android.app

import android.content.Context
import android.view.Window

class Application internal constructor() : Context() {
  override val applicationContext: Context get() = this
}

/** The one screen of the app. */
object Activity : Context() {
  val window = Window
}

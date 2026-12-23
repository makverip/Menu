package android.view

import android.content.Context
import platform.UIKit.UIApplication

object Window {
  fun addFlags(flags: Int) = keepScreenOn(flags, true)
  fun clearFlags(flags: Int) = keepScreenOn(flags, false)

  private fun keepScreenOn(flags: Int, on: Boolean) {
    if (flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0) UIApplication.sharedApplication.idleTimerDisabled = on
  }
}

object WindowManager {
  object LayoutParams {
    const val FLAG_KEEP_SCREEN_ON = 0x80
  }
}

class View internal constructor(val context: Context)

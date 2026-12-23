package android.os

import platform.AudioToolbox.AudioServicesPlaySystemSound
import platform.AudioToolbox.kSystemSoundID_Vibrate
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTimer

object SystemClock {
  fun elapsedRealtime(): Long = (NSProcessInfo.processInfo.systemUptime * 1000).toLong()
  fun uptimeMillis(): Long = elapsedRealtime()
}

/** The app follows its Android 16 paths: notifications are asked for before they are used. */
object Build {
  object VERSION {
    const val SDK_INT = 36
  }

  object VERSION_CODES {
    const val P = 28
    const val S = 31
    const val TIRAMISU = 33
    const val UPSIDE_DOWN_CAKE = 34
  }
}

object VibratorManager {
  val defaultVibrator: Vibrator get() = Vibrator()
}

class VibrationEffect private constructor(internal val periodMs: Long, internal val repeats: Boolean) {
  companion object {
    fun createWaveform(timings: LongArray, repeat: Int) = VibrationEffect(timings.sum(), repeat >= 0)
  }
}

/** iOS has one kind of vibration for alarms; a repeating pattern becomes a repeating vibration. */
class Vibrator {
  private var timer: NSTimer? = null

  fun hasVibrator() = true

  fun vibrate(effect: VibrationEffect) {
    cancel()
    AudioServicesPlaySystemSound(kSystemSoundID_Vibrate)
    if (effect.repeats) {
      timer = NSTimer.scheduledTimerWithTimeInterval(effect.periodMs / 1000.0, true) { AudioServicesPlaySystemSound(kSystemSoundID_Vibrate) }
    }
  }

  fun cancel() {
    timer?.invalidate()
    timer = null
  }
}

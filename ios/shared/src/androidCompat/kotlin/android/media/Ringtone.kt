@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package android.media

import android.content.Context
import android.net.Uri
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionCategoryOptionDuckOthers
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.setActive
import platform.Foundation.NSBundle

class AudioAttributes private constructor() {
  class Builder {
    fun setUsage(usage: Int) = this
    fun setContentType(type: Int) = this
    fun build() = AudioAttributes()
  }

  companion object {
    const val USAGE_ALARM = 4
    const val CONTENT_TYPE_SONIFICATION = 4
  }
}

object RingtoneManager {
  const val TYPE_NOTIFICATION = 2
  const val TYPE_ALARM = 4

  fun getDefaultUri(type: Int): Uri? = Uri.parse("sound:timer")
  fun getRingtone(context: Context, uri: Uri): Ringtone? = Ringtone()
}

/** The timer's sound (ios/app/Resources/timer.wav); it is heard with the ring switch off too, as an alarm must be. */
class Ringtone internal constructor() {
  var audioAttributes: AudioAttributes? = null
  var isLooping = false
  private var player: AVAudioPlayer? = null

  fun play() {
    val url = NSBundle.mainBundle.URLForResource("timer", "wav") ?: return
    AVAudioSession.sharedInstance().apply {
      setCategory(AVAudioSessionCategoryPlayback, AVAudioSessionCategoryOptionDuckOthers, null)
      setActive(true, null)
    }
    player = AVAudioPlayer(url, null).apply {
      numberOfLoops = if (isLooping) -1 else 0
      play()
    }
  }

  fun stop() {
    player?.stop()
    player = null
    AVAudioSession.sharedInstance().setActive(false, AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, null)
  }
}

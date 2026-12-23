@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package pl.spizarnia.app.ios

import platform.Foundation.NSData
import platform.Foundation.NSThread
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** A loaded model: one row of numbers in, one row out (as raw little-endian floats). Null when it fails. */
interface TensorModel {
  fun run(input: NSData): NSData?
}

/** What only Swift can give to the Kotlin code; set by the Swift side before the first screen. */
object IosPlatform {
  /** Opens a TensorFlow Lite model from its bytes, for this many threads. */
  var openModel: ((NSData, Int) -> TensorModel?)? = null
}

internal fun onMain(block: () -> Unit) {
  if (NSThread.isMainThread) block() else dispatch_async(dispatch_get_main_queue(), block)
}

/** Shows an iOS screen (photo picker, camera, share sheet) over whatever is open now. */
internal fun present(screen: UIViewController) = onMain {
  val window = UIApplication.sharedApplication.connectedScenes
    .filterIsInstance<UIWindowScene>()
    .flatMap { it.windows }
    .filterIsInstance<UIWindow>()
    .let { all -> all.firstOrNull { it.isKeyWindow() } ?: all.firstOrNull() }
  var top = window?.rootViewController
  while (true) top = top?.presentedViewController ?: break
  top?.presentViewController(screen, animated = true, completion = null)
}

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package androidx.camera.core

import kotlin.concurrent.AtomicInt
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFRetain
import platform.CoreMedia.CMSampleBufferRef

annotation class ExperimentalGetImage

/** One frame of the camera's video, kept until [close]. */
class ImageProxy internal constructor(buffer: CMSampleBufferRef, private val onClose: () -> Unit) {
  private val closed = AtomicInt(0)

  init {
    CFRetain(buffer)
  }

  val image: CMSampleBufferRef? = buffer
  val imageInfo = ImageInfo(0)

  fun close() {
    if (!closed.compareAndSet(0, 1)) return
    CFRelease(image)
    onClose()
  }
}

class ImageInfo(val rotationDegrees: Int)

object ImageAnalysis {
  fun interface Analyzer {
    fun analyze(image: ImageProxy)
  }
}

/** Takes one photo with the running camera; made by the camera view (ios/…/CameraPreview.kt). */
class ImageCapture internal constructor(internal val take: ((android.graphics.Bitmap?) -> Unit) -> Unit)

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.google.mlkit.vision.common

import android.graphics.Bitmap
import java.io.IOException
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreGraphics.CGImageRelease
import platform.CoreMedia.CMSampleBufferRef
import platform.Foundation.NSError
import platform.Vision.VNImageRequestHandler
import platform.Vision.VNRequest

/** A picture for the recognisers: Apple's Vision does on iOS what ML Kit does on Android. */
class InputImage private constructor(private val bitmap: Bitmap?, private val frame: CMSampleBufferRef?) {
  val width: Int get() = bitmap?.width ?: 0
  val height: Int get() = bitmap?.height ?: 0

  internal fun perform(request: VNRequest) = memScoped {
    val picture = bitmap?.toCGImage()
    try {
      val handler = if (picture != null) {
        VNImageRequestHandler(picture, emptyMap<Any?, Any>())
      } else {
        VNImageRequestHandler(frame, emptyMap<Any?, Any>())
      }
      val error = alloc<ObjCObjectVar<NSError?>>()
      if (!handler.performRequests(listOf(request), error.ptr)) {
        throw IOException(error.value?.localizedDescription ?: "Vision failed")
      }
    } finally {
      if (picture != null) CGImageRelease(picture)
    }
  }

  companion object {
    fun fromBitmap(bitmap: Bitmap, rotationDegrees: Int) = InputImage(bitmap, null)
    fun fromMediaImage(frame: CMSampleBufferRef, rotationDegrees: Int) = InputImage(null, frame)
  }
}

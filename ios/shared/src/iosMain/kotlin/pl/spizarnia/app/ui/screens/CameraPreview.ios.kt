@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package pl.spizarnia.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.toBitmap
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageProxy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import kotlin.concurrent.AtomicInt
import kotlin.concurrent.Volatile
import pl.spizarnia.app.ios.onMain
import pl.spizarnia.app.ui.ScannerMode
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureOutput
import platform.AVFoundation.AVCapturePhoto
import platform.AVFoundation.AVCapturePhotoCaptureDelegateProtocol
import platform.AVFoundation.AVCapturePhotoOutput
import platform.AVFoundation.AVCapturePhotoSettings
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureSessionPresetHigh
import platform.AVFoundation.AVCaptureSessionPresetPhoto
import platform.AVFoundation.AVCaptureVideoDataOutput
import platform.AVFoundation.AVCaptureVideoDataOutputSampleBufferDelegateProtocol
import platform.AVFoundation.AVCaptureVideoOrientationPortrait
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.fileDataRepresentation
import platform.CoreGraphics.CGRectMake
import platform.CoreMedia.CMSampleBufferRef
import platform.Foundation.NSError
import platform.QuartzCore.CATransaction
import platform.UIKit.UIImage
import platform.UIKit.UIView
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_create

/** The iPhone's side of android/…/ui/screens/CameraPreview.kt: the live picture of the back camera. */
@Composable
internal fun CameraPreview(
  mode: ScannerMode,
  imageCaptureRef: MutableState<ImageCapture?>?,
  liveBarcodeAnalyzer: ImageAnalysis.Analyzer?,
  modifier: Modifier
) {
  val camera = remember(mode, liveBarcodeAnalyzer != null) { BackCamera(photos = imageCaptureRef != null, analyzer = liveBarcodeAnalyzer) }
  DisposableEffect(camera) {
    camera.start()
    imageCaptureRef?.value = camera.capture
    onDispose {
      imageCaptureRef?.value = null
      camera.stop()
    }
  }
  UIKitView(factory = { PreviewView(camera.session) }, modifier = modifier)
}

/** Takes a photo. [onResult] gets null when there is none, and is called on the main thread. */
internal fun captureBitmapFromCamera(context: Context, imageCapture: ImageCapture?, onResult: (Bitmap?) -> Unit) {
  if (imageCapture == null) onResult(null) else imageCapture.take(onResult)
}

private class PreviewView(session: AVCaptureSession) : UIView(CGRectMake(0.0, 0.0, 0.0, 0.0)) {
  private val picture = AVCaptureVideoPreviewLayer(session = session).apply { videoGravity = AVLayerVideoGravityResizeAspectFill }

  init {
    layer.addSublayer(picture)
  }

  override fun layoutSubviews() {
    super.layoutSubviews()
    CATransaction.begin()
    CATransaction.setDisableActions(true)
    picture.setFrame(bounds)
    CATransaction.commit()
  }
}

private class BackCamera(photos: Boolean, analyzer: ImageAnalysis.Analyzer?) {
  val session = AVCaptureSession()
  private val control = dispatch_queue_create("pl.spizarnia.camera", null)
  private val frames = dispatch_queue_create("pl.spizarnia.camera.frames", null)
  private val photoOutput = AVCapturePhotoOutput()
  private var photoDelegate: NSObject? = null

  val capture: ImageCapture? = if (photos) ImageCapture(::takePhoto) else null

  private val frameDelegate = analyzer?.let { FrameDelegate(it) }

  init {
    session.beginConfiguration()
    session.sessionPreset = if (photos) AVCaptureSessionPresetPhoto else AVCaptureSessionPresetHigh
    AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo)
      ?.let { AVCaptureDeviceInput.deviceInputWithDevice(it, null) }
      ?.let { if (session.canAddInput(it)) session.addInput(it) }
    if (photos && session.canAddOutput(photoOutput)) session.addOutput(photoOutput)
    if (frameDelegate != null) {
      val video = AVCaptureVideoDataOutput().apply {
        alwaysDiscardsLateVideoFrames = true
        setSampleBufferDelegate(frameDelegate, frames)
      }
      if (session.canAddOutput(video)) session.addOutput(video)
      video.connectionWithMediaType(AVMediaTypeVideo)?.let { if (it.supportsVideoOrientation) it.videoOrientation = AVCaptureVideoOrientationPortrait }
    }
    session.commitConfiguration()
  }

  // Starting and stopping blocks for a moment, so it stays off the main thread.
  fun start() = dispatch_async(control) { session.startRunning() }
  fun stop() = dispatch_async(control) { session.stopRunning() }

  private fun takePhoto(onResult: (Bitmap?) -> Unit) {
    // Not started yet, or taken by a call: iOS answers a photo asked for now by closing the app.
    val connection = photoOutput.connectionWithMediaType(AVMediaTypeVideo) ?: return onResult(null)
    if (!session.running || !connection.active || !connection.enabled || photoDelegate != null) return onResult(null)
    val answer = object : NSObject(), AVCapturePhotoCaptureDelegateProtocol {
      override fun captureOutput(output: AVCapturePhotoOutput, didFinishProcessingPhoto: AVCapturePhoto, error: NSError?) {
        val photo = didFinishProcessingPhoto.fileDataRepresentation()?.let { UIImage(data = it) }?.toBitmap(MAX_PHOTO_SIDE)
        onMain {
          photoDelegate = null
          onResult(photo)
        }
      }
    }
    photoDelegate = answer
    photoOutput.capturePhotoWithSettings(AVCapturePhotoSettings.photoSettings(), answer)
  }

  private companion object {
    const val MAX_PHOTO_SIDE = 3000
  }
}

/** Passes a frame on only when the reader is done with the one before. */
private class FrameDelegate(private val analyzer: ImageAnalysis.Analyzer) : NSObject(), AVCaptureVideoDataOutputSampleBufferDelegateProtocol {
  private val busy = AtomicInt(0)

  override fun captureOutput(output: AVCaptureOutput, didOutputSampleBuffer: CMSampleBufferRef?, fromConnection: AVCaptureConnection) {
    val frame = didOutputSampleBuffer ?: return
    if (busy.compareAndSet(0, 1)) analyzer.analyze(ImageProxy(frame) { busy.value = 0 })
  }
}

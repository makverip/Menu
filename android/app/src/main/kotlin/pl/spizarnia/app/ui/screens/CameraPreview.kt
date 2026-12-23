package pl.spizarnia.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import pl.spizarnia.app.scanner.BitmapLoader
import pl.spizarnia.app.ui.ScannerMode

/**
 * The live picture of the back camera. The one part of the scanner that is not shared with the iPhone
 * app: its twin is ios/shared/src/iosMain/kotlin/pl/spizarnia/app/ui/screens/CameraPreview.kt.
 */
@Composable
internal fun CameraPreview(
  mode: ScannerMode,
  imageCaptureRef: MutableState<ImageCapture?>?,
  liveBarcodeAnalyzer: ImageAnalysis.Analyzer?,
  modifier: Modifier
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val previewView = remember {
    PreviewView(context).apply {
      implementationMode = PreviewView.ImplementationMode.COMPATIBLE
      scaleType = PreviewView.ScaleType.FILL_CENTER
    }
  }

  DisposableEffect(lifecycleOwner, mode, liveBarcodeAnalyzer != null) {
    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
    val analysisExecutor = Executors.newSingleThreadExecutor()
    var boundProvider: ProcessCameraProvider? = null

    val listener = Runnable {
      val provider = runCatching { cameraProviderFuture.get() }.getOrNull() ?: return@Runnable
      boundProvider = provider
      val preview = Preview.Builder().build().also {
        it.surfaceProvider = previewView.surfaceProvider
      }

      val useCases = mutableListOf<androidx.camera.core.UseCase>(preview)

      if (imageCaptureRef != null) {
        val capture = ImageCapture.Builder()
          .setCaptureMode(
            if (mode == ScannerMode.RECEIPT) ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
            else ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
          )
          .build()
        imageCaptureRef.value = capture
        useCases.add(capture)
      }

      if (liveBarcodeAnalyzer != null) {
        val analysis = ImageAnalysis.Builder()
          .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
          .build()
          .also { it.setAnalyzer(analysisExecutor, liveBarcodeAnalyzer) }
        useCases.add(analysis)
      }

      runCatching {
        provider.unbindAll()
        provider.bindToLifecycle(
          lifecycleOwner,
          CameraSelector.DEFAULT_BACK_CAMERA,
          *useCases.toTypedArray()
        )
      }
    }

    cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))

    onDispose {
      imageCaptureRef?.value = null
      runCatching { boundProvider?.unbindAll() }
      analysisExecutor.shutdown()
    }
  }

  AndroidView(
    factory = { previewView },
    modifier = modifier
  )
}

internal fun captureBitmapFromCamera(
  context: Context,
  imageCapture: ImageCapture?,
  onBitmap: (Bitmap) -> Unit
) {
  val cap = imageCapture ?: return
  cap.takePicture(
    ContextCompat.getMainExecutor(context),
    object : ImageCapture.OnImageCapturedCallback() {
      override fun onCaptureSuccess(image: ImageProxy) {
        val bmp = try {
          val raw = runCatching { image.toBitmap() }.getOrNull()
          val rot = image.imageInfo.rotationDegrees
          if (raw != null) BitmapLoader.rotateBitmapIfNeeded(raw, rot) else null
        } finally {
          image.close()
        }
        if (bmp != null) {
          onBitmap(bmp)
        }
      }

      override fun onError(exception: ImageCaptureException) {
        // Handled silently; user can retry or pick from gallery
      }
    }
  )
}

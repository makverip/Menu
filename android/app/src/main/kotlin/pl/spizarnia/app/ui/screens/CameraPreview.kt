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
import androidx.compose.ui.platform.LocalConfiguration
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

  // The activity stays when the phone is turned, and a photo is upright only for the way the camera was started.
  val orientation = LocalConfiguration.current.orientation

  DisposableEffect(lifecycleOwner, mode, liveBarcodeAnalyzer != null, orientation) {
    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
    val analysisExecutor = Executors.newSingleThreadExecutor()
    var boundProvider: ProcessCameraProvider? = null
    var isGone = false

    val listener = Runnable {
      // The camera took so long that the user has left: turned on now, nobody would turn it off.
      if (isGone) return@Runnable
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
      isGone = true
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

/** Turning a full-size picture upright takes a moment, so it is not done on the main thread. */
private val shotExecutor = Executors.newSingleThreadExecutor { work -> Thread(work, "camera-shot").apply { isDaemon = true } }

/** Takes a photo. [onResult] gets null when there is none, and is called on the main thread. */
internal fun captureBitmapFromCamera(
  context: Context,
  imageCapture: ImageCapture?,
  onResult: (Bitmap?) -> Unit
) {
  val cap = imageCapture ?: return onResult(null)
  val main = ContextCompat.getMainExecutor(context)
  cap.takePicture(
    shotExecutor,
    object : ImageCapture.OnImageCapturedCallback() {
      override fun onCaptureSuccess(image: ImageProxy) {
        val bmp = try {
          val raw = runCatching { image.toBitmap() }.getOrNull()
          val rot = image.imageInfo.rotationDegrees
          raw?.let { runCatching { BitmapLoader.rotateBitmapIfNeeded(it, rot) }.getOrNull() }
        } finally {
          image.close()
        }
        main.execute { onResult(bmp) }
      }

      override fun onError(exception: ImageCaptureException) {
        main.execute { onResult(null) }
      }
    }
  )
}

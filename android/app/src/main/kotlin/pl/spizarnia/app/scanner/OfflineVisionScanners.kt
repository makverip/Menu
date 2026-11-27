package pl.spizarnia.app.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.CanonicalIngredient

data class ProducePrediction(
  val ingredient: CanonicalIngredient,
  val confidence: Float
)

data class ProduceClassificationResult(
  val top3: List<ProducePrediction>,
  val inferenceTimeMs: Long
)

object BitmapLoader {

  suspend fun decodeOrientedBitmap(
    context: Context,
    uri: Uri,
    maxDimPx: Int = 1920
  ): Bitmap? = withContext(Dispatchers.IO) {
    val rawBytes = runCatching {
      context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }.getOrNull() ?: return@withContext null
    if (rawBytes.size < 128) return@withContext null

    val exifOrientation = runCatching {
      ExifInterface(rawBytes.inputStream()).getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL
      )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

    var sample = 1
    while (bounds.outWidth / sample > maxDimPx || bounds.outHeight / sample > maxDimPx) {
      sample *= 2
    }

    val decoded = BitmapFactory.decodeByteArray(
      rawBytes,
      0,
      rawBytes.size,
      BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
    ) ?: return@withContext null

    applyExifOrientation(decoded, exifOrientation)
  }

  fun rotateBitmapIfNeeded(bitmap: Bitmap, rotationDegrees: Int): Bitmap {
    if (rotationDegrees % 360 == 0) return bitmap
    val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
  }

  private fun applyExifOrientation(bmp: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
      ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
      ExifInterface.ORIENTATION_TRANSPOSE -> {
        matrix.postRotate(90f)
        matrix.preScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_TRANSVERSE -> {
        matrix.postRotate(270f)
        matrix.preScale(-1f, 1f)
      }
      else -> return bmp
    }
    return runCatching {
      Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
    }.getOrDefault(bmp)
  }
}

class OfflineBarcodeScanner {

  private val options = BarcodeScannerOptions.Builder()
    .setBarcodeFormats(
      Barcode.FORMAT_EAN_13,
      Barcode.FORMAT_EAN_8,
      Barcode.FORMAT_UPC_A,
      Barcode.FORMAT_UPC_E
    )
    .build()

  private val scanner by lazy { BarcodeScanning.getClient(options) }

  suspend fun scanBitmap(bitmap: Bitmap): String? = withContext(Dispatchers.Default) {
    val image = InputImage.fromBitmap(bitmap, 0)
    val barcodes = runCatching { scanner.process(image).await() }.getOrDefault(emptyList())
    barcodes.firstNotNullOfOrNull { bc ->
      bc.rawValue?.filter { it.isDigit() }?.takeIf { it.length in 8..14 }
    }
  }

  @OptIn(ExperimentalGetImage::class)
  fun createLiveAnalyzer(onDetected: (String) -> Unit): ImageAnalysis.Analyzer {
    return ImageAnalysis.Analyzer { imageProxy: ImageProxy ->
      val mediaImage = imageProxy.image
      if (mediaImage == null) {
        imageProxy.close()
        return@Analyzer
      }
      val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
      scanner.process(inputImage)
        .addOnSuccessListener { barcodes ->
          val code = barcodes.firstNotNullOfOrNull { bc ->
            bc.rawValue?.filter { it.isDigit() }?.takeIf { it.length in 8..14 }
          }
          if (code != null) {
            onDetected(code)
          }
        }
        .addOnCompleteListener {
          imageProxy.close()
        }
    }
  }

  fun close() {
    runCatching { scanner.close() }
  }
}

class OfflineReceiptOcrEngine {

  private val recognizer by lazy {
    TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
  }

  fun close() {
    runCatching { recognizer.close() }
  }

  suspend fun recognizeReceiptText(bitmap: Bitmap): String = withContext(Dispatchers.Default) {
    val inputImage = InputImage.fromBitmap(bitmap, 0)
    val visionText = recognizer.process(inputImage).await()
    reconstructSpatialRows(visionText)
  }

  /**
   * Reconstructs horizontal physical receipt lines from ML Kit TextBlocks so left-aligned
   * product names and right-aligned "qty * price = total VAT" columns stay on the same row.
   */
  private fun reconstructSpatialRows(visionText: Text): String {
    data class PositionedLine(
      val text: String,
      val left: Int,
      val centerY: Float,
      val height: Float
    )

    val allLines = ArrayList<PositionedLine>()
    for (block in visionText.textBlocks) {
      for (line in block.lines) {
        val t = line.text.trim()
        if (t.isEmpty()) continue
        val box = line.boundingBox
        if (box != null && box.height() > 0) {
          allLines.add(
            PositionedLine(
              text = t,
              left = box.left,
              centerY = (box.top + box.bottom) * 0.5f,
              height = box.height().toFloat()
            )
          )
        } else {
          allLines.add(PositionedLine(text = t, left = 0, centerY = Float.MAX_VALUE, height = 24f))
        }
      }
    }

    if (allLines.isEmpty()) return visionText.text

    allLines.sortBy { it.centerY }

    val rows = ArrayList<MutableList<PositionedLine>>()
    for (pl in allLines) {
      if (pl.centerY == Float.MAX_VALUE || rows.isEmpty()) {
        rows.add(mutableListOf(pl))
        continue
      }
      val currentRow = rows.last()
      val avgY = currentRow.map { it.centerY }.average().toFloat()
      val avgH = currentRow.map { it.height }.average().toFloat().coerceAtLeast(12f)
      if (abs(pl.centerY - avgY) <= avgH * 0.55f) {
        currentRow.add(pl)
      } else {
        rows.add(mutableListOf(pl))
      }
    }

    return rows.joinToString("\n") { row ->
      row.sortedBy { it.left }.joinToString("   ") { it.text }
    }
  }
}

/**
 * Offline LiteRT (formerly TensorFlow Lite, Apache 2.0) int8 classifier fine-tuned on
 * 55+ everyday fruits, vegetables, and fresh grocery items bought in Poland.
 */
class LiteRtProduceClassifier(private val context: Context) {

  private val json = Json { ignoreUnknownKeys = true }
  private val lock = Any()
  private var interpreter: Interpreter? = null
  private var classIds: List<String> = emptyList()

  private fun ensureLoaded(): Pair<Interpreter, List<String>>? = synchronized(lock) {
    val existing = interpreter
    if (existing != null && classIds.isNotEmpty()) {
      return existing to classIds
    }

    return runCatching {
      val labelsText = context.assets.open(LABELS_ASSET_PATH).bufferedReader().use { it.readText() }
      val labelsObj = json.parseToJsonElement(labelsText).jsonObject
      val parsedClasses = labelsObj["classes"]?.jsonArray
        ?.map { it.jsonPrimitive.content }
        .orEmpty()
      if (parsedClasses.isEmpty()) return@runCatching null

      val modelBytes = context.assets.open(MODEL_ASSET_PATH).use { it.readBytes() }
      val modelBuffer = ByteBuffer.allocateDirect(modelBytes.size).order(ByteOrder.nativeOrder())
      modelBuffer.put(modelBytes)
      modelBuffer.rewind()

      val opts = Interpreter.Options().apply {
        setNumThreads(4)
      }
      val interp = Interpreter(modelBuffer, opts)
      interpreter = interp
      classIds = parsedClasses
      interp to parsedClasses
    }.getOrNull()
  }

  suspend fun classifyTop3(bitmap: Bitmap): ProduceClassificationResult? =
    withContext(Dispatchers.Default) {
      val (interp, labels) = ensureLoaded() ?: return@withContext null
      val t0 = SystemClock.elapsedRealtime()

      // Center-crop square and resize to 224x224
      val side = min(bitmap.width, bitmap.height)
      if (side <= 4) return@withContext null
      val x0 = (bitmap.width - side) / 2
      val y0 = (bitmap.height - side) / 2
      val square = Bitmap.createBitmap(bitmap, x0, y0, side, side)
      val scaled = Bitmap.createScaledBitmap(square, INPUT_SIZE, INPUT_SIZE, true)

      val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
      scaled.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)

      val probs: FloatArray = synchronized(lock) {
        val inTensor = interp.getInputTensor(0)
        val inType = inTensor.dataType()
        val inputBuffer: ByteBuffer = when (inType) {
          DataType.UINT8 -> {
            ByteBuffer.allocateDirect(INPUT_SIZE * INPUT_SIZE * 3).order(ByteOrder.nativeOrder()).apply {
              for (px in pixels) {
                put(((px shr 16) and 0xFF).toByte())
                put(((px shr 8) and 0xFF).toByte())
                put((px and 0xFF).toByte())
              }
              rewind()
            }
          }
          DataType.INT8 -> {
            ByteBuffer.allocateDirect(INPUT_SIZE * INPUT_SIZE * 3).order(ByteOrder.nativeOrder()).apply {
              for (px in pixels) {
                put((((px shr 16) and 0xFF) - 128).toByte())
                put((((px shr 8) and 0xFF) - 128).toByte())
                put(((px and 0xFF) - 128).toByte())
              }
              rewind()
            }
          }
          else -> {
            ByteBuffer.allocateDirect(INPUT_SIZE * INPUT_SIZE * 3 * 4).order(ByteOrder.nativeOrder()).apply {
              for (px in pixels) {
                putFloat((((px shr 16) and 0xFF) - 127.5f) / 127.5f)
                putFloat((((px shr 8) and 0xFF) - 127.5f) / 127.5f)
                putFloat(((px and 0xFF) - 127.5f) / 127.5f)
              }
              rewind()
            }
          }
        }

        val outTensor = interp.getOutputTensor(0)
        val numClasses = outTensor.shape().last()
        val outType = outTensor.dataType()
        val qParams = outTensor.quantizationParams()
        val scale = if (qParams.scale > 0f) qParams.scale else (1f / 256f)
        val zp = qParams.zeroPoint

        when (outType) {
          DataType.UINT8 -> {
            val outBuf = ByteBuffer.allocateDirect(numClasses).order(ByteOrder.nativeOrder())
            interp.run(inputBuffer, outBuf)
            outBuf.rewind()
            FloatArray(numClasses) { ((outBuf.get().toInt() and 0xFF) - zp) * scale }
          }
          DataType.INT8 -> {
            val outBuf = ByteBuffer.allocateDirect(numClasses).order(ByteOrder.nativeOrder())
            interp.run(inputBuffer, outBuf)
            outBuf.rewind()
            FloatArray(numClasses) { (outBuf.get().toInt() - zp) * scale }
          }
          else -> {
            val outArr = Array(1) { FloatArray(numClasses) }
            interp.run(inputBuffer, outArr)
            outArr[0]
          }
        }
      }

      val elapsedMs = max(1L, SystemClock.elapsedRealtime() - t0)
      val catalogById = SeedCatalog.ingredients.associateBy { it.id }

      val top = probs.indices
        .filter { it < labels.size && labels[it] in catalogById }
        .sortedByDescending { probs[it] }
        .take(3)
        .map { idx ->
          ProducePrediction(
            ingredient = catalogById.getValue(labels[idx]),
            confidence = probs[idx].coerceIn(0f, 1f)
          )
        }

      ProduceClassificationResult(
        top3 = top,
        inferenceTimeMs = elapsedMs
      )
    }

  fun close() {
    synchronized(lock) {
      runCatching { interpreter?.close() }
      interpreter = null
    }
  }

  companion object {
    private const val INPUT_SIZE = 224
    const val MODEL_ASSET_PATH = "ml/polish_produce_efficientnet_lite0_int8.tflite"
    const val LABELS_ASSET_PATH = "ml/polish_produce_labels.json"
    const val MODEL_LICENSE = "EfficientNet-Lite0 int8 (LiteRT · Apache 2.0)"
  }
}

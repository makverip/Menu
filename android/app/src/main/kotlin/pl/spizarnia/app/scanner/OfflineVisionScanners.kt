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
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.tensorflow.lite.Interpreter
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.CanonicalIngredient

data class ProducePrediction(
  val ingredient: CanonicalIngredient,
  val confidence: Float
)

data class ProduceClassificationResult(
  val top3: List<ProducePrediction>,
  val inferenceTimeMs: Long,
  val embedding: FloatArray? = null,
  val allCandidates: List<CanonicalIngredient> = emptyList(),
  /**
   * False when the photo is not a loose fruit or vegetable at all (a book, a desk, a packaged box).
   * The head is a closed set of 34 produce classes, so it always *has* a favourite — this flag is
   * what stops the UI from presenting that favourite as an answer.
   */
  val isRecognizedProduce: Boolean = true
)

object BitmapLoader {

  suspend fun decodeOrientedBitmap(
    context: Context,
    uri: Uri,
    maxDimPx: Int = 1920
  ): Bitmap? = withContext(Dispatchers.IO) {
    runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
      ?.let { decodeOriented(it, maxDimPx) }
  }

  /**
   * The picture the right way up, its longer side at most [maxDimPx]. One more than [tallRatio] times
   * as high as it is wide keeps its width instead: made to fit, a long receipt could not be read.
   */
  internal fun decodeOriented(rawBytes: ByteArray, maxDimPx: Int, tallRatio: Double = Double.MAX_VALUE): Bitmap? {
    if (rawBytes.size < 128) return null

    val exifOrientation = runCatching {
      ExifInterface(rawBytes.inputStream()).getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL
      )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val isTall = bounds.outHeight > bounds.outWidth * tallRatio
    var sample = 1
    while (
      if (isTall) bounds.outWidth.toLong() / sample * (bounds.outHeight / sample) > MAX_TALL_PIXELS
      else bounds.outWidth / sample > maxDimPx || bounds.outHeight / sample > maxDimPx
    ) {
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
    ) ?: return null

    return applyExifOrientation(decoded, exifOrientation)
  }

  private const val MAX_TALL_PIXELS = 16_000_000L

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

  private class OcrPass(val text: String, val score: Double, val medianAngle: Float?, val bitmap: Bitmap, val isRead: Boolean = true)

  /**
   * Robust receipt OCR for real-world phone photos:
   * 1. straighten the photo using the dominant text-line angle reported by ML Kit
   *    (fixes sideways / upside-down gallery images and tilted shots),
   * 2. if the result still looks weak, brute-force the other 90° orientations and a
   *    contrast-stretched grayscale copy (faded or crumpled thermal paper),
   * 3. keep whichever pass reads most like a receipt (price columns, PARAGON/SUMA markers).
   *
   * [isPrintout]: a page of a PDF or a picture an app drew, which has nothing to straighten or brighten.
   * After [timeoutMs] the best pass so far is the answer; null when not one was finished.
   */
  suspend fun recognizeReceiptText(bitmap: Bitmap, isPrintout: Boolean, timeoutMs: Long): String? {
    var best: OcrPass? = null
    withTimeoutOrNull(timeoutMs) { readReceipt(bitmap, isPrintout) { best = it } }
    return best?.takeIf { it.isRead }?.text
  }

  private suspend fun readReceipt(bitmap: Bitmap, isPrintout: Boolean, onBetter: (OcrPass) -> Unit) = withContext(Dispatchers.Default) {
    val base = downscale(bitmap, MAX_OCR_SIDE)
    var best = runPass(base, if (isPrintout) PRINTOUT_TIMEOUT_MS else FIRST_PASS_TIMEOUT_MS)
    onBetter(best)
    if (isPrintout) return@withContext

    val angle = best.medianAngle
    if (angle != null && abs(angle) >= 1.5f) {
      val straightened = rotate(base, -angle)
      val pass = runPass(straightened)
      if (pass.score >= best.score) best = pass
      onBetter(best)
    }

    if (best.score < GOOD_RECEIPT_SCORE) {
      for (deg in intArrayOf(90, 180, 270)) {
        val pass = runPass(rotate(best.bitmap, deg.toFloat()))
        if (pass.score > best.score) best = pass
        onBetter(best)
        if (best.score >= GOOD_RECEIPT_SCORE) break
      }
    }

    if (best.score < GOOD_RECEIPT_SCORE) {
      val pass = runPass(enhanceContrast(best.bitmap))
      if (pass.score > best.score) onBetter(pass)
    }
  }

  /**
   * Text of a package photo (front, ingredients, nutrition table). The longest reading wins:
   * a photo taken sideways yields almost nothing until it is turned the right way.
   */
  suspend fun recognizeLabelText(bitmap: Bitmap): String = withContext(Dispatchers.Default) {
    val base = downscale(bitmap, MAX_OCR_SIDE)
    var best = runPass(base)
    if (best.text.length < LABEL_ENOUGH_CHARS) {
      for (deg in intArrayOf(90, 180, 270)) {
        val pass = runPass(rotate(base, deg.toFloat()))
        if (pass.text.length > best.text.length) best = pass
        if (best.text.length >= LABEL_ENOUGH_CHARS) break
      }
    }
    best.text
  }

  private suspend fun runPass(bmp: Bitmap, timeoutMs: Long = OCR_PASS_TIMEOUT_MS): OcrPass {
    // ML Kit occasionally never settles its Task (low memory, huge bitmap): cap every pass.
    val visionText = runCatching {
      withTimeoutOrNull(timeoutMs) { recognizer.process(InputImage.fromBitmap(bmp, 0)).await() }
    }.getOrNull() ?: return OcrPass("", 0.0, null, bmp, isRead = false)
    val text = reconstructSpatialRows(visionText)
    return OcrPass(text, receiptLikeness(text), medianLineAngle(visionText), bmp)
  }

  /** Length-weighted median of ML Kit line angles (degrees, clockwise). */
  private fun medianLineAngle(visionText: Text): Float? {
    val samples = ArrayList<Pair<Float, Int>>()
    for (block in visionText.textBlocks) for (line in block.lines) {
      val w = line.text.length
      if (w >= 4) samples.add(normalizeAngle(line.angle) to w)
    }
    if (samples.size < 3) return null
    samples.sortBy { it.first }
    val half = samples.sumOf { it.second } / 2.0
    var acc = 0.0
    for ((a, w) in samples) {
      acc += w
      if (acc >= half) return a
    }
    return samples.last().first
  }

  private fun normalizeAngle(a: Float): Float {
    var x = a % 360f
    if (x > 180f) x -= 360f
    if (x <= -180f) x += 360f
    return x
  }

  private fun receiptLikeness(text: String): Double {
    var score = 0.0
    for (line in text.lineSequence()) {
      val t = line.trim()
      if (t.isEmpty()) continue
      if (priceRx.containsMatchIn(t)) score += 2.0
      if (t.count { it.isLetter() } >= 3) score += 0.5
    }
    if (markerRx.containsMatchIn(text)) score += 6.0
    return score
  }

  /**
   * Rebuilds physical receipt rows from ML Kit lines so the left-aligned product name and the
   * right-aligned "qty x price total VAT" column end up on one row. Each line's own angle is
   * used to predict where its neighbours sit, which keeps rows together on curled paper.
   */
  private fun reconstructSpatialRows(visionText: Text): String {
    class PositionedLine(
      val text: String,
      val left: Float,
      val right: Float,
      val centerX: Float,
      val centerY: Float,
      val height: Float,
      val slope: Float
    )

    val allLines = ArrayList<PositionedLine>()
    val unplaced = ArrayList<String>()
    for (block in visionText.textBlocks) {
      for (line in block.lines) {
        val t = line.text.trim()
        if (t.isEmpty()) continue
        val box = line.boundingBox
        if (box == null || box.height() <= 0) {
          unplaced.add(t)
          continue
        }
        val slope = tan(Math.toRadians(normalizeAngle(line.angle).toDouble().coerceIn(-30.0, 30.0))).toFloat()
        allLines.add(
          PositionedLine(
            text = t,
            left = box.left.toFloat(),
            right = box.right.toFloat(),
            centerX = box.exactCenterX(),
            centerY = box.exactCenterY(),
            height = box.height().toFloat().coerceAtLeast(8f),
            slope = slope
          )
        )
      }
    }

    if (allLines.isEmpty()) return visionText.text

    allLines.sortBy { it.centerY }

    val rows = ArrayList<MutableList<PositionedLine>>()
    for (pl in allLines) {
      var target: MutableList<PositionedLine>? = null
      var bestDist = Float.MAX_VALUE
      // Compare against the few most recent rows: on curled paper neighbouring rows interleave in Y
      for (r in rows.size - 1 downTo max(0, rows.size - 4)) {
        val row = rows[r]
        val anchor = row.minByOrNull { abs(it.centerX - pl.centerX) } ?: continue
        val predictedY = anchor.centerY + anchor.slope * (pl.centerX - anchor.centerX)
        val dist = abs(pl.centerY - predictedY)
        val tolerance = 0.6f * (row.map { it.height }.average().toFloat() + pl.height) / 2f
        val overlapsHorizontally = row.any { it.left < pl.right && pl.left < it.right }
        if (dist <= tolerance && !overlapsHorizontally && dist < bestDist) {
          bestDist = dist
          target = row
        }
      }
      if (target != null) target.add(pl) else rows.add(mutableListOf(pl))
    }

    val body = rows.joinToString("\n") { row ->
      row.sortedBy { it.left }.joinToString("   ") { it.text }
    }
    return if (unplaced.isEmpty()) body else body + "\n" + unplaced.joinToString("\n")
  }

  private fun downscale(src: Bitmap, maxSide: Int): Bitmap {
    val longest = max(src.width, src.height)
    if (longest <= maxSide) return src
    val f = maxSide.toFloat() / longest
    return Bitmap.createScaledBitmap(src, (src.width * f).toInt().coerceAtLeast(1), (src.height * f).toInt().coerceAtLeast(1), true)
  }

  private fun rotate(src: Bitmap, degrees: Float): Bitmap {
    if (abs(degrees) < 0.01f) return src
    val m = Matrix().apply { postRotate(degrees) }
    return runCatching { Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true) }.getOrDefault(src)
  }

  /** Grayscale + 2%..98% percentile stretch: brings out faded thermal print and shadowed creases. */
  private fun enhanceContrast(src: Bitmap): Bitmap {
    val w = src.width
    val h = src.height
    val px = IntArray(w * h)
    src.getPixels(px, 0, w, 0, 0, w, h)
    val hist = IntArray(256)
    val gray = IntArray(px.size)
    for (i in px.indices) {
      val c = px[i]
      val g = ((c shr 16 and 0xFF) * 299 + (c shr 8 and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
      gray[i] = g
      hist[g]++
    }
    val lowCut = px.size * 0.02
    val highCut = px.size * 0.98
    var acc = 0
    var lo = 0
    var hi = 255
    for (v in 0..255) {
      acc += hist[v]
      if (acc <= lowCut) lo = v
      if (acc <= highCut) hi = v
    }
    val span = (hi - lo).coerceAtLeast(16)
    for (i in px.indices) {
      val v = ((gray[i] - lo) * 255 / span).coerceIn(0, 255)
      px[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
  }

  companion object {
    private const val MAX_OCR_SIDE = 2600
    private const val LABEL_ENOUGH_CHARS = 60
    private const val GOOD_RECEIPT_SCORE = 14.0
    private const val OCR_PASS_TIMEOUT_MS = 4500L

    /** The first one also waits for the recogniser to load, and the app may have been opened by this very receipt. */
    private const val FIRST_PASS_TIMEOUT_MS = 10_000L
    private const val PRINTOUT_TIMEOUT_MS = 20_000L
    private val priceRx = Regex("""\d+\s?[.,]\s?\d{2}\b""")
    // Digital app receipts (Moja Biedronka) carry no PARAGON/PTU header, only "NON-FISCAL RECEIPT"
    // and Discount/Rabat rows — without them Pass 1 scores low and we burn 5 pointless passes.
    private val markerRx = Regex(
      """PARAG[O0]N|SUMA|PTU|FISKALN|NON-FISCAL\s+RECEIPT|RECEIPT|DISCOUNT|RABAT|OPUST""",
      RegexOption.IGNORE_CASE
    )
  }
}

/**
 * Offline fruit & vegetable recognizer.
 *
 * - Embedder: MediaPipe image_embedder MobileNetV3-Large (float32, Apache 2.0) run with LiteRT.
 * - Head: softmax regression trained on GroceryStoreDataset (MIT) + Wikimedia Commons photos with
 *   "bad phone camera" augmentation (blur, noise, low light, colour cast, JPEG, off-centre framing).
 * - Test-time augmentation: three centre crops are averaged, so imprecise framing matters less.
 * - On-device learning: every confirmed pick is stored as an embedding example; nearest-neighbour
 *   matches against those examples boost the right class the next time (per household, offline).
 */
class LiteRtProduceClassifier(private val context: Context) {

  private val json = Json { ignoreUnknownKeys = true }
  private val lock = Any()
  private var interpreter: Interpreter? = null
  private var classIds: List<String> = emptyList()
  // Optional hidden layer (SPH2 = MLP head); empty for the linear SPH1 head
  private var hiddenW: Array<FloatArray> = emptyArray()
  private var hiddenB: FloatArray = FloatArray(0)
  private var headW: Array<FloatArray> = emptyArray()
  private var headB: FloatArray = FloatArray(0)
  private var userExamples: MutableList<Pair<String, FloatArray>>? = null
  private val textRecognizer by lazy {
    TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
  }

  private fun ensureLoaded(): Interpreter? = synchronized(lock) {
    interpreter?.let { return it }
    return runCatching {
      val labelsObj = json.parseToJsonElement(
        context.assets.open(LABELS_ASSET_PATH).bufferedReader().use { it.readText() }
      ).jsonObject
      val parsedClasses = labelsObj["classes"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
      if (parsedClasses.isEmpty()) return@runCatching null

      val head = ByteBuffer.wrap(context.assets.open(HEAD_ASSET_PATH).use { it.readBytes() })
        .order(ByteOrder.LITTLE_ENDIAN)
      val magic = String(ByteArray(4).also { head.get(it) }, Charsets.US_ASCII)
      when (magic) {
        "SPH1" -> {
          val c = head.int
          val d = head.int
          if (c != parsedClasses.size || d != EMBED_DIM) return@runCatching null
          hiddenW = emptyArray()
          hiddenB = FloatArray(0)
          headW = Array(c) { FloatArray(d) { head.float } }
          headB = FloatArray(c) { head.float }
        }
        "SPH2" -> {
          val c = head.int
          val d = head.int
          val h = head.int
          if (c != parsedClasses.size || d != EMBED_DIM) return@runCatching null
          hiddenW = Array(h) { FloatArray(d) { head.float } }
          hiddenB = FloatArray(h) { head.float }
          headW = Array(c) { FloatArray(h) { head.float } }
          headB = FloatArray(c) { head.float }
        }
        else -> return@runCatching null
      }

      val modelBytes = context.assets.open(MODEL_ASSET_PATH).use { it.readBytes() }
      val modelBuffer = ByteBuffer.allocateDirect(modelBytes.size).order(ByteOrder.nativeOrder())
      modelBuffer.put(modelBytes)
      modelBuffer.rewind()
      val interp = Interpreter(modelBuffer, Interpreter.Options().apply { setNumThreads(4) })
      classIds = parsedClasses
      interpreter = interp
      interp
    }.getOrNull()
  }

  /** For the "other product" picker: every fruit and vegetable, also those the model was not taught. */
  private fun pickableIngredients(): List<CanonicalIngredient> =
    SeedCatalog.ingredients.filter { it.aisle == AisleCategory.VEG_FRUIT || it.id in classIds }.sortedBy { it.namePl }

  suspend fun classifyTop3(bitmap: Bitmap): ProduceClassificationResult? = withContext(Dispatchers.Default) {
    val interp = ensureLoaded() ?: return@withContext null
    if (min(bitmap.width, bitmap.height) <= 8) return@withContext null
    val t0 = SystemClock.elapsedRealtime()

    val numClasses = classIds.size
    // Raw pre-softmax logits averaged over the TTA crops. They, not the probabilities, carry the
    // open-set evidence: genuine produce peaks at 10..35, anything else sits below ~4.
    val meanLogits = FloatArray(numClasses)
    val meanEmb = FloatArray(EMBED_DIM)
    for (frac in TTA_CROPS) {
      val e = synchronized(lock) { embed(interp, centerCrop(bitmap, frac)) }
      for (i in e.indices) meanEmb[i] += e[i]
      val z = logits(e)
      for (c in 0 until numClasses) meanLogits[c] += z[c] / TTA_CROPS.size
    }
    l2Normalize(meanEmb)

    // A book, a white table or a beige wall has no green in it, so the leafy classes — the ones
    // carrying the head's highest bias — must not be allowed to win by default.
    val chroma = chromaStats(centerCrop(bitmap, CHROMA_CHECK_CROP))
    val greenFraction = if (chroma.colorfulness < MIN_COLORFULNESS) 0f else chroma.greenFraction

    val probs = openSetProbabilities(meanLogits, classIds, greenFraction)

    val scores = LinkedHashMap<String, Float>()
    for (c in 0 until numClasses) scores[classIds[c]] = probs[c]

    // Household examples: nearest neighbour similarity per class; also products the model was not taught
    var bestKnnSim = -1f
    val examples = loadExamples()
    if (examples.isNotEmpty()) {
      val bestSim = HashMap<String, Float>()
      for ((label, v) in examples) {
        val s = dot(v, meanEmb)
        if (s > (bestSim[label] ?: -1f)) bestSim[label] = s
      }
      bestKnnSim = bestSim.values.maxOrNull() ?: -1f
      for ((id, s) in bestSim) {
        if (s > KNN_MIN_SIM) scores[id] = (scores[id] ?: 0f) + KNN_WEIGHT * (s - KNN_MIN_SIM) / (1f - KNN_MIN_SIM)
      }
      // Only a confident match against this household's own photos may spend the OOD mass; a weak
      // one must leave the rest of the sum where it is, or every book becomes a 98 % answer again.
      if (bestKnnSim >= KNN_TRUST_SIM) {
        val sum = scores.values.sum()
        if (sum > 0f) for (id in scores.keys.toList()) scores[id] = scores.getValue(id) / sum
      }
    }

    val catalogById = SeedCatalog.ingredients.associateBy { it.id }
    val top = scores.entries
      .filter { it.key in catalogById }
      .sortedByDescending { it.value }
      .take(3)
      .map { ProducePrediction(ingredient = catalogById.getValue(it.key), confidence = it.value.coerceIn(0f, 1f)) }

    val maxRawLogit = meanLogits.maxOrNull() ?: 0f
    val topConf = top.firstOrNull()?.confidence ?: 0f
    val text = detectPrintedText(bitmap)

    ProduceClassificationResult(
      top3 = top,
      inferenceTimeMs = max(1L, SystemClock.elapsedRealtime() - t0),
      embedding = meanEmb,
      allCandidates = pickableIngredients(),
      isRecognizedProduce = isProduceLikely(
        maxRawLogit = maxRawLogit,
        topConfidence = topConf,
        letterCount = text.letterCount,
        textLineCount = text.lineCount,
        bestKnnSim = bestKnnSim
      )
    )
  }

  private class PrintedText(val letterCount: Int, val lineCount: Int)

  /**
   * Fast printed-text probe: books, notebooks, screens, receipts and packaged grocery boxes all
   * carry several lines of print, and none of them is a loose fruit or vegetable. Capped in time
   * and resolution because this runs on every photo, before the user sees anything.
   */
  private suspend fun detectPrintedText(bitmap: Bitmap): PrintedText {
    val small = run {
      val longest = max(bitmap.width, bitmap.height)
      if (longest <= TEXT_PROBE_MAX_SIDE) bitmap else {
        val f = TEXT_PROBE_MAX_SIDE.toFloat() / longest
        runCatching {
          Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * f).toInt().coerceAtLeast(1),
            (bitmap.height * f).toInt().coerceAtLeast(1),
            true
          )
        }.getOrDefault(bitmap)
      }
    }
    val visionText = runCatching {
      withTimeoutOrNull(TEXT_PROBE_TIMEOUT_MS) {
        textRecognizer.process(InputImage.fromBitmap(small, 0)).await()
      }
    }.getOrNull() ?: return PrintedText(0, 0)

    var letters = 0
    var lines = 0
    for (block in visionText.textBlocks) for (line in block.lines) {
      val n = line.text.count { it.isLetter() }
      letters += n
      if (n >= MIN_LETTERS_PER_LINE) lines++
    }
    return PrintedText(letters, lines)
  }

  private class ChromaStats(val greenFraction: Float, val colorfulness: Float)

  /** Green-ness and saturation of a coarse 48×48 sample of [square] — a few hundred µs, no allocation churn. */
  private fun chromaStats(square: Bitmap): ChromaStats {
    val grid = CHROMA_GRID
    val scaled = runCatching { Bitmap.createScaledBitmap(square, grid, grid, true) }.getOrNull()
      ?: return ChromaStats(0f, 0f)
    val px = IntArray(grid * grid)
    scaled.getPixels(px, 0, grid, 0, 0, grid, grid)
    var green = 0
    var chromaSum = 0L
    for (c in px) {
      val r = (c shr 16) and 0xFF
      val g = (c shr 8) and 0xFF
      val b = c and 0xFF
      if (g > r + 10 && g > b + 8 && g > 35) green++
      chromaSum += (max(r, max(g, b)) - min(r, min(g, b))).toLong()
    }
    return ChromaStats(
      greenFraction = green.toFloat() / px.size,
      colorfulness = chromaSum.toFloat() / px.size
    )
  }

  /** Remember the user's confirmed answer for this photo so similar photos rank it higher next time. */
  suspend fun rememberExample(embedding: FloatArray, ingredientId: String) = withContext(Dispatchers.IO) {
    if (embedding.size != EMBED_DIM) return@withContext
    synchronized(lock) {
      val list = loadExamples()
      list.add(ingredientId to embedding.copyOf())
      // keep the newest MAX_EXAMPLES_PER_CLASS per class
      val perClass = HashMap<String, Int>()
      val kept = list.asReversed().filter { (l, _) ->
        val n = (perClass[l] ?: 0) + 1
        perClass[l] = n
        n <= MAX_EXAMPLES_PER_CLASS
      }.asReversed()
      list.clear()
      list.addAll(kept)
      runCatching {
        DataOutputStream(File(context.filesDir, EXAMPLES_FILE).outputStream().buffered()).use { out ->
          out.writeInt(EXAMPLES_FORMAT)
          out.writeInt(list.size)
          for ((l, v) in list) {
            out.writeUTF(l)
            for (x in v) out.writeFloat(x)
          }
        }
      }
    }
  }

  private fun loadExamples(): MutableList<Pair<String, FloatArray>> = synchronized(lock) {
    userExamples?.let { return it }
    val list = ArrayList<Pair<String, FloatArray>>()
    runCatching {
      val f = File(context.filesDir, EXAMPLES_FILE)
      if (f.exists()) {
        DataInputStream(f.inputStream().buffered()).use { inp ->
          if (inp.readInt() == EXAMPLES_FORMAT) {
            repeat(inp.readInt()) {
              val l = inp.readUTF()
              list.add(l to FloatArray(EMBED_DIM) { inp.readFloat() })
            }
          }
        }
      }
    }
    userExamples = list
    return list
  }

  private fun logits(e: FloatArray): FloatArray {
    val features = if (hiddenW.isEmpty()) e else FloatArray(hiddenW.size) { j -> max(0f, dot(hiddenW[j], e) + hiddenB[j]) }
    return FloatArray(headW.size) { c -> dot(headW[c], features) + headB[c] }
  }

  private fun embed(interp: Interpreter, square: Bitmap): FloatArray {
    val scaled = Bitmap.createScaledBitmap(square, INPUT_SIZE, INPUT_SIZE, true)
    val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
    scaled.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
    val input = ByteBuffer.allocateDirect(INPUT_SIZE * INPUT_SIZE * 3 * 4).order(ByteOrder.nativeOrder())
    for (px in pixels) {
      input.putFloat(((px shr 16) and 0xFF) / 255f)
      input.putFloat(((px shr 8) and 0xFF) / 255f)
      input.putFloat((px and 0xFF) / 255f)
    }
    input.rewind()
    val out = Array(1) { FloatArray(EMBED_DIM) }
    interp.run(input, out)
    return l2Normalize(out[0])
  }

  private fun centerCrop(src: Bitmap, frac: Float): Bitmap {
    val side = (min(src.width, src.height) * frac).toInt().coerceAtLeast(8)
    return Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
  }

  private fun dot(a: FloatArray, b: FloatArray): Float {
    var s = 0f
    for (i in a.indices) s += a[i] * b[i]
    return s
  }

  private fun l2Normalize(v: FloatArray): FloatArray {
    var n = 0f
    for (x in v) n += x * x
    val inv = 1f / kotlin.math.sqrt(n.coerceAtLeast(1e-12f))
    for (i in v.indices) v[i] *= inv
    return v
  }

  fun close() {
    synchronized(lock) {
      runCatching { interpreter?.close() }
      interpreter = null
      runCatching { textRecognizer.close() }
    }
  }

  companion object {
    private const val INPUT_SIZE = 224
    private const val EMBED_DIM = 1280
    private val TTA_CROPS = floatArrayOf(1.0f, 0.75f, 0.55f)
    private const val KNN_MIN_SIM = 0.70f
    private const val KNN_WEIGHT = 1.5f
    private const val MAX_EXAMPLES_PER_CLASS = 25
    private const val EXAMPLES_FILE = "produce_examples.bin"
    private const val EXAMPLES_FORMAT = 1
    const val MODEL_ASSET_PATH = "ml/produce_embedder_mnv3_large.tflite"
    const val HEAD_ASSET_PATH = "ml/produce_head.bin"
    const val LABELS_ASSET_PATH = "ml/produce_labels.json"
    const val MODEL_LICENSE = "MobileNetV3-Large embedder (LiteRT · Apache 2.0)"

    // ---- Open-set calibration ----

    /**
     * Virtual 35th class standing for "none of the 34". Closed-set softmax normalises over the
     * produce classes alone, which turns a 4-logit book into 98 % certainty; this sink absorbs the
     * probability mass whenever no class clears it.
     */
    const val OOD_SINK_LOGIT = 6.8f

    /** Softens the head's over-confident margins so the sink can actually compete. */
    const val OPEN_SET_TEMPERATURE = 1.8f

    /** Below this the picture contains no greenery at all, whatever the head believes. */
    const val MIN_GREEN_FRACTION = 0.03f

    /** A near-greyscale photo (paper, print, bare table) has no usable hue to read green from. */
    const val MIN_COLORFULNESS = 12f

    /** Logit handicap for leafy classes on a green-less photo: enough to clear the +0.13 `herbs` bias. */
    const val GREEN_LEAFY_PENALTY = 6.5f

    /** Classes that simply cannot be the answer without green pixels in frame. */
    val GREEN_LEAFY_CLASS_IDS: Set<String> =
      setOf("herbs", "spinach", "lettuce", "broccoli", "cucumber", "zucchini")

    /** Real produce peaks well above this; non-produce embeddings top out around 4. */
    const val MIN_PRODUCE_LOGIT = 7.2f
    const val MIN_PRODUCE_CONFIDENCE = 0.36f

    /** A nearest-neighbour hit this close to one of the household's own photos outranks every guard. */
    const val KNN_TRUST_SIM = 0.84f

    private const val MIN_LETTERS_PER_LINE = 3
    private const val MIN_TEXT_LETTERS = 18
    private const val MIN_TEXT_LINES = 2
    private const val TEXT_PROBE_MAX_SIDE = 900
    private const val TEXT_PROBE_TIMEOUT_MS = 1200L
    private const val CHROMA_CHECK_CROP = 0.65f
    private const val CHROMA_GRID = 48

    /**
     * Open-set probabilities: a plain softmax over the 34 produce logits *plus* a fixed
     * [OOD_SINK_LOGIT], at temperature [temperature]. Produce that the head really recognises
     * (z ≥ 13) still comes out at 0.75..0.98; a book (z ≤ 4.5) lands under 0.20, and what is
     * missing from `sum()` is exactly the "none of these" mass.
     *
     * With [greenFraction] under [MIN_GREEN_FRACTION], [GREEN_LEAFY_CLASS_IDS] are handicapped
     * first, so a white page can never come back as `Zielenina`.
     */
    fun openSetProbabilities(
      rawLogits: FloatArray,
      classIds: List<String>,
      greenFraction: Float,
      zOod: Float = OOD_SINK_LOGIT,
      temperature: Float = OPEN_SET_TEMPERATURE
    ): FloatArray {
      val z = rawLogits.copyOf()
      if (greenFraction < MIN_GREEN_FRACTION) {
        for (c in z.indices) {
          if (classIds.getOrNull(c) in GREEN_LEAFY_CLASS_IDS) z[c] -= GREEN_LEAFY_PENALTY
        }
      }
      val t = temperature.coerceAtLeast(1e-3f)
      val m = max(zOod, z.maxOrNull() ?: 0f)
      var sum = kotlin.math.exp((zOod - m) / t)
      val out = FloatArray(z.size) { kotlin.math.exp((z[it] - m) / t).also { e -> sum += e } }
      if (sum > 0f) for (i in out.indices) out[i] /= sum
      return out
    }

    /**
     * Whether this photo is a loose fruit or vegetable at all. A close nearest-neighbour match
     * against the household's own confirmed photos wins outright; otherwise the photo must carry
     * no printed text and the head must be genuinely confident, not merely least-unsure.
     */
    fun isProduceLikely(
      maxRawLogit: Float,
      topConfidence: Float,
      letterCount: Int,
      textLineCount: Int,
      bestKnnSim: Float = -1f
    ): Boolean {
      if (bestKnnSim >= KNN_TRUST_SIM) return true
      val looksLikeTextOrBook = letterCount >= MIN_TEXT_LETTERS && textLineCount >= MIN_TEXT_LINES
      return !looksLikeTextOrBook &&
        maxRawLogit >= MIN_PRODUCE_LOGIT &&
        topConfidence >= MIN_PRODUCE_CONFIDENCE
    }
  }
}

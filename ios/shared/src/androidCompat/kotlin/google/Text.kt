@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.google.mlkit.vision.text

import android.graphics.Rect
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.math.PI
import kotlin.math.atan2
import kotlinx.cinterop.useContents
import platform.Vision.VNRecognizeTextRequest
import platform.Vision.VNRecognizedText
import platform.Vision.VNRecognizedTextObservation
import platform.Vision.VNRequestTextRecognitionLevelAccurate

class Text internal constructor(val textBlocks: List<TextBlock>) {
  val text: String get() = textBlocks.joinToString("\n") { it.text }

  class TextBlock internal constructor(val lines: List<Line>) {
    val text: String get() = lines.joinToString("\n") { it.text }
  }

  /** [angle] is in degrees, clockwise, as ML Kit reports it. */
  class Line internal constructor(val text: String, val boundingBox: Rect?, val angle: Float)
}

class TextRecognizer internal constructor() {
  fun process(image: InputImage): Task<Text> = Task {
    val request = VNRecognizeTextRequest().apply {
      recognitionLevel = VNRequestTextRecognitionLevelAccurate
      recognitionLanguages = languages(this)
      // Receipts are full of cut words ("MLEKO UHT ŁAC"): they must come back as printed.
      usesLanguageCorrection = false
    }
    image.perform(request)
    val lines = request.results.orEmpty().mapNotNull { line(it as VNRecognizedTextObservation, image.width, image.height) }
    Text(lines.map { Text.TextBlock(listOf(it)) })
  }

  /** Polish where this iOS knows it; the other Latin languages read the same letters, less surely. */
  private fun languages(request: VNRecognizeTextRequest): List<String> {
    val supported = request.supportedRecognitionLanguagesAndReturnError(null).orEmpty().map { it as String }
    return PREFERRED.filter { it in supported }.take(2).ifEmpty { listOf("en-US") }
  }

  /** Vision measures from the bottom left corner in parts of the picture; ML Kit from the top left in pixels. */
  private fun line(found: VNRecognizedTextObservation, width: Int, height: Int): Text.Line? {
    val text = (found.topCandidates(1u).firstOrNull() as? VNRecognizedText)?.string ?: return null
    val box = found.boundingBox.useContents {
      Rect(
        (origin.x * width).toInt(),
        ((1 - origin.y - size.height) * height).toInt(),
        ((origin.x + size.width) * width).toInt(),
        ((1 - origin.y) * height).toInt()
      )
    }
    val (x1, y1) = found.topLeft.useContents { x * width to (1 - y) * height }
    val (x2, y2) = found.topRight.useContents { x * width to (1 - y) * height }
    return Text.Line(text, box, (atan2(y2 - y1, x2 - x1) * 180 / PI).toFloat())
  }

  fun close() {}

  private companion object {
    val PREFERRED = listOf("pl-PL", "en-US", "cs-CZ", "de-DE")
  }
}

object TextRecognition {
  fun getClient(options: TextRecognizerOptions) = TextRecognizer()
}

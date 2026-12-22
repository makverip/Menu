package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.scanner.LiteRtProduceClassifier

/**
 * A closed-set softmax over 34 produce classes has no way to say "that is a book": the least-unsure
 * class walks away with 98 %. These tests pin the open-set calibration that replaced it — the OOD
 * sink, the temperature, the green-chroma gate and the printed-text guard.
 */
class ProduceOpenSetCalibrationTest {

  private val classIds = listOf(
    "apples", "avocado", "banana", "beetroot", "bell_pepper", "berries", "broccoli", "cabbage",
    "carrot", "cauliflower", "corn", "cucumber", "garlic", "ginger", "grapes", "herbs", "kiwi",
    "lemon", "lettuce", "mandarin", "mushrooms", "onion", "orange", "peach", "pear", "pineapple",
    "plum", "potatoes", "pumpkin", "radish", "spinach", "tomatoes", "watermelon", "zucchini"
  )

  /** Head output where [topClass] peaks at [topLogit] and everything else sits at the noise floor. */
  private fun logits(topClass: String, topLogit: Float, floor: Float = 1.5f): FloatArray {
    val z = FloatArray(classIds.size) { floor }
    z[classIds.indexOf(topClass)] = topLogit
    return z
  }

  @Test
  fun `a book photographed on the table is rejected, not read as Zielenina`() {
    // What the head actually returned on a book cover: a weak 3.9 peak on `herbs`, no green pixels.
    val maxLogit = 3.9f
    val probs = LiteRtProduceClassifier.openSetProbabilities(
      rawLogits = logits("herbs", maxLogit),
      classIds = classIds,
      greenFraction = 0.0f
    )

    val topConfidence = probs.max()
    assertTrue(
      "A book must land under 10 % confidence, got ${topConfidence * 100}%",
      topConfidence < 0.10f
    )
    // The green gate must knock `herbs` off the top spot entirely on a green-less photo.
    val herbsProb = probs[classIds.indexOf("herbs")]
    assertTrue("`herbs` must not win without a single green pixel", herbsProb < topConfidence)

    assertFalse(
      "85 letters over 6 text lines is printed matter, not a vegetable",
      LiteRtProduceClassifier.isProduceLikely(
        maxRawLogit = maxLogit,
        topConfidence = topConfidence,
        letterCount = 85,
        textLineCount = 6
      )
    )
  }

  @Test
  fun `a tomato the head really recognises still comes back confident and accepted`() {
    val maxLogit = 18.5f
    val probs = LiteRtProduceClassifier.openSetProbabilities(
      rawLogits = logits("tomatoes", maxLogit),
      classIds = classIds,
      greenFraction = 0.0f
    )

    val topConfidence = probs.max()
    assertEquals(
      "The peak class must still be the answer",
      "tomatoes",
      classIds[probs.indices.maxByOrNull { probs[it] }!!]
    )
    assertTrue(
      "Real produce must stay above 75 %, got ${topConfidence * 100}%",
      topConfidence > 0.75f
    )

    assertTrue(
      LiteRtProduceClassifier.isProduceLikely(
        maxRawLogit = maxLogit,
        topConfidence = topConfidence,
        letterCount = 0,
        textLineCount = 0
      )
    )
  }

  @Test
  fun `the probability mass never exceeds one, so the OOD sink always keeps its share`() {
    for (top in listOf(0f, 3.9f, 7.2f, 13f, 18.5f, 30f)) {
      val probs = LiteRtProduceClassifier.openSetProbabilities(
        rawLogits = logits("tomatoes", top),
        classIds = classIds,
        greenFraction = 0.5f
      )
      val sum = probs.sum()
      assertTrue("Probabilities sum to $sum at top logit $top", sum > 0f && sum < 1.0f)
    }
  }

  @Test
  fun `lettuce on a green photo is not penalised`() {
    val green = LiteRtProduceClassifier.openSetProbabilities(
      rawLogits = logits("lettuce", 14.0f),
      classIds = classIds,
      greenFraction = 0.45f
    )
    val grey = LiteRtProduceClassifier.openSetProbabilities(
      rawLogits = logits("lettuce", 14.0f),
      classIds = classIds,
      greenFraction = 0.0f
    )
    val i = classIds.indexOf("lettuce")
    assertTrue("A green salad must read as salad", green[i] > 0.75f)
    assertTrue("The same logits with no green must be handicapped", grey[i] < green[i])
  }

  @Test
  fun `a weak head peak is rejected even on a photo with no printed text`() {
    val probs = LiteRtProduceClassifier.openSetProbabilities(
      rawLogits = logits("potatoes", 4.5f),
      classIds = classIds,
      greenFraction = 0.0f
    )
    assertFalse(
      "A 4.5 logit is a guess, not a recognition",
      LiteRtProduceClassifier.isProduceLikely(
        maxRawLogit = 4.5f,
        topConfidence = probs.max(),
        letterCount = 0,
        textLineCount = 0
      )
    )
  }

  @Test
  fun `a household's own confirmed photo outranks every guard`() {
    // The user taught the app this exact jar of sprouts; a near-identical match wins outright.
    assertTrue(
      LiteRtProduceClassifier.isProduceLikely(
        maxRawLogit = 3.9f,
        topConfidence = 0.02f,
        letterCount = 85,
        textLineCount = 6,
        bestKnnSim = 0.91f
      )
    )
  }
}

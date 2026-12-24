package pl.spizarnia.app.domain

/**
 * Tokens in the text of a structured recipe step (recipe v2):
 *
 *   {i:key}         an ingredient of the recipe, by key: shown with its (scaled) quantity
 *   {i:key|form}    the same, in the inflected form the author wrote ("Podsmaż {i:onion|cebulę}")
 *   {q:1800 ml}     a free quantity that scales with the servings (water, stock)
 *
 * Pure parser; rendering (scaling, rounding, chips) builds on [parse]. The JS twin is
 * lib/recipe-render.js (parseStepText / tokenProblems / tokenSignature): keep them in step.
 */
sealed interface StepSegment {
  /** Plain text, including any malformed token, which is shown as written. */
  data class Text(val text: String) : StepSegment

  /** [form] is blank when the token has none (then the ingredient's name is shown). */
  data class Ingredient(val key: String, val form: String = "") : StepSegment

  data class Quantity(val amount: Double, val unitCode: String) : StepSegment
}

object StepTokens {
  private val TOKEN_RX = Regex("\\{([a-z]):([^{}]*)\\}")
  private val KEY_RX = Regex("^[a-z0-9_]{1,60}$")
  private val QTY_RX = Regex("^(\\d+(?:\\.\\d+)?) ([a-z]+)$")

  /** Splits [text] into segments; adjacent text is merged, malformed tokens stay text. */
  fun parse(text: String): List<StepSegment> {
    val out = ArrayList<StepSegment>()
    val buffer = StringBuilder()
    fun flush() {
      if (buffer.isNotEmpty()) {
        out += StepSegment.Text(buffer.toString())
        buffer.setLength(0)
      }
    }
    var last = 0
    for (m in TOKEN_RX.findAll(text)) {
      buffer.append(text, last, m.range.first)
      last = m.range.last + 1
      val token = token(m.groupValues[1], m.groupValues[2])
      if (token == null) {
        buffer.append(m.value)
      } else {
        flush()
        out += token
      }
    }
    buffer.append(text, last, text.length)
    flush()
    return out
  }

  private fun token(kind: String, body: String): StepSegment? = when (kind) {
    "i" -> {
      val bar = body.indexOf('|')
      val key = (if (bar < 0) body else body.substring(0, bar)).trim()
      val form = if (bar < 0) "" else body.substring(bar + 1).trim()
      if (!KEY_RX.matches(key) || (bar >= 0 && form.isEmpty())) null else StepSegment.Ingredient(key, form)
    }
    "q" -> QTY_RX.matchEntire(body.trim())?.let { m ->
      val amount = m.groupValues[1].toDoubleOrNull()
      if (amount == null || amount <= 0.0) null else StepSegment.Quantity(amount, m.groupValues[2])
    }
    else -> null
  }

  /** Malformed tokens and stray braces; empty when the text is well formed. */
  fun problems(text: String): List<String> {
    val out = ArrayList<String>()
    for (m in TOKEN_RX.findAll(text)) {
      if (token(m.groupValues[1], m.groupValues[2]) == null) out += "malformed token ${m.value}"
    }
    if (TOKEN_RX.replace(text, "").any { it == '{' || it == '}' }) out += "unbalanced { or } in step text"
    return out
  }

  /** Ingredient keys the text mentions, in order (with repeats). */
  fun ingredientKeys(text: String): List<String> =
    parse(text).filterIsInstance<StepSegment.Ingredient>().map { it.key }

  /**
   * What the PL and UK text of one step must agree on: ingredient keys and free quantities, sorted
   * (forms are per language and not compared).
   */
  fun signature(text: String): List<String> =
    parse(text).mapNotNull {
      when (it) {
        is StepSegment.Ingredient -> "i:${it.key}"
        is StepSegment.Quantity -> "q:${formatAmount(it.amount)} ${it.unitCode}"
        is StepSegment.Text -> null
      }
    }.sorted()

  /** The amount as JS prints a number: 1800, 0.5. */
  private fun formatAmount(v: Double): String =
    if (v % 1.0 == 0.0 && kotlin.math.abs(v) < 1e15) v.toLong().toString() else v.toString()
}

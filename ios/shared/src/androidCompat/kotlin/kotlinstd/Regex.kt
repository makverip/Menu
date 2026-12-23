package kotlin.text

/** java.util.regex, as far as the shared code uses it: one matcher asked about many texts. */
class Pattern internal constructor(private val regex: Regex) {
  fun matcher(text: CharSequence) = Matcher(regex, text)
}

class Matcher internal constructor(private val regex: Regex, private var text: CharSequence) {
  private var from = 0

  fun reset(text: CharSequence): Matcher = apply {
    this.text = text
    from = 0
  }

  fun find(): Boolean {
    if (from > text.length) return false
    val found = regex.find(text, from) ?: return false.also { from = text.length + 1 }
    from = if (found.value.isEmpty()) found.range.first + 1 else found.range.last + 1
    return true
  }
}

fun Regex.toPattern(): Pattern = Pattern(this)

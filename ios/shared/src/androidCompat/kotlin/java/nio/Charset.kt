package java.nio.charset

/** The app reads and writes UTF-8 (and its ASCII subset) only. */
class Charset internal constructor(private val name: String) {
  override fun toString() = name
}

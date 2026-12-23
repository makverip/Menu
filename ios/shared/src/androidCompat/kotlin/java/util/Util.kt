package java.util

import kotlin.io.encoding.Base64 as KotlinBase64
import platform.Foundation.NSLocale
import platform.Foundation.NSUUID
import platform.Foundation.currentLocale
import platform.Foundation.decimalSeparator as systemSeparator
import platform.Foundation.languageCode

class Locale(val language: String, internal val decimalSeparator: String = if (language in COMMA_LANGUAGES) "," else ".") {
  fun toLanguageTag(): String = language.ifEmpty { "und" }

  companion object {
    private val COMMA_LANGUAGES get() = setOf("pl", "uk", "de")
    val ROOT = Locale("", ".")
    val US = Locale("en", ".")
    val ENGLISH = Locale("en", ".")
    val GERMANY = Locale("de", ",")
    fun forLanguageTag(tag: String) = Locale(tag.substringBefore('-'))
    fun getDefault(): Locale = NSLocale.currentLocale.let { Locale(it.languageCode, it.systemSeparator) }
  }
}

class UUID private constructor(private val text: String) {
  override fun toString() = text
  override fun equals(other: Any?) = other is UUID && other.text == text
  override fun hashCode() = text.hashCode()

  companion object {
    fun randomUUID() = UUID(NSUUID().UUIDString.lowercase())
  }
}

class Date(val time: Long = System.currentTimeMillis())

object Base64 {
  class Encoder internal constructor() {
    fun encodeToString(bytes: ByteArray): String = KotlinBase64.Default.encode(bytes)
  }
  class Decoder internal constructor() {
    fun decode(text: String): ByteArray = KotlinBase64.Default.decode(text)
  }
  fun getEncoder() = Encoder()
  fun getDecoder() = Decoder()
}

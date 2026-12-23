package android.net

import java.io.File

class Uri private constructor(private val text: String) {
  internal val file: File? get() = if (text.startsWith("file://")) File(text.removePrefix("file://")) else null

  override fun toString() = text
  override fun equals(other: Any?) = other is Uri && other.text == text
  override fun hashCode() = text.hashCode()

  companion object {
    fun parse(text: String) = Uri(text)
    fun fromFile(file: File) = Uri("file://${file.path}")
  }
}

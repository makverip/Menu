package pl.spizarnia.app.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** The most the app reads into memory from the network: a photo, and a text (offers, family, products). */
const val MAX_PHOTO_BYTES = 8 * 1024 * 1024
const val MAX_TEXT_BYTES = 16 * 1024 * 1024

/** Everything in the stream, or an [IOException] as soon as it turns out larger than [limit]. */
fun InputStream.readAtMost(limit: Int): ByteArray {
  val out = ByteArrayOutputStream()
  val buf = ByteArray(16 * 1024)
  while (true) {
    val n = read(buf)
    if (n < 0) return out.toByteArray()
    if (out.size() + n > limit) throw IOException("More than $limit bytes")
    out.write(buf, 0, n)
  }
}

/** The body of an answer as text, closing the stream. */
fun InputStream.readTextAtMost(limit: Int = MAX_TEXT_BYTES): String = use { it.readAtMost(limit).toString(Charsets.UTF_8) }

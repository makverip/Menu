package java.io

import java.nio.charset.Charset

abstract class InputStream : AutoCloseable {
  abstract fun read(): Int
  open fun read(into: ByteArray): Int = read(into, 0, into.size)
  abstract fun read(into: ByteArray, offset: Int, length: Int): Int
  abstract fun readBytes(): ByteArray
  override fun close() {}

  fun buffered(): InputStream = this
  fun bufferedReader(charset: Charset = Charsets.UTF_8): BufferedReader = BufferedReader(readBytes().decodeToString())
  fun copyTo(out: OutputStream): Long = readBytes().let { out.write(it); it.size.toLong() }
}

class ByteArrayInputStream(private val bytes: ByteArray) : InputStream() {
  private var position = 0
  override fun read(): Int = if (position < bytes.size) bytes[position++].toInt() and 0xFF else -1
  override fun read(into: ByteArray, offset: Int, length: Int): Int {
    if (position >= bytes.size) return -1
    val n = minOf(length, bytes.size - position)
    bytes.copyInto(into, offset, position, position + n)
    position += n
    return n
  }

  override fun readBytes(): ByteArray =
    (if (position == 0) bytes else bytes.copyOfRange(position, bytes.size)).also { position = bytes.size }
}

class BufferedReader(private val text: String) : AutoCloseable {
  fun readText(): String = text
  fun <T> useLines(block: (Sequence<String>) -> T): T = block(text.lineSequence())
  override fun close() {}
}

abstract class OutputStream : AutoCloseable {
  abstract fun write(byte: Int)
  open fun write(bytes: ByteArray) = write(bytes, 0, bytes.size)
  abstract fun write(bytes: ByteArray, offset: Int, length: Int)
  open fun flush() {}
  override fun close() {}
  fun buffered(): OutputStream = this
}

open class ByteArrayOutputStream(capacity: Int = 1024) : OutputStream() {
  private var bytes = ByteArray(capacity)
  private var count = 0

  private fun reserve(more: Int) {
    if (count + more > bytes.size) bytes = bytes.copyOf(maxOf(bytes.size * 2, count + more))
  }

  override fun write(byte: Int) {
    reserve(1)
    bytes[count++] = byte.toByte()
  }

  override fun write(bytes: ByteArray, offset: Int, length: Int) {
    reserve(length)
    bytes.copyInto(this.bytes, count, offset, offset + length)
    count += length
  }

  fun size(): Int = count
  fun toByteArray(): ByteArray = bytes.copyOf(count)
}

/** Big-endian, as on the JVM. */
class DataInputStream(private val input: InputStream) : AutoCloseable {
  private fun byte(): Int = input.read().also { if (it < 0) throw IOException("End of file") }
  fun readInt(): Int = (byte() shl 24) or (byte() shl 16) or (byte() shl 8) or byte()
  fun readFloat(): Float = Float.fromBits(readInt())
  fun readUTF(): String {
    val length = (byte() shl 8) or byte()
    return ByteArray(length) { byte().toByte() }.decodeToString()
  }
  override fun close() = input.close()
}

class DataOutputStream(private val out: OutputStream) : AutoCloseable {
  fun writeInt(v: Int) {
    out.write(v ushr 24)
    out.write(v ushr 16)
    out.write(v ushr 8)
    out.write(v)
  }
  fun writeFloat(v: Float) = writeInt(v.toRawBits())
  fun writeUTF(text: String) {
    val bytes = text.encodeToByteArray()
    out.write(bytes.size ushr 8)
    out.write(bytes.size)
    out.write(bytes)
  }
  override fun close() = out.close()
}

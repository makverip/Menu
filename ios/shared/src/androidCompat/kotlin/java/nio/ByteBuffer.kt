package java.nio

import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.native.HiddenFromObjC

class ByteOrder private constructor(private val name: String) {
  override fun toString() = name

  companion object {
    // Apple's C headers have macros with these two names, so Swift must not see them.
    @HiddenFromObjC
    val BIG_ENDIAN = ByteOrder("BIG_ENDIAN")
    @HiddenFromObjC
    val LITTLE_ENDIAN = ByteOrder("LITTLE_ENDIAN")

    /** Every iPhone is little-endian. */
    fun nativeOrder() = LITTLE_ENDIAN
  }
}

/** A little-endian buffer: what the produce model's files and tensors use. */
class ByteBuffer private constructor(internal val bytes: ByteArray) {
  private var position = 0
  private var order = ByteOrder.BIG_ENDIAN

  fun order(order: ByteOrder): ByteBuffer = apply { this.order = order }
  fun rewind(): ByteBuffer = apply { position = 0 }
  fun get(into: ByteArray): ByteBuffer = apply {
    bytes.copyInto(into, 0, position, position + into.size)
    position += into.size
  }
  fun put(from: ByteArray): ByteBuffer = apply {
    from.copyInto(bytes, position)
    position += from.size
  }

  val int: Int
    get() {
      check(order === ByteOrder.LITTLE_ENDIAN) { "Only little-endian buffers are supported" }
      val p = position
      position += 4
      return (bytes[p].toInt() and 0xFF) or
        ((bytes[p + 1].toInt() and 0xFF) shl 8) or
        ((bytes[p + 2].toInt() and 0xFF) shl 16) or
        ((bytes[p + 3].toInt() and 0xFF) shl 24)
    }

  val float: Float get() = Float.fromBits(int)

  fun putInt(v: Int): ByteBuffer = apply {
    check(order === ByteOrder.LITTLE_ENDIAN) { "Only little-endian buffers are supported" }
    bytes[position++] = v.toByte()
    bytes[position++] = (v shr 8).toByte()
    bytes[position++] = (v shr 16).toByte()
    bytes[position++] = (v shr 24).toByte()
  }

  fun putFloat(v: Float): ByteBuffer = putInt(v.toRawBits())

  companion object {
    fun wrap(bytes: ByteArray) = ByteBuffer(bytes)
    fun allocateDirect(size: Int) = ByteBuffer(ByteArray(size))
  }
}

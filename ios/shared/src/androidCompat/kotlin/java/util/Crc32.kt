package java.util.zip

class CRC32 {
  private var crc = -1

  fun update(bytes: ByteArray) {
    for (b in bytes) crc = TABLE[(crc xor b.toInt()) and 0xFF] xor (crc ushr 8)
  }

  val value: Long get() = crc.inv().toLong() and 0xFFFFFFFFL

  private companion object {
    val TABLE = IntArray(256) { n ->
      var c = n
      repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
      c
    }
  }
}

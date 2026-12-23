package org.tensorflow.lite

import java.io.toByteArray
import java.io.toNSData
import java.nio.ByteBuffer
import java.nio.ByteOrder
import pl.spizarnia.app.ios.IosPlatform
import pl.spizarnia.app.ios.TensorModel

/** Runs the produce model. TensorFlow Lite itself is called from Swift (ios/app/Sources/ProduceModel.swift). */
class Interpreter(model: ByteBuffer, options: Options) {
  class Options {
    internal var threads = 1
    fun setNumThreads(n: Int): Options = apply { threads = n }
  }

  private val native: TensorModel =
    IosPlatform.openModel?.invoke(model.bytes.toNSData(), options.threads) ?: error("The produce model did not load")

  /** One picture in, one row of numbers out. */
  fun run(input: ByteBuffer, output: Array<FloatArray>) {
    val row = native.run(input.bytes.toNSData())?.toByteArray() ?: error("The produce model failed")
    val numbers = ByteBuffer.wrap(row).order(ByteOrder.LITTLE_ENDIAN)
    check(row.size == output[0].size * 4) { "The produce model answered with ${row.size} bytes" }
    for (i in output[0].indices) output[0][i] = numbers.float
  }

  fun close() {}
}

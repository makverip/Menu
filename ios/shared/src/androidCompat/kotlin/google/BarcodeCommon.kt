package com.google.mlkit.vision.barcode.common

class Barcode(val rawValue: String?) {
  companion object {
    const val FORMAT_EAN_13 = 32
    const val FORMAT_EAN_8 = 64
    const val FORMAT_UPC_A = 512
    const val FORMAT_UPC_E = 1024
  }
}

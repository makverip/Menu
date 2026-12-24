package com.google.mlkit.vision.barcode

import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import platform.Vision.VNBarcodeObservation
import platform.Vision.VNBarcodeSymbologyEAN13
import platform.Vision.VNBarcodeSymbologyEAN8
import platform.Vision.VNBarcodeSymbologyUPCE
import platform.Vision.VNDetectBarcodesRequest

class BarcodeScannerOptions private constructor() {
  class Builder {
    fun setBarcodeFormats(first: Int, vararg more: Int) = this
    fun build() = BarcodeScannerOptions()
  }
}

/** Reads the barcodes of groceries: EAN-13 (UPC-A is an EAN-13 that starts with 0), EAN-8 and UPC-E. */
class BarcodeScanner internal constructor() {
  fun process(image: InputImage): Task<List<Barcode>> = Task {
    val request = VNDetectBarcodesRequest().apply {
      symbologies = listOf(VNBarcodeSymbologyEAN13, VNBarcodeSymbologyEAN8, VNBarcodeSymbologyUPCE)
    }
    image.perform(request)
    request.results.orEmpty().map { Barcode((it as VNBarcodeObservation).payloadStringValue) }
  }

  fun close() {}
}

object BarcodeScanning {
  fun getClient(options: BarcodeScannerOptions) = BarcodeScanner()
}

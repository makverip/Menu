package pl.spizarnia.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BarcodeCheckTest {

  @Test
  fun `real barcodes pass`() {
    // EAN-13, EAN-8, UPC-A, the same with a zero in front, and the short American code.
    for (code in listOf("5900397731837", "4006381333931", "96385074", "036000291452", "0036000291452", "01234565")) {
      assertTrue(code, OpenFoodFactsRepository.isPossibleBarcode(code))
    }
  }

  @Test
  fun `one wrong or missing digit is noticed`() {
    for (code in listOf("4006381333932", "4006381333", "96385075", "036000291453", "")) {
      assertFalse(code, OpenFoodFactsRepository.isPossibleBarcode(code))
    }
  }
}

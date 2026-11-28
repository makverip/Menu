package pl.spizarnia.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenFoodFactsQuantityTest {

  private fun q(raw: String) = OpenFoodFactsRepository.parseOffQuantity(raw)

  @Test
  fun `parses common Open Food Facts quantity strings`() {
    assertEquals(500.0 to "g", q("500 g"))
    assertEquals(1500.0 to "g", q("1,5 kg"))
    assertEquals(1000.0 to "ml", q("1 l"))
    assertEquals(330.0 to "ml", q("33 cl"))
    assertEquals(10.0 to "pcs", q("10 szt"))
    // multipacks keep the size of one pack
    assertEquals(1500.0 to "ml", q("6 x 1,5 l"))
  }

  @Test
  fun `unknown quantity yields no unit`() {
    val (qty, unit) = q("duże opakowanie")
    assertEquals(0.0, qty, 0.0)
    assertNull(unit)
  }
}

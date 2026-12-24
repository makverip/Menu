package pl.spizarnia.app.data

import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoundedReadTest {

  @Test
  fun `an answer up to the limit is read whole`() {
    val text = "żółw ".repeat(10_000)
    val bytes = text.toByteArray()
    assertEquals(text, ByteArrayInputStream(bytes).readTextAtMost(bytes.size))
  }

  @Test
  fun `a larger answer is refused`() {
    val result = runCatching { ByteArrayInputStream(ByteArray(100_001)).readAtMost(100_000) }
    assertTrue(result.exceptionOrNull() is IOException)
  }
}

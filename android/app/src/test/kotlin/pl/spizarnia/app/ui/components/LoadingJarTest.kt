package pl.spizarnia.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadingJarTest {

  @Test
  fun `the filling starts from the picture on the splash screen`() {
    val first = jarFillAt(0)
    assertEquals(LOGO_LEVEL, first.level, 0f)
    assertEquals(1f, first.alpha, 0f)
    assertEquals("still while the system takes its splash screen off", LOGO_LEVEL, jarFillAt(350).level, 0f)
    assertTrue("then it goes up", jarFillAt(800).level > LOGO_LEVEL)
  }

  @Test
  fun `the jar fills, empties and fills again`() {
    val frames = (0L..5000L step 16).map { jarFillAt(it) }
    assertTrue(frames.all { it.level in 0f..1.0001f && it.alpha in 0f..1f })
    val full = frames.indexOfFirst { it.level > 0.999f && it.alpha == 1f }
    val empty = frames.indexOfFirst { it.alpha == 0f }
    val again = frames.withIndex().indexOfFirst { (i, f) -> i > empty && f.level > 0.9f && f.alpha == 1f }
    assertTrue("full=$full empty=$empty again=$again", full in 1 until empty && empty < again)
  }

  @Test
  fun `the level never drops while it can be seen`() {
    var before = jarFillAt(0)
    for (ms in 16L..5000L step 16) {
      val now = jarFillAt(ms)
      if (now.alpha > 0f && before.alpha > 0f) assertTrue("at $ms ms", now.level >= before.level)
      before = now
    }
  }
}

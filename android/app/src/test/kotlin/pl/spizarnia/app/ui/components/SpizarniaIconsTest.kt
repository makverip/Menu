package pl.spizarnia.app.ui.components

import androidx.compose.ui.graphics.vector.ImageVector
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.AisleCategory

class SpizarniaIconsTest {

  /** Every no-arg `ImageVector` property is a `PathParser` call site — force each one to build. */
  @Test
  fun `every SpizarniaIcons property builds without PathParser exceptions`() {
    var checked = 0
    for (method in SpizarniaIcons::class.java.methods) {
      if (method.declaringClass != SpizarniaIcons::class.java) continue
      if (method.returnType != ImageVector::class.java) continue
      if (method.parameterTypes.isNotEmpty()) continue
      val icon = method.invoke(SpizarniaIcons) as ImageVector
      assertNotNull(icon)
      checked++
    }
    assertTrue("Expected to find SpizarniaIcons properties via reflection", checked > 0)
  }

  @Test
  fun `forAisle resolves a built icon for every AisleCategory`() {
    for (aisle in AisleCategory.entries) {
      assertNotNull(SpizarniaIcons.forAisle(aisle))
    }
  }
}

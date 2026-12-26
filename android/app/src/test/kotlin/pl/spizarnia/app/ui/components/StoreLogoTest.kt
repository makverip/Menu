package pl.spizarnia.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog

class StoreLogoTest {

  @Test
  fun `every shop has a logo of its own`() {
    val logos = SeedCatalog.stores.associate { it.id to storeLogoRes(it.id) }
    assertEquals(logos.toString(), SeedCatalog.stores.size, logos.values.toSet().size)
  }
}

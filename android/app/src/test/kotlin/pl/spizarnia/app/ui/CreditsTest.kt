package pl.spizarnia.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.CanonicalPhotoCatalog
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.ui.components.Credits

class CreditsTest {

  private fun commonsFile(url: String): String? =
    url.substringAfter("commons.wikimedia.org/wiki/Special:FilePath/", "").substringBefore('?').ifEmpty { null }

  @Test
  fun `every product photo from Wikimedia Commons has its author in the app`() {
    val shown = SeedCatalog.ingredients.mapNotNull { i -> commonsFile(CanonicalPhotoCatalog.photoUrlFor(i.id))?.let { i.id to it } }.toMap()
    val credited = Credits.PHOTOS.flatMap { p -> p.productIds.map { it to p.file } }.toMap()
    assertTrue(shown.size > 20)
    assertEquals(shown.toList().sortedBy { it.first }, credited.toList().sortedBy { it.first })
    assertTrue(Credits.PHOTOS.all { it.author.isNotBlank() && it.licence.isNotBlank() })
  }

  @Test
  fun `no photo needs a licence text the app does not carry`() {
    val allowed = Regex("CC0|Public domain|CC BY(-SA)? [234]\\.\\d")
    assertEquals(emptyList<String>(), Credits.PHOTOS.filterNot { allowed.matches(it.licence) }.map { it.file })
  }

  @Test
  fun `the licence texts are in the app`() {
    val assets = listOf(File("src/main/assets"), File("app/src/main/assets")).first { it.isDirectory }
    for ((name, asset) in Credits.TEXTS) assertTrue("$name is missing", File(assets, asset).length() > 900)
  }
}

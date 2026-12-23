package pl.spizarnia.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.ui.components.DataSourceLinks
import pl.spizarnia.app.ui.i18n.stringsFor

class DataSourceLinksTest {

  private val odbl = "https://opendatacommons.org/licenses/odbl/1-0/"
  private val ccBySa = "https://creativecommons.org/licenses/by-sa/3.0/"
  private val off = "https://world.openfoodfacts.org"
  private val commons = "https://commons.wikimedia.org"

  @Test
  fun everyLanguageLinksBothRequiredLicences() {
    for (lang in AppLanguage.entries) {
      val body = stringsFor(lang).openDataLicensesBody
      val urls = DataSourceLinks.spans(body).map { it.url }
      // If a translation edit drops or renames a licence name, the link silently disappears: fail here instead.
      assertTrue("$lang: ODbL link missing", odbl in urls)
      assertTrue("$lang: CC BY-SA link missing", ccBySa in urls)
      assertTrue("$lang: Open Food Facts link missing", off in urls)
      assertTrue("$lang: Wikimedia Commons link missing", commons in urls)
    }
  }

  @Test
  fun spansPointAtTheTermText() {
    val body = stringsFor(AppLanguage.PL).openDataLicensesBody
    val spans = DataSourceLinks.spans(body)
    for (s in spans) {
      val expected = DataSourceLinks.TERMS.first { it.second == s.url }.first
      assertEquals(expected, body.substring(s.start, s.end))
    }
  }

  @Test
  fun spansAreOrderedAndFindRepeatedTerms() {
    val spans = DataSourceLinks.spans("Open Food Facts, ODbL 1.0. Open Food Facts, CC BY-SA 3.0.")
    assertEquals(listOf(off, odbl, off, ccBySa), spans.map { it.url })
    assertEquals(spans.map { it.start }, spans.map { it.start }.sorted())
  }

  @Test
  fun textWithoutTermsHasNoLinks() {
    assertTrue(DataSourceLinks.spans("Brak źródeł").isEmpty())
  }
}

package pl.spizarnia.app.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.StorePromo

class PromoTermsTest {

  private fun subtitle(title: String, packQty: Double, unit: String, label: String, lang: AppLanguage) = promoSubtitle(
    StorePromo("x", "kaufland", "", title, title, packQty, unit, 1.89, 1.89, 0, label), lang
  )

  @Test
  fun `loose goods say what weight their price is for`() {
    assertEquals("за 100 г · Від 28.12", subtitle("Ser Gouda za 100 g", 100.0, "g", "Od 28.12", AppLanguage.UK))
    assertEquals("za 100 g · Od 28.12", subtitle("Ser Gouda za 100 g", 100.0, "g", "Od 28.12", AppLanguage.PL))
    assertEquals("за 1 кг · До 03.01", subtitle("Cytryna za 1 kg", 1000.0, "g", "Do 03.01", AppLanguage.UK))
    assertEquals("за 1 кг · До 03.01", subtitle("Melon kg", 1000.0, "g", "Do 03.01", AppLanguage.UK))
  }

  @Test
  fun `the days of an offer in English and Russian`() {
    assertEquals(listOf("From 28.12", "Until 03.01"), listOf("Od 28.12", "Do 03.01").map(stringsFor(AppLanguage.EN)::offerDay))
    assertEquals(listOf("С 28.12", "До 03.01"), listOf("Od 28.12", "Do 03.01").map(stringsFor(AppLanguage.RU)::offerDay))
  }

  @Test
  fun `a pack of a kilogram is a pack`() {
    assertEquals("До 03.01", subtitle("Mąka Lubella 1 kg", 1000.0, "g", "Do 03.01", AppLanguage.UK))
    assertEquals("Do 03.01", subtitle("Czekolada 100 g", 100.0, "g", "Do 03.01", AppLanguage.PL))
    assertEquals("Газетка тижня", subtitle("Mango", 1.0, "pcs", "Gazetka tygodnia", AppLanguage.UK))
  }
}

package pl.spizarnia.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {

  @Test
  fun `the first start speaks the language of the phone`() {
    assertEquals(AppLanguage.UK, AppLanguage.forPhone("uk"))
    assertEquals(AppLanguage.RU, AppLanguage.forPhone("ru"))
    assertEquals(AppLanguage.RU, AppLanguage.forPhone("be"))
    assertEquals(AppLanguage.PL, AppLanguage.forPhone("pl"))
    assertEquals(AppLanguage.EN, AppLanguage.forPhone("en"))
    // The shops are Polish: any other language is likelier to know the words from there.
    assertEquals(AppLanguage.PL, AppLanguage.forPhone("de"))
    assertEquals(AppLanguage.PL, AppLanguage.forPhone(""))
  }

  @Test
  fun `pick falls back EN to PL and RU to UK when translation is absent`() {
    assertEquals("Rosół", AppLanguage.EN.pick(pl = "Rosół", uk = "Росіл", en = "", ru = ""))
    assertEquals("Chicken broth", AppLanguage.EN.pick(pl = "Rosół", uk = "Росіл", en = "Chicken broth", ru = ""))
    assertEquals("Росіл", AppLanguage.RU.pick(pl = "Rosół", uk = "Росіл", en = "", ru = ""))
    assertEquals("Бульон", AppLanguage.RU.pick(pl = "Rosół", uk = "Росіл", en = "", ru = "Бульон"))
  }
}

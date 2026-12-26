package pl.spizarnia.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {

  @Test
  fun `the first start speaks the language of the phone`() {
    assertEquals(AppLanguage.UK, AppLanguage.forPhone("uk"))
    assertEquals(AppLanguage.UK, AppLanguage.forPhone("ru"))
    assertEquals(AppLanguage.PL, AppLanguage.forPhone("pl"))
    // The shops are Polish: any other language is likelier to know the words from there.
    assertEquals(AppLanguage.PL, AppLanguage.forPhone("en"))
    assertEquals(AppLanguage.PL, AppLanguage.forPhone(""))
  }
}

package pl.spizarnia.app.timers

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.spizarnia.app.domain.CookingTimers
import pl.spizarnia.app.domain.TimerAlarms
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.ui.i18n.PlStrings
import pl.spizarnia.app.ui.i18n.UkStrings

class TimerTextsTest {

  private val t0 = 5_000_000L
  private val session = CookingTimers.newSession("rec_nalesniki", 2, t0)

  @Test
  fun `ring notification names the dish and the timer, in both languages`() {
    val s = CookingTimers.start(session, "s3", "s3", 2, minSec = 90, labelPl = "Jedna strona", labelUk = "Один бік", now = t0)
    val t = s.timers.single()
    assertEquals("Налисники · Один бік", TimerTexts.ringTitle("Налисники", t, AppLanguage.UK))
    assertEquals("Naleśniki · Jedna strona", TimerTexts.ringTitle("Naleśniki", t, AppLanguage.PL))
    assertEquals("Час вийшов", TimerTexts.ringText(t, t0 + 90_000, AppLanguage.UK))
    assertEquals("Czas minął", TimerTexts.ringText(t, t0 + 90_000, AppLanguage.PL))
  }

  @Test
  fun `a timer without a label is named after its step, and a missing dish is left out`() {
    val s = CookingTimers.start(session, "s5", "s5", 4, minSec = 60, now = t0)
    val t = s.timers.single()
    assertEquals("Борщ · Крок 5", TimerTexts.ringTitle("Борщ", t, AppLanguage.UK))
    assertEquals("Krok 5", TimerTexts.ringTitle("", t, AppLanguage.PL))
  }

  @Test
  fun `the range maximum rings as a reminder`() {
    val s = CookingTimers.start(session, "a", "s2", 1, minSec = 480, maxSec = 600, labelUk = "Паста", now = t0)
    val t = s.timers.single()
    assertEquals(UkStrings.timerReminderTitle, TimerTexts.ringText(t, t0 + 600_000, AppLanguage.UK))
    assertEquals(PlStrings.timerReminderTitle, TimerTexts.ringText(t, t0 + 600_000, AppLanguage.PL))
  }

  @Test
  fun `ongoing line shows the nearest timer and how many more run`() {
    var s = CookingTimers.start(session, "a", "s2", 1, minSec = 600, labelPl = "Sos", labelUk = "Соус", now = t0)
    s = CookingTimers.start(s, "b", "s3", 2, minSec = 120, labelPl = "Makaron", labelUk = "Макарони", now = t0)
    val focus = TimerAlarms.ongoingFocus(s, t0 + 1_000)!!
    assertEquals("Макарони  +1", TimerTexts.ongoingText(focus, t0 + 1_000, AppLanguage.UK))
    assertEquals("Makaron  +1", TimerTexts.ongoingText(focus, t0 + 1_000, AppLanguage.PL))
    val ringing = TimerAlarms.ongoingFocus(s, t0 + 121_000)!!
    assertEquals("Makaron · Czas minął  +1", TimerTexts.ongoingText(ringing, t0 + 121_000, AppLanguage.PL))
  }

  @Test
  fun `prepare-ahead reminder title`() {
    assertEquals("Можна готувати: Хумус", TimerTexts.prepReadyTitle("Хумус", AppLanguage.UK))
    assertEquals("Można gotować: Hummus", TimerTexts.prepReadyTitle("Hummus", AppLanguage.PL))
  }

  @Test
  fun `lead times read naturally`() {
    assertEquals("за 8 год", UkStrings.prepAheadLead(480))
    assertEquals("8 godz. wcześniej", PlStrings.prepAheadLead(480))
    assertEquals("Нагадати через 1 год 30 хв", UkStrings.prepAheadRemindBtn(90))
    assertEquals("Przypomnij za 45 min", PlStrings.prepAheadRemindBtn(45))
  }
}

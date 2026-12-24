package pl.spizarnia.app.timers

import pl.spizarnia.app.domain.CookingTimer
import pl.spizarnia.app.domain.OngoingFocus
import pl.spizarnia.app.domain.TimerAlarms
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.ui.i18n.stringsFor

/** Texts of the timer notifications and the in-app alert, in the app's language (pure, unit-tested). */
object TimerTexts {

  /** The timer's own label, or "Krok N" when the step has none. */
  fun label(timer: CookingTimer, lang: AppLanguage): String =
    timer.label(lang).ifBlank { stringsFor(lang).timerDefaultLabel(timer.stepIndex + 1) }

  /** "Налисники · Один бік": the dish, then the timer. */
  fun ringTitle(dish: String, timer: CookingTimer, lang: AppLanguage): String =
    listOf(dish.trim(), label(timer, lang)).filter { it.isNotBlank() }.joinToString(" · ")

  /** "Час вийшов", or "Перевірте, чи готово" when a range ("8–10 min") reached its maximum. */
  fun ringText(timer: CookingTimer, now: Long, lang: AppLanguage): String {
    val str = stringsFor(lang)
    return if (TimerAlarms.isReminderRing(timer, now)) str.timerReminderTitle else str.timerNotifDoneText
  }

  /** "Час вийшов 12 хв тому", for a ring that came too late to ring. */
  fun missedText(ringStart: Long, now: Long, lang: AppLanguage): String {
    val str = stringsFor(lang)
    return str.timerMissedText(str.durationShort(((now - ringStart) / 60_000L).toInt().coerceAtLeast(1)))
  }

  /** The ongoing notification's line: the nearest timer's label, "+N" for the other active ones. */
  fun ongoingText(focus: OngoingFocus, now: Long, lang: AppLanguage): String {
    val base = if (focus.ringing) {
      "${label(focus.timer, lang)} · ${ringText(focus.timer, now, lang)}"
    } else {
      label(focus.timer, lang)
    }
    return if (focus.others > 0) "$base  +${focus.others}" else base
  }

  /** "Можна готувати: Хумус" for the prepare-ahead reminder. */
  fun prepReadyTitle(dish: String, lang: AppLanguage): String = stringsFor(lang).prepReadyNotifTitle(dish.trim())
}

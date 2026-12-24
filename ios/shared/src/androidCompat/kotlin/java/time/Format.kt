package java.time.format

import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale

class DateTimeParseException(message: String) : RuntimeException(message)

/** Patterns made of yyyy, MM, dd, d, HH, mm, ss and the full English month name (MMMM). */
class DateTimeFormatter private constructor(private val parts: List<String>) {

  internal fun format(date: LocalDate, time: LocalTime?): String = parts.joinToString("") { part ->
    fun of(value: Int) = value.toString().padStart(part.length, '0')
    fun clock() = time ?: throw DateTimeException("A date alone has no '$part'")
    when (part) {
      "yyyy" -> of(date.year)
      "MMMM" -> MONTHS[date.monthValue - 1]
      "MM", "M" -> of(date.monthValue)
      "dd", "d" -> of(date.dayOfMonth)
      "HH", "H" -> of(clock().hour)
      "mm" -> of(clock().minute)
      "ss" -> of(clock().second)
      else -> part
    }
  }

  internal fun parse(text: String): LocalDateTime? {
    val found = HashMap<Char, Int>()
    var at = 0
    for (part in parts) {
      if (part[0] !in LETTERS) {
        if (!text.startsWith(part, at)) return null
        at += part.length
        continue
      }
      if (part == "MMMM") {
        val month = MONTHS.indexOfFirst { text.startsWith(it, at) }
        if (month < 0) return null
        found['M'] = month + 1
        at += MONTHS[month].length
        continue
      }
      // A single letter takes one or two digits, a longer run exactly as many as it has letters.
      val digits = text.drop(at).takeWhile { it in '0'..'9' }.take(if (part.length == 1) 2 else part.length)
      if (digits.isEmpty() || digits.length < part.length) return null
      found[part[0]] = digits.toInt()
      at += digits.length
    }
    if (at != text.length) return null
    return try {
      LocalDateTime.of(
        LocalDate.of(found['y'] ?: return null, found['M'] ?: return null, found['d'] ?: return null),
        LocalTime(found['H'] ?: return null, found['m'] ?: return null, found['s'] ?: 0)
      )
    } catch (_: DateTimeException) {
      null
    }
  }

  companion object {
    private val LETTERS = setOf('y', 'M', 'd', 'H', 'm', 's')
    private val MONTHS = listOf(
      "January", "February", "March", "April", "May", "June",
      "July", "August", "September", "October", "November", "December"
    )

    fun ofPattern(pattern: String, locale: Locale = Locale.ENGLISH): DateTimeFormatter {
      val parts = ArrayList<String>()
      for (c in pattern) {
        val last = parts.lastOrNull()
        if (last != null && ((c in LETTERS && last[0] == c) || (c !in LETTERS && last[0] !in LETTERS))) {
          parts[parts.size - 1] = last + c
        } else {
          parts += c.toString()
        }
      }
      return DateTimeFormatter(parts)
    }
  }
}

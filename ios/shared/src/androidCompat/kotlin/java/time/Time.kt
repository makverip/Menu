package java.time

import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import platform.Foundation.NSDate
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localTimeZone
import platform.Foundation.timeZoneWithName

class DateTimeException(message: String) : RuntimeException(message)

class ZoneId private constructor(internal val zone: NSTimeZone) {
  companion object {
    fun of(id: String) = ZoneId(NSTimeZone.timeZoneWithName(id) ?: throw DateTimeException("Unknown time zone $id"))
    fun systemDefault() = ZoneId(NSTimeZone.localTimeZone)
  }
}

data class LocalTime(val hour: Int, val minute: Int, val second: Int = 0) : Comparable<LocalTime> {
  init {
    if (hour !in 0..23 || minute !in 0..59 || second !in 0..59) throw DateTimeException("Invalid time $hour:$minute:$second")
  }

  override fun compareTo(other: LocalTime) = toSecondOfDay().compareTo(other.toSecondOfDay())
  fun toSecondOfDay(): Int = hour * 3600 + minute * 60 + second

  companion object {
    fun of(hour: Int, minute: Int, second: Int = 0) = LocalTime(hour, minute, second)
    fun now(): LocalTime = LocalDateTime.now().toLocalTime()
  }
}

/** A day of the ISO calendar, counted the way java.time does (days since 1970-01-01). */
class LocalDate private constructor(val year: Int, val monthValue: Int, val dayOfMonth: Int) : Comparable<LocalDate> {
  fun toEpochDay(): Long {
    val y = if (monthValue <= 2) year - 1L else year.toLong()
    val era = y.floorDiv(400L)
    val yearOfEra = y - era * 400
    val dayOfYear = (153 * (monthValue + (if (monthValue > 2) -3 else 9)) + 2) / 5 + dayOfMonth - 1
    val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
    return era * 146_097 + dayOfEra - 719_468
  }

  fun plusDays(days: Long): LocalDate = ofEpochDay(toEpochDay() + days)
  fun minusDays(days: Long): LocalDate = plusDays(-days)
  fun isAfter(other: LocalDate) = this > other
  fun isBefore(other: LocalDate) = this < other
  fun format(formatter: DateTimeFormatter): String = formatter.format(this, null)

  override fun compareTo(other: LocalDate) = toEpochDay().compareTo(other.toEpochDay())
  override fun equals(other: Any?) = other is LocalDate && compareTo(other) == 0
  override fun hashCode() = toEpochDay().hashCode()
  override fun toString() = "${year.toString().padStart(4, '0')}-${monthValue.toString().padStart(2, '0')}-${dayOfMonth.toString().padStart(2, '0')}"

  companion object {
    fun of(year: Int, month: Int, day: Int): LocalDate {
      if (month !in 1..12 || day !in 1..lengthOfMonth(year, month)) throw DateTimeException("Invalid date $year-$month-$day")
      return LocalDate(year, month, day)
    }

    fun ofEpochDay(epochDay: Long): LocalDate {
      val z = epochDay + 719_468
      val era = z.floorDiv(146_097L)
      val dayOfEra = z - era * 146_097
      val yearOfEra = (dayOfEra - dayOfEra / 1460 + dayOfEra / 36_524 - dayOfEra / 146_096) / 365
      val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
      val mp = (5 * dayOfYear + 2) / 153
      val day = (dayOfYear - (153 * mp + 2) / 5 + 1).toInt()
      val month = (if (mp < 10) mp + 3 else mp - 9).toInt()
      return LocalDate((yearOfEra + era * 400 + (if (month <= 2) 1 else 0)).toInt(), month, day)
    }

    fun now(zone: ZoneId = ZoneId.systemDefault()): LocalDate = LocalDateTime.now(zone).toLocalDate()

    private fun lengthOfMonth(year: Int, month: Int) = when (month) {
      2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
      4, 6, 9, 11 -> 30
      else -> 31
    }
  }
}

class LocalDateTime private constructor(private val date: LocalDate, private val time: LocalTime) : Comparable<LocalDateTime> {
  val year: Int get() = date.year
  val monthValue: Int get() = date.monthValue
  val dayOfMonth: Int get() = date.dayOfMonth
  val hour: Int get() = time.hour
  val minute: Int get() = time.minute

  fun toLocalDate(): LocalDate = date
  fun toLocalTime(): LocalTime = time
  fun plusDays(days: Long): LocalDateTime = LocalDateTime(date.plusDays(days), time)
  fun minusDays(days: Long): LocalDateTime = plusDays(-days)
  fun isAfter(other: LocalDateTime) = this > other
  fun isBefore(other: LocalDateTime) = this < other
  fun format(formatter: DateTimeFormatter): String = formatter.format(date, time)

  private fun seconds() = date.toEpochDay() * 86_400 + time.toSecondOfDay()
  override fun compareTo(other: LocalDateTime) = seconds().compareTo(other.seconds())
  override fun equals(other: Any?) = other is LocalDateTime && compareTo(other) == 0
  override fun hashCode() = seconds().hashCode()
  override fun toString() = "${date}T${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}:${time.second.toString().padStart(2, '0')}"

  companion object {
    fun of(date: LocalDate, time: LocalTime) = LocalDateTime(date, time)
    fun of(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int = 0) =
      LocalDateTime(LocalDate.of(year, month, day), LocalTime(hour, minute, second))

    fun now(zone: ZoneId = ZoneId.systemDefault()): LocalDateTime {
      val epochSeconds = System.currentTimeMillis().floorDiv(1000L)
      val offset = zone.zone.secondsFromGMTForDate(NSDate.dateWithTimeIntervalSince1970(epochSeconds.toDouble()))
      val local = epochSeconds + offset
      val ofDay = local.mod(86_400L).toInt()
      return LocalDateTime(LocalDate.ofEpochDay(local.floorDiv(86_400L)), LocalTime(ofDay / 3600, ofDay / 60 % 60, ofDay % 60))
    }

    fun parse(text: String, formatter: DateTimeFormatter): LocalDateTime =
      formatter.parse(text) ?: throw DateTimeParseException("Text '$text' could not be parsed")
  }
}

package java.text

import java.util.Date
import java.util.Locale
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSString
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.decomposedStringWithCanonicalMapping

object Normalizer {
  enum class Form { NFD }

  @Suppress("CAST_NEVER_SUCCEEDS")
  fun normalize(text: String, form: Form): String = (text as NSString).decomposedStringWithCanonicalMapping
}

class SimpleDateFormat(pattern: String, locale: Locale) {
  private val formatter = NSDateFormatter().apply {
    this.locale = NSLocale(locale.language.ifEmpty { "en_US_POSIX" })
    dateFormat = pattern
  }

  fun format(date: Date): String = formatter.stringFromDate(NSDate.dateWithTimeIntervalSince1970(date.time / 1000.0))
}

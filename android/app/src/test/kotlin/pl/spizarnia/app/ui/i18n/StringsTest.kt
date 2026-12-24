package pl.spizarnia.app.ui.i18n

import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.AppLanguage

class StringsTest {

  /** Calls every `AppStrings` member (vals and Int/String-arg functions) and collects its text. */
  private fun collectAllStrings(lang: AppLanguage): List<String> {
    val instance = stringsFor(lang)
    val results = mutableListOf<String>()
    for (method in AppStrings::class.java.methods) {
      if (method.declaringClass != AppStrings::class.java) continue
      if (method.returnType != String::class.java) continue
      val args: List<Any> = method.parameterTypes.map { type ->
        when (type) {
          Int::class.javaPrimitiveType, Int::class.java -> 1
          String::class.java -> "x"
          List::class.java -> listOf("x", "y")
          else -> error("StringsTest does not know how to stub AppStrings param type: $type")
        }
      }
      results += method.invoke(instance, *args.toTypedArray()) as String
    }
    return results
  }

  @Test
  fun `no emoji codepoints in any UK or PL string`() {
    val emojiRange = 0x1F300..0x1FAFF
    for (lang in listOf(AppLanguage.UK, AppLanguage.PL)) {
      for (s in collectAllStrings(lang)) {
        s.codePoints().forEach { cp ->
          assertTrue(
            "Found emoji codepoint 0x${cp.toString(16)} in $lang string: \"$s\"",
            cp !in emojiRange
          )
        }
      }
    }
  }
}

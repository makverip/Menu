package pl.spizarnia.app.domain

import java.util.concurrent.ConcurrentHashMap

/**
 * The search fields of the pantry and of the recipes: every typed word has to be somewhere in the
 * names, in any order, in another case and without its special letters ("smietana", "ruskie
 * pierogi", "kurczak z ryżem"; "ґ", "є", "і", "ї" typed as "г", "е", "и").
 */
object NameSearch {
  /** The words of what was typed; none = no filter. "z" and "do" count only when nothing else is typed yet. */
  fun wordsOf(query: String): List<String> {
    val typed = split(query)
    return typed.filter { it !in linkWords }.ifEmpty { typed }
  }

  fun matches(query: String, vararg names: String): Boolean = matches(wordsOf(query), names.asList())

  /** [wanted] comes from [wordsOf], so that a long list is searched with the words cut once. */
  fun matches(wanted: List<String>, names: List<String>): Boolean =
    wanted.all { typed -> names.any { name -> wordsOfName(name).any { isIn(typed, it) } } }

  private fun isIn(typed: String, word: String): Boolean = typed in word || isSameWord(typed, word)

  /** "ryzem" and "ryz", "pierogami" and "pierogi": one stem with two endings. */
  private fun isSameWord(a: String, b: String): Boolean {
    val stem = a.commonPrefixWith(b).length
    return stem >= 3 && a.substring(stem) in endings && b.substring(stem) in endings
  }

  private val linkWords = setOf("z", "ze", "i", "w", "we", "do", "na", "з", "зи", "из", "та", "и", "в", "у", "до", "на")

  private val endings = setOf(
    "", "a", "e", "i", "o", "u", "y", "ow", "om", "em", "iem", "ie", "ia", "ej", "ym", "im", "ych", "ich", "ami", "ach",
    "а", "е", "и", "о", "у", "ю", "я", "ь", "ив", "ам", "ям", "ом", "ем", "ею", "ою", "ами", "ями", "ах", "ях", "их", "им", "ий"
  )

  private const val MAX_REMEMBERED_NAMES = 10_000
  private val nameWords = ConcurrentHashMap<String, List<String>>()

  private fun wordsOfName(name: String): List<String> {
    if (nameWords.size > MAX_REMEMBERED_NAMES) nameWords.clear()
    return nameWords.getOrPut(name) { split(name) }
  }

  private val apostrophesRx = Regex("['’`ʼ]")

  private fun split(raw: String): List<String> =
    ProductSearchEngine.tokenize(raw.replace(apostrophesRx, "")).map(::foldUkrainian)

  private fun foldUkrainian(word: String): String =
    word.replace('ґ', 'г').replace('є', 'е').replace('і', 'и').replace('ї', 'и').replace('й', 'и')
}

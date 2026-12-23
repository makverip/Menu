package pl.spizarnia.app.domain

import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.Recipe

/** A duration found in free text: "15 minut", "8–10 min", "2 godziny", "1 годину". */
data class FoundDuration(val minSec: Int, val maxSec: Int, val range: IntRange)

/** What [StepTextAnalyzer] reads out of one text-only step. Times are never rewritten in the text. */
data class TextAnalysis(
  val durations: List<FoundDuration> = emptyList(),
  /** Oven temperature (°C), when the text names one between 50 and 300. */
  val celsius: Int? = null,
  /** top_bottom | fan | grill, guessed from the words next to the temperature. */
  val ovenMode: String = "top_bottom",
  /** low | medium | high, or blank. */
  val heat: String = "",
  /** RecipeVocab.ACTIONS id guessed from the first verb it recognizes, or blank. */
  val action: String = "",
  /** Cooking-mode keys (CookingScaler.ingredientKey) of the recipe's ingredients the text mentions, in order. */
  val ingredientKeys: List<String> = emptyList()
)

/**
 * Reads text-only steps (built-ins without `steps`, custom and community recipes, plan §B6):
 * durations and ranges, oven temperatures, heat words and mentions of the recipe's ingredients
 * by name stems, in Polish and Ukrainian. Numbers in the text are never scaled.
 */
object StepTextAnalyzer {

  private const val NUM = "\\d+(?:[.,]\\d+)?"

  private enum class TimeUnit(val seconds: Int) { SEC(1), MIN(60), HOUR(3600) }

  // Longest spellings first, so "minuty" is not cut to "min".
  private val UNIT_WORDS: List<Pair<String, TimeUnit>> = listOf(
    "godzinach" to TimeUnit.HOUR, "godziny" to TimeUnit.HOUR, "godzinę" to TimeUnit.HOUR,
    "godzina" to TimeUnit.HOUR, "godzin" to TimeUnit.HOUR, "godz." to TimeUnit.HOUR, "godz" to TimeUnit.HOUR,
    "години" to TimeUnit.HOUR, "годину" to TimeUnit.HOUR, "година" to TimeUnit.HOUR, "годин" to TimeUnit.HOUR,
    "год." to TimeUnit.HOUR, "год" to TimeUnit.HOUR, "h" to TimeUnit.HOUR,
    "minutach" to TimeUnit.MIN, "minuty" to TimeUnit.MIN, "minutę" to TimeUnit.MIN, "minut" to TimeUnit.MIN,
    "min." to TimeUnit.MIN, "min" to TimeUnit.MIN,
    "хвилинки" to TimeUnit.MIN, "хвилинку" to TimeUnit.MIN, "хвилини" to TimeUnit.MIN, "хвилину" to TimeUnit.MIN,
    "хвилин" to TimeUnit.MIN, "хв." to TimeUnit.MIN, "хв" to TimeUnit.MIN,
    "sekundy" to TimeUnit.SEC, "sekundę" to TimeUnit.SEC, "sekund" to TimeUnit.SEC, "sek." to TimeUnit.SEC,
    "sek" to TimeUnit.SEC,
    "секунди" to TimeUnit.SEC, "секунду" to TimeUnit.SEC, "секунд" to TimeUnit.SEC, "сек." to TimeUnit.SEC,
    "сек" to TimeUnit.SEC
  )
  private val UNIT_BY_WORD: Map<String, TimeUnit> = UNIT_WORDS.toMap()

  private val DURATION_RX = Regex(
    "(?<![\\p{L}\\d])($NUM)(?:\\s*(?:-|–|—|do|до)\\s*($NUM))?\\s*(" +
      UNIT_WORDS.joinToString("|") { Regex.escape(it.first) } +
      ")(?![\\p{L}])",
    setOf(RegexOption.IGNORE_CASE)
  )

  /** Word durations: "pół godziny", "півгодини", "półtorej godziny", "півтори години". */
  private val WORD_DURATIONS: List<Pair<Regex, Int>> = listOf(
    Regex("(?<![\\p{L}])(?:półtorej|półtora)\\s+godzin\\p{L}*", RegexOption.IGNORE_CASE) to 5400,
    Regex("(?<![\\p{L}])півтори\\s+годин\\p{L}*", RegexOption.IGNORE_CASE) to 5400,
    Regex("(?<![\\p{L}])pół\\s*godzin\\p{L}*", RegexOption.IGNORE_CASE) to 1800,
    Regex("(?<![\\p{L}])пів\\s*годин\\p{L}*", RegexOption.IGNORE_CASE) to 1800,
    Regex("(?<![\\p{L}])kwadrans\\p{L}*", RegexOption.IGNORE_CASE) to 900
  )

  private val TEMP_RX = Regex(
    "(?<![\\d])(\\d{2,3})\\s*(?:°\\s*[CС]?|℃|stopni\\p{L}*|stopnie|градус\\p{L}*)",
    setOf(RegexOption.IGNORE_CASE)
  )

  private val HEAT_PATTERNS: List<Pair<Regex, String>> = listOf(
    Regex("(?:na\\s+)?(?:bardzo\\s+)?(?:małym|malym|wolnym|słabym)\\s+ogniu", RegexOption.IGNORE_CASE) to "low",
    Regex("(?:zmniejsz|zmniejszyć|zmniejszamy)\\s+ogień", RegexOption.IGNORE_CASE) to "low",
    Regex("(?:na\\s+)?(?:średnim|srednim)\\s+ogniu", RegexOption.IGNORE_CASE) to "medium",
    Regex("(?:na\\s+)?(?:dużym|duzym|mocnym|silnym)\\s+ogniu", RegexOption.IGNORE_CASE) to "high",
    Regex("(?:на\\s+)?(?:малому|малим|слабкому|слабкім|повільному|тихому)\\s+вогні", RegexOption.IGNORE_CASE) to "low",
    Regex("зменш\\p{L}*\\s+вогонь", RegexOption.IGNORE_CASE) to "low",
    Regex("(?:на\\s+)?середньому\\s+вогні", RegexOption.IGNORE_CASE) to "medium",
    Regex("(?:на\\s+)?(?:сильному|великому|високому)\\s+вогні", RegexOption.IGNORE_CASE) to "high"
  )

  /** Verb stems → action id; the first stem met in the text wins. */
  private val ACTION_STEMS: List<Pair<String, String>> = listOf(
    "podsmaż" to "fry", "usmaż" to "fry", "smaż" to "fry", "obsmaż" to "fry", "підсмаж" to "fry",
    "обсмаж" to "fry", "посмаж" to "fry", "смаж" to "fry", "обсмаж" to "fry",
    "zeszkl" to "saute", "zrumień" to "fry",
    "duś" to "stew", "dus" to "stew", "туш" to "stew", "потуш" to "stew",
    "zagotuj" to "boil", "ugotuj" to "boil", "gotuj" to "boil", "zalej" to "pour", "доведіть" to "boil",
    "звар" to "boil", "відвар" to "boil", "вар" to "boil", "залий" to "pour", "залийте" to "pour",
    "piecz" to "bake", "upiecz" to "bake", "zapiecz" to "bake", "запік" to "bake", "випік" to "bake",
    "запеч" to "bake", "спеч" to "bake",
    "grilluj" to "grill", "гриль" to "grill",
    "opiecz" to "toast", "podpiecz" to "toast", "підсуш" to "toast",
    "pokrój" to "chop", "posiekaj" to "chop", "pokroj" to "chop", "наріж" to "chop", "поріж" to "chop",
    "посічі" to "chop", "нашатк" to "chop", "poszatkuj" to "chop",
    "zetrzyj" to "grate", "натр" to "grate",
    "obierz" to "peel", "почист" to "peel", "очист" to "peel",
    "umyj" to "wash", "opłucz" to "wash", "промий" to "wash", "помий" to "wash",
    "wymieszaj" to "mix", "zmieszaj" to "mix", "połącz" to "mix", "перемішай" to "mix", "змішай" to "mix",
    "з'єднай" to "mix", "з’єднай" to "mix",
    "ubij" to "whisk", "roztrzep" to "whisk", "збий" to "whisk", "збийте" to "whisk",
    "zagnieć" to "knead", "wyrob" to "knead", "замісі" to "knead", "заміс" to "knead",
    "rozwałk" to "roll", "rozwałkuj" to "roll", "розкачай" to "roll",
    "uformuj" to "shape", "сформуй" to "shape", "ліпі" to "shape",
    "zblenduj" to "blend", "zmiksuj" to "blend", "збленд" to "blend", "подрібн" to "blend",
    "odcedź" to "drain", "відцід" to "drain",
    "zamarynuj" to "marinate", "замарин" to "marinate",
    "namocz" to "soak", "zamocz" to "soak", "замоч" to "soak",
    "dopraw" to "season", "приправ" to "season", "посол" to "season",
    "posmaruj" to "spread", "змаж" to "spread", "намаж" to "spread",
    "ostudź" to "cool", "охолод" to "cool", "остуд" to "cool",
    "odstaw" to "rest", "відстав" to "rest", "залиш" to "rest",
    "podawaj" to "serve", "podaj" to "serve", "подавай" to "serve", "подавайте" to "serve",
    "rozgnieć" to "mash", "ugnieć" to "mash", "розім" to "mash", "товч" to "mash",
    "blanszuj" to "blanch", "бланш" to "blanch",
    "parze" to "steam", "na parze" to "steam", "на пару" to "steam"
  )

  private val STOP_WORDS = setOf(
    "z", "ze", "i", "w", "we", "na", "do", "lub", "albo", "oraz", "dla",
    "świeży", "świeża", "świeże", "świeżych", "drobny", "drobna", "mały", "mała", "duży", "duża",
    "з", "із", "зі", "і", "й", "та", "в", "у", "на", "до", "або", "для",
    "свіжий", "свіжа", "свіже", "свіжі", "дрібний", "малий", "мала", "великий", "велика"
  )

  private val WORD_RX = Regex("[\\p{L}'’]+")

  fun analyze(text: String, recipe: Recipe, lang: AppLanguage): TextAnalysis {
    val lower = text.lowercase()
    val durations = findDurations(text)
    val temp = TEMP_RX.find(text)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 50..300 }
    val ovenMode = when {
      lower.contains("termoobieg") || lower.contains("конвекц") || lower.contains("обдув") -> "fan"
      lower.contains("grill") && temp != null || lower.contains("гриль") && temp != null -> "grill"
      else -> "top_bottom"
    }
    val heat = HEAT_PATTERNS.firstOrNull { it.first.containsMatchIn(text) }?.second.orEmpty()
    return TextAnalysis(
      durations = durations,
      celsius = temp,
      ovenMode = ovenMode,
      heat = heat,
      action = guessAction(lower),
      ingredientKeys = mentionedIngredients(text, recipe, lang)
    )
  }

  /** All durations, in the order they appear; values outside 5 s – 24 h are ignored. */
  fun findDurations(text: String): List<FoundDuration> {
    val found = ArrayList<FoundDuration>()
    for (m in DURATION_RX.findAll(text)) {
      val unit = UNIT_BY_WORD[m.groupValues[3].lowercase()] ?: continue
      val a = parseNumber(m.groupValues[1]) ?: continue
      val b = m.groupValues[2].takeIf { it.isNotEmpty() }?.let(::parseNumber)
      val minSec = (a * unit.seconds).toInt()
      val maxSec = ((b ?: a) * unit.seconds).toInt()
      if (minSec < 5 || maxSec > 24 * 3600 || maxSec < minSec) continue
      found += FoundDuration(minSec, maxSec, m.range)
    }
    for ((rx, seconds) in WORD_DURATIONS) {
      for (m in rx.findAll(text)) {
        if (found.none { it.range.overlaps(m.range) }) found += FoundDuration(seconds, seconds, m.range)
      }
    }
    return found.sortedBy { it.range.first }
  }

  private fun IntRange.overlaps(other: IntRange) = first <= other.last && other.first <= last

  private fun parseNumber(raw: String): Double? = raw.replace(',', '.').toDoubleOrNull()

  private fun guessAction(lower: String): String {
    var best: Pair<Int, String>? = null
    for ((stem, action) in ACTION_STEMS) {
      val at = indexOfWordStart(lower, stem)
      if (at >= 0 && (best == null || at < best.first)) best = at to action
    }
    return best?.second.orEmpty()
  }

  /** Index of [stem] at the start of a word in [lower], or -1. */
  private fun indexOfWordStart(lower: String, stem: String): Int {
    var from = 0
    while (true) {
      val at = lower.indexOf(stem, from)
      if (at < 0) return -1
      if (at == 0 || !lower[at - 1].isLetter()) return at
      from = at + 1
    }
  }

  /** Keys of the recipe's ingredients named in [text] (by name stems), in order of first mention. */
  fun mentionedIngredients(text: String, recipe: Recipe, lang: AppLanguage): List<String> {
    val words = WORD_RX.findAll(text.lowercase()).map { it.value to it.range.first }.toList()
    if (words.isEmpty()) return emptyList()
    val hits = ArrayList<Pair<Int, String>>()
    recipe.ingredients.forEachIndexed { idx, ing ->
      val stems = stemsFor(ing.displayName(lang))
      if (stems.isEmpty()) return@forEachIndexed
      val first = words.firstOrNull { (w, _) -> stems.any { w.startsWith(it) } }
      if (first != null) hits += first.second to CookingScaler.ingredientKey(ing, idx)
    }
    return hits.sortedBy { it.first }.map { it.second }.distinct()
  }

  /**
   * Name stems: every word of 3+ letters that is not a filler, without its ending (one letter for
   * short words, two for longer ones), never shorter than 3 letters.
   */
  fun stemsFor(name: String): List<String> =
    WORD_RX.findAll(name.lowercase().replace(Regex("\\([^)]*\\)"), " "))
      .map { it.value }
      .filter { it.length >= 3 && it !in STOP_WORDS }
      .map { w -> w.take(maxOf(3, w.length - if (w.length <= 5) 1 else 2)) }
      .distinct()
      .toList()
}

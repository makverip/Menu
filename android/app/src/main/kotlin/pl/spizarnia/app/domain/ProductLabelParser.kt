package pl.spizarnia.app.domain

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Nutrition facts per 100 g / 100 ml as printed on the label. A missing value is null. */
data class NutritionFacts(
  val kcal: Double? = null,
  val fat: Double? = null,
  val saturated: Double? = null,
  val carbs: Double? = null,
  val sugars: Double? = null,
  val fiber: Double? = null,
  val protein: Double? = null,
  val salt: Double? = null
) {
  private val values get() = listOf(kcal, fat, saturated, carbs, sugars, fiber, protein, salt)

  /** Same bar as the server: energy plus one more value, or at least three values without energy. */
  val isUseful: Boolean
    get() {
      val n = values.count { it != null }
      return if (kcal != null) n >= 2 else n >= 3
    }

  fun toJson(): JsonObject = buildJsonObject {
    kcal?.let { put("kcal", it) }
    fat?.let { put("fat", it) }
    saturated?.let { put("saturated", it) }
    carbs?.let { put("carbs", it) }
    sugars?.let { put("sugars", it) }
    fiber?.let { put("fiber", it) }
    protein?.let { put("protein", it) }
    salt?.let { put("salt", it) }
  }
}

/** What the three label photos (front, ingredients, nutrition table) added up to. */
data class ProductLabel(
  val ingredients: String = "",
  val nutrition: NutritionFacts? = null
) {
  val isEmpty: Boolean get() = ingredients.isBlank() && nutrition?.isUseful != true
}

/**
 * Turns raw OCR text of a package into structured data. Everything is heuristic and runs on the
 * phone; the user always sees and can correct the result before it is shared.
 * Understands Polish, Ukrainian and English labels.
 */
object ProductLabelParser {

  const val MAX_INGREDIENTS_LEN = 1500

  private enum class Nutrient(val max: Double) {
    KCAL(900.0), SATURATED(100.0), SUGARS(100.0), FAT(100.0), CARBS(100.0), FIBER(100.0), PROTEIN(100.0), SALT(100.0)
  }

  /** Keywords per nutrient. The earliest keyword in a line decides what the line is about, except that "saturated fat" is never plain fat. */
  private val keywords: List<Pair<Nutrient, Regex>> = listOf(
    Nutrient.KCAL to Regex("kcal|ккал"),
    Nutrient.SATURATED to Regex("nasycon|насичен|saturate"),
    Nutrient.SUGARS to Regex("cukr|цукр|sugar"),
    Nutrient.FAT to Regex("t[łl]uszcz|жир|(?<!\\p{L})fat(?!\\p{L})"),
    Nutrient.CARBS to Regex("w[ęe]glowodan|вуглевод|carbohydrate"),
    Nutrient.FIBER to Regex("b[łl]onnik|клітковин|харчові волокна|fib(?:re|er)"),
    Nutrient.PROTEIN to Regex("bia[łl]k|білк|protein"),
    Nutrient.SALT to Regex("(?<!\\p{L})(?:s[óo]l|сіль|salt)(?!\\p{L})")
  )

  private val number = Regex("(\\d+(?:[.,]\\d+)?)")
  private val kcalBefore = Regex("(\\d+(?:[.,]\\d+)?)\\s*(?:kcal|ккал)")

  fun parseNutrition(ocrText: String): NutritionFacts? {
    val found = HashMap<Nutrient, Double>()
    for (rawLine in ocrText.lineSequence()) {
      val line = rawLine.lowercase().replace('\u00A0', ' ').trim()
      if (line.isEmpty()) continue

      // "1046 kJ / 250 kcal": the number sits in front of the unit, whatever the row says.
      if (Nutrient.KCAL !in found) {
        kcalBefore.find(line)?.let { m ->
          toValue(m.groupValues[1], Nutrient.KCAL)?.let { found[Nutrient.KCAL] = it }
        }
      }

      val hit = keywords
        .filter { it.first != Nutrient.KCAL }
        .mapNotNull { (n, rx) -> rx.find(line)?.let { Triple(n, it.range.first, it.range.last + 1) } }
        .let { hits -> hits.firstOrNull { it.first == Nutrient.SATURATED } ?: hits.minByOrNull { it.second } } ?: continue
      val nutrient = hit.first
      if (nutrient in found) continue
      // "Fat 3,5 g" / "Tłuszcz: 3.5g": the first number after the keyword is the per-100 g column.
      val value = number.find(line, hit.third)?.groupValues?.get(1) ?: continue
      toValue(value, nutrient)?.let { found[nutrient] = it }
    }
    val facts = NutritionFacts(
      kcal = found[Nutrient.KCAL],
      fat = found[Nutrient.FAT],
      saturated = found[Nutrient.SATURATED],
      carbs = found[Nutrient.CARBS],
      sugars = found[Nutrient.SUGARS],
      fiber = found[Nutrient.FIBER],
      protein = found[Nutrient.PROTEIN],
      salt = found[Nutrient.SALT]
    )
    return facts.takeIf { it.isUseful }
  }

  private fun toValue(raw: String, nutrient: Nutrient): Double? {
    val v = raw.replace(',', '.').toDoubleOrNull() ?: return null
    return if (v in 0.0..nutrient.max) Math.round(v * 100.0) / 100.0 else null
  }

  private val ingredientsMarker = Regex(
    "(?:składniki|skład|sklad|склад|інгредієнти|ingredients)\\s*[:：]?",
    RegexOption.IGNORE_CASE
  )
  private val ingredientsStop = Regex(
    "wartość odżywcza|wartosc odzywcza|informacje? żywieniow|średnia wartość|харчова цінність|поживна цінність|" +
      "nutrition (?:facts|information)|nutritional|przechowywa|najlepiej spożyć|термін придатності|зберігати|" +
      "storage|best before|producent|виробник|wyprodukowano|data minimalnej",
    RegexOption.IGNORE_CASE
  )

  /** The text after "Skład:" / "Склад:" / "Ingredients:" up to the next section, or "" if there is none. */
  fun parseIngredients(ocrText: String): String {
    val marker = ingredientsMarker.find(ocrText) ?: return ""
    var rest = ocrText.substring(marker.range.last + 1)
    ingredientsStop.find(rest)?.let { rest = rest.substring(0, it.range.first) }
    val text = rest
      .replace(Regex("-\\s*\\n\\s*"), "") // a word hyphenated at the end of a line
      .replace(Regex("\\s+"), " ")
      .trim(' ', ',', ';', ':')
    return if (text.length < 8) "" else text.take(MAX_INGREDIENTS_LEN)
  }

  /**
   * A starting guess for the product name from the front of the pack: the first few lines that
   * look like words (not weights, prices or slogans with numbers). The user edits it anyway.
   */
  fun guessProductName(ocrText: String): String {
    val lines = ocrText.lineSequence()
      .map { it.replace(Regex("\\s+"), " ").trim() }
      .filter { line ->
        val letters = line.count { it.isLetter() }
        letters >= 3 && line.length <= 40 && letters.toDouble() / line.length >= 0.7
      }
      .take(3)
      .toList()
    return lines.joinToString(" ").take(60).trim()
  }
}

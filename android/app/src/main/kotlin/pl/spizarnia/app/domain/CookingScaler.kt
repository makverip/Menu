package pl.spizarnia.app.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToLong
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.UnitCode

/** An amount ready for the cooking mode: already scaled and rounded the way a cook measures. */
data class ScaledAmount(
  val qty: Double,
  val unit: UnitCode,
  /** "do smaku" / "за смаком": no number is shown. */
  val toTaste: Boolean = false,
  /** Rounding changed the amount by more than 25% (whole eggs): the UI adds a note. */
  val roughlyRounded: Boolean = false
)

/**
 * Servings scaling for the cooking mode (plan §B6): factor `k = servings / baseServings`, the
 * ingredient's `scaling` rule (linear / fixed / to_taste) and kitchen rounding — pieces to ½ (less than half a piece to ¼),
 * eggs to whole ones, grams and millilitres to 5 or 10, spoons to ¼, a small share of a pack to 0.01. Times never scale.
 */
object CookingScaler {

  fun factor(servings: Int, baseServings: Int): Double =
    max(1, servings).toDouble() / max(1, baseServings).toDouble()

  fun factor(recipe: Recipe, servings: Int): Double = factor(servings, recipe.baseServings)

  /** How many times more of [ingredient] the servings call for: a "fixed" one (a bay leaf) stays as it is. */
  fun factorFor(ingredient: RecipeIngredient, k: Double): Double =
    if (ingredient.scaling == RecipeIngredient.SCALING_FIXED) 1.0 else k

  /**
   * What the pantry gives and the list gets for [ingredient] at [k] times the servings. Eggs are whole
   * here too: the cook who is told to break 2 has not used 1,5.
   */
  fun neededQty(ingredient: RecipeIngredient, k: Double): Double {
    val raw = ingredient.quantity * factorFor(ingredient, k)
    return if (isEgg(ingredient)) round(raw, ingredient.unit, egg = true).qty else KitchenEngine.roundQty(raw)
  }

  /**
   * The key the cooking mode uses for the ingredient at [index]: its v2 key or ingredientId, else a
   * positional key so ingredients of text-only and custom recipes are still addressable.
   */
  fun ingredientKey(ingredient: RecipeIngredient, index: Int): String =
    ingredient.effectiveKey.ifBlank { "#$index" }

  /** [ingredient] × [part] (its share in one step) × [k], by its scaling rule, kitchen-rounded. */
  fun scale(ingredient: RecipeIngredient, k: Double, part: Double = 1.0): ScaledAmount {
    val unit = ingredient.unit
    if (ingredient.scaling == RecipeIngredient.SCALING_TO_TASTE) {
      return ScaledAmount(ingredient.quantity * part, unit, toTaste = true)
    }
    val raw = ingredient.quantity * part * factorFor(ingredient, k)
    return round(raw, unit, isEgg(ingredient))
  }

  /** A free quantity (`{q:1800 ml}`): always linear. */
  fun scaleFree(amount: Double, unit: UnitCode, k: Double): ScaledAmount = round(amount * k, unit, egg = false)

  fun round(raw: Double, unit: UnitCode, egg: Boolean): ScaledAmount {
    if (raw <= 0.0) return ScaledAmount(0.0, unit)
    val rounded = when (unit) {
      UnitCode.PCS -> if (egg) max(1.0, roundTo(raw, 1.0)) else if (raw < 0.5) max(0.25, roundTo(raw, 0.25)) else roundTo(raw, 0.5)
      UnitCode.SLICE, UnitCode.CLOVE -> max(1.0, roundTo(raw, 1.0))
      UnitCode.GRAM, UnitCode.MILLILITER -> when {
        raw < 10.0 -> max(1.0, roundTo(raw, 1.0))
        raw < 100.0 -> roundTo(raw, 5.0)
        else -> roundTo(raw, 10.0)
      }
      UnitCode.KILOGRAM, UnitCode.LITER -> max(0.05, roundTo(raw, 0.05))
      UnitCode.TBSP, UnitCode.TSP -> max(0.25, roundTo(raw, 0.25))
      // a recipe may take a few tea bags out of a packet: half a pack would be ten times too much
      UnitCode.PACK -> if (raw < 0.25) max(0.01, roundTo(raw, 0.01)) else max(0.5, roundTo(raw, 0.5))
    }
    val rough = egg && abs(rounded - raw) / raw > 0.25
    return ScaledAmount(KitchenEngine.roundQty(rounded), unit, roughlyRounded = rough)
  }

  private fun roundTo(value: Double, step: Double): Double = (value / step).roundToLong() * step

  private fun isEgg(ingredient: RecipeIngredient): Boolean {
    if (ingredient.unit != UnitCode.PCS) return false
    val id = ingredient.ingredientId.orEmpty()
    if (id == "eggs" || id == "egg") return true
    val names = (ingredient.namePl + " " + ingredient.nameUk).lowercase()
    return names.contains("jaj") || names.contains("яйц") || names.contains("яйце")
  }

  /** "1½ szt.", "250 g", "¾ łyżki" → as the app shows units; "do smaku" for to_taste. */
  fun format(amount: ScaledAmount, lang: AppLanguage): String {
    if (amount.toTaste) return when (lang) {
      AppLanguage.PL -> "do smaku"
      AppLanguage.UK -> "за смаком"
      AppLanguage.EN -> "to taste"
      AppLanguage.RU -> "по вкусу"
    }
    return formatQty(amount.qty, amount.unit, lang)
  }

  /** Like [KitchenEngine.formatQty], but counts and spoons get kitchen fractions (½, ¼, ¾). */
  fun formatQty(qty: Double, unit: UnitCode, lang: AppLanguage): String = when (unit) {
    UnitCode.PCS, UnitCode.SLICE, UnitCode.CLOVE, UnitCode.TBSP, UnitCode.TSP, UnitCode.PACK -> {
      val number = fractionText(qty) ?: plainNumber(KitchenEngine.roundQty(qty))
      "$number ${unitLabel(unit, qty, lang)}"
    }
    else -> KitchenEngine.formatQty(qty, unit, lang)
  }

  /**
   * The unit label agreeing with [qty]: Polish kromka/ząbek/łyżka/łyżeczka decline (1 łyżka,
   * 1½ łyżki, 2 łyżki, 5 łyżek, 12 łyżek, 22 łyżki); other units and Ukrainian abbreviations
   * stay as [UnitCode.label].
   */
  fun unitLabel(unit: UnitCode, qty: Double, lang: AppLanguage): String {
    if (lang == AppLanguage.EN) {
      val rounded = KitchenEngine.roundQty(qty)
      val singular = rounded == 1.0
      return when (unit) {
        UnitCode.SLICE -> if (singular) "slice" else "slices"
        UnitCode.CLOVE -> if (singular) "clove" else "cloves"
        UnitCode.PACK -> if (singular) "pack" else "packs"
        else -> unit.label(lang)
      }
    }
    if (lang != AppLanguage.PL) return unit.label(lang)
    // singular, fraction (genitive singular), 2–4 (nominative plural), other (genitive plural)
    val forms = when (unit) {
      UnitCode.SLICE -> listOf("kromka", "kromki", "kromki", "kromek")
      UnitCode.CLOVE -> listOf("ząbek", "ząbka", "ząbki", "ząbków")
      UnitCode.TBSP -> listOf("łyżka", "łyżki", "łyżki", "łyżek")
      UnitCode.TSP -> listOf("łyżeczka", "łyżeczki", "łyżeczki", "łyżeczek")
      else -> return unit.label(lang)
    }
    val rounded = KitchenEngine.roundQty(qty)
    if (rounded != floor(rounded)) return forms[1]
    val n = rounded.toLong()
    return when {
      n == 1L -> forms[0]
      n % 10 in 2..4 && n % 100 !in 12..14 -> forms[2]
      else -> forms[3]
    }
  }

  /** "1½", "¾", "2" for quarters; null when [qty] is not a whole number of quarters. */
  fun fractionText(qty: Double): String? {
    val quarters = qty * 4.0
    val q = quarters.roundToLong()
    if (abs(quarters - q) > 1e-6 || q < 0) return null
    val whole = q / 4
    val glyph = when (q % 4) {
      0L -> ""
      1L -> "¼"
      2L -> "½"
      else -> "¾"
    }
    return when {
      whole == 0L && glyph.isEmpty() -> "0"
      whole == 0L -> glyph
      else -> "$whole$glyph"
    }
  }

  /** Plain number for tests and accessibility: 1.5 → "1,5". */
  fun plainNumber(v: Double): String =
    if (v == floor(v)) v.toLong().toString()
    else String.format(Locale.GERMANY, "%.2f", v).trimEnd('0').trimEnd(',')
}

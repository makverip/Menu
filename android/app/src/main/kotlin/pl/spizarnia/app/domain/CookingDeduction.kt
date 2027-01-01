package pl.spizarnia.app.domain

import pl.spizarnia.app.model.IngredientStatus
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.RecipeEvaluation
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.UnitCode
import pl.spizarnia.app.model.UnitGroup

/**
 * One line of the "Smacznego!" summary (plan §B7): what leaves the pantry for one ingredient.
 * Amounts are in the pantry item's unit ([unit]), because that is what gets deducted.
 */
data class DeductionLine(
  /** The key of the override map: CookingScaler.ingredientKey, with the pantry row's id for its second and later rows. */
  val key: String,
  val ingredient: RecipeIngredient,
  val pantryItem: PantryItem?,
  val status: IngredientStatus,
  /** What the recipe needs for the chosen servings, in the recipe's unit. */
  val neededQty: Double,
  val neededUnit: UnitCode,
  /** What [KitchenEngine.executeCookTransaction] takes by default, in [unit]. */
  val defaultTake: Double,
  /** The whole pantry amount ("used all"). */
  val maxTake: Double,
  val unit: UnitCode,
  /** ENOUGH_APPROX: the pantry holds it in another kind of unit, so nothing is taken unless the cook says so. */
  val approx: Boolean,
  /** [defaultTake] comes from the typical weight of a piece ("2 onions" out of a kilo): shown as "about". */
  val isEstimate: Boolean = false
) {
  /** Nothing to deduct from: the product is not in the pantry. */
  val adjustable: Boolean get() = pantryItem != null && maxTake > 0.0

  /** The product as the cook knows it: the baguette that goes for the recipe's "bread" ([ProductKin]) is a baguette. */
  val shown: RecipeIngredient
    get() {
      val item = pantryItem ?: return ingredient
      if (item.ingredientId == null || ingredient.ingredientId == null || item.ingredientId == ingredient.ingredientId) return ingredient
      return ingredient.copy(
        ingredientId = item.ingredientId, namePl = item.namePl, nameUk = item.nameUk, nameEn = item.nameEn, nameRu = item.nameRu
      )
    }
}

object CookingDeduction {

  /**
   * The summary lines for [eval] (built by [KitchenEngine.evaluateRecipe] for the cooked servings):
   * one for every pantry row an ingredient is taken from, or one that takes nothing.
   */
  fun lines(eval: RecipeEvaluation): List<DeductionLine> {
    val keys = HashSet<String>()
    return eval.details.flatMapIndexed { idx, d ->
      var key = CookingScaler.ingredientKey(d.recipeIngredient, idx)
      // A person's own recipe may name one product twice without telling the lines apart.
      if (!keys.add(key)) key = "$key#$idx"
      val nothing = DeductionLine(
        key = key,
        ingredient = d.recipeIngredient,
        pantryItem = null,
        status = d.status,
        neededQty = d.neededQty,
        neededUnit = d.recipeIngredient.unit,
        defaultTake = 0.0,
        maxTake = 0.0,
        unit = d.recipeIngredient.unit,
        approx = d.status == IngredientStatus.ENOUGH_APPROX
      )
      if (d.takes.isEmpty()) return@flatMapIndexed listOf(nothing)
      d.takes.mapIndexed { n, t ->
        nothing.copy(
          key = if (n == 0) key else "$key@${t.item.id}",
          pantryItem = t.item,
          defaultTake = t.take,
          maxTake = t.available,
          unit = t.item.unit,
          approx = d.status == IngredientStatus.ENOUGH_APPROX && t.take <= 0.0,
          isEstimate = t.isEstimate
        )
      }
    }
  }

  /** The −/+ step for a line: small amounts move in small steps. */
  fun step(line: DeductionLine): Double = when (line.unit.group) {
    UnitGroup.MASS, UnitGroup.VOLUME -> when (line.unit) {
      UnitCode.KILOGRAM, UnitCode.LITER -> 0.05
      UnitCode.TBSP, UnitCode.TSP -> 1.0
      else -> if (line.maxTake <= 200.0) 10.0 else 50.0
    }
    UnitGroup.COUNT -> when {
      line.unit != UnitCode.PCS -> 1.0
      // A loaf used by the slice, a head of garlic by the clove: one of those, not half the loaf.
      line.neededUnit == UnitCode.SLICE || line.neededUnit == UnitCode.CLOVE -> line.neededUnit.factorToBase
      else -> 0.5
    }
    UnitGroup.PACK -> 0.5
  }

  fun clamp(line: DeductionLine, value: Double): Double =
    KitchenEngine.roundQty(value.coerceIn(0.0, line.maxTake), line.unit)

  /** The amounts to pass to executeCookTransaction: only lines the cook changed. */
  fun overrides(lines: List<DeductionLine>, takes: Map<String, Double>): Map<String, Double> =
    lines.mapNotNull { line ->
      val v = takes[line.key] ?: return@mapNotNull null
      if (!line.adjustable) return@mapNotNull null
      val clamped = clamp(line, v)
      if (clamped == line.defaultTake) null else line.key to clamped
    }.toMap()
}

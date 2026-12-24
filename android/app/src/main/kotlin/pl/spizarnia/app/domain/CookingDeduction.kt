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
  /** CookingScaler.ingredientKey: the key of the override map. */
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
  val approx: Boolean
) {
  /** Nothing to deduct from: the product is not in the pantry. */
  val adjustable: Boolean get() = pantryItem != null && maxTake > 0.0
}

object CookingDeduction {

  /** The summary lines for [eval] (built by [KitchenEngine.evaluateRecipe] for the cooked servings). */
  fun lines(eval: RecipeEvaluation): List<DeductionLine> =
    eval.details.mapIndexed { idx, d ->
      val pantry = d.pantryItem
      val unit = pantry?.unit ?: d.recipeIngredient.unit
      val have = pantry?.quantity ?: 0.0
      val default = when {
        pantry == null || d.status == IngredientStatus.MISSING -> 0.0
        d.status == IngredientStatus.ENOUGH_APPROX -> 0.0
        else -> KitchenEngine.roundQty((have - d.willRemainQty).coerceIn(0.0, have))
      }
      DeductionLine(
        key = CookingScaler.ingredientKey(d.recipeIngredient, idx),
        ingredient = d.recipeIngredient,
        pantryItem = pantry,
        status = d.status,
        neededQty = d.neededQty,
        neededUnit = d.recipeIngredient.unit,
        defaultTake = default,
        maxTake = if (pantry == null) 0.0 else have,
        unit = unit,
        approx = d.status == IngredientStatus.ENOUGH_APPROX
      )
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
    KitchenEngine.roundQty(value.coerceIn(0.0, line.maxTake))

  /** The amounts to pass to executeCookTransaction: only lines the cook changed. */
  fun overrides(lines: List<DeductionLine>, takes: Map<String, Double>): Map<String, Double> =
    lines.mapNotNull { line ->
      val v = takes[line.key] ?: return@mapNotNull null
      if (!line.adjustable) return@mapNotNull null
      val clamped = clamp(line, v)
      if (clamped == line.defaultTake) null else line.key to clamped
    }.toMap()
}

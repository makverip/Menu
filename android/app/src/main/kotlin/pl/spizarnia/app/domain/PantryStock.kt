package pl.spizarnia.app.domain

import kotlin.math.ceil
import pl.spizarnia.app.domain.KitchenEngine.areUnitsCompatible
import pl.spizarnia.app.domain.KitchenEngine.convertIngredientQty
import pl.spizarnia.app.domain.KitchenEngine.estimateIngredientQty
import pl.spizarnia.app.domain.KitchenEngine.fromBaseUnit
import pl.spizarnia.app.domain.KitchenEngine.roundQty
import pl.spizarnia.app.domain.KitchenEngine.toBaseUnit
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.PantryTake
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.UnitCode
import pl.spizarnia.app.model.UnitGroup

/**
 * The pantry while one dish is being worked out. Every line takes from what the lines before it
 * left, and from every row of its product, so one egg is not enough for three lines of an egg each
 * and half an onion next to a kilo of them is plenty.
 */
internal class PantryStock(private val pantry: PantryIndex) {
  private val left = HashMap<String, Double>()

  class Drawn(
    val takes: List<PantryTake>,
    val haveQty: Double,
    val haveUnit: UnitCode,
    /** In the unit of the recipe's line; 0 = enough. */
    val missingQty: Double,
    /** The part of the need that is at home, 0..1. */
    val coverage: Double,
    /** It is at home, but in a unit that says nothing about the amount needed ("a pack"). */
    val isUnitUnknown: Boolean = false
  )

  /** How a row's unit relates to the recipe's, the surest first. */
  private enum class Relation { SAME_KIND, KNOWN_WEIGHT, TYPICAL_WEIGHT }

  fun draw(ing: RecipeIngredient, neededQty: Double): Drawn {
    val needUnit = ing.unit
    val rows = pantry.matchAll(ing.ingredientId, ing.namePl, ing.nameUk).filter { leftOf(it) > 0.0 }
    if (rows.isEmpty()) return nothingOf(neededQty, needUnit)

    val related = rows.mapNotNull { row -> relation(ing.ingredientId, row.unit, needUnit)?.let { row to it } }.sortedBy { it.second }
    val unknown = rows.filter { row -> related.none { it.first === row } }.map { PantryTake(it, leftOf(it), 0.0) }

    val needBase = toBaseUnit(neededQty, needUnit)
    var openBase = needBase
    var seenBase = 0.0
    val takes = ArrayList<PantryTake>(related.size)
    for ((row, relation) in related) {
      if (takes.isNotEmpty() && openBase <= EPS) break
      val available = leftOf(row)
      val rowBase = if (relation == Relation.SAME_KIND) toBaseUnit(available, row.unit)
      else toBaseUnit(estimateIngredientQty(ing.ingredientId, available, row.unit, needUnit) ?: 0.0, needUnit)
      seenBase += rowBase
      val take = if (rowBase >= openBase) {
        val restBase = rowBase - openBase
        val rest = if (relation == Relation.SAME_KIND) fromBaseUnit(restBase, row.unit)
        else estimateIngredientQty(ing.ingredientId, fromBaseUnit(restBase, needUnit), needUnit, row.unit) ?: 0.0
        openBase = 0.0
        roundQty((available - rest).coerceIn(0.0, available), row.unit)
      } else {
        openBase -= rowBase
        available
      }
      takes += PantryTake(row, available, take, isEstimate = relation == Relation.TYPICAL_WEIGHT)
    }

    val isEstimate = takes.any { it.isEstimate }
    val coverage = if (needBase > 0.0) ((needBase - openBase) / needBase).coerceIn(0.0, 1.0) else 1.0
    if (isEstimate && coverage >= ENOUGH_BY_ESTIMATE) openBase = 0.0
    val isUnitUnknown = openBase > EPS && unknown.isNotEmpty()
    val all = if (isUnitUnknown) takes + unknown else takes
    for (t in all) left[t.item.id] = roundQty(t.available - t.take, t.item.unit)

    val only = all.singleOrNull()
    return Drawn(
      takes = all,
      haveQty = only?.available ?: fromBaseUnit(seenBase, needUnit),
      haveUnit = only?.item?.unit ?: needUnit,
      missingQty = if (openBase <= EPS || isUnitUnknown) 0.0 else missing(openBase, needUnit, isEstimate),
      coverage = coverage,
      isUnitUnknown = isUnitUnknown
    )
  }

  /** The line turned out to need none of [takes]: they are there for the next ones again. */
  fun putBack(takes: List<PantryTake>): List<PantryTake> = takes.map {
    left[it.item.id] = roundQty(leftOf(it.item) + it.take, it.item.unit)
    it.copy(take = 0.0)
  }

  private fun leftOf(row: PantryItem): Double = left[row.id] ?: row.quantity

  private fun relation(ingredientId: String?, from: UnitCode, to: UnitCode): Relation? = when {
    areUnitsCompatible(from, to) -> Relation.SAME_KIND
    convertIngredientQty(ingredientId, 1.0, from, to) != null -> Relation.KNOWN_WEIGHT
    estimateIngredientQty(ingredientId, 1.0, from, to) != null -> Relation.TYPICAL_WEIGHT
    else -> null
  }

  /** Nobody buys 0,37 of an onion because its weight was guessed: a guess is rounded up to something one can buy. */
  private fun missing(openBase: Double, unit: UnitCode, isEstimate: Boolean): Double = when {
    !isEstimate -> fromBaseUnit(openBase, unit)
    unit.group == UnitGroup.MASS -> fromBaseUnit(ceil(openBase / 10.0) * 10.0, unit)
    else -> ceil(fromBaseUnit(openBase, unit))
  }

  companion object {
    /** As if the product were not in the pantry at all. */
    fun nothingOf(neededQty: Double, unit: UnitCode) = Drawn(emptyList(), 0.0, unit, neededQty, 0.0)

    private const val EPS = 1e-6

    /** Onions differ by more than this among themselves, so a guess this close is enough. */
    private const val ENOUGH_BY_ESTIMATE = 0.75
  }
}

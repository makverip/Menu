package pl.spizarnia.app.domain

import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.ShoppingItem

/**
 * Takes one action back by what it changed, not by putting old copies of the lists back: whatever
 * came in meanwhile, from this phone or from the family, stays.
 *
 * `before` and `after` are the list around the action, `now` is the list when "undo" was tapped.
 */
object ListUndo {

  fun pantry(
    now: List<PantryItem>,
    before: List<PantryItem>,
    after: List<PantryItem>,
    at: Long = System.currentTimeMillis()
  ): List<PantryItem> {
    val was = before.associateBy { it.id }
    val became = after.associateBy { it.id }
    val present = now.mapTo(HashSet()) { it.id }
    val kept = now.mapNotNull { row ->
      val a = became[row.id] ?: return@mapNotNull row
      val b = was[row.id]
      when {
        a == b -> row
        row == a -> b?.copy(updatedAt = at)
        !KitchenEngine.areUnitsCompatible(row.unit, a.unit) -> row
        else -> {
          val had = if (b == null || !KitchenEngine.areUnitsCompatible(b.unit, a.unit)) 0.0 else KitchenEngine.toBaseUnit(b.quantity, b.unit)
          val left = KitchenEngine.toBaseUnit(row.quantity, row.unit) + had - KitchenEngine.toBaseUnit(a.quantity, a.unit)
          if (b == null && left <= EPSILON) null
          else row.copy(quantity = KitchenEngine.fromBaseUnit(left.coerceAtLeast(0.0), row.unit), updatedAt = at)
        }
      }
    }
    // What the action took out altogether; a row that somebody deleted later stays deleted.
    return kept + before.filter { it.id !in became && it.id !in present }.map { it.copy(updatedAt = at) }
  }

  fun shopping(
    now: List<ShoppingItem>,
    before: List<ShoppingItem>,
    after: List<ShoppingItem>,
    at: Long = System.currentTimeMillis()
  ): List<ShoppingItem> {
    val was = before.associateBy { it.id }
    val became = after.associateBy { it.id }
    val present = now.mapTo(HashSet()) { it.id }
    val kept = now.mapNotNull { row ->
      val a = became[row.id] ?: return@mapNotNull row
      val b = was[row.id]
      when {
        a == b -> row
        row == a -> b?.copy(updatedAt = at)
        !KitchenEngine.areUnitsCompatible(row.unit, a.unit) -> row
        else -> {
          val had = if (b == null || !KitchenEngine.areUnitsCompatible(b.unit, a.unit)) 0.0 else KitchenEngine.toBaseUnit(b.neededQty, b.unit)
          val left = KitchenEngine.toBaseUnit(row.neededQty, row.unit) + had - KitchenEngine.toBaseUnit(a.neededQty, a.unit)
          if (left <= EPSILON) null
          else row.copy(neededQty = KitchenEngine.fromBaseUnit(left, row.unit), updatedAt = at)
        }
      }
    }
    return kept + before.filter { it.id !in became && it.id !in present }.map { it.copy(updatedAt = at) }
  }

  /** What the dishes had asked for, except in rows that another action changed since. */
  fun needs(now: DishNeeds, before: DishNeeds, after: DishNeeds): DishNeeds {
    val rows = LinkedHashMap(now.rows)
    for (id in before.rows.keys + after.rows.keys) {
      if (now.rows[id] != after.rows[id]) continue
      val was = before.rows[id]
      if (was == null) rows.remove(id) else rows[id] = was
    }
    return DishNeeds(rows)
  }

  private const val EPSILON = 1e-6
}

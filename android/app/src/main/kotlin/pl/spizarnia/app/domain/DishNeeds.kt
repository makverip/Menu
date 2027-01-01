package pl.spizarnia.app.domain

import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.CanonicalIngredient
import pl.spizarnia.app.model.IngredientEval
import pl.spizarnia.app.model.RecipeEvaluation
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.model.UnitCode

/** What one dish wants of a list row, in the base unit of [group]. */
@Serializable
data class DishNeed(
  val need: Double,
  /** The part of [need] the row grew by for this dish; the rest was on the list already. */
  val added: Double,
  /** The kind of unit the row had: a row changed from grams to packs starts over. */
  val group: String
)

/**
 * Which dish asked for how much of a shopping row: row id → recipe id → [DishNeed]. Without it 400 g
 * of chicken for one dish and 300 g for another would stay 400 g, because nobody could tell the
 * second dish from the first one asked for twice.
 *
 * It lives on this phone only. A row it knows nothing about (typed by hand, or added on another
 * phone of the family) counts as whatever amount it has, and the first dish may be cooked from it.
 */
@Serializable
data class DishNeeds(val rows: Map<String, Map<String, DishNeed>> = emptyMap()) {

  data class Added(val shopping: List<ShoppingItem>, val needs: DishNeeds, val addedCount: Int)

  /** Everything [eval]'s dish is short of. */
  fun addMissing(
    eval: RecipeEvaluation,
    shopping: List<ShoppingItem>,
    promos: List<StorePromo>,
    catalog: List<CanonicalIngredient>
  ): Added = add(eval, eval.details.filter { it.blocksReady }, shopping, promos, catalog)

  /** What [eval]'s dish is short of in [lines]; several lines of one product are one amount. */
  fun add(
    eval: RecipeEvaluation,
    lines: List<IngredientEval>,
    shopping: List<ShoppingItem>,
    promos: List<StorePromo>,
    catalog: List<CanonicalIngredient>
  ): Added {
    val recipeId = eval.recipe.id
    var list = shopping
    var needs = this
    var count = 0
    for (wanted in wantedOf(lines, catalog)) {
      val before = rowFor(list, wanted)
      val (next, changed) = KitchenEngine.ensureIngredientInShopping(
        list, wanted, promos, catalog, reservedBase = needs.others(before, recipeId)
      )
      // The row it went to: the one that was there, or the new one at the end.
      val row = before?.let { b -> next.firstOrNull { it.id == b.id && (!changed || it.neededQty != b.neededQty) } } ?: next.last()
      val wasBase = before?.takeIf { it.id == row.id }?.let { KitchenEngine.toBaseUnit(it.neededQty, it.unit) } ?: 0.0
      val grown = KitchenEngine.toBaseUnit(row.neededQty, row.unit) - wasBase
      val mine = needs.of(row, recipeId)
      needs = needs.with(row, recipeId, DishNeed(baseOf(wanted, row.unit) ?: grown, (mine?.added ?: 0.0) + grown, row.unit.group.name))
      list = next
      if (changed) count++
    }
    return Added(list, needs.keepOnly(list), count)
  }

  /** Whether the list has [detail]'s product in the amount [eval]'s dish needs, over what others asked for. */
  fun isOnList(eval: RecipeEvaluation, detail: IngredientEval, shopping: List<ShoppingItem>): Boolean {
    val wanted = wantedOf(linesLike(eval, detail), SeedCatalog.ingredients).firstOrNull() ?: return false
    val row = rowFor(shopping, wanted) ?: return false
    // A row in a unit that says nothing about the amount: on the list is all that can be told.
    val needed = baseOf(wanted, row.unit) ?: return true
    val has = KitchenEngine.toBaseUnit(row.neededQty, row.unit)
    val mine = of(row, eval.recipe.id)
    // Someone set the amount by hand after this dish was added: their number stands.
    if (mine != null && mine.need + EPS >= needed) return true
    return minOf(others(row, eval.recipe.id), has) + needed <= has + EPS
  }

  data class Removed(val shopping: List<ShoppingItem>, val needs: DishNeeds, /** The row that went away whole. */ val gone: ShoppingItem?)

  /** Takes back what [eval]'s dish put on the list; a row that is there for nothing else goes away. */
  fun remove(
    eval: RecipeEvaluation,
    detail: IngredientEval,
    shopping: List<ShoppingItem>,
    promos: List<StorePromo>,
    catalog: List<CanonicalIngredient>
  ): Removed {
    val wanted = wantedOf(linesLike(eval, detail), catalog).firstOrNull() ?: return Removed(shopping, this, null)
    val row = rowFor(shopping, wanted) ?: return Removed(shopping, this, null)
    val added = of(row, eval.recipe.id)?.added ?: 0.0
    val left = KitchenEngine.toBaseUnit(row.neededQty, row.unit) - added
    // Nothing was added for this dish: the tick stands for the row itself.
    if (added <= EPS || left <= EPS) {
      return Removed(shopping.filterNot { it.id == row.id }, copy(rows = rows - row.id), row)
    }
    val smaller = KitchenEngine.attachPromoAndPackSize(
      row.copy(neededQty = KitchenEngine.fromBaseUnit(left, row.unit), updatedAt = System.currentTimeMillis()), promos, catalog
    )
    return Removed(
      shopping.map { if (it.id == row.id) smaller else it },
      copy(rows = rows + (row.id to (rows[row.id].orEmpty() - eval.recipe.id))),
      null
    )
  }

  private fun of(row: ShoppingItem, recipeId: String): DishNeed? =
    rows[row.id]?.get(recipeId)?.takeIf { it.group == row.unit.group.name }

  private fun others(row: ShoppingItem?, recipeId: String): Double =
    row?.let { r -> rows[r.id].orEmpty().filter { it.key != recipeId && it.value.group == r.unit.group.name }.values.sumOf { it.need } } ?: 0.0

  private fun with(row: ShoppingItem, recipeId: String, need: DishNeed) =
    copy(rows = rows + (row.id to (rows[row.id].orEmpty() + (recipeId to need))))

  private fun keepOnly(shopping: List<ShoppingItem>): DishNeeds {
    val ids = shopping.mapTo(HashSet()) { it.id }
    return copy(rows = rows.filterKeys { it in ids })
  }

  companion object {
    private const val EPS = 0.01
    private val json = Json { ignoreUnknownKeys = true }

    fun decode(raw: String): DishNeeds =
      if (raw.isBlank()) DishNeeds() else runCatching { json.decodeFromString(serializer(), raw) }.getOrDefault(DishNeeds())

    fun encode(needs: DishNeeds): String = json.encodeToString(serializer(), needs)

    /** The lines of [detail]'s product that are short: they are bought as one. */
    fun linesLike(eval: RecipeEvaluation, detail: IngredientEval): List<IngredientEval> =
      eval.details.filter { it.missingQty > 0.0 && (it === detail || (it.blocksReady && productOf(it) == productOf(detail))) }

    fun productOf(detail: IngredientEval): String =
      detail.recipeIngredient.ingredientId?.takeIf { it.isNotBlank() } ?: KitchenEngine.cleanToken(detail.recipeIngredient.namePl)

    /** One row to buy per product, the lines' amounts added up where their units relate. */
    private fun wantedOf(lines: List<IngredientEval>, catalog: List<CanonicalIngredient>): List<ShoppingItem> {
      val wanted = ArrayList<Pair<String, ShoppingItem>>()
      for (line in lines) {
        val ing = line.recipeIngredient
        val product = productOf(line)
        var isAdded = false
        for (i in wanted.indices) {
          val (key, item) = wanted[i]
          if (key != product) continue
          val more = KitchenEngine.estimateIngredientQty(ing.ingredientId, line.missingQty, ing.unit, item.unit) ?: continue
          val sum = KitchenEngine.roundQty(item.neededQty + more)
          wanted[i] = key to item.copy(neededQty = sum, buyPackQty = sum)
          isAdded = true
          break
        }
        if (isAdded) continue
        val canonical = catalog.firstOrNull { it.id == ing.ingredientId }
        val aisle = canonical?.aisle ?: AisleCategory.PANTRY_SPICES
        wanted += product to ShoppingItem(
          id = "shop-${UUID.randomUUID()}",
          ingredientId = ing.ingredientId,
          namePl = ing.namePl,
          nameUk = ing.nameUk,
          neededQty = line.missingQty,
          unitCode = ing.unitCode,
          aisleId = aisle.id,
          nameEn = ing.nameEn.ifBlank { canonical?.nameEn.orEmpty() },
          nameRu = ing.nameRu.ifBlank { canonical?.nameRu.orEmpty() }
        )
      }
      return wanted.map { (_, item) ->
        // The amount the shop sells: whole loaves and heads, not slices and cloves.
        val (qty, unit) = KitchenEngine.toShoppingUnits(item.neededQty, item.unit)
        item.copy(neededQty = qty, unitCode = unit.id, buyPackQty = qty, buyPackUnitCode = unit.id)
      }
    }

    private fun rowFor(shopping: List<ShoppingItem>, wanted: ShoppingItem): ShoppingItem? =
      KitchenEngine.findActiveShoppingMatch(shopping, wanted.ingredientId, wanted.namePl, wanted.nameUk, wanted.unit)

    private fun baseOf(wanted: ShoppingItem, unit: UnitCode): Double? =
      KitchenEngine.estimateIngredientQty(wanted.ingredientId, wanted.neededQty, wanted.unit, unit)
        ?.let { KitchenEngine.toBaseUnit(it, unit) }
  }
}

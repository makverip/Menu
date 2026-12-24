package pl.spizarnia.app.data

import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.UsageObservation
import pl.spizarnia.app.domain.UsageStats

/**
 * Three-way merge for the family's shared lists.
 *
 * `base` is the server copy this phone last saw (or saved), `local` is the phone's list now and
 * `remote` is the server's list now. Comparing both sides with the base tells who changed what,
 * so two phones editing the same family never overwrite each other:
 *  - an item only one side added is kept;
 *  - an item one side deleted stays deleted (it was in the base), even if the other phone kept it;
 *  - when both sides changed the same item, every field one side left alone takes the other's
 *    value; a field both changed goes to the newer edit;
 *  - pantry quantities both phones changed add up: 1 l, one pours 0.2 l, the other 0.3 l → 0.5 l.
 */
object FamilyMerge {

  fun <T> mergeById(
    base: List<T>,
    local: List<T>,
    remote: List<T>,
    id: (T) -> String,
    mergeItem: (base: T?, local: T, remote: T) -> T
  ): List<T> {
    val baseById = base.associateBy(id)
    val localById = local.associateBy(id)
    val remoteById = remote.associateBy(id)
    val out = ArrayList<T>(maxOf(local.size, remote.size))

    for (l in local) {
      val key = id(l)
      val b = baseById[key]
      val r = remoteById[key]
      when {
        r == null && b == null -> out += l // added on this phone
        r == null -> Unit // deleted on another phone
        b == null -> out += mergeItem(null, l, r) // both added the same id (first sync)
        l == b -> out += r
        r == b -> out += l
        else -> out += mergeItem(b, l, r)
      }
    }
    for (r in remote) {
      val key = id(r)
      // Already handled above, or deleted on this phone since the last sync.
      if (key in localById || key in baseById) continue
      out += r // added on another phone
    }
    return out
  }

  /**
   * Same items regardless of order. Phones keep their lists in different orders (the database
   * sorts by name on load), so order alone must never count as a change worth uploading.
   */
  fun <T> sameItems(a: List<T>, b: List<T>, id: (T) -> String): Boolean =
    a.size == b.size && a.associateBy(id) == b.associateBy(id)

  fun sameMain(a: FamilyMainDoc, b: FamilyMainDoc): Boolean =
    sameItems(a.pantry, b.pantry) { it.id } &&
      sameItems(a.shoppingList, b.shoppingList) { it.id } &&
      sameItems(a.usage, b.usage) { it.id }

  fun sameRecipes(a: List<Recipe>, b: List<Recipe>): Boolean = sameItems(a, b) { it.id }

  fun mergePantry(base: List<PantryItem>, local: List<PantryItem>, remote: List<PantryItem>): List<PantryItem> =
    mergeById(base, local, remote, { it.id }, ::mergePantryItem).map { it.withKnownStockTime() }

  /** Items from before the reminder clock existed carry no stock time; their last edit stands in for it. */
  private fun PantryItem.withKnownStockTime(): PantryItem =
    if (stockedAt > 0L) this else copy(stockedAt = updatedAt)

  /**
   * The reminder clock is one unit: when one phone restocked the product its clock (and the
   * "still have" answers that belong to the old stock) wins; otherwise the later answer wins.
   */
  private fun reminderClockOwner(l: PantryItem, r: PantryItem): PantryItem = when {
    l.stocked != r.stocked -> if (l.stocked > r.stocked) l else r
    l.remindAfter != r.remindAfter -> if (l.remindAfter > r.remindAfter) l else r
    else -> if (l.snoozeCount >= r.snoozeCount) l else r
  }

  /**
   * The family's usage history: what either phone added is kept, what one side cleared stays
   * cleared, and only the newest few answers per product remain.
   */
  fun mergeUsage(base: List<UsageObservation>, local: List<UsageObservation>, remote: List<UsageObservation>): List<UsageObservation> =
    UsageStats.trimmed(mergeById(base, local, remote, { it.id }) { _, l, _ -> l })

  fun mergeShopping(base: List<ShoppingItem>, local: List<ShoppingItem>, remote: List<ShoppingItem>): List<ShoppingItem> =
    mergeById(base, local, remote, { it.id }, ::mergeShoppingItem)

  fun mergeRecipes(base: List<Recipe>, local: List<Recipe>, remote: List<Recipe>): List<Recipe> =
    mergeById(base, local, remote, { it.id }, ::mergeRecipe)

  fun mergePantryItem(b: PantryItem?, l: PantryItem, r: PantryItem): PantryItem {
    val preferLocal = l.updatedAt > r.updatedAt
    if (b == null) return if (preferLocal) l else r
    val p = Pick(b, l, r, preferLocal)
    val sameUnit = l.unitCode == b.unitCode && r.unitCode == b.unitCode
    val bothChangedQty = l.quantity != b.quantity && r.quantity != b.quantity
    val (quantity, unitCode) = when {
      // Both used (or added) some: apply both changes.
      sameUnit && bothChangedQty && l.quantity != r.quantity ->
        (l.quantity + r.quantity - b.quantity).coerceAtLeast(0.0) to b.unitCode
      else -> p.of { it.quantity to it.unitCode }
    }
    val (ingredientId, namePl, nameUk) = p.of { Triple(it.ingredientId, it.namePl, it.nameUk) }
    val clock = reminderClockOwner(l, r)
    return PantryItem(
      id = l.id,
      ingredientId = ingredientId,
      namePl = namePl,
      nameUk = nameUk,
      quantity = quantity,
      unitCode = unitCode,
      aisleId = p.of { it.aisleId },
      updatedAt = maxOf(l.updatedAt, r.updatedAt),
      imageUrl = p.of { it.imageUrl },
      stockedAt = clock.stocked,
      remindAfter = clock.remindAfter,
      snoozeCount = clock.snoozeCount
    )
  }

  fun mergeShoppingItem(b: ShoppingItem?, l: ShoppingItem, r: ShoppingItem): ShoppingItem {
    val preferLocal = l.updatedAt > r.updatedAt
    if (b == null) return if (preferLocal) l else r
    val p = Pick(b, l, r, preferLocal)
    val (ingredientId, namePl, nameUk) = p.of { Triple(it.ingredientId, it.namePl, it.nameUk) }
    val (neededQty, unitCode) = p.of { it.neededQty to it.unitCode }
    // The pack choice and the promo it was picked for only make sense together.
    val (pack, promoId) = p.of { (it.buyPackQty to it.buyPackUnitCode) to it.attachedPromoId }
    val (storeId, storeLocked) = p.of { it.assignedStoreId to it.isStoreLocked }
    return ShoppingItem(
      id = l.id,
      ingredientId = ingredientId,
      namePl = namePl,
      nameUk = nameUk,
      neededQty = neededQty,
      unitCode = unitCode,
      aisleId = p.of { it.aisleId },
      attachedPromoId = promoId,
      buyPackQty = pack.first,
      buyPackUnitCode = pack.second,
      isChecked = p.of { it.isChecked },
      updatedAt = maxOf(l.updatedAt, r.updatedAt),
      assignedStoreId = storeId,
      isStoreLocked = storeLocked,
      imageUrl = p.of { it.imageUrl }
    )
  }

  /**
   * Recipes carry no edit time, so a field both phones changed goes to the server's copy.
   * Every synced field is listed (RecipeMergeFieldsTest fails when a new Recipe field is missing);
   * isFavorite, isCustom and sharedWithFamily stay as this phone has them (as before v2), and
   * ingredient v2 fields travel inside [Recipe.ingredients].
   */
  fun mergeRecipe(b: Recipe?, l: Recipe, r: Recipe): Recipe {
    if (b == null) return r
    val p = Pick(b, l, r, preferLocal = false)
    return l.copy(
      titlePl = p.of { it.titlePl },
      titleUk = p.of { it.titleUk },
      categoryId = p.of { it.categoryId },
      timeMinutes = p.of { it.timeMinutes },
      baseServings = p.of { it.baseServings },
      emoji = p.of { it.emoji },
      ingredients = p.of { it.ingredients },
      stepsPl = p.of { it.stepsPl },
      stepsUk = p.of { it.stepsUk },
      imageUrl = p.of { it.imageUrl },
      cuisineId = p.of { it.cuisineId },
      // Recipe v2
      schema = p.of { it.schema },
      courseId = p.of { it.courseId },
      mealTimes = p.of { it.mealTimes },
      tags = p.of { it.tags },
      difficulty = p.of { it.difficulty },
      activeMinutes = p.of { it.activeMinutes },
      prepAhead = p.of { it.prepAhead },
      yieldMode = p.of { it.yieldMode },
      yieldCount = p.of { it.yieldCount },
      seasonMonths = p.of { it.seasonMonths },
      popularity = p.of { it.popularity },
      steps = p.of { it.steps }
    )
  }

  /** Recipe fields [mergeRecipe] deliberately keeps from the local copy. */
  val RECIPE_FIELDS_KEPT_LOCAL: Set<String> = setOf("id", "isFavorite", "isCustom", "sharedWithFamily")

  /** Per-field three-way choice: the side that changed a field wins; both changed → [preferLocal]. */
  private class Pick<T>(
    private val b: T,
    private val l: T,
    private val r: T,
    private val preferLocal: Boolean
  ) {
    fun <V> of(get: (T) -> V): V {
      val bv = get(b)
      val lv = get(l)
      val rv = get(r)
      return when {
        lv == bv -> rv
        rv == bv -> lv
        preferLocal -> lv
        else -> rv
      }
    }
  }
}

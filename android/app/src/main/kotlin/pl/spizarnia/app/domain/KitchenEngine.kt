package pl.spizarnia.app.domain

import java.util.Locale
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import pl.spizarnia.app.model.*

object KitchenEngine {

  fun roundQty(value: Double): Double =
    kotlin.math.round(value * 100.0) / 100.0

  fun formatQty(qty: Double, unit: UnitCode, lang: AppLanguage): String {
    val rounded = roundQty(qty)
    if (unit == UnitCode.MILLILITER && rounded >= 1000.0 && rounded % 100.0 == 0.0) {
      val liters = roundQty(rounded / 1000.0)
      val lStr = if (liters % 1.0 == 0.0) liters.toInt().toString()
      else String.format(Locale.GERMANY, "%.2f", liters).trimEnd('0').trimEnd(',')
      return "$lStr ${UnitCode.LITER.label(lang)}"
    }
    if (unit == UnitCode.GRAM && rounded >= 1000.0 && rounded % 100.0 == 0.0) {
      val kg = roundQty(rounded / 1000.0)
      val kStr = if (kg % 1.0 == 0.0) kg.toInt().toString()
      else String.format(Locale.GERMANY, "%.2f", kg).trimEnd('0').trimEnd(',')
      return "$kStr ${UnitCode.KILOGRAM.label(lang)}"
    }
    val numStr = if (rounded % 1.0 == 0.0) {
      rounded.toInt().toString()
    } else {
      String.format(Locale.GERMANY, "%.2f", rounded).trimEnd('0').trimEnd(',')
    }
    return "$numStr ${unit.label(lang)}"
  }

  fun formatPln(amount: Double): String =
    String.format(Locale.GERMANY, "%.2f zł", roundQty(amount))

  fun cleanToken(raw: String): String =
    raw.lowercase()
      .replace('’', '\'')
      .replace('`', '\'')
      .replace(Regex("\\([^)]*\\)"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()

  fun areUnitsCompatible(a: UnitCode, b: UnitCode): Boolean =
    a == b || a.group == b.group

  fun toBaseUnit(qty: Double, unit: UnitCode): Double =
    qty * unit.factorToBase

  fun fromBaseUnit(baseQty: Double, targetUnit: UnitCode): Double =
    roundQty(baseQty / targetUnit.factorToBase)

  fun resolveCanonical(rawName: String, catalog: List<CanonicalIngredient>): CanonicalIngredient? {
    val token = cleanToken(rawName)
    if (token.isEmpty()) return null

    catalog.firstOrNull { ing ->
      cleanToken(ing.namePl) == token ||
        cleanToken(ing.nameUk) == token ||
        ing.aliases.any { cleanToken(it) == token }
    }?.let { return it }

    if (token.length >= 3) {
      catalog.firstOrNull { ing ->
        val pl = cleanToken(ing.namePl)
        val uk = cleanToken(ing.nameUk)
        pl.contains(token) || token.contains(pl) ||
          uk.contains(token) || token.contains(uk) ||
          ing.aliases.any { a ->
            val ca = cleanToken(a)
            ca.length >= 3 && (ca.contains(token) || token.contains(ca))
          }
      }?.let { return it }
    }
    return null
  }

  fun findPantryMatch(
    pantry: List<PantryItem>,
    ingredientId: String?,
    namePl: String,
    nameUk: String
  ): PantryItem? {
    if (!ingredientId.isNullOrBlank()) {
      pantry.firstOrNull { it.ingredientId == ingredientId }?.let { return it }
    }
    val targetPl = cleanToken(namePl)
    val targetUk = cleanToken(nameUk)
    return pantry.firstOrNull { item ->
      val pPl = cleanToken(item.namePl)
      val pUk = cleanToken(item.nameUk)
      (targetPl.isNotEmpty() && (pPl == targetPl || pUk == targetPl)) ||
        (targetUk.isNotEmpty() && (pPl == targetUk || pUk == targetUk))
    }
  }

  fun isLowStock(item: PantryItem, catalog: List<CanonicalIngredient>): Boolean {
    val canonical = catalog.firstOrNull { it.id == item.ingredientId }
    if (canonical != null && areUnitsCompatible(item.unit, canonical.defaultUnit)) {
      val haveBase = toBaseUnit(item.quantity, item.unit)
      return haveBase > 0.0 && haveBase <= canonical.lowStockBaseQty
    }
    return when (item.unit) {
      UnitCode.PCS -> item.quantity <= 2.0
      UnitCode.GRAM -> item.quantity <= 120.0
      UnitCode.MILLILITER -> item.quantity <= 250.0
      UnitCode.KILOGRAM, UnitCode.LITER -> item.quantity <= 0.25
      else -> item.quantity <= 1.0
    }
  }

  fun countRecipesUsingIngredient(ingredientId: String, recipes: List<Recipe>): Int {
    if (ingredientId.isBlank()) return 0
    return recipes.count { r -> r.ingredients.any { it.ingredientId == ingredientId } }
  }

  fun bestPromoForIngredient(
    ingredientId: String?,
    storePromos: List<StorePromo>
  ): StorePromo? {
    if (ingredientId.isNullOrBlank()) return null
    // Price-less leaflet deals can't be used for cost estimates.
    return storePromos
      .filter { it.ingredientId == ingredientId && it.hasPrice }
      .maxByOrNull { it.discountPercent }
  }

  fun packsNeededForMissing(
    missingQty: Double,
    missingUnit: UnitCode,
    promo: StorePromo
  ): Int {
    if (missingQty <= 0.0) return 1
    if (!areUnitsCompatible(missingUnit, promo.packUnit)) return 1
    val needBase = toBaseUnit(missingQty, missingUnit)
    val packBase = toBaseUnit(promo.packQty, promo.packUnit)
    if (packBase <= 0.0) return 1
    return max(1, ceil(needBase / packBase).toInt())
  }

  fun estimateShoppingItemPrice(
    item: ShoppingItem,
    storePromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>
  ): Pair<Double, StorePromo?> {
    val promo = item.attachedPromoId?.let { pid -> storePromos.firstOrNull { it.id == pid && it.hasPrice } }
      ?: bestPromoForIngredient(item.ingredientId, storePromos)
    if (promo != null) {
      val packs = packsNeededForMissing(item.neededQty, item.unit, promo)
      return roundQty(promo.promoPrice * packs) to promo
    }
    val canonical = catalog.firstOrNull { it.id == item.ingredientId }
    if (canonical != null) {
      val packs = if (areUnitsCompatible(item.unit, canonical.defaultUnit)) {
        val needBase = toBaseUnit(item.neededQty, item.unit)
        val packBase = toBaseUnit(canonical.typicalPackQty, canonical.defaultUnit)
        if (packBase > 0.0) max(1, ceil(needBase / packBase).toInt()) else 1
      } else 1
      return roundQty(canonical.referencePackPricePln * packs) to null
    }
    return 0.0 to null
  }

  fun estimateShoppingBasket(
    shopping: List<ShoppingItem>,
    storePromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>
  ): ShoppingBasketEstimate {
    var total = 0.0
    var savings = 0.0
    for (item in shopping.filter { !it.isChecked }) {
      val (price, promo) = estimateShoppingItemPrice(item, storePromos, catalog)
      total += price
      if (promo != null) {
        val packs = packsNeededForMissing(item.neededQty, item.unit, promo)
        savings += promo.savingsAmount * packs
      }
    }
    return ShoppingBasketEstimate(
      estimatedTotalPln = roundQty(total),
      estimatedSavingsPln = roundQty(savings)
    )
  }

  fun evaluateRecipe(
    recipe: Recipe,
    pantry: List<PantryItem>,
    storePromos: List<StorePromo>,
    targetServings: Int = recipe.baseServings
  ): RecipeEvaluation {
    val safeBase = max(1, recipe.baseServings)
    val servings = max(1, targetServings)
    val scale = servings.toDouble() / safeBase.toDouble()

    val totalCount = recipe.ingredients.size
    if (totalCount == 0) {
      return RecipeEvaluation(
        recipe = recipe,
        servings = servings,
        readiness = ReadinessLevel.READY,
        matchPercent = 100,
        matchedCount = 0,
        missingCount = 0,
        totalCount = 0,
        details = emptyList(),
        promoMatchCount = 0,
        estimatedMissingPromoCost = 0.0,
        estimatedPromoSavings = 0.0
      )
    }

    var coverageSum = 0.0
    var matchedCount = 0
    var missingCount = 0
    var promoMatchCount = 0
    var promoMissingCost = 0.0
    var promoSavings = 0.0
    val details = ArrayList<IngredientEval>(totalCount)

    for (ing in recipe.ingredients) {
      val neededQty = roundQty(ing.quantity * scale)
      val needUnit = ing.unit
      val pantryItem = findPantryMatch(pantry, ing.ingredientId, ing.namePl, ing.nameUk)
      val promo = bestPromoForIngredient(ing.ingredientId, storePromos)

      if (pantryItem == null || pantryItem.quantity <= 0.0) {
        missingCount++
        if (promo != null) {
          promoMatchCount++
          val packs = packsNeededForMissing(neededQty, needUnit, promo)
          promoMissingCost += promo.promoPrice * packs
          promoSavings += promo.savingsAmount * packs
        }
        details.add(
          IngredientEval(
            recipeIngredient = ing,
            neededQty = neededQty,
            pantryItem = null,
            haveQty = 0.0,
            haveUnit = needUnit,
            missingQty = neededQty,
            willRemainQty = 0.0,
            status = IngredientStatus.MISSING,
            bestPromo = promo
          )
        )
        continue
      }

      val haveUnit = pantryItem.unit
      if (!areUnitsCompatible(haveUnit, needUnit)) {
        coverageSum += 1.0
        matchedCount++
        details.add(
          IngredientEval(
            recipeIngredient = ing,
            neededQty = neededQty,
            pantryItem = pantryItem,
            haveQty = pantryItem.quantity,
            haveUnit = haveUnit,
            missingQty = 0.0,
            willRemainQty = pantryItem.quantity,
            status = IngredientStatus.ENOUGH_APPROX,
            bestPromo = promo
          )
        )
        continue
      }

      val needBase = toBaseUnit(neededQty, needUnit)
      val haveBase = toBaseUnit(pantryItem.quantity, haveUnit)

      if (haveBase >= needBase) {
        coverageSum += 1.0
        matchedCount++
        val remain = max(0.0, fromBaseUnit(haveBase - needBase, haveUnit))
        details.add(
          IngredientEval(
            recipeIngredient = ing,
            neededQty = neededQty,
            pantryItem = pantryItem,
            haveQty = pantryItem.quantity,
            haveUnit = haveUnit,
            missingQty = 0.0,
            willRemainQty = remain,
            status = IngredientStatus.ENOUGH,
            bestPromo = promo
          )
        )
      } else {
        val ratio = if (needBase > 0.0) (haveBase / needBase).coerceIn(0.0, 1.0) else 0.0
        coverageSum += ratio
        missingCount++
        val deficit = fromBaseUnit(needBase - haveBase, needUnit)
        if (promo != null) {
          promoMatchCount++
          val packs = packsNeededForMissing(deficit, needUnit, promo)
          promoMissingCost += promo.promoPrice * packs
          promoSavings += promo.savingsAmount * packs
        }
        details.add(
          IngredientEval(
            recipeIngredient = ing,
            neededQty = neededQty,
            pantryItem = pantryItem,
            haveQty = pantryItem.quantity,
            haveUnit = haveUnit,
            missingQty = deficit,
            willRemainQty = 0.0,
            status = IngredientStatus.PARTIAL,
            bestPromo = promo
          )
        )
      }
    }

    val matchPercent = ((coverageSum / totalCount.toDouble()) * 100.0).roundToInt()
    val readiness = when {
      missingCount == 0 -> ReadinessLevel.READY
      missingCount <= 2 -> ReadinessLevel.ALMOST
      else -> ReadinessLevel.MISSING
    }

    return RecipeEvaluation(
      recipe = recipe,
      servings = servings,
      readiness = readiness,
      matchPercent = matchPercent,
      matchedCount = matchedCount,
      missingCount = missingCount,
      totalCount = totalCount,
      details = details,
      promoMatchCount = promoMatchCount,
      estimatedMissingPromoCost = roundQty(promoMissingCost),
      estimatedPromoSavings = roundQty(promoSavings)
    )
  }

  fun sortRecipeEvaluations(
    evaluations: List<RecipeEvaluation>,
    sortOrder: RecipeSortOrder = RecipeSortOrder.PANTRY_BEST
  ): List<RecipeEvaluation> {
    return when (sortOrder) {
      RecipeSortOrder.PANTRY_BEST -> evaluations.sortedWith(
        compareBy<RecipeEvaluation> {
          when (it.readiness) {
            ReadinessLevel.READY -> 0
            ReadinessLevel.ALMOST -> 1
            ReadinessLevel.MISSING -> 2
          }
        }
          .thenBy { it.missingCount }
          .thenByDescending { if (it.readiness != ReadinessLevel.READY) it.promoMatchCount else 0 }
          .thenByDescending { it.matchPercent }
          .thenByDescending { it.estimatedPromoSavings }
          .thenBy { it.recipe.timeMinutes }
      )
      RecipeSortOrder.FASTEST -> evaluations.sortedWith(
        compareBy<RecipeEvaluation> { it.recipe.timeMinutes }
          .thenBy { it.missingCount }
          .thenByDescending { it.matchPercent }
          .thenByDescending { it.promoMatchCount }
      )
      RecipeSortOrder.MAX_SAVINGS -> evaluations.sortedWith(
        compareByDescending<RecipeEvaluation> { it.estimatedPromoSavings }
          .thenByDescending { it.promoMatchCount }
          .thenBy { it.missingCount }
          .thenBy { it.recipe.timeMinutes }
      )
    }
  }

  fun mergeIntoPantry(
    pantry: List<PantryItem>,
    incoming: PantryItem
  ): List<PantryItem> {
    val mutable = pantry.toMutableList()
    val idx = mutable.indexOfFirst { existing ->
      val sameId = !incoming.ingredientId.isNullOrBlank() && existing.ingredientId == incoming.ingredientId
      val sameName = cleanToken(existing.namePl) == cleanToken(incoming.namePl)
      (sameId || sameName) && areUnitsCompatible(existing.unit, incoming.unit)
    }

    if (idx >= 0) {
      val existing = mutable[idx]
      val combinedBase = toBaseUnit(existing.quantity, existing.unit) + toBaseUnit(incoming.quantity, incoming.unit)
      mutable[idx] = existing.copy(
        quantity = fromBaseUnit(combinedBase, existing.unit),
        updatedAt = System.currentTimeMillis()
      )
      return mutable
    }

    mutable.add(incoming.copy(quantity = roundQty(incoming.quantity)))
    return mutable
  }

  fun attachPromoAndPackSize(
    item: ShoppingItem,
    storePromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>
  ): ShoppingItem {
    // A promo the user picked explicitly stays attached; it may be a product that isn't a recipe ingredient.
    val promo = item.attachedPromoId?.let { pid -> storePromos.firstOrNull { it.id == pid } }
      ?: bestPromoForIngredient(item.ingredientId, storePromos)
    if (promo != null) {
      val packs = packsNeededForMissing(item.neededQty, item.unit, promo)
      return item.copy(
        attachedPromoId = promo.id,
        buyPackQty = roundQty(promo.packQty * packs),
        buyPackUnitCode = promo.packUnitCode
      )
    }
    val canonical = catalog.firstOrNull { it.id == item.ingredientId }
    if (canonical != null && areUnitsCompatible(item.unit, canonical.defaultUnit)) {
      val needBase = toBaseUnit(item.neededQty, item.unit)
      val packBase = toBaseUnit(canonical.typicalPackQty, canonical.defaultUnit)
      val packs = if (packBase > 0) max(1, ceil(needBase / packBase).toInt()) else 1
      return item.copy(
        attachedPromoId = null,
        buyPackQty = roundQty(canonical.typicalPackQty * packs),
        buyPackUnitCode = canonical.defaultUnit.id
      )
    }
    return item.copy(
      attachedPromoId = null,
      buyPackQty = item.neededQty,
      buyPackUnitCode = item.unitCode
    )
  }

  fun mergeIntoShopping(
    shopping: List<ShoppingItem>,
    incoming: ShoppingItem,
    storePromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>
  ): List<ShoppingItem> {
    val mutable = shopping.toMutableList()
    val idx = mutable.indexOfFirst { existing ->
      val sameId = !incoming.ingredientId.isNullOrBlank() && existing.ingredientId == incoming.ingredientId
      val sameName = cleanToken(existing.namePl) == cleanToken(incoming.namePl)
      (sameId || sameName) && areUnitsCompatible(existing.unit, incoming.unit)
    }

    if (idx >= 0) {
      val existing = mutable[idx]
      val combinedBase = toBaseUnit(existing.neededQty, existing.unit) + toBaseUnit(incoming.neededQty, incoming.unit)
      val updated = existing.copy(
        neededQty = fromBaseUnit(combinedBase, existing.unit),
        isChecked = false,
        updatedAt = System.currentTimeMillis()
      )
      mutable[idx] = attachPromoAndPackSize(updated, storePromos, catalog)
      return mutable
    }

    mutable.add(attachPromoAndPackSize(incoming, storePromos, catalog))
    return mutable
  }

  fun findActiveShoppingMatch(
    shopping: List<ShoppingItem>,
    ingredientId: String?,
    namePl: String,
    nameUk: String
  ): ShoppingItem? {
    val active = shopping.filter { !it.isChecked }
    if (!ingredientId.isNullOrBlank()) {
      active.firstOrNull { it.ingredientId == ingredientId }?.let { return it }
    }
    val targetPl = cleanToken(namePl)
    val targetUk = cleanToken(nameUk)
    return active.firstOrNull { item ->
      val sPl = cleanToken(item.namePl)
      val sUk = cleanToken(item.nameUk)
      (targetPl.isNotEmpty() && (sPl == targetPl || sUk == targetPl)) ||
        (targetUk.isNotEmpty() && (sPl == targetUk || sUk == targetUk))
    }
  }

  /**
   * Ensures [incoming] is present in [shopping] with at least [incoming.neededQty],
   * without duplicating or summing if the user already added it from the recipe screen.
   */
  fun ensureIngredientInShopping(
    shopping: List<ShoppingItem>,
    incoming: ShoppingItem,
    storePromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>
  ): Pair<List<ShoppingItem>, Boolean> {
    val existing = findActiveShoppingMatch(
      shopping = shopping,
      ingredientId = incoming.ingredientId,
      namePl = incoming.namePl,
      nameUk = incoming.nameUk
    )
    if (existing == null) {
      val next = shopping + attachPromoAndPackSize(incoming, storePromos, catalog)
      return next to true
    }

    if (areUnitsCompatible(existing.unit, incoming.unit)) {
      val existingBase = toBaseUnit(existing.neededQty, existing.unit)
      val incomingBase = toBaseUnit(incoming.neededQty, incoming.unit)
      if (incomingBase > existingBase) {
        val toppedUp = attachPromoAndPackSize(
          existing.copy(
            neededQty = fromBaseUnit(incomingBase, existing.unit),
            updatedAt = System.currentTimeMillis()
          ),
          storePromos,
          catalog
        )
        val next = shopping.map { if (it.id == existing.id) toppedUp else it }
        return next to true
      }
    }
    return shopping to false
  }

  fun rebindShoppingPromosForStore(
    shopping: List<ShoppingItem>,
    storePromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>
  ): List<ShoppingItem> =
    shopping.map { attachPromoAndPackSize(it, storePromos, catalog) }

  fun compareStoresForShoppingList(
    shopping: List<ShoppingItem>,
    stores: List<Store>,
    allPromos: List<StorePromo>
  ): List<StoreBasketSummary> {
    val activeItems = shopping.filter { !it.isChecked }
    return stores.map { store ->
      val promos = allPromos.filter { it.storeId == store.id }
      var matches = 0
      var cost = 0.0
      var savings = 0.0
      for (item in activeItems) {
        val promo = bestPromoForIngredient(item.ingredientId, promos)
        if (promo != null) {
          matches++
          val packs = packsNeededForMissing(item.neededQty, item.unit, promo)
          cost += promo.promoPrice * packs
          savings += promo.savingsAmount * packs
        }
      }
      StoreBasketSummary(
        store = store,
        promoMatchesCount = matches,
        estimatedPromoCost = roundQty(cost),
        estimatedSavings = roundQty(savings)
      )
    }.sortedByDescending { it.estimatedSavings }
  }

  data class CookTransactionResult(
    val nextPantry: List<PantryItem>,
    val nextShopping: List<ShoppingItem>,
    val historyEntry: CookHistoryEntry,
    val deductedCount: Int,
    val addedToShoppingCount: Int
  )

  fun executeCookTransaction(
    recipe: Recipe,
    servings: Int,
    pantry: List<PantryItem>,
    shopping: List<ShoppingItem>,
    storePromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>,
    addMissingToShopping: Boolean = true,
    addDepletedToShopping: Boolean = true
  ): CookTransactionResult {
    val eval = evaluateRecipe(recipe, pantry, storePromos, servings)
    val mutablePantry = pantry.toMutableList()
    var nextShopping = shopping
    var deductedCount = 0
    var addedToShopping = 0

    for (detail in eval.details) {
      val pItem = detail.pantryItem
      if (pItem != null && detail.status != IngredientStatus.MISSING && detail.status != IngredientStatus.ENOUGH_APPROX) {
        val pIdx = mutablePantry.indexOfFirst { it.id == pItem.id }
        if (pIdx >= 0) {
          deductedCount++
          if (detail.willRemainQty <= 0.0) {
            mutablePantry.removeAt(pIdx)
            if (addDepletedToShopping && detail.missingQty <= 0.0) {
              val canonical = catalog.firstOrNull { it.id == pItem.ingredientId }
              val incoming = ShoppingItem(
                id = "shop-${UUID.randomUUID()}",
                ingredientId = pItem.ingredientId,
                namePl = pItem.namePl,
                nameUk = pItem.nameUk,
                neededQty = detail.neededQty,
                unitCode = detail.recipeIngredient.unitCode,
                aisleId = canonical?.aisle?.id ?: pItem.aisleId
              )
              nextShopping = mergeIntoShopping(nextShopping, incoming, storePromos, catalog)
              addedToShopping++
            }
          } else {
            mutablePantry[pIdx] = pItem.copy(
              quantity = detail.willRemainQty,
              updatedAt = System.currentTimeMillis()
            )
          }
        }
      }

      if (addMissingToShopping && detail.missingQty > 0.0) {
        val canonical = catalog.firstOrNull { it.id == detail.recipeIngredient.ingredientId }
        val incoming = ShoppingItem(
          id = "shop-${UUID.randomUUID()}",
          ingredientId = detail.recipeIngredient.ingredientId,
          namePl = detail.recipeIngredient.namePl,
          nameUk = detail.recipeIngredient.nameUk,
          neededQty = detail.missingQty,
          unitCode = detail.recipeIngredient.unitCode,
          aisleId = canonical?.aisle?.id ?: AisleCategory.PANTRY_SPICES.id
        )
        val (updatedShopping, wasAdded) = ensureIngredientInShopping(
          nextShopping,
          incoming,
          storePromos,
          catalog
        )
        nextShopping = updatedShopping
        if (wasAdded) addedToShopping++
      }
    }

    val history = CookHistoryEntry(
      id = "hist-${UUID.randomUUID()}",
      recipeId = recipe.id,
      titlePl = recipe.titlePl,
      titleUk = recipe.titleUk,
      emoji = recipe.emoji,
      servings = eval.servings,
      cookedAt = System.currentTimeMillis(),
      imageUrl = recipe.imageUrl
    )

    return CookTransactionResult(
      nextPantry = mutablePantry,
      nextShopping = nextShopping,
      historyEntry = history,
      deductedCount = deductedCount,
      addedToShoppingCount = addedToShopping
    )
  }

  data class MoveCheckedResult(
    val nextPantry: List<PantryItem>,
    val nextShopping: List<ShoppingItem>,
    val movedCount: Int
  )

  fun moveCheckedShoppingToPantry(
    pantry: List<PantryItem>,
    shopping: List<ShoppingItem>
  ): MoveCheckedResult {
    val checked = shopping.filter { it.isChecked }
    if (checked.isEmpty()) {
      return MoveCheckedResult(pantry, shopping, 0)
    }

    var nextPantry = pantry
    for (item in checked) {
      val incomingPantry = PantryItem(
        id = "pan-${UUID.randomUUID()}",
        ingredientId = item.ingredientId,
        namePl = item.namePl,
        nameUk = item.nameUk,
        quantity = if (item.buyPackQty > 0.0) item.buyPackQty else item.neededQty,
        unitCode = item.buyPackUnitCode,
        aisleId = item.aisleId,
        updatedAt = System.currentTimeMillis()
      )
      nextPantry = mergeIntoPantry(nextPantry, incomingPantry)
    }

    val remaining = shopping.filterNot { it.isChecked }
    return MoveCheckedResult(nextPantry, remaining, checked.size)
  }
}

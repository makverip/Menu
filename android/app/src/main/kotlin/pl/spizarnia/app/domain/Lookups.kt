package pl.spizarnia.app.domain

import java.util.concurrent.ConcurrentHashMap
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.StorePromo

/**
 * One shop's offers, found by id and by ingredient. A pass over the recipes asks for the best offer
 * some 5 000 times, and reading the whole leaflet each time is what made the app keep people waiting.
 */
class StoreOffers(val all: List<StorePromo>) {
  private val byId = HashMap<String, StorePromo>(all.size * 2)
  private val withTerms = HashMap<String, MutableList<StorePromo>>()
  private val usable = ConcurrentHashMap<String, List<StorePromo>>()

  init {
    for (promo in all) {
      byId.putIfAbsent(promo.id, promo)
      if (promo.hasTerms && promo.isCountable) withTerms.getOrPut(promo.ingredientId) { ArrayList(4) }.add(promo)
    }
  }

  fun withId(promoId: String?): StorePromo? = promoId?.let { byId[it] }

  /**
   * Offers for [ingredientId] whose price can be worked out: with a price, a "2+1" or a percentage on
   * them, on terms the household meets, and without those that only name the product.
   */
  fun usableFor(ingredientId: String): List<StorePromo> {
    val found = withTerms[ingredientId] ?: return emptyList()
    return usable.getOrPut(ingredientId) { found.filterNot { Lookalikes.isLookalike(ingredientId, it.productTitlePl) } }
  }
}

/** The offers of every shop. Built once for a set of leaflets: new leaflets always come as a new list. */
class WeekOffers private constructor(private val all: List<StorePromo>) {
  private val byStore: Map<String, StoreOffers> = all.groupBy { it.storeId }.mapValues { StoreOffers(it.value) }

  fun forStore(storeId: String): StoreOffers = byStore[storeId] ?: NONE

  /** Null when the shop has no offers this week. */
  fun find(storeId: String): StoreOffers? = byStore[storeId]

  companion object {
    private val NONE = StoreOffers(emptyList())

    @Volatile
    private var latest = WeekOffers(emptyList())

    fun of(promos: List<StorePromo>): WeekOffers =
      latest.takeIf { it.all === promos } ?: WeekOffers(promos).also { latest = it }
  }
}

/** The pantry, found by ingredient and by name. The first item wins, as when reading it from the top. */
class PantryIndex(val items: List<PantryItem>) {
  private val byIngredient = HashMap<String, PantryItem>()
  private val allByIngredient = HashMap<String, MutableList<PantryItem>>()
  private val placeByName = HashMap<String, Int>()

  init {
    items.forEachIndexed { place, item ->
      item.ingredientId?.let {
        byIngredient.putIfAbsent(it, item)
        allByIngredient.getOrPut(it) { ArrayList(2) }.add(item)
      }
      for (name in arrayOf(item.namePl, item.nameUk)) {
        val clean = KitchenEngine.cleanToken(name)
        if (clean.isNotEmpty()) placeByName.putIfAbsent(clean, place)
      }
    }
  }

  fun match(ingredientId: String?, namePl: String, nameUk: String): PantryItem? {
    if (!ingredientId.isNullOrBlank()) byIngredient[ingredientId]?.let { return it }
    if (placeByName.isEmpty()) return null
    val pl = placeByName[KitchenEngine.cleanToken(namePl)]
    val uk = placeByName[KitchenEngine.cleanToken(nameUk)]
    return listOfNotNull(pl, uk).minOrNull()?.let { items[it] }
  }

  /**
   * Every row a recipe's product can come from: "3 onions" and "1 kg of onions" are two rows of one, and
   * after them the closer named products that do as well ([ProductKin]).
   */
  fun matchAll(ingredientId: String?, namePl: String, nameUk: String): List<PantryItem> {
    val own = rowsOf(ingredientId, namePl, nameUk)
    val kin = ProductKin.of(ingredientId).flatMap { allByIngredient[it].orEmpty() }.filter { row -> ProductKin.counts(row) && own.none { it === row } }
    return if (kin.isEmpty()) own else own + kin
  }

  private fun rowsOf(ingredientId: String?, namePl: String, nameUk: String): List<PantryItem> {
    if (!ingredientId.isNullOrBlank()) allByIngredient[ingredientId]?.let { return it }
    val first = match(null, namePl, nameUk) ?: return emptyList()
    val names = setOf(KitchenEngine.cleanToken(namePl), KitchenEngine.cleanToken(nameUk)) - ""
    return items.filter { it === first || KitchenEngine.cleanToken(it.namePl) in names || KitchenEngine.cleanToken(it.nameUk) in names }
  }
}

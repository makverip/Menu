package pl.spizarnia.app.domain

import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.CanonicalIngredient
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.PriceKind
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.Store
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.ui.i18n.promoConditions
import pl.spizarnia.app.ui.i18n.promoWeight
import pl.spizarnia.app.ui.i18n.stringsFor

/**
 * Picks at most one store-promotion notification per day for the user's watched stores.
 * Pure Kotlin (no Android or java.util.Calendar classes) so it runs on JVM tests and compiles cleanly for iOS.
 */
object PromoAlertPicker {

  /** At most one promo alert every ~20 hours (daily slot without skipping due to small drift). */
  const val MIN_GAP_MS = 20L * 60 * 60 * 1000

  /** Default local hour for checking and notifying about new store deals. */
  const val DEFAULT_HOUR = 10

  /** What triggered today's promo alert. */
  sealed interface Pick {
    /** A new deal matches an unchecked item on the user's shopping list. */
    data class ShoppingMatch(
      val promo: StorePromo,
      val item: ShoppingItem,
      val extraMatches: Int
    ) : Pick

    /** A new deal matches a pantry product that is running low or due for a check-up. */
    data class LowPantryMatch(
      val promo: StorePromo,
      val item: PantryItem,
      val extraMatches: Int
    ) : Pick

    /** No personal matches today, so notify that fresh deals arrived in the watched stores. */
    data class NewOffers(
      val storeIds: List<String>,
      val newCount: Int,
      val primaryStoreId: String
    ) : Pick
  }

  /**
   * Returns the single best promo alert to show right now, or null if throttled or nothing new qualifies.
   */
  fun pick(
    promos: List<StorePromo>,
    watchedStoreIds: Set<String>,
    seenPromoIds: Set<String>,
    shopping: List<ShoppingItem>,
    pantry: List<PantryItem>,
    duePantryIds: Set<String>,
    catalog: Map<String, CanonicalIngredient>,
    now: Long,
    lastAlertAt: Long,
    allowGeneralFallback: Boolean
  ): Pick? {
    if (watchedStoreIds.isEmpty()) return null
    if (lastAlertAt > 0L && now - lastAlertAt < MIN_GAP_MS) return null

    val fresh = promos.filter { p ->
      p.storeId in watchedStoreIds &&
        p.id !in seenPromoIds &&
        p.priceKind == PriceKind.PROMO &&
        (p.hasPrice || p.isMultiBuy) &&
        !p.cardMissing
    }
    if (fresh.isEmpty()) return null

    val byIngredient = fresh
      .filter { it.ingredientId.isNotBlank() }
      .groupBy { it.ingredientId }

    fun bestPromoFor(ingredientId: String): StorePromo? =
      byIngredient[ingredientId]
        ?.maxWithOrNull(
          compareBy<StorePromo> { it.effectiveDiscountPercent }
            .thenBy { if (it.hasPrice) -it.promoPrice else Double.NEGATIVE_INFINITY }
        )

    // Priority 1: unchecked items on the shopping list.
    val shoppingMatches = shopping
      .filter { !it.isChecked && !it.ingredientId.isNullOrBlank() }
      .mapNotNull { item ->
        val p = bestPromoFor(item.ingredientId!!) ?: return@mapNotNull null
        item to p
      }
      .sortedWith(
        compareByDescending<Pair<ShoppingItem, StorePromo>> { it.second.effectiveDiscountPercent }
          .thenBy { if (it.second.hasPrice) it.second.promoPrice else Double.MAX_VALUE }
      )
    if (shoppingMatches.isNotEmpty()) {
      val (item, promo) = shoppingMatches.first()
      return Pick.ShoppingMatch(
        promo = promo,
        item = item,
        extraMatches = (shoppingMatches.size - 1).coerceAtLeast(0)
      )
    }

    // Priority 2: pantry items that are running low or due for a check-up.
    val lowMatches = pantry
      .filter { item ->
        val id = item.ingredientId ?: return@filter false
        if (item.id in duePantryIds) return@filter true
        val lowQty = catalog[id]?.lowStockBaseQty ?: return@filter false
        KitchenEngine.toBaseUnit(item.quantity, item.unit) <= lowQty
      }
      .mapNotNull { item ->
        val p = bestPromoFor(item.ingredientId!!) ?: return@mapNotNull null
        item to p
      }
      .sortedWith(
        compareByDescending<Pair<PantryItem, StorePromo>> { it.second.effectiveDiscountPercent }
          .thenBy { if (it.second.hasPrice) it.second.promoPrice else Double.MAX_VALUE }
      )
    if (lowMatches.isNotEmpty()) {
      val (item, promo) = lowMatches.first()
      return Pick.LowPantryMatch(
        promo = promo,
        item = item,
        extraMatches = (lowMatches.size - 1).coerceAtLeast(0)
      )
    }

    // Priority 3: general notice that new offers are available in watched stores.
    if (!allowGeneralFallback) return null
    val countsByStore = fresh
      .groupingBy { it.storeId }
      .eachCount()
      .entries
      .sortedByDescending { it.value }
      .map { it.key }
    return Pick.NewOffers(
      storeIds = countsByStore,
      newCount = fresh.size,
      primaryStoreId = countsByStore.first()
    )
  }

  /** Keeps only IDs that still exist in the current feed so the stored set stays small. */
  fun pruneSeenIds(seen: Set<String>, currentFeedIds: Set<String>): Set<String> =
    seen.intersect(currentFeedIds)

  fun parseIdSet(raw: String): Set<String> =
    raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

  fun encodeIdSet(ids: Set<String>): String =
    ids.sorted().joinToString(",")

  /** Target store ID to open when the user taps the notification. */
  fun targetStoreId(pick: Pick): String = when (pick) {
    is Pick.ShoppingMatch -> pick.promo.storeId
    is Pick.LowPantryMatch -> pick.promo.storeId
    is Pick.NewOffers -> pick.primaryStoreId
  }

  /** Formats (title, body) for the notification in [lang]. */
  fun formatText(pick: Pick, lang: AppLanguage, stores: List<Store>): Pair<String, String> {
    val str = stringsFor(lang)
    fun storeName(id: String) = stores.firstOrNull { it.id == id }?.name ?: id.replaceFirstChar { it.uppercase() }
    fun inSentence(text: String) = text.replaceFirstChar { it.lowercase() }

    /** "2,99 zł (за 1 шт при купівлі 3, з карткою Lidl Plus)": a price is never told without what it takes. */
    fun priceText(p: StorePromo): String {
      val price = if (p.hasPrice) "${KitchenEngine.formatPln(p.promoPrice)} ${promoWeight(p, lang)}".trim() else p.badgeText(lang)
      // "1+1 gratis" without a price is a condition already: only the card is left to name.
      val conditions = when {
        p.hasPrice -> promoConditions(p, str)
        p.needsLoyaltyCard -> listOf(str.onlyWithCard(p.loyaltyCard))
        else -> emptyList()
      }
      return if (conditions.isEmpty()) price else "$price (${conditions.joinToString(", ") { inSentence(it) }})"
    }
    fun untilText(p: StorePromo): String =
      p.validLabel.takeIf { it.isNotBlank() && it != "Gazetka tygodnia" }?.let { inSentence(str.offerDay(it)) }.orEmpty()

    return when (pick) {
      is Pick.ShoppingMatch -> {
        val name = pick.item.displayName(lang)
        val store = storeName(pick.promo.storeId)
        val price = priceText(pick.promo)
        val body = str.promoAlertShoppingBody(name, price, store, untilText(pick.promo), pick.extraMatches)
        str.promoAlertShoppingTitle to body
      }
      is Pick.LowPantryMatch -> {
        val name = pick.item.displayName(lang)
        val store = storeName(pick.promo.storeId)
        val price = priceText(pick.promo)
        val body = str.promoAlertLowPantryBody(name, price, store, untilText(pick.promo), pick.extraMatches)
        str.promoAlertLowPantryTitle to body
      }
      is Pick.NewOffers -> {
        val names = pick.storeIds.take(3).joinToString(", ") { storeName(it) }
        val body = str.promoAlertNewOffersBody(names, pick.newCount)
        str.promoAlertNewOffersTitle to body
      }
    }
  }
}

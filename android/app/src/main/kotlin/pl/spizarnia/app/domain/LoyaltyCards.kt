package pl.spizarnia.app.domain

import pl.spizarnia.app.model.StorePromo

/** Which supermarket loyalty cards the household has, and so which card prices are its own. */
object LoyaltyCards {

  /** Each chain's own name for the card its prices may need. */
  private val cardNames = mapOf(
    "biedronka" to "Moja Biedronka",
    "lidl" to "Lidl Plus",
    "kaufland" to "Kaufland Card",
    "auchan" to "Skarbonka Auchan",
    "netto" to "Netto+"
  )

  /** The stores whose leaflets have prices for card holders only. */
  val storesWithCard: Set<String> get() = cardNames.keys

  fun cardName(storeId: String): String = cardNames[storeId].orEmpty()

  /** [promos] with the card prices marked that a household without the cards of [storesWithoutCard] cannot pay. */
  fun mark(promos: List<StorePromo>, storesWithoutCard: Set<String>): List<StorePromo> = promos.map { promo ->
    val missing = promo.needsLoyaltyCard && promo.storeId in storesWithoutCard
    if (missing == promo.cardMissing) promo else promo.copy(cardMissing = missing)
  }
}

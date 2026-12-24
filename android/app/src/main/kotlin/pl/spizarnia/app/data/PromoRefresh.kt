package pl.spizarnia.app.data

import pl.spizarnia.app.model.PromoFeed
import pl.spizarnia.app.model.StoreFeedStatus
import pl.spizarnia.app.model.StorePromo

/**
 * A chain the server says it cannot read, and sends nothing of, keeps the offers already [stored]:
 * they still end on their own dates. A chain that is switched off or has no leaflet keeps none.
 */
fun PromoFeed.keepingUnread(stored: List<StorePromo>): PromoFeed {
  val sent = promos.mapTo(HashSet()) { it.storeId }
  val unread = stores.filter { it.status == StoreFeedStatus.UNAVAILABLE && it.storeId !in sent }.mapTo(HashSet()) { it.storeId }
  return if (unread.isEmpty()) this else copy(promos = promos + stored.filter { it.storeId in unread })
}

private val isoStart = Regex("^\\d{4}-(\\d{2})-(\\d{2})")

/** "24.12" for the server's "2026-12-24T…", or "" when it says nothing. */
fun offersReadDay(readAt: String): String =
  isoStart.find(readAt)?.let { "${it.groupValues[2]}.${it.groupValues[1]}" }.orEmpty()

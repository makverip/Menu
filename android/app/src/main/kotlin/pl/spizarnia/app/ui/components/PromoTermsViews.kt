package pl.spizarnia.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.ui.i18n.promoSmallPrint
import pl.spizarnia.app.ui.i18n.promoTerms
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.TextPrimary
import pl.spizarnia.app.ui.theme.TextSecondary
import pl.spizarnia.app.ui.theme.TextTertiary

/** What stands where an offer's price does, and what goes under it. */
data class PromoPriceText(val headline: String, val oldPrice: String, val badge: String, val terms: List<String>)

/**
 * "1,99 zł" with "за 1 шт при купівлі 3" under it. Without a price the mechanic itself is the
 * headline ("2+2 GRATIS") and is not repeated as a badge. [from]: the lowest price of a leaflet box.
 */
fun promoPriceText(promo: StorePromo, lang: AppLanguage, from: Double? = null): PromoPriceText {
  val str = stringsFor(lang)
  val badge = promo.badgeText(lang)
  val terms = promoTerms(promo, str)
  val headline = when {
    from != null -> str.priceFrom(KitchenEngine.formatPln(from))
    promo.hasPrice -> KitchenEngine.formatPln(promo.promoPrice)
    promo.hasUnclearCondition -> str.priceInLeaflet
    badge.isNotBlank() -> badge
    else -> terms.lastOrNull() ?: str.priceInLeaflet
  }
  return PromoPriceText(
    headline = headline,
    oldPrice = if (promo.hasPrice && !promo.isMultiBuy && promo.regularPrice > promo.promoPrice) KitchenEngine.formatPln(promo.regularPrice) else "",
    badge = badge.takeIf { it != headline }.orEmpty(),
    terms = terms - headline
  )
}

/** An offer in full: price, what it takes to pay it, the card and the limit. */
@Composable
fun PromoOfferSummary(promo: StorePromo, lang: AppLanguage, from: Double? = null) {
  val str = stringsFor(lang)
  val price = promoPriceText(promo, lang, from)
  Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(text = price.headline, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
      if (price.oldPrice.isNotBlank()) {
        Text(
          text = price.oldPrice,
          style = MaterialTheme.typography.bodyMedium,
          color = TextTertiary,
          textDecoration = TextDecoration.LineThrough
        )
      }
      if (price.badge.isNotBlank()) PromoBadgeChip(text = price.badge)
    }
    price.terms.forEachIndexed { i, line ->
      Text(
        text = line,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal,
        color = if (i == 0) TextPrimary else TextSecondary
      )
    }
    promoSmallPrint(promo, str).takeIf { it.isNotBlank() }?.let {
      Text(text = it, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    }
    // A box's products each have their own lowest price, shown on their rows.
    if (from == null && promo.lowestPrice30 > 0.0) {
      Text(
        text = str.lowestPrice30Line(KitchenEngine.formatPln(promo.lowestPrice30)),
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary
      )
    }
    Text(text = str.shopPriceDecides, style = MaterialTheme.typography.labelMedium, color = TextTertiary)
  }
}

/** Opens the leaflet on the chain's own website, in the browser; for an offer that has such a page. */
@Composable
fun ShowInLeafletButton(promo: StorePromo, lang: AppLanguage) {
  val uriHandler = LocalUriHandler.current
  SecondaryGrayButton(
    text = stringsFor(lang).showInLeafletBtn(promo.leafletPageNo),
    leadingIcon = SpizarniaIcons.PromoTag,
    onClick = { runCatching { uriHandler.openUri(promo.leafletUrl) } },
    modifier = Modifier.fillMaxWidth()
  )
}

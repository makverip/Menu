package pl.spizarnia.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.ui.i18n.promoLimit
import pl.spizarnia.app.ui.i18n.promoTerms
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.BgInput
import pl.spizarnia.app.ui.theme.InterFamily
import pl.spizarnia.app.ui.theme.ManropeFamily
import pl.spizarnia.app.ui.theme.SoftGreenText
import pl.spizarnia.app.ui.theme.TextPrimary
import pl.spizarnia.app.ui.theme.TextSecondary
import pl.spizarnia.app.ui.theme.TextTertiary

/** How many packs the price above takes, and what one costs: under it wherever an offer is shown. */
@Composable
fun PromoTermsLines(promo: StorePromo, lang: AppLanguage, fontSize: TextUnit = 12.sp) {
  promoTerms(promo, stringsFor(lang)).forEachIndexed { i, line ->
    Text(
      text = line,
      fontFamily = InterFamily,
      fontSize = fontSize,
      lineHeight = fontSize * 1.3f,
      fontWeight = if (i == 0 && (promo.isMultiBuy || promo.hasUnclearCondition)) FontWeight.SemiBold else FontWeight.Normal,
      color = if (i == 0 && (promo.isMultiBuy || promo.hasUnclearCondition)) TextPrimary else TextSecondary
    )
  }
}

/** An offer in full: price, what it takes to pay it, the card and the limit. */
@Composable
fun PromoOfferSummary(promo: StorePromo, lang: AppLanguage) {
  val str = stringsFor(lang)
  val badge = promo.badgeText(lang)
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.Top
  ) {
    if (badge.isNotBlank()) PromoBadgeChip(text = badge, isAccent = promo.isMultiBuy)
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      if (promo.hasPrice) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
          Text(
            text = KitchenEngine.formatPln(promo.promoPrice),
            fontFamily = ManropeFamily,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextPrimary
          )
          if (!promo.isMultiBuy && promo.regularPrice > promo.promoPrice) {
            Text(
              text = KitchenEngine.formatPln(promo.regularPrice),
              fontFamily = InterFamily,
              fontSize = 13.sp,
              color = TextTertiary,
              textDecoration = TextDecoration.LineThrough
            )
          }
        }
      }
      PromoTermsLines(promo, lang, fontSize = 13.sp)
      if (promo.needsLoyaltyCard) {
        Text(
          text = str.onlyWithCard(promo.loyaltyCard),
          fontFamily = InterFamily,
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
          color = SoftGreenText
        )
      }
      promoLimit(promo, str).takeIf { it.isNotBlank() }?.let {
        Text(text = it, fontFamily = InterFamily, fontSize = 12.sp, color = TextTertiary)
      }
    }
  }
}

@Composable
fun ShowInLeafletButton(lang: AppLanguage, onClick: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(BgInput)
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(SpizarniaIcons.PromoTag, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    Text(
      text = stringsFor(lang).showInLeafletBtn,
      fontFamily = InterFamily,
      fontSize = 14.sp,
      fontWeight = FontWeight.SemiBold,
      color = TextPrimary,
      modifier = Modifier.weight(1f)
    )
    Icon(SpizarniaIcons.ChevronRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
  }
}

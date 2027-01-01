package pl.spizarnia.app.ui.i18n

import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.BoxReadingStatus
import pl.spizarnia.app.model.PromoMechanicType
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.model.UnitCode

/**
 * The lines that go under an offer's price: how many packs it takes, and what a single one costs.
 * Empty for a plain discount with a price, which needs no explaining.
 */
fun promoTerms(promo: StorePromo, str: AppStrings): List<String> {
  if (promo.hasUnclearCondition) return listOf(str.conditionInLeaflet)
  val single = promo.singlePackPrice?.let { str.singlePackCosts(KitchenEngine.formatPln(it)) }
  val terms = when (promo.mechanicType) {
    PromoMechanicType.SINGLE_DISCOUNT -> null
    PromoMechanicType.MULTI_BUY_PRICE -> null
    PromoMechanicType.BUY_X_GET_Y_FREE -> str.takeAndPay(promo.minBuyQty, promo.minBuyQty - promo.freeQty)
    PromoMechanicType.SECOND_PERCENT_OFF -> str.secondPackCheaper(promo.secondDiscountPercent)
  }
  if (promo.hasPrice) {
    if (!promo.isMultiBuy) return emptyList()
    return listOf(str.perPackWhenBuying(promo.minBuyQty), single ?: str.singlePackFullPrice)
  }
  val noPrice = when {
    single != null -> single
    !promo.isMultiBuy && promo.discountPercent > 0 -> str.offUsualPrice(promo.discountPercent)
    promo.boxStatus == BoxReadingStatus.READ -> str.noPriceInLeaflet
    else -> str.priceInLeaflet
  }
  return listOfNotNull(terms, noPrice)
}

private val looseRx = Regex("""\bza (?:100 g|1 kg)$|(?<!\d )\bkg$""", RegexOption.IGNORE_CASE)

/** "за 100 г": the weight the price of loose goods is for, blank for goods in packs. */
fun promoWeight(promo: StorePromo, lang: AppLanguage): String {
  val isLoose = promo.packUnit == UnitCode.GRAM && looseRx.containsMatchIn(promo.productTitlePl.trim())
  return if (isLoose) stringsFor(lang).priceFor(KitchenEngine.formatQty(promo.packQty, promo.packUnit, lang)) else ""
}

/** "за 100 г · Від 28.12": that weight, and the day the offer starts or ends. */
fun promoSubtitle(promo: StorePromo, lang: AppLanguage): String =
  listOf(promoWeight(promo, lang), stringsFor(lang).offerDay(promo.validLabel)).filter { it.isNotBlank() }.joinToString(" · ")

/** What has to stand beside a price quoted on its own, as in a recipe or an alert: the condition and the card. */
fun promoConditions(promo: StorePromo, str: AppStrings): List<String> =
  listOfNotNull(
    if (promo.isMultiBuy || promo.hasUnclearCondition) promoTerms(promo, str).firstOrNull() else null,
    if (promo.needsLoyaltyCard) str.onlyWithCard(promo.loyaltyCard) else null
  )

fun promoPriceNote(promo: StorePromo, str: AppStrings): String = promoConditions(promo, str).joinToString(" · ")

/** "З карткою Moja Biedronka · Ліміт: 9 шт". */
fun promoSmallPrint(promo: StorePromo, str: AppStrings): String =
  listOf(if (promo.needsLoyaltyCard) str.onlyWithCard(promo.loyaltyCard) else "", promoLimit(promo, str))
    .filter { it.isNotBlank() }.joinToString(" · ")

/** "Ліміт: 9 шт". The feed's own words are Polish, so they stand only where it gives no number. */
fun promoLimit(promo: StorePromo, str: AppStrings): String =
  if (promo.limitPacks > 0) str.packsLimit(promo.limitPacks) else promo.limitLabel

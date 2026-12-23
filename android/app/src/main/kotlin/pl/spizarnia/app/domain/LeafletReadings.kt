package pl.spizarnia.app.domain

import kotlin.math.abs
import kotlin.math.roundToInt
import pl.spizarnia.app.data.GroceryClassifier
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.BoxReadingStatus
import pl.spizarnia.app.model.PromoMechanicType
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.model.UnitCode
import pl.spizarnia.app.model.UnitGroup

/** Puts what the phone read in the leaflet boxes ([LeafletBoxParser]) into the offers of the feed. */
object LeafletReadings {

  /** Each chain's own name for the card its prices may need. */
  private val cardNames = mapOf(
    "biedronka" to "Moja Biedronka",
    "lidl" to "Lidl Plus",
    "kaufland" to "Kaufland Card",
    "auchan" to "Skarbonka Auchan"
  )

  /** The stores whose leaflets have prices for card holders only. */
  val storesWithCard: Set<String> get() = cardNames.keys

  fun cardName(storeId: String): String = cardNames[storeId].orEmpty()

  /**
   * What a reading is stored under: the box's place in the leaflet and the price Blix gives. The
   * products of one box share a photo, so one reading serves them all. Blank when there is nothing to
   * read. Only for an offer as the feed has it: a reading may fill its price in.
   */
  fun keyOf(promo: StorePromo): String =
    if (promo.leafletPlace.isBlank() || promo.imageUrl.isBlank()) ""
    else "${promo.leafletPlace}|${(promo.promoPrice * 100).roundToInt()}"

  /** The feed with its boxes' small print filled in, for a household without the cards of [storesWithoutCard]. */
  fun applyAll(
    feed: List<StorePromo>,
    readings: Map<String, LeafletBoxReading>,
    storesWithoutCard: Set<String> = emptySet()
  ): List<StorePromo> = feed.map { promo ->
    val read = readings[keyOf(promo)]?.let { apply(promo, it) } ?: promo
    if (read.needsLoyaltyCard && read.storeId in storesWithoutCard) read.copy(cardMissing = true) else read
  }

  fun apply(promo: StorePromo, reading: LeafletBoxReading): StorePromo {
    if (reading.status != BoxReadingStatus.READ) return promo.copy(boxStatus = reading.status)
    val card = if (reading.needsCard) cardNames[promo.storeId].orEmpty() else ""
    val read = withPack(
      promo.copy(
        boxStatus = BoxReadingStatus.READ,
        promoPrice = if (promo.hasPrice) promo.promoPrice else reading.price,
        regularPrice = reading.regularPrice.takeIf { it > 0.0 } ?: promo.regularPrice,
        discountPercent = reading.discountPercent.takeIf { it > 0 } ?: promo.discountPercent,
        loyaltyCard = card.ifBlank { promo.loyaltyCard },
        limitPacks = reading.limitPacks
      ),
      reading
    )
    if (reading.secondPrice > 0.0) return withSecondFor(read, reading.secondPrice)
    // The feed's own title may name a deal ("2+2 gratis") the photo does not.
    if (reading.mechanicType == PromoMechanicType.SINGLE_DISCOUNT) return read
    return read.copy(
      mechanicType = reading.mechanicType,
      minBuyQty = reading.minBuyQty,
      freeQty = reading.freeQty,
      secondDiscountPercent = reading.secondDiscountPercent,
      promoBadgePl = "",
      promoBadgeUk = ""
    )
  }

  /** "Drugi za 1 zł" is a price for each of two; what it is depends on the first one's price. */
  private fun withSecondFor(promo: StorePromo, second: Double): StorePromo {
    val price = if (second % 1.0 == 0.0) "${second.roundToInt()} zł" else KitchenEngine.formatPln(second)
    val named = promo.copy(promoBadgePl = "Drugi za $price", promoBadgeUk = "Другий за $price")
    if (promo.regularPrice <= second) return named.copy(boxStatus = BoxReadingStatus.UNCLEAR)
    return named.copy(
      mechanicType = PromoMechanicType.MULTI_BUY_PRICE,
      minBuyQty = 2,
      promoPrice = KitchenEngine.roundQty((promo.regularPrice + second) / 2.0)
    )
  }

  private val soldInRolls = setOf("toilet_paper", "paper_towels")
  private const val MAX_ROLLS = 50.0

  /**
   * The pack the box prints, unless the title states one: "Szynka 1,99" is for 100 g, "Pomidory 8,99"
   * for 500 g. The feed knows only what such a product usually comes in.
   */
  private fun withPack(promo: StorePromo, reading: LeafletBoxReading): StorePromo {
    if (reading.packQty <= 0.0 || GroceryClassifier.parsePackSize(promo.productTitlePl) != null) return promo
    // "60 szt." of moist wipes are no 60 rolls, and "1 kg" on a paper towel is what it soaks up.
    val inRolls = reading.packUnitCode == LeafletBoxParser.ROLLS ||
      reading.packUnitCode == UnitCode.PCS.id && reading.packQty <= MAX_ROLLS && !promo.productTitlePl.contains("nawil", ignoreCase = true)
    if (promo.ingredientId in soldInRolls && !inRolls) return promo
    if (promo.ingredientId !in soldInRolls && reading.packUnitCode == LeafletBoxParser.ROLLS) return promo
    val own = promo.packUnit.group
    val counted = own == UnitGroup.COUNT
    val aisle = SeedCatalog.ingredient(promo.ingredientId)?.aisle
    val unit = when (reading.packUnitCode) {
      LeafletBoxParser.ROLLS -> UnitCode.PCS.id
      // Nine eggs instead of ten, three kiwis instead of one; a box of 50 capsules is counted as one box.
      UnitCode.PCS.id -> UnitCode.PCS.id.takeIf { counted && (promo.packQty > 1.0 || aisle != AisleCategory.HOUSEHOLD) }
      // Three croissants of 60 g are three times the price: what is sold by the piece stays so, but for
      // fruit priced by the kilo.
      else -> when (own) {
        UnitGroup.MASS -> UnitCode.GRAM.id
        UnitGroup.VOLUME -> UnitCode.MILLILITER.id
        UnitGroup.PACK -> null
        UnitGroup.COUNT -> UnitCode.GRAM.id.takeIf { isPerWeight(reading) && aisle == AisleCategory.VEG_FRUIT }
      }
    } ?: return promo
    if (promo.packUnitCode == unit && abs(promo.packQty - reading.packQty) < 1.0) return promo
    // Mayonnaise and cream are sold by the gram and by the millilitre: near enough the same, and the
    // recipes count in the product's own unit.
    return promo.copy(packQty = reading.packQty, packUnitCode = unit)
  }

  private fun isPerWeight(reading: LeafletBoxReading) =
    reading.packUnitCode == UnitCode.GRAM.id && (reading.packQty == 1000.0 || reading.packQty == 100.0)
}

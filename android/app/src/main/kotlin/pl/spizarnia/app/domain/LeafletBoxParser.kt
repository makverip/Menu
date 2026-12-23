package pl.spizarnia.app.domain

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import pl.spizarnia.app.model.BoxReadingStatus
import pl.spizarnia.app.model.PromoMechanicType

/** One line of text found on a leaflet photo, with its place on it. */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
  val height: Int get() = bottom - top
  val centerX: Int get() = (left + right) / 2
  val centerY: Int get() = (top + bottom) / 2
}

/**
 * What the price box of one leaflet offer says besides the price Blix publishes: how many packs the
 * price is for, what a single pack costs outside the deal, whether a loyalty card is needed.
 */
@Serializable
data class LeafletBoxReading(
  val status: BoxReadingStatus,
  val mechanicType: PromoMechanicType = PromoMechanicType.SINGLE_DISCOUNT,
  val minBuyQty: Int = 1,
  val freeQty: Int = 0,
  val secondDiscountPercent: Int = 0,
  /** "Drugi za 1 zł": what the second pack costs; 0 when the box does not put it so. */
  val secondPrice: Double = 0.0,
  /** The price itself, where Blix gives none and the box prints a plain one; 0 otherwise. */
  val price: Double = 0.0,
  /** One pack outside the deal; 0 when the box does not say. */
  val regularPrice: Double = 0.0,
  /** The discount the leaflet prints, when its prices bear it out; 0 otherwise. */
  val discountPercent: Int = 0,
  /** The price is only for holders of the store's loyalty card or app. */
  val needsCard: Boolean = false,
  /** Packs a day the deal is limited to; 0 when no limit is printed. */
  val limitPacks: Int = 0,
  /** The pack the price is for: the one the printed unit price proves, else the only one printed; 0 when unknown. */
  val packQty: Double = 0.0,
  /** "g", "ml", "pcs", or [LeafletBoxParser.ROLLS] for paper. */
  val packUnitCode: String = ""
)

/**
 * Reads a leaflet price box from the text a phone's own text recognition finds on its photo.
 *
 * Blix publishes one number per offer and not what it takes to pay it: butter "za 1,99 zł" is 1,99 zł
 * each when buying three and 5,99 zł otherwise. The box prints all of it, in each chain's own words:
 *
 *  - Biedronka: "66% TANIEJ PRZY ZAKUPIE 3 · KAŻDA Z 3 SZTUK 1,99 · cena za 1 szt. poza promocją 5,99";
 *  - Dino: "PRZY ZAKUPIE 3 SZTUK 1,59 ZA SZT. · Cena przy zakupie 1 szt. 1,84 zł (18,97 zł/kg)";
 *  - Kaufland: "KUP 1+1 GRATIS", "DRUGI TAŃSZY PRODUKT 80%";
 *  - Lidl: "Taniej drugi, tańszy produkt -50% · Aktywuj kupon", "2+1 za grosz";
 *  - Auchan: "30% TANIEJ! DRUGI TAŃSZY PRODUKT", "cena za 1 szt. poza promocją".
 *
 * Recognition slips ("KAŻDAZ2 szTUK", "obniżkq", "G,99"), so words are compared without spaces and
 * accents, and a number is believed only when another one on the box bears it out: a regular price
 * must fit the printed percentage, the arithmetic of the deal or the label it stands next to. What
 * cannot be made out is reported as such instead of guessed.
 */
object LeafletBoxParser {

  /** Bumped whenever the rules change, so stored readings are made again. */
  const val VERSION = 2

  /** The [LeafletBoxReading.packUnitCode] of "8 rolek": pieces, but only of a product sold in rolls. */
  const val ROLLS = "rolls"

  private const val MIN_LINES_TO_TRUST = 6

  /** A label alone vouches for a price up to this many times the promo price: beyond it, it is a price per kilo. */
  private const val MAX_LABELLED_RATIO = 3.0

  private class Line(val src: OcrLine) {
    /** Lower case, no accents, single spaces. */
    val folded: String = fold(src.text)

    /** [folded] without anything but letters, digits and the marks prices and deals are written with. */
    val compact: String = notCompactRx.replace(folded, "")
  }

  /** A price found on the box; [exact] when its comma was found too, not just "599". */
  private class Price(val value: Double, val line: Line, val exact: Boolean)

  private val combiningRx = Regex("\\p{M}+")
  private val spaceRx = Regex("\\s+")
  private val notCompactRx = Regex("[^a-z0-9%+,./=-]")

  /** Recognition reads "ą" as "q": Polish has no "q", so every one is an "a". */
  internal fun fold(text: String): String {
    val plain = combiningRx.replace(Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD), "")
    return spaceRx.replace(plain.replace('ł', 'l').replace('q', 'a').replace('ı', 'i'), " ").trim()
  }

  private const val NUMBER_WORDS = "dwoch|trzech|czterech|pieciu|szesciu"
  private val numberWord = mapOf("dwoch" to 2, "trzech" to 3, "czterech" to 4, "pieciu" to 5, "szesciu" to 6)

  /** "sztuk" as it comes out: "szTUK", "szrUK", "SszTUK". */
  private const val PIECES = "[sz5]{1,3}[tr]"
  private const val ZAKUPIE = "[z2][ao0]kup(?!ow)[a-z]{0,2}"

  // ── What it takes to pay the price ──────────────────────────────────────────────────────────

  private val buyXGetYRx = Regex("(?<![,.])([1-9])\\+([1-9])(?![0-9]|[,.][0-9])")

  /** "2+1 G" of "2+1 GRATIS" run together: "2+16". */
  private val gluedSetRx = Regex("([1-6]\\+1)[609]$")
  private val freeWordRx = Regex("grat[il1]s|zagrosz|1grosz|groszu|tansz|najtan")

  /** "przy zakupie czterech produktów, dwa najtańsze po 1 groszu", "czterech, najtańszy za 1 grosz". */
  private val groszSetRx =
    Regex("(?:$ZAKUPIE|kupujac)($NUMBER_WORDS|[2-6])[^%]{0,60}?(dwa|trzy)?(?:najta[a-z]{0,3}sz[a-z]{0,2})[^%]{0,24}?gros")

  /** "drugi za 1 grosz", "trzeci najtańszy produkt za grosz". */
  private val groszNthRx = Regex("(drugi|trzeci|czwarty)[ae]?[,.]?(?:naj)?[a-z,]{0,22}?[zp][ao](?:1gr|1?gros|.{0,22}?gros)")

  /** "Drugi tańszy produkt za 1 zł". */
  private val secondForRx = Regex("drugi(?!e)[,.]?(?:tansz[a-z]|taszy)?(?:produkt)?z[ao]([1-9][0-9]?(?:,[0-9]{2})?)z")
  private val secondForLineRx = Regex("drugi(?!e)[,.]?(?:tansz[a-z]|taszy)?(?:produkt)?z[ao]$")
  private val secondForPriceRx = Regex("^([1-9]?[0-9])(?:z[l1it]?|,?([0-9]9))$|^([1-9])$")
  private val nth = mapOf("drugi" to 2, "trzeci" to 3, "czwarty" to 4)

  private val secondWordRx = Regex("(?:drugi|2\\.)(?!e)[,.]?(?:tansz|taszy|produkt|$)")

  /** The same with its first word lost: Lidl's "ai. tańszy" over "produkt -50%". */
  private val cheaperOneRx = Regex("^(?!na)[^0-9]{0,6}tansz[yj]$")
  private val secondPercentRx = Regex("drugi(?!e)[,.]?(?:tansz[a-z]|taszy)?(?:produkt)?-?([1-9][0-9]|100)%")
  private val percentSecondRx = Regex("([1-9]0|[1-9]5|100)%(?:taniej)?!?(?:na)?drugi")
  private val percentLineRx = Regex("^[^0-9]{0,2}([1-9][0-9]|100)%[^0-9]{0,8}$")

  private val eachOfRx = Regex("kazdaz([2-9]|1[0-2])(?:$PIECES|opak|but|pusz)")
  private val whenBuyingRx =
    Regex("$ZAKUPIE\\|?(?:min[.]?)?([1-9][0-9]?|$NUMBER_WORDS)(?=\\||sz|st|opak|but|pusz|prod|kg|$)")
  private val whenBuyingLineRx = Regex("$ZAKUPIE$")
  private val dealLabelRx = Regex("^[a-z]{0,5}$ZAKUPIE")
  /** "1 puszka w 4-paku 2,99": a can's price, but the cans are sold by four. */
  private val inPackRx = Regex("w([2-9]|1[0-2])-?pak")
  private val onePieceRx = Regex("^1(?:pusz|but|szt|opak)")
  private val packsLineRx = Regex("^([2-9]|1[0-2])(?:$PIECES|opak|but|pusz)")
  private val whenPacksRx = Regex("przy([2-9]|1[0-2])(?:opak|szt)")
  private val conditionRx = Regex("$ZAKUPIE|kazdaz[0-9]|grat[il1]s|drugiz[ao]|drugi,?tansz|drugi\\+?[0-9]{2}%|zagrosz|1grosz|po1gros|tansz")

  /** "500 g + 150 g GRATIS" is a bigger pack, not a deal. */
  private val freeGramsRx = Regex("[0-9](?:g|ml|kg|l)grat[il1]s")

  // ── Prices ──────────────────────────────────────────────────────────────────────────────────

  private val priceRx = Regex("(?<![0-9,.])([0-9]{1,3}) ?[,.:] ?([0-9]{2})(?![0-9%])")
  private val barePriceRx = Regex("^[^0-9]{0,2}([0-9]{1,3})([0-9]{2})[^0-9%]{0,3}$")

  /** What follows a unit price: "39,96 zł/kg", "1,30 z/100g"; the "l" of "9,99 zł" is no litre. */
  private val unitAfterRx =
    Regex("^ ?(?:[-/]? ?[0-9]{1,3}[,.][0-9]{2} ?)?(?:z[a-z0-9&]?|2[il1]?)? ?[./|)]* ?n?(kg|k[a9]|(?<!z)l|(?<=/)[1t|\\\\]|100 ?g|100 ?ml|1 ?kg|100 9)(?![a-z0-9])")

  /** "5,98 zł/l" with its slash lost looks like a plain price; next to a size it can still prove the pack. */
  private val maybeLitreRx = Regex("^ ?zl{1,2}(?![a-z0-9/])")

  /** "Od pon., 14.12 do czw., 31.12" is a date, not 14,12 zł. */
  private val dateLineRx = Regex("\\b(?:od|do|pon|wt|sr|czw|pt|sob|niedz|dnia|poniedz[a-z]*|wtorek|wtork[a-z]*|srod[a-z]*|piat[a-z]*)\\b")

  /** The same with its unit cut off by the photo's edge: "16,63 zł/". */
  private val perUnitRx = Regex("^ ?z[a-z0-9&]? ?/ ?(?!szt|op|but|p[au])")

  /** What precedes one: "1 kg = 19,97", "(=100 g 3,84", and both of "(=100 g 2,76-3,02)". */
  private val unitBeforeRx = Regex("(1 ?kg|1 ?l|100 ?g|100 ?ml) ?[=-]? ?(?:[0-9]{1,3}[,.][0-9]{2} ?- ?)?$")

  /** "(=1 l 47,98)" with its unit lost: "(=1|47,98)", "(=147,98)". Nothing after a "=" is a pack's price. */
  private val afterEqualsRx = Regex("= ?(?:1 ?[li1|!]? ?)?$")
  private val smudgedLitreRx = Regex("= ?1 ?[li1|!]? ?([0-9]{1,2})[,.]([0-9]{2})")
  private val barePercentRx = Regex("^-?([1-9][05])%$")
  private val printedPercentRx = Regex("(?:-([1-9][0-9])%)|(?:([1-9][0-9])% ?tan)")

  /** A slanted "-33%" alone on its line: "-33:", "-33". */
  private val smudgedPercentRx = Regex("^- ?([1-9][0-9]) ?[:;]?$")
  private val outsideDealRx = Regex("pozapromo|bezpromo|bezkart|regularn|sprzedpierw|przedobni|przedcbni|staracena|cenastandard")
  private val starredRx = Regex("[0-9]{2} ?\\*$")
  private val lowestPriceRx = Regex("30dni|na[jmi][a-z]{0,3}nizsz|nojniz|ostatnich")
  private val perPackRx =
    Regex("(?<![0-9,.])([1-9]|1[0-2]) ?(?:szt|st|opak)(?![a-z])[^(0-9]{0,6}([0-9][0-9,.]{1,5})?(?:[^(]{0,9}\\(([0-9]{1,3}[,.][0-9]{2}))?")
  private val onePackRx = Regex("cena z[ao] [1li] ?(?:szt|opak)[.]? ?[-:]? ?([0-9]{1,3})[,.]([0-9]{2})")
  /** Kaufland's steps: "KUP 1 i więcej – przy zakupie 1-2 opak. 3,29", then a price for 3-4 and one for 5. */
  private val firstStepRx = Regex("(?:^|[^0-9])1-[2-9](?:opak|szt|but)")
  private val withoutCardRx = Regex("cena bez kart[a-z]? ?[-:=]? ?([0-9]{1,3})[,.]([0-9]{2})")

  // ── Small print ─────────────────────────────────────────────────────────────────────────────

  private val limitRx =
    Regex("limit[a-z]{0,9}[:.]?([1-9][0-9]?)(?:szt|sit|st|opak|but)[.,]?(gratis|zrab|za[0-9g]|zaar)?")

  /** Kaufland's "do 3 opak." over the price and "cena … powyżej 3 opak. z kartą" under it. */
  private val upToRx = Regex("^do([2-9]|1[0-2])(?:opak|szt)|powyzej([2-9]|1[0-2])(?:opak|szt)")
  private val sizeRx = Regex("(?<![0-9,.x/])([0-9]{1,4}(?:[,.][0-9]{1,2})?) ?(kg|g|ml|l)(?![a-z0-9=])")

  /** "4 x 1 l": the bottles of a multipack, sold together. */
  private val timesSizeRx = Regex("(?<![0-9,.])([2-9]|1[0-9]|2[0-4]) ?x ?([0-9]{1,4}(?:[,.][0-9]{1,2})?) ?(kg|g|ml|l)(?![a-z0-9=])")

  /** Sizes that are not the pack's: limits, the weight without brine, "każdy kolejny kilogram", a unit price. */
  private val notPackRx = Regex("limit|odsacz|kupon|paragon|konto|\\bkart|zl ?/|kazdy|kolejn")
  private val otherPriceRx = Regex("promocj|przed ?ob")

  /** "kg" or "/100 g" alone beside the big price, "1 kg" often as "Tkg" and "/100 g" as "h00g". */
  private val kiloLineRx = Regex("^[^a-z0-9]{0,2}[1tlij|]? ?kg[.,:]?$")
  private val hundredLineRx = Regex("^(?:[/(|]{0,2}[1lihnt]|/) ?00 ?[g9][.,:]?$")

  /** "Cena za 1 kg przed obniżką" names what both prices are for. */
  private val priceBasisRx = Regex("cen[aoe] ?z?[ao]? ?(?:[1tlij|]? ?(kg)|[1li]00 ?g)(?![a-z0-9])")
  private val smudgedOneRx = Regex("(?<![a-z0-9,.])[tlij|!] ?(kg|l)(?![a-z0-9])")

  /** "500 g" alone on its line comes out as "500 9" or "5009"; "799" and "13 9" are prices. */
  private val smudgedGramRx = Regex("^([1-9][0-9][05](?= )|[5-9][05](?= )|[1-9][0-9]0) ?9$")

  /** "750 g + 150 g gratis" is a pack of 900 g. */
  private val plusSizeRx = Regex("(?<![0-9,.x/])([0-9]{1,4}) ?(g|ml) ?\\+ ?([0-9]{1,4}) ?(g|ml)(?![a-z0-9=])")
  private val afterUnitPriceRx = Regex("^ ?\\)? ?(?:=|/|[-+:]? ?[0-9]{1,3}[,.][0-9]{2}|[-:]? ?[0-9]{3,4}(?![0-9 ]))")
  private val beforeUnitPriceRx = Regex("(?:\\b(?:za|do|po)|[/=+-]|[,.] ?[0-9]{2}) ?$")

  private val rollsRx = Regex("(?:^|[a-z], ?)([1-9][0-9]?|[li]) ?rol[a-z]{1,3}[.,]?$")

  /** "ziarno,300 g", "400 g/240 g", "250 mil", "1,75 I:" */
  private val gluedCommaRx = Regex("(?<=[a-z]),(?=[0-9])")
  /** "750/600 g": either of two kinds, each with its own unit price. */
  private val twoSizesRx = Regex("(?<![0-9,.])([0-9]{2,4}) ?/ ?([0-9]{2,4}) ?(g|ml)(?![a-z0-9=])")
  private val gluedSlashRx = Regex("(?<=[gl]) ?/ ?(?=[0-9])")
  private val smudgedMlRx = Regex("(?<=[0-9]) ?m[il1]l(?![a-z0-9])")
  private val smudgedLitreSizeRx = Regex("((?<![0-9,.])[0-9][,.][0-9]{1,2}|, 1) ?[i|!](?![a-z0-9])")

  /** "0,7 l" read as "0,71": also the price of something, so only for a unit price to bear out. */
  private val smudgedLitresRx = Regex("^([0-3],[0-9]{1,2}|[1-3])1$")
  private val piecesRx = Regex("(?:^|[a-z], ?)([1-9][0-9]?) ?szt[.,:]*(?: ?opak[a-z]*)?$")
  private val pieceUnitRx = Regex("(?<![0-9])[1li] ?szt[. ]*[=-]? ?([0-9]{1,2})[,.]([0-9]{2})|(?<![0-9,.])([0-9]{1,2})[,.]([0-9]{2}) ?z[l1it]? ?/ ?szt")

  /**
   * What the box says about an offer Blix prices at [price] (0 when it gives none), from the [lines]
   * found on its photo, [storeId] telling whose loyalty scheme to look for.
   */
  fun read(lines: List<OcrLine>, price: Double, storeId: String): LeafletBoxReading = readAll(listOf(lines), price, storeId)

  /**
   * The same from several [looks] at one photo, in its own size and enlarged: recognition loses other
   * lines each time, and what one look missed the next one often finds.
   */
  fun readAll(looks: List<List<OcrLine>>, price: Double, storeId: String): LeafletBoxReading {
    val all = looks.map { look(it, price, storeId) }
    val reading = all.map { it.reading }.reduce(::merge)
    if (reading.status != BoxReadingStatus.READ || reading.packQty > 0.0) return reading
    // Two sizes on one photo, or two readings of one size, leave it open which is the pack.
    val (qty, unit) = all.flatMap { it.sizes }.distinct().singleOrNull() ?: return reading
    return reading.copy(packQty = qty, packUnitCode = unit)
  }

  /** Whether one look was enough: the price was seen, and what one pack costs if the price takes several. */
  fun isEnough(lines: List<OcrLine>, price: Double, storeId: String): Boolean = look(lines, price, storeId).isWhole

  /** [sizes] are the packs the photo names, for a [reading] whose own unit price proves none. */
  private class Look(val reading: LeafletBoxReading, val isWhole: Boolean, val sizes: List<Pair<Double, String>> = emptyList())

  private fun merge(a: LeafletBoxReading, b: LeafletBoxReading): LeafletBoxReading {
    fun hasDeal(r: LeafletBoxReading) = r.status == BoxReadingStatus.READ && r.mechanicType != PromoMechanicType.SINGLE_DISCOUNT
    val best = when {
      hasDeal(a) && hasDeal(b) -> if (a.regularPrice <= 0.0 && b.regularPrice > 0.0) b else a
      hasDeal(a) -> a
      hasDeal(b) -> b
      // A condition only one of them noticed is there all the same.
      a.status == BoxReadingStatus.UNCLEAR || b.status == BoxReadingStatus.UNCLEAR -> return LeafletBoxReading(BoxReadingStatus.UNCLEAR)
      a.status != BoxReadingStatus.READ -> b
      b.status != BoxReadingStatus.READ -> a
      else -> if (a.regularPrice <= 0.0 && b.regularPrice > 0.0) b else a
    }
    val other = if (best === a) b else a
    return best.copy(
      needsCard = a.needsCard || b.needsCard,
      limitPacks = if (best.limitPacks > 0) best.limitPacks else if (other.mechanicType == best.mechanicType) other.limitPacks else 0,
      packQty = if (best.packQty > 0.0) best.packQty else other.packQty,
      packUnitCode = if (best.packQty > 0.0) best.packUnitCode else other.packUnitCode
    )
  }

  private fun unread(status: BoxReadingStatus) = Look(LeafletBoxReading(status), isWhole = false)

  private fun look(lines: List<OcrLine>, price: Double, storeId: String): Look {
    // "cena bez karty – 33,90 zł" or "Limit … na kartę MB" at the photo's very top ends the box above this one.
    val edge = (lines.maxOfOrNull { it.bottom } ?: 0) * 0.02
    val page = lines.map { Line(it) }.filter {
      it.compact.isNotEmpty() && !(it.src.top <= edge && ("bezkart" in it.compact || "kartemb" in it.compact))
    }
    val all = page.joinToString("") { it.compact }
    val prices = page.flatMap { pricesOf(it) }
    val seen = price > 0.0 && isPrinted(price, page, prices)

    // Blix's own price check in the shop ("Kupione za: 7,99"): a price that was paid, with no conditions.
    if ("kupioneza" in all) {
      // The product and its pack are named right by that line; further off is a photo with whatever its label says.
      val label = page.firstOrNull { "kupione" in it.compact }
      val named = page.filter { statedSizes(listOf(it)).isNotEmpty() }
      val sizes = statedSizes(if (label == null) named else listOfNotNull(named.minByOrNull { distance(it.src, label.src) }))
      return Look(LeafletBoxReading(BoxReadingStatus.READ), isWhole = sizes.isNotEmpty(), sizes = sizes)
    }

    val set = setPrice(page, all, price, prices)
    val deal = freeSet(page, all, set, price, prices) ?: secondDiscount(page, all) ?: set
    if (deal == null && !(set == null && isNeighbours(page, price, prices)) && conditionRx.containsMatchIn(freeGramsRx.replace(all, ""))) {
      return unread(BoxReadingStatus.UNCLEAR)
    }
    // A condition is printed as big as the price: a box with its small print read and no condition in it has none.
    if (deal == null && !seen && page.count { it.compact.length >= 4 } < MIN_LINES_TO_TRUST) {
      return unread(BoxReadingStatus.UNREADABLE)
    }

    val percents = printedPercents(page, all, deal)
    val regular = regularPrice(deal, price, percents, page, prices)
    // "Taniej -30%" over a whole line of products has no price to print; "Cena regularna 6,49" is one.
    val plain = deal == null && price <= 0.0
    if (plain && percents.size != 1 && regular <= 0.0) return unread(BoxReadingStatus.UNREADABLE)
    val pack = if (price > 0.0) provenPack(page, price) ?: provenPieces(page, all, prices, price, regular, deal) else null
    val reading = LeafletBoxReading(
      status = BoxReadingStatus.READ,
      mechanicType = deal?.type ?: PromoMechanicType.SINGLE_DISCOUNT,
      minBuyQty = deal?.packs ?: 1,
      freeQty = deal?.free ?: 0,
      secondDiscountPercent = deal?.secondPercent ?: 0,
      secondPrice = deal?.secondPrice ?: 0.0,
      price = if (plain && percents.isEmpty()) regular else 0.0,
      regularPrice = if (plain && percents.isEmpty()) 0.0 else regular,
      discountPercent = when {
        price > 0.0 && regular > price -> ((1.0 - price / regular) * 100.0 + 0.2).toInt()
        plain -> percents.singleOrNull() ?: 0
        else -> 0
      },
      needsCard = needsCard(page, all, storeId),
      limitPacks = limitPacks(page, all, deal),
      packQty = pack?.first ?: 0.0,
      packUnitCode = pack?.second.orEmpty()
    )
    return Look(reading, isWhole = if (deal != null) regular > 0.0 || price <= 0.0 else seen || plain, sizes = statedSizes(page))
  }

  private class Deal(
    val type: PromoMechanicType,
    val packs: Int,
    val free: Int = 0,
    val secondPercent: Int = 0,
    val secondPrice: Double = 0.0
  )

  /** "2+1 gratis", "2+1 za grosz", "przy zakupie czterech dwa najtańsze po 1 groszu". */
  private fun freeSet(page: List<Line>, all: String, set: Deal?, price: Double, prices: List<Price>): Deal? {
    // The deal's own line is little else than "2+1": "10+2 gratis" in a product's name is its pack.
    page.map { it to gluedSetRx.replace(it.compact, "$1") }.filter { (_, t) -> t.length <= 16 && buyXGetYRx.containsMatchIn(t) }
      .maxByOrNull { (l, _) -> l.src.height }?.let { (_, text) ->
      val (buy, free) = buyXGetYRx.find(text)!!.destructured.let { (x, y) -> x.toInt() to y.toInt() }
      // Where the word "gratis" was lost, the price has to be the regular one spread over the set.
      val proven = freeWordRx.containsMatchIn(all) || set?.packs == buy + free ||
        price > 0.0 && prices.any { near(it.value * buy / (buy + free), price) }
      if (free <= buy && proven) return Deal(PromoMechanicType.BUY_X_GET_Y_FREE, buy + free, free)
    }
    groszSetRx.find(all)?.let { m ->
      val packs = numberWord[m.groupValues[1]] ?: m.groupValues[1].toInt()
      val free = when (m.groupValues[2]) { "dwa" -> 2; "trzy" -> 3; else -> 1 }
      if (free < packs) return Deal(PromoMechanicType.BUY_X_GET_Y_FREE, packs, free)
    }
    groszNthRx.find(all)?.let { m ->
      return Deal(PromoMechanicType.BUY_X_GET_Y_FREE, nth.getValue(m.groupValues[1]), 1)
    }
    return null
  }

  /** "DRUGI 40% TANIEJ", "30% TANIEJ! DRUGI TAŃSZY PRODUKT", Lidl's "drugi, tańszy produkt" beside "-50%". */
  private fun secondDiscount(page: List<Line>, all: String): Deal? {
    secondForRx.find(all)?.let { m ->
      return Deal(PromoMechanicType.MULTI_BUY_PRICE, 2, secondPrice = m.groupValues[1].replace(',', '.').toDouble())
    }
    page.firstOrNull { secondForLineRx.containsMatchIn(it.compact) }?.let { label ->
      // "DRUGI ZA" in one line and a "5 zł" several times its size in the next one, its "zł" often lost.
      page.filter { it.src.height > label.src.height && distance(it.src, label.src) <= label.src.height * 2 }
        .firstNotNullOfOrNull { secondForPriceRx.find(it.compact) }?.destructured?.let { (whole, rest, alone) ->
          val price = (whole + alone).toDouble() + (rest.toIntOrNull() ?: 0) / 100.0
          return Deal(PromoMechanicType.MULTI_BUY_PRICE, 2, secondPrice = price)
        }
    }
    val named = secondPercentRx.find(all) ?: percentSecondRx.find(all)
    val percent = named?.groupValues?.get(1)?.toInt() ?: run {
      val word = page.firstOrNull { secondWordRx.containsMatchIn(it.compact) }
        ?: page.firstOrNull { cheaperOneRx.matches(it.compact) } ?: return null
      page.filter { percentLineRx.matches(it.compact) && it.src.height >= word.src.height }
        .mapNotNull { l -> percentLineRx.find(l.compact)!!.groupValues[1].toInt().takeIf { it % 5 == 0 }?.let { l to it } }
        .minByOrNull { (l, _) -> distance(word.src, l.src) }?.second
    } ?: return null
    return Deal(PromoMechanicType.SECOND_PERCENT_OFF, 2, secondPercent = percent)
  }

  /** "KAŻDA Z 3 SZTUK", "PRZY ZAKUPIE 3", "cena za szt. przy zakupie 3 szt."; not "cena przy zakupie 1 szt.". */
  private fun setPrice(page: List<Line>, all: String, price: Double, prices: List<Price>): Deal? {
    if (isNeighbours(page, price, prices)) return null
    val byLine = page.joinToString("|") { it.compact }
    val votes = HashMap<Int, Int>()
    fun vote(packs: Int?) { if (packs != null && packs in 2..12) votes.merge(packs, 1, Int::plus) }
    eachOfRx.findAll(all).forEach { vote(it.groupValues[1].toInt()) }
    whenBuyingRx.findAll(byLine).forEach { m -> vote(numberWord[m.groupValues[1]] ?: m.groupValues[1].toInt()) }
    whenPacksRx.findAll(all).forEach { vote(it.groupValues[1].toInt()) }
    if (page.any { onePieceRx.containsMatchIn(it.compact) }) inPackRx.findAll(byLine).forEach { vote(it.groupValues[1].toInt()) }
    if (votes.isEmpty()) {
      // Something printed beside them can come between "PRZY ZAKUPIE" and "3 SZTUK".
      page.filter { whenBuyingLineRx.containsMatchIn(it.compact) }.forEach { label ->
        page.filter { packsLineRx.containsMatchIn(it.compact) && distance(it.src, label.src) <= label.src.height * 2 }
          .minByOrNull { distance(it.src, label.src) }?.let { vote(packsLineRx.find(it.compact)!!.groupValues[1].toInt()) }
      }
    }
    val best = votes.entries.maxByOrNull { it.value } ?: return null
    // Two readings that disagree on "przy zakupie 3" and "przy zakupie 8" decide nothing.
    if (votes.values.count { it == best.value } > 1) return null
    return Deal(PromoMechanicType.MULTI_BUY_PRICE, best.key)
  }

  /**
   * A photo may take in the next product's box: "PRZY ZAKUPIE 2 SZTUK" stands over that one's 13,45 zł
   * while [price], 21,99 zł, is printed further off. Only when both prices were read for certain.
   */
  private fun isNeighbours(page: List<Line>, price: Double, prices: List<Price>): Boolean {
    if (page.none { dealLabelRx.containsMatchIn(it.compact) } && prices.any { near(it.value, price, 0.0) }) {
      // Only its small print got in: "2 szt. – 3,59 zł" beside our 5,95 zł.
      val sets = perPackRx.findAll(page.joinToString(" ") { it.folded })
        .filter { it.groupValues[1] != "1" }.map { m -> m.groupValues[2].filter { it.isDigit() } }.filter { it.length >= 3 }.toList()
      if (sets.isNotEmpty() && sets.none { near(it.toInt() / 100.0, price) }) return true
    }
    // The small print ("cena za szt. przy zakupie") goes on under the price and says nothing of whose it is.
    val labels = page.filter { whenBuyingLineRx.containsMatchIn(it.compact) && "cena" !in it.compact }
    return labels.isNotEmpty() && labels.all { label ->
      val big = prices.filter { it.line.src.height > label.src.height * 1.5 }
      val ours = big.filter { near(it.value, price, 0.0) }.minByOrNull { distance(it.line.src, label.src) } ?: return false
      // The neighbour's price may have come out as a mere "49": any number that big will do.
      val next = page.filter { l ->
        l.src.height > label.src.height * 1.5 && l.src.height > ours.line.src.height * 0.6 && digitsRx.containsMatchIn(l.compact) && '%' !in l.compact && !packsLineRx.containsMatchIn(l.compact)
      }.minByOrNull { distance(it.src, label.src) } ?: return false
      pricesOf(next).none { near(it.value, price, 0.0) } && distance(next.src, label.src) * 2 < distance(ours.line.src, label.src)
    }
  }

  private fun distance(a: OcrLine, b: OcrLine): Int {
    val dx = max(0, max(a.left - b.right, b.left - a.right))
    val dy = max(0, max(a.top - b.bottom, b.top - a.bottom))
    return dx + dy
  }

  // ── Prices ──────────────────────────────────────────────────────────────────────────────────

  /** The pack prices of a line: "5,99", or "599" on its own; not "29,95/kg" or "1 kg = 29,95". */
  private fun pricesOf(line: Line): List<Price> {
    val t = line.folded
    if (dateLineRx.containsMatchIn(t) && !t.contains("zl")) return emptyList()
    val found = priceRx.findAll(t).filterNot { m ->
      val after = t.substring(m.range.last + 1)
      unitAfterRx.containsMatchIn(after) || perUnitRx.containsMatchIn(after) || t.substring(0, m.range.first).let { unitBeforeRx.containsMatchIn(it) || afterEqualsRx.containsMatchIn(it) }
    }.map { Price("${it.groupValues[1]}.${it.groupValues[2]}".toDouble(), line, exact = true) }.toList()
    if (found.isNotEmpty() || priceRx.containsMatchIn(t) || sizeRx.containsMatchIn(t)) return found
    return listOfNotNull(barePriceRx.find(line.compact)?.let { Price("${it.groupValues[1]}.${it.groupValues[2]}".toDouble(), line, exact = false) })
  }

  private fun near(a: Double, b: Double, share: Double = 0.012): Boolean = abs(a - b) <= max(0.011, b * share)

  private val digitsRx = Regex("[0-9]+")

  /** Whether [price] stands on the photo, "12,99" in one piece or as "12" and a raised "99". */
  private fun isPrinted(price: Double, page: List<Line>, prices: List<Price>): Boolean {
    if (prices.any { near(it.value, price, 0.0) }) return true
    val grosze = (price * 100).roundToInt()
    val whole = (grosze / 100).toString()
    val rest = (grosze % 100).toString().padStart(2, '0')
    val numbers = page.map { l -> l to digitsRx.findAll(l.compact).map { it.value }.toList() }
    if (numbers.any { (_, n) -> n.joinToString("") == whole + rest }) return true
    val left = numbers.filter { (l, n) -> n.singleOrNull() == whole && l.compact.length <= whole.length + 2 }
    val right = numbers.filter { (l, n) -> n.singleOrNull() == rest && l.compact.length <= 4 }
    if (left.any { (a, _) -> right.any { (b, _) -> a !== b && distance(a.src, b.src) <= a.src.height } }) return true
    // The first digit of a slanted price is often lost ("G99", "g95"): its grosze in big type will do.
    val tallest = page.maxOfOrNull { it.src.height } ?: return false
    return page.any { l -> l.src.height * 2 >= tallest && l.compact.length <= whole.length + 4 && l.compact.trimEnd(',', '.', '/').endsWith(rest) && l.compact.length > 2 }
  }

  /** The discounts printed for one pack or for each pack of the set, not for the second one. */
  private fun printedPercents(page: List<Line>, all: String, deal: Deal?): List<Int> {
    if (deal?.type == PromoMechanicType.SECOND_PERCENT_OFF) return emptyList()
    val signed = (page.map { it.folded } + all).flatMap { t ->
      printedPercentRx.findAll(t).map { m -> (m.groupValues[1] + m.groupValues[2]).toInt() }.toList()
    }.distinct().filter { it in 5..85 }
    if (signed.isNotEmpty()) return signed
    if ("taniej" !in all) {
      return page.mapNotNull { l -> smudgedPercentRx.find(l.folded)?.let { it.groupValues[1].toInt() } }.distinct().filter { it in 5..85 }
    }
    return page.mapNotNull { l -> barePercentRx.find(l.compact)?.let { it.groupValues[1].toInt() } }.distinct()
  }

  /** What one pack costs outside the deal, or 0 when nothing on the box vouches for a number. */
  private fun regularPrice(deal: Deal?, price: Double, percents: List<Int>, page: List<Line>, prices: List<Price>): Double {
    val type = deal?.type ?: PromoMechanicType.SINGLE_DISCOUNT
    if (price <= 0.0) {
      return labelledPrice(page, prices.filter { it.exact && it.value > max(0.5, deal?.secondPrice ?: 0.0) && it.value < 500.0 }) ?: 0.0
    }
    withoutCardRx.find(page.joinToString(" ") { it.folded })
      ?.let { "${it.groupValues[1]}.${it.groupValues[2]}".toDouble() }
      ?.takeIf { it > price * 1.02 && it < price * MAX_LABELLED_RATIO }?.let { return it }

    // "cena za 3 szt. - 3,87 zł" is no regular price.
    val higher = prices.filter { p ->
      p.value > price * 1.02 && p.value < price * 6.0 && (2..12).none { k -> abs(p.value - k * price) < 0.006 && k == (deal?.packs ?: 0) }
    }
    if (type == PromoMechanicType.MULTI_BUY_PRICE && page.any { firstStepRx.containsMatchIn(it.compact) }) {
      firstStepPrice(page, price)?.let { return it }
    }
    // The set's price follows from one pack's: 5,99 + 40% of it is 2 × 4,19.
    val implied = when (type) {
      // Blix's 11,99 is the mean of 13,98 and "drugi za 10 zł".
      PromoMechanicType.MULTI_BUY_PRICE -> if (deal!!.secondPrice > 0.0) price * 2.0 - deal.secondPrice else 0.0
      PromoMechanicType.BUY_X_GET_Y_FREE -> price * deal!!.packs / (deal.packs - deal.free)
      PromoMechanicType.SECOND_PERCENT_OFF -> price * 2.0 / (2.0 - deal!!.secondPercent / 100.0)
      else -> 0.0
    }
    if (implied > 0.0) {
      // Auchan's "2+1 za 1 zł" is not quite a third off, and says so: "cena za 1 szt. – 6,45 zł".
      if (type == PromoMechanicType.BUY_X_GET_Y_FREE) {
        page.firstNotNullOfOrNull { l -> onePackRx.find(l.folded) }?.let { "${it.groupValues[1]}.${it.groupValues[2]}".toDouble() }
          ?.takeIf { it > price * 1.02 && it > implied * 0.85 && it < implied * 1.03 }?.let { return it }
      }
      higher.filter { near(it.value, implied, 0.025) }.minByOrNull { abs(it.value - implied) }?.let { return it.value }
      return roundGrosze(implied)
    }
    // Leaflets round the percentage down: 1,99 against 2,99 is "33%".
    for (p in percents) {
      higher.filter { abs((1.0 - price / it.value) * 100.0 - p - 0.4) < 1.1 }
        .minByOrNull { abs((1.0 - price / it.value) * 100.0 - p - 0.4) }?.let { return it.value }
    }
    starredPrice(page, higher, price, percents)?.let { return it }
    if (type == PromoMechanicType.MULTI_BUY_PRICE) {
      singlePackPrice(page, price, deal!!.packs)?.let { return it }
    }
    labelledPrice(page, higher.filter { it.exact && it.value <= price * MAX_LABELLED_RATIO })?.let { return it }
    percents.singleOrNull()?.let { return beforeDiscount(price, it, prices) }
    return 0.0
  }

  /**
   * The price that, less [percent], gives [price]. The percentage is rounded down in print, which
   * leaves a few grosze of choice: a printed price with one digit misread settles it ("96,90" for
   * 36,90), and otherwise shop prices end in 99, 49 or at least 9.
   */
  private fun beforeDiscount(price: Double, percent: Int, prices: List<Price>): Double {
    val from = Math.ceil(price / (1.0 - percent / 100.0) * 100.0 - 1e-6).toInt()
    val to = Math.floor(price / (1.0 - (percent + 1) / 100.0) * 100.0 + 1e-6).toInt()
    val printed = prices.map { (it.value * 100).roundToInt().toString() }
    val misread = (from..to).filter { v -> printed.any { isOneDigitOff(it, v.toString()) } }
    val range = misread.ifEmpty { (from..to).toList() }
    val shop = listOf(100 to 99, 50 to 49, 10 to 9)
      .firstNotNullOfOrNull { (step, end) -> range.firstOrNull { it % step == end } }
    return (shop ?: misread.firstOrNull() ?: ((from + to) / 2)) / 100.0
  }

  private fun isOneDigitOff(a: String, b: String): Boolean = a.length == b.length && a.indices.count { a[it] != b[it] } == 1

  private fun roundGrosze(v: Double): Double = Math.round(v * 100.0) / 100.0

  /**
   * Dino prints both prices in full: "Cena przy zakupie 1 szt. – 1,84 zł (18,97 zł/kg)" and "…3 szt. –
   * 1,59 zł (16,39 zł/kg)". One photo may show two products, so the set's line must agree with [price].
   * A price that came out garbled follows from the unit prices: the packs' prices relate as those do.
   */
  private fun singlePackPrice(page: List<Line>, price: Double, packs: Int): Double? {
    val printed = perPackRx.findAll(page.joinToString(" ") { it.folded }).toList()
    val grosze = (price * 100).roundToInt().toString()
    fun digits(m: MatchResult) = m.groupValues[2].filter { it.isDigit() }
    fun unit(m: MatchResult) = m.groupValues[3].replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
    val sizes = page.flatMap { l -> sizeRx.findAll(l.folded).mapNotNull { m -> sizeOf(m.groupValues[1], m.groupValues[2])?.first } }.distinct()
    /** What a pack of a size printed on the box costs at [m]'s unit price. */
    fun bySize(m: MatchResult): List<Double> = unit(m)?.let { u -> sizes.map { roundGrosze(u * it / 1000.0) } }.orEmpty()
    val sets = printed.filter { it.groupValues[1].toInt() == packs }
    val sure = sets.firstOrNull { digits(it).length >= 2 && grosze.endsWith(digits(it)) }
      ?: sets.firstOrNull { m -> bySize(m).any { near(it, price) } }
      ?: sets.singleOrNull()?.takeIf { digits(it).isEmpty() }
    // The set's own price is smudged ("695" for 3,95): then the other numbers must agree among themselves.
    val set = sure ?: sets.singleOrNull { digits(it).isNotEmpty() } ?: return null
    val one = printed.lastOrNull { it.groupValues[1] == "1" && it.range.first < set.range.first } ?: return null
    val direct = digits(one).takeIf { it.length >= 3 }?.let { it.toInt() / 100.0 }
    val byUnit = unit(one)?.let { u -> unit(set)?.let { roundGrosze(price * u / it) } }
    fun plausible(v: Double?) = v?.takeIf { it > price * 1.02 && it < price * 5 }
    val a = plausible(direct)
    val b = plausible(byUnit)
    if (sure == null) return a?.takeIf { b != null && near(it, b, 0.004) }
    // 7,32 zł/kg for 750 g is 5,49 zł, whatever the smudged "6,49" beside it looks like.
    val sized = bySize(one).mapNotNull { plausible(it) }
    return when {
      a != null && sized.any { near(it, a, 0.004) } -> a
      b != null && sized.any { near(it, b, 0.004) } -> b
      a == null || b == null -> if (sizes.size == 1 && sized.isNotEmpty()) sized.first() else a ?: b
      near(a, b, 0.03) || (a * 100).roundToInt() % 10 == 9 -> a
      else -> b
    }
  }

  /** Kaufland's "3,29*" with the footnote "* cena regularna/ cena przed obniżką", wherever that is printed. */
  private fun starredPrice(page: List<Line>, higher: List<Price>, price: Double, percents: List<Int>): Double? {
    if (page.none { it.compact.startsWith("cena") && it.folded.startsWith("*") && outsideDealRx.containsMatchIn(it.compact) }) return null
    val starred = higher.filter { it.exact && starredRx.containsMatchIn(it.line.folded) }.map { it.value }.distinct().singleOrNull() ?: return null
    val off = (1.0 - price / starred) * 100.0
    // A misread digit shows: "48,39*" beside "-23%".
    return starred.takeIf { if (percents.isEmpty()) it <= price * MAX_LABELLED_RATIO else percents.any { p -> abs(off - p) <= 4.0 } }
  }

  /** What one pack costs in an offer by steps: the steps' prices relate as their unit prices do. */
  private fun firstStepPrice(page: List<Line>, price: Double): Double? {
    val units = page.filterNot { "reg" in it.compact }.flatMap { l ->
      priceRx.findAll(l.folded).filter { unitBeforeRx.containsMatchIn(l.folded.substring(0, it.range.first)) }
        .map { "${it.groupValues[1]}.${it.groupValues[2]}".toDouble() }
    }.filter { it > 0.0 }
    if (units.distinct().size < 2) return null
    val one = price * units.max() / units.min()
    // Shop prices end in a 9; the unit prices are rounded, so 3,289 is 3,29.
    val shop = (Math.round((one * 100 - 9) / 10) * 10 + 9) / 100.0
    return (if (near(shop, one, 0.004)) shop else roundGrosze(one)).takeIf { it > price * 1.02 && it < price * 3 }
  }

  /**
   * The price labelled as the one outside the deal. The lowest price of the last 30 days is printed
   * next to it as often as not and is never higher, so of the two the higher one is meant.
   */
  private fun labelledPrice(page: List<Line>, candidates: List<Price>): Double? {
    if (candidates.isEmpty()) return null
    val labels = page.filter { outsideDealRx.containsMatchIn(it.compact) }
    if (labels.isEmpty()) return null
    // "Najniższa cena z 30 dni" goes on in the next line: "przed obniżką: 1,49".
    val onlyLowest = labels.all { l ->
      lowestPriceRx.containsMatchIn(l.compact) || l.compact.startsWith("przedobni") && page.any { above ->
        lowestPriceRx.containsMatchIn(above.compact) && above.src.top < l.src.top &&
          l.src.top - above.src.bottom < l.src.height && abs(l.src.left - above.src.left) < l.src.height * 4
      }
    }
    if (onlyLowest) return null
    val reach = labels.maxOf { it.src.height } * 9
    val close = candidates.filter { p -> labels.any { l -> distance(l.src, p.line.src) <= reach } }
    return close.maxByOrNull { it.value }?.value
  }

  // ── The pack and the small print ────────────────────────────────────────────────────────────

  /** "Limit dzienny 9 szt.", or "4 szt. gratis" of a 4+2 deal: twelve packs in all. */
  private fun limitPacks(page: List<Line>, all: String, deal: Deal?): Int {
    val m = limitRx.find(all)
      ?: return page.firstNotNullOfOrNull { upToRx.find(it.compact) }?.let { (it.groupValues[1] + it.groupValues[2]).toInt() } ?: 0
    val packs = m.groupValues[1].toInt()
    if (m.groupValues[2].isEmpty()) return packs
    return when (deal?.type) {
      PromoMechanicType.BUY_X_GET_Y_FREE -> packs / deal.free * deal.packs
      PromoMechanicType.SECOND_PERCENT_OFF -> packs * 2
      PromoMechanicType.MULTI_BUY_PRICE -> if (deal.secondPrice > 0.0) packs * 2 else packs
      else -> packs
    }
  }

  /**
   * The pack [price] is for, when the box's own unit price proves it: "300 g" and "1 kg = 19,97"
   * under 5,99 zł. Without that proof a size on the photo may be another product's, unless it is the
   * only one there ([statedSizes]).
   */
  private fun provenPack(page: List<Line>, price: Double): Pair<Double, String>? {
    val texts = page.map { smudgedLitresRx.replace(sizeText(it), "$1 l") }
    val single = texts.flatMap { t -> sizeRx.findAll(t).mapNotNull { m -> sizeOf(m.groupValues[1], m.groupValues[2]) } }
    val several = texts.flatMap { t ->
      timesSizeRx.findAll(t).mapNotNull { m -> sizeOf(m.groupValues[2], m.groupValues[3])?.let { it.first * m.groupValues[1].toInt() to it.second } }
    }
    val sizes = (single + several + texts.flatMap { summedSizes(it) }).distinct()
    for (l in page) {
      smudgedLitreRx.findAll(l.folded).forEach { m ->
        val amount = price / "${m.groupValues[1]}.${m.groupValues[2]}".toDouble().coerceAtLeast(0.01) * 1000.0
        sizes.firstOrNull { (qty, code) -> code == "ml" && abs(qty - amount) <= amount * 0.012 }?.let { return it }
      }
      for (m in priceRx.findAll(l.folded)) {
        val value = "${m.groupValues[1]}.${m.groupValues[2]}".toDouble()
        val after = l.folded.substring(m.range.last + 1)
        val unit = (unitAfterRx.find(after)?.groupValues?.get(1)
          ?: unitBeforeRx.find(smudgedOneRx.replace(l.folded.substring(0, m.range.first), "1 $1"))?.groupValues?.get(1)
          ?: "l".takeIf { maybeLitreRx.containsMatchIn(after) && !near(value, price) }
          ?: continue).replace(" ", "")
        if (value <= 0.0) continue
        val liquid = unit.last() in "l1t|\\"
        val per = if (unit.startsWith("100")) 100.0 else 1000.0
        // "63,90 zł/kg" and nothing else: the price is per kilo.
        if (near(value, price, 0.0)) return per to if (liquid) "ml" else "g"
        val amount = price / value * per
        sizes.firstOrNull { (qty, code) -> (code == "ml") == liquid && abs(qty - amount) <= amount * 0.012 }?.let { return it }
      }
    }
    return null
  }

  /**
   * The packs the box names: "500 g" under the name, "1 kg" beside the price of what is weighed. On
   * 279 boxes of December 2026 whose unit price proves the pack, 238 named one size only, and it was that
   * pack on 237; the other one was a jar of gherkins, named with its brine and priced without.
   */
  private fun statedSizes(page: List<Line>): List<Pair<Double, String>> = page.flatMap { line ->
    val t = line.folded
    val basis = priceBasisRx.find(t)
    val rolls = rollsRx.find(t)
    when {
      notPackRx.containsMatchIn(t) -> emptyList()
      kiloLineRx.matches(t) || basis?.groupValues?.get(1) == "kg" -> listOf(1000.0 to "g")
      hundredLineRx.matches(t) || basis != null -> listOf(100.0 to "g")
      otherPriceRx.containsMatchIn(t) -> emptyList()
      rolls != null -> listOf((rolls.groupValues[1].toDoubleOrNull() ?: 1.0) to ROLLS)
      // "5 kg" at the edge of the photo may be the end of "1,25 kg".
      line.src.left <= EDGE_PX && t.firstOrNull()?.isDigit() == true -> emptyList()
      else -> sizesIn(sizeText(line))
    }
  }.distinct()

  private const val EDGE_PX = 2

  /** The line with the slips in its sizes undone. */
  private fun sizeText(line: Line): String =
    smudgedLitreSizeRx.replace(
      smudgedMlRx.replace(
        smudgedGramRx.replace(
          smudgedOneRx.replace(gluedSlashRx.replace(twoSizesRx.replace(gluedCommaRx.replace(line.folded, ", "), "$1 $3 / $2 $3"), " / "), "1 $1"),
          "$1 g"
        ),
        " ml"
      ),
      "$1 l"
    )

  private fun sizesIn(text: String): List<Pair<Double, String>> {
    summedSizes(text).let { if (it.isNotEmpty()) return it }
    val several = timesSizeRx.findAll(text).mapNotNull { m ->
      sizeOf(m.groupValues[2], m.groupValues[3])?.let { it.first * m.groupValues[1].toInt() to it.second }
    }.toList()
    val rest = timesSizeRx.replace(text, " ")
    return several + sizeRx.findAll(rest).filterNot { m ->
      afterUnitPriceRx.containsMatchIn(rest.substring(m.range.last + 1)) || beforeUnitPriceRx.containsMatchIn(rest.substring(0, m.range.first)) ||
        // "12,02kg" is 12,02 zł/kg with its "zł/" lost; a pack is 1,25 kg or 0,75 l.
        m.groupValues[1].replace(',', '.').substringAfter('.', "").let { it.length == 2 && it.toInt() % 5 != 0 }
    }.mapNotNull { m -> sizeOf(m.groupValues[1], m.groupValues[2])?.takeIf { it.first >= 20.0 } }
  }

  private fun summedSizes(text: String): List<Pair<Double, String>> = plusSizeRx.findAll(text)
    .filter { it.groupValues[2] == it.groupValues[4] }
    .map { it.groupValues[1].toDouble() + it.groupValues[3].toDouble() to it.groupValues[2] }.toList()

  /** "9 szt." when "1,07 zł/szt." bears it out: a bare "3 szt." may be how many the deal takes. */
  private fun provenPieces(page: List<Line>, all: String, prices: List<Price>, price: Double, regular: Double, deal: Deal?): Pair<Double, String>? {
    val counts = page.mapNotNull { l -> piecesRx.find(l.folded)?.groupValues?.get(1)?.toInt() }.filter { it > 1 }
    if (counts.isEmpty()) return null
    // "Cena za sztukę 0,75 zł" over a box of 20 eggs.
    if ("zasztuk" in all) {
      counts.firstOrNull { n -> n >= 6 && prices.any { it.exact && abs(it.value * n - price) <= 0.0051 * n + 0.011 } }?.let { return it.toDouble() to "pcs" }
    }
    val inDeal = if (deal != null && deal.free > 0) price * (deal.packs - deal.free) / deal.packs else price
    val totals = listOf(price, inDeal, regular).filter { it > 0.0 }
    for (m in page.flatMap { pieceUnitRx.findAll(it.folded) }) {
      val unit = "${m.groupValues[1]}${m.groupValues[3]}.${m.groupValues[2]}${m.groupValues[4]}".toDouble()
      counts.firstOrNull { n -> totals.any { abs(unit * n - it) <= 0.0051 * n + 0.011 } }?.let { return it.toDouble() to "pcs" }
    }
    return null
  }

  private fun sizeOf(number: String, unit: String): Pair<Double, String>? {
    val v = number.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
    return when (unit) {
      "kg" -> v * 1000 to "g"
      "l" -> v * 1000 to "ml"
      else -> v to unit
    }.takeIf { it.first in 5.0..20_000.0 }
  }

  private val scanAppRx = Regex("zeskan[a-z]{0,4}ap[a-z]?[kl]")
  /** The slanted logo of "TYLKO Z KARTĄ XTRA" loses its first letter; "extra virgin" and "pkt. XTRA" are no card price. */
  private val xtraRx = Regex("^[a-z]?tra(?: mies[a-z]* .*)?$|kart[a-z]? [a-z]?tra$")
  private val cardWordRx = Regex("^.{0,2}(?:kart[ae]|ap[i]?ka|moja|zkartalub|lubapka|zkarta)$")

  /** Whether the price is only for holders of the store's card or app. */
  private fun needsCard(page: List<Line>, all: String, storeId: String): Boolean = when (storeId) {
    "biedronka" -> "kartemb" in all || "zkarta" in all || "zaplikacj" in all ||
      page.any { cardWordRx.matches(it.compact) }
    "lidl" -> "aktywujkupon" in all || "zeskan" in all || scanAppRx.containsMatchIn(all) || "aplikacjilidlplus" in all || "zlidlplus" in all
    // "0,01 zł z kartą i 600 punktami" is another way to pay, not a condition of the price.
    "kaufland" -> page.none { it.compact == "0,01" } && (page.any { xtraRx.containsMatchIn(it.folded) } || "kauflandcard" in all || "kartaxtra" in all || "bezkarty" in all || "zkarta" in all || "aktywujkupon" in all)
    "auchan" -> "bezkarty" in all || "skarbonk" in all || "zkarta" in all
    else -> false
  }
}

package pl.spizarnia.app.domain

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.*

object KitchenEngine {

  fun roundQty(value: Double): Double =
    kotlin.math.round(value * 100.0) / 100.0

  /** Kilos and litres are kept to the gram: to two places, a spoon of oil from a bottle in litres would be lost. */
  internal fun roundQty(value: Double, unit: UnitCode): Double = when (unit) {
    UnitCode.KILOGRAM, UnitCode.LITER -> kotlin.math.round(value * 1000.0) / 1000.0
    else -> roundQty(value)
  }

  fun formatQty(qty: Double, unit: UnitCode, lang: AppLanguage): String {
    val rounded = roundQty(qty)
    // The last few grams of a row kept in kilos are not "0 kg".
    if (qty > 0.0 && rounded < 0.01) {
      if (unit == UnitCode.KILOGRAM) return formatQty(qty * 1000.0, UnitCode.GRAM, lang)
      if (unit == UnitCode.LITER) return formatQty(qty * 1000.0, UnitCode.MILLILITER, lang)
    }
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
    return "$numStr ${CookingScaler.unitLabel(unit, rounded, lang)}"
  }

  fun formatPln(amount: Double): String =
    String.format(Locale.GERMANY, "%.2f zł", roundQty(amount))

  private val bracketsRx = Regex("\\([^)]*\\)")
  private val spacesRx = Regex("\\s+")

  fun cleanToken(raw: String): String {
    val text = raw.lowercase().replace('’', '\'').replace('`', '\'')
    // Nearly every name is already clean, and this runs for thousands of them at a time.
    var tidy = true
    for (i in text.indices) {
      val c = text[i]
      if (c == '(' || (c.isWhitespace() && (c != ' ' || (i > 0 && text[i - 1] == ' ')))) {
        tidy = false
        break
      }
    }
    return (if (tidy) text else text.replace(bracketsRx, " ").replace(spacesRx, " ")).trim()
  }

  /** [id]'s catalog entry. The built-in catalog has an index; any other list is read through. */
  internal fun List<CanonicalIngredient>.withId(id: String?): CanonicalIngredient? =
    if (this === SeedCatalog.ingredients) SeedCatalog.ingredient(id) else firstOrNull { it.id == id }

  fun areUnitsCompatible(a: UnitCode, b: UnitCode): Boolean =
    a == b || a.group == b.group

  fun toBaseUnit(qty: Double, unit: UnitCode): Double =
    qty * unit.factorToBase

  fun fromBaseUnit(baseQty: Double, targetUnit: UnitCode): Double =
    roundQty(baseQty / targetUnit.factorToBase, targetUnit)

  /**
   * Grams of one whole piece for the few ingredients a recipe measures in slices or cloves while
   * the pantry may hold them by weight: one loaf of bread is ~500 g, one head of garlic ~50 g.
   */
  private val gramsPerPiece: Map<String, Double> = mapOf(
    "bread" to 500.0,
    "rye_bread" to 500.0,
    "garlic" to 50.0
  )

  /** Grams of one millilitre, for what one kitchen weighs and another measures in spoons. */
  private val gramsPerMl: Map<String, Double> = mapOf(
    "honey" to 1.4, "maple_syrup" to 1.3, "oil" to 0.92,
    "milk" to 1.0, "cream_12" to 1.0, "cream_18" to 1.0, "cream_30" to 1.0, "sour_cream" to 1.0,
    "yogurt" to 1.0, "kefir" to 1.0
  )

  /**
   * Typical weight of one piece of the produce a list counts in pieces while every leaflet prices it
   * per kilo: four onions are about half of a 3,49 zł/kg offer, not a whole kilo. It also tells
   * whether a net of onions in the pantry is enough for a dish that counts them. Always an estimate:
   * it never turns one pantry row into another, and what it takes from one is shown to the cook first.
   */
  private val produceGramsPerPiece: Map<String, Double> = mapOf(
    "onion" to 120.0, "carrot" to 100.0, "tomatoes" to 140.0, "cucumber" to 200.0, "bell_pepper" to 200.0,
    "beetroot" to 150.0, "zucchini" to 300.0, "banana" to 180.0, "apples" to 180.0, "pear" to 170.0,
    "lemon" to 120.0, "orange" to 200.0, "peach" to 150.0
  )

  /**
   * Nobody keeps tap water, salt and pepper on a shopping list, and nobody abandons a cutlet
   * because the pantry screen has no "Sól" row. Recipes still list them so the steps read right,
   * but a missing one must never make a dish look un-cookable.
   */
  private val assumedHouseholdStaples = setOf("water", "salt", "black_pepper")

  /**
   * Cooking fats that stand in for each other for frying and sautéing. A recipe written with
   * "olej" is perfectly cookable in butter, which is what the user actually has — refusing it was
   * the difference between "14 missing ingredients" and a usable dinner list.
   */
  private val fryingFatSubstitutes: Map<String, List<String>> = mapOf(
    "oil" to listOf("butter", "clarified_butter"),
    "butter" to listOf("clarified_butter", "oil"),
    "clarified_butter" to listOf("butter", "oil")
  )

  /** Above this the fat is the dish (deep-frying, pastry), not a film on the pan, and no swap applies. */
  private const val MAX_SUBSTITUTABLE_OIL_BASE = 60.0
  private const val MAX_SUBSTITUTABLE_BUTTER_BASE = 50.0

  /** A swap is only real if there is enough of the stand-in to fry in. */
  private const val MIN_SUBSTITUTE_FAT_BASE = 20.0

  /**
   * The cooking fat in [pantry] that can replace [ingredientId] at [neededBase], or null. It has to
   * make up for the [missingBase] the pantry lacks.
   */
  private fun substituteFat(
    ingredientId: String?,
    neededBase: Double,
    missingBase: Double,
    recipe: Recipe,
    pantry: List<PantryItem>
  ): PantryItem? {
    val id = ingredientId ?: return null
    val candidates = fryingFatSubstitutes[id] ?: return null
    val limit = when (id) {
      "oil" -> MAX_SUBSTITUTABLE_OIL_BASE
      else -> MAX_SUBSTITUTABLE_BUTTER_BASE
    }
    if (neededBase > limit) return null
    // Butter in a dessert is a flavour, not a frying medium: no olej instead of masło in a cake.
    if (id != "oil" && recipe.category == RecipeCategory.SNACK) return null
    for (alt in candidates) {
      val item = pantry.firstOrNull { it.ingredientId == alt } ?: continue
      if (toBaseUnit(item.quantity, item.unit) >= max(MIN_SUBSTITUTE_FAT_BASE, missingBase)) return item
    }
    return null
  }

  /**
   * [qty] expressed in [toUnit], bridging mass and count for the ingredients in [gramsPerPiece] so
   * 500 g of bread in the pantry can answer a recipe asking for 4 kromki, and mass and volume for
   * those in [gramsPerMl]. Null when the two units
   * cannot be related for this ingredient.
   */
  fun convertIngredientQty(
    ingredientId: String?,
    qty: Double,
    fromUnit: UnitCode,
    toUnit: UnitCode
  ): Double? {
    if (areUnitsCompatible(fromUnit, toUnit)) return fromBaseUnit(toBaseUnit(qty, fromUnit), toUnit)
    val base = toBaseUnit(qty, fromUnit)
    gramsPerMl[ingredientId ?: return null]?.let { density ->
      if (fromUnit.group == UnitGroup.MASS && toUnit.group == UnitGroup.VOLUME) return fromBaseUnit(base / density, toUnit)
      if (fromUnit.group == UnitGroup.VOLUME && toUnit.group == UnitGroup.MASS) return fromBaseUnit(base * density, toUnit)
    }
    val grams = gramsPerPiece[ingredientId] ?: return null
    return when {
      fromUnit.group == UnitGroup.MASS && toUnit.group == UnitGroup.COUNT ->
        fromBaseUnit(base / grams, toUnit)
      fromUnit.group == UnitGroup.COUNT && toUnit.group == UnitGroup.MASS ->
        fromBaseUnit(base * grams, toUnit)
      else -> null
    }
  }

  /** [convertIngredientQty], and by the typical weight of a piece for the produce both counted and weighed. */
  fun estimateIngredientQty(ingredientId: String?, qty: Double, fromUnit: UnitCode, toUnit: UnitCode): Double? {
    convertIngredientQty(ingredientId, qty, fromUnit, toUnit)?.let { return it }
    val grams = produceGramsPerPiece[ingredientId ?: return null] ?: return null
    val base = toBaseUnit(qty, fromUnit)
    return when {
      fromUnit.group == UnitGroup.MASS && toUnit.group == UnitGroup.COUNT -> fromBaseUnit(base / grams, toUnit)
      fromUnit.group == UnitGroup.COUNT && toUnit.group == UnitGroup.MASS -> fromBaseUnit(base * grams, toUnit)
      else -> null
    }
  }

  /**
   * Shopping quantity for a recipe amount: kromki and ząbki are culinary sub-counts, and nobody
   * buys "4 kromki" in a shop — the list must say one loaf, one head of garlic.
   */
  fun toShoppingUnits(qty: Double, unit: UnitCode): Pair<Double, UnitCode> =
    if (unit == UnitCode.SLICE || unit == UnitCode.CLOVE) {
      max(1.0, ceil(toBaseUnit(qty, unit))) to UnitCode.PCS
    } else {
      qty to unit
    }

  private fun inShoppingUnits(item: ShoppingItem): ShoppingItem {
    val (qty, unit) = toShoppingUnits(item.neededQty, item.unit)
    return if (unit == item.unit) item else item.copy(neededQty = qty, unitCode = unit.id)
  }

  /**
   * The catalog entry [rawName] *is*, or null when the name is something else.
   *
   * Only two things count as the same product: the exact name (ignoring case, diacritics and
   * punctuation) or the same words in another inflection. Qualifying words always change the
   * product, so "Булочки для бургерів" is not "Булочки", "Часниковий соус" is not "Часник" and
   * "Мигдальне молоко" is not "Молоко" — those return null and the caller keeps the typed text.
   * A note in brackets is such a word too, unless it only tells the size or how to prepare it:
   * "Makaron (jajeczny)" has egg in it, "Cebula (drobno posiekana)" is an onion.
   *
   * Names go before aliases: "Rukola" is a product of its own, although lettuce answers to it as well.
   */
  fun resolveCanonical(rawName: String, catalog: List<CanonicalIngredient>): CanonicalIngredient? {
    val whole = ProductSearchEngine.normalizeName(rawName)
    if (whole.isEmpty()) return null
    fun byName(wanted: String, form: (String) -> String): CanonicalIngredient? = catalog.firstOrNull { ing ->
      ProductSearchEngine.normalizeName(form(ing.namePl)) == wanted || ProductSearchEngine.normalizeName(form(ing.nameUk)) == wanted
    }
    byName(whole) { it }?.let { return it }

    val note = bracketsRx.findAll(rawName).joinToString(" ") { it.value }
    val isPlain = ProductSearchEngine.significantWords(note).all { word -> neutralNoteStems.any { word.startsWith(it) } }
    val token = if (isPlain) cleanToken(rawName) else rawName
    val normalized = ProductSearchEngine.normalizeName(token)
    if (normalized.isEmpty()) return null
    byName(normalized, ::cleanToken)?.let { return it }
    catalog.firstOrNull { ing -> ing.aliases.any { ProductSearchEngine.normalizeName(it) == normalized } }?.let { return it }

    val words = ProductSearchEngine.significantWords(token)
    if (words.isEmpty()) return null
    return catalog.firstOrNull { ing ->
      ProductSearchEngine.sameWordSet(words, cleanToken(ing.namePl)) || ProductSearchEngine.sameWordSet(words, cleanToken(ing.nameUk))
    } ?: catalog.firstOrNull { ing -> ing.aliases.any { ProductSearchEngine.sameWordSet(words, it) } }
  }

  /** Words of a note in brackets that leave the product what it is: size, state, cutting, "to taste". */
  private val neutralNoteStems = listOf(
    "swiez", "duz", "mala", "male", "maly", "sredn", "zimn", "ciepl", "letn", "miekk", "dojrzal", "obran", "umyt", "oplukan", "odsacz",
    "ugotowan", "gotowan", "pokroj", "krojon", "posiek", "siekan", "drobn", "grub", "start", "tart", "roztop", "stopion", "ubit",
    "rozdrobn", "wycisn", "przecisn", "przesian", "pokojow", "temperatur", "opcjonaln", "smak", "smazen", "posmarowan",
    "posypan", "dekorac", "podani", "form", "ciasta", "sosu", "farszu", "rozmiar", "sztuk", "opakowan", "lyz", "szklan",
    "zabk", "zabek", "peczek", "garsc", "szczypt", "okol", "lub", "wiecej", "mniej", "plastr", "kostk", "kawal", "luzem", "waga",
    "свіж", "велик", "мала", "мале", "малі", "малий", "малих", "середн", "холодн", "тепл", "як", "стигл", "очищен", "помит", "варен", "відварен",
    "наріз", "порізан", "посічен", "січен", "дрібн", "тонк", "терт", "натерт", "розтоплен", "збит", "подрібнен", "просіян",
    "кімнатн", "температур", "необов", "бажан", "смак", "смажен", "змащ", "посип", "подач", "прикрас", "форм", "тіста", "соусу", "начинки",
    "розмір", "штук", "упаков", "ложк", "склянк", "зубч", "пучок", "жмен", "щіпк", "близько", "більш", "менш",
    "скибк", "кубик", "шматк"
  )

  /** Every ingredient of every recipe is held against the pantry, so a name is cleaned once. */
  private val cleanNames = ConcurrentHashMap<String, String>()

  private fun cleanName(raw: String): String = cleanNames.getOrPut(raw) { cleanToken(raw) }

  fun findPantryMatch(
    pantry: List<PantryItem>,
    ingredientId: String?,
    namePl: String,
    nameUk: String
  ): PantryItem? {
    if (!ingredientId.isNullOrBlank()) {
      pantry.firstOrNull { it.ingredientId == ingredientId }?.let { return it }
    }
    val targetPl = cleanName(namePl)
    val targetUk = cleanName(nameUk)
    return pantry.firstOrNull { item ->
      val pPl = cleanName(item.namePl)
      val pUk = cleanName(item.nameUk)
      (targetPl.isNotEmpty() && (pPl == targetPl || pUk == targetPl)) ||
        (targetUk.isNotEmpty() && (pPl == targetUk || pUk == targetUk))
    }
  }

  fun isLowStock(item: PantryItem, catalog: List<CanonicalIngredient>): Boolean {
    val canonical = catalog.withId(item.ingredientId)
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

  fun countRecipesUsingIngredient(ingredientId: String, recipes: List<Recipe>): Int =
    countRecipesUsingAny(setOf(ingredientId), recipes)

  /**
   * Dishes that use at least one of [ingredientIds]: a leaflet box often holds several products.
   * The ways to cook one dish count once, as the lists show them.
   */
  fun countRecipesUsingAny(ingredientIds: Set<String>, recipes: List<Recipe>): Int {
    val ids = ingredientIds.filterTo(HashSet()) { it.isNotBlank() }
    if (ids.isEmpty()) return 0
    return recipes.filter { r -> r.ingredients.any { it.ingredientId in ids } }
      .distinctBy { RecipeVariants.dishIdOf(it.id) }
      .size
  }

  /** The offers [ingredientId]'s price can be worked out from. */
  private fun usablePromos(
    ingredientId: String?,
    offers: StoreOffers,
    catalog: List<CanonicalIngredient>
  ): List<StorePromo> {
    if (ingredientId.isNullOrBlank()) return emptyList()
    val usable = offers.usableFor(ingredientId)
    if (usable.isEmpty()) return usable
    // A price-less deal is only usable if we can fall back to a reference price for the product.
    val hasReference = referencePackPrice(ingredientId, catalog) > 0.0
    return usable.filter { it.hasPrice || hasReference }
  }

  /** [countRecipesUsingIngredient] for every ingredient at once: one read of the recipes, not one per offer. */
  fun recipeCountsByIngredient(recipes: List<Recipe>): Map<String, Int> {
    val dishes = HashMap<String, HashSet<String>>()
    for (r in recipes) {
      val dishId = RecipeVariants.dishIdOf(r.id)
      for (line in r.ingredients) {
        val id = line.ingredientId
        if (!id.isNullOrBlank()) dishes.getOrPut(id) { HashSet() }.add(dishId)
      }
    }
    return dishes.mapValues { it.value.size }
  }

  /**
   * The offer that makes [neededQty] of the product cheapest. Butter at 1,99 zł "przy zakupie 3" costs
   * 5,99 zł when one is needed, so a plain 4,49 zł elsewhere on the same shelf beats it then, and loses
   * to it when three are.
   */
  private fun cheapestPromo(
    candidates: List<StorePromo>,
    neededUnit: UnitCode,
    catalog: List<CanonicalIngredient>,
    packs: (StorePromo) -> Int,
    cost: (StorePromo) -> Double
  ): StorePromo? {
    if (candidates.size < 2) return candidates.firstOrNull()
    fun perUnit(p: StorePromo) = promoUnitCost(p, referencePriceForPromoPack(p, catalog), packs(p)) ?: Double.MAX_VALUE
    // Worked out once per offer: this runs for every ingredient of every recipe.
    val costs = candidates.map { it to cost(it) }.filter { it.second > 0.0 }
    val priced = costs.map { it.first }
    if (priced.all { areUnitsCompatible(neededUnit, it.packUnit) }) {
      val lowest = costs.minOfOrNull { it.second } ?: return null
      val cheapest = costs.filter { it.second == lowest }
      return if (cheapest.size == 1) cheapest.first().first else cheapest.minByOrNull { perUnit(it.first) }?.first
    }
    // "2 szt." of something sold by weight: how many packs that is nobody knows, one is assumed.
    if (priced.isNotEmpty() && priced.all { it.packUnit.group == priced.first().packUnit.group }) {
      return priced.minByOrNull { perUnit(it) }
    }
    return candidates.maxWithOrNull(
      compareBy<StorePromo> { if (packs(it) >= it.minBuyQty) it.effectiveDiscountPercent else 0 }
        .thenBy { if (it.hasPrice) 1 else 0 }
    )
  }

  /** [bestPromoForIngredient] for a known need: a deal for three packs is judged by what one costs if one is needed. */
  fun bestPromoForNeed(
    ingredientId: String?,
    neededQty: Double,
    neededUnit: UnitCode,
    storePromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>
  ): StorePromo? = bestPromoForNeed(ingredientId, neededQty, neededUnit, StoreOffers(storePromos), catalog)

  fun bestPromoForNeed(
    ingredientId: String?,
    neededQty: Double,
    neededUnit: UnitCode,
    offers: StoreOffers,
    catalog: List<CanonicalIngredient>
  ): StorePromo? {
    val packs = { p: StorePromo -> packsNeededForMissing(neededQty, neededUnit, p) }
    return cheapestPromo(usablePromos(ingredientId, offers, catalog), neededUnit, catalog, packs) { p ->
      calculatePromoCost(packs(p), p, referencePriceForPromoPack(p, catalog)).totalPln
    }
  }

  /** Whether [packs] packs are enough for [promo] to be charged as advertised. */
  fun dealApplies(packs: Int, promo: StorePromo): Boolean = promo.isCountable && packs >= promo.minBuyQty

  /**
   * The best offer when the amount is not known: each deal is judged with its whole set in the basket.
   *
   * [catalog] lets price-less leaflet deals ("2+2 gratis" with no price printed) still be ranked:
   * their effective discount is known from the mechanic even when the złoty amount is not.
   */
  fun bestPromoForIngredient(
    ingredientId: String?,
    storePromos: List<StorePromo>,
    catalog: List<CanonicalIngredient> = emptyList()
  ): StorePromo? = bestPromoForIngredient(ingredientId, StoreOffers(storePromos), catalog)

  fun bestPromoForIngredient(
    ingredientId: String?,
    offers: StoreOffers,
    catalog: List<CanonicalIngredient> = emptyList()
  ): StorePromo? {
    val candidates = usablePromos(ingredientId, offers, catalog)
    if (candidates.isEmpty()) return null

    // Leaflets mix "1,99 zł / 100 g" with "9,99 zł / 1 kg": the smaller złoty amount is the five
    // times more expensive offer, so priced deals are compared per 100 g / 100 ml / piece.
    val priced = candidates.mapNotNull { p ->
      promoUnitCost(p, referencePriceForPromoPack(p, catalog))?.let { p to it }
    }
    if (priced.size == candidates.size && priced.size >= 2) {
      val group = priced.first().first.packUnit.group
      if (priced.all { it.first.packUnit.group == group }) {
        return priced.minByOrNull { it.second }?.first
      }
    }
    return candidates.maxWithOrNull(
      compareBy<StorePromo> { it.effectiveDiscountPercent }.thenBy { if (it.hasPrice) 1 else 0 }
    )
  }

  /** What one 100 g / 100 ml / piece really costs under this promo, or null without a usable price. */
  private fun promoUnitCost(
    promo: StorePromo,
    fallbackRegularPrice: Double,
    packs: Int = promo.minBuyQty.coerceAtLeast(1)
  ): Double? {
    if (promo.packQty <= 0.0) return null
    val perPack = calculatePromoCost(packs, promo, fallbackRegularPrice).totalPln / packs
    if (perPack <= 0.0) return null
    val packBase = toBaseUnit(promo.packQty, promo.packUnit)
    if (packBase <= 0.0) return null
    val scale = if (promo.packUnit.group == UnitGroup.COUNT) 1.0 else 100.0
    return perPack / packBase * scale
  }

  /** What [packs] packs really cost at the till under [promo], plus the "add one more" hint. */
  data class PromoCostCalc(
    val totalPln: Double,
    val savingsPln: Double,
    val nudge: MultiBuyNudge?
  )

  /**
   * The pack's price before the deal, when the leaflet printed one: above the promo price of a priced
   * deal, or carried by a price-less "1+1 gratis" row. Null when nothing says — many offers name
   * no price without the deal, and a saving measured against the catalog's reference (a guess for a typical pack
   * of that kind of product) is not a saving anybody was offered.
   */
  private fun leafletRegularPrice(promo: StorePromo): Double? = when {
    promo.hasPrice && promo.regularPrice > promo.promoPrice -> promo.regularPrice
    !promo.hasPrice && promo.regularPrice > 0.0 -> promo.regularPrice
    else -> null
  }

  /** What one pack is likely to cost outside the deal: the leaflet's own price, else the catalog's. */
  private fun estimatedRegularPrice(promo: StorePromo, fallbackRegularPrice: Double): Double =
    leafletRegularPrice(promo) ?: fallbackRegularPrice.coerceAtLeast(promo.promoPrice)

  /**
   * The catalog reference price scaled to [promo]'s own pack: a 100 g counter portion is a quarter of
   * the 400 g pack the reference is for. Without a common unit the catalog pack price is all there is.
   */
  fun referencePriceForPromoPack(promo: StorePromo, catalog: List<CanonicalIngredient>): Double {
    val canonical = catalog.withId(promo.ingredientId) ?: return 0.0
    val canonicalBase = toBaseUnit(canonical.typicalPackQty, canonical.defaultUnit)
    val promoBase = toBaseUnit(promo.packQty, promo.packUnit)
    if (!areUnitsCompatible(canonical.defaultUnit, promo.packUnit) || canonicalBase <= 0.0 || promoBase <= 0.0) {
      return canonical.referencePackPricePln
    }
    return kotlin.math.round(canonical.referencePackPricePln * promoBase / canonicalBase * 100.0) / 100.0
  }

  private fun nudge(
    required: Int,
    current: Int,
    unitPromoPrice: Double,
    potentialSavings: Double,
    pl: String,
    uk: String,
    en: String = pl,
    ru: String = uk
  ) = MultiBuyNudge(
    requiredPacks = required,
    currentPacks = current,
    extraPacksNeeded = (required - current).coerceAtLeast(0),
    unitPromoPricePln = roundQty(unitPromoPrice),
    potentialSavingsPln = roundQty(potentialSavings),
    badgeLabelPl = pl,
    badgeLabelUk = uk,
    badgeLabelEn = en,
    badgeLabelRu = ru
  )

  /**
   * Honest multi-buy arithmetic: a "2+2 gratis" basket holding only 2 packs pays full price for
   * both, and "każda z 2 sztuk 3,49 zł" with a single pack costs the regular 4,99 zł.
   *
   * [fallbackRegularPrice] is the catalog reference price for one pack of the promo's size, used to
   * bill packs the leaflet gives no price for (common for "1+1 gratis" rows). It is never the basis
   * of a saving on a plain or "od 2 szt." deal: those save only what the leaflet says they save.
   */
  fun calculatePromoCost(
    packs: Int,
    promo: StorePromo,
    fallbackRegularPrice: Double
  ): PromoCostCalc {
    val n = packs.coerceAtLeast(0)
    if (n == 0) return PromoCostCalc(0.0, 0.0, null)
    if (promo.limitPacks in 1 until n) {
      // "Limit dzienny 9 szt.": the tenth is rung up at the usual price.
      val within = calculatePromoCost(promo.limitPacks, promo.copy(limitPacks = 0), fallbackRegularPrice)
      val beyond = (n - promo.limitPacks) * estimatedRegularPrice(promo, fallbackRegularPrice)
      return PromoCostCalc(roundQty(within.totalPln + beyond), within.savingsPln, null)
    }

    return when (promo.mechanicType) {
      PromoMechanicType.SINGLE_DISCOUNT -> {
        // "Taniej -30%" over a whole line of products names no price: it is taken off the usual one.
        val unit = if (promo.hasPrice) promo.promoPrice
        else roundQty(estimatedRegularPrice(promo, fallbackRegularPrice) * (1.0 - promo.discountPercent.coerceIn(0, 90) / 100.0))
        val known = leafletRegularPrice(promo)?.takeIf { promo.hasPrice }
        PromoCostCalc(
          totalPln = roundQty(n * unit),
          savingsPln = known?.let { roundQty((n * (it - unit)).coerceAtLeast(0.0)) } ?: 0.0,
          nudge = null
        )
      }

      PromoMechanicType.MULTI_BUY_PRICE -> {
        val required = promo.minBuyQty.coerceAtLeast(2)
        val reg = estimatedRegularPrice(promo, fallbackRegularPrice)
        val known = leafletRegularPrice(promo)
        // "KAŻDA Z 3 SZTUK 1,99": three at a time. The fourth pack starts a new set and costs the usual price.
        val each = if (promo.hasPrice) promo.promoPrice else reg
        val inSets = n / required * required
        val rem = n - inSets
        val hint = if (rem > 0 && promo.hasPrice) {
          val missing = required - rem
          val potential = known?.let { (required * (it - each)).coerceAtLeast(0.0) } ?: 0.0
          nudge(
            inSets + required, n, each, potential,
            pl = "Dodaj $missing szt. → ${formatPln(each)}/szt.",
            uk = "Додайте $missing шт → ${formatPln(each)}/шт",
            en = "Add $missing pcs → ${formatPln(each)}/pc",
            ru = "Добавьте $missing шт → ${formatPln(each)}/шт"
          )
        } else null
        PromoCostCalc(
          totalPln = roundQty(inSets * each + rem * reg),
          savingsPln = known?.let { roundQty((inSets * (it - each)).coerceAtLeast(0.0)) } ?: 0.0,
          nudge = hint
        )
      }

      PromoMechanicType.BUY_X_GET_Y_FREE -> {
        val setSize = promo.minBuyQty.coerceAtLeast(2)
        val free = promo.freeQty.coerceIn(1, setSize - 1)
        val buyX = setSize - free
        val reg = when {
          promo.regularPrice > 0.0 -> promo.regularPrice
          promo.promoPrice > 0.0 -> promo.promoPrice * setSize / buyX
          else -> fallbackRegularPrice
        }
        val groups = n / setSize
        val rem = n % setSize
        val total = groups * buyX * reg + rem * reg
        val savings = groups * free * reg
        // A part-finished set: the packs that would still come free are the whole point of the hint.
        val hint = if (rem > 0) {
          val missing = setSize - rem
          val freeGain = minOf(missing, free) * reg
          nudge(
            required = (groups + 1) * setSize,
            current = n,
            unitPromoPrice = reg * buyX / setSize,
            potentialSavings = freeGain,
            pl = "Dodaj $missing szt. → ${formatPln(freeGain)} gratis",
            uk = "Додайте $missing шт → ${formatPln(freeGain)} безкоштовно",
            en = "Add $missing pcs → ${formatPln(freeGain)} free",
            ru = "Добавьте $missing шт → ${formatPln(freeGain)} бесплатно"
          )
        } else null
        PromoCostCalc(roundQty(total), roundQty(savings), hint)
      }

      PromoMechanicType.SECOND_PERCENT_OFF -> {
        val percent = promo.secondDiscountPercent.coerceIn(1, 100)
        val reg = when {
          promo.regularPrice > 0.0 -> promo.regularPrice
          promo.promoPrice > 0.0 -> promo.promoPrice / (1.0 - percent / 200.0)
          else -> fallbackRegularPrice
        }
        val pairs = n / 2
        val rem = n % 2
        val secondPrice = reg * (1.0 - percent / 100.0)
        val total = pairs * (reg + secondPrice) + rem * reg
        val savings = pairs * (reg - secondPrice)
        val hint = if (rem > 0) {
          nudge(
            required = n + 1,
            current = n,
            unitPromoPrice = secondPrice,
            potentialSavings = reg - secondPrice,
            pl = "Drugi produkt -$percent%",
            uk = "Другий товар -$percent%",
            en = "2nd item -$percent%",
            ru = "Второй товар -$percent%"
          )
        } else null
        PromoCostCalc(roundQty(total), roundQty(savings), hint)
      }
    }
  }

  /** Catalog price of one pack, used whenever a leaflet row has no regular price of its own. */
  fun referencePackPrice(ingredientId: String?, catalog: List<CanonicalIngredient>): Double =
    catalog.withId(ingredientId)?.referencePackPricePln ?: 0.0

  fun packsNeededForMissing(
    missingQty: Double,
    missingUnit: UnitCode,
    promo: StorePromo
  ): Int {
    if (missingQty <= 0.0) return 1
    return packsFor(promo.ingredientId, missingQty, missingUnit, promo.packQty, promo.packUnit)
  }

  /**
   * How many packs of [packQty] [packUnit] hold [qty] [unit]. Without a common unit the catalog's own
   * pack is one pack of any shop ("6 tortillas" is one bag of 370 g), and "5 pieces" of something the
   * catalog only weighs, like butter, are five packs.
   */
  private fun packsFor(ingredientId: String?, qty: Double, unit: UnitCode, packQty: Double, packUnit: UnitCode): Int {
    fun packs(amount: Double, amountUnit: UnitCode, size: Double, sizeUnit: UnitCode): Int {
      val sizeBase = toBaseUnit(size, sizeUnit)
      return if (sizeBase <= 0.0) 1 else max(1, ceil(toBaseUnit(amount, amountUnit) / sizeBase).toInt())
    }
    estimateIngredientQty(ingredientId, qty, unit, packUnit)?.let {
      return if (areUnitsCompatible(unit, packUnit)) packs(qty, unit, packQty, packUnit) else packs(it, packUnit, packQty, packUnit)
    }
    val canonical = SeedCatalog.ingredient(ingredientId)
    return when {
      unit == UnitCode.PACK -> max(1, ceil(qty).toInt())
      canonical != null && areUnitsCompatible(unit, canonical.defaultUnit) ->
        packs(qty, unit, canonical.typicalPackQty, canonical.defaultUnit)
      unit == UnitCode.PCS && canonical != null -> max(1, ceil(qty).toInt())
      else -> 1
    }
  }

  fun estimateShoppingItemPrice(
    item: ShoppingItem,
    storePromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>
  ): Pair<Double, StorePromo?> = estimateShoppingItemPrice(item, StoreOffers(storePromos), catalog)

  fun estimateShoppingItemPrice(
    item: ShoppingItem,
    offers: StoreOffers,
    catalog: List<CanonicalIngredient>
  ): Pair<Double, StorePromo?> {
    val e = estimateShoppingItem(item, offers, catalog)
    return e.pricePln to e.promo
  }

  private data class ItemEstimate(val pricePln: Double, val savingsPln: Double, val promo: StorePromo?)

  private fun estimateShoppingItem(
    item: ShoppingItem,
    offers: StoreOffers,
    catalog: List<CanonicalIngredient>
  ): ItemEstimate {
    val attached = offers.withId(item.attachedPromoId)
    // The product picked from the leaflet is gone from its shop: the usual price, not another one's deal.
    if (attached == null && isMissingPick(item, catalog) && offers.all.any { it.storeId == item.assignedStoreId }) {
      return ItemEstimate(shelfPrice(item, catalog), 0.0, null)
    }
    if (attached != null && (!attached.hasTerms || !attached.isCountable)) {
      // The leaflet row carries no price (photo-only deal), or one that takes a card the household has
      // not got or a condition nobody could read. Keep it attached so the badge and photo stay on the
      // card, and bill what the pack costs without the deal.
      val regular = leafletRegularPrice(attached)?.takeIf { attached.hasPrice }
      val packs = packsNeededForMissing(item.neededQty, item.unit, attached)
      val usual = regular?.let { roundQty(it * packs) } ?: shelfPrice(item, catalog)
      return ItemEstimate(maxOf(usual, if (attached.isCountable) 0.0 else attached.promoPrice * packs), 0.0, attached)
    }
    val promo = attached
      ?.takeIf { item.isStoreLocked || isWorthTaking(item, it, catalog) }
      ?: dealFor(item, offers, catalog)?.promo
      ?: return ItemEstimate(shelfPrice(item, catalog), 0.0, null)
    val calc = promoCostFor(item, promo, catalog)
    return ItemEstimate(calc.totalPln, calc.savingsPln, promo)
  }

  /** What [item] costs under [promo]: by weight for loose meat and produce, by whole packs otherwise. */
  private fun promoCostFor(item: ShoppingItem, promo: StorePromo, catalog: List<CanonicalIngredient>): PromoCostCalc {
    weighedPromoCost(item, promo, catalog)?.let { cost ->
      val share = cost / promo.promoPrice
      val saving = leafletRegularPrice(promo)?.let { roundQty((share * (it - promo.promoPrice)).coerceAtLeast(0.0)) }
      return PromoCostCalc(cost, saving ?: 0.0, null)
    }
    val packs = packsNeededForMissing(item.neededQty, item.unit, promo)
    return calculatePromoCost(packs, promo, referencePriceForPromoPack(promo, catalog))
  }

  /**
   * Whether [promo] costs no more than the product usually does. Organic eggs or a premium butter are
   * no deal for a list that just says "eggs": the shopper takes the ordinary ones off the shelf.
   */
  private fun isWorthTaking(item: ShoppingItem, promo: StorePromo, catalog: List<CanonicalIngredient>): Boolean {
    val shelf = shelfPrice(item, catalog)
    return shelf <= 0.0 || promoCostFor(item, promo, catalog).totalPln <= shelf
  }

  /**
   * Loose meat and produce are cut to order, so the price is linear in the weight: 1,5 kg of a
   * 9,99 zł/kg schab is 14,99 zł, not two whole kilos. Only plain per-weight discounts on the
   * weighed aisles qualify — a "2+2 gratis" pack deal is still bought by the pack.
   */
  private fun weighedPromoCost(
    item: ShoppingItem,
    promo: StorePromo,
    catalog: List<CanonicalIngredient>
  ): Double? {
    val needBase = weighedGrams(item, promo, catalog) ?: return null
    // Rounded half-up at the till: 1,5 kg × 9,99 zł/kg is 14,985 zł, which the shop charges as 14,99 zł.
    // The epsilon absorbs the binary representation of 9,99, which lands just under 14,985.
    val exact = needBase / promo.packQty * promo.promoPrice
    return kotlin.math.round(exact * 100.0 + 1e-6) / 100.0
  }

  /** How many grams of a loose product [item] takes off the scales, or null when it is sold by the pack. */
  private fun weighedGrams(item: ShoppingItem, promo: StorePromo, catalog: List<CanonicalIngredient>): Double? {
    if (promo.mechanicType != PromoMechanicType.SINGLE_DISCOUNT || !promo.hasPrice) return null
    if (promo.packUnit != UnitCode.GRAM) return null
    if (promo.packQty != 1000.0 && promo.packQty != 100.0) return null
    val aisle = catalog.withId(item.ingredientId)?.aisle ?: return null
    if (aisle != AisleCategory.VEG_FRUIT && aisle != AisleCategory.MEAT_FISH) return null
    val needBase = when {
      areUnitsCompatible(item.unit, UnitCode.GRAM) -> toBaseUnit(item.neededQty, item.unit)
      item.unit.group == UnitGroup.COUNT ->
        toBaseUnit(item.neededQty, item.unit) * (produceGramsPerPiece[item.ingredientId ?: return null] ?: return null)
      else -> return null
    }
    return needBase.takeIf { it > 0.0 }
  }

  /** How much of [promo] to buy for [item], in the promo's unit: the very amount its price is worked out for. */
  fun buyQtyUnder(item: ShoppingItem, promo: StorePromo, catalog: List<CanonicalIngredient>): Double =
    roundQty(
      weighedGrams(item, promo, catalog)
        ?: (promo.packQty * packsNeededForMissing(item.neededQty, item.unit, promo))
    )

  /** Catalog price of the packs this item needs, with no promo involved. */
  private fun shelfPrice(item: ShoppingItem, catalog: List<CanonicalIngredient>): Double {
    val canonical = catalog.withId(item.ingredientId) ?: return 0.0
    val packs = packsFor(item.ingredientId, item.neededQty, item.unit, canonical.typicalPackQty, canonical.defaultUnit)
    return roundQty(canonical.referencePackPricePln * packs)
  }

  fun estimateShoppingBasket(
    shopping: List<ShoppingItem>,
    storePromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>
  ): ShoppingBasketEstimate = estimateShoppingBasket(shopping, StoreOffers(storePromos), catalog)

  /** The sum of the list's rows. One pinned to another shop is priced by that shop's leaflet, as its row is. */
  fun estimateShoppingBasket(
    shopping: List<ShoppingItem>,
    offers: StoreOffers,
    catalog: List<CanonicalIngredient>,
    week: WeekOffers? = null
  ): ShoppingBasketEstimate {
    var total = 0.0
    var savings = 0.0
    for (item in shopping.filter { !it.isChecked }) {
      val estimate = estimateShoppingItem(item, item.assignedStoreId?.let { week?.find(it) } ?: offers, catalog)
      total += estimate.pricePln
      savings += estimate.savingsPln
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
    targetServings: Int = recipe.baseServings,
    catalog: List<CanonicalIngredient> = emptyList()
  ): RecipeEvaluation = evaluateRecipe(recipe, PantryIndex(pantry), StoreOffers(storePromos), targetServings, catalog)

  /** The same for many recipes in a row: the pantry and the offers are indexed once for all of them. */
  fun evaluateRecipe(
    recipe: Recipe,
    pantry: PantryIndex,
    offers: StoreOffers,
    targetServings: Int = recipe.baseServings,
    catalog: List<CanonicalIngredient> = emptyList()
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
    // Products, not lines: eggs for the dough and for the glaze are one thing to buy.
    val missing = HashSet<String>()
    var promoMatchCount = 0
    var promoMissingCost = 0.0
    var promoSavings = 0.0
    val details = ArrayList<IngredientEval>(totalCount)
    val stock = PantryStock(pantry)

    for (ing in recipe.ingredients) {
      val neededQty = CookingScaler.neededQty(ing, scale)
      val needUnit = ing.unit
      // Water comes from the tap: the bottles in the pantry are for drinking.
      val drawn = if (ing.ingredientId == "water") PantryStock.nothingOf(neededQty, needUnit) else stock.draw(ing, neededQty)
      val rows = drawn.takes
      val toBuy = drawn.missingQty.takeIf { it > 0.0 } ?: neededQty
      val promo = bestPromoForNeed(ing.ingredientId, toBuy, needUnit, offers, catalog)

      fun line(
        status: IngredientStatus,
        missingQty: Double = 0.0,
        takes: List<PantryTake> = rows,
        haveQty: Double = drawn.haveQty,
        haveUnit: UnitCode = drawn.haveUnit
      ) = IngredientEval(
        recipeIngredient = ing,
        neededQty = neededQty,
        pantryItem = takes.firstOrNull()?.item,
        haveQty = haveQty,
        haveUnit = haveUnit,
        missingQty = missingQty,
        willRemainQty = takes.firstOrNull()?.let { roundQty(it.available - it.take, it.item.unit) } ?: 0.0,
        status = status,
        bestPromo = promo,
        takes = takes
      )

      if (drawn.missingQty <= 0.0) {
        coverageSum += 1.0
        matchedCount++
        details.add(line(if (drawn.isUnitUnknown) IngredientStatus.ENOUGH_APPROX else IngredientStatus.ENOUGH))
        continue
      }

      // Water, salt and pepper are assumed present in every kitchen: a nearly empty salt box is no
      // worse than none. The little there is stays in the pantry unless the cook says it was used.
      if (ing.ingredientId in assumedHouseholdStaples) {
        coverageSum += 1.0
        matchedCount++
        details.add(
          if (rows.isEmpty()) line(IngredientStatus.ENOUGH_APPROX, haveQty = neededQty, haveUnit = needUnit)
          else line(IngredientStatus.ENOUGH, takes = stock.putBack(rows))
        )
        continue
      }

      // Frying fat the recipe asks for, satisfied by whichever one is actually in the pantry.
      val fat = if (ing.blocksReadiness) {
        substituteFat(
          ing.ingredientId, toBaseUnit(neededQty, needUnit), toBaseUnit(drawn.missingQty, needUnit), recipe, pantry.items
        )
      } else null
      if (fat != null) {
        coverageSum += 1.0
        matchedCount++
        val instead = PantryTake(fat, available = fat.quantity, take = 0.0)
        details.add(
          if (rows.isEmpty()) {
            line(IngredientStatus.ENOUGH_APPROX, takes = listOf(instead), haveQty = fat.quantity, haveUnit = fat.unit)
          } else {
            line(IngredientStatus.ENOUGH, takes = rows + instead)
          }
        )
        continue
      }

      // An optional line or a basic seasoning to taste is shown as missing, never counted or priced.
      if (ing.blocksReadiness) {
        missing += ing.ingredientId?.takeIf { it.isNotBlank() } ?: cleanName(ing.namePl)
        if (promo != null) {
          val packs = packsNeededForMissing(drawn.missingQty, needUnit, promo)
          if (dealApplies(packs, promo) && promo.isPromotion) promoMatchCount++
          val calc = calculatePromoCost(packs, promo, referencePriceForPromoPack(promo, catalog))
          promoMissingCost += calc.totalPln
          promoSavings += calc.savingsPln
        }
      }
      coverageSum += drawn.coverage
      details.add(line(if (rows.isEmpty()) IngredientStatus.MISSING else IngredientStatus.PARTIAL, missingQty = drawn.missingQty))
    }

    val missingCount = missing.size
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

  internal fun readinessRank(ev: RecipeEvaluation): Int = when (ev.readiness) {
    ReadinessLevel.READY -> 0
    ReadinessLevel.ALMOST -> 1
    ReadinessLevel.MISSING -> 2
  }

  private val pantryBestComparator: Comparator<RecipeEvaluation> =
    compareBy<RecipeEvaluation> { readinessRank(it) }
      .thenBy { it.missingCount }
      .thenByDescending { if (it.readiness != ReadinessLevel.READY) it.promoMatchCount else 0 }
      .thenByDescending { it.matchPercent }
      .thenByDescending { it.estimatedPromoSavings }
      .thenBy { it.recipe.timeMinutes }

  /**
   * [slot] (a RecipeVocab meal time, see [MealSlot]) and [month] (1–12) only matter for
   * PANTRY_BEST: after readiness, a dish that fits the slot goes first; in season and popular dishes
   * break the remaining ties. With neither given the order is exactly the old one.
   */
  fun sortRecipeEvaluations(
    evaluations: List<RecipeEvaluation>,
    sortOrder: RecipeSortOrder = RecipeSortOrder.PANTRY_BEST,
    slot: String? = null,
    month: Int? = null
  ): List<RecipeEvaluation> {
    return when (sortOrder) {
      RecipeSortOrder.PANTRY_BEST -> if (slot == null && month == null) {
        evaluations.sortedWith(pantryBestComparator)
      } else {
        evaluations.sortedWith(
          compareBy<RecipeEvaluation> { readinessRank(it) }
            .thenBy { if (slot != null && fitsMealTime(it.recipe, slot)) 0 else 1 }
            .thenBy { it.missingCount }
            .thenByDescending { if (it.readiness != ReadinessLevel.READY) it.promoMatchCount else 0 }
            .thenByDescending { it.matchPercent }
            .thenByDescending { it.estimatedPromoSavings }
            .thenBy { if (month != null && month in it.recipe.seasonMonths) 0 else 1 }
            .thenByDescending { it.recipe.popularity }
            .thenBy { it.recipe.timeMinutes }
        )
      }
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

    val now = System.currentTimeMillis()
    if (idx >= 0) {
      val existing = mutable[idx]
      val combinedBase = toBaseUnit(existing.quantity, existing.unit) + toBaseUnit(incoming.quantity, incoming.unit)
      // Buying more of what is already there starts the lying-time clock over.
      mutable[idx] = existing.copy(
        quantity = fromBaseUnit(combinedBase, existing.unit),
        updatedAt = now
      ).restocked(now)
      return mutable
    }

    // A product the app has never seen starts its clock now; a restored one keeps its own.
    mutable.add(
      incoming.copy(
        quantity = roundQty(incoming.quantity, incoming.unit),
        stockedAt = if (incoming.stockedAt > 0L) incoming.stockedAt else now
      )
    )
    return mutable
  }

  /**
   * [item] with a new quantity (manual edit, `+`/`−`, catalog counter). More than before counts as
   * buying more, so the lying-time clock restarts; less (or the same) leaves it alone.
   */
  fun withQuantity(
    item: PantryItem,
    newQty: Double,
    newUnit: UnitCode,
    now: Long = System.currentTimeMillis()
  ): PantryItem {
    val grew = areUnitsCompatible(item.unit, newUnit) &&
      toBaseUnit(newQty, newUnit) > toBaseUnit(item.quantity, item.unit) + 1e-6
    val changed = item.copy(quantity = roundQty(newQty, newUnit), unitCode = newUnit.id, updatedAt = now)
    return if (grew) changed.restocked(now) else changed
  }

  fun attachPromoAndPackSize(
    item: ShoppingItem,
    storePromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>
  ): ShoppingItem = attachPromoAndPackSize(item, StoreOffers(storePromos), catalog)

  private fun attachPromoAndPackSize(
    item: ShoppingItem,
    offers: StoreOffers,
    catalog: List<CanonicalIngredient>
  ): ShoppingItem {
    // Pinned to another shop: this one's offers are no use to it, and its own must not get lost.
    val pinnedTo = item.assignedStoreId?.takeIf { item.isStoreLocked }
    if (pinnedTo != null && offers.all.isNotEmpty() && offers.all.none { it.storeId == pinnedTo }) {
      return item.copy(buyPackQty = item.neededQty, buyPackUnitCode = item.unitCode)
    }
    val offer = offers.withId(item.attachedPromoId)
    // Missing from this download (a chain not read, say): the pick is kept for when it comes back.
    if (offer == null && isMissingPick(item, catalog)) {
      return item.copy(buyPackQty = item.neededQty, buyPackUnitCode = item.unitCode)
    }
    // The offer turned out to be another product than the row was taken for (formula, not milk). A
    // row picked from the leaflet is that very product and follows it; a plain "milk" row lets it go.
    val isMistaken = offer != null && !item.ingredientId.isNullOrBlank() && offer.ingredientId != item.ingredientId
    if (isMistaken && item.namePl == offer?.productTitlePl) {
      return attachPromoAndPackSize(item.copy(ingredientId = offer.ingredientId.ifBlank { null }), offers, catalog)
    }
    // A promo the user picked explicitly stays attached; it may be a product that isn't a recipe ingredient.
    val attached = offer
      ?.takeUnless { isMistaken || Lookalikes.isLookalike(item.ingredientId, it.productTitlePl) }
      ?.takeIf { item.isStoreLocked || (it.isCountable && isWorthTaking(item, it, catalog)) }
    // One the app chose gives way to a cheaper one: the offers may have changed since.
    val better = if (attached != null && item.isStoreLocked) null else dealFor(item, offers, catalog)
      ?.takeIf { attached == null || it.calc.totalPln < promoCostFor(item, attached, catalog).totalPln - 0.005 }
    val promo = better?.promo ?: attached
    if (promo != null) {
      return item.copy(
        attachedPromoId = promo.id,
        buyPackQty = buyQtyUnder(item, promo, catalog),
        buyPackUnitCode = promo.packUnitCode
      )
    }
    val canonical = catalog.withId(item.ingredientId)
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

  /**
   * Whether [item] is a product picked from a leaflet, to be asked when its offer is not there: it is
   * held to its shop and goes by the leaflet's title, not by the ingredient's own name.
   */
  private fun isMissingPick(item: ShoppingItem, catalog: List<CanonicalIngredient>): Boolean =
    item.isStoreLocked && item.attachedPromoId != null && catalog.withId(item.ingredientId)?.namePl != item.namePl

  fun mergeIntoShopping(
    shopping: List<ShoppingItem>,
    incomingRaw: ShoppingItem,
    storePromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>
  ): List<ShoppingItem> {
    val incoming = inShoppingUnits(incomingRaw)
    val mutable = shopping.toMutableList()
    // A ticked row is in the basket already: what is needed now is another one to buy.
    val idx = mutable.indexOfFirst { existing ->
      val sameId = !incoming.ingredientId.isNullOrBlank() && existing.ingredientId == incoming.ingredientId
      val sameName = cleanToken(existing.namePl) == cleanToken(incoming.namePl)
      // A ticked row is already in the cart: what is added now is one more purchase.
      !existing.isChecked && (sameId || sameName) && areUnitsCompatible(existing.unit, incoming.unit)
    }

    if (idx >= 0) {
      val existing = mutable[idx]
      val combinedBase = toBaseUnit(existing.neededQty, existing.unit) + toBaseUnit(incoming.neededQty, incoming.unit)
      val updated = existing.copy(
        neededQty = fromBaseUnit(combinedBase, existing.unit),
        updatedAt = System.currentTimeMillis()
      )
      mutable[idx] = attachPromoAndPackSize(updated, storePromos, catalog)
      return mutable
    }

    mutable.add(attachPromoAndPackSize(incoming, storePromos, catalog))
    return mutable
  }

  /** The row of the product still to buy. With [unit], a row counted in the same kind of unit comes first. */
  fun findActiveShoppingMatch(
    shopping: List<ShoppingItem>,
    ingredientId: String?,
    namePl: String,
    nameUk: String,
    unit: UnitCode? = null
  ): ShoppingItem? {
    val active = shopping.filter { !it.isChecked }
    fun pick(isSame: (ShoppingItem) -> Boolean): ShoppingItem? {
      val first = active.firstOrNull(isSame) ?: return null
      if (unit == null || areUnitsCompatible(first.unit, unit)) return first
      return active.firstOrNull { isSame(it) && areUnitsCompatible(it.unit, unit) }
        ?: active.firstOrNull { isSame(it) && estimateIngredientQty(ingredientId, 1.0, unit, it.unit) != null }
        ?: first
    }
    if (!ingredientId.isNullOrBlank()) {
      pick { it.ingredientId == ingredientId }?.let { return it }
    }
    val targetPl = cleanToken(namePl)
    val targetUk = cleanToken(nameUk)
    return pick { item ->
      val sPl = cleanToken(item.namePl)
      val sUk = cleanToken(item.nameUk)
      (targetPl.isNotEmpty() && (sPl == targetPl || sUk == targetPl)) ||
        (targetUk.isNotEmpty() && (sPl == targetUk || sUk == targetUk))
    }
  }

  /**
   * Ensures [shopping] has at least [incomingRaw]'s amount of the product, without duplicating or
   * summing if the user already added it from the recipe screen. [reservedBase] of the row (in its
   * base unit) is spoken for by other dishes and does not count (see [DishNeeds]).
   *
   * A row in a unit nothing relates to this one ("1 pack" against "200 g") says nothing about the
   * amount, so the need gets a row of its own instead of getting lost.
   */
  fun ensureIngredientInShopping(
    shopping: List<ShoppingItem>,
    incomingRaw: ShoppingItem,
    storePromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>,
    reservedBase: Double = 0.0
  ): Pair<List<ShoppingItem>, Boolean> {
    val incoming = inShoppingUnits(incomingRaw)
    val existing = findActiveShoppingMatch(
      shopping = shopping,
      ingredientId = incoming.ingredientId,
      namePl = incoming.namePl,
      nameUk = incoming.nameUk,
      unit = incoming.unit
    )
    val needed = existing?.let { estimateIngredientQty(incoming.ingredientId, incoming.neededQty, incoming.unit, it.unit) }
    if (existing == null || needed == null) {
      val next = shopping + attachPromoAndPackSize(incoming, storePromos, catalog)
      return next to true
    }

    val existingBase = toBaseUnit(existing.neededQty, existing.unit)
    val neededBase = toBaseUnit(needed, existing.unit)
    val wantedBase = minOf(reservedBase, existingBase) + neededBase
    if (wantedBase <= existingBase + 1e-6) return shopping to false
    val toppedUp = attachPromoAndPackSize(
      existing.copy(
        neededQty = fromBaseUnit(wantedBase, existing.unit),
        updatedAt = System.currentTimeMillis()
      ),
      storePromos,
      catalog
    )
    return shopping.map { if (it.id == existing.id) toppedUp else it } to true
  }

  /**
   * Releases offers the list tied to a product they only name ("Napój 3 Cytryny" under "Cytryna")
   * and ties the row to a real one from the same store, if there is one. A row that is the lookalike
   * itself ("Mleko Bebiko 2" added as milk) stays, but no longer counts as that product.
   */
  fun withoutLookalikeOffers(
    shopping: List<ShoppingItem>,
    allPromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>
  ): List<ShoppingItem> {
    val byId = allPromos.associateBy { it.id }
    return shopping.map { item ->
      val attached = byId[item.attachedPromoId]
      if (Lookalikes.isLookalike(item.ingredientId, item.namePl) && (attached?.productTitlePl == item.namePl || Lookalikes.isBabyFood(item.namePl))) {
        return@map item.copy(ingredientId = null)
      }
      if (attached == null) return@map item
      if (!Lookalikes.isLookalike(item.ingredientId, attached.productTitlePl)) return@map item
      attachPromoAndPackSize(item.copy(attachedPromoId = null), allPromos.filter { it.storeId == attached.storeId }, catalog)
    }
  }

  /**
   * A row picked from the leaflet is so many packs of that very offer, and stays so many when the pack
   * turns out to be of another size: one box of tomatoes taken for a kilo is one box of 500 g, not two.
   */
  fun inNewPacks(shopping: List<ShoppingItem>, before: List<StorePromo>, after: List<StorePromo>): List<ShoppingItem> {
    val old = before.associateBy { it.id }
    val new = after.associateBy { it.id }
    return shopping.map { item ->
      val was = old[item.attachedPromoId] ?: return@map item
      val now = new[item.attachedPromoId] ?: return@map item
      if (item.namePl != now.productTitlePl || was.packQty <= 0.0 || now.packQty <= 0.0) return@map item
      if (was.packQty == now.packQty && was.packUnitCode == now.packUnitCode) return@map item
      if (!areUnitsCompatible(item.unit, was.packUnit)) return@map item
      val packs = toBaseUnit(item.neededQty, item.unit) / toBaseUnit(was.packQty, was.packUnit)
      val whole = packs.roundToInt()
      if (whole < 1 || abs(packs - whole) > 0.01) return@map item
      item.copy(neededQty = roundQty(now.packQty * whole), unitCode = now.packUnitCode)
    }
  }

  /** Every row's offer looked up anew in the shop the row is pinned to, or else in [selectedStoreId]. */
  fun rebindShoppingPromos(
    shopping: List<ShoppingItem>,
    allPromos: List<StorePromo>,
    selectedStoreId: String,
    catalog: List<CanonicalIngredient>
  ): List<ShoppingItem> {
    val week = WeekOffers.of(allPromos)
    return shopping.map { attachPromoAndPackSize(it, week.forStore(it.assignedStoreId ?: selectedStoreId), catalog) }
  }

  /**
   * The whole list priced in every store, the cheapest first. A product the store has a deal on costs
   * what the leaflet says; the rest cost the catalog's usual price, the same in every store, because
   * nobody publishes shelf prices. The difference between two stores is therefore always the
   * difference between their leaflets. Products without a usual price are left out everywhere: they
   * would make a store look dearer just for having them on offer.
   */
  fun compareStoresForShoppingList(
    shopping: List<ShoppingItem>,
    stores: List<Store>,
    allPromos: List<StorePromo>,
    catalog: List<CanonicalIngredient> = emptyList()
  ): List<StoreBasketSummary> {
    val activeItems = shopping.filter { !it.isChecked }
    val week = WeekOffers.of(allPromos)
    return stores.map { store ->
      val promos = week.forStore(store.id)
      var matches = 0
      var cost = 0.0
      var savings = 0.0
      val lines = ArrayList<StoreBasketLine>()
      for (item in activeItems) {
        // The same estimate the shopping list shows, so the two never name different sums.
        val estimate = estimateShoppingItem(item, promos, catalog)
        val deal = estimate.promo?.takeIf { it.hasTerms && it.isCountable }
        val applies = deal != null && dealApplies(packsNeededForMissing(item.neededQty, item.unit, deal), deal)
        if (deal != null) {
          if (applies && deal.isPromotion) matches++
          cost += estimate.pricePln
          savings += estimate.savingsPln
        }
        if (shelfPrice(item, catalog) > 0.0) lines += StoreBasketLine(item, estimate.pricePln, deal, isShopPrice = applies)
      }
      StoreBasketSummary(
        store = store,
        promoMatchesCount = matches,
        estimatedPromoCost = roundQty(cost),
        estimatedSavings = roundQty(savings),
        totalPln = roundQty(lines.sumOf { it.pricePln }),
        lines = lines
      )
    }.sortedWith(
      compareBy<StoreBasketSummary> { it.totalPln }
        .thenByDescending { it.estimatedSavings }
        .thenByDescending { it.promoMatchesCount }
    )
  }

  private data class ItemDeal(val promo: StorePromo, val calc: PromoCostCalc)

  /** The best deal one shop's [offers] have for [item], or null when there is none worth taking. */
  private fun dealFor(
    item: ShoppingItem,
    offers: StoreOffers,
    catalog: List<CanonicalIngredient>
  ): ItemDeal? {
    val candidates = usablePromos(item.ingredientId, offers, catalog)
    val promo = cheapestPromo(
      candidates, item.unit, catalog,
      packs = { packsNeededForMissing(item.neededQty, item.unit, it) },
      cost = { promoCostFor(item, it, catalog).totalPln }
    ) ?: return null
    if (!isWorthTaking(item, promo, catalog)) return null
    return ItemDeal(promo, promoCostFor(item, promo, catalog))
  }

  /** The very offer [item] was picked as from the leaflet, when it is one of this shop's [offers]. */
  private fun pickedOffer(item: ShoppingItem, offers: StoreOffers): StorePromo? =
    if (item.isStoreLocked) offers.withId(item.attachedPromoId) else null

  /** Below this, a second shop is not worth the trip and its items go back to the main store. */
  const val MIN_WORTHWHILE_STORE_SAVINGS_PLN = 2.0

  /**
   * Splits the active list over the stores the user allowed, honouring locked items and dropping
   * stores whose deals undercut the shelf price by under [MIN_WORTHWHILE_STORE_SAVINGS_PLN] in all —
   * nobody drives to a second shop for 80 groszy. Items with no deal anywhere land in the primary
   * store. The plan's savings are only those the leaflets vouch for. A row picked from the leaflet
   * stays that very product, as it does with the whole list in one shop, cheaper ones beside it or not.
   *
   * A ticked row counts for the shop it was bought in: that stop is being made anyway, so ticking one
   * thing off never sends the rest of the shop's rows, and their prices, somewhere else.
   */
  fun optimizeMultiStoreSplit(
    shopping: List<ShoppingItem>,
    stores: List<Store>,
    allowedStoreIds: Set<String>,
    allPromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>,
    fallbackPrimaryStoreId: String
  ): MultiStoreSplitPlan {
    val allowed = stores.filter { it.id in allowedStoreIds }
      .ifEmpty { stores.filter { it.id == fallbackPrimaryStoreId } }
      .ifEmpty { stores }
    val active = shopping.filter { !it.isChecked }
    if (allowed.isEmpty() || active.isEmpty()) {
      return MultiStoreSplitPlan(emptyList(), 0.0, 0.0, null, 0.0, 0.0, shopping)
    }

    val week = WeekOffers.of(allPromos)

    // 1. Every item goes to the allowed store whose deal costs least for it (locked items keep theirs).
    //    A store's worth is how far its deals undercut the catalog shelf price of the same items: a
    //    deal's own saving is often unknown (no price without it is printed), its price never is.
    val chosen = HashMap<String, String>()
    val dealGain = HashMap<String, Double>()
    val unplaced = ArrayList<ShoppingItem>()
    fun gainAt(item: ShoppingItem, storeId: String): Double {
      val offers = week.forStore(storeId)
      val picked = pickedOffer(item, offers)
      val cost = if (picked == null) {
        dealFor(item, offers, catalog)?.calc?.totalPln
      } else {
        picked.takeIf { it.hasTerms && it.isCountable }?.let { promoCostFor(item, it, catalog).totalPln }
      }
      return cost?.let { (shelfPrice(item, catalog) - it).coerceAtLeast(0.0) } ?: 0.0
    }
    for (item in shopping) {
      val boughtIn = item.assignedStoreId?.takeIf { item.isChecked && allowed.any { s -> s.id == it } } ?: continue
      chosen[item.id] = boughtIn
      dealGain[item.id] = gainAt(item, boughtIn)
    }
    for (item in active) {
      val lockedStore = item.assignedStoreId?.takeIf { item.isStoreLocked && allowed.any { s -> s.id == it } }
      if (lockedStore != null) {
        chosen[item.id] = lockedStore
        dealGain[item.id] = gainAt(item, lockedStore)
        continue
      }
      val shelf = shelfPrice(item, catalog)
      val best = allowed
        .mapNotNull { s -> dealFor(item, week.forStore(s.id), catalog)?.let { s to it } }
        .filter { it.second.calc.totalPln < shelf }
        .minWithOrNull(
          compareBy<Pair<Store, ItemDeal>> { it.second.calc.totalPln }
            .thenByDescending { it.second.calc.savingsPln }
            .thenBy { allowed.indexOf(it.first) }
        )
      if (best == null) {
        unplaced.add(item)
      } else {
        chosen[item.id] = best.first.id
        dealGain[item.id] = shelf - best.second.calc.totalPln
      }
    }

    // 2. Fold marginal stores back into the one worth the most.
    fun gainPerStore(): Map<String, Double> =
      chosen.entries.groupBy({ it.value }, { dealGain[it.key] ?: 0.0 })
        .mapValues { (_, v) -> v.sum() }

    val topStoreId = gainPerStore().maxByOrNull { it.value }?.key
      ?: allowed.firstOrNull { it.id == fallbackPrimaryStoreId }?.id
      ?: allowed.first().id
    for ((storeId, gain) in gainPerStore()) {
      if (storeId == topStoreId || gain >= MIN_WORTHWHILE_STORE_SAVINGS_PLN) continue
      val movable = chosen.filterValues { it == storeId }.keys
        .mapNotNull { id -> active.firstOrNull { it.id == id } }
        .filterNot { it.isStoreLocked }
      for (item in movable) {
        chosen[item.id] = topStoreId
        dealGain[item.id] = gainAt(item, topStoreId)
      }
    }

    // 3. Everything without a deal joins the primary store, so it stays one extra stop at most.
    val primaryStoreId = gainPerStore().maxByOrNull { it.value }?.key
      ?: allowed.firstOrNull { it.id == fallbackPrimaryStoreId }?.id
      ?: allowed.first().id
    for (item in unplaced) {
      val lockedStore = item.assignedStoreId?.takeIf { item.isStoreLocked && allowed.any { s -> s.id == it } }
      chosen[item.id] = lockedStore ?: primaryStoreId
    }

    // 4. Price each store's basket as its rows are priced on the list: its own promos, and the usual
    //    price for the rest, the leaflet's own where a picked deal has not begun yet.
    val allocations = allowed.mapNotNull { store ->
      val items = active.filter { chosen[it.id] == store.id }
      if (items.isEmpty()) return@mapNotNull null
      var subtotal = 0.0
      var savings = 0.0
      var matches = 0
      val assigned = items.map { item ->
        val offers = week.forStore(store.id)
        // Another shop's offer is no use here, however it came to be attached.
        val own = pickedOffer(item, offers) ?: dealFor(item, offers, catalog)?.promo ?: offers.withId(item.attachedPromoId)
        val row = item.copy(assignedStoreId = store.id, attachedPromoId = own?.id)
        val estimate = estimateShoppingItem(row, offers, catalog)
        val deal = estimate.promo?.takeIf { it.hasTerms && it.isPromotion }
        if (deal != null && dealApplies(packsNeededForMissing(row.neededQty, row.unit, deal), deal)) matches++
        subtotal += estimate.pricePln
        savings += estimate.savingsPln
        row
      }
      StoreSplitAllocation(
        store = store,
        items = assigned,
        subtotalPln = roundQty(subtotal),
        savingsPln = roundQty(savings),
        promoMatchCount = matches
      )
    }

    // 5. Compare with doing the whole list in one shop.
    val singleStoreCosts = allowed.map { store ->
      val promos = week.forStore(store.id)
      store to active.sumOf { estimateShoppingItem(it, promos, catalog).pricePln }
    }
    val bestSingle = singleStoreCosts.minByOrNull { it.second }
    val splitCost = allocations.sumOf { it.subtotalPln }

    val assignedById = allocations.flatMap { it.items }.associateBy { it.id }
    return MultiStoreSplitPlan(
      allocations = allocations.sortedByDescending { it.savingsPln },
      totalSplitCostPln = roundQty(splitCost),
      totalSplitSavingsPln = roundQty(allocations.sumOf { it.savingsPln }),
      bestSingleStore = bestSingle?.first,
      bestSingleStoreCostPln = roundQty(bestSingle?.second ?: 0.0),
      extraSavingsVsSingleStorePln = roundQty(((bestSingle?.second ?: splitCost) - splitCost).coerceAtLeast(0.0)),
      reassignedItems = shopping.map { assignedById[it.id] ?: it }
    )
  }

  data class CookTransactionResult(
    val nextPantry: List<PantryItem>,
    val nextShopping: List<ShoppingItem>,
    val historyEntry: CookHistoryEntry,
    val deductedCount: Int,
    val addedToShoppingCount: Int,
    val nextNeeds: DishNeeds = DishNeeds()
  )

  fun executeCookTransaction(
    recipe: Recipe,
    servings: Int,
    pantry: List<PantryItem>,
    shopping: List<ShoppingItem>,
    storePromos: List<StorePromo>,
    catalog: List<CanonicalIngredient>,
    addMissingToShopping: Boolean = true,
    addDepletedToShopping: Boolean = true,
    /**
     * What the cook changed on the summary: [DeductionLine.key] → amount
     * to take from the pantry item, in the pantry item's unit (0 = "not used"). Lines without an
     * override are deducted exactly as before; ENOUGH_APPROX lines are deducted only through one.
     */
    overrides: Map<String, Double> = emptyMap(),
    /** Which dish asked for what on the list. */
    dishNeeds: DishNeeds = DishNeeds()
  ): CookTransactionResult {
    val eval = evaluateRecipe(recipe, pantry, storePromos, servings)
    val mutablePantry = pantry.toMutableList()
    var nextShopping = shopping
    var nextNeeds = dishNeeds
    var addedToShopping = 0

    // What the summary shows, row by row, each taken from what the lines before it left.
    val touched = HashSet<String>()
    val usedUp = ArrayList<PantryItem>()
    for (line in CookingDeduction.lines(eval)) {
      val pItem = line.pantryItem ?: continue
      val take = overrides[line.key] ?: line.defaultTake
      if (take <= 0.0) continue
      val pIdx = mutablePantry.indexOfFirst { it.id == pItem.id }
      if (pIdx < 0) continue
      val current = mutablePantry[pIdx]
      touched += current.id
      val remainQty = roundQty(current.quantity - take, current.unit)
      if (remainQty <= 0.0) {
        mutablePantry.removeAt(pIdx)
        usedUp += current
      } else {
        mutablePantry[pIdx] = current.copy(quantity = remainQty, updatedAt = System.currentTimeMillis())
      }
    }

    if (addDepletedToShopping) {
      for (gone in usedUp.distinctBy { it.ingredientId?.ifBlank { null } ?: cleanToken(it.namePl) }) {
        // Three onions are gone, but there is a kilo of them left; or the list gets what was missing anyway.
        if (findPantryMatch(mutablePantry, gone.ingredientId, gone.namePl, gone.nameUk) != null) continue
        val lines = eval.details.filter { d -> d.takes.any { it.item.id == gone.id } }
        if (lines.any { it.missingQty > 0.0 }) continue
        val first = lines.firstOrNull() ?: continue
        val unit = first.recipeIngredient.unit
        val canonical = catalog.withId(gone.ingredientId)
        val incoming = ShoppingItem(
          id = "shop-${UUID.randomUUID()}",
          ingredientId = gone.ingredientId,
          namePl = gone.namePl,
          nameUk = gone.nameUk,
          neededQty = roundQty(
            lines.sumOf { estimateIngredientQty(gone.ingredientId, it.neededQty, it.recipeIngredient.unit, unit) ?: 0.0 }
          ),
          unitCode = unit.id,
          aisleId = canonical?.aisle?.id ?: gone.aisleId,
          nameEn = gone.nameEn,
          nameRu = gone.nameRu
        )
        nextShopping = mergeIntoShopping(nextShopping, incoming, storePromos, catalog)
        addedToShopping++
      }
    }

    if (addMissingToShopping) {
      val added = nextNeeds.addMissing(eval, nextShopping, storePromos, catalog)
      nextShopping = added.shopping
      nextNeeds = added.needs
      addedToShopping += added.addedCount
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
      deductedCount = touched.size,
      addedToShoppingCount = addedToShopping,
      nextNeeds = nextNeeds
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

    val nextPantry = checked.fold(pantry) { acc, item -> mergeIntoPantry(acc, boughtItem(item)) }
    val remaining = shopping.filterNot { it.isChecked }
    return MoveCheckedResult(nextPantry, remaining, checked.size)
  }

  /** What stands in the pantry once [item] is bought: the pack it comes in, not what a recipe needs. */
  private fun boughtItem(item: ShoppingItem) = PantryItem(
    id = "pan-${UUID.randomUUID()}",
    ingredientId = item.ingredientId,
    namePl = item.namePl,
    nameUk = item.nameUk,
    quantity = if (item.buyPackQty > 0.0) item.buyPackQty else item.neededQty,
    unitCode = item.buyPackUnitCode,
    aisleId = item.aisleId,
    updatedAt = System.currentTimeMillis(),
    nameEn = item.nameEn,
    nameRu = item.nameRu
  )

  /** One product put into the pantry: its row [after], and the same row [before], if there was one. */
  data class MovedItem(
    val nextPantry: List<PantryItem>,
    val before: PantryItem?,
    val after: PantryItem
  )

  /** [item] straight from the list to the pantry, ticked or not. */
  fun moveItemToPantry(pantry: List<PantryItem>, item: ShoppingItem): MovedItem {
    val next = mergeIntoPantry(pantry, boughtItem(item))
    val was = pantry.associateBy { it.id }
    val after = next.firstOrNull { was[it.id] != it } ?: next.last()
    return MovedItem(next, before = was[after.id], after = after)
  }

  /**
   * Takes back what [moveItemToPantry] added. A row nobody touched since returns to what it was; one
   * that changed meanwhile (cooked from, edited) only loses the amount that had been added.
   */
  fun undoMoveToPantry(
    pantry: List<PantryItem>,
    moved: MovedItem,
    now: Long = System.currentTimeMillis()
  ): List<PantryItem> = pantry.mapNotNull { row ->
    val before = moved.before
    when {
      row.id != moved.after.id -> row
      row == moved.after -> before?.copy(updatedAt = now)
      !areUnitsCompatible(row.unit, moved.after.unit) -> row
      else -> {
        val added = toBaseUnit(moved.after.quantity, moved.after.unit) -
          (before?.let { toBaseUnit(it.quantity, it.unit) } ?: 0.0)
        val left = toBaseUnit(row.quantity, row.unit) - added
        if (left <= 1e-6) null
        else row.copy(quantity = fromBaseUnit(left, row.unit), updatedAt = now)
      }
    }
  }
}

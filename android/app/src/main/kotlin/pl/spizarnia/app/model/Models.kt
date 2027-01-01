package pl.spizarnia.app.model

import kotlinx.serialization.Serializable
import pl.spizarnia.app.data.CatalogTranslations

enum class AppLanguage(val code: String, val displayName: String) {
  PL("pl", "Polski"),
  UK("uk", "Українська"),
  EN("en", "English"),
  RU("ru", "Русский");

  /** Picks the text for this language; EN falls back to PL first, RU falls back to UK first. */
  fun pick(pl: String, uk: String, en: String = "", ru: String = ""): String = when (this) {
    PL -> pl.ifBlank { uk.ifBlank { en } }
    UK -> uk.ifBlank { pl.ifBlank { ru } }
    EN -> en.ifBlank { pl.ifBlank { uk } }
    RU -> ru.ifBlank { uk.ifBlank { pl } }
  }

  companion object {
    fun fromCode(code: String?): AppLanguage =
      entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: UK

    /** The language to start in on a phone set to [phoneLanguage] (an ISO code). */
    fun forPhone(phoneLanguage: String): AppLanguage = when (phoneLanguage.lowercase()) {
      "uk" -> UK
      "ru", "be" -> RU
      "pl" -> PL
      "en" -> EN
      else -> PL
    }
  }
}

enum class UnitGroup {
  MASS,
  VOLUME,
  COUNT,
  PACK
}

enum class UnitCode(
  val id: String,
  val group: UnitGroup,
  val factorToBase: Double,
  val labelPl: String,
  val labelUk: String,
  val smartStep: Double,
  val labelEn: String = labelPl,
  val labelRu: String = labelUk
) {
  GRAM("g", UnitGroup.MASS, 1.0, "g", "г", 50.0, "g", "г"),
  KILOGRAM("kg", UnitGroup.MASS, 1000.0, "kg", "кг", 0.5, "kg", "кг"),
  MILLILITER("ml", UnitGroup.VOLUME, 1.0, "ml", "мл", 100.0, "ml", "мл"),
  LITER("l", UnitGroup.VOLUME, 1000.0, "l", "л", 0.5, "L", "л"),
  PCS("pcs", UnitGroup.COUNT, 1.0, "szt.", "шт", 1.0, "pcs", "шт"),
  /** Culinary sub-count of a loaf: a recipe asks for 4 slices, the shop sells whole loaves. */
  SLICE("slice", UnitGroup.COUNT, 0.0625, "kromka", "скиб.", 1.0, "slice", "ломт."),
  /** Culinary sub-count of a head of garlic: 10 cloves to one head. */
  CLOVE("clove", UnitGroup.COUNT, 0.1, "ząbek", "зубч.", 1.0, "clove", "зубч."),
  TBSP("tbsp", UnitGroup.VOLUME, 15.0, "łyżka", "ст. л.", 1.0, "tbsp", "ст. л."),
  TSP("tsp", UnitGroup.VOLUME, 5.0, "łyżeczka", "ч. л.", 1.0, "tsp", "ч. л."),
  PACK("pack", UnitGroup.PACK, 1.0, "opak.", "уп", 1.0, "pack", "уп");

  fun label(lang: AppLanguage): String = when (lang) {
    AppLanguage.PL -> labelPl
    AppLanguage.UK -> labelUk
    AppLanguage.EN -> labelEn
    AppLanguage.RU -> labelRu
  }

  companion object {
    fun fromAny(raw: String?): UnitCode {
      val clean = raw?.trim()?.lowercase().orEmpty()
      return when (clean) {
        "g", "gr", "г", "гр" -> GRAM
        "kg", "кг" -> KILOGRAM
        "ml", "мл" -> MILLILITER
        "l", "л" -> LITER
        "pcs", "pc", "piece", "pieces", "szt", "szt.", "шт", "шт." -> PCS
        "slice", "slices", "kromka", "kromki", "скиб", "скиб.", "скибочка", "ломт", "ломт.", "ломтик" -> SLICE
        "clove", "cloves", "ząbek", "zabek", "ząbki", "zabki", "зубч", "зубч.", "зубчик", "зуб", "зуб.", "зубок" -> CLOVE
        "tbsp", "łyżka", "łyżki", "ст.л.", "ст. л.", "ст.л" -> TBSP
        "tsp", "łyżeczka", "ч.л.", "ч. л.", "ч.л" -> TSP
        "pack", "packs", "opak", "opak.", "уп", "уп." -> PACK
        else -> PCS
      }
    }
  }
}

enum class AisleCategory(
  val id: String,
  val orderIndex: Int,
  val titlePl: String,
  val titleUk: String,
  val titleEn: String = titlePl,
  val titleRu: String = titleUk
) {
  VEG_FRUIT("veg_fruit", 1, "Warzywa i owoce", "Овочі та фрукти", "Produce", "Овощи и фрукты"),
  MEAT_FISH("meat_fish", 2, "Mięso i ryby", "М'ясо та риба", "Meat & fish", "Мясо и рыба"),
  DAIRY_EGGS("dairy_eggs", 3, "Nabiał i jajka", "Молочне та яйця", "Dairy & eggs", "Молочное и яйца"),
  GRAINS_BAKERY("grains_bakery", 4, "Kasze, makarony i mąka", "Крупи та борошно", "Grains, pasta & bakery", "Крупы, макароны и мука"),
  PANTRY_SPICES("pantry_spices", 5, "Spiżarnia, oleje i sosy", "Бакалія та соуси", "Pantry, oils & sauces", "Бакалея, масла и соусы"),
  FROZEN("frozen", 6, "Mrożonki i dania gotowe", "Заморожене та готові страви", "Frozen & ready meals", "Заморозка и готовые блюда"),
  SWEETS_SNACKS("sweets_snacks", 7, "Słodycze i przekąski", "Солодощі та снеки", "Sweets & snacks", "Сладости и снеки"),
  DRINKS("drinks", 8, "Napoje", "Напої", "Drinks", "Напитки"),
  HOUSEHOLD("household", 9, "Dom i chemia", "Дім та хімія", "Home & cleaning", "Дом и бытовая химия");

  fun title(lang: AppLanguage): String = when (lang) {
    AppLanguage.PL -> titlePl
    AppLanguage.UK -> titleUk
    AppLanguage.EN -> titleEn
    AppLanguage.RU -> titleRu
  }

  companion object {
    fun fromId(id: String?): AisleCategory =
      entries.firstOrNull { it.id == id } ?: PANTRY_SPICES
  }
}

enum class RecipeCategory(
  val id: String,
  val titlePl: String,
  val titleUk: String,
  val titleEn: String = titlePl,
  val titleRu: String = titleUk
) {
  ALL("all", "Wszystkie", "Усі", "All", "Все"),
  BREAKFAST("breakfast", "Śniadanie", "Сніданок", "Breakfast", "Завтрак"),
  SOUP("soup", "Zupa", "Суп", "Soup", "Суп"),
  LUNCH_DINNER("lunch", "Obiad", "Обід", "Lunch / Dinner", "Обед"),
  SNACK("snack", "Sałatka / Przekąska", "Салат / Перекус", "Salad / Snack", "Салат / Перекус");

  fun title(lang: AppLanguage): String = when (lang) {
    AppLanguage.PL -> titlePl
    AppLanguage.UK -> titleUk
    AppLanguage.EN -> titleEn
    AppLanguage.RU -> titleRu
  }

  companion object {
    fun fromId(id: String?): RecipeCategory =
      entries.firstOrNull { it.id == id } ?: LUNCH_DINNER
  }
}

enum class RecipeCuisine(
  val id: String,
  val titlePl: String,
  val titleUk: String,
  val shortPl: String = titlePl,
  val shortUk: String = titleUk,
  val titleEn: String = titlePl,
  val titleRu: String = titleUk,
  val shortEn: String = titleEn,
  val shortRu: String = titleRu
) {
  ALL("all", "Wszystkie kuchnie", "Усі кухні", "Wszystkie", "Усі", "All cuisines", "Все кухни", "All", "Все"),
  UKRAINIAN("ukrainian", "Ukraińska", "Українська", "Ukraińska", "Українська", "Ukrainian", "Украинская"),
  POLISH("polish", "Polska", "Польська", "Polska", "Польська", "Polish", "Польская"),
  ITALIAN("italian", "Włoska", "Італійська", "Włoska", "Італійська", "Italian", "Итальянская"),
  ASIAN("asian", "Azjatycka", "Азійська", "Azjatycka", "Азійська", "Asian", "Азиатская"),
  MEXICAN("mexican", "Meksykańska", "Мексиканська", "Meksykańska", "Мексиканська", "Mexican", "Мексиканская"),
  MEDITERRANEAN("mediterranean", "Śródziemnomorska", "Середземноморська", "Śródziemn.", "Середземн.", "Mediterranean", "Средиземноморская", "Medit.", "Средиземн."),
  GEORGIAN("georgian", "Gruzińska i wschodnia", "Грузинська та східна", "Gruzińska", "Грузинська", "Georgian & Eastern", "Грузинская и восточная", "Georgian", "Грузинская"),
  HOME_CLASSIC("home_classic", "Domowa klasyka", "Домашня класика", "Klasyka", "Класика", "Home classics", "Домашняя классика", "Classics", "Классика");

  fun title(lang: AppLanguage): String = when (lang) {
    AppLanguage.PL -> titlePl
    AppLanguage.UK -> titleUk
    AppLanguage.EN -> titleEn
    AppLanguage.RU -> titleRu
  }
  fun shortTitle(lang: AppLanguage): String = when (lang) {
    AppLanguage.PL -> shortPl
    AppLanguage.UK -> shortUk
    AppLanguage.EN -> shortEn
    AppLanguage.RU -> shortRu
  }

  companion object {
    val selectableCuisines: List<RecipeCuisine>
      get() = entries.filter { it != ALL }

    fun fromId(id: String?): RecipeCuisine =
      entries.firstOrNull { it.id == id && it != ALL } ?: HOME_CLASSIC
  }
}

enum class RecipeTimeFilter(
  val id: String,
  val titlePl: String,
  val titleUk: String,
  val chipPl: String,
  val chipUk: String,
  val titleEn: String = titlePl,
  val titleRu: String = titleUk,
  val chipEn: String = chipPl,
  val chipRu: String = chipUk
) {
  ANY("any", "Dowolny czas", "Будь-який час", "Dowolny", "Будь-який", "Any time", "Любое время", "Any", "Любое"),
  UNDER_15("u15", "Do 15 min", "До 15 хв", "≤ 15 min", "≤ 15 хв", "Up to 15 min", "До 15 мин", "≤ 15 min", "≤ 15 мин"),
  UNDER_30("u30", "Do 30 min", "До 30 хв", "≤ 30 min", "≤ 30 хв", "Up to 30 min", "До 30 мин", "≤ 30 min", "≤ 30 мин"),
  UNDER_45("u45", "Do 45 min", "До 45 хв", "≤ 45 min", "≤ 45 хв", "Up to 45 min", "До 45 мин", "≤ 45 min", "≤ 45 мин"),
  OVER_45("o45", "Powyżej 45 min", "Понад 45 хв", "45+ min", "45+ хв", "Over 45 min", "Более 45 мин", "45+ min", "45+ мин");

  fun title(lang: AppLanguage): String = when (lang) {
    AppLanguage.PL -> titlePl
    AppLanguage.UK -> titleUk
    AppLanguage.EN -> titleEn
    AppLanguage.RU -> titleRu
  }
  fun chipLabel(lang: AppLanguage): String = when (lang) {
    AppLanguage.PL -> chipPl
    AppLanguage.UK -> chipUk
    AppLanguage.EN -> chipEn
    AppLanguage.RU -> chipRu
  }

  fun matches(minutes: Int): Boolean = when (this) {
    ANY -> true
    UNDER_15 -> minutes <= 15
    UNDER_30 -> minutes <= 30
    UNDER_45 -> minutes <= 45
    OVER_45 -> minutes > 45
  }
}

enum class RecipeSortOrder(
  val id: String,
  val titlePl: String,
  val titleUk: String,
  val titleEn: String = titlePl,
  val titleRu: String = titleUk
) {
  PANTRY_BEST("pantry", "Według składników w domu i promocji", "За продуктами вдома та знижками", "By pantry items and deals", "По продуктам дома и скидкам"),
  FASTEST("fastest", "Najszybsze najpierw", "Найшвидші спочатку", "Fastest first", "Сначала быстрые"),
  MAX_SAVINGS("savings", "Największa oszczędność na promocjach", "Найбільша вигода за акціями", "Biggest savings on deals", "Максимальная выгода по акциям");

  fun title(lang: AppLanguage): String = when (lang) {
    AppLanguage.PL -> titlePl
    AppLanguage.UK -> titleUk
    AppLanguage.EN -> titleEn
    AppLanguage.RU -> titleRu
  }
}

data class CanonicalIngredient(
  val id: String,
  val namePl: String,
  val nameUk: String,
  val aliases: List<String>,
  val aisle: AisleCategory,
  val defaultUnit: UnitCode,
  val typicalPackQty: Double,
  val lowStockBaseQty: Double = typicalPackQty * defaultUnit.factorToBase * 0.35,
  val referencePackPricePln: Double = 5.99,
  /** Optional catalog photo (Open Food Facts or a bundled asset); empty means "use the emoji/pack tile". */
  val imageUrl: String = "",
  val nameEn: String = "",
  val nameRu: String = ""
) {
  fun name(lang: AppLanguage): String = lang.pick(namePl, nameUk, nameEn, nameRu)
}

@Serializable
data class PantryItem(
  val id: String,
  val ingredientId: String?,
  val namePl: String,
  val nameUk: String,
  val quantity: Double,
  val unitCode: String,
  val aisleId: String,
  val updatedAt: Long = System.currentTimeMillis(),
  val imageUrl: String = "",
  /**
   * When the product was last stocked up (bought, scanned, added). Unlike [updatedAt] it is not
   * touched by `−`, edits or cooking, so it says how long the product has really been lying there.
   * 0 = unknown (old data); [stocked] then falls back to [updatedAt].
   */
  val stockedAt: Long = 0L,
  /** Do not ask "is it finished?" about this product before this moment (the user said "still have"). */
  val remindAfter: Long = 0L,
  /** How many times in a row the user answered "still have"; spaces the next questions out. */
  val snoozeCount: Int = 0,
  val nameEn: String = "",
  val nameRu: String = ""
) {
  val unit: UnitCode get() = UnitCode.fromAny(unitCode)
  val aisle: AisleCategory get() = AisleCategory.fromId(aisleId)

  /** The moment the stock-up clock starts from. */
  val stocked: Long get() = if (stockedAt > 0L) stockedAt else updatedAt

  /** The same product freshly bought: the lying-time clock and any "still have" answers start over. */
  fun restocked(now: Long): PantryItem = copy(stockedAt = now, remindAfter = 0L, snoozeCount = 0)

  fun displayName(lang: AppLanguage): String = lang.pick(namePl, nameUk, nameEn, nameRu)
}

/**
 * One time this household used up a product: how many days one reference pack took, already
 * scaled to a household of two. The family's own usage history; it never leaves the family.
 */
@Serializable
data class UsageObservation(
  val id: String,
  val ingredientId: String,
  val useDays: Double,
  val at: Long
)

@Serializable
data class RecipeIngredient(
  val ingredientId: String?,
  val namePl: String,
  val nameUk: String,
  val quantity: Double,
  val unitCode: String,
  // Recipe v2 (every field has a default, so v1 JSON and family-sync JSON still decode).
  /** Unique within the recipe; blank means [ingredientId]. Needed when one product is used twice. */
  val key: String = "",
  /** Ingredient group: dough | filling | sauce | topping | marinade | dressing | serve, or blank. */
  val section: String = "",
  val optional: Boolean = false,
  /** linear | fixed | to_taste. */
  val scaling: String = SCALING_LINEAR,
  val notePl: String = "",
  val noteUk: String = "",
  val nameEn: String = "",
  val nameRu: String = ""
) {
  val unit: UnitCode get() = UnitCode.fromAny(unitCode)
  /** The key steps use for this ingredient: [key], else [ingredientId]. */
  val effectiveKey: String get() = key.ifBlank { ingredientId.orEmpty() }
  /**
   * Whether lacking this line keeps the recipe from READY. An [optional] line never does, and neither does a
   * basic seasoning added to taste ([BASIC_SEASONINGS] with [SCALING_TO_TASTE]): the cook can leave it out.
   * Water, salt and pepper never block at all
   * ([KitchenEngine] assumes every kitchen has them).
   */
  val blocksReadiness: Boolean
    get() = !optional && !(scaling == SCALING_TO_TASTE && ingredientId in BASIC_SEASONINGS)
  fun note(lang: AppLanguage): String = lang.pick(notePl, noteUk)

  companion object {
    const val SCALING_LINEAR = "linear"
    const val SCALING_FIXED = "fixed"
    const val SCALING_TO_TASTE = "to_taste"
    /** Seasonings every kitchen has and a cook adds by taste; missing them never blocks READY. */
    val BASIC_SEASONINGS: Set<String> = setOf("salt", "black_pepper")
  }
  fun displayName(lang: AppLanguage): String = lang.pick(namePl, nameUk, nameEn, nameRu)
}

@Serializable
data class Recipe(
  val id: String,
  val titlePl: String,
  val titleUk: String,
  val categoryId: String,
  val timeMinutes: Int,
  val baseServings: Int,
  val emoji: String = "",
  val ingredients: List<RecipeIngredient>,
  val stepsPl: List<String>,
  val stepsUk: List<String>,
  val isCustom: Boolean = false,
  val isFavorite: Boolean = false,
  val imageUrl: String = "",
  val cuisineId: String = RecipeCuisine.HOME_CLASSIC.id,
  /** A custom recipe the whole family sees and edits; false keeps it on this phone only. */
  val sharedWithFamily: Boolean = false,
  // Recipe v2 (content/schema/vocab.json; every field has a default so v1 JSON still decodes).
  /** 1 = text steps only, 2 = structured [steps]. */
  val schema: Int = 1,
  /** Dish type (RecipeVocab.COURSES); blank → derived from [categoryId], see [effectiveCourseId]. */
  val courseId: String = "",
  val mealTimes: List<String> = emptyList(),
  val tags: List<String> = emptyList(),
  /** 1–3, 0 = unknown. */
  val difficulty: Int = 0,
  /** Hands-on minutes ([timeMinutes] stays the total); 0 = unknown. */
  val activeMinutes: Int = 0,
  val prepAhead: List<PrepAhead> = emptyList(),
  /** portions | pieces | pan. */
  val yieldMode: String = YIELD_PORTIONS,
  /** Pieces or pans the base recipe makes; 0 = [baseServings] portions. */
  val yieldCount: Int = 0,
  val seasonMonths: List<Int> = emptyList(),
  /** 0–100, for sorting. */
  val popularity: Int = 0,
  /** Structured steps; empty → the cooking mode uses [stepsPl] / [stepsUk]. */
  val steps: List<RecipeStep> = emptyList()
) {
  /** A photo taken or picked on this phone (stays here; never synced to the family). */
  val hasLocalPhoto: Boolean get() = imageUrl.startsWith("file://")

  val category: RecipeCategory get() = RecipeCategory.fromId(categoryId)
  val cuisine: RecipeCuisine get() = RecipeCuisine.fromId(cuisineId)
  fun title(lang: AppLanguage): String = lang.pick(titlePl, titleUk)
  fun steps(lang: AppLanguage): List<String> = when (lang) {
    AppLanguage.PL, AppLanguage.EN -> stepsPl.ifEmpty { stepsUk }
    AppLanguage.UK, AppLanguage.RU -> stepsUk.ifEmpty { stepsPl }
  }

  /** [courseId], or the course an old recipe's [categoryId] stands for. */
  val effectiveCourseId: String get() = courseId.ifBlank { RecipeVocab.courseForCategory(categoryId) }
  /** [mealTimes], or the meal times an old recipe's [categoryId] stands for. */
  val effectiveMealTimes: List<String> get() = mealTimes.ifEmpty { RecipeVocab.mealTimesForCategory(categoryId) }
  val hasStructuredSteps: Boolean get() = steps.isNotEmpty()
  fun ingredientByKey(key: String): RecipeIngredient? = ingredients.firstOrNull { it.effectiveKey == key }

  companion object {
    const val YIELD_PORTIONS = "portions"
    const val YIELD_PIECES = "pieces"
    const val YIELD_PAN = "pan"
  }
}

/** One structured step of a v2 recipe. Text may hold tokens: see pl.spizarnia.app.domain.StepTokens. */
@Serializable
data class RecipeStep(
  /** Stable within the recipe ("s1"…); [after] refers to it. */
  val id: String = "",
  /** RecipeVocab.ACTIONS; blank when unknown. */
  val action: String = "",
  val textPl: String = "",
  val textUk: String = "",
  val uses: List<StepUse> = emptyList(),
  val timer: StepTimer? = null,
  /** low | medium | high, or blank. */
  val heat: String = "",
  val oven: OvenSetting? = null,
  val tools: List<String> = emptyList(),
  /** Runs on its own (simmering, rising): the cook may move on while its timer runs. */
  val background: Boolean = false,
  /** Ids of earlier steps this one waits for. */
  val after: List<String> = emptyList(),
  val sectionPl: String = "",
  val sectionUk: String = "",
  /** What "done" looks like ("aż cebula się zeszkli"). */
  val cuePl: String = "",
  val cueUk: String = "",
  val photo: String = ""
) {
  fun text(lang: AppLanguage): String = lang.pick(textPl, textUk)
  fun cue(lang: AppLanguage): String = lang.pick(cuePl, cueUk)
  fun section(lang: AppLanguage): String = lang.pick(sectionPl, sectionUk)
}

/**
 * An ingredient a step uses: [part] of the recipe quantity (the parts of one key add up to 1).
 * [part] 0 is a mention of a product another step measures: it is shown without an amount.
 */
@Serializable
data class StepUse(val key: String, val part: Double = 1.0)

/** A timer of [minSec] (a range when [maxSec] > [minSec]: signal at the minimum, reminder at the maximum). */
@Serializable
data class StepTimer(
  val minSec: Int,
  val maxSec: Int = minSec,
  val labelPl: String = "",
  val labelUk: String = ""
)

/** Oven setting; [mode] is RecipeVocab.OVEN_MODES. */
@Serializable
data class OvenSetting(val celsius: Int, val mode: String = "top_bottom", val preheat: Boolean = true)

/** Something to do before cooking starts ("soak the beans overnight"). */
@Serializable
data class PrepAhead(val textPl: String, val textUk: String, val minutesBefore: Int)

data class Store(
  val id: String,
  val name: String,
  val subtitlePl: String,
  val subtitleUk: String,
  val subtitleEn: String = subtitlePl,
  val subtitleRu: String = subtitleUk
) {
  fun subtitle(lang: AppLanguage): String = lang.pick(subtitlePl, subtitleUk, subtitleEn, subtitleRu)
}

/** How a leaflet deal is actually charged at the till. */
@Serializable
enum class PromoMechanicType {
  /** One item, one promo price. */
  SINGLE_DISCOUNT,

  /** "Przy zakupie 2 szt." / "Każda z 2 sztuk: 3,49 zł" — [StorePromo.promoPrice] is the unit price from [StorePromo.minBuyQty] packs up. */
  MULTI_BUY_PRICE,

  /** "1+1 gratis", "2+2 gratis" — [StorePromo.minBuyQty] = buyX + freeY, [StorePromo.freeQty] = freeY. */
  BUY_X_GET_Y_FREE,

  /** "Drugi produkt 70% taniej" — [StorePromo.secondDiscountPercent] applies to the second pack only. */
  SECOND_PERCENT_OFF
}

/** Whether the server read what it takes to pay an offer's price. */
@Serializable
enum class BoxReadingStatus {
  /** The conditions were read: the offer states its condition, or has none. */
  READ,

  /** The conditions are not known, so the price must not pass for the price of one pack. */
  UNCLEAR
}

/** What kind of price a leaflet prints. */
@Serializable
enum class PriceKind {
  PROMO,

  /** The shop itself calls it its new regular price: a price to count with, but no discount. */
  REGULAR
}

/** The pictures the server gives with the offers. */
object OfferPictures {
  /** A photo from a chain's leaflet; the others are cut-out packages from the server's own catalogue. */
  fun isLeafletPhoto(url: String): Boolean = "/api/promos?photo=l" in url

  /** Where the product pictures that come with the app are; a product finds its own by what it is. */
  const val OWN_PRODUCTS = "asset:///products/"

  /**
   * The picture to keep with a product of the user's own, in the list or the pantry. A leaflet photo is
   * shown with its offer only: it goes with the offer, and when its chain takes such photos off the air.
   * The app's own picture is not kept either: another version of the app may have another one.
   */
  fun lasting(url: String): String = if (isLeafletPhoto(url) || url.startsWith(OWN_PRODUCTS)) "" else url

  /**
   * The same for a row that turns into another product: a leaflet photo leaves the picture it had, but a
   * plain product, known by the app's own picture, must not go on under the package of the one before.
   */
  fun lastingInstead(url: String, before: String): String =
    if (url.startsWith(OWN_PRODUCTS)) "" else lasting(url).ifBlank { before }
}

@Serializable
data class StorePromo(
  val id: String,
  val storeId: String,
  val ingredientId: String,
  val productTitlePl: String,
  val productTitleUk: String,
  val packQty: Double,
  val packUnitCode: String,
  val promoPrice: Double,
  val regularPrice: Double,
  val discountPercent: Int,
  val validLabel: String = "Gazetka tygodnia",
  /** The offer's photo from our own server, see [OfferPictures]; blank when it has none. */
  val imageUrl: String = "",
  val mechanicType: PromoMechanicType = PromoMechanicType.SINGLE_DISCOUNT,
  /** Packs the basket must hold before the deal applies (2 for "przy zakupie 2 szt.", 4 for "2+2 gratis"). */
  val minBuyQty: Int = 1,
  /** Packs out of [minBuyQty] that are free (2 for "2+2 gratis"). */
  val freeQty: Int = 0,
  /** Discount on the second pack only, for [PromoMechanicType.SECOND_PERCENT_OFF]. */
  val secondDiscountPercent: Int = 0,
  val promoBadgePl: String = "",
  val promoBadgeUk: String = "",
  /** "Moja Biedronka", "Lidl Plus", "Kaufland Card" — empty when the deal needs no card. */
  val loyaltyCard: String = "",
  /** "Limit dzienny 6 szt." and similar leaflet small print. */
  val limitLabel: String = "",
  /**
   * The leaflet box this row is printed in. While a feed is read it is the box's place in the leaflet;
   * once grouped it is the same for every product of one promotion and blank for a product on its own.
   */
  val boxKey: String = "",
  /** Page of the chain's own website where the leaflet can be opened; blank when there is none. */
  val leafletUrl: String = "",
  /** Page number in that leaflet; 0 when unknown. */
  val leafletPageNo: Int = 0,
  val priceKind: PriceKind = PriceKind.PROMO,
  /** The lowest price of the 30 days before the cut; 0 when the leaflet prints none. */
  val lowestPrice30: Double = 0.0,
  /** First and last day of the offer, "YYYY-MM-DD"; blank when unknown. */
  val startsAt: String = "",
  val endsAt: String = "",
  /** Whether the conditions of the price are known; null when the feed does not say. */
  val boxStatus: BoxReadingStatus? = null,
  /** Packs a day the deal is limited to; 0 when the leaflet prints no limit. */
  val limitPacks: Int = 0,
  /** The deal needs a loyalty card this household does not have. */
  val cardMissing: Boolean = false,
  val promoBadgeEn: String = "",
  val promoBadgeRu: String = ""
) {
  val packUnit: UnitCode get() = UnitCode.fromAny(packUnitCode)

  /** The leaflet states a condition nobody could make out: its price must not pass for the price of one pack. */
  val hasUnclearCondition: Boolean
    get() = boxStatus == BoxReadingStatus.UNCLEAR && mechanicType == PromoMechanicType.SINGLE_DISCOUNT

  /** "Od 28.12": announced, not in the shop yet. The label is worked out anew every day. */
  val isUpcoming: Boolean get() = startsAt.isNotBlank() && validLabel.startsWith("Od ")

  val needsLoyaltyCard: Boolean get() = loyaltyCard.isNotBlank()

  /** Whether the basket may be priced by this deal; one that may not is shown, and the usual price is counted. */
  val isCountable: Boolean get() = !hasUnclearCondition && !cardMissing && !isUpcoming

  /** Something to work a price out from: the price itself, a multi-buy or a plain "-30%" on a whole line. */
  val hasTerms: Boolean get() = hasPrice || isMultiBuy || discountPercent > 0

  /** What one pack costs outside the deal, when the leaflet says so. */
  val singlePackPrice: Double?
    get() = regularPrice.takeIf { isMultiBuy && it > 0.0 && it > promoPrice }

  /** False for leaflet deals that name no price (e.g. "1+1 gratis"). */
  val hasPrice: Boolean get() = promoPrice > 0.0

  val savingsAmount: Double get() = (regularPrice - promoPrice).coerceAtLeast(0.0)

  /** A regular price is counted like any other, but it is not an offer to boast about. */
  val isPromotion: Boolean get() = priceKind == PriceKind.PROMO

  /** True when the till only honours the deal from several packs up. */
  val isMultiBuy: Boolean get() = minBuyQty > 1 || mechanicType != PromoMechanicType.SINGLE_DISCOUNT

  /**
   * Discount the shopper really gets once the whole multi-buy set is in the basket:
   * 50% for "2+2 gratis", 35% for "drugi 70% taniej".
   */
  val effectiveDiscountPercent: Int
    get() = when {
      !isPromotion -> 0
      discountPercent > 0 -> discountPercent
      mechanicType == PromoMechanicType.BUY_X_GET_Y_FREE -> (freeQty * 100) / minBuyQty.coerceAtLeast(1)
      mechanicType == PromoMechanicType.SECOND_PERCENT_OFF -> secondDiscountPercent / 2
      else -> 0
    }

  fun badgeText(lang: AppLanguage): String {
    if (!isPromotion) return when (lang) {
      AppLanguage.PL -> "Cena regularna"
      AppLanguage.UK -> "Звичайна ціна"
      AppLanguage.EN -> "Regular price"
      AppLanguage.RU -> "Обычная цена"
    }
    val custom = when (lang) {
      AppLanguage.PL -> promoBadgePl
      AppLanguage.UK -> promoBadgeUk
      AppLanguage.EN -> promoBadgeEn
      AppLanguage.RU -> promoBadgeRu
    }
    if (custom.isNotBlank()) return custom
    return when (mechanicType) {
      PromoMechanicType.BUY_X_GET_Y_FREE -> {
        val buyX = (minBuyQty - freeQty).coerceAtLeast(1)
        when (lang) {
          AppLanguage.PL -> "$buyX+$freeQty GRATIS"
          AppLanguage.UK -> "$buyX+$freeQty БЕЗКОШТОВНО"
          AppLanguage.EN -> "$buyX+$freeQty FREE"
          AppLanguage.RU -> "$buyX+$freeQty БЕСПЛАТНО"
        }
      }
      PromoMechanicType.SECOND_PERCENT_OFF -> when (lang) {
        AppLanguage.PL -> "Drugi -$secondDiscountPercent%"
        AppLanguage.UK -> "Другий -$secondDiscountPercent%"
        AppLanguage.EN -> "2nd -$secondDiscountPercent%"
        AppLanguage.RU -> "2-й -$secondDiscountPercent%"
      }
      PromoMechanicType.MULTI_BUY_PRICE -> when (lang) {
        AppLanguage.PL -> "Od $minBuyQty szt."
        AppLanguage.UK -> "Від $minBuyQty шт"
        AppLanguage.EN -> "From $minBuyQty pcs"
        AppLanguage.RU -> "От $minBuyQty шт"
      }
      PromoMechanicType.SINGLE_DISCOUNT -> {
        val pct = effectiveDiscountPercent
        when {
          pct > 0 -> "-$pct%"
          hasUnclearCondition -> when (lang) {
            AppLanguage.PL -> "Z warunkiem"
            AppLanguage.UK -> "Є умова"
            AppLanguage.EN -> "With condition"
            AppLanguage.RU -> "С условием"
          }
          else -> ""
        }
      }
    }
  }

  /**
   * "Butter · Masło ekstra 200 g": the product's name before the leaflet's own words, as the Ukrainian title
   * has it. Blank where that one has no name either: a product the app does not know, a box of several.
   */
  val productTitleEn: String get() = titleAfter(CatalogTranslations.nameEn(ingredientId))
  val productTitleRu: String get() = titleAfter(CatalogTranslations.nameRu(ingredientId))

  private fun titleAfter(name: String): String =
    if (name.isBlank() || productTitleUk.isBlank() || productTitleUk == productTitlePl) "" else "$name · $productTitlePl"

  fun productTitle(lang: AppLanguage): String = lang.pick(productTitlePl, productTitleUk, productTitleEn, productTitleRu)
}

/** How the server's reading of one chain went. */
@Serializable
enum class StoreFeedStatus {
  OK,

  /** The chain publishes no current grocery leaflet. */
  EMPTY,

  /** The server cannot read the chain's offers automatically. */
  UNAVAILABLE,

  /** The chain is switched off on the server: the app shows nothing of it among the offers. */
  OFF
}

/** What the server said about one chain; [leafletUrl] is the chain's own leaflet page. */
@Serializable
data class StoreFeed(
  val storeId: String,
  val status: StoreFeedStatus,
  val readAt: String = "",
  val leafletUrl: String = ""
)

/** One answer of the server: the offers and how each chain was read. */
data class PromoFeed(
  val promos: List<StorePromo>,
  val stores: List<StoreFeed>,
  /** Changes when a chain's offers or pictures are switched on or off on the server. */
  val switchesMark: String = ""
)

@Serializable
data class ShoppingItem(
  val id: String,
  val ingredientId: String?,
  val namePl: String,
  val nameUk: String,
  val neededQty: Double,
  val unitCode: String,
  val aisleId: String,
  val attachedPromoId: String? = null,
  val buyPackQty: Double = neededQty,
  val buyPackUnitCode: String = unitCode,
  val isChecked: Boolean = false,
  val updatedAt: Long = System.currentTimeMillis(),
  /** Store the multi-store split picked for this item, or the store the user pinned it to. */
  val assignedStoreId: String? = null,
  /** True when the user pinned the store by hand, so the optimizer must leave it alone. */
  val isStoreLocked: Boolean = false,
  val imageUrl: String = "",
  val nameEn: String = "",
  val nameRu: String = ""
) {
  val unit: UnitCode get() = UnitCode.fromAny(unitCode)
  val buyPackUnit: UnitCode get() = UnitCode.fromAny(buyPackUnitCode)
  val aisle: AisleCategory get() = AisleCategory.fromId(aisleId)
  fun displayName(lang: AppLanguage): String = lang.pick(namePl, nameUk, nameEn, nameRu)
}

@Serializable
data class CookHistoryEntry(
  val id: String,
  val recipeId: String,
  val titlePl: String,
  val titleUk: String,
  val emoji: String = "",
  val servings: Int,
  val cookedAt: Long,
  val imageUrl: String = ""
) {
  fun title(lang: AppLanguage): String = lang.pick(titlePl, titleUk)
}

data class StarterPack(
  val id: String,
  val titlePl: String,
  val titleUk: String,
  val subtitlePl: String,
  val subtitleUk: String,
  val items: List<StarterPackEntry>,
  val titleEn: String = titlePl,
  val titleRu: String = titleUk,
  val subtitleEn: String = subtitlePl,
  val subtitleRu: String = subtitleUk
) {
  fun title(lang: AppLanguage): String = lang.pick(titlePl, titleUk, titleEn, titleRu)
  fun subtitle(lang: AppLanguage): String = lang.pick(subtitlePl, subtitleUk, subtitleEn, subtitleRu)
}

data class StarterPackEntry(
  val ingredientId: String,
  val qty: Double,
  val unit: UnitCode
)

enum class IngredientStatus {
  ENOUGH,
  ENOUGH_APPROX,
  PARTIAL,
  MISSING
}

enum class ReadinessLevel {
  READY,
  ALMOST,
  MISSING
}

/** One pantry row a recipe line is cooked from. Amounts are in the row's own unit. */
data class PantryTake(
  val item: PantryItem,
  /** What the recipe's earlier lines leave of the row. */
  val available: Double,
  /** What this line takes of it. */
  val take: Double,
  /** Pieces related to grams by a typical weight: near the truth, not measured. */
  val isEstimate: Boolean = false
)

data class IngredientEval(
  val recipeIngredient: RecipeIngredient,
  val neededQty: Double,
  val pantryItem: PantryItem?,
  val haveQty: Double,
  val haveUnit: UnitCode,
  val missingQty: Double,
  val willRemainQty: Double,
  val status: IngredientStatus,
  val bestPromo: StorePromo?,
  /** The pantry rows behind this line, [pantryItem] first. Empty when the product is not at home. */
  val takes: List<PantryTake> = emptyList()
) {
  /** Short of this line and it counts: an optional line or a to-taste seasoning is never "missing". */
  val blocksReady: Boolean get() = missingQty > 0.0 && recipeIngredient.blocksReadiness
}

data class RecipeEvaluation(
  val recipe: Recipe,
  val servings: Int,
  val readiness: ReadinessLevel,
  val matchPercent: Int,
  val matchedCount: Int,
  val missingCount: Int,
  val totalCount: Int,
  val details: List<IngredientEval>,
  val promoMatchCount: Int,
  val estimatedMissingPromoCost: Double,
  val estimatedPromoSavings: Double
)

/** The whole shopping list priced in one store; see KitchenEngine.compareStoresForShoppingList. */
data class StoreBasketSummary(
  val store: Store,
  val promoMatchesCount: Int,
  val estimatedPromoCost: Double,
  val estimatedSavings: Double,
  /** Every compared product: this store's leaflet price, or the usual price where it has no deal. */
  val totalPln: Double = 0.0,
  val lines: List<StoreBasketLine> = emptyList()
) {
  /** Whether a compared price is the store's own, from its leaflet; without one the stores are equal. */
  val hasComparedDeal: Boolean get() = lines.any { it.isShopPrice }
}

/** One product of the list in one store. [promo] is null when only the usual price is known. */
data class StoreBasketLine(
  val item: ShoppingItem,
  val pricePln: Double,
  val promo: StorePromo?,
  /** Whether [pricePln] is what the leaflet names: one pack of a "przy zakupie 3" deal costs the usual one. */
  val isShopPrice: Boolean = promo != null
) {
  /** Whether that price is a promotion, not the shop's regular one. */
  val isDealPrice: Boolean get() = isShopPrice && promo?.isPromotion == true
}

data class ShoppingBasketEstimate(
  val estimatedTotalPln: Double,
  val estimatedSavingsPln: Double
)

/** Which list the full-screen catalog is adding to. */
enum class CatalogTarget { SHOPPING, PANTRY }

/** Where a catalog row came from, which decides how it is priced and pictured. */
enum class CatalogSourceKind { STORE_PROMO, BRANDED_PRODUCT, CANONICAL_GENERIC, USER_CUSTOM }

/** One row of the full-screen delivery-style catalog. */
data class CatalogItemVariant(
  /** Stable key for the lazy list; unique across all source kinds. */
  val key: String,
  val sourceKind: CatalogSourceKind,
  val ingredientId: String?,
  val ean: String? = null,
  val namePl: String,
  val nameUk: String,
  val brand: String = "",
  val aisle: AisleCategory,
  val packQty: Double,
  val packUnit: UnitCode,
  val storeId: String? = null,
  val promo: StorePromo? = null,
  /** Promo or reference price; 0.0 when a branded shelf item has no known price. */
  val estimatedPricePln: Double = 0.0,
  val imageUrl: String = "",
  val nameEn: String = "",
  val nameRu: String = ""
) {
  fun displayName(lang: AppLanguage): String = lang.pick(namePl, nameUk, nameEn, nameRu)
}

/** "Add 3 more packs and each costs 3,49 zł instead of 4,99 zł." */
data class MultiBuyNudge(
  val requiredPacks: Int,
  val currentPacks: Int,
  val extraPacksNeeded: Int,
  val unitPromoPricePln: Double,
  val potentialSavingsPln: Double,
  val badgeLabelPl: String,
  val badgeLabelUk: String,
  val badgeLabelEn: String = badgeLabelPl,
  val badgeLabelRu: String = badgeLabelUk
) {
  fun badgeLabel(lang: AppLanguage): String =
    lang.pick(badgeLabelPl, badgeLabelUk, badgeLabelEn, badgeLabelRu)
}

data class StoreSplitAllocation(
  val store: Store,
  val items: List<ShoppingItem>,
  val subtotalPln: Double,
  val savingsPln: Double,
  val promoMatchCount: Int
)

data class MultiStoreSplitPlan(
  val allocations: List<StoreSplitAllocation>,
  val totalSplitCostPln: Double,
  val totalSplitSavingsPln: Double,
  val bestSingleStore: Store?,
  val bestSingleStoreCostPln: Double,
  val extraSavingsVsSingleStorePln: Double,
  /** The whole list in its original order: active items carry the store the plan picked, checked ones are untouched. */
  val reassignedItems: List<ShoppingItem>
)

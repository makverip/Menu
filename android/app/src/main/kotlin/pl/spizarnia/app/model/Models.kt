package pl.spizarnia.app.model

import kotlinx.serialization.Serializable

enum class AppLanguage(val code: String, val displayName: String) {
  PL("pl", "Polski"),
  UK("uk", "Українська");

  companion object {
    fun fromCode(code: String?): AppLanguage =
      entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: UK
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
  val smartStep: Double
) {
  GRAM("g", UnitGroup.MASS, 1.0, "g", "г", 50.0),
  KILOGRAM("kg", UnitGroup.MASS, 1000.0, "kg", "кг", 0.5),
  MILLILITER("ml", UnitGroup.VOLUME, 1.0, "ml", "мл", 100.0),
  LITER("l", UnitGroup.VOLUME, 1000.0, "l", "л", 0.5),
  PCS("pcs", UnitGroup.COUNT, 1.0, "szt.", "шт", 1.0),
  TBSP("tbsp", UnitGroup.VOLUME, 15.0, "łyżka", "ст. л.", 1.0),
  TSP("tsp", UnitGroup.VOLUME, 5.0, "łyżeczka", "ч. л.", 1.0),
  PACK("pack", UnitGroup.PACK, 1.0, "opak.", "уп", 1.0);

  fun label(lang: AppLanguage): String = if (lang == AppLanguage.PL) labelPl else labelUk

  companion object {
    fun fromAny(raw: String?): UnitCode {
      val clean = raw?.trim()?.lowercase().orEmpty()
      return when (clean) {
        "g", "г", "гр" -> GRAM
        "kg", "кг" -> KILOGRAM
        "ml", "мл" -> MILLILITER
        "l", "л" -> LITER
        "pcs", "szt", "szt.", "шт", "шт." -> PCS
        "tbsp", "łyżka", "łyżki", "ст.л.", "ст. л.", "ст.л" -> TBSP
        "tsp", "łyżeczka", "ч.л.", "ч. л.", "ч.л" -> TSP
        "pack", "opak", "opak.", "уп", "уп." -> PACK
        else -> PCS
      }
    }
  }
}

enum class AisleCategory(
  val id: String,
  val orderIndex: Int,
  val titlePl: String,
  val titleUk: String
) {
  VEG_FRUIT("veg_fruit", 1, "Warzywa i owoce", "Овочі та фрукти"),
  MEAT_FISH("meat_fish", 2, "Mięso i ryby", "М'ясо та риба"),
  DAIRY_EGGS("dairy_eggs", 3, "Nabiał i jajka", "Молочне та яйця"),
  GRAINS_BAKERY("grains_bakery", 4, "Kasze, makarony i mąka", "Крупи та борошно"),
  PANTRY_SPICES("pantry_spices", 5, "Spiżarnia, oleje i sosy", "Бакалія та соуси"),
  DRINKS("drinks", 6, "Napoje", "Напої");

  fun title(lang: AppLanguage): String = if (lang == AppLanguage.PL) titlePl else titleUk

  companion object {
    fun fromId(id: String?): AisleCategory =
      entries.firstOrNull { it.id == id } ?: PANTRY_SPICES
  }
}

enum class RecipeCategory(
  val id: String,
  val titlePl: String,
  val titleUk: String
) {
  ALL("all", "Wszystkie", "Усі"),
  BREAKFAST("breakfast", "Śniadanie", "Сніданок"),
  SOUP("soup", "Zupa", "Суп"),
  LUNCH_DINNER("lunch", "Obiad", "Обід"),
  SNACK("snack", "Sałatka / Przekąska", "Салат / Перекус");

  fun title(lang: AppLanguage): String = if (lang == AppLanguage.PL) titlePl else titleUk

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
  val shortUk: String = titleUk
) {
  ALL("all", "Wszystkie kuchnie", "Усі кухні", "Wszystkie", "Усі"),
  UKRAINIAN("ukrainian", "Ukraińska", "Українська"),
  POLISH("polish", "Polska", "Польська"),
  ITALIAN("italian", "Włoska", "Італійська"),
  ASIAN("asian", "Azjatycka", "Азійська"),
  MEXICAN("mexican", "Meksykańska", "Мексиканська"),
  MEDITERRANEAN("mediterranean", "Śródziemnomorska", "Середземноморська", "Śródziemn.", "Середземн."),
  GEORGIAN("georgian", "Gruzińska i wschodnia", "Грузинська та східна", "Gruzińska", "Грузинська"),
  HOME_CLASSIC("home_classic", "Domowa klasyka", "Домашня класика", "Klasyka", "Класика");

  fun title(lang: AppLanguage): String = if (lang == AppLanguage.PL) titlePl else titleUk
  fun shortTitle(lang: AppLanguage): String = if (lang == AppLanguage.PL) shortPl else shortUk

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
  val chipUk: String
) {
  ANY("any", "Dowolny czas", "Будь-який час", "Dowolny", "Будь-який"),
  UNDER_15("u15", "Do 15 min", "До 15 хв", "≤ 15 min", "≤ 15 хв"),
  UNDER_30("u30", "Do 30 min", "До 30 хв", "≤ 30 min", "≤ 30 хв"),
  UNDER_45("u45", "Do 45 min", "До 45 хв", "≤ 45 min", "≤ 45 хв"),
  OVER_45("o45", "Powyżej 45 min", "Понад 45 хв", "45+ min", "45+ хв");

  fun title(lang: AppLanguage): String = if (lang == AppLanguage.PL) titlePl else titleUk
  fun chipLabel(lang: AppLanguage): String = if (lang == AppLanguage.PL) chipPl else chipUk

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
  val titleUk: String
) {
  PANTRY_BEST("pantry", "Według składników w domu i promocji", "За продуктами вдома та знижками"),
  FASTEST("fastest", "Najszybsze najpierw", "Найшвидші спочатку"),
  MAX_SAVINGS("savings", "Największa oszczędność na promocjach", "Найбільша вигода за акціями");

  fun title(lang: AppLanguage): String = if (lang == AppLanguage.PL) titlePl else titleUk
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
  val referencePackPricePln: Double = 5.99
) {
  fun name(lang: AppLanguage): String = if (lang == AppLanguage.PL) namePl else nameUk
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
  val updatedAt: Long = System.currentTimeMillis()
) {
  val unit: UnitCode get() = UnitCode.fromAny(unitCode)
  val aisle: AisleCategory get() = AisleCategory.fromId(aisleId)
  fun displayName(lang: AppLanguage): String =
    if (lang == AppLanguage.PL) namePl.ifBlank { nameUk } else nameUk.ifBlank { namePl }
}

@Serializable
data class RecipeIngredient(
  val ingredientId: String?,
  val namePl: String,
  val nameUk: String,
  val quantity: Double,
  val unitCode: String
) {
  val unit: UnitCode get() = UnitCode.fromAny(unitCode)
  fun displayName(lang: AppLanguage): String =
    if (lang == AppLanguage.PL) namePl.ifBlank { nameUk } else nameUk.ifBlank { namePl }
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
  val cuisineId: String = RecipeCuisine.HOME_CLASSIC.id
) {
  val category: RecipeCategory get() = RecipeCategory.fromId(categoryId)
  val cuisine: RecipeCuisine get() = RecipeCuisine.fromId(cuisineId)
  fun title(lang: AppLanguage): String =
    if (lang == AppLanguage.PL) titlePl.ifBlank { titleUk } else titleUk.ifBlank { titlePl }
  fun steps(lang: AppLanguage): List<String> =
    if (lang == AppLanguage.PL) stepsPl.ifEmpty { stepsUk } else stepsUk.ifEmpty { stepsPl }
}

data class Store(
  val id: String,
  val name: String,
  val subtitlePl: String,
  val subtitleUk: String
) {
  fun subtitle(lang: AppLanguage): String = if (lang == AppLanguage.PL) subtitlePl else subtitleUk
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
  val imageUrl: String = ""
) {
  val packUnit: UnitCode get() = UnitCode.fromAny(packUnitCode)
  /** False for leaflet deals Blix lists without a price (e.g. "1+1 gratis"); the price is only in the leaflet. */
  val hasPrice: Boolean get() = promoPrice > 0.0
  val savingsAmount: Double get() = (regularPrice - promoPrice).coerceAtLeast(0.0)
  fun productTitle(lang: AppLanguage): String =
    if (lang == AppLanguage.PL) productTitlePl.ifBlank { productTitleUk } else productTitleUk.ifBlank { productTitlePl }
}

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
  val updatedAt: Long = System.currentTimeMillis()
) {
  val unit: UnitCode get() = UnitCode.fromAny(unitCode)
  val buyPackUnit: UnitCode get() = UnitCode.fromAny(buyPackUnitCode)
  val aisle: AisleCategory get() = AisleCategory.fromId(aisleId)
  fun displayName(lang: AppLanguage): String =
    if (lang == AppLanguage.PL) namePl.ifBlank { nameUk } else nameUk.ifBlank { namePl }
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
  fun title(lang: AppLanguage): String =
    if (lang == AppLanguage.PL) titlePl.ifBlank { titleUk } else titleUk.ifBlank { titlePl }
}

data class StarterPack(
  val id: String,
  val titlePl: String,
  val titleUk: String,
  val subtitlePl: String,
  val subtitleUk: String,
  val items: List<StarterPackEntry>
) {
  fun title(lang: AppLanguage): String = if (lang == AppLanguage.PL) titlePl else titleUk
  fun subtitle(lang: AppLanguage): String = if (lang == AppLanguage.PL) subtitlePl else subtitleUk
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

data class IngredientEval(
  val recipeIngredient: RecipeIngredient,
  val neededQty: Double,
  val pantryItem: PantryItem?,
  val haveQty: Double,
  val haveUnit: UnitCode,
  val missingQty: Double,
  val willRemainQty: Double,
  val status: IngredientStatus,
  val bestPromo: StorePromo?
)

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

data class StoreBasketSummary(
  val store: Store,
  val promoMatchesCount: Int,
  val estimatedPromoCost: Double,
  val estimatedSavings: Double
)

data class ShoppingBasketEstimate(
  val estimatedTotalPln: Double,
  val estimatedSavingsPln: Double
)

package pl.spizarnia.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import android.database.sqlite.SQLiteException
import android.graphics.Bitmap
import android.net.Uri
import pl.spizarnia.app.data.CanonicalPhotoCatalog
import pl.spizarnia.app.data.CloudFamilyPayload
import pl.spizarnia.app.data.CloudSyncClient
import pl.spizarnia.app.data.CommunityClient
import pl.spizarnia.app.data.ContentPackSync
import pl.spizarnia.app.data.EanProductResult
import pl.spizarnia.app.data.FamilyCode
import pl.spizarnia.app.data.FamilyCodeKeeper
import pl.spizarnia.app.data.FamilyCopy
import pl.spizarnia.app.data.FamilyDocSync
import pl.spizarnia.app.data.FamilyMainDoc
import pl.spizarnia.app.data.FamilyMerge
import pl.spizarnia.app.data.FamilyNotFoundException
import pl.spizarnia.app.data.FamilyRemote
import pl.spizarnia.app.data.FamilySyncHttpException
import pl.spizarnia.app.data.FamilySyncStore
import pl.spizarnia.app.data.LiveCatalogSync
import pl.spizarnia.app.data.keepingUnread
import pl.spizarnia.app.data.OpenFoodFactsRepository
import pl.spizarnia.app.data.RecipeSubmission
import pl.spizarnia.app.data.RecipeSubmissionStore
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.data.SpizarniaDatabase
import pl.spizarnia.app.domain.ScannedProduct
import pl.spizarnia.app.ui.components.PhotoCredits
import pl.spizarnia.app.domain.CheckupAnswer
import pl.spizarnia.app.domain.CheckupItem
import pl.spizarnia.app.domain.CookingSessionAge
import pl.spizarnia.app.domain.CookingSessionState
import pl.spizarnia.app.domain.CookingTimers
import pl.spizarnia.app.domain.CustomRecipeBuilder
import pl.spizarnia.app.domain.PrepAheadPlan
import pl.spizarnia.app.domain.PrepReminders
import pl.spizarnia.app.domain.StepView
import pl.spizarnia.app.timers.TimerAlarmScheduler
import pl.spizarnia.app.timers.TimerNotifications
import pl.spizarnia.app.timers.TimerRuntime
import pl.spizarnia.app.domain.CustomRecipeDraft
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.domain.ListUndo
import pl.spizarnia.app.domain.LoyaltyCards
import pl.spizarnia.app.domain.LearnedReceiptMapping
import pl.spizarnia.app.domain.MealSlot
import pl.spizarnia.app.domain.PantryCheckup
import pl.spizarnia.app.domain.DishNeeds
import pl.spizarnia.app.domain.PantryIndex
import pl.spizarnia.app.domain.ParsedPolishReceipt
import pl.spizarnia.app.domain.PolishReceiptParser
import pl.spizarnia.app.domain.ProductSearchEngine
import pl.spizarnia.app.domain.ReceiptParts
import pl.spizarnia.app.domain.RecognizedReceiptLine
import pl.spizarnia.app.domain.RecipeBrowse
import pl.spizarnia.app.domain.RecipeDiet
import pl.spizarnia.app.domain.RecipeQuery
import pl.spizarnia.app.domain.PromoAlertPicker
import pl.spizarnia.app.domain.UsageStats
import pl.spizarnia.app.reminders.DEFAULT_REMINDER_HOUR
import pl.spizarnia.app.reminders.PantryReminderScheduler
import pl.spizarnia.app.reminders.PromoAlertScheduler
import pl.spizarnia.app.domain.RecipeSubmissionRules
import pl.spizarnia.app.domain.RecipeVariants
import pl.spizarnia.app.domain.WeekOffers
import pl.spizarnia.app.model.*
import pl.spizarnia.app.scanner.LiteRtProduceClassifier
import pl.spizarnia.app.scanner.OfflineBarcodeScanner
import pl.spizarnia.app.scanner.OfflineReceiptOcrEngine
import pl.spizarnia.app.scanner.ReceiptFiles
import pl.spizarnia.app.scanner.ProduceClassificationResult
import pl.spizarnia.app.ui.i18n.stringsFor

private const val KEY_PROMO_FEED_FORMAT = "promo_feed_format"
private const val PROMO_REFRESH_INTERVAL_MS = 3L * 60 * 60 * 1000
private const val KEY_SWITCHES_MARK = "promo_switches_mark"
/** How often an app left open asks whether a chain was switched off; opening it always asks. */
private const val SWITCHES_CHECK_INTERVAL_MS = 4L * 60 * 1000
private const val KEY_SHARES_BARCODE_NAMES = "shares_barcode_names"
private const val KEY_DISH_NEEDS = "shopping_dish_needs"
private const val KEY_MULTI_STORE_SPLIT = "multi_store_split_enabled"
private const val KEY_SPLIT_ALLOWED_STORES = "split_allowed_stores"
private const val KEY_STORES_WITHOUT_CARD = "stores_without_loyalty_card"

/** Longest wait for one picture of a receipt. */
private const val RECEIPT_PICTURE_TIMEOUT_MS = 25_000L

/** How often an open app asks the server for the family's changes. */
private const val FAMILY_POLL_INTERVAL_MS = 60_000L
/** How often an open app asks whether the moderator decided on recipes offered for everyone. */
private const val SUBMISSION_CHECK_INTERVAL_MS = 30 * 60_000L

/** This many failed rounds in a row (they run once a minute) are worth a word to the user. */
private const val FAMILY_FAILURES_TO_TELL = 3

/** Ids of recipes people write themselves (see saveCustomRecipe). */
private const val CUSTOM_RECIPE_PREFIX = "custom-"

/** Folder under files/ for dish photos taken or picked in the recipe editor. */
private const val RECIPE_PHOTO_DIR = "recipe_photos"

/** Long enough to skip the keystrokes of a fast typist, short enough to feel instant. */
private const val CATALOG_SEARCH_DEBOUNCE_MS = 140L

/** How long the search text has to rest before missing photos are looked up over the network. */
private const val CATALOG_PHOTO_PAUSE_MS = 1200L
private const val CATALOG_MIN_QUERY_LENGTH = 2
private const val CATALOG_BROWSE_PROMO_LIMIT = 24
private const val CATALOG_BROWSE_STAPLE_LIMIT = 24
/** A full two-column grid of tiles, so every visible row gets its real photo in one round trip. */
private const val CATALOG_IMAGE_PREFETCH = 24

enum class AppTab {
  COOK,
  PANTRY,
  SHOPPING,
  PROMOS
}

enum class RecipeSegment {
  READY_NOW,
  ALMOST,
  ALL
}

enum class ScannerMode {
  RECEIPT,
  BARCODE,
  PHOTO_PRODUCE
}

/** One card of the Promocje tab: a leaflet box, told by [promo] and made of the products in [variants]. */
data class PromoWithUsage(
  val promo: StorePromo,
  val recipeUsageCount: Int,
  val isInShoppingList: Boolean,
  val variants: List<StorePromo> = listOf(promo),
  /** Every offer of the feed this card stands for, repeats of one product included. */
  val rowIds: List<String> = variants.map { it.id }
) {
  /** The lowest price in the box, when its products cost differently. */
  val fromPrice: Double?
    get() = variants.filter { it.hasPrice }.map { it.promoPrice }.distinct().takeIf { it.size > 1 }?.min()
}

data class SnackbarMessage(
  val text: String,
  val actionLabel: String? = null,
  val onAction: (() -> Unit)? = null,
  /** Unique per message, so a second "Повернути" right after the first restarts the countdown. */
  val id: Long = System.nanoTime()
)

data class SuggestionDraft(val recipeId: String?, val text: String)

data class KitchenUiState(
  val isLoaded: Boolean = false,
  val showOnboarding: Boolean = false,
  val activeTab: AppTab = AppTab.COOK,

  // Second-level navigation from 06_screen_map + Offline Scanner
  val openedRecipeId: String? = null,
  val openedRecipeServings: Int = 2,
  val isCookingStepsOpen: Boolean = false,
  val isProfileOpen: Boolean = false,
  val isInStoreModeOpen: Boolean = false,
  val promoForDishesSheet: PromoWithUsage? = null,
  val activeScannerMode: ScannerMode? = null,
  val isScannerBusy: Boolean = false,
  /** Which of the chosen receipt files is being read, and how many there are; 0 of 0 when it is just one. */
  val scannerStep: Int = 0,
  val scannerSteps: Int = 0,
  val parsedReceipt: ParsedPolishReceipt? = null,
  /** More pictures are being taken for [parsedReceipt]: the camera is open, its list waits. */
  val isAddingToReceipt: Boolean = false,
  val scannedBarcodeCode: String? = null,
  val scannedBarcodeProduct: EanProductResult? = null,
  val scannedBarcodeHint: OpenFoodFactsRepository.ManufacturerHint? = null,
  val produceClassification: ProduceClassificationResult? = null,
  val barcodeAppendsToReceipt: Boolean = false,

  val language: AppLanguage = AppLanguage.UK,
  val stores: List<Store> = SeedCatalog.stores,
  val selectedStoreId: String = "lidl",
  /** The shop whose offers are being looked at, when it is not the user's own one. */
  val promoStoreId: String? = null,
  /** What was written to the moderator and not sent, with the dish it is about. */
  val suggestionDraft: SuggestionDraft? = null,
  val pantry: List<PantryItem> = emptyList(),
  val recipes: List<Recipe> = emptyList(),
  val promos: List<StorePromo> = emptyList(),
  val shoppingList: List<ShoppingItem> = emptyList(),
  /** Which dish asked for how much of the list's rows. */
  val dishNeeds: DishNeeds = DishNeeds(),
  val history: List<CookHistoryEntry> = emptyList(),

  // Derived fast-access UI lists
  val evaluations: List<RecipeEvaluation> = emptyList(),
  val filteredEvaluations: List<RecipeEvaluation> = emptyList(),
  val totalReadyCount: Int = 0,
  val readyCount: Int = 0,
  val almostCount: Int = 0,
  val allCount: Int = 0,
  val lowStockItems: List<PantryItem> = emptyList(),
  /** Pantry products that have lain long enough to ask "is it finished?" about, most pressing first. */
  val checkupItems: List<CheckupItem> = emptyList(),
  /** How fast this household used products up (answers to "is it finished?"), shared in the family. */
  val usageLog: List<UsageObservation> = emptyList(),
  val basketEstimate: ShoppingBasketEstimate = ShoppingBasketEstimate(0.0, 0.0),
  val sortedStorePromos: List<PromoWithUsage> = emptyList(),
  val storeBasketSummaries: List<StoreBasketSummary> = emptyList(),

  // Full-screen delivery-style product catalog
  val activeCatalogTarget: CatalogTarget? = null,
  val catalogQuery: String = "",
  val catalogStoreFilter: String? = null,
  val catalogOnlyPromos: Boolean = false,
  val catalogSelectedAisle: AisleCategory? = null,
  val catalogResults: List<CatalogItemVariant> = emptyList(),
  val isSearchingCatalog: Boolean = false,
  /** Products the user typed themselves before, offered again at the top of the catalog. */
  val customProducts: List<CatalogItemVariant> = emptyList(),

  // Multi-store split shopping
  val isMultiStoreSplitEnabled: Boolean = false,
  val splitAllowedStoreIds: Set<String> = setOf("biedronka", "lidl", "kaufland"),
  /** null = the "all stores" tab; otherwise the store whose basket is shown. */
  val activeShoppingStoreTab: String? = null,
  val multiStorePlan: MultiStoreSplitPlan? = null,

  // Filters & Sorting
  val recipeSearch: String = "",
  val recipeSegment: RecipeSegment = RecipeSegment.READY_NOW,
  val hasUserPickedSegment: Boolean = false,
  val selectedCuisines: Set<RecipeCuisine> = emptySet(),
  val selectedTimeFilter: RecipeTimeFilter = RecipeTimeFilter.ANY,
  /** A RecipeVocab course, or null. */
  val selectedCourse: String? = null,
  /** A RecipeVocab meal time, or null. */
  val selectedMealTime: String? = null,
  /** Tags the dish must all have (derived diet tags included). */
  val selectedTags: Set<String> = emptySet(),
  /** The meal the local time of day calls for (a RecipeVocab meal time), or null at night. */
  val currentMealSlot: String? = null,
  /** Courses, in vocabulary order, that at least one recipe has: no chip that always gives 0 dishes. */
  val availableCourses: List<String> = emptyList(),
  /** Tags that at least one recipe has (derived diet tags included). */
  val availableTags: Set<String> = emptySet(),
  /** How many dishes at the head of [filteredEvaluations] fit [currentMealSlot]; 0 = no hint. */
  val leadingSlotMatches: Int = 0,
  val recipeSortOrder: RecipeSortOrder = RecipeSortOrder.PANTRY_BEST,
  val pantryQuery: String = "",

  // Cooking mode: the single active session (owned by CookingSessionStore, mirrored here).
  val cookingSession: CookingSessionState? = null,
  /** The notification permission was explained and asked for once; the app never asks again by itself. */
  val notificationsAsked: Boolean = false,
  /** The "allow alarms and reminders" hint was dismissed or followed (shown once per install). */
  val exactAlarmHintDone: Boolean = false,

  // Settings & Sync
  val keepScreenOn: Boolean = true,
  /** "Prepare ahead" reminders asked for: recipe id → moment. Past ones may still be in here. */
  val prepReminders: Map<String, Long> = emptyMap(),
  /** "Nie wygaszaj ekranu podczas gotowania": keeps the screen on while the cooking mode is open. */
  val keepScreenOnCooking: Boolean = true,
  /** Show the "check the pantry" card and questions. */
  val remindersInApp: Boolean = true,
  val remindersPush: Boolean = false,
  val remindersHour: Int = DEFAULT_REMINDER_HOUR,
  val promoAlertsPush: Boolean = false,
  val promoAlertsHour: Int = PromoAlertPicker.DEFAULT_HOUR,
  val promoAlertStoreIds: Set<String> = emptySet(),
  /** People the household's usage times are scaled for (the table is written for two). */
  val householdSize: Int = PantryCheckup.BASELINE_HOUSEHOLD,
  val isCheckupOpen: Boolean = false,
  val familyCode: String = "",
  val isSyncingPromos: Boolean = false,
  /** Stores whose loyalty card the household does not have; their card prices are not counted. */
  val storesWithoutCard: Set<String> = emptySet(),
  /** How the server's last answer says each chain was read. */
  val promoStores: Map<String, StoreFeed> = emptyMap(),
  val isSyncingFamily: Boolean = false,
  /** This phone's changes have not been reaching the family for a while. */
  val isFamilyOutOfSync: Boolean = false,
  /** The user agreed that names typed for unknown barcodes are sent, to be shown to others. */
  val sharesBarcodeNames: Boolean = false,
  /** Custom recipes offered for everyone, by recipe id. */
  val recipeSubmissions: Map<String, RecipeSubmission> = emptyMap(),
  val isSubmittingRecipe: Boolean = false
) {
  val selectedStore: Store
    get() = stores.firstOrNull { it.id == selectedStoreId } ?: stores.first()

  val shownPromoStoreId: String
    get() = promoStoreId ?: selectedStoreId

  val shownPromoStore: Store
    get() = stores.firstOrNull { it.id == shownPromoStoreId } ?: selectedStore

  val shownStorePromos: List<StorePromo>
    get() = WeekOffers.of(promos).forStore(shownPromoStoreId).all

  /** The shops the offers are shown for: all but those switched off on the server. */
  val promoShops: List<Store>
    get() = stores.filter { promoStores[it.id]?.status != StoreFeedStatus.OFF }

  val selectedStorePromos: List<StorePromo>
    get() = WeekOffers.of(promos).forStore(selectedStoreId).all

  val uncheckedShoppingCount: Int
    get() = shoppingList.count { !it.isChecked }

  /** What is still to buy costs this much: split between shops or in one, the same on every screen. */
  val shoppingTotalPln: Double
    get() = if (isMultiStoreSplitEnabled) multiStorePlan?.totalSplitCostPln ?: 0.0 else basketEstimate.estimatedTotalPln

  val checkedShoppingCount: Int
    get() = shoppingList.count { it.isChecked }

  val openedRecipe: Recipe?
    get() = openedRecipeId?.let { id -> recipes.firstOrNull { it.id == id } }

  /**
   * Dish types worth a chip. "Breakfast" is also a meal of the day, and that filter finds more, so
   * the same word is not offered twice.
   */
  val courseChoices: List<String>
    get() = availableCourses.filter { it != "breakfast" || selectedCourse == it }

  /** The dish of the active cooking session, if it still exists. */
  val cookingRecipe: Recipe?
    get() = cookingSession?.let { s -> recipes.firstOrNull { it.id == s.recipeId } }

  /** Items shown on the shopping screen once a specific store tab is selected in split mode. */
  val shoppingItemsForActiveTab: List<ShoppingItem>
    get() {
      val tab = activeShoppingStoreTab ?: return shoppingList
      val plan = multiStorePlan ?: return shoppingList.filter { it.assignedStoreId == tab }
      return plan.reassignedItems.filter { it.assignedStoreId == tab }
    }

  /** The list [activeCatalogTarget] is filling, used by the catalog's `− N +` counters. */
  private fun catalogCurrentAmount(variant: CatalogItemVariant): Pair<Double, UnitCode>? =
    when (activeCatalogTarget) {
      CatalogTarget.SHOPPING -> findCatalogShoppingMatch(variant)?.let { it.neededQty to it.unit }
      CatalogTarget.PANTRY -> findCatalogPantryMatch(variant)?.let { it.quantity to it.unit }
      null -> null
    }

  fun findCatalogShoppingMatch(variant: CatalogItemVariant): ShoppingItem? {
    // Of several rows of one product, the one counted in the units of the variant's pack.
    fun List<ShoppingItem>.inPackUnits() = firstOrNull { it.unit.group == variant.packUnit.group } ?: firstOrNull()
    val toBuy = shoppingList.filter { !it.isChecked }
    val promoId = variant.promo?.id
    if (promoId != null) return toBuy.filter { it.attachedPromoId == promoId }.inPackUnits()
    if (variant.sourceKind == CatalogSourceKind.BRANDED_PRODUCT ||
      variant.sourceKind == CatalogSourceKind.USER_CUSTOM
    ) {
      val target = KitchenEngine.cleanToken(variant.namePl)
      return toBuy.filter { KitchenEngine.cleanToken(it.namePl) == target }.inPackUnits()
    }
    val match = KitchenEngine.findActiveShoppingMatch(
      shopping = shoppingList,
      ingredientId = variant.ingredientId,
      namePl = variant.namePl,
      nameUk = variant.nameUk
    ) ?: return null
    if (match.unit.group == variant.packUnit.group) return match
    val name = KitchenEngine.cleanToken(match.namePl)
    return toBuy.filter {
      it.unit.group == variant.packUnit.group &&
        if (match.ingredientId.isNullOrBlank()) KitchenEngine.cleanToken(it.namePl) == name else it.ingredientId == match.ingredientId
    }.inPackUnits() ?: match
  }

  /** The product's row in the pantry; of several, the one counted in the units of the variant's pack. */
  fun findCatalogPantryMatch(variant: CatalogItemVariant): PantryItem? {
    val match = KitchenEngine.findPantryMatch(
      pantry = pantry,
      ingredientId = variant.ingredientId,
      namePl = variant.namePl,
      nameUk = variant.nameUk
    ) ?: return null
    if (match.unit.group == variant.packUnit.group || match.ingredientId.isNullOrBlank()) return match
    return pantry.firstOrNull { it.ingredientId == match.ingredientId && it.unit.group == variant.packUnit.group } ?: match
  }

  /** Whole packs of [variant] already in the target list; 0 when it is not there yet. */
  fun catalogPackCount(variant: CatalogItemVariant): Int {
    val (qty, unit) = catalogCurrentAmount(variant) ?: return 0
    if (qty <= 0.0) return 0
    val packBase = variant.packQty * variant.packUnit.factorToBase
    if (packBase <= 0.0 || unit.group != variant.packUnit.group) return 1
    val packs = qty * unit.factorToBase / packBase
    // A part of a pack counts too: 300 g and a new kilo are two, so every "+" shows.
    return ceil(packs - 0.01).toInt().coerceAtLeast(1)
  }

  /** Exact amount in the target list, for the counter's "tap the number" dialog. */
  fun catalogExactAmount(variant: CatalogItemVariant): Pair<Double, UnitCode>? =
    catalogCurrentAmount(variant)

  val activeRecipeFilterCount: Int
    get() = selectedCuisines.size +
      (if (selectedTimeFilter != RecipeTimeFilter.ANY) 1 else 0) +
      (if (selectedCourse != null) 1 else 0) +
      (if (selectedMealTime != null) 1 else 0) +
      selectedTags.size +
      (if (recipeSortOrder != RecipeSortOrder.PANTRY_BEST) 1 else 0)
}

/** What the recipe editor asks to do with the dish photo. */
sealed interface RecipePhotoChange {
  data object Keep : RecipePhotoChange
  data object Remove : RecipePhotoChange
  data class Replace(val bitmap: Bitmap) : RecipePhotoChange
}

/** The shopping list with one more pack of [variant], on top of what is already asked for. */
internal fun KitchenUiState.shoppingPlusPack(variant: CatalogItemVariant): List<ShoppingItem> {
  // An amount in other units ("3 pieces") keeps its own row, as in the pantry.
  val existing = findCatalogShoppingMatch(variant)?.takeIf { it.unit.group == variant.packUnit.group }
  val unit = existing?.unit ?: variant.packUnit
  val pack = variant.packQty * variant.packUnit.factorToBase / unit.factorToBase
  val qty = KitchenEngine.roundQty((existing?.neededQty ?: 0.0) + pack)
  var updated = catalogShoppingItem(variant, existing).copy(
    neededQty = qty,
    unitCode = unit.id,
    buyPackQty = qty,
    buyPackUnitCode = unit.id
  )
  // A generic catalog row is the one kind that should still hunt for the best current deal.
  if (variant.sourceKind == CatalogSourceKind.CANONICAL_GENERIC) {
    updated = KitchenEngine.attachPromoAndPackSize(updated, selectedStorePromos, SeedCatalog.ingredients)
  }
  return if (existing == null) shoppingList + updated
  else shoppingList.map { if (it.id == existing.id) updated else it }
}

/**
 * The shopping row a catalog variant becomes. A deal the user picked by hand pins its own store,
 * so adding a Biedronka promo and then a Lidl one keeps both — the optimizer leaves them alone.
 */
private fun catalogShoppingItem(
  variant: CatalogItemVariant,
  existing: ShoppingItem?
): ShoppingItem {
  val promo = variant.promo
  // More of plain "flour" on a row that is a chosen leaflet offer: the choice stays.
  if (promo == null && existing?.attachedPromoId != null && existing.isStoreLocked &&
    variant.sourceKind == CatalogSourceKind.CANONICAL_GENERIC
  ) {
    return existing.copy(isChecked = false, updatedAt = System.currentTimeMillis())
  }
  val base = existing ?: ShoppingItem(
    id = "shop-${UUID.randomUUID()}",
    ingredientId = variant.ingredientId,
    namePl = variant.namePl,
    nameUk = variant.nameUk.ifBlank { variant.namePl },
    neededQty = variant.packQty,
    unitCode = variant.packUnit.id,
    aisleId = variant.aisle.id,
    nameEn = variant.nameEn,
    nameRu = variant.nameRu
  )
  return base.copy(
    ingredientId = variant.ingredientId ?: base.ingredientId,
    namePl = variant.namePl,
    nameUk = variant.nameUk.ifBlank { variant.namePl },
    aisleId = variant.aisle.id,
    isChecked = false,
    updatedAt = System.currentTimeMillis(),
    attachedPromoId = promo?.id,
    assignedStoreId = promo?.storeId ?: base.assignedStoreId,
    isStoreLocked = if (promo != null) true else base.isStoreLocked,
    imageUrl = OfferPictures.lastingInstead(variant.imageUrl, before = base.imageUrl),
    nameEn = variant.nameEn.ifBlank { base.nameEn },
    nameRu = variant.nameRu.ifBlank { base.nameRu }
  )
}

class KitchenViewModel(application: Application) : AndroidViewModel(application) {

  private val db = SpizarniaDatabase.shared(application)

  /** The cooking session's one owner, shared with the timer notifications, alarms and service. */
  private val cookingStore = TimerRuntime.store(application)

  /** A notification asked to open something before the state was loaded. */
  private var pendingLaunch: LaunchRequest? = null
  private val cloudClient = CloudSyncClient()
  private val liveCatalog = LiveCatalogSync()
  private val offRepo = OpenFoodFactsRepository(application, db)
  private val contentPack = ContentPackSync(application, db)
  private val community = CommunityClient()
  val barcodeScanner = OfflineBarcodeScanner()
  private val receiptOcr = OfflineReceiptOcrEngine()
  private var receiptJob: Job? = null
  private var productJob: Job? = null

  /** The text of every picture on the receipt under review: a row on two of them is bought once. */
  private val receiptTexts = ArrayList<String>()
  private val produceClassifier = LiteRtProduceClassifier(application)

  private val _uiState = MutableStateFlow(KitchenUiState())
  val uiState: StateFlow<KitchenUiState> = _uiState.asStateFlow()

  private val _snackbarEvents = MutableSharedFlow<SnackbarMessage>(extraBufferCapacity = 4)
  val snackbarEvents: SharedFlow<SnackbarMessage> = _snackbarEvents.asSharedFlow()

  private var cloudPushJob: Job? = null
  private var familyPollJob: Job? = null
  private val familySync = FamilySyncStore(db)
  private val submissionStore = RecipeSubmissionStore(db)
  private var lastSubmissionCheckAt = 0L

  /** One family sync round at a time: polls, pushes and joins never interleave. */
  private val familySyncMutex = Mutex()
  private var familySyncFailures = 0

  /**
   * Asks for a fresh pass over the dishes: each of them against the pantry and the week's offers.
   * Conflated: a burst of taps collapses into one recomputation of the newest state, and the taps
   * themselves are already visible because [updateState] writes `_uiState` synchronously.
   */
  private val derivedTrigger = MutableSharedFlow<Unit>(
    replay = 1,
    onBufferOverflow = BufferOverflow.DROP_OLDEST
  )

  /** The local date and time; tests swap it to pin the meal slot and the season. */
  internal var clock: () -> LocalDateTime = { LocalDateTime.now() }

  /** The month the lists were last sorted for (the season bonus), so a new month triggers a re-sort. */
  private var lastSortMonth: Int = clock().monthValue

  /** The offers as the server gave them. [KitchenUiState.promos] is this as it stands today. */
  @Volatile
  private var promoFeed: List<StorePromo> = emptyList()

  /** The day [KitchenUiState.promos] was worked out for: labels roll over and offers end at midnight. */
  @Volatile
  private var offersDay: LocalDate = LiveCatalogSync.today()

  /** Serializes database writes so a slow persist can never overwrite a newer state. */
  private val persistMutex = Mutex()
  private val catalogById = SeedCatalog.ingredients.associateBy { it.id }

  init {
    viewModelScope.launch(Dispatchers.Default) {
      derivedTrigger.collectLatest { recomputeAndMergeDerived() }
    }

    viewModelScope.launch {
      val initial = withContext(Dispatchers.IO) {
        val storeId = db.getSetting(SpizarniaDatabase.KEY_SELECTED_STORE, "lidl")
        val lang = AppLanguage.fromCode(db.getSetting(SpizarniaDatabase.KEY_LANGUAGE, "uk"))
        val keepAwake = db.getSetting(SpizarniaDatabase.KEY_KEEP_SCREEN_ON, "true") == "true"
        val remindersInApp = db.getSetting(SpizarniaDatabase.KEY_REMINDERS_IN_APP, "true") == "true"
        val remindersPush = db.getSetting(SpizarniaDatabase.KEY_REMINDERS_PUSH, "false") == "true"
        val remindersHour = db.getSetting(SpizarniaDatabase.KEY_REMINDERS_HOUR, "")
          .toIntOrNull()?.coerceIn(0, 23) ?: DEFAULT_REMINDER_HOUR
        val promoAlertsPush = db.getSetting(SpizarniaDatabase.KEY_PROMO_ALERTS_PUSH, "false") == "true"
        val promoAlertsHour = db.getSetting(SpizarniaDatabase.KEY_PROMO_ALERTS_HOUR, "")
          .toIntOrNull()?.coerceIn(8, 21) ?: PromoAlertPicker.DEFAULT_HOUR
        val promoAlertStores = PromoAlertPicker.parseIdSet(db.getSetting(SpizarniaDatabase.KEY_PROMO_ALERTS_STORES, ""))
          .ifEmpty { setOf(storeId) }
        val sharesBarcodeNames = db.getSetting(KEY_SHARES_BARCODE_NAMES, "false") == "true"
        val householdSize = db.getSetting(SpizarniaDatabase.KEY_HOUSEHOLD_SIZE, "")
          .toIntOrNull()?.coerceIn(1, 5) ?: PantryCheckup.BASELINE_HOUSEHOLD
        // Family codes are issued by the server. Older builds generated short codes
        // locally; the server no longer accepts those, so drop them (local-only mode).
        val storedCode = FamilyCodeKeeper.load(db)
        val famCode = FamilyCode.normalize(storedCode) ?: ""
        if (famCode != storedCode) runCatching { FamilyCodeKeeper.save(db, famCode) }
        val onboardingDone = db.getSetting(SpizarniaDatabase.KEY_ONBOARDING_DONE, "false") == "true"

        val splitEnabled = db.getSetting(KEY_MULTI_STORE_SPLIT, "false") == "true"
        val splitStores = db.getSetting(KEY_SPLIT_ALLOWED_STORES, "")
          .split(',')
          .map { it.trim() }
          .filter { it.isNotEmpty() }
          .toSet()
          .ifEmpty { SeedCatalog.stores.map { it.id }.toSet() }

        val storesWithoutCard = db.getSetting(KEY_STORES_WITHOUT_CARD, "")
          .split(',').map { it.trim() }.filterTo(HashSet()) { it.isNotEmpty() }
        promoFeed = db.loadPromos()
        offersDay = LiveCatalogSync.today()
        val promos = offersToShow(storesWithoutCard)
        val promoStores = db.loadStoreFeeds().associateBy { it.storeId }
        val pantry = db.loadPantry()
        val usageLog = db.loadUsage()
        val recipes = db.loadRecipes()
        val shopping = KitchenEngine.withoutLookalikeOffers(db.loadShopping(), promos, SeedCatalog.ingredients)
        val prepReminders = PrepReminders.decode(db.getSetting(PrepReminders.KEY, ""))
        // Their alarms are gone after a force stop, a move to a new phone or a permission taken back.
        for ((recipeId, at) in prepReminders) {
          if (at > System.currentTimeMillis()) TimerAlarmScheduler.schedulePrepReminder(getApplication(), recipeId, at)
        }
        val dishNeeds = DishNeeds.decode(db.getSetting(KEY_DISH_NEEDS, ""))
        val history = db.loadHistory()
        val customProducts = db.loadUserCustomProducts()
        val submissions = submissionStore.load().associateBy { it.recipeId }
        val keepAwakeCooking = db.getSetting(SpizarniaDatabase.KEY_KEEP_SCREEN_ON_COOKING, "true") == "true"

        // A cooking session survives process death; drop it if its dish is gone meanwhile or if it
        // has sat idle for a day.
        var cooking = cookingStore.load()
        val loadedAt = System.currentTimeMillis()
        val freshness = cooking?.let { CookingSessionAge.freshness(it, loadedAt) }
        if (cooking != null &&
          (recipes.none { it.id == cooking!!.recipeId } || freshness == CookingSessionAge.Freshness.EXPIRED)
        ) {
          cookingStore.replace(null)
          trySetting(SpizarniaDatabase.KEY_COOKING_MODE_OPEN, "false")
          cooking = null
        } else if (cooking != null && freshness == CookingSessionAge.Freshness.STALE) {
          // Hours with nothing going on: keep the "Continue" banner (the dish can still be finished
          // and deducted), but do not jump into the mode, and drop timers that rang long ago.
          cooking = CookingSessionAge.withoutFinishedTimers(cooking, loadedAt)
          cookingStore.replace(cooking)
          trySetting(SpizarniaDatabase.KEY_COOKING_MODE_OPEN, "false")
        } else {
          // A fresh process: alarms, notifications and the service follow the stored session again.
          cookingStore.resync()
        }
        val notificationsAsked = db.getSetting(SpizarniaDatabase.KEY_NOTIFICATIONS_ASKED, "false") == "true"
        val exactAlarmHintDone = db.getSetting(SpizarniaDatabase.KEY_EXACT_ALARM_HINT_DONE, "false") == "true"
        // The cooking mode was on screen when the process died: open it again on the same page.
        val reopenCooking = cooking != null && onboardingDone &&
          db.getSetting(SpizarniaDatabase.KEY_COOKING_MODE_OPEN, "false") == "true"

        recomputeDerived(
          KitchenUiState(
            cookingSession = cooking,
            notificationsAsked = notificationsAsked,
            exactAlarmHintDone = exactAlarmHintDone,
            keepScreenOnCooking = keepAwakeCooking,
            openedRecipeId = if (reopenCooking) cooking!!.recipeId else null,
            openedRecipeServings = cooking?.servings ?: 2,
            isCookingStepsOpen = reopenCooking,
            isLoaded = true,
            showOnboarding = !onboardingDone && pantry.isEmpty(),
            language = lang,
            selectedStoreId = storeId,
            customProducts = customProducts,
            isMultiStoreSplitEnabled = splitEnabled,
            splitAllowedStoreIds = splitStores,
            storesWithoutCard = storesWithoutCard,
            promoStores = promoStores,
            pantry = pantry,
            usageLog = usageLog,
            recipes = recipes,
            promos = promos,
            shoppingList = shopping,
            dishNeeds = dishNeeds,
            prepReminders = prepReminders,
            history = history,
            keepScreenOn = keepAwake,
            remindersInApp = remindersInApp,
            remindersPush = remindersPush,
            remindersHour = remindersHour,
            promoAlertsPush = promoAlertsPush,
            promoAlertsHour = promoAlertsHour,
            promoAlertStoreIds = promoAlertStores,
            sharesBarcodeNames = sharesBarcodeNames,
            householdSize = householdSize,
            familyCode = famCode,
            recipeSubmissions = submissions
          )
        )
      }
      _uiState.value = initial
      // WorkManager keeps the schedule across restarts; this only repairs it (e.g. after a data clear).
      if (initial.remindersPush) {
        PantryReminderScheduler.apply(getApplication(), true, initial.remindersHour, replace = false)
      }
      if (initial.promoAlertsPush) {
        PromoAlertScheduler.apply(getApplication(), true, initial.promoAlertsHour, replace = false)
      }

      // The session can also change outside the screen (a notification's "Stop" / "+1 min").
      viewModelScope.launch {
        cookingStore.state.collect { session ->
          _uiState.update { if (it.cookingSession == session) it else it.copy(cookingSession = session) }
        }
      }
      pendingLaunch?.let {
        pendingLaunch = null
        applyLaunchRequest(it)
      }

      // The offers and the shared recipes, fetched in the background.
      syncLivePromosAndRecipesSilently()
    }
  }

  /**
   * The server's offers change a few times a day at most, so the launch-time sync reuses the ones
   * fetched in the last few hours. The refresh button always fetches.
   */
  private suspend fun promosNeedRefresh(): Boolean = withContext(Dispatchers.IO) {
    val format = db.getSetting(KEY_PROMO_FEED_FORMAT, "")
    val lastSync = db.getSetting(SpizarniaDatabase.KEY_LAST_PROMO_SYNC, "0").toLongOrNull() ?: 0L
    format != LiveCatalogSync.PROMO_FEED_FORMAT || System.currentTimeMillis() - lastSync > PROMO_REFRESH_INTERVAL_MS
  }

  private fun markPromosSynced() {
    db.setSetting(SpizarniaDatabase.KEY_LAST_PROMO_SYNC, System.currentTimeMillis().toString())
    db.setSetting(KEY_PROMO_FEED_FORMAT, LiveCatalogSync.PROMO_FEED_FORMAT)
  }

  private fun syncLivePromosAndRecipesSilently() {
    viewModelScope.launch {
      refreshPromosIfDue()

      // Signed content pack: recipe / photo changes and community barcodes
      if (contentPack.sync() is ContentPackSync.Result.Applied) {
        PhotoCredits.invalidate()
        val packRecipes = withContext(Dispatchers.IO) { db.loadRecipes() }
        updateState { s ->
          // Reading them took a while: the user's own recipes and hearts are the ones of this moment.
          val favorites = s.recipes.filter { it.isFavorite }.mapTo(HashSet()) { it.id }
          s.copy(
            recipes = s.recipes.filter { it.isCustom } +
              packRecipes.filterNot { it.isCustom }.map { it.copy(isFavorite = it.id in favorites) }
          )
        }
      }
    }
  }

  fun keepSuggestionDraft(recipeId: String?, text: String) = _uiState.update {
    it.copy(suggestionDraft = SuggestionDraft(recipeId, text).takeIf { text.isNotBlank() })
  }

  /** Sends a change request (wrong photo, recipe fix, new dish) to the moderation queue. */
  fun submitSuggestion(kind: CommunityClient.SuggestionKind, text: String, recipeId: String?) {
    val clean = text.trim()
    val str = stringsFor(_uiState.value.language)
    // Until the server has it, the text is only here.
    keepSuggestionDraft(recipeId, text)
    if (clean.length < 3) {
      emitToast(str.suggestionTooShort)
      return
    }
    viewModelScope.launch {
      val result = withContext(Dispatchers.IO) {
        community.suggest(kind, clean, recipeId, _uiState.value.language.code)
      }
      if (result == CommunityClient.SendResult.Sent) {
        _uiState.update { s -> if (s.suggestionDraft == SuggestionDraft(recipeId, text)) s.copy(suggestionDraft = null) else s }
      }
      emitToast(
        when (result) {
          CommunityClient.SendResult.Sent -> str.suggestionSent
          CommunityClient.SendResult.Rejected -> str.suggestionRejected
          CommunityClient.SendResult.RateLimited -> str.suggestionRateLimited
          CommunityClient.SendResult.Failed -> str.suggestionFailed
        }
      )
    }
  }

  private suspend fun syncLivePromosSilently() {
    _uiState.value = _uiState.value.copy(isSyncingPromos = true)
    val feed = liveCatalog.fetchLivePolishPromos()
    if (feed != null) {
      takeFeed(feed)
    } else {
      _uiState.value = _uiState.value.copy(isSyncingPromos = false)
    }
  }

  private suspend fun refreshPromosIfDue() {
    if (promosNeedRefresh() && !_uiState.value.isSyncingPromos) syncLivePromosSilently()
  }

  /** A chain's offers or pictures were switched off (or on) since the last download: fetch them anew. */
  private suspend fun followServerSwitches() {
    if (_uiState.value.isSyncingPromos) return
    val mark = liveCatalog.fetchSwitchesMark() ?: return
    val known = withContext(Dispatchers.IO) { db.getSetting(KEY_SWITCHES_MARK, "") }
    if (mark != known && !_uiState.value.isSyncingPromos) syncLivePromosSilently()
  }

  fun refreshLivePromosExplicit() {
    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isSyncingPromos = true)
      val feed = liveCatalog.fetchLivePolishPromos()
      if (feed != null) {
        takeFeed(feed)
        val cnt = feed.promos.count { it.storeId == _uiState.value.shownPromoStoreId }
        emitToast(stringsFor(_uiState.value.language).toastPromosUpdated(cnt))
      } else {
        _uiState.value = _uiState.value.copy(isSyncingPromos = false)
        emitToast(stringsFor(_uiState.value.language).toastPromosNotLoaded)
      }
    }
  }

  /** A fresh answer of the server: it replaces what was stored, an empty one too. */
  private fun takeFeed(answer: PromoFeed) {
    val feed = answer.keepingUnread(promoFeed)
    promoFeed = feed.promos
    offersDay = LiveCatalogSync.today()
    updateState(
      persistBlock = { s ->
        db.replacePromos(feed.promos)
        db.saveStoreFeeds(feed.stores)
        db.setSetting(KEY_SWITCHES_MARK, feed.switchesMark)
        markPromosSynced()
        db.replaceShopping(s.shoppingList)
      }
    ) { state ->
      val stores = feed.stores.associateBy { it.storeId }
      withCurrentOffers(state).copy(
        promoStores = stores,
        isSyncingPromos = false,
        // A shop switched off on the server loses its chip in the catalog, so the filter on it too.
        catalogStoreFilter = state.catalogStoreFilter?.takeUnless { stores[it]?.status == StoreFeedStatus.OFF }
      )
    }
  }

  /** The stored offers as they stand on [offersDay], for a household without the cards of [storesWithoutCard]. */
  private fun offersToShow(storesWithoutCard: Set<String>): List<StorePromo> =
    LoyaltyCards.mark(LiveCatalogSync.offersOn(promoFeed, offersDay), storesWithoutCard)

  /** The offers of today, and the list priced by them. */
  private fun withCurrentOffers(s: KitchenUiState): KitchenUiState {
    val promos = offersToShow(s.storesWithoutCard)
    return s.copy(
      promos = promos,
      shoppingList = KitchenEngine.rebindShoppingPromos(
        KitchenEngine.inNewPacks(s.shoppingList, s.promos, promos), promos, s.selectedStoreId, SeedCatalog.ingredients
      )
    )
  }

  /** After midnight ended offers leave and "Od 28.12" reads "Do 03.01", with no new download. */
  private fun rollOffersOver() {
    val today = LiveCatalogSync.today()
    if (today == offersDay || !_uiState.value.isLoaded) return
    offersDay = today
    updateState(persistBlock = { s -> db.replaceShopping(s.shoppingList) }) { withCurrentOffers(it) }
  }

  /** Whether the household has [storeId]'s loyalty card, and so pays the prices that need it. */
  fun setStoreCard(storeId: String, hasCard: Boolean) {
    updateState(
      persistBlock = { s ->
        db.setSetting(KEY_STORES_WITHOUT_CARD, s.storesWithoutCard.joinToString(","))
        db.replaceShopping(s.shoppingList)
      }
    ) { s ->
      withCurrentOffers(s.copy(storesWithoutCard = if (hasCard) s.storesWithoutCard - storeId else s.storesWithoutCard + storeId))
    }
  }

  private class LeafletBox(
    val card: StorePromo,
    val contents: List<StorePromo>,
    val rowIds: List<String>,
    val ingredientIds: Set<String>
  )

  /** The last answer of [leafletBoxes] with the feed and store it was for. */
  @Volatile
  private var lastBoxes: Triple<List<StorePromo>, String, List<LeafletBox>>? = null

  /** A store's cards. Kept until the feed or the store changes: every tap recomputes the screen's state. */
  private fun leafletBoxes(promos: List<StorePromo>, storeId: String): List<LeafletBox> {
    lastBoxes?.let { (feed, store, boxes) -> if (feed === promos && store == storeId) return boxes }
    val boxes = promos.filter { it.storeId == storeId }
      .groupBy { it.boxKey.ifBlank { it.id } }.values
      .map { box ->
        val contents = LiveCatalogSync.promotionContents(box)
        LeafletBox(
          card = LiveCatalogSync.boxCard(box),
          contents = contents,
          rowIds = box.map { it.id },
          ingredientIds = contents.mapNotNullTo(HashSet()) { it.ingredientId.ifBlank { null } }
        )
      }
    lastBoxes = Triple(promos, storeId, boxes)
    return boxes
  }

  /** What to ask "is it finished?" about today. */
  private fun checkupsFor(s: KitchenUiState): List<CheckupItem> =
    if (!s.remindersInApp) emptyList()
    else PantryCheckup.due(s.pantry, System.currentTimeMillis(), s.householdSize, catalogById, s.usageLog)

  /** The same for a change that leaves the dishes alone: a setting, or a new day. */
  private fun refreshCheckups() {
    viewModelScope.launch(Dispatchers.Default) {
      _uiState.update { s -> if (s.isLoaded) s.copy(checkupItems = checkupsFor(s)) else s }
    }
  }

  private suspend fun recomputeDerived(base: KitchenUiState): KitchenUiState =
    withContext(Dispatchers.Default) {
      val offers = WeekOffers.of(base.promos).forStore(base.selectedStoreId)
      val pantry = PantryIndex(base.pantry)
      val now = clock()
      val slot = MealSlot.at(now.toLocalTime())
      val allEvals = KitchenEngine.sortRecipeEvaluations(
        evaluations = base.recipes.map { recipe ->
          ensureActive() // A newer change makes this pass pointless; do not make it wait for the end.
          KitchenEngine.evaluateRecipe(recipe, pantry, offers, recipe.baseServings)
        },
        sortOrder = base.recipeSortOrder,
        slot = slot,
        month = now.monthValue
      )
      val totalReadyCnt = RecipeVariants.onePerDish(allEvals).count { it.readiness == ReadinessLevel.READY }

      val tagsOf = tagsFor(base.recipes)
      val courseIds = base.recipes.mapTo(HashSet()) { it.effectiveCourseId }
      val availableCourses = RecipeVocab.COURSES.filter { it in courseIds }
      val availableTags = base.recipes.flatMapTo(HashSet()) { tagsOf(it) }

      val lowStock = base.pantry.filter { KitchenEngine.isLowStock(it, SeedCatalog.ingredients) }

      filterRecipeList(base.copy(evaluations = allEvals, currentMealSlot = slot)).copy(
        availableCourses = availableCourses,
        availableTags = availableTags,
        totalReadyCount = totalReadyCnt,
        lowStockItems = lowStock,
        checkupItems = checkupsFor(base),
        sortedStorePromos = promoCards(base)
      ).withShoppingTotals()
    }

  /** The offers of the shop on the promotions tab, the most useful first. */
  private fun promoCards(s: KitchenUiState): List<PromoWithUsage> {
    val dishesWith = KitchenEngine.recipeCountsByIngredient(s.recipes)
    val dishesWithAny = HashMap<Set<String>, Int>()
    return leafletBoxes(s.promos, s.shownPromoStoreId)
      .map { box ->
        val ids = box.ingredientIds
        val usage = if (ids.size < 2) dishesWith[ids.firstOrNull()] ?: 0
        else dishesWithAny.getOrPut(ids) { KitchenEngine.countRecipesUsingAny(ids, s.recipes) }
        PromoWithUsage(box.card, usage, isInShoppingList = false, variants = box.contents, rowIds = box.rowIds)
      }
      // A "2+2 gratis" row carries no percentage and no price, yet it is half off: rank every
      // deal by what the shopper really saves so multi-buys are not buried at the bottom.
      .sortedWith(
        compareByDescending<PromoWithUsage> { it.recipeUsageCount > 0 }
          .thenByDescending { it.recipeUsageCount }
          .thenByDescending { it.promo.effectiveDiscountPercent }
          .thenByDescending { it.promo.hasPrice || it.promo.isMultiBuy }
          .thenBy { it.promo.productTitlePl }
      )
  }

  /**
   * Looks at another shop's offers. The user's own shop stays: the list, the dishes and their prices
   * are worked out for that one, and an offer picked here is pinned to the shop it is from.
   */
  fun showPromosOf(storeId: String) {
    _uiState.update { it.copy(promoStoreId = storeId) }
    viewModelScope.launch(Dispatchers.Default) {
      val base = _uiState.value
      val cards = promoCards(base)
      _uiState.update { s ->
        // Another shop, or new offers meanwhile: whoever was later brings the cards.
        if (s.shownPromoStoreId != base.shownPromoStoreId || s.promos !== base.promos) s
        else s.copy(sortedStorePromos = cards).withShoppingTotals()
      }
    }
  }

  /** Derived tags of one recipe list; a changed list gets a new one, so an edit is never missed. */
  private class RecipeTags(val recipes: List<Recipe>) {
    val byId = ConcurrentHashMap<String, Set<String>>()
  }

  @Volatile
  private var recipeTags = RecipeTags(emptyList())

  private fun tagsFor(recipes: List<Recipe>): (Recipe) -> Set<String> {
    val tags = recipeTags.takeIf { it.recipes === recipes } ?: RecipeTags(recipes).also { recipeTags = it }
    return { r -> tags.byId.getOrPut(r.id) { RecipeDiet.effectiveTags(r) } }
  }

  /**
   * The list on the cook tab and its three counters, from the dishes already compared with the
   * pantry ([KitchenUiState.evaluations]). Cheap, unlike comparing them again.
   */
  private fun filterRecipeList(base: KitchenUiState): KitchenUiState {
    val q = base.recipeSearch.trim().lowercase()
    val facetFiltered = RecipeVariants.onePerDish(
      RecipeBrowse.filterRecipeEvaluations(
        base.evaluations,
        RecipeQuery(
          cuisines = base.selectedCuisines,
          time = base.selectedTimeFilter,
          courseId = base.selectedCourse,
          mealTime = base.selectedMealTime,
          tags = base.selectedTags,
          search = q
        ),
        tagsFor(base.recipes)
      )
    )

    val readyCnt = facetFiltered.count { it.readiness == ReadinessLevel.READY }
    val almostCnt = facetFiltered.count { it.readiness == ReadinessLevel.ALMOST }

    val effectiveSegment = if (base.hasUserPickedSegment) {
      base.recipeSegment
    } else {
      when {
        readyCnt > 0 -> RecipeSegment.READY_NOW
        almostCnt > 0 -> RecipeSegment.ALMOST
        else -> RecipeSegment.ALL
      }
    }

    val filtered = if (q.isNotEmpty()) {
      facetFiltered
    } else {
      facetFiltered.filter { ev ->
        when (effectiveSegment) {
          RecipeSegment.READY_NOW -> ev.readiness == ReadinessLevel.READY
          RecipeSegment.ALMOST -> ev.readiness == ReadinessLevel.ALMOST
          RecipeSegment.ALL -> true
        }
      }
    }

    // The "for breakfast" lead-in only makes sense in the default view: no search, no course or meal filter.
    val leadingSlot = if (
      base.recipeSortOrder == RecipeSortOrder.PANTRY_BEST && q.isEmpty() &&
      base.selectedCourse == null && base.selectedMealTime == null
    ) {
      RecipeBrowse.leadingSlotMatches(filtered, base.currentMealSlot)
    } else {
      0
    }

    return base.copy(
      recipeSegment = effectiveSegment,
      filteredEvaluations = filtered,
      leadingSlotMatches = leadingSlot,
      readyCount = readyCnt,
      almostCount = almostCnt,
      allCount = facetFiltered.size
    )
  }

  /** Everything the cook tab is filtered by. */
  private fun recipeFilterKey(s: KitchenUiState): List<Any?> = listOf(
    s.recipeSearch.trim().lowercase(), s.recipeSegment.takeIf { s.hasUserPickedSegment }, s.selectedCuisines,
    s.selectedTimeFilter, s.selectedCourse, s.selectedMealTime, s.selectedTags, s.recipeSortOrder
  )

  private var recipeFilterJob: Job? = null

  /**
   * A tap on a chip, a segment or a letter in the search: only the list changes, so the pantry, the
   * promotions and the shopping plan are not worked out again (that takes seconds on a phone).
   */
  private fun updateRecipeFilters(transform: (KitchenUiState) -> KitchenUiState) {
    val order = _uiState.value.recipeSortOrder
    _uiState.update(transform)
    refilterRecipes(resort = _uiState.value.recipeSortOrder != order)
  }

  private fun refilterRecipes(resort: Boolean = false) {
    recipeFilterJob?.cancel()
    recipeFilterJob = viewModelScope.launch {
      val base = _uiState.value
      val computed = withContext(Dispatchers.Default) {
        filterRecipeList(if (resort) base.copy(evaluations = resorted(base)) else base)
      }
      var superseded = false
      _uiState.update { latest ->
        // A newer tap or a full pass came in between: whoever was later finishes the job.
        superseded = latest.evaluations !== base.evaluations || recipeFilterKey(latest) != recipeFilterKey(base)
        if (superseded) latest else withRecipeList(latest, computed).copy(evaluations = computed.evaluations)
      }
      // A full pass that started before the new order knows nothing about it.
      if (superseded && resort) derivedTrigger.tryEmit(Unit)
    }
  }

  /** The same order a full pass gives: ties are settled by the place of the dish in the catalog. */
  private fun resorted(base: KitchenUiState): List<RecipeEvaluation> {
    val place = HashMap<String, Int>()
    base.recipes.forEachIndexed { index, recipe -> place[recipe.id] = index }
    return KitchenEngine.sortRecipeEvaluations(
      evaluations = base.evaluations.sortedBy { place[it.recipe.id] ?: Int.MAX_VALUE },
      sortOrder = base.recipeSortOrder,
      slot = base.currentMealSlot,
      month = clock().monthValue
    )
  }

  private fun withRecipeList(target: KitchenUiState, from: KitchenUiState): KitchenUiState = target.copy(
    recipeSegment = from.recipeSegment,
    filteredEvaluations = from.filteredEvaluations,
    leadingSlotMatches = from.leadingSlotMatches,
    readyCount = from.readyCount,
    almostCount = from.almostCount,
    allCount = from.allCount
  )

  /**
   * Compares the dishes with the current snapshot and folds **only** what came of it back in.
   * Everything the user owns — pantry, shopping list, filters, selected store — is taken from the
   * state as it is at merge time, so a tap that landed while we were computing survives.
   */
  private suspend fun recomputeAndMergeDerived() {
    val base = _uiState.value
    val computed = recomputeDerived(base)
    _uiState.update { latest ->
      // A filter tapped while this was being worked out: the list on screen is newer than ours.
      val list = if (recipeFilterKey(latest) == recipeFilterKey(base)) withRecipeList(latest, computed) else latest
      list.copy(
        evaluations = computed.evaluations,
        currentMealSlot = computed.currentMealSlot,
        availableCourses = computed.availableCourses,
        availableTags = computed.availableTags,
        totalReadyCount = computed.totalReadyCount,
        lowStockItems = computed.lowStockItems,
        checkupItems = computed.checkupItems,
        // Another shop was opened on the promotions tab meanwhile: its cards are newer than ours.
        sortedStorePromos = if (latest.shownPromoStoreId == base.shownPromoStoreId) computed.sortedStorePromos else latest.sortedStorePromos
      ).withShoppingTotals() // for the list as it is now, not as it was when this pass began
    }
    val now = _uiState.value
    if (recipeFilterKey(now) != recipeFilterKey(base)) {
      refilterRecipes(resort = now.recipeSortOrder != base.recipeSortOrder)
    }
  }

  /**
   * Applies [transform] to the state **synchronously on the calling thread** (an atomic
   * compare-and-set), so a checkbox, a `−`/`+` stepper or a catalog counter is redrawn on the very
   * next frame and twenty taps in a row never lose one. The shopping totals follow in the same step
   * ([withShoppingTotals]); the dishes are compared again off the main thread, and only when something
   * they depend on has changed. Persistence runs serialized on [persistMutex] against the newest
   * state rather than the snapshot this call produced.
   */
  private fun updateState(
    syncCloud: Boolean = false,
    persistBlock: suspend (KitchenUiState) -> Unit = {},
    transform: (KitchenUiState) -> KitchenUiState
  ) {
    applyChange(transform)
    viewModelScope.launch(Dispatchers.IO) {
      orTellNotSaved { persistMutex.withLock { persistBlock(_uiState.value) } }
      if (syncCloud) {
        scheduleCloudPush()
      }
    }
  }

  /**
   * A full phone refuses to write. The change stays on screen and is written with the next one;
   * the user is told, because it will not survive closing the app.
   */
  private suspend fun orTellNotSaved(save: suspend () -> Unit) {
    try {
      save()
    } catch (_: SQLiteException) {
      emitToast(stringsFor(_uiState.value.language).toastNotSaved)
    }
  }

  /** A mark the app can do without: on a full phone it is simply not written. */
  private fun trySetting(key: String, value: String) {
    try {
      db.setSetting(key, value)
    } catch (_: SQLiteException) {
    }
  }

  /** Applies [transform] with everything that depends on it; returns the state it was applied to. */
  private fun applyChange(transform: (KitchenUiState) -> KitchenUiState): KitchenUiState {
    while (true) {
      val before = _uiState.value
      val changed = transform(before)
      val after = if (changed.sameBasketAs(before)) changed else changed.withShoppingTotals()
      if (!_uiState.compareAndSet(before, after)) continue
      if (!after.sameKitchenAs(before)) derivedTrigger.tryEmit(Unit)
      return before
    }
  }

  // Onboarding
  fun completeOnboarding(
    lang: AppLanguage,
    storeId: String,
    selectedPackIds: Set<String>
  ) {
    updateState(
      syncCloud = true,
      persistBlock = { s ->
        db.setSetting(SpizarniaDatabase.KEY_LANGUAGE, lang.code)
        db.setSetting(SpizarniaDatabase.KEY_SELECTED_STORE, storeId)
        db.setSetting(SpizarniaDatabase.KEY_ONBOARDING_DONE, "true")
        db.replacePantry(s.pantry)
      }
    ) { s ->
      var nextPantry = s.pantry
      val chosenPacks = SeedCatalog.starterPacks.filter { it.id in selectedPackIds }
      for (pack in chosenPacks) {
        for (entry in pack.items) {
          val c = SeedCatalog.ingredient(entry.ingredientId) ?: continue
          nextPantry = KitchenEngine.mergeIntoPantry(
            nextPantry,
            PantryItem(
              id = "pan-${UUID.randomUUID()}",
              ingredientId = c.id,
              namePl = c.namePl,
              nameUk = c.nameUk,
              quantity = entry.qty,
              unitCode = entry.unit.id,
              aisleId = c.aisle.id,
              nameEn = c.nameEn,
              nameRu = c.nameRu
            )
          )
        }
      }
      s.copy(
        showOnboarding = false,
        language = lang,
        selectedStoreId = storeId,
        pantry = nextPantry,
        hasUserPickedSegment = false
      )
    }
  }

  // Navigation
  fun selectTab(tab: AppTab) {
    _uiState.value = _uiState.value.copy(
      activeTab = tab,
      openedRecipeId = null,
      isCookingStepsOpen = false,
      isProfileOpen = false,
      isInStoreModeOpen = false,
      promoForDishesSheet = null,
      activeScannerMode = null,
      barcodeAppendsToReceipt = false
    )
  }

  fun openScanner(mode: ScannerMode) {
    receiptJob?.cancel()
    productJob?.cancel()
    _uiState.value = _uiState.value.copy(
      activeScannerMode = mode,
      isScannerBusy = false,
      parsedReceipt = null,
      isAddingToReceipt = false,
      scannedBarcodeCode = null,
      scannedBarcodeProduct = null,
      produceClassification = null,
      barcodeAppendsToReceipt = false
    )
  }

  fun closeScanner() {
    receiptJob?.cancel()
    productJob?.cancel()
    _uiState.value = _uiState.value.copy(
      activeScannerMode = null,
      isScannerBusy = false,
      parsedReceipt = null,
      isAddingToReceipt = false,
      scannedBarcodeCode = null,
      scannedBarcodeProduct = null,
      produceClassification = null,
      barcodeAppendsToReceipt = false
    )
  }

  fun switchScannerMode(mode: ScannerMode) {
    receiptJob?.cancel()
    productJob?.cancel()
    _uiState.value = _uiState.value.copy(
      activeScannerMode = mode,
      isScannerBusy = false,
      scannedBarcodeCode = null,
      scannedBarcodeProduct = null,
      produceClassification = null,
      barcodeAppendsToReceipt = false
    )
  }

  fun openBarcodeToAppendReceipt() {
    _uiState.value = _uiState.value.copy(
      activeScannerMode = ScannerMode.BARCODE,
      scannedBarcodeCode = null,
      scannedBarcodeProduct = null,
      barcodeAppendsToReceipt = true
    )
  }

  /** Back to the camera for another part of the same receipt, or another receipt. */
  fun addToReceipt() = _uiState.update { it.copy(isAddingToReceipt = true) }

  fun resetCurrentScanResult() {
    receiptJob?.cancel()
    productJob?.cancel()
    val s = _uiState.value
    _uiState.value = when (s.activeScannerMode) {
      ScannerMode.RECEIPT -> s.copy(parsedReceipt = null, isAddingToReceipt = false, isScannerBusy = false)
      ScannerMode.BARCODE -> s.copy(scannedBarcodeCode = null, scannedBarcodeProduct = null, isScannerBusy = false)
      ScannerMode.PHOTO_PRODUCE -> s.copy(produceClassification = null, isScannerBusy = false)
      null -> s
    }
  }

  private fun offerReceiptBack(receipt: ParsedPolishReceipt) {
    val str = stringsFor(_uiState.value.language)
    _snackbarEvents.tryEmit(
      SnackbarMessage(
        text = str.receiptClosed,
        actionLabel = str.undoBtn,
        onAction = {
          _uiState.update {
            if (it.parsedReceipt != null || it.isScannerBusy) it
            else it.copy(activeScannerMode = ScannerMode.RECEIPT, parsedReceipt = receipt, isAddingToReceipt = false)
          }
        }
      )
    )
  }

  /** Lets the gallery picker show the spinner the instant a picture is chosen. */
  fun setScannerBusy(busy: Boolean) {
    _uiState.value = _uiState.value.copy(isScannerBusy = busy)
  }

  fun processReceiptBitmap(bitmap: Bitmap) {
    // The camera hands its picture over a moment later: the scanner may be closed by then.
    if (_uiState.value.activeScannerMode != ScannerMode.RECEIPT) return
    readReceipt(1) { _, _, onPicture ->
      onPicture(bitmap, false)
      true
    }
  }

  /** Photos and PDFs together, of one receipt or of several. */
  fun processReceiptFiles(files: List<Uri>) {
    val all = files.distinct()
    val chosen = all.take(ReceiptFiles.MAX_FILES)
    if (chosen.isEmpty()) return
    readReceipt(chosen.size, filesLeftOut = all.size - chosen.size) { i, onLeftOut, onPicture ->
      ReceiptFiles.forEachPicture(getApplication(), chosen[i], onLeftOut, onPicture)
    }
  }

  /**
   * Reads [count] files, [open] handing over the pictures in each, into the list to review — or adds
   * them to it, when that is what the camera was opened for.
   */
  private fun readReceipt(
    count: Int,
    filesLeftOut: Int = 0,
    open: suspend (Int, (Int) -> Unit, suspend (Bitmap, Boolean) -> Unit) -> Boolean
  ) {
    receiptJob?.cancel()
    _uiState.update { it.copy(isScannerBusy = true, scannerStep = 1, scannerSteps = count) }
    receiptJob = viewModelScope.launch {
      val before = _uiState.value.run { parsedReceipt.takeIf { isAddingToReceipt } }
      // Remembered only together with the products read from them: the user may leave halfway.
      val texts = ArrayList(if (before == null) emptyList() else receiptTexts)
      val known = withContext(Dispatchers.IO) { runCatching { db.loadReceiptUserDictionary() }.getOrDefault(emptyMap()) }
      val parts = ArrayList<ParsedPolishReceipt>()
      var unopened = 0
      var unread = 0
      var pagesLeftOut = 0
      for (i in 0 until count) {
        _uiState.update { it.copy(scannerStep = i + 1) }
        val pieces = ArrayList<String>()
        val isOpened = withContext(Dispatchers.Default) {
          open(i, { pagesLeftOut += it }) { picture, isPrintout ->
            val text = readReceiptPicture(picture, isPrintout)
            if (text != null) pieces += text else unread++
          }
        }
        if (!isOpened) unopened++
        for (text in ReceiptParts.receiptsIn(pieces)) {
          withContext(Dispatchers.Default) {
            runCatching { PolishReceiptParser.parseReceipt(ReceiptParts.withoutRepeats(texts, text), SeedCatalog.ingredients, known) }
          }.onSuccess(parts::add)
          texts.add(text)
        }
      }
      val hasNew = parts.any { it.items.isNotEmpty() || it.skippedItems.isNotEmpty() }
      // Nothing could be opened: the camera stays, there is no receipt to say anything about.
      val read = if (unopened == count) before else ReceiptParts.combine(listOfNotNull(before) + parts)
      receiptTexts.clear()
      receiptTexts.addAll(texts)
      _uiState.update {
        val done = it.copy(isScannerBusy = false, scannerStep = 0, scannerSteps = 0)
        // Another screen has been opened meanwhile.
        if (it.activeScannerMode != ScannerMode.RECEIPT) done else done.copy(parsedReceipt = read, isAddingToReceipt = false)
      }
      val str = stringsFor(_uiState.value.language)
      val notes = listOfNotNull(
        str.receiptNotOpened(unopened).takeIf { unopened > 0 },
        str.receiptPartsUnread(unread).takeIf { unread > 0 },
        str.receiptFilesLeftOut(filesLeftOut).takeIf { filesLeftOut > 0 },
        str.receiptPagesLeftOut(pagesLeftOut).takeIf { pagesLeftOut > 0 }
      )
      if (notes.isNotEmpty()) emitToast(notes.joinToString(" ")) else if (before != null && !hasNew) emitToast(str.receiptNothingNew)
    }
  }

  /**
   * The text of one picture, null when it could not be read. Reading is heavy and gives up in the
   * end, so a blurry photo can never leave the spinner running.
   */
  private suspend fun readReceiptPicture(picture: Bitmap, isPrintout: Boolean): String? = try {
    receiptOcr.recognizeReceiptText(picture, isPrintout, RECEIPT_PICTURE_TIMEOUT_MS)
  } catch (e: CancellationException) {
    throw e
  } catch (_: Throwable) {
    null
  }

  fun toggleReceiptItemSelection(lineId: String) {
    val cur = _uiState.value.parsedReceipt ?: return
    _uiState.value = _uiState.value.copy(
      parsedReceipt = cur.copy(
        items = cur.items.map { if (it.id == lineId) it.copy(isSelected = !it.isSelected) else it }
      )
    )
  }

  /** Brings hidden lines (pastries, snacks, non-food) back into the review list, unticked. */
  fun showSkippedReceiptItems() {
    val cur = _uiState.value.parsedReceipt ?: return
    if (cur.skippedItems.isEmpty()) return
    _uiState.value = _uiState.value.copy(
      parsedReceipt = cur.copy(
        items = cur.items + cur.skippedItems.map { it.copy(isSelected = false) },
        skippedItems = emptyList()
      )
    )
  }

  fun toggleAllReceiptItemsSelection() {
    val cur = _uiState.value.parsedReceipt ?: return
    val allChecked = cur.items.isNotEmpty() && cur.items.all { it.isSelected }
    _uiState.value = _uiState.value.copy(
      parsedReceipt = cur.copy(
        items = cur.items.map { it.copy(isSelected = !allChecked) }
      )
    )
  }

  fun updateReceiptLineAndLearn(
    lineId: String,
    editedName: String,
    editedQty: Double,
    editedUnit: UnitCode
  ) {
    val cleanName = editedName.trim()
    if (cleanName.isEmpty() || editedQty <= 0.0) return
    val cur = _uiState.value.parsedReceipt ?: return
    val targetLine = cur.items.firstOrNull { it.id == lineId } ?: return

    // Only the amount was corrected: the row stays the product it was.
    val shownName = _uiState.value.language.pick(targetLine.namePl, targetLine.nameUk)
    val isSameName = cleanName == shownName.trim()
    val canonical = if (isSameName) null else KitchenEngine.resolveCanonical(cleanName, SeedCatalog.ingredients)
    val finalId = if (isSameName) targetLine.ingredientId else canonical?.id
    val finalNamePl = if (isSameName) targetLine.namePl else canonical?.namePl ?: cleanName
    val finalNameUk = if (isSameName) targetLine.nameUk else canonical?.nameUk ?: cleanName
    val finalAisleId = (canonical?.aisle ?: targetLine.aisle).id

    val updatedLine = targetLine.copy(
      ingredientId = finalId,
      namePl = finalNamePl,
      nameUk = finalNameUk,
      quantity = KitchenEngine.roundQty(editedQty),
      unitCode = editedUnit.id,
      aisleId = finalAisleId,
      confidence = 1.0,
      isSelected = true,
      isEdited = true
    )

    _uiState.value = _uiState.value.copy(
      parsedReceipt = cur.copy(
        // Renaming a line can make it the same product as another row: show them as one.
        items = PolishReceiptParser.mergeDuplicateReceiptLines(
          cur.items.map { if (it.id == lineId) updatedLine else it }
        )
      )
    )

    // Persist user correction in local SQLite dictionary so future Polish receipts auto-resolve it
    if (targetLine.normalizedKey.isNotBlank() && (!isSameName || editedUnit.id != targetLine.unitCode)) {
      val learned = LearnedReceiptMapping(
        rawKey = targetLine.normalizedKey,
        ingredientId = finalId,
        namePl = finalNamePl,
        nameUk = finalNameUk,
        unitCode = editedUnit.id,
        aisleId = finalAisleId
      )
      viewModelScope.launch(Dispatchers.IO) {
        orTellNotSaved { db.saveReceiptUserMappings(listOf(learned)) }
      }
      emitToast(stringsFor(_uiState.value.language).toastMappingLearned)
    }
  }

  fun commitSelectedReceiptToPantry() {
    val snap = _uiState.value
    val selectedLines = snap.parsedReceipt?.items?.filter { it.isSelected }.orEmpty()
    if (selectedLines.isEmpty()) return

    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replacePantry(s.pantry) }
    ) { s ->
      var nextPantry = s.pantry
      for (line in selectedLines) {
        nextPantry = KitchenEngine.mergeIntoPantry(
          nextPantry,
          PantryItem(
            id = "pan-${UUID.randomUUID()}",
            ingredientId = line.ingredientId,
            namePl = line.namePl,
            nameUk = line.nameUk,
            quantity = line.quantity,
            unitCode = line.unitCode,
            aisleId = line.aisleId
          )
        )
      }
      s.copy(
        pantry = nextPantry,
        activeScannerMode = null,
        parsedReceipt = null,
        isAddingToReceipt = false,
        barcodeAppendsToReceipt = false
      )
    }
    emitToast(stringsFor(snap.language).toastAddedToPantryCount(selectedLines.size))
  }

  fun onLiveBarcodeDetected(rawCode: String) {
    val clean = OpenFoodFactsRepository.normalizeBarcode(rawCode)
    if (clean.length < 8) return
    val current = _uiState.value
    if (
      current.activeScannerMode != ScannerMode.BARCODE ||
      current.scannedBarcodeCode != null ||
      current.isScannerBusy
    ) {
      return
    }
    lookupManualBarcode(clean)
  }

  fun lookupManualBarcode(rawCode: String) {
    val clean = OpenFoodFactsRepository.normalizeBarcode(rawCode)
    if (clean.length < 8) return
    if (_uiState.value.isScannerBusy) return

    productJob = viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isScannerBusy = true)
      val product = withContext(Dispatchers.IO) { offRepo.lookupBarcode(clean) }
      val hint = if (product == null) withContext(Dispatchers.IO) { offRepo.manufacturerHint(clean) } else null
      _uiState.value = _uiState.value.copy(
        isScannerBusy = false,
        scannedBarcodeCode = clean,
        scannedBarcodeProduct = product,
        scannedBarcodeHint = hint
      )
    }
  }

  fun processBarcodeBitmap(bitmap: Bitmap) {
    productJob?.cancel()
    productJob = viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isScannerBusy = true)
      val code = barcodeScanner.scanBitmap(bitmap)
      if (code != null) {
        val product = withContext(Dispatchers.IO) { offRepo.lookupBarcode(code) }
        val hint = if (product == null) withContext(Dispatchers.IO) { offRepo.manufacturerHint(code) } else null
        _uiState.value = _uiState.value.copy(
          isScannerBusy = false,
          scannedBarcodeCode = code,
          scannedBarcodeProduct = product,
          scannedBarcodeHint = hint
        )
      } else {
        val lang = _uiState.value.language
        _uiState.value = _uiState.value.copy(
          isScannerBusy = false,
          scannedBarcodeCode = null,
          scannedBarcodeProduct = null
        )
        emitToast(stringsFor(lang).toastBarcodeNotFound)
      }
    }
  }

  /** OCR of one label photo (front, ingredients or nutrition table), off the main thread. */
  suspend fun readLabelPhoto(bitmap: Bitmap): String = withContext(Dispatchers.Default) {
    receiptOcr.recognizeLabelText(bitmap)
  }

  fun confirmScannedBarcodeItem(
    ean: String,
    rawName: String,
    qty: Double,
    unit: UnitCode,
    label: pl.spizarnia.app.domain.ProductLabel? = null
  ) {
    val cleanName = rawName.trim()
    if (cleanName.isEmpty() || qty <= 0.0) return

    val snap = _uiState.value
    val existingProd = snap.scannedBarcodeProduct
    val keptProd = existingProd?.takeIf { cleanName == it.displayName(snap.language).trim() }
    // Another name is another product: what the database knew about the barcode no longer counts.
    val named = ScannedProduct.named(cleanName, snap.language, SeedCatalog.ingredients)
    val canonical = keptProd?.ingredientId?.let { id -> SeedCatalog.ingredient(id) } ?: named.canonical
    val namePl = keptProd?.namePl ?: named.namePl
    val nameUk = keptProd?.nameUk ?: named.nameUk
    val aisleId = (canonical?.aisle ?: existingProd?.aisle ?: AisleCategory.PANTRY_SPICES).id

    // Remember unknown or user-customized EAN in local SQLite
    val isSizeCorrected = keptProd != null && ScannedProduct.isSizeCorrected(keptProd.quantity, keptProd.unit, qty, unit)
    if (ean.length >= 8 && (keptProd == null || isSizeCorrected)) {
      viewModelScope.launch(Dispatchers.IO) {
        orTellNotSaved {
          db.saveUserEanProduct(
            ean = ean,
            ingredientId = canonical?.id,
            namePl = namePl,
            nameUk = nameUk,
            quantity = KitchenEngine.roundQty(qty),
            unitCode = unit.id,
            aisleId = aisleId
          )
        }
        // Product unknown to Open Food Facts: other households get its new name too, if the user agreed.
        if (snap.sharesBarcodeNames && keptProd == null && (existingProd == null || !existingProd.fromOpenFoodFacts)) {
          offRepo.contributeToCommunity(
            ean = ean,
            name = cleanName,
            quantity = KitchenEngine.roundQty(qty),
            unitCode = unit.id,
            ingredientId = canonical?.id,
            aisleId = aisleId,
            label = label?.takeUnless { it.isEmpty }
          )
        }
      }
    }

    if (snap.barcodeAppendsToReceipt && snap.parsedReceipt != null) {
      val appendedLine = RecognizedReceiptLine(
        rawLine = "EAN $ean",
        normalizedKey = ean,
        ingredientId = canonical?.id,
        namePl = namePl,
        nameUk = nameUk,
        quantity = KitchenEngine.roundQty(qty),
        unitCode = unit.id,
        aisleId = aisleId,
        confidence = 1.0,
        isSelected = true
      )
      _uiState.value = snap.copy(
        activeScannerMode = ScannerMode.RECEIPT,
        barcodeAppendsToReceipt = false,
        scannedBarcodeCode = null,
        scannedBarcodeProduct = null,
        parsedReceipt = snap.parsedReceipt.copy(
          // Scanning a pack the receipt already lists adds to that row instead of making a new one.
          items = PolishReceiptParser.mergeDuplicateReceiptLines(snap.parsedReceipt.items + appendedLine)
        )
      )
      return
    }

    val incoming = PantryItem(
      id = "pan-${UUID.randomUUID()}",
      ingredientId = canonical?.id,
      namePl = namePl,
      nameUk = nameUk,
      quantity = KitchenEngine.roundQty(qty),
      unitCode = unit.id,
      aisleId = aisleId,
      nameEn = canonical?.nameEn.orEmpty(),
      nameRu = canonical?.nameRu.orEmpty()
    )

    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replacePantry(s.pantry) }
    ) { s ->
      s.copy(
        pantry = KitchenEngine.mergeIntoPantry(s.pantry, incoming),
        scannedBarcodeCode = null,
        scannedBarcodeProduct = null
      )
    }
    emitToast(stringsFor(snap.language).toastAddedToPantryCount(1))
  }

  fun processProducePhotoBitmap(bitmap: Bitmap) {
    if (_uiState.value.activeScannerMode != ScannerMode.PHOTO_PRODUCE) return
    productJob?.cancel()
    _uiState.update { it.copy(isScannerBusy = true) }
    productJob = viewModelScope.launch {
      val result = produceClassifier.classifyTop3(bitmap)
      _uiState.update { it.copy(isScannerBusy = false, produceClassification = result) }
      if (result == null) emitToast(stringsFor(_uiState.value.language).produceNotRead)
    }
  }

  fun confirmProduceSelectionToPantry(
    ingredient: CanonicalIngredient,
    qty: Double,
    unit: UnitCode
  ) {
    if (qty <= 0.0) return
    val snap = _uiState.value
    // On-device learning: remember this photo's embedding under the confirmed product
    snap.produceClassification?.embedding?.let { emb ->
      viewModelScope.launch { produceClassifier.rememberExample(emb, ingredient.id) }
    }
    val incoming = PantryItem(
      id = "pan-${UUID.randomUUID()}",
      ingredientId = ingredient.id,
      namePl = ingredient.namePl,
      nameUk = ingredient.nameUk,
      quantity = KitchenEngine.roundQty(qty),
      unitCode = unit.id,
      aisleId = ingredient.aisle.id,
      nameEn = ingredient.nameEn,
      nameRu = ingredient.nameRu
    )

    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replacePantry(s.pantry) }
    ) { s ->
      s.copy(
        pantry = KitchenEngine.mergeIntoPantry(s.pantry, incoming),
        produceClassification = null
      )
    }
    emitToast(stringsFor(snap.language).toastAddedToPantryCount(1))
  }

  fun openRecipe(recipe: Recipe) {
    val s = _uiState.value
    _uiState.value = s.copy(
      openedRecipeId = recipe.id,
      // A dish that is being cooked is opened for the people it is cooked for.
      openedRecipeServings = s.cookingSession?.takeIf { it.recipeId == recipe.id }?.servings ?: recipe.baseServings,
      isCookingStepsOpen = false,
      promoForDishesSheet = null
    )
  }

  /** Another way to cook the opened dish: the same page, for as many people as were chosen on it. */
  fun openRecipeVariant(recipe: Recipe) {
    _uiState.update { s ->
      val chosen = s.openedRecipeServings.takeIf { it != s.openedRecipe?.baseServings }
      s.copy(
        openedRecipeId = recipe.id,
        openedRecipeServings = s.cookingSession?.takeIf { it.recipeId == recipe.id }?.servings
          ?: chosen?.coerceAtMost(maxServingsOf(s, recipe.id))
          ?: recipe.baseServings
      )
    }
  }

  fun closeRecipe() {
    _uiState.value = _uiState.value.copy(
      openedRecipeId = null,
      isCookingStepsOpen = false
    )
  }

  /** A family's own recipe may be written for a whole wedding. */
  private fun maxServingsOf(s: KitchenUiState, recipeId: String?): Int =
    maxOf(16, s.recipes.firstOrNull { it.id == recipeId }?.baseServings ?: 0)

  fun setOpenedRecipeServings(servings: Int) {
    _uiState.update { s -> s.copy(openedRecipeServings = servings.coerceIn(1, maxServingsOf(s, s.openedRecipeId))) }
  }

  // ------------------------------------------------------------------ cooking mode

  /**
   * "Zacznij gotować" on the recipe card: continues the session of this dish, or starts a new one
   * for the servings chosen on the card (a session of another dish is replaced,
   * timers and all: the card asks first).
   */
  fun openCookingSteps() {
    val snap = _uiState.value
    val recipe = snap.openedRecipe ?: return
    val now = System.currentTimeMillis()
    val existing = snap.cookingSession?.takeIf { it.recipeId == recipe.id }
    val session = existing?.let { CookingTimers.withServings(it, snap.openedRecipeServings, now) }
      ?: CookingTimers.newSession(recipe.id, snap.openedRecipeServings, now)
    cookingStore.replace(session)
    _uiState.update { it.copy(isCookingStepsOpen = true, cookingSession = session) }
    persistCookingModeOpen()
  }

  /** What a notification asks the app to open (see MainActivity). */
  sealed interface LaunchRequest {
    /** The cooking mode; on the page of step [stepIndex] (0-based) when given, else where the cook left it. */
    data class Cooking(val stepIndex: Int?) : LaunchRequest

    /** A recipe card (the "you can cook now" reminder of a dish prepared ahead). */
    data class OpenRecipe(val recipeId: String) : LaunchRequest

    /** The "is it finished?" questions (the pantry reminder). */
    data object PantryCheckup : LaunchRequest

    /** The store promos tab, optionally focused on [storeId]. */
    data class Promos(val storeId: String?) : LaunchRequest

    /** Receipts another app shared with this one. */
    data class Receipts(val files: List<Uri>) : LaunchRequest
  }

  fun handleLaunchRequest(request: LaunchRequest) {
    if (!_uiState.value.isLoaded) {
      pendingLaunch = request
      return
    }
    applyLaunchRequest(request)
  }

  private fun applyLaunchRequest(request: LaunchRequest) {
    // A receipt being checked would be gone with its screen: it can be opened again.
    val receipt = _uiState.value.parsedReceipt
    if (receipt != null && request !is LaunchRequest.Receipts) {
      closeScanner()
      offerReceiptBack(receipt)
    }
    // Whatever full-screen tool is open would hide the target: close it.
    _uiState.update {
      it.copy(activeScannerMode = null, activeCatalogTarget = null, isProfileOpen = false, isInStoreModeOpen = false)
    }
    when (request) {
      is LaunchRequest.Cooking -> {
        if (_uiState.value.cookingSession == null) return
        resumeCookingSession()
        request.stepIndex?.let { setCookingPage(it + 1) }
      }
      is LaunchRequest.OpenRecipe -> {
        val recipe = _uiState.value.recipes.firstOrNull { it.id == request.recipeId } ?: return
        openRecipe(recipe)
      }
      LaunchRequest.PantryCheckup -> {
        selectTab(AppTab.PANTRY)
        _uiState.update { it.copy(checkupItems = checkupsFor(it)) }
        openCheckup()
      }
      is LaunchRequest.Promos -> {
        selectTab(AppTab.PROMOS)
        if (!request.storeId.isNullOrBlank()) showPromosOf(request.storeId)
      }
      is LaunchRequest.Receipts -> {
        // A receipt being checked stays with what was corrected in it, and the new file joins it.
        if (_uiState.value.parsedReceipt != null) {
          switchScannerMode(ScannerMode.RECEIPT)
          addToReceipt()
        } else {
          openScanner(ScannerMode.RECEIPT)
        }
        processReceiptFiles(request.files)
      }
    }
  }

  /** The "Kontynuuj: <dish>, krok N" banner: back into the mode where the cook left it. */
  fun resumeCookingSession() {
    val snap = _uiState.value
    val session = snap.cookingSession ?: return
    if (snap.cookingRecipe == null) {
      endCookingSession()
      return
    }
    // Coming back is activity: a stale session the cook reopens must not be closed again at the
    // next return to the foreground (see tidyStaleCookingSession).
    mutateCookingSession { s, now -> s.copy(updatedAt = now) }
    _uiState.update {
      it.copy(
        openedRecipeId = session.recipeId,
        openedRecipeServings = session.servings,
        isCookingStepsOpen = true,
        promoForDishesSheet = null
      )
    }
    viewModelScope.launch(Dispatchers.IO) { orTellNotSaved { db.setSetting(SpizarniaDatabase.KEY_COOKING_MODE_OPEN, "true") } }
  }

  /**
   * Leaves the mode; the session and its timers go on (banner on the recipes screen). A session
   * that never got past "Przygotuj" and has no timers is simply dropped.
   */
  fun closeCookingSteps() {
    val session = _uiState.value.cookingSession
    if (session != null && session.stepIndex == 0 && session.timers.isEmpty()) {
      endCookingSession()
      return
    }
    _uiState.update { it.copy(isCookingStepsOpen = false) }
    viewModelScope.launch(Dispatchers.IO) { orTellNotSaved { db.setSetting(SpizarniaDatabase.KEY_COOKING_MODE_OPEN, "false") } }
  }

  /**
   * The app comes back to the foreground (the process lived on): a session forgotten for hours must
   * not greet the cook from the screen. Stale: the mode closes (the banner stays) and long-rung
   * timers go; expired: the session ends. An active session is left alone.
   */
  fun tidyStaleCookingSession() {
    val snap = _uiState.value
    if (!snap.isLoaded) return
    val session = snap.cookingSession ?: return
    when (CookingSessionAge.freshness(session, System.currentTimeMillis())) {
      CookingSessionAge.Freshness.ACTIVE -> Unit
      CookingSessionAge.Freshness.EXPIRED -> endCookingSession()
      CookingSessionAge.Freshness.STALE -> {
        mutateCookingSession { s, now -> CookingSessionAge.withoutFinishedTimers(s, now) }
        if (snap.isCookingStepsOpen) {
          // Back on the recipes list with the "Continue" banner, as after a cold start, not on
          // the dish card the mode was opened from.
          _uiState.update {
            it.copy(
              isCookingStepsOpen = false,
              openedRecipeId = if (it.openedRecipeId == session.recipeId) null else it.openedRecipeId
            )
          }
          persistCookingModeOpen()
        }
      }
    }
  }

  /** "Zakończ i wyłącz timery": the session and every timer are gone. */
  fun endCookingSession() {
    cookingStore.replace(null)
    _uiState.update { it.copy(isCookingStepsOpen = false, cookingSession = null) }
    persistCookingModeOpen()
  }

  fun setCookingPage(page: Int) = mutateCookingSession { s, now -> CookingTimers.withStep(s, page, now) }

  /** ⚙ in the mode: rescales every chip and `{q:}` amount; timers keep running untouched. */
  fun setCookingServings(servings: Int) {
    val n = _uiState.value.let { s -> servings.coerceIn(1, maxServingsOf(s, s.cookingSession?.recipeId)) }
    mutateCookingSession { s, now -> CookingTimers.withServings(s, n, now) }
    _uiState.update { it.copy(openedRecipeServings = n) }
  }

  /** Starts (or restarts) the timer [timerIndex] of [step]; [label] names it in the dock. */
  fun startCookingTimer(step: StepView, timerIndex: Int, labelPl: String, labelUk: String) {
    val spec = step.timers.getOrNull(timerIndex) ?: return
    mutateCookingSession { s, now ->
      CookingTimers.start(
        session = s,
        timerId = CookingTimers.timerId(step.id, timerIndex),
        stepId = step.id,
        stepIndex = step.index,
        minSec = spec.minSec,
        maxSec = spec.maxSec,
        labelPl = spec.labelPl.ifBlank { labelPl },
        labelUk = spec.labelUk.ifBlank { labelUk },
        background = step.background,
        now = now
      )
    }
  }

  fun pauseCookingTimer(id: String) = mutateCookingSession { s, now -> CookingTimers.pause(s, id, now) }
  fun resumeCookingTimer(id: String) = mutateCookingSession { s, now -> CookingTimers.resume(s, id, now) }
  fun addCookingTimerMinute(id: String) = mutateCookingSession { s, now -> CookingTimers.addTime(s, id, 60_000L, now) }
  fun dismissCookingTimer(id: String) = mutateCookingSession { s, now -> CookingTimers.dismiss(s, id, now) }
  fun cancelCookingTimer(id: String) = mutateCookingSession { s, now -> CookingTimers.cancel(s, id, now) }

  fun setKeepScreenOnCooking(enabled: Boolean) {
    updateState(
      persistBlock = { db.setSetting(SpizarniaDatabase.KEY_KEEP_SCREEN_ON_COOKING, enabled.toString()) }
    ) { it.copy(keepScreenOnCooking = enabled) }
  }

  /**
   * Every change of the session goes through [cookingStore] (it persists the row and re-syncs the
   * alarm, notifications and service); the screen gets the new state right away.
   */
  private fun mutateCookingSession(change: (CookingSessionState, Long) -> CookingSessionState) {
    val next = cookingStore.mutate(change)
    _uiState.update { if (it.cookingSession == next) it else it.copy(cookingSession = next) }
  }

  /** "true" while the mode is on screen with a session, so a restart after process death reopens it. */
  private fun persistCookingModeOpen() {
    viewModelScope.launch(Dispatchers.IO) {
      persistMutex.withLock {
        // The newest state, not this call's snapshot, so a slow write never goes backwards.
        val s = _uiState.value
        trySetting(SpizarniaDatabase.KEY_COOKING_MODE_OPEN, (s.isCookingStepsOpen && s.cookingSession != null).toString())
      }
    }
  }

  /** The permission explanation was shown (and maybe answered): never asked again by the app itself. */
  fun markNotificationsAsked() {
    if (_uiState.value.notificationsAsked) return
    updateState(
      persistBlock = { db.setSetting(SpizarniaDatabase.KEY_NOTIFICATIONS_ASKED, "true") }
    ) { it.copy(notificationsAsked = true) }
  }

  /** The "allow alarms and reminders" hint was closed or followed: not shown again. */
  fun markExactAlarmHintDone() {
    if (_uiState.value.exactAlarmHintDone) return
    updateState(
      persistBlock = { db.setSetting(SpizarniaDatabase.KEY_EXACT_ALARM_HINT_DONE, "true") }
    ) { it.copy(exactAlarmHintDone = true) }
  }

  /** Permissions or settings may have changed while the app was away: re-schedule with what is allowed now. */
  fun resyncCookingTimers() = cookingStore.resync()

  /**
   * "Remind me in N h" on the "prepare ahead" sheet: one notification after the longest lead time
   * of the recipe's [Recipe.prepAhead] items (in the morning, if that is at night).
   */
  fun schedulePrepReminder(recipe: Recipe) {
    val app = getApplication<Application>()
    val reminder = PrepAheadPlan.reminder(recipe.prepAhead, System.currentTimeMillis(), LocalTime.now()) ?: return
    TimerAlarmScheduler.schedulePrepReminder(app, recipe.id, reminder.at)
    changePrepReminders { it + (recipe.id to reminder.at) }
    val str = stringsFor(_uiState.value.language)
    if (!TimerNotifications.prepEnabled(app)) return emitToast(str.prepReminderNoNotifToast)
    _snackbarEvents.tryEmit(
      SnackbarMessage(
        text = str.prepReminderSetToast(str.reminderMoment(reminder.clock, reminder.inDays)),
        actionLabel = str.undoBtn,
        onAction = { cancelPrepReminder(recipe.id) }
      )
    )
  }

  fun cancelPrepReminder(recipeId: String) {
    TimerAlarmScheduler.cancelPrepReminder(getApplication<Application>(), recipeId)
    changePrepReminders { it - recipeId }
  }

  private fun changePrepReminders(change: (Map<String, Long>) -> Map<String, Long>) {
    val now = System.currentTimeMillis()
    updateState(
      persistBlock = { s -> db.setSetting(PrepReminders.KEY, PrepReminders.encode(s.prepReminders)) }
    ) { s -> s.copy(prepReminders = change(s.prepReminders.filterValues { it > now })) }
  }

  fun setProfileOpen(open: Boolean) {
    _uiState.value = _uiState.value.copy(isProfileOpen = open)
  }

  fun setInStoreModeOpen(open: Boolean) {
    _uiState.value = _uiState.value.copy(isInStoreModeOpen = open)
  }

  fun setPromoForDishes(entry: PromoWithUsage?) {
    _uiState.value = _uiState.value.copy(promoForDishesSheet = entry)
  }

  // ------------------------------------------------------------------ full-screen catalog

  /**
   * Opens the full-screen catalog. [initialQuery] carries over what the user already typed (the
   * pantry search box), so a product that is not in the pantry yet is one tap away instead of
   * being typed twice.
   */
  fun openCatalog(target: CatalogTarget, initialQuery: String = "") {
    val trimmed = initialQuery.trim()
    _uiState.update { s ->
      s.copy(
        activeCatalogTarget = target,
        catalogQuery = trimmed,
        catalogSelectedAisle = null,
        catalogOnlyPromos = false,
        catalogStoreFilter = null,
        catalogResults = emptyList(),
        isSearchingCatalog = trimmed.length >= CATALOG_MIN_QUERY_LENGTH,
        // The old filter would hide the product the user is about to add once they come back.
        pantryQuery = if (target == CatalogTarget.PANTRY && trimmed.isNotEmpty()) "" else s.pantryQuery
      )
    }
    viewModelScope.launch {
      val saved = withContext(Dispatchers.IO) { db.loadUserCustomProducts() }
      _uiState.value = _uiState.value.copy(customProducts = saved)
      refreshCatalog(immediate = true)
    }
  }

  fun closeCatalog() {
    catalogSearchJob?.cancel()
    catalogSearchJob = null
    _uiState.value = _uiState.value.copy(
      activeCatalogTarget = null,
      catalogQuery = "",
      catalogSelectedAisle = null,
      catalogOnlyPromos = false,
      catalogStoreFilter = null,
      catalogResults = emptyList(),
      isSearchingCatalog = false
    )
  }

  fun setCatalogQuery(q: String) {
    if (_uiState.value.catalogQuery == q) return
    _uiState.value = _uiState.value.copy(
      catalogQuery = q,
      isSearchingCatalog = q.trim().length >= CATALOG_MIN_QUERY_LENGTH
    )
    refreshCatalog()
  }

  fun setCatalogStoreFilter(storeId: String?) {
    _uiState.value = _uiState.value.copy(catalogStoreFilter = storeId)
    refreshCatalog(immediate = true)
  }

  fun toggleCatalogOnlyPromos() {
    _uiState.value = _uiState.value.copy(catalogOnlyPromos = !_uiState.value.catalogOnlyPromos)
    refreshCatalog(immediate = true)
  }

  fun setCatalogSelectedAisle(aisle: AisleCategory?) {
    _uiState.value = _uiState.value.copy(catalogSelectedAisle = aisle)
    refreshCatalog(immediate = true)
  }

  /** Same words, no filters: the way out of "nothing found". */
  fun searchCatalogEverywhere() {
    _uiState.value = _uiState.value.copy(
      catalogSelectedAisle = null,
      catalogStoreFilter = null,
      catalogOnlyPromos = false
    )
    refreshCatalog(immediate = true)
  }

  private var catalogSearchJob: Job? = null

  private fun refreshCatalog(immediate: Boolean = false) {
    if (_uiState.value.activeCatalogTarget == null) return
    catalogSearchJob?.cancel()
    catalogSearchJob = viewModelScope.launch {
      if (!immediate) delay(CATALOG_SEARCH_DEBOUNCE_MS)
      runCatalogSearch()
    }
  }

  /**
   * Everything the catalog shows is assembled offline from the bundled 155k-product extract, the
   * leaflet promos and the user's own saved products, so the list is on screen before the next
   * keystroke. Only the missing photos are then filled in over the network, in place.
   */
  private suspend fun runCatalogSearch() {
    val snapshot = _uiState.value
    val rawQuery = snapshot.catalogQuery.trim()

    val results = if (rawQuery.length >= CATALOG_MIN_QUERY_LENGTH) {
      val (cleanName, naturalQty) = ProductSearchEngine.parseNaturalInput(rawQuery)
      val searchText = cleanName.ifBlank { rawQuery }
      val built = withContext(Dispatchers.IO) {
        val branded = offRepo.searchBundledProductsByQuery(searchText, limit = 24)
        val saved = db.loadUserCustomProducts()
        ProductSearchEngine.buildCatalogResults(
          query = searchText,
          storeFilter = snapshot.catalogStoreFilter,
          onlyPromos = snapshot.catalogOnlyPromos,
          allPromos = snapshot.promos,
          catalog = SeedCatalog.ingredients,
          brandedMatches = branded,
          customProducts = saved,
          lang = snapshot.language
        )
      }
      val withQty = if (naturalQty == null) {
        built
      } else {
        // "Булочки для бургерів 4 шт" — the typed amount belongs to the hand-written row.
        built.map { v ->
          if (v.sourceKind == CatalogSourceKind.USER_CUSTOM && v.key.startsWith("custom:")) {
            v.copy(packQty = naturalQty.first, packUnit = naturalQty.second)
          } else {
            v
          }
        }
      }
      val aisle = snapshot.catalogSelectedAisle
      if (aisle == null) withQty else withQty.filter { it.aisle == aisle }
    } else {
      withContext(Dispatchers.Default) { buildCatalogBrowseRows(snapshot) }
    }

    val withPhotos = withFallbackPhotos(results)
    if (_uiState.value.activeCatalogTarget == null) return
    _uiState.value = _uiState.value.copy(catalogResults = withPhotos, isSearchingCatalog = false)

    // Real Open Food Facts photos pop in afterwards and stay cached in SQLite forever.
    val missingEans = withPhotos.take(CATALOG_IMAGE_PREFETCH)
      .filter { it.imageUrl.isBlank() }
      .mapNotNull { it.ean?.takeIf { e -> e.isNotBlank() } }
    if (missingEans.isEmpty()) return
    // Open Food Facts asks not to be searched while somebody types: only what the user stops at is looked up.
    delay(CATALOG_PHOTO_PAUSE_MS)

    val photos = withContext(Dispatchers.IO) { offRepo.enrichProductImagesOnline(missingEans) }
    if (photos.isEmpty() || _uiState.value.activeCatalogTarget == null) return
    _uiState.value = _uiState.value.copy(
      catalogResults = _uiState.value.catalogResults.map { v ->
        val url = v.ean?.let { photos[it] }.orEmpty()
        if (v.imageUrl.isBlank() && url.isNotBlank()) v.copy(imageUrl = url) else v
      }
    )
  }

  /**
   * Fills in the rows that have no picture of their own (deals, loose produce, weighed staples, every
   * canonical generic) with the clean studio photo of their ingredient.
   */
  private fun withFallbackPhotos(variants: List<CatalogItemVariant>): List<CatalogItemVariant> = variants.map { v ->
    if (v.imageUrl.isNotBlank()) return@map v
    val url = CanonicalPhotoCatalog.photoUrlFor(v.ingredientId)
    if (url.isBlank()) v else v.copy(imageUrl = url)
  }

  /** The catalog with an empty search box: the user's own products, the best deals, the staples. */
  private fun buildCatalogBrowseRows(s: KitchenUiState): List<CatalogItemVariant> {
    val aisle = s.catalogSelectedAisle
    val candidates = LiveCatalogSync
      .foldBoxes(s.promos.filter { s.catalogStoreFilter == null || it.storeId == s.catalogStoreFilter })
      .map { catalogVariantOf(it) }
      .filter { aisle == null || it.aisle == aisle }
    // Each deal's place in its own store's leaflet, so stores take turns instead of the first one in
    // the feed filling the whole screen.
    val seenPerStore = HashMap<String?, Int>()
    val turnOf = candidates.map { v -> seenPerStore.merge(v.storeId, 1, Int::plus) ?: 1 }
    val promoRows = candidates.indices
      .sortedWith(
        // Deals the leaflet states a discount for come first. Many print no price without the deal, so
        // the rest have nothing to rank them by: priced ones ahead of "cena w gazetce" boxes, stores in turn.
        compareByDescending<Int> { candidates[it].promo?.effectiveDiscountPercent ?: 0 }
          .thenByDescending { candidates[it].promo?.isMultiBuy == true }
          .thenByDescending { candidates[it].promo?.hasPrice == true }
          .thenBy { turnOf[it] }
      )
      .map { candidates[it] }

    if (s.catalogOnlyPromos || s.catalogStoreFilter != null) {
      return promoRows
    }

    val generics = SeedCatalog.ingredients
      .asSequence()
      .filter { aisle == null || it.aisle == aisle }
      .map { ing ->
        CatalogItemVariant(
          key = "generic:${ing.id}",
          sourceKind = CatalogSourceKind.CANONICAL_GENERIC,
          ingredientId = ing.id,
          namePl = ing.namePl,
          nameUk = ing.nameUk,
          aisle = ing.aisle,
          packQty = ing.typicalPackQty,
          packUnit = ing.defaultUnit,
          estimatedPricePln = ing.referencePackPricePln,
          imageUrl = ing.imageUrl,
          nameEn = ing.nameEn,
          nameRu = ing.nameRu
        )
      }

    if (aisle != null) {
      return promoRows + generics.toList()
    }
    return (
      s.customProducts.take(8) +
        promoRows.take(CATALOG_BROWSE_PROMO_LIMIT) +
        generics.take(CATALOG_BROWSE_STAPLE_LIMIT).toList()
      ).distinctBy { it.key }
  }

  private fun catalogVariantOf(promo: StorePromo): CatalogItemVariant {
    val canonical = SeedCatalog.ingredient(promo.ingredientId)
    return CatalogItemVariant(
      key = "promo:${promo.id}",
      sourceKind = CatalogSourceKind.STORE_PROMO,
      ingredientId = promo.ingredientId.ifBlank { null },
      namePl = promo.productTitlePl,
      nameUk = promo.productTitleUk.ifBlank { promo.productTitlePl },
      aisle = canonical?.aisle ?: AisleCategory.PANTRY_SPICES,
      packQty = promo.packQty,
      packUnit = promo.packUnit,
      storeId = promo.storeId,
      promo = promo,
      estimatedPricePln = if (promo.hasPrice) promo.promoPrice else canonical?.referencePackPricePln ?: 0.0,
      imageUrl = promo.imageUrl,
      nameEn = promo.productTitleEn,
      nameRu = promo.productTitleRu
    )
  }

  // ------------------------------------------------------------------ catalog `− N +` counters

  /** One more pack of [variant] in the list the catalog is filling, without closing it. */
  fun incrementCatalogVariant(variant: CatalogItemVariant) {
    val target = _uiState.value.activeCatalogTarget ?: return
    if (variant.sourceKind == CatalogSourceKind.USER_CUSTOM) rememberUserCustomProduct(variant)
    updateState(
      syncCloud = true,
      persistBlock = { s ->
        when (target) {
          CatalogTarget.SHOPPING -> db.replaceShopping(s.shoppingList)
          CatalogTarget.PANTRY -> db.replacePantry(s.pantry)
        }
      }
    ) { s ->
      when (target) {
        CatalogTarget.SHOPPING -> s.copy(shoppingList = s.shoppingPlusPack(variant))
        // Onto what is really there; an amount in other units ("3 pieces") keeps its own row.
        CatalogTarget.PANTRY -> s.copy(pantry = KitchenEngine.mergeIntoPantry(s.pantry, catalogPantryItem(variant, null)))
      }
    }
  }

  fun deleteCatalogVariantWithUndo(variant: CatalogItemVariant) {
    val s = _uiState.value
    when (s.activeCatalogTarget) {
      CatalogTarget.SHOPPING -> s.findCatalogShoppingMatch(variant)?.let { deleteShoppingItemWithUndo(it) }
      CatalogTarget.PANTRY -> s.findCatalogPantryMatch(variant)?.let { deletePantryItemWithUndo(it) }
      null -> Unit
    }
  }

  fun setCatalogVariantExactQty(variant: CatalogItemVariant, qty: Double, unit: UnitCode) {
    val target = _uiState.value.activeCatalogTarget ?: return
    if (qty <= 0.0) {
      deleteCatalogVariantWithUndo(variant)
      return
    }
    if (variant.sourceKind == CatalogSourceKind.USER_CUSTOM) rememberUserCustomProduct(variant)
    val rounded = KitchenEngine.roundQty(qty)
    updateState(
      syncCloud = true,
      persistBlock = { s ->
        when (target) {
          CatalogTarget.SHOPPING -> db.replaceShopping(s.shoppingList)
          CatalogTarget.PANTRY -> db.replacePantry(s.pantry)
        }
      }
    ) { s ->
      when (target) {
        CatalogTarget.SHOPPING -> {
          val existing = s.findCatalogShoppingMatch(variant)
          val updated = catalogShoppingItem(variant, existing).copy(
            neededQty = rounded,
            unitCode = unit.id,
            buyPackQty = rounded,
            buyPackUnitCode = unit.id
          )
          s.copy(
            shoppingList = if (existing == null) s.shoppingList + updated
            else s.shoppingList.map { if (it.id == existing.id) updated else it }
          )
        }
        CatalogTarget.PANTRY -> {
          val existing = s.findCatalogPantryMatch(variant)
          val updated = KitchenEngine.withQuantity(catalogPantryItem(variant, existing), rounded, unit)
          s.copy(
            pantry = if (existing == null) s.pantry + updated
            else s.pantry.map { if (it.id == existing.id) updated else it }
          )
        }
      }
    }
  }

  private fun catalogPantryItem(variant: CatalogItemVariant, existing: PantryItem?): PantryItem {
    val base = existing ?: PantryItem(
      id = "pan-${UUID.randomUUID()}",
      ingredientId = variant.ingredientId,
      namePl = variant.namePl,
      nameUk = variant.nameUk.ifBlank { variant.namePl },
      quantity = variant.packQty,
      unitCode = variant.packUnit.id,
      aisleId = variant.aisle.id,
      stockedAt = System.currentTimeMillis(),
      nameEn = variant.nameEn,
      nameRu = variant.nameRu
    )
    return base.copy(
      ingredientId = variant.ingredientId ?: base.ingredientId,
      namePl = variant.namePl,
      nameUk = variant.nameUk.ifBlank { variant.namePl },
      aisleId = variant.aisle.id,
      updatedAt = System.currentTimeMillis(),
      imageUrl = OfferPictures.lastingInstead(variant.imageUrl, before = base.imageUrl),
      nameEn = variant.nameEn.ifBlank { base.nameEn },
      nameRu = variant.nameRu.ifBlank { base.nameRu }
    )
  }

  /** Keeps a hand-typed product 1:1 so the next shop offers it again with one tap. */
  private fun rememberUserCustomProduct(variant: CatalogItemVariant) {
    val id = variant.key.substringAfter(':').ifBlank { return }
    viewModelScope.launch {
      withContext(Dispatchers.IO) {
        orTellNotSaved {
          db.saveUserCustomProduct(
            id = id,
            namePl = variant.namePl,
            nameUk = variant.nameUk.ifBlank { variant.namePl },
            unitCode = variant.packUnit.id,
            typicalQty = variant.packQty,
            aisleId = variant.aisle.id,
            imageUrl = OfferPictures.lasting(variant.imageUrl)
          )
        }
      }
      val saved = withContext(Dispatchers.IO) { db.loadUserCustomProducts() }
      _uiState.value = _uiState.value.copy(customProducts = saved)
    }
  }

  // ------------------------------------------------------------------ multi-store split

  fun setMultiStoreSplitEnabled(enabled: Boolean) {
    updateState(
      persistBlock = { db.setSetting(KEY_MULTI_STORE_SPLIT, enabled.toString()) }
    ) { s ->
      s.copy(
        isMultiStoreSplitEnabled = enabled,
        activeShoppingStoreTab = if (enabled) s.activeShoppingStoreTab else null
      )
    }
  }

  fun toggleSplitAllowedStore(storeId: String) {
    updateState(
      persistBlock = { s -> db.setSetting(KEY_SPLIT_ALLOWED_STORES, s.splitAllowedStoreIds.joinToString(",")) }
    ) { s ->
      val next = if (storeId in s.splitAllowedStoreIds) {
        // At least one shop has to stay, otherwise there is nothing to split across.
        (s.splitAllowedStoreIds - storeId).ifEmpty { s.splitAllowedStoreIds }
      } else {
        s.splitAllowedStoreIds + storeId
      }
      s.copy(splitAllowedStoreIds = next)
    }
  }

  fun setActiveShoppingStoreTab(storeId: String?) {
    _uiState.value = _uiState.value.copy(activeShoppingStoreTab = storeId)
  }

  fun handleSystemBack(): Boolean {
    val s = _uiState.value
    return when {
      s.activeCatalogTarget != null -> {
        when {
          s.catalogQuery.isNotEmpty() -> setCatalogQuery("")
          s.catalogSelectedAisle != null -> setCatalogSelectedAisle(null)
          s.catalogOnlyPromos || s.catalogStoreFilter != null -> {
            _uiState.value = s.copy(catalogOnlyPromos = false, catalogStoreFilter = null)
            refreshCatalog(immediate = true)
          }
          else -> closeCatalog()
        }
        true
      }
      s.activeScannerMode != null -> {
        when {
          s.barcodeAppendsToReceipt && s.parsedReceipt != null -> {
            _uiState.value = s.copy(
              activeScannerMode = ScannerMode.RECEIPT,
              barcodeAppendsToReceipt = false,
              scannedBarcodeCode = null,
              scannedBarcodeProduct = null
            )
          }
          s.isAddingToReceipt -> {
            receiptJob?.cancel()
            _uiState.value = s.copy(isAddingToReceipt = false, isScannerBusy = false)
          }
          s.parsedReceipt != null || s.scannedBarcodeCode != null || s.produceClassification != null -> {
            resetCurrentScanResult()
            if (s.activeScannerMode == ScannerMode.RECEIPT && s.parsedReceipt != null) offerReceiptBack(s.parsedReceipt)
          }
          else -> closeScanner()
        }
        true
      }
      s.isCookingStepsOpen -> {
        closeCookingSteps()
        true
      }
      s.openedRecipeId != null -> {
        closeRecipe()
        true
      }
      s.promoForDishesSheet != null -> {
        setPromoForDishes(null)
        true
      }
      s.isInStoreModeOpen -> {
        setInStoreModeOpen(false)
        true
      }
      s.isProfileOpen -> {
        setProfileOpen(false)
        true
      }
      s.activeTab != AppTab.COOK -> {
        selectTab(AppTab.COOK)
        true
      }
      else -> false
    }
  }

  // Preferences
  fun setLanguage(lang: AppLanguage) {
    updateState(
      persistBlock = { db.setSetting(SpizarniaDatabase.KEY_LANGUAGE, lang.code) }
    ) { it.copy(language = lang) }
  }

  fun selectStore(storeId: String) {
    updateState(
      persistBlock = { s ->
        db.setSetting(SpizarniaDatabase.KEY_SELECTED_STORE, storeId)
        db.replaceShopping(s.shoppingList)
      }
    ) { current ->
      current.copy(
        selectedStoreId = storeId,
        promoStoreId = null,
        shoppingList = KitchenEngine.rebindShoppingPromos(current.shoppingList, current.promos, storeId, SeedCatalog.ingredients)
      )
    }
  }

  fun setRemindersInApp(enabled: Boolean) {
    updateState(
      persistBlock = { db.setSetting(SpizarniaDatabase.KEY_REMINDERS_IN_APP, enabled.toString()) }
    ) { it.copy(remindersInApp = enabled, isCheckupOpen = it.isCheckupOpen && enabled) }
    refreshCheckups()
  }

  /** Turns the daily pantry notification on or off (the permission is asked by the screen first). */
  fun setRemindersPush(enabled: Boolean) {
    val hour = _uiState.value.remindersHour
    updateState(
      persistBlock = { db.setSetting(SpizarniaDatabase.KEY_REMINDERS_PUSH, enabled.toString()) }
    ) { it.copy(remindersPush = enabled) }
    PantryReminderScheduler.apply(getApplication(), enabled, hour, replace = true)
  }

  fun setRemindersHour(hour: Int) {
    val clean = hour.coerceIn(0, 23)
    val on = _uiState.value.remindersPush
    updateState(
      persistBlock = { db.setSetting(SpizarniaDatabase.KEY_REMINDERS_HOUR, clean.toString()) }
    ) { it.copy(remindersHour = clean) }
    if (on) PantryReminderScheduler.apply(getApplication(), true, clean, replace = true)
  }

  /** Turns daily store-promotion notifications on or off (permission is asked by the screen first). */
  fun setPromoAlertsPush(enabled: Boolean) {
    val hour = _uiState.value.promoAlertsHour
    updateState(
      persistBlock = { db.setSetting(SpizarniaDatabase.KEY_PROMO_ALERTS_PUSH, enabled.toString()) }
    ) { it.copy(promoAlertsPush = enabled) }
    PromoAlertScheduler.apply(getApplication(), enabled, hour, replace = true)
  }

  fun setPromoAlertsHour(hour: Int) {
    val clean = hour.coerceIn(8, 21)
    val on = _uiState.value.promoAlertsPush
    updateState(
      persistBlock = { db.setSetting(SpizarniaDatabase.KEY_PROMO_ALERTS_HOUR, clean.toString()) }
    ) { it.copy(promoAlertsHour = clean) }
    if (on) PromoAlertScheduler.apply(getApplication(), true, clean, replace = true)
  }

  fun togglePromoAlertStore(storeId: String) {
    val current = _uiState.value.promoAlertStoreIds
    val next = when {
      storeId in current && current.size > 1 -> current - storeId
      storeId !in current -> current + storeId
      else -> current
    }
    if (next == current) return
    updateState(
      persistBlock = { db.setSetting(SpizarniaDatabase.KEY_PROMO_ALERTS_STORES, PromoAlertPicker.encodeIdSet(next)) }
    ) { it.copy(promoAlertStoreIds = next) }
  }

  fun setSharesBarcodeNames(isOn: Boolean) = updateState(
    persistBlock = { db.setSetting(KEY_SHARES_BARCODE_NAMES, isOn.toString()) }
  ) { it.copy(sharesBarcodeNames = isOn) }

  fun setHouseholdSize(size: Int) {
    val clean = size.coerceIn(1, 5)
    updateState(
      persistBlock = { db.setSetting(SpizarniaDatabase.KEY_HOUSEHOLD_SIZE, clean.toString()) }
    ) { it.copy(householdSize = clean) }
    refreshCheckups()
  }

  // Pantry check-up: "is it finished?"
  fun openCheckup() {
    if (_uiState.value.checkupItems.isEmpty()) return
    _uiState.value = _uiState.value.copy(isCheckupOpen = true)
  }

  fun closeCheckup(allDone: Boolean = false) {
    val snap = _uiState.value
    if (!snap.isCheckupOpen) return
    _uiState.value = snap.copy(isCheckupOpen = false)
    if (allDone) {
      _snackbarEvents.tryEmit(SnackbarMessage(text = stringsFor(snap.language).checkupAllDoneToast))
    }
  }

  /**
   * Records the user's [answer] about one product. "Finished" and "thrown away" take it out of the
   * pantry (with an undo toast); "finished" can also put it on the shopping list.
   */
  fun answerCheckup(itemId: String, answer: CheckupAnswer, addToShopping: Boolean = false) {
    val snap = _uiState.value
    val checkup = snap.checkupItems.firstOrNull { it.item.id == itemId } ?: return
    if (snap.pantry.none { it.id == itemId }) return
    val now = System.currentTimeMillis()
    // A "finished" answer teaches the app how fast this household uses the product up.
    val learned = if (answer == CheckupAnswer.FINISHED) {
      UsageStats.observationFor(checkup, now, snap.householdSize, catalogById, snap.usageLog)
    } else null
    updateState(
      syncCloud = true,
      persistBlock = { s ->
        db.replacePantry(s.pantry)
        db.replaceUsage(s.usageLog)
      }
    ) { s ->
      s.copy(
        pantry = PantryCheckup.applyAnswer(s.pantry, checkup, answer, now, s.householdSize, catalogById, s.usageLog),
        usageLog = if (learned == null) s.usageLog else UsageStats.trimmed(s.usageLog + learned)
      )
    }
    if (answer == CheckupAnswer.FINISHED || answer == CheckupAnswer.WASTED) {
      val listBefore = _uiState.value.shoppingList
      if (addToShopping && answer == CheckupAnswer.FINISHED) addLowStockItemToShopping(checkup.item)
      val listAfter = _uiState.value.shoppingList
      val str = stringsFor(snap.language)
      _snackbarEvents.tryEmit(
        SnackbarMessage(
          text = if (answer == CheckupAnswer.FINISHED) {
            str.toastCheckupFinished(checkup.item.displayName(snap.language))
          } else {
            str.toastCheckupWasted(checkup.item.displayName(snap.language))
          },
          actionLabel = str.undoBtn,
          onAction = { undoCheckup(checkup.item, learned?.id, listBefore, listAfter) }
        )
      )
    }
  }

  /** Takes back all an answer did: the product, what it taught about it, and the purchase it added. */
  private fun undoCheckup(item: PantryItem, learnedId: String?, listBefore: List<ShoppingItem>, listAfter: List<ShoppingItem>) {
    restorePantryItem(item)
    updateState(
      syncCloud = true,
      persistBlock = { s ->
        db.replaceUsage(s.usageLog)
        db.replaceShopping(s.shoppingList)
      }
    ) { s ->
      s.copy(
        usageLog = s.usageLog.filterNot { it.id == learnedId },
        shoppingList = ListUndo.shopping(s.shoppingList, listBefore, listAfter)
      )
    }
  }

  /** Forgets what was learned about this household; the table's starting values apply again. */
  fun resetLearning() {
    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replaceUsage(s.usageLog) }
    ) { it.copy(usageLog = emptyList()) }
    refreshCheckups()
    emitToast(stringsFor(_uiState.value.language).toastLearningReset)
  }

  fun setKeepScreenOn(enabled: Boolean) {
    updateState(
      persistBlock = { db.setSetting(SpizarniaDatabase.KEY_KEEP_SCREEN_ON, enabled.toString()) }
    ) { it.copy(keepScreenOn = enabled) }
  }

  // Cook / Recipes
  fun setRecipeSearch(query: String) {
    updateRecipeFilters { it.copy(recipeSearch = query) }
  }

  fun setRecipeSegment(segment: RecipeSegment) {
    updateRecipeFilters { it.copy(recipeSegment = segment, hasUserPickedSegment = true) }
  }

  fun toggleRecipeCuisine(cuisine: RecipeCuisine) {
    updateRecipeFilters { s ->
      val next = if (cuisine == RecipeCuisine.ALL) {
        emptySet()
      } else if (cuisine in s.selectedCuisines) {
        s.selectedCuisines - cuisine
      } else {
        s.selectedCuisines + cuisine
      }
      s.copy(selectedCuisines = next, hasUserPickedSegment = false)
    }
  }

  fun setRecipeTimeFilter(filter: RecipeTimeFilter) {
    updateRecipeFilters { s ->
      val next = if (s.selectedTimeFilter == filter && filter != RecipeTimeFilter.ANY) {
        RecipeTimeFilter.ANY
      } else {
        filter
      }
      s.copy(selectedTimeFilter = next, hasUserPickedSegment = false)
    }
  }

  /** Taps the dish type chip: the active one clears. */
  fun toggleRecipeCourse(courseId: String) {
    updateRecipeFilters { s ->
      s.copy(selectedCourse = if (s.selectedCourse == courseId) null else courseId, hasUserPickedSegment = false)
    }
  }

  /** Taps a meal chip (a RecipeVocab meal time): the active one clears. */
  fun toggleRecipeMealTime(mealTime: String) {
    updateRecipeFilters { s ->
      s.copy(selectedMealTime = if (s.selectedMealTime == mealTime) null else mealTime, hasUserPickedSegment = false)
    }
  }

  fun toggleRecipeTag(tag: String) {
    updateRecipeFilters { s ->
      val next = if (tag in s.selectedTags) s.selectedTags - tag else s.selectedTags + tag
      s.copy(selectedTags = next, hasUserPickedSegment = false)
    }
  }

  /**
   * The app came to the foreground: the meal slot (or the month, for the season bonus) may have
   * moved on since the lists were last sorted. Recomputes only when it did.
   */
  fun refreshMealSlot() {
    val now = clock()
    val slot = MealSlot.at(now.toLocalTime())
    val month = now.monthValue
    val state = _uiState.value
    if (!state.isLoaded) return
    val monthChanged = month != lastSortMonth
    lastSortMonth = month
    if (slot != state.currentMealSlot || monthChanged) {
      _uiState.update { it.copy(currentMealSlot = slot) }
      derivedTrigger.tryEmit(Unit)
    }
  }

  fun setRecipeSortOrder(order: RecipeSortOrder) {
    updateRecipeFilters { it.copy(recipeSortOrder = order) }
  }

  fun resetRecipeFilters() {
    updateRecipeFilters {
      it.copy(
        selectedCuisines = emptySet(),
        selectedTimeFilter = RecipeTimeFilter.ANY,
        selectedCourse = null,
        selectedMealTime = null,
        selectedTags = emptySet(),
        recipeSortOrder = RecipeSortOrder.PANTRY_BEST,
        hasUserPickedSegment = false
      )
    }
  }

  /** Nothing found: back to every dish, whatever hid them. */
  fun showAllRecipes() {
    updateRecipeFilters {
      it.copy(
        recipeSearch = "",
        selectedCuisines = emptySet(),
        selectedTimeFilter = RecipeTimeFilter.ANY,
        selectedCourse = null,
        selectedMealTime = null,
        selectedTags = emptySet(),
        recipeSegment = RecipeSegment.ALL,
        hasUserPickedSegment = true
      )
    }
  }

  fun toggleFavorite(recipeId: String) {
    updateState(
      persistBlock = { s ->
        val updated = s.recipes.firstOrNull { it.id == recipeId }
        if (updated != null) {
          db.setRecipeFavorite(recipeId, updated.isFavorite)
        }
      }
    ) { s ->
      s.copy(
        recipes = s.recipes.map {
          if (it.id == recipeId) it.copy(isFavorite = !it.isFavorite) else it
        }
      )
    }
  }

  /** Puts what [eval]'s dish is short of [detail]'s product on the list, or takes that back. */
  fun toggleRecipeIngredientInShopping(eval: RecipeEvaluation, detail: IngredientEval) {
    if (detail.missingQty <= 0.0) return
    var gone: ShoppingItem? = null
    updateState(
      syncCloud = true,
      persistBlock = ::persistListWithNeeds
    ) { s ->
      if (s.dishNeeds.isOnList(eval, detail, s.shoppingList)) {
        val r = s.dishNeeds.remove(eval, detail, s.shoppingList, s.selectedStorePromos, SeedCatalog.ingredients)
        gone = r.gone
        s.copy(shoppingList = r.shopping, dishNeeds = r.needs)
      } else {
        gone = null
        val a = s.dishNeeds.add(eval, DishNeeds.linesLike(eval, detail), s.shoppingList, s.selectedStorePromos, SeedCatalog.ingredients)
        s.copy(shoppingList = a.shopping, dishNeeds = a.needs)
      }
    }
    gone?.let { showShoppingDeleted(it) }
  }

  private suspend fun persistListWithNeeds(s: KitchenUiState) {
    db.replaceShopping(s.shoppingList)
    db.setSetting(KEY_DISH_NEEDS, DishNeeds.encode(s.dishNeeds))
  }

  fun addMissingFromRecipeToShopping(recipe: Recipe, servings: Int = recipe.baseServings) {
    var added = 0
    updateState(
      syncCloud = true,
      persistBlock = ::persistListWithNeeds
    ) { s ->
      val eval = KitchenEngine.evaluateRecipe(recipe, s.pantry, s.selectedStorePromos, servings)
      val r = s.dishNeeds.addMissing(eval, s.shoppingList, s.selectedStorePromos, SeedCatalog.ingredients)
      added = r.addedCount
      s.copy(shoppingList = r.shopping, dishNeeds = r.needs)
    }
    if (added > 0) emitToast(stringsFor(_uiState.value.language).toastAddedToShopping(added))
  }

  /**
   * "Odejmij ze spiżarni" on the "Smacznego!" page: deducts what the summary shows, with the
   * cook's changes ([overrides]: ingredient key → amount taken, in the pantry item's unit), ends
   * the cooking session and offers "Cofnij", which puts the pantry, the list and the history back.
   */
  fun finishCookingAndDeduct(
    recipe: Recipe,
    servings: Int,
    addMissingToShopping: Boolean,
    addDepletedToShopping: Boolean,
    overrides: Map<String, Double> = emptyMap()
  ) {
    val snap = _uiState.value
    val tx = KitchenEngine.executeCookTransaction(
      recipe = recipe,
      servings = servings,
      pantry = snap.pantry,
      shopping = snap.shoppingList,
      storePromos = snap.selectedStorePromos,
      catalog = SeedCatalog.ingredients,
      addMissingToShopping = addMissingToShopping,
      addDepletedToShopping = addDepletedToShopping,
      overrides = overrides,
      dishNeeds = snap.dishNeeds
    )
    val nextPantry = PantryCheckup.afterUse(
      snap.pantry, tx.nextPantry, System.currentTimeMillis(), snap.householdSize, catalogById, snap.usageLog
    )

    // The dish is done: its session and timers end (a session of another dish is left alone).
    if (cookingStore.current()?.recipeId == recipe.id) cookingStore.replace(null)
    updateState(
      syncCloud = true,
      persistBlock = { s ->
        db.replacePantry(s.pantry)
        persistListWithNeeds(s)
        db.insertHistory(tx.historyEntry)
      }
    ) { s ->
      s.copy(
        openedRecipeId = null,
        isCookingStepsOpen = false,
        cookingSession = cookingStore.current(),
        pantry = nextPantry,
        shoppingList = tx.nextShopping,
        dishNeeds = tx.nextNeeds,
        history = listOf(tx.historyEntry) + s.history.take(29)
      )
    }
    persistCookingModeOpen()

    val str = stringsFor(snap.language)
    _snackbarEvents.tryEmit(
      SnackbarMessage(
        text = str.toastCooked(recipe.title(snap.language), tx.deductedCount, tx.addedToShoppingCount),
        actionLabel = str.undoBtn,
        onAction = { undoCooking(snap, nextPantry, tx.nextShopping, tx.nextNeeds, tx.historyEntry.id) }
      )
    )
  }

  /** "Cofnij" after finishing a dish: what it took and added is taken back, the history entry gone. */
  private fun undoCooking(
    before: KitchenUiState,
    pantryAfter: List<PantryItem>,
    shoppingAfter: List<ShoppingItem>,
    needsAfter: DishNeeds,
    historyId: String
  ) {
    updateState(
      syncCloud = true,
      persistBlock = { s ->
        db.replacePantry(s.pantry)
        persistListWithNeeds(s)
        db.deleteHistory(historyId)
      }
    ) { s ->
      s.copy(
        pantry = ListUndo.pantry(s.pantry, before.pantry, pantryAfter),
        shoppingList = ListUndo.shopping(s.shoppingList, before.shoppingList, shoppingAfter),
        dishNeeds = ListUndo.needs(s.dishNeeds, before.dishNeeds, needsAfter),
        history = s.history.filterNot { it.id == historyId }
      )
    }
  }

  /**
   * Saves a recipe from the editor: a new one, or an edit of an existing custom recipe (the id in
   * the draft). A new photo is stored on this phone only.
   */
  fun saveCustomRecipe(draft: CustomRecipeDraft, photo: RecipePhotoChange) {
    val snap = _uiState.value
    val existing = draft.recipeId?.let { id -> snap.recipes.firstOrNull { it.id == id && it.isCustom } }
    if (draft.recipeId != null && existing == null) return // deleted meanwhile (e.g. on another phone)
    val built = CustomRecipeBuilder.build(draft, existing, SeedCatalog.ingredients) {
      "$CUSTOM_RECIPE_PREFIX${UUID.randomUUID()}"
    } ?: return

    viewModelScope.launch {
      val imageUrl = when (photo) {
        RecipePhotoChange.Keep -> built.imageUrl
        RecipePhotoChange.Remove -> ""
        is RecipePhotoChange.Replace ->
          withContext(Dispatchers.IO) { writeRecipePhoto(built.id, photo.bitmap) } ?: built.imageUrl
      }
      val recipe = built.copy(imageUrl = imageUrl)
      if (existing != null && existing.imageUrl != imageUrl) deleteRecipePhotoFile(existing.imageUrl)

      updateState(
        syncCloud = true,
        persistBlock = { s -> s.recipes.firstOrNull { it.id == recipe.id }?.let { db.saveRecipe(it) } }
      ) { s ->
        // Keep the favourite mark as it is now; the editor never changes it.
        val favourite = s.recipes.firstOrNull { it.id == recipe.id }?.isFavorite ?: recipe.isFavorite
        s.copy(recipes = listOf(recipe.copy(isFavorite = favourite)) + s.recipes.filterNot { it.id == recipe.id })
      }
      emitToast(stringsFor(_uiState.value.language).toastRecipeSaved)
    }
  }

  fun deleteCustomRecipe(recipeId: String) {
    val removed = _uiState.value.recipes.firstOrNull { it.id == recipeId && it.isCustom } ?: return
    updateState(
      syncCloud = true,
      persistBlock = { db.deleteRecipe(recipeId) }
    ) { s ->
      s.copy(
        openedRecipeId = if (s.openedRecipeId == recipeId) null else s.openedRecipeId,
        recipes = s.recipes.filterNot { it.id == recipeId }
      )
    }
    deleteRecipePhotoFile(removed.imageUrl)
    if (recipeId in _uiState.value.recipeSubmissions) {
      saveSubmissions(_uiState.value.recipeSubmissions - recipeId)
    }
  }

  /**
   * Offers a custom recipe for everyone. Only its title, ingredients and steps travel (no photo,
   * no name, no family); it reaches other phones only if the moderator accepts it and merges it
   * into the signed content pack.
   */
  fun offerRecipeForEveryone(recipeId: String, consent: Boolean) {
    val snap = _uiState.value
    val str = stringsFor(snap.language)
    val recipe = snap.recipes.firstOrNull { it.id == recipeId && it.isCustom } ?: return
    if (!consent || snap.isSubmittingRecipe) return
    if (!RecipeSubmissionRules.check(recipe).canSend) {
      emitToast(str.offerRecipeFixFirst)
      return
    }
    _uiState.update { it.copy(isSubmittingRecipe = true) }
    viewModelScope.launch {
      val result = withContext(Dispatchers.IO) {
        community.submitRecipe(RecipeSubmissionRules.payload(recipe), snap.language.code, consent = true)
      }
      _uiState.update { it.copy(isSubmittingRecipe = false) }
      when (result) {
        is CommunityClient.SubmitResult.Sent -> {
          val entry = RecipeSubmission(recipeId = recipe.id, suggestionId = result.id, sentAt = System.currentTimeMillis())
          saveSubmissions(_uiState.value.recipeSubmissions + (recipe.id to entry))
          emitToast(str.offerRecipeSent)
        }
        CommunityClient.SubmitResult.Rejected -> emitToast(str.suggestionRejected)
        CommunityClient.SubmitResult.RateLimited -> emitToast(str.suggestionRateLimited)
        CommunityClient.SubmitResult.Failed -> emitToast(str.suggestionFailed)
      }
    }
  }

  /** Asks the server about offers still waiting; at most every [SUBMISSION_CHECK_INTERVAL_MS]. */
  private suspend fun refreshSubmissionStatuses() {
    val now = System.currentTimeMillis()
    if (now - lastSubmissionCheckAt < SUBMISSION_CHECK_INTERVAL_MS) return
    val snap = _uiState.value
    val publishedIds = snap.recipes.asSequence().filter { !it.isCustom }.map { it.id }.toSet()
    val waiting = snap.recipeSubmissions.values.filter {
      it.status == RecipeSubmission.STATUS_PENDING ||
        (it.status == RecipeSubmission.STATUS_ACCEPTED && it.packRecipeId !in publishedIds)
    }
    lastSubmissionCheckAt = now
    if (waiting.isEmpty()) return
    val remote = withContext(Dispatchers.IO) { community.fetchStatuses(waiting.map { it.suggestionId }) } ?: return
    val current = _uiState.value.recipeSubmissions
    var changed = false
    val updated = current.mapValues { (_, sub) ->
      val r = remote[sub.suggestionId] ?: return@mapValues sub
      if (r.status == sub.status && r.packRecipeId == sub.packRecipeId) return@mapValues sub
      changed = true
      sub.copy(status = r.status, packRecipeId = r.packRecipeId ?: sub.packRecipeId)
    }
    if (changed) saveSubmissions(updated)
  }

  private fun saveSubmissions(items: Map<String, RecipeSubmission>) {
    _uiState.update { it.copy(recipeSubmissions = items) }
    viewModelScope.launch(Dispatchers.IO) {
      orTellNotSaved {
        persistMutex.withLock { submissionStore.save(_uiState.value.recipeSubmissions.values.sortedBy { it.sentAt }) }
      }
    }
  }

  /** Writes a dish photo under files/recipe_photos and returns its file:// URL (a new name each time). */
  private fun writeRecipePhoto(recipeId: String, bitmap: Bitmap): String? = runCatching {
    val dir = File(getApplication<Application>().filesDir, RECIPE_PHOTO_DIR).apply { mkdirs() }
    val file = File(dir, "$recipeId-${System.currentTimeMillis()}.jpg")
    file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out) }
    "file://${file.absolutePath}"
  }.getOrNull()

  /** Removes a photo this app stored; any other URL (or none) is left alone. */
  private fun deleteRecipePhotoFile(imageUrl: String) {
    if (!imageUrl.startsWith("file://")) return
    val dir = File(getApplication<Application>().filesDir, RECIPE_PHOTO_DIR)
    val file = File(imageUrl.removePrefix("file://"))
    if (file.parentFile?.canonicalPath != dir.canonicalPath) return
    viewModelScope.launch(Dispatchers.IO) { runCatching { file.delete() } }
  }

  // Pantry actions
  fun setPantryQuery(query: String) {
    _uiState.value = _uiState.value.copy(pantryQuery = query)
  }

  fun addPantryItem(rawName: String, qty: Double, unit: UnitCode, explicitAisle: AisleCategory? = null) {
    val trimmed = rawName.trim()
    if (trimmed.isEmpty() || qty <= 0.0) return

    val canonical = KitchenEngine.resolveCanonical(trimmed, SeedCatalog.ingredients)
    val incoming = PantryItem(
      id = "pan-${UUID.randomUUID()}",
      ingredientId = canonical?.id,
      namePl = canonical?.namePl ?: trimmed,
      nameUk = canonical?.nameUk ?: trimmed,
      quantity = qty,
      unitCode = unit.id,
      aisleId = (explicitAisle ?: canonical?.aisle ?: AisleCategory.PANTRY_SPICES).id,
      nameEn = canonical?.nameEn ?: if (_uiState.value.language == AppLanguage.EN) trimmed else "",
      nameRu = canonical?.nameRu ?: if (_uiState.value.language == AppLanguage.RU) trimmed else ""
    )

    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replacePantry(s.pantry) }
    ) { s ->
      s.copy(
        pantryQuery = "",
        pantry = KitchenEngine.mergeIntoPantry(s.pantry, incoming)
      )
    }
  }

  fun updatePantryItemExact(itemId: String, newQty: Double, newUnit: UnitCode) {
    if (newQty <= 0.0) {
      deletePantryItem(itemId)
      return
    }
    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replacePantry(s.pantry) }
    ) { s ->
      s.copy(
        pantry = s.pantry.map {
          if (it.id == itemId) KitchenEngine.withQuantity(it, newQty, newUnit) else it
        }
      )
    }
  }

  fun deletePantryItem(itemId: String) {
    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replacePantry(s.pantry) }
    ) { s ->
      s.copy(pantry = s.pantry.filterNot { it.id == itemId })
    }
  }

  fun deletePantryItemWithUndo(item: PantryItem) {
    val lang = _uiState.value.language
    val str = stringsFor(lang)
    deletePantryItem(item.id)
    _snackbarEvents.tryEmit(
      SnackbarMessage(
        text = str.toastPantryDeleted(item.displayName(lang)),
        actionLabel = str.undoBtn,
        onAction = { restorePantryItem(item) }
      )
    )
  }

  fun restorePantryItem(item: PantryItem) {
    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replacePantry(s.pantry) }
    ) { s ->
      if (s.pantry.any { it.id == item.id }) s
      else s.copy(pantry = KitchenEngine.mergeIntoPantry(s.pantry, item))
    }
  }

  fun addLowStockItemToShopping(item: PantryItem) {
    val canonical = SeedCatalog.ingredient(item.ingredientId)
    val restockQty = canonical?.typicalPackQty ?: (item.quantity * 2.0).coerceAtLeast(1.0)
    val restockUnit = canonical?.defaultUnit ?: item.unit
    val incoming = ShoppingItem(
      id = "shop-${UUID.randomUUID()}",
      ingredientId = item.ingredientId,
      namePl = item.namePl,
      nameUk = item.nameUk,
      neededQty = restockQty,
      unitCode = restockUnit.id,
      aisleId = item.aisleId,
      nameEn = item.nameEn.ifBlank { canonical?.nameEn.orEmpty() },
      nameRu = item.nameRu.ifBlank { canonical?.nameRu.orEmpty() }
    )
    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replaceShopping(s.shoppingList) }
    ) { s ->
      s.copy(
        shoppingList = KitchenEngine.mergeIntoShopping(
          s.shoppingList,
          incoming,
          s.selectedStorePromos,
          SeedCatalog.ingredients
        )
      )
    }
    emitToast(stringsFor(_uiState.value.language).toastAddedToShopping(1))
  }

  // Shopping List actions
  fun addQuickShoppingItem(rawInput: String) {
    val clean = rawInput.trim()
    if (clean.isEmpty()) return
    val canonical = KitchenEngine.resolveCanonical(clean, SeedCatalog.ingredients)
    val qty = canonical?.typicalPackQty ?: 1.0
    val unit = canonical?.defaultUnit ?: UnitCode.PCS
    addManualShoppingItem(clean, qty, unit)
  }

  fun addManualShoppingItem(rawName: String, qty: Double, unit: UnitCode) {
    val clean = rawName.trim()
    if (clean.isEmpty() || qty <= 0.0) return

    val canonical = KitchenEngine.resolveCanonical(clean, SeedCatalog.ingredients)
    val incoming = ShoppingItem(
      id = "shop-${UUID.randomUUID()}",
      ingredientId = canonical?.id,
      namePl = canonical?.namePl ?: clean,
      nameUk = canonical?.nameUk ?: clean,
      neededQty = qty,
      unitCode = unit.id,
      aisleId = (canonical?.aisle ?: AisleCategory.PANTRY_SPICES).id,
      nameEn = canonical?.nameEn ?: if (_uiState.value.language == AppLanguage.EN) clean else "",
      nameRu = canonical?.nameRu ?: if (_uiState.value.language == AppLanguage.RU) clean else ""
    )

    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replaceShopping(s.shoppingList) }
    ) { s ->
      s.copy(
        shoppingList = KitchenEngine.mergeIntoShopping(
          s.shoppingList,
          incoming,
          s.selectedStorePromos,
          SeedCatalog.ingredients
        )
      )
    }
  }

  /**
   * Picks one product out of a leaflet box, or puts it back. A row of the same ingredient that is
   * already on the list ("bread") becomes this product instead of a second one appearing next to it.
   */
  fun togglePromoVariant(promo: StorePromo) {
    val snap = _uiState.value
    val active = snap.shoppingList.filter { !it.isChecked }
    val picked = active.firstOrNull { it.attachedPromoId == promo.id }
    val plain = active.firstOrNull { !it.isStoreLocked && promo.ingredientId.isNotBlank() && it.ingredientId == promo.ingredientId }
    // A deal the app attached by itself is not the shopper's choice yet: picking it makes it one.
    if (picked != null && (picked.isStoreLocked || plain == null)) {
      deleteShoppingItemWithUndo(picked)
      return
    }
    if (plain == null) {
      addPromoToShopping(promo)
      return
    }
    val chosen = KitchenEngine.attachPromoAndPackSize(
      plain.copy(
        namePl = promo.productTitlePl,
        nameUk = promo.productTitleUk.ifBlank { promo.productTitlePl },
        attachedPromoId = promo.id,
        assignedStoreId = promo.storeId,
        isStoreLocked = true,
        imageUrl = OfferPictures.lasting(promo.imageUrl),
        nameEn = promo.productTitleEn,
        nameRu = promo.productTitleRu
      ),
      snap.promos.filter { it.storeId == promo.storeId },
      SeedCatalog.ingredients
    )
    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replaceShopping(s.shoppingList) }
    ) { s ->
      s.copy(shoppingList = s.shoppingList.map { if (it.id == plain.id) chosen else it })
    }
    emitToast(stringsFor(snap.language).toastAddedToShopping(1))
  }

  fun togglePromoInShopping(promo: StorePromo) {
    val snap = _uiState.value
    // Promos for products outside the recipe catalog have a blank ingredientId; match those by promo id only.
    val promoIngredientId = promo.ingredientId.ifBlank { null }
    val existing = snap.shoppingList.firstOrNull {
      !it.isChecked && (it.attachedPromoId == promo.id || (promoIngredientId != null && it.ingredientId == promoIngredientId))
    }
    // The row may be the shopper's own "Masło", not one this offer put there: it can be taken back.
    if (existing != null) {
      deleteShoppingItemWithUndo(existing)
      return
    }
    addPromoToShopping(promo)
  }

  private fun addPromoToShopping(promo: StorePromo) {
    val snap = _uiState.value
    val canonical = SeedCatalog.ingredient(promo.ingredientId)
    val incoming = ShoppingItem(
      id = "shop-${UUID.randomUUID()}",
      ingredientId = promo.ingredientId.ifBlank { null },
      namePl = promo.productTitlePl.ifBlank { canonical?.namePl.orEmpty() },
      nameUk = promo.productTitleUk.ifBlank { canonical?.nameUk.orEmpty() },
      neededQty = promo.packQty,
      unitCode = promo.packUnitCode,
      aisleId = canonical?.aisle?.id ?: AisleCategory.PANTRY_SPICES.id,
      attachedPromoId = promo.id,
      buyPackQty = promo.packQty,
      buyPackUnitCode = promo.packUnitCode,
      // The user picked this shop's deal explicitly, so the item stays with it. Pinning per item
      // (instead of switching the whole app over) is what lets a Biedronka and a Lidl deal coexist.
      assignedStoreId = promo.storeId,
      isStoreLocked = true,
      imageUrl = OfferPictures.lasting(promo.imageUrl),
      nameEn = promo.productTitleEn,
      nameRu = promo.productTitleRu
    )

    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replaceShopping(s.shoppingList) }
    ) { s ->
      s.copy(shoppingList = s.shoppingList + incoming)
    }
    emitToast(stringsFor(snap.language).toastAddedToShopping(1))
  }

  // ------------------------------------------------------------------ shopping row editing

  /** One step of this row: a promo pack, the catalog pack, or the unit's own sensible step. */
  fun stepFor(s: KitchenUiState, item: ShoppingItem): Pair<Double, UnitCode> {
    val promo = item.attachedPromoId?.let { pid -> s.promos.firstOrNull { it.id == pid } }
    if (promo != null && promo.packQty > 0.0) return promo.packQty to promo.packUnit
    val canonical = SeedCatalog.ingredient(item.ingredientId)
    if (canonical != null && canonical.typicalPackQty > 0.0 &&
      KitchenEngine.areUnitsCompatible(item.unit, canonical.defaultUnit)
    ) {
      return canonical.typicalPackQty to canonical.defaultUnit
    }
    return item.unit.smartStep to item.unit
  }

  private fun updateShoppingItemQty(itemId: String, qty: Double, unit: UnitCode) {
    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replaceShopping(s.shoppingList) }
    ) { s ->
      s.copy(
        shoppingList = s.shoppingList.map { item ->
          if (item.id != itemId) return@map item
          val rounded = KitchenEngine.roundQty(qty)
          val promo = item.attachedPromoId?.let { pid -> s.promos.firstOrNull { it.id == pid } }
          val changed = item.copy(neededQty = rounded, unitCode = unit.id)
          changed.copy(
            buyPackQty = if (promo != null) KitchenEngine.buyQtyUnder(changed, promo, SeedCatalog.ingredients) else rounded,
            buyPackUnitCode = if (promo != null) promo.packUnitCode else unit.id,
            updatedAt = System.currentTimeMillis()
          )
        }
      )
    }
  }

  /** One tap tops the basket up to the packs the till wants for "2+2 gratis" / "przy zakupie 2". */
  fun applyMultiBuyNudge(itemId: String, requiredPacks: Int) {
    if (requiredPacks <= 0) return
    val s = _uiState.value
    val item = s.shoppingList.firstOrNull { it.id == itemId } ?: return
    val promo = item.attachedPromoId?.let { pid -> s.promos.firstOrNull { it.id == pid } } ?: return
    updateShoppingItemQty(itemId, promo.packQty * requiredPacks, promo.packUnit)
  }

  fun updateShoppingItemDetails(
    itemId: String,
    newQty: Double,
    newUnit: UnitCode,
    assignedStoreId: String?,
    lockStore: Boolean
  ) {
    if (newQty <= 0.0) {
      _uiState.value.shoppingList.firstOrNull { it.id == itemId }?.let { deleteShoppingItemWithUndo(it) }
      return
    }
    updateShoppingItemQty(itemId, newQty, newUnit)
    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replaceShopping(s.shoppingList) }
    ) { s ->
      s.copy(
        shoppingList = s.shoppingList.map {
          if (it.id != itemId) return@map it
          val moved = it.copy(assignedStoreId = assignedStoreId, isStoreLocked = lockStore && assignedStoreId != null)
          if (assignedStoreId == it.assignedStoreId) return@map moved
          // Another shop: the offer of the one before is of no use there.
          KitchenEngine.attachPromoAndPackSize(
            moved.copy(attachedPromoId = null),
            s.promos.filter { p -> p.storeId == (assignedStoreId ?: s.selectedStoreId) },
            SeedCatalog.ingredients
          )
        }
      )
    }
  }

  fun deleteShoppingItemWithUndo(item: ShoppingItem) {
    deleteShoppingItem(item.id)
    showShoppingDeleted(item)
  }

  private fun showShoppingDeleted(item: ShoppingItem) {
    val lang = _uiState.value.language
    val str = stringsFor(lang)
    _snackbarEvents.tryEmit(
      SnackbarMessage(
        text = str.toastShoppingDeleted(item.displayName(lang)),
        actionLabel = str.undoBtn,
        onAction = { restoreShoppingItem(item) }
      )
    )
  }

  /** The other swipe: [item] leaves the list for the pantry, one tap away from coming back. */
  fun moveShoppingItemToPantryWithUndo(item: ShoppingItem) {
    var moved: KitchenEngine.MovedItem? = null
    updateState(
      syncCloud = true,
      persistBlock = { s ->
        db.replacePantry(s.pantry)
        db.replaceShopping(s.shoppingList)
      }
    ) { s ->
      // Gone meanwhile (another phone of the family): nothing to put away twice.
      moved = if (s.shoppingList.none { it.id == item.id }) null else KitchenEngine.moveItemToPantry(s.pantry, item)
      moved?.let { m -> s.copy(pantry = m.nextPantry, shoppingList = s.shoppingList.filterNot { it.id == item.id }) } ?: s
    }
    val done = moved ?: return
    val lang = _uiState.value.language
    val str = stringsFor(lang)
    _snackbarEvents.tryEmit(
      SnackbarMessage(
        text = str.toastItemToPantry(item.displayName(lang)),
        actionLabel = str.undoBtn,
        onAction = {
          updateState(
            syncCloud = true,
            persistBlock = { s ->
              db.replacePantry(s.pantry)
              db.replaceShopping(s.shoppingList)
            }
          ) { s ->
            if (s.shoppingList.any { it.id == item.id }) s
            else s.copy(
              pantry = KitchenEngine.undoMoveToPantry(s.pantry, done),
              shoppingList = s.shoppingList + item
            )
          }
        }
      )
    )
  }

  fun restoreShoppingItem(item: ShoppingItem) {
    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replaceShopping(s.shoppingList) }
    ) { s ->
      if (s.shoppingList.any { it.id == item.id }) s else s.copy(shoppingList = s.shoppingList + item)
    }
  }

  fun toggleShoppingItemChecked(itemId: String) {
    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replaceShopping(s.shoppingList) }
    ) { s -> s.withTickToggled(itemId, System.currentTimeMillis()) }
  }

  fun deleteShoppingItem(itemId: String) {
    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replaceShopping(s.shoppingList) }
    ) { s ->
      s.copy(shoppingList = s.shoppingList.filterNot { it.id == itemId })
    }
  }

  /** Empties the list at once, but keeps it one tap away: the whole list is easy to lose by mistake. */
  fun clearShoppingListWithUndo() {
    val removed = _uiState.value.shoppingList
    if (removed.isEmpty()) return
    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replaceShopping(s.shoppingList) }
    ) { it.copy(shoppingList = emptyList()) }
    val str = stringsFor(_uiState.value.language)
    _snackbarEvents.tryEmit(
      SnackbarMessage(
        text = str.toastListCleared,
        actionLabel = str.undoBtn,
        onAction = {
          updateState(
            syncCloud = true,
            persistBlock = { s -> db.replaceShopping(s.shoppingList) }
          ) { s ->
            // Whatever was added in the meantime stays.
            val present = s.shoppingList.mapTo(HashSet()) { it.id }
            s.copy(shoppingList = removed.filterNot { it.id in present } + s.shoppingList)
          }
        }
      )
    )
  }

  fun moveCheckedShoppingToPantry() {
    val snap = _uiState.value
    val res = KitchenEngine.moveCheckedShoppingToPantry(snap.pantry, snap.shoppingList)
    if (res.movedCount == 0) return

    updateState(
      syncCloud = true,
      persistBlock = { s ->
        db.replacePantry(s.pantry)
        db.replaceShopping(s.shoppingList)
      }
    ) { s ->
      s.copy(
        pantry = res.nextPantry,
        shoppingList = res.nextShopping,
        isInStoreModeOpen = if (res.nextShopping.isEmpty()) false else s.isInStoreModeOpen
      )
    }
    emitToast(stringsFor(snap.language).toastMovedToPantry(res.movedCount))
  }

  // Family Sync (Server URL is baked into build, hidden from UI per redesign spec)
  //
  // Every phone of a family keeps its own copy and talks to the server in rounds: fetch what changed,
  // merge it with this phone's edits against the last copy both had seen (FamilyMerge), save the
  // result here, then write it back only if nobody saved in between (the server's revision check).
  // A refused write hands back the newer copy, which is merged and retried.

  /** The custom recipes this phone shares with its family, in the form stored on the server. */
  private fun familyRecipesOf(s: KitchenUiState): List<Recipe> =
    s.recipes.filter { it.isCustom && it.sharedWithFamily }.map { it.forFamily() }

  /**
   * Favourites are each person's own choice and photos stay on the phone that took them, so
   * neither travels with a recipe.
   */
  private fun Recipe.forFamily(): Recipe =
    copy(isFavorite = false, isCustom = true, sharedWithFamily = true, imageUrl = "")

  private fun familyMainOf(s: KitchenUiState) = FamilyMainDoc(s.pantry, s.shoppingList, s.usageLog)

  /** Creates a new family on the server (which picks the code) and uploads this device's state. */
  fun createFamily() {
    if (_uiState.value.isSyncingFamily) return
    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isSyncingFamily = true)
      val str = stringsFor(_uiState.value.language)
      val uploaded = familyMainOf(_uiState.value)
      cloudClient.createFamily(
        LiveCatalogSync.BAKED_SERVER_URL,
        CloudFamilyPayload(pantry = uploaded.pantry, shoppingList = uploaded.shoppingList, usage = uploaded.usage)
      )
        .onSuccess { created ->
          withContext(Dispatchers.IO) {
            orTellNotSaved {
              familySync.clear()
              familySync.saveMain(created.code, created.rev, uploaded)
              FamilyCodeKeeper.save(db, created.code)
            }
          }
          _uiState.update { it.copy(familyCode = created.code, isSyncingFamily = false, isFamilyOutOfSync = false) }
          emitToast(str.toastFamilyCreated)
          // Uploads this phone's recipes and anything edited while the family was being created.
          syncFamilyNow(pull = true)
        }
        .onFailure { err ->
          _uiState.value = _uiState.value.copy(isSyncingFamily = false)
          emitToast(familyErrorToast(err))
        }
    }
  }

  /**
   * Joins an existing family. The code is only saved once the server confirms it exists. This
   * phone's lists and recipes are added to the family's; nothing of either side is dropped.
   */
  fun joinFamilyByCode(rawCode: String) {
    val cleanCode = FamilyCode.normalize(rawCode)
    if (cleanCode == null) {
      emitToast(stringsFor(_uiState.value.language).toastFamilyNotFound)
      return
    }
    if (_uiState.value.isSyncingFamily) return

    viewModelScope.launch {
      _uiState.update { it.copy(isSyncingFamily = true) }
      cloudClient.fetchFamily(LiveCatalogSync.BAKED_SERVER_URL, cleanCode)
        .onSuccess { remote ->
          familySyncMutex.withLock {
            // The code of the family the phone is already in: the round below is all it takes.
            if (cleanCode != _uiState.value.familyCode) withContext(NonCancellable) {
              val main = remote.main ?: FamilyCopy(0L, FamilyMainDoc())
              orTellNotSaved {
                applyFamilyState(
                  alsoSave = {
                    familySync.clear()
                    familySync.saveMain(cleanCode, main.rev, main.doc)
                    FamilyCodeKeeper.save(db, cleanCode)
                  }
                ) { s ->
                  s.withFamilyMain(FamilyMerge.mergeMain(null, familyMainOf(s), main.doc, main.serverNow))
                    .copy(familyCode = cleanCode, isFamilyOutOfSync = false)
                }
              }
            }
          }
          _uiState.update { it.copy(isSyncingFamily = false) }
          emitToast(stringsFor(_uiState.value.language).toastSyncSuccess)
          // Merges the recipes (nothing in the base yet, so both sides' recipes stay) and uploads ours.
          syncFamilyNow(pull = true)
        }
        .onFailure { err ->
          _uiState.update { it.copy(isSyncingFamily = false) }
          emitToast(familyErrorToast(err))
        }
    }
  }

  /**
   * Ends the sharing on this phone; its lists and recipes stay as they are. With [deleteForAll] the
   * family is deleted on the server first, so its code stops working for everybody.
   */
  fun leaveFamily(deleteForAll: Boolean) {
    val code = _uiState.value.familyCode
    if (_uiState.value.isSyncingFamily || !FamilyCode.isValid(code)) return
    viewModelScope.launch {
      _uiState.update { it.copy(isSyncingFamily = true) }
      familySyncMutex.withLock {
        val failure = if (deleteForAll) {
          cloudClient.deleteFamily(LiveCatalogSync.BAKED_SERVER_URL, code).exceptionOrNull()
        } else null
        val str = stringsFor(_uiState.value.language)
        if (failure == null || failure is FamilyNotFoundException) {
          forgetFamily()
          emitToast(if (deleteForAll) str.toastFamilyDeleted else str.toastFamilyLeft)
        } else {
          emitToast(str.toastSyncFailed)
        }
      }
      _uiState.update { it.copy(isSyncingFamily = false) }
    }
  }

  /** The phone is on its own again, with everything it has. Call it with [familySyncMutex] held. */
  private suspend fun forgetFamily() {
    familySyncFailures = 0
    _uiState.update { it.copy(familyCode = "", isFamilyOutOfSync = false) }
    withContext(NonCancellable + Dispatchers.IO) {
      orTellNotSaved {
        FamilyCodeKeeper.save(db, "")
        familySync.clear()
      }
    }
  }

  private fun familyErrorToast(err: Throwable): String {
    val str = stringsFor(_uiState.value.language)
    return if (err is FamilyNotFoundException) str.toastFamilyNotFound else str.toastSyncFailed
  }

  /** Called by the UI while the app is on screen: fetches the family's changes now and every minute. */
  fun onAppForeground() {
    // A new day may have made more products due for a question.
    refreshCheckups()
    // Being in the app answers any pantry push: the next one is not "ignored".
    viewModelScope.launch(Dispatchers.IO) { orTellNotSaved { db.setSetting(SpizarniaDatabase.KEY_PUSH_IGNORED, "0") } }
    familyPollJob?.cancel()
    familyPollJob = viewModelScope.launch {
      uiState.first { it.isLoaded }
      var switchesCheckedAt = 0L
      while (true) {
        rollOffersOver()
        if (System.currentTimeMillis() - switchesCheckedAt >= SWITCHES_CHECK_INTERVAL_MS) {
          switchesCheckedAt = System.currentTimeMillis()
          // On its own: leaving the app must not cut a download short.
          // An app left in memory for days gets the new offers too, not only the ended ones dropped.
          viewModelScope.launch {
            refreshPromosIfDue()
            followServerSwitches()
          }
        }
        if (FamilyCode.isValid(_uiState.value.familyCode)) syncFamilyNow(pull = true)
        refreshSubmissionStatuses()
        // Labels still waiting to be sent go only while the user agrees to share.
        if (_uiState.value.sharesBarcodeNames) withContext(Dispatchers.IO) { runCatching { offRepo.sendWaitingVotes() } }
        delay(FAMILY_POLL_INTERVAL_MS)
      }
    }
  }

  fun onAppBackground() {
    familyPollJob?.cancel()
    familyPollJob = null
    sendFamilyChangesNow()
  }

  /** Sends what still waits for its moment: the app may not get another one. Null without a family. */
  fun sendFamilyChangesNow(): Job? {
    if (!FamilyCode.isValid(_uiState.value.familyCode)) return null
    cloudPushJob?.cancel()
    return viewModelScope.launch { syncFamilyNow(pull = false) }
  }

  private fun scheduleCloudPush() {
    if (!FamilyCode.isValid(_uiState.value.familyCode)) return
    cloudPushJob?.cancel()
    cloudPushJob = viewModelScope.launch {
      delay(900)
      syncFamilyNow(pull = false)
    }
  }

  /**
   * One sync round for both family documents. With [pull] it first asks the server what changed;
   * without it, it only writes this phone's edits (a refused write still brings the newer copy).
   * The data of a failed round stays on the phone and the next round retries.
   */
  private suspend fun syncFamilyNow(pull: Boolean) {
    familySyncMutex.withLock {
      val code = _uiState.value.familyCode
      if (!FamilyCode.isValid(code)) return
      val failure = try {
        familyRound(code, pull)
      } catch (e: SQLiteException) {
        emitToast(stringsFor(_uiState.value.language).toastNotSaved)
        e
      }
      when {
        failure is FamilyNotFoundException -> {
          forgetFamily()
          emitToast(stringsFor(_uiState.value.language).toastFamilyGone)
        }
        failure == null -> {
          familySyncFailures = 0
          _uiState.update { it.copy(isFamilyOutOfSync = false) }
        }
        else -> {
          familySyncFailures++
          // Too large (413) does not pass by itself, so it is told at once.
          val isTooLarge = (failure as? FamilySyncHttpException)?.status == 413
          if (isTooLarge || familySyncFailures >= FAMILY_FAILURES_TO_TELL) _uiState.update { it.copy(isFamilyOutOfSync = true) }
        }
      }
    }
  }

  /** Null when both documents are in step with the server; otherwise what went wrong. */
  private suspend fun familyRound(code: String, pull: Boolean): Throwable? {
    val (mainBase, recipesBase) = withContext(Dispatchers.IO) {
      familySync.loadMain(code) to familySync.loadRecipes(code)
    }
    var remote: FamilyRemote? = null
    if (pull || mainBase == null || recipesBase == null) {
      val known = if (mainBase != null && recipesBase != null) mainBase.rev to recipesBase.rev else null
      remote = cloudClient.fetchFamily(LiveCatalogSync.BAKED_SERVER_URL, code, known).getOrElse { return it }
    }
    val mainFailure = familyMainSync(code).run(mainBase, remote?.main)
    val recipesFailure = familyRecipesSync(code).run(recipesBase, remote?.recipes)
    return mainFailure ?: recipesFailure
  }

  private fun KitchenUiState.withFamilyMain(doc: FamilyMainDoc): KitchenUiState =
    copy(pantry = doc.pantry, shoppingList = doc.shoppingList, usageLog = doc.usage)

  private fun familyMainSync(code: String) = FamilyDocSync(
    same = FamilyMerge::sameMain,
    local = { familyMainOf(_uiState.value) },
    takeIn = { base, incoming ->
      applyFamilyState(alsoSave = { familySync.saveMain(code, incoming.rev, incoming.doc) }) { s ->
        s.withFamilyMain(FamilyMerge.mergeMain(base, familyMainOf(s), incoming.doc, incoming.serverNow))
      }
    },
    put = { doc, rev -> cloudClient.putFamilyMain(LiveCatalogSync.BAKED_SERVER_URL, code, doc, rev) },
    saveBase = { rev, doc -> withContext(Dispatchers.IO) { familySync.saveMain(code, rev, doc) } },
    loadSent = { withContext(Dispatchers.IO) { familySync.loadSentMain(code) } },
    saveSent = { doc -> withContext(Dispatchers.IO) { familySync.saveSentMain(code, doc) } }
  )

  private fun familyRecipesSync(code: String) = FamilyDocSync(
    same = FamilyMerge::sameRecipes,
    local = { familyRecipesOf(_uiState.value) },
    takeIn = { base, incoming -> takeInFamilyRecipes(code, base.orEmpty(), incoming) },
    put = { doc, rev -> cloudClient.putFamilyRecipes(LiveCatalogSync.BAKED_SERVER_URL, code, doc, rev) },
    saveBase = { rev, doc -> withContext(Dispatchers.IO) { familySync.saveRecipes(code, rev, doc) } },
    loadSent = { withContext(Dispatchers.IO) { familySync.loadSentRecipes(code) } },
    saveSent = { doc -> withContext(Dispatchers.IO) { familySync.saveSentRecipes(code, doc) } },
    clean = { it.familyOwn() }
  )

  private suspend fun takeInFamilyRecipes(code: String, base: List<Recipe>, incoming: FamilyCopy<List<Recipe>>) {
    applyFamilyState(alsoSave = { familySync.saveRecipes(code, incoming.rev, incoming.doc) }) { s ->
      val merged = FamilyMerge.mergeRecipes(base, familyRecipesOf(s), incoming.doc)
      val mine = s.recipes.filter { it.isCustom }.associateBy { it.id }
      val shared = merged.map { m ->
        val old = mine[m.id]
        m.copy(
          isFavorite = old?.isFavorite ?: true,
          // This phone's own photo of the dish stays with it.
          imageUrl = old?.imageUrl?.takeIf { old.hasLocalPhoto }.orEmpty()
        )
      }
      val sharedIds = shared.mapTo(HashSet()) { it.id }
      val rest = s.recipes.filterNot { it.isCustom && (it.sharedWithFamily || it.id in sharedIds) }
      val stillThere = sharedIds + rest.map { it.id }
      s.copy(
        recipes = shared + rest,
        openedRecipeId = s.openedRecipeId?.takeIf { it in stillThere }
      )
    }
  }

  /** Only ids this app gives custom recipes: a family recipe can never replace a built-in one. */
  private fun List<Recipe>.familyOwn(): List<Recipe> =
    filter { it.id.startsWith(CUSTOM_RECIPE_PREFIX) }.map { it.forFamily() }

  /** A family member's older app may still send picture addresses this one must never read. */
  private fun KitchenUiState.withoutRetiredPhotos(): KitchenUiState = copy(
    pantry = pantry.map { if (SpizarniaDatabase.isRetiredPhoto(it.imageUrl)) it.copy(imageUrl = "") else it },
    shoppingList = shoppingList.map { if (SpizarniaDatabase.isRetiredPhoto(it.imageUrl)) it.copy(imageUrl = "") else it }
  )

  /**
   * Applies a merge to the state and writes the shared lists to the database, together with
   * [alsoSave] (the new sync base), before returning.
   */
  private suspend fun applyFamilyState(
    alsoSave: () -> Unit = {},
    transform: (KitchenUiState) -> KitchenUiState
  ) {
    val before = applyChange { transform(it).withoutRetiredPhotos() }
    withContext(Dispatchers.IO) {
      persistMutex.withLock {
        val now = _uiState.value
        val oldCustom = before.recipes.filter { it.isCustom }.associateBy { it.id }
        val newCustom = now.recipes.filter { it.isCustom }.associateBy { it.id }
        // The merged lists and the new sync base are saved together: if the phone dies halfway,
        // neither is, and the next round repeats the same merge instead of counting it twice.
        try {
          db.inTransaction {
            db.replacePantry(now.pantry)
            db.replaceShopping(now.shoppingList)
            db.replaceUsage(now.usageLog)
            for ((id, recipe) in newCustom) if (oldCustom[id] != recipe) db.saveRecipe(recipe)
            for (id in oldCustom.keys - newCustom.keys) db.deleteRecipe(id)
            alsoSave()
          }
        } catch (e: SQLiteException) {
          // The merged lists are on screen and in memory, so their base has to be there as well.
          familySync.inMemoryOnly { runCatching(alsoSave) }
          throw e
        }
        for (id in oldCustom.keys - newCustom.keys) deleteRecipePhotoFile(oldCustom.getValue(id).imageUrl)
      }
    }
  }

  /** Shows a short message at the bottom (used by screens for their own notices). */
  fun showNotice(message: String) = emitToast(message)

  private fun emitToast(message: String) {
    _snackbarEvents.tryEmit(SnackbarMessage(text = message))
  }

  override fun onCleared() {
    barcodeScanner.close()
    receiptOcr.close()
    produceClassifier.close()
    offRepo.close()
    super.onCleared()
  }
}

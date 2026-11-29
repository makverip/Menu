package pl.spizarnia.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.graphics.Bitmap
import pl.spizarnia.app.data.CloudFamilyPayload
import pl.spizarnia.app.data.CloudSyncClient
import pl.spizarnia.app.data.CommunityClient
import pl.spizarnia.app.data.ContentPackSync
import pl.spizarnia.app.data.EanProductResult
import pl.spizarnia.app.data.FamilyCode
import pl.spizarnia.app.data.FamilyNotFoundException
import pl.spizarnia.app.data.LiveCatalogSync
import pl.spizarnia.app.data.OpenFoodFactsRepository
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.data.SpizarniaDatabase
import pl.spizarnia.app.ui.components.PhotoCredits
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.domain.LearnedReceiptMapping
import pl.spizarnia.app.domain.ParsedPolishReceipt
import pl.spizarnia.app.domain.PolishReceiptParser
import pl.spizarnia.app.domain.RecognizedReceiptLine
import pl.spizarnia.app.model.*
import pl.spizarnia.app.scanner.LiteRtProduceClassifier
import pl.spizarnia.app.scanner.OfflineBarcodeScanner
import pl.spizarnia.app.scanner.OfflineReceiptOcrEngine
import pl.spizarnia.app.scanner.ProduceClassificationResult
import pl.spizarnia.app.ui.i18n.stringsFor

private const val KEY_PROMO_FEED_FORMAT = "promo_feed_format"
private const val PROMO_REFRESH_INTERVAL_MS = 3L * 60 * 60 * 1000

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

data class PromoWithUsage(
  val promo: StorePromo,
  val recipeUsageCount: Int,
  val isInShoppingList: Boolean
)

data class SnackbarMessage(
  val text: String,
  val actionLabel: String? = null,
  val onAction: (() -> Unit)? = null
)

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
  val promoForDishesSheet: StorePromo? = null,
  val activeScannerMode: ScannerMode? = null,
  val isScannerBusy: Boolean = false,
  val parsedReceipt: ParsedPolishReceipt? = null,
  val scannedBarcodeCode: String? = null,
  val scannedBarcodeProduct: EanProductResult? = null,
  val scannedBarcodeHint: OpenFoodFactsRepository.ManufacturerHint? = null,
  val produceClassification: ProduceClassificationResult? = null,
  val barcodeAppendsToReceipt: Boolean = false,

  val language: AppLanguage = AppLanguage.UK,
  val stores: List<Store> = SeedCatalog.stores,
  val selectedStoreId: String = "lidl",
  val pantry: List<PantryItem> = emptyList(),
  val recipes: List<Recipe> = emptyList(),
  val promos: List<StorePromo> = emptyList(),
  val shoppingList: List<ShoppingItem> = emptyList(),
  val history: List<CookHistoryEntry> = emptyList(),

  // Derived fast-access UI lists
  val evaluations: List<RecipeEvaluation> = emptyList(),
  val filteredEvaluations: List<RecipeEvaluation> = emptyList(),
  val totalReadyCount: Int = 0,
  val readyCount: Int = 0,
  val almostCount: Int = 0,
  val allCount: Int = 0,
  val lowStockItems: List<PantryItem> = emptyList(),
  val basketEstimate: ShoppingBasketEstimate = ShoppingBasketEstimate(0.0, 0.0),
  val sortedStorePromos: List<PromoWithUsage> = emptyList(),
  val storeBasketSummaries: List<StoreBasketSummary> = emptyList(),

  // Filters & Sorting
  val recipeSearch: String = "",
  val recipeSegment: RecipeSegment = RecipeSegment.READY_NOW,
  val hasUserPickedSegment: Boolean = false,
  val selectedCuisines: Set<RecipeCuisine> = emptySet(),
  val selectedTimeFilter: RecipeTimeFilter = RecipeTimeFilter.ANY,
  val selectedCategory: RecipeCategory = RecipeCategory.ALL,
  val recipeSortOrder: RecipeSortOrder = RecipeSortOrder.PANTRY_BEST,
  val pantryQuery: String = "",

  // Settings & Sync
  val keepScreenOn: Boolean = true,
  val familyCode: String = "",
  val isSyncingPromos: Boolean = false,
  val isSyncingFamily: Boolean = false
) {
  val selectedStore: Store
    get() = stores.firstOrNull { it.id == selectedStoreId } ?: stores.first()

  val selectedStorePromos: List<StorePromo>
    get() = promos.filter { it.storeId == selectedStoreId }

  val uncheckedShoppingCount: Int
    get() = shoppingList.count { !it.isChecked }

  val checkedShoppingCount: Int
    get() = shoppingList.count { it.isChecked }

  val openedRecipe: Recipe?
    get() = openedRecipeId?.let { id -> recipes.firstOrNull { it.id == id } }

  val activeRecipeFilterCount: Int
    get() = selectedCuisines.size +
      (if (selectedTimeFilter != RecipeTimeFilter.ANY) 1 else 0) +
      (if (selectedCategory != RecipeCategory.ALL) 1 else 0) +
      (if (recipeSortOrder != RecipeSortOrder.PANTRY_BEST) 1 else 0)
}

class KitchenViewModel(application: Application) : AndroidViewModel(application) {

  private val db = SpizarniaDatabase(application)
  private val cloudClient = CloudSyncClient()
  private val liveCatalog = LiveCatalogSync()
  private val offRepo = OpenFoodFactsRepository(application, db)
  private val contentPack = ContentPackSync(application, db)
  private val community = CommunityClient()
  val barcodeScanner = OfflineBarcodeScanner()
  private val receiptOcr = OfflineReceiptOcrEngine()
  private val produceClassifier = LiteRtProduceClassifier(application)

  private val _uiState = MutableStateFlow(KitchenUiState())
  val uiState: StateFlow<KitchenUiState> = _uiState.asStateFlow()

  private val _snackbarEvents = MutableSharedFlow<SnackbarMessage>(extraBufferCapacity = 4)
  val snackbarEvents: SharedFlow<SnackbarMessage> = _snackbarEvents.asSharedFlow()

  private var cloudPushJob: Job? = null

  init {
    viewModelScope.launch {
      val initial = withContext(Dispatchers.IO) {
        val storeId = db.getSetting(SpizarniaDatabase.KEY_SELECTED_STORE, "lidl")
        val lang = AppLanguage.fromCode(db.getSetting(SpizarniaDatabase.KEY_LANGUAGE, "uk"))
        val keepAwake = db.getSetting(SpizarniaDatabase.KEY_KEEP_SCREEN_ON, "true") == "true"
        // Family codes are issued by the server. Older builds generated short codes
        // locally; the server no longer accepts those, so drop them (local-only mode).
        val storedCode = db.getSetting(SpizarniaDatabase.KEY_FAMILY_CODE, "")
        val famCode = FamilyCode.normalize(storedCode) ?: ""
        if (famCode != storedCode) db.setSetting(SpizarniaDatabase.KEY_FAMILY_CODE, famCode)
        val onboardingDone = db.getSetting(SpizarniaDatabase.KEY_ONBOARDING_DONE, "false") == "true"

        val pantry = db.loadPantry()
        val recipes = db.loadRecipes()
        val promos = db.loadPromos()
        val shopping = db.loadShopping()
        val history = db.loadHistory()

        recomputeDerived(
          KitchenUiState(
            isLoaded = true,
            showOnboarding = !onboardingDone && pantry.isEmpty(),
            language = lang,
            selectedStoreId = storeId,
            pantry = pantry,
            recipes = recipes,
            promos = promos,
            shoppingList = shopping,
            history = history,
            keepScreenOn = keepAwake,
            familyCode = famCode
          )
        )
      }
      _uiState.value = initial

      // Background live sync of genuine Polish gazetka discounts & TheMealDB dishes
      syncLivePromosAndRecipesSilently()
    }
  }

  /**
   * Reading every leaflet of five stores is a few MB, so the launch-time sync reuses promos fetched in
   * the last few hours. The refresh button always fetches.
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
      if (promosNeedRefresh()) syncLivePromosSilently()

      // Signed content pack: recipe / photo changes and community barcodes
      if (contentPack.sync() is ContentPackSync.Result.Applied) {
        PhotoCredits.invalidate()
        val packRecipes = withContext(Dispatchers.IO) { db.loadRecipes() }
        updateState { it.copy(recipes = packRecipes) }
      }
    }
  }

  /** Sends a change request (wrong photo, recipe fix, new dish) to the moderation queue. */
  fun submitSuggestion(kind: CommunityClient.SuggestionKind, text: String, recipeId: String?) {
    val clean = text.trim()
    val str = stringsFor(_uiState.value.language)
    if (clean.length < 3) {
      emitToast(str.suggestionTooShort)
      return
    }
    viewModelScope.launch {
      val result = withContext(Dispatchers.IO) {
        community.suggest(kind, clean, recipeId, _uiState.value.language.code)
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
    val livePromos = liveCatalog.fetchLivePolishPromos()
    if (livePromos.isNotEmpty()) {
      updateState(
        persistBlock = { s ->
          db.replacePromos(livePromos)
          markPromosSynced()
          db.replaceShopping(s.shoppingList)
        }
      ) { s ->
        val storePromos = livePromos.filter { it.storeId == s.selectedStoreId }
        s.copy(
          isSyncingPromos = false,
          promos = livePromos,
          shoppingList = KitchenEngine.rebindShoppingPromosForStore(
            s.shoppingList,
            storePromos,
            SeedCatalog.ingredients
          )
        )
      }
    } else {
      _uiState.value = _uiState.value.copy(isSyncingPromos = false)
    }
  }

  fun refreshLivePromosExplicit() {
    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isSyncingPromos = true)
      val livePromos = liveCatalog.fetchLivePolishPromos()
      if (livePromos.isNotEmpty()) {
        updateState(
          persistBlock = { s ->
            db.replacePromos(livePromos)
            markPromosSynced()
            db.replaceShopping(s.shoppingList)
          }
        ) { s ->
          val storePromos = livePromos.filter { it.storeId == s.selectedStoreId }
          s.copy(
            isSyncingPromos = false,
            promos = livePromos,
            shoppingList = KitchenEngine.rebindShoppingPromosForStore(
              s.shoppingList,
              storePromos,
              SeedCatalog.ingredients
            )
          )
        }
        val cnt = livePromos.count { it.storeId == _uiState.value.selectedStoreId }
        emitToast(stringsFor(_uiState.value.language).toastPromosUpdated(cnt))
      } else {
        _uiState.value = _uiState.value.copy(isSyncingPromos = false)
      }
    }
  }

  private suspend fun recomputeDerived(base: KitchenUiState): KitchenUiState =
    withContext(Dispatchers.Default) {
      val storePromos = base.promos.filter { it.storeId == base.selectedStoreId }
      val allEvals = KitchenEngine.sortRecipeEvaluations(
        evaluations = base.recipes.map { recipe ->
          KitchenEngine.evaluateRecipe(recipe, base.pantry, storePromos, recipe.baseServings)
        },
        sortOrder = base.recipeSortOrder
      )
      val totalReadyCnt = allEvals.count { it.readiness == ReadinessLevel.READY }

      val q = base.recipeSearch.trim().lowercase()
      val facetFiltered = allEvals.filter { ev ->
        val cuisineOk = base.selectedCuisines.isEmpty() || ev.recipe.cuisine in base.selectedCuisines
        val timeOk = base.selectedTimeFilter.matches(ev.recipe.timeMinutes)
        val catOk = base.selectedCategory == RecipeCategory.ALL || ev.recipe.category == base.selectedCategory
        val searchOk = if (q.isEmpty()) {
          true
        } else {
          ev.recipe.titlePl.lowercase().contains(q) ||
            ev.recipe.titleUk.lowercase().contains(q) ||
            ev.recipe.cuisine.titlePl.lowercase().contains(q) ||
            ev.recipe.cuisine.titleUk.lowercase().contains(q) ||
            ev.recipe.ingredients.any {
              it.namePl.lowercase().contains(q) || it.nameUk.lowercase().contains(q)
            }
        }
        cuisineOk && timeOk && catOk && searchOk
      }

      val readyCnt = facetFiltered.count { it.readiness == ReadinessLevel.READY }
      val almostCnt = facetFiltered.count { it.readiness == ReadinessLevel.ALMOST }
      val allCnt = facetFiltered.size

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

      val lowStock = base.pantry.filter { KitchenEngine.isLowStock(it, SeedCatalog.ingredients) }
      val basketEst = KitchenEngine.estimateShoppingBasket(
        shopping = base.shoppingList,
        storePromos = storePromos,
        catalog = SeedCatalog.ingredients
      )

      val shoppingIngIds = base.shoppingList.filter { !it.isChecked }.mapNotNull { it.ingredientId }.toSet()
      val shoppingPromoIds = base.shoppingList.filter { !it.isChecked }.mapNotNull { it.attachedPromoId }.toSet()
      val promosSorted = storePromos
        .map { p ->
          val usage = KitchenEngine.countRecipesUsingIngredient(p.ingredientId, base.recipes)
          val inCart = p.id in shoppingPromoIds || (p.ingredientId.isNotBlank() && p.ingredientId in shoppingIngIds)
          PromoWithUsage(p, usage, inCart)
        }
        .sortedWith(
          compareByDescending<PromoWithUsage> { it.recipeUsageCount > 0 }
            .thenByDescending { it.recipeUsageCount }
            .thenByDescending { it.promo.hasPrice }
            .thenByDescending { it.promo.discountPercent }
        )

      val summaries = KitchenEngine.compareStoresForShoppingList(
        shopping = base.shoppingList,
        stores = base.stores,
        allPromos = base.promos
      )

      base.copy(
        recipeSegment = effectiveSegment,
        evaluations = allEvals,
        filteredEvaluations = filtered,
        totalReadyCount = totalReadyCnt,
        readyCount = readyCnt,
        almostCount = almostCnt,
        allCount = allCnt,
        lowStockItems = lowStock,
        basketEstimate = basketEst,
        sortedStorePromos = promosSorted,
        storeBasketSummaries = summaries
      )
    }

  private fun updateState(
    syncCloud: Boolean = false,
    persistBlock: suspend (KitchenUiState) -> Unit = {},
    transform: (KitchenUiState) -> KitchenUiState
  ) {
    viewModelScope.launch {
      val nextRaw = transform(_uiState.value)
      val nextComputed = recomputeDerived(nextRaw)
      _uiState.value = nextComputed
      withContext(Dispatchers.IO) {
        persistBlock(nextComputed)
      }
      if (syncCloud) {
        scheduleCloudPush()
      }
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
          val c = SeedCatalog.ingredients.firstOrNull { it.id == entry.ingredientId } ?: continue
          nextPantry = KitchenEngine.mergeIntoPantry(
            nextPantry,
            PantryItem(
              id = "pan-${UUID.randomUUID()}",
              ingredientId = c.id,
              namePl = c.namePl,
              nameUk = c.nameUk,
              quantity = entry.qty,
              unitCode = entry.unit.id,
              aisleId = c.aisle.id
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
    _uiState.value = _uiState.value.copy(
      activeScannerMode = mode,
      isScannerBusy = false,
      parsedReceipt = null,
      scannedBarcodeCode = null,
      scannedBarcodeProduct = null,
      produceClassification = null,
      barcodeAppendsToReceipt = false
    )
  }

  fun closeScanner() {
    _uiState.value = _uiState.value.copy(
      activeScannerMode = null,
      isScannerBusy = false,
      parsedReceipt = null,
      scannedBarcodeCode = null,
      scannedBarcodeProduct = null,
      produceClassification = null,
      barcodeAppendsToReceipt = false
    )
  }

  fun switchScannerMode(mode: ScannerMode) {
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

  fun resetCurrentScanResult() {
    val s = _uiState.value
    _uiState.value = when (s.activeScannerMode) {
      ScannerMode.RECEIPT -> s.copy(parsedReceipt = null, isScannerBusy = false)
      ScannerMode.BARCODE -> s.copy(scannedBarcodeCode = null, scannedBarcodeProduct = null, isScannerBusy = false)
      ScannerMode.PHOTO_PRODUCE -> s.copy(produceClassification = null, isScannerBusy = false)
      null -> s
    }
  }

  fun processReceiptBitmap(bitmap: Bitmap) {
    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isScannerBusy = true)
      val parsed = runCatching {
        val ocrText = receiptOcr.recognizeReceiptText(bitmap)
        val userDict = withContext(Dispatchers.IO) { db.loadReceiptUserDictionary() }
        PolishReceiptParser.parseReceipt(ocrText, SeedCatalog.ingredients, userDict)
      }.getOrElse {
        ParsedPolishReceipt(detectedStoreId = null, items = emptyList(), totalPln = null)
      }
      _uiState.value = _uiState.value.copy(
        isScannerBusy = false,
        parsedReceipt = parsed
      )
    }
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

    val canonical = KitchenEngine.resolveCanonical(cleanName, SeedCatalog.ingredients)
    val finalNamePl = canonical?.namePl ?: cleanName
    val finalNameUk = canonical?.nameUk ?: cleanName
    val finalAisleId = (canonical?.aisle ?: targetLine.aisle).id

    val updatedLine = targetLine.copy(
      ingredientId = canonical?.id,
      namePl = finalNamePl,
      nameUk = finalNameUk,
      quantity = KitchenEngine.roundQty(editedQty),
      unitCode = editedUnit.id,
      aisleId = finalAisleId,
      confidence = 1.0,
      isSelected = true
    )

    _uiState.value = _uiState.value.copy(
      parsedReceipt = cur.copy(
        items = cur.items.map { if (it.id == lineId) updatedLine else it }
      )
    )

    // Persist user correction in local SQLite dictionary so future Polish receipts auto-resolve it
    if (targetLine.normalizedKey.isNotBlank()) {
      val learned = LearnedReceiptMapping(
        rawKey = targetLine.normalizedKey,
        ingredientId = canonical?.id,
        namePl = finalNamePl,
        nameUk = finalNameUk,
        unitCode = editedUnit.id,
        aisleId = finalAisleId
      )
      viewModelScope.launch(Dispatchers.IO) {
        db.saveReceiptUserMappings(listOf(learned))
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

    viewModelScope.launch {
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
    viewModelScope.launch {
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

  fun confirmScannedBarcodeItem(
    ean: String,
    rawName: String,
    qty: Double,
    unit: UnitCode
  ) {
    val cleanName = rawName.trim()
    if (cleanName.isEmpty() || qty <= 0.0) return

    val snap = _uiState.value
    val existingProd = snap.scannedBarcodeProduct
    val canonical = existingProd?.ingredientId?.let { id -> SeedCatalog.ingredients.firstOrNull { it.id == id } }
      ?: KitchenEngine.resolveCanonical(cleanName, SeedCatalog.ingredients)

    val namePl = if (existingProd != null && cleanName == existingProd.displayName(snap.language)) {
      existingProd.namePl
    } else {
      canonical?.namePl ?: cleanName
    }
    val nameUk = if (existingProd != null && cleanName == existingProd.displayName(snap.language)) {
      existingProd.nameUk
    } else {
      canonical?.nameUk ?: cleanName
    }
    val aisleId = (canonical?.aisle ?: existingProd?.aisle ?: AisleCategory.PANTRY_SPICES).id

    // Remember unknown or user-customized EAN in local SQLite
    if (ean.length >= 8 && (existingProd == null || cleanName != existingProd.displayName(snap.language))) {
      viewModelScope.launch(Dispatchers.IO) {
        db.saveUserEanProduct(
          ean = ean,
          ingredientId = canonical?.id,
          namePl = namePl,
          nameUk = nameUk,
          quantity = KitchenEngine.roundQty(qty),
          unitCode = unit.id,
          aisleId = aisleId
        )
        // Product unknown to Open Food Facts: share the name so other households get it automatically
        if (existingProd == null || !existingProd.fromOpenFoodFacts) {
          offRepo.contributeToCommunity(
            ean = ean,
            name = cleanName,
            quantity = KitchenEngine.roundQty(qty),
            unitCode = unit.id,
            ingredientId = canonical?.id,
            aisleId = aisleId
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
          items = snap.parsedReceipt.items + appendedLine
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
      aisleId = aisleId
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
    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isScannerBusy = true)
      val result = produceClassifier.classifyTop3(bitmap)
      _uiState.value = _uiState.value.copy(
        isScannerBusy = false,
        produceClassification = result
      )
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
      aisleId = ingredient.aisle.id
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
    _uiState.value = _uiState.value.copy(
      openedRecipeId = recipe.id,
      openedRecipeServings = recipe.baseServings,
      isCookingStepsOpen = false,
      promoForDishesSheet = null
    )
  }

  fun closeRecipe() {
    _uiState.value = _uiState.value.copy(
      openedRecipeId = null,
      isCookingStepsOpen = false
    )
  }

  fun setOpenedRecipeServings(servings: Int) {
    _uiState.value = _uiState.value.copy(openedRecipeServings = servings.coerceIn(1, 16))
  }

  fun openCookingSteps() {
    _uiState.value = _uiState.value.copy(isCookingStepsOpen = true)
  }

  fun closeCookingSteps() {
    _uiState.value = _uiState.value.copy(isCookingStepsOpen = false)
  }

  fun setProfileOpen(open: Boolean) {
    _uiState.value = _uiState.value.copy(isProfileOpen = open)
  }

  fun setInStoreModeOpen(open: Boolean) {
    _uiState.value = _uiState.value.copy(isInStoreModeOpen = open)
  }

  fun setPromoForDishes(promo: StorePromo?) {
    _uiState.value = _uiState.value.copy(promoForDishesSheet = promo)
  }

  fun handleSystemBack(): Boolean {
    val s = _uiState.value
    return when {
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
          s.parsedReceipt != null || s.scannedBarcodeCode != null || s.produceClassification != null -> {
            resetCurrentScanResult()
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
      val storePromos = current.promos.filter { it.storeId == storeId }
      val reboundShopping = KitchenEngine.rebindShoppingPromosForStore(
        current.shoppingList,
        storePromos,
        SeedCatalog.ingredients
      )
      current.copy(
        selectedStoreId = storeId,
        shoppingList = reboundShopping
      )
    }
  }

  fun setKeepScreenOn(enabled: Boolean) {
    updateState(
      persistBlock = { db.setSetting(SpizarniaDatabase.KEY_KEEP_SCREEN_ON, enabled.toString()) }
    ) { it.copy(keepScreenOn = enabled) }
  }

  // Cook / Recipes
  fun setRecipeSearch(query: String) {
    updateState { it.copy(recipeSearch = query) }
  }

  fun setRecipeSegment(segment: RecipeSegment) {
    updateState { it.copy(recipeSegment = segment, hasUserPickedSegment = true) }
  }

  fun toggleRecipeCuisine(cuisine: RecipeCuisine) {
    updateState { s ->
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
    updateState { s ->
      val next = if (s.selectedTimeFilter == filter && filter != RecipeTimeFilter.ANY) {
        RecipeTimeFilter.ANY
      } else {
        filter
      }
      s.copy(selectedTimeFilter = next, hasUserPickedSegment = false)
    }
  }

  fun setRecipeCategoryFilter(category: RecipeCategory) {
    updateState { s ->
      val next = if (s.selectedCategory == category && category != RecipeCategory.ALL) {
        RecipeCategory.ALL
      } else {
        category
      }
      s.copy(selectedCategory = next, hasUserPickedSegment = false)
    }
  }

  fun setRecipeSortOrder(order: RecipeSortOrder) {
    updateState { it.copy(recipeSortOrder = order) }
  }

  fun resetRecipeFilters() {
    updateState {
      it.copy(
        selectedCuisines = emptySet(),
        selectedTimeFilter = RecipeTimeFilter.ANY,
        selectedCategory = RecipeCategory.ALL,
        recipeSortOrder = RecipeSortOrder.PANTRY_BEST,
        hasUserPickedSegment = false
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

  fun toggleRecipeIngredientInShopping(detail: IngredientEval) {
    if (detail.missingQty <= 0.0) return
    val snap = _uiState.value
    val existing = KitchenEngine.findActiveShoppingMatch(
      shopping = snap.shoppingList,
      ingredientId = detail.recipeIngredient.ingredientId,
      namePl = detail.recipeIngredient.namePl,
      nameUk = detail.recipeIngredient.nameUk
    )
    if (existing != null) {
      deleteShoppingItem(existing.id)
      return
    }

    val canonical = SeedCatalog.ingredients.firstOrNull { it.id == detail.recipeIngredient.ingredientId }
    val incoming = ShoppingItem(
      id = "shop-${UUID.randomUUID()}",
      ingredientId = detail.recipeIngredient.ingredientId,
      namePl = detail.recipeIngredient.namePl,
      nameUk = detail.recipeIngredient.nameUk,
      neededQty = detail.missingQty,
      unitCode = detail.recipeIngredient.unitCode,
      aisleId = canonical?.aisle?.id ?: AisleCategory.PANTRY_SPICES.id
    )

    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replaceShopping(s.shoppingList) }
    ) { s ->
      val (nextShop, _) = KitchenEngine.ensureIngredientInShopping(
        s.shoppingList,
        incoming,
        s.selectedStorePromos,
        SeedCatalog.ingredients
      )
      s.copy(shoppingList = nextShop)
    }
  }

  fun addMissingFromRecipeToShopping(recipe: Recipe, servings: Int = recipe.baseServings) {
    val snap = _uiState.value
    val eval = KitchenEngine.evaluateRecipe(recipe, snap.pantry, snap.selectedStorePromos, servings)
    val missingDetails = eval.details.filter { it.missingQty > 0.0 }
    if (missingDetails.isEmpty()) return

    var checkShop = snap.shoppingList
    var addedCount = 0
    for (d in missingDetails) {
      val canonical = SeedCatalog.ingredients.firstOrNull { it.id == d.recipeIngredient.ingredientId }
      val incoming = ShoppingItem(
        id = "shop-${UUID.randomUUID()}",
        ingredientId = d.recipeIngredient.ingredientId,
        namePl = d.recipeIngredient.namePl,
        nameUk = d.recipeIngredient.nameUk,
        neededQty = d.missingQty,
        unitCode = d.recipeIngredient.unitCode,
        aisleId = canonical?.aisle?.id ?: AisleCategory.PANTRY_SPICES.id
      )
      val (updated, wasAdded) = KitchenEngine.ensureIngredientInShopping(
        checkShop,
        incoming,
        snap.selectedStorePromos,
        SeedCatalog.ingredients
      )
      checkShop = updated
      if (wasAdded) addedCount++
    }
    if (addedCount == 0) return

    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replaceShopping(s.shoppingList) }
    ) { s ->
      var nextShop = s.shoppingList
      for (d in missingDetails) {
        val canonical = SeedCatalog.ingredients.firstOrNull { it.id == d.recipeIngredient.ingredientId }
        val incoming = ShoppingItem(
          id = "shop-${UUID.randomUUID()}",
          ingredientId = d.recipeIngredient.ingredientId,
          namePl = d.recipeIngredient.namePl,
          nameUk = d.recipeIngredient.nameUk,
          neededQty = d.missingQty,
          unitCode = d.recipeIngredient.unitCode,
          aisleId = canonical?.aisle?.id ?: AisleCategory.PANTRY_SPICES.id
        )
        val (updated, _) = KitchenEngine.ensureIngredientInShopping(
          nextShop,
          incoming,
          s.selectedStorePromos,
          SeedCatalog.ingredients
        )
        nextShop = updated
      }
      s.copy(shoppingList = nextShop)
    }
    emitToast(stringsFor(snap.language).toastAddedToShopping(addedCount))
  }

  fun finishCookingAndDeduct(
    recipe: Recipe,
    servings: Int,
    addMissingToShopping: Boolean,
    addDepletedToShopping: Boolean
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
      addDepletedToShopping = addDepletedToShopping
    )

    updateState(
      syncCloud = true,
      persistBlock = { s ->
        db.replacePantry(s.pantry)
        db.replaceShopping(s.shoppingList)
        db.insertHistory(tx.historyEntry)
      }
    ) { s ->
      s.copy(
        openedRecipeId = null,
        isCookingStepsOpen = false,
        pantry = tx.nextPantry,
        shoppingList = tx.nextShopping,
        history = listOf(tx.historyEntry) + s.history.take(29)
      )
    }

    val str = stringsFor(snap.language)
    emitToast(str.toastCooked(recipe.title(snap.language), tx.deductedCount, tx.addedToShoppingCount))
  }

  fun addCustomRecipe(
    title: String,
    category: RecipeCategory,
    timeMinutes: Int,
    servings: Int,
    ingredientsInput: List<Triple<String, Double, UnitCode>>,
    stepsText: String
  ) {
    val cleanTitle = title.trim()
    if (cleanTitle.isEmpty() || ingredientsInput.isEmpty()) return

    val mappedIngs = ingredientsInput.mapNotNull { (rawName, qty, unit) ->
      val n = rawName.trim()
      if (n.isEmpty() || qty <= 0.0) null
      else {
        val canonical = KitchenEngine.resolveCanonical(n, SeedCatalog.ingredients)
        RecipeIngredient(
          ingredientId = canonical?.id,
          namePl = canonical?.namePl ?: n,
          nameUk = canonical?.nameUk ?: n,
          quantity = qty,
          unitCode = unit.id
        )
      }
    }
    if (mappedIngs.isEmpty()) return

    val steps = stepsText.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val newRecipe = Recipe(
      id = "custom-${UUID.randomUUID()}",
      titlePl = cleanTitle,
      titleUk = cleanTitle,
      categoryId = category.id,
      timeMinutes = timeMinutes.coerceAtLeast(1),
      baseServings = servings.coerceAtLeast(1),
      ingredients = mappedIngs,
      stepsPl = steps,
      stepsUk = steps,
      isCustom = true,
      isFavorite = true
    )

    updateState(
      syncCloud = true,
      persistBlock = { db.saveRecipe(newRecipe) }
    ) { s ->
      s.copy(recipes = listOf(newRecipe) + s.recipes)
    }
  }

  fun deleteCustomRecipe(recipeId: String) {
    updateState(
      syncCloud = true,
      persistBlock = { db.deleteRecipe(recipeId) }
    ) { s ->
      s.copy(
        openedRecipeId = if (s.openedRecipeId == recipeId) null else s.openedRecipeId,
        recipes = s.recipes.filterNot { it.id == recipeId }
      )
    }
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
      aisleId = (explicitAisle ?: canonical?.aisle ?: AisleCategory.PANTRY_SPICES).id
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
          if (it.id == itemId) it.copy(
            quantity = KitchenEngine.roundQty(newQty),
            unitCode = newUnit.id,
            updatedAt = System.currentTimeMillis()
          ) else it
        }
      )
    }
  }

  fun incrementPantryItem(itemId: String) {
    val target = _uiState.value.pantry.firstOrNull { it.id == itemId } ?: return
    val nextQty = KitchenEngine.roundQty(target.quantity + target.unit.smartStep)
    updatePantryItemExact(itemId, nextQty, target.unit)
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
    val canonical = SeedCatalog.ingredients.firstOrNull { it.id == item.ingredientId }
    val restockQty = canonical?.typicalPackQty ?: (item.quantity * 2.0).coerceAtLeast(1.0)
    val restockUnit = canonical?.defaultUnit ?: item.unit
    val incoming = ShoppingItem(
      id = "shop-${UUID.randomUUID()}",
      ingredientId = item.ingredientId,
      namePl = item.namePl,
      nameUk = item.nameUk,
      neededQty = restockQty,
      unitCode = restockUnit.id,
      aisleId = item.aisleId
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
      aisleId = (canonical?.aisle ?: AisleCategory.PANTRY_SPICES).id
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

  fun togglePromoInShopping(promo: StorePromo) {
    val snap = _uiState.value
    // Promos for products outside the recipe catalog have a blank ingredientId; match those by promo id only.
    val promoIngredientId = promo.ingredientId.ifBlank { null }
    val existing = snap.shoppingList.firstOrNull {
      !it.isChecked && (it.attachedPromoId == promo.id || (promoIngredientId != null && it.ingredientId == promoIngredientId))
    }
    if (existing != null) {
      deleteShoppingItem(existing.id)
      return
    }

    val canonical = SeedCatalog.ingredients.firstOrNull { it.id == promo.ingredientId }
    val incoming = ShoppingItem(
      id = "shop-${UUID.randomUUID()}",
      ingredientId = promoIngredientId,
      namePl = promo.productTitlePl.ifBlank { canonical?.namePl.orEmpty() },
      nameUk = promo.productTitleUk.ifBlank { canonical?.nameUk.orEmpty() },
      neededQty = promo.packQty,
      unitCode = promo.packUnitCode,
      aisleId = canonical?.aisle?.id ?: AisleCategory.PANTRY_SPICES.id,
      attachedPromoId = promo.id,
      buyPackQty = promo.packQty,
      buyPackUnitCode = promo.packUnitCode
    )

    updateState(
      syncCloud = true,
      persistBlock = { s ->
        db.setSetting(SpizarniaDatabase.KEY_SELECTED_STORE, promo.storeId)
        db.replaceShopping(s.shoppingList)
      }
    ) { s ->
      val storePromos = s.promos.filter { it.storeId == promo.storeId }
      s.copy(
        selectedStoreId = promo.storeId,
        shoppingList = KitchenEngine.mergeIntoShopping(
          s.shoppingList,
          incoming,
          storePromos,
          SeedCatalog.ingredients
        )
      )
    }
    emitToast(stringsFor(snap.language).toastAddedToShopping(1))
  }

  fun toggleShoppingItemChecked(itemId: String) {
    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replaceShopping(s.shoppingList) }
    ) { s ->
      s.copy(
        shoppingList = s.shoppingList.map {
          if (it.id == itemId) it.copy(isChecked = !it.isChecked, updatedAt = System.currentTimeMillis())
          else it
        }
      )
    }
  }

  fun deleteShoppingItem(itemId: String) {
    updateState(
      syncCloud = true,
      persistBlock = { s -> db.replaceShopping(s.shoppingList) }
    ) { s ->
      s.copy(shoppingList = s.shoppingList.filterNot { it.id == itemId })
    }
  }

  fun clearShoppingList() {
    updateState(
      syncCloud = true,
      persistBlock = { db.replaceShopping(emptyList()) }
    ) { it.copy(shoppingList = emptyList()) }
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
  private fun currentCloudPayload(snap: KitchenUiState = _uiState.value) = CloudFamilyPayload(
    pantry = snap.pantry,
    shoppingList = snap.shoppingList,
    customRecipes = snap.recipes.filter { it.isCustom }
  )

  /** Creates a new family on the server (which picks the code) and uploads this device's state. */
  fun createFamily() {
    if (_uiState.value.isSyncingFamily) return
    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isSyncingFamily = true)
      val str = stringsFor(_uiState.value.language)
      cloudClient.createFamily(LiveCatalogSync.BAKED_SERVER_URL, currentCloudPayload())
        .onSuccess { code ->
          withContext(Dispatchers.IO) { db.setSetting(SpizarniaDatabase.KEY_FAMILY_CODE, code) }
          _uiState.value = _uiState.value.copy(familyCode = code, isSyncingFamily = false)
          emitToast(str.toastFamilyCreated)
        }
        .onFailure { err ->
          _uiState.value = _uiState.value.copy(isSyncingFamily = false)
          emitToast(familyErrorToast(err))
        }
    }
  }

  /** Joins an existing family. The code is only saved once the server confirms it exists. */
  fun joinFamilyByCode(rawCode: String) {
    val cleanCode = FamilyCode.normalize(rawCode)
    if (cleanCode == null) {
      emitToast(stringsFor(_uiState.value.language).toastFamilyNotFound)
      return
    }
    if (_uiState.value.isSyncingFamily) return

    viewModelScope.launch {
      _uiState.value = _uiState.value.copy(isSyncingFamily = true)
      cloudClient.pullFamilyState(LiveCatalogSync.BAKED_SERVER_URL, cleanCode)
        .onSuccess { cloudState ->
          withContext(Dispatchers.IO) { db.setSetting(SpizarniaDatabase.KEY_FAMILY_CODE, cleanCode) }
          updateState(
            syncCloud = false,
            persistBlock = { s ->
              db.replacePantry(s.pantry)
              db.replaceShopping(s.shoppingList)
            }
          ) { s ->
            s.copy(
              familyCode = cleanCode,
              isSyncingFamily = false,
              pantry = cloudState.pantry,
              shoppingList = cloudState.shoppingList
            )
          }
          emitToast(stringsFor(_uiState.value.language).toastSyncSuccess)
        }
        .onFailure { err ->
          _uiState.value = _uiState.value.copy(isSyncingFamily = false)
          emitToast(familyErrorToast(err))
        }
    }
  }

  private fun familyErrorToast(err: Throwable): String {
    val str = stringsFor(_uiState.value.language)
    return if (err is FamilyNotFoundException) str.toastFamilyNotFound else str.toastSyncFailed
  }

  private fun scheduleCloudPush() {
    if (!FamilyCode.isValid(_uiState.value.familyCode)) return
    cloudPushJob?.cancel()
    cloudPushJob = viewModelScope.launch {
      delay(900)
      pushCloudStateNow()
    }
  }

  private suspend fun pushCloudStateNow() {
    val snap = _uiState.value
    if (!FamilyCode.isValid(snap.familyCode)) return
    cloudClient.pushFamilyState(
      baseUrl = LiveCatalogSync.BAKED_SERVER_URL,
      familyCode = snap.familyCode,
      payload = currentCloudPayload(snap)
    )
    // Failures are silent: data stays local and the next change retries.
  }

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

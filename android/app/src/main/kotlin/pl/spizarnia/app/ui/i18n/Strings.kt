package pl.spizarnia.app.ui.i18n

import pl.spizarnia.app.model.AppLanguage

interface AppStrings {
  val appName: String
  val tabCook: String
  val tabPantry: String
  val tabShopping: String
  val tabPromos: String

  // Onboarding
  val onboardingTitle: String
  val onboardingSubtitle: String
  val onboardingLangLabel: String
  val onboardingStoreLabel: String
  val onboardingStartBtn: String

  // 1 · Cook
  val cookTitle: String
  fun cookSubtitle(pantryCount: Int, readyCount: Int): String
  val searchDishOrProductHint: String
  fun segReadyNow(count: Int): String
  fun segAlmost(count: Int): String
  fun segAll(count: Int): String
  val badgeAllAtHome: String
  fun badgeMissingCount(count: Int): String
  val alsoReadySection: String
  val almostReadySection: String
  val allDishesSection: String
  /** A recipe's total time: "45 хв", "3 год 15 хв"; from 10 h on, whole hours ("19 год"). */
  fun minutesShort(min: Int): String
  fun servingsShort(count: Int): String
  val emptyPantryTitle: String
  val emptyPantryBody: String
  val scanReceiptCta: String
  val goToPantryCta: String
  val noRecipesFound: String
  val noRecipesFoundHint: String
  val showAllRecipesBtn: String
  val filtersBtn: String
  fun filtersActiveBtn(count: Int): String
  val filterSheetTitle: String
  val sortSectionLabel: String
  val timeSectionLabel: String
  val cuisineSectionLabel: String
  val mealTypeSectionLabel: String
  val mealTimeSectionLabel: String
  val dietSectionLabel: String
  val quickEasySectionLabel: String
  val forWhomSectionLabel: String
  val equipmentSectionLabel: String
  val holidaysSectionLabel: String
  val resetFiltersBtn: String
  fun showFilteredDishesBtn(count: Int): String

  // 1.1 · Recipe Detail & 1.2 · Cooking Now
  val servingsLabel: String
  val recipeVariantsLabel: String
  fun ingredientsCountHeader(have: Int, total: Int): String
  val startCookingBtn: String
  val deductsAfterCookingHint: String
  fun addMissingToListBtn(count: Int): String
  fun allMissingInListBtn(count: Int): String
  val inShoppingBadge: String
  val optionalIngredient: String
  fun addIngredientToListContentDesc(name: String): String
  fun removeIngredientFromListContentDesc(name: String): String
  val cookingNowTitle: String
  fun stepProgress(current: Int, total: Int): String
  val nextStepBtn: String
  val finishAndDeductBtn: String
  val optAddDepletedLabel: String
  val optAddMissingLabel: String
  val deleteCustomRecipeBtn: String

  // 2 · Pantry & Add Product
  val pantryTitle: String
  fun pantryCountSubtitle(count: Int): String
  fun foundCount(count: Int): String
  val pantryInputHint: String
  val runningLowSection: String
  fun remainingQty(qty: String): String
  val toListBtn: String
  val removeFromListBtn: String
  val productNameLabel: String
  val qtyLabel: String
  val unitLabel: String
  val saveBtn: String
  val deleteBtn: String
  val cancelBtn: String
  val emptyPantryHint: String
  fun incrementQtyContentDesc(name: String): String
  fun toastPantryDeleted(name: String): String
  fun toastCheckupFinished(name: String): String
  fun toastCheckupWasted(name: String): String

  // Pantry check-up ("is it finished?")
  val checkupBannerTitle: String
  fun checkupBannerSubtitle(names: List<String>, extra: Int): String
  fun checkupProgress(number: Int, total: Int): String
  val checkupQuestionFinished: String
  val checkupQuestionFresh: String
  fun checkupLyingLong(days: Int): String
  fun checkupLyingShort(days: Int): String
  val checkupYesFinished: String
  val checkupStillHave: String
  val checkupLittleLeft: String
  val checkupWasted: String
  val checkupAddToShopping: String
  val checkupStillFresh: String
  val checkupAlreadyEaten: String
  val checkupLater: String
  val checkupAllDoneToast: String
  val remindersRow: String
  val remindersHint: String
  val householdRow: String
  val householdHint: String
  val resetLearningRow: String
  val resetLearningAsk: String
  val resetLearningAskBody: String
  val familyCodeMistyped: String
  val clearFieldBtn: String
  val addFavoriteBtn: String
  val removeFavoriteBtn: String
  val pushChannelName: String
  val pushTitle: String
  val pushRow: String
  val pushHint: String
  val pushHourRow: String
  val toastPushDenied: String
  val promoAlertsChannelName: String
  val promoAlertsRow: String
  val promoAlertsHint: String
  val promoAlertsHourRow: String
  val promoAlertsStoresLabel: String
  val promoAlertShoppingTitle: String
  fun promoAlertShoppingBody(name: String, price: String, store: String, until: String, extra: Int): String
  val promoAlertLowPantryTitle: String
  fun promoAlertLowPantryBody(name: String, price: String, store: String, until: String, extra: Int): String
  val promoAlertNewOffersTitle: String
  fun promoAlertNewOffersBody(stores: String, count: Int): String
  val toastLearningReset: String
  val undoBtn: String
  val closeBtn: String
  val backBtn: String
  fun decrementQtyContentDesc(name: String): String
  val pantryNothingFound: String
  fun pantryAddFromCatalogBtn(query: String): String

  // 3 · Shopping & In-Store Mode
  val shoppingTitle: String
  val estimatedTotalLabel: String
  fun savingsLabel(amount: String): String
  val addShoppingInputHint: String
  fun inCartHeader(count: Int): String
  val iAmInStoreBtn: String
  val exitStoreModeBtn: String
  fun inStoreProgress(done: Int, total: Int): String
  fun moveBoughtToPantryBtn(count: Int): String
  val emptyShoppingTitle: String
  val emptyShoppingBody: String
  val clearListBtn: String
  val shareListBtn: String
  fun packsNote(packs: Int, promoLabel: String): String
  fun toastShoppingDeleted(name: String): String
  /** Under a list row swiped to the left. */
  val swipeToPantry: String
  fun toastItemToPantry(name: String): String
  /** In the sheet of a product already ticked off: takes the tick back. */
  val backToListBtn: String
  val toastListCleared: String
  val addFromCatalogCta: String
  val pinToStoreLabel: String
  /** Under the name when the shop only sells more than the recipe asks for. */
  fun neededQtyNote(qty: String): String
  val autoStoreOption: String
  val singleStoreModeTab: String
  val splitStoreModeTab: String
  val splitTotalLabel: String
  val splitPickStoresTitle: String
  fun splitStoresPill(count: Int): String
  fun splitExtraSavings(amount: String): String
  fun allStoresTab(count: Int): String
  fun multiBuyNudgeChip(label: String, extraPacks: Int): String

  // 3.1 · Full-screen product catalog
  val catalogAddToListTitle: String
  val catalogAddToPantryTitle: String
  val catalogSearchHint: String
  val catalogPromosFilter: String
  val catalogFrequentSection: String
  val catalogCategoriesSection: String
  val catalogTopDealsSection: String
  val catalogNoResults: String
  val catalogTryOtherWord: String
  fun catalogNoResultsIn(aisle: String): String
  val catalogSearchEverywhereBtn: String
  val catalogDoneBtn: String
  val ownEntrySubtitle: String
  val anyBrandLabel: String
  fun catalogMinBuyNudge(packs: Int): String
  fun catalogShoppingFooter(count: Int, total: String): String
  fun catalogPantryFooter(count: Int): String
  val pantrySearchHint: String

  // 4 · Promos & Dishes With Product
  val promosTitle: String
  val promoDishesTitle: String
  val promosSubtitle: String
  val refreshLivePromosBtn: String
  val chainsSourceLabel: String
  /** When the server last read the chosen chain: "24.12". */
  fun offersReadOn(day: String): String
  /** Under an offer's details: a leaflet may be read wrong or be out of date. */
  val shopPriceDecides: String
  fun lowestPrice30Line(price: String): String
  fun storeHasNoLeaflet(store: String): String
  fun storeOffersUnavailable(store: String): String
  val openStorePageBtn: String
  val noCurrentPromos: String
  val pickAnotherStore: String
  val toastPromosNotLoaded: String
  val promoSearchHint: String
  val clearSearchBtn: String
  val priceInLeaflet: String

  /** What it takes to pay a deal's price, in the shopper's words. */
  fun perPackWhenBuying(packs: Int): String
  fun singlePackCosts(price: String): String
  val singlePackFullPrice: String
  fun takeAndPay(take: Int, pay: Int): String
  fun secondPackCheaper(percent: Int): String
  fun offUsualPrice(percent: Int): String
  val conditionInLeaflet: String
  val noPriceInLeaflet: String
  fun onlyWithCard(card: String): String
  /** "Od 28.12" and "Do 03.01", as the feed words them, in this language. */
  fun offerDay(label: String): String
  fun priceFor(weight: String): String
  fun packsLimit(packs: Int): String
  fun showInLeafletBtn(page: Int): String
  fun dealFromPacks(packs: Int): String
  val storeCardsRow: String
  val storeCardsHint: String
  val noPromosFound: String
  fun productsInPromo(count: Int): String
  fun promoContentsTitle(count: Int): String
  fun priceFrom(price: String): String
  val dishesWithThesePromosTitle: String

  // Store comparison
  val compareStoresTitle: String
  val compareStoresHint: String
  fun cheapestStoreLine(store: String, price: String): String
  val cheapestTag: String
  val aboutTheSameTag: String
  fun dealsOfTotal(deals: Int, total: Int): String
  val usualPriceLabel: String
  fun itemsWithoutPrice(count: Int): String
  val showStorePrices: String

  // 5 · Profile
  val profileTitle: String
  val sharedPantryTitle: String
  val sharedPantrySubtitle: String
  val yourFamilyCodeLabel: String
  val shareCodeBtn: String
  fun familyShareMessage(code: String): String
  val createFamilyBtn: String
  val haveCodeJoinBtn: String
  val enterFamilyCodeTitle: String
  val joinFamilyExplain: String
  val leaveFamilyBtn: String
  val leaveFamilyTitle: String
  val leaveFamilyText: String
  val deleteFamilyToggle: String
  val familyOutOfSync: String
  val joinBtn: String
  val myStoreRow: String
  val languageRow: String
  val keepScreenOnRow: String
  val keepScreenOnHint: String
  val favoriteDishesRow: String
  val cookHistoryRow: String
  val addOwnRecipeRow: String
  val emptyFavoritesHint: String
  val emptyHistoryHint: String

  // Custom Recipe Sheet
  val newRecipeTitle: String
  val recipeNameLabel: String
  val dishTypeLabel: String
  val timeMinLabel: String
  val addIngredientRowBtn: String
  val stepsInputHint: String
  val stepsLabel: String
  val ingredientsLabel: String
  /** Why the recipe cannot be saved yet, over the switched-off button. */
  val saveNeedsTitle: String
  val saveNeedsIngredient: String
  fun saveNeedsQty(name: String): String
  val saveRecipeBtn: String

  // Scanner (receipt, barcode, produce photo)
  val scanQuickReceiptBtn: String
  val scanQuickBarcodeBtn: String
  val scanQuickPhotoBtn: String
  val scannerTitle: String
  val cameraPermissionTitle: String
  val cameraPermissionBody: String
  val grantCameraBtn: String
  val capturePhotoBtn: String
  val pickFromGalleryBtn: String
  val scanningInProgress: String
  fun scanningStep(step: Int, steps: Int): String
  val scanAgainBtn: String

  // Receipt review
  val receiptReviewTitle: String
  fun receiptReviewSubtitle(selected: Int, total: Int): String
  val receiptSelectAllBtn: String
  val receiptAddBarcodeBtn: String
  fun receiptTotal(amount: String): String
  val receiptEmptyResult: String
  val receiptFromFileBtn: String
  /** Under the camera: a receipt need not fit in one picture. */
  val receiptPartsHint: String
  /** The same while more is being added to a list already read. */
  fun receiptAddingHint(items: Int): String
  val receiptAddPhotoBtn: String
  val receiptNothingNew: String
  fun receiptNotOpened(count: Int): String
  fun receiptPartsUnread(count: Int): String
  fun receiptFilesLeftOut(count: Int): String
  fun receiptPagesLeftOut(count: Int): String
  val receiptClosed: String
  val photoNotTaken: String
  val barcodeShopScaleHint: String
  val receiptEditItemTitle: String
  val receiptLearnedHint: String
  fun receiptHiddenSummary(count: Int, kinds: String): String
  val receiptHiddenReadyToEat: String
  val receiptHiddenNonFood: String
  val receiptHiddenAlcohol: String
  val receiptShowHiddenBtn: String
  fun receiptAllHidden(count: Int): String
  fun addRecognizedToPantryBtn(count: Int): String

  // Barcode EAN + ODbL
  val barcodeHintText: String
  val barcodeManualPlaceholder: String
  val barcodeLookupBtn: String
  val barcodeFoundLabel: String
  val barcodeUnknownLabel: String
  val shareBarcodeNameLabel: String
  val shareBarcodeNameHint: String
  val labelHelpTitle: String
  val labelHelpHint: String
  val labelFrontBtn: String
  val labelIngredientsBtn: String
  val labelNutritionBtn: String
  val labelReading: String
  val labelNothingFound: String
  val labelIngredientsHeader: String
  val labelNutritionHeader: String
  fun nutrientName(key: String): String
  val addToPantrySingleBtn: String
  val odblAttributionNote: String
  val openDataLicensesRow: String
  val openDataLicensesBody: String
  val licensesRow: String
  val licensesPhotos: String
  val licensesParts: String
  val licensesTexts: String
  fun appVersion(name: String): String
  val dietNote: String
  val barcodeMistyped: String
  val produceNotRead: String
  val photoNotOpened: String
  val notifAskMutedNote: String

  // Photo Produce Top-3
  val photoProduceHint: String
  val photoTop3Title: String
  val photoTapCorrectHint: String
  val photoOtherProduct: String
  val photoNotProduceTitle: String
  val photoNotProduceBody: String

  // Toasts
  fun toastAddedToShopping(count: Int): String
  fun toastAddedToPantryCount(count: Int): String
  fun toastCooked(title: String, deducted: Int, toShop: Int): String
  fun toastMovedToPantry(count: Int): String
  fun toastPromosUpdated(count: Int): String
  val toastSyncSuccess: String
  val toastFamilyCreated: String
  val toastFamilyNotFound: String
  val toastFamilyLeft: String
  val toastFamilyDeleted: String
  val toastFamilyGone: String
  val toastNotSaved: String
  val toastSyncFailed: String
  val toastMappingLearned: String
  val toastBarcodeNotFound: String
  fun barcodeManufacturerHint(brand: String): String
  val suggestChangeCta: String
  val suggestNewRecipeCta: String
  val suggestTitle: String
  val suggestPlaceholder: String
  val suggestKindPhoto: String
  val suggestKindFix: String
  val suggestKindNew: String
  val suggestKindOther: String
  val suggestKindReport: String
  val suggestHint: String
  val suggestSend: String
  val suggestionTooShort: String
  val suggestionSent: String
  val suggestionRejected: String
  val suggestionRateLimited: String
  val suggestionFailed: String
  val myRecipesRow: String
  val editRecipeTitle: String
  val editRecipeBtn: String
  val recipeScopeLabel: String
  val scopeOnlyMe: String
  val scopeFamily: String
  val scopeFamilyHint: String
  val scopeFamilyNoFamilyHint: String
  val scopeUnshareHint: String
  val badgeFamilyRecipe: String
  val badgeMyRecipe: String
  val ingredientNotInCatalogHint: String
  val removeIngredientCd: String
  val unitPickerCd: String
  val recipePhotoLabel: String
  val takePhotoBtn: String
  val pickPhotoBtn: String
  val removePhotoBtn: String
  val photoLocalHint: String
  /** Caption on a recipe photo generated for the app. */
  val photoGeneratedCredit: String
  val cameraUnavailable: String
  val deleteRecipeConfirmTitle: String
  val deleteRecipeConfirmBody: String
  val deleteSharedRecipeConfirmBody: String
  val emptyMyRecipesHint: String
  val toastRecipeSaved: String
  val offerRecipeBtn: String
  val offerRecipeAgainBtn: String
  val offerRecipeTitle: String
  val offerRecipeBody: String
  val offerRecipeConsent: String
  val offerRecipeFixTitle: String
  val offerRecipeFixFirst: String
  val offerRecipeSent: String
  val privacyLink: String
  val problemTitle: String
  val problemNoIngredients: String
  val problemTooManyIngredients: String
  fun problemNotInCatalog(names: String): String
  val problemAmount: String
  val problemNoSteps: String
  val problemSteps: String
  val problemTime: String
  val problemServings: String
  val submissionPending: String
  val submissionAccepted: String
  val submissionPublished: String
  val submissionRejected: String

  // 1.2 · Cooking mode (pager, timers, finish summary)
  val cookPrepTitle: String
  val cookPrepIngredientsHeader: String
  val cookToolsHeader: String
  val cookPrepAheadHeader: String
  fun cookOvenPreheat(celsius: Int, mode: String, minutes: Int): String
  fun ovenModeName(mode: String): String
  fun ovenBadge(celsius: Int, mode: String): String
  val cookStatusHave: String
  fun cookStatusPartly(have: String): String
  val cookStatusMissing: String
  val cookStatusOtherUnits: String
  val cookAddToList: String
  val cookInList: String
  val cookStartStepsBtn: String
  val cookPrevBtn: String
  val cookNextBtn: String
  val cookToSummaryBtn: String
  val cookStepsOverviewTitle: String
  fun heatName(heat: String): String
  fun timerStartBtn(spec: String): String
  val timerPauseBtn: String
  val timerResumeBtn: String
  val timerCancelBtn: String
  val timerPlusMinuteBtn: String
  val timerDoneTitle: String
  val timerReminderTitle: String
  val timerStopBtn: String
  val timerPausedLabel: String
  val timerOpenStepBtn: String
  fun timerMoreWaiting(count: Int): String
  fun timerDefaultLabel(step: Int): String
  fun timerPillCd(label: String, time: String): String
  fun parallelHint(step: Int): String
  val cookServingsTitle: String
  val cookServingsWarning: String
  val bakingTimeNote: String
  val eggsRoundedNote: String
  val textStepHint: String
  val finishTitle: String
  val finishSubtitle: String
  val deductNotUsedBtn: String
  val deductUsedAllBtn: String
  val deductOtherUnits: String
  val deductMissing: String
  fun deductLeft(qty: String): String
  fun deductInRecipe(qty: String): String
  val markFavouriteRow: String
  val exitCookingTitle: String
  val exitCookingBody: String
  val exitCookingKeepBtn: String
  val exitCookingEndBtn: String
  val exitCookingStayBtn: String
  fun resumeCookingBanner(title: String, step: Int): String
  fun resumeCookingTimers(count: Int): String
  val keepScreenOnCookingRow: String
  val keepScreenOnCookingHint: String
  val cookServingsCd: String
  val cookExitCd: String
  val cookProgressCd: String
  fun ingredientChipCd(name: String, amount: String): String
  fun toolName(id: String): String
  fun actionName(id: String): String

  // 1.3 · Background timers, notifications, prepare ahead, oven reminder
  /** "8 год", "30 хв", "1 год 30 хв". */
  fun durationShort(minutes: Int): String
  val notifChannelCooking: String
  val notifChannelTimer: String
  /** Ring notification text ("Час вийшов"). */
  val timerNotifDoneText: String
  /** Ongoing notification text when there is no label. */
  val timerNotifRunningText: String
  fun prepReadyNotifTitle(dish: String): String
  val prepReadyNotifText: String
  val notifAskTitle: String
  val notifAskBody: String
  val notifAskAllowBtn: String
  val notifAskLaterBtn: String
  val notifOffLine: String
  val notifOffBtn: String
  val backgroundRestrictedLine: String
  val exactAlarmHint: String
  val exactAlarmBtn: String
  fun ovenTurnOnBanner(celsius: Int, mode: String): String
  /** The same, [minutes] into a long step. */
  fun ovenTurnOnLaterBanner(celsius: Int, mode: String, minutes: Int): String
  val prepAheadBlockTitle: String
  fun prepAheadLead(minutes: Int): String
  val prepAheadAskTitle: String
  val prepAheadAskBody: String
  val prepAheadYesBtn: String
  fun prepAheadRemindBtn(minutes: Int): String
  /** "завтра о 8:00". */
  fun reminderMoment(clock: String, inDays: Int): String
  fun prepReminderSetToast(moment: String): String
  fun prepReminderWaiting(moment: String): String
  val prepReminderCancelBtn: String
  val notifChannelPrep: String
  /** [ago] from [durationShort]. */
  fun timerMissedText(ago: String): String
  val finishTimersTitle: String
  fun finishTimersBody(timers: String): String
  fun otherDishTitle(dish: String): String
  val otherDishBody: String
  val otherDishReturnBtn: String
  val otherDishStartBtn: String
  val discardRecipeTitle: String
  val discardRecipeBody: String
  val discardBtn: String
  val keepWritingBtn: String
  val prepReminderNoNotifToast: String
}

object UkStrings : AppStrings {
  override val appName = "Spiżarnia"
  override val tabCook = "Готувати"
  override val tabPantry = "Комора"
  override val tabShopping = "Список"
  override val tabPromos = "Акції"

  override val onboardingTitle = "Spiżarnia"
  override val onboardingSubtitle = "Впишіть продукти вдома — ми підкажемо страви й зберемо список зі знижками."
  override val onboardingLangLabel = "Мова"
  override val onboardingStoreLabel = "Мій основний магазин"
  override val onboardingStartBtn = "Почати"

  override val cookTitle = "Що приготуємо?"
  override fun cookSubtitle(pantryCount: Int, readyCount: Int) = "Вдома ${productsUk(pantryCount)}"
  override val searchDishOrProductHint = "Страва або продукт"
  override fun segReadyNow(count: Int) = "Можна зараз · $count"
  override fun segAlmost(count: Int) = "Майже · $count"
  override fun segAll(count: Int) = "Усі · $count"
  override val badgeAllAtHome = "Є все вдома"
  override fun badgeMissingCount(count: Int) = "Бракує $count"
  override val alsoReadySection = "Теж можна зараз"
  override val almostReadySection = "Бракує 1–2 продуктів"
  override val allDishesSection = "Усі рецепти"
  override fun minutesShort(min: Int) = if (min < 120) "$min хв" else durationShort(roundLongMinutes(min))
  override fun servingsShort(count: Int) = when {
    count % 10 == 1 && count % 100 != 11 -> "$count порція"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "$count порції"
    else -> "$count порцій"
  }
  override val emptyPantryTitle = "Комора поки порожня"
  override val emptyPantryBody = "Відскануйте чек або штрихкоди — продукти потраплять у комору, і ви одразу побачите страви на сьогодні."
  override val scanReceiptCta = "Сканувати чек"
  override val goToPantryCta = "Відкрити комору"
  override val noRecipesFound = "Таких страв немає"
  override val noRecipesFoundHint = "Змініть слово в пошуку або приберіть фільтри."
  override val showAllRecipesBtn = "Показати всі рецепти"
  override val filtersBtn = "Фільтри"
  override fun filtersActiveBtn(count: Int) = "Фільтри · $count"
  override val filterSheetTitle = "Фільтри та сортування"
  override val sortSectionLabel = "Сортування"
  override val timeSectionLabel = "Час приготування"
  override val cuisineSectionLabel = "Кухня світу"
  override val mealTypeSectionLabel = "Тип страви"
  override val mealTimeSectionLabel = "Прийом їжі"
  override val dietSectionLabel = "Харчування"
  override val quickEasySectionLabel = "Швидко й просто"
  override val forWhomSectionLabel = "Для кого й нагода"
  override val equipmentSectionLabel = "Техніка"
  override val holidaysSectionLabel = "Свята"
  override val resetFiltersBtn = "Скинути"
  override fun showFilteredDishesBtn(count: Int) = "Показати страви · $count"

  override val servingsLabel = "Порції"
  override val recipeVariantsLabel = "Варіант страви"
  // Shown in capitals, where "2 З 4" reads as 234.
  override fun ingredientsCountHeader(have: Int, total: Int) = "Інгредієнти · $have/$total"
  override val startCookingBtn = "Почати готувати"
  override val deductsAfterCookingHint = "Після приготування продукти спишуться з комори"
  override fun addMissingToListBtn(count: Int) = "Докупити у список · $count"
  override fun allMissingInListBtn(count: Int) = "У списку покупок · $count"
  override val inShoppingBadge = "У списку"
  override val optionalIngredient = "За бажанням"
  override fun addIngredientToListContentDesc(name: String) = "Додати у список: $name"
  override fun removeIngredientFromListContentDesc(name: String) = "Прибрати зі списку: $name"
  override val cookingNowTitle = "Готую зараз"
  override fun stepProgress(current: Int, total: Int) = "Крок $current з $total"
  override val nextStepBtn = "Наступний крок"
  override val finishAndDeductBtn = "Готово"
  override val optAddDepletedLabel = "Додати у список продукти, що закінчаться"
  override val optAddMissingLabel = "Додати у список продукти, яких бракує"
  override val deleteCustomRecipeBtn = "Видалити"

  override val pantryTitle = "Комора"
  override fun pantryCountSubtitle(count: Int) = "${productsUk(count)} вдома"
  override fun foundCount(count: Int) = "Знайдено: $count"
  override val pantryInputHint = "Додати або знайти продукт"
  override val runningLowSection = "Закінчується"
  override fun remainingQty(qty: String) = "залишилось $qty"
  override val toListBtn = "У список"
  override val removeFromListBtn = "Прибрати зі списку"
  override val productNameLabel = "Назва продукту"
  override val qtyLabel = "Кількість"
  override val unitLabel = "Одиниця"
  override val saveBtn = "Зберегти"
  override val deleteBtn = "Видалити"
  override val cancelBtn = "Скасувати"
  override val emptyPantryHint = "Додайте продукти через поле зверху або відскануйте чек чи штрихкод."
  override fun incrementQtyContentDesc(name: String) = "Додати кількість: $name"
  override fun toastPantryDeleted(name: String) = "Видалено: $name"
  override fun toastCheckupFinished(name: String) = "Закінчилось: $name. Прибрано з комори"
  override fun toastCheckupWasted(name: String) = "Викинуто: $name. Прибрано з комори"

  override val checkupBannerTitle = "Перевірте комору"
  override fun checkupBannerSubtitle(names: List<String>, extra: Int) =
    "Можливо, закінчилось: " + names.joinToString(", ") + if (extra > 0) " і ще $extra" else ""
  override fun checkupProgress(number: Int, total: Int) = "Питання $number з $total"
  override val checkupQuestionFinished = "Чи закінчилось?"
  override val checkupQuestionFresh = "Ще свіже?"
  override fun checkupLyingLong(days: Int) = when {
    days <= 0 -> "Додано сьогодні"
    else -> "Лежить $days ${ukDays(days)}"
  }
  override fun checkupLyingShort(days: Int) = "лежить $days ${ukDays(days)}"
  override val checkupYesFinished = "Так, закінчилось"
  override val checkupStillHave = "Ще є"
  override val checkupLittleLeft = "Лишилось трохи"
  override val checkupWasted = "Викинули"
  override val checkupAddToShopping = "Додати в покупки"
  override val checkupStillFresh = "Ще свіже"
  override val checkupAlreadyEaten = "Вже з'їли"
  override val checkupLater = "Пізніше"
  override val checkupAllDoneToast = "Комору перевірено"
  override val remindersRow = "Нагадувати про продукти"
  override val remindersHint = "Спитаємо, чи закінчився продукт, що довго лежить"
  override val householdRow = "Людей у домі"
  override val householdHint = "Щоб точніше рахувати, на скільки вистачає продуктів"
  override val resetLearningRow = "Скинути навчання"
  override val resetLearningAsk = "Скинути навчання?"
  override val resetLearningAskBody = "Додаток забуде, на скільки днів вам вистачає продуктів. Якщо ви в сім'ї — то для всіх у ній."
  override val familyCodeMistyped = "Перевірте код: 12 знаків, латинські літери й цифри. У коді немає 0, 1, I, L та O."
  override val clearFieldBtn = "Очистити"
  override val addFavoriteBtn = "Додати в улюблені"
  override val removeFavoriteBtn = "Прибрати з улюблених"
  override val pushChannelName = "Нагадування про комору"
  override val pushTitle = "Перевірте комору"
  override val pushRow = "Сповіщення"
  override val pushHint = "Раз на день, лише коли є що перевірити"
  override val pushHourRow = "Година сповіщення"
  override val toastPushDenied = "Сповіщення вимкнені в налаштуваннях телефону"
  override val promoAlertsChannelName = "Акції в магазинах"
  override val promoAlertsRow = "Сповіщення про акції"
  override val promoAlertsHint = "Не частіше ніж раз на день — нові знижки на ваші товари"
  override val promoAlertsHourRow = "Коли перевіряти"
  override val promoAlertsStoresLabel = "Які магазини відстежувати"
  override val promoAlertShoppingTitle = "Знижка на товар зі списку"
  override fun promoAlertShoppingBody(name: String, price: String, store: String, until: String, extra: Int): String {
    val tail = if (until.isNotBlank()) ", $until" else ""
    val more = if (extra > 0) " (та ще $extra)" else ""
    return "$name: $price у $store$tail$more"
  }
  override val promoAlertLowPantryTitle = "Закінчується? Є акція"
  override fun promoAlertLowPantryBody(name: String, price: String, store: String, until: String, extra: Int): String {
    val tail = if (until.isNotBlank()) ", $until" else ""
    val more = if (extra > 0) " (та ще $extra)" else ""
    return "$name: $price у $store$tail$more"
  }
  override val promoAlertNewOffersTitle = "Нові акції в магазинах"
  override fun promoAlertNewOffersBody(stores: String, count: Int) =
    "$stores: $count нових акцій. Перегляньте, що вигідно взяти."
  override val toastLearningReset = "Навчання скинуто"
  override val undoBtn = "Повернути"
  override val closeBtn = "Закрити"
  override val backBtn = "Назад"
  override fun decrementQtyContentDesc(name: String) = "Зменшити кількість: $name"
  override val pantryNothingFound = "У коморі такого ще немає."
  override fun pantryAddFromCatalogBtn(query: String) = "Додати «$query» з каталогу"

  override val shoppingTitle = "Список"
  override val estimatedTotalLabel = "Орієнтовно"
  override fun savingsLabel(amount: String) = "економія $amount"
  override val addShoppingInputHint = "Додати продукт"
  override fun inCartHeader(count: Int) = "У кошику · $count"
  override val iAmInStoreBtn = "Я в магазині"
  override val exitStoreModeBtn = "Вийти з режиму"
  override fun inStoreProgress(done: Int, total: Int) = "У кошику $done з $total"
  override fun moveBoughtToPantryBtn(count: Int) = "Розкласти в комору · $count"
  override val emptyShoppingTitle = "Список покупок порожній"
  override val emptyShoppingBody = "Додайте продукти вручну, з рецепту або прямо з розділу акцій."
  override val clearListBtn = "Очистити список"
  override val shareListBtn = "Надіслати список"
  override fun packsNote(packs: Int, promoLabel: String) =
    if (packs > 1) "$packs уп · $promoLabel" else promoLabel
  override fun toastShoppingDeleted(name: String) = "Прибрано зі списку: $name"
  override val swipeToPantry = "В комору"
  override fun toastItemToPantry(name: String) = "У коморі: $name"
  override val backToListBtn = "Повернути до списку"
  override val toastListCleared = "Список очищено"
  override val addFromCatalogCta = "Додати продукти"
  override val pinToStoreLabel = "Магазин"
  override fun neededQtyNote(qty: String) = "Потрібно $qty, купуєте цілу упаковку"
  override val autoStoreOption = "Авто"
  override val singleStoreModeTab = "В 1 магазині"
  override val splitStoreModeTab = "Поділити по знижках"
  override val splitTotalLabel = "Разом по магазинах"
  override val splitPickStoresTitle = "Куди готові заїхати"
  override fun splitStoresPill(count: Int) = if (count == 1) "1 магазин" else if (count in 2..4) "$count магазини" else "$count магазинів"
  override fun splitExtraSavings(amount: String) = "на $amount дешевше, ніж в 1 магазині"
  override fun allStoresTab(count: Int) = "Усі · $count"
  override fun multiBuyNudgeChip(label: String, extraPacks: Int) = "$label · +$extraPacks"

  override val catalogAddToListTitle = "Додати до списку"
  override val catalogAddToPantryTitle = "Додати в комору"
  override val catalogSearchHint = "Що шукаємо?"
  override val catalogPromosFilter = "Акції"
  override val catalogFrequentSection = "Часто додаєте"
  override val catalogCategoriesSection = "Категорії"
  override val catalogTopDealsSection = "Акції тижня"
  override val catalogNoResults = "Нічого не знайдено"
  override val catalogTryOtherWord = "Спробуйте інше слово або приберіть фільтри."
  override fun catalogNoResultsIn(aisle: String) = "Шукали лише тут: $aisle"
  override val catalogSearchEverywhereBtn = "Шукати всюди"
  override val catalogDoneBtn = "Готово"
  override val ownEntrySubtitle = "Власний запис"
  override val anyBrandLabel = "Будь-яка марка"
  override fun catalogMinBuyNudge(packs: Int) = "Візьміть $packs — діє акція"
  override fun catalogShoppingFooter(count: Int, total: String) = "У списку ${productsUk(count)} · ~$total"
  override fun catalogPantryFooter(count: Int) = "У коморі ${productsUk(count)}"
  override val pantrySearchHint = "Пошук у коморі…"

  override val promosTitle = "Акції"
  override val promoDishesTitle = "Страви з цим продуктом"
  override val promosSubtitle = "Спершу — те, що є у ваших рецептах"
  override val refreshLivePromosBtn = "Оновити газетки"
  override val chainsSourceLabel = "Ціни з офіційних сайтів мереж"
  override fun offersReadOn(day: String) = "прочитано $day"
  override val shopPriceDecides = "Остаточну ціну визначає магазин"
  override fun lowestPrice30Line(price: String) = "Найнижча ціна за 30 днів: $price"
  override fun storeHasNoLeaflet(store: String) = "$store зараз не має газетки з продуктами"
  override fun storeOffersUnavailable(store: String) = "Ми не можемо автоматично отримати пропозиції мережі $store"
  override val openStorePageBtn = "Відкрити сайт мережі"
  override val noCurrentPromos = "Немає актуальних акцій. Перевірте інтернет і оновіть."
  override val pickAnotherStore = "Оберіть магазин вище"
  override val toastPromosNotLoaded = "Не вдалося завантажити акції. Перевірте інтернет"
  override val promoSearchHint = "Пошук продукту в акціях"
  override val clearSearchBtn = "Очистити пошук"
  override val priceInLeaflet = "Ціна в газетці"
  override fun perPackWhenBuying(packs: Int) = "за 1 шт при купівлі $packs"
  override fun singlePackCosts(price: String) = "1 шт — $price"
  override val singlePackFullPrice = "1 шт — без знижки"
  override fun takeAndPay(take: Int, pay: Int) = "Берете $take, платите за $pay"
  override fun secondPackCheaper(percent: Int) = if (percent >= 100) "Друга шт безкоштовно" else "Друга шт на $percent% дешевше"
  override fun offUsualPrice(percent: Int) = "−$percent% від звичайної ціни"
  override val conditionInLeaflet = "Є умова, дивіться в газетці"
  override val noPriceInLeaflet = "Ціни в газетці немає"
  override fun onlyWithCard(card: String) = "З карткою $card"
  override fun offerDay(label: String) = when {
    label.startsWith("Od ") -> "Від " + label.removePrefix("Od ")
    label.startsWith("Do ") -> "До " + label.removePrefix("Do ")
    label == "Gazetka tygodnia" -> "Газетка тижня"
    else -> label
  }
  override fun priceFor(weight: String) = "за $weight"
  override fun packsLimit(packs: Int) = "Ліміт: $packs шт"
  override fun showInLeafletBtn(page: Int) = if (page > 0) "Показати в газетці, стор. $page" else "Показати в газетці"
  override fun dealFromPacks(packs: Int) = "акція від $packs шт"
  override val storeCardsRow = "Картки магазинів"
  override val storeCardsHint = "Ціни «з карткою» рахуємо лише там, де вона у вас є"
  override val noPromosFound = "Немає такої акції в цьому магазині"
  override fun productsInPromo(count: Int): String {
    val word = when {
      count % 10 == 1 && count % 100 != 11 -> "продукт"
      count % 10 in 2..4 && count % 100 !in 12..14 -> "продукти"
      else -> "продуктів"
    }
    return "$count $word в акції"
  }
  override fun promoContentsTitle(count: Int) = "Що входить в акцію · $count"
  override fun priceFrom(price: String) = "від $price"
  override val dishesWithThesePromosTitle = "Страви з цими продуктами"
  override val compareStoresTitle = "Порівняння магазинів"
  override val compareStoresHint =
    "Сума орієнтовна: ціни акцій узято з газеток. Де акції немає, стоїть звичайна ціна, однакова для всіх магазинів."
  override fun cheapestStoreLine(store: String, price: String) = "Найдешевше: $store, ~$price"
  override val cheapestTag = "Найдешевше"
  override val aboutTheSameTag = "майже так само"
  override fun dealsOfTotal(deals: Int, total: Int) = "За акцією: $deals з $total"
  override val usualPriceLabel = "звичайна ціна"
  override fun itemsWithoutPrice(count: Int) = "Без ціни, не враховано: $count"
  override val showStorePrices = "Показати ціни продуктів"

  override val profileTitle = "Профіль"
  override val sharedPantryTitle = "Спільна комора"
  override val sharedPantrySubtitle = "Список і продукти — на всіх телефонах сім'ї"
  override val yourFamilyCodeLabel = "Код вашої сім'ї"
  override val shareCodeBtn = "Поділитися"
  override fun familyShareMessage(code: String) = "Приєднуйся до нашої спільної комори в додатку Spiżarnia! Код сім'ї: $code"
  override val createFamilyBtn = "Створити код"
  override val haveCodeJoinBtn = "У мене є код — приєднатися"
  override val enterFamilyCodeTitle = "Введіть код сім'ї"
  override val joinFamilyExplain = "Ваша комора, список покупок і рецепти «Моя сім'я» додадуться до сімейних, і їх побачать усі в сім'ї. Нічого не зникне, а однакові продукти не подвояться."
  override val leaveFamilyBtn = "Вийти із сім'ї"
  override val leaveFamilyTitle = "Вийти із сім'ї?"
  override val leaveFamilyText = "Комора, список і рецепти лишаться на цьому телефоні, але більше не оновлюватимуться разом з іншими."
  override val deleteFamilyToggle = "Видалити сім'ю для всіх: код перестане діяти, у кожного лишиться своя копія. Потім можна створити новий код"
  override val familyOutOfSync = "Останні зміни ще не дійшли до сім'ї. Перевірте інтернет; якщо він є, приберіть зайве з комори чи списку."
  override val joinBtn = "Приєднатися"
  override val myStoreRow = "Мій магазин"
  override val languageRow = "Мова"
  override val keepScreenOnRow = "Не гасити екран у магазині"
  override val keepScreenOnHint = "Вмикається кнопкою «Я в магазині»"
  override val favoriteDishesRow = "Улюблені страви"
  override val cookHistoryRow = "Історія приготування"
  override val addOwnRecipeRow = "Додати власний рецепт"
  override val emptyFavoritesHint = "Натисніть серце на сторінці рецепту, щоб зберегти страву."
  override val emptyHistoryHint = "Тут з'являться страви після приготування."

  override val newRecipeTitle = "Новий рецепт"
  override val recipeNameLabel = "Назва страви"
  override val dishTypeLabel = "Тип страви"
  override val timeMinLabel = "Час (хв)"
  override val addIngredientRowBtn = "Додати інгредієнт"
  override val stepsInputHint = "Кожен крок з нового рядка"
  override val stepsLabel = "Приготування"
  override val ingredientsLabel = "Інгредієнти"
  override val saveNeedsTitle = "Впишіть назву страви"
  override val saveNeedsIngredient = "Додайте хоча б один інгредієнт"
  override fun saveNeedsQty(name: String) = "Вкажіть кількість: $name"
  override val saveRecipeBtn = "Зберегти рецепт"

  override val scanQuickReceiptBtn = "Чек"
  override val scanQuickBarcodeBtn = "Штрихкод"
  override val scanQuickPhotoBtn = "Овочі й фрукти"
  override val scannerTitle = "Сканер"
  override val cameraPermissionTitle = "Потрібен доступ до камери"
  override val cameraPermissionBody = "Дозвольте камеру для живого сканування або виберіть готове фото з галереї."
  override val grantCameraBtn = "Дозволити камеру"
  override val capturePhotoBtn = "Зробити знімок"
  override val pickFromGalleryBtn = "З галереї"
  override val scanningInProgress = "Розпізнаємо…"
  override fun scanningStep(step: Int, steps: Int) = "Розпізнаємо $step з $steps…"
  override val scanAgainBtn = "Сканувати ще"

  override val receiptReviewTitle = "З чека"
  override fun receiptReviewSubtitle(selected: Int, total: Int) = "Обрано $selected з $total. Торкніться рядка, щоб виправити."
  override val receiptSelectAllBtn = "Усі"
  override val receiptAddBarcodeBtn = "Додати код"
  override fun receiptTotal(amount: String) = "Разом $amount"
  override val receiptEmptyResult = "Не бачимо товарів на цьому чеку. Спробуйте чіткіше фото."
  override val receiptFromFileBtn = "Файл, PDF"
  override val receiptPartsHint = "Довгий чек можна зняти частинами або вибрати кілька фото."
  override fun receiptAddingHint(items: Int) = "У списку вже $items поз. Зніміть решту чека або інший чек."
  override val receiptAddPhotoBtn = "Ще фото"
  override val receiptNothingNew = "Нових товарів на цьому фото немає"
  override fun receiptNotOpened(count: Int) = if (count == 1) "Не вдалося відкрити файл" else "Не вдалося відкрити файли: $count"
  override fun receiptPartsUnread(count: Int) = if (count == 1) "Одну частину чека не прочитано: список неповний" else "Не прочитано частин чека: $count. Список неповний"
  override fun receiptFilesLeftOut(count: Int) = "Забагато файлів за раз, не прочитано: $count"
  override fun receiptPagesLeftOut(count: Int) = "Не прочитано сторінок документа: $count"
  override val receiptClosed = "Чек закрито"
  override val photoNotTaken = "Фото не вдалося. Спробуйте ще раз або виберіть із галереї"
  override val barcodeShopScaleHint = "Це код з ваг магазину. Впишіть назву і вагу з етикетки."
  override val receiptEditItemTitle = "Виправити товар"
  override val receiptLearnedHint = "Наступного разу розпізнаємо правильно."
  override fun receiptHiddenSummary(count: Int, kinds: String) = "Приховано $count поз.: $kinds"
  override val receiptHiddenReadyToEat = "готова їжа й снеки"
  override val receiptHiddenNonFood = "побут"
  override val receiptHiddenAlcohol = "алкоголь"
  override val receiptShowHiddenBtn = "Показати"
  override fun receiptAllHidden(count: Int) =
    "На чеку лише готова їжа, снеки чи побутові товари ($count поз.), тому в комору нічого не потрапить. Їх можна показати й додати вручну."
  override fun addRecognizedToPantryBtn(count: Int) = "У комору · $count"

  override val barcodeHintText = "Наведіть камеру на штрихкод"
  override val barcodeManualPlaceholder = "Або введіть код"
  override val barcodeLookupBtn = "Знайти"
  override val barcodeFoundLabel = "Знайдено"
  override val barcodeUnknownLabel = "Цього коду ще немає. Введіть назву — додаток її запам'ятає."
  override val shareBarcodeNameLabel = "Поділитися назвою з іншими"
  override val shareBarcodeNameHint = "Штрихкод, назва, кількість і текст етикетки підуть на сервер без вашого імені. Інші побачать їх після перевірки."
  override val labelHelpTitle = "Допоможіть наступним"
  override val labelHelpHint = "Сфотографуйте етикетку: текст розпізнається на телефоні, самі фото нікуди не надсилаються. Він з'явиться в усіх, коли кілька людей прочитають його однаково і його перевірить модератор."
  override val labelFrontBtn = "Лицьова сторона"
  override val labelIngredientsBtn = "Склад"
  override val labelNutritionBtn = "Харчова цінність"
  override val labelReading = "Розпізнаю текст…"
  override val labelNothingFound = "Не вдалося розпізнати. Спробуйте ще раз при кращому світлі."
  override val labelIngredientsHeader = "Склад"
  override val labelNutritionHeader = "Харчова цінність на 100 г / 100 мл"
  override fun nutrientName(key: String) = when (key) {
    "kcal" -> "Енергія, ккал"
    "fat" -> "Жири, г"
    "saturated" -> "з них насичені, г"
    "carbs" -> "Вуглеводи, г"
    "sugars" -> "з них цукри, г"
    "fiber" -> "Клітковина, г"
    "protein" -> "Білки, г"
    else -> "Сіль, г"
  }
  override val addToPantrySingleBtn = "Додати в комору"
  override val odblAttributionNote = "Дані EAN: Open Food Facts (pl.openfoodfacts.org) · ліцензія ODbL 1.0"
  override val openDataLicensesRow = "Джерела даних"
  override val openDataLicensesBody = "Дані про товари: © учасники Open Food Facts, ODbL 1.0.\nФото товарів: Open Food Facts, CC BY-SA 3.0.\nФото страв і більшості продуктів без штрихкоду згенеровані ШІ для цього застосунку, решта з Wikimedia Commons: автори вказані в розділі «Ліцензії та автори».\nБазу штрихкодів у застосунку зроблено з даних Open Food Facts, вона теж доступна за ODbL 1.0."
  override val licensesRow = "Ліцензії та автори"
  override val licensesPhotos = "Фото продуктів із Wikimedia Commons"
  override val licensesParts = "Бібліотеки, шрифти й модель"
  override val licensesTexts = "Тексти ліцензій"
  override fun appVersion(name: String) = "Версія $name"
  override val dietNote = "Ми судимо за назвами продуктів. Якщо у вас алергія чи непереносимість, перевіряйте склад на упаковці."
  override val barcodeMistyped = "Такого штрихкоду не буває. Перевірте цифри"
  override val produceNotRead = "Не вдалося розпізнати фото. Додайте продукт у коморі вручну"
  override val photoNotOpened = "Не вдалося відкрити фото. Виберіть інше"
  override val notifAskMutedNote =
    "Якщо iPhone у беззвучному режимі або ввімкнено «Фокусування», таймер може не задзвонити: на час готування ввімкніть звук."

  override val photoProduceHint = "Сфотографуйте фрукт або овоч без пакування"
  override val photoTop3Title = "Що це?"
  override val photoTapCorrectHint = "Торкніться правильного продукту."
  override val photoOtherProduct = "Інший продукт…"
  override val photoNotProduceTitle = "Тут ніби не фрукт і не овоч"
  override val photoNotProduceBody =
    "На фото не видно окремого фрукта чи овоча без пакування. Спробуйте зняти ближче до продукту або виберіть його вручну нижче."

  override fun toastAddedToShopping(count: Int) = "Додано у список: $count"
  override fun toastAddedToPantryCount(count: Int) = "Додано в комору: $count прод."
  override fun toastCooked(title: String, deducted: Int, toShop: Int) =
    "«$title» готово · списано $deducted прод." + if (toShop > 0) " · у список: $toShop" else ""
  override fun toastMovedToPantry(count: Int) = "Розкладено в комору: $count прод."
  override fun toastPromosUpdated(count: Int) = when {
    count % 10 == 1 && count % 100 != 11 -> "Оновлено $count акцію із газеток"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "Оновлено $count акції із газеток"
    else -> "Оновлено $count акцій із газеток"
  }
  override val toastSyncSuccess = "Сімейну комору синхронізовано"
  override val toastFamilyCreated = "Код сім'ї створено — поділіться ним з рідними"
  override val toastFamilyNotFound = "Такого коду сім'ї не існує"
  override val toastFamilyLeft = "Ви вийшли із сім'ї. Ваші списки лишилися"
  override val toastFamilyDeleted = "Сім'ю видалено. Ваші списки лишилися"
  override val toastFamilyGone = "Цю сім'ю видалили. Ваші списки лишилися на телефоні"
  override val toastNotSaved = "Не вдалося зберегти: на телефоні бракує місця"
  override val toastSyncFailed = "Немає зв'язку з сервером. Спробуйте пізніше"
  override val toastMappingLearned = "Виправлення збережено в локальному словнику"
  override val toastBarcodeNotFound = "Штрихкод EAN на фото не розпізнано"
  override fun barcodeManufacturerHint(brand: String) = "Виробник, імовірно: $brand. Допишіть назву — коли кілька людей назвуть товар так само, він з'явиться для всіх."
  override val suggestChangeCta = "Запропонувати зміну"
  override val suggestNewRecipeCta = "Запропонувати страву"
  override val suggestTitle = "Ваша пропозиція"
  override val suggestPlaceholder = "Що змінити або додати?"
  override val suggestKindPhoto = "Фото не відповідає"
  override val suggestKindFix = "Помилка в рецепті"
  override val suggestKindNew = "Нова страва"
  override val suggestKindOther = "Інше"
  override val suggestKindReport = "Неприйнятний вміст"
  override val suggestHint = "Без посилань і контактів. Модератор отримає цей текст і випадковий код застосунку."
  override val suggestSend = "Надіслати"
  override val suggestionTooShort = "Напишіть хоча б кілька слів"
  override val suggestionSent = "Дякуємо! Пропозицію надіслано модератору"
  override val suggestionRejected = "Текст не прийнято: приберіть посилання, контакти чи лайку"
  override val suggestionRateLimited = "Забагато пропозицій сьогодні — спробуйте завтра"
  override val suggestionFailed = "Не вдалося надіслати. Перевірте інтернет, ваш текст збережено"
  override val myRecipesRow = "Мої рецепти"
  override val editRecipeTitle = "Редагувати рецепт"
  override val editRecipeBtn = "Редагувати"
  override val recipeScopeLabel = "Хто бачить рецепт"
  override val scopeOnlyMe = "Тільки я"
  override val scopeFamily = "Моя сім'я"
  override val scopeFamilyHint = "Рецепт бачать і можуть змінювати всі телефони вашої сім'ї."
  override val scopeFamilyNoFamilyHint = "Рецепт з'явиться в сім'ї, щойно ви створите її або приєднаєтеся за кодом."
  override val scopeUnshareHint = "Рецепт зникне з телефонів інших членів сім'ї."
  override val badgeFamilyRecipe = "Сім'я"
  override val badgeMyRecipe = "Мій рецепт"
  override val ingredientNotInCatalogHint = "Виберіть продукт із підказок — тоді додаток перевірить, чи він є вдома."
  override val removeIngredientCd = "Прибрати інгредієнт"
  override val unitPickerCd = "Одиниця"
  override val recipePhotoLabel = "Фото страви"
  override val takePhotoBtn = "Камера"
  override val pickPhotoBtn = "Галерея"
  override val removePhotoBtn = "Прибрати"
  override val photoLocalHint = "Фото зберігається лише на цьому телефоні."
  override val photoGeneratedCredit = "Фото згенероване ШІ"
  override val cameraUnavailable = "Немає доступу до камери"
  override val deleteRecipeConfirmTitle = "Видалити рецепт?"
  override val deleteRecipeConfirmBody = "Рецепт буде видалено з цього телефону."
  override val deleteSharedRecipeConfirmBody = "Рецепт зникне на всіх телефонах вашої сім'ї."
  override val emptyMyRecipesHint = "Тут будуть ваші рецепти і рецепти вашої сім'ї."
  override val toastRecipeSaved = "Рецепт збережено"
  override val offerRecipeBtn = "Запропонувати для всіх"
  override val offerRecipeAgainBtn = "Запропонувати ще раз"
  override val offerRecipeTitle = "Рецепт для всіх"
  override val offerRecipeBody = "Назва, інгредієнти й кроки підуть на перевірку модератору. Якщо він схвалить, рецепт з'явиться в застосунку в усіх. Фото, ваше ім'я та сім'я не надсилаються."
  override val offerRecipeConsent = "Погоджуюсь, що рецепт можуть опублікувати для всіх, відредагувати (переклад, оформлення) або відхилити"
  override val offerRecipeFixTitle = "Що виправити перед відправкою"
  override val offerRecipeFixFirst = "Спершу виправте рецепт"
  override val offerRecipeSent = "Рецепт надіслано на перевірку"
  override val privacyLink = "Які дані ми зберігаємо"
  override val problemTitle = "Назва: від 2 до 120 символів"
  override val problemNoIngredients = "Додайте хоча б один інгредієнт"
  override val problemTooManyIngredients = "Не більше 40 інгредієнтів"
  override fun problemNotInCatalog(names: String) = "Виберіть із підказок каталогу: $names"
  override val problemAmount = "Вкажіть кількість кожного інгредієнта"
  override val problemNoSteps = "Додайте хоча б один крок приготування"
  override val problemSteps = "До 30 кроків, кожен від 2 до 600 символів"
  override val problemTime = "Час приготування: від 1 до 600 хвилин"
  override val problemServings = "Порцій: від 1 до 20"
  override val submissionPending = "На розгляді"
  override val submissionAccepted = "Прийнято, скоро буде в застосунку"
  override val submissionPublished = "Додано для всіх"
  override val submissionRejected = "Не прийнято"

  override val cookPrepTitle = "Підготуйте"
  override val cookPrepIngredientsHeader = "Інгредієнти"
  override val cookToolsHeader = "Посуд"
  override val cookPrepAheadHeader = "Заздалегідь"
  override fun cookOvenPreheat(celsius: Int, mode: String, minutes: Int) =
    if (minutes <= 0) "Розігрійте духовку до $celsius°C (${ovenModeName(mode)}) — вона знадобиться одразу"
    else "Розігрійте духовку до $celsius°C (${ovenModeName(mode)}) — знадобиться приблизно за $minutes хв"
  override fun ovenModeName(mode: String) = when (mode) {
    "fan" -> "конвекція"
    "grill" -> "гриль"
    "fan_grill" -> "конвекція з грилем"
    else -> "верх-низ"
  }
  override fun ovenBadge(celsius: Int, mode: String) = "$celsius°C · ${ovenModeName(mode)}"
  override val cookStatusHave = "Є вдома"
  override fun cookStatusPartly(have: String) = "Частково: є $have"
  override val cookStatusMissing = "Немає"
  override val cookStatusOtherUnits = "Є (в інших одиницях)"
  override val cookAddToList = "У список"
  override val cookInList = "У списку"
  override val cookStartStepsBtn = "Починаємо"
  override val cookPrevBtn = "Назад"
  override val cookNextBtn = "Далі"
  override val cookToSummaryBtn = "Завершити"
  override val cookStepsOverviewTitle = "Усі кроки"
  override fun heatName(heat: String) = when (heat) {
    "low" -> "малий вогонь"
    "medium" -> "середній вогонь"
    "high" -> "сильний вогонь"
    else -> ""
  }
  override fun timerStartBtn(spec: String) = "Старт $spec"
  override val timerPauseBtn = "Пауза"
  override val timerResumeBtn = "Продовжити"
  override val timerCancelBtn = "Скасувати таймер"
  override val timerPlusMinuteBtn = "+1 хв"
  override val timerDoneTitle = "Час вийшов!"
  override val timerReminderTitle = "Перевірте, чи готово"
  override val timerStopBtn = "Стоп"
  override val timerPausedLabel = "Пауза"
  override val timerOpenStepBtn = "Перейти до кроку"
  override fun timerMoreWaiting(count: Int) = "І ще таймерів: $count"
  override fun timerDefaultLabel(step: Int) = "Крок $step"
  override fun timerPillCd(label: String, time: String) = "Таймер $label: $time. Перейти до кроку"
  override fun parallelHint(step: Int) = "Поки це вариться, можна зробити крок $step"
  override val cookServingsTitle = "Порції"
  override val cookServingsWarning = "Частину продуктів уже додано: нові кількості стосуються наступних кроків."
  override val bakingTimeNote = "Час випікання може збільшитися — перевіряйте"
  override val eggsRoundedNote = "Яйця округлено до цілих"
  override val textStepHint = "Таймери й продукти знайдено в тексті рецепта"
  override val finishTitle = "Смачного!"
  override val finishSubtitle = "Це спишеться з комори. Торкніться, щоб змінити."
  override val deductNotUsedBtn = "Не використано"
  override val deductUsedAllBtn = "Використано все"
  override val deductOtherUnits = "Не списано — інші одиниці"
  override val deductMissing = "Немає в коморі"
  override fun deductLeft(qty: String) = "залишиться $qty"
  override fun deductInRecipe(qty: String) = "у рецепті $qty"
  override val markFavouriteRow = "Додати страву в улюблені"
  override val exitCookingTitle = "Вийти з готування?"
  override val exitCookingBody = "Таймери працюватимуть далі, а повернутися можна з екрана рецептів."
  override val exitCookingKeepBtn = "Вийти"
  override val exitCookingEndBtn = "Завершити й вимкнути таймери"
  override val exitCookingStayBtn = "Залишитися"
  override fun resumeCookingBanner(title: String, step: Int) =
    if (step <= 0) "Продовжити: $title" else "Продовжити: $title, крок $step"
  override fun resumeCookingTimers(count: Int) = "Активних таймерів: $count"
  override val keepScreenOnCookingRow = "Не гасити екран під час готування"
  override val keepScreenOnCookingHint = "Поки відкритий режим готування"
  override val cookServingsCd = "Змінити кількість порцій"
  override val cookExitCd = "Вийти з готування"
  override val cookProgressCd = "Показати всі кроки"
  override fun ingredientChipCd(name: String, amount: String) = if (amount.isBlank()) name else "$name, $amount"
  override fun toolName(id: String) = when (id) {
    "pan" -> "сковорідка"
    "pot" -> "каструля"
    "saucepan" -> "мала каструля"
    "wok" -> "вок"
    "grill_pan" -> "сковорідка-гриль"
    "oven" -> "духовка"
    "baking_tray" -> "деко"
    "baking_dish" -> "форма для запікання"
    "cake_tin" -> "форма для випічки"
    "bowl" -> "миска"
    "cutting_board" -> "дошка"
    "grater" -> "тертка"
    "sieve" -> "сито"
    "whisk" -> "вінчик"
    "blender" -> "блендер"
    "mixer" -> "міксер"
    "toaster" -> "тостер"
    "microwave" -> "мікрохвильовка"
    "multicooker" -> "мультиварка"
    "air_fryer" -> "аерогриль"
    else -> id
  }
  override fun actionName(id: String) = when (id) {
    "prep" -> "Підготовка"
    "wash" -> "Помийте"
    "peel" -> "Почистьте"
    "chop" -> "Наріжте"
    "slice" -> "Наріжте скибками"
    "dice" -> "Наріжте кубиками"
    "grate" -> "Натріть"
    "mix" -> "Перемішайте"
    "whisk" -> "Збийте"
    "knead" -> "Замісіть"
    "roll" -> "Розкачайте"
    "shape" -> "Сформуйте"
    "coat" -> "Обваляйте"
    "marinate" -> "Замаринуйте"
    "soak" -> "Замочіть"
    "season" -> "Приправте"
    "spread" -> "Змастіть"
    "assemble" -> "Зберіть"
    "pour" -> "Влийте"
    "fry" -> "Смажте"
    "saute" -> "Підсмажте"
    "stew" -> "Тушкуйте"
    "boil" -> "Доведіть до кипіння"
    "simmer" -> "Варіть"
    "blanch" -> "Бланшуйте"
    "steam" -> "Готуйте на пару"
    "bake" -> "Запікайте"
    "roast" -> "Запікайте"
    "grill" -> "Готуйте на грилі"
    "toast" -> "Підсушіть"
    "blend" -> "Збийте блендером"
    "mash" -> "Розімніть"
    "drain" -> "Відцідіть"
    "cool" -> "Охолодіть"
    "rest" -> "Дайте постояти"
    "serve" -> "Подавайте"
    else -> ""
  }

  override fun durationShort(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
      h == 0 -> "$m хв"
      m == 0 -> "$h год"
      else -> "$h год $m хв"
    }
  }
  override val notifChannelCooking = "Готування"
  override val notifChannelTimer = "Таймер"
  override val timerNotifDoneText = "Час вийшов"
  override val timerNotifRunningText = "Таймер працює"
  override fun prepReadyNotifTitle(dish: String) = "Можна готувати: $dish"
  override val prepReadyNotifText = "Торкніться, щоб відкрити рецепт"
  override val notifAskTitle = "Дозволити сповіщення?"
  override val notifAskBody =
    "Щоб таймер задзвонив, навіть коли телефон заблоковано або застосунок згорнуто, дозвольте сповіщення. Без них таймер дзвонить лише у відкритому застосунку."
  override val notifAskAllowBtn = "Дозволити"
  override val notifAskLaterBtn = "Не зараз"
  override val notifOffLine = "Сповіщення вимкнено: таймер задзвонить лише у відкритому застосунку"
  override val notifOffBtn = "Увімкнути"
  override val backgroundRestrictedLine = "Телефон обмежує роботу застосунку у фоні: таймер може запізнитися"
  override val exactAlarmHint =
    "Щоб таймер дзвонив точно вчасно, навіть коли телефон спить, дозвольте застосунку «Будильники й нагадування»."
  override val exactAlarmBtn = "Відкрити налаштування"
  override fun ovenTurnOnBanner(celsius: Int, mode: String) = "Увімкніть духовку: $celsius°C, ${ovenModeName(mode)}"
  override fun ovenTurnOnLaterBanner(celsius: Int, mode: String, minutes: Int) =
    "Увімкніть духовку приблизно через ${durationShort(minutes)}: $celsius°C, ${ovenModeName(mode)}"
  override val prepAheadBlockTitle = "Підготуйте заздалегідь"
  override fun prepAheadLead(minutes: Int) = "за ${durationShort(minutes)}"
  override val prepAheadAskTitle = "Чи зроблено?"
  override val prepAheadAskBody = "Для цієї страви дещо треба підготувати заздалегідь:"
  override val prepAheadYesBtn = "Так, починаємо"
  override fun prepAheadRemindBtn(minutes: Int) = "Нагадати через ${durationShort(minutes)}"
  override fun reminderMoment(clock: String, inDays: Int) = when (inDays) {
    0 -> "о $clock"
    1 -> "завтра о $clock"
    2 -> "післязавтра о $clock"
    else -> "через $inDays дн. о $clock"
  }
  override fun prepReminderSetToast(moment: String) = "Нагадаю $moment"
  override fun prepReminderWaiting(moment: String) = "Нагадування: $moment"
  override val prepReminderCancelBtn = "Скасувати нагадування"
  override val notifChannelPrep = "Підготовка заздалегідь"
  override fun timerMissedText(ago: String) = "Час вийшов $ago тому"
  override val finishTimersTitle = "Таймер ще працює"
  override fun finishTimersBody(timers: String) = "Якщо завершити зараз, він вимкнеться: $timers"
  override fun otherDishTitle(dish: String) = "Ще готується: $dish"
  override val otherDishBody = "Готувати можна одну страву за раз. Якщо почати нову, кроки й таймери цієї зникнуть."
  override val otherDishReturnBtn = "Повернутися до неї"
  override val otherDishStartBtn = "Почати нову страву"
  override val discardRecipeTitle = "Закрити без збереження?"
  override val discardRecipeBody = "Усе, що ви вписали, зникне."
  override val discardBtn = "Не зберігати"
  override val keepWritingBtn = "Писати далі"
  override val prepReminderNoNotifToast = "Сповіщення вимкнено: нагадування не з'явиться"
}

object PlStrings : AppStrings {
  override val appName = "Spiżarnia"
  override val tabCook = "Gotuj"
  override val tabPantry = "Spiżarnia"
  override val tabShopping = "Lista"
  override val tabPromos = "Promocje"

  override val onboardingTitle = "Spiżarnia"
  override val onboardingSubtitle = "Zapisz produkty w domu — podpowiemy dania i ułożymy listę z promocjami."
  override val onboardingLangLabel = "Język"
  override val onboardingStoreLabel = "Mój główny sklep"
  override val onboardingStartBtn = "Zaczynamy"

  override val cookTitle = "Co dziś gotujemy?"
  override fun cookSubtitle(pantryCount: Int, readyCount: Int) = "W domu ${productsPl(pantryCount)}"
  override val searchDishOrProductHint = "Danie lub produkt"
  override fun segReadyNow(count: Int) = "Teraz · $count"
  override fun segAlmost(count: Int) = "Prawie · $count"
  override fun segAll(count: Int) = "Wszystkie · $count"
  override val badgeAllAtHome = "Wszystko w domu"
  override fun badgeMissingCount(count: Int) = "Brakuje $count"
  override val alsoReadySection = "Też gotowe teraz"
  override val almostReadySection = "Brakuje 1–2 składników"
  override val allDishesSection = "Wszystkie przepisy"
  override fun minutesShort(min: Int) = if (min < 120) "$min min" else durationShort(roundLongMinutes(min))
  override fun servingsShort(count: Int) = when {
    count == 1 -> "1 porcja"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "$count porcje"
    else -> "$count porcji"
  }
  override val emptyPantryTitle = "Spiżarnia jest pusta"
  override val emptyPantryBody = "Zeskanuj paragon albo kody kreskowe — produkty trafią do spiżarni, a od razu zobaczysz dania na dziś."
  override val scanReceiptCta = "Zeskanuj paragon"
  override val goToPantryCta = "Otwórz spiżarnię"
  override val noRecipesFound = "Nie ma takich dań"
  override val noRecipesFoundHint = "Zmień słowo w wyszukiwaniu albo wyłącz filtry."
  override val showAllRecipesBtn = "Pokaż wszystkie przepisy"
  override val filtersBtn = "Filtry"
  override fun filtersActiveBtn(count: Int) = "Filtry · $count"
  override val filterSheetTitle = "Filtry i sortowanie"
  override val sortSectionLabel = "Sortowanie"
  override val timeSectionLabel = "Czas przygotowania"
  override val cuisineSectionLabel = "Kuchnia świata"
  override val mealTypeSectionLabel = "Rodzaj dania"
  override val mealTimeSectionLabel = "Pora posiłku"
  override val dietSectionLabel = "Dieta"
  override val quickEasySectionLabel = "Szybko i prosto"
  override val forWhomSectionLabel = "Dla kogo i na jaką okazję"
  override val equipmentSectionLabel = "Sprzęt"
  override val holidaysSectionLabel = "Święta"
  override val resetFiltersBtn = "Wyczyść"
  override fun showFilteredDishesBtn(count: Int) = "Pokaż dania · $count"

  override val servingsLabel = "Porcje"
  override val recipeVariantsLabel = "Wariant dania"
  override fun ingredientsCountHeader(have: Int, total: Int) = "Składniki · $have z $total"
  override val startCookingBtn = "Zacznij gotować"
  override val deductsAfterCookingHint = "Po ugotowaniu składniki zostaną odjęte ze spiżarni"
  override fun addMissingToListBtn(count: Int) = "Brakujące na listę · $count"
  override fun allMissingInListBtn(count: Int) = "Na liście zakupów · $count"
  override val inShoppingBadge = "Na liście"
  override val optionalIngredient = "Opcjonalnie"
  override fun addIngredientToListContentDesc(name: String) = "Dodaj na listę: $name"
  override fun removeIngredientFromListContentDesc(name: String) = "Usuń z listy: $name"
  override val cookingNowTitle = "Gotuję teraz"
  override fun stepProgress(current: Int, total: Int) = "Krok $current z $total"
  override val nextStepBtn = "Następny krok"
  override val finishAndDeductBtn = "Gotowe"
  override val optAddDepletedLabel = "Dodaj na listę produkty, które się skończą"
  override val optAddMissingLabel = "Dodaj brakujące składniki na listę"
  override val deleteCustomRecipeBtn = "Usuń"

  override val pantryTitle = "Spiżarnia"
  override fun pantryCountSubtitle(count: Int) = "${productsPl(count)} w domu"
  override fun foundCount(count: Int) = "Znaleziono: $count"
  override val pantryInputHint = "Dodaj lub znajdź produkt"
  override val runningLowSection = "Kończy się"
  override fun remainingQty(qty: String) = "zostało $qty"
  override val toListBtn = "Na listę"
  override val removeFromListBtn = "Usuń z listy"
  override val productNameLabel = "Nazwa produktu"
  override val qtyLabel = "Ilość"
  override val unitLabel = "Jednostka"
  override val saveBtn = "Zapisz"
  override val deleteBtn = "Usuń"
  override val cancelBtn = "Anuluj"
  override val emptyPantryHint = "Dodaj produkty powyżej albo zeskanuj paragon lub kod kreskowy."
  override fun incrementQtyContentDesc(name: String) = "Zwiększ ilość: $name"
  override fun toastPantryDeleted(name: String) = "Usunięto: $name"
  override fun toastCheckupFinished(name: String) = "Skończyło się: $name. Usunięto ze spiżarni"
  override fun toastCheckupWasted(name: String) = "Wyrzucono: $name. Usunięto ze spiżarni"

  override val checkupBannerTitle = "Sprawdź spiżarnię"
  override fun checkupBannerSubtitle(names: List<String>, extra: Int) =
    "Być może się skończyło: " + names.joinToString(", ") + if (extra > 0) " i jeszcze $extra" else ""
  override fun checkupProgress(number: Int, total: Int) = "Pytanie $number z $total"
  override val checkupQuestionFinished = "Czy się skończyło?"
  override val checkupQuestionFresh = "Jeszcze świeże?"
  override fun checkupLyingLong(days: Int) = when {
    days <= 0 -> "Dodano dzisiaj"
    days == 1 -> "Leży 1 dzień"
    else -> "Leży $days dni"
  }
  override fun checkupLyingShort(days: Int) = if (days == 1) "leży 1 dzień" else "leży $days dni"
  override val checkupYesFinished = "Tak, skończyło się"
  override val checkupStillHave = "Jeszcze jest"
  override val checkupLittleLeft = "Zostało trochę"
  override val checkupWasted = "Wyrzucone"
  override val checkupAddToShopping = "Dodaj do zakupów"
  override val checkupStillFresh = "Jeszcze świeże"
  override val checkupAlreadyEaten = "Już zjedzone"
  override val checkupLater = "Później"
  override val checkupAllDoneToast = "Spiżarnia sprawdzona"
  override val remindersRow = "Przypominaj o produktach"
  override val remindersHint = "Zapytamy, czy produkt, który długo leży, się skończył"
  override val householdRow = "Osób w domu"
  override val householdHint = "Aby dokładniej liczyć, na jak długo starcza produktów"
  override val resetLearningRow = "Zresetuj naukę"
  override val resetLearningAsk = "Zresetować naukę?"
  override val resetLearningAskBody = "Aplikacja zapomni, na ile dni starczają wam produkty. Jeśli jesteś w rodzinie, to dla wszystkich."
  override val familyCodeMistyped = "Sprawdź kod: 12 znaków, litery bez polskich znaków i cyfry. W kodzie nie ma 0, 1, I, L ani O."
  override val clearFieldBtn = "Wyczyść"
  override val addFavoriteBtn = "Dodaj do ulubionych"
  override val removeFavoriteBtn = "Usuń z ulubionych"
  override val pushChannelName = "Przypomnienia o spiżarni"
  override val pushTitle = "Sprawdź spiżarnię"
  override val pushRow = "Powiadomienia"
  override val pushHint = "Raz dziennie, tylko gdy jest co sprawdzić"
  override val pushHourRow = "Godzina powiadomienia"
  override val toastPushDenied = "Powiadomienia są wyłączone w ustawieniach telefonu"
  override val promoAlertsChannelName = "Promocje w sklepach"
  override val promoAlertsRow = "Powiadomienia o promocjach"
  override val promoAlertsHint = "Najwyżej raz dziennie — nowe zniżki na Twoje produkty"
  override val promoAlertsHourRow = "O której sprawdzać"
  override val promoAlertsStoresLabel = "Które sklepy śledzić"
  override val promoAlertShoppingTitle = "Promocja na produkt z listy"
  override fun promoAlertShoppingBody(name: String, price: String, store: String, until: String, extra: Int): String {
    val tail = if (until.isNotBlank()) ", $until" else ""
    val more = if (extra > 0) " (i jeszcze $extra)" else ""
    return "$name: $price w $store$tail$more"
  }
  override val promoAlertLowPantryTitle = "Kończy się? Jest promocja"
  override fun promoAlertLowPantryBody(name: String, price: String, store: String, until: String, extra: Int): String {
    val tail = if (until.isNotBlank()) ", $until" else ""
    val more = if (extra > 0) " (i jeszcze $extra)" else ""
    return "$name: $price w $store$tail$more"
  }
  override val promoAlertNewOffersTitle = "Nowe promocje w sklepach"
  override fun promoAlertNewOffersBody(stores: String, count: Int) =
    "$stores: $count nowych promocji. Sprawdź, co warto kupić."
  override val toastLearningReset = "Nauka zresetowana"
  override val undoBtn = "Cofnij"
  override val closeBtn = "Zamknij"
  override val backBtn = "Wróć"
  override fun decrementQtyContentDesc(name: String) = "Zmniejsz ilość: $name"
  override val pantryNothingFound = "Tego jeszcze nie ma w spiżarni."
  override fun pantryAddFromCatalogBtn(query: String) = "Dodaj „$query” z katalogu"

  override val shoppingTitle = "Lista"
  override val estimatedTotalLabel = "Szacunkowo"
  override fun savingsLabel(amount: String) = "oszczędność $amount"
  override val addShoppingInputHint = "Dodaj produkt"
  override fun inCartHeader(count: Int) = "W koszyku · $count"
  override val iAmInStoreBtn = "Jestem w sklepie"
  override val exitStoreModeBtn = "Zamknij tryb sklepowy"
  override fun inStoreProgress(done: Int, total: Int) = "W koszyku $done z $total"
  override fun moveBoughtToPantryBtn(count: Int) = "Rozpakuj do spiżarni · $count"
  override val emptyShoppingTitle = "Lista zakupów jest pusta"
  override val emptyShoppingBody = "Dodaj produkty ręcznie, z przepisu lub z zakładki promocji."
  override val clearListBtn = "Wyczyść listę"
  override val shareListBtn = "Udostępnij listę"
  override fun packsNote(packs: Int, promoLabel: String) =
    if (packs > 1) "$packs op. · $promoLabel" else promoLabel
  override fun toastShoppingDeleted(name: String) = "Usunięto z listy: $name"
  override val swipeToPantry = "Do spiżarni"
  override fun toastItemToPantry(name: String) = "W spiżarni: $name"
  override val backToListBtn = "Przywróć na listę"
  override val toastListCleared = "Lista wyczyszczona"
  override val addFromCatalogCta = "Dodaj produkty"
  override val pinToStoreLabel = "Sklep"
  override fun neededQtyNote(qty: String) = "Potrzebujesz $qty, kupujesz całe opakowanie"
  override val autoStoreOption = "Auto"
  override val singleStoreModeTab = "W 1 sklepie"
  override val splitStoreModeTab = "Podziel wg promocji"
  override val splitTotalLabel = "Razem w sklepach"
  override val splitPickStoresTitle = "Do których sklepów wejdziesz"
  override fun splitStoresPill(count: Int) = if (count == 1) "1 sklep" else if (count in 2..4) "$count sklepy" else "$count sklepów"
  override fun splitExtraSavings(amount: String) = "o $amount taniej niż w 1 sklepie"
  override fun allStoresTab(count: Int) = "Wszystkie · $count"
  override fun multiBuyNudgeChip(label: String, extraPacks: Int) = "$label · +$extraPacks"

  override val catalogAddToListTitle = "Dodaj na listę"
  override val catalogAddToPantryTitle = "Dodaj do spiżarni"
  override val catalogSearchHint = "Czego szukasz?"
  override val catalogPromosFilter = "Promocje"
  override val catalogFrequentSection = "Często dodajesz"
  override val catalogCategoriesSection = "Kategorie"
  override val catalogTopDealsSection = "Promocje tygodnia"
  override val catalogNoResults = "Nic nie znaleziono"
  override val catalogTryOtherWord = "Spróbuj innego słowa albo wyłącz filtry."
  override fun catalogNoResultsIn(aisle: String) = "Szukano tylko tutaj: $aisle"
  override val catalogSearchEverywhereBtn = "Szukaj wszędzie"
  override val catalogDoneBtn = "Gotowe"
  override val ownEntrySubtitle = "Własny wpis"
  override val anyBrandLabel = "Dowolna marka"
  override fun catalogMinBuyNudge(packs: Int) = "Weź $packs — działa promocja"
  override fun catalogShoppingFooter(count: Int, total: String) = "Na liście ${productsPl(count)} · ~$total"
  override fun catalogPantryFooter(count: Int) = "W spiżarni ${productsPl(count)}"
  override val pantrySearchHint = "Szukaj w spiżarni…"

  override val promosTitle = "Promocje"
  override val promoDishesTitle = "Dania z tym produktem"
  override val promosSubtitle = "Najpierw składniki z Twoich przepisów"
  override val refreshLivePromosBtn = "Odśwież gazetki"
  override val chainsSourceLabel = "Ceny z oficjalnych stron sieci"
  override fun offersReadOn(day: String) = "odczytane $day"
  override val shopPriceDecides = "O cenie decyduje sklep"
  override fun lowestPrice30Line(price: String) = "Najniższa cena z 30 dni: $price"
  override fun storeHasNoLeaflet(store: String) = "$store nie ma teraz gazetki z żywnością"
  override fun storeOffersUnavailable(store: String) = "Nie możemy automatycznie pobrać ofert sieci $store"
  override val openStorePageBtn = "Otwórz stronę sieci"
  override val noCurrentPromos = "Brak aktualnych promocji. Sprawdź internet i odśwież."
  override val pickAnotherStore = "Wybierz sklep powyżej"
  override val toastPromosNotLoaded = "Nie udało się pobrać promocji. Sprawdź internet"
  override val promoSearchHint = "Szukaj produktu w promocjach"
  override val clearSearchBtn = "Wyczyść wyszukiwanie"
  override val priceInLeaflet = "Cena w gazetce"
  override fun perPackWhenBuying(packs: Int) = "za szt. przy zakupie $packs"
  override fun singlePackCosts(price: String) = "1 szt. – $price"
  override val singlePackFullPrice = "1 szt. – bez rabatu"
  override fun takeAndPay(take: Int, pay: Int) = "Bierzesz $take, płacisz za $pay"
  override fun secondPackCheaper(percent: Int) = if (percent >= 100) "Druga szt. gratis" else "Druga szt. $percent% taniej"
  override fun offUsualPrice(percent: Int) = "$percent% taniej od zwykłej ceny"
  override val conditionInLeaflet = "Jest warunek, sprawdź w gazetce"
  override val noPriceInLeaflet = "Gazetka nie podaje ceny"
  override fun onlyWithCard(card: String) = "Z kartą $card"
  override fun offerDay(label: String) = label
  override fun priceFor(weight: String) = "za $weight"
  override fun packsLimit(packs: Int) = "Limit: $packs szt."
  override fun showInLeafletBtn(page: Int) = if (page > 0) "Pokaż w gazetce, str. $page" else "Pokaż w gazetce"
  override fun dealFromPacks(packs: Int) = "promocja od $packs szt."
  override val storeCardsRow = "Karty sklepów"
  override val storeCardsHint = "Ceny „z kartą” liczymy tylko tam, gdzie ją masz"
  override val noPromosFound = "Brak takiej promocji w tym sklepie"
  override fun productsInPromo(count: Int): String {
    val word = when {
      count == 1 -> "produkt"
      count % 10 in 2..4 && count % 100 !in 12..14 -> "produkty"
      else -> "produktów"
    }
    return "$count $word w promocji"
  }
  override fun promoContentsTitle(count: Int) = "Co obejmuje promocja · $count"
  override fun priceFrom(price: String) = "od $price"
  override val dishesWithThesePromosTitle = "Dania z tymi produktami"
  override val compareStoresTitle = "Porównanie sklepów"
  override val compareStoresHint =
    "Suma orientacyjna: ceny promocji pochodzą z gazetek. Gdzie promocji nie ma, liczymy zwykłą cenę, taką samą dla każdego sklepu."
  override fun cheapestStoreLine(store: String, price: String) = "Najtaniej: $store, ~$price"
  override val cheapestTag = "Najtaniej"
  override val aboutTheSameTag = "prawie tyle samo"
  override fun dealsOfTotal(deals: Int, total: Int) = "W promocji: $deals z $total"
  override val usualPriceLabel = "zwykła cena"
  override fun itemsWithoutPrice(count: Int) = "Bez ceny, nie wliczono: $count"
  override val showStorePrices = "Pokaż ceny produktów"

  override val profileTitle = "Profil"
  override val sharedPantryTitle = "Wspólna spiżarnia"
  override val sharedPantrySubtitle = "Lista i zapasy na wszystkich telefonach rodziny"
  override val yourFamilyCodeLabel = "Kod Twojej rodziny"
  override val shareCodeBtn = "Udostępnij"
  override fun familyShareMessage(code: String) = "Dołącz do naszej wspólnej spiżarni w aplikacji Spiżarnia! Kod rodziny: $code"
  override val createFamilyBtn = "Utwórz kod"
  override val haveCodeJoinBtn = "Mam kod — dołącz"
  override val enterFamilyCodeTitle = "Wpisz kod rodziny"
  override val joinFamilyExplain = "Twoja spiżarnia, lista zakupów i przepisy „Moja rodzina” zostaną dodane do rodzinnych i zobaczą je wszyscy w rodzinie. Nic nie zniknie, a te same produkty się nie podwoją."
  override val leaveFamilyBtn = "Opuść rodzinę"
  override val leaveFamilyTitle = "Opuścić rodzinę?"
  override val leaveFamilyText = "Spiżarnia, lista i przepisy zostaną na tym telefonie, ale nie będą się już aktualizować razem z innymi."
  override val deleteFamilyToggle = "Usuń rodzinę dla wszystkich: kod przestanie działać, każdy zachowa swoją kopię. Potem można utworzyć nowy kod"
  override val familyOutOfSync = "Ostatnie zmiany nie dotarły jeszcze do rodziny. Sprawdź internet; jeśli działa, usuń coś ze spiżarni lub listy."
  override val joinBtn = "Dołącz"
  override val myStoreRow = "Mój sklep"
  override val languageRow = "Język"
  override val keepScreenOnRow = "Nie wygaszaj ekranu w sklepie"
  override val keepScreenOnHint = "Włącza się przyciskiem „Jestem w sklepie”"
  override val favoriteDishesRow = "Ulubione dania"
  override val cookHistoryRow = "Historia gotowania"
  override val addOwnRecipeRow = "Dodaj własny przepis"
  override val emptyFavoritesHint = "Kliknij serduszko w przepisie, aby zapisać danie."
  override val emptyHistoryHint = "Historia pojawi się po ugotowaniu pierwszego dania."

  override val newRecipeTitle = "Nowy przepis"
  override val recipeNameLabel = "Nazwa dania"
  override val dishTypeLabel = "Rodzaj dania"
  override val timeMinLabel = "Czas (min)"
  override val addIngredientRowBtn = "Dodaj składnik"
  override val stepsInputHint = "Każdy krok w nowej linii"
  override val stepsLabel = "Przygotowanie"
  override val ingredientsLabel = "Składniki"
  override val saveNeedsTitle = "Wpisz nazwę dania"
  override val saveNeedsIngredient = "Dodaj przynajmniej jeden składnik"
  override fun saveNeedsQty(name: String) = "Podaj ilość: $name"
  override val saveRecipeBtn = "Zapisz przepis"

  override val scanQuickReceiptBtn = "Paragon"
  override val scanQuickBarcodeBtn = "Kod kreskowy"
  override val scanQuickPhotoBtn = "Owoce i warzywa"
  override val scannerTitle = "Skaner"
  override val cameraPermissionTitle = "Wymagany dostęp do aparatu"
  override val cameraPermissionBody = "Zezwól na użycie aparatu do skanowania na żywo lub wybierz zdjęcie z galerii."
  override val grantCameraBtn = "Zezwól na aparat"
  override val capturePhotoBtn = "Zrób zdjęcie"
  override val pickFromGalleryBtn = "Z galerii"
  override val scanningInProgress = "Rozpoznawanie…"
  override fun scanningStep(step: Int, steps: Int) = "Rozpoznawanie $step z $steps…"
  override val scanAgainBtn = "Skanuj ponownie"

  override val receiptReviewTitle = "Z paragonu"
  override fun receiptReviewSubtitle(selected: Int, total: Int) = "Zaznaczono $selected z $total. Dotknij wiersza, aby poprawić."
  override val receiptSelectAllBtn = "Wszystkie"
  override val receiptAddBarcodeBtn = "Dodaj kod"
  override fun receiptTotal(amount: String) = "Razem $amount"
  override val receiptEmptyResult = "Nie widać produktów na tym paragonie. Spróbuj wyraźniejszego zdjęcia."
  override val receiptFromFileBtn = "Plik, PDF"
  override val receiptPartsHint = "Długi paragon możesz sfotografować w częściach albo wybrać kilka zdjęć."
  override fun receiptAddingHint(items: Int) = "Na liście jest już $items poz. Zrób zdjęcie reszty paragonu albo innego paragonu."
  override val receiptAddPhotoBtn = "Dodaj zdjęcie"
  override val receiptNothingNew = "Na tym zdjęciu nie ma nowych produktów"
  override fun receiptNotOpened(count: Int) = if (count == 1) "Nie udało się otworzyć pliku" else "Nie udało się otworzyć plików: $count"
  override fun receiptPartsUnread(count: Int) = if (count == 1) "Nie odczytano jednej części paragonu: lista jest niepełna" else "Nieodczytane części paragonu: $count. Lista jest niepełna"
  override fun receiptFilesLeftOut(count: Int) = "Za dużo plików naraz, nieodczytane: $count"
  override fun receiptPagesLeftOut(count: Int) = "Nieodczytane strony dokumentu: $count"
  override val receiptClosed = "Paragon zamknięty"
  override val photoNotTaken = "Zdjęcie się nie udało. Spróbuj ponownie albo wybierz z galerii"
  override val barcodeShopScaleHint = "To kod z wagi w sklepie. Wpisz nazwę i wagę z etykiety."
  override val receiptEditItemTitle = "Popraw produkt"
  override val receiptLearnedHint = "Następnym razem rozpoznamy go poprawnie."
  override fun receiptHiddenSummary(count: Int, kinds: String) = "Ukryto $count poz.: $kinds"
  override val receiptHiddenReadyToEat = "gotowe jedzenie i przekąski"
  override val receiptHiddenNonFood = "chemia i dom"
  override val receiptHiddenAlcohol = "alkohol"
  override val receiptShowHiddenBtn = "Pokaż"
  override fun receiptAllHidden(count: Int) =
    "Na paragonie jest tylko gotowe jedzenie, przekąski lub artykuły niespożywcze ($count poz.), więc nic nie trafi do spiżarni. Możesz je pokazać i dodać ręcznie."
  override fun addRecognizedToPantryBtn(count: Int) = "Do spiżarni · $count"

  override val barcodeHintText = "Skieruj aparat na kod kreskowy"
  override val barcodeManualPlaceholder = "Lub wpisz kod"
  override val barcodeLookupBtn = "Szukaj"
  override val barcodeFoundLabel = "Znaleziono"
  override val barcodeUnknownLabel = "Tego kodu jeszcze nie ma. Wpisz nazwę, a aplikacja ją zapamięta."
  override val shareBarcodeNameLabel = "Udostępnij nazwę innym"
  override val shareBarcodeNameHint = "Kod, nazwa, ilość i tekst z etykiety trafią na serwer bez Twojego imienia. Inni zobaczą je po sprawdzeniu."
  override val labelHelpTitle = "Pomóż kolejnym osobom"
  override val labelHelpHint = "Zrób zdjęcie etykiety: tekst jest rozpoznawany na telefonie, same zdjęcia nigdzie nie są wysyłane. Pojawi się u wszystkich, gdy kilka osób odczyta go tak samo i sprawdzi go moderator."
  override val labelFrontBtn = "Przód opakowania"
  override val labelIngredientsBtn = "Skład"
  override val labelNutritionBtn = "Wartość odżywcza"
  override val labelReading = "Rozpoznaję tekst…"
  override val labelNothingFound = "Nie udało się odczytać. Spróbuj ponownie przy lepszym świetle."
  override val labelIngredientsHeader = "Skład"
  override val labelNutritionHeader = "Wartość odżywcza w 100 g / 100 ml"
  override fun nutrientName(key: String) = when (key) {
    "kcal" -> "Energia, kcal"
    "fat" -> "Tłuszcz, g"
    "saturated" -> "w tym nasycone, g"
    "carbs" -> "Węglowodany, g"
    "sugars" -> "w tym cukry, g"
    "fiber" -> "Błonnik, g"
    "protein" -> "Białko, g"
    else -> "Sól, g"
  }
  override val addToPantrySingleBtn = "Dodaj do spiżarni"
  override val odblAttributionNote = "Dane EAN: Open Food Facts (pl.openfoodfacts.org) · licencja ODbL 1.0"
  override val openDataLicensesRow = "Źródła danych"
  override val openDataLicensesBody = "Dane o produktach: © współtwórcy Open Food Facts, ODbL 1.0.\nZdjęcia produktów: Open Food Facts, CC BY-SA 3.0.\nZdjęcia dań i większości produktów bez kodu kreskowego wygenerowała AI na potrzeby tej aplikacji, pozostałe są z Wikimedia Commons: autorzy są w części „Licencje i autorzy”.\nBazę kodów kreskowych w aplikacji utworzono z danych Open Food Facts i też jest dostępna na licencji ODbL 1.0."
  override val licensesRow = "Licencje i autorzy"
  override val licensesPhotos = "Zdjęcia produktów z Wikimedia Commons"
  override val licensesParts = "Biblioteki, czcionki i model"
  override val licensesTexts = "Teksty licencji"
  override fun appVersion(name: String) = "Wersja $name"
  override val dietNote = "Oceniamy po nazwach produktów. Przy alergii lub nietolerancji sprawdź skład na opakowaniu."
  override val barcodeMistyped = "Nie ma takiego kodu kreskowego. Sprawdź cyfry"
  override val produceNotRead = "Nie udało się rozpoznać zdjęcia. Dodaj produkt ręcznie w spiżarni"
  override val photoNotOpened = "Nie udało się otworzyć zdjęcia. Wybierz inne"
  override val notifAskMutedNote =
    "Gdy iPhone jest wyciszony lub włączone jest Skupienie, minutnik może nie zadzwonić: na czas gotowania włącz dźwięk."

  override val photoProduceHint = "Zrób zdjęcie owocu lub warzywa bez opakowania"
  override val photoTop3Title = "Co to jest?"
  override val photoTapCorrectHint = "Dotknij właściwego produktu."
  override val photoOtherProduct = "Inny produkt…"
  override val photoNotProduceTitle = "Nie rozpoznano owocu ani warzywa"
  override val photoNotProduceBody =
    "Na zdjęciu nie widać wyraźnie owocu ani warzywa luzem. Zrób zdjęcie bliżej produktu albo wybierz go ręcznie poniżej."

  override fun toastAddedToShopping(count: Int) = "Dodano na listę: $count"
  override fun toastAddedToPantryCount(count: Int) = "Dodano do spiżarni: $count prod."
  override fun toastCooked(title: String, deducted: Int, toShop: Int) =
    "Ugotowano „$title” · odjęto $deducted prod." + if (toShop > 0) " · na listę: $toShop" else ""
  override fun toastMovedToPantry(count: Int) = "Przeniesiono do spiżarni: $count prod."
  override fun toastPromosUpdated(count: Int) = when {
    count == 1 -> "Pobrano 1 aktualną promocję"
    count % 10 in 2..4 && count % 100 !in 12..14 -> "Pobrano $count aktualne promocje"
    else -> "Pobrano $count aktualnych promocji"
  }
  override val toastSyncSuccess = "Wspólna spiżarnia zsynchronizowana"
  override val toastFamilyCreated = "Kod rodziny utworzony — udostępnij go bliskim"
  override val toastFamilyNotFound = "Taki kod rodziny nie istnieje"
  override val toastFamilyLeft = "Opuszczono rodzinę. Twoje listy zostały"
  override val toastFamilyDeleted = "Rodzina usunięta. Twoje listy zostały"
  override val toastFamilyGone = "Ta rodzina została usunięta. Twoje listy zostały na telefonie"
  override val toastNotSaved = "Nie udało się zapisać: na telefonie brakuje miejsca"
  override val toastSyncFailed = "Brak połączenia z serwerem. Spróbuj później"
  override val toastMappingLearned = "Poprawka zapisana w lokalnym słowniku"
  override val toastBarcodeNotFound = "Nie wykryto kodu EAN na zdjęciu"
  override fun barcodeManufacturerHint(brand: String) = "Producent to prawdopodobnie $brand. Dopisz nazwę — gdy kilka osób nazwie produkt tak samo, pojawi się u wszystkich."
  override val suggestChangeCta = "Zaproponuj zmianę"
  override val suggestNewRecipeCta = "Zaproponuj danie"
  override val suggestTitle = "Twoja propozycja"
  override val suggestPlaceholder = "Co zmienić lub dodać?"
  override val suggestKindPhoto = "Zdjęcie nie pasuje"
  override val suggestKindFix = "Błąd w przepisie"
  override val suggestKindNew = "Nowe danie"
  override val suggestKindOther = "Inne"
  override val suggestKindReport = "Nieodpowiednie treści"
  override val suggestHint = "Bez linków i kontaktów. Moderator otrzyma ten tekst i losowy kod aplikacji."
  override val suggestSend = "Wyślij"
  override val suggestionTooShort = "Napisz choć kilka słów"
  override val suggestionSent = "Dziękujemy! Propozycja trafiła do moderatora"
  override val suggestionRejected = "Tekst odrzucony: usuń linki, kontakty lub wulgaryzmy"
  override val suggestionRateLimited = "Za dużo propozycji dzisiaj — spróbuj jutro"
  override val suggestionFailed = "Nie udało się wysłać. Sprawdź internet, Twój tekst jest zachowany"
  override val myRecipesRow = "Moje przepisy"
  override val editRecipeTitle = "Edytuj przepis"
  override val editRecipeBtn = "Edytuj"
  override val recipeScopeLabel = "Kto widzi przepis"
  override val scopeOnlyMe = "Tylko ja"
  override val scopeFamily = "Moja rodzina"
  override val scopeFamilyHint = "Przepis widzą i mogą zmieniać wszystkie telefony w Twojej rodzinie."
  override val scopeFamilyNoFamilyHint = "Przepis pojawi się w rodzinie, gdy ją utworzysz lub dołączysz kodem."
  override val scopeUnshareHint = "Przepis zniknie z telefonów pozostałych członków rodziny."
  override val badgeFamilyRecipe = "Rodzina"
  override val badgeMyRecipe = "Mój przepis"
  override val ingredientNotInCatalogHint = "Wybierz produkt z podpowiedzi, a aplikacja sprawdzi, czy masz go w domu."
  override val removeIngredientCd = "Usuń składnik"
  override val unitPickerCd = "Jednostka"
  override val recipePhotoLabel = "Zdjęcie dania"
  override val takePhotoBtn = "Aparat"
  override val pickPhotoBtn = "Galeria"
  override val removePhotoBtn = "Usuń"
  override val photoLocalHint = "Zdjęcie zostaje tylko na tym telefonie."
  override val photoGeneratedCredit = "Zdjęcie wygenerowane przez AI"
  override val cameraUnavailable = "Brak dostępu do aparatu"
  override val deleteRecipeConfirmTitle = "Usunąć przepis?"
  override val deleteRecipeConfirmBody = "Przepis zostanie usunięty z tego telefonu."
  override val deleteSharedRecipeConfirmBody = "Przepis zniknie ze wszystkich telefonów w Twojej rodzinie."
  override val emptyMyRecipesHint = "Tu pojawią się Twoje przepisy i przepisy Twojej rodziny."
  override val toastRecipeSaved = "Przepis zapisany"
  override val offerRecipeBtn = "Zaproponuj dla wszystkich"
  override val offerRecipeAgainBtn = "Zaproponuj ponownie"
  override val offerRecipeTitle = "Przepis dla wszystkich"
  override val offerRecipeBody = "Nazwa, składniki i kroki trafią do moderatora. Jeśli je zatwierdzi, przepis pojawi się w aplikacji u wszystkich. Zdjęcie, Twoje imię ani rodzina nie są wysyłane."
  override val offerRecipeConsent = "Zgadzam się, że przepis może zostać opublikowany dla wszystkich, zredagowany (tłumaczenie, forma) lub odrzucony"
  override val offerRecipeFixTitle = "Co poprawić przed wysłaniem"
  override val offerRecipeFixFirst = "Najpierw popraw przepis"
  override val offerRecipeSent = "Przepis wysłany do sprawdzenia"
  override val privacyLink = "Jakie dane przechowujemy"
  override val problemTitle = "Nazwa: od 2 do 120 znaków"
  override val problemNoIngredients = "Dodaj co najmniej jeden składnik"
  override val problemTooManyIngredients = "Maksymalnie 40 składników"
  override fun problemNotInCatalog(names: String) = "Wybierz z podpowiedzi katalogu: $names"
  override val problemAmount = "Podaj ilość każdego składnika"
  override val problemNoSteps = "Dodaj co najmniej jeden krok przygotowania"
  override val problemSteps = "Do 30 kroków, każdy od 2 do 600 znaków"
  override val problemTime = "Czas przygotowania: od 1 do 600 minut"
  override val problemServings = "Porcji: od 1 do 20"
  override val submissionPending = "W weryfikacji"
  override val submissionAccepted = "Przyjęty, wkrótce w aplikacji"
  override val submissionPublished = "Dodany dla wszystkich"
  override val submissionRejected = "Nieprzyjęty"

  override val cookPrepTitle = "Przygotuj"
  override val cookPrepIngredientsHeader = "Składniki"
  override val cookToolsHeader = "Sprzęt"
  override val cookPrepAheadHeader = "Wcześniej"
  override fun cookOvenPreheat(celsius: Int, mode: String, minutes: Int) =
    if (minutes <= 0) "Nagrzej piekarnik do $celsius°C (${ovenModeName(mode)}) — potrzebny od razu"
    else "Nagrzej piekarnik do $celsius°C (${ovenModeName(mode)}) — potrzebny za ok. $minutes min"
  override fun ovenModeName(mode: String) = when (mode) {
    "fan" -> "termoobieg"
    "grill" -> "grill"
    "fan_grill" -> "termoobieg z grillem"
    else -> "góra-dół"
  }
  override fun ovenBadge(celsius: Int, mode: String) = "$celsius°C · ${ovenModeName(mode)}"
  override val cookStatusHave = "Jest w domu"
  override fun cookStatusPartly(have: String) = "Częściowo: masz $have"
  override val cookStatusMissing = "Brak"
  override val cookStatusOtherUnits = "Jest (w innych jednostkach)"
  override val cookAddToList = "Na listę"
  override val cookInList = "Na liście"
  override val cookStartStepsBtn = "Zaczynamy"
  override val cookPrevBtn = "Wstecz"
  override val cookNextBtn = "Dalej"
  override val cookToSummaryBtn = "Zakończ"
  override val cookStepsOverviewTitle = "Wszystkie kroki"
  override fun heatName(heat: String) = when (heat) {
    "low" -> "mały ogień"
    "medium" -> "średni ogień"
    "high" -> "duży ogień"
    else -> ""
  }
  override fun timerStartBtn(spec: String) = "Start $spec"
  override val timerPauseBtn = "Pauza"
  override val timerResumeBtn = "Wznów"
  override val timerCancelBtn = "Anuluj minutnik"
  override val timerPlusMinuteBtn = "+1 min"
  override val timerDoneTitle = "Czas minął!"
  override val timerReminderTitle = "Sprawdź, czy gotowe"
  override val timerStopBtn = "Stop"
  override val timerPausedLabel = "Pauza"
  override val timerOpenStepBtn = "Przejdź do kroku"
  override fun timerMoreWaiting(count: Int) = "Czeka jeszcze minutników: $count"
  override fun timerDefaultLabel(step: Int) = "Krok $step"
  override fun timerPillCd(label: String, time: String) = "Minutnik $label: $time. Przejdź do kroku"
  override fun parallelHint(step: Int) = "W tym czasie możesz zrobić krok $step"
  override val cookServingsTitle = "Porcje"
  override val cookServingsWarning = "Część składników jest już dodana: nowe ilości dotyczą dalszych kroków."
  override val bakingTimeNote = "Czas pieczenia może się wydłużyć — sprawdzaj"
  override val eggsRoundedNote = "Jajka zaokrąglone do całych"
  override val textStepHint = "Minutniki i składniki znalezione w tekście przepisu"
  override val finishTitle = "Smacznego!"
  override val finishSubtitle = "Tyle zejdzie ze spiżarni. Dotknij, aby zmienić."
  override val deductNotUsedBtn = "Nieużyte"
  override val deductUsedAllBtn = "Zużyte w całości"
  override val deductOtherUnits = "Nie odliczono — inne jednostki"
  override val deductMissing = "Brak w spiżarni"
  override fun deductLeft(qty: String) = "zostanie $qty"
  override fun deductInRecipe(qty: String) = "w przepisie $qty"
  override val markFavouriteRow = "Dodaj danie do ulubionych"
  override val exitCookingTitle = "Wyjść z gotowania?"
  override val exitCookingBody = "Minutniki będą działać dalej, a wrócisz z ekranu przepisów."
  override val exitCookingKeepBtn = "Wyjdź"
  override val exitCookingEndBtn = "Zakończ i wyłącz minutniki"
  override val exitCookingStayBtn = "Zostań"
  override fun resumeCookingBanner(title: String, step: Int) =
    if (step <= 0) "Kontynuuj: $title" else "Kontynuuj: $title, krok $step"
  override fun resumeCookingTimers(count: Int) = "Aktywne minutniki: $count"
  override val keepScreenOnCookingRow = "Nie wygaszaj ekranu podczas gotowania"
  override val keepScreenOnCookingHint = "Gdy otwarty jest tryb gotowania"
  override val cookServingsCd = "Zmień liczbę porcji"
  override val cookExitCd = "Wyjdź z gotowania"
  override val cookProgressCd = "Pokaż wszystkie kroki"
  override fun ingredientChipCd(name: String, amount: String) = if (amount.isBlank()) name else "$name, $amount"
  override fun toolName(id: String) = when (id) {
    "pan" -> "patelnia"
    "pot" -> "garnek"
    "saucepan" -> "rondel"
    "wok" -> "wok"
    "grill_pan" -> "patelnia grillowa"
    "oven" -> "piekarnik"
    "baking_tray" -> "blacha"
    "baking_dish" -> "naczynie żaroodporne"
    "cake_tin" -> "forma do ciasta"
    "bowl" -> "miska"
    "cutting_board" -> "deska"
    "grater" -> "tarka"
    "sieve" -> "sitko"
    "whisk" -> "trzepaczka"
    "blender" -> "blender"
    "mixer" -> "mikser"
    "toaster" -> "toster"
    "microwave" -> "mikrofalówka"
    "multicooker" -> "multicooker"
    "air_fryer" -> "frytkownica beztłuszczowa"
    else -> id
  }
  override fun actionName(id: String) = when (id) {
    "prep" -> "Przygotuj"
    "wash" -> "Umyj"
    "peel" -> "Obierz"
    "chop" -> "Pokrój"
    "slice" -> "Pokrój w plastry"
    "dice" -> "Pokrój w kostkę"
    "grate" -> "Zetrzyj"
    "mix" -> "Wymieszaj"
    "whisk" -> "Ubij"
    "knead" -> "Zagnieć"
    "roll" -> "Rozwałkuj"
    "shape" -> "Uformuj"
    "coat" -> "Obtocz"
    "marinate" -> "Zamarynuj"
    "soak" -> "Namocz"
    "season" -> "Dopraw"
    "spread" -> "Posmaruj"
    "assemble" -> "Złóż"
    "pour" -> "Wlej"
    "fry" -> "Smaż"
    "saute" -> "Podsmaż"
    "stew" -> "Duś"
    "boil" -> "Zagotuj"
    "simmer" -> "Gotuj"
    "blanch" -> "Blanszuj"
    "steam" -> "Gotuj na parze"
    "bake" -> "Piecz"
    "roast" -> "Piecz"
    "grill" -> "Grilluj"
    "toast" -> "Opiecz"
    "blend" -> "Zblenduj"
    "mash" -> "Rozgnieć"
    "drain" -> "Odcedź"
    "cool" -> "Ostudź"
    "rest" -> "Odstaw"
    "serve" -> "Podawaj"
    else -> ""
  }

  override fun durationShort(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
      h == 0 -> "$m min"
      m == 0 -> "$h godz."
      else -> "$h godz. $m min"
    }
  }
  override val notifChannelCooking = "Gotowanie"
  override val notifChannelTimer = "Minutnik"
  override val timerNotifDoneText = "Czas minął"
  override val timerNotifRunningText = "Minutnik działa"
  override fun prepReadyNotifTitle(dish: String) = "Można gotować: $dish"
  override val prepReadyNotifText = "Dotknij, aby otworzyć przepis"
  override val notifAskTitle = "Zezwolić na powiadomienia?"
  override val notifAskBody =
    "Aby minutnik zadzwonił także przy zablokowanym telefonie albo zminimalizowanej aplikacji, zezwól na powiadomienia. Bez nich minutnik dzwoni tylko w otwartej aplikacji."
  override val notifAskAllowBtn = "Zezwól"
  override val notifAskLaterBtn = "Nie teraz"
  override val notifOffLine = "Powiadomienia wyłączone: minutnik zadzwoni tylko w otwartej aplikacji"
  override val notifOffBtn = "Włącz"
  override val backgroundRestrictedLine = "Telefon ogranicza działanie aplikacji w tle: minutnik może się spóźnić"
  override val exactAlarmHint =
    "Aby minutnik dzwonił punktualnie także wtedy, gdy telefon śpi, zezwól aplikacji na „Alarmy i przypomnienia”."
  override val exactAlarmBtn = "Otwórz ustawienia"
  override fun ovenTurnOnBanner(celsius: Int, mode: String) = "Włącz piekarnik: $celsius°C, ${ovenModeName(mode)}"
  override fun ovenTurnOnLaterBanner(celsius: Int, mode: String, minutes: Int) =
    "Włącz piekarnik za ok. ${durationShort(minutes)}: $celsius°C, ${ovenModeName(mode)}"
  override val prepAheadBlockTitle = "Przygotuj wcześniej"
  override fun prepAheadLead(minutes: Int) = "${durationShort(minutes)} wcześniej"
  override val prepAheadAskTitle = "Czy to już zrobione?"
  override val prepAheadAskBody = "To danie wymaga wcześniejszego przygotowania:"
  override val prepAheadYesBtn = "Tak, zaczynamy"
  override fun prepAheadRemindBtn(minutes: Int) = "Przypomnij za ${durationShort(minutes)}"
  override fun reminderMoment(clock: String, inDays: Int) = when (inDays) {
    0 -> "o $clock"
    1 -> "jutro o $clock"
    2 -> "pojutrze o $clock"
    else -> "za $inDays dni o $clock"
  }
  override fun prepReminderSetToast(moment: String) = "Przypomnę $moment"
  override fun prepReminderWaiting(moment: String) = "Przypomnienie: $moment"
  override val prepReminderCancelBtn = "Anuluj przypomnienie"
  override val notifChannelPrep = "Przygotowanie wcześniej"
  override fun timerMissedText(ago: String) = "Czas minął $ago temu"
  override val finishTimersTitle = "Minutnik jeszcze działa"
  override fun finishTimersBody(timers: String) = "Jeśli skończysz teraz, wyłączy się: $timers"
  override fun otherDishTitle(dish: String) = "Jeszcze się gotuje: $dish"
  override val otherDishBody = "Gotować można jedno danie naraz. Jeśli zaczniesz nowe, kroki i minutniki tego znikną."
  override val otherDishReturnBtn = "Wróć do niego"
  override val otherDishStartBtn = "Zacznij nowe danie"
  override val discardRecipeTitle = "Zamknąć bez zapisywania?"
  override val discardRecipeBody = "Wszystko, co tu wpisano, zniknie."
  override val discardBtn = "Nie zapisuj"
  override val keepWritingBtn = "Pisz dalej"
  override val prepReminderNoNotifToast = "Powiadomienia wyłączone: przypomnienie się nie pojawi"
}

fun stringsFor(lang: AppLanguage): AppStrings = when (lang) {
  AppLanguage.PL -> PlStrings
  AppLanguage.UK -> UkStrings
  AppLanguage.EN -> EnStrings
  AppLanguage.RU -> RuStrings
}

/** From 10 h on a total time is shown in whole hours: 1110 min reads "19 h", not "18 h 30 min". */
internal fun roundLongMinutes(min: Int): Int = if (min >= 600) (min + 30) / 60 * 60 else min

/** "1 produkt", "3 produkty", "12 produktów". */
private fun productsPl(n: Int): String = when {
  n == 1 -> "1 produkt"
  n % 10 in 2..4 && n % 100 !in 12..14 -> "$n produkty"
  else -> "$n produktów"
}

/** "1 продукт", "3 продукти", "12 продуктів". */
private fun productsUk(n: Int): String = when {
  n % 10 == 1 && n % 100 != 11 -> "$n продукт"
  n % 10 in 2..4 && n % 100 !in 12..14 -> "$n продукти"
  else -> "$n продуктів"
}

/** "1 день", "2 дні", "5 днів", "11 днів", "22 дні". */
private fun ukDays(n: Int): String {
  val mod100 = n % 100
  val mod10 = n % 10
  return when {
    mod100 in 11..14 -> "днів"
    mod10 == 1 -> "день"
    mod10 in 2..4 -> "дні"
    else -> "днів"
  }
}

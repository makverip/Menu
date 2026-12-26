package pl.spizarnia.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import java.time.LocalTime
import pl.spizarnia.app.domain.CookingSessionState
import pl.spizarnia.app.domain.CookingTimers
import pl.spizarnia.app.domain.DishNeeds
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.domain.PrepAheadPlan
import pl.spizarnia.app.domain.RecipeVariants
import pl.spizarnia.app.model.*
import pl.spizarnia.app.ui.AppTab
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.RecipeSegment
import pl.spizarnia.app.ui.ScannerMode
import pl.spizarnia.app.data.CommunityClient
import pl.spizarnia.app.data.FamilyCode
import pl.spizarnia.app.data.RecipeSubmission
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.promoPriceNote
import pl.spizarnia.app.ui.i18n.TagGroups
import pl.spizarnia.app.ui.i18n.courseLabel
import pl.spizarnia.app.ui.i18n.mealSlotHint
import pl.spizarnia.app.ui.i18n.mealTimeLabel
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.i18n.tagLabel
import pl.spizarnia.app.ui.theme.*

@Composable
fun RecipesScreen(
  state: KitchenUiState,
  vm: KitchenViewModel
) {
  val lang = state.language
  val str = stringsFor(lang)
  var showFilterSheet by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary),
    contentPadding = PaddingValues(
      start = Dims.Screen,
      end = Dims.Screen,
      top = 16.dp,
      bottom = Dims.TabBottom
    ),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    // 1. Header: H1 + subtitle on left, 44dp Profile/Family circular button on right
    item(key = "cook_header") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Text(
            text = str.cookTitle,
            style = MaterialTheme.typography.headlineLarge,
            color = TextPrimary
          )
          Text(
            text = str.cookSubtitle(state.pantry.size, state.totalReadyCount),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
          )
        }
        Spacer(Modifier.width(12.dp))
        CircleIconButton(
          icon = SpizarniaIcons.FamilyUsers,
          contentDescription = str.profileTitle,
          onClick = { vm.setProfileOpen(true) }
        )
      }
    }

    // "Kontynuuj: <dish>, krok N" while a cooking session is going on (timers included).
    val cookingRecipe = state.cookingRecipe
    val cookingSession = state.cookingSession
    if (cookingRecipe != null && cookingSession != null) {
      item(key = "cook_resume") {
        ResumeCookingBanner(recipe = cookingRecipe, session = cookingSession, lang = lang, onClick = vm::resumeCookingSession)
      }
    }

    // 2. Search Input (52dp, #1C1C1C)
    item(key = "cook_search") {
      SpizarniaInputField(
        value = state.recipeSearch,
        onValueChange = vm::setRecipeSearch,
        placeholder = str.searchDishOrProductHint,
        leadingIcon = SpizarniaIcons.Search,
        modifier = Modifier.fillMaxWidth()
      )
    }

    // 3. What can be cooked: now, almost, everything
    item(key = "cook_segments") {
      val segments = listOf(RecipeSegment.READY_NOW, RecipeSegment.ALMOST, RecipeSegment.ALL)
      SegmentedTabBar(
        items = listOf(
          str.segReadyNow(state.readyCount),
          str.segAlmost(state.almostCount),
          str.segAll(state.allCount)
        ),
        selectedIndex = segments.indexOf(state.recipeSegment),
        onSelect = { vm.setRecipeSegment(segments[it]) }
      )
    }

    // 4. One strip of shortcuts; every other filter lives behind its first chip.
    item(key = "cook_filters") {
      LazyRow(
        modifier = Modifier.edgeToEdge(),
        contentPadding = PaddingValues(horizontal = Dims.Screen),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        item(key = "chip_open_filters") {
          val active = state.activeRecipeFilterCount
          AppChip(
            label = if (active > 0) str.filtersActiveBtn(active) else str.filtersBtn,
            selected = active > 0,
            leadingIcon = SpizarniaIcons.Sliders,
            onClick = { showFilterSheet = true }
          )
        }

        // "For breakfast" / "for dinner": the meal the time of day calls for (not at night).
        state.currentMealSlot?.let { slot ->
          item(key = "chip_meal_slot") {
            AppChip(
              label = mealSlotHint(slot, lang),
              selected = state.selectedMealTime == slot,
              onClick = { vm.toggleRecipeMealTime(slot) }
            )
          }
        }

        item(key = "chip_under_30") {
          AppChip(
            label = RecipeTimeFilter.UNDER_30.title(lang),
            selected = state.selectedTimeFilter == RecipeTimeFilter.UNDER_30,
            onClick = { vm.setRecipeTimeFilter(RecipeTimeFilter.UNDER_30) }
          )
        }

        items(items = state.courseChoices, key = { "course_$it" }) { courseId ->
          AppChip(
            label = courseLabel(courseId, lang),
            selected = state.selectedCourse == courseId,
            onClick = { vm.toggleRecipeCourse(courseId) }
          )
        }
      }
    }

    // Empty pantry helper banner when user has 0 products
    if (state.pantry.isEmpty()) {
      item(key = "empty_pantry_card") {
        AppCard(padding = PaddingValues(20.dp), spacing = 8.dp) {
          Text(
            text = str.emptyPantryTitle,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary
          )
          Text(
            text = str.emptyPantryBody,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
          )
          Spacer(Modifier.height(4.dp))
          PrimaryGreenButton(
            text = str.scanReceiptCta,
            onClick = { vm.openScanner(ScannerMode.RECEIPT) },
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    }

    val list = state.filteredEvaluations
    if (list.isEmpty()) {
      item(key = "no_recipes") {
        EmptyStateCard(
          title = str.noRecipesFound,
          body = str.noRecipesFoundHint,
          actionText = str.showAllRecipesBtn,
          onAction = vm::showAllRecipes
        )
      }
    } else {
      // "For breakfast": the title above the hero when the list opens with dishes that fit the slot.
      val slot = state.currentMealSlot
      if (state.leadingSlotMatches > 0 && slot != null) {
        item(key = "slot_eyebrow") {
          SectionEyebrow(text = mealSlotHint(slot, lang))
        }
      }

      // Hero Recipe Card (first item in filtered list)
      val hero = list.first()
      item(key = "hero_${hero.recipe.id}") {
        HeroRecipeCard(
          eval = hero,
          lang = lang,
          onClick = { vm.openRecipe(hero.recipe) }
        )
      }

      val rest = list.drop(1)
      // The head of the list that fits the meal of the moment; its hero + rows come first, and the
      // usual section title waits for the first dish that does not fit.
      val slotRows = if (state.leadingSlotMatches > 1) rest.take(state.leadingSlotMatches - 1) else emptyList()
      val otherRows = rest.drop(slotRows.size)

      if (slotRows.isNotEmpty()) {
        items(slotRows, key = { it.recipe.id }) { ev ->
          CompactRecipeRowCard(
            eval = ev,
            lang = lang,
            onClick = { vm.openRecipe(ev.recipe) }
          )
        }
      }

      if (otherRows.isNotEmpty()) {
        item(key = "rest_eyebrow") {
          val sectionLabel = when {
            state.recipeSearch.isNotBlank() -> str.allDishesSection
            state.recipeSegment == RecipeSegment.READY_NOW -> str.alsoReadySection
            state.recipeSegment == RecipeSegment.ALMOST -> str.almostReadySection
            else -> str.allDishesSection
          }
          SectionEyebrow(
            text = sectionLabel,
            modifier = Modifier.padding(top = 8.dp)
          )
        }

        items(otherRows, key = { it.recipe.id }) { ev ->
          CompactRecipeRowCard(
            eval = ev,
            lang = lang,
            onClick = { vm.openRecipe(ev.recipe) }
          )
        }
      }
    }
  }

  if (showFilterSheet) {
    RecipeFilterBottomSheet(
      state = state,
      vm = vm,
      onDismiss = { showFilterSheet = false }
    )
  }
}

private class ChipSpec(val key: String, val label: String, val active: Boolean, val onClick: () -> Unit)

/** A titled block of wrapping chips in the filter sheet; nothing at all when there is no chip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipFlowSection(title: String, chips: List<ChipSpec>, note: String? = null) {
  if (chips.isEmpty()) return
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    SectionEyebrow(text = title)
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      chips.forEach { chip ->
        key(chip.key) {
          AppChip(label = chip.label, selected = chip.active, onClick = chip.onClick)
        }
      }
    }
    if (note != null) Text(text = note, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
  }
}

@Composable
private fun RecipeFilterBottomSheet(
  state: KitchenUiState,
  vm: KitchenViewModel,
  onDismiss: () -> Unit
) {
  val lang = state.language
  val str = stringsFor(lang)

  AppSheet(
    onDismiss = onDismiss,
    title = str.filterSheetTitle,
    spacing = 24.dp,
    footer = {
      if (state.activeRecipeFilterCount > 0) {
        SecondaryGrayButton(text = str.resetFiltersBtn, onClick = vm::resetRecipeFilters, modifier = Modifier.weight(1f))
      }
      PrimaryGreenButton(
        text = str.showFilteredDishesBtn(state.filteredEvaluations.size),
        onClick = onDismiss,
        modifier = Modifier.weight(if (state.activeRecipeFilterCount > 0) 1.6f else 1f)
      )
    }
  ) {
      // 1. Sort order: one of three, chosen the same way as everything below
      ChipFlowSection(
        title = str.sortSectionLabel,
        chips = RecipeSortOrder.entries.map { order ->
          ChipSpec("sort_${order.id}", order.title(lang), state.recipeSortOrder == order) {
            vm.setRecipeSortOrder(order)
          }
        }
      )

      // 2. Cooking time
      ChipFlowSection(
        title = str.timeSectionLabel,
        chips = RecipeTimeFilter.entries.map { tf ->
          ChipSpec("time_${tf.id}", tf.title(lang), state.selectedTimeFilter == tf) { vm.setRecipeTimeFilter(tf) }
        }
      )

      // 3. Dish type (only courses that at least one recipe has)
      ChipFlowSection(
        title = str.mealTypeSectionLabel,
        chips = state.courseChoices.map { id ->
          ChipSpec("course_$id", courseLabel(id, lang), state.selectedCourse == id) { vm.toggleRecipeCourse(id) }
        }
      )

      // 4. Meal (all five, so "supper" can be asked for at any hour)
      ChipFlowSection(
        title = str.mealTimeSectionLabel,
        chips = RecipeVocab.MEAL_TIMES.map { id ->
          ChipSpec("meal_$id", mealTimeLabel(id, lang), state.selectedMealTime == id) { vm.toggleRecipeMealTime(id) }
        }
      )

      // 5. Cuisine, plus the finer cuisine tags (Indian, Greek, ...) that some dish carries
      ChipFlowSection(
        title = str.cuisineSectionLabel,
        chips = buildList {
          add(
            ChipSpec("cuisine_all", RecipeCuisine.ALL.title(lang), state.selectedCuisines.isEmpty()) {
              vm.toggleRecipeCuisine(RecipeCuisine.ALL)
            }
          )
          RecipeCuisine.selectableCuisines.forEach { cuisine ->
            add(ChipSpec("cuisine_${cuisine.id}", cuisine.title(lang), cuisine in state.selectedCuisines) {
              vm.toggleRecipeCuisine(cuisine)
            })
          }
          addAll(tagChips(state, vm, lang, TagGroups.CUISINE_NUANCES))
        }
      )

      // 6. Tag groups; a group without any available tag is not shown
      ChipFlowSection(str.dietSectionLabel, tagChips(state, vm, lang, TagGroups.DIET), note = str.dietNote)
      ChipFlowSection(str.quickEasySectionLabel, tagChips(state, vm, lang, TagGroups.QUICK_EASY))
      ChipFlowSection(str.forWhomSectionLabel, tagChips(state, vm, lang, TagGroups.FOR_WHOM))
      ChipFlowSection(str.equipmentSectionLabel, tagChips(state, vm, lang, TagGroups.EQUIPMENT))
      ChipFlowSection(str.holidaysSectionLabel, tagChips(state, vm, lang, TagGroups.HOLIDAYS))
  }
}

/** Chips for the tags of [ids] that at least one recipe has (a selected tag always stays visible). */
private fun tagChips(state: KitchenUiState, vm: KitchenViewModel, lang: AppLanguage, ids: List<String>): List<ChipSpec> =
  ids.filter { it in state.availableTags || it in state.selectedTags }.map { id ->
    ChipSpec("tag_$id", tagLabel(id, lang), id in state.selectedTags) { vm.toggleRecipeTag(id) }
  }

@Composable
private fun HeroRecipeCard(
  eval: RecipeEvaluation,
  lang: AppLanguage,
  onClick: () -> Unit
) {
  val str = stringsFor(lang)
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(AppShapes.Card)
      .background(BgCard)
      .clickable(role = Role.Button, onClick = onClick)
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(210.dp)
    ) {
      AsyncNetworkImage(
        url = eval.recipe.imageUrl,
        contentDescription = eval.recipe.title(lang),
        placeholderIconSize = 32.dp,
        fallbackPlaceholder = recipeEmojiPlaceholder(eval.recipe, 72.sp),
        modifier = Modifier.fillMaxSize()
      )

      // Top-left readiness pill
      Row(
        modifier = Modifier
          .align(Alignment.TopStart)
          .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (eval.readiness == ReadinessLevel.READY) {
          SoftGreenPill(
            text = str.badgeAllAtHome,
            darkBackdrop = true
          )
        } else {
          NeutralMetaPill(
            text = str.badgeMissingCount(eval.missingCount),
            darkBackdrop = true,
            brightText = true
          )
        }
        // Only discounts on what still has to be bought.
        val topPromo = eval.details.filter { it.missingQty > 0 }.mapNotNull { it.bestPromo }.maxByOrNull { it.discountPercent }
        if (eval.missingCount > 0 && topPromo != null) {
          DiscountBadge(percent = topPromo.discountPercent)
        }
      }
    }

    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Text(
        text = eval.recipe.title(lang),
        style = MaterialTheme.typography.titleLarge,
        color = TextPrimary
      )
      CustomRecipeBadge(recipe = eval.recipe, lang = lang)
      Text(
        text = recipeMeta(eval.recipe, lang),
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

/** "25 min · Polska · Zupa": the same facts in the same order wherever a dish stands. */
private fun recipeMeta(recipe: Recipe, lang: AppLanguage): String = listOf(
  stringsFor(lang).minutesShort(recipe.timeMinutes),
  recipe.cuisine.shortTitle(lang),
  courseLabel(recipe.effectiveCourseId, lang)
).joinToString(" · ")

/** "Family" or "My recipe" mark on a custom recipe; nothing for the built-in ones. */
@Composable
fun CustomRecipeBadge(recipe: Recipe, lang: AppLanguage, modifier: Modifier = Modifier) {
  if (!recipe.isCustom) return
  val str = stringsFor(lang)
  Row(
    modifier = modifier
      .clip(AppShapes.Badge)
      .background(BgOnCard)
      .padding(horizontal = 8.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    if (recipe.sharedWithFamily) {
      Icon(
        imageVector = SpizarniaIcons.FamilyUsers,
        contentDescription = null,
        tint = TextSecondary,
        modifier = Modifier.size(14.dp)
      )
    }
    Text(
      text = if (recipe.sharedWithFamily) str.badgeFamilyRecipe else str.badgeMyRecipe,
      fontFamily = InterFamily,
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = TextSecondary,
      maxLines = 1
    )
  }
}

@Composable
fun CompactRecipeRowCard(
  eval: RecipeEvaluation,
  lang: AppLanguage,
  onClick: () -> Unit
) {
  val str = stringsFor(lang)
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(AppShapes.Card)
      // On a sheet the page colour of a card would disappear.
      .background(if (LocalControlColor.current == BgOnCard) BgOnCard else BgCard)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    AsyncNetworkImage(
      url = eval.recipe.imageUrl,
      contentDescription = eval.recipe.title(lang),
      placeholderIconSize = 24.dp,
      fallbackPlaceholder = recipeEmojiPlaceholder(eval.recipe, 40.sp),
      modifier = Modifier
        .size(Dims.DishPhoto)
        .clip(AppShapes.Control)
    )

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Text(
        text = eval.recipe.title(lang),
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      CustomRecipeBadge(recipe = eval.recipe, lang = lang)
      Text(
        text = recipeMeta(eval.recipe, lang),
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      if (eval.readiness != ReadinessLevel.READY) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = str.badgeMissingCount(eval.missingCount),
            fontFamily = InterFamily,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary
          )
          val bestPromo = eval.details
            .filter { it.missingQty > 0 }
            .mapNotNull { it.bestPromo }
            .maxByOrNull { it.discountPercent }
          if (bestPromo != null) {
            DiscountBadge(percent = bestPromo.discountPercent, compact = true)
          }
        }
      }
    }
  }
}

/**
 * Screen 1.1 · Рецепт (exact layout from 01_1_recipe.clean.html)
 */
@Composable
fun RecipeDetailScreen(
  recipe: Recipe,
  state: KitchenUiState,
  vm: KitchenViewModel,
  onEdit: () -> Unit
) {
  val lang = state.language
  val str = stringsFor(lang)
  val haptics = LocalHapticFeedback.current
  val servings = state.openedRecipeServings
  val eval = remember(recipe, state.pantry, state.selectedStorePromos, servings) {
    KitchenEngine.evaluateRecipe(recipe, state.pantry, state.selectedStorePromos, servings)
  }

  var showSuggestDialog by remember { mutableStateOf(false) }
  var showDeleteConfirm by remember(recipe.id) { mutableStateOf(false) }
  var showOfferDialog by remember(recipe.id) { mutableStateOf(false) }
  var showPrepAsk by remember(recipe.id) { mutableStateOf(false) }
  // A dish that needs preparing ahead asks "is it done?" first, unless its session is already on.
  val beginCooking: () -> Unit = {
    val continuing = state.cookingSession?.recipeId == recipe.id
    if (recipe.prepAhead.isNotEmpty() && !continuing) showPrepAsk = true else vm.openCookingSteps()
  }
  // One session at a time: another dish on the stove, with its steps and timers, is not dropped unasked.
  val otherCooking = state.cookingSession?.takeIf { it.recipeId != recipe.id && (it.timers.isNotEmpty() || it.stepIndex > 0) }
  var showOtherAsk by remember(recipe.id) { mutableStateOf(false) }
  val startCooking: () -> Unit = { if (otherCooking != null) showOtherAsk = true else beginCooking() }
  // A reminder is of no use without notifications: ask for them first (Android 13+).
  val notificationsOn = rememberNotificationsEnabled()
  val remindPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
    vm.schedulePrepReminder(recipe)
  }

  // The clock and the system icons stay readable over a bright photo and over text scrolled under them.
  val statusBarPx = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
      .drawWithContent {
        drawContent()
        drawRect(
          brush = Brush.verticalGradient(
            0f to BgPrimary.copy(alpha = 0.9f),
            1f to BgPrimary.copy(alpha = 0.6f),
            endY = statusBarPx
          ),
          size = size.copy(height = statusBarPx)
        )
      }
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f)
        .verticalScroll(rememberScrollState())
    ) {
      // Full-width 300dp dish photo with floating #0A0A0A Back & Heart buttons
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(300.dp)
      ) {
        AsyncNetworkImage(
          url = recipe.imageUrl,
          contentDescription = recipe.title(lang),
          placeholderIconSize = 36.dp,
          fallbackPlaceholder = recipeEmojiPlaceholder(recipe, 96.sp),
          modifier = Modifier.fillMaxSize()
        )

        val context = LocalContext.current
        val photoCredit = remember(recipe.imageUrl, str) { PhotoCredits.captionFor(context, recipe.imageUrl, str.photoGeneratedCredit) }
        if (photoCredit != null) {
          Text(
            text = photoCredit,
            fontSize = 10.sp,
            color = TextPrimary.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(end = 12.dp, bottom = 32.dp, start = 60.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(BgPrimary.copy(alpha = 0.6f))
              .padding(horizontal = 6.dp, vertical = 2.dp)
          )
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = Dims.Screen, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          CircleIconButton(
            icon = SpizarniaIcons.ChevronLeft,
            contentDescription = str.closeBtn,
            onClick = vm::closeRecipe,
            backgroundColor = BgPrimary.copy(alpha = 0.90f),
            iconTint = TextPrimary
          )
          CircleIconButton(
            icon = if (recipe.isFavorite) SpizarniaIcons.HeartFilled else SpizarniaIcons.HeartOutline,
            contentDescription = if (recipe.isFavorite) str.removeFavoriteBtn else str.addFavoriteBtn,
            onClick = { vm.toggleFavorite(recipe.id) },
            backgroundColor = BgPrimary.copy(alpha = 0.90f),
            iconTint = TextPrimary
          )
        }
      }

      // Overlapping rounded-top-24dp sheet body
      Column(
        modifier = Modifier
          .offset(y = (-24).dp)
          .fillMaxWidth()
          .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
          .background(BgPrimary)
          .padding(start = Dims.Screen, end = Dims.Screen, top = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
      ) {
        // Title + Time & Readiness pills
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
            text = recipe.title(lang),
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary
          )
          CustomRecipeBadge(recipe = recipe, lang = lang)
          // Wraps to a second line: a long cuisine name must not cut "all at home" in half.
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            NeutralMetaPill(
              text = str.minutesShort(recipe.timeMinutes),
              leadingIcon = SpizarniaIcons.Clock
            )
            NeutralMetaPill(
              text = recipe.cuisine.shortTitle(lang)
            )
            if (eval.missingCount == 0) {
              SoftGreenPill(text = str.badgeAllAtHome)
            } else {
              NeutralMetaPill(
                text = str.badgeMissingCount(eval.missingCount),
                brightText = true
              )
            }
          }
        }

        val variants = remember(recipe.id, state.recipes) { RecipeVariants.of(recipe.id, state.recipes) }
        if (variants.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionEyebrow(text = str.recipeVariantsLabel)
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              for (variant in variants) {
                AppChip(
                  label = variant.label(lang),
                  selected = variant.recipe.id == recipe.id,
                  onClick = { vm.openRecipeVariant(variant.recipe) }
                )
              }
            }
          }
        }

        AppCard(padding = PaddingValues(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(text = str.servingsLabel, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            ValueStepper(
              value = servings.toString(),
              onDecrement = { vm.setOpenedRecipeServings(servings - 1) },
              onIncrement = { vm.setOpenedRecipeServings(servings + 1) },
              decrementEnabled = servings > 1,
              decrementDesc = str.decrementQtyContentDesc(str.servingsLabel),
              incrementDesc = str.incrementQtyContentDesc(str.servingsLabel)
            )
          }
        }

        if (recipe.prepAhead.isNotEmpty()) {
          PrepAheadBlock(items = recipe.prepAhead, lang = lang)
        }

        // Ingredients · X of Y
        Column(modifier = Modifier.fillMaxWidth()) {
          SectionEyebrow(
            text = str.ingredientsCountHeader(eval.matchedCount, eval.totalCount),
            modifier = Modifier.padding(bottom = 6.dp)
          )
          eval.details.forEachIndexed { idx, detail ->
            val isAvailable = detail.missingQty <= 0.0
            val inShopping = !isAvailable && state.dishNeeds.isOnList(eval, detail, state.shoppingList)
            val ingName = detail.recipeIngredient.displayName(lang)

            val promo = detail.bestPromo
            // One grey line at most. In the list the price is the list's business (it may have picked
            // another shop), so the same product never shows two prices.
            val subLine = when {
              isAvailable -> null
              inShopping -> str.inShoppingBadge
              promo != null && promo.hasPrice ->
                listOf(state.selectedStore.name, KitchenEngine.formatPln(promo.promoPrice), promoPriceNote(promo, str))
                  .filter { it.isNotBlank() }.joinToString(" · ")
              // Says why this line is not counted in "2 missing".
              !detail.blocksReady -> str.optionalIngredient
              else -> null
            }
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(AppShapes.Inner)
                .then(
                  if (!isAvailable) {
                    Modifier.clickable(role = Role.Button) {
                      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      vm.toggleRecipeIngredientInShopping(eval, detail)
                    }
                  } else {
                    Modifier
                  }
                )
                .padding(vertical = 8.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              // Green tick: at home. White tick: on the list. Plus: tap to put it there.
              Box(
                modifier = Modifier
                  .size(32.dp)
                  .clip(AppShapes.Inner)
                  .background(if (isAvailable) Color.Transparent else BgInput),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  imageVector = if (isAvailable || inShopping) SpizarniaIcons.Check else SpizarniaIcons.Plus,
                  contentDescription = when {
                    isAvailable -> str.cookStatusHave
                    inShopping -> str.removeIngredientFromListContentDesc(ingName)
                    else -> str.addIngredientToListContentDesc(ingName)
                  },
                  tint = if (isAvailable) AccentGreen else TextPrimary,
                  modifier = Modifier.size(18.dp)
                )
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(text = ingName, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                if (subLine != null) {
                  Text(text = subLine, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
              }
              if (!isAvailable && !inShopping && promo != null) {
                DiscountBadge(percent = promo.discountPercent, compact = true)
              }
              Text(
                text = KitchenEngine.formatQty(detail.neededQty, detail.recipeIngredient.unit, lang),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
              )
            }
            if (idx < eval.details.lastIndex) {
              HorizontalDivider(thickness = 1.dp, color = LineSubtle)
            }
          }
        }

        // Secondary action if missing ingredients exist
        if (eval.missingCount > 0) {
          val remainingMissingCount = eval.details
            .filter { it.blocksReady && !state.dishNeeds.isOnList(eval, it, state.shoppingList) }
            .distinctBy { DishNeeds.productOf(it) }
            .size
          if (remainingMissingCount > 0) {
            SecondaryGrayButton(
              text = str.addMissingToListBtn(remainingMissingCount),
              leadingIcon = SpizarniaIcons.Plus,
              onClick = { vm.addMissingFromRecipeToShopping(recipe, servings) },
              modifier = Modifier.fillMaxWidth()
            )
          } else {
            SecondaryGrayButton(
              text = str.allMissingInListBtn(eval.missingCount),
              leadingIcon = SpizarniaIcons.Check,
              onClick = { vm.selectTab(AppTab.SHOPPING) },
              modifier = Modifier.fillMaxWidth()
            )
          }
        }

        if (recipe.isCustom) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryGrayButton(
              text = str.editRecipeBtn,
              leadingIcon = SpizarniaIcons.EditPen,
              onClick = onEdit,
              modifier = Modifier.weight(1f)
            )
            SecondaryGrayButton(
              text = str.deleteCustomRecipeBtn,
              leadingIcon = SpizarniaIcons.Trash,
              danger = true,
              onClick = { showDeleteConfirm = true },
              modifier = Modifier.weight(1f)
            )
          }

          val submission = state.recipeSubmissions[recipe.id]
          val published = submission?.packRecipeId != null &&
            state.recipes.any { it.id == submission.packRecipeId && !it.isCustom }
          if (submission != null) {
            SubmissionStatusChip(
              submission = submission,
              published = published,
              lang = lang,
              modifier = Modifier.align(Alignment.CenterHorizontally)
            )
          }
          if (submission == null || submission.status == RecipeSubmission.STATUS_REJECTED) {
            TextLinkButton(
              text = if (submission == null) str.offerRecipeBtn else str.offerRecipeAgainBtn,
              onClick = { showOfferDialog = true },
              modifier = Modifier.align(Alignment.CenterHorizontally)
            )
          }
        } else {
          TextLinkButton(
            text = str.suggestChangeCta,
            onClick = { showSuggestDialog = true },
            modifier = Modifier.align(Alignment.CenterHorizontally)
          )
        }
      }
    }

    if (showOfferDialog) {
      OfferRecipeDialog(
        recipe = recipe,
        lang = lang,
        isSending = state.isSubmittingRecipe,
        onDismiss = { showOfferDialog = false },
        onEdit = {
          showOfferDialog = false
          onEdit()
        },
        onSend = {
          vm.offerRecipeForEveryone(recipe.id, consent = true)
          showOfferDialog = false
        }
      )
    }

    if (showDeleteConfirm) {
      val sharedInFamily = recipe.sharedWithFamily && FamilyCode.isValid(state.familyCode)
      AppDialog(
        title = str.deleteRecipeConfirmTitle,
        text = if (sharedInFamily) str.deleteSharedRecipeConfirmBody else str.deleteRecipeConfirmBody,
        confirmText = str.deleteBtn,
        confirmDanger = true,
        dismissText = str.cancelBtn,
        onConfirm = {
          showDeleteConfirm = false
          vm.deleteCustomRecipe(recipe.id)
        },
        onDismiss = { showDeleteConfirm = false }
      )
    }

    if (showOtherAsk) {
      AppDialog(
        title = str.otherDishTitle(state.cookingRecipe?.title(lang).orEmpty()),
        text = str.otherDishBody,
        confirmText = str.otherDishReturnBtn,
        onConfirm = {
          showOtherAsk = false
          vm.resumeCookingSession()
        },
        extraText = str.otherDishStartBtn,
        onExtra = {
          showOtherAsk = false
          beginCooking()
        },
        dismissText = str.cancelBtn,
        onDismiss = { showOtherAsk = false }
      )
    }

    if (showPrepAsk) {
      PrepAheadSheet(
        items = recipe.prepAhead,
        lang = lang,
        reminderAt = state.prepReminders[recipe.id]?.takeIf { it > System.currentTimeMillis() },
        onCancelReminder = { vm.cancelPrepReminder(recipe.id) },
        onStart = {
          showPrepAsk = false
          vm.openCookingSteps()
        },
        onRemind = {
          showPrepAsk = false
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsOn) {
            remindPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
          } else {
            vm.schedulePrepReminder(recipe)
          }
        },
        onDismiss = { showPrepAsk = false }
      )
    }

    if (showSuggestDialog) {
      SuggestionDialog(
        lang = lang,
        kinds = listOf(
          CommunityClient.SuggestionKind.RECIPE_PHOTO,
          CommunityClient.SuggestionKind.RECIPE_FIX,
          CommunityClient.SuggestionKind.REPORT,
          CommunityClient.SuggestionKind.OTHER
        ),
        draft = state.suggestionDraft?.takeIf { it.recipeId == recipe.id }?.text.orEmpty(),
        onDismiss = { text ->
          vm.keepSuggestionDraft(recipe.id, text)
          showSuggestDialog = false
        },
        onSend = { kind, text ->
          vm.submitSuggestion(kind, text, recipe.id)
          showSuggestDialog = false
        }
      )
    }

    BottomActionBar(caption = str.deductsAfterCookingHint) {
      PrimaryGreenButton(text = str.startCookingBtn, onClick = startCooking, modifier = Modifier.fillMaxWidth())
    }
  }
}

/** The banner that brings the cook back into an unfinished cooking session. */
@Composable
private fun ResumeCookingBanner(
  recipe: Recipe,
  session: CookingSessionState,
  lang: AppLanguage,
  onClick: () -> Unit
) {
  val str = stringsFor(lang)
  val stepCount = if (recipe.hasStructuredSteps) recipe.steps.size else recipe.steps(lang).size.coerceAtLeast(1)
  val step = session.stepIndex.coerceAtMost(stepCount)
  val now = rememberCookingClock(active = session.timers.isNotEmpty())
  val next = session.timers.minByOrNull { CookingTimers.remainingMs(it, now) }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 64.dp)
      .clip(AppShapes.Card)
      .background(BgCard)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(
      imageVector = CookingIcons.Timer,
      contentDescription = null,
      tint = TextPrimary,
      modifier = Modifier.size(24.dp)
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = str.resumeCookingBanner(recipe.title(lang), step),
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      if (next != null) {
        val label = next.label(lang).ifBlank { str.timerDefaultLabel(next.stepIndex + 1) }
        Text(
          text = "${str.resumeCookingTimers(session.timers.size)} · $label ${CookingTimers.formatClock(CookingTimers.remainingMs(next, now))}",
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary
        )
      }
    }
    Icon(
      imageVector = SpizarniaIcons.ChevronRight,
      contentDescription = null,
      tint = TextSecondary,
      modifier = Modifier.size(20.dp)
    )
  }
}

private fun prepText(item: PrepAhead, lang: AppLanguage): String =
  if (lang == AppLanguage.PL) item.textPl.ifBlank { item.textUk } else item.textUk.ifBlank { item.textPl }

/** "Підготуйте заздалегідь": what the dish needs hours before (soak, marinate overnight), with the lead time. */
@Composable
private fun PrepAheadBlock(items: List<PrepAhead>, lang: AppLanguage) {
  val str = stringsFor(lang)
  AppCard {
    SectionEyebrow(text = str.prepAheadBlockTitle)
    for (item in items.sortedByDescending { it.minutesBefore }) {
      PrepAheadRow(item, lang)
    }
  }
}

@Composable
private fun PrepAheadRow(item: PrepAhead, lang: AppLanguage) {
  val str = stringsFor(lang)
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(
      imageVector = CookingIcons.Timer,
      contentDescription = null,
      tint = TextSecondary,
      modifier = Modifier.size(20.dp)
    )
    Text(
      text = prepText(item, lang),
      style = MaterialTheme.typography.bodyMedium,
      color = TextPrimary,
      modifier = Modifier.weight(1f)
    )
    Text(
      text = str.prepAheadLead(item.minutesBefore),
      style = MaterialTheme.typography.titleSmall,
      color = TextSecondary
    )
  }
}

/**
 * "Чи зроблено?" before cooking a dish that needs preparing ahead: start anyway, be reminded in N h
 * (the longest lead time), or cancel.
 */
@Composable
private fun PrepAheadSheet(
  items: List<PrepAhead>,
  lang: AppLanguage,
  /** The reminder that waits already; null when none does. */
  reminderAt: Long?,
  onCancelReminder: () -> Unit,
  onStart: () -> Unit,
  onRemind: () -> Unit,
  onDismiss: () -> Unit
) {
  val str = stringsFor(lang)
  val lead = PrepAheadPlan.leadMinutes(items)
  AppSheet(onDismiss = onDismiss, title = str.prepAheadAskTitle, subtitle = str.prepAheadAskBody) {
    for (item in items.sortedByDescending { it.minutesBefore }) {
      PrepAheadRow(item, lang)
    }
    Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      PrimaryGreenButton(text = str.prepAheadYesBtn, onClick = onStart, modifier = Modifier.fillMaxWidth())
      if (reminderAt != null) {
        val moment = PrepAheadPlan.awake(reminderAt, System.currentTimeMillis(), LocalTime.now())
        SecondaryGrayButton(text = str.prepReminderCancelBtn, onClick = onCancelReminder, modifier = Modifier.fillMaxWidth())
        Text(
          text = str.prepReminderWaiting(str.reminderMoment(moment.clock, moment.inDays)),
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary
        )
      } else if (lead != null) {
        SecondaryGrayButton(
          text = str.prepAheadRemindBtn(lead),
          onClick = onRemind,
          leadingIcon = CookingIcons.Timer,
          modifier = Modifier.fillMaxWidth()
        )
      }
      SecondaryGrayButton(text = str.cancelBtn, onClick = onDismiss, modifier = Modifier.fillMaxWidth())
    }
  }
}

/**
 * A recipe without a photo shows its emoji in the photo slot instead of the camera icon: new built-in recipes
 * come with an emoji first and get photos later, and pack recipes may carry only an emoji.
 */
internal fun recipeEmojiPlaceholder(recipe: Recipe, size: TextUnit): (@Composable () -> Unit)? =
  recipe.emoji.takeIf { it.isNotBlank() }?.let { emoji -> { Text(text = emoji, fontSize = size) } }

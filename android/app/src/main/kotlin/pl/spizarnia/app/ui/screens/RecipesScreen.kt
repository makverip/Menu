package pl.spizarnia.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.domain.CookingSessionState
import pl.spizarnia.app.domain.CookingTimers
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.domain.PrepAheadPlan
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
import pl.spizarnia.app.ui.i18n.stringsFor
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
      start = 20.dp,
      end = 20.dp,
      top = 16.dp,
      bottom = 108.dp
    ),
    verticalArrangement = Arrangement.spacedBy(18.dp)
  ) {
    // 1. Header: H1 + subtitle on left, 44dp Profile/Family circular button on right
    item(key = "cook_header") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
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
          onClick = { vm.setProfileOpen(true) },
          backgroundColor = BgInput,
          iconTint = TextPrimary,
          size = 44.dp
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

    // 3. 3-Segment Tab Bar + Quick Cuisine & Time Filter Strip
    item(key = "cook_segments") {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val selectedIdx = when (state.recipeSegment) {
          RecipeSegment.READY_NOW -> 0
          RecipeSegment.ALMOST -> 1
          RecipeSegment.ALL -> 2
        }
        SegmentedTabBar(
          items = listOf(
            str.segReadyNow(state.readyCount),
            str.segAlmost(state.almostCount),
            str.segAll(state.allCount)
          ),
          selectedIndex = selectedIdx,
          onSelect = { idx ->
            val seg = when (idx) {
              0 -> RecipeSegment.READY_NOW
              1 -> RecipeSegment.ALMOST
              else -> RecipeSegment.ALL
            }
            vm.setRecipeSegment(seg)
          }
        )

        LazyRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          // Leading Filter & Sort Sheet trigger button
          item(key = "chip_open_filters") {
            val activeCnt = state.activeRecipeFilterCount
            val hasFilters = activeCnt > 0
            Row(
              modifier = Modifier
                .height(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (hasFilters) SoftGreenBg else BgInput)
                .border(
                  width = 1.dp,
                  color = if (hasFilters) AccentGreen.copy(alpha = 0.55f) else LineRegular,
                  shape = RoundedCornerShape(11.dp)
                )
                .clickable { showFilterSheet = true }
                .padding(horizontal = 12.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                imageVector = SpizarniaIcons.Sliders,
                contentDescription = str.filtersBtn,
                tint = if (hasFilters) SoftGreenText else TextPrimary,
                modifier = Modifier.size(16.dp)
              )
              Text(
                text = str.filtersBtn,
                fontFamily = InterFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (hasFilters) SoftGreenText else TextPrimary
              )
              if (hasFilters) {
                Box(
                  modifier = Modifier
                    .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                    .clip(CircleShape)
                    .background(AccentGreen)
                    .padding(horizontal = 5.dp),
                  contentAlignment = Alignment.Center
                ) {
                  Text(
                    text = activeCnt.toString(),
                    fontFamily = ManropeFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = OnAccentDark
                  )
                }
              }
            }
          }

          // Quick Time chips (≤ 15 хв, ≤ 30 хв)
          items(
            items = listOf(RecipeTimeFilter.UNDER_15, RecipeTimeFilter.UNDER_30),
            key = { "qtime_${it.id}" }
          ) { tf ->
            val active = state.selectedTimeFilter == tf
            QuickFilterChip(
              label = tf.chipLabel(lang),
              active = active,
              leadingIcon = SpizarniaIcons.Clock,
              onClick = { vm.setRecipeTimeFilter(tf) }
            )
          }

          // Quick Cuisine chips
          items(
            items = RecipeCuisine.selectableCuisines,
            key = { "qcuis_${it.id}" }
          ) { cuisine ->
            val active = cuisine in state.selectedCuisines
            QuickFilterChip(
              label = cuisine.shortTitle(lang),
              active = active,
              onClick = { vm.toggleRecipeCuisine(cuisine) }
            )
          }
        }
      }
    }

    // Empty pantry helper banner when user has 0 products
    if (state.pantry.isEmpty()) {
      item(key = "empty_pantry_card") {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(BgCard)
            .padding(22.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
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
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(BgCard)
            .padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Text(
            text = str.noRecipesFound,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center
          )
          if (state.activeRecipeFilterCount > 0) {
            SecondaryGrayButton(
              text = str.resetFiltersBtn,
              onClick = vm::resetRecipeFilters,
              height = 42.dp
            )
          }
        }
      }
    } else {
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
      if (rest.isNotEmpty()) {
        item(key = "rest_eyebrow") {
          val sectionLabel = when {
            state.recipeSearch.isNotBlank() -> str.allDishesSection
            state.recipeSegment == RecipeSegment.READY_NOW -> str.alsoReadySection
            state.recipeSegment == RecipeSegment.ALMOST -> str.almostReadySection
            else -> str.allDishesSection
          }
          SectionEyebrow(
            text = sectionLabel,
            modifier = Modifier.padding(top = 4.dp)
          )
        }

        items(rest, key = { it.recipe.id }) { ev ->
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

@Composable
private fun QuickFilterChip(
  label: String,
  active: Boolean,
  leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .height(36.dp)
      .clip(RoundedCornerShape(11.dp))
      .background(if (active) TextPrimary else BgCard)
      .border(
        width = 1.dp,
        color = if (active) TextPrimary else LineRegular,
        shape = RoundedCornerShape(11.dp)
      )
      .clickable(onClick = onClick)
      .padding(horizontal = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    if (leadingIcon != null) {
      Icon(
        imageVector = leadingIcon,
        contentDescription = null,
        tint = if (active) OnAccentDark else TextSecondary,
        modifier = Modifier.size(14.dp)
      )
    }
    Text(
      text = label,
      fontFamily = InterFamily,
      fontSize = 13.sp,
      fontWeight = FontWeight.SemiBold,
      color = if (active) OnAccentDark else TextSecondary,
      maxLines = 1
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RecipeFilterBottomSheet(
  state: KitchenUiState,
  vm: KitchenViewModel,
  onDismiss: () -> Unit
) {
  val lang = state.language
  val str = stringsFor(lang)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = BgCard,
    contentColor = TextPrimary
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = str.filterSheetTitle,
          style = MaterialTheme.typography.titleLarge,
          color = TextPrimary
        )
        if (state.activeRecipeFilterCount > 0) {
          Text(
            text = str.resetFiltersBtn,
            fontFamily = InterFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = SoftGreenText,
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .clickable(onClick = vm::resetRecipeFilters)
              .padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }

      // 1. Sort Order
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionEyebrow(text = str.sortSectionLabel)
        RecipeSortOrder.entries.forEach { order ->
          val selected = state.recipeSortOrder == order
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(if (selected) SoftGreenBg else BgInput)
              .border(
                width = 1.dp,
                color = if (selected) AccentGreen.copy(alpha = 0.5f) else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
              )
              .clickable { vm.setRecipeSortOrder(order) }
              .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = order.title(lang),
              fontFamily = InterFamily,
              fontSize = 14.5.sp,
              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
              color = if (selected) SoftGreenText else TextPrimary,
              modifier = Modifier.weight(1f)
            )
            if (selected) {
              Icon(
                imageVector = SpizarniaIcons.Check,
                contentDescription = null,
                tint = AccentGreen,
                modifier = Modifier.size(18.dp)
              )
            }
          }
        }
      }

      // 2. Cooking Time
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionEyebrow(text = str.timeSectionLabel)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          RecipeTimeFilter.entries.forEach { tf ->
            val active = state.selectedTimeFilter == tf
            QuickFilterChip(
              label = tf.title(lang),
              active = active,
              onClick = { vm.setRecipeTimeFilter(tf) }
            )
          }
        }
      }

      // 3. Cuisine
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionEyebrow(text = str.cuisineSectionLabel)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          QuickFilterChip(
            label = RecipeCuisine.ALL.title(lang),
            active = state.selectedCuisines.isEmpty(),
            onClick = { vm.toggleRecipeCuisine(RecipeCuisine.ALL) }
          )
          RecipeCuisine.selectableCuisines.forEach { cuisine ->
            QuickFilterChip(
              label = cuisine.title(lang),
              active = cuisine in state.selectedCuisines,
              onClick = { vm.toggleRecipeCuisine(cuisine) }
            )
          }
        }
      }

      // 4. Meal Type
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionEyebrow(text = str.mealTypeSectionLabel)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          RecipeCategory.entries.forEach { cat ->
            QuickFilterChip(
              label = cat.title(lang),
              active = state.selectedCategory == cat,
              onClick = { vm.setRecipeCategoryFilter(cat) }
            )
          }
        }
      }

      PrimaryGreenButton(
        text = str.showFilteredDishesBtn(state.filteredEvaluations.size),
        onClick = onDismiss,
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 4.dp, bottom = 12.dp)
      )
    }
  }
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
      .clip(RoundedCornerShape(22.dp))
      .background(BgCard)
      .clickable(onClick = onClick)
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
        val topPromo = eval.details.mapNotNull { it.bestPromo }.maxByOrNull { it.discountPercent }
        if (eval.missingCount > 0 && topPromo != null) {
          DiscountBadge(percent = topPromo.discountPercent)
        }
      }
    }

    Column(
      modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 18.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Text(
        text = eval.recipe.title(lang),
        style = MaterialTheme.typography.titleLarge,
        color = TextPrimary
      )
      CustomRecipeBadge(recipe = eval.recipe, lang = lang)
      Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            imageVector = SpizarniaIcons.Clock,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(16.dp)
          )
          Text(
            text = str.minutesShort(eval.recipe.timeMinutes),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
          )
        }
        Text(
          text = str.servingsShort(eval.recipe.baseServings),
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary
        )
        Text(
          text = eval.recipe.cuisine.shortTitle(lang),
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary
        )
        Text(
          text = eval.recipe.category.title(lang),
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

/** "Family" or "My recipe" mark on a custom recipe; nothing for the built-in ones. */
@Composable
fun CustomRecipeBadge(recipe: Recipe, lang: AppLanguage, modifier: Modifier = Modifier) {
  if (!recipe.isCustom) return
  val str = stringsFor(lang)
  Row(
    modifier = modifier
      .clip(RoundedCornerShape(8.dp))
      .background(if (recipe.sharedWithFamily) SoftGreenBg else BgInput)
      .padding(horizontal = 8.dp, vertical = 3.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    if (recipe.sharedWithFamily) {
      Icon(
        imageVector = SpizarniaIcons.FamilyUsers,
        contentDescription = null,
        tint = SoftGreenText,
        modifier = Modifier.size(12.dp)
      )
    }
    Text(
      text = if (recipe.sharedWithFamily) str.badgeFamilyRecipe else str.badgeMyRecipe,
      fontFamily = InterFamily,
      fontSize = 11.sp,
      fontWeight = FontWeight.SemiBold,
      color = if (recipe.sharedWithFamily) SoftGreenText else TextSecondary,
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
      .clip(RoundedCornerShape(18.dp))
      .background(BgCard)
      .clickable(onClick = onClick)
      .padding(10.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    AsyncNetworkImage(
      url = eval.recipe.imageUrl,
      contentDescription = eval.recipe.title(lang),
      placeholderIconSize = 24.dp,
      modifier = Modifier
        .size(88.dp)
        .clip(RoundedCornerShape(12.dp))
    )

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Text(
        text = eval.recipe.title(lang),
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      CustomRecipeBadge(recipe = eval.recipe, lang = lang)
      val metaBase = "${str.minutesShort(eval.recipe.timeMinutes)} · ${eval.recipe.cuisine.shortTitle(lang)} · ${eval.recipe.category.title(lang)}"
      Text(
        text = metaBase,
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
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextTertiary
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
  vm: KitchenViewModel
) {
  val lang = state.language
  val str = stringsFor(lang)
  val haptics = LocalHapticFeedback.current
  val servings = state.openedRecipeServings
  val eval = remember(recipe, state.pantry, state.selectedStorePromos, servings) {
    KitchenEngine.evaluateRecipe(recipe, state.pantry, state.selectedStorePromos, servings)
  }

  var showSuggestDialog by remember { mutableStateOf(false) }
  var showEditor by remember(recipe.id) { mutableStateOf(false) }
  var showDeleteConfirm by remember(recipe.id) { mutableStateOf(false) }
  var showOfferDialog by remember(recipe.id) { mutableStateOf(false) }
  var showPrepAsk by remember(recipe.id) { mutableStateOf(false) }
  // A dish that needs preparing ahead asks "is it done?" first, unless its session is already on.
  val startCooking: () -> Unit = {
    val continuing = state.cookingSession?.recipeId == recipe.id
    if (recipe.prepAhead.isNotEmpty() && !continuing) showPrepAsk = true else vm.openCookingSteps()
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(bottom = 130.dp)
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
          modifier = Modifier.fillMaxSize()
        )

        val context = LocalContext.current
        val photoCredit = remember(recipe.imageUrl) { PhotoCredits.captionFor(context, recipe.imageUrl) }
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          CircleIconButton(
            icon = SpizarniaIcons.ChevronLeft,
            contentDescription = str.cancelBtn,
            onClick = vm::closeRecipe,
            backgroundColor = BgPrimary.copy(alpha = 0.90f),
            iconTint = TextPrimary
          )
          CircleIconButton(
            icon = if (recipe.isFavorite) SpizarniaIcons.HeartFilled else SpizarniaIcons.HeartOutline,
            contentDescription = str.favoriteDishesRow,
            onClick = { vm.toggleFavorite(recipe.id) },
            backgroundColor = BgPrimary.copy(alpha = 0.90f),
            iconTint = if (recipe.isFavorite) AccentGreen else TextPrimary
          )
        }
      }

      // Overlapping rounded-top-24dp sheet body
      Column(
        modifier = Modifier
          .offset(y = (-24).dp)
          .fillMaxWidth()
          .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
          .background(BgPrimary)
          .padding(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
      ) {
        // Title + Time & Readiness pills
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = recipe.title(lang),
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary
          )
          CustomRecipeBadge(recipe = recipe, lang = lang)
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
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

        // Servings Stepper Card (#141414, radius 16dp)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BgCard)
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = str.servingsLabel,
            fontFamily = InterFamily,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Box(
              modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(BgInput)
                .clickable { vm.setOpenedRecipeServings(servings - 1) },
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = SpizarniaIcons.Minus,
                contentDescription = null,
                tint = TextPrimary,
                modifier = Modifier.size(20.dp)
              )
            }
            Text(
              text = servings.toString(),
              fontFamily = ManropeFamily,
              fontSize = 18.sp,
              fontWeight = FontWeight.ExtraBold,
              color = TextPrimary,
              textAlign = TextAlign.Center,
              modifier = Modifier.width(40.dp)
            )
            Box(
              modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(BgInput)
                .clickable { vm.setOpenedRecipeServings(servings + 1) },
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = SpizarniaIcons.Plus,
                contentDescription = null,
                tint = TextPrimary,
                modifier = Modifier.size(20.dp)
              )
            }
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
            val inShopping = !isAvailable && KitchenEngine.findActiveShoppingMatch(
              shopping = state.shoppingList,
              ingredientId = detail.recipeIngredient.ingredientId,
              namePl = detail.recipeIngredient.namePl,
              nameUk = detail.recipeIngredient.nameUk
            ) != null
            val ingName = detail.recipeIngredient.displayName(lang)

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .clip(RoundedCornerShape(10.dp))
                .then(
                  if (!isAvailable) {
                    Modifier.clickable {
                      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      vm.toggleRecipeIngredientInShopping(detail)
                    }
                  } else {
                    Modifier
                  }
                )
                .padding(vertical = 7.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                if (isAvailable) {
                  Box(
                    modifier = Modifier.size(34.dp),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(
                      imageVector = SpizarniaIcons.Check,
                      contentDescription = null,
                      tint = AccentGreen,
                      modifier = Modifier.size(18.dp)
                    )
                  }
                } else {
                  Box(
                    modifier = Modifier
                      .size(34.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .background(if (inShopping) SoftGreenBg else BgInput)
                      .border(
                        width = 1.dp,
                        color = if (inShopping) AccentGreen.copy(alpha = 0.45f) else LineRegular,
                        shape = RoundedCornerShape(10.dp)
                      ),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(
                      imageVector = if (inShopping) SpizarniaIcons.Check else SpizarniaIcons.Plus,
                      contentDescription = if (inShopping) {
                        str.removeIngredientFromListContentDesc(ingName)
                      } else {
                        str.addIngredientToListContentDesc(ingName)
                      },
                      tint = if (inShopping) AccentGreen else TextPrimary,
                      modifier = Modifier.size(17.dp)
                    )
                  }
                }
                Column(modifier = Modifier.padding(end = 8.dp)) {
                  Text(
                    text = ingName,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isAvailable || inShopping) TextPrimary else TextSecondary
                  )
                  val promo = detail.bestPromo
                  val subLine = when {
                    !isAvailable && inShopping && promo != null ->
                      "${str.inShoppingBadge} · ${state.selectedStore.name}: ${KitchenEngine.formatPln(promo.promoPrice)}"
                    !isAvailable && inShopping ->
                      str.inShoppingBadge
                    !isAvailable && promo != null ->
                      "${state.selectedStore.name}: ${KitchenEngine.formatPln(promo.promoPrice)}"
                    else -> null
                  }
                  if (subLine != null) {
                    Text(
                      text = subLine,
                      fontFamily = InterFamily,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.SemiBold,
                      color = SoftGreenText
                    )
                  }
                }
              }

              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                if (!isAvailable && detail.bestPromo != null) {
                  DiscountBadge(percent = detail.bestPromo.discountPercent, compact = true)
                }
                Text(
                  text = KitchenEngine.formatQty(detail.neededQty, detail.recipeIngredient.unit, lang),
                  style = MaterialTheme.typography.bodyMedium,
                  color = TextSecondary
                )
              }
            }
            if (idx < eval.details.lastIndex) {
              HorizontalDivider(thickness = 1.dp, color = LineSubtle)
            }
          }
        }

        // Secondary action if missing ingredients exist
        if (eval.missingCount > 0) {
          val remainingMissingCount = eval.details.count { d ->
            d.missingQty > 0.0 && KitchenEngine.findActiveShoppingMatch(
              shopping = state.shoppingList,
              ingredientId = d.recipeIngredient.ingredientId,
              namePl = d.recipeIngredient.namePl,
              nameUk = d.recipeIngredient.nameUk
            ) == null
          }
          if (remainingMissingCount > 0) {
            SecondaryGrayButton(
              text = str.addMissingToListBtn(remainingMissingCount),
              leadingIcon = SpizarniaIcons.Plus,
              onClick = { vm.addMissingFromRecipeToShopping(recipe, servings) },
              modifier = Modifier.fillMaxWidth()
            )
          } else {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(SoftGreenBg)
                .border(1.dp, AccentGreen.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .clickable { vm.selectTab(AppTab.SHOPPING) }
                .padding(horizontal = 16.dp),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                imageVector = SpizarniaIcons.Check,
                contentDescription = null,
                tint = SoftGreenText,
                modifier = Modifier.size(18.dp)
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = str.allMissingInListBtn(eval.missingCount),
                fontFamily = InterFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = SoftGreenText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }

        if (recipe.isCustom) {
          Row(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
          ) {
            Text(
              text = str.editRecipeBtn,
              fontFamily = InterFamily,
              fontSize = 14.sp,
              fontWeight = FontWeight.SemiBold,
              color = TextSecondary,
              textDecoration = TextDecoration.Underline,
              modifier = Modifier
                .clickable { showEditor = true }
                .padding(vertical = 6.dp)
            )
            Text(
              text = str.deleteCustomRecipeBtn,
              fontFamily = InterFamily,
              fontSize = 14.sp,
              fontWeight = FontWeight.SemiBold,
              color = TextTertiary,
              textDecoration = TextDecoration.Underline,
              modifier = Modifier
                .clickable { showDeleteConfirm = true }
                .padding(vertical = 6.dp)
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
            Text(
              text = if (submission == null) str.offerRecipeBtn else str.offerRecipeAgainBtn,
              fontFamily = InterFamily,
              fontSize = 14.sp,
              fontWeight = FontWeight.SemiBold,
              color = SoftGreenText,
              textDecoration = TextDecoration.Underline,
              modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clickable { showOfferDialog = true }
                .padding(vertical = 6.dp)
            )
          }
        } else {
          Text(
            text = str.suggestChangeCta,
            fontFamily = InterFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextTertiary,
            textDecoration = TextDecoration.Underline,
            modifier = Modifier
              .align(Alignment.CenterHorizontally)
              .clickable { showSuggestDialog = true }
              .padding(vertical = 6.dp)
          )
        }
      }
    }

    if (showEditor) {
      CustomRecipeEditorSheet(
        lang = lang,
        initial = recipe,
        hasFamily = FamilyCode.isValid(state.familyCode),
        onDismiss = { showEditor = false },
        onNotice = vm::showNotice,
        onSave = { draft, photo ->
          vm.saveCustomRecipe(draft, photo)
          showEditor = false
        }
      )
    }

    if (showOfferDialog) {
      OfferRecipeDialog(
        recipe = recipe,
        lang = lang,
        isSending = state.isSubmittingRecipe,
        onDismiss = { showOfferDialog = false },
        onEdit = {
          showOfferDialog = false
          showEditor = true
        },
        onSend = {
          vm.offerRecipeForEveryone(recipe.id, consent = true)
          showOfferDialog = false
        }
      )
    }

    if (showDeleteConfirm) {
      val sharedInFamily = recipe.sharedWithFamily && FamilyCode.isValid(state.familyCode)
      AlertDialog(
        onDismissRequest = { showDeleteConfirm = false },
        containerColor = BgCard,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text(str.deleteRecipeConfirmTitle, style = MaterialTheme.typography.titleLarge) },
        text = { Text(if (sharedInFamily) str.deleteSharedRecipeConfirmBody else str.deleteRecipeConfirmBody) },
        confirmButton = {
          PrimaryGreenButton(
            text = str.deleteBtn,
            onClick = {
              showDeleteConfirm = false
              vm.deleteCustomRecipe(recipe.id)
            },
            height = 44.dp
          )
        },
        dismissButton = {
          SecondaryGrayButton(text = str.cancelBtn, onClick = { showDeleteConfirm = false }, height = 44.dp)
        }
      )
    }

    if (showPrepAsk) {
      PrepAheadSheet(
        items = recipe.prepAhead,
        lang = lang,
        onStart = {
          showPrepAsk = false
          vm.openCookingSteps()
        },
        onRemind = {
          showPrepAsk = false
          vm.schedulePrepReminder(recipe)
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
          CommunityClient.SuggestionKind.OTHER
        ),
        onDismiss = { showSuggestDialog = false },
        onSend = { kind, text ->
          vm.submitSuggestion(kind, text, recipe.id)
          showSuggestDialog = false
        }
      )
    }

    // Sticky Bottom Primary Action Bar
    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .background(BgPrimary)
        .navigationBarsPadding()
    ) {
      HorizontalDivider(thickness = 1.dp, color = LineSubtle)
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        PrimaryGreenButton(
          text = str.startCookingBtn,
          onClick = startCooking,
          height = 54.dp,
          modifier = Modifier.fillMaxWidth()
        )
        Text(
          text = str.deductsAfterCookingHint,
          style = MaterialTheme.typography.bodySmall,
          color = TextTertiary,
          textAlign = TextAlign.Center
        )
      }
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
      .clip(RoundedCornerShape(18.dp))
      .background(SoftGreenBg)
      .border(1.dp, AccentGreen.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(
      imageVector = CookingIcons.Timer,
      contentDescription = null,
      tint = SoftGreenText,
      modifier = Modifier.size(26.dp)
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = str.resumeCookingBanner(recipe.title(lang), step),
        fontFamily = InterFamily,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      if (next != null) {
        val label = next.label(lang).ifBlank { str.timerDefaultLabel(next.stepIndex + 1) }
        Text(
          text = "${str.resumeCookingTimers(session.timers.size)} · $label ${CookingTimers.formatClock(CookingTimers.remainingMs(next, now))}",
          fontFamily = InterFamily,
          fontSize = 13.sp,
          color = SoftGreenText
        )
      }
    }
    Icon(
      imageVector = SpizarniaIcons.ChevronRight,
      contentDescription = null,
      tint = SoftGreenText,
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
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .background(BgCard)
      .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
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
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(
      imageVector = CookingIcons.Timer,
      contentDescription = null,
      tint = SoftGreenText,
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
      fontFamily = InterFamily,
      fontSize = 13.sp,
      fontWeight = FontWeight.SemiBold,
      color = SoftGreenText
    )
  }
}

/**
 * "Чи зроблено?" before cooking a dish that needs preparing ahead: start anyway, be reminded in N h
 * (the longest lead time), or cancel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrepAheadSheet(
  items: List<PrepAhead>,
  lang: AppLanguage,
  onStart: () -> Unit,
  onRemind: () -> Unit,
  onDismiss: () -> Unit
) {
  val str = stringsFor(lang)
  val lead = PrepAheadPlan.leadMinutes(items)
  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = BgCard) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Text(text = str.prepAheadAskTitle, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
      Text(text = str.prepAheadAskBody, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
      for (item in items.sortedByDescending { it.minutesBefore }) {
        PrepAheadRow(item, lang)
      }
      Spacer(Modifier.height(4.dp))
      PrimaryGreenButton(text = str.prepAheadYesBtn, onClick = onStart, height = 54.dp, modifier = Modifier.fillMaxWidth())
      if (lead != null) {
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

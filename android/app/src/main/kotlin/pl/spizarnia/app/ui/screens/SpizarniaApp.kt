package pl.spizarnia.app.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import pl.spizarnia.app.data.FamilyCode
import pl.spizarnia.app.domain.TimerAlarms
import pl.spizarnia.app.ui.AppTab
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.SnackbarMessage
import pl.spizarnia.app.ui.components.LocalClearLabel
import pl.spizarnia.app.ui.components.UndoToastOverlay
import pl.spizarnia.app.ui.components.Dims
import pl.spizarnia.app.ui.components.LoadingScreen
import pl.spizarnia.app.ui.components.SpizarniaIcons
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

@Composable
fun SpizarniaApp(
  vm: KitchenViewModel = viewModel(),
  /** False while the iPhone's keyboard is open: the bottom bars would stand on top of it (on Android it covers them). */
  showBottomBars: Boolean = true
) {
  val state by vm.uiState.collectAsStateWithLifecycle()

  // While the app is on screen, fetch the family's changes now and once a minute.
  LifecycleStartEffect(vm) {
    vm.onAppForeground()
    onStopOrDispose { vm.onAppBackground() }
  }

  // One toast at a time: a newer message replaces the one on screen and restarts its countdown.
  var activeToast by remember { mutableStateOf<SnackbarMessage?>(null) }
  LaunchedEffect(vm) {
    vm.snackbarEvents.collect { evt -> activeToast = evt }
  }

  // Keep the screen awake in "Я в магазині" and in the cooking mode, each behind its own setting;
  // the flag is cleared as soon as the user leaves.
  val view = LocalView.current
  val keepAwakeActive = (state.isInStoreModeOpen && state.keepScreenOn) ||
    (state.isCookingStepsOpen && state.keepScreenOnCooking)
  DisposableEffect(keepAwakeActive) {
    val window = (view.context as? Activity)?.window
    if (keepAwakeActive) {
      window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    onDispose {
      window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
  }

  val interceptBack = state.activeScannerMode != null ||
    state.activeCatalogTarget != null ||
    state.isCookingStepsOpen ||
    state.openedRecipeId != null ||
    state.promoForDishesSheet != null ||
    state.isInStoreModeOpen ||
    state.isProfileOpen ||
    state.activeTab != AppTab.COOK

  BackHandler(enabled = interceptBack && !state.showOnboarding) {
    vm.handleSystemBack()
  }

  // The first screen takes long enough to draw for a fade started with it to be over before it is
  // seen, so the loading screen stays until that first frame is out.
  var isFirstScreenDrawn by remember { mutableStateOf(state.isLoaded) }
  LaunchedEffect(state.isLoaded) {
    if (!state.isLoaded) return@LaunchedEffect
    withFrameNanos { }
    isFirstScreenDrawn = true
  }

  Box(modifier = Modifier.fillMaxSize()) {
    if (state.isLoaded) {
      CompositionLocalProvider(LocalClearLabel provides stringsFor(state.language).clearFieldBtn) {
        LoadedApp(
          state = state,
          vm = vm,
          showBottomBars = showBottomBars,
          activeToast = activeToast,
          onToastDismiss = { activeToast = null }
        )
      }
    }
    // Over the first screen, so that it fades into it instead of blinking out.
    AnimatedVisibility(visible = !isFirstScreenDrawn, enter = EnterTransition.None, exit = fadeOut(tween(250))) {
      LoadingScreen()
    }
  }
}

/** Everything there is once the kitchen is read from the database. */
@Composable
private fun LoadedApp(
  state: KitchenUiState,
  vm: KitchenViewModel,
  showBottomBars: Boolean,
  activeToast: SnackbarMessage?,
  onToastDismiss: () -> Unit
) {
  if (state.showOnboarding) {
    OnboardingScreen(
      initialLanguage = state.language,
      initialStoreId = state.selectedStoreId,
      stores = state.stores,
      onComplete = vm::completeOnboarding
    )
    return
  }

  val str = stringsFor(state.language)
  // Back from a dish, the profile or the scanner, a tab stands where it was left.
  val tabStates = rememberSaveableStateHolder()
  // The recipe being written: its id, blank for a new one. Kept here, over the screens, so that
  // neither a turned phone nor the camera taking the app's place loses it.
  var editedRecipeId by rememberSaveable { mutableStateOf<String?>(null) }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
  ) {
    val activeRecipe = state.openedRecipe
    when {
      state.activeScannerMode != null -> {
        ScannerScreen(state = state, vm = vm)
      }
      state.activeCatalogTarget != null -> {
        ProductCatalogScreen(state = state, vm = vm, showFooter = showBottomBars)
      }
      state.isCookingStepsOpen && activeRecipe != null -> {
        CookingModeScreen(recipe = activeRecipe, state = state, vm = vm)
      }
      activeRecipe != null -> {
        RecipeDetailScreen(recipe = activeRecipe, state = state, vm = vm, onEdit = { editedRecipeId = activeRecipe.id })
      }
      state.isProfileOpen -> {
        ProfileScreen(state = state, vm = vm, onNewRecipe = { editedRecipeId = "" })
      }
      state.isInStoreModeOpen -> {
        InStoreModeScreen(state = state, vm = vm)
      }
      else -> {
        // 4 Main Tabs + Custom 84dp Bottom Navigation
        Box(
          modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
        ) {
          tabStates.SaveableStateProvider(state.activeTab.name) {
            when (state.activeTab) {
              AppTab.COOK -> RecipesScreen(state = state, vm = vm)
              AppTab.PANTRY -> PantryScreen(state = state, vm = vm)
              AppTab.SHOPPING -> ShoppingScreen(state = state, vm = vm)
              AppTab.PROMOS -> PromosScreen(state = state, vm = vm)
            }
          }

          if (showBottomBars) SpizarniaBottomNavBar(
            activeTab = state.activeTab,
            shoppingBadgeCount = state.uncheckedShoppingCount,
            cookLabel = str.tabCook,
            pantryLabel = str.tabPantry,
            shoppingLabel = str.tabShopping,
            promosLabel = str.tabPromos,
            onSelect = vm::selectTab,
            modifier = Modifier.align(Alignment.BottomCenter)
          )
        }
      }
    }

    // While a dish is cooked the sheet waits, with everything written in it.
    val editorStates = rememberSaveableStateHolder()
    editedRecipeId?.takeIf { !state.isCookingStepsOpen }?.let { id ->
      val initial = state.recipes.firstOrNull { it.id == id }
      val key = "recipe-editor"
      fun close() {
        editedRecipeId = null
        editorStates.removeState(key)
      }
      // Deleted meanwhile by someone in the family: what is written becomes a new recipe.
      editorStates.SaveableStateProvider(key) {
        CustomRecipeEditorSheet(
          lang = state.language,
          initial = initial,
          hasFamily = FamilyCode.isValid(state.familyCode),
          onDismiss = ::close,
          onNotice = vm::showNotice,
          onSave = { draft, photo ->
            vm.saveCustomRecipe(draft, photo)
            close()
          }
        )
      }
    }

    // A finished cooking timer rings over whatever screen is open; the earliest first, the rest wait.
    // After 5 minutes without a reaction it goes quiet and stays "finished" in the dock.
    val cookingNow = rememberCookingClock(active = state.cookingSession?.timers?.isNotEmpty() == true)
    val ringing = TimerAlarms.ringing(state.cookingSession, cookingNow)
    // One sound at a time: on screen the alert rings; away, the notification does (unless
    // notifications are off: then the alert keeps ringing as the only way to be heard).
    val notificationsOn = rememberNotificationsEnabled()
    ringing.firstOrNull()?.let { timer ->
      CookingTimerAlert(
        timer = timer,
        dish = state.cookingRecipe?.title(state.language).orEmpty(),
        ringStart = TimerAlarms.ringStartedAt(timer, cookingNow) ?: timer.endsAtEpochMs,
        isReminder = TimerAlarms.isReminderRing(timer, cookingNow),
        ringInBackground = !notificationsOn,
        waiting = ringing.size - 1,
        lang = state.language,
        onStop = { vm.dismissCookingTimer(timer.id) },
        onPlusMinute = { vm.addCookingTimerMinute(timer.id) },
        onOpenStep = {
          vm.dismissCookingTimer(timer.id)
          // As from the notification: the scanner or the catalogue closes, or it would hide the step.
          vm.handleLaunchRequest(KitchenViewModel.LaunchRequest.Cooking(timer.stepIndex))
        }
      )
    }

    // Telegram-style undo toast at the bottom, right above the navigation bar or the screen's
    // sticky button, so it never covers what the user is about to tap.
    UndoToastOverlay(
      event = activeToast,
      onDismiss = onToastDismiss,
      closeContentDescription = str.closeBtn,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .navigationBarsPadding()
        .imePadding()
        .padding(start = Dims.Screen, end = Dims.Screen, bottom = toastBottomOffset(state))
    )
  }
}

/** Distance from the bottom edge (above the navigation bar inset) that clears each screen's controls. */
private fun toastBottomOffset(state: KitchenUiState): Dp {
  val onMainTabs = state.activeScannerMode == null &&
    state.activeCatalogTarget == null &&
    state.openedRecipe == null &&
    !state.isProfileOpen &&
    !state.isInStoreModeOpen
  return when {
    onMainTabs && state.activeTab == AppTab.SHOPPING && state.shoppingList.isNotEmpty() -> Dims.BottomNav + Dims.ActionBar + 12.dp
    onMainTabs -> Dims.BottomNav + 12.dp
    state.activeScannerMode != null || state.activeCatalogTarget != null -> Dims.ActionBar + 12.dp
    // Recipe card: its sticky "start cooking" bar is ~108 dp tall.
    state.openedRecipe != null && !state.isCookingStepsOpen -> 116.dp
    // Cooking mode: above its 64 dp step buttons and the timers dock.
    state.isCookingStepsOpen -> if (state.cookingSession?.timers?.isNotEmpty() == true) 150.dp else 96.dp
    state.isInStoreModeOpen -> Dims.ActionBar + 12.dp
    else -> 20.dp
  }
}

@Composable
private fun SpizarniaBottomNavBar(
  activeTab: AppTab,
  shoppingBadgeCount: Int,
  cookLabel: String,
  pantryLabel: String,
  shoppingLabel: String,
  promosLabel: String,
  onSelect: (AppTab) -> Unit,
  modifier: Modifier = Modifier
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(BgPrimary)
      .navigationBarsPadding()
  ) {
    HorizontalDivider(thickness = 1.dp, color = LineSubtle)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(Dims.BottomNav - 1.dp)
        .padding(horizontal = 8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      BottomNavItem(
        icon = SpizarniaIcons.CookPot,
        label = cookLabel,
        selected = activeTab == AppTab.COOK,
        badgeCount = 0,
        onClick = { onSelect(AppTab.COOK) },
        modifier = Modifier.weight(1f)
      )
      BottomNavItem(
        icon = SpizarniaIcons.PantryJar,
        label = pantryLabel,
        selected = activeTab == AppTab.PANTRY,
        badgeCount = 0,
        onClick = { onSelect(AppTab.PANTRY) },
        modifier = Modifier.weight(1f)
      )
      BottomNavItem(
        icon = SpizarniaIcons.ShoppingCart,
        label = shoppingLabel,
        selected = activeTab == AppTab.SHOPPING,
        badgeCount = shoppingBadgeCount,
        onClick = { onSelect(AppTab.SHOPPING) },
        modifier = Modifier.weight(1f)
      )
      BottomNavItem(
        icon = SpizarniaIcons.PromoTag,
        label = promosLabel,
        selected = activeTab == AppTab.PROMOS,
        badgeCount = 0,
        onClick = { onSelect(AppTab.PROMOS) },
        modifier = Modifier.weight(1f)
      )
    }
  }
}

@Composable
private fun BottomNavItem(
  icon: ImageVector,
  label: String,
  selected: Boolean,
  badgeCount: Int,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val interactionSource = remember { MutableInteractionSource() }
  Column(
    modifier = modifier
      .fillMaxHeight()
      .selectable(
        selected = selected,
        interactionSource = interactionSource,
        indication = null,
        role = Role.Tab,
        onClick = onClick
      ),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Box {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (selected) AccentGreen else TextTertiary,
        modifier = Modifier.size(24.dp)
      )
      if (badgeCount > 0) {
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(x = 9.dp, y = (-5).dp)
            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
            .clip(CircleShape)
            .background(TextPrimary)
            .padding(horizontal = 4.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = if (badgeCount > 99) "99+" else badgeCount.toString(),
            fontFamily = ManropeFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = OnAccentDark
          )
        }
      }
    }
    Spacer(Modifier.height(4.dp))
    BasicText(
      text = label,
      style = TextStyle(
        fontFamily = InterFamily,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        color = if (selected) TextPrimary else TextTertiary
      ),
      maxLines = 1,
      softWrap = false,
      // With the largest system font a label is made to fit instead of losing its end.
      autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = 0.5.sp)
    )
  }
}

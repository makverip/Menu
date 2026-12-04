package pl.spizarnia.app.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import pl.spizarnia.app.ui.AppTab
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.components.SpizarniaIcons
import pl.spizarnia.app.ui.components.SpizarniaJarLogoTile
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

@Composable
fun SpizarniaApp(
  vm: KitchenViewModel = viewModel()
) {
  val state by vm.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(vm) {
    vm.snackbarEvents.collect { evt ->
      snackbarHostState.currentSnackbarData?.dismiss()
      val res = snackbarHostState.showSnackbar(
        message = evt.text,
        actionLabel = evt.actionLabel,
        duration = SnackbarDuration.Short
      )
      if (res == SnackbarResult.ActionPerformed) {
        evt.onAction?.invoke()
      }
    }
  }

  // Keep screen awake ONLY when user enters "Я в магазині" and setting is enabled
  val view = LocalView.current
  val keepAwakeActive = state.isInStoreModeOpen && state.keepScreenOn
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

  if (!state.isLoaded) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(BgPrimary),
      contentAlignment = Alignment.Center
    ) {
      SpizarniaJarLogoTile(tileSize = 76.dp, cornerRadius = 22.dp)
    }
    return
  }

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
        ProductCatalogScreen(state = state, vm = vm)
      }
      state.isCookingStepsOpen && activeRecipe != null -> {
        CookingStepsScreen(recipe = activeRecipe, state = state, vm = vm)
      }
      activeRecipe != null -> {
        RecipeDetailScreen(recipe = activeRecipe, state = state, vm = vm)
      }
      state.isProfileOpen -> {
        ProfileScreen(state = state, vm = vm)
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
          when (state.activeTab) {
            AppTab.COOK -> RecipesScreen(state = state, vm = vm)
            AppTab.PANTRY -> PantryScreen(state = state, vm = vm)
            AppTab.SHOPPING -> ShoppingScreen(state = state, vm = vm)
            AppTab.PROMOS -> PromosScreen(state = state, vm = vm)
          }

          SpizarniaBottomNavBar(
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

    // Subtle monochrome snackbar at top so it never covers bottom primary buttons
    SnackbarHost(
      hostState = snackbarHostState,
      modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(horizontal = 20.dp, vertical = 12.dp)
    ) { data ->
      Snackbar(
        containerColor = BgInput,
        contentColor = TextPrimary,
        actionColor = AccentGreen,
        shape = RoundedCornerShape(14.dp),
        snackbarData = data
      )
    }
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
        .height(70.dp)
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
      .clickable(
        interactionSource = interactionSource,
        indication = null,
        onClick = onClick
      ),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Box {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (selected) AccentGreen else TextTertiary,
        modifier = Modifier.size(23.dp)
      )
      if (badgeCount > 0) {
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(x = 7.dp, y = (-4).dp)
            .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
            .clip(CircleShape)
            .background(TextPrimary)
            .padding(horizontal = 4.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = if (badgeCount > 99) "99+" else badgeCount.toString(),
            fontFamily = ManropeFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            color = OnAccentDark
          )
        }
      }
    }
    Spacer(Modifier.height(4.dp))
    Text(
      text = label,
      fontFamily = InterFamily,
      fontSize = 12.sp,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
      color = if (selected) TextPrimary else TextTertiary,
      maxLines = 1
    )
  }
}

package pl.spizarnia.app.ui.screens

import androidx.compose.ui.semantics.Role
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalUriHandler
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import pl.spizarnia.app.data.FamilyCode
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.*
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.data.CommunityClient
import pl.spizarnia.app.domain.LoyaltyCards
import pl.spizarnia.app.reminders.PantryReminderScheduler
import pl.spizarnia.app.reminders.PromoAlertScheduler
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

private enum class PushTarget {
  PANTRY,
  PROMOS
}

private enum class ProfileSubView {
  MAIN,
  FAVORITES,
  HISTORY,
  MY_RECIPES,
  LICENSES
}

@Composable
fun ProfileScreen(
  state: KitchenUiState,
  vm: KitchenViewModel,
  onNewRecipe: () -> Unit
) {
  val lang = state.language
  val str = stringsFor(lang)
  var isAskingReset by remember { mutableStateOf(false) }
  if (isAskingReset) {
    AppDialog(
      title = str.resetLearningAsk,
      text = str.resetLearningAskBody,
      confirmText = str.resetLearningRow,
      confirmDanger = true,
      onConfirm = {
        isAskingReset = false
        vm.resetLearning()
      },
      dismissText = str.cancelBtn,
      onDismiss = { isAskingReset = false }
    )
  }
  val context = LocalContext.current
  val uriHandler = LocalUriHandler.current

  var subView by remember { mutableStateOf(ProfileSubView.MAIN) }
  // Kept here, so "back" from a page of the profile returns to the row it was opened from.
  val mainScroll = rememberScrollState()
  var showJoinDialog by remember { mutableStateOf(false) }
  var showLeaveDialog by remember { mutableStateOf(false) }
  var showSuggestDialog by remember { mutableStateOf(false) }
  var showStoreSheet by remember { mutableStateOf(false) }
  var showLangSheet by remember { mutableStateOf(false) }
  var pendingPushTarget by remember { mutableStateOf(PushTarget.PANTRY) }

  // Android 13+ asks for the notification permission only when the user turns a reminder on.
  val askPushPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    if (granted) {
      when (pendingPushTarget) {
        PushTarget.PANTRY -> vm.setRemindersPush(true)
        PushTarget.PROMOS -> vm.setPromoAlertsPush(true)
      }
    } else {
      vm.showNotice(str.toastPushDenied)
    }
  }

  if (subView != ProfileSubView.MAIN) {
    // The system "back" does what the arrow does: one level up, not out of the profile.
    BackHandler { subView = ProfileSubView.MAIN }
    if (subView == ProfileSubView.LICENSES) LicensesSubScreen(lang, onBack = { subView = ProfileSubView.MAIN })
    else ProfileLibrarySubScreen(
      subView = subView,
      state = state,
      vm = vm,
      onBack = { subView = ProfileSubView.MAIN }
    )
    return
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
      .statusBarsPadding()
      .navigationBarsPadding()
  ) {
    SubScreenHeader(
      title = str.profileTitle,
      backDescription = str.backBtn,
      onBack = { vm.setProfileOpen(false) }
    )
    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(mainScroll)
        .padding(horizontal = Dims.Screen)
        .padding(bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // 1. Shared pantry
      AppCard(spacing = 16.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(44.dp)
              .clip(AppShapes.Control)
              .background(BgOnCard),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = SpizarniaIcons.FamilyUsers,
              contentDescription = null,
              tint = TextPrimary,
              modifier = Modifier.size(22.dp)
            )
          }
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = str.sharedPantryTitle, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(text = str.sharedPantrySubtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
          }
        }

        val hasFamily = FamilyCode.isValid(state.familyCode)
        val displayCode = FamilyCode.format(state.familyCode)
        if (hasFamily) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(AppShapes.Control)
              .background(BgOnCard)
              .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            Text(text = str.yourFamilyCodeLabel, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            // Always one line: shrinks only on very narrow screens or with a large system font.
            BasicText(
              text = displayCode,
              style = TextStyle(
                fontFamily = ManropeFamily,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                color = TextPrimary
              ),
              maxLines = 1,
              softWrap = false,
              autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 20.sp, stepSize = 1.sp)
            )
          }
        }
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          val busy = state.isSyncingFamily
          PrimaryGreenButton(
            text = if (busy) "" else if (hasFamily) str.shareCodeBtn else str.createFamilyBtn,
            enabled = !busy,
            onClick = {
              if (hasFamily) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_TEXT, str.familyShareMessage(displayCode))
                }
                context.startActivity(Intent.createChooser(intent, str.shareCodeBtn))
              } else {
                vm.createFamily()
              }
            },
            modifier = Modifier.fillMaxWidth()
          )
          if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = TextPrimary)
          }
        }
        if (hasFamily && state.isFamilyOutOfSync) {
          Text(text = str.familyOutOfSync, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        TextLinkButton(
          text = str.haveCodeJoinBtn,
          onClick = { showJoinDialog = true },
          modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        if (hasFamily) {
          TextLinkButton(
            text = str.leaveFamilyBtn,
            onClick = { showLeaveDialog = true },
            modifier = Modifier.align(Alignment.CenterHorizontally)
          )
        }
      }

      // 2. Settings
      ProfileGroup {
        ProfileActionRow(
          icon = SpizarniaIcons.Storefront,
          title = str.myStoreRow,
          trailingValue = state.selectedStore.name,
          onClick = { showStoreSheet = true }
        )
        HorizontalDivider(thickness = 1.dp, color = LineRegular)
        ProfileActionRow(
          icon = SpizarniaIcons.Globe,
          title = str.languageRow,
          trailingValue = state.language.displayName,
          onClick = { showLangSheet = true }
        )
        HorizontalDivider(thickness = 1.dp, color = LineRegular)
        ProfileSwitchRow(
          icon = SpizarniaIcons.PhoneScreen,
          title = str.keepScreenOnRow,
          hint = str.keepScreenOnHint,
          checked = state.keepScreenOn,
          onToggle = { vm.setKeepScreenOn(!state.keepScreenOn) }
        )
        HorizontalDivider(thickness = 1.dp, color = LineRegular)
        ProfileSwitchRow(
          icon = SpizarniaIcons.CookPot,
          title = str.keepScreenOnCookingRow,
          hint = str.keepScreenOnCookingHint,
          checked = state.keepScreenOnCooking,
          onToggle = { vm.setKeepScreenOnCooking(!state.keepScreenOnCooking) }
        )
      }

      // 3. Questions about products that have lain long, and how many people the times are scaled for
      ProfileGroup {
        ProfileSwitchRow(
          icon = SpizarniaIcons.Clock,
          title = str.remindersRow,
          hint = str.remindersHint,
          checked = state.remindersInApp,
          onToggle = { vm.setRemindersInApp(!state.remindersInApp) }
        )
        if (state.remindersInApp) {
          if (PantryReminderScheduler.isSupported) {
            HorizontalDivider(thickness = 1.dp, color = LineRegular)
            ProfileSwitchRow(
              icon = SpizarniaIcons.PhoneScreen,
              title = str.pushRow,
              hint = str.pushHint,
              checked = state.remindersPush,
              onToggle = {
                when {
                  state.remindersPush -> vm.setRemindersPush(false)
                  PantryReminderScheduler.canPost(context) -> vm.setRemindersPush(true)
                  else -> {
                    pendingPushTarget = PushTarget.PANTRY
                    askPushPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                  }
                }
              }
            )
            if (state.remindersPush) {
              HorizontalDivider(thickness = 1.dp, color = LineRegular)
              ProfileStepperRow(
                icon = SpizarniaIcons.Clock,
                title = str.pushHourRow,
                value = "${state.remindersHour}:00",
                canDecrement = state.remindersHour > 8,
                canIncrement = state.remindersHour < 21,
                onChange = { vm.setRemindersHour(state.remindersHour + it) }
              )
            }
          }
          HorizontalDivider(thickness = 1.dp, color = LineRegular)
          ProfileStepperRow(
            icon = SpizarniaIcons.FamilyUsers,
            title = str.householdRow,
            hint = str.householdHint,
            value = state.householdSize.toString(),
            canDecrement = state.householdSize > 1,
            canIncrement = state.householdSize < 5,
            onChange = { vm.setHouseholdSize(state.householdSize + it) }
          )
          if (state.usageLog.isNotEmpty()) {
            HorizontalDivider(thickness = 1.dp, color = LineRegular)
            ProfileActionRow(
              icon = SpizarniaIcons.Refresh,
              title = str.resetLearningRow,
              trailingValue = state.usageLog.size.toString(),
              onClick = { isAskingReset = true }
            )
          }
        }
      }

      // 3b. Daily store-promotion alerts (Android only)
      if (PromoAlertScheduler.isSupported) {
        ProfileGroup {
          ProfileSwitchRow(
            icon = SpizarniaIcons.PromoTag,
            title = str.promoAlertsRow,
            hint = str.promoAlertsHint,
            checked = state.promoAlertsPush,
            onToggle = {
              when {
                state.promoAlertsPush -> vm.setPromoAlertsPush(false)
                PromoAlertScheduler.canPost(context) -> vm.setPromoAlertsPush(true)
                else -> {
                  pendingPushTarget = PushTarget.PROMOS
                  askPushPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
              }
            }
          )
          if (state.promoAlertsPush) {
            HorizontalDivider(thickness = 1.dp, color = LineRegular)
            ProfileStepperRow(
              icon = SpizarniaIcons.Clock,
              title = str.promoAlertsHourRow,
              value = "${state.promoAlertsHour}:00",
              canDecrement = state.promoAlertsHour > 8,
              canIncrement = state.promoAlertsHour < 21,
              onChange = { vm.setPromoAlertsHour(state.promoAlertsHour + it) }
            )
            HorizontalDivider(thickness = 1.dp, color = LineRegular)
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text(
                text = str.promoAlertsStoresLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
              )
              @OptIn(ExperimentalLayoutApi::class)
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                for (store in state.stores) {
                  val selected = store.id in state.promoAlertStoreIds
                  AppChip(
                    label = store.name,
                    selected = selected,
                    onClick = { vm.togglePromoAlertStore(store.id) },
                    storeId = store.id
                  )
                }
              }
            }
          }
        }
      }

      // 4. Loyalty cards: prices that need one count only where the household has it
      AppCard(spacing = 4.dp) {
        Text(text = str.storeCardsRow, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Text(text = str.storeCardsHint, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        state.stores.filter { it.id in LoyaltyCards.storesWithCard }.forEach { store ->
          val hasCard = store.id !in state.storesWithoutCard
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 52.dp)
              .toggleable(value = hasCard, role = Role.Switch) { vm.setStoreCard(store.id, it) },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            StoreLogoTile(storeId = store.id, storeName = store.name, size = 28.dp)
            Text(
              text = LoyaltyCards.cardName(store.id),
              style = MaterialTheme.typography.bodyLarge,
              color = TextPrimary,
              modifier = Modifier.weight(1f)
            )
            AppSwitch(checked = hasCard)
          }
        }
      }

      // 5. Library
      val favCount = state.recipes.count { it.isFavorite }
      val myRecipeCount = state.recipes.count { it.isCustom }
      ProfileGroup {
        ProfileActionRow(
          icon = SpizarniaIcons.HeartOutline,
          title = str.favoriteDishesRow,
          trailingValue = favCount.toString(),
          onClick = { subView = ProfileSubView.FAVORITES }
        )
        HorizontalDivider(thickness = 1.dp, color = LineRegular)
        ProfileActionRow(
          icon = SpizarniaIcons.Clock,
          title = str.cookHistoryRow,
          trailingValue = if (state.history.isNotEmpty()) state.history.size.toString() else null,
          onClick = { subView = ProfileSubView.HISTORY }
        )
        HorizontalDivider(thickness = 1.dp, color = LineRegular)
        if (myRecipeCount > 0) {
          ProfileActionRow(
            icon = SpizarniaIcons.EditPen,
            title = str.myRecipesRow,
            trailingValue = myRecipeCount.toString(),
            onClick = { subView = ProfileSubView.MY_RECIPES }
          )
          HorizontalDivider(thickness = 1.dp, color = LineRegular)
        }
        ProfileActionRow(
          icon = SpizarniaIcons.Plus,
          title = str.addOwnRecipeRow,
          trailingValue = null,
          onClick = onNewRecipe
        )
        HorizontalDivider(thickness = 1.dp, color = LineRegular)
        ProfileActionRow(
          icon = SpizarniaIcons.Sparkle,
          title = str.suggestNewRecipeCta,
          trailingValue = null,
          onClick = { showSuggestDialog = true }
        )
      }

      // 6. Data sources: the attribution required by the data licences (ODbL, CC BY-SA), with links to them
      AppCard(spacing = 8.dp) {
        Text(text = str.openDataLicensesRow, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        val licenseBody = str.openDataLicensesBody
        val linkedBody = remember(licenseBody) {
          val linkStyle = TextLinkStyles(
            style = SpanStyle(color = AccentGreen, textDecoration = TextDecoration.Underline)
          )
          buildAnnotatedString {
            append(licenseBody)
            for (span in DataSourceLinks.spans(licenseBody)) {
              addLink(LinkAnnotation.Url(span.url, linkStyle), span.start, span.end)
            }
          }
        }
        Text(text = linkedBody, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        TextLinkButton(
          text = str.privacyLink,
          onClick = { runCatching { uriHandler.openUri(PRIVACY_POLICY_URL) } }
        )
        TextLinkButton(text = str.licensesRow, onClick = { subView = ProfileSubView.LICENSES })
      }
      val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
      }
      if (version != null) {
        Text(text = "Spiżarnia · " + str.appVersion(version), style = MaterialTheme.typography.bodySmall, color = TextTertiary)
      }
    }
  }

  if (showSuggestDialog) {
    SuggestionDialog(
      lang = lang,
      kinds = listOf(CommunityClient.SuggestionKind.NEW_RECIPE, CommunityClient.SuggestionKind.OTHER),
      draft = state.suggestionDraft?.takeIf { it.recipeId == null }?.text.orEmpty(),
      onDismiss = { text ->
        vm.keepSuggestionDraft(null, text)
        showSuggestDialog = false
      },
      onSend = { kind, text ->
        vm.submitSuggestion(kind, text, null)
        showSuggestDialog = false
      }
    )
  }

  if (showJoinDialog) {
    JoinFamilyDialog(
      lang = lang,
      onDismiss = { showJoinDialog = false },
      onJoin = { code ->
        vm.joinFamilyByCode(code)
        showJoinDialog = false
      }
    )
  }

  if (showLeaveDialog) {
    LeaveFamilyDialog(
      lang = lang,
      onDismiss = { showLeaveDialog = false },
      onLeave = { deleteForAll ->
        vm.leaveFamily(deleteForAll)
        showLeaveDialog = false
      }
    )
  }

  if (showStoreSheet) {
    StoreSelectorBottomSheet(
      stores = state.stores,
      selectedStoreId = state.selectedStoreId,
      summaries = state.storeBasketSummaries,
      activeItemCount = state.uncheckedShoppingCount,
      lang = lang,
      onSelect = { id ->
        vm.selectStore(id)
        showStoreSheet = false
      },
      onDismiss = { showStoreSheet = false }
    )
  }

  if (showLangSheet) {
    AppSheet(onDismiss = { showLangSheet = false }, title = str.languageRow) {
      LanguageGridPicker(
        selectedLanguage = lang,
        onSelect = { chosen ->
          vm.setLanguage(chosen)
          showLangSheet = false
        }
      )
    }
  }
}

/** Rows of one group on one card. */
@Composable
private fun ProfileGroup(content: @Composable ColumnScope.() -> Unit) =
  AppCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), spacing = 0.dp, content = content)

@Composable
private fun ProfileActionRow(
  icon: ImageVector,
  title: String,
  trailingValue: String?,
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 60.dp)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(imageVector = icon, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(22.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.bodyLarge,
      color = TextPrimary,
      modifier = Modifier.weight(1f)
    )
    if (!trailingValue.isNullOrBlank()) {
      Text(text = trailingValue, style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
    }
    Icon(
      imageVector = SpizarniaIcons.ChevronRight,
      contentDescription = null,
      tint = TextTertiary,
      modifier = Modifier.size(20.dp)
    )
  }
}

@Composable
private fun ProfileSwitchRow(
  icon: ImageVector,
  title: String,
  hint: String,
  checked: Boolean,
  onToggle: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 60.dp)
      .toggleable(value = checked, role = Role.Switch) { onToggle() }
      .padding(vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(imageVector = icon, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(22.dp))
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(text = title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
      Text(text = hint, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
    AppSwitch(checked = checked)
  }
}

/** A number to set with − and +. */
@Composable
private fun ProfileStepperRow(
  icon: ImageVector,
  title: String,
  value: String,
  canDecrement: Boolean,
  canIncrement: Boolean,
  onChange: (Int) -> Unit,
  hint: String? = null
) {
  Row(
    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(imageVector = icon, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(22.dp))
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(text = title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
      if (hint != null) Text(text = hint, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
    ValueStepper(
      value = value,
      onDecrement = { onChange(-1) },
      onIncrement = { onChange(1) },
      decrementEnabled = canDecrement,
      incrementEnabled = canIncrement,
      decrementDesc = "$title −",
      incrementDesc = "$title +"
    )
  }
}

@Composable
private fun ProfileLibrarySubScreen(
  subView: ProfileSubView,
  state: KitchenUiState,
  vm: KitchenViewModel,
  onBack: () -> Unit
) {
  val lang = state.language
  val str = stringsFor(lang)
  fun open(recipe: Recipe) {
    vm.setProfileOpen(false)
    vm.openRecipe(recipe)
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
      .statusBarsPadding()
      .navigationBarsPadding()
  ) {
    SubScreenHeader(
      title = when (subView) {
        ProfileSubView.FAVORITES -> str.favoriteDishesRow
        ProfileSubView.MY_RECIPES -> str.myRecipesRow
        else -> str.cookHistoryRow
      },
      backDescription = str.backBtn,
      onBack = onBack
    )
    LazyColumn(
      contentPadding = PaddingValues(start = Dims.Screen, end = Dims.Screen, bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      if (subView == ProfileSubView.HISTORY) {
        if (state.history.isEmpty()) {
          item(key = "empty") { EmptyStateCard(title = str.emptyHistoryHint) }
        }
        items(state.history, key = { it.id }) { h ->
          val recipe = remember(h.recipeId, state.recipes) { state.recipes.firstOrNull { it.id == h.recipeId } }
          HistoryRowCard(entry = h, recipe = recipe, lang = lang, onClick = recipe?.let { r -> { open(r) } })
        }
      } else {
        val favorites = subView == ProfileSubView.FAVORITES
        val shown = state.evaluations.filter { if (favorites) it.recipe.isFavorite else it.recipe.isCustom }
        if (shown.isEmpty()) {
          item(key = "empty") {
            EmptyStateCard(title = if (favorites) str.emptyFavoritesHint else str.emptyMyRecipesHint)
          }
        }
        items(shown, key = { it.recipe.id }) { ev ->
          CompactRecipeRowCard(eval = ev, lang = lang, onClick = { open(ev.recipe) })
        }
      }
    }
  }
}

private const val LICENCE_TEXT_INDEX = 3

@Composable
private fun LicensesSubScreen(lang: AppLanguage, onBack: () -> Unit) {
  val str = stringsFor(lang)
  val context = LocalContext.current
  val uriHandler = LocalUriHandler.current
  var opened by rememberSaveable { mutableStateOf<String?>(null) }
  val paragraphs = remember(opened) { opened?.let { Credits.paragraphs(context, it) }.orEmpty() }
  val listState = rememberLazyListState()
  // The text opens under the three cards: go to it.
  LaunchedEffect(opened) { if (opened != null) listState.animateScrollToItem(LICENCE_TEXT_INDEX) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
      .statusBarsPadding()
      .navigationBarsPadding()
  ) {
    SubScreenHeader(title = str.licensesRow, backDescription = str.backBtn, onBack = onBack)
    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(start = Dims.Screen, end = Dims.Screen, bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      item(key = "parts") {
        AppCard {
          Text(text = str.licensesParts, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
          for (work in Credits.WORKS) CreditRow(title = work.name, detail = work.licence)
        }
      }
      item(key = "photos") {
        AppCard {
          Text(text = str.licensesPhotos, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
          for (photo in Credits.PHOTOS) {
            CreditRow(
              title = photo.productIds.mapNotNull { SeedCatalog.ingredient(it)?.name(lang) }.joinToString(", "),
              detail = "© ${photo.author} · ${photo.licence}",
              onClick = { runCatching { uriHandler.openUri(photo.url) } }
            )
          }
        }
      }
      item(key = "texts") {
        AppCard {
          Text(text = str.licensesTexts, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
          for ((name, asset) in Credits.TEXTS) {
            TextLinkButton(text = name, onClick = { opened = if (opened == asset) null else asset })
          }
        }
      }
      items(paragraphs) { Text(text = it, style = MaterialTheme.typography.bodySmall, color = TextSecondary) }
    }
  }
}

@Composable
private fun CreditRow(title: String, detail: String, onClick: (() -> Unit)? = null) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .then(if (onClick != null) Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick) else Modifier),
    verticalArrangement = Arrangement.Center
  ) {
    Text(text = title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
    Text(text = detail, style = MaterialTheme.typography.bodySmall, color = if (onClick != null) AccentGreen else TextSecondary)
  }
}

/** A cooked dish, drawn like every other dish row. A dish that no longer exists cannot be opened. */
@Composable
private fun HistoryRowCard(entry: CookHistoryEntry, recipe: Recipe?, lang: AppLanguage, onClick: (() -> Unit)?) {
  val fmt = remember { SimpleDateFormat("dd.MM · HH:mm", Locale.getDefault()) }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(AppShapes.Card)
      .background(BgCard)
      .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
      .padding(12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    AsyncNetworkImage(
      url = entry.imageUrl,
      contentDescription = null,
      placeholderIconSize = 24.dp,
      fallbackPlaceholder = recipe?.let { recipeEmojiPlaceholder(it, 40.sp) },
      modifier = Modifier
        .size(Dims.DishPhoto)
        .clip(AppShapes.Control)
    )
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = entry.title(lang),
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        text = "${stringsFor(lang).servingsShort(entry.servings)} · ${fmt.format(Date(entry.cookedAt))}",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary
      )
    }
  }
}

@Composable
private fun JoinFamilyDialog(
  lang: AppLanguage,
  onDismiss: () -> Unit,
  onJoin: (String) -> Unit
) {
  val str = stringsFor(lang)
  var code by remember { mutableStateOf("") }
  AppDialog(
    title = str.enterFamilyCodeTitle,
    text = str.joinFamilyExplain,
    confirmText = str.joinBtn,
    confirmEnabled = FamilyCode.isValid(code),
    onConfirm = { onJoin(code) },
    dismissText = str.cancelBtn,
    onDismiss = onDismiss
  ) {
    SpizarniaInputField(
      value = code,
      onValueChange = { code = FamilyCode.typed(it) },
      placeholder = "ABCD-EFGH-JKMN",
      modifier = Modifier.fillMaxWidth()
    )
    if (FamilyCode.isMistyped(code)) {
      Text(text = str.familyCodeMistyped, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
  }
}

@Composable
private fun LeaveFamilyDialog(
  lang: AppLanguage,
  onDismiss: () -> Unit,
  onLeave: (deleteForAll: Boolean) -> Unit
) {
  val str = stringsFor(lang)
  var deleteForAll by remember { mutableStateOf(false) }
  AppDialog(
    title = str.leaveFamilyTitle,
    text = str.leaveFamilyText,
    confirmText = str.leaveFamilyBtn,
    confirmDanger = true,
    onConfirm = { onLeave(deleteForAll) },
    dismissText = str.cancelBtn,
    onDismiss = onDismiss
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .toggleable(value = deleteForAll, role = Role.Checkbox) { deleteForAll = it },
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      SpizarniaCheckbox(checked = deleteForAll)
      Text(
        text = str.deleteFamilyToggle,
        style = MaterialTheme.typography.bodyMedium,
        color = TextPrimary,
        modifier = Modifier.weight(1f)
      )
    }
  }
}

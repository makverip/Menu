package pl.spizarnia.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import pl.spizarnia.app.data.ProductVisuals
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.domain.CookingDeduction
import pl.spizarnia.app.domain.CookingFlow
import pl.spizarnia.app.domain.CookingScaler
import pl.spizarnia.app.domain.CookingSessionState
import pl.spizarnia.app.domain.CookingTimer
import pl.spizarnia.app.domain.CookingTimers
import pl.spizarnia.app.domain.DeductionLine
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.domain.OvenReminder
import pl.spizarnia.app.domain.RenderedSegment
import pl.spizarnia.app.timers.TimerAlarmScheduler
import pl.spizarnia.app.timers.TimerNotifications
import pl.spizarnia.app.timers.TimerTexts
import pl.spizarnia.app.domain.StepRenderer
import pl.spizarnia.app.domain.StepView
import pl.spizarnia.app.model.*
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.components.CookingIcons
import pl.spizarnia.app.ui.components.ProductThumb
import pl.spizarnia.app.ui.components.SpizarniaCheckbox
import pl.spizarnia.app.ui.components.SpizarniaIcons
import pl.spizarnia.app.ui.i18n.AppStrings
import pl.spizarnia.app.ui.i18n.PlStrings
import pl.spizarnia.app.ui.i18n.UkStrings
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

// Status colours of the cooking mode (the app palette has only the green accent).
private val CookRed = Color(0xFFFF6B6B)
private val CookRedBg = Color(0xFF2A1416)
private val CookAmber = Color(0xFFF5B841)
private val CookAmberBg = Color(0xFF2A2113)

/** Minimum touch height of the mode's main controls (plan §B1: ≥ 64 dp, wet hands, 50–70 cm away). */
private val BigTouch = 64.dp

/**
 * The visual cooking mode (plan §B3): "Przygotuj" page, one step per page in a horizontal pager,
 * "Smacznego!" summary. Session (page, servings, timers) lives in the ViewModel and the
 * `cooking_session` row; this screen only renders it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookingModeScreen(
  recipe: Recipe,
  state: KitchenUiState,
  vm: KitchenViewModel
) {
  val session = state.cookingSession
  if (session == null || session.recipeId != recipe.id) {
    // Opened without a session (should not happen): create it rather than show a blank screen.
    LaunchedEffect(recipe.id) { vm.openCookingSteps() }
    Box(Modifier.fillMaxSize().background(BgPrimary))
    return
  }
  val lang = state.language
  val str = stringsFor(lang)
  val servings = session.servings
  val k = CookingScaler.factor(recipe, servings)
  val steps = remember(recipe, servings, lang) { StepRenderer.render(recipe, servings, lang) }
  val eval = remember(recipe, state.pantry, state.selectedStorePromos, servings) {
    KitchenEngine.evaluateRecipe(recipe, state.pantry, state.selectedStorePromos, servings)
  }
  val pageCount = steps.size + 2
  val finishPage = pageCount - 1
  val pagerState = rememberPagerState(initialPage = session.stepIndex.coerceIn(0, finishPage)) { pageCount }
  val scope = rememberCoroutineScope()
  val now = rememberCookingClock(active = session.timers.isNotEmpty())

  // Finish-page choices are hoisted here because the confirm button sits in the bottom bar.
  val takes = remember(recipe.id, servings) { mutableStateMapOf<String, Double>() }
  var addDepleted by remember { mutableStateOf(true) }
  var addMissing by remember { mutableStateOf(true) }
  var markFavourite by remember(recipe.id) { mutableStateOf(false) }

  var showOverview by remember { mutableStateOf(false) }
  var showServings by remember { mutableStateOf(false) }
  var showExit by remember { mutableStateOf(false) }

  // Background timers: the notification permission is explained and asked for once, on the first
  // timer the cook starts (Android 13+); refused, the timer still rings in the open app.
  val notificationsOn = rememberNotificationsEnabled()
  var showNotifAsk by remember { mutableStateOf(false) }
  val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
    vm.resyncCookingTimers()
  }
  val onTimerStarted: () -> Unit = {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !state.notificationsAsked && !notificationsOn) {
      showNotifAsk = true
    }
  }
  val ovenReminder = remember(steps) { CookingFlow.ovenReminder(steps) }

  LaunchedEffect(pagerState) {
    snapshotFlow { pagerState.settledPage }.distinctUntilChanged().collect { vm.setCookingPage(it) }
  }

  // The session's page moved from outside (a timer's alert "go to step"): follow it.
  LaunchedEffect(session.stepIndex) {
    val target = session.stepIndex.coerceIn(0, finishPage)
    if (!pagerState.isScrollInProgress && pagerState.settledPage != target) pagerState.animateScrollToPage(target)
  }

  fun goTo(page: Int) {
    scope.launch { pagerState.animateScrollToPage(page.coerceIn(0, finishPage)) }
  }

  fun requestExit() {
    if (session.timers.isEmpty() && pagerState.currentPage == 0) vm.closeCookingSteps() else showExit = true
  }

  BackHandler(enabled = true) { requestExit() }

  val currentPage = pagerState.currentPage
  val currentStep = steps.getOrNull(currentPage - 1)

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
      .statusBarsPadding()
      .navigationBarsPadding()
  ) {
    // Top bar: ✕ · title and servings · ⚙ servings
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      RoundIconButton(icon = SpizarniaIcons.Close, contentDescription = str.cookExitCd, onClick = ::requestExit)
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = recipe.title(lang),
          fontFamily = ManropeFamily,
          fontSize = 18.sp,
          fontWeight = FontWeight.ExtraBold,
          color = TextPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
        Text(
          text = when (currentPage) {
            0 -> str.cookPrepTitle
            finishPage -> str.finishTitle
            else -> buildString {
              append(str.stepProgress(currentPage, steps.size))
              if (!currentStep?.section.isNullOrBlank()) append(" · ").append(currentStep!!.section)
            }
          },
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      Row(
        modifier = Modifier
          .heightIn(min = 52.dp)
          .clip(RoundedCornerShape(16.dp))
          .background(BgInput)
          .clickable(role = Role.Button) { showServings = true }
          .semantics(mergeDescendants = true) { contentDescription = "${str.cookServingsCd}: ${yieldLabel(recipe, servings, str)}" }
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Icon(CookingIcons.Servings, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(22.dp))
        Text(
          text = yieldLabel(recipe, servings, str),
          fontFamily = InterFamily,
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          color = TextPrimary,
          maxLines = 1
        )
      }
    }

    // Progress: one segment per page, tap opens the overview sheet.
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 28.dp)
        .clickable(role = Role.Button) { showOverview = true }
        .semantics { contentDescription = str.cookProgressCd }
        .padding(horizontal = 16.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      for (p in 0 until pageCount) {
        Box(
          modifier = Modifier
            .weight(1f)
            .height(6.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(if (p <= currentPage) AccentGreen else BgInput)
        )
      }
    }

    HorizontalPager(
      state = pagerState,
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
      key = { it }
    ) { page ->
      when {
        page == 0 -> PrepPage(recipe, steps, eval, state, vm, str, lang, k)
        page == finishPage -> FinishPage(
          recipe = recipe,
          eval = eval,
          str = str,
          lang = lang,
          takes = takes,
          addDepleted = addDepleted,
          onAddDepleted = { addDepleted = it },
          addMissing = addMissing,
          onAddMissing = { addMissing = it },
          markFavourite = markFavourite,
          onMarkFavourite = { markFavourite = it }
        )
        else -> StepPage(
          recipe = recipe,
          step = steps[page - 1],
          steps = steps,
          session = session,
          eval = eval,
          now = now,
          k = k,
          str = str,
          lang = lang,
          vm = vm,
          ovenReminder = ovenReminder,
          onTimerStarted = onTimerStarted,
          onPrev = { goTo(page - 1) },
          onNext = { goTo(page + 1) },
          onGoToStep = { goTo(it + 1) }
        )
      }
    }

    TimerPermissionNotices(
      state = state,
      session = session,
      notificationsOn = notificationsOn,
      str = str,
      onExactHintDone = vm::markExactAlarmHintDone
    )

    // Timers dock: every running timer, tap jumps to its step.
    if (session.timers.isNotEmpty()) {
      TimersDock(
        timers = session.timers,
        now = now,
        lang = lang,
        str = str,
        onOpen = { goTo(it.stepIndex + 1) }
      )
    }

    HorizontalDivider(thickness = 1.dp, color = LineSubtle)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      if (currentPage > 0) {
        BigButton(
          text = "◀  ${str.cookPrevBtn}",
          onClick = { goTo(currentPage - 1) },
          primary = false,
          modifier = Modifier.weight(1f)
        )
      }
      when (currentPage) {
        finishPage -> BigButton(
          text = str.finishAndDeductBtn,
          onClick = {
            val overrides = CookingDeduction.overrides(CookingDeduction.lines(eval), takes)
            if (markFavourite && !recipe.isFavorite) vm.toggleFavorite(recipe.id)
            vm.finishCookingAndDeduct(
              recipe = recipe,
              servings = servings,
              addMissingToShopping = addMissing,
              addDepletedToShopping = addDepleted,
              overrides = overrides
            )
          },
          primary = true,
          modifier = Modifier.weight(1.6f)
        )
        0 -> BigButton(
          text = "${str.cookStartStepsBtn}  ▶",
          onClick = { goTo(1) },
          primary = true,
          modifier = Modifier.weight(1f)
        )
        finishPage - 1 -> BigButton(
          text = "${str.cookToSummaryBtn}  ▶",
          onClick = { goTo(finishPage) },
          primary = true,
          modifier = Modifier.weight(1f)
        )
        else -> BigButton(
          text = "${str.cookNextBtn}  ▶",
          onClick = { goTo(currentPage + 1) },
          primary = true,
          modifier = Modifier.weight(1f)
        )
      }
    }
  }

  if (showOverview) {
    StepsOverviewSheet(
      steps = steps,
      currentPage = currentPage,
      finishPage = finishPage,
      str = str,
      onPick = {
        showOverview = false
        goTo(it)
      },
      onDismiss = { showOverview = false }
    )
  }

  if (showServings) {
    ServingsDialog(
      recipe = recipe,
      servings = servings,
      warn = session.stepIndex > 1,
      str = str,
      onChange = vm::setCookingServings,
      onDismiss = { showServings = false }
    )
  }

  if (showNotifAsk) {
    AlertDialog(
      onDismissRequest = {
        showNotifAsk = false
        vm.markNotificationsAsked()
      },
      containerColor = BgCard,
      titleContentColor = TextPrimary,
      textContentColor = TextSecondary,
      icon = { Icon(CookingIcons.Timer, contentDescription = null, tint = SoftGreenText, modifier = Modifier.size(32.dp)) },
      title = { Text(str.notifAskTitle, style = MaterialTheme.typography.titleLarge) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(str.notifAskBody)
          BigButton(
            text = str.notifAskAllowBtn,
            onClick = {
              showNotifAsk = false
              vm.markNotificationsAsked()
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
              }
            },
            primary = true,
            modifier = Modifier.fillMaxWidth()
          )
          BigButton(
            text = str.notifAskLaterBtn,
            onClick = {
              showNotifAsk = false
              vm.markNotificationsAsked()
            },
            primary = false,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {}
    )
  }

  if (showExit) {
    AlertDialog(
      onDismissRequest = { showExit = false },
      containerColor = BgCard,
      titleContentColor = TextPrimary,
      textContentColor = TextSecondary,
      title = { Text(str.exitCookingTitle, style = MaterialTheme.typography.titleLarge) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(str.exitCookingBody)
          BigButton(
            text = str.exitCookingKeepBtn,
            onClick = {
              showExit = false
              vm.closeCookingSteps()
            },
            primary = true,
            modifier = Modifier.fillMaxWidth()
          )
          BigButton(
            text = str.exitCookingEndBtn,
            onClick = {
              showExit = false
              vm.endCookingSession()
            },
            primary = false,
            modifier = Modifier.fillMaxWidth()
          )
          BigButton(
            text = str.exitCookingStayBtn,
            onClick = { showExit = false },
            primary = false,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {}
    )
  }
}

// ---------------------------------------------------------------------------------------------
// Pages

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrepPage(
  recipe: Recipe,
  steps: List<StepView>,
  eval: RecipeEvaluation,
  state: KitchenUiState,
  vm: KitchenViewModel,
  str: AppStrings,
  lang: AppLanguage,
  k: Double
) {
  val ovenHint = remember(steps) { CookingFlow.ovenHint(steps) }
  val tools = remember(steps) { CookingFlow.tools(steps) }
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    Text(
      text = str.cookPrepTitle,
      fontFamily = ManropeFamily,
      fontSize = 28.sp,
      fontWeight = FontWeight.ExtraBold,
      color = TextPrimary,
      modifier = Modifier.semantics { heading() }
    )

    for (p in recipe.prepAhead) {
      NoticeCard(
        icon = CookingIcons.Timer,
        text = if (lang == AppLanguage.PL) p.textPl.ifBlank { p.textUk } else p.textUk.ifBlank { p.textPl },
        tint = CookAmber,
        background = CookAmberBg
      )
    }
    if (ovenHint != null) {
      NoticeCard(
        icon = CookingIcons.Oven,
        text = str.cookOvenPreheat(ovenHint.oven.celsius, ovenHint.oven.mode, ovenHint.minutesUntil),
        tint = SoftGreenText,
        background = SoftGreenBg
      )
    }

    SectionTitle(str.cookPrepIngredientsHeader)
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(20.dp))
        .background(BgCard)
        .padding(horizontal = 14.dp, vertical = 4.dp)
    ) {
      eval.details.forEachIndexed { idx, detail ->
        PrepIngredientRow(detail = detail, k = k, state = state, vm = vm, str = str, lang = lang)
        if (idx < eval.details.lastIndex) HorizontalDivider(thickness = 1.dp, color = LineSubtle)
      }
    }

    if (tools.isNotEmpty()) {
      SectionTitle(str.cookToolsHeader)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        for (tool in tools) ToolChip(tool, str)
      }
    }
    Spacer(Modifier.height(8.dp))
  }
}

@Composable
private fun PrepIngredientRow(
  detail: IngredientEval,
  k: Double,
  state: KitchenUiState,
  vm: KitchenViewModel,
  str: AppStrings,
  lang: AppLanguage
) {
  val ing = detail.recipeIngredient
  val name = ing.displayName(lang)
  val amount = remember(ing, k) { CookingScaler.scale(ing, k) }
  val amountText = CookingScaler.format(amount, lang)
  val (statusText, statusColor) = when (detail.status) {
    IngredientStatus.ENOUGH -> str.cookStatusHave to AccentGreen
    IngredientStatus.ENOUGH_APPROX -> str.cookStatusOtherUnits to AccentGreen
    IngredientStatus.PARTIAL -> str.cookStatusPartly(CookingScaler.formatQty(detail.haveQty, detail.haveUnit, lang)) to CookAmber
    IngredientStatus.MISSING -> str.cookStatusMissing to CookRed
  }
  val needsBuying = detail.status == IngredientStatus.PARTIAL || detail.status == IngredientStatus.MISSING
  val inShopping = needsBuying && KitchenEngine.findActiveShoppingMatch(
    shopping = state.shoppingList,
    ingredientId = ing.ingredientId,
    namePl = ing.namePl,
    nameUk = ing.nameUk
  ) != null
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 60.dp)
      .padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    IngredientThumb(ing, size = 44.dp)
    Column(
      modifier = Modifier
        .weight(1f)
        .semantics(mergeDescendants = true) {}
    ) {
      Text(
        text = name,
        fontFamily = InterFamily,
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
        color = TextPrimary
      )
      Text(
        text = buildString {
          append(amountText)
          val note = ing.note(lang)
          if (note.isNotBlank()) append(" · ").append(note)
          if (ing.optional) append(" · (opc.)".takeIf { lang == AppLanguage.PL } ?: " · (необов.)")
        },
        fontFamily = InterFamily,
        fontSize = 15.sp,
        color = TextSecondary
      )
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
          Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(statusColor)
        )
        Text(text = statusText, fontFamily = InterFamily, fontSize = 13.sp, color = statusColor)
      }
      if (amount.roughlyRounded) {
        Text(text = str.eggsRoundedNote, fontFamily = InterFamily, fontSize = 12.sp, color = CookAmber)
      }
    }
    if (needsBuying) {
      Box(
        modifier = Modifier
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(if (inShopping) SoftGreenBg else BgInput)
          .border(1.dp, if (inShopping) AccentGreen.copy(alpha = 0.45f) else LineRegular, RoundedCornerShape(12.dp))
          .clickable(role = Role.Button) { vm.toggleRecipeIngredientInShopping(detail) }
          .semantics {
            contentDescription = if (inShopping) str.removeIngredientFromListContentDesc(name)
            else str.addIngredientToListContentDesc(name)
          }
          .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = if (inShopping) "✓ ${str.cookInList}" else "+ ${str.cookAddToList}",
          fontFamily = InterFamily,
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          color = if (inShopping) SoftGreenText else TextPrimary
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepPage(
  recipe: Recipe,
  step: StepView,
  steps: List<StepView>,
  session: CookingSessionState,
  eval: RecipeEvaluation,
  now: Long,
  k: Double,
  str: AppStrings,
  lang: AppLanguage,
  vm: KitchenViewModel,
  ovenReminder: OvenReminder?,
  onTimerStarted: () -> Unit,
  onPrev: () -> Unit,
  onNext: () -> Unit,
  onGoToStep: (Int) -> Unit
) {
  val statusByKey = remember(eval) {
    eval.details.mapIndexed { i, d -> CookingScaler.ingredientKey(d.recipeIngredient, i) to d.status }.toMap()
  }
  val backgroundTimers = session.timers.filter { it.background && it.stepIndex < step.index }
  val parallel = remember(steps, step.index) { CookingFlow.parallelStep(steps, step.index) }
  val bakingNote = recipe.effectiveCourseId == "baking" && k != 1.0 &&
    (step.oven != null || step.action == "bake" || step.action == "roast")

  Column(
    modifier = Modifier
      .fillMaxSize()
      .pointerInput(step.index) {
        // Tap on the left or right third turns the page (buttons and chips consume their own taps).
        detectTapGestures { offset ->
          when {
            offset.x < size.width / 3f -> onPrev()
            offset.x > size.width * 2f / 3f -> onNext()
          }
        }
      }
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    for (t in backgroundTimers) {
      val left = CookingTimers.remainingMs(t, now)
      NoticeCard(
        icon = CookingIcons.Background,
        text = str.backgroundBanner(
          t.label(lang).ifBlank { str.timerDefaultLabel(t.stepIndex + 1) },
          CookingTimers.formatClock(left.coerceAtLeast(0))
        ),
        tint = SoftGreenText,
        background = SoftGreenBg,
        onClick = { onGoToStep(t.stepIndex) }
      )
    }

    // The oven needs ~12 minutes before the first oven step: switch it on during this one.
    if (ovenReminder != null && ovenReminder.stepIndex == step.index) {
      NoticeCard(
        icon = CookingIcons.Oven,
        text = str.ovenTurnOnBanner(ovenReminder.oven.celsius, ovenReminder.oven.mode),
        tint = CookAmber,
        background = CookAmberBg
      )
    }

    if (step.section.isNotBlank()) {
      Text(
        text = step.section.uppercase(),
        fontFamily = InterFamily,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        color = AccentGreen,
        letterSpacing = 1.sp
      )
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      Box(
        modifier = Modifier
          .size(88.dp)
          .clip(RoundedCornerShape(26.dp))
          .background(BgCard),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = CookingIcons.action(step.action),
          contentDescription = str.actionName(step.action).ifBlank { null },
          tint = TextPrimary,
          modifier = Modifier.size(64.dp)
        )
      }
      Text(
        text = str.stepProgress(step.index + 1, steps.size),
        fontFamily = ManropeFamily,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        color = TextSecondary
      )
    }

    // The step text, ≥ 22 sp, with ingredient chips inline (spans, so font scaling just reflows).
    Text(
      text = stepText(step),
      fontFamily = InterFamily,
      fontSize = 24.sp,
      lineHeight = 34.sp,
      fontWeight = FontWeight.Medium,
      color = TextPrimary,
      modifier = Modifier.semantics { contentDescription = step.plainText }
    )
    if (step.cue.isNotBlank()) {
      Text(
        text = "…${step.cue}",
        fontFamily = InterFamily,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        fontStyle = FontStyle.Italic,
        color = TextSecondary
      )
    }

    if (step.ingredients.isNotEmpty()) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        for (card in step.ingredients) {
          val color = when (statusByKey[card.key]) {
            IngredientStatus.MISSING -> CookRed
            IngredientStatus.PARTIAL -> CookAmber
            else -> LineRegular
          }
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(16.dp))
              .background(BgCard)
              .border(1.dp, color, RoundedCornerShape(16.dp))
              .clearAndSetSemantics {
                contentDescription = str.ingredientChipCd(card.ingredient.displayName(lang), card.amountText)
              }
              .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            IngredientThumb(card.ingredient, size = 40.dp)
            Column {
              Text(
                text = card.ingredient.displayName(lang),
                fontFamily = InterFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
              )
              Text(
                text = card.amountText,
                fontFamily = ManropeFamily,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = SoftGreenText
              )
            }
          }
        }
      }
      if (step.ingredients.any { it.amount.roughlyRounded }) {
        Text(text = str.eggsRoundedNote, fontFamily = InterFamily, fontSize = 13.sp, color = CookAmber)
      }
    }

    val hasMeta = step.heat.isNotBlank() || step.oven != null || step.tools.isNotEmpty()
    if (hasMeta) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        if (step.heat.isNotBlank()) HeatIndicator(step.heat, str)
        step.oven?.let { oven ->
          MetaPill(icon = CookingIcons.Oven, text = str.ovenBadge(oven.celsius, oven.mode))
        }
        for (tool in step.tools) ToolChip(tool, str)
      }
    }
    if (bakingNote) {
      Text(text = str.bakingTimeNote, fontFamily = InterFamily, fontSize = 15.sp, color = CookAmber)
    }

    step.timers.forEachIndexed { i, spec ->
      val timerId = CookingTimers.timerId(step.id, i)
      val running = session.timers.firstOrNull { it.id == timerId }
      if (running == null) {
        BigButton(
          text = "${str.timerStartBtn(CookingTimers.formatSpec(spec.minSec, spec.maxSec, lang))}",
          onClick = {
            val stepNo = step.index + 1
            vm.startCookingTimer(step, i, PlStrings.timerDefaultLabel(stepNo), UkStrings.timerDefaultLabel(stepNo))
            onTimerStarted()
          },
          primary = true,
          icon = CookingIcons.Timer,
          modifier = Modifier.fillMaxWidth()
        )
      } else {
        RunningTimerCard(running, now, str, lang, vm)
      }
    }
    if (step.fromText && (step.timers.isNotEmpty() || step.ingredients.isNotEmpty())) {
      Text(text = str.textStepHint, fontFamily = InterFamily, fontSize = 12.sp, color = TextTertiary)
    }

    if (parallel != null && session.timers.any { it.stepIndex == step.index }) {
      NoticeCard(
        icon = CookingIcons.Background,
        text = str.parallelHint(parallel + 1),
        tint = TextPrimary,
        background = BgCard,
        onClick = { onGoToStep(parallel) }
      )
    }
    Spacer(Modifier.height(8.dp))
  }
}

@Composable
private fun FinishPage(
  recipe: Recipe,
  eval: RecipeEvaluation,
  str: AppStrings,
  lang: AppLanguage,
  takes: SnapshotStateMap<String, Double>,
  addDepleted: Boolean,
  onAddDepleted: (Boolean) -> Unit,
  addMissing: Boolean,
  onAddMissing: (Boolean) -> Unit,
  markFavourite: Boolean,
  onMarkFavourite: (Boolean) -> Unit
) {
  val lines = remember(eval) { CookingDeduction.lines(eval) }
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    Text(
      text = str.finishTitle,
      fontFamily = ManropeFamily,
      fontSize = 32.sp,
      fontWeight = FontWeight.ExtraBold,
      color = TextPrimary,
      modifier = Modifier.semantics { heading() }
    )
    Text(text = str.finishSubtitle, style = MaterialTheme.typography.bodyLarge, color = TextSecondary)

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(20.dp))
        .background(BgCard)
        .padding(horizontal = 14.dp, vertical = 4.dp)
    ) {
      lines.forEachIndexed { idx, line ->
        DeductionRow(line = line, takes = takes, str = str, lang = lang)
        if (idx < lines.lastIndex) HorizontalDivider(thickness = 1.dp, color = LineSubtle)
      }
    }

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(BgCard)
        .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
      ToggleRow(str.optAddDepletedLabel, addDepleted) { onAddDepleted(!addDepleted) }
      ToggleRow(str.optAddMissingLabel, addMissing) { onAddMissing(!addMissing) }
      if (recipe.isFavorite) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Icon(SpizarniaIcons.HeartFilled, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(22.dp))
          Text(str.inFavouritesRow, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        }
      } else {
        ToggleRow(str.markFavouriteRow, markFavourite) { onMarkFavourite(!markFavourite) }
      }
    }
    Spacer(Modifier.height(8.dp))
  }
}

@Composable
private fun DeductionRow(
  line: DeductionLine,
  takes: SnapshotStateMap<String, Double>,
  str: AppStrings,
  lang: AppLanguage
) {
  val name = line.ingredient.displayName(lang)
  val manual = line.key in takes
  val value = takes[line.key] ?: line.defaultTake
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      IngredientThumb(line.ingredient, size = 40.dp)
      Column(modifier = Modifier.weight(1f)) {
        Text(name, fontFamily = InterFamily, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        Text(
          text = str.deductInRecipe(CookingScaler.formatQty(line.neededQty, line.neededUnit, lang)),
          fontFamily = InterFamily,
          fontSize = 13.sp,
          color = TextTertiary
        )
      }
      when {
        !line.adjustable -> Text(str.deductMissing, fontFamily = InterFamily, fontSize = 14.sp, color = CookRed)
        line.approx && !manual -> Text(
          text = str.deductOtherUnits,
          fontFamily = InterFamily,
          fontSize = 13.sp,
          color = CookAmber,
          textAlign = TextAlign.End,
          modifier = Modifier.widthIn(max = 150.dp)
        )
        else -> Text(
          text = "−${CookingScaler.formatQty(value, line.unit, lang)}",
          fontFamily = ManropeFamily,
          fontSize = 18.sp,
          fontWeight = FontWeight.ExtraBold,
          color = if (value > 0.0) SoftGreenText else TextTertiary
        )
      }
    }
    if (!line.adjustable) return@Column
    if (line.approx && !manual) {
      SmallAction(str.deductManualBtn) { takes[line.key] = 0.0 }
      return@Column
    }
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      val step = CookingDeduction.step(line)
      StepperButton(SpizarniaIcons.Minus, str.decrementQtyContentDesc(name)) {
        takes[line.key] = CookingDeduction.clamp(line, value - step)
      }
      StepperButton(SpizarniaIcons.Plus, str.incrementQtyContentDesc(name)) {
        takes[line.key] = CookingDeduction.clamp(line, value + step)
      }
      Text(
        text = str.deductLeft(CookingScaler.formatQty((line.maxTake - value).coerceAtLeast(0.0), line.unit, lang)),
        fontFamily = InterFamily,
        fontSize = 13.sp,
        color = TextSecondary,
        modifier = Modifier.weight(1f)
      )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      SmallAction(str.deductNotUsedBtn) { takes[line.key] = 0.0 }
      SmallAction(str.deductUsedAllBtn) { takes[line.key] = line.maxTake }
    }
  }
}

// ---------------------------------------------------------------------------------------------
// Timers: dock, running card, full-screen alert

@Composable
private fun TimersDock(
  timers: List<CookingTimer>,
  now: Long,
  lang: AppLanguage,
  str: AppStrings,
  onOpen: (CookingTimer) -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState())
      .padding(horizontal = 12.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    for (t in timers.sortedBy { CookingTimers.remainingMs(it, now) }) {
      val left = CookingTimers.remainingMs(t, now)
      val done = CookingTimers.isFinished(t, now)
      val label = t.label(lang).ifBlank { str.timerDefaultLabel(t.stepIndex + 1) }
      val time = if (t.isPaused) "⏸ ${CookingTimers.formatClock(left)}" else CookingTimers.formatClock(left)
      Row(
        modifier = Modifier
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(24.dp))
          .background(if (done) CookRedBg else BgCard)
          .border(1.dp, if (done) CookRed else LineRegular, RoundedCornerShape(24.dp))
          .clickable(role = Role.Button) { onOpen(t) }
          .clearAndSetSemantics { contentDescription = str.timerPillCd(label, time) }
          .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Icon(
          imageVector = if (done) CookingIcons.TimerDone else CookingIcons.Timer,
          contentDescription = null,
          tint = if (done) CookRed else SoftGreenText,
          modifier = Modifier.size(20.dp)
        )
        Text(label, fontFamily = InterFamily, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary, maxLines = 1)
        Text(time, fontFamily = ManropeFamily, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = if (done) CookRed else SoftGreenText)
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RunningTimerCard(
  timer: CookingTimer,
  now: Long,
  str: AppStrings,
  lang: AppLanguage,
  vm: KitchenViewModel
) {
  val left = CookingTimers.remainingMs(timer, now)
  val done = CookingTimers.isFinished(timer, now)
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(22.dp))
      .background(if (done) CookRedBg else SoftGreenBg)
      .border(1.dp, if (done) CookRed else AccentGreen.copy(alpha = 0.4f), RoundedCornerShape(22.dp))
      .padding(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    val label = timer.label(lang)
    if (label.isNotBlank() || timer.isReminder) {
      Text(
        text = if (timer.isReminder) "$label · ${str.timerReminderTitle}" else label,
        fontFamily = InterFamily,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = TextSecondary
      )
    }
    Text(
      text = CookingTimers.formatClock(left),
      fontFamily = ManropeFamily,
      fontSize = 56.sp,
      fontWeight = FontWeight.ExtraBold,
      color = if (done) CookRed else TextPrimary,
      modifier = Modifier.semantics { contentDescription = "${label.ifBlank { str.timerDoneTitle }} ${CookingTimers.formatClock(left)}" }
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      if (!done) {
        if (timer.isPaused) {
          SmallAction(str.timerResumeBtn, big = true) { vm.resumeCookingTimer(timer.id) }
        } else {
          SmallAction(str.timerPauseBtn, big = true) { vm.pauseCookingTimer(timer.id) }
        }
      }
      SmallAction(str.timerPlusMinuteBtn, big = true) { vm.addCookingTimerMinute(timer.id) }
      SmallAction(if (done) str.timerStopBtn else str.timerCancelBtn, big = true) {
        if (done) vm.dismissCookingTimer(timer.id) else vm.cancelCookingTimer(timer.id)
      }
    }
  }
}

/**
 * Full-screen in-app alert for the earliest ringing timer, with sound and vibration until
 * "Stop" or "+1 min" (or 5 minutes without a reaction). The others wait in line behind it, so two
 * alerts never overwrite each other. Shown over every screen of the app (SpizarniaApp), not only
 * the cooking mode. It sounds while the app is on screen; once the app goes away the ring
 * notification takes over, unless [ringInBackground] (notifications are off: the alert is the
 * only sound left, as before background timers).
 */
@Composable
fun CookingTimerAlert(
  timer: CookingTimer,
  dish: String,
  ringStart: Long,
  isReminder: Boolean,
  ringInBackground: Boolean,
  waiting: Int,
  lang: AppLanguage,
  onStop: () -> Unit,
  onPlusMinute: () -> Unit,
  onOpenStep: () -> Unit
) {
  val str = stringsFor(lang)
  AlarmEffect(key = "${timer.id}:$ringStart", ringInBackground = ringInBackground)
  BackHandler(enabled = true) { onStop() }
  val label = TimerTexts.ringTitle(dish, timer, lang)
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary.copy(alpha = 0.97f))
      .pointerInput(Unit) { detectTapGestures { } }
      .statusBarsPadding()
      .navigationBarsPadding()
      .padding(24.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      modifier = Modifier.verticalScroll(rememberScrollState()),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
      Box(
        modifier = Modifier
          .size(120.dp)
          .clip(CircleShape)
          .background(CookRedBg)
          .border(2.dp, CookRed, CircleShape),
        contentAlignment = Alignment.Center
      ) {
        Icon(CookingIcons.TimerDone, contentDescription = null, tint = CookRed, modifier = Modifier.size(72.dp))
      }
      Text(
        text = if (isReminder) str.timerReminderTitle else str.timerDoneTitle,
        fontFamily = ManropeFamily,
        fontSize = 32.sp,
        fontWeight = FontWeight.ExtraBold,
        color = TextPrimary,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() }
      )
      Text(
        text = label,
        fontFamily = InterFamily,
        fontSize = 22.sp,
        fontWeight = FontWeight.SemiBold,
        color = TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.clickable(role = Role.Button, onClick = onOpenStep)
      )
      BigButton(text = str.timerStopBtn, onClick = onStop, primary = true, modifier = Modifier.fillMaxWidth())
      BigButton(text = str.timerPlusMinuteBtn, onClick = onPlusMinute, primary = false, modifier = Modifier.fillMaxWidth())
      if (waiting > 0) {
        Text(str.timerMoreWaiting(waiting), fontFamily = InterFamily, fontSize = 15.sp, color = CookAmber)
      }
    }
  }
}

/**
 * Alarm sound (looping where the OS allows) and vibration while an alert is shown and the app is
 * started. Follows the lifecycle directly (Compose does not recompose a stopped activity): on
 * ON_STOP it goes quiet so the ring notification is the only sound, unless [ringInBackground].
 */
@Composable
private fun AlarmEffect(key: String, ringInBackground: Boolean) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val keepInBackground by rememberUpdatedState(ringInBackground)
  DisposableEffect(key, lifecycleOwner) {
    var ringtone: Ringtone? = null
    var vibrator: Vibrator? = null
    fun start() {
      if (ringtone != null || vibrator != null) return
      ringtone = startAlarmSound(context)
      vibrator = startVibration(context)
    }
    fun stop() {
      runCatching { ringtone?.stop() }
      runCatching { vibrator?.cancel() }
      ringtone = null
      vibrator = null
    }
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START -> start()
        Lifecycle.Event.ON_STOP -> if (!keepInBackground) stop()
        else -> Unit
      }
    }
    // addObserver replays ON_START when the activity is already started.
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      stop()
    }
  }
}

private fun startAlarmSound(context: Context): Ringtone? = runCatching {
  val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    ?: return@runCatching null
  RingtoneManager.getRingtone(context, uri)?.apply {
    audioAttributes = AudioAttributes.Builder()
      .setUsage(AudioAttributes.USAGE_ALARM)
      .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
      .build()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
    play()
  }
}.getOrNull()

private fun startVibration(context: Context): Vibrator? = runCatching {
  val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    context.getSystemService(VibratorManager::class.java)?.defaultVibrator
  } else {
    @Suppress("DEPRECATION")
    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
  }
  if (vibrator?.hasVibrator() == true) {
    vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0))
  }
  vibrator
}.getOrNull()

/** Wall clock that ticks while [active] (every 250 ms), so remaining times are recomputed from `endsAt`. */
@Composable
fun rememberCookingClock(active: Boolean): Long {
  var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(active) {
    now = System.currentTimeMillis()
    while (active) {
      delay(250)
      now = System.currentTimeMillis()
    }
  }
  return now
}

/** Whether the app may post notifications; checked again every time the app comes back (settings). */
@Composable
fun rememberNotificationsEnabled(): Boolean {
  val context = LocalContext.current
  var enabled by remember { mutableStateOf(TimerNotifications.enabled(context)) }
  LifecycleResumeEffect(context) {
    enabled = TimerNotifications.enabled(context)
    onPauseOrDispose { }
  }
  return enabled
}

/** Whether exact alarms are allowed ("Alarms & reminders"); checked again on every resume. */
@Composable
private fun rememberExactAlarmsAllowed(): Boolean {
  val context = LocalContext.current
  var allowed by remember { mutableStateOf(TimerAlarmScheduler.canScheduleExact(context)) }
  LifecycleResumeEffect(context) {
    allowed = TimerAlarmScheduler.canScheduleExact(context)
    onPauseOrDispose { }
  }
  return allowed
}

/** Opens the app's notification settings (the cook turned notifications off). */
private fun openNotificationSettings(context: Context) {
  val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  runCatching { context.startActivity(intent) }
}

/** Opens "Alarms & reminders" for this app (Android 12+). */
private fun openExactAlarmSettings(context: Context) {
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
  val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  runCatching { context.startActivity(intent) }
}

/**
 * Honest lines above the timers dock: notifications are off (the timer rings only in the open
 * app), and once per install the calm hint to allow exact alarms.
 */
@Composable
private fun TimerPermissionNotices(
  state: KitchenUiState,
  session: CookingSessionState,
  notificationsOn: Boolean,
  str: AppStrings,
  onExactHintDone: () -> Unit
) {
  val context = LocalContext.current
  val exactAllowed = rememberExactAlarmsAllowed()
  val anyRunning = session.timers.any { !it.isPaused }
  val showNotifOff = session.timers.isNotEmpty() && !notificationsOn &&
    (state.notificationsAsked || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU)
  val showExact = anyRunning && !exactAllowed && !state.exactAlarmHintDone &&
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
  if (!showNotifOff && !showExact) return
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    if (showNotifOff) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(CookAmberBg)
          .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
          text = str.notifOffLine,
          fontFamily = InterFamily,
          fontSize = 13.sp,
          color = CookAmber,
          modifier = Modifier.weight(1f)
        )
        SmallAction(str.notifOffBtn) { openNotificationSettings(context) }
      }
    }
    if (showExact) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(BgCard)
          .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(text = str.exactAlarmHint, fontFamily = InterFamily, fontSize = 13.sp, color = TextSecondary)
          SmallAction(str.exactAlarmBtn) {
            onExactHintDone()
            openExactAlarmSettings(context)
          }
        }
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onExactHintDone)
            .semantics { contentDescription = str.closeBtn },
          contentAlignment = Alignment.Center
        ) {
          Icon(SpizarniaIcons.Close, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(18.dp))
        }
      }
    }
  }
}

// ---------------------------------------------------------------------------------------------
// Sheets and dialogs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StepsOverviewSheet(
  steps: List<StepView>,
  currentPage: Int,
  finishPage: Int,
  str: AppStrings,
  onPick: (Int) -> Unit,
  onDismiss: () -> Unit
) {
  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = BgCard) {
    Text(
      text = str.cookStepsOverviewTitle,
      style = MaterialTheme.typography.titleLarge,
      color = TextPrimary,
      modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
    )
    LazyColumn(
      contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      item(key = "prep") { OverviewRow(null, str.cookPrepTitle, currentPage == 0) { onPick(0) } }
      itemsIndexed(steps, key = { _, s -> s.id + s.index }) { i, s ->
        OverviewRow(s, s.plainText, currentPage == i + 1) { onPick(i + 1) }
      }
      item(key = "finish") { OverviewRow(null, str.finishTitle, currentPage == finishPage) { onPick(finishPage) } }
    }
  }
}

@Composable
private fun OverviewRow(step: StepView?, text: String, current: Boolean, onClick: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 56.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(if (current) BgInput else Color.Transparent)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Box(
      modifier = Modifier
        .size(36.dp)
        .clip(CircleShape)
        .background(if (current) AccentGreen else BgInput),
      contentAlignment = Alignment.Center
    ) {
      if (step != null) {
        Text(
          text = "${step.index + 1}",
          fontFamily = ManropeFamily,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 15.sp,
          color = if (current) OnAccentDark else TextPrimary
        )
      } else {
        Icon(CookingIcons.Ingredients, contentDescription = null, tint = if (current) OnAccentDark else TextPrimary, modifier = Modifier.size(20.dp))
      }
    }
    if (step != null) {
      Icon(CookingIcons.action(step.action), contentDescription = null, tint = TextSecondary, modifier = Modifier.size(26.dp))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      color = if (current) TextPrimary else TextSecondary,
      maxLines = 3,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f)
    )
  }
}

@Composable
private fun ServingsDialog(
  recipe: Recipe,
  servings: Int,
  warn: Boolean,
  str: AppStrings,
  onChange: (Int) -> Unit,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = BgCard,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = { Text(str.cookServingsTitle, style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          StepperButton(SpizarniaIcons.Minus, str.cookServingsCd, size = BigTouch) { onChange(servings - 1) }
          Text(
            text = yieldLabel(recipe, servings, str),
            fontFamily = ManropeFamily,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f)
          )
          StepperButton(SpizarniaIcons.Plus, str.cookServingsCd, size = BigTouch) { onChange(servings + 1) }
        }
        if (warn) Text(str.cookServingsWarning, color = CookAmber, fontSize = 14.sp)
      }
    },
    confirmButton = {
      BigButton(text = str.catalogDoneBtn, onClick = onDismiss, primary = true, modifier = Modifier.widthIn(min = 120.dp))
    }
  )
}

// ---------------------------------------------------------------------------------------------
// Small pieces

/** "4 porcje", or "12 szt." for a recipe that yields pieces (plan §B6). */
private fun yieldLabel(recipe: Recipe, servings: Int, str: AppStrings): String {
  if (recipe.yieldMode == Recipe.YIELD_PIECES && recipe.yieldCount > 0) {
    val pieces = (recipe.yieldCount * CookingScaler.factor(recipe, servings)).roundToInt().coerceAtLeast(1)
    return "$pieces ${UnitCode.PCS.label(if (str === PlStrings) AppLanguage.PL else AppLanguage.UK)}"
  }
  return str.servingsShort(servings)
}

private fun stepText(step: StepView): AnnotatedString = buildAnnotatedString {
  for (seg in step.segments) {
    when (seg) {
      is RenderedSegment.Text -> append(seg.text)
      is RenderedSegment.IngredientChip -> withStyle(
        SpanStyle(color = SoftGreenText, background = SoftGreenBg, fontWeight = FontWeight.Bold)
      ) {
        append("\u00A0" + seg.label)
        if (seg.amountText.isNotBlank()) append(" · " + seg.amountText)
        append("\u00A0")
      }
      is RenderedSegment.Quantity -> withStyle(SpanStyle(color = SoftGreenText, fontWeight = FontWeight.Bold)) {
        append(seg.text)
      }
    }
  }
}

@Composable
private fun IngredientThumb(ing: RecipeIngredient, size: Dp) {
  val aisle = remember(ing.ingredientId) {
    SeedCatalog.ingredients.firstOrNull { it.id == ing.ingredientId }?.aisle ?: AisleCategory.PANTRY_SPICES
  }
  val key = remember(ing.ingredientId, ing.namePl, ing.nameUk) {
    ProductVisuals.resolveKey(ing.ingredientId, ing.namePl, ing.nameUk, aisle)
  }
  ProductThumb(visualKey = key, aisle = aisle, size = size)
}

@Composable
private fun HeatIndicator(heat: String, str: AppStrings) {
  val level = when (heat) {
    "low" -> 1
    "medium" -> 2
    "high" -> 3
    else -> 0
  }
  Row(
    modifier = Modifier
      .heightIn(min = 44.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(BgCard)
      .clearAndSetSemantics { contentDescription = str.heatName(heat) }
      .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(2.dp)
  ) {
    for (i in 1..3) {
      Icon(
        CookingIcons.Flame,
        contentDescription = null,
        tint = if (i <= level) CookAmber else LineRegular,
        modifier = Modifier.size(22.dp)
      )
    }
    Spacer(Modifier.width(6.dp))
    Text(str.heatName(heat), fontFamily = InterFamily, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
  }
}

@Composable
private fun MetaPill(icon: ImageVector, text: String) {
  Row(
    modifier = Modifier
      .heightIn(min = 44.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(BgCard)
      .semantics(mergeDescendants = true) {}
      .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Icon(icon, contentDescription = null, tint = CookAmber, modifier = Modifier.size(22.dp))
    Text(text, fontFamily = InterFamily, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
  }
}

@Composable
private fun ToolChip(tool: String, str: AppStrings) {
  Row(
    modifier = Modifier
      .heightIn(min = 40.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(BgInput)
      .semantics(mergeDescendants = true) {}
      .padding(horizontal = 10.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    Icon(CookingIcons.tool(tool), contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    Text(str.toolName(tool), fontFamily = InterFamily, fontSize = 14.sp, color = TextPrimary)
  }
}

@Composable
private fun NoticeCard(
  icon: ImageVector,
  text: String,
  tint: Color,
  background: Color,
  onClick: (() -> Unit)? = null
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .background(background)
      .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
      .semantics(mergeDescendants = true) {}
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
    Text(text, fontFamily = InterFamily, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = tint, modifier = Modifier.weight(1f))
  }
}

@Composable
private fun SectionTitle(text: String) {
  Text(
    text = text.uppercase(),
    style = MaterialTheme.typography.labelMedium,
    color = TextTertiary,
    modifier = Modifier.semantics { heading() }
  )
}

@Composable
private fun ToggleRow(text: String, checked: Boolean, onToggle: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 56.dp)
      .clickable(role = Role.Checkbox, onClick = onToggle)
      .padding(vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    SpizarniaCheckbox(checked = checked, onToggle = onToggle)
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, modifier = Modifier.weight(1f))
  }
}

@Composable
private fun SmallAction(text: String, big: Boolean = false, onClick: () -> Unit) {
  Box(
    modifier = Modifier
      .heightIn(min = if (big) 52.dp else 44.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(BgInput)
      .border(1.dp, LineRegular, RoundedCornerShape(12.dp))
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center
  ) {
    Text(text, fontFamily = InterFamily, fontSize = if (big) 16.sp else 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
  }
}

@Composable
private fun StepperButton(icon: ImageVector, contentDescription: String, size: Dp = 48.dp, onClick: () -> Unit) {
  Box(
    modifier = Modifier
      .size(size)
      .clip(RoundedCornerShape(14.dp))
      .background(BgInput)
      .clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center
  ) {
    Icon(icon, contentDescription = contentDescription, tint = TextPrimary, modifier = Modifier.size(22.dp))
  }
}

@Composable
private fun RoundIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
  Box(
    modifier = Modifier
      .size(52.dp)
      .clip(CircleShape)
      .background(BgInput)
      .clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center
  ) {
    Icon(icon, contentDescription = contentDescription, tint = TextPrimary, modifier = Modifier.size(24.dp))
  }
}

/** The mode's big button: at least 64 dp high, text wraps instead of being cut at 200% font. */
@Composable
private fun BigButton(
  text: String,
  onClick: () -> Unit,
  primary: Boolean,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null
) {
  Row(
    modifier = modifier
      .heightIn(min = BigTouch)
      .clip(RoundedCornerShape(18.dp))
      .background(if (primary) AccentGreen else BgInput)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center
  ) {
    if (icon != null) {
      Icon(icon, contentDescription = null, tint = if (primary) OnAccentDark else TextPrimary, modifier = Modifier.size(26.dp))
      Spacer(Modifier.width(8.dp))
    }
    Text(
      text = text,
      fontFamily = InterFamily,
      fontSize = 18.sp,
      fontWeight = FontWeight.Bold,
      color = if (primary) OnAccentDark else TextPrimary,
      textAlign = TextAlign.Center,
      maxLines = 3,
      overflow = TextOverflow.Ellipsis
    )
  }
}

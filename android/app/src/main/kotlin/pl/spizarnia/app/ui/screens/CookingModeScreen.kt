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
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.saveable.rememberSaveable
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
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.AppStrings
import pl.spizarnia.app.ui.i18n.PlStrings
import pl.spizarnia.app.ui.i18n.UkStrings
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

/** How long the summary of a dish is on the screen before its button works. */
private const val SUMMARY_SEEN_AFTER_MS = 600L

/**
 * The visual cooking mode (plan §B3): "Przygotuj" page, one step per page in a horizontal pager,
 * "Smacznego!" summary. Session (page, servings, timers) lives in the ViewModel and the
 * `cooking_session` row; this screen only renders it.
 */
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
  val takes = rememberSaveable(recipe.id, servings, saver = TakesSaver) { mutableStateMapOf<String, Double>() }
  var addDepleted by rememberSaveable { mutableStateOf(true) }
  var addMissing by rememberSaveable { mutableStateOf(true) }
  var markFavourite by rememberSaveable(recipe.id) { mutableStateOf(false) }

  var showOverview by remember { mutableStateOf(false) }
  var showServings by remember { mutableStateOf(false) }
  var showExit by remember { mutableStateOf(false) }
  var showFinishAsk by remember { mutableStateOf(false) }
  // Closed once, the "notifications are off" line stays closed for this cooking.
  var notifOffClosed by rememberSaveable(recipe.id) { mutableStateOf(false) }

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

  fun finish() {
    val overrides = CookingDeduction.overrides(CookingDeduction.lines(eval), takes)
    if (markFavourite && !recipe.isFavorite) vm.toggleFavorite(recipe.id)
    vm.finishCookingAndDeduct(
      recipe = recipe,
      servings = servings,
      addMissingToShopping = addMissing,
      addDepletedToShopping = addDepleted,
      overrides = overrides
    )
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
    // Top bar: ✕ · dish and step · servings. The pages do not repeat any of it.
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = Dims.Screen, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      CircleIconButton(icon = SpizarniaIcons.Close, contentDescription = str.cookExitCd, onClick = ::requestExit)
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = recipe.title(lang),
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary,
          maxLines = if (currentStep == null) 2 else 1,
          overflow = TextOverflow.Ellipsis
        )
        if (currentStep != null) {
          Text(
            text = listOf(str.stepProgress(currentPage, steps.size), currentStep.section)
              .filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
      Row(
        modifier = Modifier
          .heightIn(min = Dims.ButtonSmall)
          .clip(AppShapes.Control)
          .background(BgInput)
          .clickable(role = Role.Button) { showServings = true }
          .semantics(mergeDescendants = true) { contentDescription = "${str.cookServingsCd}: ${yieldLabel(recipe, servings, str)}" }
          .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Icon(CookingIcons.Servings, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(20.dp))
        Text(
          text = yieldLabel(recipe, servings, str),
          style = MaterialTheme.typography.titleSmall,
          color = TextPrimary,
          maxLines = 1
        )
      }
    }

    // Progress: one segment per step, so "step 1 of 4" fills one of four. Tap: all steps.
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(32.dp)
        .clickable(role = Role.Button) { showOverview = true }
        .semantics { contentDescription = str.cookProgressCd }
        .padding(horizontal = Dims.Screen),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      for (p in 1..steps.size) {
        Box(
          modifier = Modifier
            .weight(1f)
            .height(6.dp)
            .clip(AppShapes.Pill)
            .background(if (p <= currentPage) TextPrimary else BgInput)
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
      showNotificationsOff = !notificationsOn && !notifOffClosed,
      str = str,
      onNotifOffClosed = { notifOffClosed = true },
      onExactHintDone = vm::markExactAlarmHintDone
    )

    // Timers of the other steps; the timer of this step is on the page itself. Tap: its step.
    val elsewhere = session.timers.filter { it.stepIndex != currentPage - 1 }
    if (elsewhere.isNotEmpty()) {
      TimersDock(
        timers = elsewhere,
        now = now,
        lang = lang,
        str = str,
        onOpen = { goTo(it.stepIndex + 1) }
      )
    }

    // Quick taps on "next" run on into the summary: they must not finish the dish and take its products
    // before the cook has seen what will be taken.
    var isSummarySeen by remember { mutableStateOf(false) }
    LaunchedEffect(pagerState.settledPage == finishPage) {
      isSummarySeen = false
      if (pagerState.settledPage == finishPage) {
        delay(SUMMARY_SEEN_AFTER_MS)
        isSummarySeen = true
      }
    }

    BottomActionBar(aboveSystemBar = false) {
      if (currentPage > 0) {
        SecondaryGrayButton(
          text = str.cookPrevBtn,
          leadingIcon = SpizarniaIcons.ChevronLeft,
          onClick = { goTo(currentPage - 1) },
          height = Dims.ButtonLarge,
          modifier = Modifier.weight(1f)
        )
      }
      PrimaryGreenButton(
        text = when (currentPage) {
          finishPage -> str.finishAndDeductBtn
          0 -> str.cookStartStepsBtn
          finishPage - 1 -> str.cookToSummaryBtn
          else -> str.cookNextBtn
        },
        leadingIcon = if (currentPage == finishPage) SpizarniaIcons.Check else null,
        trailingIcon = if (currentPage == finishPage) null else SpizarniaIcons.ChevronRight,
        onClick = {
          if (currentPage == finishPage) {
            if (!isSummarySeen) return@PrimaryGreenButton
            // The cake may still be in the oven: its timer ends with the cooking.
            if (CookingTimers.running(session, System.currentTimeMillis()).isEmpty()) finish() else showFinishAsk = true
          } else {
            goTo(currentPage + 1)
          }
        },
        height = Dims.ButtonLarge,
        modifier = Modifier.weight(1f)
      )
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
    val close = {
      showNotifAsk = false
      vm.markNotificationsAsked()
    }
    AppDialog(
      title = str.notifAskTitle,
      text = if (TimerNotifications.MUTE_SILENCES_RING) str.notifAskBody + " " + str.notifAskMutedNote else str.notifAskBody,
      confirmText = str.notifAskAllowBtn,
      onConfirm = {
        close()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
      },
      extraText = str.notifAskLaterBtn,
      onExtra = close,
      buttonHeight = Dims.ButtonLarge,
      onDismiss = close
    )
  }

  if (showFinishAsk) {
    AppDialog(
      title = str.finishTimersTitle,
      text = str.finishTimersBody(
        CookingTimers.running(session, now).joinToString { "${TimerTexts.label(it, lang)} ${CookingTimers.formatClock(CookingTimers.remainingMs(it, now))}" }
      ),
      confirmText = str.exitCookingStayBtn,
      onConfirm = { showFinishAsk = false },
      extraText = str.exitCookingEndBtn,
      onExtra = {
        showFinishAsk = false
        finish()
      },
      buttonHeight = Dims.ButtonLarge,
      onDismiss = { showFinishAsk = false }
    )
  }

  // Green keeps you cooking; leaving is grey, and what also stops the timers is marked as such.
  if (showExit) {
    AppDialog(
      title = str.exitCookingTitle,
      text = str.exitCookingBody,
      confirmText = str.exitCookingStayBtn,
      onConfirm = { showExit = false },
      extraText = str.exitCookingKeepBtn,
      onExtra = {
        showExit = false
        vm.closeCookingSteps()
      },
      dismissText = str.exitCookingEndBtn,
      dismissDanger = true,
      onDismissButton = {
        showExit = false
        vm.endCookingSession()
      },
      buttonHeight = Dims.ButtonLarge,
      onDismiss = { showExit = false }
    )
  }
}

/** The corrected amounts of the summary, so that a turned phone does not forget them. */
private val TakesSaver = listSaver<SnapshotStateMap<String, Double>, Any>(
  save = { map -> map.toMap().flatMap { (key, take) -> listOf(key, take) } },
  restore = { saved ->
    mutableStateMapOf<String, Double>().apply { saved.chunked(2).forEach { (key, take) -> put(key as String, take as Double) } }
  }
)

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
      style = MaterialTheme.typography.headlineLarge,
      color = TextPrimary,
      modifier = Modifier.semantics { heading() }
    )

    for (p in recipe.prepAhead) {
      NoticeCard(
        icon = CookingIcons.Timer,
        text = if (lang == AppLanguage.PL) p.textPl.ifBlank { p.textUk } else p.textUk.ifBlank { p.textPl },
        warning = true
      )
    }
    if (ovenHint != null) {
      NoticeCard(
        icon = CookingIcons.Oven,
        text = str.cookOvenPreheat(ovenHint.oven.celsius, ovenHint.oven.mode, ovenHint.minutesUntil)
      )
    }

    SectionEyebrow(str.cookPrepIngredientsHeader)
    AppCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), spacing = 0.dp) {
      eval.details.forEachIndexed { idx, detail ->
        PrepIngredientRow(eval = eval, detail = detail, k = k, state = state, vm = vm, str = str, lang = lang)
        if (idx < eval.details.lastIndex) HorizontalDivider(thickness = 1.dp, color = LineSubtle)
      }
    }

    if (tools.isNotEmpty()) {
      SectionEyebrow(str.cookToolsHeader)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        for (tool in tools) ToolChip(tool.id, str, tool.count)
      }
    }
    Spacer(Modifier.height(8.dp))
  }
}

@Composable
private fun PrepIngredientRow(
  eval: RecipeEvaluation,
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
  // "At home" and "missing" need no words: a green tick, or a button that puts it on the list.
  val statusText = when (detail.status) {
    IngredientStatus.ENOUGH, IngredientStatus.MISSING -> null
    // Salt that is not in the pantry is taken for granted: there are no other units to speak of.
    IngredientStatus.ENOUGH_APPROX -> if (detail.takes.isEmpty()) null else str.cookStatusOtherUnits
    IngredientStatus.PARTIAL -> str.cookStatusPartly(CookingScaler.formatQty(detail.haveQty, detail.haveUnit, lang))
  }
  val needsBuying = detail.status == IngredientStatus.PARTIAL || detail.status == IngredientStatus.MISSING
  val inShopping = needsBuying && state.dishNeeds.isOnList(eval, detail, state.shoppingList)
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 68.dp)
      .padding(vertical = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    IngredientThumb(ing, size = Dims.ProductPhoto)
    Column(
      modifier = Modifier
        .weight(1f)
        .semantics(mergeDescendants = true) {},
      verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
      Text(text = name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
      Text(
        text = listOf(
          amountText,
          ing.note(lang),
          if (ing.optional) str.optionalIngredient.lowercase() else ""
        ).filter { it.isNotBlank() }.joinToString(" · "),
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary
      )
      if (statusText != null) {
        Text(
          text = statusText,
          style = MaterialTheme.typography.bodyMedium,
          color = if (needsBuying) StateWarn else TextSecondary
        )
      }
      if (amount.roughlyRounded) {
        Text(text = str.eggsRoundedNote, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
      }
    }
    if (needsBuying) {
      SecondaryGrayButton(
        text = if (inShopping) str.cookInList else str.cookAddToList,
        leadingIcon = if (inShopping) SpizarniaIcons.Check else SpizarniaIcons.Plus,
        onClick = { vm.toggleRecipeIngredientInShopping(eval, detail) },
        height = Dims.ButtonSmall,
        modifier = Modifier.semantics {
          contentDescription = if (inShopping) str.removeIngredientFromListContentDesc(name)
          else str.addIngredientToListContentDesc(name)
        }
      )
    } else {
      Icon(
        imageVector = SpizarniaIcons.Check,
        contentDescription = str.cookStatusHave,
        tint = AccentGreen,
        modifier = Modifier.size(24.dp)
      )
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
    // The oven needs ~12 minutes before the first oven step: switch it on during this one.
    if (ovenReminder != null && ovenReminder.stepIndex == step.index) {
      NoticeCard(
        icon = CookingIcons.Oven,
        text = if (ovenReminder.minutesLater == 0) str.ovenTurnOnBanner(ovenReminder.oven.celsius, ovenReminder.oven.mode)
        else str.ovenTurnOnLaterBanner(ovenReminder.oven.celsius, ovenReminder.oven.mode, ovenReminder.minutesLater),
        warning = true
      )
    }

    // What to do, in one picture and one word; the number of the step stands in the top bar.
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
      Box(
        modifier = Modifier
          .size(88.dp)
          .clip(AppShapes.Card)
          .background(BgCard),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = CookingIcons.action(step.action),
          contentDescription = null,
          tint = TextPrimary,
          modifier = Modifier.size(60.dp)
        )
      }
      Text(
        text = str.actionName(step.action),
        style = MaterialTheme.typography.headlineMedium,
        color = TextPrimary,
        modifier = Modifier.weight(1f)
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
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        for (card in step.ingredients) {
          val missing = statusByKey[card.key] == IngredientStatus.MISSING
          Row(
            modifier = Modifier
              .clip(AppShapes.Control)
              .background(BgCard)
              .clearAndSetSemantics {
                contentDescription = str.ingredientChipCd(card.ingredient.displayName(lang), card.amountText)
              }
              .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            IngredientThumb(card.ingredient, size = Dims.ProductPhoto)
            Column {
              Text(text = card.ingredient.displayName(lang), fontFamily = InterFamily, fontSize = 16.sp, color = TextSecondary)
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (card.amountText.isNotBlank()) {
                  Text(
                    text = card.amountText,
                    fontFamily = ManropeFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                  )
                }
                if (missing) Text(text = str.cookStatusMissing, style = MaterialTheme.typography.bodyMedium, color = StateWarn)
              }
            }
          }
        }
      }
      if (step.ingredients.any { it.amount.roughlyRounded }) {
        Text(text = str.eggsRoundedNote, style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
      }
    }

    val hasMeta = step.heat.isNotBlank() || step.oven != null || step.tools.isNotEmpty()
    if (hasMeta) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        if (step.heat.isNotBlank()) HeatIndicator(step.heat, str)
        step.oven?.let { oven ->
          MetaPill(icon = CookingIcons.Oven, text = str.ovenBadge(oven.celsius, oven.mode))
        }
        for (tool in step.tools.distinct()) ToolChip(tool, str)
      }
    }
    if (bakingNote) {
      Text(text = str.bakingTimeNote, style = MaterialTheme.typography.bodyLarge, color = StateWarn)
    }

    step.timers.forEachIndexed { i, spec ->
      val timerId = CookingTimers.timerId(step.id, i)
      val running = session.timers.firstOrNull { it.id == timerId }
      if (running == null) {
        SecondaryGrayButton(
          text = str.timerStartBtn(CookingTimers.formatSpec(spec.minSec, spec.maxSec, lang)),
          onClick = {
            val stepNo = step.index + 1
            vm.startCookingTimer(step, i, PlStrings.timerDefaultLabel(stepNo), UkStrings.timerDefaultLabel(stepNo))
            onTimerStarted()
          },
          leadingIcon = CookingIcons.Timer,
          height = Dims.ButtonLarge,
          modifier = Modifier.fillMaxWidth()
        )
      } else {
        RunningTimerCard(running, now, str, lang, vm)
      }
    }
    if (step.fromText && (step.timers.isNotEmpty() || step.ingredients.isNotEmpty())) {
      Text(text = str.textStepHint, style = MaterialTheme.typography.bodyMedium, color = TextTertiary)
    }

    if (parallel != null && session.timers.any { it.stepIndex == step.index }) {
      NoticeCard(
        icon = CookingIcons.Background,
        text = str.parallelHint(parallel + 1),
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
  // The numbers are right for most dinners, so the controls stay folded until a row is tapped.
  var openKey by remember { mutableStateOf<String?>(null) }
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = Dims.Screen, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = str.finishTitle,
        style = MaterialTheme.typography.headlineLarge,
        color = TextPrimary,
        modifier = Modifier.semantics { heading() }
      )
      Text(text = str.finishSubtitle, style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
    }

    AppCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), spacing = 0.dp) {
      lines.forEachIndexed { idx, line ->
        DeductionRow(
          line = line,
          takes = takes,
          open = openKey == line.key,
          onOpen = { openKey = if (openKey == line.key) null else line.key },
          str = str,
          lang = lang
        )
        if (idx < lines.lastIndex) HorizontalDivider(thickness = 1.dp, color = LineSubtle)
      }
    }

    AppCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), spacing = 0.dp) {
      ToggleRow(str.optAddDepletedLabel, addDepleted) { onAddDepleted(!addDepleted) }
      HorizontalDivider(thickness = 1.dp, color = LineSubtle)
      ToggleRow(str.optAddMissingLabel, addMissing) { onAddMissing(!addMissing) }
      if (!recipe.isFavorite) {
        HorizontalDivider(thickness = 1.dp, color = LineSubtle)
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
  open: Boolean,
  onOpen: () -> Unit,
  str: AppStrings,
  lang: AppLanguage
) {
  val name = line.shown.displayName(lang)
  val value = takes[line.key] ?: line.defaultTake
  // In the pantry in other units ("1 pack" against "200 g"): nothing is taken off until asked for.
  val untouchedApprox = line.approx && line.key !in takes
  Column(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 60.dp)
        .clip(AppShapes.Inner)
        .then(if (line.adjustable) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier)
        .padding(vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      IngredientThumb(line.shown, size = Dims.ProductPhoto)
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Text(
          text = when {
            !line.adjustable -> str.deductMissing
            untouchedApprox -> str.deductOtherUnits
            else -> str.deductLeft(CookingScaler.formatQty((line.maxTake - value).coerceAtLeast(0.0), line.unit, lang))
          },
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary
        )
      }
      if (line.adjustable) {
        Text(
          text = when {
            untouchedApprox || value <= 0.0 -> "0"
            else -> (if (line.isEstimate && value == line.defaultTake) "≈ " else "") + "−${CookingScaler.formatQty(value, line.unit, lang)}"
          },
          fontFamily = ManropeFamily,
          fontSize = 18.sp,
          fontWeight = FontWeight.ExtraBold,
          color = if (untouchedApprox || value <= 0.0) TextTertiary else TextPrimary
        )
        Icon(
          imageVector = if (open) SpizarniaIcons.ChevronUp else SpizarniaIcons.ChevronDown,
          contentDescription = null,
          tint = TextTertiary,
          modifier = Modifier.size(20.dp)
        )
      }
    }
    if (open && line.adjustable) {
      val step = CookingDeduction.step(line)
      Row(verticalAlignment = Alignment.CenterVertically) {
        SquareIconButton(
          icon = SpizarniaIcons.Minus,
          contentDescription = str.decrementQtyContentDesc(name),
          onClick = { takes[line.key] = CookingDeduction.clamp(line, value - step) },
          size = Dims.Button
        )
        Text(
          text = CookingScaler.formatQty(value, line.unit, lang),
          style = MaterialTheme.typography.titleLarge,
          color = TextPrimary,
          textAlign = TextAlign.Center,
          modifier = Modifier.weight(1f)
        )
        SquareIconButton(
          icon = SpizarniaIcons.Plus,
          contentDescription = str.incrementQtyContentDesc(name),
          onClick = { takes[line.key] = CookingDeduction.clamp(line, value + step) },
          size = Dims.Button
        )
      }
      Text(
        text = str.deductInRecipe(CookingScaler.formatQty(line.neededQty, line.neededUnit, lang)),
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
      )
      Row(modifier = Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryGrayButton(str.deductNotUsedBtn, { takes[line.key] = 0.0 }, Modifier.weight(1f), height = Dims.ButtonSmall)
        SecondaryGrayButton(str.deductUsedAllBtn, { takes[line.key] = line.maxTake }, Modifier.weight(1f), height = Dims.ButtonSmall)
      }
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
      .padding(horizontal = Dims.Screen, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    for (t in timers.sortedBy { CookingTimers.remainingMs(it, now) }) {
      val left = CookingTimers.remainingMs(t, now)
      val done = CookingTimers.isFinished(t, now)
      val label = t.label(lang).ifBlank { str.timerDefaultLabel(t.stepIndex + 1) }
      val clock = CookingTimers.formatClock(left)
      val time = if (t.isPaused) "${str.timerPausedLabel} $clock" else clock
      Row(
        modifier = Modifier
          .heightIn(min = Dims.ButtonSmall)
          .clip(AppShapes.Pill)
          .background(BgInput)
          .clickable(role = Role.Button) { onOpen(t) }
          .clearAndSetSemantics { contentDescription = str.timerPillCd(label, time) }
          .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Icon(
          imageVector = if (done) CookingIcons.TimerDone else CookingIcons.Timer,
          contentDescription = null,
          tint = if (done) StateDanger else TextSecondary,
          modifier = Modifier.size(20.dp)
        )
        Text(label, style = MaterialTheme.typography.bodyLarge, color = TextSecondary, maxLines = 1)
        Text(
          text = time,
          fontFamily = ManropeFamily,
          fontSize = 16.sp,
          fontWeight = FontWeight.ExtraBold,
          color = if (done) StateDanger else TextPrimary
        )
      }
    }
  }
}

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
  AppCard(spacing = 8.dp) {
    val label = timer.label(lang)
    if (label.isNotBlank() || timer.isReminder) {
      Text(
        text = if (timer.isReminder) "$label · ${str.timerReminderTitle}" else label,
        style = MaterialTheme.typography.bodyLarge,
        color = TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
      )
    }
    Text(
      text = CookingTimers.formatClock(left),
      fontFamily = ManropeFamily,
      fontSize = 56.sp,
      lineHeight = 64.sp,
      fontWeight = FontWeight.ExtraBold,
      color = if (done) StateDanger else TextPrimary,
      textAlign = TextAlign.Center,
      modifier = Modifier
        .fillMaxWidth()
        .semantics { contentDescription = "${label.ifBlank { str.timerDoneTitle }} ${CookingTimers.formatClock(left)}" }
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      SecondaryGrayButton(
        text = when {
          done -> str.timerStopBtn
          timer.isPaused -> str.timerResumeBtn
          else -> str.timerPauseBtn
        },
        onClick = {
          when {
            done -> vm.dismissCookingTimer(timer.id)
            timer.isPaused -> vm.resumeCookingTimer(timer.id)
            else -> vm.pauseCookingTimer(timer.id)
          }
        },
        height = Dims.ButtonLarge,
        modifier = Modifier.weight(1f)
      )
      SecondaryGrayButton(
        text = str.timerPlusMinuteBtn,
        onClick = { vm.addCookingTimerMinute(timer.id) },
        height = Dims.ButtonLarge,
        modifier = Modifier.weight(1f)
      )
    }
    if (!done) {
      TextLinkButton(
        text = str.timerCancelBtn,
        onClick = { vm.cancelCookingTimer(timer.id) },
        modifier = Modifier.align(Alignment.CenterHorizontally)
      )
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
  // A window of its own: an open sheet or dialog is one too, and would cover the alert.
  Dialog(
    onDismissRequest = onStop,
    properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false)
  ) {
    TimerAlertContent(timer, dish, ringStart, isReminder, ringInBackground, waiting, lang, onStop, onPlusMinute, onOpenStep)
  }
}

@Composable
private fun TimerAlertContent(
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
  val label = TimerTexts.ringTitle(dish, timer, lang)
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
      .pointerInput(Unit) { detectTapGestures { } }
      .statusBarsPadding()
      .navigationBarsPadding()
      .padding(Dims.Screen)
  ) {
    Column(
      modifier = Modifier
        .align(Alignment.Center)
        .padding(bottom = 180.dp)
        .verticalScroll(rememberScrollState()),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      Box(
        modifier = Modifier
          .size(120.dp)
          .clip(CircleShape)
          .background(BgCard),
        contentAlignment = Alignment.Center
      ) {
        Icon(CookingIcons.TimerDone, contentDescription = null, tint = StateDanger, modifier = Modifier.size(64.dp))
      }
      Text(
        text = if (isReminder) str.timerReminderTitle else str.timerDoneTitle,
        style = MaterialTheme.typography.headlineLarge,
        color = TextPrimary,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() }
      )
      Text(
        text = label,
        style = MaterialTheme.typography.titleLarge,
        color = TextSecondary,
        textAlign = TextAlign.Center
      )
      if (waiting > 0) {
        Text(str.timerMoreWaiting(waiting), style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
      }
      TextLinkButton(text = str.timerOpenStepBtn, onClick = onOpenStep)
    }
    // Always in the same place at the bottom, where a wet thumb expects them.
    Column(
      modifier = Modifier.align(Alignment.BottomCenter),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      PrimaryGreenButton(str.timerStopBtn, onStop, Modifier.fillMaxWidth(), height = Dims.ButtonLarge)
      SecondaryGrayButton(str.timerPlusMinuteBtn, onPlusMinute, Modifier.fillMaxWidth(), height = Dims.ButtonLarge)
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
  var resumes by remember { mutableIntStateOf(0) }
  LifecycleResumeEffect(context) {
    resumes++
    onPauseOrDispose { }
  }
  // On the iPhone the answer comes a moment after the return, and is watched here.
  return remember(context, resumes) { derivedStateOf { TimerNotifications.enabled(context) } }.value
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

/** Whether the phone holds the app back while it is away ("Restricted" battery use); checked again on every resume. */
@Composable
private fun rememberBackgroundRestricted(): Boolean {
  val context = LocalContext.current
  var restricted by remember { mutableStateOf(TimerNotifications.isBackgroundRestricted(context)) }
  LifecycleResumeEffect(context) {
    restricted = TimerNotifications.isBackgroundRestricted(context)
    onPauseOrDispose { }
  }
  return restricted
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
  showNotificationsOff: Boolean,
  str: AppStrings,
  onNotifOffClosed: () -> Unit,
  onExactHintDone: () -> Unit
) {
  val context = LocalContext.current
  val exactAllowed = rememberExactAlarmsAllowed()
  val anyRunning = session.timers.any { !it.isPaused }
  val showNotifOff = session.timers.isNotEmpty() && showNotificationsOff &&
    (state.notificationsAsked || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU)
  val showExact = anyRunning && !exactAllowed && !state.exactAlarmHintDone &&
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
  val restricted = rememberBackgroundRestricted()
  var restrictedClosed by rememberSaveable { mutableStateOf(false) }
  // One at a time: two of them would push the step off the screen.
  when {
    showNotifOff -> NoticeStrip(
      text = str.notifOffLine,
      action = str.notifOffBtn,
      closeDescription = str.closeBtn,
      onAction = { openNotificationSettings(context) },
      onClose = onNotifOffClosed
    )
    showExact -> NoticeStrip(
      text = str.exactAlarmHint,
      action = str.exactAlarmBtn,
      closeDescription = str.closeBtn,
      onAction = {
        onExactHintDone()
        openExactAlarmSettings(context)
      },
      onClose = onExactHintDone
    )
    anyRunning && restricted && !restrictedClosed -> NoticeStrip(
      text = str.backgroundRestrictedLine,
      action = str.exactAlarmBtn,
      closeDescription = str.closeBtn,
      onAction = { openAppSettings(context) },
      onClose = { restrictedClosed = true }
    )
  }
}

/** A hint above the bottom bar: says what is wrong, offers the fix, and can be closed. */
@Composable
private fun NoticeStrip(
  text: String,
  action: String,
  closeDescription: String,
  onAction: () -> Unit,
  onClose: () -> Unit
) {
  Box(modifier = Modifier.padding(horizontal = Dims.Screen, vertical = 8.dp)) {
    AppCard(padding = PaddingValues(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 12.dp), spacing = 4.dp) {
      Row(verticalAlignment = Alignment.Top) {
        Text(
          text = text,
          style = MaterialTheme.typography.bodyMedium,
          color = TextPrimary,
          modifier = Modifier.weight(1f).padding(top = 12.dp)
        )
        CircleIconButton(
          icon = SpizarniaIcons.Close,
          contentDescription = closeDescription,
          onClick = onClose,
          backgroundColor = Color.Transparent,
          iconTint = TextTertiary
        )
      }
      SecondaryGrayButton(text = action, onClick = onAction, height = Dims.ButtonSmall)
    }
  }
}

// ---------------------------------------------------------------------------------------------
// Sheets and dialogs

@Composable
private fun StepsOverviewSheet(
  steps: List<StepView>,
  currentPage: Int,
  finishPage: Int,
  str: AppStrings,
  onPick: (Int) -> Unit,
  onDismiss: () -> Unit
) {
  AppSheet(onDismiss = onDismiss, title = str.cookStepsOverviewTitle, scrollable = false) {
    LazyColumn {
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
      .heightIn(min = 64.dp)
      .clip(AppShapes.Inner)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    // White circle: you are here.
    Box(
      modifier = Modifier
        .size(36.dp)
        .clip(CircleShape)
        .background(if (current) TextPrimary else BgOnCard),
      contentAlignment = Alignment.Center
    ) {
      if (step != null) {
        Text(
          text = "${step.index + 1}",
          fontFamily = ManropeFamily,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 16.sp,
          color = if (current) OnAccentDark else TextPrimary
        )
      } else {
        Icon(
          imageVector = CookingIcons.Ingredients,
          contentDescription = null,
          tint = if (current) OnAccentDark else TextPrimary,
          modifier = Modifier.size(20.dp)
        )
      }
    }
    Text(
      text = text,
      style = MaterialTheme.typography.bodyLarge,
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
  AppDialog(
    title = str.cookServingsTitle,
    confirmText = str.catalogDoneBtn,
    onConfirm = onDismiss,
    onDismiss = onDismiss
  ) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      SquareIconButton(
        icon = SpizarniaIcons.Minus,
        contentDescription = str.decrementQtyContentDesc(str.servingsLabel),
        onClick = { onChange(servings - 1) },
        size = Dims.ButtonLarge,
        enabled = servings > 1
      )
      Text(
        text = yieldLabel(recipe, servings, str),
        style = MaterialTheme.typography.headlineSmall,
        color = TextPrimary,
        textAlign = TextAlign.Center,
        modifier = Modifier.weight(1f)
      )
      SquareIconButton(
        icon = SpizarniaIcons.Plus,
        contentDescription = str.incrementQtyContentDesc(str.servingsLabel),
        onClick = { onChange(servings + 1) },
        size = Dims.ButtonLarge
      )
    }
    if (warn) Text(str.cookServingsWarning, style = MaterialTheme.typography.bodyMedium, color = StateWarn)
  }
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

/**
 * The step with its ingredients in bold: "Podsmaż **cebulę (1 szt.)**, dodaj…". No coloured boxes:
 * they broke in half at the end of a line and pushed the comma away.
 */
private fun stepText(step: StepView): AnnotatedString = buildAnnotatedString {
  val strong = SpanStyle(fontWeight = FontWeight.ExtraBold)
  for (seg in step.segments) {
    when (seg) {
      is RenderedSegment.Text -> append(seg.text)
      is RenderedSegment.IngredientChip -> withStyle(strong) {
        append(seg.label)
        if (seg.amountText.isNotBlank()) append(" (" + seg.amountText.replace(' ', '\u00A0') + ")")
      }
      is RenderedSegment.Quantity -> withStyle(strong) { append(seg.text) }
    }
  }
}

@Composable
private fun IngredientThumb(ing: RecipeIngredient, size: Dp) {
  val aisle = remember(ing.ingredientId) {
    SeedCatalog.ingredient(ing.ingredientId)?.aisle ?: AisleCategory.PANTRY_SPICES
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
  FactPill(contentDescription = str.heatName(heat), text = str.heatName(heat)) {
    Row {
      for (i in 1..3) {
        Icon(
          imageVector = CookingIcons.Flame,
          contentDescription = null,
          tint = if (i <= level) StateWarn else TextDisabled,
          modifier = Modifier.size(20.dp)
        )
      }
    }
  }
}

@Composable
private fun MetaPill(icon: ImageVector, text: String) {
  FactPill(contentDescription = text, text = text) {
    Icon(icon, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
  }
}

@Composable
private fun ToolChip(tool: String, str: AppStrings, count: Int = 1) =
  MetaPill(CookingIcons.tool(tool), if (count > 1) "${str.toolName(tool)} ×$count" else str.toolName(tool))

/** Heat, oven or a tool: a fact to read, all three the same size. */
@Composable
private fun FactPill(contentDescription: String, text: String, glyph: @Composable () -> Unit) {
  Row(
    modifier = Modifier
      .heightIn(min = 44.dp)
      .clip(AppShapes.Control)
      .background(BgCard)
      .clearAndSetSemantics { this.contentDescription = contentDescription }
      .padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    glyph()
    Text(text, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
  }
}

/** Something to know before going on. [warning] only tints the icon: the text says the rest. */
@Composable
private fun NoticeCard(
  icon: ImageVector,
  text: String,
  warning: Boolean = false,
  onClick: (() -> Unit)? = null
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(AppShapes.Card)
      .background(BgCard)
      .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
      .semantics(mergeDescendants = true) {}
      .padding(16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (warning) StateWarn else TextSecondary,
      modifier = Modifier.size(24.dp)
    )
    Text(text, style = MaterialTheme.typography.bodyLarge, color = TextPrimary, modifier = Modifier.weight(1f))
    if (onClick != null) {
      Icon(SpizarniaIcons.ChevronRight, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(20.dp))
    }
  }
}

@Composable
private fun ToggleRow(text: String, checked: Boolean, onToggle: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 60.dp)
      .toggleable(value = checked, role = Role.Switch) { onToggle() }
      .padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(text = text, style = MaterialTheme.typography.bodyLarge, color = TextPrimary, modifier = Modifier.weight(1f))
    AppSwitch(checked = checked)
  }
}

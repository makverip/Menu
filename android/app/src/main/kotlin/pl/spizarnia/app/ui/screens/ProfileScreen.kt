package pl.spizarnia.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import pl.spizarnia.app.data.FamilyCode
import pl.spizarnia.app.model.*
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.data.CommunityClient
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

private enum class ProfileSubView {
  MAIN,
  FAVORITES,
  HISTORY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
  state: KitchenUiState,
  vm: KitchenViewModel
) {
  val lang = state.language
  val str = stringsFor(lang)
  val context = LocalContext.current

  var subView by remember { mutableStateOf(ProfileSubView.MAIN) }
  var showJoinDialog by remember { mutableStateOf(false) }
  var showSuggestDialog by remember { mutableStateOf(false) }
  var showStoreSheet by remember { mutableStateOf(false) }
  var showLangSheet by remember { mutableStateOf(false) }
  var showNewRecipeSheet by remember { mutableStateOf(false) }

  if (subView != ProfileSubView.MAIN) {
    ProfileLibrarySubScreen(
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
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(22.dp)
  ) {
    // Top Header: 44dp Back button + "Профіль"
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      CircleIconButton(
        icon = SpizarniaIcons.ChevronLeft,
        contentDescription = str.cancelBtn,
        onClick = { vm.setProfileOpen(false) }
      )
      Text(
        text = str.profileTitle,
        style = MaterialTheme.typography.headlineSmall,
        color = TextPrimary
      )
    }

    // 1. Спільна комора (exact layout from 05_profile.clean.html)
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(22.dp))
        .background(BgCard)
        .padding(22.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(SoftGreenBg),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = SpizarniaIcons.FamilyUsers,
            contentDescription = null,
            tint = SoftGreenText,
            modifier = Modifier.size(22.dp)
          )
        }
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
          Text(
            text = str.sharedPantryTitle,
            fontFamily = InterFamily,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
          )
          Text(
            text = str.sharedPantrySubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
          )
        }
      }

      // Family Code Box (#1C1C1C, radius 14dp) + Share (#3FD37A — only green button on Profile!)
      val hasFamily = FamilyCode.isValid(state.familyCode)
      val displayCode = FamilyCode.format(state.familyCode)
      val codeBoxModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(BgInput)
        .padding(horizontal = 16.dp, vertical = 14.dp)

      if (hasFamily) {
        // The code ("ABCD-EFGH-JKMN") is too wide to sit beside the button on a phone: stack them.
        Column(
          modifier = codeBoxModifier,
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FamilyCodeLabel(str.yourFamilyCodeLabel)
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
          FamilyCodeButton(
            text = str.shareCodeBtn,
            isBusy = state.isSyncingFamily,
            onClick = {
              val msg = if (lang == AppLanguage.PL) {
                "Dołącz do naszej wspólnej spiżarni w aplikacji Spiżarnia! Kod rodziny: $displayCode"
              } else {
                "Приєднуйся до нашої спільної комори в додатку Spiżarnia! Код сім'ї: $displayCode"
              }
              val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, msg)
              }
              context.startActivity(Intent.createChooser(intent, str.shareCodeBtn))
            },
            modifier = Modifier.fillMaxWidth()
          )
        }
      } else {
        Row(
          modifier = codeBoxModifier,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          // weight(1f): the button is measured first, the hint wraps in whatever is left.
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            FamilyCodeLabel(str.yourFamilyCodeLabel)
            Text(
              text = str.noFamilyCodeHint,
              fontFamily = InterFamily,
              fontSize = 15.sp,
              color = TextSecondary
            )
          }
          FamilyCodeButton(
            text = str.createFamilyBtn,
            isBusy = state.isSyncingFamily,
            onClick = { vm.createFamily() }
          )
        }
      }

      Text(
        text = str.haveCodeJoinBtn,
        fontFamily = InterFamily,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = TextSecondary,
        textDecoration = TextDecoration.Underline,
        modifier = Modifier
          .align(Alignment.CenterHorizontally)
          .clickable { showJoinDialog = true }
          .padding(vertical = 4.dp)
      )
    }

    // 2. Settings Group: Мій магазин · Мова · Не гасити екран у магазині
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(22.dp))
        .background(BgCard)
        .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
      ProfileActionRow(
        icon = SpizarniaIcons.Storefront,
        title = str.myStoreRow,
        trailingValue = state.selectedStore.name,
        onClick = { showStoreSheet = true }
      )
      HorizontalDivider(thickness = 1.dp, color = LineSubtle)
      ProfileActionRow(
        icon = SpizarniaIcons.Globe,
        title = str.languageRow,
        trailingValue = state.language.displayName,
        onClick = { showLangSheet = true }
      )
      HorizontalDivider(thickness = 1.dp, color = LineSubtle)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 60.dp)
          .clickable { vm.setKeepScreenOn(!state.keepScreenOn) }
          .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = SpizarniaIcons.PhoneScreen,
          contentDescription = null,
          tint = TextSecondary,
          modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = str.keepScreenOnRow,
            style = MaterialTheme.typography.bodyLarge,
            color = TextPrimary
          )
          Text(
            text = str.keepScreenOnHint,
            fontFamily = InterFamily,
            fontSize = 12.sp,
            color = TextTertiary
          )
        }
        SpizarniaCheckbox(
          checked = state.keepScreenOn,
          onToggle = { vm.setKeepScreenOn(!state.keepScreenOn) },
          size = 22.dp
        )
      }
    }

    // 3. Library Group: Улюблені страви · Історія приготування · Додати власний рецепт
    val favCount = state.recipes.count { it.isFavorite }
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(22.dp))
        .background(BgCard)
        .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
      ProfileActionRow(
        icon = SpizarniaIcons.HeartOutline,
        title = str.favoriteDishesRow,
        trailingValue = favCount.toString(),
        onClick = { subView = ProfileSubView.FAVORITES }
      )
      HorizontalDivider(thickness = 1.dp, color = LineSubtle)
      ProfileActionRow(
        icon = SpizarniaIcons.Clock,
        title = str.cookHistoryRow,
        trailingValue = if (state.history.isNotEmpty()) state.history.size.toString() else null,
        onClick = { subView = ProfileSubView.HISTORY }
      )
      HorizontalDivider(thickness = 1.dp, color = LineSubtle)
      ProfileActionRow(
        icon = SpizarniaIcons.Plus,
        title = str.addOwnRecipeRow,
        trailingValue = null,
        onClick = { showNewRecipeSheet = true }
      )
      HorizontalDivider(thickness = 1.dp, color = LineSubtle)
      ProfileActionRow(
        icon = SpizarniaIcons.ChevronRight,
        title = str.suggestNewRecipeCta,
        trailingValue = null,
        onClick = { showSuggestDialog = true }
      )
    }

    // 4. Data sources: the attribution required by the data licences (ODbL, CC BY-SA)
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(22.dp))
        .background(BgCard)
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Text(
        text = str.openDataLicensesRow,
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary
      )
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
      Text(
        text = linkedBody,
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary
      )
    }
  }

  if (showSuggestDialog) {
    SuggestionDialog(
      lang = lang,
      kinds = listOf(CommunityClient.SuggestionKind.NEW_RECIPE, CommunityClient.SuggestionKind.OTHER),
      onDismiss = { showSuggestDialog = false },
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

  if (showStoreSheet) {
    StoreSelectorBottomSheet(
      stores = state.stores,
      selectedStoreId = state.selectedStoreId,
      summaries = state.storeBasketSummaries,
      lang = lang,
      onSelect = { id ->
        vm.selectStore(id)
        showStoreSheet = false
      },
      onDismiss = { showStoreSheet = false }
    )
  }

  if (showLangSheet) {
    ModalBottomSheet(
      onDismissRequest = { showLangSheet = false },
      containerColor = BgCard,
      contentColor = TextPrimary
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text(str.languageRow, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        SegmentedTabBar(
          items = listOf("Українська", "Polski"),
          selectedIndex = if (lang == AppLanguage.UK) 0 else 1,
          onSelect = { idx ->
            vm.setLanguage(if (idx == 0) AppLanguage.UK else AppLanguage.PL)
            showLangSheet = false
          }
        )
        Spacer(Modifier.height(12.dp))
      }
    }
  }

  if (showNewRecipeSheet) {
    NewCustomRecipeSheet(
      lang = lang,
      onDismiss = { showNewRecipeSheet = false },
      onSave = { title, cat, mins, servs, ings, steps ->
        vm.addCustomRecipe(title, cat, mins, servs, ings, steps)
        showNewRecipeSheet = false
      }
    )
  }
}

@Composable
private fun FamilyCodeLabel(text: String) {
  Text(
    text = text,
    fontFamily = InterFamily,
    fontSize = 12.sp,
    color = TextTertiary
  )
}

@Composable
private fun FamilyCodeButton(
  text: String,
  isBusy: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Box(
    modifier = modifier
      .heightIn(min = 40.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(AccentGreen)
      .clickable(enabled = !isBusy, onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center
  ) {
    // The hidden label stays under the spinner so the button keeps its width while syncing.
    Text(
      text = text,
      fontFamily = InterFamily,
      fontSize = 14.sp,
      fontWeight = FontWeight.Bold,
      color = OnAccentDark,
      maxLines = 1,
      softWrap = false,
      modifier = Modifier.alpha(if (isBusy) 0f else 1f)
    )
    if (isBusy) {
      CircularProgressIndicator(
        modifier = Modifier.size(18.dp),
        strokeWidth = 2.dp,
        color = OnAccentDark
      )
    }
  }
}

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
      .height(60.dp)
      .clickable(onClick = onClick),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = TextSecondary,
      modifier = Modifier.size(22.dp)
    )
    Text(
      text = title,
      style = MaterialTheme.typography.bodyLarge,
      color = TextPrimary,
      modifier = Modifier.weight(1f)
    )
    if (!trailingValue.isNullOrBlank()) {
      Text(
        text = trailingValue,
        style = MaterialTheme.typography.bodyLarge,
        color = TextSecondary
      )
    }
    Icon(
      imageVector = SpizarniaIcons.ChevronRight,
      contentDescription = null,
      tint = TextTertiary,
      modifier = Modifier.size(18.dp)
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
  val title = if (subView == ProfileSubView.FAVORITES) str.favoriteDishesRow else str.cookHistoryRow

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
      .statusBarsPadding()
      .navigationBarsPadding()
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      CircleIconButton(
        icon = SpizarniaIcons.ChevronLeft,
        contentDescription = str.cancelBtn,
        onClick = onBack
      )
      Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        color = TextPrimary
      )
    }

    if (subView == ProfileSubView.FAVORITES) {
      val favs = state.evaluations.filter { it.recipe.isFavorite }
      if (favs.isEmpty()) {
        Box(modifier = Modifier.padding(24.dp)) {
          Text(str.emptyFavoritesHint, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
      } else {
        LazyColumn(
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          items(favs, key = { it.recipe.id }) { ev ->
            CompactRecipeRowCard(
              eval = ev,
              lang = lang,
              onClick = {
                vm.setProfileOpen(false)
                vm.openRecipe(ev.recipe)
              }
            )
          }
        }
      }
    } else {
      val fmt = remember { SimpleDateFormat("dd.MM · HH:mm", Locale.getDefault()) }
      if (state.history.isEmpty()) {
        Box(modifier = Modifier.padding(24.dp)) {
          Text(str.emptyHistoryHint, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
      } else {
        LazyColumn(
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          items(state.history, key = { it.id }) { h ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(BgCard)
                .padding(12.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              AsyncNetworkImage(
                url = h.imageUrl,
                contentDescription = h.title(lang),
                modifier = Modifier
                  .size(56.dp)
                  .clip(RoundedCornerShape(10.dp))
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = h.title(lang),
                  style = MaterialTheme.typography.bodyLarge,
                  color = TextPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = "${str.servingsShort(h.servings)} · ${fmt.format(Date(h.cookedAt))}",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary
                )
              }
            }
          }
        }
      }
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

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = BgCard,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = {
      Text(str.enterFamilyCodeTitle, style = MaterialTheme.typography.titleLarge)
    },
    text = {
      SpizarniaInputField(
        value = code,
        onValueChange = { code = it.uppercase().take(FamilyCode.MAX_INPUT_LENGTH) },
        placeholder = "ABCD-EFGH-JKMN",
        modifier = Modifier.fillMaxWidth()
      )
    },
    confirmButton = {
      PrimaryGreenButton(
        text = str.joinBtn,
        enabled = FamilyCode.isValid(code),
        onClick = { onJoin(code) },
        height = 44.dp
      )
    },
    dismissButton = {
      SecondaryGrayButton(
        text = str.cancelBtn,
        onClick = onDismiss,
        height = 44.dp
      )
    }
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewCustomRecipeSheet(
  lang: AppLanguage,
  onDismiss: () -> Unit,
  onSave: (String, RecipeCategory, Int, Int, List<Triple<String, Double, UnitCode>>, String) -> Unit
) {
  val str = stringsFor(lang)
  var title by remember { mutableStateOf("") }
  var timeText by remember { mutableStateOf("25") }
  var servingsText by remember { mutableStateOf("2") }
  var category by remember { mutableStateOf(RecipeCategory.LUNCH_DINNER) }
  var ingRows by remember {
    mutableStateOf(
      listOf(
        Triple("", "300", UnitCode.GRAM),
        Triple("", "2", UnitCode.PCS)
      )
    )
  }
  var stepsText by remember { mutableStateOf("") }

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
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Text(str.newRecipeTitle, style = MaterialTheme.typography.titleLarge, color = TextPrimary)

      SpizarniaInputField(
        value = title,
        onValueChange = { title = it },
        placeholder = str.recipeNameLabel,
        modifier = Modifier.fillMaxWidth()
      )

      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SpizarniaInputField(
          value = timeText,
          onValueChange = { timeText = it },
          placeholder = str.timeMinLabel,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          trailingClear = false,
          modifier = Modifier.weight(1f)
        )
        SpizarniaInputField(
          value = servingsText,
          onValueChange = { servingsText = it },
          placeholder = str.servingsLabel,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          trailingClear = false,
          modifier = Modifier.weight(1f)
        )
      }

      SegmentedTabBar(
        items = listOf(
          RecipeCategory.BREAKFAST.title(lang),
          RecipeCategory.SOUP.title(lang),
          RecipeCategory.LUNCH_DINNER.title(lang),
          RecipeCategory.SNACK.title(lang)
        ),
        selectedIndex = when (category) {
          RecipeCategory.BREAKFAST -> 0
          RecipeCategory.SOUP -> 1
          RecipeCategory.SNACK -> 3
          else -> 2
        },
        onSelect = { idx ->
          category = when (idx) {
            0 -> RecipeCategory.BREAKFAST
            1 -> RecipeCategory.SOUP
            3 -> RecipeCategory.SNACK
            else -> RecipeCategory.LUNCH_DINNER
          }
        }
      )

      ingRows.forEachIndexed { idx, (ingName, qtyStr, u) ->
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          SpizarniaInputField(
            value = ingName,
            onValueChange = { next ->
              ingRows = ingRows.toMutableList().also { it[idx] = Triple(next, qtyStr, u) }
            },
            placeholder = str.productNameLabel,
            trailingClear = false,
            modifier = Modifier.weight(1.5f)
          )
          SpizarniaInputField(
            value = qtyStr,
            onValueChange = { next ->
              ingRows = ingRows.toMutableList().also { it[idx] = Triple(ingName, next, u) }
            },
            placeholder = str.qtyLabel,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            trailingClear = false,
            modifier = Modifier.weight(0.8f)
          )
          Box(
            modifier = Modifier
              .height(52.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(BgInput)
              .clickable {
                val units = listOf(UnitCode.GRAM, UnitCode.MILLILITER, UnitCode.PCS)
                val nextU = units[(units.indexOf(u) + 1) % units.size]
                ingRows = ingRows.toMutableList().also { it[idx] = Triple(ingName, qtyStr, nextU) }
              }
              .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
          ) {
            Text(u.label(lang), color = TextPrimary, fontWeight = FontWeight.SemiBold)
          }
        }
      }

      SecondaryGrayButton(
        text = str.addIngredientRowBtn,
        leadingIcon = SpizarniaIcons.Plus,
        onClick = { ingRows = ingRows + Triple("", "100", UnitCode.GRAM) },
        height = 44.dp,
        modifier = Modifier.fillMaxWidth()
      )

      SpizarniaInputField(
        value = stepsText,
        onValueChange = { stepsText = it },
        placeholder = str.stepsInputHint,
        singleLine = false,
        modifier = Modifier.fillMaxWidth()
      )

      PrimaryGreenButton(
        text = str.saveRecipeBtn,
        enabled = title.isNotBlank() && ingRows.any { it.first.isNotBlank() },
        onClick = {
          val parsedIngs = ingRows.mapNotNull { (n, qStr, u) ->
            val q = qStr.replace(',', '.').toDoubleOrNull() ?: 0.0
            if (n.isBlank() || q <= 0.0) null else Triple(n, q, u)
          }
          onSave(
            title,
            category,
            timeText.toIntOrNull() ?: 25,
            servingsText.toIntOrNull() ?: 2,
            parsedIngs,
            stepsText
          )
        },
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 14.dp)
      )
    }
  }
}

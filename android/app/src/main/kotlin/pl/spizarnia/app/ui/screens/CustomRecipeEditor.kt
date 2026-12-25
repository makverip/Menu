package pl.spizarnia.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.domain.CustomRecipeBuilder
import pl.spizarnia.app.domain.CustomRecipeDraft
import pl.spizarnia.app.domain.DraftIngredient
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeCategory
import pl.spizarnia.app.model.UnitCode
import pl.spizarnia.app.scanner.BitmapLoader
import pl.spizarnia.app.ui.RecipePhotoChange
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

private val EDITOR_CATEGORIES = listOf(
  RecipeCategory.BREAKFAST,
  RecipeCategory.SOUP,
  RecipeCategory.LUNCH_DINNER,
  RecipeCategory.SNACK
)

/** Longest side of a recipe photo kept on the phone. */
private const val RECIPE_PHOTO_MAX_PX = 1600

/**
 * Bottom sheet to write a new custom recipe or edit one. Ingredients are tied to the product
 * catalog as you type (pick a suggestion), so the "is everything at home" check can count them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomRecipeEditorSheet(
  lang: AppLanguage,
  initial: Recipe?,
  hasFamily: Boolean,
  onDismiss: () -> Unit,
  onNotice: (String) -> Unit,
  onSave: (CustomRecipeDraft, RecipePhotoChange) -> Unit
) {
  val str = stringsFor(lang)
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  // What the editor opened with: anything else is worth a question before it is thrown away.
  val opened = remember {
    CustomRecipeDraft(
      recipeId = initial?.id,
      title = initial?.title(lang).orEmpty(),
      category = initial?.category?.takeIf { it in EDITOR_CATEGORIES } ?: RecipeCategory.LUNCH_DINNER,
      timeMinutes = initial?.timeMinutes ?: 25,
      servings = initial?.baseServings ?: 2,
      ingredients = initial?.let { CustomRecipeBuilder.rowsOf(it, lang) }?.ifEmpty { null }
        ?: listOf(DraftIngredient("", "", UnitCode.GRAM), DraftIngredient("", "", UnitCode.GRAM)),
      stepsText = initial?.steps(lang)?.joinToString("\n").orEmpty(),
      // A new recipe in a family is shared by default; one written before joining stays private.
      sharedWithFamily = initial?.sharedWithFamily ?: hasFamily
    )
  }
  // Saveable: the phone is turned, or the system closes the app while the camera is open.
  var title by rememberSaveable { mutableStateOf(opened.title) }
  var timeText by rememberSaveable { mutableStateOf(opened.timeMinutes.toString()) }
  var servingsText by rememberSaveable { mutableStateOf(opened.servings.toString()) }
  var category by rememberSaveable { mutableStateOf(opened.category) }
  var rows by rememberSaveable(stateSaver = DraftRowsSaver) { mutableStateOf(opened.ingredients) }
  var stepsText by rememberSaveable { mutableStateOf(opened.stepsText) }
  var shared by rememberSaveable { mutableStateOf(opened.sharedWithFamily) }
  // Where the new photo comes from: null keeps the old one, blank removes it.
  var photoSource by rememberSaveable { mutableStateOf<String?>(null) }
  var photo by remember { mutableStateOf<Bitmap?>(null) }
  var focusedRow by remember { mutableStateOf<Int?>(null) }
  var showDiscardAsk by rememberSaveable { mutableStateOf(false) }

  fun acceptPhoto(uri: Uri) {
    scope.launch {
      val bmp = BitmapLoader.decodeOrientedBitmap(context, uri, maxDimPx = RECIPE_PHOTO_MAX_PX)
      if (bmp != null) {
        photo = bmp
        photoSource = uri.toString()
      } else {
        onNotice(str.cameraUnavailable)
      }
    }
  }
  LaunchedEffect(Unit) {
    val source = photoSource
    if (!source.isNullOrEmpty() && photo == null) {
      // A picture picked from another app may be out of reach after a restart: the old photo stays then.
      photo = BitmapLoader.decodeOrientedBitmap(context, Uri.parse(source), maxDimPx = RECIPE_PHOTO_MAX_PX)
      if (photo == null) photoSource = null
    }
  }

  val draft = CustomRecipeDraft(
    recipeId = initial?.id,
    title = title,
    category = category,
    timeMinutes = timeText.toIntOrNull() ?: 25,
    servings = servingsText.toIntOrNull() ?: 2,
    ingredients = rows,
    stepsText = stepsText,
    sharedWithFamily = shared
  )
  val isChanged = draft != opened || photoSource != null
  // A swipe, a tap outside, "back": none of them throws the writing away unasked.
  fun tryDismiss(): Boolean {
    if (isChanged) showDiscardAsk = true
    return !isChanged
  }

  val cameraUri = remember {
    val file = File(context.cacheDir, "camera").apply { mkdirs() }.resolve("recipe.jpg")
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
  }
  val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
    if (ok) acceptPhoto(cameraUri)
  }
  fun launchCamera() {
    try {
      takePicture.launch(cameraUri)
    } catch (_: ActivityNotFoundException) {
      onNotice(str.cameraUnavailable)
    }
  }
  val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    if (granted) launchCamera() else onNotice(str.cameraUnavailable)
  }
  val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
    if (uri != null) acceptPhoto(uri)
  }

  // A named row without an amount would be dropped on save, so it is asked for instead.
  val noQty = rows.firstOrNull { it.name.isNotBlank() && CustomRecipeBuilder.parseQty(it.qtyText) == null }
  val missing = when {
    title.isBlank() -> str.saveNeedsTitle
    rows.none { it.name.isNotBlank() } -> str.saveNeedsIngredient
    noQty != null -> str.saveNeedsQty(noQty.name.trim())
    else -> null
  }

  AppSheet(
    onDismiss = { if (tryDismiss()) onDismiss() },
    canDismiss = ::tryDismiss,
    title = if (initial == null) str.newRecipeTitle else str.editRecipeTitle,
    spacing = 20.dp,
    footer = {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (missing != null) {
          Text(
            text = missing,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
          )
        }
        PrimaryGreenButton(
          text = str.saveRecipeBtn,
          // A photo read again after a restart is there in a moment.
          enabled = missing == null && (photoSource.isNullOrEmpty() || photo != null),
          onClick = {
            val bitmap = photo
            onSave(
              draft,
              when {
                photoSource == null -> RecipePhotoChange.Keep
                bitmap != null -> RecipePhotoChange.Replace(bitmap)
                else -> RecipePhotoChange.Remove
              }
            )
          },
          modifier = Modifier.fillMaxWidth()
        )
      }
    }
  ) {
    FormField(str.recipeNameLabel) {
      SpizarniaInputField(
        value = title,
        onValueChange = { title = it.take(120) },
        placeholder = "",
        modifier = Modifier.fillMaxWidth()
      )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      FormField(str.timeMinLabel, Modifier.weight(1f)) {
        SpizarniaInputField(
          value = timeText,
          onValueChange = { timeText = it.filter(Char::isDigit).take(4) },
          placeholder = "",
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          trailingClear = false,
          modifier = Modifier.fillMaxWidth()
        )
      }
      FormField(str.servingsLabel, Modifier.weight(1f)) {
        SpizarniaInputField(
          value = servingsText,
          onValueChange = { servingsText = it.filter(Char::isDigit).take(2) },
          placeholder = "",
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          trailingClear = false,
          modifier = Modifier.fillMaxWidth()
        )
      }
    }

    FormField(str.dishTypeLabel) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        EDITOR_CATEGORIES.forEach { c ->
          AppChip(label = c.title(lang), selected = c == category, onClick = { category = c })
        }
      }
    }

    // Name (tied to the catalog via suggestions), then amount and unit.
    FormField(str.ingredientsLabel, spacing = 16.dp) {
      rows.forEachIndexed { idx, row ->
        IngredientEditorRow(
          lang = lang,
          row = row,
          focused = focusedRow == idx,
          canRemove = rows.size > 1,
          onFocus = { focusedRow = idx },
          onChange = { next -> rows = rows.toMutableList().also { it[idx] = next } },
          onRemove = {
            rows = rows.toMutableList().also { it.removeAt(idx) }
            focusedRow = null
          }
        )
      }
      if (rows.any { it.name.isNotBlank() && it.ingredientId == null }) {
        Text(
          text = str.ingredientNotInCatalogHint,
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )
      }
      SecondaryGrayButton(
        text = str.addIngredientRowBtn,
        leadingIcon = SpizarniaIcons.Plus,
        onClick = { rows = rows + DraftIngredient("", "", UnitCode.GRAM) },
        modifier = Modifier.fillMaxWidth()
      )
    }

    FormField(str.stepsLabel) {
      SpizarniaInputField(
        value = stepsText,
        onValueChange = { stepsText = it.take(4000) },
        placeholder = str.stepsInputHint,
        singleLine = false,
        minLines = 4,
        trailingClear = false,
        modifier = Modifier.fillMaxWidth()
      )
    }

    // Photo: kept on this phone only.
    FormField(str.recipePhotoLabel) {
      val newPhoto = photo
      val shownUrl = initial?.imageUrl.orEmpty().takeIf { photoSource == null }.orEmpty()
      if (newPhoto != null || shownUrl.isNotBlank()) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          val thumb = Modifier
            .size(width = 120.dp, height = Dims.DishPhoto)
            .clip(AppShapes.Control)
          if (newPhoto != null) {
            Image(
              bitmap = remember(newPhoto) { newPhoto.asImageBitmap() },
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = thumb
            )
          } else {
            AsyncNetworkImage(url = shownUrl, contentDescription = null, modifier = thumb)
          }
          SecondaryGrayButton(
            text = str.removePhotoBtn,
            leadingIcon = SpizarniaIcons.Trash,
            danger = true,
            onClick = {
              photo = null
              photoSource = ""
            },
            modifier = Modifier.weight(1f)
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryGrayButton(
          text = str.takePhotoBtn,
          leadingIcon = SpizarniaIcons.Camera,
          modifier = Modifier.weight(1f),
          onClick = {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
              PackageManager.PERMISSION_GRANTED
            if (granted) launchCamera() else cameraPermission.launch(Manifest.permission.CAMERA)
          }
        )
        SecondaryGrayButton(
          text = str.pickPhotoBtn,
          leadingIcon = SpizarniaIcons.ImageGallery,
          modifier = Modifier.weight(1f),
          onClick = { pickImage.launch("image/*") }
        )
      }
      Text(str.photoLocalHint, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }

    FormField(str.recipeScopeLabel) {
      SegmentedTabBar(
        items = listOf(str.scopeOnlyMe, str.scopeFamily),
        selectedIndex = if (shared) 1 else 0,
        onSelect = { idx -> shared = idx == 1 }
      )
      val scopeHint = when {
        initial?.sharedWithFamily == true && !shared && hasFamily -> str.scopeUnshareHint
        shared && !hasFamily -> str.scopeFamilyNoFamilyHint
        shared -> str.scopeFamilyHint
        else -> null
      }
      if (scopeHint != null) {
        Text(scopeHint, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
      }
    }
  }

  if (showDiscardAsk) {
    AppDialog(
      title = str.discardRecipeTitle,
      text = str.discardRecipeBody,
      confirmText = str.keepWritingBtn,
      onConfirm = { showDiscardAsk = false },
      dismissText = str.discardBtn,
      dismissDanger = true,
      onDismissButton = {
        showDiscardAsk = false
        onDismiss()
      },
      onDismiss = { showDiscardAsk = false }
    )
  }
}

/** The ingredient rows as plain text, four values each. */
private val DraftRowsSaver = listSaver<List<DraftIngredient>, String>(
  save = { rows -> rows.flatMap { listOf(it.name, it.qtyText, it.unit.name, it.ingredientId.orEmpty()) } },
  restore = { saved ->
    saved.chunked(4).map { (name, qty, unit, id) -> DraftIngredient(name, qty, UnitCode.valueOf(unit), id.ifEmpty { null }) }
  }
)

/** A label over what it names, so a field never stands there as a bare "25". */
@Composable
private fun FormField(
  label: String,
  modifier: Modifier = Modifier,
  spacing: androidx.compose.ui.unit.Dp = 8.dp,
  content: @Composable ColumnScope.() -> Unit
) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(spacing)) {
    Text(text = label, style = MaterialTheme.typography.titleSmall, color = TextSecondary)
    content()
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IngredientEditorRow(
  lang: AppLanguage,
  row: DraftIngredient,
  focused: Boolean,
  canRemove: Boolean,
  onFocus: () -> Unit,
  onChange: (DraftIngredient) -> Unit,
  onRemove: () -> Unit
) {
  val str = stringsFor(lang)
  val linked = row.ingredientId != null
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      SpizarniaInputField(
        value = row.name,
        onValueChange = { text ->
          // Editing the name unties the row from the catalog product it was picked from.
          onChange(row.copy(name = text.take(80), ingredientId = null))
        },
        placeholder = str.productNameLabel,
        leadingIcon = if (linked) SpizarniaIcons.Check else null,
        trailingClear = false,
        textFieldModifier = Modifier.onFocusChanged { if (it.isFocused) onFocus() },
        modifier = Modifier.weight(1f)
      )
      if (canRemove) {
        CircleIconButton(
          icon = SpizarniaIcons.Close,
          contentDescription = str.removeIngredientCd,
          onClick = onRemove,
          backgroundColor = Color.Transparent,
          iconTint = TextTertiary
        )
      }
    }

    if (focused && !linked) {
      val suggestions by produceState(initialValue = emptyList(), row.name, lang) {
        value = withContext(Dispatchers.Default) {
          CustomRecipeBuilder.suggest(row.name, SeedCatalog.ingredients, lang)
        }
      }
      if (suggestions.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          suggestions.forEach { ing ->
            AppChip(
              label = ing.name(lang),
              selected = false,
              onClick = {
                // Eggs count in pieces: when the unit has to change, "300" from the grams goes too.
                val sameKind = row.unit.group == ing.defaultUnit.group
                onChange(
                  row.copy(
                    name = ing.name(lang),
                    ingredientId = ing.id,
                    unit = if (sameKind) row.unit else ing.defaultUnit,
                    qtyText = if (sameKind) row.qtyText else ""
                  )
                )
              }
            )
          }
        }
      }
    }

    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      SpizarniaInputField(
        value = row.qtyText,
        onValueChange = { text -> onChange(row.copy(qtyText = text.filter { it.isDigit() || it == ',' || it == '.' }.take(7))) },
        placeholder = str.qtyLabel,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        trailingClear = false,
        modifier = Modifier.width(120.dp)
      )
      UnitPicker(lang = lang, unit = row.unit, onPick = { onChange(row.copy(unit = it)) })
    }
  }
}

@Composable
private fun UnitPicker(lang: AppLanguage, unit: UnitCode, onPick: (UnitCode) -> Unit) {
  val str = stringsFor(lang)
  var open by remember { mutableStateOf(false) }
  Box {
    Box(
      modifier = Modifier
        .height(Dims.Button)
        .widthIn(min = 72.dp)
        .clip(AppShapes.Control)
        .background(LocalControlColor.current)
        .clickable(onClickLabel = str.unitPickerCd) { open = true }
        .padding(horizontal = 16.dp),
      contentAlignment = Alignment.Center
    ) {
      Text(unit.label(lang), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
    }
    DropdownMenu(
      expanded = open,
      onDismissRequest = { open = false },
      containerColor = BgOnCard
    ) {
      UnitCode.entries.forEach { u ->
        DropdownMenuItem(
          text = { Text(u.label(lang), style = MaterialTheme.typography.bodyLarge, color = TextPrimary) },
          trailingIcon = if (u == unit) {
            { Icon(SpizarniaIcons.Check, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(20.dp)) }
          } else null,
          onClick = {
            onPick(u)
            open = false
          }
        )
      }
    }
  }
}

package pl.spizarnia.app.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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

  var title by remember { mutableStateOf(initial?.title(lang).orEmpty()) }
  var timeText by remember { mutableStateOf((initial?.timeMinutes ?: 25).toString()) }
  var servingsText by remember { mutableStateOf((initial?.baseServings ?: 2).toString()) }
  var category by remember {
    mutableStateOf(initial?.category?.takeIf { it in EDITOR_CATEGORIES } ?: RecipeCategory.LUNCH_DINNER)
  }
  var rows by remember {
    mutableStateOf(
      initial?.let { CustomRecipeBuilder.rowsOf(it, lang) }?.ifEmpty { null }
        ?: listOf(DraftIngredient("", "300", UnitCode.GRAM), DraftIngredient("", "2", UnitCode.PCS))
    )
  }
  var stepsText by remember { mutableStateOf(initial?.steps(lang)?.joinToString("\n").orEmpty()) }
  // A new recipe in a family is shared by default; one written before joining stays private.
  var shared by remember { mutableStateOf(initial?.sharedWithFamily ?: hasFamily) }
  var photoChange by remember { mutableStateOf<RecipePhotoChange>(RecipePhotoChange.Keep) }
  var focusedRow by remember { mutableStateOf<Int?>(null) }

  fun acceptPhoto(uri: Uri) {
    scope.launch {
      val bmp = BitmapLoader.decodeOrientedBitmap(context, uri, maxDimPx = RECIPE_PHOTO_MAX_PX)
      if (bmp != null) photoChange = RecipePhotoChange.Replace(bmp) else onNotice(str.cameraUnavailable)
    }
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

  val canSave = title.isNotBlank() &&
    rows.any { it.name.isNotBlank() && CustomRecipeBuilder.parseQty(it.qtyText) != null }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = BgCard,
    contentColor = TextPrimary
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Text(
        text = if (initial == null) str.newRecipeTitle else str.editRecipeTitle,
        style = MaterialTheme.typography.titleLarge,
        color = TextPrimary
      )

      SpizarniaInputField(
        value = title,
        onValueChange = { title = it.take(120) },
        placeholder = str.recipeNameLabel,
        modifier = Modifier.fillMaxWidth()
      )

      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SpizarniaInputField(
          value = timeText,
          onValueChange = { timeText = it.filter(Char::isDigit).take(4) },
          placeholder = str.timeMinLabel,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          trailingClear = false,
          modifier = Modifier.weight(1f)
        )
        SpizarniaInputField(
          value = servingsText,
          onValueChange = { servingsText = it.filter(Char::isDigit).take(2) },
          placeholder = str.servingsLabel,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          trailingClear = false,
          modifier = Modifier.weight(1f)
        )
      }

      SegmentedTabBar(
        items = EDITOR_CATEGORIES.map { it.title(lang) },
        selectedIndex = EDITOR_CATEGORIES.indexOf(category).coerceAtLeast(0),
        onSelect = { idx -> category = EDITOR_CATEGORIES[idx] }
      )

      // Ingredients: name (tied to the catalog via suggestions), then amount and unit.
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

      SecondaryGrayButton(
        text = str.addIngredientRowBtn,
        leadingIcon = SpizarniaIcons.Plus,
        onClick = { rows = rows + DraftIngredient("", "100", UnitCode.GRAM) },
        height = 44.dp,
        modifier = Modifier.fillMaxWidth()
      )

      if (rows.any { it.name.isNotBlank() && it.ingredientId == null }) {
        Text(
          text = str.ingredientNotInCatalogHint,
          style = MaterialTheme.typography.bodySmall,
          color = TextTertiary
        )
      }

      SpizarniaInputField(
        value = stepsText,
        onValueChange = { stepsText = it.take(4000) },
        placeholder = str.stepsInputHint,
        singleLine = false,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 52.dp)
      )

      // Photo: kept on this phone only.
      Text(str.recipePhotoLabel, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
      val change = photoChange
      val shownUrl = initial?.imageUrl.orEmpty().takeIf { change is RecipePhotoChange.Keep }.orEmpty()
      if (change is RecipePhotoChange.Replace || shownUrl.isNotBlank()) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          val thumb = Modifier
            .size(width = 120.dp, height = 84.dp)
            .clip(RoundedCornerShape(12.dp))
          if (change is RecipePhotoChange.Replace) {
            Image(
              bitmap = remember(change.bitmap) { change.bitmap.asImageBitmap() },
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
            height = 44.dp,
            onClick = { photoChange = RecipePhotoChange.Remove }
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SecondaryGrayButton(
          text = str.takePhotoBtn,
          leadingIcon = SpizarniaIcons.Camera,
          height = 44.dp,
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
          height = 44.dp,
          modifier = Modifier.weight(1f),
          onClick = { pickImage.launch("image/*") }
        )
      }
      Text(str.photoLocalHint, style = MaterialTheme.typography.bodySmall, color = TextTertiary)

      // Who sees it.
      Text(str.recipeScopeLabel, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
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

      PrimaryGreenButton(
        text = str.saveRecipeBtn,
        enabled = canSave,
        onClick = {
          onSave(
            CustomRecipeDraft(
              recipeId = initial?.id,
              title = title,
              category = category,
              timeMinutes = timeText.toIntOrNull() ?: 25,
              servings = servingsText.toIntOrNull() ?: 2,
              ingredients = rows,
              stepsText = stepsText,
              sharedWithFamily = shared
            ),
            photoChange
          )
        },
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 14.dp)
      )
    }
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
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
        Box(
          modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onRemove),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = SpizarniaIcons.Close,
            contentDescription = str.removeIngredientCd,
            tint = TextTertiary,
            modifier = Modifier.size(18.dp)
          )
        }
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
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          suggestions.forEach { ing ->
            Text(
              text = ing.name(lang),
              fontFamily = InterFamily,
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = TextPrimary,
              modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(BgInput)
                .border(1.dp, AccentGreen.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                .clickable {
                  val unit = if (row.unit.group == ing.defaultUnit.group) row.unit else ing.defaultUnit
                  onChange(row.copy(name = ing.name(lang), ingredientId = ing.id, unit = unit))
                }
                .padding(horizontal = 10.dp, vertical = 7.dp)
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
        .height(52.dp)
        .widthIn(min = 64.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(BgInput)
        .clickable(onClickLabel = str.unitPickerCd) { open = true }
        .padding(horizontal = 14.dp),
      contentAlignment = Alignment.Center
    ) {
      Text(unit.label(lang), color = TextPrimary, fontWeight = FontWeight.SemiBold)
    }
    DropdownMenu(
      expanded = open,
      onDismissRequest = { open = false },
      containerColor = BgInput
    ) {
      UnitCode.entries.forEach { u ->
        DropdownMenuItem(
          text = { Text(u.label(lang), color = if (u == unit) AccentGreen else TextPrimary) },
          onClick = {
            onPick(u)
            open = false
          }
        )
      }
    }
  }
}

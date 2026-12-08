package pl.spizarnia.app.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import pl.spizarnia.app.data.OpenFoodFactsRepository
import pl.spizarnia.app.domain.NutritionFacts
import pl.spizarnia.app.domain.ProductLabel
import pl.spizarnia.app.domain.ProductLabelParser
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.UnitCode
import pl.spizarnia.app.ui.components.SecondaryGrayButton
import pl.spizarnia.app.ui.components.SpizarniaInputField
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*
import java.io.File

private enum class LabelPhoto { FRONT, INGREDIENTS, NUTRITION }

/**
 * Crowdsourcing for a barcode nobody has added yet: three photos of the pack (front, ingredients,
 * nutrition table) are read on the phone with OCR and turned into editable fields. Only the text
 * is shared (as a vote, see CommunityClient), never the pictures.
 */
@Composable
internal fun LabelCaptureCard(
  lang: AppLanguage,
  ean: String,
  label: ProductLabel,
  onLabelChange: (ProductLabel) -> Unit,
  readLabel: suspend (android.graphics.Bitmap) -> String,
  onFront: (name: String, packQty: Double?, packUnit: UnitCode?) -> Unit
) {
  val str = stringsFor(lang)
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val latestLabel by rememberUpdatedState(label)
  var pending by remember { mutableStateOf<LabelPhoto?>(null) }
  var busy by remember(ean) { mutableStateOf<LabelPhoto?>(null) }
  var failed by remember(ean) { mutableStateOf<LabelPhoto?>(null) }
  var done by remember(ean) { mutableStateOf(setOf<LabelPhoto>()) }

  fun uriFor(kind: LabelPhoto) = FileProvider.getUriForFile(
    context,
    "${context.packageName}.fileprovider",
    File(context.cacheDir, "camera").apply { mkdirs() }.resolve("label_${kind.name.lowercase()}.jpg")
  )

  fun accept(kind: LabelPhoto) {
    scope.launch {
      busy = kind
      failed = null
      val bmp = pl.spizarnia.app.scanner.BitmapLoader.decodeOrientedBitmap(context, uriFor(kind), maxDimPx = 2200)
      val text = if (bmp == null) "" else runCatching { readLabel(bmp) }.getOrDefault("")
      val ok = when (kind) {
        LabelPhoto.FRONT -> {
          val guess = ProductLabelParser.guessProductName(text)
          val (qty, unitId) = OpenFoodFactsRepository.parseOffQuantity(text)
          val unit = unitId?.let { UnitCode.fromAny(it) }?.takeIf { it != UnitCode.PCS && qty > 0.0 }
          if (guess.isBlank() && unit == null) {
            false
          } else {
            onFront(guess, qty.takeIf { unit != null }, unit)
            true
          }
        }
        LabelPhoto.INGREDIENTS -> ProductLabelParser.parseIngredients(text).let { ing ->
          if (ing.isBlank()) false else { onLabelChange(latestLabel.copy(ingredients = ing)); true }
        }
        LabelPhoto.NUTRITION -> ProductLabelParser.parseNutrition(text).let { n ->
          if (n == null) false else { onLabelChange(latestLabel.copy(nutrition = n)); true }
        }
      }
      if (ok) done = done + kind else failed = kind
      busy = null
    }
  }

  val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
    val kind = pending
    if (ok && kind != null) accept(kind)
  }
  fun launchCamera(kind: LabelPhoto) {
    pending = kind
    try {
      takePicture.launch(uriFor(kind))
    } catch (_: ActivityNotFoundException) {
      failed = kind
    }
  }
  val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    val kind = pending
    if (granted && kind != null) launchCamera(kind) else if (kind != null) failed = kind
  }
  fun onPhotoClick(kind: LabelPhoto) {
    if (busy != null) return
    pending = kind
    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    if (granted) launchCamera(kind) else cameraPermission.launch(Manifest.permission.CAMERA)
  }

  LabelCardFrame {
    Text(
      text = str.labelHelpTitle,
      fontFamily = ManropeFamily,
      fontWeight = FontWeight.ExtraBold,
      fontSize = 16.sp,
      color = TextPrimary
    )
    Text(text = str.labelHelpHint, style = MaterialTheme.typography.bodySmall, color = TextSecondary)

    listOf(
      LabelPhoto.FRONT to str.labelFrontBtn,
      LabelPhoto.INGREDIENTS to str.labelIngredientsBtn,
      LabelPhoto.NUTRITION to str.labelNutritionBtn
    ).forEach { (kind, title) ->
      SecondaryGrayButton(
        text = (if (kind in done) "✓ " else "") + title,
        onClick = { onPhotoClick(kind) },
        height = 44.dp,
        modifier = Modifier.fillMaxWidth()
      )
    }

    if (busy != null) {
      Text(text = str.labelReading, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    } else if (failed != null) {
      Text(text = str.labelNothingFound, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }

    if (label.ingredients.isNotBlank()) {
      LabelHeader(str.labelIngredientsHeader)
      SpizarniaInputField(
        value = label.ingredients,
        onValueChange = { onLabelChange(label.copy(ingredients = it.take(ProductLabelParser.MAX_INGREDIENTS_LEN))) },
        placeholder = str.labelIngredientsHeader,
        singleLine = false,
        trailingClear = false,
        modifier = Modifier.fillMaxWidth()
      )
    }
    label.nutrition?.let { NutritionRows(lang, it) }
  }
}

/** What other people have already shared about a product: ingredients and nutrition, read-only. */
@Composable
internal fun LabelInfoCard(lang: AppLanguage, ingredients: String, nutrition: NutritionFacts?) {
  val str = stringsFor(lang)
  LabelCardFrame {
    if (ingredients.isNotBlank()) {
      LabelHeader(str.labelIngredientsHeader)
      Text(text = ingredients, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
    }
    nutrition?.let { NutritionRows(lang, it) }
  }
}

@Composable
private fun LabelCardFrame(content: @Composable () -> Unit) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(22.dp))
      .background(BgCard)
      .border(1.dp, LineRegular, RoundedCornerShape(22.dp))
      .padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) { content() }
}

@Composable
private fun LabelHeader(text: String) {
  Text(text = text, fontFamily = ManropeFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
}

@Composable
private fun NutritionRows(lang: AppLanguage, n: NutritionFacts) {
  val str = stringsFor(lang)
  LabelHeader(str.labelNutritionHeader)
  listOf(
    "kcal" to n.kcal, "fat" to n.fat, "saturated" to n.saturated, "carbs" to n.carbs,
    "sugars" to n.sugars, "fiber" to n.fiber, "protein" to n.protein, "salt" to n.salt
  ).forEach { (key, value) ->
    if (value == null) return@forEach
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(text = str.nutrientName(key), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
      Text(
        text = if (value % 1.0 == 0.0) value.toInt().toString() else value.toString(),
        style = MaterialTheme.typography.bodySmall,
        color = TextPrimary
      )
    }
  }
}

package pl.spizarnia.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import pl.spizarnia.app.data.OpenFoodFactsRepository
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.domain.ProductLabel
import pl.spizarnia.app.domain.ReceiptSkipReason
import pl.spizarnia.app.domain.RecognizedReceiptLine
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.UnitCode
import pl.spizarnia.app.scanner.BitmapLoader
import pl.spizarnia.app.scanner.ProduceClassificationResult
import pl.spizarnia.app.scanner.ReceiptFiles
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.ScannerMode
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

@Composable
fun ScannerScreen(
  state: KitchenUiState,
  vm: KitchenViewModel
) {
  val mode = state.activeScannerMode ?: return
  val lang = state.language
  val str = stringsFor(lang)
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    )
  }

  val requestCamera = rememberCameraRequest { hasCameraPermission = it }
  LifecycleResumeEffect(context) {
    // It may have been allowed in the settings meanwhile.
    hasCameraPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    onPauseOrDispose { }
  }

  LaunchedEffect(Unit) {
    // A receipt shared from another app is being read already: it needs no camera.
    if (!hasCameraPermission && !state.isScannerBusy) {
      requestCamera(false)
    }
  }

  val galleryLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.GetContent()
  ) { uri: Uri? ->
    if (uri != null) {
      scope.launch {
        // The spinner starts the instant a picture is picked — decoding a 12 MP photo is not free.
        vm.setScannerBusy(true)
        val bmp = BitmapLoader.decodeOrientedBitmap(context, uri, maxDimPx = 1280)
        if (bmp == null) {
          vm.setScannerBusy(false)
          vm.showNotice(str.receiptNotOpened(1))
        } else {
          when (mode) {
            ScannerMode.RECEIPT -> Unit // Has pickers of its own, for several at once.
            ScannerMode.BARCODE -> vm.processBarcodeBitmap(bmp)
            ScannerMode.PHOTO_PRODUCE -> vm.processProducePhotoBitmap(bmp)
          }
        }
      }
    }
  }

  val onNoPhoto = {
    vm.setScannerBusy(false)
    vm.showNotice(str.photoNotTaken)
  }

  val receiptPhotos = rememberLauncherForActivityResult(
    ActivityResultContracts.PickMultipleVisualMedia(ReceiptFiles.MAX_FILES),
    vm::processReceiptFiles
  )
  val receiptFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), vm::processReceiptFiles)

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
      .statusBarsPadding()
      .navigationBarsPadding()
  ) {
    SubScreenHeader(
      title = str.scannerTitle,
      backDescription = str.backBtn,
      onBack = { vm.handleSystemBack() }
    )

    // Mode switcher (hidden while appending a barcode directly onto an active receipt review)
    if (!state.barcodeAppendsToReceipt) {
      SegmentedTabBar(
        items = listOf(str.scanQuickReceiptBtn, str.scanQuickBarcodeBtn, str.scanQuickPhotoBtn),
        selectedIndex = when (mode) {
          ScannerMode.RECEIPT -> 0
          ScannerMode.BARCODE -> 1
          ScannerMode.PHOTO_PRODUCE -> 2
        },
        onSelect = { idx ->
          val target = when (idx) {
            0 -> ScannerMode.RECEIPT
            1 -> ScannerMode.BARCODE
            else -> ScannerMode.PHOTO_PRODUCE
          }
          if (target != mode) vm.switchScannerMode(target)
        },
        modifier = Modifier.padding(horizontal = Dims.Screen)
      )
      Spacer(Modifier.height(12.dp))
    }

    Box(modifier = Modifier.weight(1f)) {
      when (mode) {
        ScannerMode.RECEIPT -> {
          val parsed = state.parsedReceipt
          if (parsed != null && !state.isAddingToReceipt) {
            ReceiptReviewSection(
              state = state,
              vm = vm
            )
          } else {
            ReceiptCaptureSection(
              hasCameraPermission = hasCameraPermission,
              isBusy = state.isScannerBusy,
              hint = if (parsed != null) str.receiptAddingHint(parsed.items.size) else str.receiptPartsHint,
              lang = lang,
              onRequestCamera = { requestCamera(true) },
              onPickGallery = { receiptPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
              onPickFile = { receiptFiles.launch(arrayOf("application/pdf", "image/*")) },
              onShoot = { vm.setScannerBusy(true) },
              onCaptured = { shot -> if (shot != null) vm.processReceiptBitmap(shot) else onNoPhoto() }
            )
          }
        }

        ScannerMode.BARCODE -> {
          BarcodeScannerSection(
            state = state,
            hasCameraPermission = hasCameraPermission,
            onRequestCamera = { requestCamera(true) },
            onPickGallery = { galleryLauncher.launch("image/*") },
            vm = vm
          )
        }

        ScannerMode.PHOTO_PRODUCE -> {
          val classification = state.produceClassification
          if (classification != null) {
            ProduceTop3ResultSection(
              result = classification,
              lang = lang,
              onScanAgain = vm::resetCurrentScanResult,
              onConfirm = vm::confirmProduceSelectionToPantry
            )
          } else {
            ProduceCaptureSection(
              hasCameraPermission = hasCameraPermission,
              isBusy = state.isScannerBusy,
              lang = lang,
              onRequestCamera = { requestCamera(true) },
              onPickGallery = { galleryLauncher.launch("image/*") },
              onShoot = { vm.setScannerBusy(true) },
              onCaptured = { shot -> if (shot != null) vm.processProducePhotoBitmap(shot) else onNoPhoto() }
            )
          }
        }
      }

      if (state.isScannerBusy) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(BgPrimary.copy(alpha = 0.78f)),
          contentAlignment = Alignment.Center
        ) {
          Column(
            modifier = Modifier
              .clip(AppShapes.Card)
              .background(BgCard)
              .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
          ) {
            CircularProgressIndicator(
              color = TextPrimary,
              strokeWidth = 3.dp,
              modifier = Modifier.size(32.dp)
            )
            Text(
              text = if (state.scannerSteps > 1) str.scanningStep(state.scannerStep, state.scannerSteps) else str.scanningInProgress,
              style = MaterialTheme.typography.bodyMedium,
              color = TextPrimary
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CameraViewfinderBox(
  mode: ScannerMode,
  imageCaptureRef: MutableState<ImageCapture?>?,
  liveBarcodeAnalyzer: ImageAnalysis.Analyzer?,
  modifier: Modifier = Modifier
) {
  Box(
    modifier = modifier
      .clip(AppShapes.Card)
      .background(BgCard)
  ) {
    CameraPreview(
      mode = mode,
      imageCaptureRef = imageCaptureRef,
      liveBarcodeAnalyzer = liveBarcodeAnalyzer,
      modifier = Modifier.fillMaxSize()
    )

    // Clean monochrome viewfinder guide frame
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height
      val frameW: Float
      val frameH: Float
      when (mode) {
        ScannerMode.RECEIPT -> {
          frameW = w * 0.78f
          frameH = h * 0.84f
        }
        ScannerMode.BARCODE -> {
          frameW = w * 0.80f
          frameH = (h * 0.42f).coerceAtMost(w * 0.52f)
        }
        ScannerMode.PHOTO_PRODUCE -> {
          val side = minOf(w, h) * 0.72f
          frameW = side
          frameH = side
        }
      }
      val left = (w - frameW) / 2f
      val top = (h - frameH) / 2f
      drawRoundRect(
        color = PureWhite.copy(alpha = 0.65f),
        topLeft = Offset(left, top),
        size = Size(frameW, frameH),
        cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
        style = Stroke(width = 2.dp.toPx())
      )
      if (mode == ScannerMode.BARCODE) {
        drawLine(
          color = PureWhite.copy(alpha = 0.65f),
          start = Offset(left + 16.dp.toPx(), top + frameH / 2f),
          end = Offset(left + frameW - 16.dp.toPx(), top + frameH / 2f),
          strokeWidth = 2.dp.toPx()
        )
      }
    }
  }
}

@Composable
private fun CameraPermissionCard(
  lang: AppLanguage,
  onGrantClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val str = stringsFor(lang)
  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(AppShapes.Card)
      .background(BgCard)
      .padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
  ) {
    Box(
      modifier = Modifier
        .size(52.dp)
        .clip(CircleShape)
        .background(BgInput),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = SpizarniaIcons.Camera,
        contentDescription = null,
        tint = TextPrimary,
        modifier = Modifier.size(24.dp)
      )
    }
    Text(
      text = str.cameraPermissionTitle,
      style = MaterialTheme.typography.titleMedium,
      color = TextPrimary
    )
    Text(
      text = str.cameraPermissionBody,
      style = MaterialTheme.typography.bodyMedium,
      color = TextSecondary,
      textAlign = TextAlign.Center
    )
    SecondaryGrayButton(
      text = str.grantCameraBtn,
      leadingIcon = SpizarniaIcons.Camera,
      onClick = onGrantClick
    )
  }
}

/**
 * A screen with a camera picture that takes all the room the rest leaves. Where little is left (the phone on
 * its side, the keyboard up, a very large font) the picture gets a size of its own and the screen scrolls.
 */
@Composable
private fun CaptureColumn(content: @Composable ColumnScope.(camera: Modifier, card: Modifier) -> Unit) {
  BoxWithConstraints(modifier = Modifier.fillMaxSize().imePadding()) {
    val isLow = maxHeight < 420.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    Column(
      modifier = Modifier
        .fillMaxSize()
        .then(if (isLow) Modifier.verticalScroll(rememberScrollState()) else Modifier)
        .padding(horizontal = Dims.Screen),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      // The card in place of the picture holds text, so it may grow; the camera needs one exact height.
      // One call for both cases: two calls would build the content anew when the keyboard comes up, and the
      // field that asked for the keyboard would lose it at once.
      content(
        if (isLow) Modifier.height(240.dp) else Modifier.weight(1f),
        if (isLow) Modifier.heightIn(min = 240.dp) else Modifier.weight(1f)
      )
    }
  }
}

@Composable
private fun ReceiptCaptureSection(
  hasCameraPermission: Boolean,
  isBusy: Boolean,
  hint: String,
  lang: AppLanguage,
  onRequestCamera: () -> Unit,
  onPickGallery: () -> Unit,
  onPickFile: () -> Unit,
  onShoot: () -> Unit,
  onCaptured: (Bitmap?) -> Unit
) {
  val str = stringsFor(lang)
  val context = LocalContext.current
  val imageCaptureRef = remember { mutableStateOf<ImageCapture?>(null) }

  CaptureColumn { camera, card ->
    if (hasCameraPermission) {
      CameraViewfinderBox(
        mode = ScannerMode.RECEIPT,
        imageCaptureRef = imageCaptureRef,
        liveBarcodeAnalyzer = null,
        modifier = camera.fillMaxWidth()
      )
    } else {
      CameraPermissionCard(
        lang = lang,
        onGrantClick = onRequestCamera,
        modifier = card
      )
    }

    Text(
      text = hint,
      style = MaterialTheme.typography.bodySmall,
      color = TextSecondary,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth()
    )
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(bottom = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryGrayButton(
          text = str.pickFromGalleryBtn,
          leadingIcon = SpizarniaIcons.ImageGallery,
          onClick = onPickGallery,
          modifier = Modifier.weight(1f)
        )
        SecondaryGrayButton(
          text = str.receiptFromFileBtn,
          leadingIcon = SpizarniaIcons.Receipt,
          onClick = onPickFile,
          modifier = Modifier.weight(1f)
        )
      }
      if (hasCameraPermission) {
        PrimaryGreenButton(
          text = str.capturePhotoBtn,
          leadingIcon = SpizarniaIcons.Camera,
          enabled = !isBusy,
          onClick = {
            onShoot()
            captureBitmapFromCamera(context, imageCaptureRef.value, onCaptured)
          },
          modifier = Modifier.fillMaxWidth()
        )
      }
    }
  }
}

/** "Hidden 3 items: food to go, household · Show" — lines kept out of the pantry, one tap to bring them back. */
@Composable
private fun HiddenReceiptItemsRow(
  skipped: List<RecognizedReceiptLine>,
  lang: AppLanguage,
  onShow: () -> Unit
) {
  val str = stringsFor(lang)
  val kinds = skipped.mapNotNull { it.skipReason }.distinct().sorted().joinToString(", ") { reason ->
    when (reason) {
      ReceiptSkipReason.READY_TO_EAT -> str.receiptHiddenReadyToEat
      ReceiptSkipReason.NON_FOOD -> str.receiptHiddenNonFood
      ReceiptSkipReason.ALCOHOL -> str.receiptHiddenAlcohol
    }
  }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = Dims.ButtonSmall)
      .clip(AppShapes.Inner)
      .clickable(role = Role.Button, onClick = onShow),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = str.receiptHiddenSummary(skipped.size, kinds),
      style = MaterialTheme.typography.bodySmall,
      color = TextSecondary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f)
    )
    Text(
      text = str.receiptShowHiddenBtn,
      style = MaterialTheme.typography.titleSmall,
      color = TextPrimary
    )
  }
}

@Composable
private fun ReceiptReviewSection(
  state: KitchenUiState,
  vm: KitchenViewModel
) {
  val parsed = state.parsedReceipt ?: return
  val lang = state.language
  val str = stringsFor(lang)
  var editingLine by remember { mutableStateOf<RecognizedReceiptLine?>(null) }

  val selectedCount = parsed.items.count { it.isSelected }
  val detectedStore = parsed.detectedStoreId?.let { id -> state.stores.firstOrNull { it.id == id } }

  Column(modifier = Modifier.fillMaxSize()) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = Dims.Screen)
        .padding(bottom = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (detectedStore != null) StoreLogoTile(storeId = detectedStore.id, storeName = detectedStore.name)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = str.receiptReviewTitle,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary
          )
          if (parsed.items.isNotEmpty()) {
            Text(
              text = str.receiptReviewSubtitle(selectedCount, parsed.items.size),
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (parsed.items.isNotEmpty()) {
          Row(
            modifier = Modifier
              .heightIn(min = Dims.ButtonSmall)
              .clip(AppShapes.Inner)
              .toggleable(value = selectedCount == parsed.items.size, role = Role.Checkbox) {
                vm.toggleAllReceiptItemsSelection()
              }
              .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            SpizarniaCheckbox(checked = selectedCount == parsed.items.size)
            Text(text = str.receiptSelectAllBtn, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
          }
        }
        Spacer(Modifier.weight(1f))
        // A packed product the receipt missed: scan its barcode straight onto this list.
        SecondaryGrayButton(
          text = str.receiptAddBarcodeBtn,
          leadingIcon = SpizarniaIcons.Barcode,
          onClick = { vm.openBarcodeToAppendReceipt() },
          height = Dims.ButtonSmall
        )
      }

      if (parsed.skippedItems.isNotEmpty() && parsed.items.isNotEmpty()) {
        HiddenReceiptItemsRow(
          skipped = parsed.skippedItems,
          lang = lang,
          onShow = vm::showSkippedReceiptItems
        )
      }
    }

    if (parsed.items.isEmpty()) {
      // Everything on the receipt was hidden (e.g. only a croissant and a coffee to go): say so,
      // so it doesn't look like the scan failed
      val allHidden = parsed.skippedItems.isNotEmpty()
      Box(modifier = Modifier.weight(1f).padding(horizontal = Dims.Screen)) {
        EmptyStateCard(
          title = if (allHidden) str.receiptAllHidden(parsed.skippedItems.size) else str.receiptEmptyResult,
          actionText = if (allHidden) str.receiptShowHiddenBtn else null,
          onAction = vm::showSkippedReceiptItems
        )
      }
      BottomActionBar(aboveSystemBar = false) {
        PrimaryGreenButton(
          text = str.scanAgainBtn,
          leadingIcon = SpizarniaIcons.Camera,
          onClick = vm::resetCurrentScanResult,
          modifier = Modifier.weight(1f)
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(horizontal = Dims.Screen)
      ) {
        items(parsed.items, key = { it.id }) { line ->
          ReceiptLineRow(
            line = line,
            lang = lang,
            onToggle = { vm.toggleReceiptItemSelection(line.id) },
            onOpen = { editingLine = line }
          )
          HorizontalDivider(thickness = 1.dp, color = LineSubtle)
        }
        if (parsed.totalPln != null && parsed.totalPln > 0.0) {
          item(key = "receipt_total") {
            Text(
              text = str.receiptTotal(KitchenEngine.formatPln(parsed.totalPln)),
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary,
              textAlign = TextAlign.End,
              modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
            )
          }
        }
      }

      BottomActionBar(aboveSystemBar = false) {
        SecondaryGrayButton(
          text = str.receiptAddPhotoBtn,
          leadingIcon = SpizarniaIcons.Camera,
          onClick = vm::addToReceipt,
          modifier = Modifier.weight(1f)
        )
        PrimaryGreenButton(
          text = str.addRecognizedToPantryBtn(selectedCount),
          enabled = selectedCount > 0,
          onClick = vm::commitSelectedReceiptToPantry,
          modifier = Modifier.weight(1f)
        )
      }
    }
  }

  editingLine?.let { line ->
    ReceiptLineEditSheet(
      line = line,
      lang = lang,
      onDismiss = { editingLine = null },
      onSave = { newName, newQty, newUnit ->
        vm.updateReceiptLineAndLearn(line.id, newName, newQty, newUnit)
        editingLine = null
      }
    )
  }
}

/** The same row as on the shopping list: tick · name with the amount under it · price. */
@Composable
private fun ReceiptLineRow(
  line: RecognizedReceiptLine,
  lang: AppLanguage,
  onToggle: () -> Unit,
  onOpen: () -> Unit
) {
  val name = if (lang == AppLanguage.PL) line.namePl else line.nameUk
  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Box(
      modifier = Modifier
        .size(width = 36.dp, height = 56.dp)
        .toggleable(value = line.isSelected, role = Role.Checkbox) { onToggle() }
        .semantics { contentDescription = name },
      contentAlignment = Alignment.CenterStart
    ) {
      SpizarniaCheckbox(checked = line.isSelected)
    }
    Row(
      modifier = Modifier
        .weight(1f)
        .heightIn(min = 68.dp)
        .clickable(role = Role.Button, onClick = onOpen)
        .padding(vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = name,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.Medium,
          color = if (line.isSelected) TextPrimary else TextTertiary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
        // The printed line stays in view: it is what you check the guess against.
        Text(
          text = "${KitchenEngine.formatQty(line.quantity, line.unit, lang)} · ${line.rawLine}",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      if (line.lineTotalPln != null && line.lineTotalPln > 0.0) {
        Text(
          text = KitchenEngine.formatPln(line.lineTotalPln),
          fontFamily = ManropeFamily,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 16.sp,
          color = if (line.isSelected) TextPrimary else TextTertiary,
          maxLines = 1
        )
      }
    }
  }
}

@Composable
private fun ReceiptLineEditSheet(
  line: RecognizedReceiptLine,
  lang: AppLanguage,
  onDismiss: () -> Unit,
  onSave: (String, Double, UnitCode) -> Unit
) {
  val str = stringsFor(lang)
  var name by remember(line.id) {
    mutableStateOf(if (lang == AppLanguage.PL) line.namePl else line.nameUk)
  }
  var unit by remember(line.id) { mutableStateOf(line.unit) }
  var qtyText by remember(line.id) { mutableStateOf(qtyFieldText(line.quantity)) }

  AppSheet(
    onDismiss = onDismiss,
    title = str.receiptEditItemTitle,
    subtitle = line.rawLine,
    footer = {
      SecondaryGrayButton(text = str.cancelBtn, onClick = onDismiss, modifier = Modifier.weight(1f))
      PrimaryGreenButton(
        text = str.saveBtn,
        enabled = name.isNotBlank() && (parseQty(qtyText) ?: 0.0) > 0.0,
        onClick = { onSave(name, parseQty(qtyText) ?: 1.0, unit) },
        modifier = Modifier.weight(1f)
      )
    }
  ) {
    SpizarniaInputField(
      value = name,
      onValueChange = { name = it },
      placeholder = str.productNameLabel,
      modifier = Modifier.fillMaxWidth()
    )
    QuantityEditor(
      qtyText = qtyText,
      onQtyTextChange = { qtyText = it },
      unit = unit,
      onUnitChange = { unit = it },
      name = name,
      lang = lang
    )
    Text(
      text = str.receiptLearnedHint,
      style = MaterialTheme.typography.bodySmall,
      color = TextSecondary
    )
  }
}

@Composable
private fun BarcodeScannerSection(
  state: KitchenUiState,
  hasCameraPermission: Boolean,
  onRequestCamera: () -> Unit,
  onPickGallery: () -> Unit,
  vm: KitchenViewModel
) {
  val lang = state.language
  val str = stringsFor(lang)
  var manualCode by remember { mutableStateOf("") }

  val scannedEan = state.scannedBarcodeCode
  if (!scannedEan.isNullOrBlank()) {
    BarcodeConfirmCard(
      ean = scannedEan,
      product = state.scannedBarcodeProduct,
      hint = state.scannedBarcodeHint,
      appendsToReceipt = state.barcodeAppendsToReceipt,
      lang = lang,
      onScanAgain = vm::resetCurrentScanResult,
      readLabel = vm::readLabelPhoto,
      sharesName = state.sharesBarcodeNames,
      onSharesNameChange = vm::setSharesBarcodeNames,
      onConfirm = { name, qty, unit, label ->
        vm.confirmScannedBarcodeItem(scannedEan, name, qty, unit, label)
      }
    )
    return
  }

  val liveAnalyzer = remember(vm) {
    vm.barcodeScanner.createLiveAnalyzer { code ->
      vm.onLiveBarcodeDetected(code)
    }
  }

  CaptureColumn { camera, card ->
    Text(
      text = str.barcodeHintText,
      style = MaterialTheme.typography.bodySmall,
      color = TextSecondary
    )

    if (hasCameraPermission) {
      CameraViewfinderBox(
        mode = ScannerMode.BARCODE,
        imageCaptureRef = null,
        liveBarcodeAnalyzer = liveAnalyzer,
        modifier = camera.fillMaxWidth()
      )
    } else {
      CameraPermissionCard(
        lang = lang,
        onGrantClick = onRequestCamera,
        modifier = card
      )
    }

    // Manual EAN input fallback
    val submitManual = {
      if (manualCode.length >= 8) {
        if (OpenFoodFactsRepository.isPossibleBarcode(manualCode)) vm.lookupManualBarcode(manualCode)
        else vm.showNotice(str.barcodeMistyped)
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      SpizarniaInputField(
        value = manualCode,
        onValueChange = { manualCode = it.filter { ch -> ch.isDigit() }.take(14) },
        placeholder = str.barcodeManualPlaceholder,
        leadingIcon = SpizarniaIcons.Barcode,
        keyboardOptions = KeyboardOptions(
          keyboardType = KeyboardType.Number,
          imeAction = ImeAction.Search
        ),
        keyboardActions = KeyboardActions(onSearch = { submitManual() }),
        modifier = Modifier.weight(1f)
      )
      SecondaryGrayButton(
        text = str.barcodeLookupBtn,
        onClick = submitManual
      )
    }

    SecondaryGrayButton(
      text = str.pickFromGalleryBtn,
      leadingIcon = SpizarniaIcons.ImageGallery,
      onClick = onPickGallery,
      modifier = Modifier.fillMaxWidth()
    )
    Text(
      text = str.odblAttributionNote,
      style = MaterialTheme.typography.labelMedium,
      color = TextTertiary,
      modifier = Modifier.padding(bottom = 12.dp)
    )
  }
}

@Composable
private fun BarcodeConfirmCard(
  ean: String,
  product: pl.spizarnia.app.data.EanProductResult?,
  hint: pl.spizarnia.app.data.OpenFoodFactsRepository.ManufacturerHint?,
  appendsToReceipt: Boolean,
  lang: AppLanguage,
  onScanAgain: () -> Unit,
  readLabel: suspend (Bitmap) -> String,
  sharesName: Boolean,
  onSharesNameChange: (Boolean) -> Unit,
  onConfirm: (String, Double, UnitCode, ProductLabel?) -> Unit
) {
  val str = stringsFor(lang)
  // Saveable: the label is photographed in the camera app, and the phone may close this one meanwhile.
  var label by rememberSaveable(ean, stateSaver = ProductLabelSaver) { mutableStateOf(ProductLabel()) }
  var name by rememberSaveable(ean, product?.namePl) {
    // Unknown product: start with the manufacturer's brand so only the product name needs typing
    mutableStateOf(product?.displayName(lang) ?: hint?.brand?.let { "$it " }.orEmpty())
  }

  val isShopScaleCode = OpenFoodFactsRepository.isShopScaleCode(ean)
  val matchedCanonical = remember(name) {
    if (product == null && name.isNotBlank()) {
      KitchenEngine.resolveCanonical(name, SeedCatalog.ingredients)
    } else null
  }

  var unit by rememberSaveable(ean, product?.namePl) {
    mutableStateOf(product?.unit ?: UnitCode.PCS)
  }
  var qtyText by rememberSaveable(ean, product?.namePl) {
    mutableStateOf(qtyFieldText(product?.quantity ?: 1.0))
  }

  var sizedFor by rememberSaveable(ean) { mutableStateOf<String?>(null) }
  LaunchedEffect(matchedCanonical?.id) {
    if (product == null && matchedCanonical != null && matchedCanonical.id != sizedFor) {
      sizedFor = matchedCanonical.id
      unit = matchedCanonical.defaultUnit
      qtyText = qtyFieldText(matchedCanonical.typicalPackQty)
    }
  }

  Column(modifier = Modifier.fillMaxSize().imePadding()) {
    Column(
      modifier = Modifier
        .weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = Dims.Screen)
        .padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      AppCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = if (product != null) str.barcodeFoundLabel else str.barcodeUnknownLabel,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
          )
          Text(
            text = listOf(product?.brand.orEmpty(), "EAN $ean").filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
          )
          if (product == null && isShopScaleCode) {
            Text(text = str.barcodeShopScaleHint, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
          }
          if (product == null && hint != null) {
            Text(
              text = str.barcodeManufacturerHint(hint.brand),
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary
            )
          }
        }
        SpizarniaInputField(
          value = name,
          onValueChange = { name = it },
          placeholder = str.productNameLabel,
          modifier = Modifier.fillMaxWidth()
        )
        QuantityEditor(
          qtyText = qtyText,
          onQtyTextChange = { qtyText = it },
          unit = unit,
          onUnitChange = { unit = it },
          name = name,
          lang = lang
        )
        // What Open Food Facts does not know can help others, but only if the user wants it sent.
        // A shop's own scale code means nothing elsewhere, so it is never sent.
        if (!isShopScaleCode && (product == null || !product.fromOpenFoodFacts)) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .toggleable(value = sharesName, role = Role.Checkbox) { onSharesNameChange(it) },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            SpizarniaCheckbox(checked = sharesName)
            Column(modifier = Modifier.weight(1f)) {
              Text(text = str.shareBarcodeNameLabel, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
              Text(text = str.shareBarcodeNameHint, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
          }
        }
      }

      if (product == null && sharesName && !isShopScaleCode) {
        // Not in any database yet: a few photos of the pack let the next person find it ready-made.
        LabelCaptureCard(
          lang = lang,
          ean = ean,
          label = label,
          onLabelChange = { label = it },
          readLabel = readLabel,
          onFront = { guess, packQty, packUnit ->
            if (guess.isNotBlank() && (name.isBlank() || name.trim() == hint?.brand?.trim())) name = guess
            if (packQty != null && packUnit != null) {
              qtyText = qtyFieldText(packQty)
              unit = packUnit
            }
          }
        )
      } else if (product != null && (product.ingredients.isNotBlank() || product.nutrition != null)) {
        LabelInfoCard(lang = lang, ingredients = product.ingredients, nutrition = product.nutrition)
      }

      Text(
        text = str.odblAttributionNote,
        style = MaterialTheme.typography.labelMedium,
        color = TextTertiary
      )
    }
    BottomActionBar(aboveSystemBar = false) {
      SecondaryGrayButton(
        text = str.scanAgainBtn,
        onClick = onScanAgain,
        modifier = Modifier.weight(1f)
      )
      PrimaryGreenButton(
        text = if (appendsToReceipt) str.receiptAddBarcodeBtn else str.addToPantrySingleBtn,
        enabled = name.isNotBlank() && (parseQty(qtyText) ?: 0.0) > 0.0,
        onClick = { onConfirm(name, parseQty(qtyText) ?: 1.0, unit, label.takeUnless { it.isEmpty }) },
        modifier = Modifier.weight(1f)
      )
    }
  }
}

@Composable
private fun ProduceCaptureSection(
  hasCameraPermission: Boolean,
  isBusy: Boolean,
  lang: AppLanguage,
  onRequestCamera: () -> Unit,
  onPickGallery: () -> Unit,
  onShoot: () -> Unit,
  onCaptured: (Bitmap?) -> Unit
) {
  val str = stringsFor(lang)
  val context = LocalContext.current
  val imageCaptureRef = remember { mutableStateOf<ImageCapture?>(null) }

  CaptureColumn { camera, card ->
    Text(
      text = str.photoProduceHint,
      style = MaterialTheme.typography.bodySmall,
      color = TextSecondary
    )

    if (hasCameraPermission) {
      CameraViewfinderBox(
        mode = ScannerMode.PHOTO_PRODUCE,
        imageCaptureRef = imageCaptureRef,
        liveBarcodeAnalyzer = null,
        modifier = camera.fillMaxWidth()
      )
    } else {
      CameraPermissionCard(
        lang = lang,
        onGrantClick = onRequestCamera,
        modifier = card
      )
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(bottom = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      SecondaryGrayButton(
        text = str.pickFromGalleryBtn,
        leadingIcon = SpizarniaIcons.ImageGallery,
        onClick = onPickGallery,
        modifier = Modifier.weight(1f)
      )
      if (hasCameraPermission) {
        PrimaryGreenButton(
          text = str.capturePhotoBtn,
          leadingIcon = SpizarniaIcons.Camera,
          enabled = !isBusy,
          onClick = {
            onShoot()
            captureBitmapFromCamera(context, imageCaptureRef.value, onCaptured)
          },
          modifier = Modifier.weight(1f)
        )
      }
    }
  }
}

@Composable
private fun ProduceTop3ResultSection(
  result: ProduceClassificationResult,
  lang: AppLanguage,
  onScanAgain: () -> Unit,
  onConfirm: (pl.spizarnia.app.model.CanonicalIngredient, Double, UnitCode) -> Unit
) {
  val str = stringsFor(lang)
  // Nothing may be pre-ticked when the photo is not produce: the three classes behind it are the
  // closed set's least-bad guesses, not an answer.
  var selectedIdx by remember(result) { mutableIntStateOf(if (result.isRecognizedProduce) 0 else -1) }
  var otherPick by remember(result) { mutableStateOf<pl.spizarnia.app.model.CanonicalIngredient?>(null) }
  var showOtherList by remember(result) { mutableStateOf(false) }
  val chosen = otherPick ?: result.top3.getOrNull(selectedIdx)?.ingredient

  var unit by remember(chosen?.id) {
    mutableStateOf(chosen?.defaultUnit ?: UnitCode.PCS)
  }
  var qtyText by remember(chosen?.id) { mutableStateOf(qtyFieldText(chosen?.typicalPackQty ?: 1.0)) }

  Column(modifier = Modifier.fillMaxSize().imePadding()) {
    Column(
      modifier = Modifier
        .weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = Dims.Screen)
        .padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      if (result.isRecognizedProduce) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = str.photoTop3Title,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary
          )
          Text(
            text = str.photoTapCorrectHint,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
          )
        }
        result.top3.forEachIndexed { idx, pred ->
          ProduceChoiceRow(
            name = pred.ingredient.name(lang),
            detail = "${(pred.confidence * 100f).roundToInt().coerceIn(1, 99)}%",
            selected = otherPick == null && idx == selectedIdx,
            onClick = { selectedIdx = idx; otherPick = null }
          )
        }
      } else {
        // Percentages here would be fiction: the head is a closed set of 34 produce classes, so a
        // book still produces a "winner". Say so plainly instead of inventing 98 % Zielenina.
        EmptyStateCard(title = str.photoNotProduceTitle, body = str.photoNotProduceBody)
      }

      // None of the three is right: pick from every fruit/vegetable the model knows.
      // The pick is remembered on the device, so this photo style is recognised next time.
      if (result.allCandidates.isNotEmpty()) {
        ProduceChoiceRow(
          name = otherPick?.name(lang) ?: str.photoOtherProduct,
          selected = otherPick != null,
          icon = if (showOtherList) SpizarniaIcons.ChevronUp else SpizarniaIcons.ChevronDown,
          onClick = { showOtherList = !showOtherList }
        )
        if (showOtherList) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            for (ing in result.allCandidates.sortedBy { it.name(lang) }) {
              AppChip(
                label = ing.name(lang),
                selected = otherPick?.id == ing.id,
                onClick = {
                  otherPick = ing
                  showOtherList = false
                }
              )
            }
          }
        }
      }

      if (chosen != null) {
        AppCard {
          QuantityEditor(
            qtyText = qtyText,
            onQtyTextChange = { qtyText = it },
            unit = unit,
            onUnitChange = { unit = it },
            name = chosen.name(lang),
            lang = lang
          )
        }
      }
    }

    BottomActionBar(aboveSystemBar = false) {
      SecondaryGrayButton(
        text = str.scanAgainBtn,
        onClick = onScanAgain,
        modifier = Modifier.weight(1f)
      )
      PrimaryGreenButton(
        text = str.addToPantrySingleBtn,
        enabled = chosen != null && (parseQty(qtyText) ?: 0.0) > 0.0,
        onClick = { if (chosen != null) onConfirm(chosen, parseQty(qtyText) ?: 1.0, unit) },
        modifier = Modifier.weight(1f)
      )
    }
  }
}

/** One answer of several; the chosen one is outlined in white, like a chosen shop. */
@Composable
private fun ProduceChoiceRow(
  name: String,
  selected: Boolean,
  onClick: () -> Unit,
  detail: String = "",
  icon: ImageVector? = null
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 60.dp)
      .clip(AppShapes.Control)
      .background(BgCard)
      .border(1.5.dp, if (selected) TextPrimary else Color.Transparent, AppShapes.Control)
      .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = name,
      style = MaterialTheme.typography.titleMedium,
      color = TextPrimary,
      modifier = Modifier.weight(1f)
    )
    if (detail.isNotBlank()) {
      Text(text = detail, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    }
    if (icon != null) Icon(icon, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
  }
}

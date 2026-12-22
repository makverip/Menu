package pl.spizarnia.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.domain.ProductLabel
import pl.spizarnia.app.domain.ReceiptSkipReason
import pl.spizarnia.app.domain.RecognizedReceiptLine
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.UnitCode
import pl.spizarnia.app.scanner.BitmapLoader
import pl.spizarnia.app.scanner.ProduceClassificationResult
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

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    hasCameraPermission = granted
  }

  LaunchedEffect(Unit) {
    if (!hasCameraPermission) {
      permissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  val galleryLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.GetContent()
  ) { uri: Uri? ->
    if (uri != null) {
      scope.launch {
        // The spinner starts the instant a picture is picked — decoding a 12 MP photo is not free.
        vm.setScannerBusy(true)
        val maxDim = if (mode == ScannerMode.RECEIPT) 2200 else 1280
        val bmp = BitmapLoader.decodeOrientedBitmap(context, uri, maxDimPx = maxDim)
        if (bmp == null) {
          vm.setScannerBusy(false)
        } else {
          when (mode) {
            ScannerMode.RECEIPT -> vm.processReceiptBitmap(bmp)
            ScannerMode.BARCODE -> vm.processBarcodeBitmap(bmp)
            ScannerMode.PHOTO_PRODUCE -> vm.processProducePhotoBitmap(bmp)
          }
        }
      }
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
      .statusBarsPadding()
      .navigationBarsPadding()
  ) {
    // Top Header
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      CircleIconButton(
        icon = SpizarniaIcons.ChevronLeft,
        contentDescription = str.cancelBtn,
        onClick = { vm.handleSystemBack() }
      )
      Text(
        text = str.scannerTitle,
        style = MaterialTheme.typography.headlineSmall,
        color = TextPrimary,
        modifier = Modifier.weight(1f)
      )
    }

    // Mode switcher (hidden while appending a barcode directly onto an active receipt review)
    if (!state.barcodeAppendsToReceipt) {
      SegmentedTabBar(
        items = listOf(str.segScanReceipt, str.segScanBarcode, str.segScanPhoto),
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
        modifier = Modifier.padding(horizontal = 20.dp)
      )
      Spacer(Modifier.height(12.dp))
    }

    Box(modifier = Modifier.weight(1f)) {
      when (mode) {
        ScannerMode.RECEIPT -> {
          val parsed = state.parsedReceipt
          if (parsed != null) {
            ReceiptReviewSection(
              state = state,
              vm = vm
            )
          } else {
            ReceiptCaptureSection(
              hasCameraPermission = hasCameraPermission,
              isBusy = state.isScannerBusy,
              lang = lang,
              onRequestCamera = { permissionLauncher.launch(Manifest.permission.CAMERA) },
              onPickGallery = { galleryLauncher.launch("image/*") },
              onCaptured = vm::processReceiptBitmap
            )
          }
        }

        ScannerMode.BARCODE -> {
          BarcodeScannerSection(
            state = state,
            hasCameraPermission = hasCameraPermission,
            onRequestCamera = { permissionLauncher.launch(Manifest.permission.CAMERA) },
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
              onRequestCamera = { permissionLauncher.launch(Manifest.permission.CAMERA) },
              onPickGallery = { galleryLauncher.launch("image/*") },
              onCaptured = vm::processProducePhotoBitmap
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
              .clip(RoundedCornerShape(20.dp))
              .background(BgCard)
              .border(1.dp, LineRegular, RoundedCornerShape(20.dp))
              .padding(horizontal = 28.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            CircularProgressIndicator(
              color = AccentGreen,
              strokeWidth = 3.dp,
              modifier = Modifier.size(32.dp)
            )
            Text(
              text = str.scanningInProgress,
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
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val previewView = remember {
    PreviewView(context).apply {
      implementationMode = PreviewView.ImplementationMode.COMPATIBLE
      scaleType = PreviewView.ScaleType.FILL_CENTER
    }
  }

  DisposableEffect(lifecycleOwner, mode, liveBarcodeAnalyzer != null) {
    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
    val analysisExecutor = Executors.newSingleThreadExecutor()
    var boundProvider: ProcessCameraProvider? = null

    val listener = Runnable {
      val provider = runCatching { cameraProviderFuture.get() }.getOrNull() ?: return@Runnable
      boundProvider = provider
      val preview = Preview.Builder().build().also {
        it.surfaceProvider = previewView.surfaceProvider
      }

      val useCases = mutableListOf<androidx.camera.core.UseCase>(preview)

      if (imageCaptureRef != null) {
        val capture = ImageCapture.Builder()
          .setCaptureMode(
            if (mode == ScannerMode.RECEIPT) ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
            else ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
          )
          .build()
        imageCaptureRef.value = capture
        useCases.add(capture)
      }

      if (liveBarcodeAnalyzer != null) {
        val analysis = ImageAnalysis.Builder()
          .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
          .build()
          .also { it.setAnalyzer(analysisExecutor, liveBarcodeAnalyzer) }
        useCases.add(analysis)
      }

      runCatching {
        provider.unbindAll()
        provider.bindToLifecycle(
          lifecycleOwner,
          CameraSelector.DEFAULT_BACK_CAMERA,
          *useCases.toTypedArray()
        )
      }
    }

    cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))

    onDispose {
      imageCaptureRef?.value = null
      runCatching { boundProvider?.unbindAll() }
      analysisExecutor.shutdown()
    }
  }

  Box(
    modifier = modifier
      .clip(RoundedCornerShape(22.dp))
      .background(BgCard)
      .border(1.dp, LineRegular, RoundedCornerShape(22.dp))
  ) {
    AndroidView(
      factory = { previewView },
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
          color = AccentGreen.copy(alpha = 0.85f),
          start = Offset(left + 16.dp.toPx(), top + frameH / 2f),
          end = Offset(left + frameW - 16.dp.toPx(), top + frameH / 2f),
          strokeWidth = 2.dp.toPx()
        )
      }
    }
  }
}

private fun captureBitmapFromCamera(
  context: android.content.Context,
  imageCapture: ImageCapture?,
  onBitmap: (Bitmap) -> Unit
) {
  val cap = imageCapture ?: return
  cap.takePicture(
    ContextCompat.getMainExecutor(context),
    object : ImageCapture.OnImageCapturedCallback() {
      override fun onCaptureSuccess(image: ImageProxy) {
        val bmp = try {
          val raw = runCatching { image.toBitmap() }.getOrNull()
          val rot = image.imageInfo.rotationDegrees
          if (raw != null) BitmapLoader.rotateBitmapIfNeeded(raw, rot) else null
        } finally {
          image.close()
        }
        if (bmp != null) {
          onBitmap(bmp)
        }
      }

      override fun onError(exception: ImageCaptureException) {
        // Handled silently; user can retry or pick from gallery
      }
    }
  )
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
      .clip(RoundedCornerShape(22.dp))
      .background(BgCard)
      .border(1.dp, LineRegular, RoundedCornerShape(22.dp))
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
      color = TextSecondary
    )
    SecondaryGrayButton(
      text = str.grantCameraBtn,
      leadingIcon = SpizarniaIcons.Camera,
      onClick = onGrantClick,
      height = 46.dp
    )
  }
}

@Composable
private fun ReceiptCaptureSection(
  hasCameraPermission: Boolean,
  isBusy: Boolean,
  lang: AppLanguage,
  onRequestCamera: () -> Unit,
  onPickGallery: () -> Unit,
  onCaptured: (Bitmap) -> Unit
) {
  val str = stringsFor(lang)
  val context = LocalContext.current
  val imageCaptureRef = remember { mutableStateOf<ImageCapture?>(null) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 20.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    if (hasCameraPermission) {
      CameraViewfinderBox(
        mode = ScannerMode.RECEIPT,
        imageCaptureRef = imageCaptureRef,
        liveBarcodeAnalyzer = null,
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
      )
    } else {
      CameraPermissionCard(
        lang = lang,
        onGrantClick = onRequestCamera,
        modifier = Modifier.weight(1f)
      )
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(bottom = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp)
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
            captureBitmapFromCamera(context, imageCaptureRef.value, onCaptured)
          },
          modifier = Modifier.weight(1.35f)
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
      .clip(RoundedCornerShape(11.dp))
      .clickable(onClick = onShow)
      .padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = str.receiptHiddenSummary(skipped.size, kinds),
      fontFamily = InterFamily,
      fontSize = 12.sp,
      color = TextTertiary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f)
    )
    Text(
      text = str.receiptShowHiddenBtn,
      fontFamily = InterFamily,
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = SoftGreenText
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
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
  val detectedStore = parsed.detectedStoreId?.let { id ->
    state.stores.firstOrNull { it.id == id }
  }

  Column(modifier = Modifier.fillMaxSize()) {
    // Summary & Action Header
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 4.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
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
        if (detectedStore != null) {
          Row(
            modifier = Modifier
              .clip(CircleShape)
              .background(BgCard)
              .padding(start = 6.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            StoreLogoTile(
              storeId = detectedStore.id,
              storeName = detectedStore.name,
              size = 26.dp,
              padding = 3.dp,
              isCircular = true
            )
            Text(
              text = detectedStore.name,
              fontFamily = InterFamily,
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = TextPrimary
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (parsed.items.isNotEmpty()) {
          Row(
            modifier = Modifier
              .height(38.dp)
              .clip(RoundedCornerShape(11.dp))
              .background(BgInput)
              .clickable { vm.toggleAllReceiptItemsSelection() }
              .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            SpizarniaCheckbox(
              checked = selectedCount == parsed.items.size,
              onToggle = vm::toggleAllReceiptItemsSelection,
              size = 18.dp
            )
            Text(
              text = str.receiptSelectAllBtn,
              fontFamily = InterFamily,
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = TextPrimary
            )
          }
        }

        // "+ Штрихкод" / "+ Kod EAN": append packed EAN item directly onto this receipt!
        Row(
          modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(BgInput)
            .clickable { vm.openBarcodeToAppendReceipt() }
            .padding(horizontal = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Icon(
            imageVector = SpizarniaIcons.Barcode,
            contentDescription = null,
            tint = TextPrimary,
            modifier = Modifier.size(17.dp)
          )
          Text(
            text = str.receiptAddBarcodeBtn,
            fontFamily = InterFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary
          )
        }

        Spacer(Modifier.weight(1f))

        if (parsed.totalPln != null && parsed.totalPln > 0.0) {
          Text(
            text = "SUMA ${KitchenEngine.formatPln(parsed.totalPln)}",
            fontFamily = ManropeFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextSecondary
          )
        }
      }

      if (parsed.skippedItems.isNotEmpty() && parsed.items.isNotEmpty()) {
        HiddenReceiptItemsRow(
          skipped = parsed.skippedItems,
          lang = lang,
          onShow = vm::showSkippedReceiptItems
        )
      }
    }

    Spacer(Modifier.height(8.dp))
    HorizontalDivider(thickness = 1.dp, color = LineSubtle)

    if (parsed.items.isEmpty()) {
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .padding(20.dp),
        contentAlignment = Alignment.Center
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(BgCard)
            .padding(22.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          // Everything on the receipt was hidden (e.g. only a croissant and a coffee to go): say so,
          // so it doesn't look like the scan failed
          val allHidden = parsed.skippedItems.isNotEmpty()
          Text(
            text = if (allHidden) str.receiptAllHidden(parsed.skippedItems.size) else str.receiptEmptyResult,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
          )
          if (allHidden) {
            SecondaryGrayButton(
              text = str.receiptShowHiddenBtn,
              onClick = vm::showSkippedReceiptItems,
              modifier = Modifier.fillMaxWidth()
            )
          }
          PrimaryGreenButton(
            text = str.scanAgainBtn,
            leadingIcon = SpizarniaIcons.Camera,
            onClick = vm::resetCurrentScanResult,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        items(parsed.items, key = { it.id }) { line ->
          val displayName = if (lang == AppLanguage.PL) line.namePl else line.nameUk
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(16.dp))
              .background(BgCard)
              .clickable { editingLine = line }
              .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            SpizarniaCheckbox(
              checked = line.isSelected,
              onToggle = { vm.toggleReceiptItemSelection(line.id) },
              size = 24.dp
            )

            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = displayName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (line.isSelected) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                text = line.rawLine,
                fontFamily = InterFamily,
                fontSize = 12.sp,
                color = TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }

            Column(horizontalAlignment = Alignment.End) {
              Text(
                text = KitchenEngine.formatQty(line.quantity, line.unit, lang),
                fontFamily = ManropeFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = TextPrimary
              )
              if (line.lineTotalPln != null && line.lineTotalPln > 0.0) {
                Text(
                  text = KitchenEngine.formatPln(line.lineTotalPln),
                  fontFamily = InterFamily,
                  fontSize = 12.sp,
                  color = TextTertiary
                )
              }
            }

            Icon(
              imageVector = SpizarniaIcons.EditPen,
              contentDescription = str.receiptEditItemTitle,
              tint = TextTertiary,
              modifier = Modifier.size(18.dp)
            )
          }
        }
      }

      // Sticky Bottom Commit CTA
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .background(BgPrimary)
      ) {
        HorizontalDivider(thickness = 1.dp, color = LineSubtle)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          SecondaryGrayButton(
            text = str.scanAgainBtn,
            onClick = vm::resetCurrentScanResult,
            modifier = Modifier.weight(0.9f)
          )
          PrimaryGreenButton(
            text = str.addRecognizedToPantryBtn(selectedCount),
            leadingIcon = SpizarniaIcons.Check,
            enabled = selectedCount > 0,
            onClick = vm::commitSelectedReceiptToPantry,
            modifier = Modifier.weight(1.45f)
          )
        }
      }
    }
  }

  val targetEdit = editingLine
  if (targetEdit != null) {
    ReceiptLineEditSheet(
      line = targetEdit,
      lang = lang,
      onDismiss = { editingLine = null },
      onSave = { newName, newQty, newUnit ->
        vm.updateReceiptLineAndLearn(targetEdit.id, newName, newQty, newUnit)
        editingLine = null
      }
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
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
  var qtyText by remember(line.id) {
    val q = line.quantity
    mutableStateOf(if (q % 1.0 == 0.0) q.toInt().toString() else q.toString())
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = BgCard,
    contentColor = TextPrimary
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Text(
        text = str.receiptEditItemTitle,
        style = MaterialTheme.typography.titleLarge,
        color = TextPrimary
      )

      Text(
        text = line.rawLine,
        fontFamily = InterFamily,
        fontSize = 13.sp,
        color = TextTertiary
      )

      SpizarniaInputField(
        value = name,
        onValueChange = { name = it },
        placeholder = str.productNameLabel,
        modifier = Modifier.fillMaxWidth()
      )

      QuantityAndUnitEditor(
        qtyText = qtyText,
        onQtyTextChange = { qtyText = it },
        unit = unit,
        onUnitChange = { unit = it },
        lang = lang
      )

      Text(
        text = str.receiptLearnedHint,
        style = MaterialTheme.typography.bodySmall,
        color = SoftGreenText
      )

      PrimaryGreenButton(
        text = str.saveProductBtn,
        enabled = name.trim().isNotEmpty(),
        onClick = {
          val parsed = qtyText.replace(',', '.').toDoubleOrNull() ?: 1.0
          onSave(name, parsed, unit)
        },
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 12.dp)
      )
    }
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

  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 20.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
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
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
      )
    } else {
      CameraPermissionCard(
        lang = lang,
        onGrantClick = onRequestCamera,
        modifier = Modifier.weight(1f)
      )
    }

    // Manual EAN input fallback
    val submitManual = {
      if (manualCode.count { it.isDigit() } >= 8) {
        vm.lookupManualBarcode(manualCode)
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
        onClick = submitManual,
        modifier = Modifier.widthIn(min = 92.dp)
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      SecondaryGrayButton(
        text = str.pickFromGalleryBtn,
        leadingIcon = SpizarniaIcons.ImageGallery,
        onClick = onPickGallery,
        height = 44.dp
      )
      Text(
        text = str.odblAttributionNote,
        fontFamily = InterFamily,
        fontSize = 11.sp,
        color = TextTertiary,
        modifier = Modifier
          .weight(1f)
          .padding(start = 12.dp),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
    }
    Spacer(Modifier.height(4.dp))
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
  onConfirm: (String, Double, UnitCode, ProductLabel?) -> Unit
) {
  val str = stringsFor(lang)
  var label by remember(ean) { mutableStateOf(ProductLabel()) }
  var name by remember(ean, product) {
    // Unknown product: start with the manufacturer's brand so only the product name needs typing
    mutableStateOf(product?.displayName(lang) ?: hint?.brand?.let { "$it " }.orEmpty())
  }

  val matchedCanonical = remember(name) {
    if (product == null && name.isNotBlank()) {
      KitchenEngine.resolveCanonical(name, SeedCatalog.ingredients)
    } else null
  }

  var unit by remember(ean, product) {
    mutableStateOf(product?.unit ?: UnitCode.PCS)
  }
  var qtyText by remember(ean, product) {
    val startQty = product?.quantity ?: 1.0
    mutableStateOf(if (startQty % 1.0 == 0.0) startQty.toInt().toString() else startQty.toString())
  }

  LaunchedEffect(matchedCanonical?.id) {
    if (product == null && matchedCanonical != null) {
      unit = matchedCanonical.defaultUnit
      val def = matchedCanonical.typicalPackQty
      qtyText = if (def % 1.0 == 0.0) def.toInt().toString() else def.toString()
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(22.dp))
        .background(BgCard)
        .border(1.dp, LineRegular, RoundedCornerShape(22.dp))
        .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = "EAN $ean",
          fontFamily = ManropeFamily,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 18.sp,
          color = TextPrimary
        )
        if (product != null) {
          SoftGreenPill(text = str.barcodeFoundLabel)
        }
      }

      if (product == null) {
        Text(
          text = str.barcodeUnknownLabel,
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )
        if (hint != null) {
          Text(
            text = str.barcodeManufacturerHint(hint.brand),
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary
          )
        }
      } else if (product.brand.isNotBlank()) {
        Text(
          text = product.brand,
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )
      }

      SpizarniaInputField(
        value = name,
        onValueChange = { name = it },
        placeholder = str.productNameLabel,
        modifier = Modifier.fillMaxWidth()
      )

      QuantityAndUnitEditor(
        qtyText = qtyText,
        onQtyTextChange = { qtyText = it },
        unit = unit,
        onUnitChange = { unit = it },
        lang = lang
      )

      Text(
        text = str.odblAttributionNote,
        fontFamily = InterFamily,
        fontSize = 11.5.sp,
        color = TextTertiary
      )
    }

    if (product == null) {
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
            qtyText = if (packQty % 1.0 == 0.0) packQty.toInt().toString() else packQty.toString()
            unit = packUnit
          }
        }
      )
    } else if (product.ingredients.isNotBlank() || product.nutrition != null) {
      LabelInfoCard(lang = lang, ingredients = product.ingredients, nutrition = product.nutrition)
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      SecondaryGrayButton(
        text = str.scanAgainBtn,
        onClick = onScanAgain,
        modifier = Modifier.weight(0.95f)
      )
      PrimaryGreenButton(
        text = if (appendsToReceipt) str.receiptAddBarcodeBtn else str.addToPantrySingleBtn,
        leadingIcon = SpizarniaIcons.Check,
        enabled = name.trim().isNotEmpty(),
        onClick = {
          val parsed = qtyText.replace(',', '.').toDoubleOrNull() ?: 1.0
          onConfirm(name, parsed, unit, label.takeUnless { it.isEmpty })
        },
        modifier = Modifier.weight(1.4f)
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
  onCaptured: (Bitmap) -> Unit
) {
  val str = stringsFor(lang)
  val context = LocalContext.current
  val imageCaptureRef = remember { mutableStateOf<ImageCapture?>(null) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 20.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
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
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
      )
    } else {
      CameraPermissionCard(
        lang = lang,
        onGrantClick = onRequestCamera,
        modifier = Modifier.weight(1f)
      )
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(bottom = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp)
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
            captureBitmapFromCamera(context, imageCaptureRef.value, onCaptured)
          },
          modifier = Modifier.weight(1.35f)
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
  var qtyText by remember(chosen?.id) {
    val def = chosen?.typicalPackQty ?: 1.0
    mutableStateOf(if (def % 1.0 == 0.0) def.toInt().toString() else def.toString())
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    if (!result.isRecognizedProduce) {
      // Percentages here would be fiction: the head is a closed set of 34 produce classes, so a
      // book still produces a "winner". Say so plainly instead of inventing 98 % Zielenina.
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(18.dp))
          .background(BgCard)
          .border(width = 1.dp, color = LineRegular, shape = RoundedCornerShape(18.dp))
          .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        Icon(
          SpizarniaIcons.Camera,
          contentDescription = null,
          tint = TextSecondary,
          modifier = Modifier.size(24.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = str.photoNotProduceTitle,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
          )
          Text(
            text = str.photoNotProduceBody,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
          )
        }
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = str.photoTop3Title,
          style = MaterialTheme.typography.titleLarge,
          color = TextPrimary
        )
        Text(
          text = str.photoTapCorrectHint,
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )
      }
    }

    if (result.isRecognizedProduce) result.top3.forEachIndexed { idx, pred ->
      val active = otherPick == null && idx == selectedIdx
      val pct = (pred.confidence * 100f).roundToInt().coerceIn(1, 99)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(18.dp))
          .background(if (active) BgInput else BgCard)
          .border(
            width = if (active) 1.5.dp else 1.dp,
            color = if (active) TextPrimary else LineRegular,
            shape = RoundedCornerShape(18.dp)
          )
          .clickable { selectedIdx = idx; otherPick = null }
          .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        SpizarniaCheckbox(
          checked = active,
          onToggle = { selectedIdx = idx; otherPick = null },
          size = 24.dp
        )

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = pred.ingredient.name(lang),
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
          )
          Text(
            text = pred.ingredient.aisle.title(lang),
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
          )
        }

        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) SoftGreenBg else BgPrimary)
            .padding(horizontal = 10.dp, vertical = 4.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = "$pct%",
            fontFamily = ManropeFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp,
            color = if (active) SoftGreenText else TextSecondary
          )
        }
      }
    }

    // None of the three is right: pick from every fruit/vegetable the model knows.
    // The pick is remembered on the device, so this photo style is recognised next time.
    if (result.allCandidates.isNotEmpty()) {
      val other = otherPick
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(18.dp))
          .background(if (other != null) BgInput else BgCard)
          .border(
            width = if (other != null) 1.5.dp else 1.dp,
            color = if (other != null) TextPrimary else LineRegular,
            shape = RoundedCornerShape(18.dp)
          )
          .clickable { showOtherList = !showOtherList }
          .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(SpizarniaIcons.EditPen, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(22.dp))
        Text(
          text = other?.name(lang) ?: str.photoOtherProduct,
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary,
          modifier = Modifier.weight(1f)
        )
        Icon(
          if (showOtherList) SpizarniaIcons.ChevronUp else SpizarniaIcons.ChevronDown,
          contentDescription = null,
          tint = TextSecondary
        )
      }
      if (showOtherList) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          for (ing in result.allCandidates.sortedBy { it.name(lang) }) {
            val active = otherPick?.id == ing.id
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(if (active) TextPrimary else BgInput)
                .clickable {
                  otherPick = ing
                  showOtherList = false
                }
                .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
              Text(
                text = ing.name(lang),
                style = MaterialTheme.typography.bodyMedium,
                color = if (active) OnAccentDark else TextPrimary
              )
            }
          }
        }
      }
    }

    if (chosen != null) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(18.dp))
          .background(BgCard)
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        QuantityAndUnitEditor(
          qtyText = qtyText,
          onQtyTextChange = { qtyText = it },
          unit = unit,
          onUnitChange = { unit = it },
          lang = lang
        )
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(bottom = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      SecondaryGrayButton(
        text = str.scanAgainBtn,
        onClick = onScanAgain,
        modifier = Modifier.weight(0.95f)
      )
      PrimaryGreenButton(
        text = str.addToPantrySingleBtn,
        leadingIcon = SpizarniaIcons.Check,
        enabled = chosen != null,
        onClick = {
          if (chosen != null) {
            val parsed = qtyText.replace(',', '.').toDoubleOrNull() ?: 1.0
            onConfirm(chosen, parsed, unit)
          }
        },
        modifier = Modifier.weight(1.4f)
      )
    }
  }
}

@Composable
private fun QuantityAndUnitEditor(
  qtyText: String,
  onQtyTextChange: (String) -> Unit,
  unit: UnitCode,
  onUnitChange: (UnitCode) -> Unit,
  lang: AppLanguage
) {
  val str = stringsFor(lang)
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(
      modifier = Modifier
        .size(52.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(BgInput)
        .clickable {
          val cur = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
          val next = (cur - unit.smartStep).coerceAtLeast(0.0)
          onQtyTextChange(if (next % 1.0 == 0.0) next.toInt().toString() else next.toString())
        },
      contentAlignment = Alignment.Center
    ) {
      Icon(SpizarniaIcons.Minus, contentDescription = null, tint = TextPrimary)
    }

    SpizarniaInputField(
      value = qtyText,
      onValueChange = onQtyTextChange,
      placeholder = str.qtyLabel,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      trailingClear = false,
      modifier = Modifier.weight(1f)
    )

    Box(
      modifier = Modifier
        .size(52.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(BgInput)
        .clickable {
          val cur = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
          val next = cur + unit.smartStep
          onQtyTextChange(if (next % 1.0 == 0.0) next.toInt().toString() else next.toString())
        },
      contentAlignment = Alignment.Center
    ) {
      Icon(SpizarniaIcons.Plus, contentDescription = null, tint = TextPrimary)
    }
  }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    for (u in listOf(UnitCode.GRAM, UnitCode.KILOGRAM, UnitCode.MILLILITER, UnitCode.LITER, UnitCode.PCS)) {
      val active = u == unit
      Box(
        modifier = Modifier
          .weight(1f)
          .height(40.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (active) TextPrimary else BgInput)
          .clickable { onUnitChange(u) },
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = u.label(lang),
          fontFamily = InterFamily,
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
          color = if (active) OnAccentDark else TextSecondary
        )
      }
    }
  }
}

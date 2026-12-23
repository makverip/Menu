package pl.spizarnia.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.data.ProductVisuals
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.CatalogItemVariant
import pl.spizarnia.app.model.CatalogSourceKind
import pl.spizarnia.app.model.CatalogTarget
import pl.spizarnia.app.model.UnitCode
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

/**
 * Full-screen grocery-delivery catalog: search the bundled 155k-product Polish extract, browse by
 * department, and add packs with a `− N +` counter without ever leaving the screen.
 */
@Composable
fun ProductCatalogScreen(
  state: KitchenUiState,
  vm: KitchenViewModel
) {
  val lang = state.language
  val str = stringsFor(lang)
  val target = state.activeCatalogTarget ?: return

  var qtyDialogFor by remember { mutableStateOf<CatalogItemVariant?>(null) }
  var zoomVariant by remember { mutableStateOf<CatalogItemVariant?>(null) }
  val searchFocus = remember { FocusRequester() }
  // Opened with a query already typed (from the pantry search): show the tiles first and keep the
  // keyboard down, so the "+" on the result is right there instead of under the keyboard.
  LaunchedEffect(target) {
    if (state.catalogQuery.isBlank()) runCatching { searchFocus.requestFocus() }
  }

  val isBrowsing = state.catalogQuery.isBlank() &&
    state.catalogSelectedAisle == null &&
    !state.catalogOnlyPromos &&
    state.catalogStoreFilter == null

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
      .statusBarsPadding()
  ) {
    // 1. Top bar: back · title · search
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .padding(top = 8.dp, bottom = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        CircleIconButton(
          icon = SpizarniaIcons.ChevronLeft,
          contentDescription = str.cancelBtn,
          onClick = vm::closeCatalog,
          size = 40.dp
        )
        Text(
          text = if (target == CatalogTarget.SHOPPING) str.catalogAddToListTitle else str.catalogAddToPantryTitle,
          style = MaterialTheme.typography.headlineSmall,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      SpizarniaInputField(
        value = state.catalogQuery,
        onValueChange = vm::setCatalogQuery,
        placeholder = str.catalogSearchHint,
        leadingIcon = SpizarniaIcons.Search,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        textFieldModifier = Modifier.focusRequester(searchFocus),
        modifier = Modifier.fillMaxWidth()
      )
    }

    // 2. Filter strip: promos toggle + store pills with mini logos
    LazyRow(
      modifier = Modifier.fillMaxWidth(),
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      item(key = "filter_promos") {
        CatalogFilterChip(
          label = str.catalogPromosFilter,
          active = state.catalogOnlyPromos,
          leadingIcon = SpizarniaIcons.Flame,
          leadingIconTint = PromoFlame,
          onClick = vm::toggleCatalogOnlyPromos
        )
      }
      item(key = "filter_all_stores") {
        CatalogFilterChip(
          label = str.catalogAllStoresFilter,
          active = state.catalogStoreFilter == null,
          onClick = { vm.setCatalogStoreFilter(null) }
        )
      }
      items(state.stores, key = { "filter_${it.id}" }) { store ->
        CatalogFilterChip(
          label = store.name,
          active = state.catalogStoreFilter == store.id,
          storeId = store.id,
          onClick = {
            vm.setCatalogStoreFilter(if (state.catalogStoreFilter == store.id) null else store.id)
          }
        )
      }
    }

    if (state.catalogSelectedAisle != null) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          modifier = Modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(BgInput)
            .clickable { vm.setCatalogSelectedAisle(null) }
            .padding(start = 8.dp, end = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Icon(
            imageVector = SpizarniaIcons.Close,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(14.dp)
          )
          Text(
            text = state.catalogSelectedAisle.title(lang),
            fontFamily = InterFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            maxLines = 1
          )
        }
      }
    }

    Box(modifier = Modifier.weight(1f)) {
      // Two columns of photo tiles, the way Żabka Jush / Glovo / Bolt Market show a shelf: the
      // picture is what the shopper recognises, so it gets the whole top half of the card.
      LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (isBrowsing) {
          val frequent = state.customProducts
          if (frequent.isNotEmpty()) {
            item(key = "frequent_section", span = { GridItemSpan(maxLineSpan) }) {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionEyebrow(text = str.catalogFrequentSection)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  items(frequent.take(12), key = { it.key }) { variant ->
                    FrequentProductTile(
                      variant = variant,
                      lang = lang,
                      onAdd = { vm.incrementCatalogVariant(variant) }
                    )
                  }
                }
              }
            }
          }

          item(key = "categories_section", span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              SectionEyebrow(text = str.catalogCategoriesSection)
              val aisles = AisleCategory.entries.sortedBy { it.orderIndex }
              aisles.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  row.forEach { aisle ->
                    AisleTile(
                      aisle = aisle,
                      lang = lang,
                      onClick = { vm.setCatalogSelectedAisle(aisle) },
                      modifier = Modifier.weight(1f)
                    )
                  }
                  repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
              }
            }
          }

          item(key = "top_deals_header", span = { GridItemSpan(maxLineSpan) }) {
            SectionEyebrow(text = str.catalogTopDealsSection)
          }
        }

        if (state.catalogResults.isEmpty() && !state.isSearchingCatalog) {
          item(key = "catalog_empty", span = { GridItemSpan(maxLineSpan) }) {
            Text(
              text = str.catalogNoResults,
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
              modifier = Modifier.padding(vertical = 20.dp)
            )
          }
        }

        gridItems(state.catalogResults, key = { it.key }) { variant ->
          CatalogVariantTile(
            variant = variant,
            packCount = state.catalogPackCount(variant),
            currentPacksForNudge = state.catalogPackCount(variant),
            lang = lang,
            onIncrement = { vm.incrementCatalogVariant(variant) },
            onDecrement = { vm.decrementCatalogVariant(variant) },
            onCounterTap = { qtyDialogFor = variant },
            onZoom = { zoomVariant = variant },
            onNudge = { requiredPacks ->
              vm.setCatalogVariantExactQty(
                variant,
                variant.packQty * requiredPacks,
                variant.packUnit
              )
            }
          )
        }
      }

      if (state.isSearchingCatalog) {
        LinearProgressIndicator(
          color = AccentGreen,
          trackColor = BgInput,
          modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(2.dp)
        )
      }
    }

    // 5. Sticky bottom bar, Glovo / Lisek style
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(BgCard)
        .navigationBarsPadding()
    ) {
      HorizontalDivider(thickness = 1.dp, color = LineRegular)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = if (target == CatalogTarget.SHOPPING) {
            str.catalogShoppingFooter(
              state.uncheckedShoppingCount,
              KitchenEngine.formatPln(state.basketEstimate.estimatedTotalPln)
            )
          } else {
            str.catalogPantryFooter(state.pantry.size)
          },
          fontFamily = InterFamily,
          fontSize = 13.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = TextSecondary,
          maxLines = 2,
          modifier = Modifier.weight(1f)
        )
        PrimaryGreenButton(
          text = str.catalogDoneBtn,
          onClick = vm::closeCatalog,
          height = 46.dp
        )
      }
    }
  }

  val zoomTarget = zoomVariant
  if (zoomTarget != null) {
    CatalogPhotoZoomDialog(
      variant = zoomTarget,
      lang = lang,
      onDismiss = { zoomVariant = null },
      onAdd = {
        vm.incrementCatalogVariant(zoomTarget)
        zoomVariant = null
      }
    )
  }

  val dialogVariant = qtyDialogFor
  if (dialogVariant != null) {
    CatalogExactQtySheet(
      variant = dialogVariant,
      initial = state.catalogExactAmount(dialogVariant),
      lang = lang,
      onDismiss = { qtyDialogFor = null },
      onApply = { qty, unit ->
        vm.setCatalogVariantExactQty(dialogVariant, qty, unit)
        qtyDialogFor = null
      }
    )
  }
}

@Composable
private fun CatalogFilterChip(
  label: String,
  active: Boolean,
  onClick: () -> Unit,
  storeId: String? = null,
  leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
  leadingIconTint: androidx.compose.ui.graphics.Color? = null
) {
  Row(
    modifier = Modifier
      .height(36.dp)
      .clip(CircleShape)
      .background(if (active) TextPrimary else BgInput)
      .clickable(onClick = onClick)
      .padding(start = if (storeId != null) 4.dp else 14.dp, end = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    if (storeId != null) {
      StoreLogoTile(
        storeId = storeId,
        storeName = label,
        size = 28.dp,
        padding = 3.dp,
        isCircular = true
      )
    }
    if (leadingIcon != null) {
      Icon(
        imageVector = leadingIcon,
        contentDescription = null,
        tint = leadingIconTint ?: if (active) OnAccentDark else AccentGreen,
        modifier = Modifier.size(16.dp)
      )
    }
    Text(
      text = label,
      fontFamily = InterFamily,
      fontSize = 13.5.sp,
      fontWeight = FontWeight.SemiBold,
      color = if (active) OnAccentDark else TextSecondary,
      maxLines = 1
    )
  }
}

@Composable
private fun AisleTile(
  aisle: AisleCategory,
  lang: AppLanguage,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val accent = aisleAccentColor(aisle)
  Column(
    modifier = modifier
      .height(92.dp)
      .clip(RoundedCornerShape(16.dp))
      .background(BgCard)
      .clickable(onClick = onClick)
      .padding(horizontal = 8.dp, vertical = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
  ) {
    Box(
      modifier = Modifier
        .size(42.dp)
        .clip(RoundedCornerShape(13.dp))
        .background(accent.copy(alpha = 0.14f))
        .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(13.dp)),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = SpizarniaIcons.forAisle(aisle),
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(26.dp)
      )
    }
    Text(
      text = aisle.title(lang),
      fontFamily = InterFamily,
      fontSize = 11.5.sp,
      fontWeight = FontWeight.SemiBold,
      lineHeight = 14.sp,
      color = TextPrimary,
      textAlign = TextAlign.Center,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis
    )
  }
}

@Composable
private fun FrequentProductTile(
  variant: CatalogItemVariant,
  lang: AppLanguage,
  onAdd: () -> Unit
) {
  val visualKey = remember(variant.key) {
    ProductVisuals.resolveKey(variant.ingredientId, variant.namePl, variant.nameUk, variant.aisle)
  }
  Column(
    modifier = Modifier
      .width(96.dp)
      .clip(RoundedCornerShape(16.dp))
      .background(BgCard)
      .clickable(onClick = onAdd)
      .padding(10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    ProductThumb(
      imageUrl = variant.imageUrl,
      visualKey = visualKey,
      aisle = variant.aisle,
      size = 48.dp
    )
    Text(
      text = variant.displayName(lang),
      fontFamily = InterFamily,
      fontSize = 11.5.sp,
      fontWeight = FontWeight.Medium,
      lineHeight = 14.sp,
      color = TextPrimary,
      textAlign = TextAlign.Center,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis
    )
  }
}

/**
 * "Молоко 1 л · Mleko UHT Łaciate 3,2%" is two names for one thing. When the detailed half just
 * repeats the short one, keep only the short, tidy half.
 */
private fun tidyVariantName(name: String): String {
  if (!name.contains(" · ")) return name
  val head = name.substringBefore(" · ").trim()
  val tail = name.substringAfter(" · ").trim()
  if (head.isBlank() || tail.isBlank()) return name
  val headWord = head.substringBefore(' ').lowercase()
  return if (headWord.length >= 3 && tail.lowercase().startsWith(headWord)) head else name
}

/**
 * One shelf tile: photo stage with the promo badge, the shop logo and the `− N +` counter floating
 * over it, then price · name · pack size underneath. Tapping the photo opens it full size, tapping
 * the text opens the exact-quantity sheet.
 */
@Composable
private fun CatalogVariantTile(
  variant: CatalogItemVariant,
  packCount: Int,
  currentPacksForNudge: Int,
  lang: AppLanguage,
  onIncrement: () -> Unit,
  onDecrement: () -> Unit,
  onCounterTap: () -> Unit,
  onZoom: () -> Unit,
  onNudge: (Int) -> Unit
) {
  val str = stringsFor(lang)
  val promo = variant.promo
  val visualKey = remember(variant.key) {
    ProductVisuals.resolveKey(variant.ingredientId, variant.namePl, variant.nameUk, variant.aisle)
  }
  val store = remember(variant.storeId) {
    variant.storeId?.let { id -> SeedCatalog.stores.firstOrNull { it.id == id } }
  }
  val displayName = remember(variant.key, lang) { tidyVariantName(variant.displayName(lang)) }
  val inBasket = packCount > 0

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .background(BgCard)
      .border(
        width = if (inBasket) 1.5.dp else 1.dp,
        color = if (inBasket) AccentGreen else LineRegular,
        shape = RoundedCornerShape(18.dp)
      )
  ) {
    // 1. Photo stage — the half of the tile the shopper actually reads.
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(138.dp)
        .padding(6.dp)
    ) {
      ProductThumb(
        imageUrl = variant.imageUrl,
        visualKey = visualKey,
        aisle = variant.aisle,
        size = 126.dp,
        fillContainer = true,
        modifier = Modifier
          .fillMaxSize()
          .clickable(enabled = variant.imageUrl.isNotBlank(), onClick = onZoom)
      )

      if (promo != null) {
        PromoBadgeChip(
          text = promo.badgeText(lang),
          compact = true,
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(6.dp)
        )
      }

      if (store != null) {
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp)
        ) {
          StoreLogoTile(
            storeId = store.id,
            storeName = store.name,
            size = 24.dp,
            padding = 2.dp,
            isCircular = true
          )
        }
      }

      DeliveryTileCounter(
        count = packCount,
        onIncrement = onIncrement,
        onDecrement = onDecrement,
        onCountTap = onCounterTap,
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(4.dp)
      )
    }

    // 2. Price · name · pack size
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onCounterTap)
        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp, top = 2.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
      Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
      ) {
        if (promo != null && promo.hasPrice) {
          Text(
            text = KitchenEngine.formatPln(promo.promoPrice),
            fontFamily = ManropeFamily,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextPrimary,
            maxLines = 1
          )
          if (!promo.isMultiBuy && promo.regularPrice > promo.promoPrice) {
            Text(
              text = KitchenEngine.formatPln(promo.regularPrice),
              fontFamily = InterFamily,
              fontSize = 11.5.sp,
              color = TextTertiary,
              textDecoration = TextDecoration.LineThrough,
              maxLines = 1
            )
          }
        } else if (promo != null) {
          // A leaflet deal with no printed price: say what the badge says, never invent a number.
          Text(
            text = promo.badgeText(lang).ifBlank { str.priceInLeaflet },
            fontFamily = InterFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = SoftGreenText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        } else if (variant.estimatedPricePln > 0.0) {
          Text(
            text = "~${KitchenEngine.formatPln(variant.estimatedPricePln)}",
            fontFamily = ManropeFamily,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            maxLines = 1
          )
        } else {
          Text(
            text = str.noPromoTag,
            fontFamily = InterFamily,
            fontSize = 12.sp,
            color = TextTertiary,
            maxLines = 1
          )
        }
      }

      Text(
        text = displayName,
        fontFamily = InterFamily,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 16.5.sp,
        color = TextPrimary,
        maxLines = 2,
        minLines = 2,
        overflow = TextOverflow.Ellipsis
      )

      val packLabel = KitchenEngine.formatQty(variant.packQty, variant.packUnit, lang)
      val originLabel = when {
        store != null -> store.name
        variant.brand.isNotBlank() -> variant.brand
        variant.sourceKind == CatalogSourceKind.USER_CUSTOM -> str.ownEntrySubtitle
        variant.sourceKind == CatalogSourceKind.CANONICAL_GENERIC ->
          if (lang == AppLanguage.PL) "Auto-promocja" else "Авто-акція"
        else -> ""
      }
      Text(
        text = listOf(packLabel, originLabel).filter { it.isNotBlank() }.joinToString(" · "),
        fontFamily = InterFamily,
        fontSize = 11.5.sp,
        color = TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )

      if (promo != null) PromoTermsLines(promo, lang, fontSize = 11.5.sp)

      if (promo?.loyaltyCard?.isNotBlank() == true) {
        Text(
          text = str.onlyWithCard(promo.loyaltyCard),
          fontFamily = InterFamily,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
          color = SoftGreenText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      // "Add one more and the till honours the deal" — the whole reason multi-buys get missed.
      val minBuy = promo?.minBuyQty ?: 0
      if (promo?.isMultiBuy == true && currentPacksForNudge in 1 until minBuy) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier
            .clip(CircleShape)
            .background(SoftGreenBg)
            .clickable { onNudge(minBuy) }
            .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
          Icon(
            imageVector = SpizarniaIcons.Sparkle,
            contentDescription = null,
            tint = SoftGreenText,
            modifier = Modifier.size(11.dp)
          )
          Text(
            text = str.catalogMinBuyNudge(minBuy),
            fontFamily = InterFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = SoftGreenText,
            maxLines = 1
          )
        }
      }
    }
  }
}

/** The counter that floats over the photo: a green `+` button, or a `− N +` pill once in the basket. */
@Composable
private fun DeliveryTileCounter(
  count: Int,
  onIncrement: () -> Unit,
  onDecrement: () -> Unit,
  onCountTap: () -> Unit,
  modifier: Modifier = Modifier
) {
  val corner = RoundedCornerShape(12.dp)
  if (count <= 0) {
    Box(
      modifier = modifier
        .size(36.dp)
        // A white product photo behind it would swallow a flat button.
        .shadow(6.dp, corner)
        .clip(corner)
        .background(AccentGreen)
        .border(1.dp, OnAccentDark.copy(alpha = 0.12f), corner)
        .clickable(onClick = onIncrement),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = SpizarniaIcons.Plus,
        contentDescription = null,
        tint = OnAccentDark,
        modifier = Modifier.size(18.dp)
      )
    }
    return
  }
  Row(
    modifier = modifier
      .height(36.dp)
      .shadow(6.dp, corner)
      .clip(corner)
      .background(BgCard.copy(alpha = 0.96f))
      .border(1.5.dp, AccentGreen, corner),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(
      modifier = Modifier
        .fillMaxHeight()
        .width(30.dp)
        .clickable(onClick = onDecrement),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = SpizarniaIcons.Minus,
        contentDescription = null,
        tint = AccentGreen,
        modifier = Modifier.size(15.dp)
      )
    }
    Box(
      modifier = Modifier
        .fillMaxHeight()
        .widthIn(min = 22.dp)
        .clickable(onClick = onCountTap),
      contentAlignment = Alignment.Center
    ) {
      Text(
        text = count.toString(),
        fontFamily = ManropeFamily,
        fontSize = 14.5.sp,
        fontWeight = FontWeight.ExtraBold,
        color = TextPrimary
      )
    }
    Box(
      modifier = Modifier
        .fillMaxHeight()
        .width(30.dp)
        .clickable(onClick = onIncrement),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = SpizarniaIcons.Plus,
        contentDescription = null,
        tint = AccentGreen,
        modifier = Modifier.size(15.dp)
      )
    }
  }
}

/** The leaflet cut-out full size, so a blurry 60 px thumbnail is never the only look at a deal. */
@Composable
private fun CatalogPhotoZoomDialog(
  variant: CatalogItemVariant,
  lang: AppLanguage,
  onDismiss: () -> Unit,
  onAdd: () -> Unit
) {
  val store = remember(variant.storeId) {
    variant.storeId?.let { id -> SeedCatalog.stores.firstOrNull { it.id == id } }
  }
  val promo = variant.promo
  val addLabel = if (lang == AppLanguage.PL) "Dodaj" else "Додати"
  val closeLabel = if (lang == AppLanguage.PL) "Zamknij" else "Закрити"

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = BgCard,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = {
      Text(
        text = variant.displayName(lang),
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(PureWhite)
        ) {
          AsyncNetworkImage(
            url = variant.imageUrl,
            contentDescription = variant.displayName(lang),
            contentScale = ContentScale.Fit,
            backgroundColor = PureWhite,
            modifier = Modifier
              .fillMaxSize()
              .padding(10.dp)
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          if (store != null) {
            StoreLogoTile(
              storeId = store.id,
              storeName = store.name,
              size = 26.dp,
              padding = 3.dp,
              isCircular = true
            )
            Text(
              text = store.name,
              fontFamily = InterFamily,
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = TextPrimary,
              maxLines = 1
            )
          }
          if (promo != null) {
            PromoBadgeChip(text = promo.badgeText(lang), compact = true)
          }
        }

        val price = when {
          promo != null && promo.hasPrice -> KitchenEngine.formatPln(promo.promoPrice)
          variant.estimatedPricePln > 0.0 -> "~${KitchenEngine.formatPln(variant.estimatedPricePln)}"
          else -> stringsFor(lang).priceInLeaflet
        }
        Text(
          text = "$price · ${KitchenEngine.formatQty(variant.packQty, variant.packUnit, lang)}",
          fontFamily = ManropeFamily,
          fontSize = 16.sp,
          fontWeight = FontWeight.ExtraBold,
          color = TextPrimary
        )
      }
    },
    confirmButton = {
      PrimaryGreenButton(text = addLabel, onClick = onAdd, height = 44.dp)
    },
    dismissButton = {
      SecondaryGrayButton(text = closeLabel, onClick = onDismiss, height = 44.dp)
    }
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogExactQtySheet(
  variant: CatalogItemVariant,
  initial: Pair<Double, UnitCode>?,
  lang: AppLanguage,
  onDismiss: () -> Unit,
  onApply: (Double, UnitCode) -> Unit
) {
  val str = stringsFor(lang)
  var unit by remember { mutableStateOf(initial?.second ?: variant.packUnit) }
  var qtyText by remember {
    val start = initial?.first ?: variant.packQty
    mutableStateOf(if (start % 1.0 == 0.0) start.toInt().toString() else start.toString())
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
        .padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Text(
        text = str.catalogExactQtyTitle,
        style = MaterialTheme.typography.titleLarge,
        color = TextPrimary
      )
      Text(
        text = variant.displayName(lang),
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )

      SpizarniaInputField(
        value = qtyText,
        onValueChange = { qtyText = it },
        placeholder = str.qtyLabel,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        trailingClear = false,
        modifier = Modifier.fillMaxWidth()
      )

      UnitPickerRow(selected = unit, lang = lang, onSelect = { unit = it })

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        SecondaryGrayButton(
          text = str.cancelBtn,
          onClick = onDismiss,
          modifier = Modifier.weight(1f)
        )
        PrimaryGreenButton(
          text = str.saveProductBtn,
          onClick = { onApply(qtyText.replace(',', '.').toDoubleOrNull() ?: variant.packQty, unit) },
          modifier = Modifier.weight(1.4f)
        )
      }
    }
  }
}

/** The six units a shopper actually writes on a list: г · кг · мл · л · шт · уп. */
@Composable
fun UnitPickerRow(
  selected: UnitCode,
  lang: AppLanguage,
  onSelect: (UnitCode) -> Unit,
  modifier: Modifier = Modifier
) {
  val units = listOf(
    UnitCode.GRAM,
    UnitCode.KILOGRAM,
    UnitCode.MILLILITER,
    UnitCode.LITER,
    UnitCode.PCS,
    UnitCode.PACK
  )
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    units.forEach { u ->
      val active = u == selected
      Box(
        modifier = Modifier
          .weight(1f)
          .height(40.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(if (active) TextPrimary else BgInput)
          .clickable { onSelect(u) },
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = u.label(lang),
          fontFamily = InterFamily,
          fontSize = 12.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = if (active) OnAccentDark else TextSecondary,
          maxLines = 1
        )
      }
    }
  }
}

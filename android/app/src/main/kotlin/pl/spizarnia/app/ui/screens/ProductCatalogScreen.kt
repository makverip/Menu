package pl.spizarnia.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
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
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.promoSubtitle
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

/**
 * Full-screen grocery-delivery catalog: search the bundled 155k-product Polish extract, browse by
 * department, and add packs with "+" without ever leaving the screen. Tapping a tile opens it large
 * with the exact quantity.
 */
@Composable
fun ProductCatalogScreen(
  state: KitchenUiState,
  vm: KitchenViewModel,
  showFooter: Boolean = true
) {
  val lang = state.language
  val str = stringsFor(lang)
  val target = state.activeCatalogTarget ?: return
  val aisle = state.catalogSelectedAisle

  var openedVariant by remember { mutableStateOf<CatalogItemVariant?>(null) }
  val searchFocus = remember { FocusRequester() }
  // Opened with a query already typed (from the pantry search): show the tiles first and keep the
  // keyboard down, so the "+" on the result is right there instead of under the keyboard.
  LaunchedEffect(target) {
    if (state.catalogQuery.isBlank()) runCatching { searchFocus.requestFocus() }
  }

  val isBrowsing = state.catalogQuery.isBlank() &&
    aisle == null &&
    !state.catalogOnlyPromos &&
    state.catalogStoreFilter == null

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary)
      .statusBarsPadding()
      .imePadding()
  ) {
    SubScreenHeader(
      title = if (target == CatalogTarget.SHOPPING) str.catalogAddToListTitle else str.catalogAddToPantryTitle,
      backDescription = str.backBtn,
      onBack = vm::closeCatalog
    )
    SpizarniaInputField(
      value = state.catalogQuery,
      onValueChange = vm::setCatalogQuery,
      placeholder = str.catalogSearchHint,
      leadingIcon = SpizarniaIcons.Search,
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
      textFieldModifier = Modifier.focusRequester(searchFocus),
      modifier = Modifier.fillMaxWidth().padding(horizontal = Dims.Screen)
    )

    LazyRow(
      modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
      contentPadding = PaddingValues(horizontal = Dims.Screen),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      if (aisle != null) {
        item(key = "filter_aisle") {
          AppChip(
            label = aisle.title(lang),
            selected = true,
            trailingIcon = SpizarniaIcons.Close,
            onClick = { vm.setCatalogSelectedAisle(null) }
          )
        }
      }
      item(key = "filter_promos") {
        AppChip(
          label = str.catalogPromosFilter,
          selected = state.catalogOnlyPromos,
          onClick = vm::toggleCatalogOnlyPromos
        )
      }
      items(state.promoShops, key = { "filter_${it.id}" }) { store ->
        val active = state.catalogStoreFilter == store.id
        AppChip(
          label = store.name,
          selected = active,
          storeId = store.id,
          onClick = { vm.setCatalogStoreFilter(if (active) null else store.id) }
        )
      }
    }

    Box(modifier = Modifier.weight(1f)) {
      // Two columns of photo tiles, the way Żabka Jush / Glovo / Bolt Market show a shelf: the
      // picture is what the shopper recognises, so it gets the whole top half of the card.
      LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Dims.Screen, end = Dims.Screen, top = 4.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        if (isBrowsing) {
          val frequent = state.customProducts
          if (frequent.isNotEmpty()) {
            item(key = "frequent_header", span = { GridItemSpan(maxLineSpan) }) {
              SectionEyebrow(text = str.catalogFrequentSection)
            }
            item(key = "frequent_section", span = { GridItemSpan(maxLineSpan) }) {
              LazyRow(
                modifier = Modifier.edgeToEdge(),
                contentPadding = PaddingValues(horizontal = Dims.Screen),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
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

          item(key = "categories_header", span = { GridItemSpan(maxLineSpan) }) {
            SectionEyebrow(text = str.catalogCategoriesSection, modifier = Modifier.padding(top = 8.dp))
          }
          gridItems(AisleCategory.entries.sortedBy { it.orderIndex }, key = { "aisle_${it.id}" }) { a ->
            AisleTile(aisle = a, lang = lang, onClick = { vm.setCatalogSelectedAisle(a) })
          }

          item(key = "top_deals_header", span = { GridItemSpan(maxLineSpan) }) {
            SectionEyebrow(text = str.catalogTopDealsSection, modifier = Modifier.padding(top = 8.dp))
          }
        }

        if (state.catalogResults.isEmpty() && !state.isSearchingCatalog) {
          item(key = "catalog_empty", span = { GridItemSpan(maxLineSpan) }) {
            // Without the filters the search always offers at least the typed name as an own entry.
            EmptyStateCard(
              title = str.catalogNoResults,
              body = if (aisle != null) str.catalogNoResultsIn(aisle.title(lang)) else str.catalogTryOtherWord,
              actionText = str.catalogSearchEverywhereBtn,
              actionIcon = SpizarniaIcons.Search,
              onAction = vm::searchCatalogEverywhere
            )
          }
        }

        gridItems(state.catalogResults, key = { it.key }) { variant ->
          CatalogVariantTile(
            variant = variant,
            packCount = state.catalogPackCount(variant),
            lang = lang,
            onAdd = { vm.incrementCatalogVariant(variant) },
            onOpen = { openedVariant = variant }
          )
        }
      }

      if (state.isSearchingCatalog) {
        LinearProgressIndicator(
          color = TextPrimary,
          trackColor = BgInput,
          modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(2.dp)
        )
      }
    }

    if (showFooter) BottomActionBar {
      Text(
        text = if (target == CatalogTarget.SHOPPING) {
          str.catalogShoppingFooter(
            state.uncheckedShoppingCount,
            KitchenEngine.formatPln(state.shoppingTotalPln)
          )
        } else {
          str.catalogPantryFooter(state.pantry.size)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        maxLines = 2,
        modifier = Modifier.weight(1f)
      )
      PrimaryGreenButton(text = str.catalogDoneBtn, onClick = vm::closeCatalog)
    }
  }

  openedVariant?.let { variant ->
    val current = state.catalogExactAmount(variant)
    val minBuy = variant.promo?.takeIf { it.isMultiBuy }?.minBuyQty ?: 0
    QuantitySheet(
      title = variant.displayName(lang),
      note = variantPrice(variant, lang).let { listOf(it.headline) + it.terms + variantMeta(variant, lang) }
        .filter { it.isNotBlank() }
        .joinToString(" · "),
      photoUrl = variant.imageUrl,
      initialQty = current?.first ?: variant.packQty,
      initialUnit = current?.second ?: variant.packUnit,
      step = { unit -> if (unit == variant.packUnit) variant.packQty else unit.smartStep },
      lang = lang,
      onDismiss = { openedVariant = null },
      onSave = { qty, unit ->
        vm.setCatalogVariantExactQty(variant, qty, unit)
        openedVariant = null
      },
      onDelete = current?.let {
        {
          vm.deleteCatalogVariantWithUndo(variant)
          openedVariant = null
        }
      },
      // "Add one more and the till honours the deal": the whole reason multi-buys get missed.
      extra = if (minBuy > 1 && state.catalogPackCount(variant) < minBuy) {
        {
          SecondaryGrayButton(
            text = str.catalogMinBuyNudge(minBuy),
            onClick = {
              vm.setCatalogVariantExactQty(variant, variant.packQty * minBuy, variant.packUnit)
              openedVariant = null
            },
            modifier = Modifier.fillMaxWidth()
          )
        }
      } else null
    )
  }
}

/** Department: icon and its whole name side by side, two in a row, so no name is cut. */
@Composable
private fun AisleTile(aisle: AisleCategory, lang: AppLanguage, onClick: () -> Unit) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(64.dp)
      .clip(AppShapes.Control)
      .background(BgCard)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(
      imageVector = SpizarniaIcons.forAisle(aisle),
      contentDescription = null,
      tint = TextPrimary,
      modifier = Modifier.size(24.dp)
    )
    Text(
      text = aisle.title(lang),
      fontFamily = InterFamily,
      fontSize = 14.sp,
      lineHeight = 18.sp,
      fontWeight = FontWeight.SemiBold,
      color = TextPrimary,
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
      .width(100.dp)
      .clip(AppShapes.Control)
      .background(BgCard)
      .clickable(role = Role.Button, onClick = onAdd)
      .padding(8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    ProductThumb(
      imageUrl = variant.imageUrl,
      visualKey = visualKey,
      aisle = variant.aisle,
      size = 56.dp
    )
    Text(
      text = variant.displayName(lang),
      fontFamily = InterFamily,
      fontSize = 12.sp,
      fontWeight = FontWeight.Medium,
      lineHeight = 16.sp,
      color = TextPrimary,
      textAlign = TextAlign.Center,
      minLines = 2,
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

/** "4,99 zł", "~4,99 zł" when it is only an estimate, or nothing at all. Never an invented number. */
private fun variantPrice(variant: CatalogItemVariant, lang: AppLanguage): PromoPriceText =
  variant.promo?.let { promoPriceText(it, lang) } ?: PromoPriceText(
    headline = if (variant.estimatedPricePln > 0.0) "~${KitchenEngine.formatPln(variant.estimatedPricePln)}" else "",
    oldPrice = "",
    badge = "",
    terms = emptyList()
  )

/** "1 l · Łaciate". The shop is not repeated here: its logo is on the tile. */
private fun variantMeta(variant: CatalogItemVariant, lang: AppLanguage): String {
  val str = stringsFor(lang)
  val origin = when {
    variant.brand.isNotBlank() -> variant.brand
    variant.sourceKind == CatalogSourceKind.USER_CUSTOM -> str.ownEntrySubtitle
    variant.sourceKind == CatalogSourceKind.CANONICAL_GENERIC -> str.anyBrandLabel
    else -> ""
  }
  return listOf(KitchenEngine.formatQty(variant.packQty, variant.packUnit, lang), origin)
    .filter { it.isNotBlank() }
    .joinToString(" · ")
}

@Composable
private fun CatalogVariantTile(
  variant: CatalogItemVariant,
  packCount: Int,
  lang: AppLanguage,
  onAdd: () -> Unit,
  onOpen: () -> Unit
) {
  val str = stringsFor(lang)
  val promo = variant.promo
  val visualKey = remember(variant.key) {
    ProductVisuals.resolveKey(variant.ingredientId, variant.namePl, variant.nameUk, variant.aisle)
  }
  val store = remember(variant.storeId) {
    variant.storeId?.let { id -> SeedCatalog.stores.firstOrNull { it.id == id } }
  }
  val name = remember(variant.key, lang) { tidyVariantName(variant.displayName(lang)) }
  val minBuy = promo?.takeIf { it.isMultiBuy }?.minBuyQty ?: 0
  val price = remember(variant, lang) { variantPrice(variant, lang) }

  ProductTile(
    name = name,
    meta = variantMeta(variant, lang),
    note = when {
      packCount in 1 until minBuy -> str.catalogMinBuyNudge(minBuy)
      promo != null -> if (promo.needsLoyaltyCard) str.onlyWithCard(promo.loyaltyCard) else promoSubtitle(promo, lang)
      else -> ""
    },
    price = price.headline,
    oldPrice = price.oldPrice,
    badge = price.badge,
    terms = price.terms,
    imageUrl = variant.imageUrl,
    visualKey = visualKey,
    aisle = variant.aisle,
    storeId = store?.id,
    storeName = store?.name.orEmpty(),
    inBasket = packCount > 0,
    onClick = onOpen
  ) {
    AddToBasketButton(
      count = packCount,
      contentDescription = str.incrementQtyContentDesc(name),
      onClick = onAdd
    )
  }
}

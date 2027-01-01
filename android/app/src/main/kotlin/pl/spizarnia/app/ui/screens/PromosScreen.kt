package pl.spizarnia.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import pl.spizarnia.app.data.offersReadDay
import pl.spizarnia.app.data.GroceryClassifier
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.domain.RecipeVariants
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.OfferPictures
import pl.spizarnia.app.model.StoreFeedStatus
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.PromoWithUsage
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.promoSmallPrint
import pl.spizarnia.app.ui.i18n.promoSubtitle
import pl.spizarnia.app.ui.i18n.promoTerms
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

@Composable
fun PromosScreen(
  state: KitchenUiState,
  vm: KitchenViewModel
) {
  val lang = state.language
  val str = stringsFor(lang)

  var search by rememberSaveable { mutableStateOf("") }
  val visiblePromos = remember(state.sortedStorePromos, search, lang) {
    val q = GroceryClassifier.normalize(search.trim())
    if (q.isEmpty()) {
      state.sortedStorePromos
    } else {
      state.sortedStorePromos.filter { entry ->
        (entry.variants + entry.promo).any { promo ->
          setOf(promo.productTitlePl, promo.productTitleUk, promo.productTitle(lang)).any { GroceryClassifier.normalize(it).contains(q) }
        }
      }
    }
  }
  val rows = remember(visiblePromos) { visiblePromos.chunked(2) }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary),
    contentPadding = PaddingValues(
      start = Dims.Screen,
      end = Dims.Screen,
      top = 16.dp,
      bottom = Dims.TabBottom
    ),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item(key = "promos_header") {
      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = str.promosTitle,
            style = MaterialTheme.typography.headlineLarge,
            color = TextPrimary
          )
          Text(
            text = str.promosSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
          )
        }
        Box(modifier = Modifier.size(Dims.ButtonSmall), contentAlignment = Alignment.Center) {
          if (state.isSyncingPromos) {
            CircularProgressIndicator(color = TextPrimary, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
          } else {
            CircleIconButton(
              icon = SpizarniaIcons.Refresh,
              contentDescription = str.refreshLivePromosBtn,
              onClick = vm::refreshLivePromosExplicit
            )
          }
        }
      }
    }

    item(key = "promos_store_tabs") {
      StorePickerRow(stores = state.promoShops, selectedId = state.shownPromoStoreId, onSelect = vm::showPromosOf)
    }

    item(key = "promos_search") {
      SpizarniaInputField(
        value = search,
        onValueChange = { search = it },
        placeholder = str.promoSearchHint,
        leadingIcon = SpizarniaIcons.Search,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
      )
    }

    if (state.shownStorePromos.isEmpty()) {
      item(key = "promos_none") { NoOffers(state, vm) }
    } else if (visiblePromos.isEmpty() && search.isNotBlank()) {
      item(key = "promos_empty") {
        EmptyStateCard(
          title = str.noPromosFound,
          actionText = str.clearSearchBtn,
          onAction = { search = "" }
        )
      }
    }

    items(rows, key = { pair -> pair.joinToString("_") { it.promo.id } }) { pair ->
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        pair.forEach { entry ->
          PromoTile(
            entry = entry,
            lang = lang,
            onOpen = { vm.setPromoForDishes(entry) },
            onToggle = { vm.togglePromoInShopping(entry.promo) },
            modifier = Modifier.weight(1f)
          )
        }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
      }
    }

    item(key = "promos_source_caption") {
      Text(
        text = listOf(
          str.chainsSourceLabel,
          offersReadDay(state.promoStores[state.shownPromoStoreId]?.readAt.orEmpty()).let { if (it.isEmpty()) "" else str.offersReadOn(it) }
        ).filter { it.isNotEmpty() }.joinToString(" · "),
        style = MaterialTheme.typography.labelMedium,
        color = TextTertiary
      )
    }
  }

  state.promoForDishesSheet?.let { opened ->
    // The card as it is now: the offers may have been refreshed since it was opened.
    val entry = state.sortedStorePromos.firstOrNull { it.promo.id == opened.promo.id } ?: opened
    PromoSheet(entry = entry, state = state, vm = vm, onDismiss = { vm.setPromoForDishes(null) })
  }
}

/** Why the chosen shop shows nothing: what the server said about its chain, else that nothing is stored. */
@Composable
private fun NoOffers(state: KitchenUiState, vm: KitchenViewModel) {
  val str = stringsFor(state.language)
  val store = state.shownPromoStore
  val feed = state.promoStores[store.id]
  val uriHandler = LocalUriHandler.current
  when (feed?.status) {
    StoreFeedStatus.OFF -> EmptyStateCard(title = str.pickAnotherStore)
    StoreFeedStatus.EMPTY -> EmptyStateCard(title = str.storeHasNoLeaflet(store.name))
    StoreFeedStatus.UNAVAILABLE -> EmptyStateCard(
      title = str.storeOffersUnavailable(store.name),
      actionText = str.openStorePageBtn.takeIf { feed.leafletUrl.isNotBlank() },
      onAction = { runCatching { uriHandler.openUri(feed.leafletUrl) } }
    )
    StoreFeedStatus.OK, null -> if (!state.isSyncingPromos) {
      EmptyStateCard(
        title = str.noCurrentPromos,
        actionText = str.refreshLivePromosBtn,
        onAction = vm::refreshLivePromosExplicit
      )
    }
  }
}

/**
 * The shop aisle of a promo, or null when it is not one of the catalog's products. Its icon stands in when
 * the server has no picture of the package: a photo of some other product of that kind would pass for the
 * one on offer.
 */
@Composable
private fun rememberPromoAisle(promo: StorePromo): AisleCategory? = remember(promo.id) {
  SeedCatalog.ingredient(promo.ingredientId)?.aisle
}

@Composable
private fun PromoTile(
  entry: PromoWithUsage,
  lang: AppLanguage,
  onOpen: () -> Unit,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier
) {
  val promo = entry.promo
  val isBox = entry.variants.size > 1
  val str = stringsFor(lang)
  val aisle = rememberPromoAisle(promo)
  val title = promo.productTitle(lang)
  val price = remember(entry, lang) { promoPriceText(promo, lang, entry.fromPrice) }

  ProductTile(
    name = title,
    meta = if (isBox) listOf(str.productsInPromo(entry.variants.size), promoSubtitle(promo, lang)).filter { it.isNotBlank() }.joinToString(" · ")
    else promoSubtitle(promo, lang),
    // Leaflet small print the shopper needs at the shelf: loyalty card and daily limit.
    note = promoSmallPrint(promo, str),
    price = price.headline,
    oldPrice = price.oldPrice,
    badge = price.badge,
    terms = price.terms,
    imageUrl = promo.imageUrl,
    visualKey = "",
    aisle = aisle,
    inBasket = entry.isInShoppingList,
    onClick = onOpen,
    modifier = modifier
  ) {
    SquareIconButton(
      icon = when {
        entry.isInShoppingList -> SpizarniaIcons.Check
        isBox -> SpizarniaIcons.ChevronRight
        else -> SpizarniaIcons.Plus
      },
      contentDescription = when {
        isBox -> str.promoContentsTitle(entry.variants.size)
        entry.isInShoppingList -> str.removeIngredientFromListContentDesc(title)
        else -> str.addIngredientToListContentDesc(title)
      },
      // Which of the box's products to buy is chosen inside it.
      onClick = if (isBox) onOpen else onToggle
    )
  }
}

/** One promotion: the product's picture, what the price takes, what is in it, then what to cook from it. */
@Composable
private fun PromoSheet(
  entry: PromoWithUsage,
  state: KitchenUiState,
  vm: KitchenViewModel,
  onDismiss: () -> Unit
) {
  val lang = state.language
  val str = stringsFor(lang)
  val promo = entry.promo
  val isBox = entry.variants.size > 1
  // Products outside the recipe catalog (blank ingredientId) aren't linked to any dish.
  val ingredientIds = remember(entry.variants) { entry.variants.mapNotNullTo(HashSet()) { it.ingredientId.ifBlank { null } } }
  val dishes = remember(ingredientIds, state.evaluations) {
    if (ingredientIds.isEmpty()) emptyList()
    else RecipeVariants.onePerDish(state.evaluations.filter { ev -> ev.recipe.ingredients.any { it.ingredientId in ingredientIds } })
  }
  val pickedPromoIds = state.shoppingList.filter { !it.isChecked && it.isStoreLocked }.mapNotNullTo(HashSet()) { it.attachedPromoId }
  val aisle = rememberPromoAisle(promo)

  AppSheet(
    onDismiss = onDismiss,
    title = promo.productTitle(lang),
    subtitle = promoSubtitle(promo, lang),
    scrollable = false,
    // A box has a button for each of its products instead.
    footer = if (isBox) null else ({
      if (entry.isInShoppingList) {
        SecondaryGrayButton(
          text = str.removeFromListBtn,
          onClick = {
            vm.togglePromoInShopping(promo)
            onDismiss()
          },
          modifier = Modifier.weight(1f)
        )
      } else {
        PrimaryGreenButton(
          text = str.toListBtn,
          leadingIcon = SpizarniaIcons.Plus,
          onClick = {
            vm.togglePromoInShopping(promo)
            onDismiss()
          },
          modifier = Modifier.weight(1f)
        )
      }
    })
  ) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      item(key = "promo_photo") {
        // A piece of a leaflet brings its own ground, a package stands on a white one.
        val isLeafletPhoto = OfferPictures.isLeafletPhoto(promo.imageUrl)
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(if (isLeafletPhoto) 280.dp else 200.dp)
            .clip(AppShapes.Control)
            .background(if (isLeafletPhoto) Color.Transparent else PureWhite)
        ) {
          ProductThumb(
            imageUrl = promo.imageUrl,
            visualKey = "",
            aisle = aisle,
            size = 112.dp,
            fillContainer = true,
            modifier = Modifier.fillMaxSize().padding(if (isLeafletPhoto) 0.dp else 8.dp)
          )
        }
      }
      item(key = "promo_terms") { PromoOfferSummary(promo, lang, entry.fromPrice) }
      if (promo.leafletUrl.isNotBlank()) {
        item(key = "promo_leaflet") { ShowInLeafletButton(promo, lang) }
      }
      if (isBox) {
        item(key = "promo_contents_header") {
          SectionEyebrow(text = str.promoContentsTitle(entry.variants.size), modifier = Modifier.padding(top = 4.dp))
        }
        items(entry.variants, key = { "variant_${it.id}" }) { variant ->
          PromoVariantRow(
            variant = variant,
            isPicked = variant.id in pickedPromoIds,
            lang = lang,
            onToggle = { vm.togglePromoVariant(variant) }
          )
        }
      }
      if (dishes.isNotEmpty()) {
        item(key = "promo_dishes_header") {
          SectionEyebrow(
            text = if (ingredientIds.size > 1) str.dishesWithThesePromosTitle else str.promoDishesTitle,
            modifier = Modifier.padding(top = 4.dp)
          )
        }
        items(dishes, key = { it.recipe.id }) { ev ->
          CompactRecipeRowCard(eval = ev, lang = lang, onClick = { vm.openRecipe(ev.recipe) })
        }
      }
    }
  }
}

/** One product of a leaflet box: its name, its price when the leaflet prints one, and a button of its own. */
@Composable
private fun PromoVariantRow(
  variant: StorePromo,
  isPicked: Boolean,
  lang: AppLanguage,
  onToggle: () -> Unit
) {
  val str = stringsFor(lang)
  val title = variant.productTitle(lang)
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(text = title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
      val price = variant.promoPrice.takeIf { variant.hasPrice }?.let { KitchenEngine.formatPln(it) }
      val kind = variant.badgeText(lang).takeIf { !variant.isPromotion }
      val lowest = variant.lowestPrice30.takeIf { it > 0.0 }?.let { str.lowestPrice30Line(KitchenEngine.formatPln(it)) }
      Text(
        text = (listOfNotNull(price, kind) + promoTerms(variant, str) + listOfNotNull(lowest)).joinToString(" · "),
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary
      )
    }
    SquareIconButton(
      icon = if (isPicked) SpizarniaIcons.Check else SpizarniaIcons.Plus,
      contentDescription = if (isPicked) str.removeIngredientFromListContentDesc(title) else str.addIngredientToListContentDesc(title),
      onClick = onToggle
    )
  }
}

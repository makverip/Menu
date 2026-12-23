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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import pl.spizarnia.app.data.GroceryClassifier
import pl.spizarnia.app.data.ProductVisuals
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.PromoWithUsage
import pl.spizarnia.app.ui.components.*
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
  val visiblePromos = remember(state.sortedStorePromos, search) {
    val q = GroceryClassifier.normalize(search.trim())
    if (q.isEmpty()) {
      state.sortedStorePromos
    } else {
      state.sortedStorePromos.filter { entry ->
        GroceryClassifier.normalize(entry.promo.productTitlePl).contains(q) ||
          GroceryClassifier.normalize(entry.promo.productTitleUk).contains(q)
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
      StorePickerRow(stores = state.stores, selectedId = state.selectedStoreId, onSelect = vm::selectStore)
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

    if (visiblePromos.isEmpty() && search.isNotBlank()) {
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
            onOpen = { vm.setPromoForDishes(entry.promo) },
            onToggle = { vm.togglePromoInShopping(entry.promo) },
            modifier = Modifier.weight(1f)
          )
        }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
      }
    }

    item(key = "promos_source_caption") {
      Text(
        text = str.liveBlixSourceLabel,
        style = MaterialTheme.typography.labelMedium,
        color = TextTertiary
      )
    }
  }

  state.promoForDishesSheet?.let { promo ->
    PromoSheet(promo = promo, state = state, vm = vm, onDismiss = { vm.setPromoForDishes(null) })
  }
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
  val str = stringsFor(lang)
  val aisle = remember(promo.ingredientId) {
    SeedCatalog.ingredient(promo.ingredientId)?.aisle ?: AisleCategory.PANTRY_SPICES
  }
  val visualKey = remember(promo.id) {
    ProductVisuals.resolveKey(promo.ingredientId.ifBlank { null }, promo.productTitlePl, promo.productTitleUk, aisle)
  }
  val title = promo.productTitle(lang)

  ProductTile(
    name = title,
    meta = promo.validLabel,
    // Leaflet small print the shopper needs at the shelf: loyalty card, otherwise the daily limit.
    note = promo.loyaltyCard.ifBlank { promo.limitLabel },
    price = if (promo.hasPrice) KitchenEngine.formatPln(promo.promoPrice) else str.priceInLeaflet,
    oldPrice = if (promo.hasPrice && promo.regularPrice > promo.promoPrice) KitchenEngine.formatPln(promo.regularPrice) else "",
    badge = promo.badgeText(lang),
    imageUrl = promo.imageUrl,
    visualKey = visualKey,
    aisle = aisle,
    inBasket = entry.isInShoppingList,
    onClick = onOpen,
    modifier = modifier
  ) {
    SquareIconButton(
      icon = if (entry.isInShoppingList) SpizarniaIcons.Check else SpizarniaIcons.Plus,
      contentDescription = if (entry.isInShoppingList) str.removeIngredientFromListContentDesc(title)
      else str.addIngredientToListContentDesc(title),
      onClick = onToggle
    )
  }
}

/** One promotion: what and how much at the top, the leaflet picture, then what to cook from it. */
@Composable
private fun PromoSheet(
  promo: StorePromo,
  state: KitchenUiState,
  vm: KitchenViewModel,
  onDismiss: () -> Unit
) {
  val lang = state.language
  val str = stringsFor(lang)
  val inList = state.sortedStorePromos.any { it.promo.id == promo.id && it.isInShoppingList }

  val dishes = remember(promo.ingredientId, state.evaluations) {
    // Products outside the recipe catalog (blank ingredientId) aren't linked to any dish.
    if (promo.ingredientId.isBlank()) emptyList()
    else state.evaluations.filter { ev -> ev.recipe.ingredients.any { it.ingredientId == promo.ingredientId } }
  }
  val facts = listOf(
    if (promo.hasPrice) KitchenEngine.formatPln(promo.promoPrice) else str.priceInLeaflet,
    promo.badgeText(lang),
    promo.validLabel
  )

  AppSheet(
    onDismiss = onDismiss,
    title = promo.productTitle(lang),
    subtitle = facts.filter { it.isNotBlank() }.joinToString(" · "),
    scrollable = false,
    footer = {
      if (inList) {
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
    }
  ) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      // Big enough to read the mechanic: a third of the leaflet offers have their price only here.
      if (promo.imageUrl.isNotBlank()) {
        item(key = "promo_photo") {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(200.dp)
              .clip(AppShapes.Control)
              .background(PureWhite)
          ) {
            AsyncNetworkImage(
              url = promo.imageUrl,
              contentDescription = promo.productTitle(lang),
              contentScale = ContentScale.Fit,
              backgroundColor = PureWhite,
              modifier = Modifier.fillMaxSize().padding(8.dp)
            )
          }
        }
      }
      val smallPrint = listOf(promo.loyaltyCard, promo.limitLabel).filter { it.isNotBlank() }.joinToString(" · ")
      if (smallPrint.isNotBlank()) {
        item(key = "promo_small_print") {
          Text(text = smallPrint, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        }
      }
      if (dishes.isNotEmpty()) {
        item(key = "promo_dishes_header") {
          SectionEyebrow(text = str.promoDishesTitle, modifier = Modifier.padding(top = 4.dp))
        }
        items(dishes, key = { it.recipe.id }) { ev ->
          CompactRecipeRowCard(eval = ev, lang = lang, onClick = { vm.openRecipe(ev.recipe) })
        }
      }
    }
  }
}

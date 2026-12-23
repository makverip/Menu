package pl.spizarnia.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.data.GroceryClassifier
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.ui.KitchenUiState
import pl.spizarnia.app.ui.KitchenViewModel
import pl.spizarnia.app.ui.PromoWithUsage
import pl.spizarnia.app.ui.components.*
import pl.spizarnia.app.ui.i18n.stringsFor
import pl.spizarnia.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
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
        (entry.variants + entry.promo).any {
          GroceryClassifier.normalize(it.productTitlePl).contains(q) || GroceryClassifier.normalize(it.productTitleUk).contains(q)
        }
      }
    }
  }
  val firstUnaddedPromoId = remember(visiblePromos) {
    visiblePromos.firstOrNull { !it.isInShoppingList }?.promo?.id
  }
  val rows = remember(visiblePromos) {
    visiblePromos.chunked(2)
  }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .background(BgPrimary),
    contentPadding = PaddingValues(
      start = 20.dp,
      end = 20.dp,
      top = 16.dp,
      bottom = 108.dp
    ),
    verticalArrangement = Arrangement.spacedBy(18.dp)
  ) {
    // 1. Header: H1 "Акції тижня" + subtitle + Refresh gazetki button
    item(key = "promos_header") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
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
        Spacer(Modifier.width(10.dp))
        Box(contentAlignment = Alignment.Center) {
          if (state.isSyncingPromos) {
            CircularProgressIndicator(
              color = AccentGreen,
              strokeWidth = 2.dp,
              modifier = Modifier.size(28.dp)
            )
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

    // 2. 5-Column Polish Supermarket Selector with Real Logos
    item(key = "promos_store_tabs") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        state.stores.forEach { store ->
          val active = store.id == state.selectedStoreId
          Column(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(14.dp))
              .background(if (active) BgInput else Color.Transparent)
              .border(
                width = if (active) 2.dp else 0.dp,
                color = if (active) TextPrimary else Color.Transparent,
                shape = RoundedCornerShape(14.dp)
              )
              .clickable { vm.selectStore(store.id) }
              .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            StoreLogoTile(
              storeId = store.id,
              storeName = store.name,
              size = 48.dp,
              cornerRadius = 14.dp
            )
            Text(
              text = store.name,
              fontFamily = InterFamily,
              fontSize = 11.5.sp,
              fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
              color = if (active) TextPrimary else TextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }
    }

    // 3. Product search (a store's leaflets hold hundreds of grocery offers) + count
    item(key = "promos_search") {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SpizarniaInputField(
          value = search,
          onValueChange = { search = it },
          placeholder = str.promoSearchHint,
          leadingIcon = SpizarniaIcons.Search,
          modifier = Modifier.fillMaxWidth()
        )
        Text(
          text = if (visiblePromos.isEmpty() && search.isNotBlank()) str.noPromosFound else str.promosShownCount(visiblePromos.size),
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )
      }
    }

    // 4. 2-Column Promo Product Grid
    items(rows, key = { pair -> pair.joinToString("_") { it.promo.id } }) { pair ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        PromoGridCard(
          entry = pair[0],
          isPrimaryAccent = pair[0].promo.id == firstUnaddedPromoId,
          lang = lang,
          onCardClick = { vm.setPromoForDishes(pair[0]) },
          onToggleCart = { vm.togglePromoInShopping(pair[0].promo) },
          modifier = Modifier.weight(1f)
        )
        if (pair.size > 1) {
          PromoGridCard(
            entry = pair[1],
            isPrimaryAccent = pair[1].promo.id == firstUnaddedPromoId,
            lang = lang,
            onCardClick = { vm.setPromoForDishes(pair[1]) },
            onToggleCart = { vm.togglePromoInShopping(pair[1].promo) },
            modifier = Modifier.weight(1f)
          )
        } else {
          Spacer(Modifier.weight(1f))
        }
      }
    }

    item(key = "promos_source_caption") {
      Text(
        text = str.liveBlixSourceLabel,
        style = MaterialTheme.typography.bodySmall,
        color = TextTertiary
      )
    }
  }

  // Second-level Sheet: Страви з продуктом -> opens Рецепт
  val activePromo = state.promoForDishesSheet
  if (activePromo != null) {
    PromoDishesBottomSheet(
      entry = activePromo,
      state = state,
      vm = vm,
      onDismiss = { vm.setPromoForDishes(null) }
    )
  }
}

@Composable
private fun PromoGridCard(
  entry: PromoWithUsage,
  isPrimaryAccent: Boolean,
  lang: AppLanguage,
  onCardClick: () -> Unit,
  onToggleCart: () -> Unit,
  modifier: Modifier = Modifier
) {
  val promo = entry.promo
  val isBox = entry.variants.size > 1
  val str = stringsFor(lang)
  val isTransparentPng = promo.imageUrl.endsWith(".png", ignoreCase = true)
  val badge = promo.badgeText(lang)

  Column(
    modifier = modifier
      .clip(RoundedCornerShape(18.dp))
      .background(BgCard)
      .clickable(onClick = onCardClick)
  ) {
    // 120dp Product Photo + White Discount Badge (-XX%)
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(120.dp)
        .background(if (!isTransparentPng && promo.imageUrl.isNotBlank()) PureWhite else BgPhotoSlot)
    ) {
      AsyncNetworkImage(
        url = promo.imageUrl,
        contentDescription = promo.productTitle(lang),
        contentScale = ContentScale.Fit,
        backgroundColor = if (!isTransparentPng && promo.imageUrl.isNotBlank()) PureWhite else BgPhotoSlot,
        modifier = Modifier
          .fillMaxSize()
          .padding(if (promo.imageUrl.isNotBlank()) 8.dp else 0.dp)
      )

      // Leaflet badge in its own words, so "2+2 GRATIS" / "Від 2 шт" show even at 0%.
      if (badge.isNotBlank()) {
        PromoBadgeChip(
          text = badge,
          isAccent = promo.isMultiBuy,
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(8.dp)
        )
      }
    }

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Text(
        text = promo.productTitle(lang),
        fontFamily = InterFamily,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 18.sp,
        color = TextPrimary,
        minLines = 2,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )

      if (isBox) {
        Text(
          text = str.productsInPromo(entry.variants.size),
          fontFamily = InterFamily,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      if (entry.recipeUsageCount > 0) {
        Text(
          text = str.forYourDishesCount(entry.recipeUsageCount),
          fontFamily = InterFamily,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          color = SoftGreenText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      } else {
        Text(
          text = promo.validLabel,
          fontFamily = InterFamily,
          fontSize = 12.sp,
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      // Leaflet small print the shopper needs at the shelf: loyalty card and daily limit.
      if (promo.loyaltyCard.isNotBlank()) {
        Text(
          text = promo.loyaltyCard,
          fontFamily = InterFamily,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = SoftGreenText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      if (promo.limitLabel.isNotBlank()) {
        Text(
          text = promo.limitLabel,
          fontFamily = InterFamily,
          fontSize = 11.5.sp,
          color = TextTertiary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      Spacer(Modifier.height(2.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f, fill = false)) {
          if (promo.hasPrice) {
            Text(
              text = entry.fromPrice?.let { str.priceFrom(KitchenEngine.formatPln(it)) } ?: KitchenEngine.formatPln(promo.promoPrice),
              fontFamily = ManropeFamily,
              fontSize = 18.sp,
              fontWeight = FontWeight.ExtraBold,
              color = TextPrimary
            )
          } else if (badge.isNotBlank()) {
            // No price in the leaflet, but the mechanic itself is the headline: "2+2 GRATIS".
            Text(
              text = badge,
              fontFamily = ManropeFamily,
              fontSize = 16.sp,
              fontWeight = FontWeight.ExtraBold,
              color = TextPrimary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              text = str.priceInLeaflet,
              fontFamily = InterFamily,
              fontSize = 11.5.sp,
              color = TextTertiary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          } else {
            Text(
              text = str.priceInLeaflet,
              fontFamily = InterFamily,
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = TextSecondary,
              maxLines = 2
            )
          }
          if (promo.hasPrice && promo.regularPrice > promo.promoPrice) {
            Text(
              text = KitchenEngine.formatPln(promo.regularPrice),
              fontFamily = InterFamily,
              fontSize = 12.sp,
              color = TextTertiary,
              textDecoration = TextDecoration.LineThrough
            )
          }
        }

        val btnBg = when {
          entry.isInShoppingList -> BgInput
          isPrimaryAccent -> AccentGreen
          else -> BgInput
        }
        val iconTint = when {
          entry.isInShoppingList -> AccentGreen
          isPrimaryAccent -> OnAccentDark
          else -> TextPrimary
        }

        Box(
          modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(btnBg)
            // Which of the box's products to buy is chosen inside it.
            .clickable(onClick = if (isBox) onCardClick else onToggleCart),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = when {
              entry.isInShoppingList -> SpizarniaIcons.Check
              isBox -> SpizarniaIcons.ChevronRight
              else -> SpizarniaIcons.Plus
            },
            contentDescription = if (isBox) str.promoContentsTitle(entry.variants.size) else str.toListBtn,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PromoDishesBottomSheet(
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
  val ingredientIds = remember(entry) { entry.variants.mapNotNullTo(LinkedHashSet()) { it.ingredientId.ifBlank { null } } }
  val canonical = SeedCatalog.ingredients.firstOrNull { it.id == ingredientIds.singleOrNull() }
  val dishesTitle = if (ingredientIds.size > 1) str.dishesWithThesePromosTitle
  else str.dishesWithIngredientTitle(canonical?.name(lang) ?: promo.productTitle(lang))

  val matchingEvals = remember(ingredientIds, state.evaluations) {
    if (ingredientIds.isEmpty()) return@remember emptyList()
    state.evaluations.filter { ev -> ev.recipe.ingredients.any { it.ingredientId in ingredientIds } }
  }
  val pickedPromoIds = state.shoppingList.filter { !it.isChecked && it.isStoreLocked }.mapNotNullTo(HashSet()) { it.attachedPromoId }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = BgPrimary,
    contentColor = TextPrimary
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      LazyColumn(
        modifier = Modifier.weight(1f, fill = false),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        item(key = "promo_photo") {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // The whole leaflet cut-out, big enough to read the mechanic and the small print.
            if (promo.imageUrl.isNotBlank()) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(180.dp)
                  .clip(RoundedCornerShape(18.dp))
                  .background(PureWhite)
              ) {
                AsyncNetworkImage(
                  url = promo.imageUrl,
                  contentDescription = promo.productTitle(lang),
                  contentScale = ContentScale.Fit,
                  backgroundColor = PureWhite,
                  modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp)
                )
              }
            }

            val badge = promo.badgeText(lang)
            if (badge.isNotBlank() || promo.loyaltyCard.isNotBlank() || promo.limitLabel.isNotBlank()) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                PromoBadgeChip(text = badge, isAccent = promo.isMultiBuy)
                Column(modifier = Modifier.weight(1f)) {
                  if (promo.loyaltyCard.isNotBlank()) {
                    Text(
                      text = promo.loyaltyCard,
                      fontFamily = InterFamily,
                      fontSize = 13.sp,
                      fontWeight = FontWeight.SemiBold,
                      color = SoftGreenText,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                  if (promo.limitLabel.isNotBlank()) {
                    Text(
                      text = promo.limitLabel,
                      fontFamily = InterFamily,
                      fontSize = 12.sp,
                      color = TextTertiary,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                }
              }
            }

            if (isBox) {
              Text(
                text = promo.productTitle(lang),
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
              )
              Text(
                text = str.promoContentsTitle(entry.variants.size),
                fontFamily = InterFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextSecondary
              )
            }
          }
        }

        if (isBox) {
          items(entry.variants, key = { "variant_${it.id}" }) { variant ->
            PromoVariantRow(
              variant = variant,
              isPicked = variant.id in pickedPromoIds,
              lang = lang,
              onToggle = { vm.togglePromoVariant(variant) }
            )
          }
        }

        if (!isBox || matchingEvals.isNotEmpty()) {
          item(key = "dishes_title") {
            Text(
              text = dishesTitle,
              style = MaterialTheme.typography.titleLarge,
              color = TextPrimary,
              modifier = Modifier.padding(top = 6.dp)
            )
          }
        }
        if (matchingEvals.isEmpty() && !isBox) {
          item(key = "no_dishes") {
            Text(
              text = str.noRecipesFound,
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary
            )
          }
        }
        items(matchingEvals, key = { it.recipe.id }) { ev ->
          CompactRecipeRowCard(
            eval = ev,
            lang = lang,
            onClick = { vm.openRecipe(ev.recipe) }
          )
        }
      }

      // A box has a button for each of its products instead.
      if (!isBox) {
        PrimaryGreenButton(
          text = if (promo.hasPrice) "${str.toListBtn} · ${KitchenEngine.formatPln(promo.promoPrice)}" else str.toListBtn,
          leadingIcon = SpizarniaIcons.Plus,
          onClick = {
            vm.togglePromoInShopping(promo)
            onDismiss()
          },
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
        )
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
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(BgCard)
      .clickable(onClick = onToggle)
      .padding(start = 14.dp, top = 10.dp, end = 10.dp, bottom = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = variant.productTitle(lang),
        fontFamily = InterFamily,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        color = TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        text = if (variant.hasPrice) KitchenEngine.formatPln(variant.promoPrice) else str.priceInLeaflet,
        fontFamily = InterFamily,
        fontSize = 12.5.sp,
        fontWeight = if (variant.hasPrice) FontWeight.Bold else FontWeight.Normal,
        color = if (variant.hasPrice) TextPrimary else TextTertiary
      )
    }
    Box(
      modifier = Modifier
        .size(40.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(BgInput),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = if (isPicked) SpizarniaIcons.Check else SpizarniaIcons.Plus,
        contentDescription = str.toListBtn,
        tint = if (isPicked) AccentGreen else TextPrimary,
        modifier = Modifier.size(20.dp)
      )
    }
  }
}

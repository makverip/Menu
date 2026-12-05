package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.LiveCatalogSync
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.*

class KitchenEngineTest {

  @Test
  fun `resolveCanonical matches both Polish and Ukrainian ingredient names`() {
    val eggsPl = KitchenEngine.resolveCanonical("Jajko", SeedCatalog.ingredients)
    val eggsUk = KitchenEngine.resolveCanonical("Яйце", SeedCatalog.ingredients)
    val chickenPl = KitchenEngine.resolveCanonical("filet z kurczaka", SeedCatalog.ingredients)
    val twarogUk = KitchenEngine.resolveCanonical("творог", SeedCatalog.ingredients)

    assertNotNull(eggsPl)
    assertEquals("eggs", eggsPl?.id)
    assertEquals("eggs", eggsUk?.id)
    assertEquals("chicken_fillet", chickenPl?.id)
    assertEquals("twarog", twarogUk?.id)
  }

  @Test
  fun `evaluateRecipe computes readiness, kg-to-g conversion, and store promo savings`() {
    val recipe = SeedCatalog.defaultRecipes.first { it.id == "rec_buckwheat_chicken" }
    // Pantry has buckwheat (0.5 kg = 500 g), onion, carrot, oil, salt — missing ONLY chicken_fillet (450 g)
    val pantry = listOf(
      PantryItem("1", "buckwheat", "Kasza gryczana", "Гречка", 0.5, "kg", AisleCategory.GRAINS_BAKERY.id),
      PantryItem("2", "onion", "Cebula", "Цибуля", 3.0, "pcs", AisleCategory.VEG_FRUIT.id),
      PantryItem("3", "carrot", "Marchew", "Морква", 3.0, "pcs", AisleCategory.VEG_FRUIT.id),
      PantryItem("4", "oil", "Olej", "Олія", 500.0, "ml", AisleCategory.PANTRY_SPICES.id),
      PantryItem("5", "salt", "Sól", "Сіль", 200.0, "g", AisleCategory.PANTRY_SPICES.id)
    )

    val biedronkaPromos = SeedCatalog.defaultPromos.filter { it.storeId == "biedronka" }
    val eval = KitchenEngine.evaluateRecipe(recipe, pantry, biedronkaPromos)

    assertEquals(ReadinessLevel.ALMOST, eval.readiness)
    assertEquals(1, eval.missingCount)
    assertEquals(1, eval.promoMatchCount)
    assertTrue(eval.estimatedPromoSavings > 3.0) // Biedronka chicken fillet saves 3.50 zł
  }

  @Test
  fun `cook transaction deducts pantry, binds store promo pack, and restocks real pack weight`() {
    val recipe = SeedCatalog.defaultRecipes.first { it.id == "rec_french_toast" }
    // Recipe needs: bread (4 pcs), eggs (2 pcs), milk (60 ml), butter (15 g)
    // Pantry has bread (4 pcs -> will hit 0!), eggs (6 pcs -> 4 remain), milk (500 ml -> 440 remain), NO butter!
    val initialPantry = listOf(
      PantryItem("p1", "bread", "Chleb", "Хліб", 4.0, "pcs", AisleCategory.GRAINS_BAKERY.id),
      PantryItem("p2", "eggs", "Jajka", "Яйця", 6.0, "pcs", AisleCategory.DAIRY_EGGS.id),
      PantryItem("p3", "milk", "Mleko", "Молоко", 500.0, "ml", AisleCategory.DAIRY_EGGS.id)
    )
    val biedronkaPromos = SeedCatalog.defaultPromos.filter { it.storeId == "biedronka" }

    val tx = KitchenEngine.executeCookTransaction(
      recipe = recipe,
      servings = 2,
      pantry = initialPantry,
      shopping = emptyList(),
      storePromos = biedronkaPromos,
      catalog = SeedCatalog.ingredients,
      addMissingToShopping = true,
      addDepletedToShopping = true
    )

    // Bread hit 0 so removed; eggs = 4, milk = 440
    assertEquals(2, tx.nextPantry.size)
    assertEquals(4.0, tx.nextPantry.first { it.ingredientId == "eggs" }.quantity, 0.01)
    assertEquals(440.0, tx.nextPantry.first { it.ingredientId == "milk" }.quantity, 0.01)

    // Shopping list has missing butter (needed 15 g, bound to Biedronka 200 g promo pack!) + depleted bread
    val butterShop = tx.nextShopping.firstOrNull { it.ingredientId == "butter" }
    assertNotNull(butterShop)
    assertEquals("pr_bied_butter", butterShop?.attachedPromoId)
    assertEquals(200.0, butterShop?.buyPackQty ?: 0.0, 0.01)

    // Check off butter in the supermarket and move to pantry -> full 200 g pack enters pantry!
    val checkedShopping = tx.nextShopping.map {
      if (it.ingredientId == "butter") it.copy(isChecked = true) else it
    }
    val moveRes = KitchenEngine.moveCheckedShoppingToPantry(tx.nextPantry, checkedShopping)
    assertEquals(1, moveRes.movedCount)
    val butterInPantry = moveRes.nextPantry.firstOrNull { it.ingredientId == "butter" }
    assertNotNull(butterInPantry)
    assertEquals(200.0, butterInPantry?.quantity ?: 0.0, 0.01)
  }

  @Test
  fun `compareStoresForShoppingList ranks Polish stores by total promo savings`() {
    val shopping = listOf(
      ShoppingItem("s1", "butter", "Masło", "Масло", 100.0, "g", AisleCategory.DAIRY_EGGS.id),
      ShoppingItem("s2", "twarog", "Twaróg", "Сир", 250.0, "g", AisleCategory.DAIRY_EGGS.id),
      ShoppingItem("s3", "eggs", "Jajka", "Яйця", 10.0, "pcs", AisleCategory.DAIRY_EGGS.id)
    )

    val ranking = KitchenEngine.compareStoresForShoppingList(
      shopping = shopping,
      stores = SeedCatalog.stores,
      allPromos = SeedCatalog.defaultPromos
    )

    assertEquals("biedronka", ranking.first().store.id)
    assertEquals(3, ranking.first().promoMatchesCount)
    assertTrue(ranking.first().estimatedSavings > 5.0)
  }

  @Test
  fun `low stock detection and basket estimate calculate realistic PLN total and savings`() {
    val lowEggs = PantryItem("p1", "eggs", "Jajka", "Яйця", 2.0, "pcs", AisleCategory.DAIRY_EGGS.id)
    val fullEggs = PantryItem("p2", "eggs", "Jajka", "Яйця", 10.0, "pcs", AisleCategory.DAIRY_EGGS.id)
    assertTrue(KitchenEngine.isLowStock(lowEggs, SeedCatalog.ingredients))
    assertTrue(!KitchenEngine.isLowStock(fullEggs, SeedCatalog.ingredients))

    val lidlPromos = SeedCatalog.defaultPromos.filter { it.storeId == "lidl" }
    val shopping = listOf(
      ShoppingItem("s1", "avocado", "Awokado", "Авокадо", 1.0, "pcs", AisleCategory.VEG_FRUIT.id),
      ShoppingItem("s2", "berries", "Borówki", "Лохина", 250.0, "g", AisleCategory.VEG_FRUIT.id)
    )
    val est = KitchenEngine.estimateShoppingBasket(shopping, lidlPromos, SeedCatalog.ingredients)
    assertEquals(11.98, est.estimatedTotalPln, 0.02)
    assertEquals(6.00, est.estimatedSavingsPln, 0.02)

    val mushroomRecipeCount = KitchenEngine.countRecipesUsingIngredient("mushrooms", SeedCatalog.defaultRecipes)
    assertTrue(mushroomRecipeCount >= 2)
  }

  @Test
  fun `meat priced per kilo is billed by the weight actually bought`() {
    // "Schab wieprzowy … Kraina Mięs  9,99 zł" is a per-kilogram counter price, so one kilo costs
    // 9,99 zł — not two whole 500 g packs — and a kilo and a half costs 14,99 zł.
    val resolved = LiveCatalogSync().resolveOffer(
      "Schab wieprzowy bez kości pakowany próżniowo Kraina Mięs",
      promoPrice = 9.99
    )
    assertEquals("pork_loin", resolved.ingredientId)
    assertEquals(1000.0, resolved.packQty, 0.001)
    assertEquals("g", resolved.unitCode)

    val promo = StorePromo(
      id = "pr_schab_kg",
      storeId = "biedronka",
      ingredientId = "pork_loin",
      productTitlePl = "Schab wieprzowy bez kości pakowany próżniowo Kraina Mięs",
      productTitleUk = "Свинячий биток",
      packQty = resolved.packQty,
      packUnitCode = resolved.unitCode,
      promoPrice = 9.99,
      regularPrice = 18.99,
      discountPercent = 47
    )
    fun priceFor(qty: Double, unit: String) = KitchenEngine.estimateShoppingItemPrice(
      ShoppingItem(
        "s1", "pork_loin", "Schab wieprzowy", "Свинячий биток", qty, unit,
        AisleCategory.MEAT_FISH.id, attachedPromoId = promo.id
      ),
      listOf(promo),
      SeedCatalog.ingredients
    ).first

    assertEquals(9.99, priceFor(1.0, "kg"), 0.001)
    assertEquals(9.99, priceFor(1000.0, "g"), 0.001)
    assertEquals(14.99, priceFor(1.5, "kg"), 0.001)
    assertEquals(5.0, priceFor(500.0, "g"), 0.01)
  }

  @Test
  fun `a cheap 100 g deal never beats a whole kilo for the same money`() {
    val per100g = StorePromo(
      id = "pr_schab_100g", storeId = "biedronka", ingredientId = "pork_loin",
      productTitlePl = "Schab pieczony za 100 g", productTitleUk = "",
      packQty = 100.0, packUnitCode = "g", promoPrice = 1.99, regularPrice = 2.99, discountPercent = 33
    )
    val perKg = StorePromo(
      id = "pr_schab_kg", storeId = "biedronka", ingredientId = "pork_loin",
      productTitlePl = "Schab wieprzowy 1 kg", productTitleUk = "",
      packQty = 1000.0, packUnitCode = "g", promoPrice = 9.99, regularPrice = 18.99, discountPercent = 47
    )
    val best = KitchenEngine.bestPromoForIngredient(
      "pork_loin",
      listOf(per100g, perKg),
      SeedCatalog.ingredients
    )
    assertEquals("pr_schab_kg", best?.id)
  }

  @Test
  fun `a price-less leaflet deal keeps its badge but is billed at the shelf price`() {
    val noPrice = StorePromo(
      id = "pr_no_price", storeId = "biedronka", ingredientId = "butter",
      productTitlePl = "Masło Extra 200 g", productTitleUk = "",
      packQty = 200.0, packUnitCode = "g", promoPrice = 0.0, regularPrice = 0.0, discountPercent = 0
    )
    val item = ShoppingItem(
      "s1", "butter", "Masło", "Масло", 200.0, "g",
      AisleCategory.DAIRY_EGGS.id, attachedPromoId = noPrice.id
    )
    val (price, promo) = KitchenEngine.estimateShoppingItemPrice(
      item,
      listOf(noPrice),
      SeedCatalog.ingredients
    )
    assertEquals("pr_no_price", promo?.id)
    assertTrue("Price-less deal must fall back to the shelf price, got $price", price > 0.0)
    assertTrue(!(promo?.hasPrice ?: true))
  }

  @Test
  fun `ensureIngredientInShopping avoids duplicates and tops up smaller quantities`() {
    val biedronkaPromos = SeedCatalog.defaultPromos.filter { it.storeId == "biedronka" }
    val onion1 = ShoppingItem("s1", "onion", "Cebula", "Цибуля", 1.0, "pcs", AisleCategory.VEG_FRUIT.id)

    val (listAfterFirst, addedFirst) = KitchenEngine.ensureIngredientInShopping(
      emptyList(),
      onion1,
      biedronkaPromos,
      SeedCatalog.ingredients
    )
    assertTrue(addedFirst)
    assertEquals(1, listAfterFirst.size)
    assertNotNull(KitchenEngine.findActiveShoppingMatch(listAfterFirst, "onion", "Cebula", "Цибуля"))

    // Calling again with same quantity should be a no-op (no duplicate, no doubling)
    val (listAfterSecond, addedSecond) = KitchenEngine.ensureIngredientInShopping(
      listAfterFirst,
      onion1,
      biedronkaPromos,
      SeedCatalog.ingredients
    )
    assertTrue(!addedSecond)
    assertEquals(1, listAfterSecond.size)
    assertEquals(1.0, listAfterSecond.first().neededQty, 0.01)

    // Calling with larger neededQty (e.g., user increased recipe servings to need 3 pcs) tops up to 3.0, not 4.0
    val onion3 = onion1.copy(id = "s2", neededQty = 3.0)
    val (listAfterTopUp, addedTopUp) = KitchenEngine.ensureIngredientInShopping(
      listAfterSecond,
      onion3,
      biedronkaPromos,
      SeedCatalog.ingredients
    )
    assertTrue(addedTopUp)
    assertEquals(1, listAfterTopUp.size)
    assertEquals(3.0, listAfterTopUp.first().neededQty, 0.01)
  }
}

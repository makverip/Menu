package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.LiveCatalogSync
import pl.spizarnia.app.data.SamplePromos
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.data.TestBuiltinCatalog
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
    val recipe = TestBuiltinCatalog.recipes.first { it.id == "rec_buckwheat_chicken" }
    // Pantry has buckwheat (0.5 kg = 500 g), onion, carrot, oil, salt — missing ONLY chicken_fillet (450 g)
    val pantry = listOf(
      PantryItem("1", "buckwheat", "Kasza gryczana", "Гречка", 0.5, "kg", AisleCategory.GRAINS_BAKERY.id),
      PantryItem("2", "onion", "Cebula", "Цибуля", 3.0, "pcs", AisleCategory.VEG_FRUIT.id),
      PantryItem("3", "carrot", "Marchew", "Морква", 3.0, "pcs", AisleCategory.VEG_FRUIT.id),
      PantryItem("4", "oil", "Olej", "Олія", 500.0, "ml", AisleCategory.PANTRY_SPICES.id),
      PantryItem("5", "salt", "Sól", "Сіль", 200.0, "g", AisleCategory.PANTRY_SPICES.id)
    )

    val biedronkaPromos = SamplePromos.all.filter { it.storeId == "biedronka" }
    val eval = KitchenEngine.evaluateRecipe(recipe, pantry, biedronkaPromos)

    assertEquals(ReadinessLevel.ALMOST, eval.readiness)
    assertEquals(1, eval.missingCount)
    assertEquals(1, eval.promoMatchCount)
    assertTrue(eval.estimatedPromoSavings > 3.0) // Biedronka chicken fillet saves 3.50 zł
  }

  @Test
  fun `cook transaction deducts pantry, binds store promo pack, and restocks real pack weight`() {
    val recipe = TestBuiltinCatalog.recipes.first { it.id == "rec_french_toast" }
    // Recipe needs: bread (4 kromki = 0.25 loaf), eggs (2 pcs), milk (60 ml), butter (15 g)
    // Pantry has a quarter loaf (-> will hit 0!), eggs (6 pcs -> 4 remain), milk (500 ml -> 440 remain), NO butter!
    val initialPantry = listOf(
      PantryItem("p1", "bread", "Chleb", "Хліб", 0.25, "pcs", AisleCategory.GRAINS_BAKERY.id),
      PantryItem("p2", "eggs", "Jajka", "Яйця", 6.0, "pcs", AisleCategory.DAIRY_EGGS.id),
      PantryItem("p3", "milk", "Mleko", "Молоко", 500.0, "ml", AisleCategory.DAIRY_EGGS.id)
    )
    val biedronkaPromos = SamplePromos.all.filter { it.storeId == "biedronka" }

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

  private val milkToBuy = ShoppingItem(
    "s1", "milk", "Mleko", "Молоко", 200.0, "ml", AisleCategory.DAIRY_EGGS.id, buyPackQty = 1.0, buyPackUnitCode = "l"
  )

  @Test
  fun `a product swiped to the pantry arrives as the pack it is sold in, and undo takes it away`() {
    val moved = KitchenEngine.moveItemToPantry(emptyList(), milkToBuy)
    assertEquals(1, moved.nextPantry.size)
    assertEquals("milk", moved.after.ingredientId)
    assertEquals(1.0, moved.after.quantity, 0.001)
    assertEquals("l", moved.after.unitCode)
    assertNull(moved.before)
    assertTrue(KitchenEngine.undoMoveToPantry(moved.nextPantry, moved).isEmpty())
  }

  @Test
  fun `undo gives the pantry row back as it was, with its own lying-time clock`() {
    val old = PantryItem("p1", "milk", "Mleko", "Молоко", 300.0, "ml", AisleCategory.DAIRY_EGGS.id, stockedAt = 1_000L)
    val eggs = PantryItem("p2", "eggs", "Jajka", "Яйця", 6.0, "pcs", AisleCategory.DAIRY_EGGS.id)
    val moved = KitchenEngine.moveItemToPantry(listOf(old, eggs), milkToBuy)
    assertEquals(1300.0, moved.nextPantry.first { it.id == "p1" }.quantity, 0.001)
    val back = KitchenEngine.undoMoveToPantry(moved.nextPantry, moved, now = 5_000L)
    assertEquals(listOf(old.copy(updatedAt = 5_000L), eggs), back)
  }

  @Test
  fun `undo after some of it was used only takes back what had been added`() {
    val old = PantryItem("p1", "milk", "Mleko", "Молоко", 300.0, "ml", AisleCategory.DAIRY_EGGS.id)
    val moved = KitchenEngine.moveItemToPantry(listOf(old), milkToBuy)
    fun leftAfterUsing(used: Double): Double? {
      val pantry = moved.nextPantry.map { it.copy(quantity = it.quantity - used) }
      return KitchenEngine.undoMoveToPantry(pantry, moved).firstOrNull()?.quantity
    }
    assertEquals(200.0, leftAfterUsing(100.0) ?: 0.0, 0.001)
    assertNull("more was used than there had been", leftAfterUsing(500.0))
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
      allPromos = SamplePromos.all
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

    val lidlPromos = SamplePromos.all.filter { it.storeId == "lidl" }
    val shopping = listOf(
      ShoppingItem("s1", "avocado", "Awokado", "Авокадо", 1.0, "pcs", AisleCategory.VEG_FRUIT.id),
      ShoppingItem("s2", "berries", "Borówki", "Лохина", 250.0, "g", AisleCategory.VEG_FRUIT.id)
    )
    val est = KitchenEngine.estimateShoppingBasket(shopping, lidlPromos, SeedCatalog.ingredients)
    assertEquals(11.98, est.estimatedTotalPln, 0.02)
    assertEquals(6.00, est.estimatedSavingsPln, 0.02)

    val mushroomRecipeCount = KitchenEngine.countRecipesUsingIngredient("mushrooms", TestBuiltinCatalog.recipes)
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
    val biedronkaPromos = SamplePromos.all.filter { it.storeId == "biedronka" }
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

  private fun recipeNeeding(vararg ingredients: RecipeIngredient): Recipe = Recipe(
    id = "rec_unit_bridge",
    titlePl = "Test",
    titleUk = "Тест",
    categoryId = RecipeCategory.LUNCH_DINNER.id,
    cuisineId = RecipeCuisine.HOME_CLASSIC.id,
    timeMinutes = 10,
    baseServings = 2,
    ingredients = ingredients.toList(),
    stepsPl = listOf("—"),
    stepsUk = listOf("—")
  )

  @Test
  fun `whole loaves and heads of garlic satisfy a recipe asking for slices and cloves`() {
    val recipe = recipeNeeding(
      SeedCatalog.ri("bread", 4.0, UnitCode.SLICE),
      SeedCatalog.ri("garlic", 3.0, UnitCode.CLOVE)
    )
    val pantry = listOf(
      PantryItem("p1", "bread", "Chleb", "Хліб", 2.0, "pcs", AisleCategory.GRAINS_BAKERY.id),
      PantryItem("p2", "garlic", "Czosnek", "Часник", 1.0, "pcs", AisleCategory.VEG_FRUIT.id)
    )

    val eval = KitchenEngine.evaluateRecipe(recipe, pantry, emptyList(), 2)

    assertEquals(ReadinessLevel.READY, eval.readiness)
    assertEquals(0, eval.missingCount)
    val bread = eval.details.first { it.recipeIngredient.ingredientId == "bread" }
    assertEquals(IngredientStatus.ENOUGH, bread.status)
    // 2 loaves − 4 kromki = 1.75 loaves left
    assertEquals(1.75, bread.willRemainQty, 0.001)
    val garlic = eval.details.first { it.recipeIngredient.ingredientId == "garlic" }
    assertEquals(IngredientStatus.ENOUGH, garlic.status)
    assertEquals(0.7, garlic.willRemainQty, 0.001)
  }

  @Test
  fun `bread kept in grams is bridged to slices exactly, not waved through as approximate`() {
    val recipe = recipeNeeding(SeedCatalog.ri("bread", 4.0, UnitCode.SLICE))

    // 500 g is a whole loaf: 4 kromki are 125 g, so 375 g remain.
    val enough = KitchenEngine.evaluateRecipe(
      recipe,
      listOf(PantryItem("p1", "bread", "Chleb", "Хліб", 500.0, "g", AisleCategory.GRAINS_BAKERY.id)),
      emptyList(),
      2
    ).details.first()
    assertEquals(IngredientStatus.ENOUGH, enough.status)
    assertEquals(375.0, enough.willRemainQty, 0.001)

    // 50 g is not even two slices.
    val partial = KitchenEngine.evaluateRecipe(
      recipe,
      listOf(PantryItem("p1", "bread", "Chleb", "Хліб", 50.0, "g", AisleCategory.GRAINS_BAKERY.id)),
      emptyList(),
      2
    ).details.first()
    assertEquals(IngredientStatus.PARTIAL, partial.status)
    assertTrue("Expected a deficit in kromki, got ${partial.missingQty}", partial.missingQty > 2.0)
  }

  @Test
  fun `one slice takes a sixteenth of a loaf, never the whole loaf`() {
    val recipe = recipeNeeding(SeedCatalog.ri("bread", 1.0, UnitCode.SLICE))
    val loaf = PantryItem("p1", "bread", "Chleb", "Хліб", 1.0, "pcs", AisleCategory.GRAINS_BAKERY.id)
    val left = KitchenEngine.executeCookTransaction(
      recipe, recipe.baseServings, listOf(loaf), emptyList(), emptyList(), SeedCatalog.ingredients
    ).nextPantry.single()
    assertEquals(0.94, left.quantity, 1e-9)
  }

  @Test
  fun `rye bread kept in grams is taken by the slice too`() {
    val recipe = recipeNeeding(SeedCatalog.ri("rye_bread", 4.0, UnitCode.SLICE))
    val rye = PantryItem("p1", "rye_bread", "Chleb żytni", "Хліб житній", 500.0, "g", AisleCategory.GRAINS_BAKERY.id)
    val detail = KitchenEngine.evaluateRecipe(recipe, listOf(rye), emptyList(), 2).details.first()
    assertEquals(IngredientStatus.ENOUGH, detail.status)
    assertEquals(375.0, detail.willRemainQty, 0.001)
  }

  @Test
  fun `an unbridgeable unit pair is still waved through as approximately enough`() {
    val recipe = recipeNeeding(SeedCatalog.ri("milk", 200.0, UnitCode.MILLILITER))
    val eval = KitchenEngine.evaluateRecipe(
      recipe,
      listOf(PantryItem("p1", "milk", "Mleko", "Молоко", 1.0, "pcs", AisleCategory.DAIRY_EGGS.id)),
      emptyList(),
      2
    )
    assertEquals(IngredientStatus.ENOUGH_APPROX, eval.details.first().status)
  }

  @Test
  fun `missing slices and cloves reach the shopping list as whole loaves and heads`() {
    val recipe = recipeNeeding(
      SeedCatalog.ri("bread", 4.0, UnitCode.SLICE),
      SeedCatalog.ri("garlic", 2.0, UnitCode.CLOVE)
    )

    val tx = KitchenEngine.executeCookTransaction(
      recipe = recipe,
      servings = 2,
      pantry = emptyList(),
      shopping = emptyList(),
      storePromos = emptyList(),
      catalog = SeedCatalog.ingredients
    )

    val bread = tx.nextShopping.first { it.ingredientId == "bread" }
    assertEquals(1.0, bread.neededQty, 0.001)
    assertEquals(UnitCode.PCS, bread.unit)
    val garlic = tx.nextShopping.first { it.ingredientId == "garlic" }
    assertEquals(1.0, garlic.neededQty, 0.001)
    assertEquals(UnitCode.PCS, garlic.unit)
  }

  @Test
  fun `UnitCode parses Polish and Ukrainian names of slices and cloves`() {
    assertEquals(UnitCode.SLICE, UnitCode.fromAny("slice"))
    assertEquals(UnitCode.SLICE, UnitCode.fromAny("kromka"))
    assertEquals(UnitCode.SLICE, UnitCode.fromAny("kromki"))
    assertEquals(UnitCode.SLICE, UnitCode.fromAny("скиб."))
    assertEquals(UnitCode.CLOVE, UnitCode.fromAny("clove"))
    assertEquals(UnitCode.CLOVE, UnitCode.fromAny("ząbek"))
    assertEquals(UnitCode.CLOVE, UnitCode.fromAny("zabek"))
    assertEquals(UnitCode.CLOVE, UnitCode.fromAny("зуб."))
    assertEquals(UnitCode.CLOVE, UnitCode.fromAny("зубч."))
    assertEquals("зубч.", UnitCode.CLOVE.labelUk)
    // 16 kromki to a loaf, 10 ząbki to a head
    assertEquals(1.0, KitchenEngine.toBaseUnit(16.0, UnitCode.SLICE), 0.001)
    assertEquals(1.0, KitchenEngine.toBaseUnit(10.0, UnitCode.CLOVE), 0.001)
  }

  @Test
  fun `one loaf of bread in the pantry is not reported as low stock`() {
    val loaf = PantryItem("p1", "bread", "Chleb", "Хліб", 1.0, "pcs", AisleCategory.GRAINS_BAKERY.id)
    val crust = loaf.copy(quantity = 0.2)
    assertTrue(!KitchenEngine.isLowStock(loaf, SeedCatalog.ingredients))
    assertTrue(KitchenEngine.isLowStock(crust, SeedCatalog.ingredients))
  }

  private fun stockItem(qty: Double, unit: UnitCode = UnitCode.MILLILITER, stocked: Long = 1_000L) = PantryItem(
    id = "p1",
    ingredientId = "milk",
    namePl = "Mleko",
    nameUk = "Молоко",
    quantity = qty,
    unitCode = unit.id,
    aisleId = AisleCategory.DAIRY_EGGS.id,
    updatedAt = 1_000L,
    stockedAt = stocked,
    remindAfter = 9_000L,
    snoozeCount = 2
  )

  @Test
  fun `buying more of a pantry product restarts its lying-time clock`() {
    val merged = KitchenEngine.mergeIntoPantry(
      listOf(stockItem(500.0)),
      stockItem(1000.0).copy(id = "p2", stockedAt = 0L)
    ).single()
    assertEquals(1500.0, merged.quantity, 1e-9)
    assertTrue(merged.stockedAt > 1_000L)
    assertEquals(0L, merged.remindAfter)
    assertEquals(0, merged.snoozeCount)
  }

  @Test
  fun `a brand new pantry product gets a stock time`() {
    val added = KitchenEngine.mergeIntoPantry(emptyList(), stockItem(500.0).copy(stockedAt = 0L)).single()
    assertTrue(added.stockedAt > 0L)
  }

  @Test
  fun `using up part of a product keeps its clock and answers`() {
    val used = KitchenEngine.withQuantity(stockItem(1000.0), 400.0, UnitCode.MILLILITER, now = 5_000L)
    assertEquals(1_000L, used.stockedAt)
    assertEquals(9_000L, used.remindAfter)
    assertEquals(2, used.snoozeCount)
    assertEquals(5_000L, used.updatedAt)
  }

  @Test
  fun `raising the amount counts as restocking`() {
    val more = KitchenEngine.withQuantity(stockItem(400.0), 1000.0, UnitCode.MILLILITER, now = 5_000L)
    assertEquals(5_000L, more.stockedAt)
    assertEquals(0L, more.remindAfter)
    assertEquals(0, more.snoozeCount)
  }

  @Test
  fun `changing the unit to an equal amount does not restock`() {
    val same = KitchenEngine.withQuantity(stockItem(1000.0), 1.0, UnitCode.LITER, now = 5_000L)
    assertEquals(1_000L, same.stockedAt)
  }

  @Test
  fun `every catalog name resolves to its own product`() {
    val all = pl.spizarnia.app.data.SeedCatalog.ingredients
    val wrong = all.flatMap { p -> listOf(p.namePl, p.nameUk).map { it to p.id } }
      .filter { (name, id) -> KitchenEngine.resolveCanonical(name, all)?.id != id }
    assertEquals(emptyList<Pair<String, String>>(), wrong)
  }

  @Test
  fun `a typed name goes to its own product before a broader one`() {
    val all = pl.spizarnia.app.data.SeedCatalog.ingredients
    val expected = mapOf(
      "Rukola" to "arugula", "Зелена цибуля" to "spring_onion", "Телятина" to "veal_meat", "Лаваш" to "lavash",
      "Chleb żytni" to "rye_bread", "Pomidorki koktajlowe" to "cherry_tomatoes", "Kabanosy" to "kabanosy_sausage",
      "Kiełbasa śląska" to "silesian_sausage", "Biała kiełbasa" to "white_sausage", "Вода 5Л" to "water_5l",
      // The note in brackets counts, unless it is only about size or cutting.
      "Makaron (jajeczny)" to "egg_noodles", "Makaron (razowy)" to null, "Cebula (drobno posiekana)" to "onion",
      "Jajka (duże)" to "eggs", "Цибуля (велика)" to "onion"
    )
    assertEquals(expected, expected.keys.associateWith { KitchenEngine.resolveCanonical(it, all)?.id })
  }
}

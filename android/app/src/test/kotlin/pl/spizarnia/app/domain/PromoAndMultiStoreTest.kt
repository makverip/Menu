package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.PromoMechanicType
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.model.UnitCode

class PromoAndMultiStoreTest {

  private val catalog = SeedCatalog.ingredients
  private val stores = SeedCatalog.stores.filter { it.id == "biedronka" || it.id == "lidl" }

  // ------------------------------------------------------------------ multi-buy arithmetic

  /** Biedronka "2+2 gratis": four packs in the basket, two of them paid. */
  private val twoPlusTwo = StorePromo(
    id = "pr_2p2", storeId = "biedronka", ingredientId = "yogurt",
    productTitlePl = "Jogurt Zott 150 g 2+2 gratis", productTitleUk = "Йогурт Zott 150 г",
    packQty = 150.0, packUnitCode = UnitCode.GRAM.id,
    promoPrice = 0.0, regularPrice = 5.00, discountPercent = 0,
    mechanicType = PromoMechanicType.BUY_X_GET_Y_FREE, minBuyQty = 4, freeQty = 2
  )

  /** "Drugi produkt 70% taniej". */
  private val secondSeventy = StorePromo(
    id = "pr_2nd70", storeId = "lidl", ingredientId = "coffee",
    productTitlePl = "Kawa Jacobs 250 g — drugi produkt 70% taniej", productTitleUk = "Кава Jacobs 250 г",
    packQty = 250.0, packUnitCode = UnitCode.GRAM.id,
    promoPrice = 0.0, regularPrice = 10.00, discountPercent = 0,
    mechanicType = PromoMechanicType.SECOND_PERCENT_OFF, minBuyQty = 2, secondDiscountPercent = 70
  )

  /** "Każda z 2 sztuk: 3,49 zł" against a 4,99 zł single price. */
  private val eachOfTwo = StorePromo(
    id = "pr_each2", storeId = "biedronka", ingredientId = "butter",
    productTitlePl = "Masło Mlekovita 200 g — każda z 2 sztuk", productTitleUk = "Масло Mlekovita 200 г",
    packQty = 200.0, packUnitCode = UnitCode.GRAM.id,
    promoPrice = 3.49, regularPrice = 4.99, discountPercent = 30,
    mechanicType = PromoMechanicType.MULTI_BUY_PRICE, minBuyQty = 2
  )

  private fun cost(packs: Int, promo: StorePromo, fallback: Double = 0.0) =
    KitchenEngine.calculatePromoCost(packs, promo, fallback)

  @Test
  fun `two plus two gratis only pays off once all four packs are in the basket`() {
    // 1, 2 and 3 packs are charged in full: the till gives nothing away early.
    assertEquals(5.00, cost(1, twoPlusTwo).totalPln, 0.001)
    assertEquals(0.00, cost(1, twoPlusTwo).savingsPln, 0.001)
    assertEquals(10.00, cost(2, twoPlusTwo).totalPln, 0.001)
    assertEquals(0.00, cost(2, twoPlusTwo).savingsPln, 0.001)
    assertEquals(15.00, cost(3, twoPlusTwo).totalPln, 0.001)
    assertEquals(0.00, cost(3, twoPlusTwo).savingsPln, 0.001)

    // Four packs: pay for two, two are free.
    val four = cost(4, twoPlusTwo)
    assertEquals(10.00, four.totalPln, 0.001)
    assertEquals(10.00, four.savingsPln, 0.001)
    assertNull("A complete set needs no nudge", four.nudge)
  }

  @Test
  fun `two plus two gratis nudges towards the free packs`() {
    val two = cost(2, twoPlusTwo).nudge
    assertNotNull(two)
    assertEquals(4, two!!.requiredPacks)
    assertEquals(2, two.currentPacks)
    assertEquals(2, two.extraPacksNeeded)
    // Those two extra packs cost nothing, which is the whole point of the hint.
    assertEquals(10.00, two.potentialSavingsPln, 0.001)

    val three = cost(3, twoPlusTwo).nudge!!
    assertEquals(1, three.extraPacksNeeded)
    assertEquals(5.00, three.potentialSavingsPln, 0.001)

    assertEquals(50, twoPlusTwo.effectiveDiscountPercent)
    assertEquals("2+2 GRATIS", twoPlusTwo.badgeText(AppLanguage.PL))
    assertTrue(twoPlusTwo.isMultiBuy)
  }

  @Test
  fun `second product seventy percent off is a 35 percent deal on the pair`() {
    val one = cost(1, secondSeventy)
    assertEquals(10.00, one.totalPln, 0.001)
    assertEquals(0.00, one.savingsPln, 0.001)
    assertEquals(7.00, one.nudge!!.potentialSavingsPln, 0.001)
    assertEquals(3.00, one.nudge!!.unitPromoPricePln, 0.001)

    val two = cost(2, secondSeventy)
    assertEquals(13.00, two.totalPln, 0.001)
    assertEquals(7.00, two.savingsPln, 0.001)
    assertNull(two.nudge)

    assertEquals(23.00, cost(3, secondSeventy).totalPln, 0.001)
    assertEquals(7.00, cost(3, secondSeventy).savingsPln, 0.001)
    assertEquals(26.00, cost(4, secondSeventy).totalPln, 0.001)
    assertEquals(14.00, cost(4, secondSeventy).savingsPln, 0.001)

    assertEquals(35, secondSeventy.effectiveDiscountPercent)
    assertEquals("Drugi -70%", secondSeventy.badgeText(AppLanguage.PL))
  }

  @Test
  fun `each of two packs costs the regular price when only one is on the list`() {
    val one = cost(1, eachOfTwo)
    assertEquals("A single pack is rung up at 4,99 zł, not 3,49 zł", 4.99, one.totalPln, 0.001)
    assertEquals(0.00, one.savingsPln, 0.001)
    val nudge = one.nudge!!
    assertEquals(2, nudge.requiredPacks)
    assertEquals(1, nudge.extraPacksNeeded)
    assertEquals(3.49, nudge.unitPromoPricePln, 0.001)
    assertEquals(3.00, nudge.potentialSavingsPln, 0.001)

    assertEquals(6.98, cost(2, eachOfTwo).totalPln, 0.001)
    assertEquals(3.00, cost(2, eachOfTwo).savingsPln, 0.001)
    // "Każda z 2 sztuk": the third one starts a new pair and is rung up at 4,99 zł.
    assertEquals(11.97, cost(3, eachOfTwo).totalPln, 0.001)
    assertEquals(3.00, cost(3, eachOfTwo).savingsPln, 0.001)
    assertEquals(1, cost(3, eachOfTwo).nudge!!.extraPacksNeeded)
    assertEquals(13.96, cost(4, eachOfTwo).totalPln, 0.001)
    assertEquals(6.00, cost(4, eachOfTwo).savingsPln, 0.001)

    assertEquals("Od 2 szt.", eachOfTwo.badgeText(AppLanguage.PL))
  }

  @Test
  fun `a price-less leaflet deal falls back to the catalog reference price`() {
    val noPrices = twoPlusTwo.copy(regularPrice = 0.0)
    val reference = KitchenEngine.referencePackPrice("yogurt", catalog)
    assertTrue(reference > 0.0)
    assertEquals(2 * reference, cost(4, noPrices, reference).savingsPln, 0.02)
  }

  @Test
  fun `bestPromoForIngredient ranks multi-buy deals by their effective discount`() {
    val weakSingle = StorePromo(
      id = "pr_single", storeId = "biedronka", ingredientId = "yogurt",
      productTitlePl = "Jogurt -20%", productTitleUk = "Йогурт -20%",
      packQty = 150.0, packUnitCode = UnitCode.GRAM.id,
      promoPrice = 4.00, regularPrice = 5.00, discountPercent = 20
    )
    val best = KitchenEngine.bestPromoForIngredient("yogurt", listOf(weakSingle, twoPlusTwo), catalog)
    assertEquals("2+2 gratis is 50% off and must win over -20%", "pr_2p2", best?.id)
  }

  // ------------------------------------------------------------------ multi-store split

  private fun promo(
    id: String,
    storeId: String,
    ingredientId: String,
    packQty: Double,
    unit: UnitCode,
    promoPrice: Double,
    regularPrice: Double
  ) = StorePromo(
    id = id, storeId = storeId, ingredientId = ingredientId,
    productTitlePl = id, productTitleUk = id,
    packQty = packQty, packUnitCode = unit.id,
    promoPrice = promoPrice, regularPrice = regularPrice,
    discountPercent = (((regularPrice - promoPrice) / regularPrice) * 100).toInt()
  )

  private fun item(
    id: String,
    ingredientId: String,
    qty: Double,
    unit: UnitCode,
    aisle: AisleCategory,
    store: String? = null,
    locked: Boolean = false
  ) = ShoppingItem(
    id = id, ingredientId = ingredientId, namePl = ingredientId, nameUk = ingredientId,
    neededQty = qty, unitCode = unit.id, aisleId = aisle.id,
    assignedStoreId = store, isStoreLocked = locked
  )

  private val basket = listOf(
    item("s_chicken", "chicken_fillet", 500.0, UnitCode.GRAM, AisleCategory.MEAT_FISH),
    item("s_butter", "butter", 200.0, UnitCode.GRAM, AisleCategory.DAIRY_EGGS),
    item("s_rice", "rice", 400.0, UnitCode.GRAM, AisleCategory.GRAINS_BAKERY),
    item("s_eggs", "eggs", 10.0, UnitCode.PCS, AisleCategory.DAIRY_EGGS, store = "lidl", locked = true),
    item("s_done", "pasta", 500.0, UnitCode.GRAM, AisleCategory.GRAINS_BAKERY).copy(isChecked = true)
  )

  @Test
  fun `the split sends each item to the shop that saves most and groups the rest`() {
    val promos = listOf(
      // Chicken is far cheaper in Lidl.
      promo("p_lidl_chicken", "lidl", "chicken_fillet", 500.0, UnitCode.GRAM, 9.00, 15.00),
      promo("p_bied_chicken", "biedronka", "chicken_fillet", 500.0, UnitCode.GRAM, 13.00, 14.00),
      // Butter is only on offer in Biedronka, and by more than 2 zł.
      promo("p_bied_butter", "biedronka", "butter", 200.0, UnitCode.GRAM, 4.99, 7.49),
      // Eggs are cheaper in Biedronka, but the user pinned them to Lidl.
      promo("p_bied_eggs", "biedronka", "eggs", 10.0, UnitCode.PCS, 6.99, 9.99),
      promo("p_lidl_eggs", "lidl", "eggs", 10.0, UnitCode.PCS, 9.49, 9.99)
    )

    val plan = KitchenEngine.optimizeMultiStoreSplit(
      shopping = basket,
      stores = stores,
      allowedStoreIds = setOf("biedronka", "lidl"),
      allPromos = promos,
      catalog = catalog,
      fallbackPrimaryStoreId = "biedronka"
    )

    val byStore = plan.allocations.associateBy { it.store.id }
    assertEquals(setOf("biedronka", "lidl"), byStore.keys)

    fun storeOf(itemId: String) = plan.allocations.first { a -> a.items.any { it.id == itemId } }.store.id
    assertEquals("lidl", storeOf("s_chicken"))
    assertEquals("biedronka", storeOf("s_butter"))
    assertEquals("A pinned item never moves, even though Biedronka is cheaper", "lidl", storeOf("s_eggs"))
    // Rice has no promo anywhere, so it joins the shop that already saves the most.
    assertEquals("lidl", storeOf("s_rice"))

    // Checked items stay in the list untouched and out of every allocation.
    assertTrue(plan.allocations.none { a -> a.items.any { it.id == "s_done" } })
    val done = plan.reassignedItems.first { it.id == "s_done" }
    assertTrue(done.isChecked)
    assertNull(done.assignedStoreId)
    assertEquals(basket.size, plan.reassignedItems.size)

    // Every active item comes back carrying its store.
    assertEquals("lidl", plan.reassignedItems.first { it.id == "s_chicken" }.assignedStoreId)
    assertEquals("biedronka", plan.reassignedItems.first { it.id == "s_butter" }.assignedStoreId)

    assertEquals(6.00 + 0.50, byStore.getValue("lidl").savingsPln, 0.01)
    assertEquals(2.50, byStore.getValue("biedronka").savingsPln, 0.01)
    assertEquals(9.00, plan.totalSplitSavingsPln, 0.01)

    // Doing everything in one shop costs more than the split.
    assertNotNull(plan.bestSingleStore)
    assertTrue(
      "Split ${plan.totalSplitCostPln} should beat single store ${plan.bestSingleStoreCostPln}",
      plan.bestSingleStoreCostPln > plan.totalSplitCostPln
    )
    assertEquals(
      plan.bestSingleStoreCostPln - plan.totalSplitCostPln,
      plan.extraSavingsVsSingleStorePln,
      0.02
    )
  }

  @Test
  fun `a shop worth under two zlotys is folded back into the main one`() {
    val promos = listOf(
      promo("p_lidl_chicken", "lidl", "chicken_fillet", 500.0, UnitCode.GRAM, 9.00, 15.00),
      // Biedronka only saves 80 groszy on butter — not worth a second stop.
      promo("p_bied_butter", "biedronka", "butter", 200.0, UnitCode.GRAM, 6.69, 7.49),
      promo("p_lidl_eggs", "lidl", "eggs", 10.0, UnitCode.PCS, 8.99, 9.99)
    )

    val plan = KitchenEngine.optimizeMultiStoreSplit(
      shopping = basket.filterNot { it.id == "s_eggs" } +
        item("s_eggs", "eggs", 10.0, UnitCode.PCS, AisleCategory.DAIRY_EGGS),
      stores = stores,
      allowedStoreIds = setOf("biedronka", "lidl"),
      allPromos = promos,
      catalog = catalog,
      fallbackPrimaryStoreId = "biedronka"
    )

    assertEquals("One stop only", listOf("lidl"), plan.allocations.map { it.store.id })
    assertTrue(plan.allocations.first().items.any { it.id == "s_butter" })
    // Butter saves nothing in Lidl, so the plan's savings are Lidl's alone.
    assertEquals(6.00 + 1.00, plan.totalSplitSavingsPln, 0.01)
    assertEquals(0.00, plan.extraSavingsVsSingleStorePln, 0.01)
  }

  @Test
  fun `only the stores the user allows are used`() {
    val promos = listOf(
      promo("p_lidl_chicken", "lidl", "chicken_fillet", 500.0, UnitCode.GRAM, 9.00, 15.00),
      promo("p_bied_butter", "biedronka", "butter", 200.0, UnitCode.GRAM, 4.99, 7.49)
    )
    val plan = KitchenEngine.optimizeMultiStoreSplit(
      shopping = basket.filterNot { it.id == "s_eggs" },
      stores = stores,
      allowedStoreIds = setOf("biedronka"),
      allPromos = promos,
      catalog = catalog,
      fallbackPrimaryStoreId = "biedronka"
    )
    assertEquals(listOf("biedronka"), plan.allocations.map { it.store.id })
    assertEquals(2.50, plan.totalSplitSavingsPln, 0.01)
  }

  @Test
  fun `an empty or fully checked list produces an empty plan`() {
    val plan = KitchenEngine.optimizeMultiStoreSplit(
      shopping = basket.filter { it.isChecked },
      stores = stores,
      allowedStoreIds = setOf("biedronka", "lidl"),
      allPromos = emptyList(),
      catalog = catalog,
      fallbackPrimaryStoreId = "biedronka"
    )
    assertTrue(plan.allocations.isEmpty())
    assertEquals(0.0, plan.totalSplitCostPln, 0.001)
    assertEquals(1, plan.reassignedItems.size)
  }

  // ------------------------------------------------------------------ savings the leaflet vouches for

  /** Biedronka 7.12-13.12: 0,99 zł per 100 g, and no regular price printed. */
  private val parowki = StorePromo(
    id = "p_parowki", storeId = "biedronka", ingredientId = "sausage",
    productTitlePl = "Parówki Gratka Sokołów", productTitleUk = "Сосиски",
    packQty = 100.0, packUnitCode = UnitCode.GRAM.id,
    promoPrice = 0.99, regularPrice = 0.99, discountPercent = 0
  )

  @Test
  fun `the catalog reference is scaled to the promo's own pack`() {
    // The sausage reference is 11,99 zł for 400 g, so a 100 g portion is a quarter of it.
    assertEquals(3.00, KitchenEngine.referencePriceForPromoPack(parowki, catalog), 0.01)
    assertEquals(11.99, KitchenEngine.referencePriceForPromoPack(parowki.copy(packQty = 400.0), catalog), 0.01)
  }

  @Test
  fun `a plain deal with no printed regular price saves nothing on the list`() {
    val reference = KitchenEngine.referencePriceForPromoPack(parowki, catalog)
    val four = cost(4, parowki, reference)
    assertEquals(3.96, four.totalPln, 0.001)
    assertEquals("No regular price, no saving: not 4 × (11,99 − 0,99)", 0.0, four.savingsPln, 0.001)

    val basket = KitchenEngine.estimateShoppingBasket(
      listOf(item("s_par", "sausage", 400.0, UnitCode.GRAM, AisleCategory.MEAT_FISH)),
      listOf(parowki),
      catalog
    )
    assertEquals(3.96, basket.estimatedTotalPln, 0.01)
    assertEquals(0.0, basket.estimatedSavingsPln, 0.001)

    // With the leaflet's "przed obniżką 1,39 zł" the saving is real and counted.
    val printed = parowki.copy(regularPrice = 1.39, discountPercent = 28)
    assertEquals(1.60, cost(4, printed, reference).savingsPln, 0.001)
  }

  @Test
  fun `a od 2 szt deal saves nothing without a printed regular price but still bills a single pack fully`() {
    val noRegular = eachOfTwo.copy(regularPrice = 3.49, discountPercent = 0)
    val one = cost(1, noRegular, 4.99)
    assertEquals("A single pack is billed at the catalog estimate", 4.99, one.totalPln, 0.001)
    assertEquals(0.0, one.nudge!!.potentialSavingsPln, 0.001)
    assertEquals(0.0, cost(2, noRegular, 4.99).savingsPln, 0.001)
    assertEquals(6.98, cost(2, noRegular, 4.99).totalPln, 0.001)
  }

  @Test
  fun `the split follows prices when the leaflets print no regular prices`() {
    // A price and nothing else, so no deal has a saving of its own.
    val promos = listOf(
      promo("p_lidl_chicken", "lidl", "chicken_fillet", 500.0, UnitCode.GRAM, 9.00, 9.00),
      promo("p_bied_chicken", "biedronka", "chicken_fillet", 500.0, UnitCode.GRAM, 12.00, 12.00),
      promo("p_bied_butter", "biedronka", "butter", 200.0, UnitCode.GRAM, 4.99, 4.99)
    )
    val plan = KitchenEngine.optimizeMultiStoreSplit(
      shopping = basket.filterNot { it.id == "s_eggs" },
      stores = stores,
      allowedStoreIds = setOf("biedronka", "lidl"),
      allPromos = promos,
      catalog = catalog,
      fallbackPrimaryStoreId = "biedronka"
    )
    fun storeOf(itemId: String) = plan.allocations.first { a -> a.items.any { it.id == itemId } }.store.id
    // Chicken is 3 zł cheaper in Lidl; butter is 2,50 zł under the shelf price in Biedronka.
    assertEquals("lidl", storeOf("s_chicken"))
    assertEquals("biedronka", storeOf("s_butter"))
    assertEquals("Nothing printed, nothing claimed", 0.0, plan.totalSplitSavingsPln, 0.001)
    assertTrue(plan.bestSingleStoreCostPln > plan.totalSplitCostPln)
  }

  @Test
  fun `a shop of the split costs what its rows show while a picked deal has not begun`() {
    // The leaflet of 28.12 read two days early: until then a lemon costs its regular price there.
    val lemons = priced("netto-lemon", "netto", "lemon", 1000.0, "g", 5.99)
      .copy(regularPrice = 11.99, discountPercent = 50, startsAt = "2026-12-28", validLabel = "Od 28.12")
    val butter = priced("lidl-butter", "lidl", "butter", 200.0, "g", 1.99)
    val shops = SeedCatalog.stores.filter { it.id == "lidl" || it.id == "netto" }
    val list = listOf(
      need("lemon", 1000.0, "g").copy(assignedStoreId = "netto", isStoreLocked = true, attachedPromoId = "netto-lemon"),
      need("butter", 200.0, "g")
    )
    val promos = listOf(lemons, butter)
    val plan = KitchenEngine.optimizeMultiStoreSplit(list, shops, setOf("lidl", "netto"), promos, catalog, "lidl")

    val week = WeekOffers.of(promos)
    val rows = plan.reassignedItems.associate {
      it.id to KitchenEngine.estimateShoppingItemPrice(it, week.forStore(it.assignedStoreId!!), catalog).first
    }
    assertEquals(mapOf("lemon" to 11.99, "butter" to 1.99), rows)
    assertEquals(mapOf("netto" to 11.99, "lidl" to 1.99), plan.allocations.associate { it.store.id to it.subtotalPln })
    assertEquals(11.99 + 1.99, plan.totalSplitCostPln, 0.001)
    assertEquals("Nothing is saved before the deal begins", 0.0, plan.totalSplitSavingsPln, 0.001)

    // One shop for everything is priced the same way, or the split would claim a saving it has not got.
    val ranking = KitchenEngine.compareStoresForShoppingList(list, shops, promos, catalog)
    assertEquals(ranking.first().store.id, plan.bestSingleStore?.id)
    assertEquals(ranking.first().totalPln, plan.bestSingleStoreCostPln, 0.001)
  }

  @Test
  fun `the split keeps the product picked from the leaflet beside a cheaper one`() {
    val farm = priced("lidl-farm-butter", "lidl", "butter", 200.0, "g", 5.49)
    val plain = priced("lidl-butter", "lidl", "butter", 200.0, "g", 1.99)
    val milk = priced("lidl-milk", "lidl", "milk", 1000.0, "ml", 2.49)
    val promos = listOf(farm, plain, milk)
    val picked = need("butter", 200.0, "g").copy(assignedStoreId = "lidl", isStoreLocked = true, attachedPromoId = "lidl-farm-butter")
    fun planFor(butter: ShoppingItem) = KitchenEngine.optimizeMultiStoreSplit(
      listOf(butter, need("milk", 1000.0, "ml")), stores, setOf("biedronka", "lidl"), promos, catalog, "biedronka"
    )

    val plan = planFor(picked)
    assertEquals(listOf("lidl-farm-butter", "lidl-milk"), plan.reassignedItems.map { it.attachedPromoId })
    assertEquals(5.49 + 2.49, plan.totalSplitCostPln, 0.001)
    assertEquals("The same as with the whole list in Lidl", 5.49 + 2.49, plan.bestSingleStoreCostPln, 0.001)

    // A row that only says "butter" still gets the cheapest one, also when the app chose another before.
    assertEquals("lidl-butter", planFor(need("butter", 200.0, "g")).reassignedItems.first().attachedPromoId)
    assertEquals(
      "lidl-butter",
      planFor(need("butter", 200.0, "g").copy(attachedPromoId = "lidl-farm-butter")).reassignedItems.first().attachedPromoId
    )
  }

  @Test
  fun `a picked product draws the rest of the list to its shop only by its own price`() {
    // The cheap butter would make Lidl the main shop, but the dear one was picked and saves nothing there.
    val butterPrice = catalog.first { it.id == "butter" }.referencePackPricePln
    val dear = priced("lidl-dear-butter", "lidl", "butter", 200.0, "g", butterPrice)
    val cheap = priced("lidl-butter", "lidl", "butter", 200.0, "g", 0.99)
    val milk = priced("biedronka-milk", "biedronka", "milk", 1000.0, "ml", 0.99)
    val picked = need("butter", 200.0, "g").copy(assignedStoreId = "lidl", isStoreLocked = true, attachedPromoId = "lidl-dear-butter")
    val plan = KitchenEngine.optimizeMultiStoreSplit(
      listOf(picked, need("milk", 1000.0, "ml"), need("rice", 400.0, "g")),
      stores, setOf("biedronka", "lidl"), listOf(dear, cheap, milk), catalog, "biedronka"
    )
    assertEquals(
      mapOf("butter" to "lidl", "milk" to "biedronka", "rice" to "biedronka"),
      plan.reassignedItems.associate { it.id to it.assignedStoreId }
    )
  }

  // ------------------------------------------------------------------ one list, every store

  private fun need(id: String, qty: Double, unit: String): ShoppingItem {
    val ing = catalog.first { it.id == id }
    return ShoppingItem(id, id, ing.namePl, ing.nameUk, qty, unit, ing.aisle.id)
  }

  private fun priced(id: String, store: String, ingredientId: String, qty: Double, unit: String, price: Double) =
    StorePromo(id, store, ingredientId, id, id, qty, unit, price, price, 0)

  @Test
  fun `a row pinned to another shop keeps its offer and its price in the total`() {
    val lidl = priced("lidl-butter", "lidl", "butter", 200.0, "g", 1.99).copy(regularPrice = 4.99, mechanicType = PromoMechanicType.MULTI_BUY_PRICE, minBuyQty = 3)
    val lidlOther = priced("lidl-bio", "lidl", "butter", 200.0, "g", 1.49)
    val kaufland = priced("kaufland-butter", "kaufland", "butter", 200.0, "g", 5.99)
    val milk = priced("kaufland-milk", "kaufland", "milk", 1000.0, "ml", 3.49)
    val promos = listOf(lidl, lidlOther, kaufland, milk)
    val pinned = need("butter", 600.0, "g").copy(assignedStoreId = "lidl", isStoreLocked = true, attachedPromoId = "lidl-butter")
    val list = KitchenEngine.rebindShoppingPromos(listOf(pinned, need("milk", 1000.0, "ml")), promos, "kaufland", catalog)
    assertEquals(listOf("lidl-butter", "kaufland-milk"), list.map { it.attachedPromoId })
    val atKaufland = promos.filter { it.storeId == "kaufland" }
    // Adding to the list looks only through the chosen shop's offers.
    assertEquals("lidl-butter", KitchenEngine.attachPromoAndPackSize(list[0], atKaufland, catalog).attachedPromoId)
    val total = KitchenEngine.estimateShoppingBasket(list, StoreOffers(atKaufland), catalog, WeekOffers.of(promos)).estimatedTotalPln
    assertEquals(3 * 1.99 + 3.49, total, 0.001)
  }

  @Test
  fun `stores are compared on the whole list, the cheapest first`() {
    val list = listOf(need("milk", 1000.0, "ml"), need("butter", 200.0, "g"))
    val usual = list.associate { it.ingredientId to catalog.first { c -> c.id == it.ingredientId }.referencePackPricePln }
    val ranking = KitchenEngine.compareStoresForShoppingList(
      list, stores,
      listOf(priced("mleko", "biedronka", "milk", 1000.0, "ml", 2.99), priced("maslo", "lidl", "butter", 200.0, "g", 1.99)),
      catalog
    )
    // One deal each, but butter at 1,99 takes more off the bill than milk at 2,99.
    assertEquals(listOf("lidl", "biedronka"), ranking.map { it.store.id })
    assertEquals(usual.getValue("milk") + 1.99, ranking[0].totalPln, 0.001)
    assertEquals(usual.getValue("butter") + 2.99, ranking[1].totalPln, 0.001)
    assertEquals(listOf(null, "maslo"), ranking[0].lines.map { it.promo?.id })
  }

  @Test
  fun `an offer dearer than the usual price does not make its store dearer`() {
    val list = listOf(need("eggs", 10.0, "pcs"))
    val bio = priced("bio", "lidl", "eggs", 10.0, "pcs", 14.99)
    val lidl = KitchenEngine.compareStoresForShoppingList(list, stores, listOf(bio), catalog).first { it.store.id == "lidl" }
    assertEquals(0, lidl.promoMatchesCount)
    assertEquals(catalog.first { it.id == "eggs" }.referencePackPricePln, lidl.totalPln, 0.001)
    assertNull(KitchenEngine.attachPromoAndPackSize(list[0], listOf(bio), catalog).attachedPromoId)
    // Picked by hand it is the shopper's own choice and costs what it costs.
    val picked = list[0].copy(attachedPromoId = "bio", isStoreLocked = true)
    assertEquals(14.99, KitchenEngine.estimateShoppingBasket(listOf(picked), listOf(bio), catalog).estimatedTotalPln, 0.001)
  }

  @Test
  fun `a product with no usual price is left out of every store alike`() {
    val gadget = ShoppingItem("x", null, "Wafelek", "Вафля", 1.0, "pcs", AisleCategory.SWEETS_SNACKS.id, attachedPromoId = "wafel")
    val ranking = KitchenEngine.compareStoresForShoppingList(
      listOf(need("milk", 1000.0, "ml"), gadget), stores, listOf(priced("wafel", "lidl", "", 1.0, "pcs", 2.49)), catalog
    )
    assertEquals(1, ranking.map { it.totalPln }.distinct().size)
    assertTrue(ranking.all { it.lines.size == 1 })
  }

  @Test
  fun `the comparison names the same sum as the shopping list`() {
    val list = listOf(need("milk", 2000.0, "ml"), need("potatoes", 1500.0, "g"), need("eggs", 10.0, "pcs"))
    val promos = listOf(priced("mleko", "lidl", "milk", 1000.0, "ml", 2.99), priced("ziemniaki", "lidl", "potatoes", 1000.0, "g", 0.99))
    val lidl = KitchenEngine.compareStoresForShoppingList(list, stores, promos, catalog).first { it.store.id == "lidl" }
    assertEquals(KitchenEngine.estimateShoppingBasket(list, promos, catalog).estimatedTotalPln, lidl.totalPln, 0.001)
  }

  @Test
  fun `produce counted in pieces is billed by its weight, not by the kilo of the offer`() {
    val onions = listOf(need("onion", 4.0, "pcs"))
    val offer = priced("cebula", "lidl", "onion", 1000.0, "g", 3.49)
    // Four onions are about 480 g.
    assertEquals(1.68, KitchenEngine.estimateShoppingBasket(onions, listOf(offer), catalog).estimatedTotalPln, 0.001)
  }

  @Test
  fun `the amount to buy is the one the price is for`() {
    val perKilo = priced("ziemniaki", "lidl", "potatoes", 1000.0, "g", 0.99)
    val loose = KitchenEngine.attachPromoAndPackSize(need("potatoes", 1500.0, "g"), listOf(perKilo), catalog)
    assertEquals(1500.0, loose.buyPackQty, 0.001)
    val onions = KitchenEngine.attachPromoAndPackSize(need("onion", 4.0, "pcs"), listOf(priced("cebula", "lidl", "onion", 1000.0, "g", 3.49)), catalog)
    assertEquals(480.0, onions.buyPackQty, 0.001)
    assertEquals("g", onions.buyPackUnitCode)
    // Milk comes in cartons, so a litre and a half is still two of them.
    val milk = KitchenEngine.attachPromoAndPackSize(need("milk", 1500.0, "ml"), listOf(priced("mleko", "lidl", "milk", 1000.0, "ml", 2.99)), catalog)
    assertEquals(2000.0, milk.buyPackQty, 0.001)
  }
}

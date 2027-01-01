package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.spizarnia.app.data.FamilyMerge
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.StorePromo

/** A product is called by its name in the phone's language, whichever way it got into a row. */
class TranslatedNamesTest {

  private val offer = StorePromo(
    id = "offer", storeId = "lidl", ingredientId = "butter", productTitlePl = "Masło ekstra 200 g",
    productTitleUk = "Масло · Masło ekstra 200 g", packQty = 200.0, packUnitCode = "g", promoPrice = 4.99,
    regularPrice = 0.0, discountPercent = 0
  )

  private val onList = ShoppingItem(
    id = "s", ingredientId = "butter", namePl = "Masło", nameUk = "Масло", neededQty = 200.0, unitCode = "g",
    aisleId = AisleCategory.DAIRY_EGGS.id, nameEn = "Butter", nameRu = "Сливочное масло"
  )
  private val names = listOf("Masło", "Масло", "Butter", "Сливочное масло")
  private fun ShoppingItem.names() = AppLanguage.entries.map { displayName(it) }
  private fun PantryItem.names() = AppLanguage.entries.map { displayName(it) }

  private fun dish(product: RecipeIngredient) = Recipe(
    id = "dish", titlePl = "Danie", titleUk = "Страва", categoryId = "main", timeMinutes = 20, baseServings = 2,
    ingredients = listOf(product), stepsPl = listOf("Gotuj."), stepsUk = listOf("Варіть.")
  )

  @Test
  fun `an offer is named in the phone's language`() {
    assertEquals(
      listOf("Masło ekstra 200 g", "Масло · Masło ekstra 200 g", "Butter · Masło ekstra 200 g", "Сливочное масло · Masło ekstra 200 g"),
      AppLanguage.entries.map { offer.productTitle(it) }
    )
    // A box of several products, and one the app does not know, have no such name in Ukrainian either.
    val box = offer.copy(productTitleUk = offer.productTitlePl)
    for (unnamed in listOf(box, box.copy(ingredientId = ""))) {
      for (lang in AppLanguage.entries) assertEquals(offer.productTitlePl, unnamed.productTitle(lang))
    }
  }

  @Test
  fun `the search shows an offer in the phone's language`() {
    for ((lang, query) in listOf(AppLanguage.EN to "butter", AppLanguage.RU to "сливочное масло", AppLanguage.UK to "масло")) {
      val rows = ProductSearchEngine.buildCatalogResults(
        query = query, storeFilter = null, onlyPromos = true, allPromos = listOf(offer), catalog = SeedCatalog.ingredients,
        brandedMatches = emptyList(), customProducts = emptyList(), lang = lang
      )
      assertEquals(offer.productTitle(lang), rows.single { it.promo?.id == "offer" }.displayName(lang))
    }
  }

  @Test
  fun `a product keeps its names when it is bought, used up and missing`() {
    val bought = KitchenEngine.moveCheckedShoppingToPantry(emptyList(), listOf(onList.copy(isChecked = true))).nextPantry.single()
    assertEquals(names, bought.names())
    val dish = dish(RecipeIngredient("butter", "Masło", "Масло", 200.0, "g"))
    val cooked = KitchenEngine.executeCookTransaction(
      recipe = dish, servings = 2, pantry = listOf(bought), shopping = emptyList(), storePromos = emptyList(),
      catalog = SeedCatalog.ingredients, addMissingToShopping = false, addDepletedToShopping = true
    )
    assertEquals(names, cooked.nextShopping.single().names())
    val needed = DishNeeds().addMissing(KitchenEngine.evaluateRecipe(dish, emptyList(), emptyList(), 2), emptyList(), emptyList(), SeedCatalog.ingredients)
    assertEquals(names, needed.shopping.single().names())
  }

  @Test
  fun `what goes into the pot instead is shown by its own name`() {
    val baguette = PantryItem("p", "baguette", "Bagietka", "Багет", 250.0, "g", AisleCategory.GRAINS_BAKERY.id, nameEn = "Baguette", nameRu = "Батон")
    val toast = dish(RecipeIngredient("bread", "Chleb", "Хліб", 200.0, "g", nameEn = "Bread", nameRu = "Хлеб"))
    val shown = CookingDeduction.lines(KitchenEngine.evaluateRecipe(toast, listOf(baguette), emptyList(), 2)).single().shown
    assertEquals(baguette.names(), AppLanguage.entries.map { shown.displayName(it) })
  }

  @Test
  fun `a row two phones have changed keeps the names of the product that won`() {
    val ticked = onList.copy(isChecked = true, updatedAt = 2L)
    assertEquals(names, FamilyMerge.mergeShoppingItem(onList.copy(updatedAt = 0L), ticked, onList.copy(neededQty = 400.0, updatedAt = 1L)).names())
    val picked = onList.copy(
      namePl = offer.productTitlePl, nameUk = offer.productTitleUk, nameEn = offer.productTitleEn, nameRu = offer.productTitleRu, updatedAt = 1L
    )
    assertEquals(picked.names(), FamilyMerge.mergeShoppingItem(onList.copy(updatedAt = 0L), ticked, picked).names())
    // An older app on the other phone sends the row back without the two names.
    val fromOldApp = onList.copy(nameEn = "", nameRu = "", neededQty = 400.0, updatedAt = 3L)
    assertEquals(names, FamilyMerge.mergeShoppingItem(onList.copy(updatedAt = 0L), ticked, fromOldApp).names())

    val stock = PantryItem("p", "butter", "Masło", "Масло", 200.0, "g", AisleCategory.DAIRY_EGGS.id, updatedAt = 0L, nameEn = "Butter", nameRu = "Сливочное масло")
    val merged = FamilyMerge.mergePantryItem(stock, stock.copy(quantity = 150.0, updatedAt = 1L), stock.copy(quantity = 100.0, nameEn = "", nameRu = "", updatedAt = 2L))
    assertEquals(names, merged.names())
  }
}

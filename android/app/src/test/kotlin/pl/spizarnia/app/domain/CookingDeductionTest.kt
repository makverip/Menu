package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.*

class CookingDeductionTest {

  private val recipe = Recipe(
    id = "r", titlePl = "Zupa", titleUk = "Суп", categoryId = "soup", timeMinutes = 30, baseServings = 2,
    ingredients = listOf(
      RecipeIngredient("carrot", "Marchew", "Морква", 2.0, "pcs"),
      RecipeIngredient("cheese", "Ser", "Сир", 100.0, "g"),
      RecipeIngredient("parsley", "Natka", "Петрушка", 1.0, "pack"),
      RecipeIngredient("onion", "Cebula", "Цибуля", 1.0, "pcs"),
      RecipeIngredient("milk", "Mleko", "Молоко", 200.0, "ml")
    ),
    stepsPl = listOf("Gotuj."), stepsUk = listOf("Варіть.")
  )

  private val pantry = listOf(
    PantryItem("p1", "carrot", "Marchew", "Морква", 5.0, "pcs", AisleCategory.VEG_FRUIT.id),
    PantryItem("p2", "cheese", "Ser", "Сир", 150.0, "g", AisleCategory.DAIRY_EGGS.id),
    // Parsley by weight against a pack in the recipe: different units.
    PantryItem("p3", "parsley", "Natka", "Петрушка", 30.0, "g", AisleCategory.VEG_FRUIT.id),
    // Not enough milk.
    PantryItem("p5", "milk", "Mleko", "Молоко", 100.0, "ml", AisleCategory.DAIRY_EGGS.id)
  )

  private fun eval(servings: Int = 2) = KitchenEngine.evaluateRecipe(recipe, pantry, emptyList(), servings)

  private fun cook(overrides: Map<String, Double> = emptyMap(), servings: Int = 2) =
    KitchenEngine.executeCookTransaction(
      recipe = recipe, servings = servings, pantry = pantry, shopping = emptyList(), storePromos = emptyList(),
      catalog = SeedCatalog.ingredients, addMissingToShopping = false, addDepletedToShopping = false,
      overrides = overrides
    )

  @Test
  fun `summary lines match the evaluation`() {
    val lines = CookingDeduction.lines(eval())
    val byKey = lines.associateBy { it.key }
    assertEquals(2.0, byKey.getValue("carrot").defaultTake, 1e-9)
    assertEquals(100.0, byKey.getValue("cheese").defaultTake, 1e-9)
    assertEquals(150.0, byKey.getValue("cheese").maxTake, 1e-9)
    val parsley = byKey.getValue("parsley")
    assertTrue(parsley.approx)
    assertEquals(0.0, parsley.defaultTake, 1e-9)
    assertEquals(UnitCode.GRAM, parsley.unit)
    assertFalse(byKey.getValue("onion").adjustable)
    // Partial: all the milk there is goes.
    assertEquals(100.0, byKey.getValue("milk").defaultTake, 1e-9)
  }

  @Test
  fun `no overrides deducts exactly what the summary shows`() {
    val lines = CookingDeduction.lines(eval())
    val tx = cook()
    val after = tx.nextPantry.associateBy { it.id }
    for (line in lines) {
      val item = line.pantryItem ?: continue
      val left = after[item.id]?.quantity ?: 0.0
      assertEquals("line ${line.key}", item.quantity - line.defaultTake, left, 1e-9)
    }
    assertEquals(3, tx.deductedCount) // carrot, cheese, milk; parsley (other units) untouched
  }

  @Test
  fun `bread and garlic on the summary move by the slice and the clove`() {
    val toast = recipe.copy(
      ingredients = listOf(
        SeedCatalog.ri("bread", 1.0, UnitCode.SLICE),
        SeedCatalog.ri("garlic", 2.0, UnitCode.CLOVE),
        RecipeIngredient("carrot", "Marchew", "Морква", 2.0, "pcs")
      )
    )
    val shelf = pantry + listOf(
      PantryItem("p6", "bread", "Chleb", "Хліб", 1.0, "pcs", AisleCategory.GRAINS_BAKERY.id),
      PantryItem("p7", "garlic", "Czosnek", "Часник", 1.0, "pcs", AisleCategory.VEG_FRUIT.id)
    )
    val (bread, garlic, carrot) = CookingDeduction.lines(KitchenEngine.evaluateRecipe(toast, shelf, emptyList(), 2))
    assertEquals(0.06, bread.defaultTake, 1e-9)
    assertEquals("0,06 шт", CookingScaler.formatQty(bread.defaultTake, bread.unit, AppLanguage.UK))
    assertEquals("0,94 шт", CookingScaler.formatQty(bread.maxTake - bread.defaultTake, bread.unit, AppLanguage.UK))
    assertEquals(UnitCode.SLICE.factorToBase, CookingDeduction.step(bread), 1e-9)
    assertEquals(0.1, CookingDeduction.step(garlic), 1e-9)
    assertEquals(0.5, CookingDeduction.step(carrot), 1e-9)
  }

  @Test
  fun `scaled servings deduct the scaled amounts`() {
    val tx = cook(servings = 4)
    assertEquals(1.0, tx.nextPantry.first { it.id == "p1" }.quantity, 1e-9)
    assertNull(tx.nextPantry.firstOrNull { it.id == "p2" }) // 200 g needed, 150 g had
  }

  @Test
  fun `overrides - not used, used all, adjusted and manual for other units`() {
    val tx = cook(
      mapOf(
        "carrot" to 0.0, // not used
        "cheese" to 150.0, // used the whole piece
        "parsley" to 10.0, // manual, in the pantry's grams
        "milk" to 50.0 // used less
      )
    )
    val after = tx.nextPantry.associateBy { it.id }
    assertEquals(5.0, after.getValue("p1").quantity, 1e-9)
    assertNull(after["p2"])
    assertEquals(20.0, after.getValue("p3").quantity, 1e-9)
    assertEquals(50.0, after.getValue("p5").quantity, 1e-9)
    assertEquals(3, tx.deductedCount)
  }

  @Test
  fun `overrides are clamped to what the pantry holds`() {
    val tx = cook(mapOf("cheese" to 999.0, "carrot" to -3.0))
    val after = tx.nextPantry.associateBy { it.id }
    assertNull(after["p2"])
    assertEquals(5.0, after.getValue("p1").quantity, 1e-9)
  }

  @Test
  fun `only changed lines become overrides`() {
    val lines = CookingDeduction.lines(eval())
    val o = CookingDeduction.overrides(lines, mapOf("carrot" to 2.0, "cheese" to 120.0, "onion" to 1.0))
    assertEquals(mapOf("cheese" to 120.0), o)
  }

  @Test
  fun `missing products still go to the shopping list`() {
    val tx = KitchenEngine.executeCookTransaction(
      recipe = recipe, servings = 2, pantry = pantry, shopping = emptyList(), storePromos = emptyList(),
      catalog = SeedCatalog.ingredients, addMissingToShopping = true, addDepletedToShopping = false,
      overrides = mapOf("carrot" to 0.0)
    )
    val names = tx.nextShopping.map { it.ingredientId }
    assertTrue("onion" in names)
    assertTrue("milk" in names)
  }
}

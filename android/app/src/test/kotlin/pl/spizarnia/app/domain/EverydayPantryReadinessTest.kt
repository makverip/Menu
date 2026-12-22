package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.BuiltinRecipeCatalog
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.data.TestBuiltinCatalog
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeCategory
import pl.spizarnia.app.model.ReadinessLevel
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.UnitCode

/**
 * The promise the everyday catalog makes: a real half-empty Biedronka pantry must produce a usable
 * dinner list, not a wall of "brakuje 14 składników". The pantry below is a literal shopping trip —
 * a fillet, potatoes, eggs, butter, milk, pasta, rice, flour — and nothing exotic.
 */
class EverydayPantryReadinessTest {

  private var nextId = 0

  /** A pantry row for [ingredientId], named and filed from the canonical catalog. */
  private fun have(ingredientId: String, quantity: Double, unit: UnitCode): PantryItem {
    val c = SeedCatalog.ingredients.first { it.id == ingredientId }
    return PantryItem(
      id = "p${nextId++}",
      ingredientId = c.id,
      namePl = c.namePl,
      nameUk = c.nameUk,
      quantity = quantity,
      unitCode = unit.id,
      aisleId = c.aisle.id
    )
  }

  /** The user's actual pantry after one Biedronka run. */
  private fun biedronkaPantry(): List<PantryItem> = listOf(
    have("chicken_fillet", 1710.0, UnitCode.GRAM),
    have("potatoes", 2960.0, UnitCode.GRAM),
    have("eggs", 40.0, UnitCode.PCS),
    have("butter", 400.0, UnitCode.GRAM),
    have("milk", 4000.0, UnitCode.MILLILITER),
    have("pasta", 500.0, UnitCode.GRAM),
    have("rice", 2000.0, UnitCode.GRAM),
    have("flour", 2000.0, UnitCode.GRAM),
    have("bread", 2.0, UnitCode.PCS),
    have("tomatoes", 500.0, UnitCode.GRAM),
    have("salad_mix", 150.0, UnitCode.GRAM),
    have("mayo", 500.0, UnitCode.MILLILITER),
    have("sugar", 2000.0, UnitCode.GRAM),
    have("banana", 2020.0, UnitCode.GRAM),
    have("tomato_passata", 400.0, UnitCode.GRAM)
  )

  private fun recipe(
    id: String,
    category: RecipeCategory,
    vararg ingredients: Pair<String, Pair<Double, UnitCode>>
  ) = Recipe(
    id = id,
    titlePl = "Test $id",
    titleUk = "Тест $id",
    categoryId = category.id,
    timeMinutes = 20,
    baseServings = 2,
    ingredients = ingredients.map { (ingId, qty) ->
      RecipeIngredient(ingId, ingId, ingId, qty.first, qty.second.id)
    },
    stepsPl = listOf("Krok 1", "Krok 2"),
    stepsUk = listOf("Крок 1", "Крок 2")
  )

  // ==================== Assumed household staples ====================

  @Test
  fun `water salt and pepper never block a recipe the pantry can otherwise cook`() {
    val r = recipe(
      "t_staples",
      RecipeCategory.LUNCH_DINNER,
      "rice" to (200.0 to UnitCode.GRAM),
      "water" to (500.0 to UnitCode.MILLILITER),
      "salt" to (6.0 to UnitCode.GRAM),
      "black_pepper" to (2.0 to UnitCode.GRAM)
    )
    // Only rice is in the pantry; water, salt and pepper are assumed present in every kitchen.
    val pantry = listOf(have("rice", 1000.0, UnitCode.GRAM))

    val eval = KitchenEngine.evaluateRecipe(r, pantry, emptyList())

    assertEquals("staples must not count as missing", 0, eval.missingCount)
    assertEquals(ReadinessLevel.READY, eval.readiness)
    assertEquals(100, eval.matchPercent)
  }

  @Test
  fun `a pantry with no salt row at all still reads READY`() {
    val r = recipe(
      "t_salt_only",
      RecipeCategory.LUNCH_DINNER,
      "chicken_fillet" to (400.0 to UnitCode.GRAM),
      "salt" to (4.0 to UnitCode.GRAM),
      "black_pepper" to (2.0 to UnitCode.GRAM)
    )
    val eval = KitchenEngine.evaluateRecipe(r, biedronkaPantry(), emptyList())

    assertEquals(ReadinessLevel.READY, eval.readiness)
    assertEquals(0, eval.missingCount)
  }

  // ==================== Frying-fat substitution ====================

  @Test
  fun `butter in the pantry stands in for a spoon of frying oil`() {
    val r = recipe(
      "t_oil_to_butter",
      RecipeCategory.LUNCH_DINNER,
      "chicken_fillet" to (400.0 to UnitCode.GRAM),
      "oil" to (30.0 to UnitCode.MILLILITER)
    )
    val pantry = listOf(
      have("chicken_fillet", 600.0, UnitCode.GRAM),
      have("butter", 200.0, UnitCode.GRAM)
    )

    val eval = KitchenEngine.evaluateRecipe(r, pantry, emptyList())

    assertEquals(ReadinessLevel.READY, eval.readiness)
    assertEquals(0, eval.missingCount)
    val oilDetail = eval.details.first { it.recipeIngredient.ingredientId == "oil" }
    assertEquals("butter", oilDetail.pantryItem?.ingredientId)
  }

  @Test
  fun `oil in the pantry stands in for a knob of frying butter`() {
    val r = recipe(
      "t_butter_to_oil",
      RecipeCategory.LUNCH_DINNER,
      "potatoes" to (600.0 to UnitCode.GRAM),
      "butter" to (25.0 to UnitCode.GRAM)
    )
    val pantry = listOf(
      have("potatoes", 1000.0, UnitCode.GRAM),
      have("oil", 500.0, UnitCode.MILLILITER)
    )

    val eval = KitchenEngine.evaluateRecipe(r, pantry, emptyList())

    assertEquals(ReadinessLevel.READY, eval.readiness)
    assertEquals(0, eval.missingCount)
    val butterDetail = eval.details.first { it.recipeIngredient.ingredientId == "butter" }
    assertEquals("oil", butterDetail.pantryItem?.ingredientId)
  }

  @Test
  fun `deep-frying oil and dessert butter are not substitutable`() {
    val deepFry = recipe(
      "t_deep_fry",
      RecipeCategory.LUNCH_DINNER,
      "potatoes" to (600.0 to UnitCode.GRAM),
      "oil" to (500.0 to UnitCode.MILLILITER)
    )
    val deepFryEval = KitchenEngine.evaluateRecipe(
      deepFry,
      listOf(have("potatoes", 1000.0, UnitCode.GRAM), have("butter", 400.0, UnitCode.GRAM)),
      emptyList()
    )
    assertEquals("500 ml of oil is the dish, not a film on the pan", 1, deepFryEval.missingCount)

    val dessert = recipe(
      "t_dessert",
      RecipeCategory.SNACK,
      "flour" to (300.0 to UnitCode.GRAM),
      "butter" to (25.0 to UnitCode.GRAM)
    )
    val dessertEval = KitchenEngine.evaluateRecipe(
      dessert,
      listOf(have("flour", 1000.0, UnitCode.GRAM), have("oil", 500.0, UnitCode.MILLILITER)),
      emptyList()
    )
    assertEquals("no olej instead of masło in a dessert", 1, dessertEval.missingCount)
  }

  @Test
  fun `a stand-in fat too small to fry in does not count`() {
    val r = recipe(
      "t_scraps",
      RecipeCategory.LUNCH_DINNER,
      "chicken_fillet" to (400.0 to UnitCode.GRAM),
      "oil" to (30.0 to UnitCode.MILLILITER)
    )
    val pantry = listOf(
      have("chicken_fillet", 600.0, UnitCode.GRAM),
      have("butter", 5.0, UnitCode.GRAM)
    )

    assertEquals(1, KitchenEngine.evaluateRecipe(r, pantry, emptyList()).missingCount)
  }

  // ==================== The whole catalog against a real pantry ====================

  @Test
  fun `the real Biedronka pantry cooks at least 15 built-in recipes with nothing missing`() {
    val pantry = biedronkaPantry()
    val evals = BuiltinRecipeCatalog.withEverydayRecipes(TestBuiltinCatalog.catalog).recipes.map {
      KitchenEngine.evaluateRecipe(it, pantry, emptyList(), it.baseServings, SeedCatalog.ingredients)
    }
    val ready = evals.filter { it.readiness == ReadinessLevel.READY }

    for (e in ready) {
      assertEquals("READY must mean nothing missing: ${e.recipe.id}", 0, e.missingCount)
    }
    assertTrue(
      "Only ${ready.size} recipes are cookable from a real pantry: ${ready.map { it.recipe.id }}",
      ready.size >= 15
    )

    val chickenReady = ready.filter { e ->
      e.recipe.ingredients.any { it.ingredientId == "chicken_fillet" }
    }
    assertTrue(
      "Only ${chickenReady.size} chicken-fillet recipes are cookable: ${chickenReady.map { it.recipe.id }}",
      chickenReady.size >= 10
    )
  }
}

package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.RecipeCategory
import pl.spizarnia.app.model.UnitCode

class CustomRecipeBuilderTest {

  private val catalog = SeedCatalog.ingredients

  private fun draft(
    rows: List<DraftIngredient>,
    title: String = "Омлет",
    id: String? = null,
    shared: Boolean = false
  ) = CustomRecipeDraft(
    recipeId = id,
    title = title,
    category = RecipeCategory.BREAKFAST,
    timeMinutes = 15,
    servings = 2,
    ingredients = rows,
    stepsText = "Збити яйця\n\n  Смажити  ",
    sharedWithFamily = shared
  )

  @Test
  fun `typing part of a product name suggests catalog products in both languages`() {
    assertTrue(CustomRecipeBuilder.suggest("молок", catalog, AppLanguage.UK).any { it.id == "milk" })
    assertTrue(CustomRecipeBuilder.suggest("mlek", catalog, AppLanguage.PL).any { it.id == "milk" })
    assertTrue(CustomRecipeBuilder.suggest("м", catalog, AppLanguage.UK).isEmpty())
  }

  @Test
  fun `a row picked from the catalog keeps the catalog names in both languages`() {
    val rows = listOf(DraftIngredient("Молоко", "300", UnitCode.MILLILITER, ingredientId = "milk"))
    val ing = CustomRecipeBuilder.buildIngredients(rows, catalog).single()
    assertEquals("milk", ing.ingredientId)
    assertEquals("Mleko", ing.namePl)
    assertEquals("Молоко", ing.nameUk)
    assertEquals(300.0, ing.quantity, 1e-9)
    assertEquals("ml", ing.unitCode)
  }

  @Test
  fun `a typed exact name is still tied to the catalog, an unknown one stays free text`() {
    val rows = listOf(
      DraftIngredient("яйця", "3", UnitCode.PCS),
      DraftIngredient("Соус бабусі", "1,5", UnitCode.TBSP)
    )
    val (eggs, sauce) = CustomRecipeBuilder.buildIngredients(rows, catalog)
    assertEquals("eggs", eggs.ingredientId)
    assertNull(sauce.ingredientId)
    assertEquals("Соус бабусі", sauce.namePl)
    assertEquals(1.5, sauce.quantity, 1e-9)
  }

  @Test
  fun `rows without a name or a positive amount are dropped`() {
    val rows = listOf(
      DraftIngredient("", "100", UnitCode.GRAM),
      DraftIngredient("Сіль", "", UnitCode.GRAM),
      DraftIngredient("Цукор", "0", UnitCode.GRAM),
      DraftIngredient("Борошно", "abc", UnitCode.GRAM)
    )
    assertTrue(CustomRecipeBuilder.buildIngredients(rows, catalog).isEmpty())
    assertNull(CustomRecipeBuilder.build(draft(rows), null, catalog) { "custom-x" })
  }

  @Test
  fun `a new recipe gets a custom id, is a favourite and keeps the chosen audience`() {
    val rows = listOf(DraftIngredient("Яйця", "3", UnitCode.PCS, "eggs"))
    val recipe = CustomRecipeBuilder.build(draft(rows, shared = true), null, catalog) { "custom-1" }
    assertNotNull(recipe)
    recipe!!
    assertEquals("custom-1", recipe.id)
    assertTrue(recipe.isCustom && recipe.isFavorite && recipe.sharedWithFamily)
    assertEquals(listOf("Збити яйця", "Смажити"), recipe.stepsUk)
    assertEquals(recipe.stepsUk, recipe.stepsPl)
    assertEquals(RecipeCategory.BREAKFAST.id, recipe.categoryId)
  }

  @Test
  fun `editing keeps the id, favourite mark and photo, and changes the rest`() {
    val rows = listOf(DraftIngredient("Яйця", "3", UnitCode.PCS, "eggs"))
    val original = CustomRecipeBuilder.build(draft(rows), null, catalog) { "custom-1" }!!
      .copy(isFavorite = false, imageUrl = "file:///data/photo.jpg")
    val edited = CustomRecipeBuilder.build(
      draft(rows + DraftIngredient("Молоко", "100", UnitCode.MILLILITER, "milk"), title = "Омлет з молоком", id = "custom-1", shared = true),
      original,
      catalog
    ) { error("must not create a new id") }!!
    assertEquals("custom-1", edited.id)
    assertEquals(false, edited.isFavorite)
    assertEquals("file:///data/photo.jpg", edited.imageUrl)
    assertEquals("Омлет з молоком", edited.titleUk)
    assertEquals(2, edited.ingredients.size)
    assertTrue(edited.sharedWithFamily)
  }

  @Test
  fun `the editor reopens a recipe with its rows`() {
    val rows = listOf(DraftIngredient("Молоко", "250", UnitCode.MILLILITER, "milk"), DraftIngredient("Сода", "0.5", UnitCode.TSP))
    val recipe = CustomRecipeBuilder.build(draft(rows), null, catalog) { "custom-1" }!!
    val reopened = CustomRecipeBuilder.rowsOf(recipe, AppLanguage.PL)
    assertEquals(listOf("Mleko", "Сода"), reopened.map { it.name })
    assertEquals(listOf("250", "0.5"), reopened.map { it.qtyText })
    assertEquals(listOf("milk", null), reopened.map { it.ingredientId })
  }
}

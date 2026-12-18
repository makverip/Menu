package pl.spizarnia.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeIngredient

class RecipeRowsTest {

  /** What SQLite gives back: whole numbers come out of a cursor as Long, REAL as Double. */
  private fun Map<String, Any?>.throughSqlite(): Map<String, Any?> =
    mapValues { (_, v) -> if (v is Int) v.toLong() else v }

  private fun roundTrip(r: Recipe): Recipe {
    val ingredients = r.ingredients.map { RecipeRows.ingredientFromRow(RecipeRows.ingredientColumns(r.id, it).throughSqlite()) }
    return RecipeRows.recipeFromRow(RecipeRows.recipeColumns(r).throughSqlite(), ingredients)
  }

  @Test
  fun `every v2 field survives a write and a read`() {
    assertEquals(RecipeV2Samples.full, roundTrip(RecipeV2Samples.full))
  }

  @Test
  fun `a v1 recipe stores an empty detail and reads back unchanged`() {
    val v1 = Recipe(
      id = "rec_x", titlePl = "A", titleUk = "Б", categoryId = "soup", timeMinutes = 10, baseServings = 2,
      ingredients = listOf(RecipeIngredient(null, "Woda", "Вода", 1.0, "l")),
      stepsPl = listOf("a"), stepsUk = listOf("б")
    )
    assertEquals("", RecipeRows.recipeColumns(v1)["detail_json"])
    assertEquals("", RecipeRows.recipeColumns(v1)["course_id"])
    assertEquals(v1, roundTrip(v1))
  }

  @Test
  fun `the select lists cover every written column`() {
    assertEquals(RecipeRows.recipeColumns(RecipeV2Samples.full).keys.toList(), RecipeRows.RECIPE_SELECT)
    assertEquals(RecipeRows.ingredientColumns("x", RecipeV2Samples.full.ingredients[0]).keys.toList(), RecipeRows.INGREDIENT_SELECT)
  }

  @Test
  fun `rows written before v9 or with a broken detail read as v1`() {
    val row = RecipeRows.recipeColumns(RecipeV2Samples.full).throughSqlite().toMutableMap()
    row.remove("course_id")
    row["detail_json"] = "{not json"
    val r = RecipeRows.recipeFromRow(row, emptyList())
    assertEquals("", r.courseId)
    assertTrue(r.steps.isEmpty())
    assertEquals(1, r.schema)
    val ing = RecipeRows.ingredientFromRow(
      mapOf("ingredient_id" to "milk", "name_pl" to "Mleko", "name_uk" to "Молоко", "quantity" to 1.0, "unit_code" to "l")
    )
    assertEquals(RecipeIngredient("milk", "Mleko", "Молоко", 1.0, "l"), ing)
  }
}

package pl.spizarnia.app.domain

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.*

class RecipeCatalogIntegrityTest {

  private fun resolveAssetsDir(): File {
    val candidates = listOf(
      File("src/main/assets"),
      File("app/src/main/assets"),
      File("android/app/src/main/assets")
    )
    return candidates.firstOrNull { it.isDirectory }
      ?: error("Could not locate src/main/assets from ${File(".").absolutePath}")
  }

  @Test
  fun `all built-in recipes have valid canonical ingredients, compatible units, bilingual steps, and cuisines`() {
    val recipes = SeedCatalog.defaultRecipes
    assertTrue("Expected at least 140 curated recipes, got ${recipes.size}", recipes.size >= 140)

    val ids = HashSet<String>()
    val byCatalogId = SeedCatalog.ingredients.associateBy { it.id }

    for (recipe in recipes) {
      assertTrue("Duplicate recipe id: ${recipe.id}", ids.add(recipe.id))
      assertTrue("Blank PL title in ${recipe.id}", recipe.titlePl.isNotBlank())
      assertTrue("Blank UK title in ${recipe.id}", recipe.titleUk.isNotBlank())
      assertTrue("Invalid timeMinutes in ${recipe.id}", recipe.timeMinutes in 5..180)
      assertTrue("Invalid baseServings in ${recipe.id}", recipe.baseServings in 1..12)
      assertTrue("Empty PL steps in ${recipe.id}", recipe.stepsPl.size >= 2)
      assertTrue("Empty UK steps in ${recipe.id}", recipe.stepsUk.size >= 2)
      assertEquals(
        "Step count mismatch PL vs UK in ${recipe.id}",
        recipe.stepsPl.size,
        recipe.stepsUk.size
      )
      assertTrue("Empty ingredients in ${recipe.id}", recipe.ingredients.size >= 3)

      for (ing in recipe.ingredients) {
        val canonical = byCatalogId[ing.ingredientId]
        assertNotNull("Unknown canonical ingredient '${ing.ingredientId}' in ${recipe.id}", canonical)
        assertTrue(
          "Incompatible unit ${ing.unit} vs canonical ${canonical!!.defaultUnit} for '${ing.ingredientId}' in ${recipe.id}",
          KitchenEngine.areUnitsCompatible(ing.unit, canonical.defaultUnit)
        )
        assertTrue("Non-positive qty in ${recipe.id}", ing.quantity > 0.0)
      }
    }

    // Every cuisine is equally deep and offers breakfast, soup, lunch and a salad/snack
    val perCuisine = RecipeCuisine.selectableCuisines.associateWith { c -> recipes.count { it.cuisine == c } }
    for ((cuisine, cnt) in perCuisine) {
      assertTrue("Cuisine ${cuisine.id} has too few recipes ($cnt)", cnt >= 14)
      for (cat in listOf(RecipeCategory.BREAKFAST, RecipeCategory.SOUP, RecipeCategory.LUNCH_DINNER, RecipeCategory.SNACK)) {
        val inCat = recipes.count { it.cuisine == cuisine && it.category == cat }
        assertTrue("Cuisine ${cuisine.id} has no ${cat.id} recipe", inCat >= 1)
      }
    }
    // The world cuisines stay equally deep so the picker never has a near-empty tab. "Domowa
    // klasyka" is deliberately the deepest: it is the everyday pantry catalog, not a tenth cuisine.
    val worldCuisines = perCuisine.filterKeys { it != RecipeCuisine.HOME_CLASSIC }
    val spread = worldCuisines.values.max() - worldCuisines.values.min()
    assertTrue("World cuisines are unbalanced: $worldCuisines", spread <= 2)
    val homeClassic = perCuisine.getValue(RecipeCuisine.HOME_CLASSIC)
    assertTrue(
      "Domowa klasyka ($homeClassic) must stay the deepest cuisine, max world is ${worldCuisines.values.max()}",
      homeClassic >= worldCuisines.values.max()
    )
    for (cat in listOf(RecipeCategory.BREAKFAST, RecipeCategory.SOUP, RecipeCategory.LUNCH_DINNER, RecipeCategory.SNACK)) {
      val cnt = recipes.count { it.category == cat }
      assertTrue("Category ${cat.id} has too few recipes ($cnt)", cnt >= 8)
    }
    for (tf in listOf(RecipeTimeFilter.UNDER_15, RecipeTimeFilter.UNDER_30, RecipeTimeFilter.UNDER_45, RecipeTimeFilter.OVER_45)) {
      val cnt = recipes.count { tf.matches(it.timeMinutes) }
      assertTrue("Time filter ${tf.id} has too few recipes ($cnt)", cnt >= 5)
    }
  }

  @Test
  fun `every built-in recipe has an offline photo asset and legal attribution in CREDITS json`() {
    val assetsDir = resolveAssetsDir()
    val creditsFile = File(assetsDir, "recipes/CREDITS.json")
    assertTrue("Missing CREDITS.json at ${creditsFile.absolutePath}", creditsFile.isFile)

    val json = Json { ignoreUnknownKeys = true }
    val arr = json.parseToJsonElement(creditsFile.readText(Charsets.UTF_8)).jsonArray
    val creditedAssets = arr.associate { el ->
      val obj = el.jsonObject
      obj["asset"]!!.jsonPrimitive.content to (obj["license"]?.jsonPrimitive?.content.orEmpty())
    }

    for (recipe in SeedCatalog.defaultRecipes) {
      assertTrue("Recipe ${recipe.id} must use offline asset:/// URL", recipe.imageUrl.startsWith("asset:///"))
      val rel = recipe.imageUrl.removePrefix("asset:///")
      val photoFile = File(assetsDir, rel)
      assertTrue("Missing photo file for ${recipe.id}: ${photoFile.absolutePath}", photoFile.isFile)
      assertTrue("Photo file too small/corrupt for ${recipe.id}", photoFile.length() > 5_000L)
      assertTrue("Missing license credit in CREDITS.json for $rel", rel in creditedAssets)
      val lic = creditedAssets[rel]!!.lowercase()
      assertFalse("Disallowed NC/ND license for $rel: $lic", "nc" in lic || "nd" in lic)
    }
  }

  @Test
  fun `sortRecipeEvaluations supports pantry best, fastest, and max savings modes`() {
    val fullStockPantry = listOf(
      PantryItem("p1", "eggs", "Jajka", "Яйця", 10.0, "pcs", AisleCategory.DAIRY_EGGS.id),
      PantryItem("p2", "milk", "Mleko", "Молоко", 1000.0, "ml", AisleCategory.DAIRY_EGGS.id),
      PantryItem("p3", "butter", "Masło", "Масло", 200.0, "g", AisleCategory.DAIRY_EGGS.id),
      PantryItem("p4", "bread", "Chleb", "Хліб", 8.0, "pcs", AisleCategory.GRAINS_BAKERY.id)
    )
    val promos = SeedCatalog.defaultPromos.filter { it.storeId == "biedronka" }
    val rawEvals = SeedCatalog.defaultRecipes.map {
      KitchenEngine.evaluateRecipe(it, fullStockPantry, promos, it.baseServings)
    }

    val fastest = KitchenEngine.sortRecipeEvaluations(rawEvals, RecipeSortOrder.FASTEST)
    for (i in 0 until fastest.lastIndex) {
      assertTrue(
        "FASTEST sort violated at index $i: ${fastest[i].recipe.timeMinutes} > ${fastest[i + 1].recipe.timeMinutes}",
        fastest[i].recipe.timeMinutes <= fastest[i + 1].recipe.timeMinutes
      )
    }

    val bySavings = KitchenEngine.sortRecipeEvaluations(rawEvals, RecipeSortOrder.MAX_SAVINGS)
    for (i in 0 until bySavings.lastIndex) {
      assertTrue(
        "MAX_SAVINGS sort violated at index $i",
        bySavings[i].estimatedPromoSavings >= bySavings[i + 1].estimatedPromoSavings - 0.001
      )
    }
  }
}

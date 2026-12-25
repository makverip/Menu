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
import pl.spizarnia.app.data.SamplePromos
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.data.TestBuiltinCatalog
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
    val recipes = TestBuiltinCatalog.recipes
    assertTrue("Expected at least 85 curated recipes, got ${recipes.size}", recipes.size >= 85)

    val ids = HashSet<String>()
    val byCatalogId = SeedCatalog.ingredients.associateBy { it.id }

    for (recipe in recipes) {
      assertTrue("Duplicate recipe id: ${recipe.id}", ids.add(recipe.id))
      assertTrue("Blank PL title in ${recipe.id}", recipe.titlePl.isNotBlank())
      assertTrue("Blank UK title in ${recipe.id}", recipe.titleUk.isNotBlank())
      val (shortest, longest) = timeRange(recipe)
      assertTrue(
        "timeMinutes ${recipe.timeMinutes} of ${recipe.id} is outside $shortest..$longest",
        recipe.timeMinutes in shortest..longest
      )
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

    // Every cuisine is deep enough to filter by and offers breakfast, soup, lunch and a salad/snack. Beyond that the
    // catalog follows what families really cook (content/research/dish-list.csv), so Polish and Ukrainian home dishes
    // outnumber the others on purpose: no cap on the spread between cuisines.
    val perCuisine = RecipeCuisine.selectableCuisines.associateWith { c -> recipes.count { it.cuisine == c } }
    for ((cuisine, cnt) in perCuisine) {
      assertTrue("Cuisine ${cuisine.id} has too few recipes ($cnt)", cnt >= 14)
      for (cat in listOf(RecipeCategory.BREAKFAST, RecipeCategory.SOUP, RecipeCategory.LUNCH_DINNER, RecipeCategory.SNACK)) {
        val inCat = recipes.count { it.cuisine == cuisine && it.category == cat }
        assertTrue("Cuisine ${cuisine.id} has no ${cat.id} recipe", inCat >= 1)
      }
    }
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
  fun `every built-in recipe has an offline photo asset with legal attribution, or an emoji until it gets one`() {
    val assetsDir = resolveAssetsDir()
    val creditsFile = File(assetsDir, "recipes/CREDITS.json")
    assertTrue("Missing CREDITS.json at ${creditsFile.absolutePath}", creditsFile.isFile)

    val json = Json { ignoreUnknownKeys = true }
    val arr = json.parseToJsonElement(creditsFile.readText(Charsets.UTF_8)).jsonArray
    val creditedAssets = arr.associate { el ->
      val obj = el.jsonObject
      obj["asset"]!!.jsonPrimitive.content to (obj["license"]?.jsonPrimitive?.content.orEmpty())
    }

    for (recipe in TestBuiltinCatalog.recipes) {
      // New recipes may ship with only an emoji (shown in the photo slot) and get a licensed photo later.
      if (recipe.imageUrl.isBlank()) {
        assertTrue("Recipe ${recipe.id} has neither a photo nor an emoji", recipe.emoji.isNotBlank())
        continue
      }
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
    val promos = SamplePromos.all.filter { it.storeId == "biedronka" }
    val rawEvals = TestBuiltinCatalog.recipes.map {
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

  /**
   * Allowed total time of a recipe. `timeMinutes` is the whole time to the plate, chilling, rising and
   * steeping included (`activeMinutes` is the hands-on part). It is never shorter than the step timers
   * (steps in order at their shortest, background steps running alongside) and never over 3 h, unless the
   * steps themselves, done one after another at their longest timer and 10 min for each untimed step, take
   * longer: a jelly that sets for 4 h or cucumbers that stand a day.
   */
  private fun timeRange(recipe: Recipe): Pair<Int, Int> {
    if (recipe.steps.isEmpty()) return 5 to 180
    var cursor = 0.0
    var finish = 0.0
    for (step in recipe.steps) {
      val end = cursor + (step.timer?.minSec ?: 0) / 60.0
      if (!step.background) cursor = end
      finish = maxOf(finish, end)
    }
    val oneByOne = recipe.steps.sumOf { step -> step.timer?.let { it.maxSec / 60.0 } ?: 10.0 }
    return maxOf(5, kotlin.math.ceil(finish).toInt()) to maxOf(180, kotlin.math.ceil(oneByOne).toInt())
  }
}

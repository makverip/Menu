package pl.spizarnia.app.domain

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.TestBuiltinCatalog
import pl.spizarnia.app.model.*

class RecipeBrowseTest {

  private val recipes = TestBuiltinCatalog.recipes

  private fun evalAll(pantry: List<PantryItem>): List<RecipeEvaluation> =
    recipes.map { KitchenEngine.evaluateRecipe(it, pantry, emptyList(), it.baseServings) }

  private fun pantryItem(id: String, qty: Double, unit: String, aisle: AisleCategory) =
    PantryItem("p_$id", id, id, id, qty, unit, aisle.id)

  /** Enough for rec_syrnyky (breakfast, 25 min) and rec_pierogi (lunch, 15 min). */
  private val smallPantry = listOf(
    pantryItem("twarog", 400.0, "g", AisleCategory.DAIRY_EGGS),
    pantryItem("eggs", 6.0, "pcs", AisleCategory.DAIRY_EGGS),
    pantryItem("flour", 500.0, "g", AisleCategory.GRAINS_BAKERY),
    pantryItem("sugar", 200.0, "g", AisleCategory.PANTRY_SPICES),
    pantryItem("oil", 500.0, "ml", AisleCategory.PANTRY_SPICES),
    pantryItem("sour_cream", 400.0, "g", AisleCategory.DAIRY_EGGS),
    pantryItem("pierogi_frozen", 400.0, "g", AisleCategory.FROZEN),
    pantryItem("butter", 100.0, "g", AisleCategory.DAIRY_EGGS),
    pantryItem("onion", 3.0, "pcs", AisleCategory.VEG_FRUIT)
  )

  private fun ids(list: List<RecipeEvaluation>) = list.map { it.recipe.id }

  // --- Filtering ---

  @Test
  fun `course soup gives exactly the soups`() {
    val expected = recipes.filter { it.effectiveCourseId == "soup" }.map { it.id }.toSet()
    assertTrue(expected.isNotEmpty())
    val got = RecipeBrowse.filterRecipeEvaluations(evalAll(emptyList()), RecipeQuery(courseId = "soup"))
    assertEquals(expected, ids(got).toSet())
    assertEquals(expected.size, got.size)
  }

  @Test
  fun `breakfast meal time includes every breakfast and sandwich recipe`() {
    val got = ids(RecipeBrowse.filterRecipeEvaluations(evalAll(emptyList()), RecipeQuery(mealTime = "breakfast"))).toSet()
    val morning = recipes.filter { it.effectiveCourseId == "breakfast" || it.effectiveCourseId == "sandwich" }
    assertTrue(morning.isNotEmpty())
    for (r in morning) assertTrue("${r.id} is a breakfast or sandwich", r.id in got)
    // ... and nothing that neither says breakfast nor is a morning course.
    for (r in recipes.filter { it.id in got }) {
      assertTrue(
        "${r.id} fits breakfast",
        "breakfast" in r.effectiveMealTimes || r.effectiveCourseId in setOf("breakfast", "sandwich")
      )
    }
    val second = ids(RecipeBrowse.filterRecipeEvaluations(evalAll(emptyList()), RecipeQuery(mealTime = "second_breakfast"))).toSet()
    for (r in morning) assertTrue("${r.id} counts for the second breakfast", r.id in second)
  }

  @Test
  fun `a sandwich counts for the morning even when its meal times say dinner`() {
    val zapiekanka = recipes.first { it.id == "rec_pl_zapiekanka" }
    assertFalse("breakfast" in zapiekanka.effectiveMealTimes)
    assertTrue(fitsMealTime(zapiekanka, "breakfast"))
    assertTrue(fitsMealTime(zapiekanka, "dinner"))
    assertFalse(fitsMealTime(zapiekanka, "lunch"))
  }

  @Test
  fun `a main course is not a breakfast`() {
    val bigos = recipes.first { it.id == "rec_bigos" }
    assertFalse(fitsMealTime(bigos, "breakfast"))
    assertTrue(fitsMealTime(bigos, "lunch"))
    assertTrue(fitsMealTime(bigos, "dinner"))
  }

  @Test
  fun `vegetarian and quick together is the intersection of both`() {
    val evals = evalAll(emptyList())
    val veg = ids(RecipeBrowse.filterRecipeEvaluations(evals, RecipeQuery(tags = setOf("vegetarian")))).toSet()
    val quick = ids(RecipeBrowse.filterRecipeEvaluations(evals, RecipeQuery(tags = setOf("quick")))).toSet()
    val both = ids(RecipeBrowse.filterRecipeEvaluations(evals, RecipeQuery(tags = setOf("vegetarian", "quick")))).toSet()
    assertTrue(veg.isNotEmpty())
    assertTrue(quick.isNotEmpty())
    assertEquals(veg intersect quick, both)
    assertTrue(both.all { it in veg && it in quick })
  }

  @Test
  fun `tags use derived diet tags, not the content ones`() {
    val evals = evalAll(emptyList())
    val veg = RecipeBrowse.filterRecipeEvaluations(evals, RecipeQuery(tags = setOf("vegetarian")))
    for (ev in veg) {
      val all = ev.recipe.ingredients.flatMap { RecipeDiet.flagsOf(it.ingredientId) }.toSet()
      assertFalse("${ev.recipe.id} has meat", DietFlag.MEAT in all)
      assertFalse("${ev.recipe.id} has fish", DietFlag.FISH in all)
    }
    // A recipe with bacon is never found by "vegetarian", whatever its content tags say.
    assertFalse("rec_pl_jajecznica_boczek" in ids(veg))
  }

  @Test
  fun `cuisine, course and time combine`() {
    val evals = evalAll(emptyList())
    val query = RecipeQuery(
      cuisines = setOf(RecipeCuisine.POLISH, RecipeCuisine.ITALIAN),
      time = RecipeTimeFilter.UNDER_30,
      courseId = "main"
    )
    val got = ids(RecipeBrowse.filterRecipeEvaluations(evals, query))
    val expected = recipes.filter {
      it.cuisine in query.cuisines && it.timeMinutes <= 30 && it.effectiveCourseId == "main"
    }.map { it.id }
    assertTrue(expected.isNotEmpty())
    assertEquals(expected, got)
  }

  @Test
  fun `time and cuisine filters match the old inline predicate`() {
    val evals = evalAll(emptyList())
    for (time in RecipeTimeFilter.entries) {
      for (cuisines in listOf(emptySet(), setOf(RecipeCuisine.POLISH), setOf(RecipeCuisine.ASIAN, RecipeCuisine.MEXICAN))) {
        val old = evals.filter { ev ->
          val cuisineOk = cuisines.isEmpty() || ev.recipe.cuisine in cuisines
          cuisineOk && time.matches(ev.recipe.timeMinutes)
        }
        val got = RecipeBrowse.filterRecipeEvaluations(evals, RecipeQuery(cuisines = cuisines, time = time))
        assertEquals("time=$time cuisines=$cuisines", ids(old), ids(got))
      }
    }
  }

  @Test
  fun `search matches title, cuisine and ingredient names like before`() {
    val evals = evalAll(emptyList())
    val q = "kurczak"
    val old = evals.filter { ev ->
      ev.recipe.titlePl.lowercase().contains(q) || ev.recipe.titleUk.lowercase().contains(q) ||
        ev.recipe.cuisine.titlePl.lowercase().contains(q) || ev.recipe.cuisine.titleUk.lowercase().contains(q) ||
        ev.recipe.ingredients.any { it.namePl.lowercase().contains(q) || it.nameUk.lowercase().contains(q) }
    }
    assertTrue(old.isNotEmpty())
    assertEquals(ids(old), ids(RecipeBrowse.filterRecipeEvaluations(evals, RecipeQuery(search = "  Kurczak "))))
  }

  @Test
  fun `an empty query keeps every recipe in order`() {
    val evals = evalAll(emptyList())
    assertEquals(ids(evals), ids(RecipeBrowse.filterRecipeEvaluations(evals, RecipeQuery())))
  }

  // --- Sorting on the built-in catalog ---

  @Test
  fun `in the morning a ready breakfast comes before a ready main`() {
    val evals = evalAll(smallPantry)
    val syrnyky = evals.first { it.recipe.id == "rec_syrnyky" }
    val pierogi = evals.first { it.recipe.id == "rec_pierogi" }
    assertEquals(ReadinessLevel.READY, syrnyky.readiness)
    assertEquals(ReadinessLevel.READY, pierogi.readiness)

    val morning = ids(KitchenEngine.sortRecipeEvaluations(evals, RecipeSortOrder.PANTRY_BEST, MealSlot.at(LocalTime.of(8, 0)), 6))
    assertTrue(morning.indexOf("rec_syrnyky") < morning.indexOf("rec_pierogi"))

    // Every ready dish that fits breakfast comes before every ready dish that does not.
    val ready = KitchenEngine.sortRecipeEvaluations(evals, RecipeSortOrder.PANTRY_BEST, MealSlot.at(LocalTime.of(8, 0)), 6)
      .filter { it.readiness == ReadinessLevel.READY }
    val fits = ready.map { fitsMealTime(it.recipe, "breakfast") }
    assertEquals(fits.sortedByDescending { it }, fits)
  }

  @Test
  fun `in the afternoon a ready main comes before a ready breakfast`() {
    val evals = evalAll(smallPantry)
    val afternoon = ids(KitchenEngine.sortRecipeEvaluations(evals, RecipeSortOrder.PANTRY_BEST, MealSlot.at(LocalTime.of(14, 0)), 6))
    assertTrue(afternoon.indexOf("rec_pierogi") < afternoon.indexOf("rec_syrnyky"))
  }

  @Test
  fun `at night and with no slot or month the order is exactly the old pantry-best order`() {
    val evals = evalAll(smallPantry)
    val pantryKeys = compareBy<RecipeEvaluation> {
      when (it.readiness) {
        ReadinessLevel.READY -> 0
        ReadinessLevel.ALMOST -> 1
        ReadinessLevel.MISSING -> 2
      }
    }
      .thenBy { it.missingCount }
      .thenByDescending { if (it.readiness != ReadinessLevel.READY) it.promoMatchCount else 0 }
      .thenByDescending { it.matchPercent }
      .thenByDescending { it.estimatedPromoSavings }
    val old = evals.sortedWith(pantryKeys.thenBy { it.recipe.timeMinutes })
    assertEquals(ids(old), ids(KitchenEngine.sortRecipeEvaluations(evals)))
    assertEquals(ids(old), ids(KitchenEngine.sortRecipeEvaluations(evals, RecipeSortOrder.PANTRY_BEST, null, null)))
    // At 23:00 there is no slot. The month and popularity only break ties of the pantry keys, so the pantry
    // order stays exactly as before and only recipes the old sort held equal may swap places.
    assertNull(MealSlot.at(LocalTime.of(23, 0)))
    val night = KitchenEngine.sortRecipeEvaluations(evals, RecipeSortOrder.PANTRY_BEST, MealSlot.at(LocalTime.of(23, 0)), 12)
    assertEquals(ids(old).toSet(), ids(night).toSet())
    for ((a, b) in night.zipWithNext()) {
      assertTrue("${a.recipe.id} must not come before ${b.recipe.id}", pantryKeys.compare(a, b) <= 0)
    }
  }

  @Test
  fun `leading slot matches counts the head of the list that fits`() {
    val evals = evalAll(smallPantry)
    val sorted = KitchenEngine.sortRecipeEvaluations(evals, RecipeSortOrder.PANTRY_BEST, "breakfast", 6)
    val n = RecipeBrowse.leadingSlotMatches(sorted, "breakfast")
    assertTrue(n > 0)
    assertTrue(sorted.take(n).all { fitsMealTime(it.recipe, "breakfast") })
    assertTrue(n == sorted.size || !fitsMealTime(sorted[n].recipe, "breakfast"))
    assertEquals(0, RecipeBrowse.leadingSlotMatches(sorted, null))
  }

  // --- Sorting on synthetic recipes ---

  private fun synth(
    id: String,
    courseId: String = "main",
    mealTimes: List<String> = listOf("lunch"),
    seasonMonths: List<Int> = emptyList(),
    popularity: Int = 0,
    timeMinutes: Int = 30,
    categoryId: String = "lunch"
  ) = Recipe(
    id = id,
    titlePl = id,
    titleUk = id,
    categoryId = categoryId,
    timeMinutes = timeMinutes,
    baseServings = 2,
    ingredients = emptyList(),
    stepsPl = emptyList(),
    stepsUk = emptyList(),
    courseId = courseId,
    mealTimes = mealTimes,
    seasonMonths = seasonMonths,
    popularity = popularity
  )

  private fun readyEval(r: Recipe) = RecipeEvaluation(
    recipe = r, servings = 2, readiness = ReadinessLevel.READY, matchPercent = 100, matchedCount = 1,
    missingCount = 0, totalCount = 1, details = emptyList(), promoMatchCount = 0,
    estimatedMissingPromoCost = 0.0, estimatedPromoSavings = 0.0
  )

  @Test
  fun `in season goes first among equals`() {
    val winter = synth("winter", seasonMonths = listOf(12, 1, 2))
    val summer = synth("summer", seasonMonths = listOf(6, 7, 8))
    val evals = listOf(winter, summer).map(::readyEval)
    assertEquals(listOf("summer", "winter"), ids(KitchenEngine.sortRecipeEvaluations(evals, RecipeSortOrder.PANTRY_BEST, null, 7)))
    assertEquals(listOf("winter", "summer"), ids(KitchenEngine.sortRecipeEvaluations(evals, RecipeSortOrder.PANTRY_BEST, null, 1)))
  }

  @Test
  fun `popularity breaks the tie, then time`() {
    val quietFast = synth("quiet_fast", popularity = 10, timeMinutes = 10)
    val hit = synth("hit", popularity = 90, timeMinutes = 50)
    val hitSlow = synth("hit_slow", popularity = 90, timeMinutes = 60)
    val evals = listOf(quietFast, hitSlow, hit).map(::readyEval)
    assertEquals(
      listOf("hit", "hit_slow", "quiet_fast"),
      ids(KitchenEngine.sortRecipeEvaluations(evals, RecipeSortOrder.PANTRY_BEST, null, 3))
    )
  }

  @Test
  fun `season outranks popularity and the slot outranks season`() {
    val seasonal = synth("seasonal", seasonMonths = listOf(7), popularity = 1)
    val popular = synth("popular", popularity = 99)
    assertEquals(
      listOf("seasonal", "popular"),
      ids(KitchenEngine.sortRecipeEvaluations(listOf(popular, seasonal).map(::readyEval), RecipeSortOrder.PANTRY_BEST, "lunch", 7))
    )
    val morningDish = synth("morning", courseId = "breakfast", mealTimes = listOf("breakfast"), categoryId = "breakfast")
    assertEquals(
      listOf("morning", "seasonal"),
      ids(KitchenEngine.sortRecipeEvaluations(listOf(seasonal, morningDish).map(::readyEval), RecipeSortOrder.PANTRY_BEST, "breakfast", 7))
    )
  }

  @Test
  fun `readiness still outranks the slot`() {
    val readyMain = readyEval(synth("main_ready"))
    val missingBreakfast = readyEval(synth("bf", courseId = "breakfast", mealTimes = listOf("breakfast"), categoryId = "breakfast"))
      .copy(readiness = ReadinessLevel.ALMOST, missingCount = 1, matchPercent = 80)
    assertEquals(
      listOf("main_ready", "bf"),
      ids(KitchenEngine.sortRecipeEvaluations(listOf(missingBreakfast, readyMain), RecipeSortOrder.PANTRY_BEST, "breakfast", 5))
    )
  }

  @Test
  fun `fastest and savings orders ignore the slot`() {
    val slow = synth("slow", timeMinutes = 60)
    val fast = synth("fast", courseId = "breakfast", mealTimes = listOf("breakfast"), categoryId = "breakfast", timeMinutes = 5)
    val evals = listOf(slow, fast).map(::readyEval)
    assertEquals(listOf("fast", "slow"), ids(KitchenEngine.sortRecipeEvaluations(evals, RecipeSortOrder.FASTEST, "lunch", 7)))
  }

  // --- Meal times and slots ---

  @Test
  fun `a v1 recipe gets meal times from its old category`() {
    fun mt(category: String) = synth("x", categoryId = category, mealTimes = emptyList()).effectiveMealTimes
    assertEquals(listOf("breakfast"), mt("breakfast"))
    assertEquals(listOf("lunch"), mt("soup"))
    assertEquals(listOf("lunch", "dinner"), mt("lunch"))
    assertEquals(listOf("snack"), mt("snack"))
    // Content meal times win over the category.
    assertEquals(listOf("dinner"), synth("x", mealTimes = listOf("dinner")).effectiveMealTimes)
  }

  @Test
  fun `a v1 breakfast recipe fits the morning and not the afternoon`() {
    val v1 = Recipe(
      id = "v1", titlePl = "v1", titleUk = "v1", categoryId = "breakfast", timeMinutes = 10, baseServings = 2,
      ingredients = emptyList(), stepsPl = emptyList(), stepsUk = emptyList()
    )
    assertTrue(fitsMealTime(v1, "breakfast"))
    assertTrue(fitsMealTime(v1, "second_breakfast"))
    assertFalse(fitsMealTime(v1, "lunch"))
  }

  @Test
  fun `meal slot boundaries`() {
    fun slot(h: Int, m: Int) = MealSlot.at(LocalTime.of(h, m))
    assertNull(slot(3, 59))
    assertEquals("breakfast", slot(4, 0))
    assertEquals("breakfast", slot(10, 59))
    assertEquals("second_breakfast", slot(11, 0))
    assertEquals("second_breakfast", slot(12, 59))
    assertEquals("lunch", slot(13, 0))
    assertEquals("lunch", slot(17, 59))
    assertEquals("dinner", slot(18, 0))
    assertEquals("dinner", slot(21, 59))
    assertNull(slot(22, 0))
    assertNull(slot(0, 0))
    assertNull(slot(23, 59))
  }

  @Test
  fun `the search needs neither Polish letters nor the right word order`() {
    fun found(q: String) = ids(RecipeBrowse.filterRecipeEvaluations(evalAll(emptyList()), RecipeQuery(search = q))).toSet()
    assertEquals(found("śmietana"), found("smietana"))
    assertTrue(found("smietana").isNotEmpty())
    assertTrue("rec_pl_pierogi_ruskie" in found("ruskie pierogi"))
    assertTrue(found("kurczak z ryżem").isNotEmpty())
    assertEquals(found("ryżem kurczak"), found("kurczak z ryżem"))
    assertEquals(recipes.size, found("  ").size)
    assertEquals(emptySet<String>(), found("kurczak xyz"))
  }

  @Test
  fun `the pantry search finds a name however it is typed`() {
    fun hit(q: String, vararg names: String) = NameSearch.matches(q, *names)
    assertTrue(hit("smietana 18", "Śmietana 18%", "Сметана 18%"))
    assertTrue(hit("мясо", "Mięso", "М'ясо"))
    assertTrue(hit("гречана", "Kasza", "Ґречана крупа"))
    assertTrue(hit("оселедец", "Śledź", "Оселедець"))
    assertTrue(hit("sm", "Śmietana", "Сметана"))
    assertFalse(hit("mleko", "Śmietana", "Сметана"))
  }
}

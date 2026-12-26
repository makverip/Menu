package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.EverydayHomeRecipes
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.data.TestBuiltinCatalog
import pl.spizarnia.app.model.*

class RecipeDietTest {

  private fun ing(id: String?, optional: Boolean = false) = RecipeIngredient(
    ingredientId = id,
    namePl = id ?: "coś",
    nameUk = id ?: "щось",
    quantity = 1.0,
    unitCode = UnitCode.PCS.id,
    optional = optional
  )

  private fun recipe(
    vararg ingredients: RecipeIngredient,
    tags: List<String> = emptyList(),
    steps: List<RecipeStep> = emptyList()
  ) = Recipe(
    id = "r_test",
    titlePl = "Test",
    titleUk = "Тест",
    categoryId = "lunch",
    timeMinutes = 20,
    baseServings = 2,
    ingredients = ingredients.toList(),
    stepsPl = listOf("—"),
    stepsUk = listOf("—"),
    tags = tags,
    steps = steps
  )

  private fun flags(id: String) = RecipeDiet.flagsOf(id)

  @Test
  fun `tricky products carry the right flags`() {
    assertEquals(setOf(DietFlag.EGG), flags("mayo"))
    assertEquals(setOf(DietFlag.DAIRY, DietFlag.RENNET), flags("pesto"))
    assertEquals(setOf(DietFlag.GLUTEN), flags("soy_sauce"))
    assertEquals(setOf(DietFlag.GLUTEN), flags("oatmeal"))
    assertEquals(setOf(DietFlag.GLUTEN), flags("zurek_starter"))
    for (id in listOf("breadcrumbs", "bread", "rolls", "tortilla", "flour", "pasta")) {
      assertTrue("$id has gluten", DietFlag.GLUTEN in flags(id))
    }
    assertTrue(DietFlag.GLUTEN in flags("gnocchi"))
    assertEquals(setOf(DietFlag.GLUTEN, DietFlag.UNSURE), flags("pierogi_frozen"))
    assertEquals(setOf(DietFlag.MEAT, DietFlag.GLUTEN, DietFlag.UNSURE), flags("sausage"))
    // Cold cuts often carry milk protein or wheat fibre: meat, and no allergy claim either way.
    assertEquals(setOf(DietFlag.MEAT, DietFlag.UNSURE), flags("bacon_ham"))
    assertEquals(setOf(DietFlag.MEAT), flags("chicken_fillet"))
    assertEquals(setOf(DietFlag.GLUTEN), flags("corn_tortilla"))
    assertEquals(setOf(DietFlag.GLUTEN), flags("baking_powder"))
    assertEquals(setOf(DietFlag.DAIRY), flags("margarine"))
    assertEquals(setOf(DietFlag.GLUTEN, DietFlag.DAIRY), flags("gyros_seasoning"))
    assertEquals(setOf(DietFlag.ANIMAL_OTHER), flags("honey"))
    assertEquals(setOf(DietFlag.MEAT), flags("gelatin"))
    assertEquals(setOf(DietFlag.UNSURE), flags("curry_paste_spice"))
    assertEquals(setOf(DietFlag.FISH), flags("tuna_canned"))
    assertEquals(setOf(DietFlag.FISH), flags("salmon_fish"))
    for (id in listOf("butter", "cream_30", "sour_cream", "kefir", "yogurt", "twarog", "cottage_cheese", "cream_cheese", "feta_cheese", "mozzarella", "hard_cheese", "milk")) {
      assertEquals("$id is dairy", setOf(DietFlag.DAIRY), flags(id))
    }
    assertEquals(setOf(DietFlag.EGG), flags("eggs"))
    for (id in listOf("coconut_milk", "cocoa", "sugar", "salt", "black_pepper", "oil", "ketchup", "pickles", "sauerkraut", "olives", "sesame", "walnuts", "canned_beans", "canned_tomatoes", "tomato_passata", "chickpeas", "rice", "buckwheat", "rice_noodles", "cornmeal")) {
      assertEquals("$id has no flags", emptySet<DietFlag>(), flags(id))
    }
  }

  @Test
  fun `calf rennet cheese is not vegetarian, and hidden dairy, gluten and stock block their claims`() {
    for (id in listOf("parmesan", "pesto")) {
      assertFalse(id, "vegetarian" in RecipeDiet.derivedTags(recipe(ing("pasta"), ing(id))))
    }
    assertFalse("lactose_free" in RecipeDiet.derivedTags(recipe(ing("herring_fish"), ing("onion"))))
    val horseradish = RecipeDiet.derivedTags(recipe(ing("beetroot"), ing("horseradish")))
    assertTrue("vegetarian" in horseradish)
    assertFalse("vegan" in horseradish)
    assertFalse("lactose_free" in horseradish)
    val stock = RecipeDiet.derivedTags(recipe(ing("chicken_stock"), ing("rice")))
    assertFalse("gluten_free" in stock)
    assertFalse("lactose_free" in stock)
    // Udon and chow mein are wheat noodles: no product that answers to those names is gluten free.
    for (name in listOf("udon", "удон", "локшина удон", "chow mein")) {
      val matches = SeedCatalog.ingredients.filter { c -> name in c.aliases }
      assertTrue("nothing answers to $name", matches.isNotEmpty())
      for (c in matches) assertTrue("${c.id} for $name", DietFlag.GLUTEN in flags(c.id))
    }
  }

  @Test
  fun `unknown and missing ids are unsure`() {
    assertEquals(setOf(DietFlag.UNSURE), RecipeDiet.flagsOf(null))
    assertEquals(setOf(DietFlag.UNSURE), RecipeDiet.flagsOf(""))
    assertEquals(setOf(DietFlag.UNSURE), RecipeDiet.flagsOf("no_such_product"))
  }

  @Test
  fun `every product of the catalog has flags and the aisle defaults hold`() {
    for (c in SeedCatalog.ingredients) {
      val f = RecipeDiet.flagsOf(c.id)
      when (c.aisle) {
        AisleCategory.MEAT_FISH -> assertTrue("${c.id} meat or fish", DietFlag.MEAT in f || DietFlag.FISH in f)
        AisleCategory.VEG_FRUIT -> assertTrue("${c.id} plain produce", f.isEmpty())
        else -> Unit
      }
    }
  }

  @Test
  fun `a plain vegetable dish is vegetarian, vegan, gluten free and dairy free`() {
    val tags = RecipeDiet.derivedTags(recipe(ing("potatoes"), ing("onion"), ing("oil"), ing("salt")))
    assertEquals(setOf("vegetarian", "vegan", "gluten_free", "lactose_free"), tags)
  }

  @Test
  fun `one unknown ingredient removes every diet tag`() {
    assertEquals(emptySet<String>(), RecipeDiet.derivedTags(recipe(ing("potatoes"), ing(null))))
    assertEquals(emptySet<String>(), RecipeDiet.derivedTags(recipe(ing("potatoes"), ing("not_in_catalog"))))
  }

  @Test
  fun `an optional bacon still makes a dish not vegetarian`() {
    val tags = RecipeDiet.derivedTags(recipe(ing("potatoes"), ing("bacon_ham", optional = true)))
    assertFalse("vegetarian" in tags)
    assertFalse("vegan" in tags)
    assertFalse("gluten_free" in tags)
    assertFalse("lactose_free" in tags)
  }

  @Test
  fun `pancakes with baking powder stay vegetarian`() {
    val tags = RecipeDiet.derivedTags(recipe(ing("flour"), ing("milk"), ing("eggs"), ing("baking_powder")))
    assertTrue("vegetarian" in tags)
    assertFalse("gluten_free" in tags)
  }

  @Test
  fun `with structured steps a stale content oven tag gives way to the steps`() {
    val stove = recipe(
      ing("potatoes"),
      tags = listOf("oven", "kids"),
      steps = listOf(RecipeStep(id = "s1", tools = listOf("pot")))
    )
    val tags = RecipeDiet.effectiveTags(stove)
    assertFalse("oven" in tags)
    assertTrue("no_oven" in tags)
    assertTrue("kids" in tags)
    // A text-only recipe keeps the content tag: nothing else can tell.
    assertTrue("oven" in RecipeDiet.effectiveTags(recipe(ing("potatoes"), tags = listOf("oven"))))
  }

  @Test
  fun `honey is vegetarian but not vegan`() {
    val tags = RecipeDiet.derivedTags(recipe(ing("oatmeal"), ing("honey")))
    assertTrue("vegetarian" in tags)
    assertFalse("vegan" in tags)
    // Oats are never claimed gluten free.
    assertFalse("gluten_free" in tags)
  }

  @Test
  fun `dairy and eggs are vegetarian but neither vegan nor lactose free as the case may be`() {
    val withEggs = RecipeDiet.derivedTags(recipe(ing("eggs"), ing("oil")))
    assertTrue("vegetarian" in withEggs)
    assertFalse("vegan" in withEggs)
    assertTrue("lactose_free" in withEggs)
    val withMilk = RecipeDiet.derivedTags(recipe(ing("milk"), ing("rice")))
    assertTrue("vegetarian" in withMilk)
    assertFalse("vegan" in withMilk)
    assertFalse("lactose_free" in withMilk)
    assertTrue("gluten_free" in withMilk)
  }

  @Test
  fun `frozen pierogi are never vegetarian`() {
    val tags = RecipeDiet.derivedTags(recipe(ing("pierogi_frozen"), ing("onion")))
    assertFalse("vegetarian" in tags)
    assertFalse("vegan" in tags)
    assertFalse("gluten_free" in tags)
  }

  @Test
  fun `a diet tag set by content is ignored, other content tags stay`() {
    val meat = recipe(
      ing("chicken_fillet"),
      tags = listOf("vegetarian", "vegan", "gluten_free", "lactose_free", "light", "high_protein", "kids")
    )
    val tags = RecipeDiet.effectiveTags(meat)
    assertFalse("vegetarian" in tags)
    assertFalse("vegan" in tags)
    assertTrue("gluten_free" in tags) // chicken alone really is gluten free; it is derived, not trusted
    assertTrue("lactose_free" in tags)
    assertTrue("light" in tags)
    assertTrue("high_protein" in tags)
    assertTrue("kids" in tags)
  }

  @Test
  fun `a content diet tag does not survive when the ingredients do not support it`() {
    val r = recipe(ing("flour"), ing("butter"), tags = listOf("gluten_free", "lactose_free", "vegan"))
    val tags = RecipeDiet.effectiveTags(r)
    assertFalse("gluten_free" in tags)
    assertFalse("lactose_free" in tags)
    assertFalse("vegan" in tags)
    assertTrue("vegetarian" in tags)
  }

  @Test
  fun `oven and no_oven come from the structured steps`() {
    val oven = recipe(ing("potatoes"), steps = listOf(RecipeStep(id = "s1", oven = OvenSetting(200))))
    assertTrue("oven" in RecipeDiet.derivedTags(oven))
    assertFalse("no_oven" in RecipeDiet.derivedTags(oven))

    val byTool = recipe(ing("potatoes"), steps = listOf(RecipeStep(id = "s1"), RecipeStep(id = "s2", tools = listOf("oven"))))
    assertTrue("oven" in RecipeDiet.derivedTags(byTool))

    val stove = recipe(ing("potatoes"), steps = listOf(RecipeStep(id = "s1", tools = listOf("pot"))))
    assertTrue("no_oven" in RecipeDiet.derivedTags(stove))
    assertFalse("oven" in RecipeDiet.derivedTags(stove))

    val textOnly = recipe(ing("potatoes"))
    val tags = RecipeDiet.derivedTags(textOnly)
    assertFalse("oven" in tags)
    assertFalse("no_oven" in tags)
  }

  @Test
  fun `a recipe without ingredients gets no diet claim`() {
    assertEquals(emptySet<String>(), RecipeDiet.derivedTags(recipe()))
  }

  @Test
  fun `every ingredient of the built-in recipes has an explicit entry`() {
    val ids = TestBuiltinCatalog.recipes.flatMap { r -> r.ingredients.map { it.ingredientId } }
    for (id in ids.toSet()) {
      assertTrue("Built-in recipes use $id, which RecipeDiet does not list explicitly", RecipeDiet.hasExplicitFlags(id))
    }
  }

  @Test
  fun `no built-in recipe is vegetarian while holding meat or fish`() {
    for (r in TestBuiltinCatalog.recipes) {
      val derived = RecipeDiet.effectiveTags(r)
      val all = r.ingredients.flatMap { RecipeDiet.flagsOf(it.ingredientId) }.toSet()
      if ("vegetarian" in derived) {
        assertFalse("${r.id} is vegetarian but has meat", DietFlag.MEAT in all)
        assertFalse("${r.id} is vegetarian but has fish", DietFlag.FISH in all)
        assertFalse("${r.id} is vegetarian but has an unsure product", DietFlag.UNSURE in all)
      }
      if ("vegan" in derived) {
        assertTrue("${r.id} vegan implies vegetarian", "vegetarian" in derived)
        assertFalse(DietFlag.DAIRY in all || DietFlag.EGG in all || DietFlag.ANIMAL_OTHER in all)
      }
      // Whatever the content says, a recipe tagged vegetarian by hand with meat inside is corrected.
      if (r.tags.contains("vegetarian") && DietFlag.MEAT in all) assertFalse("vegetarian" in derived)
    }
  }

  @Test
  fun `bakery sweets and cheeses do not claim what they may hold`() {
    for (id in listOf("croissant", "brioche_buns", "garlic_baguette", "sweet_bun", "paczek_donut", "gingerbread_cookies")) {
      assertTrue(id, flags(id).containsAll(setOf(DietFlag.GLUTEN, DietFlag.DAIRY, DietFlag.EGG)))
    }
    for (id in listOf("puff_pastry", "burger_buns", "hotdog_buns", "rolls", "bread", "breadcrumbs", "croutons", "crackers")) {
      val tags = RecipeDiet.derivedTags(recipe(ing(id)))
      assertTrue(id, "vegetarian" in tags)
      assertFalse(id, "lactose_free" in tags || "vegan" in tags)
    }
    for (id in listOf("blue_cheese", "smoked_cheese")) assertFalse(id, "vegetarian" in RecipeDiet.derivedTags(recipe(ing(id))))
  }

  @Test
  fun `a recipe with nothing but text gets its oven tag from the words`() {
    fun tags(pl: String, uk: String = "—", content: List<String> = emptyList()) =
      RecipeDiet.effectiveTags(recipe(ing("potatoes"), tags = content).copy(stepsPl = listOf(pl), stepsUk = listOf(uk)))
    assertTrue("oven" in tags("Piecz 40 minut w 200°C."))
    assertTrue("oven" in tags("Wstaw do gorącego piekarnika."))
    assertTrue("oven" in tags("—", "Запікайте 20 хвилин."))
    assertTrue("no_oven" in tags("Pokrój pieczarki i smaż na maśle.", "Печіть млинці на сковороді."))
    assertEquals(setOf("oven"), tags("Upiecz jak zwykle.", content = listOf("oven")).filterTo(HashSet()) { it.endsWith("oven") })
    for (r in EverydayHomeRecipes.all) {
      assertTrue(r.id, RecipeDiet.effectiveTags(r).count { it == "oven" || it == "no_oven" } == 1)
    }
  }
}

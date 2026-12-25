package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.*

/** Whether the pantry is enough for a dish, what is taken off it, and what the list then asks for. */
class PantryAmountsTest {

  private fun ing(id: String, qty: Double, unit: String, key: String = "", scaling: String = RecipeIngredient.SCALING_LINEAR) =
    RecipeIngredient(id, id, id, qty, unit, key = key, scaling = scaling)

  private fun dish(vararg lines: RecipeIngredient, id: String = "dish") = Recipe(
    id = id, titlePl = id, titleUk = id, categoryId = "main", timeMinutes = 20, baseServings = 2,
    ingredients = lines.toList(), stepsPl = listOf("Gotuj."), stepsUk = listOf("Варіть.")
  )

  private fun row(rowId: String, id: String, qty: Double, unit: String) =
    PantryItem(rowId, id, id, id, qty, unit, AisleCategory.VEG_FRUIT.id)

  private fun eval(recipe: Recipe, pantry: List<PantryItem>, servings: Int = 2) =
    KitchenEngine.evaluateRecipe(recipe, pantry, emptyList(), servings)

  private fun cook(recipe: Recipe, pantry: List<PantryItem>, overrides: Map<String, Double> = emptyMap(), servings: Int = 2) =
    KitchenEngine.executeCookTransaction(
      recipe = recipe, servings = servings, pantry = pantry, shopping = emptyList(), storePromos = emptyList(),
      catalog = SeedCatalog.ingredients, addMissingToShopping = false, addDepletedToShopping = false, overrides = overrides
    )

  private val threeEggs = dish(
    ing("eggs", 1.0, "pcs", "eggs_dough"), ing("eggs", 1.0, "pcs", "eggs_filling"), ing("eggs", 1.0, "pcs", "eggs_top")
  )

  @Test
  fun `one egg is not enough for three lines of an egg each`() {
    val e = eval(threeEggs, listOf(row("p", "eggs", 1.0, "pcs")))
    assertEquals(1, e.missingCount) // one product to buy, however many lines name it
    assertEquals(2.0, e.details.sumOf { it.missingQty }, 0.001)
    assertFalse(e.readiness == ReadinessLevel.READY)
    assertEquals(0, eval(threeEggs, listOf(row("p", "eggs", 3.0, "pcs"))).missingCount)
  }

  @Test
  fun `every line of one product is taken off the pantry`() {
    val tx = cook(threeEggs, listOf(row("p", "eggs", 10.0, "pcs")))
    assertEquals(7.0, tx.nextPantry.single().quantity, 0.001)
    val lines = CookingDeduction.lines(eval(threeEggs, listOf(row("p", "eggs", 10.0, "pcs"))))
    assertEquals(3, lines.map { it.key }.toSet().size)
  }

  @Test
  fun `a line of the cook's own recipe that repeats a product keeps a key of its own`() {
    val twice = dish(ing("milk", 100.0, "ml"), ing("milk", 200.0, "ml"))
    val pantry = listOf(row("p", "milk", 1000.0, "ml"))
    val lines = CookingDeduction.lines(eval(twice, pantry))
    assertEquals(2, lines.map { it.key }.toSet().size)
    // "Not used" on the first one leaves the second alone.
    assertEquals(800.0, cook(twice, pantry, mapOf(lines[0].key to 0.0)).nextPantry.single().quantity, 0.001)
  }

  @Test
  fun `two rows of one product count together`() {
    val flour = dish(ing("flour", 500.0, "g"))
    val pantry = listOf(row("a", "flour", 300.0, "g"), row("b", "flour", 1.0, "kg"))
    assertEquals(0, eval(flour, pantry).missingCount)
    val left = cook(flour, pantry).nextPantry
    assertEquals(800.0, left.sumOf { KitchenEngine.toBaseUnit(it.quantity, it.unit) }, 0.001)
  }

  @Test
  fun `a kilo of onions is enough for a dish that counts them`() {
    val soup = dish(ing("onion", 2.0, "pcs"))
    val kilo = listOf(row("p", "onion", 1.0, "kg"))
    val e = eval(soup, kilo)
    assertEquals(0, e.missingCount)
    val line = CookingDeduction.lines(e).single()
    assertTrue(line.isEstimate)
    // Two onions of about 120 g, and the kilo stays a kilo row.
    val left = cook(soup, kilo).nextPantry.single()
    assertEquals("kg", left.unitCode)
    assertEquals(0.76, left.quantity, 0.01)
  }

  @Test
  fun `an amount that is not scaled stays the same for more people`() {
    val cake = dish(ing("eggs", 2.0, "pcs", scaling = "fixed"))
    assertEquals(0, eval(cake, listOf(row("p", "eggs", 2.0, "pcs")), servings = 8).missingCount)
  }

  // ------------------------------------------------------------------ which dish asked for what

  private val curry = dish(ing("chicken_fillet", 400.0, "g"), id = "curry")
  private val salad = dish(ing("chicken_fillet", 300.0, "g"), id = "salad")

  private fun DishNeeds.addAll(recipe: Recipe, list: List<ShoppingItem>) =
    addMissing(eval(recipe, emptyList()), list, emptyList(), SeedCatalog.ingredients)

  private fun grams(list: List<ShoppingItem>) = list.sumOf { KitchenEngine.toBaseUnit(it.neededQty, it.unit) }

  @Test
  fun `two dishes add up on the list, and the same dish asked for twice does not`() {
    val one = DishNeeds().addAll(curry, emptyList())
    assertEquals(400.0, grams(one.shopping), 0.01)
    val again = one.needs.addAll(curry, one.shopping)
    assertEquals(400.0, grams(again.shopping), 0.01)
    assertEquals(0, again.addedCount)
    val both = again.needs.addAll(salad, again.shopping)
    assertEquals(700.0, grams(both.shopping), 0.01)
    assertEquals(1, both.shopping.size)
  }

  @Test
  fun `taking one dish back leaves what the other one needs`() {
    val one = DishNeeds().addAll(curry, emptyList())
    val both = one.needs.addAll(salad, one.shopping)
    val e = eval(salad, emptyList())
    assertTrue(both.needs.isOnList(e, e.details.single(), both.shopping))
    val less = both.needs.remove(e, e.details.single(), both.shopping, emptyList(), SeedCatalog.ingredients)
    assertEquals(400.0, grams(less.shopping), 0.01)
    assertNull(less.gone)
    assertFalse(less.needs.isOnList(e, e.details.single(), less.shopping))
    val c = eval(curry, emptyList())
    val none = less.needs.remove(c, c.details.single(), less.shopping, emptyList(), SeedCatalog.ingredients)
    assertTrue(none.shopping.isEmpty())
    assertEquals(less.shopping.single().id, none.gone?.id)
  }

  @Test
  fun `several lines of one product are one row to buy`() {
    val r = DishNeeds().addMissing(eval(threeEggs, emptyList()), emptyList(), emptyList(), SeedCatalog.ingredients)
    assertEquals(3.0, r.shopping.single().neededQty, 0.001)
    assertEquals(1, r.addedCount)
  }

  @Test
  fun `a ticked row is in the basket and the dish asks for another one`() {
    val one = DishNeeds().addAll(curry, emptyList())
    val bought = one.shopping.map { it.copy(isChecked = true) }
    val more = one.needs.addAll(curry, bought)
    assertEquals(2, more.shopping.size)
    assertEquals(400.0, more.shopping.first { it.isChecked }.neededQty, 0.01)
  }

  @Test
  fun `what the dishes asked for survives a restart`() {
    val needs = DishNeeds().addAll(curry, emptyList()).needs
    assertEquals(needs, DishNeeds.decode(DishNeeds.encode(needs)))
    assertEquals(DishNeeds(), DishNeeds.decode("not json"))
  }

  // ------------------------------------------------------------------ prices

  @Test
  fun `five pieces of butter are priced as five packs`() {
    val butter = SeedCatalog.ingredient("butter")!!
    fun list(qty: Double) = listOf(ShoppingItem("s", "butter", "Masło", "Масло", qty, "pcs", butter.aisle.id))
    val one = KitchenEngine.estimateShoppingBasket(list(1.0), emptyList(), SeedCatalog.ingredients).estimatedTotalPln
    val five = KitchenEngine.estimateShoppingBasket(list(5.0), emptyList(), SeedCatalog.ingredients).estimatedTotalPln
    assertEquals(one * 5, five, 0.01)
  }
}

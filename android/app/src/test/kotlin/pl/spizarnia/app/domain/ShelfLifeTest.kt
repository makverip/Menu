package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.UnitCode

class ShelfLifeTest {

  private val catalog = SeedCatalog.ingredients.associateBy { it.id }

  private fun item(id: String, qty: Double? = null, unit: UnitCode? = null): PantryItem {
    val c = catalog.getValue(id)
    return PantryItem(
      id = "p-$id",
      ingredientId = id,
      namePl = c.namePl,
      nameUk = c.nameUk,
      quantity = qty ?: c.typicalPackQty,
      unitCode = (unit ?: c.defaultUnit).id,
      aisleId = c.aisle.id
    )
  }

  private fun ask(id: String, qty: Double? = null, unit: UnitCode? = null, household: Int = 2): Int {
    val it = item(id, qty, unit)
    val profile = ShelfLife.profileFor(it.ingredientId, it.namePl, it.nameUk, it.aisle)
    return PantryCheckup.askAfterDays(it, profile, catalog[id], household)
  }

  @Test
  fun `no product is listed in two classes`() {
    val seen = HashMap<String, String>()
    for (c in ShelfLife.classes) for (id in c.ids) {
      val earlier = seen.put(id, c.key)
      assertTrue("$id is in both $earlier and ${c.key}", earlier == null)
    }
  }

  @Test
  fun `every class names only catalog products`() {
    val unknown = ShelfLife.classes.flatMap { c -> c.ids.filter { it !in catalog }.map { "${c.key}:$it" } }
    assertTrue("not in the catalog: $unknown", unknown.isEmpty())
  }

  @Test
  fun `every catalog product has its own place in the table`() {
    val notInTable = catalog.values
      .filter { ShelfLife.levelFor(it.id, it.namePl, it.nameUk, it.aisle) != 1 }
      .map { it.id }
    assertTrue("only the aisle default or a keyword covers: $notInTable", notInTable.isEmpty())
  }

  @Test
  fun `a hand-typed product falls back to its words and then its aisle`() {
    assertEquals(
      ShelfProfileCheck.MILK_DAYS,
      ShelfLife.profileFor(null, "Mleko owsiane barista", "", AisleCategory.PANTRY_SPICES).shelfDays
    )
    val unknown = ShelfLife.profileFor(null, "Dziwny produkt", "Дивний продукт", AisleCategory.GRAINS_BAKERY)
    assertEquals(20.0, unknown.useDays, 1e-9)
    assertEquals(3, ShelfLife.levelFor(null, "Dziwny produkt", "Дивний продукт", AisleCategory.GRAINS_BAKERY))
  }

  @Test
  fun `the table gives the agreed first-question days`() {
    assertEquals(5, ask("milk"))
    assertEquals(10, ask("eggs"))
    assertEquals(12, ask("butter"))
    assertEquals(12, ask("pasta"))
    assertEquals(21, ask("potatoes"))
    assertEquals(10, ask("hard_cheese"))
    assertEquals(68, ask("oil"))
    assertEquals(270, ask("salt"))
  }

  @Test
  fun `a long-lasting sauce is asked about much later than milk or eggs`() {
    assertTrue(ask("ketchup", 1000.0, UnitCode.MILLILITER) > ask("eggs"))
    assertTrue(ask("eggs") > ask("milk"))
  }

  @Test
  fun `a sauce scales with the amount per litre`() {
    assertEquals(90, ask("ketchup", 1000.0, UnitCode.MILLILITER))
    assertEquals(90, ask("ketchup", 1.0, UnitCode.LITER))
    assertEquals(45, ask("ketchup", 500.0, UnitCode.MILLILITER))
    assertEquals(23, ask("ketchup", 250.0, UnitCode.MILLILITER))
    assertEquals(9, ask("ketchup", 100.0, UnitCode.MILLILITER))
  }

  @Test
  fun `a bigger stock lasts longer but never past the shelf life`() {
    // three litres of milk: 3 × 3 days of use, but milk is only good for a week
    assertEquals(7, ask("milk", 3000.0, UnitCode.MILLILITER))
    // two kilos of rice last twice as long as the 400 g pack
    assertTrue(ask("rice", 800.0, UnitCode.GRAM) > ask("rice", 400.0, UnitCode.GRAM))
  }

  @Test
  fun `a bigger household finishes things sooner`() {
    assertTrue(ask("rice", household = 4) < ask("rice", household = 2))
    assertTrue(ask("rice", household = 1) > ask("rice", household = 2))
  }

  @Test
  fun `a question is never asked sooner than two days`() {
    assertTrue(ask("milk", 50.0, UnitCode.MILLILITER, household = 5) >= 2)
  }

  @Test
  fun `spices and household goods are not pushed`() {
    assertFalse(ShelfLife.profileFor("salt", "", "", AisleCategory.PANTRY_SPICES).push)
    assertFalse(ShelfLife.profileFor("toilet_paper", "", "", AisleCategory.HOUSEHOLD).push)
    assertTrue(ShelfLife.profileFor("milk", "", "", AisleCategory.DAIRY_EGGS).push)
  }

  private object ShelfProfileCheck { const val MILK_DAYS = 7 }
}

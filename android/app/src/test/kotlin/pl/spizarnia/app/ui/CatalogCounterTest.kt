package pl.spizarnia.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.model.*

/** What the pantry's catalogue counts and which row it adds to. */
class CatalogCounterTest {
  private val kilo = CatalogItemVariant(
    key = "c:flour", sourceKind = CatalogSourceKind.CANONICAL_GENERIC, ingredientId = "flour", namePl = "Mąka", nameUk = "Борошно",
    aisle = AisleCategory.GRAINS_BAKERY, packQty = 1.0, packUnit = UnitCode.KILOGRAM
  )

  private fun row(id: String, qty: Double, unit: String) =
    PantryItem(id, "flour", "Mąka", "Борошно", qty, unit, AisleCategory.GRAINS_BAKERY.id)

  private fun state(vararg rows: PantryItem) = KitchenUiState(pantry = rows.toList(), activeCatalogTarget = CatalogTarget.PANTRY)

  private fun plus(s: KitchenUiState) = s.copy(pantry = KitchenEngine.mergeIntoPantry(s.pantry, row("new", kilo.packQty, kilo.packUnit.id)))

  @Test
  fun `a pack is added to what is there and the counter shows it`() {
    val before = state(row("a", 300.0, "g"))
    assertEquals(1, before.catalogPackCount(kilo))
    val after = plus(before)
    assertEquals(1300.0, after.pantry.single().quantity, 0.001)
    assertEquals(2, after.catalogPackCount(kilo))
    assertEquals(3, plus(after).catalogPackCount(kilo))
  }

  @Test
  fun `an amount in other units keeps its own row`() {
    val after = plus(state(row("a", 3.0, "pack")))
    assertEquals(listOf(3.0, 1.0), after.pantry.map { it.quantity })
    assertEquals("new", after.findCatalogPantryMatch(kilo)!!.id)
    assertEquals(1, after.catalogPackCount(kilo))
  }
}

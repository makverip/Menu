package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.ShoppingItem

class ListUndoTest {

  private fun item(id: String, qty: Double) = PantryItem(id, id, id, id, qty, "g", "dry", updatedAt = 1)
  private fun buy(id: String, qty: Double, checked: Boolean = false) =
    ShoppingItem(id, id, id, id, qty, "g", "dry", isChecked = checked, updatedAt = 1)

  @Test
  fun `without other changes the lists are as before`() {
    val before = listOf(item("flour", 500.0), item("sugar", 100.0))
    val after = listOf(item("flour", 300.0))
    val back = ListUndo.pantry(after, before, after, at = 9)
    assertEquals(mapOf("flour" to 500.0, "sugar" to 100.0), back.associate { it.id to it.quantity })
  }

  @Test
  fun `what the family changed meanwhile stays`() {
    val before = listOf(item("flour", 500.0), item("rice", 200.0))
    val after = listOf(item("flour", 300.0), item("rice", 200.0))
    val now = listOf(item("flour", 250.0), item("milk", 1.0)) // 50 g used, rice finished, milk bought
    val back = ListUndo.pantry(now, before, after, at = 9)
    assertEquals(mapOf("flour" to 450.0, "milk" to 1.0), back.associate { it.id to it.quantity })
  }

  @Test
  fun `a purchase the action added goes, one it topped up shrinks back`() {
    val before = listOf(buy("flour", 100.0))
    val after = listOf(buy("flour", 300.0), buy("sugar", 50.0))
    val now = after + buy("milk", 1.0)
    val back = ListUndo.shopping(now, before, after, at = 9)
    assertEquals(mapOf("flour" to 100.0, "milk" to 1.0), back.associate { it.id to it.neededQty })
  }

  @Test
  fun `a purchase added while the same one is in the cart is a row of its own`() {
    val merged = KitchenEngine.mergeIntoShopping(listOf(buy("a", 1.0, checked = true)), buy("a", 2.0).copy(id = "new"), emptyList(), emptyList())
    assertEquals(2, merged.size)
    assertTrue(merged.first { it.id == "a" }.isChecked)
  }

  @Test
  fun `the date of the next question comes back with the product`() {
    val before = listOf(item("flour", 500.0).copy(remindAfter = 10))
    val after = listOf(item("flour", 300.0).copy(remindAfter = 70))
    val back = ListUndo.pantry(after, before, after, at = 9)
    assertEquals(listOf(before.single().copy(updatedAt = 9)), back)
  }

  @Test
  fun `what the dish asked for is forgotten, what another dish asked for since stays`() {
    val soup = DishNeed(100.0, 100.0, "WEIGHT")
    val before = DishNeeds(mapOf("flour" to mapOf("soup" to soup), "salt" to mapOf("soup" to soup)))
    val after = DishNeeds(before.rows + ("flour" to mapOf("soup" to soup, "cake" to soup)) + ("sugar" to mapOf("cake" to soup)))
    val now = DishNeeds(after.rows + ("sugar" to mapOf("cake" to soup, "tea" to soup)))
    val back = ListUndo.needs(now, before, after)
    assertEquals(before.rows + ("sugar" to now.rows.getValue("sugar")), back.rows)
    assertEquals(before, ListUndo.needs(after, before, after))
  }
}

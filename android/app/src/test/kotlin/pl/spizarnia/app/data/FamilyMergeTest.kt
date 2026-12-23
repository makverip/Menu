package pl.spizarnia.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.ShoppingItem

class FamilyMergeTest {

  private fun pantry(id: String, qty: Double = 1.0, unit: String = "l", at: Long = 100L, name: String = id) =
    PantryItem(
      id = id,
      ingredientId = null,
      namePl = name,
      nameUk = name,
      quantity = qty,
      unitCode = unit,
      aisleId = "dairy",
      updatedAt = at
    )

  private fun shopping(id: String, qty: Double = 1.0, checked: Boolean = false, at: Long = 100L) =
    ShoppingItem(
      id = id,
      ingredientId = null,
      namePl = id,
      nameUk = id,
      neededQty = qty,
      unitCode = "szt",
      aisleId = "dairy",
      isChecked = checked,
      updatedAt = at
    )

  private fun recipe(id: String, title: String = id, minutes: Int = 10) =
    Recipe(
      id = id,
      titlePl = title,
      titleUk = title,
      categoryId = "dinner",
      timeMinutes = minutes,
      baseServings = 2,
      ingredients = listOf(RecipeIngredient(null, "woda", "вода", 1.0, "l")),
      stepsPl = listOf("Gotuj"),
      stepsUk = listOf("Вари"),
      isCustom = true
    )

  @Test
  fun `items added on either phone are both kept`() {
    val base = listOf(pantry("milk"))
    val local = base + pantry("eggs")
    val remote = base + pantry("bread")
    val merged = FamilyMerge.mergePantry(base, local, remote)
    assertEquals(listOf("milk", "eggs", "bread"), merged.map { it.id })
  }

  @Test
  fun `an item deleted on another phone disappears here`() {
    val base = listOf(pantry("milk"), pantry("eggs"))
    val merged = FamilyMerge.mergePantry(base, local = base, remote = listOf(pantry("milk")))
    assertEquals(listOf("milk"), merged.map { it.id })
  }

  @Test
  fun `an item deleted here does not come back from a phone that never touched it`() {
    val base = listOf(pantry("milk"), pantry("eggs"))
    val merged = FamilyMerge.mergePantry(base, local = listOf(pantry("milk")), remote = base)
    assertEquals(listOf("milk"), merged.map { it.id })
  }

  @Test
  fun `a deletion wins over an edit made on the other phone`() {
    val base = listOf(pantry("milk", qty = 1.0))
    val merged = FamilyMerge.mergePantry(base, local = emptyList(), remote = listOf(pantry("milk", qty = 0.5, at = 200L)))
    assertTrue(merged.isEmpty())
  }

  @Test
  fun `an edit on only one side is taken as is`() {
    val base = listOf(pantry("milk", qty = 1.0))
    val remoteEdit = pantry("milk", qty = 0.4, at = 200L)
    // Old data without a stock time gets its last edit filled in; nothing else changes.
    val expected = listOf(remoteEdit.copy(stockedAt = 200L))
    assertEquals(expected, FamilyMerge.mergePantry(base, base, listOf(remoteEdit)))
    assertEquals(expected, FamilyMerge.mergePantry(base, listOf(remoteEdit), base))
  }

  @Test
  fun `pantry amounts both phones used add up`() {
    val base = listOf(pantry("milk", qty = 1.0))
    val local = listOf(pantry("milk", qty = 0.8, at = 200L)) // poured 0.2 l here
    val remote = listOf(pantry("milk", qty = 0.7, at = 300L)) // 0.3 l on the other phone
    val merged = FamilyMerge.mergePantry(base, local, remote).single()
    assertEquals(0.5, merged.quantity, 1e-9)
    assertEquals(300L, merged.updatedAt)
  }

  @Test
  fun `the same new amount on both phones is not counted twice`() {
    val base = listOf(pantry("milk", qty = 1.0))
    val both = listOf(pantry("milk", qty = 0.0, at = 200L))
    assertEquals(0.0, FamilyMerge.mergePantry(base, both, both).single().quantity, 1e-9)
  }

  @Test
  fun `amounts never go below zero and a unit change is not summed`() {
    val base = listOf(pantry("milk", qty = 1.0))
    val usedUp = FamilyMerge.mergePantry(
      base,
      listOf(pantry("milk", qty = 0.2, at = 200L)),
      listOf(pantry("milk", qty = 0.1, at = 150L))
    ).single()
    assertEquals(0.0, usedUp.quantity, 1e-9)

    val unitChanged = FamilyMerge.mergePantry(
      base,
      listOf(pantry("milk", qty = 500.0, unit = "ml", at = 300L)),
      listOf(pantry("milk", qty = 0.5, at = 200L))
    ).single()
    assertEquals(500.0, unitChanged.quantity, 1e-9)
    assertEquals("ml", unitChanged.unitCode)
  }

  @Test
  fun `different fields changed on two phones are both kept`() {
    val base = listOf(shopping("milk", qty = 1.0))
    val local = listOf(shopping("milk", qty = 1.0, checked = true, at = 200L))
    val remote = listOf(shopping("milk", qty = 3.0, at = 300L))
    val merged = FamilyMerge.mergeShopping(base, local, remote).single()
    assertTrue(merged.isChecked)
    assertEquals(3.0, merged.neededQty, 1e-9)
  }

  @Test
  fun `a field both phones changed goes to the newer edit`() {
    val base = listOf(shopping("milk", qty = 1.0))
    val older = listOf(shopping("milk", qty = 2.0, at = 200L))
    val newer = listOf(shopping("milk", qty = 5.0, at = 300L))
    assertEquals(5.0, FamilyMerge.mergeShopping(base, older, newer).single().neededQty, 1e-9)
    assertEquals(5.0, FamilyMerge.mergeShopping(base, newer, older).single().neededQty, 1e-9)
  }

  @Test
  fun `first sync with no base keeps both sides and the newer copy of shared ids`() {
    val local = listOf(pantry("milk", qty = 2.0, at = 300L), pantry("mine"))
    val remote = listOf(pantry("milk", qty = 1.0, at = 200L), pantry("theirs"))
    val merged = FamilyMerge.mergePantry(emptyList(), local, remote)
    assertEquals(setOf("milk", "mine", "theirs"), merged.map { it.id }.toSet())
    assertEquals(2.0, merged.first { it.id == "milk" }.quantity, 1e-9)
  }

  @Test
  fun `once merged, the remote copy becomes the base and merging again changes nothing`() {
    val base = listOf(pantry("milk", qty = 1.0), pantry("eggs"))
    val local = listOf(pantry("milk", qty = 0.8, at = 200L), pantry("salt"))
    val remote = listOf(pantry("milk", qty = 0.7, at = 300L), pantry("eggs"), pantry("bread"))
    val once = FamilyMerge.mergePantry(base, local, remote)
    assertEquals(setOf("milk", "salt", "bread"), once.map { it.id }.toSet())
    // The next round compares against the copy just merged, so the delta is not applied twice.
    val again = FamilyMerge.mergePantry(remote, once, remote)
    assertTrue(FamilyMerge.sameItems(once, again) { it.id })
  }

  @Test
  fun `recipes merge per field and a recipe added on another phone arrives`() {
    val base = listOf(recipe("custom-1", title = "Zupa", minutes = 10))
    val local = listOf(recipe("custom-1", title = "Zupa", minutes = 25))
    val remote = listOf(recipe("custom-1", title = "Zupa pomidorowa", minutes = 10), recipe("custom-2"))
    val merged = FamilyMerge.mergeRecipes(base, local, remote)
    assertEquals(listOf("custom-1", "custom-2"), merged.map { it.id })
    assertEquals("Zupa pomidorowa", merged[0].titlePl)
    assertEquals(25, merged[0].timeMinutes)
  }

  private fun clock(id: String, stocked: Long, remindAfter: Long = 0L, snoozes: Int = 0, qty: Double = 1.0, at: Long = 100L) =
    pantry(id, qty = qty, at = at).copy(stockedAt = stocked, remindAfter = remindAfter, snoozeCount = snoozes)

  @Test
  fun `the reminder clock fields survive a merge`() {
    val base = listOf(clock("milk", stocked = 50))
    val local = listOf(clock("milk", stocked = 50, remindAfter = 900, snoozes = 1, at = 200))
    val remote = listOf(clock("milk", stocked = 50, qty = 0.5, at = 150))
    val merged = FamilyMerge.mergePantry(base, local, remote).single()
    assertEquals(900L, merged.remindAfter)
    assertEquals(1, merged.snoozeCount)
    assertEquals(50L, merged.stockedAt)
    assertEquals(0.5, merged.quantity, 1e-9)
  }

  @Test
  fun `a restock on one phone cancels the still-have answer given on the other`() {
    val base = listOf(clock("milk", stocked = 50))
    val snoozedElsewhere = listOf(clock("milk", stocked = 50, remindAfter = 900, snoozes = 2, at = 200))
    val restockedHere = listOf(clock("milk", stocked = 700, qty = 2.0, at = 700))
    val merged = FamilyMerge.mergePantry(base, restockedHere, snoozedElsewhere).single()
    assertEquals(700L, merged.stockedAt)
    assertEquals(0L, merged.remindAfter)
    assertEquals(0, merged.snoozeCount)
  }

  @Test
  fun `items from before the reminder clock get their last edit as stock time`() {
    val merged = FamilyMerge.mergePantry(emptyList(), listOf(pantry("old", at = 321)), emptyList()).single()
    assertEquals(321L, merged.stockedAt)
  }

  @Test
  fun `order alone is not a change`() {
    val a = listOf(pantry("a"), pantry("b"))
    assertTrue(FamilyMerge.sameItems(a, a.reversed()) { it.id })
    assertFalse(FamilyMerge.sameItems(a, listOf(pantry("a"), pantry("b", qty = 2.0))) { it.id })
    assertFalse(FamilyMerge.sameItems(a, a.take(1)) { it.id })
  }
}

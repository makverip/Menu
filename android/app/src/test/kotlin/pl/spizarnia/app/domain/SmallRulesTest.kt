package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.FamilyCode
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.UnitCode

class SmallRulesTest {

  @Test
  fun `a number that belongs to the name is not an amount`() {
    for (name in listOf("Mąka typ 500", "Kawa 3 w 1", "Кава 3 в 1", "Mąka 500")) {
      assertEquals(name to null, ProductSearchEngine.parseNaturalInput(name))
    }
    assertEquals("Cola" to (3.0 to UnitCode.LITER), ProductSearchEngine.parseNaturalInput("Cola 2x1,5 l"))
    assertEquals("ryż" to (500.0 to UnitCode.GRAM), ProductSearchEngine.parseNaturalInput("ryż 500 gr"))
    assertEquals("рис" to (500.0 to UnitCode.GRAM), ProductSearchEngine.parseNaturalInput("рис 500 гр"))
    assertEquals("Mleko" to (1.5 to UnitCode.LITER), ProductSearchEngine.parseNaturalInput("Mleko, 1,5 l"))
  }

  @Test
  fun `a word for the shelf life counts from its beginning`() {
    fun days(name: String, aisle: AisleCategory = AisleCategory.PANTRY_SPICES) = ShelfLife.profileFor(null, name, name, aisle).shelfDays
    assertEquals(5, days("гриби лісові"))
    assertEquals(730, days("przyprawa do mięsa"))
    assertEquals(365, days("куркума"))
    assertEquals(null, days("karma z kurczakiem", AisleCategory.HOUSEHOLD))
    assertEquals(3, days("курка домашня"))
    assertEquals(3, days("udko z kurczaka"))
    assertEquals(2, days("ryba wędzona"))
    assertEquals(30, days("ser żółty"))
    assertEquals(14, days("winogrona", AisleCategory.VEG_FRUIT))
  }

  @Test
  fun `what is left after cooking is asked about later`() {
    val rice = SeedCatalog.ingredients.first { it.id == "rice" }
    val catalog = mapOf(rice.id to rice)
    val now = 1_000 * PantryCheckup.DAY_MS
    val bought = PantryItem(
      id = "p", ingredientId = rice.id, namePl = rice.namePl, nameUk = rice.nameUk, quantity = 400.0, unitCode = "g",
      aisleId = rice.aisle.id, stockedAt = now - 20 * PantryCheckup.DAY_MS
    )
    val left = bought.copy(quantity = 200.0)
    assertTrue(PantryCheckup.due(listOf(left), now, 2, catalog).isNotEmpty())
    val rested = PantryCheckup.afterUse(listOf(bought), listOf(left), now, 2, catalog)
    assertTrue(PantryCheckup.due(rested, now, 2, catalog).isEmpty())
    assertTrue(PantryCheckup.due(rested, now + 60 * PantryCheckup.DAY_MS, 2, catalog).isNotEmpty())
    // Nothing used, nothing put off.
    assertEquals(listOf(bought), PantryCheckup.afterUse(listOf(bought), listOf(bought), now, 2, catalog))
  }

  @Test
  fun `a pasted family code is put right as far as it can be`() {
    assertEquals("ABCD-EFGH-JKMN", FamilyCode.typed(" abcd-efgh-jkmn "))
    assertTrue(FamilyCode.isValid(FamilyCode.typed("АВCD-ЕFGН-JКМN")))
    assertTrue(FamilyCode.isMistyped("AB0"))
    assertTrue(!FamilyCode.isMistyped("ABCD-EF"))
  }
}

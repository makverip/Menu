package pl.spizarnia.app.data

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.ShoppingItem

class FamilyPayloadTest {

  private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

  @Test
  fun `values every app fills in by itself are left out and read back the same`() {
    val pantry = listOf(
      PantryItem("a", null, "Mleko", "Молоко", 1.0, "l", "dairy", updatedAt = 5),
      PantryItem("b", "x", "Ser", "Сир", 0.0, "g", "dairy", updatedAt = 5, stockedAt = 4, remindAfter = 3, snoozeCount = 2)
    )
    val shopping = listOf(
      ShoppingItem("s", null, "Chleb", "Хліб", 1.0, "szt", "bakery", updatedAt = 5),
      ShoppingItem("t", null, "Sól", "Сіль", 1.0, "szt", "dry", attachedPromoId = "p", isChecked = true, updatedAt = 5, assignedStoreId = "lidl", isStoreLocked = true)
    )
    val p = ListSerializer(PantryItem.serializer())
    val s = ListSerializer(ShoppingItem.serializer())
    val slimPantry = CloudSyncClient.withoutDefaults(json.encodeToJsonElement(p, pantry)).toString()
    val slimShopping = CloudSyncClient.withoutDefaults(json.encodeToJsonElement(s, shopping)).toString()
    assertFalse(slimPantry.contains("imageUrl"))
    assertEquals(pantry, json.decodeFromString(p, slimPantry))
    assertEquals(shopping, json.decodeFromString(s, slimShopping))
  }
}

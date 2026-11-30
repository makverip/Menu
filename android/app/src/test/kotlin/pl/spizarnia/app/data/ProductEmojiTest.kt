package pl.spizarnia.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.AisleCategory

class ProductEmojiTest {

  @Test
  fun `every catalog ingredient has its own emoji`() {
    val missing = SeedCatalog.ingredients.map { it.id } - ProductEmoji.coveredIngredientIds
    assertTrue("Ingredients without an emoji: $missing", missing.isEmpty())
  }

  @Test
  fun `catalog ingredient id wins over the name`() {
    assertEquals("🥚", ProductEmoji.resolve("eggs", "Jaja L z wolnego wybiegu", "Яйця", AisleCategory.DAIRY_EGGS))
    assertEquals("🧈", ProductEmoji.resolve("butter", "Masło ekstra", "Масло", AisleCategory.DAIRY_EGGS))
  }

  @Test
  fun `scanned products outside the catalog are recognised by name`() {
    fun name(pl: String) = ProductEmoji.resolve(null, pl, "", AisleCategory.PANTRY_SPICES)

    assertEquals("🥣", name("Jogurt truskawkowy 150 g"))
    assertEquals("🧀", name("Ser gouda plastry"))
    assertEquals("🍗", name("Udka z kurczaka"))
    assertEquals("🐟", name("Filet z dorsza mrożony"))
    assertEquals("🍍", name("Ananas kawałki w syropie"))
    assertEquals("🍓", name("Porzeczki czerwone"))
    assertEquals("🍑", name("Nektarynki"))
    assertEquals("🧃", name("Sok jabłkowy 1 l"))
    assertEquals("🍇", name("Winogrona jasne"))
    assertEquals("☕", name("Kawa ziarnista"))
    assertEquals("🍪", name("Herbatniki maślane"))
    assertEquals("🧂", name("Przyprawa do kurczaka"))
    assertEquals("🧂", name("Papryka słodka mielona"))
    assertEquals("🫑", name("Papryka czerwona"))
  }

  @Test
  fun `ukrainian names are recognised too`() {
    fun name(uk: String) = ProductEmoji.resolve(null, "", uk, AisleCategory.PANTRY_SPICES)

    assertEquals("🧂", name("Перець чорний мелений"))
    assertEquals("🫑", name("Перець болгарський"))
    assertEquals("🥛", name("Молоко 2,5%"))
    assertEquals("🍗", name("Куряче стегно"))
    assertEquals("🥟", name("Вареники з картоплею"))
    assertNotEquals("🍗", name("Куркума"))
  }

  @Test
  fun `unknown names fall back to the aisle`() {
    assertEquals(
      ProductEmoji.forAisle(AisleCategory.VEG_FRUIT),
      ProductEmoji.resolve(null, "Mieszanka warzywna", "", AisleCategory.VEG_FRUIT)
    )
    assertEquals(
      ProductEmoji.forAisle(AisleCategory.DRINKS),
      ProductEmoji.resolve(null, "XYZ 0,5", "", AisleCategory.DRINKS)
    )
  }
}

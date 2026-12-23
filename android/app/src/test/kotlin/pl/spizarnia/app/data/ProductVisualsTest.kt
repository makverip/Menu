package pl.spizarnia.app.data

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.AisleCategory

class ProductVisualsTest {

  private fun repoFile(path: String): File =
    listOf(File("../../$path"), File("../$path"), File(path)).firstOrNull { it.exists() }
      ?: error("Could not locate $path from ${File(".").absolutePath}")

  @Test
  fun `every catalog ingredient is its own picture key`() {
    for (c in SeedCatalog.ingredients) {
      assertEquals(c.id, ProductVisuals.resolveKey(c.id, c.namePl, c.nameUk, c.aisle))
    }
  }

  @Test
  fun `keyword rules only point at known keys`() {
    val unknown = ProductVisuals.keywordTargets - ProductVisuals.allKeys
    assertTrue("Keyword rules point at unknown keys: $unknown", unknown.isEmpty())
  }

  @Test
  fun `pack prompts cover exactly the picture keys`() {
    val prompts = Json.parseToJsonElement(repoFile("tools/product-pack/products.json").readText()).jsonObject.keys
    assertEquals(
      "products.json and ProductVisuals.allKeys differ",
      ProductVisuals.allKeys.sorted(),
      prompts.sorted()
    )
  }

  @Test
  fun `bundled pack pictures all belong to a key`() {
    val dir = repoFile("android/app/src/main/assets").resolve("products")
    val orphans = dir.listFiles().orEmpty()
      .map { it.name }
      .filter { !it.endsWith(".webp") || it.removeSuffix(".webp") !in ProductVisuals.allKeys }
    assertTrue("Unexpected files in assets/products: $orphans", orphans.isEmpty())
  }

  @Test
  fun `scanned products outside the catalog are recognised by name`() {
    fun key(pl: String) = ProductVisuals.resolveKey(null, pl, "", AisleCategory.PANTRY_SPICES)

    assertEquals("yogurt", key("Jogurt truskawkowy 150 g"))
    assertEquals("hard_cheese", key("Ser gouda plastry"))
    assertEquals("cottage_cheese", key("Serek wiejski lekki"))
    assertEquals("cream_cheese", key("Serek śmietankowy naturalny"))
    assertEquals("cream_30", key("Śmietanka 30%"))
    assertEquals("chicken_fillet", key("Udka z kurczaka"))
    assertEquals("minced_meat", key("Mięso mielone wieprzowe"))
    assertEquals("salmon_fish", key("Filet z dorsza mrożony"))
    assertEquals("pineapple", key("Ananas kawałki w syropie"))
    assertEquals("berries", key("Porzeczki czerwone"))
    assertEquals("peach", key("Nektarynki"))
    assertEquals("juice", key("Sok jabłkowy 1 l"))
    assertEquals("grapes", key("Winogrona jasne"))
    assertEquals("coffee", key("Kawa ziarnista"))
    assertEquals("cookies", key("Herbatniki maślane"))
    assertEquals("candy", key("Cukierki owocowe"))
    assertEquals("sugar", key("Cukier biały"))
    assertEquals("spices", key("Przyprawa do kurczaka"))
    assertEquals("spices", key("Papryka słodka mielona"))
    assertEquals("bell_pepper", key("Papryka czerwona"))
    assertEquals("pickles", key("Ogórki kiszone"))
    assertEquals("sauerkraut", key("Kapusta kiszona"))
    assertEquals("buckwheat", key("Kasza gryczana prażona"))
    assertEquals("groats", key("Kasza jaglana"))
    assertEquals("oil", key("Oliwa z oliwek"))
    assertEquals("ice_cream", key("Lody waniliowe"))
  }

  @Test
  fun `ukrainian names are recognised too`() {
    fun key(uk: String) = ProductVisuals.resolveKey(null, "", uk, AisleCategory.PANTRY_SPICES)

    assertEquals("black_pepper", key("Перець чорний мелений"))
    assertEquals("bell_pepper", key("Перець болгарський"))
    assertEquals("milk", key("Молоко 2,5%"))
    assertEquals("chicken_fillet", key("Куряче стегно"))
    assertEquals("pierogi_frozen", key("Вареники з картоплею"))
    assertEquals("twarog", key("Сир кисломолочний 5%"))
    assertNotEquals("chicken_fillet", key("Куркума"))
  }

  @Test
  fun `unknown names fall back to the aisle picture`() {
    assertEquals("aisle_veg_fruit", ProductVisuals.resolveKey(null, "Mieszanka warzywna", "", AisleCategory.VEG_FRUIT))
    assertEquals("aisle_drinks", ProductVisuals.resolveKey(null, "XYZ 0,5", "", AisleCategory.DRINKS))
    assertEquals("🥤", ProductVisuals.emojiFor("aisle_drinks"))
  }
}

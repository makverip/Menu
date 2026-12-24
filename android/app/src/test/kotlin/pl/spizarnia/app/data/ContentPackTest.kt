package pl.spizarnia.app.data

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.PantryItem

/** Fixture in src/test/resources/content was signed by Node (tools/content/pack-lib.mjs), checked here by the Android code path. */
class ContentPackTest {

  private fun res(name: String): ByteArray =
    requireNotNull(javaClass.classLoader?.getResourceAsStream("content/$name")) { name }.use { it.readBytes() }

  private val pack = res("pack.json")
  private val sig = res("pack.json.sig").toString(Charsets.UTF_8)
  private val key = res("test-public-key.txt").toString(Charsets.UTF_8)

  @Test
  fun nodeSignatureVerifiesOnAndroidSide() {
    assertTrue(PackSignature.verify(pack, sig, key))
  }

  @Test
  fun anyChangeOrOtherKeyFailsVerification() {
    val tampered = pack.toString(Charsets.UTF_8).replace("Kefir 400 g", "Kefir 900 g").toByteArray(Charsets.UTF_8)
    assertFalse(PackSignature.verify(tampered, sig, key))
    assertFalse(PackSignature.verify(pack, sig, ContentPackSync.PUBLIC_KEY_B64))
    assertFalse(PackSignature.verify(pack, "not-base64!", key))
  }

  @Test
  fun parsesRecipesPhotosAndBarcodes() {
    val parsed = ContentPackParser.parse(pack.toString(Charsets.UTF_8))
    assertNotNull(parsed)
    parsed!!
    assertEquals(1764331200L, parsed.version)
    assertEquals("pl_zurek", parsed.recipes.single().recipe.id)
    assertEquals(300.0, parsed.recipes.single().recipe.ingredients.single().quantity, 0.0)
    assertEquals("rec_bigos", parsed.photoOverrides.single().recipeId)
    assertEquals(listOf("old_one"), parsed.removedRecipeIds)
    assertEquals("5900000000017", parsed.barcodes.single().ean)
    assertEquals(2, parsed.photos.size)
  }

  @Test
  fun rejectsUnknownFormatAndDropsInvalidEntries() {
    assertNull(ContentPackParser.parse("""{"format":2,"version":5}"""))
    val parsed = ContentPackParser.parse(
      """{"format":1,"version":5,"photos":{},
        "recipes":[{"id":"../evil","categoryId":"lunch","ingredients":[]},
                   {"id":"ok_recipe","categoryId":"lunch","photo":"photos/${"c".repeat(64)}.webp",
                    "ingredients":[{"ingredientId":"milk","namePl":"Mleko","nameUk":"Молоко","quantity":1,"unitCode":"l"}]}],
        "barcodes":[{"ean":"12","name":"x"},{"ean":"5900000000024","name":"Masło"}]}"""
    )!!
    assertTrue("bad id and photo missing from the signed photo list are dropped", parsed.recipes.isEmpty())
    assertEquals(listOf("5900000000024"), parsed.barcodes.map { it.ean })
  }

  /**
   * Pack built from test/fixtures/recipe-units.json, the fixture tests/content.test.js also runs
   * through the server-side validator: whatever the server accepts, the phone must keep.
   */
  private fun sharedUnitsPack(): String {
    val fixture = listOf("../../test", "../test", "test")
      .map { File(it, "fixtures/recipe-units.json") }
      .firstOrNull { it.isFile }
      ?: error("test/fixtures/recipe-units.json not found from ${File(".").absolutePath}")
    val recipes = Json.parseToJsonElement(fixture.readText()).jsonObject.getValue("recipes")
    return """{"format":1,"version":7,"photos":{},"recipes":$recipes,
      "barcodes":[{"ean":"5900000000031","name":"Chleb tostowy","quantity":8,"unit":"slice"}]}"""
  }

  @Test
  fun keepsAndDeductsRecipeIngredientsCountedInSlicesAndCloves() {
    val parsed = ContentPackParser.parse(sharedUnitsPack())!!
    val recipe = parsed.recipes.single().recipe
    assertEquals(listOf("bread", "garlic", "butter"), recipe.ingredients.map { it.ingredientId })
    assertEquals(listOf("slice", "clove", "g"), recipe.ingredients.map { it.unitCode })
    assertEquals("barcodes still count whole packs, never slices", "pcs", parsed.barcodes.single().unit)

    val pantry = listOf(
      PantryItem("p1", "bread", "Chleb", "Хліб", 1.0, "pcs", AisleCategory.GRAINS_BAKERY.id),
      PantryItem("p2", "garlic", "Czosnek", "Часник", 1.0, "pcs", AisleCategory.VEG_FRUIT.id)
    )
    val tx = KitchenEngine.executeCookTransaction(
      recipe = recipe,
      servings = recipe.baseServings,
      pantry = pantry,
      shopping = emptyList(),
      storePromos = emptyList(),
      catalog = SeedCatalog.ingredients
    )
    // 4 kromki of a 16-slice loaf and 2 ząbki of a 10-clove head are taken from the pantry.
    assertEquals(0.75, tx.nextPantry.first { it.ingredientId == "bread" }.quantity, 0.001)
    assertEquals(0.8, tx.nextPantry.first { it.ingredientId == "garlic" }.quantity, 0.001)
  }

  @Test
  fun dropsOnlyTheRecipeIngredientWithAnUnknownUnit() {
    val parsed = ContentPackParser.parse(
      """{"format":1,"version":8,"photos":{},
        "recipes":[{"id":"community_cheese","categoryId":"snack","timeMinutes":5,"baseServings":1,
          "ingredients":[
            {"ingredientId":"garlic","namePl":"Czosnek","nameUk":"Часник","quantity":1,"unitCode":"clove"},
            {"ingredientId":"hard_cheese","namePl":"Ser","nameUk":"Сир","quantity":2,"unitCode":"cup"}],
          "stepsPl":["—"],"stepsUk":["—"]}]}"""
    )!!
    assertEquals(listOf("garlic"), parsed.recipes.single().recipe.ingredients.map { it.ingredientId })
  }
}

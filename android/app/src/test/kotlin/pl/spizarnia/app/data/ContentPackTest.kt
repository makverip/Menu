package pl.spizarnia.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}

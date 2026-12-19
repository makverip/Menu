package pl.spizarnia.app.data

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltinRecipeCatalogTest {

  private val catalog = TestBuiltinCatalog.catalog

  @Test
  fun `bundled catalog has 299 valid recipes with unique ids`() {
    assertEquals(emptyList<String>(), catalog.skipped)
    assertEquals(299, catalog.recipes.size)
    assertEquals(299, catalog.recipes.map { it.id }.toSet().size)
    assertTrue(catalog.recipes.none { it.isCustom || it.sharedWithFamily })
  }

  @Test
  fun `stored content hash matches a fresh hash of the recipes`() {
    val root = Json.parseToJsonElement(TestBuiltinCatalog.assetText).jsonObject
    val stored = root["contentHash"]!!.jsonPrimitive.content
    assertEquals(64, stored.length)
    assertEquals(stored, BuiltinRecipeCatalog.hashOf(root["recipes"]!!.jsonArray))
    assertEquals(stored, catalog.contentHash)
  }

  @Test
  fun `every ingredient is a canonical product and every photo asset exists`() {
    val known = SeedCatalog.ingredients.mapTo(HashSet()) { it.id }
    for (recipe in catalog.recipes) {
      for (ing in recipe.ingredients) {
        assertTrue("Unknown ingredient '${ing.ingredientId}' in ${recipe.id}", ing.ingredientId in known)
      }
      // A recipe may ship with only an emoji and get its photo later.
      if (recipe.imageUrl.isBlank()) {
        assertTrue("${recipe.id} has neither a photo nor an emoji", recipe.emoji.isNotBlank())
        continue
      }
      assertTrue("${recipe.id} must use an asset:/// photo", recipe.imageUrl.startsWith("asset:///"))
      val photo = File(TestBuiltinCatalog.assetsDir, recipe.imageUrl.removePrefix("asset:///"))
      assertTrue("Missing photo for ${recipe.id}: $photo", photo.isFile)
    }
  }

  @Test
  fun `catalog keeps the order of content catalog _index json`() {
    val index = File(TestBuiltinCatalog.assetsDir, "../../../../../content/catalog/_index.json")
    assertTrue("Missing ${index.absolutePath}", index.isFile)
    val order = Json.parseToJsonElement(index.readText(Charsets.UTF_8)).jsonObject["order"]!!.jsonArray
      .map { it.jsonPrimitive.content }
    assertEquals(order, catalog.recipes.map { it.id })
  }

  @Test
  fun `parser ignores unknown fields and drops broken entries instead of the whole catalog`() {
    val text = """
      {"format":1,"contentHash":"abc","recipes":[
        {"id":"r_ok","titlePl":"A","titleUk":"Б","categoryId":"soup","timeMinutes":10,"baseServings":2,
         "schema":2,"tags":["kids"],"steps":[{"id":"s1"}],"isCustom":true,
         "ingredients":[{"ingredientId":"salt","namePl":"Sól","nameUk":"Сіль","quantity":5,"unitCode":"g","section":"x"}],
         "stepsPl":["a"],"stepsUk":["б"]},
        {"id":"r_no_ings","titlePl":"A","titleUk":"Б","categoryId":"soup","timeMinutes":10,"baseServings":2,
         "ingredients":[],"stepsPl":["a"],"stepsUk":["б"]},
        {"id":"r_missing_fields"},
        {"id":"r_ok","titlePl":"A","titleUk":"Б","categoryId":"soup","timeMinutes":10,"baseServings":2,
         "ingredients":[{"ingredientId":"salt","namePl":"Sól","nameUk":"Сіль","quantity":5,"unitCode":"g"}],
         "stepsPl":["a"],"stepsUk":["б"]}
      ]}
    """.trimIndent()
    val parsed = BuiltinRecipeCatalog.parse(text)
    assertEquals(listOf("r_ok"), parsed.recipes.map { it.id })
    assertFalse("built-ins are never custom", parsed.recipes.single().isCustom)
    assertEquals(3, parsed.skipped.size)
    assertEquals("abc", parsed.contentHash)

    assertTrue(BuiltinRecipeCatalog.parse("""{"format":2,"recipes":[]}""").recipes.isEmpty())
  }

  @Test
  fun `re-seed runs only when a usable catalog differs from the stored hash`() {
    val hash = catalog.contentHash
    assertTrue("fresh upgrade from a pre-catalog database", BuiltinRecipeCatalog.needsReseed("", catalog))
    assertTrue("new app version", BuiltinRecipeCatalog.needsReseed("old", catalog))
    assertFalse("same catalog", BuiltinRecipeCatalog.needsReseed(hash, catalog))
    assertFalse("unreadable asset", BuiltinRecipeCatalog.needsReseed("old", BuiltinRecipes("", emptyList())))
    assertFalse("asset without hash", BuiltinRecipeCatalog.needsReseed("old", catalog.copy(contentHash = "")))
  }
}

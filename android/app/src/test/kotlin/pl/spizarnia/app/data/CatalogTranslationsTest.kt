package pl.spizarnia.app.data

import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.domain.ProductSearchEngine
import pl.spizarnia.app.model.AppLanguage

class CatalogTranslationsTest {

  @Test
  fun `every catalog ingredient has non-blank English and Russian names`() {
    val missingEn = SeedCatalog.ingredients.filter { it.nameEn.isBlank() }.map { it.id }
    val missingRu = SeedCatalog.ingredients.filter { it.nameRu.isBlank() }.map { it.id }
    assertTrue("Missing EN names: $missingEn", missingEn.isEmpty())
    assertTrue("Missing RU names: $missingRu", missingRu.isEmpty())
  }

  @Test
  fun `product search finds canonical items by English and Russian queries`() {
    val enQueries = listOf(
      "chicken breast" to "chicken_fillet",
      "buckwheat" to "buckwheat",
      "sour cream" to "sour_cream"
    )
    for ((query, expectedId) in enQueries) {
      val hits = ProductSearchEngine.buildCatalogResults(
        query = query,
        storeFilter = null,
        onlyPromos = false,
        allPromos = emptyList(),
        catalog = SeedCatalog.ingredients,
        brandedMatches = emptyList(),
        customProducts = emptyList(),
        lang = AppLanguage.EN
      )
      assertTrue(
        "EN query '$query' expected '$expectedId', got ${hits.map { it.ingredientId }.take(5)}",
        hits.any { it.ingredientId == expectedId }
      )
    }

    val ruQueries = listOf(
      "курица" to "chicken_fillet",
      "творог" to "twarog",
      "гречка" to "buckwheat"
    )
    for ((query, expectedId) in ruQueries) {
      val hits = ProductSearchEngine.buildCatalogResults(
        query = query,
        storeFilter = null,
        onlyPromos = false,
        allPromos = emptyList(),
        catalog = SeedCatalog.ingredients,
        brandedMatches = emptyList(),
        customProducts = emptyList(),
        lang = AppLanguage.RU
      )
      assertTrue(
        "RU query '$query' expected '$expectedId', got ${hits.map { it.ingredientId }.take(5)}",
        hits.any { it.ingredientId == expectedId }
      )
    }
  }
}

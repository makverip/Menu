package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import pl.spizarnia.app.data.OpenFoodFactsRepository
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.CatalogSourceKind
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.model.UnitCode
import org.junit.Test

class ProductSearchEngineTest {

  private val catalog = SeedCatalog.ingredients

  private fun promo(
    id: String,
    storeId: String,
    ingredientId: String,
    titlePl: String,
    promoPrice: Double = 7.99,
    regularPrice: Double = 10.99,
    discountPercent: Int = 27
  ) = StorePromo(
    id = id,
    storeId = storeId,
    ingredientId = ingredientId,
    productTitlePl = titlePl,
    productTitleUk = "",
    packQty = 300.0,
    packUnitCode = UnitCode.GRAM.id,
    promoPrice = promoPrice,
    regularPrice = regularPrice,
    discountPercent = discountPercent
  )

  // ------------------------------------------------------------------ resolveCanonical

  @Test
  fun `qualifying words make a different product, not the generic one`() {
    assertEquals(
      "burger_buns",
      KitchenEngine.resolveCanonical("Булочки для бургерів", catalog)?.id
    )
    assertEquals("garlic_sauce", KitchenEngine.resolveCanonical("Часниковий соус", catalog)?.id)
    assertEquals("almond_milk", KitchenEngine.resolveCanonical("Мигдальне молоко", catalog)?.id)
    assertEquals("cheddar", KitchenEngine.resolveCanonical("Сир чедер", catalog)?.id)
    assertEquals("hotdog_buns", KitchenEngine.resolveCanonical("Булочки для хот-догів", catalog)?.id)
    assertEquals("burger_patties", KitchenEngine.resolveCanonical("Котлети для бургерів", catalog)?.id)
  }

  @Test
  fun `the bare generic product still resolves to itself`() {
    assertEquals("rolls", KitchenEngine.resolveCanonical("Булочки", catalog)?.id)
    assertEquals("garlic", KitchenEngine.resolveCanonical("Часник", catalog)?.id)
    assertEquals("milk", KitchenEngine.resolveCanonical("Молоко", catalog)?.id)
    assertEquals("milk", KitchenEngine.resolveCanonical("Mleko 3,2%", catalog)?.id)
  }

  @Test
  fun `unknown compound names resolve to null so the typed text is kept 1 to 1`() {
    assertNull(KitchenEngine.resolveCanonical("Соус трюфельний авторський", catalog))
    assertNull(KitchenEngine.resolveCanonical("Булочки бабусині з маком", catalog))
    assertNull(KitchenEngine.resolveCanonical("Молоко кокосове преміальне", catalog))
  }

  @Test
  fun `minor inflections still resolve`() {
    assertEquals("eggs", KitchenEngine.resolveCanonical("Jajko", catalog)?.id)
    assertEquals("eggs", KitchenEngine.resolveCanonical("Яйце", catalog)?.id)
    assertEquals("tomatoes", KitchenEngine.resolveCanonical("Помідор", catalog)?.id)
    assertEquals("chicken_fillet", KitchenEngine.resolveCanonical("filet z kurczaka", catalog)?.id)
  }

  // ------------------------------------------------------------------ UA → PL search

  @Test
  fun `ukrainian query finds polish promos through the stem dictionary`() {
    val promos = listOf(
      promo("p_roleski", "biedronka", "garlic_sauce", "Sos czosnkowy Roleski 300 g", discountPercent = 25),
      promo("p_kania", "lidl", "garlic_sauce", "Czosnkowy sos Kania 280 g", discountPercent = 31),
      promo("p_garlic", "biedronka", "garlic", "Czosnek luzem 2 szt.", discountPercent = 40)
    )

    val results = ProductSearchEngine.buildCatalogResults(
      query = "часниковий соус",
      storeFilter = null,
      onlyPromos = true,
      allPromos = promos,
      catalog = catalog,
      brandedMatches = emptyList(),
      customProducts = emptyList(),
      lang = AppLanguage.UK
    )

    val promoIds = results.filter { it.sourceKind == CatalogSourceKind.STORE_PROMO }.map { it.promo!!.id }
    assertEquals("Both garlic sauces must rank above plain garlic", listOf("p_kania", "p_roleski"), promoIds.take(2))
    assertTrue("Plain garlic is only a partial match, so it comes last", promoIds.last() == "p_garlic")
  }

  @Test
  fun `store filter narrows the deals to one shop`() {
    val promos = listOf(
      promo("p_roleski", "biedronka", "garlic_sauce", "Sos czosnkowy Roleski 300 g"),
      promo("p_kania", "lidl", "garlic_sauce", "Czosnkowy sos Kania 280 g")
    )
    val results = ProductSearchEngine.buildCatalogResults(
      query = "часниковий соус",
      storeFilter = "lidl",
      onlyPromos = true,
      allPromos = promos,
      catalog = catalog,
      brandedMatches = emptyList(),
      customProducts = emptyList(),
      lang = AppLanguage.UK
    )
    assertEquals(listOf("p_kania"), results.mapNotNull { it.promo?.id })
  }

  @Test
  fun `ukrainian stems reach polish bun and plant-milk labels`() {
    val stems = ProductSearchEngine.searchStems("булочки для бургерів")
    assertTrue("Expected a 'bulk' stem in $stems", stems.any { it.startsWith("bul") })
    assertTrue("Expected a 'burger' stem in $stems", stems.any { it.startsWith("burger") })

    val milkStems = ProductSearchEngine.searchStems("вівсяне молоко")
    assertTrue("Expected 'owsian' in $milkStems", milkStems.contains("owsian"))
    // "mleko"/"mleka", not the broader "mlek" that also matches the brand Mlekovita
    assertTrue("Expected 'mleko' in $milkStems", milkStems.contains("mleko"))
  }

  @Test
  fun `milk search finds milk, not everything made by Mlekovita`() {
    // "молоко" translates to the stem "mleko", which is also a prefix of the brand "Mlekovita":
    // an auto-translated stem may therefore only match the product name, never the brand.
    assertTrue(
      OpenFoodFactsRepository.matchesQuery("Mleko UHT 3,2%", "Mlekovita", "молоко")
    )
    assertTrue(
      OpenFoodFactsRepository.matchesQuery("Mleko świeże 2%", "Łowicz", "молоко")
    )
    assertTrue(
      "Skyr is not milk",
      !OpenFoodFactsRepository.matchesQuery("Skyr naturalny", "Mlekovita", "молоко")
    )
    assertTrue(
      "Milk chocolate is not milk",
      !OpenFoodFactsRepository.matchesQuery("Czekolada mleczna", "Wedel", "молоко")
    )
    // Typing the brand in Latin letters still searches brands
    assertTrue(
      OpenFoodFactsRepository.matchesQuery("Skyr naturalny", "Mlekovita", "mlekovita")
    )
  }

  @Test
  fun `unknown products are always offered as the user typed them`() {
    val results = ProductSearchEngine.buildCatalogResults(
      query = "Соус трюфельний авторський",
      storeFilter = null,
      onlyPromos = false,
      allPromos = emptyList(),
      catalog = catalog,
      brandedMatches = emptyList(),
      customProducts = emptyList(),
      lang = AppLanguage.UK
    )
    val custom = results.last()
    assertEquals(CatalogSourceKind.USER_CUSTOM, custom.sourceKind)
    assertEquals("Соус трюфельний авторський", custom.namePl)
    assertEquals("Соус трюфельний авторський", custom.nameUk)
    assertNull(custom.ingredientId)
  }

  @Test
  fun `onlyPromos hides generic and branded rows`() {
    val results = ProductSearchEngine.buildCatalogResults(
      query = "молоко",
      storeFilter = null,
      onlyPromos = true,
      allPromos = listOf(promo("p_milk", "lidl", "milk", "Mleko UHT Pilos 3,2% 1 l")),
      catalog = catalog,
      brandedMatches = emptyList(),
      customProducts = emptyList(),
      lang = AppLanguage.UK
    )
    assertTrue(results.none { it.sourceKind == CatalogSourceKind.CANONICAL_GENERIC })
    assertTrue(results.none { it.sourceKind == CatalogSourceKind.BRANDED_PRODUCT })
    assertEquals("p_milk", results.first().promo?.id)
  }

  // ------------------------------------------------------------------ helpers

  @Test
  fun `natural input splits off a trailing quantity`() {
    assertEquals(
      "Булочки для бургерів" to (4.0 to UnitCode.PCS),
      ProductSearchEngine.parseNaturalInput("Булочки для бургерів 4 шт")
    )
    assertEquals(
      "Mleko" to (500.0 to UnitCode.MILLILITER),
      ProductSearchEngine.parseNaturalInput("Mleko 500 ml")
    )
    assertEquals(
      "Jajka" to (10.0 to UnitCode.PCS),
      ProductSearchEngine.parseNaturalInput("Jajka 10")
    )
    // A percentage is part of the name, not a quantity.
    assertEquals("Mleko 3,2%" to null, ProductSearchEngine.parseNaturalInput("Mleko 3,2%"))
    assertEquals("Czosnek" to null, ProductSearchEngine.parseNaturalInput("  Czosnek  "))
  }

  @Test
  fun `polish diacritics fold so SQLite's ASCII LOWER is never relied on`() {
    assertEquals("zolw lasc sien", ProductSearchEngine.foldDiacritics("ŻÓŁW ŁAŚĆ ŚIĘŃ"))
    assertEquals(listOf("sos", "czosnkowy"), ProductSearchEngine.tokenize("Sos czosnkowy!"))
    assertEquals("maslo ekstra", ProductSearchEngine.normalizeName("  Masło   EKSTRA  "))
  }

  @Test
  fun `open food facts EAN maps to its photo folder`() {
    assertEquals(
      "https://images.openfoodfacts.org/images/products/590/024/200/6189/front_pl.3.200.jpg",
      ProductSearchEngine.buildOffImageUrl("5900242006189", "front_pl.3")
    )
    // The repository helper is the same builder.
    assertEquals(
      ProductSearchEngine.buildOffImageUrl("5900242006189", "front_pl.3"),
      OpenFoodFactsRepository.buildOffImageUrl("5900242006189", "front_pl.3")
    )
    // Eight digits or fewer stay in one flat folder.
    assertEquals(
      "https://images.openfoodfacts.org/images/products/12345678/front_pl.1.200.jpg",
      ProductSearchEngine.buildOffImageUrl("12345678", "front_pl.1")
    )
    // Shorter-than-13 codes are padded left to 13 digits before splitting.
    assertEquals(
      "https://images.openfoodfacts.org/images/products/000/059/002/4200/front.2.200.jpg",
      ProductSearchEngine.buildOffImageUrl("590024200", "front.2")
    )
    assertEquals("", ProductSearchEngine.buildOffImageUrl("5900242006189", null))
    assertEquals("", ProductSearchEngine.buildOffImageUrl("5900242006189", "  "))
  }

  @Test
  fun `catalog rows carry everything the catalog screen needs`() {
    val deal = promo("p_roleski", "biedronka", "garlic_sauce", "Sos czosnkowy Roleski 300 g")
    val results = ProductSearchEngine.buildCatalogResults(
      query = "часниковий соус",
      storeFilter = null,
      onlyPromos = false,
      allPromos = listOf(deal),
      catalog = catalog,
      brandedMatches = emptyList(),
      customProducts = emptyList(),
      lang = AppLanguage.UK
    )
    val row = results.first()
    assertEquals(CatalogSourceKind.STORE_PROMO, row.sourceKind)
    assertEquals("biedronka", row.storeId)
    assertEquals("garlic_sauce", row.ingredientId)
    assertEquals(7.99, row.estimatedPricePln, 0.001)
    assertEquals("promo:p_roleski", row.key)

    val generic = results.firstOrNull { it.sourceKind == CatalogSourceKind.CANONICAL_GENERIC }
    assertNotNull("A generic option must be offered for multi-store matching", generic)
  }
}

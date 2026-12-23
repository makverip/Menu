package pl.spizarnia.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.data.TestBuiltinCatalog
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.StorePromo

/** The indexes must answer exactly what reading the lists from the top would. */
class LookupsTest {
  private val recipes = TestBuiltinCatalog.recipes

  private fun promo(id: String, ingredientId: String, storeId: String, price: Double, title: String = id) =
    StorePromo(
      id = id, storeId = storeId, ingredientId = ingredientId, productTitlePl = title, productTitleUk = title,
      packQty = 1.0, packUnitCode = "pcs", promoPrice = price, regularPrice = 0.0, discountPercent = 0
    )

  private val leaflets: List<StorePromo> = SeedCatalog.ingredients.flatMapIndexed { i, ing ->
    SeedCatalog.stores.filterIndexed { s, _ -> (i + s) % 3 == 0 }.flatMap { store ->
      listOf(
        promo("${store.id}-${ing.id}-a", ing.id, store.id, 3.0 + i % 7),
        promo("${store.id}-${ing.id}-b", ing.id, store.id, 2.5 + i % 5, "Sok ${ing.namePl}"),
        promo("${store.id}-${ing.id}-c", ing.id, store.id, 0.0)
      )
    }
  }

  @Test
  fun `offers of a shop are the ones its leaflet has`() {
    val week = WeekOffers.of(leaflets)
    for (store in SeedCatalog.stores) {
      val inShop = leaflets.filter { it.storeId == store.id }
      val offers = week.forStore(store.id)
      assertEquals(inShop, offers.all)
      for (ing in SeedCatalog.ingredients) {
        val expected = inShop.filter {
          it.ingredientId == ing.id && (it.hasPrice || it.isMultiBuy) && !FreshProduce.isLookalike(ing.id, it.productTitlePl)
        }
        assertEquals(ing.id, expected, offers.usableFor(ing.id))
      }
      inShop.forEach { assertSame(it, offers.withId(it.id)) }
    }
    assertNull(week.forStore(SeedCatalog.stores.first().id).withId(null))
    assertTrue(week.forStore("no such shop").all.isEmpty())
    assertSame(week, WeekOffers.of(leaflets))
    assertEquals(leaflets.take(1), WeekOffers.of(leaflets.take(1)).forStore(leaflets.first().storeId).all)
  }

  @Test
  fun `the pantry index finds the same item as reading the pantry`() {
    fun item(id: String, ingredientId: String?, pl: String, uk: String) =
      PantryItem(id = id, ingredientId = ingredientId, namePl = pl, nameUk = uk, quantity = 1.0, unitCode = "kg", aisleId = "pantry")
    val someNames = recipes.flatMap { it.ingredients }.distinctBy { it.namePl }.filterIndexed { i, _ -> i % 9 == 0 }
    val pantry = someNames.mapIndexed { i, line ->
      item("p$i", line.ingredientId.takeIf { i % 2 == 0 }, " ${line.namePl.uppercase()}  (nowe) ", if (i % 3 == 0) "" else line.nameUk)
    } + item("same id again", someNames.first().ingredientId, "inne", "інше") + item("no name", null, "", "")
    val index = PantryIndex(pantry)
    for (line in recipes.flatMap { it.ingredients }) {
      assertSame(
        line.namePl,
        KitchenEngine.findPantryMatch(pantry, line.ingredientId, line.namePl, line.nameUk),
        index.match(line.ingredientId, line.namePl, line.nameUk)
      )
    }
    assertNull(index.match(null, "", ""))
  }

  @Test
  fun `dishes are counted once for all ingredients`() {
    val counts = KitchenEngine.recipeCountsByIngredient(recipes)
    for (ing in SeedCatalog.ingredients) {
      assertEquals(ing.id, KitchenEngine.countRecipesUsingIngredient(ing.id, recipes), counts[ing.id] ?: 0)
    }
  }

  @Test
  fun `catalog entries are found by id`() {
    assertEquals(SeedCatalog.ingredients.size, SeedCatalog.ingredients.distinctBy { it.id }.size)
    for (ing in SeedCatalog.ingredients) assertSame(ing, SeedCatalog.ingredient(ing.id))
    assertNull(SeedCatalog.ingredient(null))
    assertNull(SeedCatalog.ingredient("no such product"))
  }

  @Test
  fun `names are cleaned the same with and without the shortcut`() {
    val brackets = Regex("\\([^)]*\\)")
    val spaces = Regex("\\s+")
    fun slow(raw: String) =
      raw.lowercase().replace('’', '\'').replace('`', '\'').replace(brackets, " ").replace(spaces, " ").trim()
    val odd = listOf(
      "", " ", "  Mleko  3,2% ", "Ser (żółty)", "Ser(żółty)ostry", "a\tb", "a\nb", "М’ясо", "М`ясо (свіже) ", "(",
      "a (b", " a", "a ", "ŁOSOŚ / Ryba", "a\u00A0b", "a \u00A0 b"
    )
    for (name in odd + recipes.flatMap { r -> r.ingredients.flatMap { listOf(it.namePl, it.nameUk) } }) {
      assertEquals("«$name»", slow(name), KitchenEngine.cleanToken(name))
    }
  }
}

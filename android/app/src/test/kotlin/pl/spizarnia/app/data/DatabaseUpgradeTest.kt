package pl.spizarnia.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The statements that take a database from version 12 to 13. SQLite itself is not there on the JVM,
 * so this holds them to what they may touch.
 */
class DatabaseUpgradeTest {

  private val sql = SpizarniaDatabase.V13_SQL.map { it.trim() }

  @Test
  fun `only the caches of the old feed are dropped, and no row is deleted`() {
    assertEquals(
      listOf("DROP TABLE IF EXISTS store_promos", "DROP TABLE IF EXISTS leaflet_readings"),
      sql.filter { it.startsWith("DROP") }
    )
    assertFalse(sql.any { it.startsWith("DELETE") || it.startsWith("ALTER") || it.startsWith("INSERT") })
  }

  @Test
  fun `rows of the household lose a blix picture address and nothing else`() {
    assertEquals(
      listOf("pantry_items", "shopping_items", "user_custom_products").map {
        "UPDATE $it SET image_url = '' WHERE image_url LIKE '%blix.pl%'"
      },
      sql.filter { it.startsWith("UPDATE") }
    )
  }

  @Test
  fun `the offers table is made anew after the old one is gone`() {
    val created = sql.indexOfFirst { it.startsWith("CREATE TABLE store_promos") }
    assertTrue(created > sql.indexOf("DROP TABLE IF EXISTS store_promos"))
    assertEquals(SpizarniaDatabase.PROMOS_SCHEMA.map { it.trim() }, sql.takeLast(SpizarniaDatabase.PROMOS_SCHEMA.size))
    for (column in listOf("image_url", "leaflet_url", "leaflet_page_no", "price_kind", "lowest_price_30", "starts_at", "ends_at")) {
      assertTrue(column, Regex("\\b$column\\b").containsMatchIn(sql[created]))
    }
  }

  @Test
  fun `a picture address of the old feed is told from the app's own`() {
    assertTrue(SpizarniaDatabase.isRetiredPhoto("https://imgproxy.blix.pl/product_occurrence//a.jpg"))
    assertFalse(SpizarniaDatabase.isRetiredPhoto("https://images.openfoodfacts.org/a.jpg"))
    assertFalse(SpizarniaDatabase.isRetiredPhoto(""))
  }
}

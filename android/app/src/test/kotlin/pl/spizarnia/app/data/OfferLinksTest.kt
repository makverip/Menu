package pl.spizarnia.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which recipe product a leaflet title is, and how much one price buys. */
class OfferLinksTest {
  private val sync = LiveCatalogSync()

  private fun assertLinks(vararg expected: Pair<String, String>) {
    for ((title, id) in expected) assertEquals(title, id, sync.resolveOffer(title, 9.99).ingredientId)
  }

  @Test
  fun `a product is not taken for another one it resembles`() {
    assertLinks(
      "Oliwa z oliwek extra virgin Enzo Mucelli 0,5 l" to "",
      "Olej rzepakowy Kujawski 1 l" to "oil",
      "Melon kg" to "",
      "Arbuz kg" to "watermelon",
      "Nasza Spiżarnia borówka 280 g" to "",
      "Konfitura z malin Stovit 260 g" to "",
      "Borówka amerykańska 500 g" to "berries",
      "Papier toaletowy nawilżany, dla dzieci Floralys 60 szt." to "moist_toilet_paper",
      "Papier toaletowy rumiankowy Floralys 8 rolek" to "toilet_paper",
      "Worki na śmieci Liff 60 l 22 szt" to "trash_bags_60l",
      "Worki na śmieci Liff 35 l 34 szt" to "trash_bags_35l",
      "Worki na śmieci z taśmą 20 l" to "",
      "Kabanosy wegańskie Tarczyński 90 g" to "",
      "Parówki roślinne 200 g" to "",
      "Kabanosy wieprzowe 120 g" to "kabanosy_sausage"
    )
  }

  @Test
  fun `raw pork is not sliced ham or smoked bacon`() {
    assertLinks(
      "Boczek wieprzowy bez żeberek" to "raw_bacon",
      "Boczek surowy kg" to "raw_bacon",
      "Boczek ze skórą do pieczenia" to "raw_bacon",
      "Boczek wędzony bez żeberek" to "bacon_ham",
      "Boczek w plastrach 150 g" to "bacon_ham",
      "Szynka wieprzowa z kością kg" to "",
      "Szynka wieprzowa bez kości" to "",
      "Szynka surowa dojrzewająca w plastrach" to "bacon_ham",
      "Szynka z kurcząt mielona Drosed 110 g" to "",
      "Szynka Boryny" to "bacon_ham"
    )
  }

  @Test
  fun `cream, wings and cherry tomatoes are found under their usual names`() {
    assertLinks(
      "Śmietanka Polska Mlekovita 30% 330 ml" to "cream_30",
      "Śmietanka UHT bez laktozy Mlekovita 30%" to "cream_30",
      "Śmietana 18% Polska Mlekovita 200 g" to "sour_cream",
      "Skrzydło z kurczaka" to "chicken_wings",
      "Pomidor koktajlowy gałązka 250 g" to "cherry_tomatoes"
    )
  }

  private fun served(ingredientId: String, title: String, qty: Double, unit: String) = sync.parseServerPromo(
    Json.parseToJsonElement(
      """{"id":"x","storeId":"dino","ingredientId":"$ingredientId","productTitlePl":"$title",
        "productTitleUk":"$title","packQty":$qty,"packUnitCode":"$unit","promoPrice":9.99}"""
    ).jsonObject
  )!!.let { it.packQty to it.packUnitCode }

  @Test
  fun `the pack is the one the leaflet states`() {
    // Sold by the kilogram, and another product than the server took it for.
    assertEquals(1000.0 to "g", served("cabbage", "Kapusta włoska kg", 1000.0, "g"))
    // The server read the size off the leaflet; the name does not repeat it.
    assertEquals(450.0 to "g", served("sausage", "Kabanosy wieprzowe", 450.0, "g"))
    // Served as one piece though the name says more.
    assertEquals(2000.0 to "ml", served("cola_drink", "Napój gaz. Hoop Cola zero 2 l+200 ml gratis", 1.0, "pcs"))
    assertEquals(880.0 to "ml", served("mayo", "Majonez dekoracyjny Winiary 0,88 l", 1.0, "pcs"))
    assertEquals(120.0 to "g", served("", "Cukier wanilinowy Gellwe 4 x 30 g", 1.0, "pcs"))
    // The litres of a bag are how much it holds.
    assertEquals(22.0 to "pcs", served("trash_bags_35l", "Worki na śmieci Liff 60 l 22 szt", 22.0, "pcs"))
    assertEquals(1.0 to "pcs", served("trash_bags_35l", "Worki na śmieci Liff 60 l", 1.0, "pcs"))
  }
}

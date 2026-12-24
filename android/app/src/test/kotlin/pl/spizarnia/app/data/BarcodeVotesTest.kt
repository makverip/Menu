package pl.spizarnia.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.domain.NutritionFacts

class BarcodeVotesTest {
  private val vote = BarcodeVote("5901234123457", "Seitan", 180.0, "g", null, "pantry_spices", "gluten", NutritionFacts(kcal = 120.0, protein = 24.0).toJson())

  @Test
  fun `waiting votes survive being stored, one for each barcode`() {
    val votes = BarcodeVotes.with(BarcodeVotes.with(emptyList(), vote.copy(name = "Seit")), vote)
    assertEquals(listOf(vote), BarcodeVotes.decode(BarcodeVotes.encode(votes)))
    assertTrue(BarcodeVotes.decode("").isEmpty())
    assertTrue(BarcodeVotes.decode("{broken").isEmpty())
  }

  @Test
  fun `codes from the scales of a shop are told from products`() {
    assertTrue(OpenFoodFactsRepository.isShopScaleCode("2000000002603"))
    assertFalse(OpenFoodFactsRepository.isShopScaleCode("5900396000910"))
    // Lidl's own products carry short codes that begin with 2.
    assertFalse(OpenFoodFactsRepository.isShopScaleCode("20047238"))
  }

  @Test
  fun `a size no pack has gives way to the usual one`() {
    val tea = SeedCatalog.ingredients.first { it.defaultUnit.id == "g" }
    assertEquals(tea.typicalPackQty to "g", OpenFoodFactsRepository.resolvePackSize(1.4, "g", tea))
    assertEquals(1.0 to "pcs", OpenFoodFactsRepository.resolvePackSize(100_000_000_000.0, "g", null))
    assertEquals(5.0 to "g", OpenFoodFactsRepository.resolvePackSize(5.0, "g", tea))
  }
}

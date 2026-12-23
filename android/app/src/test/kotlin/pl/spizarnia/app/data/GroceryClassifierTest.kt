package pl.spizarnia.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.data.GroceryClassifier.Kind

/** Product names below are real offers from Biedronka, Lidl, Kaufland and Dino leaflets on Blix. */
class GroceryClassifierTest {

  private fun assertKind(expected: Kind, vararg names: String) {
    for (name in names) assertEquals(name, expected, GroceryClassifier.classify(name))
  }

  @Test
  fun groceriesAreFood() {
    assertKind(
      Kind.FOOD,
      "Filet z piersi kurczaka Kraina Mięs",
      "Masło ekstra Pilos 82%",
      "Mąka tortowa extra typ 405 Basia",
      "Kawa mielona Jacobs Krönung",
      "Woda mineralna niegazowana Nałęczowianka",
      "Ser żółty edamski Światowid",
      "Pierogi z kapustą i pieczarkami Nasze Smaki",
      "Brokuł",
      "Banany na wagę",
      "Krewetki białe blanszowane Marinero 225 g",
      "Ptasie Mleczko śmietankowe w czekoladzie mlecznej E.Wedel",
      "Pomysł na... Chrupiący kurczak jalapeno Winiary",
      "Produkty Lay's",
      "Artykuły marki Alpro",
      "Kalendarz adwentowy ze słodyczami Kinder PNP",
      "Krem do smarowania XXL Nutella",
      "Dekoracje cukrowe Belbake",
      "Cukier puder Diamant",
      "Formuła na bazie mleka Bebiko 3",
      "Roślinne kiełbaski na patelnię węgierskie Dobra Kaloria",
      "Choinka z pralinkami Ferrero Rocher",
      "Pierniki choinki lukrowane o smaku marcepanowym Kopernik"
    )
  }

  @Test
  fun flavourNoteDoesNotMakeFoodAlcohol() {
    assertKind(Kind.FOOD, "Czekolada z płynnym nadzieniem Whisky Lindt", "Baryłki w czekoladzie o smaku whisky E.Wedel")
    assertKind(Kind.FOOD, "Piwo bezalkoholowe Heineken", "Wino bezalkoholowe Cin & Cin Rosé")
  }

  @Test
  fun alcoholIsLeftOut() {
    assertKind(
      Kind.ALCOHOL,
      "Piwo Tyskie Gronie",
      "Wino czerwone Grzaniec Galicyjski Miodowy",
      "Wódka Żołądkowa Gorzka z Miętą",
      "Napój alkoholowy Lubelska Granat",
      "Likier Soplica malinowa"
    )
  }

  @Test
  fun appliancesKitchenwareAndElectronicsAreNotFood() {
    assertKind(
      Kind.NON_FOOD,
      "Mikser z misą Biscotti Esperanza",
      "Toster Tefal",
      "Czajnik elektryczny 1,5 l Tefal",
      "Dwukomorowa frytkownica beztłuszczowa Ultrazone Silvercrest",
      "Ekspres do kawy Silvercrest 1100W 15 barów",
      "Blacha do pieczenia 40x25x6 cm",
      "Garnek z pokrywką ze stali nierdzewnej 4 l Smukee",
      "Serwetki papierowe wzorek Hrc",
      "Naczynie do zapiekania ze szkła opalowego okrągłe śr. 26 cm Luminarc",
      "Wiertarkowkrętarka akumulatorowa Pbsa 20-Li B1 Parkside"
    )
  }

  @Test
  fun cosmeticsCleaningPetsToysAndPlantsAreNotFood() {
    assertKind(
      Kind.NON_FOOD,
      "Dezodorant w sprayu Adidas Ice Dive",
      "Pieluszki i pieluchomajtki Pampers",
      "Kapsułki do prania Persil Power Caps",
      "Karma dla kota Whiskas z tuńczykiem w galaretce 400 g",
      "Przysmaki Pedigree DentaStix Daily Oral Care 10-25 kg",
      "Mydło w płynie zapas Luksja Gorąca czekolada",
      "Krem do rąk Śliwka w czekoladzie Ziaja",
      "Klocki LEGO 43012",
      "Zestaw drewnianych produktów spożywczych pizza Lupilu",
      "Bolid Formuły 1 zdalnie sterowany skala 1:18 Ferrari F1-75 Rastar",
      "Poinsecja 3-pędowa średnica doniczki 10,5 cm",
      "Wkład do znicza Angela",
      "Zestaw Dove Unwrap & Awaken",
      "Czapka Cholewiński"
    )
  }

  @Test
  fun unknownNamesFollowTheLeaflet() {
    val names = listOf("Brokuł", "Masło ekstra Pilos 82%", "Schiacciata", "Dezodorant w sprayu Adidas Ice Dive")
    assertEquals(listOf(true, true, true, false), GroceryClassifier.selectGroceries(names))

    val toyCatalogue = listOf("Klocki LEGO 43012", "Puzzle Trefl", "Arka Noego Dumel Discovery", "Brokuł")
    assertEquals(listOf(false, false, false, true), GroceryClassifier.selectGroceries(toyCatalogue))
  }

  @Test
  fun nonFoodLeafletsAreSkipped() {
    listOf("Oferta Kaufland - Non Food", "Katalog zabawek", "Oferta Kaufland: drogeria", "Karta Win", "Katalog alkoholi mocnych", "Katalog")
      .forEach { assertTrue(it, GroceryClassifier.isNonFoodLeaflet(it)) }
    listOf("Od czwartku", "Gazetka Tygodnia", "Oferta od czwartku", "Gazetka 48 / 2026", "Warzywa i owoce - przegląd cen", "Festiwal wędlin")
      .forEach { assertFalse(it, GroceryClassifier.isNonFoodLeaflet(it)) }
  }

  @Test
  fun packSizeIsReadFromTheName() {
    assertEquals(GroceryClassifier.PackSize(225.0, "g"), GroceryClassifier.parsePackSize("Krewetki białe blanszowane Marinero 225 g"))
    assertEquals(GroceryClassifier.PackSize(1500.0, "g"), GroceryClassifier.parsePackSize("Ziemniaki jadalne myte 1,5 kg"))
    assertEquals(GroceryClassifier.PackSize(2000.0, "ml"), GroceryClassifier.parsePackSize("Piwo Heineken 4-pak 500 ml"))
    assertEquals(GroceryClassifier.PackSize(600.0, "g"), GroceryClassifier.parsePackSize("Jogurt 4x150g"))
    assertEquals(GroceryClassifier.PackSize(600.0, "g"), GroceryClassifier.parsePackSize("Jogurt naturalny 4 x 150 g"))
    assertEquals(GroceryClassifier.PackSize(10.0, "pcs"), GroceryClassifier.parsePackSize("Jaja z chowu ściółkowego 10 szt."))
    assertNull(GroceryClassifier.parsePackSize("Brokuł"))
  }
}

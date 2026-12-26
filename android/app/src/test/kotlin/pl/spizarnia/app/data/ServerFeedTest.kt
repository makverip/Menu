package pl.spizarnia.app.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.domain.KitchenEngine
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.BoxReadingStatus
import pl.spizarnia.app.model.OfferPictures
import pl.spizarnia.app.model.PriceKind
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.StoreFeed
import pl.spizarnia.app.model.StoreFeedStatus
import pl.spizarnia.app.model.StorePromo

/** What the phone takes from the server's answer, and how the offers age on it. */
class ServerFeedTest {

  private val sync = LiveCatalogSync()
  private val today = LocalDate.of(2026, 12, 24)

  private fun row(id: String, store: String = "biedronka", extra: String = "") = """
    {"id":"$id","storeId":"$store","ingredientId":"butter","productTitlePl":"Masło ekstra 200 g",
     "productTitleUk":"Масло екстра 200 г","packQty":200,"packUnitCode":"g","promoPrice":3.49,
     "regularPrice":4.99,"discountPercent":30,"validLabel":"Do 31.12"${if (extra.isEmpty()) "" else ",$extra"}}"""

  private fun feed(vararg rows: String, stores: String = "") =
    """{"source":"chains","promos":[${rows.joinToString(",")}],"stores":[$stores]}"""

  private fun parse(vararg rows: String, stores: String = "") =
    requireNotNull(sync.parseServerFeed(feed(*rows, stores = stores), today))

  private fun only(extra: String): StorePromo = parse(row("a", extra = extra)).promos.single()

  @Test
  fun `the fields of a row are read`() {
    val promo = only(
      """"leafletUrl":"https://www.biedronka.pl/pl/gazetka","leafletPageNo":7,"priceKind":"promo",
         "lowestPrice30":5.49,"startsAt":"2026-12-22","endsAt":"2026-12-31","limitPacks":3,
         "conditionKnown":true,"leafletPage":"","productId":"123""""
    )
    assertEquals("https://www.biedronka.pl/pl/gazetka", promo.leafletUrl)
    assertEquals(7, promo.leafletPageNo)
    assertEquals(PriceKind.PROMO, promo.priceKind)
    assertEquals(5.49, promo.lowestPrice30, 0.001)
    assertEquals("2026-12-22", promo.startsAt)
    assertEquals("2026-12-31", promo.endsAt)
    assertEquals(3, promo.limitPacks)
    assertEquals(BoxReadingStatus.READ, promo.boxStatus)
    assertEquals(30, promo.discountPercent)
    assertEquals(4.99, promo.regularPrice, 0.001)
  }

  @Test
  fun `a row without the new fields has none of them`() {
    val promo = only("")
    assertEquals("", promo.leafletUrl)
    assertEquals(0, promo.leafletPageNo)
    assertEquals(0.0, promo.lowestPrice30, 0.001)
    assertEquals("", promo.imageUrl)
    assertNull(promo.boxStatus)
    assertEquals(BoxReadingStatus.UNCLEAR, only(""""conditionKnown":false""").boxStatus)
  }

  @Test
  fun `only a page over https opens in the browser`() {
    for (url in listOf("http://www.lidl.pl/g", "intent://lidl", "javascript:alert(1)", "")) {
      assertEquals(url, "", only(""""leafletUrl":"$url"""").leafletUrl)
    }
  }

  @Test
  fun `pictures are taken from our own server alone`() {
    val own = "${LiveCatalogSync.BAKED_SERVER_URL}/promo/butter.webp"
    assertEquals(own, only(""""imageUrl":"$own"""").imageUrl)
    assertEquals(own, only(""""imageUrl":"/promo/butter.webp"""").imageUrl)
    for (url in listOf(
      "",
      "https://marketdino.pl/img/butter.jpg",
      "https://images.biedronka.cloud/butter.png",
      "https://menu-spizarnia.vercel.app.example.com/butter.webp",
      "//marketdino.pl/img/butter.jpg",
      "http://menu-spizarnia.vercel.app/promo/butter.webp"
    )) {
      assertEquals(url, "", only(""""imageUrl":"$url"""").imageUrl)
    }
  }

  @Test
  fun `an offer without a picture is shown with the product's own`() {
    val promo = only("")
    assertEquals("", promo.imageUrl)
    assertTrue(CanonicalPhotoCatalog.photoUrlFor(promo.ingredientId).isNotBlank())
  }

  @Test
  fun `a leaflet photo stays with its offer, a cut-out may be kept`() {
    val fragment = "${LiveCatalogSync.BAKED_SERVER_URL}/api/promos?photo=l0123456789abcd"
    val cutout = "${LiveCatalogSync.BAKED_SERVER_URL}/api/promos?photo=p0123456789abcd"
    assertEquals("", OfferPictures.lasting(fragment))
    assertEquals(cutout, OfferPictures.lasting(cutout))
    assertEquals("asset://photos/milk.webp", OfferPictures.lasting("asset://photos/milk.webp"))
    // The app's own picture is found by the product every time, so a newer one takes its place.
    val plainMilk = CanonicalPhotoCatalog.photoUrlFor("milk")
    assertEquals("", OfferPictures.lasting(plainMilk))
    // A row that turns into plain milk does not keep the package of the brand it was before.
    assertEquals("", OfferPictures.lastingInstead(plainMilk, before = cutout))
    assertEquals(cutout, OfferPictures.lastingInstead(fragment, before = cutout))
    assertEquals(cutout, OfferPictures.lastingInstead(cutout, before = ""))
  }

  @Test
  fun `the state of each chain is read`() {
    val stores = parse(
      stores = """
        {"storeId":"biedronka","status":"ok","readAt":"2026-12-24T06:00:00Z","leafletUrl":"https://www.biedronka.pl"},
        {"storeId":"dino","status":"empty","readAt":"","leafletUrl":""},
        {"storeId":"kaufland","status":"unavailable","readAt":"","leafletUrl":"https://www.kaufland.pl"},
        {"storeId":"auchan","status":"off"},
        {"storeId":"lidl","status":"something new"}"""
    ).stores
    assertEquals(
      listOf(StoreFeedStatus.OK, StoreFeedStatus.EMPTY, StoreFeedStatus.UNAVAILABLE, StoreFeedStatus.OFF),
      stores.map { it.status }
    )
    assertEquals(
      StoreFeed("biedronka", StoreFeedStatus.OK, "2026-12-24T06:00:00Z", "https://www.biedronka.pl"),
      stores.first()
    )
  }

  @Test
  fun `nothing of a chain that is switched off is kept`() {
    val answer = parse(
      row("a", "biedronka"), row("b", "auchan"), row("c", "lidl"),
      stores = """{"storeId":"auchan","status":"off"}"""
    )
    // Lidl is not named among the stores at all: its rows stay.
    assertEquals(listOf("biedronka", "lidl"), answer.promos.map { it.storeId })
  }

  @Test
  fun `an answer that is not the chains' feed is no answer, so the stored offers stay`() {
    for (body in listOf(
      "",
      "<html>502 Bad Gateway</html>",
      "{}",
      """{"error":"busy"}""",
      """{"promos":[${row("a")}]}""",
      """{"source":"curated","promos":[${row("a")}]}""",
      """{"source":"chains"}"""
    )) {
      assertNull(body, sync.parseServerFeed(body, today))
    }
    assertNotNull(sync.parseServerFeed(feed(), today))
  }

  @Test
  fun `ended offers leave the stored ones, the rest stay without a new download`() {
    val stored = parse(
      row("ends_today", extra = """"endsAt":"2026-12-24""""),
      row("runs_on", extra = """"endsAt":"2026-12-31""""),
      row("label_only")
    ).promos.map { it.copy(boxKey = "") }
    assertEquals(3, LiveCatalogSync.offersOn(stored, today).size)
    assertEquals(listOf("runs_on", "label_only"), LiveCatalogSync.offersOn(stored, today.plusDays(1)).map { it.id })
    assertTrue(LiveCatalogSync.offersOn(stored, LocalDate.of(2027, 1, 1)).isEmpty())
  }

  @Test
  fun `an offer that ended before the answer arrived is left out`() {
    val answer = parse(row("old", extra = """"endsAt":"2026-12-23""""), row("new"))
    assertEquals(listOf("new"), answer.promos.map { it.id })
  }

  @Test
  fun `the label says from when until the first day and until when from then on`() {
    val stored = parse(row("a", extra = """"startsAt":"2026-12-28","endsAt":"2027-01-03"""")).promos
    fun label(day: LocalDate) = LiveCatalogSync.offersOn(stored, day).single().validLabel
    assertEquals("Od 28.12", label(LocalDate.of(2026, 12, 27)))
    assertEquals("Do 03.01", label(LocalDate.of(2026, 12, 28)))
    assertEquals("Do 03.01", label(LocalDate.of(2027, 1, 3)))
    assertTrue(LiveCatalogSync.offersOn(stored, LocalDate.of(2027, 1, 4)).isEmpty())
  }

  @Test
  fun `a new regular price is paid like any other and is no saving`() {
    val promo = only(""""priceKind":"regular","lowestPrice30":3.99""")
    assertEquals(PriceKind.REGULAR, promo.priceKind)
    assertEquals(3.49, promo.regularPrice, 0.001)
    assertEquals(0, promo.discountPercent)
    assertEquals(0, promo.effectiveDiscountPercent)
    assertEquals("Cena regularna", promo.badgeText(AppLanguage.PL))
    assertEquals("Звичайна ціна", promo.badgeText(AppLanguage.UK))

    val shopping = listOf(
      ShoppingItem("s1", "butter", "Masło", "Масло", 200.0, "g", AisleCategory.DAIRY_EGGS.id)
    )
    val basket = KitchenEngine.estimateShoppingBasket(shopping, listOf(promo), SeedCatalog.ingredients)
    assertEquals(3.49, basket.estimatedTotalPln, 0.001)
    assertEquals(0.0, basket.estimatedSavingsPln, 0.001)
    val store = SeedCatalog.stores.filter { it.id == "biedronka" }
    val summary = KitchenEngine.compareStoresForShoppingList(shopping, store, listOf(promo), SeedCatalog.ingredients).single()
    assertEquals(0, summary.promoMatchesCount)
    assertEquals(0.0, summary.estimatedSavings, 0.001)
    assertTrue(summary.lines.single().isShopPrice)
    assertFalse(summary.lines.single().isDealPrice)
  }

  @Test
  fun `an announced offer is counted from its first day on`() {
    val announced = only(""""startsAt":"2026-12-28","endsAt":"2027-01-03","validLabel":"Od 28.12"""")
    val before = LiveCatalogSync.offersOn(listOf(announced), today).single()
    assertTrue(before.isUpcoming)
    assertFalse(before.isCountable)
    val onTheDay = LiveCatalogSync.offersOn(listOf(announced), LocalDate.of(2026, 12, 28)).single()
    assertFalse(onTheDay.isUpcoming)
    assertTrue(onTheDay.isCountable)
  }

  @Test
  fun `the mark of the server's switches is read from either answer`() {
    val answer = """{"source":"chains","switchesMark":"b10l00","promos":[],"stores":[]}"""
    assertEquals("b10l00", sync.parseServerFeed(answer, today)?.switchesMark)
    assertEquals("b10l00", sync.parseSwitchesMark("""{"switchesMark":"b10l00"}"""))
    assertNull("a server that knows no switches", sync.parseSwitchesMark("""{"promos":[]}"""))
    assertNull(sync.parseSwitchesMark("<html>"))
  }
}

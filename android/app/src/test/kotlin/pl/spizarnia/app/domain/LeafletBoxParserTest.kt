package pl.spizarnia.app.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.spizarnia.app.model.BoxReadingStatus
import pl.spizarnia.app.model.PromoMechanicType

/**
 * The reader against what a phone's text recognition really found on 56 leaflet photos of December
 * 2026 (`leaflet-boxes.json`), slips and all. The expected values were checked by eye.
 */
class LeafletBoxParserTest {

  private class Box(val id: String, val store: String, val title: String, val price: Double, val expect: JsonArray, val lines: List<OcrLine>)

  private val boxes: List<Box> by lazy {
    val text = checkNotNull(javaClass.classLoader!!.getResource("leaflet-boxes.json")).readText()
    Json.parseToJsonElement(text).jsonArray.map { it.jsonObject }.map { o ->
      Box(
        id = o["id"]!!.jsonPrimitive.content,
        store = o["store"]!!.jsonPrimitive.content,
        title = o["title"]!!.jsonPrimitive.content,
        price = o["price"]!!.jsonPrimitive.double,
        expect = o["expect"]!!.jsonArray,
        lines = o["lines"]!!.jsonArray.map { l ->
          val a = l.jsonArray
          OcrLine(a[0].jsonPrimitive.content, a[1].jsonPrimitive.int, a[2].jsonPrimitive.int, a[3].jsonPrimitive.int, a[4].jsonPrimitive.int)
        }
      )
    }
  }

  @Test
  fun `real leaflet boxes are read as printed`() {
    assertEquals(97, boxes.size)
    val wrong = boxes.mapNotNull { box ->
      val e = box.expect.map { it.jsonPrimitive }
      val expected = LeafletBoxReading(
        status = BoxReadingStatus.valueOf(e[0].content),
        mechanicType = PromoMechanicType.valueOf(e[1].content),
        minBuyQty = e[2].int,
        freeQty = e[3].int,
        secondDiscountPercent = e[4].int,
        regularPrice = e[5].double,
        discountPercent = e[6].int,
        needsCard = e[7].boolean,
        limitPacks = e[8].int,
        secondPrice = e[9].double,
        price = e[10].double
      )
      // The pack is checked on its own below.
      val read = LeafletBoxParser.read(box.lines, box.price, box.store).copy(packQty = 0.0, packUnitCode = "")
      if (read == expected) null else "${box.id} ${box.title}\n  expected $expected\n  read     $read"
    }
    assertEquals("", wrong.joinToString("\n"))
  }

  @Test
  fun `the pack is the one the box prints`() {
    val text = checkNotNull(javaClass.classLoader!!.getResource("leaflet-packs.json")).readText()
    val packs = Json.parseToJsonElement(text).jsonArray.map { it.jsonObject }
    assertEquals(121, packs.size)
    val wrong = packs.mapNotNull { o ->
      val lines = o["lines"]!!.jsonArray.map { l ->
        val a = l.jsonArray
        OcrLine(a[0].jsonPrimitive.content, a[1].jsonPrimitive.int, a[2].jsonPrimitive.int, a[3].jsonPrimitive.int, a[4].jsonPrimitive.int)
      }
      val r = LeafletBoxParser.read(lines, o["price"]!!.jsonPrimitive.double, o["store"]!!.jsonPrimitive.content)
      val expected = o["pack"]!!.jsonPrimitive.double to o["unit"]!!.jsonPrimitive.content
      if (r.packQty to r.packUnitCode == expected) null else "${o["title"]}: expected $expected, read ${r.packQty} ${r.packUnitCode}"
    }
    assertEquals("", wrong.joinToString("\n"))
  }

  @Test
  fun `two sizes on a photo leave the pack open`() {
    val box = arrayOf("Masło Ekstra z Polskiej", "Mleczarni, 200 g", "Masło ekstra Polmlek, 250 g", "SUPERCENA", "199", "Limit dzienny 3 kg na kartę MB.")
    assertEquals(0.0, LeafletBoxParser.read(lines(*box), 1.99, "biedronka").packQty, 0.0)
    // Nor do two looks at one photo that read its size differently.
    val looks = listOf(lines("Masło ekstra, 200 g", "SUPERCENA", "1,99"), lines("Masło ekstra, 290 g", "SUPERCENA", "1,99"))
    assertEquals(0.0, LeafletBoxParser.readAll(looks, 1.99, "biedronka").packQty, 0.0)
  }

  @Test
  fun `a unit price or a limit is no pack`() {
    fun pack(vararg text: String) = LeafletBoxParser.read(lines(*text), 4.99, "biedronka").let { it.packQty to it.packUnitCode }
    assertEquals(0.0 to "", pack("Ogórki", "SUPERCENA", "4,99", "Limit: 5 kg na kupon", "1 kg = 6,99", "12,02kg"))
    assertEquals(1000.0 to "g", pack("Pomidory", "SUPERCENA", "4,99", "/kg", "0,50 zł/100 g"))
    assertEquals(100.0 to "g", pack("Szynka wiejska", "SUPERCENA", "4,99", "Cena za 100 g przed obniżką", "6,49"))
    assertEquals(900.0 to "g", pack("Frytki", "Aviko, 750 g +150 g", "SUPERCENA", "4,99"))
    assertEquals(1000.0 to "g", pack("Łosoś", "SUPERCENA", "4,99 zł/kg", "porcja ok. 300 g"))
  }

  private fun lines(vararg text: String) = text.mapIndexed { i, t -> OcrLine(t, 10, 10 + i * 30, 200, 34 + i * 30) }

  @Test
  fun `a price per litre is not the old price`() {
    val r = LeafletBoxParser.read(
      lines("YBARRA", "Oliwa z oliwek", "500 ml butelka", "(=1|47,98)", "-20%", "29-99", "dni przed obniżkq", "239"), 23.99, "kaufland"
    )
    assertEquals(29.99, r.regularPrice, 0.001)
    assertEquals(20, r.discountPercent)
    assertEquals(500.0, r.packQty, 0.001)
    assertEquals("ml", r.packUnitCode)
  }

  @Test
  fun `one bottle costs the first step's price`() {
    val r = LeafletBoxParser.read(
      lines(
        "KUP", "i WIĘCEJ", "PRZY ZAKUPIE", "1-2 OPAK.", "(przy 1-2 opak", "=1 kg 8,23)", "KUP", "PRZY ZAKUPIE", "3-4 OPAK.",
        "329299249", "(przy 3-4 opak.", "-1 kg 7,48)", "PRZY ZAKUPIE", "5 OPAK. I WIĘCEJ", "(przy 5 opak.i więcej", "-1 kg 6,23)",
        "Cena regularnalcena przed obniżkg zo 1 opak 5.95", "(cena reg. =1 kg 9,88)"
      ),
      2.49, "kaufland"
    )
    assertEquals(PromoMechanicType.MULTI_BUY_PRICE, r.mechanicType)
    assertEquals(5, r.minBuyQty)
    assertEquals(3.29, r.regularPrice, 0.001)
  }

  @Test
  fun `a can priced in a four-pack takes four`() {
    val r = LeafletBoxParser.read(lines("ŻYWIEC", "4x 0,5 I puszka", "(=115,98)", "KUP 4-PAK", "1 puszka", "w4-paku", "2", "99"), 2.99, "kaufland")
    assertEquals(PromoMechanicType.MULTI_BUY_PRICE, r.mechanicType)
    assertEquals(4, r.minBuyQty)
    // The whole pack's price is just a price.
    val whole = LeafletBoxParser.read(lines("6x 1,5 l opakowanie", "(=1 l 1,13)", "1,69", "za butelkę", "KUP 6-PAK", "1014"), 10.14, "kaufland")
    assertEquals(PromoMechanicType.SINGLE_DISCOUNT, whole.mechanicType)
    assertEquals(9000.0, whole.packQty, 0.001)
  }

  @Test
  fun `butter for three costs the regular price on its own`() {
    val r = LeafletBoxParser.read(
      lines(
        "Z KARTĄ", "LUB", "APKĄ", "MOJA", "66% TANIEJ", "PRZY ZAKUPIE 3", "KAŻDA Z 3 SZTUK", "199",
        "Masło Ekstra z Polskiej", "Mleczarni, 200 g", "9,95 zł/kg", "Cena za 1 szt.", "przed obniżkq/", "poza promocjq:",
        "5,99", "29,95/kg", "Limit dzienny 9 szt. na kartę MB."
      ),
      1.99, "biedronka"
    )
    assertEquals(PromoMechanicType.MULTI_BUY_PRICE, r.mechanicType)
    assertEquals(3, r.minBuyQty)
    assertEquals(5.99, r.regularPrice, 0.001)
    assertEquals(66, r.discountPercent)
    assertEquals(9, r.limitPacks)
    assertEquals(true, r.needsCard)
    assertEquals(200.0, r.packQty, 0.001)
  }

  @Test
  fun `a limit on the free packs covers the whole sets`() {
    val r = LeafletBoxParser.read(
      lines("4+2", "GRATIS", "MASŁO EKSTRA", "POLSKIE", "MLEKOVITA, 200 G", "Limit dzienny 4 szt. gratis", "na kartę MB."),
      0.0, "biedronka"
    )
    assertEquals(PromoMechanicType.BUY_X_GET_Y_FREE, r.mechanicType)
    assertEquals(6, r.minBuyQty)
    assertEquals(2, r.freeQty)
    assertEquals(12, r.limitPacks)
  }

  @Test
  fun `the lowest price of thirty days is no regular price`() {
    val r = LeafletBoxParser.read(
      lines("Ser gouda 300 g", "plastry", "7,99", "opak.", "Najniższa cena", "z 30 dni przed obniżką:", "8,49", "różne rodzaje"),
      7.99, "biedronka"
    )
    assertEquals(BoxReadingStatus.READ, r.status)
    assertEquals(0.0, r.regularPrice, 0.0)
  }

  @Test
  fun `a condition that cannot be made out is reported, not passed over`() {
    val r = LeafletBoxParser.read(lines("PRZY ZAKUPIE", "S \$ZTUK", "1,35", "ZA SZT.", "Zupa Gorący Kubek", "Knorr"), 1.35, "dino")
    assertEquals(BoxReadingStatus.UNCLEAR, r.status)
  }

  @Test
  fun `each of two at an odd percentage`() {
    val r = LeafletBoxParser.read(
      lines(
        "DRUGI", "56% TANIEJ", "KAŻDA Z2 SszTUK", "999", "Łosoś norweski", "wędzony na zimno", "wplastrach", "Marinero, 100 g",
        "99,90 zł/kg", "Cena za1 szt.", "przed obnižką/", "pozapromocjq:", "13,99", "139,90kg"
      ),
      9.99, "biedronka"
    )
    assertEquals(BoxReadingStatus.READ, r.status)
    assertEquals(2, r.minBuyQty)
    assertEquals(13.99, r.regularPrice, 0.001)
  }

  @Test
  fun `the second for five zloty, its price in a line of its own`() {
    val r = LeafletBoxParser.read(
      listOf(
        OcrLine("ZKARTĄ", 40, 80, 100, 100), OcrLine("DRUGI ZA", 40, 140, 150, 165), OcrLine("5", 30, 170, 90, 260),
        OcrLine("OLIWA Z OLIWEK", 14, 290, 140, 304), OcrLine("Cenaza1szt.", 18, 380, 80, 392), OcrLine("39,99", 110, 378, 150, 394)
      ),
      0.0, "biedronka"
    )
    assertEquals(PromoMechanicType.MULTI_BUY_PRICE, r.mechanicType)
    assertEquals(5.0, r.secondPrice, 0.001)
    assertEquals(2, r.minBuyQty)
  }

  @Test
  fun `a word from the pack between the condition and its number`() {
    val r = LeafletBoxParser.read(
      listOf(
        OcrLine("PRZY ZAKUPIE", 32, 232, 128, 246), OcrLine("Łosd to", 40, 170, 160, 210), OcrLine("3 SZTUK", 46, 250, 116, 266),
        OcrLine("g99", 60, 280, 146, 350), OcrLine("ZA SZT.", 82, 362, 142, 378), OcrLine("SUEMPOL", 180, 105, 262, 125)
      ),
      8.99, "dino"
    )
    assertEquals(PromoMechanicType.MULTI_BUY_PRICE, r.mechanicType)
    assertEquals(3, r.minBuyQty)
  }

  @Test
  fun `a price Blix checked in the shop has no conditions`() {
    val r = LeafletBoxParser.read(lines("PRZEGLAD", "CEN", "Kupione za:", "blix", "Cebula", "2kg"), 7.99, "biedronka")
    assertEquals(LeafletBoxReading(BoxReadingStatus.READ, packQty = 2000.0, packUnitCode = "g"), r)
  }

  @Test
  fun `three packs at most, with the card`() {
    val r = LeafletBoxParser.read(
      lines("TYLKO", "Z KARTĄ XTRA", "-66%", "do 3 opak.", "199", "5,99*", "ŁACIATE", "Masło ekstra", "200 g opakowanie", "* cena bez karty", "lub powyżej 3 opak."),
      1.99, "kaufland"
    )
    assertEquals(PromoMechanicType.SINGLE_DISCOUNT, r.mechanicType)
    assertEquals(5.99, r.regularPrice, 0.001)
    assertEquals(3, r.limitPacks)
    assertTrue(r.needsCard)
  }

  @Test
  fun `what one look at the photo missed the other one finds`() {
    val native = lines("PRZY", "ZAKUPIE 2", "KAZDAZ 2 SZTUK", "Makaron Czaniecki", "wybrane rodzaje", "250 g", "Mieszaj")
    val enlarged = lines("389", "Makaron Czaniecki", "cena za 1 opak. poza promocją 4,88", "Limit dzienny 4 szt. na kartę MB", "250 g", "Mieszaj")
    assertFalse(LeafletBoxParser.isEnough(native, 3.89, "biedronka"))
    val r = LeafletBoxParser.readAll(listOf(native, enlarged), 3.89, "biedronka")
    assertEquals(PromoMechanicType.MULTI_BUY_PRICE, r.mechanicType)
    assertEquals(2, r.minBuyQty)
    assertTrue(r.needsCard)
  }

  @Test
  fun `a condition only one look noticed is not dropped`() {
    val plain = lines("Kawa mielona", "250 g", "Jacobs", "Kronung", "Supercena", "19,99", "Tylko dzis")
    val unclear = lines("Kawa mielona", "GRATIS", "Jacobs", "Kronung", "250 g", "19,99", "Tylko dzis")
    val r = LeafletBoxParser.readAll(listOf(plain, unclear), 19.99, "lidl")
    assertEquals(BoxReadingStatus.UNCLEAR, r.status)
  }
}

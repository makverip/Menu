package pl.spizarnia.app.data

import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import java.util.zip.CRC32
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import pl.spizarnia.app.model.PromoMechanicType
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.StorePromo

class LiveCatalogSync {

  private val json = Json { ignoreUnknownKeys = true }
  private val knownCatalogIds: Set<String> = SeedCatalog.ingredients.mapTo(HashSet()) { it.id }

  private data class OfferRule(
    val ingredientId: String,
    val packQty: Double,
    val unitCode: String,
    val refPrice: Double,
    val ukPrefix: String,
    val include: List<Regex>,
    val exclude: List<Regex> = emptyList()
  )

  private val rules = listOf(
    OfferRule("chicken_fillet", 500.0, "g", 13.49, "Куряче філе", listOf(rx("filet z piersi"), rx("pier[śs] z kurczaka"), rx("mi[ęe]so z piersi kurczaka")), listOf(rx("karm"), rx("pies"), rx("kot"), rx("zupk"))),
    OfferRule("minced_meat", 500.0, "g", 12.49, "Фарш", listOf(rx("mi[ęe]so mielone"), rx("mielon[ae] z [łl]opatki"), rx("mielon[ae] wieprzow")), listOf(rx("karm"))),
    OfferRule("pork_loin", 500.0, "g", 14.99, "Свинина свіжа", listOf(rx("schab wieprzow"), rx("[łl]opatka wieprzow"), rx("kark[óo]wka wieprzow")), listOf(rx("karm"))),
    OfferRule("bacon_ham", 200.0, "g", 8.99, "Бекон / Шинка", listOf(rx("\\bboczek\\b"), rx("\\bszynka\\b"), rx("pol[ęe]dwica sopocka")), listOf(rx("karm"), rx("chips"))),
    OfferRule("sausage", 400.0, "g", 11.99, "Ковбаса / Сосиски", listOf(rx("kie[łl]basa"), rx("par[óo]wki"), rx("kabanos")), listOf(rx("karm"))),
    OfferRule("butter", 200.0, "g", 7.49, "Масло вершкове", listOf(rx("\\bmas[łl]o\\b")), listOf(rx("orzechow"), rx("migda[łl]"), rx("cia[łl]a"), rx("kosmet"), rx("maselnicz"))),
    OfferRule("milk", 1000.0, "ml", 3.99, "Молоко 1 л", listOf(rx("\\bmleko\\b")), listOf(rx("kokosow"), rx("zag[ęe]szcz"), rx("proszk"), rx("modyfikow"), rx("czekolad"), rx("cia[łl]a"), rx("czyszcz"))),
    OfferRule("eggs", 10.0, "pcs", 10.49, "Яйця 10 шт", listOf(rx("\\bjaja\\b"), rx("\\bjajka\\b")), listOf(rx("czekolad"), rx("kinder"), rx("niespodzian"), rx("majonez"), rx("makaron"))),
    OfferRule("twarog", 250.0, "g", 5.49, "Сир кисломолочний", listOf(rx("twar[óo]g"), rx("ser bia[łl]y"), rx("serek wiejski")), listOf(rx("sernik"))),
    OfferRule("hard_cheese", 300.0, "g", 11.99, "Сир твердий", listOf(rx("ser gouda"), rx("ser edamski"), rx("ser morski"), rx("ser kr[óo]lewski"), rx("ser [żz][óo][łl]ty"), rx("ser w plastrach")), listOf(rx("topion"), rx("ple[śs]niow"))),
    OfferRule("mozzarella", 125.0, "g", 4.99, "Моцарела", listOf(rx("mozzarella")), listOf(rx("pizza"))),
    OfferRule("sour_cream", 330.0, "g", 5.99, "Сметана", listOf(rx("[śs]mietana")), listOf(rx("lod"), rx("chips"), rx("sos"))),
    OfferRule("yogurt", 400.0, "g", 5.49, "Йогурт", listOf(rx("jogurt naturalny"), rx("jogurt grecki"), rx("\\bskyr\\b")), listOf(rx("pitny"))),
    OfferRule("potatoes", 1500.0, "g", 6.49, "Картопля", listOf(rx("\\bziemniaki\\b")), listOf(rx("chips"), rx("frytk"), rx("puree"))),
    OfferRule("tomatoes", 4.0, "pcs", 8.99, "Помідори", listOf(rx("\\bpomidory\\b"), rx("\\bpomidor\\b")), listOf(rx("passata"), rx("koncentrat"), rx("ketchup"), rx("sos"), rx("zupa"), rx("pusz"), rx("suszon"))),
    OfferRule("cucumber", 3.0, "pcs", 6.49, "Огірки", listOf(rx("\\bog[óo]rki\\b"), rx("\\bog[óo]rek\\b")), listOf(rx("kiszon"), rx("konserwow"), rx("korniszon"))),
    OfferRule("mushrooms", 500.0, "g", 7.49, "Печериці", listOf(rx("\\bpieczarki\\b")), listOf(rx("marynowan"), rx("sos"), rx("zupa"))),
    OfferRule("onion", 4.0, "pcs", 4.49, "Цибуля", listOf(rx("\\bcebula\\b")), listOf(rx("chips"), rx("pra[żz]on"))),
    OfferRule("carrot", 4.0, "pcs", 4.29, "Морква", listOf(rx("\\bmarchew")), listOf(rx("sok"), rx("nektar"))),
    OfferRule("cabbage", 800.0, "g", 5.49, "Капуста", listOf(rx("\\bkapusta\\b")), listOf(rx("kiszon"))),
    OfferRule("avocado", 1.0, "pcs", 5.99, "Авокадо", listOf(rx("\\bawokado\\b")), listOf(rx("olej"), rx("krem"))),
    OfferRule("banana", 4.0, "pcs", 6.99, "Банани", listOf(rx("\\bbanany\\b"), rx("\\bbanan\\b")), listOf(rx("sok"), rx("nektar"), rx("mus"), rx("chips"))),
    OfferRule("apples", 5.0, "pcs", 4.99, "Яблука", listOf(rx("\\bjab[łl]ka\\b")), listOf(rx("sok"), rx("ocet"), rx("mus"))),
    OfferRule("berries", 250.0, "g", 11.99, "Лохина / Полуниця", listOf(rx("bor[óo]wk"), rx("truskawk"), rx("malin")), listOf(rx("d[żz]em"), rx("sok"), rx("jogurt"), rx("herbat"), rx("[żz]elk"), rx("cukierk"), rx("galaretk"), rx("kisiel"), rx("syrop"))),
    OfferRule("pasta", 500.0, "g", 6.49, "Макарони", listOf(rx("\\bmakaron\\b"), rx("\\bspaghetti\\b")), listOf(rx("makaronik"), rx("zupk"))),
    OfferRule("rice", 400.0, "g", 6.29, "Рис", listOf(rx("\\bry[żz]\\b")), listOf(rx("wafle"), rx("nap[óo]j"), rx("mleko"))),
    OfferRule("buckwheat", 400.0, "g", 5.99, "Гречка", listOf(rx("kasza gryczana"))),
    OfferRule("oatmeal", 500.0, "g", 4.99, "Вівсянка", listOf(rx("p[łl]atki owsiane")), listOf(rx("ciastk"), rx("baton"))),
    OfferRule("flour", 1000.0, "g", 3.99, "Борошно", listOf(rx("\\bm[ąa]ka\\b"))),
    OfferRule("pierogi_frozen", 400.0, "g", 8.99, "Вареники", listOf(rx("\\bpierogi\\b"))),
    OfferRule("oil", 1000.0, "ml", 9.89, "Олія", listOf(rx("olej rzepakow"), rx("olej s[łl]onecznikow"), rx("olej kujawski"), rx("oliwa z oliwek")), listOf(rx("silnik"))),
    OfferRule("tomato_passata", 500.0, "g", 6.29, "Томатна пасата", listOf(rx("passata"), rx("przecier pomidorow"), rx("koncentrat pomidorow"))),
    OfferRule("canned_tomatoes", 400.0, "g", 4.49, "Томати у власному соку", listOf(rx("pomidory krojone"), rx("pomidory pelati"), rx("pomidory ca[łl]e w puszce"))),
    OfferRule("parmesan", 150.0, "g", 11.99, "Пармезан", listOf(rx("parmigiano"), rx("parmezan"), rx("grana padano"))),
    OfferRule("feta_cheese", 200.0, "g", 6.49, "Сир фета", listOf(rx("ser feta"), rx("ser sa[łl]atkow"), rx("\\bfavita\\b"))),
    OfferRule("cream_cheese", 150.0, "g", 4.99, "Крем-сир", listOf(rx("serek [śs]mietankow"), rx("\\balmette\\b"), rx("\\bphiladelphia\\b"), rx("tw[óo]j smak"))),
    OfferRule("tuna_canned", 160.0, "g", 6.99, "Тунець консервований", listOf(rx("\\btu[ńn]czyk\\b")), listOf(rx("karm"), rx("kot"))),
    OfferRule("salmon_fish", 250.0, "g", 16.99, "Лосось / Риба", listOf(rx("\\b[łl]oso[śs]\\b"), rx("filet z dorsza"), rx("filet z miruny")), listOf(rx("karm"))),
    OfferRule("beef_meat", 500.0, "g", 22.99, "Яловичина", listOf(rx("wo[łl]owin"), rx("udziec wo[łl]ow"), rx("gulaszowe wo[łl]ow")), listOf(rx("karm"), rx("mielon"))),
    OfferRule("soy_sauce", 150.0, "ml", 6.99, "Соєвий соус", listOf(rx("sos sojow"))),
    OfferRule("coconut_milk", 400.0, "ml", 6.49, "Кокосове молоко", listOf(rx("mleczko kokosow"), rx("mleko kokosow"))),
    OfferRule("tortilla", 6.0, "pcs", 5.99, "Тортилья", listOf(rx("\\btortill"), rx("wrapy pszenne"))),
    OfferRule("rice_noodles", 200.0, "g", 5.99, "Рисова локшина", listOf(rx("makaron ry[żz]ow"), rx("makaron udon"), rx("makaron chow mein"))),
    OfferRule("gnocchi", 500.0, "g", 5.49, "Ньокі / Копитка", listOf(rx("\\bgnocchi\\b"), rx("\\bkopytka\\b"))),
    OfferRule("cornmeal", 400.0, "g", 4.29, "Кукурудзяна крупа", listOf(rx("kasza kukurydzian"), rx("\\bpolenta\\b"))),
    OfferRule("canned_beans", 400.0, "g", 3.99, "Квасоля консервована", listOf(rx("fasola czerwona"), rx("fasola bia[łl]a"))),
    OfferRule("chickpeas", 400.0, "g", 4.29, "Нут", listOf(rx("ciecierzyc"))),
    OfferRule("pesto", 190.0, "g", 6.99, "Соус песто", listOf(rx("\\bpesto\\b"))),
    OfferRule("olives", 150.0, "g", 5.49, "Оливки", listOf(rx("\\boliwki\\b"))),
    OfferRule("pickles", 400.0, "g", 6.49, "Квашені огірки", listOf(rx("og[óo]rki kiszon"))),
    OfferRule("sauerkraut", 500.0, "g", 4.99, "Квашена капуста", listOf(rx("kapusta kiszon"))),
    OfferRule("zurek_starter", 500.0, "ml", 3.99, "Закваска на журек", listOf(rx("zakwas na [żz]urek"), rx("[żz]urek domowy"))),
    OfferRule("bell_pepper", 2.0, "pcs", 6.99, "Перець солодкий", listOf(rx("papryka czerwon"), rx("papryka [żz][óo][łl]t")), listOf(rx("chips"), rx("mielon"))),
    OfferRule("broccoli", 1.0, "pcs", 5.99, "Броколі", listOf(rx("\\bbroku[łl]\\b"))),
    OfferRule("spinach", 200.0, "g", 5.49, "Шпинат", listOf(rx("\\bszpinak\\b"))),
    OfferRule("cream_30", 250.0, "ml", 5.99, "Вершки", listOf(rx("[śs]mietanka 30"), rx("[śs]mietanka 36"), rx("[śs]mietanka krem[óo]wk"))),
    OfferRule("walnuts", 150.0, "g", 8.99, "Горіхи", listOf(rx("orzechy w[łl]oski"), rx("orzechy nerkowc"))),
    OfferRule("coffee", 250.0, "g", 19.99, "Кава", listOf(rx("kawa mielona"), rx("kawa ziarnista")), listOf(rx("rozpuszczaln"), rx("nap[óo]j"))),

    // Wider shop assortment (ExtendedCatalog / ExtendedCatalogFood / ExtendedCatalogHome): leaflets
    // regularly discount these too, so a blank ingredientId from the server feed should still resolve.
    OfferRule("burger_buns", 4.0, "pcs", 6.99, "Булочки для бургерів", listOf(rx("bu[łl]k[ai] (?:do|na) burger"))),
    OfferRule("hotdog_buns", 4.0, "pcs", 5.49, "Булочки для хот-догів", listOf(rx("bu[łl]k[ai] (?:do|na) hot ?dog"))),
    OfferRule("garlic_sauce", 300.0, "g", 7.49, "Соус часниковий", listOf(rx("sos czosnkow"))),
    OfferRule("burger_sauce", 300.0, "g", 7.99, "Соус бургерний", listOf(rx("sos (?:do )?burger"))),
    OfferRule("bbq_sauce", 300.0, "g", 7.99, "Соус барбекю", listOf(rx("sos bbq"), rx("sos barbecue"))),
    OfferRule("cheddar", 150.0, "g", 9.49, "Сир чедер", listOf(rx("\\bcheddar\\b"))),
    OfferRule("burger_patties", 400.0, "g", 18.99, "Котлети для бургерів", listOf(rx("burgery wo[łl]owe"), rx("kotlet[ya]? (?:do|na) burger"))),
    OfferRule("almond_milk", 1000.0, "ml", 8.49, "Мигдальне молоко", listOf(rx("mleko migda[łl]owe"), rx("nap[óo]j migda[łl]owy"))),
    OfferRule("oat_milk", 1000.0, "ml", 6.99, "Вівсяне молоко", listOf(rx("mleko owsiane"), rx("nap[óo]j owsiany"))),
    OfferRule("toilet_paper", 8.0, "pcs", 14.99, "Туалетний папір", listOf(rx("papier toalet"))),
    OfferRule("paper_towels", 2.0, "pcs", 6.99, "Паперові рушники", listOf(rx("r[ęe]cznik[ia]? papierow"))),
    OfferRule("trash_bags_35l", 1.0, "pcs", 7.99, "Пакети для сміття", listOf(rx("worki na [śs]mieci"))),
    OfferRule("dish_soap", 900.0, "ml", 7.99, "Засіб для миття посуду", listOf(rx("p[łl]yn do (?:mycia )?naczy[nń]"))),
    OfferRule("laundry_capsules", 1.0, "pcs", 29.99, "Капсули для прання", listOf(rx("kapsu[łl]ki do prania"))),
    OfferRule("dishwasher_tablets", 1.0, "pcs", 24.99, "Капсули для посудомийки", listOf(rx("kapsu[łl]ki do zmywark"), rx("tabletki do zmywark"))),
    OfferRule("frozen_fries", 1000.0, "g", 7.99, "Заморожена картопля фрі", listOf(rx("frytki mro[żz]on"))),
    OfferRule("frozen_pizza", 400.0, "g", 10.99, "Заморожена піца", listOf(rx("pizza mro[żz]on"))),
    OfferRule("chicken_nuggets", 250.0, "g", 9.49, "Курячі нагетси", listOf(rx("nuggetsy"))),
    OfferRule("fish_fingers", 250.0, "g", 9.99, "Рибні палички", listOf(rx("paluszki rybn"))),
    OfferRule("pelmeni_dumplings", 400.0, "g", 10.99, "Пельмені", listOf(rx("pielmieni"))),
    OfferRule("vanilla_ice_cream", 500.0, "g", 9.99, "Морозиво", listOf(rx("\\blody\\b")), listOf(rx("balsam"))),
    OfferRule("milk_chocolate", 100.0, "g", 5.99, "Молочний шоколад", listOf(rx("czekolada mleczna"))),
    OfferRule("dark_chocolate", 100.0, "g", 6.49, "Чорний шоколад", listOf(rx("czekolada gorzka"))),
    OfferRule("potato_chips_salted", 150.0, "g", 6.99, "Солоні чіпси", listOf(rx("\\bchipsy\\b"))),
    OfferRule("cola_drink", 1000.0, "ml", 5.99, "Кола", listOf(rx("\\bcola\\b"))),
    OfferRule("whole_bean_coffee", 1000.0, "g", 34.99, "Кава в зернах", listOf(rx("kawa ziarnista"))),
    OfferRule("smoked_salmon", 100.0, "g", 15.99, "Копчений лосось", listOf(rx("[łl]oso[śs] w[ęe]dzony"))),
    OfferRule("fresh_salmon", 300.0, "g", 22.99, "Свіже філе лосося", listOf(rx("[łl]oso[śs] [śs]wie[żz]y"))),
    OfferRule("chicken_thighs", 600.0, "g", 9.49, "Курячі стегна", listOf(rx("udka z kurczaka"))),
    OfferRule("chicken_wings", 600.0, "g", 10.99, "Курячі крильця", listOf(rx("skrzyde[łl]ka"))),
    OfferRule("chicken_drumsticks", 600.0, "g", 9.99, "Курячі гомілки", listOf(rx("pa[łl]ki z kurczaka"))),
    OfferRule("pork_ribs", 600.0, "g", 16.99, "Свинячі реберця", listOf(rx("[żz]eberka wieprzow"))),
    OfferRule("pork_neck", 500.0, "g", 15.99, "Свиняча шия", listOf(rx("kark[óo]wka wieprzow"))),
    OfferRule("brie_cheese", 150.0, "g", 11.99, "Брі", listOf(rx("\\bbrie\\b"))),
    OfferRule("mascarpone", 250.0, "g", 9.99, "Маскарпоне", listOf(rx("mascarpone"))),
    OfferRule("hummus", 200.0, "g", 7.99, "Хумус", listOf(rx("hummus"))),
    OfferRule("peanut_butter", 350.0, "g", 12.99, "Арахісова паста", listOf(rx("mas[łl]o orzechowe"))),
    OfferRule("strawberry_jam", 280.0, "g", 6.49, "Джем з суниці", listOf(rx("d[żz]em truskawkow"))),
    OfferRule("sweet_potato", 800.0, "g", 7.99, "Батат", listOf(rx("\\bbataty\\b"))),
    OfferRule("mango_fruit", 1.0, "pcs", 7.99, "Манго", listOf(rx("\\bmango\\b")))
  )

  private val windowOffersRx = Regex("""window\.offers\s*=\s*(\[[^\r\n]*\])""")
  private val leafletCardRx = Regex(
    """data-brand-slug="([a-z0-9-]+)"\s+data-leaflet-id="(\d+)"\s+data-leaflet-name="([^"]*)"[^>]*?data-date-start="([^"]+)"\s+data-date-end="([^"]+)""""
  )
  private val cardDateFormat = DateTimeFormatter.ofPattern("MMMM d, yyyy HH:mm", Locale.ENGLISH)
  private val offerDateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
  private val labelDateFormat = DateTimeFormatter.ofPattern("dd.MM")
  private val warsaw: ZoneId = ZoneId.of("Europe/Warsaw")

  /** Caps concurrent leaflet downloads across all stores (each page is ~200 KB gzipped). */
  private val leafletDownloads = Semaphore(6)

  private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

  private fun openGet(url: String, timeoutMs: Int): HttpURLConnection =
    (URL(url).openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = timeoutMs
      readTimeout = timeoutMs
      instanceFollowRedirects = true
      setRequestProperty(
        "User-Agent",
        "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
      )
      setRequestProperty("Accept", "text/html,application/json,*/*")
    }

  private fun httpGet(url: String, timeoutMs: Int = 5500): String? {
    val conn = openGet(url, timeoutMs)
    return try {
      if (conn.responseCode in 200..299) {
        conn.inputStream.bufferedReader().use { it.readText() }
      } else null
    } catch (_: Exception) {
      null
    } finally {
      conn.disconnect()
    }
  }

  /**
   * Streams a page line by line and returns the first line containing [marker], without keeping the
   * rest of the (multi-megabyte) leaflet page in memory.
   */
  private fun httpFindLine(url: String, marker: String, timeoutMs: Int = 8000): String? {
    val conn = openGet(url, timeoutMs)
    return try {
      if (conn.responseCode !in 200..299) return null
      conn.inputStream.bufferedReader().useLines { lines -> lines.firstOrNull { it.contains(marker) } }
    } catch (_: Exception) {
      null
    } finally {
      conn.disconnect()
    }
  }

  private fun matchRule(name: String): OfferRule? {
    for (r in rules) {
      if (r.exclude.any { it.containsMatchIn(name) }) continue
      if (r.include.any { it.containsMatchIn(name) }) return r
    }
    return null
  }

  /**
   * Fetches the server-enriched v3 multi-buy feed (`/api/promos?live=1`): OCR-decoded Biedronka/Lidl
   * `BUY_X_GET_Y_FREE` / `SECOND_PERCENT_OFF` / `MULTI_BUY_PRICE` deals, already classified and deduped
   * server-side. Returns null on any network/parse failure so the caller falls back to direct scraping.
   */
  private fun fetchServerPromoFeed(): List<StorePromo>? {
    val body = httpGet("$BAKED_SERVER_URL/api/promos?live=1", timeoutMs = 7500) ?: return null
    val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
    val arr = (root["promos"] as? JsonArray) ?: return null
    return arr.mapNotNull { el -> (el as? JsonObject)?.let(::parseServerPromo) }
  }

  internal fun parseServerPromo(obj: JsonObject): StorePromo? {
    val storeId = obj.string("storeId")
    if (storeId.isEmpty()) return null
    val titlePl = obj.string("productTitlePl")
    val titleUk = obj.string("productTitleUk")
    var ingredientId = obj.string("ingredientId")
    if (ingredientId.isBlank() || ingredientId !in knownCatalogIds) {
      // The server's own matcher may not yet know ids we only added to SeedCatalog on-device
      // (burger_buns, garlic_sauce, cheddar, toilet_paper, frozen_fries, ...); try our rules too.
      ingredientId = matchRule(titlePl)?.ingredientId ?: matchRule(titleUk)?.ingredientId.orEmpty()
    }
    val mechanicType = PromoMechanicType.entries.firstOrNull { it.name == obj.string("mechanicType") }
      ?: PromoMechanicType.SINGLE_DISCOUNT
    return StorePromo(
      id = obj.string("id").ifBlank { "live_${storeId}_${titlePl.hashCode()}" },
      storeId = storeId,
      ingredientId = ingredientId,
      productTitlePl = titlePl,
      productTitleUk = titleUk,
      packQty = (obj["packQty"] as? JsonPrimitive)?.doubleOrNull ?: 1.0,
      packUnitCode = obj.string("packUnitCode").ifBlank { "pcs" },
      promoPrice = (obj["promoPrice"] as? JsonPrimitive)?.doubleOrNull ?: 0.0,
      regularPrice = (obj["regularPrice"] as? JsonPrimitive)?.doubleOrNull ?: 0.0,
      discountPercent = (obj["discountPercent"] as? JsonPrimitive)?.intOrNull ?: 0,
      validLabel = obj.string("validLabel").ifBlank { "Gazetka tygodnia" },
      imageUrl = obj.string("imageUrl"),
      mechanicType = mechanicType,
      minBuyQty = (obj["minBuyQty"] as? JsonPrimitive)?.intOrNull ?: 1,
      freeQty = (obj["freeQty"] as? JsonPrimitive)?.intOrNull ?: 0,
      secondDiscountPercent = (obj["secondDiscountPercent"] as? JsonPrimitive)?.intOrNull ?: 0,
      promoBadgePl = obj.string("promoBadgePl"),
      promoBadgeUk = obj.string("promoBadgeUk"),
      loyaltyCard = obj.string("loyaltyCard"),
      limitLabel = obj.string("limitLabel")
    )
  }

  suspend fun fetchLivePolishPromos(): List<StorePromo> = withContext(Dispatchers.IO) {
    val storeIds = SeedCatalog.stores.map { it.id }

    val serverFeed = runCatching { fetchServerPromoFeed() }.getOrNull()
    if (serverFeed != null && serverFeed.size >= MIN_RICH_SERVER_FEED_SIZE) {
      val byStore = serverFeed.groupBy { it.storeId }
      val perStore = coroutineScope {
        storeIds.map { storeId ->
          async {
            val fromServer = byStore[storeId].orEmpty()
            if (fromServer.size >= 4) {
              fromServer
            } else {
              val servedIngIds = fromServer.map { it.ingredientId }.filter { it.isNotBlank() }.toSet()
              val direct = runCatching { scrapeBlixStore(storeId) }.getOrDefault(emptyList())
                .filterNot { it.ingredientId in servedIngIds }
              val supplemented = fromServer + direct
              if (supplemented.size >= 4) {
                supplemented
              } else {
                val haveIds = supplemented.map { it.ingredientId }.filter { it.isNotBlank() }.toSet()
                supplemented + SeedCatalog.defaultPromos.filter { it.storeId == storeId && it.ingredientId !in haveIds }
              }
            }
          }
        }.awaitAll()
      }
      return@withContext perStore.flatten()
    }

    // Server feed unreachable or only a curated default set: fall back to scraping Blix directly.
    val perStore = coroutineScope {
      storeIds.map { storeId ->
        async {
          val live = runCatching { scrapeBlixStore(storeId) }.getOrDefault(emptyList())
          val fallbacks = SeedCatalog.defaultPromos.filter { it.storeId == storeId }
          if (live.size >= 4) {
            live
          } else {
            val liveIngIds = live.map { it.ingredientId }.filter { it.isNotBlank() }.toSet()
            live + fallbacks.filterNot { it.ingredientId in liveIngIds }
          }
        }
      }.awaitAll()
    }
    perStore.flatten()
  }

  private data class LeafletRef(val url: String, val name: String, val start: LocalDateTime?, val end: LocalDateTime?)

  private data class RawOffer(
    val name: String,
    val brand: String,
    val priceGrosze: Double,
    val percentDiscount: Int,
    val imageUrl: String,
    val leafletId: Long,
    val start: LocalDateTime?,
    val end: LocalDateTime?
  )

  /**
   * All grocery promotions currently in a store's Blix leaflets: every current or about-to-start
   * leaflet is read (not only the main one), and every food/drink offer in it is kept. Appliances,
   * cosmetics, cleaning products, pet food, toys, plants and alcohol are left out (see [GroceryClassifier]).
   */
  private suspend fun scrapeBlixStore(storeId: String): List<StorePromo> {
    val storeHtml = httpGet("https://blix.pl/sklep/$storeId/") ?: return emptyList()
    val now = LocalDateTime.now(warsaw)
    val leaflets = findCurrentLeaflets(storeId, storeHtml, now)

    val offersPerLeaflet = coroutineScope {
      leaflets.map { leaflet ->
        async { leafletDownloads.withPermit { runCatching { fetchLeafletOffers(leaflet.url) }.getOrDefault(emptyList()) } }
      }.awaitAll()
    }

    val seen = HashSet<String>()
    val promos = ArrayList<StorePromo>()
    for (offers in offersPerLeaflet) {
      val keep = GroceryClassifier.selectGroceries(offers.map { it.name })
      offers.forEachIndexed { i, offer ->
        if (!keep[i] && matchRule(offer.name) == null) return@forEachIndexed
        if (offer.end != null && offer.end.isBefore(now)) return@forEachIndexed
        if (offer.start != null && offer.start.isAfter(now.plusDays(UPCOMING_DAYS))) return@forEachIndexed
        // Price 0 = Blix lists the deal without a price (multi-buy etc.); it's still a promotion, so keep it.
        if (offer.priceGrosze < 0.0 || offer.priceGrosze > MAX_PRICE_GROSZE) return@forEachIndexed
        // The same product is often in two leaflets (e.g. "Od czwartku" and its counter-service variant).
        val dedupeKey = GroceryClassifier.normalize(offer.name) + "|" + offer.priceGrosze.roundToInt()
        if (!seen.add(dedupeKey)) return@forEachIndexed
        promos.add(toStorePromo(storeId, offer, dedupeKey, now))
      }
    }
    return promos
  }

  private fun findCurrentLeaflets(storeId: String, storeHtml: String, now: LocalDateTime): List<LeafletRef> {
    val byUrl = LinkedHashMap<String, LeafletRef>()
    for (m in leafletCardRx.findAll(storeHtml)) {
      if (m.groupValues[1] != storeId) continue
      val url = "https://blix.pl/sklep/$storeId/gazetka/${m.groupValues[2]}/"
      if (url in byUrl) continue
      byUrl[url] = LeafletRef(
        url = url,
        name = m.groupValues[3].replace("&amp;", "&"),
        start = parseOrNull(m.groupValues[4].trim(), cardDateFormat),
        end = parseOrNull(m.groupValues[5].trim(), cardDateFormat)
      )
    }
    if (byUrl.isEmpty()) {
      // Page layout changed: fall back to every leaflet link and let the offer dates do the filtering.
      val linkRx = Regex("""(?:https://blix\.pl)?(/sklep/$storeId/gazetka/\d+/)""", RegexOption.IGNORE_CASE)
      for (m in linkRx.findAll(storeHtml)) {
        val url = "https://blix.pl${m.groupValues[1]}"
        byUrl.getOrPut(url) { LeafletRef(url, "", null, null) }
      }
    }
    return byUrl.values
      .filter { it.end == null || !it.end.isBefore(now) }
      .filter { it.start == null || !it.start.isAfter(now.plusDays(UPCOMING_DAYS)) }
      .filterNot { GroceryClassifier.isNonFoodLeaflet(it.name) }
      .take(MAX_LEAFLETS_PER_STORE)
  }

  private fun fetchLeafletOffers(url: String): List<RawOffer> {
    val line = httpFindLine(url, "window.offers") ?: return emptyList()
    val offersJson = windowOffersRx.find(line)?.groupValues?.getOrNull(1) ?: return emptyList()
    val arr = runCatching { json.parseToJsonElement(offersJson).jsonArray }.getOrNull() ?: return emptyList()
    return arr.mapNotNull { el ->
      val obj = el as? JsonObject ?: return@mapNotNull null
      val name = obj.string("name").trim()
      if (name.isEmpty()) return@mapNotNull null
      RawOffer(
        name = name,
        brand = obj.string("brandName").trim(),
        priceGrosze = (obj["price"] as? JsonPrimitive)?.doubleOrNull ?: 0.0,
        percentDiscount = (obj["percentDiscount"] as? JsonPrimitive)?.intOrNull ?: 0,
        imageUrl = obj.string("image").trim(),
        leafletId = (obj["leafletId"] as? JsonPrimitive)?.longOrNull ?: 0L,
        start = offerDate(obj["dateStart"]),
        end = offerDate(obj["dateEnd"])
      )
    }
  }

  private fun JsonObject.string(key: String): String =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()

  private fun offerDate(el: JsonElement?): LocalDateTime? {
    val raw = (el as? JsonObject)?.string("date").orEmpty()
    return if (raw.length >= 19) parseOrNull(raw.take(19), offerDateFormat) else null
  }

  private fun parseOrNull(text: String, format: DateTimeFormatter): LocalDateTime? =
    try {
      LocalDateTime.parse(text, format)
    } catch (_: DateTimeParseException) {
      null
    }

  internal data class MultiBuyHints(
    val mechanicType: PromoMechanicType,
    val minBuyQty: Int,
    val freeQty: Int,
    val secondDiscountPercent: Int,
    val promoBadgePl: String,
    val promoBadgeUk: String
  )

  private val buyXGetYRx = Regex("""(\d+)\s*\+\s*(\d+)\s*(?:szt\.?\s*)?gratis""", RegexOption.IGNORE_CASE)
  private val secondPercentOffRx1 = Regex("""drug[aiy]?\w*\s*(?:produkt\s*)?-?\s*(\d{2})\s*%\s*(?:ta[nń]iej)?""", RegexOption.IGNORE_CASE)
  private val secondPercentOffRx2 = Regex("""2\.?\s*produkt\s*-?(\d{2})\s*%""", RegexOption.IGNORE_CASE)
  private val multiBuyPriceRx = Regex("""(?:przy zakupie|ka[żz]d[ąa] z|kup)\s*(\d+)\s*(?:szt|opak|butel|pusz)""", RegexOption.IGNORE_CASE)

  /** Parses "1+1 gratis", "2+2 gratis", "drugi produkt 70% taniej", "przy zakupie 2 szt." from a leaflet title. */
  internal fun parseMultiBuyHints(name: String): MultiBuyHints? {
    val buyXGetY = buyXGetYRx.find(name)
    if (buyXGetY != null) {
      val x = buyXGetY.groupValues[1].toIntOrNull() ?: 1
      val y = buyXGetY.groupValues[2].toIntOrNull() ?: 0
      return MultiBuyHints(PromoMechanicType.BUY_X_GET_Y_FREE, x + y, y, 0, "$x+$y GRATIS", "$x+$y БЕЗКОШТОВНО")
    }
    val secondOff = secondPercentOffRx1.find(name) ?: secondPercentOffRx2.find(name)
    if (secondOff != null) {
      val pct = secondOff.groupValues[1].toIntOrNull() ?: 0
      if (pct in 1..90) {
        return MultiBuyHints(PromoMechanicType.SECOND_PERCENT_OFF, 2, 0, pct, "Drugi -$pct%", "Другий -$pct%")
      }
    }
    val multiBuy = multiBuyPriceRx.find(name)
    if (multiBuy != null) {
      val qty = multiBuy.groupValues[1].toIntOrNull() ?: 1
      if (qty >= 2) {
        return MultiBuyHints(PromoMechanicType.MULTI_BUY_PRICE, qty, 0, 0, "Przy zakupie $qty szt.", "При купівлі $qty шт")
      }
    }
    return null
  }

  private fun toStorePromo(storeId: String, offer: RawOffer, dedupeKey: String, now: LocalDateTime): StorePromo {
    val rule = matchRule(offer.name)
    val multiBuy = parseMultiBuyHints(offer.name)
    val promoPrice = kotlin.math.round(offer.priceGrosze) / 100.0

    // Blix rarely publishes the regular price. Show a discount only when there is a real basis for it
    // (Blix's own percentage, or a reference shelf price for a known ingredient); never invent one.
    var discountPct = 0
    var regularPrice = promoPrice
    if (offer.percentDiscount in 1..90) {
      discountPct = offer.percentDiscount
      regularPrice = kotlin.math.round((promoPrice / (1.0 - discountPct / 100.0)) * 100.0) / 100.0
    } else if (rule != null && promoPrice > 0.0 && promoPrice < rule.refPrice * 0.92) {
      regularPrice = rule.refPrice
      discountPct = (((regularPrice - promoPrice) / regularPrice) * 100.0).roundToInt()
    }

    val brand = offer.brand
    val fullPl = if (brand.isNotEmpty() && !offer.name.contains(brand, ignoreCase = true) && !brand.equals(storeId, ignoreCase = true)) {
      "${offer.name} $brand"
    } else offer.name

    val validLabel = when {
      offer.start != null && offer.start.isAfter(now) -> "Od ${offer.start.format(labelDateFormat)}"
      offer.end != null -> "Do ${offer.end.format(labelDateFormat)}"
      else -> "Gazetka tygodnia"
    }

    val pack = GroceryClassifier.parsePackSize(offer.name)
    val crc = CRC32().apply { update(dedupeKey.toByteArray()) }.value.toString(16)

    return StorePromo(
      id = "live_${storeId}_${offer.leafletId}_$crc",
      storeId = storeId,
      // Offers that don't map to a recipe ingredient are still shown; they just aren't linked to dishes.
      ingredientId = rule?.ingredientId.orEmpty(),
      productTitlePl = fullPl.take(80),
      productTitleUk = if (rule != null) "${rule.ukPrefix} · ${offer.name.take(36)}" else fullPl.take(80),
      packQty = pack?.qty ?: rule?.packQty ?: 1.0,
      packUnitCode = pack?.unitCode ?: rule?.unitCode ?: "pcs",
      promoPrice = promoPrice,
      regularPrice = regularPrice,
      discountPercent = discountPct.coerceIn(0, 90),
      validLabel = validLabel,
      imageUrl = offer.imageUrl,
      mechanicType = multiBuy?.mechanicType ?: PromoMechanicType.SINGLE_DISCOUNT,
      minBuyQty = multiBuy?.minBuyQty ?: 1,
      freeQty = multiBuy?.freeQty ?: 0,
      secondDiscountPercent = multiBuy?.secondDiscountPercent ?: 0,
      promoBadgePl = multiBuy?.promoBadgePl.orEmpty(),
      promoBadgeUk = multiBuy?.promoBadgeUk.orEmpty()
    )
  }

  companion object {
    const val BAKED_SERVER_URL = "https://menu-spizarnia.vercel.app"

    /** Bumped when the promo feed changes shape, so cached promos from an older app version are refetched. */
    const val PROMO_FEED_FORMAT = "all-groceries-v3-multibuy"

    /** Leaflets starting within this many days are included (labelled "Od dd.MM"). */
    private const val UPCOMING_DAYS = 3L
    private const val MAX_LEAFLETS_PER_STORE = 20
    private const val MAX_PRICE_GROSZE = 50_000.0

    /** Below this many promos across all stores, the server feed is just curated defaults, not a live scrape. */
    private const val MIN_RICH_SERVER_FEED_SIZE = 30
  }
}

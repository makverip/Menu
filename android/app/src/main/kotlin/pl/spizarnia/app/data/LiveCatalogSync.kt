package pl.spizarnia.app.data

import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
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
import pl.spizarnia.app.domain.Lookalikes
import pl.spizarnia.app.model.PromoMechanicType
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.AisleCategory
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

  /**
   * Deli/processed variants of the same word: "Schab pieczony", "Szynka w plastrach",
   * "Kiełbasa z karkówki" are ready-to-eat products sold per 100 g, never raw meat priced per kg.
   */
  private val processedMeat = listOf(
    rx("pieczon"), rx("w[ęe]dzon"), rx("plastr"), rx("w[ęe]dlin"),
    rx("kabanos"), rx("par[óo]wk"), rx("kie[łl]bas"), rx("pasztet")
  )

  /**
   * Sweets, snacks, teas, cheeses and baked goods that merely *name* a fruit, vegetable or
   * condiment: "Batonik … banan-jabłko" is not a banana and "Chipsy miód na ostro" is not honey.
   * Matched against the full offer name, not its [productHead].
   */
  private val lookalikeExcludes = listOf(
    rx("baton"), rx("mleczko"), rx("ptasie"), rx("alpejskie"), rx("chips"), rx("chrupk"),
    rx("herbat"), rx("[śs]led[źz]"), rx("sledz"), rx("\\bser\\b"), rx("chleb"),
    rx("bu[łl]k"), rx("bagiet")
  )

  private val berryExcludes = listOf(
    rx("d[żz]em"), rx("sok"), rx("jogurt"), rx("herbat"), rx("[żz]elk"), rx("cukierk"),
    rx("galaretk"), rx("kisiel"), rx("syrop"), rx("serek"), rx("danio"), rx("budy[nń]"),
    rx("lody"), rx("nap[óo]j"), rx("mus\\b"), rx("smoothie"), rx("kaszk"), rx("od[żz]ywk"),
    rx("piwo"), rx("izotonik"), rx("mro[źz]n"), rx("mro[żz]on"), rx("pierog"), rx("ciast"),
    rx("wafel"), rx("p[łl]atk"), rx("p[łl]yn"), rx("balsam"), rx("krem"), rx("deser")
  )

  /**
   * Whipping cream printed as "Śmietana 30%" / "36%" or "kremówka" (Auchan's Mlekovita/Piątnica
   * offer): it is cream_30, never the sour cream the bare word "śmietana" would otherwise claim.
   */
  private val whippingCream = listOf(
    rx("[śs]mietan\\S*\\s*(?:30|36)(?:\\s*%|\\b)"), rx("[śs]mietan\\S* krem[óo]wk")
  )

  /** Fresh meat and loose produce are sold by weight: one "pack" is 1 kg, so "9,99 zł/kg" stays 9,99 zł. */
  private val rules = listOf(
    OfferRule("chicken_fillet", 1000.0, "g", 24.99, "Куряче філе", listOf(rx("filet z piersi"), rx("pier[śs] z kurczaka"), rx("mi[ęe]so z piersi kurczaka")), listOf(rx("karm"), rx("pies"), rx("kot"), rx("zupk"), rx("indyk"), rx("kacz"), rx("g[ęe]si"), rx("gotowan"), rx("krakus")) + processedMeat),
    OfferRule("minced_meat", 500.0, "g", 12.49, "Фарш", listOf(rx("mi[ęe]so mielone"), rx("mielon[ae] z [łl]opatki"), rx("mielon[ae] wieprzow")), listOf(rx("karm"))),
    OfferRule("pork_loin", 1000.0, "g", 18.99, "Свинина свіжа", listOf(rx("\\bschab\\b")), listOf(rx("karm"), rx("nadziewan"), rx("morli"), rx("z w[ęe]dzarni"), rx("przypraw"), rx("[śs]liwk"), rx("krakus")) + processedMeat),
    OfferRule("pork_shoulder", 1000.0, "g", 15.99, "Свиняча лопатка", listOf(rx("[łl]opatka wieprzow")), listOf(rx("karm"), rx("mielon")) + processedMeat),
    OfferRule("pork_knuckle", 1000.0, "g", 12.99, "Свиняча голяшка", listOf(rx("golonka")), listOf(rx("karm")) + processedMeat),
    OfferRule("veal_meat", 1000.0, "g", 49.99, "Телятина", listOf(rx("ciel[ęe]cin")), listOf(rx("karm")) + processedMeat),
    OfferRule("whole_chicken", 1000.0, "g", 11.99, "Курка ціла", listOf(rx("kurczak ca[łl]y"), rx("kurczak [śs]wie[żz]y ca[łl]y")), listOf(rx("karm")) + processedMeat),
    OfferRule("turkey_breast_fillet", 1000.0, "g", 29.99, "Філе індички", listOf(rx("filet z indyka"), rx("pier[śs] z indyka"), rx("indyk\\W+filet z piersi")), listOf(rx("karm")) + processedMeat),
    OfferRule("bacon_ham", 200.0, "g", 8.99, "Бекон / Шинка", listOf(rx("\\bboczek\\b"), rx("\\bszynka\\b"), rx("pol[ęe]dwica sopocka")), listOf(rx("karm"), rx("chips"))),
    OfferRule("kabanosy_sausage", 180.0, "g", 9.99, "Кабаноси", listOf(rx("\\bkabanosy\\b")), listOf(rx("karm"))),
    OfferRule("sausage", 400.0, "g", 11.99, "Ковбаса / Сосиски", listOf(rx("kie[łl]basa"), rx("par[óo]wki")), listOf(rx("karm"))),
    OfferRule("clarified_butter", 200.0, "g", 14.99, "Масло гхі", listOf(rx("mas[łl]o klarowan"))),
    OfferRule("butter", 200.0, "g", 7.49, "Масло вершкове", listOf(rx("\\bmas[łl]o\\b")), listOf(rx("orzechow"), rx("migda[łl]"), rx("cia[łl]a"), rx("kosmet"), rx("maselnicz"), rx("klarowan"), rx("chips"))),
    OfferRule("milk", 1000.0, "ml", 3.99, "Молоко 1 л", listOf(rx("\\bmleko\\b")), listOf(rx("kokosow"), rx("zag[ęe]szcz"), rx("proszk"), rx("modyfikow"), rx("czekolad"), rx("cia[łl]a"), rx("czyszcz"), rx("smakow"), rx("o smaku"), rx("truskaw"), rx("wanili"))),
    OfferRule("eggs", 10.0, "pcs", 10.49, "Яйця 10 шт", listOf(rx("\\bjaja\\b"), rx("\\bjajka\\b")), listOf(rx("czekolad"), rx("kinder"), rx("niespodzian"), rx("majonez"), rx("makaron"))),
    OfferRule("cottage_cheese", 200.0, "g", 3.29, "Зернистий сир", listOf(rx("serek wiejski"))),
    OfferRule("twarog", 250.0, "g", 5.49, "Сир кисломолочний", listOf(rx("twar[óo]g"), rx("ser bia[łl]y")), listOf(rx("sernik"), rx("^deser\\b"), rx("almette"))),
    // Polish ripened cheeses are sold under their regional name ("Ser Koryciński", "Ser Tylżycki"):
    // matching only "ser żółty" left them to be claimed by whatever their flavour list named.
    OfferRule(
      "hard_cheese", 300.0, "g", 11.99, "Сир твердий",
      listOf(
        rx("ser koryci[ńn]sk"), rx("ser podlask"), rx("ser rycki"), rx("ser liliput"),
        rx("ser maasdam"), rx("ser radamer"), rx("ser tyl[żz]yck"), rx("ser dziugas"),
        rx("ser bursztyn"), rx("ser gouda"), rx("ser edam"), rx("ser salami"), rx("ser morsk"),
        rx("ser kr[óo]lewsk"), rx("ser [żz][óo][łl]t"), rx("ser w plastr"), rx("ser w kawa[łl]k")
      ),
      listOf(rx("topion"), rx("ple[śs]niow"))
    ),
    OfferRule("mozzarella", 125.0, "g", 4.99, "Моцарела", listOf(rx("mozzarella")), listOf(rx("pizza"))),
    OfferRule("sour_cream", 330.0, "g", 5.99, "Сметана", listOf(rx("[śs]mietana")), listOf(rx("lod"), rx("chips"), rx("sos")) + whippingCream),
    OfferRule("yogurt", 400.0, "g", 5.49, "Йогурт", listOf(rx("jogurt naturalny"), rx("jogurt grecki"), rx("\\bskyry?\\b")), listOf(rx("pitny"), rx("deserow"), rx("jogobella"), rx("owocow"), rx("o smaku"), rx("wi[śs]ni"), rx("truskaw"), rx("malin"), rx("wanili")) + lookalikeExcludes),
    OfferRule("kefir", 400.0, "g", 3.49, "Кефір", listOf(rx("\\bkefir"), rx("ma[śs]lank")), listOf(rx("owocow"), rx("truskaw"), rx("malin"), rx("smak"))),
    OfferRule("potatoes", 1000.0, "g", 3.49, "Картопля", listOf(rx("\\bziemniaki\\b")), listOf(rx("chips"), rx("frytk"), rx("puree"))),
    OfferRule("cherry_tomatoes", 250.0, "g", 5.99, "Помідори чері", listOf(rx("pomidorki"), rx("pomidory koktajlow"), rx("pomidory papryczkow"), rx("pomidory cherry")), listOf(rx("pusz"), rx("suszon"), rx("sos"))),
    OfferRule("tomatoes", 1000.0, "g", 8.99, "Помідори", listOf(rx("\\bpomidory\\b"), rx("\\bpomidor\\b")), listOf(rx("passata"), rx("koncentrat"), rx("ketchup"), rx("sos"), rx("zupa"), rx("pusz"), rx("suszon"), rx("koktajlow"), rx("papryczkow"), rx("cherry")) + lookalikeExcludes),
    OfferRule("cucumber", 1000.0, "g", 6.49, "Огірки", listOf(rx("\\bog[óo]rki\\b"), rx("\\bog[óo]rek\\b")), listOf(rx("kiszon"), rx("konserwow"), rx("korniszon"))),
    OfferRule("mushrooms", 500.0, "g", 7.49, "Печериці", listOf(rx("\\bpieczarki\\b")), listOf(rx("marynowan"), rx("sos"), rx("zupa"))),
    OfferRule("oyster_mushrooms", 400.0, "g", 9.99, "Гливи", listOf(rx("boczniak")), listOf(rx("marynowan"), rx("sos"))),
    OfferRule("onion", 1000.0, "g", 4.49, "Цибуля", listOf(rx("\\bcebula\\b")), listOf(rx("chips"), rx("pra[żz]on"))),
    OfferRule("carrot", 1000.0, "g", 4.29, "Морква", listOf(rx("\\bmarchew")), listOf(rx("sok"), rx("nektar"))),
    OfferRule("red_cabbage", 1.0, "pcs", 5.49, "Червона капуста", listOf(rx("kapusta czerwona"))),
    OfferRule("savoy_cabbage", 1.0, "pcs", 5.99, "Савойська капуста", listOf(rx("kapusta w[łl]oska"))),
    OfferRule("chinese_cabbage", 1000.0, "g", 4.99, "Пекінська капуста", listOf(rx("kapusta peki[ńn]ska"))),
    OfferRule("cabbage", 1000.0, "g", 5.49, "Капуста", listOf(rx("\\bkapusta\\b")), listOf(rx("kiszon"), rx("czerwon"), rx("w[łl]osk"), rx("peki[ńn]sk"), rx("zasma[żz]"), rx("z grzybami"))),
    OfferRule("avocado", 1.0, "pcs", 5.99, "Авокадо", listOf(rx("\\bawokado\\b")), listOf(rx("olej"), rx("krem"))),
    OfferRule("banana", 1000.0, "g", 6.99, "Банани", listOf(rx("\\bbanany\\b"), rx("\\bbanan\\b")), listOf(rx("sok"), rx("nektar"), rx("mus")) + lookalikeExcludes),
    OfferRule("apples", 1000.0, "g", 4.99, "Яблука", listOf(rx("\\bjab[łl]ka\\b")), listOf(rx("sok"), rx("ocet"), rx("mus"))),

    OfferRule("frozen_strawberries", 300.0, "g", 9.99, "Заморожена полуниця", listOf(rx("truskawki mro[żz]on"))),
    // Fresh berries only: the word also names juices, yoghurts, jellies, ice cream, beer and cosmetics.
    OfferRule("berries", 250.0, "g", 11.99, "Полуниця", listOf(rx("truskawk")), berryExcludes),
    OfferRule("berries", 250.0, "g", 11.99, "Лохина", listOf(rx("bor[óo]wk")), berryExcludes),
    OfferRule("berries", 250.0, "g", 11.99, "Малина", listOf(rx("malin")), berryExcludes),
    OfferRule("pasta", 500.0, "g", 6.49, "Макарони", listOf(rx("\\bmakaron\\b"), rx("\\bspaghetti\\b")), listOf(rx("makaronik"), rx("zupk"), rx("^sos\\b"), rx("pomys[łl] na"), rx("dla niemowl"), rx("obiadek"), rx("s[łl]oiczek"))),
    OfferRule("rice", 400.0, "g", 6.29, "Рис", listOf(rx("\\bry[żz]\\b")), listOf(rx("wafle"), rx("nap[óo]j"), rx("mleko"), rx("mleczno"), rx("kaszk"), rx("deser"))),
    OfferRule("buckwheat", 400.0, "g", 5.99, "Гречка", listOf(rx("kasza gryczana"))),
    OfferRule("oatmeal", 500.0, "g", 4.99, "Вівсянка", listOf(rx("p[łl]atki owsiane")), listOf(rx("ciastk"), rx("baton"))),
    OfferRule("flour", 1000.0, "g", 3.99, "Борошно", listOf(rx("\\bm[ąa]ka\\b"))),
    OfferRule("pierogi_frozen", 400.0, "g", 8.99, "Вареники", listOf(rx("\\bpierogi\\b"))),
    OfferRule("oil", 1000.0, "ml", 9.89, "Олія", listOf(rx("olej rzepakow"), rx("olej s[łl]onecznikow"), rx("olej kujawski"), rx("oliwa z oliwek")), listOf(rx("silnik"))),
    OfferRule("tomato_paste", 200.0, "g", 4.49, "Томатна паста", listOf(rx("koncentrat pomidorow"))),
    OfferRule("tomato_passata", 500.0, "g", 6.29, "Томатна пасата", listOf(rx("passata"), rx("przecier pomidorow"))),
    OfferRule("canned_tomatoes", 400.0, "g", 4.49, "Томати у власному соку", listOf(rx("pomidory krojone"), rx("pomidory pelati"), rx("pomidory ca[łl]e w puszce"))),
    OfferRule("parmesan", 150.0, "g", 11.99, "Пармезан", listOf(rx("parmigiano"), rx("parmezan"), rx("grana padano"))),
    OfferRule("feta_cheese", 200.0, "g", 6.49, "Сир фета", listOf(rx("ser feta"), rx("ser sa[łl]atkow"), rx("\\bfavita\\b"))),
    OfferRule("cream_cheese", 150.0, "g", 4.99, "Крем-сир", listOf(rx("serek [śs]mietankow"), rx("\\balmette\\b"), rx("\\bphiladelphia\\b"), rx("tw[óo]j smak"))),
    OfferRule("tuna_canned", 160.0, "g", 6.99, "Тунець консервований", listOf(rx("\\btu[ńn]czyk\\b")), listOf(rx("karm"), rx("kot"))),
    OfferRule("smoked_salmon", 100.0, "g", 15.99, "Копчений лосось", listOf(rx("\\b[łl]oso(?:[śs]|sie)\\b.* w[ęe]dzon"), rx("w[ęe]dzony [łl]oso[śs]\\b")), listOf(rx("karm"))),
    OfferRule("salmon_fish", 250.0, "g", 16.99, "Лосось / Риба", listOf(rx("\\b[łl]oso[śs]\\b"), rx("filet z dorsza"), rx("filet z miruny")), listOf(rx("karm"), rx("\\bsushi\\b"), rx("\\bwrap\\b"), rx("w[ęe]dzon"), rx("marynowan"), rx("pieczon"))),
    OfferRule("beef_meat", 1000.0, "g", 39.99, "Яловичина", listOf(rx("wo[łl]owin"), rx("udziec wo[łl]ow"), rx("gulaszowe wo[łl]ow")), listOf(rx("karm"), rx("mielon")) + processedMeat),
    OfferRule("soy_sauce", 150.0, "ml", 6.99, "Соєвий соус", listOf(rx("sos sojow"))),
    OfferRule("coconut_milk", 400.0, "ml", 6.49, "Кокосове молоко", listOf(rx("mleczko kokosow"), rx("mleko kokosow"))),
    OfferRule("tortilla", 6.0, "pcs", 5.99, "Тортилья", listOf(rx("\\btortill"), rx("wrapy pszenne")), listOf(rx("strips"), rx("chips"))),
    OfferRule("rice_noodles", 200.0, "g", 5.99, "Рисова локшина", listOf(rx("makaron ry[żz]ow"), rx("makaron udon"), rx("makaron chow mein"))),
    OfferRule("gnocchi", 500.0, "g", 5.49, "Ньокі / Копитка", listOf(rx("\\bgnocchi\\b"), rx("\\bkopytka\\b"))),
    OfferRule("cornmeal", 400.0, "g", 4.29, "Кукурудзяна крупа", listOf(rx("kasza kukurydzian"), rx("\\bpolenta\\b"))),
    OfferRule("dry_beans", 500.0, "g", 7.99, "Квасоля суха", listOf(rx("fasola ja[sś]"), rx("fasola sucha"), rx("fasola \\p{L}+ sucha"))),
    OfferRule("salo", 300.0, "g", 7.99, "Сало", listOf(rx("s[łl]onin"))),
    OfferRule("nori", 5.0, "pcs", 8.99, "Норі", listOf(rx("\\bnori\\b"))),
    OfferRule("miso_paste", 300.0, "g", 14.99, "Паста місо", listOf(rx("pasta miso"))),
    OfferRule("tofu", 180.0, "g", 6.49, "Тофу", listOf(rx("\\btofu\\b")), listOf(rx("w[ęe]dzon"), rx("deser"))),
    OfferRule("beef_tripe", 500.0, "g", 11.99, "Яловичий рубець", listOf(rx("\\bflaki wo[łl]ow")), listOf(rx("zup"), rx("zamojsk"), rx("w rosole"))),
    OfferRule("cod_liver", 120.0, "g", 9.99, "Печінка тріски", listOf(rx("w[ąa]tr[óo]b\\p{L}* (z )?dorsz"))),
    OfferRule("squid", 400.0, "g", 19.99, "Кальмари", listOf(rx("\\bkalmar"))),
    OfferRule("kale", 200.0, "g", 4.99, "Капуста кейл", listOf(rx("\\bjarmu[żz]")), listOf(rx("chips"), rx("smoothie"))),
    OfferRule("lard", 200.0, "g", 3.49, "Смалець", listOf(rx("\\bsmalec\\b")), listOf(rx("pasztet"))),
    OfferRule("lavash", 3.0, "pcs", 6.49, "Лаваш", listOf(rx("\\blawasz"))),
    OfferRule("tortellini", 250.0, "g", 6.99, "Тортеліні", listOf(rx("\\btortellin"))),
    OfferRule("rhubarb", 500.0, "g", 4.99, "Ревінь", listOf(rx("\\brabarbar")), listOf(rx("kompot"), rx("ciast"), rx("\\bsok"), rx("nap[óo]j"), rx("d[żz]em"))),
    OfferRule("kohlrabi", 1.0, "pcs", 2.49, "Кольрабі", listOf(rx("\\bkalarep"))),
    OfferRule("arugula", 100.0, "g", 3.99, "Рукола", listOf(rx("\\brukol")), listOf(rx("pesto"))),
    OfferRule("sprats_in_oil", 160.0, "g", 5.49, "Шпроти в олії", listOf(rx("szprot\\p{L}* w oleju"))),
    OfferRule("cranberry_sauce", 200.0, "g", 6.49, "Журавлиний соус", listOf(rx("[żz]urawina do"))),
    OfferRule("canned_beans", 400.0, "g", 3.99, "Квасоля консервована", listOf(rx("fasola czerwona"), rx("fasola bia[łl]a"))),
    OfferRule("chickpeas", 400.0, "g", 4.29, "Нут", listOf(rx("ciecierzyc"))),
    OfferRule("pesto", 190.0, "g", 6.99, "Соус песто", listOf(rx("\\bpesto\\b")), listOf(rx("\\bserek\\b"), rx("\\bser\\b"), rx("oliwki"))),
    OfferRule("olives", 150.0, "g", 5.49, "Оливки", listOf(rx("\\boliwki\\b"))),
    OfferRule("pickles", 400.0, "g", 6.49, "Квашені огірки", listOf(rx("og[óo]rki kiszon"))),
    OfferRule("sauerkraut", 500.0, "g", 4.99, "Квашена капуста", listOf(rx("kapusta kiszon"))),
    OfferRule("zurek_starter", 500.0, "ml", 3.99, "Закваска на журек", listOf(rx("zakwas na [żz]urek"), rx("[żz]urek domowy"))),
    OfferRule("bell_pepper", 1000.0, "g", 9.99, "Перець солодкий", listOf(rx("papryka czerwon"), rx("papryka [żz][óo][łl]t")), listOf(rx("chips"), rx("mielon"))),
    OfferRule("spinach", 200.0, "g", 5.49, "Шпинат", listOf(rx("\\bszpinak\\b"))),
    OfferRule("cream_30", 250.0, "ml", 5.99, "Вершки", listOf(rx("[śs]mietanka 30"), rx("[śs]mietanka 36"), rx("[śs]mietanka krem[óo]wk")) + whippingCream),
    OfferRule("walnuts", 150.0, "g", 8.99, "Волоські горіхи", listOf(rx("orzechy w[łl]oski")), listOf(rx("czekolad"), rx("w miodzie"))),
    OfferRule("cashews", 150.0, "g", 11.99, "Кеш'ю", listOf(rx("nerkowc")), listOf(rx("czekolad"), rx("mi[óo]d"), rx("mieszank"), rx("nap[óo]j"))),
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
    OfferRule("frozen_fries", 1000.0, "g", 7.99, "Заморожена картопля фрі", listOf(rx("\\bfrytki\\b")), listOf(rx("jab[łl]"), rx("batat"))),
    OfferRule("frozen_pizza", 400.0, "g", 10.99, "Заморожена піца", listOf(rx("pizza mro[żz]on"))),
    OfferRule("chicken_nuggets", 250.0, "g", 9.49, "Курячі нагетси", listOf(rx("nuggetsy"))),
    OfferRule("fish_fingers", 250.0, "g", 9.99, "Рибні палички", listOf(rx("paluszki rybn"))),
    OfferRule("pelmeni_dumplings", 400.0, "g", 10.99, "Пельмені", listOf(rx("pielmieni"))),
    OfferRule("vanilla_ice_cream", 500.0, "g", 9.99, "Морозиво", listOf(rx("\\blody\\b.*(?:wanil|[śs]mietank)")), listOf(rx("balsam"))),
    OfferRule("milk_chocolate", 100.0, "g", 5.99, "Молочний шоколад", listOf(rx("czekolada mleczna"))),
    OfferRule("dark_chocolate", 100.0, "g", 6.49, "Чорний шоколад", listOf(rx("czekolada gorzka")), listOf(rx("truskaw"), rx("nadzien"), rx("orzech"))),
    OfferRule("potato_chips_salted", 150.0, "g", 6.99, "Солоні чіпси", listOf(rx("\\bchipsy\\b")), listOf(rx("jab[łl]"), rx("banan"), rx("warzywn"), rx("kukurydz"), rx("burak"))),
    OfferRule("cola_drink", 1000.0, "ml", 5.99, "Кола", listOf(rx("\\bcola\\b"), rx("\\bpepsi\\b")), listOf(rx("syrop"), rx("\\brum\\b"), rx("whisk"), rx("jack daniel"), rx("koktajl"))),
    OfferRule("whole_bean_coffee", 1000.0, "g", 34.99, "Кава в зернах", listOf(rx("kawa ziarnista"))),
    OfferRule("fresh_salmon", 300.0, "g", 22.99, "Свіже філе лосося", listOf(rx("[łl]oso[śs] [śs]wie[żz]y"))),
    OfferRule("chicken_thighs", 1000.0, "g", 12.99, "Курячі стегна", listOf(rx("udka z kurczaka"), rx("udo z kurczaka")), processedMeat),
    OfferRule("chicken_wings", 1000.0, "g", 15.99, "Курячі крильця", listOf(rx("skrzyde[łl]ka")), processedMeat),
    OfferRule("chicken_drumsticks", 1000.0, "g", 12.99, "Курячі гомілки", listOf(rx("pa[łl]ki z kurczaka"), rx("podudzia z kurczaka")), processedMeat),
    OfferRule("pork_ribs", 1000.0, "g", 19.99, "Свинячі реберця", listOf(rx("[żz]eberka")), processedMeat),
    OfferRule("pork_neck", 1000.0, "g", 17.99, "Свиняча шия", listOf(rx("kark[óo]wk")), processedMeat + rx("pomys[łl] na") + rx("[śs]liwk")),
    OfferRule("brie_cheese", 150.0, "g", 11.99, "Брі", listOf(rx("\\bbrie\\b"))),
    OfferRule("mascarpone", 250.0, "g", 9.99, "Маскарпоне", listOf(rx("mascarpone"))),
    OfferRule("hummus", 200.0, "g", 7.99, "Хумус", listOf(rx("hummus"))),
    OfferRule("peanut_butter", 350.0, "g", 12.99, "Арахісова паста", listOf(rx("mas[łl]o orzechowe"))),
    OfferRule("strawberry_jam", 280.0, "g", 6.49, "Джем з суниці", listOf(rx("d[żz]em truskawkow"))),
    OfferRule("sweet_potato", 1000.0, "g", 9.99, "Батат", listOf(rx("\\bbataty\\b"), rx("\\bbatat\\b"))),
    OfferRule("mango_fruit", 1.0, "pcs", 7.99, "Манго", listOf(rx("\\bmango\\b")), listOf(rx("sok"), rx("nap[óo]j"), rx("jogurt"), rx("mus"))),

    // Loose fruit & vegetables priced per kilo (1 000 g) or per piece, plus the pantry and bakery
    // basics that fill a weekly leaflet. Exclusions keep juices, jams, sweets and cleaners out.
    OfferRule("pear", 1000.0, "g", 6.49, "Груші", listOf(rx("\\bgruszk")), listOf(rx("sok"), rx("nap[óo]j"), rx("mus"), rx("piwo"), rx("deser"))),
    OfferRule("plum", 1000.0, "g", 7.99, "Сливи", listOf(rx("\\b[śs]liwk")), listOf(rx("suszon"), rx("powid[łl]"), rx("d[żz]em"), rx("czekolad"), rx("schab"), rx("piernicz")) + lookalikeExcludes),
    OfferRule("peach", 1000.0, "g", 8.99, "Персики", listOf(rx("brzoskwin"), rx("nektarynk")), listOf(rx("sok"), rx("nektar"), rx("nap[óo]j"), rx("pusz"), rx("jogurt"), rx("serek"))),
    OfferRule("grapes", 1000.0, "g", 12.99, "Виноград", listOf(rx("winogron")), listOf(rx("sok"), rx("olej"), rx("nap[óo]j"))),
    OfferRule("watermelon", 1000.0, "g", 4.99, "Кавун / Диня", listOf(rx("\\barbuz\\b"), rx("\\bmelon\\b")), listOf(rx("nap[óo]j"), rx("[żz]elk"), rx("gum"))),
    OfferRule("mandarin", 1000.0, "g", 7.99, "Мандарини", listOf(rx("mandarynk"), rx("klementynk")), listOf(rx("sok"), rx("nap[óo]j"), rx("[żz]elk"))),
    OfferRule("orange", 1000.0, "g", 6.99, "Апельсини", listOf(rx("pomara[ńn]cz")), listOf(rx("sok"), rx("nektar"), rx("nap[óo]j"), rx("herbat"), rx("delicj"), rx("galaretk"), rx("ciast"), rx("piwo"), rx("serek"), rx("izotonik"), rx("fanta"), rx("kaczka")) + lookalikeExcludes),
    OfferRule("lemon", 1000.0, "g", 7.99, "Лимони", listOf(rx("\\bcytryn")), listOf(rx("sok"), rx("nektar"), rx("nap[óo]j"), rx("herbat"), rx("galaretk"), rx("p[łl]yn"), rx("bref"), rx("frosch"), rx("izotonik"), rx("kwasek"), rx("cytrynki z"))),
    OfferRule("lime", 1.0, "pcs", 2.49, "Лайм", listOf(rx("\\blimonk")), listOf(rx("sok"), rx("nap[óo]j"), rx("piwo"), rx("p[łl]yn"))),
    OfferRule("grapefruit_fruit", 1.0, "pcs", 3.99, "Грейпфрут", listOf(rx("grejpfrut"), rx("grapefruit")), listOf(rx("sok"), rx("nap[óo]j"), rx("izotonik"), rx("\\bgin\\b"))),
    OfferRule("pomelo_fruit", 1.0, "pcs", 7.99, "Помело", listOf(rx("\\bpomelo\\b")), listOf(rx("sok"), rx("nap[óo]j"))),
    OfferRule("pomegranate_fruit", 1.0, "pcs", 6.99, "Гранат", listOf(rx("\\bgranat(?:y)?\\b")), listOf(rx("p[łl]yn"), rx("balsam"), rx("sok"), rx("nektar"), rx("nap[óo]j"), rx("herbat"))),
    OfferRule("persimmon_fruit", 1.0, "pcs", 4.99, "Хурма", listOf(rx("\\bkaki\\b"), rx("persymon"))),
    OfferRule("kiwi", 1.0, "pcs", 1.99, "Ківі", listOf(rx("\\bkiwi\\b")), listOf(rx("sok"), rx("nap[óo]j"), rx("[żz]elk"))),
    OfferRule("pineapple", 1.0, "pcs", 8.99, "Ананас", listOf(rx("\\bananas\\b")), listOf(rx("pusz"), rx("kawa[łl]k"), rx("plastr"), rx("sok"), rx("sos"))),
    OfferRule("beetroot", 1000.0, "g", 3.99, "Буряк", listOf(rx("\\bburaki\\b"), rx("\\bburak\\b")), listOf(rx("sok"), rx("barszcz"), rx("chips"), rx("zakwas"))),
    OfferRule("zucchini", 1000.0, "g", 7.99, "Кабачок", listOf(rx("\\bcukinia\\b"), rx("\\bcukini")), listOf(rx("mro[żz]on"))),
    OfferRule("pumpkin", 1000.0, "g", 4.99, "Гарбуз", listOf(rx("\\bdynia\\b"), rx("\\bdyni\\b")), listOf(rx("pestk"), rx("olej"))),
    OfferRule("ginger", 1000.0, "g", 14.99, "Імбир", listOf(rx("\\bimbir")), listOf(rx("herbat"), rx("mielon"), rx("piwo"), rx("nap[óo]j"), rx("cytrynki"))),
    OfferRule("radish", 200.0, "g", 2.99, "Редиска", listOf(rx("rzodkiewk")), listOf(rx("sa[łl]atk"))),
    OfferRule("corn", 400.0, "g", 4.49, "Кукурудза", listOf(rx("kukurydz")), listOf(rx("chrupk"), rx("p[łl]atk"), rx("m[ąa]k"), rx("kasz"), rx("popcorn"), rx("chips"), rx("tortill"))),
    OfferRule("salad_mix", 150.0, "g", 5.99, "Салатний мікс", listOf(rx("mix sa[łl]at"), rx("mieszanka sa[łl]at"))),
    OfferRule("lettuce", 1.0, "pcs", 4.49, "Салат листовий", listOf(rx("\\bsa[łl]ata\\b"), rx("sa[łl]ata lodowa"), rx("sa[łl]ata mas[łl]ana")), listOf(rx("sa[łl]atk"))),
    OfferRule("frozen_broccoli", 450.0, "g", 6.49, "Заморожена броколі", listOf(rx("\\bbroku[łl].* mro[żzź]"))),
    OfferRule("broccoli", 1.0, "pcs", 5.99, "Броколі", listOf(rx("\\bbroku[łl]")), listOf(rx("mro[żz]on"), rx("mro[źz]n"))),
    OfferRule("cauliflower", 1.0, "pcs", 6.99, "Цвітна капуста", listOf(rx("kalafior")), listOf(rx("mro[żz]on"), rx("mro[źz]n"))),
    OfferRule("garlic", 1.0, "pcs", 3.49, "Часник", listOf(rx("\\bczosnek\\b")), listOf(rx("granulow"), rx("suszon"), rx("sos"), rx("majonez")) + lookalikeExcludes),
    OfferRule("leek_vegetable", 1.0, "pcs", 3.49, "Порей", listOf(rx("\\bpor\\b"), rx("\\bpory\\b"))),
    OfferRule("celeriac", 1.0, "pcs", 4.49, "Коренева селера", listOf(rx("seler korzeniow"), rx("\\bseler\\b")), listOf(rx("naciow"), rx("sok"), rx("wi[óo]rk"))),
    OfferRule("eggplant_vegetable", 1.0, "pcs", 5.49, "Баклажан", listOf(rx("bak[łl]a[żz]an")), listOf(rx("pasta"), rx("mro[żz]on"))),
    OfferRule("asparagus_vegetable", 500.0, "g", 14.99, "Спаржа", listOf(rx("szparag")), listOf(rx("fasolk"), rx("\\bsos"))),
    OfferRule("herbs", 1.0, "pcs", 2.49, "Зелень", listOf(rx("\\bkoperek\\b"), rx("szczypiorek"), rx("natka pietruszki"))),

    // Pantry & bakery basics with their standard Polish pack sizes
    OfferRule("powdered_sugar", 400.0, "g", 3.49, "Цукрова пудра", listOf(rx("cukier puder"))),
    OfferRule("sugar", 1000.0, "g", 4.49, "Цукор", listOf(rx("\\bcukier\\b")), listOf(rx("puder"), rx("wanili"), rx("trzcin"), rx("br[ąa]zow"), rx("[żz]eluj"), rx("ozdob"))),
    OfferRule("vanilla_sugar", 32.0, "g", 2.49, "Ванільний цукор", listOf(rx("cukier wanili"))),
    OfferRule("baking_soda", 80.0, "g", 2.99, "Харчова сода", listOf(rx("soda oczyszczon"))),
    OfferRule("baking_powder", 30.0, "g", 2.49, "Розпушувач", listOf(rx("proszek do pieczenia"))),
    OfferRule("spirit_vinegar", 500.0, "ml", 3.49, "Спиртовий оцет", listOf(rx("ocet spirytusow"))),
    OfferRule("apple_cider_vinegar", 500.0, "ml", 7.49, "Яблучний оцет", listOf(rx("ocet jab[łl]kow"))),
    OfferRule("balsamic_vinegar", 250.0, "ml", 9.99, "Бальзамічний оцет", listOf(rx("ocet balsamiczn"))),
    OfferRule("butter_biscuits", 200.0, "g", 5.49, "Вершкове печиво", listOf(rx("\\bherbatniki\\b")), listOf(rx("czekolad"), rx("kakaow"), rx("polew"), rx("krem"), rx("nadzie"), rx("korzenn"), rx("jab[łl]k"))),
    OfferRule("prunes", 200.0, "g", 6.99, "Чорнослив", listOf(rx("[śs]liwki suszon"), rx("suszone [śs]liwki"), rx("[śs]liwki bakaliow")), listOf(rx("czekolad"))),
    OfferRule("tomato_juice", 1000.0, "ml", 6.49, "Томатний сік", listOf(rx("\\bsok pomidor"))),
    OfferRule("juice", 1000.0, "ml", 5.49, "Сік", listOf(rx("(?:^|\\s)soki?(?:\\s|$)")), listOf(rx("nap[óo]j"), rx("warzywn"), rx("pomidor"), rx("syrop"))),
    OfferRule("tea", 1.0, "pack", 7.99, "Чай", listOf(rx("\\bherbata\\b")), listOf(rx("mro[żz]on"), rx("ice tea"), rx("owocow"), rx("zio[łl]ow"), rx("nap[óo]j"))),
    OfferRule("cocoa", 150.0, "g", 6.99, "Какао", listOf(rx("\\bkakao\\b")), listOf(rx("ciast"), rx("wafel"), rx("czekolad"), rx("kulki"), rx("nap[óo]j"), rx("rogal"), rx("croissant"))),
    OfferRule("mayo", 400.0, "g", 7.99, "Майонез", listOf(rx("\\bmajonezy?\\b"))),
    OfferRule("ketchup", 450.0, "g", 6.49, "Кетчуп", listOf(rx("\\bketchup\\b")), listOf(rx("chrupk"), rx("chips"))),
    OfferRule("mustard", 200.0, "g", 3.99, "Гірчиця", listOf(rx("\\bmusztarda\\b")), lookalikeExcludes),
    OfferRule("honey", 400.0, "g", 16.99, "Мед", listOf(rx("\\bmi[óo]d\\b")), listOf(rx("pitny"), rx("orzeszk")) + lookalikeExcludes),
    OfferRule("salt", 1000.0, "g", 2.49, "Сіль", listOf(rx("s[óo]l kuchenna"), rx("s[óo]l warzona"), rx("s[óo]l morska")), listOf(rx("zmywark"), rx("k[ąa]piel"))),
    OfferRule("breadcrumbs", 400.0, "g", 3.99, "Панірувальні сухарі", listOf(rx("bu[łl]ka tarta"))),
    OfferRule("bread", 500.0, "g", 4.99, "Хліб", listOf(rx("\\bchleb\\b"), rx("tost mas[łl]any"), rx("tost pszenny")), listOf(rx("\\bkwas\\b"), rx("pieczywo chrupk"))),
    OfferRule("rolls", 1.0, "pcs", 0.99, "Булочки", listOf(rx("\\bkajzerk"), rx("bu[łl]ka pszenna"), rx("bu[łl]ka pozna[ńn]ska"), rx("bu[łl]ka poranna"))),
    OfferRule("croissant", 1.0, "pcs", 3.49, "Круасан", listOf(rx("\\bcroissant"), rx("\\brogalik"), rx("\\brogal 7 ?days"))),
    OfferRule("baguette", 1.0, "pcs", 2.99, "Багет", listOf(rx("\\bbagietk")), listOf(rx("czosn"), rx("\\bserem\\b"), rx("cheese"), rx("guseppe"), rx("cebul")))
  )

  private val windowOffersRx = Regex("""window\.offers\s*=\s*(\[[^\r\n]*\])""")
  private val leafletCardRx = Regex(
    """data-brand-slug="([a-z0-9-]+)"\s+data-leaflet-id="(\d+)"\s+data-leaflet-name="([^"]*)"[^>]*?data-date-start="([^"]+)"\s+data-date-end="([^"]+)""""
  )
  private val cardDateFormat = DateTimeFormatter.ofPattern("MMMM d, yyyy HH:mm", Locale.ENGLISH)
  private val offerDateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
  private val labelDateFormat = DateTimeFormatter.ofPattern("dd.MM")
  private val warsaw: ZoneId = ZoneId.of("Europe/Warsaw")

  private val householdIds: Set<String> =
    SeedCatalog.ingredients.filter { it.aisle == AisleCategory.HOUSEHOLD }.mapTo(HashSet()) { it.id }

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
  /** The lines of a page that contain [markers], up to the one with the last of them. */
  private fun httpFindLines(url: String, markers: List<String>, timeoutMs: Int = 8000): Map<String, String> {
    val conn = openGet(url, timeoutMs)
    val found = HashMap<String, String>()
    return try {
      if (conn.responseCode !in 200..299) return found
      conn.inputStream.bufferedReader().useLines { lines ->
        for (line in lines) {
          markers.firstOrNull { it !in found && line.contains(it) }?.let { found[it] = line }
          if (markers.last() in found) break
        }
      }
      found
    } catch (_: Exception) {
      found
    } finally {
      conn.disconnect()
    }
  }

  /**
   * Anatomical cuts, oils and grains where "z …" names the product itself ("Filet z kurczaka",
   * "Mielone z łopatki", "Oliwa z oliwek"), so that tail must survive [productHead].
   */
  private val cutHeadRx = rx(
    "(?:filet|pier[śs]|piers|udka|udo|udziec|pa[łl]ki|podudzi|skrzyde[łl]|skrzyd[łl]|mi[ęe]so|mieso|" +
      "mielon|stek|w[ąa]tr[óo]b|watrob|serca|[żz]o[łl][ąa]dk|zoladk|olej|oliwa|p[łl]atki|platki|" +
      "m[ąa]ka|maka|kasza|kluski|makaron)\\w*\\s*$"
  )
  private val flavourTailRx = rx("\\b(?:o smaku|smak|z dodatkiem|nadzieni\\w*|w polewie)\\b.*$")
  private val withTailRx = rx("\\s+(?:z|ze)\\s+.*$")

  /**
   * The product a leaflet title is really about, without the flavour / filling / seasoning list it
   * tacks on. "Ser Koryciński swojski Zarzeccy: … pomidor, bazylia, czosnek" is a cheese, not a
   * tomato, and "Chleb z musztardą francuską" is bread, not mustard.
   */
  internal fun productHead(name: String): String {
    val raw = name.trim()
    var head = raw.substringBefore(':').replace(flavourTailRx, "")
    val withTail = withTailRx.find(head)
    if (withTail != null && !cutHeadRx.containsMatchIn(head.substring(0, withTail.range.first))) {
      head = head.substring(0, withTail.range.first)
    }
    return head.trim().ifEmpty { raw }
  }

  /**
   * `include` is tested against the [productHead] only, so a flavour list can never claim the
   * offer; `exclude` keeps looking at the full name, so "Schab ze śliwką" can still be ruled out.
   */
  private fun matchRule(name: String): OfferRule? =
    decidedRules.getOrPut(name) { synchronized(compiledRules) { Decision(decideRule(name)) } }.rule

  private fun decideRule(name: String): OfferRule? {
    // Both spellings are tested because `\b` is ASCII-only in Java regex: "Śliwki" never starts a
    // word boundary, so "sliwki" from the folded name is what the `\b[śs]liwk` pattern can see.
    val norm = GroceryClassifier.normalize(name)
    val head = productHead(name)
    val normHead = productHead(norm)
    // Two thirds of a leaflet is no recipe ingredient at all; one pass tells.
    if (!anyInclude.hits(head, normHead)) return null
    // "Żel pod prysznic Kozie mleko", "Kula do kąpieli o zapachu jabłka": only household rules may claim them.
    val notGrocery = GroceryClassifier.isNeverGrocery(name)
    for (c in compiledRules) {
      if (notGrocery && c.rule.ingredientId !in householdIds) continue
      if (!c.include.hits(head, normHead) || c.exclude.hits(name, norm)) continue
      if (Lookalikes.isLookalike(c.rule.ingredientId, name)) continue
      return c.rule
    }
    return null
  }

  /**
   * Patterns that keep their matchers. On Android every new matcher owns native memory, and the
   * rules tried on thousands of leaflet rows took two gigabytes of it. Not safe to share between
   * threads: used only under the lock in [matchRule].
   */
  private class Patterns(patterns: List<Regex>) {
    private val matchers = patterns.map { it.toPattern().matcher("") }
    fun hits(a: String, b: String): Boolean =
      matchers.any { it.reset(a).find() || (b != a && it.reset(b).find()) }
  }

  private class CompiledRule(val rule: OfferRule) {
    val include = Patterns(rule.include)
    val exclude = Patterns(rule.exclude)
  }

  private class Decision(val rule: OfferRule?)

  private val compiledRules: List<CompiledRule> = rules.map { CompiledRule(it) }
  private val anyInclude = Patterns(listOf(rx(rules.flatMap { it.include }.joinToString("|") { "(?:${it.pattern})" })))

  /** One product is printed in many leaflets, and asked about several times on the way. */
  private val decidedRules = ConcurrentHashMap<String, Decision>()

  /**
   * Fetches the server-enriched v3 multi-buy feed (`/api/promos?live=1`): OCR-decoded Biedronka/Lidl
   * `BUY_X_GET_Y_FREE` / `SECOND_PERCENT_OFF` / `MULTI_BUY_PRICE` deals, already classified and deduped
   * server-side. Returns null on any network/parse failure so the caller falls back to direct scraping.
   */
  private fun fetchServerPromoFeed(): List<StorePromo>? {
    val body = httpGet("$BAKED_SERVER_URL/api/promos?live=1&boxes=1", SERVER_FEED_TIMEOUT_MS) ?: return null
    val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
    val arr = (root["promos"] as? JsonArray) ?: return null
    // The deployed feed may still carry offers of leaflets that already ended ("Do 06.12" on the
    // 9th): those are no promotion any more, and they were the stale duplicates on the Promocje tab.
    val today = LocalDate.now(warsaw)
    return arr.mapNotNull { el -> (el as? JsonObject)?.let(::parseServerPromo) }
      .filterNot { isExpiredLabel(it.validLabel, today) }
  }

  private val ownRuleIds: Set<String> = rules.mapTo(HashSet()) { it.ingredientId }

  /** Whether the server may link [title] to [servedId], which no rule of this app has claimed it for. */
  private fun isServerLinkTrusted(servedId: String, title: String): Boolean =
    servedId in knownCatalogIds && servedId !in ownRuleIds && !Lookalikes.isLookalike(servedId, title) &&
      (servedId in householdIds || !GroceryClassifier.isNeverGrocery(title))

  internal fun parseServerPromo(obj: JsonObject): StorePromo? {
    val storeId = obj.string("storeId")
    if (storeId.isEmpty()) return null
    val titlePl = obj.string("productTitlePl")
    var titleUk = obj.string("productTitleUk")
    val servedId = obj.string("ingredientId")
    val ownRule = matchRule(titlePl)
    // The deployed server links "Mleko następne Bebilon" to milk and "Sok pomidor" to tomatoes. Its
    // word is taken only for products this app has no rule of its own for.
    val ingredientId = ownRule?.ingredientId ?: servedId.takeIf { isServerLinkTrusted(it, titlePl) }.orEmpty()
    if (servedId.isNotBlank() && ingredientId != servedId) {
      titleUk = if (ownRule != null) "${ownRule.ukPrefix} · ${shortTitle(titlePl)}" else titlePl
    }
    val mechanicType = PromoMechanicType.entries.firstOrNull { it.name == obj.string("mechanicType") }
      ?: PromoMechanicType.SINGLE_DISCOUNT
    val promoPrice = (obj["promoPrice"] as? JsonPrimitive)?.doubleOrNull ?: 0.0
    // The server's pack is that of the product it took the offer for: a litre of "milk" for a box of formula.
    val ownPack = if (ingredientId != servedId) resolveOffer(titlePl, promoPrice) else null
    val served = StorePromo(
      id = obj.string("id").ifBlank { "live_${storeId}_${titlePl.hashCode()}" },
      storeId = storeId,
      ingredientId = ingredientId,
      productTitlePl = titlePl,
      productTitleUk = titleUk,
      packQty = ownPack?.packQty ?: (obj["packQty"] as? JsonPrimitive)?.doubleOrNull ?: 1.0,
      packUnitCode = ownPack?.unitCode ?: obj.string("packUnitCode").ifBlank { "pcs" },
      promoPrice = promoPrice,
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
      limitLabel = obj.string("limitLabel"),
      boxKey = obj.string("leafletBox"),
      leafletPlace = obj.string("leafletBox"),
      leafletPageUrl = obj.string("leafletPage")
    )
    return withProvenDiscount(served, obj.string("discountSource"))
  }

  /**
   * Whether the server's feed can stand in for reading the leaflets here. One that does not say which
   * leaflet box a row comes from has thrown away all but one product of most boxes. One that does not
   * say which page it is on reads only a few leaflets of each store (41 deals of Dino's 406), and
   * leaves nothing to open with "show in the leaflet". Either only fills in for a store Blix fails for.
   */
  internal fun isFullFeed(feed: List<StorePromo>): Boolean =
    feed.size >= MIN_RICH_SERVER_FEED_SIZE && feed.any { it.boxKey.isNotBlank() } && feed.any { it.leafletPageUrl.isNotBlank() }

  suspend fun fetchLivePolishPromos(): List<StorePromo> = withContext(Dispatchers.IO) {
    val storeIds = SeedCatalog.stores.map { it.id }
    decidedRules.clear()

    val serverFeed = runCatching { fetchServerPromoFeed() }.getOrNull()
    if (serverFeed != null && isFullFeed(serverFeed)) {
      val byStore = serverFeed.groupBy { it.storeId }
      val perStore = coroutineScope {
        storeIds.map { storeId ->
          async {
            val fromServer = byStore[storeId].orEmpty()
            if (fromServer.size >= MIN_PROMOS_PER_STORE) {
              fromServer
            } else {
              val servedIngIds = fromServer.map { it.ingredientId }.filter { it.isNotBlank() }.toSet()
              val direct = runCatching { scrapeBlixStore(storeId) }.getOrDefault(emptyList())
                .filterNot { it.ingredientId in servedIngIds }
              // Only leaflet data: SeedCatalog.defaultPromos are samples with made-up prices, and
              // mixed in here they passed for this week's deals of a store Blix could not be read for.
              fromServer + direct
            }
          }
        }.awaitAll()
      }
      return@withContext groupUmbrellaPromos(perStore.flatten())
    }

    // Server feed unreachable or near empty: read Blix directly. A store it cannot be read for has
    // no promos rather than sample ones.
    val perStore = coroutineScope {
      storeIds.map { storeId ->
        async {
          val direct = runCatching { scrapeBlixStore(storeId) }.getOrDefault(emptyList())
          val served = serverFeed.orEmpty().filter { it.storeId == storeId }
          if (direct.size >= MIN_PROMOS_PER_STORE || direct.size >= served.size) direct else served
        }
      }.awaitAll()
    }
    groupUmbrellaPromos(perStore.flatten())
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
    val end: LocalDateTime?,
    val boxKey: String,
    val pageUrl: String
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

    // One product per store, keyed by its name alone. The same item appears in several leaflets, often
    // once without a price ("Majonez dekoracyjny Winiary" at 0) and once with it (9,97 zł) — always keep
    // the priced copy, and the cheapest one when several are priced.
    val byName = LinkedHashMap<String, StorePromo>()
    for (offers in offersPerLeaflet) {
      val keep = GroceryClassifier.selectGroceries(offers.map { it.name })
      offers.forEachIndexed { i, offer ->
        if (!keep[i] && matchRule(offer.name) == null) return@forEachIndexed
        if (offer.end != null && offer.end.isBefore(now)) return@forEachIndexed
        if (offer.start != null && offer.start.isAfter(now.plusDays(UPCOMING_DAYS))) return@forEachIndexed
        // Price 0 = Blix lists the deal without a price (multi-buy etc.); it's still a promotion, so keep it.
        if (offer.priceGrosze < 0.0 || offer.priceGrosze > MAX_PRICE_GROSZE) return@forEachIndexed
        val key = GroceryClassifier.normalize(offer.name)
        val candidate = toStorePromo(storeId, offer, key + "|" + offer.priceGrosze.roundToInt(), now)
        val existing = byName[key]
        val better = existing == null ||
          (candidate.promoPrice > 0.0 && existing.promoPrice <= 0.0) ||
          (candidate.promoPrice > 0.0 && existing.promoPrice > 0.0 && candidate.promoPrice < existing.promoPrice)
        if (better) byName[key] = candidate
      }
    }
    return byName.values.toList()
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
    val lines = httpFindLines(url, listOf("window.leaflet =", "window.offers"))
    val line = lines["window.offers"] ?: return emptyList()
    val pageUrls = lines["window.leaflet ="]?.let { leafletPageUrls(it) }.orEmpty()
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
        end = offerDate(obj["dateEnd"]),
        boxKey = leafletBoxKey(obj),
        pageUrl = pageUrls[(obj["pageNumber"] as? JsonPrimitive)?.intOrNull].orEmpty()
      )
    }
  }

  /** The picture of each page of a leaflet, by the page number its offers name. */
  private fun leafletPageUrls(line: String): Map<Int, String> {
    val from = line.indexOf('{')
    val to = line.lastIndexOf('}')
    if (from < 0 || to <= from) return emptyMap()
    val pages = runCatching { json.parseToJsonElement(line.substring(from, to + 1)).jsonObject["pages"]?.jsonArray }.getOrNull()
    return pages.orEmpty().mapNotNull { el ->
      val page = el as? JsonObject ?: return@mapNotNull null
      val number = (page["page"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
      val address = page.string("image_url").substringBefore('?')
      if (address.isEmpty()) null else number to "$address?ext=webp&bucket=$LEAFLET_PAGE_WIDTH"
    }.toMap()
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

  private val per100gRx = Regex("""\bza\s*100\s*g\b|/\s*100\s*g\b""", RegexOption.IGNORE_CASE)
  private val perKgRx = Regex("""\bna\s+wag[ęe]\b|\bza\s*1?\s*kg\b|/\s*kg\b""", RegexOption.IGNORE_CASE)

  /**
   * Pack size for counter products whose name carries no "500 g": "Schab … 9,99 zł/kg" is one
   * kilogram, "… za 100 g" is a deli portion. A meat/fish/cheese offer under ~6,50 zł with no size
   * at all is a 100 g counter price too — nobody sells a kilo of ham for 4 zł.
   */
  private fun weighedPackSize(name: String, rule: OfferRule?, promoPrice: Double): Pair<Double, String>? = when {
    per100gRx.containsMatchIn(name) -> 100.0 to "g"
    perKgRx.containsMatchIn(name) -> 1000.0 to "g"
    rule != null && rule.ingredientId in COUNTER_PRICED_IDS && promoPrice in 0.01..6.49 -> 100.0 to "g"
    else -> null
  }

  /** The catalog ingredient and real pack size behind a leaflet title. */
  internal data class OfferResolution(
    val ingredientId: String,
    val packQty: Double,
    val unitCode: String
  )

  /** How a leaflet row is read: which ingredient it is and how much product one price buys. */
  internal fun resolveOffer(name: String, promoPrice: Double = 0.0): OfferResolution {
    val rule = matchRule(name)
    val pack = GroceryClassifier.parsePackSize(name)
    val weighed = if (pack == null) weighedPackSize(name, rule, promoPrice) else null
    return OfferResolution(
      ingredientId = rule?.ingredientId.orEmpty(),
      packQty = pack?.qty ?: weighed?.first ?: rule?.packQty ?: 1.0,
      unitCode = pack?.unitCode ?: weighed?.second ?: rule?.unitCode ?: "pcs"
    )
  }

  private fun toStorePromo(storeId: String, offer: RawOffer, dedupeKey: String, now: LocalDateTime): StorePromo {
    val rule = matchRule(offer.name)
    val multiBuy = parseMultiBuyHints(offer.name)
    val token = if (multiBuy == null) tokenPriceBadge(offer.priceGrosze) else null
    // "DRUGI ZA 1 ZŁ": Blix's 1,00 zł is the second pack's price, not this one's.
    val promoPrice = if (token != null) 0.0 else kotlin.math.round(offer.priceGrosze) / 100.0

    // Blix publishes no regular price, and its own percentage has been 0 on every offer so far. A
    // discount is shown only when Blix gives one: the rule's reference price is a guess for a typical
    // pack of that kind of product and turned 0,99 zł/100 g sausages into "-90%".
    var discountPct = 0
    var regularPrice = promoPrice
    if (promoPrice > 0.0 && offer.percentDiscount in 1..89) {
      discountPct = offer.percentDiscount
      regularPrice = kotlin.math.round((promoPrice / (1.0 - discountPct / 100.0)) * 100.0) / 100.0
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

    val resolved = resolveOffer(offer.name, promoPrice)
    val crc = CRC32().apply { update(dedupeKey.toByteArray()) }.value.toString(16)

    return StorePromo(
      id = "live_${storeId}_${offer.leafletId}_$crc",
      storeId = storeId,
      // Offers that don't map to a recipe ingredient are still shown; they just aren't linked to dishes.
      ingredientId = rule?.ingredientId.orEmpty(),
      productTitlePl = fullPl.take(80),
      productTitleUk = if (rule != null) "${rule.ukPrefix} · ${shortTitle(offer.name)}" else fullPl.take(80),
      packQty = resolved.packQty,
      packUnitCode = resolved.unitCode,
      promoPrice = promoPrice,
      regularPrice = regularPrice,
      discountPercent = discountPct.coerceIn(0, 90),
      validLabel = validLabel,
      imageUrl = offer.imageUrl,
      mechanicType = multiBuy?.mechanicType ?: PromoMechanicType.SINGLE_DISCOUNT,
      minBuyQty = multiBuy?.minBuyQty ?: 1,
      freeQty = multiBuy?.freeQty ?: 0,
      secondDiscountPercent = multiBuy?.secondDiscountPercent ?: 0,
      promoBadgePl = multiBuy?.promoBadgePl ?: token?.first.orEmpty(),
      promoBadgeUk = multiBuy?.promoBadgeUk ?: token?.second.orEmpty(),
      boxKey = offer.boxKey,
      leafletPlace = offer.boxKey,
      leafletPageUrl = offer.pageUrl
    )
  }

  companion object {
    const val BAKED_SERVER_URL = "https://menu-spizarnia.vercel.app"

    /** Bumped when the promo feed changes shape, so cached promos from an older app version are refetched. */
    const val PROMO_FEED_FORMAT = "all-groceries-v11-own-rules"

    /**
     * Blix prices a "DRUGI ZA 1 ZŁ" box at the token price itself (Ser Grana Padano Gusto Bello 200 g
     * at 1,00 zł, 16,19 zł before the deal) and a "… za 1 grosz" box at 0,01 zł. Leaflet prices end in
     * ,99 / ,49: on 9.12.2026 the only offers priced at exactly 1,00 zł were such boxes, and Dino's
     * "Kufel z przyprawami Tyskie" for 1 zł with a beer — hence the wording of the badge.
     */
    internal fun tokenPriceBadge(priceGrosze: Double): Pair<String, String>? =
      when (priceGrosze.roundToInt()) {
        100 -> "Za 1 zł przy zakupie" to "За 1 zł при покупці"
        1 -> "Za 1 gr przy zakupie" to "За 1 gr при покупці"
        else -> null
      }

    /**
     * A server promo as the app may show it. The feed says where a discount came from
     * (`discountSource`: "leaflet" when the leaflet printed it, "mechanic" for the arithmetic of a
     * "2+2 gratis"); a promo that does not say is from a server older than that, which made discounts
     * up — a flat "-18%" on three quarters of the feed and "-90%" from a reference price — so it keeps
     * its price and loses the discount. A token 1,00 zł price becomes the price-less deal it is.
     */
    internal fun withProvenDiscount(promo: StorePromo, discountSource: String): StorePromo {
      if (discountSource.isNotBlank()) return promo
      val token = if (promo.mechanicType == PromoMechanicType.SINGLE_DISCOUNT) {
        tokenPriceBadge(promo.promoPrice * 100.0)
      } else null
      if (token != null) {
        return promo.copy(
          promoPrice = 0.0,
          regularPrice = 0.0,
          discountPercent = 0,
          promoBadgePl = promo.promoBadgePl.ifBlank { token.first },
          promoBadgeUk = promo.promoBadgeUk.ifBlank { token.second }
        )
      }
      return promo.copy(regularPrice = promo.promoPrice, discountPercent = 0)
    }

    /** Leaflets starting within this many days are included (labelled "Od dd.MM"). */
    private const val UPCOMING_DAYS = 3L
    private const val MAX_LEAFLETS_PER_STORE = 20

    /** Wide enough to read the small print of a page zoomed in (Blix serves 800, 1200, 2000 and 3000). */
    private const val LEAFLET_PAGE_WIDTH = 2000
    private const val MAX_PRICE_GROSZE = 50_000.0

    /** Ingredients a Polish counter prices per 100 g when the leaflet shows a small number. */
    private val COUNTER_PRICED_IDS = setOf(
      "pork_loin", "pork_neck", "pork_shoulder", "pork_ribs", "pork_knuckle", "beef_meat",
      "veal_meat", "minced_meat", "bacon_ham", "sausage", "chicken_fillet", "chicken_thighs",
      "chicken_wings", "chicken_drumsticks", "whole_chicken", "turkey_breast_fillet",
      "salmon_fish", "smoked_salmon", "fresh_salmon", "hard_cheese", "parmesan", "cheddar"
    )

    /**
     * The first request in two hours waits while the server reads some fifty leaflets. Giving up on it
     * sooner means downloading them all here: a minute and four megabytes.
     */
    private const val SERVER_FEED_TIMEOUT_MS = 20_000

    /** Below this many promos across all stores, the server could not read Blix: read it here instead. */
    private const val MIN_RICH_SERVER_FEED_SIZE = 30

    /** Below this many promos for one store, the feed is not really covering it and Blix is read here too. */
    private const val MIN_PROMOS_PER_STORE = 12

    // ── Umbrella promo deduplication ──────────────────────────────────────────────────────────

    /**
     * Words that name no product on their own, so they must not count towards the leading-words
     * key: "Wszystkie oleje Wyborny" and "Wybrane oleje Wyborny" are the same campaign.
     */
    private val umbrellaGenericWords = setOf(
      "wszystkie", "wszystko", "wybrane", "produkty", "produkt", "artykuly", "artykul", "oferta",
      "mix", "miks", "zestaw", "promocja", "marki", "marek", "nowy", "nowe", "nowa"
    )

    private val nonWordRx = Regex("[^a-z0-9]+")
    private val digitsOnlyRx = Regex("^\\d+$")
    private val packSizeTailRx = Regex(
      "\\b\\d+(?:[.,]\\d+)?\\s*(?:kg|g|ml|l|szt\\.?|sztuk[ai]?|rolki|rolka|rolek|opak\\.?|kpl\\.?)\\b",
      RegexOption.IGNORE_CASE
    )

    /** "z oliwą z oliwek", "ze skyrem", "o smaku malinowym", "bez cukru" — a flavour, not a product. */
    private val flavourTailMarkerRx =
      Regex("(?:^|[^a-z])(?:ze?|o smaku|smak|bez|typu)(?:[^a-z]|$)", RegexOption.IGNORE_CASE)

    /** Meaningful (>= 3 chars, non-generic, non-numeric) words of a title, diacritics folded. */
    private fun umbrellaTitleWords(title: String): List<String> =
      nonWordRx.split(GroceryClassifier.normalize(title))
        .filter { it.length >= 3 && !digitsOnlyRx.matches(it) && it !in umbrellaGenericWords }

    /** "olej rzepakowy" for every flavour of "Olej rzepakowy Wyborny z …"; "" when too short. */
    private fun umbrellaLeadingKey(title: String): String {
      val words = umbrellaTitleWords(title)
      return if (words.size >= 2) "${words[0]} ${words[1]}" else ""
    }

    /**
     * The leaflet crop a promo points at, ignoring size/query params, or "" when it only carries a
     * generic fallback icon — two different products sharing `Milk.png` are not one promotion.
     */
    private fun leafletCutoutKey(imageUrl: String): String {
      val url = imageUrl.trim()
      if (url.isEmpty() || !url.contains("blix.pl", ignoreCase = true)) return ""
      return url.substringBefore('#').substringBefore('?').lowercase(Locale.ROOT)
    }

    /**
     * Where in the leaflet Blix found an offer: leaflet, page and the box's corners. Blix cuts a
     * separate photo for every product it lists, so the products of one box have different photo
     * addresses that show the same picture; their corners are identical to the digit.
     */
    internal fun leafletBoxKey(offer: JsonObject): String {
      fun JsonObject.number(key: String) = (this[key] as? JsonPrimitive)?.doubleOrNull
      val area = offer["area"] as? JsonObject ?: return ""
      val from = area["topLeftCorner"] as? JsonObject ?: return ""
      val to = area["bottomRightCorner"] as? JsonObject ?: return ""
      val leaflet = (offer["leafletId"] as? JsonPrimitive)?.longOrNull ?: return ""
      val page = (offer["pageNumber"] as? JsonPrimitive)?.intOrNull ?: return ""
      val corners = listOf(from.number("x"), from.number("y"), to.number("x"), to.number("y"))
      if (corners.any { it == null }) return ""
      return "$leaflet/$page/" + corners.joinToString("-")
    }

    private fun dealSignature(p: StorePromo): String =
      "${(p.promoPrice * 100).roundToInt()}|${p.mechanicType.name}|${p.minBuyQty}|${p.freeQty}|${p.secondDiscountPercent}"

    /**
     * Words a base title must never end on: two flavours of one oil share the prefix
     * "Olej rzepakowy Wyborny z", and that dangling "z" has to go before the tails can be judged.
     */
    private val titleConnectorWords =
      setOf("z", "ze", "i", "lub", "o", "w", "na", "bez", "do", "oraz", "typu")

    /** Longest word-by-word common prefix of several titles, compared with diacritics folded. */
    private fun commonWordPrefix(titles: List<String>): List<String> {
      var prefix = titles.first().trim().split(spacesRx).filter { it.isNotEmpty() }
      for (title in titles.drop(1)) {
        val words = title.trim().split(spacesRx).filter { it.isNotEmpty() }
        var i = 0
        while (i < prefix.size && i < words.size &&
          GroceryClassifier.normalize(prefix[i]) == GroceryClassifier.normalize(words[i])
        ) i++
        prefix = prefix.take(i)
      }
      while (prefix.isNotEmpty() && GroceryClassifier.normalize(prefix.last()) in titleConnectorWords) {
        prefix = prefix.dropLast(1)
      }
      return prefix
    }

    /**
     * The base title for a collapsed group: the shared word prefix plus the printed pack size when
     * the variant tails are only flavours/additives, otherwise the box's header row, the words the
     * titles share, or — with nothing in common — the shortest title in the group.
     */
    private fun umbrellaTitle(group: List<StorePromo>, representative: StorePromo): String {
      val titles = group.map { it.productTitlePl.trim() }.filter { it.isNotEmpty() }.distinct()
      if (titles.size < 2) return representative.productTitlePl

      val prefix = commonWordPrefix(titles)
      if (prefix.size >= 2) {
        val flavourOnly = titles.all { title ->
          val tail = title.split(spacesRx).drop(prefix.size).joinToString(" ").trim()
          val rest = packSizeTailRx.replace(tail, " ").replace(spacesRx, " ").trim()
          rest.isEmpty() || flavourTailMarkerRx.containsMatchIn(rest)
        }
        if (flavourOnly) {
          var base = prefix.joinToString(" ").trimEnd(' ', ',', ';', ':', '·', '-', '–')
          if (base.isNotEmpty() && !packSizeTailRx.containsMatchIn(base)) {
            val pack = packSizeTailRx.find(representative.productTitlePl)
              ?: titles.firstNotNullOfOrNull { packSizeTailRx.find(it) }
            if (pack != null) base = "$base ${pack.value.trim()}"
          }
          if (base.isNotEmpty()) return base
        }
      }
      // The box's own header row ("Dżemy Łowicz", "Żelki marki Haribo") says it best, then the words
      // all the products share at both ends ("Ser" + "w plastrach XXL Pilos").
      boxHeaders(titles).minByOrNull { it.length }?.let { return it }
      if (prefix.isNotEmpty() && titles.size > 2 || prefix.size >= 2) {
        val rests = titles.map { it.split(spacesRx).drop(prefix.size) }
        var tail = rests.first().asReversed()
        for (rest in rests.drop(1)) {
          tail = tail.zip(rest.asReversed()).takeWhile { (a, b) -> GroceryClassifier.normalize(a) == GroceryClassifier.normalize(b) }.map { it.first }
        }
        return (prefix + tail.asReversed()).joinToString(" ").trim(' ', ',', ';', ':', '·', '-', '–')
      }
      return titles.minByOrNull { it.length } ?: representative.productTitlePl
    }

    /** The rows of one box that name the whole box ("Dżemy Łowicz" next to "Dżem wiśniowy …"), not a product in it. */
    private fun boxHeaders(titles: List<String>): List<String> {
      val heads = titles.associateWith { umbrellaTitleWords(it).firstOrNull() }
      return titles.filter { t ->
        val head = heads.getValue(t) ?: return@filter false
        val named = titles.count { it != t && heads.getValue(it)?.let { w -> isPluralHeadOf(head, w) } == true }
        " marki " in t.lowercase(Locale.ROOT) || (named > 0 && named * 2 >= titles.size - 1)
      }.let { found ->
        // Next to a bare "Śledzie" the longer "Śledzie po kołobrzesku" is one of the herrings.
        val bare = found.filter { ' ' !in it.trim() }.mapTo(HashSet()) { heads.getValue(it) }
        found.filter { ' ' !in it.trim() || heads.getValue(it) !in bare }
      }
    }

    /**
     * The products to list inside a promotion's card: without the row that only names the box, and
     * without second spellings of one product ("Ciasto Oskroba Cytryniak" / "Ciasto Cytryniak Oskroba").
     */
    fun promotionContents(group: List<StorePromo>): List<StorePromo> {
      if (group.size < 2) return group
      val headers = boxHeaders(group.map { it.productTitlePl.trim() }.distinct()).toSet()
      val products = group.filter { it.productTitlePl.trim() !in headers }.ifEmpty { group }
      return products
        .groupBy { p -> GroceryClassifier.normalize(p.productTitlePl).split(titleSplitRx).filter { it.isNotEmpty() }.toSortedSet() }
        .values
        .map { same -> same.maxWith(compareBy({ if (it.hasPrice) 1 else 0 }, { if (it.ingredientId.isNotBlank()) 1 else 0 })) }
    }

    /**
     * [promos] with the products of one leaflet box folded into its card, in the order they came. A
     * box of which only one product is in [promos] (a search hit) stays that product.
     */
    fun foldBoxes(promos: List<StorePromo>): List<StorePromo> =
      promos.groupBy { it.boxKey.ifBlank { it.id } }.values.map { boxCard(it) }

    /** The card of one leaflet box; a box that comes down to one product shows that product. */
    fun boxCard(box: List<StorePromo>): StorePromo =
      promotionContents(box).singleOrNull() ?: umbrellaCard(box)

    /** Both boxes are known and differ: two pictures, so a likeness of the names proves nothing. */
    private fun inOtherBox(a: StorePromo, b: StorePromo): Boolean =
      a.boxKey.isNotEmpty() && b.boxKey.isNotEmpty() && a.boxKey != b.boxKey

    /** A deal the feed knows nothing about: no price and no multi-buy mechanic ("Cena w gazetce"). */
    private fun isBlindDeal(p: StorePromo): Boolean =
      p.promoPrice <= 0.0 && p.mechanicType == PromoMechanicType.SINGLE_DISCOUNT

    /**
     * Whether two titles that already share their two leading words also share the brand. Blix
     * appends the brand as the last word ("Olej słonecznikowy Wyborny"), so either one's last word
     * appearing in the other counts; so does the same third word, where a brand printed inside the
     * name sits ("Lody familijne Carte D'Or Tiramisu" / "… Carte D'Or Pistachio"). A shared
     * descriptor further on is not enough: "Kawa ziarnista Café Crema Jacobs" and "… Dallmayr …
     * Crema" are two brands.
     */
    private fun sharesBrandTail(a: List<String>, b: List<String>): Boolean {
      if (a.isEmpty() || b.isEmpty()) return false
      if (a.last() in b || b.last() in a) return true
      return a.size > 2 && b.size > 2 && a[2] == b[2]
    }

    private val spacesRx = Regex("\\s+")
    /** Cut between words: "Oliwa z oliwek z pierwszego", not "… z pierwszego tłoczeni". */
    internal fun shortTitle(name: String, max: Int = 36): String {
      if (name.length <= max) return name
      val cut = name.take(max + 1).substringBeforeLast(' ', "")
      return cut.ifBlank { name.take(max) }.trimEnd(' ', ',', '-', '–', '(')
    }

    private val titleSplitRx = Regex("[^a-z0-9%]+")
    private val pluralSuffixRx = Regex("^(?:e|y|i|a|ie)$")

    /** "oleje" is the plural of "olej", "kawy" of "kawa", "soki" of "sok": the head of a box header. */
    private fun isPluralHeadOf(header: String, variant: String): Boolean {
      if (header == variant || variant.length < 3) return false
      if (header.startsWith(variant)) return pluralSuffixRx.matches(header.substring(variant.length))
      return header.length == variant.length &&
        header.dropLast(1) == variant.dropLast(1) &&
        header.last() in "eyia"
    }

    /**
     * Rule (C), header half: [header] names a whole box ("Oleje Wyborny": plural head, at most one
     * descriptor, then the brand) and [variant] is one product of that brand inside it, ending on it.
     */
    private fun isUmbrellaHeaderOf(
      header: StorePromo,
      headerWords: List<String>,
      variant: StorePromo,
      variantWords: List<String>
    ): Boolean {
      if (headerWords.size !in 2..3 || variantWords.size < 2) return false
      if (!isPluralHeadOf(headerWords[0], variantWords[0])) return false
      val brand = headerWords.last()
      // the variant's own last word, where Blix puts the brand: "Kawy rozpuszczalne Cafe d'Or" boils
      // down to the brand "cafe", which Jacobs' "Kawa ziarnista Café Crema Jacobs" also contains
      if (brand.length < 3 || variantWords.last() != brand) return false
      val ingHeader = header.ingredientId.trim()
      val ingVariant = variant.ingredientId.trim()
      return ingHeader.isEmpty() || ingVariant.isEmpty() || ingHeader == ingVariant
    }

    private val endLabelRx = Regex("^Do (\\d{1,2})\\.(\\d{1,2})$")

    /**
     * Whether a promo's "Do 06.12" label lies before [today] (Warsaw). The label carries no year, so
     * it is read as the date nearest to today: "Do 31.12" seen on 2 January is last year's, "Do
     * 05.01" seen on 28 December is next year's. A deal is still on for the whole of its last day.
     * Labels that are no end date ("Skarbonka", "Od 11.12", "Gazetka tygodnia") never expire.
     */
    internal fun isExpiredLabel(validLabel: String, today: LocalDate): Boolean {
      val m = endLabelRx.matchEntire(validLabel.trim()) ?: return false
      val day = m.groupValues[1].toInt()
      val month = m.groupValues[2].toInt()
      fun dayOf(year: Int): LocalDate? = runCatching { LocalDate.of(year, month, day) }.getOrNull()
      var end = dayOf(today.year) ?: return false
      val gap = ChronoUnit.DAYS.between(today, end)
      if (gap > 182) end = dayOf(today.year - 1) ?: return false
      else if (gap < -182) end = dayOf(today.year + 1) ?: return false
      return end.isBefore(today)
    }

    /** Keeps the Ukrainian title's "Олія · …" prefix while its Polish suffix follows the new base. */
    private fun isAllOneIngredient(group: List<StorePromo>): Boolean {
      val products = promotionContents(group)
      val known = products.filter { it.ingredientId.isNotBlank() }
      return known.map { it.ingredientId }.distinct().size <= 1 && (known.isEmpty() || known.size * 2 > products.size)
    }

    private fun umbrellaTitleUk(representative: StorePromo, titlePl: String): String {
      val uk = representative.productTitleUk
      if (uk.contains(" · ")) return "${uk.substringBefore(" · ")} · $titlePl".take(64)
      return if (uk.isBlank() || uk.trim() == representative.productTitlePl.trim()) titlePl else uk
    }

    /**
     * One leaflet box can advertise a whole product line at once ("WSZYSTKIE OLEJE WYBORNY, 1 L —
     * DRUGI ZA 1 ZŁ — MIESZAJ DOWOLNIE"), and Blix indexes every flavour printed inside it as its
     * own offer row — all of them sharing the same cutout photo, price and mechanic. Without this
     * the Promocje tab showed the identical card four times over.
     *
     * Two offers of the same store are the same umbrella promotion when either
     *   (A) they are printed in the very same leaflet box or point at the same cutout crop, or
     *   (B) they carry the same deal signature (price + mechanic + quantities) and name the same
     *       product line: same ingredient id plus the same leading two words, or — when neither
     *       maps to an ingredient — just the same leading two words. A signature with no price and
     *       no multi-buy says nothing, so there the brand must match too ([sharesBrandTail]), or
     *   (C) they carry the same deal signature and either list the very same words in another
     *       order, or one of them is the box's own header row — a plural head noun plus the brand
     *       ("Oleje Wyborny", "Oleje smakowe Kujawski") — and the other is a singular variant of
     *       that brand from the same leaflet run. Blix gives every variant its own crop URL and its
     *       own second word, so (A) and (B) alone kept "Oleje Wyborny", "Olej słonecznikowy
     *       Wyborny" and "Olej rzepakowy …" as three cards of one "drugi za 1 zł" box.
     *
     * Groups keep the position of their first member, so a stable feed stays stable.
     */
    private fun umbrellaGroups(promos: List<StorePromo>): List<List<StorePromo>> {
      if (promos.size < 2) return promos.map { listOf(it) }

      val parent = IntArray(promos.size) { it }
      fun find(start: Int): Int {
        var root = start
        while (parent[root] != root) root = parent[root]
        var walk = start
        while (parent[walk] != root) {
          val next = parent[walk]
          parent[walk] = root
          walk = next
        }
        return root
      }
      fun union(a: Int, b: Int) {
        val ra = find(a)
        val rb = find(b)
        if (ra != rb) parent[maxOf(ra, rb)] = minOf(ra, rb)
      }

      val titleWords = promos.map { umbrellaTitleWords(it.productTitlePl) }
      val byBox = HashMap<String, Int>()
      val byCutout = HashMap<String, Int>()
      val byCampaign = HashMap<String, MutableList<Int>>()
      val bySameWords = HashMap<String, Int>()
      val byFamily = HashMap<String, MutableList<Int>>()
      promos.forEachIndexed { i, promo ->
        // (A) the very same leaflet box or crop — several variants printed inside one promo box
        if (promo.boxKey.isNotEmpty()) {
          val key = "${promo.storeId}|${promo.boxKey}"
          val first = byBox[key]
          if (first == null) byBox[key] = i else union(first, i)
        }
        val cutout = leafletCutoutKey(promo.imageUrl)
        if (cutout.isNotEmpty()) {
          val key = "${promo.storeId}|$cutout"
          val first = byCutout[key]
          if (first == null) byCutout[key] = i else union(first, i)
        }
        // (B) the same campaign across variants and across leaflets. When the feed knows nothing of
        // the deal ("Cena w gazetce": no price, no multi-buy) the signature proves nothing, so the
        // brand has to match too: "Kawa ziarnista Jacobs" and "Kawa ziarnista Dallmayr" are two deals.
        val leading = umbrellaLeadingKey(promo.productTitlePl)
        if (leading.isNotEmpty()) {
          val key = "${promo.storeId}|${dealSignature(promo)}|${promo.ingredientId.trim()}|$leading"
          val bucket = byCampaign.getOrPut(key) { mutableListOf() }
          if (bucket.isNotEmpty()) {
            if (!isBlindDeal(promo)) union(bucket[0], i)
            else for (j in bucket) if (!inOtherBox(promos[j], promo) && sharesBrandTail(titleWords[j], titleWords[i])) union(j, i)
          }
          bucket.add(i)
        }
        // (C) the same words in another order, or the box's own header row and its variants
        val words = titleWords[i]
        if (words.size >= 2) {
          val sameWordsKey = "${promo.storeId}|${dealSignature(promo)}|${words.toSortedSet().joinToString(" ")}"
          val first = bySameWords[sameWordsKey]
          if (first == null) bySameWords[sameWordsKey] = i else union(first, i)

          val familyKey = "${promo.storeId}|${dealSignature(promo)}|${promo.validLabel.trim()}|${words[0].take(3)}"
          val bucket = byFamily.getOrPut(familyKey) { mutableListOf() }
          for (j in bucket) {
            val other = titleWords[j]
            if (inOtherBox(promos[j], promo)) continue
            if (isUmbrellaHeaderOf(promos[j], other, promo, words) || isUmbrellaHeaderOf(promo, words, promos[j], other)) {
              union(j, i)
            }
          }
          bucket.add(i)
        }
      }

      val groups = LinkedHashMap<Int, MutableList<StorePromo>>()
      promos.forEachIndexed { i, promo -> groups.getOrPut(find(i)) { mutableListOf() }.add(promo) }

      return groups.values.toList()
    }

    /**
     * Every row kept, the products of one promotion sharing a [StorePromo.boxKey] and standing next to
     * each other. The Promocje tab shows such a group as one card and lists the products inside it.
     */
    fun groupUmbrellaPromos(promos: List<StorePromo>): List<StorePromo> =
      umbrellaGroups(promos).flatMap { group ->
        val key = if (group.size > 1) group.first().id else ""
        group.map { it.copy(boxKey = key) }
      }

    /** One card per promotion, the products inside it dropped. */
    fun deduplicateUmbrellaPromos(promos: List<StorePromo>): List<StorePromo> =
      umbrellaGroups(promos).map { umbrellaCard(it) }

    /** What the card of one promotion says: the best-described product under the group's common title. */
    fun umbrellaCard(group: List<StorePromo>): StorePromo {
      if (group.size == 1) return group.first()
      // Richest entry of the group: priced first, then deepest discount, then a badge, then a photo,
      // then a link to an ingredient (a box header row like "Oleje Wyborny" maps to none).
      val representative = group.maxWithOrNull(
        compareBy(
          { if (it.promoPrice > 0.0) 1 else 0 },
          { it.effectiveDiscountPercent },
          { if (it.promoBadgePl.isNotBlank()) 1 else 0 },
          { if (it.imageUrl.isNotBlank()) 1 else 0 },
          { if (it.ingredientId.isNotBlank()) 1 else 0 }
        )
      ) ?: group.first()
      val titlePl = umbrellaTitle(group, representative)
      return representative.copy(
        productTitlePl = titlePl,
        // "Кава · …" fits only a box of coffee, not one of coffee and tea, nor one where a single
        // product of seven is coffee.
        productTitleUk = if (isAllOneIngredient(group)) umbrellaTitleUk(representative, titlePl) else titlePl
      )
    }
  }
}

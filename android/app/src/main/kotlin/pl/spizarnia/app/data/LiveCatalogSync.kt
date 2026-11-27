package pl.spizarnia.app.data

import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeIngredient
import pl.spizarnia.app.model.StorePromo

class LiveCatalogSync {

  private val json = Json { ignoreUnknownKeys = true }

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
    OfferRule("oil", 1000.0, "ml", 9.89, "Олія", listOf(rx("olej rzepakow"), rx("olej s[łl]onecznikow"), rx("olej kujawski")), listOf(rx("silnik"))),
    OfferRule("tomato_passata", 500.0, "g", 6.29, "Томатна пасата", listOf(rx("passata"), rx("przecier pomidorow"), rx("koncentrat pomidorow"))),
    OfferRule("coffee", 250.0, "g", 19.99, "Кава", listOf(rx("kawa mielona"), rx("kawa ziarnista")), listOf(rx("rozpuszczaln"), rx("nap[óo]j")))
  )

  private val nonFoodLeafletRx = rx("wina|wino|alkohol|przemys[łl]|zabawk|moda|ogrod|narz[ęe]dz|kwiat")
  private val windowOffersRx = Regex("""window\.offers\s*=\s*(\[[^\r\n]+\])""")

  private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

  private fun httpGet(url: String, timeoutMs: Int = 5500): String? {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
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

  private fun matchRule(name: String): OfferRule? {
    for (r in rules) {
      if (r.exclude.any { it.containsMatchIn(name) }) continue
      if (r.include.any { it.containsMatchIn(name) }) return r
    }
    return null
  }

  suspend fun fetchLivePolishPromos(): List<StorePromo> = withContext(Dispatchers.IO) {
    val storeIds = SeedCatalog.stores.map { it.id }
    val perStore = coroutineScope {
      storeIds.map { storeId ->
        async {
          val live = runCatching { scrapeBlixStore(storeId) }.getOrDefault(emptyList())
          val fallbacks = SeedCatalog.defaultPromos.filter { it.storeId == storeId }
          if (live.size >= 4) {
            live
          } else {
            val liveIngIds = live.map { it.ingredientId }.toSet()
            live + fallbacks.filterNot { it.ingredientId in liveIngIds }
          }
        }
      }.awaitAll()
    }
    perStore.flatten()
  }

  private fun scrapeBlixStore(storeId: String): List<StorePromo> {
    val storeHtml = httpGet("https://blix.pl/sklep/$storeId/") ?: return emptyList()
    val linkRx = Regex("""(?:https://blix\.pl)?(/sklep/$storeId/gazetka/\d+/)""", RegexOption.IGNORE_CASE)

    data class LeafletCandidate(val url: String, val nonFoodPenalty: Int)
    val seen = HashSet<String>()
    val candidates = ArrayList<LeafletCandidate>()

    for (m in linkRx.findAll(storeHtml)) {
      val url = "https://blix.pl${m.groupValues[1]}"
      if (!seen.add(url)) continue
      val start = max(0, m.range.first - 120)
      val end = min(storeHtml.length, m.range.last + 320)
      val ctx = storeHtml.substring(start, end)
      val penalty = if (nonFoodLeafletRx.containsMatchIn(ctx)) 1 else 0
      candidates.add(LeafletCandidate(url, penalty))
    }

    val sorted = candidates.sortedBy { it.nonFoodPenalty }.take(4)
    val bestByIngredient = LinkedHashMap<String, StorePromo>()

    for (cand in sorted) {
      val leafletHtml = httpGet(cand.url) ?: continue
      val offersJsonStr = windowOffersRx.find(leafletHtml)?.groupValues?.getOrNull(1) ?: continue
      val offersArr = runCatching { json.parseToJsonElement(offersJsonStr).jsonArray }.getOrNull() ?: continue

      for (el in offersArr) {
        val obj = runCatching { el.jsonObject }.getOrNull() ?: continue
        val name = obj["name"]?.jsonPrimitive?.content?.trim().orEmpty()
        if (name.isEmpty()) continue
        val priceGrosze = obj["price"]?.jsonPrimitive?.doubleOrNull ?: 0.0
        if (priceGrosze <= 50.0 || priceGrosze > 6500.0) continue

        val rule = matchRule(name) ?: continue
        val promoPrice = kotlin.math.round(priceGrosze) / 100.0
        var discountPct = obj["percentDiscount"]?.jsonPrimitive?.intOrNull ?: 0
        val regularPrice: Double
        if (discountPct in 5..79) {
          regularPrice = kotlin.math.round((promoPrice / (1.0 - discountPct / 100.0)) * 100.0) / 100.0
        } else if (promoPrice < rule.refPrice * 0.92) {
          regularPrice = rule.refPrice
          discountPct = (((regularPrice - promoPrice) / regularPrice) * 100.0).roundToInt()
        } else {
          regularPrice = kotlin.math.round(promoPrice * 1.22 * 100.0) / 100.0
          discountPct = 18
        }

        val currentBest = bestByIngredient[rule.ingredientId]
        if (currentBest == null || promoPrice < currentBest.promoPrice) {
          val brand = obj["brandName"]?.jsonPrimitive?.content?.trim().orEmpty()
          val fullPl = if (brand.isNotEmpty() && !name.contains(brand, ignoreCase = true) && !brand.equals(storeId, ignoreCase = true)) {
            "$name $brand"
          } else name
          val imageUrl = obj["image"]?.jsonPrimitive?.content?.trim().orEmpty()
          val endDateRaw = runCatching {
            obj["dateEnd"]?.jsonObject?.get("date")?.jsonPrimitive?.content
          }.getOrNull().orEmpty()
          val validLabel = if (endDateRaw.length >= 10) {
            val parts = endDateRaw.take(10).split("-")
            if (parts.size == 3) "Do ${parts[2]}.${parts[1]}" else "Gazetka tygodnia"
          } else "Gazetka tygodnia"
          val leafletId = obj["leafletId"]?.jsonPrimitive?.intOrNull ?: 0

          bestByIngredient[rule.ingredientId] = StorePromo(
            id = "live_${storeId}_${rule.ingredientId}_$leafletId",
            storeId = storeId,
            ingredientId = rule.ingredientId,
            productTitlePl = fullPl.take(64),
            productTitleUk = "${rule.ukPrefix} · ${name.take(36)}",
            packQty = rule.packQty,
            packUnitCode = rule.unitCode,
            promoPrice = promoPrice,
            regularPrice = regularPrice,
            discountPercent = discountPct.coerceIn(10, 65),
            validLabel = validLabel,
            imageUrl = imageUrl
          )
        }
      }
      if (bestByIngredient.size >= 10) break
    }

    return bestByIngredient.values.toList()
  }

  private data class MealIngMap(val id: String, val pl: String, val uk: String, val qty: Double, val unit: String)

  private val mealDbIngMap = mapOf(
    "chicken" to MealIngMap("chicken_fillet", "Pierś z kurczaka", "Куряче філе", 400.0, "g"),
    "chicken breast" to MealIngMap("chicken_fillet", "Pierś z kurczaka", "Куряче філе", 400.0, "g"),
    "chicken breasts" to MealIngMap("chicken_fillet", "Pierś z kurczaka", "Куряче філе", 400.0, "g"),
    "minced beef" to MealIngMap("minced_meat", "Mięso mielone", "Фарш", 400.0, "g"),
    "minced pork" to MealIngMap("minced_meat", "Mięso mielone", "Фарш", 400.0, "g"),
    "pork" to MealIngMap("pork_loin", "Schab wieprzowy", "Свинина", 400.0, "g"),
    "bacon" to MealIngMap("bacon_ham", "Boczek", "Бекон", 150.0, "g"),
    "kielbasa" to MealIngMap("sausage", "Kiełbasa", "Ковбаса", 300.0, "g"),
    "sausages" to MealIngMap("sausage", "Kiełbasa", "Ковбаски", 300.0, "g"),
    "butter" to MealIngMap("butter", "Masło", "Масло вершкове", 30.0, "g"),
    "milk" to MealIngMap("milk", "Mleko", "Молоко", 250.0, "ml"),
    "eggs" to MealIngMap("eggs", "Jajka", "Яйця", 2.0, "pcs"),
    "egg" to MealIngMap("eggs", "Jajka", "Яйця", 1.0, "pcs"),
    "sour cream" to MealIngMap("sour_cream", "Śmietana", "Сметана", 100.0, "g"),
    "cheese" to MealIngMap("hard_cheese", "Ser żółty", "Сир твердий", 80.0, "g"),
    "potatoes" to MealIngMap("potatoes", "Ziemniaki", "Картопля", 500.0, "g"),
    "mushrooms" to MealIngMap("mushrooms", "Pieczarki", "Печериці", 300.0, "g"),
    "onion" to MealIngMap("onion", "Cebula", "Цибуля", 1.0, "pcs"),
    "onions" to MealIngMap("onion", "Cebula", "Цибуля", 1.0, "pcs"),
    "carrots" to MealIngMap("carrot", "Marchew", "Морква", 1.0, "pcs"),
    "carrot" to MealIngMap("carrot", "Marchew", "Морква", 1.0, "pcs"),
    "cabbage" to MealIngMap("cabbage", "Kapusta", "Капуста", 400.0, "g"),
    "beetroot" to MealIngMap("beetroot", "Buraki", "Буряк", 2.0, "pcs"),
    "tomatoes" to MealIngMap("tomatoes", "Pomidory", "Помідори", 2.0, "pcs"),
    "cucumber" to MealIngMap("cucumber", "Ogórki", "Огірки", 2.0, "pcs"),
    "garlic" to MealIngMap("garlic", "Czosnek", "Часник", 1.0, "pcs"),
    "flour" to MealIngMap("flour", "Mąka pszenna", "Борошно", 250.0, "g"),
    "spaghetti" to MealIngMap("pasta", "Makaron", "Макарони", 300.0, "g"),
    "pasta" to MealIngMap("pasta", "Makaron", "Макарони", 300.0, "g"),
    "rice" to MealIngMap("rice", "Ryż", "Рис", 250.0, "g"),
    "tomato puree" to MealIngMap("tomato_passata", "Passata pomidorowa", "Томатна пасата", 200.0, "g"),
    "olive oil" to MealIngMap("oil", "Olej", "Олія", 20.0, "ml"),
    "vegetable oil" to MealIngMap("oil", "Olej", "Олія", 20.0, "ml"),
    "honey" to MealIngMap("honey", "Miód", "Мед", 1.0, "tbsp"),
    "apples" to MealIngMap("apples", "Jabłka", "Яблука", 2.0, "pcs")
  )

  private val localizedMealTitles = mapOf(
    "53018" to ("Bigos myśliwski tradycyjny" to "Бігос мисливський традиційний"),
    "53021" to ("Gołąbki w sosie pomidorowym" to "Голубці по-польськи"),
    "53305" to ("Gołąbki duszone w kapuście" to "Голубці тушковані в капусті"),
    "53309" to ("Sałatka ze świeżych ogórków" to "Хрусткий салат зі свіжих огірків"),
    "53304" to ("Domowe babeczki maślane" to "Домашні вершкові кекси"),
    "53307" to ("Surówka z buraków i kapusty" to "Салат із буряка та капусти"),
    "53310" to ("Chałka drożdżowa maślana" to "Домашня плетена хала"),
    "53312" to ("Surówka z młodej kapusty" to "Свіжий салат із капусти"),
    "53313" to ("Placuszki buraczane" to "Бурякові оладки зі сметаною"),
    "53314" to ("Pierogi z kiszoną kapustą" to "Вареники з квашеною капустою"),
    "53315" to ("Czerwona kapusta duszona z kabanosem" to "Тушкована капуста з кабаносами"),
    "53316" to ("Naleśniki buraczane z serem" to "Бурякові млинці з сиром"),
    "52846" to ("Zapiekanka z kurczakiem i pieczarkami" to "Запіканка з куркою та печерицями")
  )

  suspend fun fetchLiveMealDbRecipes(): List<Recipe> = withContext(Dispatchers.IO) {
    runCatching {
      val ids = LinkedHashSet<String>()
      ids.add("52846")
      for (area in listOf("Polish", "Ukrainian")) {
        val body = httpGet("https://www.themealdb.com/api/json/v1/1/filter.php?a=$area", 4500) ?: continue
        val meals = json.parseToJsonElement(body).jsonObject["meals"]?.jsonArray ?: continue
        for (m in meals.take(8)) {
          val id = m.jsonObject["idMeal"]?.jsonPrimitive?.content.orEmpty()
          if (id.isNotEmpty() && id in localizedMealTitles.keys) ids.add(id)
        }
      }

      coroutineScope {
        ids.take(8).map { mealId ->
          async {
            val detailBody = httpGet("https://www.themealdb.com/api/json/v1/1/lookup.php?i=$mealId", 4500)
              ?: return@async null
            val m = json.parseToJsonElement(detailBody).jsonObject["meals"]
              ?.jsonArray?.firstOrNull()?.jsonObject ?: return@async null

            val ings = ArrayList<RecipeIngredient>()
            val seenIng = HashSet<String>()
            for (i in 1..20) {
              val rawIng = m["strIngredient$i"]?.jsonPrimitive?.content?.trim()?.lowercase().orEmpty()
              if (rawIng.isEmpty()) continue
              val mapped = mealDbIngMap[rawIng] ?: continue
              if (seenIng.add(mapped.id)) {
                ings.add(
                  RecipeIngredient(
                    ingredientId = mapped.id,
                    namePl = mapped.pl,
                    nameUk = mapped.uk,
                    quantity = mapped.qty,
                    unitCode = mapped.unit
                  )
                )
              }
            }
            if (ings.size < 2) return@async null

            val rawTitle = m["strMeal"]?.jsonPrimitive?.content?.trim().orEmpty()
            val (tPl, tUk) = localizedMealTitles[mealId] ?: (rawTitle to rawTitle)
            val thumb = m["strMealThumb"]?.jsonPrimitive?.content?.trim().orEmpty()
            val instr = m["strInstructions"]?.jsonPrimitive?.content.orEmpty()
            val steps = instr.split(Regex("""\r?\n|\.\s+"""))
              .map { it.trim() }
              .filter { it.length > 14 }
              .take(5)
              .map { if (it.endsWith(".")) it else "$it." }

            Recipe(
              id = "mealdb_$mealId",
              titlePl = tPl,
              titleUk = tUk,
              categoryId = "lunch",
              timeMinutes = 35,
              baseServings = 3,
              ingredients = ings,
              stepsPl = steps,
              stepsUk = steps,
              imageUrl = thumb
            )
          }
        }.awaitAll().filterNotNull()
      }
    }.getOrDefault(emptyList())
  }

  companion object {
    const val BAKED_SERVER_URL = "https://menu-spizarnia.vercel.app"
  }
}

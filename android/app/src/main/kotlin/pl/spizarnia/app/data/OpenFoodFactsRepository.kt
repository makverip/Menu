package pl.spizarnia.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.core.database.getStringOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import pl.spizarnia.app.domain.Lookalikes
import pl.spizarnia.app.domain.PolishReceiptParser
import pl.spizarnia.app.domain.ProductSearchEngine
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.model.CanonicalIngredient
import pl.spizarnia.app.model.UnitCode

data class EanProductResult(
  val ean: String,
  val ingredientId: String?,
  val namePl: String,
  val nameUk: String,
  val brand: String,
  val quantity: Double,
  val unitCode: String,
  val aisleId: String,
  val fromOpenFoodFacts: Boolean,
  /** Open Food Facts front photo, cached per EAN so it shows offline once fetched. */
  val imageUrl: String = "",
  /** Community products only: label text other users read off the pack. */
  val ingredients: String = "",
  val nutrition: pl.spizarnia.app.domain.NutritionFacts? = null
) {
  val unit: UnitCode get() = UnitCode.fromAny(unitCode)
  val aisle: AisleCategory get() = AisleCategory.fromId(aisleId)
  fun displayName(lang: AppLanguage): String =
    if (lang == AppLanguage.PL) namePl.ifBlank { nameUk } else nameUk.ifBlank { namePl }
}

class OpenFoodFactsRepository(
  private val context: Context,
  private val appDb: SpizarniaDatabase,
  private val communityBaseUrl: String = LiveCatalogSync.BAKED_SERVER_URL
) {

  private val lock = Any()
  private var bundledDb: SQLiteDatabase? = null

  /**
   * The bundled extract gained an `img_rev` column (the Open Food Facts photo revision) after v4.
   * Checked once per open so the same code works with both the shipped v4 database and a rebuilt one.
   */
  @Volatile private var bundledHasImgRev: Boolean = false

  private fun ensureBundledDb(): SQLiteDatabase? = synchronized(lock) {
    bundledDb?.takeIf { it.isOpen }?.let { return it }
    val targetFile = File(context.filesDir, LOCAL_DB_FILENAME)
    // Drop copies of older bundled extracts so an app update ships the new database
    context.filesDir.listFiles { f -> f.name.startsWith("off_poland_ean") && f.name != LOCAL_DB_FILENAME }
      ?.forEach { runCatching { it.delete() } }
    if (!targetFile.exists() || targetFile.length() < 4096L) {
      val tmpFile = File(context.filesDir, "$LOCAL_DB_FILENAME.tmp")
      val copied = runCatching {
        context.assets.open(ASSET_DB_NAME).use { input ->
          tmpFile.outputStream().use { output ->
            input.copyTo(output)
          }
        }
        if (targetFile.exists()) targetFile.delete()
        tmpFile.renameTo(targetFile)
      }.getOrDefault(false)
      if (!copied && !targetFile.exists()) return null
    }
    return runCatching {
      SQLiteDatabase.openDatabase(
        targetFile.absolutePath,
        null,
        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
      ).also {
        bundledDb = it
        bundledHasImgRev = hasColumn(it, "ean_products", "img_rev")
      }
    }.getOrNull()
  }

  private fun hasColumn(db: SQLiteDatabase, table: String, column: String): Boolean = runCatching {
    db.rawQuery("PRAGMA table_info($table)", null).use { c ->
      val nameIdx = c.getColumnIndex("name")
      while (c.moveToNext()) {
        if (c.getString(nameIdx).equals(column, ignoreCase = true)) return@runCatching true
      }
      false
    }
  }.getOrDefault(false)

  fun lookupBarcode(rawCode: String): EanProductResult? {
    val clean = normalizeBarcode(rawCode)
    if (clean.length < 8) return null

    val candidateCodes = buildList {
      add(clean)
      if (clean.length == 12) add("0$clean")
      if (clean.length == 13 && clean.startsWith("0")) add(clean.drop(1))
    }.distinct()

    // 1. User-learned / customized EAN products take top priority
    for (code in candidateCodes) {
      appDb.findUserEanProduct(code)?.let { return it }
    }

    // The shop's own scales printed this one: in the databases it stands for something else.
    if (isShopScaleCode(clean)) return null

    // 2. Community barcodes from the signed content pack (names several phones agreed on)
    for (code in candidateCodes) {
      appDb.findCommunityEanProduct(code)?.let { return withCanonical(it).copy(ean = clean) }
    }

    // 3. Bundled Open Food Facts Poland SQLite catalog (ODbL 1.0)
    val db = ensureBundledDb()
    if (db != null) for (code in candidateCodes) {
      val row = runCatching {
        db.rawQuery(
          "SELECT ean, name_pl, brand, quantity, unit_code, ingredient_id, aisle_id FROM ean_products WHERE ean = ? LIMIT 1",
          arrayOf(code)
        ).use { c ->
          if (c.moveToFirst()) {
            val ean = c.getString(0)
            val namePlRaw = c.getString(1).orEmpty()
            val brand = c.getString(2).orEmpty()
            val qty = c.getDouble(3)
            val unitCode = c.getString(4).orEmpty()
            val ingIdDb = c.getStringOrNull(5)
            val aisleIdDb = c.getString(6).orEmpty()

            val canonical = if (Lookalikes.isBabyFood("$namePlRaw $brand")) {
              null
            } else if (!ingIdDb.isNullOrBlank()) {
              SeedCatalog.ingredient(ingIdDb)
            } else {
              resolveCanonicalFromOffName(namePlRaw)
            }

            val finalNameUk = if (canonical != null) {
              if (brand.isNotBlank() && !canonical.nameUk.contains(brand, ignoreCase = true)) {
                "${canonical.nameUk} ($brand)"
              } else {
                canonical.nameUk
              }
            } else {
              namePlRaw
            }

            // A row with no size must take BOTH the quantity and the unit from the catalog, or
            // "250 g of soy sauce" with a stray unit_code = "pcs" becomes "250 шт".
            val (packQty, packUnit) = resolvePackSize(qty, unitCode, canonical)

            EanProductResult(
              ean = ean,
              ingredientId = canonical?.id ?: ingIdDb,
              namePl = namePlRaw,
              nameUk = finalNameUk,
              brand = brand,
              quantity = packQty,
              unitCode = packUnit,
              aisleId = canonical?.aisle?.id ?: aisleIdDb.ifBlank { AisleCategory.PANTRY_SPICES.id },
              fromOpenFoodFacts = true
            )
          } else null
        }
      }.getOrNull()
      if (row != null) return row
    }

    // 4. Online fallbacks: Open Food Facts first, then the shared Spiżarnia catalog
    //    (names other households gave to barcodes Open Food Facts does not know).
    //    The result is cached locally so the same product works offline next time.
    for (code in candidateCodes) {
      val online = fetchOnline(code) ?: continue
      runCatching {
        appDb.saveUserEanProduct(
          ean = clean,
          ingredientId = online.ingredientId,
          namePl = online.namePl,
          nameUk = online.nameUk,
          quantity = online.quantity,
          unitCode = online.unitCode,
          aisleId = online.aisleId
        )
      }
      return online.copy(ean = clean)
    }

    fetchCommunity(clean)?.let { community ->
      // Cached with the pack data (not as the user's own entry) so moderation can still replace it.
      runCatching { appDb.cacheCommunityEanProduct(community) }
      return withCanonical(community)
    }

    return null
  }

  /** Brand / aisle guess for an unknown barcode from other products of the same GS1 company prefix. */
  data class ManufacturerHint(val brand: String, val aisleId: String?, val sampleCount: Int)

  fun manufacturerHint(rawCode: String): ManufacturerHint? {
    val clean = normalizeBarcode(rawCode)
    if (clean.length != 13) return null
    val db = ensureBundledDb() ?: return null
    for (len in intArrayOf(9, 8, 7)) {
      val prefix = clean.take(len)
      val rows = runCatching {
        db.rawQuery(
          "SELECT brand, aisle_id FROM ean_products WHERE ean >= ? AND ean < ? LIMIT 200",
          arrayOf(prefix, prefix + "~")
        ).use { c ->
          buildList { while (c.moveToNext()) add(c.getString(0).orEmpty().trim() to c.getString(1).orEmpty()) }
        }
      }.getOrDefault(emptyList())
      if (rows.size < 3) continue
      val brands = rows.map { it.first }.filter { it.isNotBlank() }.groupingBy { it.lowercase() }.eachCount()
      val top = brands.maxByOrNull { it.value } ?: continue
      if (top.value * 10 < rows.size * 6) continue // need a clear majority (60%)
      val brand = rows.first { it.first.lowercase() == top.key }.first
      val aisles = rows.groupingBy { it.second }.eachCount()
      val aisle = aisles.maxByOrNull { it.value }?.takeIf { it.value * 10 >= rows.size * 6 }?.key
      return ManufacturerHint(brand, aisle, rows.size)
    }
    return null
  }

  /**
   * Shares a user-named product with other households: a vote signed by this phone's
   * Keystore key. It becomes visible to others only after several devices agree.
   */
  fun contributeToCommunity(
    ean: String,
    name: String,
    quantity: Double,
    unitCode: String,
    ingredientId: String?,
    aisleId: String,
    label: pl.spizarnia.app.domain.ProductLabel? = null
  ): CommunityClient.SendResult {
    val clean = normalizeBarcode(ean)
    if (clean.length < 8 || name.isBlank() || isShopScaleCode(clean)) return CommunityClient.SendResult.Rejected
    val vote = BarcodeVote(
      clean, name, quantity, unitCode, ingredientId, aisleId,
      ingredients = label?.ingredients.orEmpty(),
      nutrition = label?.nutrition?.takeIf { it.isUseful }?.toJson()
    )
    val result = send(vote)
    // The label is asked for only once, so what was read off it waits for the network.
    if (vote.hasLabel && result.isWorthRetrying) saveUnsentVotes(BarcodeVotes.with(unsentVotes(), vote))
    return result
  }

  /** Sends the labels that could not be sent when they were photographed. */
  fun sendWaitingVotes() {
    for (vote in unsentVotes()) {
      if (send(vote).isWorthRetrying) return
      saveUnsentVotes(unsentVotes().filter { it.ean != vote.ean })
    }
  }

  private val CommunityClient.SendResult.isWorthRetrying
    get() = this == CommunityClient.SendResult.Failed || this == CommunityClient.SendResult.RateLimited

  private fun send(vote: BarcodeVote) = CommunityClient(communityBaseUrl).voteBarcode(
    vote.ean, vote.name, vote.quantity, vote.unitCode, vote.ingredientId, vote.aisleId, vote.ingredients, vote.nutrition
  )

  private fun unsentVotes(): List<BarcodeVote> = BarcodeVotes.decode(appDb.getSetting(BarcodeVotes.KEY))

  private fun saveUnsentVotes(votes: List<BarcodeVote>) = appDb.setSetting(BarcodeVotes.KEY, BarcodeVotes.encode(votes))

  private fun withCanonical(p: EanProductResult): EanProductResult {
    val canonical = p.ingredientId?.let { id -> SeedCatalog.ingredient(id) } ?: return p
    return p.copy(ingredientId = canonical.id, aisleId = canonical.aisle.id)
  }

  private fun fetchCommunity(code: String): EanProductResult? = runCatching {
    val conn = (URL("$communityBaseUrl/api/products?ean=$code").openConnection() as HttpURLConnection).apply {
      connectTimeout = 4000
      readTimeout = 5000
      setRequestProperty("Accept", "application/json")
    }
    try {
      if (conn.responseCode != 200) return@runCatching null
      val root = json.parseToJsonElement(conn.inputStream.readTextAtMost()).jsonObject
      if (root["found"]?.jsonPrimitive?.contentOrNull != "true") return@runCatching null
      val p = root["product"]?.jsonObject ?: return@runCatching null
      fun str(k: String) = p[k]?.jsonPrimitive?.contentOrNull.orEmpty()
      val name = str("name").ifBlank { return@runCatching null }
      val canonical = SeedCatalog.ingredient(str("ingredientId"))
      EanProductResult(
        ean = code,
        ingredientId = canonical?.id,
        namePl = name,
        nameUk = name,
        brand = "",
        quantity = str("quantity").toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0,
        unitCode = str("unit").ifBlank { UnitCode.PCS.id },
        aisleId = canonical?.aisle?.id ?: str("aisleId").ifBlank { AisleCategory.PANTRY_SPICES.id },
        fromOpenFoodFacts = false,
        ingredients = str("ingredients"),
        nutrition = p["nutrition"]?.jsonObject?.let { n ->
          fun num(k: String) = n[k]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
          pl.spizarnia.app.domain.NutritionFacts(
            kcal = num("kcal"), fat = num("fat"), saturated = num("saturated"), carbs = num("carbs"),
            sugars = num("sugars"), fiber = num("fiber"), protein = num("protein"), salt = num("salt")
          ).takeIf { it.isUseful }
        }
      )
    } finally {
      conn.disconnect()
    }
  }.getOrNull()

  private fun fetchOnline(code: String): EanProductResult? = runCatching {
    val conn = (URL("$OFF_PRODUCT_URL$code.json?fields=$OFF_FIELDS").openConnection() as HttpURLConnection).apply {
      connectTimeout = 4000
      readTimeout = 5000
      setRequestProperty("User-Agent", OFF_USER_AGENT)
      setRequestProperty("Accept", "application/json")
    }
    try {
      if (conn.responseCode != 200) return@runCatching null
      val body = conn.inputStream.readTextAtMost()
      val root = json.parseToJsonElement(body).jsonObject
      val product = root["product"]?.jsonObject ?: return@runCatching null
      productFromOff(code, product)
    } finally {
      conn.disconnect()
    }
  }.getOrNull()

  private fun productFromOff(code: String, p: JsonObject): EanProductResult? {
    fun str(key: String) = p[key]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val name = str("product_name_pl").ifBlank { str("product_name") }.ifBlank { str("generic_name_pl") }
      .replace(Regex("\\s+"), " ")
    if (name.length < 2) return null
    val brand = str("brands").substringBefore(',').trim()
    val tags = p["categories_tags"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty().toSet()
    // Formula is filed under "milks" too, and no recipe is cooked from it.
    val canonical = if (Lookalikes.isBabyFood("$name $brand")) null else categoryMap().ingredientFor(tags)
      ?.let { id -> SeedCatalog.ingredient(id) }
      ?: resolveCanonicalFromOffName(name)
    val (qty, unit) = parseOffQuantity(str("quantity"))
    val (packQty, packUnit) = resolvePackSize(qty, unit, canonical)
    val displayName = if (brand.isNotBlank() && !name.contains(brand, ignoreCase = true)) "$name ($brand)" else name
    val photo = str("image_front_small_url").ifBlank { str("image_front_url") }
    // Cached even when empty, so a product without a photo is not re-queried on every search.
    runCatching { appDb.cacheProductImage(code, photo) }
    return EanProductResult(
      ean = code,
      ingredientId = canonical?.id,
      namePl = displayName,
      nameUk = canonical?.let { c -> if (brand.isNotBlank()) "${c.nameUk} ($brand)" else c.nameUk } ?: displayName,
      brand = brand,
      quantity = packQty,
      unitCode = packUnit,
      aisleId = canonical?.aisle?.id ?: categoryMap().aisleFor(tags),
      fromOpenFoodFacts = true,
      imageUrl = photo
    )
  }

  private class CategoryMap(
    val rules: List<Triple<String, Set<String>, Set<String>>>,
    val aisles: List<Pair<String, Set<String>>>
  ) {
    fun ingredientFor(tags: Set<String>): String? =
      rules.firstOrNull { (_, any, none) -> tags.any { it in any } && tags.none { it in none } }?.first

    fun aisleFor(tags: Set<String>): String =
      aisles.firstOrNull { (_, any) -> tags.any { it in any } }?.first ?: AisleCategory.PANTRY_SPICES.id
  }

  @Volatile private var categoryMapCache: CategoryMap? = null

  private fun categoryMap(): CategoryMap {
    categoryMapCache?.let { return it }
    val parsed = runCatching {
      val root = json.parseToJsonElement(
        context.assets.open(CATEGORY_MAP_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
      ).jsonObject
      fun set(o: JsonObject, k: String) = o[k]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty().toSet()
      CategoryMap(
        rules = root["rules"]!!.jsonArray.map { r ->
          val o = r.jsonObject
          Triple(o["id"]!!.jsonPrimitive.content, set(o, "any"), set(o, "none"))
        },
        aisles = root["aisles"]!!.jsonArray.map { r ->
          val o = r.jsonObject
          o["aisle"]!!.jsonPrimitive.content to set(o, "any")
        }
      )
    }.getOrDefault(CategoryMap(emptyList(), emptyList()))
    categoryMapCache = parsed
    return parsed
  }

  /**
   * Branded Polish products whose name matches [polishOrLatinTokens] (already translated from
   * Ukrainian by [ProductSearchEngine.searchStems]).
   *
   * SQL only narrows the rows: `LOWER()` in SQLite is ASCII-only, so "ŁOWICZ" would never match
   * "łowicz". The real filtering and ranking is done in Kotlin on diacritic-folded text.
   */
  fun searchBundledProductsByQuery(query: String, limit: Int = 24): List<EanProductResult> {
    val groups = ProductSearchEngine.polishStemGroups(query)
    if (groups.isEmpty()) return emptyList()
    return searchBundledByGroups(groups, limit, ProductSearchEngine.latinTypedStems(query))
  }

  fun searchBundledProducts(polishOrLatinTokens: List<String>, limit: Int = 24): List<EanProductResult> {
    val stems = polishOrLatinTokens.map { ProductSearchEngine.foldDiacritics(it).trim() }
      .filter { it.length >= 2 && it.all { ch -> ch in 'a'..'z' || ch.isDigit() } }
      .distinct()
      .take(6)
    if (stems.isEmpty()) return emptyList()
    // These tokens come from Latin/Polish text the caller already has, so brands are fair game.
    return searchBundledByGroups(stems.map { listOf(it) }, limit, stems.toSet())
  }

  private val foldedConsonantRx = Regex("[lszcn]")

  /**
   * One pattern per stem: every pattern is compared with all 155 000 products. LIKE already ignores
   * the case of Latin letters, and "_" stands for "l" as well as for the "ł" it was folded from.
   */
  private fun likePatternForStem(stem: String): String = escapeLike(stem).replace(foldedConsonantRx, "_")

  /**
   * [brandStems] are the stems that may also match the `brand` column. Stems auto-translated from
   * Ukrainian are deliberately excluded: "молоко" becomes "mleko", which is a prefix of the brand
   * "Mlekovita" and would otherwise turn a milk search into a Skyr/cheese search.
   */
  private fun searchBundledByGroups(
    groups: List<List<String>>,
    limit: Int,
    brandStems: Set<String>
  ): List<EanProductResult> {
    val trimmedGroups = groups.take(4).map { it.take(4) }.filter { it.isNotEmpty() }
    if (trimmedGroups.isEmpty()) return emptyList()
    val db = ensureBundledDb() ?: return emptyList()
    val imgRevCol = if (bundledHasImgRev) ", img_rev" else ", NULL"

    fun queryWithJoiner(joiner: String, sqlLimit: Int): List<BundledRow> {
      val args = ArrayList<String>()
      val groupClauses = trimmedGroups.map { group ->
        val sub = ArrayList<String>()
        for (stem in group) {
          val pattern = "%${likePatternForStem(stem)}%"
          sub.add("name_pl LIKE ? ESCAPE '\\'")
          args.add(pattern)
          if (stem in brandStems) {
            sub.add("brand LIKE ? ESCAPE '\\'")
            args.add(pattern)
          }
        }
        "(${sub.joinToString(" OR ")})"
      }
      val where = groupClauses.joinToString(" $joiner ")
      return runCatching {
        db.rawQuery(
          "SELECT ean, name_pl, brand, quantity, unit_code, ingredient_id, aisle_id$imgRevCol " +
            "FROM ean_products WHERE $where " +
            "ORDER BY CASE WHEN ean LIKE '590%' THEN 0 ELSE 1 END LIMIT $sqlLimit",
          args.toTypedArray()
        ).use { c ->
          buildList {
            while (c.moveToNext()) {
              add(
                BundledRow(
                  ean = c.getString(0).orEmpty(),
                  namePl = c.getString(1).orEmpty(),
                  brand = c.getString(2).orEmpty(),
                  quantity = c.getDouble(3),
                  unitCode = c.getString(4).orEmpty(),
                  ingredientId = c.getStringOrNull(5),
                  aisleId = c.getString(6).orEmpty(),
                  imgRev = if (c.isNull(7)) null else c.getString(7)
                )
              )
            }
          }
        }
      }.getOrDefault(emptyList())
    }

    val strictRows = queryWithJoiner("AND", (limit * 8).coerceAtMost(300))
    val allRows = if (strictRows.size >= 5 || trimmedGroups.size == 1) {
      strictRows
    } else {
      (strictRows + queryWithJoiner("OR", (limit * 10).coerceAtMost(400))).distinctBy { it.ean }
    }
    val rows = allRows.filter {
      isCuratedBundledRow(it.namePl, it.brand, it.ingredientId, trimmedGroups, brandStems)
    }
    if (rows.isEmpty()) return emptyList()

    // A real cached photo and a known pack size are what make a tile usable in the catalog grid.
    val scored = rows.mapNotNull { row ->
      val groupHits = countGroupHits(row.namePl, row.brand, trimmedGroups, brandStems)
      if (groupHits == 0) null else row to groupHits
    }.sortedWith(
      compareByDescending<Pair<BundledRow, Int>> { it.second }
        .thenByDescending { !it.first.imgRev.isNullOrBlank() }
        .thenByDescending { it.first.quantity > 0.0 }
        .thenBy { if (it.first.ean.startsWith("590")) 0 else 1 }
        .thenBy { it.first.namePl.length }
    ).take(limit)
    if (scored.isEmpty()) return emptyList()

    val cached = runCatching { appDb.getCachedProductImages(scored.map { it.first.ean }) }
      .getOrDefault(emptyMap())

    return scored.map { (row, _) ->
      val canonical = row.ingredientId?.takeIf { it.isNotBlank() }
        ?.let { id -> SeedCatalog.ingredient(id) }
      val (packQty, packUnit) = resolvePackSize(row.quantity, row.unitCode, canonical)
      EanProductResult(
        ean = row.ean,
        ingredientId = canonical?.id ?: row.ingredientId,
        namePl = row.namePl,
        nameUk = canonical?.nameUk ?: row.namePl,
        brand = row.brand,
        quantity = packQty,
        unitCode = packUnit,
        aisleId = canonical?.aisle?.id ?: row.aisleId.ifBlank { AisleCategory.PANTRY_SPICES.id },
        fromOpenFoodFacts = true,
        imageUrl = ProductSearchEngine.buildOffImageUrl(row.ean, row.imgRev)
          .ifBlank { cached[row.ean].orEmpty() }
      )
    }
  }

  private data class BundledRow(
    val ean: String,
    val namePl: String,
    val brand: String,
    val quantity: Double,
    val unitCode: String,
    val ingredientId: String?,
    val aisleId: String,
    val imgRev: String?
  )

  /**
   * Fills in photos for the EANs currently on screen that have none yet, in one short batched call.
   * A product the database has no picture of is cached as an empty URL, so it is not asked about twice;
   * a call that failed says nothing about the pictures and is not remembered.
   */
  fun enrichProductImagesOnline(eans: List<String>): Map<String, String> {
    val cached = runCatching { appDb.getCachedProductImages(eans) }.getOrDefault(emptyMap())
    val todo = eans.map { normalizeBarcode(it) }
      .filter { it.length >= 8 && it !in cached }
      .distinct()
      .take(ONLINE_IMAGE_BATCH)
    if (todo.isEmpty() || !maySearchOnline(System.currentTimeMillis())) return cached

    val fetched: Map<String, String>? = runCatching {
      val url = "$OFF_SEARCH_URL?code=${todo.joinToString(",")}&fields=code,image_front_small_url,image_front_url"
      val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = IMAGE_TIMEOUT_MS
        readTimeout = IMAGE_TIMEOUT_MS
        setRequestProperty("User-Agent", OFF_USER_AGENT)
        setRequestProperty("Accept", "application/json")
      }
      try {
        if (conn.responseCode != 200) return@runCatching null
        val body = conn.inputStream.readTextAtMost()
        val products = json.parseToJsonElement(body).jsonObject["products"]?.jsonArray.orEmpty()
        products.mapNotNull { el ->
          val o = el.jsonObject
          fun str(k: String) = o[k]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
          val code = str("code").ifBlank { return@mapNotNull null }
          code to str("image_front_small_url").ifBlank { str("image_front_url") }
        }.toMap()
      } finally {
        conn.disconnect()
      }
    }.getOrNull()
    if (fetched == null) return cached

    val resolved = todo.associateWith { fetched[it].orEmpty() }
    runCatching { appDb.cacheProductImages(resolved) }
    return cached + resolved
  }

  private val onlineSearches = ArrayDeque<Long>()

  /** Open Food Facts allows 10 searches a minute from one address and blocks those who send more. */
  private fun maySearchOnline(now: Long): Boolean = synchronized(onlineSearches) {
    while (onlineSearches.isNotEmpty() && now - onlineSearches.first() !in 0 until 60_000L) onlineSearches.removeFirst()
    if (onlineSearches.size >= ONLINE_SEARCHES_A_MINUTE) return@synchronized false
    onlineSearches.addLast(now)
    true
  }

  private fun escapeLike(raw: String): String =
    raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

  fun bundledRecordCount(): Int {
    val db = ensureBundledDb() ?: return 0
    return runCatching {
      db.rawQuery("SELECT COUNT(*) FROM ean_products", null).use { c ->
        if (c.moveToFirst()) c.getInt(0) else 0
      }
    }.getOrDefault(0)
  }

  fun close() {
    synchronized(lock) {
      runCatching { bundledDb?.close() }
      bundledDb = null
    }
  }

  private val json = Json { ignoreUnknownKeys = true }

  companion object {

    /**
     * How many of the typed words a bundled row satisfies. A stem matches the product name always,
     * and the brand only when the user typed it in Latin letters: "молоко" translates to the stem
     * "mleko", which is a prefix of the brand "Mlekovita" and must not turn a milk search into a
     * Skyr search.
     */
    fun countGroupHits(
      namePl: String,
      brand: String,
      groups: List<List<String>>,
      brandStems: Set<String>
    ): Int {
      val foldedName = ProductSearchEngine.foldDiacritics(namePl)
      val foldedBrand = ProductSearchEngine.foldDiacritics(brand)
      return groups.count { group ->
        group.any { stem ->
          foldedName.contains(stem) || (stem in brandStems && foldedBrand.contains(stem))
        }
      }
    }

    private val junkOffNameRx = Regex("^(?:test|testowy|xxx+|aaa+|unknown|produkt)\\b", RegexOption.IGNORE_CASE)

    /** Foreign-language category words crowd-entered as a product name ("Légumes", "Gemüse"). */
    private val foreignGenericOffNameRx =
      Regex("l[ée]gumes|gem[üu]se|haltbare|fr[üu]chte|\\bobst\\b", RegexOption.IGNORE_CASE)

    /** A Latin or Cyrillic letter; by ranges, because the iPhone build has no \p{IsLatin}. */
    private val anyLetterRx =
      Regex("[A-Za-z\\u00C0-\\u00D6\\u00D8-\\u00F6\\u00F8-\\u02AF\\u1E00-\\u1EFF\\u0400-\\u052F]")

    /**
     * Whether a bundled Open Food Facts row is worth a tile of its own.
     *
     * The extract is crowd-entered and uneven: unbranded rows ("pomidor", "Pomidory", "czosnek")
     * only duplicate our own clean generic tile with a worse photo, some names are test junk or a
     * foreign-language category word, and a flavour tail can make a row look like a hit it is not
     * ("Pomidory suszone z czosnkiem" for "часник").
     */
    fun isCuratedBundledRow(
      namePl: String,
      brand: String,
      ingredientId: String?,
      groups: List<List<String>>,
      brandStems: Set<String>
    ): Boolean {
      if (brand.isBlank()) return false
      val name = namePl.trim()
      if (name.length < 3) return false
      if (junkOffNameRx.containsMatchIn(name)) return false
      if (!anyLetterRx.containsMatchIn(name)) return false
      if (ingredientId.isNullOrBlank() && foreignGenericOffNameRx.containsMatchIn(name)) return false
      if (groups.size == 1 &&
        countGroupHits(ProductSearchEngine.primaryProductHead(name), brand, groups, brandStems) == 0
      ) {
        return false
      }
      return true
    }

    private class EnglishOffName(
      val canonicalId: String,
      val include: Regex,
      val exclude: Regex? = null
    )

    private fun en(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    /**
     * International groceries sold in Poland whose Open Food Facts row keeps its English name and
     * no Polish category tag, so neither the category map nor the Polish name matcher can place
     * them: "Maple Syrup" and "Premium soy sauce less salt" would stay English and "1 шт".
     */
    private val ENGLISH_OFF_NAMES: List<EnglishOffName> = listOf(
      EnglishOffName(
        "maple_syrup",
        en("\\bmaple\\s+syr(?:up|op)\\b"),
        en("\\bmaple\\s+(?:bacon|chicken)\\b|\\bchips?\\b|\\boatmeal\\b")
      ),
      EnglishOffName("soy_sauce", en("\\bsoy(?:a)?\\s+sauce\\b|\\btamari\\b|\\bshoyu\\b")),
      EnglishOffName("sweet_chili_sauce", en("\\bsweet\\s+chill?i\\s+sauce\\b")),
      EnglishOffName("sriracha_sauce", en("\\bsriracha\\b")),
      EnglishOffName("teriyaki_sauce", en("\\bteriyaki\\b")),
      EnglishOffName("oyster_sauce", en("\\boyster\\s+sauce\\b")),
      EnglishOffName("worcestershire_sauce", en("\\bworcestershire\\b")),
      EnglishOffName("bbq_sauce", en("\\bbbq\\s+sauce\\b|\\bbarbecue\\s+sauce\\b")),
      EnglishOffName("garlic_sauce", en("\\bgarlic\\s+sauce\\b")),
      EnglishOffName("peanut_butter", en("\\bpeanut\\s+butter\\b")),
      EnglishOffName("coconut_milk", en("\\bcoconut\\s+milk\\b")),
      EnglishOffName("oat_milk", en("\\boat\\s+(?:milk|drink)\\b")),
      EnglishOffName("almond_milk", en("\\balmond\\s+(?:milk|drink)\\b")),
      EnglishOffName("soy_milk", en("\\bsoy(?:a)?\\s+(?:milk|drink)\\b")),
      EnglishOffName("coconut_oil", en("\\bcoconut\\s+oil\\b")),
      EnglishOffName("sesame_oil", en("\\bsesame\\s+oil\\b")),
      EnglishOffName("oil", en("\\b(?:olive|sunflower|rapeseed|canola)\\s+oil\\b")),
      EnglishOffName("apple_cider_vinegar", en("\\bapple\\s+cider\\s+vinegar\\b")),
      EnglishOffName("balsamic_vinegar", en("\\bbalsamic\\s+vinegar\\b")),
      EnglishOffName("rice_vinegar", en("\\brice\\s+vinegar\\b")),
      EnglishOffName("cream_cheese", en("\\bcream\\s+cheese\\b")),
      EnglishOffName("cottage_cheese", en("\\bcottage\\s+cheese\\b")),
      EnglishOffName("sour_cream", en("\\bsour\\s+cream\\b")),
      EnglishOffName("butter", en("\\b(?:creamery|unsalted|salted)\\s+butter\\b")),
      EnglishOffName("chickpeas", en("\\bchick\\s?peas\\b")),
      EnglishOffName("baked_beans", en("\\bbaked\\s+beans\\b")),
      EnglishOffName("dry_beans", en("\\bdried\\s+(?:\\w+\\s+)?beans\\b")),
      EnglishOffName("canned_beans", en("\\b(?:kidney|cannellini|black|white)\\s+beans\\b")),
      EnglishOffName("sun_dried_tomatoes", en("\\bsun[\\s-]?dried\\s+tomatoes\\b")),
      EnglishOffName("canned_tomatoes", en("\\b(?:chopped|peeled|crushed)\\s+tomatoes\\b")),
      EnglishOffName("tomato_paste", en("\\btomato\\s+(?:paste|concentrate)\\b")),
      EnglishOffName("tomato_passata", en("\\btomato\\s+passata\\b|\\bsieved\\s+tomatoes\\b")),
      EnglishOffName("brown_sugar", en("\\bbrown\\s+sugar\\b")),
      EnglishOffName("cane_sugar", en("\\bcane\\s+sugar\\b")),
      EnglishOffName("powdered_sugar", en("\\b(?:powdered|icing)\\s+sugar\\b")),
      EnglishOffName("baking_powder", en("\\bbaking\\s+powder\\b")),
      EnglishOffName("baking_soda", en("\\bbaking\\s+soda\\b")),
      EnglishOffName("chia_seeds", en("\\bchia\\s+seeds\\b")),
      EnglishOffName("pumpkin_seeds", en("\\bpumpkin\\s+seeds\\b")),
      EnglishOffName("sunflower_seeds", en("\\bsunflower\\s+seeds\\b"))
    )

    /**
     * The catalog ingredient behind an Open Food Facts product name, including the English and
     * international names that have no Polish equivalent in the extract.
     */
    fun resolveCanonicalFromOffName(nameRaw: String): CanonicalIngredient? {
      val name = nameRaw.trim()
      if (name.length < 3) return null
      for (rule in ENGLISH_OFF_NAMES) {
        if (rule.exclude?.containsMatchIn(name) == true) continue
        if (!rule.include.containsMatchIn(name)) continue
        SeedCatalog.ingredient(rule.canonicalId)?.let { return it }
      }
      return PolishReceiptParser.matchProductToCatalog(name, SeedCatalog.ingredients)
        .takeIf { it.confidence >= STRICT_NAME_MATCH }?.canonical
    }

    /**
     * Pack size for an Open Food Facts row: the size parsed from the row when it has one, otherwise
     * the catalog's typical pack — quantity AND unit together, never one without the other.
     */
    fun resolvePackSize(
      qty: Double,
      unitCode: String?,
      canonical: CanonicalIngredient?
    ): Pair<Double, String> {
      if (isMisprintedSize(qty, unitCode)) return resolvePackSize(0.0, UnitCode.PCS.id, canonical)
      if (qty > 0.0) {
        return qty to unitCode?.takeIf { it.isNotBlank() }.orEmpty()
          .ifBlank { canonical?.defaultUnit?.id ?: UnitCode.PCS.id }
      }
      if (canonical != null) return canonical.typicalPackQty to canonical.defaultUnit.id
      return 1.0 to (unitCode?.takeIf { it.isNotBlank() } ?: UnitCode.PCS.id)
    }

    /** A tea bag's 1.4 g given for the box, or tonnes: not the size of anything sold in a shop. */
    private fun isMisprintedSize(qty: Double, unitCode: String?): Boolean =
      (unitCode == UnitCode.GRAM.id || unitCode == UnitCode.MILLILITER.id) && qty > 0.0 && (qty < 5.0 || qty >= 20_000.0)

    /** Whether a bundled row is a search hit at all for [query] (every typed word must land). */
    fun matchesQuery(namePl: String, brand: String, query: String): Boolean {
      val groups = ProductSearchEngine.polishStemGroups(query).take(4).map { it.take(4) }
      if (groups.isEmpty()) return false
      return countGroupHits(namePl, brand, groups, ProductSearchEngine.latinTypedStems(query)) > 0
    }

    const val ASSET_DB_NAME = "off_poland_ean.db"
    // Bump when the bundled extract is rebuilt so devices replace their copy
    private const val LOCAL_DB_FILENAME = "off_poland_ean_v4.db"
    private val BARCODE_LENGTHS = setOf(8, 12, 13, 14)
    private const val CATEGORY_MAP_ASSET = "off_category_map.json"
    private const val STRICT_NAME_MATCH = 0.85
    /** One screenful of the catalog grid: covers every visible tile in a single OFF call. */
    private const val ONLINE_IMAGE_BATCH = 24
    private const val IMAGE_TIMEOUT_MS = 3500
    private const val ONLINE_SEARCHES_A_MINUTE = 6

    /** See [ProductSearchEngine.buildOffImageUrl]; kept here because callers reach for the repository. */
    fun buildOffImageUrl(ean: String, imgRev: String?): String =
      ProductSearchEngine.buildOffImageUrl(ean, imgRev)

    private const val OFF_PRODUCT_URL = "https://world.openfoodfacts.org/api/v2/product/"
    private const val OFF_SEARCH_URL = "https://world.openfoodfacts.org/api/v2/search"
    private const val OFF_FIELDS =
      "code,product_name,product_name_pl,generic_name_pl,brands,quantity,categories_tags,image_front_small_url,image_front_url"
    private const val OFF_USER_AGENT = "Spizarnia-Android/1.0 (pantry app; Open Food Facts ODbL)"

    private val offQtyRx = Regex(
      """(?:(\d+)\s*[x×*]\s*)?(\d+(?:[.,]\d+)?)\s*(kg|g|gr|ml|cl|l|szt|pcs|sztuk)\b""",
      RegexOption.IGNORE_CASE
    )

    /** "500 g" -> 500 g, "1,5 l" -> 1500 ml, "10 szt" -> 10 pcs. Mirrors tools/build_off_poland_db.py. */
    fun parseOffQuantity(raw: String): Pair<Double, String?> {
      val m = offQtyRx.find(raw) ?: return 0.0 to null
      val num = m.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return 0.0 to null
      return when (m.groupValues[3].lowercase()) {
        "kg" -> num * 1000.0 to UnitCode.GRAM.id
        "g", "gr" -> num to UnitCode.GRAM.id
        "l" -> num * 1000.0 to UnitCode.MILLILITER.id
        "cl" -> num * 10.0 to UnitCode.MILLILITER.id
        "ml" -> num to UnitCode.MILLILITER.id
        else -> num to UnitCode.PCS.id
      }
    }

    const val ODBL_SOURCE_URL = "https://pl.openfoodfacts.org"
    const val ODBL_LICENSE_NAME = "Open Database License (ODbL 1.0)"

    /** GS1 leaves the prefixes 20-29 to the shops: cheese weighed at the counter, a code that holds its price. */
    fun isShopScaleCode(code: String): Boolean =
      code.length == 13 && (code.startsWith("2") || code.startsWith("02")) || code.length == 12 && code.startsWith("2")

    fun normalizeBarcode(raw: String): String =
      raw.filter { it.isDigit() }.take(14)

    /** The last digit of a barcode follows from the others, so a mistyped one shows. */
    fun isPossibleBarcode(code: String): Boolean {
      // Eight digits with a zero in front are the short American code, which is checked another way.
      if (code.length == 8 && code.startsWith("0")) return true
      if (code.length !in BARCODE_LENGTHS || code.any { it !in '0'..'9' }) return false
      return code.reversed().mapIndexed { i, c -> (c - '0') * (if (i % 2 == 0) 1 else 3) }.sum() % 10 == 0
    }
  }
}

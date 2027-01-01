package pl.spizarnia.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.getStringOrNull
import java.util.Locale
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import pl.spizarnia.app.domain.CookingSessionState
import pl.spizarnia.app.domain.CookingTimers
import pl.spizarnia.app.domain.LearnedReceiptMapping
import pl.spizarnia.app.model.*

class SpizarniaDatabase(context: Context) :
  SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

  private val appContext: Context = context.applicationContext
  private val json = Json { ignoreUnknownKeys = true }

  /** The bundled built-in recipes (assets/recipes/catalog.json), read once per process. */
  private val builtins: BuiltinRecipes get() = BuiltinRecipeCatalog.load(appContext)

  override fun onConfigure(db: SQLiteDatabase) {
    super.onConfigure(db)
    db.setForeignKeyConstraintsEnabled(true)
    db.enableWriteAheadLogging()
  }

  override fun onCreate(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE app_settings (
        key TEXT PRIMARY KEY NOT NULL,
        value TEXT NOT NULL
      )
      """.trimIndent()
    )

    db.execSQL(
      """
      CREATE TABLE pantry_items (
        id TEXT PRIMARY KEY NOT NULL,
        ingredient_id TEXT,
        name_pl TEXT NOT NULL,
        name_uk TEXT NOT NULL,
        name_en TEXT NOT NULL DEFAULT '',
        name_ru TEXT NOT NULL DEFAULT '',
        quantity REAL NOT NULL,
        unit_code TEXT NOT NULL,
        aisle_id TEXT NOT NULL,
        updated_at INTEGER NOT NULL,
        image_url TEXT NOT NULL DEFAULT '',
        stocked_at INTEGER NOT NULL DEFAULT 0,
        remind_after INTEGER NOT NULL DEFAULT 0,
        snooze_count INTEGER NOT NULL DEFAULT 0
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX idx_pantry_ingredient ON pantry_items(ingredient_id)")
    createUsageTable(db)

    db.execSQL(
      """
      CREATE TABLE recipes (
        id TEXT PRIMARY KEY NOT NULL,
        title_pl TEXT NOT NULL,
        title_uk TEXT NOT NULL,
        category_id TEXT NOT NULL,
        time_minutes INTEGER NOT NULL,
        base_servings INTEGER NOT NULL,
        emoji TEXT NOT NULL DEFAULT '',
        steps_pl_json TEXT NOT NULL,
        steps_uk_json TEXT NOT NULL,
        is_custom INTEGER NOT NULL DEFAULT 0,
        is_favorite INTEGER NOT NULL DEFAULT 0,
        image_url TEXT NOT NULL DEFAULT '',
        cuisine_id TEXT NOT NULL DEFAULT 'home_classic',
        shared_with_family INTEGER NOT NULL DEFAULT 0,
        course_id TEXT NOT NULL DEFAULT '',
        detail_json TEXT NOT NULL DEFAULT ''
      )
      """.trimIndent()
    )

    db.execSQL(
      """
      CREATE TABLE recipe_ingredients (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        recipe_id TEXT NOT NULL REFERENCES recipes(id) ON DELETE CASCADE,
        ingredient_id TEXT,
        name_pl TEXT NOT NULL,
        name_uk TEXT NOT NULL,
        quantity REAL NOT NULL,
        unit_code TEXT NOT NULL,
        ing_key TEXT NOT NULL DEFAULT '',
        section TEXT NOT NULL DEFAULT '',
        optional INTEGER NOT NULL DEFAULT 0,
        scaling TEXT NOT NULL DEFAULT 'linear',
        note_pl TEXT NOT NULL DEFAULT '',
        note_uk TEXT NOT NULL DEFAULT ''
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX idx_rec_ing_recipe ON recipe_ingredients(recipe_id)")
    createCookingSessionTable(db)

    for (sql in PROMOS_SCHEMA) db.execSQL(sql)

    db.execSQL(
      """
      CREATE TABLE shopping_items (
        id TEXT PRIMARY KEY NOT NULL,
        ingredient_id TEXT,
        name_pl TEXT NOT NULL,
        name_uk TEXT NOT NULL,
        name_en TEXT NOT NULL DEFAULT '',
        name_ru TEXT NOT NULL DEFAULT '',
        needed_qty REAL NOT NULL,
        unit_code TEXT NOT NULL,
        aisle_id TEXT NOT NULL,
        attached_promo_id TEXT,
        buy_pack_qty REAL NOT NULL,
        buy_pack_unit_code TEXT NOT NULL,
        is_checked INTEGER NOT NULL DEFAULT 0,
        updated_at INTEGER NOT NULL,
        assigned_store_id TEXT,
        is_store_locked INTEGER NOT NULL DEFAULT 0,
        image_url TEXT NOT NULL DEFAULT ''
      )
      """.trimIndent()
    )

    db.execSQL(
      """
      CREATE TABLE cook_history (
        id TEXT PRIMARY KEY NOT NULL,
        recipe_id TEXT NOT NULL,
        title_pl TEXT NOT NULL,
        title_uk TEXT NOT NULL,
        emoji TEXT NOT NULL DEFAULT '',
        servings INTEGER NOT NULL,
        cooked_at INTEGER NOT NULL,
        image_url TEXT NOT NULL DEFAULT ''
      )
      """.trimIndent()
    )

    createScannerTables(db)
    createCatalogTables(db)

    seedInitialData(db)
  }

  private fun createCatalogTables(db: SQLiteDatabase) {
    // Resolved Open Food Facts photos, so a product picture loads instantly and offline next time.
    // An empty image_url is a cached "this product has no photo" and stops repeated lookups.
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS cached_product_images (
        ean TEXT PRIMARY KEY NOT NULL,
        image_url TEXT NOT NULL,
        updated_at INTEGER NOT NULL
      ) WITHOUT ROWID
      """.trimIndent()
    )

    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS user_custom_products (
        id TEXT PRIMARY KEY NOT NULL,
        name_pl TEXT NOT NULL,
        name_uk TEXT NOT NULL,
        unit_code TEXT NOT NULL,
        typical_qty REAL NOT NULL,
        aisle_id TEXT NOT NULL,
        image_url TEXT NOT NULL DEFAULT '',
        usage_count INTEGER NOT NULL DEFAULT 1,
        updated_at INTEGER NOT NULL
      )
      """.trimIndent()
    )
  }

  private fun createScannerTables(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS receipt_user_dictionary (
        raw_key TEXT PRIMARY KEY NOT NULL,
        ingredient_id TEXT,
        name_pl TEXT NOT NULL,
        name_uk TEXT NOT NULL,
        unit_code TEXT NOT NULL,
        aisle_id TEXT NOT NULL,
        updated_at INTEGER NOT NULL
      )
      """.trimIndent()
    )

    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS community_ean_products (
        ean TEXT PRIMARY KEY NOT NULL,
        name TEXT NOT NULL,
        quantity REAL NOT NULL,
        unit_code TEXT NOT NULL,
        ingredient_id TEXT,
        aisle_id TEXT NOT NULL
      ) WITHOUT ROWID
      """.trimIndent()
    )

    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS user_ean_products (
        ean TEXT PRIMARY KEY NOT NULL,
        ingredient_id TEXT,
        name_pl TEXT NOT NULL,
        name_uk TEXT NOT NULL,
        quantity REAL NOT NULL,
        unit_code TEXT NOT NULL,
        aisle_id TEXT NOT NULL,
        updated_at INTEGER NOT NULL
      )
      """.trimIndent()
    )
  }

  override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
    if (oldVersion < 2) {
      runCatching { db.execSQL("ALTER TABLE recipes ADD COLUMN image_url TEXT NOT NULL DEFAULT ''") }
      runCatching { db.execSQL("ALTER TABLE cook_history ADD COLUMN image_url TEXT NOT NULL DEFAULT ''") }
      putSettingInternal(db, KEY_ONBOARDING_DONE, "true")
    }
    // Built-in recipe content (and cook_history photos) is no longer re-seeded per schema version:
    // [onOpen] re-seeds it whenever the bundled catalog's hash changes, which covers every upgrade.
    if (oldVersion < 3) {
      // No rows are written here: the columns of later versions do not exist yet.
      createScannerTables(db)
    }
    if (oldVersion < 4) {
      createScannerTables(db)
    }
    if (oldVersion < 5) {
      runCatching {
        db.execSQL("ALTER TABLE recipes ADD COLUMN cuisine_id TEXT NOT NULL DEFAULT 'home_classic'")
      }
      // Remove incomplete legacy MealDB entries so only full bilingual curated recipes remain
      db.delete("recipes", "id LIKE 'mealdb_%' AND is_custom = 0", null)
    }
    // Version 6 only added built-in recipes; the catalog re-seed in onOpen now does that.
    if (oldVersion < 7) {
      createCatalogTables(db)
      for (sql in V7_COLUMNS) {
        runCatching { db.execSQL(sql) }
      }
    }
    if (oldVersion < 8) {
      // Existing custom recipes stay on this phone until their owner shares them with the family.
      runCatching { db.execSQL("ALTER TABLE recipes ADD COLUMN shared_with_family INTEGER NOT NULL DEFAULT 0") }
    }
    if (oldVersion < 9) {
      // Recipe v2: course, structured steps and the other new fields; cooking-mode session.
      for (sql in V9_COLUMNS) {
        runCatching { db.execSQL(sql) }
      }
      createCookingSessionTable(db)
    }
    // Versions 10 and 11 only changed the offers cache, which version 13 rebuilds.
    if (oldVersion < 12) {
      // Pantry "how long has it been lying here" clock; known items start counting from their last edit.
      for (sql in V12_COLUMNS) {
        runCatching { db.execSQL(sql) }
      }
      runCatching { db.execSQL("UPDATE pantry_items SET stocked_at = updated_at WHERE stocked_at = 0") }
      createUsageTable(db)
    }
    if (oldVersion < 13) {
      // Offers come from our server alone now. The stored ones are thrown away, and so are the
      // picture addresses the household's rows kept from where the app used to read them.
      for (sql in V13_SQL) runCatching { db.execSQL(sql) }
    }
    if (oldVersion < 14) {
      for (sql in V14_SQL) runCatching { db.execSQL(sql) }
    }
    if (oldVersion < 15) {
      for (sql in V15_COLUMNS) runCatching { db.execSQL(sql) }
    }
    // The schema changed: re-apply the signed content pack on next sync.
    putSettingInternal(db, KEY_CONTENT_PACK_VERSION, "0")
    putSettingInternal(db, KEY_CONTENT_PACK_CHECKED_AT, "0")
  }

  /**
   * The cooking mode's single active session (recipe v2). One row at most (id = 1); [timers_json]
   * holds the running timers (CookingTimers.encode). Read and written by the cooking mode.
   */
  private fun createCookingSessionTable(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS cooking_session (
        id INTEGER PRIMARY KEY CHECK (id = 1),
        recipe_id TEXT NOT NULL,
        servings INTEGER NOT NULL,
        step_index INTEGER NOT NULL DEFAULT 0,
        started_at INTEGER NOT NULL,
        timers_json TEXT NOT NULL DEFAULT '[]',
        updated_at INTEGER NOT NULL
      )
      """.trimIndent()
    )
  }

  private fun seedInitialData(db: SQLiteDatabase) {
    putSettingInternal(db, KEY_SELECTED_STORE, "lidl")
    putSettingInternal(db, KEY_LANGUAGE, AppLanguage.forPhone(Locale.getDefault().language).code)
    putSettingInternal(db, KEY_KEEP_SCREEN_ON, "true")
    putSettingInternal(db, KEY_ONBOARDING_DONE, "false")
    // No family code until the user creates or joins a family (codes are server-issued).
    putSettingInternal(db, KEY_FAMILY_CODE, "")

    val catalog = builtins
    for (recipe in catalog.recipes) {
      insertRecipeInternal(db, recipe)
    }
    putSettingInternal(db, KEY_BUILTIN_CATALOG_HASH, catalog.contentHash)
    // No promos until the first sync: made-up samples, shown on a first launch without internet, stayed
    // on screen as if they were this week's leaflet.
  }

  /**
   * Runs after onCreate/onUpgrade on every open. The first open happens off the main thread
   * (KitchenViewModel loads its state on Dispatchers.IO), so the re-seed below never blocks the UI.
   */
  override fun onOpen(db: SQLiteDatabase) {
    super.onOpen(db)
    if (db.isReadOnly) return
    try {
      reseedBuiltinRecipesIfChanged(db)
    } catch (_: SQLiteException) {
      // A full phone: the app opens with the recipes it has, and the next start tries again.
    }
  }

  /**
   * Upserts every built-in recipe when the bundled catalog differs from the one seeded last
   * (a new app version, or an install that predates the catalog hash), keeping favourites, then
   * makes the signed content pack apply again on the next sync, since it may override built-ins.
   *
   * Recipes missing from the catalog are deliberately NOT deleted here: content-pack recipes are
   * stored as non-custom rows exactly like built-ins, and deleting them would lose favourites.
   */
  private fun reseedBuiltinRecipesIfChanged(db: SQLiteDatabase) {
    val catalog = builtins
    val stored = runCatching {
      db.rawQuery("SELECT value FROM app_settings WHERE key = ?", arrayOf(KEY_BUILTIN_CATALOG_HASH)).use { c ->
        if (c.moveToFirst()) c.getString(0) else ""
      }
    }.getOrDefault("")
    if (!BuiltinRecipeCatalog.needsReseed(stored, catalog)) return
    db.beginTransaction()
    try {
      val customIds = HashSet<String>()
      db.rawQuery("SELECT id FROM recipes WHERE is_custom = 1", null).use { c ->
        while (c.moveToNext()) customIds.add(c.getString(0))
      }
      for (recipe in catalog.recipes) {
        if (recipe.id in customIds) continue // never overwrite a recipe the user made
        insertRecipePreservingFavorite(db, recipe)
        val histCv = ContentValues().apply { put("image_url", recipe.imageUrl) }
        db.update("cook_history", histCv, "recipe_id = ?", arrayOf(recipe.id))
      }
      putSettingInternal(db, KEY_BUILTIN_CATALOG_HASH, catalog.contentHash)
      putSettingInternal(db, KEY_CONTENT_PACK_VERSION, "0")
      putSettingInternal(db, KEY_CONTENT_PACK_CHECKED_AT, "0")
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  private fun putSettingInternal(db: SQLiteDatabase, key: String, value: String) {
    val cv = ContentValues().apply {
      put("key", key)
      put("value", value)
    }
    db.insertWithOnConflict("app_settings", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
  }

  fun getSetting(key: String, defaultValue: String = ""): String {
    readableDatabase.rawQuery(
      "SELECT value FROM app_settings WHERE key = ?",
      arrayOf(key)
    ).use { cursor ->
      return if (cursor.moveToFirst()) cursor.getString(0) else defaultValue
    }
  }

  fun setSetting(key: String, value: String) {
    putSettingInternal(writableDatabase, key, value)
  }

  fun loadPantry(): List<PantryItem> {
    val list = ArrayList<PantryItem>()
    readableDatabase.rawQuery(
      """
      SELECT id, ingredient_id, name_pl, name_uk, quantity, unit_code, aisle_id, updated_at, image_url,
             stocked_at, remind_after, snooze_count, name_en, name_ru
      FROM pantry_items ORDER BY name_pl COLLATE NOCASE ASC
      """.trimIndent(),
      null
    ).use { c ->
      while (c.moveToNext()) {
        val ingId = c.getStringOrNull(1)
        list.add(
          PantryItem(
            id = c.getString(0),
            ingredientId = ingId,
            namePl = c.getString(2),
            nameUk = c.getString(3),
            quantity = c.getDouble(4),
            unitCode = c.getString(5),
            aisleId = c.getString(6),
            updatedAt = c.getLong(7),
            imageUrl = c.getString(8).orEmpty(),
            stockedAt = c.getLong(9),
            remindAfter = c.getLong(10),
            snoozeCount = c.getInt(11),
            nameEn = c.getString(12).orEmpty().ifBlank { CatalogTranslations.nameEn(ingId) },
            nameRu = c.getString(13).orEmpty().ifBlank { CatalogTranslations.nameRu(ingId) }
          )
        )
      }
    }
    return list
  }

  private fun createUsageTable(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS pantry_usage (
        id TEXT PRIMARY KEY NOT NULL,
        ingredient_id TEXT NOT NULL,
        use_days REAL NOT NULL,
        at INTEGER NOT NULL
      )
      """.trimIndent()
    )
  }

  /** What this household learned about how fast it uses products up (see UsageStats). */
  fun loadUsage(): List<UsageObservation> {
    val list = ArrayList<UsageObservation>()
    readableDatabase.rawQuery("SELECT id, ingredient_id, use_days, at FROM pantry_usage ORDER BY at ASC", null).use { c ->
      while (c.moveToNext()) {
        list.add(UsageObservation(c.getString(0), c.getString(1), c.getDouble(2), c.getLong(3)))
      }
    }
    return list
  }

  fun replaceUsage(items: List<UsageObservation>) {
    val db = writableDatabase
    db.beginTransaction()
    try {
      db.delete("pantry_usage", null, null)
      for (o in items) {
        val cv = ContentValues().apply {
          put("id", o.id)
          put("ingredient_id", o.ingredientId)
          put("use_days", o.useDays)
          put("at", o.at)
        }
        db.insertWithOnConflict("pantry_usage", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
      }
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  /** Runs [block] in one transaction; the replace/save calls inside join it, so all land or none. */
  fun <T> inTransaction(block: () -> T): T {
    val db = writableDatabase
    db.beginTransaction()
    try {
      val result = block()
      db.setTransactionSuccessful()
      return result
    } finally {
      db.endTransaction()
    }
  }

  fun replacePantry(items: List<PantryItem>) {
    val db = writableDatabase
    db.beginTransaction()
    try {
      db.delete("pantry_items", null, null)
      for (item in items) {
        val cv = ContentValues().apply {
          put("id", item.id)
          put("ingredient_id", item.ingredientId)
          put("name_pl", item.namePl)
          put("name_uk", item.nameUk)
          put("name_en", item.nameEn)
          put("name_ru", item.nameRu)
          put("quantity", item.quantity)
          put("unit_code", item.unitCode)
          put("aisle_id", item.aisleId)
          put("updated_at", item.updatedAt)
          put("image_url", item.imageUrl)
          put("stocked_at", item.stockedAt)
          put("remind_after", item.remindAfter)
          put("snooze_count", item.snoozeCount)
        }
        // Not insert(): that one hides a failed write, and the list would be saved with holes.
        db.insertWithOnConflict("pantry_items", null, cv, SQLiteDatabase.CONFLICT_NONE)
      }
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  fun loadShopping(): List<ShoppingItem> {
    val list = ArrayList<ShoppingItem>()
    readableDatabase.rawQuery(
      """
      SELECT id, ingredient_id, name_pl, name_uk, needed_qty, unit_code, aisle_id,
             attached_promo_id, buy_pack_qty, buy_pack_unit_code, is_checked, updated_at,
             assigned_store_id, is_store_locked, image_url, name_en, name_ru
      FROM shopping_items
      """.trimIndent(),
      null
    ).use { c ->
      while (c.moveToNext()) {
        val ingId = c.getStringOrNull(1)
        list.add(
          ShoppingItem(
            id = c.getString(0),
            ingredientId = ingId,
            namePl = c.getString(2),
            nameUk = c.getString(3),
            neededQty = c.getDouble(4),
            unitCode = c.getString(5),
            aisleId = c.getString(6),
            attachedPromoId = c.getStringOrNull(7),
            buyPackQty = c.getDouble(8),
            buyPackUnitCode = c.getString(9),
            isChecked = c.getInt(10) != 0,
            updatedAt = c.getLong(11),
            assignedStoreId = c.getStringOrNull(12),
            isStoreLocked = c.getInt(13) != 0,
            imageUrl = c.getString(14).orEmpty(),
            nameEn = c.getString(15).orEmpty().ifBlank { CatalogTranslations.nameEn(ingId) },
            nameRu = c.getString(16).orEmpty().ifBlank { CatalogTranslations.nameRu(ingId) }
          )
        )
      }
    }
    return list
  }

  fun replaceShopping(items: List<ShoppingItem>) {
    val db = writableDatabase
    db.beginTransaction()
    try {
      db.delete("shopping_items", null, null)
      for (item in items) {
        val cv = ContentValues().apply {
          put("id", item.id)
          put("ingredient_id", item.ingredientId)
          put("name_pl", item.namePl)
          put("name_uk", item.nameUk)
          put("name_en", item.nameEn)
          put("name_ru", item.nameRu)
          put("needed_qty", item.neededQty)
          put("unit_code", item.unitCode)
          put("aisle_id", item.aisleId)
          put("attached_promo_id", item.attachedPromoId)
          put("buy_pack_qty", item.buyPackQty)
          put("buy_pack_unit_code", item.buyPackUnitCode)
          put("is_checked", if (item.isChecked) 1 else 0)
          put("updated_at", item.updatedAt)
          put("assigned_store_id", item.assignedStoreId)
          put("is_store_locked", if (item.isStoreLocked) 1 else 0)
          put("image_url", item.imageUrl)
        }
        db.insertWithOnConflict("shopping_items", null, cv, SQLiteDatabase.CONFLICT_NONE)
      }
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  fun loadRecipes(): List<Recipe> {
    val db = readableDatabase
    val ingredientsByRecipe = HashMap<String, MutableList<RecipeIngredient>>()

    db.rawQuery(
      "SELECT ${RecipeRows.INGREDIENT_SELECT.joinToString()} FROM recipe_ingredients ORDER BY id ASC",
      null
    ).use { c ->
      while (c.moveToNext()) {
        val row = c.rowMap()
        val recId = row["recipe_id"] as? String ?: continue
        ingredientsByRecipe.getOrPut(recId) { ArrayList() }.add(RecipeRows.ingredientFromRow(row))
      }
    }

    val list = ArrayList<Recipe>()
    db.rawQuery(
      "SELECT ${RecipeRows.RECIPE_SELECT.joinToString()} FROM recipes ORDER BY is_custom DESC, title_pl COLLATE NOCASE ASC",
      null
    ).use { c ->
      while (c.moveToNext()) {
        val row = c.rowMap()
        val id = row["id"] as? String ?: continue
        list.add(RecipeRows.recipeFromRow(row, ingredientsByRecipe[id] ?: emptyList()))
      }
    }
    return list
  }

  /** The current row as column name → String / Long / Double / null. */
  private fun Cursor.rowMap(): Map<String, Any?> {
    val out = HashMap<String, Any?>(columnCount * 2)
    for (i in 0 until columnCount) {
      out[getColumnName(i)] = when (getType(i)) {
        Cursor.FIELD_TYPE_NULL -> null
        Cursor.FIELD_TYPE_INTEGER -> getLong(i)
        Cursor.FIELD_TYPE_FLOAT -> getDouble(i)
        else -> getString(i)
      }
    }
    return out
  }

  private fun Map<String, Any?>.toContentValues(): ContentValues = ContentValues(size).also { cv ->
    for ((k, v) in this) {
      when (v) {
        null -> cv.putNull(k)
        is String -> cv.put(k, v)
        is Int -> cv.put(k, v)
        is Long -> cv.put(k, v)
        is Double -> cv.put(k, v)
        else -> cv.put(k, v.toString())
      }
    }
  }

  private fun insertRecipeInternal(db: SQLiteDatabase, recipe: Recipe) {
    db.insertWithOnConflict("recipes", null, RecipeRows.recipeColumns(recipe).toContentValues(), SQLiteDatabase.CONFLICT_REPLACE)
    db.delete("recipe_ingredients", "recipe_id = ?", arrayOf(recipe.id))
    for (ing in recipe.ingredients) {
      db.insert("recipe_ingredients", null, RecipeRows.ingredientColumns(recipe.id, ing).toContentValues())
    }
  }

  private fun insertRecipePreservingFavorite(db: SQLiteDatabase, recipe: Recipe) {
    var existingFav = recipe.isFavorite
    db.rawQuery("SELECT is_favorite FROM recipes WHERE id = ?", arrayOf(recipe.id)).use { c ->
      if (c.moveToFirst()) existingFav = c.getInt(0) != 0
    }
    insertRecipeInternal(db, recipe.copy(isFavorite = existingFav))
  }

  fun upsertRemoteRecipes(remoteRecipes: List<Recipe>) {
    if (remoteRecipes.isEmpty()) return
    val db = writableDatabase
    db.beginTransaction()
    try {
      for (r in remoteRecipes) {
        insertRecipePreservingFavorite(db, r)
      }
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  fun saveRecipe(recipe: Recipe) {
    val db = writableDatabase
    db.beginTransaction()
    try {
      insertRecipeInternal(db, recipe)
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  fun deleteRecipe(recipeId: String) {
    writableDatabase.delete("recipes", "id = ? AND is_custom = 1", arrayOf(recipeId))
  }

  fun setRecipeFavorite(recipeId: String, favorite: Boolean) {
    val cv = ContentValues().apply { put("is_favorite", if (favorite) 1 else 0) }
    writableDatabase.update("recipes", cv, "id = ?", arrayOf(recipeId))
  }

  fun loadPromos(): List<StorePromo> {
    val list = ArrayList<StorePromo>()
    readableDatabase.rawQuery(
      """
      SELECT id, store_id, ingredient_id, product_title_pl, product_title_uk,
             pack_qty, pack_unit_code, promo_price, regular_price, discount_percent, valid_label,
             mechanic_type, min_buy_qty, free_qty, second_discount_percent,
             promo_badge_pl, promo_badge_uk, loyalty_card, limit_label, box_key,
             leaflet_url, leaflet_page_no, price_kind, lowest_price_30, starts_at, ends_at,
             box_status, limit_packs, image_url, promo_badge_en, promo_badge_ru
      FROM store_promos
      ORDER BY discount_percent DESC
      """.trimIndent(),
      null
    ).use { c ->
      while (c.moveToNext()) {
        list.add(
          StorePromo(
            id = c.getString(0),
            storeId = c.getString(1),
            ingredientId = c.getString(2),
            productTitlePl = c.getString(3),
            productTitleUk = c.getString(4),
            packQty = c.getDouble(5),
            packUnitCode = c.getString(6),
            promoPrice = c.getDouble(7),
            regularPrice = c.getDouble(8),
            discountPercent = c.getInt(9),
            validLabel = c.getString(10),
            mechanicType = runCatching { PromoMechanicType.valueOf(c.getString(11).orEmpty()) }
              .getOrDefault(PromoMechanicType.SINGLE_DISCOUNT),
            minBuyQty = c.getInt(12).coerceAtLeast(1),
            freeQty = c.getInt(13),
            secondDiscountPercent = c.getInt(14),
            promoBadgePl = c.getString(15).orEmpty(),
            promoBadgeUk = c.getString(16).orEmpty(),
            loyaltyCard = c.getString(17).orEmpty(),
            limitLabel = c.getString(18).orEmpty(),
            boxKey = c.getString(19).orEmpty(),
            leafletUrl = c.getString(20).orEmpty(),
            leafletPageNo = c.getInt(21),
            priceKind = runCatching { PriceKind.valueOf(c.getString(22).orEmpty()) }.getOrDefault(PriceKind.PROMO),
            lowestPrice30 = c.getDouble(23),
            startsAt = c.getString(24).orEmpty(),
            endsAt = c.getString(25).orEmpty(),
            boxStatus = c.getString(26).orEmpty().let { name -> BoxReadingStatus.entries.firstOrNull { it.name == name } },
            limitPacks = c.getInt(27),
            imageUrl = c.getString(28).orEmpty(),
            promoBadgeEn = c.getString(29).orEmpty(),
            promoBadgeRu = c.getString(30).orEmpty()
          )
        )
      }
    }
    return list
  }

  private fun insertPromoInternal(db: SQLiteDatabase, promo: StorePromo) {
    val cv = ContentValues().apply {
      put("id", promo.id)
      put("store_id", promo.storeId)
      put("ingredient_id", promo.ingredientId)
      put("product_title_pl", promo.productTitlePl)
      put("product_title_uk", promo.productTitleUk)
      put("pack_qty", promo.packQty)
      put("pack_unit_code", promo.packUnitCode)
      put("promo_price", promo.promoPrice)
      put("regular_price", promo.regularPrice)
      put("discount_percent", promo.discountPercent)
      put("valid_label", promo.validLabel)
      put("image_url", promo.imageUrl)
      put("mechanic_type", promo.mechanicType.name)
      put("min_buy_qty", promo.minBuyQty)
      put("free_qty", promo.freeQty)
      put("second_discount_percent", promo.secondDiscountPercent)
      put("promo_badge_pl", promo.promoBadgePl)
      put("promo_badge_uk", promo.promoBadgeUk)
      put("promo_badge_en", promo.promoBadgeEn)
      put("promo_badge_ru", promo.promoBadgeRu)
      put("loyalty_card", promo.loyaltyCard)
      put("limit_label", promo.limitLabel)
      put("box_key", promo.boxKey)
      put("leaflet_url", promo.leafletUrl)
      put("leaflet_page_no", promo.leafletPageNo)
      put("price_kind", promo.priceKind.name)
      put("lowest_price_30", promo.lowestPrice30)
      put("starts_at", promo.startsAt)
      put("ends_at", promo.endsAt)
      put("box_status", promo.boxStatus?.name.orEmpty())
      put("limit_packs", promo.limitPacks)
    }
    db.insertWithOnConflict("store_promos", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
  }

  /** Stores one answer of the server; an empty one means there are no offers now. */
  fun replacePromos(promos: List<StorePromo>) {
    val db = writableDatabase
    db.beginTransaction()
    try {
      db.delete("store_promos", null, null)
      for (promo in promos) {
        insertPromoInternal(db, promo)
      }
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  fun loadStoreFeeds(): List<StoreFeed> = runCatching {
    json.decodeFromString(ListSerializer(StoreFeed.serializer()), getSetting(KEY_STORE_FEEDS, "[]"))
  }.getOrDefault(emptyList())

  fun saveStoreFeeds(stores: List<StoreFeed>) {
    setSetting(KEY_STORE_FEEDS, json.encodeToString(ListSerializer(StoreFeed.serializer()), stores))
  }

  fun loadHistory(): List<CookHistoryEntry> {
    val list = ArrayList<CookHistoryEntry>()
    readableDatabase.rawQuery(
      "SELECT id, recipe_id, title_pl, title_uk, emoji, servings, cooked_at, image_url FROM cook_history ORDER BY cooked_at DESC LIMIT 30",
      null
    ).use { c ->
      while (c.moveToNext()) {
        list.add(
          CookHistoryEntry(
            id = c.getString(0),
            recipeId = c.getString(1),
            titlePl = c.getString(2),
            titleUk = c.getString(3),
            emoji = c.getString(4),
            servings = c.getInt(5),
            cookedAt = c.getLong(6),
            imageUrl = c.getString(7).orEmpty()
          )
        )
      }
    }
    return list
  }

  fun insertHistory(entry: CookHistoryEntry) {
    val cv = ContentValues().apply {
      put("id", entry.id)
      put("recipe_id", entry.recipeId)
      put("title_pl", entry.titlePl)
      put("title_uk", entry.titleUk)
      put("emoji", entry.emoji)
      put("servings", entry.servings)
      put("cooked_at", entry.cookedAt)
      put("image_url", entry.imageUrl)
    }
    writableDatabase.insertWithOnConflict("cook_history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
  }

  /** Removes one history entry ("Cofnij" right after finishing a dish). */
  fun deleteHistory(id: String) {
    writableDatabase.delete("cook_history", "id = ?", arrayOf(id))
  }

  /** The cooking mode's active session (the single row, id = 1), or null. */
  fun loadCookingSession(): CookingSessionState? =
    readableDatabase.rawQuery(
      "SELECT recipe_id, servings, step_index, started_at, timers_json, updated_at FROM cooking_session WHERE id = 1",
      null
    ).use { c ->
      if (!c.moveToFirst()) return@use null
      CookingSessionState(
        recipeId = c.getString(0),
        servings = c.getInt(1),
        stepIndex = c.getInt(2),
        startedAt = c.getLong(3),
        timers = CookingTimers.decode(c.getString(4).orEmpty()),
        updatedAt = c.getLong(5)
      )
    }

  fun saveCookingSession(session: CookingSessionState) {
    val cv = ContentValues().apply {
      put("id", 1)
      put("recipe_id", session.recipeId)
      put("servings", session.servings)
      put("step_index", session.stepIndex)
      put("started_at", session.startedAt)
      put("timers_json", CookingTimers.encode(session.timers))
      put("updated_at", session.updatedAt)
    }
    writableDatabase.insertWithOnConflict("cooking_session", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
  }

  fun clearCookingSession() {
    writableDatabase.delete("cooking_session", "id = 1", null)
  }

  /** A dish's name in both languages (PL, UK) for the timer notifications, or null if it is gone. */
  fun loadRecipeTitle(recipeId: String): Pair<String, String>? =
    readableDatabase.rawQuery("SELECT title_pl, title_uk FROM recipes WHERE id = ?", arrayOf(recipeId)).use { c ->
      if (c.moveToFirst()) c.getString(0).orEmpty() to c.getString(1).orEmpty() else null
    }

  fun loadReceiptUserDictionary(): Map<String, LearnedReceiptMapping> {
    val map = LinkedHashMap<String, LearnedReceiptMapping>()
    readableDatabase.rawQuery(
      "SELECT raw_key, ingredient_id, name_pl, name_uk, unit_code, aisle_id FROM receipt_user_dictionary ORDER BY updated_at DESC",
      null
    ).use { c ->
      while (c.moveToNext()) {
        val key = c.getString(0)
        map[key] = LearnedReceiptMapping(
          rawKey = key,
          ingredientId = c.getStringOrNull(1),
          namePl = c.getString(2),
          nameUk = c.getString(3),
          unitCode = c.getString(4),
          aisleId = c.getString(5)
        )
      }
    }
    return map
  }

  fun saveReceiptUserMappings(mappings: List<LearnedReceiptMapping>) {
    if (mappings.isEmpty()) return
    val db = writableDatabase
    val now = System.currentTimeMillis()
    db.beginTransaction()
    try {
      for (m in mappings) {
        if (m.rawKey.isBlank()) continue
        val cv = ContentValues().apply {
          put("raw_key", m.rawKey)
          put("ingredient_id", m.ingredientId)
          put("name_pl", m.namePl)
          put("name_uk", m.nameUk)
          put("unit_code", m.unitCode)
          put("aisle_id", m.aisleId)
          put("updated_at", now)
        }
        db.insertWithOnConflict("receipt_user_dictionary", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
      }
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  private fun currentImageUrl(db: SQLiteDatabase, recipeId: String): String? =
    db.rawQuery("SELECT image_url FROM recipes WHERE id = ?", arrayOf(recipeId)).use { c ->
      if (c.moveToFirst()) c.getString(0) else null
    }

  /** Content-pack photo files the recipes point to; after a restore from a backup they are not there. */
  fun contentPhotoUrls(photoUrlPrefix: String): List<String> =
    readableDatabase.rawQuery(
      "SELECT DISTINCT image_url FROM recipes WHERE image_url LIKE ?",
      arrayOf("$photoUrlPrefix%")
    ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

  /**
   * Applies a signature-verified content pack in one transaction.
   * [photoUrls] maps pack photo paths to verified local `file://` URLs.
   * User-created recipes are never overwritten or removed by a pack.
   */
  fun applyContentPack(pack: ContentPack, photoUrls: Map<String, String>, photoUrlPrefix: String) {
    val db = writableDatabase
    db.beginTransaction()
    try {
      // Photos dropped from the pack: fall back to the built-in photo instead of a missing file.
      val live = photoUrls.values.toSet()
      val stale = ArrayList<String>()
      db.rawQuery("SELECT id, image_url FROM recipes WHERE image_url LIKE ?", arrayOf("$photoUrlPrefix%")).use { c ->
        while (c.moveToNext()) if (c.getString(1) !in live) stale.add(c.getString(0))
      }
      for (id in stale) {
        val fallback = builtins.byId(id)?.imageUrl.orEmpty()
        val cv = ContentValues().apply { put("image_url", fallback) }
        db.update("recipes", cv, "id = ?", arrayOf(id))
        db.update("cook_history", cv, "recipe_id = ?", arrayOf(id))
      }
      val customIds = HashSet<String>()
      db.rawQuery("SELECT id FROM recipes WHERE is_custom = 1", null).use { c ->
        while (c.moveToNext()) customIds.add(c.getString(0))
      }
      for (pr in pack.recipes) {
        if (pr.recipe.id in customIds) continue
        // A pack entry without a photo changes only the text: the dish keeps the photo it has.
        val imageUrl = photoUrls[pr.photo]
          ?: currentImageUrl(db, pr.recipe.id)?.takeIf { it.isNotBlank() }
          ?: builtins.byId(pr.recipe.id)?.imageUrl.orEmpty()
        insertRecipePreservingFavorite(db, pr.recipe.copy(isCustom = false, imageUrl = imageUrl))
      }
      for (o in pack.photoOverrides) {
        val url = photoUrls[o.photo] ?: continue
        val cv = ContentValues().apply { put("image_url", url) }
        db.update("recipes", cv, "id = ? AND is_custom = 0", arrayOf(o.recipeId))
        db.update("cook_history", cv, "recipe_id = ?", arrayOf(o.recipeId))
      }
      for (id in pack.removedRecipeIds) {
        db.delete("recipes", "id = ? AND is_custom = 0", arrayOf(id))
      }
      db.delete("community_ean_products", null, null)
      val stmt = db.compileStatement(
        "INSERT OR REPLACE INTO community_ean_products (ean, name, quantity, unit_code, ingredient_id, aisle_id) VALUES (?,?,?,?,?,?)"
      )
      for (b in pack.barcodes) {
        stmt.clearBindings()
        stmt.bindString(1, b.ean)
        stmt.bindString(2, b.name)
        stmt.bindDouble(3, b.quantity)
        stmt.bindString(4, b.unit)
        if (b.ingredientId.isBlank()) stmt.bindNull(5) else stmt.bindString(5, b.ingredientId)
        stmt.bindString(6, b.aisleId)
        stmt.executeInsert()
      }
      putSettingInternal(db, KEY_CONTENT_PACK_VERSION, pack.version.toString())
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  fun cacheCommunityEanProduct(p: EanProductResult) {
    val cv = ContentValues().apply {
      put("ean", p.ean)
      put("name", p.namePl)
      put("quantity", p.quantity)
      put("unit_code", p.unitCode)
      put("ingredient_id", p.ingredientId)
      put("aisle_id", p.aisleId)
    }
    writableDatabase.insertWithOnConflict("community_ean_products", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
  }

  fun findCommunityEanProduct(ean: String): EanProductResult? {
    readableDatabase.rawQuery(
      "SELECT ean, name, quantity, unit_code, ingredient_id, aisle_id FROM community_ean_products WHERE ean = ? LIMIT 1",
      arrayOf(ean)
    ).use { c ->
      if (!c.moveToFirst()) return null
      val name = c.getString(1)
      return EanProductResult(
        ean = c.getString(0),
        ingredientId = c.getStringOrNull(4),
        namePl = name,
        nameUk = name,
        brand = "",
        quantity = c.getDouble(2),
        unitCode = c.getString(3),
        aisleId = c.getString(5),
        fromOpenFoodFacts = false
      )
    }
  }

  fun findUserEanProduct(ean: String): EanProductResult? {
    readableDatabase.rawQuery(
      "SELECT ean, ingredient_id, name_pl, name_uk, quantity, unit_code, aisle_id FROM user_ean_products WHERE ean = ? LIMIT 1",
      arrayOf(ean)
    ).use { c ->
      if (c.moveToFirst()) {
        return EanProductResult(
          ean = c.getString(0),
          ingredientId = c.getStringOrNull(1),
          namePl = c.getString(2),
          nameUk = c.getString(3),
          brand = "",
          quantity = c.getDouble(4),
          unitCode = c.getString(5),
          aisleId = c.getString(6),
          fromOpenFoodFacts = false
        )
      }
    }
    return null
  }

  fun saveUserEanProduct(
    ean: String,
    ingredientId: String?,
    namePl: String,
    nameUk: String,
    quantity: Double,
    unitCode: String,
    aisleId: String
  ) {
    val cleanEan = ean.filter { it.isDigit() }
    if (cleanEan.length < 8) return
    val cv = ContentValues().apply {
      put("ean", cleanEan)
      put("ingredient_id", ingredientId)
      put("name_pl", namePl)
      put("name_uk", nameUk)
      put("quantity", quantity)
      put("unit_code", unitCode)
      put("aisle_id", aisleId)
      put("updated_at", System.currentTimeMillis())
    }
    writableDatabase.insertWithOnConflict("user_ean_products", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
  }

  // --------------------------------------------------------------- product photo cache

  /** Resolved photo URLs for [eans]; an entry with an empty value means "checked, has no photo". */
  fun getCachedProductImages(eans: List<String>): Map<String, String> {
    val clean = eans.filter { it.isNotBlank() }.distinct()
    if (clean.isEmpty()) return emptyMap()
    val placeholders = clean.joinToString(",") { "?" }
    val map = LinkedHashMap<String, String>()
    readableDatabase.rawQuery(
      "SELECT ean, image_url FROM cached_product_images WHERE ean IN ($placeholders)",
      clean.toTypedArray()
    ).use { c ->
      while (c.moveToNext()) map[c.getString(0)] = c.getString(1).orEmpty()
    }
    return map
  }

  fun cacheProductImage(ean: String, imageUrl: String) {
    if (ean.isBlank()) return
    cacheProductImages(mapOf(ean to imageUrl))
  }

  fun cacheProductImages(images: Map<String, String>) {
    if (images.isEmpty()) return
    val db = writableDatabase
    val now = System.currentTimeMillis()
    db.beginTransaction()
    try {
      for ((ean, url) in images) {
        if (ean.isBlank()) continue
        val cv = ContentValues().apply {
          put("ean", ean)
          put("image_url", url)
          put("updated_at", now)
        }
        db.insertWithOnConflict("cached_product_images", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
      }
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  // --------------------------------------------------------------- user's own products

  /** Products the user typed themselves, most used first, offered again in the catalog. */
  fun loadUserCustomProducts(): List<CatalogItemVariant> {
    val list = ArrayList<CatalogItemVariant>()
    readableDatabase.rawQuery(
      """
      SELECT id, name_pl, name_uk, unit_code, typical_qty, aisle_id, image_url
      FROM user_custom_products
      ORDER BY usage_count DESC, updated_at DESC
      """.trimIndent(),
      null
    ).use { c ->
      while (c.moveToNext()) {
        list.add(
          CatalogItemVariant(
            key = "custom-saved:${c.getString(0)}",
            sourceKind = CatalogSourceKind.USER_CUSTOM,
            ingredientId = null,
            namePl = c.getString(1),
            nameUk = c.getString(2),
            aisle = AisleCategory.fromId(c.getString(5)),
            packQty = c.getDouble(4),
            packUnit = UnitCode.fromAny(c.getString(3)),
            imageUrl = c.getString(6).orEmpty()
          )
        )
      }
    }
    return list
  }

  /** Saves a hand-typed product, bumping its usage counter when it is already known. */
  fun saveUserCustomProduct(
    id: String,
    namePl: String,
    nameUk: String,
    unitCode: String,
    typicalQty: Double,
    aisleId: String,
    imageUrl: String = ""
  ) {
    if (id.isBlank() || (namePl.isBlank() && nameUk.isBlank())) return
    val db = writableDatabase
    var usage = 1
    db.rawQuery("SELECT usage_count FROM user_custom_products WHERE id = ?", arrayOf(id)).use { c ->
      if (c.moveToFirst()) usage = c.getInt(0) + 1
    }
    val cv = ContentValues().apply {
      put("id", id)
      put("name_pl", namePl.ifBlank { nameUk })
      put("name_uk", nameUk.ifBlank { namePl })
      put("unit_code", unitCode)
      put("typical_qty", typicalQty)
      put("aisle_id", aisleId)
      put("image_url", imageUrl)
      put("usage_count", usage)
      put("updated_at", System.currentTimeMillis())
    }
    db.insertWithOnConflict("user_custom_products", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
  }

  fun deleteUserCustomProduct(id: String) {
    writableDatabase.delete("user_custom_products", "id = ?", arrayOf(id))
  }

  companion object {
    private const val DB_NAME = "spizarnia.db"
    private const val DB_VERSION = 15

    /** Added in v9 (recipe v2); each runs on its own so a column that already exists cannot stop the rest. */
    private val V9_COLUMNS = listOf(
      "ALTER TABLE recipes ADD COLUMN course_id TEXT NOT NULL DEFAULT ''",
      "ALTER TABLE recipes ADD COLUMN detail_json TEXT NOT NULL DEFAULT ''",
      "ALTER TABLE recipe_ingredients ADD COLUMN ing_key TEXT NOT NULL DEFAULT ''",
      "ALTER TABLE recipe_ingredients ADD COLUMN section TEXT NOT NULL DEFAULT ''",
      "ALTER TABLE recipe_ingredients ADD COLUMN optional INTEGER NOT NULL DEFAULT 0",
      "ALTER TABLE recipe_ingredients ADD COLUMN scaling TEXT NOT NULL DEFAULT 'linear'",
      "ALTER TABLE recipe_ingredients ADD COLUMN note_pl TEXT NOT NULL DEFAULT ''",
      "ALTER TABLE recipe_ingredients ADD COLUMN note_uk TEXT NOT NULL DEFAULT ''"
    )

    /** Added in v7; each runs on its own so a column that already exists cannot stop the rest. */
    private val V7_COLUMNS = listOf(
      "ALTER TABLE store_promos ADD COLUMN mechanic_type TEXT NOT NULL DEFAULT 'SINGLE_DISCOUNT'",
      "ALTER TABLE store_promos ADD COLUMN min_buy_qty INTEGER NOT NULL DEFAULT 1",
      "ALTER TABLE store_promos ADD COLUMN free_qty INTEGER NOT NULL DEFAULT 0",
      "ALTER TABLE store_promos ADD COLUMN second_discount_percent INTEGER NOT NULL DEFAULT 0",
      "ALTER TABLE store_promos ADD COLUMN promo_badge_pl TEXT NOT NULL DEFAULT ''",
      "ALTER TABLE store_promos ADD COLUMN promo_badge_uk TEXT NOT NULL DEFAULT ''",
      "ALTER TABLE store_promos ADD COLUMN loyalty_card TEXT NOT NULL DEFAULT ''",
      "ALTER TABLE store_promos ADD COLUMN limit_label TEXT NOT NULL DEFAULT ''",
      "ALTER TABLE shopping_items ADD COLUMN assigned_store_id TEXT",
      "ALTER TABLE shopping_items ADD COLUMN is_store_locked INTEGER NOT NULL DEFAULT 0",
      "ALTER TABLE shopping_items ADD COLUMN image_url TEXT NOT NULL DEFAULT ''",
      "ALTER TABLE pantry_items ADD COLUMN image_url TEXT NOT NULL DEFAULT ''"
    )

    /** Added in v12: the pantry reminder clock. */
    private val V12_COLUMNS = listOf(
      "ALTER TABLE pantry_items ADD COLUMN stocked_at INTEGER NOT NULL DEFAULT 0",
      "ALTER TABLE pantry_items ADD COLUMN remind_after INTEGER NOT NULL DEFAULT 0",
      "ALTER TABLE pantry_items ADD COLUMN snooze_count INTEGER NOT NULL DEFAULT 0"
    )

    /** Added in v15: EN/RU names on pantry & shopping rows and EN/RU promo badges. */
    private val V15_COLUMNS = listOf(
      "ALTER TABLE pantry_items ADD COLUMN name_en TEXT NOT NULL DEFAULT ''",
      "ALTER TABLE pantry_items ADD COLUMN name_ru TEXT NOT NULL DEFAULT ''",
      "ALTER TABLE shopping_items ADD COLUMN name_en TEXT NOT NULL DEFAULT ''",
      "ALTER TABLE shopping_items ADD COLUMN name_ru TEXT NOT NULL DEFAULT ''",
      "ALTER TABLE store_promos ADD COLUMN promo_badge_en TEXT NOT NULL DEFAULT ''",
      "ALTER TABLE store_promos ADD COLUMN promo_badge_ru TEXT NOT NULL DEFAULT ''"
    )

    /** Where the app read leaflets before version 13 and product pictures before 14; it takes nothing from there any more. */
    private const val RETIRED_LEAFLET_HOST = "blix.pl"
    private const val RETIRED_PRODUCT_PHOTO_HOST = "themealdb.com"

    fun isRetiredPhoto(url: String): Boolean = RETIRED_LEAFLET_HOST in url || RETIRED_PRODUCT_PHOTO_HOST in url

    /** Rows of the household lose a picture address from [host] and nothing else. */
    private fun forgetPhotosFrom(host: String): List<String> =
      listOf("pantry_items", "shopping_items", "user_custom_products")
        .map { "UPDATE $it SET image_url = '' WHERE image_url LIKE '%$host%'" }

    /** The offers cache. It is filled anew from the server, so nothing in it has to survive an upgrade. */
    internal val PROMOS_SCHEMA: List<String> = listOf(
      """
      CREATE TABLE store_promos (
        id TEXT PRIMARY KEY NOT NULL,
        store_id TEXT NOT NULL,
        ingredient_id TEXT NOT NULL,
        product_title_pl TEXT NOT NULL,
        product_title_uk TEXT NOT NULL,
        pack_qty REAL NOT NULL,
        pack_unit_code TEXT NOT NULL,
        promo_price REAL NOT NULL,
        regular_price REAL NOT NULL,
        discount_percent INTEGER NOT NULL,
        valid_label TEXT NOT NULL,
        image_url TEXT NOT NULL DEFAULT '',
        mechanic_type TEXT NOT NULL DEFAULT 'SINGLE_DISCOUNT',
        min_buy_qty INTEGER NOT NULL DEFAULT 1,
        free_qty INTEGER NOT NULL DEFAULT 0,
        second_discount_percent INTEGER NOT NULL DEFAULT 0,
        promo_badge_pl TEXT NOT NULL DEFAULT '',
        promo_badge_uk TEXT NOT NULL DEFAULT '',
        promo_badge_en TEXT NOT NULL DEFAULT '',
        promo_badge_ru TEXT NOT NULL DEFAULT '',
        loyalty_card TEXT NOT NULL DEFAULT '',
        limit_label TEXT NOT NULL DEFAULT '',
        box_key TEXT NOT NULL DEFAULT '',
        leaflet_url TEXT NOT NULL DEFAULT '',
        leaflet_page_no INTEGER NOT NULL DEFAULT 0,
        price_kind TEXT NOT NULL DEFAULT 'PROMO',
        lowest_price_30 REAL NOT NULL DEFAULT 0,
        starts_at TEXT NOT NULL DEFAULT '',
        ends_at TEXT NOT NULL DEFAULT '',
        box_status TEXT NOT NULL DEFAULT '',
        limit_packs INTEGER NOT NULL DEFAULT 0
      )
      """.trimIndent(),
      "CREATE INDEX idx_promos_store ON store_promos(store_id)",
      "CREATE INDEX idx_promos_ingredient ON store_promos(ingredient_id)"
    )

    /** v13: only caches are dropped; rows of the household keep everything but a retired picture address. */
    internal val V13_SQL: List<String> = listOf(
      "DROP TABLE IF EXISTS store_promos",
      "DROP TABLE IF EXISTS leaflet_readings"
    ) + forgetPhotosFrom(RETIRED_LEAFLET_HOST) + PROMOS_SCHEMA

    /** v14: the app has product pictures of its own. */
    internal val V14_SQL: List<String> = forgetPhotosFrom(RETIRED_PRODUCT_PHOTO_HOST)

    private const val KEY_STORE_FEEDS = "promo_store_feeds"

    const val KEY_SELECTED_STORE = "selected_store"
    const val KEY_LANGUAGE = "language"
    const val KEY_FAMILY_CODE = "family_code"
    const val KEY_API_BASE_URL = "api_base_url"
    const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    /** Keep the screen on while the cooking mode is open (default on). */
    const val KEY_KEEP_SCREEN_ON_COOKING = "keep_screen_on_cooking"
    /** "true" while the cooking mode is on screen, so a restart after process death reopens it. */
    const val KEY_COOKING_MODE_OPEN = "cooking_mode_open"
    /** "true" once the app explained and asked for POST_NOTIFICATIONS (asked once, never again by itself). */
    const val KEY_NOTIFICATIONS_ASKED = "cooking_notifications_asked"
    /** "true" once the "allow alarms and reminders" hint was dismissed or followed (once per install). */
    const val KEY_EXACT_ALARM_HINT_DONE = "cooking_exact_alarm_hint_done"

    @Volatile
    private var shared: SpizarniaDatabase? = null

    /**
     * The process-wide instance: the ViewModel, the timer receiver and the foreground service share
     * one helper, so two of them never open (and upgrade) the file at the same time.
     */
    fun shared(context: Context): SpizarniaDatabase =
      shared ?: synchronized(this) {
        shared ?: SpizarniaDatabase(context.applicationContext).also { shared = it }
      }
    const val KEY_REMINDERS_IN_APP = "reminders_in_app"
    const val KEY_HOUSEHOLD_SIZE = "household_size"
    const val KEY_REMINDERS_PUSH = "reminders_push"
    const val KEY_REMINDERS_HOUR = "reminders_hour"
    /** When the last pantry push was sent, and how many in a row went unanswered. */
    const val KEY_PUSH_LAST_AT = "reminders_push_last_at"
    const val KEY_PUSH_IGNORED = "reminders_push_ignored"
    const val KEY_PROMO_ALERTS_PUSH = "promo_alerts_push"
    const val KEY_PROMO_ALERTS_HOUR = "promo_alerts_hour"
    const val KEY_PROMO_ALERTS_STORES = "promo_alerts_stores"
    const val KEY_PROMO_ALERTS_LAST_AT = "promo_alerts_last_at"
    const val KEY_PROMO_ALERTS_SEEN_IDS = "promo_alerts_seen_ids"
    const val KEY_PROMO_ALERTS_SEEN_INIT = "promo_alerts_seen_init"
    const val KEY_ONBOARDING_DONE = "onboarding_done"
    const val KEY_LAST_PROMO_SYNC = "last_promo_sync"
    const val KEY_LAST_RECIPE_SYNC = "last_recipe_sync"
    const val KEY_CONTENT_PACK_VERSION = "content_pack_version"
    const val KEY_CONTENT_PACK_CHECKED_AT = "content_pack_checked_at"
    /** contentHash of the built-in recipe catalog last seeded into this database. */
    const val KEY_BUILTIN_CATALOG_HASH = "builtin_catalog_hash"
  }
}

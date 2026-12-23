package pl.spizarnia.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import pl.spizarnia.app.domain.LearnedReceiptMapping
import pl.spizarnia.app.model.*

class SpizarniaDatabase(context: Context) :
  SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

  private val json = Json { ignoreUnknownKeys = true }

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
        shared_with_family INTEGER NOT NULL DEFAULT 0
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
        unit_code TEXT NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX idx_rec_ing_recipe ON recipe_ingredients(recipe_id)")

    db.execSQL(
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
        loyalty_card TEXT NOT NULL DEFAULT '',
        limit_label TEXT NOT NULL DEFAULT ''
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX idx_promos_store ON store_promos(store_id)")
    db.execSQL("CREATE INDEX idx_promos_ingredient ON store_promos(ingredient_id)")

    db.execSQL(
      """
      CREATE TABLE shopping_items (
        id TEXT PRIMARY KEY NOT NULL,
        ingredient_id TEXT,
        name_pl TEXT NOT NULL,
        name_uk TEXT NOT NULL,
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
      runCatching { db.execSQL("ALTER TABLE store_promos ADD COLUMN image_url TEXT NOT NULL DEFAULT ''") }
      runCatching { db.execSQL("ALTER TABLE cook_history ADD COLUMN image_url TEXT NOT NULL DEFAULT ''") }
      putSettingInternal(db, KEY_ONBOARDING_DONE, "true")
    }
    if (oldVersion < 3) {
      createScannerTables(db)
      // Refresh all built-in recipes & cook_history with verified dish photos
      for (recipe in SeedCatalog.defaultRecipes) {
        insertRecipePreservingFavorite(db, recipe)
        val histCv = ContentValues().apply { put("image_url", recipe.imageUrl) }
        db.update("cook_history", histCv, "recipe_id = ?", arrayOf(recipe.id))
      }
      for (promo in SeedCatalog.defaultPromos) {
        insertPromoInternal(db, promo)
      }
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
      for (recipe in SeedCatalog.defaultRecipes) {
        insertRecipePreservingFavorite(db, recipe)
        val histCv = ContentValues().apply { put("image_url", recipe.imageUrl) }
        db.update("cook_history", histCv, "recipe_id = ?", arrayOf(recipe.id))
      }
    }
    if (oldVersion < 6) {
      // Recipes added to even out the cuisines; other built-in rows are left as they are.
      for (recipe in WorldRecipesExtra.recipes) {
        insertRecipePreservingFavorite(db, recipe)
      }
    }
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
      // Pantry "how long has it been lying here" clock; known items start counting from their last edit.
      for (sql in V9_COLUMNS) runCatching { db.execSQL(sql) }
      runCatching { db.execSQL("UPDATE pantry_items SET stocked_at = updated_at WHERE stocked_at = 0") }
      createUsageTable(db)
    }
    // Built-in recipes may have been re-seeded above: re-apply the signed content pack on next sync.
    putSettingInternal(db, KEY_CONTENT_PACK_VERSION, "0")
    putSettingInternal(db, KEY_CONTENT_PACK_CHECKED_AT, "0")
  }

  private fun seedInitialData(db: SQLiteDatabase) {
    putSettingInternal(db, KEY_SELECTED_STORE, "lidl")
    putSettingInternal(db, KEY_LANGUAGE, AppLanguage.UK.code)
    putSettingInternal(db, KEY_KEEP_SCREEN_ON, "true")
    putSettingInternal(db, KEY_ONBOARDING_DONE, "false")
    // No family code until the user creates or joins a family (codes are server-issued).
    putSettingInternal(db, KEY_FAMILY_CODE, "")

    for (recipe in SeedCatalog.defaultRecipes) {
      insertRecipeInternal(db, recipe)
    }
    for (promo in SeedCatalog.defaultPromos) {
      insertPromoInternal(db, promo)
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
             stocked_at, remind_after, snooze_count
      FROM pantry_items ORDER BY name_pl COLLATE NOCASE ASC
      """.trimIndent(),
      null
    ).use { c ->
      while (c.moveToNext()) {
        list.add(
          PantryItem(
            id = c.getString(0),
            ingredientId = c.getString(1),
            namePl = c.getString(2),
            nameUk = c.getString(3),
            quantity = c.getDouble(4),
            unitCode = c.getString(5),
            aisleId = c.getString(6),
            updatedAt = c.getLong(7),
            imageUrl = c.getString(8).orEmpty(),
            stockedAt = c.getLong(9),
            remindAfter = c.getLong(10),
            snoozeCount = c.getInt(11)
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
          put("quantity", item.quantity)
          put("unit_code", item.unitCode)
          put("aisle_id", item.aisleId)
          put("updated_at", item.updatedAt)
          put("image_url", item.imageUrl)
          put("stocked_at", item.stockedAt)
          put("remind_after", item.remindAfter)
          put("snooze_count", item.snoozeCount)
        }
        db.insert("pantry_items", null, cv)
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
             assigned_store_id, is_store_locked, image_url
      FROM shopping_items
      """.trimIndent(),
      null
    ).use { c ->
      while (c.moveToNext()) {
        list.add(
          ShoppingItem(
            id = c.getString(0),
            ingredientId = c.getString(1),
            namePl = c.getString(2),
            nameUk = c.getString(3),
            neededQty = c.getDouble(4),
            unitCode = c.getString(5),
            aisleId = c.getString(6),
            attachedPromoId = c.getString(7),
            buyPackQty = c.getDouble(8),
            buyPackUnitCode = c.getString(9),
            isChecked = c.getInt(10) != 0,
            updatedAt = c.getLong(11),
            assignedStoreId = c.getString(12),
            isStoreLocked = c.getInt(13) != 0,
            imageUrl = c.getString(14).orEmpty()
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
        db.insert("shopping_items", null, cv)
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
      "SELECT recipe_id, ingredient_id, name_pl, name_uk, quantity, unit_code FROM recipe_ingredients ORDER BY id ASC",
      null
    ).use { c ->
      while (c.moveToNext()) {
        val recId = c.getString(0)
        val ing = RecipeIngredient(
          ingredientId = c.getString(1),
          namePl = c.getString(2),
          nameUk = c.getString(3),
          quantity = c.getDouble(4),
          unitCode = c.getString(5)
        )
        ingredientsByRecipe.getOrPut(recId) { ArrayList() }.add(ing)
      }
    }

    val list = ArrayList<Recipe>()
    db.rawQuery(
      """
      SELECT id, title_pl, title_uk, category_id, time_minutes, base_servings,
             emoji, steps_pl_json, steps_uk_json, is_custom, is_favorite, image_url, cuisine_id,
             shared_with_family
      FROM recipes
      ORDER BY is_custom DESC, title_pl COLLATE NOCASE ASC
      """.trimIndent(),
      null
    ).use { c ->
      val strListSer = ListSerializer(String.serializer())
      while (c.moveToNext()) {
        val id = c.getString(0)
        val stepsPl = runCatching { json.decodeFromString(strListSer, c.getString(7)) }.getOrDefault(emptyList())
        val stepsUk = runCatching { json.decodeFromString(strListSer, c.getString(8)) }.getOrDefault(emptyList())
        list.add(
          Recipe(
            id = id,
            titlePl = c.getString(1),
            titleUk = c.getString(2),
            categoryId = c.getString(3),
            timeMinutes = c.getInt(4),
            baseServings = c.getInt(5),
            emoji = c.getString(6),
            ingredients = ingredientsByRecipe[id] ?: emptyList(),
            stepsPl = stepsPl,
            stepsUk = stepsUk,
            isCustom = c.getInt(9) != 0,
            isFavorite = c.getInt(10) != 0,
            imageUrl = c.getString(11).orEmpty(),
            cuisineId = c.getString(12).orEmpty().ifBlank { RecipeCuisine.HOME_CLASSIC.id },
            sharedWithFamily = c.getInt(13) != 0
          )
        )
      }
    }
    return list
  }

  private fun insertRecipeInternal(db: SQLiteDatabase, recipe: Recipe) {
    val strListSer = ListSerializer(String.serializer())
    val cv = ContentValues().apply {
      put("id", recipe.id)
      put("title_pl", recipe.titlePl)
      put("title_uk", recipe.titleUk)
      put("category_id", recipe.categoryId)
      put("time_minutes", recipe.timeMinutes)
      put("base_servings", recipe.baseServings)
      put("emoji", recipe.emoji)
      put("steps_pl_json", json.encodeToString(strListSer, recipe.stepsPl))
      put("steps_uk_json", json.encodeToString(strListSer, recipe.stepsUk))
      put("is_custom", if (recipe.isCustom) 1 else 0)
      put("is_favorite", if (recipe.isFavorite) 1 else 0)
      put("image_url", recipe.imageUrl)
      put("cuisine_id", recipe.cuisineId)
      put("shared_with_family", if (recipe.sharedWithFamily) 1 else 0)
    }
    db.insertWithOnConflict("recipes", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    db.delete("recipe_ingredients", "recipe_id = ?", arrayOf(recipe.id))

    for (ing in recipe.ingredients) {
      val ingCv = ContentValues().apply {
        put("recipe_id", recipe.id)
        put("ingredient_id", ing.ingredientId)
        put("name_pl", ing.namePl)
        put("name_uk", ing.nameUk)
        put("quantity", ing.quantity)
        put("unit_code", ing.unitCode)
      }
      db.insert("recipe_ingredients", null, ingCv)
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
             pack_qty, pack_unit_code, promo_price, regular_price, discount_percent, valid_label, image_url,
             mechanic_type, min_buy_qty, free_qty, second_discount_percent,
             promo_badge_pl, promo_badge_uk, loyalty_card, limit_label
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
            imageUrl = c.getString(11).orEmpty(),
            mechanicType = runCatching { PromoMechanicType.valueOf(c.getString(12).orEmpty()) }
              .getOrDefault(PromoMechanicType.SINGLE_DISCOUNT),
            minBuyQty = c.getInt(13).coerceAtLeast(1),
            freeQty = c.getInt(14),
            secondDiscountPercent = c.getInt(15),
            promoBadgePl = c.getString(16).orEmpty(),
            promoBadgeUk = c.getString(17).orEmpty(),
            loyaltyCard = c.getString(18).orEmpty(),
            limitLabel = c.getString(19).orEmpty()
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
      put("loyalty_card", promo.loyaltyCard)
      put("limit_label", promo.limitLabel)
    }
    db.insertWithOnConflict("store_promos", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
  }

  fun replacePromos(promos: List<StorePromo>) {
    if (promos.isEmpty()) return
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
          ingredientId = c.getString(1),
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
        val fallback = SeedCatalog.defaultRecipes.firstOrNull { it.id == id }?.imageUrl.orEmpty()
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
        val withPhoto = pr.recipe.copy(isCustom = false, imageUrl = photoUrls[pr.photo].orEmpty())
        insertRecipePreservingFavorite(db, withPhoto)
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
        ingredientId = c.getString(4),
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
          ingredientId = c.getString(1),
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
    private const val DB_VERSION = 9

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

    /** Added in v9: the pantry reminder clock. */
    private val V9_COLUMNS = listOf(
      "ALTER TABLE pantry_items ADD COLUMN stocked_at INTEGER NOT NULL DEFAULT 0",
      "ALTER TABLE pantry_items ADD COLUMN remind_after INTEGER NOT NULL DEFAULT 0",
      "ALTER TABLE pantry_items ADD COLUMN snooze_count INTEGER NOT NULL DEFAULT 0"
    )

    const val KEY_SELECTED_STORE = "selected_store"
    const val KEY_LANGUAGE = "language"
    const val KEY_FAMILY_CODE = "family_code"
    const val KEY_API_BASE_URL = "api_base_url"
    const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    const val KEY_REMINDERS_IN_APP = "reminders_in_app"
    const val KEY_HOUSEHOLD_SIZE = "household_size"
    const val KEY_REMINDERS_PUSH = "reminders_push"
    const val KEY_REMINDERS_HOUR = "reminders_hour"
    /** When the last pantry push was sent, and how many in a row went unanswered. */
    const val KEY_PUSH_LAST_AT = "reminders_push_last_at"
    const val KEY_PUSH_IGNORED = "reminders_push_ignored"
    const val KEY_ONBOARDING_DONE = "onboarding_done"
    const val KEY_LAST_PROMO_SYNC = "last_promo_sync"
    const val KEY_LAST_RECIPE_SYNC = "last_recipe_sync"
    const val KEY_CONTENT_PACK_VERSION = "content_pack_version"
    const val KEY_CONTENT_PACK_CHECKED_AT = "content_pack_checked_at"
  }
}

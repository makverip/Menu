package pl.spizarnia.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import pl.spizarnia.app.domain.PolishReceiptParser
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.model.AppLanguage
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
  val fromOpenFoodFacts: Boolean
) {
  val unit: UnitCode get() = UnitCode.fromAny(unitCode)
  val aisle: AisleCategory get() = AisleCategory.fromId(aisleId)
  fun displayName(lang: AppLanguage): String =
    if (lang == AppLanguage.PL) namePl.ifBlank { nameUk } else nameUk.ifBlank { namePl }
}

class OpenFoodFactsRepository(
  private val context: Context,
  private val appDb: SpizarniaDatabase
) {

  private val lock = Any()
  private var bundledDb: SQLiteDatabase? = null

  private fun ensureBundledDb(): SQLiteDatabase? = synchronized(lock) {
    bundledDb?.takeIf { it.isOpen }?.let { return it }
    val targetFile = File(context.filesDir, LOCAL_DB_FILENAME)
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
      ).also { bundledDb = it }
    }.getOrNull()
  }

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

    // 2. Bundled Open Food Facts Poland SQLite catalog (ODbL 1.0)
    val db = ensureBundledDb() ?: return null
    for (code in candidateCodes) {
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
            val ingIdDb = c.getString(5)
            val aisleIdDb = c.getString(6).orEmpty()

            val canonical = if (!ingIdDb.isNullOrBlank()) {
              SeedCatalog.ingredients.firstOrNull { it.id == ingIdDb }
            } else {
              PolishReceiptParser.matchProductToCatalog(namePlRaw, SeedCatalog.ingredients).canonical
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

            EanProductResult(
              ean = ean,
              ingredientId = canonical?.id ?: ingIdDb,
              namePl = namePlRaw,
              nameUk = finalNameUk,
              brand = brand,
              quantity = if (qty > 0.0) qty else (canonical?.typicalPackQty ?: 1.0),
              unitCode = unitCode.ifBlank { canonical?.defaultUnit?.id ?: UnitCode.PCS.id },
              aisleId = canonical?.aisle?.id ?: aisleIdDb.ifBlank { AisleCategory.PANTRY_SPICES.id },
              fromOpenFoodFacts = true
            )
          } else null
        }
      }.getOrNull()
      if (row != null) return row
    }

    return null
  }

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

  companion object {
    const val ASSET_DB_NAME = "off_poland_ean.db"
    private const val LOCAL_DB_FILENAME = "off_poland_ean_v2.db"

    const val ODBL_SOURCE_URL = "https://pl.openfoodfacts.org"
    const val ODBL_LICENSE_NAME = "Open Database License (ODbL 1.0)"

    fun normalizeBarcode(raw: String): String =
      raw.filter { it.isDigit() }.take(14)
  }
}

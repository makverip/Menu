package pl.spizarnia.app.compat

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await

/** The iPhone's stand-ins for Android and Java classes answer as the originals do (expected values come from the JVM). */
class AndroidCompatTest {

  private class Db(name: String, version: Int = 1, val upgraded: MutableList<String> = ArrayList()) :
    SQLiteOpenHelper(Context.app, name, null, version) {
    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)
    override fun onCreate(db: SQLiteDatabase) {
      db.execSQL("CREATE TABLE t (id TEXT PRIMARY KEY, n INTEGER, x REAL, s TEXT)")
      db.execSQL("CREATE TABLE child (t_id TEXT NOT NULL REFERENCES t(id) ON DELETE CASCADE)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
      upgraded += "$oldVersion->$newVersion"
      db.execSQL("ALTER TABLE t ADD COLUMN extra TEXT NOT NULL DEFAULT 'e'")
    }
  }

  private fun fresh(name: String): String = name.also { n ->
    for (end in listOf("", "-wal", "-shm")) File("/spizarnia/databases/$n$end").delete()
  }

  private fun SQLiteDatabase.count(sql: String = "SELECT COUNT(*) FROM t") = rawQuery(sql, null).use { it.moveToFirst(); it.getInt(0) }
  private fun row(id: String, n: Int? = 1) = ContentValues().apply { put("id", id); put("n", n); put("x", 1.5); putNull("s") }

  @Test
  fun databaseKeepsRowsAndTypes() {
    val db = Db(fresh("types.db")).writableDatabase
    assertTrue(db.insert("t", null, row("a", 7)) > 0)
    db.rawQuery("SELECT id, n, x, s FROM t WHERE id = ?", arrayOf("a")).use { c ->
      assertTrue(c.moveToFirst())
      assertEquals("a", c.getString(0))
      assertEquals(7, c.getInt(1))
      assertEquals("7", c.getString(1))
      assertEquals(1.5, c.getDouble(2))
      assertTrue(c.isNull(3))
      assertEquals(2, c.getColumnIndex("X"))
      assertFalse(c.moveToNext())
    }
    assertEquals(-1L, db.insert("t", null, row("a")), "a second row with the same key is refused, not thrown")
    assertFailsWith<SQLiteException> { db.insertWithOnConflict("t", null, row("a"), SQLiteDatabase.CONFLICT_NONE) }
    db.insertWithOnConflict("t", null, row("a", 8), SQLiteDatabase.CONFLICT_REPLACE)
    assertEquals(8, db.count("SELECT n FROM t"))
    assertEquals(1, db.update("t", ContentValues().apply { put("n", 9) }, "id = ?", arrayOf("a")))
    assertEquals(0, db.update("t", ContentValues().apply { put("n", 9) }, "id = ?", arrayOf("none")))
    assertEquals(1, db.delete("t", "id = ?", arrayOf("a")))
  }

  @Test
  fun databaseTransactions() {
    val db = Db(fresh("tx.db")).writableDatabase
    db.beginTransaction()
    db.insert("t", null, row("kept"))
    db.beginTransaction()
    db.insert("t", null, row("inner"))
    db.setTransactionSuccessful()
    db.endTransaction()
    db.setTransactionSuccessful()
    db.endTransaction()
    assertEquals(2, db.count())

    db.beginTransaction()
    db.insert("t", null, row("dropped"))
    db.endTransaction()
    assertEquals(2, db.count())

    db.beginTransaction()
    db.beginTransaction()
    db.insert("t", null, row("dropped too"))
    db.endTransaction()
    db.setTransactionSuccessful()
    db.endTransaction()
    assertEquals(2, db.count(), "an inner failure undoes the outer transaction")

    db.execSQL("INSERT INTO child VALUES ('kept')")
    db.delete("t", "id = ?", arrayOf("kept"))
    assertEquals(0, db.count("SELECT COUNT(*) FROM child"), "foreign keys work")
  }

  @Test
  fun databaseUpgradesOnce() {
    val name = fresh("up.db")
    Db(name).apply { writableDatabase.insert("t", null, row("old")); close() }
    val second = Db(name, version = 3)
    assertEquals("e", second.writableDatabase.rawQuery("SELECT extra FROM t", null).use { it.moveToFirst(); it.getString(0) })
    assertEquals(listOf("1->3"), second.upgraded)
    second.close()
    val third = Db(name, version = 3)
    assertEquals(1, third.writableDatabase.count())
    assertEquals(emptyList(), third.upgraded)
  }

  @Test
  fun databaseFromManyThreads() = runBlocking {
    val db = Db(fresh("threads.db")).writableDatabase
    (0 until 8).map { w ->
      async(Dispatchers.IO) {
        repeat(50) { i ->
          db.beginTransaction()
          try {
            db.insert("t", null, row("$w-$i"))
            db.setTransactionSuccessful()
          } finally {
            db.endTransaction()
          }
          db.count()
        }
      }
    }.awaitAll()
    assertEquals(400, db.count())
  }

  @Test
  fun filesKeepTheirPathAcrossUpdates() {
    val file = File(Context.app.filesDir, "photos/a.jpg")
    assertEquals("/spizarnia/files/photos/a.jpg", file.absolutePath)
    file.parentFile!!.mkdirs()
    file.writeText("zażółć")
    assertEquals("zażółć", File(file.absolutePath).readText())
    assertEquals(10L, file.length())
    val moved = File(Context.app.filesDir, "photos/b.jpg").apply { delete() }
    assertTrue(file.renameTo(moved))
    assertFalse(file.exists())
    assertEquals(listOf("b.jpg"), moved.parentFile!!.listFiles()!!.map { it.name })
    moved.outputStream().buffered().use { it.write(byteArrayOf(1, 2, 3)) }
    assertContentEquals(byteArrayOf(1, 2, 3), moved.readBytes())
    assertEquals("/a/c", File("/a/./b/../c").canonicalPath)
  }

  @Test
  fun numbersAsText() {
    assertEquals("1:02:03", String.format(Locale.ROOT, "%d:%02d:%02d", 1, 2, 3))
    assertEquals("12.50", "%.2f".format(Locale.ROOT, 12.5))
    assertEquals("12,50 zł", "%.2f zł".format(Locale.GERMANY, 12.5))
    assertEquals("0.13", "%.2f".format(Locale.ROOT, 0.125))
    assertEquals("1.01", "%.2f".format(Locale.ROOT, 1.005))
    assertEquals("10.00", "%.2f".format(Locale.ROOT, 9.999))
    assertEquals("-3.10", "%.2f".format(Locale.ROOT, -3.1))
    assertEquals("0.00", "%.2f".format(Locale.ROOT, 0.00001))
    assertEquals("1234567.9", "%.1f".format(Locale.ROOT, 1234567.89))
    assertEquals("3", "%.0f".format(Locale.ROOT, 2.5))
    assertEquals("0aff", "%02x%02x".format(10.toByte(), (-1).toByte()))
    assertEquals("5%", "%d%%".format(5))
  }

  @Test
  fun datesAndTimes() {
    assertEquals(20_446L, LocalDate.of(2025, 12, 24).toEpochDay())
    assertEquals(LocalDate.of(2028, 2, 29), LocalDate.of(2028, 3, 1).minusDays(1))
    assertEquals(365L, ChronoUnit.DAYS.between(LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1)))
    for (day in -200_000L..200_000L step 37) assertEquals(day, LocalDate.ofEpochDay(day).toEpochDay())
    val english = DateTimeFormatter.ofPattern("MMMM d, yyyy HH:mm", Locale.ENGLISH)
    assertEquals(LocalDateTime.of(2026, 7, 5, 23, 59), LocalDateTime.parse("July 5, 2026 23:59", english))
    assertEquals("July 5, 2026 23:59", LocalDateTime.of(2026, 7, 5, 23, 59).format(english))
    val sql = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    assertEquals("2026-07-05 03:04:05", LocalDateTime.parse("2026-07-05 03:04:05", sql).format(sql))
    assertFailsWith<java.time.format.DateTimeParseException> { LocalDateTime.parse("2026-02-30 00:00:00", sql) }
    assertFailsWith<java.time.format.DateTimeParseException> { LocalDateTime.parse("soon", sql) }
    assertEquals("05.07", LocalDate.of(2026, 7, 5).format(DateTimeFormatter.ofPattern("dd.MM")))
    LocalDateTime.now(ZoneId.of("Europe/Warsaw"))
  }

  @Test
  fun textForSearch() {
    assertEquals("zazołc", Normalizer.normalize("zażółć", Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), ""))
    assertEquals("ser+%C5%BC%C3%B3%C5%82ty%26", URLEncoder.encode("ser żółty&", "UTF-8"))
    assertEquals(listOf("Kefir", "кефір", "2"), Regex("[\\p{L}\\p{Nd}]+").findAll("Kefir / кефір, 2%").map { it.value }.toList())
    assertEquals(listOf("5"), Regex("(?<![\\d.])\\d(?![\\d.])").findAll("1.2 5 34").map { it.value }.toList())
  }

  @Test
  fun checksumsAndSignatures() {
    val sha = MessageDigest.getInstance("SHA-256").digest("abc".encodeToByteArray())
    assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha.joinToString("") { "%02x".format(it) })
    assertEquals(0xCBF43926L, CRC32().apply { update("123456789".encodeToByteArray()) }.value)

    // Made on the JVM: KeyPairGenerator("EC", secp256r1), SHA256withECDSA over "Spiżarnia".
    val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(JVM_PUBLIC_KEY)))
    fun check(text: String) = Signature.getInstance("SHA256withECDSA").run {
      initVerify(key)
      update(text.encodeToByteArray())
      verify(Base64.getDecoder().decode(JVM_SIGNATURE))
    }
    assertTrue(check("Spiżarnia"))
    assertFalse(check("spiżarnia"))
    assertEquals(JVM_PUBLIC_KEY, Base64.getEncoder().encodeToString(key.encoded))
  }

  @Test
  fun pictures() {
    val red = 0xFFFF0000.toInt()
    val blue = 0xFF0000FF.toInt()
    val pixels = IntArray(40 * 20) { if (it % 40 < 20) red else blue }
    val picture = Bitmap.createBitmap(pixels, 40, 20, Bitmap.Config.ARGB_8888)
    fun Bitmap.at(x: Int, y: Int) = IntArray(1).also { getPixels(it, 0, 1, x, y, 1, 1) }[0]
    assertEquals(red, picture.at(2, 2))
    assertEquals(blue, picture.at(38, 18))
    val turned = Bitmap.createBitmap(picture, 0, 0, 40, 20, Matrix().apply { postRotate(90f) }, true)
    assertEquals(20 to 40, turned.width to turned.height)
    assertEquals(red, turned.at(10, 5), "the left side goes to the top")
    assertEquals(blue, turned.at(10, 35))
    val part = Bitmap.createBitmap(picture, 20, 0, 20, 20)
    assertEquals(blue, part.at(0, 0))
    assertEquals(10 to 5, Bitmap.createScaledBitmap(picture, 10, 5, true).let { it.width to it.height })

    val jpeg = ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    assertNull(BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds))
    assertEquals(40 to 20, bounds.outWidth to bounds.outHeight)
    val half = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, BitmapFactory.Options().apply { inSampleSize = 2 })!!
    assertEquals(20 to 10, half.width to half.height)
    assertNull(BitmapFactory.decodeByteArray(ByteArray(300), 0, 300))
  }

  @Test
  fun locks() = runBlocking {
    val lock = Any()
    var n = 0
    (0 until 8).map { async(Dispatchers.Default) { repeat(2_000) { synchronized(lock) { synchronized(lock) { n++ } } } } }.awaitAll()
    assertEquals(16_000, n)
    val map = ConcurrentHashMap<Int, Int>()
    (0 until 4).map { w -> async(Dispatchers.Default) { repeat(500) { map[w * 1000 + it] = it; map.values.sum() } } }.awaitAll()
    assertEquals(2_000, map.size)
  }

  @Test
  fun textRecognitionAnswers() = runBlocking {
    val blank = Bitmap.createBitmap(IntArray(200 * 100) { -1 }, 200, 100, Bitmap.Config.ARGB_8888)
    val text = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(InputImage.fromBitmap(blank, 0)).await()
    assertEquals("", text.text)
  }

  private companion object {
    const val JVM_PUBLIC_KEY = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEUNWwh6H8iKb2YchPQikT+jIWLgVtwGw3HNyZkiV8rj2r7mOnxIYJSMwsZZMCrvZ2MNMDxpnsBHT0xfBMFDAxbg=="
    const val JVM_SIGNATURE = "MEUCIBvMfR37822gGjQ+50aD1V2Ly0EYbmlZE23tjFek7T/1AiEAgegDe83Yij517ZDxyhNg+DhUR83FfSxBlAHraBPXaBA="
  }
}

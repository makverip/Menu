package pl.spizarnia.app.data

import android.content.Context
import android.database.sqlite.SQLiteException
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Downloads the signed content pack, verifies it and applies it to the local database.
 *
 * Safety rules:
 *  - HTTPS only; pack.json is applied only if pack.json.sig verifies with PUBLIC_KEY_B64;
 *  - the pack version must be newer than the one already applied, and never older than the newest one
 *    this phone has seen, also after an app update or a restore has reset the applied one;
 *  - every photo must match the SHA-256 and size listed in the signed pack and decode as an image;
 *  - any failure leaves the current recipes untouched and the app keeps working offline.
 */
class ContentPackSync(
  private val context: Context,
  private val db: SpizarniaDatabase,
  private val packBaseUrls: List<String> = DEFAULT_PACK_URLS,
  private val publicKeyB64: String = PUBLIC_KEY_B64
) {

  sealed interface Result {
    data object Skipped : Result
    data object UpToDate : Result
    data object Unavailable : Result
    data class Applied(val version: Long, val recipes: Int, val photoChanges: Int, val barcodes: Int) : Result
  }

  private val photoDir get() = File(context.filesDir, "content_photos").apply { mkdirs() }

  suspend fun sync(force: Boolean = false): Result = try {
    fetchAndApply(force)
  } catch (_: SQLiteException) {
    Result.Unavailable // no room left on the phone: the recipes stay as they are
  } catch (_: IOException) {
    Result.Unavailable
  }

  private suspend fun fetchAndApply(force: Boolean): Result = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val lastCheck = db.getSetting(SpizarniaDatabase.KEY_CONTENT_PACK_CHECKED_AT, "0").toLongOrNull() ?: 0L
    // Restored from a backup, which leaves the photos out: fetch and apply the pack again.
    val photosMissing = db.contentPhotoUrls("file://${photoDir.absolutePath}")
      .any { !File(it.removePrefix("file://")).exists() }
    if (!force && !photosMissing && now - lastCheck < CHECK_INTERVAL_MS) return@withContext Result.Skipped
    val current =
      if (photosMissing) 0L else db.getSetting(SpizarniaDatabase.KEY_CONTENT_PACK_VERSION, "0").toLongOrNull() ?: 0L

    // Kept apart from the applied version, which starts from 0 again when the recipes have to be rebuilt.
    val newestSeen = maxOf(
      db.getSetting(KEY_NEWEST_VERSION, "0").toLongOrNull() ?: 0L,
      db.getSetting(SpizarniaDatabase.KEY_CONTENT_PACK_VERSION, "0").toLongOrNull() ?: 0L
    )

    for (base in packBaseUrls) {
      if (!base.startsWith("https://")) continue
      val packBytes = httpGetBytes("$base/pack.json", MAX_PACK_BYTES) ?: continue
      val signature = httpGetBytes("$base/pack.json.sig", 1024)?.toString(Charsets.UTF_8) ?: continue
      if (!PackSignature.verify(packBytes, signature, publicKeyB64)) continue
      val pack = ContentPackParser.parse(packBytes.toString(Charsets.UTF_8)) ?: continue
      if (pack.version < newestSeen) continue // a mirror left behind: the next one may have the current pack
      if (pack.version > newestSeen) db.setSetting(KEY_NEWEST_VERSION, pack.version.toString())
      db.setSetting(SpizarniaDatabase.KEY_CONTENT_PACK_CHECKED_AT, now.toString())
      if (pack.version <= current) return@withContext Result.UpToDate

      val localUrls = HashMap<String, String>()
      val referenced = (pack.recipes.map { it.photo } + pack.photoOverrides.map { it.photo }).filter { it.isNotEmpty() }.toSet()
      var photosOk = true
      for (path in referenced) {
        val meta = pack.photos[path]
        if (meta == null) {
          photosOk = false
          break
        }
        val file = File(photoDir, path.removePrefix("photos/"))
        if (!(file.exists() && sha256(file.readBytes()) == meta.sha256)) {
          val bytes = httpGetBytes("$base/$path", meta.size.toInt())
          if (bytes == null || bytes.size.toLong() != meta.size || sha256(bytes) != meta.sha256 || !isImage(bytes)) {
            photosOk = false
            break
          }
          val tmp = File(photoDir, "${file.name}.tmp")
          try {
            tmp.writeBytes(bytes)
          } catch (e: IOException) {
            tmp.delete()
            throw e
          }
          if (!tmp.renameTo(file)) {
            tmp.delete()
            photosOk = false
            break
          }
        }
        localUrls[path] = "file://${file.absolutePath}"
      }
      if (!photosOk) continue

      db.applyContentPack(pack, localUrls, "file://${photoDir.absolutePath}")
      writeCredits(pack, localUrls)
      photoDir.listFiles()?.forEach { f -> if ("file://${f.absolutePath}" !in localUrls.values) f.delete() }
      return@withContext Result.Applied(pack.version, pack.recipes.size, pack.photoOverrides.size, pack.barcodes.size)
    }
    Result.Unavailable
  }

  private fun writeCredits(pack: ContentPack, localUrls: Map<String, String>) {
    val credits = JSONObject()
    for (r in pack.recipes) localUrls[r.photo]?.let { if (r.photoCredit.isNotBlank()) credits.put(it, r.photoCredit) }
    for (o in pack.photoOverrides) localUrls[o.photo]?.let { if (o.photoCredit.isNotBlank()) credits.put(it, o.photoCredit) }
    File(context.filesDir, CREDITS_FILE).writeText(credits.toString(), Charsets.UTF_8)
  }

  private fun isImage(bytes: ByteArray): Boolean {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    return o.outWidth in 16..6000 && o.outHeight in 16..6000
  }

  private fun httpGetBytes(url: String, maxBytes: Int): ByteArray? {
    val conn = runCatching { URL(url).openConnection() as HttpURLConnection }.getOrNull() ?: return null
    return try {
      conn.connectTimeout = 6000
      conn.readTimeout = 10000
      conn.instanceFollowRedirects = true
      conn.setRequestProperty("User-Agent", "Spizarnia-Android/1.0")
      if (conn.responseCode != 200) return null
      if (conn.contentLengthLong > maxBytes) return null
      val out = ByteArrayOutputStream()
      val buf = ByteArray(16 * 1024)
      conn.inputStream.use { input ->
        while (true) {
          val n = input.read(buf)
          if (n < 0) break
          out.write(buf, 0, n)
          if (out.size() > maxBytes) return null
        }
      }
      out.toByteArray()
    } catch (_: Exception) {
      null
    } finally {
      conn.disconnect()
    }
  }

  companion object {
    /** Public half of the key that signs content packs (content/signing-public-key.txt). */
    const val PUBLIC_KEY_B64 =
      "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEuuIv6QHZ4WINxYqfn6+cGlrswaFneefeBjBR+jCOqDt5omcaLxkc9jsdgK4XP/hXwJZiIeVL56tWXKFIy4vOyQ=="

    /**
     * Mirrors of the same signed pack; any of them may be down or even compromised. Vercel first:
     * GitHub Pages stops once the repository is private.
     */
    val DEFAULT_PACK_URLS = listOf(
      "${LiveCatalogSync.BAKED_SERVER_URL}/content",
      "https://makverip.github.io/Menu"
    )

    const val CREDITS_FILE = "content_credits.json"
    private const val KEY_NEWEST_VERSION = "content_pack_newest_seen"
    private const val MAX_PACK_BYTES = 16 * 1024 * 1024
    private const val CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000

    fun sha256(bytes: ByteArray): String =
      MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
  }
}

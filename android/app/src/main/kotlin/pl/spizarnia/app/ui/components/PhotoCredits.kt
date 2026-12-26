package pl.spizarnia.app.ui.components

import android.content.Context
import org.json.JSONArray
import pl.spizarnia.app.data.ContentPackSync

/**
 * Captions for recipe photos. Source of truth for the bundled ones: assets/recipes/CREDITS.json.
 * A photo generated for the app (`"source": "generated"`, tools/recipe-photos) is captioned as such; one from
 * Wikimedia Commons names its author and licence, because CC BY(-SA) requires visible attribution in the app.
 */
object PhotoCredits {
  @Volatile private var cache: Map<String, String>? = null

  @Volatile private var packCache: Map<String, String>? = null

  /**
   * Returns "© Author · CC BY-SA 4.0 · Wikimedia Commons" for a bundled or content-pack photo,
   * [generatedLabel] for a bundled photo generated for the app, or null.
   */
  fun captionFor(context: Context, imageUrl: String?, generatedLabel: String): String? {
    if (imageUrl == null) return null
    if (imageUrl.startsWith("file://")) return loadPack(context)[imageUrl]
    if (!imageUrl.startsWith(ASSET_PREFIX)) return null
    val caption = load(context)[imageUrl.removePrefix(ASSET_PREFIX)] ?: return null
    return if (caption == GENERATED) generatedLabel else caption
  }

  /** Called after a new signed content pack was applied. */
  fun invalidate() {
    packCache = null
  }

  private fun loadPack(context: Context): Map<String, String> {
    packCache?.let { return it }
    val parsed = runCatching {
      val o = org.json.JSONObject(java.io.File(context.filesDir, ContentPackSync.CREDITS_FILE).readText(Charsets.UTF_8))
      o.keys().asSequence().associateWith { o.getString(it) }
    }.getOrDefault(emptyMap())
    packCache = parsed
    return parsed
  }

  private fun load(context: Context): Map<String, String> {
    cache?.let { return it }
    val parsed = runCatching {
      val json = context.assets.open("recipes/CREDITS.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
      val arr = JSONArray(json)
      buildMap {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          if (o.optString("source") == "generated") {
            put(o.getString("asset"), GENERATED)
            continue
          }
          val author = o.optString("author").trim()
          val license = o.optString("license").trim()
          val parts = listOfNotNull(
            author.takeIf { it.isNotEmpty() }?.let { "© $it" },
            license.takeIf { it.isNotEmpty() },
            "Wikimedia Commons"
          )
          put(o.getString("asset"), parts.joinToString(" · "))
        }
      }
    }.getOrDefault(emptyMap())
    cache = parsed
    return parsed
  }

  private const val ASSET_PREFIX = "asset:///"
  private const val GENERATED = "\u0000generated"
}

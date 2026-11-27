package pl.spizarnia.app.ui.components

import android.content.Context
import org.json.JSONArray

/**
 * Author + licence captions for bundled recipe photos (Wikimedia Commons, CC BY / CC BY-SA / CC0).
 * Source of truth: assets/recipes/CREDITS.json. CC BY(-SA) requires visible attribution in the app.
 */
object PhotoCredits {
  @Volatile private var cache: Map<String, String>? = null

  /** Returns "© Author · CC BY-SA 4.0 · Wikimedia Commons" for an `asset:///recipes/...` URL, or null. */
  fun captionFor(context: Context, imageUrl: String?): String? {
    if (imageUrl == null || !imageUrl.startsWith(ASSET_PREFIX)) return null
    return load(context)[imageUrl.removePrefix(ASSET_PREFIX)]
  }

  private fun load(context: Context): Map<String, String> {
    cache?.let { return it }
    val parsed = runCatching {
      val json = context.assets.open("recipes/CREDITS.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
      val arr = JSONArray(json)
      buildMap {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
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
}

package pl.spizarnia.app.data

import android.content.Context
import android.util.Log
import java.security.MessageDigest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import pl.spizarnia.app.model.Recipe

/**
 * The built-in recipes, bundled as `assets/recipes/catalog.json` by `tools/content/build-catalog.mjs`
 * from `content/catalog/<id>.json` (the single source of truth).
 *
 * [contentHash] is the bundler's SHA-256 of the recipes array; the database re-seeds its built-in
 * recipes whenever it differs from the hash it stored last time (see [needsReseed]).
 */
data class BuiltinRecipes(
  val contentHash: String,
  val recipes: List<Recipe>,
  /** Entries that could not be used, with the reason (for the log; never shown to the user). */
  val skipped: List<String> = emptyList()
) {
  private val byId: Map<String, Recipe> by lazy { recipes.associateBy { it.id } }
  fun byId(id: String): Recipe? = byId[id]
}

object BuiltinRecipeCatalog {
  const val ASSET_PATH = "recipes/catalog.json"
  private const val TAG = "BuiltinRecipeCatalog"
  private const val SUPPORTED_FORMAT = 1

  /** Later catalog versions add fields; an older app must keep reading the ones it knows. */
  private val json = Json { ignoreUnknownKeys = true }

  @Volatile private var cached: BuiltinRecipes? = null

  /** Loads (once per process) the bundled catalog; an unreadable asset yields an empty catalog. */
  fun load(context: Context): BuiltinRecipes {
    cached?.let { return it }
    synchronized(this) {
      cached?.let { return it }
      val loaded = runCatching {
        context.assets.open(ASSET_PATH).bufferedReader(Charsets.UTF_8).use { parse(it.readText()) }
      }.getOrElse { e ->
        Log.e(TAG, "Cannot read $ASSET_PATH", e)
        BuiltinRecipes(contentHash = "", recipes = emptyList())
      }
      for (reason in loaded.skipped) Log.w(TAG, "Skipped built-in recipe: $reason")
      val complete = withEverydayRecipes(loaded)
      cached = complete
      return complete
    }
  }

  /**
   * The catalog plus [EverydayHomeRecipes] (plain-text recipes kept in code). The hash carries their
   * revision, so a database seeded without them is seeded again. An unreadable catalog stays empty.
   */
  fun withEverydayRecipes(catalog: BuiltinRecipes): BuiltinRecipes {
    if (catalog.recipes.isEmpty()) return catalog
    val ids = catalog.recipes.mapTo(HashSet()) { it.id }
    val titles = catalog.recipes.mapTo(HashSet()) { it.titlePl.lowercase() }
    return catalog.copy(
      contentHash = "${catalog.contentHash}+everyday${EverydayHomeRecipes.REVISION}",
      recipes = catalog.recipes +
        EverydayHomeRecipes.all.filterNot { it.id in ids || it.titlePl.lowercase() in titles }
    )
  }

  /**
   * Parses the asset text. Each recipe is decoded on its own, so one broken entry is dropped
   * (and reported in [BuiltinRecipes.skipped]) instead of losing the whole catalog.
   */
  fun parse(text: String): BuiltinRecipes {
    val root = json.parseToJsonElement(text.removePrefix("\uFEFF")) as? JsonObject
      ?: return BuiltinRecipes("", emptyList(), listOf("catalog is not a JSON object"))
    val format = (root["format"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
    if (format != SUPPORTED_FORMAT) {
      return BuiltinRecipes("", emptyList(), listOf("unsupported catalog format $format"))
    }
    val hash = (root["contentHash"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    val entries = root["recipes"] as? JsonArray ?: JsonArray(emptyList())
    val recipes = ArrayList<Recipe>(entries.size)
    val skipped = ArrayList<String>()
    val ids = HashSet<String>()
    entries.forEachIndexed { i, el ->
      val recipe = runCatching {
        val o = el as JsonObject
        // v1 fields decode strictly; v2 fields are read leniently, so a broken one is dropped, not the recipe.
        val v1 = json.decodeFromJsonElement(Recipe.serializer(), RecipeV2Parser.stripV2(o))
        val ingredientObjects = (o["ingredients"] as? JsonArray).orEmpty().map { it as? JsonObject ?: JsonObject(emptyMap()) }
        RecipeV2Parser.apply(v1, o, ingredientObjects) { it.startsWith("asset:///recipes/") }
      }.getOrElse { e ->
        skipped.add("#$i: ${e.message?.take(200)}")
        return@forEachIndexed
      }
      val problem = problemOf(recipe)
      when {
        problem != null -> skipped.add("${recipe.id.ifBlank { "#$i" }}: $problem")
        !ids.add(recipe.id) -> skipped.add("${recipe.id}: duplicate id")
        // Built-ins are never the user's own recipes, whatever the file says.
        else -> recipes.add(recipe.copy(isCustom = false, sharedWithFamily = false))
      }
    }
    return BuiltinRecipes(hash, recipes, skipped)
  }

  private fun problemOf(r: Recipe): String? = when {
    r.id.isBlank() -> "blank id"
    r.titlePl.isBlank() && r.titleUk.isBlank() -> "no title"
    r.ingredients.isEmpty() -> "no ingredients"
    r.stepsPl.isEmpty() && r.stepsUk.isEmpty() -> "no steps"
    r.baseServings < 1 -> "baseServings < 1"
    r.ingredients.any { it.quantity.isNaN() || it.quantity <= 0.0 } -> "non-positive quantity"
    else -> null
  }

  /** SHA-256 hex of the compact JSON of a recipes array, as the bundler computes it. */
  fun hashOf(recipesJson: JsonArray): String =
    MessageDigest.getInstance("SHA-256")
      .digest(recipesJson.toString().toByteArray(Charsets.UTF_8))
      .joinToString("") { "%02x".format(it) }

  /**
   * Whether the database must re-seed its built-in recipes: the bundled catalog changed since the
   * last seed (or was never seeded under this scheme). An empty or unreadable catalog never
   * triggers a re-seed, so a broken asset cannot wipe recipe content.
   */
  fun needsReseed(storedHash: String, catalog: BuiltinRecipes): Boolean =
    catalog.recipes.isNotEmpty() && catalog.contentHash.isNotBlank() && storedHash != catalog.contentHash
}

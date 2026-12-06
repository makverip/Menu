package pl.spizarnia.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * A custom recipe this phone offered for everyone, and what the moderator decided.
 * No account is involved: the phone remembers the id the server gave the submission and asks
 * for its status. [status] is "pending", "accepted" (a pull request was opened) or "rejected".
 */
@Serializable
data class RecipeSubmission(
  val recipeId: String,
  val suggestionId: String,
  val status: String = STATUS_PENDING,
  /** The id the recipe gets in the content pack once accepted. */
  val packRecipeId: String? = null,
  val sentAt: Long = 0L
) {
  companion object {
    const val STATUS_PENDING = "pending"
    const val STATUS_ACCEPTED = "accepted"
    const val STATUS_REJECTED = "rejected"
  }
}

/** Kept in app settings; one entry per custom recipe (a new offer replaces a declined one). */
class RecipeSubmissionStore(private val db: SpizarniaDatabase) {
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }
  private val serializer = ListSerializer(RecipeSubmission.serializer())

  fun load(): List<RecipeSubmission> {
    val raw = db.getSetting(KEY, "")
    if (raw.isBlank()) return emptyList()
    return runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyList())
  }

  fun save(items: List<RecipeSubmission>) {
    db.setSetting(KEY, json.encodeToString(serializer, items.takeLast(MAX_KEPT)))
  }

  private companion object {
    const val KEY = "recipe_submissions"
    const val MAX_KEPT = 100
  }
}

package pl.spizarnia.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.UsageObservation

/**
 * Remembers, per family document, the server copy this phone last merged or saved and its
 * revision: the "base" of [FamilyMerge]. Without it a phone cannot tell "deleted here" from "added
 * on another phone". Kept in app settings and tied to the family code, so joining another family
 * starts clean.
 */
class FamilySyncStore(private val db: SpizarniaDatabase) {

  data class Base<T>(val rev: Long, val doc: T)

  @Serializable
  private data class StoredMain(
    val code: String,
    val rev: Long,
    val pantry: List<PantryItem> = emptyList(),
    val shoppingList: List<ShoppingItem> = emptyList(),
    val usage: List<UsageObservation> = emptyList()
  )

  @Serializable
  private data class StoredRecipes(
    val code: String,
    val rev: Long,
    val recipes: List<Recipe> = emptyList()
  )

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  fun loadMain(code: String): Base<FamilyMainDoc>? {
    val stored = decode(KEY_MAIN) { json.decodeFromString(StoredMain.serializer(), it) } ?: return null
    if (stored.code != code) return null
    return Base(stored.rev, FamilyMainDoc(stored.pantry, stored.shoppingList, stored.usage))
  }

  fun saveMain(code: String, rev: Long, doc: FamilyMainDoc) {
    db.setSetting(
      KEY_MAIN,
      json.encodeToString(StoredMain.serializer(), StoredMain(code, rev, doc.pantry, doc.shoppingList, doc.usage))
    )
  }

  fun loadRecipes(code: String): Base<List<Recipe>>? {
    val stored = decode(KEY_RECIPES) { json.decodeFromString(StoredRecipes.serializer(), it) } ?: return null
    if (stored.code != code) return null
    return Base(stored.rev, stored.recipes)
  }

  fun saveRecipes(code: String, rev: Long, recipes: List<Recipe>) {
    db.setSetting(KEY_RECIPES, json.encodeToString(StoredRecipes.serializer(), StoredRecipes(code, rev, recipes)))
  }

  fun clear() {
    db.setSetting(KEY_MAIN, "")
    db.setSetting(KEY_RECIPES, "")
  }

  private fun <T> decode(key: String, parse: (String) -> T): T? {
    val raw = db.getSetting(key, "")
    if (raw.isBlank()) return null
    return runCatching { parse(raw) }.getOrNull()
  }

  private companion object {
    const val KEY_MAIN = "family_sync_main"
    const val KEY_RECIPES = "family_sync_recipes"
  }
}

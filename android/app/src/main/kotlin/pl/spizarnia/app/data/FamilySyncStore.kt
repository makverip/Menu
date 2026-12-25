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
 *
 * The newest base is also held in memory. When the phone has no room left and the database refuses
 * it, the merged lists live on in memory only, and so must the base they were merged with.
 */
class FamilySyncStore(private val db: SpizarniaDatabase) {

  data class Base<T>(val rev: Long, val doc: T)

  @Serializable
  private data class StoredMain(
    val code: String,
    val rev: Long,
    val pantry: List<PantryItem> = emptyList(),
    val shoppingList: List<ShoppingItem> = emptyList(),
    val usage: List<UsageObservation> = emptyList(),
    /** An upload that got no answer yet. */
    val sent: StoredLists? = null
  )

  @Serializable
  private data class StoredLists(
    val pantry: List<PantryItem> = emptyList(),
    val shoppingList: List<ShoppingItem> = emptyList(),
    val usage: List<UsageObservation> = emptyList()
  )

  @Serializable
  private data class StoredRecipes(
    val code: String,
    val rev: Long,
    val recipes: List<Recipe> = emptyList(),
    val sent: List<Recipe>? = null
  )

  /** Tells one family from another without writing its code here a second time. */
  private fun tag(code: String): String = ContentPackSync.sha256(code.toByteArray()).take(8)

  private var isMemoryOnly = false

  /** Runs [save] without writing: for a base whose lists the database has just refused. */
  fun inMemoryOnly(save: () -> Unit) {
    isMemoryOnly = true
    try {
      save()
    } finally {
      isMemoryOnly = false
    }
  }

  private fun put(key: String, value: String) {
    if (!isMemoryOnly) db.setSetting(key, value)
  }

  private var main: StoredMain? = null
  private var recipes: StoredRecipes? = null

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  fun loadMain(code: String): Base<FamilyMainDoc>? {
    val stored = storedMain(code) ?: return null
    return Base(stored.rev, FamilyMainDoc(stored.pantry, stored.shoppingList, stored.usage))
  }

  fun saveMain(code: String, rev: Long, doc: FamilyMainDoc) {
    write(StoredMain(tag(code), rev, doc.pantry, doc.shoppingList, doc.usage))
  }

  /** Remembers what is about to be sent, until the server's answer moves the base on. */
  fun saveSentMain(code: String, doc: FamilyMainDoc) {
    val stored = storedMain(code) ?: return
    write(stored.copy(sent = StoredLists(doc.pantry, doc.shoppingList, doc.usage)))
  }

  fun loadSentMain(code: String): FamilyMainDoc? =
    storedMain(code)?.sent?.let { FamilyMainDoc(it.pantry, it.shoppingList, it.usage) }

  private fun storedMain(code: String): StoredMain? {
    val stored = main ?: decode(KEY_MAIN) { json.decodeFromString(StoredMain.serializer(), it) }?.also { main = it }
    return stored?.takeIf { it.code == tag(code) || it.code == code }
  }

  private fun write(stored: StoredMain) {
    main = stored
    put(KEY_MAIN, json.encodeToString(StoredMain.serializer(), stored))
  }

  fun loadRecipes(code: String): Base<List<Recipe>>? {
    val stored = storedRecipes(code) ?: return null
    return Base(stored.rev, stored.recipes)
  }

  fun saveRecipes(code: String, rev: Long, recipes: List<Recipe>) {
    write(StoredRecipes(tag(code), rev, recipes))
  }

  fun saveSentRecipes(code: String, recipes: List<Recipe>) {
    val stored = storedRecipes(code) ?: return
    write(stored.copy(sent = recipes))
  }

  fun loadSentRecipes(code: String): List<Recipe>? = storedRecipes(code)?.sent

  private fun storedRecipes(code: String): StoredRecipes? {
    val stored = recipes ?: decode(KEY_RECIPES) { json.decodeFromString(StoredRecipes.serializer(), it) }?.also { recipes = it }
    return stored?.takeIf { it.code == tag(code) || it.code == code }
  }

  private fun write(stored: StoredRecipes) {
    recipes = stored
    put(KEY_RECIPES, json.encodeToString(StoredRecipes.serializer(), stored))
  }

  fun clear() {
    main = null
    recipes = null
    put(KEY_MAIN, "")
    put(KEY_RECIPES, "")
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

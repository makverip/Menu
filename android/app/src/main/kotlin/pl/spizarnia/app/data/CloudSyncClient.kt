package pl.spizarnia.app.data

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.StorePromo
import pl.spizarnia.app.model.UsageObservation

@Serializable
data class CloudFamilyPayload(
  val pantry: List<PantryItem> = emptyList(),
  val shoppingList: List<ShoppingItem> = emptyList(),
  val customRecipes: List<Recipe> = emptyList(),
  val updatedAt: String? = null
)

@Serializable
private data class CloudFamilyCreateRequest(
  val state: CloudFamilyPayload
)

@Serializable
private data class CloudFamilyCreateResponse(
  val code: String,
  val rev: Long = 0
)

/** A new family's code and the revision its initial state was saved at. */
data class CreatedFamily(val code: String, val rev: Long)

/** The family's shared pantry and shopping list (the server's "main" document). */
data class FamilyMainDoc(
  val pantry: List<PantryItem> = emptyList(),
  val shoppingList: List<ShoppingItem> = emptyList(),
  /** How fast this family uses products up; shared so every phone learns from every answer. */
  val usage: List<UsageObservation> = emptyList()
)

/** What the server holds now. A null document did not change since the revisions the phone sent. */
data class FamilyRemote(
  val mainRev: Long,
  val main: FamilyMainDoc?,
  val recipesRev: Long,
  val recipes: List<Recipe>?
)

sealed interface FamilyPutOutcome<out T> {
  data class Saved(val rev: Long) : FamilyPutOutcome<Nothing>

  /** Another phone saved first; [current] is the server's copy at [rev] to merge with. */
  data class Conflict<T>(val rev: Long, val current: T) : FamilyPutOutcome<T>
}

/** The family code is unknown to the server (never created, or malformed). */
class FamilyNotFoundException : Exception("Family not found")

class FamilySyncHttpException(val status: Int) : Exception("HTTP $status")

@Serializable
data class CloudPromosResponse(
  val promos: List<StorePromo> = emptyList()
)

class CloudSyncClient {

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  suspend fun fetchPromos(baseUrl: String): Result<List<StorePromo>> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanBase = baseUrl.trim().trimEnd('/')
      require(cleanBase.startsWith("http")) { "Invalid server URL" }
      val conn = (URL("$cleanBase/api/promos").openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 7000
        readTimeout = 7000
        setRequestProperty("Accept", "application/json")
      }
      try {
        val code = conn.responseCode
        if (code !in 200..299) error("HTTP $code")
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        json.decodeFromString(CloudPromosResponse.serializer(), body).promos
      } finally {
        conn.disconnect()
      }
    }
  }

  /**
   * Asks the server to create a new family and returns its server-generated code.
   * The current device's state is uploaded as the family's initial state.
   */
  suspend fun createFamily(baseUrl: String, initialState: CloudFamilyPayload): Result<CreatedFamily> =
    withContext(Dispatchers.IO) {
      runCatching {
        val reqBody = json.encodeToString(CloudFamilyCreateRequest.serializer(), CloudFamilyCreateRequest(initialState))
        val conn = openJson(baseUrl, "/api/family/create", "POST")
        try {
          conn.doOutput = true
          conn.outputStream.use { it.write(reqBody.toByteArray(Charsets.UTF_8)) }
          val status = conn.responseCode
          if (status !in 200..299) throw FamilySyncHttpException(status)
          val body = conn.inputStream.bufferedReader().use { it.readText() }
          val created = json.decodeFromString(CloudFamilyCreateResponse.serializer(), body)
          val code = FamilyCode.normalize(created.code) ?: error("Server returned an invalid family code")
          CreatedFamily(code, created.rev)
        } finally {
          conn.disconnect()
        }
      }
    }

  /**
   * Reads the family's documents. With [knownRevs] (main, recipes) the server leaves out the
   * documents that are still at those revisions, so a poll that finds nothing new costs a few bytes.
   * Fails with [FamilyNotFoundException] if the code does not exist on the server.
   */
  suspend fun fetchFamily(
    baseUrl: String,
    familyCode: String,
    knownRevs: Pair<Long, Long>? = null
  ): Result<FamilyRemote> = withContext(Dispatchers.IO) {
    runCatching {
      val code = FamilyCode.normalize(familyCode) ?: throw FamilyNotFoundException()
      val conn = openJson(baseUrl, "/api/family", "GET", code)
      if (knownRevs != null) conn.setRequestProperty("X-Family-Revs", "${knownRevs.first},${knownRevs.second}")
      try {
        val status = conn.responseCode
        if (status == 404) throw FamilyNotFoundException()
        if (status !in 200..299) throw FamilySyncHttpException(status)
        val body = json.parseToJsonElement(conn.inputStream.bufferedReader().use { it.readText() }).jsonObject
        val stateUnchanged = body["stateUnchanged"]?.jsonPrimitive?.booleanOrNull == true
        val recipesUnchanged = body["recipesUnchanged"]?.jsonPrimitive?.booleanOrNull == true
        FamilyRemote(
          mainRev = body["rev"]?.jsonPrimitive?.longOrNull ?: 0L,
          main = if (stateUnchanged) null else decodeMain(body["state"]),
          recipesRev = body["recipesRev"]?.jsonPrimitive?.longOrNull ?: 0L,
          recipes = if (recipesUnchanged) null else decodeList(body["recipes"], Recipe.serializer())
        )
      } finally {
        conn.disconnect()
      }
    }
  }

  /** Saves the pantry and shopping list if the server is still at [baseRev]. */
  suspend fun putFamilyMain(
    baseUrl: String,
    familyCode: String,
    doc: FamilyMainDoc,
    baseRev: Long
  ): Result<FamilyPutOutcome<FamilyMainDoc>> {
    val state = JsonObject(
      mapOf(
        "pantry" to json.encodeToJsonElement(ListSerializer(PantryItem.serializer()), doc.pantry),
        "shoppingList" to json.encodeToJsonElement(ListSerializer(ShoppingItem.serializer()), doc.shoppingList),
        "usage" to json.encodeToJsonElement(ListSerializer(UsageObservation.serializer()), doc.usage)
      )
    )
    return putDoc(baseUrl, familyCode, "main", state, baseRev) { decodeMain(it) }
  }

  /** Saves the family's recipes if the server is still at [baseRev]. */
  suspend fun putFamilyRecipes(
    baseUrl: String,
    familyCode: String,
    recipes: List<Recipe>,
    baseRev: Long
  ): Result<FamilyPutOutcome<List<Recipe>>> {
    val state = JsonObject(
      mapOf("recipes" to json.encodeToJsonElement(ListSerializer(Recipe.serializer()), recipes))
    )
    return putDoc(baseUrl, familyCode, "recipes", state, baseRev) { decodeList(it?.jsonObject?.get("recipes"), Recipe.serializer()) }
  }

  private suspend fun <T> putDoc(
    baseUrl: String,
    familyCode: String,
    doc: String,
    state: JsonObject,
    baseRev: Long,
    decodeCurrent: (JsonElement?) -> T
  ): Result<FamilyPutOutcome<T>> = withContext(Dispatchers.IO) {
    runCatching {
      val code = FamilyCode.normalize(familyCode) ?: throw FamilyNotFoundException()
      val reqBody = JsonObject(
        mapOf(
          "doc" to JsonPrimitive(doc),
          "state" to state,
          "baseRev" to JsonPrimitive(baseRev)
        )
      ).toString()
      val conn = openJson(baseUrl, "/api/family", "PUT", code)
      try {
        conn.doOutput = true
        conn.outputStream.use { it.write(reqBody.toByteArray(Charsets.UTF_8)) }
        val status = conn.responseCode
        if (status == 404) throw FamilyNotFoundException()
        if (status == 409) {
          val body = json.parseToJsonElement(conn.errorStream.bufferedReader().use { it.readText() }).jsonObject
          return@runCatching FamilyPutOutcome.Conflict(
            rev = body["rev"]?.jsonPrimitive?.longOrNull ?: 0L,
            current = decodeCurrent(body["state"])
          )
        }
        if (status !in 200..299) throw FamilySyncHttpException(status)
        val body = json.parseToJsonElement(conn.inputStream.bufferedReader().use { it.readText() }).jsonObject
        FamilyPutOutcome.Saved(body["rev"]?.jsonPrimitive?.longOrNull ?: 0L)
      } finally {
        conn.disconnect()
      }
    }
  }

  private fun decodeMain(state: JsonElement?): FamilyMainDoc {
    val obj = state as? JsonObject ?: return FamilyMainDoc()
    return FamilyMainDoc(
      pantry = decodeList(obj["pantry"], PantryItem.serializer()),
      shoppingList = decodeList(obj["shoppingList"], ShoppingItem.serializer()),
      usage = decodeList(obj["usage"], UsageObservation.serializer())
    )
  }

  /** Decodes item by item, so one malformed entry (another app version) cannot stop the sync. */
  private fun <T> decodeList(element: JsonElement?, serializer: KSerializer<T>): List<T> {
    val array = element as? JsonArray ?: return emptyList()
    return array.mapNotNull { runCatching { json.decodeFromJsonElement(serializer, it) }.getOrNull() }
  }

  private fun openJson(baseUrl: String, path: String, method: String, familyCode: String? = null): HttpURLConnection {
    val cleanBase = baseUrl.trim().trimEnd('/')
    require(cleanBase.startsWith("https://")) { "Invalid server URL" }
    return (URL("$cleanBase$path").openConnection() as HttpURLConnection).apply {
      requestMethod = method
      connectTimeout = 7000
      readTimeout = 7000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Content-Type", "application/json; charset=UTF-8")
      // Sent as a header, never in the URL, so the code stays out of access logs.
      if (familyCode != null) setRequestProperty("X-Family-Code", familyCode)
    }
  }
}

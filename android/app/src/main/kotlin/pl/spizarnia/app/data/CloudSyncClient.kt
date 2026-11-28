package pl.spizarnia.app.data

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import pl.spizarnia.app.model.PantryItem
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.ShoppingItem
import pl.spizarnia.app.model.StorePromo

@Serializable
data class CloudFamilyPayload(
  val pantry: List<PantryItem> = emptyList(),
  val shoppingList: List<ShoppingItem> = emptyList(),
  val customRecipes: List<Recipe> = emptyList(),
  val updatedAt: String? = null
)

@Serializable
data class CloudFamilyGetResponse(
  val found: Boolean = false,
  val state: CloudFamilyPayload? = null
)

@Serializable
private data class CloudFamilyPutRequest(
  val state: CloudFamilyPayload
)

@Serializable
private data class CloudFamilyCreateRequest(
  val state: CloudFamilyPayload
)

@Serializable
private data class CloudFamilyCreateResponse(
  val code: String
)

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
  suspend fun createFamily(baseUrl: String, initialState: CloudFamilyPayload): Result<String> =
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
          val code = json.decodeFromString(CloudFamilyCreateResponse.serializer(), body).code
          FamilyCode.normalize(code) ?: error("Server returned an invalid family code")
        } finally {
          conn.disconnect()
        }
      }
    }

  /** Fails with [FamilyNotFoundException] if the code does not exist on the server. */
  suspend fun pullFamilyState(baseUrl: String, familyCode: String): Result<CloudFamilyPayload> =
    withContext(Dispatchers.IO) {
      runCatching {
        val code = FamilyCode.normalize(familyCode) ?: throw FamilyNotFoundException()
        val conn = openJson(baseUrl, "/api/family", "GET", code)
        try {
          val status = conn.responseCode
          if (status == 404) throw FamilyNotFoundException()
          if (status !in 200..299) throw FamilySyncHttpException(status)
          val body = conn.inputStream.bufferedReader().use { it.readText() }
          json.decodeFromString(CloudFamilyGetResponse.serializer(), body).state ?: CloudFamilyPayload()
        } finally {
          conn.disconnect()
        }
      }
    }

  /** Fails with [FamilyNotFoundException] if the family no longer exists on the server. */
  suspend fun pushFamilyState(
    baseUrl: String,
    familyCode: String,
    payload: CloudFamilyPayload
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val code = FamilyCode.normalize(familyCode) ?: throw FamilyNotFoundException()
      val reqBody = json.encodeToString(CloudFamilyPutRequest.serializer(), CloudFamilyPutRequest(payload))
      val conn = openJson(baseUrl, "/api/family", "PUT", code)
      try {
        conn.doOutput = true
        conn.outputStream.use { it.write(reqBody.toByteArray(Charsets.UTF_8)) }
        val status = conn.responseCode
        if (status == 404) throw FamilyNotFoundException()
        if (status !in 200..299) throw FamilySyncHttpException(status)
      } finally {
        conn.disconnect()
      }
    }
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

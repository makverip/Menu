package pl.spizarnia.app.data

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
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
  val code: String,
  val state: CloudFamilyPayload
)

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

  suspend fun pullFamilyState(baseUrl: String, familyCode: String): Result<CloudFamilyGetResponse> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cleanBase = baseUrl.trim().trimEnd('/')
        require(cleanBase.startsWith("http")) { "Invalid server URL" }
        val encoded = URLEncoder.encode(familyCode.trim(), "UTF-8")
        val conn = (URL("$cleanBase/api/family?code=$encoded").openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          connectTimeout = 7000
          readTimeout = 7000
          setRequestProperty("Accept", "application/json")
        }
        try {
          val code = conn.responseCode
          if (code !in 200..299) error("HTTP $code")
          val body = conn.inputStream.bufferedReader().use { it.readText() }
          json.decodeFromString(CloudFamilyGetResponse.serializer(), body)
        } finally {
          conn.disconnect()
        }
      }
    }

  suspend fun pushFamilyState(
    baseUrl: String,
    familyCode: String,
    payload: CloudFamilyPayload
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanBase = baseUrl.trim().trimEnd('/')
      require(cleanBase.startsWith("http")) { "Invalid server URL" }
      val reqBody = json.encodeToString(
        CloudFamilyPutRequest.serializer(),
        CloudFamilyPutRequest(code = familyCode.trim(), state = payload)
      )
      val conn = (URL("$cleanBase/api/family").openConnection() as HttpURLConnection).apply {
        requestMethod = "PUT"
        doOutput = true
        connectTimeout = 7000
        readTimeout = 7000
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
      }
      try {
        conn.outputStream.use { it.write(reqBody.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        if (code !in 200..299) error("HTTP $code")
      } finally {
        conn.disconnect()
      }
    }
  }
}

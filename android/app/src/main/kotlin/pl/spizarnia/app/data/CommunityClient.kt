package pl.spizarnia.app.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.net.URLEncoder
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Anonymous device identity: an EC P-256 key pair generated inside the Android Keystore.
 * The private key cannot be exported, so votes and suggestions signed with it can only come
 * from this phone. The server only ever sees the public key (its hash is the device id).
 */
object DeviceIdentity {
  private const val ALIAS = "spizarnia_device_v1"

  private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

  // A block, not @Synchronized: on the iPhone only the block locks.
  private fun ensureKey(): Pair<PrivateKey, ByteArray> = synchronized(this) {
    val ks = keyStore()
    if (!ks.containsAlias(ALIAS)) {
      KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
        initialize(
          KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(java.security.spec.ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .build()
        )
        generateKeyPair()
      }
    }
    val entry = ks.getEntry(ALIAS, null) as KeyStore.PrivateKeyEntry
    entry.privateKey to entry.certificate.publicKey.encoded
  }

  /** Signed envelope { payload, publicKey, signature } understood by api/_lib/security.js. */
  fun envelope(payload: JsonObject): String? = runCatching {
    val (key, publicDer) = ensureKey()
    val payloadText = payload.toString()
    val sig = Signature.getInstance("SHA256withECDSA").run {
      initSign(key)
      update(payloadText.toByteArray(Charsets.UTF_8))
      sign()
    }
    buildJsonObject {
      put("payload", payloadText)
      put("publicKey", Base64.getEncoder().encodeToString(publicDer))
      put("signature", Base64.getEncoder().encodeToString(sig))
    }.toString()
  }.getOrNull()
}

/** Writes to the shared catalog / moderation queue. Reads go through the signed content pack. */
class CommunityClient(private val baseUrl: String = LiveCatalogSync.BAKED_SERVER_URL) {

  enum class SuggestionKind(val id: String) { RECIPE_PHOTO("recipe_photo"), RECIPE_FIX("recipe_fix"), NEW_RECIPE("new_recipe"), OTHER("other") }

  sealed interface SendResult {
    data object Sent : SendResult
    data object Rejected : SendResult
    data object RateLimited : SendResult
    data object Failed : SendResult
  }

  sealed interface SubmitResult {
    /** [id] is what the phone asks about later to learn the moderator's decision. */
    data class Sent(val id: String) : SubmitResult
    data object Rejected : SubmitResult
    data object RateLimited : SubmitResult
    data object Failed : SubmitResult
  }

  @Serializable
  data class SubmissionStatus(val status: String, val packRecipeId: String? = null)

  @Serializable
  private data class StatusesResponse(val statuses: Map<String, SubmissionStatus> = emptyMap())

  private val json = Json { ignoreUnknownKeys = true }

  /** [ingredients] and [nutrition] are text read on the phone from label photos; the photos are never sent. */
  fun voteBarcode(
    ean: String,
    name: String,
    quantity: Double,
    unitCode: String,
    ingredientId: String?,
    aisleId: String,
    ingredients: String = "",
    nutrition: JsonObject? = null
  ): SendResult =
    post(
      "/api/products",
      buildJsonObject {
        put("ean", ean)
        put("name", name.trim())
        put("quantity", quantity)
        put("unit", unitCode)
        put("ingredientId", ingredientId.orEmpty())
        put("aisleId", aisleId)
        if (ingredients.isNotBlank()) put("ingredients", ingredients.trim())
        if (nutrition != null && nutrition.isNotEmpty()) put("nutrition", nutrition)
        put("ts", System.currentTimeMillis())
      }
    )

  fun suggest(kind: SuggestionKind, text: String, recipeId: String?, lang: String): SendResult =
    post(
      "/api/suggestions",
      buildJsonObject {
        put("kind", kind.id)
        put("text", text.trim().take(1000))
        if (!recipeId.isNullOrBlank()) put("recipeId", recipeId)
        put("lang", lang)
        put("ts", System.currentTimeMillis())
      }
    )

  /**
   * Offers a custom recipe ([recipe] from RecipeSubmissionRules.payload) for everyone. [consent] is
   * the user's tick in the dialog; the server refuses an offer without it.
   */
  fun submitRecipe(recipe: JsonObject, lang: String, consent: Boolean): SubmitResult {
    val (code, body) = exchange(
      "/api/suggestions",
      buildJsonObject {
        put("kind", "recipe_submission")
        put("recipe", recipe)
        put("consent", consent)
        put("lang", lang)
        put("ts", System.currentTimeMillis())
      }
    ) ?: return SubmitResult.Failed
    return when (code) {
      200 -> body
        ?.let { runCatching { json.parseToJsonElement(it).jsonObject["id"]?.jsonPrimitive?.content }.getOrNull() }
        ?.let { SubmitResult.Sent(it) }
        ?: SubmitResult.Failed
      400, 422 -> SubmitResult.Rejected
      429 -> SubmitResult.RateLimited
      else -> SubmitResult.Failed
    }
  }

  /** The moderator's decisions for these submissions, or null when the server can't be reached. */
  fun fetchStatuses(ids: List<String>): Map<String, SubmissionStatus>? {
    if (!baseUrl.startsWith("https://") || ids.isEmpty()) return emptyMap()
    val query = URLEncoder.encode(ids.take(20).joinToString(","), "UTF-8")
    return runCatching {
      val conn = (URL("$baseUrl/api/suggestions?ids=$query").openConnection() as HttpURLConnection).apply {
        connectTimeout = 5000
        readTimeout = 7000
        setRequestProperty("User-Agent", "Spizarnia-Android/1.0")
      }
      try {
        if (conn.responseCode != 200) return@runCatching null
        val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        json.decodeFromString(StatusesResponse.serializer(), text).statuses
      } finally {
        conn.disconnect()
      }
    }.getOrNull()
  }

  private fun post(path: String, payload: JsonObject): SendResult =
    when (exchange(path, payload)?.first) {
      200 -> SendResult.Sent
      400, 422 -> SendResult.Rejected
      429 -> SendResult.RateLimited
      else -> SendResult.Failed
    }

  /** Signed POST; returns the status code and, on 200, the response body. Null if it never got there. */
  private fun exchange(path: String, payload: JsonObject): Pair<Int, String?>? {
    if (!baseUrl.startsWith("https://")) return null
    val body = DeviceIdentity.envelope(payload) ?: return null
    return runCatching {
      val conn = (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        connectTimeout = 5000
        readTimeout = 10000
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("User-Agent", "Spizarnia-Android/1.0")
      }
      try {
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val text = if (code == 200) conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() } else null
        code to text
      } finally {
        conn.disconnect()
      }
    }.getOrNull()
  }
}

package pl.spizarnia.app.data

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import pl.spizarnia.app.model.Recipe
import pl.spizarnia.app.model.RecipeIngredient

/**
 * Signed content pack (tools/content/build-pack.mjs): recipes, recipe photo changes and
 * community barcodes. Only data whose ECDSA P-256 signature matches the public key built
 * into the app is ever applied, so whoever hosts the files cannot change what phones show.
 */
data class ContentPack(
  val version: Long,
  val recipes: List<PackRecipe>,
  val photoOverrides: List<PackPhotoOverride>,
  val removedRecipeIds: List<String>,
  val barcodes: List<PackBarcode>,
  val photos: Map<String, PackPhoto>
)

data class PackRecipe(val recipe: Recipe, val photo: String, val photoCredit: String)
data class PackPhotoOverride(val recipeId: String, val photo: String, val photoCredit: String)
data class PackPhoto(val path: String, val sha256: String, val size: Long)
data class PackBarcode(
  val ean: String,
  val name: String,
  val quantity: Double,
  val unit: String,
  val ingredientId: String,
  val aisleId: String
)

object PackSignature {
  /** Verifies a base64 DER ECDSA-SHA256 signature with a base64 X.509 (SPKI) EC public key. */
  fun verify(data: ByteArray, signatureB64: String, publicKeyB64: String): Boolean = runCatching {
    val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(publicKeyB64.trim())))
    Signature.getInstance("SHA256withECDSA").run {
      initVerify(key)
      update(data)
      verify(Base64.getDecoder().decode(signatureB64.trim()))
    }
  }.getOrDefault(false)
}

/**
 * Parses pack.json. Format 1 carries recipe v2 fields next to the v1 ones (the content tools
 * generate categoryId and stepsPl / stepsUk for older apps), so the format number never changes
 * for them; see [RecipeV2Parser].
 */
object ContentPackParser {
  const val SUPPORTED_FORMAT = 1
  private const val MAX_RECIPES = 2000
  private const val MAX_BARCODES = 200_000
  private val ID_RX = Regex("^[a-z0-9_]{3,60}$")
  private val PHOTO_RX = Regex("^photos/[0-9a-f]{64}\\.(webp|jpg|png)$")
  private val EAN_RX = Regex("^(\\d{8}|\\d{12,14})$")
  private val UNITS = setOf("g", "kg", "ml", "l", "pcs", "tbsp", "tsp", "pack")
  /** Recipes may also count slices of bread and cloves of garlic; barcodes may not (lib/recipe-validate.js). */
  private val RECIPE_UNITS = UNITS + setOf("slice", "clove")
  private val CATEGORIES = setOf("breakfast", "soup", "lunch", "snack")
  private val CUISINES = setOf(
    "ukrainian", "polish", "italian", "asian",
    "mexican", "mediterranean", "georgian", "home_classic"
  )
  private val json = Json { ignoreUnknownKeys = true }

  private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.contentOrNull.orEmpty()
  private fun JsonObject.num(k: String) = this[k]?.jsonPrimitive?.doubleOrNull ?: 0.0
  private fun JsonObject.arr(k: String) = runCatching { this[k]?.jsonArray }.getOrNull().orEmpty()
  private fun JsonElement.obj() = runCatching { jsonObject }.getOrNull()

  /** Parses an already signature-checked pack; drops any entry that fails validation. */
  fun parse(text: String): ContentPack? = runCatching {
    val root = json.parseToJsonElement(text).jsonObject
    if (root["format"]?.jsonPrimitive?.intOrNull != SUPPORTED_FORMAT) return null
    val version = root["version"]?.jsonPrimitive?.longOrNull ?: return null

    val photos = runCatching { root["photos"]?.jsonObject }.getOrNull().orEmpty().mapNotNull { (path, v) ->
      val o = v.obj() ?: return@mapNotNull null
      val sha = o.str("sha256")
      val size = o.num("size").toLong()
      if (!PHOTO_RX.matches(path) || !path.contains(sha) || size <= 0 || size > 2_000_000) null
      else path to PackPhoto(path, sha, size)
    }.toMap()
    fun photoOk(p: String) = p.isEmpty() || p in photos

    val recipes = root.arr("recipes").take(MAX_RECIPES).mapNotNull { el ->
      val o = el.obj() ?: return@mapNotNull null
      val id = o.str("id")
      if (!ID_RX.matches(id) || o.str("categoryId") !in CATEGORIES) return@mapNotNull null
      val photo = o.str("photo")
      if (!photoOk(photo)) return@mapNotNull null
      val ingredientObjects = ArrayList<JsonObject>()
      val ingredients = o.arr("ingredients").mapNotNull { ie ->
        val io = ie.obj() ?: return@mapNotNull null
        val unit = io.str("unitCode")
        val qty = io.num("quantity")
        if (!ID_RX.matches(io.str("ingredientId")) || unit !in RECIPE_UNITS || qty <= 0.0) null
        else RecipeIngredient(io.str("ingredientId"), io.str("namePl").take(80), io.str("nameUk").take(80), qty, unit)
          .also { ingredientObjects += io }
      }
      if (ingredients.isEmpty()) return@mapNotNull null
      fun steps(k: String) = o.arr(k).mapNotNull { it.jsonPrimitive.contentOrNull?.take(600) }.take(30)
      val cuisineId = o.str("cuisineId").takeIf { it in CUISINES } ?: "home_classic"
      val recipe = Recipe(
        id = id,
        titlePl = o.str("titlePl").take(120),
        titleUk = o.str("titleUk").take(120),
        categoryId = o.str("categoryId"),
        timeMinutes = o.num("timeMinutes").toInt().coerceIn(1, 2880),
        baseServings = o.num("baseServings").toInt().coerceIn(1, 20),
        emoji = o.str("emoji").take(8),
        ingredients = ingredients,
        stepsPl = steps("stepsPl"),
        stepsUk = steps("stepsUk"),
        cuisineId = cuisineId
      )
      // Recipe v2 fields (structured steps, taxonomy): unknown or broken values are dropped, not the recipe.
      // Step photos are not delivered by packs yet, so they are dropped too.
      val v2 = RecipeV2Parser.apply(recipe, o, ingredientObjects)
      PackRecipe(v2, photo, o.str("photoCredit").take(200))
    }

    val overrides = root.arr("photoOverrides").mapNotNull { el ->
      val o = el.obj() ?: return@mapNotNull null
      val photo = o.str("photo")
      if (!ID_RX.matches(o.str("recipeId")) || photo.isEmpty() || !photoOk(photo)) null
      else PackPhotoOverride(o.str("recipeId"), photo, o.str("photoCredit").take(200))
    }

    val removed = root.arr("removedRecipeIds").mapNotNull { it.jsonPrimitive.contentOrNull?.takeIf(ID_RX::matches) }

    val barcodes = root.arr("barcodes").take(MAX_BARCODES).mapNotNull { el ->
      val o = el.obj() ?: return@mapNotNull null
      val ean = o.str("ean")
      val name = o.str("name").trim()
      if (!EAN_RX.matches(ean) || name.length !in 2..120) null
      else PackBarcode(
        ean = ean,
        name = name,
        quantity = o.num("quantity").takeIf { it > 0.0 } ?: 1.0,
        unit = o.str("unit").takeIf { it in UNITS } ?: "pcs",
        ingredientId = o.str("ingredientId").takeIf(ID_RX::matches).orEmpty(),
        aisleId = o.str("aisleId").ifBlank { "pantry_spices" }
      )
    }

    ContentPack(version, recipes, overrides, removed, barcodes, photos)
  }.getOrNull()
}

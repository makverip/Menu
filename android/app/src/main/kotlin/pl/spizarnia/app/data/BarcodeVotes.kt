package pl.spizarnia.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** What a person called the product behind a barcode, with what was read off its label. */
data class BarcodeVote(
  val ean: String,
  val name: String,
  val quantity: Double,
  val unitCode: String,
  val ingredientId: String?,
  val aisleId: String,
  val ingredients: String = "",
  val nutrition: JsonObject? = null
) {
  val hasLabel: Boolean get() = ingredients.isNotBlank() || nutrition != null
}

/** The votes waiting for the network, kept as one setting. */
object BarcodeVotes {
  const val KEY = "unsent_barcode_votes"
  private const val MAX = 20

  /** [votes] with [vote], which replaces an earlier one for the same barcode. */
  fun with(votes: List<BarcodeVote>, vote: BarcodeVote): List<BarcodeVote> =
    (votes.filter { it.ean != vote.ean } + vote).takeLast(MAX)

  fun encode(votes: List<BarcodeVote>): String = JsonArray(
    votes.map { v ->
      buildJsonObject {
        put("ean", v.ean)
        put("name", v.name)
        put("quantity", v.quantity)
        put("unit", v.unitCode)
        put("ingredientId", v.ingredientId.orEmpty())
        put("aisleId", v.aisleId)
        put("ingredients", v.ingredients)
        v.nutrition?.let { put("nutrition", it) }
      }
    }
  ).toString()

  fun decode(raw: String): List<BarcodeVote> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
      Json.parseToJsonElement(raw).jsonArray.map { it.jsonObject }.map { o ->
        fun text(key: String) = o[key]?.jsonPrimitive?.contentOrNull.orEmpty()
        BarcodeVote(
          ean = text("ean"),
          name = text("name"),
          quantity = o["quantity"]?.jsonPrimitive?.doubleOrNull ?: 1.0,
          unitCode = text("unit"),
          ingredientId = text("ingredientId").ifBlank { null },
          aisleId = text("aisleId"),
          ingredients = text("ingredients"),
          nutrition = o["nutrition"]?.jsonObject
        )
      }
    }.getOrDefault(emptyList())
  }
}

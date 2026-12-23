package org.json

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class JSONException(message: String) : RuntimeException(message)

class JSONObject private constructor(private val map: MutableMap<String, JsonElement>) {
  constructor() : this(LinkedHashMap())
  constructor(text: String) : this(LinkedHashMap(Json.parseToJsonElement(text) as? JsonObject ?: throw JSONException("Not an object")))
  internal constructor(element: JsonObject) : this(LinkedHashMap(element))

  fun put(name: String, value: String): JSONObject = apply { map[name] = JsonPrimitive(value) }
  fun keys(): Iterator<String> = map.keys.iterator()
  fun getString(name: String): String = text(name) ?: throw JSONException("No value for $name")
  fun optString(name: String): String = text(name).orEmpty()
  override fun toString() = JsonObject(map).toString()

  private fun text(name: String): String? = when (val e = map[name]) {
    null -> null
    is JsonNull -> "null"
    is JsonPrimitive -> e.content
    else -> e.toString()
  }
}

class JSONArray(text: String) {
  private val items = Json.parseToJsonElement(text) as? JsonArray ?: throw JSONException("Not an array")
  fun length(): Int = items.size
  fun getJSONObject(i: Int): JSONObject = JSONObject(items[i] as? JsonObject ?: throw JSONException("No object at $i"))
}

package android.content

class ContentValues(size: Int = 8) {
  internal val values = LinkedHashMap<String, Any?>(size)

  fun put(key: String, value: String?) { values[key] = value }
  fun put(key: String, value: Int?) { values[key] = value?.toLong() }
  fun put(key: String, value: Long?) { values[key] = value }
  fun put(key: String, value: Double?) { values[key] = value }
  fun put(key: String, value: Float?) { values[key] = value?.toDouble() }
  fun put(key: String, value: Boolean?) { values[key] = value?.let { if (it) 1L else 0L } }
  fun putNull(key: String) { values[key] = null }
}

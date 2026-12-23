package android.database

class Cursor internal constructor(private val columns: List<String>, private val rows: List<Array<Any?>>) : AutoCloseable {
  private var at = -1

  val count: Int get() = rows.size
  val columnCount: Int get() = columns.size
  val position: Int get() = at

  fun moveToFirst(): Boolean {
    at = 0
    return rows.isNotEmpty()
  }

  fun moveToNext(): Boolean {
    if (at < rows.size) at++
    return at < rows.size
  }

  fun getColumnName(i: Int): String = columns[i]
  fun getColumnIndex(name: String): Int = columns.indexOfFirst { it.equals(name, ignoreCase = true) }
  fun getColumnIndexOrThrow(name: String): Int =
    getColumnIndex(name).also { require(it >= 0) { "column '$name' does not exist" } }

  fun getType(i: Int): Int = when (rows[at][i]) {
    null -> FIELD_TYPE_NULL
    is Long -> FIELD_TYPE_INTEGER
    is Double -> FIELD_TYPE_FLOAT
    is ByteArray -> FIELD_TYPE_BLOB
    else -> FIELD_TYPE_STRING
  }

  fun isNull(i: Int): Boolean = rows[at][i] == null

  // Null only for NULL: declared as a platform type is on Android, so callers read it either way.
  fun getString(i: Int): String = rows[at][i]?.toString() ?: ""

  fun getLong(i: Int): Long = when (val v = rows[at][i]) {
    is Long -> v
    is Double -> v.toLong()
    is String -> v.toLongOrNull() ?: v.toDoubleOrNull()?.toLong() ?: 0L
    else -> 0L
  }

  fun getInt(i: Int): Int = getLong(i).toInt()

  fun getDouble(i: Int): Double = when (val v = rows[at][i]) {
    is Double -> v
    is Long -> v.toDouble()
    is String -> v.toDoubleOrNull() ?: 0.0
    else -> 0.0
  }

  override fun close() {}

  companion object {
    const val FIELD_TYPE_NULL = 0
    const val FIELD_TYPE_INTEGER = 1
    const val FIELD_TYPE_FLOAT = 2
    const val FIELD_TYPE_STRING = 3
    const val FIELD_TYPE_BLOB = 4
  }
}

package android.util

import platform.Foundation.NSLog

object Log {
  private fun write(level: String, tag: String, message: String, e: Throwable?): Int {
    // NSLog reads '%' as a format, so the text is passed as plain words.
    NSLog("$level/$tag: ${(message + (e?.let { "\n" + it.stackTraceToString() } ?: "")).replace("%", "%%")}")
    return 0
  }

  fun d(tag: String, message: String) = write("D", tag, message, null)
  fun i(tag: String, message: String) = write("I", tag, message, null)
  fun w(tag: String, message: String, e: Throwable? = null) = write("W", tag, message, e)
  fun e(tag: String, message: String, e: Throwable? = null) = write("E", tag, message, e)
}

/** Keeps the entries used last, up to [maxSize] (in the units of [sizeOf]). */
open class LruCache<K : Any, V : Any>(private val maxSize: Int) {
  private val map = LinkedHashMap<K, V>()
  private var size = 0

  protected open fun sizeOf(key: K, value: V): Int = 1

  fun get(key: K): V? = synchronized(this) {
    val value = map.remove(key) ?: return null
    map[key] = value
    value
  }

  fun put(key: K, value: V): V? = synchronized(this) {
    val old = map.remove(key)
    if (old != null) size -= sizeOf(key, old)
    map[key] = value
    size += sizeOf(key, value)
    while (size > maxSize && map.isNotEmpty()) {
      val (eldest, v) = map.entries.first()
      map.remove(eldest)
      size -= sizeOf(eldest, v)
    }
    old
  }

  fun evictAll() = synchronized(this) {
    map.clear()
    size = 0
  }
}

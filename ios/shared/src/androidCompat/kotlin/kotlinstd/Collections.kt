package kotlin.collections

/*
 * java.util.Map's own functions, and sorted sets: on the JVM every Kotlin map and list has them.
 */

fun <K, V> MutableMap<K, V>.putIfAbsent(key: K, value: V): V? = this[key] ?: run {
  this[key] = value
  null
}

fun <K, V : Any> MutableMap<K, V>.merge(key: K, value: V, remap: (V, V) -> V?): V? {
  val old = this[key]
  val new = if (old == null) value else remap(old, value)
  if (new == null) remove(key) else this[key] = new
  return new
}

/** In order when it is made; the app only reads such sets. */
fun <T : Comparable<T>> Iterable<T>.toSortedSet(): Set<T> = LinkedHashSet(toSet().sorted())

package java.util.concurrent

import platform.Foundation.NSRecursiveLock

/** A map guarded by one lock. Its views are copies, so going through them never meets a change. */
class ConcurrentHashMap<K, V>(private val map: HashMap<K, V> = HashMap()) : MutableMap<K, V> {
  constructor(capacity: Int) : this(HashMap(capacity))

  private val lock = NSRecursiveLock()
  private inline fun <R> locked(block: () -> R): R {
    lock.lock()
    try { return block() } finally { lock.unlock() }
  }

  override val size: Int get() = locked { map.size }
  override fun isEmpty() = locked { map.isEmpty() }
  override fun containsKey(key: K) = locked { map.containsKey(key) }
  override fun containsValue(value: V) = locked { map.containsValue(value) }
  override fun get(key: K): V? = locked { map[key] }
  override fun put(key: K, value: V): V? = locked { map.put(key, value) }
  override fun remove(key: K): V? = locked { map.remove(key) }
  override fun putAll(from: Map<out K, V>) = locked { map.putAll(from) }
  override fun clear() = locked { map.clear() }
  override val keys: MutableSet<K> get() = locked { map.keys.toMutableSet() }
  override val values: MutableCollection<V> get() = locked { map.values.toMutableList() }
  override val entries: MutableSet<MutableMap.MutableEntry<K, V>> get() = locked { HashMap(map).entries }

  fun putIfAbsent(key: K, value: V): V? = locked { map[key] ?: run { map[key] = value; null } }

  companion object
}

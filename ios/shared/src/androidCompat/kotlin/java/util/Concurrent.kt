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

  companion object {
    fun <T> newKeySet(): MutableSet<T> = LockedSet()
  }
}

/** A set guarded by one lock. Going through it goes through a copy, so it never meets a change. */
private class LockedSet<T> : AbstractMutableSet<T>() {
  private val set = LinkedHashSet<T>()
  private val lock = NSRecursiveLock()
  private inline fun <R> locked(block: () -> R): R {
    lock.lock()
    try { return block() } finally { lock.unlock() }
  }

  override val size: Int get() = locked { set.size }
  override fun contains(element: T) = locked { set.contains(element) }
  override fun add(element: T) = locked { set.add(element) }
  override fun remove(element: T) = locked { set.remove(element) }
  override fun addAll(elements: Collection<T>) = locked { set.addAll(elements) }
  override fun removeAll(elements: Collection<T>) = locked { set.removeAll(elements.toSet()) }
  override fun retainAll(elements: Collection<T>) = locked { set.retainAll(elements.toSet()) }
  override fun clear() = locked { set.clear() }

  override fun iterator(): MutableIterator<T> {
    val copy = locked { set.toList() }.iterator()
    return object : MutableIterator<T> {
      private var last: T? = null
      override fun hasNext() = copy.hasNext()
      override fun next(): T = copy.next().also { last = it }
      @Suppress("UNCHECKED_CAST")
      override fun remove() { this@LockedSet.remove(last as T) }
    }
  }
}

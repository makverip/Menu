@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE", "unused")
@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package kotlin

import java.nio.charset.Charset
import java.util.Locale
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import kotlin.native.identityHashCode
import kotlin.reflect.KClass
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO as NativeIO
import platform.Foundation.NSDate
import platform.Foundation.NSLock
import platform.Foundation.NSRecursiveLock
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.NSProcessInfo

/*
 * The parts of the JVM that Kotlin code on Android uses without an import. They live in the `kotlin`
 * package (allowed by -Xallow-kotlin-package, see build.gradle.kts) so the shared files need none here either.
 */

typealias Volatile = kotlin.concurrent.Volatile

/** Marks a function as the JVM does; nothing in the shared code depends on the locking itself. */
@Target(AnnotationTarget.FUNCTION)
annotation class Synchronized

object System {
  fun currentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()
  fun nanoTime(): Long = (NSProcessInfo.processInfo.systemUptime * 1_000_000_000.0).toLong()
}

object Math {
  fun round(v: Double): Long = kotlin.math.floor(v + 0.5).toLong()
  fun round(v: Float): Int = kotlin.math.floor(v + 0.5f).toInt()
  fun floor(v: Double): Double = kotlin.math.floor(v)
  fun ceil(v: Double): Double = kotlin.math.ceil(v)
  fun toRadians(degrees: Double): Double = degrees / 180.0 * kotlin.math.PI
}

/** The locks taken by [synchronized]: one per object, kept only while somebody holds or waits for it. */
@PublishedApi
internal object Monitors {
  private class Monitor(val owner: Any) {
    val lock = NSRecursiveLock()
    var users = 0
  }

  private val guard = NSLock()
  private val monitors = HashMap<Int, MutableList<Monitor>>()

  fun enter(owner: Any) {
    guard.lock()
    val list = monitors.getOrPut(owner.identityHashCode()) { ArrayList(1) }
    val monitor = list.firstOrNull { it.owner === owner } ?: Monitor(owner).also { list += it }
    monitor.users++
    guard.unlock()
    monitor.lock.lock()
  }

  fun exit(owner: Any) {
    guard.lock()
    val key = owner.identityHashCode()
    val list = monitors.getValue(key)
    val monitor = list.first { it.owner === owner }
    monitor.lock.unlock()
    if (--monitor.users == 0) {
      list.remove(monitor)
      if (list.isEmpty()) monitors.remove(key)
    }
    guard.unlock()
  }
}

@OptIn(ExperimentalContracts::class)
inline fun <R> synchronized(lock: Any, block: () -> R): R {
  contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
  Monitors.enter(lock)
  try {
    return block()
  } finally {
    Monitors.exit(lock)
  }
}

class Class<T : Any>(val kotlin: KClass<T>) {
  override fun equals(other: Any?) = other is Class<*> && other.kotlin == kotlin
  override fun hashCode() = kotlin.hashCode()
}

val <T : Any> KClass<T>.java: Class<T> get() = Class(this)

val Dispatchers.IO: CoroutineDispatcher get() = NativeIO

object Charsets {
  val UTF_8 = Charset("UTF-8")
  val US_ASCII = Charset("US-ASCII")
}

fun String.toByteArray(charset: Charset = Charsets.UTF_8): ByteArray = encodeToByteArray()
fun String(bytes: ByteArray, charset: Charset = Charsets.UTF_8): String = bytes.decodeToString()
fun ByteArray.toString(charset: Charset): String = decodeToString()

/** Letters are lowered the same way in every language the app speaks. */
fun String.lowercase(locale: Locale): String = lowercase()
fun String.uppercase(locale: Locale): String = uppercase()

fun String.format(vararg args: Any?): String = Formatter.format(Locale.getDefault(), this, args)
fun String.format(locale: Locale?, vararg args: Any?): String = Formatter.format(locale ?: Locale.ROOT, this, args)
fun String.Companion.format(format: String, vararg args: Any?): String = Formatter.format(Locale.getDefault(), format, args)
fun String.Companion.format(locale: Locale?, format: String, vararg args: Any?): String = Formatter.format(locale ?: Locale.ROOT, format, args)

/** The `printf` subset the app writes: %s, %d, %x and %f with flags `0`, `-`, a width and a precision. */
internal object Formatter {
  private val specifier = Regex("%([-0]*)(\\d*)(?:\\.(\\d+))?([sdxXf%])")

  fun format(locale: Locale, format: String, args: Array<out Any?>): String {
    var next = 0
    return specifier.replace(format) { m ->
      val (flags, width, precision, kind) = m.destructured
      if (kind == "%") return@replace "%"
      val arg = args.getOrElse(next++) { throw IllegalArgumentException("Missing argument in '$format'") }
      val text = when (kind) {
        "s" -> arg.toString()
        "d" -> (arg as Number).toLong().toString()
        "x", "X" -> when (arg) {
          is Byte -> arg.toUByte().toString(16)
          is Int -> arg.toUInt().toString(16)
          else -> (arg as Long).toULong().toString(16)
        }.let { if (kind == "X") it.uppercase() else it }
        else -> decimal((arg as Number).toDouble(), precision.toIntOrNull() ?: 6, locale)
      }
      val size = width.toIntOrNull() ?: 0
      when {
        '-' in flags -> text.padEnd(size)
        '0' in flags && text.startsWith("-") -> "-" + text.drop(1).padStart(size - 1, '0')
        '0' in flags -> text.padStart(size, '0')
        else -> text.padStart(size)
      }
    }
  }

  /** Rounds half up on the number's shortest decimal text, as java.util.Formatter does. */
  private fun decimal(value: Double, digits: Int, locale: Locale): String {
    if (value.isNaN()) return "NaN"
    if (value.isInfinite()) return if (value > 0) "Infinity" else "-Infinity"
    val negative = value < 0 || (value == 0.0 && 1.0 / value < 0)
    val (mantissa, exponent) = kotlin.math.abs(value).toString().uppercase().split('E').let { it[0] to (it.getOrNull(1)?.toInt() ?: 0) }
    val whole = mantissa.substringBefore('.')
    val fraction = mantissa.substringAfter('.', "")
    // All digits, with the decimal point after `point` of them.
    var all = whole + fraction
    var point = whole.length + exponent
    if (point < 0) { all = "0".repeat(-point) + all; point = 0 }
    if (all.length < point + digits + 1) all = all.padEnd(point + digits + 1, '0')
    var kept = ("0" + all.take(point + digits)).toCharArray()
    if (all[point + digits] >= '5') {
      var i = kept.size - 1
      while (kept[i] == '9') { kept[i] = '0'; i-- }
      kept[i] = kept[i] + 1
    }
    val text = kept.concatToString()
    val wholePart = text.dropLast(digits).trimStart('0').ifEmpty { "0" }
    val result = if (digits == 0) wholePart else wholePart + locale.decimalSeparator + text.takeLast(digits)
    return if (negative) "-$result" else result
  }
}

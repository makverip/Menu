package org.junit

/** What the Android tests use of JUnit 4, over kotlin.test, so that the same tests run on the iPhone simulator. */
typealias Test = kotlin.test.Test

object Assert {
  fun assertTrue(condition: Boolean) = kotlin.test.assertTrue(condition)
  fun assertTrue(message: String?, condition: Boolean) = kotlin.test.assertTrue(condition, message)
  fun assertFalse(condition: Boolean) = kotlin.test.assertFalse(condition)
  fun assertFalse(message: String?, condition: Boolean) = kotlin.test.assertFalse(condition, message)
  fun assertNull(value: Any?) = kotlin.test.assertNull(value)
  fun assertNull(message: String?, value: Any?) = kotlin.test.assertNull(value, message)
  fun assertNotNull(value: Any?) { kotlin.test.assertNotNull(value) }
  fun assertNotNull(message: String?, value: Any?) { kotlin.test.assertNotNull(value, message) }
  fun assertSame(expected: Any?, actual: Any?) = kotlin.test.assertSame(expected, actual)
  fun assertSame(message: String?, expected: Any?, actual: Any?) = kotlin.test.assertSame(expected, actual, message)
  fun assertNotEquals(unexpected: Any?, actual: Any?) = kotlin.test.assertNotEquals(unexpected, actual)
  fun assertNotEquals(message: String?, unexpected: Any?, actual: Any?) = kotlin.test.assertNotEquals(unexpected, actual, message)

  fun assertEquals(expected: Any?, actual: Any?) = assertEquals(null, expected, actual)
  fun assertEquals(message: String?, expected: Any?, actual: Any?) {
    // JUnit's long overload takes an Int and a Long as equal numbers.
    if (expected is Number && actual is Number && expected !is Double && expected !is Float && actual !is Double && actual !is Float) {
      kotlin.test.assertEquals(expected.toLong(), actual.toLong(), message)
    } else {
      kotlin.test.assertEquals(expected, actual, message)
    }
  }

  fun assertEquals(expected: Double, actual: Double, delta: Double) = assertEquals(null, expected, actual, delta)
  fun assertEquals(message: String?, expected: Double, actual: Double, delta: Double) =
    kotlin.test.assertTrue(expected == actual || kotlin.math.abs(expected - actual) <= delta, "${message.orEmpty()} expected:<$expected> but was:<$actual>")

  fun assertEquals(expected: Float, actual: Float, delta: Float) = assertEquals(null, expected.toDouble(), actual.toDouble(), delta.toDouble())
  fun assertEquals(message: String?, expected: Float, actual: Float, delta: Float) =
    assertEquals(message, expected.toDouble(), actual.toDouble(), delta.toDouble())
}

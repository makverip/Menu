package pl.spizarnia.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class SegmentedSliderTest {

  // Three segments 100, 200 and 100 wide with gaps of 10: 0-100, 110-310, 320-420.
  private val slots = SegmentSlots(listOf(1f, 2f, 1f), width = 420f, gap = 10f)

  @Test
  fun `the tile covers exactly the chosen segment`() {
    assertEquals(0f, slots.left(0f), 0.01f)
    assertEquals(100f, slots.right(0f), 0.01f)
    assertEquals(110f, slots.left(1f), 0.01f)
    assertEquals(310f, slots.right(1f), 0.01f)
    assertEquals(420f, slots.right(2f), 0.01f)
  }

  @Test
  fun `between two segments the tile takes a width in between`() {
    assertEquals(55f, slots.left(0.5f), 0.01f)
    assertEquals(205f, slots.right(0.5f), 0.01f)
  }

  @Test
  fun `the tile stops at both ends however far the finger goes`() {
    assertEquals(0f, slots.placeAt(-500f), 0.01f)
    assertEquals(2f, slots.placeAt(5000f), 0.01f)
    assertEquals(420f, slots.right(9f), 0.01f)
    assertEquals(0f, slots.left(-9f), 0.01f)
  }

  @Test
  fun `the middle of the tile stays under the finger`() {
    for (x in 50..370 step 5) {
      val place = slots.placeAt(x.toFloat())
      assertEquals(x.toFloat(), (slots.left(place) + slots.right(place)) / 2f, 0.01f)
    }
  }

  @Test
  fun `a finger resting between two segments does not flicker`() {
    assertEquals(0, segmentUnderFinger(0, 0.55f))
    assertEquals(1, segmentUnderFinger(0, 0.6f))
    assertEquals(1, segmentUnderFinger(1, 0.45f))
    assertEquals(0, segmentUnderFinger(1, 0.4f))
  }

  @Test
  fun `a fast finger skips segments and an unknown unit takes the nearest one`() {
    assertEquals(4, segmentUnderFinger(0, 4.2f))
    assertEquals(3, segmentUnderFinger(-1, 2.6f))
  }

  @Test
  fun `dragging across all six units and back changes the unit once per segment`() {
    var chosen = 0
    val seen = mutableListOf<Int>()
    fun move(place: Float) {
      val next = segmentUnderFinger(chosen, place)
      if (next != chosen) seen += next
      chosen = next
    }
    for (i in 0..500) move(i / 100f)
    for (i in 500 downTo 0) move(i / 100f)
    assertEquals(listOf(1, 2, 3, 4, 5, 4, 3, 2, 1, 0), seen)
  }
}

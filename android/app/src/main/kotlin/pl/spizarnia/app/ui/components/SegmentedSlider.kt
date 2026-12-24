package pl.spizarnia.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.ui.theme.InterFamily
import pl.spizarnia.app.ui.theme.OnAccentDark
import pl.spizarnia.app.ui.theme.TextPrimary
import pl.spizarnia.app.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.roundToInt

private val SegmentGap = 2.dp

/** How much the white tile grows on every side while a finger holds it. */
private val HeldGrowth = 5.dp

/** How much larger the label gets on the held tile. */
private const val HeldTextGrowth = 0.16f

/**
 * Where the segments of a bar lie, in pixels, when they share [width] by [weights] with [gap] between
 * them. A "place" is a segment index that may stand between two segments: 1.5 is halfway from the
 * second to the third.
 */
internal class SegmentSlots(weights: List<Float>, width: Float, gap: Float) {
  private val lefts = FloatArray(weights.size)
  private val rights = FloatArray(weights.size)

  init {
    val perWeight = (width - gap * (weights.size - 1)).coerceAtLeast(0f) / weights.sum()
    var x = 0f
    for (i in weights.indices) {
      lefts[i] = x
      rights[i] = x + weights[i] * perWeight
      x = rights[i] + gap
    }
  }

  private fun centre(i: Int) = (lefts[i] + rights[i]) / 2f

  /** The place whose middle is at [x]; the first and the last segment are the ends. */
  fun placeAt(x: Float): Float {
    for (i in 0 until lefts.lastIndex) {
      val from = centre(i)
      val to = centre(i + 1)
      if (x < to) return i + ((x - from) / (to - from)).coerceAtLeast(0f)
    }
    return lefts.lastIndex.toFloat()
  }

  fun left(place: Float) = between(lefts, place)
  fun right(place: Float) = between(rights, place)

  private fun between(edges: FloatArray, place: Float): Float {
    val at = place.coerceIn(0f, edges.lastIndex.toFloat())
    val i = at.toInt().coerceAtMost(edges.lastIndex)
    val next = (i + 1).coerceAtMost(edges.lastIndex)
    return edges[i] + (edges[next] - edges[i]) * (at - i)
  }
}

/**
 * The segment a finger at [place] chooses when [current] is chosen now. It has to go a little past the
 * middle between two segments, so a finger resting there does not make the choice (and the vibration)
 * flicker.
 */
internal fun segmentUnderFinger(current: Int, place: Float): Int =
  if (current >= 0 && abs(place - current) <= 0.58f) current else place.roundToInt()

/**
 * [SegmentedTabBar] whose white tile can also be dragged: it follows the finger, grows a little while
 * held, and the phone ticks at every change. [onSelect] is called at once on each change, not at the end
 * of the drag, so it must be cheap. A [selectedIndex] of -1 shows no tile.
 */
@Composable
fun SegmentedSlider(
  items: List<String>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier
) {
  val haptics = LocalHapticFeedback.current
  val currentIndex by rememberUpdatedState(selectedIndex)
  val currentOnSelect by rememberUpdatedState(onSelect)
  val weights = remember(items) { items.map { it.length + 4f } }

  var fingerPlace by remember { mutableStateOf<Float?>(null) }
  var held by remember { mutableStateOf(false) }

  // Tight under the finger, softer when it glides to a segment by itself.
  val place = animateFloatAsState(
    targetValue = fingerPlace ?: selectedIndex.coerceAtLeast(0).toFloat(),
    animationSpec = if (fingerPlace != null) spring(stiffness = Spring.StiffnessHigh)
    else spring(dampingRatio = 0.8f, stiffness = 600f),
    label = "segmentPlace"
  )
  val lift = animateFloatAsState(
    targetValue = if (held) 1f else 0f,
    animationSpec = spring(dampingRatio = 0.6f, stiffness = 700f),
    label = "segmentLift"
  )

  // The vibration goes through the system, so it stays silent for people who turned touch feedback off.
  // VirtualKey, not SegmentTick: that one exists only from Android 14 on.
  fun choose(index: Int) {
    haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
    currentOnSelect(index)
  }

  Box(
    modifier = modifier
      .fillMaxWidth()
      .background(LocalControlColor.current, AppShapes.Control)
      .padding(4.dp)
      .pointerInput(weights) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          val slots = SegmentSlots(weights, size.width.toFloat(), SegmentGap.toPx())
          var chosen = currentIndex
          held = slots.placeAt(down.position.x).roundToInt() == chosen
          fun follow(x: Float) {
            val at = slots.placeAt(x)
            fingerPlace = at
            val next = segmentUnderFinger(chosen, at)
            if (next != chosen) {
              chosen = next
              choose(next)
            }
          }
          try {
            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
            if (start != null) {
              held = true
              follow(start.position.x)
              horizontalDrag(start.id) { change ->
                follow(change.position.x)
                change.consume()
              }
            }
          } finally {
            held = false
            fingerPlace = null
          }
        }
      }
  ) {
    SegmentLabels(items, weights, TextSecondary) { index ->
      Modifier.selectable(
        selected = index == selectedIndex,
        interactionSource = null,
        indication = null,
        role = Role.Tab
      ) { if (index != selectedIndex) choose(index) }
    }
    if (selectedIndex >= 0 || fingerPlace != null) {
      // The same labels again in dark, seen only through the white tile: a letter changes colour exactly
      // where the edge of the tile passes over it.
      val tile = remember { Path() }
      SegmentLabels(
        items = items,
        weights = weights,
        color = OnAccentDark,
        modifier = Modifier
          .clearAndSetSemantics { }
          .drawWithContent {
            val slots = SegmentSlots(weights, size.width, SegmentGap.toPx())
            val grow = HeldGrowth.toPx() * lift.value
            tile.rewind()
            tile.addRoundRect(
              RoundRect(
                left = slots.left(place.value) - grow,
                top = -grow,
                right = slots.right(place.value) + grow,
                bottom = size.height + grow,
                cornerRadius = CornerRadius(10.dp.toPx() + grow)
              )
            )
            drawPath(tile, TextPrimary)
            clipPath(tile) { this@drawWithContent.drawContent() }
          }
      ) {
        Modifier.graphicsLayer {
          scaleX = 1f + HeldTextGrowth * lift.value
          scaleY = scaleX
        }
      }
    }
  }
}

@Composable
private fun SegmentLabels(
  items: List<String>,
  weights: List<Float>,
  color: Color,
  modifier: Modifier = Modifier,
  segment: (Int) -> Modifier
) {
  Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SegmentGap)) {
    items.forEachIndexed { index, label ->
      Box(
        modifier = Modifier
          .weight(weights[index])
          .height(44.dp)
          .then(segment(index))
          .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = label,
          fontFamily = InterFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = 14.sp,
          color = color,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

package pl.spizarnia.app.ui.components

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import pl.spizarnia.app.ui.theme.AccentGreen
import pl.spizarnia.app.ui.theme.TextPrimary

/** How full the jar is (0..1) and how visible what is in it (0..1). */
internal class JarFill(val level: Float, val alpha: Float)

/** The rounded square inside the jar when it is full, in the icon's 108 units. */
private const val FULL_HEIGHT = 26f

/** How much of it the logo shows: its green block is 15 units high. */
internal const val LOGO_LEVEL = 15f / FULL_HEIGHT

/** The system takes its splash screen off a moment after this one is drawn: until then, no movement. */
private const val STILL_MS = 400f
private const val FIRST_RISE_MS = 800f
private const val RISE_MS = 1500f
private const val FULL_MS = 250f
private const val FADE_MS = 300f
private const val EMPTY_MS = 150f

/** 0..1 to 0..1, starting and stopping gently. */
private fun ease(t: Float): Float = (1f - cos(PI.toFloat() * t)) / 2f

/**
 * The jar [ms] after the screen appeared: it fills up, what is in it fades away, and it fills again.
 * It starts as the logo itself, part-way full and still, so nothing jumps when the system's splash
 * screen, which shows the logo, hands over.
 */
internal fun jarFillAt(ms: Long): JarFill {
  if (ms < STILL_MS) return JarFill(level = LOGO_LEVEL, alpha = 1f)
  val first = (ms - STILL_MS) / FIRST_RISE_MS
  if (first < 1f) return JarFill(level = LOGO_LEVEL + (1f - LOGO_LEVEL) * ease(first), alpha = 1f)

  // Full from here on: what follows repeats, full - gone - empty - rising.
  val t = (ms - STILL_MS - FIRST_RISE_MS) % (FULL_MS + FADE_MS + EMPTY_MS + RISE_MS)
  return when {
    t < FULL_MS -> JarFill(level = 1f, alpha = 1f)
    t < FULL_MS + FADE_MS -> JarFill(level = 1f, alpha = 1f - (t - FULL_MS) / FADE_MS)
    t < FULL_MS + FADE_MS + EMPTY_MS -> JarFill(level = 0f, alpha = 0f)
    else -> JarFill(level = ease((t - FULL_MS - FADE_MS - EMPTY_MS) / RISE_MS), alpha = 1f)
  }
}

/**
 * What stands on screen until the kitchen is loaded: the jar on black, exactly as big and exactly
 * where the system's splash screen draws it (`values-v31/themes.xml`: the launcher icon's 108 units
 * over 288 dp, in the middle of the window), and filling, so that a long first start does not look
 * like a frozen one.
 */
@Composable
fun LoadingScreen(modifier: Modifier = Modifier) {
  var elapsed by remember { mutableLongStateOf(0L) }
  LaunchedEffect(Unit) {
    // Frame time, not an Animatable: with animations switched off in the system the jar still fills,
    // because here the movement is the message.
    val start = withInfiniteAnimationFrameMillis { it }
    while (true) withInfiniteAnimationFrameMillis { elapsed = it - start }
  }
  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color.Black)
      .semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate },
    contentAlignment = Alignment.Center
  ) {
    val inside = remember { Path() }
    // The numbers are those of drawable/ic_launcher_foreground.xml.
    Canvas(Modifier.requiredSize(288.dp)) {
      val s = size.minDimension / 108f
      drawRoundRect(TextPrimary, Offset(40f * s, 30f * s), Size(28f * s, 7f * s), CornerRadius(3f * s))
      drawRoundRect(
        TextPrimary, Offset(35f * s, 40f * s), Size(38f * s, 38f * s), CornerRadius(10f * s),
        style = Stroke(3.5f * s)
      )
      val fill = jarFillAt(elapsed)
      if (fill.alpha <= 0f || fill.level <= 0f) return@Canvas
      val corner = CornerRadius(5f * s)
      inside.rewind()
      inside.addRoundRect(RoundRect(Rect(Offset(41f * s, 46f * s), Size(26f * s, FULL_HEIGHT * s)), corner))
      clipPath(inside) {
        val height = FULL_HEIGHT * fill.level
        // Never lower than its two corners: near the bottom the block sinks under the edge instead.
        drawRoundRect(
          AccentGreen, Offset(41f * s, (72f - height) * s), Size(26f * s, max(height, 10f) * s), corner,
          alpha = fill.alpha
        )
      }
    }
  }
}

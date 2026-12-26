package pl.spizarnia.app.ui.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.offset
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pl.spizarnia.app.ui.SnackbarMessage
import pl.spizarnia.app.ui.theme.AccentGreen
import pl.spizarnia.app.ui.theme.InterFamily
import pl.spizarnia.app.ui.theme.LineRegular
import pl.spizarnia.app.ui.theme.ManropeFamily
import pl.spizarnia.app.ui.theme.TextPrimary
import pl.spizarnia.app.ui.theme.TextTertiary

/** How long an undo offer stays up; the ring counts 5 … 1 over it. */
private const val UNDO_DURATION_MS = 4_500L

/** How long a plain information message stays up. */
private const val INFO_DURATION_MS = 2_600L

/** The most a message is stretched for somebody who needs longer to reach it. */
private const val LONGEST_DURATION_MS = 30_000L

private val ToastSurface = Color(0xFF2A2A2A)

private class LastMessage {
  var value: SnackbarMessage? = null
}

/**
 * Bottom toast in the manner of Telegram's "chat deleted · Undo": it sits just above the bottom
 * navigation or the screen's sticky button, counts down on a ring, and goes away on its own, on the
 * cross, or when swiped sideways or down.
 *
 * The countdown is a plain coroutine on [SystemClock.uptimeMillis], not Material's
 * `SnackbarHostState`: with an accessibility service on, Android stretches a snackbar that has an
 * action to "until dismissed", which is how the old undo bar got stuck at the top of the screen.
 */
@Composable
fun UndoToastOverlay(
  event: SnackbarMessage?,
  onDismiss: () -> Unit,
  closeContentDescription: String,
  modifier: Modifier = Modifier
) {
  // Keep drawing the last message while it animates out. A plain holder, not state: it only ever
  // changes together with [event], which already recomposes this function.
  val last = remember { LastMessage() }
  if (event != null) last.value = event

  AnimatedVisibility(
    visible = event != null,
    enter = slideInVertically { it / 2 } + fadeIn(),
    exit = slideOutVertically { it / 2 } + fadeOut(),
    modifier = modifier
  ) {
    val msg = last.value ?: return@AnimatedVisibility
    UndoToastCard(
      message = msg,
      isActive = event?.id == msg.id,
      onDismiss = onDismiss,
      closeContentDescription = closeContentDescription
    )
  }
}

@Composable
private fun UndoToastCard(
  message: SnackbarMessage,
  isActive: Boolean,
  onDismiss: () -> Unit,
  closeContentDescription: String
) {
  val currentOnDismiss by rememberUpdatedState(onDismiss)
  val hasAction = message.actionLabel != null
  val base = if (hasAction) UNDO_DURATION_MS else INFO_DURATION_MS
  // With a screen reader or "time to take action" set on the phone, but never "until dismissed".
  val total = LocalAccessibilityManager.current
    ?.calculateRecommendedTimeoutMillis(base, containsIcons = false, containsText = true, containsControls = hasAction)
    ?.coerceIn(base, LONGEST_DURATION_MS) ?: base
  var remainingMs by remember(message.id) { mutableLongStateOf(total) }

  LaunchedEffect(message.id, isActive) {
    if (!isActive) return@LaunchedEffect
    val start = SystemClock.uptimeMillis()
    while (true) {
      val left = (total - (SystemClock.uptimeMillis() - start)).coerceAtLeast(0L)
      remainingMs = left
      if (left == 0L) break
      delay(32L)
    }
    currentOnDismiss()
  }

  val density = LocalDensity.current
  val sideDismissPx = with(density) { 72.dp.toPx() }
  val downDismissPx = with(density) { 28.dp.toPx() }
  val dragX = remember(message.id) { Animatable(0f) }
  val dragY = remember(message.id) { Animatable(0f) }
  val scope = rememberCoroutineScope()
  val shape = AppShapes.Control

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .offset { IntOffset(dragX.value.roundToInt(), dragY.value.roundToInt()) }
      .graphicsLayer {
        val fade = maxOf(abs(dragX.value) / (sideDismissPx * 2f), dragY.value / (downDismissPx * 3f))
        alpha = (1f - fade).coerceIn(0.25f, 1f)
      }
      .shadow(8.dp, shape)
      .clip(shape)
      .background(ToastSurface)
      .border(1.dp, LineRegular, shape)
      .pointerInput(message.id) {
        detectDragGestures(
          onDrag = { change, amount ->
            change.consume()
            scope.launch {
              dragX.snapTo(dragX.value + amount.x)
              dragY.snapTo((dragY.value + amount.y).coerceAtLeast(0f))
            }
          },
          onDragEnd = {
            if (abs(dragX.value) > sideDismissPx || dragY.value > downDismissPx) {
              currentOnDismiss()
            } else {
              scope.launch { dragX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
              scope.launch { dragY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
            }
          },
          onDragCancel = {
            scope.launch { dragX.animateTo(0f, tween(150)) }
            scope.launch { dragY.animateTo(0f, tween(150)) }
          }
        )
      }
      .heightIn(min = 52.dp)
      .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    if (hasAction) {
      CountdownRing(
        fraction = remainingMs.toFloat() / total.toFloat(),
        seconds = ceil(remainingMs / 1000.0).toInt().coerceAtLeast(1)
      )
    }
    Text(
      text = message.text,
      fontFamily = InterFamily,
      fontSize = 14.sp,
      fontWeight = FontWeight.Medium,
      color = TextPrimary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }
    )
    if (message.actionLabel != null) {
      Box(
        modifier = Modifier
          .clip(AppShapes.Inner)
          .clickable {
            message.onAction?.invoke()
            currentOnDismiss()
          }
          .heightIn(min = 44.dp)
          .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = message.actionLabel,
          fontFamily = InterFamily,
          fontSize = 14.sp,
          fontWeight = FontWeight.Bold,
          color = AccentGreen,
          maxLines = 1
        )
      }
    }
    Box(
      modifier = Modifier
        .size(44.dp)
        .clip(CircleShape)
        .clickable { currentOnDismiss() },
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = SpizarniaIcons.Close,
        contentDescription = closeContentDescription,
        tint = TextTertiary,
        modifier = Modifier.size(16.dp)
      )
    }
  }
}

/** 26 dp ring that empties clockwise from 12 o'clock, with the whole seconds left in the middle. */
@Composable
private fun CountdownRing(fraction: Float, seconds: Int) {
  Box(modifier = Modifier.size(26.dp), contentAlignment = Alignment.Center) {
    Canvas(modifier = Modifier.size(26.dp)) {
      val stroke = 2.5.dp.toPx()
      val inset = stroke / 2f
      val arcSize = Size(size.width - stroke, size.height - stroke)
      drawCircle(
        color = LineRegular,
        radius = (size.minDimension - stroke) / 2f,
        style = Stroke(width = stroke)
      )
      drawArc(
        color = AccentGreen,
        startAngle = -90f,
        sweepAngle = 360f * fraction.coerceIn(0f, 1f),
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = arcSize,
        style = Stroke(width = stroke, cap = StrokeCap.Round)
      )
    }
    Text(
      text = seconds.toString(),
      fontFamily = ManropeFamily,
      fontSize = 12.sp,
      fontWeight = FontWeight.ExtraBold,
      color = TextPrimary,
      maxLines = 1
    )
  }
}

package pl.spizarnia.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.ui.theme.InterFamily
import pl.spizarnia.app.ui.theme.BgInput
import pl.spizarnia.app.ui.theme.StateDanger
import pl.spizarnia.app.ui.theme.TextSecondary
import kotlin.math.roundToInt

/** Space between the delete pill and the row sliding off it, so the row's photo never touches it. */
private val SwipeDeleteGap = 8.dp

private val SwipeArmed = Color(0xFF303030)

/** Side padding the label needs inside the pill before it is shown at all. */
private val SwipeDeleteLabelPadding = 10.dp

/** Extra width over which the label fades in, so it never pops in at full strength. */
private val SwipeDeleteLabelFade = 14.dp

/**
 * The "delete" pill revealed under a row swiped to the right, [revealedPx] wide minus a small
 * gap. The trash icon sits centred; the label appears under it only once the pill is wide enough
 * to show it whole, so it is never cut to "U". Put it in the row's Box with
 * `Modifier.matchParentSize()`, under the sliding foreground.
 */
@Composable
fun SwipeDeleteReveal(
  revealedPx: Float,
  progress: Float,
  label: String,
  modifier: Modifier = Modifier
) {
  val density = LocalDensity.current
  val pillPx = revealedPx - with(density) { SwipeDeleteGap.toPx() }
  if (pillPx < 1f) return

  // Grey while you pull; the red label arrives with the point of no return.
  val bg = lerp(BgInput, SwipeArmed, progress)
  val fg = if (progress >= 1f) StateDanger else TextSecondary

  Box(modifier) {
    Box(
      modifier = Modifier
        .fillMaxHeight()
        .width(with(density) { pillPx.toDp() })
        .clip(AppShapes.Control)
        .background(bg)
    ) {
      Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
          Icon(
            imageVector = SpizarniaIcons.Trash,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(18.dp)
          )
          Text(
            text = label,
            fontFamily = InterFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            softWrap = false
          )
        }
      ) { measurables, constraints ->
        val icon = measurables[0].measure(Constraints())
        val text = measurables[1].measure(Constraints())
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val spacing = 3.dp.roundToPx()
        val needed = text.width + 2 * SwipeDeleteLabelPadding.roundToPx()
        // 0 while the label would be clipped, 1 once it has room to spare.
        val reveal = if (icon.height + spacing + text.height > h) 0f
        else ((w - needed) / SwipeDeleteLabelFade.toPx()).coerceIn(0f, 1f)

        layout(w, h) {
          val centredY = (h - icon.height) / 2
          val stackTop = (h - (icon.height + spacing + text.height)) / 2
          val iconY = (centredY + (stackTop - centredY) * reveal).roundToInt()
          icon.place((w - icon.width) / 2, iconY)
          if (reveal > 0f) {
            text.placeWithLayer((w - text.width) / 2, iconY + icon.height + spacing) { alpha = reveal }
          }
        }
      }
    }
  }
}

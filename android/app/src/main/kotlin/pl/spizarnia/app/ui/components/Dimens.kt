package pl.spizarnia.app.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The only sizes a screen should need. A new size is a decision to make here, not in a screen. */
object Dims {
  /** Side margin of every screen, header, sheet and bottom bar. */
  val Screen = 20.dp

  /** Space below the last row of a tab, so the navigation bar never covers it; the system's own bar is under that. */
  val TabBottom: Dp
    @Composable get() = BottomNav + 13.dp + systemBarBottom()

  /** The navigation bar with its line, without the system inset below it. */
  val BottomNav = 71.dp

  /** A [BottomActionBar] with one button, without the system inset. */
  val ActionBar = 77.dp

  /** Cooking mode only: hands are busy and the phone lies at arm's length. */
  val ButtonLarge = 64.dp

  /** Main and secondary buttons, input fields. */
  val Button = 52.dp

  /** Buttons inside a dialog or a card, round icon buttons, the "+" on a tile. */
  val ButtonSmall = 44.dp

  /** Something you tap to choose. */
  val Chip = 36.dp

  /** Something you only read. */
  val Pill = 30.dp

  /** A dish in any list. */
  val DishPhoto = 88.dp

  /** A product in any list. */
  val ProductPhoto = 44.dp
}

/** Height of the system's bar at the bottom: three buttons are twice as tall as the gesture line. */
@Composable
fun systemBarBottom(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

object AppShapes {
  val Badge = RoundedCornerShape(8.dp)
  val Inner = RoundedCornerShape(10.dp)
  val Control = RoundedCornerShape(14.dp)
  val Card = RoundedCornerShape(20.dp)
  val Pill = CircleShape
}

/**
 * Lets a scrolling strip of chips run to both edges of the screen from inside a list that has side
 * margins, so the last chip is cut by the screen, not in the middle of nowhere. Give the strip
 * `contentPadding = PaddingValues(horizontal = Dims.Screen)`.
 */
fun Modifier.edgeToEdge(margin: Dp = Dims.Screen): Modifier = layout { measurable, constraints ->
  val extra = margin.roundToPx() * 2
  val width = constraints.maxWidth + extra
  val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
  layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}

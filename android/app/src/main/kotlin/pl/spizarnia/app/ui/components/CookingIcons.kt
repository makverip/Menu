package pl.spizarnia.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Icons of the visual cooking mode: one per step action and per kitchen tool of content/schema/vocab.json,
 * plus the few fixed ones the screen needs. Same style as [SpizarniaIcons]: 24x24 viewport, white strokes of
 * 1.75 that the caller tints (a few vector paths each, no fills), rounded corners. Drawn from scratch.
 */
object CookingIcons {

  /** Icon for a step action id from vocab "actions"; a generic one for unknown ids. */
  fun action(id: String): ImageVector = named(actionIconName(id))

  /** Icon for a kitchen tool id from vocab "tools"; a generic utensil for unknown ids. */
  fun tool(id: String): ImageVector = named(toolIconName(id))

  /** One flame; the screen draws it 1-3 times for low / medium / high heat. */
  val Flame: ImageVector get() = named("flame")
  val Oven: ImageVector get() = named("oven")
  /** Stopwatch. */
  val Timer: ImageVector get() = named("timer")
  /** Bell: the timer has finished. */
  val TimerDone: ImageVector get() = named("timer_done")
  /** Checklist (mise en place). */
  val Ingredients: ImageVector get() = named("ingredients")
  val Servings: ImageVector get() = named("servings")
  /** Hourglass: the step runs in the background. */
  val Background: ImageVector get() = named("background")
  /** Read the step aloud. */
  val SpeakerOn: ImageVector get() = named("speaker_on")

  internal const val GENERIC_ACTION = "generic_action"
  internal const val GENERIC_TOOL = "generic_tool"

  /** Name of the drawing used for an action id, [GENERIC_ACTION] when the id has none. */
  internal fun actionIconName(id: String): String = ACTION_ICONS[id] ?: GENERIC_ACTION

  /** Name of the drawing used for a tool id, [GENERIC_TOOL] when the id has none. */
  internal fun toolIconName(id: String): String = TOOL_ICONS[id] ?: GENERIC_TOOL

  internal val actionIds: Set<String> get() = ACTION_ICONS.keys
  internal val toolIds: Set<String> get() = TOOL_ICONS.keys
  internal fun iconByName(name: String): ImageVector = named(name)
  internal val iconNames: Set<String> get() = PATHS.keys

  private val cache = HashMap<String, ImageVector>()

  private fun named(name: String): ImageVector = synchronized(cache) {
    cache.getOrPut(name) { linearIcon(name, PATHS.getValue(name)) }
  }

  private fun linearIcon(name: String, svgPaths: List<String>): ImageVector {
    val builder = ImageVector.Builder(
      name = name,
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f
    )
    for (d in svgPaths) {
      builder.addPath(
        pathData = PathParser().parsePathString(d).toNodes(),
        fill = null,
        stroke = SolidColor(Color.White),
        strokeLineWidth = 1.75f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round
      )
    }
    return builder.build()
  }

  private val ACTION_ICONS = mapOf(
    "prep" to "prep",
    "wash" to "wash",
    "peel" to "peel",
    "chop" to "chop",
    "slice" to "slice",
    "dice" to "dice",
    "mix" to "mix",
    "whisk" to "whisk",
    "knead" to "knead",
    "roll" to "roll",
    "shape" to "shape",
    "coat" to "coat",
    "marinate" to "marinate",
    "soak" to "soak",
    "season" to "season",
    "spread" to "spread",
    "assemble" to "assemble",
    "pour" to "pour",
    "fry" to "fry",
    "saute" to "saute",
    "stew" to "stew",
    "boil" to "boil",
    "simmer" to "simmer",
    "blanch" to "blanch",
    "steam" to "steam",
    "roast" to "roast",
    "grill" to "grill",
    "toast" to "toast",
    "mash" to "mash",
    "drain" to "drain",
    "cool" to "cool",
    "rest" to "rest",
    "serve" to "serve",
    "grate" to "grate",
    "bake" to "oven",
    "blend" to "blender"
  )

  private val TOOL_ICONS = mapOf(
    "pan" to "pan",
    "pot" to "pot",
    "saucepan" to "saucepan",
    "wok" to "wok",
    "grill_pan" to "grill_pan",
    "baking_tray" to "baking_tray",
    "baking_dish" to "baking_dish",
    "cake_tin" to "cake_tin",
    "bowl" to "bowl",
    "cutting_board" to "cutting_board",
    "sieve" to "sieve",
    "whisk" to "whisk",
    "blender" to "blender",
    "mixer" to "mixer",
    "toaster" to "toaster",
    "microwave" to "microwave",
    "multicooker" to "multicooker",
    "air_fryer" to "air_fryer",
    "oven" to "oven",
    "grater" to "grate"
  )

  // Strokes only. A "M x y h.01" subpath is a dot (round cap).
  private val PATHS: Map<String, List<String>> = mapOf(
    "generic_action" to listOf(
      "M7 15H17V17.56Q17 19 15.56 19H8.44Q7 19 7 17.56z",
      "M7 15C5 15 3.5 13.5 3.5 11.3C3.5 10.03 4.11 9.04 5.01 8.46Q6.8 7.9 7.63 6.22C8.43 5.19 9.65 4.5 11 4.5C11.74 4.5 12.48 4.72 13.06 5.12Q13.6 5.6 14.24 5.27C14.7 5.09 15.17 5 15.5 5C17.8 5 20.5 6.5 20.5 9.5C20.5 12.5 18.5 15 17 15"
    ),
    "generic_tool" to listOf(
      "M6 3V9A2.5 2.5 0 0 0 11 9V3",
      "M8.5 3V21",
      "M17 21V6Q17 3 14.77 4.93C14.06 6.07 13.67 7.57 13.55 9.24Q13.5 10.5 14.76 10.5H17"
    ),
    "prep" to listOf(
      "M5.1 14H18.9Q20.5 14 20.28 15.58C19.41 18.69 16.03 21 12 21C7.97 21 4.59 18.69 3.72 15.58Q3.5 14 5.1 14z",
      "M12 11V5",
      "M12 8C9.99 8 8.95 7.03 8.62 5.62Q8.5 4.5 9.62 4.62C11.3 5.01 12 6.33 12 8z",
      "M12 9C12 6.99 12.97 5.95 14.38 5.62Q15.5 5.5 15.38 6.62C14.99 8.3 13.67 9 12 9z"
    ),
    "wash" to listOf(
      "M3 6H12A3 3 0 0 1 15 9V11",
      "M12.5 11H17.5",
      "M14.1 15.71C13.38 16.72 13 17.44 13 18.1A2 2 0 0 0 17 18.1C17 17.44 16.62 16.72 15.9 15.71Q15 14.5 14.1 15.71z",
      "M7 15h.01M5 19h.01M9 20h.01"
    ),
    "peel" to listOf(
      "M15 14a6 6 0 1 0-12 0 6 6 0 0 0 12 0z",
      "M13 9c2-4 7-4 7 0s-5 3-4 8"
    ),
    "chop" to listOf(
      "M4.26 17.5H19.74Q21 17.5 21 18.76V19.74Q21 21 19.74 21H4.26Q3 21 3 19.74V18.76Q3 17.5 4.26 17.5z",
      "M7 5H12Q15 5 15 8V11Q15 14 12 14H7Q4 14 4 11V8Q4 5 7 5z",
      "M15 8H19.92Q21 8 21 9.08V9.92Q21 11 19.92 11H15z",
      "M7.5 8.5h.01",
      "M17 14.5V16"
    ),
    "slice" to listOf(
      "M5 6a3 6 0 0 0 0 12 3 6 0 0 0 0-12z",
      "M5 6h11",
      "M5 18h11",
      "M16 6a3 6 0 0 1 0 12",
      "M9 6.5v11",
      "M12.5 6.2v11.6"
    ),
    "dice" to listOf(
      "M14.62 4.47L19.5 7.2V13.8Q19.5 16.8 16.88 18.27L12 21L7.12 18.27Q4.5 16.8 4.5 13.8V7.2L9.38 4.47Q12 3 14.62 4.47z",
      "M4.5 7.2L12 11.5L19.5 7.2",
      "M12 11.5V21"
    ),
    "grate" to listOf(
      "M10.88 3H13.12Q16 3 16.7 5.79L19.77 18.09Q20.5 21 17.5 21H6.5Q3.5 21 4.23 18.09L7.3 5.79Q8 3 10.88 3z",
      "M10 3A2 2 0 0 1 14 3",
      "M9.5 9H10.5M13.5 9H14.5M8 13H9M11.5 13H12.5M15 13H16M7 17H8M10.5 17H11.5M14 17H15M17.5 17H17"
    ),
    "mix" to listOf(
      "M5.3 13H18.7Q20.5 13 20.23 14.77C19.27 17.78 15.95 20 12 20C8.05 20 4.73 17.78 3.77 14.77Q3.5 13 5.3 13z",
      "M17 3L12 14",
      "M7 16C9 17.5 13 17.5 15 16"
    ),
    "whisk" to listOf(
      "M12 2.5v6",
      "M12 8.5c-5.5 3.5-5 10.5 0 12.5 5-2 5.5-9 0-12.5z",
      "M12 8.5c-2 4-2 8 0 12.5",
      "M12 8.5c2 4 2 8 0 12.5"
    ),
    "knead" to listOf(
      "M2.5 20.5H21.5",
      "M3.5 20.5C2.5 16.5 5.5 14 8.5 14H15.5C18.5 14 21.5 16.5 20.5 20.5",
      "M6.5 10.5H17.5",
      "M12 2.5V7",
      "M9.5 5L12 7.5L14.5 5"
    ),
    "roll" to listOf(
      "M3 9H7",
      "M8.44 7H15.56Q17 7 17 8.44V9.56Q17 11 15.56 11H8.44Q7 11 7 9.56V8.44Q7 7 8.44 7z",
      "M17 9H21",
      "M3 16.5C6 18 8 15 12 16.5C16 18 18 18 21 16.5",
      "M4 20H20"
    ),
    "shape" to listOf(
      "M3 16C3 11 7 7.5 12 7.5C17 7.5 21 11 21 16z",
      "M3 16V18M6.5 16V18M10 16V18M14 16V18M17.5 16V18M21 16V18",
      "M9 12C10 10.5 11 10 13 10"
    ),
    "coat" to listOf(
      "M5 14C5 10 8.5 7 12.5 7C16.5 7 19 10 19 13C19 16 15.5 19 11 19C6.5 19 5 17 5 14z",
      "M3 5h.01M7 3h.01M11 4h.01M21 6h.01M19 3h.01M3 20h.01M21 19h.01M15 21h.01"
    ),
    "marinate" to listOf(
      "M5 5V17.4Q5 21 8.6 21H15.4Q19 21 19 17.4V5",
      "M4 5H20",
      "M5 13C7 11.5 8 14.5 10 13C12 11.5 13 14.5 15 13C17 11.5 18 13 19 13",
      "M9 8.5h.01M14 9h.01"
    ),
    "soak" to listOf(
      "M5.3 11H18.7Q20.5 11 20.29 12.78C19.43 16.34 16.04 19 12 19C7.96 19 4.57 16.34 3.71 12.78Q3.5 11 5.3 11z",
      "M7 15C8.5 13.5 9.5 16.5 11 15C12.5 13.5 13.5 16.5 15 15C16.5 13.5 16.5 14.5 17 14.5",
      "M8.3 6.43C7.77 7.18 7.5 7.71 7.5 8.3A1.5 1.5 0 0 0 10.5 8.3C10.5 7.71 10.23 7.18 9.7 6.43Q9 5.5 8.3 6.43z",
      "M15 4.5h.01M16.5 7h.01"
    ),
    "season" to listOf(
      "M7 18.4V12L7.64 10.72Q8 10 8.8 10H15.2Q16 10 16.36 10.72L17 12V18.4Q17 21.2 14.2 21.2H9.8Q7 21.2 7 18.4z",
      "M9 10V8A3 3 0 0 1 15 8V10",
      "M11 8h.01M13 8h.01",
      "M3 4h.01M6 2.5h.01M2.5 8h.01M20 4h.01M17.5 2.5h.01M21 8h.01"
    ),
    "spread" to listOf(
      "M6 17V11.56Q6 10 4.57 9.47C3.9 8.9 3.5 7.95 3.5 7C3.5 5 5.5 4 8 4H16C18.5 4 20.5 5 20.5 7C20.5 7.95 20.1 8.9 19.43 9.47Q18 10 18 11.56V17Q18 20 15 20H9Q6 20 6 17z",
      "M8.5 13.5C10.5 12 13.5 12 15.5 13.5",
      "M12 21L20.5 12.5"
    ),
    "assemble" to listOf(
      "M14.74 4.72L18.26 6.28Q21 7.5 18.26 8.72L14.74 10.28Q12 11.5 9.26 10.28L5.74 8.72Q3 7.5 5.74 6.28L9.26 4.72Q12 3.5 14.74 4.72z",
      "M3 12L9.26 14.78Q12 16 14.74 14.78L21 12",
      "M3 16.5L9.26 19.28Q12 20.5 14.74 19.28L21 16.5"
    ),
    "pour" to listOf(
      "M8 5H12.73Q14 5 14.9 5.9L15.6 6.6Q16.5 7.5 16.5 8.77V18A2 2 0 0 1 14.5 20H7A2 2 0 0 1 5 18V8Q5 5 8 5z",
      "M5 8H3.72Q3 8 3 8.72V14.28Q3 15 3.72 15H5",
      "M18.5 8C20 10 20 14 20 17",
      "M17 20H22"
    ),
    "fry" to listOf(
      "M3.36 13H15.64Q16 13 16 13.36V14A5 5 0 0 1 11 19H8A5 5 0 0 1 3 14V13.36Q3 13 3.36 13z",
      "M16 14H21.5",
      "M6 9.5L4.5 7M10 9V6M14 9.5L15.5 7"
    ),
    "saute" to listOf(
      "M3.18 15H14.82Q15 15 15 15.18V15.5A4.5 4.5 0 0 1 10.5 20H7.5A4.5 4.5 0 0 1 3 15.5V15.18Q3 15 3.18 15z",
      "M15 16H21",
      "M5 11C6.5 6.5 12.5 5.5 16 10",
      "M16 10L16.5 6.5M16 10L12.5 9.5"
    ),
    "stew" to listOf(
      "M5 12H19V17A3 3 0 0 1 16 20H8A3 3 0 0 1 5 17z",
      "M5 12C5 8.5 8 6.5 12 6.5C16 6.5 19 8.5 19 12",
      "M12 6.5V4.5",
      "M3 14H5M19 14H21",
      "M9 3C8.3 3.8 9.7 4.3 9 5"
    ),
    "boil" to listOf(
      "M5.8 12H18.2Q20 12 20 13.8V17A3 3 0 0 1 17 20H7A3 3 0 0 1 4 17V13.8Q4 12 5.8 12z",
      "M2 14H4M20 14H22",
      "M11 7A2 2 0 1 0 7 7A2 2 0 0 0 11 7z",
      "M16 5.5A1.5 1.5 0 1 0 13 5.5A1.5 1.5 0 0 0 16 5.5z",
      "M17.5 9A1 1 0 1 0 15.5 9A1 1 0 0 0 17.5 9z"
    ),
    "simmer" to listOf(
      "M5.8 12H18.2Q20 12 20 13.8V17A3 3 0 0 1 17 20H7A3 3 0 0 1 4 17V13.8Q4 12 5.8 12z",
      "M2 14H4M20 14H22",
      "M8 8h.01M12 6h.01M16 8h.01M12 9.5h.01"
    ),
    "blanch" to listOf(
      "M19 9A4.5 4.5 0 1 0 10 9A4.5 4.5 0 0 0 19 9z",
      "M12.5 12.5L4 21",
      "M12.5 8h.01M15 6.5h.01M14.5 10.5h.01M17 9h.01M15.5 8.5h.01"
    ),
    "steam" to listOf(
      "M5.72 15H18.28Q19 15 19 15.72V17A3 3 0 0 1 16 20H8A3 3 0 0 1 5 17V15.72Q5 15 5.72 15z",
      "M6.5 15V12.44Q6.5 11 7.94 11H16.06Q17.5 11 17.5 12.44V15",
      "M9 8.5C8 7.5 10 6.5 9 5M12 8.5C11 7.5 13 6.5 12 5M15 8.5C14 7.5 16 6.5 15 5"
    ),
    "oven" to listOf(
      "M7 3H17Q21 3 21 7V17Q21 21 17 21H7Q3 21 3 17V7Q3 3 7 3z",
      "M3 8H21",
      "M7 5.5h.01M11 5.5h.01",
      "M8.66 11.5H15.34Q17.5 11.5 17.5 13.66V15.34Q17.5 17.5 15.34 17.5H8.66Q6.5 17.5 6.5 15.34V13.66Q6.5 11.5 8.66 11.5z"
    ),
    "roast" to listOf(
      "M20 8.5A5.5 5.5 0 1 0 9 8.5A5.5 5.5 0 0 0 20 8.5z",
      "M11 12.5L5.5 18",
      "M4 16.5C3.17 16.64 2.61 17.42 2.75 18.25C2.83 18.73 3.13 19.12 3.53 19.34Q4.5 19.5 4.97 20.36C5.3 20.67 5.77 20.83 6.25 20.75C7.08 20.61 7.64 19.83 7.5 19",
      "M12.5 6.5C13.5 5.5 15 5.5 16 6.5"
    ),
    "grill" to listOf(
      "M5.3 10H18.7Q20.5 10 20.18 11.76C19.18 14.5 15.9 16.5 12 16.5C8.1 16.5 4.82 14.5 3.82 11.76Q3.5 10 5.3 10z",
      "M9 17.5L7.5 21M15 17.5L16.5 21",
      "M8 6.5C7 5.5 9 4.5 8 3M12 6.5C11 5.5 13 4.5 12 3M16 6.5C15 5.5 17 4.5 16 3"
    ),
    "toast" to listOf(
      "M6 17V12.56Q6 11 4.57 10.47C3.9 9.9 3.5 8.95 3.5 8C3.5 6 5.5 5 8 5H16C18.5 5 20.5 6 20.5 8C20.5 8.95 20.1 9.9 19.43 10.47Q18 11 18 12.56V17Q18 20 15 20H9Q6 20 6 17z",
      "M9.5 12.5H14.5A1 1 0 0 1 15.5 13.5V15.1Q15.5 16 14.6 16H9.4Q8.5 16 8.5 15.1V13.5A1 1 0 0 1 9.5 12.5z"
    ),
    "blender" to listOf(
      "M7 3H17L15.5 14H8.5z",
      "M6 3H18",
      "M8.5 14H15.5V17.84Q15.5 20 13.34 20H10.66Q8.5 20 8.5 17.84z",
      "M10 8C11 9.5 13 9.5 14 8"
    ),
    "mash" to listOf(
      "M9 3H15",
      "M12 3V10",
      "M3 10H21",
      "M5.5 10V17.5A2.5 2.5 0 0 0 10.5 17.5V10",
      "M13.5 10V17.5A2.5 2.5 0 0 0 18.5 17.5V10"
    ),
    "drain" to listOf(
      "M3.5 9H20.5A8.5 7.5 0 0 1 3.5 9z",
      "M2 9H3.5M20.5 9H22",
      "M8 12.5h.01M12 12.5h.01M16 12.5h.01M10 15.5h.01M14 15.5h.01",
      "M10 20V21.5M14 20V21.5"
    ),
    "cool" to listOf(
      "M12 3L12 21",
      "M19.79 7.5L4.21 16.5",
      "M19.79 16.5L4.21 7.5",
      "M13.55 6.84L12 5L10.45 6.84",
      "M17.24 10.76L18.06 8.5L15.7 8.08",
      "M15.7 15.92L18.06 15.5L17.24 13.24",
      "M10.45 17.16L12 19L13.55 17.16",
      "M6.76 13.24L5.94 15.5L8.3 15.92",
      "M8.3 8.08L5.94 8.5L6.76 10.76"
    ),
    "rest" to listOf(
      "M21 12a9 9 0 1 0-18 0 9 9 0 0 0 18 0z",
      "M12 7v5l3.5 2"
    ),
    "serve" to listOf(
      "M3.18 15.21C4.01 11.1 7.64 8 12 8C16.36 8 19.99 11.1 20.82 15.21Q21 17 19.2 17H4.8Q3 17 3.18 15.21z",
      "M12 8V6.5",
      "M10.5 5.5H13.5",
      "M2 20H22"
    ),
    "pan" to listOf(
      "M15.5 12A6.5 6.5 0 1 0 2.5 12A6.5 6.5 0 0 0 15.5 12z",
      "M15.5 11H20.5A1 1 0 0 1 20.5 13H15.5",
      "M9 12h.01"
    ),
    "pot" to listOf(
      "M5 7V17.2Q5 21 8.8 21H15.2Q19 21 19 17.2V7",
      "M3.5 7H20.5",
      "M2 11H5M19 11H22",
      "M9 12H15"
    ),
    "saucepan" to listOf(
      "M3 8V16.2Q3 20 6.8 20H11.2Q15 20 15 16.2V8",
      "M15 11H21.5",
      "M2 8H16"
    ),
    "wok" to listOf(
      "M4.8 9H17.2Q19 9 18.87 10.79C18.19 15.25 14.99 18 11 18C7.01 18 3.81 15.25 3.13 10.79Q3 9 4.8 9z",
      "M19 10L22.5 7",
      "M8.5 21H13.5"
    ),
    "grill_pan" to listOf(
      "M6.8 5H13.2Q17 5 17 8.8V15.2Q17 19 13.2 19H6.8Q3 19 3 15.2V8.8Q3 5 6.8 5z",
      "M17 11.5H22",
      "M6.5 9.5L11.5 8M6.5 13.5L13.5 11.5M6.5 17L13.5 15"
    ),
    "baking_tray" to listOf(
      "M8 7H18Q21 7 21.54 9.95L22.46 15.05Q23 18 20 18H6Q3 18 3.54 15.05L4.46 9.95Q5 7 8 7z",
      "M8.61 10H17.99Q20 10 20.36 11.98L20.64 13.52Q21 15.5 18.99 15.5H6.61Q4.5 15.5 5.22 13.52L5.78 11.98Q6.5 10 8.61 10z"
    ),
    "baking_dish" to listOf(
      "M6.88 9H17.12Q20 9 20 11.88V17A3 3 0 0 1 17 20H7A3 3 0 0 1 4 17V11.88Q4 9 6.88 9z",
      "M2 11.5H4M20 11.5H22",
      "M4 13C6 11.5 7 14.5 9 13C11 11.5 12 14.5 14 13C16 11.5 17 13 20 13"
    ),
    "cake_tin" to listOf(
      "M4 8A8 3 0 1 0 20 8A8 3 0 1 0 4 8",
      "M4 8V17A8 3 0 0 0 20 17V8",
      "M20 12.5H22"
    ),
    "bowl" to listOf(
      "M4.8 11H19.2Q21 11 20.78 12.78C19.87 16.34 16.28 19 12 19C7.72 19 4.13 16.34 3.22 12.78Q3 11 4.8 11z",
      "M9 21H15"
    ),
    "cutting_board" to listOf(
      "M8.6 3H15.4Q19 3 19 6.6V17.4Q19 21 15.4 21H8.6Q5 21 5 17.4V6.6Q5 3 8.6 3z",
      "M12 6.5h.01",
      "M8.5 12C10.5 13.5 13.5 13.5 15.5 12",
      "M8.5 16.5C10.5 18 13.5 18 15.5 16.5"
    ),
    "sieve" to listOf(
      "M3.6 11H16C16 15 13 18 9 18C5.55 18 2.84 15.77 2.17 12.59Q2 11 3.6 11z",
      "M16 11L22 8",
      "M5 14H13M9 11V18"
    ),
    "mixer" to listOf(
      "M7 8.12V5.88Q7 3 9.88 3H14.12Q17 3 17 5.88V8.12Q17 11 14.12 11H9.88Q7 11 7 8.12z",
      "M12 6.5h.01",
      "M7.65 12.63C7.41 13.76 7.46 15.03 7.78 16.27Q9 19 10.22 16.27C10.54 15.03 10.59 13.76 10.35 12.63Q9 10 7.65 12.63z",
      "M13.65 12.63C13.41 13.76 13.46 15.03 13.78 16.27Q15 19 16.22 16.27C16.54 15.03 16.59 13.76 16.35 12.63Q15 10 13.65 12.63z"
    ),
    "toaster" to listOf(
      "M6.2 11H17.8Q21 11 21 14.2V16.8Q21 20 17.8 20H6.2Q3 20 3 16.8V14.2Q3 11 6.2 11z",
      "M6.5 11V8A2 2 0 0 1 10.5 8V11M13.5 11V8A2 2 0 0 1 17.5 8V11",
      "M17 15H18.5"
    ),
    "microwave" to listOf(
      "M5.8 5.5H18.2Q22 5.5 22 9.3V14.7Q22 18.5 18.2 18.5H5.8Q2 18.5 2 14.7V9.3Q2 5.5 5.8 5.5z",
      "M7.66 9H13.04Q15.2 9 15.2 11.16V12.84Q15.2 15 13.04 15H7.66Q5.5 15 5.5 12.84V11.16Q5.5 9 7.66 9z",
      "M18.5 9h.01M18.5 12h.01M18.5 15h.01"
    ),
    "multicooker" to listOf(
      "M6.16 11H17.84Q20 11 20 13.16V17A4 4 0 0 1 16 21H8A4 4 0 0 1 4 17V13.16Q4 11 6.16 11z",
      "M5 11C5 7.5 8 5.5 12 5.5C16 5.5 19 7.5 19 11",
      "M12 5.5V4M10.5 3.5H13.5",
      "M9.5 16H14.5",
      "M2 13H4M20 13H22"
    ),
    "air_fryer" to listOf(
      "M7.5 3H16.5C18.5 3 19.5 4 19.5 6V14C19.5 18 16.5 21 12 21C7.5 21 4.5 18 4.5 14V6C4.5 4 5.5 3 7.5 3z",
      "M14.5 9.5A2.5 2.5 0 1 0 9.5 9.5A2.5 2.5 0 0 0 14.5 9.5z",
      "M12 9.5h.01",
      "M9 16H15"
    ),
    "flame" to listOf(
      "M12 3c.5 3.5 5.5 5.5 5.5 11a5.5 5.5 0 0 1-11 0c0-2 .8-3.8 2.2-5.2.2 1.7 1 2.7 2.3 2.7C11 8.5 10.5 5.5 12 3z"
    ),
    "timer" to listOf(
      "M19 14A7 7 0 1 0 5 14A7 7 0 0 0 19 14z",
      "M10 3H14M12 3V7",
      "M12 14V10.5",
      "M18.5 7.5L20 6"
    ),
    "timer_done" to listOf(
      "M6 15.98V11A6 6 0 0 1 18 11V15.98Q18 17 18.72 17.72L19.28 18.28Q20 19 18.98 19H5.02Q4 19 4.72 18.28L5.28 17.72Q6 17 6 15.98z",
      "M10 21A2 2 0 0 0 14 21",
      "M12 3V5"
    ),
    "ingredients" to listOf(
      "M10.5 7H20.5M10.5 12H20.5M10.5 17H20.5",
      "M3 7L3.96 7.96Q4.5 8.5 5.04 7.96L7.5 5.5M3 12L3.96 12.96Q4.5 13.5 5.04 12.96L7.5 10.5M3 17L3.96 17.96Q4.5 18.5 5.04 17.96L7.5 15.5"
    ),
    "servings" to listOf(
      "M12.5 8A3.5 3.5 0 1 0 5.5 8A3.5 3.5 0 0 0 12.5 8z",
      "M3 20C3 16.5 5.5 14 9 14C12.5 14 15 16.5 15 20",
      "M15.5 4.8A3.2 3.2 0 0 1 15.5 11.2",
      "M18 14.3C20 15.1 21 17.1 21 20"
    ),
    "background" to listOf(
      "M6 3H18M6 21H18",
      "M7 3C7 8 10 9.5 12 12C10 14.5 7 16 7 21M17 3C17 8 14 9.5 12 12C14 14.5 17 16 17 21",
      "M9.5 19H14.5"
    ),
    "speaker_on" to listOf(
      "M4.55 9H5.75Q7.3 9 8.5 8.03L11.29 5.78Q13 4.4 13 6.6V17.4Q13 19.6 11.29 18.22L8.5 15.97Q7.3 15 5.75 15H4.55Q3 15 3 13.45V10.55Q3 9 4.55 9z",
      "M16.5 9A4 4 0 0 1 16.5 15",
      "M19 6.5A8 8 0 0 1 19 17.5"
    ),
  )
}

@Preview(showBackground = true, backgroundColor = 0xFFFFFFFF, widthDp = 420, heightDp = 1500)
@Composable
private fun CookingIconsPreview() {
  val names = CookingIcons.iconNames.toList()
  Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    for (row in names.chunked(4)) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (name in row) {
          Column(Modifier.size(width = 96.dp, height = 104.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(CookingIcons.iconByName(name), contentDescription = null, tint = Color.Black, modifier = Modifier.size(64.dp))
            Icon(CookingIcons.iconByName(name), contentDescription = null, tint = Color.Black, modifier = Modifier.size(20.dp))
            Text(name, fontSize = 10.sp)
          }
        }
      }
    }
  }
}

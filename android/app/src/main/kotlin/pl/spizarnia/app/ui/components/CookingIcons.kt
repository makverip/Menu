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
 * 1.75 that the caller tints (a few vector paths each, no fills). Drawn from scratch.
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
      "M7 15h10v4H7z",
      "M7 15c-2 0-3.5-1.5-3.5-3.7 0-2 1.5-3.3 3.3-3.4C7.3 6 9 4.5 11 4.5c1 0 2 .4 2.6 1.1C14.2 5.2 15 5 15.5 5 17.8 5 20.5 6.5 20.5 9.5c0 3-2 5.5-3.5 5.5"
    ),
    "generic_tool" to listOf(
      "M6 3v6a2.5 2.5 0 0 0 5 0V3",
      "M8.5 3v18",
      "M17 21V3c-2.5 1-3.5 4-3.5 7.5H17"
    ),
    "prep" to listOf(
      "M3.5 14h17a8.5 7 0 0 1-17 0z",
      "M12 11V5",
      "M12 8c-2.5 0-3.5-1.5-3.5-3.5 2.5 0 3.5 1.5 3.5 3.5z",
      "M12 9c0-2.5 1.5-3.5 3.5-3.5 0 2.5-1.5 3.5-3.5 3.5z"
    ),
    "wash" to listOf(
      "M3 6h9a3 3 0 0 1 3 3v2",
      "M12.5 11h5",
      "M15 14.5c-1.3 1.7-2 2.7-2 3.6a2 2 0 0 0 4 0c0-.9-.7-1.9-2-3.6z",
      "M7 15v.01M5 19v.01M9 20v.01"
    ),
    "peel" to listOf(
      "M15 14a6 6 0 1 0-12 0 6 6 0 0 0 12 0z",
      "M13 9c2-4 7-4 7 0s-5 3-4 8"
    ),
    "chop" to listOf(
      "M3 17.5h18V21H3z",
      "M4 5h11v9H4z",
      "M15 8h6v3h-6z",
      "M7.5 8.5v.01",
      "M17 14.5v1.5"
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
      "M12 3l7.5 4.2v9.6L12 21l-7.5-4.2V7.2z",
      "M4.5 7.2L12 11.5l7.5-4.3",
      "M12 11.5V21"
    ),
    "grate" to listOf(
      "M8 3h8l4.5 18h-17z",
      "M10 3a2 2 0 0 1 4 0",
      "M9.5 9h1M13.5 9h1M8 13h1M11.5 13h1M15 13h1M7 17h1M10.5 17h1M14 17h1M17.5 17h-.5"
    ),
    "mix" to listOf(
      "M3.5 13h17a8.5 7 0 0 1-17 0z",
      "M17 3l-5 11",
      "M7 16c2 1.5 6 1.5 8 0"
    ),
    "whisk" to listOf(
      "M12 2.5v6",
      "M12 8.5c-5.5 3.5-5 10.5 0 12.5 5-2 5.5-9 0-12.5z",
      "M12 8.5c-2 4-2 8 0 12.5",
      "M12 8.5c2 4 2 8 0 12.5"
    ),
    "knead" to listOf(
      "M2.5 20.5h19",
      "M3.5 20.5c-1-4 2-6.5 5-6.5h7c3 0 6 2.5 5 6.5",
      "M6.5 10.5h11",
      "M12 2.5v4.5",
      "M9.5 5L12 7.5 14.5 5"
    ),
    "roll" to listOf(
      "M3 9h4",
      "M7 7h10v4H7z",
      "M17 9h4",
      "M3 16.5c3 1.5 5-1.5 9 0s6 1.5 9 0",
      "M4 20h16"
    ),
    "shape" to listOf(
      "M3 16c0-5 4-8.5 9-8.5s9 3.5 9 8.5z",
      "M3 16v2M6.5 16v2M10 16v2M14 16v2M17.5 16v2M21 16v2",
      "M9 12c1-1.5 2-2 4-2"
    ),
    "coat" to listOf(
      "M5 14c0-4 3.5-7 7.5-7S19 10 19 13s-3.5 6-8 6-6-2-6-5z",
      "M3 5v.01M7 3v.01M11 4v.01M21 6v.01M19 3v.01M3 20v.01M21 19v.01M15 21v.01"
    ),
    "marinate" to listOf(
      "M5 5h14v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2z",
      "M4 5h16",
      "M5 13c2-1.5 3 1.5 5 0s3 1.5 5 0 3 0 4 0",
      "M9 8.5v.01M14 9v.01"
    ),
    "soak" to listOf(
      "M3.5 11h17a8.5 8 0 0 1-17 0z",
      "M7 15c1.5-1.5 2.5 1.5 4 0s2.5 1.5 4 0 1.5-.5 2-.5",
      "M9 5.5c-1 1.3-1.5 2-1.5 2.8a1.5 1.5 0 0 0 3 0c0-.8-.5-1.5-1.5-2.8z",
      "M15 4.5v.01M16.5 7v.01"
    ),
    "season" to listOf(
      "M8 10h8l1 2v7.5a1.5 1.5 0 0 1-1.5 1.5h-7A1.5 1.5 0 0 1 7 19.5V12z",
      "M9 10V8a3 3 0 0 1 6 0v2",
      "M11 8v.01M13 8v.01",
      "M3 4v.01M6 2.5v.01M2.5 8v.01M20 4v.01M17.5 2.5v.01M21 8v.01"
    ),
    "spread" to listOf(
      "M6 20V10c-1.5 0-2.5-1.5-2.5-3 0-2 2-3 4.5-3h8c2.5 0 4.5 1 4.5 3 0 1.5-1 3-2.5 3v10z",
      "M8.5 13.5c2-1.5 5-1.5 7 0",
      "M12 21l8.5-8.5"
    ),
    "assemble" to listOf(
      "M12 3.5l9 4-9 4-9-4z",
      "M3 12l9 4 9-4",
      "M3 16.5l9 4 9-4"
    ),
    "pour" to listOf(
      "M5 5h9l2.5 2.5V18a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2z",
      "M5 8H3v7h2",
      "M18.5 8c1.5 2 1.5 6 1.5 9",
      "M17 20h5"
    ),
    "fry" to listOf(
      "M3 13h13v1a5 5 0 0 1-5 5H8a5 5 0 0 1-5-5z",
      "M16 14h5.5",
      "M6 9.5L4.5 7M10 9V6M14 9.5l1.5-2.5"
    ),
    "saute" to listOf(
      "M3 15h12v.5a4.5 4.5 0 0 1-4.5 4.5h-3A4.5 4.5 0 0 1 3 15.5z",
      "M15 16h6",
      "M5 11c1.5-4.5 7.5-5.5 11-1",
      "M16 10l.5-3.5M16 10l-3.5-.5"
    ),
    "stew" to listOf(
      "M5 12h14v5a3 3 0 0 1-3 3H8a3 3 0 0 1-3-3z",
      "M5 12c0-3.5 3-5.5 7-5.5s7 2 7 5.5",
      "M12 6.5V4.5",
      "M3 14h2M19 14h2",
      "M9 3c-.7.8.7 1.3 0 2"
    ),
    "boil" to listOf(
      "M4 12h16v5a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3z",
      "M2 14h2M20 14h2",
      "M11 7a2 2 0 1 0-4 0 2 2 0 0 0 4 0z",
      "M16 5.5a1.5 1.5 0 1 0-3 0 1.5 1.5 0 0 0 3 0z",
      "M17.5 9a1 1 0 1 0-2 0 1 1 0 0 0 2 0z"
    ),
    "simmer" to listOf(
      "M4 12h16v5a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3z",
      "M2 14h2M20 14h2",
      "M8 8v.01M12 6v.01M16 8v.01M12 9.5v.01"
    ),
    "blanch" to listOf(
      "M19 9a4.5 4.5 0 1 0-9 0 4.5 4.5 0 0 0 9 0z",
      "M12.5 12.5L4 21",
      "M12.5 8v.01M15 6.5v.01M14.5 10.5v.01M17 9v.01M15.5 8.5v.01"
    ),
    "steam" to listOf(
      "M5 15h14v2a3 3 0 0 1-3 3H8a3 3 0 0 1-3-3z",
      "M6.5 15v-4h11v4",
      "M9 8.5c-1-1 1-2 0-3.5M12 8.5c-1-1 1-2 0-3.5M15 8.5c-1-1 1-2 0-3.5"
    ),
    "oven" to listOf(
      "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z",
      "M3 8h18",
      "M7 5.5v.01M11 5.5v.01",
      "M6.5 11.5h11v6h-11z"
    ),
    "roast" to listOf(
      "M20 8.5a5.5 5.5 0 1 0-11 0 5.5 5.5 0 0 0 11 0z",
      "M11 12.5L5.5 18",
      "M4 16.5a1.5 1.5 0 0 0 .5 3 1.5 1.5 0 0 0 3-.5",
      "M12.5 6.5c1-1 2.5-1 3.5 0"
    ),
    "grill" to listOf(
      "M3.5 10h17a8.5 6.5 0 0 1-17 0z",
      "M9 17.5l-1.5 3.5M15 17.5l1.5 3.5",
      "M8 6.5c-1-1 1-2 0-3.5M12 6.5c-1-1 1-2 0-3.5M16 6.5c-1-1 1-2 0-3.5"
    ),
    "toast" to listOf(
      "M6 20V11c-1.5 0-2.5-1.5-2.5-3 0-2 2-3 4.5-3h8c2.5 0 4.5 1 4.5 3 0 1.5-1 3-2.5 3v9z",
      "M9.5 12.5h5a1 1 0 0 1 1 1V16h-7v-2.5a1 1 0 0 1 1-1z"
    ),
    "blender" to listOf(
      "M7 3h10l-1.5 11h-7z",
      "M6 3h12",
      "M8.5 14h7v6h-7z",
      "M10 8c1 1.5 3 1.5 4 0"
    ),
    "mash" to listOf(
      "M9 3h6",
      "M12 3v7",
      "M3 10h18",
      "M5.5 10v7.5a2.5 2.5 0 0 0 5 0V10",
      "M13.5 10v7.5a2.5 2.5 0 0 0 5 0V10"
    ),
    "drain" to listOf(
      "M3.5 9h17a8.5 7.5 0 0 1-17 0z",
      "M2 9h1.5M20.5 9h1.5",
      "M8 12.5v.01M12 12.5v.01M16 12.5v.01M10 15.5v.01M14 15.5v.01",
      "M10 20v1.5M14 20v1.5"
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
      "M3 17a9 9 0 0 1 18 0z",
      "M12 8V6.5",
      "M10.5 5.5h3",
      "M2 20h20"
    ),
    "pan" to listOf(
      "M15.5 12a6.5 6.5 0 1 0-13 0 6.5 6.5 0 0 0 13 0z",
      "M15.5 11h5a1 1 0 0 1 0 2h-5",
      "M9 12v.01"
    ),
    "pot" to listOf(
      "M5 7h14v12a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2z",
      "M3.5 7h17",
      "M2 11h3M19 11h3",
      "M9 12h6"
    ),
    "saucepan" to listOf(
      "M3 8h12v9a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3z",
      "M15 11h6.5",
      "M2 8h14"
    ),
    "wok" to listOf(
      "M3 9h16c0 5.5-3.5 9-8 9S3 14.5 3 9z",
      "M19 10l3.5-3",
      "M8.5 21h5"
    ),
    "grill_pan" to listOf(
      "M5 5h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z",
      "M17 11.5h5",
      "M6.5 9.5l5-1.5M6.5 13.5l7-2M6.5 17l7-2"
    ),
    "baking_tray" to listOf(
      "M5 7h16l2 11H3z",
      "M6.5 10h13.5l1 5.5H4.5z"
    ),
    "baking_dish" to listOf(
      "M4 9h16v8a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3z",
      "M2 11.5h2M20 11.5h2",
      "M4 13c2-1.5 3 1.5 5 0s3 1.5 5 0 3 0 6 0"
    ),
    "cake_tin" to listOf(
      "M4 8a8 3 0 1 0 16 0 8 3 0 1 0-16 0",
      "M4 8v9a8 3 0 0 0 16 0V8",
      "M20 12.5h2"
    ),
    "bowl" to listOf(
      "M3 11h18a9 8 0 0 1-18 0z",
      "M9 21h6"
    ),
    "cutting_board" to listOf(
      "M6 3h12a1 1 0 0 1 1 1v16a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z",
      "M12 6.5v.01",
      "M8.5 12c2 1.5 5 1.5 7 0",
      "M8.5 16.5c2 1.5 5 1.5 7 0"
    ),
    "sieve" to listOf(
      "M2 11h14c0 4-3 7-7 7s-7-3-7-7z",
      "M16 11l6-3",
      "M5 14h8M9 11v7"
    ),
    "mixer" to listOf(
      "M8 3h8a1 1 0 0 1 1 1v6H7V4a1 1 0 0 1 1-1z",
      "M12 6.5v.01",
      "M9 10c-2 2-2 6 0 9 2-3 2-7 0-9z",
      "M15 10c-2 2-2 6 0 9 2-3 2-7 0-9z"
    ),
    "toaster" to listOf(
      "M3 11h18v8a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1z",
      "M6.5 11V8a2 2 0 0 1 4 0v3M13.5 11V8a2 2 0 0 1 4 0v3",
      "M17 15h1.5"
    ),
    "microwave" to listOf(
      "M3 6h18a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H3a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1z",
      "M5.5 9h10v6h-10z",
      "M18.5 9v.01M18.5 12v.01M18.5 15v.01"
    ),
    "multicooker" to listOf(
      "M4 11h16v6a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4z",
      "M5 11c0-3.5 3-5.5 7-5.5s7 2 7 5.5",
      "M12 5.5V4M10.5 3.5h3",
      "M9.5 16h5",
      "M2 13h2M20 13h2"
    ),
    "air_fryer" to listOf(
      "M7.5 3h9c2 0 3 1 3 3v8c0 4-3 7-7.5 7S4.5 18 4.5 14V6c0-2 1-3 3-3z",
      "M14.5 9.5a2.5 2.5 0 1 0-5 0 2.5 2.5 0 0 0 5 0z",
      "M12 9.5v.01",
      "M9 16h6"
    ),
    "flame" to listOf(
      "M12 3c.5 3.5 5.5 5.5 5.5 11a5.5 5.5 0 0 1-11 0c0-2 .8-3.8 2.2-5.2.2 1.7 1 2.7 2.3 2.7C11 8.5 10.5 5.5 12 3z"
    ),
    "timer" to listOf(
      "M19 14a7 7 0 1 0-14 0 7 7 0 0 0 14 0z",
      "M10 3h4M12 3v4",
      "M12 14v-3.5",
      "M18.5 7.5L20 6"
    ),
    "timer_done" to listOf(
      "M6 17v-6a6 6 0 0 1 12 0v6l2 2H4z",
      "M10 21a2 2 0 0 0 4 0",
      "M12 3v2"
    ),
    "ingredients" to listOf(
      "M10.5 7h10M10.5 12h10M10.5 17h10",
      "M3 7l1.5 1.5L7.5 5.5M3 12l1.5 1.5 3-3M3 17l1.5 1.5 3-3"
    ),
    "servings" to listOf(
      "M12.5 8a3.5 3.5 0 1 0-7 0 3.5 3.5 0 0 0 7 0z",
      "M3 20c0-3.5 2.5-6 6-6s6 2.5 6 6",
      "M15.5 4.8a3.2 3.2 0 0 1 0 6.4",
      "M18 14.3c2 .8 3 2.8 3 5.7"
    ),
    "background" to listOf(
      "M6 3h12M6 21h12",
      "M7 3c0 5 3 6.5 5 9-2 2.5-5 4-5 9M17 3c0 5-3 6.5-5 9 2 2.5 5 4 5 9",
      "M9.5 19h5"
    ),
    "speaker_on" to listOf(
      "M3.5 9.5v5H7.5L13 19V5L7.5 9.5z",
      "M16.5 9a4 4 0 0 1 0 6",
      "M19 6.5a8 8 0 0 1 0 11"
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

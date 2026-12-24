package pl.spizarnia.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pl.spizarnia.app.model.AisleCategory
import pl.spizarnia.app.ui.theme.AccentGreen
import pl.spizarnia.app.ui.theme.BgPrimary
import pl.spizarnia.app.ui.theme.LineRegular
import pl.spizarnia.app.ui.theme.TextPrimary

/**
 * Every icon of the app outside the cooking mode ([CookingIcons] has those). One style, taken from the jar
 * of the logo: 24x24 viewport, strokes of 1.75 with round ends, and no sharp corner: a box turns with a
 * radius of 2-3, a small detail with 1-1.5. A new icon has to keep to it.
 */
object SpizarniaIcons {

  private fun linearIcon(
    name: String,
    vararg svgPaths: String,
    filled: Boolean = false
  ): ImageVector {
    val builder = ImageVector.Builder(
      name = name,
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f
    )
    for (d in svgPaths) {
      val nodes = PathParser().parsePathString(d).toNodes()
      builder.addPath(
        pathData = nodes,
        fill = if (filled) SolidColor(Color.White) else null,
        stroke = SolidColor(Color.White),
        strokeLineWidth = 1.75f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round
      )
    }
    return builder.build()
  }

  val CookPot: ImageVector by lazy {
    linearIcon(
      "CookPot",
      "M4 10h16v5a5 5 0 0 1-5 5H9a5 5 0 0 1-5-5z",
      "M2 10h20",
      "M9 6.5c0-1 1-1.5 1-2.5",
      "M14 6.5c0-1 1-1.5 1-2.5"
    )
  }

  val PantryJar: ImageVector by lazy {
    linearIcon(
      "PantryJar",
      "M9 3h6a1 1 0 0 1 1 1v1a1 1 0 0 1-1 1H9a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z",
      "M8.5 6h7a3 3 0 0 1 3 3v9a3 3 0 0 1-3 3h-7a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3z",
      "M5.5 12h13"
    )
  }

  val ShoppingCart: ImageVector by lazy {
    linearIcon(
      "ShoppingCart",
      "M2.8 4H4.46Q5.4 4 5.58 4.92L7.14 12.85Q7.6 15.2 10 15.2H15.4Q17.8 15.2 18.6 12.94L19.6 10.06Q20.4 7.8 18 7.8H6.1",
      "M9.2 16.7A1.5 1.5 0 1 0 9.21 16.7z",
      "M16.8 16.7A1.5 1.5 0 1 0 16.81 16.7z"
    )
  }

  val PromoTag: ImageVector by lazy {
    linearIcon(
      "PromoTag",
      "M3.5 8.9V6.1Q3.5 3.5 6.1 3.5H8.9Q11.5 3.5 13.34 5.34L19.16 11.16Q21 13 19.16 14.84L14.84 19.16Q13 21 11.16 19.16L5.34 13.34Q3.5 11.5 3.5 8.9z",
      "M8.3 6.9A1.4 1.4 0 1 0 8.31 6.9z"
    )
  }

  val Search: ImageVector by lazy {
    linearIcon(
      "Search",
      "M11 4a7 7 0 1 0 0.01 0z",
      "M20 20l-3.5-3.5"
    )
  }

  val Plus: ImageVector by lazy {
    linearIcon("Plus", "M12 5v14M5 12h14")
  }

  val Minus: ImageVector by lazy {
    linearIcon("Minus", "M5 12h14")
  }

  val HeartOutline: ImageVector by lazy {
    linearIcon(
      "HeartOutline",
      "M12 20.2C11.5 20.2 11.1 20 10.7 19.7C7 16.7 3.8 13.6 3.8 9.6C3.78 7.62 5.06 5.87 6.94 5.27C8.63 4.74 10.46 5.25 11.63 6.53Q12 7 12.37 6.53C13.54 5.25 15.37 4.74 17.06 5.27C18.94 5.87 20.22 7.62 20.2 9.6C20.2 13.6 17 16.7 13.3 19.7C12.9 20 12.5 20.2 12 20.2z"
    )
  }

  val HeartFilled: ImageVector by lazy {
    linearIcon(
      "HeartFilled",
      "M12 20.2C11.5 20.2 11.1 20 10.7 19.7C7 16.7 3.8 13.6 3.8 9.6C3.78 7.62 5.06 5.87 6.94 5.27C8.63 4.74 10.46 5.25 11.63 6.53Q12 7 12.37 6.53C13.54 5.25 15.37 4.74 17.06 5.27C18.94 5.87 20.22 7.62 20.2 9.6C20.2 13.6 17 16.7 13.3 19.7C12.9 20 12.5 20.2 12 20.2z",
      filled = true
    )
  }

  val Clock: ImageVector by lazy {
    linearIcon(
      "Clock",
      "M12 3.5A8.5 8.5 0 1 0 12.01 3.5z",
      "M12 7.5V11Q12 12 12.83 12.55L15 14"
    )
  }

  val Check: ImageVector by lazy {
    linearIcon(
      "Check",
      "M5 12.5L8.44 15.94Q9.5 17 10.56 15.94L19 7.5"
    )
  }

  val FamilyUsers: ImageVector by lazy {
    linearIcon(
      "FamilyUsers",
      "M9 4.5a3.5 3.5 0 1 0 0.01 0z",
      "M2.5 20c0-3.6 2.9-6.5 6.5-6.5s6.5 2.9 6.5 6.5",
      "M16 4.7a3.5 3.5 0 0 1 0 6.6",
      "M21.5 20c0-2.9-1.7-5.3-4.2-6.1"
    )
  }

  val Sliders: ImageVector by lazy {
    linearIcon(
      "Sliders",
      "M4 7h9M17 7h3M4 17h3M11 17h9",
      "M15 5a2 2 0 1 0 0.01 0z",
      "M9 15a2 2 0 1 0 0.01 0z"
    )
  }

  val Storefront: ImageVector by lazy {
    linearIcon(
      "Storefront",
      "M3.98 7.52L4.42 5.98Q5 4 7.06 4H16.94Q19 4 19.58 5.98L20.02 7.52Q20.6 9.5 18.54 9.5H5.46Q3.4 9.5 3.98 7.52z",
      "M5 9.5V17.4Q5 20 7.6 20H16.4Q19 20 19 17.4V9.5",
      "M9.5 20V16.3Q9.5 14.5 11.3 14.5H12.7Q14.5 14.5 14.5 16.3V20"
    )
  }

  val Globe: ImageVector by lazy {
    linearIcon(
      "Globe",
      "M12 3a9 9 0 1 0 0.01 0z",
      "M3 12h18",
      "M12 3c3 3 3 15 0 18c-3-3-3-15 0-18"
    )
  }

  val PhoneScreen: ImageVector by lazy {
    linearIcon(
      "PhoneScreen",
      "M9 2.5h6a3 3 0 0 1 3 3v13a3 3 0 0 1-3 3H9a3 3 0 0 1-3-3v-13a3 3 0 0 1 3-3z",
      "M11 18.5h2"
    )
  }

  val Camera: ImageVector by lazy {
    linearIcon(
      "Camera",
      "M4.44 7.8H5.7Q7 7.8 7.72 6.72L8.28 5.88Q9 4.8 10.3 4.8H13.7Q15 4.8 15.72 5.88L16.28 6.72Q17 7.8 18.3 7.8H19.56Q21 7.8 21 9.24V16.2Q21 19.2 18 19.2H6Q3 19.2 3 16.2V9.24Q3 7.8 4.44 7.8z",
      "M12 9.8A3.4 3.4 0 1 0 12.01 9.8z"
    )
  }

  val ChevronLeft: ImageVector by lazy {
    linearIcon(
      "ChevronLeft",
      "M15 6L10.06 10.94Q9 12 10.06 13.06L15 18"
    )
  }

  val ChevronRight: ImageVector by lazy {
    linearIcon(
      "ChevronRight",
      "M9 6L13.94 10.94Q15 12 13.94 13.06L9 18"
    )
  }

  val ChevronDown: ImageVector by lazy {
    linearIcon(
      "ChevronDown",
      "M6 9L10.94 13.94Q12 15 13.06 13.94L18 9"
    )
  }

  val ChevronUp: ImageVector by lazy {
    linearIcon(
      "ChevronUp",
      "M6 15L10.94 10.06Q12 9 13.06 10.06L18 15"
    )
  }

  val Close: ImageVector by lazy {
    linearIcon("Close", "M6 6l12 12M18 6L6 18")
  }

  val Trash: ImageVector by lazy {
    linearIcon(
      "Trash",
      "M4 7H20",
      "M9 7V5.13Q9 3.6 10.53 3.6H13.47Q15 3.6 15 5.13V7",
      "M6.2 7L6.92 17.81Q7.1 20.6 9.9 20.6H14.1Q16.9 20.6 17.08 17.81L17.8 7"
    )
  }

  val Share: ImageVector by lazy {
    linearIcon(
      "Share",
      "M12 3V15",
      "M8 7L12 3L16 7",
      "M4.8 13V18.6Q4.8 21 7.2 21H16.8Q19.2 21 19.2 18.6V13"
    )
  }

  val Refresh: ImageVector by lazy {
    linearIcon(
      "Refresh",
      "M20 11A8 8 0 0 0 5.5 6.5L4 8",
      "M4 4V8H8",
      "M4 13A8 8 0 0 0 18.5 17.5L20 16",
      "M20 20V16H16"
    )
  }

  val Receipt: ImageVector by lazy {
    linearIcon(
      "Receipt",
      "M8.1 3H15.9Q18.5 3 18.5 5.6V19.9Q18.5 21 17.63 20.32L17.2 19.98Q16.33 19.3 15.47 19.98L15.03 20.32Q14.17 21 13.3 20.32L12.87 19.98Q12 19.3 11.13 19.98L10.7 20.32Q9.83 21 8.97 20.32L8.53 19.98Q7.67 19.3 6.8 19.98L6.37 20.32Q5.5 21 5.5 19.9V5.6Q5.5 3 8.1 3z",
      "M9 8H15",
      "M9 12H15",
      "M9 16H12.5"
    )
  }

  val Barcode: ImageVector by lazy {
    linearIcon(
      "Barcode",
      "M3.5 7.8V6.9Q3.5 4.8 5.6 4.8H6.5M17.5 4.8H18.4Q20.5 4.8 20.5 6.9V7.8M20.5 16.2V17.1Q20.5 19.2 18.4 19.2H17.5M6.5 19.2H5.6Q3.5 19.2 3.5 17.1V16.2",
      "M7.5 8.5V15.5M10.5 8.5V15.5M13.5 8.5V15.5M16.5 8.5V15.5"
    )
  }

  val ImageGallery: ImageVector by lazy {
    linearIcon(
      "ImageGallery",
      "M6.4 4.5H17.6Q21 4.5 21 7.9V16.1Q21 19.5 17.6 19.5H6.4Q3 19.5 3 16.1V7.9Q3 4.5 6.4 4.5z",
      "M8.5 8A1.5 1.5 0 1 0 8.51 8z",
      "M20.9 15.4L18.02 12.52Q16.4 10.9 14.78 12.52L7.9 19.4"
    )
  }

  val EditPen: ImageVector by lazy {
    linearIcon(
      "EditPen",
      "M17.76 4.96L19.04 6.24Q20.6 7.8 19.04 9.36L9.52 18.88Q8.4 20 6.82 20H5.58Q4 20 4 18.42V17.18Q4 15.6 5.12 14.48L14.64 4.96Q16.2 3.4 17.76 4.96z",
      "M13.8 5.8L18.2 10.2"
    )
  }

  /** Solid, so it still reads as a flame at chip size; tinted red-orange by its callers. */
  val Flame: ImageVector by lazy {
    linearIcon(
      "Flame",
      "M12 2.5c3 2.5 5.5 6 5.5 9.5a5.5 5.5 0 1 1-11 0c0-1.8 0.7-3.2 1.6-4.3c0.2 1.8 1.1 3 2.1 2.6c0.9-0.4 0.7-1.8 0.1-3c-0.9-1.8-0.5-3.5 1.7-4.8z",
      filled = true
    )
  }

  val Sparkle: ImageVector by lazy {
    linearIcon(
      "Sparkle",
      "M12.62 3.92L13.58 7.48Q14.2 9.8 16.52 10.42L20.08 11.38Q22.4 12 20.08 12.62L16.52 13.58Q14.2 14.2 13.58 16.52L12.62 20.08Q12 22.4 11.38 20.08L10.42 16.52Q9.8 14.2 7.48 13.58L3.92 12.62Q1.6 12 3.92 11.38L7.48 10.42Q9.8 9.8 10.42 7.48L11.38 3.92Q12 1.6 12.62 3.92z"
    )
  }

  /** An apple with its stem and leaf. */
  val AisleVegFruit: ImageVector by lazy {
    linearIcon(
      "AisleVegFruit",
      "M12 8.2c-1.3-1-2.8-1.4-4.3-1.1C5 7.6 3.6 10.1 4 13.2c.5 4 3 7.8 5.6 7.8c.9 0 1.5-.5 2.4-.5s1.5.5 2.4.5c2.6 0 5.1-3.8 5.6-7.8c.4-3.1-1-5.6-3.7-6.1c-1.5-.3-3 .1-4.3 1.1z",
      "M12 8.2c0-1.8.5-3.4 1.6-4.7",
      "M13.4 6.2c.6-1.9 2.3-3 4.3-2.9c-.3 1.9-1.9 3.2-4.3 2.9z"
    )
  }

  /** A chicken drumstick: the meat and the bone. */
  val AisleMeatFish: ImageVector by lazy {
    linearIcon(
      "AisleMeatFish",
      "M8.52 13.5A6.5 6.5 0 1 1 10.5 15.48L7.53 18.45A1.75 1.75 0 1 1 6.29 17.71A1.75 1.75 0 1 1 5.55 16.47z",
      "M14.5 6.2c1.6.3 2.9 1.5 3.3 3.1"
    )
  }

  /** A gable-top milk carton with the milk line. */
  val AisleDairyEggs: ImageVector by lazy {
    linearIcon(
      "AisleDairyEggs",
      "M10.31 2.8H13.69Q14.7 2.8 14.7 3.81V5.6H9.3V3.81Q9.3 2.8 10.31 2.8z",
      "M9.4 5.6L6.8 9.8V18Q6.8 21 9.8 21H14.2Q17.2 21 17.2 18V9.8L14.6 5.6",
      "M6.8 9.8H17.2",
      "M6.8 14.6C8.5 13.5 10.2 13.5 12 14.6C13.8 15.7 15.5 15.7 17.2 14.6"
    )
  }

  /** An ear of wheat. */
  val AisleGrainsBakery: ImageVector by lazy {
    linearIcon(
      "AisleGrainsBakery",
      "M12 21.2V10.2",
      "M12 18.4C10.31 18.4 9 17.73 8.29 16.54Q7.7 14.2 10.05 14.76C11.28 15.43 12 16.7 12 18.4z",
      "M12 18.4C13.69 18.4 15 17.73 15.71 16.54Q16.3 14.2 13.95 14.76C12.72 15.43 12 16.7 12 18.4z",
      "M12 13.9C10.31 13.9 9 13.23 8.29 12.04Q7.7 9.7 10.05 10.26C11.28 10.93 12 12.2 12 13.9z",
      "M12 13.9C13.69 13.9 15 13.23 15.71 12.04Q16.3 9.7 13.95 10.26C12.72 10.93 12 12.2 12 13.9z",
      "M12 9.6C10.7 8.6 10.1 7.3 10.1 5.9C10.1 4.97 10.37 4.13 10.93 3.37Q12 2.3 13.07 3.37C13.63 4.13 13.9 4.97 13.9 5.9C13.9 7.3 13.3 8.6 12 9.6z"
    )
  }

  /** A bottle of oil with a drop on its label (not the pantry tab's jar). */
  val AislePantrySpices: ImageVector by lazy {
    linearIcon(
      "AislePantrySpices",
      "M11.09 2.6H12.91Q13.7 2.6 13.7 3.39V4.8H10.3V3.39Q10.3 2.6 11.09 2.6z",
      "M10.5 4.8V6.7C10.5 7.4 10.1 8 9.6 8.4L8.3 9.5A3 3 0 0 0 7 12V19.6A1.4 1.4 0 0 0 8.4 21H15.6A1.4 1.4 0 0 0 17 19.6V12A3 3 0 0 0 15.7 9.5L14.4 8.4C13.9 8 13.5 7.4 13.5 6.7V4.8",
      "M12.93 13.75C13.63 14.69 14 15.45 14 16.1A2 2 0 0 1 10 16.1C10 15.45 10.37 14.69 11.07 13.75Q12 12.6 12.93 13.75z"
    )
  }

  /** A six-armed snowflake. */
  val AisleFrozen: ImageVector by lazy {
    linearIcon(
      "AisleFrozen",
      "M12 2.8v18.4",
      "M19.97 7.4 L4.03 16.6",
      "M19.97 16.6 L4.03 7.4",
      "M9.5 4.4 L12 6.9 L14.5 4.4",
      "M17.33 6.03 L16.42 9.45 L19.83 10.37",
      "M19.83 13.63 L16.42 14.55 L17.33 17.97",
      "M14.5 19.6 L12 17.1 L9.5 19.6",
      "M6.67 17.97 L7.58 14.55 L4.17 13.63",
      "M4.17 10.37 L7.58 9.45 L6.67 6.03"
    )
  }

  /** A wrapped candy. */
  val AisleSweetsSnacks: ImageVector by lazy {
    linearIcon(
      "AisleSweetsSnacks",
      "M8.23 14.64A4.6 3.9 -35 1 1 15.77 9.36A4.6 3.9 -35 1 1 8.23 14.64z",
      "M7.5 13.07L4.88 13.58Q3.41 13.86 4.27 15.09L6.46 18.21Q7.32 19.43 8.09 18.14L9.45 15.86",
      "M14.55 8.14L15.91 5.86Q16.68 4.57 17.54 5.79L19.73 8.91Q20.59 10.14 19.12 10.42L16.5 10.93",
      "M9.06 9.54L12.48 16.18",
      "M12.02 7.84L15.26 13.87"
    )
  }

  /** A cup with a straw. */
  val AisleDrinks: ImageVector by lazy {
    linearIcon(
      "AisleDrinks",
      "M5.5 8.2H18.5",
      "M6.6 8.2L7.9 19.7A1.5 1.5 0 0 0 9.4 21H14.6A1.5 1.5 0 0 0 16.1 19.7L17.4 8.2",
      "M7.3 12.6H16.7",
      "M12.6 8.2L13.93 3.7Q14.2 2.8 15.14 2.8H16.8"
    )
  }

  /** A spray bottle. */
  val AisleHousehold: ImageVector by lazy {
    linearIcon(
      "AisleHousehold",
      "M10.8 11.2H12.6Q14.9 11.2 14.9 13.5V19.6A1.4 1.4 0 0 1 13.5 21H9.9A1.4 1.4 0 0 1 8.5 19.6V13.5Q8.5 11.2 10.8 11.2z",
      "M9.6 11.2V8.6H13.8V11.2",
      "M8.4 7.38V6.42Q8.4 5.2 9.62 5.2H14.8L15.81 6.43Q16.2 6.9 16.2 7.51V7.99Q16.2 8.6 15.59 8.6H9.62Q8.4 8.6 8.4 7.38z",
      "M14.8 5.2L12.4 3",
      "M18.3 5.2H20.2M18 7.6L19.7 8.5M18 2.8L19.7 1.9"
    )
  }

  fun forAisle(aisle: AisleCategory): ImageVector = when (aisle) {
    AisleCategory.VEG_FRUIT -> AisleVegFruit
    AisleCategory.MEAT_FISH -> AisleMeatFish
    AisleCategory.DAIRY_EGGS -> AisleDairyEggs
    AisleCategory.GRAINS_BAKERY -> AisleGrainsBakery
    AisleCategory.PANTRY_SPICES -> AislePantrySpices
    AisleCategory.FROZEN -> AisleFrozen
    AisleCategory.SWEETS_SNACKS -> AisleSweetsSnacks
    AisleCategory.DRINKS -> AisleDrinks
    AisleCategory.HOUSEHOLD -> AisleHousehold
  }
}

/**
 * Concept A · Банка brand mark from 00_brand_design_system.clean.html
 */
@Composable
fun SpizarniaJarLogoTile(
  tileSize: Dp = 64.dp,
  cornerRadius: Dp = 18.dp,
  modifier: Modifier = Modifier
) {
  Box(
    modifier = modifier
      .size(tileSize)
      .background(BgPrimary, RoundedCornerShape(cornerRadius))
      .border(1.dp, LineRegular, RoundedCornerShape(cornerRadius)),
    contentAlignment = Alignment.Center
  ) {
    Canvas(modifier = Modifier.size(tileSize * 0.62f)) {
      val s = size.minDimension / 64f
      // Lid: rect x=18 y=8 w=28 h=7 rx=3
      drawRoundRect(
        color = TextPrimary,
        topLeft = Offset(18f * s, 8f * s),
        size = Size(28f * s, 7f * s),
        cornerRadius = CornerRadius(3f * s, 3f * s)
      )
      // Jar body: rect x=13 y=18 w=38 h=38 rx=10 stroke=3.5
      drawRoundRect(
        color = TextPrimary,
        topLeft = Offset(13f * s, 18f * s),
        size = Size(38f * s, 38f * s),
        cornerRadius = CornerRadius(10f * s, 10f * s),
        style = Stroke(width = 3.5f * s)
      )
      // Stock level: rect x=19 y=35 w=26 h=15 rx=5 fill=#3FD37A
      drawRoundRect(
        color = AccentGreen,
        topLeft = Offset(19f * s, 35f * s),
        size = Size(26f * s, 15f * s),
        cornerRadius = CornerRadius(5f * s, 5f * s)
      )
    }
  }
}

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

  // Exact 12 icons from 00_brand_design_system.clean.html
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
      "M3 4h2l2.4 11h10.2L20 8H6.3",
      "M9 18a1.5 1.5 0 1 0 0.01 0z",
      "M17 18a1.5 1.5 0 1 0 0.01 0z"
    )
  }

  val PromoTag: ImageVector by lazy {
    linearIcon(
      "PromoTag",
      "M3 12V4h8l10 10-7 7z",
      "M7.5 6.5a1.5 1.5 0 1 0 0.01 0z"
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
      "M12 20s-7.5-4.6-7.5-10.2A4.2 4.2 0 0 1 12 7.2a4.2 4.2 0 0 1 7.5 2.6C19.5 15.4 12 20 12 20z"
    )
  }

  val HeartFilled: ImageVector by lazy {
    linearIcon(
      "HeartFilled",
      "M12 20s-7.5-4.6-7.5-10.2A4.2 4.2 0 0 1 12 7.2a4.2 4.2 0 0 1 7.5 2.6C19.5 15.4 12 20 12 20z",
      filled = true
    )
  }

  val Clock: ImageVector by lazy {
    linearIcon(
      "Clock",
      "M12 3.5a8.5 8.5 0 1 0 0.01 0z",
      "M12 7.5V12l3 2"
    )
  }

  val Check: ImageVector by lazy {
    linearIcon("Check", "M5 12.5l4.5 4.5L19 7.5")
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
      "M4 9.5L5.2 4h13.6L20 9.5",
      "M4 9.5h16v10.5H4z",
      "M9.5 20v-5.5h5V20"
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
      "M4 8h3l2-3h6l2 3h3v11H4z",
      "M12 9.5a3.5 3.5 0 1 0 0.01 0z"
    )
  }

  val ChevronLeft: ImageVector by lazy {
    linearIcon("ChevronLeft", "M15 6l-6 6 6 6")
  }

  val ChevronRight: ImageVector by lazy {
    linearIcon("ChevronRight", "M9 6l6 6-6 6")
  }

  val ChevronDown: ImageVector by lazy {
    linearIcon("ChevronDown", "M6 9l6 6 6-6")
  }

  val ChevronUp: ImageVector by lazy {
    linearIcon("ChevronUp", "M6 15l6-6 6 6")
  }

  val Close: ImageVector by lazy {
    linearIcon("Close", "M6 6l12 12M18 6L6 18")
  }

  val Trash: ImageVector by lazy {
    linearIcon(
      "Trash",
      "M4 7h16",
      "M9 7V4.5h6V7",
      "M6.5 7l1 13h9l1-13"
    )
  }

  val Share: ImageVector by lazy {
    linearIcon(
      "Share",
      "M12 3v12",
      "M8 7l4-4 4 4",
      "M5 13v6a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-6"
    )
  }

  val Refresh: ImageVector by lazy {
    linearIcon(
      "Refresh",
      "M20 11a8 8 0 0 0-14.5-4.5L4 8",
      "M4 4v4h4",
      "M4 13a8 8 0 0 0 14.5 4.5L20 16",
      "M20 20v-4h-4"
    )
  }

  val Receipt: ImageVector by lazy {
    linearIcon(
      "Receipt",
      "M6 3h12v18l-2-1.5-2 1.5-2-1.5-2 1.5-2-1.5-2 1.5z",
      "M9 8h6",
      "M9 12h6",
      "M9 16h4"
    )
  }

  val Barcode: ImageVector by lazy {
    linearIcon(
      "Barcode",
      "M4 7V5h2M18 5h2v2M20 17v2h-2M6 19H4v-2",
      "M7.5 8v8M10.5 8v8M13.5 8v8M16.5 8v8"
    )
  }

  val ImageGallery: ImageVector by lazy {
    linearIcon(
      "ImageGallery",
      "M4 5h16a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z",
      "M8.5 9a1.5 1.5 0 1 0 0.01 0z",
      "M21 15l-5-5-7 7-2-2-4 4"
    )
  }

  val EditPen: ImageVector by lazy {
    linearIcon(
      "EditPen",
      "M16.5 3.5l4 4L8 20H4v-4z",
      "M14 6l4 4"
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
      "M12 2L13.2 9.2L20 12L13.2 14.8L12 22L10.8 14.8L4 12L10.8 9.2Z"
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
      "M9.5 2.8h5v2.7h-5z",
      "M9.5 5.5L7 9.6V19.6a1.4 1.4 0 0 0 1.4 1.4h7.2a1.4 1.4 0 0 0 1.4-1.4V9.6l-2.5-4.1",
      "M7 9.6h10",
      "M7 14.6c1.7-1.1 3.3-1.1 5 0s3.3 1.1 5 0"
    )
  }

  /** An ear of wheat. */
  val AisleGrainsBakery: ImageVector by lazy {
    linearIcon(
      "AisleGrainsBakery",
      "M12 21.2V10.2",
      "M12 18.4c-2.6 0-4.3-1.6-4.3-4.2c2.6 0 4.3 1.6 4.3 4.2z",
      "M12 18.4c2.6 0 4.3-1.6 4.3-4.2c-2.6 0-4.3 1.6-4.3 4.2z",
      "M12 13.9c-2.6 0-4.3-1.6-4.3-4.2c2.6 0 4.3 1.6 4.3 4.2z",
      "M12 13.9c2.6 0 4.3-1.6 4.3-4.2c-2.6 0-4.3 1.6-4.3 4.2z",
      "M12 9.6c-1.3-1-1.9-2.3-1.9-3.7s.6-2.6 1.9-3.6c1.3 1 1.9 2.2 1.9 3.6s-.6 2.7-1.9 3.7z"
    )
  }

  /** A bottle of oil with a drop on its label (not the pantry tab's jar). */
  val AislePantrySpices: ImageVector by lazy {
    linearIcon(
      "AislePantrySpices",
      "M10.3 2.6h3.4v2.2h-3.4z",
      "M10.5 4.8v1.9c0 .7-.4 1.3-.9 1.7L8.3 9.5A3 3 0 0 0 7 12v7.6A1.4 1.4 0 0 0 8.4 21h7.2a1.4 1.4 0 0 0 1.4-1.4V12a3 3 0 0 0-1.3-2.5l-1.3-1.1c-.5-.4-.9-1-.9-1.7V4.8",
      "M12 12.6c1.3 1.5 2 2.6 2 3.5a2 2 0 0 1-4 0c0-.9.7-2 2-3.5z"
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
      "M7.5 13.07 L3.41 13.86 L7.32 19.43 L9.45 15.86",
      "M14.55 8.14 L16.68 4.57 L20.59 10.14 L16.5 10.93",
      "M9.06 9.54 L12.48 16.18",
      "M12.02 7.84 L15.26 13.87"
    )
  }

  /** A cup with a straw. */
  val AisleDrinks: ImageVector by lazy {
    linearIcon(
      "AisleDrinks",
      "M5.5 8.2h13",
      "M6.6 8.2l1.3 11.5a1.5 1.5 0 0 0 1.5 1.3h5.2a1.5 1.5 0 0 0 1.5-1.3l1.3-11.5",
      "M7.3 12.6h9.4",
      "M12.6 8.2l1.6-5.4h2.6"
    )
  }

  /** A spray bottle. */
  val AisleHousehold: ImageVector by lazy {
    linearIcon(
      "AisleHousehold",
      "M8.5 11.2h6.4v8.4a1.4 1.4 0 0 1-1.4 1.4H9.9a1.4 1.4 0 0 1-1.4-1.4z",
      "M9.6 11.2V8.6h4.2v2.6",
      "M8.4 8.6V5.2h6.4l1.4 1.7v1.7z",
      "M14.8 5.2L12.4 3",
      "M18.3 5.2h1.9M18 7.6l1.7.9M18 2.8l1.7-.9"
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

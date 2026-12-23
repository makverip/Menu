package pl.spizarnia.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import pl.spizarnia.app.R

val ManropeFamily = FontFamily(
  Font(R.font.manrope_semibold, FontWeight.SemiBold),
  Font(R.font.manrope_bold, FontWeight.Bold),
  Font(R.font.manrope_extrabold, FontWeight.ExtraBold)
)

val InterFamily = FontFamily(
  Font(R.font.inter_regular, FontWeight.Normal),
  Font(R.font.inter_medium, FontWeight.Medium),
  Font(R.font.inter_semibold, FontWeight.SemiBold),
  Font(R.font.inter_bold, FontWeight.Bold)
)

private val SpizarniaDarkScheme = darkColorScheme(
  primary = AccentGreen,
  onPrimary = OnAccentDark,
  primaryContainer = SoftGreenBg,
  onPrimaryContainer = SoftGreenText,
  secondary = TextPrimary,
  onSecondary = OnAccentDark,
  secondaryContainer = BgInput,
  onSecondaryContainer = TextPrimary,
  tertiary = SoftGreenText,
  onTertiary = OnAccentDark,
  tertiaryContainer = SoftGreenBg,
  onTertiaryContainer = SoftGreenText,
  background = BgPrimary,
  onBackground = TextPrimary,
  surface = BgCard,
  onSurface = TextPrimary,
  surfaceVariant = BgInput,
  onSurfaceVariant = TextSecondary,
  outline = LineRegular,
  outlineVariant = LineSubtle
)

val SpizarniaTypography = Typography(
  // Screen H1: Manrope 800 · 30sp
  headlineLarge = TextStyle(
    fontFamily = ManropeFamily,
    fontSize = 30.sp,
    fontWeight = FontWeight.ExtraBold,
    lineHeight = 36.sp,
    letterSpacing = (-0.6).sp
  ),
  // Recipe Detail H1: Manrope 800 · 26sp
  headlineMedium = TextStyle(
    fontFamily = ManropeFamily,
    fontSize = 26.sp,
    fontWeight = FontWeight.ExtraBold,
    lineHeight = 31.sp,
    letterSpacing = (-0.5).sp
  ),
  // Subscreen H1 / Price Large: Manrope 800 · 22sp
  headlineSmall = TextStyle(
    fontFamily = ManropeFamily,
    fontSize = 22.sp,
    fontWeight = FontWeight.ExtraBold,
    lineHeight = 27.sp,
    letterSpacing = (-0.4).sp
  ),
  // Card Title H2: Manrope 700 · 20sp
  titleLarge = TextStyle(
    fontFamily = ManropeFamily,
    fontSize = 20.sp,
    fontWeight = FontWeight.Bold,
    lineHeight = 25.sp,
    letterSpacing = (-0.2).sp
  ),
  // Row Title: Inter 600 · 16sp
  titleMedium = TextStyle(
    fontFamily = InterFamily,
    fontSize = 16.sp,
    fontWeight = FontWeight.SemiBold,
    lineHeight = 21.sp
  ),
  // Field Label / small heading: Inter 600 · 14sp
  titleSmall = TextStyle(
    fontFamily = InterFamily,
    fontSize = 14.sp,
    fontWeight = FontWeight.SemiBold,
    lineHeight = 18.sp
  ),
  // Item Name: Inter 500 · 16sp
  bodyLarge = TextStyle(
    fontFamily = InterFamily,
    fontSize = 16.sp,
    fontWeight = FontWeight.Medium,
    lineHeight = 21.sp
  ),
  // Meta / Subtitle: Inter 400 · 14sp
  bodyMedium = TextStyle(
    fontFamily = InterFamily,
    fontSize = 14.sp,
    fontWeight = FontWeight.Normal,
    lineHeight = 19.sp
  ),
  // Small Note: Inter 400 · 14sp
  bodySmall = TextStyle(
    fontFamily = InterFamily,
    fontSize = 14.sp,
    fontWeight = FontWeight.Normal,
    lineHeight = 18.sp
  ),
  // Button / Segment: Inter 600 · 14sp
  labelLarge = TextStyle(
    fontFamily = InterFamily,
    fontSize = 14.sp,
    fontWeight = FontWeight.SemiBold,
    lineHeight = 18.sp
  ),
  // Eyebrow / Section Header: Inter 600 · 12sp uppercase
  labelMedium = TextStyle(
    fontFamily = InterFamily,
    fontSize = 12.sp,
    fontWeight = FontWeight.SemiBold,
    lineHeight = 16.sp,
    letterSpacing = 0.8.sp
  ),
  // Nav / Badge: Inter 600 · 12sp
  labelSmall = TextStyle(
    fontFamily = InterFamily,
    fontSize = 12.sp,
    fontWeight = FontWeight.SemiBold,
    lineHeight = 15.sp
  )
)

@Composable
fun SpizarniaTheme(
  content: @Composable () -> Unit
) {
  MaterialTheme(
    colorScheme = SpizarniaDarkScheme,
    typography = SpizarniaTypography,
    content = content
  )
}

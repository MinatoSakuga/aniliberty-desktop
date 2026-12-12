package top.aniliberty.desktop.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.sp

val Manrope = FontFamily(
    Font("font/manrope-400.ttf", weight = FontWeight.Normal),
    Font("font/manrope-500.ttf", weight = FontWeight.Medium),
    Font("font/manrope-600.ttf", weight = FontWeight.SemiBold),
    Font("font/manrope-700.ttf", weight = FontWeight.Bold),
)

val BrandRed = Color(0xFFFE3635)
val BgColor = Color(0xFF101113)
val SurfaceDark = Color(0xFF191A1E)
val SurfaceHigh = Color(0xFF24252B)
val TextPrimary = Color(0xFFF6F4F1)
val TextSecondary = Color(0xFFB4B4BE)
val TextDim = Color(0xFF9A9BA6)
val OutlineColor = Color(0xFF4A4B55)
val GlassFill = Color.White.copy(alpha = .05f)
val GlassBorder = Color.White.copy(alpha = .14f)
val DividerColor = Color.White.copy(alpha = .06f)
val OnImageColor = Color(0xFFFFFFFF)

val AppTypography = Typography(
    headlineMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 26.sp),
    titleLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 19.sp),
    titleMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    bodyLarge = TextStyle(fontFamily = Manrope, fontSize = 14.sp),
    bodyMedium = TextStyle(fontFamily = Manrope, fontSize = 13.sp),
    bodySmall = TextStyle(fontFamily = Manrope, fontSize = 11.sp),
    labelLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
    labelMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Medium, fontSize = 11.sp),
)

private val DarkScheme = darkColorScheme(
    primary = BrandRed,
    onPrimary = Color.White,
    secondary = BrandRed.copy(alpha = .8f),
    background = BgColor,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceHigh,
    onSurfaceVariant = TextSecondary,
    outline = OutlineColor,
    error = BrandRed,
)

@Composable
fun AppTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = DarkScheme, typography = AppTypography, content = content)

package app.mb.account.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mb.account.data.ThemeMode

// Brand palette from the MB icon: near-black, signal red, white.
// Deliberately restrained — red is an accent, never a background wash.
private val BrandRed = Color(0xFFE1061B)
private val BrandRedDark = Color(0xFFFF4D5E)

private val LightColors = lightColorScheme(
    primary = BrandRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE3E6),
    onPrimaryContainer = Color(0xFF5C000A),
    secondary = Color(0xFF3A3A3E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE7E7EA),
    onSecondaryContainer = Color(0xFF17171A),
    tertiary = Color(0xFF6E6E76),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFECECF0),
    onTertiaryContainer = Color(0xFF1B1B1F),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    background = Color(0xFFFAFAFB),
    onBackground = Color(0xFF111113),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111113),
    surfaceVariant = Color(0xFFF0F0F3),
    onSurfaceVariant = Color(0xFF55555E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F6F8),
    surfaceContainer = Color(0xFFF0F0F3),
    surfaceContainerHigh = Color(0xFFE9E9EE),
    surfaceContainerHighest = Color(0xFFE2E2E8),
    outline = Color(0xFFC9C9D1),
    outlineVariant = Color(0xFFE1E1E7),
    inverseSurface = Color(0xFF17171A),
    inverseOnSurface = Color(0xFFF4F4F6),
    inversePrimary = BrandRedDark,
    scrim = Color(0xFF000000),
)

private val DarkColors = darkColorScheme(
    primary = BrandRedDark,
    onPrimary = Color(0xFF2B0005),
    primaryContainer = Color(0xFF7A0010),
    onPrimaryContainer = Color(0xFFFFD9DD),
    secondary = Color(0xFFC9C9D1),
    onSecondary = Color(0xFF232328),
    secondaryContainer = Color(0xFF2E2E34),
    onSecondaryContainer = Color(0xFFE7E7EA),
    tertiary = Color(0xFFA8A8B3),
    onTertiary = Color(0xFF232328),
    tertiaryContainer = Color(0xFF26262C),
    onTertiaryContainer = Color(0xFFE1E1E7),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    background = Color(0xFF0A0A0B),
    onBackground = Color(0xFFF2F2F4),
    surface = Color(0xFF101012),
    onSurface = Color(0xFFF2F2F4),
    surfaceVariant = Color(0xFF1C1C20),
    onSurfaceVariant = Color(0xFFA8A8B3),
    surfaceContainerLowest = Color(0xFF060607),
    surfaceContainerLow = Color(0xFF141417),
    surfaceContainer = Color(0xFF19191D),
    surfaceContainerHigh = Color(0xFF212127),
    surfaceContainerHighest = Color(0xFF2A2A31),
    outline = Color(0xFF44444E),
    outlineVariant = Color(0xFF2E2E36),
    inverseSurface = Color(0xFFF2F2F4),
    inverseOnSurface = Color(0xFF17171A),
    inversePrimary = BrandRed,
    scrim = Color(0xFF000000),
)

private val MbShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val MbTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
    ),
)

@Composable
fun MbTheme(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colors: ColorScheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) {
        DarkColors
    } else {
        LightColors
    }
    MaterialExpressiveTheme(
        colorScheme = colors,
        shapes = MbShapes,
        typography = MbTypography,
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
}

/** Muted account colors. Index is persisted, so never reorder this list. */
val AccountColors: List<Color> = listOf(
    Color(0xFFE1061B), // red (brand)
    Color(0xFF17171A), // black
    Color(0xFF2563EB), // blue
    Color(0xFF0E7A5F), // green
    Color(0xFF7C3AED), // violet
    Color(0xFFD97706), // amber
    Color(0xFFDB2777), // pink
    Color(0xFF0891B2), // cyan
    Color(0xFF4D7C0F), // lime
    Color(0xFF57534E), // stone
)

fun accountColor(index: Int): Color =
    AccountColors[((index % AccountColors.size) + AccountColors.size) % AccountColors.size]

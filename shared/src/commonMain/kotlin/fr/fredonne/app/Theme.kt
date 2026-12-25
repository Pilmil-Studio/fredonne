package fr.fredonne.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private fun buildLightColorScheme(p: FredonnePalette): ColorScheme = lightColorScheme(
    primary = p.sage,
    onPrimary = p.onSage,
    primaryContainer = p.sageContainer,
    onPrimaryContainer = p.onSageContainer,
    secondary = Color(0xFF456358),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = p.sageContainer,
    onSecondaryContainer = p.onSageContainer,
    tertiary = p.amberAccent,
    onTertiary = p.onAmber,
    tertiaryContainer = p.amberContainer,
    onTertiaryContainer = p.onAmberContainer,
    background = p.paper,
    onBackground = p.ink,
    surface = p.card,
    onSurface = p.ink,
    surfaceVariant = p.surfaceVariant,
    onSurfaceVariant = p.muted,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = p.paper,
    surfaceContainer = p.paperTint,
    surfaceContainerHigh = p.surfaceVariant,
    surfaceContainerHighest = Color(0xFFE5E1D8),
    outline = p.borderStrong,
    outlineVariant = p.border,
    error = p.warnRed,
    onError = Color(0xFFFFFFFF),
    errorContainer = p.warnRedContainer,
    onErrorContainer = p.onWarnRedContainer,
)

private fun buildDarkColorScheme(p: FredonnePalette): ColorScheme = darkColorScheme(
    primary = p.sage,
    onPrimary = p.onSage,
    primaryContainer = p.sageContainer,
    onPrimaryContainer = p.onSageContainer,
    secondary = Color(0xFFA0C2B5),
    onSecondary = Color(0xFF10231C),
    secondaryContainer = p.sageContainer,
    onSecondaryContainer = p.onSageContainer,
    tertiary = p.amberAccent,
    onTertiary = p.onAmber,
    tertiaryContainer = p.amberContainer,
    onTertiaryContainer = p.onAmberContainer,
    background = p.paper,
    onBackground = p.ink,
    surface = p.card,
    onSurface = p.ink,
    surfaceVariant = p.surfaceVariant,
    onSurfaceVariant = p.muted,
    surfaceContainerLowest = p.paperTint,
    surfaceContainerLow = p.paper,
    surfaceContainer = p.card,
    surfaceContainerHigh = p.surfaceVariant,
    surfaceContainerHighest = if (p.nocturnal) Color(0xFF2D2B27) else Color(0xFF3E3B34),
    outline = p.borderStrong,
    outlineVariant = p.border,
    error = p.warnRed,
    onError = Color(0xFF3B0909),
    errorContainer = p.warnRedContainer,
    onErrorContainer = p.onWarnRedContainer,
)

internal val FredonneLightColorScheme: ColorScheme = buildLightColorScheme(FredonnePalette(dark = false))
internal val FredonneDarkColorScheme: ColorScheme = buildDarkColorScheme(FredonnePalette(dark = true))
internal val FredonneNocturnalColorScheme: ColorScheme = buildDarkColorScheme(FredonnePalette.nocturnal())

internal val FredonneTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
    ),
)

@Composable
fun FredonneTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    nocturnal: Boolean = false,
    content: @Composable () -> Unit,
) {
    val palette = when {
        nocturnal -> FredonnePalette.nocturnal()
        else -> FredonnePalette(dark = darkTheme)
    }
    val colors = when {
        nocturnal -> FredonneNocturnalColorScheme
        darkTheme -> FredonneDarkColorScheme
        else -> FredonneLightColorScheme
    }
    SystemBarsAppearance(darkBackground = darkTheme || nocturnal)
    CompositionLocalProvider(LocalFredonnePalette provides palette) {
        MaterialTheme(
            colorScheme = colors,
            typography = FredonneTypography,
            content = content,
        )
    }
}

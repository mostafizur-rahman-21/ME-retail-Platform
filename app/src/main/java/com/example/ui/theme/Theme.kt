package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class MeSemanticColors(
    val isDark: Boolean,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val cardBorder: Color,
    val tileSurfaceTint: Color,
    val metricPillBg: Color
)

val LocalMeSemanticColors = staticCompositionLocalOf {
    MeSemanticColors(
        isDark = false,
        success = MeSuccessGreen,
        successContainer = MeSuccessContainer,
        warning = MeAmberWarning,
        warningContainer = MeAmberContainer,
        cardBorder = MeOutlineSubtle,
        tileSurfaceTint = MeSkyTint,
        metricPillBg = MeSkyTint
    )
}

private val MeLightColorScheme = lightColorScheme(
    primary = MePrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = MeSoftBlue,
    onPrimaryContainer = MeDeepNavy,
    secondary = MeAccentBlue,
    onSecondary = Color.White,
    secondaryContainer = MeSkyTint,
    onSecondaryContainer = MePrimaryBlue,
    tertiary = MeCyanGlow,
    onTertiary = Color.White,
    tertiaryContainer = MeAmberContainer,
    onTertiaryContainer = Color(0xFF78350F),
    background = MeCanvasIce,
    onBackground = MeTextPrimary,
    surface = MeSurfaceWhite,
    onSurface = MeTextPrimary,
    surfaceVariant = MeSurfaceVariant,
    onSurfaceVariant = MeTextSecondary,
    outline = MeOutlineSubtle,
    outlineVariant = Color(0xFFE2E8F0),
    error = MeErrorCrimson,
    onError = Color.White,
    errorContainer = MeErrorContainer,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val MeDarkColorScheme = darkColorScheme(
    primary = MeDarkPrimary,
    onPrimary = Color(0xFF061326),
    primaryContainer = MeAccentBlue,
    onPrimaryContainer = Color.White,
    secondary = MeDarkSecondary,
    onSecondary = Color(0xFF061326),
    secondaryContainer = MeDarkSurfaceVariant,
    onSecondaryContainer = MeSoftBlue,
    tertiary = MeAmberBanner,
    onTertiary = Color(0xFF1C1917),
    tertiaryContainer = MeDarkAmberContainer,
    onTertiaryContainer = MeAmberContainer,
    background = MeDarkBackground,
    onBackground = MeDarkTextPrimary,
    surface = MeDarkSurface,
    onSurface = MeDarkTextPrimary,
    surfaceVariant = MeDarkSurfaceVariant,
    onSurfaceVariant = MeDarkTextSecondary,
    outline = MeDarkOutline,
    outlineVariant = Color(0xFF1E293B),
    error = MeDarkError,
    onError = Color(0xFF450A0A),
    errorContainer = MeDarkErrorContainer,
    onErrorContainer = Color(0xFFFECACA)
)

val MeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun MePlatformTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MeDarkColorScheme else MeLightColorScheme
    val semantics = if (darkTheme) {
        MeSemanticColors(
            isDark = true,
            success = MeDarkSuccess,
            successContainer = MeDarkSuccessContainer,
            warning = MeAmberBanner,
            warningContainer = MeDarkAmberContainer,
            cardBorder = MeDarkOutline,
            tileSurfaceTint = MeDarkSurfaceVariant,
            metricPillBg = MeDarkSurfaceVariant
        )
    } else {
        MeSemanticColors(
            isDark = false,
            success = MeSuccessGreen,
            successContainer = MeSuccessContainer,
            warning = MeAmberWarning,
            warningContainer = MeAmberContainer,
            cardBorder = MeOutlineSubtle,
            tileSurfaceTint = MeSkyTint,
            metricPillBg = MeSkyTint
        )
    }

    CompositionLocalProvider(LocalMeSemanticColors provides semantics) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MeTypography,
            shapes = MeShapes,
            content = content
        )
    }
}

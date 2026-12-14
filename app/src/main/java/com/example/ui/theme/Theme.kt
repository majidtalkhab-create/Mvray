package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.core.model.ThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = SignalEmerald,
    onPrimary = SignalEmeraldDark,
    primaryContainer = SignalEmeraldContainer,
    onPrimaryContainer = Color(0xFF9DFBD6),
    secondary = ElectricCyan,
    onSecondary = ElectricCyanDark,
    secondaryContainer = ElectricCyanContainer,
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = WarmAmber,
    onTertiary = Color(0xFF3F2600),
    background = ObsidianCanvas,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardHigh,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1F2B47),
    error = CoralRed,
    onError = Color.White,
    errorContainer = CoralRedContainer,
    onErrorContainer = Color(0xFFFFD6DF)
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldLightPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldLightContainer,
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = CyanLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = CyanLightContainer,
    onSecondaryContainer = Color(0xFF075985),
    tertiary = WarmAmber,
    onTertiary = Color.White,
    background = PorcelainCanvas,
    onBackground = TextPrimaryLight,
    surface = PorcelainSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = PorcelainCard,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLow = PorcelainSurface,
    surfaceContainer = PorcelainCard,
    surfaceContainerHigh = PorcelainCardHigh,
    outline = PorcelainOutline,
    outlineVariant = Color(0xFFDDE5F0),
    error = CoralLightError,
    onError = Color.White,
    errorContainer = CoralLightContainer,
    onErrorContainer = Color(0xFF881337)
)

private val NoorRayShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NoorRayTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    MaterialTheme(
        colorScheme = if (isDark) DarkColorScheme else LightColorScheme,
        typography = NoorRayTypography,
        shapes = NoorRayShapes,
        content = content
    )
}

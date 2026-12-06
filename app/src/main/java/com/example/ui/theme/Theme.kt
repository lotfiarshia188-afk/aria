package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val AriaDarkColorScheme = darkColorScheme(
    primary = CyanGlow,
    onPrimary = CosmicBackground,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanSoft,
    secondary = IndigoElectric,
    onSecondary = CosmicBackground,
    secondaryContainer = IndigoDeep,
    onSecondaryContainer = MistWhite,
    tertiary = EmeraldPulse,
    onTertiary = CosmicBackground,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = MistWhite,
    background = CosmicBackground,
    onBackground = MistWhite,
    surface = CosmicSurface,
    onSurface = MistWhite,
    surfaceVariant = CosmicSurfaceElevated,
    onSurfaceVariant = SlateMuted,
    outline = OutlineSubtle,
    error = CoralAlert,
    onError = CosmicBackground,
    errorContainer = CoralContainer,
    onErrorContainer = MistWhite
)

private val AriaLightColorScheme = lightColorScheme(
    primary = DeepCyan,
    onPrimary = Color.White,
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = InkDark,
    secondary = DeepIndigo,
    onSecondary = Color.White,
    secondaryContainer = DeepIndigoContainer,
    onSecondaryContainer = InkDark,
    tertiary = EmeraldPulse,
    onTertiary = InkDark,
    background = FrostBackground,
    onBackground = InkDark,
    surface = FrostSurface,
    onSurface = InkDark,
    surfaceVariant = FrostSurfaceVariant,
    onSurfaceVariant = SlateDark,
    outline = OutlineLight,
    error = CoralAlert,
    onError = Color.White
)

private val AriaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun AriaAssistantTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AriaDarkColorScheme else AriaLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AriaTypography,
        shapes = AriaShapes,
        content = content
    )
}

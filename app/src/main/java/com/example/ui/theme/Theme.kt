package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val EffectdroidDarkScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = StudioObsidian,
    primaryContainer = Color(0xFF003844),
    onPrimaryContainer = Color(0xFFA6F7FF),
    secondary = WarmAmber,
    onSecondary = StudioObsidian,
    secondaryContainer = Color(0xFF3E2400),
    onSecondaryContainer = Color(0xFFFFD699),
    tertiary = NeonViolet,
    onTertiary = StudioObsidian,
    tertiaryContainer = Color(0xFF2D1952),
    onTertiaryContainer = Color(0xFFE7D6FF),
    background = StudioObsidian,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = StudioBorder,
    outlineVariant = Color(0xFF1D273A),
    error = CrimsonClip,
    onError = StudioObsidian
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun EffectdroidTheme(
    content: @Composable () -> Unit
) {
    // Effectdroid is intentionally styled as a dark obsidian hardware synth studio rack
    MaterialTheme(
        colorScheme = EffectdroidDarkScheme,
        typography = AppTypography,
        shapes = StudioShapes,
        content = content
    )
}

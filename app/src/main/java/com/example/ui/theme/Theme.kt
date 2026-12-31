package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = EmeraldSignal,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldDim,
    onPrimaryContainer = EmeraldSoft,
    secondary = AmberTurbo,
    onSecondary = ObsidianCanvas,
    secondaryContainer = AmberDim,
    onSecondaryContainer = AmberOnContainer,
    tertiary = CyanPulse,
    onTertiary = ObsidianCanvas,
    tertiaryContainer = CyanDim,
    onTertiaryContainer = IceWhite,
    background = ObsidianCanvas,
    onBackground = IceWhite,
    surface = SlateSurface,
    onSurface = IceWhite,
    surfaceVariant = SlateElevated,
    onSurfaceVariant = CoolSlate,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateElevated,
    surfaceContainerHigh = SlateHigh,
    surfaceContainerHighest = SlateHighest,
    outline = HairlineBorder,
    outlineVariant = Color(0xFF1B222C),
    error = CrimsonError,
    onError = IceWhite,
    errorContainer = CrimsonDim,
    onErrorContainer = CrimsonError,
)

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun AudioToMp4Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content,
    )
}

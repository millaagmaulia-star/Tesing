package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val AuraPlayShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun AuraPlayTheme(
    vibrantAccent: Color = DefaultVibrantAccent,
    darkMutedSurface: Color = DefaultDarkMuted,
    content: @Composable () -> Unit
) {
    val colorScheme = darkColorScheme(
        primary = vibrantAccent,
        onPrimary = ObsidianVoid,
        primaryContainer = darkMutedSurface,
        onPrimaryContainer = PureWhite,
        secondary = DefaultSecondaryAccent,
        onSecondary = PureWhite,
        background = ObsidianVoid,
        onBackground = PureWhite,
        surface = DeepSlateGlass,
        onSurface = PureWhite,
        surfaceVariant = Color(0xFF1A2236),
        onSurfaceVariant = MutedTextWhite,
        outline = SubtleGlassBorder
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AuraPlayTypography,
        shapes = AuraPlayShapes,
        content = content
    )
}

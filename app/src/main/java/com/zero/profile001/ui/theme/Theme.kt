package com.zero.profile001.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// A consistent light palette for fixed-light documents and camera overlays.
private val AppColors = lightColorScheme(
    primary = LingqiColors.Primary, onPrimary = Color.White,
    primaryContainer = LingqiColors.Soft, onPrimaryContainer = LingqiColors.Deep,
    secondary = LingqiColors.Muted, onSecondary = Color.White,
    secondaryContainer = LingqiColors.Soft, onSecondaryContainer = LingqiColors.Ink,
    tertiary = LingqiColors.Amber, tertiaryContainer = LingqiColors.Sand,
    background = LingqiColors.Background, onBackground = LingqiColors.Ink,
    surface = Color.White, onSurface = LingqiColors.Ink,
    surfaceVariant = LingqiColors.Soft, onSurfaceVariant = LingqiColors.Muted,
    outline = LingqiColors.Muted, outlineVariant = LingqiColors.Line,
    surfaceTint = LingqiColors.Primary
)

@Composable
fun Profile001Theme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AppColors, typography = Typography,
        shapes = Shapes(extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp)),
        content = content)
}

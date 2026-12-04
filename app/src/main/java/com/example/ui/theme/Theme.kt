package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CineForgeDarkColorScheme = darkColorScheme(
    primary = TungstenAmber,
    onPrimary = OnTungstenAmber,
    primaryContainer = AmberContainer,
    onPrimaryContainer = OnAmberContainer,
    secondary = CinemaCyan,
    onSecondary = OnCinemaCyan,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = OnCyanContainer,
    tertiary = SpectralViolet,
    onTertiary = OnSpectralViolet,
    tertiaryContainer = VioletContainer,
    onTertiaryContainer = OnVioletContainer,
    background = ObsidianBackground,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceContainer,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = ObsidianSurfaceLow,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = OutlineHairline,
    outlineVariant = OutlineSubtle,
    error = StudioAlertCrimson,
    onError = OnStudioAlertCrimson,
    errorContainer = CrimsonContainer,
    onErrorContainer = OnCrimsonContainer
)

private val CineForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun CineForgeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CineForgeDarkColorScheme,
        typography = CineForgeTypography,
        shapes = CineForgeShapes,
        content = content
    )
}

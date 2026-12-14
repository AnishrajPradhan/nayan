package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val NayanLightColorScheme = lightColorScheme(
    primary = NayanColors.Primary,
    onPrimary = NayanColors.OnPrimary,
    primaryContainer = NayanColors.PrimaryContainer,
    onPrimaryContainer = NayanColors.OnPrimaryContainer,
    secondary = NayanColors.Secondary,
    onSecondary = NayanColors.OnSecondary,
    tertiary = NayanColors.AccentOrange,
    onTertiary = NayanColors.OnAccentOrange,
    background = NayanColors.Surface,
    onBackground = NayanColors.OnSurface,
    surface = NayanColors.Surface,
    onSurface = NayanColors.OnSurface,
    surfaceVariant = NayanColors.SurfaceContainerHigh,
    onSurfaceVariant = NayanColors.OnSurfaceVariant,
    surfaceContainerLowest = NayanColors.SurfaceContainer,
    surfaceContainerLow = NayanColors.SurfaceContainerLow,
    surfaceContainer = NayanColors.SurfaceContainer,
    surfaceContainerHigh = NayanColors.SurfaceContainerHigh,
    surfaceContainerHighest = NayanColors.SurfaceContainerHighest,
    outline = NayanColors.Outline,
    outlineVariant = NayanColors.OutlineVariant,
    error = NayanColors.Sos,
    onError = NayanColors.OnSos,
    errorContainer = NayanColors.SosScrim,
    onErrorContainer = NayanColors.OnSosScrim
)

val NayanShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun NayanTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NayanLightColorScheme,
        typography = NayanTypography,
        shapes = NayanShapes,
        content = content
    )
}

package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val AnimoraDarkColorScheme = darkColorScheme(
    primary = AnimoraViolet,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = AnimoraPrimaryDeep,
    onPrimaryContainer = AnimoraTextPrimary,
    secondary = AnimoraOrchid,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = AnimoraSurfaceHighest,
    onSecondaryContainer = AnimoraLavender,
    tertiary = AnimoraGold,
    onTertiary = Color(0xFF1F1400),
    tertiaryContainer = AnimoraGoldContainer,
    onTertiaryContainer = AnimoraGold,
    background = AnimoraBg,
    onBackground = AnimoraTextPrimary,
    surface = AnimoraSurface,
    onSurface = AnimoraTextPrimary,
    surfaceVariant = AnimoraSurfaceHigh,
    onSurfaceVariant = AnimoraTextSecondary,
    surfaceContainerLowest = AnimoraBg,
    surfaceContainerLow = AnimoraSurface,
    surfaceContainer = AnimoraSurfaceHigh,
    surfaceContainerHigh = AnimoraSurfaceHighest,
    surfaceContainerHighest = Color(0xFF311E63),
    outline = AnimoraBorder,
    outlineVariant = Color(0xFF241645),
    error = AnimoraError,
    onError = Color(0xFF2B0411),
    errorContainer = AnimoraErrorContainer,
    onErrorContainer = AnimoraError
)

private val AnimoraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AnimoraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AnimoraDarkColorScheme,
        typography = AnimoraTypography,
        shapes = AnimoraShapes,
        content = content
    )
}

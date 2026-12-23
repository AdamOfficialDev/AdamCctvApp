package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val WatchNodeDarkColorScheme = darkColorScheme(
    primary = CleanWhite,
    onPrimary = CharcoalBlack,
    primaryContainer = CharcoalBlack,
    onPrimaryContainer = CleanWhite,
    secondary = CleanWhite,
    onSecondary = CharcoalBlack,
    secondaryContainer = CharcoalBlack,
    onSecondaryContainer = CleanWhite,
    tertiary = AlertRed,
    onTertiary = CleanWhite,
    background = CharcoalBlack,
    onBackground = CleanWhite,
    surface = CharcoalBlack,
    onSurface = CleanWhite,
    surfaceVariant = CharcoalBlack,
    onSurfaceVariant = CleanWhite,
    surfaceContainerLowest = CharcoalBlack,
    surfaceContainerLow = CharcoalBlack,
    surfaceContainer = CharcoalBlack,
    surfaceContainerHigh = CharcoalBlack,
    surfaceContainerHighest = CharcoalBlack,
    outline = CleanWhite,
    outlineVariant = CleanWhite,
    error = AlertRed,
    onError = CleanWhite,
    errorContainer = AlertRed,
    onErrorContainer = CleanWhite,
    scrim = CharcoalBlack
)

private val WatchNodeShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(6.dp),
    extraLarge = RoundedCornerShape(6.dp)
)

@Composable
fun WatchNodeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WatchNodeDarkColorScheme,
        typography = WatchNodeTypography,
        shapes = WatchNodeShapes,
        content = content
    )
}

package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ClearCutDarkColorScheme = darkColorScheme(
    primary = CleanEmerald,
    onPrimary = StudioObsidian,
    primaryContainer = CleanEmeraldDark,
    onPrimaryContainer = CleanEmerald,
    secondary = SignalCrimson,
    onSecondary = InkPrimary,
    secondaryContainer = SignalCrimsonDark,
    onSecondaryContainer = SignalCrimsonBright,
    tertiary = StudioAmber,
    onTertiary = StudioObsidian,
    tertiaryContainer = StudioAmberDark,
    onTertiaryContainer = StudioAmber,
    background = StudioObsidian,
    onBackground = InkPrimary,
    surface = StudioSurface,
    onSurface = InkPrimary,
    surfaceVariant = StudioSurfaceHigh,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = StudioObsidian,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurface,
    surfaceContainerHigh = StudioSurfaceHigh,
    surfaceContainerHighest = StudioSurfaceHighest,
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
    error = SignalCrimson,
    onError = InkPrimary,
    errorContainer = SignalCrimsonDark,
    onErrorContainer = SignalCrimsonBright
)

@Composable
fun ClearCutTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ClearCutDarkColorScheme,
        typography = ClearCutTypography,
        content = content
    )
}

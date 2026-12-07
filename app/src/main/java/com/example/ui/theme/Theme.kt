package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val SnapEdgeDarkColorScheme = darkColorScheme(
    primary = CyanShutter,
    onPrimary = ObsidianVoid,
    primaryContainer = CyanDeep,
    onPrimaryContainer = CyanBright,
    secondary = AmberSession,
    onSecondary = ObsidianVoid,
    tertiary = EmeraldConfirm,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ObsidianBase,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianGlassBorder,
    error = CoralAlert
)

@Composable
fun SnapEdgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SnapEdgeDarkColorScheme,
        typography = SnapEdgeTypography,
        content = content
    )
}

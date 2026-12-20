package com.finpop.app.ui

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

internal object FinPopColors {
    val Blue = Color(0xFF005A98)
    val DeepBlue = Color(0xFF004675)
    val Sky = Color(0xFF9AC9EA)
    val Cream = Color(0xFFFCFBF8)
    val PaleBlue = Color(0xFFF0F7FC)
    val LightBlue = Color(0xFFDFEEF9)
    val Line = Color(0xFFBAD2E5)
    val Ink = Color(0xFF182D3C)
    val Muted = Color(0xFF425D70)

    val Scheme = lightColorScheme(
        primary = Blue,
        onPrimary = Cream,
        primaryContainer = LightBlue,
        onPrimaryContainer = DeepBlue,
        secondary = DeepBlue,
        onSecondary = Cream,
        secondaryContainer = LightBlue,
        onSecondaryContainer = Ink,
        tertiary = DeepBlue,
        onTertiary = Cream,
        tertiaryContainer = PaleBlue,
        onTertiaryContainer = Ink,
        background = Cream,
        onBackground = Ink,
        surface = Cream,
        onSurface = Ink,
        surfaceVariant = PaleBlue,
        onSurfaceVariant = Muted,
        surfaceContainerLow = PaleBlue,
        surfaceContainer = LightBlue,
        outline = Muted,
        outlineVariant = Line,
    )
}

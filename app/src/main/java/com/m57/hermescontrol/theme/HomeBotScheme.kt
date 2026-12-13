package com.m57.hermescontrol.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Dark home palette. Light mode keeps the resolved light colors. */
fun ColorScheme.homeBot(canvas: Color = HomeCanvas): ColorScheme {
    if (background.luminance() >= 0.5f) return this
    return copy(
        background = canvas,
        surface = canvas,
        surfaceDim = canvas,
        surfaceBright = HomeChip,
        surfaceContainerLowest = canvas,
        surfaceContainerLow = canvas,
        surfaceContainer = HomeChip,
        surfaceContainerHigh = HomeBubble,
        surfaceContainerHighest = HomeBubble,
        surfaceVariant = HomeChip,
        onBackground = HomeInk,
        onSurface = HomeInk,
        onSurfaceVariant = HomeMuted,
        outline = HomeHairline,
        outlineVariant = HomeHairline,
        primary = HomeInk,
        onPrimary = HomeCanvas,
        primaryContainer = HomeBubble,
        onPrimaryContainer = HomeInk,
        secondary = HomeMuted,
        onSecondary = HomeCanvas,
        inverseSurface = HomeInk,
        inverseOnSurface = HomeCanvas,
    )
}

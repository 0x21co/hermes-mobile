package com.m57.hermescontrol.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Grok dark palette. Light mode keeps the resolved light colors. */
fun ColorScheme.grokBot(canvas: Color = GrokCanvas): ColorScheme {
    if (background.luminance() >= 0.5f) return this
    return copy(
        background = canvas,
        surface = canvas,
        surfaceDim = canvas,
        surfaceBright = GrokChip,
        surfaceContainerLowest = canvas,
        surfaceContainerLow = canvas,
        surfaceContainer = GrokChip,
        surfaceContainerHigh = GrokBubble,
        surfaceContainerHighest = GrokBubble,
        surfaceVariant = GrokChip,
        onBackground = GrokInk,
        onSurface = GrokInk,
        onSurfaceVariant = GrokMuted,
        outline = GrokHairline,
        outlineVariant = GrokHairline,
        primary = GrokInk,
        onPrimary = GrokCanvas,
        primaryContainer = GrokBubble,
        onPrimaryContainer = GrokInk,
        secondary = GrokMuted,
        onSecondary = GrokCanvas,
        inverseSurface = GrokInk,
        inverseOnSurface = GrokCanvas,
    )
}

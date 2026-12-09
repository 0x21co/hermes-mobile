package com.m57.hermescontrol.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/** Grok Bot palette. [canvas] is pure black on the home and a dark gray in chat. */
fun ColorScheme.grokBot(canvas: Color = GrokCanvas): ColorScheme =
    copy(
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
        onSecondary = GrokInk,
        inverseSurface = GrokInk,
        inverseOnSurface = GrokCanvas,
    )

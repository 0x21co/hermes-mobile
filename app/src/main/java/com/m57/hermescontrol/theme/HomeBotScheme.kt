package com.m57.hermescontrol.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/**
 * The bot shell theme. [selectionAccent] is the color picked in the bot profile; it tints the text
 * selection highlight and handles instead of the default blue. Null keeps the theme's own selection.
 */
@Composable
fun HomeBotTheme(
    canvas: Color = HomeCanvas,
    selectionAccent: Color? = null,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.homeBot(canvas),
        shapes = MaterialTheme.shapes.homeBot(),
    ) {
        if (selectionAccent == null) {
            content()
        } else {
            CompositionLocalProvider(
                LocalTextSelectionColors provides
                    TextSelectionColors(
                        handleColor = selectionAccent,
                        backgroundColor = selectionAccent.copy(alpha = 0.4f),
                    ),
                content = content,
            )
        }
    }
}

/** Menus and pickers on the bot shell: large rounded corners instead of the 4 dp default. */
fun Shapes.homeBot(): Shapes = copy(extraSmall = RoundedCornerShape(HomeMenuCorner))

private val HomeMenuCorner = 24.dp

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
        surfaceContainer = HomeField,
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
